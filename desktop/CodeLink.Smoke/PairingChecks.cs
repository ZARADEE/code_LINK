using CodeLink;
using System.Net;
using System.Net.Security;
using System.Net.Sockets;
using System.Security.Cryptography;

namespace CodeLink.Smoke;

internal static class PairingChecks
{
    public static async Task Run()
    {
        Environment.SetEnvironmentVariable("CODELINK_INSTANCE", "pairing-" + Guid.NewGuid().ToString("N"));
        var directory = Path.Combine(Environment.CurrentDirectory, ".local", "pairing-check-" + Guid.NewGuid().ToString("N"));
        using var broker = new Broker(directory);
        Require(broker.Storage.Config.RemoteEnabled == OperatingSystem.IsWindows(), "Remote default was not migrated for Windows");
        broker.Storage.Config.RemoteEnabled = false;
        broker.Storage.Save();
        var restored = new HostStorage(directory);
        Require(!restored.Config.RemoteEnabled, "Explicitly disabled remote access was enabled on reload");
        restored.Certificate.Dispose();
        var probe = new TcpListener(IPAddress.Loopback, 0);
        probe.Start();
        var port = ((IPEndPoint)probe.LocalEndpoint).Port;
        probe.Stop();
        broker.Storage.Config.Port = port;
        broker.Storage.Config.BluetoothEnabled = false;
        broker.Storage.Config.LanEnabled = false;
        var running = broker.Run();
        try
        {
            using var admin = new LocalClient();
            await admin.Connect(5000);
            await Wait(() => admin.CurrentState is not null);
            var code = admin.CurrentState!["pairing"]!.S("code");
            var attempt = Guid.NewGuid().ToString("N");
            using var writer = new SemaphoreSlim(1);

            async Task<SslStream> Connect()
            {
                var tcp = new TcpClient();
                await tcp.ConnectAsync(IPAddress.Loopback, port);
                var ssl = new SslStream(tcp.GetStream(), false, (_, cert, _, _) => cert is not null &&
                    Convert.ToHexString(SHA256.HashData(cert.GetRawCertData())).Equals(broker.Storage.Fingerprint, StringComparison.OrdinalIgnoreCase));
                await ssl.AuthenticateAsClientAsync("Code Link Local");
                return ssl;
            }

            using (var denied = await Connect())
            {
                await Wire.Write(denied, new { type = "hello", deviceId = "denied", code = "invalid", pairingAttempt = attempt }, writer);
                var response = await Wire.Read(denied).WaitAsync(TimeSpan.FromSeconds(10));
                Require(response?.S("type") == "error", "An attempt marker bypassed authentication");
                Require(!admin.CurrentState!["devices"]!.AsArray().Any(d => d.S("pairingAttempt") == attempt), "Unverified setup appeared successful");
            }
            string key;
            using (var mobile = await Connect())
            {
                await Wire.Write(mobile, new { type = "hello", deviceId = "phone", name = "Phone", deviceType = "phone", code, pairingAttempt = attempt }, writer);
                var welcome = await Wire.Read(mobile).WaitAsync(TimeSpan.FromSeconds(10)) ?? throw new IOException("Missing welcome");
                Require(welcome.S("type") == "welcome", "Mobile authentication failed");
                key = welcome.S("key");
                Require(welcome["remote"]?.S("remoteProtocol") == "1", "Authenticated local connection did not receive remote addressing metadata");
                Require(welcome["remote"]?["code"] is null && welcome["remote"]?["secret"] is null, "Remote metadata leaked pairing or identity secrets");
                var snapshot = await Wire.Read(mobile).WaitAsync(TimeSpan.FromSeconds(10));
                Require(snapshot?["devices"] is null, "Mobile peer received admin setup details");
                await Wait(() => admin.CurrentState!["devices"]!.AsArray().Any(d => d.S("id") == "phone" && d.B("online") && d.S("pairingAttempt") == attempt));
                Require(admin.CurrentState!["devices"]!.AsArray().Any(d => d.S("id") == "phone" && d.S("deviceType") == "phone"), "Phone device type was not published");
            }
            await Wait(() => admin.CurrentState!["devices"]!.AsArray().All(d => !d.B("online")));
            using (var legacy = await Connect())
            {
                await Wire.Write(legacy, new { type = "hello", deviceId = "phone", key }, writer);
                Require((await Wire.Read(legacy).WaitAsync(TimeSpan.FromSeconds(10)))?.S("type") == "welcome", "Legacy paired client cannot reconnect");
                await Wait(() => admin.CurrentState!["devices"]!.AsArray().Any(d => d.S("id") == "phone" && d.B("online") && d.S("pairingAttempt") == ""));
                Require(broker.Storage.Config.Devices.Single(d => d.Id == "phone").DeviceType == "phone", "Legacy reconnect erased the saved device type");
            }
            using (var tablet = await Connect())
            {
                await Wire.Write(tablet, new { type = "hello", deviceId = "tablet", name = "Pad", deviceType = "tablet", code }, writer);
                Require((await Wire.Read(tablet).WaitAsync(TimeSpan.FromSeconds(10)))?.S("type") == "welcome", "Tablet authentication failed");
                await Wait(() => admin.CurrentState!["devices"]!.AsArray().Any(d => d.S("id") == "tablet" && d.S("deviceType") == "tablet"));
            }
            using (var stale = await Connect())
            {
                await Wire.Write(stale,new{type="hello",deviceId="phone",key="lost",code},writer);
                Require((await Wire.Read(stale).WaitAsync(TimeSpan.FromSeconds(10)))?.S("type")=="error","Stale key recovered without explicit invitation import");
            }
            string repairedKey;
            await Task.Delay(3100);
            using(var repaired=await Connect())
            {
                await Wire.Write(repaired,new{type="hello",deviceId="phone",key="lost",code,pairingAttempt=Guid.NewGuid().ToString("N")},writer);
                var welcome=await Wire.Read(repaired).WaitAsync(TimeSpan.FromSeconds(10));
                repairedKey=welcome.S("key");
                Require(welcome.S("type")=="welcome"&&repairedKey.Length==64&&repairedKey!=key,"Fresh invitation did not repair the device key");
            }
            using(var oldKey=await Connect())
            {
                await Wire.Write(oldKey,new{type="hello",deviceId="phone",key},writer);
                Require((await Wire.Read(oldKey).WaitAsync(TimeSpan.FromSeconds(10)))?.S("type")=="error","Superseded device key remained valid");
            }
            using(var reconnect=await Connect())
            {
                await Wire.Write(reconnect,new{type="hello",deviceId="phone",key=repairedKey},writer);
                Require((await Wire.Read(reconnect).WaitAsync(TimeSpan.FromSeconds(10)))?.S("type")=="welcome","Repaired device could not reconnect");
            }
            try { await admin.Action("remoteAccess", new { enabled = true }); } catch (IOException) { }
            Require(broker.Storage.Config.RemoteEnabled, "Remote startup failure erased the requested setting");
            await admin.Action("remoteAccess", new { enabled = false });
            var savedConfig = new HostStorage(directory);
            Require(!savedConfig.Config.RemoteEnabled, "Remote disable was not persisted");
            Require(savedConfig.Config.Devices.Single(d => d.Id == "tablet").DeviceType == "tablet", "Tablet type was not persisted");
            savedConfig.Certificate.Dispose();
            Console.WriteLine("PASS: pairing, legacy credentials, phone/tablet types, safe remote metadata, persistent remote preference, and revoked old keys");
        }
        finally
        {
            broker.Dispose();
            try { await running.WaitAsync(TimeSpan.FromSeconds(5)); }
            catch (OperationCanceledException) { }
            broker.Storage.Certificate.Dispose();
        }
    }
    private static void Require(bool value, string message) { if (!value) throw new Exception(message); }
    private static async Task Wait(Func<bool> predicate)
    {
        for (var i = 0; i < 100; i++) { if (predicate()) return; await Task.Delay(100); }
        throw new TimeoutException("Expected pairing state did not arrive");
    }
}

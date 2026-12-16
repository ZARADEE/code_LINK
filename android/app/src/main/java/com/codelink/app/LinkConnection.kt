package com.codelink.app

import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import org.json.JSONObject

class LinkConnection(private val context: Context, private val listener: Listener) {
    interface Listener {
        fun message(msg: JSONObject)

        fun status(text: String, connected: Boolean)
    }

    private val prefs = context.getSharedPreferences("connection", 0)
    private val watchdog =
        Executors.newSingleThreadScheduledExecutor { task ->
            Thread(task, "CodeLink-watchdog").apply { isDaemon = true }
        }
    @Volatile private var lastMessageAt = 0L
    @Volatile private var enabled = false
    @Volatile private var generation = 0
    @Volatile private var connection: Closeable? = null
    @Volatile private var output: DataOutputStream? = null
    private val lock = Any()

    @JvmField var mode = "USB"
    @JvmField var host = "127.0.0.1"
    @JvmField var pin = ""
    @JvmField var code = ""
    @JvmField var btAddress = ""
    @JvmField var remotePeer = ""
    @JvmField var remoteRelays = "[]"
    @JvmField var port = 47631
    @JvmField var deviceId = prefs.getString("deviceId", UUID.randomUUID().toString()).orEmpty()
    @JvmField @Volatile var pairingAttempt = ""

    init {
        prefs.edit().putString("deviceId", deviceId).apply()
        load()
    }

    private fun load() {
        host = prefs.getString("host", "127.0.0.1") ?: "127.0.0.1"
        port = prefs.getInt("port", 47631)
        pin = prefs.getString("pin", "").orEmpty()
        code = prefs.getString("code", "").orEmpty()
        mode = prefs.getString("mode", "USB") ?: "USB"
        if (mode == "\u84dd\u7259") mode = "Bluetooth"
        btAddress = prefs.getString("bt", "").orEmpty()
        remotePeer = prefs.getString("remotePeer", "").orEmpty()
        remoteRelays = prefs.getString("remoteRelays", "[]") ?: "[]"
    }

    fun modeLabel(): String =
        when (mode) {
            "Bluetooth" -> "蓝牙"
            "Remote" -> "远程"
            else -> mode
        }

    fun save() {
        if (mode == "\u84dd\u7259") mode = "Bluetooth"
        prefs
            .edit()
            .putString("host", host)
            .putInt("port", port)
            .putString("pin", pin)
            .putString("code", code)
            .putString("mode", mode)
            .putString("bt", btAddress)
            .putString("remotePeer", remotePeer)
            .putString("remoteRelays", remoteRelays)
            .apply()
    }

    @Throws(Exception::class)
    fun invite(value: String) {
        if (!value.startsWith("codelink:") || value.length > 16384)
            throw IOException("请使用电脑生成的 Code Link 连接信息")
        val invitation =
            JSONObject(
                String(
                    Base64.decode(value.substring(9), Base64.URL_SAFE or Base64.NO_WRAP),
                    Charsets.UTF_8,
                )
            )
        val newPin = invitation.getString("pin")
        val newHost = invitation.getString("host")
        val newCode = invitation.getString("code")
        val newPort = invitation.getInt("port")
        val newMode =
            invitation.optString("transport", "").ifEmpty {
                if (newHost == "127.0.0.1") "USB" else "Wi-Fi"
            }
        if (newMode !in listOf("USB", "Wi-Fi", "Bluetooth", "Remote"))
            throw IOException("不支持此连接方式，请更新 Code Link。")
        if (
            !newPin.matches(Regex("[0-9a-fA-F]{64}")) || newHost.isEmpty() || newPort !in 1..65535
        ) {
            throw IOException("配对信息无效，请重新扫描电脑二维码。")
        }
        var nextPeer = remotePeer
        var nextRelays = remoteRelays
        if (newMode == "Remote") {
            nextPeer = invitation.getString("endpoint")
            val relays = invitation.getJSONArray("relays")
            if (
                invitation.optInt("remoteProtocol") != 1 ||
                    !nextPeer.matches(Regex("[0-9a-f]{64}")) ||
                    relays.length() > 4 ||
                    !newCode.matches(Regex("[0-9a-f]{64}"))
            ) {
                throw IOException("Remote invitation is invalid; update Code Link and scan again")
            }
            for (index in 0 until relays.length()) {
                val uri = URI(relays.getString(index))
                if (uri.scheme != "https" || uri.host == null || uri.userInfo != null)
                    throw IOException("Remote relay must use HTTPS")
            }
            nextRelays = relays.toString()
        }
        if (newPin != pin) {
            prefs.edit().remove("key").apply()
            btAddress = ""
            if (newMode != "Remote") {
                nextPeer = ""
                nextRelays = "[]"
            }
        }
        host = newHost
        port = newPort
        pin = newPin
        code = newCode
        remotePeer = nextPeer
        remoteRelays = nextRelays
        pairingAttempt =
            invitation.optString("attempt", "").ifEmpty {
                UUID.randomUUID().toString().replace("-", "")
            }
        mode = newMode
        save()
    }

    @Synchronized
    fun start() {
        stop()
        enabled = true
        val current = generation
        Thread({ loop(current) }, "CodeLink-connection").start()
    }

    @Synchronized
    fun stop() {
        enabled = false
        generation++
        val old = connection
        connection = null
        output = null
        try {
            old?.close()
        } catch (_: Exception) {}
    }

    @Synchronized
    @Throws(IOException::class)
    private fun own(current: Int, socket: Closeable) {
        if (current != generation || !enabled) {
            socket.close()
            throw IOException("连接已切换")
        }
        connection = socket
    }

    @Synchronized
    @Throws(IOException::class)
    private fun ready(current: Int, stream: OutputStream) {
        if (current != generation || !enabled) throw IOException("连接已切换")
        output = DataOutputStream(stream)
    }

    private fun loop(current: Int) {
        var retry = 0
        while (enabled && current == generation) {
            var owned: Closeable? = null
            try {
                listener.status((if (retry == 0) "正在连接 " else "正在重连 ") + modeLabel() + "…", false)
                val input: InputStream
                if (mode == "Bluetooth") {
                    val manager =
                        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
                    val adapter = manager.adapter
                    if (adapter == null || !adapter.isEnabled) throw IOException("请开启蓝牙")
                    if (btAddress.isEmpty()) throw IOException("请选择已配对的电脑")
                    val socket =
                        adapter
                            .getRemoteDevice(btAddress)
                            .createRfcommSocketToServiceRecord(
                                UUID.fromString("944d82d8-3d07-4c96-9d86-04a95bf20579")
                            )
                    owned = socket
                    own(current, socket)
                    adapter.cancelDiscovery()
                    socket.connect()
                    input = socket.inputStream
                    ready(current, socket.outputStream)
                } else {
                    if (pin.length != 64) throw IOException("请先扫描电脑的配对二维码")
                    val ssl = pinnedTls(pin.lowercase(Locale.ROOT))
                    var remote: RemoteConnection? = null
                    var address = host
                    var destination = port
                    val raw = Socket()
                    if (mode == "Remote") {
                        if (remotePeer.isEmpty()) throw IOException("请先扫描电脑的配对二维码")
                        remote =
                            RemoteConnection(context, remoteIdentity(), remotePeer, remoteRelays)
                        owned = remote
                        own(current, remote)
                        remote.attach(raw)
                        address = "127.0.0.1"
                        destination = remote.port()
                    } else {
                        owned = raw
                        own(current, raw)
                    }
                    raw.connect(InetSocketAddress(address, destination), 6000)
                    raw.tcpNoDelay = true
                    val socket =
                        ssl.socketFactory.createSocket(raw, address, destination, true) as SSLSocket
                    owned = remote?.attach(socket) ?: socket
                    own(current, owned)
                    socket.soTimeout = if (mode == "Remote") 45000 else 25000
                    socket.startHandshake()
                    socket.soTimeout = 25000
                    input = socket.inputStream
                    ready(current, socket.outputStream)
                }
                val active = owned
                lastMessageAt = SystemClock.elapsedRealtime()
                val monitor =
                    watchdog.scheduleWithFixedDelay(
                        {
                            if (
                                mode == "Bluetooth" &&
                                    enabled &&
                                    current == generation &&
                                    SystemClock.elapsedRealtime() - lastMessageAt > 25000
                            ) {
                                Log.w(
                                    "CodeLinkLink",
                                    "Bluetooth heartbeat timed out; closing stale socket",
                                )
                                try {
                                    active?.close()
                                } catch (_: Exception) {}
                            }
                        },
                        5,
                        5,
                        TimeUnit.SECONDS,
                    )
                try {
                    send(
                        JSONObject()
                            .put("type", "hello")
                            .put("deviceId", deviceId)
                            .put("name", android.os.Build.MODEL)
                            .put("key", readKey())
                            .put("code", code)
                            .put("pairingAttempt", pairingAttempt)
                    )
                    val stream = DataInputStream(input)
                    while (enabled && current == generation) {
                        val length = stream.readInt()
                        if (length < 2 || length > 1048576) throw IOException("消息长度无效")
                        val bytes = ByteArray(length)
                        stream.readFully(bytes)
                        lastMessageAt = SystemClock.elapsedRealtime()
                        if (current != generation || !enabled) break
                        val message = JSONObject(String(bytes, Charsets.UTF_8))
                        when (message.optString("type")) {
                            "welcome" -> {
                                val key = message.optString("key")
                                if (key.isNotEmpty()) storeKey(key)
                                retry = 0
                                listener.status(
                                    modeLabel() + " 已连接 · " + message.optString("host"),
                                    true,
                                )
                            }
                            "error" -> {
                                val error = message.optString("error")
                                if (
                                    message.optString("code") == "auth_expired" ||
                                        error.contains("\u6388\u6743\u5df2\u5931\u6548") ||
                                        error.contains("Device authorization expired")
                                ) {
                                    prefs.edit().remove("key").apply()
                                }
                                throw IOException(UiMessages.server(error))
                            }
                        }
                        listener.message(message)
                    }
                } finally {
                    monitor.cancel(true)
                }
            } catch (error: Exception) {
                if (enabled && current == generation) {
                    Log.w(
                        "CodeLinkLink",
                        mode +
                            " disconnected: " +
                            error.javaClass.simpleName +
                            ": " +
                            friendly(error),
                    )
                    listener.status("连接中断 · " + friendly(error), false)
                }
            } finally {
                synchronized(this) {
                    if (current == generation) {
                        connection = null
                        output = null
                    }
                }
                try {
                    owned?.close()
                } catch (_: Exception) {}
            }
            if (!enabled || current != generation) break
            retry++
            try {
                val delay = minOf(30000L, 1000L shl minOf(retry - 1, 5))
                Thread.sleep(delay + ThreadLocalRandom.current().nextLong(maxOf(1L, delay / 5)))
            } catch (_: InterruptedException) {}
        }
    }

    private fun pinnedTls(expected: String): SSLContext {
        val trust =
            object : X509TrustManager {
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

                override fun checkClientTrusted(chain: Array<X509Certificate>, auth: String) {
                    throw CertificateException("client")
                }

                override fun checkServerTrusted(chain: Array<X509Certificate>, auth: String) {
                    try {
                        if (
                            chain.isEmpty() ||
                                hex(
                                    MessageDigest.getInstance("SHA-256").digest(chain[0].encoded)
                                ) != expected
                        ) {
                            throw CertificateException("电脑证书与配对信息不符，请重新扫码")
                        }
                    } catch (error: CertificateException) {
                        throw error
                    } catch (error: Exception) {
                        throw CertificateException(error)
                    }
                }
            }
        return SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trust), SecureRandom())
        }
    }

    @Throws(Exception::class)
    fun send(message: JSONObject) {
        synchronized(lock) {
            val stream = output ?: throw IOException("尚未连接到电脑")
            val bytes = message.toString().toByteArray(Charsets.UTF_8)
            if (bytes.size > 1048576) throw IOException("输入过长")
            stream.writeInt(bytes.size)
            stream.write(bytes)
            stream.flush()
        }
    }

    @Throws(Exception::class)
    fun action(action: String, fields: JSONObject?): String {
        val message = fields ?: JSONObject()
        val id = UUID.randomUUID().toString()
        message.put("type", "action").put("action", action).put("id", id)
        send(message)
        return id
    }

    fun shutdown() {
        stop()
        watchdog.shutdownNow()
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias("CodeLinkDevice")) {
            val generator = KeyGenerator.getInstance("AES", "AndroidKeyStore")
            generator.init(
                KeyGenParameterSpec.Builder(
                        "CodeLinkDevice",
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            return generator.generateKey()
        }
        return (store.getEntry("CodeLinkDevice", null) as KeyStore.SecretKeyEntry).secretKey
    }

    private fun storeKey(key: String) = storeSecret("key", key)

    private fun readKey(): String = readSecret("key")

    private fun storeSecret(name: String, key: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val value =
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP) +
                ":" +
                Base64.encodeToString(
                    cipher.doFinal(key.toByteArray(Charsets.UTF_8)),
                    Base64.NO_WRAP,
                )
        prefs.edit().putString(name, value).apply()
    }

    private fun readSecret(name: String): String =
        try {
            val value = prefs.getString(name, "").orEmpty()
            if (value.isEmpty()) ""
            else {
                val parts = value.split(':')
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    secretKey(),
                    GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)),
                )
                String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
            }
        } catch (_: Exception) {
            ""
        }

    private fun remoteIdentity(): String {
        var identity = readSecret("remoteIdentity")
        if (identity.length != 64) {
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            identity = hex(bytes)
            storeSecret("remoteIdentity", identity)
        }
        return identity
    }

    fun remoteStatus(): JSONObject = (connection as? RemoteConnection)?.snapshot() ?: JSONObject()

    private fun friendly(error: Exception): String {
        val message = error.message ?: error.javaClass.simpleName
        return if (
            message.contains("Software caused connection abort") || message.contains("Broken pipe")
        )
            "蓝牙链路已中断，正在重连"
        else message
    }

    companion object {
        @JvmStatic
        fun hex(bytes: ByteArray): String = buildString {
            for (byte in bytes) append(String.format(Locale.ROOT, "%02x", byte.toInt() and 255))
        }
    }
}

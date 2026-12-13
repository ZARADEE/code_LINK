using System;
using System.IO;
using System.Linq;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Threading;
using System.Threading.Tasks;
using System.Windows;
using System.Windows.Automation;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Threading;
using QRCoder;

namespace CodeLink.Desktop;

internal sealed class PairDeviceWindow : Window
{
    private static Brush Paint(string color) => (Brush)new BrushConverter().ConvertFromString(color)!;
    private static TextBlock Label(string text, double size = 14, string color = "#252B2A") => new()
    {
        Text = text, FontSize = size, Foreground = Paint(color), TextWrapping = TextWrapping.Wrap,
        LineHeight = size * 1.65
    };
    private static Border Card(UIElement child, string background = "#FFFFFF") => new()
    {
        Child = child, Padding = new Thickness(18), CornerRadius = new CornerRadius(12),
        Background = Paint(background), BorderBrush = Paint("#E0E5D7"), BorderThickness = new Thickness(1)
    };
    private Button ActionButton(string text, string id = "", bool primary = false)
    {
        var button = new Button { Content = text, MinHeight = 44, FontSize = 14 };
        if (primary) button.Style = (Style)FindResource("PrimaryButton");
        if (id.Length > 0) AutomationProperties.SetAutomationId(button, id);
        return button;
    }
    private static void SetQr(Image image, string invitation)
    {
        using var generator = new QRCodeGenerator();
        using var data = generator.CreateQrCode(invitation, QRCodeGenerator.ECCLevel.M);
        using var png = new PngByteQRCode(data);
        var bitmap = new BitmapImage();
        bitmap.BeginInit(); bitmap.StreamSource = new MemoryStream(png.GetGraphic(8));
        bitmap.CacheOption = BitmapCacheOption.OnLoad; bitmap.EndInit(); image.Source = bitmap;
    }

    public PairDeviceWindow(Window owner, Func<string, string, string> invitation,
        Func<bool, Task> enableLan, Func<Action<string>, CancellationToken, Task<string>> connectUsb,
        Func<int> onlineCount, Func<string> bluetoothStatus, Func<string[]> bluetoothDevices, Func<Task> refreshPairing,
        Func<bool, Task> enableRemote, Func<System.Text.Json.Nodes.JsonNode?> remoteState)
    {
        Owner = owner; Title = "添加新设备"; Width = 610; Height = 770;
        FontFamily = owner.FontFamily; Language = owner.Language;
        MinWidth = 480; MinHeight = 460; MaxHeight = SystemParameters.WorkArea.Height;
        Height = Math.Min(Height, SystemParameters.WorkArea.Height * .92);
        WindowStartupLocation = WindowStartupLocation.CenterOwner; Background = Paint("#F7F6F2");
        var lifetime = new CancellationTokenSource();
        var root = new Grid { Margin = new Thickness(28, 22, 28, 22) };
        foreach (var height in new[] { GridLength.Auto, GridLength.Auto, new GridLength(1, GridUnitType.Star), GridLength.Auto })
            root.RowDefinitions.Add(new RowDefinition { Height = height });
        Content = root;
        var heading = new StackPanel(); heading.Children.Add(Label("添加新设备", 24));
        heading.Children.Add(Label("在手机打开 Code Link，扫描配对码", 13, "#68735F")); root.Children.Add(heading);
        var tabs = new System.Windows.Controls.Primitives.UniformGrid { Columns = 4 };
        var tabBorder = Card(tabs, "#EDF0E5"); tabBorder.Padding = new Thickness(4);
        tabBorder.Margin = new Thickness(0, 20, 0, 18); Grid.SetRow(tabBorder, 1); root.Children.Add(tabBorder);
        var tabButtons = new[] { "远程", "USB", "蓝牙", "局域网" }.Select((text, index) => ActionButton(text,
            index == 2 ? "PairBluetooth" : "PairMode" + index)).ToArray();
        foreach (var button in tabButtons) { button.BorderThickness = new Thickness(0); button.Margin = new Thickness(2); tabs.Children.Add(button); }
        var content = new StackPanel();
        var scroll = new ScrollViewer { Content = content, VerticalScrollBarVisibility = ScrollBarVisibility.Auto,
            HorizontalScrollBarVisibility = ScrollBarVisibility.Disabled, Padding = new Thickness(0, 0, 3, 0) };
        Grid.SetRow(scroll, 2); root.Children.Add(scroll);
        var explanation = Label("", 13, "#536246"); content.Children.Add(Card(explanation, "#F0F4E9"));
        var remotePanel = new StackPanel { Margin = new Thickness(0, 18, 0, 0) };
        var usbPanel = new StackPanel { Margin = new Thickness(0, 18, 0, 0) };
        var localPanel = new StackPanel { Margin = new Thickness(0, 18, 0, 0) };
        content.Children.Add(remotePanel); content.Children.Add(usbPanel); content.Children.Add(localPanel);
        var status = Label("", 13, "#A33F35"); status.Margin = new Thickness(0, 12, 0, 0); content.Children.Add(status);
        void Error(Exception error) { status.Text = error.Message; status.Foreground = Paint("#A33F35"); }
        void Copied() { status.Text = "邀请链接已复制"; status.Foreground = Paint("#536246"); }

        var remoteStatus = Label("", 13, "#536246"); AutomationProperties.SetAutomationId(remoteStatus, "PairRemoteStatus");
        var remoteQr = new Image { Width = 212, Height = 212 };
        RenderOptions.SetBitmapScalingMode(remoteQr, BitmapScalingMode.NearestNeighbor);
        var remoteQrFrame = Card(remoteQr); remoteQrFrame.HorizontalAlignment = HorizontalAlignment.Center;
        var placeholderText = Label("远程连接已关闭", 17, "#647154"); placeholderText.VerticalAlignment = VerticalAlignment.Center;
        placeholderText.HorizontalAlignment = HorizontalAlignment.Center;
        var remotePlaceholder = Card(placeholderText, "#EDF1E5"); remotePlaceholder.MinHeight = 150;
        var remoteToggle = ActionButton("开启远程连接", "PairRemoteToggle", true);
        var remoteCopy = ActionButton("复制邀请链接"); var remoteRefresh = ActionButton("刷新配对码", "PairRemoteRefresh");
        var remoteActions = new Grid { Margin = new Thickness(0, 12, 0, 0) };
        remoteActions.ColumnDefinitions.Add(new ColumnDefinition()); remoteActions.ColumnDefinitions.Add(new ColumnDefinition());
        remoteActions.Children.Add(remoteCopy); remoteActions.Children.Add(remoteRefresh);
        remoteCopy.Margin = new Thickness(0, 0, 5, 0); remoteRefresh.Margin = new Thickness(5, 0, 0, 0); Grid.SetColumn(remoteRefresh, 1);
        var remoteInvite = new TextBox { IsReadOnly = true, TextWrapping = TextWrapping.Wrap, FontSize = 12,
            MaxHeight = 100, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
        AutomationProperties.SetAutomationId(remoteInvite, "PairRemoteInvitation");
        var remoteDetails = new Expander { Header = "邀请链接", Content = remoteInvite, Margin = new Thickness(0, 12, 0, 0) };
        remotePanel.Children.Add(remoteQrFrame); remotePanel.Children.Add(remotePlaceholder);
        remoteStatus.Margin = new Thickness(0, 12, 0, 12); remotePanel.Children.Add(remoteStatus);
        remotePanel.Children.Add(remoteToggle); remotePanel.Children.Add(remoteActions); remotePanel.Children.Add(remoteDetails);
        var relayNote = Label("优先直连，必要时使用公共中继。", 12, "#68735F"); relayNote.Margin = new Thickness(0, 12, 0, 0); remotePanel.Children.Add(relayNote);
        remoteCopy.Click += (_, _) => { Clipboard.SetText(remoteInvite.Text); Copied(); };
        void RefreshRemote()
        {
            var remote = remoteState(); var enabled = remote.B("enabled"); var ready = enabled && remote.B("relayOnline");
            remoteToggle.Content = enabled ? "关闭远程连接" : "开启远程连接";
            remoteToggle.Style = enabled ? (Style)FindResource(typeof(Button)) : (Style)FindResource("PrimaryButton");
            remoteStatus.Text = remote.S("state") == "error" ? remote.S("error") : !enabled ? "开启后生成配对码" : ready ? "用手机扫描上方二维码" : "正在连接远程网络…";
            remoteQrFrame.Visibility = remoteActions.Visibility = remoteDetails.Visibility = ready ? Visibility.Visible : Visibility.Collapsed;
            remotePlaceholder.Visibility = ready ? Visibility.Collapsed : Visibility.Visible;
            placeholderText.Text = enabled ? "正在准备配对码…" : "远程连接已关闭";
            if (!ready) return;
            var value = invitation("127.0.0.1", "Remote"); if (value == remoteInvite.Text) return;
            remoteInvite.Text = value; SetQr(remoteQr, value);
        }
        remoteToggle.Click += async (_, _) =>
        {
            remoteToggle.IsEnabled = false; status.Text = "";
            try { await enableRemote(!remoteState().B("enabled")); RefreshRemote(); }
            catch (Exception error) { Error(error); } finally { remoteToggle.IsEnabled = true; }
        };
        remoteRefresh.Click += async (_, _) =>
        {
            remoteRefresh.IsEnabled = false;
            try { await refreshPairing(); RefreshRemote(); }
            catch (Exception error) { Error(error); } finally { remoteRefresh.IsEnabled = true; }
        };

        var usbSteps = new StackPanel();
        foreach (var step in new[] { "1   用数据线连接手机并解锁", "2   开启 USB 调试，允许这台电脑", "3   保持手机 Code Link 应用运行" })
        { var label = Label(step); label.Margin = new Thickness(0, 5, 0, 5); usbSteps.Children.Add(label); }
        usbPanel.Children.Add(Card(usbSteps));
        var usb = ActionButton("USB 一键连接", "PairUsbConnect", true); usb.Margin = new Thickness(0, 16, 0, 0); usbPanel.Children.Add(usb);
        var usbStatus = Label("等待 USB 连接", 13, "#536246"); usbStatus.Margin = new Thickness(0, 12, 0, 0);
        AutomationProperties.SetAutomationId(usbStatus, "PairUsbStatus"); usbPanel.Children.Add(usbStatus);
        var help = new Expander { Header = "连接遇到问题", Margin = new Thickness(0, 16, 0, 0),
            Content = Label("找不到设备：确认数据线支持传输，检查 USB 接口。\n未授权：解锁手机并允许 USB 调试。\n设备离线：重新插拔数据线。\n多台设备：首次配对先只保留一台 USB 设备。\n找不到应用：先安装 Android APK。", 13, "#68735F") };
        usbPanel.Children.Add(help);
        var addresses = NetworkInterface.GetAllNetworkInterfaces()
            .Where(n => n.OperationalStatus == OperationalStatus.Up && n.NetworkInterfaceType != NetworkInterfaceType.Loopback)
            .SelectMany(n => n.GetIPProperties().UnicastAddresses)
            .Where(a => a.Address.AddressFamily == AddressFamily.InterNetwork && !a.Address.ToString().StartsWith("169.254"))
            .Select(a => a.Address.ToString()).Distinct().ToArray();
        var combo = new ComboBox { ItemsSource = new[] { "USB", "蓝牙" }.Concat(addresses).ToArray(), SelectedIndex = 0,
            FontSize = 14, Padding = new Thickness(10), Margin = new Thickness(0, 0, 0, 12) };
        AutomationProperties.SetAutomationId(combo, "PairTransport"); localPanel.Children.Add(combo);
        var bluetoothInfo = Label("", 13, "#536246"); bluetoothInfo.Margin = new Thickness(0, 0, 0, 12);
        AutomationProperties.SetAutomationId(bluetoothInfo, "PairBluetoothStatus"); localPanel.Children.Add(bluetoothInfo);
        var qr = new Image { Width = 196, Height = 196, Margin = new Thickness(0, 0, 0, 12) };
        RenderOptions.SetBitmapScalingMode(qr, BitmapScalingMode.NearestNeighbor); localPanel.Children.Add(qr);
        var invite = new TextBox { IsReadOnly = true, TextWrapping = TextWrapping.Wrap, FontSize = 12,
            MaxHeight = 100, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
        AutomationProperties.SetAutomationId(invite, "PairInvitation");
        var inviteDetails = new Expander { Header = "邀请链接", Content = invite, Margin = new Thickness(0, 12, 0, 0) };
        var localActions = new Grid(); localActions.ColumnDefinitions.Add(new ColumnDefinition()); localActions.ColumnDefinitions.Add(new ColumnDefinition());
        var copy = ActionButton("复制配对信息"); var refresh = ActionButton("刷新配对码", "PairRefresh");
        copy.Margin = new Thickness(0, 0, 5, 0); refresh.Margin = new Thickness(5, 0, 0, 0); Grid.SetColumn(refresh, 1);
        localActions.Children.Add(copy); localActions.Children.Add(refresh); localPanel.Children.Add(localActions); localPanel.Children.Add(inviteDetails);
        var bluetoothHelp = Label("先在两端系统设置中完成蓝牙配对，再在手机选择这台电脑。已通过 USB 配对的设备可直接切换蓝牙。", 13, "#68735F");
        bluetoothHelp.Margin = new Thickness(0, 12, 0, 0); localPanel.Children.Add(bluetoothHelp);
        void RefreshBluetooth()
        {
            var devices = bluetoothDevices(); bluetoothInfo.Text = "电脑蓝牙服务：" + bluetoothStatus() + "\n" +
                (devices.Length == 0 ? "尚无通过蓝牙连接的设备。" : "蓝牙已连接 · " + string.Join("、", devices));
        }
        void RefreshInvitation()
        {
            var value = invitation(combo.SelectedIndex < 2 ? "127.0.0.1" : (string)combo.SelectedItem,
                combo.SelectedIndex == 1 ? "Bluetooth" : combo.SelectedIndex == 0 ? "USB" : "Wi-Fi");
            if (value == invite.Text) return; invite.Text = value; SetQr(qr, value);
        }
        int mode = 0;
        void ShowMode(int index)
        {
            mode = index; status.Text = "";
            for (var i = 0; i < tabButtons.Length; i++)
            {
                tabButtons[i].Background = Paint(i == index ? "#FFFFFF" : "Transparent");
                tabButtons[i].Foreground = Paint(i == index ? "#35432D" : "#68735F");
                tabButtons[i].FontWeight = i == index ? FontWeights.SemiBold : FontWeights.Normal;
            }
            explanation.Text = index switch
            {
                0 => "手机与电脑无需处于同一网络。配对后自动选择直连或中继。",
                1 => "通过数据线连接。完成首次配对后，设备会自动保存。",
                2 => "开启双方蓝牙，在手机选择已配对的电脑。",
                _ => "手机与电脑连接同一网络，选择电脑的可达地址后扫码。"
            };
            remotePanel.Visibility = index == 0 ? Visibility.Visible : Visibility.Collapsed;
            usbPanel.Visibility = index == 1 ? Visibility.Visible : Visibility.Collapsed;
            localPanel.Visibility = index >= 2 ? Visibility.Visible : Visibility.Collapsed;
            bluetoothInfo.Visibility = bluetoothHelp.Visibility = index == 2 ? Visibility.Visible : Visibility.Collapsed;
            if (index == 1 && combo.SelectedIndex != 0) combo.SelectedIndex = 0;
            if (index == 2 && combo.SelectedIndex != 1) combo.SelectedIndex = 1;
            if (index == 3 && combo.SelectedIndex < 2)
            {
                if (addresses.Length > 0) combo.SelectedIndex = 2;
                else { localPanel.Visibility = Visibility.Collapsed; status.Text = "未找到可用的局域网地址"; }
            }
            scroll.ScrollToTop();
        }
        for (var i = 0; i < tabButtons.Length; i++) { var index = i; tabButtons[i].Click += (_, _) => ShowMode(index); }
        combo.SelectionChanged += async (_, _) =>
        {
            var index = combo.SelectedIndex == 0 ? 1 : combo.SelectedIndex == 1 ? 2 : 3;
            if (mode != index) ShowMode(index); RefreshBluetooth();
            try { if (combo.SelectedIndex > 1) await enableLan(true); RefreshInvitation(); }
            catch (Exception error) { Error(error); }
        };
        copy.Click += (_, _) => { Clipboard.SetText(invite.Text); Copied(); };
        refresh.Click += async (_, _) =>
        {
            refresh.IsEnabled = false;
            try { await refreshPairing(); RefreshInvitation(); }
            catch (Exception error) { Error(error); } finally { refresh.IsEnabled = true; }
        };
        usb.Click += async (_, _) =>
        {
            usb.IsEnabled = false; usbStatus.Foreground = Paint("#536246");
            try { usbStatus.Text = await connectUsb(message => usbStatus.Text = message, lifetime.Token); }
            catch (OperationCanceledException) when (lifetime.IsCancellationRequested) { }
            catch (TimeoutException) { usbStatus.Text = "USB 操作超时。解锁手机并确认授权后重试。"; usbStatus.Foreground = Paint("#A33F35"); }
            catch (Exception error) { usbStatus.Text = error.Message; usbStatus.Foreground = Paint("#A33F35"); }
            finally { usb.IsEnabled = true; if (!lifetime.IsCancellationRequested) RefreshInvitation(); }
        };
        var footer = new DockPanel { Margin = new Thickness(0, 18, 0, 0) }; Grid.SetRow(footer, 3); root.Children.Add(footer);
        var done = ActionButton("完成", "PairDone"); done.Click += (_, _) => Close();
        DockPanel.SetDock(done, Dock.Right); footer.Children.Add(done);
        var online = Label("", 12, "#68735F"); online.VerticalAlignment = VerticalAlignment.Center; footer.Children.Add(online);
        var timer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(1) };
        void RefreshStatus() { online.Text = "已连接设备 · " + onlineCount(); RefreshRemote(); if (mode == 2) RefreshBluetooth(); }
        timer.Tick += (_, _) => RefreshStatus(); Loaded += (_, _) => { RefreshStatus(); timer.Start(); };
        Closed += (_, _) => { timer.Stop(); lifetime.Cancel(); };
        RefreshInvitation(); RefreshBluetooth(); ShowMode(0);
    }
}

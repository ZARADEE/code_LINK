using System;
using System.IO;
using System.Linq;
using System.Text.Json.Nodes;
using System.Runtime.InteropServices;
using System.Threading.Tasks;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Threading;
using System.Windows.Data;
using System.Collections.Generic;
using System.Text.Json;

namespace CodeLink.Desktop;

public partial class MainWindow
{
    private string page="home",presentationSignature="",homeAlertSession="";
    private DispatcherTimer? artTimer;
    private string sessionFilter="all";
    private string sessionViewSignature="";
    private bool quickConnecting;
    private static string DeviceIcon(JsonNode? device)=>device.S("deviceType") switch{"phone"=>"phone","tablet"=>"tablet",_=>"device"};
    private static string DevicePolicy(JsonNode? device)=>device.S("connectionSelection","Auto") switch{"USB"=>"固定 USB","Remote"=>"固定远程","Wi-Fi"=>"固定局域网","Bluetooth"=>"固定蓝牙",_=>"自动选择"};
    private string RemoteSummary()
    {
        var remote=state?["remote"];
        if(!remote.B("enabled"))return "远程连接已关闭";
        if(remote.S("error").Length>0)return "远程连接异常 · "+UiMessages.Server(remote.S("error"));
        if(remote.B("relayOnline"))return "远程入口已就绪";
        return "正在准备远程连接";
    }
    private readonly Dictionary<string,string> desktopGroups=new();
    private string GroupPath=>Path.Combine(Environment.GetEnvironmentVariable("CODELINK_DATA_DIR")??Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"Code Link"),"desktop-groups.json");
    private static Brush Paint(string color)=>(Brush)new BrushConverter().ConvertFromString(color)!;
    private void InitializePresentation()
    {
        HostName.Text=Environment.MachineName;
        if(File.Exists(GroupPath))try{foreach(var pair in JsonSerializer.Deserialize<Dictionary<string,string>>(File.ReadAllText(GroupPath))??new())desktopGroups[pair.Key]=pair.Value;}catch(JsonException){}
        try
        {
            var file=Path.Combine(AppContext.BaseDirectory,"assets/home-painting.png");
            if(Random.Shared.Next(2)==0&&File.Exists(file))HomeArtwork.Frame=new BitmapImage(new Uri(file));
            else
            {
                var gif=new GifBitmapDecoder(new Uri(Path.Combine(AppContext.BaseDirectory,"assets/startup.gif")),BitmapCreateOptions.PreservePixelFormat,BitmapCacheOption.OnLoad);
                HomeArtwork.IsAnimation=true;
                var frame=0;HomeArtwork.Frame=gif.Frames[0];artTimer=new DispatcherTimer{Interval=TimeSpan.FromMilliseconds(120)};
                artTimer.Tick+=(_,_)=>{if(IsVisible&&page=="home")HomeArtwork.Frame=gif.Frames[frame++%gif.Frames.Count];};artTimer.Start();
            }
            HomeArtPanel.SizeChanged+=(_,_)=>HomeArtPanel.Clip=new RectangleGeometry(new Rect(0,0,HomeArtPanel.ActualWidth,HomeArtPanel.ActualHeight),15,15);
        }
        catch(IOException){HomeAlertDetail.Text="图片资源暂不可用";}
    }
    private void NavigatePage(object sender,RoutedEventArgs e)=>ShowPage((sender as FrameworkElement)?.Tag?.ToString()??"workspace");
    private void ShowPage(string target)
    {
        page=target;HomePage.Visibility=target=="home"?Visibility.Visible:Visibility.Collapsed;WorkspaceShell.Visibility=target=="home"?Visibility.Collapsed:Visibility.Visible;
        WorkPage.Visibility=target=="workspace"?Visibility.Visible:Visibility.Collapsed;DevicesPage.Visibility=target=="devices"?Visibility.Visible:Visibility.Collapsed;ActivityPage.Visibility=target=="activity"?Visibility.Visible:Visibility.Collapsed;SettingsPage.Visibility=target=="settings"?Visibility.Visible:Visibility.Collapsed;
        PageLabel.Text="我的工作空间   /   "+(target switch{"devices"=>"设备","activity"=>"消息","settings"=>"设置",_=>"工作台"});
        foreach(var nav in new[]{NavWorkspace,NavDevices,NavActivity,NavSettings}){var active=nav.Tag?.ToString()==target;nav.Background=Paint(active?"#E2E7D7":"Transparent");nav.Foreground=Paint(active?"#4E6142":"#7F8976");}
        presentationSignature="";RenderPresentation();
    }
    private void UpdateRecentDevices()
    {
        var old=(RecentDevices.SelectedItem as Item)?.Id;
        RecentDevices.ItemsSource=DeviceList.ItemsSource;RecentDevices.SelectedItem=RecentDevices.Items.Cast<Item>().FirstOrDefault(d=>d.Id==old)??RecentDevices.Items.Cast<Item>().FirstOrDefault();
        HomeEmpty.Visibility=RecentDevices.Items.Count==0?Visibility.Visible:Visibility.Collapsed;UpdateQuickConnect();
    }
    private void SelectRecentDevice(object sender,SelectionChangedEventArgs e)=>UpdateQuickConnect();
    private void UpdateQuickConnect()
    {
        if(RecentDevices.SelectedItem is not Item item){QuickConnectButton.Content="添加设备  →";return;}
        var d=state?["devices"]?.AsArray().FirstOrDefault(d=>d.S("id")==item.Id);
        QuickConnectButton.Content=d.B("online")?"进入工作台  →":"快速重连  →";
        if(!quickConnecting)HomeConnectionStatus.Text=d.B("online")?"已连接 · "+UiMessages.Server(d.S("transport")):RemoteSummary()+" · 等待设备连接";
    }
    private async void QuickConnect(object sender,RoutedEventArgs e)
    {
        if(RecentDevices.SelectedItem is not Item device){PairDevice(sender,e);return;}
        if(quickConnecting)return;
        DeviceList.SelectedItem=DeviceList.Items.Cast<Item>().FirstOrDefault(d=>d.Id==device.Id);
        var online=state?["devices"]?.AsArray().Any(d=>d.S("id")==device.Id&&d.B("online"))==true;
        if(!online)
        {
            var saved=state?["devices"]?.AsArray().FirstOrDefault(d=>d.S("id")==device.Id);
            var selection=saved.S("connectionSelection","Auto");
            quickConnecting=true;QuickConnectButton.IsEnabled=false;HomeConnectionStatus.Text="正在准备连接…";
            try
            {
                if(selection is "Auto" or "Remote")await client.Action("remoteAccess",new{enabled=true});
                if(selection is "Auto" or "USB")await RefreshUsbMappings();
                for(var i=0;i<70;i++)
                {
                    online=state?["devices"]?.AsArray().Any(d=>d.S("id")==device.Id&&d.B("online"))==true;
                    if(online)break;
                    HomeConnectionStatus.Text=DevicePolicy(saved)+" · 等待 "+device.Name+" 连接";
                    await Task.Delay(500);
                }
                if(!online)Footer.Text=DevicePolicy(saved)+" · 请在该设备打开 Code Link，查看连接详情。";
            }
            catch(Exception error){Footer.Text=HomeConnectionStatus.Text="重连失败 · "+UiMessages.Server(error.Message);}
            finally{quickConnecting=false;QuickConnectButton.IsEnabled=true;UpdateQuickConnect();}
        }
        if(online)ShowPage("workspace");
    }
    private void RefreshDevices(object sender,RoutedEventArgs e){UpdateQuickConnect();RenderPresentation();}
    private void OpenHomeAlert(object sender,RoutedEventArgs e)
    {
        ShowPage("workspace");if(homeAlertSession.Length==0)return;selected=homeAlertSession;externalSelection=null;RenderOutput();UpdateMappingButton();_=Run(()=>client.Watch(selected));
    }
    private void RenderPresentation()
    {
        if(state is null)return;
        var sessions=state["sessions"]!.AsArray();var devices=state["devices"]!.AsArray();
        RefreshSessionPresentation();
        var pending=sessions.FirstOrDefault(s=>s.S("status") is "approval" or "input")??sessions.FirstOrDefault(s=>s.S("status") is "completed" or "failed")??sessions.FirstOrDefault();
        homeAlertSession=pending.S("id");HomeAlertTitle.Text=pending is null?"尚无待处理任务":pending.S("name");HomeAlertDetail.Text=pending is null?"":Status(pending.S("status"));
        RemoteSetting.IsChecked=state["remote"].B("enabled");LanSetting.IsChecked=state.B("lan");RemoteSettingStatus.Text=RemoteSummary();TransportSettingStatus.Text="USB 自动检测 · 蓝牙 "+UiMessages.Server(state.S("bluetooth"));UpdateQuickConnect();
        var signature=page+devices.ToJsonString()+string.Join("|",sessions.Select(s=>s.S("id")+s.S("name")+s.S("status")+s?["devices"]?.ToJsonString()));
        if(signature==presentationSignature)return;presentationSignature=signature;
        RenderDeviceTiles();
        if(page=="devices")
        {
            DeviceCards.Children.Clear();foreach(var d in devices)
            {
                var id=d.S("id");var panel=new StackPanel();var heading=new DockPanel();heading.Children.Add(new UiIcon{Kind=DeviceIcon(d),Width=30,Height=30,Margin=new Thickness(0,0,13,0)});var names=new StackPanel();names.Children.Add(Label(d.S("name"),15));names.Children.Add(Label(d.B("online")?"● 已连接 · "+UiMessages.Server(d.S("transport")):"○ 已配对 · 未连接",11,"#718162"));heading.Children.Add(names);panel.Children.Add(heading);
                var details=new System.Windows.Controls.Primitives.UniformGrid{Columns=3,Margin=new Thickness(0,18,0,18)};
                foreach(var (value,label) in new[]{(DevicePolicy(d),"连接策略"),(sessions.Count(s=>s?["devices"] is JsonArray ids&&ids.Any(v=>v?.ToString()==id))+" 个终端","终端访问"),(sessions.Any(s=>s.S("controller")==id)?"可控制":"只读","操作权限")})
                {var column=new StackPanel();column.Children.Add(Label(value,11,"#627451"));column.Children.Add(Label(label,10,"#7A846D"));details.Children.Add(column);}
                panel.Children.Add(new Border{Child=details,BorderBrush=Paint("#E3E7DC"),BorderThickness=new Thickness(0,1,0,1)});
                var row=new StackPanel{Orientation=Orientation.Horizontal,Margin=new Thickness(0,15,0,0)};
                row.Children.Add(ActionButton(d.B("online")?"管理映射":"重连",()=>{DeviceList.SelectedItem=DeviceList.Items.Cast<Item>().FirstOrDefault(x=>x.Id==id);RecentDevices.SelectedItem=RecentDevices.Items.Cast<Item>().FirstOrDefault(x=>x.Id==id);if(d.B("online")){ShowPage("workspace");OpenMapping(this,new());}else QuickConnect(QuickConnectButton,new());}));
                row.Children.Add(ActionButton("移除配对",async()=>{if(MessageBox.Show(this,"移除后需要重新配对。",d.S("name"),MessageBoxButton.OKCancel)==MessageBoxResult.OK)await Run(()=>client.Action("revoke",new{deviceId=id}));}));panel.Children.Add(row);
                DeviceCards.Children.Add(Card(panel,405));
            }
            if(devices.Count==0)DeviceCards.Children.Add(Label("尚无配对设备",14,"#8B987B"));
        }
        if(page=="activity")
        {
            ActivityCards.Children.Clear();foreach(var s in sessions.Where(s=>s.S("status") is "approval" or "input" or "completed" or "failed"))
            {
                var id=s.S("id");var p=new StackPanel();p.Children.Add(Label(s.S("name"),13));p.Children.Add(Label(Status(s.S("status"))+" · "+s.S("cwd"),11,"#7A846D"));var action=ActionButton("查看终端  →",()=>{selected=id;externalSelection=null;ShowPage("workspace");RenderOutput();UpdateMappingButton();_=Run(()=>client.Watch(id));});action.FontSize=11;action.MinHeight=28;action.HorizontalAlignment=HorizontalAlignment.Left;p.Children.Add(action);var row=new DockPanel();row.Children.Add(new UiIcon{Kind=s.S("status") is "approval" or "input"?"shield":"check",Width=25,Height=25,Margin=new Thickness(0,0,15,0)});row.Children.Add(p);ActivityCards.Children.Add(Card(row));
            }
            if(ActivityCards.Children.Count==0)ActivityCards.Children.Add(Label("暂无消息",14,"#8B987B"));
        }
    }
    private static TextBlock Label(string text,int size,string color="#252B2A")=>new(){Text=text,FontSize=size,Foreground=Paint(color),TextWrapping=TextWrapping.Wrap,Margin=new Thickness(0,0,0,10)};
    private static Border Card(UIElement content,double width=double.NaN)=>new(){Child=content,Width=width,Padding=new Thickness(22),Margin=new Thickness(0,0,16,16),Background=Brushes.White,CornerRadius=new CornerRadius(12),BorderBrush=Paint("#E3E7DC"),BorderThickness=new Thickness(1)};
    private static Button ActionButton(string text,Action action){var b=new Button{Content=text,Margin=new Thickness(0,0,8,0)};b.Click+=(_,_)=>action();return b;}
    private void RefreshSessionPresentation()
    {
        var sessions=state?["sessions"]?.AsArray();var commands=state?["commands"]?.AsArray();
        foreach(var item in externalItems)
        {
            var s=item.SessionId is {} id?sessions?.FirstOrDefault(s=>s.S("id")==id):sessions?.FirstOrDefault(s=>s.S("observedWindowHandle")==item.Process.WindowHandle.ToString()&&s.S("observedProcessId")==item.Process.ProcessId.ToString());
            var command=commands?.FirstOrDefault(c=>c.S("key")==item.Process.Id||c.S("sessionId")==item.SessionId&&item.SessionId is not null);
            var status=s.S("status",command.S("status","unknown"));
            item.Present(status,desktopGroups.GetValueOrDefault(item.Key,"B"));
        }
        var view=CollectionViewSource.GetDefaultView(ExternalProcessList.ItemsSource);
        var filterSignature=sessionFilter+string.Join("|",externalItems.Select(i=>i.Key+i.Group));
        if(view is not null&&filterSignature!=sessionViewSignature){sessionViewSignature=filterSignature;view.Filter=value=>value is ExternalItem item&&(sessionFilter=="all"||item.Group==sessionFilter);view.Refresh();}
        var total=externalItems.Count;
        var batch=externalItems.Where(i=>i.Group=="B").ToArray();var done=batch.Count(i=>i.StateLabel=="● "+Status("completed"));
        BatchSummary.Text=done+" / "+batch.Length;BatchProgress.Maximum=Math.Max(1,batch.Length);BatchProgress.Value=done;
        SessionCount.Text=total+" SESSIONS";WorkspaceCaption.Text=Environment.MachineName+" · "+total+" 个终端";
        TerminalBadge.Text=Current is {} active?Status(active.S("status")):ExternalProcessList.SelectedItem is ExternalItem selectedItem?selectedItem.StateLabel:"";
        foreach(var button in new[]{FilterAll,FilterA,FilterB}){button.Background=Paint(button.Tag?.ToString()==sessionFilter?"White":"Transparent");button.Foreground=Paint("#5C6E4E");}
    }
    private void FilterSessions(object sender,RoutedEventArgs e){sessionFilter=((Button)sender).Tag.ToString()!;RefreshSessionPresentation();}
    private void LatestOutput(object sender,RoutedEventArgs e)=>Output.ScrollToEnd();
    private void ExpandTerminal(object sender,RoutedEventArgs e)
    {
        var box=new TextBox{Text=Output.Text,IsReadOnly=true,Background=Paint("#252C29"),Foreground=Paint("#D9DFD1"),FontFamily=new FontFamily("Cascadia Mono,Consolas"),FontSize=14,Padding=new Thickness(24),VerticalScrollBarVisibility=ScrollBarVisibility.Auto,HorizontalScrollBarVisibility=ScrollBarVisibility.Auto};
        var full=new Window{Owner=this,Title=SessionTitle.Text,Content=box,WindowState=WindowState.Maximized,Background=Background};
        full.KeyDown+=(_,key)=>{if(key.Key==System.Windows.Input.Key.Escape)full.Close();};
        var timer=new DispatcherTimer{Interval=TimeSpan.FromMilliseconds(300)};
        timer.Tick+=(_,_)=>{if(box.Text!=Output.Text){var follow=box.VerticalOffset>=box.ExtentHeight-box.ViewportHeight-30;box.Text=Output.Text;if(follow)box.ScrollToEnd();}};
        full.Closed+=(_,_)=>timer.Stop();timer.Start();full.ShowDialog();
    }
    private void TerminalOptions(object sender,RoutedEventArgs e)
    {
        if(ExternalProcessList.SelectedItem is not ExternalItem item)return;
        var menu=new ContextMenu();foreach(var group in new[]{"A","B"})
        {
            var entry=new MenuItem{Header=group=="A"?"A · 单项":"B · 整组",IsCheckable=true,IsChecked=item.Group==group};
            entry.Click+=(_,_)=>{desktopGroups[item.Key]=group;Directory.CreateDirectory(Path.GetDirectoryName(GroupPath)!);File.WriteAllText(GroupPath,JsonSerializer.Serialize(desktopGroups));RefreshSessionPresentation();};menu.Items.Add(entry);
        }
        menu.PlacementTarget=(Button)sender;menu.IsOpen=true;
    }
    private void RenderDeviceTiles()
    {
        PairedDeviceTiles.Children.Clear();var devices=state?["devices"]?.AsArray();if(devices is null)return;
        foreach(var device in devices)
        {
            var id=device.S("id");var row=new DockPanel();var icon=new UiIcon{Kind=DeviceIcon(device),Width=22,Height=22,Margin=new Thickness(0,0,12,0)};row.Children.Add(icon);
            var action=ActionButton(device.B("online")?"管理映射":"重连",()=>{DeviceList.SelectedItem=DeviceList.Items.Cast<Item>().FirstOrDefault(i=>i.Id==id);RecentDevices.SelectedItem=RecentDevices.Items.Cast<Item>().FirstOrDefault(i=>i.Id==id);if(device.B("online"))OpenMapping(this,new());else QuickConnect(QuickConnectButton,new());});
            action.FontSize=10;action.MinHeight=28;action.Padding=new Thickness(9,5,9,5);DockPanel.SetDock(action,Dock.Right);row.Children.Add(action);
            var words=new StackPanel();words.Children.Add(Label(device.S("name"),11));words.Children.Add(new TextBlock{Text=device.B("online")?"● 已连接":"○ 已配对 · 未连接",FontSize=10,Foreground=Paint("#738461")});row.Children.Add(words);
            var card=Card(row,260);card.Padding=new Thickness(12,8,12,8);card.Margin=new Thickness(0,0,12,0);PairedDeviceTiles.Children.Add(card);
        }
        var add=ActionButton("＋  添加设备",()=>PairDevice(this,new()));add.Width=150;add.MinHeight=52;add.Background=Brushes.Transparent;PairedDeviceTiles.Children.Add(add);
    }
    private void OpenMapping(object sender,RoutedEventArgs e)
    {
        if(ExternalProcessList.SelectedItem is not ExternalItem&&Current is null){Footer.Text="请先选择终端";return;}
        var dialog=new Window{Owner=this,Title="映射终端",Width=520,Height=470,MinHeight=350,WindowStartupLocation=WindowStartupLocation.CenterOwner,Background=Background};
        var grid=new Grid{Margin=new Thickness(28)};grid.RowDefinitions.Add(new RowDefinition{Height=GridLength.Auto});grid.RowDefinitions.Add(new RowDefinition());grid.RowDefinitions.Add(new RowDefinition{Height=GridLength.Auto});dialog.Content=grid;
        var heading=new StackPanel();heading.Children.Add(Label("映射终端",22));heading.Children.Add(Label(SessionTitle.Text,13,"#718162"));grid.Children.Add(heading);
        var list=new ListBox{Margin=new Thickness(0,14,0,20)};Grid.SetRow(list,1);grid.Children.Add(list);
        list.ItemsSource=DeviceList.ItemsSource;list.SelectedItem=DeviceList.SelectedItem;list.SelectionChanged+=(_,_)=>DeviceList.SelectedItem=list.SelectedItem;
        var footer=new DockPanel();Grid.SetRow(footer,2);grid.Children.Add(footer);
        var connect=ActionButton("添加设备",()=>{dialog.Close();PairDevice(this,new());});footer.Children.Add(connect);
        var map=ActionButton(MapMobileButton.Content?.ToString()??"映射到移动端",()=>{MapControl(this,new());dialog.Close();});map.Style=(Style)FindResource("PrimaryButton");map.IsEnabled=MapMobileButton.IsEnabled;DockPanel.SetDock(map,Dock.Right);footer.Children.Insert(0,map);
        list.SelectionChanged+=(_,_)=>{UpdateMappingButton();map.Content=MapMobileButton.Content;map.IsEnabled=MapMobileButton.IsEnabled;};dialog.ShowDialog();
    }
    private async void ChangeRemoteSetting(object sender,RoutedEventArgs e)=>await Run(()=>client.Action("remoteAccess",new{enabled=RemoteSetting.IsChecked==true}));
    private void MobileSettingsInfo(object sender,RoutedEventArgs e)=>MessageBox.Show(this,"在手机 Code Link 的设置中调整任务通知、后台连接与终端常亮。","提醒",MessageBoxButton.OK);
    private async void ChangeLanSetting(object sender,RoutedEventArgs e)=>await Run(()=>client.Action("settings",new{lan=LanSetting.IsChecked==true}));
    [DllImport("user32.dll")]private static extern bool SetForegroundWindow(IntPtr hWnd);
    [DllImport("user32.dll")]private static extern bool ShowWindow(IntPtr hWnd,int nCmdShow);
    private void FocusTerminal(object sender,RoutedEventArgs e)
    {
        var item=ExternalProcessList.SelectedItem as ExternalItem;var handle=item?.Process.WindowHandle??0;
        if(handle==0&&Current is {} s)long.TryParse(s.S("observedWindowHandle"),out handle);
        if(handle==0){Footer.Text="请在任务栏打开对应的原终端窗口。";return;}ShowWindow(new IntPtr(handle),9);SetForegroundWindow(new IntPtr(handle));
    }
}

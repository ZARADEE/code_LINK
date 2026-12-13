using System.Reflection;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Text.Json.Nodes;
using System.Collections;
using CodeLink;
using CodeLink.Desktop;

internal static class Program
{
    private static void Check(bool condition, string message)
    {
        if (!condition) throw new InvalidOperationException(message);
    }
    private static IEnumerable<T> Descendants<T>(DependencyObject root) where T : DependencyObject
    {
        for (var i = 0; i < VisualTreeHelper.GetChildrenCount(root); i++)
        {
            var child = VisualTreeHelper.GetChild(root, i);
            if (child is T match) yield return match;
            foreach (var descendant in Descendants<T>(child)) yield return descendant;
        }
    }
    private static double Luminance(Brush brush)
    {
        var color = ((SolidColorBrush)brush).Color;
        double Channel(byte value) => value / 255.0 <= .04045 ? value / 3294.6 : Math.Pow((value / 255.0 + .055) / 1.055, 2.4);
        return .2126 * Channel(color.R) + .7152 * Channel(color.G) + .0722 * Channel(color.B);
    }
    [STAThread]
    private static void Main()
    {
        try { Run(); }
        catch (Exception error) { Console.Error.WriteLine(error); Environment.ExitCode = 1; }
    }
    private static void Run()
    {
        var application = new App(); application.InitializeComponent();
        var window = new MainWindow();
        try
        {
            Check(window.WindowState==WindowState.Normal,"Desktop should start in a normal window");
            Check(window.FindName("WaitingCount") is null&&window.FindName("RunningCount") is null&&window.FindName("BatchCount") is null,
                "Desktop summary tiles should be removed");
            var art = (HomeArtworkView)window.FindName("HomeArtwork");
            var decoder = new GifBitmapDecoder(new Uri(Path.Combine(AppContext.BaseDirectory, "assets/startup.gif")),
                BitmapCreateOptions.PreservePixelFormat, BitmapCacheOption.OnLoad);
            foreach (var size in new[] { new Size(1000, 650), new Size(1360, 900) })
            {
                window.Width = size.Width; window.Height = size.Height;
                art.IsAnimation = true;
                var surface = (Grid)window.Content;
                surface.Measure(size); surface.Arrange(new Rect(size)); surface.UpdateLayout();
                var initial = art.RenderSize;
                // Every source frame is replayed repeatedly after the initial layout.
                for (var index = 0; index < decoder.Frames.Count * 4; index++)
                {
                    art.Frame = decoder.Frames[index % decoder.Frames.Count];
                    Check(art.IsMeasureValid && art.IsArrangeValid, "GIF frame invalidated layout");
                    surface.UpdateLayout();
                    Check(art.RenderSize == initial && window.Width == size.Width && window.Height == size.Height,
                        "GIF frame changed the artwork or window size");
                }
                art.IsAnimation = false;
                art.Frame = new BitmapImage(new Uri(Path.Combine(AppContext.BaseDirectory, "assets/home-painting.png")));
                Check(art.IsMeasureValid && art.IsArrangeValid && art.RenderSize == initial,
                    "Painting changed the artwork layout");
                surface.UpdateLayout();
                Check(art.RenderSize == initial && window.Width == size.Width && window.Height == size.Height,
                    "Painting changed the window size");
            }
            var primary = (Button)window.FindName("QuickConnectButton");
            primary.ApplyTemplate(); ((Grid)window.Content).UpdateLayout();
            foreach (var enabled in new[] { true, false })
            {
                primary.IsEnabled = enabled; ((Grid)window.Content).UpdateLayout();
                var background = Luminance(primary.Background); var foreground = Luminance(primary.Foreground);
                Check((Math.Max(background, foreground) + .05) / (Math.Min(background, foreground) + .05) >= 4.5,
                    $"Primary button text fails 4.5:1 contrast: enabled={enabled}, bg={primary.Background}, fg={primary.Foreground}");
                var text = Descendants<TextBlock>(primary).First();
                Check(text.Foreground.ToString() == primary.Foreground.ToString(), "Button text overrides its foreground");
            }
            // Explicit child text must inherit too, not just generated string content.
            primary.IsEnabled = true; primary.Content = new TextBlock { Text = "Continue" };
            ((Grid)window.Content).UpdateLayout();
            Check(((TextBlock)primary.Content).Foreground.ToString() == primary.Foreground.ToString(),
                "Nested button label lost the primary foreground");
            var pairType = typeof(MainWindow).Assembly.GetType("CodeLink.Desktop.PairDeviceWindow")!;
            var owner = new Window { Width = 1, Height = 1, Left = -10000, Top = -10000, ShowInTaskbar = false, ShowActivated = false };
            owner.Show();
            var pair = (Window)Activator.CreateInstance(pairType, owner,
                (Func<string,string,string>)((address,transport)=>"codelink:layout-check"),
                (Func<bool,Task>)(_=>Task.CompletedTask),
                (Func<Action<string>,CancellationToken,Task<string>>)((progress,cancel)=>Task.FromResult("idle")),
                (Func<int>)(()=>0), (Func<string>)(()=>"idle"), (Func<string[]>)(()=>[]),
                (Func<Task>)(()=>Task.CompletedTask), (Func<bool,Task>)(_=>Task.CompletedTask),
                (Func<JsonNode?>)(()=>new JsonObject { ["enabled"] = false }))!;
            var pairContent = (Grid)pair.Content;
            pairContent.Measure(new Size(554,650));pairContent.Arrange(new Rect(0,0,554,650));pairContent.UpdateLayout();
            Check(Descendants<Button>(pairContent).Count()>=4,"Pairing transport tabs are missing");
            pair.Close();owner.Close();
            // Exercise item templates with data; an empty list cannot detect broken bindings.
            var itemType = typeof(MainWindow).GetNestedType("ExternalItem",BindingFlags.NonPublic)!;
            var items = (IList)typeof(MainWindow).GetField("externalItems",BindingFlags.Instance|BindingFlags.NonPublic)!.GetValue(window)!;
            items.Add(Activator.CreateInstance(itemType,new CommandCandidate(100,"powershell","D:/project","Layout check",101,"window"))!);
            var snapshot = JsonNode.Parse("""
                {"sessions":[],"devices":[{"id":"phone","name":"Review device","online":true,"transport":"USB"}],
                 "commands":[{"key":"100:101","status":"running"}],"remote":{"enabled":false},"bluetooth":"idle"}
                """)!;
            typeof(MainWindow).GetMethod("Render",BindingFlags.Instance|BindingFlags.NonPublic,null,[typeof(JsonNode)],null)!.Invoke(window,[snapshot]);
            typeof(MainWindow).GetMethod("ShowPage",BindingFlags.Instance|BindingFlags.NonPublic)!.Invoke(window,["workspace"]);
            foreach(var size in new[]{new Size(1000,650),new Size(1360,900)})
            {
                var contentSize=new Size(size.Width,size.Height-36);
                var surface=(Grid)window.Content;surface.Measure(contentSize);surface.Arrange(new Rect(contentSize));surface.UpdateLayout();
                var list=(ListBox)window.FindName("ExternalProcessList");
                Check(list.ActualHeight>=150,"Compact workspace squeezed the session list");
                var output=(TextBox)window.FindName("Output");
                Check(output.ActualHeight>=190,$"Compact workspace squeezed the output: {output.ActualHeight} at {size}");
                var devices=(FrameworkElement)window.FindName("PairedDeviceStrip");
                var bottom=devices.TranslatePoint(new Point(0,devices.ActualHeight),surface).Y;
                Check(bottom<=contentSize.Height,"Paired devices escaped the first screen");
                Check(Descendants<UiIcon>(list).Any(),"Session item template was not instantiated");
            }
            Console.WriteLine("PASS: normal startup, no desktop summary tiles; painting and 144 GIF updates preserve layout; readable buttons; pairing controls; populated workspace and devices fit one screen at 1000x650 and 1360x900");
        }
        finally
        {
            typeof(MainWindow).GetField("quitting", BindingFlags.Instance | BindingFlags.NonPublic)!.SetValue(window, true);
            window.Close(); application.Shutdown();
        }
    }
}

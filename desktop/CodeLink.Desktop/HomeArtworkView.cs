using System;
using System.Windows;
using System.Windows.Media;
using System.Windows.Media.Imaging;

namespace CodeLink.Desktop;

// A frame update repaints this surface without changing its desired size.
public sealed class HomeArtworkView : FrameworkElement
{
    private BitmapSource? frame;
    private readonly DrawingVisual scene = new();
    public HomeArtworkView() { AddVisualChild(scene); }
    protected override int VisualChildrenCount => 1;
    protected override Visual GetVisualChild(int index) => index == 0 ? scene : throw new ArgumentOutOfRangeException(nameof(index));
    public bool IsAnimation { get; set; }
    public BitmapSource? Frame
    {
        get => frame;
        set { frame = value; DrawFrame(); }
    }
    protected override Size MeasureOverride(Size availableSize) => new(0, 0);
    protected override void OnRenderSizeChanged(SizeChangedInfo sizeInfo)
    {
        base.OnRenderSizeChanged(sizeInfo);
        DrawFrame();
    }
    private void DrawFrame()
    {
        using var drawing = scene.RenderOpen();
        if (frame is null || ActualWidth <= 0 || ActualHeight <= 0) return;
        var width = frame.PixelWidth; var height = frame.PixelHeight;
        var availableHeight = IsAnimation ? Math.Max(1, ActualHeight - 160) : ActualHeight;
        var scale = IsAnimation ? Math.Min(1, Math.Min(ActualWidth / width, availableHeight / height))
            : Math.Max(ActualWidth / width, availableHeight / height);
        var rect = new Rect((ActualWidth - width * scale) / 2,
            IsAnimation ? (availableHeight - height * scale) / 2 : 0, width * scale, height * scale);
        drawing.PushClip(new RectangleGeometry(new Rect(RenderSize)));
        drawing.DrawImage(frame, rect);
        drawing.Pop();
    }
}

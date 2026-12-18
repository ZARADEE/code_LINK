using System.Windows;
using System.Windows.Media;

namespace CodeLink.Desktop;

public sealed class UiIcon : FrameworkElement
{
    public static readonly DependencyProperty KindProperty = DependencyProperty.Register(nameof(Kind),typeof(string),typeof(UiIcon),new FrameworkPropertyMetadata("terminal",FrameworkPropertyMetadataOptions.AffectsRender));
    public string Kind { get => (string)GetValue(KindProperty); set => SetValue(KindProperty,value); }
    protected override Size MeasureOverride(Size availableSize) => new(18,18);
    protected override void OnRender(DrawingContext context)
    {
        var path = Kind switch
        {
            "grid" => "M3,3 H10 V10 H3 Z M14,3 H21 V10 H14 Z M3,14 H10 V21 H3 Z M14,14 H21 V21 H14 Z",
            "phone" => "M7,2 H17 Q19,2 19,4 V20 Q19,22 17,22 H7 Q5,22 5,20 V4 Q5,2 7,2 M10,5 H14 M11,19 H13",
            "tablet" => "M4,2 H20 Q22,2 22,4 V20 Q22,22 20,22 H4 Q2,22 2,20 V4 Q2,2 4,2 M11,19 H13",
            "device" => "M4,3 H20 V21 H4 Z M8,6 H16 M11,18 H13",
            "monitor" => "M3,4 H21 V17 H3 Z M12,17 V21 M8,21 H16",
            "bell" => "M5,17 H19 L17,14 V9 Q17,4 12,4 Q7,4 7,9 V14 Z M10,20 Q12,22 14,20",
            "settings" => "M12,3 L15,5 18,5 19,8 21,10 20,13 20,16 17,18 15,21 12,20 9,21 7,18 4,16 4,13 3,10 5,8 6,5 9,5 Z M15,12 A3,3 0 1 1 9,12 A3,3 0 1 1 15,12",
            "shield" => "M12,2 L20,6 V12 Q19,18 12,22 Q5,18 4,12 V6 Z M8,12 L11,15 16,9",
            "check" => "M5,12 L10,17 20,6",
            "plus" => "M12,5 V19 M5,12 H19",
            "more" => "M5,11 V13 M12,11 V13 M19,11 V13",
            "expand" => "M8,3 H3 V8 M16,3 H21 V8 M3,16 V21 H8 M21,16 V21 H16",
            "back" => "M15,5 L8,12 15,19",
            "arrow" => "M4,12 H20 M14,6 L20,12 14,18",
            "refresh" => "M20,8 A8,8 0 1 0 20,16 M20,3 V9 H14",
            "link" => "M10,7 L13,4 Q17,1 20,4 Q23,7 20,10 L17,13 M14,17 L11,20 Q7,23 4,20 Q1,17 4,14 L7,11 M8,16 L16,8",
            _ => "M3,4 H21 V20 H3 Z M7,9 L10,12 7,15 M13,15 H17"
        };
        var brush = (Brush)GetValue(System.Windows.Documents.TextElement.ForegroundProperty);
        var pen = new Pen(brush,1.4) { StartLineCap=PenLineCap.Round,EndLineCap=PenLineCap.Round,LineJoin=PenLineJoin.Round };
        context.PushTransform(new ScaleTransform(ActualWidth/24,ActualHeight/24));
        context.DrawGeometry(null,pen,Geometry.Parse(path));context.Pop();
    }
}

using System.Diagnostics;
using System.IO;
using System.Net.Http;
using System.Text;
using System.Text.Json.Nodes;
using System.Threading;

namespace PalmTVDesktop;

public class TvChannel
{
    public string Id { get; init; } = "";
    public string Name { get; init; } = "";
    public string Pid { get; init; } = "";
    public string CnlId { get; init; } = "";
    
    
    
    
    public string Src { get; init; } = "ysp";
    
    public string StreamId { get; init; } = "";

    
    
    
    
    public string Group =>
        Src == "iptv" ? "local"      
        : Src == "jstv" ? "local"
        : (Id.StartsWith("cctv", StringComparison.Ordinal)
           || Id.StartsWith("cetv", StringComparison.Ordinal)
           || Id.StartsWith("cgne", StringComparison.Ordinal)) ? "cctv"
        : "satellite";

    public override string ToString() => Name;
}




public class ChannelTile : System.ComponentModel.INotifyPropertyChanged
{
    public string Id { get; init; } = "";
    public string Name { get; init; } = "";

    
    
    
    
    
    
    public string FallbackText { get; init; } = "";

    
    public const double RingInner = 68;

    
    public int LineCount => FallbackText.Length <= 4 ? 1 : 2;

    
    int PerLine => FallbackText.Length <= 4 ? System.Math.Max(FallbackText.Length, 1)
                                           : (FallbackText.Length + 1) / 2;

    
    
    
    
    
    
    public double FallbackFontSize =>
        System.Math.Min(0.85 / PerLine, LineCount <= 1 ? 0.30 : 0.22) * RingInner;

    
    public double FallbackMaxHeight =>
        System.Math.Ceiling(FallbackFontSize * 1.35 * LineCount);
    
    public System.Windows.Media.ImageSource? Logo { get; init; }
    public bool HasLogo => Logo != null;
    public TvChannel? Channel { get; init; }

    
    
    
    
    
    
    static readonly Dictionary<string, System.Windows.Media.ImageSource?> _logoSrcCache = new();
    public static System.Windows.Media.ImageSource? LoadLogo(string absPath)
    {
        if (string.IsNullOrEmpty(absPath)) return null;
        if (_logoSrcCache.TryGetValue(absPath, out var hit)) return hit;
        System.Windows.Media.ImageSource? img = null;
        try
        {
            var bi = new System.Windows.Media.Imaging.BitmapImage();
            bi.BeginInit();
            bi.CacheOption = System.Windows.Media.Imaging.BitmapCacheOption.OnLoad;          
            bi.CreateOptions = System.Windows.Media.Imaging.BitmapCreateOptions.IgnoreImageCache; 
            bi.UriSource = new Uri(absPath, UriKind.Absolute);
            bi.EndInit();
            bi.Freeze();                                                                      
            img = TrimTransparentBorder(bi);                                                  
        }
        catch { }
        _logoSrcCache[absPath] = img;
        return img;
    }

    
    
    
    
    
    
    
    
    
    
    static System.Windows.Media.ImageSource TrimTransparentBorder(System.Windows.Media.Imaging.BitmapSource src)
    {
        int w = src.PixelWidth, h = src.PixelHeight;
        if (w < 8 || h < 8) return src;
        System.Windows.Media.Imaging.BitmapSource bgra = src.Format == System.Windows.Media.PixelFormats.Bgra32
            ? src
            : new System.Windows.Media.Imaging.FormatConvertedBitmap(src, System.Windows.Media.PixelFormats.Bgra32, null, 0);
        int stride = w * 4;
        var buf = new byte[(long)stride * h];
        bgra.CopyPixels(buf, stride, 0);

        
        int x0 = w, x1 = -1, y0 = h, y1 = -1;
        for (int y = 0; y < h; y++)
        {
            int baseIdx = y * stride;
            for (int x = 0; x < w; x++)
            {
                int i = baseIdx + x * 4;
                byte a = buf[i + 3];
                if (a < 16) continue;                     
                if (x < x0) x0 = x;
                if (x > x1) x1 = x;
                if (y < y0) y0 = y;
                if (y > y1) y1 = y;
            }
        }
        if (x1 < x0 || y1 < y0) return src;                       
        
        x0 = Math.Max(0, x0 - 1); y0 = Math.Max(0, y0 - 1);
        x1 = Math.Min(w - 1, x1 + 1); y1 = Math.Min(h - 1, y1 + 1);
        int nw = x1 - x0 + 1, nh = y1 - y0 + 1;
        if (nw >= w && nh >= h) return src;                        
        var cropped = new System.Windows.Media.Imaging.CroppedBitmap(bgra,
            new System.Windows.Int32Rect(x0, y0, nw, nh));
        cropped.Freeze();
        return cropped;
    }

    bool _isPlaying;
    bool _isSelected;
    
    public bool IsPlaying
    {
        get => _isPlaying;
        set { if (_isPlaying != value) { _isPlaying = value; Raise(nameof(IsPlaying)); } }
    }
    
    public bool IsSelected
    {
        get => _isSelected;
        set { if (_isSelected != value) { _isSelected = value; Raise(nameof(IsSelected)); } }
    }

    public event System.ComponentModel.PropertyChangedEventHandler? PropertyChanged;
    void Raise(string n) => PropertyChanged?.Invoke(this, new System.ComponentModel.PropertyChangedEventArgs(n));
    public override string ToString() => Name;
}

public class TvApiClient
{
    
    public const string Ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36";

    
    public string ProxyBaseUrl { get; set; } = "http://127.0.0.1:18888";
    public static List<TvChannel> Channels { get; } = new()
    {
        
        
        
        new() { Id="cctv1",Name="CCTV-1 综合",Pid="600001859",CnlId="2024078203"},
        new() { Id="cctv2",Name="CCTV-2 财经",Pid="600001800",CnlId="2024075403"},
        new() { Id="cctv3",Name="CCTV-3 综艺",Pid="600001801",CnlId="2024068503"},
        new() { Id="cctv4",Name="CCTV-4 中文国际",Pid="600001814",CnlId="2029797103"},
        new() { Id="cctv5",Name="CCTV-5 体育",Pid="600001818",CnlId="2024078403"},
        new() { Id="cctv5p",Name="CCTV-5+ 赛事",Pid="600001817",CnlId="2024078003"},
        new() { Id="cctv6",Name="CCTV-6 电影",Pid="600108442",CnlId="2013693901"},
        new() { Id="cctv7",Name="CCTV-7 军事",Pid="600004092",CnlId="2024072003"},
        new() { Id="cctv8",Name="CCTV-8 电视剧",Pid="600001803",CnlId="2029793003"},
        new() { Id="cctv9",Name="CCTV-9 纪录",Pid="600004078",CnlId="2024078603"},
        new() { Id="cctv10",Name="CCTV-10 科教",Pid="600001805",CnlId="2024078703"},
        new() { Id="cctv11",Name="CCTV-11 戏曲",Pid="600001806",CnlId="2027248703"},
        new() { Id="cctv12",Name="CCTV-12 社会与法",Pid="600001807",CnlId="2027248803"},
        new() { Id="cctv13",Name="CCTV-13 新闻",Pid="600001811",CnlId="2029797203"},
        new() { Id="cctv14",Name="CCTV-14 少儿",Pid="600001809",CnlId="2027248903"},
        new() { Id="cctv15",Name="CCTV-15 音乐",Pid="600001815",CnlId="2027249003"},
        new() { Id="cctv16",Name="CCTV-16 奥林匹克",Pid="600098637",CnlId="2027249103"},
        new() { Id="cctv16k",Name="CCTV-16(4K)",Pid="600099502",CnlId="2027249303"},
        new() { Id="cctv17",Name="CCTV-17 农业",Pid="600001810",CnlId="2027249403"},
        new() { Id="cctv4k",Name="CCTV-4K 超高清",Pid="600002264",CnlId="2029810303"},
        new() { Id="cctv8k",Name="CCTV-8K",Pid="600156816",CnlId="2026774121"},
        new() { Id="cetv1",Name="中国教育1台",Pid="600171827",CnlId="2022823801"},
        new() { Id="cgne",Name="CGN英文台",Pid="600014550",CnlId="2024181703"},
        
        new() { Id="jsws",Name="江苏卫视",Pid="600002521",CnlId="2024171103"},
        new() { Id="hnws",Name="湖南卫视",Pid="600002475",CnlId="2024054803"},
        new() { Id="zjws",Name="浙江卫视",Pid="600002520",CnlId="2024054703"},
        new() { Id="bjws",Name="北京卫视",Pid="600002309",CnlId="2024052703"},
        new() { Id="dfws",Name="东方卫视",Pid="600002483",CnlId="2024054503"},
        new() { Id="henws",Name="河南卫视",Pid="600002525",CnlId="2029797303"},
        new() { Id="hebws",Name="河北卫视",Pid="600002493",CnlId="2024171503"},
        new() { Id="ahws",Name="安徽卫视",Pid="600002532",CnlId="2024171403"},
        new() { Id="tjws",Name="天津卫视",Pid="600152137",CnlId="2019927003"},
        new() { Id="sdws",Name="山东卫视",Pid="600002513",CnlId="2029787903"},
        new() { Id="sxws",Name="山西卫视",Pid="600190407",CnlId="2025560803"},
        new() { Id="dnws",Name="东南卫视",Pid="600002484",CnlId="2024061503"},
        new() { Id="hbws",Name="湖北卫视",Pid="600002508",CnlId="2024171203"},
        new() { Id="jxws",Name="江西卫视",Pid="600002503",CnlId="2024061703"},
        new() { Id="shxws",Name="陕西卫视",Pid="600190400",CnlId="2029795103"},
        new() { Id="lnws",Name="辽宁卫视",Pid="600002505",CnlId="2024171303"},
        new() { Id="jlws",Name="吉林卫视",Pid="600190405",CnlId="2025561503"},
        new() { Id="hebs",Name="黑龙江卫视",Pid="600002498",CnlId="2029797003"},
        new() { Id="ynws",Name="云南卫视",Pid="600190402",CnlId="2025561303"},
        new() { Id="gzws",Name="贵州卫视",Pid="600002490",CnlId="2024061603"},
        new() { Id="scws",Name="四川卫视",Pid="600002516",CnlId="2024061403"},
        new() { Id="cqws",Name="重庆卫视",Pid="600002531",CnlId="2024061103"},
        new() { Id="hainanws",Name="海南卫视",Pid="600002506",CnlId="2024055603"},
        new() { Id="gdws",Name="广东卫视",Pid="600002485",CnlId="2024060903"},
        new() { Id="gxws",Name="广西卫视",Pid="600002509",CnlId="2024060703"},
        new() { Id="szws",Name="深圳卫视",Pid="600002481",CnlId="2024061303"},
        new() { Id="nmgws",Name="内蒙古卫视",Pid="600190401",CnlId="2025561203"},
        new() { Id="gansuws",Name="甘肃卫视",Pid="600190408",CnlId="2025561703"},
        new() { Id="qhws",Name="青海卫视",Pid="600190406",CnlId="2025559103"},
        new() { Id="xzws",Name="西藏卫视",Pid="600190403",CnlId="2025558003"},
        new() { Id="xinjiangws",Name="新疆卫视",Pid="600152138",CnlId="2019927403"},
        new() { Id="ningxiaws",Name="宁夏卫视",Pid="600190737",CnlId="2025608503"},
        
        
        
        
        
        
        new() { Id="jsws4kpro",Name="江苏卫视4K",Src="jstv",StreamId="jsws4kpro"},
        new() { Id="jszypro",  Name="江苏综艺",  Src="jstv",StreamId="jszypro"},
        new() { Id="jsyspro",  Name="江苏影视",  Src="jstv",StreamId="jsyspro"},
        new() { Id="jscspro",  Name="江苏城市",  Src="jstv",StreamId="jscspro"},
        new() { Id="jsxwpro",  Name="江苏新闻",  Src="jstv",StreamId="jsxwpro"},
        new() { Id="jsjypro",  Name="江苏教育",  Src="jstv",StreamId="jsjypro"},
        new() { Id="jsxxpro",  Name="江苏休闲",  Src="jstv",StreamId="jsxxpro"},
        new() { Id="jsgjpro",  Name="江苏国际",  Src="jstv",StreamId="jsgjpro"},
        new() { Id="ymktpro",  Name="优漫卡通",  Src="jstv",StreamId="ymktpro"},
    };

    public class ApiException : Exception
    {
        public int StatusCode { get; }
        public ApiException(int code, string msg) : base(msg) { StatusCode = code; }
    }

}
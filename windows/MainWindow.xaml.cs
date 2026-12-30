using System.IO;
using System.Net.Http;
using System.Runtime.InteropServices;
using System.Text.Json;
using System.Text.RegularExpressions;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Input;
using System.Windows.Interop;
using System.Windows.Media;
using System.Windows.Shell;
using System.Windows.Threading;

namespace PalmTVDesktop;

public partial class MainWindow : Window
{
    TvChannel? _current;
    bool _fullscreen;
    
    static readonly string AppDir = System.IO.Path.GetDirectoryName(Environment.ProcessPath)!;
    Rect _normalRect;
    Rect _fsRestoreRect;      
    WindowState _fsRestoreState;  
    CancellationTokenSource? _loadCts;
    

    
    volatile bool _channelLive;
    
    string _playbackLabel = "";
    
    
    
    
    
    
    System.Threading.Timer? _epgTimer;
    string _playingChannelName = "";
    
    List<EpgProgram> _epgCache = new List<EpgProgram>();
    DateTime _lastEpgFetch = DateTime.MinValue;

    
    
    
    
    
    
    
    
    
    static readonly bool DEBUG_LOG = Environment.GetCommandLineArgs().Any(a => a == "--log");
    
    
    
    static readonly bool DEC_TEST = Environment.GetCommandLineArgs().Any(a => a == "--dec");
    LocalDecryptServer? _decServer;

    
    
    
    
    
    const bool VLC_MODE = true;

    
    
    
    
    
    
    
    
    
    
    LibVLCSharp.Shared.LibVLC? _vlc;
    LibVLCSharp.Shared.MediaPlayer? _vlcMp;
    string _vlcUrl = "";

    
    
    
    
    
    
    
    
    
    
    static readonly bool FULL_AUTO_LIVE = true;

    
    static readonly string[] VlcArgs = BuildVlcArgs();

    static string[] BuildVlcArgs()
    {
        var args = new List<string>
        {
            "--no-video-title-show",
            "--no-mouse-events",        
            



            

            "--avcodec-hw=d3d11va",
            
            "--deinterlace=0",
        };
        



        if (!FULL_AUTO_LIVE)
        {
            args.Add("--network-caching=1200");
            args.Add("--live-caching=1200");
            args.Add("--file-caching=1200");
        }
        return args.ToArray();
    }

    static LibVLCSharp.Shared.LibVLC? _vlcWarm;

    
    
    
    
    static void WarmVlcLib()
    {
        try
        {
            var flat = System.IO.Path.Combine(AppDir, "libvlc");
            var legacy = System.IO.Path.Combine(AppDir, "libvlc", "win-x64");
            string? dir = System.IO.File.Exists(System.IO.Path.Combine(flat, "libvlc.dll")) ? flat
                        : System.IO.File.Exists(System.IO.Path.Combine(legacy, "libvlc.dll")) ? legacy : null;
            if (dir != null) LibVLCSharp.Shared.Core.Initialize(dir);
            if (_vlcWarm == null) { _vlcWarm = new LibVLCSharp.Shared.LibVLC(VlcArgs); }
        }
        catch {  }
    }

    
    
    
    
    enum StatusKind { Normal, Busy, Error }

    static readonly System.Windows.Media.SolidColorBrush StatusNormal = new(System.Windows.Media.Color.FromRgb(0x4C, 0xAF, 0x50));
    static readonly System.Windows.Media.SolidColorBrush StatusBusy = new(System.Windows.Media.Color.FromRgb(0xFF, 0xB3, 0x00));
    static readonly System.Windows.Media.SolidColorBrush StatusError = new(System.Windows.Media.Color.FromRgb(0xFF, 0x52, 0x52));

    
    static readonly System.Windows.Media.SolidColorBrush NowLabelRed = new(System.Windows.Media.Color.FromRgb(0xE9, 0x45, 0x60));
    
    static readonly System.Windows.Media.SolidColorBrush ReplayLabelBlue = new(System.Windows.Media.Color.FromRgb(0x4F, 0xC3, 0xF7));

    
    void SetStatus(string text, StatusKind kind = StatusKind.Normal)
    {
        try
        {
            Dispatcher.BeginInvoke(new Action(() =>
            {
                StatusText.Text = text;
                StatusText.Foreground = kind switch
                {
                    StatusKind.Busy => StatusBusy,
                    StatusKind.Error => StatusError,
                    _ => StatusNormal,
                };
            }));
        }
        catch { }
    }

    
    void EnsureVlc()
    {
        if (_vlcMp != null) return;
        
        
        
        
        try
        {
            var flat = System.IO.Path.Combine(AppDir, "libvlc");
            var legacy = System.IO.Path.Combine(AppDir, "libvlc", "win-x64");
            string? dir = System.IO.File.Exists(System.IO.Path.Combine(flat, "libvlc.dll")) ? flat
                        : System.IO.File.Exists(System.IO.Path.Combine(legacy, "libvlc.dll")) ? legacy : null;
            if (dir != null) LibVLCSharp.Shared.Core.Initialize(dir);
            else
            {
                Log($"[vlc] 未找到 libvlc.dll（libvlc\\ 与 libvlc\\win-x64\\ 都没有）");
                SetStatus("播放组件缺失（libvlc），无法播放", StatusKind.Error);
            }
        }
        catch (Exception ex)
        {
            Log($"[vlc] Core.Initialize 失败: {ex.Message}");
            SetStatus("播放组件初始化失败（libvlc），无法播放", StatusKind.Error);
        }
        _vlc = _vlcWarm ?? new LibVLCSharp.Shared.LibVLC(VlcArgs);   
        _vlcWarm = null;
        _vlc.Log += (_, e) =>
        {
            if (DEBUG_LOG && e.Level <= LibVLCSharp.Shared.LogLevel.Error) Log($"[vlc] {e.Level}: {e.Message}");
        };
        _vlcMp = new LibVLCSharp.Shared.MediaPlayer(_vlc);
        VlcView.MediaPlayer = _vlcMp;
        
        



        _vlcMp.Buffering += (_, e) =>
        {
            if (_channelLive) return;
            if (e.Cache < 100) SetStatus($"缓冲中 {e.Cache:F0}%", StatusKind.Busy);
        };
        
        _vlcMp.Playing += (_, _) =>
        {
            _channelLive = true;
            if (!string.IsNullOrEmpty(_playbackLabel))
                SetStatus(_playbackLabel, StatusKind.Normal);
        };
        







        _vlcMp.EndReached += (_, _) =>
        {
            try { Dispatcher.BeginInvoke(new Action(() => _ = OnVlcEndReachedAsync())); } catch { }
        };
        Log($"[vlc] LibVLC {_vlc.Version} 已初始化（缓冲策略：{(FULL_AUTO_LIVE ? "全托管/VLC 默认" : "按台指定")}）");
        
        
        
        
        
        
        
        
        InstallVideoMouseHook();
    }

    
    
    
    
    static readonly Dictionary<string, string> AspectOverride = new()
    {
        ["哈尔滨电影"] = "16:9",
        ["哈尔滨综合"] = "16:9",
        ["农林卫视"] = "16:9",
    };

    static string? AspectOf(TvChannel ch) => AspectOverride.TryGetValue(ch.Name, out var a) ? a : null;

    
    





    bool _vlcStopping;
    string? _pendingUrl, _pendingLabel, _pendingAspect;

    async Task StopOnPoolAsync()
    {
        if (_vlcMp == null) return;
        _vlcStopping = true;
        var sw = System.Diagnostics.Stopwatch.StartNew();
        await Task.Run(() => { try { _vlcMp?.Stop(); } catch { } });
        long ms = sw.ElapsedMilliseconds;
        _vlcStopping = false;
        if (ms > 200) { Log($"[vlc] ★ Stop() 在后台线程阻塞 {ms}ms（UI 已不再被拖住）"); }
    }

    async Task PlayVlc(string url, string label, string? aspect = null)
    {
        EnsureVlc();
        






        if (_vlcStopping) { _pendingUrl = url; _pendingLabel = label; _pendingAspect = aspect; Log("[vlc] Stop 进行中 ⇒ 本次换台排队等它回来"); return; }
        await StopOnPoolAsync();
        if (_pendingUrl != null)
        {
            Log("[vlc] 排队的新台优先起播");
            var pu = _pendingUrl; var pl = _pendingLabel; var pa = _pendingAspect;
            _pendingUrl = null; _pendingLabel = null; _pendingAspect = null;
            await PlayVlc(pu, pl, pa);
            return;
        }
        _vlcUrl = url;
        using var media = new LibVLCSharp.Shared.Media(_vlc!, new Uri(url));
        





        if (!FULL_AUTO_LIVE)
        {
            bool bigStream = label.Contains("4K", StringComparison.OrdinalIgnoreCase)
                          || label.Contains("8K", StringComparison.OrdinalIgnoreCase);
            int cacheMs = bigStream ? 8000 : 1200;
            media.AddOption($":network-caching={cacheMs}");
            media.AddOption($":live-caching={cacheMs}");
        }
        

        try { _vlcMp!.AspectRatio = aspect; } catch { }
        var swPl = System.Diagnostics.Stopwatch.StartNew();
        _vlcMp!.Play(media);
        long msPl = swPl.ElapsedMilliseconds;
        if (msPl > 200) { Log($"[vlc] ★ Play() 阻塞 {msPl}ms（UI 线程）"); }
        VlcView.Visibility = Visibility.Visible;   
        Log($"[vlc] 播放 {label} ← {url[..Math.Min(100, url.Length)]}");
        _ = WatchVlcStartAsync(_current?.Name ?? label);      
    }

    void StopVlc()
    {
        

        var swStop = System.Diagnostics.Stopwatch.StartNew();
        

        _vlcStopping = true;
        if (_vlcMp != null) { _ = Task.Run(() => { try { _vlcMp?.Stop(); } catch { } }).ContinueWith(_ => { _vlcStopping = false; }); }
        else { _vlcStopping = false; }
        long msStop = swStop.ElapsedMilliseconds;
        if (msStop > 200) { Log($"[vlc] ★ Stop() 发起耗时 {msStop}ms"); }
        _vlcUrl = "";
        VlcView.Visibility = Visibility.Collapsed;
    }

    

    
    
    
    
    
    
    
    
    const int WH_MOUSE_LL = 14;
    const int WM_LBUTTONDOWN = 0x0201, WM_RBUTTONUP = 0x0205;
    [System.Runtime.InteropServices.DllImport("user32.dll", SetLastError = true)]
    static extern System.IntPtr SetWindowsHookEx(int idHook, LowLevelMouseProc lpfn, System.IntPtr hMod, uint dwThreadId);
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern bool UnhookWindowsHookEx(System.IntPtr hhk);
    [System.Runtime.InteropServices.DllImport("user32.dll")]
    static extern System.IntPtr CallNextHookEx(System.IntPtr hhk, int nCode, System.IntPtr wParam, System.IntPtr lParam);
    
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern System.IntPtr GetForegroundWindow();
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern System.IntPtr WindowFromPoint(HookPoint pt);
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(System.IntPtr hWnd, out uint lpdwProcessId);
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern System.IntPtr GetAncestor(System.IntPtr hWnd, uint gaFlags);
    const uint GA_ROOT = 2;
    
    
    [System.Runtime.InteropServices.DllImport("kernel32.dll", CharSet = System.Runtime.InteropServices.CharSet.Auto, SetLastError = true)]
    static extern System.IntPtr GetModuleHandle(string? lpModuleName);
    [System.Runtime.InteropServices.DllImport("user32.dll")] static extern int GetDoubleClickTime();

    delegate System.IntPtr LowLevelMouseProc(int nCode, System.IntPtr wParam, System.IntPtr lParam);
    [System.Runtime.InteropServices.StructLayout(System.Runtime.InteropServices.LayoutKind.Sequential)]
    struct HookPoint { public int X; public int Y; }
    [System.Runtime.InteropServices.StructLayout(System.Runtime.InteropServices.LayoutKind.Sequential)]
    struct MouseHookData { public HookPoint pt; public uint mouseData; public uint flags; public uint time; public System.IntPtr dwExtraInfo; }

    System.IntPtr _mouseHook = System.IntPtr.Zero;
    LowLevelMouseProc? _mouseProc;              
    DateTime _lastDownAt = DateTime.MinValue;
    HookPoint _lastDownPt;

    void InstallVideoMouseHook()
    {
        if (_mouseHook != System.IntPtr.Zero) return;
        try
        {
            _mouseProc = VideoMouseHookProc;
            _mouseHook = SetWindowsHookEx(WH_MOUSE_LL, _mouseProc, GetModuleHandle(null), 0);
        }
        catch (Exception ex)
        {
            
            Log($"[交互] 钩子安装异常（已忽略，不影响播放）: {ex.Message}");
            return;
        }
        int err = System.Runtime.InteropServices.Marshal.GetLastWin32Error();
        



        if (_mouseHook == System.IntPtr.Zero)
            Log($"[交互] 鼠标钩子安装失败 err={err} ⇒ 视频区双击/右键将不可用", true);
        else
            Log("[交互] 视频区已启用：双击全屏 / 右键菜单（低层鼠标钩子）");
    }

    System.IntPtr VideoMouseHookProc(int nCode, System.IntPtr wParam, System.IntPtr lParam)
    {
        try
        {
            if (nCode >= 0 && VlcView.Visibility == Visibility.Visible && VlcView.ActualWidth > 0)
            {
                var info = System.Runtime.InteropServices.Marshal.PtrToStructure<MouseHookData>(lParam);
                var tl = VlcView.PointToScreen(new Point(0, 0));
                var rect = new Rect(tl.X, tl.Y, VlcView.ActualWidth, VlcView.ActualHeight);
                
                
                
                
                
                
                var under = WindowFromPoint(info.pt);
                if (under == System.IntPtr.Zero) return CallNextHookEx(_mouseHook, nCode, wParam, lParam);
                GetWindowThreadProcessId(under, out uint underPid);
                if (underPid != (uint)Environment.ProcessId)
                {
                    
                    return CallNextHookEx(_mouseHook, nCode, wParam, lParam);
                }
                var fgRoot = GetAncestor(GetForegroundWindow(), GA_ROOT);
                var myRoot = GetAncestor(new System.Windows.Interop.WindowInteropHelper(this).Handle, GA_ROOT);
                if (fgRoot != myRoot) return CallNextHookEx(_mouseHook, nCode, wParam, lParam);
                if (rect.Contains(info.pt.X, info.pt.Y))
                {
                    int msg = (int)wParam;
                    if (msg == WM_RBUTTONUP)
                    {
                        Log("[hook] 视频区右键");
                        Dispatcher.BeginInvoke(() => ShowVideoContextMenu());
                    }
                    else if (msg == WM_LBUTTONDOWN)
                    {
                        var now = DateTime.UtcNow;
                        bool dbl = (now - _lastDownAt).TotalMilliseconds < GetDoubleClickTime() &&
                                   Math.Abs(info.pt.X - _lastDownPt.X) < 10 && Math.Abs(info.pt.Y - _lastDownPt.Y) < 10;
                        _lastDownAt = now; _lastDownPt = info.pt;
                        if (dbl)
                        {
                            _lastDownAt = DateTime.MinValue;        
                            Log("[hook] 视频区双击 ⇒ 全屏切换");
                            Dispatcher.BeginInvoke(() => ToggleFullscreen());
                        }
                    }
                }
            }
        }
        catch { }
        return CallNextHookEx(_mouseHook, nCode, wParam, lParam);
    }

    
    TvChannel? _lastGoodChannel;

    
    
    

    
    void VideoHost_SizeChanged(object s, SizeChangedEventArgs e)
    {
        if (e.NewSize.Width <= 0 || e.NewSize.Height <= 0) return;
        var h = Math.Min(e.NewSize.Height, e.NewSize.Width * 9.0 / 16.0);
        VlcView.Width = h * 16.0 / 9.0;
        VlcView.Height = h;
    }

    
    
    
    
    
    async Task WatchVlcStartAsync(string want)
    {
        if (!VLC_MODE || string.IsNullOrEmpty(want)) return;
        for (int i = 0; i < 25; i++)          
        {
            await Task.Delay(200);
            if (_vlcMp == null) return;
            if (_current?.Name != want) return;                 
            var st = _vlcMp.State;
            if (st == LibVLCSharp.Shared.VLCState.Playing)
            {
                _lastGoodChannel = _current;                    
                LastChannelStore.Save(_current?.Id);            
                return;
            }
            
            if (st == LibVLCSharp.Shared.VLCState.Error || st == LibVLCSharp.Shared.VLCState.Ended ||
                st == LibVLCSharp.Shared.VLCState.Stopped) break;
        }
        if (_current?.Name != want) return;
        var prev = _lastGoodChannel;
        if (prev == null || prev.Name == want)
        {
            StatusText.Text = $"{want} 无信号；按「播放」可重试";
            return;
        }
        StatusText.Text = $"{want} 无信号，已切回 {prev.Name}";   
        StopVlc();
        SelectTileByName(prev.Name);                            
        _isPlaying = false;
        PlayChannel(prev.Name);
    }

    
    
    
    
    async Task<bool> PlaylistHasSegmentAsync(string playlistUrl, int timeoutMs)
    {
        try
        {
            
            if (!Uri.TryCreate(playlistUrl, UriKind.Absolute, out _))
            {
                Log($"[tune] 播放单不是合法绝对 URL，跳过自检: {playlistUrl[..Math.Min(90, playlistUrl.Length)]}");
                return true;
            }
            using var hc2 = new HttpClient { Timeout = TimeSpan.FromMilliseconds(timeoutMs) };
            using var req = new HttpRequestMessage(HttpMethod.Get, playlistUrl);
            req.Headers.TryAddWithoutValidation("User-Agent", TvApiClient.Ua);
            req.Headers.TryAddWithoutValidation("Referer", "https://yangshipin.cn/");
            using var resp = await hc2.SendAsync(req);
            if (!resp.IsSuccessStatusCode)
            {
                Log($"[tune] 播放单自检 HTTP {(int)resp.StatusCode}（不判无信号，交看门狗）");
                return true;
            }
            var txt = await resp.Content.ReadAsStringAsync();
            foreach (var raw in txt.Split('\n'))
            {
                var t = raw.Trim();
                if (t.Length > 0 && !t.StartsWith('#')) return true;   
            }
            return false;   
        }
        catch (Exception ex)
        {
            Log($"[tune] 播放单自检异常（不判无信号，交看门狗）: {ex.Message}");
            return true;
        }
    }

    
    
    
    
    
    
    
    static async Task<(int code, string text)> FetchTextAsync(string url, TimeSpan timeout)
    {
        using var hc = new HttpClient { Timeout = timeout };
        using var req = new HttpRequestMessage(HttpMethod.Get, url);
        req.Headers.TryAddWithoutValidation("User-Agent", TvApiClient.Ua);
        using var resp = await hc.SendAsync(req);
        return ((int)resp.StatusCode, await resp.Content.ReadAsStringAsync());
    }

    
    
    async Task<string?> FirstSegmentUrlAsync(string baseUrl, string text)
    {
        string cur = baseUrl, body = text;
        for (int depth = 0; depth < 3; depth++)
        {
            string? first = null;
            foreach (var raw in body.Split('\n'))
            {
                var line = raw.Trim();
                if (line.Length == 0 || line.StartsWith("#")) continue;
                first = line;
                break;
            }
            if (first == null) return null;
            var abs = new Uri(new Uri(cur), first).ToString();
            if (abs.Contains(".ts") || abs.Contains(".m4s") || abs.Contains(".mp4")) return abs;
            var (code, t) = await FetchTextAsync(abs, TimeSpan.FromSeconds(6));
            if (code < 200 || code >= 300 || t.Length == 0) return null;
            cur = abs;
            body = t;
        }
        return null;
    }

    
    async Task<int> FetchPrefixBytesAsync(string url, int want, TimeSpan timeout)
    {
        using var cts = new CancellationTokenSource(timeout);
        using var hc = new HttpClient();
        using var req = new HttpRequestMessage(HttpMethod.Get, url);
        req.Headers.TryAddWithoutValidation("User-Agent", TvApiClient.Ua);
        using var resp = await hc.SendAsync(req, HttpCompletionOption.ResponseHeadersRead, cts.Token);
        if (!resp.IsSuccessStatusCode) return -1;
        using var s = await resp.Content.ReadAsStreamAsync(cts.Token);
        var buf = new byte[want];
        int total = 0;
        while (total < want)
        {
            int n = await s.ReadAsync(buf.AsMemory(total, want - total), cts.Token);
            if (n <= 0) break;
            total += n;
        }
        return total;
    }

    
    
    
    
    
    
    
    async Task<bool> IptvPlayableAsync(string url)
    {
        if (!await IptvSourceAliveAsync(url)) return false;
        try
        {
            var (code, text) = await FetchTextAsync(url, TimeSpan.FromSeconds(6));
            var seg = await FirstSegmentUrlAsync(url, text);
            if (seg == null)
            {
                Log("[iptv] 清单里没解析出分片地址（不拦，交 VLC 试播）");
                return true;
            }
            int got = await FetchPrefixBytesAsync(seg, 8192, TimeSpan.FromSeconds(4));
            if (got == -1)
            {
                Log($"[iptv] 分片 HTTP {code} 非 2xx（不拦，交 VLC 试播）");
                return true;
            }
            if (got < 8192)
            {
                Log($"[iptv] 首个分片 4 秒内只取到 {got} B ⇒ 判不可用（不交给 VLC，避免假死）");
                return false;
            }
            Log($"[iptv] 预检通过：清单 OK + 分片前 {got} B OK");
            return true;
        }
        catch (Exception ex)
        {
            Log($"[iptv] 分片预检异常（判不可用）: {ex.Message}");
            return false;
        }
    }

    async Task<bool> IptvSourceAliveAsync(string url)
    {
        try
        {
            if (!Uri.TryCreate(url, UriKind.Absolute, out _)) return false;
            using var hc = new HttpClient { Timeout = TimeSpan.FromSeconds(6) };
            using var req = new HttpRequestMessage(HttpMethod.Get, url);
            
            req.Headers.TryAddWithoutValidation("User-Agent", TvApiClient.Ua);
            using var resp = await hc.SendAsync(req);
            if (!resp.IsSuccessStatusCode)
            {
                



                Log($"[iptv] 源预检 HTTP {(int)resp.StatusCode}（不拦，交 VLC 试播）: {url[..Math.Min(90, url.Length)]}");
                return true;
            }
            var txt = await resp.Content.ReadAsStringAsync();
            return txt.Length > 0;
        }
        catch (Exception ex)
        {
            Log($"[iptv] 源预检失败（超时/不可达）: {ex.Message}");
            return false;
        }
    }

    
    void FallbackToLastGood(string failName)
    {
        var prev = _lastGoodChannel;
        if (prev == null || prev.Name == failName)
        {
            StatusText.Text = $"{failName} 无信号；按「播放」可重试";
            return;
        }
        StatusText.Text = $"{failName} 无信号，已切回 {prev.Name}";   
        StopVlc();
        SelectTileByName(prev.Name);
        _isPlaying = false;
        PlayChannel(prev.Name);
    }

    
    
    
    void RevertToLastGood(string failName)
    {
        var prev = _lastGoodChannel;
        if (prev == null || prev.Name == failName)
        {
            StatusText.Text = $"{failName} 无信号；按「播放」可重试";
            return;
        }
        StatusText.Text = $"{failName} 无信号，仍看 {prev.Name}";
        _current = prev;
        _playingChannelName = prev.Name;
        NowPlaying.Text = "正在播出：";
        SelectTileByName(prev.Name);
    }

    
    void SelectTileByName(string name)
    {
        var ch = TvApiClient.Channels.FirstOrDefault(c => c.Name == name);
        if (ch != null && ch.Group != _activeGroup)
        {
            _activeGroup = ch.Group;
            TabCctv.IsChecked = (ch.Group == "cctv");
            TabSat.IsChecked = (ch.Group == "satellite");
            TabLocal.IsChecked = (ch.Group == "local");
            
            TabAbout.IsChecked = false;
            if (AboutPanel != null) AboutPanel.Visibility = Visibility.Collapsed;
            if (ChannelScroll != null) ChannelScroll.Visibility = Visibility.Visible;
            RefreshChannelList(SearchBox.Text.Trim() is { Length: > 0 } t ? t : null);
        }
        if (ChannelGrid?.ItemsSource is List<ChannelTile> tiles)
        {
            var t = tiles.FirstOrDefault(x => x.Name == name);
            if (t != null) { _selectedTile = t; UpdateChannelListVisual(); }
        }
    }

    
    
    static long _persistedSeqId = LoadPersistedSeqId();
    static long LoadPersistedSeqId()
    {
        try { var p = System.IO.Path.Combine(AppDir, "seqid.state"); if (System.IO.File.Exists(p)) return long.Parse(System.IO.File.ReadAllText(p).Trim()); } catch { }
        return 0;
    }
    static string NextPersistedSeqId()
    {
        var v = System.Threading.Interlocked.Increment(ref _persistedSeqId);
        try { System.IO.File.WriteAllText(System.IO.Path.Combine(AppDir, "seqid.state"), v.ToString()); } catch { }
        return v.ToString();
    }

    public MainWindow()
    {
        InitializeComponent();
        



        System.IO.Stream? iconStream = typeof(MainWindow).Assembly.GetManifestResourceStream("tv-icon.ico");
        if (iconStream == null)
        {
            var iconPath = System.IO.Path.Combine(AppDir, "tv-icon.ico");
            if (System.IO.File.Exists(iconPath))
                iconStream = new System.IO.FileStream(iconPath, System.IO.FileMode.Open, System.IO.FileAccess.Read);
        }
        if (iconStream != null)
        {
            using (iconStream)
            {
                var decoder = System.Windows.Media.Imaging.BitmapDecoder.Create(iconStream,
                    System.Windows.Media.Imaging.BitmapCreateOptions.None, System.Windows.Media.Imaging.BitmapCacheOption.OnLoad);
                
                
                var frames = decoder.Frames;
                var iconFrame = frames.FirstOrDefault(f => f.PixelWidth >= 32)
                                ?? frames.OrderByDescending(f => f.PixelWidth).FirstOrDefault();
                TitleIcon.Source = iconFrame;
                
                
                Icon = iconFrame;
            }
        }
        RefreshChannelList();
        
        
        

        
        
        
        var __args = Environment.GetCommandLineArgs();
        var __ci = Array.FindIndex(__args, a => a == "--ch");
        if (__ci >= 0 && __ci + 1 < __args.Length)
        {
            var __chName = __args[__ci + 1];
            Log($"[联调] 启动参数自动播放: {__chName}");
            _ = Dispatcher.InvokeAsync(async () =>
            {
                await Task.Delay(800);
                PlayChannel(__chName);
            });
        }
        




        var __ri = Array.FindIndex(__args, a => a == "--replay");
        if (__ri >= 0 && __ri + 1 < __args.Length && int.TryParse(__args[__ri + 1], out var __minsAgo))
        {
            _ = Dispatcher.InvokeAsync(async () =>
            {
                await Task.Delay(8000);
                var ch = _current;
                if (ch == null || string.IsNullOrEmpty(ch.Pid) || ch.Pid == "0")
                {
                    Log("[replay] --replay 需要先有一条央视频道在播（用 --ch 指定）", true);
                    return;
                }
                if (_epgCache.Count == 0) _epgCache = await FetchEpgAsync(ch.Pid);
                long at = DateTimeOffset.UtcNow.ToUnixTimeSeconds() - __minsAgo * 60L;
                var prog = _epgCache.FirstOrDefault(p => p.StartEpoch > 0 && at >= p.StartEpoch && at < p.EndEpoch);
                if (prog == null)
                {
                    Log($"[replay] --replay {__minsAgo}：节目单里找不到该时刻的节目", true);
                    return;
                }
                Log($"[replay] --replay {__minsAgo}：回看「{prog.Display}」", true);
                await PlayReplayAsync(prog, ch);
            });
        }
        
        
        
        
    }



    
    
    
    
    string _activeGroup = "cctv";
    ChannelTile? _selectedTile;
    
    
    
    
    
    
    
    
    
    
    
    
    
    
    GridLength _sidebarWidth = new(30, GridUnitType.Star);

    void RefreshChannelList(string? filter = null)
    {
        if (ChannelGrid == null) return;
        IEnumerable<TvChannel> q = TvApiClient.Channels.Where(c => c.Group == _activeGroup);
        if (!string.IsNullOrWhiteSpace(filter))
            q = q.Where(c => c.Name.Contains(filter!, StringComparison.OrdinalIgnoreCase));
        int withLogo = 0;
        var tiles = q.Select(c =>
        {
            var path = ResolveLogoPath(c);   
            var logo = ChannelTile.LoadLogo(path);   
            if (logo != null) withLogo++;
            else if (DEBUG_LOG) Log($"[logo] 缺图: {c.Id} -> {(path.Length == 0 ? "(未找到文件)" : path)}");
            return new ChannelTile
            {
                Id = c.Id,
                Name = c.Name,
                
                FallbackText = c.Name,
                Logo = logo,
                Channel = c,
            };
        }).ToList();
        ChannelGrid.ItemsSource = tiles;
        if (DEBUG_LOG) Log($"[logo] tab={_activeGroup} 频道 {tiles.Count} 个, 有台标 {withLogo} 个, AppDir={AppDir}");
        if (!tiles.Contains(_selectedTile!)) _selectedTile = tiles.FirstOrDefault();
        UpdateChannelListVisual();
    }

    
    static string ShortLabel(string name)
    {
        var i = name.IndexOf(' ');
        return i > 0 ? name[..i] : name;
    }
    
    
    
    static string ResolveLogoPath(string id) => ResolveLogoPath(new TvChannel { Id = id });

    static string ResolveLogoPath(TvChannel ch)
    {
        try
        {
            var id = ch.Id;
            
            var cache = LogoPack.CacheDir;
            if (cache != null)
            {
                var pc = System.IO.Path.Combine(cache, id + ".png");
                if (File.Exists(pc)) return pc;
            }
            var p = System.IO.Path.Combine(AppDir, "logos", "real", id + ".png");
            if (File.Exists(p)) return p;
            p = System.IO.Path.Combine(AppDir, "logos", id + ".png");
            if (File.Exists(p)) return p;

            




            if (!string.IsNullOrWhiteSpace(ch.Name))
            {
                if (cache != null)
                {
                    var pc2 = System.IO.Path.Combine(cache, ch.Name + ".png");
                    if (File.Exists(pc2)) return pc2;
                }
                var p2 = System.IO.Path.Combine(AppDir, "logos", "real", ch.Name + ".png");
                if (File.Exists(p2)) return p2;
                p2 = System.IO.Path.Combine(AppDir, "logos", ch.Name + ".png");
                if (File.Exists(p2)) return p2;
            }
        }
        catch { }
        return "";
    }

    
    void ChannelTab_Click(object sender, RoutedEventArgs e)
    {
        if (sender is not ToggleButton tb || tb.Tag is not string g) return;
        _activeGroup = g;
        TabCctv.IsChecked = (g == "cctv");
        TabSat.IsChecked = (g == "satellite");
        TabLocal.IsChecked = (g == "local");
        TabAbout.IsChecked = (g == "about");
        
        bool about = (g == "about");
        if (AboutPanel != null) AboutPanel.Visibility = about ? Visibility.Visible : Visibility.Collapsed;
        if (ChannelScroll != null) ChannelScroll.Visibility = about ? Visibility.Collapsed : Visibility.Visible;
        _selectedTile = null;
        if (about) { FillAbout(); return; }
        RefreshChannelList(CurrentFilter);   
    }

    

    
    
    
    internal const string DisclaimerText =
        "1. 本应用为纯播放器客户端，自身不提供、不存储、不制作任何音视频内容。\n\n" +
        "2. 所有频道的播放地址（直播流）与台标图片均来自互联网公开渠道，包括 GitHub、Gitee 等开源项目" +
        "以及各地电视台公开发布的直播地址，仅用于网络流媒体播放技术的演示与个人学习。\n\n" +
        "3. 音视频内容的著作权、播出权及解释权归原电视台或相应权利人所有；" +
        "本应用不对其合法性、准确性、完整性与可用性作任何担保。\n\n" +
        "4. 若权利人认为本应用展示或播放的内容侵犯其合法权益，请通过下方联系方式告知我们，核实后将及时移除相关来源。\n\n" +
        "5. 请勿将本应用用于商业用途或二次分发；使用者应自行确保其使用行为符合所在地区法律法规。";

    
    internal const string ContactEmail = "162004332@qq.com";
    
    internal const string ContactLabel = "举报 / 联系：";

    
    
    
    
    const string DisclaimerVersion = "disc_v2";

    
    
    static string DisclaimerFlagPath => System.IO.Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "WinPalmTV", "disclaimer.txt");

    
    
    
    
    
    bool EnsureDisclaimerAccepted()
    {
        try
        {
            if (System.IO.File.Exists(DisclaimerFlagPath) &&
                System.IO.File.ReadAllText(DisclaimerFlagPath).Trim() == DisclaimerVersion)
                return true;
        }
        catch {  }

        var dlg = new DisclaimerWindow(firstRun: true) { Owner = this };
        if (dlg.ShowDialog() != true)
        {
            Log("[about] 用户不同意内容来源声明 ⇒ 退出");
            Application.Current.Shutdown();
            return false;
        }
        try
        {
            System.IO.Directory.CreateDirectory(System.IO.Path.GetDirectoryName(DisclaimerFlagPath)!);
            System.IO.File.WriteAllText(DisclaimerFlagPath, DisclaimerVersion);
            Log("[about] 已记录免责声明同意状态");
        }
        catch (Exception ex) { Log($"[about] 写声明同意标记失败: {ex.Message}"); }
        return true;
    }

    
    void FillAbout()
    {
        try
        {
            var v = System.Reflection.Assembly.GetExecutingAssembly().GetName().Version;
            AboutVersion.Text = v == null ? "版本 -" : $"版本 {v.Major}.{v.Minor}.{v.Build}";
        }
        catch { AboutVersion.Text = "版本 -"; }
        AboutContact.Text = ContactEmail;
        
        BtnIptvSource.ToolTip = IptvChannels.LastCount == 0
            ? "添加自己的直播直链（m3u8 / ts）；当前没有地方台"
            : $"添加自己的直播直链（m3u8 / ts）；已载入 {IptvChannels.LastCount} 个地方台（自定义 {IptvChannels.LastUserCount} 条）";
        





        LoadAboutImage(AboutIcon, "app_icon.png", "[about] 应用图标加载失败");
        LoadAboutImage(AboutCopyrightIcon, "copyright.png", "[about] 版权图标加载失败");
        AboutCopyrightIcon.Clip = new System.Windows.Media.RectangleGeometry(
            new System.Windows.Rect(0, 0, 16, 16), 4, 4);
    }

    
    
    
    
    void LoadAboutImage(System.Windows.Controls.Image target, string fileName, string logTag)
    {
        if (target.Source != null)
        {
            return;
        }
        try
        {
            System.IO.Stream? s = typeof(MainWindow).Assembly.GetManifestResourceStream(fileName);
            if (s == null)
            {
                var p = System.IO.Path.Combine(AppDir, fileName);
                if (System.IO.File.Exists(p))
                {
                    s = new System.IO.FileStream(p, System.IO.FileMode.Open, System.IO.FileAccess.Read);
                }
            }
            using (s)
            {
                if (s != null)
                {
                    target.Source = System.Windows.Media.Imaging.BitmapFrame.Create(
                        s, System.Windows.Media.Imaging.BitmapCreateOptions.None,
                        System.Windows.Media.Imaging.BitmapCacheOption.OnLoad);
                }
            }
        }
        catch (Exception ex)
        {
            Log($"{logTag}: {ex.Message}");
        }
    }

    
    void AboutLogin_Click(object sender, RoutedEventArgs e) =>
        MessageBox.Show("登录功能开发中，将在后续版本开放。\n\n登录后可用于跨设备同步「收藏」与偏好；未登录也可正常观看。",
            "敬请期待", MessageBoxButton.OK, MessageBoxImage.Information);

    
    
    
    
    
    void AboutDisclaimer_Click(object sender, MouseButtonEventArgs e) =>
        new DisclaimerWindow(firstRun: false) { Owner = this }.ShowDialog();

    
    
    
    
    void AboutIptv_Click(object sender, RoutedEventArgs e)
    {
        var dlg = new IptvSourceWindow { Owner = this };
        if (dlg.ShowDialog() != true) return;
        ReloadIptvChannels();
        StatusText.Text = $"已保存自定义 IPTV 源（自定义 {IptvChannels.LastUserCount} 条 / 共 {IptvChannels.LastCount} 个地方台）";
        Log($"[iptv] 自定义源已保存：用户 {IptvChannels.LastUserCount} 条，合计 {IptvChannels.LastCount} 个地方台");
    }

    
    void ReloadIptvChannels()
    {
        try
        {
            TvApiClient.Channels.RemoveAll(c => c.Src == "iptv");
            TvApiClient.Channels.AddRange(IptvChannels.Load());
            RefreshChannelList();
        }
        catch (Exception ex) { Log($"[iptv] 重新载入失败: {ex.Message}"); }
    }

    void AboutContact_Click(object sender, MouseButtonEventArgs e)
    {
        try
        {
            Clipboard.SetText(ContactEmail);
            StatusText.Text = $"已复制联系邮箱：{ContactEmail}";
            Log($"[about] 已复制联系邮箱 {ContactEmail}");
        }
        catch (Exception ex) { Log($"[about] 复制失败: {ex.Message}"); }
    }

    
    void ChannelTile_Click(object sender, MouseButtonEventArgs e)
    {
        if (sender is FrameworkElement fe && fe.DataContext is ChannelTile t)
        {
            _selectedTile = t;
            UpdateChannelListVisual();
            PlayChannel(t.Name);
        }
    }

    
    void ChannelTile_RightClick(object sender, MouseButtonEventArgs e)
    {
        if (sender is FrameworkElement fe && fe.DataContext is ChannelTile t)
        {
            _selectedTile = t;
            UpdateChannelListVisual();
        }
        ShowVideoContextMenu();
    }

    
    void MoveSelection(int delta)
    {
        var tiles = ChannelGrid?.ItemsSource as List<ChannelTile>;
        if (tiles == null || tiles.Count == 0) return;
        int i = tiles.IndexOf(_selectedTile!) + delta;
        _selectedTile = tiles[Math.Clamp(i, 0, tiles.Count - 1)];
        UpdateChannelListVisual();
    }

    

    void Window_Loaded(object sender, RoutedEventArgs e)
    {
        


        if (!EnsureDisclaimerAccepted()) return;

        

        try
        {
            TvApiClient.Channels.AddRange(IptvChannels.Load());
            if (IptvChannels.LastCount > 0) Log($"[iptv] 已并入地方台 {IptvChannels.LastCount} 个频道");
        }
        catch (Exception ex) { Log($"[iptv] 清单载入失败（已忽略）: {ex.Message}"); }
        RefreshChannelList();
        _selectedTile = (ChannelGrid?.ItemsSource as List<ChannelTile>)?.FirstOrDefault();
        UpdateChannelListVisual();
        
        if (SidebarCol.Width.Value > 0) _sidebarWidth = SidebarCol.Width;   
        
        if (DEBUG_LOG)
        {
          

          _ = Task.Run(() =>
          {
            Log($"[logo] 搜索框文本=\"{SearchBox.Text}\" ⇒ 判定筛选词={(CurrentFilter == null ? "(空)" : '"' + CurrentFilter + '"')}");
            foreach (var g in new[] { "cctv", "satellite", "local" })
            {
                var ids = TvApiClient.Channels.Where(c => c.Group == g).Select(c => c.Id).ToList();
                int ok = ids.Count(id => ChannelTile.LoadLogo(ResolveLogoPath(id)) != null);
                Log($"[logo] {g}: {ok}/{ids.Count} 张可加载");
            }
          });
        }
        





        
        
        
        _ = Task.Run(() => WarmVlcLib());
        
        SetThreadExecutionState(ES_CONTINUOUS | ES_SYSTEM_REQUIRED | ES_DISPLAY_REQUIRED);
        
        

        



        bool hasExplicitCh = Array.Exists(Environment.GetCommandLineArgs(), a => a == "--ch");
        if (!hasExplicitCh)
        {
            var lastId = LastChannelStore.Load() ?? LastChannelStore.DefaultChannelId;
            Log($"[startup] 自动播放上次频道：{lastId}");
            _ = Dispatcher.InvokeAsync(async () =>
            {
                await Task.Delay(800);
                PlayChannel(lastId);
            });
        }
        else
        {
            Log("就绪 — 单击频道播放", true);
        }
    }

    void CopyDirectory(string src, string dst)
    {
        Directory.CreateDirectory(dst);
        foreach (var f in Directory.GetFiles(src))
            File.Copy(f, System.IO.Path.Combine(dst, System.IO.Path.GetFileName(f)), true);
        foreach (var d in Directory.GetDirectories(src))
            CopyDirectory(d, System.IO.Path.Combine(dst, System.IO.Path.GetFileName(d)));
    }

    async void PlayChannel(string chName)
    {
        _loadCts?.Cancel();
        _loadCts = new CancellationTokenSource();
        _channelLive = false;                                  
        _playbackLabel = $"播放中 · {chName}";
        BtnBackToLive.Visibility = Visibility.Collapsed;       
        
        _replayProg = null;
        NowPlaying.Text = "正在播出：";
        NowPlaying.Foreground = NowLabelRed;
        SetStatus($"正在切换 · {chName}…", StatusKind.Busy);   
        await PlayOfficialAsync(chName);
    }

    

    
    
    
    
    

    
    
    
    
    
    
    
    async Task PlayLocalAsync(TvChannel ch)
    {
        _loadCts?.Cancel();
        _loadCts = new CancellationTokenSource();

        _channelLive = false;
        _playbackLabel = $"播放中 · {ch.Name}";
        SetStatus($"正在切换 · {ch.Name}…", StatusKind.Busy);   
        _current = ch;
        NowPlaying.Text = "正在播出：";
        NowProg.Text = "";
        NextProg.Text = "";
        
        
        
        
        
        BtnStop_EpgDisabled();
        _playingChannelName = ch.Name;
        
        UpdateChannelListVisual();

        try
        {
            await StartLocalStream(ch);   
        }
        catch (Exception ex)
        {
            Log($"[local] 播放失败: {ex.Message}");
            FallbackToLastGood(ch.Name);      
        }
    }

    
    async Task StartLocalStream(TvChannel ch)
    {
        
        if (ch.Src == "iptv")
        {
            
            
            
            if (!await IptvPlayableAsync(ch.StreamId))
            {
                Log($"[iptv] 源无响应，取消起播: {ch.Name}");
                RevertToLastGood(ch.Name);   
                return;
            }
            PlayVlc(ch.StreamId, ch.Name + "（IPTV 直连）", AspectOf(ch));
            _isPlaying = true;
            BtnPlay.Content = "⏸ 暂停";
            SetStatus($"播放中 · {ch.Name}", StatusKind.Normal);
            UpdateChannelListVisual();
            return;
        }

        




        var up = JstvLive.UpstreamUrl(ch.StreamId);
        if (up == null)
        {
            Log($"[jstv] 签名失败：{PalmTVCore.LastSignError}", true);
            RevertToLastGood(ch.Name);
            return;
        }
        try
        {
            _decServer ??= new LocalDecryptServer();
            LocalDecryptServer.Log = m => Log(m);
            _decServer.Start();
            
            _decServer.EnsureCore(ch.StreamId);
            var localUrl = LocalDecryptServer.LocalPlaylistUrl(up, ch.StreamId);
            if (DEC_TEST) Log($"[jstv] 本地播放地址: {localUrl}");
            PlayVlc(localUrl, ch.Name + "（地方台）");
            _isPlaying = true;
            BtnPlay.Content = "⏸ 暂停";
            SetStatus($"播放中 · {ch.Name}", StatusKind.Normal);
            UpdateChannelListVisual();
        }
        catch (Exception ex)
        {
            Log($"[jstv] 本地代理启动失败: {ex.Message}", true);
            RevertToLastGood(ch.Name);
        }
    }

    async Task PlayOfficialAsync(string chName)
    {

		
        NowPlaying.Text = "正在播出：";
        NowProg.Text = "";
        NextProg.Text = "";
        _playingChannelName = chName;

        
        
        
        
        
        
        
        




        var tvCh = TvApiClient.Channels.FirstOrDefault(c => string.Equals(c.Id, chName, StringComparison.OrdinalIgnoreCase))
            ?? TvApiClient.Channels.FirstOrDefault(c => string.Equals(c.Name, chName, StringComparison.OrdinalIgnoreCase))
            ?? TvApiClient.Channels.FirstOrDefault(c =>
                c.Name.StartsWith(chName, StringComparison.OrdinalIgnoreCase)
                || chName.Contains(c.Name, StringComparison.OrdinalIgnoreCase)
                || c.Name.Contains(chName, StringComparison.OrdinalIgnoreCase));

        
        if (tvCh != null && !string.Equals(chName, tvCh.Name, StringComparison.OrdinalIgnoreCase))
        {
            chName = tvCh.Name;
            NowPlaying.Text = "正在播出：";
            _playingChannelName = chName;
        }
        
        if (tvCh != null && (tvCh.Src == "jstv" || tvCh.Src == "iptv"))
        {
            await PlayLocalAsync(tvCh);
            return;
        }
        if (tvCh == null || tvCh.Pid == "0" || string.IsNullOrEmpty(tvCh.Pid))
        {
            _current = new TvChannel { Name = chName };
            
            
            StopVlc();
            try
            {
                System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo
                {
                    FileName = $"https://yangshipin.cn/search?q={Uri.EscapeDataString(chName)}",
                    UseShellExecute = true,
                });
                Log($"「{chName}」不是频道名，已用系统浏览器打开官网搜索页", true);
            }
            catch (Exception ex) { Log($"打开搜索页失败: {ex.Message}", true); }
            return;
        }
        _current = tvCh;

        try
        {
            _channelLive = false;
            _playbackLabel = $"播放中 · {tvCh.Name}";
            SetStatus($"取流中 · {tvCh.Name}…", StatusKind.Busy);   
            


            if (!await TryAndroidLiveAsync(tvCh))
            {
                Log($"[android-live] 取流失败：{YspAndroidLive.LastError}", true);
                FallbackToLastGood(tvCh.Name);
            }
        }
        catch (Exception ex) { Log($"错误: {ex.Message}", true); }
    }

    
    
    
    
    
    
    
    
    
    
    
    async Task<bool> TryAndroidLiveAsync(TvChannel ch)
    {
        var r = await YspAndroidLive.ResolveAsync(ch.CnlId, ch.Pid, null, null, m => Log(m));
        if (r == null)
        {
            var liveReason = YspAndroidLive.LastError;
            long pb = DateTimeOffset.UtcNow.ToUnixTimeSeconds() - YspAndroidLive.LiveShiftSec;
            Log($"[android-live] 真直播不可用（{liveReason}）⇒ 退时移 {YspAndroidLive.LiveShiftSec}s");
            r = await YspAndroidLive.ResolveAsync(ch.CnlId, ch.Pid, pb, null, m => Log(m));
            if (r == null)
            {
                Log($"[android-live] 时移也不可用：{YspAndroidLive.LastError}", true);
                return false;
            }
        }

        
        
        if (!await PlaylistHasSegmentAsync(r.Url, 6000))
        {
            Log($"[tune] {ch.Name} 播放单为空（无信号）⇒ 判死");
            return false;
        }

        try
        {
            _decServer ??= new LocalDecryptServer();
            LocalDecryptServer.Log = m => Log(m);
            _decServer.Start();
            _decServer.EnsureCore(ch.Pid);
            var local = LocalDecryptServer.LocalPlaylistUrl(r.Url, ch.CnlId);
            if (DEC_TEST) Log($"[dec] 本地播放地址: {local}");
            PlayVlc(local, ch.Name);
            _isPlaying = true;
            BtnPlay.Content = "⏸ 暂停";
            SetStatus($"播放中 · {ch.Name}", StatusKind.Normal);
            UpdateChannelListVisual();
            StartEpgRefresh(ch.Pid);        
            return true;
        }
        catch (Exception ex)
        {
            Log($"[dec] 本地解密代理启动失败: {ex.Message}", true);
            return false;
        }
    }

    
    string _epgPid = "";

    
    
    
    
    
    
    EpgProgram? _replayProg;

    void StartEpgRefresh(string pid)
    {
        


        bool sameChannel = string.Equals(_epgPid, pid, StringComparison.Ordinal);
        _epgTimer?.Dispose();
        _scrollTimer?.Stop();
        if (!sameChannel)
        {
            _epgPid = pid;
            _epgCache = new List<EpgProgram>();
            _lastEpgFetch = DateTime.MinValue;
        }
        
        
        
        
        
        _epgTimer = new System.Threading.Timer(async _ =>
        {
            try
            {
                if ((DateTime.Now - _lastEpgFetch).TotalSeconds >= 30)
                {
                    _lastEpgFetch = DateTime.Now;
                    var programs = await FetchEpgAsync(pid);
                    if (programs != null && programs.Count > 0)
                    {
                        _epgCache = programs;
                    }
                }
            }
            catch {  }
            _ = Dispatcher.BeginInvoke(new Action(() => UpdateProgramDisplay(_epgCache)));
        }, null, 0, 10000);
        
        _scrollTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(150) };
        _scrollTimer.Tick += (_, _) => ScrollNextProg();
        _scrollTimer.Start();
    }
    DispatcherTimer? _scrollTimer;

    double _nowOff, _nextOff;

    void UpdateProgramDisplay(List<EpgProgram> programs)
    {
        




        if (_replayProg != null)
        {
            NowPlaying.Text = "回看中：";
            NowPlaying.Foreground = ReplayLabelBlue;
            NowProg.Text = $"▶  {_replayProg.Display}";
            NowProgBorder.Background = new SolidColorBrush(Color.FromRgb(0x12, 0x18, 0x28));
            var rIdx = programs.IndexOf(_replayProg);
            var rNext = rIdx >= 0 && rIdx + 1 < programs.Count ? programs[rIdx + 1] : null;
            NextProg.Text = rNext != null ? $"⌛  {rNext.Display}" : "";
            NextProgBorder.Background = rNext != null
                ? new SolidColorBrush(Color.FromRgb(0x0F, 0x34, 0x60)) : Brushes.Transparent;
            _nowOff = 0; NowProgScroller.ScrollToHorizontalOffset(0);
            _nextOff = 0; NextProgScroller.ScrollToHorizontalOffset(0);
            return;
        }
        NowPlaying.Text = "正在播出：";
        NowPlaying.Foreground = NowLabelRed;

        var cur = programs.FirstOrDefault(p => p.IsCurrent);
        


        var epgGreen = new SolidColorBrush(Color.FromRgb(0x4C, 0xAF, 0x50));
        var epgWhite = new SolidColorBrush(Color.FromRgb(0xE0, 0xE0, 0xE0));
        if (cur != null)
        {
            NowProg.Text = $"▶  {cur.Display}";
            NowProg.Foreground = epgGreen;
        }
        else
        {
            NowProg.Text = "暂无节目单";
            NowProg.Foreground = epgWhite;   
        }
        NowProgBorder.Background = cur != null
            ? new SolidColorBrush(Color.FromRgb(0x12, 0x18, 0x28)) : Brushes.Transparent;
        var curIdx = cur != null ? programs.IndexOf(cur) : -1;
        var next = curIdx >= 0 && curIdx + 1 < programs.Count ? programs[curIdx + 1] : null;
        NextProg.Text = next != null ? $"⌛  {next.Display}" : "-";
        NextProgBorder.Background = next != null
            ? new SolidColorBrush(Color.FromRgb(0x0F, 0x34, 0x60)) : Brushes.Transparent;
        
        _nowOff = 0; NowProgScroller.ScrollToHorizontalOffset(0);
        _nextOff = 0; NextProgScroller.ScrollToHorizontalOffset(0);
    }

    void ScrollNextProg()
    {
        ScrollOne(NowProg, NowProgScroller, ref _nowOff);
        ScrollOne(NextProg, NextProgScroller, ref _nextOff);
    }

    void ScrollOne(TextBlock tb, ScrollViewer sv, ref double off)
    {
        if (string.IsNullOrEmpty(tb.Text)) { off = 0; return; }
        var viewW = sv.ViewportWidth;
        if (viewW <= 0) return;
        var ft = new FormattedText(
            tb.Text,
            System.Globalization.CultureInfo.CurrentCulture,
            FlowDirection.LeftToRight,
            new Typeface(tb.FontFamily, tb.FontStyle, tb.FontWeight, tb.FontStretch),
            tb.FontSize,
            Brushes.Black,
            1.0);
        var fullW = ft.WidthIncludingTrailingWhitespace;
        if (fullW <= viewW + 4) { off = 0; return; }
        var maxOff = fullW - viewW + 30;
        
        off += 1;
        if (off >= maxOff) off = 0;
        sv.ScrollToHorizontalOffset(off);
    }

    bool _muted = false;
    double _preMuteVolume = 80;
    void BtnMute_Click(object s, RoutedEventArgs e)
    {
        _muted = !_muted;
        if (_muted)
        {
            _preMuteVolume = VolSlider.Value;
            VolSlider.Value = 0;
            BtnMute.Content = "🔇";
        }
        else
        {
            VolSlider.Value = _preMuteVolume;
            BtnMute.Content = "🔊";
        }
    }

    void BtnStop_EpgDisabled()
    {
        _epgTimer?.Dispose();
        _scrollTimer?.Stop();
        
        _replayProg = null;
        NowPlaying.Text = "正在播出：";
        NowPlaying.Foreground = NowLabelRed;
        _nowOff = 0; _nextOff = 0;
        NowProg.Text = "";
        NowProgBorder.Background = Brushes.Transparent;
        NextProg.Text = "";
        NextProgBorder.Background = Brushes.Transparent;
        _playingChannelName = "";
        UpdateChannelListVisual();
    }

    
    
    
    void UpdateChannelListVisual()
    {
        if (ChannelGrid?.ItemsSource is not List<ChannelTile> tiles) return;
        foreach (var t in tiles)
        {
            t.IsPlaying = (t.Name == _playingChannelName);
            t.IsSelected = ReferenceEquals(t, _selectedTile);
        }
    }

    void Window_KeyDown(object sender, KeyEventArgs e)
    {
        switch (e.Key)
        {
            case Key.Enter: if (_selectedTile != null) PlayChannel(_selectedTile.Name); break;
            case Key.Up: MoveSelection(-3); break;      
            case Key.Down: MoveSelection(3); break;
            case Key.Left: PlayAdjacent(-1); break;
            case Key.Right: PlayAdjacent(1); break;
            case Key.F: case Key.F11: ToggleFullscreen(); break;
            case Key.Escape: if (_fullscreen) ToggleFullscreen(); break;
        }
    }

    void PlayAdjacent(int delta)
    {
        MoveSelection(delta);
        if (_selectedTile != null) PlayChannel(_selectedTile.Name);
    }

    
    const string SearchHint = "🔍 搜索频道...";

    
    
    
    
    
    
    
    
    string? CurrentFilter =>
        string.IsNullOrWhiteSpace(SearchBox.Text) || SearchBox.Text.TrimStart().StartsWith("🔍")
            ? null
            : SearchBox.Text.Trim();

    void SearchBox_TextChanged(object sender, TextChangedEventArgs e)
    {
        RefreshChannelList(CurrentFilter);
    }

    void SearchBox_GotFocus(object sender, RoutedEventArgs e)
    {
        if (SearchBox.Text.TrimStart().StartsWith("🔍") || SearchBox.Text == SearchHint)
        {
            SearchBox.Text = "";
            SearchBox.Foreground = System.Windows.Media.Brushes.White;
        }
        else
        {
            SearchBox.SelectAll();
        }
    }

    void SearchBox_LostFocus(object sender, RoutedEventArgs e)
    {
        if (string.IsNullOrWhiteSpace(SearchBox.Text))
        {
            SearchBox.Text = SearchHint;
            SearchBox.Foreground = new System.Windows.Media.SolidColorBrush(System.Windows.Media.Color.FromRgb(0x88, 0x88, 0x88));
        }
    }

    [DllImport("kernel32.dll")]
    static extern uint SetThreadExecutionState(uint esFlags);
    const uint ES_CONTINUOUS = 0x80000000;
    const uint ES_SYSTEM_REQUIRED = 0x00000001;
    const uint ES_DISPLAY_REQUIRED = 0x00000002;

    [DllImport("user32.dll")]
    static extern bool GetCursorPos(ref POINT lpPoint);
    struct POINT { public int X; public int Y; }

    DispatcherTimer? _hideTimer, _pollTimer;
    bool _uiVisible = true;
    POINT _lastMousePos;
    DateTime _lastMoveTime;

    void SetFullscreenCursor(Cursor cur)
    {
        
        Cursor = cur;
        
        
    }

    void ShowVideoContextMenu()
    {
        var menu = new ContextMenu
        {
            Placement = System.Windows.Controls.Primitives.PlacementMode.MousePoint,
            Style = (Style)FindResource("DarkMenu"),
        };
        if (_fullscreen)
            menu.Items.Add(MakeMenuItem("退出全屏  Esc / F11", () => ToggleFullscreen()));
        else
            menu.Items.Add(MakeMenuItem("进入全屏 (F11)", () => ToggleFullscreen()));
        menu.Items.Add(new Separator { Style = (Style)FindResource("DarkSeparator") });
        
        var tvMenu = MakeSubMenu("切换央视");
        foreach (var ch in TvApiClient.Channels.Where(c => c.Group == "cctv"))
            tvMenu.Items.Add(MakeMenuItem(ch.Name, () => PlayChannel(ch.Name)));
        menu.Items.Add(tvMenu);
		
		var wsMenu = MakeSubMenu("切换卫视");
		foreach (var ch in TvApiClient.Channels.Where(c => c.Group == "satellite"))
			wsMenu.Items.Add(MakeMenuItem(ch.Name, () => PlayChannel(ch.Name)));
		menu.Items.Add(wsMenu);
        
        var localMenu = MakeSubMenu("切换地方台");
        foreach (var ch in TvApiClient.Channels.Where(c => c.Group == "local"))
            localMenu.Items.Add(MakeMenuItem(ch.Name, () => PlayChannel(ch.Name)));
        menu.Items.Add(localMenu);
		
		
		menu.Items.Add(MakeMenuItem("节目单", ShowEpgOverlay));
		
		var tsMenu = MakeSubMenu("时移");
		foreach (var m in new[] { 10, 30, 60 })
		{
			int back = m;
			tsMenu.Items.Add(MakeMenuItem($"⏪ 回到 {back} 分钟前", () => _ = PlayTimeshiftAsync(back)));
		}
		tsMenu.Items.Add(new Separator { Style = (Style)FindResource("DarkSeparator") });
		tsMenu.Items.Add(MakeMenuItem("▶ 回到直播", () => { if (_current != null) PlayChannel(_current.Name); }));
		menu.Items.Add(tsMenu);
		menu.Items.Add(new Separator { Style = (Style)FindResource("DarkSeparator") });
		menu.Items.Add(MakeMenuItem("停止播放", () => Dispatcher.BeginInvoke(() => BtnStop_Click(null!, null!))));
		menu.IsOpen = true;
	}

	
	



	async Task<List<EpgProgram>> FetchEpgAsync(string pid)
	{
		var list = await EpgClient.FetchAsync(pid);
		if (list.Count == 0) Log($"[epg] {pid} 拉取为空（上游无数据或字段变更）");
		

		else Log($"[epg] {pid} 拉到 {list.Count} 条，首条 {list[0].Display} 可回看={list[0].Replayable} " +
				 $"epoch={list[0].StartEpoch}-{list[0].EndEpoch} IsPast={list[0].IsPast} IsCur={list[0].IsCurrent}");
		return list;
	}

	



	async Task<bool> PlayReplayAsync(EpgProgram prog, TvChannel ch)
	{
		_channelLive = false;
		_playbackLabel = $"回看中 · {prog.Title}";
		BtnBackToLive.Visibility = Visibility.Visible;   
		SetStatus($"回看 · {prog.Title}…", StatusKind.Busy);
		long end = prog.EndEpoch > prog.StartEpoch ? prog.EndEpoch
				 : prog.StartEpoch + 1800;              
		


		var __capEnv = Environment.GetEnvironmentVariable("PALMTV_REPLAY_CAP");
		if (int.TryParse(__capEnv, out var __capSec) && __capSec > 0)
		{
			long capped = prog.StartEpoch + __capSec;
			if (capped < end) { end = capped; Log($"[replay] 调试截断：本次只播 {__capSec} 秒（PALMTV_REPLAY_CAP）"); }
		}
		var r = await YspAndroidLive.ResolveAsync(ch.CnlId, ch.Pid, prog.StartEpoch, end, m => Log(m));
		if (r == null)
		{
			SetStatus($"回看失败：{YspAndroidLive.LastError}", StatusKind.Error);
			return false;
		}
		try
		{
			_decServer ??= new LocalDecryptServer();
			LocalDecryptServer.Log = m => Log(m);
			_decServer.Start();
			_decServer.EnsureCore(ch.Pid);
			var local = LocalDecryptServer.LocalPlaylistUrl(r.Url, ch.CnlId);
			
			_replayProg = prog;
			PlayVlc(local, $"{ch.Name}（回看·{prog.Title}）");
			_isPlaying = true;
			BtnPlay.Content = "⏸ 暂停";
			SetStatus($"回看中 · {prog.Title}", StatusKind.Normal);
			UpdateChannelListVisual();
			UpdateProgramDisplay(_epgCache);   
			Log($"「{prog.Title}」→ 回看地址 {local[..Math.Min(110, local.Length)]}");
			return true;
		}
		catch (Exception ex)
		{
			SetStatus($"回看失败：{ex.Message}", StatusKind.Error);
			_replayProg = null;
			return false;
		}
	}

	
	
	
	
	
	
	
	
	
	
	async Task OnVlcEndReachedAsync()
	{
		var prog = _replayProg;
		var ch = _current;
		if (prog == null || ch == null) return;      

		





		string wantDay = string.IsNullOrEmpty(prog.Day) ? DateTime.Now.ToString("yyyyMMdd") : prog.Day;
		var list = _epgCache;
		string haveDay = list.Count > 0 ? list[0].Day : "";
		if ((list.Count == 0 || haveDay != wantDay) && !string.IsNullOrEmpty(ch.Pid))
		{
			var day = DateTime.TryParseExact(wantDay, "yyyyMMdd", null,
				System.Globalization.DateTimeStyles.None, out var d0) ? d0 : DateTime.Today;
			try
			{
				var fetched = await EpgClient.FetchAsync(ch.Pid, day);
				if (fetched.Count > 0) { list = fetched; haveDay = wantDay; }
				else Log($"[replay] 拉不到 {wantDay} 的节目单 ⇒ 改用现有列表找下一档");
			}
			catch { }
		}
		Log($"[replay] 结束接档：当前「{prog.Title}」day={prog.Day} 用 {list.Count} 条（day={haveDay}）找下一档");

		long now = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
		var next = list
			.Where(p => p.StartEpoch > prog.StartEpoch && p.EndEpoch > p.StartEpoch
					 && p.EndEpoch <= now && p.Replayable)
			.OrderBy(p => p.StartEpoch)
			.FirstOrDefault();

		if (next != null)
		{
			Log($"[replay] 「{prog.Title}」播完 ⇒ 自动接下一档「{next.Title}」（{next.StartTime}）", true);
			if (await PlayReplayAsync(next, ch)) return;
			Log("[replay] 下一档起播失败 ⇒ 回直播", true);
		}
		else
		{
			Log($"[replay] 「{prog.Title}」播完，后面没有可回看的节目 ⇒ 回直播", true);
		}
		_replayProg = null;
		PlayChannel(ch.Name);
	}

	



	async Task PlayTimeshiftAsync(int minutesBack)
	{
		var ch = _current;
		if (ch == null || string.IsNullOrEmpty(ch.Pid) || string.IsNullOrEmpty(ch.CnlId)) return;
		if (minutesBack <= 0) { PlayChannel(ch.Name); return; }

		_channelLive = false;
		_playbackLabel = $"时移中 · -{minutesBack} 分钟";
		BtnBackToLive.Visibility = Visibility.Visible;   
		
		
		_replayProg = null;
		NowPlaying.Text = "正在播出：";
		NowPlaying.Foreground = NowLabelRed;
		UpdateProgramDisplay(_epgCache);
		SetStatus($"时移 · 回到 {minutesBack} 分钟前…", StatusKind.Busy);
		long pb = DateTimeOffset.UtcNow.ToUnixTimeSeconds() - minutesBack * 60L;
		var r = await YspAndroidLive.ResolveAsync(ch.CnlId, ch.Pid, pb, null, m => Log(m));
		if (r == null)
		{
			SetStatus($"时移失败：{YspAndroidLive.LastError}", StatusKind.Error);
			return;
		}
		try
		{
			_decServer ??= new LocalDecryptServer();
			LocalDecryptServer.Log = m => Log(m);
			_decServer.Start();
			_decServer.EnsureCore(ch.Pid);
			var local = LocalDecryptServer.LocalPlaylistUrl(r.Url, ch.CnlId);
			PlayVlc(local, $"{ch.Name}（时移-{minutesBack}分）");
			_isPlaying = true;
			BtnPlay.Content = "⏸ 暂停";
			SetStatus($"时移中 · -{minutesBack} 分钟（右键可回到直播）", StatusKind.Busy);
			UpdateChannelListVisual();
		}
		catch (Exception ex)
		{
			SetStatus($"时移失败：{ex.Message}", StatusKind.Error);
		}
	}

	
	void EpgStrip_Click(object sender, System.Windows.Input.MouseButtonEventArgs e)
	{
		ShowEpgOverlay();
	}

	
	
	
	
	void BtnEpg_Click(object sender, RoutedEventArgs e)
	{
		e.Handled = true;
		ShowEpgOverlay();
	}

	
	void BtnBackToLive_Click(object sender, RoutedEventArgs e)
	{
		
		e.Handled = true;
		if (_current != null) PlayChannel(_current.Name);
	}

	
	void ShowEpgOverlay()
	{
		if (_current == null || string.IsNullOrEmpty(_current.Pid) || _current.Pid == "0")
		{
			SetStatus("该频道没有节目单", StatusKind.Busy);
			return;
		}
		
		
		var w = new EpgOverlayWindow(_current, _replayProg) { Owner = this };
		w.ReplayRequested += (prog, ch) =>
		{
			w.Close();
			_ = PlayReplayAsync(prog, ch);
		};
		w.ShowDialog();
	}

	MenuItem MakeMenuItem(string text, Action action)
    {
        var item = new MenuItem { Header = text, Style = (Style)FindResource("DarkMenuItem") };
        item.Click += (_, _) => action();
        return item;
    }

    MenuItem MakeSubMenu(string text)
    {
        return new MenuItem { Header = text + "  ▸", Style = (Style)FindResource("DarkMenuItem") };
    }

    void ToggleFullscreen()
    {
        _fullscreen = !_fullscreen;
        if (_fullscreen)
        {
            _fsRestoreRect = new Rect(Left, Top, Width, Height);
            _fsRestoreState = WindowState;
            _wasMaximizedBeforeFs = _isMaximized;
            ResizeMode = ResizeMode.NoResize;
            TitleBarRow.Height = new GridLength(0);
            OuterBorder.CornerRadius = new CornerRadius(0);
            OuterBorder.BorderThickness = new Thickness(0);
            WindowChrome.SetWindowChrome(this, null);
            Topmost = true;
            WindowState = WindowState.Maximized;
            
            LeftPane.Margin = new Thickness(0);
            _uiVisible = false;
            





            StatusBar.Visibility = Visibility.Collapsed;
            EpgStrip.Visibility = Visibility.Collapsed;
            ApplyFullscreenUI();
            SetFullscreenCursor(Cursors.None);
            _lastMoveTime = DateTime.Now;
            GetCursorPos(ref _lastMousePos);
            _pollTimer = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(300) };
            _pollTimer.Tick += FullscreenPollMouse;
            _pollTimer.Start();
        }
        else
        {
            _pollTimer?.Stop(); _pollTimer = null;
            _hideTimer?.Stop(); _hideTimer = null;
            SetFullscreenCursor(Cursors.Arrow);
            _uiVisible = true;
            SidebarCol.Width = _sidebarWidth;   
            Sidebar.Visibility = Visibility.Visible;
            BottomBar.Visibility = Visibility.Visible;
            
            StatusBar.Visibility = Visibility.Visible;
            EpgStrip.Visibility = Visibility.Visible;
            
            LeftPane.Margin = new Thickness(8, 0, 0, 0);
            Topmost = false;
            ResizeMode = ResizeMode.CanResize;
            TitleBarRow.Height = new GridLength(36);
            OuterBorder.CornerRadius = new CornerRadius(10);
            OuterBorder.BorderThickness = new Thickness(1);
            
            WindowState = _fsRestoreState;
            _isMaximized = _wasMaximizedBeforeFs;
            BtnMaxRestore.Content = _isMaximized ? "❐" : "□";
            WindowChrome.SetWindowChrome(this, new WindowChrome { CaptionHeight = 0, GlassFrameThickness = new Thickness(0),
                CornerRadius = new CornerRadius(10), ResizeBorderThickness = new Thickness(4) });
            Left = _fsRestoreRect.Left;
            Top = _fsRestoreRect.Top;
            Width = _fsRestoreRect.Width;
            Height = _fsRestoreRect.Height;
        }
    }

    void FullscreenPollMouse(object? s, EventArgs e)
    {
        var pos = new POINT();
        GetCursorPos(ref pos);
        
        if (pos.X != _lastMousePos.X || pos.Y != _lastMousePos.Y)
        {
            _lastMoveTime = DateTime.Now;
            _lastMousePos = pos;
            if (!_uiVisible)
            {
                _uiVisible = true;
                ApplyFullscreenUI();
                SetFullscreenCursor(Cursors.Arrow);
            }
        }
        else if (_uiVisible && (DateTime.Now - _lastMoveTime).TotalSeconds > 2)
        {
            _uiVisible = false;
            ApplyFullscreenUI();
            SetFullscreenCursor(Cursors.None);
        }
    }

    
    
    
    
    
    
    
    
    const double FsSidebarMaxPx = 360;

    
    GridLength SidebarWidthForCurrentMode()
    {
        if (!_fullscreen) return _sidebarWidth;
        
        double w = ActualWidth > 0 ? ActualWidth : SystemParameters.PrimaryScreenWidth;
        return new GridLength(Math.Min(w * 0.30, FsSidebarMaxPx));   
    }

    void ApplyFullscreenUI()
    {
        if (_uiVisible)
        {
            SidebarCol.Width = SidebarWidthForCurrentMode();   
            Sidebar.Visibility = Visibility.Visible;
            BottomBar.Visibility = Visibility.Visible;
        }
        else
        {
            SidebarCol.Width = new GridLength(0);
            Sidebar.Visibility = Visibility.Collapsed;
            BottomBar.Visibility = Visibility.Collapsed;
        }
    }

    bool _isPlaying;

    async void BtnPlay_Click(object s, RoutedEventArgs e)
    {
        if (!_isPlaying)
        {
            
            if (VLC_MODE && _vlcUrl.Length > 0 && _vlcMp?.Media != null)
            {
                try
                {
                    _vlcMp.Play();
                    _isPlaying = true;
                    BtnPlay.Content = "⏸ 暂停";
                    StatusText.Text = $"播放中 · {_playingChannelName}";
                    return;
                }
                catch { }
            }
            if (_selectedTile != null) PlayChannel(_selectedTile.Name);
        }
        else
        {
            _isPlaying = false;
            BtnPlay.Content = "▶ 播放";
            NowPlaying.Text = "正在播出：";
            StatusText.Text = "已暂停";
            if (_vlcMp != null) { try { _vlcMp.Pause(); } catch { } }
        }
    }

    async void BtnStop_Click(object s, RoutedEventArgs e)
    {
        _isPlaying = false;
        BtnPlay.Content = "▶ 播放";
        if (VLC_MODE) StopVlc();
        BtnStop_EpgDisabled();
        
        
        NowPlaying.Text = "已停止";
        StatusText.Text = "就绪";
    }

    void BtnPrev_Click(object s, RoutedEventArgs e) => PlayAdjacent(-1);
    void BtnNext_Click(object s, RoutedEventArgs e) => PlayAdjacent(1);
    void BtnFull_Click(object s, RoutedEventArgs e) => ToggleFullscreen();

    void TitleBar_Drag(object s, MouseButtonEventArgs e) { if (e.ClickCount == 1) DragMove(); }
    void BtnMinimize_Click(object s, RoutedEventArgs e) => WindowState = WindowState.Minimized;
    bool _isMaximized;
    bool _wasMaximizedBeforeFs;  
    void BtnMaxRestore_Click(object s, RoutedEventArgs e)
    {
        if (_isMaximized)
        {
            _isMaximized = false;
            WindowState = WindowState.Normal;
            Left = _normalRect.Left; Top = _normalRect.Top;
            Width = _normalRect.Width; Height = _normalRect.Height;
            BtnMaxRestore.Content = "□";
        }
        else
        {
            
            _isMaximized = true;
            _normalRect = new Rect(Left, Top, Width, Height);
            var wa = SystemParameters.WorkArea;
            WindowState = WindowState.Normal;
            Left = wa.Left; Top = wa.Top;
            Width = wa.Width; Height = wa.Height;
            BtnMaxRestore.Content = "❐";
        }
    }
    void BtnClose_Click(object s, RoutedEventArgs e) => Close();
    void TitleBtn_MouseEnter(object s, MouseEventArgs e) { }
    void TitleBtn_MouseLeave(object s, MouseEventArgs e) { }


    void VolSlider_ValueChanged(object s, RoutedPropertyChangedEventArgs<double> e)
    {
        
        if (_vlcMp != null) { try { _vlcMp.Volume = (int)VolSlider.Value; } catch { } }
    }

    void Log(string msg, bool userFacing = false)
    {
        
        
        if (DEBUG_LOG)
            try { File.AppendAllText(System.IO.Path.Combine(AppDir, "player-debug.log"),
                $"[{DateTime.Now:HH:mm:ss.fff}] [CS] {msg}\n"); } catch { }
        
        if (!DEBUG_LOG && !userFacing) return;
        
        if (msg.Contains("auth签名") || msg.Contains("MEDIA") || msg.Contains("wasm")
            || msg.Contains("cKey") || msg.Contains("yspticket") || msg.Contains("player.served")
            || msg.Contains("[JS]") || msg.Contains("m3u8获取") || msg.Contains("Go 代理"))
            return;
        SetStatus(msg, StatusKind.Normal);
    }

    protected override void OnClosed(EventArgs e)
    {
        _loadCts?.Cancel();
        
        base.OnClosed(e);
    }
}

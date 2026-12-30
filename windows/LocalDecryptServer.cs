using System.Net;
using System.Net.Http;
using System.Net.Sockets;
using System.Collections.Concurrent;

namespace PalmTVDesktop;























internal sealed class LocalDecryptServer : IDisposable
{
    internal const int Port = 18899;
    internal const string M3U8_MIME = "application/vnd.apple.mpegurl";
    internal const string TS_MIME = "video/mp2t";

    
    internal static Action<string>? Log;

    static readonly HttpClient Http = new(new SocketsHttpHandler
    {
        AllowAutoRedirect = true,
        AutomaticDecompression = System.Net.DecompressionMethods.All,
        

        ConnectTimeout = TimeSpan.FromSeconds(25),
        PooledConnectionLifetime = TimeSpan.FromMinutes(5),
    })
    { Timeout = TimeSpan.FromSeconds(30) };

    
    const string UpUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36";

    
    const string JstvUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    
    
    
    
    
    
    static void ApplyUpstreamHeaders(HttpRequestMessage req, string url)
    {
        bool jstv = url.Contains("jstv.com", StringComparison.OrdinalIgnoreCase);
        req.Headers.TryAddWithoutValidation("User-Agent", jstv ? JstvUa : UpUa);
        req.Headers.TryAddWithoutValidation("Referer",
            jstv ? "https://live.jstv.com/" : "https://yangshipin.cn/");
        if (jstv) req.Headers.TryAddWithoutValidation("Origin", "https://live.jstv.com");
    }

    TcpListener? _listener;
    CancellationTokenSource? _cts;
    Task? _accept;
    int _port;                       
    string _coreKey = "";            

    
    readonly ConcurrentDictionary<string, byte[]> _segCache = new();
    readonly ConcurrentQueue<string> _segOrder = new();
    const int SegCacheMax = 24;

    internal int Port2 => _port;
    internal string CoreKey => _coreKey;

    
    
    
    
    
    internal static bool IsNoDecryptUrl(string url)
    {
        var u = url.ToLowerInvariant();
        
        
        
        
        
        
        
        if (u.Contains("pid=600002516")) return true;
        return u.Contains("mobilelive") || u.Contains("m3u8_with_time_tag");
    }

    
    
    
    
    
    
    
    
    
    
    
    
    
    
    
    internal static bool IsNoDecryptPlaylist(string playlistText)
        => playlistText.Contains("#EXT-QQHLS", StringComparison.OrdinalIgnoreCase);

    
    
    
    
    
    
    
    
    
    string _lastPlaylistUrl = "";
        
        static long _lastPlaylistAtMs;

    byte[] DecryptSelfChecked(byte[] data)
    {
        
        
        
        
        
        
        if (!Sm4C.TryDecrypt((byte[])data.Clone(), ActivePid, out var plain, out var info))
        {
            Log?.Invoke($"[dec] seg {data.Length}B 直通（{Sm4C.LastReason}）");
            return data;
        }
        Log?.Invoke($"[dec] seg {data.Length}B sm4c 已解密 {info}");
        return plain;
    }

    
    
    
    
    
    List<string> TagCandidates()
    {
        var list = new List<string>();
        void Add(string? v)
        {
            if (string.IsNullOrEmpty(v) || v.Length < 6 || v.Length > 14) return;
            if (!long.TryParse(v, out _)) return;
            if (!list.Contains(v)) list.Add(v);
        }
        Add(DateTimeOffset.UtcNow.ToUnixTimeMilliseconds().ToString());
        try
        {
            var q = new Uri(_lastPlaylistUrl).Query.TrimStart('?');
            foreach (var kv in q.Split('&'))
            {
                var p = kv.Split('=', 2);
                if (p.Length != 2) continue;
                var v = p[1];
                if (v.Length < 9 || v.Length > 13 || !long.TryParse(v, out var n)) continue;
                if (n > 1_000_000_000 && n < 10_000_000_000) Add((n * 1000).ToString());  
                Add(n.ToString());
            }
        }
        catch { }
        Add("1788255533974");                                   
        return list;
    }

    void EnsureCoreWithTag(string tag)
    {
        
        
        if (_coreInited) return;
        _coreInited = true;
        _coreKey = tag;
        Log?.Invoke("[dec] sm4c 解密就绪（首片，无内核初始化）");
    }

    
    internal void Start()
    {
        if (_listener != null) return;
        var cts = new CancellationTokenSource();
        var lis = new TcpListener(IPAddress.Loopback, Port);
        lis.Start();
        _port = ((IPEndPoint)lis.LocalEndpoint).Port;
        _cts = cts;
        _listener = lis;
        _accept = Task.Run(() => AcceptLoopAsync(lis, cts.Token));
        Log?.Invoke($"[dec] 已监听 127.0.0.1:{_port}");
    }

    
    
    
    internal static string LocalPlaylistUrl(string remoteM3u8, string chanKey = "")
        => $"http://127.0.0.1:{Port}/local.m3u8?u={Uri.EscapeDataString(remoteM3u8)}" +
           (string.IsNullOrEmpty(chanKey) ? "" : $"&ck={Uri.EscapeDataString(chanKey)}");

    
    
    
    
    
    
    
    
    const string CmgActiveUrl = "https://yangshipin.cn/tv/home?pid=600001859";

    
    
    
    
    
    
    
    
    
    
    
    
    
    
    
    
    
    internal void EnsureCore(string pid)
    {
        lock (this)
        {
            







            bool changed = !string.Equals(ActivePid, pid ?? "", StringComparison.Ordinal);
            ActivePid = pid ?? "";
            if (changed)
            {
                _segCache.Clear();
                _segOrder.Clear();
            }
            if (_coreInited) return;
            
            
            
            
            const string tag = "1788255533974";
            
            
            
            
            
            var useFixedUrl = string.Equals(
                Environment.GetEnvironmentVariable("PALM_ACTIVEURL"), "fixed",
                StringComparison.OrdinalIgnoreCase);
            var activeUrl = (useFixedUrl || string.IsNullOrEmpty(pid))
                ? CmgActiveUrl
                : $"https://yangshipin.cn/tv/home?pid={pid}";
            




            
            _coreInited = true;
            _coreKey = tag;
            Log?.Invoke($"[dec] sm4c 解密就绪（无内核初始化）pid={ActivePid} " +
                        $"({(useFixedUrl ? "固定" : "按频道")} activeURL={activeUrl})");
        }
    }

    
    internal static string ActivePid = "";

    
    static bool _coreInited;

    

    async Task AcceptLoopAsync(TcpListener lis, CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            TcpClient c;
            try { c = await lis.AcceptTcpClientAsync(ct); }
            catch (OperationCanceledException) { break; }
            catch (Exception ex) { Log?.Invoke($"[dec] accept 异常: {ex.Message}"); continue; }
            _ = Task.Run(() => HandleAsync(c), CancellationToken.None);
        }
    }

    async Task HandleAsync(TcpClient c)
    {
        try
        {
            using (c)
            {
                c.NoDelay = true;
                using var s = c.GetStream();
                var reqLine = await ReadRequestLineAsync(s).ConfigureAwait(false);
                if (reqLine == null) return;
                var parts = reqLine.Split(' ');
                if (parts.Length < 2) { await RespondAsync(s, 400, "text/plain", Array.Empty<byte>(), false); return; }
                var method = parts[0].ToUpperInvariant();
                var target = parts[1];
                bool head = method == "HEAD";
                int q = target.IndexOf('?');
                var path = q < 0 ? target : target[..q];
                var query = q < 0 ? "" : target[(q + 1)..];
                Log?.Invoke($"[dec] {method} {path}");

                switch (path)
                {
                    case "/health":
                        await RespondAsync(s, 200, "text/plain", "ok"u8.ToArray(), head);
                        return;

                    case "/local.m3u8":
                        await ServePlaylistAsync(s, query, head);
                        return;

                    case "/local-seg":
                        await ServeSegmentAsync(s, query, head);
                        return;

                    default:
                        await RespondAsync(s, 404, "text/plain", Array.Empty<byte>(), head);
                        return;
                }
            }
        }
        catch (Exception ex) { Log?.Invoke($"[dec] 连接异常: {ex.Message}"); }
    }

    
    static async Task<string?> ReadRequestLineAsync(NetworkStream s)
    {
        var buf = new byte[8192];
        int total = 0;
        var deadline = DateTime.UtcNow.AddSeconds(10);
        while (DateTime.UtcNow < deadline)
        {
            int n = await s.ReadAsync(buf.AsMemory(total)).ConfigureAwait(false);
            if (n <= 0) return null;
            total += n;
            var text = System.Text.Encoding.ASCII.GetString(buf, 0, total);
            if (text.Contains("\r\n\r\n") || total >= buf.Length) return text.Split("\r\n")[0];
        }
        return null;
    }

    

    
    async Task ServePlaylistAsync(NetworkStream s, string query, bool head)
    {
        var remote = Param(query, "u");
        if (string.IsNullOrEmpty(remote)) { await RespondAsync(s, 400, "text/plain", Array.Empty<byte>(), head, "缺 u"); return; }
        try
        {
            using var req = new HttpRequestMessage(HttpMethod.Get, remote);
            ApplyUpstreamHeaders(req, remote);
            using var resp = await Http.SendAsync(req).ConfigureAwait(false);
            if (!resp.IsSuccessStatusCode)
            {
                Log?.Invoke($"[dec] playlist 上游 HTTP {(int)resp.StatusCode}");
                await RespondAsync(s, 502, "text/plain", Array.Empty<byte>(), head, $"上游 {(int)resp.StatusCode}");
                return;
            }
            var text = await resp.Content.ReadAsStringAsync().ConfigureAwait(false);
            var ck = Param(query, "ck");                            
            
            
            
            
            
            
            var noDec = IsNoDecryptUrl(remote) || IsNoDecryptPlaylist(text);
            _lastPlaylistUrl = remote;

            
            
            _ = ExtractQueryValue(remote, "svrtime");
            var rawSuffix = noDec ? "&raw=1" : "";
            if (noDec) Log?.Invoke("[dec] 明文流（mobilelive / m3u8_with_time_tag）⇒ 分片直通不解密");
            var baseUri = new Uri(remote);
            var sb = new System.Text.StringBuilder(text.Length + 512);
            int seq = 0;

            




            double maxDur = 0;
            foreach (var ln in text.Split('\n'))
            {
                var tl = ln.Trim();
                if (!tl.StartsWith("#EXTINF:", StringComparison.Ordinal)) continue;
                var num = tl.Substring(8).Split(',')[0].Trim();
                if (double.TryParse(num, System.Globalization.NumberStyles.Float,
                                    System.Globalization.CultureInfo.InvariantCulture, out var d) && d > maxDur)
                    maxDur = d;
            }
            int targetDur = Math.Max(2, (int)Math.Ceiling(maxDur));
            foreach (var raw in text.Split('\n'))
            {
                var line = raw.TrimEnd('\r');
                var t = line.Trim();
                if (t.Length == 0 || t.StartsWith('#'))
                {
                    
                    
                    
                    
                    
                    
                    if (t.StartsWith("#EXT-X-TARGETDURATION", StringComparison.Ordinal))
                    {
                        sb.Append($"#EXT-X-TARGETDURATION:{targetDur}").Append("\r\n");
                        continue;
                    }
                    
                    sb.Append(RewriteTagUris(line, baseUri, ck)).Append("\r\n");
                    continue;
                }
                
                var abs = Uri.TryCreate(baseUri, t, out var u) ? u.ToString() : t;
                var key = BuildSegKey(ck, abs, seq++);
                sb.Append($"local-seg?u={Uri.EscapeDataString(abs)}&k={Uri.EscapeDataString(key)}{rawSuffix}\r\n");
            }
            var body = System.Text.Encoding.UTF8.GetBytes(sb.ToString());
            
            var nowMs = Environment.TickCount64;
            var gap = _lastPlaylistAtMs > 0 ? (nowMs - _lastPlaylistAtMs).ToString() + "ms" : "（首次）";
            _lastPlaylistAtMs = nowMs;
            Log?.Invoke($"[dec] playlist 改写完成（{seq} 片）清单请求间隔={gap} TARGETDURATION→ {targetDur}（实测最大分片 {maxDur:F1}s）");
            await RespondAsync(s, 200, M3U8_MIME, body, head);
        }
        catch (Exception ex) { Log?.Invoke($"[dec] playlist 失败: {ex.Message}"); await RespondAsync(s, 502, "text/plain", Array.Empty<byte>(), head); }
    }

    
    static string RewriteTagUris(string line, Uri baseUri, string ck)
    {
        int i = line.IndexOf("URI=", StringComparison.Ordinal);
        if (i < 0) return line;
        int q1 = line.IndexOf('"', i);
        if (q1 < 0) return line;
        int q2 = line.IndexOf('"', q1 + 1);
        if (q2 < 0) return line;
        var uri = line[(q1 + 1)..q2];
        var abs = Uri.TryCreate(baseUri, uri, out var u) ? u.ToString() : uri;
        var key = BuildSegKey(ck, abs, -1);
        return line[..q1] + $"\"local-seg?u={Uri.EscapeDataString(abs)}&k={Uri.EscapeDataString(key)}\"" + line[(q2 + 1)..];
    }

    
    static string BuildSegKey(string ck, string absUrl, int seq)
    {
        
        var pid = ExtractQueryValue(absUrl, "pid") ?? ExtractQueryValue(absUrl, "livepid") ?? "";
        return $"{(ck.Length > 0 ? ck : pid)}|{seq}|{absUrl.GetHashCode():x8}";
    }

    static string? ExtractQueryValue(string url, string name)
    {
        try
        {
            var u = new Uri(url);
            foreach (var kv in u.Query.TrimStart('?').Split('&'))
            {
                var p = kv.Split('=', 2);
                if (p.Length == 2 && p[0] == name) return p[1];
            }
        }
        catch { }
        return null;
    }

    
    async Task ServeSegmentAsync(NetworkStream s, string query, bool head)
    {
        var remote = Param(query, "u");
        var key = Param(query, "k");
        if (string.IsNullOrEmpty(remote)) { await RespondAsync(s, 400, "text/plain", Array.Empty<byte>(), head, "缺 u"); return; }

        if (head) { await RespondAsync(s, 200, TS_MIME, Array.Empty<byte>(), true); return; }

        
        var isRaw = Param(query, "raw") == "1";

        if (key.Length > 0 && _segCache.TryGetValue(key, out var cached))
        {
            await RespondAsync(s, 200, TS_MIME, cached, false);
            return;
        }
        
        
        try
        {
            
            var swSeg = System.Diagnostics.Stopwatch.StartNew();
            using var req = new HttpRequestMessage(HttpMethod.Get, remote);
            ApplyUpstreamHeaders(req, remote);
            using var resp = await Http.SendAsync(req).ConfigureAwait(false);
            if (!resp.IsSuccessStatusCode)
            {
                Log?.Invoke($"[dec] seg 上游 HTTP {(int)resp.StatusCode}");
                await RespondAsync(s, 502, "text/plain", Array.Empty<byte>(), false, $"上游 {(int)resp.StatusCode}");
                return;
            }
            var data = await resp.Content.ReadAsByteArrayAsync().ConfigureAwait(false);
            long msDl = swSeg.ElapsedMilliseconds;      
            byte[] st;
            if (isRaw)
            {
                st = data;                                       
                Log?.Invoke($"[dec] seg（明文流）直通未解密 {data.Length}B");
            }
            else if (Sm4C.TryDecrypt(data, ActivePid, out var sm4, out var sm4Info))
            {
                
                st = sm4;
                Log?.Invoke($"[dec] seg {data.Length}B {sm4Info}（下载 {msDl}ms / 解密 {swSeg.ElapsedMilliseconds - msDl}ms）");
            }
            else
            {
                


                st = data;
                Log?.Invoke($"[dec] seg {data.Length}B 非 sm4c（{Sm4C.LastReason}）⇒ 原样直通");
            }
            if (key.Length > 0)
            {
                _segCache[key] = st;
                _segOrder.Enqueue(key);
                while (_segOrder.Count > SegCacheMax && _segOrder.TryDequeue(out var old)) _segCache.TryRemove(old, out _);
            }
            await RespondAsync(s, 200, TS_MIME, st, false);
        }
        catch (Exception ex)
        {
            Log?.Invoke($"[dec] seg 失败: {ex.Message}");
            await RespondAsync(s, 502, "text/plain", Array.Empty<byte>(), false);
        }
    }

    

    static string Param(string query, string name)
    {
        foreach (var kv in query.Split('&', StringSplitOptions.RemoveEmptyEntries))
        {
            var p = kv.Split('=', 2);
            if (p.Length == 2 && p[0] == name) return Uri.UnescapeDataString(p[1].Replace('+', ' '));
        }
        return "";
    }

    static async Task RespondAsync(NetworkStream s, int code, string mime, byte[] body, bool head, string? note = null)
    {
        var head2 = $"HTTP/1.1 {code} {Reason(code)}\r\n" +
                    $"Content-Type: {mime}\r\n" +
                    $"Content-Length: {body.Length}\r\n" +
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Cache-Control: no-store\r\n" +
                    "Connection: close\r\n\r\n";
        var hb = System.Text.Encoding.ASCII.GetBytes(head2);
        await s.WriteAsync(hb).ConfigureAwait(false);
        if (!head && body.Length > 0) await s.WriteAsync(body).ConfigureAwait(false);
        if (note != null) Log?.Invoke($"[dec] → {code} {note}");
        await s.FlushAsync().ConfigureAwait(false);
    }

    static string Reason(int code) => code switch
    {
        200 => "OK", 400 => "Bad Request", 404 => "Not Found", 503 => "Service Unavailable", _ => "Bad Gateway"
    };

    public void Dispose()
    {
        try { _cts?.Cancel(); } catch { }
        try { _listener?.Stop(); } catch { }
        _listener = null;
    }
}

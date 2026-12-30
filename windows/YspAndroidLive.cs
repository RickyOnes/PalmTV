using System;
using System.Collections.Generic;
using System.Net;
using System.Net.Http;
using System.Text.Json;
using System.Threading.Tasks;

namespace PalmTVDesktop;














internal static class YspAndroidLive
{
    const string Host = "https://liveinfo.ysp.cctv.cn/";
    const string Ua = "qqlive";
    const string Platform = "4330303";              
    const string CkeyVer = "V8.26.1034.0171";

    
    internal const string Guid = "YOUR_DEVICE_GUID";

    
    const string Spvcode =
        "MSgzMDoyMTYwLDYwOjIxNjAsOTA6MTQ0MCwxMjA6MTQ0MHwzMDoyMTYwLDYwOjIxNjAsOTA6MTQ0MCwxMjA6MTQ0MCk7" +
        "MigzMDoxNDQwLDYwOjEwODAsOTA6NzIwLDEyMDo3MjB8MzA6MTQ0MCw2MDoxMDgwLDkwOjcyMCwxMjA6NzIwKQ==";

    
    const string Estid = "zg+Ym3rNTnD6DWvhotJfotqgIWJ4Ihv5ouS3Ht1hDVeVyxYbTsD6Htm5HtDjIhAjHai=";

    
    
    
    
    
    internal const long LiveShiftSec = 10;

    
    const int MaxAttempts = 3;

    internal sealed record Result(string Url, string Defn, long PlaybackStart);

    static readonly HttpClient Http = new(new HttpClientHandler
    {
        AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate,
    })
    { Timeout = TimeSpan.FromSeconds(12) };

    
    internal static string? LastError { get; private set; }

    
    internal static int LastIretcode { get; private set; }

    
    
    
    
    
    
    
    
    
    internal static async Task<Result?> ResolveAsync(
        string cnlid, string livepid, long? playbackTime, long? endTime,
        Action<string>? log = null, int attempt = 0)
    {
        LastError = null;
        LastIretcode = 0;
        long nowSec = DateTimeOffset.UtcNow.ToUnixTimeSeconds();

        
        string? ck = PalmTVCore.GenCKeyAndroid(cnlid, nowSec, Guid);
        if (string.IsNullOrEmpty(ck))
        {
            LastError = "cKey 生成失败";
            log?.Invoke($"[android-live] cKey 生成失败（原生）：{PalmTVCore.LastSignError}");
            return null;
        }

        var q = new List<KeyValuePair<string, string>>
        {
            
            new("spacode", "23"), new("app_version", "305030"), new("spwm", "2"), new("hevclv", "26"),
            new("platform", Platform), new("sdtfrom", "v5028"), new("stream", "3"),
            new("sphttps", "0"), new("spdynamicrange", "1"), new("refer_pageId", "page_tv_500102"),
            new("wxopenid", ""), new("spdemuxer", "14"), new("spvcode", Spvcode), new("sphdrfps", "60"),
            new("qq", ""), new("defnsrc", "3"), new("estid", Estid),
            new("appVer", CkeyVer), new("defn", "auto"), new("encryptVer", "4.2"),
            new("spdrm", "2"), new("pageId", "page_tv_500102"), new("newnettype", "1"),
            new("spflvaudio", "1"), new("adjust", "1"), new("vip_status", "0"), new("spflv", "1"),
            new("uhd_flag", "4"), new("cmd", "2"), new("otype", "json"), new("caplv", "1"),
            
            new("cKey", ck),
            new("fntick", nowSec.ToString()),
            new("guid", Guid),
            new("cnlid", cnlid),
            new("livepid", livepid),
            new("randnum", Random.Shared.NextDouble().ToString("F16")),
            new("flowid", System.Guid.NewGuid().ToString("N") +
                          DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() + "_" + Platform),
        };
        if (playbackTime.HasValue) q.Add(new("playbacktime", playbackTime.Value.ToString()));

        string url = Host + "?" + string.Join("&", q.ConvertAll(kv =>
            WebUtility.UrlEncode(kv.Key) + "=" + WebUtility.UrlEncode(kv.Value)));

        string text;
        try
        {
            using var req = new HttpRequestMessage(HttpMethod.Get, url);
            req.Headers.TryAddWithoutValidation("User-Agent", Ua);
            req.Headers.TryAddWithoutValidation("UID", Guid);
            using var resp = await Http.SendAsync(req).ConfigureAwait(false);
            text = await resp.Content.ReadAsStringAsync().ConfigureAwait(false);
        }
        catch (Exception ex)
        {
            LastError = $"取流请求异常：{ex.GetType().Name}";
            log?.Invoke($"[android-live] 请求异常 {ex.GetType().Name}: {ex.Message}");
            return null;
        }

        try
        {
            using var doc = JsonDocument.Parse(text);
            var root = doc.RootElement;
            int code = root.TryGetProperty("iretcode", out var ce) && ce.TryGetInt32(out var cv) ? cv : -1;
            int detail = root.TryGetProperty("iretdetailcode", out var de) && de.TryGetInt32(out var dv) ? dv : 0;
            LastIretcode = code;

            
            JsonElement data = root.TryGetProperty("data", out var de2) && de2.ValueKind == JsonValueKind.Object
                ? de2 : root;

            string playRaw = Str(data, "playurl");
            if (string.IsNullOrEmpty(playRaw)) playRaw = Str(root, "playurl");
            playRaw = playRaw.Replace("\\u0026", "&");

            string defn = Str(data, "defn");
            if (string.IsNullOrEmpty(defn)) defn = Str(root, "defn");

            long pbStart = 0;
            if (root.TryGetProperty("playback", out var pb) && pb.ValueKind == JsonValueKind.Object &&
                pb.TryGetProperty("playbackstart", out var ps) && ps.TryGetInt64(out var psv))
                pbStart = psv;

            if (code != 0 || string.IsNullOrEmpty(playRaw))
            {
                string errinfo = Str(root, "errinfo");
                LastError = string.IsNullOrEmpty(errinfo) ? $"取流失败（iretcode={code}）" : errinfo;
                log?.Invoke($"[android-live] 取流失败 iretcode={code} detail={detail} " +
                            $"cnlid={cnlid} pb={playbackTime} body={Trunc(text, 320)}");

                
                if ((code == 32 || code == 12) && attempt + 1 < MaxAttempts)
                {
                    await Task.Delay(250).ConfigureAwait(false);
                    log?.Invoke($"[android-live] iretcode={code} ⇒ 第 {attempt + 2}/{MaxAttempts} 次尝试");
                    return await ResolveAsync(cnlid, livepid, playbackTime, endTime, log, attempt + 1)
                        .ConfigureAwait(false);
                }
                return null;
            }

            
            string play = playRaw;
            if (playbackTime.HasValue && endTime.HasValue &&
                endTime.Value > playbackTime.Value + 5 &&
                playRaw.IndexOf("endtime=", StringComparison.OrdinalIgnoreCase) < 0)
            {
                play = playRaw + (playRaw.Contains('?') ? "&" : "?") + "endtime=" + endTime.Value;
            }

            log?.Invoke($"[android-live] 取流 OK defn={defn} pb={playbackTime} start={pbStart} " +
                        $"url={Trunc(play, 110)}");
            return new Result(play, defn, pbStart);
        }
        catch (Exception ex)
        {
            LastError = $"响应解析失败：{ex.GetType().Name}";
            log?.Invoke($"[android-live] 解析失败 {ex.GetType().Name}: {ex.Message} body={Trunc(text, 240)}");
            return null;
        }
    }

    static string Str(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.String ? (v.GetString() ?? "") : "";

    static string Trunc(string s, int n) => s.Length <= n ? s : s[..n];
}

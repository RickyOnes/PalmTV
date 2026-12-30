using PalmTVDesktop;
using System;
using System.Collections.Generic;
using System.IO;
























internal static class IptvChannels
{
    const string FileName = "iptv-local.m3u";

    
    internal static string UserPath => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "WinPalmTV", FileName);

    
    
    
    
    
    
    
    static readonly (string name, string url)[] BuiltIn =
    {
        ("广州电视",   "https://tencentplaybusiness.gztv.com/live/zonghes.m3u8"),
        ("广州新闻",   "https://tencentplay.gztv.com/live/nanguodushi.m3u8?txSecret=550af55c0ea34ce492748481415b6dfa&txTime=1903e7b17de"),
        ("哈尔滨电影", "https://stream.hrbtv.net/yspd/playlist.m3u8"),
        ("哈尔滨综合", "https://stream.hrbtv.net/xwzh/playlist.m3u8?_upt=ef41dd531755913594"),
        ("吉林都市",   "http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/7e8474e6daea44ccaa5aa2300191439e/index.m3u8"),
        ("吉林乡村",   "http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/3ffc4824dce54b92be185555923ce382/index.m3u8"),
        ("吉林生活",   "http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/0a76740c72b74fabae611845aa21e06a/index.m3u8"),
        ("吉林影视",   "http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/906341e6f19b4c4bacdc89941eb85d12/index.m3u8"),
        ("农林卫视",   "http://124.116.183.146:9901/tsfile/live/1004_1.m3u8"),
        ("山东教育",   "https://test1.live.sdetv.com.cn/live/dianshizhibo/playlist.m3u8"),
        ("四平综合",   "http://stream2.jlntv.cn/sptv/sd/live.m3u8?_upt=f27750421743154598"),
        ("通化新闻",   "http://lsfb.avap.jilintv.cn/zqvk7vpj/channel/43ea5771aa44421591f9dfd2b71f1b9b/index.m3u8"),
        ("赤峰综合",   "http://play1-qk.nmtv.cn/live/1735546697341033.m3u8"),
        ("香港卫视",   "https://hkstv.tv/api/m3u8-proxy?url=http%3A%2F%2Fwebcast.hkstv.tv%2Flivestream%2Fmutfysrq%2Fplaylist.m3u8"),
        ("金鹰卡通",   "http://59.39.89.130:60901/tsfile/live/0125_25.m3u8?key=txiptv&playlive=1&authid=0"),
    };

    
    internal static int LastCount { get; private set; }

    
    internal static int LastUserCount { get; private set; }

    
    internal static List<TvChannel> Load()
    {
        var list = new List<TvChannel>();
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);

        
        
        
        
        
        for (int i = 0; i < BuiltIn.Length; i++)
        {
            var (name, url) = BuiltIn[i];
            if (seen.Add(url)) list.Add(Make("iptv-" + i, name, url));
        }

        
        
        int ui = 0;
        foreach (var e in LoadFile(UserPath))
        {
            if (seen.Add(e.url)) list.Add(Make("iptv-u" + ui++, e.name, e.url));
        }
        LastUserCount = ui;

        LastCount = list.Count;
        return list;
    }

    
    internal static List<(string name, string url)> LoadUser() => LoadFile(UserPath);

    
    
    
    
    internal static bool SaveUser(List<(string name, string url)> entries)
    {
        try
        {
            if (entries.Count == 0)
            {
                if (File.Exists(UserPath)) File.Delete(UserPath);
                return true;
            }
            Directory.CreateDirectory(Path.GetDirectoryName(UserPath)!);
            var tmp = UserPath + ".tmp";
            var lines = new List<string>
            {
                "#EXTM3U",
                "# PalmTV 自定义 IPTV 源（由「关于 → 添加 / 编辑自定义源…」维护；也可用记事本直接改）",
                "# 格式：#EXTINF:-1,频道名  换行  http://.../xxx.m3u8",
                "# ⚠️ 内置的 15 个地方台**不在本文件里**（已内置在程序代码中），这里只放你自己加的源。",
            };
            foreach (var (name, url) in entries)
            {
                lines.Add($"#EXTINF:-1,{name}");
                lines.Add(url);
            }
            File.WriteAllLines(tmp, lines, new System.Text.UTF8Encoding(false));
            File.Move(tmp, UserPath, overwrite: true);
            return true;
        }
        catch { return false; }
    }

    static TvChannel Make(string id, string name, string url) => new()
    {
        Id = id,                  
        Name = name,
        Src = "iptv",             
        StreamId = url,           
    };

    
    static List<(string name, string url)> LoadFile(string path)
    {
        try
        {
            if (!File.Exists(path)) return new List<(string name, string url)>();
            return ParseLines(File.ReadAllLines(path));
        }
        catch {  }
        return new List<(string name, string url)>();
    }

    
    
    
    
    
    
    
    
    
    
    internal static List<(string name, string url)> ParseM3uText(string? text)
    {
        if (string.IsNullOrWhiteSpace(text)) return new List<(string name, string url)>();
        
        return ParseLines(text.Replace("\r\n", "\n").Replace('\r', '\n').Split('\n'));
    }

    
    static List<(string name, string url)> ParseLines(IEnumerable<string> lines)
    {
        var list = new List<(string name, string url)>();
        string? pendingName = null;
        foreach (var raw in lines)
        {
            var line = raw.Trim();
            if (line.Length == 0) continue;
            if (line.StartsWith("#EXTM3U", StringComparison.OrdinalIgnoreCase)) continue;

            
            if (line.StartsWith("#EXTINF", StringComparison.OrdinalIgnoreCase))
            {
                var i = line.IndexOf(',');
                pendingName = i >= 0 ? line[(i + 1)..].Trim() : "";
                continue;
            }
            if (line.StartsWith("#")) continue;      
            if (pendingName == null) continue;       

            
            var name = System.Text.RegularExpressions.Regex
                .Replace(pendingName, @"\s*\((?:\d{3,4}p)\)\s*$", "").Trim();
            if (name.Length == 0) name = "IPTV";

            list.Add((name, line));
            pendingName = null;
        }
        return list;
    }
}

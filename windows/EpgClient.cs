using System;
using System.Collections.Generic;
using System.Net.Http;
using System.Text;
using System.Threading.Tasks;

namespace PalmTVDesktop;





internal record EpgProgram
{
    public string StartTime { get; init; } = "";
    public string EndTime { get; init; } = "";
    public string Title { get; init; } = "";
    
    public string Id { get; init; } = "";
    
    public long StartEpoch { get; init; }
    public long EndEpoch { get; init; }
    
    public bool Replayable { get; init; } = true;
    public string Day { get; init; } = "";
    
    
    
    
    
    
    
    
    public bool IsToday
    {
        get
        {
            if (string.IsNullOrEmpty(Day)) return true;                 
            return Day == DateTime.Now.ToString("yyyyMMdd");
        }
    }

    public bool IsPast
    {
        get
        {
            if (EndEpoch > 0) return DateTimeOffset.UtcNow.ToUnixTimeSeconds() >= EndEpoch;
            


            if (!IsToday) return Day.CompareTo(DateTime.Now.ToString("yyyyMMdd")) < 0;
            if (EndMinutes <= 0) return false;              
            var now = DateTime.Now;
            int n = now.Hour * 60 + now.Minute;
            int s = StartMinutes, e = EndMinutes;
            if (e < s) e += 24 * 60;                        
            if (n < s && e >= 24 * 60) n += 24 * 60;        
            return n >= e;
        }
    }
    public string Display => string.IsNullOrEmpty(StartTime) ? Title : $"{StartTime}-{EndTime}  {Title}";
    public int StartMinutes => ParseMin(StartTime);
    public int EndMinutes => ParseMin(EndTime);
    public bool IsCurrent
    {
        get
        {
            




            if (StartEpoch > 0 && EndEpoch > StartEpoch)
            {
                long nowSec = DateTimeOffset.UtcNow.ToUnixTimeSeconds();
                return nowSec >= StartEpoch && nowSec < EndEpoch;
            }
            if (!IsToday) return false;          
            var now = DateTime.Now;
            int n = now.Hour * 60 + now.Minute;
            int s = StartMinutes, e = EndMinutes;
            




            if (e < s) e += 24 * 60;
            else if (e == s) return false;
            if (n < s && e >= 24 * 60) n += 24 * 60;  
            return n >= s && n < e;
        }
    }
    static int ParseMin(string t)
    {
        if (t.Length >= 5 && t[2] == ':')
            return int.Parse(t.Substring(0, 2)) * 60 + int.Parse(t.Substring(3, 2));
        return 0;
    }
}



























internal static class EpgClient
{
    const string Host = "https://capi.yangshipin.cn";
    const string AppId = "YOUR_APP_ID";
    const string Ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36";

    static readonly HttpClient Http = new(new SocketsHttpHandler
    {
        AutomaticDecompression = System.Net.DecompressionMethods.All,
        ConnectTimeout = TimeSpan.FromSeconds(8),
        PooledConnectionLifetime = TimeSpan.FromMinutes(5),
    })
    { Timeout = TimeSpan.FromSeconds(8) };

    
    internal static async Task<List<EpgProgram>> FetchAsync(string pid, DateTime? day = null)
    {
        var list = new List<EpgProgram>();
        if (string.IsNullOrEmpty(pid)) return list;
        try
        {
            var ymd = (day ?? DateTime.Now).ToString("yyyyMMdd");
            using var req = new HttpRequestMessage(
                HttpMethod.Get, $"{Host}/api/yspepg/program/{pid}/{ymd}");
            req.Headers.TryAddWithoutValidation("User-Agent", Ua);
            req.Headers.TryAddWithoutValidation("yspappid", AppId);
            req.Headers.TryAddWithoutValidation("Accept", "*/*");
            using var resp = await Http.SendAsync(req).ConfigureAwait(false);
            if (!resp.IsSuccessStatusCode) return list;
            var bytes = await resp.Content.ReadAsByteArrayAsync().ConfigureAwait(false);
            return Decode(bytes, ymd);
        }
        catch { return list; }
    }

    
    
    

    static List<EpgProgram> Decode(byte[] data, string ymd)
    {
        var outList = new List<EpgProgram>();
        int off = 0;
        while (off < data.Length)
        {
            var (tag, tn) = ReadVarint(data, off);
            if (tn == 0) break;
            off += tn;
            int fnum = (int)(tag >> 3);
            int wire = (int)(tag & 0x7);
            if (wire == 0)
            {
                var (_, n) = ReadVarint(data, off);
                off += n;
            }
            else if (wire == 2)
            {
                var (lenL, ln) = ReadVarint(data, off);
                off += ln;
                int len = (int)lenL;
                if (len < 0 || off + len > data.Length) break;
                if (fnum == 2)
                {
                    var item = ParseProgram(data, off, len, ymd);
                    if (item != null) outList.Add(item);
                }
                off += len;
            }
            else break;
        }
        return outList;
    }

    static EpgProgram? ParseProgram(byte[] b, int baseOff, int len, string ymd)
    {
        string id = "", title = "", startHm = "", endHm = "", replayFlag = "";
        long startSec = 0, endSec = 0;
        int off = baseOff, end = baseOff + len;
        while (off < end)
        {
            var (tag, tn) = ReadVarint(b, off);
            if (tn == 0) break;
            off += tn;
            int fnum = (int)(tag >> 3);
            int wire = (int)(tag & 0x7);
            if (wire == 0)
            {
                var (v, n) = ReadVarint(b, off);
                off += n;
                if (fnum == 3) startSec = (long)v;
                else if (fnum == 4) endSec = (long)v;
            }
            else if (wire == 2)
            {
                var (lenL, ln) = ReadVarint(b, off);
                off += ln;
                int slen = (int)lenL;
                if (slen < 0 || off + slen > end) break;
                var s = Encoding.UTF8.GetString(b, off, slen);
                off += slen;
                switch (fnum)
                {
                    case 1: id = s; break;
                    case 2: title = s; break;
                    case 5: startHm = s; break;
                    case 6: endHm = s; break;
                    case 10: replayFlag = s; break;   
                }
            }
            else if (wire == 1) off += 8;   
            else if (wire == 5) off += 4;
            else break;
        }
        if (string.IsNullOrEmpty(title)) return null;
        
        return new EpgProgram
        {
            Id = id,
            Title = title,
            StartEpoch = startSec,
            EndEpoch = endSec,
            StartTime = startSec > 0 ? Hhmm(startSec) : startHm,
            EndTime = endSec > 0 ? Hhmm(endSec) : endHm,
            Replayable = replayFlag != "2",
            Day = ymd,
        };
    }

    static string Hhmm(long epochSec) =>
        DateTimeOffset.FromUnixTimeSeconds(epochSec).ToLocalTime().ToString("HH:mm");

    static (ulong value, int len) ReadVarint(byte[] d, int off)
    {
        ulong result = 0;
        int shift = 0, n = 0;
        while (off + n < d.Length)
        {
            byte b = d[off + n];
            n++;
            result |= (ulong)(b & 0x7F) << shift;
            if ((b & 0x80) == 0) return (result, n);
            shift += 7;
            if (shift > 63) break;
        }
        return (0, 0);
    }
}

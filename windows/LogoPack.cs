using System;
using System.IO;



































internal static class LogoPack
{
    const string FileName = "logos.dat";
    const string Magic = "PLOGO1\n";
    
    const int MaxEntryBytes = 8 * 1024 * 1024;

    static string? _cacheDir;
    static bool _tried;

    
    internal static string? CacheDir { get { Ensure(); return _cacheDir; } }

    static void Ensure()
    {
        if (_tried) return;
        _tried = true;
        try
        {
            var dat = Path.Combine(AppContext.BaseDirectory, FileName);
            if (!File.Exists(dat)) return;      

            
            
            
            
            
            var fi = new FileInfo(dat);
            var stamp = $"{fi.Length:x}-{Fingerprint(dat)}";
            var root = CacheRoot;
            var dir = Path.Combine(root, stamp, "real");

            using var fs = File.OpenRead(dat);
            using var br = new BinaryReader(fs);
            var magic = new string(br.ReadChars(Magic.Length));
            if (magic != Magic) return;         

            int count = br.ReadInt32();
            if (count <= 0 || count > 4096) return;

            
            Directory.CreateDirectory(dir);
            PruneOtherCaches(root, stamp);      
            for (int i = 0; i < count; i++)
            {
                


                try
                {
                    int nameLen = br.ReadUInt16();
                    var name = System.Text.Encoding.UTF8.GetString(br.ReadBytes(nameLen));
                    name = SafeFileName(name);
                    int dataLen = br.ReadInt32();
                    if (dataLen <= 0 || dataLen > MaxEntryBytes) continue;
                    var data = br.ReadBytes(dataLen);
                    if (data.Length != dataLen) continue;          
                    var outp = Path.Combine(dir, name + ".png");
                    
                    if (File.Exists(outp) && new FileInfo(outp).Length == dataLen) continue;
                    File.WriteAllBytes(outp, data);
                }
                catch {  }
            }
            _cacheDir = dir;                      
        }
        catch { _cacheDir = null; }
    }

    
    
    static string SafeFileName(string name)
    {
        if (string.IsNullOrEmpty(name)) return "logo";
        var invalid = Path.GetInvalidFileNameChars();
        var sb = new System.Text.StringBuilder(name.Length);
        foreach (var c in name)
        {
            if (c < ' ') continue;
            sb.Append(Array.IndexOf(invalid, c) >= 0 ? '_' : c);
        }
        var s = sb.ToString().Trim().TrimEnd('.');
        return s.Length == 0 ? "logo" : s;
    }

    
    
    
    static string Fingerprint(string path)
    {
        using var fs = File.OpenRead(path);
        using var sha = System.Security.Cryptography.SHA256.Create();
        var h = sha.ComputeHash(fs);
        var sb = new System.Text.StringBuilder(16);
        for (int i = 0; i < 8; i++) sb.Append(h[i].ToString("x2"));
        return sb.ToString();
    }

    
    
    static string CacheRoot => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
        "WinPalmTV", "logo-cache");

    
    
    
    
    
    static void PruneOtherCaches(string root, string keep)
    {
        try
        {
            foreach (var d in Directory.GetDirectories(root))
            {
                var n = Path.GetFileName(d);
                if (n == keep) continue;
                int dash = n.IndexOf('-');
                if (dash <= 0 || dash == n.Length - 1) continue;
                if (!IsHex(n, 0, dash) || !IsHex(n, dash + 1, n.Length - dash - 1)) continue;
                try { Directory.Delete(d, true); } catch { }
            }
        }
        catch { }
    }

    static bool IsHex(string s, int start, int len)
    {
        for (int i = start; i < start + len; i++)
            if (!char.IsAsciiHexDigit(s[i])) return false;
        return true;
    }
}

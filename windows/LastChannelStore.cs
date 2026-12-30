using System;
using System.IO;

namespace PalmTVDesktop;










internal static class LastChannelStore
{
    internal const string DefaultChannelId = "cctv1";   

    static string Dir => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "WinPalmTV");

    static string FilePath => Path.Combine(Dir, "last-channel.txt");

    
    internal static string? Load()
    {
        try
        {
            if (!File.Exists(FilePath)) return null;
            var s = File.ReadAllText(FilePath).Trim();
            return string.IsNullOrEmpty(s) ? null : s;
        }
        catch { return null; }
    }

    
    internal static void Save(string? id)
    {
        if (string.IsNullOrWhiteSpace(id)) return;
        try
        {
            Directory.CreateDirectory(Dir);
            File.WriteAllText(FilePath, id.Trim());
        }
        catch { }
    }
}

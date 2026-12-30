using System;
using System.Collections.Generic;

namespace PalmTVDesktop;



















internal static class JstvLive
{
    const string Host = "litchi-play-encrypted-site.jstv.com";

    
    
    internal static readonly Dictionary<string, string> PathByStream = new()
    {
        ["jsws4kpro"] = "/4klive/",
        ["jszypro"] = "/applive/",
        ["jsyspro"] = "/applive/",
        ["jscspro"] = "/applive/",
        ["jsxwpro"] = "/applive/",
        ["jsjypro"] = "/applive/",
        ["jsxxpro"] = "/applive/",
        ["jsgjpro"] = "/applive/",
        ["ymktpro"] = "/applive/",
    };

    internal static bool IsJstv(string streamId) =>
        !string.IsNullOrEmpty(streamId) && PathByStream.ContainsKey(streamId);

    
    
    
    internal static string? UpstreamUrl(string streamId)
    {
        if (!PathByStream.TryGetValue(streamId ?? "", out var path)) return null;
        var q = PalmTVCore.JstvSignQuery(streamId, DateTimeOffset.UtcNow.ToUnixTimeSeconds());
        if (string.IsNullOrEmpty(q)) return null;
        return $"https://{Host}{path}{streamId}.m3u8?{q}";
    }
}

using System.IO;
using System.Reflection;
using System.Windows.Media;

namespace ICQMessengerWindows;

public static class IcqSounds
{
    static readonly object Gate = new();
    static readonly Dictionary<string, string> Cache = new(StringComparer.OrdinalIgnoreCase);
    static MediaPlayer? Player;

    public static void Play(string eventName)
    {
        try
        {
            var resource = FindResource(eventName);
            if (resource is null) return;
            var temp = Path.Combine(Path.GetTempPath(), "ICQMessengerSounds", Path.GetFileName(resource));
            Directory.CreateDirectory(Path.GetDirectoryName(temp)!);
            if (!File.Exists(temp))
            {
                using var src = Assembly.GetExecutingAssembly().GetManifestResourceStream(resource);
                if (src is null) return;
                using var dst = File.Create(temp);
                src.CopyTo(dst);
            }
            lock (Gate)
            {
                Player?.Stop();
                Player = new MediaPlayer();
                Player.Open(new Uri(temp));
                Player.Volume = 1.0;
                Player.Play();
            }
        }
        catch { }
    }

    static string? FindResource(string eventName)
    {
        var key = eventName.ToLowerInvariant();
        if (Cache.TryGetValue(key, out var cached)) return cached;
        var names = Assembly.GetExecutingAssembly().GetManifestResourceNames()
            .Where(x => x.EndsWith(".mp3", StringComparison.OrdinalIgnoreCase)
                     || x.EndsWith(".wav", StringComparison.OrdinalIgnoreCase)
                     || x.EndsWith(".aiff", StringComparison.OrdinalIgnoreCase)
                     || x.EndsWith(".m4a", StringComparison.OrdinalIgnoreCase))
            .ToArray();
        string[] words = key switch
        {
            "message" => new[] { "icq_message", "uh", "oh", "message", "incoming", "receive", "im" },
            "login" => new[] { "icq6_login", "login", "signon", "sign", "start", "online" },
            "logout" => new[] { "logout", "signoff", "offline", "exit" },
            "send" => new[] { "send", "outgoing", "sent", "message" },
            "contact" => new[] { "contact", "add", "auth", "user" },
            "error" => new[] { "error", "failed", "fail" },
            "startup" => new[] { "start", "login", "welcome" },
            _ => new[] { key }
        };
        var match = names.FirstOrDefault(n => words.Any(w => n.ToLowerInvariant().Contains(w)));
        if (match is null && key == "message") match = names.FirstOrDefault(n => n.ToLowerInvariant().Contains("uh"));
        if (match is null && names.Length > 0) match = names[0];
        if (match is not null) Cache[key] = match;
        return match;
    }
}
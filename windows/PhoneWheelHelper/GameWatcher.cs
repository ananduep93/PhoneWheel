using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace PhoneWheelHelper;

/// <summary>
/// Looks once a second at which app is in front on the laptop and decides whether it is a racing
/// game, another game, or not a game. The phone uses this to switch layouts by itself.
///
/// The list lives in %AppData%\PhoneWheel\games.txt so you can add your own games:
///   racing: ForzaHorizon4      (the process name, as Task Manager's Details tab shows it, without .exe)
///   game: FC25
///   racing: NeedForSpeed*      (a * at the end matches any name that starts with the text)
/// Any other app that fills the whole screen counts as a game (not racing).
/// </summary>
public sealed class GameWatcher : IDisposable
{
    public static string ListPath => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "PhoneWheel", "games.txt");

    private static readonly string[] DefaultRacing =
    {
        "ForzaHorizon4", "ForzaHorizon5", "ForzaHorizon6*", "ForzaMotorsport*", "forza_*",
        "NeedForSpeed*", "NFS*", "nfs13", "TheCrew*", "F1_*", "dirt*", "drt", "WRC*",
        "AssettoCorsa*", "acs", "AC2-Win64-Shipping", "BeamNG*", "GRID*", "Wreckfest*",
        "BurnoutParadise*", "CarX*", "Trackmania*", "eurotrucks2", "amtrucks", "HotWheels*",
        "Asphalt*", "RaceRoom*", "rFactor*", "ProjectCARS*", "pCARS*",
    };

    private static readonly string[] DefaultGames =
    {
        "FC2*", "FIFA*", "eFootball*", "PES*", "RocketLeague",
    };

    /// <summary>Apps that are never a game, even full screen.</summary>
    private static readonly HashSet<string> NeverGames = new(StringComparer.OrdinalIgnoreCase)
    {
        "explorer", "ShellExperienceHost", "StartMenuExperienceHost", "SearchHost", "SearchApp",
        "LockApp", "TextInputHost", "ApplicationFrameHost", "Taskmgr", "dwm",
        "chrome", "msedge", "firefox", "brave", "opera", "vivaldi",
        "vlc", "Video.UI", "Microsoft.Media.Player", "wmplayer", "mpc-hc64", "PotPlayerMini64",
        "notepad", "Code", "devenv", "WINWORD", "EXCEL", "POWERPNT", "Teams", "ms-teams",
    };

    private readonly object _lock = new();
    private readonly System.Threading.Timer _timer;
    private readonly int _ownPid = Environment.ProcessId;
    private List<(string pattern, byte kind)> _rules = new();
    private DateTime _listTime;

    /// <summary>What is in front now (read from any thread).</summary>
    public volatile byte Kind = Protocol.GameKind.None;
    public volatile string Name = "";
    /// <summary>Why it counts as what it is, for the window.</summary>
    public volatile string Reason = "";
    /// <summary>The last app in front that wasn't this helper or the desktop, for the window's buttons.</summary>
    public volatile string LastApp = "";

    public GameWatcher()
    {
        EnsureList();
        LoadList();
        _timer = new System.Threading.Timer(_ => Check(), null, 500, 1000);
    }

    private void Check()
    {
        try
        {
            if (File.Exists(ListPath) && File.GetLastWriteTimeUtc(ListPath) != _listTime) LoadList();

            var hwnd = GetForegroundWindow();
            if (hwnd == IntPtr.Zero) { Set(Protocol.GameKind.None, "", ""); return; }
            GetWindowThreadProcessId(hwnd, out var pid);
            if (pid == 0 || pid == _ownPid) return; // looking at the helper itself: keep what we had

            string proc;
            try { using var p = Process.GetProcessById((int)pid); proc = p.ProcessName; }
            catch { return; }

            if (NeverGames.Contains(proc) && !IsListed(proc, out _))
            {
                if (!proc.Equals("explorer", StringComparison.OrdinalIgnoreCase)) LastApp = proc;
                Set(Protocol.GameKind.None, "", "");
                return;
            }
            LastApp = proc;

            if (IsListed(proc, out var kind))
            {
                if (kind == Protocol.GameKind.None) Set(Protocol.GameKind.None, "", "");
                else Set(kind, proc, "in your game list");
                return;
            }
            if (IsFullScreen(hwnd))
            {
                Set(Protocol.GameKind.Other, proc, "full screen");
                return;
            }
            Set(Protocol.GameKind.None, "", "");
        }
        catch
        {
            // Never let a lookup problem stop the helper.
        }
    }

    private void Set(byte kind, string name, string reason)
    {
        Kind = kind;
        Name = name;
        Reason = reason;
    }

    private bool IsListed(string proc, out byte kind)
    {
        lock (_lock)
        {
            // Later lines win, so a line you add at the end beats a default.
            for (int i = _rules.Count - 1; i >= 0; i--)
            {
                var (pattern, k) = _rules[i];
                bool match = pattern.EndsWith('*')
                    ? proc.StartsWith(pattern[..^1], StringComparison.OrdinalIgnoreCase)
                    : proc.Equals(pattern, StringComparison.OrdinalIgnoreCase);
                if (match)
                {
                    kind = k;
                    return true;
                }
            }
        }
        kind = Protocol.GameKind.None;
        return false;
    }

    private static bool IsFullScreen(IntPtr hwnd)
    {
        if (!GetWindowRect(hwnd, out var r)) return false;
        var screen = Screen.FromHandle(hwnd).Bounds;
        return r.Left <= screen.Left && r.Top <= screen.Top && r.Right >= screen.Right && r.Bottom >= screen.Bottom;
    }

    private static void EnsureList()
    {
        try
        {
            if (File.Exists(ListPath)) return;
            Directory.CreateDirectory(Path.GetDirectoryName(ListPath)!);
            var lines = new List<string>
            {
                "# PhoneWheel game list. One game per line, by its process name (Task Manager > Details, without .exe).",
                "# racing: the phone switches to your racing layout.   game: the phone switches to the full controller.",
                "# not: never counts as a game, even full screen.",
                "# A * at the end matches any name starting with that text. Lines lower down win.",
                "# Any other app that fills the whole screen counts as a game (full controller).",
                "",
            };
            lines.AddRange(DefaultRacing.Select(n => "racing: " + n));
            lines.Add("");
            lines.AddRange(DefaultGames.Select(n => "game: " + n));
            File.WriteAllLines(ListPath, lines);
        }
        catch
        {
            // No list file: the defaults below still apply.
        }
    }

    private void LoadList()
    {
        var rules = new List<(string, byte)>();
        rules.AddRange(DefaultRacing.Select(n => (n, Protocol.GameKind.Racing)));
        rules.AddRange(DefaultGames.Select(n => (n, Protocol.GameKind.Other)));
        try
        {
            if (File.Exists(ListPath))
            {
                _listTime = File.GetLastWriteTimeUtc(ListPath);
                rules.Clear(); // the file is the full list once it exists
                foreach (var raw in File.ReadAllLines(ListPath))
                {
                    var line = raw.Trim();
                    if (line.Length == 0 || line.StartsWith('#')) continue;
                    int colon = line.IndexOf(':');
                    if (colon < 0) continue;
                    var kindText = line[..colon].Trim();
                    var name = line[(colon + 1)..].Trim();
                    if (name.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) name = name[..^4];
                    if (name.Length == 0 || name == "*") continue;
                    byte kind = kindText.Equals("racing", StringComparison.OrdinalIgnoreCase) ? Protocol.GameKind.Racing
                        : kindText.Equals("game", StringComparison.OrdinalIgnoreCase) ? Protocol.GameKind.Other
                        : kindText.Equals("not", StringComparison.OrdinalIgnoreCase) ? Protocol.GameKind.None
                        : (byte)255;
                    if (kind == 255) continue;
                    rules.Add((name, kind));
                }
            }
        }
        catch
        {
            // Keep whatever we could read.
        }
        lock (_lock) _rules = rules;
    }

    /// <summary>Adds a line for <paramref name="proc"/> at the end of the list (racing, game or not).</summary>
    public void Remember(string proc, string kindWord)
    {
        if (string.IsNullOrWhiteSpace(proc)) return;
        EnsureList();
        File.AppendAllLines(ListPath, new[] { $"{kindWord}: {proc}" });
        LoadList();
    }

    /// <summary>Opens the list in Notepad so you can change it.</summary>
    public static void OpenList()
    {
        EnsureList();
        try { Process.Start(new ProcessStartInfo("notepad.exe", $"\"{ListPath}\"") { UseShellExecute = true }); }
        catch { /* nothing to do */ }
    }

    public void Dispose() => _timer.Dispose();

    [StructLayout(LayoutKind.Sequential)]
    private struct RECT { public int Left, Top, Right, Bottom; }

    [DllImport("user32.dll")] private static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] private static extern uint GetWindowThreadProcessId(IntPtr hWnd, out uint processId);
    [DllImport("user32.dll")] [return: MarshalAs(UnmanagedType.Bool)] private static extern bool GetWindowRect(IntPtr hWnd, out RECT rect);
}

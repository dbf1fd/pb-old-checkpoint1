using System.Diagnostics;
using System.Net.Http;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using System.Text.Json;
using Microsoft.Win32;

namespace PBStealth;

/// <summary>
/// Finds a Chromium browser and its DevTools endpoint: registry App Paths,
/// known install paths (machine + per-user), DevToolsActivePort files, then a
/// bounded port scan.
/// </summary>
internal static class BrowserLocator
{
    /// <summary>exe file name → display name. Order is the picker's preference.</summary>
    static readonly (string Exe, string Name)[] Known =
    {
        ("chrome.exe", "Chrome"),
        ("brave.exe", "Brave"),
        ("msedge.exe", "Edge"),
        ("opera.exe", "Opera"),
        ("opera_gx.exe", "Opera GX"),
        ("vivaldi.exe", "Vivaldi"),
        ("chromium.exe", "Chromium"),
        ("yandex.exe", "Yandex"),
        ("chrome_proxy.exe", "Chrome"),
    };

    /// <summary>Install-folder templates per exe; {0} = Program Files root, {1} = %LOCALAPPDATA%.</summary>
    static readonly Dictionary<string, string[]> Layout = new(StringComparer.OrdinalIgnoreCase)
    {
        ["chrome.exe"] = new[] { @"{0}\Google\Chrome\Application\chrome.exe", @"{1}\Google\Chrome\Application\chrome.exe" },
        ["brave.exe"] = new[] { @"{0}\BraveSoftware\Brave-Browser\Application\brave.exe", @"{1}\BraveSoftware\Brave-Browser\Application\brave.exe" },
        ["msedge.exe"] = new[] { @"{0}\Microsoft\Edge\Application\msedge.exe" },
        ["opera.exe"] = new[] { @"{1}\Programs\Opera\opera.exe", @"{0}\Opera\opera.exe" },
        ["opera_gx.exe"] = new[] { @"{1}\Programs\Opera GX\opera.exe", @"{0}\Opera GX\opera.exe" },
        ["vivaldi.exe"] = new[] { @"{1}\Vivaldi\Application\vivaldi.exe", @"{0}\Vivaldi\Application\vivaldi.exe" },
        ["chromium.exe"] = new[] { @"{1}\Chromium\Application\chromium.exe", @"{0}\Chromium\Application\chromium.exe" },
        ["yandex.exe"] = new[] { @"{1}\Yandex\YandexBrowser\Application\browser.exe", @"{0}\Yandex\YandexBrowser\Application\browser.exe" },
    };

    static readonly string[] UserDataRoots =
    {
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), @"Google\Chrome\User Data"),
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), @"BraveSoftware\Brave-Browser\User Data"),
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), @"Microsoft\Edge\User Data"),
    };

    [DllImport("user32.dll")]
    static extern bool EnumWindows(EnumWindowsProc cb, IntPtr lp);

    delegate bool EnumWindowsProc(IntPtr hwnd, IntPtr lp);

    [DllImport("user32.dll", CharSet = CharSet.Unicode)]
    static extern int GetClassName(IntPtr hwnd, char[] name, int max);

    [DllImport("user32.dll")]
    static extern bool GetClientRect(IntPtr hwnd, out RECT rect);

    [DllImport("user32.dll")]
    static extern bool ClientToScreen(IntPtr hwnd, ref POINT point);

    [DllImport("user32.dll")]
    static extern bool IsWindowVisible(IntPtr hwnd);

    [StructLayout(LayoutKind.Sequential)]
    struct RECT { public int Left, Top, Right, Bottom; }

    [StructLayout(LayoutKind.Sequential)]
    struct POINT { public int X, Y; }

    public static bool FindBrowser(out string path)
    {
        var best = PickBest();
        path = best.Path;
        return !string.IsNullOrEmpty(path);
    }

    /// <summary>
    /// Best installed Chromium engine for maximum GPU/FPS: stable Chrome first,
    /// then Edge, Brave, Chromium, then the rest. No user picker needed.
    /// </summary>
    public static (string Name, string Path) PickBest()
    {
        var all = FindAll();
        if (all.Count == 0) return (null, null);
        string[] order =
        {
            "chrome.exe", "msedge.exe", "brave.exe", "chromium.exe",
            "vivaldi.exe", "opera.exe", "opera_gx.exe", "yandex.exe", "chrome_proxy.exe"
        };
        foreach (var exe in order)
        {
            foreach (var b in all)
            {
                if (string.Equals(Path.GetFileName(b.Path), exe, StringComparison.OrdinalIgnoreCase))
                    return b;
            }
        }
        return all[0];
    }

    /// <summary>Every Chromium-family browser found on this machine, one entry per executable.</summary>
    public static List<(string Name, string Path)> FindAll()
    {
        var found = new List<(string Name, string Path)>();
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);

        void Take(string exe)
        {
            if (string.IsNullOrWhiteSpace(exe)) return;
            string full;
            try { full = Path.GetFullPath(exe.Trim('"')); } catch { return; }
            foreach (var candidate in WithChannels(full))
            {
                if (!File.Exists(candidate) || !seen.Add(candidate)) continue;
                found.Add((NameOf(candidate), candidate));
            }
        }

        foreach (var (exe, _) in Known)
        {
            foreach (var (hive, view) in RegistryViews())
            {
                try
                {
                    using var k = RegistryKey.OpenBaseKey(hive, view)
                        .OpenSubKey(@"SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths\" + exe);
                    if (k?.GetValue(null) is string p) Take(p);
                }
                catch { }
            }

            if (!Layout.TryGetValue(exe, out var templates)) continue;
            foreach (var template in templates)
            {
                var roots = template.Contains("{0}") ? ProgramRoots() : new[] { LocalAppData };
                foreach (var root in roots) Take(string.Format(template, root, LocalAppData));
            }
        }
        return found;
    }

    /// <summary>The stable exe plus its Beta/Dev/Canary siblings in the same folder.</summary>
    static IEnumerable<string> WithChannels(string path)
    {
        yield return path;
        string dir = Path.GetDirectoryName(path) ?? "";
        string stem = Path.GetFileNameWithoutExtension(path);
        string ext = Path.GetExtension(path);
        if (dir.Length == 0) yield break;
        foreach (var ch in new[] { "-beta", "-dev", "-canary" })
            yield return Path.Combine(dir, stem + ch + ext);
    }

    static string LocalAppData => Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);

    static IEnumerable<string> ProgramRoots()
    {
        yield return Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles);
        yield return Environment.GetFolderPath(Environment.SpecialFolder.ProgramFilesX86);
    }

    static IEnumerable<(RegistryHive Hive, RegistryView View)> RegistryViews()
    {
        yield return (RegistryHive.LocalMachine, RegistryView.Registry64);
        yield return (RegistryHive.LocalMachine, RegistryView.Registry32);
        yield return (RegistryHive.CurrentUser, RegistryView.Registry64);
    }

    static string NameOf(string path)
    {
        /* Opera GX ships as opera.exe inside an "Opera GX" folder */
        if (path.Contains(@"\Opera GX\", StringComparison.OrdinalIgnoreCase)) return "Opera GX";
        string stem = Path.GetFileNameWithoutExtension(path).ToLowerInvariant();
        int dash = stem.IndexOf('-');
        if (dash > 0) stem = stem[..dash];
        return stem switch
        {
            "chrome" or "chrome_proxy" => "Chrome",
            "brave" => "Brave",
            "msedge" => "Edge",
            "opera" or "launcher" => "Opera",
            "opera_gx" => "Opera GX",
            "vivaldi" => "Vivaldi",
            "chromium" => "Chromium",
            "browser" => "Yandex",
            _ => Path.GetFileNameWithoutExtension(path),
        };
    }

    /// <summary>Reads DevToolsActivePort (first line = port) from every known profile root.</summary>
    public static bool TryDevToolsPort(out int port)
    {
        foreach (var root in UserDataRoots)
        {
            try
            {
                if (!Directory.Exists(root)) continue;
                foreach (var file in Directory.EnumerateFiles(root, "DevToolsActivePort", SearchOption.AllDirectories))
                {
                    var first = File.ReadLines(file).FirstOrDefault();
                    if (int.TryParse(first, out port) && ProbePort(port)) return true;
                }
            }
            catch { }
        }
        port = 0;
        return false;
    }

    public static int ScanPorts(int from = 9222, int to = 9232)
    {
        for (int p = from; p <= to; p++)
            if (ProbePort(p)) return p;
        return 0;
    }

    static bool ProbePort(int port)
    {
        try
        {
            using var tcp = new TcpClient();
            var ar = tcp.BeginConnect("127.0.0.1", port, null, null);
            if (!ar.AsyncWaitHandle.WaitOne(250)) return false;
            tcp.EndConnect(ar);
        }
        catch { return false; }

        try
        {
            using var http = new HttpClient { Timeout = TimeSpan.FromMilliseconds(700) };
            var text = http.GetStringAsync($"http://127.0.0.1:{port}/json/version").GetAwaiter().GetResult();
            return text.Contains("Browser", StringComparison.OrdinalIgnoreCase);
        }
        catch { return false; }
    }

    public static bool WaitForPort(int port, int timeoutMs)
    {
        var sw = Stopwatch.StartNew();
        while (sw.ElapsedMilliseconds < timeoutMs)
        {
            if (ProbePort(port)) return true;
            Thread.Sleep(250);
        }
        return false;
    }

    public static Process Launch(string exe, int port, string profile, string url, bool mobile, string ua)
    {
        Directory.CreateDirectory(profile);
        string mobileUa = string.IsNullOrWhiteSpace(ua)
            ? "Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
            : ua;

        /* Dedicated chromeless game window (`--app`), start maximized and
           request maximum GPU/FPS from Chromium. No tabs/address bar/picker. */
        string args =
            $"--app=\"{url}\" --start-maximized --remote-debugging-port={port} --remote-allow-origins=* " +
            $"--user-data-dir=\"{profile}\" --no-first-run --no-default-browser-check " +
            "--disable-blink-features=AutomationControlled " +
            "--disable-session-crashed-bubble --hide-crash-restore-bubble --disable-restore-session-state " +
            "--ignore-gpu-blocklist --enable-gpu-rasterization --enable-zero-copy --enable-accelerated-2d-canvas " +
            "--disable-features=CalculateNativeWinOcclusion --disable-background-timer-throttling " +
            "--disable-renderer-backgrounding --disable-backgrounding-occluded-windows " +
            "--disable-gpu-vsync --disable-frame-rate-limit " +
            (mobile ? $"--touch-events=enabled --user-agent=\"{mobileUa}\" " : "");

        return Process.Start(new ProcessStartInfo
        {
            FileName = exe,
            Arguments = args,
            UseShellExecute = false
        });
    }

    /// <summary>Page target's ws path, e.g. /devtools/page/ABCD.</summary>
    public static bool PageWsPath(int port, out string path, out string error)
    {
        path = null;
        error = "";
        try
        {
            using var http = new HttpClient { Timeout = TimeSpan.FromMilliseconds(1500) };
            string text = http.GetStringAsync($"http://127.0.0.1:{port}/json/list").GetAwaiter().GetResult();
            using var doc = JsonDocument.Parse(text);
            string fallback = null;
            foreach (var t in doc.RootElement.EnumerateArray())
            {
                if (!t.TryGetProperty("webSocketDebuggerUrl", out var ws) || ws.ValueKind != JsonValueKind.String)
                    continue;
                string url = ws.GetString() ?? "";
                int idx = url.IndexOf("/devtools/", StringComparison.Ordinal);
                string local = idx >= 0 ? url[idx..] : url;
                bool isPage = t.TryGetProperty("type", out var type) && type.GetString() == "page";
                if (isPage) { path = local; return true; }
                fallback ??= local;
            }
            if (fallback != null) { path = fallback; return true; }
            error = "no page target";
            return false;
        }
        catch (Exception e)
        {
            error = e.Message;
            return false;
        }
    }

    /// <summary>
    /// Content-area origin of the Chromium window whose client size matches the
    /// game viewport. Chrome draws its toolbar above the content, so the origin
    /// is anchored to the client bottom.
    /// </summary>
    public static bool FindGameViewport(int cssW, int cssH, double dpr, out int ox, out int oy, out double scale)
    {
        ox = oy = 0;
        scale = 1;
        if (cssW <= 0 || cssH <= 0) return false;

        IntPtr best = IntPtr.Zero;
        int bestScore = int.MaxValue;
        int bestOx = 0, bestOy = 0;
        double bestScale = 1;

        EnumWindows((hwnd, _) =>
        {
            if (!IsWindowVisible(hwnd)) return true;
            var cls = new char[128];
            int n = GetClassName(hwnd, cls, cls.Length);
            string name = new string(cls, 0, n);
            if (name != "Chrome_WidgetWin_1" && !name.Contains("MozillaWindowClass")) return true;
            if (!GetClientRect(hwnd, out var rc)) return true;

            int cw = rc.Right - rc.Left, ch = rc.Bottom - rc.Top;
            if (cw < 64 || ch < 64) return true;

            double s = (double)cw / cssW;
            if (s < 0.2 || s > 6.0) return true;
            if (Math.Abs(s - (dpr > 0 ? dpr : 1)) > 0.35) return true;

            int contentH = (int)Math.Round(cssH * s);
            int topOffset = ch - contentH;
            if (topOffset < 0 || topOffset > 220) return true;

            var origin = new POINT { X = 0, Y = 0 };
            ClientToScreen(hwnd, ref origin);
            int score = Math.Abs(topOffset - 80);
            if (score < bestScore)
            {
                bestScore = score;
                best = hwnd;
                bestOx = origin.X;
                bestOy = origin.Y + topOffset;
                bestScale = s;
            }
            return true;
        }, IntPtr.Zero);

        if (best == IntPtr.Zero) return false;
        ox = bestOx;
        oy = bestOy;
        scale = bestScale;
        return true;
    }
}

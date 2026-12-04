using System.Diagnostics;
using System.Net.Http;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using System.Text.Json;

namespace PBStealth;

/// <summary>
/// Finds a Chromium browser and its DevTools endpoint: known install paths,
/// DevToolsActivePort files, then a bounded port scan.
/// </summary>
internal static class BrowserLocator
{
    static readonly string[] Candidates =
    {
        @"C:\Program Files\Google\Chrome\Application\chrome.exe",
        @"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
        @"C:\Program Files\BraveSoftware\Brave-Browser\Application\brave.exe",
        @"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
        @"C:\Program Files\Microsoft\Edge\Application\msedge.exe",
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
        foreach (var c in Candidates)
            if (File.Exists(c)) { path = c; return true; }
        path = null;
        return false;
    }

    /// <summary>Every Chromium-family browser found on this machine.</summary>
    public static List<(string Name, string Path)> FindAll()
    {
        var list = new List<(string, string)>();
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        foreach (var c in Candidates)
        {
            if (!File.Exists(c) || !seen.Add(c)) continue;
            string name = c.Contains("chrome", StringComparison.OrdinalIgnoreCase) ? "Chrome"
                        : c.Contains("brave", StringComparison.OrdinalIgnoreCase) ? "Brave"
                        : c.Contains("msedge", StringComparison.OrdinalIgnoreCase) ? "Edge"
                        : Path.GetFileNameWithoutExtension(c);
            list.Add((name, c));
        }
        return list;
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

        string args =
            $"--remote-debugging-port={port} --remote-allow-origins=* " +
            $"--user-data-dir=\"{profile}\" --no-first-run --no-default-browser-check " +
            "--disable-blink-features=AutomationControlled " +
            (mobile ? $"--touch-events=enabled --user-agent=\"{mobileUa}\" " : "") +
            $"--new-window \"{url}\"";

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

using System.Diagnostics;
using System.Net.Http;
using System.Net.Sockets;
using System.Runtime.InteropServices;
using System.Text;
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
        path = null;
        foreach (var (_, p) in FindAll()) { path = p; return true; }
        return false;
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
            ? DeviceProfile.Active.Ua
            : ua;

        string args =
            $"--remote-debugging-port={port} " +
            $"--user-data-dir=\"{profile}\" --no-first-run --no-default-browser-check " +
            (Program.UnlockFps ? "--disable-frame-rate-limit --disable-gpu-vsync " : "") +
            "--disable-session-crashed-bubble --hide-crash-restore-bubble --disable-restore-session-state " +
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

    [DllImport("kernel32.dll", SetLastError = true)]
    static extern IntPtr OpenProcess(uint access, bool inherit, int pid);

    [DllImport("kernel32.dll", SetLastError = true)]
    static extern bool ReadProcessMemory(IntPtr h, IntPtr addr, byte[] buf, int size, out IntPtr read);

    [DllImport("kernel32.dll", SetLastError = true)]
    static extern bool WriteProcessMemory(IntPtr h, IntPtr addr, byte[] buf, int size, out IntPtr written);

    [DllImport("kernel32.dll")]
    static extern bool CloseHandle(IntPtr h);

    [DllImport("kernel32.dll")]
    static extern bool IsWow64Process(IntPtr h, out bool wow64);

    [DllImport("ntdll.dll")]
    static extern int NtQueryInformationProcess(IntPtr h, int cls, byte[] info, int len, out int ret);

    const uint PROCESS_VM_READ = 0x0010, PROCESS_VM_WRITE = 0x0020, PROCESS_VM_OPERATION = 0x0008, PROCESS_QUERY_INFORMATION = 0x0400;
    static readonly string[] BrowserProcNames = { "chrome", "msedge", "brave", "opera", "opera_gx", "vivaldi", "chromium", "browser", "chrome_proxy" };
    static readonly string[] DebugFlagTokens = { "remote-debugging-port", "remote-debugging-pipe" };
    // Same length as either token; the browser already parsed its argv before we rewrite the PEB copy.
    const string FlagReplacement = "disable-features-zzzx";

    static string ReadPebCommandLine(IntPtr h, out IntPtr bufferAddr, out int byteLen)
    {
        bufferAddr = IntPtr.Zero;
        byteLen = 0;
        var pbi = new byte[48];
        if (NtQueryInformationProcess(h, 0, pbi, pbi.Length, out _) != 0) return null;
        IntPtr peb = (IntPtr)BitConverter.ToInt64(pbi, 8);
        if (peb == IntPtr.Zero) return null;
        var ppb = new byte[8];
        if (!ReadProcessMemory(h, (IntPtr)(peb.ToInt64() + 0x20), ppb, 8, out _)) return null;
        IntPtr pp = (IntPtr)BitConverter.ToInt64(ppb, 0);
        if (pp == IntPtr.Zero) return null;
        var us = new byte[16];
        if (!ReadProcessMemory(h, (IntPtr)(pp.ToInt64() + 0x70), us, 16, out _)) return null;
        int len = BitConverter.ToUInt16(us, 0);
        IntPtr buf = (IntPtr)BitConverter.ToInt64(us, 8);
        if (len <= 0 || len > 32768 || buf == IntPtr.Zero) return null;
        var data = new byte[len];
        if (!ReadProcessMemory(h, buf, data, len, out _)) return null;
        bufferAddr = buf;
        byteLen = len;
        return Encoding.Unicode.GetString(data);
    }

    static bool ScrubPeb(IntPtr h)
    {
        string cmd = ReadPebCommandLine(h, out IntPtr addr, out _);
        if (string.IsNullOrEmpty(cmd)) return false;
        char[] chars = cmd.ToCharArray();
        bool changed = false;
        foreach (string tok in DebugFlagTokens)
        {
            int i = 0;
            while ((i = cmd.IndexOf(tok, i, StringComparison.OrdinalIgnoreCase)) >= 0)
            {
                for (int k = 0; k < tok.Length && k < FlagReplacement.Length; k++) chars[i + k] = FlagReplacement[k];
                changed = true;
                i += tok.Length;
            }
        }
        if (!changed) return false;
        byte[] bytes = Encoding.Unicode.GetBytes(new string(chars));
        return WriteProcessMemory(h, addr, bytes, bytes.Length, out _);
    }

    /// <summary>
    /// Overwrites the PEB command-line copy of --remote-debugging-port/-pipe for the
    /// browser that uses our profile (WMI Win32_Process.CommandLine reads this copy).
    /// </summary>
    public static int ScrubDebugCommandLine(string profileDir, int port)
    {
        int count = 0;
        var names = new HashSet<string>(BrowserProcNames, StringComparer.OrdinalIgnoreCase);
        Process[] procs;
        try { procs = Process.GetProcesses(); } catch { return 0; }
        foreach (Process p in procs)
        {
            try
            {
                if (!names.Contains(p.ProcessName)) continue;
                IntPtr h = OpenProcess(PROCESS_VM_READ | PROCESS_VM_WRITE | PROCESS_VM_OPERATION | PROCESS_QUERY_INFORMATION, false, p.Id);
                if (h == IntPtr.Zero) continue;
                try
                {
                    if (IsWow64Process(h, out bool wow) && wow) continue;
                    string cmd = ReadPebCommandLine(h, out _, out _);
                    if (string.IsNullOrEmpty(cmd)) continue;
                    if (cmd.IndexOf("--remote-debugging-", StringComparison.OrdinalIgnoreCase) < 0) continue;
                    bool ours = (!string.IsNullOrEmpty(profileDir) && cmd.IndexOf(profileDir, StringComparison.OrdinalIgnoreCase) >= 0)
                        || (port > 0 && cmd.IndexOf("=" + port, StringComparison.Ordinal) >= 0);
                    if (!ours) continue;
                    if (ScrubPeb(h)) count++;
                }
                finally { CloseHandle(h); }
            }
            catch { }
            finally { try { p.Dispose(); } catch { } }
        }
        return count;
    }

    static int _debugScrubberStarted;

    /// <summary>
    /// Chromium copies --remote-debugging-port into renderer/utility child command lines
    /// and spawns new children during page load, so scrub continuously while the app runs.
    /// </summary>
    public static void StartDebugScrubber(string profileDir, int port)
    {
        if (Interlocked.Exchange(ref _debugScrubberStarted, 1) == 1) return;
        Task.Run(() =>
        {
            while (true)
            {
                try { ScrubDebugCommandLine(profileDir, port); } catch { }
                Thread.Sleep(300);
            }
        });
    }
}

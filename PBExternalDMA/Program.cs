using System.Diagnostics;

namespace PBExternalDMA;

internal static class Program
{
    [STAThread]
    static int Main(string[] args)
    {
        try { Console.OutputEncoding = System.Text.Encoding.UTF8; } catch { }

        string configPath = "config.esp-only.json";
        string modeOverride = null;
        string backendOverride = null;
        bool demo = false;
        bool listProcesses = false;
        bool selftestMem = false;
        bool cfg_noBrowser = false;
        int pidOverride = 0;
        for (int i = 0; i < args.Length; i++)
        {
            switch (args[i])
            {
                case "--config": if (i + 1 < args.Length) configPath = args[++i]; break;
                case "--mode": if (i + 1 < args.Length) modeOverride = args[++i].Trim().ToLowerInvariant(); break;
                case "--backend": if (i + 1 < args.Length) backendOverride = args[++i].Trim().ToLowerInvariant(); break;
                case "--demo": demo = true; break;
                case "--list-processes": listProcesses = true; break;
                case "--selftest-mem": selftestMem = true; break;
                case "--pid": if (i + 1 < args.Length) int.TryParse(args[++i], out pidOverride); break;
                case "--no-browser": cfg_noBrowser = true; break;
            }
        }

        if (!File.Exists(configPath))
        {
            string alt = Path.IsPathRooted(configPath) ? configPath : Path.Combine(AppContext.BaseDirectory, configPath);
            if (File.Exists(alt)) configPath = alt;
        }
        if (!File.Exists(configPath))
        {
            Console.Error.WriteLine("config not found: " + configPath);
            PauseInteractive();
            return 2;
        }
        AppConfig cfg;
        try { cfg = AppConfig.Load(configPath); }
        catch (Exception e)
        {
            Console.Error.WriteLine("config parse failed: " + e.Message);
            PauseInteractive();
            return 2;
        }
        if (!string.IsNullOrWhiteSpace(modeOverride)) cfg.Mode = modeOverride == "assist" ? "assist" : "esp";
        if (!string.IsNullOrWhiteSpace(backendOverride))
            cfg.Backend = backendOverride is "dma" or "memory" or "v8scan" or "silent-heap" ? backendOverride : "silent-heap";
        if (pidOverride > 0) cfg.Pid = pidOverride;
        if (cfg_noBrowser) cfg.LaunchBrowser = false;

        if (listProcesses)
        {
            var procs = Win32MemorySource.ListProcesses(cfg.ProcessName);
            Console.WriteLine("processes matching '" + cfg.ProcessName + "' (pid | mem MB | title):");
            foreach (var p in procs) Console.WriteLine($"  {p.Pid,6} | {p.WorkingSetMb,5} MB | {p.Title}");
            return 0;
        }
        if (selftestMem)
        {
            bool ok = SelfTestMemory(out string msg);
            Console.WriteLine("selftest-mem: " + msg);
            return ok ? 0 : 1;
        }

        Console.WriteLine("PBExternalDMA 0.6.1 (Zero-Patch Silent V8 Heap + External ESP & Aimbot)");
        Console.WriteLine("mode: " + cfg.Mode + (demo ? " (demo)" : "") + "  backend: " + cfg.Backend + "  config: " + Path.GetFullPath(configPath));

        Process browserProc = null;
        if (cfg.LaunchBrowser)
        {
            try
            {
                browserProc = BrowserLauncher.Launch(cfg, Console.WriteLine);
                if (browserProc != null)
                {
                    Console.WriteLine("browser pid=" + browserProc.Id + " (closing browser exits this app)");
                    string launched = browserProc.ProcessName + ".exe";
                    if (cfg.ProcessName == "chrome.exe" && !launched.Equals("chrome.exe", StringComparison.OrdinalIgnoreCase))
                    {
                        cfg.ProcessName = launched;
                        if (cfg.ModuleName == "chrome.exe") cfg.ModuleName = launched;
                        Console.WriteLine("processName auto-set to launched browser: " + launched);
                    }
                }
            }
            catch (Exception e)
            {
                Console.Error.WriteLine("browser launch failed: " + e.Message);
            }
        }

        VmmDma dma = null;
        Win32MemorySource memSource = null;
        GameReader reader = null;
        V8MatrixScanner v8Scanner = null;
        SilentV8HeapReader silentReader = null;
        string fatal = null;
        if (!demo)
        {
            if (cfg.Backend == "silent-heap")
            {
                Console.WriteLine($"silent-heap backend active (port={cfg.CdpPort}): zero game file edits, read-only V8 heap");
                silentReader = new SilentV8HeapReader(cfg, Console.WriteLine);
            }
            else if (cfg.Backend == "v8scan" ||
                (cfg.Backend == "memory" && cfg.ViewMatrixAddress == 0 && cfg.ViewMatrixOffset == 0 && string.IsNullOrWhiteSpace(cfg.BaseSignature)))
            {
                Console.WriteLine("v8scan backend active: pure external ReadProcessMemory scanner for Three.js WebGL");
                v8Scanner = new V8MatrixScanner(cfg, Console.WriteLine);
            }
            else if (cfg.Backend == "dma")
            {
                dma = new VmmDma();
                if (!dma.Open(cfg.DmaArgs, out string dmaErr))
                {
                    fatal = "DMA unavailable: " + dmaErr;
                }
                else
                {
                    uint pid = 0;
                    if (cfg.Pid > 0)
                    {
                        pid = (uint)cfg.Pid;
                        if (!dma.SetPid(pid)) fatal = "invalid pid: " + cfg.Pid;
                    }
                    else if (!dma.ResolvePid(cfg.ProcessName, out pid) || pid == 0)
                    {
                        fatal = "process not found by DMA: " + cfg.ProcessName + " (set Pid in config)";
                    }
                    else
                    {
                        dma.SetPid(pid);
                    }
                    if (fatal == null)
                    {
                        Console.WriteLine("DMA ready: pid=" + pid + " process=" + cfg.ProcessName);
                        reader = new GameReader(cfg, new DmaMemorySource(dma), (int)pid, Console.WriteLine);
                    }
                }
                if (fatal != null)
                {
                    Console.Error.WriteLine(fatal);
                    Console.Error.WriteLine("Put 64-bit vmm.dll (MemProcFS) in " + AppContext.BaseDirectory + " or PATH, and check dmaArgs / DMA device.");
                    Console.WriteLine("Overlay will show this error on screen; press End to exit.");
                }
            }
            else
            {
                int pid = cfg.Pid > 0 ? cfg.Pid : WaitPickProcess(cfg.ProcessName, browserProc != null ? 6000 : 1500);
                if (pid == 0)
                {
                    fatal = "process not found: " + cfg.ProcessName + " (launching browser late? use --list-processes and set pid in config)";
                }
                else if (!Win32MemorySource.TryOpen(pid, out memSource, out string openErr))
                {
                    fatal = "ReadProcessMemory open failed for pid " + pid + ": " + openErr;
                }
                else
                {
                    Console.WriteLine("memory backend ready (ReadProcessMemory): pid=" + pid + " process=" + cfg.ProcessName);
                    reader = new GameReader(cfg, memSource, pid, Console.WriteLine);
                }
                if (fatal != null)
                {
                    Console.Error.WriteLine(fatal);
                    Console.WriteLine("Overlay will show this error on screen; press End to exit.");
                }
            }
        }

        var overlay = new OverlayForm(cfg);
        bool stop = false;
        bool ingest = cfg.Mode == "assist"; // F9 toggles aimbot
        bool overlayVisible = true;
        SettingsPanelForm settingsForm = null;
        overlay.Shown += (_, _) =>
        {
            settingsForm = new SettingsPanelForm(
                cfg,
                Path.GetFullPath(configPath),
                () => { silentReader?.RequestRescan(); v8Scanner?.RequestRescan(); },
                v => { overlayVisible = v; overlay.SetOverlayVisible(v); },
                () => ingest,
                v => { ingest = v; });
            settingsForm.Show(overlay);
        };
        var aim = new AimController(cfg);
        var engine = new Thread(() =>
        {
            var sw = Stopwatch.StartNew();
            bool prevF8 = false, prevF9 = false, prevIns = false, prevEnd = false;
            long lastLog = 0;
            string lastStatus = "";
            int interval = Math.Max(4, 1000 / Math.Clamp(cfg.Fps, 10, 240));
            while (!stop)
            {
                long tick = Environment.TickCount64;
                try
                {
                    bool f8 = InputSender.IsKeyDown("F8");
                    bool f9 = InputSender.IsKeyDown("F9");
                    bool ins = InputSender.IsKeyDown("Insert");
                    bool end = InputSender.IsKeyDown("End");
                    if (f8 && !prevF8)
                    {
                        overlayVisible = !overlayVisible;
                        overlay.SetOverlayVisible(overlayVisible);
                    }
                    if (f9 && !prevF9)
                    {
                        ingest = !ingest;
                        cfg.Mode = ingest ? "assist" : "esp";
                        Console.WriteLine("aimbot: " + (ingest ? "ON" : "OFF"));
                    }
                    if (ins && !prevIns)
                    {
                        settingsForm?.ToggleVisibility();
                    }
                    if (end && !prevEnd) { stop = true; overlay.RequestClose(); break; }
                    prevF8 = f8; prevF9 = f9; prevIns = ins; prevEnd = end;

                    Frame frame;
                    if (demo)
                    {
                        frame = BuildDemoFrame(sw.Elapsed.TotalSeconds, cfg);
                    }
                    else if (silentReader != null)
                    {
                        frame = silentReader.ReadFrame();
                        if (cfg.Mode == "assist") aim.Process(frame, ingest);
                    }
                    else if (v8Scanner != null)
                    {
                        frame = v8Scanner.ReadFrame();
                        if (cfg.Mode == "assist") aim.Process(frame, ingest);
                    }
                    else if (reader == null)
                    {
                        var vs = SystemInformation.VirtualScreen;
                        frame = new Frame
                        {
                            ViewportX = cfg.ViewportWidth > 0 ? cfg.ViewportX : vs.Left,
                            ViewportY = cfg.ViewportHeight > 0 ? cfg.ViewportY : vs.Top,
                            ViewportWidth = cfg.ViewportWidth > 0 ? cfg.ViewportWidth : vs.Width,
                            ViewportHeight = cfg.ViewportHeight > 0 ? cfg.ViewportHeight : vs.Height,
                            Status = fatal ?? "DMA not ready"
                        };
                    }
                    else
                    {
                        frame = reader.ReadFrame();
                        if (cfg.Mode == "assist") aim.Process(frame, ingest);
                    }
                    overlay.SetFrame(frame);

                    if (frame.Status != lastStatus && tick - lastLog > 1500)
                    {
                        lastLog = tick;
                        lastStatus = frame.Status;
                        settingsForm?.SetStatus(frame.Status);
                        Console.WriteLine("status: " + frame.Status + (cfg.Mode == "assist" ? "  aim=" + (ingest ? "on" : "off") : ""));
                    }
                }
                catch (Exception e)
                {
                    if (tick - lastLog > 2000) { lastLog = tick; Console.Error.WriteLine("loop error: " + e.Message); }
                }
                int elapsed = (int)(Environment.TickCount64 - tick);
                int wait = interval - elapsed;
                if (wait > 0) Thread.Sleep(wait);
            }
        })
        { IsBackground = true };
        engine.Start();

        if (browserProc != null && !browserProc.HasExited)
        {
            try
            {
                long launchedAt = Environment.TickCount64;
                browserProc.EnableRaisingEvents = true;
                browserProc.Exited += (_, _) =>
                {
                    // Ignore fast Chromium launcher stub handoff exits (< 3s)
                    if (Environment.TickCount64 - launchedAt < 3000) return;
                    Console.WriteLine("browser exited -> closing overlay");
                    stop = true;
                    overlay.RequestClose();
                };
            }
            catch { }
        }

        try
        {
            Application.SetHighDpiMode(HighDpiMode.PerMonitorV2);
            Application.EnableVisualStyles();
            Application.Run(overlay);
        }
        finally
        {
            stop = true;
            try { engine.Join(2000); } catch { }
            silentReader?.Dispose();
            v8Scanner?.Dispose();
            dma?.Dispose();
            memSource?.Dispose();
        }
        if (fatal != null) PauseInteractive();
        return 0;
    }

    static int WaitPickProcess(string processName, int waitMs)
    {
        string bare = (processName ?? "").Trim();
        if (bare.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) bare = bare[..^4];
        int waited = 0;
        while (true)
        {
            var list = Win32MemorySource.ListProcesses(processName);
            if (list.Count > 0 && (waited >= Math.Min(waitMs, 2500) || list.Any(p => p.WorkingSetMb >= 80)))
            {
                var pick = list[0];
                Console.WriteLine("auto-picked pid " + pick.Pid + " (" + pick.WorkingSetMb + " MB) among " + list.Count + " " + bare + " process(es); set pid in config to force.");
                return pick.Pid;
            }
            if (waited >= waitMs) return list.Count > 0 ? list[0].Pid : 0;
            Thread.Sleep(250);
            waited += 250;
        }
    }

    static bool SelfTestMemory(out string message)
    {
        try
        {
            int pid = Environment.ProcessId;
            if (!Win32MemorySource.TryOpen(pid, out var src, out string err))
            {
                message = "open own process failed: " + err;
                return false;
            }
            using (src)
            {
                System.Diagnostics.Process p = System.Diagnostics.Process.GetCurrentProcess();
                ulong baseAddr = 0;
                try { baseAddr = (ulong)p.MainModule.BaseAddress.ToInt64(); } catch { }
                if (baseAddr == 0) { message = "main module base unavailable"; return false; }
                byte[] hdr = new byte[2];
                bool ok = src.TryRead(baseAddr, hdr);
                message = ok ? $"read own module at 0x{baseAddr:X} bytes 0x{hdr[0]:X2}{hdr[1]:X2} (MZ={(hdr[0] == (byte)'M' && hdr[1] == (byte)'Z')})" : "ReadProcessMemory failed";
                return ok && hdr[0] == (byte)'M' && hdr[1] == (byte)'Z';
            }
        }
        catch (Exception e)
        {
            message = e.Message;
            return false;
        }
    }

    static void PauseInteractive()
    {
        try
        {
            if (Console.IsInputRedirected) return;
            Console.WriteLine("Press Enter to exit...");
            Console.ReadLine();
        }
        catch { }
    }

    static Frame BuildDemoFrame(double t, AppConfig cfg)
    {
        var vs = SystemInformation.VirtualScreen;
        var f = new Frame
        {
            ViewportX = cfg.ViewportWidth > 0 ? cfg.ViewportX : vs.Left,
            ViewportY = cfg.ViewportHeight > 0 ? cfg.ViewportY : vs.Top,
            ViewportWidth = cfg.ViewportWidth > 0 ? cfg.ViewportWidth : vs.Width,
            ViewportHeight = cfg.ViewportHeight > 0 ? cfg.ViewportHeight : vs.Height,
            Status = "demo"
        };
        for (int i = 0; i < 3; i++)
        {
            double phase = t * (0.5 + i * 0.18) + i * 2.1;
            float cx = f.ViewportX + f.ViewportWidth * (0.5f + 0.28f * (float)Math.Sin(phase));
            float cy = f.ViewportY + f.ViewportHeight * (0.48f + 0.22f * (float)Math.Cos(phase * 0.8));
            float h = 70f + i * 22f + 8f * (float)Math.Sin(t * 2 + i);
            float w = h * 0.5f;
            f.Boxes.Add(new PlayerBox
            {
                X = cx - w / 2, Y = cy - h / 2, W = w, H = h,
                Health = 100f - i * 25f, MaxHealth = 100f,
                Distance = 25f + i * 30f,
                Name = "demo" + (i + 1),
                AimX = cx, AimY = cy - h * 0.3f
            });
            f.RawCount++;
        }
        return f;
    }
}

public sealed class AimController
{
    readonly AppConfig _cfg;
    readonly Random _rng = new();
    float _remX, _remY;

    public AimController(AppConfig cfg) { _cfg = cfg; }

    public void Process(Frame frame, bool enabled)
    {
        if (!enabled || frame.Boxes.Count == 0) { _remX = 0; _remY = 0; return; }
        if (!InputSender.IsForegroundProcess(_cfg.ProcessName)) { _remX = 0; _remY = 0; return; }

        bool keyHeld = string.Equals(_cfg.AimKey, "None", StringComparison.OrdinalIgnoreCase)
                       || InputSender.IsKeyDown(_cfg.AimKey);
        if (!keyHeld) { _remX = 0; _remY = 0; return; }

        float cx = frame.ViewportX + frame.ViewportWidth * 0.5f;
        float cy = frame.ViewportY + frame.ViewportHeight * 0.5f;

        PlayerBox bestAim = null;
        float bestD2 = float.MaxValue;
        float fov2 = _cfg.AimFovPx * _cfg.AimFovPx;

        foreach (var b in frame.Boxes)
        {
            if (!b.IsEnemy) continue;
            float dx = b.AimX - cx, dy = b.AimY - cy;
            float d2 = dx * dx + dy * dy;
            if (d2 <= fov2 && d2 < bestD2) { bestD2 = d2; bestAim = b; }
        }

        if (bestAim == null) { _remX = 0; _remY = 0; return; }

        float dxT = bestAim.AimX - cx;
        float dyT = bestAim.AimY - cy;
        float dist = MathF.Sqrt(dxT * dxT + dyT * dyT);
        float deadzone = MathF.Max(0f, _cfg.AimDeadzonePx);
        if (dist <= deadzone) { _remX = 0; _remY = 0; return; }

        // Humanized ease-out: slightly faster at outer FOV, gentler near crosshair
        float smooth = MathF.Max(1.5f, _cfg.AimSmooth);
        float factor = Math.Clamp(dist / MathF.Max(1f, _cfg.AimFovPx), 0.15f, 1f);
        float gain = (0.65f + 0.55f * factor) / smooth;
        float stepX = dxT * gain;
        float stepY = dyT * gain;

        float jitter = MathF.Max(0f, _cfg.AimJitterPx);
        if (jitter > 0f && dist > deadzone * 2f)
        {
            stepX += ((float)_rng.NextDouble() * 2f - 1f) * jitter;
            stepY += ((float)_rng.NextDouble() * 2f - 1f) * jitter;
        }

        float max = MathF.Max(0.5f, _cfg.AimMaxStepPx);
        float len = MathF.Sqrt(stepX * stepX + stepY * stepY);
        if (len > max) { stepX *= max / len; stepY *= max / len; }

        _remX += stepX;
        _remY += stepY;
        int mx = (int)MathF.Truncate(_remX);
        int my = (int)MathF.Truncate(_remY);
        _remX -= mx;
        _remY -= my;
        if (mx != 0 || my != 0) InputSender.MoveRelative(mx, my);
    }
}

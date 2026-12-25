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
        bool demo = false;
        int pidOverride = 0;
        for (int i = 0; i < args.Length; i++)
        {
            switch (args[i])
            {
                case "--config": if (i + 1 < args.Length) configPath = args[++i]; break;
                case "--mode": if (i + 1 < args.Length) modeOverride = args[++i].Trim().ToLowerInvariant(); break;
                case "--demo": demo = true; break;
                case "--pid": if (i + 1 < args.Length) int.TryParse(args[++i], out pidOverride); break;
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
        if (pidOverride > 0) cfg.Pid = pidOverride;

        Console.WriteLine("PBExternalDMA 0.1.1");
        Console.WriteLine("mode: " + cfg.Mode + (demo ? " (demo)" : "") + "  config: " + Path.GetFullPath(configPath));
        if (cfg.Mode == "assist")
            Console.WriteLine("WARNING: assist mode sends mouse input (aimbot/triggerbot); server-side behavior detection is possible.");

        Process browserProc = null;
        if (cfg.LaunchBrowser)
        {
            try
            {
                browserProc = BrowserLauncher.Launch(cfg, Console.WriteLine);
                if (browserProc != null)
                    Console.WriteLine("browser pid=" + browserProc.Id + " (closing browser exits this app)");
            }
            catch (Exception e)
            {
                Console.Error.WriteLine("browser launch failed: " + e.Message);
            }
        }

        VmmDma dma = null;
        GameReader reader = null;
        string fatal = null;
        if (!demo)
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

        var overlay = new OverlayForm(cfg);
        bool stop = false;
        bool ingest = true; // F9 toggles aim/trigger (assist mode)
        bool overlayVisible = true;
        var aim = new AimController(cfg);
        var engine = new Thread(() =>
        {
            var sw = Stopwatch.StartNew();
            bool prevF8 = false, prevF9 = false, prevEnd = false;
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
                    bool end = InputSender.IsKeyDown("End");
                    if (f8 && !prevF8)
                    {
                        overlayVisible = !overlayVisible;
                        overlay.SetOverlayVisible(overlayVisible);
                    }
                    if (f9 && !prevF9)
                    {
                        ingest = !ingest;
                        Console.WriteLine("assist input: " + (ingest ? "ON" : "OFF"));
                    }
                    if (end && !prevEnd) { stop = true; overlay.RequestClose(); break; }
                    prevF8 = f8; prevF9 = f9; prevEnd = end;

                    Frame frame;
                    if (demo)
                    {
                        frame = BuildDemoFrame(sw.Elapsed.TotalSeconds, cfg);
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
                        Console.WriteLine("status: " + frame.Status + (cfg.Mode == "assist" ? "  assist=" + (ingest ? "on" : "off") : ""));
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

        if (browserProc != null)
        {
            try
            {
                browserProc.EnableRaisingEvents = true;
                browserProc.Exited += (_, _) =>
                {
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
            dma?.Dispose();
        }
        if (fatal != null) PauseInteractive();
        return 0;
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
    long _nextTriggerAt;

    public AimController(AppConfig cfg) { _cfg = cfg; }

    public void Process(Frame frame, bool enabled)
    {
        if (!enabled || frame.Boxes.Count == 0) return;
        if (!InputSender.IsForegroundProcess(_cfg.ProcessName)) return;

        float cx = frame.ViewportX + frame.ViewportWidth * 0.5f;
        float cy = frame.ViewportY + frame.ViewportHeight * 0.5f;

        PlayerBox bestAim = null;
        float bestD2 = float.MaxValue;
        PlayerBox bestTrig = null;
        float bestTrigD2 = _cfg.TriggerRadiusPx * _cfg.TriggerRadiusPx;

        foreach (var b in frame.Boxes)
        {
            float dx = b.AimX - cx, dy = b.AimY - cy;
            float d2 = dx * dx + dy * dy;
            if (_cfg.AimKey == "None" || InputSender.IsKeyDown(_cfg.AimKey))
            {
                if (d2 <= _cfg.AimFovPx * _cfg.AimFovPx && d2 < bestD2) { bestD2 = d2; bestAim = b; }
            }
            if (d2 <= bestTrigD2) { bestTrigD2 = d2; bestTrig = b; }
        }

        if (bestAim != null)
        {
            float dx = bestAim.AimX - cx;
            float dy = bestAim.AimY - cy;
            float stepX = dx / _cfg.AimSmooth;
            float stepY = dy / _cfg.AimSmooth;
            float max = MathF.Max(0.5f, _cfg.AimMaxStepPx);
            float len = MathF.Sqrt(stepX * stepX + stepY * stepY);
            if (len > max) { stepX *= max / len; stepY *= max / len; }
            int mx = (int)MathF.Round(stepX);
            int my = (int)MathF.Round(stepY);
            if (mx != 0 || my != 0) InputSender.MoveRelative(mx, my);
        }

        if (_cfg.TriggerEnabled && bestTrig != null)
        {
            long now = Environment.TickCount64;
            bool keyOk = string.Equals(_cfg.TriggerKey, "None", StringComparison.OrdinalIgnoreCase)
                         || InputSender.IsKeyDown(_cfg.TriggerKey);
            if (keyOk && now >= _nextTriggerAt)
            {
                _nextTriggerAt = now + Math.Clamp(_cfg.TriggerCooldownMs, 20, 2000);
                InputSender.ClickLeft(Math.Clamp(_cfg.TriggerPressMs, 1, 100));
            }
        }
    }
}

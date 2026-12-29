using System.Diagnostics;
using System.Windows.Forms;

namespace PBStealth;

/// <summary>
/// New default entry point: Chromium → WinHTTP WebSocket CDP → single in-page
/// reader → frame ingest → ImGui/D3D11 overlay → SendInput aim. Old GDI pipeline
/// stays available with --legacy.
/// </summary>
internal static class Bootstrap
{
    sealed class Options
    {
        public bool UseChrome;          // --chrome: reuse an existing DevTools endpoint when present
        public bool AttachOnly;         // --attach: never launch
        public bool Launch;             // --launch-shootingpoint
        public bool Mobile;
        public bool NoOverlay;
        public bool NoInject;
        public bool Inject;
        public bool Domains;
        public bool SendInputAim;
        public bool StrictLicense;
        public bool AllowTrial;
        public bool Clean;
        public bool OpenSettings;
        public bool Dma;
        public string DmaFile;
        public string LicensePath;
        public string LicenseKey;
        public string LicenseServerUrl = LicenseClient.DefaultServer;
        public string BrowserPath;
        public string Profile = "";
        public string Url = "https://shootingpoint.xyz/";
        public string UserAgent;
        public int Port = 0;

        public static Options Parse(string[] args)
        {
            var o = new Options();
            for (int i = 0; i < args.Length; i++)
            {
                string a = args[i];
                string Next() => i + 1 < args.Length ? args[++i] : null;
                switch (a)
                {
                    case "--chrome": o.UseChrome = true; break;
                    case "--attach": o.AttachOnly = true; break;
                    case "--launch-shootingpoint": o.Launch = true; break;
                    case "--mobile": o.Mobile = true; break;
                    case "--no-overlay": o.NoOverlay = true; break;
                    case "--no-inject": o.NoInject = true; break;
#if !LEGACY_DEFAULT
                    case "--inject": o.Inject = true; break;
#endif
                    case "--domains": o.Domains = true; break;
                    case "--sendinput": o.SendInputAim = true; break;
                    case "--settings": o.OpenSettings = true; break;
                    case "--strict-license": o.StrictLicense = true; break;
                    case "--allow-trial": o.AllowTrial = true; break;
                    case "--clean": o.Clean = true; break;
                    case "--dma": o.Dma = true; break;
                    case "--dma-file": o.DmaFile = Next(); break;
                    case "--license": o.LicensePath = Next(); break;
                    case "--key": o.LicenseKey = Next(); break;
                    case "--license-server": o.LicenseServerUrl = Next() ?? o.LicenseServerUrl; break;
                    case "--browser": o.BrowserPath = Next(); break;
                    case "--profile": o.Profile = Next() ?? o.Profile; break;
                    case "--url": o.Url = Next() ?? o.Url; break;
                    case "--ua": o.UserAgent = Next(); break;
                    case "--port": if (int.TryParse(Next(), out int p)) o.Port = p; break;
                    default:
                        if (a.StartsWith("--port=", StringComparison.Ordinal) &&
                            int.TryParse(a[7..], out int pe)) o.Port = pe;
                        else if (a.StartsWith("--license=", StringComparison.Ordinal)) o.LicensePath = a[10..];
                        else if (a.StartsWith("--dma-file=", StringComparison.Ordinal)) o.DmaFile = a[11..];
                        break;
                }
            }
            if (o.Launch && o.AttachOnly) o.AttachOnly = false;
            return o;
        }
    }

    public static int Run(string[] args)
    {
        var opt = Options.Parse(args);
        if (string.IsNullOrWhiteSpace(opt.Profile)) opt.Profile = Program.DefaultProfileDir;
        Program.SetProfileDir(opt.Profile);
        Program.LoadConfigFile();
        Program.Log("bootstrap: " + string.Join(' ', args));

        if (opt.Clean)
        {
            Program.Log(Program.RunClean("all", false));
            if (!opt.Launch) return 0;
        }
        Program.Log("dma: " + (opt.Dma ? "requested" : "off"));

        string exeDir = AppContext.BaseDirectory;

        if (!string.IsNullOrWhiteSpace(opt.LicenseKey)) Program.LicenseKey = opt.LicenseKey.Trim();
        if (!string.IsNullOrWhiteSpace(opt.LicenseServerUrl)) Program.LicenseServer = opt.LicenseServerUrl.Trim();

        bool licensed = Program.CheckLicense(out string licMsg);
        if (!licensed && !opt.AllowTrial)
        {
            Program.FeaturesLocked = true;
            Program.Log("license: locked (" + licMsg + ")");
            StartUiThread();
            Program.OpenSettings();
            MessageBox.Show(
                "PBStealth ต้องมี license ก่อนใช้งาน\n\n" + licMsg +
                "\n\nใส่คีย์ในแท็บ TOOLS แล้วกด Activate\nเมื่อ Activate สำเร็จ โปรแกรมจะทำงานต่อเอง",
                "PBStealth license", MessageBoxButtons.OK, MessageBoxIcon.Warning);
            while (Program.FeaturesLocked && !Program.Exiting) Thread.Sleep(400);
            if (Program.Exiting) return 2;
            licensed = true;
        }
        if (!licensed)
        {
            if (opt.StrictLicense)
            {
                Program.Log("license: " + licMsg);
                return 2;
            }
            Program.TrialMode = true;
            Program.Log("license: trial mode (" + licMsg + ")");
        }
        else Program.Log("license: " + licMsg);

        var dma = new DmaBackend();
        if (opt.Dma)
        {
            dma.Load(opt.DmaFile);
            Program.Log(dma.Status);
        }

        int port = opt.Port;
        bool haveEndpoint = false;

        if (opt.UseChrome)
        {
            if (BrowserLocator.TryDevToolsPort(out int found)) { port = found; haveEndpoint = true; }
            else if ((port = BrowserLocator.ScanPorts()) != 0) haveEndpoint = true;
            Program.Log(haveEndpoint ? "chrome: attached to port " + port : "chrome: no DevTools endpoint found");
        }
        if (port == 0) port = opt.AttachOnly ? 9222 : Program.PickFreePort(Random.Shared.Next(40000, 61000));

#if LEGACY_DEFAULT
        // Customer builds are LEGACY_DEFAULT: Probe/StealthProbe only. The old
        // ReaderPayload inject path is compiled out (guard toolTraces flags sffx.*).
        opt.Inject = false;
#endif
        bool stealth = !opt.Inject;
        string launchUrl = stealth && !opt.AttachOnly ? "about:blank" : opt.Url;

        if (!haveEndpoint && !opt.AttachOnly)
        {
            string browser = opt.BrowserPath;
            if (string.IsNullOrWhiteSpace(browser) && !string.IsNullOrWhiteSpace(Program.BrowserPath) && File.Exists(Program.BrowserPath))
                browser = Program.BrowserPath;
            if (browser == null && !BrowserLocator.FindBrowser(out browser))
            {
                Program.Log("browser: none found");
                return 3;
            }
            Program.BrowserProcess = BrowserLocator.Launch(browser, port, opt.Profile, launchUrl, opt.Mobile, opt.UserAgent);
            Program.Log("browser: launched " + browser + " port " + port);
        }

        if (!BrowserLocator.WaitForPort(port, 20000))
        {
            Program.Log("cdp: port " + port + " never opened");
            return 4;
        }
        try { BrowserLocator.ScrubDebugCommandLine(opt.Profile, port); BrowserLocator.StartDebugScrubber(opt.Profile, port); } catch { }

        if (!BrowserLocator.PageWsPath(port, out string wsPath, out string wsErr))
        {
            Program.Log("cdp: " + wsErr);
            return 5;
        }

        var cdp = new CdpSession();
        cdp.Log += m => Program.Log(m);
        if (!cdp.Connect("127.0.0.1", port, wsPath, out string connErr))
        {
            Program.Log("cdp: " + connErr);
            return 6;
        }
        Program.Log("cdp: connected " + wsPath);
        Program.BrowserCloser = () =>
        {
            try { cdp.Call("Browser.close", null, 1500); }
            catch (Exception e) { Program.Log("browser.close: " + e.Message); }
        };

        GuardPolicy.Initialize(Program.Log);
        GuardPolicy.StartAutoRefresh(Program.Log);
        if (GuardPolicy.Outdated(out string policyMin))
        {
            Program.Log("guard policy: BLOCKED app " + Program.Version + " requires " + policyMin);
            return 7;
        }

        var store = new FrameStore();
        var overlay = new NativeOverlay();
        bool overlayReady = false;

#if !LEGACY_DEFAULT
        cdp.Event += ev => OnCdpEvent(cdp, ev, store, overlay);
#endif

        try
        {
            if (stealth)
            {
                // Same detection surface as the legacy build: only Fetch (guard
                // rewrite) + Page.navigate. No Runtime/Target/Debugger domains.
                new GuardFetchPatcher(cdp, Program.Log).Enable();
                if (!opt.AttachOnly)
                {
                    cdp.Call("Page.navigate", new { url = opt.Url }, 8000);
                    Program.Log("nav: " + opt.Url);
                    /* hold the customer here until the guard check decides */
                    Program.RunScanGate();
                }
                Program.Log("stealth: Runtime/Target domains off, no page globals");
            }
#if !LEGACY_DEFAULT
            else
            {
                cdp.EnableAutoAttach();
                cdp.Call("Runtime.enable", null, 3000);
                cdp.Call("Page.enable", null, 3000);
                Program.Log("inject: " + cdp.Eval(ReaderPayload.Js, 4000));
            }
#endif
        }
        catch (Exception e) { Program.Log("cdp setup: " + e.Message); }

        if (!opt.NoOverlay)
        {
            if (overlay.Load(out string ovErr) && overlay.Start())
            {
                overlayReady = true;
                overlay.Flags(BuiltinEsp.EspOn, BuiltinEsp.ShowHp, BuiltinEsp.ShowName, BuiltinEsp.ShowDist, true, true);
                overlay.Fov(BuiltinEsp.AimFovPx);
                Program.Log("overlay: pbs_overlay.dll ready");
            }
            else Program.Log("overlay: " + ovErr);
        }

        var input = new NativeInput();
        long lastAimTick = 0;
        long lastProbe = 0, lastAimEval = 0;
        float lastDpr = 1f;
        double lastScale = 1;
        int frames = 0, fps = 0;
        long fpsAt = Environment.TickCount64;
        int fpsBase = 0;
        long lastFrameLog = Environment.TickCount64;
        double carryX = 0, carryY = 0;
        bool lastAimOn = BuiltinEsp.AimOn;
        bool lastKeyAim = false, lastKeyOverlay = false, lastKeyPanic = false, lastKeyQuit = false, lastKeySettings = false, lastKeyFov = false;
        bool wasPlaying = false;
        long lastGuardMon = 0;

        Program.OverlayVisible = true;
        Program.OverlaySink = on => { if (overlayReady) overlay.Show(on); };
        StartUiThread();
        if (opt.OpenSettings)
        {
            Thread.Sleep(300);
            Program.OpenSettings();
        }

        while (!Program.Exiting)
        {
            Program.RevalidateIfDue();
            bool keyAim = KeyDown(0x78);      // F9
            bool keyOverlay = KeyDown(0x2D);  // Insert -> settings window
            bool keyPanic = KeyDown(0x79);    // F10
            bool keyQuit = KeyDown(0x23);     // End
            bool keySettings = KeyDown(0x77); // F8
            bool keyFov = KeyDown(0x76);      // F7 -> overlay

            if (keyAim && !lastKeyAim)
            {
                BuiltinEsp.AimOn = !BuiltinEsp.AimOn;
                Program.Log("aim " + (BuiltinEsp.AimOn ? "ON" : "OFF"));
            }
            if (BuiltinEsp.AimOn != lastAimOn)
            {
                lastAimOn = BuiltinEsp.AimOn;
                SetPageAim(cdp, BuiltinEsp.AimOn);
            }
            if (keyOverlay && !lastKeyOverlay) Program.ToggleSettings();
            if (keyFov && !lastKeyFov)
            {
                Program.SetOverlayVisible(!Program.OverlayVisible);
                Program.Log("overlay " + (Program.OverlayVisible ? "ON" : "OFF"));
            }
            if (keySettings && !lastKeySettings) Program.OpenSettings();
            if (keyPanic && !lastKeyPanic)
            {
                BuiltinEsp.AimOn = false;
                BuiltinEsp.EspOn = false;
                SetPageAim(cdp, false);
                Program.SetOverlayVisible(false);
                Program.Log("panic");
            }
            if (keyQuit && !lastKeyQuit) break;

            lastKeyAim = keyAim;
            lastKeyOverlay = keyOverlay;
            lastKeyPanic = keyPanic;
            lastKeyQuit = keyQuit;
            lastKeySettings = keySettings;
            lastKeyFov = keyFov;

            long now = Environment.TickCount64;

            if (stealth && now - lastProbe >= 12)
            {
                lastProbe = now;
                try
                {
                    string json = cdp.Eval(StealthProbe.Js, 1200);
                    if (!string.IsNullOrEmpty(json) && FrameData.TryParse(json, out FrameData probeFrame))
                    {
                        lastDpr = probeFrame.Dpr > 0 ? probeFrame.Dpr : 1f;
                        if (probeFrame.CamFov > 1f && probeFrame.CamFov > BuiltinEsp.AimBaseFov)
                            BuiltinEsp.AimBaseFov = Math.Min(120f, probeFrame.CamFov);
                        store.Set(probeFrame);
                        overlay.Frame(json);
                    }
                }
                catch { }
            }

            if (store.Get(out FrameData frame, out long seq))
            {
                if (now - lastGuardMon >= 1000)
                {
                    lastGuardMon = now;
                    GuardGate.MonitorLoaded(frame.Ok, Program.Log);
                }
                if (GuardGate.IsBlocked)
                {
                    try { Program.LockFeatures(); } catch { }
                    Thread.Sleep(100);
                    continue;
                }
                if (frame.Ok && !wasPlaying) _ = GuardPolicy.RefreshAsync(Program.Log, 2000);
                wasPlaying = frame.Ok;

                if (overlayReady && BrowserLocator.FindGameViewport(frame.W, frame.H, frame.Dpr, out int ox0, out int oy0, out double scale0))
                {
                    lastScale = scale0;
                    overlay.Viewport(ox0, oy0, scale0);
                }

                if (BuiltinEsp.AimOn && stealth && Program.AimHeldNow() && now - lastAimEval >= 16)
                {
                    long prevAim = lastAimEval;
                    lastAimEval = now;
                    try
                    {
                        float dt = prevAim == 0 ? 16f : Math.Clamp((float)(now - prevAim), 1f, 50f);
                        string prefer = now - BuiltinEsp.AimLockAt < 500 ? BuiltinEsp.AimLockId : "";
                        double pxPerCss = lastScale > 0.2 ? lastScale : (lastDpr > 0 ? lastDpr : 1);
                        var aimOut = Probe.ParseAim(cdp.Eval(Probe.AimJs(BuiltinEsp.ActiveFov, BuiltinEsp.AimSmooth, (float)pxPerCss, dt, BuiltinEsp.AimVisibleOnly, prefer, BuiltinEsp.AimBone, BuiltinEsp.AimBlock, BuiltinEsp.AimFovMode, BuiltinEsp.AimBaseFov, (int)BuiltinEsp.AimPredictMs, BuiltinEsp.AimTrack, Program.AimHistoryJson()), 1500));
                        BuiltinEsp.LastAim = aimOut;
                        Program.AimHistoryUpdate(aimOut.Heads, now);
                        if (aimOut.Ok) { BuiltinEsp.AimLockId = aimOut.Id; BuiltinEsp.AimLockAt = now; }
                        else if (!string.IsNullOrEmpty(BuiltinEsp.AimLockId) && now - BuiltinEsp.AimLockAt > 500) BuiltinEsp.AimLockId = "";
                        if (overlayReady) overlay.Lock(aimOut.Ok, aimOut.Sx ?? 0, aimOut.Sy ?? 0);
                        if (!aimOut.Ok && aimOut.Why != "no-target" && now - _lastAimLog > 5000)
                        {
                            _lastAimLog = now;
                            Program.Log($"aim: {aimOut.Why} inRing={aimOut.InRing} blocked={aimOut.Blocked} r={(aimOut.Radius ?? 0):0.#} scale={pxPerCss:0.##} psx={aimOut.Psx:0.##} psy={aimOut.Psy:0.##}");
                        }
                    }
                    catch { }
                }
                else if (stealth && !BuiltinEsp.AimOn)
                {
                    BuiltinEsp.LastAim = null;
                    if (overlayReady) overlay.Lock(false, 0, 0);
                }

                if (BuiltinEsp.AimOn && !stealth && now - lastAimTick >= 8)
                {
                    lastAimTick = now;
                    TickAim(frame, input, ref carryX, ref carryY);
                }

                if (overlayReady)
                {
                    overlay.Flags(BuiltinEsp.EspOn, BuiltinEsp.ShowHp, BuiltinEsp.ShowName, BuiltinEsp.ShowDist, BuiltinEsp.AimDrawFov, true);
                    overlay.Crosshair(BuiltinEsp.DrawCrosshair);
                    overlay.StatusVisible(BuiltinEsp.ShowStatus);
                    overlay.Fov(BuiltinEsp.AimFovPx);
                    bool ringFull = BuiltinEsp.LastAim?.Full ?? false;
                    double ringCx, ringCy, ringR;
                    if (BuiltinEsp.LastAim is { Full: false, Cx: { } acx, Cy: { } acy, Radius: { } ar })
                    {
                        ringCx = acx; ringCy = acy; ringR = ar;
                    }
                    else
                    {
                        ringCx = frame.W / 2.0; ringCy = frame.H / 2.0;
                        if (BuiltinEsp.AimFovMode == "deg")
                        {
                            if (BuiltinEsp.AimFovDeg >= 175f) { ringFull = true; ringR = 1; }
                            else
                            {
                                double baseFov = BuiltinEsp.AimBaseFov > 1 ? BuiltinEsp.AimBaseFov : (frame.CamFov > 1 ? frame.CamFov : 70);
                                double ratio = Math.Tan(Math.Clamp(BuiltinEsp.AimFovDeg, 0.1f, 179f) * Math.PI / 360.0) /
                                               Math.Tan(baseFov * Math.PI / 360.0);
                                ringR = ratio * (frame.H / 2.0);
                            }
                        }
                        else ringR = BuiltinEsp.AimFovPx / (lastScale > 0.2 ? lastScale : 1);
                    }
                    overlay.AimRing(!ringFull, ringCx, ringCy, ringR);
                    overlay.Status($"v{Program.Version} frames:{frames} fps:{fps} players:{frame.Players.Count} aim:{(BuiltinEsp.AimOn ? "on" : "off")} {(frame.Ok ? "" : frame.Why)}");
                }
            }

            frames++;
            long tick = Environment.TickCount64;
            if (tick - fpsAt >= 1000)
            {
                fps = frames - fpsBase;
                fpsBase = frames;
                fpsAt = tick;
            }
            if (tick - lastFrameLog >= 3000)
            {
                store.Get(out FrameData probe, out _);
#if LEGACY_DEFAULT
                Program.Log($"frames loop:{frames} state:{(probe?.Ok == true ? "ok" : probe?.Why ?? "none")}");
#else
                Program.Log($"frames loop:{frames} events:{_cdpEvents} sffx:{_frameEvents} state:{(probe?.Ok == true ? "ok" : probe?.Why ?? "none")}");
#endif
                lastFrameLog = tick;
            }

            Thread.Sleep(8);
        }

        overlay.Dispose();
        cdp.Dispose();
        dma.Dispose();
        try { Program.RequestExit(); } catch { }
        Program.Log("exit");
        return 0;
    }

#if !LEGACY_DEFAULT
    static int _cdpEvents;
    static int _frameEvents;
    static bool _loggedParseFail;
#endif
    static long _lastAimLog;

    static bool _uiStarted;

    static void StartUiThread()
    {
        if (_uiStarted) return;
        _uiStarted = true;
        var thread = new Thread(() =>
        {
            var pump = new Form { Text = "pbs-ui", ShowInTaskbar = false, Opacity = 0, Width = 1, Height = 1 };
            Program.UiContext = SynchronizationContext.Current;
            Program.CreateTray();
            UpdateService.Start();
            Application.Run(new ApplicationContext());
            pump.Dispose();
        })
        { IsBackground = true, Name = "pbs-ui" };
        thread.SetApartmentState(ApartmentState.STA);
        thread.Start();
    }

#if !LEGACY_DEFAULT
    static void OnCdpEvent(CdpSession cdp, CdpEvent ev, FrameStore store, NativeOverlay overlay)
    {
        _cdpEvents++;
        if (ev.Method != "Runtime.consoleAPICalled") return;
        if (!ev.Params.TryGetProperty("args", out var args) || args.ValueKind != System.Text.Json.JsonValueKind.Array)
            return;

        var list = args.EnumerateArray().ToArray();
        if (list.Length < 2) return;

        // console args are CDP RemoteObjects: {type:"string", value:"..."}.
        static string StringArg(System.Text.Json.JsonElement e)
        {
            if (e.ValueKind != System.Text.Json.JsonValueKind.Object) return null;
            if (!e.TryGetProperty("type", out var t) || t.ValueKind != System.Text.Json.JsonValueKind.String ||
                t.GetString() != "string") return null;
            return e.TryGetProperty("value", out var v) && v.ValueKind == System.Text.Json.JsonValueKind.String
                ? v.GetString()
                : null;
        }

        if (StringArg(list[0]) != "sffx.frame") return;
        string json = StringArg(list[1]);
        if (string.IsNullOrEmpty(json)) return;

        if (FrameData.TryParse(json, out FrameData frame))
        {
            _frameEvents++;
            store.Set(frame);
            overlay.Frame(json);
        }
        else if (_frameEvents == 0 && !_loggedParseFail)
        {
            _loggedParseFail = true;
            Program.Log("frame parse failed: " + FrameData.LastError);
        }
    }
#endif

    static void TickAim(FrameData f, NativeInput input, ref double carryX, ref double carryY)
    {
        if (!f.Ok || !f.MeAlive || !f.Aim.Has) { carryX = carryY = 0; return; }

        double dx = f.Aim.Dx, dy = f.Aim.Dy;
        double mag = Math.Sqrt(dx * dx + dy * dy);
        const double maxStep = 180;
        if (mag > maxStep) { dx *= maxStep / mag; dy *= maxStep / mag; }
        if (Math.Abs(dx) < 1.5 && Math.Abs(dy) < 1.5) return;

        carryX += dx;
        carryY += dy;
        int stepX = (int)carryX, stepY = (int)carryY;
        if (stepX == 0 && stepY == 0) return;
        carryX -= stepX;
        carryY -= stepY;
        input.MoveRel(stepX, stepY);
    }

    static void SetPageAim(CdpSession cdp, bool on)
    {
#if LEGACY_DEFAULT
        // ReaderPayload inject mode is compiled out of customer builds.
        _ = cdp; _ = on;
#else
        try
        {
            cdp.Eval("(function(){var s=globalThis[Symbol.for('sffx.state')];if(!s)return 'no-state';s.aimOn=" +
                     (on ? "true" : "false") + ";return 'ok';})()", 1500);
        }
        catch { }
#endif
    }

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    static extern short GetAsyncKeyState(int key);

    static bool KeyDown(int vk) => (GetAsyncKeyState(vk) & 0x8000) != 0;
}

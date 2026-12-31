using System.Diagnostics;
using System.Drawing;
using System.Runtime.InteropServices;
using System.Text.Json;
using PBStealth.Api;

namespace PBStealth;

public static class Program
{
    static readonly object _logLock = new();

    [DllImport("winmm.dll")] static extern uint timeBeginPeriod(uint uPeriod);
    [DllImport("winmm.dll")] static extern uint timeEndPeriod(uint uPeriod);

    [DllImport("kernel32.dll")] static extern IntPtr GetConsoleWindow();
    [DllImport("user32.dll", EntryPoint = "GetWindowLongPtrW")] static extern IntPtr GetWindowLongPtr(IntPtr hWnd, int nIndex);
    [DllImport("user32.dll", EntryPoint = "SetWindowLongPtrW")] static extern IntPtr SetWindowLongPtr(IntPtr hWnd, int nIndex, IntPtr dwNewLong);
    [DllImport("user32.dll")] static extern bool SetWindowPos(IntPtr hWnd, IntPtr hWndInsertAfter, int X, int Y, int cx, int cy, uint uFlags);
    [DllImport("user32.dll")] static extern bool ShowWindow(IntPtr hWnd, int nCmdShow);
    [DllImport("user32.dll")] static extern int GetSystemMetrics(int nIndex);

    const int GWL_STYLE = -16, GWL_EXSTYLE = -20;
    const int WS_MAXIMIZEBOX = 0x00010000;
    const long WS_EX_TOOLWINDOW = 0x00000080L, WS_EX_APPWINDOW = 0x00040000L;
    const uint SWP_NOSIZE_ = 0x0001, SWP_NOMOVE_ = 0x0002, SWP_NOZORDER_ = 0x0004, SWP_NOACTIVATE_ = 0x0010;
    const int SW_HIDE = 0;

    static void SetupConsoleWindow()
    {
        try
        {
            IntPtr h = GetConsoleWindow();
            if (h == IntPtr.Zero) return;
            try { Console.SetWindowSize(64, 14); } catch { }
            try { Console.SetBufferSize(64, 14); } catch { }
            long style = GetWindowLongPtr(h, GWL_STYLE).ToInt64();
            style &= ~WS_MAXIMIZEBOX;
            SetWindowLongPtr(h, GWL_STYLE, new IntPtr(style));
            long ex = GetWindowLongPtr(h, GWL_EXSTYLE).ToInt64();
            ex &= ~WS_EX_APPWINDOW;
            ex |= WS_EX_TOOLWINDOW;
            SetWindowLongPtr(h, GWL_EXSTYLE, new IntPtr(ex));
            int w = 600, hgt = 280;
            int sw = GetSystemMetrics(0), sh = GetSystemMetrics(1);
            SetWindowPos(h, IntPtr.Zero, Math.Max(0, (sw - w) / 2), Math.Max(0, (sh - hgt) / 2), w, hgt,
                SWP_NOZORDER_ | SWP_NOACTIVATE_);
            CaptureGuard.Apply(h, true);
        }
        catch { }
    }

    static void HideConsoleWindow()
    {
        try
        {
            IntPtr h = GetConsoleWindow();
            if (h != IntPtr.Zero) ShowWindow(h, SW_HIDE);
            if (h != IntPtr.Zero) CaptureGuard.Apply(h, true);
        }
        catch { }
    }

    /// <summary>Generic per-user state folder (encrypted config, no descriptive names).</summary>
    public static string DataDir => SecureStore.DataDir;

    public static string ConfigPath => Path.Combine(DataDir, "state.dat");

    static string _logPath = Path.Combine(DataDir, "trace.log");
    static readonly bool LogToDisk = Environment.GetEnvironmentVariable("PBSTEALTH_LOG") == "1";
    static CdpClient _cdp;
    static int _guardInputLocked;
    static readonly CancellationTokenSource _cts = new();
    static Overlay _overlay;
    static FpsOverlay _fpsOverlay;
    static PluginManager _plugins;
    static NativeInput _input;
    static Dictionary<string, string> _config = new();
    static NotifyIcon _tray;
    static Mutex _single;
    static SettingsForm _settings;
    static volatile bool _exiting;
    static int _exitRequested;
    static bool _showRemoteOnStart;
    static bool _consoleMode;
    static string _lastWinMap;
    static long _lastAimTick;
    static long _lastAimLog;
    static long _lastCenterLog;
    static long _lastItemBoost;
    static long _lastTurboLog;
    static bool _assistWasOn;
    static int _aimOkN, _aimMissN, _aimBlockedN, _aimErrN;   // 5-second aim summary
    static bool _trigDown;
    static long _trigUpAt;
    static long _trigNextTap;
    static int _swapPhase;
    static long _swapNextAt;
    static bool _swapFiring;
    static ushort _swapDownVk;
    static bool _mobileArmed;
    const int SwapShotMs = 20;
    const int SwapKeyMs = 12;

    public static string Status { get; private set; } = "starting";
    public const string Version = "0.8.90";
    public static string ProfileDir { get; private set; } = "";
    public static string LogPath => _logPath;
    /// <summary>Evaluate a JS snippet in the game page (read-only callers only). Null until CDP attaches.</summary>
    public static Func<string, string> PageEval;
    static int _cdpPort = 9222;
    static string _gameUrl = "https://shootingpoint.xyz/";
    public static string LicenseServer = LicenseClient.DefaultServer;
    public static string LicenseKey = "";
    public static string LicenseStatus = "not activated";
    public static bool FeaturesLocked;
    public static bool TrialMode;
    // License/version gate bypass. Compiled in ONLY when built with -p:DefineConstants=PBTEST
    // (local test build). The customer release build has none of this and TestMode is a
    // constant false, so every `if (TestMode)` branch is dead code that never runs.
#if PBTEST
    public static bool TestMode = Environment.GetEnvironmentVariable("PBSTEALTH_TEST") == "1";
#else
    public const bool TestMode = false;
#endif
    public static string BrowserPath = "";
    public static bool MobileBypass = false;
    public static bool ShowFps = true;
    public static bool UnlockFps = false;
    public static void SetShowFps(bool visible)
    {
        ShowFps = visible;
        SaveConfig();
        RunOnUi(() => { if (_fpsOverlay != null && !_fpsOverlay.IsDisposed) _fpsOverlay.Visible = visible; });
    }
    static readonly object _mobileLock = new object();
    static string _mobileScriptId;
    public static void SetProfileDir(string path) => ProfileDir = path ?? "";
    public static Action BrowserCloser;
    public static Process BrowserProcess;
    public static Overlay OverlayForm => _overlay;
    public static bool Exiting => _exiting;
    public static SynchronizationContext UiContext;
    public static Action<bool> OverlaySink;
    public static bool OverlayVisible = true;
    public static bool CaptureGuardEnabled = true;
    public static bool RemoteEnabled = false;
    public static bool RemoteHidePcPanel = false;
    public static string RemoteToken = "";
    public static int RemotePort = 47831;

    public static void SetOverlayVisible(bool visible)
    {
        OverlayVisible = visible;
        if (_overlay != null) _overlay.DrawEnabled = visible;
        try { OverlaySink?.Invoke(visible); } catch (Exception e) { Log("overlay toggle: " + e.Message); }
    }

    public static T OnUi<T>(Func<T> fn)
    {
        try
        {
            var ctx = UiContext;
            if (ctx != null)
            {
                var tcs = new TaskCompletionSource<T>();
                ctx.Post(_ => { try { tcs.SetResult(fn()); } catch (Exception e) { tcs.SetException(e); } }, null);
                return tcs.Task.GetAwaiter().GetResult();
            }
            if (_overlay != null && _overlay.IsHandleCreated) return (T)_overlay.Invoke(fn);
            foreach (Form f in Application.OpenForms) if (f.IsHandleCreated) return (T)f.Invoke(fn);
        }
        catch { }
        return fn();
    }
    public static void OnUi(Action fn) => OnUi<object>(() => { fn(); return null; });

    /// <summary>Fire-and-forget marshal to the WinForms UI thread (never runs a form on a worker thread).</summary>
    public static void RunOnUi(Action fn)
    {
        try
        {
            var ctx = UiContext;
            if (ctx != null && SynchronizationContext.Current != ctx)
            {
                ctx.Post(_ => { try { fn(); } catch { } }, null);
                return;
            }
            if (_overlay != null && _overlay.IsHandleCreated && _overlay.InvokeRequired)
            {
                _overlay.BeginInvoke(fn);
                return;
            }
        }
        catch { }
        try { fn(); } catch { }
    }

    public static void OpenSettings()
    {
        void Show()
        {
            if (RemoteEnabled && RemoteHidePcPanel) { Log("settings: hidden (remote mode)"); return; }
            try
            {
                if (_settings == null || _settings.IsDisposed) _settings = new SettingsForm();
                _settings.Show();
                _settings.BringToFront();
                _settings.Activate();
                Log("settings: open");
            }
            catch (Exception e) { Log("settings: " + e.Message); }
        }

        var ctx = UiContext;
        if (ctx != null && SynchronizationContext.Current != ctx) ctx.Post(_ => Show(), null);
        else if (_overlay != null && _overlay.IsHandleCreated && _overlay.InvokeRequired) _overlay.BeginInvoke((Action)Show);
        else Show();
    }

    public static void ToggleSettings()
    {
        void Toggle()
        {
            if (RemoteEnabled && RemoteHidePcPanel) { Log("settings: hidden (remote mode)"); return; }
            try
            {
                if (_settings != null && !_settings.IsDisposed && _settings.Visible)
                {
                    _settings.Hide();
                    Log("settings: hidden");
                    return;
                }
                if (_settings == null || _settings.IsDisposed) _settings = new SettingsForm();
                _settings.Show();
                _settings.BringToFront();
                _settings.Activate();
                Log("settings: open");
            }
            catch (Exception e) { Log("settings: " + e.Message); }
        }

        var ctx = UiContext;
        if (ctx != null && SynchronizationContext.Current != ctx) ctx.Post(_ => Toggle(), null);
        else if (_overlay != null && _overlay.IsHandleCreated && _overlay.InvokeRequired) _overlay.BeginInvoke((Action)Toggle);
        else Toggle();
    }

    static void HideSettingsOnPc()
    {
        try
        {
            if (_settings == null || _settings.IsDisposed) return;
            if (_settings.InvokeRequired) _settings.BeginInvoke((Action)(() => { try { _settings.Hide(); } catch { } }));
            else _settings.Hide();
        }
        catch { }
    }

    public static void ApplyTrayVisibility()
    {
        void Apply()
        {
            try
            {
                if (_tray == null) return;
                bool show = !(RemoteEnabled && RemoteHidePcPanel);
                if (_tray.Visible != show) _tray.Visible = show;
            }
            catch { }
        }
        try
        {
            if (_overlay != null && _overlay.IsHandleCreated && _overlay.InvokeRequired)
            {
                _overlay.BeginInvoke((Action)Apply);
                return;
            }
        }
        catch { }
        Apply();
    }

    public static void SetCaptureGuard(bool on)
    {
        CaptureGuardEnabled = on;
        SaveConfig();
        void Apply()
        {
            try { CaptureGuard.RefreshAll(); } catch { }
        }
        try
        {
            var ctx = UiContext;
            if (ctx != null && SynchronizationContext.Current != ctx) ctx.Post(_ => Apply(), null);
            else if (_overlay != null && _overlay.IsHandleCreated && _overlay.InvokeRequired) _overlay.BeginInvoke((Action)Apply);
            else Apply();
        }
        catch { }
        Log("capture guard: " + (on ? "ON" : "OFF"));
    }

    public static void SetRemoteEnabled(bool on)
    {
        RemoteEnabled = on;
        if (on)
        {
            if (string.IsNullOrEmpty(RemoteToken)) RemoteToken = RemoteServer.NewToken();
            RemoteHidePcPanel = true;
            SaveConfig();
            RemoteServer.Start();
            HideSettingsOnPc();
            ApplyTrayVisibility();
            Log("remote: enabled on port " + RemoteServer.Port);
        }
        else
        {
            RemoteHidePcPanel = false;
            RemoteServer.Stop();
            SaveConfig();
            ApplyTrayVisibility();
            Log("remote: disabled");
        }
    }

    public static void SetRemoteHidePcPanel(bool hide)
    {
        RemoteHidePcPanel = hide;
        SaveConfig();
        if (hide) HideSettingsOnPc();
        ApplyTrayVisibility();
        Log("remote: PC panel " + (hide ? "hidden" : "allowed"));
    }

    public static void RefreshCaptureGuard()
    {
        RunOnUi(() => { try { CaptureGuard.RefreshAll(); } catch { } });
    }

    public static void OnRemoteConfigApplied(bool oldMobileBypass, bool oldHidePcPanel, bool oldCaptureGuard, string oldLang)
    {
        if (oldMobileBypass != MobileBypass) SetMobileBypass(MobileBypass);
        if (oldHidePcPanel != RemoteHidePcPanel)
        {
            if (RemoteHidePcPanel) HideSettingsOnPc();
            else OpenSettings();
            ApplyTrayVisibility();
        }
        if (oldCaptureGuard != CaptureGuardEnabled) RefreshCaptureGuard();
        if (!string.Equals(oldLang, I18n.Lang, StringComparison.Ordinal))
            RunOnUi(() => RefreshTrayLanguage());
    }

    static int _browserCloseSent;

    static void StartExitWatchdog()
    {
        try
        {
            var t = new Thread(() =>
            {
                try { Thread.Sleep(2000); } catch { }
                try { if (BrowserProcess != null && !BrowserProcess.HasExited) BrowserProcess.Kill(entireProcessTree: true); } catch { }
                try { Environment.Exit(0); } catch { }
            })
            { IsBackground = true, Name = "pbs-exit" };
            t.Start();
        }
        catch { }
    }

    static void ShutdownUi()
    {
        try { if (_tray != null) { _tray.Visible = false; _tray.Dispose(); _tray = null; } } catch { }
        try { if (_fpsOverlay != null && !_fpsOverlay.IsDisposed) { _fpsOverlay.Close(); _fpsOverlay.Dispose(); } } catch { }
        try { if (_settings != null && !_settings.IsDisposed) _settings.Close(); } catch { }
        try { if (_overlay != null && !_overlay.IsDisposed) _overlay.Close(); } catch { }
        try { Application.Exit(); } catch { }
        try { Application.ExitThread(); } catch { }
    }

    public static void RequestExit()
    {
        if (Interlocked.Exchange(ref _exitRequested, 1) == 1) return;
        try { ReleaseSwap(); } catch { }
        try { ReleaseTrigger(); } catch { }
        try { SaveConfig(); } catch { }
        _exiting = true;
        try { _cts.Cancel(); } catch { }
        StartExitWatchdog();
        try
        {
            if (BrowserProcess != null && !BrowserProcess.HasExited)
                BrowserProcess.Kill(entireProcessTree: true);
        }
        catch { }
        /* CDP close can block on a dead socket; never hold shutdown on it. */
        try { Task.Run(() => { try { BrowserCloser?.Invoke(); } catch { } }); } catch { }
        try
        {
            var ctx = UiContext;
            if (ctx != null)
            {
                try { ctx.Post(_ => ShutdownUi(), null); return; } catch { }
            }
            var ov = _overlay;
            if (ov != null && ov.IsHandleCreated)
            {
                try { ov.BeginInvoke((Action)ShutdownUi); return; } catch { }
            }
            ShutdownUi();
        }
        catch
        {
            try { Environment.Exit(0); } catch { }
        }
    }

    /// <summary>
    /// "Exit &amp; Close Game": shuts the launched game browser down (process +
    /// CDP Browser.close) and then exits PBStealth. Used by the settings button
    /// and the tray menu.
    /// </summary>
    public static void ExitAndCloseGame()
    {
        Log("exit: closing game browser, then exiting");
        /* RequestExit kills the launched browser tree first, then runs
           BrowserCloser asynchronously and forces process exit if needed. */
        RequestExit();
    }

    /// <summary>Language switch needs a fresh window so every label re-translates.</summary>
    public static void RestartSettingsWindow()
    {
        void Recreate()
        {
            try
            {
                bool visible = _settings != null && !_settings.IsDisposed && _settings.Visible;
                if (_settings != null && !_settings.IsDisposed) _settings.Dispose();
                if (visible)
                {
                    _settings = new SettingsForm();
                    _settings.Show();
                    Log("settings: recreated for language " + I18n.Lang);
                }
            }
            catch (Exception e) { Log("settings: recreate: " + e.Message); }
        }
        var ctx = UiContext;
        if (ctx != null && SynchronizationContext.Current != ctx) ctx.Post(_ => Recreate(), null);
        else Recreate();
    }

    public static Dictionary<string, object> SnapshotConfig()
    {
        return new Dictionary<string, object>
        {
                ["esp"] = BuiltinEsp.EspOn,
                ["aim"] = BuiltinEsp.AimOn,
                ["aimSmooth"] = Math.Round(BuiltinEsp.AimSmooth, 1),
                ["aimFov"] = (int)Math.Round(BuiltinEsp.ActiveFov),
                ["aimFovMode"] = BuiltinEsp.AimFovMode,
                ["aimFovDeg"] = Math.Round(BuiltinEsp.AimFovDeg, 1),
                ["aimFovPx"] = (int)Math.Round(BuiltinEsp.AimFovPx),
                ["maxDist"] = (int)Math.Round(BuiltinEsp.MaxDist),
                ["showBox"] = BuiltinEsp.ShowBox,
                ["showSkeleton"] = BuiltinEsp.ShowSkeleton,
                ["showHp"] = BuiltinEsp.ShowHp,
                ["showName"] = BuiltinEsp.ShowName,
                ["showDist"] = BuiltinEsp.ShowDist,
                ["showWeapon"] = BuiltinEsp.ShowWeapon,
                ["enemyColor"] = BuiltinEsp.EnemyColor.ToArgb(),
                ["teamColor"] = BuiltinEsp.TeamColor.ToArgb(),
                ["aimDrawFov"] = BuiltinEsp.AimDrawFov,
                ["crosshair"] = BuiltinEsp.DrawCrosshair,
                ["statusText"] = BuiltinEsp.ShowStatus,
                ["showTeam"] = BuiltinEsp.ShowTeam,
                ["itemBoostReloadOn"] = BuiltinEsp.ItemReloadOn,
                ["itemBoostReload"] = Math.Round(BuiltinEsp.ItemReload * 100f),
                ["itemBoostSwapOn"] = BuiltinEsp.ItemSwapOn,
                ["itemBoostSwap"] = Math.Round(BuiltinEsp.ItemSwap * 100f),
                ["noRecoilOn"] = BuiltinEsp.NoRecoilOn,
                ["noRecoil"] = Math.Round(BuiltinEsp.NoRecoilLevel * 100f),
                ["noSpreadOn"] = BuiltinEsp.NoSpreadOn,
                ["noSpread"] = Math.Round(BuiltinEsp.NoSpreadLevel * 100f),
                ["lang"] = I18n.Lang,
                ["hideLockLabel"] = BuiltinEsp.AimHideLockIndicator,
                // license key is intentionally NOT persisted — must be entered every launch
                ["licenseServer"] = LicenseServer,
                ["browserPath"] = BrowserPath,
                ["mobileBypass"] = MobileBypass,
                ["showFps"] = ShowFps,
                ["unlockFps"] = UnlockFps,
                ["aimVisibleOnly"] = BuiltinEsp.AimVisibleOnly,
                ["aimHold"] = BuiltinEsp.AimHold,
                ["aimHoldKey"] = BuiltinEsp.AimHoldKey,
                ["aimBone"] = BuiltinEsp.AimBone,
                ["aimBlock"] = BuiltinEsp.AimBlock,
                ["aimPredictMs"] = (int)Math.Round(BuiltinEsp.AimPredictMs),
                ["aimTrack"] = Math.Round(BuiltinEsp.AimTrack, 2),
                ["triggerOn"] = BuiltinEsp.TriggerOn,
                ["triggerHold"] = BuiltinEsp.TriggerHold,
                ["triggerHoldKey"] = BuiltinEsp.TriggerHoldKey,
                ["knifeSwapOn"] = BuiltinEsp.KnifeSwapOn,
                ["knifeSwapKey"] = BuiltinEsp.KnifeSwapKey,
                ["knifeSwapGun"] = BuiltinEsp.KnifeSwapGun,
                ["knifeSwapDelayMs"] = BuiltinEsp.KnifeSwapDelayMs,
                ["overlay"] = _overlay?.DrawEnabled ?? OverlayVisible,
                ["captureGuard"] = CaptureGuardEnabled,
                ["remoteHidePcPanel"] = RemoteHidePcPanel,
                ["remoteToken"] = RemoteToken,
                ["remotePort"] = RemotePort
        };
    }

    static readonly object _configFileLock = new();

    public static void SaveConfig()
    {
        try
        {
            BuiltinEsp.ClampSafety();
            var d = SnapshotConfig();
            lock (_configFileLock)
            {
                SecureStore.WriteText(ConfigPath,
                    JsonSerializer.Serialize(d, new JsonSerializerOptions { WriteIndented = true }));
            }
        }
        catch (Exception e) { Log("save config: " + e.Message); }
    }

    static bool Truthy(string s) => s == "1" || s.Equals("true", StringComparison.OrdinalIgnoreCase) || s.Equals("yes", StringComparison.OrdinalIgnoreCase);

    /// <summary>Arm/disarm the document-start mobile spoof on the live CDP target.</summary>
    static void ApplyMobileBypass(bool on)
    {
        var cdp = _cdp;
        if (cdp == null || !cdp.Connected) throw new InvalidOperationException("cdp not connected");
        lock (_mobileLock)
        {
            if (on)
            {
                try { cdp.CommandAsync("Page.enable", null, 4000).GetAwaiter().GetResult(); } catch { }
                // Do NOT call Emulation.setUserAgentOverride: it applies globally to the
                // challenges.cloudflare.com Turnstile iframe, causing Turnstile to fail
                // on Windows GPU/font vs Android UA mismatch. MobileSpoofJs skips Turnstile
                // and GuardWireShield sanitizes 9096/j.wk/9003/9030 on shootingpoint.xyz.
                if (string.IsNullOrEmpty(_mobileScriptId))
                {
                    var res = cdp.CommandAsync("Page.addScriptToEvaluateOnNewDocument",
                        new { source = Probe.MobileSpoofJs }, 4000).GetAwaiter().GetResult();
                    try { _mobileScriptId = res.GetProperty("result").GetProperty("identifier").GetString(); }
                    catch { _mobileScriptId = "?"; }
                }
                try { cdp.CommandAsync("Emulation.setTouchEmulationEnabled", new { enabled = false }, 4000).GetAwaiter().GetResult(); } catch { }
            }
            else
            {
                if (!string.IsNullOrEmpty(_mobileScriptId) && _mobileScriptId != "?")
                {
                    try { cdp.CommandAsync("Page.removeScriptToEvaluateOnNewDocument", new { identifier = _mobileScriptId }, 4000).GetAwaiter().GetResult(); } catch { }
                }
                _mobileScriptId = null;
                try { cdp.CommandAsync("Emulation.setTouchEmulationEnabled", new { enabled = false }, 4000).GetAwaiter().GetResult(); } catch { }
            }
        }
    }

    /// <summary>Toggle from Settings: persist, re-arm script and reload the game page (no app restart).</summary>
    public static void SetMobileBypass(bool on)
    {
        MobileBypass = on;
        SaveConfig();
        Log("mobile bypass: " + (on ? "ON" : "OFF") + (on && !GuardGate.Passed ? " — waiting for guard check" : " — reloading game page"));
        Task.Run(() =>
        {
            try
            {
                bool armed = !on || GuardGate.Passed;
                if (armed)
                {
                    _mobileArmed = on;
                    ApplyMobileBypass(on);
                }
                else
                {
                    _mobileArmed = false; // ProbeLoop arms after the guard passes.
                }
                var cdp = _cdp;
                if (cdp != null && cdp.Connected)
                {
                    try { cdp.CommandAsync("Page.reload", new { ignoreCache = true }, 4000).GetAwaiter().GetResult(); }
                    catch (Exception e) { Log("mobile bypass: reload failed: " + e.Message); }
                }
                Log("mobile bypass: " + (on ? (armed ? "armed" : "waiting for guard") : "disarmed") + " and reloaded");
            }
            catch (Exception e) { Log("mobile bypass: apply failed: " + e.Message); }
        });
    }

    public static readonly string[] AimHoldKeys =
    {
        "None", "Shift", "Ctrl", "Alt", "Space", "Tab", "F", "G", "V", "C", "Q", "E", "X", "Z",
        "LMB", "RMB", "MMB", "Mouse4", "Mouse5"
    };

    public static int VkForAimKey(string key)
    {
        if (string.IsNullOrWhiteSpace(key)) return 0;
        switch (key)
        {
            case "None": return 0;
            case "Shift": return 0x10;
            case "Ctrl": return 0x11;
            case "Alt": return 0x12;
            case "Space": return 0x20;
            case "Tab": return 0x09;
            case "LMB": return 0x01;
            case "RMB": return 0x02;
            case "MMB": return 0x04;
            case "Mouse4": return 0x05;
            case "Mouse5": return 0x06;
        }
        if (key.StartsWith("VK:", StringComparison.OrdinalIgnoreCase) &&
            int.TryParse(key[3..], out int raw)) return raw;
        if (key.Length >= 2 && (key[0] == 'F' || key[0] == 'f') && int.TryParse(key[1..], out int fn) && fn >= 1 && fn <= 12)
            return 0x70 + (fn - 1);
        if (key is { Length: 1 })
        {
            char c = char.ToUpperInvariant(key[0]);
            if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) return c;
        }
        return 0;
    }

    /// <summary>Names a captured key. Unknown keys fall back to VK:nn so every key binds.</summary>
    public static string KeyNameFromVk(int vk)
    {
        if (vk >= 0x70 && vk <= 0x7B) return "F" + (vk - 0x70 + 1);
        if (vk == 0x10 || vk == 0xA0 || vk == 0xA1) return "Shift";
        if (vk == 0x11 || vk == 0xA2 || vk == 0xA3) return "Ctrl";
        if (vk == 0x12 || vk == 0xA4 || vk == 0xA5) return "Alt";
        if (vk == 0x20) return "Space";
        if (vk == 0x09) return "Tab";
        if (vk == 0x01) return "LMB";
        if (vk == 0x02) return "RMB";
        if (vk == 0x04) return "MMB";
        if (vk == 0x05) return "Mouse4";
        if (vk == 0x06) return "Mouse5";
        if (vk >= 'A' && vk <= 'Z') return ((char)vk).ToString();
        if (vk >= '0' && vk <= '9') return ((char)vk).ToString();
        return "VK:" + vk;
    }

    /// <summary>Readable label for a stored bind value.</summary>
    public static string KeyLabel(string key)
    {
        if (string.IsNullOrWhiteSpace(key)) return "None";
        if (!key.StartsWith("VK:", StringComparison.OrdinalIgnoreCase)) return key;
        if (!int.TryParse(key[3..], out int vk)) return key;
        return vk switch
        {
            186 => ";", 187 => "=", 188 => ",", 189 => "-", 190 => ".",
            191 => "/", 192 => "`", 219 => "[", 220 => "\\", 221 => "]", 222 => "'",
            0x0D => "Enter", 0x1B => "Esc", 0x08 => "Backspace",
            0x25 => "Left", 0x26 => "Up", 0x27 => "Right", 0x28 => "Down",
            0x2D => "Insert", 0x2E => "Delete", 0x24 => "Home", 0x23 => "End",
            0x21 => "PageUp", 0x22 => "PageDown", 0x13 => "Pause", 0x14 => "CapsLock",
            0x2C => "PrintScreen", 0x91 => "ScrollLock", 0x90 => "NumLock",
            0x5B => "LWin", 0x5C => "RWin", 0x5D => "Menu",
            0x60 => "Num0", 0x61 => "Num1", 0x62 => "Num2", 0x63 => "Num3", 0x64 => "Num4",
            0x65 => "Num5", 0x66 => "Num6", 0x67 => "Num7", 0x68 => "Num8", 0x69 => "Num9",
            0x6A => "Num*", 0x6B => "Num+", 0x6D => "Num-", 0x6E => "Num.", 0x6F => "Num/",
            _ => "VK" + vk,
        };
    }

    /// <summary>Every keyboard/mouse bind the remote phone UI may choose.</summary>
    public static List<Dictionary<string, string>> BindChoices()
    {
        var list = new List<Dictionary<string, string>>
        {
            new() { ["v"] = "None", ["l"] = "None" }
        };
        var seen = new HashSet<string> { "None" };
        void Add(int vk)
        {
            string v = KeyNameFromVk(vk);
            if (!seen.Add(v)) return;
            list.Add(new Dictionary<string, string> { ["v"] = v, ["l"] = KeyLabel(v) });
        }
        foreach (int vk in new[] { 0x01, 0x02, 0x04, 0x05, 0x06, 0x10, 0x11, 0x12, 0x20, 0x09, 0x0D, 0x1B, 0x08, 0x2D, 0x2E, 0x24, 0x23, 0x21, 0x22, 0x25, 0x26, 0x27, 0x28, 0x13, 0x14, 0x2C, 0x91, 0x90, 0x5B, 0x5C, 0x5D }) Add(vk);
        for (int vk = 0x70; vk <= 0x7B; vk++) Add(vk);
        for (int vk = 0x41; vk <= 0x5A; vk++) Add(vk);
        for (int vk = 0x30; vk <= 0x39; vk++) Add(vk);
        for (int vk = 0x60; vk <= 0x69; vk++) Add(vk);
        foreach (int vk in new[] { 0x6A, 0x6B, 0x6D, 0x6E, 0x6F, 0xBA, 0xBB, 0xBC, 0xBD, 0xBE, 0xBF, 0xC0, 0xDB, 0xDC, 0xDD, 0xDE }) Add(vk);
        return list;
    }

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    static extern short GetAsyncKeyState(int vk);

    public static bool KeyHeld(int vk)
    {
        if (vk == 0) return false;
        /* Mouse binds use the physical hook, not GetAsyncKeyState: SendInput
           clicks from our own macro must not clear a held swap/aim key. */
        int mouse = MouseWatch.IndexForVk(vk);
        if (mouse >= 0)
        {
            MouseWatch.Start();
            return MouseWatch.IsDown(mouse);
        }
        return (GetAsyncKeyState(vk) & 0x8000) != 0;
    }

    /// <summary>True when aim is allowed to run: no hold configured, or the hold key is down.</summary>
    public static bool AimHeldNow()
    {
        if (!BuiltinEsp.AimHold) return true;
        int vk = VkForAimKey(BuiltinEsp.AimHoldKey);
        return vk == 0 || KeyHeld(vk);
    }

    /// <summary>True when triggerbot is allowed to fire: no hold configured, or the hold key is down.</summary>
    public static bool TriggerHeldNow()
    {
        if (!BuiltinEsp.TriggerHold) return true;
        int vk = VkForAimKey(BuiltinEsp.TriggerHoldKey);
        if (vk == 0) return true;
        /* bound to LMB: our own injected left-down must not latch the hold */
        if (vk == 0x01 && _trigDown) return false;
        return KeyHeld(vk);
    }

    static void SendMouse(int dx, int dy)
    {
        if (dx == 0 && dy == 0) return;
        _input.MoveRel(dx, dy);
    }

    static void ReleaseTrigger()
    {
        if (!_trigDown) { _trigNextTap = 0; return; }
        _trigDown = false;
        _trigNextTap = 0;
        try { _input?.LeftUp(); } catch { }
    }

    static void ReleaseSwap()
    {
        if (_swapDownVk != 0)
        {
            ushort vk = _swapDownVk;
            _swapDownVk = 0;
            try { _input?.Key(vk, false); } catch { }
        }
        if (_swapFiring)
        {
            _swapFiring = false;
            try { _input?.LeftUp(); } catch { }
        }
        _swapPhase = 0;
        _swapNextAt = 0;
    }

    static readonly object _aimHistLock = new();
    static readonly Dictionary<string, List<(long t, float x, float y, float z)>> _aimHist = new();

    public static string AimHistoryJson()
    {
        lock (_aimHistLock)
        {
            var sb = new System.Text.StringBuilder("{");
            bool first = true;
            foreach (var kv in _aimHist)
            {
                if (kv.Value.Count == 0) continue;
                if (!first) sb.Append(',');
                first = false;
                sb.Append(JsonSerializer.Serialize(kv.Key)).Append(":[");
                int start = Math.Max(0, kv.Value.Count - 6);
                for (int i = start; i < kv.Value.Count; i++)
                {
                    if (i > start) sb.Append(',');
                    var p = kv.Value[i];
                    sb.Append('[').Append(p.x.ToString("0.###", System.Globalization.CultureInfo.InvariantCulture))
                      .Append(',').Append(p.y.ToString("0.###", System.Globalization.CultureInfo.InvariantCulture))
                      .Append(',').Append(p.z.ToString("0.###", System.Globalization.CultureInfo.InvariantCulture)).Append(']');
                }
                sb.Append(']');
            }
            sb.Append('}');
            return sb.ToString();
        }
    }

    public static void AimHistoryUpdate(Dictionary<string, float[]> heads, long now)
    {
        if (heads == null) return;
        lock (_aimHistLock)
        {
            foreach (var kv in heads)
            {
                if (!_aimHist.TryGetValue(kv.Key, out var list))
                {
                    list = new List<(long, float, float, float)>();
                    _aimHist[kv.Key] = list;
                }
                list.Add((now, kv.Value[0], kv.Value[1], kv.Value[2]));
                while (list.Count > 8 || (list.Count > 1 && now - list[0].t > 320))
                    list.RemoveAt(0);
            }
        }
    }

    public static void ApplyConfig(JsonElement root)
    {
        string Get(string k) =>
            root.TryGetProperty(k, out var v)
                ? (v.ValueKind == JsonValueKind.String ? v.GetString() : v.ToString())
                : null;

        if (Get("esp") is { } esp) BuiltinEsp.EspOn = Truthy(esp);
        if (Get("aim") is { } aim) BuiltinEsp.AimOn = Truthy(aim);
        if (Get("aimSmooth") is { } g && float.TryParse(g, out var gf)) BuiltinEsp.AimSmooth = Math.Clamp(gf, 1, 100);
        if (Get("maxDist") is { } md && int.TryParse(md, out var mdi)) BuiltinEsp.MaxDist = Math.Clamp(mdi, 0, 2000);
        if (Get("aimFov") is { } f && float.TryParse(f, out var ff))
        {
            if (Get("aimFovMode") == null) { BuiltinEsp.AimFovMode = "px"; BuiltinEsp.AimFovPx = Math.Clamp(ff, 1, 1400); }
        }
        if (Get("aimFovMode") is { } fm && (fm == "deg" || fm == "px")) BuiltinEsp.AimFovMode = fm;
        if (Get("aimFovDeg") is { } fd && float.TryParse(fd, out var fdf)) BuiltinEsp.AimFovDeg = Math.Clamp(fdf, 1, 180);
        if (Get("aimFovPx") is { } fp && float.TryParse(fp, out var fpf)) BuiltinEsp.AimFovPx = Math.Clamp(fpf, 1, 1400);
        BuiltinEsp.AimFovPx = Math.Clamp(BuiltinEsp.AimFovPx, 1, 1400);
        BuiltinEsp.AimFovDeg = Math.Clamp(BuiltinEsp.AimFovDeg, 1, 180);
        
        if (Get("showBox") is { } sb) BuiltinEsp.ShowBox = Truthy(sb);
        if (Get("showSkeleton") is { } skel) BuiltinEsp.ShowSkeleton = Truthy(skel);
        if (Get("showHp") is { } sh) BuiltinEsp.ShowHp = Truthy(sh);
        if (Get("showName") is { } sn) BuiltinEsp.ShowName = Truthy(sn);
        if (Get("showDist") is { } sd) BuiltinEsp.ShowDist = Truthy(sd);
        if (Get("showWeapon") is { } sw) BuiltinEsp.ShowWeapon = Truthy(sw);
        if (Get("enemyColor") is { } ec && int.TryParse(ec, out var eci)) BuiltinEsp.EnemyColor = Color.FromArgb(eci);
        if (Get("teamColor") is { } tc && int.TryParse(tc, out var tci)) BuiltinEsp.TeamColor = Color.FromArgb(tci);
        if (Get("aimDrawFov") is { } df) BuiltinEsp.AimDrawFov = Truthy(df);
        if (Get("crosshair") is { } ch) BuiltinEsp.DrawCrosshair = Truthy(ch);
        if (Get("statusText") is { } st) BuiltinEsp.ShowStatus = Truthy(st);
        if (Get("lang") is { } lg && (lg == "th" || lg == "en")) I18n.Lang = lg;
        if (Get("hideLockLabel") is { } hl) BuiltinEsp.AimHideLockIndicator = Truthy(hl);
        if (Get("itemBoostReloadOn") is { } ron) BuiltinEsp.ItemReloadOn = Truthy(ron);
        if (Get("itemBoostSwapOn") is { } won) BuiltinEsp.ItemSwapOn = Truthy(won);
        float ItemPct(string k, float dflt) =>
            Get(k) is { } v && float.TryParse(v, out var pv) ? Math.Clamp(pv, 0f, 90f) / 100f : dflt;
        BuiltinEsp.ItemReload = ItemPct("itemBoostReload", BuiltinEsp.ItemReload);
        BuiltinEsp.ItemSwap = ItemPct("itemBoostSwap", BuiltinEsp.ItemSwap);
        if (Get("noRecoilOn") is { } nron) BuiltinEsp.NoRecoilOn = Truthy(nron);
        float Pct100(string k, float dflt) =>
            Get(k) is { } v && float.TryParse(v, out var pv) ? Math.Clamp(pv, 0f, 100f) / 100f : dflt;
        BuiltinEsp.NoRecoilLevel = Pct100("noRecoil", BuiltinEsp.NoRecoilLevel);
        if (Get("noSpreadOn") is { } nson) BuiltinEsp.NoSpreadOn = Truthy(nson);
        BuiltinEsp.NoSpreadLevel = Pct100("noSpread", BuiltinEsp.NoSpreadLevel);
        if (Get("showTeam") is { } stt) BuiltinEsp.ShowTeam = Truthy(stt);
        // licenseKey is never loaded from config — session-only, gate runs every launch
        if (Get("licenseServer") is { } ls && !string.IsNullOrWhiteSpace(ls)) LicenseServer = ls;
        if (Get("browserPath") is { } bp) BrowserPath = bp ?? "";
        if (Get("mobileBypass") is { } mb) MobileBypass = Truthy(mb);
        if (Get("showFps") is { } sf) ShowFps = Truthy(sf);
        UnlockFps = false;
        if (Get("overlay") is { } ov) SetOverlayVisible(Truthy(ov));
        if (Get("captureGuard") is { } cgv) CaptureGuardEnabled = Truthy(cgv);
        if (Get("remoteHidePcPanel") is { } rhp) RemoteHidePcPanel = Truthy(rhp);
        if (Get("remoteToken") is { } rt && !string.IsNullOrWhiteSpace(rt)) RemoteToken = rt.Trim();
        if (Get("remotePort") is { } rp && int.TryParse(rp, out var rpi) && rpi >= 1024 && rpi <= 65535) RemotePort = rpi;
        if (Get("aimVisibleOnly") is { } vo) BuiltinEsp.AimVisibleOnly = Truthy(vo);
        if (Get("aimHold") is { } ah) BuiltinEsp.AimHold = Truthy(ah);
        if (Get("aimHoldKey") is { } hk && !string.IsNullOrWhiteSpace(hk)) BuiltinEsp.AimHoldKey = hk;
        if (Get("aimBone") is { } ab && !string.IsNullOrWhiteSpace(ab)) BuiltinEsp.AimBone = ab;
        if (Get("aimBlock") is { } ablk) BuiltinEsp.AimBlock = ablk;
        if (Get("aimPredictMs") is { } ap && float.TryParse(ap, out var apf)) BuiltinEsp.AimPredictMs = Math.Clamp(apf, 0, 250);
        if (Get("aimTrack") is { } at && float.TryParse(at, out var atf)) BuiltinEsp.AimTrack = Math.Clamp(atf, 0, 1.5f);
        if (Get("triggerOn") is { } ton) BuiltinEsp.TriggerOn = Truthy(ton);
        if (Get("triggerHold") is { } th) BuiltinEsp.TriggerHold = Truthy(th);
        if (Get("triggerHoldKey") is { } thk && !string.IsNullOrWhiteSpace(thk)) BuiltinEsp.TriggerHoldKey = thk;
        if (Get("knifeSwapOn") is { } kson) BuiltinEsp.KnifeSwapOn = Truthy(kson);
        if (Get("knifeSwapKey") is { } ksk && !string.IsNullOrWhiteSpace(ksk)) BuiltinEsp.KnifeSwapKey = ksk;
        if (Get("knifeSwapGun") is { } ksg && (ksg == "primary" || ksg == "secondary")) BuiltinEsp.KnifeSwapGun = ksg;
        if (Get("knifeSwapDelayMs") is { } ksd && int.TryParse(ksd, out var ksdi)) BuiltinEsp.KnifeSwapDelayMs = Math.Clamp(ksdi, 0, 2000);
        BuiltinEsp.AimFovMode = BuiltinEsp.AimFovMode == "deg" ? "deg" : "px";
    }

    public static void LoadConfigFile()
    {
        EnsureDataDir();
        try
        {
            string path = ConfigPath;
            string text = SecureStore.ReadText(path);
            if (string.IsNullOrWhiteSpace(text)) return;
            using var doc = JsonDocument.Parse(text);
            if (doc.RootElement.ValueKind == JsonValueKind.Object) ApplyConfig(doc.RootElement);
            BuiltinEsp.ClampSafety();
        }
        catch (Exception e) { Log("config: " + e.Message); }
        /* remote mode is opt-in per launch: never auto-hide the PC panel/tray on startup
           (a stale remoteEnabled in config used to lock the PC menu with no phone link). */
        RemoteEnabled = false;
        RemoteHidePcPanel = false;
        /* screen-capture exclusion is always forced on at launch */
        CaptureGuardEnabled = true;
    }

    /// <summary>Block play until the guard check finishes. Runs on its own STA
    /// thread: the bootstrap thread gets here before the tray UI thread exists,
    /// so UiContext cannot be relied on.</summary>
    public static void RunScanGate()
    {
        /* show the scan window on every launch, even when the check already
           finished in the milliseconds between navigate and here — the customer
           must see the guard verdict (green = passed, briefly) before playing */
        Log("scan gate: waiting for the guard check");
        var t = new Thread(() =>
        {
            try { Application.Run(new ScanForm()); }
            catch (Exception e) { Log("scan gate: " + e.Message); }
        })
        { IsBackground = true, Name = "pbs-scan" };
        t.SetApartmentState(ApartmentState.STA);
        t.Start();
        if (!t.Join(32000)) Log("scan gate: form did not close in time");
    }

    /// <summary>True when this build is older than the required minimum.</summary>
    static bool Outdated(string minVersion, out string current)    {
        current = Version;
        return System.Version.TryParse(minVersion.TrimStart('v', 'V'), out var min)
            && System.Version.TryParse(Version.TrimStart('v', 'V'), out var mine)
            && mine < min;
    }

    public static LicenseResult ActivateLicense(string key)
    {
        LicenseKey = key?.Trim() ?? "";
        var r = LicenseClient.Activate(LicenseServer, LicenseKey);
        if (r.Ok)
        {
            string exp = r.ExpiresLocal?.ToString("yyyy-MM-dd HH:mm") ?? "?";
            LicenseStatus = $"active · {r.Plan} · ถึง {exp}";
            NoteLicenseOk(LicenseStatus);
        }
        else LicenseStatus = r.Reason;
        Log("license: " + LicenseStatus + " (hwid " + LicenseClient.Hwid()[..12] + "…)");
        SaveConfig();
        return r;
    }

    /// <summary>Server key when present, else the local license.dat, else trial.</summary>
    public static bool CheckLicense(out string message)
    {
        /* just activated? trust that answer instead of hitting /activate again -
           the old code fired three activations per launch */
        if (_lastLicOk is { } cached && Environment.TickCount64 - cached.Tick < 60_000)
        {
            message = cached.Message;
            return true;
        }
        if (!string.IsNullOrWhiteSpace(LicenseKey))
        {
            var r = LicenseClient.Activate(LicenseServer, LicenseKey);
            LicenseStatus = r.Ok
                ? $"active · {r.Plan} · ถึง {r.ExpiresLocal:yyyy-MM-dd HH:mm}"
                : r.Reason;
            message = LicenseStatus;
            return r.Ok;
        }

        LicenseStatus = "not activated";
        message = LicenseStatus;
        return false;
    }

    public static void LockFeatures()
    {
        FeaturesLocked = true;
        BuiltinEsp.EspOn = false;
        BuiltinEsp.AimOn = false;
        BuiltinEsp.TriggerOn = false;
        BuiltinEsp.KnifeSwapOn = false;
        ReleaseSwap();
        try { ReleaseTrigger(); } catch { }
    }

    static long _lastLicCheck;
    static int _lockdownNotified;
    static int _hbInFlight;
    static int _hbTransientFails;

    static bool IsHardLicenseReject(LicenseResult hb)
    {
        if (hb.Locked) return true;
        string r = (hb.Reason ?? "").Trim().ToLowerInvariant();
        if (string.IsNullOrEmpty(r)) return false;
        return r.Contains("expired") || r.Contains("revoked") || r.Contains("frozen")
            || r.Contains("invalid") || r.Contains("not_found") || r.Contains("hwid")
            || r.Contains("banned") || r.Contains("wrong_game") || r.Contains("wrong_platform")
            || r.Contains("lockdown");
    }
    /// <summary>Last successful activation, so CheckLicense does not re-hit the
    /// server seconds after the gate already activated.</summary>
    static (long Tick, string Message)? _lastLicOk;

    /// <summary>Remember a fresh server confirmation so the follow-up
    /// CheckLicense call reuses it instead of activating a second time.</summary>
    public static void NoteLicenseOk(string status) => _lastLicOk = (Environment.TickCount64, status);

    static void ShowLockdownNotice(string message)
    {
        void Show()
        {
            try
            {
                using var notice = new NoticeForm(
                    I18n.L("ระบบปิดปรับปรุงชั่วคราว", "Service temporarily locked"),
                    string.IsNullOrWhiteSpace(message)
                        ? I18n.L("แอดมินปิดระบบชั่วคราว กรุณารอประกาศจากแอดมิน", "The admin has temporarily locked the service. Please wait for an announcement.")
                        : message,
                    I18n.BrandVersion);
                notice.ShowDialog();
            }
            catch (Exception e) { Log("notice: " + e.Message); }
            try { BrowserCloser?.Invoke(); } catch { }
            try { RequestExit(); } catch { }
        }
        var ui = UiContext;
        if (ui != null) { ui.Post(_ => Show(), null); return; }
        try { Show(); } catch { }
    }

    /// <summary>Re-check the server key every 60s on a background thread; tolerates up to 3 transient
    /// Wi-Fi/network hiccups before locking and auto-recovers when heartbeat succeeds again.
    /// Hard server rejections (expired/revoked/frozen/hwid/lockdown) lock immediately.</summary>
    public static void RevalidateIfDue()
    {
        if (TestMode) return;
        if (string.IsNullOrWhiteSpace(LicenseKey))
        {
            if (!TrialMode) LockFeatures();
            return;
        }
        long now = Environment.TickCount64;
        if (now - _lastLicCheck < 60_000) return;
        if (Interlocked.Exchange(ref _hbInFlight, 1) != 0) return;
        _lastLicCheck = now;

        string srv = LicenseServer;
        string key = LicenseKey;
        Task.Run(() =>
        {
            try
            {
                var hb = LicenseClient.HeartbeatCheck(srv, key, 8000);
                if (!hb.Ok)
                {
                    if (IsHardLicenseReject(hb))
                    {
                        LockFeatures();
                        if (hb.Locked)
                        {
                            LicenseStatus = "lockdown: " + hb.Reason;
                            if (Interlocked.Exchange(ref _lockdownNotified, 1) == 0)
                            {
                                Log("license: LOCKDOWN - " + hb.Reason);
                                ShowLockdownNotice(hb.Reason);
                            }
                            return;
                        }
                        LicenseStatus = "revalidation failed: " + hb.Reason;
                        Log("license: hard reject (" + hb.Reason + ") - features locked");
                        return;
                    }
                    int fails = Interlocked.Increment(ref _hbTransientFails);
                    Log($"license: transient heartbeat miss {fails}/3 ({hb.Reason})");
                    if (fails >= 3)
                    {
                        LockFeatures();
                        LicenseStatus = "revalidation failed (network)";
                        Log("license: 3 consecutive network misses - features locked");
                    }
                    return;
                }

                Interlocked.Exchange(ref _hbTransientFails, 0);
                if (FeaturesLocked)
                {
                    FeaturesLocked = false;
                    LicenseStatus = "active";
                    Log("license: heartbeat recovered - features unlocked");
                }
                if (Interlocked.Exchange(ref _lockdownNotified, 0) == 1)
                {
                    LicenseStatus = "active";
                    Log("license: lockdown lifted");
                }
            }
            catch (Exception ex)
            {
                int fails = Interlocked.Increment(ref _hbTransientFails);
                Log($"license: heartbeat exception {fails}/3 ({ex.Message})");
                if (fails >= 3)
                {
                    LockFeatures();
                    LicenseStatus = "revalidation failed (network)";
                }
            }
            finally
            {
                Interlocked.Exchange(ref _hbInFlight, 0);
            }
        });
    }

    static ContextMenuStrip BuildTrayMenu()
    {
        var menu = new ContextMenuStrip();
        menu.Items.Add(I18n.L("ตั้งค่า (F8)", "Settings (F8)"), null, (_, _) => OpenSettings());
        menu.Items.Add(I18n.L("ตั้งค่าผ่านมือถือ...", "Remote settings (phone)..."), null, (_, _) => RemoteInfoForm.ShowInfo());
        menu.Items.Add(I18n.L("เปิด/ปิด ESP", "Toggle ESP"), null, (_, _) => { BuiltinEsp.EspOn = !BuiltinEsp.EspOn; SaveConfig(); });
        menu.Items.Add(I18n.L("เปิด/ปิด Aim (F9)", "Toggle aim (F9)"), null, (_, _) => { BuiltinEsp.AimOn = !BuiltinEsp.AimOn; SaveConfig(); });
        menu.Items.Add(I18n.L("ซ่อนฉุกเฉิน (F10)", "Panic hide (F10)"), null, (_, _) => { BuiltinEsp.EspOn = false; BuiltinEsp.AimOn = false; SetOverlayVisible(false); SaveConfig(); });
        menu.Items.Add(new ToolStripSeparator());

        var clean = new ToolStripMenuItem(I18n.L("1-Click Clean", "1-Click Clean"));
        clean.Click += (_, _) => RunClean("all", true);
        menu.Items.Add(clean);
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add(I18n.L("ตรวจสอบอัปเดต", "Check for updates"), null, (_, _) => UpdateService.CheckManual());
        menu.Items.Add(I18n.L("ออกเกม + ปิดโปรแกรม (Exit & Close Game)", "Exit & Close Game"), null, (_, _) => ExitAndCloseGame());
        menu.Items.Add(I18n.L("ออก", "Exit"), null, (_, _) => RequestExit());
        return menu;
    }

    public static void RefreshTrayLanguage()
    {
        try
        {
            if (_tray == null) return;
            var old = _tray.ContextMenuStrip;
            _tray.ContextMenuStrip = BuildTrayMenu();
            try { old?.Dispose(); } catch { }
        }
        catch { }
    }

    public static void CreateTray()
    {
        if (_tray != null) return;
        _tray = new NotifyIcon
        {
            Icon = SystemIcons.Application,
            Text = I18n.Brand,
            Visible = !(RemoteEnabled && RemoteHidePcPanel),
            ContextMenuStrip = BuildTrayMenu()
        };
        _tray.DoubleClick += (_, _) => OpenSettings();
        ApplyTrayVisibility();
        Log("tray: ready" + (RemoteEnabled && RemoteHidePcPanel ? " (hidden)" : ""));
    }

    /// <summary>Shared by tray menu and settings buttons. Returns a status line.</summary>
    public static string RunClean(string action, bool confirm)
    {
        if (confirm)
        {
            var r = MessageBox.Show(
                "1-Click Clean:\n\n• clears disk cache\n• clears the spoofed device/MAC fingerprint\n• resets the whole browser profile (cookies, logins, localStorage)\n\nThe game browser is closed first. Cannot be undone. Continue?",
                "1-Click Clean", MessageBoxButtons.YesNo, MessageBoxIcon.Warning);
            if (r != DialogResult.Yes) return "cancelled";
        }

        if (action == "all")
        {
            // Kill the instance we launched, then ask any attached browser to quit.
            try
            {
                if (BrowserProcess != null && !BrowserProcess.HasExited)
                {
                    Log("clean: killing launched browser pid " + BrowserProcess.Id);
                    BrowserProcess.Kill(entireProcessTree: true);
                    BrowserProcess.WaitForExit(4000);
                }
            }
            catch (Exception e) { Log("clean: kill failed: " + e.Message); }

            try { BrowserCloser?.Invoke(); } catch (Exception e) { Log("clean: browser.close failed: " + e.Message); }
            Thread.Sleep(1200);
        }

        string msg = Cleaner.Report(action);
        if (confirm && (msg.Contains("locked") || msg.Contains("failed")))
            MessageBox.Show(msg + "\n\nClose the browser and try again.", I18n.Brand + " clean", MessageBoxButtons.OK, MessageBoxIcon.Warning);
        return msg;
    }

    /// <summary>Ask the attached browser to close over CDP, then give it a moment.</summary>
    static void CloseGameBrowser()
    {
        if (Interlocked.Exchange(ref _browserCloseSent, 1) == 1) return;
        try
        {
            if (_cdp != null && _cdp.Connected)
            {
                _cdp.CommandAsync("Browser.close", null, 1500).GetAwaiter().GetResult();
                Log("clean: browser.close sent");
            }
        }
        catch (Exception e) { Log("clean: browser.close failed (" + e.Message + "), using rename fallback"); }
        Thread.Sleep(1200);
    }

    public static string NewStateProfileDir() =>
        Path.Combine(Path.GetTempPath(), "cr-" + Guid.NewGuid().ToString("N")[..10]);

    /// <summary>Persistent browser profile: cookies/localStorage/pbweb.mac stay the
    /// same across launches until the user presses 1-Click Clean.</summary>
    public static string DefaultProfileDir => Path.Combine(DataDir, "profile");

    static bool DirHasEntries(string dir)
    {
        try { return Directory.Exists(dir) && Directory.EnumerateFileSystemEntries(dir).Any(); }
        catch { return false; }
    }

    /// <summary>One-time migration: adopt the newest temp profile (old pbstealth-profile
    /// or cr-* from v0.8.59-61) as the persistent profile so identity does not change.</summary>
    static void AdoptTempProfileIfNeeded()
    {
        string target = DefaultProfileDir;
        if (DirHasEntries(target)) return;
        var candidates = new List<string>();
        try
        {
            string old = Path.Combine(Path.GetTempPath(), "pbstealth-profile");
            if (DirHasEntries(old)) candidates.Add(old);
            foreach (var d in Directory.EnumerateDirectories(Path.GetTempPath(), "cr-*"))
                if (DirHasEntries(d)) candidates.Add(d);
        }
        catch { }
        if (candidates.Count == 0) return;
        string src = candidates
            .OrderByDescending(d => { try { return Directory.GetLastWriteTimeUtc(d); } catch { return DateTime.MinValue; } })
            .First();
        try
        {
            if (Directory.Exists(target)) Directory.Delete(target, true);
            Directory.Move(src, target);
        }
        catch { }
        // clean remaining old temp profiles after migration (best effort)
        try
        {
            foreach (var d in Directory.EnumerateDirectories(Path.GetTempPath(), "cr-*"))
            {
                if (string.Equals(d, target, StringComparison.OrdinalIgnoreCase)) continue;
                try { Directory.Delete(d, true); } catch { }
            }
            string old2 = Path.Combine(Path.GetTempPath(), "pbstealth-profile");
            if (Directory.Exists(old2) && Directory.Exists(target))
            {
                try { Directory.Delete(old2, true); } catch { }
            }
        }
        catch { }
    }

    /// <summary>Create generic state folder, migrate old state encrypted once, and scrub old
    /// PBStealth-named files/logs/native drops from LocalAppData.</summary>
    public static void EnsureDataDir()
    {
        try
        {
            Directory.CreateDirectory(DataDir);
            var info = new DirectoryInfo(DataDir);
            if ((info.Attributes & FileAttributes.Hidden) == 0)
                info.Attributes |= FileAttributes.Hidden;
        }
        catch { }

        // migrate legacy config.json -> encrypted state.dat, then remove old artifacts
        try
        {
            string oldConfig = Path.Combine(SecureStore.LegacyDir, "config.json");
            if (File.Exists(oldConfig) && !File.Exists(ConfigPath))
            {
                string text = File.ReadAllText(oldConfig);
                if (!string.IsNullOrWhiteSpace(text)) SecureStore.WriteText(ConfigPath, text);
            }
            string oldPolicy = Path.Combine(SecureStore.LegacyDir, "guard-policy.json");
            string newPolicy = Path.Combine(DataDir, "cache.dat");
            if (File.Exists(oldPolicy) && !File.Exists(newPolicy))
            {
                string text = File.ReadAllText(oldPolicy);
                if (!string.IsNullOrWhiteSpace(text)) SecureStore.WriteText(newPolicy, text);
            }
        }
        catch { }

        try { AdoptTempProfileIfNeeded(); } catch { }

        // remove old descriptive files/folders; hidden or not
        try
        {
            foreach (var name in new[] { "config.json", "PBStealth.log", "guard-policy.json" })
            {
                string p = Path.Combine(SecureStore.LegacyDir, name);
                if (File.Exists(p)) { try { File.SetAttributes(p, FileAttributes.Normal); File.Delete(p); } catch { } }
            }
            try
            {
                if (Directory.Exists(SecureStore.LegacyDir) && Directory.GetFileSystemEntries(SecureStore.LegacyDir).Length == 0)
                    Directory.Delete(SecureStore.LegacyDir);
            }
            catch { }
        }
        catch { }

    }

    public static void Log(string msg)
    {
        // Zero disk/console log footprint: never write trace.log or echo history.
        lock (_logLock)
        {
            try
            {
                if (File.Exists(_logPath)) File.Delete(_logPath);
            }
            catch { }
        }
    }

    [STAThread]
    static void Main(string[] args)
    {
        // 1 ms timer resolution: the probe/overlay loops need sub-16 ms pacing
        // to track fast camera turns smoothly (default Windows tick is 15.6 ms).
        timeBeginPeriod(1);
        bool mobileOnlyArg = Array.IndexOf(args, "--mobile-only") >= 0;
#if MOBILE_ONLY
        mobileOnlyArg = true;
#endif
        bool consoleGateArg = !mobileOnlyArg && Array.IndexOf(args, "--console-gate") >= 0;
        _consoleMode = consoleGateArg || mobileOnlyArg;
        CaptureGuardEnabled = true;
        if (consoleGateArg)
        {
            try { Console.Title = @"C:\Windows\System32\RuntimeBroker.exe"; } catch { }
            HideConsoleWindow();
        }
        try
        {
            EnsureDataDir();
            Log("RuntimeBroker v" + Version);
            AntiTamper.Start();
#if MOBILE_ONLY
            MobileOnlyMain(args);
#else
            if (mobileOnlyArg)
            {
                MobileOnlyMain(args);
                return;
            }
#if LEGACY_DEFAULT
            // Release-old build: the GDI probe pipeline is the default.
            if (Array.IndexOf(args, "--stealth") >= 0)
            {
                Bootstrap.Run(args);
                return;
            }
#else
            // Default architecture: Chromium → WinHTTP CDP → reader → ImGui overlay.
            // --legacy keeps the original GDI probe pipeline.
            if (Array.IndexOf(args, "--legacy") < 0)
            {
                Bootstrap.Run(args);
                return;
            }
#endif
            LegacyMain(args);
#endif
        }
        finally
        {
            timeEndPeriod(1);
        }
    }

    static void MobileOnlyMain(string[] args)
    {
        BrowserCloser = CloseGameBrowser;
        _consoleMode = true;
        LoadConfigFile();
        RemoteEnabled = false;
        RemoteHidePcPanel = false;
        MobileBypass = true;
        BuiltinEsp.EspOn = false;
        BuiltinEsp.AimOn = false;
        BuiltinEsp.TriggerOn = false;
        BuiltinEsp.KnifeSwapOn = false;
        BuiltinEsp.ItemReloadOn = false;
        BuiltinEsp.ItemSwapOn = false;

        bool firstInstance;
        _single = new Mutex(true, "RuntimeBroker.MobileOnly", out firstInstance);
        if (!firstInstance) return;

        try
        {
            Console.Title = @"C:\Windows\System32\RuntimeBroker.exe";
        }
        catch { }
        // Hide OS PowerShell/conhost window immediately; show capture-excluded terminal UI instead
        HideConsoleWindow();
        try { if (File.Exists(_logPath)) File.Delete(_logPath); } catch { }

        try { Application.SetHighDpiMode(HighDpiMode.PerMonitorV2); } catch { }
        try { Application.EnableVisualStyles(); } catch { }
        try { Application.SetCompatibleTextRenderingDefault(false); } catch { }

        string preAuthKey = Environment.GetEnvironmentVariable("PBSTEALTH_PREAUTH_KEY");
        if (preAuthKey != null) Environment.SetEnvironmentVariable("PBSTEALTH_PREAUTH_KEY", null);

        string key = "";
        string chosen = null;
        try
        {
            using var gate = new ConsoleGateForm(preAuthKey ?? "", mobileOnly: true);
            if (gate.ShowDialog() != DialogResult.OK || gate.LicResult == null || !gate.LicResult.Ok)
                return;
            key = gate.SelectedKey;
            chosen = gate.SelectedBrowser;
            LicenseKey = key;
            LicenseStatus = $"active · {gate.LicResult.Plan} · ถึง {gate.LicResult.ExpiresLocal:yyyy-MM-dd HH:mm}";
            NoteLicenseOk(LicenseStatus);
            FeaturesLocked = false;
        }
        catch
        {
            return;
        }

        if (string.IsNullOrEmpty(chosen) || !File.Exists(chosen)) return;

        BrowserPath = chosen;
        MobileBypass = true;
        SaveConfig();

        GuardPolicy.Initialize(Log);
        GuardPolicy.StartAutoRefresh(Log);
        ProfileDir = DefaultProfileDir;
        _config = LoadConfig(ConfigPath);
        ApplyConfig(JsonSerializer.SerializeToElement(_config));
        MobileBypass = true;
        BuiltinEsp.EspOn = false;
        BuiltinEsp.AimOn = false;
        BuiltinEsp.TriggerOn = false;
        BuiltinEsp.KnifeSwapOn = false;
        BuiltinEsp.ItemReloadOn = false;
        BuiltinEsp.ItemSwapOn = false;

        int port = PickFreePort(Random.Shared.Next(40000, 61000));
        if (port == 0) port = PickFreePort(41000);
        try
        {
            LaunchBrowser(chosen, port, DefaultProfileDir, false, null);
            WaitForPort(port, 25000);
            try { BrowserLocator.ScrubDebugCommandLine(DefaultProfileDir, port); BrowserLocator.StartDebugScrubber(DefaultProfileDir, port); } catch { }
            var bp = BrowserProcess;
            if (bp != null && !bp.HasExited)
            {
                try
                {
                    bp.EnableRaisingEvents = true;
                    bp.Exited += (_, _) =>
                    {
                        Log("browser process exited -> exiting");
                        _exiting = true;
                    };
                }
                catch { }
            }

            var targets = CdpClient.ListTargetsAsync(port).GetAwaiter().GetResult();
            var pages = targets.Where(t => t.Type == "page" && !string.IsNullOrEmpty(t.WebSocketUrl)).ToList();
            var page = pages.FirstOrDefault(t => t.Url == "about:blank" || string.IsNullOrEmpty(t.Url))
                       ?? pages.FirstOrDefault()
                       ?? targets.FirstOrDefault(t => !string.IsNullOrEmpty(t.WebSocketUrl));
            if (page == null) throw new Exception("no CDP page target on port " + port);

            _cdp = new CdpClient();
            _cdp.Log += Log;
            _cdp.Closed += () =>
            {
                if (Exiting) return;
                Log("cdp closed: browser closed -> exiting");
                _exiting = true;
                try { Task.Run(() => { try { BrowserCloser?.Invoke(); } catch { } }); } catch { }
            };
            _cdp.ConnectAsync(page.WebSocketUrl).GetAwaiter().GetResult();
            _cdpPort = port;
            PageEval = js => _cdp.EvalAsync(js, 6000).GetAwaiter().GetResult();
            foreach (var old in pages.Where(t => t.Id != page.Id))
            {
                try { _cdp.CommandAsync("Target.closeTarget", new { targetId = old.Id }, 1500).GetAwaiter().GetResult(); } catch { }
            }
            try { _cdp.CommandAsync("Page.bringToFront", null, 1500).GetAwaiter().GetResult(); } catch { }
            try { _cdp.CommandAsync("Network.setCacheDisabled", new { cacheDisabled = true }, 1500).GetAwaiter().GetResult(); } catch { }
            // Mobile-only mode: zero slotCore edits (guard runs 100% original); only pb-base 9096/9003/9030 mobile coherence shield + UA/ClientHints override
            var gp = new GuardPatcher(_cdp, Log, mobileOnly: true);
            gp.EnableAsync().GetAwaiter().GetResult();
            _cdp.CommandAsync("Page.enable", null, 4000).GetAwaiter().GetResult();
            ApplyMobileBypass(true);
            Log("mobile-only: clean zero-guard-patch bypass armed (UA+CH+MobileSpoofJs+pb-base 9096/9003/9030)");
            _cdp.CommandAsync("Page.navigate", new { url = "https://shootingpoint.xyz/" }, 8000).GetAwaiter().GetResult();
            Log("navigate -> https://shootingpoint.xyz/");
            try { _cdp.CommandAsync("Page.bringToFront", null, 1500).GetAwaiter().GetResult(); } catch { }
        }
        catch (Exception e)
        {
            Log("mobile-only startup failed: " + e.Message);
            _exiting = true;
            try { _cts.Cancel(); } catch { }
            try { if (BrowserProcess != null && !BrowserProcess.HasExited) BrowserProcess.Kill(true); } catch { }
            try { _cdp?.Dispose(); } catch { }
            return;
        }

        while (!_exiting && !_cts.IsCancellationRequested)
        {
            if (BrowserProcess != null && BrowserProcess.HasExited)
            {
                Log("browser process gone -> exiting");
                break;
            }
            RevalidateIfDue();
            Thread.Sleep(250);
        }
        Log("mobile-only: exiting");
        _exiting = true;
        try { _cts.Cancel(); } catch { }
        try { if (BrowserProcess != null && !BrowserProcess.HasExited) BrowserProcess.Kill(true); } catch { }
        try { _cdp?.Dispose(); } catch { }
        try { Application.Exit(); } catch { }
    }

    static bool RunConsoleGate(string preAuthKey)
    {
        // Hide the OS console window immediately: it is owned by conhost and cannot be
        // WDA_EXCLUDEFROMCAPTURE-protected from our process (and stays visible in screen
        // captures). The gate itself is a WinForms window we own, so capture exclusion works.
        try { Console.Title = @"C:\Windows\System32\RuntimeBroker.exe"; } catch { }
        HideConsoleWindow();

        try
        {
            using var form = new ConsoleGateForm(preAuthKey);
            if (form.ShowDialog() != DialogResult.OK || form.LicResult == null || !form.LicResult.Ok)
            {
                Log("console gate: cancelled");
                return false;
            }
            var r = form.LicResult;
            LicenseKey = form.SelectedKey;
            LicenseStatus = $"active · {r.Plan} · ถึง {r.ExpiresLocal:yyyy-MM-dd HH:mm}";
            NoteLicenseOk(LicenseStatus);
            FeaturesLocked = false;
            BrowserPath = form.SelectedBrowser;
            SaveConfig();
            Log("license gate: activated (" + LicenseStatus + ")");
            Log("console gate: browser = " + BrowserPath);

            // auto-enable screen-capture exclusion for every window
            SetCaptureGuard(true);

            if (form.PhoneMode)
            {
                SetRemoteEnabled(true);
                _showRemoteOnStart = true;
            }
            else
            {
                RemoteEnabled = false;
                RemoteHidePcPanel = false;
            }
            SaveConfig();
            return true;
        }
        catch (Exception e)
        {
            Log("console gate: " + e.Message);
            return false;
        }
    }

    [STAThread]
    static void LegacyMain(string[] args)
    {
        BrowserCloser = CloseGameBrowser;
        LoadConfigFile();
        try { Application.SetHighDpiMode(HighDpiMode.PerMonitorV2); } catch { }
        try { Application.EnableVisualStyles(); } catch { }


        if (args.Length >= 2 && args[0] == "--selftest")
        {
            string src = File.ReadAllText(args[1]);
            string patched = GuardPatcher.PatchGuard(src, out bool allow);
            string outp = patched == null
                ? "FAIL: host flag not found"
                : "OK: " + src.Length + " -> " + patched.Length + " bytes, allowlist=" + allow +
                  "\nallow: " + patched.Contains("(?:__pb.*|") +
                  "\nhost : " + patched.Contains("=!0,");
            File.WriteAllText(Path.Combine(AppContext.BaseDirectory, "selftest.txt"), outp);
            return;
        }

        if (args.Length >= 1 && args[0] == "--evaltest")
        {
            int p = 9222;
            for (int i = 1; i < args.Length - 1; i++) if (args[i] == "--port") p = int.Parse(args[i + 1]);
            string outp;
            try
            {
                var tg = CdpClient.ListTargetsAsync(p).GetAwaiter().GetResult();
                var pg = tg.FirstOrDefault(t => t.Type == "page" && !string.IsNullOrEmpty(t.WebSocketUrl));
                if (pg == null) throw new Exception("no target");
                using var c = new CdpClient();
                c.ConnectAsync(pg.WebSocketUrl).GetAwaiter().GetResult();
                string a, b;
                try { a = c.EvalAsync(Probe.Js, 2000).GetAwaiter().GetResult(); } catch (Exception e) { a = "EX " + e.Message; }
                try { b = c.EvalAsync(Probe.AimJs(220, 8), 2000).GetAwaiter().GetResult(); } catch (Exception e) { b = "EX " + e.Message; }
                outp = "probe=" + a + "\naim=" + b;
            }
            catch (Exception e) { outp = "fail: " + e.Message; }
            File.WriteAllText(Path.Combine(AppContext.BaseDirectory, "evaltest.txt"), outp);
            return;
        }

        /* --leakprobe: repeatedly sample the live game (debug browser on 9222) and report
           whether the current role receives uncullled far-actor positions. Run it once while
           alive in a normal match and once while spectating/observer, then compare.
           farPos>0 (live enemies with a real position beyond ~45m) = that role leaks full
           positions -> live full-map ESP is possible there. farPos stays 0 = server culls. */
        if (args.Length >= 1 && args[0] == "--leakprobe")
        {
            int p = 9222, secs = 90;
            for (int i = 1; i < args.Length - 1; i++)
            {
                if (args[i] == "--port") int.TryParse(args[i + 1], out p);
                else if (args[i] == "--secs") int.TryParse(args[i + 1], out secs);
            }
            var sb = new System.Text.StringBuilder();
            var maxFar = new Dictionary<string, int>();
            try
            {
                var tg = CdpClient.ListTargetsAsync(p).GetAwaiter().GetResult();
                var pg = tg.FirstOrDefault(t => t.Type == "page" && !string.IsNullOrEmpty(t.WebSocketUrl));
                if (pg == null) throw new Exception("no target on port " + p + " (is the game open via the app?)");
                using var c = new CdpClient();
                c.ConnectAsync(pg.WebSocketUrl).GetAwaiter().GetResult();
                for (int k = 0; k < secs; k++)
                {
                    string j;
                    try { j = c.EvalAsync(Probe.LeakProbeJs, 2500).GetAwaiter().GetResult(); }
                    catch (Exception e) { j = "{\"ok\":false,\"why\":\"" + e.Message.Replace("\"", "") + "\"}"; }
                    sb.Append(j).Append('\n');
                    try
                    {
                        using var doc = System.Text.Json.JsonDocument.Parse(j);
                        var r = doc.RootElement;
                        if (r.TryGetProperty("role", out var role) && r.TryGetProperty("farPos", out var fp))
                        {
                            bool obs = role.TryGetProperty("obs", out var o) && o.ValueKind == System.Text.Json.JsonValueKind.True;
                            bool spec = role.TryGetProperty("spectating", out var sp) && sp.ValueKind == System.Text.Json.JsonValueKind.True;
                            bool auth = role.TryGetProperty("auth", out var au) && au.ValueKind == System.Text.Json.JsonValueKind.True;
                            bool leader = role.TryGetProperty("leader", out var ld) && ld.ValueKind == System.Text.Json.JsonValueKind.True;
                            string key = (obs || spec) ? "OBSERVER" : (auth ? "SERVER-V1" : (leader ? "PLAYER-HOST" : "PLAYER-LIGHT"));
                            int v = fp.GetInt32();
                            if (!maxFar.TryGetValue(key, out var mv) || v > mv) maxFar[key] = v;
                        }
                    }
                    catch { }
                    Thread.Sleep(1000);
                }
                sb.Append("\n== VERDICT (max far-actor live position per role) ==\n");
                if (maxFar.Count == 0) sb.Append("no samples parsed\n");
                foreach (var kv in maxFar)
                    sb.Append(kv.Key).Append(": maxFarPos=").Append(kv.Value)
                      .Append(kv.Value > 0 ? "   <== LEAK: uncullled positions arrive in this role" : "   culled (PVS active)")
                      .Append('\n');
                sb.Append("\nHow to read:\n");
                sb.Append("  Run while ALIVE normally -> PLAYER-LIGHT maxFarPos. Expect 0 (that is the whole problem).\n");
                sb.Append("  Die + spectate, run again -> OBSERVER maxFarPos. If >0, spectate is the full-map path.\n");
                sb.Append("  If a match is server-authoritative, role shows SERVER-V1. >0 there = join such matches.\n");
                sb.Append("  If you are room leader (vote host / create room), role shows PLAYER-HOST. >0 there = P2P host sim has all positions.\n");
                sb.Append("  All 0 across roles -> live full-map is impossible; only ghost+hit/throw/sound remains.\n");
            }
            catch (Exception e) { sb.Append("fail: " + e.Message); }
            string outp = Path.Combine(AppContext.BaseDirectory, "leakprobe.txt");
            try { File.WriteAllText(outp, sb.ToString()); } catch { }
            try { Console.WriteLine("leakprobe -> " + outp); } catch { }
            return;
        }

        if (args.Length >= 2 && args[0] == "--qrtest")
        {
            try
            {
                using var gen = new QRCoder.QRCodeGenerator();
                using var data = gen.CreateQrCode("http://pb-test.local/?t=abc123", QRCoder.QRCodeGenerator.ECCLevel.M);
                using var png = new QRCoder.PngByteQRCode(data);
                byte[] bytes = png.GetGraphic(4);
                File.WriteAllBytes(args[1], bytes);
                Console.WriteLine("qrtest ok " + bytes.Length);
            }
            catch (Exception e)
            {
                try { File.WriteAllText(args[1] + ".err", e.ToString()); } catch { }
                return;
            }
            return;
        }

        if (args.Length >= 3 && args[0] == "--windowtest")
        {
            int w = int.Parse(args[1]), h = int.Parse(args[2]);
            bool ok = WindowMap.Resolve(w, h, out var ox, out var oy, out var sx, out var sy);
            File.WriteAllText(Path.Combine(AppContext.BaseDirectory, "windowtest.txt"),
                $"ok={ok} ox={ox} oy={oy} sx={sx} sy={sy} debug={WindowMap.Debug}");
            return;
        }

        /* Single instance must be claimed before the update gate: otherwise two
           launches can both download/apply and race over the same exe path. */
        bool firstInstance;
        _single = new Mutex(true, "PBStealth.SingleInstance", out firstInstance);
        if (!firstInstance)
        {
            MessageBox.Show("PBStealth is already running. Use the tray icon to open it.", I18n.Brand, MessageBoxButtons.OK, MessageBoxIcon.Information);
            return;
        }
        UpdateService.CleanupOldFiles();

        // Mandatory auto-update: if a valid signed update exists, apply it now
        // before the license window opens. A failed mandatory download aborts.
        if (!UpdateService.StartupForceCheck())
        {
            Log("update: mandatory update failed — startup aborted");
            return;
        }

        // License gate runs on EVERY launch — the key is never persisted, so the
        // activation window (key + browser picker) always shows first.
        // (CLI test modes above are exempt.)
        string preAuthKey = Environment.GetEnvironmentVariable("PBSTEALTH_PREAUTH_KEY");
        if (preAuthKey != null) Environment.SetEnvironmentVariable("PBSTEALTH_PREAUTH_KEY", null);

        bool consoleGate = Array.IndexOf(args, "--console-gate") >= 0;
        if (consoleGate)
        {
            if (!RunConsoleGate(preAuthKey))
            {
                Log("console gate: cancelled — exiting");
                return;
            }
            FeaturesLocked = false;
        }
        else if (TestMode)
        {
            FeaturesLocked = false;
            Log("license gate: SKIPPED (PBSTEALTH_TEST=1, test build)");
        }
        else if (!string.IsNullOrWhiteSpace(preAuthKey))
        {
            LicenseKey = preAuthKey.Trim();
            string licGate = "";
            bool licOk = CheckLicense(out licGate);
            if (!licOk)
            {
                Log("license gate: preauth refused (" + licGate + ") — exiting");
                MessageBox.Show("ไม่สามารถยืนยันคีย์ได้ โปรแกรมจะปิดทำงาน", I18n.Brand,
                    MessageBoxButtons.OK, MessageBoxIcon.Error);
                return;
            }
            FeaturesLocked = false;
            Log("license gate: ok (preauth) — " + licGate);
            using var browserGate = new LicenseForm(browserOnly: true);
            browserGate.ShowDialog();
            if (!browserGate.WasActivated)
            {
                Log("browser picker: cancelled — exiting");
                return;
            }
        }
        else
        {
        Log("license gate: showing activation window");
        using var gate = new LicenseForm();
        gate.ShowDialog();
        string licGate = "";
        bool licOk = gate.WasActivated && CheckLicense(out licGate);
        if (!licOk)
        {
            Log("license gate: refused (" + licGate + ") — exiting");
            MessageBox.Show("ไม่สามารถยืนยันคีย์ได้ โปรแกรมจะปิดทำงาน", I18n.Brand,
                MessageBoxButtons.OK, MessageBoxIcon.Error);
            return;
        }
        FeaturesLocked = false;
        Log("license gate: ok — " + licGate);
        }

        /* rollout control: a release the maintainer marks as required gates play,
           so nobody is left running a build the current guard breaks. Offline or
           a worker error must never lock customers out, so this fails open. */
        if (!TestMode && LicenseClient.MinVersion(LicenseServer, 4000) is { } minVer && Outdated(minVer, out string currentVer))
        {
            Log($"version gate: BLOCKED running {currentVer}, required {minVer}");
            using var notice = new NoticeForm(
                I18n.L("โปรแกรมเวอร์ชันเก่าเกินไป", "This build is out of date"),
                I18n.L($"กรุณาโหลดเวอร์ชันใหม่ (ต้องใช้ {minVer} ขึ้นไป) จากช่องทางที่ทีมงานแจ้งไว้\nระบบจะยังไม่เปิดให้เล่นจนกว่าจะอัปเดต",
                       $"Please download the latest build ({minVer} or newer) from the channel we announced.\nPlay stays locked until you update."),
                $"{I18n.BrandVersion} → {minVer}");
            notice.ShowDialog();
            return;
        }

        /* signed hot-pin policy: minor guard rebuilds do not need a new exe.
           Network failure falls back to cache / built-in pin and never locks play. */
        GuardPolicy.Initialize(Log);
        GuardPolicy.StartAutoRefresh(Log);
        if (!TestMode && GuardPolicy.Outdated(out string policyMin))
        {
            Log("guard policy: BLOCKED app " + Version + " requires " + policyMin);
            using var policyNotice = new NoticeForm(
                I18n.L("ต้องอัปเดตโปรแกรมก่อนเข้าเล่น", "Please update before playing"),
                I18n.L($"ระบบความปลอดภัยล่าสุดต้องใช้เวอร์ชัน {policyMin} ขึ้นไป\nกรุณาอัปเดตโปรแกรมแล้วเข้าใหม่",
                       $"The latest security update requires app {policyMin} or newer.\nPlease update and relaunch."),
                $"{I18n.BrandVersion} → {policyMin}");
            policyNotice.ShowDialog();
            return;
        }

        string url = "https://shootingpoint.xyz/";
        _gameUrl = url;
        int port = 0;
        bool portExplicit = false;
        string browser = !string.IsNullOrWhiteSpace(BrowserPath) && File.Exists(BrowserPath) ? BrowserPath : null;
        string profile = DefaultProfileDir;
        bool attach = false, noFetch = false, mobile = MobileBypass, openSettings = false, noNav = false;
        string ua = null;
        string cleanAction = null;
        string pluginsDir = Path.Combine(AppContext.BaseDirectory, "plugins");

        for (int i = 0; i < args.Length; i++)
        {
            switch (args[i])
            {
                case "--url": url = args[++i]; break;
                case "--port": port = int.Parse(args[++i]); portExplicit = true; break;
                case "--browser": browser = args[++i]; break;
                case "--profile": profile = args[++i]; break;
                case "--attach": attach = true; break;
                case "--no-fetch": noFetch = true; break;
                case "--mobile": mobile = true; break;
                case "--no-mobile": mobile = false; break;
                case "--ua": ua = args[++i]; break;
                case "--plugins": pluginsDir = args[++i]; break;
                case "--settings": openSettings = true; break;
                case "--no-nav": noNav = true; break;
                case "--clean": cleanAction = args[++i]; break;
            }
        }

        ProfileDir = profile;
        MobileBypass = mobile;

        _config = LoadConfig(ConfigPath);
        ApplyConfig(JsonSerializer.SerializeToElement(_config));
        BuiltinEsp.ClampSafety();

        if (cleanAction != null)
        {
            string msg = Cleaner.Report(cleanAction);
            try { File.WriteAllText(Path.Combine(AppContext.BaseDirectory, "clean.txt"), msg); } catch { }
            Console.WriteLine(msg);
            return;
        }

        _overlay = new Overlay();
        if (_config.TryGetValue("overlay", out var ov) && !Truthy(ov)) _overlay.DrawEnabled = false;        _input = new NativeInput();
        _plugins = new PluginManager(Log);
        RemoteServer.StartIfEnabled();

        _overlay.Hotkey += id =>
        {
            switch (id)
            {
                case 1: ToggleSettings(); break;
                case 2: if (RemoteEnabled && RemoteHidePcPanel) { Log("hotkey: blocked (remote-only)"); break; } BuiltinEsp.AimOn = !BuiltinEsp.AimOn; SaveConfig(); Log("aim " + (BuiltinEsp.AimOn ? "ON" : "OFF")); break;
                case 3: BuiltinEsp.EspOn = false; BuiltinEsp.AimOn = false; BuiltinEsp.TriggerOn = false; BuiltinEsp.KnifeSwapOn = false; ReleaseSwap(); ReleaseTrigger(); _overlay.DrawEnabled = false; SaveConfig(); Log("panic"); break;
                case 4: Log("exit"); RequestExit(); break;
                case 5: ToggleSettings(); break;
                case 6: if (RemoteEnabled && RemoteHidePcPanel) { Log("hotkey: blocked (remote-only)"); break; } _overlay.DrawEnabled = !_overlay.DrawEnabled; OverlayVisible = _overlay.DrawEnabled; SaveConfig(); Log("overlay " + (_overlay.DrawEnabled ? "on" : "off")); break;
            }
        };

        bool startupFailed = false;
        try
        {
            if (FeaturesLocked) throw new InvalidOperationException("license required");
            if (!portExplicit) port = attach ? 9222 : PickFreePort(Random.Shared.Next(40000, 61000));
            if (!attach)
            {
                LaunchBrowser(browser, port, profile, false, ua);
                WaitForPort(port, 25000);
                try { BrowserLocator.ScrubDebugCommandLine(profile, port); BrowserLocator.StartDebugScrubber(profile, port); } catch { }
                var bp = BrowserProcess;
                if (bp != null && !bp.HasExited)
                {
                    try
                    {
                        bp.EnableRaisingEvents = true;
                        bp.Exited += (_, _) =>
                        {
                            Log("browser process exited -> exiting");
                            RunOnUi(() => { if (!Exiting) RequestExit(); });
                        };
                    }
                    catch { }
                }
            }

            var targets = CdpClient.ListTargetsAsync(port).GetAwaiter().GetResult();
            var pages = targets.Where(t => t.Type == "page" && !string.IsNullOrEmpty(t.WebSocketUrl)).ToList();
            var page = pages.FirstOrDefault(t => t.Url == "about:blank" || string.IsNullOrEmpty(t.Url))
                       ?? pages.FirstOrDefault()
                       ?? targets.FirstOrDefault(t => !string.IsNullOrEmpty(t.WebSocketUrl));
            if (page == null) throw new Exception("no CDP page target on port " + port);

            _cdp = new CdpClient();
            _cdp.Log += Log;
            _cdp.Closed += () =>
            {
                if (Exiting) return;
                Log("cdp closed: browser tab/browser closed -> exiting");
                RunOnUi(() => { if (!Exiting) RequestExit(); });
            };
            _cdp.ConnectAsync(page.WebSocketUrl).GetAwaiter().GetResult();
            Log("cdp attached: " + page.Url);
            _cdpPort = port;
            PageEval = js => _cdp.EvalAsync(js, 6000).GetAwaiter().GetResult();
            if (!attach)
            {
                foreach (var old in pages.Where(t => t.Id != page.Id))
                {
                    try { _cdp.CommandAsync("Target.closeTarget", new { targetId = old.Id }, 1500).GetAwaiter().GetResult(); } catch { }
                }
                if (pages.Count > 1) Log("tabs: closed " + (pages.Count - 1) + " old tab(s)");
            }
            try { _cdp.CommandAsync("Page.bringToFront", null, 1500).GetAwaiter().GetResult(); } catch { }

            if (!noFetch)
            {
                /* guard must come over the network so Fetch sees it: a profile
                   cache hit skips Fetch.requestPaused and trips the 60s gate */
                try { _cdp.CommandAsync("Network.setCacheDisabled", new { cacheDisabled = true }, 1500).GetAwaiter().GetResult(); } catch { }
                var gp = new GuardPatcher(_cdp, Log);
                gp.EnableAsync().GetAwaiter().GetResult();
                _cdp.CommandAsync("Input.setIgnoreInputEvents", new { ignore = true }, 1500).GetAwaiter().GetResult();
                Interlocked.Exchange(ref _guardInputLocked, 1);
                Log("guard gate: browser input locked while checking");
            }

            _cdp.CommandAsync("Page.enable", null, 4000).GetAwaiter().GetResult();
            _cdp.CommandAsync("Page.addScriptToEvaluateOnNewDocument",
                new { source = Probe.FpsCounterJs }, 4000).GetAwaiter().GetResult();

            /* Mobile spoof is a document-start script. Do not arm it before the
               page has loaded and GuardGate has verified the live guard bundle;
               ProbeLoop arms it (and reloads) only after GuardGate.Passed. */

            if (!noNav && !string.IsNullOrEmpty(url))
            {
                var msg = _cdp.CommandAsync("Page.navigate", new { url }).GetAwaiter().GetResult();
                Log("navigate -> " + url);
                try { _cdp.CommandAsync("Page.bringToFront", null, 1500).GetAwaiter().GetResult(); } catch { }
            }
        }
        catch (Exception e)
        {
            Log("startup failed: " + e.Message);
            startupFailed = true;
        }
        if (startupFailed || _exiting)
        {
            try { if (BrowserProcess != null && !BrowserProcess.HasExited) BrowserProcess.Kill(entireProcessTree: true); } catch { }
            try { _cdp?.Dispose(); } catch { }
            _exiting = true;
            return;
        }

        _plugins.LoadAll(pluginsDir);

        var prober = Task.Run(ProbeLoop);
        var assist = Task.Run(AssistLoop);

        CreateTray();
        if (openSettings) OpenSettings();
        _fpsOverlay = new FpsOverlay();
        _overlay.Shown += (_, _) =>
        {
            if (ShowFps) _fpsOverlay.Show();
            UpdateService.Start();
            if (_showRemoteOnStart && RemoteEnabled)
            {
                _showRemoteOnStart = false;
                RunOnUi(() => RemoteInfoForm.ShowInfo());
            }
        };

        if (!_exiting) Application.Run(_overlay);
        try { if (_fpsOverlay != null) _fpsOverlay.Dispose(); } catch { }

        try { RemoteServer.Stop(); } catch { }
        _exiting = true;
        try { _cts.Cancel(); } catch { }
        try { if (BrowserProcess != null && !BrowserProcess.HasExited) BrowserProcess.Kill(entireProcessTree: true); } catch { }
        try { if (_tray != null) { _tray.Visible = false; _tray.Dispose(); _tray = null; } } catch { }
        try { _plugins?.Dispose(); } catch { }
        try { _cdp?.Dispose(); } catch { }
    }

    static long _lastCdpReconnectMs;
    static readonly object _cdpReconnectLock = new();

    static bool TryReconnectCdp()
    {
        if (_cdpPort <= 0) return false;
        long now = Environment.TickCount64;
        if (now - Volatile.Read(ref _lastCdpReconnectMs) < 1500) return false;
        lock (_cdpReconnectLock)
        {
            now = Environment.TickCount64;
            if (_cdp != null && _cdp.Connected) return true;
            if (now - _lastCdpReconnectMs < 1500) return false;
            _lastCdpReconnectMs = now;
            try
            {
                var pages = CdpClient.ListTargetsAsync(_cdpPort, 1500).GetAwaiter().GetResult()
                    .Where(t => t.Type == "page" && !string.IsNullOrEmpty(t.WebSocketUrl)).ToList();
                var page = pages.FirstOrDefault(t => t.Url != null && (t.Url.Contains("shootingpoint") || t.Url.Contains("pbmobile")))
                    ?? pages.FirstOrDefault();
                if (page == null) return false;
                var next = new CdpClient();
                next.Log += m => Log(m);
                next.ConnectAsync(page.WebSocketUrl).GetAwaiter().GetResult();
                var old = Interlocked.Exchange(ref _cdp, next);
                try { old?.Dispose(); } catch { }
                Log("cdp auto-reconnected: " + page.Url);
                return true;
            }
            catch (Exception e)
            {
                Log("cdp reconnect failed: " + e.Message);
                return false;
            }
        }
    }

    static string EvalCdp(string js)
    {
        if ((_cdp == null || !_cdp.Connected) && !TryReconnectCdp())
            throw new InvalidOperationException("cdp down");
        return _cdp.EvalAsync(js, 2800).GetAwaiter().GetResult();
    }

    static Snapshot _latestSnap;

    static void PaceLoop(Stopwatch pace, double targetMs)
    {
        while (!_cts.IsCancellationRequested)
        {
            double left = targetMs - pace.Elapsed.TotalMilliseconds;
            if (left <= 0) return;
            if (left > 1.5) Thread.Sleep(1);
            else Thread.Yield();
        }
    }

    static void ProbeLoop()
    {
        var eval = new Func<string, string>(EvalCdp);
        bool inited = false;
        bool wasPlaying = false;
        long lastGuardMon = 0;
        long lastFpsRead = 0;
        int browserFps = -1;
        long lastGoodSnapMs = 0;
        Snapshot lastGoodSnap = null;
        var pace = Stopwatch.StartNew();
        while (!_cts.IsCancellationRequested)
        {
            pace.Restart();
            RevalidateIfDue();
            Snapshot snap;
            bool transientEvalFail = false;
            try
            {
                string json = null;
                string evalErr = null;
                try { json = eval(BuiltinEsp.ShowSkeleton ? Probe.SkeletonJs : Probe.Js); } catch (Exception e0) { evalErr = e0.Message; }
                if (evalErr != null)
                {
                    transientEvalFail = true;
                    snap = new Snapshot { Ok = false, Why = "eval: " + evalErr };
                }
                else
                {
                    snap = Probe.Parse(json);
                }
            }
            catch (Exception e)
            {
                transientEvalFail = true;
                snap = new Snapshot { Ok = false, Why = e.Message };
            }

            long nowTick = Environment.TickCount64;
            if (snap.Ok)
            {
                lastGoodSnap = snap;
                lastGoodSnapMs = nowTick;
            }
            else if (transientEvalFail && lastGoodSnap != null && nowTick - lastGoodSnapMs < 600)
            {
                // Preserve last good snapshot across brief CPU/iGPU stalls so ESP/Aim don't blink out
                snap = lastGoodSnap;
            }

            Status = snap.Ok
                ? $"state ok · actors {snap.Actors.Count} · view {snap.W}x{snap.H} @{snap.Dpr:0.##}"
                : "waiting: " + (snap.Why ?? "no state");

            bool playing = snap.Ok && snap.Me != null;
            if (playing && !wasPlaying)
                _ = GuardPolicy.RefreshAsync(Log, 8000);
            if (Environment.TickCount64 - lastGuardMon >= 1000)
            {
                lastGuardMon = Environment.TickCount64;
                GuardGate.MonitorLoaded(playing, Log);
            }
            wasPlaying = playing;
            if (GuardGate.IsBlocked)
            {
                try { LockFeatures(); } catch { }
                Thread.Sleep(150);
                continue;
            }

            if (GuardGate.Passed && Interlocked.Exchange(ref _guardInputLocked, 0) == 1)
            {
                try { _cdp?.CommandAsync("Input.setIgnoreInputEvents", new { ignore = false }, 1500).GetAwaiter().GetResult(); }
                catch (Exception e) { Log("guard gate: input unlock failed: " + e.Message); }
                Log("guard gate: browser input unlocked after guard passed");
            }

            /* Arm the document-start mobile spoof only after the guard bundle is
               verified (and patched). It runs on the next reload, never before. */
            if (GuardGate.Passed && MobileBypass && !_mobileArmed)
            {
                _mobileArmed = true;
                try
                {
                    ApplyMobileBypass(true);
                    Log("mobile bypass: spoof armed after guard ok, reloading");
                    if (_cdp != null && _cdp.Connected)
                    {
                        try { _cdp.CommandAsync("Page.reload", new { ignoreCache = true }, 4000).GetAwaiter().GetResult(); } catch { }
                    }
                }
                catch (Exception e) { Log("mobile bypass: arm failed: " + e.Message); }
            }

            if (snap.Ok && WindowMap.Resolve(snap.W, snap.H, out var wx, out var wy, out var wsx, out var wsy))
            {
                snap.Ox = wx; snap.Oy = wy; snap.ScaleX = wsx; snap.ScaleY = wsy;
                var dbg = WindowMap.Debug;
                if (dbg != _lastWinMap) { _lastWinMap = dbg; Log("window map: " + dbg); }
            }
            Volatile.Write(ref _latestSnap, snap);

            var frame = new FrameOverlay();
            var host = new Host(eval, frame, _input, _config, Log) { Snapshot = snap };

            if (!inited)
            {
                _plugins.Init(host);
                inited = true;
            }

            try
            {
                BuiltinEsp.Render(host, snap);
                _plugins.Frame(host);
            }
            catch (Exception e) { Log("frame: " + e.Message); }

            if (ShowFps)
            {
                long now = Environment.TickCount64;
                if (now - lastFpsRead >= 1000)
                {
                    lastFpsRead = now;
                    try
                    {
                        string value = eval("globalThis.__pbFpsValue ?? -1");
                        if (int.TryParse(value, out int measured)) browserFps = measured;
                        if (browserFps < 0) eval(Probe.FpsCounterJs);
                        if (browserFps > 0) _overlay?.SetTargetFps(browserFps);
                    }
                    catch { browserFps = -1; }
                    try { _fpsOverlay?.SetFps(browserFps); } catch { }
                }
            }

            _overlay.PushShapes(frame.Shapes);

            // Lobby/menu state does not need combat-rate reads. Poll it at 30 Hz
            // to avoid spending game-thread time before a match starts. In a
            // live match, sample at 120 Hz and let the external overlay paint
            // on its own 8 ms clock.
            if (snap.Ok)
            {
                bool activeMatch = snap.Me != null && snap.Actors.Count > 1;
                int probeFps = activeMatch ? Math.Clamp(browserFps > 0 ? browserFps : 60, 24, 144) : 25;
                if (transientEvalFail) Thread.Sleep(40);
                else PaceLoop(pace, 1000.0 / probeFps);
            }
            else Thread.Sleep(200);
        }
    }

    static void AssistLoop()
    {
        var pace = Stopwatch.StartNew();
        long lastAimEval = 0, lastTrigEval = 0;
        while (!_cts.IsCancellationRequested)
        {
            pace.Restart();
            Snapshot snap = Volatile.Read(ref _latestSnap);
            if (snap == null)
            {
                Thread.Sleep(20);
                continue;
            }
            bool p2pSafe = snap.Ok && !snap.Authoritative && !snap.LightMatch;
            if (GuardGate.IsBlocked || !GuardGate.Passed)
            {
                ReleaseSwap();
                try { ReleaseTrigger(); } catch { }
                Thread.Sleep(50);
                continue;
            }

            try
            {
                long nowAimGate = Environment.TickCount64;
                if (BuiltinEsp.AimOn && snap.Ok && !Program.FeaturesLocked && AimHeldNow() &&
                    nowAimGate - lastAimEval >= 10)
                {
                    lastAimEval = nowAimGate;
                    try
                    {
                        long nowMs = Environment.TickCount64;
                        float dtMs = _lastAimTick == 0 ? 16f : Math.Clamp((float)(nowMs - _lastAimTick), 1f, 50f);
                        _lastAimTick = nowMs;
                        string prefer = Environment.TickCount64 - BuiltinEsp.AimLockAt < 500 ? BuiltinEsp.AimLockId : "";
                        if (snap.CamFov > 1f && snap.CamFov > BuiltinEsp.AimBaseFov)
                            BuiltinEsp.AimBaseFov = Math.Min(120f, snap.CamFov);
                        /* aim step is applied inside AimJs via the game's own
                           player.addLook (angular radians, smooth rate there). */
                        float aimFov = BuiltinEsp.ActiveFov;
                        float aimSmooth = BuiltinEsp.AimSmooth;
                        if (p2pSafe) { aimFov = Math.Min(aimFov, 15f); aimSmooth = Math.Min(aimSmooth, 50f); }
                        var ar = Probe.ParseAim(EvalCdp(Probe.AimJs(aimFov, aimSmooth, snap.ScaleX, dtMs, BuiltinEsp.AimVisibleOnly, prefer, BuiltinEsp.AimBone, BuiltinEsp.AimBlock, BuiltinEsp.AimFovMode, BuiltinEsp.AimBaseFov, (int)BuiltinEsp.AimPredictMs, BuiltinEsp.AimTrack, AimHistoryJson(), dryRun: false)));
                        BuiltinEsp.LastAim = ar;
                        AimHistoryUpdate(ar.Heads, nowMs);
                        if (ar.Ok) { BuiltinEsp.AimLockId = ar.Id; BuiltinEsp.AimLockAt = Environment.TickCount64; }
                        else if (!string.IsNullOrEmpty(BuiltinEsp.AimLockId) && Environment.TickCount64 - BuiltinEsp.AimLockAt > 500) BuiltinEsp.AimLockId = "";
                        bool known = ar.Why is "no-target" or "dead" or "no-pb" or "no-addLook" or "no-cam" or "";
                        if (ar.Ok) _aimOkN++;
                        else if (ar.Why == "blocked") _aimBlockedN++;
                        else if (known) _aimMissN++;
                        else _aimErrN++;
                        if (Environment.TickCount64 - _lastAimLog > 5000)
                        {
                            _lastAimLog = Environment.TickCount64;
                            if (_aimErrN > 0 || !known && !ar.Ok)
                                Log($"aim: {ar.Why} inRing={ar.InRing} blocked={ar.Blocked} r={(ar.Radius ?? 0):0.#} scale={snap.ScaleX:0.##} psx={ar.Psx:0.##} psy={ar.Psy:0.##}");
                            else if (_aimOkN + _aimMissN + _aimBlockedN > 0)
                                Log($"aim stat: ok={_aimOkN} miss={_aimMissN} blocked={_aimBlockedN} err={_aimErrN} fov={BuiltinEsp.ActiveFov:0.#}{BuiltinEsp.AimFovMode} smooth={BuiltinEsp.AimSmooth:0.#} visOnly={BuiltinEsp.AimVisibleOnly} bone={BuiltinEsp.AimBone}");
                            _aimOkN = _aimMissN = _aimBlockedN = _aimErrN = 0;
                        }
                        if (ar.Cx is float ccx && ar.Cy is float ccy &&
                            (Math.Abs(ccx - ar.Vw / 2.0) > 4 || Math.Abs(ccy - ar.Vh / 2.0) > 4) &&
                            Environment.TickCount64 - _lastCenterLog > 10000)
                        {
                            _lastCenterLog = Environment.TickCount64;
                            Log($"aim canvas: centre=({ccx:0.#},{ccy:0.#}) view={ar.Vw}x{ar.Vh} rect=({ar.Rw:0.#}x{ar.Rh:0.#} @{ar.Rx:0.#},{ar.Ry:0.#})");
                        }
                    }
                    catch (Exception e) { Log("aim: " + e.Message); }
                }
                else BuiltinEsp.LastAim = null;

                /* triggerbot: OS-level left click while a visible enemy body is under
                   the crosshair; auto weapons hold, other fire modes pulse-click so the
                   game's triggerLatched resets between shots */
                int swapVk = BuiltinEsp.KnifeSwapOn ? VkForAimKey(BuiltinEsp.KnifeSwapKey) : 0;
                bool swapHeld = !FeaturesLocked && WindowMap.IsForeground && swapVk != 0 && KeyHeld(swapVk);
                bool wantFire = false;
                bool autoWeapon = false;
                try
                {
                    if (BuiltinEsp.TriggerOn && snap.Ok && !Program.FeaturesLocked && !swapHeld &&
                        TriggerHeldNow() && WindowMap.IsForeground &&
                        Environment.TickCount64 - lastTrigEval >= 16)
                    {
                        lastTrigEval = Environment.TickCount64;
                        var tr = Probe.ParseAim(EvalCdp(Probe.TriggerJs(BuiltinEsp.AimBlock)));
                        if (tr.Ok) { wantFire = true; autoWeapon = tr.FireMode == "auto"; }
                    }
                }
                catch (Exception e) { Log("trigger: " + e.Message); }
                long nowTrig = Environment.TickCount64;
                if (wantFire && autoWeapon)
                {
                    if (!_trigDown)
                    {
                        try { _input.LeftDown(); _trigDown = true; }
                        catch (Exception e) { Log("trigger: click: " + e.Message); }
                    }
                }
                else if (wantFire)
                {
                    if (_trigDown)
                    {
                        if (nowTrig >= _trigUpAt)
                        {
                            try { _input.LeftUp(); } catch { }
                            _trigDown = false;
                            _trigNextTap = nowTrig + (p2pSafe ? BuiltinEsp.P2PTriggerGapMs : BuiltinEsp.TriggerMinGapMs);
                        }
                    }
                    else if (nowTrig >= _trigNextTap)
                    {
                        try { _input.LeftDown(); _trigDown = true; _trigUpAt = nowTrig + BuiltinEsp.TriggerDownMs; }
                        catch (Exception e) { Log("trigger: click: " + e.Message); }
                    }
                }
                else ReleaseTrigger();

                /* quick knife swap (APK FIRE swap): hold bound key -> fire one shot
                   -> 3 (knife) -> 1/2 (gun) -> delay -> repeat. Non-blocking phases
                   keep the knife->gun gap at 12 ms instead of blocking Tap sleeps.
                   Mouse binds are read from the physical hook so our own LeftUp
                   does not cancel the cycle before the gun key is sent. */
                long nowSwap = Environment.TickCount64;
                if (!swapHeld)
                {
                    ReleaseSwap();
                }
                else if (nowSwap >= _swapNextAt)
                {
                    try
                    {
                        if (_swapPhase == 0)
                        {
                            _input?.LeftDown();
                            _swapFiring = true;
                            _swapPhase = 1;
                            _swapNextAt = nowSwap + SwapShotMs;
                        }
                        else if (_swapPhase == 1)
                        {
                            if (_swapFiring) { _swapFiring = false; _input?.LeftUp(); }
                            _input?.Key(0x33, true);   // Digit3 = knife
                            _swapDownVk = 0x33;
                            _swapPhase = 2;
                            _swapNextAt = nowSwap + SwapKeyMs;
                        }
                        else if (_swapPhase == 2)
                        {
                            if (_swapDownVk != 0) { ushort kv = _swapDownVk; _swapDownVk = 0; _input?.Key(kv, false); }
                            ushort gunVk = (ushort)(BuiltinEsp.KnifeSwapGun == "secondary" ? 0x32 : 0x31);
                            _input?.Key(gunVk, true);
                            _swapDownVk = gunVk;
                            _swapPhase = 3;
                            _swapNextAt = nowSwap + SwapKeyMs;
                        }
                        else
                        {
                            if (_swapDownVk != 0) { ushort kv = _swapDownVk; _swapDownVk = 0; _input?.Key(kv, false); }
                            _swapPhase = 0;
                            _swapNextAt = nowSwap + Math.Clamp(BuiltinEsp.KnifeSwapDelayMs, 0, 2000);
                        }
                    }
                    catch (Exception e) { Log("knife swap: " + e.Message); ReleaseSwap(); }
                }

                /* TURBO/assist: re-apply instance-state hooks every 500 ms across all
                   room modes (authoritative, light, P2P, and bot rooms). Weapon/player
                   objects are recreated on respawn/swap. */
                if (!FeaturesLocked && snap.Ok && Program.PageEval != null &&
                    Environment.TickCount64 - _lastItemBoost > 500)
                {
                    _lastItemBoost = Environment.TickCount64;
                    try
                    {
                        string r1 = Program.PageEval(Probe.ItemBoostJs(
                            BuiltinEsp.ItemReloadOn ? BuiltinEsp.ItemReload : 0f,
                            BuiltinEsp.ItemSwapOn ? BuiltinEsp.ItemSwap : 0f, null));
                        if (!string.IsNullOrEmpty(r1) && r1.Contains("\"ok\":false", StringComparison.Ordinal) &&
                            Environment.TickCount64 - _lastTurboLog > 5000)
                        {
                            _lastTurboLog = Environment.TickCount64;
                            Log("turbo itemBoost: " + r1);
                        }
                    }
                    catch (Exception ex) { Log("turbo itemBoost err: " + ex.Message); }

                    bool wantAssist = BuiltinEsp.RecoilAssistEnabled && (BuiltinEsp.NoRecoilOn || BuiltinEsp.NoSpreadOn);
                    if (wantAssist || _assistWasOn)
                    {
                        _assistWasOn = wantAssist;
                        try
                        {
                            string r2 = Program.PageEval(Probe.AssistJs(
                                BuiltinEsp.NoRecoilOn, BuiltinEsp.NoRecoilLevel,
                                BuiltinEsp.NoSpreadOn, BuiltinEsp.NoSpreadLevel));
                            if (!string.IsNullOrEmpty(r2) && r2.Contains("\"ok\":false", StringComparison.Ordinal) &&
                                Environment.TickCount64 - _lastTurboLog > 5000)
                            {
                                _lastTurboLog = Environment.TickCount64;
                                Log("turbo assist: " + r2);
                            }
                        }
                        catch (Exception ex) { Log("turbo assist err: " + ex.Message); }
                    }
                }
            }
            catch (Exception e) { Log("assist: " + e.Message); }

            bool active = BuiltinEsp.AimOn || BuiltinEsp.TriggerOn || BuiltinEsp.ItemReloadOn || BuiltinEsp.ItemSwapOn ||
                          (BuiltinEsp.RecoilAssistEnabled && (BuiltinEsp.NoRecoilOn || BuiltinEsp.NoSpreadOn)) || BuiltinEsp.KnifeSwapOn;
            if (active) PaceLoop(pace, 4.0);
            else Thread.Sleep(50);
        }
    }

    static Dictionary<string, string> LoadConfig(string path)
    {
        var d = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        try
        {
            string text = SecureStore.ReadText(path);
            if (string.IsNullOrWhiteSpace(text)) return d;
            using var doc = JsonDocument.Parse(text);
            foreach (var p in doc.RootElement.EnumerateObject())
                d[p.Name] = p.Value.ValueKind == JsonValueKind.String ? p.Value.GetString() : p.Value.ToString();
        }
        catch (Exception e) { Log("config: " + e.Message); }
        return d;
    }

    static void LaunchBrowser(string pref, int port, string profile, bool mobile, string ua)
    {
        string exe = FindBrowser(pref);
        if (exe == null) throw new Exception("no browser found (use --browser <path>)");
        Directory.CreateDirectory(profile);

        string mob = "--user-agent=\"" + DeviceProfile.Active.Ua + "\"";
        if (!string.IsNullOrEmpty(ua)) mob = "--user-agent=\"" + ua + "\"";

        string arguments =
            $"--remote-debugging-port={port} " +
            $"--user-data-dir=\"{profile}\" --no-first-run --no-default-browser-check " +
            (UnlockFps ? "--disable-frame-rate-limit --disable-gpu-vsync " : "") +
            "--disable-session-crashed-bubble --hide-crash-restore-bubble --disable-restore-session-state " +
            (mobile ? mob + " --touch-events=enabled " : "") +
            "--new-window about:blank";

        Log("launch: " + exe);
        BrowserProcess = Process.Start(new ProcessStartInfo
        {
            FileName = exe,
            Arguments = arguments,
            UseShellExecute = false
        });
    }

    static string FindBrowser(string pref)
    {
        if (!string.IsNullOrEmpty(pref))
        {
            if (File.Exists(pref)) return pref;
            var named = File.Exists(pref + ".exe") ? pref + ".exe" : null;
            if (named != null) return named;
        }
        string[] candidates =
        {
            @"C:\Program Files\Google\Chrome\Application\chrome.exe",
            @"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
            @"C:\Program Files\BraveSoftware\Brave-Browser\Application\brave.exe",
            @"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
            @"C:\Program Files\Microsoft\Edge\Application\msedge.exe",
        };
        return candidates.FirstOrDefault(File.Exists);
    }

    public static int PickFreePort(int start)
    {
        for (int p = start; p < start + 100 && p < 65535; p++)
        {
            try
            {
                var l = new System.Net.Sockets.TcpListener(System.Net.IPAddress.Loopback, p);
                l.Start();
                l.Stop();
                return p;
            }
            catch { }
        }
        return 0;
    }

    static void WaitForPort(int port, int timeoutMs)
    {
        var sw = Stopwatch.StartNew();
        while (sw.ElapsedMilliseconds < timeoutMs)
        {
            try
            {
                var t = CdpClient.ListTargetsAsync(port, 800).GetAwaiter().GetResult();
                if (t.Count > 0) return;
            }
            catch { }
            Thread.Sleep(400);
        }
        throw new TimeoutException("CDP port " + port + " did not open");
    }
}

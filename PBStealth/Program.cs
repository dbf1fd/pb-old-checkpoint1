using System.Diagnostics;
using System.Drawing;
using System.Text.Json;
using PBStealth.Api;

namespace PBStealth;

public static class Program
{
    static readonly object _logLock = new();
    static string _logPath = Path.Combine(AppContext.BaseDirectory, "PBStealth.log");
    static CdpClient _cdp;
    static readonly CancellationTokenSource _cts = new();
    static Overlay _overlay;
    static PluginManager _plugins;
    static NativeInput _input;
    static Dictionary<string, string> _config = new();
    static NotifyIcon _tray;
    static Mutex _single;
    static SettingsForm _settings;
    static bool _exiting;
    static string _lastWinMap;
    static long _lastAimTick;
    static long _lastAimLog;
    static long _lastCenterLog;
    static long _lastItemBoost;
    static bool _mobileChecked;
    static readonly System.Threading.SemaphoreSlim _mobileToggleLock = new(1, 1);
    static int _aimOkN, _aimMissN, _aimBlockedN, _aimErrN;   // 5-second aim summary

    public static string Status { get; private set; } = "starting";
    public const string Version = "0.8.3";
    public static string ProfileDir { get; private set; } = "";
    public static string LogPath => _logPath;
    /// <summary>Evaluate a JS snippet in the game page (read-only callers only). Null until CDP attaches.</summary>
    public static Func<string, string> PageEval;
    public static bool MobileSpoofOn;      // browser-level mobile emulation (docs/MOBILE_SPOOF.md)
    static string _gameUrl = "https://shootingpoint.xyz/";
    public static string MobileSpoofStatus = "";
    public static string LicenseServer = LicenseClient.DefaultServer;
    public static string LicenseKey = "";
    public static string LicenseStatus = "not activated";
    public static bool FeaturesLocked;
    public static string BrowserPath = "";    public static void SetProfileDir(string path) => ProfileDir = path ?? "";
    public static Action BrowserCloser;
    public static Process BrowserProcess;
    public static Overlay OverlayForm => _overlay;
    public static bool Exiting => _exiting;
    public static SynchronizationContext UiContext;
    public static Action<bool> OverlaySink;
    public static bool OverlayVisible = true;

    public static void SetOverlayVisible(bool visible)
    {
        OverlayVisible = visible;
        if (_overlay != null) _overlay.DrawEnabled = visible;
        try { OverlaySink?.Invoke(visible); } catch (Exception e) { Log("overlay toggle: " + e.Message); }
    }

    public static void OpenSettings()
    {
        void Show()
        {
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
        else Show();
    }

    public static void ToggleSettings()
    {
        void Toggle()
        {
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
        else Toggle();
    }

    public static void RequestExit()
    {
        SaveConfig();
        _exiting = true;
        _cts.Cancel();
        try { if (_tray != null) _tray.Visible = false; } catch { }
        try { Application.Exit(); } catch { }
    }

    /// <summary>
    /// "Exit &amp; Close Game": shuts the launched game browser down (process +
    /// CDP Browser.close) and then exits PBStealth. Used by the settings button
    /// and the tray menu.
    /// </summary>
    public static void ExitAndCloseGame()
    {
        Log("exit: closing game browser, then exiting");
        try
        {
            if (BrowserProcess != null && !BrowserProcess.HasExited)
            {
                Log("exit: killing launched browser pid " + BrowserProcess.Id);
                BrowserProcess.Kill(entireProcessTree: true);
                BrowserProcess.WaitForExit(4000);
            }
        }
        catch (Exception e) { Log("exit: kill browser: " + e.Message); }
        try { BrowserCloser?.Invoke(); } catch (Exception e) { Log("exit: browser.close: " + e.Message); }
        RequestExit();
    }

    /// <summary>
    /// Mobile spoof toggle from the settings UI: re-arm or clear the emulation
    /// and reload the game page so the device choice takes effect immediately
    /// (admission reads it at load time).
    /// </summary>
    public static void ApplyMobileSpoof(bool on)
    {
        var cdp = _cdp;
        if (cdp == null || !cdp.Connected)
        {
            Log("mobile spoof: CDP ยังไม่ attach — ตั้งค่าจะมีผลตอนเปิดเกมครั้งถัดไป (ไม่สามารถ refresh หน้าเกมได้ตอนนี้)");
            MobileSpoofStatus = I18n.L("ยังไม่ได้เชื่อมต่อเบราว์เซอร์ — เปิดเกมใหม่แล้วโหมดจะมีผลทันที",
                                       "Browser not attached — the mode applies on the next game launch");
            return;
        }
        MobileSpoofOn = on;
        Task.Run(() =>
        {
            _mobileToggleLock.Wait();          // rapid toggles must not interleave
            try
            {
                if (on)
                {
                    MobileSpoof.CaptureBaseline(cdp, Log);
                    MobileSpoof.Apply(cdp, Log);
                    MobileSpoof.ArmNewDocument(cdp, Log);
                    MobileSpoof.CleanDeviceFlags(cdp, Log);
                    cdp.CommandAsync("Page.navigate", new { url = MobileSpoof.WithTouch(_gameUrl) }, 8000).GetAwaiter().GetResult();
                    Log("mobile spoof: armed, game page reloaded (touch mode)");
                }
                else
                {
                    MobileSpoof.Clear(cdp, Log);
                    MobileSpoof.RestorePcFlags(cdp, Log);
                    cdp.CommandAsync("Page.navigate", new { url = MobileSpoof.WithoutTouch(_gameUrl) }, 8000).GetAwaiter().GetResult();
                    Log("mobile spoof: cleared, game page reloaded (pc mode)");
                }
                _mobileChecked = false;   // re-run the consistency check after reload
            }
            catch (Exception e) { Log("mobile spoof toggle: " + e.Message); }
            finally { _mobileToggleLock.Release(); }
        });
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

    public static void SaveConfig()
    {
        try
        {
            var d = new Dictionary<string, object>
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
                ["showHp"] = BuiltinEsp.ShowHp,
                ["showName"] = BuiltinEsp.ShowName,
                ["showDist"] = BuiltinEsp.ShowDist,
                ["enemyColor"] = BuiltinEsp.EnemyColor.ToArgb(),
                ["teamColor"] = BuiltinEsp.TeamColor.ToArgb(),
                ["aimDrawFov"] = BuiltinEsp.AimDrawFov,
                ["crosshair"] = BuiltinEsp.DrawCrosshair,
                ["statusText"] = BuiltinEsp.ShowStatus,
                ["showTeam"] = BuiltinEsp.ShowTeam,
                ["itemBoostReloadOn"] = BuiltinEsp.ItemReloadOn,
                ["itemBoostReload"] = Math.Round(BuiltinEsp.ItemReload * 100f),
                ["itemBoostSwapOn"] = BuiltinEsp.ItemSwapOn,
                ["mobileSpoof"] = MobileSpoofOn,
                ["itemBoostSwap"] = Math.Round(BuiltinEsp.ItemSwap * 100f),
                ["lang"] = I18n.Lang,
                ["hideLockLabel"] = BuiltinEsp.AimHideLockIndicator,
                // license key is intentionally NOT persisted — must be entered every launch
                ["licenseServer"] = LicenseServer,
                ["browserPath"] = BrowserPath,
                ["aimVisibleOnly"] = BuiltinEsp.AimVisibleOnly,
                ["aimHold"] = BuiltinEsp.AimHold,
                ["aimHoldKey"] = BuiltinEsp.AimHoldKey,
                ["aimBone"] = BuiltinEsp.AimBone,
                ["aimBlock"] = BuiltinEsp.AimBlock,
                ["aimPredictMs"] = (int)Math.Round(BuiltinEsp.AimPredictMs),
                ["aimTrack"] = Math.Round(BuiltinEsp.AimTrack, 2),
                ["overlay"] = _overlay?.DrawEnabled ?? true
            };
            File.WriteAllText(Path.Combine(AppContext.BaseDirectory, "config.json"),
                JsonSerializer.Serialize(d, new JsonSerializerOptions { WriteIndented = true }));
        }
        catch (Exception e) { Log("save config: " + e.Message); }
    }

    static bool Truthy(string s) => s == "1" || s.Equals("true", StringComparison.OrdinalIgnoreCase) || s.Equals("yes", StringComparison.OrdinalIgnoreCase);

    public static readonly string[] AimHoldKeys =
    {
        "None", "Shift", "Ctrl", "Alt", "Space", "Tab", "F", "G", "V", "C", "Q", "E", "X", "Z", "Mouse4", "Mouse5"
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
            _ => "VK" + vk,
        };
    }

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    static extern short GetAsyncKeyState(int vk);

    public static bool KeyHeld(int vk) => vk != 0 && (GetAsyncKeyState(vk) & 0x8000) != 0;

    /// <summary>True when aim is allowed to run: no hold configured, or the hold key is down.</summary>
    public static bool AimHeldNow()
    {
        if (!BuiltinEsp.AimHold) return true;
        int vk = VkForAimKey(BuiltinEsp.AimHoldKey);
        return vk == 0 || KeyHeld(vk);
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
        if (Get("aimSmooth") is { } g && float.TryParse(g, out var gf)) BuiltinEsp.AimSmooth = Math.Clamp(gf, 1, 20);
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
        if (Get("showHp") is { } sh) BuiltinEsp.ShowHp = Truthy(sh);
        if (Get("showName") is { } sn) BuiltinEsp.ShowName = Truthy(sn);
        if (Get("showDist") is { } sd) BuiltinEsp.ShowDist = Truthy(sd);
        if (Get("enemyColor") is { } ec && int.TryParse(ec, out var eci)) BuiltinEsp.EnemyColor = Color.FromArgb(eci);
        if (Get("teamColor") is { } tc && int.TryParse(tc, out var tci)) BuiltinEsp.TeamColor = Color.FromArgb(tci);
        if (Get("aimDrawFov") is { } df) BuiltinEsp.AimDrawFov = Truthy(df);
        if (Get("crosshair") is { } ch) BuiltinEsp.DrawCrosshair = Truthy(ch);
        if (Get("statusText") is { } st) BuiltinEsp.ShowStatus = Truthy(st);
        if (Get("lang") is { } lg && (lg == "th" || lg == "en")) I18n.Lang = lg;
        if (Get("hideLockLabel") is { } hl) BuiltinEsp.AimHideLockIndicator = Truthy(hl);
        if (Get("itemBoostReloadOn") is { } ron) BuiltinEsp.ItemReloadOn = Truthy(ron);
        if (Get("itemBoostSwapOn") is { } won) BuiltinEsp.ItemSwapOn = Truthy(won);
        // mobileSpoof intentionally NOT loaded — bypass hidden for release
        MobileSpoofOn = false;
        float ItemPct(string k, float dflt) =>
            Get(k) is { } v && float.TryParse(v, out var pv) ? Math.Clamp(pv, 0f, 90f) / 100f : dflt;
        BuiltinEsp.ItemReload = ItemPct("itemBoostReload", BuiltinEsp.ItemReload);
        BuiltinEsp.ItemSwap = ItemPct("itemBoostSwap", BuiltinEsp.ItemSwap);
        if (Get("showTeam") is { } stt) BuiltinEsp.ShowTeam = Truthy(stt);
        // licenseKey is never loaded from config — session-only, gate runs every launch
        if (Get("licenseServer") is { } ls && !string.IsNullOrWhiteSpace(ls)) LicenseServer = ls;
        if (Get("browserPath") is { } bp) BrowserPath = bp ?? "";
        if (Get("aimVisibleOnly") is { } vo) BuiltinEsp.AimVisibleOnly = Truthy(vo);
        if (Get("aimHold") is { } ah) BuiltinEsp.AimHold = Truthy(ah);
        if (Get("aimHoldKey") is { } hk && !string.IsNullOrWhiteSpace(hk)) BuiltinEsp.AimHoldKey = hk;
        if (Get("aimBone") is { } ab && !string.IsNullOrWhiteSpace(ab)) BuiltinEsp.AimBone = ab;
        if (Get("aimBlock") is { } ablk) BuiltinEsp.AimBlock = ablk;
        if (Get("aimPredictMs") is { } ap && float.TryParse(ap, out var apf)) BuiltinEsp.AimPredictMs = Math.Clamp(apf, 0, 250);
        if (Get("aimTrack") is { } at && float.TryParse(at, out var atf)) BuiltinEsp.AimTrack = Math.Clamp(atf, 0, 1.5f);
        BuiltinEsp.AimFovMode = BuiltinEsp.AimFovMode == "deg" ? "deg" : "px";
    }

    public static void LoadConfigFile()
    {
        try
        {
            string path = Path.Combine(AppContext.BaseDirectory, "config.json");
            if (!File.Exists(path)) return;
            using var doc = JsonDocument.Parse(File.ReadAllText(path));
            if (doc.RootElement.ValueKind == JsonValueKind.Object) ApplyConfig(doc.RootElement);
        }
        catch (Exception e) { Log("config: " + e.Message); }
    }

    public static LicenseResult ActivateLicense(string key)
    {
        LicenseKey = key?.Trim() ?? "";
        var r = LicenseClient.Activate(LicenseServer, LicenseKey);
        if (r.Ok)
        {
            string exp = r.ExpiresLocal?.ToString("yyyy-MM-dd HH:mm") ?? "?";
            LicenseStatus = $"active · {r.Plan} · ถึง {exp}";
        }
        else LicenseStatus = r.Reason;
        Log("license: " + LicenseStatus + " (hwid " + LicenseClient.Hwid()[..12] + "…)");
        SaveConfig();
        return r;
    }

    /// <summary>Server key when present, else the local license.dat, else trial.</summary>
    public static bool CheckLicense(out string message)
    {        if (!string.IsNullOrWhiteSpace(LicenseKey))
        {
            var r = LicenseClient.Activate(LicenseServer, LicenseKey);
            LicenseStatus = r.Ok
                ? $"active · {r.Plan} · ถึง {r.ExpiresLocal:yyyy-MM-dd HH:mm}"
                : r.Reason;
            message = LicenseStatus;
            return r.Ok;
        }

        string path = Path.Combine(AppContext.BaseDirectory, "license.dat");
        if (LicenseGate.Verify(path, out string err))
        {
            LicenseStatus = "license.dat ok";
            message = LicenseStatus;
            return true;
        }
        LicenseStatus = "trial (" + err + ")";
        message = LicenseStatus;
        return false;
    }

    static long _lastLicCheck;

    /// <summary>Re-check the server key every 5 minutes; lock features if it fails.</summary>
    public static void RevalidateIfDue()
    {
        if (string.IsNullOrWhiteSpace(LicenseKey)) return;
        long now = Environment.TickCount64;
        if (now - _lastLicCheck < 300_000) return;
        _lastLicCheck = now;
        var r = LicenseClient.Activate(LicenseServer, LicenseKey);
        if (!r.Ok)
        {
            FeaturesLocked = true;
            BuiltinEsp.EspOn = false;
            BuiltinEsp.AimOn = false;
            LicenseStatus = r.Reason;
            Log("license: revalidation failed (" + r.Reason + ") — features locked");
        }
    }

    public static void CreateTray()
    {
        if (_tray != null) return;
        var menu = new ContextMenuStrip();
        menu.Items.Add("Settings (F8)", null, (_, _) => OpenSettings());
        menu.Items.Add("Toggle ESP", null, (_, _) => BuiltinEsp.EspOn = !BuiltinEsp.EspOn);
        menu.Items.Add("Toggle aim (F9)", null, (_, _) => BuiltinEsp.AimOn = !BuiltinEsp.AimOn);
        menu.Items.Add("Panic hide (F10)", null, (_, _) => { BuiltinEsp.EspOn = false; BuiltinEsp.AimOn = false; SetOverlayVisible(false); });
        menu.Items.Add(new ToolStripSeparator());

        var clean = new ToolStripMenuItem(I18n.L("1-Click Clean", "1-Click Clean"));
        clean.Click += (_, _) => RunClean("all", true);
        menu.Items.Add(clean);
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add(I18n.L("ออกเกม + ปิดโปรแกรม (Exit & Close Game)", "Exit & Close Game"), null, (_, _) => ExitAndCloseGame());
        menu.Items.Add("Exit", null, (_, _) => RequestExit());
        _tray = new NotifyIcon
        {
            Icon = SystemIcons.Application,
            Text = I18n.Brand,
            Visible = true,
            ContextMenuStrip = menu
        };
        _tray.DoubleClick += (_, _) => OpenSettings();
        Log("tray: ready");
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

    public static void Log(string msg)    {
        string line = DateTime.Now.ToString("HH:mm:ss.fff") + "  " + msg;
        lock (_logLock)
        {
            try { Console.WriteLine(line); } catch { }
            try { File.AppendAllText(_logPath, line + Environment.NewLine); } catch { }
        }
    }

    [STAThread]
    static void Main(string[] args)
    {
        Log("PBStealth v" + Version);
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
    }

    [STAThread]
    static void LegacyMain(string[] args)
    {
        BrowserCloser = CloseGameBrowser;
        LoadConfigFile();
        Application.SetHighDpiMode(HighDpiMode.PerMonitorV2);
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);


        if (args.Length >= 2 && args[0] == "--selftest")
        {
            string src = File.ReadAllText(args[1]);
            string patched = GuardPatcher.PatchGuard(src, out bool allow);
            string outp = patched == null
                ? "FAIL: host flag not found"
                : "OK: " + src.Length + " -> " + patched.Length + " bytes, allowlist=" + allow +
                  "\nallow: " + patched.Contains("(?:__pb.*|") +
                  "\nhost : " + patched.Contains("=!0,j0=");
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

        if (args.Length >= 3 && args[0] == "--windowtest")
        {
            int w = int.Parse(args[1]), h = int.Parse(args[2]);
            bool ok = WindowMap.Resolve(w, h, out var ox, out var oy, out var sx, out var sy);
            File.WriteAllText(Path.Combine(AppContext.BaseDirectory, "windowtest.txt"),
                $"ok={ok} ox={ox} oy={oy} sx={sx} sy={sy} debug={WindowMap.Debug}");
            return;
        }

        // License gate runs on EVERY launch — the key is never persisted, so the
        // activation window (key + browser picker) always shows first.
        // (CLI test modes above are exempt.)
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

        string url = "https://shootingpoint.xyz/";
        _gameUrl = url;
        int port = 9222;
        string browser = !string.IsNullOrWhiteSpace(BrowserPath) && File.Exists(BrowserPath) ? BrowserPath : null;
        string profile = Path.Combine(Path.GetTempPath(), "pbstealth-profile");
        bool attach = false, noFetch = false, mobile = false, openSettings = false, noNav = false;
        string ua = null;
        string cleanAction = null;
        string pluginsDir = Path.Combine(AppContext.BaseDirectory, "plugins");

        for (int i = 0; i < args.Length; i++)
        {
            switch (args[i])
            {
                case "--url": url = args[++i]; break;
                case "--port": port = int.Parse(args[++i]); break;
                case "--browser": browser = args[++i]; break;
                case "--profile": profile = args[++i]; break;
                case "--attach": attach = true; break;
                case "--no-fetch": noFetch = true; break;
                case "--mobile": mobile = true; break;
                case "--ua": ua = args[++i]; break;
                case "--plugins": pluginsDir = args[++i]; break;
                case "--settings": openSettings = true; break;
                case "--no-nav": noNav = true; break;
                case "--clean": cleanAction = args[++i]; break;
            }
        }

        ProfileDir = profile;

        _config = LoadConfig(Path.Combine(AppContext.BaseDirectory, "config.json"));
        ApplyConfig(JsonSerializer.SerializeToElement(_config));

        if (cleanAction != null)
        {
            string msg = Cleaner.Report(cleanAction);
            try { File.WriteAllText(Path.Combine(AppContext.BaseDirectory, "clean.txt"), msg); } catch { }
            Console.WriteLine(msg);
            return;
        }

        bool firstInstance;
        _single = new Mutex(true, "PBStealth.SingleInstance", out firstInstance);
        if (!firstInstance)
        {
            MessageBox.Show("PBStealth is already running. Use the tray icon to open it.", I18n.Brand, MessageBoxButtons.OK, MessageBoxIcon.Information);
            return;
        }

        _overlay = new Overlay();
        if (_config.TryGetValue("overlay", out var ov) && !Truthy(ov)) _overlay.DrawEnabled = false;        _input = new NativeInput();
        _plugins = new PluginManager(Log);

        _overlay.Hotkey += id =>
        {
            switch (id)
            {
                case 1: ToggleSettings(); break;
                case 2: BuiltinEsp.AimOn = !BuiltinEsp.AimOn; Log("aim " + (BuiltinEsp.AimOn ? "ON" : "OFF")); break;
                case 3: BuiltinEsp.EspOn = false; BuiltinEsp.AimOn = false; _overlay.DrawEnabled = false; Log("panic"); break;
                case 4: Log("exit"); RequestExit(); break;
                case 5: ToggleSettings(); break;
                case 6: _overlay.DrawEnabled = !_overlay.DrawEnabled; Log("overlay " + (_overlay.DrawEnabled ? "on" : "off")); break;
            }
        };

        try
        {
            if (FeaturesLocked) throw new InvalidOperationException("license required");
            if (!attach)
            {
                LaunchBrowser(browser, port, profile, mobile, ua);
                WaitForPort(port, 25000);
            }

            var targets = CdpClient.ListTargetsAsync(port).GetAwaiter().GetResult();
            var page = targets.FirstOrDefault(t => t.Type == "page" && !string.IsNullOrEmpty(t.WebSocketUrl))
                       ?? targets.FirstOrDefault(t => !string.IsNullOrEmpty(t.WebSocketUrl));
            if (page == null) throw new Exception("no CDP page target on port " + port);

            _cdp = new CdpClient();
            _cdp.Log += Log;
            _cdp.ConnectAsync(page.WebSocketUrl).GetAwaiter().GetResult();
            Log("cdp attached: " + page.Url);
            PageEval = js => _cdp.EvalAsync(js, 6000).GetAwaiter().GetResult();
            _mobileChecked = false;      // fresh attach → re-run the spoof consistency check
            MobileSpoofStatus = "";

            // mobile emulation must be armed BEFORE Page.navigate (doc §2.2)
            if (MobileSpoofOn)
            {
                try
                {
                    MobileSpoof.CaptureBaseline(_cdp, Log);
                    MobileSpoof.Apply(_cdp, Log);
                    MobileSpoof.ArmNewDocument(_cdp, Log);
                    MobileSpoof.CleanDeviceFlags(_cdp, Log);
                    url = MobileSpoof.WithTouch(url);   // the game's own touch-mode param (doc §4)
                }
                catch (Exception e) { Log("mobile spoof: apply failed: " + e.Message); }
            }

            if (!noFetch)
            {
                var gp = new GuardPatcher(_cdp, Log);
                gp.EnableAsync().GetAwaiter().GetResult();
            }

            if (!noNav && !string.IsNullOrEmpty(url))
            {
                var msg = _cdp.CommandAsync("Page.navigate", new { url }).GetAwaiter().GetResult();
                Log("navigate -> " + url);
            }
        }
        catch (Exception e)
        {
            Log("startup failed: " + e.Message);
        }

        _plugins.LoadAll(pluginsDir);

        var prober = Task.Run(ProbeLoop);

        CreateTray();
        if (openSettings) OpenSettings();

        Application.Run(_overlay);

        _cts.Cancel();
        try { if (_tray != null) { _tray.Visible = false; _tray.Dispose(); } } catch { }
        try { _plugins.Dispose(); } catch { }
        try { _cdp?.Dispose(); } catch { }
    }

    static void ProbeLoop()
    {
        var eval = new Func<string, string>(js =>
        {
            if (_cdp == null || !_cdp.Connected) throw new InvalidOperationException("cdp down");
            return _cdp.EvalAsync(js, 1500).GetAwaiter().GetResult();
        });

        bool inited = false;
        while (!_cts.IsCancellationRequested)
        {
            RevalidateIfDue();
            Snapshot snap;
            try
            {
                string json = null;
                try { json = eval(Probe.Js); } catch { }
                snap = Probe.Parse(json);
            }
            catch (Exception e)
            {
                snap = new Snapshot { Ok = false, Why = e.Message };
            }

            Status = snap.Ok
                ? $"state ok · actors {snap.Actors.Count} · view {snap.W}x{snap.H} @{snap.Dpr:0.##}"
                : "waiting: " + (snap.Why ?? "no state");

            if (snap.Ok && WindowMap.Resolve(snap.W, snap.H, out var wx, out var wy, out var wsx, out var wsy))
            {
                snap.Ox = wx; snap.Oy = wy; snap.ScaleX = wsx; snap.ScaleY = wsy;
                var dbg = WindowMap.Debug;
                if (dbg != _lastWinMap) { _lastWinMap = dbg; Log("window map: " + dbg); }
            }

            var frame = new FrameOverlay();
            var host = new Host(eval, frame, _input, _config, Log) { Snapshot = snap };

            if (!inited)
            {
                _plugins.Init(host);
                inited = true;
            }

            try
            {
                if (BuiltinEsp.AimOn && snap.Ok && !Program.FeaturesLocked && AimHeldNow())
                {
                    try
                    {
                        long nowMs = Environment.TickCount64;
                        float dtMs = _lastAimTick == 0 ? 16f : Math.Clamp((float)(nowMs - _lastAimTick), 1f, 50f);
                        _lastAimTick = nowMs;
                        string prefer = Environment.TickCount64 - BuiltinEsp.AimLockAt < 500 ? BuiltinEsp.AimLockId : "";
                        if (snap.CamFov > 1f && snap.CamFov > BuiltinEsp.AimBaseFov)
                            BuiltinEsp.AimBaseFov = Math.Min(120f, snap.CamFov);
                        var ar = Probe.ParseAim(eval(Probe.AimJs(BuiltinEsp.ActiveFov, BuiltinEsp.AimSmooth, snap.ScaleX, dtMs, BuiltinEsp.AimVisibleOnly, prefer, BuiltinEsp.AimBone, BuiltinEsp.AimBlock, BuiltinEsp.AimFovMode, BuiltinEsp.AimBaseFov, (int)BuiltinEsp.AimPredictMs, BuiltinEsp.AimTrack, AimHistoryJson())));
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
                BuiltinEsp.Render(host, snap);
                _plugins.Frame(host);
            }
            catch (Exception e) { Log("frame: " + e.Message); }

            _overlay.PushShapes(frame.Shapes);

            /* one-time mobile-spoof consistency check once the game is up */
            if (MobileSpoofOn && !_mobileChecked && snap.Ok)
            {
                _mobileChecked = true;
                try
                {
                    var mc = MobileSpoof.ParseCheck(Program.PageEval(MobileSpoof.CheckJs));
                    MobileSpoofStatus = MobileSpoof.Verdict(mc);
                    Log("mobile spoof: " + MobileSpoofStatus);
                }
                catch (Exception e) { MobileSpoofStatus = "check failed: " + e.Message; Log("mobile spoof: " + MobileSpoofStatus); }
            }

            /* item boost: re-apply the instance-level ability writes every 500 ms
               (weapon objects are recreated on respawn / swap) */
            if ((BuiltinEsp.ItemReloadOn || BuiltinEsp.ItemSwapOn) && snap.Ok && Program.PageEval != null &&
                Environment.TickCount64 - _lastItemBoost > 500)
            {
                _lastItemBoost = Environment.TickCount64;
                try { Program.PageEval(Probe.ItemBoostJs(BuiltinEsp.ItemReloadOn ? BuiltinEsp.ItemReload : 0f, BuiltinEsp.ItemSwapOn ? BuiltinEsp.ItemSwap : 0f, null)); } catch { }
            }

            Thread.Sleep(snap.Ok ? 16 : 300);
        }
    }

    static Dictionary<string, string> LoadConfig(string path)
    {
        var d = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        try
        {
            if (!File.Exists(path)) return d;
            using var doc = JsonDocument.Parse(File.ReadAllText(path));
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

        string mob = "--user-agent=\"Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36\"";
        if (!string.IsNullOrEmpty(ua)) mob = "--user-agent=\"" + ua + "\"";

        string arguments =
            $"--remote-debugging-port={port} --remote-allow-origins=* " +
            $"--user-data-dir=\"{profile}\" --no-first-run --no-default-browser-check " +
            "--disable-blink-features=AutomationControlled " +
            (mobile ? mob + " --touch-events=enabled " : "") +
            "--new-window about:blank";

        Log("launch: " + exe);
        Process.Start(new ProcessStartInfo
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

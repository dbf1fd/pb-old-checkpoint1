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

    /// <summary>Per-user app data folder: keeps config/log out of the exe folder
    /// where a customer would notice them. Hidden at the filesystem level too.</summary>
    public static string DataDir { get; } = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "PBStealth");

    public static string ConfigPath => Path.Combine(DataDir, "config.json");

    static string _logPath = Path.Combine(DataDir, "PBStealth.log");
    static bool _logHidden;
    static CdpClient _cdp;
    static readonly CancellationTokenSource _cts = new();
    static Overlay _overlay;
    static GameHost _gameHost;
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
    static long _lastAssist;
    static int _aimOkN, _aimMissN, _aimBlockedN, _aimErrN;   // 5-second aim summary
    static bool _trigDown;
    static long _trigUpAt;
    static long _trigNextTap;

    public static string Status { get; private set; } = "starting";
    public const string Version = "0.8.25";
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
    public static string BrowserPath = "";
    public static bool MobileBypass = false;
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

    static int _browserCloseSent;

    public static void RequestExit()
    {
        ReleaseTrigger();
        SaveConfig();
        _exiting = true;
        _cts.Cancel();
        try { BrowserCloser?.Invoke(); } catch { }
        try { if (BrowserProcess != null && !BrowserProcess.HasExited) BrowserProcess.Kill(entireProcessTree: true); } catch { }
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
                ["overlay"] = _overlay?.DrawEnabled ?? true
            };
            /* clearing the attributes first: a Hidden/ReadOnly leftover makes
               File.WriteAllText fail with "Access to the path is denied" */
            try { if (File.Exists(ConfigPath)) File.SetAttributes(ConfigPath, FileAttributes.Normal); } catch { }
            File.WriteAllText(ConfigPath,
                JsonSerializer.Serialize(d, new JsonSerializerOptions { WriteIndented = true }));
            try { File.SetAttributes(ConfigPath, FileAttributes.Hidden); } catch { }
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
                if (string.IsNullOrEmpty(_mobileScriptId))
                {
                    var res = cdp.CommandAsync("Page.addScriptToEvaluateOnNewDocument",
                        new { source = Probe.MobileSpoofJs }, 4000).GetAwaiter().GetResult();
                    try { _mobileScriptId = res.GetProperty("result").GetProperty("identifier").GetString(); }
                    catch { _mobileScriptId = "?"; }
                }
                try { cdp.CommandAsync("Emulation.setTouchEmulationEnabled", new { enabled = true, maxTouchPoints = 5 }, 4000).GetAwaiter().GetResult(); } catch { }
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
        Log("mobile bypass: " + (on ? "ON" : "OFF") + " — reloading game page");
        Task.Run(() =>
        {
            try
            {
                ApplyMobileBypass(on);
                var cdp = _cdp;
                if (cdp != null && cdp.Connected)
                {
                    try { cdp.CommandAsync("Page.reload", new { ignoreCache = true }, 4000).GetAwaiter().GetResult(); }
                    catch (Exception e) { Log("mobile bypass: reload failed: " + e.Message); }
                }
                Log("mobile bypass: " + (on ? "armed" : "disarmed") + " and reloaded");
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
            _ => "VK" + vk,
        };
    }

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    static extern short GetAsyncKeyState(int vk);

    public static bool KeyHeld(int vk)
    {
        if (vk == 0) return false;
        /* GetAsyncKeyState covers left/right/middle; only the side buttons need
           the hook, so keep the common path cheap and hook-free */
        if (vk == 0x05 || vk == 0x06)
        {
            MouseWatch.Start();
            return MouseWatch.IsDown(vk == 0x05 ? 3 : 4);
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

    static void ReleaseTrigger()
    {
        if (!_trigDown) { _trigNextTap = 0; return; }
        _trigDown = false;
        _trigNextTap = 0;
        try { _input?.LeftUp(); } catch { }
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
        float ItemPct(string k, float dflt) =>
            Get(k) is { } v && float.TryParse(v, out var pv) ? Math.Clamp(pv, 0f, 90f) / 100f : dflt;
        BuiltinEsp.ItemReload = ItemPct("itemBoostReload", BuiltinEsp.ItemReload);
        BuiltinEsp.ItemSwap = ItemPct("itemBoostSwap", BuiltinEsp.ItemSwap);
        if (Get("noRecoilOn") is { } nron) BuiltinEsp.NoRecoilOn = Truthy(nron);
        if (Get("noSpreadOn") is { } nson) BuiltinEsp.NoSpreadOn = Truthy(nson);
        float Pct100(string k, float dflt) =>
            Get(k) is { } v && float.TryParse(v, out var pv) ? Math.Clamp(pv, 0f, 100f) / 100f : dflt;
        BuiltinEsp.NoRecoilLevel = Pct100("noRecoil", BuiltinEsp.NoRecoilLevel);
        BuiltinEsp.NoSpreadLevel = Pct100("noSpread", BuiltinEsp.NoSpreadLevel);
        if (Get("showTeam") is { } stt) BuiltinEsp.ShowTeam = Truthy(stt);
        // licenseKey is never loaded from config — session-only, gate runs every launch
        if (Get("licenseServer") is { } ls && !string.IsNullOrWhiteSpace(ls)) LicenseServer = ls;
        if (Get("browserPath") is { } bp) BrowserPath = bp ?? "";
        if (Get("mobileBypass") is { } mb) MobileBypass = Truthy(mb);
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
        BuiltinEsp.AimFovMode = BuiltinEsp.AimFovMode == "deg" ? "deg" : "px";
    }

    public static void LoadConfigFile()
    {
        EnsureDataDir();
        try
        {
            string path = ConfigPath;
            if (!File.Exists(path)) return;
            using var doc = JsonDocument.Parse(File.ReadAllText(path));
            if (doc.RootElement.ValueKind == JsonValueKind.Object) ApplyConfig(doc.RootElement);
        }
        catch (Exception e) { Log("config: " + e.Message); }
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
        try { ReleaseTrigger(); } catch { }
    }

    static long _lastLicCheck;
    /// <summary>Last successful activation, so CheckLicense does not re-hit the
    /// server seconds after the gate already activated.</summary>
    static (long Tick, string Message)? _lastLicOk;

    /// <summary>Remember a fresh server confirmation so the follow-up
    /// CheckLicense call reuses it instead of activating a second time.</summary>
    public static void NoteLicenseOk(string status) => _lastLicOk = (Environment.TickCount64, status);

    /// <summary>Re-check the server key every 5 minutes; lock features if it fails.</summary>
    public static void RevalidateIfDue()
    {
        if (string.IsNullOrWhiteSpace(LicenseKey))
        {
            if (!TrialMode) LockFeatures();
            return;
        }
        long now = Environment.TickCount64;
        if (now - _lastLicCheck < 60_000) return;
        _lastLicCheck = now;
        /* /heartbeat, not /activate: a periodic /activate logged activate_ok to
           Discord every 5 minutes while the customer was playing */
        bool ok = LicenseClient.Heartbeat(LicenseServer, LicenseKey);
        if (!ok)
        {
            LockFeatures();
            LicenseStatus = "revalidation failed";
            Log("license: revalidation failed - features locked");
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
        menu.Items.Add(I18n.L("ตรวจสอบอัปเดต", "Check for updates"), null, (_, _) => UpdateService.CheckManual());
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

    /// <summary>Close the embedded WebView2 host (or attached browser over CDP).</summary>
    static void CloseGameBrowser()
    {
        if (Interlocked.Exchange(ref _browserCloseSent, 1) == 1) return;
        var host = _gameHost;
        if (host != null && !host.IsDisposed)
        {
            try
            {
                if (host.InvokeRequired) host.BeginInvoke(new Action(() => { try { host.Close(); } catch { } }));
                else host.Close();
                Log("game host: close sent");
            }
            catch { try { host.Close(); } catch { } }
            return;
        }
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

    /// <summary>Create the data folder (hidden) and migrate files an older build
    /// left next to the exe.</summary>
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

        foreach (var name in new[] { "config.json", "PBStealth.log" })
        {
            try
            {
                string oldPath = Path.Combine(AppContext.BaseDirectory, name);
                string newPath = Path.Combine(DataDir, name);
                if (File.Exists(oldPath) && !File.Exists(newPath))
                {
                    File.Move(oldPath, newPath);
                    File.SetAttributes(newPath, FileAttributes.Hidden);
                }
            }
            catch { }
        }
    }

    public static void Log(string msg)    {
        string line = DateTime.Now.ToString("HH:mm:ss.fff") + "  " + msg;
        lock (_logLock)
        {
            try { Console.WriteLine(line); } catch { }
            try
            {
                File.AppendAllText(_logPath, line + Environment.NewLine);
                if (!_logHidden) { File.SetAttributes(_logPath, FileAttributes.Hidden); _logHidden = true; }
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
        try
        {
            Log("PBStealth v" + Version);
            AntiTamper.Start();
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
        finally
        {
            timeEndPeriod(1);
        }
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

        /* rollout control: a release the maintainer marks as required gates play,
           so nobody is left running a build the current guard breaks. Offline or
           a worker error must never lock customers out, so this fails open. */
        if (LicenseClient.MinVersion(LicenseServer, 4000) is { } minVer && Outdated(minVer, out string currentVer))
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
        if (GuardPolicy.Outdated(out string policyMin))
        {
            Log("guard policy: BLOCKED app " + Version + " requires " + policyMin);
            using var policyNotice = new NoticeForm(
                I18n.L("ต้องอัปเดตโปรแกรมก่อนเข้าเล่น", "Please update before playing"),
                I18n.L($"นโยบาย guard ล่าสุดต้องใช้เวอร์ชัน {policyMin} ขึ้นไป\nกรุณาอัปเดตโปรแกรมแล้วเข้าใหม่",
                       $"The latest guard policy requires app {policyMin} or newer.\nPlease update and relaunch."),
                $"{I18n.BrandVersion} → {policyMin}");
            policyNotice.ShowDialog();
            return;
        }

        string url = "https://shootingpoint.xyz/";
        _gameUrl = url;
        int port = 9222;
        bool portExplicit = false;
        string browser = !string.IsNullOrWhiteSpace(BrowserPath) && File.Exists(BrowserPath) ? BrowserPath : null;
        string profile = Path.Combine(Path.GetTempPath(), "pbstealth-webview2");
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

        _config = LoadConfig(ConfigPath);
        ApplyConfig(JsonSerializer.SerializeToElement(_config));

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

        _overlay.Hotkey += id =>
        {
            switch (id)
            {
                case 1: ToggleSettings(); break;
                case 2: BuiltinEsp.AimOn = !BuiltinEsp.AimOn; Log("aim " + (BuiltinEsp.AimOn ? "ON" : "OFF")); break;
                case 3: BuiltinEsp.EspOn = false; BuiltinEsp.AimOn = false; BuiltinEsp.TriggerOn = false; ReleaseTrigger(); _overlay.DrawEnabled = false; Log("panic"); break;
                case 4: Log("exit"); RequestExit(); break;
                case 5: ToggleSettings(); break;
                case 6: _overlay.DrawEnabled = !_overlay.DrawEnabled; Log("overlay " + (_overlay.DrawEnabled ? "on" : "off")); break;
            }
        };

        _plugins.LoadAll(pluginsDir);

        if (!attach)
        {
            /* another app (LDPlayer adb, a debug browser) may occupy 9222;
               pick a free loopback port instead of silently failing CDP */
            if (!portExplicit)
            {
                int freePort = PickFreePort(port);
                if (freePort > 0 && freePort != port)
                {
                    Log("port " + port + " busy, using " + freePort);
                    port = freePort;
                }
            }
            _gameHost = new GameHost(port, profile);
        }

        var prober = Task.Run(ProbeLoop);
        var assist = Task.Run(AssistLoop);
        var cdpTask = Task.Run(() => StartCdp(port, attach, noFetch, mobile, url, noNav));

        CreateTray();
        if (openSettings) OpenSettings();
        _overlay.Shown += (_, _) => UpdateService.Start();

        Form mainForm = _overlay;
        if (_gameHost != null)
        {
            try { _overlay.Show(); } catch { }
            mainForm = _gameHost;
        }
        Application.Run(mainForm);

        _cts.Cancel();
        try { if (_overlay != null && !_overlay.IsDisposed) _overlay.Close(); } catch { }
        try { if (_tray != null) { _tray.Visible = false; _tray.Dispose(); } } catch { }
        try { _plugins.Dispose(); } catch { }
        try { _cdp?.Dispose(); } catch { }
    }

    /// <summary>Runs on a background thread once the WinForms message loop is alive:
    /// WebView2 CDP Page.navigate needs the UI pump, otherwise it deadlocks.</summary>
    static void StartCdp(int port, bool attach, bool noFetch, bool mobile, string url, bool noNav)
    {
        try
        {
            if (FeaturesLocked) throw new InvalidOperationException("license required");
            if (_gameHost != null)
            {
                if (!_gameHost.ReadySignal.Wait(20000) || !_gameHost.Ready ||
                    !string.IsNullOrEmpty(_gameHost.InitError) || _gameHost.IsDisposed)
                    throw new Exception("WebView2 init failed: " + (_gameHost?.InitError ?? "timeout"));
                WaitForPort(port, 25000);
            }

            var targets = CdpClient.ListTargetsAsync(port).GetAwaiter().GetResult();
            var pages = targets.Where(t => t.Type == "page" && !string.IsNullOrEmpty(t.WebSocketUrl)).ToList();
            var page = pages.FirstOrDefault(t => t.Url == "about:blank" || string.IsNullOrEmpty(t.Url))
                       ?? pages.FirstOrDefault()
                       ?? targets.FirstOrDefault(t => !string.IsNullOrEmpty(t.WebSocketUrl));
            if (page == null) throw new Exception("no CDP page target on port " + port);

            _cdp = new CdpClient();
            _cdp.Log += Log;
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
                var gp = new GuardPatcher(_cdp, Log);
                gp.EnableAsync().GetAwaiter().GetResult();
            }

            if (mobile)
            {
                try
                {
                    ApplyMobileBypass(true);
                    Log("mobile bypass: spoof armed");
                }
                catch (Exception e) { Log("mobile bypass: arm failed: " + e.Message); }
            }

            if (!noNav && !string.IsNullOrEmpty(url))
            {
                _cdp.CommandAsync("Page.navigate", new { url }).GetAwaiter().GetResult();
                Log("navigate -> " + url);
                try { _cdp.CommandAsync("Page.bringToFront", null, 1500).GetAwaiter().GetResult(); } catch { }
            }
        }
        catch (Exception e)
        {
            Log("startup failed: " + e.Message);
            var host = _gameHost;
            if (host == null) return;
            try
            {
                host.BeginInvoke(new Action(() =>
                {
                    try { MessageBox.Show("Game window failed: " + e.Message, I18n.Brand, MessageBoxButtons.OK, MessageBoxIcon.Error); } catch { }
                    RequestExit();
                }));
            }
            catch { }
        }
    }

    static string EvalCdp(string js)
    {
        if (_cdp == null || !_cdp.Connected) throw new InvalidOperationException("cdp down");
        return _cdp.EvalAsync(js, 1500).GetAwaiter().GetResult();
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
        var pace = Stopwatch.StartNew();
        while (!_cts.IsCancellationRequested)
        {
            pace.Restart();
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

            bool playing = snap.Ok && snap.Me != null;
            if (playing && !wasPlaying)
                _ = GuardPolicy.RefreshAsync(Log, 2000);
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

            _overlay.PushShapes(frame.Shapes);

            // 120 Hz probe cadence keeps boxes glued to the camera on fast turns.
            if (snap.Ok) PaceLoop(pace, 8.0);
            else Thread.Sleep(300);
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
            if (GuardGate.IsBlocked)
            {
                try { ReleaseTrigger(); } catch { }
                Thread.Sleep(100);
                continue;
            }

            try
            {
                long nowAimGate = Environment.TickCount64;
                if (BuiltinEsp.AimOn && snap.Ok && !Program.FeaturesLocked && AimHeldNow() &&
                    nowAimGate - lastAimEval >= 33)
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
                        var ar = Probe.ParseAim(EvalCdp(Probe.AimJs(BuiltinEsp.ActiveFov, BuiltinEsp.AimSmooth, snap.ScaleX, dtMs, BuiltinEsp.AimVisibleOnly, prefer, BuiltinEsp.AimBone, BuiltinEsp.AimBlock, BuiltinEsp.AimFovMode, BuiltinEsp.AimBaseFov, (int)BuiltinEsp.AimPredictMs, BuiltinEsp.AimTrack, AimHistoryJson())));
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
                bool wantFire = false;
                bool autoWeapon = false;
                try
                {
                    if (BuiltinEsp.TriggerOn && snap.Ok && !Program.FeaturesLocked &&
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
                            _trigNextTap = nowTrig + 22;
                        }
                    }
                    else if (nowTrig >= _trigNextTap)
                    {
                        try { _input.LeftDown(); _trigDown = true; _trigUpAt = nowTrig + 18; }
                        catch (Exception e) { Log("trigger: click: " + e.Message); }
                    }
                }
                else ReleaseTrigger();

                /* item boost: re-apply the instance-level ability writes every 500 ms
                   (weapon objects are recreated on respawn / swap) */
                if ((BuiltinEsp.ItemReloadOn || BuiltinEsp.ItemSwapOn) && snap.Ok && Program.PageEval != null &&
                    Environment.TickCount64 - _lastItemBoost > 500)
                {
                    _lastItemBoost = Environment.TickCount64;
                    try { Program.PageEval(Probe.ItemBoostJs(BuiltinEsp.ItemReloadOn ? BuiltinEsp.ItemReload : 0f, BuiltinEsp.ItemSwapOn ? BuiltinEsp.ItemSwap : 0f, null)); } catch { }
                }

                /* recoil/spread: instance shadows re-applied after respawn/weapon recreate */
                if ((BuiltinEsp.NoRecoilOn || BuiltinEsp.NoSpreadOn) && snap.Ok && Program.PageEval != null &&
                    Environment.TickCount64 - _lastAssist > 400)
                {
                    _lastAssist = Environment.TickCount64;
                    try { Program.PageEval(Probe.AssistJs(BuiltinEsp.NoRecoilOn, BuiltinEsp.NoRecoilLevel, BuiltinEsp.NoSpreadOn, BuiltinEsp.NoSpreadLevel)); } catch { }
                }
            }
            catch (Exception e) { Log("assist: " + e.Message); }

            bool active = BuiltinEsp.AimOn || BuiltinEsp.TriggerOn || BuiltinEsp.ItemReloadOn || BuiltinEsp.ItemSwapOn || BuiltinEsp.NoRecoilOn || BuiltinEsp.NoSpreadOn;
            if (active) PaceLoop(pace, 8.0);
            else Thread.Sleep(50);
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

        /* Dedicated chromeless game window (`--app`), max FPS flags. */
        string arguments =
            $"--app=about:blank --start-maximized --remote-debugging-port={port} --remote-allow-origins=* " +
            $"--user-data-dir=\"{profile}\" --no-first-run --no-default-browser-check " +
            "--disable-blink-features=AutomationControlled " +
            "--disable-session-crashed-bubble --hide-crash-restore-bubble --disable-restore-session-state " +
            "--ignore-gpu-blocklist --enable-gpu-rasterization --enable-zero-copy --enable-accelerated-2d-canvas " +
            "--disable-features=CalculateNativeWinOcclusion --disable-background-timer-throttling " +
            "--disable-renderer-backgrounding --disable-backgrounding-occluded-windows " +
            "--disable-gpu-vsync --disable-frame-rate-limit " +
            (mobile ? mob + " --touch-events=enabled " : "");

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
        return BrowserLocator.PickBest().Path;
    }

    static int PickFreePort(int start)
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

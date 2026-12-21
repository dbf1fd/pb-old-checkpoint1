using System.Security.Cryptography;
using System.Text;

namespace PBStealth;

/// <summary>
/// Built-in guard pin (fallback) + signed hot-pin policy. Every launch / guard
/// request compares the served bundle against the active pin: a mismatch means
/// the anti-cheat changed and our patch assumptions may no longer hold, so play
/// is refused until a new build or a signed policy is approved.
/// </summary>
internal static class GuardGate
{
    public const string ExpectedFile = "pb-guard-hF8O43YM.js";
    public const string ExpectedSha256 = "aeddb0effbc994ee4cf5ee9c9acff8089fb5b2a4286887b4cadf68194eae73e2";

    static int _blocked;
    static volatile string _loadedFile = "";
    static volatile string _loadedSha = "";

    public static string ActiveFile => GuardPolicy.Active?.File ?? ExpectedFile;
    public static string ActiveSha256 => GuardPolicy.Active?.Sha256 ?? ExpectedSha256;
    public static string LoadedFile => _loadedFile;
    public static string LoadedSha => _loadedSha;

    /// <summary>Customer-visible one-liner drawn by the overlay status text.</summary>
    public static string Status = "";

    /// <summary>Set once the served bundle matched the active pin; ScanForm waits on it.</summary>
    public static volatile bool Passed;
    public static bool IsBlocked => Volatile.Read(ref _blocked) == 1;

    public static string Sha256(string body) =>
        Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(body))).ToLowerInvariant();

    public static bool Matches(string fileName, string body) =>
        string.Equals(fileName, ActiveFile, StringComparison.OrdinalIgnoreCase)
        && string.Equals(Sha256(body), ActiveSha256, StringComparison.OrdinalIgnoreCase);

    public static void MarkChecking() =>
        Status = I18n.L("กำลังตรวจสอบ guard…", "checking guard…");

    public static void MarkOk(string fileName, string sha)
    {
        _loadedFile = fileName;
        _loadedSha = sha;
        Status = I18n.L("guard ผ่าน · ", "guard ok · ") + fileName.Replace(".js", "") + " · " + sha[..8];
        Passed = true;
    }

    /// <summary>
    /// Called on each game tick while the page is alive. If the active policy
    /// moved to a new guard while the loaded page still runs an older guard and
    /// the user is in play, notify and stop immediately.
    /// </summary>
    public static void MonitorLoaded(bool playing, Action<string> log)
    {
        if (IsBlocked) return;
        if (GuardPolicy.Outdated(out string required))
        {
            log("guard monitor: policy requires app " + required + " (current " + Program.Version + ")");
            Block("pb-guard (policy min_app)", _loadedSha, log);
            return;
        }
        if (!Passed) return;
        var p = GuardPolicy.Active;
        if (p == null) return;
        bool mismatch = !string.Equals(_loadedFile, p.File, StringComparison.OrdinalIgnoreCase)
                        || !string.Equals(_loadedSha, p.Sha256, StringComparison.OrdinalIgnoreCase);
        if (mismatch && playing)
        {
            log($"guard monitor: loaded {_loadedFile} ({Short(_loadedSha)}) != policy {p.File} ({Short(p.Sha256)}) - stopping play");
            Block(_loadedFile, _loadedSha, log);
        }
    }

    /// <summary>Refuse play: notify the maintainer, tell the user, stop features, close browser.</summary>
    public static void Block(string fileName, string actual, Action<string> log)
    {
        if (Interlocked.Exchange(ref _blocked, 1) == 1) return;

        try { Program.LockFeatures(); } catch { }
        log($"guard gate: BLOCKED {fileName} sha={Short(actual)} expected={ActiveFile} {Short(ActiveSha256)}");
        Status = I18n.L("guard เปลี่ยน — หยุดชั่วคราว", "guard changed — paused");
        Task.Run(() => Report(fileName, actual, log));

        void Show()
        {
            try
            {
                using var notice = new NoticeForm(
                    I18n.L("ตัวตรวจของเกม (guard) มีอัปเดต",
                           "The game's anti-cheat (guard) was updated"),
                    I18n.L("ระบบหยุดให้บริการชั่วคราวเพื่อตรวจความปลอดภัย\nกรุณาอย่าเพิ่งเล่น และรอประกาศอัปเดตจากแอดมิน",
                           "Play is paused until we verify the new build.\nPlease do not play yet — wait for an admin update."),
                    $"{fileName}\nsha256 {Short(actual)}…\nexpected {ActiveFile} {Short(ActiveSha256)}…");
                notice.ShowDialog();
            }
            catch (Exception e) { log("notice: " + e.Message); }

            try { Program.BrowserCloser?.Invoke(); } catch { }
            Program.RequestExit();
        }

        var ui = Program.UiContext;
        if (ui != null) { ui.Post(_ => Show(), null); return; }
        try
        {
            var form = Program.OverlayForm;
            if (form != null && form.IsHandleCreated) { form.BeginInvoke((Action)Show); return; }
        }
        catch { }
        Show();
    }

    static void Report(string fileName, string actual, Action<string> log)
    {
        try
        {
            LicenseClient.ReportGuard(Program.LicenseServer, Program.LicenseKey, fileName, actual, 5000);
            log("guard gate: report sent");
        }
        catch (Exception e) { log("guard gate: report failed: " + e.Message); }
    }

    /// <summary>First 12 chars of whatever we got — the timeout path has no hash at all.</summary>
    static string Short(string value) =>
        string.IsNullOrEmpty(value) ? "-" : value.Length <= 12 ? value : value[..12];
}

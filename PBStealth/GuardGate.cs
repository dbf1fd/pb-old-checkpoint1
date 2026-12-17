using System.Security.Cryptography;
using System.Text;

namespace PBStealth;

/// <summary>
/// Compile-time pin of the guard bundle we have audited. Every launch compares
/// the served bundle against it: a mismatch means the anti-cheat changed and our
/// patch assumptions may no longer hold, so play is refused until a new build
/// ships with a fresh pin.
///
/// Update with: node scripts/pin-guard.mjs  (fetches through CDP and rewrites
/// the two constants below).
/// </summary>
internal static class GuardGate
{
    public const string ExpectedFile = "pb-guard-BcmuzLal.js";
    public const string ExpectedSha256 = "b22be3df3262ef337c5f10d740a6aceb4aa3669a43f840d49ffd9707b3efd864";

    static int _blocked;

    /// <summary>Customer-visible one-liner drawn by the overlay status text.</summary>
    public static string Status = "";

    /// <summary>Set once the served bundle matched the pin; ScanForm waits on it.</summary>
    public static volatile bool Passed;
    public static bool IsBlocked => Volatile.Read(ref _blocked) == 1;

    public static string Sha256(string body) =>
        Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(body))).ToLowerInvariant();

    public static bool Matches(string fileName, string body) =>
        string.Equals(fileName, ExpectedFile, StringComparison.OrdinalIgnoreCase)
        && string.Equals(Sha256(body), ExpectedSha256, StringComparison.OrdinalIgnoreCase);

    public static void MarkChecking() =>
        Status = I18n.L("กำลังตรวจสอบ guard…", "checking guard…");

    public static void MarkOk(string fileName, string sha)
    {
        Status = I18n.L("guard ผ่าน · ", "guard ok · ") + fileName.Replace(".js", "") + " · " + sha[..8];
        Passed = true;
    }

    /// <summary>Refuse play: notify the maintainer, tell the user, close the browser.</summary>
    public static void Block(string fileName, string actual, Action<string> log)
    {
        if (Interlocked.Exchange(ref _blocked, 1) == 1) return;

        log($"guard gate: BLOCKED {fileName} sha={Short(actual)} expected={Short(ExpectedSha256)}");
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
                    $"{fileName}\nsha256 {Short(actual)}…");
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

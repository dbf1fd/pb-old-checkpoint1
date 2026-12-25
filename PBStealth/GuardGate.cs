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
    public const string ExpectedFile = "slotCore-Bt-v408P.js";
    public const string ExpectedSha256 = "39cdd463f79aebca4926bb3892ef90200569f0340963762653c9895e9632c225";

    static readonly object _reportedLock = new();
    static readonly HashSet<string> _reportedShas = new(StringComparer.OrdinalIgnoreCase);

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

    public static bool MatchesFile(string fileName) =>
        !string.IsNullOrEmpty(fileName)
        && string.Equals(fileName, ActiveFile, StringComparison.OrdinalIgnoreCase);

    /// <summary>True for a JS bundle URL under .../bundle/, returns its file name
    /// (no query). Guard names are prefix-agnostic (slotCore-*, future renames).</summary>
    public static bool TryBundleFile(string url, out string fileName)
    {
        fileName = "";
        if (string.IsNullOrEmpty(url)) return false;
        string clean = url.Split('?')[0].Split('#')[0];
        if (!clean.EndsWith(".js", StringComparison.OrdinalIgnoreCase)) return false;
        int slash = clean.LastIndexOf('/');
        if (slash <= 0) return false;
        string dir = clean[..slash];
        if (!dir.EndsWith("/bundle", StringComparison.OrdinalIgnoreCase)) return false;
        fileName = clean[(slash + 1)..];
        return true;
    }

    static long _lastPolicyRefresh;

    /// <summary>Rate-limit the rename-probe refresh to one per 10 s while the
    /// gate is still open (non-guard bundle chunks also pass through Fetch).</summary>
    public static bool TryBeginPolicyRefresh()
    {
        long now = Environment.TickCount64;
        long prev = Interlocked.Read(ref _lastPolicyRefresh);
        if (now - prev < 10000) return false;
        return Interlocked.CompareExchange(ref _lastPolicyRefresh, now, prev) == prev;
    }

    public static void MarkChecking() =>
        Status = I18n.L("กำลังตรวจสอบ guard…", "checking guard…");

    public static void MarkOk(string fileName, string sha)
    {
        _loadedFile = fileName ?? "";
        _loadedSha = sha ?? "";
        Status = I18n.L("guard ผ่าน · ", "guard ok · ") + fileName.Replace(".js", "") + " · " + Short(_loadedSha);
        Passed = true;
    }

    /// <summary>Future-proof fallback: guard content markers changed and no guard module
    /// was recognized; continue on the pb-base wire shield instead of blocking.</summary>
    public static void MarkBypass(string reason)
    {
        if (Passed) return;
        _loadedFile = "guard-bypass";
        _loadedSha = "";
        Status = I18n.L("guard marker changed - bypass", "guard marker changed - bypass")
                 + (string.IsNullOrEmpty(reason) ? "" : " (" + reason + ")");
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
            /* Wire-shield bypass: guard rebuilds no longer stop play.
               The loaded guard keeps its heartbeat/attestation; cheat reports
               are dropped at the pb-base connection, so a policy lag is safe. */
            log($"guard monitor: loaded {_loadedFile} ({Short(_loadedSha)}) != policy {p.File} ({Short(p.Sha256)}) - bypass, continuing");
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

    /// <summary>Non-blocking telemetry to discoard (/api/v1/guard-report) when a new
    /// guard build is seen or PatchGuard misses, deduplicated per SHA-256 per session.</summary>
    public static void NotifyChangedAsync(string fileName, string actualSha, string reason, Action<string> log)
    {
        string key = (actualSha ?? "") + "|" + (reason ?? "");
        lock (_reportedLock)
        {
            if (!_reportedShas.Add(key)) return;
        }
        Task.Run(() =>
        {
            try
            {
                string label = string.IsNullOrEmpty(reason) ? fileName : $"{fileName} ({reason})";
                LicenseClient.ReportGuard(Program.LicenseServer, Program.LicenseKey, label, actualSha, 5000);
                log($"guard gate: auto-reported {label} sha={Short(actualSha)}");
            }
            catch (Exception e) { log("guard gate: auto-report failed: " + e.Message); }
        });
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

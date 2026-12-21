using System.Globalization;
using System.Net.Http;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;

namespace PBStealth;

internal sealed class GuardPolicyInfo
{
    public long Seq;
    public string File = "";
    public string Sha256 = "";
    public string MinApp = "";
    public string IssuedAt = "";
    public string ExpiresAt = "";
    public string Notes = "";
    public string Sig = "";
}

/// <summary>
/// Signed remote guard pin (hot-pin). The ECDSA P-256 key is the same key used
/// for the exe update manifest; private key stays outside the repo. A policy is
/// accepted only if its signature verifies and it is not older than the active
/// policy. Network errors never block play when the built-in pin matches.
/// </summary>
internal static class GuardPolicy
{
    static readonly object _lock = new();
    static readonly SemaphoreSlim _refresh = new(1, 1);
    static readonly HttpClient Http = new HttpClient { Timeout = Timeout.InfiniteTimeSpan };
    static readonly Regex FileRe = new(@"^pb-guard-[A-Za-z0-9_-]+\.js$", RegexOptions.Compiled);
    static readonly Regex ShaRe = new(@"^[0-9a-f]{64}$", RegexOptions.Compiled | RegexOptions.IgnoreCase);
    static GuardPolicyInfo _active;
    static int _started;

    static string CachePath => Path.Combine(Program.DataDir, "guard-policy.json");

    public static GuardPolicyInfo Active
    {
        get { lock (_lock) return _active; }
    }

    public static void Initialize(Action<string> log)
    {
        LoadCache(log);
        RefreshSync(log, 10000);
    }

    public static void StartAutoRefresh(Action<string> log)
    {
        if (Interlocked.Exchange(ref _started, 1) == 1) return;
        Task.Run(async () =>
        {
            while (!Program.Exiting)
            {
                try
                {
                    await Task.Delay(TimeSpan.FromMinutes(5)).ConfigureAwait(false);
                    if (Program.Exiting) break;
                    await RefreshAsync(log, 10000).ConfigureAwait(false);
                }
                catch { }
            }
        });
    }

    public static bool Outdated(out string required)
    {
        required = "";
        var a = Active;
        if (a == null || string.IsNullOrWhiteSpace(a.MinApp)) return false;
        required = a.MinApp;
        if (!Version.TryParse(a.MinApp.TrimStart('v', 'V'), out var min)) return false;
        if (!Version.TryParse(Program.Version.TrimStart('v', 'V'), out var cur)) return false;
        return cur < min;
    }

    public static bool RefreshSync(Action<string> log, int timeoutMs = 3000)
        => RefreshAsync(log, timeoutMs).GetAwaiter().GetResult();

    public static async Task<bool> RefreshAsync(Action<string> log, int timeoutMs = 3000)
    {
        await _refresh.WaitAsync().ConfigureAwait(false);
        try
        {
            string baseUrl = (Program.LicenseServer ?? LicenseClient.DefaultServer).TrimEnd('/');
            string url = baseUrl + "/api/v1/guard-policy";
            string text;
            try
            {
                using var cts = new CancellationTokenSource(Math.Max(500, timeoutMs));
                using var req = new HttpRequestMessage(HttpMethod.Get, url);
                req.Headers.UserAgent.ParseAdd("PBStealth-GuardPolicy/1.0");
                req.Headers.CacheControl = new System.Net.Http.Headers.CacheControlHeaderValue { NoCache = true, NoStore = true };
                using var resp = await Http.SendAsync(req, cts.Token).ConfigureAwait(false);
                if (!resp.IsSuccessStatusCode)
                {
                    log("guard policy: HTTP " + (int)resp.StatusCode);
                    return false;
                }
                text = await resp.Content.ReadAsStringAsync(cts.Token).ConfigureAwait(false);
            }
            catch (Exception e)
            {
                log("guard policy: unavailable (" + e.Message + ")");
                return false;
            }

            if (!TryParsePolicy(text, out var info, out string err))
            {
                log("guard policy: rejected (" + err + ")");
                return false;
            }

            var cur = Active;
            if (cur != null)
            {
                bool same = string.Equals(cur.File, info.File, StringComparison.OrdinalIgnoreCase)
                            && string.Equals(cur.Sha256, info.Sha256, StringComparison.OrdinalIgnoreCase);
                if (info.Seq < cur.Seq || (info.Seq == cur.Seq && !same))
                {
                    log("guard policy: stale/conflict seq=" + info.Seq + " current=" + cur.Seq);
                    return false;
                }
                if (info.Seq == cur.Seq && same)
                {
                    log($"guard policy: live matches cache seq={info.Seq} {info.File} {info.Sha256[..12]}");
                    return true;
                }
            }

            lock (_lock) _active = info;
            try
            {
                Directory.CreateDirectory(Program.DataDir);
                File.WriteAllText(CachePath, text);
            }
            catch { }
            log($"guard policy: active seq={info.Seq} {info.File} {info.Sha256[..12]} min_app={info.MinApp}");
            return true;
        }
        finally { _refresh.Release(); }
    }

    static void LoadCache(Action<string> log)
    {
        try
        {
            if (!File.Exists(CachePath)) return;
            string text = File.ReadAllText(CachePath);
            if (TryParsePolicy(text, out var info, out string err))
            {
                lock (_lock) _active = info;
                log($"guard policy: cache seq={info.Seq} {info.File} {info.Sha256[..12]}");
            }
            else log("guard policy: cache rejected (" + err + ")");
        }
        catch (Exception e) { log("guard policy: cache read failed (" + e.Message + ")"); }
    }

    static bool TryParsePolicy(string text, out GuardPolicyInfo info, out string error)
    {
        info = null; error = "";
        try
        {
            using var doc = JsonDocument.Parse(text);
            var r = doc.RootElement;
            if (r.ValueKind != JsonValueKind.Object) { error = "not object"; return false; }
            long seq = r.TryGetProperty("seq", out var sq) && sq.TryGetInt64(out var sv) ? sv : 0;
            string file = Str(r, "file");
            string sha = Str(r, "sha256").ToLowerInvariant();
            string minApp = Str(r, "min_app");
            string issued = Str(r, "issued_at");
            string expires = Str(r, "expires_at");
            string notes = Str(r, "notes");
            string sig = Str(r, "sig");
            if (seq <= 0) { error = "bad seq"; return false; }
            if (!FileRe.IsMatch(file)) { error = "bad file"; return false; }
            if (!ShaRe.IsMatch(sha)) { error = "bad sha256"; return false; }
            if (string.IsNullOrWhiteSpace(sig)) { error = "missing sig"; return false; }
            if (!string.IsNullOrWhiteSpace(minApp))
            {
                if (!Version.TryParse(minApp.TrimStart('v', 'V'), out _)) { error = "bad min_app"; return false; }
            }
            var p = new GuardPolicyInfo
            {
                Seq = seq, File = file, Sha256 = sha, MinApp = minApp,
                IssuedAt = issued, ExpiresAt = expires, Notes = notes, Sig = sig
            };
            string payload = BuildPayload(p);
            if (!UpdateService.VerifySignedPayload(payload, sig)) { error = "bad signature"; return false; }
            if (!string.IsNullOrWhiteSpace(p.ExpiresAt) &&
                DateTimeOffset.TryParse(p.ExpiresAt, CultureInfo.InvariantCulture, DateTimeStyles.AssumeUniversal, out var exp) &&
                exp <= DateTimeOffset.UtcNow) { error = "expired"; return false; }
            info = p;
            return true;
        }
        catch (Exception e) { error = e.Message; return false; }
    }

    static string Str(JsonElement r, string name) =>
        r.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";

    public static string BuildPayload(GuardPolicyInfo p)
    {
        string notesHash = Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(p.Notes ?? ""))).ToLowerInvariant();
        return string.Join("\n", "pbstealth-guard-policy-v1",
            p.Seq.ToString(CultureInfo.InvariantCulture), p.File, p.Sha256.ToLowerInvariant(),
            p.MinApp ?? "", p.IssuedAt ?? "", p.ExpiresAt ?? "", notesHash);
    }
}

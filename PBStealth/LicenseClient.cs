using System.Net.Http;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace PBStealth;

public sealed class LicenseResult
{
    public bool Ok;
    public string Reason = "";
    public string Plan = "";
    public string Key = "";
    public long ExpiresAt;
    public long ServerTime;
    public string TokenPayload = "";
    public string TokenSig = "";
    public DateTimeOffset? ExpiresLocal => ExpiresAt > 0 ? DateTimeOffset.FromUnixTimeSeconds(ExpiresAt).ToLocalTime() : null;
}

/// <summary>
/// Client for the Cloudflare license worker. Activation endpoint observed:
/// POST /api/v1/activate {"key","hwid"} -> {ok, plan, expires_at, server_time,
/// token_payload_b64, token_sig_b64, bundle}. Re-activation with the same hwid is
/// idempotent; a different hwid returns 403 hwid_mismatch until an admin resets it.
/// </summary>
internal static class LicenseClient
{
    public const string DefaultServer = "https://pb-license-server.l41nzxgen1c3.workers.dev";

    public static string Hwid()
    {
        byte[] hash = SHA256.HashData(Encoding.UTF8.GetBytes(LicenseGate.MachineId()));
        return Convert.ToHexString(hash).ToLowerInvariant();
    }

    public static LicenseResult Activate(string server, string key, int timeoutMs = 8000)
    {
        var result = new LicenseResult { Key = key?.Trim() ?? "" };
        key = result.Key;
        if (string.IsNullOrWhiteSpace(key)) { result.Reason = "ยังไม่ได้ใส่คีย์"; return result; }
        if (string.IsNullOrWhiteSpace(server)) server = DefaultServer;

        try
        {
            using var http = new HttpClient { Timeout = TimeSpan.FromMilliseconds(timeoutMs) };
            /* dictionary, not an anonymous type: Obfuscar renames anonymous-type
               members and System.Text.Json then fails to build its contract */
            var body = JsonSerializer.Serialize(new Dictionary<string, string>
            {
                ["key"] = key,
                ["hwid"] = Hwid()
            });
            using var content = new StringContent(body, Encoding.UTF8, "application/json");
            using var resp = http.PostAsync(server.TrimEnd('/') + "/api/v1/activate", content).GetAwaiter().GetResult();
            string text = resp.Content.ReadAsStringAsync().GetAwaiter().GetResult();

            using var doc = JsonDocument.Parse(text);
            var r = doc.RootElement;
            bool ok = r.TryGetProperty("ok", out var okEl) && okEl.ValueKind == JsonValueKind.True;
            if (!ok)
            {
                string reason = r.TryGetProperty("reason", out var why) && why.ValueKind == JsonValueKind.String
                    ? why.GetString()
                    : "HTTP " + (int)resp.StatusCode;
                result.Reason = Friendly(reason);
                return result;
            }

            result.Ok = true;
            result.Plan = Str(r, "plan");
            result.ExpiresAt = Long(r, "expires_at");
            result.ServerTime = Long(r, "server_time");
            result.TokenPayload = Str(r, "token_payload_b64");
            result.TokenSig = Str(r, "token_sig_b64");
            if (result.ExpiresAt > 0 && DateTimeOffset.UtcNow.ToUnixTimeSeconds() > result.ExpiresAt)
            {
                result.Ok = false;
                result.Reason = "คีย์หมดอายุแล้ว";
            }
            return result;
        }
        catch (TaskCanceledException)
        {
            result.Reason = "เซิร์ฟเวอร์ไม่ตอบ (timeout)";
            return result;
        }
        catch (Exception e)
        {
            result.Reason = "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้: " + e.Message;
            return result;
        }
    }

    /// <summary>Periodic keep-alive WITHOUT logging activate_ok to Discord:
    /// the old path re-called /activate every 5 minutes, which logged a fresh
    /// Discord message each time. Returns true only on an explicit ok.</summary>
    public static bool Heartbeat(string server, string key, int timeoutMs = 6000)
    {
        if (string.IsNullOrWhiteSpace(server)) server = DefaultServer;
        try
        {
            using var http = new HttpClient { Timeout = TimeSpan.FromMilliseconds(timeoutMs) };
            var body = JsonSerializer.Serialize(new Dictionary<string, string>
            {
                ["key"] = key?.Trim() ?? "",
                ["hwid"] = Hwid()
            });
            using var content = new StringContent(body, Encoding.UTF8, "application/json");
            using var resp = http.PostAsync(server.TrimEnd('/') + "/api/v1/heartbeat", content).GetAwaiter().GetResult();
            string text = resp.Content.ReadAsStringAsync().GetAwaiter().GetResult();
            using var doc = JsonDocument.Parse(text);
            return doc.RootElement.ValueKind == JsonValueKind.Object
                && doc.RootElement.TryGetProperty("ok", out var okEl)
                && okEl.ValueKind == JsonValueKind.True;
        }
        catch { return false; }
    }

    /// <summary>Tell the maintainer that the guard bundle changed (gate refused play).
    /// Server-side this lands in the audit log and fans out to Discord.</summary>
    public static void ReportGuard(string server, string key, string guardFile, string sha256, int timeoutMs = 5000)
    {
        if (string.IsNullOrWhiteSpace(server)) server = DefaultServer;
        using var http = new HttpClient { Timeout = TimeSpan.FromMilliseconds(timeoutMs) };
        var body = JsonSerializer.Serialize(new Dictionary<string, string>
        {
            ["key"] = key ?? "",
            ["hwid"] = Hwid(),
            ["app_version"] = Program.Version,
            ["guard_file"] = guardFile,
            ["guard_sha256"] = sha256
        });
        using var content = new StringContent(body, Encoding.UTF8, "application/json");
        using var resp = http.PostAsync(server.TrimEnd('/') + "/api/v1/guard-report", content).GetAwaiter().GetResult();
        if (!resp.IsSuccessStatusCode) throw new Exception("HTTP " + (int)resp.StatusCode);
    }

    /// <summary>Minimum version the worker still accepts, or null when unreachable
    /// (callers must treat null as "do not block").</summary>
    public static string MinVersion(string server, int timeoutMs = 4000)
    {
        if (string.IsNullOrWhiteSpace(server)) server = DefaultServer;
        try
        {
            using var http = new HttpClient { Timeout = TimeSpan.FromMilliseconds(timeoutMs) };
            string text = http.GetStringAsync(server.TrimEnd('/') + "/api/v1/version").GetAwaiter().GetResult();
            using var doc = JsonDocument.Parse(text);
            if (doc.RootElement.TryGetProperty("min_version", out var mv) && mv.ValueKind == JsonValueKind.String)
            {
                string v = mv.GetString();
                return string.IsNullOrWhiteSpace(v) || v == "0.0.0" ? null : v;
            }
            return null;
        }
        catch { return null; }
    }

    static string Friendly(string reason) => reason switch
    {
        "key_not_found" => "ไม่พบคีย์นี้ในระบบ",
        "hwid_mismatch" => "คีย์นี้ผูกกับเครื่องอื่นแล้ว (ให้แอดมิน reset hwid)",
        "key_banned" => "คีย์ถูกแบน",
        "banned" => "คีย์ถูกแบน",
        "key_revoked" => "คีย์ถูกเพิกถอน",
        "key_expired" => "คีย์หมดอายุ",
        "invalid_request" => "คำขอไม่ถูกต้อง (เซิร์ฟเวอร์ปฏิเสธ)",
        _ => reason,
    };

    static string Str(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";

    static long Long(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.Number && v.TryGetInt64(out long n) ? n : 0;
}

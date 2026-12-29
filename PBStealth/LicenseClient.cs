using System.Net.Http;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace PBStealth;

public sealed class LicenseResult
{
    public bool Ok;
    public bool Locked;
    public string Message = "";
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
    private const string Ed25519PublicKeyB64 = "bMVSuCT5U1MhhbT+wLfNhTDjXqfcL/dr6EdEXy0kyqc=";
    private static IntPtr _nativeHandle;
    private static string _nativePath;
    private static unsafe delegate* unmanaged[Cdecl]<byte*, nuint, byte*, nuint, byte*, nuint, int> _verifyFn;
    private static bool _nativeErrLogged;
    static LicenseClient()
    {
        AppDomain.CurrentDomain.ProcessExit += (_, _) =>
        {
            try { if (_nativeHandle != IntPtr.Zero) NativeLibrary.Free(_nativeHandle); } catch { }
        };
    }

    private static unsafe bool VerifyEd25519(byte[] msg, byte[] sig)
    {
        try
        {
            if (_verifyFn == null)
            {
                string path = Path.Combine(SecureStore.DataDir, "lic.dll");
                using (var rs = Assembly.GetExecutingAssembly().GetManifestResourceStream("PBStealth.Native.license_core.dll"))
                {
                    if (rs == null) return false;
                    try { Directory.CreateDirectory(SecureStore.DataDir); } catch { }
                    // Stable path, overwrite in place: no %TEMP% drop and no .dll delete (USN journal).
                    using var fs = new FileStream(path, FileMode.Create, FileAccess.Write, FileShare.None);
                    rs.CopyTo(fs);
                }
                _nativePath = path;
                _nativeHandle = NativeLibrary.Load(path);
                IntPtr fn = NativeLibrary.GetExport(_nativeHandle, "pb_verify_ed25519");
                _verifyFn = (delegate* unmanaged[Cdecl]<byte*, nuint, byte*, nuint, byte*, nuint, int>)fn;
            }
            byte[] pub = Convert.FromBase64String(Ed25519PublicKeyB64);
            fixed (byte* p = pub)
            fixed (byte* m = msg)
            fixed (byte* g = sig)
                return _verifyFn(p, (nuint)pub.Length, m, (nuint)msg.Length, g, (nuint)sig.Length) == 1;
        }
        catch (Exception e)
        {
            if (!_nativeErrLogged) { _nativeErrLogged = true; try { Program.Log("license: native verify unavailable: " + e.Message); } catch { } }
            return false;
        }
    }

    public static string MachineId()
    {
        object value = Microsoft.Win32.Registry.GetValue(
            @"HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Cryptography", "MachineGuid", null);
        return value as string ?? "unknown-machine";
    }

    public static string Hwid()
    {
        byte[] hash = SHA256.HashData(Encoding.UTF8.GetBytes(MachineId()));
        return Convert.ToHexString(hash).ToLowerInvariant();
    }

    /// <summary>Server signs the activation token (Ed25519); verify the payload binds our key + HWID.
    /// Full signature verification also requires the server public key; field binding here
    /// rejects mixed-up or stripped-token responses.</summary>
    static bool TokenValid(LicenseResult r, string key)
    {
        try
        {
            if (string.IsNullOrWhiteSpace(r.TokenPayload) || string.IsNullOrWhiteSpace(r.TokenSig)) return false;
            byte[] sig = Convert.FromBase64String(r.TokenSig);
            if (sig.Length != 64) return false;
            byte[] raw = Convert.FromBase64String(r.TokenPayload);
            if (!VerifyEd25519(raw, sig)) return false;
            using var doc = JsonDocument.Parse(raw);
            var p = doc.RootElement;
            string tk = Str(p, "key"), th = Str(p, "hwid"), tp = Str(p, "plan");
            if (!string.Equals(tk.Trim(), key.Trim(), StringComparison.OrdinalIgnoreCase)) return false;
            if (!string.Equals(th, Hwid(), StringComparison.OrdinalIgnoreCase)) return false;
            if (string.IsNullOrWhiteSpace(tp) || (!string.IsNullOrWhiteSpace(r.Plan) && !string.Equals(tp, r.Plan, StringComparison.OrdinalIgnoreCase))) return false;
            long te = Long(p, "expires_at");
            if (r.ExpiresAt > 0 && te != r.ExpiresAt) return false;
            long issued = Long(p, "issued_at"), texp = Long(p, "token_exp");
            if (issued <= 0 || texp <= issued) return false;
            if (texp - issued > 72 * 3600) return false;
            long now = r.ServerTime > 0 ? r.ServerTime : DateTimeOffset.UtcNow.ToUnixTimeSeconds();
            if (texp <= now) return false;
            return true;
        }
        catch { return false; }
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
                ["hwid"] = Hwid(),
                ["game"] = "shootingpoint",
                ["platform"] = "pc",
                ["client"] = "YORUR5R5 Pc",
                ["app_version"] = Program.Version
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
                string srvMsg = Str(r, "message");
                result.Message = srvMsg;
                result.Locked = string.Equals(reason, "lockdown", StringComparison.OrdinalIgnoreCase);
                result.Reason = result.Locked
                    ? (string.IsNullOrWhiteSpace(srvMsg) ? "ระบบปิดปรับปรุงชั่วคราว กรุณารอประกาศจากแอดมิน" : srvMsg)
                    : Friendly(reason);
                return result;
            }

            result.Ok = true;
            result.Plan = Str(r, "plan");
            result.ExpiresAt = Long(r, "expires_at");
            result.ServerTime = Long(r, "server_time");
            result.TokenPayload = Str(r, "token_payload_b64");
            result.TokenSig = Str(r, "token_sig_b64");
            if (!TokenValid(result, key))
            {
                result.Ok = false;
                result.Reason = "การตอบกลับจากเซิร์ฟเวอร์ไม่ถูกต้อง";
                return result;
            }
            if (result.ExpiresAt > 0 && result.ServerTime > 0 && result.ServerTime >= result.ExpiresAt)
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

    /// <summary>Periodic keep-alive WITHOUT logging activate_ok to Discord.
    /// Returns Ok only on an explicit ok; Locked=true when the admin lockdown
    /// is active on the server.</summary>
    public static LicenseResult HeartbeatCheck(string server, string key, int timeoutMs = 6000)
    {
        var result = new LicenseResult { Key = key?.Trim() ?? "" };
        if (string.IsNullOrWhiteSpace(server)) server = DefaultServer;
        try
        {
            using var http = new HttpClient { Timeout = TimeSpan.FromMilliseconds(timeoutMs) };
            var body = JsonSerializer.Serialize(new Dictionary<string, string>
            {
                ["key"] = key?.Trim() ?? "",
                ["hwid"] = Hwid(),
                ["game"] = "shootingpoint",
                ["platform"] = "pc",
                ["client"] = "YORUR5R5 Pc",
                ["app_version"] = Program.Version
            });
            using var content = new StringContent(body, Encoding.UTF8, "application/json");
            using var resp = http.PostAsync(server.TrimEnd('/') + "/api/v1/heartbeat", content).GetAwaiter().GetResult();
            string text = resp.Content.ReadAsStringAsync().GetAwaiter().GetResult();
            using var doc = JsonDocument.Parse(text);
            var r = doc.RootElement;
            if (r.ValueKind != JsonValueKind.Object || !r.TryGetProperty("ok", out var okEl) || okEl.ValueKind != JsonValueKind.True)
            {
                string reason = r.ValueKind == JsonValueKind.Object && r.TryGetProperty("reason", out var why) && why.ValueKind == JsonValueKind.String
                    ? why.GetString()
                    : "HTTP " + (int)resp.StatusCode;
                string srvMsg = r.ValueKind == JsonValueKind.Object ? Str(r, "message") : "";
                result.Message = srvMsg;
                result.Locked = string.Equals(reason, "lockdown", StringComparison.OrdinalIgnoreCase);
                result.Reason = result.Locked
                    ? (string.IsNullOrWhiteSpace(srvMsg) ? "ระบบปิดปรับปรุงชั่วคราว กรุณารอประกาศจากแอดมิน" : srvMsg)
                    : Friendly(reason);
                return result;
            }
            long exp = Long(r, "expires_at"), st = Long(r, "server_time");
            if (exp > 0 && st > 0 && st >= exp)
            {
                result.Reason = "คีย์หมดอายุ";
                return result;
            }
            result.Ok = true;
            result.Plan = Str(r, "plan");
            result.ExpiresAt = exp;
            result.ServerTime = st;
            result.TokenPayload = Str(r, "token_payload_b64");
            result.TokenSig = Str(r, "token_sig_b64");
            if (!TokenValid(result, key))
            {
                result.Ok = false;
                result.Reason = "ตรวจสอบโทเคนไม่ผ่าน";
            }
            return result;
        }
        catch (Exception e)
        {
            result.Reason = e.Message;
            return result;
        }
    }

    public static bool Heartbeat(string server, string key, int timeoutMs = 6000)
        => HeartbeatCheck(server, key, timeoutMs).Ok;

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
            ["game"] = "shootingpoint",
            ["platform"] = "pc",
            ["client"] = "YORUR5R5 Pc",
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

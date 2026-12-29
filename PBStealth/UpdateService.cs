using System.Diagnostics;
using System.Net.Http;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Windows.Forms;

namespace PBStealth;

/// <summary>
/// GitHub Releases updater (public repo rlrclt/pb-native-releases).
/// Manifest update.json is ECDSA P-256 signed; the downloaded exe is verified
/// against the signed SHA-256 before the self-replace batch runs.
/// </summary>
internal static class UpdateService
{
    // Update manifest/exe are proxied by the license worker (server-side GitHub token);
    // public github.com asset URLs are not reachable for this account.
    const string PublicKeyB64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnxJ8MWPqEYemfLEN1YUoCJ+mCgJ+XJlyZ59nwwVls0TOTYZO3Soj80N0CNkOOJo8CLxAVcJqQapg1Tql3FMBQw==";
    static readonly HttpClient Http = new HttpClient { Timeout = Timeout.InfiniteTimeSpan };
    static int _busy;
    static int _checking;

    public static void Start()
    {
        if (Interlocked.Exchange(ref _busy, 1) == 1) return;
        Task.Run(async () =>
        {
            try
            {
                while (true)
                {
                    await CheckOnceAsync(false).ConfigureAwait(false);
                    await Task.Delay(TimeSpan.FromHours(6)).ConfigureAwait(false);
                }
            }
            catch (Exception e) { Program.Log("update: " + e.Message); }
        });
    }

    public static void CheckManual()
    {
        Task.Run(async () => { try { await CheckOnceAsync(true).ConfigureAwait(false); } catch (Exception e) { Program.Log("update: " + e.Message); } });
    }

    /// <summary>Blocking startup gate: if a valid signed update exists, download and
    /// self-replace without asking. Returns false only when an available update
    /// could not be applied (caller should abort startup).</summary>
    static bool InMemoryHost()
    {
        try
        {
            string exe = Environment.ProcessPath;
            if (string.IsNullOrEmpty(exe)) return true;
            if (Path.GetFileNameWithoutExtension(exe).Equals("dotnet", StringComparison.OrdinalIgnoreCase)) return true;
            return exe.StartsWith(SecureStore.DataDir, StringComparison.OrdinalIgnoreCase);
        }
        catch { return true; }
    }

    public static bool StartupForceCheck()
    {
        if (InMemoryHost()) return true;
        if (Interlocked.Exchange(ref _checking, 1) == 1) return true;
        try { return CheckCoreAsync(false, true).GetAwaiter().GetResult(); }
        catch (Exception e) { Program.Log("update: startup check error (" + e.Message + ")"); return true; }
        finally { Interlocked.Exchange(ref _checking, 0); }
    }

    static void Info(string msg)
    {
        try { Program.OnUi(() => { MessageBox.Show(msg, "PBStealth Update", MessageBoxButtons.OK, MessageBoxIcon.Information); }); } catch { }
    }

    static void Warn(string msg)
    {
        try { Program.OnUi(() => { MessageBox.Show(msg, "PBStealth Update", MessageBoxButtons.OK, MessageBoxIcon.Warning); }); } catch { }
    }

    static async Task CheckOnceAsync(bool manual)
    {
        if (InMemoryHost()) return;
        if (Interlocked.Exchange(ref _checking, 1) == 1)
        {
            if (manual) Info(I18n.L("กำลังตรวจสอบอัปเดตอยู่...", "Checking for updates..."));
            return;
        }
        try
        {
            await CheckCoreAsync(manual, true).ConfigureAwait(false);
        }
        finally { Interlocked.Exchange(ref _checking, 0); }
    }

    static async Task<bool> CheckCoreAsync(bool manual, bool forceApply)
    {
        string text;
        try
        {
            using var cts = new CancellationTokenSource(8000);
            string manifestUrl = (Program.LicenseServer ?? "https://pb-license-server.l41nzxgen1c3.workers.dev").TrimEnd('/') + "/api/v1/pc-update/manifest";
            using var req = new HttpRequestMessage(HttpMethod.Get, manifestUrl);
            req.Headers.UserAgent.ParseAdd("PBStealth-Updater/1.0");
            req.Headers.CacheControl = new System.Net.Http.Headers.CacheControlHeaderValue { NoCache = true };
            using var resp = await Http.SendAsync(req, cts.Token).ConfigureAwait(false);
            resp.EnsureSuccessStatusCode();
            text = await resp.Content.ReadAsStringAsync(cts.Token).ConfigureAwait(false);
        }
        catch (Exception e)
        {
            Program.Log("update: manifest unavailable (" + e.Message + ")");
            if (manual) Warn(I18n.L("ตรวจสอบอัปเดตไม่สำเร็จ: เชื่อมต่อเซิร์ฟเวอร์ไม่ได้", "Update check failed: cannot reach server"));
            return true;
        }

        string version, file, sha, url, signedUrl, sig;
        try
        {
            using var doc = JsonDocument.Parse(text);
            var r = doc.RootElement;
            version = r.GetProperty("version").GetString() ?? "";
            file = r.GetProperty("file").GetString() ?? "";
            sha = (r.GetProperty("sha256").GetString() ?? "").ToLowerInvariant();
            url = r.GetProperty("url").GetString() ?? "";
            signedUrl = r.TryGetProperty("github_url", out var gu) && gu.ValueKind == JsonValueKind.String && !string.IsNullOrWhiteSpace(gu.GetString()) ? gu.GetString() : url;
            sig = r.GetProperty("sig").GetString() ?? "";
        }
        catch (Exception e) { Program.Log("update: bad manifest (" + e.Message + ")"); if (manual) Warn(I18n.L("ตรวจสอบอัปเดตไม่สำเร็จ: manifest ไม่ถูกต้อง", "Update check failed: invalid manifest")); return true; }

        if (!Verify(version, file, sha, signedUrl, sig))
        {
            Program.Log("update: manifest signature INVALID - ignored");
            if (manual) Warn(I18n.L("ตรวจสอบอัปเดตไม่สำเร็จ: ลายเซ็น manifest ไม่ถูกต้อง", "Update check failed: invalid manifest signature"));
            return true;
        }
        if (!Version.TryParse(version.TrimStart('v', 'V'), out var rv) ||
            !Version.TryParse(Program.Version.TrimStart('v', 'V'), out var cv) || rv <= cv)
        {
            Program.Log("update: up to date (remote " + version + ", current " + Program.Version + ")");
            if (manual) Info(I18n.L("อัปเดตล่าสุดแล้ว (v" + Program.Version + ")", "You are up to date (v" + Program.Version + ")"));
            return true;
        }
        if (string.IsNullOrWhiteSpace(file) || string.IsNullOrWhiteSpace(sha) || string.IsNullOrWhiteSpace(url))
        {
            Program.Log("update: manifest incomplete");
            if (manual) Warn(I18n.L("ตรวจสอบอัปเดตไม่สำเร็จ: manifest ไม่ครบถ้วน", "Update check failed: incomplete manifest"));
            return false;
        }

        Program.Log("update: found v" + version + " (current " + Program.Version + ")");
        string tmp = Path.Combine(SecureStore.DataDir, "update-pkg.bin");
        try
        {
            try { Directory.CreateDirectory(SecureStore.DataDir); } catch { }
            string dlUrl = (Program.LicenseServer ?? "https://pb-license-server.l41nzxgen1c3.workers.dev").TrimEnd('/') +
                "/api/v1/pc-update/file/" + Uri.EscapeDataString(version) + "/" + Uri.EscapeDataString(file);
            using (var cts = new CancellationTokenSource(TimeSpan.FromMinutes(5)))
            using (var req = new HttpRequestMessage(HttpMethod.Get, dlUrl))
            {
                req.Headers.UserAgent.ParseAdd("PBStealth-Updater/1.0");
                using var resp = await Http.SendAsync(req, HttpCompletionOption.ResponseHeadersRead, cts.Token).ConfigureAwait(false);
                resp.EnsureSuccessStatusCode();
                using var fs = new FileStream(tmp, FileMode.Create, FileAccess.Write, FileShare.None);
                await resp.Content.CopyToAsync(fs, cts.Token).ConfigureAwait(false);
            }
            string actual = Sha256File(tmp);
            if (actual != sha)
            {
                TryDelete(tmp);
                Program.Log("update: sha256 mismatch (got " + actual[..12] + " expected " + sha[..12] + ") - ignored");
                if (manual || forceApply) Warn(I18n.L("อัปเดตอัตโนมัติไม่สำเร็จ: sha256 ไม่ตรง", "Automatic update failed: sha256 mismatch"));
                return false;
            }
        }
        catch (Exception e)
        {
            TryDelete(tmp);
            Program.Log("update: download failed (" + e.Message + ")");
            if (manual || forceApply) Warn(I18n.L("ดาวน์โหลดอัปเดตไม่สำเร็จ: " + e.Message, "Update download failed: " + e.Message));
            return false;
        }

        bool accept = forceApply || Program.OnUi(() => UpdateForm.ShowUpdate(version, Program.Version, ""));
        if (!accept)
        {
            TryDelete(tmp);
            Program.Log("update: skipped v" + version);
            return true;
        }
        Program.Log("update: applying forced v" + version);
        return ApplyAndRestart(tmp, version);
    }

    static bool Verify(string version, string file, string sha, string url, string sigB64)
    {
        string payload = "pbstealth-update-v1\n" + version + "\n" + file + "\n" + sha.ToLowerInvariant() + "\n" + url;
        return VerifySignedPayload(payload, sigB64);
    }

    /// <summary>Verify any canonical UTF-8 payload with the embedded update/guard-policy key.</summary>
    internal static bool VerifySignedPayload(string payload, string sigB64)
    {
        try
        {
            if (string.IsNullOrWhiteSpace(payload) || string.IsNullOrWhiteSpace(sigB64)) return false;
            using var ecdsa = ECDsa.Create();
            ecdsa.ImportSubjectPublicKeyInfo(Convert.FromBase64String(PublicKeyB64), out _);
            return ecdsa.VerifyData(Encoding.UTF8.GetBytes(payload), Convert.FromBase64String(sigB64),
                HashAlgorithmName.SHA256, DSASignatureFormat.Rfc3279DerSequence);
        }
        catch (Exception e)
        {
            Program.Log("signature verify error (" + e.Message + ")");
            return false;
        }
    }

    /// <summary>Remove legacy *.exe.old leftovers from the old two-step updater.</summary>
    public static void CleanupOldFiles()
    {
        try
        {
            string exe = Environment.ProcessPath;
            if (!string.IsNullOrEmpty(exe))
            {
                string old = exe + ".old";
                if (File.Exists(old)) File.Delete(old);
            }
        }
        catch { }
        try
        {
            foreach (var f in Directory.GetFiles(AppContext.BaseDirectory, "*.exe.old"))
                try { File.Delete(f); } catch { }
        }
        catch { }
    }

    static bool ApplyAndRestart(string tmp, string version)
    {
        string exe = Environment.ProcessPath;
        if (string.IsNullOrEmpty(exe))
        {
            Program.Log("update: no process path");
            return false;
        }
        try
        {
            /* Overwrite the same exe in place after the current process exits.
               No .old file is left next to the customer exe. */
            string bat = Path.Combine(SecureStore.DataDir, "update-apply.cmd");
            string btmp = tmp.Replace("%", "%%");
            string bexe = exe.Replace("%", "%%");
            string script =
                "@echo off\r\nchcp 65001 >nul\r\n" +
                "set /a n=0\r\n" +
                ":wait\r\n" +
                "move /y \"" + btmp + "\" \"" + bexe + "\" >nul 2>&1\r\n" +
                "if not exist \"" + btmp + "\" goto done\r\n" +
                "set /a n+=1\r\n" +
                "if %n% GEQ 120 exit /b 1\r\n" +
                "ping -n 1 127.0.0.1 >nul\r\n" +
                "goto wait\r\n" +
                ":done\r\n" +
                "start \"\" \"" + bexe + "\"\r\n";
            File.WriteAllText(bat, script, new UTF8Encoding(false));
            Program.Log("update: applying v" + version + " in-place via " + bat);
            Process.Start(new ProcessStartInfo("cmd.exe", "/c \"" + bat + "\"")
            {
                CreateNoWindow = true,
                UseShellExecute = false,
                WindowStyle = ProcessWindowStyle.Hidden
            });
            try { Program.ExitAndCloseGame(); } catch { }
            Environment.Exit(0);
            return true;
        }
        catch (Exception e)
        {
            Program.Log("update: apply failed (" + e.Message + ")");
            MessageBox.Show("อัปเดตไม่สำเร็จ: " + e.Message + "\nดาวน์โหลดไฟล์ไว้ที่:\n" + tmp,
                "PBStealth Update", MessageBoxButtons.OK, MessageBoxIcon.Warning);
            return false;
        }
    }

    static string Sha256File(string path)
    {
        using var fs = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.Read);
        using var sha = SHA256.Create();
        return Convert.ToHexString(sha.ComputeHash(fs)).ToLowerInvariant();
    }

    static void TryDelete(string p)
    {
        try { if (File.Exists(p)) File.Delete(p); } catch { }
    }
}

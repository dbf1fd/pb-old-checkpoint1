using System.IO.Compression;
using System.Net;
using System.Net.Http;
using System.Reflection;
using System.Runtime.ExceptionServices;
using System.Runtime.InteropServices;
using System.Runtime.Loader;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace PBStealthLoader;

internal static class Program
{
    const string Server = "https://pb-license-server.l41nzxgen1c3.workers.dev";
    const string Game = "shootingpoint";
    const string Magic = "PBVAULT1";
    const string Aad = "pbstealth:pc:v1";
    const string Salt = "yorur-pbstealth-pc-vault-2026";
    const string Secret = "pbstealth-host-2f9c4e7a1b6d8053";
    const int IvLen = 12;
    const int TagLen = 16;
    const string Version = "0.8.90";

    static readonly HttpClient Http = new() { Timeout = TimeSpan.FromSeconds(20) };

    [DllImport("kernel32.dll")]
    static extern bool FreeConsole();

    [STAThread]
    static int Main(string[] args)
    {
        int code = 1;
        try { code = RunMain(args); }
        catch (Exception e) { ShowStartupError(e); code = 1; }
        try { Application.Exit(); } catch { }
        try { Environment.Exit(code); } catch { }
        return code;
    }

    static int RunMain(string[] args)
    {
        string platform = "powershell";
        for (int i = 0; i < args.Length; i++)
            if (args[i] == "--platform" && i + 1 < args.Length)
                platform = args[++i].Trim().ToLowerInvariant();
        if (platform != "pc-bypassmobile") platform = "powershell";

        try
        {
            Environment.SetEnvironmentVariable("DOTNET_EnableCrashReport", "0");
            Environment.SetEnvironmentVariable("COMPlus_EnableCrashReport", "0");
            Environment.SetEnvironmentVariable("DOTNET_DbgEnableMiniDump", "0");
            Application.SetUnhandledExceptionMode(UnhandledExceptionMode.CatchException);
            Application.ThreadException += (_, e) => ShowStartupError(e.Exception);
            try { FreeConsole(); } catch { }
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);

            string key = "";
            byte[] blob = null;
            string lastError = "";
            while (true)
            {
                using var form = new LicensePromptForm(lastError);
                if (form.ShowDialog() != DialogResult.OK) return 0;
                key = form.Key;
                if (string.IsNullOrWhiteSpace(key)) continue;
                bool ok = false; byte[] data = null; string err = "";
                using (var st = new StatusForm("verifying license..."))
                {
                    st.Show();
                    Application.DoEvents();
                    var task = Task.Run(() => FetchPayloadAsync(key, platform));
                    while (!task.IsCompleted) { Application.DoEvents(); Thread.Sleep(15); }
                    try
                    {
                        (ok, data, err) = task.GetAwaiter().GetResult();
                    }
                    catch (Exception ex) { ok = false; err = ex.Message; }
                    if (ok && data != null) { st.SetText("loading payload..."); Application.DoEvents(); }
                    st.Close();
                }
                if (ok && data != null)
                {
                    blob = data;
                    break;
                }
                lastError = string.IsNullOrWhiteSpace(err) ? "verification failed" : err;
            }

            byte[] plain;
            try { plain = Unpack(blob); }
            catch (Exception ex) { ShowStartupError(ex); return 1; }
            CryptographicOperations.ZeroMemory(blob);
            Environment.SetEnvironmentVariable("PBSTEALTH_PREAUTH_KEY", key);
            Environment.SetEnvironmentVariable("PBSTEALTH_PLATFORM", platform);
            try
            {
                AssemblyLoadContext.Default.Resolving += (ctx, name) =>
                {
                    try
                    {
                        string p = Path.Combine(AppContext.BaseDirectory, name.Name + ".dll");
                        if (File.Exists(p)) return ctx.LoadFromAssemblyPath(p);
                    }
                    catch { }
                    return null;
                };
                using var ms = new MemoryStream(plain, writable: false);
                Assembly asm = AssemblyLoadContext.Default.LoadFromStream(ms);
                MethodInfo entry = asm.EntryPoint ?? throw new InvalidOperationException("entry point missing");
                string[] payloadArgs = platform == "pc-bypassmobile"
                    ? new[] { "--mobile-only" }
                    : new[] { "--console-gate" };
                object result = entry.Invoke(null, new object[] { payloadArgs });
                return result is int code ? code : 0;
            }
            finally
            {
                CryptographicOperations.ZeroMemory(plain);
            }
        }
        catch (TargetInvocationException e) when (e.InnerException != null)
        {
            ShowStartupError(e.InnerException);
            return 1;
        }
        catch (Exception e)
        {
            ShowStartupError(e);
            return 1;
        }
    }

    static void ShowStartupError(Exception e)
    {
        try
        {
            if (e == null) return;
            string m = e.GetType().Name + ": " + (e.Message ?? "");
            if (m.Length > 220) m = m[..220];
            using var f = new LicensePromptForm("startup error - " + m);
            f.ShowDialog();
        }
        catch { }
    }

    static string Hwid()
    {
        object value = Microsoft.Win32.Registry.GetValue(
            @"HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Cryptography", "MachineGuid", null);
        string mid = value as string ?? "unknown-machine";
        byte[] hash = SHA256.HashData(Encoding.UTF8.GetBytes(mid));
        return Convert.ToHexString(hash).ToLowerInvariant();
    }

    static async Task<(bool Ok, byte[] Data, string Error)> FetchPayloadAsync(string key, string platform)
    {
        string trimmed = (key ?? "").Trim();
        if (trimmed.Length == 0) return (false, null, "enter license key");
        string json = JsonSerializer.Serialize(new
        {
            key = trimmed,
            hwid = Hwid(),
            platform,
            client = "YORUR5R5 Pc",
            game = Game,
            app_version = Version
        });
        Exception lastErr = null;
        for (int attempt = 0; attempt < 3; attempt++)
        {
            try
            {
                using var req = new HttpRequestMessage(HttpMethod.Post, Server + "/api/v1/payload");
                req.Headers.TryAddWithoutValidation("Cache-Control", "no-cache");
                req.Content = new StringContent(json, Encoding.UTF8, "application/json");
                using var resp = await Http.SendAsync(req).ConfigureAwait(false);
                if (resp.StatusCode == HttpStatusCode.Unauthorized || resp.StatusCode == HttpStatusCode.Forbidden)
                    return (false, null, "invalid key or no permission (HTTP " + (int)resp.StatusCode + ")");
                if ((int)resp.StatusCode == 423)
                {
                    string lockBody = await resp.Content.ReadAsStringAsync().ConfigureAwait(false);
                    string lockMsg = "";
                    try
                    {
                        using var ldoc = JsonDocument.Parse(lockBody);
                        if (ldoc.RootElement.TryGetProperty("message", out var mEl) && mEl.ValueKind == JsonValueKind.String)
                            lockMsg = mEl.GetString() ?? "";
                    }
                    catch { }
                    return (false, null, string.IsNullOrWhiteSpace(lockMsg) ? "service temporarily locked" : lockMsg);
                }
                if (!resp.IsSuccessStatusCode)
                    throw new InvalidOperationException("HTTP " + (int)resp.StatusCode);
                byte[] bytes = await resp.Content.ReadAsByteArrayAsync().ConfigureAwait(false);
                if (bytes == null || bytes.Length == 0)
                    throw new InvalidOperationException("empty response");
                string serverSha = "";
                if (resp.Headers.TryGetValues("X-Payload-Sha256", out var vals))
                    serverSha = (vals.FirstOrDefault() ?? "").Trim();
                if (serverSha.Length != 64)
                    return (false, null, "payload hash missing");
                string actualSha = Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();
                if (!string.Equals(actualSha, serverSha, StringComparison.OrdinalIgnoreCase))
                    return (false, null, "payload hash mismatch");
                return (true, bytes, "");
            }
            catch (Exception e)
            {
                lastErr = e;
                if (attempt < 2) await Task.Delay(500 * (attempt + 1)).ConfigureAwait(false);
            }
        }
        _ = lastErr;
        return (false, null, "server unreachable");
    }

    static byte[] Unpack(byte[] blob)
    {
        byte[] magic = Encoding.ASCII.GetBytes(Magic);
        if (blob == null || blob.Length < magic.Length + IvLen + TagLen ||
            !blob.AsSpan(0, magic.Length).SequenceEqual(magic))
            throw new InvalidDataException("invalid payload");
        ReadOnlySpan<byte> iv = blob.AsSpan(magic.Length, IvLen);
        ReadOnlySpan<byte> tag = blob.AsSpan(blob.Length - TagLen, TagLen);
        ReadOnlySpan<byte> cipher = blob.AsSpan(magic.Length + IvLen, blob.Length - magic.Length - IvLen - TagLen);
        byte[] key = SHA256.HashData(Encoding.UTF8.GetBytes(Secret + ":" + Salt));
        byte[] compressed = new byte[cipher.Length];
        try
        {
            using (var aes = new AesGcm(key, TagLen))
                aes.Decrypt(iv, cipher, tag, compressed, Encoding.UTF8.GetBytes(Aad));
            using var input = new MemoryStream(compressed, writable: false);            using var gz = new GZipStream(input, CompressionMode.Decompress);
            using var output = new MemoryStream();
            gz.CopyTo(output);
            return output.ToArray();
        }
        finally
        {
            CryptographicOperations.ZeroMemory(key);
            CryptographicOperations.ZeroMemory(compressed);
        }
    }
}

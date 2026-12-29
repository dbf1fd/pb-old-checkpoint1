using System.Diagnostics;
using System.IO.Compression;
using System.Net;
using System.Net.Http;
using System.Net.Security;
using System.Reflection;
using System.Runtime.ExceptionServices;
using System.Runtime.InteropServices;
using System.Runtime.Loader;
using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;
using System.Text;
using System.Text.Json;

namespace PBStealthLoader;

internal static class Program
{
    const string Server = "https://pb-license-server.l41nzxgen1c3.workers.dev";
    const string Game = "shootingpoint";
    const int IvLen = 12;
    const int TagLen = 16;
    const string Version = "0.8.92";

    static readonly byte[] VaultMask =
    {
        0x5A,0xC3,0x19,0xE7,0x42,0x8B,0xD4,0x31,0x6F,0xA8,0x0E,0x95,0x2C,0xF1,0x73,0xB6,
        0x1D,0x84,0xE2,0x49,0xC7,0x3A,0x90,0x55,0xAF,0x62,0x18,0xDD,0x7E,0x04,0xB9,0x26
    };
    static readonly byte[] VaultKeyXor =
    {
        0xC3,0xC6,0x35,0x5D,0xA1,0xCE,0xCA,0x9A,0xD0,0x11,0x3E,0x68,0xE5,0x9A,0x6E,0x81,
        0x18,0x74,0x06,0x12,0x17,0x6A,0x06,0x5C,0x68,0x23,0x52,0xEB,0x61,0x4D,0x4A,0xD4
    };
    static readonly byte[] VaultMagicXor = { 0x0A,0x81,0x4F,0xA6,0x17,0xC7,0x80,0x00 };
    static readonly byte[] VaultAadXor =
    {
        0x2A,0xA1,0x6A,0x93,0x27,0xEA,0xB8,0x45,0x07,0x92,0x7E,0xF6,0x16,0x87,0x42
    };

    static readonly string[] TrustedIssuers =
    {
        "Google Trust Services", "WE1", "GTS CA", "Let's Encrypt", "ISRG",
        "Cloudflare", "DigiCert", "GlobalSign", "Sectigo"
    };

    static readonly HttpClient Http = CreateHttpClient();

    [DllImport("kernel32.dll")]
    static extern bool FreeConsole();

    static HttpClient CreateHttpClient()
    {
        var handler = new SocketsHttpHandler
        {
            UseProxy = false,
            AllowAutoRedirect = false,
            PooledConnectionLifetime = TimeSpan.FromMinutes(2),
            SslOptions = new SslClientAuthenticationOptions
            {
                RemoteCertificateValidationCallback = ValidateServerCert
            }
        };
        return new HttpClient(handler) { Timeout = TimeSpan.FromSeconds(20) };
    }

    static bool ValidateServerCert(object sender, X509Certificate cert, X509Chain chain, SslPolicyErrors errors)
    {
        if (errors != SslPolicyErrors.None || cert == null) return false;
        X509Certificate2 x2 = cert as X509Certificate2;
        bool owned = false;
        try
        {
            if (x2 == null) { x2 = new X509Certificate2(cert); owned = true; }
            string dns = x2.GetNameInfo(X509NameType.DnsName, false) ?? "";
            string subject = x2.Subject ?? "";
            bool hostOk = dns.Contains("workers.dev", StringComparison.OrdinalIgnoreCase)
                || subject.Contains("workers.dev", StringComparison.OrdinalIgnoreCase);
            if (!hostOk) return false;
            string issuer = x2.Issuer ?? "";
            foreach (string ca in TrustedIssuers)
                if (issuer.Contains(ca, StringComparison.OrdinalIgnoreCase))
                    return true;
            return false;
        }
        catch { return false; }
        finally { if (owned) x2?.Dispose(); }
    }

    static void AssertRuntimeIntegrity()
    {
        if (Debugger.IsAttached) Environment.FailFast(null);
    }

    static byte[] XorUnmask(byte[] data)
    {
        byte[] outBuf = new byte[data.Length];
        for (int i = 0; i < data.Length; i++)
            outBuf[i] = (byte)(data[i] ^ VaultMask[i % VaultMask.Length]);
        return outBuf;
    }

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

        AssertRuntimeIntegrity();
        using var watchdog = new System.Threading.Timer(_ => AssertRuntimeIntegrity(), null, 3000, 3000);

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
            string wm = "";
            byte[] blob = null;
            string lastError = "";
            while (true)
            {
                using var form = new LicensePromptForm(lastError);
                if (form.ShowDialog() != DialogResult.OK) return 0;
                key = form.Key;
                if (string.IsNullOrWhiteSpace(key)) continue;
                bool ok = false; byte[] data = null; string wmOut = ""; string err = "";
                using (var st = new StatusForm("verifying license..."))
                {
                    st.Show();
                    Application.DoEvents();
                    var task = Task.Run(() => FetchPayloadAsync(key, platform));
                    while (!task.IsCompleted) { Application.DoEvents(); Thread.Sleep(15); }
                    try
                    {
                        (ok, data, wmOut, err) = task.GetAwaiter().GetResult();
                    }
                    catch (Exception ex) { ok = false; err = ex.Message; }
                    if (ok && data != null) { st.SetText("loading payload..."); Application.DoEvents(); }
                    st.Close();
                }
                if (ok && data != null)
                {
                    blob = data;
                    wm = wmOut;
                    break;
                }
                lastError = string.IsNullOrWhiteSpace(err) ? "verification failed" : err;
            }

            AssertRuntimeIntegrity();
            byte[] plain;
            try { plain = Unpack(blob); }
            catch (Exception ex) { ShowStartupError(ex); return 1; }
            CryptographicOperations.ZeroMemory(blob);
            if (!string.IsNullOrEmpty(wm))
            {
                byte[] tag = Encoding.ASCII.GetBytes("\0PBWM1:" + wm + "\0");
                byte[] stamped = new byte[plain.Length + tag.Length];
                Buffer.BlockCopy(plain, 0, stamped, 0, plain.Length);
                Buffer.BlockCopy(tag, 0, stamped, plain.Length, tag.Length);
                CryptographicOperations.ZeroMemory(plain);
                plain = stamped;
            }
            Environment.SetEnvironmentVariable("PBSTEALTH_PREAUTH_KEY", key);
            Environment.SetEnvironmentVariable("PBSTEALTH_PLATFORM", platform);
            if (!string.IsNullOrEmpty(wm))
                Environment.SetEnvironmentVariable("PBSTEALTH_WM", wm);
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

    static string GetHeader(HttpResponseMessage resp, string name)
    {
        return resp.Headers.TryGetValues(name, out var vals)
            ? (vals.FirstOrDefault() ?? "").Trim()
            : "";
    }

    static async Task<(bool Ok, byte[] Data, string Watermark, string Error)> FetchPayloadAsync(string key, string platform)
    {
        AssertRuntimeIntegrity();
        string trimmed = (key ?? "").Trim();
        if (trimmed.Length == 0) return (false, null, "", "enter license key");
        string hwid = Hwid();
        Exception lastErr = null;
        for (int attempt = 0; attempt < 3; attempt++)
        {
            try
            {
                using var clientEcdh = ECDiffieHellman.Create(ECCurve.NamedCurves.nistP256);
                string clientPubB64 = Convert.ToBase64String(clientEcdh.PublicKey.ExportSubjectPublicKeyInfo());
                var payloadReq = new Dictionary<string, string>
                {
                    ["key"] = trimmed,
                    ["hwid"] = hwid,
                    ["platform"] = platform,
                    ["client"] = "YORUR5R5 Pc",
                    ["game"] = Game,
                    ["app_version"] = Version,
                    ["client_pub_b64"] = clientPubB64
                };
                string json = JsonSerializer.Serialize(payloadReq);
                using var req = new HttpRequestMessage(HttpMethod.Post, Server + "/api/v1/payload");
                req.Headers.TryAddWithoutValidation("Cache-Control", "no-cache");
                req.Content = new StringContent(json, Encoding.UTF8, "application/json");
                using var resp = await Http.SendAsync(req).ConfigureAwait(false);
                if (resp.StatusCode == HttpStatusCode.Unauthorized || resp.StatusCode == HttpStatusCode.Forbidden)
                    return (false, null, "", "invalid key or no permission (HTTP " + (int)resp.StatusCode + ")");
                if ((int)resp.StatusCode == 426)
                    return (false, null, "", "loader outdated - please re-run /ps command");
                if ((int)resp.StatusCode == 429)
                    return (false, null, "", "too many requests - wait 15 minutes");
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
                    return (false, null, "", string.IsNullOrWhiteSpace(lockMsg) ? "service temporarily locked" : lockMsg);
                }
                if (!resp.IsSuccessStatusCode)
                    throw new InvalidOperationException("HTTP " + (int)resp.StatusCode);
                byte[] bytes = await resp.Content.ReadAsByteArrayAsync().ConfigureAwait(false);
                if (bytes == null || bytes.Length == 0)
                    throw new InvalidOperationException("empty response");
                string serverSha = GetHeader(resp, "X-Payload-Sha256");
                if (serverSha.Length != 64)
                    return (false, null, "", "payload hash missing");
                string actualSha = Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();
                if (!string.Equals(actualSha, serverSha, StringComparison.OrdinalIgnoreCase))
                    return (false, null, "", "payload hash mismatch");

                string encMode = GetHeader(resp, "X-Payload-Enc");
                if (!string.Equals(encMode, "pbv2", StringComparison.OrdinalIgnoreCase))
                    return (false, null, "", "insecure transport rejected");
                string serverPubB64 = GetHeader(resp, "X-Server-Pub");
                string nonceHex = GetHeader(resp, "X-Payload-Nonce");
                string ivB64 = GetHeader(resp, "X-Payload-Iv");
                string wmHex = GetHeader(resp, "X-Payload-Wm");
                if (string.IsNullOrEmpty(serverPubB64) || nonceHex.Length < 16 || string.IsNullOrEmpty(ivB64) || wmHex.Length != 16)
                    return (false, null, "", "invalid secure handshake headers");
                string keyCode = trimmed.ToUpperInvariant();
                string expectedWm = Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(keyCode + "|" + hwid + "|" + nonceHex)), 0, 8).ToLowerInvariant();
                if (!string.Equals(wmHex, expectedWm, StringComparison.OrdinalIgnoreCase))
                    return (false, null, "", "session watermark mismatch");
                byte[] serverPubRaw = Convert.FromBase64String(serverPubB64);
                byte[] iv = Convert.FromBase64String(ivB64);
                if (iv.Length != IvLen || bytes.Length <= TagLen)
                    return (false, null, "", "invalid secure envelope");

                byte[] sharedBits = null;
                byte[] metaBytes = null;
                byte[] kdfBuf = null;
                byte[] wrapKey = null;
                try
                {
                    using var serverEcdh = ECDiffieHellman.Create();
                    serverEcdh.ImportSubjectPublicKeyInfo(serverPubRaw, out _);
                    sharedBits = clientEcdh.DeriveRawSecretAgreement(serverEcdh.PublicKey);
                    metaBytes = Encoding.UTF8.GetBytes("|" + keyCode + "|" + hwid + "|" + nonceHex);
                    kdfBuf = new byte[sharedBits.Length + metaBytes.Length];
                    Buffer.BlockCopy(sharedBits, 0, kdfBuf, 0, sharedBits.Length);
                    Buffer.BlockCopy(metaBytes, 0, kdfBuf, sharedBits.Length, metaBytes.Length);
                    wrapKey = SHA256.HashData(kdfBuf);
                    byte[] aad = Encoding.UTF8.GetBytes("pbv2:" + platform + ":" + wmHex);
                    byte[] inner = new byte[bytes.Length - TagLen];
                    using (var aes = new AesGcm(wrapKey, TagLen))
                        aes.Decrypt(iv, bytes.AsSpan(0, bytes.Length - TagLen), bytes.AsSpan(bytes.Length - TagLen, TagLen), inner, aad);
                    return (true, inner, wmHex, "");
                }
                finally
                {
                    if (sharedBits != null) CryptographicOperations.ZeroMemory(sharedBits);
                    if (metaBytes != null) CryptographicOperations.ZeroMemory(metaBytes);
                    if (kdfBuf != null) CryptographicOperations.ZeroMemory(kdfBuf);
                    if (wrapKey != null) CryptographicOperations.ZeroMemory(wrapKey);
                    CryptographicOperations.ZeroMemory(bytes);
                }
            }
            catch (Exception e)
            {
                lastErr = e;
                if (attempt < 2) await Task.Delay(500 * (attempt + 1)).ConfigureAwait(false);
            }
        }
        _ = lastErr;
        return (false, null, "", "server unreachable");
    }

    static byte[] Unpack(byte[] blob)
    {
        byte[] magic = XorUnmask(VaultMagicXor);
        byte[] key = XorUnmask(VaultKeyXor);
        byte[] aad = XorUnmask(VaultAadXor);
        byte[] compressed = null;
        try
        {
            if (blob == null || blob.Length < magic.Length + IvLen + TagLen ||
                !blob.AsSpan(0, magic.Length).SequenceEqual(magic))
                throw new InvalidDataException("invalid payload");
            ReadOnlySpan<byte> iv = blob.AsSpan(magic.Length, IvLen);
            ReadOnlySpan<byte> tag = blob.AsSpan(blob.Length - TagLen, TagLen);
            ReadOnlySpan<byte> cipher = blob.AsSpan(magic.Length + IvLen, blob.Length - magic.Length - IvLen - TagLen);
            compressed = new byte[cipher.Length];
            using (var aes = new AesGcm(key, TagLen))
                aes.Decrypt(iv, cipher, tag, compressed, aad);
            using var input = new MemoryStream(compressed, writable: false);
            using var gz = new GZipStream(input, CompressionMode.Decompress);
            using var output = new MemoryStream();
            gz.CopyTo(output);
            return output.ToArray();
        }
        finally
        {
            CryptographicOperations.ZeroMemory(magic);
            CryptographicOperations.ZeroMemory(key);
            CryptographicOperations.ZeroMemory(aad);
            if (compressed != null) CryptographicOperations.ZeroMemory(compressed);
        }
    }
}

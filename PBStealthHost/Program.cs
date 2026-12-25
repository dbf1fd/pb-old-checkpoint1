using System.Drawing;
using System.IO.Compression;
using System.Net;
using System.Net.Http;
using System.Reflection;
using System.Runtime.ExceptionServices;
using System.Runtime.Loader;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Windows.Forms;

namespace PBStealthHost;

/// <summary>
/// Zero-Payload RAM-Only PC launcher. No PBStealth.dll or payload.bin is embedded.
/// Prompts for License Key, verifies with the license server (POST /api/v1/payload,
/// platform="pc"), verifies X-Payload-Sha256, decrypts AES-256-GCM + GZip strictly
/// in RAM, and invokes the assembly via AssemblyLoadContext.LoadFromStream.
/// </summary>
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

    static readonly HttpClient Http = new() { Timeout = TimeSpan.FromSeconds(20) };

    [STAThread]
    static int Main(string[] args)
    {
        Application.SetHighDpiMode(HighDpiMode.SystemAware);
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);

        try
        {
            byte[] encrypted = null;
            string verifiedKey = "";
            using (var gate = new HostKeyForm())
            {
                if (gate.ShowDialog() != DialogResult.OK || gate.EncryptedPayload == null)
                    return 0;
                encrypted = gate.EncryptedPayload;
                verifiedKey = gate.VerifiedKey;
            }
            if (!string.IsNullOrWhiteSpace(verifiedKey))
                Environment.SetEnvironmentVariable("PBSTEALTH_PREAUTH_KEY", verifiedKey);

            byte[] plain = Unpack(encrypted);
            CryptographicOperations.ZeroMemory(encrypted);
            try
            {
                using var ms = new MemoryStream(plain, writable: false);
                Assembly asm = AssemblyLoadContext.Default.LoadFromStream(ms);
                MethodInfo entry = asm.EntryPoint
                    ?? throw new InvalidOperationException("runtime entry point missing");
                object result = entry.Invoke(null, new object[] { args });
                return result is int code ? code : 0;
            }
            finally
            {
                CryptographicOperations.ZeroMemory(plain);
            }
        }
        catch (TargetInvocationException e) when (e.InnerException != null)
        {
            ExceptionDispatchInfo.Capture(e.InnerException).Throw();
            return 1;
        }
        catch (Exception e)
        {
            try
            {
                MessageBox.Show("ไม่สามารถเริ่มระบบได้:\n" + e.Message, "RuntimeBroker",
                    MessageBoxButtons.OK, MessageBoxIcon.Error);
            }
            catch { }
            return 1;
        }
    }

    internal static string Hwid()
    {
        object value = Microsoft.Win32.Registry.GetValue(
            @"HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Cryptography", "MachineGuid", null);
        string mid = value as string ?? "unknown-machine";
        byte[] hash = SHA256.HashData(Encoding.UTF8.GetBytes(mid));
        return Convert.ToHexString(hash).ToLowerInvariant();
    }

    internal static async Task<(bool Ok, byte[] Data, string Error)> FetchPayloadAsync(string key)
    {
        string trimmed = (key ?? "").Trim();
        if (string.IsNullOrWhiteSpace(trimmed))
            return (false, null, "กรุณาใส่คีย์ลิขสิทธิ์ก่อน");

        string json = JsonSerializer.Serialize(new
        {
            key = trimmed,
            hwid = Hwid(),
            platform = "pc",
            client = "YORUR5R5 Pc",
            game = Game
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
                    return (false, null, $"คีย์ไม่ถูกต้องหรือไม่มีสิทธิ์ใช้งาน (HTTP {(int)resp.StatusCode})");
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
                    return (false, null, string.IsNullOrWhiteSpace(lockMsg) ? "ระบบปิดปรับปรุงชั่วคราว" : lockMsg);
                }

                if (!resp.IsSuccessStatusCode)
                    throw new InvalidOperationException($"HTTP {(int)resp.StatusCode}");

                byte[] bytes = await resp.Content.ReadAsByteArrayAsync().ConfigureAwait(false);
                if (bytes == null || bytes.Length == 0)
                    throw new InvalidOperationException("empty response");

                string serverSha = "";
                if (resp.Headers.TryGetValues("X-Payload-Sha256", out var vals))
                    serverSha = (vals.FirstOrDefault() ?? "").Trim();
                if (serverSha.Length != 64)
                    return (false, null, "ตรวจสอบความถูกต้องของระบบไม่ผ่าน");
                string actualSha = Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();
                if (!string.Equals(actualSha, serverSha, StringComparison.OrdinalIgnoreCase))
                    return (false, null, "ตรวจสอบความถูกต้องของระบบไม่ผ่าน");
                return (true, bytes, "");
            }
            catch (Exception e)
            {
                lastErr = e;
                if (attempt < 2)
                    await Task.Delay(600 * (attempt + 1)).ConfigureAwait(false);
            }
        }
        _ = lastErr;
        return (false, null, "เชื่อมต่อเซิร์ฟเวอร์ไม่สำเร็จ กรุณาลองใหม่อีกครั้ง");
    }

    static byte[] Unpack(byte[] blob)
    {
        byte[] magic = Encoding.ASCII.GetBytes(Magic);
        if (blob == null || blob.Length < magic.Length + IvLen + TagLen ||
            !blob.AsSpan(0, magic.Length).SequenceEqual(magic))
            throw new InvalidDataException("ข้อมูลระบบไม่ถูกต้อง");

        ReadOnlySpan<byte> iv = blob.AsSpan(magic.Length, IvLen);
        ReadOnlySpan<byte> tag = blob.AsSpan(blob.Length - TagLen, TagLen);
        ReadOnlySpan<byte> cipher = blob.AsSpan(magic.Length + IvLen, blob.Length - magic.Length - IvLen - TagLen);
        byte[] key = SHA256.HashData(Encoding.UTF8.GetBytes(Secret + ":" + Salt));
        byte[] compressed = new byte[cipher.Length];
        try
        {
            using (var aes = new AesGcm(key, TagLen))
                aes.Decrypt(iv, cipher, tag, compressed, Encoding.UTF8.GetBytes(Aad));
            using var input = new MemoryStream(compressed, writable: false);
            using var gz = new GZipStream(input, CompressionMode.Decompress);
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

    sealed class HostKeyForm : Form
    {
        readonly TextBox _key;
        readonly Button _go;
        readonly Label _status;
        bool _busy;

        public byte[] EncryptedPayload { get; private set; }
        public string VerifiedKey { get; private set; } = "";

        public HostKeyForm()
        {
            Text = "RuntimeBroker";
            FormBorderStyle = FormBorderStyle.FixedDialog;
            MaximizeBox = false;
            MinimizeBox = false;
            StartPosition = FormStartPosition.CenterScreen;
            ClientSize = new Size(420, 230);
            BackColor = Color.FromArgb(20, 22, 28);
            ForeColor = Color.FromArgb(245, 245, 247);
            Font = new Font("Segoe UI", 9.5f);

            var title = new Label
            {
                Text = "RuntimeBroker",
                Left = 20, Top = 18, Width = 380, Height = 28,
                Font = new Font("Segoe UI Semibold", 13f),
                ForeColor = Color.White,
                TextAlign = ContentAlignment.MiddleCenter
            };
            var sub = new Label
            {
                Text = "กรุณาใส่ License Key เพื่อเข้าสู่ระบบ",
                Left = 20, Top = 50, Width = 380, Height = 20,
                ForeColor = Color.FromArgb(152, 152, 159),
                TextAlign = ContentAlignment.MiddleCenter
            };
            _key = new TextBox
            {
                Left = 36, Top = 84, Width = 348, Height = 30,
                BackColor = Color.FromArgb(34, 36, 44),
                ForeColor = Color.White,
                BorderStyle = BorderStyle.FixedSingle,
                Font = new Font("Consolas", 11f, FontStyle.Bold),
                TextAlign = HorizontalAlignment.Center,
                PlaceholderText = "XXXX-XXXX-XXXX"
            };
            _go = new Button
            {
                Text = "ยืนยันและเข้าสู่ระบบ",
                Left = 36, Top = 128, Width = 348, Height = 38,
                FlatStyle = FlatStyle.Flat,
                BackColor = Color.FromArgb(10, 132, 255),
                ForeColor = Color.White,
                Font = new Font("Segoe UI Semibold", 10.5f),
                Cursor = Cursors.Hand
            };
            _go.FlatAppearance.BorderSize = 0;
            _status = new Label
            {
                Text = "สถานะ: รอการยืนยันคีย์",
                Left = 20, Top = 178, Width = 380, Height = 36,
                ForeColor = Color.FromArgb(152, 152, 159),
                TextAlign = ContentAlignment.MiddleCenter
            };

            _go.Click += async (_, _) => await SubmitAsync();
            _key.KeyDown += async (_, e) =>
            {
                if (e.KeyCode == Keys.Enter)
                {
                    e.SuppressKeyPress = true;
                    await SubmitAsync();
                }
            };

            Controls.AddRange(new Control[] { title, sub, _key, _go, _status });
        }

        async Task SubmitAsync()
        {
            if (_busy) return;
            _busy = true;
            _go.Enabled = false;
            _status.ForeColor = Color.FromArgb(64, 156, 255);
            _status.Text = "กำลังตรวจสอบคีย์และเตรียมระบบ...";
            try
            {
                var (ok, data, err) = await FetchPayloadAsync(_key.Text);
                if (IsDisposed) return;
                if (ok && data != null)
                {
                    EncryptedPayload = data;
                    VerifiedKey = (_key.Text ?? "").Trim();
                    DialogResult = DialogResult.OK;
                    Close();
                }
                else
                {
                    _status.ForeColor = Color.FromArgb(255, 69, 58);
                    _status.Text = string.IsNullOrWhiteSpace(err) ? "ยืนยันคีย์ไม่สำเร็จ" : err;
                }
            }
            finally
            {
                _busy = false;
                if (!IsDisposed) _go.Enabled = true;
            }
        }
    }
}

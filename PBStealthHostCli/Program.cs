using System.IO.Compression;
using System.Net;
using System.Net.Http;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Reflection;
using System.Runtime.ExceptionServices;
using System.Runtime.Loader;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using QRCoder;

namespace PBStealthHostCli;

/// <summary>
/// Terminal/PowerShell Zero-Payload RAM-Only PC launcher.
/// 1) Prompts for License Key in Terminal -> fetches & verifies encrypted payload from server.
/// 2) Lets user pick an installed Chromium browser in Terminal.
/// 3) Lets user pick PC Panel or Mobile Remote (prints LAN URL + Unicode QR Code in Terminal).
/// 4) Decrypts PBStealth.dll strictly in RAM and runs it via AssemblyLoadContext.LoadFromStream.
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
        // Detached runner mode: started by the interactive CLI after setup completes
        // so closing PowerShell does not terminate the running game/panel process.
        if (args != null && args.Length > 0 && args[0] == "--run")
        {
            return RunDetached(args.Skip(1).ToArray());
        }

        Console.OutputEncoding = Encoding.UTF8;
        Console.InputEncoding = Encoding.UTF8;
        try { Console.Title = "YORUR5R5 Pc v0.8.46 (Terminal)"; } catch { }

        PrintHeader();

        try
        {
            var (encrypted, verifiedKey) = PromptAndFetchPayload();
            if (encrypted == null) return 0;
            CryptographicOperations.ZeroMemory(encrypted);

            string browserPath = PromptBrowser();
            bool mobileMode = PromptPanelMode();

            string remoteUrl = SaveLaunchConfig(browserPath, mobileMode);

            if (mobileMode && !string.IsNullOrEmpty(remoteUrl))
            {
                PrintMobileQr(remoteUrl);
                WriteLineColor("  กด Enter เพื่อเปิดเกมและปิดหน้าต่างนี้...", ConsoleColor.Gray);
                Console.ReadLine();
            }
            else
            {
                WriteLineColor("\n  [+] กำลังเปิด Panel บน PC...", ConsoleColor.Cyan);
            }

            string selfExe = Environment.ProcessPath;
            if (string.IsNullOrWhiteSpace(selfExe))
                throw new InvalidOperationException("cannot resolve launcher path");

            var psi = new System.Diagnostics.ProcessStartInfo
            {
                FileName = selfExe,
                Arguments = "--run",
                UseShellExecute = false,
                CreateNoWindow = true,
            };
            psi.Environment["PBSTEALTH_PREAUTH_KEY"] = verifiedKey;
            System.Diagnostics.Process.Start(psi);
            WriteLineColor("  [+] เริ่มระบบเรียบร้อยแล้ว — กำลังปิดหน้าต่าง Terminal...", ConsoleColor.Green);
            Thread.Sleep(600);
            return 0;
        }
        catch (Exception e)
        {
            WriteLineColor("\n  [!] ไม่สามารถเริ่มระบบได้: " + e.Message, ConsoleColor.Red);
            Console.WriteLine("\n  กด Enter เพื่อออก...");
            Console.ReadLine();
            return 1;
        }
    }

    static int RunDetached(string[] args)
    {
        try
        {
            string key = Environment.GetEnvironmentVariable("PBSTEALTH_PREAUTH_KEY") ?? "";
            if (string.IsNullOrWhiteSpace(key)) return 1;
            var (ok, encrypted, _) = FetchPayloadAsync(key).GetAwaiter().GetResult();
            if (!ok || encrypted == null) return 1;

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
        catch
        {
            return 1;
        }
    }

    static void PrintHeader()
    {
        Console.Clear();
        WriteLineColor("  ==================================================", ConsoleColor.DarkCyan);
        WriteLineColor("           YORUR5R5 Pc  v0.8.46 (Terminal)          ", ConsoleColor.Cyan);
        WriteLineColor("  ==================================================\n", ConsoleColor.DarkCyan);
    }

    static (byte[] Data, string Key) PromptAndFetchPayload()
    {
        while (true)
        {
            Console.ForegroundColor = ConsoleColor.White;
            Console.Write("  [1/3] ใส่ License Key (พิมพ์ q เพื่อออก): ");
            Console.ResetColor();
            string key = (Console.ReadLine() ?? "").Trim();
            if (string.Equals(key, "q", StringComparison.OrdinalIgnoreCase)) return (null, null);
            if (string.IsNullOrWhiteSpace(key))
            {
                WriteLineColor("  [!] กรุณาใส่คีย์ลิขสิทธิ์ก่อน\n", ConsoleColor.Yellow);
                continue;
            }

            WriteLineColor("  [*] กำลังตรวจสอบคีย์และเตรียมระบบ...", ConsoleColor.DarkGray);
            var (ok, data, err) = FetchPayloadAsync(key).GetAwaiter().GetResult();
            if (ok && data != null)
            {
                WriteLineColor("  [✓] ยืนยันคีย์สำเร็จ!\n", ConsoleColor.Green);
                return (data, key);
            }
            WriteLineColor("  [✗] " + (string.IsNullOrWhiteSpace(err) ? "ยืนยันคีย์ไม่สำเร็จ" : err) + "\n", ConsoleColor.Red);
        }
    }

    static string PromptBrowser()
    {
        var found = DetectBrowsers();
        if (found.Count == 0)
        {
            WriteLineColor("  [!] ไม่พบเบราว์เซอร์ Chromium ในระบบ (จะใช้ค่าเริ่มต้น)", ConsoleColor.Yellow);
            return "";
        }

        WriteLineColor("  [2/3] เลือกเบราว์เซอร์สำหรับเล่นเกม:", ConsoleColor.White);
        for (int i = 0; i < found.Count; i++)
        {
            Console.WriteLine($"        [{i + 1}] {found[i].Name}");
        }
        while (true)
        {
            Console.Write($"        เลือกหมายเลข (1-{found.Count}) [ค่าเริ่มต้น 1]: ");
            string raw = (Console.ReadLine() ?? "").Trim();
            if (string.IsNullOrEmpty(raw))
            {
                WriteLineColor($"  [✓] เลือก: {found[0].Name}\n", ConsoleColor.Green);
                return found[0].Path;
            }
            if (int.TryParse(raw, out int idx) && idx >= 1 && idx <= found.Count)
            {
                WriteLineColor($"  [✓] เลือก: {found[idx - 1].Name}\n", ConsoleColor.Green);
                return found[idx - 1].Path;
            }
            WriteLineColor("  [!] กรุณาเลือกหมายเลขที่ถูกต้อง", ConsoleColor.Yellow);
        }
    }

    static bool PromptPanelMode()
    {
        WriteLineColor("  [3/3] เลือกโหมดการปรับแต่ง Panel:", ConsoleColor.White);
        Console.WriteLine("        [1] เปิด Panel บน PC (ปกติ)");
        Console.WriteLine("        [2] ปรับผ่านมือถือ (แสดงลิงก์ + QR Code ใน Terminal)");
        while (true)
        {
            Console.Write("        เลือกโหมด (1 หรือ 2) [ค่าเริ่มต้น 1]: ");
            string raw = (Console.ReadLine() ?? "").Trim();
            if (string.IsNullOrEmpty(raw) || raw == "1")
            {
                WriteLineColor("  [✓] โหมด: Panel บน PC\n", ConsoleColor.Green);
                return false;
            }
            if (raw == "2")
            {
                WriteLineColor("  [✓] โหมด: ปรับผ่านมือถือ (Remote)\n", ConsoleColor.Green);
                return true;
            }
            WriteLineColor("  [!] กรุณาพิมพ์ 1 หรือ 2", ConsoleColor.Yellow);
        }
    }

    static List<(string Name, string Path)> DetectBrowsers()
    {
        string pf = Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles);
        string pf86 = Environment.GetFolderPath(Environment.SpecialFolder.ProgramFilesX86);
        string local = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);

        var candidates = new (string Name, string[] Paths)[]
        {
            ("Google Chrome", new[] {
                Path.Combine(pf, @"Google\Chrome\Application\chrome.exe"),
                Path.Combine(pf86, @"Google\Chrome\Application\chrome.exe"),
                Path.Combine(local, @"Google\Chrome\Application\chrome.exe"),
            }),
            ("Brave Browser", new[] {
                Path.Combine(pf, @"BraveSoftware\Brave-Browser\Application\brave.exe"),
                Path.Combine(pf86, @"BraveSoftware\Brave-Browser\Application\brave.exe"),
                Path.Combine(local, @"BraveSoftware\Brave-Browser\Application\brave.exe"),
            }),
            ("Microsoft Edge", new[] {
                Path.Combine(pf86, @"Microsoft\Edge\Application\msedge.exe"),
                Path.Combine(pf, @"Microsoft\Edge\Application\msedge.exe"),
            }),
            ("Opera GX / Opera", new[] {
                Path.Combine(local, @"Programs\Opera GX\opera.exe"),
                Path.Combine(local, @"Programs\Opera\opera.exe"),
            }),
            ("Vivaldi", new[] {
                Path.Combine(local, @"Vivaldi\Application\vivaldi.exe"),
                Path.Combine(pf, @"Vivaldi\Application\vivaldi.exe"),
            }),
        };

        var list = new List<(string, string)>();
        foreach (var c in candidates)
        {
            foreach (var p in c.Paths)
            {
                if (File.Exists(p))
                {
                    list.Add((c.Name, p));
                    break;
                }
            }
        }
        return list;
    }

    static string SaveLaunchConfig(string browserPath, bool mobileMode)
    {
        string dir = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "PBStealth");
        Directory.CreateDirectory(dir);
        string cfgPath = Path.Combine(dir, "config.json");

        var dict = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
        if (File.Exists(cfgPath))
        {
            try
            {
                var existing = JsonSerializer.Deserialize<Dictionary<string, string>>(File.ReadAllText(cfgPath));
                if (existing != null)
                    foreach (var kv in existing) dict[kv.Key] = kv.Value;
            }
            catch { }
        }

        if (!string.IsNullOrWhiteSpace(browserPath))
            dict["browserPath"] = browserPath;

        string url = "";
        if (mobileMode)
        {
            if (!dict.TryGetValue("remoteToken", out string tok) || string.IsNullOrWhiteSpace(tok))
                tok = Convert.ToHexString(RandomNumberGenerator.GetBytes(12)).ToLowerInvariant();
            if (!dict.TryGetValue("remotePort", out string portStr) || !int.TryParse(portStr, out int port) || port < 1024 || port > 65535)
                port = 47831;

            dict["remoteEnabled"] = "true";
            dict["remoteHidePcPanel"] = "true";
            dict["remoteToken"] = tok;
            dict["remotePort"] = port.ToString();

            string lanIp = GetLanIpv4();
            url = $"http://{lanIp}:{port}/?t={tok}";
        }
        else
        {
            dict["remoteEnabled"] = "false";
            dict["remoteHidePcPanel"] = "false";
        }

        try
        {
            if (File.Exists(cfgPath))
                File.SetAttributes(cfgPath, FileAttributes.Normal);
            File.WriteAllText(cfgPath, JsonSerializer.Serialize(dict, new JsonSerializerOptions { WriteIndented = true }));
        }
        catch { }
        return url;
    }

    static string GetLanIpv4()
    {
        try
        {
            foreach (var ni in NetworkInterface.GetAllNetworkInterfaces())
            {
                if (ni.OperationalStatus != OperationalStatus.Up) continue;
                if (ni.NetworkInterfaceType == NetworkInterfaceType.Loopback ||
                    ni.NetworkInterfaceType == NetworkInterfaceType.Tunnel) continue;
                foreach (var ua in ni.GetIPProperties().UnicastAddresses)
                {
                    if (ua.Address.AddressFamily == AddressFamily.InterNetwork &&
                        !IPAddress.IsLoopback(ua.Address))
                    {
                        string ip = ua.Address.ToString();
                        if (ip.StartsWith("192.168.") || ip.StartsWith("10.") || ip.StartsWith("172."))
                            return ip;
                    }
                }
            }
        }
        catch { }
        return "127.0.0.1";
    }

    static void PrintMobileQr(string url)
    {
        WriteLineColor("  ==================================================", ConsoleColor.DarkCyan);
        WriteLineColor("       สแกน QR Code ด้วยมือถือ (Wi-Fi วงเดียวกัน)      ", ConsoleColor.Cyan);
        WriteLineColor("  ==================================================", ConsoleColor.DarkCyan);
        WriteLineColor($"  Link: {url}\n", ConsoleColor.Yellow);

        try
        {
            using var gen = new QRCodeGenerator();
            using var data = gen.CreateQrCode(url, QRCodeGenerator.ECCLevel.M);
            // Compact half-block Unicode QR so it fits cleanly in standard PowerShell/Terminal
            var matrix = data.ModuleMatrix;
            int n = matrix.Count;
            Console.BackgroundColor = ConsoleColor.Black;
            Console.ForegroundColor = ConsoleColor.White;
            for (int y = 0; y < n; y += 2)
            {
                var sb = new StringBuilder("    ");
                for (int x = 0; x < n; x++)
                {
                    bool top = matrix[y][x];
                    bool bot = (y + 1 < n) && matrix[y + 1][x];
                    // Inverted so white quiet-zone surrounds black modules on dark terminal
                    if (!top && !bot) sb.Append('█');
                    else if (!top && bot) sb.Append('▀');
                    else if (top && !bot) sb.Append('▄');
                    else sb.Append(' ');
                }
                Console.WriteLine(sb.ToString());
            }
            Console.ResetColor();
            Console.WriteLine();
        }
        catch
        {
            WriteLineColor("  (ไม่สามารถวาด QR ในหน้าต่างนี้ได้ กรุณาเปิดลิงก์ด้านบนบนมือถือแทน)\n", ConsoleColor.DarkGray);
        }
    }

    static string Hwid()
    {
        object value = Microsoft.Win32.Registry.GetValue(
            @"HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Cryptography", "MachineGuid", null);
        string mid = value as string ?? "unknown-machine";
        byte[] hash = SHA256.HashData(Encoding.UTF8.GetBytes(mid));
        return Convert.ToHexString(hash).ToLowerInvariant();
    }

    static async Task<(bool Ok, byte[] Data, string Error)> FetchPayloadAsync(string key)
    {
        string json = JsonSerializer.Serialize(new
        {
            key = key.Trim(),
            hwid = Hwid(),
            platform = "pc",
            client = "YORUR5R5 Pc CLI",
            game = Game
        });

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
            catch
            {
                if (attempt < 2)
                    await Task.Delay(600 * (attempt + 1)).ConfigureAwait(false);
            }
        }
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

    static void WriteLineColor(string text, ConsoleColor color)
    {
        var prev = Console.ForegroundColor;
        Console.ForegroundColor = color;
        Console.WriteLine(text);
        Console.ForegroundColor = prev;
    }
}

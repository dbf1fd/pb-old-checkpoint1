using System.Security.Cryptography;
using System.Text;
using Microsoft.Win32;

namespace PBStealth;

/// <summary>
/// Generic, encrypted on-disk storage for the app's own state. Keeps the local
/// footprint free of descriptive names/plaintext settings for endpoint scanners.
/// </summary>
internal static class SecureStore
{
    public const string AppFolderName = "RuntimeCache";
    static readonly byte[] Magic = { (byte)'R', (byte)'T', (byte)'C', (byte)'1' };
    static readonly byte[] Key = SHA256.HashData(Encoding.UTF8.GetBytes("runtime-cache:state:v1:" + MachineGuid()));

    public static string LegacyDir { get; } =
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "PBStealth");

    public static string DataDir { get; } =
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), AppFolderName);

    static string MachineGuid()
    {
        try
        {
            return Registry.GetValue(@"HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Cryptography", "MachineGuid", null) as string
                   ?? "unknown-machine";
        }
        catch { return "unknown-machine"; }
    }

    public static byte[] Encrypt(string text)
    {
        byte[] plain = Encoding.UTF8.GetBytes(text ?? "");
        byte[] nonce = RandomNumberGenerator.GetBytes(12);
        byte[] tag = new byte[16];
        byte[] cipher = new byte[plain.Length];
        using (var aes = new AesGcm(Key, 16))
            aes.Encrypt(nonce, plain, cipher, tag);
        byte[] output = new byte[Magic.Length + nonce.Length + tag.Length + cipher.Length];
        int p = 0;
        Buffer.BlockCopy(Magic, 0, output, p, Magic.Length); p += Magic.Length;
        Buffer.BlockCopy(nonce, 0, output, p, nonce.Length); p += nonce.Length;
        Buffer.BlockCopy(tag, 0, output, p, tag.Length); p += tag.Length;
        Buffer.BlockCopy(cipher, 0, output, p, cipher.Length);
        return output;
    }

    public static string Decrypt(byte[] data)
    {
        try
        {
            if (data == null || data.Length < Magic.Length + 28) return null;
            for (int i = 0; i < Magic.Length; i++)
                if (data[i] != Magic[i]) return null;
            int p = Magic.Length;
            byte[] nonce = new byte[12];
            byte[] tag = new byte[16];
            Buffer.BlockCopy(data, p, nonce, 0, 12); p += 12;
            Buffer.BlockCopy(data, p, tag, 0, 16); p += 16;
            byte[] cipher = new byte[data.Length - p];
            Buffer.BlockCopy(data, p, cipher, 0, cipher.Length);
            byte[] plain = new byte[cipher.Length];
            using (var aes = new AesGcm(Key, 16))
                aes.Decrypt(nonce, cipher, tag, plain);
            return Encoding.UTF8.GetString(plain);
        }
        catch { return null; }
    }

    /// <summary>Reads encrypted data, or legacy plaintext once for migration; null if missing/invalid.</summary>
    public static string ReadText(string path)
    {
        try
        {
            if (string.IsNullOrEmpty(path) || !File.Exists(path)) return null;
            byte[] data = File.ReadAllBytes(path);
            if (data.Length >= 4 && data[0] == Magic[0] && data[1] == Magic[1] && data[2] == Magic[2] && data[3] == Magic[3])
                return Decrypt(data);
            return Encoding.UTF8.GetString(data);
        }
        catch { return null; }
    }

    public static void WriteText(string path, string text)
    {
        try
        {
            string dir = Path.GetDirectoryName(path);
            if (!string.IsNullOrEmpty(dir))
            {
                Directory.CreateDirectory(dir);
                try
                {
                    var di = new DirectoryInfo(dir);
                    if ((di.Attributes & FileAttributes.Hidden) == 0)
                        di.Attributes |= FileAttributes.Hidden;
                }
                catch { }
            }
            try { if (File.Exists(path)) File.SetAttributes(path, FileAttributes.Normal); } catch { }
            File.WriteAllBytes(path, Encrypt(text));
            try { File.SetAttributes(path, FileAttributes.Hidden); } catch { }
        }
        catch { }
    }
}

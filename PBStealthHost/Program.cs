using System.IO.Compression;
using System.Reflection;
using System.Runtime.ExceptionServices;
using System.Runtime.Loader;
using System.Security.Cryptography;
using System.Text;
using System.Windows.Forms;

namespace PBStealthHost;

/// <summary>
/// Small customer launcher. The real PBStealth assembly is stored gzip-compressed
/// and AES-256-GCM encrypted inside payload.bin, decrypted in memory and loaded
/// with AssemblyLoadContext. This raises reverse-engineering effort; the key is
/// still client-side, so it is not a commercial packer.
/// </summary>
internal static class Program
{
    const string ResourceName = "PBStealthHost.payload.bin";
    const string Magic = "PBVAULT1";
    const string Aad = "pbstealth:pc:v1";
    const string Salt = "yorur-pbstealth-pc-vault-2026";
    const string Secret = "pbstealth-host-2f9c4e7a1b6d8053";
    const int IvLen = 12;
    const int TagLen = 16;

    [STAThread]
    static int Main(string[] args)
    {
        try
        {
            byte[] plain = Unpack();
            try
            {
                using var ms = new MemoryStream(plain, writable: false);
                Assembly asm = AssemblyLoadContext.Default.LoadFromStream(ms);
                MethodInfo entry = asm.EntryPoint
                    ?? throw new InvalidOperationException("packed assembly has no entry point");
                object result = entry.Invoke(null, new object[] { args });
                return result is int code ? code : 0;
            }
            finally
            {
                Array.Clear(plain, 0, plain.Length);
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
                MessageBox.Show("PBStealth failed to start:\n" + e.Message, "YORUR5R5 Pc",
                    MessageBoxButtons.OK, MessageBoxIcon.Error);
            }
            catch { }
            return 1;
        }
    }

    static byte[] Unpack()
    {
        using Stream res = Assembly.GetExecutingAssembly().GetManifestResourceStream(ResourceName)
            ?? throw new InvalidOperationException("embedded payload missing");
        using var ms = new MemoryStream();
        res.CopyTo(ms);
        byte[] blob = ms.ToArray();

        byte[] magic = Encoding.ASCII.GetBytes(Magic);
        if (blob.Length < magic.Length + IvLen + TagLen ||
            !blob.AsSpan(0, magic.Length).SequenceEqual(magic))
            throw new InvalidDataException("payload header invalid");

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
}

using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text;

namespace PBStealth;

/// <summary>
/// license.dat = base64(HMAC-SHA256(key, MachineGuid)). BCrypt is used through
/// .NET's HMAC implementation; the file format matches the native tool so one
/// key rotates both.
/// </summary>
internal static class LicenseGate
{
    static readonly byte[] Key =
    {
        0x9e, 0x2b, 0x51, 0x77, 0x0c, 0x6a, 0xd4, 0x18, 0x33, 0x87, 0xaf, 0x05, 0x6d, 0xc1, 0x48, 0xb2,
        0x74, 0x19, 0xe5, 0x80, 0x2f, 0x9a, 0xcd, 0x63, 0x11, 0xbe, 0xf7, 0x3a, 0x58, 0x02, 0x9d, 0xe6,
    };

    public static string MachineId()
    {
        object value = Microsoft.Win32.Registry.GetValue(
            @"HKEY_LOCAL_MACHINE\SOFTWARE\Microsoft\Cryptography", "MachineGuid", null);
        return value as string ?? "unknown-machine";
    }

    public static bool Verify(string path, out string error)
    {
        error = "";
        if (!File.Exists(path)) { error = "license.dat not found"; return false; }
        try
        {
            byte[] sig = Convert.FromBase64String(File.ReadAllText(path).Trim());
            if (sig.Length != 32) { error = "license signature must be 32 bytes"; return false; }
            byte[] mac = HMACSHA256.HashData(Key, Encoding.UTF8.GetBytes(MachineId()));
            if (!CryptographicOperations.FixedTimeEquals(sig, mac))
            {
                error = "license does not match this machine (" + MachineId() + ")";
                return false;
            }
            return true;
        }
        catch (Exception e)
        {
            error = "license invalid: " + e.Message;
            return false;
        }
    }

    public static bool Mint(string path, out string error)
    {
        error = "";
        try
        {
            byte[] mac = HMACSHA256.HashData(Key, Encoding.UTF8.GetBytes(MachineId()));
            File.WriteAllText(path, Convert.ToBase64String(mac));
            return true;
        }
        catch (Exception e)
        {
            error = e.Message;
            return false;
        }
    }
}

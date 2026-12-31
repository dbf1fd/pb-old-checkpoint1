using System.Runtime.InteropServices;
using System.Text.Json;

namespace PBStealth;

/// <summary>
/// Deterministic mobile device profile shared by pc-fulloption (when mobile bypass is on)
/// and pc-bypassmobile. Mirrors PBStealthLite payload V3: 38 global phones, Thai-market
/// weights, tier matched to real hardware (x86 PC = upper-mid/mid, never flagship), and a
/// profile id persisted per Windows HWID so clearing browser data never changes the model.
/// </summary>
public sealed class DeviceProfile
{
    public int Id;
    public string Brand = "";
    public string Model = "";
    public int Android;
    public string Gpu = "";
    public int Sw, Sh;
    public double Dpr;
    public int Tp, Hc, Dm, Hz, Tier, Weight;
    public string Pf = "Linux armv8l";
    public string Ua = "";
    public string Br = "";
    public const int ChromeMajor = 159;
    public const string ChromeFull = "159.0.8154.113";

    public int ResW => (int)Math.Round(Sw * Dpr, MidpointRounding.AwayFromZero);
    public int ResH => (int)Math.Round(Sh * Dpr, MidpointRounding.AwayFromZero);
    public string Cpv => Android + ".0.0";

    static readonly (string Brand, string Model, int Android, string Gpu, int Sw, int Sh, double Dpr, int Tp, int Hc, int Hz, int Tier, int Weight)[] Defs =
    {
        ("Samsung", "SM-S918B", 16, "ANGLE (Qualcomm, Adreno (TM) 740, OpenGL ES 3.2)", 411, 882, 3.5, 5, 8, 120, 3, 4),
        ("Samsung", "SM-S916B", 15, "ANGLE (Qualcomm, Adreno (TM) 740, OpenGL ES 3.2)", 411, 891, 2.625, 5, 8, 120, 3, 2),
        ("Samsung", "SM-S911B", 15, "ANGLE (Qualcomm, Adreno (TM) 740, OpenGL ES 3.2)", 411, 891, 2.625, 5, 8, 120, 3, 3),
        ("Samsung", "SM-S928B", 16, "ANGLE (Qualcomm, Adreno (TM) 750, OpenGL ES 3.2)", 411, 891, 3.5, 10, 8, 120, 3, 4),
        ("Samsung", "SM-S938B", 16, "ANGLE (Qualcomm, Adreno (TM) 830, OpenGL ES 3.2)", 411, 891, 3.5, 10, 8, 120, 3, 3),
        ("Samsung", "SM-S921B", 16, "ANGLE (Samsung Xclipse 940) on Vulkan 1.3.279", 411, 891, 2.625, 10, 10, 120, 3, 3),
        ("Samsung", "SM-S926B", 16, "ANGLE (Samsung Xclipse 940) on Vulkan 1.3.279", 411, 891, 3.5, 10, 10, 120, 3, 2),
        ("Samsung", "SM-A566B", 16, "ANGLE (Samsung Xclipse 540) on Vulkan 1.3.279", 411, 891, 2.625, 5, 8, 120, 2, 5),
        ("Samsung", "SM-A556B", 15, "ANGLE (Samsung Xclipse 530) on Vulkan 1.3.279", 411, 891, 2.625, 5, 8, 120, 1, 6),
        ("Xiaomi", "2211133G", 15, "ANGLE (Qualcomm, Adreno (TM) 740, OpenGL ES 3.2)", 393, 873, 2.75, 5, 8, 120, 3, 3),
        ("Xiaomi", "23127PN0CG", 16, "ANGLE (Qualcomm, Adreno (TM) 750, OpenGL ES 3.2)", 400, 890, 3, 5, 8, 120, 3, 3),
        ("Xiaomi", "2405CPX3DG", 16, "ANGLE (Qualcomm, Adreno (TM) 750, OpenGL ES 3.2)", 411, 914, 3.5, 10, 8, 120, 3, 1),
        ("Xiaomi", "24129PN74G", 16, "ANGLE (Qualcomm, Adreno (TM) 830, OpenGL ES 3.2)", 400, 890, 3, 5, 8, 120, 3, 2),
        ("Xiaomi", "2306EPN60G", 15, "ANGLE (ARM, Mali-G610 MC6, OpenGL ES 3.2)", 444, 986, 2.75, 5, 8, 144, 2, 4),
        ("Xiaomi", "2407FPN8EG", 16, "ANGLE (ARM, Mali-G720-Immortalis MC12, OpenGL ES 3.2)", 444, 986, 2.75, 5, 8, 144, 3, 3),
        ("Xiaomi", "2312DRA50G", 16, "ANGLE (Qualcomm, Adreno (TM) 710, OpenGL ES 3.2)", 444, 986, 2.75, 5, 8, 120, 1, 5),
        ("Xiaomi", "24069PC21G", 16, "ANGLE (Qualcomm, Adreno (TM) 735, OpenGL ES 3.2)", 444, 986, 2.75, 5, 8, 120, 2, 2),
        ("Xiaomi", "2311DRK48G", 16, "ANGLE (ARM, Mali-G615 MC6, OpenGL ES 3.2)", 444, 986, 2.75, 5, 8, 120, 2, 1),
        ("OPPO", "CPH2651", 16, "ANGLE (ARM, Mali-G925-Immortalis MC12, OpenGL ES 3.2)", 419, 920, 3, 10, 8, 120, 3, 2),
        ("OPPO", "CPH2659", 16, "ANGLE (ARM, Mali-G925-Immortalis MC12, OpenGL ES 3.2)", 449, 988, 2.8125, 10, 8, 120, 3, 2),
        ("OPPO", "CPH2629", 15, "ANGLE (ARM, Mali-G615 MC2, OpenGL ES 3.2)", 411, 919, 2.625, 5, 8, 120, 2, 4),
        ("OPPO", "CPH2625", 15, "ANGLE (ARM, Mali-G615 MC2, OpenGL ES 3.2)", 411, 919, 2.625, 5, 8, 120, 1, 5),
        ("vivo", "V2308", 16, "ANGLE (ARM, Mali-G720-Immortalis MC12, OpenGL ES 3.2)", 420, 933, 3, 10, 8, 120, 3, 2),
        ("vivo", "V2415", 16, "ANGLE (ARM, Mali-G925-Immortalis MC12, OpenGL ES 3.2)", 420, 933, 3, 10, 8, 120, 3, 3),
        ("vivo", "V2348", 15, "ANGLE (Qualcomm, Adreno (TM) 720, OpenGL ES 3.2)", 420, 933, 3, 5, 8, 120, 2, 7),
        ("realme", "RMX5011", 15, "ANGLE (Qualcomm, Adreno (TM) 830, OpenGL ES 3.2)", 449, 988, 2.8125, 10, 8, 120, 3, 2),
        ("realme", "RMX3851", 15, "ANGLE (Qualcomm, Adreno (TM) 735, OpenGL ES 3.2)", 449, 988, 2.8125, 10, 8, 120, 2, 4),
        ("realme", "RMX3840", 15, "ANGLE (Qualcomm, Adreno (TM) 710, OpenGL ES 3.2)", 411, 919, 2.625, 5, 8, 120, 1, 3),
        ("realme", "RMX3921", 15, "ANGLE (Qualcomm, Adreno (TM) 710, OpenGL ES 3.2)", 411, 919, 2.625, 5, 8, 120, 1, 3),
        ("Google", "Pixel 7", 16, "ANGLE (ARM, Mali-G710, OpenGL ES 3.2)", 411, 914, 2.625, 5, 8, 90, 3, 1),
        ("Google", "Pixel 8", 16, "ANGLE (ARM, Mali-G715, OpenGL ES 3.2)", 411, 914, 2.625, 5, 9, 120, 3, 1),
        ("Google", "Pixel 8 Pro", 16, "ANGLE (ARM, Mali-G715, OpenGL ES 3.2)", 448, 997, 3, 5, 9, 120, 3, 1),
        ("OnePlus", "CPH2449", 15, "ANGLE (Qualcomm, Adreno (TM) 740, OpenGL ES 3.2)", 411, 919, 3.5, 5, 8, 120, 3, 1),
        ("OnePlus", "CPH2581", 16, "ANGLE (Qualcomm, Adreno (TM) 750, OpenGL ES 3.2)", 411, 905, 3.5, 5, 8, 120, 3, 1),
        ("OnePlus", "CPH2649", 16, "ANGLE (Qualcomm, Adreno (TM) 830, OpenGL ES 3.2)", 411, 905, 3.5, 10, 8, 120, 3, 1),
        ("ASUS", "AI2401", 15, "ANGLE (Qualcomm, Adreno (TM) 750, OpenGL ES 3.2)", 411, 914, 2.625, 10, 8, 120, 3, 1),
        ("Nothing", "A065", 15, "ANGLE (Qualcomm, Adreno (TM) 730, OpenGL ES 3.2)", 411, 919, 2.625, 5, 8, 120, 3, 1),
        ("nubia", "NX769J", 15, "ANGLE (Qualcomm, Adreno (TM) 750, OpenGL ES 3.2)", 446, 992, 2.5, 10, 8, 120, 3, 1),
    };

    static readonly DeviceProfile[] Profiles = BuildProfiles();
    static readonly object _lock = new();
    static DeviceProfile _active;

    public static DeviceProfile Active
    {
        get
        {
            if (_active != null) return _active;
            lock (_lock)
            {
                return _active ??= Load();
            }
        }
    }

    public static DeviceProfile[] All => Profiles;

    static DeviceProfile[] BuildProfiles()
    {
        var list = new DeviceProfile[Defs.Length];
        for (int i = 0; i < Defs.Length; i++)
        {
            var d = Defs[i];
            list[i] = new DeviceProfile
            {
                Id = i + 1,
                Brand = d.Brand,
                Model = d.Model,
                Android = d.Android,
                Gpu = d.Gpu,
                Sw = d.Sw,
                Sh = d.Sh,
                Dpr = d.Dpr,
                Tp = d.Tp,
                Hc = d.Hc,
                Dm = 8,
                Hz = d.Hz,
                Tier = d.Tier,
                Weight = d.Weight,
                Pf = "Linux armv8l",
                Ua = "Mozilla/5.0 (Linux; Android " + d.Android + "; " + d.Model +
                     ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + ChromeMajor + ".0.0.0 Mobile Safari/537.36",
                Br = "Chromium " + ChromeMajor + "|Google Chrome " + ChromeMajor + "|Not_A Brand 24",
            };
        }
        return list;
    }

    static uint Hash32(string s)
    {
        uint h = 2166136261u;
        for (int i = 0; i < s.Length; i++) { h ^= s[i]; h *= 16777619u; }
        h ^= h >> 16; h *= 2246822507u; h ^= h >> 13; h *= 3266489909u; h ^= h >> 16;
        return h;
    }

    static DeviceProfile Choose(string seed, int tier)
    {
        var pool = Profiles.Where(p => p.Tier == tier).ToArray();
        if (pool.Length == 0) pool = Profiles;
        int total = 0;
        foreach (var p in pool) total += p.Weight;
        uint r = Hash32(seed + "|pb-device|v3|" + tier) % (uint)Math.Max(1, total);
        foreach (var p in pool)
        {
            if (r < (uint)p.Weight) return p;
            r -= (uint)p.Weight;
        }
        return pool[0];
    }

    [DllImport("kernel32.dll")]
    static extern bool GlobalMemoryStatusEx(ref MEMORYSTATUSEX lpBuffer);

    [StructLayout(LayoutKind.Sequential)]
    struct MEMORYSTATUSEX
    {
        public uint dwLength;
        public uint dwMemoryLoad;
        public ulong ullTotalPhys;
        public ulong ullAvailPhys;
        public ulong ullTotalPageFile;
        public ulong ullAvailPageFile;
        public ulong ullTotalVirtual;
        public ulong ullAvailVirtual;
        public ulong ullAvailExtendedVirtual;
    }

    static long TotalRamMb()
    {
        try
        {
            var m = new MEMORYSTATUSEX { dwLength = (uint)Marshal.SizeOf<MEMORYSTATUSEX>() };
            if (GlobalMemoryStatusEx(ref m)) return (long)(m.ullTotalPhys / (1024UL * 1024UL));
        }
        catch { }
        return 0;
    }

    /// <summary>x86 PC is treated like PBStealthLite's x86 emulator class: never flagship.
    /// Weak host (<=4 cores or <4 GB RAM) -> tier 1 mid, otherwise tier 2 upper-mid.</summary>
    static int DetectTier()
    {
        int cores = Environment.ProcessorCount;
        long memMb = TotalRamMb();
        if (cores <= 4 || (memMb > 0 && memMb < 4096)) return 1;
        return 2;
    }

    static DeviceProfile Load()
    {
        string hwid = "";
        try { hwid = LicenseClient.Hwid() ?? ""; } catch { }
        if (string.IsNullOrEmpty(hwid)) hwid = "unknown-machine";
        string path = Path.Combine(Program.DataDir, "device.dat");
        try
        {
            string txt = SecureStore.ReadText(path);
            if (!string.IsNullOrWhiteSpace(txt))
            {
                using var doc = JsonDocument.Parse(txt);
                var r = doc.RootElement;
                if (r.ValueKind == JsonValueKind.Object &&
                    r.TryGetProperty("hwid", out var h) && h.ValueKind == JsonValueKind.String &&
                    string.Equals(h.GetString(), hwid, StringComparison.OrdinalIgnoreCase))
                {
                    string savedModel = r.TryGetProperty("model", out var mm) && mm.ValueKind == JsonValueKind.String ? mm.GetString() ?? "" : "";
                    int pid = r.TryGetProperty("profileId", out var pi) && pi.TryGetInt32(out int v) ? v : 0;
                    DeviceProfile found = null;
                    if (pid >= 1 && pid <= Profiles.Length && Profiles[pid - 1].Model == savedModel) found = Profiles[pid - 1];
                    if (found == null && !string.IsNullOrEmpty(savedModel)) found = Profiles.FirstOrDefault(p => p.Model == savedModel);
                    if (found != null) return found;
                }
            }
        }
        catch { }
        int tier = DetectTier();
        var p = Choose(hwid, tier);
        try
        {
            var rec = new Dictionary<string, object>
            {
                ["version"] = 3,
                ["hwid"] = hwid,
                ["profileId"] = p.Id,
                ["tier"] = tier,
                ["model"] = p.Model,
            };
            SecureStore.WriteText(path, JsonSerializer.Serialize(rec));
        }
        catch { }
        return p;
    }

    /// <summary>Profile payload consumed by Probe.MobileSpoofJs and GuardWireShield JS.</summary>
    public string ToJsJson()
    {
        var brands = new object[]
        {
            new Dictionary<string, string> { ["brand"] = "Chromium", ["version"] = ChromeMajor.ToString() },
            new Dictionary<string, string> { ["brand"] = "Google Chrome", ["version"] = ChromeMajor.ToString() },
            new Dictionary<string, string> { ["brand"] = "Not_A Brand", ["version"] = "24" },
        };
        var fullList = new object[]
        {
            new Dictionary<string, string> { ["brand"] = "Chromium", ["version"] = ChromeFull },
            new Dictionary<string, string> { ["brand"] = "Google Chrome", ["version"] = ChromeFull },
            new Dictionary<string, string> { ["brand"] = "Not_A Brand", ["version"] = "24.0.0.0" },
        };
        var o = new Dictionary<string, object>
        {
            ["id"] = Id,
            ["brand"] = Brand,
            ["model"] = Model,
            ["android"] = Android,
            ["cpv"] = Cpv,
            ["gpu"] = Gpu,
            ["sw"] = Sw,
            ["sh"] = Sh,
            ["dpr"] = Dpr,
            ["resW"] = ResW,
            ["resH"] = ResH,
            ["tp"] = Tp,
            ["hc"] = Hc,
            ["dm"] = Dm,
            ["hz"] = Hz,
            ["pf"] = Pf,
            ["ca"] = "arm",
            ["cb"] = "64",
            ["cw"] = false,
            ["cp"] = "Android",
            ["ar"] = 48000,
            ["cd"] = 24,
            ["md"] = "a0o1v0",
            ["ua"] = Ua,
            ["br"] = Br,
            ["brands"] = brands,
            ["fullVersion"] = ChromeFull,
            ["fullVersionList"] = fullList,
            ["tier"] = Tier,
            ["weight"] = Weight,
        };
        return JsonSerializer.Serialize(o);
    }
}

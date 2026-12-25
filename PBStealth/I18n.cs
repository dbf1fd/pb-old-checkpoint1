using System.Drawing;
using System.Reflection;

namespace PBStealth;

/// <summary>
/// TH/EN UI language switch (persisted in config.json "lang") plus the shared
/// brand name and embedded logo used by every window.
/// </summary>
public static class I18n
{
    public static string Lang = "th";   // "th" | "en"

    /// <summary>Thai first, English second — pick by the current language.</summary>
    public static string L(string th, string en) => Lang == "en" ? en : th;

    public static bool IsEn => Lang == "en";

    /// <summary>Label on the switch button: shows the language it switches TO.</summary>
    public static string SwitchLabel => IsEn ? "ไทย" : "EN";

    public const string Brand = "RuntimeBroker";
    public static string BrandVersion => Brand + " v" + Program.Version;

    static Image _logo;

    /// <summary>Embedded brand.png (needs the PBStealth assembly, not a satellite).</summary>
    public static Image Logo
    {
        get
        {
            if (_logo != null) return _logo;
            try
            {
                using var s = Assembly.GetExecutingAssembly()
                    .GetManifestResourceStream("PBStealth.brand.png");
                if (s != null) _logo = Image.FromStream(s);
            }
            catch { }
            return _logo;
        }
    }
}

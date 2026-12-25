using System.Diagnostics;
using Microsoft.Win32;

namespace PBExternalDMA;

public static class BrowserLauncher
{
    static readonly string[] KnownExe =
    {
        "chrome.exe", "brave.exe", "msedge.exe", "opera.exe", "opera_gx.exe", "vivaldi.exe", "chromium.exe"
    };

    public static string FindBrowser(string preferred)
    {
        if (!string.IsNullOrWhiteSpace(preferred) && File.Exists(preferred)) return preferred;
        foreach (var exe in KnownExe)
        {
            foreach (var hive in new[] { RegistryHive.LocalMachine, RegistryHive.CurrentUser })
            {
                try
                {
                    using var root = RegistryKey.OpenBaseKey(hive, RegistryView.Registry64);
                    using var k = root.OpenSubKey(@"SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths\" + exe);
                    if (k?.GetValue(null) is string p && File.Exists(p.Trim('"'))) return p.Trim('"');
                }
                catch { }
            }
        }
        string pf = Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles);
        string pf86 = Environment.GetFolderPath(Environment.SpecialFolder.ProgramFilesX86);
        string lad = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
        string[] candidates =
        {
            Path.Combine(pf, @"Google\Chrome\Application\chrome.exe"),
            Path.Combine(pf86, @"Google\Chrome\Application\chrome.exe"),
            Path.Combine(lad, @"Google\Chrome\Application\chrome.exe"),
            Path.Combine(pf, @"BraveSoftware\Brave-Browser\Application\brave.exe"),
            Path.Combine(pf86, @"BraveSoftware\Brave-Browser\Application\brave.exe"),
            Path.Combine(lad, @"BraveSoftware\Brave-Browser\Application\brave.exe"),
            Path.Combine(pf, @"Microsoft\Edge\Application\msedge.exe"),
            Path.Combine(pf86, @"Microsoft\Edge\Application\msedge.exe")
        };
        foreach (var c in candidates) if (File.Exists(c)) return c;
        return null;
    }

    public static Process Launch(AppConfig cfg, Action<string> log)
    {
        if (!cfg.LaunchBrowser) return null;
        string exe = FindBrowser(cfg.BrowserPath);
        if (exe == null) throw new Exception("no browser found (set browserPath in config)");
        string profile = string.IsNullOrWhiteSpace(cfg.ProfileDir)
            ? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "RuntimeCache", "external-profile")
            : cfg.ProfileDir;
        Directory.CreateDirectory(profile);
        string url = string.IsNullOrWhiteSpace(cfg.GameUrl) ? "https://shootingpoint.xyz/" : cfg.GameUrl;
        string cdpArg = cfg.Backend == "silent-heap" && cfg.CdpPort > 0
            ? $"--remote-debugging-port={cfg.CdpPort} --remote-allow-origins=* "
            : "";
        string args = $"{cdpArg}--user-data-dir=\"{profile}\" --no-first-run --no-default-browser-check " +
                      $"--disable-session-crashed-bubble --hide-crash-restore-bubble --disable-restore-session-state " +
                      $"--new-window \"{url}\"";
        log?.Invoke("launch browser: " + exe);
        log?.Invoke("game url: " + url);
        return Process.Start(new ProcessStartInfo
        {
            FileName = exe,
            Arguments = args,
            UseShellExecute = false
        });
    }
}

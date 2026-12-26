using System.Diagnostics;
using System.Runtime.InteropServices;

namespace PBStealth;

/// <summary>
/// Release-only anti-debug / anti-RE-tool watchdog. This is a speed bump,
/// not a security boundary; the guard gate and license server remain the
/// real enforcement.
/// </summary>
internal static class AntiTamper
{
    [DllImport("kernel32.dll")]
    static extern bool IsDebuggerPresent();

    [DllImport("kernel32.dll")]
    static extern bool CheckRemoteDebuggerPresent(IntPtr hProcess, ref bool present);

    [DllImport("ntdll.dll", EntryPoint = "NtQueryInformationProcess")]
    static extern int NtQueryPtr(IntPtr h, int cls, out IntPtr buf, int len, out int ret);

    [DllImport("ntdll.dll", EntryPoint = "NtQueryInformationProcess")]
    static extern int NtQueryInt(IntPtr h, int cls, out int buf, int len, out int ret);

    static readonly HashSet<string> Bad = new(StringComparer.OrdinalIgnoreCase)
    {
        "dnspy", "dnspy-x86", "dnspy.console",
        "x64dbg", "x32dbg", "x64dbg32", "x96dbg",
        "ida", "ida64", "idaw", "idaq", "idaq64", "idat", "idat64",
        "ollydbg", "windbg", "windbgx", "cutter", "rizin", "radare2", "rax2", "binaryninja",
        "frida-server", "frida-helper", "frida-trace", "frida",
        "cheatengine", "cheatengine-x86_64", "cheatengine-x64", "cheatengine-i386",
        "processhacker", "procexp", "procexp64", "procmon", "procmon64",
        "dotpeek", "dotpeek32", "dotpeek64", "ilspycmd", "ilspy", "ilspy.framework"
    };

    public static void Start()
    {
        Task.Run(async () =>
        {
            while (true)
            {
                string why = Detect();
                if (why != null)
                {
                    Program.Log("security: " + why);
                    try { Program.ExitAndCloseGame(); } catch { }
                    try { Environment.Exit(0); } catch { }
                    return;
                }
                await Task.Delay(7000).ConfigureAwait(false);
            }
        });
    }

    public static string Detect()
    {
#if DEBUG
        return null;
#else
        try
        {
            if (Debugger.IsAttached) return "debugger attached";
            if (IsDebuggerPresent()) return "IsDebuggerPresent";
            bool remote = false;
            var hp = Process.GetCurrentProcess().Handle;
            try { if (CheckRemoteDebuggerPresent(hp, ref remote) && remote) return "remote debugger"; } catch { }
            try { if (NtQueryPtr(hp, 7, out var port, IntPtr.Size, out _) == 0 && port != IntPtr.Zero) return "debug port"; } catch { }
            try { if (NtQueryPtr(hp, 0x1e, out var obj, IntPtr.Size, out _) == 0 && obj != IntPtr.Zero) return "debug object"; } catch { }
            try { if (NtQueryInt(hp, 0x1f, out var flags, 4, out _) == 0 && flags == 0) return "debug flags"; } catch { }
        }
        catch { }
        try
        {
            foreach (var k in new[] { "CORECLR_ENABLE_PROFILING", "CORECLR_PROFILER", "CORECLR_PROFILER_PATH", "DOTNET_STARTUP_HOOKS", "COMPlus_EnableDiagnostics" })
            {
                string v = Environment.GetEnvironmentVariable(k);
                if (!string.IsNullOrEmpty(v) && v != "0") return "env " + k;
            }
        }
        catch { }
        try
        {
            foreach (var p in Process.GetProcesses())
            {
                string n = p.ProcessName ?? "";
                try
                {
                    if (Bad.Contains(n) || n.StartsWith("frida", StringComparison.OrdinalIgnoreCase) ||
                        n.StartsWith("dnspy", StringComparison.OrdinalIgnoreCase) ||
                        n.StartsWith("x64dbg", StringComparison.OrdinalIgnoreCase) ||
                        n.StartsWith("x32dbg", StringComparison.OrdinalIgnoreCase) ||
                        n.StartsWith("cheatengine", StringComparison.OrdinalIgnoreCase))
                        return "tool running: " + n;
                }
                catch { }
                finally { try { p.Dispose(); } catch { } }
            }
        }
        catch { }
        return null;
#endif
    }
}

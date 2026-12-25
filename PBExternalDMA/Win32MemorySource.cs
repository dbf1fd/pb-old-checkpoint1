using System.Diagnostics;
using System.Runtime.InteropServices;

namespace PBExternalDMA;

/// <summary>
/// External software memory read (ReadProcessMemory). No DMA hardware needed and
/// no game file/process injection: opens a read-only handle to the browser PID
/// and reads its virtual memory. Still needs target-specific offsets.
/// </summary>
public sealed class Win32MemorySource : IMemorySource, IDisposable
{
    const uint PROCESS_VM_READ = 0x0010;
    const uint PROCESS_QUERY_INFORMATION = 0x0400;
    const uint PROCESS_QUERY_LIMITED_INFORMATION = 0x1000;

    [DllImport("kernel32.dll", SetLastError = true)]
    static extern IntPtr OpenProcess(uint dwDesiredAccess, bool bInheritHandle, int dwProcessId);

    [DllImport("kernel32.dll", SetLastError = true)]
    static extern bool ReadProcessMemory(IntPtr hProcess, IntPtr lpBaseAddress, [Out] byte[] lpBuffer, IntPtr nSize, out IntPtr lpNumberOfBytesRead);

    [DllImport("kernel32.dll", SetLastError = true)]
    static extern bool CloseHandle(IntPtr hObject);

    IntPtr _h;
    int _pid;

    public int Pid => _pid;
    public bool IsOpen => _h != IntPtr.Zero && _h != new IntPtr(-1);

    public static bool TryOpen(int pid, out Win32MemorySource source, out string error)
    {
        source = null;
        error = "";
        if (pid <= 0) { error = "invalid pid"; return false; }
        IntPtr h = OpenProcess(PROCESS_VM_READ | PROCESS_QUERY_INFORMATION, false, pid);
        if (h == IntPtr.Zero)
            h = OpenProcess(PROCESS_VM_READ | PROCESS_QUERY_LIMITED_INFORMATION, false, pid);
        if (h == IntPtr.Zero)
        {
            uint err = (uint)Marshal.GetLastWin32Error();
            error = "OpenProcess failed (win32 error " + err + ")" + (err == 5 ? " - access denied, try running as Administrator" : "");
            return false;
        }
        source = new Win32MemorySource { _h = h, _pid = pid };
        return true;
    }

    public bool TryRead(ulong address, Span<byte> buffer)
    {
        if (!IsOpen || buffer.Length == 0 || address == 0) return false;
        byte[] tmp = buffer.ToArray();
        try
        {
            bool ok = ReadProcessMemory(_h, new IntPtr(unchecked((long)address)), tmp, new IntPtr(tmp.Length), out IntPtr read);
            if (!ok) return false;
            int n = (int)Math.Min(read.ToInt64(), tmp.Length);
            if (n <= 0) return false;
            tmp.AsSpan(0, n).CopyTo(buffer);
            return n == buffer.Length;
        }
        catch { return false; }
    }

    public void Dispose()
    {
        if (_h != IntPtr.Zero && _h != new IntPtr(-1))
        {
            try { CloseHandle(_h); } catch { }
        }
        _h = IntPtr.Zero;
    }

    public static List<(int Pid, long WorkingSetMb, string Title, DateTime Start)> ListProcesses(string name)
    {
        var list = new List<(int, long, string, DateTime)>();
        string bare = (name ?? "").Trim();
        if (bare.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) bare = bare[..^4];
        try
        {
            Process[] all = bare.Length > 0 ? Process.GetProcessesByName(bare) : Process.GetProcesses();
            foreach (var p in all)
            {
                try
                {
                    long mb = p.WorkingSet64 / (1024 * 1024);
                    string title = "";
                    try { title = p.MainWindowTitle ?? ""; } catch { }
                    list.Add((p.Id, mb, title, p.StartTime));
                }
                catch { }
            }
        }
        catch { }
        return list
            .OrderByDescending(x => string.IsNullOrEmpty(x.Item3) ? 1 : 0) // prefer renderer sub-processes (no top-level window title)
            .ThenByDescending(x => x.Item2)
            .ToList();
    }
}

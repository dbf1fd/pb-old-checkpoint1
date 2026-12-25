using System.Runtime.InteropServices;

namespace PBExternalDMA;

/// <summary>
/// Real MemProcFS (vmm.dll) wrapper: VMMDLL_Initialize / PidGetFromName / MemReadEx.
/// Requires vmm.dll + DMA hardware (FPGA/PCILeech) or a MemProcFS-supported device.
/// </summary>
public sealed class VmmDma : IDisposable
{
    const string Dll = "vmm.dll";

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, EntryPoint = "VMMDLL_Initialize")]
    static extern IntPtr VMMDLL_Initialize(int argc, IntPtr argv);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, EntryPoint = "VMMDLL_Close")]
    static extern void VMMDLL_Close(IntPtr hVMM);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, EntryPoint = "VMMDLL_PidGetFromName", CharSet = CharSet.Ansi)]
    static extern bool VMMDLL_PidGetFromName(IntPtr hVMM, string szProcName, out uint pdwPID);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl, EntryPoint = "VMMDLL_MemReadEx")]
    static extern bool VMMDLL_MemReadEx(IntPtr hVMM, uint dwPID, ulong qwA, [Out] byte[] pb, uint cb, out uint pcbRead, uint flags);

    IntPtr _h;
    uint _pid;

    public bool IsOpen => _h != IntPtr.Zero;
    public uint Pid => _pid;

    public bool Open(string[] args, out string error)
    {
        error = "";
        CloseInternal();
        try
        {
            var list = args ?? new[] { "-device", "fpga" };
            IntPtr argv = Marshal.AllocHGlobal(IntPtr.Size * list.Length);
            var allocs = new List<IntPtr>();
            try
            {
                for (int i = 0; i < list.Length; i++)
                {
                    IntPtr s = Marshal.StringToHGlobalAnsi(list[i]);
                    allocs.Add(s);
                    Marshal.WriteIntPtr(argv, i * IntPtr.Size, s);
                }
                _h = VMMDLL_Initialize(list.Length, argv);
            }
            finally
            {
                foreach (var a in allocs) Marshal.FreeHGlobal(a);
                Marshal.FreeHGlobal(argv);
            }
            if (_h == IntPtr.Zero)
            {
                error = "VMMDLL_Initialize failed (check vmm.dll, DMA device, and dmaArgs)";
                return false;
            }
            return true;
        }
        catch (DllNotFoundException e)
        {
            error = "vmm.dll not found: " + e.Message;
            return false;
        }
        catch (BadImageFormatException e)
        {
            error = "vmm.dll architecture mismatch (use x64): " + e.Message;
            return false;
        }
        catch (Exception e)
        {
            error = "vmm init error: " + e.Message;
            return false;
        }
    }

    public bool ResolvePid(string processName, out uint pid)
    {
        pid = 0;
        if (_h == IntPtr.Zero) return false;
        try
        {
            string name = (processName ?? "").Trim();
            if (name.Length == 0) return false;
            return VMMDLL_PidGetFromName(_h, name, out pid) && pid != 0;
        }
        catch { return false; }
    }

    public bool SetPid(uint pid)
    {
        if (!IsOpen || pid == 0) return false;
        _pid = pid;
        return true;
    }

    /// <summary>Reads virtual memory from the DMA-attached process. Returns false on short/failed read.</summary>
    public bool Read(ulong address, Span<byte> buffer)
    {
        if (_h == IntPtr.Zero || _pid == 0 || buffer.Length == 0) return false;
        byte[] tmp = buffer.ToArray();
        try
        {
            if (!VMMDLL_MemReadEx(_h, _pid, address, tmp, (uint)tmp.Length, out uint read, 0)) return false;
            if (read == 0) return false;
            int n = (int)Math.Min(read, (uint)buffer.Length);
            tmp.AsSpan(0, n).CopyTo(buffer);
            return n == buffer.Length;
        }
        catch { return false; }
    }

    void CloseInternal()
    {
        if (_h != IntPtr.Zero)
        {
            try { VMMDLL_Close(_h); } catch { }
            _h = IntPtr.Zero;
        }
        _pid = 0;
    }

    public void Dispose() => CloseInternal();
}

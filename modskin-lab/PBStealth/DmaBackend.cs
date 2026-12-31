using System.Runtime.InteropServices;

namespace PBStealth;

/// <summary>
/// Optional DMA backend. Loads vmm.dll and exposes VMMDLL_Initialize/Close plus a
/// MemReadEx trampoline. Everything is null-safe: without the DLL the core stack
/// keeps running over CDP only.
/// </summary>
internal sealed class DmaBackend : IDisposable
{
    const string Dll = "vmm.dll";

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    static extern IntPtr LoadLibraryW(string path);

    [DllImport("kernel32.dll")]
    static extern IntPtr GetProcAddress(IntPtr module, string name);

    [DllImport("kernel32.dll")]
    static extern bool FreeLibrary(IntPtr module);

    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate IntPtr VmmInitialize(int argc, IntPtr argv);

    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate void VmmClose(IntPtr ctx);

    [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
    delegate bool VmmMemReadEx(IntPtr ctx, uint pid, ulong address, IntPtr buffer, uint size, out uint read, uint flags);

    IntPtr _module;
    IntPtr _ctx;
    VmmClose _close;
    VmmMemReadEx _readEx;

    public bool Loaded => _ctx != IntPtr.Zero;
    public string Status { get; private set; } = "dma: off";
    public string DllPath { get; private set; } = "";

    public bool Load(string path)
    {
        DllPath = string.IsNullOrWhiteSpace(path) ? Dll : path;
        _module = LoadLibraryW(DllPath);
        if (_module == IntPtr.Zero)
        {
            Status = "dma: vmm.dll not found (" + DllPath + ")";
            return false;
        }

        IntPtr init = GetProcAddress(_module, "VMMDLL_Initialize");
        IntPtr close = GetProcAddress(_module, "VMMDLL_Close");
        IntPtr read = GetProcAddress(_module, "VMMDLL_MemReadEx");
        if (init == IntPtr.Zero || close == IntPtr.Zero)
        {
            Status = "dma: VMMDLL exports missing";
            Free();
            return false;
        }

        var fnInit = Marshal.GetDelegateForFunctionPointer<VmmInitialize>(init);
        _close = Marshal.GetDelegateForFunctionPointer<VmmClose>(close);
        if (read != IntPtr.Zero) _readEx = Marshal.GetDelegateForFunctionPointer<VmmMemReadEx>(read);

        // Leechcore/VMMDLL wants its own argv; hand it a single "-device" token.
        IntPtr argv = Marshal.AllocHGlobal(IntPtr.Size);
        try
        {
            IntPtr arg = Marshal.StringToHGlobalAnsi("-device");
            Marshal.WriteIntPtr(argv, arg);
            try { _ctx = fnInit(1, argv); }
            finally { Marshal.FreeHGlobal(arg); }
        }
        finally { Marshal.FreeHGlobal(argv); }

        Status = _ctx != IntPtr.Zero ? "dma: VMMDLL_Initialize ok" : "dma: VMMDLL_Initialize failed";
        return Loaded;
    }

    public bool ReadMemory(uint pid, ulong address, Span<byte> buffer, out uint read)
    {
        read = 0;
        if (!Loaded || _readEx == null) return false;
        IntPtr buf = Marshal.AllocHGlobal(buffer.Length);
        try
        {
            bool ok = _readEx(_ctx, pid, address, buf, (uint)buffer.Length, out read, 0);
            if (ok && read > 0) Marshal.Copy(buf, buffer.ToArray(), 0, (int)read);
            return ok;
        }
        finally { Marshal.FreeHGlobal(buf); }
    }

    void Free()
    {
        if (_ctx != IntPtr.Zero && _close != null) { _close(_ctx); _ctx = IntPtr.Zero; }
        if (_module != IntPtr.Zero) { FreeLibrary(_module); _module = IntPtr.Zero; }
    }

    public void Dispose() => Free();
}

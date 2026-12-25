using System.Diagnostics;

namespace PBExternalDMA;

public interface IMemorySource
{
    bool TryRead(ulong address, Span<byte> buffer);
}

public sealed class DmaMemorySource : IMemorySource
{
    readonly VmmDma _dma;
    public DmaMemorySource(VmmDma dma) { _dma = dma; }
    public bool TryRead(ulong address, Span<byte> buffer) => _dma.Read(address, buffer);
}

public static class MemoryExt
{
    public static bool TryReadU64(this IMemorySource s, ulong address, out ulong value)
    {
        value = 0;
        Span<byte> b = stackalloc byte[8];
        if (!s.TryRead(address, b)) return false;
        value = BitConverter.ToUInt64(b);
        return true;
    }

    public static bool TryReadU32(this IMemorySource s, ulong address, out uint value)
    {
        value = 0;
        Span<byte> b = stackalloc byte[4];
        if (!s.TryRead(address, b)) return false;
        value = BitConverter.ToUInt32(b);
        return true;
    }

    public static bool TryReadI32(this IMemorySource s, ulong address, out int value)
    {
        value = 0;
        Span<byte> b = stackalloc byte[4];
        if (!s.TryRead(address, b)) return false;
        value = BitConverter.ToInt32(b);
        return true;
    }

    public static bool TryReadF32(this IMemorySource s, ulong address, out float value)
    {
        value = 0;
        Span<byte> b = stackalloc byte[4];
        if (!s.TryRead(address, b)) return false;
        value = BitConverter.ToSingle(b);
        return true;
    }

    public static bool TryReadF32Array(this IMemorySource s, ulong address, float[] dst)
    {
        byte[] tmp = new byte[dst.Length * 4];
        if (!s.TryRead(address, tmp)) return false;
        for (int i = 0; i < dst.Length; i++) dst[i] = BitConverter.ToSingle(tmp, i * 4);
        return true;
    }

    public static bool ResolveChain(this IMemorySource s, ulong start, long[] chain, out ulong resolved)
    {
        resolved = start;
        if (chain == null || chain.Length == 0) return true;
        ulong cur = start;
        foreach (long off in chain)
        {
            if (!s.TryReadU64(cur, out ulong ptr) || ptr == 0) return false;
            cur = unchecked(ptr + (ulong)off);
        }
        resolved = cur;
        return true;
    }
}

public static class LocalProcessInfo
{
    /// <summary>Local module metadata (no memory read); used to get browser module base/size for DMA scans.</summary>
    public static bool TryModule(int pid, string moduleName, out ulong moduleBase, out ulong moduleSize)
    {
        moduleBase = 0;
        moduleSize = 0;
        try
        {
            Process p = pid > 0 ? Process.GetProcessById(pid) : null;
            if (p == null) return false;
            foreach (ProcessModule m in p.Modules)
            {
                if (!string.Equals(m.ModuleName, moduleName, StringComparison.OrdinalIgnoreCase)) continue;
                moduleBase = (ulong)m.BaseAddress.ToInt64();
                moduleSize = (ulong)m.ModuleMemorySize;
                return moduleBase != 0;
            }
        }
        catch { }
        return false;
    }
}

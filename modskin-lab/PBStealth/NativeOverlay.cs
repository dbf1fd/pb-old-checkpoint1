using System.Runtime.InteropServices;

namespace PBStealth;

/// <summary>
/// Flat C ABI around pbs_overlay.dll (Dear ImGui + D3D11 + DirectComposition).
/// The DLL owns its own topmost, click-through, capture-excluded window.
/// </summary>
internal sealed class NativeOverlay : IDisposable
{
    const string Dll = "pbs_overlay.dll";

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern int pbs_overlay_start();

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_stop();

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_frame([MarshalAs(UnmanagedType.LPUTF8Str)] string json);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_viewport(int ox, int oy, double scale);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_show(int on);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_fov(double px);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_flags(int esp, int hp, int name, int dist, int fovCircle, int lockRing);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_lock(int has, double x, double y);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_ring(int has, double cx, double cy, double radiusCss);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_cross(int on);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_status_visible(int on);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern void pbs_overlay_status([MarshalAs(UnmanagedType.LPUTF8Str)] string text);

    [DllImport(Dll, CallingConvention = CallingConvention.Cdecl)]
    static extern IntPtr pbs_overlay_version();

    bool _loaded;

    public bool Available => _loaded;

    public static string Resolve()
    {
        string env = Environment.GetEnvironmentVariable("PBS_OVERLAY_DLL");
        if (!string.IsNullOrWhiteSpace(env) && File.Exists(env)) return env;

        string baseDir = AppContext.BaseDirectory;
        string[] candidates =
        {
            Path.Combine(baseDir, Dll),
            Path.Combine(baseDir, @"..\..\..\..\native\build\Release", Dll),
            Path.Combine(baseDir, @"..\..\..\..\..\native\build\Release", Dll),
        };
        foreach (var c in candidates)
            if (File.Exists(Path.GetFullPath(c))) return Path.GetFullPath(c);
        return null;
    }

    public bool Load(out string error)
    {
        error = "";
        string path = Resolve();
        if (path == null) { error = Dll + " not found (build native/, set PBS_OVERLAY_DLL)"; return false; }
        if (!NativeLibrary.TryLoad(path, out IntPtr handle))
        {
            error = "LoadLibrary failed: " + path;
            return false;
        }
        _loaded = true;
        return true;
    }

    public bool Start() => _loaded && pbs_overlay_start() != 0;
    public void Stop() { if (_loaded) pbs_overlay_stop(); }
    public void Frame(string json) { if (_loaded) pbs_overlay_frame(json); }
    public void Viewport(int ox, int oy, double scale) { if (_loaded) pbs_overlay_viewport(ox, oy, scale); }
    public void Show(bool on) { if (_loaded) pbs_overlay_show(on ? 1 : 0); }
    public void Fov(double px) { if (_loaded) pbs_overlay_fov(px); }
    public void Flags(bool esp, bool hp, bool name, bool dist, bool fovCircle, bool lockRing) =>
        pbs_overlay_flags(esp ? 1 : 0, hp ? 1 : 0, name ? 1 : 0, dist ? 1 : 0, fovCircle ? 1 : 0, lockRing ? 1 : 0);
    public void Lock(bool has, double x, double y) { if (_loaded) pbs_overlay_lock(has ? 1 : 0, x, y); }
    public void AimRing(bool has, double cx, double cy, double radiusCss) { if (_loaded) pbs_overlay_ring(has ? 1 : 0, cx, cy, radiusCss); }
    public void Crosshair(bool on) { if (_loaded) pbs_overlay_cross(on ? 1 : 0); }
    public void StatusVisible(bool on) { if (_loaded) pbs_overlay_status_visible(on ? 1 : 0); }
    public void Status(string text) { if (_loaded) pbs_overlay_status(text); }

    public void Dispose() { Stop(); }
}

using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace PBStealth;

/// <summary>Excludes PBStealth top-level windows from screen capture (Win10 2004+).</summary>
internal static class CaptureGuard
{
    const uint WDA_NONE = 0x00000000;
    const uint WDA_EXCLUDEFROMCAPTURE = 0x00000011;
    const int GWL_EXSTYLE = -20;
    const long WS_EX_LAYERED = 0x80000L;
    const uint SWP_NOMOVE = 0x0002, SWP_NOSIZE = 0x0001, SWP_NOZORDER = 0x0004, SWP_NOACTIVATE = 0x0010, SWP_FRAMECHANGED = 0x0020;

    [DllImport("user32.dll", SetLastError = true)]
    static extern bool SetWindowDisplayAffinity(IntPtr hWnd, uint dwAffinity);

    [DllImport("user32.dll", SetLastError = true)]
    static extern bool GetWindowDisplayAffinity(IntPtr hWnd, out uint dwAffinity);

    [DllImport("user32.dll", EntryPoint = "GetWindowLongPtrW")]
    static extern IntPtr GetWindowLongPtr(IntPtr hWnd, int nIndex);

    [DllImport("user32.dll", EntryPoint = "SetWindowLongPtrW")]
    static extern IntPtr SetWindowLongPtr(IntPtr hWnd, int nIndex, IntPtr dwNewLong);

    [DllImport("user32.dll")]
    static extern bool SetWindowPos(IntPtr hWnd, IntPtr after, int x, int y, int cx, int cy, uint flags);

    [DllImport("user32.dll")]
    static extern bool RedrawWindow(IntPtr hWnd, IntPtr rcUpdate, IntPtr hrgnUpdate, uint flags);

    static readonly HashSet<IntPtr> _failedLogged = new();
    static int _lastErr;

    static bool SetAffinity(IntPtr hwnd, uint want)
    {
        if (SetWindowDisplayAffinity(hwnd, want)) return true;
        int err = Marshal.GetLastWin32Error();
        /* Win10 rejects WDA on a window whose HWND was created with WS_EX_LAYERED.
           Tempoarily clear the style, set affinity, then restore it. */
        long ex = GetWindowLongPtr(hwnd, GWL_EXSTYLE).ToInt64();
        if ((ex & WS_EX_LAYERED) != 0)
        {
            SetWindowLongPtr(hwnd, GWL_EXSTYLE, new IntPtr(ex & ~WS_EX_LAYERED));
            bool ok = SetWindowDisplayAffinity(hwnd, want);
            int err2 = Marshal.GetLastWin32Error();
            SetWindowLongPtr(hwnd, GWL_EXSTYLE, new IntPtr(ex));
            SetWindowPos(hwnd, IntPtr.Zero, 0, 0, 0, 0, SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED);
            /* a layered window that was just un/re-layered needs a full repaint */
            RedrawWindow(hwnd, IntPtr.Zero, IntPtr.Zero, 0x0001 | 0x0004 | 0x0080 | 0x0100 | 0x0400);
            if (ok) return true;
            err = err2;
        }
        _lastErr = err;
        return false;
    }

    public static bool Apply(IntPtr hwnd, bool enable)
    {
        if (hwnd == IntPtr.Zero) return false;
        uint want = enable ? WDA_EXCLUDEFROMCAPTURE : WDA_NONE;
        try
        {
            if (GetWindowDisplayAffinity(hwnd, out uint cur) && cur == want) return true;
            if (SetAffinity(hwnd, want))
            {
                _failedLogged.Remove(hwnd);
                return true;
            }
            if (_failedLogged.Add(hwnd))
                Program.Log("capture guard: affinity " + (enable ? "enable" : "disable") + " failed err " + _lastErr + " hwnd=0x" + hwnd.ToInt64().ToString("X"));
            return false;
        }
        catch (Exception e)
        {
            if (_failedLogged.Add(hwnd)) Program.Log("capture guard: " + e.Message);
            return false;
        }
    }

    public static void Protect(IntPtr hwnd) => Apply(hwnd, Program.CaptureGuardEnabled);

    /// <summary>Re-applies the current setting to every existing window (after toggle).</summary>
    public static void RefreshAll()
    {
        try
        {
            foreach (Form f in Application.OpenForms)
                if (f != null && f is not FpsOverlay && f.IsHandleCreated)
                    Apply(f.Handle, Program.CaptureGuardEnabled);
        }
        catch { }
    }

    /// <summary>Apply after the handle is really live (OnHandleCreated can fail with err 8).</summary>
    public static void Attach(Form f)
    {
        if (f == null) return;
        f.HandleCreated += (_, _) => Schedule(f, 0);
        f.Shown += (_, _) => Schedule(f, 0);
        f.VisibleChanged += (_, _) =>
        {
            if (f.Visible && f.IsHandleCreated) Apply(f.Handle, Program.CaptureGuardEnabled);
        };
        if (f.IsHandleCreated) Schedule(f, 0);
    }

    static void Schedule(Form f, int attempt)
    {
        try { f.BeginInvoke((Action)(() => TryProtect(f, attempt))); }
        catch { }
    }

    static void TryProtect(Form f, int attempt)
    {
        if (f.IsDisposed || !f.IsHandleCreated) return;
        if (Apply(f.Handle, Program.CaptureGuardEnabled)) return;
        if (attempt >= 8) return;
        var t = new System.Windows.Forms.Timer { Interval = 150 };
        t.Tick += (_, _) =>
        {
            t.Stop();
            t.Dispose();
            if (!f.IsDisposed && f.IsHandleCreated) TryProtect(f, attempt + 1);
        };
        t.Start();
    }
}

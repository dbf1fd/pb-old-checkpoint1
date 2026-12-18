using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text;

namespace PBStealth;

/// <summary>
/// Exact screen rect of the browser's page viewport. Walks the browser top-level
/// window and its Chrome_RenderWidgetHostHWND child, matching the client size
/// against the page's innerWidth/innerHeight. Works in F11 and windowed mode,
/// with DPI scaling and zoom (scale = clientPx / cssPx).
/// </summary>
public static class WindowMap
{
    delegate bool EnumProc(IntPtr h, IntPtr l);

    [StructLayout(LayoutKind.Sequential)]
    struct RECT { public int l, t, r, b; }

    [StructLayout(LayoutKind.Sequential)]
    struct POINT { public int x, y; }

    [DllImport("user32.dll")] static extern bool EnumWindows(EnumProc cb, IntPtr l);
    [DllImport("user32.dll")] static extern bool EnumChildWindows(IntPtr p, EnumProc cb, IntPtr l);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetClassName(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr h);
    [DllImport("user32.dll")] static extern bool GetClientRect(IntPtr h, out RECT r);
    [DllImport("user32.dll")] static extern bool ClientToScreen(IntPtr h, ref POINT p);
    [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
    [DllImport("user32.dll")] static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] static extern bool IsWindow(IntPtr hWnd);

    static DateTime _at = DateTime.MinValue;
    static int _cw, _ch;
    static bool _ok;
    static float _ox, _oy, _sx = 1, _sy = 1;
    static IntPtr _topHwnd;

    /// <summary>Top-level WinForms WebView2 host handle when the game runs embedded.</summary>
    public static IntPtr EmbeddedHost;

    public static string Debug => _ok ? $"{_ox:0.#},{_oy:0.#} scale {_sx:0.###}/{_sy:0.###}" : "no-window";
    public static bool Ok => _ok;
    /// <summary>True when the browser window we mapped is the foreground window.</summary>
    public static bool IsForeground => _ok && _topHwnd != IntPtr.Zero && GetForegroundWindow() == _topHwnd;

    public static bool Resolve(int cssW, int cssH, out float ox, out float oy, out float sx, out float sy)
    {
        ox = _ox; oy = _oy; sx = _sx > 0 ? _sx : 1; sy = _sy > 0 ? _sy : 1;
        if (cssW <= 0 || cssH <= 0) return false;

        /* Embedded WebView2 host (GameHost): the game fills our own borderless
           form client rect, so no Chrome_RenderWidgetHostHWND lookup is needed. */
        IntPtr embedded = EmbeddedHost;
        if (embedded != IntPtr.Zero && IsWindow(embedded))
        {
            if (GetClientRect(embedded, out var er) && er.r > er.l && er.b > er.t)
            {
                var ep = new POINT { x = 0, y = 0 };
                ClientToScreen(embedded, ref ep);
                _topHwnd = embedded;
                _cw = cssW; _ch = cssH; _at = DateTime.UtcNow;
                _sx = (float)(er.r - er.l) / cssW;
                _sy = (float)(er.b - er.t) / cssH;
                _ox = ep.x; _oy = ep.y; _ok = true;
                ox = _ox; oy = _oy; sx = _sx > 0 ? _sx : 1; sy = _sy > 0 ? _sy : 1;
                return true;
            }
        }

        if (_ok && _cw == cssW && _ch == cssH && (DateTime.UtcNow - _at).TotalMilliseconds < 400)
            return true;

        _cw = cssW; _ch = cssH; _at = DateTime.UtcNow;
        IntPtr best = IntPtr.Zero;
        IntPtr bestTop = IntPtr.Zero;
        double bestScore = double.MaxValue;

        EnumWindows((top, _) =>
        {
            if (!IsWindowVisible(top)) return true;
            var cls = new StringBuilder(64);
            GetClassName(top, cls, 64);
            if (cls.ToString() != "Chrome_WidgetWin_1") return true;

            GetWindowThreadProcessId(top, out uint pid);
            string pn;
            try { pn = Process.GetProcessById((int)pid).ProcessName.ToLowerInvariant(); }
            catch { return true; }
            if (pn != "brave" && pn != "chrome" && pn != "msedge") return true;

            var title = new StringBuilder(256);
            GetWindowText(top, title, 256);
            bool titleMatch = title.ToString().Contains("Point Blank", StringComparison.OrdinalIgnoreCase);

            EnumChildWindows(top, (h, __) =>
            {
                var c = new StringBuilder(80);
                GetClassName(h, c, 80);
                if (c.ToString() != "Chrome_RenderWidgetHostHWND") return true;
                if (!IsWindowVisible(h)) return true;
                if (!GetClientRect(h, out var r)) return true;

                int w = r.r - r.l, hh = r.b - r.t;
                if (w < 200 || hh < 200) return true;

                double sx2 = (double)w / cssW;
                double sy2 = (double)hh / cssH;
                if (Math.Abs(sx2 - sy2) > 0.03) return true;

                double score = Math.Abs(sx2 - sy2) * 200 + (titleMatch ? 0 : 5);
                if (score < bestScore) { bestScore = score; best = h; bestTop = top; }
                return true;
            }, IntPtr.Zero);
            return true;
        }, IntPtr.Zero);

        if (best == IntPtr.Zero) { _ok = false; _topHwnd = IntPtr.Zero; return false; }
        _topHwnd = bestTop;

        GetClientRect(best, out var cr);
        var p = new POINT { x = 0, y = 0 };
        ClientToScreen(best, ref p);
        int bw = cr.r - cr.l, bh = cr.b - cr.t;
        _sx = (float)bw / cssW;
        _sy = (float)bh / cssH;
        _ox = p.x;
        _oy = p.y;
        _ok = true;

        ox = _ox; oy = _oy; sx = _sx; sy = _sy;
        return true;
    }
}

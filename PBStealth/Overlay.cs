using System.Drawing;
using System.Drawing.Drawing2D;
using System.Drawing.Text;
using System.Runtime.InteropServices;

namespace PBStealth;

public enum ShapeKind { Line, Rect, Circle, Text, Bar }

public sealed class Shape
{
    public ShapeKind Kind;
    public float X, Y, W, H, X2, Y2, R, Width = 1f, Size = 12f, Pct;
    public Color Color = Color.White;
    public bool Fill;
    public string Text;
}

/// <summary>
/// Click-through layered top-level window. Renders an ARGB bitmap with
/// GDI+ and blits it with UpdateLayeredWindow. Shapes arrive in physical
/// screen pixels.
/// </summary>
public sealed class Overlay : Form
{
    const int WM_HOTKEY = 0x0312;
    const int WS_EX_LAYERED = 0x00080000;
    const int WS_EX_TRANSPARENT = 0x00000020;
    const int WS_EX_TOOLWINDOW = 0x00000080;
    const int WS_EX_NOACTIVATE = 0x08000000;

    readonly object _lock = new();
    List<Shape> _shapes = new();
    volatile bool _dirty = true;
    bool _lastDrawEnabled = true;
    Bitmap _bmp;
    System.Windows.Forms.Timer _timer;
    readonly Dictionary<int, Font> _fonts = new();
    Rectangle _vs;
    int _targetFps = 60;

    public bool DrawEnabled { get; set; } = true;
    public event Action<int> Hotkey;

    public Overlay()
    {
        CaptureGuard.Attach(this);
        FormBorderStyle = FormBorderStyle.None;
        ShowInTaskbar = false;
        TopMost = true;
        StartPosition = FormStartPosition.Manual;
        BackColor = Color.Black;
        DoubleBuffered = true;
        Text = "RuntimeBroker";
        _vs = SystemInformation.VirtualScreen;
        Bounds = _vs;

        _timer = new System.Windows.Forms.Timer { Interval = 16 };
        _timer.Tick += (_, _) => Render();
        _timer.Start();
    }

    protected override bool ShowWithoutActivation => true;

    protected override CreateParams CreateParams
    {
        get
        {
            var cp = base.CreateParams;
            cp.ExStyle |= WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE;
            return cp;
        }
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        RegisterHotKey(Handle, 1, 0, 0x2D); // Insert
        RegisterHotKey(Handle, 2, 0, 0x78); // F9
        RegisterHotKey(Handle, 3, 0, 0x79); // F10
        RegisterHotKey(Handle, 4, 0, 0x23); // End
        RegisterHotKey(Handle, 5, 0, 0x77); // F8 settings
        RegisterHotKey(Handle, 6, 0, 0x76); // F7 overlay
    }

    protected override void OnHandleDestroyed(EventArgs e)
    {
        for (int i = 1; i <= 5; i++) UnregisterHotKey(Handle, i);
        base.OnHandleDestroyed(e);
    }

    protected override void WndProc(ref Message m)
    {
        if (m.Msg == WM_HOTKEY)
        {
            try { Hotkey?.Invoke(m.WParam.ToInt32()); } catch { }
            return;
        }
        base.WndProc(ref m);
    }

    public void PushShapes(List<Shape> shapes)
    {
        lock (_lock) _shapes = shapes;
        _dirty = true;
    }

    public void SetTargetFps(int fps)
    {
        int target = Math.Clamp(fps, 24, 144);
        if (Interlocked.Exchange(ref _targetFps, target) == target) return;
        if (IsDisposed) return;
        void Apply() { if (!IsDisposed && _timer != null) _timer.Interval = Math.Max(7, (int)Math.Round(1000.0 / target)); }
        if (IsHandleCreated && InvokeRequired) BeginInvoke((Action)Apply);
        else Apply();
    }

    void Render()
    {
        if (!IsHandleCreated) return;
        var vs = SystemInformation.VirtualScreen;
        bool resized = vs != _vs;
        if (resized)
        {
            _vs = vs;
            Bounds = vs;
            _bmp?.Dispose();
            _bmp = null;
            _dirty = true;
        }
        if (DrawEnabled != _lastDrawEnabled)
        {
            _lastDrawEnabled = DrawEnabled;
            _dirty = true;
        }
        if (!_dirty && _bmp != null) return;
        _dirty = false;
        _bmp ??= new Bitmap(vs.Width, vs.Height, System.Drawing.Imaging.PixelFormat.Format32bppArgb);

        List<Shape> shapes;
        lock (_lock) shapes = _shapes;

        using (var g = Graphics.FromImage(_bmp))
        {
            g.Clear(Color.Transparent);
            g.SmoothingMode = SmoothingMode.AntiAlias;
            g.TextRenderingHint = TextRenderingHint.AntiAlias;
            g.InterpolationMode = InterpolationMode.NearestNeighbor;
            if (DrawEnabled)
            {
                foreach (var s in shapes) DrawShape(g, s, vs.Left, vs.Top);
            }
        }
        Blit(vs);
    }

    void DrawShape(Graphics g, Shape s, int ox, int oy)
    {
        float x = s.X - ox, y = s.Y - oy;
        float x2 = s.X2 - ox, y2 = s.Y2 - oy;
        switch (s.Kind)
        {
            case ShapeKind.Line:
                using (var pen = new Pen(s.Color, s.Width))
                    g.DrawLine(pen, x, y, x2, y2);
                break;
            case ShapeKind.Rect:
                var r = new RectangleF(x, y, s.W, s.H);
                if (s.Fill)
                {
                    using var brush = new SolidBrush(s.Color);
                    g.FillRectangle(brush, r);
                }
                else
                {
                    using var pen = new Pen(s.Color, s.Width);
                    g.DrawRectangle(pen, r.X, r.Y, r.Width, r.Height);
                }
                break;
            case ShapeKind.Circle:
                var e = new RectangleF(x - s.R, y - s.R, s.R * 2, s.R * 2);
                if (s.Fill)
                {
                    using var brush = new SolidBrush(s.Color);
                    g.FillEllipse(brush, e);
                }
                else
                {
                    using var pen = new Pen(s.Color, s.Width);
                    g.DrawEllipse(pen, e);
                }
                break;
            case ShapeKind.Text:
                if (!string.IsNullOrEmpty(s.Text))
                {
                    using var brush = new SolidBrush(s.Color);
                    g.DrawString(s.Text, FontFor(s.Size), brush, x, y);
                }
                break;
            case ShapeKind.Bar:
                using (var bg = new SolidBrush(Color.FromArgb(140, 0, 0, 0)))
                    g.FillRectangle(bg, x, y, s.W, s.H);
                using (var brush = new SolidBrush(s.Color))
                {
                    var pct = Math.Clamp(s.Pct, 0f, 1f);
                    /* vertical HP bar: fill grows from the BOTTOM up so the top of
                       the filled area tracks the actual hp ratio */
                    g.FillRectangle(brush, x, y + s.H * (1f - pct), s.W, s.H * pct);
                }
                break;
        }
    }

    Font FontFor(float size)
    {
        int key = Math.Max(6, (int)Math.Round(size));
        if (!_fonts.TryGetValue(key, out var f))
        {
            f = new Font("Segoe UI", key, FontStyle.Bold, GraphicsUnit.Pixel);
            _fonts[key] = f;
        }
        return f;
    }

    // ---- layered window blit ----

    void Blit(Rectangle vs)
    {
        IntPtr screenDc = GetDC(IntPtr.Zero);
        IntPtr memDc = CreateCompatibleDC(screenDc);
        IntPtr hBitmap = IntPtr.Zero;
        IntPtr old = IntPtr.Zero;
        try
        {
            hBitmap = _bmp.GetHbitmap(Color.FromArgb(0));
            old = SelectObject(memDc, hBitmap);

            var size = new SIZE { cx = _bmp.Width, cy = _bmp.Height };
            var src = new POINT { x = 0, y = 0 };
            var dst = new POINT { x = vs.Left, y = vs.Top };
            var blend = new BLENDFUNCTION
            {
                BlendOp = 0,          // AC_SRC_OVER
                BlendFlags = 0,
                SourceConstantAlpha = 255,
                AlphaFormat = 1       // AC_SRC_ALPHA
            };
            UpdateLayeredWindow(Handle, screenDc, ref dst, ref size, memDc, ref src, 0, ref blend, 2);
        }
        finally
        {
            if (hBitmap != IntPtr.Zero)
            {
                SelectObject(memDc, old);
                DeleteObject(hBitmap);
            }
            DeleteDC(memDc);
            ReleaseDC(IntPtr.Zero, screenDc);
        }
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            _timer?.Stop();
            _timer?.Dispose();
            _bmp?.Dispose();
            foreach (var f in _fonts.Values) f.Dispose();
            _fonts.Clear();
        }
        base.Dispose(disposing);
    }

    [StructLayout(LayoutKind.Sequential)]
    struct POINT { public int x, y; }

    [StructLayout(LayoutKind.Sequential)]
    struct SIZE { public int cx, cy; }

    [StructLayout(LayoutKind.Sequential, Pack = 1)]
    struct BLENDFUNCTION
    {
        public byte BlendOp;
        public byte BlendFlags;
        public byte SourceConstantAlpha;
        public byte AlphaFormat;
    }

    [DllImport("user32.dll")] static extern IntPtr GetDC(IntPtr hWnd);
    [DllImport("user32.dll")] static extern int ReleaseDC(IntPtr hWnd, IntPtr hDC);
    [DllImport("gdi32.dll")] static extern IntPtr CreateCompatibleDC(IntPtr hDC);
    [DllImport("gdi32.dll")] static extern bool DeleteDC(IntPtr hdc);
    [DllImport("gdi32.dll")] static extern IntPtr SelectObject(IntPtr hDC, IntPtr hObject);
    [DllImport("gdi32.dll")] static extern bool DeleteObject(IntPtr hObject);
    [DllImport("user32.dll", SetLastError = true)]
    static extern bool UpdateLayeredWindow(IntPtr hwnd, IntPtr hdcDst, ref POINT pptDst, ref SIZE psize,
        IntPtr hdcSrc, ref POINT pptSrc, int crKey, ref BLENDFUNCTION pblend, int dwFlags);
    [DllImport("user32.dll")] static extern bool RegisterHotKey(IntPtr hWnd, int id, uint fsModifiers, uint vk);
    [DllImport("user32.dll")] static extern bool UnregisterHotKey(IntPtr hWnd, int id);
}

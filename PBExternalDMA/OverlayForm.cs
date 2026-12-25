using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;

namespace PBExternalDMA;

public sealed class OverlayForm : Form
{
    const int WS_EX_LAYERED = 0x00080000;
    const int WS_EX_TRANSPARENT = 0x00000020;
    const int WS_EX_TOOLWINDOW = 0x00000080;
    const int WS_EX_NOACTIVATE = 0x08000000;
    const uint WDA_EXCLUDEFROMCAPTURE = 0x00000011;

    [DllImport("user32.dll", SetLastError = true)]
    static extern bool SetWindowDisplayAffinity(IntPtr hWnd, uint dwAffinity);

    readonly AppConfig _cfg;
    readonly System.Windows.Forms.Timer _timer;
    readonly object _lock = new();
    Frame _frame = new();
    Rectangle _vs;
    bool _visible = true;

    public OverlayForm(AppConfig cfg)
    {
        _cfg = cfg;
        Text = "RuntimeBroker Overlay";
        FormBorderStyle = FormBorderStyle.None;
        ShowInTaskbar = false;
        TopMost = true;
        StartPosition = FormStartPosition.Manual;
        BackColor = Color.Lime;
        TransparencyKey = Color.Lime;
        DoubleBuffered = true;
        SetStyle(ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.UserPaint, true);
        _vs = SystemInformation.VirtualScreen;
        Bounds = _vs;

        _timer = new System.Windows.Forms.Timer { Interval = 16 };
        _timer.Tick += (_, _) => { if (_visible) Invalidate(); };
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
        if (_cfg.HideFromCapture)
        {
            try { SetWindowDisplayAffinity(Handle, WDA_EXCLUDEFROMCAPTURE); } catch { }
        }
    }

    public void SetFrame(Frame frame)
    {
        lock (_lock) _frame = frame ?? new Frame();
    }

    public void SetOverlayVisible(bool visible)
    {
        _visible = visible;
        if (IsHandleCreated)
        {
            try
            {
                BeginInvoke((Action)(() =>
                {
                    if (visible) { Show(); BringToFront(); }
                    else { Hide(); }
                    Invalidate();
                }));
            }
            catch { }
        }
    }

    public void RequestClose()
    {
        try { BeginInvoke((Action)Close); } catch { }
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        var g = e.Graphics;
        g.Clear(BackColor);
        if (!_visible) return;

        Frame f;
        lock (_lock) f = _frame;

        g.SmoothingMode = SmoothingMode.AntiAlias;
        g.TextRenderingHint = System.Drawing.Text.TextRenderingHint.AntiAliasGridFit;
        g.TranslateTransform(-_vs.Left, -_vs.Top);

        int vx = f.ViewportX, vy = f.ViewportY, vw = f.ViewportWidth, vh = f.ViewportHeight;
        if (vw <= 0 || vh <= 0) { vx = _vs.Left; vy = _vs.Top; vw = _vs.Width; vh = _vs.Height; }
        float centerX = vx + vw * 0.5f;
        float centerY = vy + vh * 0.5f;

        using var boxPen = new Pen(Color.FromArgb(255, 60, 60), 1.6f);
        using var teamPen = new Pen(Color.FromArgb(64, 220, 128), 1.4f);
        using var headPen = new Pen(Color.FromArgb(255, 200, 80), 1.4f);
        using var fovPen = new Pen(Color.FromArgb(180, 120, 200, 255), 1f) { DashStyle = DashStyle.Dash };
        using var crossPen = new Pen(Color.FromArgb(220, 255, 255, 255), 1f);
        using var hpBg = new SolidBrush(Color.FromArgb(160, 20, 20, 20));
        using var hpFill = new SolidBrush(Color.FromArgb(255, 80, 220, 120));
        using var textBrush = new SolidBrush(Color.FromArgb(255, 245, 245, 245));
        using var outline = new SolidBrush(Color.FromArgb(220, 0, 0, 0));
        using var font = new Font("Segoe UI", 9f, FontStyle.Bold);
        using var small = new Font("Consolas", 8f);

        if (_cfg.DrawFovCircle && _cfg.Mode == "assist")
            g.DrawEllipse(fovPen, centerX - _cfg.AimFovPx, centerY - _cfg.AimFovPx, _cfg.AimFovPx * 2f, _cfg.AimFovPx * 2f);

        if (_cfg.DrawCrosshair)
        {
            g.DrawLine(crossPen, centerX - 7, centerY, centerX + 7, centerY);
            g.DrawLine(crossPen, centerX, centerY - 7, centerX, centerY + 7);
        }

        foreach (var b in f.Boxes)
        {
            if (b.X + b.W < vx || b.X > vx + vw || b.Y + b.H < vy || b.Y > vy + vh) continue;

            if (_cfg.DrawBox)
            {
                g.DrawRectangle(b.IsEnemy ? boxPen : teamPen, b.X, b.Y, b.W, b.H);
                // head marker from top
                float headH = MathF.Max(4f, b.H * 0.14f);
                g.DrawRectangle(headPen, b.X + b.W * 0.5f - headH * 0.5f, b.Y, headH, headH);
            }

            if (_cfg.DrawHealth)
            {
                float max = MathF.Max(1f, b.MaxHealth);
                float pct = Math.Clamp(b.Health / max, 0f, 1f);
                float barW = 4f, pad = 4f;
                float bh = b.H;
                float barX = b.X - pad - barW;
                g.FillRectangle(hpBg, barX, b.Y, barW, bh);
                using var fill = new SolidBrush(pct > 0.5f ? Color.FromArgb(255, 80, 220, 120)
                    : pct > 0.25f ? Color.FromArgb(255, 250, 200, 60) : Color.FromArgb(255, 240, 70, 70));
                g.FillRectangle(fill, barX, b.Y + bh * (1f - pct), barW, bh * pct);
            }

            string label = "";
            if (_cfg.DrawName && !string.IsNullOrWhiteSpace(b.Name)) label = b.Name;
            if (_cfg.DrawDistance && b.Distance >= 0f)
                label += (label.Length > 0 ? "  " : "") + MathF.Round(b.Distance) + "m";

            if (label.Length > 0)
            {
                float tx = b.X, ty = b.Y - 16f;
                if (ty < vy + 2) ty = b.Y + 2;
                g.DrawString(label, font, outline, tx + 1, ty + 1);
                g.DrawString(label, font, textBrush, tx, ty);
            }
        }

        if (!string.IsNullOrWhiteSpace(f.Status))
        {
            string label = f.Status.StartsWith("demo", StringComparison.OrdinalIgnoreCase)
                ? "DEMO OVERLAY (synthetic targets)"
                : f.Status;
            Color c = f.Status.StartsWith("ok", StringComparison.OrdinalIgnoreCase)
                ? Color.FromArgb(170, 200, 200, 200)
                : Color.FromArgb(255, 255, 210, 80);
            using var sb = new SolidBrush(c);
            g.DrawString(label, small, outline, vx + 12, vy + 10);
            g.DrawString(label, small, sb, vx + 11, vy + 9);
        }
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        _timer.Stop();
        base.OnFormClosing(e);
    }
}

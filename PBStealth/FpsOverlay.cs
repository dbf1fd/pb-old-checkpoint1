using System.Drawing;
using System.Runtime.InteropServices;

namespace PBStealth;

/// <summary>Small, capture-visible FPS readout independent of the protected ESP overlay.</summary>
internal sealed class FpsOverlay : Form
{
    const int WS_EX_TRANSPARENT = 0x20;
    const int WS_EX_TOOLWINDOW = 0x80;
    const int WS_EX_NOACTIVATE = 0x08000000;
    const int HWND_TOPMOST = -1;
    const uint SWP_NOSIZE = 0x0001, SWP_NOMOVE = 0x0002, SWP_NOACTIVATE = 0x0010;

    [DllImport("user32.dll")]
    static extern bool SetWindowPos(IntPtr hwnd, IntPtr after, int x, int y, int cx, int cy, uint flags);

    readonly Label _label;

    public FpsOverlay()
    {
        FormBorderStyle = FormBorderStyle.None;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.Manual;
        TopMost = true;
        BackColor = Color.FromArgb(20, 20, 20);
        Size = new Size(105, 30);
        _label = new Label
        {
            Dock = DockStyle.Fill,
            Text = "FPS --",
            TextAlign = ContentAlignment.MiddleCenter,
            BackColor = Color.Transparent,
            ForeColor = Color.LightGreen,
            Font = new Font("Consolas", 11f, FontStyle.Bold)
        };
        Controls.Add(_label);
        MoveToCorner();
    }

    protected override bool ShowWithoutActivation => true;

    protected override CreateParams CreateParams
    {
        get
        {
            var cp = base.CreateParams;
            cp.ExStyle |= WS_EX_TRANSPARENT | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE;
            return cp;
        }
    }

    public void SetFps(int fps)
    {
        if (IsDisposed || !IsHandleCreated) return;
        if (InvokeRequired)
        {
            BeginInvoke((Action)(() => SetFps(fps)));
            return;
        }
        MoveToCorner();
        _label.Text = fps < 0 ? "FPS --" : $"FPS {fps}";
        if (Visible && !Program.Exiting)
            SetWindowPos(Handle, (IntPtr)HWND_TOPMOST, 0, 0, 0, 0,
                SWP_NOSIZE | SWP_NOMOVE | SWP_NOACTIVATE);
    }

    void MoveToCorner()
    {
        var screen = Screen.PrimaryScreen?.Bounds ?? SystemInformation.VirtualScreen;
        Location = new Point(screen.Left + 12, screen.Bottom - Height - 12);
    }
}

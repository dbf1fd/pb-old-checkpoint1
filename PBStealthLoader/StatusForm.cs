using System.Drawing;
using System.Runtime.InteropServices;

namespace PBStealthLoader;

internal sealed class StatusForm : Form
{
    const int WS_EX_TOOLWINDOW = 0x00000080;
    const uint WDA_EXCLUDEFROMCAPTURE = 0x00000011;

    [DllImport("user32.dll", SetLastError = true)]
    static extern bool SetWindowDisplayAffinity(IntPtr hWnd, uint dwAffinity);

    readonly Label _label;

    protected override CreateParams CreateParams
    {
        get { var cp = base.CreateParams; cp.ExStyle |= WS_EX_TOOLWINDOW; return cp; }
    }

    public StatusForm(string text)
    {
        FormBorderStyle = FormBorderStyle.None;
        ShowInTaskbar = false;
        TopMost = true;
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(380, 62);
        BackColor = Color.FromArgb(10, 12, 16);
        ForeColor = Color.FromArgb(224, 228, 236);
        DoubleBuffered = true;
        var glow = new Panel { Left = 0, Top = 0, Width = 380, Height = 2, BackColor = Color.FromArgb(56, 189, 248) };
        _label = new Label
        {
            Left = 12, Top = 10, Width = 356, Height = 42,
            Text = text, TextAlign = ContentAlignment.MiddleLeft,
            ForeColor = Color.FromArgb(196, 204, 222), BackColor = Color.FromArgb(10, 12, 16),
            Font = new Font("Consolas", 9.5f)
        };
        Controls.AddRange(new Control[] { glow, _label });
    }

    public void SetText(string text)
    {
        _label.Text = text;
        Invalidate();
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        try { SetWindowDisplayAffinity(Handle, WDA_EXCLUDEFROMCAPTURE); } catch { }
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        using var pen = new Pen(Color.FromArgb(38, 43, 56), 1f);
        e.Graphics.DrawRectangle(pen, 0, 0, ClientSize.Width - 1, ClientSize.Height - 1);
    }
}

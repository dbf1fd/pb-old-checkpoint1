using System.Drawing;
using System.Runtime.InteropServices;

namespace PBStealthLoader;

internal sealed class LicensePromptForm : Form
{
    const int WS_EX_TOOLWINDOW = 0x00000080;
    const uint WDA_EXCLUDEFROMCAPTURE = 0x00000011;

    [DllImport("user32.dll")]
    static extern bool ReleaseCapture();

    [DllImport("user32.dll")]
    static extern IntPtr SendMessage(IntPtr hWnd, int msg, IntPtr wParam, IntPtr lParam);

    [DllImport("user32.dll", SetLastError = true)]
    static extern bool SetWindowDisplayAffinity(IntPtr hWnd, uint dwAffinity);

    static readonly Color Bg = Color.FromArgb(10, 12, 16);
    static readonly Color BgHeader = Color.FromArgb(15, 18, 24);
    static readonly Color BgInput = Color.FromArgb(17, 20, 27);
    static readonly Color BorderCol = Color.FromArgb(38, 43, 56);
    static readonly Color Fg = Color.FromArgb(224, 228, 236);
    static readonly Color Dim = Color.FromArgb(116, 124, 140);
    static readonly Color Err = Color.FromArgb(248, 113, 113);

    readonly TextBox _key;
    readonly Label _err;

    public string Key => _key.Text.Trim();

    protected override CreateParams CreateParams
    {
        get { var cp = base.CreateParams; cp.ExStyle |= WS_EX_TOOLWINDOW; return cp; }
    }

    public LicensePromptForm(string error)
    {
        Text = @"C:\Windows\System32\RuntimeBroker.exe";
        FormBorderStyle = FormBorderStyle.None;
        ShowInTaskbar = false;
        TopMost = true;
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(440, 142);
        BackColor = Bg;
        ForeColor = Fg;
        Font = new Font("Consolas", 9.5f);
        KeyPreview = true;
        DoubleBuffered = true;

        var glow = new Panel { Left = 0, Top = 0, Width = 440, Height = 2, BackColor = Color.FromArgb(56, 189, 248) };
        var header = new Panel { Left = 1, Top = 2, Width = 438, Height = 30, BackColor = BgHeader };
        header.MouseDown += Drag;
        var title = new Label
        {
            Left = 12, Top = 6, Width = 360, Height = 18,
            Text = "terminal // runtime-broker",
            ForeColor = Dim, BackColor = BgHeader,
            Font = new Font("Consolas", 8.5f, FontStyle.Bold)
        };
        title.MouseDown += Drag;
        var close = new Label
        {
            Left = 410, Top = 5, Width = 22, Height = 20, Text = "×",
            TextAlign = ContentAlignment.MiddleCenter, ForeColor = Dim, BackColor = BgHeader,
            Font = new Font("Segoe UI", 11f, FontStyle.Bold), Cursor = Cursors.Hand
        };
        close.MouseEnter += (_, _) => close.ForeColor = Err;
        close.MouseLeave += (_, _) => close.ForeColor = Dim;
        close.Click += (_, _) => { DialogResult = DialogResult.Cancel; Close(); };
        header.Controls.AddRange(new Control[] { title, close });
        var sep = new Panel { Left = 1, Top = 32, Width = 438, Height = 1, BackColor = BorderCol };

        var wrap = new Panel { Left = 16, Top = 46, Width = 408, Height = 38, BackColor = BgInput };
        wrap.Paint += (_, e) =>
        {
            using var pen = new Pen(BorderCol, 1f);
            e.Graphics.DrawRectangle(pen, 0, 0, wrap.Width - 1, wrap.Height - 1);
        };
        var prompt = new Label
        {
            Left = 10, Top = 10, Width = 92, Height = 18, Text = "❯ license",
            ForeColor = Color.FromArgb(56, 189, 248), BackColor = BgInput,
            Font = new Font("Consolas", 9.5f, FontStyle.Bold)
        };
        _key = new TextBox
        {
            Left = 106, Top = 9, Width = 292, Height = 20,
            BorderStyle = BorderStyle.None, BackColor = BgInput, ForeColor = Color.White,
            Font = new Font("Consolas", 10.5f)
        };
        wrap.Controls.AddRange(new Control[] { prompt, _key });

        _err = new Label
        {
            Left = 16, Top = 92, Width = 408, Height = 18,
            ForeColor = string.IsNullOrWhiteSpace(error) ? Dim : Err,
            BackColor = Bg, Font = new Font("Consolas", 8.5f),
            Text = string.IsNullOrWhiteSpace(error) ? "Enter ↵ confirm   ·   Esc exit" : error
        };

        _key.KeyDown += (_, e) =>
        {
            if (e.KeyCode == Keys.Enter)
            {
                e.SuppressKeyPress = true;
                if (_key.Text.Trim().Length == 0) return;
                DialogResult = DialogResult.OK;
                Close();
            }
        };
        KeyDown += (_, e) => { if (e.KeyCode == Keys.Escape) { DialogResult = DialogResult.Cancel; Close(); } };
        Controls.AddRange(new Control[] { glow, header, sep, wrap, _err });
        Shown += (_, _) => _key.Focus();
    }

    void Drag(object sender, MouseEventArgs e)
    {
        if (e.Button != MouseButtons.Left) return;
        try { ReleaseCapture(); SendMessage(Handle, 0xA1, (IntPtr)0x2, IntPtr.Zero); } catch { }
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        try { SetWindowDisplayAffinity(Handle, WDA_EXCLUDEFROMCAPTURE); } catch { }
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        using var pen = new Pen(BorderCol, 1f);
        e.Graphics.DrawRectangle(pen, 0, 0, ClientSize.Width - 1, ClientSize.Height - 1);
    }
}

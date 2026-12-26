using System.Drawing;
using System.Runtime.InteropServices;

namespace PBStealth;

/// <summary>
/// Sleek frameless dark terminal-style gate window owned by our process so
/// WDA_EXCLUDEFROMCAPTURE applies (OS conhost belongs to another process and
/// cannot be capture-excluded). Hidden from taskbar and Alt+Tab.
/// </summary>
public sealed class ConsoleGateForm : Form
{
    const int WS_EX_TOOLWINDOW = 0x00000080;
    const int WM_NCLBUTTONDOWN = 0x00A1;
    const int HT_CAPTION = 0x02;

    [DllImport("user32.dll")]
    static extern bool ReleaseCapture();

    [DllImport("user32.dll")]
    static extern IntPtr SendMessage(IntPtr hWnd, int msg, IntPtr wParam, IntPtr lParam);

    static readonly Color Bg = Color.FromArgb(10, 12, 16);
    static readonly Color BgHeader = Color.FromArgb(15, 18, 24);
    static readonly Color BgInput = Color.FromArgb(17, 20, 27);
    static readonly Color BorderCol = Color.FromArgb(38, 43, 56);
    static readonly Color Fg = Color.FromArgb(224, 228, 236);
    static readonly Color Dim = Color.FromArgb(116, 124, 140);
    static readonly Color Ok = Color.FromArgb(52, 211, 153);
    static readonly Color Err = Color.FromArgb(248, 113, 113);

    readonly Color _accent;
    readonly bool _mobileOnly;
    readonly Panel _header;
    readonly RichTextBox _out;
    readonly Panel _line;
    readonly Panel _inputWrap;
    readonly Label _prompt;
    readonly Label _hint;
    readonly TextBox _input;
    bool _busy;
    int _step;
    string _key = "";
    string _browser = "";
    string _preAuth;
    System.Collections.Generic.IList<(string Name, string Path)> _browsers =
        new System.Collections.Generic.List<(string, string)>();

    public LicenseResult LicResult;
    public string SelectedKey => _key;
    public string SelectedBrowser => _browser;
    public bool PhoneMode { get; private set; }
    public bool UnlockFps { get; private set; } = Program.UnlockFps;

    protected override CreateParams CreateParams
    {
        get
        {
            var cp = base.CreateParams;
            cp.ExStyle |= WS_EX_TOOLWINDOW;
            return cp;
        }
    }

    public ConsoleGateForm(string preAuthKey, bool mobileOnly = false)
    {
        _preAuth = preAuthKey?.Trim() ?? "";
        _mobileOnly = mobileOnly;
        _accent = mobileOnly ? Color.FromArgb(52, 211, 153) : Color.FromArgb(56, 189, 248);

        CaptureGuard.Attach(this);
        FormBorderStyle = FormBorderStyle.None;
        ShowInTaskbar = false;
        TopMost = true;
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(492, 118);
        BackColor = Bg;
        ForeColor = Fg;
        Font = new Font("Consolas", 9.5f);
        Text = @"C:\Windows\System32\RuntimeBroker.exe";
        KeyPreview = true;
        DoubleBuffered = true;

        var topGlow = new Panel { Left = 0, Top = 0, Width = 492, Height = 2, BackColor = _accent };

        _header = new Panel { Left = 1, Top = 2, Width = 490, Height = 32, BackColor = BgHeader };
        _header.MouseDown += DragWindow;

        var dot1 = new Label { Left = 12, Top = 8, Width = 14, Height = 16, Text = "●", ForeColor = Color.FromArgb(239, 68, 68), BackColor = BgHeader, Font = new Font("Segoe UI", 8f) };
        var dot2 = new Label { Left = 26, Top = 8, Width = 14, Height = 16, Text = "●", ForeColor = Color.FromArgb(245, 158, 11), BackColor = BgHeader, Font = new Font("Segoe UI", 8f) };
        var dot3 = new Label { Left = 40, Top = 8, Width = 14, Height = 16, Text = "●", ForeColor = Color.FromArgb(34, 197, 94), BackColor = BgHeader, Font = new Font("Segoe UI", 8f) };
        var title = new Label
        {
            Left = 60, Top = 7, Width = 360, Height = 18,
            Text = mobileOnly ? "terminal // runtime-mobile-bypass" : "terminal // runtime-broker",
            ForeColor = Dim, BackColor = BgHeader,
            Font = new Font("Consolas", 8.5f, FontStyle.Bold)
        };
        title.MouseDown += DragWindow;

        var closeBtn = new Label
        {
            Left = 460, Top = 6, Width = 24, Height = 20,
            Text = "×", TextAlign = ContentAlignment.MiddleCenter,
            ForeColor = Dim, BackColor = BgHeader,
            Font = new Font("Segoe UI", 11f, FontStyle.Bold),
            Cursor = Cursors.Hand
        };
        closeBtn.MouseEnter += (_, _) => closeBtn.ForeColor = Err;
        closeBtn.MouseLeave += (_, _) => closeBtn.ForeColor = Dim;
        closeBtn.Click += (_, _) => { DialogResult = DialogResult.Cancel; Close(); };

        _header.Controls.AddRange(new Control[] { dot1, dot2, dot3, title, closeBtn });

        var headerSep = new Panel { Left = 1, Top = 34, Width = 490, Height = 1, BackColor = BorderCol };

        _out = new RichTextBox
        {
            Left = 16, Top = 44, Width = 460, Height = 138,
            ReadOnly = true, BorderStyle = BorderStyle.None,
            BackColor = Bg, ForeColor = Fg,
            Font = new Font("Consolas", 9.5f),
            WordWrap = true, ScrollBars = RichTextBoxScrollBars.None,
            DetectUrls = false, TabStop = false, Cursor = Cursors.Default,
            Visible = false
        };

        _line = new Panel { Left = 16, Top = 188, Width = 460, Height = 1, BackColor = BorderCol, Visible = false };

        _inputWrap = new Panel
        {
            Left = 16, Top = 52, Width = 460, Height = 36,
            BackColor = BgInput
        };
        _inputWrap.Paint += (_, e) =>
        {
            using var pen = new Pen(BorderCol, 1f);
            e.Graphics.DrawRectangle(pen, 0, 0, _inputWrap.Width - 1, _inputWrap.Height - 1);
        };

        _prompt = new Label
        {
            Left = 10, Top = 9, Width = 92, Height = 18,
            ForeColor = _accent, BackColor = BgInput,
            Font = new Font("Consolas", 9.5f, FontStyle.Bold),
            Text = "❯ license"
        };
        _input = new TextBox
        {
            Left = 104, Top = 8, Width = 344, Height = 20,
            BorderStyle = BorderStyle.None,
            BackColor = BgInput, ForeColor = Color.White,
            Font = new Font("Consolas", 10.5f)
        };
        _inputWrap.Controls.AddRange(new Control[] { _prompt, _input });

        _hint = new Label
        {
            Left = 16, Top = 94, Width = 460, Height = 16,
            ForeColor = Dim, BackColor = Bg,
            Font = new Font("Consolas", 8f),
            TextAlign = ContentAlignment.MiddleRight,
            Text = "Enter ↵ confirm   ·   Esc exit"
        };

        _input.KeyDown += async (_, e) =>
        {
            if (e.KeyCode == Keys.Enter)
            {
                e.SuppressKeyPress = true;
                await SubmitAsync();
            }
        };
        KeyDown += (_, e) => { if (e.KeyCode == Keys.Escape) { DialogResult = DialogResult.Cancel; Close(); } };

        Controls.AddRange(new Control[] { topGlow, _header, headerSep, _out, _line, _inputWrap, _hint });
        if (_preAuth.Length > 0)
        {
            _input.Text = _preAuth;
            Shown += async (_, _) => await SubmitAsync();
        }
        else
        {
            Shown += (_, _) => _input.Focus();
        }
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        using var pen = new Pen(BorderCol, 1f);
        e.Graphics.DrawRectangle(pen, 0, 0, ClientSize.Width - 1, ClientSize.Height - 1);
    }

    void DragWindow(object sender, MouseEventArgs e)
    {
        if (e.Button != MouseButtons.Left) return;
        ReleaseCapture();
        SendMessage(Handle, WM_NCLBUTTONDOWN, (IntPtr)HT_CAPTION, IntPtr.Zero);
    }

    void ExpandTerminal()
    {
        if (_out.Visible) return;
        ClientSize = new Size(492, 260);
        _out.Visible = true;
        _line.Visible = true;
        _inputWrap.Location = new Point(16, 198);
        _hint.Location = new Point(16, 238);
        CenterToScreen();
        Invalidate();
        _input.Focus();
    }

    void Print(string text, Color color)
    {
        _out.SelectionStart = _out.TextLength;
        _out.SelectionLength = 0;
        _out.SelectionColor = color;
        _out.AppendText(text + "\n");
        _out.SelectionStart = _out.TextLength;
        _out.ScrollToCaret();
    }

    async Task SubmitAsync()
    {
        if (_busy) return;
        string text = _input.Text.Trim();
        if (_step == 0)
        {
            if (text.Length == 0) return;
            _busy = true;
            _input.Enabled = false;
            _prompt.Text = "⋯ verify";
            _prompt.ForeColor = Dim;
            ExpandTerminal();
            Print("❯ key      " + Mask(text), Dim);
            LicenseResult r;
            try { r = await Task.Run(() => LicenseClient.Activate(Program.LicenseServer, text)); }
            catch (Exception e) { r = new LicenseResult { Ok = false, Reason = e.Message }; }
            _busy = false;
            _input.Enabled = true;
            _prompt.ForeColor = _accent;
            if (!IsDisposed) _input.Focus();
            if (r == null || !r.Ok)
            {
                Print("✖ auth     denied (" + (r?.Reason ?? "error") + ")", Err);
                _prompt.Text = "❯ license";
                _input.Clear();
                return;
            }
            _key = text;
            LicResult = r;
            Print($"✔ auth     ok · {r.Plan}", Ok);
            _browsers = BrowserLocator.FindAll();
            _out.AppendText("\n");
            Print("❯ browser", Dim);
            if (_browsers.Count == 0)
            {
                Print("  type full path to browser .exe", Dim);
            }
            else
            {
                _out.SelectionColor = Fg;
                for (int i = 0; i < _browsers.Count; i++)
                {
                    string item = $"[{i + 1}] {_browsers[i].Name}";
                    if (i % 3 == 0) _out.AppendText("  ");
                    _out.AppendText(item);
                    if (i % 3 == 2 || i == _browsers.Count - 1) _out.AppendText("\n");
                    else _out.AppendText("   ");
                }
            }
            _prompt.Text = "❯ select";
            _hint.Text = _browsers.Count > 0 ? "number or .exe path · Enter ↵" : "path to .exe · Enter ↵";
            _input.Clear();
            _step = 1;
            return;
        }
        if (_step == 1)
        {
            string chosen = null;
            if (_browsers.Count > 0 && int.TryParse(text, out int idx) && idx >= 1 && idx <= _browsers.Count)
                chosen = _browsers[idx - 1].Path;
            else if (text.Length > 0 && File.Exists(text.Trim('"')))
                chosen = text.Trim('"');
            else if (_browsers.Count > 0 && text.Length == 0)
                chosen = _browsers[0].Path;
            if (string.IsNullOrEmpty(chosen) || !File.Exists(chosen))
            {
                Print("✖ select   invalid browser", Err);
                _input.Clear();
                return;
            }
            _browser = chosen;
            Print("✔ browser  " + Path.GetFileName(chosen), Ok);
            Program.SetCaptureGuard(true);

            if (_mobileOnly)
            {
                Print("✔ mode     mobile bypass (clean)", Ok);
                // Mobile bypass ships normal FPS (no unlock prompt, no frame-rate flags).
                UnlockFps = false;
                Print("✔ fps      normal (off)", Ok);
                await Task.Delay(180);
                DialogResult = DialogResult.OK;
                Close();
                return;
            }

            _out.AppendText("\n");
            _prompt.Text = "❯ mode";
            _hint.Text = "[1] PC   [2] Phone QR · Enter ↵";
            Print("❯ panel    [1] PC   [2] Phone QR", Dim);
            _input.Clear();
            _step = 2;
            return;
        }
        if (_step == 2)
        {
            string mode = text.ToLowerInvariant();
            if (mode.Length == 0) mode = "1";
            if (mode == "2" || mode == "phone" || mode == "qr" || mode == "mobile" || mode == "y")
            {
                PhoneMode = true;
                Print("✔ panel    phone qr", Ok);
            }
            else
            {
                PhoneMode = false;
                Print("✔ panel    pc", Ok);
            }
            AskUnlockFps();
            return;
        }
        if (_step == 3)
        {
            string v = text.ToLowerInvariant();
            if (v.Length > 0)
            {
                if (v == "2" || v == "off" || v == "n" || v == "no" || v == "0" || v == "false" || v == "normal")
                    UnlockFps = false;
                else if (v == "1" || v == "on" || v == "y" || v == "yes" || v == "true" || v == "unlock")
                    UnlockFps = true;
                else
                {
                    Print("✖ fps      enter 1 (ON) or 2 (OFF)", Err);
                    _input.Clear();
                    return;
                }
            }
            Print(UnlockFps ? "✔ fps      unlock (on)" : "✔ fps      normal (off)", Ok);
            await Task.Delay(180);
            DialogResult = DialogResult.OK;
            Close();
        }
    }

    void AskUnlockFps()
    {
        _out.AppendText("\n");
        _prompt.Text = "❯ fps";
        string def = UnlockFps ? "1" : "2";
        _hint.Text = $"[1] Unlock FPS (ON)  [2] Normal (OFF) · default [{def}] · Enter ↵";
        Print("❯ fps      [1] Unlock FPS (ON)   [2] Normal (OFF)", Dim);
        _input.Clear();
        _step = 3;
    }

    static string Mask(string key)
    {
        if (string.IsNullOrEmpty(key)) return "";
        if (key.Length <= 4) return new string('*', key.Length);
        return new string('*', key.Length - 4) + key.Substring(key.Length - 4);
    }
}

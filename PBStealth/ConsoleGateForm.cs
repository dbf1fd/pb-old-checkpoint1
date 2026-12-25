using System.Drawing;

namespace PBStealth;

/// <summary>
/// Compact terminal-style gate window owned by our process so
/// WDA_EXCLUDEFROMCAPTURE applies (the conhost console belongs to another process
/// and rejects SetWindowDisplayAffinity). Hidden from taskbar and Alt+Tab.
/// </summary>
public sealed class ConsoleGateForm : Form
{
    const int WS_EX_TOOLWINDOW = 0x00000080;
    static readonly Color Bg = Color.FromArgb(8, 9, 11);
    static readonly Color Fg = Color.FromArgb(214, 214, 220);
    static readonly Color Dim = Color.FromArgb(120, 124, 134);
    static readonly Color Accent = Color.FromArgb(96, 165, 250);
    static readonly Color Ok = Color.FromArgb(74, 222, 128);
    static readonly Color Err = Color.FromArgb(248, 113, 113);

    readonly RichTextBox _out;
    readonly Panel _line;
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

    protected override CreateParams CreateParams
    {
        get
        {
            var cp = base.CreateParams;
            cp.ExStyle |= WS_EX_TOOLWINDOW;
            return cp;
        }
    }

    public ConsoleGateForm(string preAuthKey)
    {
        _preAuth = preAuthKey?.Trim() ?? "";
        CaptureGuard.Attach(this);
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;
        MinimizeBox = false;
        ShowInTaskbar = false;
        TopMost = true;
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(464, 74);
        BackColor = Bg;
        ForeColor = Fg;
        Font = new Font("Consolas", 9.5f);
        Text = @"C:\Windows\System32\RuntimeBroker.exe";
        KeyPreview = true;

        var accent = new Panel { Left = 0, Top = 0, Width = 464, Height = 2, BackColor = Accent };

        _out = new RichTextBox
        {
            Left = 14, Top = 12, Width = 436, Height = 128,
            ReadOnly = true, BorderStyle = BorderStyle.None,
            BackColor = Bg, ForeColor = Fg,
            Font = new Font("Consolas", 9.5f),
            WordWrap = true, ScrollBars = RichTextBoxScrollBars.None,
            DetectUrls = false, TabStop = false, Cursor = Cursors.Default,
            Visible = false
        };
        _line = new Panel { Left = 14, Top = 152, Width = 436, Height = 1, BackColor = Color.FromArgb(42, 45, 52), Visible = false };
        _prompt = new Label
        {
            Left = 14, Top = 26, Width = 84, Height = 22,
            ForeColor = Accent, BackColor = Bg,
            Font = new Font("Consolas", 9.5f, FontStyle.Bold),
            Text = "license :"
        };
        _input = new TextBox
        {
            Left = 98, Top = 24, Width = 352, Height = 24,
            BorderStyle = BorderStyle.None,
            BackColor = Bg, ForeColor = Color.White,
            Font = new Font("Consolas", 10.5f)
        };
        _hint = new Label
        {
            Left = 250, Top = 184, Width = 200, Height = 14,
            ForeColor = Color.FromArgb(75, 85, 99), BackColor = Bg,
            Font = new Font("Segoe UI", 7.5f), TextAlign = ContentAlignment.MiddleRight,
            Text = "Enter ↵", Visible = false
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

        Controls.AddRange(new Control[] { accent, _out, _line, _prompt, _input, _hint });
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

    void ExpandForBrowserStep()
    {
        ClientSize = new Size(464, 200);
        _out.Location = new Point(14, 12);
        _out.Visible = true;
        _line.Visible = true;
        _hint.Visible = true;
        _prompt.Location = new Point(14, 162);
        _input.Location = new Point(98, 160);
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
            _prompt.Text = "verify :";
            _prompt.ForeColor = Dim;
            Print("license : " + Mask(text), Dim);
            LicenseResult r;
            try { r = await Task.Run(() => LicenseClient.Activate(Program.LicenseServer, text)); }
            catch (Exception e) { r = new LicenseResult { Ok = false, Reason = e.Message }; }
            _busy = false;
            _input.Enabled = true;
            _prompt.ForeColor = Accent;
            if (!IsDisposed) _input.Focus();
            if (r == null || !r.Ok)
            {
                Print("license : invalid (" + (r?.Reason ?? "error") + ")", Err);
                _prompt.Text = "license :";
                _input.Clear();
                return;
            }
            _key = text;
            LicResult = r;
            ExpandForBrowserStep();
            Print("license : ok", Ok);
            _browsers = BrowserLocator.FindAll();
            _out.AppendText("\n");
            Print("browser :", Dim);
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
            _prompt.Text = "select :";
            _hint.Text = _browsers.Count > 0 ? "number or path · Enter ↵" : "path to .exe · Enter ↵";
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
                Print("select : invalid", Err);
                _input.Clear();
                return;
            }
            _browser = chosen;
            Print("browser : " + Path.GetFileName(chosen), Ok);
            Program.SetCaptureGuard(true);
            _out.AppendText("\n");
            _prompt.Text = "select :";
            _hint.Text = "1 PC · 2 QR · Enter ↵";
            Print("settings : [1] PC   [2] Phone QR", Dim);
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
                Print("settings : phone qr", Ok);
            }
            else
            {
                PhoneMode = false;
                Print("settings : pc", Ok);
            }
            DialogResult = DialogResult.OK;
            Close();
        }
    }

    static string Mask(string key)
    {
        if (string.IsNullOrEmpty(key)) return "";
        if (key.Length <= 4) return new string('*', key.Length);
        return new string('*', key.Length - 4) + key.Substring(key.Length - 4);
    }
}

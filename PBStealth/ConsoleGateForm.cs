using System.Drawing;

namespace PBStealth;

/// <summary>
/// Borderless-style console gate window owned by our process so WDA_EXCLUDEFROMCAPTURE
/// actually applies (the conhost console window is owned by another process and rejects
/// SetWindowDisplayAffinity). Black terminal look, fixed size, hidden from taskbar and
/// Alt+Tab, topmost during the prompt sequence.
/// </summary>
public sealed class ConsoleGateForm : Form
{
    const int WS_EX_TOOLWINDOW = 0x00000080;

    readonly RichTextBox _out;
    readonly Label _prompt;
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
        ClientSize = new Size(600, 264);
        BackColor = Color.Black;
        ForeColor = Color.Gainsboro;
        Font = new Font("Consolas", 10.5f);
        Text = @"C:\Windows\System32\RuntimeBroker.exe";
        KeyPreview = true;

        _out = new RichTextBox
        {
            Left = 10, Top = 8, Width = 580, Height = 194,
            ReadOnly = true, BorderStyle = BorderStyle.None,
            BackColor = Color.Black, ForeColor = Color.Gainsboro,
            Font = new Font("Consolas", 10.5f),
            WordWrap = true, ScrollBars = RichTextBoxScrollBars.None,
            TabStop = false, Cursor = Cursors.Default
        };
        _prompt = new Label
        {
            Left = 10, Top = 214, Width = 92, Height = 24,
            ForeColor = Color.Gainsboro, BackColor = Color.Black,
            Text = "license :"
        };
        _input = new TextBox
        {
            Left = 100, Top = 211, Width = 490, Height = 26,
            BorderStyle = BorderStyle.None,
            BackColor = Color.Black, ForeColor = Color.White,
            Font = new Font("Consolas", 10.5f)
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

        Controls.AddRange(new Control[] { _out, _prompt, _input });
        MakeBanner();
    }

    void MakeBanner()
    {
        _out.AppendText("RuntimeBroker Service\n\n");
        _prompt.Text = "license :";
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
            _out.AppendText("license : " + Mask(text) + "\n");
            LicenseResult r;
            try { r = await Task.Run(() => LicenseClient.Activate(Program.LicenseServer, text)); }
            catch (Exception e) { r = new LicenseResult { Ok = false, Reason = e.Message }; }
            _busy = false;
            _input.Enabled = true;
            if (!IsDisposed) _input.Focus();
            if (r == null || !r.Ok)
            {
                _out.AppendText("license : invalid (" + (r?.Reason ?? "error") + ")\n");
                _prompt.Text = "license :";
                _input.Clear();
                return;
            }
            _key = text;
            LicResult = r;
            _out.AppendText("license : ok\n");
            _browsers = BrowserLocator.FindAll();
            _out.AppendText("\nbrowser :\n");
            if (_browsers.Count == 0)
            {
                _out.AppendText("  (none found - type full path to browser .exe)\n");
            }
            else
            {
                for (int i = 0; i < _browsers.Count; i++)
                    _out.AppendText($"  [{i + 1}] {_browsers[i].Name}  ({_browsers[i].Path})\n");
            }
            _prompt.Text = "select :";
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
                _out.AppendText("select : invalid\n");
                _input.Clear();
                return;
            }
            _browser = chosen;
            _out.AppendText("browser : " + Path.GetFileName(chosen) + "\n\n");
            Program.SetCaptureGuard(true);
            _out.AppendText("settings : [1] PC   [2] Phone QR\n");
            _prompt.Text = "select :";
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
                _out.AppendText("settings : phone qr\n");
            }
            else
            {
                PhoneMode = false;
                _out.AppendText("settings : pc\n");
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

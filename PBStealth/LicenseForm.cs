using System.Drawing;
using System.Drawing.Drawing2D;

namespace PBStealth;

/// <summary>
/// Standalone activation gate, two steps:
///   1. license key — wrong key → animated shake, window stays;
///   2. browser picker — scans the machine for Chromium browsers and lets the
///      user pick the one to play through before the app continues.
/// </summary>
public sealed class LicenseForm : Form
{
    const int W = 460, H = 360;

    readonly System.Windows.Forms.Timer _anim = new() { Interval = 33 };
    float _t;                    // animation clock, seconds
    float _hueShift;
    int _shakeFrame;             // countdown of shake frames, negative = settle
    Color _statusColor = Color.FromArgb(150, 160, 180);
    bool _busy;
    bool _activated;
    float _fade = 0f;            // 0 → 1 fade-in, then 1 → 0 on success

    Panel _card;
    Panel _stepKey, _stepBrowser;
    TextBox _key;
    Button _go;
    Label _status;
    ComboBox _browserList;
    Label _browserInfo;

    System.Collections.Generic.IList<(string Name, string Path)> _browsers =
        new System.Collections.Generic.List<(string, string)>();

    public bool WasActivated => _activated;
    public string KeyText => _key?.Text?.Trim() ?? "";

    public LicenseForm()
    {
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        ShowInTaskbar = false;
        ClientSize = new Size(W, H);
        DoubleBuffered = true;
        KeyPreview = true;
        BackColor = Color.FromArgb(24, 28, 38);

        var card = new Panel
        {
            Left = 0, Top = 0, Width = W, Height = H,
            BackColor = Color.FromArgb(24, 28, 38)
        };
        _card = card;
        Controls.Add(card);

        var close = new Label
        {
            Text = "✕", Left = W - 56, Top = 10, Width = 30, Height = 26,
            ForeColor = Color.FromArgb(130, 140, 160),
            Font = new Font("Segoe UI", 10f),
            BackColor = Color.Transparent, Cursor = Cursors.Hand, TextAlign = ContentAlignment.MiddleCenter
        };
        close.Click += (_, _) => { _activated = false; Close(); };
        close.MouseEnter += (_, _) => close.ForeColor = Color.FromArgb(255, 90, 90);
        close.MouseLeave += (_, _) => close.ForeColor = Color.FromArgb(130, 140, 160);
        card.Controls.Add(close);

        BuildKeyStep();
        BuildBrowserStep();

        card.Paint += CardPaint;

        _anim.Tick += (_, _) => Step();
        _anim.Start();

        KeyDown += (_, e) => { if (e.KeyCode == Keys.Escape) { _activated = false; Close(); } };

        Opacity = 0;
        _key.Focus();
    }

    // ---------------- step 1: license ----------------

    void BuildKeyStep()
    {
        _stepKey = new Panel
        {
            Left = 0, Top = 0, Width = W, Height = H,
            BackColor = Color.Transparent
        };

        var shield = new PictureBox
        {
            Left = 0, Top = 30, Width = W - 40, Height = 56,
            Image = I18n.Logo,
            SizeMode = PictureBoxSizeMode.Zoom,
            BackColor = Color.Transparent
        };
        var title = new Label
        {
            Text = I18n.BrandVersion + " — " + I18n.L("ยืนยันคีย์ไลเซนส์", "License Activation"),
            Left = 0, Top = 88, Width = W - 40, Height = 30,
            Font = new Font("Segoe UI Semibold", 12.5f),
            ForeColor = Color.White, BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };
        var sub = new Label
        {
            Text = I18n.L("กรุณาใส่คีย์ไลเซนส์เพื่อปลดล็อกการใช้งาน", "Enter your license key to unlock the app"),
            Left = 0, Top = 122, Width = W - 40, Height = 20,
            Font = new Font("Segoe UI", 9.5f),
            ForeColor = Color.FromArgb(150, 160, 180), BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };

        _key = new TextBox
        {
            Left = 40, Top = 168, Width = W - 92, Height = 34,
            Font = new Font("Consolas", 12f),
            ForeColor = Color.White,
            BackColor = Color.FromArgb(15, 18, 26),
            BorderStyle = BorderStyle.FixedSingle,
        };
        _key.TextChanged += (_, _) => SetStatus("", Color.FromArgb(150, 160, 180));
        _key.KeyDown += (_, e) => { if (e.KeyCode == Keys.Enter) ActivateNow(); };

        _go = new Button
        {
            Text = "ACTIVATE", Left = 40, Top = 218, Width = W - 92, Height = 40,
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(37, 99, 235),
            ForeColor = Color.White,
            Font = new Font("Segoe UI Semibold", 10.5f),
            Cursor = Cursors.Hand,
        };
        _go.FlatAppearance.BorderSize = 0;
        _go.FlatAppearance.MouseOverBackColor = Color.FromArgb(59, 118, 255);
        _go.Click += (_, _) => ActivateNow();

        _status = new Label
        {
            Left = 20, Top = 272, Width = W - 80, Height = 22,
            ForeColor = _statusColor, BackColor = Color.Transparent,
            Font = new Font("Segoe UI", 9f), TextAlign = ContentAlignment.MiddleCenter
        };

        var hwid = new Label
        {
            Left = 20, Top = 296, Width = W - 40, Height = 16,
            ForeColor = Color.FromArgb(100, 110, 130), BackColor = Color.Transparent,
            Font = new Font("Consolas", 8f), TextAlign = ContentAlignment.MiddleCenter,
            Text = "hwid " + LicenseClient.Hwid()[..16] + "…"
        };

        _stepKey.Controls.AddRange(new Control[] { shield, title, sub, _key, _go, _status, hwid });
        _card.Controls.Add(_stepKey);
    }

    // ---------------- step 2: browser picker ----------------

    void BuildBrowserStep()
    {
        _stepBrowser = new Panel
        {
            Left = 0, Top = 0, Width = W, Height = H,
            BackColor = Color.Transparent,
            Visible = false
        };

        var globe = new Label
        {
            Text = "🌐", Left = 0, Top = 34, Width = W - 40, Height = 44,
            Font = new Font("Segoe UI Emoji", 20f),
            ForeColor = Color.White, BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };
        var title = new Label
        {
            Text = I18n.L("เลือกเบราว์เซอร์สำหรับเล่น", "Choose a browser to play through"),
            Left = 0, Top = 82, Width = W - 40, Height = 30,
            Font = new Font("Segoe UI Semibold", 13.5f),
            ForeColor = Color.White, BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };
        var sub = new Label
        {
            Text = I18n.L("สแกนหาเบราว์เซอร์ในเครื่องอัตโนมัติ — เลือกตัวที่จะใช้เข้าเกม", "Auto-scanned browsers on this machine — pick the one to launch"),
            Left = 0, Top = 112, Width = W - 40, Height = 20,
            Font = new Font("Segoe UI", 9.5f),
            ForeColor = Color.FromArgb(150, 160, 180), BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };

        _browserList = new ComboBox
        {
            Left = 40, Top = 160, Width = W - 92, Height = 34,
            Font = new Font("Segoe UI", 10f),
            DropDownStyle = ComboBoxStyle.DropDownList,
            FlatStyle = FlatStyle.Flat,
            ForeColor = Color.White,
            BackColor = Color.FromArgb(15, 18, 26),
        };

        var rescan = new Button
        {
            Text = "↻ " + I18n.L("สแกนใหม่", "Rescan"), Left = 40, Top = 202, Width = 110, Height = 30,
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(40, 46, 60),
            ForeColor = Color.White,
            Font = new Font("Segoe UI", 9f),
            Cursor = Cursors.Hand,
        };
        rescan.FlatAppearance.BorderSize = 0;
        rescan.FlatAppearance.MouseOverBackColor = Color.FromArgb(55, 62, 80);
        rescan.Click += (_, _) => FillBrowsers();

        _browserInfo = new Label
        {
            Left = 160, Top = 206, Width = W - 200, Height = 24,
            ForeColor = Color.FromArgb(100, 110, 130), BackColor = Color.Transparent,
            Font = new Font("Segoe UI", 8.5f),
            TextAlign = ContentAlignment.MiddleLeft,
        };

        var go = new Button
        {
            Text = "START →", Left = 40, Top = 250, Width = W - 92, Height = 40,
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(37, 99, 235),
            ForeColor = Color.White,
            Font = new Font("Segoe UI Semibold", 10.5f),
            Cursor = Cursors.Hand,
        };
        go.FlatAppearance.BorderSize = 0;
        go.FlatAppearance.MouseOverBackColor = Color.FromArgb(59, 118, 255);
        go.Click += (_, _) => FinishBrowserStep();

        _stepBrowser.Controls.AddRange(new Control[] { globe, title, sub, _browserList, rescan, _browserInfo, go });
        _card.Controls.Add(_stepBrowser);
    }

    void FillBrowsers()
    {
        _browsers = BrowserLocator.FindAll();
        _browserList.Items.Clear();
        _browserList.Items.Add(I18n.L("Auto (สแกนอัตโนมัติ)", "Auto (scan)"));
        foreach (var (name, path) in _browsers) _browserList.Items.Add(name + " — " + path);
        _browserList.SelectedIndex = 0;
        _browserInfo.Text = I18n.L("เจอ " + _browsers.Count + " เบราว์เซอร์ในเครื่องนี้", _browsers.Count + " browser(s) found");
    }

    void FinishBrowserStep()
    {
        Program.BrowserPath = _browserList.SelectedIndex <= 0 ? "" : _browsers[_browserList.SelectedIndex - 1].Path;
        Program.SaveConfig();
        Program.Log("license gate: browser = " + (Program.BrowserPath == "" ? "auto" : Program.BrowserPath));
        SetStatus(I18n.L("✓ พร้อมใช้งาน  กำลังเข้าสู่โปรแกรม...", "✓ Ready — starting app..."), Color.FromArgb(80, 240, 140));
        _status.BringToFront();
        _status.Visible = true;
        _activated = true;   // fade-out, then Main continues
    }

    // ---------------- animation ----------------

    void Step()
    {
        _t += 0.033f;
        _hueShift = (_hueShift + 0.4f) % 360f;
        if (_shakeFrame != 0)
        {
            _shakeFrame = Math.Abs(_shakeFrame) - 1;
            int decay = Math.Max(0, 8 - _shakeFrame);
            int amp = _shakeFrame < 0 ? 0 : Math.Max(0, 9 - decay);
            int off = (int)(Math.Sin(_t * 60f) * amp);
            _card.Left = off;
            if (_shakeFrame < 0) { _shakeFrame = 0; _card.Left = 0; }
        }
        if (_fade < 1f && !_activated)
        {
            _fade = Math.Min(1f, _fade + 0.05f);
            Opacity = _fade;
        }
        else if (_activated)
        {
            _fade = Math.Max(0f, _fade - 0.06f);
            Opacity = _fade;
            if (_fade <= 0f) { _anim.Stop(); Close(); }
        }
        _card.Invalidate();
    }

    void CardPaint(object sender, PaintEventArgs e)
    {
        var g = e.Graphics;
        // animated top accent bar (hue-cycling gradient)
        Color a = ColorHsl(_hueShift % 360f, 0.75f, 0.55f), b = ColorHsl((_hueShift + 60f) % 360f, 0.75f, 0.55f);
        using (var grad = new LinearGradientBrush(new Rectangle(0, 0, _card.Width, 4), a, b, 0f))
            g.FillRectangle(grad, 0, 0, _card.Width, 4);

        // pulsing border glow
        float pulse = 0.35f + 0.25f * (float)Math.Sin(_t * 2.5);
        using var pen = new Pen(Color.FromArgb((int)(pulse * 255), 37, 99, 235), 1);
        g.DrawRectangle(pen, 0, 0, _card.Width - 1, _card.Height - 1);
    }

    static Color ColorHsl(float h, float s, float l)
    {
        double hue = h / 360.0 * 6.0;
        double c = (1 - Math.Abs(2 * l - 1)) * s;
        double x = c * (1 - Math.Abs(hue % 2 - 1));
        double m = l - c / 2;
        double r = 0, g = 0, b = 0;
        switch ((int)hue % 6)
        {
            case 0: r = c; g = x; break;
            case 1: r = x; g = c; break;
            case 2: g = c; b = x; break;
            case 3: g = x; b = c; break;
            case 4: r = x; b = c; break;
            case 5: r = c; b = x; break;
        }
        return Color.FromArgb(
            (int)Math.Round((r + m) * 255),
            (int)Math.Round((g + m) * 255),
            (int)Math.Round((b + m) * 255));
    }

    void SetStatus(string text, Color color)
    {
        _statusColor = color;
        _status.Text = text;
        _status.ForeColor = color;
    }

    async void ActivateNow()
    {
        if (_busy) return;
        string key = _key.Text.Trim();
        if (key.Length == 0)
        {
            SetStatus(I18n.L("กรุณาใส่คีย์ก่อน", "Enter your key first"), Color.FromArgb(255, 160, 60));
            Shake();
            return;
        }

        _busy = true;
        _go.Enabled = false;
        _go.Text = I18n.L("กำลังตรวจสอบ...", "Checking...");
        SetStatus(I18n.L("กำลังเชื่อมต่อเซิร์ฟเวอร์...", "Contacting license server..."), Color.FromArgb(120, 200, 255));

        var r = await Task.Run(() => LicenseClient.Activate(Program.LicenseServer, key));

        _busy = false;
        _go.Enabled = true;
        _go.Text = "ACTIVATE";

        if (r.Ok)
        {
            Program.LicenseKey = key;
            Program.LicenseStatus = $"active · {r.Plan} · ถึง {r.ExpiresLocal:yyyy-MM-dd HH:mm}";
            Program.FeaturesLocked = false;
            Program.SaveConfig();
            Program.Log("license gate: activated (" + Program.LicenseStatus + ")");

            SetStatus(I18n.L("✓ ยืนยันสำเร็จ", "✓ Key accepted"), Color.FromArgb(80, 240, 140));
            FillBrowsers();
            _stepKey.Visible = false;    // switch to the browser picker step
            _stepBrowser.Visible = true;
            _stepBrowser.BringToFront();
        }
        else
        {
            SetStatus("✗ " + r.Reason, Color.FromArgb(255, 90, 90));
            Shake();
        }
    }

    void Shake() => _shakeFrame = 14;

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        // Prevent the fade loop from double-closing; treat any close as refusal
        // unless activation succeeded.
        _anim.Stop();
        base.OnFormClosing(e);
    }
}

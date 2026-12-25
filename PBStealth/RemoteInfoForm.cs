using System.Drawing;
using System.Runtime.InteropServices;
using QRCoder;

namespace PBStealth;

/// <summary>Compact remote-settings window: QR for the phone, links, hide/enable
/// toggles. Borderless + layered so WDA excludes it cleanly from capture; closing
/// leaves the PC stealth (tray hidden).</summary>
public sealed class RemoteInfoForm : Form
{
    static RemoteInfoForm _open;
    readonly Label _title, _status, _hint;
    readonly PictureBox _qr;
    readonly TextBox _links;
    readonly CheckBox _enabled, _hide;
    readonly Button _copyBtn, _refreshBtn, _closeBtn, _langBtn, _topCloseBtn;
    bool _loading;
    Image _qrImage;

    [DllImport("user32.dll")] static extern bool ReleaseCapture();
    [DllImport("user32.dll")] static extern IntPtr SendMessage(IntPtr hWnd, int msg, IntPtr wParam, IntPtr lParam);

    public static void ShowInfo()
    {
        if (_open == null || _open.IsDisposed) _open = new RemoteInfoForm();
        _open.RefreshState();
        _open.Show();
        _open.BringToFront();
        _open.Activate();
    }

    RemoteInfoForm()
    {
        CaptureGuard.Attach(this);
        FormBorderStyle = FormBorderStyle.None;
        MaximizeBox = false;
        MinimizeBox = false;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        DoubleBuffered = true;
        Opacity = 0.99; // layered window -> WDA exclusion stays invisible in capture on Win10
        ClientSize = new Size(580, 452);
        BackColor = Color.FromArgb(16, 19, 26);
        ForeColor = Color.White;
        Font = new Font("Segoe UI", 9.5f);
        MouseDown += DragWindow;

        _title = new Label
        {
            Left = 14, Top = 12, Width = 456, Height = 24,
            ForeColor = Color.FromArgb(121, 192, 255),
            Font = new Font("Segoe UI Semibold", 10.5f)
        };
        _langBtn = new Button
        {
            Left = 478, Top = 10, Width = 44, Height = 26,
            FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(40, 46, 60), ForeColor = Color.White,
            Font = new Font("Segoe UI Semibold", 9f), Cursor = Cursors.Hand
        };
        _langBtn.FlatAppearance.BorderSize = 0;
        _topCloseBtn = new Button
        {
            Left = 530, Top = 8, Width = 36, Height = 28,
            FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(40, 46, 60), ForeColor = Color.White,
            Font = new Font("Segoe UI Symbol", 10f), Text = "✕", Cursor = Cursors.Hand
        };
        _topCloseBtn.FlatAppearance.BorderSize = 0;
        _status = new Label
        {
            Left = 14, Top = 42, Width = 552, Height = 20,
            ForeColor = Color.FromArgb(150, 160, 180)
        };
        _qr = new PictureBox
        {
            Left = 14, Top = 68, Width = 196, Height = 196,
            BackColor = Color.White, SizeMode = PictureBoxSizeMode.Zoom,
            BorderStyle = BorderStyle.FixedSingle
        };
        _links = new TextBox
        {
            Left = 226, Top = 68, Width = 340, Height = 100,
            Multiline = true, ReadOnly = true, ScrollBars = ScrollBars.Vertical,
            BackColor = Color.FromArgb(21, 28, 38), ForeColor = Color.White,
            BorderStyle = BorderStyle.FixedSingle,
            Font = new Font("Consolas", 8.5f)
        };
        _copyBtn = new Button
        {
            Left = 226, Top = 178, Width = 162, Height = 32,
            FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(37, 99, 235), ForeColor = Color.White,
            Font = new Font("Segoe UI Semibold", 9f), Cursor = Cursors.Hand
        };
        _copyBtn.FlatAppearance.BorderSize = 0;
        _refreshBtn = new Button
        {
            Left = 404, Top = 178, Width = 162, Height = 32,
            FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(40, 46, 60), ForeColor = Color.White,
            Font = new Font("Segoe UI Semibold", 9f), Cursor = Cursors.Hand
        };
        _refreshBtn.FlatAppearance.BorderSize = 0;
        _enabled = new CheckBox
        {
            Left = 14, Top = 278, Width = 552, Height = 26,
            ForeColor = Color.White, BackColor = Color.Transparent
        };
        _hide = new CheckBox
        {
            Left = 14, Top = 308, Width = 552, Height = 26,
            ForeColor = Color.White, BackColor = Color.Transparent
        };
        _hint = new Label
        {
            Left = 14, Top = 342, Width = 552, Height = 44,
            ForeColor = Color.FromArgb(150, 160, 180)
        };
        _closeBtn = new Button
        {
            Left = 404, Top = 402, Width = 162, Height = 34,
            FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(40, 46, 60), ForeColor = Color.White,
            Font = new Font("Segoe UI Semibold", 9f), Cursor = Cursors.Hand
        };
        _closeBtn.FlatAppearance.BorderSize = 0;

        _title.MouseDown += DragWindow;
        _status.MouseDown += DragWindow;
        _hint.MouseDown += DragWindow;
        _langBtn.Click += (_, _) =>
        {
            I18n.Lang = I18n.IsEn ? "th" : "en";
            Program.SaveConfig();
            Program.RefreshTrayLanguage();
            ApplyLanguage();
            RefreshState();
        };
        _topCloseBtn.Click += (_, _) => Hide();
        _enabled.CheckedChanged += (_, _) =>
        {
            if (_loading) return;
            Program.SetRemoteEnabled(_enabled.Checked);
            RefreshState();
        };
        _hide.CheckedChanged += (_, _) =>
        {
            if (_loading) return;
            Program.SetRemoteHidePcPanel(_hide.Checked);
            RefreshState();
        };
        _copyBtn.Click += (_, _) =>
        {
            try
            {
                string first = _links.Text.Split(new[] { '\r', '\n' }, StringSplitOptions.RemoveEmptyEntries).FirstOrDefault();
                if (!string.IsNullOrWhiteSpace(first))
                {
                    Clipboard.SetText(first.Trim());
                    _status.Text = I18n.L("คัดลอกลิงก์แล้ว", "Link copied");
                    _status.ForeColor = Color.FromArgb(63, 185, 80);
                }
            }
            catch { }
        };
        _refreshBtn.Click += (_, _) => RefreshState();
        _closeBtn.Click += (_, _) => Hide();

        Controls.AddRange(new Control[] { _title, _langBtn, _topCloseBtn, _status, _qr, _links, _copyBtn, _refreshBtn, _enabled, _hide, _hint, _closeBtn });
        ApplyLanguage();
    }

    void DragWindow(object sender, MouseEventArgs e)
    {
        if (e.Button != MouseButtons.Left) return;
        try
        {
            ReleaseCapture();
            SendMessage(Handle, 0xA1, (IntPtr)0x2, IntPtr.Zero);
        }
        catch { }
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        using var pen = new Pen(Color.FromArgb(60, 70, 90), 1f);
        e.Graphics.DrawRectangle(pen, 0, 0, ClientSize.Width - 1, ClientSize.Height - 1);
    }

    void ApplyLanguage()
    {
        Text = I18n.L("ตั้งค่าผ่านมือถือ", "Remote settings (phone)");
        _title.Text = I18n.L("RuntimeBroker — ตั้งค่าผ่านมือถือ", "RuntimeBroker — REMOTE SETTINGS (PHONE)");
        _langBtn.Text = I18n.IsEn ? "ไทย" : "EN";
        _enabled.Text = I18n.L("เปิดปรับค่าผ่านมือถือ (Phone remote)", "Enable remote settings (phone)");
        _hide.Text = I18n.L("ซ่อน settings panel + tray icon บน PC (ปรับได้เฉพาะมือถือ)", "Hide settings panel + tray icon on PC (phone controls only)");
        _hint.Text = I18n.L(
            "สแกน QR ด้วยกล้องมือถือ หรือเปิดลิงก์ในเบราว์เซอร์ที่ต่อ Wi-Fi เดียวกัน; ถ้าเปิดไม่ได้ให้ Allow RuntimeBroker ผ่าน Windows Firewall (Private). ปิดหน้าต่างนี้แล้ว PC จะเนียน (ไม่มี tray) และแก้ค่า/ปิดโปรแกรมได้จากมือถือเท่านั้น",
            "Scan the QR with the phone camera or open the link in a browser on the same Wi-Fi; if it fails allow RuntimeBroker through Windows Firewall (Private). Close this window and the PC stays stealth (no tray); adjust settings or exit only from the phone.");
        _copyBtn.Text = I18n.L("คัดลอกลิงก์", "Copy link");
        _refreshBtn.Text = I18n.L("รีเฟรช", "Refresh");
        _closeBtn.Text = I18n.L("ซ่อนหน้าต่างนี้ (Stealth)", "Hide this window (Stealth)");
    }

    void SetQr(string text)
    {
        try
        {
            if (_qrImage != null) { _qr.Image = null; _qrImage.Dispose(); _qrImage = null; }
            if (string.IsNullOrWhiteSpace(text)) return;
            using var gen = new QRCodeGenerator();
            using var data = gen.CreateQrCode(text, QRCodeGenerator.ECCLevel.M);
            using var png = new PngByteQRCode(data);
            byte[] bytes = png.GetGraphic(7);
            using var ms = new MemoryStream(bytes);
            using var tmp = Image.FromStream(ms);
            _qrImage = new Bitmap(tmp);
            _qr.Image = _qrImage;
        }
        catch (Exception e) { Program.Log("remote qr: " + e.Message); }
    }

    void RefreshState()
    {
        _loading = true;
        _enabled.Checked = Program.RemoteEnabled;
        _hide.Checked = Program.RemoteHidePcPanel;
        _hide.Enabled = Program.RemoteEnabled;
        _loading = false;

        bool live = Program.RemoteEnabled && RemoteServer.Running;
        var urls = live ? RemoteServer.LocalUrls() : new List<string>();
        _links.Text = urls.Count > 0 ? string.Join(Environment.NewLine, urls) : (Program.RemoteEnabled ? I18n.L("(เริ่ม listener ไม่สำเร็จ)", "(listener failed to start)") : I18n.L("(ยังไม่ได้เปิด)", "(remote disabled)"));
        SetQr(urls.Count > 0 ? urls[0] : null);
        _status.Text = live
            ? I18n.L("กำลังฟังพอร์ต ", "Listening on port ") + RemoteServer.Port
            : (Program.RemoteEnabled ? I18n.L("เปิด remote แล้วแต่ listener ไม่ทำงาน", "Remote enabled but listener failed") : I18n.L("Remote ปิดอยู่ — ติ๊กเปิดเพื่อเริ่ม", "Remote disabled — tick Enable to start"));
        _status.ForeColor = live
            ? Color.FromArgb(63, 185, 80)
            : (Program.RemoteEnabled ? Color.FromArgb(248, 81, 73) : Color.FromArgb(150, 160, 180));
        Invalidate();
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        if (!Program.Exiting)
        {
            e.Cancel = true;
            Hide();
        }
        base.OnFormClosing(e);
    }
}

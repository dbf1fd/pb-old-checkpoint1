using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;

namespace PBStealth;

/// <summary>
/// Themed settings window (Insert / F8 / tray). Dark UI, animated nav rail,
/// sliding toggles, fade-in. Activation moved to the startup LicenseForm; the
/// TOOLS page only shows license status read-only.
/// </summary>
public sealed class SettingsForm : Form
{
    // ---- theme ----
    static readonly Color Bg = Color.FromArgb(16, 19, 26);
    static readonly Color Card = Color.FromArgb(24, 28, 38);
    static readonly Color Accent = Color.FromArgb(37, 99, 235);
    static readonly Color AccentHot = Color.FromArgb(59, 118, 255);
    static readonly Color TextDim = Color.FromArgb(150, 160, 180);

    // ---- ESP ----
    ToggleSwitch _esp, _box, _hp, _name, _dist, _showTeam, _overlay, _crosshair, _statusText, _fovCircle, _visOnly, _holdAim, _hideLock;
    ColorSwatch _enemyColor, _teamColor;

    // ---- AIM ----
    Slider _smooth, _fov, _predict, _track;
    ComboBox _fovMode;
    ComboBox _bone;
    BodyMap _bodyMap;
    Button _bind;
    ToggleSwitch _trigHold;
    Button _trigBind;
    ToggleSwitch _swapOn;
    Button _swapBind;
    ComboBox _swapGun;
    bool _capturing;
    bool _capturingTrigger;
    bool _capturingSwap;
    /* the click that ends a mouse-button capture fires the bind button's own
       Click (mouse-up lands on it), which would re-enter capture mode */
    bool _justCapturedMouse;

    // ---- DISPLAY ----
    ComboBox _browserCombo;

    // ---- misc ----
    Label _status, _licStatus, _gmStatus;
    Panel[] _pages;
    NavRail _rail;
    Button _topClose;
    System.Windows.Forms.Timer _anim;
    float _fade;

    [DllImport("user32.dll")] static extern bool ReleaseCapture();
    [DllImport("user32.dll")] static extern IntPtr SendMessage(IntPtr hWnd, int msg, IntPtr wParam, IntPtr lParam);

    const int WS_EX_TOOLWINDOW = 0x00000080;

    protected override CreateParams CreateParams
    {
        get
        {
            var cp = base.CreateParams;
            cp.ExStyle |= WS_EX_TOOLWINDOW;
            return cp;
        }
    }

    void DragWindow()
    {
        try { ReleaseCapture(); SendMessage(Handle, 0xA1, (IntPtr)0x2, IntPtr.Zero); } catch { }
    }

    [System.Runtime.InteropServices.DllImport("user32.dll")]
    static extern bool SetWindowPos(IntPtr hWnd, IntPtr hWndInsertAfter, int X, int Y, int cx, int cy, uint uFlags);
    [System.Runtime.InteropServices.DllImport("user32.dll")]
    static extern bool SetForegroundWindow(IntPtr hWnd);

    void ForcePopTopMost()
    {
        try
        {
            TopMost = true;
            SetWindowPos(Handle, new IntPtr(-1), 0, 0, 0, 0, 0x0001 | 0x0002 | 0x0040);
            BringToFront();
            Activate();
            SetForegroundWindow(Handle);
        }
        catch { }
    }

    protected override void OnVisibleChanged(EventArgs e)
    {
        base.OnVisibleChanged(e);
        if (Visible && IsHandleCreated) ForcePopTopMost();
    }

    public SettingsForm()
    {
        CaptureGuard.Attach(this);
        Text = I18n.BrandVersion;
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        ShowInTaskbar = false;
        ClientSize = new Size(640, 620);
        MaximizeBox = false;
        MinimizeBox = false;
        BackColor = Bg;
        Font = new Font("Segoe UI", 9f);
        DoubleBuffered = true;
        Opacity = 0;

        _rail = new NavRail(new[] { "ESP", "AIM", "DISPLAY", "TOOLS" });
        _rail.Left = 0; _rail.Top = 0; _rail.Height = ClientSize.Height;
        _rail.Navigate += SelectPage;
        _rail.LangToggle += ToggleLang;
        _rail.MouseDown += (_, e) => { if (e.Button == MouseButtons.Left && e.Y < 92) DragWindow(); };
        _rail.ExitGameClick += () =>
        {
            var r = MessageBox.Show(
                I18n.L("ปิดเบราว์เซอร์เกมและออกจากโปรแกรมทันที?", "Close the game browser and exit the app?"),
                I18n.Brand, MessageBoxButtons.YesNo, MessageBoxIcon.Question);
            if (r == DialogResult.Yes) Program.ExitAndCloseGame();
        };
        Controls.Add(_rail);

        BuildEspPage();
        BuildAimPage();
        BuildDisplayPage();
        BuildTurboPage();
        BuildSwapPage();
        BuildToolsPage();
        BuildGmPage();

        _pages = new Panel[] { _rail.Pages[0], _rail.Pages[1], _rail.Pages[2], _rail.Pages[3], _rail.Pages[5], _rail.Pages[4], _rail.Pages[6] };
        foreach (var p in _pages)
        {
            Controls.Add(p);
            p.MouseDown += (_, e) => { if (e.Button == MouseButtons.Left) DragWindow(); };
        }
        _topClose = new Button
        {
            Text = "✕", Left = ClientSize.Width - 40, Top = 6, Width = 30, Height = 26,
            FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(40, 46, 60), ForeColor = Color.White,
            Font = new Font("Segoe UI Symbol", 10f), Cursor = Cursors.Hand
        };
        _topClose.FlatAppearance.BorderSize = 0;
        _topClose.Click += (_, _) => Hide();
        Controls.Add(_topClose);
        _topClose.BringToFront();
        SelectPage(0);
        Paint += (_, pe) =>
        {
            using var pen = new Pen(Color.FromArgb(60, 70, 90), 1f);
            pe.Graphics.DrawRectangle(pen, 0, 0, ClientSize.Width - 1, ClientSize.Height - 1);
        };

        // window fade-in, keep max 0.99 so the form stays layered for clean capture exclusion
        _anim = new System.Windows.Forms.Timer { Interval = 16 };
        _anim.Tick += (_, _) =>
        {
            if (_fade < 0.99f) { _fade = Math.Min(0.99f, _fade + 0.06f); Opacity = _fade; }
        };
        _anim.Start();

        var statusTimer = new System.Windows.Forms.Timer { Interval = 500 };
        statusTimer.Tick += (_, _) =>
        {
            _status.Text = Program.Status;
            if (_gmStatus != null) _gmStatus.Text = GmModule.LastStatus;
        };
        statusTimer.Start();

        KeyPreview = true;
        KeyDown += (_, e) => CaptureKey(e.KeyValue);
        /* WinForms events do NOT bubble: with the cursor over the bind button the
           form never sees MouseDown/MouseUp, so form-level capture missed every
           click. Bind on mouse-UP through the global mouse hook instead — it
           fires wherever the click lands, over child controls or elsewhere. */
        _captureTimer = new System.Windows.Forms.Timer { Interval = 30 };
        _captureTimer.Tick += (_, _) =>
        {
            if (!_capturing) { _captureTimer.Stop(); return; }
            for (int i = 0; i < _captureVks.Length; i++)
            {
                bool down = MouseWatch.IsDown(i);
                if (down) { _wasDown[i] = true; continue; }
                if (_wasDown[i])          /* pressed then released -> that's the bind */
                {
                    _wasDown[i] = false;
                    CaptureKey(_captureVks[i]);
                    return;
                }
            }
        };
    }

    static readonly int[] _captureVks = { 0x01, 0x02, 0x04, 0x05, 0x06 };
    readonly bool[] _wasDown = new bool[5];
    System.Windows.Forms.Timer _captureTimer;

    void SelectPage(int i)
    {
        _rail.SelectIndex(i);
        // slide-in effect: each page shifts from a slight offset
        var p = _pages[i];
        p.BringToFront();
        _topClose?.BringToFront();
        p.Left = 148 + 18;
        p.Visible = true;
        for (int j = 0; j < _pages.Length; j++) if (j != i) _pages[j].Visible = false;
        var t = new System.Windows.Forms.Timer { Interval = 12 };
        int step = 0;
        t.Tick += (_, _) =>
        {
            step++;
            p.Left = 148 + Math.Max(0, 18 - step * 3);
            if (p.Left <= 148) { p.Left = 148; t.Stop(); t.Dispose(); }
        };
        t.Start();
    }

    // ================= pages =================

    void BuildEspPage()
    {
        var page = _rail.Pages[0];

        Section(page, I18n.L("องค์ประกอบบนจอ", "OVERLAY ELEMENTS"), 14, 16);
        _esp = Toggle(I18n.L("เปิด ESP", "Enable ESP"), 14, 44, BuiltinEsp.EspOn, v => BuiltinEsp.EspOn = v, page);
        _box = Toggle(I18n.L("กรอบตัวละคร", "Box"), 14, 78, BuiltinEsp.ShowBox, v => BuiltinEsp.ShowBox = v, page);
        _hp = Toggle(I18n.L("หลอดเลือด (HP bar)", "HP bar"), 14, 112, BuiltinEsp.ShowHp, v => BuiltinEsp.ShowHp = v, page);
        _name = Toggle(I18n.L("ชื่อ", "Name"), 14, 146, BuiltinEsp.ShowName, v => BuiltinEsp.ShowName = v, page);
        _dist = Toggle(I18n.L("ระยะห่าง", "Distance"), 14, 180, BuiltinEsp.ShowDist, v => BuiltinEsp.ShowDist = v, page);
        _showTeam = Toggle(I18n.L("แสดงเพื่อนในทีม", "Show teammates"), 14, 214, BuiltinEsp.ShowTeam, v => BuiltinEsp.ShowTeam = v, page);
        Toggle(I18n.L("โครงกระดูก (Skeleton)", "Skeleton"), 14, 248, BuiltinEsp.ShowSkeleton, v => BuiltinEsp.ShowSkeleton = v, page);
        Toggle(I18n.L("ชื่อปืนที่ศัตรูถือ", "Held weapon label"), 14, 282, BuiltinEsp.ShowWeapon, v => BuiltinEsp.ShowWeapon = v, page);

        Section(page, I18n.L("สี", "COLOURS"), 14, 322);
        _enemyColor = Swatch(I18n.L("สีศัตรู", "Enemy colour"), 14, 352, BuiltinEsp.EnemyColor, c => BuiltinEsp.EnemyColor = c, page);
        _teamColor = Swatch(I18n.L("สีเพื่อน", "Team colour"), 14, 392, BuiltinEsp.TeamColor, c => BuiltinEsp.TeamColor = c, page);
    }

    void ToggleLang()
    {
        I18n.Lang = I18n.IsEn ? "th" : "en";
        Program.SaveConfig();
        Program.RefreshTrayLanguage();
        Program.Log("ui: language -> " + I18n.Lang);
        Program.RestartSettingsWindow();
    }

    void BuildAimPage()
    {
        var page = _rail.Pages[1];

        _aimToggle(page);
        Section(page, I18n.L("ความนุ่ม / FOV", "SMOOTH / FOV"), 14, 78);
        _smooth = new Slider(I18n.L("ความไว/นุ่ม (ช้า→เร็ว)", "Smooth (Slow→Fast)"), 1, 100, (int)Math.Clamp(BuiltinEsp.AimSmooth, 1, 100), 14, 106, 270,
            v => BuiltinEsp.AimSmooth = v, v => v.ToString(), page);

        _fovMode = new ComboBox
        {
            Left = 14, Top = 158, Width = 110,
            DropDownStyle = ComboBoxStyle.DropDownList,
            FlatStyle = FlatStyle.Flat,
            BackColor = Card, ForeColor = Color.White
        };
        _fovMode.Items.AddRange(new object[] { I18n.L("องศา", "Degrees"), I18n.L("พิกเซล", "Pixels") });
        _fovMode.SelectedIndex = BuiltinEsp.AimFovMode == "px" ? 1 : 0;
        _fovMode.SelectedIndexChanged += (_, _) =>
        {
            BuiltinEsp.AimFovMode = _fovMode.SelectedIndex == 1 ? "px" : "deg";
            UpdateFovUi();
        };
        page.Controls.Add(_fovMode);
        _fov = new Slider("FOV", 1, 1400, 1, 14, 196, 270,
            v =>
            {
                if (BuiltinEsp.AimFovMode == "deg") BuiltinEsp.AimFovDeg = v;
                else BuiltinEsp.AimFovPx = v;
            }, v => BuiltinEsp.AimFovMode == "deg" ? v + "°" : v + "px", page);
        UpdateFovUi();

        Section(page, I18n.L("เป้าหมาย", "TARGETING"), 14, 252);
        var boneLbl = Lbl(I18n.L("จุดล็อค", "Bone"), 14, 284);
        _bone = new ComboBox
        {
            Left = 70, Top = 280, Width = 150,
            DropDownStyle = ComboBoxStyle.DropDownList,
            FlatStyle = FlatStyle.Flat,
            BackColor = Card, ForeColor = Color.White
        };
        _bone.Items.AddRange(new object[] { "auto", "head", "neck", "chest", "pelvis", "upperarm", "forearm", "hand", "thigh", "shin", "foot" });
        _bone.SelectedItem = _bone.Items.Contains(BuiltinEsp.AimBone) ? BuiltinEsp.AimBone : "head";
        _bone.SelectedIndexChanged += (_, _) => BuiltinEsp.AimBone = (string)_bone.SelectedItem;
        page.Controls.AddRange(new Control[] { boneLbl, _bone });

        _fovCircle = Toggle(I18n.L("วาดวง FOV", "Draw FOV circle"), 14, 316, BuiltinEsp.AimDrawFov, v => BuiltinEsp.AimDrawFov = v, page, 270);
        _visOnly = Toggle(I18n.L("เฉพาะที่มองเห็น (ไม่ล็อคทะลุกำแพง)", "Visible only (no wall lock)"), 14, 350, BuiltinEsp.AimVisibleOnly, v => BuiltinEsp.AimVisibleOnly = v, page, 270);
        _hideLock = Toggle(I18n.L("ซ่อนเป้าที่กำลังล็อค (ชื่อ + จุดล็อค)", "Hide lock indicator (label + dot)"), 14, 384, BuiltinEsp.AimHideLockIndicator, v => BuiltinEsp.AimHideLockIndicator = v, page, 270);

        _predict = new Slider(I18n.L("นำเป้า", "Lead"), 0, 250, (int)Math.Clamp(BuiltinEsp.AimPredictMs, 0, 250), 14, 422, 270,
            v => BuiltinEsp.AimPredictMs = v, v => v + "ms", page);
        _track = new Slider(I18n.L("ตามเป้า", "Track"), 0, 150, (int)Math.Clamp(BuiltinEsp.AimTrack * 100f, 0, 150), 14, 466, 270,
            v => BuiltinEsp.AimTrack = v / 100f, v => v + "%", page);

        _holdAim = Toggle(I18n.L("กดค้างเพื่อล็อค", "Hold to aim"), 14, 508, BuiltinEsp.AimHold, v =>
        {
            BuiltinEsp.AimHold = v;
            if (_bind != null) _bind.Enabled = v;
            CancelCapture();
        }, page, 130);
        _bind = new Button
        {
            Left = 150, Top = 504, Width = 134, Height = 28,
            Text = I18n.L("ปุ่ม: ", "Key: ") + Program.KeyLabel(BuiltinEsp.AimHoldKey),
            Enabled = BuiltinEsp.AimHold,
            FlatStyle = FlatStyle.Flat,
            BackColor = Card, ForeColor = Color.White,
        };
        _bind.FlatAppearance.BorderSize = 1;
        _bind.FlatAppearance.BorderColor = Color.FromArgb(60, 70, 90);
        _bind.Click += (_, _) => StartCapture();
        page.Controls.Add(_bind);

        // right column: excluded body parts on a clickable mannequin
        Section(page, I18n.L("ห้ามล็อคส่วนนี้", "NEVER LOCK"), 310, 78);
        _bodyMap = new BodyMap { Left = 308, Top = 104, Width = 178, Height = 436 };
        _bodyMap.SetBlocked(BuiltinEsp.AimBlock);
        _bodyMap.Changed += () => BuiltinEsp.AimBlock = _bodyMap.Csv;
        page.Controls.Add(_bodyMap);
    }

    void _aimToggle(Control page)
    {
        var aim = new ToggleSwitch { Left = 14, Top = 40, Width = 270, Height = 30, Text = I18n.L("เปิดเอมอัสซิสต์", "Enable aim assist"), On = BuiltinEsp.AimOn };
        aim.Changed += v => { BuiltinEsp.AimOn = v; Program.SaveConfig(); };
        page.Controls.Add(aim);
    }

    void BuildDisplayPage()
    {
        var page = _rail.Pages[2];
        page.AutoScroll = true;

        Section(page, I18n.L("การแสดงผล", "OVERLAY"), 14, 16);
        _overlay = Toggle(I18n.L("วาดโอเวอร์เลย์", "Draw overlay"), 14, 44, Program.OverlayVisible, v => Program.SetOverlayVisible(v), page);
        _crosshair = Toggle(I18n.L("วาดกากบาท", "Draw crosshair"), 14, 78, BuiltinEsp.DrawCrosshair, v => BuiltinEsp.DrawCrosshair = v, page);
        _statusText = Toggle(I18n.L("ข้อความสถานะ (ซ้ายบนของเกม)", "Status text (top-left of game)"), 14, 112, BuiltinEsp.ShowStatus, v => BuiltinEsp.ShowStatus = v, page);

        Section(page, I18n.L("เบราว์เซอร์", "BROWSER"), 14, 152);
        var browserLabel = Lbl(I18n.L("เล่นผ่าน", "Play through"), 14, 188);
        _browserCombo = new ComboBox
        {
            Left = 110, Top = 184, Width = 280,
            DropDownStyle = ComboBoxStyle.DropDownList,
            FlatStyle = FlatStyle.Flat,
            BackColor = Card, ForeColor = Color.White
        };
        FillBrowsers(BrowserLocator.FindAll());
        _browserCombo.SelectedIndexChanged += (_, _) =>
        {
            var browsers = BrowserLocator.FindAll();
            Program.BrowserPath = _browserCombo.SelectedIndex <= 0 ? "" : browsers[_browserCombo.SelectedIndex - 1].Path;
        };
        var rescan = Btn(I18n.L("สแกนใหม่", "Rescan"), 398, 182, 70);
        rescan.Click += (_, _) =>
        {
            FillBrowsers(BrowserLocator.FindAll());
            Program.BrowserPath = "";
        };
        page.Controls.AddRange(new Control[] { browserLabel, _browserCombo, rescan });

        Section(page, I18n.L("สถานะระบบ", "DIAGNOSTICS"), 14, 226);
        _status = Lbl("", 14, 256);
        _status.ForeColor = AccentHot;
        var hint = Lbl(
            I18n.L(
                "Insert / F8  หน้าต่างตั้งค่า\nF7  โอเวอร์เลย์ เปิด/ปิด\nF9  เอม เปิด/ปิด\nF10  ซ่อนหมด (panic)\nEnd  ออกโปรแกรม",
                "Insert / F8  settings window\nF7  overlay on/off\nF9  aim on/off\nF10  panic hide\nEnd  quit"), 14, 292);
        hint.ForeColor = TextDim;
        page.Controls.Add(hint);

        Section(page, I18n.L("ปลอมเป็นมือถือ", "MOBILE BYPASS"), 14, 392);
        Toggle(I18n.L("เปิด Bypass Mobile (สลับแล้วเกมโหลดหน้าใหม่เอง)", "Enable mobile bypass (auto reloads game page)"), 14, 420, Program.MobileBypass, v =>
        {
            Program.SetMobileBypass(v);
        }, page);
        var mNote = Lbl(I18n.L(
            "spoof device=2 + ซ่อนสัญญาณเมาส์/คีย์บอร์ดจาก detector; สลับแล้วเกมจะโหลดหน้าใหม่ให้อัตโนมัติ ไม่ต้องปิดโปรแกรม",
            "Spoofs device=2 and hides mouse/keyboard from the physical-input detector; toggling reloads the game page automatically — no app restart."),
            14, 456);
        mNote.ForeColor = TextDim;
        mNote.Width = 470; mNote.Height = 44;
        page.Controls.Add(mNote);

        Section(page, "FPS", 14, 512);
        Toggle(I18n.L("แสดง FPS มุมซ้ายล่าง", "Show FPS at bottom left"),
            14, 540, Program.ShowFps, v =>
            {
                Program.SetShowFps(v);
            }, page);
    }

    /// <summary>TURBO page — fast reload/swap switches + the mobile bypass.</summary>
    void BuildTurboPage()
    {
        var page = _rail.Pages[3];

        Section(page, "TURBO — " + I18n.L("เร่งรีโหลด/สลับอาวุธ", "fast reload / swap"), 14, 16);
        var relOn = new ToggleSwitch
        {
            Left = 14, Top = 44, Width = 470, Height = 28,
            Text = I18n.L("เปิดรีโหลดกระสุนเร็ว", "Fast ammo reload"),
            On = BuiltinEsp.ItemReloadOn
        };
        relOn.Changed += v => { BuiltinEsp.ItemReloadOn = v; Program.SaveConfig(); };
        page.Controls.Add(relOn);
        var rel = new Slider(I18n.L("ระดับรีโหลด", "Reload level"), 0, 90,
            (int)Math.Round(BuiltinEsp.ItemReload * 100f), 14, 76, 470,
            v => { BuiltinEsp.ItemReload = v / 100f; Program.SaveConfig(); }, v => v + "%", page);

        var swOn = new ToggleSwitch
        {
            Left = 14, Top = 126, Width = 470, Height = 28,
            Text = I18n.L("เปิดสลับอาวุธเร็ว", "Fast weapon swap"),
            On = BuiltinEsp.ItemSwapOn
        };
        swOn.Changed += v => { BuiltinEsp.ItemSwapOn = v; Program.SaveConfig(); };
        page.Controls.Add(swOn);
        var swp = new Slider(I18n.L("ระดับสลับอาวุธ", "Swap level"), 0, 90,
            (int)Math.Round(BuiltinEsp.ItemSwap * 100f), 14, 158, 470,
            v => { BuiltinEsp.ItemSwap = v / 100f; Program.SaveConfig(); }, v => v + "%", page);

        Section(page, I18n.L("แรงดีด / กระสุนตรง", "RECOIL / SPREAD"), 14, 212);
        var recOn = new ToggleSwitch
        {
            Left = 14, Top = 240, Width = 470, Height = 28,
            Text = I18n.L("เปิดลดแรงดีด (No Recoil)", "No recoil"),
            On = BuiltinEsp.NoRecoilOn
        };
        recOn.Changed += v => { BuiltinEsp.NoRecoilOn = v; Program.SaveConfig(); };
        page.Controls.Add(recOn);
        var recLvl = new Slider(I18n.L("ระดับลดแรงดีด", "Recoil level"), 0, 100,
            (int)Math.Round(BuiltinEsp.NoRecoilLevel * 100f), 14, 272, 470,
            v => { BuiltinEsp.NoRecoilLevel = v / 100f; Program.SaveConfig(); }, v => v + "%", page);

        var sprOn = new ToggleSwitch
        {
            Left = 14, Top = 322, Width = 470, Height = 28,
            Text = I18n.L("เปิดกระสุนตรง (No Spread)", "No spread"),
            On = BuiltinEsp.NoSpreadOn
        };
        sprOn.Changed += v => { BuiltinEsp.NoSpreadOn = v; Program.SaveConfig(); };
        page.Controls.Add(sprOn);
        var sprLvl = new Slider(I18n.L("ระดับลดการกระจาย", "Spread level"), 0, 100,
            (int)Math.Round(BuiltinEsp.NoSpreadLevel * 100f), 14, 354, 470,
            v => { BuiltinEsp.NoSpreadLevel = v / 100f; Program.SaveConfig(); }, v => v + "%", page);

        var assistNote = Lbl(I18n.L(
            "แก้เฉพาะ state ของอาวุธ/ผู้เล่นในหน้าเกม — ไม่แตะ prototype, ค่าคงที่, native หรือไฟล์เกม; ค่า recoil ที่ guard อ่านยังเป็นค่าปกติ",
            "Instance-state hooks only — prototype, constants, natives and game files untouched; the guard recoil feed stays natural."),
            14, 404);
        assistNote.ForeColor = TextDim;
        assistNote.Width = 470; assistNote.Height = 60;
        page.Controls.Add(assistNote);

        Section(page, "TRIGGERBOT", 14, 472);
        var trigOn = new ToggleSwitch
        {
            Left = 14, Top = 500, Width = 470, Height = 28,
            Text = I18n.L("ยิงอัตโนมัติเมื่อเล็งตรงเป้า", "Auto-fire when crosshair on target"),
            On = BuiltinEsp.TriggerOn
        };
        trigOn.Changed += v => { BuiltinEsp.TriggerOn = v; Program.SaveConfig(); };
        page.Controls.Add(trigOn);
        _trigHold = new ToggleSwitch
        {
            Left = 14, Top = 536, Width = 130, Height = 28,
            Text = I18n.L("กดค้างเพื่อยิง", "Hold to fire"),
            On = BuiltinEsp.TriggerHold
        };
        _trigHold.Changed += v =>
        {
            BuiltinEsp.TriggerHold = v;
            if (_trigBind != null) _trigBind.Enabled = v;
            CancelCapture();
            Program.SaveConfig();
        };
        page.Controls.Add(_trigHold);
        _trigBind = new Button
        {
            Left = 150, Top = 532, Width = 134, Height = 28,
            Text = I18n.L("ปุ่ม: ", "Key: ") + Program.KeyLabel(BuiltinEsp.TriggerHoldKey),
            Enabled = BuiltinEsp.TriggerHold,
            FlatStyle = FlatStyle.Flat,
            BackColor = Card, ForeColor = Color.White,
        };
        _trigBind.FlatAppearance.BorderSize = 1;
        _trigBind.FlatAppearance.BorderColor = Color.FromArgb(60, 70, 90);
        _trigBind.Click += (_, _) => StartCapture(true);
        page.Controls.Add(_trigBind);
    }

    void BuildSwapPage()
    {
        var page = _rail.Pages[5];

        Section(page, I18n.L("สับอาวุธเร็ว (แบบ APK)", "QUICK KNIFE SWAP (APK-style)"), 14, 16);
        _swapOn = new ToggleSwitch
        {
            Left = 14, Top = 44, Width = 470, Height = 28,
            Text = I18n.L("เปิดสับอาวุธเร็ว (กดปุ่มค้าง)", "Enable quick knife swap (hold key)"),
            On = BuiltinEsp.KnifeSwapOn
        };
        _swapOn.Changed += v =>
        {
            BuiltinEsp.KnifeSwapOn = v;
            if (_swapBind != null) _swapBind.Enabled = v;
            Program.SaveConfig();
        };
        page.Controls.Add(_swapOn);

        _swapBind = new Button
        {
            Left = 14, Top = 86, Width = 180, Height = 30,
            Text = I18n.L("ปุ่ม: ", "Key: ") + Program.KeyLabel(BuiltinEsp.KnifeSwapKey),
            Enabled = BuiltinEsp.KnifeSwapOn,
            FlatStyle = FlatStyle.Flat,
            BackColor = Card, ForeColor = Color.White,
        };
        _swapBind.FlatAppearance.BorderSize = 1;
        _swapBind.FlatAppearance.BorderColor = Color.FromArgb(60, 70, 90);
        _swapBind.Click += (_, _) => StartCapture(swap: true);
        page.Controls.Add(_swapBind);

        var gunLbl = Lbl(I18n.L("ปืนที่สับ", "Gun"), 214, 91);
        _swapGun = new ComboBox
        {
            Left = 268, Top = 86, Width = 180,
            DropDownStyle = ComboBoxStyle.DropDownList,
            FlatStyle = FlatStyle.Flat,
            BackColor = Card, ForeColor = Color.White
        };
        _swapGun.Items.AddRange(new object[] { I18n.L("ปืนหลัก → มีด", "Primary → knife"), I18n.L("ปืนรอง → มีด", "Secondary → knife") });
        _swapGun.SelectedIndex = BuiltinEsp.KnifeSwapGun == "secondary" ? 1 : 0;
        _swapGun.SelectedIndexChanged += (_, _) =>
        {
            BuiltinEsp.KnifeSwapGun = _swapGun.SelectedIndex == 1 ? "secondary" : "primary";
            Program.SaveConfig();
        };
        page.Controls.AddRange(new Control[] { gunLbl, _swapGun });

        new Slider(I18n.L("ดีเลย์ระหว่างรอบ", "Cycle delay"), 0, 2000, BuiltinEsp.KnifeSwapDelayMs, 14, 136, 470,
            v => { BuiltinEsp.KnifeSwapDelayMs = v; Program.SaveConfig(); }, v => v + " ms", page);

        var note = Lbl(I18n.L(
            "กดปุ่มที่ตั้งค้างไว้: ยิง 1 นัด → สับมีด 3 → ปืน 1 หรือ 2 → รอดีเลย์ → ยิงซ้ำ จนกว่าจะปล่อยปุ่ม" + System.Environment.NewLine +
            "ถ้าเกมยังสับปืนไม่ทันหรือยิงไม่ออก ให้เพิ่มดีเลย์ (เริ่มราว 500 ms; TURBO ช่วยให้สับเร็วขึ้น)" + System.Environment.NewLine +
            "ทำงานเฉพาะขณะเปิดหน้าต่างเกมอยู่ด้านหน้าเท่านั้น",
            "Hold the bound key: fires 1 shot, sends 3 (knife) then 1 or 2 (gun), waits the delay and repeats." + System.Environment.NewLine +
            "If the gun swap or shot does not register, raise the delay (start near 500 ms; TURBO speeds up swapping)." + System.Environment.NewLine +
            "Runs only while the game window is in the foreground."),
            14, 200);
        note.ForeColor = TextDim;
        note.Width = 470; note.Height = 84;
        page.Controls.Add(note);
    }

    void BuildToolsPage()
    {
        var page = _rail.Pages[4];

        Section(page, I18n.L("ล้างข้อมูล", "CLEANUP"), 14, 16);
        var cAll = Btn(I18n.L("ล้างข้อมูลคลิกเดียว (แคช + ลายนิ้ว + โปรไฟล์)", "1-Click Clean (cache + fingerprint + profile)"), 14, 44, 420, 36);
        var cleanVal = Lbl(
            I18n.L(
                "ปิดเบราว์เซอร์เกม ล้างแคช ล้างลายนิ้วอุปกรณ์/MAC ที่ปลอมไว้ แล้วรีเซ็ตโปรไฟล์ให้เป็นตัวตนใหม่",
                "Closes the game browser, clears cache, clears the spoofed device/MAC fingerprint, then resets the profile."),
            14, 88);
        cleanVal.ForeColor = TextDim;
        cleanVal.Width = 430; cleanVal.Height = 48;
        cAll.Click += (_, _) => cleanVal.Text = Program.RunClean("all", true);
        page.Controls.AddRange(new Control[] { cAll, cleanVal });

        Section(page, I18n.L("ไลเซนส์", "LICENSE"), 14, 150);
        _licStatus = Lbl("", 14, 180);
        _licStatus.ForeColor = TextDim;
        // log path label removed for the customer build
        page.Controls.AddRange(new Control[] { _licStatus });

        Section(page, I18n.L("อัปเดต", "UPDATE"), 14, 220);
        var chk = Btn(I18n.L("ตรวจสอบอัปเดต", "Check for updates"), 14, 246, 420, 36);
        var chkVal = Lbl(I18n.L("เวอร์ชันปัจจุบัน v" + Program.Version, "Current version v" + Program.Version), 14, 286);
        chkVal.ForeColor = TextDim;
        chk.Click += (_, _) => UpdateService.CheckManual();
        page.Controls.AddRange(new Control[] { chk, chkVal });

        Section(page, I18n.L("กันถ่ายหน้าจอ", "SCREEN CAPTURE"), 14, 316);
        Toggle(I18n.L("กันถ่ายหน้าจอ (ซ่อน overlay/หน้าต่างจาก capture)", "Block screen capture (hide overlay/windows from capture)"), 14, 344, Program.CaptureGuardEnabled, v =>
        {
            Program.SetCaptureGuard(v);
        }, page);
        var capNote = Lbl(I18n.L(
            "ใช้ WDA_EXCLUDEFROMCAPTURE ซ่อนทุกหน้าต่าง RuntimeBroker จาก OBS/PrintWindow/สกรีนช็อต (Win10 2004+); กล้องมือถือ/การ์ดจับภาพยังถ่ายได้",
            "Uses WDA_EXCLUDEFROMCAPTURE to hide every RuntimeBroker window from OBS/PrintWindow/screenshots (Win10 2004+); phone cameras and capture cards still work."),
            14, 378);
        capNote.ForeColor = TextDim;
        capNote.Width = 470; capNote.Height = 38;
        page.Controls.Add(capNote);

        Section(page, I18n.L("ตั้งค่าผ่านมือถือ", "REMOTE SETTINGS"), 14, 424);
        Toggle(I18n.L("เปิดปรับค่าผ่านมือถือ (ซ่อน panel + tray บน PC)", "Enable remote settings (hide PC panel + tray icon)"), 14, 452, Program.RemoteEnabled, v =>
        {
            Program.SetRemoteEnabled(v);
            if (v)
            {
                Hide();
                RemoteInfoForm.ShowInfo();
            }
        }, page);
        var remNote = Lbl(I18n.L(
            "เปิดแล้วซ่อน settings panel + tray icon บน PC; สแกน QR/ลิงก์ในมือถือเพื่อปรับทุกค่า/ทุกปุ่ม หรือปิดโปรแกรม และเลือกจากมือถือว่าจะแสดง panel บน PC หรือไม่",
            "Hides the PC settings panel + tray icon; scan the QR/link on the phone to adjust every value/key or exit the app, and choose on the phone whether to show the PC panel again."),
            14, 488);
        remNote.ForeColor = TextDim;
        remNote.Width = 470; remNote.Height = 62;
        page.Controls.Add(remNote);
    }

    void BuildGmPage()
    {
        var page = _rail.Pages[6];
        var catalog = GmModule.LoadCatalog();

        // --- Section 1: Rank Spoof ---
        Section(page, I18n.L("เสกยศ (RANK SPOOF · CLIENT-SIDE)", "RANK SPOOF (CLIENT-SIDE)"), 14, 14);
        var tgRank = Toggle(I18n.L("เปิดเสกยศ", "Enable Rank Spoof"), 14, 42, GmModule.RankSpoofOn, v =>
        {
            GmModule.RankSpoofOn = v;
            if (v) GmModule.ApplyNow(Program.PageEval);
        }, page);

        var cbRank = new ComboBox
        {
            Left = 14, Top = 74, Width = 220, DropDownStyle = ComboBoxStyle.DropDownList,
            BackColor = Card, ForeColor = Color.White, FlatStyle = FlatStyle.Flat
        };
        var rankPresets = new (int id, string label)[]
        {
            (53, "#53  GM (Game Master)"),
            (51, "#51  จอมพล (Marshal)"),
            (50, "#50  พลเอก (General)"),
            (46, "#46  พลโท (Lt. General)"),
            (45, "#45  พลตรี (Maj. General)"),
            (30, "#30  พันเอก (Colonel)"),
            (20, "#20  ร้อยเอก (Captain)"),
            (10, "#10  จ่าสิบเอก (Sergeant)"),
            (0,  "#0   ทหารใหม่ (Trainee)")
        };
        foreach (var rp in rankPresets) cbRank.Items.Add(rp.label);
        cbRank.SelectedIndex = 0;

        var lblRankId = Lbl("ID:", 242, 78);
        var tbRank = new TextBox
        {
            Left = 266, Top = 74, Width = 58, Height = 24,
            Text = GmModule.RankId.ToString(),
            BackColor = Card, ForeColor = Color.White, BorderStyle = BorderStyle.FixedSingle
        };
        cbRank.SelectedIndexChanged += (_, _) =>
        {
            if (cbRank.SelectedIndex >= 0 && cbRank.SelectedIndex < rankPresets.Length)
            {
                int rid = rankPresets[cbRank.SelectedIndex].id;
                GmModule.RankId = rid;
                tbRank.Text = rid.ToString();
                if (GmModule.RankSpoofOn) GmModule.ApplyNow(Program.PageEval);
            }
        };
        tbRank.TextChanged += (_, _) =>
        {
            if (int.TryParse(tbRank.Text.Trim(), out int r)) GmModule.RankId = Math.Clamp(r, 0, 140);
        };
        var btnApplyRank = Btn(I18n.L("เสกยศทันที", "Apply Rank"), 334, 72, 134, 28);
        btnApplyRank.BackColor = Accent;
        btnApplyRank.Click += (_, _) =>
        {
            if (int.TryParse(tbRank.Text.Trim(), out int r)) GmModule.RankId = Math.Clamp(r, 0, 140);
            GmModule.RankSpoofOn = true;
            tgRank.On = true; tgRank.Invalidate();
            GmModule.ApplyNow(Program.PageEval);
        };

        // --- Section 2: Weapon Spawner ---
        Section(page, I18n.L($"เสกปืน (WEAPON SPAWNER · {catalog.Count:N0} กระบอก)", $"WEAPON SPAWNER ({catalog.Count:N0} ITEMS)"), 14, 114);
        var tgWep = Toggle(I18n.L("ล็อกปืนที่เสกค้างไว้", "Keep Spawned Weapon Active"), 14, 142, GmModule.WeaponSwapOn, v =>
        {
            GmModule.WeaponSwapOn = v;
            if (v && !string.IsNullOrEmpty(GmModule.WeaponId)) GmModule.ApplyNow(Program.PageEval);
        }, page);

        var tbSearch = new TextBox
        {
            Left = 14, Top = 176, Width = 280, Height = 24,
            PlaceholderText = I18n.L("ค้นหาชื่อปืนหรือ ID (เช่น AUG, Kriss, CheyTac, 103015)...", "Search weapon name or ID..."),
            BackColor = Card, ForeColor = Color.White, BorderStyle = BorderStyle.FixedSingle
        };
        var cbCat = new ComboBox
        {
            Left = 302, Top = 176, Width = 166, DropDownStyle = ComboBoxStyle.DropDownList,
            BackColor = Card, ForeColor = Color.White, FlatStyle = FlatStyle.Flat
        };
        cbCat.Items.AddRange(new object[] { "ทั้งหมด (All)", "Rifle", "SMG", "Sniper", "Shotgun", "Pistol", "Melee", "Throwable", "MG", "Equipment", "Launcher" });
        cbCat.SelectedIndex = 0;

        var listWep = new ListBox
        {
            Left = 14, Top = 208, Width = 454, Height = 250,
            BackColor = Card, ForeColor = Color.White, BorderStyle = BorderStyle.FixedSingle,
            IntegralHeight = false, Font = new Font("Segoe UI", 9f)
        };

        var lblCount = Lbl("", 14, 462);
        lblCount.ForeColor = TextDim;
        lblCount.Width = 240;

        Action refreshList = () =>
        {
            string q = (tbSearch.Text ?? "").Trim().ToLowerInvariant();
            string cat = cbCat.SelectedIndex <= 0 ? "" : cbCat.SelectedItem?.ToString() ?? "";
            listWep.BeginUpdate();
            listWep.Items.Clear();
            int shown = 0;
            for (int i = 0; i < catalog.Count; i++)
            {
                var item = catalog[i];
                if (cat.Length > 0 && !string.Equals(item.Category, cat, StringComparison.OrdinalIgnoreCase)) continue;
                if (q.Length > 0 && !item.Name.ToLowerInvariant().Contains(q) && !item.Id.ToString().Contains(q)) continue;
                listWep.Items.Add(item);
                shown++;
                if (shown >= 350) break;
            }
            listWep.EndUpdate();
            lblCount.Text = I18n.L($"แสดง {shown} รายการ (ดับเบิลคลิกเพื่อเสกทันที)", $"Showing {shown} items (double-click to equip)");
        };
        tbSearch.TextChanged += (_, _) => refreshList();
        cbCat.SelectedIndexChanged += (_, _) => refreshList();
        refreshList();

        Action equipSelected = () =>
        {
            if (listWep.SelectedItem is GmModule.CatalogEntry ce)
            {
                GmModule.WeaponId = ce.Id.ToString();
            }
            else if (!string.IsNullOrWhiteSpace(tbSearch.Text))
            {
                GmModule.WeaponId = tbSearch.Text.Trim();
            }
            if (string.IsNullOrWhiteSpace(GmModule.WeaponId))
            {
                GmModule.LastStatus = "กรุณาเลือกปืนจากรายการหรือพิมพ์ ID/ชื่อปืนก่อน";
                return;
            }
            GmModule.WeaponSwapOn = true;
            tgWep.On = true; tgWep.Invalidate();
            GmModule.ApplyNow(Program.PageEval);
        };

        listWep.DoubleClick += (_, _) => equipSelected();

        var btnEquip = Btn(I18n.L("เสกปืน (Skin+ยิงตาย)", "EQUIP (PROXY)"), 14, 486, 152, 34);
        btnEquip.BackColor = Accent;
        btnEquip.Click += (_, _) => equipSelected();

        var btnRestore = Btn(I18n.L("คืนค่าเดิม", "Restore"), 306, 486, 78, 34);
        btnRestore.Click += (_, _) =>
        {
            tgRank.On = false; tgRank.Invalidate();
            tgWep.On = false; tgWep.Invalidate();
            GmModule.RestoreNow(Program.PageEval);
        };

        var btnScan = Btn(I18n.L("สแกน", "Scan"), 390, 486, 78, 34);
        btnScan.Click += (_, _) => { GmModule.LastStatus = GmModule.ScanWeapons(Program.PageEval); };

        _gmStatus = Lbl(GmModule.LastStatus, 14, 528);
        _gmStatus.ForeColor = Color.FromArgb(140, 210, 255);
        _gmStatus.Width = 454; _gmStatus.Height = 46;

        var lblGuide = Lbl(I18n.L("วิธีใช้: เข้าห้องรบ (Match) ให้ตัวละครเกิดก่อน → เลือกปืน/ยศ → กดเสกทันที (เห็นฝั่งเครื่องเรา)",
            "How to use: Join a match & spawn first -> pick weapon/rank -> click EQUIP (client-side)"), 14, 578);
        lblGuide.ForeColor = TextDim;
        lblGuide.Width = 454; lblGuide.Height = 32;

        page.Controls.AddRange(new Control[]
        {
            cbRank, lblRankId, tbRank, btnApplyRank,
            tbSearch, cbCat, listWep, lblCount,
            btnEquip, btnRestore, btnScan, _gmStatus, lblGuide
        });
    }

    void BuildItemsPage()
    {
        var page = _rail.Pages[4];

        Section(page, I18n.L("รีโหลดกระสุน", "AMMO RELOAD"), 14, 16);
        var relOn = new ToggleSwitch
        {
            Left = 14, Top = 44, Width = 470, Height = 30,
            Text = I18n.L("เปิดรีโหลดกระสุนเร็ว", "Fast ammo reload"),
            On = BuiltinEsp.ItemReloadOn
        };
        relOn.Changed += v => { BuiltinEsp.ItemReloadOn = v; Program.SaveConfig(); };
        page.Controls.Add(relOn);
        var rel = new Slider(I18n.L("ระดับรีโหลด", "Reload level"), 0, 90,
            (int)Math.Round(BuiltinEsp.ItemReload * 100f), 14, 78, 470,
            v => { BuiltinEsp.ItemReload = v / 100f; Program.SaveConfig(); }, v => v + "%", page);

        Section(page, I18n.L("สลับอาวุธ", "WEAPON SWAP"), 14, 132);
        var swOn = new ToggleSwitch
        {
            Left = 14, Top = 160, Width = 470, Height = 30,
            Text = I18n.L("เปิดสลับอาวุธเร็ว", "Fast weapon swap"),
            On = BuiltinEsp.ItemSwapOn
        };
        swOn.Changed += v => { BuiltinEsp.ItemSwapOn = v; Program.SaveConfig(); };
        page.Controls.Add(swOn);
        var swp = new Slider(I18n.L("ระดับสลับอาวุธ", "Swap level"), 0, 90,
            (int)Math.Round(BuiltinEsp.ItemSwap * 100f), 14, 194, 470,
            v => { BuiltinEsp.ItemSwap = v / 100f; Program.SaveConfig(); }, v => v + "%", page);

        var note = Lbl(I18n.L(
            "เปิด/ปิดแยกอิสระจากกัน — ระดับ 0% = ความเร็วปกติ และการปิดจะกลับเต็มรูปแบบตอนเกิดใหม่/เปลี่ยนอาวุธ" + System.Environment.NewLine +
            "เปิด/ปิดได้ตลอดเวลาขณะเล่นเกม",
            "Each switch is independent — 0% = normal speed; full revert happens on respawn/weapon change." + System.Environment.NewLine +
            "Can be toggled on or off anytime during play."),
            14, 240);
        note.ForeColor = TextDim;
        note.Width = 470; note.Height = 90;
        page.Controls.Add(note);
    }

    void FillBrowsers(System.Collections.Generic.IList<(string Name, string Path)> browsers)
    {
        _browserCombo.Items.Clear();
        _browserCombo.Items.Add("Auto (scan)");
        foreach (var (name, path) in browsers) _browserCombo.Items.Add(name + " — " + path);
        int current = 0;
        for (int i = 0; i < browsers.Count; i++)
            if (string.Equals(browsers[i].Path, Program.BrowserPath, StringComparison.OrdinalIgnoreCase)) current = i + 1;
        _browserCombo.SelectedIndex = current;
    }

    // ================= builders =================

    static ToggleSwitch Toggle(string text, int x, int y, bool on, Action<bool> apply, Control host, int width = 420)
    {
        var t = new ToggleSwitch { Left = x, Top = y, Width = width, Height = 30, Text = text, On = on };
        t.Changed += v => { apply(v); Program.SaveConfig(); };
        host.Controls.Add(t);
        return t;
    }

    static ColorSwatch Swatch(string text, int x, int y, Color color, Action<Color> apply, Control host)
    {
        var s = new ColorSwatch { Left = x, Top = y, Width = 420, Height = 34, Text = text, Value = color };
        s.Changed += apply;
        host.Controls.Add(s);
        return s;
    }

    static void Section(Control host, string text, int x, int y)
    {
        var l = new Label
        {
            Text = text, Left = x, Top = y, AutoSize = true,
            Font = new Font("Segoe UI Semibold", 8.5f),
            ForeColor = Color.FromArgb(110, 130, 170)
        };
        host.Controls.Add(l);
    }

    static Label Lbl(string text, int x, int y) =>
        new() { Text = text, Left = x, Top = y, AutoSize = true, ForeColor = Color.White };

    static Button Btn(string text, int x, int y, int w = 86, int h = 30)
    {
        var b = new Button
        {
            Text = text, Left = x, Top = y, Width = w, Height = h,
            FlatStyle = FlatStyle.Flat,
            BackColor = Accent, ForeColor = Color.White,
            Font = new Font("Segoe UI Semibold", 9f),
            Cursor = Cursors.Hand
        };
        b.FlatAppearance.BorderSize = 0;
        b.FlatAppearance.MouseOverBackColor = AccentHot;
        return b;
    }

    // ================= aim logic (unchanged) =================

    void UpdateFovUi()
    {
        if (_fov == null) return;
        if (BuiltinEsp.AimFovMode == "deg")
        {
            _fov.Min = 1; _fov.Max = 180;
            _fov.Value = (int)Math.Clamp(BuiltinEsp.AimFovDeg, 1, 180);
        }
        else
        {
            _fov.Min = 1; _fov.Max = 1400;
            _fov.Value = (int)Math.Clamp(BuiltinEsp.AimFovPx, 1, 1400);
        }
    }

    void StartCapture(bool trigger = false, bool swap = false)
    {
        if (trigger && !BuiltinEsp.TriggerHold) return;
        if (swap && !BuiltinEsp.KnifeSwapOn) return;
        if (!trigger && !swap && !BuiltinEsp.AimHold) return;
        if (_justCapturedMouse) { _justCapturedMouse = false; return; }
        _capturing = true;
        _capturingTrigger = trigger;
        _capturingSwap = swap;
        MouseWatch.Start();
        for (int i = 0; i < _wasDown.Length; i++) _wasDown[i] = false;   // ignore presses before capture
        _captureTimer.Start();
        var b = swap ? _swapBind : (trigger ? _trigBind : _bind);
        b.Text = "Press a key...";
        b.Focus();
    }

    void CancelCapture()
    {
        if (!_capturing) return;
        _capturing = false;
        _captureTimer.Stop();
        var b = _capturingSwap ? _swapBind : (_capturingTrigger ? _trigBind : _bind);
        string key = _capturingSwap ? BuiltinEsp.KnifeSwapKey : (_capturingTrigger ? BuiltinEsp.TriggerHoldKey : BuiltinEsp.AimHoldKey);
        if (b != null) b.Text = I18n.L("ปุ่ม: ", "Key: ") + Program.KeyLabel(key);
        _capturingTrigger = false;
        _capturingSwap = false;
    }

    void CaptureKey(int vk)
    {
        if (!_capturing) return;
        string name = Program.KeyNameFromVk(vk);
        _justCapturedMouse = vk >= 0x01 && vk <= 0x06;   /* mouse-up re-fires the button's Click */
        if (_capturingTrigger)
        {
            BuiltinEsp.TriggerHoldKey = name;
            if (_trigBind != null) _trigBind.Text = I18n.L("ปุ่ม: ", "Key: ") + Program.KeyLabel(name);
            Program.SaveConfig();
        }
        else if (_capturingSwap)
        {
            BuiltinEsp.KnifeSwapKey = name;
            if (_swapBind != null) _swapBind.Text = I18n.L("ปุ่ม: ", "Key: ") + Program.KeyLabel(name);
            Program.SaveConfig();
        }
        else
        {
            BuiltinEsp.AimHoldKey = name;
            if (_bind != null) _bind.Text = "Key: " + Program.KeyLabel(name);
        }
        _capturing = false;
        _capturingTrigger = false;
        _capturingSwap = false;
        _captureTimer.Stop();
    }

    // ================= footer =================

    protected override void OnLoad(EventArgs e)
    {
        base.OnLoad(e);
        var save = Btn(I18n.L("บันทึก", "Save"), ClientSize.Width - 260, ClientSize.Height - 40, 100);
        var hide = Btn(I18n.L("ปิด", "Close"), ClientSize.Width - 152, ClientSize.Height - 40, 70);
        hide.BackColor = Color.FromArgb(40, 46, 60);
        hide.FlatAppearance.MouseOverBackColor = Color.FromArgb(55, 62, 80);
        var exit = Btn(I18n.L("ออก", "Exit"), ClientSize.Width - 74, ClientSize.Height - 40, 60);
        exit.BackColor = Color.FromArgb(140, 40, 44);
        exit.FlatAppearance.MouseOverBackColor = Color.FromArgb(180, 50, 55);
        save.Click += (_, _) => { Program.SaveConfig(); Program.Log("settings saved"); };
        hide.Click += (_, _) => Hide();
        exit.Click += (_, _) => Program.RequestExit();
        Controls.AddRange(new Control[] { save, hide, exit });
    }

    protected override void OnShown(EventArgs e)
    {
        base.OnShown(e);
        // no server URL shown — status + hwid only
        _licStatus.Text = Program.LicenseStatus + "\nhwid " + LicenseClient.Hwid()[..16] + "…";
        ForcePopTopMost();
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

/// <summary>Animated left navigation with a sliding accent indicator.</summary>
sealed class NavRail : Control
{
    public Panel[] Pages { get; } = { new(), new(), new(), new(), new(), new(), new() };
    public event Action<int> Navigate;
    public event Action LangToggle;   // 🌐 button at the bottom
    public event Action ExitGameClick; // red exit game + close app button above language

    static readonly Color Bg = Color.FromArgb(16, 19, 26);
    static readonly Color Accent = Color.FromArgb(37, 99, 235);
    static readonly Color TextDim = Color.FromArgb(150, 160, 180);

    const int ItemTop = 92;      // below the logo block — the old 20 made the
    const int ItemStep = 50;     // 7 nav items fit cleanly above ExitY
    const int LangH = 34;
    const int ExitH = 34;

    int _index;
    float _selY;   // animated indicator position
    System.Windows.Forms.Timer _t;
    bool _langHover;
    bool _exitHover;

    static string[] Titles => new[]
    {
        "ESP", "AIM",
        I18n.L("หน้าจอ", "DISPLAY"),
        "TURBO",
        I18n.L("สับอาวุธ", "SWAP"),
        I18n.L("เครื่องมือ", "TOOLS"),
        I18n.L("เสกปืน/ยศ", "GM SPAWN"),
    };

    public NavRail(string[] items)
    {
        Width = 148;
        BackColor = Bg;
        DoubleBuffered = true;
        for (int i = 0; i < Pages.Length; i++)
        {
            Pages[i].Left = 148; Pages[i].Top = 0;
            Pages[i].Size = new Size(640 - 148, 620);
            Pages[i].BackColor = Bg;
        }
        _selY = ItemTop;
        _t = new System.Windows.Forms.Timer { Interval = 16 };
        _t.Tick += (_, _) =>
        {
            float target = ItemTop + _index * ItemStep;
            _selY += (target - _selY) * 0.25f;
            Invalidate();
        };
        _t.Start();
    }

    public void SelectIndex(int i) => _index = i;

    int LangY => Height - LangH - 12;
    int ExitY => LangY - ExitH - 8;

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        var g = e.Graphics;
        g.SmoothingMode = SmoothingMode.AntiAlias;
        g.InterpolationMode = InterpolationMode.HighQualityBicubic;

        // sliding accent bar
        using (var brush = new SolidBrush(Accent))
            g.FillRoundedRect(brush, 0, _selY, 4, 44, 2);

        // embedded brand logo + new brand name (no overlap with nav items now)
        var logo = I18n.Logo;
        if (logo != null) g.DrawImage(logo, 12, 8, 44, 44);
        using (var f = new Font("Segoe UI Semibold", 10.5f))
        using (var w = new SolidBrush(Color.White))
            g.DrawString(I18n.Brand, f, w, 12, 56);
        using (var f = new Font("Segoe UI", 7.5f))
        using (var d = new SolidBrush(TextDim))
            g.DrawString("v" + Program.Version, f, d, 14, 74);

        // items
        var titles = Titles;
        for (int i = 0; i < titles.Length; i++)
        {
            bool sel = i == _index;
            int y = ItemTop + i * ItemStep;
            if (sel)
            {
                using var hi = new SolidBrush(Color.FromArgb(30, Accent));
                g.FillRoundedRect(hi, 8, y, 132, 44, 8);
            }
            using (var f = new Font("Segoe UI Semibold", 10f))
            using (var c = new SolidBrush(sel ? Color.White : TextDim))
                g.DrawString(titles[i], f, c, 24, y + 12);
        }

        // exit game + close app button (right above language switch)
        int ey = ExitY;
        using (var b = new SolidBrush(_exitHover ? Color.FromArgb(180, 50, 55) : Color.FromArgb(140, 40, 44)))
            g.FillRoundedRect(b, 12, ey, 124, ExitH, 8);
        using (var p = new Pen(Color.FromArgb(200, 75, 80)))
            g.DrawRoundedRect(p, 12, ey, 124, ExitH, 8);
        TextRenderer.DrawText(g, I18n.L("ออกเกม + ปิด", "Exit + Close"), new Font("Segoe UI Semibold", 8.5f),
            new Rectangle(12, ey, 124, ExitH), Color.White,
            TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter);

        // language switch (bottom)
        int ly = LangY;
        using (var b = new SolidBrush(_langHover ? Color.FromArgb(70, 50, 60, 84) : Color.FromArgb(40, 46, 60)))
            g.FillRoundedRect(b, 12, ly, 124, LangH, 8);
        using (var p = new Pen(Color.FromArgb(60, 70, 90)))
            g.DrawRoundedRect(p, 12, ly, 124, LangH, 8);
        TextRenderer.DrawText(g, "🌐 " + I18n.SwitchLabel, new Font("Segoe UI Semibold", 9f),
            new Rectangle(12, ly, 124, LangH), Color.White,
            TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter);
    }

    protected override void OnMouseClick(MouseEventArgs e)
    {
        base.OnMouseClick(e);
        // exit game + close app button
        if (e.X >= 12 && e.X <= 136 && e.Y >= ExitY && e.Y <= ExitY + ExitH)
        {
            ExitGameClick?.Invoke();
            return;
        }
        // language button
        if (e.X >= 12 && e.X <= 136 && e.Y >= LangY && e.Y <= LangY + LangH)
        {
            LangToggle?.Invoke();
            Invalidate();
            return;
        }
        var titles = Titles;
        int i = (e.Y - ItemTop) / ItemStep;
        if (i >= 0 && i < titles.Length && e.X < Width)
        {
            _index = i;
            Navigate?.Invoke(i);
            Invalidate();
        }
    }

    protected override void OnMouseMove(MouseEventArgs e)
    {
        base.OnMouseMove(e);
        bool h = e.X >= 12 && e.X <= 136 && e.Y >= LangY && e.Y <= LangY + LangH;
        bool eh = e.X >= 12 && e.X <= 136 && e.Y >= ExitY && e.Y <= ExitY + ExitH;
        if (h != _langHover || eh != _exitHover) { _langHover = h; _exitHover = eh; Invalidate(); }
    }
}

/// <summary>Sliding toggle switch with text label.</summary>
sealed class ToggleSwitch : Control
{
    public bool On { get; set; }
    public event Action<bool> Changed;
    float _pos;      // 0..1 animated thumb
    System.Windows.Forms.Timer _t;
    bool _hover;

    static readonly Color OffCol = Color.FromArgb(55, 62, 80);
    static readonly Color OnCol = Color.FromArgb(37, 99, 235);
    static readonly Color TextDim = Color.FromArgb(150, 160, 180);

    public ToggleSwitch()
    {
        DoubleBuffered = true;
        _pos = On ? 1 : 0;
        _t = new System.Windows.Forms.Timer { Interval = 12 };
        _t.Tick += (_, _) =>
        {
            float target = On ? 1 : 0;
            if (Math.Abs(_pos - target) < 0.02f) { _pos = target; _t.Stop(); }
            else _pos += (target - _pos) * 0.35f;
            Invalidate();
        };
    }

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        var g = e.Graphics;
        g.SmoothingMode = SmoothingMode.AntiAlias;
        if (!_t.Enabled) _pos = On ? 1f : 0f;   // sync before first click

        int th = 18, tw = 38, tx = 0, ty = (Height - th) / 2;
        using (var b = new SolidBrush(Lerp(OffCol, OnCol, _pos)))
            g.FillRoundedRect(b, tx, ty, tw, th, th / 2);

        float thumbX = tx + 3 + _pos * (tw - th - 6);
        using (var b = new SolidBrush(Color.White))
            g.FillEllipse(b, thumbX, ty + 2, th - 4, th - 4);

        TextRenderer.DrawText(g, Text, new Font("Segoe UI", 9.5f),
            new Rectangle(tx + tw + 10, 0, Width - tw - 10, Height),
            On || _hover ? Color.White : TextDim,
            TextFormatFlags.VerticalCenter | TextFormatFlags.Left);
    }

    static Color Lerp(Color a, Color b, float t) => Color.FromArgb(
        a.A + (int)((b.A - a.A) * t),
        a.R + (int)((b.R - a.R) * t),
        a.G + (int)((b.G - a.G) * t),
        a.B + (int)((b.B - a.B) * t));

    protected override void OnMouseEnter(EventArgs e) { base.OnMouseEnter(e); _hover = true; Invalidate(); }
    protected override void OnMouseLeave(EventArgs e) { base.OnMouseLeave(e); _hover = false; Invalidate(); }

    protected override void OnClick(EventArgs e)
    {
        base.OnClick(e);
        On = !On;
        Changed?.Invoke(On);
        _t.Start();
        Invalidate();
    }
}

/// <summary>Colour swatch row that opens a ColorDialog.</summary>
sealed class ColorSwatch : Control
{
    public Color Value { get; set; }
    public event Action<Color> Changed;
    bool _hover;

    public ColorSwatch() { DoubleBuffered = true; }

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        var g = e.Graphics;
        g.SmoothingMode = SmoothingMode.AntiAlias;
        int size = 22, y = (Height - size) / 2;
        using (var b = new SolidBrush(Value))
            g.FillRoundedRect(b, 0, y, size, size, 6);
        using (var p = new Pen(_hover ? Color.FromArgb(255, 90, 130, 235) : Color.FromArgb(60, 70, 90)))
            g.DrawRoundedRect(p, 0, y, size, size, 6);
        TextRenderer.DrawText(g, Text, new Font("Segoe UI", 9.5f),
            new Rectangle(size + 12, 0, Width - size - 12, Height),
            _hover ? Color.White : Color.FromArgb(150, 160, 180),
            TextFormatFlags.VerticalCenter | TextFormatFlags.Left);
    }

    protected override void OnMouseEnter(EventArgs e) { base.OnMouseEnter(e); _hover = true; Invalidate(); }
    protected override void OnMouseLeave(EventArgs e) { base.OnMouseLeave(e); _hover = false; Invalidate(); }

    protected override void OnClick(EventArgs e)
    {
        base.OnClick(e);
        using var dlg = new ColorDialog { Color = Value, FullOpen = true };
        if (dlg.ShowDialog() == DialogResult.OK) { Value = dlg.Color; Changed?.Invoke(Value); Invalidate(); }
    }
}

/// <summary>Custom slider: accent track + thumb and a typed number box (Enter/leave commits, clamped).</summary>
sealed class Slider : Control
{
    public int Min { get; set; } = 1;
    public int Max { get; set; } = 100;
    int _value;
    public int Value
    {
        get => _value;
        set
        {
            _value = Math.Clamp(value, Min, Max);
            SyncEditor();
            Changed?.Invoke(_value);
            Invalidate();
        }
    }
    public Action<int> Changed;
    readonly Func<int, string> _format;
    readonly TextBox _box;
    readonly Label _unit;
    bool _drag;
    bool _syncing;

    static readonly Color TrackCol = Color.FromArgb(55, 62, 80);
    static readonly Color Accent = Color.FromArgb(37, 99, 235);

    public Slider(string name, int min, int max, int value, int x, int y, int width, Action<int> apply, Func<int, string> format, Control host)
    {
        Min = min; Max = max; _value = Math.Clamp(value, min, max);
        _format = format;
        Left = x; Top = y; Width = width; Height = 46;
        DoubleBuffered = true;
        BackColor = host.BackColor;
        host.Controls.Add(this);   // sliders must be added to the page or they never render

        var nameLbl = new Label
        {
            Text = name, Left = 0, Top = 0, AutoSize = true,
            ForeColor = Color.FromArgb(150, 160, 180), BackColor = Color.Transparent
        };
        _box = new TextBox
        {
            Left = Math.Max(0, width - 78), Top = 0, Width = 48, Height = 20,
            Text = _value.ToString(), TextAlign = HorizontalAlignment.Right,
            BackColor = Color.FromArgb(21, 28, 38), ForeColor = Color.White,
            BorderStyle = BorderStyle.FixedSingle,
            Font = new Font("Consolas", 9f),
            MaxLength = Math.Max(4, max.ToString().Length + 1)
        };
        _unit = new Label
        {
            Left = width - 26, Top = 1, AutoSize = true, Text = Suffix(_value),
            ForeColor = Color.FromArgb(150, 160, 180), BackColor = Color.Transparent,
            Font = new Font("Segoe UI", 8.5f)
        };
        Controls.Add(nameLbl);
        Controls.Add(_box);
        Controls.Add(_unit);

        _box.KeyDown += (_, e) =>
        {
            if (e.KeyCode == Keys.Enter) { e.SuppressKeyPress = true; CommitEditor(); _box.SelectAll(); }
            else if (e.KeyCode == Keys.Escape) { e.SuppressKeyPress = true; SyncEditor(); }
        };
        _box.KeyPress += (_, e) =>
        {
            if (char.IsControl(e.KeyChar)) return;
            if (!char.IsDigit(e.KeyChar) && e.KeyChar != '-') e.Handled = true;
        };
        _box.Leave += (_, _) => CommitEditor();

        Changed += apply;
    }

    string Format(int v) => _format(v);

    string Suffix(int v)
    {
        string s = Format(v) ?? "";
        int i = 0;
        while (i < s.Length && (char.IsDigit(s[i]) || s[i] == '-' || s[i] == '+' || s[i] == '.' || s[i] == ',' || s[i] == ' ')) i++;
        return s[i..].Trim();
    }

    void SyncEditor()
    {
        if (_box == null) return;
        _syncing = true;
        _box.Text = _value.ToString();
        _unit.Text = Suffix(_value);
        _syncing = false;
    }

    void CommitEditor()
    {
        if (_syncing || _box == null) return;
        string t = (_box.Text ?? "").Trim();
        if (!int.TryParse(t, out int v)) { SyncEditor(); return; }
        v = Math.Clamp(v, Min, Max);
        if (_box.Text != v.ToString())
        {
            _syncing = true;
            _box.Text = v.ToString();
            _syncing = false;
        }
        _unit.Text = Suffix(v);
        if (v == _value) return;
        _value = v;
        Changed?.Invoke(v);
        Invalidate();
    }

    float TrackFrac() => Max <= Min ? 0 : (float)(_value - Min) / (Max - Min);

    protected override void OnPaint(PaintEventArgs e)
    {
        base.OnPaint(e);
        var g = e.Graphics;
        g.SmoothingMode = SmoothingMode.AntiAlias;
        int ty = 32, tw = Width - 4, th = 6;
        using (var b = new SolidBrush(TrackCol))
            g.FillRoundedRect(b, 0, ty, tw, th, th / 2);
        int fill = (int)(tw * TrackFrac());
        using (var b = new SolidBrush(Accent))
            g.FillRoundedRect(b, 0, ty, Math.Max(th, fill), th, th / 2);
        float cx = Math.Max(th / 2f, Math.Min(tw - th / 2f, fill));
        using (var b = new SolidBrush(Color.White))
            g.FillEllipse(b, cx - 7, ty + th / 2 - 7, 14, 14);
        using (var b = new SolidBrush(Accent))
            g.FillEllipse(b, cx - 4, ty + th / 2 - 4, 8, 8);
    }

    void SetFromX(int x)
    {
        float frac = Math.Clamp(x / (float)(Width - 4), 0f, 1f);
        int v = (int)Math.Round(Min + frac * (Max - Min));
        if (v != _value)
        {
            _value = v;
            Changed?.Invoke(v);
            SyncEditor();
            Invalidate();
        }
    }

    protected override void OnMouseDown(MouseEventArgs e) { base.OnMouseDown(e); _drag = true; SetFromX(e.X); }
    protected override void OnMouseMove(MouseEventArgs e) { base.OnMouseMove(e); if (_drag) SetFromX(e.X); }
    protected override void OnMouseUp(MouseEventArgs e) { base.OnMouseUp(e); _drag = false; }
}

static class GdiRound
{
    public static void FillRoundedRect(this Graphics g, Brush b, float x, float y, float w, float h, float r)
    {
        using var path = RoundedPath(x, y, w, h, r);
        g.FillPath(b, path);
    }

    public static void DrawRoundedRect(this Graphics g, Pen p, float x, float y, float w, float h, float r)
    {
        using var path = RoundedPath(x, y, w, h, r);
        g.DrawPath(p, path);
    }

    static GraphicsPath RoundedPath(float x, float y, float w, float h, float r)
    {
        var path = new GraphicsPath();
        r = Math.Min(r, Math.Min(w, h) / 2);
        path.AddArc(x, y, r * 2, r * 2, 180, 90);
        path.AddArc(x + w - r * 2, y, r * 2, r * 2, 270, 90);
        path.AddArc(x + w - r * 2, y + h - r * 2, r * 2, r * 2, 0, 90);
        path.AddArc(x, y + h - r * 2, r * 2, r * 2, 90, 90);
        path.CloseFigure();
        return path;
    }
}

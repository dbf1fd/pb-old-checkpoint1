using System.Drawing;

namespace PBStealth;

/// <summary>Tabbed settings window (Insert / F8 / tray). Applies live, saves on demand.</summary>
public sealed class SettingsForm : Form
{
    CheckBox _esp, _aim, _box, _hp, _name, _dist, _overlay, _crosshair, _fovCircle, _visOnly, _holdAim;
    TrackBar _smooth, _fov, _predict, _track;
    ComboBox _fovMode;
    Label _smoothVal, _fovVal, _predictVal, _trackVal, _status;
    NumericUpDown _maxDist;
    ComboBox _bone;
    CheckBox[] _blockChecks;
    Button _bind;
    bool _capturing;
    Button _enemyColor, _teamColor;

    public SettingsForm()
    {
        Text = "PBStealth v" + Program.Version + " Settings";
        FormBorderStyle = FormBorderStyle.FixedToolWindow;
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        ShowInTaskbar = true;
        ClientSize = new Size(460, 620);
        MaximizeBox = false;
        MinimizeBox = false;

        Build();

        var timer = new System.Windows.Forms.Timer { Interval = 500 };
        timer.Tick += (_, _) => _status.Text = Program.Status;
        timer.Start();
    }

    void Build()
    {
        var title = new Label
        {
            Text = "PBStealth  v" + Program.Version,
            Left = 14, Top = 10, Width = 300, Height = 20,
            Font = new Font(Font, FontStyle.Bold),
            ForeColor = Color.FromArgb(40, 40, 40)
        };

        var tabs = new TabControl { Left = 8, Top = 34, Width = 444, Height = 526 };

        // ---------------- ESP ----------------
        var espPage = new TabPage("ESP");
        _esp = Check("Enable ESP", 14, 16, BuiltinEsp.EspOn, v => BuiltinEsp.EspOn = v);
        _box = Check("Box", 14, 44, BuiltinEsp.ShowBox, v => BuiltinEsp.ShowBox = v);
        _hp = Check("HP bar", 14, 72, BuiltinEsp.ShowHp, v => BuiltinEsp.ShowHp = v);
        _name = Check("Name", 14, 100, BuiltinEsp.ShowName, v => BuiltinEsp.ShowName = v);
        _dist = Check("Distance", 14, 128, BuiltinEsp.ShowDist, v => BuiltinEsp.ShowDist = v);
        _enemyColor = ColorButton("Enemy colour", 220, 44, BuiltinEsp.EnemyColor, c => BuiltinEsp.EnemyColor = c);
        _teamColor = ColorButton("Team colour", 220, 76, BuiltinEsp.TeamColor, c => BuiltinEsp.TeamColor = c);
        espPage.Controls.AddRange(new Control[] { _esp, _box, _hp, _name, _dist, _enemyColor, _teamColor });

        // ---------------- AIM ----------------
        var aimPage = new TabPage("AIM");
        _aim = Check("Enable aim assist", 14, 14, BuiltinEsp.AimOn, v => BuiltinEsp.AimOn = v);

        aimPage.Controls.Add(Lbl("Smooth", 14, 50));
        _smooth = new TrackBar { Minimum = 1, Maximum = 20, TickFrequency = 1, Value = (int)Math.Clamp(BuiltinEsp.AimSmooth, 1, 20), Left = 74, Top = 40, Width = 280, Height = 45 };
        _smoothVal = Lbl(((int)Math.Clamp(BuiltinEsp.AimSmooth, 1, 20)).ToString(), 364, 50);
        _smooth.ValueChanged += (_, _) => { BuiltinEsp.AimSmooth = _smooth.Value; _smoothVal.Text = _smooth.Value.ToString(); };

        aimPage.Controls.Add(Lbl("FOV", 14, 94));
        _fovMode = new ComboBox
        {
            Left = 64, Top = 88, Width = 100,
            DropDownStyle = ComboBoxStyle.DropDownList
        };
        _fovMode.Items.AddRange(new object[] { "Degrees", "Pixels" });
        _fovMode.SelectedIndex = BuiltinEsp.AimFovMode == "px" ? 1 : 0;
        _fov = new TrackBar { Left = 174, Top = 84, Width = 180, Height = 45 };
        _fovVal = Lbl("", 364, 94);
        _fov.ValueChanged += (_, _) =>
        {
            if (BuiltinEsp.AimFovMode == "deg")
            {
                BuiltinEsp.AimFovDeg = _fov.Value;
                _fovVal.Text = _fov.Value + "°";
            }
            else
            {
                BuiltinEsp.AimFovPx = _fov.Value;
                _fovVal.Text = _fov.Value + "px";
            }
        };
        _fovMode.SelectedIndexChanged += (_, _) =>
        {
            BuiltinEsp.AimFovMode = _fovMode.SelectedIndex == 1 ? "px" : "deg";
            UpdateFovUi();
        };
        UpdateFovUi();

        aimPage.Controls.Add(Lbl("Max dist", 14, 138));
        _maxDist = new NumericUpDown { Minimum = 0, Maximum = 1000, Increment = 5, Value = (decimal)Math.Clamp(BuiltinEsp.MaxDist, 0, 1000), Left = 84, Top = 134, Width = 80 };
        _maxDist.ValueChanged += (_, _) => BuiltinEsp.MaxDist = (float)_maxDist.Value;

        aimPage.Controls.Add(Lbl("Bone", 14, 172));
        _bone = new ComboBox { Left = 64, Top = 168, Width = 140, DropDownStyle = ComboBoxStyle.DropDownList };
        _bone.Items.AddRange(new object[] { "auto", "head", "neck", "chest", "pelvis", "upperarm", "forearm", "hand", "thigh", "shin", "foot" });
        _bone.SelectedItem = _bone.Items.Contains(BuiltinEsp.AimBone) ? BuiltinEsp.AimBone : "head";
        _bone.SelectedIndexChanged += (_, _) => BuiltinEsp.AimBone = (string)_bone.SelectedItem;

        _fovCircle = Check("Draw FOV circle", 14, 200, BuiltinEsp.AimDrawFov, v => BuiltinEsp.AimDrawFov = v);
        _visOnly = Check("Visible only (no wall lock)", 14, 226, BuiltinEsp.AimVisibleOnly, v => BuiltinEsp.AimVisibleOnly = v);

        aimPage.Controls.Add(Lbl("Lead", 14, 256));
        _predict = new TrackBar { Minimum = 0, Maximum = 250, TickFrequency = 5, Value = (int)Math.Clamp(BuiltinEsp.AimPredictMs, 0, 250), Left = 84, Top = 246, Width = 250, Height = 45 };
        _predictVal = Lbl(((int)BuiltinEsp.AimPredictMs) + "ms", 344, 256);
        _predict.ValueChanged += (_, _) => { BuiltinEsp.AimPredictMs = _predict.Value; _predictVal.Text = _predict.Value + "ms"; };

        aimPage.Controls.Add(Lbl("Track", 14, 288));
        _track = new TrackBar { Minimum = 0, Maximum = 150, TickFrequency = 5, Value = (int)Math.Clamp(BuiltinEsp.AimTrack * 100f, 0, 150), Left = 84, Top = 278, Width = 250, Height = 45 };
        _trackVal = Lbl((BuiltinEsp.AimTrack * 100f).ToString("0") + "%", 344, 288);
        _track.ValueChanged += (_, _) => { BuiltinEsp.AimTrack = _track.Value / 100f; _trackVal.Text = _track.Value + "%"; };

        _holdAim = Check("Hold to aim", 14, 318, BuiltinEsp.AimHold, v =>
        {
            BuiltinEsp.AimHold = v;
            if (_bind != null) _bind.Enabled = v;
            CancelCapture();
        });
        _bind = new Button
        {
            Left = 140, Top = 314, Width = 220, Height = 26,
            Text = "Key: " + Program.KeyLabel(BuiltinEsp.AimHoldKey),
            Enabled = BuiltinEsp.AimHold,
            FlatStyle = FlatStyle.System
        };
        _bind.Click += (_, _) => StartCapture();

        var blockGroup = new GroupBox { Text = "Never lock these parts", Left = 14, Top = 350, Width = 346, Height = 146 };
        var parts = new (string key, string label)[]
        {
            ("head", "Head"), ("neck", "Neck"), ("chest", "Chest"), ("pelvis", "Pelvis"),
            ("upperarm", "UpperArm"), ("forearm", "Forearm"), ("hand", "Hand"),
            ("thigh", "Thigh"), ("shin", "Shin"), ("foot", "Foot"),
        };
        var blocked = new HashSet<string>(
            (BuiltinEsp.AimBlock ?? "").Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries));
        _blockChecks = new CheckBox[parts.Length];
        for (int i = 0; i < parts.Length; i++)
        {
            int col = i / 5, row = i % 5;
            var cb = new CheckBox
            {
                Text = parts[i].label,
                Left = 14 + col * 160,
                Top = 24 + row * 24,
                AutoSize = true,
                Checked = blocked.Contains(parts[i].key)
            };
            cb.CheckedChanged += (_, _) => RebuildBlockList();
            _blockChecks[i] = cb;
            blockGroup.Controls.Add(cb);
        }

        aimPage.Controls.AddRange(new Control[]
        {
            _aim, _smooth, _smoothVal, _fov, _fovMode, _fovVal, _maxDist,
            _bone, _fovCircle, _visOnly, _predict, _predictVal, _track, _trackVal,
            _holdAim, _bind, blockGroup
        });

        // ---------------- DISPLAY ----------------
        var displayPage = new TabPage("DISPLAY");
        _overlay = Check("Draw overlay", 14, 16, Program.OverlayVisible, v => Program.SetOverlayVisible(v));
        _crosshair = Check("Draw crosshair", 14, 44, BuiltinEsp.DrawCrosshair, v => BuiltinEsp.DrawCrosshair = v);
        _status = new Label { Left = 14, Top = 82, Width = 400, Height = 40, ForeColor = Color.FromArgb(70, 70, 70), Text = Program.Status };
        var hint = new Label
        {
            Left = 14, Top = 130, Width = 400, Height = 120,
            ForeColor = Color.FromArgb(110, 110, 110),
            Text = "Insert / F8  settings window\nF7  overlay on/off\nF9  aim on/off\nF10  panic hide\nEnd  quit\n\nVersion " + Program.Version
        };
        displayPage.Controls.AddRange(new Control[] { _overlay, _crosshair, _status, hint });

        // ---------------- TOOLS ----------------
        var toolsPage = new TabPage("TOOLS");
        var cAll = Btn("1-Click Clean (cache + fingerprint + profile)", 14, 18);
        cAll.Width = 396; cAll.Height = 34;
        var cleanVal = new Label
        {
            Left = 14, Top = 60, Width = 400, Height = 90,
            ForeColor = Color.FromArgb(90, 90, 90),
            Text = "Closes the game browser, clears cache, clears the spoofed device/MAC fingerprint, then resets the profile to a fresh identity.\n\nLog: " + Program.LogPath
        };
        cAll.Click += (_, _) => cleanVal.Text = Program.RunClean("all", true);
        toolsPage.Controls.AddRange(new Control[] { cAll, cleanVal });

        tabs.TabPages.AddRange(new[] { espPage, aimPage, displayPage, toolsPage });

        KeyPreview = true;
        KeyDown += (_, e) => CaptureKey(e.KeyValue);
        MouseDown += (_, e) =>
        {
            if (e.Button == MouseButtons.XButton1) CaptureKey(0x05);
            else if (e.Button == MouseButtons.XButton2) CaptureKey(0x06);
        };

        // Buttons
        var save = Btn("Save", 258, 574); save.Width = 86;
        var hide = Btn("Close", 350, 574); hide.Width = 46;
        var exit = Btn("Exit", 402, 574); exit.Width = 46;
        save.Click += (_, _) => { Program.SaveConfig(); Program.Log("settings saved"); };
        hide.Click += (_, _) => Hide();
        exit.Click += (_, _) => Program.RequestExit();

        Controls.AddRange(new Control[] { title, tabs, save, hide, exit });
    }

    void UpdateFovUi()
    {
        if (_fov == null) return;
        if (BuiltinEsp.AimFovMode == "deg")
        {
            _fov.Minimum = 1;
            _fov.Maximum = 180;
            _fov.TickFrequency = 5;
            _fov.Value = (int)Math.Clamp(BuiltinEsp.AimFovDeg, 1, 180);
            _fovVal.Text = _fov.Value + "°";
        }
        else
        {
            _fov.Minimum = 1;
            _fov.Maximum = 1400;
            _fov.TickFrequency = 20;
            _fov.Value = (int)Math.Clamp(BuiltinEsp.AimFovPx, 1, 1400);
            _fovVal.Text = _fov.Value + "px";
        }
    }

    void RebuildBlockList()
    {
        var parts = new[]
        {
            "head", "neck", "chest", "pelvis",
            "upperarm", "forearm", "hand", "thigh", "shin", "foot"
        };
        var on = new List<string>();
        for (int i = 0; i < _blockChecks.Length && i < parts.Length; i++)
            if (_blockChecks[i].Checked) on.Add(parts[i]);
        BuiltinEsp.AimBlock = string.Join(",", on);
    }

    void StartCapture()
    {
        if (!BuiltinEsp.AimHold) return;
        _capturing = true;
        _bind.Text = "Press a key...";
        _bind.Focus();
    }

    void CancelCapture()
    {
        if (!_capturing) return;
        _capturing = false;
        _bind.Text = "Key: " + Program.KeyLabel(BuiltinEsp.AimHoldKey);
    }

    void CaptureKey(int vk)
    {
        if (!_capturing) return;
        string name = Program.KeyNameFromVk(vk);
        BuiltinEsp.AimHoldKey = name;
        _capturing = false;
        _bind.Text = "Key: " + Program.KeyLabel(name);
    }

    static GroupBox Group(string text, int x, int y, int w, int h) =>
        new() { Text = text, Left = x, Top = y, Width = w, Height = h };

    static Label Lbl(string text, int x, int y) =>
        new() { Text = text, Left = x, Top = y, AutoSize = true };

    static Button Btn(string text, int x, int y) =>
        new() { Text = text, Left = x, Top = y, Width = 86, Height = 30 };

    static CheckBox Check(string text, int x, int y, bool value, Action<bool> apply)
    {
        var c = new CheckBox { Text = text, Left = x, Top = y, AutoSize = true, Checked = value };
        c.CheckedChanged += (_, _) => apply(c.Checked);
        return c;
    }

    static Button ColorButton(string prefix, int x, int y, Color color, Action<Color> apply)
    {
        var b = new Button { Left = x, Top = y, Width = 150, Height = 24, Text = prefix, TextAlign = ContentAlignment.MiddleLeft, BackColor = color, ForeColor = Color.White, FlatStyle = FlatStyle.Flat };
        b.Click += (_, _) =>
        {
            using var dlg = new ColorDialog { Color = b.BackColor, FullOpen = true };
            if (dlg.ShowDialog() == DialogResult.OK)
            {
                b.BackColor = dlg.Color;
                apply(dlg.Color);
            }
        };
        return b;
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

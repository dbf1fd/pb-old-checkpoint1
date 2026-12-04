using System.Drawing;

namespace PBStealth;

/// <summary>Simple settings window (F8 / tray). Applies live and writes config.json on close.</summary>
public sealed class SettingsForm : Form
{
    CheckBox _esp, _aim, _box, _hp, _name, _dist, _overlay, _fovCircle, _visOnly, _holdAim;
    TrackBar _smooth, _fov;
    Label _smoothVal, _fovVal, _status;
    NumericUpDown _maxDist;
    ComboBox _bone;
    CheckBox[] _blockChecks;
    Button _bind;
    bool _capturing;
    Button _enemyColor, _teamColor;

    public SettingsForm()
    {
        Text = "PBStealth Settings";
        FormBorderStyle = FormBorderStyle.FixedToolWindow;
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        ShowInTaskbar = true;
        ClientSize = new Size(382, 946);
        MaximizeBox = false;
        MinimizeBox = false;

        Build();

        var timer = new System.Windows.Forms.Timer { Interval = 500 };
        timer.Tick += (_, _) => _status.Text = Program.Status;
        timer.Start();
    }

    void Build()
    {
        // ESP
        var espGroup = Group("ESP", 10, 8, 362, 156);
        _esp = Check("Enable ESP", 14, 22, BuiltinEsp.EspOn, v => BuiltinEsp.EspOn = v);
        _box = Check("Box", 14, 48, BuiltinEsp.ShowBox, v => BuiltinEsp.ShowBox = v);
        _hp = Check("HP bar", 14, 74, BuiltinEsp.ShowHp, v => BuiltinEsp.ShowHp = v);
        _name = Check("Name", 14, 100, BuiltinEsp.ShowName, v => BuiltinEsp.ShowName = v);
        _dist = Check("Distance", 14, 126, BuiltinEsp.ShowDist, v => BuiltinEsp.ShowDist = v);

        _enemyColor = ColorButton("Enemy", 236, 46, BuiltinEsp.EnemyColor, c => BuiltinEsp.EnemyColor = c);
        _teamColor = ColorButton("Team", 236, 76, BuiltinEsp.TeamColor, c => BuiltinEsp.TeamColor = c);
        espGroup.Controls.AddRange(new Control[] { _esp, _box, _hp, _name, _dist, _enemyColor, _teamColor });

        // Aim
        var aimGroup = Group("Aim assist", 10, 172, 362, 318);
        _aim = Check("Enable aim assist", 14, 22, BuiltinEsp.AimOn, v => BuiltinEsp.AimOn = v);

        aimGroup.Controls.Add(Lbl("Smooth", 14, 54));
        _smooth = new TrackBar { Minimum = 1, Maximum = 30, TickFrequency = 1, Value = (int)Math.Clamp(BuiltinEsp.AimSmooth, 1, 30), Left = 66, Top = 44, Width = 238, Height = 45 };
        _smoothVal = Lbl(((int)Math.Clamp(BuiltinEsp.AimSmooth, 1, 30)).ToString(), 310, 54);
        _smooth.ValueChanged += (_, _) => { BuiltinEsp.AimSmooth = _smooth.Value; _smoothVal.Text = _smooth.Value.ToString(); };

        aimGroup.Controls.Add(Lbl("FOV", 14, 110));
        _fov = new TrackBar { Minimum = 1, Maximum = 1400, TickFrequency = 10, Value = (int)Math.Clamp(BuiltinEsp.AimFov, 1, 1400), Left = 58, Top = 100, Width = 246, Height = 45 };
        _fovVal = Lbl(((int)BuiltinEsp.AimFov).ToString(), 310, 110);
        _fov.ValueChanged += (_, _) => { BuiltinEsp.AimFov = _fov.Value; _fovVal.Text = _fov.Value.ToString(); };

        aimGroup.Controls.Add(Lbl("Max dist", 14, 164));
        _maxDist = new NumericUpDown { Minimum = 0, Maximum = 1000, Increment = 5, Value = (decimal)Math.Clamp(BuiltinEsp.MaxDist, 0, 1000), Left = 90, Top = 160, Width = 90 };
        _maxDist.ValueChanged += (_, _) => BuiltinEsp.MaxDist = (float)_maxDist.Value;

        _fovCircle = Check("Draw FOV circle", 14, 190, BuiltinEsp.AimDrawFov, v => BuiltinEsp.AimDrawFov = v);
        _visOnly = Check("Visible only (no wall lock)", 14, 216, BuiltinEsp.AimVisibleOnly, v => BuiltinEsp.AimVisibleOnly = v);

        _holdAim = Check("Hold to aim", 14, 242, BuiltinEsp.AimHold, v =>
        {
            BuiltinEsp.AimHold = v;
            if (_bind != null) _bind.Enabled = v;
            CancelCapture();
        });
        _bind = new Button
        {
            Left = 130, Top = 238, Width = 156, Height = 26,
            Text = "Key: " + Program.KeyLabel(BuiltinEsp.AimHoldKey),
            Enabled = BuiltinEsp.AimHold,
            FlatStyle = FlatStyle.System
        };
        _bind.Click += (_, _) => StartCapture();

        aimGroup.Controls.Add(Lbl("Bone", 14, 272));
        _bone = new ComboBox
        {
            Left = 60, Top = 268, Width = 140,
            DropDownStyle = ComboBoxStyle.DropDownList
        };
        _bone.Items.AddRange(new object[] { "auto", "head", "neck", "chest", "pelvis", "upperarm", "forearm", "hand", "thigh", "shin", "foot" });
        _bone.SelectedItem = Array.IndexOf(_bone.Items.Cast<object>().ToArray(), BuiltinEsp.AimBone) >= 0 ? BuiltinEsp.AimBone : "head";
        _bone.SelectedIndexChanged += (_, _) => BuiltinEsp.AimBone = (string)_bone.SelectedItem;

        aimGroup.Controls.AddRange(new Control[]
        {
            _aim, _smooth, _smoothVal, _fov, _fovVal, _maxDist,
            _fovCircle, _visOnly, _holdAim, _bind, _bone
        });

        // Aim points that must never be locked
        var pointsGroup = Group("Never lock these parts", 10, 498, 362, 132);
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
                Left = 14 + col * 172,
                Top = 22 + row * 20,
                AutoSize = true,
                Checked = blocked.Contains(parts[i].key)
            };
            cb.CheckedChanged += (_, _) => RebuildBlockList();
            _blockChecks[i] = cb;
            pointsGroup.Controls.Add(cb);
        }

        KeyPreview = true;
        KeyDown += (_, e) => CaptureKey(e.KeyValue);
        MouseDown += (_, e) =>
        {
            if (e.Button == MouseButtons.XButton1) CaptureKey(0x05);
            else if (e.Button == MouseButtons.XButton2) CaptureKey(0x06);
        };

        // Overlay
        var uiGroup = Group("Overlay / status", 10, 638, 362, 96);
        _overlay = Check("Draw overlay", 14, 22, Program.OverlayVisible, v => Program.SetOverlayVisible(v));
        _status = new Label { Left = 14, Top = 50, Width = 334, Height = 36, ForeColor = Color.FromArgb(60, 60, 60), Text = Program.Status };
        uiGroup.Controls.AddRange(new Control[] { _overlay, _status });

        // Cleanup — single click does everything
        var cleanGroup = Group("Cleanup", 10, 742, 362, 118);
        var cAll = Btn("1-Click Clean (cache + fingerprint + profile)", 14, 24);
        cAll.Width = 334; cAll.Height = 34;
        var cleanVal = new Label { Left = 14, Top = 64, Width = 334, Height = 44, ForeColor = Color.FromArgb(60, 60, 60), Text = "Closes the game browser, clears cache, clears the spoofed device/MAC fingerprint, then resets the profile to a fresh identity." };
        cAll.Click += (_, _) => cleanVal.Text = Program.RunClean("all", true);
        cleanGroup.Controls.AddRange(new Control[] { cAll, cleanVal });

        // Buttons
        var save = Btn("Save", 10, 872);
        var hide = Btn("Close", 104, 872);
        var exit = Btn("Exit", 198, 872);
        save.Click += (_, _) => { Program.SaveConfig(); Program.Log("settings saved"); };
        hide.Click += (_, _) => Hide();
        exit.Click += (_, _) => Program.RequestExit();

        Controls.AddRange(new Control[] { espGroup, aimGroup, pointsGroup, uiGroup, cleanGroup, save, hide, exit });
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
        var b = new Button { Left = x, Top = y, Width = 112, Height = 24, Text = prefix, TextAlign = ContentAlignment.MiddleLeft, BackColor = color, ForeColor = Color.White, FlatStyle = FlatStyle.Flat };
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
            Program.RequestExit();
        }
        base.OnFormClosing(e);
    }
}

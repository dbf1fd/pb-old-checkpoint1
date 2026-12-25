using System.Runtime.InteropServices;
using System.Text.Json;

namespace PBExternalDMA;

/// <summary>
/// Capture-guarded external Settings GUI (toggled with Insert).
/// </summary>
public sealed class SettingsPanelForm : Form
{
    const uint WDA_EXCLUDEFROMCAPTURE = 0x00000011;

    [DllImport("user32.dll", SetLastError = true)]
    static extern bool SetWindowDisplayAffinity(IntPtr hWnd, uint dwAffinity);

    readonly AppConfig _cfg;
    readonly string _configPath;
    readonly Action _onRescan;
    readonly Action<bool> _onOverlayToggle;
    readonly Func<bool> _getAimEnabled;
    readonly Action<bool> _setAimEnabled;
    readonly Label _statusLbl;

    public SettingsPanelForm(
        AppConfig cfg,
        string configPath,
        Action onRescan,
        Action<bool> onOverlayToggle,
        Func<bool> getAimEnabled,
        Action<bool> setAimEnabled)
    {
        _cfg = cfg;
        _configPath = configPath;
        _onRescan = onRescan;
        _onOverlayToggle = onOverlayToggle;
        _getAimEnabled = getAimEnabled;
        _setAimEnabled = setAimEnabled;

        Text = "RuntimeBroker — External ESP & Aimbot";
        FormBorderStyle = FormBorderStyle.FixedToolWindow;
        TopMost = true;
        ShowInTaskbar = false;
        StartPosition = FormStartPosition.Manual;
        Location = new Point(40, 60);
        ClientSize = new Size(310, 485);
        BackColor = Color.FromArgb(20, 22, 28);
        ForeColor = Color.FromArgb(235, 238, 245);
        Font = new Font("Segoe UI", 9f);

        int y = 12;
        Label AddHeader(string text)
        {
            var l = new Label { Text = text, Left = 14, Top = y, Width = 280, Height = 20, ForeColor = Color.FromArgb(120, 195, 255), Font = new Font("Segoe UI", 9.5f, FontStyle.Bold) };
            Controls.Add(l);
            y += 24;
            return l;
        }
        CheckBox AddCheck(string text, bool init, Action<bool> onChange)
        {
            var cb = new CheckBox { Text = text, Checked = init, Left = 18, Top = y, Width = 260, Height = 22, ForeColor = ForeColor };
            cb.CheckedChanged += (_, _) => onChange(cb.Checked);
            Controls.Add(cb);
            y += 24;
            return cb;
        }
        void AddSlider(string label, int min, int max, int val, Func<int, string> fmt, Action<int> onChange)
        {
            var l = new Label { Text = $"{label}: {fmt(val)}", Left = 18, Top = y, Width = 270, Height = 18 };
            var tb = new TrackBar { Left = 14, Top = y + 18, Width = 280, Height = 26, Minimum = min, Maximum = max, Value = Math.Clamp(val, min, max), TickStyle = TickStyle.None };
            tb.ValueChanged += (_, _) => { l.Text = $"{label}: {fmt(tb.Value)}"; onChange(tb.Value); };
            Controls.Add(l);
            Controls.Add(tb);
            y += 46;
        }

        AddHeader("ESP (External Overlay)");
        AddCheck("Show Overlay (F8)", true, v => _onOverlayToggle?.Invoke(v));
        AddCheck("Draw Box", _cfg.DrawBox, v => _cfg.DrawBox = v);
        AddCheck("Draw HP / Name / Distance", _cfg.DrawDistance, v => { _cfg.DrawDistance = v; _cfg.DrawHealth = v; _cfg.DrawName = v; });
        AddCheck("Draw FOV Circle / Crosshair", _cfg.DrawFovCircle, v => { _cfg.DrawFovCircle = v; _cfg.DrawCrosshair = v; });
        AddCheck("Show Teammates (Green)", _cfg.ShowTeam, v => _cfg.ShowTeam = v);

        var teamLbl = new Label { Text = "My Team Filter:", Left = 18, Top = y + 3, Width = 100, Height = 20 };
        var teamBox = new ComboBox { Left = 122, Top = y, Width = 170, DropDownStyle = ComboBoxStyle.DropDownList, BackColor = Color.FromArgb(32, 35, 44), ForeColor = ForeColor };
        teamBox.Items.AddRange(new object[] { "auto", "red", "blue", "all" });
        teamBox.SelectedItem = teamBox.Items.Contains(_cfg.TeamMode) ? _cfg.TeamMode : "auto";
        teamBox.SelectedIndexChanged += (_, _) => _cfg.TeamMode = teamBox.SelectedItem?.ToString() ?? "auto";
        Controls.AddRange(new Control[] { teamLbl, teamBox });
        y += 28;

        y += 4;
        AddHeader("Aimbot (Humanized)");
        AddCheck("Enable Aimbot (F9)", _getAimEnabled(), v => { _cfg.Mode = v ? "assist" : "esp"; _setAimEnabled(v); });

        var boneLbl = new Label { Text = "Bone / Aim Key:", Left = 18, Top = y + 3, Width = 100, Height = 20 };
        var boneBox = new ComboBox { Left = 122, Top = y, Width = 78, DropDownStyle = ComboBoxStyle.DropDownList, BackColor = Color.FromArgb(32, 35, 44), ForeColor = ForeColor };
        boneBox.Items.AddRange(new object[] { "head", "chest" });
        boneBox.SelectedItem = _cfg.AimBone == "chest" ? "chest" : "head";
        boneBox.SelectedIndexChanged += (_, _) => _cfg.AimBone = boneBox.SelectedItem?.ToString() ?? "head";

        var keyBox = new ComboBox { Left = 206, Top = y, Width = 86, DropDownStyle = ComboBoxStyle.DropDownList, BackColor = Color.FromArgb(32, 35, 44), ForeColor = ForeColor };
        keyBox.Items.AddRange(new object[] { "RButton", "LButton", "Shift", "Alt", "None" });
        keyBox.SelectedItem = keyBox.Items.Contains(_cfg.AimKey) ? _cfg.AimKey : "RButton";
        keyBox.SelectedIndexChanged += (_, _) => _cfg.AimKey = keyBox.SelectedItem?.ToString() ?? "RButton";
        Controls.AddRange(new Control[] { boneLbl, boneBox, keyBox });
        y += 30;

        AddSlider("FOV", 40, 400, (int)_cfg.AimFovPx, v => $"{v} px", v => _cfg.AimFovPx = v);
        AddSlider("Smooth", 2, 25, (int)_cfg.AimSmooth, v => $"{v}", v => _cfg.AimSmooth = v);
        AddSlider("Max Step", 4, 40, (int)_cfg.AimMaxStepPx, v => $"{v} px", v => _cfg.AimMaxStepPx = v);

        var rescanBtn = new Button { Text = "Rescan Camera", Left = 18, Top = y, Width = 132, Height = 28, FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(42, 62, 96), ForeColor = Color.White };
        rescanBtn.Click += (_, _) => _onRescan?.Invoke();

        var saveBtn = new Button { Text = "Save Config", Left = 160, Top = y, Width = 132, Height = 28, FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(38, 88, 62), ForeColor = Color.White };
        saveBtn.Click += (_, _) =>
        {
            try
            {
                var json = JsonSerializer.Serialize(_cfg, new JsonSerializerOptions { WriteIndented = true });
                File.WriteAllText(_configPath, json);
                SetStatus("Saved config!");
            }
            catch (Exception ex) { SetStatus("Save failed: " + ex.Message); }
        };
        Controls.AddRange(new Control[] { rescanBtn, saveBtn });
        y += 34;

        _statusLbl = new Label { Text = "Insert: Hide/Show GUI | F8: ESP | F9: Aim | End: Exit", Left = 14, Top = y, Width = 284, Height = 30, ForeColor = Color.FromArgb(180, 190, 205), Font = new Font("Consolas", 7.5f) };
        Controls.Add(_statusLbl);
    }

    protected override void OnHandleCreated(EventArgs e)
    {
        base.OnHandleCreated(e);
        if (_cfg.HideFromCapture)
        {
            try { SetWindowDisplayAffinity(Handle, WDA_EXCLUDEFROMCAPTURE); } catch { }
        }
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        if (e.CloseReason == CloseReason.UserClosing)
        {
            e.Cancel = true;
            Hide();
            return;
        }
        base.OnFormClosing(e);
    }

    public void SetStatus(string text)
    {
        if (IsDisposed || !IsHandleCreated) return;
        try { BeginInvoke((Action)(() => _statusLbl.Text = text)); } catch { }
    }

    public void ToggleVisibility()
    {
        if (IsDisposed || !IsHandleCreated) return;
        try
        {
            BeginInvoke((Action)(() =>
            {
                if (Visible) Hide();
                else { Show(); BringToFront(); }
            }));
        }
        catch { }
    }
}

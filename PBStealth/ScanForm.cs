namespace PBStealth;

/// <summary>
/// Blocking "scanning the guard" window shown between the browser picker and
/// play. It closes itself as soon as the served bundle is matched or refused,
/// so the customer cannot touch the game before the check finishes.
/// </summary>
internal sealed class ScanForm : Form
{
    const int W = 420, H = 176;
    readonly System.Windows.Forms.Timer _tick = new() { Interval = 120 };
    readonly Label _line;
    readonly Label _status;
    int _spinner;
    int _elapsed;
    bool _done;

    public ScanForm()
    {
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        ShowInTaskbar = false;
        ClientSize = new Size(W, H);
        BackColor = Color.FromArgb(24, 28, 38);
        DoubleBuffered = true;

        var accent = new Panel { Left = 0, Top = 0, Width = W, Height = 4, BackColor = Color.FromArgb(37, 99, 235) };
        var brand = new Label
        {
            Text = I18n.BrandVersion, Left = 0, Top = 26, Width = W, Height = 20,
            Font = new Font("Segoe UI Semibold", 9.5f), ForeColor = Color.FromArgb(150, 160, 180),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };
        _line = new Label
        {
            Text = "", Left = 0, Top = 58, Width = W, Height = 30,
            Font = new Font("Segoe UI Semibold", 12.5f), ForeColor = Color.White,
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };
        _status = new Label
        {
            Text = "", Left = 20, Top = 104, Width = W - 40, Height = 22,
            Font = new Font("Consolas", 8.5f), ForeColor = Color.FromArgb(120, 160, 210),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };
        var hint = new Label
        {
            Text = I18n.L("กรุณารอสักครู่ — ระบบกำลังตรวจความปลอดภัยก่อนเข้าเล่น",
                          "Please wait — verifying it is safe to play"),
            Left = 16, Top = 136, Width = W - 32, Height = 20,
            Font = new Font("Segoe UI", 8.5f), ForeColor = Color.FromArgb(100, 110, 130),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };

        Controls.AddRange(new Control[] { accent, brand, _line, _status, hint });
        _tick.Tick += (_, _) => Poll();
        _tick.Start();
        Poll();
    }

    void Poll()
    {
        if (_done) return;
        _elapsed += _tick.Interval;

        if (GuardGate.Passed)
        {
            _done = true;
            _line.Text = I18n.L("ตรวจสอบผ่าน — เข้าเล่นได้", "Check passed — starting");
            _line.ForeColor = Color.FromArgb(80, 240, 140);
            _status.Text = GuardGate.Status;
            _tick.Stop();
            Task.Delay(900).ContinueWith(_ => BeginInvoke(new Action(Close)));
            return;
        }

        if (GuardGate.IsBlocked || _elapsed > 26000)
        {
            _done = true;
            _tick.Stop();
            Close();      // GuardGate.Block owns the follow-up notice + exit
            return;
        }

        _spinner = (_spinner + 1) % 4;
        _line.Text = I18n.L("กำลังสแกน guard", "Scanning guard") + new string('.', _spinner + 1);
        _status.Text = GuardGate.Status;
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        _tick.Stop();
        _tick.Dispose();
        base.OnFormClosed(e);
    }
}

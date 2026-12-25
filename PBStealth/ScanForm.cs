namespace PBStealth;

/// <summary>
/// Blocking "scanning the guard" window shown between the browser picker and
/// play. It closes itself as soon as the served bundle is matched or refused,
/// so the customer cannot touch the game before the check finishes.
/// </summary>
internal sealed class ScanForm : Form
{
    const int W = 420, H = 176;
    const int Side = 20;
    const int BottomMargin = 20;

    readonly System.Windows.Forms.Timer _tick = new() { Interval = 120 };
    // separate one-shot so the green "passed" state can be read before close
    readonly System.Windows.Forms.Timer _hold = new() { Interval = 900 };
    readonly Label _line;
    readonly Label _status;
    int _spinner;
    int _elapsed;
    bool _done;

    public ScanForm()
    {
        CaptureGuard.Attach(this);
        /* This dialog is built by hand (no designer file) and is shown from its
           own STA thread, so nothing ever assigns AutoScaleDimensions. Declare
           the design DPI explicitly: on a scaled display the whole layout then
           scales as one unit, instead of the point-sized fonts growing while
           the fixed rows and the 176 px client stay put — which is what used to
           push the bottom row out of the client area and lose the hint line. */
        AutoScaleMode = AutoScaleMode.Dpi;
        AutoScaleDimensions = new SizeF(96f, 96f);

        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        ShowInTaskbar = false;
        ClientSize = new Size(W, H);
        BackColor = Color.FromArgb(24, 28, 38);
        DoubleBuffered = true;
        Opacity = 0.99;

        var accent = new Panel { Left = 0, Top = 0, Width = W, Height = 4, BackColor = Color.FromArgb(37, 99, 235) };
        var brand = new Label
        {
            Text = I18n.BrandVersion, Left = 0, Top = 24, Width = W, Height = 22,
            Font = new Font("Segoe UI Semibold", 9.5f), ForeColor = Color.FromArgb(150, 160, 180),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };
        _line = new Label
        {
            Text = "", Left = 0, Top = 54, Width = W, Height = 34,
            Font = new Font("Segoe UI Semibold", 12.5f), ForeColor = Color.White,
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };
        // GuardGate.Status is Thai by default: Consolas has no Thai glyphs and
        // only renders through GDI font-linking, so the sub-line went blank on
        // machines where that link is missing. Segoe UI always has them.
        _status = new Label
        {
            Text = "", Left = Side, Width = W - 2 * Side, Height = 24,
            Font = new Font("Segoe UI", 8.5f), ForeColor = Color.FromArgb(120, 160, 210),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };
        var hint = new Label
        {
            Text = I18n.L("กรุณารอสักครู่ — ระบบกำลังตรวจความปลอดภัยก่อนเข้าเล่น",
                          "Please wait — verifying it is safe to play"),
            Left = Side, Width = W - 2 * Side, Height = 24,
            Font = new Font("Segoe UI", 8.5f), ForeColor = Color.FromArgb(150, 160, 180),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };

        /* Anchor the two lowest rows to the bottom edge instead of hand-picking
           absolute tops, so the hint can never be pushed past ClientSize. */
        hint.Top = H - hint.Height - BottomMargin;
        _status.Top = hint.Top - _status.Height - 10;

        Controls.AddRange(new Control[] { accent, brand, _line, _status, hint });
        _tick.Tick += (_, _) => Poll();
        _hold.Tick += (_, _) => { _hold.Stop(); Close(); };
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
            _tick.Stop();
            _line.Text = I18n.L("ตรวจสอบผ่าน — เข้าเล่นได้", "Check passed — starting");
            _line.ForeColor = Color.FromArgb(80, 240, 140);
            SetStatus(GuardGate.Status);
            _hold.Start();          // hold the green state ~0.9 s, then close
            return;
        }

        if (GuardGate.IsBlocked || _elapsed > 66000)
        {
            _done = true;
            _tick.Stop();
            if (!GuardGate.IsBlocked && !GuardGate.Passed) GuardGate.MarkBypass("scan timeout");
            Close();      // GuardGate.Block owns the follow-up notice + exit
            return;
        }

        _spinner = (_spinner + 1) % 4;
        _line.Text = I18n.L("กำลังสแกน guard", "Scanning guard") + new string('.', _spinner + 1);
        SetStatus(GuardGate.Status);
    }

    /// <summary>Never leave the live status line empty, and never rewrite it
    /// with the same text (that is what made it flicker / look stuck).</summary>
    void SetStatus(string text)
    {
        if (string.IsNullOrWhiteSpace(text))
            text = I18n.L("กำลังตรวจสอบ guard…", "checking guard…");
        if (_status.Text == text) return;
        _status.Text = text;
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        _tick.Stop();
        _tick.Dispose();
        _hold.Stop();
        _hold.Dispose();
        base.OnFormClosed(e);
    }
}

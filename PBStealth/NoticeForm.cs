namespace PBStealth;

/// <summary>Blocking notice shown when the guard gate refuses play. Same palette
/// as the license window so it does not look like a Windows error box.</summary>
internal sealed class NoticeForm : Form
{
    const int W = 460, H = 260;

    public NoticeForm(string title, string body, string footnote)
    {
        CaptureGuard.Attach(this);
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        ShowInTaskbar = false;
        ClientSize = new Size(W, H);
        BackColor = Color.FromArgb(24, 28, 38);
        DoubleBuffered = true;
        Opacity = 0.99;

        var accent = new Panel { Left = 0, Top = 0, Width = W, Height = 4, BackColor = Color.FromArgb(255, 160, 60) };

        var icon = new Label
        {
            Text = "⏸", Left = 0, Top = 30, Width = W, Height = 40,
            Font = new Font("Segoe UI Emoji", 20f), ForeColor = Color.FromArgb(255, 160, 60),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };

        var head = new Label
        {
            Text = title, Left = 30, Top = 82, Width = W - 60, Height = 30,
            Font = new Font("Segoe UI Semibold", 12.5f), ForeColor = Color.White,
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };

        var text = new Label
        {
            Text = body, Left = 30, Top = 116, Width = W - 60, Height = 50,
            Font = new Font("Segoe UI", 9.5f), ForeColor = Color.FromArgb(150, 160, 180),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.TopCenter
        };

        var note = new Label
        {
            Text = footnote, Left = 30, Top = 170, Width = W - 60, Height = 24,
            Font = new Font("Consolas", 8f), ForeColor = Color.FromArgb(100, 110, 130),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };

        var ok = new Button
        {
            Text = I18n.L("ปิด", "Close"), Left = 30, Top = 204, Width = W - 60, Height = 36,
            FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(40, 46, 60),
            ForeColor = Color.White, Font = new Font("Segoe UI Semibold", 10f), Cursor = Cursors.Hand
        };
        ok.FlatAppearance.BorderSize = 0;
        ok.FlatAppearance.MouseOverBackColor = Color.FromArgb(55, 62, 80);
        ok.Click += (_, _) => Close();

        Controls.AddRange(new Control[] { accent, icon, head, text, note, ok });
    }
}

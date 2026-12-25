namespace PBStealth;

/// <summary>Customer-facing update notice page (dark card, orange accent).</summary>
internal sealed class UpdateForm : Form
{
    public bool ApplyRequested { get; private set; }

    UpdateForm(string version, string current, string notes)
    {
        CaptureGuard.Attach(this);
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        ShowInTaskbar = false;
        ClientSize = new Size(480, 340);
        BackColor = Color.FromArgb(16, 18, 24);
        DoubleBuffered = true;
        Opacity = 0.99;

        var accent = new Panel { Left = 0, Top = 0, Width = 480, Height = 4, BackColor = Color.FromArgb(255, 143, 31) };

        var icon = new Label
        {
            Text = "\u21E7", Left = 0, Top = 24, Width = 480, Height = 34,
            Font = new Font("Segoe UI Symbol", 18f), ForeColor = Color.FromArgb(255, 143, 31),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };

        var head = new Label
        {
            Text = I18n.L("มีอัปเดตใหม่", "Update available"),
            Left = 24, Top = 64, Width = 432, Height = 28,
            Font = new Font("Segoe UI Semibold", 13f), ForeColor = Color.White,
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };

        var body = new Label
        {
            Text = I18n.L("มีเวอร์ชันใหม่ v" + version + "\nเวอร์ชันปัจจุบัน v" + current + "\n\nต้องการอัปเดตตอนนี้หรือไม่?",
                          "New version v" + version + " is available.\nCurrent version: v" + current + "\n\nUpdate now?"),
            Left = 24, Top = 98, Width = 432, Height = 82,
            Font = new Font("Segoe UI", 9.5f), ForeColor = Color.FromArgb(184, 192, 208),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.TopCenter
        };

        var note = new Label
        {
            Text = string.IsNullOrWhiteSpace(notes) ? I18n.L("อัปเดตจะปิดโปรแกรมแล้วเปิดใหม่ให้อัตโนมัติ", "The app will restart automatically after updating.") : notes,
            Left = 24, Top = 186, Width = 432, Height = 46,
            Font = new Font("Segoe UI", 9f), ForeColor = Color.FromArgb(138, 147, 166),
            BackColor = Color.Transparent, TextAlign = ContentAlignment.MiddleCenter
        };

        var yes = new Button
        {
            Text = I18n.L("อัปเดตตอนนี้", "Update now"),
            Left = 24, Top = 238, Width = 432, Height = 36,
            FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(255, 143, 31),
            ForeColor = Color.FromArgb(20, 20, 24), Font = new Font("Segoe UI Semibold", 10f),
            Cursor = Cursors.Hand
        };
        yes.FlatAppearance.BorderSize = 0;
        yes.FlatAppearance.MouseOverBackColor = Color.FromArgb(255, 165, 70);
        yes.Click += (_, _) => { ApplyRequested = true; Close(); };

        var no = new Button
        {
            Text = I18n.L("ไว้ก่อน", "Later"),
            Left = 24, Top = 282, Width = 432, Height = 34,
            FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(35, 41, 54),
            ForeColor = Color.White, Font = new Font("Segoe UI", 9.5f), Cursor = Cursors.Hand
        };
        no.FlatAppearance.BorderSize = 0;
        no.FlatAppearance.MouseOverBackColor = Color.FromArgb(50, 58, 76);
        no.Click += (_, _) => { ApplyRequested = false; Close(); };

        Controls.AddRange(new Control[] { accent, icon, head, body, note, yes, no });
    }

    public static bool ShowUpdate(string version, string current, string notes)
    {
        using var f = new UpdateForm(version, current, notes);
        f.ShowDialog();
        return f.ApplyRequested;
    }
}

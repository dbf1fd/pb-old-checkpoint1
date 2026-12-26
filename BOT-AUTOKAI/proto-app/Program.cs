using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace BotAutokaiProto;

static class Program
{
    [STAThread]
    static void Main()
    {
        ApplicationConfiguration.Initialize();
        Application.Run(new MainForm());
    }
}

sealed class MainForm : Form
{
    readonly WebView2 _web = new WebView2 { Dock = DockStyle.Fill };
    string _uiDir = "";

    public MainForm()
    {
        Text = "BOT-AUTOKAI — UX/UI Prototype (Admin / Customer)";
        Width = 1460;
        Height = 920;
        MinimumSize = new Size(1024, 640);
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Color.FromArgb(8, 10, 15);

        _uiDir = Path.Combine(AppContext.BaseDirectory, "ui");
        if (!Directory.Exists(_uiDir))
            _uiDir = Path.GetFullPath(Path.Combine(AppContext.BaseDirectory, "..", "..", "..", "ui"));

        var bar = new ToolStrip
        {
            GripStyle = ToolStripGripStyle.Hidden,
            BackColor = Color.FromArgb(14, 17, 24),
            ForeColor = Color.FromArgb(233, 237, 245),
            RenderMode = ToolStripRenderMode.System,
            Padding = new Padding(8, 4, 8, 4),
            ImageScalingSize = new Size(16, 16)
        };
        bar.Items.Add(MakeBtn("Admin (Operator)", "uxui-admin.html"));
        bar.Items.Add(MakeBtn("Customer (Portal)", "uxui-customer.html"));
        bar.Items.Add(MakeBtn("Flow Diagrams", "uxui-flows.html"));
        bar.Items.Add(new ToolStripSeparator());
        var reload = new ToolStripButton("⟳ Reload") { ForeColor = Color.FromArgb(139, 148, 168) };
        reload.Click += (_, _) => _web.Reload();
        bar.Items.Add(reload);
        var ext = new ToolStripButton("↗ Open in browser") { ForeColor = Color.FromArgb(139, 148, 168) };
        ext.Click += (_, _) =>
        {
            try
            {
                var cur = _web.Source?.AbsolutePath?.TrimStart('/') ?? "uxui-admin.html";
                var p = Path.Combine(_uiDir, cur);
                if (File.Exists(p)) Process.Start(new ProcessStartInfo(p) { UseShellExecute = true });
            }
            catch { }
        };
        bar.Items.Add(ext);

        Controls.Add(_web);
        Controls.Add(bar);
    }

    ToolStripButton MakeBtn(string text, string file)
    {
        var b = new ToolStripButton(text)
        {
            ForeColor = Color.FromArgb(233, 237, 245),
            Font = new Font("Segoe UI", 9.5f, FontStyle.Bold)
        };
        b.Click += (_, _) => Navigate(file);
        return b;
    }

    void Navigate(string file)
    {
        if (_web.CoreWebView2 != null)
            _web.CoreWebView2.Navigate("https://bot.local/" + file);
        else
            _web.Source = new Uri("https://bot.local/" + file);
    }

    protected override async void OnShown(EventArgs e)
    {
        base.OnShown(e);
        try
        {
            var udf = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "BotAutokaiProto", "WebView2");
            var env = await CoreWebView2Environment.CreateAsync(null, udf);
            await _web.EnsureCoreWebView2Async(env);
            _web.CoreWebView2.SetVirtualHostNameToFolderMapping(
                "bot.local", _uiDir, CoreWebView2HostResourceAccessKind.Allow);
            _web.CoreWebView2.Settings.AreDevToolsEnabled = false;
            _web.CoreWebView2.Settings.AreDefaultContextMenusEnabled = false;
            _web.CoreWebView2.Settings.IsStatusBarEnabled = false;
            _web.CoreWebView2.Navigate("https://bot.local/uxui-admin.html");
        }
        catch (Exception ex)
        {
            MessageBox.Show("WebView2 init failed:\n" + ex.Message +
                "\n\nตรวจว่าเครื่องมี WebView2 Runtime (Evergreen) และโฟลเดอร์ ui/ อยู่ข้าง exe",
                "BOT-AUTOKAI Proto", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }
}

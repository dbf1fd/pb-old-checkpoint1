using System.Diagnostics;
using System.Drawing;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace PBStealth;

/// <summary>
/// Borderless fullscreen desktop window hosting the game in WebView2 (Microsoft Edge
/// Chromium engine) — same app-shell model as PBAdmin, with no browser tabs/address bar
/// and a dedicated user-data folder. Exposes a loopback CDP endpoint so the existing
/// GuardPatcher/Probe/Aim pipeline can attach without launching an external browser.
/// </summary>
internal sealed class GameHost : Form
{
    readonly WebView2 _web = new();
    readonly int _port;
    readonly string _profile;

    public bool Ready { get; private set; }
    public string InitError { get; private set; }
    public ManualResetEventSlim ReadySignal { get; } = new(false);

    public GameHost(int port, string profile)
    {
        _port = port;
        _profile = profile;
        Text = "YORUR5R5 Mobile";
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.Manual;
        Bounds = Screen.PrimaryScreen?.Bounds ?? new Rectangle(0, 0, 1920, 1080);
        BackColor = Color.Black;
        ShowInTaskbar = true;
        try { Icon = SystemIcons.Application; } catch { }

        _web.Dock = DockStyle.Fill;
        _web.DefaultBackgroundColor = Color.Black;
        Controls.Add(_web);
        Shown += async (_, _) => await InitAsync();
    }

    async Task InitAsync()
    {
        try
        {
            WindowMap.EmbeddedHost = Handle;
            Directory.CreateDirectory(_profile);
            string args =
                $"--remote-debugging-port={_port} --remote-allow-origins=* " +
                "--disable-blink-features=AutomationControlled " +
                "--ignore-gpu-blocklist --enable-gpu-rasterization --enable-zero-copy --enable-accelerated-2d-canvas " +
                "--disable-features=CalculateNativeWinOcclusion --disable-background-timer-throttling " +
                "--disable-renderer-backgrounding --disable-backgrounding-occluded-windows " +
                "--disable-gpu-vsync --disable-frame-rate-limit";
            var opts = new CoreWebView2EnvironmentOptions(args);
            var env = await CoreWebView2Environment.CreateAsync(null, _profile, opts);
            await _web.EnsureCoreWebView2Async(env);
            var core = _web.CoreWebView2;
            core.Settings.AreDevToolsEnabled = false;
            core.Settings.AreDefaultContextMenusEnabled = false;
            core.Settings.AreBrowserAcceleratorKeysEnabled = false;
            core.Settings.IsStatusBarEnabled = false;
            core.Settings.IsZoomControlEnabled = false;
            core.NewWindowRequested += (_, e) => { e.Handled = true; };
            core.Navigate("about:blank");
        }
        catch (Exception e)
        {
            InitError = e.Message;
        }
        finally
        {
            Ready = true;
            ReadySignal.Set();
        }
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        if (WindowMap.EmbeddedHost == Handle) WindowMap.EmbeddedHost = IntPtr.Zero;
        base.OnFormClosed(e);
    }
}

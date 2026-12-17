using System.Diagnostics;
using System.Net;
using System.Net.Sockets;
using PBStealth;

namespace PBAutoFarm;

internal static class Program
{
    [STAThread]
    static void Main()
    {
        ApplicationConfiguration.Initialize();
        Application.Run(new FarmForm());
    }
}

/// <summary>
/// Standalone PB AutoFarm window. Runs the CDP worker on a background thread,
/// re-attaches to an existing game browser if one is open, otherwise launches
/// Chrome/Brave/Edge with the shared PBStealth profile.
/// </summary>
sealed class FarmForm : Form
{
    const string GameUrl = "https://shootingpoint.xyz/";
    const int PortStart = 9222, PortEnd = 9240;
    static readonly string ProfileDir = Path.Combine(Path.GetTempPath(), "pbstealth-profile");

    CdpClient _cdp;
    int _port;
    Thread _worker;
    volatile bool _stop;
    volatile bool _reconnect;
    volatile bool _forceLaunch;
    bool _launchedOnce;

    Button _btnToggle, _btnConnect;
    Label _lblStatus, _lblConn;
    TextBox _txtLog;

    public FarmForm()
    {
        Text = "PB AutoFarm — ปั้มยศ";
        ClientSize = new Size(470, 350);
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Color.FromArgb(16, 19, 26);
        ForeColor = Color.White;
        Font = new Font("Segoe UI", 9f);

        _lblConn = new Label
        {
            Left = 14, Top = 12, Width = 442, Height = 20,
            ForeColor = Color.FromArgb(150, 160, 180),
            Text = "browser: ยังไม่เชื่อมต่อ"
        };
        _lblStatus = new Label
        {
            Left = 14, Top = 40, Width = 442, Height = 30,
            Font = new Font("Segoe UI Semibold", 13f),
            ForeColor = Color.FromArgb(120, 200, 255),
            Text = "พร้อม"
        };
        _btnToggle = new Button
        {
            Left = 14, Top = 78, Width = 442, Height = 46,
            Text = "▶ เริ่มปั้มยศ", FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(37, 99, 235), ForeColor = Color.White,
            Font = new Font("Segoe UI Semibold", 10.5f)
        };
        _btnToggle.FlatAppearance.BorderSize = 0;
        _btnToggle.Click += (_, _) =>
        {
            AutoFarm.On = !AutoFarm.On;
            if (!AutoFarm.On) AutoFarm.ResetState();
            UpdateToggle();
        };

        _btnConnect = new Button
        {
            Left = 14, Top = 134, Width = 220, Height = 32,
            Text = "เชื่อมต่อ / เปิดเกมใหม่", FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(40, 46, 60), ForeColor = Color.White
        };
        _btnConnect.FlatAppearance.BorderSize = 1;
        _btnConnect.FlatAppearance.BorderColor = Color.FromArgb(60, 70, 90);
        _btnConnect.Click += (_, _) => { _forceLaunch = true; CloseCdp(); };

        _txtLog = new TextBox
        {
            Left = 14, Top = 180, Width = 442, Height = 152,
            Multiline = true, ReadOnly = true, ScrollBars = ScrollBars.Vertical,
            BackColor = Color.FromArgb(10, 12, 18),
            ForeColor = Color.FromArgb(190, 200, 215),
            BorderStyle = BorderStyle.FixedSingle,
            Font = new Font("Consolas", 8.5f)
        };

        Controls.AddRange(new Control[] { _lblConn, _lblStatus, _btnToggle, _btnConnect, _txtLog });
        UpdateToggle();

        var ui = new System.Windows.Forms.Timer { Interval = 150 };
        ui.Tick += (_, _) =>
        {
            _lblStatus.Text = AutoFarm.On ? (string.IsNullOrEmpty(AutoFarm.StatusText) ? "กำลังเริ่ม..." : AutoFarm.StatusText) : "หยุดอยู่";
            bool conn = _cdp != null && _cdp.Connected;
            _lblConn.Text = "browser: " + (conn ? ("connected · port " + _port) : "ยังไม่เชื่อมต่อ");
        };
        ui.Start();

        _worker = new Thread(Worker) { IsBackground = true, Name = "pb-autofarm" };
        _worker.Start();

        FormClosing += (_, _) =>
        {
            _stop = true;
            AutoFarm.On = false;
            CloseCdp();
        };
    }

    void UpdateToggle()
    {
        _btnToggle.Text = AutoFarm.On ? "■ หยุดปั้มยศ" : "▶ เริ่มปั้มยศ";
        _btnToggle.BackColor = AutoFarm.On ? Color.FromArgb(160, 50, 55) : Color.FromArgb(37, 99, 235);
    }

    void CloseCdp()
    {
        var c = _cdp;
        _cdp = null;
        try { c?.Dispose(); } catch { }
    }

    void Worker()
    {
        while (!_stop)
        {
            if (_reconnect || _forceLaunch) { _reconnect = false; CloseCdp(); }

            if (_cdp == null || !_cdp.Connected)
            {
                bool attached = TryAttach();
                if (!attached && ((!_launchedOnce) || _forceLaunch || AutoFarm.On))
                {
                    _launchedOnce = true;
                    _forceLaunch = false;
                    LaunchBrowser();
                    Thread.Sleep(1300);
                    attached = TryAttach();
                }
                if (!attached) { Thread.Sleep(700); continue; }
            }

            try
            {
                var cdp = _cdp;
                AutoFarm.Tick(js => cdp.EvalAsync(js, 1500).GetAwaiter().GetResult(), cdp);
            }
            catch (Exception e)
            {
                Log("cdp: " + e.Message);
                CloseCdp();
            }
            Thread.Sleep(20);
        }
        CloseCdp();
    }

    bool TryAttach()
    {
        for (int p = PortStart; p <= PortEnd; p++)
        {
            List<CdpTarget> list;
            try { list = CdpClient.ListTargetsAsync(p, 300).GetAwaiter().GetResult(); }
            catch { continue; }
            if (list == null || list.Count == 0) continue;

            CdpTarget pick = list.FirstOrDefault(t => t.Type == "page" &&
                    ((t.Url ?? "").Contains("shootingpoint.xyz") ||
                     (t.Title ?? "").Contains("Point Blank", StringComparison.OrdinalIgnoreCase)));
            pick ??= list.FirstOrDefault(t => t.Type == "page" && !(t.Url ?? "").StartsWith("devtools://"));
            if (pick == null) continue;

            try
            {
                var c = new CdpClient();
                c.ConnectAsync(pick.WebSocketUrl).GetAwaiter().GetResult();
                if (!c.Connected) { c.Dispose(); continue; }
                _cdp = c; _port = p;
                Log("connected: port " + p + " · " + (pick.Title ?? pick.Url ?? "page"));
                if (string.IsNullOrEmpty(pick.Url) || pick.Url.StartsWith("about:"))
                {
                    try { c.CommandAsync("Page.navigate", new { url = GameUrl }, 4000).GetAwaiter().GetResult(); } catch { }
                }
                return true;
            }
            catch { }
        }
        return false;
    }

    void LaunchBrowser()
    {
        try
        {
            string exe = FindBrowser();
            if (exe == null) { Log("ไม่พบ Chrome/Brave/Edge"); return; }
            int port = PickFreePort();
            string args =
                $"--remote-debugging-port={port} --remote-allow-origins=* " +
                $"--user-data-dir=\"{ProfileDir}\" --no-first-run --no-default-browser-check " +
                "--disable-blink-features=AutomationControlled " +
                "--disable-session-crashed-bubble --hide-crash-restore-bubble --disable-restore-session-state " +
                $"--new-window \"{GameUrl}\"";
            Process.Start(new ProcessStartInfo { FileName = exe, Arguments = args, UseShellExecute = false });
            Log("launch: " + Path.GetFileName(exe) + " port " + port + " · profile pbstealth-profile");
        }
        catch (Exception e) { Log("launch: " + e.Message); }
    }

    static int PickFreePort()
    {
        for (int p = PortStart; p <= PortEnd; p++)
        {
            try
            {
                var l = new TcpListener(IPAddress.Loopback, p);
                l.Start(); l.Stop();
                return p;
            }
            catch { }
        }
        return PortStart;
    }

    static string FindBrowser()
    {
        string[] candidates =
        {
            @"C:\Program Files\Google\Chrome\Application\chrome.exe",
            @"C:\Program Files (x86)\Google\Chrome\Application\chrome.exe",
            @"C:\Program Files\BraveSoftware\Brave-Browser\Application\brave.exe",
            @"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
            @"C:\Program Files\Microsoft\Edge\Application\msedge.exe",
        };
        return candidates.FirstOrDefault(File.Exists);
    }

    void Log(string msg)
    {
        string line = DateTime.Now.ToString("HH:mm:ss") + "  " + msg + Environment.NewLine;
        try
        {
            if (IsHandleCreated && !IsDisposed)
                BeginInvoke((Action)(() =>
                {
                    if (_txtLog.IsDisposed) return;
                    if (_txtLog.TextLength > 12000) _txtLog.Text = _txtLog.Text[^6000..];
                    _txtLog.AppendText(line);
                }));
        }
        catch { }
    }
}

// BOT-AUTOKAI-Customer — standalone customer program (ASSISTED shooter screen).
// Own process, own WebView2 profile per customer. Customer can click/type in the game page directly,
// or edit saved login credentials here. Talks to BOT-AUTOKAI.exe over localhost HTTP.
// Zero-Injection: read-only Runtime.evaluate + trusted CDP Input only.
using System.Net;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;
using BotAutokai;
using Microsoft.Web.WebView2.Core;

namespace BotAutokaiCustomer;

static class Program
{
    [STAThread]
    static void Main(string[] args)
    {
        ApplicationConfiguration.Initialize();
        Application.Run(new CustomerForm());
    }
}

sealed class Cfg
{
    public string Customer { get; set; } = "";
    public string User { get; set; } = "";
    public string Pass { get; set; } = "";
    public bool AutoLogin { get; set; } = true;
}

sealed class CustomerForm : Form
{
    const string GameUrl = "https://shootingpoint.xyz/";
    const string MainUrl = "http://localhost:7765";
    const string BrowserArgs =
        "--disable-background-timer-throttling --disable-renderer-backgrounding --disable-backgrounding-occluded-windows " +
        "--disable-features=CalculateNativeWinOcclusion,msWebOOUI,msPdfOOUI --disable-extensions --disable-component-update " +
        "--no-first-run --no-default-browser-check --autoplay-policy=no-user-gesture-required --mute-audio " +
        "--disable-background-networking --js-flags=--max-old-space-size=256";

    static readonly string Dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "BOT-AUTOKAI", "customer");
    static string CfgPath => Path.Combine(Dir, "customer.json");

    readonly HttpClient _http = new() { Timeout = TimeSpan.FromSeconds(5) };
    readonly TextBox _customer = new() { Width = 140, Font = new Font("Segoe UI", 9f), PlaceholderText = "ชื่อลูกค้า" };
    readonly TextBox _user = new() { Width = 150, Font = new Font("Segoe UI", 9f), PlaceholderText = "username เกม" };
    readonly TextBox _pass = new() { Width = 130, Font = new Font("Segoe UI", 9f), UseSystemPasswordChar = true, PlaceholderText = "password" };
    readonly CheckBox _showPass = new() { Text = "แสดง", AutoSize = true, ForeColor = Color.FromArgb(150, 158, 176), Font = new Font("Segoe UI", 8.5f) };
    readonly CheckBox _auto = new() { Text = "auto login", AutoSize = true, Checked = true, ForeColor = Color.FromArgb(150, 158, 176), Font = new Font("Segoe UI", 8.5f) };
    readonly Button _save = new() { Text = "💾 บันทึกรหัส", AutoSize = true, Height = 26, FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(30, 36, 52), ForeColor = Color.FromArgb(232, 236, 244), Font = new Font("Segoe UI", 8.5f) };
    readonly Button _resumeAuto = new() { Text = "▶ auto", AutoSize = true, Height = 26, FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(30, 36, 52), ForeColor = Color.FromArgb(232, 236, 244), Font = new Font("Segoe UI", 8.5f) };
    readonly Label _status = new() { AutoSize = true, ForeColor = Color.FromArgb(140, 230, 170), Font = new Font("Segoe UI", 8.5f, FontStyle.Bold) };
    readonly Label _log = new() { Dock = DockStyle.Bottom, Height = 44, ForeColor = Color.FromArgb(150, 158, 176), Font = new Font("Segoe UI", 8f), Padding = new Padding(6, 2, 6, 2), BackColor = Color.FromArgb(17, 20, 27) };
    readonly Panel _host = new() { Dock = DockStyle.Fill, BackColor = Color.FromArgb(6, 8, 12) };
    readonly FlowLayoutPanel _pad = new() { Dock = DockStyle.Bottom, Height = 38, BackColor = Color.FromArgb(17, 20, 27), Padding = new Padding(4, 3, 4, 3) };
    readonly System.Windows.Forms.Timer _tick = new() { Interval = 500 };
    readonly System.Windows.Forms.Timer _sync = new() { Interval = 2000 };

    CoreWebView2Environment _env;
    CoreWebView2Controller _ctrl;
    CoreWebView2 _core;
    string _wvKey = "";
    HttpListener _srv;
    public int LocalPort { get; private set; }

    // actor state
    string _screen = "boot", _lastSig = "";
    bool _busy, _inRoom, _ready;
    DateTime _nextLoginAt = DateTime.MinValue, _autoPausedUntil = DateTime.MinValue, _nextNavAt = DateTime.MinValue,
             _nextJoinAt = DateTime.MinValue, _nextReadyAt = DateTime.MinValue, _nextDialogAt = DateTime.MinValue;
    string _readyMode = "always", _moveMode = "idle";
    Point _prReady = Point.Empty, _prStart = Point.Empty, _prChange = Point.Empty, _prLeave = Point.Empty, _prClose = Point.Empty, _prJoinBtn = Point.Empty;
    bool _prStartDis, _locked;
    int _vw = 854, _vh = 480;
    Point _prCanvas = Point.Empty;
    DateTime _nextLockAt = DateTime.MinValue;
    bool _lockByBot;
    int _lookX = 0, _lookY = 0;
    // order info (from main)
    string _ordId = "", _ordState = "", _roomName = "", _roomPw = "";
    bool _orderActive;
    int _leftSec;
    DateTime _lastReg = DateTime.MinValue;

    public CustomerForm()
    {
        Text = "BOT-AUTOKAI — โปรแกรมลูกค้า (ASSISTED)";
        Width = 1120; Height = 780;
        MinimumSize = new Size(760, 520);
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Color.FromArgb(11, 13, 18);
        ForeColor = Color.FromArgb(232, 236, 244);
        Font = new Font("Segoe UI", 9f);

        var top = new FlowLayoutPanel { Dock = DockStyle.Top, Height = 36, BackColor = Color.FromArgb(17, 20, 27), Padding = new Padding(6, 5, 6, 2), WrapContents = false };
        top.Controls.Add(Lbl("ลูกค้า", 9f)); top.Controls.Add(_customer);
        top.Controls.Add(Lbl("user", 9f)); top.Controls.Add(_user);
        top.Controls.Add(Lbl("pass", 9f)); top.Controls.Add(_pass);
        top.Controls.Add(_showPass); top.Controls.Add(_auto); top.Controls.Add(_save); top.Controls.Add(_resumeAuto);
        var statusRow = new Panel { Dock = DockStyle.Top, Height = 24, BackColor = Color.FromArgb(22, 27, 40) };
        _status.Location = new Point(8, 4);
        statusRow.Controls.Add(_status);
        _status.Text = "เริ่ม...";

        // manual pad: hold W/A/S/D, fire, bomb, stop, ready
        Button Pad(string t, string tip) { var b = new Button { Text = t, AutoSize = false, Width = 54, Height = 28, FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(30, 36, 52), ForeColor = Color.FromArgb(232, 236, 244), Margin = new Padding(3, 0, 3, 0), Font = new Font("Segoe UI", 8.5f), TabStop = false }; b.GotFocus += (_, _) => FocusGame(); var tt = new ToolTip(); tt.SetToolTip(b, tip); _pad.Controls.Add(b); return b; }
        Hold(Pad("▲ W", "เดินหน้า (กดค้าง)"), "KeyW");
        Hold(Pad("◀ A", "ซ้าย (กดค้าง)"), "KeyA");
        Hold(Pad("▼ S", "ถอย (กดค้าง)"), "KeyS");
        Hold(Pad("▶ D", "ขวา (กดค้าง)"), "KeyD");
        Pad("🔥 ยิง", "ยิงชุด (#FR)").Click += async (_, _) => await ExecCmdAsync("FR");
        Pad("💣 ระเบิด", "ปาระเบิด (#BM)").Click += async (_, _) => await ExecCmdAsync("BM");
        Pad("■ หยุด", "ปล่อยปุ่มทั้งหมด (#M)").Click += async (_, _) => await ExecCmdAsync("M");
        Pad("✅ พร้อม", "กดพร้อม").Click += async (_, _) => { _readyMode = "always"; await ClickReadyAsync(); };
        var lookL = Pad("⟲ หัน", "หันซ้าย (กดค้าง)");
        var lookR = Pad("⟳ หัน", "หันขวา (กดค้าง)");
        bool lHeld = false, rHeld = false;
        lookL.MouseDown += (_, _) => { lHeld = true; _ = LookLoopAsync(() => lHeld, -14); };
        lookL.MouseUp += (_, _) => lHeld = false;
        lookL.MouseLeave += (_, _) => lHeld = false;
        lookR.MouseDown += (_, _) => { rHeld = true; _ = LookLoopAsync(() => rHeld, 14); };
        lookR.MouseUp += (_, _) => rHeld = false;
        lookR.MouseLeave += (_, _) => rHeld = false;
        _pad.Controls.Add(new Label { Text = "   คลิก/พิมพ์ในหน้าเกมแก้รหัสเองได้ · auto-login หยุด 60 วิ ถ้าโฟกัสช่องกรอก", AutoSize = true, ForeColor = Color.FromArgb(140, 148, 168), Font = new Font("Segoe UI", 8f), Margin = new Padding(8, 7, 0, 0) });

        Controls.Add(_host);
        Controls.Add(_pad);
        Controls.Add(_log);
        Controls.Add(statusRow);
        Controls.Add(top);

        LoadConfig();
        _showPass.CheckedChanged += (_, _) => _pass.UseSystemPasswordChar = !_showPass.Checked;
        _save.Click += async (_, _) => await SaveCredsAsync(true);
        _resumeAuto.Click += (_, _) => { _autoPausedUntil = DateTime.MinValue; Say("auto-login กลับมาทำงาน"); };

        _tick.Tick += async (_, _) => await ActorTick();
        _sync.Tick += async (_, _) => await SyncTick();

        Shown += async (_, _) =>
        {
            Say("กำลังเริ่ม...");
            await EnsureWebViewAsync();
            StartLocalServer();
            await RegisterAsync();
            _tick.Start();
            _sync.Start();
        };
        FormClosing += (_, _) =>
        {
            try { _srv?.Stop(); } catch { }
            try { _ctrl?.Close(); } catch { }
        };
    }

    static Label Lbl(string t, float sz) => new() { Text = t, AutoSize = true, ForeColor = Color.FromArgb(150, 158, 176), Font = new Font("Segoe UI", sz), Margin = new Padding(6, 6, 2, 0) };

    void Hold(Button b, string code)
    {
        b.MouseDown += async (_, _) => { FocusGame(); await RawKeyAsync(code, true); };
        b.MouseUp += async (_, _) => { await RawKeyAsync(code, false); FocusGame(); };
        b.MouseLeave += async (_, _) => await RawKeyAsync(code, false);
    }

    // pad buttons must not steal keyboard/pointer-lock focus from the game WebView2
    void FocusGame()
    {
        try { _ctrl?.MoveFocus(CoreWebView2MoveFocusReason.Programmatic); } catch { }
    }

    void Say(string t)
    {
        if (InvokeRequired) { BeginInvoke(new Action(() => Say(t))); return; }
        _log.Text = DateTime.Now.ToString("HH:mm:ss") + " " + t;
    }

    // ---------- config ----------

    void LoadConfig()
    {
        try
        {
            if (File.Exists(CfgPath))
            {
                var c = JsonSerializer.Deserialize<Cfg>(File.ReadAllText(CfgPath, Encoding.UTF8)) ?? new Cfg();
                _customer.Text = c.Customer; _user.Text = c.User; _pass.Text = c.Pass; _auto.Checked = c.AutoLogin;
            }
        }
        catch { }
        if (_customer.Text.Trim().Length == 0) _customer.Text = "ลูกค้า-" + Random.Shared.Next(100, 999);
    }

    Cfg CurrentCfg() => new() { Customer = _customer.Text.Trim(), User = _user.Text.Trim(), Pass = _pass.Text, AutoLogin = _auto.Checked };

    void SaveLocal()
    {
        try { Directory.CreateDirectory(Dir); File.WriteAllText(CfgPath, JsonSerializer.Serialize(CurrentCfg(), new JsonSerializerOptions { WriteIndented = true }), Encoding.UTF8); } catch { }
    }

    async Task SaveCredsAsync(bool push)
    {
        SaveLocal();
        var c = CurrentCfg();
        if (push && c.Customer.Length > 0)
        {
            await PostMain("/api/shooter/creds", new { customer = c.Customer, user = c.User, pass = c.Pass });
            await RegisterAsync();
        }
        await EnsureWebViewAsync();
        Say("บันทึกรหัสแล้ว: " + c.Customer + " / " + c.User);
    }

    static string ProfileKey(string name)
    {
        var sb = new StringBuilder();
        foreach (var ch in name) sb.Append((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9') || ch == '-' || ch == '_' ? ch : '_');
        var ascii = sb.ToString().Trim('_');
        if (ascii.Length == 0 || ascii.Length > 24) ascii = "c";
        var hash = Convert.ToHexString(System.Security.Cryptography.SHA256.HashData(Encoding.UTF8.GetBytes(name))).Substring(0, 8).ToLowerInvariant();
        return $"c-{ascii}-{hash}";
    }

    async Task EnsureWebViewAsync()
    {
        var key = ProfileKey(CurrentCfg().Customer);
        if (_core != null && _wvKey == key) return;
        try { _ctrl?.Close(); } catch { }
        _ctrl = null; _core = null; _wvKey = key;
        var udf = Path.Combine(Dir, "wv2-" + key);
        Directory.CreateDirectory(udf);
        _env = await CoreWebView2Environment.CreateAsync(null, udf, new CoreWebView2EnvironmentOptions(BrowserArgs));
        _host.CreateControl();
        _ctrl = await _env.CreateCoreWebView2ControllerAsync(_host.Handle);
        _ctrl.IsVisible = true;
        _ctrl.Bounds = new Rectangle(0, 0, Math.Max(1, _host.ClientSize.Width), Math.Max(1, _host.ClientSize.Height));
        _ctrl.ZoomFactor = Math.Min((double)_host.ClientSize.Width / 960.0, (double)_host.ClientSize.Height / 540.0);
        if (_ctrl.ZoomFactor < 0.2) _ctrl.ZoomFactor = 0.2;
        _core = _ctrl.CoreWebView2;
        _core.Settings.AreDevToolsEnabled = false;
        _core.Settings.AreDefaultContextMenusEnabled = false;
        _core.Settings.IsStatusBarEnabled = false;
        _core.ProcessFailed += (_, _) => { try { BeginInvoke(new Action(() => _core?.Reload())); } catch { } };
        // manual editing is detected via document.activeElement inside LoginProbeJs (input focused -> pause auto-login 60s)
        _host.Resize += (_, _) => { try { if (_ctrl != null) _ctrl.Bounds = new Rectangle(0, 0, Math.Max(1, _host.ClientSize.Width), Math.Max(1, _host.ClientSize.Height)); } catch { } };
        _core.Navigate(GameUrl);
        await Task.CompletedTask;
    }

    // ---------- main exe communication ----------

    async Task PostMain(string path, object body)
    {
        try
        {
            using var content = new StringContent(JsonSerializer.Serialize(body), Encoding.UTF8, "application/json");
            using var r = await _http.PostAsync(MainUrl + path, content);
        }
        catch { }
    }

    async Task RegisterAsync()
    {
        var c = CurrentCfg();
        if (c.Customer.Length == 0 || LocalPort == 0) return;
        await PostMain("/api/shooter/register", new { customer = c.Customer, user = c.User, pass = c.Pass, port = LocalPort, name = c.Customer });
        _lastReg = DateTime.Now;
    }

    async Task SyncTick()
    {
        if (_busy) return;
        _busy = true;
        try
        {
            await EnsureWebViewAsync();
            await RegisterAsync();
            await PostMain("/api/shooter/heartbeat", new { customer = CurrentCfg().Customer, port = LocalPort });
            using var res = await _http.GetAsync(MainUrl + "/api/state");
            var raw = await res.Content.ReadAsStringAsync();
            using var doc = JsonDocument.Parse(raw);
            var name = CurrentCfg().Customer;
            string oid = "", ostate = "", rn = "", rp = "";
            int left = 0;
            if (doc.RootElement.TryGetProperty("orders", out var arr) && arr.ValueKind == JsonValueKind.Array)
            {
                foreach (var o in arr.EnumerateArray())
                {
                    string S(string k) => o.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";
                    if (!string.Equals(S("mode"), "ASSISTED", StringComparison.OrdinalIgnoreCase)) continue;
                    if (!string.Equals(S("customer"), name, StringComparison.OrdinalIgnoreCase)) continue;
                    var st = S("state");
                    if (st != "PROVISIONING" && st != "ACTIVE" && st != "RECONNECTING") continue;
                    oid = S("id"); ostate = st; rn = S("roomName"); rp = S("roomPw");
                    if (o.TryGetProperty("leftSec", out var lv) && lv.ValueKind == JsonValueKind.Number) left = lv.GetInt32();
                    break;
                }
            }
            _ordId = oid; _ordState = ostate; _leftSec = left;
            if (oid.Length > 0) { _orderActive = true; _roomName = rn; _roomPw = rp; }
            else _orderActive = false;
            UpdateStatus();
        }
        catch { }
        finally { _busy = false; }
    }

    void UpdateStatus()
    {
        if (InvokeRequired) { BeginInvoke(new Action(UpdateStatus)); return; }
        var ord = _orderActive
            ? $"ออเดอร์ {_ordId} · {_ordState} · ห้อง {_roomName} / {_roomPw} · เหลือ {Math.Max(0, _leftSec) / 60}:{Math.Max(0, _leftSec) % 60:00}"
            : "ไม่มีออเดอร์ ASSISTED — รอลูกค้าจองผ่าน /customer";
        var pause = DateTime.Now < _autoPausedUntil ? " · auto-login หยุด" : "";
        var sig = $"{ord} | {_screen}{(_inRoom ? " in-room" : "")} | {(_ready ? "ready " : "")}{_readyMode}{pause}";
        if (sig == _lastSig) return;
        _lastSig = sig;
        _status.Text = $"{ord}  ·  จอ: {_screen}{pause}";
    }

    // ---------- local HTTP API for main exe ----------

    void StartLocalServer()
    {
        for (int port = 7766; port < 7790 && _srv == null; port++)
        {
            try
            {
                var l = new HttpListener();
                l.Prefixes.Add($"http://127.0.0.1:{port}/");
                l.Start();
                _srv = l; LocalPort = port;
            }
            catch { }
        }
        if (_srv == null) { Say("เปิด local API ไม่ได้ (พอร์ต 7766-7789 ถูกใช้)"); return; }
        _ = Task.Run(async () =>
        {
            while (_srv != null && _srv.IsListening)
            {
                HttpListenerContext ctx;
                try { ctx = await _srv.GetContextAsync(); } catch { break; }
                _ = Task.Run(() => HandleLocal(ctx));
            }
        });
        Say("local API: http://127.0.0.1:" + LocalPort);
    }

    void Respond(HttpListenerContext ctx, int code, byte[] buf, string type)
    {
        try { ctx.Response.StatusCode = code; ctx.Response.ContentType = type; ctx.Response.ContentLength64 = buf.Length; ctx.Response.OutputStream.Write(buf, 0, buf.Length); ctx.Response.Close(); } catch { }
    }

    async Task HandleLocal(HttpListenerContext ctx)
    {
        try
        {
            var path = ctx.Request.Url.AbsolutePath;
            var method = ctx.Request.HttpMethod;
            string body = "";
            if (method == "POST")
            {
                using var sr = new StreamReader(ctx.Request.InputStream, Encoding.UTF8);
                body = await sr.ReadToEndAsync();
            }
            if (method == "GET" && path == "/shot")
            {
                var png = await (Task<byte[]>)Invoke(new Func<Task<byte[]>>(CapturePngAsync));
                if (png == null || png.Length == 0) { Respond(ctx, 503, Encoding.UTF8.GetBytes("{}"), "application/json"); return; }
                Respond(ctx, 200, png, "image/png");
                return;
            }
            if (method == "GET" && path == "/state")
            {
                var c = CurrentCfg();
                var json = JsonSerializer.Serialize(new { customer = c.Customer, screen = _screen, me = "", inRoom = _inRoom, ready = _ready, readyMode = _readyMode, moveMode = _moveMode, autoLogin = c.AutoLogin, paused = DateTime.Now < _autoPausedUntil, orderId = _ordId, port = LocalPort });
                Respond(ctx, 200, Encoding.UTF8.GetBytes(json), "application/json; charset=utf-8");
                return;
            }
            if (method == "POST" && path == "/input")
            {
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                var r = doc.RootElement;
                string type = r.TryGetProperty("type", out var tv) ? tv.GetString() ?? "" : "";
                string code = r.TryGetProperty("code", out var cv) ? cv.GetString() ?? "" : "";
                bool down = r.TryGetProperty("down", out var dv) && dv.ValueKind == JsonValueKind.True;
                int dx = r.TryGetProperty("dx", out var dxv) && dxv.ValueKind == JsonValueKind.Number ? dxv.GetInt32() : 0;
                int dy = r.TryGetProperty("dy", out var dyv) && dyv.ValueKind == JsonValueKind.Number ? dyv.GetInt32() : 0;
                if (type == "key") BeginInvoke(new Action(async () => await RawKeyAsync(code, down)));
                else if (type == "fire") BeginInvoke(new Action(async () => await ExecCmdAsync("FR")));
                else if (type == "bomb") BeginInvoke(new Action(async () => await ExecCmdAsync("BM")));
                else if (type == "stop") BeginInvoke(new Action(async () => await ExecCmdAsync("M")));
                else if (type == "look") BeginInvoke(new Action(async () => await LookAsync(dx, dy)));
                else if (type == "unlock") BeginInvoke(new Action(async () => await ReleaseLockAsync()));
                Respond(ctx, 200, Encoding.UTF8.GetBytes("{\"ok\":true}"), "application/json");
                return;
            }
            if (method == "POST" && path == "/cmd")
            {
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                string cmd = doc.RootElement.TryGetProperty("cmd", out var cv) ? cv.GetString() ?? "" : "";
                cmd = cmd.Trim().TrimStart('#').ToUpperInvariant();
                if (Regex.IsMatch(cmd, @"^(BM|FR|W|E|R|S|Y|D|A|M)$")) BeginInvoke(new Action(async () => await ExecCmdAsync(cmd)));
                Respond(ctx, 200, Encoding.UTF8.GetBytes("{\"ok\":true,\"cmd\":\"" + cmd + "\"}"), "application/json");
                return;
            }
            if (method == "POST" && path == "/order")
            {
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                var r = doc.RootElement;
                string act = r.TryGetProperty("action", out var av) ? av.GetString() ?? "" : "";
                string oid = r.TryGetProperty("orderId", out var ov) ? ov.GetString() ?? "" : "";
                string rn = r.TryGetProperty("roomName", out var rv) ? rv.GetString() ?? "" : "";
                string rp = r.TryGetProperty("roomPw", out var pv) ? pv.GetString() ?? "" : "";
                BeginInvoke(new Action(() =>
                {
                    if (act == "join") { _ordId = oid; _roomName = rn; _roomPw = rp; _orderActive = true; _ordState = "PROVISIONING"; _nextJoinAt = DateTime.MinValue; Say($"ได้รับคำสั่ง join ห้อง {rn} / {rp}"); }
                    else if (act == "leave") { _orderActive = false; Say("ได้รับคำสั่ง leave ห้อง"); _ = ExecCmdAsync("E"); }
                    UpdateStatus();
                }));
                Respond(ctx, 200, Encoding.UTF8.GetBytes("{\"ok\":true}"), "application/json");
                return;
            }
            if (method == "POST" && path == "/creds")
            {
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                var r = doc.RootElement;
                string u = r.TryGetProperty("user", out var uv) ? uv.GetString() ?? "" : "";
                string p = r.TryGetProperty("pass", out var pv2) ? pv2.GetString() ?? "" : "";
                BeginInvoke(new Action(() => { if (u.Length > 0) _user.Text = u; _pass.Text = p; SaveLocal(); Say("main ส่งรหัสใหม่มา — อัปเดตช่องแล้ว"); }));
                Respond(ctx, 200, Encoding.UTF8.GetBytes("{\"ok\":true}"), "application/json");
                return;
            }
            Respond(ctx, 404, Encoding.UTF8.GetBytes("{\"error\":\"not found\"}"), "application/json");
        }
        catch (Exception ex) { try { Respond(ctx, 500, Encoding.UTF8.GetBytes("{\"error\":\"" + ex.Message.Replace("\"", "'") + "\"}"), "application/json"); } catch { } }
    }

    async Task<byte[]> CapturePngAsync()
    {
        if (_core == null) return Array.Empty<byte>();
        try { using var ms = new MemoryStream(); await _core.CapturePreviewAsync(CoreWebView2CapturePreviewImageFormat.Png, ms); return ms.ToArray(); }
        catch { return Array.Empty<byte>(); }
    }

    // ---------- actor: probe + step ----------

    async Task ActorTick()
    {
        if (_core == null || _busy) return;
        _busy = true;
        try
        {
            var p = await EvalJsonAsync(BotJs.ProbeAllJs.Replace("ME_JSON", JsonSerializer.Serialize(CurrentCfg().User)));
            if (p == null) return;
            ApplyProbe(p.Value);

            if (_screen == "login")
            {
                if (_auto.Checked && DateTime.Now >= _autoPausedUntil && DateTime.Now >= _nextLoginAt) await AutoLoginAsync();
                return;
            }
            if (_screen == "create_dialog")
            {
                if (DateTime.Now >= _nextDialogAt)
                {
                    _nextDialogAt = DateTime.Now.AddSeconds(3);
                    if (_prClose != Point.Empty) await CdpClick(_prClose.X, _prClose.Y);
                    else await DoKeyAsync("Escape", "Escape", 27, 0);
                }
                return;
            }
            if (_screen == "server")
            {
                if (!_inRoom && DateTime.Now >= _nextNavAt)
                {
                    _nextNavAt = DateTime.Now.AddMilliseconds(1500);
                    await GotoLobbyAsync();
                }
                return;
            }
            if (_screen == "channel")
            {
                if (DateTime.Now >= _nextNavAt)
                {
                    _nextNavAt = DateTime.Now.AddMilliseconds(1500);
                    await GotoLobbyAsync();
                }
                return;
            }
            if (_screen == "lobby")
            {
                if (_orderActive && _roomName.Length > 0 && DateTime.Now >= _nextJoinAt)
                {
                    _nextJoinAt = DateTime.Now.AddSeconds(5);
                    Say("กำลัง join ห้อง " + _roomName);
                    bool ok = await JoinRoomAsync(_roomName, _roomPw);
                    Say(ok ? "เข้าห้องแล้ว: " + _roomName : "join ไม่สำเร็จ — ลองใหม่");
                    await RefreshProbe();
                }
                return;
            }
            if (_screen == "room")
            {
                if (!_orderActive && _prLeave != Point.Empty && DateTime.Now >= _nextDialogAt)
                {
                    _nextDialogAt = DateTime.Now.AddSeconds(3);
                    await CdpClick(_prLeave.X, _prLeave.Y);
                    return;
                }
                if (_readyMode != "never" && !_ready && DateTime.Now >= _nextReadyAt)
                {
                    _nextReadyAt = DateTime.Now.AddSeconds(3);
                    await ClickReadyAsync();
                }
                return;
            }
            // idle in match: NEVER grab the pointer here — lock only around an actual command, then release
        }
        catch { }
        finally { _busy = false; UpdateStatus(); }
    }

    void ApplyProbe(JsonElement r)
    {
        string S(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";
        bool B(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.True;
        int I(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt32() : 0;
        Point P(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Object ? new Point(v.GetProperty("x").GetInt32(), v.GetProperty("y").GetInt32()) : Point.Empty;
        _screen = S("screen"); if (_screen.Length == 0) _screen = "unknown";
        _inRoom = _screen == "room";
        _ready = B("ready");
        var wasLocked = _locked;
        _locked = B("locked");
        if (_locked != wasLocked) { _lookX = _vw / 2; _lookY = _vh / 2; }
        _prCanvas = P("canvasC");
        _prStart = P("start"); _prStartDis = B("startDis"); _prReady = P("readyBtn");
        _prChange = P("change"); _prLeave = P("leave"); _prClose = P("close");
        var vw = I("vw"); if (vw > 0) _vw = vw;
        var vh = I("vh"); if (vh > 0) _vh = vh;
    }

    async Task RefreshProbe()
    {
        var p = await EvalJsonAsync(BotJs.ProbeAllJs.Replace("ME_JSON", JsonSerializer.Serialize(CurrentCfg().User)));
        if (p != null) ApplyProbe(p.Value);
    }

    // ---------- commands (same semantics as BOT-AUTOKAI BotFlow) ----------

    async Task ExecCmdAsync(string cmd)
    {
        cmd = (cmd ?? "").Trim().TrimStart('#').ToUpperInvariant();
        FocusGame();
        switch (cmd)
        {
            case "FR": if (_screen == "match") { await EnsureLockedAsync(true); try { await FireJitterAsync(); } finally { await ReleaseLockAsync(); } } break;
            case "D": _moveMode = "right"; if (_screen == "match") await StrafeAsync("d", "KeyD", 68); break;
            case "A": _moveMode = "left"; if (_screen == "match") await StrafeAsync("a", "KeyA", 65); break;
            case "M": _moveMode = "idle"; if (_screen == "match") await ReleaseMoveKeysAsync(); break;
            case "BM": if (_screen == "match") { await EnsureLockedAsync(true); try { await DoKeyAsync("g", "KeyG", 71, 70); } finally { await ReleaseLockAsync(); } } break;
            case "R": _readyMode = "random"; break;
            case "S": _readyMode = "always"; break;
            case "Y": _readyMode = "never"; break;
            case "W": if (_prChange != Point.Empty) { await CdpClick(_prChange.X, _prChange.Y); await Task.Delay(400); } break;
            case "E": if (_prLeave != Point.Empty) await CdpClick(_prLeave.X, _prLeave.Y); else await ClickSelectorAsync("[data-name=rrLeave]", 1200); _orderActive = false; break;
        }
        UpdateStatus();
    }

    async Task ClickReadyAsync()
    {
        if (_prReady != Point.Empty) await CdpClick(_prReady.X, _prReady.Y);
        else if (_prStart != Point.Empty && !_prStartDis) await CdpClick(_prStart.X, _prStart.Y);
        else return;
        await Task.Delay(450);
        await RefreshProbe();
    }

    // ---------- navigation ----------

    async Task<bool> GotoLobbyAsync()
    {
        if (_screen == "server")
        {
            bool sv = await ClickRowByTextAsync("[data-name=ssServerSlot1],[data-name=ssServerSlot2],[data-name=ssServerSlot3]", @"GLOBAL\s*001|001", 2500)
                      || await ClickSelectorAsync("[data-name=ssServerSlot1]", 1500);
            if (sv) await Task.Delay(400);
            await ClickSelectorAsync("[data-name=ssServer_Enter]", 2500);
            await Task.Delay(1400);
            return false;
        }
        if (_screen == "channel")
        {
            bool ch = await ClickRowByTextAsync("[data-name=ssSlot1],[data-name=ssSlot2],[data-name=ssSlot3],[data-name=ssSlot4]", @"EXP\s*FARM|EXPFARM", 3000)
                      || await ClickSelectorAsync("[data-name=ssSlot2]", 1500);
            if (ch) await Task.Delay(400);
            await ClickSelectorAsync("[data-name=ssEnter]", 2500);
            await Task.Delay(1600);
            await RefreshProbe();
            return _screen == "lobby";
        }
        return _screen == "lobby";
    }

    async Task<bool> JoinRoomAsync(string roomName, string pw)
    {
        if (_core == null) return false;
        try
        {
            var sjs = """
(function(){try{var e=document.querySelector('input[name=lbRoomSearch], input[name=lobbyRoomSearch]');if(!e)return 'null';var b=e.getBoundingClientRect();if(b.width<1||b.height<1)return 'null';e.scrollIntoView({block:'center',behavior:'instant'});b=e.getBoundingClientRect();return JSON.stringify({x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)});}catch(x){return 'null';}})()
""";
            var sr = await EvalJsonAsync(sjs);
            if (sr != null && sr.Value.TryGetProperty("x", out var sx))
            {
                await CdpClick(sx.GetInt32(), sr.Value.GetProperty("y").GetInt32());
                await Task.Delay(200);
                await ClearByKeysAsync();
                await TypeTextAsync(roomName, 25);
                await Task.Delay(1000);
            }
            var rjs = """
(function(){try{
  var name=NAME_JSON;
  function vis(e){var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}
  var els=[].slice.call(document.querySelectorAll('[data-name^="lbSlot"]:not([data-name$="Idx"]):not([data-name$="Mode"]):not([data-name$="Map"]):not([data-name$="Title"]):not([data-name$="State"]):not([data-name$="Person"])')).filter(vis);
  var pick=null;
  for(var i=0;i<els.length;i++){ if((els[i].innerText||'').indexOf(name)>=0){pick=els[i];break;} }
  if(!pick) return 'null';
  pick.scrollIntoView({block:'center',behavior:'instant'});
  var b=pick.getBoundingClientRect();
  return JSON.stringify({x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)});
}catch(x){return 'null';}})()
""".Replace("NAME_JSON", JsonSerializer.Serialize(roomName));
            JsonElement? rr = null;
            var until = DateTime.Now.AddSeconds(8);
            do
            {
                rr = await EvalJsonAsync(rjs);
                if (rr != null && rr.Value.TryGetProperty("x", out _)) break;
                await Task.Delay(500);
            } while (DateTime.Now < until);
            if (rr == null || !rr.Value.TryGetProperty("x", out var rx)) return false;
            await CdpClick(rx.GetInt32(), rr.Value.GetProperty("y").GetInt32());
            await Task.Delay(600);
            bool joined = await ClickSelectorAsync("[data-name=lbEnter]", 3000) || await ClickSelectorAsync("[data-act=join]", 1500);
            if (!joined) return false;
            await Task.Delay(1300);
            if (!string.IsNullOrEmpty(pw))
            {
                var pjs = """
(function(){try{function vis(e){var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}var pw=[].slice.call(document.querySelectorAll('input[type=password]')).filter(vis)[0];if(!pw)return 'null';var b=pw.getBoundingClientRect();return JSON.stringify({x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)});}catch(x){return 'null';}})()
""";
                var pr = await EvalJsonAsync(pjs);
                if (pr != null && pr.Value.TryGetProperty("x", out var px))
                {
                    await CdpClick(px.GetInt32(), pr.Value.GetProperty("y").GetInt32());
                    await Task.Delay(200);
                    await ClearByKeysAsync();
                    await TypeTextAsync(pw, 30);
                    await Task.Delay(300);
                    if (!await ClickSelectorAsync("[data-save]", 1200)) await DoKeyAsync("Enter", "Enter", 13, 0);
                }
            }
            var u2 = DateTime.Now.AddSeconds(6);
            while (DateTime.Now < u2) { await Task.Delay(300); if (await ElemAsync("[data-name=rrRoomWin]")) { await Task.Delay(400); await RefreshProbe(); return true; } }
            return false;
        }
        catch { return false; }
    }

    // ---------- DOM helpers (read-only eval + CDP Input) ----------

    async Task<JsonElement?> EvalJsonAsync(string js)
    {
        if (_core == null) return null;
        try
        {
            var payload = JsonSerializer.Serialize(new { expression = js, returnByValue = true });
            var raw = await _core.CallDevToolsProtocolMethodAsync("Runtime.evaluate", payload);
            using var doc = JsonDocument.Parse(raw);
            if (!doc.RootElement.TryGetProperty("result", out var rr) || !rr.TryGetProperty("value", out var v)) return null;
            if (v.ValueKind == JsonValueKind.String)
            {
                var s = v.GetString();
                if (string.IsNullOrEmpty(s)) return null;
                using var d2 = JsonDocument.Parse(s);
                return d2.RootElement.Clone();
            }
            return v.Clone();
        }
        catch { return null; }
    }

    async Task CdpClick(int x, int y)
    {
        if (_core == null) return;
        foreach (var t in new[] { "mousePressed", "mouseReleased" })
        {
            await _core.CallDevToolsProtocolMethodAsync("Input.dispatchMouseEvent", JsonSerializer.Serialize(new { type = t, x, y, button = "left", clickCount = 1 }));
            await Task.Delay(60);
        }
    }

    async Task DoKeyDownAsync(string key, string code, int vk)
    {
        if (_core == null) return;
        await _core.CallDevToolsProtocolMethodAsync("Input.dispatchKeyEvent", JsonSerializer.Serialize(new { type = "rawKeyDown", key, code, windowsVirtualKeyCode = vk }));
    }

    async Task DoKeyUpAsync(string key, string code, int vk)
    {
        if (_core == null) return;
        await _core.CallDevToolsProtocolMethodAsync("Input.dispatchKeyEvent", JsonSerializer.Serialize(new { type = "keyUp", key, code, windowsVirtualKeyCode = vk }));
    }

    async Task DoKeyAsync(string key, string code, int vk, int holdMs)
    {
        await DoKeyDownAsync(key, code, vk);
        if (holdMs > 0) await Task.Delay(holdMs);
        await DoKeyUpAsync(key, code, vk);
    }

    static readonly Dictionary<string, (string key, int vk)> KeyMap = new()
    {
        ["KeyW"] = ("w", 87), ["KeyA"] = ("a", 65), ["KeyS"] = ("s", 83), ["KeyD"] = ("d", 68),
        ["Space"] = (" ", 32), ["ShiftLeft"] = ("Shift", 16), ["ControlLeft"] = ("Control", 17),
        ["KeyR"] = ("r", 82), ["KeyG"] = ("g", 71), ["KeyE"] = ("e", 69), ["KeyF"] = ("f", 70),
        ["KeyQ"] = ("q", 81), ["Digit1"] = ("1", 49), ["Digit2"] = ("2", 50), ["Digit3"] = ("3", 51),
        ["Tab"] = ("Tab", 9), ["Escape"] = ("Escape", 27), ["Enter"] = ("Enter", 13), ["KeyB"] = ("b", 66)
    };

    async Task RawKeyAsync(string code, bool down)
    {
        if (_core == null || !KeyMap.TryGetValue(code ?? "", out var k)) return;
        if (down) await DoKeyDownAsync(k.key, code, k.vk); else await DoKeyUpAsync(k.key, code, k.vk);
    }

    async Task StrafeAsync(string key, string code, int vk)
    {
        await DoKeyDownAsync(key, code, vk);
        await Task.Delay(450 + Random.Shared.Next(0, 300));
        await DoKeyUpAsync(key, code, vk);
    }

    async Task ReleaseMoveKeysAsync()
    {
        await DoKeyUpAsync("w", "KeyW", 87); await DoKeyUpAsync("a", "KeyA", 65);
        await DoKeyUpAsync("s", "KeyS", 83); await DoKeyUpAsync("d", "KeyD", 68);
    }

    // pointer-lock recovery: the game shows "คลิกเพื่อเริ่มเล่น" and ignores mouse/look/fire while unlocked
    async Task EnsureLockedAsync(bool force)
    {
        if (_locked || _core == null) return;
        if (!force && DateTime.Now < _nextLockAt) return;
        _nextLockAt = DateTime.Now.AddMilliseconds(1500);
        FocusGame();
        var p = _prCanvas != Point.Empty ? _prCanvas : new Point(_vw / 2, _vh / 2);
        await CdpClick(p.X, p.Y);
        await Task.Delay(350);
        await RefreshProbe();
        if (_locked) _lockByBot = true;   // only release what the bot itself locked; a manual lock stays untouched
    }

    // pointer lock only held for the duration of one command; released right after so the host mouse stays free
    async Task ReleaseLockAsync()
    {
        if (_core == null || !_lockByBot) return;
        _lockByBot = false;
        try { await EvalJsonAsync("(function(){try{if(document.pointerLockElement)document.exitPointerLock();return 'null';}catch(e){return 'null';}})()"); } catch { }
        _locked = false;
    }

    async Task LookMoveAsync(int dx, int dy)
    {
        if (_core == null) return;
        int steps = Math.Max(1, Math.Min(8, Math.Max(Math.Abs(dx), Math.Abs(dy)) / 14));
        int sx = dx / steps, sy = dy / steps;
        for (int i = 0; i < steps; i++)
        {
            _lookX += sx; _lookY += sy;
            await _core.CallDevToolsProtocolMethodAsync("Input.dispatchMouseEvent", JsonSerializer.Serialize(new { type = "mouseMoved", x = _lookX, y = _lookY, button = "none" }));
            await Task.Delay(12);
        }
    }

    async Task LookAsync(int dx, int dy)
    {
        if (_core == null) return;
        if (_screen == "match" && !_locked) await EnsureLockedAsync(true);
        try { await LookMoveAsync(dx, dy); }
        finally { if (_screen == "match") await ReleaseLockAsync(); }
    }

    async Task LookLoopAsync(Func<bool> pressed, int dx)
    {
        if (_core == null) return;
        if (_screen == "match" && !_locked) await EnsureLockedAsync(true);
        try
        {
            while (pressed())
            {
                await LookMoveAsync(dx, 0);
                await Task.Delay(40);
            }
        }
        finally { if (_screen == "match") await ReleaseLockAsync(); }
    }

    async Task FireJitterAsync()
    {
        if (_core == null) return;
        int cx = Math.Max(40, _vw / 2), cy = Math.Max(40, _vh / 2);
        int bursts = 3 + Random.Shared.Next(0, 3);
        for (int i = 0; i < bursts; i++)
        {
            int x = cx + Random.Shared.Next(-60, 60), y = cy + Random.Shared.Next(-40, 40);
            await _core.CallDevToolsProtocolMethodAsync("Input.dispatchMouseEvent", JsonSerializer.Serialize(new { type = "mousePressed", x, y, button = "left", clickCount = 1 }));
            await Task.Delay(220 + Random.Shared.Next(0, 160));
            await _core.CallDevToolsProtocolMethodAsync("Input.dispatchMouseEvent", JsonSerializer.Serialize(new { type = "mouseReleased", x, y, button = "left", clickCount = 1 }));
            await Task.Delay(120 + Random.Shared.Next(0, 100));
        }
    }

    async Task TypeTextAsync(string text, int delayMs)
    {
        if (_core == null || string.IsNullOrEmpty(text)) return;
        foreach (var ch in text)
        {
            await _core.CallDevToolsProtocolMethodAsync("Input.insertText", JsonSerializer.Serialize(new { text = ch.ToString() }));
            await Task.Delay(delayMs + Random.Shared.Next(0, 25));
        }
    }

    async Task ClearByKeysAsync()
    {
        if (_core == null) return;
        foreach (var type in new[] { "keyDown", "keyUp" })
            await _core.CallDevToolsProtocolMethodAsync("Input.dispatchKeyEvent", JsonSerializer.Serialize(new { type, key = "a", code = "KeyA", modifiers = 2, windowsVirtualKeyCode = 65 }));
        await Task.Delay(60);
        foreach (var type in new[] { "keyDown", "keyUp" })
            await _core.CallDevToolsProtocolMethodAsync("Input.dispatchKeyEvent", JsonSerializer.Serialize(new { type, key = "Backspace", code = "Backspace", windowsVirtualKeyCode = 8 }));
        await Task.Delay(120);
    }

    async Task<bool> ElemAsync(string sel)
    {
        var js = """
(function(){try{var e=document.querySelector(SEL_JSON); if(!e) return JSON.stringify({v:false});
  var s=getComputedStyle(e); var b=e.getBoundingClientRect();
  return JSON.stringify({v: s.display!=='none' && s.visibility!=='hidden' && b.width>=1 && b.height>=1});}catch(x){return JSON.stringify({v:false});}})()
""".Replace("SEL_JSON", JsonSerializer.Serialize(sel));
        var r = await EvalJsonAsync(js);
        return r != null && r.Value.TryGetProperty("v", out var v) && v.GetBoolean();
    }

    async Task<bool> ClickSelectorAsync(string sel, int waitMs)
    {
        var js = """
(function(){try{function vis(e){var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}
  var els=[].slice.call(document.querySelectorAll(SEL_JSON)).filter(vis); if(!els.length) return 'null';
  var e=els[0]; e.scrollIntoView({block:'center',behavior:'instant'}); var b=e.getBoundingClientRect();
  return JSON.stringify({x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)});}catch(err){return 'null';}})()
""".Replace("SEL_JSON", JsonSerializer.Serialize(sel));
        var until = DateTime.Now.AddMilliseconds(waitMs);
        do
        {
            var r = await EvalJsonAsync(js);
            if (r != null && r.Value.TryGetProperty("x", out var x)) { await Task.Delay(120); await CdpClick(x.GetInt32(), r.Value.GetProperty("y").GetInt32()); return true; }
            await Task.Delay(300);
        } while (DateTime.Now < until);
        return false;
    }

    async Task<bool> ClickRowByTextAsync(string sel, string regex, int waitMs)
    {
        var js = """
(function(){try{function vis(e){var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}
  var re=new RegExp(REGEX_JSON,'i');
  var els=[].slice.call(document.querySelectorAll(SEL_JSON)).filter(vis); var e=null;
  for(var i=0;i<els.length;i++){ if(re.test(els[i].innerText||'')){e=els[i];break;} }
  if(!e) return 'null'; e.scrollIntoView({block:'center',behavior:'instant'}); var b=e.getBoundingClientRect();
  return JSON.stringify({x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)});}catch(err){return 'null';}})()
""".Replace("REGEX_JSON", JsonSerializer.Serialize(regex)).Replace("SEL_JSON", JsonSerializer.Serialize(sel));
        var until = DateTime.Now.AddMilliseconds(waitMs);
        do
        {
            var r = await EvalJsonAsync(js);
            if (r != null && r.Value.TryGetProperty("x", out var x)) { await Task.Delay(120); await CdpClick(x.GetInt32(), r.Value.GetProperty("y").GetInt32()); return true; }
            await Task.Delay(300);
        } while (DateTime.Now < until);
        return false;
    }

    // ---------- auto-login (slow typing, uses current textbox values, pause-aware) ----------

    const string LoginProbeJs = """
(function(){
  try{
    function vis(e){var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}
    var pws=[].slice.call(document.querySelectorAll('input[type=password]')).filter(vis);
    if(!pws.length) return JSON.stringify({login:false});
    var pw=pws[0];
    var ins=[].slice.call(document.querySelectorAll('input')).filter(vis);
    var u=ins.filter(function(e){return e!==pw && e.type!=='password';})[0]||null;
    var btns=[].slice.call(document.querySelectorAll('button')).filter(function(b){return vis(b) && /เข้าสู่ระบบ|login/i.test(b.textContent||'');});
    var btn=btns[0]||null;
    var txt=document.body?document.body.innerText:'';
    var err=/ไม่ถูกต้อง|ผิด|locked|บล็อก|ระงับ/i.test(txt);
    var ae=document.activeElement; var focused=!!ae && /^(INPUT|TEXTAREA)$/.test(ae.tagName||'');
    var r=function(e){var b=e.getBoundingClientRect();return {x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)};};
    return JSON.stringify({login:true,u:u?r(u):null,p:r(pw),b:btn?r(btn):null,uv:u?u.value.length:0,pv:pw.value.length,err:err,focused:focused});
  }catch(e){return JSON.stringify({login:false,err:true});}
})()
""";

    async Task AutoLoginAsync()
    {
        var c = CurrentCfg();
        if (c.User.Length == 0 || c.Pass.Length == 0) { _nextLoginAt = DateTime.Now.AddSeconds(5); return; }
        var res = await EvalJsonAsync(LoginProbeJs);
        if (res == null || !res.Value.TryGetProperty("login", out var lv) || !lv.GetBoolean()) return;
        Point P(string k) => res.Value.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Object ? new Point(v.GetProperty("x").GetInt32(), v.GetProperty("y").GetInt32()) : Point.Empty;
        int G(string k) => res.Value.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt32() : 0;
        bool err = res.Value.TryGetProperty("err", out var ev) && ev.ValueKind == JsonValueKind.True;
        bool focused = res.Value.TryGetProperty("focused", out var fv) && fv.ValueKind == JsonValueKind.True;
        var pu = P("u"); var pp = P("p"); var pb = P("b"); int uv = G("uv"), pv = G("pv");
        if (pp == Point.Empty) return;
        if (focused || DateTime.Now < _autoPausedUntil)   // customer is typing in the page -> hands off
        {
            if (focused && DateTime.Now >= _autoPausedUntil) { _autoPausedUntil = DateTime.Now.AddSeconds(60); Say("ลูกค้ากำลังพิมพ์ในหน้าเกม — auto-login หยุด 60 วิ"); }
            return;
        }
        Say("auto-login: " + c.User);
        if (err && pv > 0) { await CdpClick(pp.X, pp.Y); await Task.Delay(150); await ClearByKeysAsync(); pv = 0; }
        if (pu != Point.Empty && uv == 0)
        {
            await CdpClick(pu.X, pu.Y); await Task.Delay(250);
            await TypeTextAsync(c.User, 110);
            await Task.Delay(350);
        }
        if (pv > 0) { await CdpClick(pp.X, pp.Y); await Task.Delay(150); await ClearByKeysAsync(); }
        if (DateTime.Now < _autoPausedUntil) return;
        await CdpClick(pp.X, pp.Y); await Task.Delay(250);
        foreach (var ch in c.Pass)   // slow typing, abort if the customer starts touching the page
        {
            if (DateTime.Now < _autoPausedUntil) { Say("ผู้ใช้แตะหน้าจอ — หยุด auto-login"); return; }
            await _core.CallDevToolsProtocolMethodAsync("Input.insertText", JsonSerializer.Serialize(new { text = ch.ToString() }));
            await Task.Delay(120 + Random.Shared.Next(0, 60));
        }
        await Task.Delay(450);
        if (pb != Point.Empty) await CdpClick(pb.X, pb.Y);
        var until = DateTime.Now.AddSeconds(8);
        while (DateTime.Now < until)
        {
            await Task.Delay(500);
            var p2 = await EvalJsonAsync(BotJs.ProbeAllJs.Replace("ME_JSON", JsonSerializer.Serialize(c.User)));
            if (p2 != null) { ApplyProbe(p2.Value); if (_screen != "login") { _nextLoginAt = DateTime.MinValue; Say("login สำเร็จ"); return; } }
        }
        _nextLoginAt = DateTime.Now.AddSeconds(12);
        Say("login ยังไม่ผ่าน — ลองใหม่อีก 12 วิ (แก้รหัสในช่องด้านบนได้)");
    }
}

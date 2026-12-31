// BOT-AUTOKAI — in-app browser screen creator (WinForms + WebView2) + rental portal.
// Zero-Injection: DOM read via read-only Runtime.evaluate + trusted CDP Input only.
using System.Net;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;
using Microsoft.Web.WebView2.Core;

namespace BotAutokai;

static class Program
{
    [STAThread]
    static void Main(string[] args)
    {
        ApplicationConfiguration.Initialize();
        Application.Run(new MainForm(args.Contains("--open-all")));
    }
}

sealed class ScreenCfg
{
    public string Name { get; set; } = "";
    public string User { get; set; } = "";
    public string Pass { get; set; } = "";
    public string User2 { get; set; } = "";
    public string Pass2 { get; set; } = "";
    public bool AutoRelogin { get; set; } = true;
    public int Fps { get; set; } = 60;
    public int W { get; set; } = 854;
    public int H { get; set; } = 480;
    public int Dpi { get; set; } = 100;
    public bool Open { get; set; } = false;
    public bool AutoRoom { get; set; } = false;
    public string RoomName { get; set; } = "#K-01";
    public string RoomPw { get; set; } = "";
    public int RoomMode { get; set; } = 0;
    public string RoomMap { get; set; } = "random";
    public bool AutoStart { get; set; } = true;
    public string WAction { get; set; } = "swap";
    public int RoomKills { get; set; } = 0;
    public int RoomTime { get; set; } = 0;
    public int RoomPeople { get; set; } = 0;
}

sealed class Store
{
    public List<ScreenCfg> Screens { get; set; } = new();
}

sealed class ShooterClient
{
    public string Customer { get; set; } = "";
    public string User { get; set; } = "";
    public string Pass { get; set; } = "";
    public int Port { get; set; }
    public DateTime LastSeen { get; set; } = DateTime.Now;
}

sealed class RentOrder
{
    public string Id = "", State = "CREATED", Note = "", RoomName = "", RoomPw = "";
    public string Customer = "", Mode = "SELF";
    public string Shooter = "", CustomerUser = "", CustomerPass = "";
    public int Count = 1;
    public double Hours = 1;
    public List<string> Bots = new();
    public DateTime Created = DateTime.Now, ExpiresAt, FrozenAt;
}

static class Storage
{
    public static string Dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "BOT-AUTOKAI");
    static string ScreensPath => Path.Combine(Dir, "screens.json");
    static readonly JsonSerializerOptions Opt = new() { WriteIndented = true };

    public static Store Load()
    {
        try
        {
            if (File.Exists(ScreensPath))
                return JsonSerializer.Deserialize<Store>(File.ReadAllText(ScreensPath), Opt) ?? new Store();
        }
        catch { }
        return new Store();
    }

    public static bool Save(Store s)
    {
        try
        {
            Directory.CreateDirectory(Dir);
            var tmp = ScreensPath + ".tmp";
            File.WriteAllText(tmp, JsonSerializer.Serialize(s, Opt));
            File.Move(tmp, ScreensPath, overwrite: true);
            return true;
        }
        catch (Exception ex)
        {
            try { File.AppendAllText(Path.Combine(Dir, "save-error.log"), DateTime.Now + " " + ex + Environment.NewLine); } catch { }
            return false;
        }
    }
}

sealed class MainForm : Form
{
    public const string BrowserArgs =
        "--disable-background-timer-throttling --disable-renderer-backgrounding --disable-backgrounding-occluded-windows " +
        "--disable-features=CalculateNativeWinOcclusion,msWebOOUI,msPdfOOUI --disable-extensions --disable-component-update " +
        "--no-first-run --no-default-browser-check --autoplay-policy=no-user-gesture-required --mute-audio " +
        "--disable-background-networking --js-flags=--max-old-space-size=256";

    public const string GameUrl = "https://shootingpoint.xyz/";
    public const int PortalPort = 7765;

    Store _store = Storage.Load();
    CoreWebView2Environment _env;
    readonly List<RentOrder> _orders = new();
    HttpListener _http;
    readonly System.Windows.Forms.Timer _orderTimer = new() { Interval = 1000 };
    readonly FlowLayoutPanel _cards = new() { Dock = DockStyle.Fill, AutoScroll = true, Padding = new Padding(10), BackColor = Color.FromArgb(11, 13, 18), WrapContents = true };
    readonly ToolStrip _bar = new() { GripStyle = ToolStripGripStyle.Hidden, BackColor = Color.FromArgb(17, 20, 27), ForeColor = Color.FromArgb(232, 236, 244), Padding = new Padding(8, 5, 8, 5), RenderMode = ToolStripRenderMode.System };
    readonly Dictionary<string, ScreenCard> _cardsBy = new();
    readonly Dictionary<string, ShooterClient> _shooters = new(); // key = customer (lower) — BOT-AUTOKAI-Customer.exe clients
    readonly HttpClient _shooterHttp = new() { Timeout = TimeSpan.FromSeconds(5) };
    readonly bool _openAll;

    public MainForm(bool openAll = false)
    {
        _openAll = openAll;
        Text = "BOT-AUTOKAI — Screen Creator";
        Width = 1520; Height = 960;
        MinimumSize = new Size(900, 600);
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Color.FromArgb(11, 13, 18);

        _bar.Items.Add(Btn("＋ เพิ่มจอ", (_, _) => AddScreenDialog()));
        _bar.Items.Add(Btn("▶ เปิดทั้งหมด", async (_, _) => { foreach (var c in _cardsBy.Values) await c.OpenAsync(); }));
        _bar.Items.Add(Btn("■ ปิดทั้งหมด", (_, _) => { foreach (var c in _cardsBy.Values) c.CloseScreen(); }));
        _bar.Items.Add(Btn("⚙ ตั้งค่าเริ่มต้น", (_, _) => MessageBox.Show("ค่าเริ่มต้น: FPS 60 · Resolution 854×480 · DPI 100%\nตั้งต่อจอได้ที่แถวตั้งค่าบนการ์ด หรือ 🔑 บัญชี", "BOT-AUTOKAI")));
        _bar.Items.Add(Btn("🌐 portal", (_, _) => { try { System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo($"http://localhost:{PortalPort}/") { UseShellExecute = true }); } catch { } }));
        _bar.Items.Add(Btn("▶ เปิดโปรแกรมลูกค้า", (_, _) => OpenCustomerApp()));
        _bar.Items.Add(new ToolStripSeparator());
        _bar.Items.Add(new ToolStripLabel("") { Name = "count", ForeColor = Color.FromArgb(140, 148, 168) });

        Controls.Add(_cards);
        Controls.Add(_bar);

        Shown += async (_, _) =>
        {
            await InitEnvAsync();
            foreach (var cfg in _store.Screens)
                if (!_cardsBy.ContainsKey(cfg.Name)) AddCard(cfg);
            UpdateCount();
            foreach (var cfg in _store.Screens)
                if ((_openAll || cfg.Open) && _cardsBy.TryGetValue(cfg.Name, out var card)) await card.OpenAsync();
            StartPortal();
        };
        _orderTimer.Tick += (_, _) => OrderTick();
        _orderTimer.Start();
        FormClosing += (_, _) =>
        {
            try { _http?.Stop(); } catch { }
            // flush each WebView2 profile cleanly (cookies/localStorage/browserId persisted to disk) before exit
            foreach (var c in _cardsBy.Values) { c.FlushState(); c.CloseScreen(); }
            Storage.Save(_store);
        };
    }

    static ToolStripButton Btn(string text, EventHandler h)
    {
        var b = new ToolStripButton(text) { ForeColor = Color.FromArgb(232, 236, 244), Font = new Font("Segoe UI", 9.5f, FontStyle.Bold) };
        b.Click += h;
        return b;
    }

    async Task InitEnvAsync()
    {
        try
        {
            var udf = Path.Combine(Storage.Dir, "wv2");
            Directory.CreateDirectory(udf);
            var opts = new CoreWebView2EnvironmentOptions(BrowserArgs);
            _env = await CoreWebView2Environment.CreateAsync(null, udf, opts);
        }
        catch (Exception ex)
        {
            MessageBox.Show("WebView2 init failed:\n" + ex.Message, "BOT-AUTOKAI");
        }
    }

    public CoreWebView2Environment Env => _env;

    void UpdateCount()
    {
        var lbl = _bar.Items["count"] as ToolStripLabel;
        if (lbl != null) lbl.Text = $"{_cardsBy.Count} จอ · {Storage.Dir}";
    }

    void AddCard(ScreenCfg cfg)
    {
        var card = new ScreenCard(this, cfg);
        _cardsBy[cfg.Name] = card;
        _cards.Controls.Add(card);
        UpdateCount();
    }

    public string SuggestName()
    {
        for (int i = 1; ; i++)
        {
            var n = $"BOT-{i:00}";
            if (!_store.Screens.Any(s => string.Equals(s.Name, n, StringComparison.OrdinalIgnoreCase))) return n;
        }
    }

    public bool NameTaken(string name, ScreenCfg except)
    {
        return _store.Screens.Any(s => !ReferenceEquals(s, except) && string.Equals(s.Name, name, StringComparison.OrdinalIgnoreCase));
    }

    void AddScreenDialog()
    {
        using var dlg = new ScreenDialog(null, SuggestName(), n => NameTaken(n, null));
        if (dlg.ShowDialog(this) != DialogResult.OK) return;
        var cfg = dlg.Cfg;
        _store.Screens.Add(cfg);
        if (!Storage.Save(_store))
            MessageBox.Show("บันทึก screens.json ไม่สำเร็จ — ดู save-error.log ใน " + Storage.Dir, "BOT-AUTOKAI");
        AddCard(cfg);
    }

    public void SaveScreen(ScreenCfg cfg)
    {
        Storage.Save(_store);
        if (_cardsBy.TryGetValue(cfg.Name, out var card)) card.SyncFromCfg();
    }

    public void EditScreen(ScreenCfg cfg)
    {
        using var dlg = new ScreenDialog(cfg, cfg.Name, n => NameTaken(n, cfg));
        if (dlg.ShowDialog(this) != DialogResult.OK) return;
        var oldName = cfg.Name;
        var newName = dlg.Cfg.Name;
        cfg.User = dlg.Cfg.User; cfg.Pass = dlg.Cfg.Pass; cfg.User2 = dlg.Cfg.User2; cfg.Pass2 = dlg.Cfg.Pass2;
        cfg.AutoRelogin = dlg.Cfg.AutoRelogin; cfg.Fps = dlg.Cfg.Fps; cfg.W = dlg.Cfg.W; cfg.H = dlg.Cfg.H;
        cfg.Dpi = dlg.Cfg.Dpi;
        if (!string.Equals(oldName, newName, StringComparison.Ordinal))
        {
            if (_cardsBy.Remove(oldName, out var card)) _cardsBy[newName] = card;
            cfg.Name = newName;
        }
        SaveScreen(cfg);
    }

    public ScreenCfg CreateScreenApi(string name, string user, string pass, string user2, string pass2, int fps, int w, int h, int dpi, bool auto)
    {
        if (string.IsNullOrWhiteSpace(name)) name = SuggestName();
        name = name.Trim();
        if (NameTaken(name, null))
        {
            var baseName = name;
            for (int i = 2; ; i++) { if (!NameTaken(baseName + "-" + i, null)) { name = baseName + "-" + i; break; } }
        }
        var cfg = new ScreenCfg { Name = name, User = user ?? "", Pass = pass ?? "", User2 = user2 ?? "", Pass2 = pass2 ?? "", AutoRelogin = auto, Fps = fps, W = w, H = h, Dpi = dpi, Open = true };
        _store.Screens.Add(cfg);
        Storage.Save(_store);
        AddCard(cfg);
        _ = _cardsBy[cfg.Name].OpenAsync();
        return cfg;
    }

    public void RemoveScreen(ScreenCfg cfg)
    {
        if (_cardsBy.TryGetValue(cfg.Name, out var card))
        {
            card.CloseScreen();
            _cards.Controls.Remove(card);
            card.Dispose();
            _cardsBy.Remove(cfg.Name);
        }
        _store.Screens.Remove(cfg);
        Storage.Save(_store);
        UpdateCount();
    }

    // ---------- rental orders ----------

    RentOrder CreateOrder(int count, double hours, string roomName, string roomPw, string customer = "", string mode = "SELF", string custUser = "", string custPass = "")
    {
        count = Math.Clamp(count, 1, 16);
        if (hours <= 0) hours = 1;
        if (string.IsNullOrWhiteSpace(roomName)) roomName = "#K-" + (_orders.Count + 1).ToString("00");
        var ord = new RentOrder
        {
            Id = "ORD-" + DateTime.Now.ToString("HHmmss") + "-" + Random.Shared.Next(100, 999),
            Count = count, Hours = hours, RoomName = roomName.Trim(), RoomPw = roomPw ?? "",
            Customer = string.IsNullOrWhiteSpace(customer) ? "(ไม่ระบุ)" : customer.Trim(),
            Mode = string.IsNullOrWhiteSpace(mode) ? "SELF" : mode,
            CustomerUser = (custUser ?? "").Trim(), CustomerPass = custPass ?? ""
        };
        bool assisted = ord.Mode == "ASSISTED";
        var client = assisted ? GetShooter(ord.Customer) : null;
        if (assisted && client != null)
        {
            if (ord.CustomerUser.Length == 0) ord.CustomerUser = client.User;
            if (ord.CustomerPass.Length == 0) ord.CustomerPass = client.Pass;
        }
        var idle = _cardsBy.Values.Where(c => c.IsOnline && !c.Busy).ToList();
        string fail = null;
        if (idle.Count < count) fail = $"จอว่างไม่พอ ({idle.Count}/{count}) — ต้องเปิดจอและ login ก่อน";
        else if (assisted && (client == null || !ShooterOnline(ord.Customer))) fail = "ลูกค้ายังไม่เปิด BOT-AUTOKAI-Customer.exe หรือยังไม่ลงทะเบียน (ชื่อลูกค้าต้องตรงกัน)";
        else if (assisted && (ord.CustomerUser.Length == 0 || ord.CustomerPass.Length == 0)) fail = "ASSISTED ต้องมี username/password ของบัญชีเกมลูกค้า";
        if (fail != null)
        {
            ord.State = "FAILED"; ord.Note = fail;
            _orders.Add(ord);
            return ord;
        }
        var pick = idle.Take(count).ToList();
        foreach (var c in pick) { c.Busy = true; c.AssignedOrder = ord.Id; c.CustomerTag = ord.Customer + " · " + ord.Mode; c.UpdateState(); }
        ord.Bots = pick.Select(c => c.ScreenName).ToList();
        if (assisted) ord.Shooter = client.Customer;
        ord.State = "PROVISIONING";
        _orders.Add(ord);
        _ = ProvisionAsync(ord, pick);
        return ord;
    }

    // ---------- customer program (BOT-AUTOKAI-Customer.exe) registry + proxy ----------

    public ShooterClient GetShooter(string customer)
    {
        if (string.IsNullOrWhiteSpace(customer)) return null;
        return _shooters.TryGetValue(customer.Trim(), out var c) ? c : null;
    }

    public bool ShooterOnline(string customer, int maxAgeSec = 10)
    {
        var c = GetShooter(customer);
        return c != null && (DateTime.Now - c.LastSeen).TotalSeconds <= maxAgeSec;
    }

    void OpenCustomerApp()
    {
        try
        {
            var dir = AppContext.BaseDirectory;
            string exe = null;
            for (var di = new DirectoryInfo(dir); di != null; di = di.Parent)
            {
                var cand = Path.Combine(di.FullName, "dist", "BOT-AUTOKAI-Customer.exe");
                if (File.Exists(cand)) { exe = cand; break; }
                if (string.Equals(di.Name, "BOT-AUTOKAI", StringComparison.OrdinalIgnoreCase)) break;
            }
            if (exe == null && File.Exists(Path.Combine(dir, "BOT-AUTOKAI-Customer.exe"))) exe = Path.Combine(dir, "BOT-AUTOKAI-Customer.exe");
            if (exe == null) { MessageBox.Show("ไม่พบ BOT-AUTOKAI-Customer.exe (build customer/CustomerApp.csproj → dist)", "BOT-AUTOKAI"); return; }
            System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(exe) { UseShellExecute = true, WorkingDirectory = Path.GetDirectoryName(exe) });
        }
        catch (Exception ex) { MessageBox.Show("เปิดโปรแกรมลูกค้าไม่สำเร็จ: " + ex.Message, "BOT-AUTOKAI"); }
    }

    async Task<bool> ShooterPostAsync(ShooterClient c, string path, object body)
    {
        if (c == null || c.Port <= 0) return false;
        try
        {
            using var content = new StringContent(JsonSerializer.Serialize(body), Encoding.UTF8, "application/json");
            using var r = await _shooterHttp.PostAsync($"http://127.0.0.1:{c.Port}{path}", content);
            return r.IsSuccessStatusCode;
        }
        catch { return false; }
    }

    async Task<string> ShooterGetRawAsync(ShooterClient c, string path)
    {
        if (c == null || c.Port <= 0) return null;
        try { return await _shooterHttp.GetStringAsync($"http://127.0.0.1:{c.Port}{path}"); }
        catch { return null; }
    }

    async Task<bool> ShooterInRoomAsync(ShooterClient c)
    {
        var raw = await ShooterGetRawAsync(c, "/state");
        if (string.IsNullOrEmpty(raw)) return false;
        try { using var d = JsonDocument.Parse(raw); return d.RootElement.TryGetProperty("inRoom", out var v) && v.ValueKind == JsonValueKind.True; }
        catch { return false; }
    }

    async Task<byte[]> ShooterShotAsync(ShooterClient c)
    {
        if (c == null || c.Port <= 0) return Array.Empty<byte>();
        try { return await _shooterHttp.GetByteArrayAsync($"http://127.0.0.1:{c.Port}/shot"); }
        catch { return Array.Empty<byte>(); }
    }

    async Task<bool> TellShooterJoinAsync(RentOrder ord, ShooterClient c)
    {
        for (int attempt = 0; attempt < 2; attempt++)
        {
            await ShooterPostAsync(c, "/order", new { action = "join", orderId = ord.Id, roomName = ord.RoomName, roomPw = ord.RoomPw });
            var until = DateTime.Now.AddSeconds(attempt == 0 ? 30 : 15);
            while (DateTime.Now < until)
            {
                await Task.Delay(700);
                if (await ShooterInRoomAsync(c)) return true;
                if (!ShooterOnline(ord.Customer, 15)) break;
            }
        }
        return false;
    }

    async Task ProvisionAsync(RentOrder ord, List<ScreenCard> screens)
    {
        try
        {
            var head = screens[0];
            bool assisted = ord.Mode == "ASSISTED";
            var client = assisted ? GetShooter(ord.Customer) : null;
            int extra = assisted ? 1 : 0;
            head.AssignOrder("host", ord.Id, ord.RoomName, ord.RoomPw, screens.Count, extra);
            foreach (var m in screens.Skip(1)) m.AssignOrder("member", ord.Id, ord.RoomName, ord.RoomPw, screens.Count, extra);

            if (assisted && (client == null || !ShooterOnline(ord.Customer)))
            {
                ord.State = "FAILED"; ord.Note = "ลูกค้า (BOT-AUTOKAI-Customer.exe) หลุด/ปิดไปก่อนเริ่ม"; ReleaseOrder(ord); return;
            }

            ord.Note = "head กำลังสร้างห้อง: " + head.ScreenName;
            var r = await head.CreateOrderRoomAsync();
            if (!r.Contains("สร้างแล้ว"))
            {
                await Task.Delay(2500);
                r = await head.CreateOrderRoomAsync();
            }
            if (!r.Contains("สร้างแล้ว"))
            {
                ord.State = "FAILED"; ord.Note = "head สร้างห้องไม่สำเร็จ: " + r.Split('\n')[0];
                ReleaseOrder(ord);
                return;
            }
            int joined = 0;
            bool shooterOk = true;
            if (assisted)
            {
                ord.Note = "shooter join: " + client.Customer;
                shooterOk = await TellShooterJoinAsync(ord, client);
                await Task.Delay(800);
            }
            foreach (var m in screens.Skip(1))
            {
                ord.Note = $"member join: {m.ScreenName} ({joined}/{screens.Count - 1})";
                var ok = await m.JoinOrderRoomAsync();
                if (ok && m.Bot.Screen == "room") joined++;
                await Task.Delay(1200);
            }
            ord.State = "ACTIVE";
            ord.ExpiresAt = DateTime.Now.AddHours(ord.Hours);
            ord.Note = $"joined {joined}/{Math.Max(0, screens.Count - 1)} · หัวห้อง {head.ScreenName}" + (assisted ? (shooterOk ? " · shooter OK" : " · shooter ยังไม่เข้า (จะลองใหม่)") : "");
        }
        catch (Exception ex)
        {
            ord.State = "FAILED"; ord.Note = "error: " + ex.Message;
            ReleaseOrder(ord);
        }
    }

    void ReleaseOrder(RentOrder ord)
    {
        foreach (var n in ord.Bots)
            if (_cardsBy.TryGetValue(n, out var c)) { c.ClearAssign(); c.Busy = false; c.AssignedOrder = ""; c.CustomerTag = ""; c.UpdateState(); }
        if (ord.Mode == "ASSISTED" && ord.Shooter.Length > 0)
        {
            var cl = GetShooter(ord.Shooter);
            ord.Shooter = "";
            if (cl != null) _ = ShooterPostAsync(cl, "/order", new { action = "leave" });
        }
    }

    void EndOrder(RentOrder ord, string why)
    {
        ord.State = "ENDED"; ord.Note = why;
        ReleaseOrder(ord);
    }

    // ---- command routing: game chat (dedup per line) + portal both land here ----

    readonly Dictionary<string, HashSet<string>> _cmdSeen = new();

    public void OnChatCmd(ScreenCard src, string cmd, string fp)
    {
        if (InvokeRequired) { BeginInvoke(new Action(() => OnChatCmd(src, cmd, fp))); return; }
        if (!Regex.IsMatch(cmd, @"^(BM|FR|W|E|R|S|Y|D|A|M)$")) return;
        var key = src.Busy && src.AssignedOrder.Length > 0 ? src.AssignedOrder : "screen:" + src.ScreenName;
        if (!_cmdSeen.TryGetValue(key, out var seen)) _cmdSeen[key] = seen = new HashSet<string>();
        if (seen.Count > 200) seen.Clear();
        if (!seen.Add(fp)) return;
        if (src.Busy) BroadcastCmd(src.AssignedOrder, cmd);
        else src.EnqueueCmd(cmd);
    }

    public void BroadcastCmd(string orderId, string cmd)
    {
        var ord = _orders.FirstOrDefault(o => o.Id == orderId);
        if (ord == null) return;
        foreach (var n in ord.Bots)
            if (_cardsBy.TryGetValue(n, out var c)) c.EnqueueCmd(cmd);
        if (ord.Mode == "ASSISTED" && ord.Shooter.Length > 0)
        {
            var cl = GetShooter(ord.Shooter);
            if (cl != null) _ = ShooterPostAsync(cl, "/cmd", new { cmd });
        }
        if (cmd == "E") EndOrder(ord, "#E — บอทออกจากห้อง");
    }

    void OrderTick()
    {
        foreach (var ord in _orders)
        {
            if (ord.State == "ACTIVE" || ord.State == "RECONNECTING")
            {
                ScreenCard head = ord.Bots.Count > 0 && _cardsBy.TryGetValue(ord.Bots[0], out var h) ? h : null;
                bool online = head != null && head.IsOnline;
                if (ord.Mode == "ASSISTED")
                    online = online && ord.Shooter.Length > 0 && ShooterOnline(ord.Shooter);
                if (!online)
                {
                    if (ord.State == "ACTIVE") { ord.State = "RECONNECTING"; ord.FrozenAt = DateTime.Now; }
                    continue;
                }
                if (ord.State == "RECONNECTING")
                {
                    ord.State = "ACTIVE";
                    if (ord.FrozenAt != default) ord.ExpiresAt = ord.ExpiresAt.Add(DateTime.Now - ord.FrozenAt);
                    if (ord.Mode == "ASSISTED" && ord.Shooter.Length > 0)
                    {
                        var cl = GetShooter(ord.Shooter);
                        if (cl != null) _ = TellShooterJoinAsync(ord, cl); // client re-joins room after outage
                    }
                }
                if (DateTime.Now >= ord.ExpiresAt) EndOrder(ord, "หมดเวลา");
            }
            else if (ord.State == "PROVISIONING" && (DateTime.Now - ord.Created).TotalSeconds > 180)
            {
                ord.State = "FAILED"; ord.Note = "timeout provisioning";
                ReleaseOrder(ord);
            }
        }
    }

    void StartPortal()
    {
        try
        {
            _http = new HttpListener();
            _http.Prefixes.Add($"http://localhost:{PortalPort}/");
            _http.Start();
            _ = Task.Run(async () =>
            {
                while (_http.IsListening)
                {
                    HttpListenerContext ctx;
                    try { ctx = await _http.GetContextAsync(); } catch { break; }
                    _ = Task.Run(() => HandlePortal(ctx));
                }
            });
        }
        catch (Exception ex)
        {
            MessageBox.Show("portal start failed: " + ex.Message, "BOT-AUTOKAI");
        }
    }

    object StateSnapshot()
    {
        return new
        {
            screens = _cardsBy.Values.Select(c => new { name = c.ScreenName, online = c.IsOnline, busy = c.Busy, order = c.AssignedOrder, bot = c.BotSnapshot() }).ToList(),
            shooters = _shooters.Values.Select(s => new { customer = s.Customer, user = s.User, port = s.Port, online = ShooterOnline(s.Customer), lastSeen = s.LastSeen.ToString("HH:mm:ss") }).ToList(),
            orders = _orders.OrderByDescending(o => o.Created).Select(o => new
            {
                id = o.Id, state = o.State, count = o.Count, hours = o.Hours, roomName = o.RoomName, roomPw = o.RoomPw,
                bots = o.Bots, shooter = o.Shooter, shooterOnline = o.Mode == "ASSISTED" && o.Shooter.Length > 0 && ShooterOnline(o.Shooter),
                note = o.Note, customer = o.Customer, mode = o.Mode,
                created = o.Created.ToString("HH:mm:ss"),
                expires = o.ExpiresAt > DateTime.MinValue ? o.ExpiresAt.ToString("HH:mm:ss") : "",
                leftSec = o.State == "ACTIVE" || o.State == "RECONNECTING" ? Math.Max(0, (int)(o.ExpiresAt - DateTime.Now).TotalSeconds) : 0
            }).ToList()
        };
    }

    void Respond(HttpListenerContext ctx, int code, string body, string type = "application/json; charset=utf-8")
    {
        try
        {
            ctx.Response.StatusCode = code;
            ctx.Response.ContentType = type;
            var buf = Encoding.UTF8.GetBytes(body);
            ctx.Response.ContentLength64 = buf.Length;
            ctx.Response.OutputStream.Write(buf, 0, buf.Length);
            ctx.Response.Close();
        }
        catch { }
    }

    async Task HandlePortal(HttpListenerContext ctx)
    {
        try
        {
            var path = ctx.Request.Url.AbsolutePath;
            var method = ctx.Request.HttpMethod;
            string body = "";
            if (method == "POST")
            {
                using var sr = new StreamReader(ctx.Request.InputStream, Encoding.UTF8);
                body = sr.ReadToEnd();
            }

            if (method == "GET" && path == "/")
            {
                Respond(ctx, 200, PortalHtml, "text/html; charset=utf-8");
                return;
            }
            if (method == "GET" && path == "/customer")
            {
                Respond(ctx, 200, CustomerHtml, "text/html; charset=utf-8");
                return;
            }
            if (method == "GET" && (path == "/admin" || path == "/mockup-customer" || path == "/flows"))
            {
                var file = path == "/admin" ? "uxui-admin.html" : path == "/mockup-customer" ? "uxui-customer.html" : "uxui-flows.html";
                var html = ReadDoc(file);
                if (html == null) { Respond(ctx, 404, "docs/" + file + " not found", "text/plain; charset=utf-8"); return; }
                if (path == "/admin") html = html.Replace("</body>", AdminBridge + "</body>");
                if (path == "/mockup-customer") html = html.Replace("</body>", CustomerBridge + "</body>");
                Respond(ctx, 200, html, "text/html; charset=utf-8");
                return;
            }
            if (method == "GET" && path.StartsWith("/api/screens/") && path.EndsWith("/shot"))
            {
                var sname = Uri.UnescapeDataString(path.Substring("/api/screens/".Length, path.Length - "/api/screens/".Length - "/shot".Length));
                var card = _cardsBy.Values.FirstOrDefault(c => string.Equals(c.ScreenName, sname, StringComparison.OrdinalIgnoreCase));
                if (card == null) { Respond(ctx, 404, "{}", "application/json"); return; }
                var png = await (Task<byte[]>)Invoke(new Func<Task<byte[]>>(() => card.CapturePngAsync()));
                if (png.Length == 0) { Respond(ctx, 503, "{}", "application/json"); return; }
                try
                {
                    ctx.Response.StatusCode = 200;
                    ctx.Response.ContentType = "image/png";
                    ctx.Response.Headers["Cache-Control"] = "no-store";
                    ctx.Response.ContentLength64 = png.Length;
                    ctx.Response.OutputStream.Write(png, 0, png.Length);
                    ctx.Response.Close();
                }
                catch { }
                return;
            }
            if (method == "POST" && path.StartsWith("/api/orders/") && path.EndsWith("/cmd"))
            {
                var oid = path.Substring("/api/orders/".Length, path.Length - "/api/orders/".Length - "/cmd".Length);
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                string text = doc.RootElement.TryGetProperty("cmd", out var cv) ? cv.GetString() ?? "" : doc.RootElement.TryGetProperty("text", out var tv) ? tv.GetString() ?? "" : "";
                var m = Regex.Match(text, @"#(BM|FR|W|E|R|S|Y|D|A|M)\b");
                if (!m.Success) { Respond(ctx, 200, "{\"ok\":false,\"error\":\"command must contain #W #E #FR #R #S #Y #D #A #M #BM\"}"); return; }
                var cmd = m.Groups[1].Value;
                var res = (object)Invoke(new Func<object>(() =>
                {
                    var ord = _orders.FirstOrDefault(o => o.Id == oid);
                    if (ord == null) return new { ok = false, error = "order not found" };
                    BroadcastCmd(oid, cmd);
                    return (object)new { ok = true, cmd, bots = ord.Bots.Count };
                }));
                Respond(ctx, 200, JsonSerializer.Serialize(res));
                return;
            }
            if (method == "POST" && path == "/api/screens")
            {
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                var r = doc.RootElement;
                string S(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";
                int I(string k, int def) => r.TryGetProperty(k, out var v) ? (v.ValueKind == JsonValueKind.Number ? v.GetInt32() : int.TryParse(v.GetString(), out var iv) ? iv : def) : def;
                var cfg = (ScreenCfg)Invoke(new Func<ScreenCfg>(() => CreateScreenApi(S("name"), S("user"), S("pass"), S("user2"), S("pass2"), I("fps", 60), I("w", 854), I("h", 480), I("dpi", 100), true)));
                Respond(ctx, 200, JsonSerializer.Serialize(new { ok = true, name = cfg.Name }));
                return;
            }
            if (method == "POST" && path == "/api/screens/open-all")
            {
                Invoke(new Action(() => { foreach (var c in _cardsBy.Values) _ = c.OpenAsync(); }));
                Respond(ctx, 200, "{\"ok\":true}");
                return;
            }
            if (method == "POST" && path == "/api/screens/close-all")
            {
                Invoke(new Action(() => { foreach (var c in _cardsBy.Values) c.CloseScreen(); }));
                Respond(ctx, 200, "{\"ok\":true}");
                return;
            }
            if (method == "GET" && path == "/api/state")
            {
                var json = (string)Invoke(new Func<string>(() => JsonSerializer.Serialize(StateSnapshot(), new JsonSerializerOptions { WriteIndented = false })));
                Respond(ctx, 200, json);
                return;
            }
            if (method == "POST" && path == "/api/shooter/register")
            {
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                var r = doc.RootElement;
                string Sc(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";
                string customer = Sc("customer").Trim(), user = Sc("user").Trim(), pass = Sc("pass");
                int port = r.TryGetProperty("port", out var pv) && pv.ValueKind == JsonValueKind.Number ? pv.GetInt32() : 0;
                if (customer.Length > 0 && port > 0)
                {
                    Invoke(new Action(() =>
                    {
                        _shooters[customer] = new ShooterClient { Customer = customer, User = user, Pass = pass, Port = port, LastSeen = DateTime.Now };
                        var ex = _orders.LastOrDefault(o => o.Mode == "ASSISTED" && string.Equals(o.Customer, customer, StringComparison.OrdinalIgnoreCase) && (o.State == "PROVISIONING" || o.State == "ACTIVE" || o.State == "RECONNECTING"));
                        if (ex != null) { if (user.Length > 0) ex.CustomerUser = user; if (pass.Length > 0) ex.CustomerPass = pass; }
                    }));
                }
                Respond(ctx, 200, JsonSerializer.Serialize(new { ok = customer.Length > 0 && port > 0 }));
                return;
            }
            if (method == "POST" && path == "/api/shooter/heartbeat")
            {
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                var r = doc.RootElement;
                string customer = r.TryGetProperty("customer", out var cu) && cu.ValueKind == JsonValueKind.String ? cu.GetString() ?? "" : "";
                int port = r.TryGetProperty("port", out var pv) && pv.ValueKind == JsonValueKind.Number ? pv.GetInt32() : 0;
                Invoke(new Action(() =>
                {
                    if (_shooters.TryGetValue(customer, out var c)) { c.LastSeen = DateTime.Now; if (port > 0) c.Port = port; }
                    else if (customer.Length > 0 && port > 0) _shooters[customer] = new ShooterClient { Customer = customer, Port = port, LastSeen = DateTime.Now };
                }));
                Respond(ctx, 200, "{\"ok\":true}");
                return;
            }
            if (method == "POST" && (path == "/api/shooter/creds" || path.StartsWith("/api/orders/") && path.EndsWith("/creds")))
            {
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                var r = doc.RootElement;
                string Sc(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";
                string customer = Sc("customer"), user = Sc("user").Trim(), pass = Sc("pass");
                string oid = path.StartsWith("/api/orders/") ? path.Substring("/api/orders/".Length, path.Length - "/api/orders/".Length - "/creds".Length) : "";
                Invoke(new Action(() =>
                {
                    if (oid.Length > 0)
                    {
                        var o = _orders.FirstOrDefault(x => x.Id == oid);
                        if (o != null) { if (user.Length > 0) o.CustomerUser = user; o.CustomerPass = pass; customer = o.Customer; }
                    }
                    if (customer.Length > 0 && _shooters.TryGetValue(customer, out var c)) { if (user.Length > 0) c.User = user; c.Pass = pass; _ = ShooterPostAsync(c, "/creds", new { user, pass }); }
                }));
                Respond(ctx, 200, JsonSerializer.Serialize(new { ok = true }));
                return;
            }
            if (method == "GET" && path.StartsWith("/api/orders/") && path.EndsWith("/shot"))
            {
                var oid = path.Substring("/api/orders/".Length, path.Length - "/api/orders/".Length - "/shot".Length);
                var ord = _orders.FirstOrDefault(o => o.Id == oid);
                var client = ord != null && ord.Shooter.Length > 0 ? GetShooter(ord.Shooter) : null;
                var png = client != null ? await ShooterShotAsync(client) : Array.Empty<byte>();
                if (png.Length == 0) { Respond(ctx, 503, "{}", "application/json"); return; }
                try
                {
                    ctx.Response.StatusCode = 200;
                    ctx.Response.ContentType = "image/png";
                    ctx.Response.Headers["Cache-Control"] = "no-store";
                    ctx.Response.ContentLength64 = png.Length;
                    ctx.Response.OutputStream.Write(png, 0, png.Length);
                    ctx.Response.Close();
                }
                catch { }
                return;
            }
            if (method == "POST" && path == "/api/orders")
            {
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                var r = doc.RootElement;
                int count = r.TryGetProperty("count", out var c) && c.ValueKind == JsonValueKind.Number ? c.GetInt32() : 1;
                double hours = r.TryGetProperty("hours", out var h) ? (h.ValueKind == JsonValueKind.Number ? h.GetDouble() : (double.TryParse(h.GetString(), out var hv) ? hv : 1)) : 1;
                string name = r.TryGetProperty("roomName", out var n) ? n.GetString() ?? "" : "";
                string pw = r.TryGetProperty("password", out var p) ? p.GetString() ?? "" : "";
                string customer = r.TryGetProperty("customer", out var cu) ? cu.GetString() ?? "" : "";
                string mode = r.TryGetProperty("mode", out var mo) ? mo.GetString() ?? "SELF" : "SELF";
                string custUser = r.TryGetProperty("custUser", out var cuu) ? cuu.GetString() ?? "" : "";
                string custPass = r.TryGetProperty("custPass", out var cup) ? cup.GetString() ?? "" : "";
                var ord = (RentOrder)Invoke(new Func<RentOrder>(() => CreateOrder(count, hours, name, pw, customer, mode, custUser, custPass)));
                Respond(ctx, 200, JsonSerializer.Serialize(new { id = ord.Id, state = ord.State, note = ord.Note, roomName = ord.RoomName, bots = ord.Bots, shooter = ord.Shooter, customer = ord.Customer }));
                return;
            }
            if (method == "POST" && path.StartsWith("/api/orders/") && path.EndsWith("/input"))
            {
                var oid = path.Substring("/api/orders/".Length, path.Length - "/api/orders/".Length - "/input".Length);
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                var r = doc.RootElement;
                string type = r.TryGetProperty("type", out var tv) ? tv.GetString() ?? "" : "";
                string code = r.TryGetProperty("code", out var cv) ? cv.GetString() ?? "" : "";
                bool down = r.TryGetProperty("down", out var dv) && dv.ValueKind == JsonValueKind.True;
                int dx = r.TryGetProperty("dx", out var dxv) && dxv.ValueKind == JsonValueKind.Number ? dxv.GetInt32() : 0;
                int dy = r.TryGetProperty("dy", out var dyv) && dyv.ValueKind == JsonValueKind.Number ? dyv.GetInt32() : 0;
                var ordIn = _orders.FirstOrDefault(o => o.Id == oid);
                if (ordIn != null && ordIn.Mode == "ASSISTED" && ordIn.Shooter.Length > 0)
                {
                    var cl = GetShooter(ordIn.Shooter);
                    bool okP = cl != null && await ShooterPostAsync(cl, "/input", new { type, code, down, dx, dy });
                    Respond(ctx, 200, JsonSerializer.Serialize(new { ok = okP, proxy = "customer" }));
                    return;
                }
                var res = (object)Invoke(new Func<object>(() =>
                {
                    var ord = _orders.FirstOrDefault(o => o.Id == oid);
                    if (ord == null) return new { ok = false, error = "order not found" };
                    ScreenCard card = null;
                    if (ord.Bots.Count > 0) _cardsBy.TryGetValue(ord.Bots[0], out card);
                    if (card == null) return new { ok = false, error = "no screen for order" };
                    if (type == "key") { _ = card.RawKeyAsync(code, down); return (object)new { ok = true, type, code, down }; }
                    if (type == "look") { _ = card.LookAsync(dx, dy); return (object)new { ok = true, type, dx, dy }; }
                    if (type == "stop") { card.EnqueueCmd("M"); return (object)new { ok = true, type }; }
                    if (type == "fire") { card.EnqueueCmd("FR"); return (object)new { ok = true, type }; }
                    if (type == "bomb") { card.EnqueueCmd("BM"); return (object)new { ok = true, type }; }
                    return new { ok = false, error = "unknown input type" };
                }));
                Respond(ctx, 200, JsonSerializer.Serialize(res));
                return;
            }
            if (method == "POST" && path.StartsWith("/api/orders/"))
            {
                var rest = path.Substring("/api/orders/".Length);
                var parts = rest.Split('/', 2);
                var id = parts[0]; var act = parts.Length > 1 ? parts[1] : "";
                var result = Invoke(new Func<object>(() =>
                {
                    var ord = _orders.FirstOrDefault(o => o.Id == id);
                    if (ord == null) return new { ok = false, error = "order not found" };
                    if (act == "extend")
                    {
                        double add = 1;
                        try { using var d = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body); if (d.RootElement.TryGetProperty("hours", out var hh)) add = hh.ValueKind == JsonValueKind.Number ? hh.GetDouble() : double.Parse(hh.GetString() ?? "1"); } catch { }
                        if (ord.ExpiresAt < DateTime.Now) ord.ExpiresAt = DateTime.Now;
                        ord.ExpiresAt = ord.ExpiresAt.AddHours(add);
                        ord.Hours += add;
                        return new { ok = true, state = ord.State, expires = ord.ExpiresAt.ToString("HH:mm:ss") };
                    }
                    if (act == "cancel") { EndOrder(ord, "ลูกค้ายกเลิก"); return new { ok = true, state = ord.State }; }
                    return new { ok = false, error = "unknown action" };
                }));
                Respond(ctx, 200, JsonSerializer.Serialize(result));
                return;
            }
            if (method == "POST" && path == "/api/join")
            {
                using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                var r = doc.RootElement;
                string screen = r.TryGetProperty("screen", out var s) ? s.GetString() ?? "" : "";
                string room = r.TryGetProperty("roomName", out var rn) ? rn.GetString() ?? "" : "";
                string pw = r.TryGetProperty("password", out var p) ? p.GetString() ?? "" : "";
                var card = _cardsBy.Values.FirstOrDefault(c => string.Equals(c.ScreenName, screen, StringComparison.OrdinalIgnoreCase));
                if (card == null) { Respond(ctx, 404, JsonSerializer.Serialize(new { ok = false, error = "screen not found" })); return; }
                var tcs = new TaskCompletionSource<bool>();
                BeginInvoke(new Func<Task>(async () => { try { tcs.SetResult(await card.JoinRoomAsync(room, pw)); } catch (Exception ex) { tcs.SetException(ex); } }));
                var ok = await tcs.Task;
                Respond(ctx, 200, JsonSerializer.Serialize(new { ok, screen, roomName = room }));
                return;
            }
            Respond(ctx, 404, "{\"error\":\"not found\"}");
        }
        catch (Exception ex)
        {
            Respond(ctx, 500, JsonSerializer.Serialize(new { error = ex.Message }));
        }
    }

    static string ReadDoc(string file)
    {
        var root = AppContext.BaseDirectory;
        string proj = null;
        for (var di = new DirectoryInfo(root); di != null; di = di.Parent)
            if (string.Equals(di.Name, "BOT-AUTOKAI", StringComparison.OrdinalIgnoreCase)) { proj = di.FullName; break; }
        var p = Path.Combine(proj ?? "", "docs", file);
        try { if (File.Exists(p)) return File.ReadAllText(p, Encoding.UTF8); } catch { }
        return null;
    }

    const string AdminBridge = """
<script>
(function(){
  function api(p,m,b){return fetch(p,{method:m||'GET',headers:{'Content-Type':'application/json'},body:b?JSON.stringify(b):undefined}).then(function(r){return r.json();});}
  var toast=document.createElement('div');
  toast.style.cssText='position:fixed;right:14px;bottom:14px;z-index:99999;background:#12161f;border:1px solid #2a3245;color:#e8ecf4;padding:10px 14px;border-radius:8px;font:13px system-ui;display:none;max-width:360px';
  document.body.appendChild(toast);
  function say(t){toast.style.display='block';toast.textContent=t;clearTimeout(toast._t);toast._t=setTimeout(function(){toast.style.display='none';},5000);}
  document.addEventListener('click', function(ev){
    var el=ev.target.closest && ev.target.closest('#btn-save-screen, #btn-all-start, #btn-all-stop');
    if(!el) return;
    ev.preventDefault(); ev.stopImmediatePropagation();
    if(el.id==='btn-all-start'){ api('/api/screens/open-all','POST',{}).then(function(){say('เปิดจอทั้งหมด');}); return; }
    if(el.id==='btn-all-stop'){ api('/api/screens/close-all','POST',{}).then(function(){say('ปิดจอทั้งหมด');}); return; }
    var f=document.getElementById('new-screen-form'); if(!f) return;
    var ins=[].slice.call(f.querySelectorAll('input')), name='', user='', pass='', pass2='';
    ins.forEach(function(i){
      if(i.type==='checkbox') return;
      var v=(i.value||'').trim(), ph=i.placeholder||'';
      if(!v) return;
      if(i.classList.contains('mono') && /^BOT-/.test(v)) name=v;
      else if(ph.indexOf('ชื่อผู้ใช้')>=0) user=v;
      else if(i.type==='password'){ if(!pass) pass=v; else pass2=v; }
    });
    var fps=60, w=854, h=480;
    [].slice.call(f.querySelectorAll('select')).forEach(function(s){
      var v=(s.value||'').trim();
      if(v==='30'||v==='60'||v==='120') fps=parseInt(v);
      if(v==='ไม่จำกัด') fps=0;
      if(v.indexOf('×')>=0){ var p=v.split('×'); if(p.length===2){ w=parseInt(p[0]); h=parseInt(p[1]); } }
    });
    if(!name){ name='BOT-'+String(Math.floor(Math.random()*90+10)); }
    api('/api/screens','POST',{name:name,user:user,pass:pass,user2:'',pass2:pass2,fps:fps,w:w||854,h:h||480,dpi:100}).then(function(r){ say(r.ok?('สร้างจอ '+r.name+' และเปิดแล้ว'):('error '+(r.error||''))); });
  }, true);
})();
</script>
""";

    const string CustomerBridge = """
<script>
(function(){
  function api(p,m,b){return fetch(p,{method:m||'GET',headers:{'Content-Type':'application/json'},body:b?JSON.stringify(b):undefined}).then(function(r){return r.json();});}
  var box=document.createElement('div');
  box.style.cssText='position:fixed;right:14px;bottom:14px;z-index:99999;background:#12161f;border:1px solid #2a3245;color:#e8ecf4;padding:10px 14px;border-radius:8px;font:13px system-ui;max-width:380px;display:none;white-space:pre-line';
  document.body.appendChild(box);
  function say(t){box.style.display='block';box.textContent=t;}
  document.addEventListener('click', function(ev){
    var el=ev.target.closest && ev.target.closest('#v-c-order .btn.pri[data-goto="c-status"]');
    if(!el) return;
    var pkgEl=document.querySelector('.pkg.on');
    var count=parseInt((pkgEl&&pkgEl.dataset.pkg)||(document.getElementById('ord-pkg')||{}).textContent||'3')||3;
    var durTxt=(document.getElementById('ord-dur')||{}).value||'1';
    var hours=parseFloat(durTxt)|| parseFloat(durTxt.replace(/[^0-9.]/g,''))||1;
    var rnDef=document.getElementById('rn-def'), rnInp=document.getElementById('rn-inp');
    var roomName=(rnDef&&rnDef.checked)?'':((rnInp&&rnInp.value)||'').trim();
    say('กำลังสั่งเช่า '+count+' บอท '+(hours||1)+' ชม...');
    api('/api/orders','POST',{count:count,hours:hours||1,roomName:roomName,password:''}).then(function(r){
      say('ออเดอร์ '+r.id+'\nสถานะ: '+r.state+'\nห้อง: '+(r.roomName||'-')+'\n'+(r.note||''));
    });
  }, true);
  setInterval(function(){
    api('/api/state').then(function(s){
      if(!s.orders||!s.orders.length) return;
      var o=s.orders[0];
      var el=box; if(el.style.display==='none') el.style.display='block';
      el.textContent='ออเดอร์ '+o.id+' · '+o.state+'\nห้อง '+o.roomName+' · รหัส '+(o.roomPw||'-')+' · บอท '+o.count+' ['+(o.bots||[]).join(', ')+']\n'+(o.note||'')+(o.leftSec?'\nเหลือ '+Math.floor(o.leftSec/60)+'น '+(o.leftSec%60)+'วิ':'');
    });
  }, 1500);
})();
</script>
""";

    const string CustomerHtml = """
<!doctype html><html lang="th"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>BOT-AUTOKAI — ลูกค้า</title>
<style>
*{box-sizing:border-box}body{margin:0;background:#0b0d12;color:#e8ecf4;font-family:system-ui,"Segoe UI",sans-serif;padding:18px}.wrap{max-width:620px;margin:0 auto}
h1{font-size:20px;margin:0 0 4px}.sub{color:#8e96a8;font-size:12px;margin-bottom:16px}.card{background:#12161f;border:1px solid #1e2433;border-radius:12px;padding:16px;margin-bottom:12px}
.view{display:none}.view.on{display:block}.row{display:grid;grid-template-columns:1fr 1fr;gap:10px}.field{margin-top:10px}label{display:block;font-size:12px;color:#8e96a8;margin-bottom:4px}
input,select{width:100%;padding:10px;background:#0e121a;border:1px solid #2a3245;border-radius:8px;color:#e8ecf4;font:inherit}
button{padding:11px 16px;background:#5b8cff;border:0;border-radius:8px;color:#fff;font-weight:700;cursor:pointer;font:inherit}button.sec{background:#1e2434;color:#e8ecf4;margin-left:6px}button:disabled{opacity:.45;cursor:not-allowed}
.pkg{display:flex;justify-content:space-between;align-items:center;padding:14px;border:1px solid #2a3245;border-radius:10px;margin-top:10px;cursor:pointer;background:#0e121a}.pkg.on{border-color:#5b8cff;background:#141c33}.pkg b{font-size:16px}.pkg small{display:block;color:#8e96a8;font-size:12px;margin-top:3px}
.opt{padding:12px;border:1px solid #2a3245;border-radius:10px;margin-top:8px;cursor:pointer;background:#0e121a}.opt.on{border-color:#5b8cff;background:#141c33}.opt b{display:block;font-size:14px}.opt small{color:#8e96a8;font-size:12px}
.pill{display:inline-block;padding:3px 10px;border-radius:99px;font-size:12px;font-weight:700;background:#3a3016;color:#ffd479}.pill.on{background:#163a26;color:#8fe3a8}.pill.bad{background:#3a1616;color:#ff9c9c}
.room{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-top:12px}.room div{background:#0e121a;border:1px solid #1e2433;border-radius:8px;padding:10px;text-align:center}.room .k{font-size:11px;color:#8e96a8}.room .v{font-size:16px;font-weight:700;margin-top:3px;word-break:break-all}
.timer{font-size:28px;font-weight:800;margin-top:12px;letter-spacing:1px}.note{color:#8e96a8;font-size:12px;margin-top:6px}
.cmdrow{display:grid;grid-template-columns:repeat(5,1fr);gap:6px;margin-top:8px}.cmdrow button{margin:0;padding:9px 0;background:#1e2434;color:#e8ecf4;font-weight:600;font-size:13px}
.log{font-family:ui-monospace,Consolas,monospace;font-size:12px;color:#9fb0c8;background:#0e121a;border:1px solid #1e2433;border-radius:8px;padding:8px;margin-top:8px;max-height:140px;overflow:auto;white-space:pre-wrap}
.link{color:#8fb0ff;font-size:12px;cursor:pointer;text-decoration:underline;margin-left:8px}
</style></head><body><div class="wrap">
<h1>🎮 BOT-AUTOKAI — ลูกค้า</h1><div class="sub" id="who">—</div>

<section class="view on" id="v-login"><div class="card">
<b>เข้าสู่ระบบลูกค้า</b>
<div class="field"><label>ชื่อผู้ใช้ (ใช้ระบุตัวตนในระบบทดสอบ)</label><input id="cname" placeholder="เช่น somchai"></div>
<button onclick="login()">เข้าสู่ระบบ</button> <a class="link" href="/admin">แอดมิน</a>
</div></section>

<section class="view" id="v-pkg"><div class="card">
<b>เลือกแพ็กเกจ</b>
<div class="pkg" data-pkg="3" onclick="pickPkg(this)"><span><b>3 ไก่</b><small>หัวห้อง 1 + ไก่ 2</small></span><span>เลือก ›</span></div>
<div class="pkg" data-pkg="8" onclick="pickPkg(this)"><span><b>8 ไก่</b><small>หัวห้อง 1 + ไก่ 7 · เต็มห้อง</small></span><span>เลือก ›</span></div>
<div class="pkg" data-pkg="1" onclick="pickPkg(this)"><span><b>ทดสอบ 1 บอท</b><small>จอเดียว</small></span><span>เลือก ›</span></div>
</div></section>

<section class="view" id="v-order"><div class="card">
<b>ตั้งค่าออเดอร์ — <span id="o-pkg">-</span></b> <a class="link" onclick="go('v-pkg')">เปลี่ยนแพ็กเกจ</a>
<b style="display:block;margin-top:14px">โหมด</b>
<div class="opt on" data-mode="SELF" onclick="pickOpt(this,'mode')"><b>ปั้มเอง (SELF)</b><small>ได้ชื่อห้อง + รหัส เข้าไปยิงไก่เอง; สั่งบอทผ่านแชท #FR #D #A #M</small></div>
<div class="opt" data-mode="ASSISTED" onclick="pickOpt(this,'mode')"><b>ฝากปั้ม (ASSISTED)</b><small>บอท shooter login บัญชีเกมลูกค้าเอง (profile แยกต่อลูกค้า) + ไก่ครบชุด · ดูจอสด/กดบังคับจากหน้านี้</small></div>
<div id="custacc" style="display:none">
<div class="row">
<div class="field"><label>บัญชีเกมลูกค้า — username</label><input id="c-user" autocomplete="off"></div>
<div class="field"><label>รหัสผ่านเกมลูกค้า</label><input id="c-pass" type="password" autocomplete="off"></div>
</div>
<div class="note">ใช้ login แทนลูกค้าใน profile เฉพาะบัญชีนี้ — ลบจอ shooter อัตโนมัติเมื่อจบออเดอร์</div>
</div>
<div class="row">
<div class="field"><label>ระยะเวลา (ชม.)</label><input id="o-hours" type="number" value="1" min="0.25" step="0.25"></div>
<div class="field"><label>ชื่อห้อง (เว้นว่าง = #K-auto)</label><input id="o-room" placeholder="#K-01"></div>
</div>
<div class="field"><label>รหัสห้อง (เว้นว่าง = ไม่มีรหัส)</label><input id="o-pw" placeholder="เช่น 5521"></div>
<button id="btn-order" onclick="placeOrder()" style="margin-top:14px">ยืนยันจอง</button> <span id="o-msg" class="note"></span>
</div></section>

<section class="view" id="v-status"><div class="card">
<div style="display:flex;justify-content:space-between;align-items:center"><b>ออเดอร์ <span id="s-id">-</span></b><span class="pill" id="s-state">-</span></div>
<div class="room"><div><div class="k">ห้อง</div><div class="v" id="s-room">-</div></div><div><div class="k">รหัส</div><div class="v" id="s-pw">-</div></div><div><div class="k">บอท</div><div class="v" id="s-bots">-</div></div></div>
<div class="timer" id="s-timer">--:--</div>
<div class="note" id="s-note">-</div>
<div id="assistbox" style="display:none;margin-top:12px"><b style="font-size:14px">จอลูกค้า (ASSISTED · live mirror)</b> <span class="note" id="assistwho"></span><br><img id="assistimg" style="width:100%;border-radius:8px;border:1px solid #1e2433;margin-top:6px" alt="live">
<div class="row" style="margin-top:8px">
<div class="field"><label>บัญชีเกมลูกค้า (แก้ได้)</label><input id="c-user2" autocomplete="off" placeholder="username"></div>
<div class="field"><label>รหัสผ่านเกม</label><input id="c-pass2" type="password" autocomplete="off" placeholder="password"></div>
</div>
<button class="sec" style="margin-left:0" onclick="saveCreds2()">💾 บันทึกรหัสลูกค้า</button> <span class="note" id="creds2-msg"></span>
<div class="note" style="margin-top:8px">บังคับด้วยมือ (hold = กดค้าง)</div>
<div class="cmdrow" style="grid-template-columns:repeat(4,1fr)">
<button id="mW" onpointerdown="holdKey('KeyW',1,this)" onpointerup="holdKey('KeyW',0,this)" onpointerleave="holdKey('KeyW',0,this)">▲ W</button>
<button id="mA" onpointerdown="holdKey('KeyA',1,this)" onpointerup="holdKey('KeyA',0,this)" onpointerleave="holdKey('KeyA',0,this)">◀ A</button>
<button id="mS" onpointerdown="holdKey('KeyS',1,this)" onpointerup="holdKey('KeyS',0,this)" onpointerleave="holdKey('KeyS',0,this)">▼ S</button>
<button id="mD" onpointerdown="holdKey('KeyD',1,this)" onpointerup="holdKey('KeyD',0,this)" onpointerleave="holdKey('KeyD',0,this)">▶ D</button>
</div>
<div class="cmdrow" style="grid-template-columns:repeat(3,1fr)">
<button onpointerdown="lookHold(-1,this)" onpointerup="lookStop(this)" onpointerleave="lookStop(this)">⟲ หันซ้าย</button>
<button onpointerdown="lookHold(1,this)" onpointerup="lookStop(this)" onpointerleave="lookStop(this)">⟳ หันขวา</button>
<button onpointerdown="rawInput({type:'unlock'})">🖱 ปล่อยเมาส์</button>
</div>
<div class="cmdrow" style="grid-template-columns:repeat(3,1fr)">
<button onpointerdown="rawInput({type:'fire'})">🔥 ยิง (#FR)</button>
<button onpointerdown="rawInput({type:'bomb'})">💣 ระเบิด (#BM)</button>
<button onpointerdown="rawInput({type:'stop'})">■ หยุดทั้งหมด</button>
</div></div>
<div style="margin-top:12px"><button class="sec" onclick="ext()">+1 ชม.</button><button class="sec" onclick="cancelOrder()">ยกเลิก</button><button class="sec" onclick="go('v-pkg')">เช่าใหม่</button></div>
<div style="margin-top:14px"><b style="font-size:14px">ส่งคำสั่งบอท</b>
<div class="cmdrow"><button onclick="sendCmd('#FR')">#FR ยิง</button><button onclick="sendCmd('#D')">#D ขวา</button><button onclick="sendCmd('#A')">#A ซ้าย</button><button onclick="sendCmd('#M')">#M หยุด</button><button onclick="sendCmd('#W')">#W เดิน</button></div>
<div class="cmdrow"><button onclick="sendCmd('#W')">#W ขอหัวห้อง</button><button onclick="sendCmd('#BM')">#BM ระเบิด</button><button onclick="sendCmd('#R')">#R พร้อม(สุ่ม)</button><button onclick="sendCmd('#S')">#S พร้อม(ตลอด)</button><button onclick="sendCmd('#Y')">#Y ไม่พร้อม</button><button onclick="sendCmd('#E')">#E ออก</button></div>
<div class="log" id="cmd-log">-</div></div>
</div></section>

<script>
let state={name:'',pkg:3,mode:'SELF',orderId:'',busy:false};
function $(i){return document.getElementById(i);}
function go(v){document.querySelectorAll('.view').forEach(e=>e.classList.toggle('on',e.id===v));}
function login(){const n=($('cname').value||'').trim()||('cust'+Math.floor(Math.random()*900+100));state.name=n;$('who').textContent='ลูกค้า: '+n;go('v-pkg');}
function pickPkg(el){document.querySelectorAll('.pkg').forEach(e=>e.classList.remove('on'));el.classList.add('on');state.pkg=+el.dataset.pkg;$('o-pkg').textContent=state.pkg+' ไก่';go('v-order');}
function pickOpt(el,kind){document.querySelectorAll('.opt[data-'+kind+']').forEach(e=>e.classList.remove('on'));el.classList.add('on');state[kind]=el.dataset[kind];if(kind==='mode'){$('custacc').style.display=state.mode==='ASSISTED'?'block':'none';}}
async function api(p,m,b){const r=await fetch(p,{method:m||'GET',headers:{'Content-Type':'application/json'},body:b?JSON.stringify(b):undefined});return r.json();}
async function placeOrder(){
 if(state.busy)return;
 state.busy=true;$('btn-order').disabled=true;$('o-msg').textContent='กำลังสั่ง...';
 try{
  const r=await api('/api/orders','POST',{count:state.pkg,hours:parseFloat($('o-hours').value)||1,roomName:($('o-room').value||'').trim(),password:$('o-pw').value||'',customer:state.name,mode:state.mode,custUser:($('c-user').value||'').trim(),custPass:$('c-pass').value||''});
  if(r.id){state.orderId=r.id;go('v-status');$('s-id').textContent=r.id;log('ออเดอร์ '+r.id+': '+r.state+' '+(r.note||''));}
  else {$('o-msg').textContent=r.error||JSON.stringify(r);}
 }catch(e){$('o-msg').textContent='error '+e;}
 state.busy=false;$('btn-order').disabled=false;
}
function log(t){const l=$('cmd-log');l.textContent=(l.textContent==='-'?'':l.textContent+'\n')+new Date().toTimeString().slice(0,8)+' '+t;l.scrollTop=l.scrollHeight;}
async function sendCmd(cmd){log('ส่ง '+cmd);try{const r=await api('/api/orders/'+state.orderId+'/cmd','POST',{text:cmd});log(r.ok?('ok '+r.cmd+' → '+r.bots+' บอท'):('ไม่สำเร็จ: '+(r.error||'')));}catch(e){log('error '+e);}}
async function rawInput(b){if(!state.orderId)return;try{await api('/api/orders/'+state.orderId+'/input','POST',b);}catch(e){log('input error '+e);}}
async function saveCreds2(){if(!state.orderId)return;const u=($('c-user2').value||'').trim(),p=$('c-pass2').value||'';if(!u&&!p){$('creds2-msg').textContent='ใส่ user หรือ pass ก่อน';return;}try{const r=await api('/api/orders/'+state.orderId+'/creds','POST',{user:u,pass:p});$('creds2-msg').textContent=r.ok?'บันทึกแล้ว — โปรแกรมลูกค้าใช้รหัสใหม่รอบหน้า':'ไม่สำเร็จ';log('แก้รหัสลูกค้า: '+u);}catch(e){$('creds2-msg').textContent='error '+e;}}
async function holdKey(code,down,el){if(el)el.style.background=down?'#2b4fa8':'#1e2434';await rawInput({type:'key',code:code,down:!!down});}
const _lookTimers={};
function lookHold(dir,el){if(el)el.style.background='#2b4fa8';if(_lookTimers[el.id||(el.id='lk'+Math.random())])return;const id=el.id;async function step(){if(!_lookTimers[id])return;await rawInput({type:'look',dx:dir*60,dy:0});_lookTimers[id]=setTimeout(step,120);}step();_lookTimers[id]=1;}
function lookStop(el){if(el)el.style.background='#1e2434';if(el&&el.id)delete _lookTimers[el.id];}
async function ext(){if(!state.orderId)return;const r=await api('/api/orders/'+state.orderId+'/extend','POST',{hours:1});log('ต่อเวลา: '+JSON.stringify(r));}
async function cancelOrder(){if(!state.orderId)return;const r=await api('/api/orders/'+state.orderId+'/cancel','POST',{});log('ยกเลิก: '+JSON.stringify(r));}
function fmt(s){s=Math.max(0,s|0);const m=(s/60)|0,x=s%60;return m+':'+String(x).padStart(2,'0');}
setInterval(async()=>{
 if(!state.orderId)return;
 try{
  const s=await api('/api/state');const o=(s.orders||[]).find(x=>x.id===state.orderId);if(!o)return;
  $('s-state').textContent=o.state;$('s-state').className='pill '+(o.state==='ACTIVE'?'on':o.state==='FAILED'||o.state==='ENDED'?'bad':'');
  $('s-room').textContent=o.roomName||'-';$('s-pw').textContent=o.roomPw||'(ไม่มี)';$('s-bots').textContent=(o.bots||[]).length+'/'+o.count;
  $('s-timer').textContent=o.state==='ACTIVE'?fmt(o.leftSec):(o.state==='RECONNECTING'?'FREEZE · '+fmt(o.leftSec):'--:--');
  $('s-note').textContent=(o.note||'')+(o.state==='RECONNECTING'?' · หัวห้องหลุด ระบบจับเวลาให้แล้ว':'');
  const sh=o.shooter||'';
  const head=(o.bots&&o.bots.length)?o.bots[0]:'';
  if(o.mode==='ASSISTED' && (sh||head) && (o.state==='ACTIVE'||o.state==='RECONNECTING'||o.state==='PROVISIONING')){
    $('assistbox').style.display='block';
    $('assistwho').textContent='· '+(sh?('โปรแกรมลูกค้า: '+sh+(o.shooterOnline?' (online)':' (offline)')):('head: '+head));
    $('assistimg').src=(sh?('/api/orders/'+encodeURIComponent(o.id)+'/shot'):('/api/screens/'+encodeURIComponent(head)+'/shot'))+'?t='+Date.now();
  } else { $('assistbox').style.display='none'; }
 }catch(e){}
},1500);
</script></div></body></html>
""";

    const string PortalHtml = """
<!doctype html><html lang="th"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>BOT-AUTOKAI — ลูกค้า</title>
<style>body{font-family:system-ui,Segoe UI,sans-serif;background:#0b0d12;color:#e8ecf4;margin:0;padding:18px}*{box-sizing:border-box}h1{font-size:18px;margin:0 0 12px}.card{background:#12161f;border:1px solid #1e2433;border-radius:10px;padding:14px;margin-bottom:12px;max-width:760px}label{display:block;font-size:12px;color:#8e96a8;margin:8px 0 4px}input,select,button{font:inherit}input,select{width:100%;padding:8px;background:#0e121a;border:1px solid #2a3245;border-radius:6px;color:#e8ecf4}button{margin-top:12px;padding:9px 16px;background:#5b8cff;border:0;border-radius:6px;color:#fff;font-weight:600;cursor:pointer}button.sec{background:#1e2434;color:#e8ecf4;margin-left:6px}.row{display:grid;grid-template-columns:1fr 1fr;gap:10px}.pill{display:inline-block;padding:2px 8px;border-radius:99px;font-size:11px;background:#1e2434;margin-right:4px}.on{background:#163a26;color:#8fe3a8}.bad{background:#3a1616;color:#ff9c9c}.warn{background:#3a3016;color:#ffd479}.ord{border-top:1px solid #1e2433;padding:10px 0}.small{font-size:12px;color:#8e96a8}code{background:#0e121a;padding:1px 5px;border-radius:4px}</style></head><body>
<h1>🎮 BOT-AUTOKAI — หน้าเช่าปั้ม (ทดสอบ)</h1>
<div style="margin-bottom:12px;font-size:13px"><a href="/admin" style="color:#8fb0ff">Admin UXUI</a> · <a href="/customer" style="color:#8fb0ff">Customer UXUI</a> · <a href="/flows" style="color:#8fb0ff">Flow diagrams</a></div>
<div class="card"><b>จอ/บอทในเครื่อง</b><div id="screens" class="small" style="margin-top:8px">-</div></div>
<div class="card"><b>สั่งเช่า</b>
<div class="row"><div><label>จำนวนบอท (รวมหัวห้อง)</label><select id="count"><option>1</option><option selected>3</option><option>8</option></select></div><div><label>ชั่วโมง</label><input id="hours" type="number" value="1" min="0.1" step="0.5"></div></div>
<div class="row"><div><label>ชื่อห้อง (เว้นว่าง = #K-auto)</label><input id="roomName" placeholder="#K-01"></div><div><label>รหัสห้อง</label><input id="pw" placeholder=""></div></div>
<button onclick="rent()">เช่า / สร้างห้อง</button> <span id="msg" class="small"></span></div>
<div class="card"><b>ออเดอร์</b><div id="orders"></div></div>
<script>
async function api(p,m,b){const r=await fetch(p,{method:m||'GET',headers:{'Content-Type':'application/json'},body:b?JSON.stringify(b):undefined});return r.json();}
async function refresh(){
 const s=await api('/api/state');
 document.getElementById('screens').innerHTML=s.screens.map(x=>'<span class="pill '+(x.online?'on':'bad')+'">'+x.name+' · '+(x.online?'online':'offline')+(x.busy?' · ถูกจอง '+x.order:'')+'</span>').join('')||'ไม่มีจอ';
 document.getElementById('orders').innerHTML=s.orders.map(o=>'<div class="ord"><b>'+o.id+'</b> <span class="pill '+(o.state==='ACTIVE'?'on':o.state==='FAILED'||o.state==='ENDED'?'bad':'warn')+'">'+o.state+'</span> ห้อง <code>'+o.roomName+'</code> รหัส <code>'+o.roomPw+'</code> · '+o.count+' บอท ['+o.bots.join(', ')+']<br><span class="small">'+o.note+' · เหลือ '+(o.leftSec?Math.floor(o.leftSec/60)+'น '+(o.leftSec%60)+'วิ':'-')+'</span><br>'+(o.state==='ACTIVE'||o.state==='RECONNECTING'?'<button class="sec" onclick="ext(\''+o.id+'\')">+1 ชม.</button>':'')+(o.state!=='ENDED'&&o.state!=='FAILED'?'<button class="sec" onclick="cancel_(\''+o.id+'\')">ยกเลิก</button>':'')+'</div>').join('')||'<span class="small">ยังไม่มีออเดอร์</span>';
}
async function rent(){document.getElementById('msg').textContent='...';const r=await api('/api/orders','POST',{count:+document.getElementById('count').value,hours:+document.getElementById('hours').value,roomName:document.getElementById('roomName').value,password:document.getElementById('pw').value});document.getElementById('msg').textContent=r.id+' → '+r.state+' '+(r.note||'');refresh();}
async function ext(id){await api('/api/orders/'+id+'/extend','POST',{hours:1});refresh();}
async function cancel_(id){await api('/api/orders/'+id+'/cancel','POST',{});refresh();}
refresh();setInterval(refresh,1500);
</script></body></html>
""";
}

sealed class ScreenDialog : Form
{
    public ScreenCfg Cfg { get; private set; }
    readonly TextBox _name = new(), _u = new(), _p = new() { UseSystemPasswordChar = true }, _u2 = new(), _p2 = new() { UseSystemPasswordChar = true };
    readonly CheckBox _auto = new() { Text = "auto-relogin (ใช้รหัสหลัก → สำรอง)", Checked = true };
    readonly ComboBox _fps = new() { DropDownStyle = ComboBoxStyle.DropDownList };
    readonly ComboBox _res = new() { DropDownStyle = ComboBoxStyle.DropDownList };
    readonly ComboBox _dpi = new() { DropDownStyle = ComboBoxStyle.DropDown };
    readonly string _defaultName;
    readonly Func<string, bool> _isTaken;

    public ScreenDialog(ScreenCfg existing, string defaultName, Func<string, bool> isTaken)
    {
        _defaultName = defaultName;
        _isTaken = isTaken;
        Text = existing == null ? "เพิ่มจอใหม่" : "แก้ไขจอ — " + existing.Name;
        Width = 470; Height = 470;
        StartPosition = FormStartPosition.CenterParent;
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false; MinimizeBox = false;
        BackColor = Color.FromArgb(17, 20, 27); ForeColor = Color.FromArgb(232, 236, 244);

        var layout = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 2, Padding = new Padding(12) };
        layout.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 140));
        layout.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
        Controls.Add(layout);

        void Row(string label, Control c)
        {
            var l = new Label { Text = label, ForeColor = Color.FromArgb(150, 158, 176), AutoSize = true, Anchor = AnchorStyles.Left };
            c.Anchor = AnchorStyles.Left | AnchorStyles.Right;
            layout.RowStyles.Add(new RowStyle(SizeType.Absolute, 36));
            layout.Controls.Add(l);
            layout.Controls.Add(c);
        }

        _fps.Items.AddRange(new object[] { "30", "60", "120", "ไม่จำกัด" });
        _res.Items.AddRange(new object[] { "640×360", "854×480", "960×540", "1280×720" });
        _dpi.Items.AddRange(new object[] { "50%", "75%", "100%", "125%", "150%" });
        _fps.SelectedItem = "60"; _res.SelectedItem = "854×480"; _dpi.Text = "100%";

        Row("ชื่อจอ / บอท", _name);
        Row("Username (หลัก)", _u);
        Row("Password (หลัก)", _p);
        Row("Username (สำรอง)", _u2);
        Row("Password (สำรอง)", _p2);
        Row("FPS lock", _fps);
        Row("Resolution", _res);
        Row("DPI / Scale %", _dpi);

        layout.Controls.Add(new Label { Text = "", AutoSize = true });
        layout.Controls.Add(_auto);

        var ok = new Button { Text = "บันทึก", DialogResult = DialogResult.OK, BackColor = Color.FromArgb(91, 140, 255), ForeColor = Color.White, FlatStyle = FlatStyle.Flat, Height = 32 };
        var cancel = new Button { Text = "ยกเลิก", DialogResult = DialogResult.Cancel, BackColor = Color.FromArgb(30, 36, 52), ForeColor = Color.FromArgb(232, 236, 244), FlatStyle = FlatStyle.Flat, Height = 32 };
        var btns = new FlowLayoutPanel { Dock = DockStyle.Bottom, FlowDirection = FlowDirection.RightToLeft, Height = 46, Padding = new Padding(8) };
        btns.Controls.Add(ok);
        btns.Controls.Add(cancel);
        Controls.Add(btns);
        btns.BringToFront();

        if (existing == null) _name.Text = defaultName;
        if (existing != null)
        {
            _name.Text = existing.Name; _u.Text = existing.User; _p.Text = existing.Pass;
            _u2.Text = existing.User2; _p2.Text = existing.Pass2; _auto.Checked = existing.AutoRelogin;
            _fps.SelectedItem = existing.Fps == 120 ? "120" : existing.Fps == 30 ? "30" : existing.Fps == 0 ? "ไม่จำกัด" : "60";
            var resStr = $"{existing.W}×{existing.H}";
            if (_res.Items.Contains(resStr)) _res.SelectedItem = resStr;
            _dpi.Text = (existing.Dpi <= 0 ? 100 : existing.Dpi) + "%";
        }

        ok.Click += (_, _) =>
        {
            var name = _name.Text.Trim();
            if (name.Length == 0) name = _defaultName;
            if (_isTaken(name)) { MessageBox.Show($"ชื่อ '{name}' ซ้ำกับจออื่น — ตั้งชื่อใหม่"); DialogResult = DialogResult.None; return; }
            var parts = ((string)_res.SelectedItem).Split('×');
            var dpiTxt = _dpi.Text.Trim().Replace("%", "");
            if (!int.TryParse(dpiTxt, out var dpi) || dpi < 25 || dpi > 300) dpi = 100;
            Cfg = new ScreenCfg
            {
                Name = name, User = _u.Text, Pass = _p.Text, User2 = _u2.Text, Pass2 = _p2.Text,
                AutoRelogin = _auto.Checked,
                Fps = _fps.SelectedItem.ToString() == "ไม่จำกัด" ? 0 : int.Parse((string)_fps.SelectedItem),
                W = int.Parse(parts[0]), H = int.Parse(parts[1]), Dpi = dpi
            };
        };
    }
}

sealed class RoomDialog : Form
{
    public string RoomName { get; private set; } = "#K-01";
    public string RoomPw { get; private set; } = "";
    public int Mode { get; private set; }
    public string Map { get; private set; } = "random";
    public bool AutoStart { get; private set; } = true;
    public string WAction { get; private set; } = "swap";
    public int Kills { get; private set; }
    public int Time { get; private set; }
    public int People { get; private set; }
    readonly TextBox _name = new(), _pw = new(), _map = new() { Text = "random" };
    readonly TextBox _kills = new() { Text = "0" }, _time = new() { Text = "0" }, _people = new() { Text = "0" };
    readonly ComboBox _mode = new() { DropDownStyle = ComboBoxStyle.DropDownList };
    readonly ComboBox _wact = new() { DropDownStyle = ComboBoxStyle.DropDownList };
    readonly CheckBox _autoStart = new() { Text = "หัวห้องกดเริ่มเกมเอง (auto-start)", AutoSize = true, Checked = true };

    public RoomDialog(ScreenCfg cfg)
    {
        Text = "สร้างห้อง — " + cfg.Name;
        Width = 440; Height = 470;
        StartPosition = FormStartPosition.CenterParent;
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false; MinimizeBox = false;
        BackColor = Color.FromArgb(17, 20, 27); ForeColor = Color.FromArgb(232, 236, 244);

        var layout = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 2, Padding = new Padding(12) };
        layout.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 110));
        layout.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
        Controls.Add(layout);

        void Row(string label, Control c)
        {
            var l = new Label { Text = label, ForeColor = Color.FromArgb(150, 158, 176), AutoSize = true, Anchor = AnchorStyles.Left };
            c.Anchor = AnchorStyles.Left | AnchorStyles.Right;
            layout.RowStyles.Add(new RowStyle(SizeType.Absolute, 36));
            layout.Controls.Add(l);
            layout.Controls.Add(c);
        }

        _name.Text = string.IsNullOrEmpty(cfg.RoomName) ? "#K-01" : cfg.RoomName;
        _pw.Text = cfg.RoomPw ?? "";
        _map.Text = string.IsNullOrEmpty(cfg.RoomMap) ? "random" : cfg.RoomMap;
        _mode.Items.AddRange(new object[] { "0 Deathmatch", "1 Killing Machine", "2 วางระเบิด", "3 ภารกิจป้องกัน", "4 มัมมี่" });
        _mode.SelectedIndex = Math.Clamp(cfg.RoomMode, 0, 4);
        _wact.Items.AddRange(new object[] { "swap — #W สลับทีม+พร้อม", "reject — #W ไม่ทำอะไร" });
        _wact.SelectedIndex = cfg.WAction == "reject" ? 1 : 0;
        _autoStart.Checked = cfg.AutoStart;
        _kills.Text = (cfg.RoomKills > 0 ? cfg.RoomKills : 0).ToString();
        _time.Text = (cfg.RoomTime > 0 ? cfg.RoomTime : 0).ToString();
        _people.Text = (cfg.RoomPeople > 0 ? cfg.RoomPeople : 0).ToString();
        Row("ชื่อห้อง", _name);
        Row("รหัสผ่าน", _pw);
        Row("โหมด", _mode);
        Row("แผนที่ (data-map)", _map);
        Row("ตัวเลือก (0=default)", _kills);
        Row("time (0=default)", _time);
        Row("people (0=default)", _people);
        Row("#W whisper", _wact);
        layout.Controls.Add(new Label { Text = "", AutoSize = true });
        layout.Controls.Add(_autoStart);

        var ok = new Button { Text = "สร้าง", DialogResult = DialogResult.OK, BackColor = Color.FromArgb(91, 140, 255), ForeColor = Color.White, FlatStyle = FlatStyle.Flat, Height = 32 };
        var cancel = new Button { Text = "ยกเลิก", DialogResult = DialogResult.Cancel, BackColor = Color.FromArgb(30, 36, 52), ForeColor = Color.FromArgb(232, 236, 244), FlatStyle = FlatStyle.Flat, Height = 32 };
        var btns = new FlowLayoutPanel { Dock = DockStyle.Bottom, FlowDirection = FlowDirection.RightToLeft, Height = 46, Padding = new Padding(8) };
        btns.Controls.Add(ok);
        btns.Controls.Add(cancel);
        Controls.Add(btns);
        btns.BringToFront();

        ok.Click += (_, _) =>
        {
            var n = _name.Text.Trim();
            if (n.Length == 0) { MessageBox.Show("ต้องใส่ชื่อห้อง"); DialogResult = DialogResult.None; return; }
            RoomName = n;
            RoomPw = _pw.Text;
            Mode = _mode.SelectedIndex;
            Map = string.IsNullOrWhiteSpace(_map.Text) ? "random" : _map.Text.Trim();
            AutoStart = _autoStart.Checked;
            WAction = _wact.SelectedIndex == 1 ? "reject" : "swap";
            int.TryParse(_kills.Text.Trim(), out var kv); Kills = Math.Max(0, kv);
            int.TryParse(_time.Text.Trim(), out var tv); Time = Math.Max(0, tv);
            int.TryParse(_people.Text.Trim(), out var pv); People = Math.Max(0, pv);
        };
    }
}

sealed partial class ScreenCard : UserControl
{
    readonly MainForm _main;
    readonly ScreenCfg _cfg;
    CoreWebView2Controller _ctrl;
    CoreWebView2 _core;
    CoreWebView2Environment _ownEnv;
    readonly Label _title = new() { AutoSize = true, Font = new Font("Segoe UI", 9.5f, FontStyle.Bold), ForeColor = Color.FromArgb(232, 236, 244) };
    readonly Label _state = new() { AutoSize = true, ForeColor = Color.FromArgb(150, 158, 176), Font = new Font("Segoe UI", 8.5f) };
    readonly Label _fpsLabel = new() { AutoSize = true, ForeColor = Color.FromArgb(140, 230, 170), Font = new Font("Segoe UI", 8.5f, FontStyle.Bold) };
    readonly Panel _host = new() { BackColor = Color.FromArgb(6, 8, 12), Dock = DockStyle.Fill, AutoScroll = false };
    readonly FlowLayoutPanel _btns = new() { Dock = DockStyle.Bottom, Height = 36, BackColor = Color.FromArgb(17, 20, 27), Padding = new Padding(4, 2, 4, 2) };
    readonly FlowLayoutPanel _cfgRow = new() { Dock = DockStyle.Bottom, Height = 34, BackColor = Color.FromArgb(22, 27, 40), Padding = new Padding(4, 2, 4, 2) };
    readonly ComboBox _resCombo = new() { DropDownStyle = ComboBoxStyle.DropDownList, Width = 84, Font = new Font("Segoe UI", 8f) };
    readonly ComboBox _fpsCombo = new() { DropDownStyle = ComboBoxStyle.DropDownList, Width = 46, Font = new Font("Segoe UI", 8f) };
    readonly ComboBox _dpiCombo = new() { DropDownStyle = ComboBoxStyle.DropDown, Width = 50, Font = new Font("Segoe UI", 8f) };
    readonly TextBox _passBox = new() { UseSystemPasswordChar = true, Width = 70, Font = new Font("Segoe UI", 8.5f), PlaceholderText = "รหัสบอท" };
    readonly CheckBox _autoChk = new() { Text = "auto", AutoSize = true, ForeColor = Color.FromArgb(150, 158, 176), Font = new Font("Segoe UI", 8f) };
    readonly CheckBox _roomChk = new() { Text = "ห้อง", AutoSize = true, ForeColor = Color.FromArgb(150, 158, 176), Font = new Font("Segoe UI", 8f) };
    readonly System.Windows.Forms.Timer _tickTimer = new() { Interval = 500 };
    readonly System.Windows.Forms.Timer _fpsTimer = new() { Interval = 2000 };
    bool _open, _busyLogin, _roomBusy, _busyAuto, _busyFps;
    int _fails, _loginFails, _usingBackup;
    int _throttleRate = 1, _measuredFps;
    DateTime _nextLoginAt = DateTime.MinValue, _lockUntil = DateTime.MinValue, _popupClickAt = DateTime.MinValue, _nextRoomTry = DateTime.MinValue, _reconnectAt = DateTime.MinValue;
    string _lastLine = "";
    Form _fsForm;
    Panel _fsHost;
    public string ScreenName => _cfg.Name;
    public bool Busy;
    public string AssignedOrder = "";
    public string CustomerTag = "";
    public bool IsOnline => _open && _core != null && !_busyLogin;

    public ScreenCard(MainForm main, ScreenCfg cfg)
    {
        _main = main; _cfg = cfg;
        Width = 480; Height = 372;
        Margin = new Padding(8);
        BackColor = Color.FromArgb(18, 22, 31);
        BorderStyle = BorderStyle.FixedSingle;

        var top = new Panel { Dock = DockStyle.Top, Height = 26, Padding = new Padding(8, 4, 8, 0), BackColor = Color.FromArgb(22, 27, 40) };
        top.Controls.Add(_title);
        top.Controls.Add(_state);
        top.Controls.Add(_fpsLabel);
        _title.Location = new System.Drawing.Point(8, 5);
        _state.Location = new System.Drawing.Point(140, 7);
        top.Resize += (_, _) => _fpsLabel.Location = new System.Drawing.Point(Math.Max(0, top.Width - _fpsLabel.Width - 8), 6);

        _resCombo.Items.AddRange(new object[] { "640×360", "854×480", "960×540", "1280×720" });
        _fpsCombo.Items.AddRange(new object[] { "30", "60", "120", "0" });
        _dpiCombo.Items.AddRange(new object[] { "50%", "75%", "100%", "125%", "150%" });
        _cfgRow.Controls.Add(new Label { Text = "📐", AutoSize = true, ForeColor = Color.FromArgb(150, 158, 176), Margin = new Padding(2, 5, 0, 0) });
        _cfgRow.Controls.Add(_resCombo);
        _cfgRow.Controls.Add(new Label { Text = "FPS", AutoSize = true, ForeColor = Color.FromArgb(150, 158, 176), Margin = new Padding(4, 5, 0, 0) });
        _cfgRow.Controls.Add(_fpsCombo);
        _cfgRow.Controls.Add(new Label { Text = "DPI", AutoSize = true, ForeColor = Color.FromArgb(150, 158, 176), Margin = new Padding(4, 5, 0, 0) });
        _cfgRow.Controls.Add(_dpiCombo);
        _cfgRow.Controls.Add(new Label { Text = "🔑", AutoSize = true, ForeColor = Color.FromArgb(150, 158, 176), Margin = new Padding(4, 5, 0, 0) });
        _cfgRow.Controls.Add(_passBox);
        _cfgRow.Controls.Add(_autoChk);
        _cfgRow.Controls.Add(_roomChk);
        var save = new Button { Text = "💾", Width = 30, Height = 24, FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(30, 36, 52), ForeColor = Color.FromArgb(232, 236, 244), Margin = new Padding(2, 1, 0, 0) };
        save.FlatAppearance.BorderColor = Color.FromArgb(42, 50, 68);
        save.Click += (_, _) => SaveInline();
        _cfgRow.Controls.Add(save);

        var tips = new ToolTip();
        Button Btn(string icon, string tip, EventHandler h) { var b = MakeBtn(icon, h); b.AutoSize = false; b.Width = 34; tips.SetToolTip(b, tip); return b; }
        _btns.Controls.Add(Btn("▶", "เปิดจอ", async (_, _) => await OpenAsync()));
        _btns.Controls.Add(Btn("■", "ปิดจอ", (_, _) => CloseScreen()));
        _btns.Controls.Add(Btn("⛶", "เต็มจอ", (_, _) => ToggleFullScreen()));
        _btns.Controls.Add(Btn("🏠", "สร้างห้อง", async (_, _) =>
        {
            using var d = new RoomDialog(_cfg);
            if (d.ShowDialog(FindForm()) != DialogResult.OK) return;
            _cfg.RoomName = d.RoomName; _cfg.RoomPw = d.RoomPw; _cfg.RoomMode = d.Mode; _cfg.RoomMap = d.Map;
            _cfg.AutoStart = d.AutoStart; _cfg.WAction = d.WAction;
            _cfg.RoomKills = d.Kills; _cfg.RoomTime = d.Time; _cfg.RoomPeople = d.People;
            _main.SaveScreen(_cfg);
            var r = await CreateRoomAsync(d.RoomName, d.RoomPw, d.Mode, d.Map);
            MessageBox.Show(r, "สร้างห้อง — " + _cfg.Name);
        }));
        _btns.Controls.Add(Btn("⟳", "โหลดหน้าใหม่", async (_, _) => { if (_core != null) _core.Reload(); }));
        _btns.Controls.Add(Btn("🔍", "ตรวจหน้า (dump DOM)", async (_, _) => MessageBox.Show(await DiagnoseAsync(), "ตรวจหน้า — " + _cfg.Name)));
        _btns.Controls.Add(Btn("📋", "copy DOM", async (_, _) => MessageBox.Show(await CopyDomAsync(), "copy DOM — " + _cfg.Name)));
        _btns.Controls.Add(Btn("🔑", "บัญชี / ตั้งค่า", (_, _) => _main.EditScreen(_cfg)));
        _btns.Controls.Add(Btn("🗑", "ลบจอ", (_, _) => { if (MessageBox.Show("ลบจอนี้?", "BOT-AUTOKAI", MessageBoxButtons.YesNo) == DialogResult.Yes) _main.RemoveScreen(_cfg); }));

        Controls.Add(_host);
        Controls.Add(_cfgRow);
        Controls.Add(_btns);
        Controls.Add(top);
        _host.Resize += (_, _) => { if (_fsForm == null) ApplyLive(); };
        _host.Scroll += (_, _) => { _host.AutoScrollPosition = new Point(0, 0); };
        _resCombo.SelectedIndexChanged += (_, _) => SaveInline();
        _fpsCombo.SelectedIndexChanged += (_, _) => SaveInline();
        _dpiCombo.SelectedIndexChanged += (_, _) => SaveInline();
        _dpiCombo.Leave += (_, _) => SaveInline();
        _autoChk.CheckedChanged += (_, _) => SaveInline();
        _roomChk.CheckedChanged += (_, _) => SaveInline();
        _passBox.Leave += (_, _) => SaveInline();
        _passBox.KeyDown += (_, e) => { if (e.KeyCode == Keys.Enter) { SaveInline(); e.SuppressKeyPress = true; } };

        _tickTimer.Tick += async (_, _) => await ActorTick();
        _tickTimer.Start();
        _fpsTimer.Tick += async (_, _) => await FpsTick();
        _fpsTimer.Start();

        SyncFromCfg();
    }

    static Button MakeBtn(string text, EventHandler h)
    {
        var b = new Button { Text = text, AutoSize = true, Height = 26, FlatStyle = FlatStyle.Flat, BackColor = Color.FromArgb(30, 36, 52), ForeColor = Color.FromArgb(232, 236, 244), Margin = new Padding(3, 0, 3, 0), Font = new Font("Segoe UI", 8.5f) };
        b.FlatAppearance.BorderColor = Color.FromArgb(42, 50, 68);
        b.Click += h;
        return b;
    }

    public void FlushState() { CaptureControls(); _cfg.Open = _open; }

    // copy current row controls into cfg (no UI round-trip) so nothing typed is lost on exit/save
    void CaptureControls()
    {
        if (_resCombo.SelectedItem is string rs)
        {
            var p = rs.Split('×');
            if (p.Length == 2 && int.TryParse(p[0], out var w) && int.TryParse(p[1], out var h)) { _cfg.W = w; _cfg.H = h; }
        }
        if (_fpsCombo.SelectedItem is string fs && int.TryParse(fs, out var fps)) _cfg.Fps = fps;
        var dpiTxt = _dpiCombo.Text.Trim().Replace("%", "");
        if (int.TryParse(dpiTxt, out var dpi) && dpi >= 25 && dpi <= 300) _cfg.Dpi = dpi;
        if (_passBox.Text != _cfg.Pass) { _cfg.Pass = _passBox.Text; _loginFails = 0; _usingBackup = 0; _nextLoginAt = DateTime.MinValue; }
        _cfg.AutoRelogin = _autoChk.Checked;
        _cfg.AutoRoom = _roomChk.Checked;
    }

    public void SyncFromCfg()
    {
        if (InvokeRequired) { BeginInvoke(new Action(SyncFromCfg)); return; }
        _title.Text = _cfg.Name;
        var resStr = $"{_cfg.W}×{_cfg.H}";
        if (_resCombo.Items.Contains(resStr)) _resCombo.SelectedItem = resStr; else _resCombo.SelectedItem = "854×480";
        _fpsCombo.SelectedItem = _cfg.Fps == 120 ? "120" : _cfg.Fps == 30 ? "30" : _cfg.Fps == 0 ? "0" : "60";
        _dpiCombo.Text = (_cfg.Dpi <= 0 ? 100 : _cfg.Dpi) + "%";
        _passBox.Text = _cfg.Pass ?? "";
        _autoChk.Checked = _cfg.AutoRelogin;
        _roomChk.Checked = _cfg.AutoRoom;
        ApplyLive();
        UpdateState();
    }

    void SaveInline()
    {
        var prevFps = _cfg.Fps;
        CaptureControls();
        if (prevFps != _cfg.Fps) _throttleRate = 1;
        _main.SaveScreen(_cfg);
        ApplyLive();
        UpdateState();
    }

    public void UpdateState()
    {
        if (InvokeRequired) { BeginInvoke(new Action(UpdateState)); return; }
        var baseTxt = _open ? (_core == null ? "กำลังเปิด…" : "เปิด") : "ปิด (กด ▶ เปิด)";
        var cred = string.IsNullOrEmpty(_cfg.Pass) ? "ไม่มีรหัส" : (_usingBackup == 1 ? "ใช้รหัสสำรอง" : "มีรหัส");
        var cust = Busy ? $"👤 {CustomerTag} [{AssignedOrder}] · " : "";
        var botTxt = BotStateShort();
        _state.Text = $"{cust}{baseTxt} · {botTxt} · {_cfg.Fps}fps · {_cfg.W}×{_cfg.H} · {cred}";
    }

    // card view: fit whole screen inside host (RasterizationScale = fit), zoom = DPI via ZoomFactor
    void ApplyLive()
    {
        try
        {
            if (_ctrl == null || _fsForm != null) return;
            var b = _host.ClientRectangle;
            if (b.Width < 1 || b.Height < 1) return;
            _ctrl.Bounds = new Rectangle(0, 0, b.Width, b.Height);
            // Resolution = CSS viewport reference (W×H) fit into the host; ZoomFactor drives it (reliable in WebView2).
            var fit = Math.Min((double)b.Width / Math.Max(1, _cfg.W), (double)b.Height / Math.Max(1, _cfg.H));
            var dpi = (_cfg.Dpi <= 0 ? 100 : _cfg.Dpi) / 100.0;
            var zoom = fit * dpi;
            if (zoom < 0.15) zoom = 0.15;
            if (zoom > 4.0) zoom = 4.0;
            try { _ctrl.RasterizationScale = 1.0; } catch { }
            _ctrl.ZoomFactor = zoom;
            ApplyFpsThrottle();
        }
        catch { }
    }

    const string FpsProbeJs = """
(function(){return new Promise(function(res){var c=0,s=performance.now();function f(){c++;var n=performance.now();if(n-s<800)requestAnimationFrame(f);else res(Math.round(c*1000/(n-s)));}requestAnimationFrame(f);});})()
""";

    async void ApplyFpsThrottle()
    {
        try
        {
            if (_core == null) return;
            var json = JsonSerializer.Serialize(new { rate = _throttleRate });
            await _core.CallDevToolsProtocolMethodAsync("Emulation.setCPUThrottlingRate", json);
        }
        catch { }
    }

    async Task<int> MeasureFpsAsync()
    {
        if (_core == null) return 0;
        try
        {
            var payload = JsonSerializer.Serialize(new { expression = FpsProbeJs, awaitPromise = true, returnByValue = true });
            var raw = await _core.CallDevToolsProtocolMethodAsync("Runtime.evaluate", payload);
            using var doc = JsonDocument.Parse(raw);
            if (doc.RootElement.TryGetProperty("result", out var r) && r.TryGetProperty("value", out var v) && v.ValueKind == JsonValueKind.Number)
                return v.GetInt32();
        }
        catch { }
        return 0;
    }

    async Task FpsTick()
    {
        if (!_open || _core == null || _busyFps) return;
        _busyFps = true;
        try
        {
            var fps = await MeasureFpsAsync();
            if (fps <= 0) return;
            _measuredFps = fps;
            int target = _cfg.Fps;
            if (target <= 0 || target >= 60)
            {
                if (_throttleRate != 1) { _throttleRate = 1; ApplyFpsThrottle(); }
            }
            else
            {
                if (fps > target + Math.Max(2, target / 8) && _throttleRate < 10) _throttleRate++;
                else if (fps < target - Math.Max(4, target / 4) && _throttleRate > 1) _throttleRate--;
                ApplyFpsThrottle();
            }
            UpdateFpsLabel();
        }
        catch { }
        finally { _busyFps = false; }
    }

    void UpdateFpsLabel()
    {
        if (InvokeRequired) { BeginInvoke(new Action(UpdateFpsLabel)); return; }
        var tgt = _cfg.Fps <= 0 ? "∞" : _cfg.Fps.ToString();
        _fpsLabel.Text = _open ? $"{_measuredFps} fps / {tgt}" : "";
        _fpsLabel.ForeColor = _measuredFps > 0 && _cfg.Fps > 0 && _cfg.Fps < 60 && _measuredFps > _cfg.Fps + 8
            ? Color.FromArgb(255, 180, 90) : Color.FromArgb(140, 230, 170);
    }

    public async Task OpenAsync()
    {
        if (_open) return;
        if (_main.Env == null) { UpdateState(); return; }
        _open = true;
        _cfg.Open = true;
        _main.SaveScreen(_cfg);
        _host.CreateControl();
        UpdateState();
        try
        {
            var pkey = ProfileKey(_cfg.Name);
            CoreWebView2ControllerOptions popts = null;
            try
            {
                popts = _main.Env.CreateCoreWebView2ControllerOptions();
                popts.ProfileName = pkey;
                popts.IsInPrivateModeEnabled = false;
                _ctrl = await _main.Env.CreateCoreWebView2ControllerAsync(_host.Handle, popts);
            }
            catch { _ctrl = null; popts = null; }

            // fallback: own environment + own user-data-folder per screen (fully separate profile/cookies/localStorage/browserId)
            if (_ctrl == null)
            {
                var udf = Path.Combine(Storage.Dir, "profiles", pkey);
                Directory.CreateDirectory(udf);
                _ownEnv = await CoreWebView2Environment.CreateAsync(null, udf, new CoreWebView2EnvironmentOptions(MainForm.BrowserArgs));
                _ctrl = await _ownEnv.CreateCoreWebView2ControllerAsync(_host.Handle);
            }
            _ctrl.IsVisible = true;
            _core = _ctrl.CoreWebView2;
            _core.Settings.AreDevToolsEnabled = false;
            _core.Settings.AreDefaultContextMenusEnabled = false;
            _core.Settings.IsStatusBarEnabled = false;
            _core.ProcessFailed += (_, e) => { try { BeginInvoke(new Action(() => _core?.Reload())); } catch { } };
            _core.NavigationCompleted += (_, e) =>
            {
                if (e.IsSuccess) { _fails = 0; ApplyLive(); }
                else { _fails++; if (_fails >= 3) Recreate(); }
                UpdateState();
            };
            ApplyLive();
            _core.Navigate(MainForm.GameUrl);
            UpdateState();
        }
        catch (Exception ex)
        {
            _open = false;
            if (InvokeRequired) BeginInvoke(new Action(() => { _state.Text = "error: " + ex.Message; }));
            else _state.Text = "error: " + ex.Message;
        }
    }

    void Recreate()
    {
        try { _ctrl?.Close(); } catch { }
        _ctrl = null; _core = null; _open = false;
        _ = OpenAsync();
    }

    void ToggleFullScreen()
    {
        if (_fsForm != null) { ExitFullScreen(); return; }
        if (_ctrl == null) return;
        _fsForm = new Form
        {
            Text = _cfg.Name + " — เต็มจอ (Esc ออก)",
            FormBorderStyle = FormBorderStyle.None,
            WindowState = FormWindowState.Maximized,
            BackColor = Color.Black,
            KeyPreview = true,
            StartPosition = FormStartPosition.Manual,
            Bounds = Screen.FromControl(this).Bounds
        };
        _fsHost = new Panel { Dock = DockStyle.Fill, BackColor = Color.Black };
        _fsForm.Controls.Add(_fsHost);
        _fsHost.Resize += (_, _) => LayoutFs();
        _fsForm.KeyDown += (_, e) => { if (e.KeyCode == Keys.Escape) ExitFullScreen(); };
        _fsForm.FormClosed += (_, _) =>
        {
            if (_fsForm != null) { _fsForm = null; try { _ctrl.ParentWindow = _host.Handle; } catch { } ApplyLive(); }
        };
        _fsForm.Show();
        try { _ctrl.ParentWindow = _fsHost.Handle; } catch { }
        LayoutFs();
    }

    void LayoutFs()
    {
        if (_ctrl == null || _fsHost == null || _fsForm == null) return;
        var b = _fsHost.ClientRectangle;
        if (b.Width <= 0 || b.Height <= 0) return;
        double target = 16.0 / 9.0;
        int w = b.Width, h = (int)(w / target);
        if (h > b.Height) { h = b.Height; w = (int)(h * target); }
        _ctrl.Bounds = new Rectangle((b.Width - w) / 2, (b.Height - h) / 2, w, h);
        try { _ctrl.RasterizationScale = 1.0; _ctrl.ZoomFactor = 1.0; } catch { }
    }

    void ExitFullScreen()
    {
        if (_fsForm == null) return;
        try { _ctrl.ParentWindow = _host.Handle; } catch { }
        var f = _fsForm;
        _fsForm = null;
        try { f.Close(); } catch { }
        ApplyLive();
    }

    public void CloseScreen()
    {
        ExitFullScreen();
        _open = false;
        _cfg.Open = false;
        try { _ctrl?.Close(); } catch { }
        _ctrl = null; _core = null; _ownEnv = null;
        _measuredFps = 0;
        _main.SaveScreen(_cfg);
        UpdateState();
        UpdateFpsLabel();
    }

    static string SafeName(string s)
    {
        foreach (var ch in Path.GetInvalidFileNameChars()) s = s.Replace(ch, '_');
        return s;
    }

    // ASCII-only stable profile key (WebView2 ProfileName rejects non-ASCII). Same name → same key across restarts.
    static string ProfileKey(string name)
    {
        var sb = new StringBuilder();
        foreach (var ch in name)
            sb.Append((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9') || ch == '-' || ch == '_' ? ch : '_');
        var ascii = sb.ToString().Trim('_');
        if (ascii.Length == 0 || ascii.Length > 32) ascii = "s";
        var hash = Convert.ToHexString(System.Security.Cryptography.SHA256.HashData(Encoding.UTF8.GetBytes(name))).Substring(0, 8).ToLowerInvariant();
        return $"p-{ascii}-{hash}";
    }

    // ---------- read-only evaluate helper ----------

    async Task<JsonElement?> EvalJsonAsync(string js)
    {
        if (_core == null) return null;
        try
        {
            var payload = JsonSerializer.Serialize(new { expression = js, returnByValue = true });
            var raw = await _core.CallDevToolsProtocolMethodAsync("Runtime.evaluate", payload);
            using var doc = JsonDocument.Parse(raw);
            if (!doc.RootElement.TryGetProperty("result", out var rr)) return null;
            if (!rr.TryGetProperty("value", out var v)) return null;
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

    // ---------- auto-relogin ----------

    const string ProbeJs = """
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
    var r=function(e){var b=e.getBoundingClientRect();return {x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)};};
    return JSON.stringify({login:true,u:u?r(u):null,p:r(pw),b:btn?r(btn):null,uv:u?u.value.length:0,pv:pw.value.length,err:err});
  }catch(e){return JSON.stringify({login:false,err:true});}
})()
""";

    async Task<(bool login, bool err, System.Drawing.Point u, System.Drawing.Point p, System.Drawing.Point b, int uv, int pv)> ProbeAsync()
    {
        var res = (login: false, err: false, u: System.Drawing.Point.Empty, p: System.Drawing.Point.Empty, b: System.Drawing.Point.Empty, uv: 0, pv: 0);
        if (_core == null) return res;
        try
        {
            var payload = JsonSerializer.Serialize(new { expression = ProbeJs, returnByValue = true });
            var raw = await _core.CallDevToolsProtocolMethodAsync("Runtime.evaluate", payload);
            using var doc = JsonDocument.Parse(raw);
            var val = doc.RootElement.GetProperty("result").GetProperty("value").GetString();
            using var d2 = JsonDocument.Parse(val ?? "{}");
            var r = d2.RootElement;
            bool login = r.TryGetProperty("login", out var l) && l.GetBoolean();
            bool err = r.TryGetProperty("err", out var e2) && e2.GetBoolean();
            System.Drawing.Point P(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Object
                ? new System.Drawing.Point(v.GetProperty("x").GetInt32(), v.GetProperty("y").GetInt32()) : System.Drawing.Point.Empty;
            int G(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt32() : 0;
            return (login, err, P("u"), P("p"), P("b"), G("uv"), G("pv"));
        }
        catch { return res; }
    }

    async Task CdpClick(int x, int y)
    {
        if (_core == null) return;
        foreach (var t in new[] { "mousePressed", "mouseReleased" })
        {
            var p = JsonSerializer.Serialize(new { type = t, x, y, button = "left", clickCount = 1 });
            await _core.CallDevToolsProtocolMethodAsync("Input.dispatchMouseEvent", p);
            await Task.Delay(60);
        }
    }

    async Task TypeSlowAsync(string text)
    {
        if (_core == null || string.IsNullOrEmpty(text)) return;
        foreach (var ch in text)
        {
            var p = JsonSerializer.Serialize(new { text = ch.ToString() });
            await _core.CallDevToolsProtocolMethodAsync("Input.insertText", p);
            await Task.Delay(120 + Random.Shared.Next(0, 60));
        }
    }

    async Task TypeTextAsync(string text, int delayMs = 30)
    {
        if (_core == null || string.IsNullOrEmpty(text)) return;
        foreach (var ch in text)
        {
            var p = JsonSerializer.Serialize(new { text = ch.ToString() });
            await _core.CallDevToolsProtocolMethodAsync("Input.insertText", p);
            await Task.Delay(delayMs + Random.Shared.Next(0, 25));
        }
    }

    async Task<bool> WaitLoginGoneAsync(int ms)
    {
        var until = DateTime.Now.AddMilliseconds(ms);
        while (DateTime.Now < until)
        {
            await Task.Delay(400);
            var st = await ProbeAsync();
            if (!st.login) return true;
        }
        return false;
    }

    async Task AutoReloginTick()
    {
        if (!_open || _core == null || _busyLogin || !_cfg.AutoRelogin) return;
        if (DateTime.Now < _nextLoginAt || DateTime.Now < _lockUntil) return;
        _busyLogin = true;
        try
        {
            var st = await ProbeAsync();
            if (!st.login) return;

            string user = _cfg.User, pass = _cfg.Pass;
            if (_loginFails >= 2 && !string.IsNullOrEmpty(_cfg.Pass2))
            {
                user = string.IsNullOrEmpty(_cfg.User2) ? _cfg.User : _cfg.User2;
                pass = _cfg.Pass2;
                _usingBackup = 1;
            }
            if (string.IsNullOrEmpty(pass) || string.IsNullOrEmpty(user)) { _nextLoginAt = DateTime.Now.AddSeconds(10); return; }

            UpdateState();
            if (st.err && st.pv > 0) { await ClearFieldAsync(st.p); }

            if (st.u != System.Drawing.Point.Empty && st.uv == 0)
            {
                await CdpClick(st.u.X, st.u.Y);
                await Task.Delay(250);
                await TypeSlowAsync(user);
                await Task.Delay(400);
            }
            if (st.pv > 0) await ClearFieldAsync(st.p);
            await CdpClick(st.p.X, st.p.Y);
            await Task.Delay(250);
            await TypeSlowAsync(pass);
            await Task.Delay(500);

            if (st.b != System.Drawing.Point.Empty)
                await CdpClick(st.b.X, st.b.Y);

            var gone = await WaitLoginGoneAsync(6000);
            if (gone) { _loginFails = 0; _nextLoginAt = DateTime.MinValue; }
            else
            {
                var st2 = await ProbeAsync();
                if (st2.err)
                {
                    _loginFails++;
                    int[] backoff = { 15, 30, 60, 120, 300 };
                    int wait = backoff[Math.Min(_loginFails - 1, backoff.Length - 1)];
                    _nextLoginAt = DateTime.Now.AddSeconds(wait);
                    if (_loginFails >= 5) _lockUntil = DateTime.Now.AddMinutes(30);
                }
                else _nextLoginAt = DateTime.Now.AddSeconds(10);
            }
        }
        catch { _nextLoginAt = DateTime.Now.AddSeconds(15); }
        finally { _busyLogin = false; UpdateState(); }
    }

    async Task ClearFieldAsync(System.Drawing.Point pt)
    {
        if (_core == null) return;
        await CdpClick(pt.X, pt.Y);
        await Task.Delay(120);
        await ClearByKeysAsync();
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

    // ---------- UI scan ----------

    const string UiScanJs = """
(function(){
  try{
    function vis(e){var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden'||s.opacity==='0')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}
    var out=[]; var els=document.querySelectorAll('button,a,[role=button],li,span,div,label,p');
    for(var i=0;i<els.length && out.length<400;i++){
      var e=els[i]; if(!vis(e)) continue;
      var b=e.getBoundingClientRect(); if(b.width<4||b.height<4) continue;
      if(b.left>innerWidth||b.top>innerHeight||b.right<0||b.bottom<0) continue;
      var t=(e.innerText||'').trim(); if(!t){ t=(e.getAttribute('aria-label')||e.getAttribute('title')||'').trim(); }
      if(!t||t.length>40||t.indexOf('\n')>=0) continue;
      var kids=e.children, hasLeafText=false;
      for(var k=0;k<kids.length;k++){var kt=(kids[k].innerText||'').trim(); if(kt && kt.length<40) hasLeafText=true;}
      if(hasLeafText) continue;
      out.push({t:t,x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)});
    }
    var rb=document.querySelector('.rs-box');
    var pws=[].slice.call(document.querySelectorAll('input[type=password]')).filter(vis);
    return JSON.stringify({items:out,rs:!!(rb&&vis(rb)),login:pws.length>0});
  }catch(e){return JSON.stringify({items:[],rs:false,login:false,err:1});}
})()
""";

    async Task<(bool rs, bool login, List<(string t, int x, int y)> items)> ScanUiAsync()
    {
        var res = (rs: false, login: false, new List<(string t, int x, int y)>());
        var r = await EvalJsonAsync(UiScanJs);
        if (r == null) return res;
        bool rs = r.Value.TryGetProperty("rs", out var rv) && rv.GetBoolean();
        bool login = r.Value.TryGetProperty("login", out var lv) && lv.GetBoolean();
        if (r.Value.TryGetProperty("items", out var arr) && arr.ValueKind == JsonValueKind.Array)
            foreach (var it in arr.EnumerateArray())
                res.Item3.Add((it.GetProperty("t").GetString() ?? "", it.GetProperty("x").GetInt32(), it.GetProperty("y").GetInt32()));
        return (rs, login, res.Item3);
    }

    async Task<bool> ClickUiAsync(string pattern, int waitMs = 5000)
    {
        var rx = new Regex(pattern, RegexOptions.IgnoreCase);
        var until = DateTime.Now.AddMilliseconds(waitMs);
        do
        {
            var (_, _, items) = await ScanUiAsync();
            foreach (var it in items)
                if (rx.IsMatch(it.t)) { await CdpClick(it.x, it.y); return true; }
            await Task.Delay(400);
        } while (DateTime.Now < until);
        return false;
    }

    // click element by selector + optional attr/text hint (all checks via read-only evaluate)
    async Task<bool> ClickSelectorAsync(string sel, string attr = "", int waitMs = 5000)
    {
        var sJson = JsonSerializer.Serialize(sel);
        var aJson = JsonSerializer.Serialize(attr ?? "");
        var js = """
(function(){
  try{
    function vis(e){var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}
    var sel=SEL_JSON, hint=ATTR_JSON;
    var els=[].slice.call(document.querySelectorAll(sel)).filter(vis);
    if(!els.length) return 'null';
    var e=null;
    if(hint){
      for(var i=0;i<els.length;i++){ var at=els[i].getAttribute('data-server')||els[i].getAttribute('data-channel')||''; if(at===hint || (els[i].innerText||'').indexOf(hint)>=0){e=els[i];break;} }
    }
    if(!e) e=els[0];
    e.scrollIntoView({block:'center',behavior:'instant'});
    var b=e.getBoundingClientRect();
    return JSON.stringify({x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)});
  }catch(err){return 'null';}
})()
""";
        js = js.Replace("SEL_JSON", sJson).Replace("ATTR_JSON", aJson);
        var until = DateTime.Now.AddMilliseconds(waitMs);
        do
        {
            var r = await EvalJsonAsync(js);
            if (r != null && r.Value.TryGetProperty("x", out var x))
            {
                await Task.Delay(140);
                await CdpClick(x.GetInt32(), r.Value.GetProperty("y").GetInt32());
                return true;
            }
            await Task.Delay(400);
        } while (DateTime.Now < until);
        return false;
    }

    async Task<bool> ElemAsync(string sel)
    {
        var sJson = JsonSerializer.Serialize(sel);
        var js = """
(function(){
  try{
    var e=document.querySelector(SEL_JSON); if(!e) return JSON.stringify({v:false});
    var s=getComputedStyle(e); var b=e.getBoundingClientRect();
    return JSON.stringify({v: s.display!=='none' && s.visibility!=='hidden' && b.width>=1 && b.height>=1});
  }catch(x){return JSON.stringify({v:false});}
})()
""".Replace("SEL_JSON", sJson);
        var r = await EvalJsonAsync(js);
        return r != null && r.Value.TryGetProperty("v", out var v) && v.GetBoolean();
    }

    // click first visible element matching selector whose innerText matches regexText (read-only evaluate + CDP click)
    async Task<bool> ClickRowByTextAsync(string sel, string regexText, int waitMs = 5000)
    {
        var js = """
(function(){
  try{
    function vis(e){var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}
    var re=new RegExp(REGEX_JSON,'i');
    var els=[].slice.call(document.querySelectorAll(SEL_JSON)).filter(vis);
    var e=null;
    for(var i=0;i<els.length;i++){ if(re.test(els[i].innerText||'')){e=els[i];break;} }
    if(!e) return 'null';
    e.scrollIntoView({block:'center',behavior:'instant'});
    var b=e.getBoundingClientRect();
    return JSON.stringify({x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)});
  }catch(err){return 'null';}
})()
""".Replace("REGEX_JSON", JsonSerializer.Serialize(regexText)).Replace("SEL_JSON", JsonSerializer.Serialize(sel));
        var until = DateTime.Now.AddMilliseconds(waitMs);
        do
        {
            var r = await EvalJsonAsync(js);
            if (r != null && r.Value.TryGetProperty("x", out var x)) { await Task.Delay(140); await CdpClick(x.GetInt32(), r.Value.GetProperty("y").GetInt32()); return true; }
            await Task.Delay(400);
        } while (DateTime.Now < until);
        return false;
    }

    async Task<bool> InLobbyAsync() => await ElemAsync("[data-name=lbRoomWin]") || await ElemAsync("[data-name=lbCreate]") || await ElemAsync("[data-act=create]");

    async Task<bool> WaitForAsync(Func<Task<bool>> cond, int timeoutMs)
    {
        var until = DateTime.Now.AddMilliseconds(timeoutMs);
        do
        {
            if (await cond()) return true;
            await Task.Delay(250);
        } while (DateTime.Now < until);
        return await cond();
    }

    async Task<bool> WaitElemAsync(string sel, int timeoutMs) => await WaitForAsync(() => ElemAsync(sel), timeoutMs);

    // server picker → channel → lobby (real game DOM: data-name="ssServerSlot1" etc); state-based waits, no racing
    public async Task<bool> GotoLobbyAsync()
    {
        if (_core == null) return false;
        if (await InLobbyAsync()) return true;

        // server picker: ssServerSlot1 (GLOBAL 001) → ssServer_Enter → wait channel screen
        if (await ElemAsync("[data-name=ssServerSlot1]") || await ElemAsync("[data-name=ssServerListWin]"))
        {
            bool sv = await ClickRowByTextAsync("[data-name=ssServerSlot1],[data-name=ssServerSlot2],[data-name=ssServerSlot3]", @"GLOBAL\s*001|001", 4000)
                       || await ClickSelectorAsync("[data-name=ssServerSlot1]", "", 1500);
            if (sv) await Task.Delay(350);
            await ClickSelectorAsync("[data-name=ssServer_Enter]", "", 3000);
            await WaitElemAsync("[data-name=ssServerWin]", 6000);
            await Task.Delay(350);
        }

        // channel picker: ssSlot row containing EXP FARM → ssEnter → wait lobby
        if (await ElemAsync("[data-name=ssServerWin]") && !await InLobbyAsync())
        {
            bool ch = await ClickRowByTextAsync("[data-name=ssSlot1],[data-name=ssSlot2],[data-name=ssSlot3],[data-name=ssSlot4]", @"EXP\s*FARM|EXPFARM", 5000)
                       || await ClickSelectorAsync("[data-name=ssSlot2]", "", 2000);
            if (ch) await Task.Delay(350);
            await ClickSelectorAsync("[data-name=ssEnter]", "", 3000);
            await WaitElementGoneAsync("[data-name=ssServerWin]", 6000);
            await WaitElemAsync("[data-name=lbRoomWin]", 6000);
            await Task.Delay(500);
        }

        // legacy fallback (.sv-page bundle selectors)
        if (!await InLobbyAsync() && (await ElemAsync(".sv-page:not([hidden])") || await ElemAsync("[data-server]")))
        {
            bool sv = await ClickSelectorAsync("[data-server]", "001", 2500) || await ClickSelectorAsync("[data-server]", "1", 1500);
            if (sv) await Task.Delay(900);
            bool ch = await ClickSelectorAsync("[data-channel]", "EXPFARM", 2500) || await ClickSelectorAsync("[data-channel]", "1", 2000);
            if (ch) await Task.Delay(700);
            await ClickSelectorAsync("[data-sv=enter]", "", 3000);
            await WaitElemAsync("[data-act=create]", 5000);
        }
        return await InLobbyAsync();
    }

    async Task<bool> WaitElementGoneAsync(string sel, int timeoutMs)
    {
        var until = DateTime.Now.AddMilliseconds(timeoutMs);
        do
        {
            if (!await ElemAsync(sel)) return true;
            await Task.Delay(250);
        } while (DateTime.Now < until);
        return !await ElemAsync(sel);
    }

    bool _joinBusy;

    public async Task<bool> JoinRoomAsync(string roomName, string pw)
    {
        if (_core == null || _joinBusy) return false;
        _joinBusy = true;
        try
        {
            if (!await GotoLobbyAsync()) return false;
            if (!string.IsNullOrEmpty(roomName))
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
                    await Task.Delay(900);
                }
            }
            var rjs = """
(function(){try{
  var name=NAME_JSON;
  function vis(e){var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}
  var els=[].slice.call(document.querySelectorAll('[data-name^="lbSlot"]:not([data-name$="Idx"]):not([data-name$="Mode"]):not([data-name$="Map"]):not([data-name$="Title"]):not([data-name$="State"]):not([data-name$="Person"]), .lm-list [data-room], [data-room]')).filter(vis);
  var pick=null;
  for(var i=0;i<els.length;i++){ if((els[i].innerText||'').indexOf(name)>=0){pick=els[i];break;} }
  if(!pick) return 'null';
  pick.scrollIntoView({block:'center',behavior:'instant'});
  var b=pick.getBoundingClientRect();
  return JSON.stringify({x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2),t:(pick.innerText||'').replace(/\s+/g,' ').slice(0,60)});
}catch(x){return 'null';}})()
""".Replace("NAME_JSON", JsonSerializer.Serialize(roomName));
            var until = DateTime.Now.AddSeconds(8);
            JsonElement? rr = null;
            do
            {
                rr = await EvalJsonAsync(rjs);
                if (rr != null && rr.Value.TryGetProperty("x", out _)) break;
                await Task.Delay(500);
            } while (DateTime.Now < until);
            if (rr == null || !rr.Value.TryGetProperty("x", out var rx)) return false;
            await CdpClick(rx.GetInt32(), rr.Value.GetProperty("y").GetInt32());
            await Task.Delay(500);
            bool joined = await ClickSelectorAsync("[data-name=lbEnter]", "", 3000) || await ClickSelectorAsync("[data-act=join]", "", 1500);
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
                    if (!await ClickSelectorAsync("[data-save]", "", 1200))
                        await DoKeyAsync("Enter", "Enter", 13, 0);
                }
            }
            await Task.Delay(800);
            bool inRoom = await WaitElemAsync("[data-name=rrRoomWin]", 6000);
            if (inRoom) { await Task.Delay(400); await RefreshProbe(); }
            return inRoom;
        }
        catch { return false; }
        finally { _joinBusy = false; }
    }

    // ---------- room creation (.rs-box) ----------

    const string RsProbeJs = """
(function(){
  try{
    var box=document.querySelector('.rs-box'); if(!box) return JSON.stringify({rs:false});
    var bx=box.getBoundingClientRect(); if(bx.width<1||bx.height<1||getComputedStyle(box).display==='none') return JSON.stringify({rs:false});
    function vis(e){var b=e.getBoundingClientRect();return b.width>=1&&b.height>=1;}
    function C(sel){var e=box.querySelector(sel); if(!e) return null; var b=e.getBoundingClientRect(); if(b.width<1||b.height<1) return null; return {x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2),on:e.classList.contains('on'),v:(e.value!==undefined?String(e.value):'')};}
    var m=box.querySelector('.rs-mode.on[data-mode]');
    var sum=box.querySelector('.rs-foot .rs-sum');
    function Sw(sel){var e=box.querySelector(sel); if(!e) return null; var b=e.getBoundingClientRect(); if(b.width<1||b.height<1) return null; return {x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2),on:(e.classList.contains('on')||e.getAttribute('aria-pressed')==='true'),v:''};}
    function sels(list,attr){var o=[];for(var i=0;i<list.length;i++){var e=list[i];if(e.classList.contains('on')||e.classList.contains('sel')||e.classList.contains('active')||e.getAttribute('aria-pressed')==='true'||e.getAttribute('aria-selected')==='true'){var v=e.getAttribute(attr);if(v!==null&&v!=='')o.push(v);}}return o;}
    var maps=[].slice.call(box.querySelectorAll('.rs-map')).filter(vis);
    var modes=[].slice.call(box.querySelectorAll('.rs-mode')).filter(vis);
    return JSON.stringify({rs:true,name:C('input.rs-in[data-in="name"]'),pwd:C('input.rs-in[data-in="pwd"]'),sw:Sw('.rs-sw[data-chk="pwd"]'),save:C('button[data-save]'),x:C('button.rs-x[data-x]'),
      mode:m?m.getAttribute('data-mode'):null,modeOn:sels(modes,'data-mode'),mapOn:sels(maps,'data-map'),mapCount:maps.length,modeCount:modes.length,sum:sum?(sum.innerText||''):''});
  }catch(e){return JSON.stringify({rs:false});}
})()
""";

    async Task<bool> ClickInRsAsync(string selectorJsExpr, int waitMs = 700)
    {
        var js = "(function(){try{var e=document.querySelector('.rs-box '+" + selectorJsExpr + ");if(!e)return 'null';e.scrollIntoView({block:'center',behavior:'instant'});var b=e.getBoundingClientRect();if(b.width<1||b.height<1)return 'null';return JSON.stringify({x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)});}catch(x){return 'null';}})()";
        var until = DateTime.Now.AddMilliseconds(waitMs);
        do
        {
            var r = await EvalJsonAsync(js);
            if (r != null && r.Value.TryGetProperty("x", out var x)) { await Task.Delay(120); await CdpClick(x.GetInt32(), r.Value.GetProperty("y").GetInt32()); return true; }
            await Task.Delay(200);
        } while (DateTime.Now < until);
        return false;
    }

    public async Task<string> CreateRoomAsync(string roomName, string pw, int mode, string map)
    {
        if (_core == null) return "จอยังไม่เปิด";
        if (_roomBusy) return "กำลังทำงานอยู่";
        _roomBusy = true;
        var log = new List<string>();
        try
        {
            var (rs0, login0, items0) = await ScanUiAsync();
            if (login0) return "ยังไม่ login — ต้อง login ก่อนสร้างห้อง";

            if (!rs0)
            {
                bool inLobby = await InLobbyAsync();
                if (!inLobby)
                {
                    if (await ElemAsync("[data-name=ssServerListWin]") || await ElemAsync("[data-name=ssServerSlot1]"))
                    {
                        bool svOk = await ClickRowByTextAsync("[data-name=ssServerSlot1],[data-name=ssServerSlot2],[data-name=ssServerSlot3]", @"GLOBAL\s*001|001", 3000)
                                    || await ClickSelectorAsync("[data-name=ssServerSlot1]", "", 1500);
                        log.Add(svOk ? "server GLOBAL 001" : "ไม่เจอ server 001");
                        await Task.Delay(700);
                        if (await ClickSelectorAsync("[data-name=ssServer_Enter]", "", 3000)) { log.Add("ssServer_Enter"); await Task.Delay(1600); }
                    }
                    if (await ElemAsync("[data-name=ssServerWin]") && !await InLobbyAsync())
                    {
                        bool chOk = await ClickRowByTextAsync("[data-name=ssSlot1],[data-name=ssSlot2],[data-name=ssSlot3],[data-name=ssSlot4]", @"EXP\s*FARM|EXPFARM", 4000)
                                    || await ClickSelectorAsync("[data-name=ssSlot2]", "", 2000);
                        log.Add(chOk ? "channel EXP FARM" : "ไม่เจอ EXP FARM");
                        await Task.Delay(700);
                        if (await ClickSelectorAsync("[data-name=ssEnter]", "", 3000)) { log.Add("ssEnter"); await Task.Delay(1600); }
                    }
                    inLobby = await InLobbyAsync();
                }
                if (!inLobby)
                {
                    // legacy fallback
                    await ClickSelectorAsync("[data-server]", "001", 2000);
                    await Task.Delay(900);
                    await ClickSelectorAsync("[data-channel]", "EXPFARM", 2000);
                    await Task.Delay(900);
                    await ClickSelectorAsync("[data-sv=enter]", "", 2500);
                    await Task.Delay(1500);
                }

            }

            JsonElement? rs = null;
            for (int attempt = 0; attempt < 4 && rs == null; attempt++)
            {
                bool clicked = attempt == 0
                    ? (await ClickSelectorAsync("[data-name=lbCreate]", "", 6000) || await ClickSelectorAsync("[data-act=create]", "", 2000) || await ClickUiAsync(@"Criar sala|สร้างห้อง|Create\s*room|สร้าง", 3000))
                    : await ClickSelectorAsync("[data-name=lbCreate]", "", 1500);
                if (!clicked && attempt == 0) return string.Join(" → ", log) + " → ไม่เจอปุ่มสร้างห้อง (lbCreate)";
                log.Add(attempt == 0 ? "lbCreate" : "lbCreate ซ้ำ #" + (attempt + 1));
                for (int i = 0; i < 12 && rs == null; i++)
                {
                    await Task.Delay(350);
                    var probe = await EvalJsonAsync(RsProbeJs);
                    if (probe != null && probe.Value.TryGetProperty("rs", out var ok) && ok.GetBoolean()) rs = probe;
                }
                if (rs == null) await Task.Delay(700);
            }
            if (rs == null)
            {
                var diag = await DiagnoseAsync();
                return string.Join(" → ", log) + " → กล่อง .rs-box ไม่เปิด\n" + diag.Substring(0, Math.Min(600, diag.Length));
            }

            // wait for the map/mode grid to finish rendering: counts >0 and stable across 2 reads, then settle
            int lastMaps = -1, lastModes = -1, stable = 0;
            var readyUntil = DateTime.Now.AddSeconds(7);
            while (DateTime.Now < readyUntil)
            {
                var q = await EvalJsonAsync(RsProbeJs);
                if (q != null && q.Value.TryGetProperty("rs", out var rv0) && rv0.GetBoolean())
                {
                    int mc = q.Value.TryGetProperty("mapCount", out var a1) && a1.ValueKind == JsonValueKind.Number ? a1.GetInt32() : 0;
                    int dc = q.Value.TryGetProperty("modeCount", out var a2) && a2.ValueKind == JsonValueKind.Number ? a2.GetInt32() : 0;
                    if (mc > 0 && dc > 0 && mc == lastMaps && dc == lastModes) { stable++; if (stable >= 2) break; }
                    else stable = 0;
                    lastMaps = mc; lastModes = dc;
                }
                await Task.Delay(400);
            }
            await Task.Delay(800 + Random.Shared.Next(0, 400));
            log.Add($"dialog พร้อม (maps {lastMaps}, modes {lastModes})");
            var rsLate = await EvalJsonAsync(RsProbeJs);
            if (rsLate == null || !rsLate.Value.TryGetProperty("rs", out var okLate) || !okLate.GetBoolean())
                return string.Join(" → ", log) + " → dialog ปิดเองระหว่างรอ render";
            var rsv = rsLate.Value;
            Point P(string k) => rsv.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Object
                ? new Point(v.GetProperty("x").GetInt32(), v.GetProperty("y").GetInt32()) : Point.Empty;

            bool HasSel(JsonElement? r, string key, string val)
            {
                if (r == null || !r.Value.TryGetProperty(key, out var arr) || arr.ValueKind != JsonValueKind.Array) return false;
                foreach (var e in arr.EnumerateArray()) if (string.Equals(e.GetString(), val, StringComparison.OrdinalIgnoreCase)) return true;
                return false;
            }
            string SumOf(JsonElement? r) => r != null && r.Value.TryGetProperty("sum", out var sv) && sv.ValueKind == JsonValueKind.String ? sv.GetString() ?? "" : "";
            async Task<string> AbortRsAsync(string why)
            {
                var c2 = await EvalJsonAsync(RsProbeJs);
                var xp = c2 != null && c2.Value.TryGetProperty("x", out var xv) && xv.ValueKind == JsonValueKind.Object
                    ? new Point(xv.GetProperty("x").GetInt32(), xv.GetProperty("y").GetInt32()) : Point.Empty;
                if (xp != Point.Empty) await CdpClick(xp.X, xp.Y);
                else await DoKeyAsync("Escape", "Escape", 27, 0);
                return string.Join(" → ", log) + " → ยกเลิก: " + why;
            }

            // mode: click → wait until selected (verified in DOM / summary) → retry once with fresh coords → abort (never blind-save)
            if (mode >= 0)
            {
                var modeStr = mode.ToString();
                var modeJson = JsonSerializer.Serialize(modeStr);
                bool okMode = false;
                for (int attempt = 0; attempt < 2 && !okMode; attempt++)
                {
                    if (await ClickInRsAsync($"'.rs-mode[data-mode=\"' + {modeJson} + '\"]'", 900))
                    {
                        var until = DateTime.Now.AddMilliseconds(1800);
                        do
                        {
                            await Task.Delay(250);
                            var chk = await EvalJsonAsync(RsProbeJs);
                            if (HasSel(chk, "modeOn", modeStr)) { okMode = true; break; }
                        } while (DateTime.Now < until);
                    }
                    if (!okMode) await Task.Delay(400 + Random.Shared.Next(0, 300));
                }
                if (!okMode) return await AbortRsAsync($"mode {mode} ไม่ติด");
                log.Add("mode " + mode + " ✓");
                await Task.Delay(450 + Random.Shared.Next(0, 350));
            }
            if (!string.IsNullOrEmpty(map) && !string.Equals(map, "random", StringComparison.OrdinalIgnoreCase))
            {
                var mapClean = map.Replace("\"", "");
                var mapJson = JsonSerializer.Serialize(mapClean);
                bool okMap = false;
                for (int attempt = 0; attempt < 2 && !okMap; attempt++)
                {
                    if (await ClickInRsAsync($"'.rs-map[data-map=\"' + {mapJson} + '\"]'", 900))
                    {
                        var until = DateTime.Now.AddMilliseconds(1800);
                        do
                        {
                            await Task.Delay(250);
                            var chk = await EvalJsonAsync(RsProbeJs);
                            bool on = HasSel(chk, "mapOn", mapClean);
                            string sumT = SumOf(chk);
                            bool inSum = mapClean.Length >= 2 && sumT.IndexOf(mapClean, StringComparison.OrdinalIgnoreCase) >= 0;
                            if (on || inSum) { okMap = true; break; }
                        } while (DateTime.Now < until);
                    }
                    if (!okMap) await Task.Delay(400 + Random.Shared.Next(0, 300));
                }
                if (!okMap) return await AbortRsAsync($"map {map} ไม่ติด");
                log.Add("map " + map + " ✓");
                await Task.Delay(450 + Random.Shared.Next(0, 350));
            }
            // optional room options (kills / time / people): only when element exists in dialog; verify picked, slow pace
            async Task OptAsync(string opt, int val, string label)
            {
                if (val <= 0) return;
                string PickJs(bool click) => $"(function(){{try{{var g=document.querySelector('.rs-box [data-opt=\"opt:{opt}\"]');if(!g)return 'null';var ps=[].slice.call(g.querySelectorAll('[data-pick]'));var hit=ps.filter(function(p){{return (p.getAttribute('data-pick')||'')==='{val}'||(p.innerText||'').replace(/\\s+/g,' ').trim().startsWith('{val}');}})[0];if(!hit)return 'null';{(click ? "hit.scrollIntoView({block:'center',behavior:'instant'});var b=hit.getBoundingClientRect();if(b.width<1||b.height<1)return 'null';return JSON.stringify({x:Math.round(b.left+b.width/2),y:Math.round(b.top+b.height/2)});" : "return JSON.stringify({on:hit.classList.contains('on')||hit.classList.contains('sel')||hit.classList.contains('active')||hit.getAttribute('aria-pressed')==='true'});")}}}catch(x){{return 'null';}}}})()";
                bool ok = false;
                for (int attempt = 0; attempt < 2 && !ok; attempt++)
                {
                    var r = await EvalJsonAsync(PickJs(true));
                    if (r == null || !r.Value.TryGetProperty("x", out var x)) return;
                    await CdpClick(x.GetInt32(), r.Value.GetProperty("y").GetInt32());
                    var until = DateTime.Now.AddMilliseconds(1200);
                    do
                    {
                        await Task.Delay(250);
                        var chk = await EvalJsonAsync(PickJs(false));
                        if (chk != null && chk.Value.TryGetProperty("on", out var onv) && onv.ValueKind == JsonValueKind.True) { ok = true; break; }
                    } while (DateTime.Now < until);
                    if (!ok) await Task.Delay(350 + Random.Shared.Next(0, 200));
                }
                log.Add($"{label} {val} {(ok ? "✓" : "(ไม่ยืนยัน)")}");
                await Task.Delay(400 + Random.Shared.Next(0, 300));
            }
            await OptAsync("kills", _cfg.RoomKills, "kills");
            await OptAsync("time", _cfg.RoomTime, "time");
            await OptAsync("people", _cfg.RoomPeople, "people");

            // name: click → clear → type slowly → verify value; retry once if mismatched
            for (int attempt = 0; attempt < 2 && P("name") != Point.Empty; attempt++)
            {
                await CdpClick(P("name").X, P("name").Y); await Task.Delay(250);
                await ClearByKeysAsync();
                await TypeTextAsync(roomName, 55);
                await Task.Delay(500);
                var chk = await EvalJsonAsync(RsProbeJs);
                var cur = chk != null && chk.Value.TryGetProperty("name", out var nm) && nm.ValueKind == JsonValueKind.Object && nm.TryGetProperty("v", out var vv) ? vv.GetString() : null;
                if (cur == roomName) { log.Add("ชื่อห้อง " + roomName); break; }
                log.Add($"ชื่อห้องไม่ตรง (ได้ '{cur}') ลองใหม่");
            }
            if (!string.IsNullOrEmpty(pw))
            {
                bool swOn = rsv.TryGetProperty("sw", out var sw) && sw.ValueKind == JsonValueKind.Object && sw.TryGetProperty("on", out var onv) && onv.GetBoolean();
                if (!swOn && P("sw") != Point.Empty) { await CdpClick(P("sw").X, P("sw").Y); await Task.Delay(450); }
                if (P("pwd") != Point.Empty)
                {
                    await CdpClick(P("pwd").X, P("pwd").Y); await Task.Delay(250);
                    await ClearByKeysAsync();
                    await TypeTextAsync(pw, 55);
                    await Task.Delay(500);
                    log.Add("รหัสห้อง");
                }
            }
            await Task.Delay(700);
            {
                var sumProbe = await EvalJsonAsync(RsProbeJs);
                var sumTxt = sumProbe != null && sumProbe.Value.TryGetProperty("sum", out var sv2) && sv2.ValueKind == JsonValueKind.String ? sv2.GetString() : "";
                if (string.IsNullOrEmpty(sumTxt))
                    return await AbortRsAsync("ไม่เห็นสรุปห้อง (.rs-sum) — ไม่กดสร้าง");
                log.Add("สรุป: " + sumTxt!.Replace("\n", " ").Trim());
                // verify the summary reflects the requested mode/map before saving
                bool sumHasMode = mode < 0 || HasSel(sumProbe, "modeOn", mode.ToString());
                bool sumMapOk = string.IsNullOrEmpty(map) || string.Equals(map, "random", StringComparison.OrdinalIgnoreCase)
                                || HasSel(sumProbe, "mapOn", map) || sumTxt.IndexOf(map, StringComparison.OrdinalIgnoreCase) >= 0;
                if (!sumHasMode || !sumMapOk)
                    return await AbortRsAsync($"สรุปไม่ตรง (mode ok={sumHasMode}, map ok={sumMapOk})");
                var lateP = sumProbe != null && sumProbe.Value.TryGetProperty("save", out var sv3) && sv3.ValueKind == JsonValueKind.Object && sv3.TryGetProperty("x", out var lx)
                    ? new Point(lx.GetInt32(), sv3.GetProperty("y").GetInt32()) : Point.Empty;
                if (lateP != Point.Empty) rsv = sumProbe!.Value;
            }

            if (P("save") == Point.Empty) return string.Join(" → ", log) + " → ไม่เจอปุ่ม create (button[data-save])";
            await Task.Delay(600 + Random.Shared.Next(0, 400)); // human pause before pressing create
            // click save; wait dialog close; if still open, click again once (slow, human-like)
            bool closed = false;
            for (int attempt = 0; attempt < 3 && !closed; attempt++)
            {
                var cur = await EvalJsonAsync(RsProbeJs);
                var sp = Local(cur, "save");
                if (sp == Point.Empty) sp = P("save");
                await CdpClick(sp.X, sp.Y);
                log.Add(attempt == 0 ? "กดสร้าง" : "กดสร้างซ้ำ #" + (attempt + 1));
                var until = DateTime.Now.AddMilliseconds(4000);
                while (DateTime.Now < until)
                {
                    await Task.Delay(300);
                    var r2 = await EvalJsonAsync(RsProbeJs);
                    if (r2 == null || !r2.Value.TryGetProperty("rs", out var ok2) || !ok2.GetBoolean()) { closed = true; break; }
                }
                if (!closed) await Task.Delay(800);
            }
            if (!closed)
            {
                var rd = await EvalJsonAsync(RsProbeJs);
                var sum = LocalStr(rd, "sum");
                return string.Join(" → ", log) + " → กดสร้างแล้วแต่กล่องไม่ปิด (สรุป: " + sum + ")";
            }
            await WaitElemAsync("[data-name=rrRoomWin]", 8000);
            await Task.Delay(700);
            var (_, _, items) = await ScanUiAsync();
            var info = items.Select(x => x.t).Where(t => Regex.IsMatch(t, @"#\d+|room|ห้อง|\d{4,}|slot|ผู้เล่น|\d+/\d+", RegexOptions.IgnoreCase)).Distinct().Take(12).ToList();
            log.Add("สร้างแล้ว");
            return string.Join(" → ", log) + (info.Count > 0 ? "\nข้อมูลที่อ่านได้: " + string.Join(" | ", info) : "\n(ตรวจสอบในจอ)");

            static Point Local(JsonElement? r, string k) => r != null && r.Value.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Object && v.TryGetProperty("x", out var x)
                ? new Point(x.GetInt32(), v.GetProperty("y").GetInt32()) : Point.Empty;
            static string LocalStr(JsonElement? r, string k) => r != null && r.Value.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";
        }
        catch (Exception ex) { return "error: " + ex.Message; }
        finally { _roomBusy = false; }
    }

    // ---------- diagnose + DOM copy ----------

    const string DiagJs = """
(function(){
  try{
    function vis(e){var s=getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return false;var r=e.getBoundingClientRect();return r.width>=1&&r.height>=1;}
    var o={};
    o.url=location.pathname+location.search;
    o.svPage=!!document.querySelector('.sv-page:not([hidden])');
    o.servers=[].slice.call(document.querySelectorAll('[data-server]')).filter(vis).slice(0,12).map(function(e){return {a:e.getAttribute('data-server'),t:(e.innerText||'').trim().slice(0,30)};});
    o.channels=[].slice.call(document.querySelectorAll('[data-channel]')).filter(vis).slice(0,14).map(function(e){return {a:e.getAttribute('data-channel'),t:(e.innerText||'').trim().slice(0,30)};});
    o.enter=!!document.querySelector('[data-sv=enter]');
    o.create=!!document.querySelector('[data-act=create]');
    o.join=!!document.querySelector('[data-act=join]');
    o.rs=!!(document.querySelector('.rs-box')&&vis(document.querySelector('.rs-box')));
    o.rooms=[].slice.call(document.querySelectorAll('.lm-list [data-room]')).filter(vis).slice(0,8).map(function(e){return {a:e.getAttribute('data-room'),t:(e.innerText||'').replace(/\s+/g,' ').trim().slice(0,40)};});
    var pws=[].slice.call(document.querySelectorAll('input[type=password]')).filter(vis);
    o.login=pws.length>0;
    o.chatEls=[].slice.call(document.querySelectorAll('[class*=chat]')).filter(vis).map(function(e){return (e.className||'').toString().slice(0,40);}).slice(0,6);
    o.text=(document.body.innerText||'').replace(/\s+/g,' ').slice(0,300);
    o.rsKids=[].slice.call(document.querySelectorAll('.rs-box *')).slice(0,120).map(function(e){var a='';for(var i=0;i<e.attributes.length;i++){var at=e.attributes[i];if(/^(class|data-|role|aria-)/.test(at.name))a+=' '+at.name+'='+String(at.value).slice(0,40);}return e.tagName.toLowerCase()+a+' "'+(e.innerText||'').replace(/\s+/g,' ').trim().slice(0,25)+'"';});
    o.roomRows=[].slice.call(document.querySelectorAll('[data-name^="lbSlotTitle"]')).filter(vis).slice(0,8).map(function(e){return (e.innerText||'').trim().slice(0,40);});
    return JSON.stringify(o);
  }catch(e){return JSON.stringify({err:String(e)});}
})()
""";

    async Task<string> DiagnoseAsync()
    {
        if (_core == null) return "จอยังไม่เปิด";
        var r = await EvalJsonAsync(DiagJs);
        if (r == null) return "อ่านหน้าไม่ได้";
        var sb = new StringBuilder();
        foreach (var p in r.Value.EnumerateObject())
        {
            sb.Append(p.Name).Append(": ");
            sb.Append(p.Value.ValueKind == JsonValueKind.String ? p.Value.GetString() : p.Value.GetRawText());
            sb.AppendLine();
        }
        return sb.ToString();
    }

    const string DomTreeJs = """
(function(){try{
  var skip={SCRIPT:1,STYLE:1,SVG:1,PATH:1,LINK:1,META:1,NOSCRIPT:1,HEAD:1};
  var out=[]; var MAX=2500;
  function vis(e){var s=getComputedStyle(e); if(s.display==='none'||s.visibility==='hidden') return false; return true;}
  function walk(e,d){
    if(!e||d>20||out.length>MAX) return;
    var tn=e.tagName?e.tagName.toUpperCase():'#FRAGMENT';
    if(skip[tn]) return;
    if(tn==='CANVAS'||tn==='IFRAME'){
      var cb=e.getBoundingClientRect();
      out.push('  '.repeat(d)+'<'+tn.toLowerCase()+(e.id?' id="'+e.id+'"':'')+(e.className&&typeof e.className==='string'?' class="'+e.className.slice(0,60)+'"':'')+'> @['+Math.round(cb.left)+','+Math.round(cb.top)+' '+Math.round(cb.width)+'x'+Math.round(cb.height)+']');
      if(tn==='IFRAME'){try{if(e.contentDocument&&e.contentDocument.body) walk(e.contentDocument.body,d+1);}catch(x){}}
      return;
    }
    if(d>0 && !vis(e)) return;
    var b=e.getBoundingClientRect();
    if(d>0 && b.width<1 && b.height<1) return;
    var attrs='';
    if(tn!=='#FRAGMENT'&&e.attributes){
      for(var i=0;i<e.attributes.length;i++){
        var a=e.attributes[i];
        if(/^(class|id|data-|role|aria-|type|name|placeholder|href|value|title)/.test(a.name)) attrs+=' '+a.name+'="'+String(a.value).slice(0,70)+'"';
      }
    }
    var own='';
    for(var n=0;n<e.childNodes.length;n++){var c=e.childNodes[n]; if(c.nodeType===3){var t=(c.textContent||'').replace(/\s+/g,' ').trim(); if(t) own+=(own?' ':'')+t.slice(0,60);}}
    out.push('  '.repeat(d)+'<'+tn.toLowerCase()+attrs+'>'+(own?' "'+own+'"':'')+' @['+Math.round(b.left)+','+Math.round(b.top)+' '+Math.round(b.width)+'x'+Math.round(b.height)+']');
    var kids=e.children||[];
    for(var k=0;k<kids.length;k++) walk(kids[k],d+1);
    if(e.shadowRoot){ out.push('  '.repeat(d+1)+'#shadow-root'); var sk=e.shadowRoot.children||[]; for(var m=0;m<sk.length;m++) walk(sk[m],d+2); }
  }
  walk(document.body,0);
  return JSON.stringify({url:location.pathname+location.search, title:document.title, vw:innerWidth, vh:innerHeight, dom:out.join('\n')});
}catch(e){return JSON.stringify({dom:String(e)});}})()
""";

    async Task<string> CopyDomAsync()
    {
        if (_core == null) return "จอยังไม่เปิด";
        var r = await EvalJsonAsync(DomTreeJs);
        if (r == null) return "อ่าน DOM ไม่ได้";
        var url = r.Value.TryGetProperty("url", out var u) ? u.GetString() : "";
        var title = r.Value.TryGetProperty("title", out var ti) ? ti.GetString() : "";
        var vw = r.Value.TryGetProperty("vw", out var w) ? w.GetInt32() : 0;
        var vh = r.Value.TryGetProperty("vh", out var h) ? h.GetInt32() : 0;
        var dom = r.Value.TryGetProperty("dom", out var d) ? d.GetString() : "";
        var header = $"# screen={_cfg.Name} url={url} title={title} viewport={vw}x{vh} ts={DateTime.Now:yyyy-MM-dd HH:mm:ss}\n";
        var text = header + dom;
        var root = AppContext.BaseDirectory;
        string proj = null;
        for (var di = new DirectoryInfo(root); di != null; di = di.Parent)
            if (string.Equals(di.Name, "BOT-AUTOKAI", StringComparison.OrdinalIgnoreCase)) { proj = di.FullName; break; }
        var dir = Path.Combine(proj ?? Storage.Dir, "dom");
        try { Directory.CreateDirectory(dir); } catch { }
        var safe = SafeName(_cfg.Name);
        var path = "";
        var dlg = new SaveFileDialog
        {
            Title = "บันทึก DOM — " + _cfg.Name,
            InitialDirectory = dir,
            FileName = $"{safe}-{DateTime.Now:yyyyMMdd-HHmmss}.txt",
            Filter = "Text (*.txt)|*.txt|All files (*.*)|*.*",
            OverwritePrompt = true
        };
        if (dlg.ShowDialog() == DialogResult.OK) path = dlg.FileName;
        if (path.Length > 0)
        {
            try { File.WriteAllText(path, text, Encoding.UTF8); } catch (Exception ex) { path = "error: " + ex.Message; }
        }
        try { if (InvokeRequired) BeginInvoke(new Action(() => Clipboard.SetText(text))); else Clipboard.SetText(text); } catch { }
        return $"คัดลอก clipboard แล้ว ({text.Length:N0} ตัวอักษร)\n" + (path.Length > 0 ? "บันทึก: " + path : "ไม่ได้บันทึกไฟล์ (กด Cancel)") + "\n" + header;
    }

    // ---------- popup handler + chat commands + auto room (see BotFlow.cs) ----------

    // live snapshot for customer mirror (PNG bytes)
    public async Task<byte[]> CapturePngAsync()
    {
        if (_core == null) return Array.Empty<byte>();
        try
        {
            using var ms = new MemoryStream();
            await _core.CapturePreviewAsync(CoreWebView2CapturePreviewImageFormat.Png, ms);
            return ms.ToArray();
        }
        catch { return Array.Empty<byte>(); }
    }

    async Task<bool> OnServerOrLobbyAsync()
    {
        var r = await EvalJsonAsync("""
(function(){try{return JSON.stringify({v: document.querySelectorAll('[data-name=ssServerListWin], [data-name=ssServerWin], [data-name=lbRoomWin], [data-name=lbCreate], [data-server], [data-channel], [data-act=create], .sv-page:not([hidden])').length>0});}catch(e){return JSON.stringify({v:false});}})()
""");
        return r != null && r.Value.TryGetProperty("v", out var v) && v.GetBoolean();
    }
}

using System.Net.Http;
using System.Text;
using System.Text.Json;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

namespace BotAutokaiAgent;

static class Program
{
    [STAThread]
    static void Main(string[] args)
    {
        ApplicationConfiguration.Initialize();
        string orch = "http://127.0.0.1:8787", id = "RES-01", game = "https://shootingpoint.xyz/";
        for (int i = 0; i < args.Length - 1; i++)
        {
            if (args[i] == "--orchestrator") orch = args[i + 1];
            if (args[i] == "--id") id = args[i + 1];
            if (args[i] == "--game") game = args[i + 1];
        }
        Application.Run(new AgentForm(orch.TrimEnd('/'), id, Environment.MachineName, game));
    }
}

sealed class AgentForm : Form
{
    // Low-RAM defaults (PLAN §20): keep timers running, avoid occlusion throttling, cap heap.
    const string BrowserArgs =
        "--disable-background-timer-throttling --disable-renderer-backgrounding --disable-backgrounding-occluded-windows " +
        "--disable-features=CalculateNativeWinOcclusion,msWebOOUI,msPdfOOUI --disable-extensions --disable-component-update " +
        "--no-first-run --no-default-browser-check --autoplay-policy=no-user-gesture-required --js-flags=--max-old-space-size=256";

    readonly string _orch, _id, _game;
    readonly HttpClient _http = new() { Timeout = TimeSpan.FromSeconds(5) };
    readonly Dictionary<string, BotWindow> _screens = new();
    readonly Label _status = new() { Dock = DockStyle.Fill, TextAlign = ContentAlignment.MiddleLeft, Padding = new Padding(10) };
    readonly System.Windows.Forms.Timer _timer = new() { Interval = 1000 };
    bool _registered;
    int _tick;
    bool _busy;

    public AgentForm(string orch, string id, string host, string game)
    {
        _orch = orch; _id = id; _game = game;
        Text = $"BOT-AUTOKAI Agent — {id} @ {host} — {orch}";
        Width = 460; Height = 120;
        StartPosition = FormStartPosition.Manual;
        Location = new System.Drawing.Point(20, 20);
        Controls.Add(_status);
        _status.Text = "starting…";
        Shown += (_, _) => _timer.Start();
        _timer.Tick += async (_, _) => await Tick();
        FormClosing += (_, _) => { foreach (var w in _screens.Values) w.Close(); };
    }

    async Task Tick()
    {
        if (_busy) return;
        _busy = true;
        try
        {
            if (!_registered) await Register();
            else
            {
                await PollCommands();
                if (++_tick % 5 == 0) await Heartbeat();
            }
        }
        catch (Exception ex) { _status.Text = "net: " + ex.Message; }
        finally { _busy = false; }
    }

    async Task Register()
    {
        var body = JsonSerializer.Serialize(new { id = _id, host = Environment.MachineName });
        var res = await _http.PostAsync(_orch + "/api/agents/register", new StringContent(body, Encoding.UTF8, "application/json"));
        if (res.IsSuccessStatusCode) { _registered = true; _status.Text = "registered · waiting for screens…"; }
        else _status.Text = "register failed: " + (int)res.StatusCode;
    }

    async Task Heartbeat()
    {
        var bots = new Dictionary<string, string>();
        foreach (var kv in _screens) bots[kv.Key] = kv.Value.State;
        var body = JsonSerializer.Serialize(new { id = _id, bots });
        await _http.PostAsync(_orch + "/api/agents/heartbeat", new StringContent(body, Encoding.UTF8, "application/json"));
    }

    async Task PollCommands()
    {
        var txt = await _http.GetStringAsync(_orch + "/api/agents/commands?id=" + Uri.EscapeDataString(_id));
        using var doc = JsonDocument.Parse(txt);
        if (!doc.RootElement.TryGetProperty("commands", out var list) || list.GetArrayLength() == 0) return;
        foreach (var c in list.EnumerateArray())
        {
            var type = c.GetProperty("type").GetString();
            var data = c.GetProperty("data");
            switch (type)
            {
                case "screen.create": await ScreenCreate(data); break;
                case "room.create":
                case "room.join":
                case "room.end":
                case "shooter.join":
                    _status.Text = $"{type}: {data.GetRawText()}";
                    await Report(type == "room.create" ? "room.created" : "room.ready", data);
                    break;
            }
        }
    }

    async Task Report(string type, JsonElement data)
    {
        var room = data.TryGetProperty("roomName", out var rn) ? rn.GetString() : "";
        var botId = data.TryGetProperty("botId", out var bi) ? bi.GetString() : "";
        object payload = type == "room.created"
            ? new { agentId = _id, type, room, gameRoomId = "pending", password = "", channel = "server001/EXPFARM" }
            : new { agentId = _id, type, room, botId };
        var body = JsonSerializer.Serialize(payload);
        await _http.PostAsync(_orch + "/api/agents/events", new StringContent(body, Encoding.UTF8, "application/json"));
    }

    async Task ScreenCreate(JsonElement data)
    {
        var botId = data.GetProperty("botId").GetString();
        if (_screens.ContainsKey(botId)) return;
        var name = data.TryGetProperty("name", out var n) ? n.GetString() : botId;
        var account = data.TryGetProperty("account", out var a) ? a.GetString() : "";
        int w = data.TryGetProperty("w", out var wv) ? wv.GetInt32() : 854;
        int h = data.TryGetProperty("h", out var hv) ? hv.GetInt32() : 480;
        var udf = Path.Combine(AppContext.BaseDirectory, "profiles", Sanitize(name));
        Directory.CreateDirectory(udf);
        var win = new BotWindow(botId, name, account, w, h, udf, BrowserArgs, _game);
        _screens[botId] = win;
        win.Show();
        _status.Text = $"screen up: {name} ({w}x{h}) · {_screens.Count} screens";
    }

    static string Sanitize(string s)
    {
        foreach (var ch in Path.GetInvalidFileNameChars()) s = s.Replace(ch, '_');
        return s;
    }
}

sealed class BotWindow : Form
{
    readonly WebView2 _wv = new() { Dock = DockStyle.Fill };
    readonly string _url;
    public string State { get; private set; } = "ASSIGNED";

    public BotWindow(string botId, string name, string account, int w, int h, string udf, string args, string url)
    {
        Text = $"{name} · {account} · {botId}";
        Width = w; Height = h;
        StartPosition = FormStartPosition.Manual;
        Location = new System.Drawing.Point(60 + Random.Shared.Next(0, 400), 60 + Random.Shared.Next(0, 300));
        _url = url;
        Controls.Add(_wv);
        Shown += async (_, _) =>
        {
            try
            {
                var opts = new CoreWebView2EnvironmentOptions(args);
                var env = await CoreWebView2Environment.CreateAsync(null, udf, opts);
                await _wv.EnsureCoreWebView2Async(env);
                _wv.CoreWebView2.Settings.AreDevToolsEnabled = false;
                _wv.CoreWebView2.Settings.AreDefaultContextMenusEnabled = false;
                _wv.CoreWebView2.Settings.IsStatusBarEnabled = false;
                _wv.CoreWebView2.ProcessFailed += (_, e) =>
                {
                    State = "RECONNECTING";
                    try { BeginInvoke(new Action(() => _wv.Reload())); } catch { }
                };
                _wv.NavigationCompleted += (_, e) => { State = e.IsSuccess ? "LOBBY" : "RECONNECTING"; };
                _wv.CoreWebView2.Navigate(_url);
            }
            catch (Exception ex)
            {
                State = "ERROR: " + ex.Message;
            }
        };
    }
}

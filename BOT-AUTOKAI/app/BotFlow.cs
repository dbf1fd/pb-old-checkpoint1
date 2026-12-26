// BOT-AUTOKAI — per-screen bot actor: single state machine, real-DOM probe, chat commands, room ops.
// Zero-Injection: read-only Runtime.evaluate + trusted CDP Input only.
using System.Text.Json;
using System.Text.RegularExpressions;

namespace BotAutokai;

partial class ScreenCard
{
    public sealed class BotInfo
    {
        public string Screen = "boot";
        public string Role = "";
        public string MoveMode = "idle";
        public string ReadyMode = "always";
        public string LastCmd = "";
        public string Me = "";
        public bool Ready, Host;
        public int Players;
        public string RoomTitle = "";
        public DateTime RoomSince = DateTime.MinValue;
    }

    public BotInfo Bot { get; } = new();

    readonly SemaphoreSlim _opLock = new(1, 1);
    readonly Queue<string> _pendingCmds = new();
    readonly object _cmdLock = new();
    readonly HashSet<string> _seenChatFp = new();
    readonly List<string> _chatLines = new();
    string _chatAnchor = "";
    string _orderRoom = "", _orderPw = "", _orderId = "";
    int _orderCount = 0, _orderNeed = 0;
    bool _tickBusy;
    bool _locked;
    Point _prCanvas = Point.Empty;
    DateTime _nextLockAt = DateTime.MinValue;
    bool _lockByBot;
    int _lookX = 0, _lookY = 0;
    DateTime _readyClickAt = DateTime.MinValue, _readyRandomAt = DateTime.MinValue, _startClickAt = DateTime.MinValue,
             _closeDialogAt = DateTime.MinValue, _popupScanAt = DateTime.MinValue, _joinTryAt = DateTime.MinValue,
             _roomFullSince = DateTime.MinValue, _afkAt = DateTime.MinValue;
    int _startTries, _dialogCloses;
    DateTime _dialogWindowAt = DateTime.MinValue;
    Point _prStart = Point.Empty, _prReady = Point.Empty, _prChange = Point.Empty, _prLeave = Point.Empty, _prClose = Point.Empty;
    bool _prStartDisabled;
    int _vw = 854, _vh = 480;
    string _lastUiSig = "";

    // ---------- order assignment (called from MainForm on UI thread) ----------

    public void AssignOrder(string role, string orderId, string roomName, string roomPw, int count, int extra = 0)
    {
        Bot.Role = role;
        _orderId = orderId;
        _orderRoom = roomName ?? "";
        _orderPw = roomPw ?? "";
        _orderCount = count;
        _orderNeed = count + extra;
        if (_orderNeed < 2) _orderNeed = 2;
        _nextRoomTry = DateTime.MinValue;
        _joinTryAt = DateTime.MinValue;
        _startTries = 0;
        _roomFullSince = DateTime.MinValue;
        UpdateState();
    }

    public void ClearAssign()
    {
        Bot.Role = "";
        _orderId = "";
        _orderRoom = "";
        _orderPw = "";
        _orderCount = 0;
        _orderNeed = 0;
    }

    public async Task<string> CreateOrderRoomAsync()
    {
        var name = string.IsNullOrEmpty(_orderRoom) ? _cfg.RoomName : _orderRoom;
        var pw = string.IsNullOrEmpty(_orderRoom) ? _cfg.RoomPw : _orderPw;
        return await CreateRoomAsync(name, pw, _cfg.RoomMode, _cfg.RoomMap);
    }

    public async Task<bool> JoinOrderRoomAsync() => await JoinRoomAsync(_orderRoom, _orderPw);

    public void EnqueueCmd(string cmd)
    {
        cmd = (cmd ?? "").Trim().TrimStart('#').ToUpperInvariant();
        if (!Regex.IsMatch(cmd, @"^(BM|FR|W|E|R|S|Y|D|A|M)$")) return;
        lock (_cmdLock)
        {
            if (_pendingCmds.Count >= 8) _pendingCmds.Dequeue();
            _pendingCmds.Enqueue(cmd);
        }
    }

    public object BotSnapshot() => new
    {
        screen = Bot.Screen, role = Bot.Role, move = Bot.MoveMode, readyMode = Bot.ReadyMode,
        lastCmd = Bot.LastCmd, me = Bot.Me, players = Bot.Players, ready = Bot.Ready
    };

    public string BotStateShort()
    {
        var role = Bot.Role == "host" ? " head" : Bot.Role == "member" ? " member" : Bot.Role == "shooter" ? " shooter" : "";
        var cmd = Bot.LastCmd.Length > 0 ? $" · #{Bot.LastCmd}" : "";
        return $"{Bot.Screen}{role}{cmd}";
    }

    // ---------- probe (read-only; one evaluate per tick) ----------

    const string ProbeAllJs = BotJs.ProbeAllJs;

    async Task RefreshProbe()
    {
        var p = await EvalJsonAsync(ProbeAllJs.Replace("ME_JSON", JsonSerializer.Serialize(_cfg.User ?? "")));
        if (p != null) ApplyProbe(p.Value);
    }

    void ApplyProbe(JsonElement r)
    {
        string S(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";
        bool B(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.True;
        int I(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt32() : 0;
        Point P(string k) => r.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Object
            ? new Point(v.GetProperty("x").GetInt32(), v.GetProperty("y").GetInt32()) : Point.Empty;

        var prevScreen = Bot.Screen;
        Bot.Screen = S("screen"); if (Bot.Screen.Length == 0) Bot.Screen = "unknown";
        Bot.Me = S("me");
        Bot.Host = B("host");
        Bot.Ready = B("ready");
        Bot.Players = I("players");
        Bot.RoomTitle = S("title");
        var wasLocked = _locked;
        _locked = B("locked");
        if (_locked != wasLocked) { _lookX = _vw / 2; _lookY = _vh / 2; }
        _prCanvas = P("canvasC");
        _prStart = P("start"); _prStartDisabled = B("startDis");
        _prReady = P("readyBtn"); _prChange = P("change"); _prLeave = P("leave"); _prClose = P("close");
        var vw = I("vw"); if (vw > 0) _vw = vw;
        var vh = I("vh"); if (vh > 0) _vh = vh;

        _chatLines.Clear();
        if (r.TryGetProperty("chat", out var ch) && ch.ValueKind == JsonValueKind.Array)
            foreach (var l in ch.EnumerateArray()) { var s = l.GetString(); if (!string.IsNullOrEmpty(s)) _chatLines.Add(s); }

        if (Bot.Screen == "room")
        {
            if (prevScreen != "room") { Bot.RoomSince = DateTime.Now; _roomFullSince = DateTime.MinValue; _readyRandomAt = DateTime.MinValue; _startTries = 0; }
        }
        else if (prevScreen == "room" && Bot.Screen != "room")
        {
            Bot.RoomSince = DateTime.MinValue; _roomFullSince = DateTime.MinValue; _readyRandomAt = DateTime.MinValue; _startTries = 0;
        }

        var sig = $"{Bot.Screen}|{Bot.Role}|{Bot.MoveMode}|{Bot.ReadyMode}|{Bot.LastCmd}|{Bot.Players}|{Bot.Ready}";
        if (sig != _lastUiSig) { _lastUiSig = sig; UpdateState(); }
    }

    // ---------- actor tick: observe → one step ----------

    async Task ActorTick()
    {
        if (!_open || _core == null || _tickBusy) return;
        if (!_opLock.Wait(0)) return;
        _tickBusy = true;
        try
        {
            var p = await EvalJsonAsync(ProbeAllJs.Replace("ME_JSON", JsonSerializer.Serialize(_cfg.User ?? "")));
            if (p == null) return;
            ApplyProbe(p.Value);

            if (Bot.Screen == "login")
            {
                if (_cfg.AutoRelogin && !_busyLogin) await AutoReloginTick();
                return;
            }

            await DrainCmdsAsync();

            if (Bot.Screen == "create_dialog")
            {
                if (!_roomBusy && DateTime.Now >= _closeDialogAt)
                {
                    await CloseCreateDialogAsync();
                    _closeDialogAt = DateTime.Now.AddSeconds(3);
                }
                return;
            }

            if (Bot.Screen == "room") await ReadChatAsync();

            bool auto = Busy || _cfg.AutoRoom;
            if (!auto) { await PopupStepAsync(); return; }

            if (Bot.Screen == "server" || Bot.Screen == "channel")
            {
                if (!_roomBusy && !_joinBusy && DateTime.Now >= _joinTryAt)
                {
                    _joinTryAt = DateTime.Now.AddMilliseconds(1500);
                    await GotoLobbyAsync();
                }
                return;
            }

            if (Bot.Screen == "lobby")
            {
                bool asHost = Busy ? (Bot.Role == "host" || Bot.Role.Length == 0) : _cfg.AutoRoom;
                bool asMember = Busy && (Bot.Role == "member" || Bot.Role == "shooter");
                if (asHost && !_roomBusy && DateTime.Now >= _nextRoomTry)
                {
                    _busyAuto = true;
                    try
                    {
                        var name = Busy && _orderRoom.Length > 0 ? _orderRoom : _cfg.RoomName;
                        var pw = Busy && _orderRoom.Length > 0 ? _orderPw : _cfg.RoomPw;
                        var res = await CreateRoomAsync(name, pw, _cfg.RoomMode, _cfg.RoomMap);
                        bool ok = res.Contains("สร้างแล้ว");
                        _nextRoomTry = DateTime.Now.AddSeconds(ok ? 300 : 25);
                        await RefreshProbe();
                        _state.Text = "ห้อง: " + res.Split('\n')[0];
                    }
                    finally { _busyAuto = false; }
                }
                else if (asMember && !_roomBusy && !_joinBusy && DateTime.Now >= _joinTryAt)
                {
                    _joinTryAt = DateTime.Now.AddSeconds(5);
                    await JoinRoomAsync(_orderRoom, _orderPw);
                    await RefreshProbe();
                }
                return;
            }

            if (Bot.Screen == "room")
            {
                await RoomStepAsync();
                await PopupStepAsync();
                return;
            }

            if (Bot.Screen == "match")
            {
                // no pointer lock while idle: never grab the host mouse outside a command
                await AntiAfkAsync();
                await PopupStepAsync();
                return;
            }

            // unknown: popup / reconnect recovery
            await PopupStepAsync();
        }
        catch { }
        finally { _tickBusy = false; _opLock.Release(); }
    }

    async Task DrainCmdsAsync()
    {
        for (int n = 0; n < 4; n++)
        {
            string cmd;
            lock (_cmdLock) { if (_pendingCmds.Count == 0) break; cmd = _pendingCmds.Dequeue(); }
            await ExecCmdAsync(cmd);
            await Task.Delay(150);
        }
    }

    async Task ExecCmdAsync(string cmd)
    {
        Bot.LastCmd = cmd;
        switch (cmd)
        {
            case "FR":
                if (Bot.Screen == "match") { await EnsurePointerLockAsync(true); try { await DoFireJitterAsync(); } finally { await ReleasePointerLockAsync(); } }
                break;
            case "D":
                Bot.MoveMode = "right";
                if (Bot.Screen == "match") await StrafeAsync("d", "KeyD", 68);
                break;
            case "A":
                Bot.MoveMode = "left";
                if (Bot.Screen == "match") await StrafeAsync("a", "KeyA", 65);
                break;
            case "M":
                Bot.MoveMode = "idle";
                if (Bot.Screen == "match") await ReleaseMoveKeysAsync();
                break;
            case "BM":
                if (Bot.Screen == "match") { await EnsurePointerLockAsync(true); try { await DoKeyAsync("g", "KeyG", 71, 70); } finally { await ReleasePointerLockAsync(); } }
                break;
            case "R": Bot.ReadyMode = "random"; _readyRandomAt = DateTime.MinValue; break;
            case "S": Bot.ReadyMode = "always"; break;
            case "Y": Bot.ReadyMode = "never"; break;
            case "W":
                if (_cfg.WAction == "swap" && _prChange != Point.Empty)
                {
                    await CdpClick(_prChange.X, _prChange.Y);
                    await Task.Delay(400);
                }
                break;
            case "E":
                await ClickRoomButtonAsync("rrLeave", _prLeave);
                break;
        }
        UpdateState();
    }

    async Task RoomStepAsync()
    {
        bool member = Bot.Role == "member" || Bot.Role == "shooter";
        bool host = Bot.Role == "host";

        if (member && Bot.ReadyMode != "never" && !Bot.Ready && DateTime.Now >= _readyClickAt)
        {
            if (Bot.ReadyMode == "random" && _readyRandomAt == DateTime.MinValue)
                _readyRandomAt = DateTime.Now.AddMilliseconds(1000 + Random.Shared.Next(0, 2000));
            if (Bot.ReadyMode == "random" && DateTime.Now < _readyRandomAt) return;
            _readyClickAt = DateTime.Now.AddSeconds(3);
            await ClickReadyAsync();
            return;
        }

        if (host && _cfg.AutoStart && Bot.ReadyMode != "never" && DateTime.Now >= _startClickAt)
        {
            int need = _orderNeed > 0 ? _orderNeed : Math.Max(2, _orderCount > 0 ? _orderCount : 2);
            if (Bot.Players < need) { _roomFullSince = DateTime.MinValue; _startTries = 0; return; }
            if (_roomFullSince == DateTime.MinValue)
            {
                int delay = Bot.ReadyMode == "random" ? Random.Shared.Next(1800, 4000) : Random.Shared.Next(600, 1500);
                _roomFullSince = DateTime.Now.AddMilliseconds(delay);
                return;
            }
            if (DateTime.Now < _roomFullSince) return;
            if (_startTries >= 3) return;
            if (_prStart == Point.Empty || _prStartDisabled)
            {
                // host not ready yet: press ready/start once, then wait for the button to enable
                await ClickReadyAsync();
                _startClickAt = DateTime.Now.AddSeconds(4);
                return;
            }
            _startTries++;
            _startClickAt = DateTime.Now.AddSeconds(12);
            await CdpClick(_prStart.X, _prStart.Y);
            await Task.Delay(500);
            await RefreshProbe();
            UpdateState();
        }
    }

    async Task ClickReadyAsync()
    {
        if (_prReady != Point.Empty) await CdpClick(_prReady.X, _prReady.Y);
        else if (_prStart != Point.Empty) await CdpClick(_prStart.X, _prStart.Y);
        else return;
        await Task.Delay(450);
        await RefreshProbe();
    }

    async Task ClickRoomButtonAsync(string dataName, Point cached)
    {
        if (cached != Point.Empty) { await CdpClick(cached.X, cached.Y); return; }
        await ClickSelectorAsync($"[data-name={dataName}]", "", 1200);
    }

    async Task CloseCreateDialogAsync()
    {
        if (DateTime.Now >= _dialogWindowAt + TimeSpan.FromSeconds(10)) { _dialogCloses = 0; _dialogWindowAt = DateTime.Now; }
        _dialogCloses++;
        if (_prClose != Point.Empty) await CdpClick(_prClose.X, _prClose.Y);
        else await DoKeyAsync("Escape", "Escape", 27, 0);
        await Task.Delay(400);
        if (_dialogCloses >= 3)
        {
            _nextRoomTry = DateTime.Now.AddSeconds(45);
            _state.Text = "ปิด dialog .rs-box ไม่ได้ — พัก 45 วิ";
            _dialogCloses = 0;
        }
    }

    // ---------- chat: read DOM lines, dedup, forward to MainForm ----------

    async Task ReadChatAsync()
    {
        if (_chatLines.Count == 0) return;
        int idx = _chatAnchor.Length > 0 ? _chatLines.LastIndexOf(_chatAnchor) : -1;
        IEnumerable<string> fresh;
        if (idx >= 0) fresh = _chatLines.Skip(idx + 1);
        else if (_chatAnchor.Length == 0) fresh = _chatLines.Skip(Math.Max(0, _chatLines.Count - 1));
        else fresh = _chatLines;

        foreach (var line in fresh)
        {
            var t = line.Trim();
            if (t.Length == 0 || t.Length > 200) continue;
            var fp = t.Length > 80 ? t.Substring(0, 80) : t;
            if (!_seenChatFp.Add(fp)) continue;
            if (_seenChatFp.Count > 300) _seenChatFp.Clear();
            var m = Regex.Match(t, @"#(BM|FR|W|E|R|S|Y|D|A|M)\b");
            if (m.Success) _main.OnChatCmd(this, m.Groups[1].Value, fp);
        }
        _chatAnchor = _chatLines[^1];
        await Task.CompletedTask;
    }

    // ---------- popup / reconnect recovery (throttled) ----------

    async Task PopupStepAsync()
    {
        if (DateTime.Now < _popupScanAt) return;
        _popupScanAt = DateTime.Now.AddMilliseconds(2000);
        var (rs, login, items) = await ScanUiAsync();
        if (rs || login) return;

        if (DateTime.Now >= _reconnectAt)
        {
            var rc = items.FirstOrDefault(i => Regex.IsMatch(i.t, @"^(เชื่อมต่อใหม่|เชื่อมต่ออีกครั้ง|ลองอีกครั้ง|ลองใหม่|เข้าสู่ระบบอีกครั้ง|เข้าสู่ระบบ|ออกจากระบบ|กลับสู่หน้าหลัก|Reconnect|Re-?login|Retry)$", RegexOptions.IgnoreCase));
            if (rc.t != null)
            {
                await CdpClick(rc.x, rc.y);
                _reconnectAt = DateTime.Now.AddSeconds(8);
                _popupClickAt = DateTime.Now.AddMilliseconds(2500);
                return;
            }
        }

        if (DateTime.Now >= _popupClickAt)
        {
            var safe = items.Where(i => Regex.IsMatch(i.t, @"^(รับ|รับรางวัล|รับของ|ตกลง|OK|ยืนยัน|ปิด|×|✕|X)$")).ToList();
            var pick = safe.FirstOrDefault(i => Regex.IsMatch(i.t, @"^(รับ|รับรางวัล|รับของ)$"));
            if (pick.t == null) pick = safe.FirstOrDefault();
            if (pick.t != null)
            {
                await CdpClick(pick.x, pick.y);
                _popupClickAt = DateTime.Now.AddMilliseconds(1500);
            }
        }
    }

    // ---------- input (trusted CDP Input only) ----------

    async Task DoKeyAsync(string key, string code, int vk, int holdMs)
    {
        if (_core == null) return;
        await DoKeyDownAsync(key, code, vk);
        if (holdMs > 0) await Task.Delay(holdMs);
        await DoKeyUpAsync(key, code, vk);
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

    async Task StrafeAsync(string key, string code, int vk)
    {
        await DoKeyDownAsync(key, code, vk);
        await Task.Delay(450 + Random.Shared.Next(0, 300));
        await DoKeyUpAsync(key, code, vk);
    }

    async Task ReleaseMoveKeysAsync()
    {
        await DoKeyUpAsync("w", "KeyW", 87);
        await DoKeyUpAsync("a", "KeyA", 65);
        await DoKeyUpAsync("s", "KeyS", 83);
        await DoKeyUpAsync("d", "KeyD", 68);
    }

    async Task DoFireJitterAsync()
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

    // game ignores mouse/look/fire until pointer lock is active: click the canvas again when unlocked
    async Task EnsurePointerLockAsync(bool force)
    {
        if (_locked || _core == null) return;
        if (!force && DateTime.Now < _nextLockAt) return;
        _nextLockAt = DateTime.Now.AddMilliseconds(1500);
        var p = _prCanvas != Point.Empty ? _prCanvas : new Point(_vw / 2, _vh / 2);
        await CdpClick(p.X, p.Y);
        await Task.Delay(350);
        await RefreshProbe();
        if (_locked) _lockByBot = true;
    }

    // lock is held only for the duration of one command; released right after so the host mouse stays free
    async Task ReleasePointerLockAsync()
    {
        if (_core == null || !_lockByBot) return;
        _lockByBot = false;
        try { await EvalJsonAsync("(function(){try{if(document.pointerLockElement)document.exitPointerLock();return 'null';}catch(e){return 'null';}})()"); } catch { }
        _locked = false;
    }

    public async Task LookAsync(int dx, int dy)
    {
        if (_core == null) return;
        if (Bot.Screen == "match" && !_locked) await EnsurePointerLockAsync(true);
        try
        {
            int steps = Math.Max(1, Math.Min(8, Math.Max(Math.Abs(dx), Math.Abs(dy)) / 14));
            int sx = dx / steps, sy = dy / steps;
            for (int i = 0; i < steps; i++)
            {
                _lookX += sx; _lookY += sy;
                await _core.CallDevToolsProtocolMethodAsync("Input.dispatchMouseEvent", JsonSerializer.Serialize(new { type = "mouseMoved", x = _lookX, y = _lookY, button = "none" }));
                await Task.Delay(12);
            }
        }
        finally { if (Bot.Screen == "match") await ReleasePointerLockAsync(); }
    }

    async Task AntiAfkAsync()
    {
        if (Bot.Role == "shooter") return; // shooter is driven by customer commands only
        if (Bot.MoveMode != "idle") return;
        if (DateTime.Now < _afkAt) return;
        _afkAt = DateTime.Now.AddSeconds(15 + Random.Shared.Next(0, 10));
        bool right = Random.Shared.Next(0, 2) == 0;
        await StrafeAsync(right ? "d" : "a", right ? "KeyD" : "KeyA", right ? 68 : 65);
    }

    // raw key press/release from the customer portal manual pad (trusted CDP Input)
    static readonly Dictionary<string, (string key, int vk)> KeyMap = new()
    {
        ["KeyW"] = ("w", 87), ["KeyA"] = ("a", 65), ["KeyS"] = ("s", 83), ["KeyD"] = ("d", 68),
        ["Space"] = (" ", 32), ["ShiftLeft"] = ("Shift", 16), ["ControlLeft"] = ("Control", 17),
        ["KeyR"] = ("r", 82), ["KeyG"] = ("g", 71), ["KeyE"] = ("e", 69), ["KeyF"] = ("f", 70),
        ["KeyQ"] = ("q", 81), ["Digit1"] = ("1", 49), ["Digit2"] = ("2", 50), ["Digit3"] = ("3", 51),
        ["Tab"] = ("Tab", 9), ["Escape"] = ("Escape", 27), ["Enter"] = ("Enter", 13), ["KeyB"] = ("b", 66)
    };

    public async Task RawKeyAsync(string code, bool down)
    {
        if (_core == null || !KeyMap.TryGetValue(code ?? "", out var k)) return;
        bool got = await _opLock.WaitAsync(0);
        try
        {
            if (down) await DoKeyDownAsync(k.key, code, k.vk);
            else await DoKeyUpAsync(k.key, code, k.vk);
        }
        finally { if (got) _opLock.Release(); }
    }
}

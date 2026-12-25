using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace PBStealth;

/// <summary>LAN HTTP control panel for the phone browser. Token-gated; serves one
/// mobile page and JSON settings/exit endpoints that reuse Program functions.</summary>
public static class RemoteServer
{
    static TcpListener _listener;
    static CancellationTokenSource _cts;
    public static int Port { get; private set; }
    public static bool Running => _listener != null;

    public static string NewToken() => Convert.ToHexString(RandomNumberGenerator.GetBytes(12)).ToLowerInvariant();

    public static void StartIfEnabled()
    {
        if (Program.RemoteEnabled) Start();
    }

    public static void Start()
    {
        if (_listener != null) return;
        if (string.IsNullOrWhiteSpace(Program.RemoteToken)) { Program.RemoteToken = NewToken(); Program.SaveConfig(); }
        int startPort = Math.Clamp(Program.RemotePort, 1024, 65535);
        TcpListener found = null;
        int chosen = startPort;
        for (int p = startPort; p < Math.Min(65535, startPort + 20); p++)
        {
            try
            {
                var l = new TcpListener(IPAddress.Any, p);
                l.Start();
                found = l;
                chosen = p;
                break;
            }
            catch { }
        }
        if (found == null)
        {
            Program.Log("remote: no free port near " + startPort);
            return;
        }
        _listener = found;
        Port = chosen;
        _cts = new CancellationTokenSource();
        var ct = _cts.Token;
        _ = Task.Run(() => AcceptLoop(found, ct));
        Program.Log("remote: listening on port " + Port);
    }

    public static void Stop()
    {
        if (_listener == null) return;
        try { _cts?.Cancel(); } catch { }
        try { _listener?.Stop(); } catch { }
        _listener = null;
        _cts = null;
        Port = 0;
        Program.Log("remote: stopped");
    }

    static async Task AcceptLoop(TcpListener listener, CancellationToken ct)
    {
        while (!ct.IsCancellationRequested)
        {
            TcpClient client = null;
            try { client = await listener.AcceptTcpClientAsync(ct).ConfigureAwait(false); }
            catch
            {
                if (ct.IsCancellationRequested) break;
                continue;
            }
            _ = Task.Run(() => HandleClient(client, ct));
        }
    }

    static void HandleClient(TcpClient client, CancellationToken ct)
    {
        using (client)
        {
            try
            {
                client.ReceiveTimeout = 5000;
                client.SendTimeout = 5000;
                using var stream = client.GetStream();
                using var reader = new StreamReader(stream, new UTF8Encoding(false), false, 8192, true);
                string reqLine = reader.ReadLine();
                if (string.IsNullOrWhiteSpace(reqLine)) return;
                string[] parts = reqLine.Split(' ');
                if (parts.Length < 2) return;
                string method = parts[0].ToUpperInvariant();
                string target = parts[1];
                int contentLen = 0;
                string header;
                while (!string.IsNullOrEmpty(header = reader.ReadLine()))
                {
                    int idx = header.IndexOf(':');
                    if (idx > 0 && header[..idx].Trim().Equals("Content-Length", StringComparison.OrdinalIgnoreCase))
                        int.TryParse(header[(idx + 1)..].Trim(), out contentLen);
                }
                if (contentLen < 0 || contentLen > 65536)
                {
                    Send(stream, 413, "text/plain; charset=utf-8", "too large");
                    return;
                }
                string body = "";
                if (contentLen > 0)
                {
                    var buf = new char[contentLen];
                    int read = 0;
                    while (read < contentLen)
                    {
                        int n = reader.Read(buf, read, contentLen - read);
                        if (n <= 0) break;
                        read += n;
                    }
                    body = new string(buf, 0, read);
                }
                int q = target.IndexOf('?');
                string path = q >= 0 ? target[..q] : target;
                string query = q >= 0 ? target[(q + 1)..] : "";
                string token = QueryParam(query, "t");
                bool auth = !string.IsNullOrEmpty(token) &&
                            string.Equals(token, Program.RemoteToken, StringComparison.Ordinal);

                if (path == "/favicon.ico")
                {
                    Send(stream, 204, "text/plain", "");
                    return;
                }
                if (!auth)
                {
                    Send(stream, 403, "text/html; charset=utf-8",
                        "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>" +
                        "<body style='background:#0b0f14;color:#e6edf3;font-family:system-ui,sans-serif;padding:24px'>" +
                        "<h3>RuntimeBroker remote</h3><p>Open the full link shown in the RuntimeBroker app (token required).</p></body>");
                    return;
                }
                if (method == "GET" && (path == "/" || path == "/index.html"))
                {
                    Send(stream, 200, "text/html; charset=utf-8", PageHtml);
                    return;
                }
                if (method == "GET" && path == "/api/state")
                {
                    Send(stream, 200, "application/json; charset=utf-8", StateJson());
                    return;
                }
                if (method == "POST" && path == "/api/exit")
                {
                    string action = "exit";
                    try
                    {
                        using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                        if (doc.RootElement.ValueKind == JsonValueKind.Object &&
                            doc.RootElement.TryGetProperty("action", out var a) &&
                            a.ValueKind == JsonValueKind.String)
                            action = a.GetString() ?? "exit";
                    }
                    catch { }
                    if (action != "exit_game") action = "exit";
                    Send(stream, 200, "application/json; charset=utf-8",
                        JsonSerializer.Serialize(new Dictionary<string, object> { ["ok"] = true, ["action"] = action }));
                    _ = Task.Run(async () =>
                    {
                        await Task.Delay(350).ConfigureAwait(false);
                        Program.RunOnUi(() =>
                        {
                            if (action == "exit_game") Program.ExitAndCloseGame();
                            else Program.RequestExit();
                        });
                    });
                    return;
                }
                if (method == "POST" && path == "/api/settings")
                {
                    string err = null;
                    bool oldMobile = Program.MobileBypass;
                    bool oldHide = Program.RemoteHidePcPanel;
                    bool oldCapture = Program.CaptureGuardEnabled;
                    string oldLang = I18n.Lang;
                    try
                    {
                        using var doc = JsonDocument.Parse(string.IsNullOrWhiteSpace(body) ? "{}" : body);
                        if (doc.RootElement.ValueKind != JsonValueKind.Object) throw new Exception("JSON object required");
                        Program.ApplyConfig(doc.RootElement);
                        Program.SaveConfig();
                        Program.OnRemoteConfigApplied(oldMobile, oldHide, oldCapture, oldLang);
                    }
                    catch (Exception e) { err = e.Message; }
                    if (err != null)
                    {
                        Send(stream, 400, "application/json; charset=utf-8",
                            JsonSerializer.Serialize(new Dictionary<string, string> { ["error"] = err }));
                        return;
                    }
                    Send(stream, 200, "application/json; charset=utf-8", StateJson());
                    return;
                }
                Send(stream, 404, "text/plain; charset=utf-8", "not found");
            }
            catch (Exception e)
            {
                Program.Log("remote: " + e.Message);
                try { using var s = client.GetStream(); Send(s, 500, "text/plain; charset=utf-8", "server error"); } catch { }
            }
        }
    }

    static string QueryParam(string query, string key)
    {
        if (string.IsNullOrEmpty(query)) return "";
        foreach (var pair in query.Split('&'))
        {
            int eq = pair.IndexOf('=');
            string k = eq >= 0 ? pair[..eq] : pair;
            if (!k.Equals(key, StringComparison.OrdinalIgnoreCase)) continue;
            string v = eq >= 0 ? pair[(eq + 1)..] : "";
            return WebUtility.UrlDecode(v);
        }
        return "";
    }

    static string StateJson()
    {
        var d = Program.SnapshotConfig();
        d.Remove("remoteToken");
        d.Remove("licenseServer");
        d.Remove("browserPath");
        d["bindChoices"] = Program.BindChoices();
        d["remoteUrls"] = LocalUrls();
        return JsonSerializer.Serialize(d);
    }

    static readonly string[] VirtualAdapterMarkers =
    {
        "vpn", "wireguard", "tailscale", "zerotier", "openvpn", "tap-", "tap ", "tun ", "ppp",
        "npcap", "loopback", "vmware", "virtualbox", "vbox", "hyper-v", "vethernet", "wsl", "docker"
    };

    public static List<string> LocalUrls()
    {
        var found = new List<(int Score, string Url)>();
        int port = Port != 0 ? Port : Math.Clamp(Program.RemotePort, 1024, 65535);
        string token = Program.RemoteToken ?? "";
        try
        {
            foreach (var ni in NetworkInterface.GetAllNetworkInterfaces())
            {
                if (ni.OperationalStatus != OperationalStatus.Up) continue;
                if (ni.NetworkInterfaceType == NetworkInterfaceType.Loopback ||
                    ni.NetworkInterfaceType == NetworkInterfaceType.Tunnel) continue;
                string label = ((ni.Description ?? "") + " " + (ni.Name ?? "")).ToLowerInvariant();
                bool virtualAdapter = false;
                foreach (var marker in VirtualAdapterMarkers)
                    if (label.Contains(marker, StringComparison.Ordinal)) { virtualAdapter = true; break; }
                if (virtualAdapter) continue;

                IPInterfaceProperties props;
                try { props = ni.GetIPProperties(); } catch { continue; }
                bool hasGateway = false;
                try
                {
                    foreach (var gw in props.GatewayAddresses)
                    {
                        if (gw.Address == null || gw.Address.AddressFamily != AddressFamily.InterNetwork) continue;
                        if (!gw.Address.Equals(IPAddress.Any)) { hasGateway = true; break; }
                    }
                }
                catch { }

                foreach (var ua in props.UnicastAddresses)
                {
                    if (ua.Address.AddressFamily != AddressFamily.InterNetwork) continue;
                    string ip = ua.Address.ToString();
                    if (ip.StartsWith("169.254.", StringComparison.Ordinal)) continue;
                    int score = 0;
                    if (hasGateway) score += 100;
                    if (ni.NetworkInterfaceType == NetworkInterfaceType.Wireless80211) score += 20;
                    else if (ni.NetworkInterfaceType == NetworkInterfaceType.Ethernet) score += 10;
                    if (ip.StartsWith("192.168.", StringComparison.Ordinal)) score += 5;
                    found.Add((score, "http://" + ip + ":" + port + "/?t=" + token));
                }
            }
        }
        catch { }
        var urls = found.OrderByDescending(x => x.Score).Select(x => x.Url).ToList();
        if (urls.Count == 0) urls.Add("http://127.0.0.1:" + port + "/?t=" + token);
        return urls;
    }

    static string StatusText(int code) => code switch
    {
        200 => "OK", 204 => "No Content", 400 => "Bad Request", 403 => "Forbidden",
        404 => "Not Found", 413 => "Payload Too Large", 500 => "Internal Server Error", _ => "OK"
    };

    static void Send(Stream stream, int code, string contentType, string body)
    {
        byte[] bytes = Encoding.UTF8.GetBytes(body ?? "");
        string head = "HTTP/1.1 " + code + " " + StatusText(code) + "\r\n" +
                      "Content-Type: " + contentType + "\r\n" +
                      "Content-Length: " + bytes.Length + "\r\n" +
                      "Cache-Control: no-store\r\n" +
                      "Connection: close\r\n\r\n";
        byte[] hb = Encoding.ASCII.GetBytes(head);
        stream.Write(hb, 0, hb.Length);
        if (bytes.Length > 0) stream.Write(bytes, 0, bytes.Length);
        stream.Flush();
    }

    const string PageHtml = """
<!doctype html>
<html lang="th">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<meta name="theme-color" content="#0b0f14">
<title>RuntimeBroker Remote</title>
<style>
* { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
html, body { margin: 0; background: #0b0f14; color: #e6edf3; font-family: system-ui, -apple-system, "Segoe UI", sans-serif; }
header { position: sticky; top: 0; z-index: 5; display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 12px 14px; background: rgba(11,15,20,.96); border-bottom: 1px solid #243244; backdrop-filter: blur(8px); }
.brand { font-weight: 800; letter-spacing: .5px; font-size: 16px; }
.brand small { color: #8b98a8; font-weight: 600; }
.pill { font-size: 12px; color: #79c0ff; border: 1px solid #243244; border-radius: 999px; padding: 4px 10px; }
.pill.err { color: #f85149; border-color: #f85149; }
.pill.ok { color: #3fb950; border-color: #3fb950; }
.tabs { display: flex; gap: 6px; overflow-x: auto; padding: 10px 12px 0; position: sticky; top: 57px; z-index: 4; background: #0b0f14; }
.tabs button { flex: 0 0 auto; border: 1px solid #243244; background: #111821; color: #8b98a8; border-radius: 10px; padding: 9px 14px; font-weight: 700; font-size: 13px; }
.tabs button.on { color: #fff; background: #1f6feb; border-color: #1f6feb; }
main { padding: 12px 12px 90px; max-width: 760px; margin: 0 auto; }
.card { background: #111821; border: 1px solid #243244; border-radius: 14px; padding: 12px 14px; margin-bottom: 12px; }
.title { font-size: 12px; font-weight: 800; color: #79c0ff; letter-spacing: .6px; margin-bottom: 6px; }
.row { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 0; border-bottom: 1px solid rgba(36,50,68,.55); }
.row:last-child { border-bottom: 0; }
.rl { flex: 1; min-width: 0; font-size: 14px; line-height: 1.35; }
.rv { display: block; color: #8b98a8; font-size: 12px; margin-top: 2px; font-variant-numeric: tabular-nums; }
input[type=checkbox] { width: 24px; height: 24px; accent-color: #1f6feb; flex: 0 0 auto; }
input[type=range] { width: 100%; accent-color: #1f6feb; height: 32px; }
input[type=color] { width: 54px; height: 36px; background: transparent; border: 1px solid #243244; border-radius: 8px; padding: 2px; }
input[type=number].num { flex: 0 0 88px; width: 88px; background: #151c26; color: #e6edf3; border: 1px solid #243244; border-radius: 8px; padding: 8px 6px; font-size: 14px; text-align: right; }
select { max-width: 58%; min-width: 48%; background: #151c26; color: #e6edf3; border: 1px solid #243244; border-radius: 10px; padding: 10px 10px; font-size: 14px; }
.slider-wrap { padding: 8px 0 4px; border-bottom: 1px solid rgba(36,50,68,.55); }
.slider-wrap .row { border-bottom: 0; padding-bottom: 0; }
.blk { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; padding: 6px 0 2px; }
.blk label { display: flex; align-items: center; gap: 9px; background: #151c26; border: 1px solid #243244; border-radius: 10px; padding: 10px; font-size: 13px; }
.blk input { width: 20px; height: 20px; }
.urls { font-size: 12px; color: #c9d6e5; word-break: break-all; line-height: 1.6; }
.urls .url { padding: 8px 10px; background: #151c26; border: 1px solid #243244; border-radius: 10px; margin: 6px 0; font-family: ui-monospace, Consolas, monospace; }
.hint { color: #8b98a8; font-size: 12px; line-height: 1.5; margin-top: 8px; }
button.act { width: 100%; background: #1f6feb; color: #fff; border: 0; border-radius: 12px; padding: 13px; font-weight: 800; font-size: 14px; margin-top: 8px; }
button.act.danger { background: #9e2325; }
#toast { position: fixed; left: 50%; bottom: 20px; transform: translateX(-50%) translateY(80px); opacity: 0; background: #243244; color: #fff; padding: 10px 18px; border-radius: 999px; font-size: 13px; transition: all .2s; z-index: 10; pointer-events: none; }
#toast.on { opacity: 1; transform: translateX(-50%) translateY(0); }
</style>
</head>
<body>
<header>
  <div class="brand">RuntimeBroker <small>REMOTE</small></div>
  <div id="conn" class="pill">connecting...</div>
</header>
<div class="tabs" id="tabs"></div>
<main id="content"></main>
<div id="toast"></div>
<script>
(function () {
  "use strict";
  var state = null, pending = {}, saveTimer = null, activeTab = "remote";
  var $tabs = document.getElementById("tabs");
  var $content = document.getElementById("content");
  var $conn = document.getElementById("conn");
  var $toast = document.getElementById("toast");

  function isEn() { return state && state.lang === "en"; }
  function tr(th, en) { return isEn() ? en : th; }
  function esc(s) {
    return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
      return {"&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"}[c];
    });
  }
  function token() { return new URLSearchParams(location.search).get("t") || ""; }
  function setConn(txt, cls) { $conn.textContent = txt; $conn.className = "pill" + (cls ? " " + cls : ""); }
  function flash(txt) { $toast.textContent = txt; $toast.classList.add("on"); setTimeout(function () { $toast.classList.remove("on"); }, 1200); }
  function argbToHex(n) { var u = Number(n) >>> 0; return "#" + ("000000" + (u & 0xFFFFFF).toString(16)).slice(-6); }
  function hexToArgb(h) { var rgb = parseInt(h.slice(1), 16) & 0xFFFFFF; var u = (0xFF000000 | rgb) >>> 0; return u > 0x7FFFFFFF ? u - 0x100000000 : u; }

  var TABS = [
    ["remote", ["รีโมท", "REMOTE"]], ["esp", ["ESP", "ESP"]], ["aim", ["เล็ง", "AIM"]],
    ["turbo", ["TURBO", "TURBO"]], ["swap", ["สับปืน", "SWAP"]], ["display", ["จอ", "DISPLAY"]]
  ];
  var BONE_OPTS = ["auto", "head", "neck", "chest", "pelvis", "upperarm", "forearm", "hand", "thigh", "shin", "foot"];
  var BLOCK_PARTS = [["head", "ศีรษะ (Head)"], ["neck", "คอ (Neck)"], ["chest", "อก (Chest)"], ["pelvis", "เชิงกราน (Pelvis)"],
    ["upperarm", "ต้นแขน (Upper arm)"], ["forearm", "แขน (Forearm)"], ["hand", "มือ (Hand)"],
    ["thigh", "ต้นขา (Thigh)"], ["shin", "น่อง (Shin)"], ["foot", "เท้า (Foot)"]];
  var SECTIONS = {
    remote: [
      { title: ["ควบคุมผ่านมือถือ", "REMOTE CONTROL"], items: [
        { k: "remoteHidePcPanel", t: "check", l: ["ซ่อน panel + tray บน PC (ติ๊ก = ซ่อน / ไม่ติ๊ก = แสดง)", "Hide PC settings panel + tray icon (tick = hide / untick = show)"] }
      ] }
    ],
    esp: [
      { title: ["OVERLAY ELEMENTS", "OVERLAY ELEMENTS"], items: [
        { k: "overlay", t: "check", l: ["แสดง overlay", "Draw overlay"] },
        { k: "esp", t: "check", l: ["เปิด ESP", "Enable ESP"] },
        { k: "showBox", t: "check", l: ["กรอบเป้า (Box)", "Box"] },
        { k: "showSkeleton", t: "check", l: ["โครงกระดูก (Skeleton)", "Skeleton"] },
        { k: "showHp", t: "check", l: ["แถบ HP (HP bar)", "HP bar"] },
        { k: "showName", t: "check", l: ["ชื่อเป้า (Name)", "Name"] },
        { k: "showDist", t: "check", l: ["ระยะทาง (Distance)", "Distance"] },
        { k: "showWeapon", t: "check", l: ["ชื่ออาวุธที่ถือ", "Held weapon label"] },
        { k: "showTeam", t: "check", l: ["แสดงเพื่อนร่วมทีม", "Show teammates"] }
      ] },
      { title: ["สี", "COLOURS"], items: [
        { k: "enemyColor", t: "color", l: ["สีศัตรู", "Enemy colour"] },
        { k: "teamColor", t: "color", l: ["สีเพื่อนร่วมทีม", "Team colour"] }
      ] }
    ],
    aim: [
      { title: ["AIM", "AIM"], items: [
        { k: "aim", t: "check", l: ["เปิด Aim Assist", "Enable aim assist"] },
        { k: "aimSmooth", t: "range", l: ["Smooth (ช้า→เร็ว)", "Smooth (slow→fast)"], min: 1, max: 100, step: 1 },
        { k: "aimFovMode", t: "select", l: ["โหมด FOV", "FOV mode"], opts: [["deg", ["องศา (Degrees)", "Degrees"]], ["px", ["พิกเซล (Pixels)", "Pixels"]]] },
        { k: "aimFovDeg", t: "range", l: ["FOV องศา", "FOV degrees"], min: 1, max: 180, step: 1, suffix: "°" },
        { k: "aimFovPx", t: "range", l: ["FOV พิกเซล", "FOV pixels"], min: 1, max: 1400, step: 1, suffix: "px" },
        { k: "aimBone", t: "select", l: ["จุดเล็ง (Bone)", "Target bone"], opts: BONE_OPTS },
        { k: "aimVisibleOnly", t: "check", l: ["เล็งเฉพาะที่มองเห็น (ไม่ทะลุกำแพง)", "Visible only (no wall lock)"] },
        { k: "aimHold", t: "check", l: ["ต้องกดปุ่มค้างก่อนเล็ง (Hold to aim)", "Hold to aim"] },
        { k: "aimHoldKey", t: "bind", l: ["ปุ่มค้างเล็ง (Hold key)", "Hold key"] },
        { k: "aimBlock", t: "block", l: ["อวัยวะที่ห้ามล็อค (Never lock)", "Never lock (body parts)"] },
        { k: "aimPredictMs", t: "range", l: ["Lead (นำเป้า)", "Lead"], min: 0, max: 250, step: 1, suffix: "ms" },
        { k: "aimTrack", t: "range", l: ["Track", "Track"], min: 0, max: 150, step: 5, scale: 100, suffix: "%" },
        { k: "aimDrawFov", t: "check", l: ["วาดวง FOV", "Draw FOV circle"] },
        { k: "crosshair", t: "check", l: ["วาด crosshair", "Draw crosshair"] },
        { k: "hideLockLabel", t: "check", l: ["ซ่อน label/จุดของเป้าที่ล็อค", "Hide lock indicator (label + dot)"] }
      ] }
    ],
    turbo: [
      { title: ["TURBO — รีโหลด / สลับอาวุธ", "TURBO — RELOAD / SWAP"], items: [
        { k: "itemBoostReloadOn", t: "check", l: ["เปิดรีโหลดกระสุนเร็ว", "Fast ammo reload"] },
        { k: "itemBoostReload", t: "range", l: ["ระดับรีโหลด", "Reload level"], min: 0, max: 90, step: 1, suffix: "%" },
        { k: "itemBoostSwapOn", t: "check", l: ["เปิดสลับอาวุธเร็ว", "Fast weapon swap"] },
        { k: "itemBoostSwap", t: "range", l: ["ระดับสลับอาวุธ", "Swap level"], min: 0, max: 90, step: 1, suffix: "%" }
      ] },
      { title: ["แรงดีด / กระสุนตรง", "RECOIL / SPREAD"], items: [
        { k: "noRecoilOn", t: "check", l: ["เปิดลดแรงดีด (No recoil)", "No recoil"] },
        { k: "noRecoil", t: "range", l: ["ระดับลดแรงดีด", "Recoil level"], min: 0, max: 100, step: 1, suffix: "%" },
        { k: "noSpreadOn", t: "check", l: ["เปิดกระสุนตรง (No spread)", "No spread"] },
        { k: "noSpread", t: "range", l: ["ระดับลดการกระจาย", "Spread level"], min: 0, max: 100, step: 1, suffix: "%" }
      ] },
      { title: ["TRIGGERBOT", "TRIGGERBOT"], items: [
        { k: "triggerOn", t: "check", l: ["ยิงอัตโนมัติเมื่อเล็งตรงเป้า", "Auto-fire when crosshair on target"] },
        { k: "triggerHold", t: "check", l: ["กดค้างเพื่อยิง (Hold to fire)", "Hold to fire"] },
        { k: "triggerHoldKey", t: "bind", l: ["ปุ่มค้างยิง (Hold key)", "Hold key"] }
      ] }
    ],
    swap: [
      { title: ["สับอาวุธเร็ว (APK-style)", "QUICK KNIFE SWAP (APK-style)"], items: [
        { k: "knifeSwapOn", t: "check", l: ["เปิดสับอาวุธเร็ว (กดปุ่มค้าง)", "Enable quick knife swap (hold key)"] },
        { k: "knifeSwapKey", t: "bind", l: ["ปุ่มสับอาวุธ (Swap key)", "Swap key"] },
        { k: "knifeSwapGun", t: "select", l: ["ปืนที่สับ", "Gun"], opts: [["primary", ["ปืนหลัก → มีด (Primary)", "Primary → knife"]], ["secondary", ["ปืนรอง → มีด (Secondary)", "Secondary → knife"]]] },
        { k: "knifeSwapDelayMs", t: "range", l: ["ดีเลย์ระหว่างรอบ", "Cycle delay"], min: 0, max: 2000, step: 50, suffix: " ms" }
      ] }
    ],
    display: [
      { title: ["DISPLAY", "DISPLAY"], items: [
        { k: "statusText", t: "check", l: ["ข้อความสถานะ (มุมซ้ายบน)", "Status text (top-left)"] },
        { k: "maxDist", t: "range", l: ["ระยะสูงสุด (0 = ไม่จำกัด)", "Max distance (0 = unlimited)"], min: 0, max: 1000, step: 50, suffix: " m" },
        { k: "captureGuard", t: "check", l: ["กันถ่ายหน้าจอ", "Block screen capture"] },
        { k: "lang", t: "select", l: ["ภาษา", "Language"], opts: [["th", ["ไทย (Thai)", "Thai"]], ["en", ["English (อังกฤษ)", "English"]]] },
        { k: "mobileBypass", t: "check", l: ["Mobile Bypass (โหลดหน้าเกมใหม่เมื่อเปลี่ยน)", "Mobile bypass (reloads game page)"] }
      ] }
    ]
  };

  function labelOf(f) { return Array.isArray(f.l) ? tr(f.l[0], f.l[1]) : f.l; }
  function optLabel(v) { return Array.isArray(v) ? tr(v[0], v[1]) : v; }

  function fieldHtml(f) {
    var v = state[f.k];
    if (f.t === "check") {
      return '<label class="row"><span class="rl">' + esc(labelOf(f)) + '</span><input type="checkbox" data-k="' + f.k + '" data-t="check"' + (v ? " checked" : "") + '></label>';
    }
    if (f.t === "color") {
      var hx = argbToHex(v);
      return '<label class="row"><span class="rl">' + esc(labelOf(f)) + '<span class="rv" data-v="' + f.k + '">' + hx + '</span></span><input type="color" data-k="' + f.k + '" data-t="color" value="' + hx + '"></label>';
    }
    if (f.t === "range") {
      var sc = f.scale || 1;
      var cur = Math.round(Number(v == null ? f.min : v) * sc);
      return '<div class="slider-wrap"><div class="row"><span class="rl">' + esc(labelOf(f)) + '<span class="rv" data-v="' + f.k + '">' + cur + esc(f.suffix || "") + '</span></span>' +
        '<input type="number" class="num" data-k="' + f.k + '" data-t="num" data-scale="' + sc + '" data-suffix="' + esc(f.suffix || "") + '" min="' + (f.min * sc) + '" max="' + (f.max * sc) + '" step="' + ((f.step || 1) * sc) + '" value="' + cur + '"></div>' +
        '<input type="range" data-k="' + f.k + '" data-t="range" data-scale="' + sc + '" data-suffix="' + esc(f.suffix || "") + '" min="' + (f.min * sc) + '" max="' + (f.max * sc) + '" step="' + ((f.step || 1) * sc) + '" value="' + cur + '"></div>';
    }
    if (f.t === "select") {
      var o = f.opts.map(function (p) {
        var val = Array.isArray(p) ? p[0] : p;
        var lab = Array.isArray(p) ? p[1] : p;
        return '<option value="' + esc(val) + '"' + (String(v) === String(val) ? " selected" : "") + '>' + esc(optLabel(lab)) + '</option>';
      }).join("");
      return '<div class="row"><span class="rl">' + esc(labelOf(f)) + '</span><select data-k="' + f.k + '" data-t="select">' + o + '</select></div>';
    }
    if (f.t === "bind") {
      var choices = (state.bindChoices || []).slice();
      var found = choices.some(function (c) { return String(c.v) === String(v); });
      if (!found && v != null) choices.unshift({ v: String(v), l: String(v) });
      var ob = choices.map(function (c) { return '<option value="' + esc(c.v) + '"' + (String(v) === String(c.v) ? " selected" : "") + '>' + esc(c.l) + '</option>'; }).join("");
      return '<div class="row"><span class="rl">' + esc(labelOf(f)) + '</span><select data-k="' + f.k + '" data-t="bind">' + ob + '</select></div>';
    }
    if (f.t === "block") {
      var active = String(v || "").split(",").map(function (s) { return s.trim(); });
      var items = BLOCK_PARTS.map(function (p) {
        return '<label><input type="checkbox" class="blk" data-t="block" data-k="' + f.k + '" data-part="' + p[0] + '"' + (active.indexOf(p[0]) >= 0 ? " checked" : "") + '>' + esc(p[1]) + '</label>';
      }).join("");
      return '<div class="row" style="display:block"><div class="rl">' + esc(labelOf(f)) + '</div><div class="blk">' + items + '</div></div>';
    }
    return "";
  }

  function remoteInfoCard() {
    var urls = (state.remoteUrls || []).map(function (u) { return '<div class="url">' + esc(u) + '</div>'; }).join("");
    return '<div class="card"><div class="title">' + esc(tr("ลิงก์สำหรับมือถือ", "PHONE LINK")) + '</div><div class="urls">' + (urls || '<div class="hint">' + esc(tr("ยังไม่มีลิงก์", "No link yet")) + '</div>') + '</div>' +
      '<div class="hint">' + esc(tr("สแกน QR จากหน้าต่าง Remote settings บน PC หรือเปิดลิงก์นี้ในเบราว์เซอร์มือถือที่ต่อ Wi-Fi เดียวกัน ถ้าเปิดไม่ได้ให้ Allow RuntimeBroker ผ่าน Windows Firewall (Private)", "Scan the QR in the PC Remote settings window or open this link in a phone browser on the same Wi-Fi. If it fails allow RuntimeBroker through Windows Firewall (Private).")) + '</div>' +
      '<button class="act" id="reloadBtn">' + esc(tr("รีเฟรชค่าจาก PC", "Refresh from PC")) + '</button></div>';
  }

  function exitCard() {
    return '<div class="card"><div class="title">' + esc(tr("ปิดโปรแกรมบน PC", "CLOSE PC APP")) + '</div>' +
      '<div class="hint">' + esc(tr("คำสั่งนี้จะปิดโปรแกรมบน PC ทันที (Exit & Close Game จะปิดเบราว์เซอร์เกมด้วย)", "This closes the PC app immediately (Exit & Close Game also closes the game browser).")) + '</div>' +
      '<button class="act danger" data-action="exit">' + esc(tr("ปิดโปรแกรม RuntimeBroker", "Exit RuntimeBroker")) + '</button>' +
      '<button class="act danger" data-action="exit_game">' + esc(tr("ปิดเกม + ปิดโปรแกรม (Exit & Close Game)", "Exit & Close Game")) + '</button></div>';
  }

  function render() {
    if (!state) return;
    $tabs.innerHTML = TABS.map(function (t) {
      return '<button data-tab="' + t[0] + '" class="' + (activeTab === t[0] ? "on" : "") + '">' + esc(optLabel(t[1])) + '</button>';
    }).join("");
    Array.prototype.forEach.call($tabs.querySelectorAll("button"), function (b) {
      b.addEventListener("click", function () { activeTab = b.getAttribute("data-tab"); render(); });
    });
    var secs = SECTIONS[activeTab] || [];
    var html = "";
    secs.forEach(function (s) {
      html += '<div class="card"><div class="title">' + esc(Array.isArray(s.title) ? tr(s.title[0], s.title[1]) : s.title) + '</div>';
      (s.items || []).forEach(function (f) { html += fieldHtml(f); });
      html += '</div>';
    });
    if (activeTab === "remote") html += remoteInfoCard() + exitCard();
    $content.innerHTML = html;
    var rb = document.getElementById("reloadBtn");
    if (rb) rb.addEventListener("click", load);
    Array.prototype.forEach.call($content.querySelectorAll("[data-t]"), function (node) {
      var k = node.getAttribute("data-k");
      var t = node.getAttribute("data-t");
      if (t === "check") {
        node.addEventListener("change", function () { queueSave(k, node.checked); });
      } else if (t === "color") {
        node.addEventListener("input", function () {
          var sp = $content.querySelector('[data-v="' + k + '"]');
          if (sp) sp.textContent = node.value;
          queueSave(k, hexToArgb(node.value));
        });
      } else if (t === "num") {
        node.addEventListener("input", function () {
          if (node.value === "" || node.value === "-") return;
          var sc = Number(node.getAttribute("data-scale") || "1");
          var v = Number(node.value);
          if (!isFinite(v)) return;
          v = Math.max(Number(node.min), Math.min(Number(node.max), v));
          var sp = $content.querySelector('[data-v="' + k + '"]');
          if (sp) sp.textContent = v + (node.getAttribute("data-suffix") || "");
          var rg = $content.querySelector('input[type="range"][data-k="' + k + '"]');
          if (rg) rg.value = v;
          queueSave(k, v / sc);
        });
        node.addEventListener("change", function () {
          var min = Number(node.min), max = Number(node.max);
          var v = Number(node.value);
          if (!isFinite(v) || node.value === "") v = min;
          v = Math.max(min, Math.min(max, v));
          node.value = v;
          var sc = Number(node.getAttribute("data-scale") || "1");
          var sp = $content.querySelector('[data-v="' + k + '"]');
          if (sp) sp.textContent = v + (node.getAttribute("data-suffix") || "");
          var rg = $content.querySelector('input[type="range"][data-k="' + k + '"]');
          if (rg) rg.value = v;
          queueSave(k, v / sc);
        });
      } else if (t === "range") {
        node.addEventListener("input", function () {
          var sc = Number(node.getAttribute("data-scale") || "1");
          var sp = $content.querySelector('[data-v="' + k + '"]');
          if (sp) sp.textContent = node.value + (node.getAttribute("data-suffix") || "");
          var num = $content.querySelector('input[type="number"][data-k="' + k + '"]');
          if (num) num.value = node.value;
          queueSave(k, Number(node.value) / sc);
        });
      } else if (t === "select" || t === "bind") {
        node.addEventListener("change", function () {
          queueSave(k, node.value);
          if (k === "lang") render();
        });
      } else if (t === "block") {
        node.addEventListener("change", function () {
          var parts = [];
          Array.prototype.forEach.call($content.querySelectorAll('.blk[data-k="' + k + '"]:checked'), function (c) { parts.push(c.getAttribute("data-part")); });
          queueSave(k, parts.join(","));
        });
      }
    });
    Array.prototype.forEach.call($content.querySelectorAll("[data-action]"), function (b) {
      b.addEventListener("click", function () {
        var action = b.getAttribute("data-action");
        var msg = action === "exit_game"
          ? tr("ปิดเกม + ปิดโปรแกรมบน PC?", "Close the game and exit the PC app?")
          : tr("ปิดโปรแกรม RuntimeBroker บน PC?", "Exit RuntimeBroker on the PC?");
        if (!confirm(msg)) return;
        setConn(tr("กำลังปิด...", "closing..."), "err");
        fetch("/api/exit?t=" + encodeURIComponent(token()), {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ action: action })
        }).then(function (r) { if (!r.ok) throw new Error("HTTP " + r.status); return r.json(); })
          .then(function () { flash(tr("ส่งคำสั่งปิดแล้ว", "Exit command sent")); })
          .catch(function () { flash(tr("ส่งคำสั่งปิดแล้ว", "Exit command sent")); });
      });
    });
  }

  function queueSave(k, v) {
    if (!state) return;
    state[k] = v;
    pending[k] = v;
    clearTimeout(saveTimer);
    saveTimer = setTimeout(flush, 220);
  }

  function flush() {
    var keys = Object.keys(pending);
    if (!keys.length) return;
    var payload = {};
    keys.forEach(function (k) { payload[k] = pending[k]; });
    pending = {};
    setConn(tr("กำลังบันทึก...", "saving..."), "");
    fetch("/api/settings?t=" + encodeURIComponent(token()), {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    }).then(function (r) {
      if (!r.ok) throw new Error("HTTP " + r.status);
      return r.json();
    }).then(function (s) {
      if (!s || s.error) throw new Error((s && s.error) || "error");
      if (!Object.keys(pending).length) state = s;
      else { state.bindChoices = s.bindChoices; state.remoteUrls = s.remoteUrls; }
      setConn(tr("บันทึกแล้ว", "saved"), "ok");
      flash(tr("บันทึกแล้ว", "Saved"));
    }).catch(function () {
      setConn(tr("ผิดพลาด", "error"), "err");
    });
  }

  function load() {
    setConn(tr("กำลังเชื่อมต่อ...", "connecting..."), "");
    fetch("/api/state?t=" + encodeURIComponent(token())).then(function (r) {
      if (!r.ok) throw new Error("HTTP " + r.status);
      return r.json();
    }).then(function (s) {
      state = s;
      setConn(tr("เชื่อมต่อแล้ว", "connected"), "ok");
      render();
    }).catch(function () {
      setConn(tr("ลิงก์ผิด / ออฟไลน์", "no link / offline"), "err");
    });
  }

  load();
})();
</script>
</body>
</html>
""";
}

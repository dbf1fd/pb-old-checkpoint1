using System.Text.Json;
using PBStealth;

namespace PBAutoFarm;

/// <summary>
/// Auto rank-farm loop ("ปั้มยศ"): uses only the browser's trusted input pipeline
/// (CDP Input.dispatch*) plus reads of the game's own __pb state. No page-side
/// synthetic DOM events, no globals/timers in the page, no game-file edits.
///
/// Room  : clicks the game's own Start / Ready button (trusted mouse click).
/// Match : clicks the click-to-play blocker, switches to the game (wait for bl),
///         walks to the nearest map-bound corner with normal WASD, stays there,
///         taps an unbound key periodically so the away-checker never kicks,
///         and dismisses the final screen via the game's own ok handler.
/// </summary>
public static class AutoFarm
{
    public static bool On;
    public static string StatusText = "";

    const float CornerInset = 0.9f;
    const float ArriveDist = 0.8f;
    const float ReWalkDist = 3.0f;

    static long _nextTick;
    static long _nextClickAt;
    static long _btnSeenAt;
    static long _btnClickAt;
    static bool _kW, _kA, _kS, _kD;
    static bool _tapDown;
    static long _tapUpAt;
    static long _nextIdleAt;
    static bool _hasTarget, _arrived;
    static float _tx, _tz;
    static float _lastX, _lastZ, _minX, _minZ, _maxX, _maxZ;
    static bool _hasBounds;
    static long _lastMovedAt, _walkStartedAt;
    static long _nextFinalAt;
    static bool _anyHeld;

    static readonly Random Rng = new();

    static int Rand(int a, int b) => Rng.Next(a, b + 1);

    public static void ResetState()
    {
        _nextClickAt = 0; _btnSeenAt = 0; _btnClickAt = 0;
        _tapDown = false; _nextIdleAt = 0;
        _hasTarget = false; _arrived = false; _hasBounds = false;
        _nextFinalAt = 0;
    }

    /// <summary>Called from ProbeLoop every frame; throttled to ~10 Hz.</summary>
    public static void Tick(Func<string, string> eval, CdpClient cdp)
    {
        if (cdp == null || !cdp.Connected) return;
        if (!On)
        {
            if (_anyHeld) ReleaseAll(cdp);
            return;
        }
        long now = Environment.TickCount64;
        if (now < _nextTick) return;
        _nextTick = now + Rand(80, 120);

        string json;
        try { json = eval(StateJs); }
        catch (Exception e) { StatusText = "รอหน้าเกม (" + e.Message + ")"; return; }
        if (string.IsNullOrWhiteSpace(json)) { StatusText = "รอหน้าเกม"; return; }

        bool hasBl = false, hasStart = false, hasReady = false;
        double blX = 0, blY = 0, btnX = 0, btnY = 0;
        bool hasPb = false, final = false, live = false, alive = false;
        float px = 0, pz = 0, pyaw = 0;

        try
        {
            using var doc = JsonDocument.Parse(json);
            var r = doc.RootElement;
            if (r.TryGetProperty("e", out _)) { StatusText = "อ่านหน้าเกมไม่ได้"; return; }
            if (r.TryGetProperty("bl", out var bl) && bl.ValueKind == JsonValueKind.Array && bl.GetArrayLength() >= 2)
            { hasBl = true; blX = bl[0].GetDouble(); blY = bl[1].GetDouble(); }
            if (r.TryGetProperty("start", out var st) && st.ValueKind == JsonValueKind.Array && st.GetArrayLength() >= 2)
            { hasStart = true; btnX = st[0].GetDouble(); btnY = st[1].GetDouble(); }
            if (r.TryGetProperty("ready", out var rd) && rd.ValueKind == JsonValueKind.Array && rd.GetArrayLength() >= 2)
            { hasReady = true; btnX = rd[0].GetDouble(); btnY = rd[1].GetDouble(); }
            if (r.TryGetProperty("p", out var p) && p.ValueKind == JsonValueKind.Object)
            {
                hasPb = true;
                final = p.TryGetProperty("final", out var fv) && fv.ValueKind == JsonValueKind.Number && fv.GetInt32() != 0;
                live = p.TryGetProperty("live", out var lv) && lv.ValueKind == JsonValueKind.Number && lv.GetInt32() != 0;
                alive = p.TryGetProperty("alive", out var av) && av.ValueKind == JsonValueKind.Number && av.GetInt32() != 0;
                if (p.TryGetProperty("x", out var xv) && xv.ValueKind == JsonValueKind.Number) px = xv.GetSingle();
                if (p.TryGetProperty("z", out var zv) && zv.ValueKind == JsonValueKind.Number) pz = zv.GetSingle();
                if (p.TryGetProperty("yaw", out var yv) && yv.ValueKind == JsonValueKind.Number) pyaw = yv.GetSingle();
                if (p.TryGetProperty("b", out var bv) && bv.ValueKind == JsonValueKind.Array && bv.GetArrayLength() == 4)
                {
                    _minX = bv[0].GetSingle(); _minZ = bv[1].GetSingle();
                    _maxX = bv[2].GetSingle(); _maxZ = bv[3].GetSingle();
                    _hasBounds = _maxX - _minX > 2f && _maxZ - _minZ > 2f;
                }
                else _hasBounds = false;
            }
        }
        catch (Exception e) { StatusText = "parse: " + e.Message; return; }

        try
        {
            if (hasBl)
            {
                // click-to-play overlay (works even before __pb exists)
                _btnSeenAt = 0; _btnClickAt = 0;
                SetMove(cdp, false, false, false, false);
                StopTap(cdp);
                _hasTarget = false; _arrived = false;
                StatusText = "คลิกเพื่อเริ่มเล่น";
                if (now >= _nextClickAt)
                {
                    _nextClickAt = now + Rand(2200, 3300);
                    try { MouseClick(cdp, blX, blY); } catch { }
                }
                return;
            }

            if (hasPb)
            {
                // match page
                _btnSeenAt = 0; _btnClickAt = 0;

                if (final)
                {
                    SetMove(cdp, false, false, false, false);
                    StopTap(cdp);
                    _hasTarget = false; _arrived = false;
                    StatusText = "จบเกม — ปิดหน้าสรุปผล";
                    if (now >= _nextFinalAt)
                    {
                        _nextFinalAt = now + Rand(1400, 2000);
                        string r = "";
                        try { r = eval(FinalOkJs); } catch { }
                        if (r != "1")
                        {
                            // fallback: Enter also ends the final screen in the game
                            try { KeyEvt(cdp, true, "Enter", "Enter", 13); KeyEvt(cdp, false, "Enter", "Enter", 13); } catch { }
                        }
                    }
                    return;
                }

                if (live && alive)
                {
                    if (!_hasTarget)
                    {
                        ComputeCorner(px, pz);
                        _hasTarget = true; _arrived = false;
                        _lastX = px; _lastZ = pz;
                        _lastMovedAt = now; _walkStartedAt = now;
                        _nextIdleAt = now + Rand(15000, 28000);
                        _tapDown = false;
                        StatusText = "เดินไปมุม";
                    }

                    if (!_arrived)
                    {
                        float dx = _tx - px, dz = _tz - pz;
                        float dist = MathF.Sqrt(dx * dx + dz * dz);
                        float moved = MathF.Sqrt((px - _lastX) * (px - _lastX) + (pz - _lastZ) * (pz - _lastZ));
                        if (moved > 0.05f) { _lastX = px; _lastZ = pz; _lastMovedAt = now; }
                        bool stuck = now - _lastMovedAt > 1100;
                        bool timeout = now - _walkStartedAt > 14000;
                        if (dist <= ArriveDist || stuck || timeout)
                        {
                            SetMove(cdp, false, false, false, false);
                            _arrived = true;
                            _nextIdleAt = now + Rand(16000, 28000);
                            StatusText = "ชิดมุมแล้ว — รอปั้มยศ";
                        }
                        else
                        {
                            // strafe with normal WASD toward the target using the current yaw
                            // (yaw is owned by the user/aim assist; we never touch look here)
                            float yaw = pyaw;
                            float fx = -MathF.Sin(yaw), fz = -MathF.Cos(yaw);
                            float rx = MathF.Cos(yaw), rz = -MathF.Sin(yaw);
                            float inv = 1f / MathF.Max(0.001f, dist);
                            float ux = dx * inv, uz = dz * inv;
                            float pf = ux * fx + uz * fz;
                            float pr = ux * rx + uz * rz;
                            bool kw = pf > 0.25f, ks = pf < -0.25f;
                            bool kd = pr > 0.25f, ka = pr < -0.25f;
                            if (!kw && !ks && !kd && !ka) { kw = pf >= 0; kd = pr >= 0; }
                            SetMove(cdp, kw, ka, ks, kd);
                        }
                    }
                    else
                    {
                        // staying in the corner
                        SetMove(cdp, false, false, false, false);
                        float ddx = px - _tx, ddz = pz - _tz;
                        if (_hasBounds && MathF.Sqrt(ddx * ddx + ddz * ddz) > ReWalkDist)
                        {
                            _hasTarget = false; _arrived = false;
                            return;
                        }
                        if (now >= _nextIdleAt && !_tapDown)
                        {
                            _nextIdleAt = now + Rand(18000, 34000);
                            _tapDown = true;
                            _tapUpAt = now + Rand(45, 95);
                            _anyHeld = true;
                            try { KeyEvt(cdp, true, "KeyO", "o", 79); } catch { }
                        }
                        if (_tapDown && now >= _tapUpAt)
                        {
                            _tapDown = false;
                            _anyHeld = _kW || _kA || _kS || _kD;
                            try { KeyEvt(cdp, false, "KeyO", "o", 79); } catch { }
                        }
                    }
                    return;
                }

                // match page but dead / not live yet
                SetMove(cdp, false, false, false, false);
                StopTap(cdp);
                if (!alive) { _hasTarget = false; _arrived = false; }
                StatusText = !alive ? "ตาย — รอเกิดใหม่" : "รอเริ่มรอบ";
                return;
            }

            // room / lobby page (no __pb)
            SetMove(cdp, false, false, false, false);
            StopTap(cdp);
            _hasTarget = false; _arrived = false;

            if (hasStart || hasReady)
            {
                StatusText = hasStart ? "กดเริ่มการแข่งขัน" : "กดพร้อม";
                if (_btnSeenAt == 0)
                {
                    _btnSeenAt = now;
                    _btnClickAt = now + Rand(900, 2200);
                }
                if (now >= _btnClickAt && now >= _nextClickAt)
                {
                    _nextClickAt = now + Rand(3500, 5200);
                    _btnClickAt = now + Rand(3500, 5200);
                    try { MouseClick(cdp, btnX, btnY); } catch { }
                }
                return;
            }

            _btnSeenAt = 0; _btnClickAt = 0;
            StatusText = "รอหน้าเกม/ห้อง";
        }
        catch (Exception e)
        {
            StatusText = "auto: " + e.Message;
            try { ReleaseAll(cdp); } catch { }
        }
    }

    static void ComputeCorner(float px, float pz)
    {
        if (_hasBounds)
        {
            float mx = (_minX + _maxX) * 0.5f, mz = (_minZ + _maxZ) * 0.5f;
            _tx = px < mx ? _minX + CornerInset : _maxX - CornerInset;
            _tz = pz < mz ? _minZ + CornerInset : _maxZ - CornerInset;
        }
        else
        {
            // no bounds: just back up a few metres (S key path; treated as target behind)
            _tx = px; _tz = pz; // dist 0 -> immediate arrive; movement won't happen
        }
    }

    static void SetMove(CdpClient cdp, bool w, bool a, bool s, bool d)
    {
        if (_kW == w && _kA == a && _kS == s && _kD == d) return;
        try
        {
            if (_kW != w) KeyEvt(cdp, w, "KeyW", "w", 87);
            if (_kA != a) KeyEvt(cdp, a, "KeyA", "a", 65);
            if (_kS != s) KeyEvt(cdp, s, "KeyS", "s", 83);
            if (_kD != d) KeyEvt(cdp, d, "KeyD", "d", 68);
        }
        catch { }
        _kW = w; _kA = a; _kS = s; _kD = d;
        _anyHeld = w || a || s || d || _tapDown;
    }

    static void StopTap(CdpClient cdp)
    {
        if (!_tapDown) return;
        _tapDown = false;
        _anyHeld = _kW || _kA || _kS || _kD;
        try { KeyEvt(cdp, false, "KeyO", "o", 79); } catch { }
    }

    static void ReleaseAll(CdpClient cdp)
    {
        try { SetMove(cdp, false, false, false, false); } catch { }
        try { StopTap(cdp); } catch { }
        _kW = _kA = _kS = _kD = false;
        _tapDown = false;
        _anyHeld = false;
    }

    static void KeyEvt(CdpClient cdp, bool down, string code, string key, int vk)
    {
        cdp.CommandAsync("Input.dispatchKeyEvent", new
        {
            type = down ? "rawKeyDown" : "keyUp",
            code,
            key,
            windowsVirtualKeyCode = vk,
            nativeVirtualKeyCode = vk
        }, 1000).GetAwaiter().GetResult();
    }

    static void MouseClick(CdpClient cdp, double x, double y)
    {
        Mouse(cdp, "mouseMoved", x, y, "none", 0, 0);
        Mouse(cdp, "mousePressed", x, y, "left", 1, 1);
        Mouse(cdp, "mouseReleased", x, y, "left", 0, 1);
    }

    static void Mouse(CdpClient cdp, string type, double x, double y, string button, int buttons, int clickCount)
    {
        cdp.CommandAsync("Input.dispatchMouseEvent", new { type, x, y, button, buttons, clickCount }, 1000)
           .GetAwaiter().GetResult();
    }

    const string StateJs = """
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) {}
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e) {}
      return null;
    }
    const host = findPb(window, 0);
    const d = host && host.document ? host.document : document;
    const out = {};
    function vis(el) {
      try {
        const r = el.getBoundingClientRect();
        if (r.width < 4 || r.height < 4) return false;
        const s = (host || window).getComputedStyle(el);
        return s.display !== "none" && s.visibility !== "hidden" && s.opacity !== "0";
      } catch (e) { return false; }
    }
    function rootOffset(w) {
      let ox = 0, oy = 0;
      try {
        let f = w.frameElement;
        while (f) {
          const r = f.getBoundingClientRect();
          ox += r.left; oy += r.top;
          const pw = f.ownerDocument && f.ownerDocument.defaultView;
          if (!pw || pw === pw.top) break;
          f = pw.frameElement;
        }
      } catch (e) {}
      return [ox, oy];
    }
    const fo = rootOffset(host || window);
    function center(el) {
      const r = el.getBoundingClientRect();
      return [Math.round(fo[0] + r.left + r.width / 2), Math.round(fo[1] + r.top + r.height / 2)];
    }
    try {
      const bl = d.getElementById ? d.getElementById("blocker") : null;
      if (bl && bl.dataset && bl.dataset.battleActive === "true" &&
          !bl.classList.contains("hidden") && vis(bl)) out.bl = center(bl);
    } catch (e) {}
    if (!out.bl) {
      try {
        const btns = [...d.querySelectorAll("button")].filter(vis);
        for (const b of btns) {
          const t = (b.textContent || "").trim().toLowerCase();
          if (!t || t.length > 40) continue;
          if (/^(iniciar partida|start match|เริ่มการแข่งขัน|เริ่มเกม|เริ่ม)$/.test(t)) { out.start = center(b); break; }
          if (/^(pronto|ready|พร้อม)$/.test(t) && !out.start) out.ready = center(b);
        }
      } catch (e) {}
    }
    const pb = host && host.__pb;
    if (pb) {
      const o = out.p = {};
      try { o.final = pb.finalOn ? 1 : 0; } catch (e) {}
      try { o.live = pb.match && (pb.match.live || pb.match.phase === "live") ? 1 : 0; } catch (e) {}
      try { o.alive = pb.me && pb.me.alive ? 1 : 0; } catch (e) {}
      try {
        const cam = pb.camera || (pb.player && pb.player.camera);
        if (cam && cam.matrixWorld && cam.matrixWorld.elements) {
          o.x = cam.matrixWorld.elements[12]; o.z = cam.matrixWorld.elements[14];
        }
      } catch (e) {}
      try { o.yaw = (pb.player && typeof pb.player.yaw === "number") ? pb.player.yaw : 0; } catch (e) {}
      try {
        const b = pb.bounds;
        if (b && b.min && b.max) o.b = [b.min.x, b.min.z, b.max.x, b.max.z];
      } catch (e) {}
    }
    return JSON.stringify(out);
  } catch (e) { return JSON.stringify({ e: String((e && e.message) || e) }); }
})()
""";

    const string FinalOkJs = """
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) {}
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e) {}
      return null;
    }
    const h = findPb(window, 0), pb = h && h.__pb;
    if (!pb) return "0";
    const hand = pb.hud && pb.hud.finalHandlers;
    if (hand && typeof hand.ok === "function") { hand.ok(); return "1"; }
    return "0";
  } catch (e) { return "0"; }
})()
""";
}

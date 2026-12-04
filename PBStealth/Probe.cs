using System.Globalization;
using System.Text.Json;
using PBStealth.Api;

namespace PBStealth;

/// <summary>
/// Read-only in-page probe. Finds the window that owns window.__pb (top page or
/// the match iframe), reads camera + actors, and projects world -> viewport.
/// Returns a compact JSON string. No writes, no hooks, no domains enabled.
/// </summary>
public static class Probe
{
    public const string Js = """
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) {}
      try {
        for (let i = 0; i < w.frames.length; i++) {
          if (w.frames[i] === w) continue;
          const r = findPb(w.frames[i], d + 1);
          if (r) return r;
        }
      } catch (e) {}
      return null;
    }
    const host = findPb(window, 0);
    if (!host) return '{"ok":false,"why":"no-pb"}';
    const pb = host.__pb;
    if (!pb) return '{"ok":false,"why":"no-pb"}';
    const me = pb.me || null;
    const cam = pb.camera || (pb.player && pb.player.camera) || null;
    const w = host.innerWidth || 0, h = host.innerHeight || 0;
    const vmi = cam && cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
    const pm = cam && cam.projectionMatrix && cam.projectionMatrix.elements;
    function mul(m, v) {
      return [
        m[0]*v[0] + m[4]*v[1] + m[8]*v[2]  + m[12]*v[3],
        m[1]*v[0] + m[5]*v[1] + m[9]*v[2]  + m[13]*v[3],
        m[2]*v[0] + m[6]*v[1] + m[10]*v[2] + m[14]*v[3],
        m[3]*v[0] + m[7]*v[1] + m[11]*v[2] + m[15]*v[3]
      ];
    }
    function proj(x, y, z) {
      if (!vmi || !pm) return null;
      let v = mul(vmi, [x, y, z, 1]);
      v = mul(pm, v);
      if (!(v[3] > 0.0001)) return { x: 0, y: 0, vis: false };
      const nx = v[0] / v[3], ny = v[1] / v[3];
      return {
        x: (nx * 0.5 + 0.5) * w,
        y: (-ny * 0.5 + 0.5) * h,
        vis: nx >= -1.25 && nx <= 1.25 && ny >= -1.25 && ny <= 1.25
      };
    }
    function posOf(a) {
      /* the game's own nametags project visualRoot.position (local) — mirror it */
      const r = a.visualRoot || (a.visual && a.visual.root);
      if (r && r.position) return [r.position.x, r.position.y, r.position.z];
      const p = a.pos || a.target || a.curFeet || a.visualFeet || a.position || (a.root && a.root.position);
      if (!p) return null;
      if (Array.isArray(p)) return [p[0], p[1], p[2]];
      return [p.x, p.y, p.z];
    }
    let list = [];
    try { if (pb.actors) list = pb.actors() || []; } catch (e) {}
    if (!list || !list.length) {
      try { list = [...(pb.remotes ? pb.remotes.values() : []), ...(pb.bots || [])]; } catch (e) {}
    }
    let mx = 0, mz = 0;
    const ce = (cam && cam.matrixWorld) ? cam.matrixWorld.elements : null;
    if (ce) { mx = ce[12]; mz = ce[14]; }
    const cy0 = ce ? ce[13] : 0;
    const out = [];
    for (let i = 0; i < list.length && i < 128; i++) {
      const a = list[i];
      if (!a) continue;
      const p = posOf(a);
      if (!p) continue;
      const f = proj(p[0], p[1], p[2]);
      const hp = proj(p[0], p[1] + 1.8, p[2]);
      const dx = p[0] - mx, dy = p[1] + 1.0 - cy0, dz = p[2] - mz;
      out.push({
        n: String(a.name || a.nick || a.id || ""),
        t: (a.team == null ? null : a.team),
        hp: (a.hp == null ? null : a.hp),
        mx: (a.maxHp == null ? null : a.maxHp),
        al: (a.alive == null ? null : a.alive),
        x: p[0], y: p[1], z: p[2],
        fx: f ? f.x : null, fy: f ? f.y : null,
        hx: hp ? hp.x : null, hy: hp ? hp.y : null,
        vis: !!(f && hp && f.vis && hp.vis),
        d: Math.sqrt(dx * dx + dy * dy + dz * dz)
      });
    }
    function originOf(win) {
      let x = win.screenX + (win.outerWidth - win.innerWidth) / 2;
      let y = win.screenY + (win.outerHeight - win.innerHeight);
      try {
        if (win.frameElement) {
          const pe = win.frameElement.getBoundingClientRect();
          const po = originOf(win.parent);
          x = po.x + pe.left;
          y = po.y + pe.top;
        }
      } catch (e) {}
      return { x: x, y: y };
    }
    const o = originOf(host);
    const dpr = host.devicePixelRatio || 1;
    return JSON.stringify({
      ok: true, w: w, h: h, dpr: dpr, ox: o.x, oy: o.y,
      me: me ? {
        hp: (me.hp == null ? null : me.hp),
        mx: (me.maxHp == null ? null : me.maxHp),
        t: (me.team == null ? null : me.team),
        al: (me.alive == null ? null : me.alive),
        p: (me.position ? [me.position.x, me.position.y, me.position.z] : null)
      } : null,
      ps: out
    });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
""";

    /// <summary>
    /// Angular aim applied through the game's own player.addLook (same path the
    /// old in-page aimbot used). Works without pointer lock and without touching
    /// Input events. fovPx is converted to an angular cone from the camera fov.
    /// </summary>
    public static string AimJs(float fovPx, float smooth)
    {
        string f = fovPx.ToString("0.###", CultureInfo.InvariantCulture);
        string s = smooth.ToString("0.###", CultureInfo.InvariantCulture);
        return $$"""
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) {}
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e) {}
      return null;
    }
    const h = findPb(window, 0);
    if (!h) return 'no-pb';
    const pb = h.__pb;
    if (!pb || !pb.player || typeof pb.player.addLook !== 'function') return 'no-addLook';
    if (!pb.me || pb.me.alive === false) return 'dead';
    const cam = pb.camera || pb.player.camera;
    if (!cam || !cam.matrixWorld) return 'no-cam';
    const e = cam.matrixWorld.elements;
    const cx = e[12], cy = e[13], cz = e[14];
    const vfov = (cam.fov || 70) * Math.PI / 180;
    const halfH = (h.innerHeight || 1) / 2;
    const maxAng = Math.atan(({{f}} / halfH) * Math.tan(vfov / 2));
    const me = pb.me;
    let list = [];
    try { list = (pb.actors && pb.actors()) || []; } catch (e2) {}
    if (!list.length) { try { list = [...(pb.remotes ? pb.remotes.values() : []), ...(pb.bots || [])]; } catch (e2) {} }
    let best = null;
    for (const a of list) {
      if (!a || a === me || a.alive === false) continue;
      if (a.team != null && me.team != null && a.team === me.team) continue;
      const r = a.visualRoot || (a.visual && a.visual.root);
      const p = (r && r.position) ? r.position : (a.position || a.pos || a.curFeet);
      if (!p) continue;
      const tx = p.x, ty = p.y + 1.8, tz = p.z;
      const dx = tx - cx, dy = ty - cy, dz = tz - cz;
      const horiz = Math.hypot(dx, dz);
      if (horiz < 0.2) continue;
      const tyaw = Math.atan2(-dx, -dz);
      const tpitch = Math.atan2(dy, horiz);
      let dyaw = tyaw - (pb.player.yaw || 0);
      while (dyaw > Math.PI) dyaw -= 2 * Math.PI;
      while (dyaw < -Math.PI) dyaw += 2 * Math.PI;
      const dpitch = tpitch - (pb.player.pitch || 0);
      const ang = Math.hypot(dyaw, dpitch);
      if (ang > maxAng) continue;
      if (!best || ang < best.ang) best = { ang: ang, dp: dpitch, dy: dyaw };
    }
    if (!best) return 'no-target';
    const rate = 1 - Math.exp(-0.016 * {{s}} * 5);
    pb.player.addLook(best.dp * rate, best.dy * rate);
    if (typeof pb.player.updateCamera === 'function') pb.player.updateCamera();
    if (cam.updateMatrixWorld) cam.updateMatrixWorld(true);
    return 'ok';
  } catch (e) {
    return 'err:' + String((e && e.message) || e);
  }
})()
""";
    }

    public static Snapshot Parse(string json)
    {
        var s = new Snapshot();
        if (string.IsNullOrEmpty(json)) { s.Why = "empty"; return s; }
        try
        {
            using var doc = JsonDocument.Parse(json);
            var r = doc.RootElement;
            s.Ok = r.TryGetProperty("ok", out var ok) && ok.ValueKind == JsonValueKind.True;
            if (!s.Ok)
            {
                s.Why = r.TryGetProperty("why", out var why) && why.ValueKind == JsonValueKind.String ? why.GetString() : "?";
                return s;
            }
            s.W = I(r, "w");
            s.H = I(r, "h");
            s.Dpr = F(r, "dpr", 1f);
            s.Ox = F(r, "ox", 0f);
            s.Oy = F(r, "oy", 0f);
            s.ScaleX = s.Dpr;
            s.ScaleY = s.Dpr;
            if (r.TryGetProperty("me", out var me) && me.ValueKind == JsonValueKind.Object)
            {
                s.Me = new Me
                {
                    Hp = IN(me, "hp"),
                    MaxHp = IN(me, "mx"),
                    Team = IN(me, "t"),
                    Alive = BN(me, "al"),
                };
                if (me.TryGetProperty("p", out var p) && p.ValueKind == JsonValueKind.Array && p.GetArrayLength() == 3)
                    s.Me.Pos = new[] { p[0].GetSingle(), p[1].GetSingle(), p[2].GetSingle() };
            }
            if (r.TryGetProperty("ps", out var ps) && ps.ValueKind == JsonValueKind.Array)
            {
                foreach (var a in ps.EnumerateArray())
                {
                    s.Actors.Add(new Actor
                    {
                        Name = a.TryGetProperty("n", out var n) && n.ValueKind == JsonValueKind.String ? n.GetString() : "",
                        Team = IN(a, "t"), Hp = IN(a, "hp"), MaxHp = IN(a, "mx"), Alive = BN(a, "al"),
                        X = F(a, "x"), Y = F(a, "y"), Z = F(a, "z"),
                        Fx = FN(a, "fx"), Fy = FN(a, "fy"), Hx = FN(a, "hx"), Hy = FN(a, "hy"),
                        Visible = a.TryGetProperty("vis", out var v) && v.ValueKind == JsonValueKind.True,
                        Dist = F(a, "d")
                    });
                }
            }
        }
        catch (Exception e)
        {
            s.Ok = false;
            s.Why = "parse: " + e.Message;
        }
        return s;
    }

    static int I(JsonElement e, string n) => e.TryGetProperty(n, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt32() : 0;
    static int? IN(JsonElement e, string n) => e.TryGetProperty(n, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt32() : null;
    static float F(JsonElement e, string n, float d = 0f) => e.TryGetProperty(n, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetSingle() : d;
    static float? FN(JsonElement e, string n) => e.TryGetProperty(n, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetSingle() : null;
    static bool? BN(JsonElement e, string n) => e.TryGetProperty(n, out var v) && (v.ValueKind == JsonValueKind.True || v.ValueKind == JsonValueKind.False) ? v.GetBoolean() : null;
}

namespace PBStealth;

/// <summary>
/// Ban-safe frame reader: a single self-contained IIFE, exactly like the legacy
/// Probe. No globals, no symbols, no console hooks, no rAF loop — the expression
/// only reads the game state the guard already exposes and returns JSON.
/// </summary>
internal static class StealthProbe
{
    public const string Js = """
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) { }
      try {
        const fr = w.frames;
        for (let i = 0; i < fr.length; i++) {
          if (fr[i] === w) continue;
          const r = findPb(fr[i], d + 1);
          if (r) return r;
        }
      } catch (e) { }
      return null;
    }
    const host = findPb(window, 0);
    if (!host) return '{"ok":false,"why":"no-pb"}';
    const pb = host.__pb;
    if (!pb) return '{"ok":false,"why":"no-pb"}';

    function mul(m, v) {
      return [
        m[0]*v[0] + m[4]*v[1] + m[8]*v[2]  + m[12]*v[3],
        m[1]*v[0] + m[5]*v[1] + m[9]*v[2]  + m[13]*v[3],
        m[2]*v[0] + m[6]*v[1] + m[10]*v[2] + m[14]*v[3],
        m[3]*v[0] + m[7]*v[1] + m[11]*v[2] + m[15]*v[3]
      ];
    }
    const w = host.innerWidth || 0, h = host.innerHeight || 0;
    const cam = pb.camera || (pb.player && pb.player.camera) || null;
    const vmi = cam && cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
    const pm = cam && cam.projectionMatrix && cam.projectionMatrix.elements;
    const ce = cam && cam.matrixWorld && cam.matrixWorld.elements;
    const cx = ce ? ce[12] : 0, cy = ce ? ce[13] : 0, cz = ce ? ce[14] : 0;

    function proj(x, y, z) {
      if (!vmi || !pm) return null;
      let v = mul(vmi, [x, y, z, 1]);
      v = mul(pm, v);
      if (!(v[3] > 0.0001)) return null;
      return {
        x: ((v[0]/v[3]) * 0.5 + 0.5) * w,
        y: (-(v[1]/v[3]) * 0.5 + 0.5) * h
      };
    }
    function feetOf(a) {
      const r = a.visualRoot || (a.visual && a.visual.root);
      if (r) {
        try {
          r.updateWorldMatrix(true, false);
          const e = r.matrixWorld && r.matrixWorld.elements;
          if (e && isFinite(e[12])) return [e[12], e[13], e[14]];
        } catch (e) { }
      }
      const p = a.pos || a.position || a.curFeet || a.visualFeet;
      if (!p) return null;
      return Array.isArray(p) ? [p[0], p[1], p[2]] : [p.x, p.y, p.z];
    }
    function headOf(a, feet) {
      const r = a.visualRoot || (a.visual && a.visual.root);
      let b = null;
      if (r) {
        try {
          if (r.getObjectByName) b = r.getObjectByName("Bip01_Head") || r.getObjectByName("Head");
          if (!b && r.traverse) r.traverse(n => {
            if (!b && n.isBone === true && /head|skull/i.test(n.name || "")) b = n;
          });
        } catch (e) { }
      }
      if (b) {
        try { b.updateWorldMatrix(true, false); } catch (e) { }
        const e = b.matrixWorld && b.matrixWorld.elements;
        if (e && isFinite(e[12])) return [e[12], e[13], e[14]];
      }
      let crouch = false;
      try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === "function" ? a.isCrouching() : false)); } catch (e) { }
      return [feet[0], feet[1] + 1.63 * (crouch ? 0.66 : 1), feet[2]];
    }

    const me = pb.me || null;
    let list = [];
    try { list = (pb.actors && pb.actors()) || []; } catch (e) { }
    if (!list.length) { try { list = [...(pb.remotes ? pb.remotes.values() : []), ...(pb.bots || [])]; } catch (e) { } }

    const players = [];
    for (const a of list) {
      if (!a || a === me) continue;
      const feet = feetOf(a);
      if (!feet) continue;
      const head = headOf(a, feet);
      const pf = proj(feet[0], feet[1], feet[2]);
      const ph = proj(head[0], head[1], head[2]);
      const dx = head[0] - cx, dy = head[1] - cy, dz = head[2] - cz;
      let crouch = false;
      try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === "function" ? a.isCrouching() : false)); } catch (e) { }
      players.push({
        n: String(a.name || a.nick || a.id || ""),
        t: a.team == null ? null : a.team,
        hp: a.hp == null ? null : a.hp,
        mx: a.maxHp == null ? null : a.maxHp,
        al: a.alive !== false,
        fx: pf ? pf.x : null, fy: pf ? pf.y : null,
        hx: ph ? ph.x : null, hy: ph ? ph.y : null,
        d: Math.hypot(dx, dy, dz),
        en: !(a.team != null && me && me.team != null && a.team === me.team)
      });
    }

    return JSON.stringify({
      ok: true, why: "", ts: Date.now(),
      w: w, h: h, dpr: host.devicePixelRatio || 1, cf: (cam && cam.fov) || 0,
      me: me ? {
        hp: me.hp == null ? null : me.hp,
        team: me.team == null ? null : me.team,
        alive: me.alive !== false
      } : null,
      players: players
    });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
""";
}

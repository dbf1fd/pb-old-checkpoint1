#if !LEGACY_DEFAULT
namespace PBStealth;

/// <summary>
/// The single in-page payload. It installs one rAF loop and publishes the whole
/// frame through Symbol.for("sffx.state" / "sffx.frame" / "pb.pmap.stream"),
/// mirroring it as console.debug("sffx.frame", json) for Runtime.consoleAPICalled.
/// Nothing is ever placed on window.
/// Compiled out of LEGACY_DEFAULT customer builds: the slotCore guard's toolTraces
/// regex flags sffx.* / pb.pmap.* symbols as automation.
/// </summary>
internal static class ReaderPayload
{
    public const string Js = """
(() => {
  const S = Symbol.for("sffx.state");
  const F = Symbol.for("sffx.frame");
  const P = Symbol.for("pb.pmap.stream");
  const old = globalThis[S];
  if (old && old.ver >= 1) { globalThis[F] = old; return "already"; }

  const ST = {
    ver: 1, ok: false, why: "", ts: 0,
    w: 0, h: 0, dpr: 1,
    aimOn: true, fov: 220, visOnly: false,
    me: null,
    players: [],
    aim: { has: false, id: "", dx: 0, dy: 0, ex: 0, ey: 0 },
  };
  globalThis[S] = ST;
  globalThis[F] = ST;
  globalThis[P] = "";

  const dbg = (typeof console.debug === "function" ? console.debug : console.log).bind(console);
  const DEG = Math.PI / 180;

  function findPb(w, d) {
    if (!w || d > 3) return null;
    try { const mf = w.__pbMatchFrame; if (mf && typeof mf.win === "function") { const fw = mf.win(); if (fw && fw.__pb) return fw; } } catch (eMf) { }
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

  function mul(m, v) {
    return [
      m[0] * v[0] + m[4] * v[1] + m[8] * v[2] + m[12] * v[3],
      m[1] * v[0] + m[5] * v[1] + m[9] * v[2] + m[13] * v[3],
      m[2] * v[0] + m[6] * v[1] + m[10] * v[2] + m[14] * v[3],
      m[3] * v[0] + m[7] * v[1] + m[11] * v[2] + m[15] * v[3],
    ];
  }

  function projector(cam, w, h) {
    const vmi = cam && cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
    const pm = cam && cam.projectionMatrix && cam.projectionMatrix.elements;
    if (!vmi || !pm) return null;
    return (x, y, z) => {
      let v = mul(vmi, [x, y, z, 1]);
      v = mul(pm, v);
      if (!(v[3] > 0.0001)) return null;
      return {
        x: ((v[0] / v[3]) * 0.5 + 0.5) * w,
        y: (-(v[1] / v[3]) * 0.5 + 0.5) * h,
        z: v[3],
      };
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

  function actorList(pb) {
    let list = [];
    try { list = (pb.actors && pb.actors()) || []; } catch (e) { }
    if (!list.length) { try { list = [...(pb.remotes ? pb.remotes.values() : []), ...(pb.bots || [])]; } catch (e) { } }
    return list;
  }

  function build() {
    const host = findPb(window, 0);
    if (!host) { ST.ok = false; ST.why = "no-pb"; return; }
    const pb = host.__pb;
    if (!pb) { ST.ok = false; ST.why = "no-pb"; return; }

    const w = host.innerWidth || 0, h = host.innerHeight || 0;
    const cam = pb.camera || (pb.player && pb.player.camera) || null;
    const project = projector(cam, w, h);
    const me = pb.me || null;
    let eye = null;
    try { eye = (me && typeof me.eyePosition === "function") ? me.eyePosition({ x: 0, y: 0, z: 0 }) : null; } catch (e) { eye = null; }
    const ex0 = eye == null ? null : (Array.isArray(eye) ? eye[0] : eye.x);
    const ey0 = eye == null ? null : (Array.isArray(eye) ? eye[1] : eye.y);
    const ez0 = eye == null ? null : (Array.isArray(eye) ? eye[2] : eye.z);
    const yaw = (pb.player && pb.player.yaw) || 0;
    const pitch = (pb.player && pb.player.pitch) || 0;
    const vfov = ((cam && cam.fov) || 70) * DEG;
    const tanV = Math.tan(vfov / 2);
    const focalY = (h / 2) / Math.max(1e-6, tanV);
    const focalX = focalY;

    ST.ok = true; ST.why = "";
    ST.w = w; ST.h = h; ST.dpr = host.devicePixelRatio || 1;
    ST.ts = Date.now();
    ST.me = me ? {
      hp: me.hp == null ? null : me.hp,
      team: me.team == null ? null : me.team,
      alive: me.alive !== false,
      x: ex0, y: ey0, z: ez0,
      yaw: yaw, pitch: pitch,
    } : null;

    const players = [];
    const fovCss = ST.fov / (ST.dpr || 1);
    const maxV = Math.atan((fovCss / Math.max(1, h / 2)) * tanV);
    const maxH = Math.atan((fovCss / Math.max(1, w / 2)) * tanV * (w / Math.max(1, h)));
    let best = null;

    const camE = cam && cam.matrixWorld && cam.matrixWorld.elements;
    const cx = camE ? camE[12] : 0, cy = camE ? camE[13] : 0, cz = camE ? camE[14] : 0;

    for (const a of actorList(pb)) {
      if (!a || a === me) continue;
      const feet = feetOf(a);
      if (!feet) continue;
      const head = headOf(a, feet);
      const pf = project ? project(feet[0], feet[1], feet[2]) : null;
      const ph = project ? project(head[0], head[1], head[2]) : null;
      const dx = head[0] - cx, dy = head[1] - cy, dz = head[2] - cz;
      const horiz = Math.hypot(dx, dz);
      const enemy = !(a.team != null && me && me.team != null && a.team === me.team);

      players.push({
        n: String(a.name || a.nick || a.id || ""),
        t: a.team == null ? null : a.team,
        hp: a.hp == null ? null : a.hp,
        mx: a.maxHp == null ? null : a.maxHp,
        al: a.alive !== false,
        fx: pf ? pf.x : null, fy: pf ? pf.y : null,
        hx: ph ? ph.x : null, hy: ph ? ph.y : null,
        wx: head[0], wy: head[1], wz: head[2],
        d: Math.hypot(dx, dy, dz),
        en: enemy,
      });

      if (!enemy || a.alive === false || horiz < 0.2) continue;
      const tyaw = Math.atan2(-dx, -dz);
      const tpitch = Math.atan2(dy, horiz);
      let dyaw = tyaw - yaw;
      while (dyaw > Math.PI) dyaw -= 2 * Math.PI;
      while (dyaw < -Math.PI) dyaw += 2 * Math.PI;
      const dpitch = tpitch - pitch;
      const norm = (dyaw / maxH) * (dyaw / maxH) + (dpitch / maxV) * (dpitch / maxV);
      if (norm > 1) continue;
      if (!best || norm < best.norm) {
        best = {
          norm: norm, dyaw: dyaw, dpitch: dpitch,
          id: String(a.name || a.nick || a.id || ""),
          ex: ph ? ph.x : null, ey: ph ? ph.y : null,
        };
      }
    }
    ST.players = players;

    if (ST.aimOn && best && ST.me && ST.me.alive) {
      ST.aim = {
        has: true, id: best.id,
        dx: best.dyaw * focalX,
        dy: -best.dpitch * focalY,
        ex: best.ex, ey: best.ey,
      };
    } else {
      ST.aim = { has: false, id: "", dx: 0, dy: 0, ex: 0, ey: 0 };
    }
  }

  let last = 0;
  function tick() {
    try {
      const now = performance.now();
      if (now - last >= 12) {
        last = now;
        build();
        const json = JSON.stringify(ST);
        globalThis[P] = json;
        dbg("sffx.frame", json);
      }
    } catch (e) {
      ST.ok = false;
      ST.why = String((e && e.message) || e);
    }
    requestAnimationFrame(tick);
  }
  requestAnimationFrame(tick);
  return "installed";
})()
""";
}

#endif

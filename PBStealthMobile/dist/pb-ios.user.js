// ==UserScript==
// @name         YORUR5R5 Mobile
// @namespace    https://shootingpoint.xyz/
// @version      2.2
// @description  ESP + aim assist for shootingpoint.xyz (iOS Safari / Userscripts)
// @match        *://shootingpoint.xyz/*
// @run-at       document-start
// @grant        none
// ==/UserScript==
/* Generated from PBStealth/Probe.cs (PC v0.8.26) — do not edit by hand.
   Exposes the exact PC Probe/AimJs/TriggerJs/ItemBoostJs/AssistJs payloads in
   the page closure under PC_ENGINE; no globals are added to window. */
const PC_ENGINE = (() => {
  function num(x, d) { const v = Number(x); return isFinite(v) ? v : d; }
  function clamp(x, a, b) { return Math.max(a, Math.min(b, x)); }
  function probe() { return (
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
    /* project into the actual game canvas rect (viewport CSS coordinates).
       Without this the ESP stays anchored to the viewport and drifts off the
       character when the page/visual viewport scrolls or the canvas is offset. */
    let rx = 0, ry = 0, rw = w, rh = h;
    try {
      const doc = host.document;
      const list = doc ? doc.querySelectorAll('canvas') : [];
      let best = null, bestArea = 0;
      for (const cv of list) {
        const rc = cv.getBoundingClientRect();
        const area = rc.width * rc.height;
        if (area > bestArea) { bestArea = area; best = cv; }
      }
      if (best) {
        const rc = best.getBoundingClientRect();
        if (rc.width > 16 && rc.height > 16 && bestArea > w * h * 0.05) {
          rx = rc.left; ry = rc.top; rw = rc.width; rh = rc.height;
        }
      }
    } catch (e0) {}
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
        x: rx + (nx * 0.5 + 0.5) * rw,
        y: ry + (-ny * 0.5 + 0.5) * rh,
        vis: nx >= -1.25 && nx <= 1.25 && ny >= -1.25 && ny <= 1.25
      };
    }
    function posOf(a) {
      /* world feet: the game's nametags use visualRoot world matrix, not .position */
      const r = a.visualRoot || (a.visual && a.visual.root);
      if (r) {
        try {
          /* matrixWorld is refreshed by the renderer every frame; skip the
             recursive updateWorldMatrix climb unless it is marked dirty. */
          let re = (!r.matrixWorldNeedsUpdate && r.matrixWorld) ? r.matrixWorld.elements : null;
          if (!re || !isFinite(re[12]) || !isFinite(re[13]) || !isFinite(re[14])) {
            r.updateWorldMatrix(true, false);
            re = r.matrixWorld && r.matrixWorld.elements;
          }
          if (re && isFinite(re[12]) && isFinite(re[13]) && isFinite(re[14]))
            return [re[12], re[13], re[14]];
        } catch (e) {}
      }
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
      let crouch = false;
      try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === 'function' ? a.isCrouching() : false)); } catch (e) {}
      const hp = proj(p[0], p[1] + 1.63 * (crouch ? 0.66 : 1), p[2]);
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
      ok: true, w: w, h: h, dpr: dpr, cf: (cam && cam.fov) || 0, ox: o.x, oy: o.y,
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
  ); }
  function aim(o) {
    o = o || {};
    const F = num(o.fovPx, 220), S = num(o.smooth, 8), D = Math.max(0.05, num(o.dpr, 1));
    const DT = clamp(num(o.dtMs, 16), 1, 100), V = !!o.visibleOnly;
    const P = JSON.stringify(o.prefer || ""), BQ = JSON.stringify(o.bone || "head");
    const BLK = JSON.stringify(o.block || ""), FM = JSON.stringify(o.fovMode === "deg" ? "deg" : "px");
    const BF = Math.max(0, num(o.baseFov, 0));
    const PMMS = clamp(num(o.predictMs, 0), 0, 250), TRK = clamp(num(o.track, 1), 0, 1.5);
    const HJ = (o.history && typeof o.history === "object") ? o.history : {};
    const DR = !!o.dryRun;
    return (
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) {}
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e) {}
      return null;
    }
    const h = findPb(window, 0);
    if (!h) return '{"ok":false,"why":"no-pb"}';
    const pb = h.__pb;
    if (!pb || !pb.player || typeof pb.player.addLook !== 'function') return '{"ok":false,"why":"no-addLook"}';
    if (!pb.me || pb.me.alive === false) return '{"ok":false,"why":"dead"}';
    const cam = pb.camera || pb.player.camera;
    if (!cam || !cam.matrixWorld) return '{"ok":false,"why":"no-cam"}';
    /* the renderer refreshes these after our evaluate; do it here so scoped frames
       and freshly moved cameras project with the current matrices */
    try {
      if (cam.updateWorldMatrix) cam.updateWorldMatrix(true, false);
      const inv = cam.matrixWorldInverse;
      if (inv && inv.copy && cam.matrixWorld && cam.matrixWorld.invert) inv.copy(cam.matrixWorld).invert();
    } catch (e6) {}
    const e = cam.matrixWorld.elements;
    const cx = e[12], cy = e[13], cz = e[14];
    const dpr = D || 1;                       /* physical px per CSS px */
    const visibleOnly = V;
    const dryRun = DR;          /* triggerbot: detect only, do not move the camera */
    const prefer = P;
    const boneMode = BQ;
    const blockSet = new Set(String(BLK).split(',').map(x => x.trim()).filter(Boolean));
    const predictMs = PMMS;
    const trackMul = TRK;
    let histObj = {};
    try { histObj = HJ || {}; } catch (e0) { histObj = {}; }
    const vw = h.innerWidth || 1, vh = h.innerHeight || 1;

    /* project into the real game canvas, not the browser viewport (reference runtime
       maps NDC onto the game window client rect for the same reason) */
    let rect = { x: 0, y: 0, w: vw, h: vh };
    try {
      const doc = h.document;
      const list = doc ? doc.querySelectorAll('canvas') : [];
      let bestCv = null, bestArea = 0;
      for (const cv of list) {
        const rc = cv.getBoundingClientRect();
        const area = rc.width * rc.height;
        if (area > bestArea) { bestArea = area; bestCv = cv; }
      }
      if (bestCv) {
        const rc = bestCv.getBoundingClientRect();
        if (rc.width > 16 && rc.height > 16 && bestArea > vw * vh * 0.05) {
          rect = { x: rc.left, y: rc.top, w: rc.width, h: rc.height };
        }
      }
    } catch (e7) {}
    const centerX = rect.x + rect.w / 2, centerY = rect.y + rect.h / 2;

    const fovCss = F;/* raw setting: deg or physical px */
    const fovMode = FM;
    const baseFov = BF;
    const fovFull = fovMode === 'deg' ? fovCss >= 175 : false;
    let radiusCss;
    if (fovMode === 'deg') {
      const deg = Math.max(0.1, Math.min(179, fovCss)) * Math.PI / 180;
      const base = ((baseFov > 1 ? baseFov : (cam.fov || 70))) * Math.PI / 180;
      radiusCss = Math.tan(deg / 2) / Math.tan(base / 2) * (rect.h / 2);
      if (fovFull) radiusCss = Math.hypot(rect.w, rect.h);
    } else {
      radiusCss = fovCss / dpr;
    }
    const R2 = radiusCss * radiusCss;

    const pe = cam.projectionMatrix && cam.projectionMatrix.elements;
    const ve = cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
    const psx = pe ? Math.abs(pe[0]) : 0;
    const psy = pe ? Math.abs(pe[5]) : 0;

    function mul4(a, b) {
      const out = new Array(16);
      for (let c = 0; c < 4; c++) {
        for (let r = 0; r < 4; r++) {
          out[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] +
                           a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
        }
      }
      return out;
    }
    const vp = (pe && ve) ? mul4(pe, ve) : null;

    function proj(x, y, z) {
      if (!vp) return null;
      const cx = vp[0] * x + vp[4] * y + vp[8] * z + vp[12];
      const cy = vp[1] * x + vp[5] * y + vp[9] * z + vp[13];
      const cz = vp[2] * x + vp[6] * y + vp[10] * z + vp[14];
      const cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15];
      if (!(cw > 1e-4)) return null;                  // behind the camera
      const ndx = cx / cw, ndy = cy / cw, ndz = cz / cw;
      if (ndz < -1 || ndz > 1) return null;           // outside near/far
      return {
        x: rect.x + (ndx * 0.5 + 0.5) * rect.w,
        y: rect.y + (-ndy * 0.5 + 0.5) * rect.h,
        ndx: ndx, ndy: ndy
      };
    }

    const PART_BONES = {
      head: ['Head'],
      neck: ['Neck'],
      chest: ['Spine3', 'Spine2', 'Spine', 'Chest'],
      pelvis: ['Pelvis', 'Hips', 'Root'],
      upperarm: ['L_UpperArm', 'R_UpperArm'],
      forearm: ['L_Forearm', 'R_Forearm'],
      hand: ['L_Hand', 'R_Hand'],
      thigh: ['L_Thigh', 'R_Thigh'],
      shin: ['L_Calf', 'R_Calf'],
      foot: ['L_Foot', 'R_Foot'],
    };
    const PART_HEIGHT = {
      head: 1.63, neck: 1.48, chest: 1.25, pelvis: 0.98,
      upperarm: 1.35, forearm: 1.12, hand: 0.98,
      thigh: 0.78, shin: 0.45, foot: 0.12,
    };
    const AUTO_ORDER = ['head','neck','chest','pelvis','thigh','shin','foot','upperarm','forearm','hand'];

    function boneWorld(r, name) {
      if (!r) return null;
      let b = null;
      try {
        if (r.getObjectByName) b = r.getObjectByName('Bip01_' + name) || r.getObjectByName(name);
        if (!b && r.traverse) r.traverse(function (n) {
          if (!b && n.isBone === true && (n.name === name || n.name === 'Bip01_' + name)) b = n;
        });
      } catch (e3) {}
      if (!b) return null;
      try { b.updateWorldMatrix(true, false); } catch (e3) {}
      const be = b.matrixWorld && b.matrixWorld.elements;
      if (be && isFinite(be[12]) && isFinite(be[13]) && isFinite(be[14])) return [be[12], be[13], be[14]];
      return null;
    }
    function feetWorld(r, a) {
      if (r) { try { r.updateWorldMatrix(true, false); const re = r.matrixWorld && r.matrixWorld.elements; if (re) return [re[12], re[13], re[14]]; } catch (e3) {} }
      const p2 = a.pos || a.position || a.curFeet || a.visualFeet;
      if (!p2) return null;
      return Array.isArray(p2) ? [p2[0], p2[1], p2[2]] : [p2.x, p2.y, p2.z];
    }
    function partPoints(r, a, part) {
      const names = PART_BONES[part] || ['Head'];
      const out = [];
      for (const nm of names) { const w = boneWorld(r, nm); if (w) out.push(w); }
      if (out.length) return out;
      const f = feetWorld(r, a);
      if (!f) return out;
      let crouch = false;
      try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === 'function' ? a.isCrouching() : false)); } catch (e3) {}
      const hh = (PART_HEIGHT[part] != null ? PART_HEIGHT[part] : 1.63) * (crouch ? 0.66 : 1);
      out.push([f[0], f[1] + hh, f[2]]);
      return out;
    }
    function aimParts() {
      if (boneMode === 'auto') return AUTO_ORDER.filter(p2 => !blockSet.has(p2));
      if (blockSet.has(boneMode)) return AUTO_ORDER.filter(p2 => !blockSet.has(p2));
      return [boneMode];
    }
    const parts = aimParts();
    const stepSec = Math.max(1, DT) / 1000;
    function predictPoint(id, cur) {
      if (!(predictMs > 0)) return cur;
      const h = histObj && histObj[id];
      if (!h || !h.length) return cur;
      const pts = h.slice(-6);
      pts.push([cur[0], cur[1], cur[2]]);
      const n = pts.length;
      if (n < 2) return cur;
      let st = 0, stt = 0, sx = 0, sy = 0, sz = 0, stx = 0, sty = 0, stz = 0;
      for (let i = 0; i < n; i++) {
        const t = i * stepSec, p = pts[i];
        st += t; stt += t * t; sx += p[0]; sy += p[1]; sz += p[2];
        stx += t * p[0]; sty += t * p[1]; stz += t * p[2];
      }
      const den = n * stt - st * st;
      if (Math.abs(den) < 1e-9) return cur;
      let vx = (n * stx - st * sx) / den, vy = (n * sty - st * sy) / den, vz = (n * stz - st * sz) / den;
      const sp = Math.hypot(vx, vy, vz);
      const cap = 12;
      if (sp > cap) { const k = cap / sp; vx *= k; vy *= k; vz *= k; }
      const lead = (Math.min(250, Math.max(0, predictMs)) / 1000) * Math.max(0, trackMul);
      let px = cur[0] + vx * lead, py = cur[1] + vy * lead, pz = cur[2] + vz * lead;
      const ddx = px - cur[0], ddy = py - cur[1], ddz = pz - cur[2];
      const mag = Math.hypot(ddx, ddy, ddz);
      if (mag > 2) { const k = 2 / mag; px = cur[0] + ddx * k; py = cur[1] + ddy * k; pz = cur[2] + ddz * k; }
      return [px, py, pz];
    }

    /* World raycast against MAP GEOMETRY ONLY, mirroring the game's own
       occlusion test (collisionGroups "ne" = 0xFFFF0001 + 0.3 m short-stop).
       The old version passed no filter groups, so the ray could hit the
       target's own hitbox/capsule and report "blocked" for everything —
       which made aim refuse to lock with an enemy dead-centre in the ring.
       Returns true = blocked, false = clear, null = unknown (fail open). */
    function blocked(ox, oy, oz, tx, ty, tz, dist) {
      if (dist < 1.0) return false;                 /* point blank: never wall */
      try {
        const R = (pb.R && pb.R.Ray) || (pb.player && pb.player.RAPIER && pb.player.RAPIER.Ray);
        const world = pb.world || (pb.player && pb.player.world);
        if (!R || !world || typeof world.castRay !== 'function') return null;

        const dx = tx - ox, dy = ty - oy, dz = tz - oz;
        const len = Math.hypot(dx, dy, dz) || dist;
        const nx = dx / len, ny = dy / len, nz = dz / len;

        /* pull the origin out of the player's own body/weapon */
        const shift = Math.min(0.35, Math.max(0, len - 1.2));
        const sx = ox + nx * shift, sy = oy + ny * shift, sz = oz + nz * shift;
        /* stop well short of the point (the game's occlusion test stops 0.3 m
           short too) so the target's own hitbox can never count as cover */
        const maxToi = Math.max(0.01, len - shift - 0.35);

        /* character colliders (any actor, incl. the target) are never cover */
        const hc = pb.hitColliders || (pb.player && pb.player.hitColliders) || null;
        function isChar(c) {
          if (!c) return false;
          try {
            if (hc && typeof hc.resolve === 'function') { if (hc.resolve(c)) return true; }
          } catch (eA) { }
          try {
            if (hc && hc.byHandle && typeof hc.byHandle.get === 'function') {
              const hb = hc.byHandle.get(c.handle);
              if (hb && hb.actor) return true;
            }
          } catch (eB) { }
          return false;
        }
        const notGlass = (pb.notGlass && typeof pb.notGlass === 'function') ? pb.notGlass : null;
        const filter = function (c) {
          if (isChar(c)) return false;
          if (notGlass) {
            try { if (!notGlass(c)) return false; } catch (eC) { }
          }
          return true;
        };

        const own = (pb.player && (pb.player.collider || (pb.player.body && pb.player.body.collider))) ||
                    (pb.me && pb.me.collider) || pb.meCollider || null;
        const ownBody = (pb.player && (pb.player.rigidBody || (pb.player.body && pb.player.body.parent))) || null;

        /* the game's occlusion filter group; anything numeric the game exposes
           wins, else the constant its own gateVisual uses */
        let groups = (typeof pb.occlusionGroups === 'number' ? pb.occlusionGroups
                    : typeof pb.filterGroups === 'number' ? pb.filterGroups
                    : 4294901761);            /* u32 0xFFFF0001 (game "ne") */

        const ray = new R({ x: sx, y: sy, z: sz }, { x: nx, y: ny, z: nz });
        const hit = world.castRay(ray, maxToi, true, undefined, groups, own, ownBody, filter);
        if (!hit) return false;
        /* the origin is already shifted out of the player's body, so a close hit
           is a wall at your face, not self geometry — treat it as cover. (The
           old toi<0.45 escape made aim lock THROUGH a wall when hugging it.) */
        const hcol = hit.collider || (hit.raid && hit.raid.collider) || null;
        if (hcol && own && hcol === own) return false;   /* own collider, never cover */
        return true;
      } catch (eA) {
        return null;                                  /* unusable ray -> fail open */
      }
    }

    const me = pb.me;
    let list = [];
    try { list = (pb.actors && pb.actors()) || []; } catch (e2) {}
    if (!list.length) { try { list = [...(pb.remotes ? pb.remotes.values() : []), ...(pb.bots || [])]; } catch (e2) {} }
    let best = null;
    let inRing = 0, blockedCount = 0;
    const heads = {};
    for (let ai = 0; ai < list.length; ai++) {
      const a = list[ai];
      if (!a || a === me || a.alive === false) continue;
      if (a.team != null && me.team != null && a.team === me.team) continue;
      const r = a.visualRoot || (a.visual && a.visual.root);

      const id = String(a.name || a.nick || a.id || ('#' + ai));
      const preferThis = prefer && id === prefer;
      const limit2 = preferThis ? R2 * 1.5625 : R2;   /* lock hysteresis: 1.25x ring */

      /* every allowed bone of this actor inside the ring, nearest first (smart zone) */
      const cands = [];
      for (const part of parts) {
        for (const t of partPoints(r, a, part)) {
          const sp = proj(t[0], t[1], t[2]);
          if (!sp) continue;
          const px = sp.x - centerX, py = sp.y - centerY;
          const pix2 = px * px + py * py;
          if (pix2 > limit2) continue;
          cands.push({ pix2: pix2, t: t, part: part });
        }
      }
      if (!cands.length) continue;
      cands.sort(function (x, y) { return x.pix2 - y.pix2; });

      const head = cands[0].t;
      heads[id] = [head[0], head[1], head[2]];
      inRing++;

      /* try the nearest point first, then fall back to other bones if cover blocks it */
      let pick = null;
      const tries = Math.min(cands.length, 4);
      for (let ci = 0; ci < tries; ci++) {
        const c = cands[ci];
        const cdx = c.t[0] - cx, cdy = c.t[1] - cy, cdz = c.t[2] - cz;
        const ch = Math.hypot(cdx, cdz);
        if (ch < 0.2) continue;
        const cd = Math.hypot(cdx, cdy, cdz);
        if (visibleOnly && blocked(cx, cy, cz, c.t[0], c.t[1], c.t[2], cd) === true) continue;
        pick = c;
        break;
      }
      if (!pick) { blockedCount++; continue; }

      const tp = predictPoint(id, pick.t);
      const dx = tp[0] - cx, dy = tp[1] - cy, dz = tp[2] - cz;
      const horiz = Math.hypot(dx, dz);
      if (horiz < 0.2) continue;

      const score = Math.sqrt(pick.pix2) * (preferThis ? 0.65 : 1.0);
      if (best && score >= best.score) continue;

      const tyaw = Math.atan2(-dx, -dz);
      const tpitch = Math.atan2(dy, horiz);
      let dyaw = tyaw - (pb.player.yaw || 0);
      while (dyaw > Math.PI) dyaw -= 2 * Math.PI;
      while (dyaw < -Math.PI) dyaw += 2 * Math.PI;
      best = { score: score, dp: tpitch - (pb.player.pitch || 0), dy: dyaw, t: tp, id: id, d: Math.hypot(dx, dy, dz), part: pick.part };
    }
    if (!best) return JSON.stringify({
      ok: false,
      why: (inRing > 0 && blockedCount >= inRing) ? 'blocked' : 'no-target',
      inRing: inRing, blocked: blockedCount,
      cx: centerX, cy: centerY, radius: radiusCss, full: fovFull, mode: fovMode, base: baseFov,
      psx: psx, psy: psy, vw: vw, vh: vh, rx: rect.x, ry: rect.y, rw: rect.w, rh: rect.h
    });
    if (!dryRun) {
      let rate = 1 - Math.exp(-(DT / 1000) * S * 5);
      /* snap the last fraction of a degree so the lock settles dead-on instead of
         hovering a pixel or two off the bone */
      if (Math.hypot(best.dp, best.dy) < 0.0035) rate = 1;
      pb.player.addLook(best.dp * rate, best.dy * rate);
      if (typeof pb.player.updateCamera === 'function') pb.player.updateCamera();
      if (cam.updateMatrixWorld) cam.updateMatrixWorld(true);
    }

    /* project the exact world point we just aimed at, using the refreshed camera */
    const lock = proj(best.t[0], best.t[1], best.t[2]);
    const sx = lock ? lock.x : null;
    const sy = lock ? lock.y : null;

    return JSON.stringify({
      ok: true,
      id: best.id,
      part: best.part,
      x: best.t[0], y: best.t[1], z: best.t[2],
      sx: sx, sy: sy, dist: best.d,
      dx: best.dy, dy: best.dp,
      heads: heads,
      cx: centerX, cy: centerY, radius: radiusCss, full: fovFull, mode: fovMode, base: baseFov,
      inRing: inRing, blocked: blockedCount,
      psx: psx, psy: psy, vw: vw, vh: vh, rx: rect.x, ry: rect.y, rw: rect.w, rh: rect.h
    });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
    );
  }
  function trigger(o) {
    o = o || {};
    const BLK = JSON.stringify(o.block || "");
    return (
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) {}
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e) {}
      return null;
    }
    const h = findPb(window, 0);
    if (!h) return '{"ok":false,"why":"no-pb"}';
    const pb = h.__pb;
    if (!pb || !pb.player) return '{"ok":false,"why":"no-pb"}';
    if (!pb.me || pb.me.alive === false) return '{"ok":false,"why":"dead"}';
    const cam = pb.camera || pb.player.camera;
    if (!cam || !cam.matrixWorld || !cam.projectionMatrix) return '{"ok":false,"why":"no-cam"}';
    try {
      if (cam.updateWorldMatrix) cam.updateWorldMatrix(true, false);
      const inv = cam.matrixWorldInverse;
      if (inv && inv.copy && cam.matrixWorld && cam.matrixWorld.invert) inv.copy(cam.matrixWorld).invert();
    } catch (e6) {}
    const pe = cam.projectionMatrix.elements;
    const ve = cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
    if (!pe || !ve) return '{"ok":false,"why":"no-matrix"}';
    function mul4(a, b) {
      const out = new Array(16);
      for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++)
        out[c * 4 + r] = a[r]*b[c*4] + a[4+r]*b[c*4+1] + a[8+r]*b[c*4+2] + a[12+r]*b[c*4+3];
      return out;
    }
    const vp = mul4(pe, ve);
    const vw = h.innerWidth || 1, vh = h.innerHeight || 1;
    let rect = { x: 0, y: 0, w: vw, h: vh };
    try {
      const list = h.document ? h.document.querySelectorAll('canvas') : [];
      let bestCv = null, bestArea = 0;
      for (const cv of list) {
        const rc = cv.getBoundingClientRect();
        const area = rc.width * rc.height;
        if (area > bestArea) { bestArea = area; bestCv = cv; }
      }
      if (bestCv) {
        const rc = bestCv.getBoundingClientRect();
        if (rc.width > 16 && rc.height > 16 && bestArea > vw * vh * 0.05)
          rect = { x: rc.left, y: rc.top, w: rc.width, h: rc.height };
      }
    } catch (e7) {}
    const centerX = rect.x + rect.w / 2, centerY = rect.y + rect.h / 2;
    const blockSet = new Set(String(BLK).split(',').map(x => x.trim()).filter(Boolean));
    const PART_BONES = {
      head: ['Head'], neck: ['Neck'],
      chest: ['Spine3', 'Spine2', 'Spine', 'Chest'],
      pelvis: ['Pelvis', 'Hips', 'Root'],
      upperarm: ['L_UpperArm', 'R_UpperArm'],
      forearm: ['L_Forearm', 'R_Forearm'],
      hand: ['L_Hand', 'R_Hand'],
      thigh: ['L_Thigh', 'R_Thigh'],
      shin: ['L_Calf', 'R_Calf'],
      foot: ['L_Foot', 'R_Foot']
    };
    const PART_R = {
      head: 0.10, neck: 0.07, chest: 0.17, pelvis: 0.13,
      upperarm: 0.09, forearm: 0.08, hand: 0.06,
      thigh: 0.09, shin: 0.08, foot: 0.06
    };
    const parts = Object.keys(PART_BONES).filter(p2 => !blockSet.has(p2));
    function proj(x, y, z) {
      const cx = vp[0]*x + vp[4]*y + vp[8]*z + vp[12];
      const cy = vp[1]*x + vp[5]*y + vp[9]*z + vp[13];
      const cz = vp[2]*x + vp[6]*y + vp[10]*z + vp[14];
      const cw = vp[3]*x + vp[7]*y + vp[11]*z + vp[15];
      if (!(cw > 1e-4)) return null;
      const ndx = cx / cw, ndy = cy / cw, ndz = cz / cw;
      if (ndz < -1 || ndz > 1) return null;
      return { x: rect.x + (ndx * 0.5 + 0.5) * rect.w, y: rect.y + (-ndy * 0.5 + 0.5) * rect.h };
    }
    function boneWorld(r, name) {
      if (!r) return null;
      let b = null;
      try {
        if (r.getObjectByName) b = r.getObjectByName('Bip01_' + name) || r.getObjectByName(name);
        if (!b && r.traverse) r.traverse(function (n) {
          if (!b && n.isBone === true && (n.name === name || n.name === 'Bip01_' + name)) b = n;
        });
      } catch (e3) {}
      if (!b) return null;
      try { b.updateWorldMatrix(true, false); } catch (e3) {}
      const be = b.matrixWorld && b.matrixWorld.elements;
      if (be && isFinite(be[12]) && isFinite(be[13]) && isFinite(be[14])) return [be[12], be[13], be[14]];
      return null;
    }
    function feetWorld(r, a) {
      if (r) { try { r.updateWorldMatrix(true, false); const re = r.matrixWorld && r.matrixWorld.elements; if (re && isFinite(re[12])) return [re[12], re[13], re[14]]; } catch (e3) {} }
      const p2 = a.pos || a.position || a.curFeet || a.visualFeet;
      if (!p2) return null;
      return Array.isArray(p2) ? [p2[0], p2[1], p2[2]] : [p2.x, p2.y, p2.z];
    }
    function blocked(ox, oy, oz, tx, ty, tz, dist) {
      if (dist < 1.0) return false;
      try {
        const R = (pb.R && pb.R.Ray) || (pb.player && pb.player.RAPIER && pb.player.RAPIER.Ray);
        const world = pb.world || (pb.player && pb.player.world);
        if (!R || !world || typeof world.castRay !== 'function') return null;
        const dx = tx - ox, dy = ty - oy, dz = tz - oz;
        const len = Math.hypot(dx, dy, dz) || dist;
        const nx = dx / len, ny = dy / len, nz = dz / len;
        const shift = Math.min(0.35, Math.max(0, len - 1.2));
        const sx = ox + nx * shift, sy = oy + ny * shift, sz = oz + nz * shift;
        const maxToi = Math.max(0.01, len - shift - 0.35);
        const hc = pb.hitColliders || (pb.player && pb.player.hitColliders) || null;
        function isChar(c) {
          if (!c) return false;
          try { if (hc && typeof hc.resolve === 'function' && hc.resolve(c)) return true; } catch (eA) {}
          try { if (hc && hc.byHandle && typeof hc.byHandle.get === 'function') { const hb = hc.byHandle.get(c.handle); if (hb && hb.actor) return true; } } catch (eB) {}
          return false;
        }
        const notGlass = (pb.notGlass && typeof pb.notGlass === 'function') ? pb.notGlass : null;
        const filter = function (c) {
          if (isChar(c)) return false;
          if (notGlass) { try { if (!notGlass(c)) return false; } catch (eC) {} }
          return true;
        };
        const own = (pb.player && (pb.player.collider || (pb.player.body && pb.player.body.collider))) ||
                    (pb.me && pb.me.collider) || pb.meCollider || null;
        const ownBody = (pb.player && (pb.player.rigidBody || (pb.player.body && pb.player.body.parent))) || null;
        let groups = (typeof pb.occlusionGroups === 'number' ? pb.occlusionGroups
                    : typeof pb.filterGroups === 'number' ? pb.filterGroups : 4294901761);
        const ray = new R({ x: sx, y: sy, z: sz }, { x: nx, y: ny, z: nz });
        const hit = world.castRay(ray, maxToi, true, undefined, groups, own, ownBody, filter);
        if (!hit) return false;
        const hcol = hit.collider || (hit.raid && hit.raid.collider) || null;
        if (hcol && own && hcol === own) return false;
        return true;
      } catch (eA) { return null; }
    }
    const me = pb.me;
    let list = [];
    try { list = (pb.actors && pb.actors()) || []; } catch (e2) {}
    if (!list.length) { try { list = [...(pb.remotes ? pb.remotes.values() : []), ...(pb.bots || [])]; } catch (e2) {} }
    const ce = cam.matrixWorld.elements;
    const ex = ce[12], ey = ce[13], ez = ce[14];
    let best = null;
    for (let ai = 0; ai < list.length; ai++) {
      const a = list[ai];
      if (!a || a === me || a.alive === false) continue;
      if (a.team != null && me.team != null && a.team === me.team) continue;
      const r = a.visualRoot || (a.visual && a.visual.root);
      const feet = feetWorld(r, a);
      if (!feet) continue;
      let head = boneWorld(r, 'Head');
      if (!head) {
        let crouch = false;
        try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === 'function' ? a.isCrouching() : false)); } catch (e3) {}
        head = [feet[0], feet[1] + 1.63 * (crouch ? 0.66 : 1), feet[2]];
      }
      const fp = proj(feet[0], feet[1], feet[2]);
      const hp = proj(head[0], head[1], head[2]);
      if (!fp || !hp) continue;
      const hgt = Math.abs(fp.y - hp.y);
      if (hgt < 3) continue;
      for (let pi = 0; pi < parts.length; pi++) {
        const part = parts[pi];
        const names = PART_BONES[part] || [];
        const rr = Math.max(4.5, hgt * (PART_R[part] || 0.08) + 2);
        for (let bi = 0; bi < names.length; bi++) {
          const bw = boneWorld(r, names[bi]);
          if (!bw) continue;
          const sp = proj(bw[0], bw[1], bw[2]);
          if (!sp) continue;
          const pix = Math.hypot(sp.x - centerX, sp.y - centerY);
          if (pix > rr) continue;
          if (best && pix >= best.pix) continue;
          const dx = bw[0] - ex, dy = bw[1] - ey, dz = bw[2] - ez;
          const dist = Math.hypot(dx, dy, dz);
          if (blocked(ex, ey, ez, bw[0], bw[1], bw[2], dist) === true) continue;
          best = { id: String(a.name || a.nick || a.id || ('#' + ai)), dist: dist, pix: pix, part: part };
        }
      }
    }
    if (!best) return JSON.stringify({ ok: false, why: 'no-target' });
    let fm = '';
    try {
      const w = typeof pb.pbWeapons === 'function' ? pb.pbWeapons()
              : pb.player && typeof pb.player.pbWeapons === 'function' ? pb.player.pbWeapons() : null;
      const sl = w && w.slots && w.slots[w.cur];
      const def = sl && (sl.def || sl.weapon || sl);
      if (def && def.fireMode) fm = String(def.fireMode);
    } catch (e9) {}
    return JSON.stringify({ ok: true, id: best.id, part: best.part, dist: best.dist, fm: fm,
      cx: centerX, cy: centerY, vw: vw, vh: vh });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
    );
  }
  function itemBoost(o) {
    o = o || {};
    const F = clamp(num(o.reload, 0), 0, 0.9), S = clamp(num(o.swap, 0), 0, 0.9);
    const FJ = (o.families && typeof o.families === "object") ? o.families : {};
    return (
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) { }
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e0) { }
      return null;
    }
    const h = findPb(window, 0);
    const pb = h && h.__pb;
    if (!pb || !pb.player) return '{"ok":false,"why":"no-player"}';
    const w = typeof pb.pbWeapons === 'function' ? pb.pbWeapons()
            : pb.player && typeof pb.player.pbWeapons === 'function' ? pb.player.pbWeapons() : null;
    if (!w) return '{"ok":false,"why":"no-weapons"}';

    /* default levels (0..0.9 reduction) from the UI sliders */
    const relDef = F, swp = S;
    const famDef = FJ;
    const famMap = { assault: 'AR', mg: 'MG', pistol: 'HG', sg: 'SG', smg: 'SMG', sniper: 'SR',
                     ar: 'AR', hg: 'HG', sr: 'SR' };
    function relFor(def) {
      const key = def && def.family ? famMap[String(def.family).toLowerCase()] : null;
      const v = key != null && famDef[key] != null ? famDef[key] : null;
      return Math.min(0.9, Math.max(0, v != null ? v : relDef));
    }

    /* 1) the flags the game's own formulas branch on */
    try {
      if ('itemFx' in w) {
        const fx = Object.assign({}, w.itemFx || {});
        fx.quickChangeWeapon = swp > 0;
        fx.quickChangeReload = relDef > 0;
        fx.swapTime = swp;
        fx.reloadTime = relDef;
        w.itemFx = fx;
      }
    } catch (e1) { }

    /* 2) instance-level shadows of the per-weapon time getters
          (prototype untouched; per-family level from the UI) */
    try {
      if (typeof w.reloadTimeOf === 'function') {
        w.reloadTimeOf = function (d) { return d && d.params ? d.params.reloadTime * (1 - relFor(d)) : 0; };
      }
      if (typeof w.changeTimeOf === 'function') {
        w.changeTimeOf = function (d) {
          return d && d.params ? d.params.changeTime * (1 - Math.min(0.9, Math.max(0, swp))) : 0;
        };
      }
    } catch (e3) { }

    return '{"ok":true}';
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
    );
  }
  function assist(o) {
    o = o || {};
    const RK = o.recoilOn ? 1 - clamp(num(o.recoilLevel, 0), 0, 1) : 1;
    const SK = o.spreadOn ? 1 - clamp(num(o.spreadLevel, 0), 0, 1) : 1;
    return (
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) { }
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e0) { }
      return null;
    }
    const h = findPb(window, 0);
    const pb = h && h.__pb;
    if (!pb || !pb.player) return '{"ok":false,"why":"no-player"}';
    const w = typeof pb.pbWeapons === 'function' ? pb.pbWeapons()
            : pb.player && typeof pb.player.pbWeapons === 'function' ? pb.player.pbWeapons() : null;
    if (!w) return '{"ok":false,"why":"no-weapons"}';

    const rk = RK, sk = SK;
    function num(v, d) { return typeof v === 'number' && isFinite(v) ? v : d; }
    function stash(o) {
      let s = null;
      try { s = o.__pbs; } catch (e) { }
      if (!s) {
        s = {};
        try { Object.defineProperty(o, '__pbs', { value: s, enumerable: false, configurable: true, writable: true }); }
        catch (e1) { s = null; }
      }
      return s;
    }

    /* player.addRecoil: scale the pitch/yaw the local player applies */
    const pst = stash(pb.player);
    if (pst) {
      pst.rk = rk;
      if (!pst.hooked && typeof pb.player.addRecoil === 'function') {
        const orig = pb.player.addRecoil;
        pst.hooked = true;
        pb.player.addRecoil = function (t, e) {
          const k = pst.rk == null ? 1 : pst.rk;
          return orig.call(this, num(t, 0) * k, num(e, 0) * k);
        };
      }
    }

    const s = stash(w);
    if (!s) return '{"ok":false,"why":"no-stash"}';
    s.rk = rk; s.sk = sk;
    function scaleSpread(o, k) {
      if (!(k < 1)) return;
      const keys = ['xhCur', 'xhStart', 'xhPrev', 'spreadNow'];
      for (let i = 0; i < keys.length; i++) {
        const key = keys[i], v = o[key];
        if (typeof v === 'number' && v > 0) o[key] = v * k;
      }
      const tg = o.xhTarget;
      if (typeof tg === 'number' && tg > 0) o.xhTarget = tg * k;
    }

    /* syncCamera reads recoilPitch / recoilYaw; scale only the applied values.
       recV / recH stay natural, so onRecoil (guard feed) is unchanged. */
    if (!s.camHooked && typeof w.syncCamera === 'function') {
      const orig = w.syncCamera;
      s.camHooked = true;
      w.syncCamera = function (t, e, sc) {
        const k = s.rk == null ? 1 : s.rk;
        const ee = num(e === undefined ? this.recoilPitch : e, 0) * k;
        const ss = num(sc === undefined ? this.recoilYaw : sc, 0) * k;
        return orig.call(this, t, ee, ss);
      };
    }
    /* aimRay applies the not-yet-synced recoil difference; scale the same way. */
    if (!s.aimHooked && typeof w.aimRay === 'function') {
      const orig = w.aimRay;
      s.aimHooked = true;
      w.aimRay = function () {
        const k = s.rk == null ? 1 : s.rk;
        if (!(k < 1)) return orig.call(this);
        const rv = this.recV, rp = this.recoilPitch;
        try {
          if (typeof rv === 'number') this.recV = rv * k;
          if (typeof rp === 'number') this.recoilPitch = rp * k;
          return orig.call(this);
        } finally {
          this.recV = rv; this.recoilPitch = rp;
        }
      };
    }
    if (!s.kickHooked && typeof w.kick === 'function') {
      const orig = w.kick;
      s.kickHooked = true;
      w.kick = function () {
        const res = orig.apply(this, arguments);
        const k = s.sk == null ? 1 : s.sk;
        if (k < 1) scaleSpread(this, k);
        return res;
      };
    }
    if (!s.xhHooked && typeof w.updateCrosshair === 'function') {
      const orig = w.updateCrosshair;
      s.xhHooked = true;
      w.updateCrosshair = function () {
        const res = orig.apply(this, arguments);
        const k = s.sk == null ? 1 : s.sk;
        if (k < 1) scaleSpread(this, k);
        return res;
      };
    }
    return '{"ok":true}';
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
    );
  }
  return { probe, aim, trigger, itemBoost, assist };
})();

(() => {
  "use strict";
  /* PBStealth mobile — fresh port of the PC v0.8.26 reader/aim/assist layer.
     Runs at document-start, reads the game's debug handles (window.__pb) exposed
     by the GuardPatcher host-flag patch, and streams ESP frames to the native
     overlay through the WebMessage bridge. No pb.attest mutation, no prototype
     hooks, no guard-report interception. */

  const _rawRaf = window.requestAnimationFrame.bind(window);
  const _rawSetTimeout = window.setTimeout.bind(window);
  const _rawSetInterval = window.setInterval.bind(window);
  const _rawClearInterval = window.clearInterval.bind(window);

  /* Anti-incognito false positive on Android WebView / emulators. The guard
     classifies a storage quota below 2x performance.memory.jsHeapSizeLimit as
     private mode. Report a normal-window quota before the guard module reads it. */
  try {
    const sm = navigator.storage;
    if (sm && typeof sm.estimate === "function") {
      const origEst = sm.estimate.bind(sm);
      const fake = async () => {
        let r = {};
        try { r = (await origEst()) || {}; } catch (_) {}
        const pm = performance && performance.memory;
        const heap = (pm && typeof pm.jsHeapSizeLimit === "number" && pm.jsHeapSizeLimit > 0)
          ? pm.jsHeapSizeLimit : (2 ** 30);
        const quota = Math.max(Number(r.quota) || 0, heap * 4);
        return Object.assign({}, r, { quota: quota, usage: Math.min(Number(r.usage) || 0, quota) });
      };
      try { Object.defineProperty(fake, "toString", { value: () => String(origEst), configurable: true }); } catch (_) {}
      let patched = false;
      try {
        Object.defineProperty(sm, "estimate", { value: fake, configurable: true, writable: true });
        patched = true;
      } catch (_) {}
      if (!patched) { try { sm.estimate = fake; } catch (_) {} }
    }
  } catch (_) {}

  function sendUp(type, data) {
    try { window.postMessage({ __pb: 1, type: type, data: String(data == null ? "" : data) }, "*"); } catch (_) {}
  }
  function sendDiag(msg) { sendUp("diag", msg); }
  function sendFrame(line) { sendUp("frame", line); }

  /* Guard filename gate: only the signed active guard may play. */
  let guardFile = "pb-guard-D-Jsxe01.js";
  let guardCfgSeen = false, guardBlocked = false, guardNamesSeen = 0, guardOkSent = false;
  function guardScan() {
    const names = new Set();
    try {
      for (const e of performance.getEntriesByType("resource")) {
        const m = /\/bundle\/(pb-guard-[^/?#]+\.js)(?:[?#]|$)/.exec(e.name || "");
        if (m) names.add(m[1]);
      }
    } catch (_) {}
    try {
      for (const el of document.querySelectorAll('script[src*="pb-guard-"],link[href*="pb-guard-"]')) {
        const m = /\/bundle\/(pb-guard-[^/?#]+\.js)(?:[?#]|$)/.exec(el.src || el.href || "");
        if (m) names.add(m[1]);
      }
    } catch (_) {}
    if (names.size) guardNamesSeen = performance.now();
    if (!guardCfgSeen) return false;
    if (!guardBlocked && names.has(guardFile) && !guardOkSent) {
      guardOkSent = true;
      sendUp("guardok", guardFile);
    }
    for (const n of names) {
      if (n !== guardFile && !guardBlocked) {
        guardBlocked = true;
        sendUp("guard", n);
        try { sendDiag("guard blocked: " + n); } catch (_) {}
      }
    }
    return guardBlocked;
  }
  const guardTimer = _rawSetInterval(guardScan, 400);
  guardScan();
  if (String(window.location.search || "").includes("page=match")) {
    _rawSetTimeout(() => {
      if (!guardBlocked && !guardNamesSeen) {
        guardBlocked = true;
        sendUp("guard", "not-found");
      }
    }, 30000);
  }

  const CFG = {
    espOn: true, box: true, skeleton: true, name: true, hp: true,
    aimOn: false, aimFovPx: 240, aimSmooth: 8, aimStrength: 1.0,
    aimMode: "auto", aimBone: "0", aimHold: "always",
    aimVisibleOnly: true, aimKey: "", aimHeld: false, aimExclude: [],
    fastReloadOn: false, fastReloadLevel: 40,
    fastSwapOn: false, fastSwapLevel: 60,
    noRecoilOn: false, noRecoilLevel: 100,
    noSpreadOn: false, noSpreadLevel: 100,
    guardFile: "pb-guard-D-Jsxe01.js"
  };
  let cfgSeen = false;
  window.addEventListener("message", (e) => {
    if (e.source !== window || !e.data || !e.data.__pb_cfg) return;
    const d = e.data.data || {};
    for (const k in CFG) if (k in d) CFG[k] = d[k];
    if (typeof CFG.guardFile === "string" && /^pb-guard-[A-Za-z0-9_-]+\.js$/.test(CFG.guardFile)) guardFile = CFG.guardFile;
    guardCfgSeen = true;
    guardScan();
    cfgSeen = true;
  });
  try { sendUp("ready", ""); } catch (_) {}
  let readyTries = 0;
  const readyTimer = _rawSetInterval(() => {
    if (cfgSeen || readyTries >= 12) { _rawClearInterval(readyTimer); return; }
    readyTries++;
    try { sendUp("ready", ""); } catch (_) {}
  }, 600);

  const DEG = Math.PI / 180;
  const BONE_NAMES = ["Head","Spine3","Pelvis","Neck","Spine2","L_UpperArm","L_Forearm","L_Hand","R_UpperArm","R_Forearm","R_Hand","L_Thigh","L_Calf","L_Foot","R_Thigh","R_Calf","R_Foot"];
  const BONE_NAMES_HEAD = BONE_NAMES;
  const te = new TextEncoder();
  const hexCache = new Map();
  const boneCache = new WeakMap();
  const rootUpdateTimes = new WeakMap();
  const _visCache = new WeakMap();

  function findPbWin(w, d) {
    if (!w || d > 3) return null;
    try { if (w.__pb) return w; } catch (_) {}
    try {
      for (let i = 0; i < w.frames.length; i++) {
        const f = w.frames[i];
        if (f === w) continue;
        const r = findPbWin(f, d + 1);
        if (r) return r;
      }
    } catch (_) {}
    return null;
  }

  function mulMat4(a, b, out) {
    out = out || new Float64Array(16);
    for (let col = 0; col < 4; col++) {
      const c = col * 4;
      for (let row = 0; row < 4; row++) {
        out[c + row] = a[row] * b[c] + a[4 + row] * b[c + 1] + a[8 + row] * b[c + 2] + a[12 + row] * b[c + 3];
      }
    }
    return out;
  }

  function getBones(root, model) {
    if (!root && !model) return null;
    const key = root || model;
    if (boneCache.has(key)) { const c = boneCache.get(key); return c || null; }
    const byName = Object.create(null), seen = new Set();
    const walk = (n) => {
      if (!n || typeof n !== "object" || seen.has(n)) return;
      seen.add(n);
      if (n.isBone && n.name && !byName[n.name]) byName[n.name] = n;
      if (Array.isArray(n.children)) for (const ch of n.children) walk(ch);
    };
    if (root) walk(root);
    if (!byName.Head && model && model !== root) walk(model);
    const result = BONE_NAMES.map((n) => byName[n] || null);
    boneCache.set(key, result[0] ? result : null);
    return result[0] ? result : null;
  }

  function visualRootOf(a) {
    try {
      if (a.visualRoot) return a.visualRoot;
      const v = a.visual;
      if (v) return v.root || v.group || v.mesh || v.model || null;
    } catch (_) {}
    return null;
  }

  function posOfActor(a, out) {
    if (!a) return false;
    const r = visualRootOf(a);
    if (r) {
      try {
        const e = r.matrixWorld && r.matrixWorld.elements;
        if (e && isFinite(e[12]) && isFinite(e[13]) && isFinite(e[14])) {
          out[0] = e[12]; out[1] = e[13]; out[2] = e[14]; return true;
        }
      } catch (_) {}
      try {
        const rp = r.position;
        if (rp && isFinite(rp.x)) { out[0] = rp.x; out[1] = rp.y; out[2] = rp.z; return true; }
      } catch (_) {}
    }
    const p = a.pos || a.position || a.target || a.curFeet || a.visualFeet || (a.root && a.root.position);
    if (p) {
      if (Array.isArray(p) && isFinite(p[0])) { out[0] = p[0]; out[1] = p[1]; out[2] = p[2]; return true; }
      if (isFinite(p.x)) { out[0] = p.x; out[1] = p.y; out[2] = p.z; return true; }
    }
    if (isFinite(a.x)) { out[0] = a.x; out[1] = a.y; out[2] = a.z; return true; }
    return false;
  }

  function listActors(pb) {
    let raw = null;
    try { raw = (pb.actors && pb.actors()) || null; } catch (_) {}
    const out = [];
    if (Array.isArray(raw)) {
      for (let i = 0; i < raw.length; i++) {
        const p = raw[i];
        if (p) out.push([String(p.id != null ? p.id : (p.name || p.nick || i)), p]);
      }
      return out;
    }
    if (raw && typeof raw.entries === "function") {
      try { for (const kv of raw.entries()) if (kv && kv[1]) out.push([String(kv[0]), kv[1]]); } catch (_) {}
    }
    return out;
  }

  function clampPct(v) { const n = Number(v); return isFinite(n) ? Math.max(0, Math.min(100, n)) : 0; }
  function fnum(v, d) { return typeof v === "number" && isFinite(v) ? v : d; }

  /* Instance-level recoil/spread/fast-reload shadows, ported from PC AssistJs
     and ItemBoostJs. No prototype/native/global edits. */
  const assistState = new WeakMap();
  function getWeapons(pb) {
    try { if (typeof pb.pbWeapons === "function") { const w = pb.pbWeapons(); if (w) return w; } } catch (_) {}
    try {
      const p = pb.player || pb.me;
      if (p && typeof p.pbWeapons === "function") { const w = p.pbWeapons(); if (w) return w; }
    } catch (_) {}
    return null;
  }
  function scaleSpreadFields(o, k) {
    if (!(k < 1)) return;
    const keys = ["xhCur", "xhStart", "xhPrev", "spreadNow"];
    for (let i = 0; i < keys.length; i++) {
      const key = keys[i], v = o[key];
      if (typeof v === "number" && v > 0) o[key] = v * k;
    }
    if (typeof o.xhTarget === "number" && o.xhTarget > 0) o.xhTarget *= k;
  }
  function stateOf(o) {
    let st = assistState.get(o);
    if (!st) { st = {}; assistState.set(o, st); }
    return st;
  }
  function applyAssist(pb) {
    const rk = CFG.noRecoilOn ? 1 - clampPct(CFG.noRecoilLevel) / 100 : 1;
    const sk = CFG.noSpreadOn ? 1 - clampPct(CFG.noSpreadLevel) / 100 : 1;
    const relK = CFG.fastReloadOn ? 1 - Math.min(90, clampPct(CFG.fastReloadLevel)) / 100 : 1;
    const swpK = CFG.fastSwapOn ? 1 - Math.min(90, clampPct(CFG.fastSwapLevel)) / 100 : 1;
    const player = pb && (pb.player || pb.me) || null;
    if (player && typeof player.addRecoil === "function") {
      const st = stateOf(player);
      st.rk = rk;
      if (!st.recoilHooked) {
        const orig = player.addRecoil;
        st.recoilHooked = true;
        player.addRecoil = function (t, e) {
          const k = st.rk == null ? 1 : st.rk;
          return orig.call(this, fnum(t, 0) * k, fnum(e, 0) * k);
        };
      }
    }
    const w = getWeapons(pb);
    if (!w) return;
    const st = stateOf(w);
    st.rk = rk; st.sk = sk; st.relK = relK; st.swpK = swpK;
    if (!st.syncHooked && typeof w.syncCamera === "function") {
      const orig = w.syncCamera;
      st.syncHooked = true;
      w.syncCamera = function (t, e, sc) {
        const k = st.rk == null ? 1 : st.rk;
        const ee = fnum(e === undefined ? this.recoilPitch : e, 0) * k;
        const ss = fnum(sc === undefined ? this.recoilYaw : sc, 0) * k;
        return orig.call(this, t, ee, ss);
      };
    }
    if (!st.aimHooked && typeof w.aimRay === "function") {
      const orig = w.aimRay;
      st.aimHooked = true;
      w.aimRay = function () {
        const k = st.rk == null ? 1 : st.rk;
        if (!(k < 1)) return orig.call(this);
        const rv = this.recV, rp = this.recoilPitch;
        try {
          if (typeof rv === "number") this.recV = rv * k;
          if (typeof rp === "number") this.recoilPitch = rp * k;
          return orig.call(this);
        } finally {
          this.recV = rv; this.recoilPitch = rp;
        }
      };
    }
    if (!st.kickHooked && typeof w.kick === "function") {
      const orig = w.kick;
      st.kickHooked = true;
      w.kick = function () {
        const res = orig.apply(this, arguments);
        const k = st.sk == null ? 1 : st.sk;
        if (k < 1) scaleSpreadFields(this, k);
        return res;
      };
    }
    if (!st.xhHooked && typeof w.updateCrosshair === "function") {
      const orig = w.updateCrosshair;
      st.xhHooked = true;
      w.updateCrosshair = function () {
        const res = orig.apply(this, arguments);
        const k = st.sk == null ? 1 : st.sk;
        if (k < 1) scaleSpreadFields(this, k);
        return res;
      };
    }
    if (!st.relHooked && typeof w.reloadTimeOf === "function") {
      const orig = w.reloadTimeOf;
      st.relHooked = true;
      w.reloadTimeOf = function (def) {
        const base = orig.apply(this, arguments);
        const k = st.relK == null ? 1 : st.relK;
        return typeof base === "number" && k < 1 ? base * Math.max(0.1, k) : base;
      };
    }
    if (!st.swpHooked && typeof w.changeTimeOf === "function") {
      const orig = w.changeTimeOf;
      st.swpHooked = true;
      w.changeTimeOf = function (def) {
        const base = orig.apply(this, arguments);
        const k = st.swpK == null ? 1 : st.swpK;
        return typeof base === "number" && k < 1 ? base * Math.max(0.1, k) : base;
      };
    }
  }

  /* Exact PC v0.8.26 assist/itemBoost payloads (Probe.AssistJs / ItemBoostJs).
     Apply only while the matching feature is enabled; when it turns off, run
     one neutral pass so the instance shadows reset and stop mutating. */
  let assistWasOn = false, boostWasOn = false;
  function applyPcEngine() {
    const recoilOn = !!CFG.noRecoilOn, spreadOn = !!CFG.noSpreadOn;
    const assistOn = recoilOn || spreadOn;
    if (assistOn || assistWasOn) {
      try {
        PC_ENGINE.assist({
          recoilOn: recoilOn, recoilLevel: clampPct(CFG.noRecoilLevel) / 100,
          spreadOn: spreadOn, spreadLevel: clampPct(CFG.noSpreadLevel) / 100
        });
      } catch (_) {}
      assistWasOn = assistOn;
    }
    const boostOn = !!CFG.fastReloadOn || !!CFG.fastSwapOn;
    if (boostOn || boostWasOn) {
      try {
        PC_ENGINE.itemBoost({
          reload: CFG.fastReloadOn ? Math.min(0.9, clampPct(CFG.fastReloadLevel) / 100) : 0,
          swap: CFG.fastSwapOn ? Math.min(0.9, clampPct(CFG.fastSwapLevel) / 100) : 0,
          families: {}
        });
      } catch (_) {}
      boostWasOn = boostOn;
    }
  }

  function pcAimBone() {
    if (CFG.aimMode !== "bone") return "auto";
    const map = ["head","chest","pelvis","neck","chest","upperarm","forearm","hand","upperarm","forearm","hand","thigh","shin","foot","thigh","shin","foot"];
    const idx = Number(CFG.aimBone) | 0;
    return map[idx] || "head";
  }
  function pcAimBlock() {
    const map = ["head","chest","pelvis","neck","chest","upperarm","forearm","hand","upperarm","forearm","hand","thigh","shin","foot","thigh","shin","foot"];
    const out = [];
    if (Array.isArray(CFG.aimExclude)) for (const i of CFG.aimExclude) {
      const part = map[Number(i) | 0];
      if (part && out.indexOf(part) < 0) out.push(part);
    }
    return out.join(",");
  }

  /* Visibility raycast against map geometry, mirroring PC AimJs blocked(). */
  function rayBlocked(pb, ox, oy, oz, tx, ty, tz, dist) {
    if (dist < 1.0) return false;
    try {
      const R = (pb.R && pb.R.Ray) || (pb.player && pb.player.RAPIER && pb.player.RAPIER.Ray);
      const world = pb.world || (pb.player && pb.player.world);
      if (!R || !world || typeof world.castRay !== "function") return null;
      const dx = tx - ox, dy = ty - oy, dz = tz - oz;
      const len = Math.hypot(dx, dy, dz) || dist;
      const nx = dx / len, ny = dy / len, nz = dz / len;
      const shift = Math.min(0.35, Math.max(0, len - 1.2));
      const sx = ox + nx * shift, sy = oy + ny * shift, sz = oz + nz * shift;
      const maxToi = Math.max(0.01, len - shift - 0.35);
      const hc = pb.hitColliders || (pb.player && pb.player.hitColliders) || null;
      const isChar = (c) => {
        if (!c) return false;
        try { if (hc && typeof hc.resolve === "function" && hc.resolve(c)) return true; } catch (_) {}
        try { if (hc && hc.byHandle && typeof hc.byHandle.get === "function") { const hb = hc.byHandle.get(c.handle); if (hb && hb.actor) return true; } } catch (_) {}
        return false;
      };
      const notGlass = (pb.notGlass && typeof pb.notGlass === "function") ? pb.notGlass : null;
      const filter = (c) => {
        if (isChar(c)) return false;
        if (notGlass) { try { if (!notGlass(c)) return false; } catch (_) {} }
        return true;
      };
      const own = (pb.player && (pb.player.collider || (pb.player.body && pb.player.body.collider))) || (pb.me && pb.me.collider) || pb.meCollider || null;
      const ownBody = (pb.player && (pb.player.rigidBody || (pb.player.body && pb.player.body.parent))) || null;
      const groups = (typeof pb.occlusionGroups === "number" ? pb.occlusionGroups
        : typeof pb.filterGroups === "number" ? pb.filterGroups : 4294901761);
      const ray = new R({ x: sx, y: sy, z: sz }, { x: nx, y: ny, z: nz });
      const hit = world.castRay(ray, maxToi, true, undefined, groups, own, ownBody, filter);
      if (!hit) return false;
      const hcol = hit.collider || (hit.raid && hit.raid.collider) || null;
      if (hcol && own && hcol === own) return false;
      return true;
    } catch (_) { return null; }
  }
  function targetVisible(pb, actor, cam, tx, ty, tz) {
    if (!CFG.aimVisibleOnly) return true;
    const now = performance.now();
    const cached = _visCache.get(actor);
    if (cached && now - cached.t < 60) return cached.v;
    let v = false;
    const cp = cam && cam.position;
    if (cp && isFinite(cp.x)) {
      const dist = Math.hypot(tx - cp.x, ty - cp.y, tz - cp.z);
      v = rayBlocked(pb, cp.x, cp.y, cp.z, tx, ty, tz, dist) !== true;
    } else {
      v = actor && actor.occluded === false;
    }
    _visCache.set(actor, { t: now, v: v });
    return v;
  }

  const FIRE_RE = /fire|shoot|attack|trigger/i;
  let fireHeld = false, keyHeld = false;
  function isFireTarget(t) {
    for (let el = t; el && el.nodeType === 1; el = el.parentElement) {
      const cls = typeof el.className === "string" ? el.className : "";
      if (cls.includes("pb-touch-fire") || FIRE_RE.test(el.id || "") || FIRE_RE.test(cls) ||
          (el.getAttribute && FIRE_RE.test(el.getAttribute("data-action") || ""))) return true;
    }
    return false;
  }
  const setFire = (v) => (e) => { if (isFireTarget(e.target)) fireHeld = v; };
  window.addEventListener("pointerdown", setFire(true), true);
  window.addEventListener("pointerup", setFire(false), true);
  window.addEventListener("pointercancel", setFire(false), true);
  window.addEventListener("touchstart", setFire(true), true);
  window.addEventListener("touchend", setFire(false), true);
  let lastFireQuery = 0, domFireHeld = false;
  window.addEventListener("keydown", (e) => { if (CFG.aimKey && e.key === CFG.aimKey) keyHeld = true; });
  window.addEventListener("keyup", (e) => { if (CFG.aimKey && e.key === CFG.aimKey) keyHeld = false; });
  function aimActive() {
    if (!CFG.aimOn) return false;
    if (CFG.aimHold === "fire") return fireHeld || domFireHeld;
    if (CFG.aimHold === "key") return CFG.aimHeld || keyHeld;
    return true;
  }

  function nameHex(raw) {
    let h = hexCache.get(raw);
    if (h !== undefined) return h;
    const bytes = te.encode(raw);
    h = "";
    for (let i = 0; i < bytes.length; i++) h += bytes[i].toString(16).padStart(2, "0");
    if (hexCache.size > 128) hexCache.clear();
    hexCache.set(raw, h);
    return h;
  }

  let lastSend = 0, lastAim = 0, lastAssistApply = 0, tickErrLogged = false;
  let pcAimLast = 0;
  const pcAimHistory = {};
  const vpBuf = new Float64Array(16);
  let loopStarted = false;

  function tick() {
    try {
      if (String(window.location.search || "").includes("page=match") === false) {
        sendFrame("");
        _rawSetTimeout(tick, 500);
        return;
      }
      _rawRaf(tick);
      if (guardBlocked) { if (performance.now() - lastSend >= 250) { lastSend = performance.now(); sendFrame(""); } return; }
      const now = performance.now();
      const host = findPbWin(window, 0);
      const pb = host && host.__pb;
      if (!pb || typeof pb !== "object") {
        if (now - lastSend >= 250) { lastSend = now; sendFrame(""); }
        return;
      }
      if (now - lastAssistApply >= 250) {
        lastAssistApply = now;
        try { applyPcEngine(); } catch (e) { if (!tickErrLogged) { tickErrLogged = true; sendDiag("engine err:" + e); } }
      }
      const cam = pb.camera || (pb.player && pb.player.camera) || null;
      if (!cam || !cam.projectionMatrix || !cam.matrixWorldInverse) return;
      try {
        if (cam.updateWorldMatrix) cam.updateWorldMatrix(true, false);
        const inv = cam.matrixWorldInverse;
        if (inv && inv.copy && cam.matrixWorld && cam.matrixWorld.invert) inv.copy(cam.matrixWorld).invert();
      } catch (_) {}
      const vp = mulMat4(cam.projectionMatrix.elements, cam.matrixWorldInverse.elements, vpBuf);
      const pos = cam.position || { x: 0, y: 0, z: 0 };
      const W = innerWidth, H = innerHeight, cx = W / 2, cy = H / 2;
      const proj = (x, y, z) => {
        const cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15];
        if (cw <= 0.01) return null;
        return [
          (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / cw * 0.5 * W + 0.5 * W,
          (0.5 - (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / cw * 0.5) * H
        ];
      };
      const me = pb.me || null;
      const localTeam = me && (me.team === 0 || me.team === 1) ? me.team
        : (document.querySelector(".tt-team.t0 .tt-row.me, .tt-team.t0 .me") ? 0
          : (document.querySelector(".tt-team.t1 .tt-row.me, .tt-team.t1 .me") ? 1 : -1));
      const cap = localTeam === 0 ? 0 : (localTeam === 1 ? 1 : -1);
      const rows = listActors(pb);
      const sendDue = now - lastSend >= 16;
      if (now - lastFireQuery >= 100) {
        lastFireQuery = now;
        try { domFireHeld = !!document.querySelector(".pb-touch-fire.is-held, button.pb-touch-fire.is-held"); } catch (_) {}
      }
      const aimOn = aimActive();

      let locked = 0;

      const pParts = [];
      for (const [id, p] of rows) {
        if (!p || p === me) continue;
        if (p.alive === false || (typeof p.hp === "number" && p.hp <= 0)) continue;
        if (p.kind === "player" || p.isLocal || p.local || p.isSelf || p.self || p.me) continue;
        const team = (p.team === 0 || p.team === 1) ? p.team : -1;
        const aff = (localTeam === -1 || team === -1) ? 2 : (team === localTeam ? 0 : 1);
        const hidden = p.networkVisible === false || p.visible === false || p.isVisible === false || p.occluded === true || p.hidden === true;
        const visMask = hidden ? 0 : 7;
        const root = visualRootOf(p);
        const model = p.visual && (p.visual.model || null);
        let bones = getBones(root, model);
        if ((!bones || !bones[0]) && root && p.networkVisible !== false && typeof root.updateMatrixWorld === "function") {
          const lu = rootUpdateTimes.get(root) || 0;
          if (now - lu >= 200) { rootUpdateTimes.set(root, now); try { root.updateMatrixWorld(); } catch (_) {} }
          bones = getBones(root, model);
        }
        const pp = [0, 0, 0];
        const havePos = posOfActor(p, pp);
        const px = havePos ? pp[0] : 0, py = havePos ? pp[1] : 0, pz = havePos ? pp[2] : 0;
        if (sendDue) {
          let bStr = "";
          for (let bi = 0; bi < BONE_NAMES.length; bi++) {
            const b = bones ? bones[bi] : null;
            const be = b && b.matrixWorld && b.matrixWorld.elements;
            bStr += (be && isFinite(be[12]) && isFinite(be[13]) && isFinite(be[14]))
              ? `,1,${be[12].toFixed(2)},${be[13].toFixed(2)},${be[14].toFixed(2)}`
              : ",0,0,0,0";
          }
          const rawName = String(p.name || p.nick || id || "");
          pParts.push(`${id},${nameHex(rawName)},${px.toFixed(3)},${py.toFixed(3)},${pz.toFixed(3)},${visMask},${aff},${Math.round(typeof p.hp === "number" ? p.hp : 100)}${bStr};`);
        }
      }
      if (aimOn) {
        try {
          const now2 = performance.now();
          const dtAim = Math.max(1, Math.min(100, now2 - (pcAimLast || now2)));
          pcAimLast = now2;
          const raw = PC_ENGINE.aim({
            fovPx: CFG.aimFovPx, smooth: CFG.aimSmooth, dpr: window.devicePixelRatio || 1,
            dtMs: dtAim, visibleOnly: !!CFG.aimVisibleOnly, prefer: "", bone: pcAimBone(),
            block: pcAimBlock(), fovMode: "px", baseFov: 0, predictMs: 0, track: 1,
            history: pcAimHistory, dryRun: false
          });
          const res = JSON.parse(raw);
          if (res && res.ok) locked = 1;
          if (res && res.heads) {
            for (const k in res.heads) {
              const h = res.heads[k];
              if (Array.isArray(h) && h.length === 3) {
                const arr = pcAimHistory[k] || (pcAimHistory[k] = []);
                arr.push(h);
                if (arr.length > 6) arr.shift();
              }
            }
          }
        } catch (_) {}
      }
      if (sendDue) {
        lastSend = now;
        const vpParts = new Array(16);
        for (let i = 0; i < 16; i++) vpParts[i] = vp[i].toFixed(5);
        const line = `0|${vpParts.join(",")}|${pos.x.toFixed(3)},${pos.y.toFixed(3)},${pos.z.toFixed(3)},${cap},${locked},0,0,0,0,0,|${pParts.join("")}`;
        sendFrame(line);
      }
    } catch (_) {
      try { _rawSetTimeout(tick, 250); } catch (_) {}
    }
  }

  function reportRuntime() {
    try {
      const host = findPbWin(window, 0);
      const pb = host && host.__pb;
      let wd = null, wdDesc = null;
      try { wd = navigator.webdriver === undefined ? null : !!navigator.webdriver; } catch (_) {}
      try {
        const d = Object.getOwnPropertyDescriptor(Navigator.prototype, "webdriver");
        if (d) {
          wdDesc = { get: typeof d.get === "function", value: "value" in d };
          if (typeof d.get === "function") {
            try { wdDesc.native = /\[native code\]/.test(Function.prototype.toString.call(d.get)); } catch (_) { wdDesc.native = false; }
          }
        }
      } catch (e) { wdDesc = "err:" + e; }
      let actors = -1;
      if (pb && typeof pb.actors === "function") {
        try { const a = pb.actors(); actors = Array.isArray(a) ? a.length : (a && typeof a.size === "number" ? a.size : -1); } catch (_) { actors = -1; }
      }
      const info = {
        ua: navigator.userAgent || "", platform: navigator.platform || "", maxTouchPoints: navigator.maxTouchPoints || 0,
        secure: !!window.isSecureContext, webdriver: wd, webdriverDesc: wdDesc,
        chrome: typeof window.chrome, chromeWebview: !!(window.chrome && window.chrome.webview),
        pb: !!pb, pbKeys: pb ? Object.keys(pb).slice(0, 40) : [], pbActors: actors,
        hasAddLook: !!(pb && (pb.player || pb.me) && typeof (pb.player || pb.me).addLook === "function"),
        hasPbWeapons: !!(pb && typeof pb.pbWeapons === "function"),
        pbAttest: typeof window.__pbAttest, guardFile: guardFile, cfgSeen: cfgSeen,
        loc: String(location.pathname || "") + String(location.search || "")
      };
      sendUp("runtime", JSON.stringify(info));
    } catch (e) {
      sendUp("runtime", JSON.stringify({ err: String(e) }));
    }
  }
  _rawSetTimeout(reportRuntime, 1500);
  _rawSetInterval(reportRuntime, 5000);

  // Start the overlay loop once the page is alive; tick idles on non-match pages.
  if (!loopStarted) { loopStarted = true; _rawRaf(tick); }
})();

(() => {
  "use strict";
  /* iOS/Safari userscript UI. Runs in the page's own world (right after the inlined
     page.js reader), so it replaces both the Android native overlay and the native
     settings panel: parses page.js's frame string, draws ESP on a canvas, and keeps a
     CFG pushed into page.js over window.postMessage. Settings persist in localStorage
     under the game's own origin (no GM API needed -> works in any userscript manager). */

  const KEY = "pb.ios.cfg.v1";
  const DEF = {
    espOn: true, box: true, skeleton: true, name: true, hp: true, showAlly: false, showFov: true,
    aimOn: false, aimMode: "auto", aimBone: 0, aimHold: "fire", aimFovPx: 240, aimSmooth: 8,
    colorEnemy: "#ff4646", colorAlly: "#78a0ff", colorSkel: "#ffffff", textSize: 12
  };
  const C = { ...DEF };
  try { const raw = localStorage.getItem(KEY); if (raw) Object.assign(C, JSON.parse(raw)); } catch (_) {}

  function pushCfg() {
    // aimStrength is 1.0: scoped-fov normalisation already happens inside page.js
    try {
      window.postMessage({ __pb_cfg: 1, data: {
        espOn: C.espOn, box: C.box, skeleton: C.skeleton, name: C.name, hp: C.hp,
        aimOn: C.aimOn, aimMode: C.aimMode, aimBone: C.aimBone, aimHold: C.aimHold,
        aimFovPx: C.aimFovPx, aimSmooth: C.aimSmooth, aimStrength: 1.0,
        aimVisibleOnly: true, aimExclude: [], aimHeld: false
      } }, "*");
    } catch (_) {}
  }
  function save() { try { localStorage.setItem(KEY, JSON.stringify(C)); } catch (_) {} pushCfg(); }

  /* ---------- frame parse (same format as EspOverlay.kt) ---------- */
  const SKEL = [0, 3, 1, 2, 3, 4, 3, 5, 5, 6, 6, 7, 3, 8, 8, 9, 9, 10, 2, 11, 11, 12, 12, 13, 2, 14, 14, 15, 15, 16];
  const BONES = ["Head", "Spine3", "Pelvis", "Neck", "Spine2", "L_UpperArm", "L_Forearm", "L_Hand",
    "R_UpperArm", "R_Forearm", "R_Hand", "L_Thigh", "L_Calf", "L_Foot", "R_Thigh", "R_Calf", "R_Foot"];
  let frame = "";

  function hexName(s) {
    if (!s || s.length % 2) return s || "";
    try {
      let out = "";
      for (let i = 0; i < s.length; i += 2) out += String.fromCharCode(parseInt(s.substr(i, 2), 16));
      return decodeURIComponent(escape(out));
    } catch (_) { return s; }
  }

  function parse(text) {
    if (!text || /^(ERR|NO|JSERR)/.test(text)) return null;
    const seg = text.split("|");
    if (seg.length < 4) return null;
    const vp = seg[1].split(",").map(Number);
    if (vp.length !== 16 || vp.some(v => !isFinite(v))) return null;
    const out = [];
    for (const ps of seg[3].split(";")) {
      if (!ps) continue;
      const f = ps.split(",");
      if (f.length < 8) continue;
      const bones = [];
      for (let bi = 8; bi + 3 < f.length; bi += 4)
        bones.push({ ok: f[bi] === "1", x: +f[bi + 1], y: +f[bi + 2], z: +f[bi + 3] });
      out.push({ name: hexName(f[1]), hp: +f[7], ally: f[6] === "0", bones });
    }
    return { vp, out };
  }

  /* ---------- canvas overlay ---------- */
  const cv = document.createElement("canvas");
  cv.style.cssText = "position:fixed;left:0;top:0;width:100%;height:100%;pointer-events:none;z-index:2147483645";
  const ctx = cv.getContext("2d");
  let dpr = 1, W = 0, H = 0;
  function resize() {
    dpr = Math.min(window.devicePixelRatio || 1, 3);
    W = window.innerWidth; H = window.innerHeight;
    cv.width = Math.round(W * dpr); cv.height = Math.round(H * dpr);
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  function draw() {
    requestAnimationFrame(draw);
    if (!ctx) return;
    ctx.clearRect(0, 0, W, H);
    if (!C.espOn && !(C.aimOn && C.showFov)) return;
    const p = parse(frame);
    if (!p) { if (C.aimOn && C.showFov) ring(); return; }
    const vp = p.vp;
    const proj = (x, y, z) => {
      const cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15];
      if (cw <= 0.01) return null;
      return [((vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / cw * 0.5 + 0.5) * W,
              (0.5 - (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / cw * 0.5) * H];
    };
    ctx.lineWidth = 1.5;
    ctx.font = C.textSize + "px system-ui,-apple-system,sans-serif";
    ctx.textAlign = "center";
    for (const pl of p.out) {
      if (pl.ally && !C.showAlly) continue;
      const col = pl.ally ? C.colorAlly : C.colorEnemy;
      // box + name come from the live skeleton (actor .pos is a lagged network value)
      const sc = pl.bones.map(b => (b.ok ? proj(b.x, b.y, b.z) : null));
      const pts = sc.filter(Boolean);
      if (!pts.length) continue;
      let x0 = Infinity, x1 = -Infinity, y0 = Infinity, y1 = -Infinity;
      for (const q of pts) { if (q[0] < x0) x0 = q[0]; if (q[0] > x1) x1 = q[0]; if (q[1] < y0) y0 = q[1]; if (q[1] > y1) y1 = q[1]; }
      const pad = (y1 - y0) * 0.12;
      const left = x0 - pad, top = y0 - pad, right = x1 + pad, bot = y1 + pad;
      if (C.box) { ctx.strokeStyle = col; ctx.strokeRect(left, top, right - left, bot - top); }
      if (C.skeleton) {
        ctx.strokeStyle = C.colorSkel; ctx.beginPath();
        for (let i = 0; i < SKEL.length; i += 2) {
          const a = sc[SKEL[i]], b = sc[SKEL[i + 1]];
          if (a && b) { ctx.moveTo(a[0], a[1]); ctx.lineTo(b[0], b[1]); }
        }
        ctx.stroke();
      }
      if (C.hp) {
        const bw = 4, bx = left - bw - 3, bh = bot - top;
        ctx.fillStyle = "rgba(0,0,0,0.6)"; ctx.fillRect(bx, top, bw, bh);
        const fr = Math.max(0, Math.min(100, pl.hp)) / 100;
        ctx.fillStyle = "#3cdc5a"; ctx.fillRect(bx, bot - bh * fr, bw, bh * fr);
      }
      if (C.name) { ctx.fillStyle = col; ctx.fillText(pl.name, (left + right) / 2, top - 4); }
    }
    if (C.aimOn && C.showFov) ring();
  }
  function ring() {
    ctx.strokeStyle = "rgba(255,70,70,0.47)"; ctx.lineWidth = 1.5;
    ctx.beginPath(); ctx.arc(W / 2, H / 2, C.aimFovPx, 0, Math.PI * 2); ctx.stroke();
  }

  /* ---------- settings panel ---------- */
  const CSS = `
  #pbg{position:fixed;top:8px;right:8px;z-index:2147483647;width:40px;height:40px;border-radius:20px;
    background:rgba(22,26,36,.92);color:#8cc8ff;font:22px/40px system-ui;text-align:center;
    box-shadow:0 2px 8px #0008;user-select:none}
  #pbp{position:fixed;top:54px;right:8px;z-index:2147483647;width:min(320px,92vw);max-height:78vh;overflow:auto;
    background:rgba(22,26,36,.97);border:1px solid rgba(140,200,255,.35);border-radius:12px;color:#fff;
    font:13px/1.5 system-ui,-apple-system,sans-serif;padding:10px}
  #pbp.hide{display:none}
  #pbp .c{border:1px solid rgba(140,200,255,.22);border-radius:10px;padding:8px;margin-bottom:8px}
  #pbp .t{color:#8cc8ff;font-size:12px;letter-spacing:.5px;margin-bottom:4px}
  #pbp label{display:flex;align-items:center;gap:8px;padding:2px 0}
  #pbp label span{flex:1;color:#c8d2e6}
  #pbp input[type=range]{flex:1.4}
  #pbp select,#pbp input[type=color]{background:#2d3240;color:#fff;border:0;border-radius:6px;padding:3px 6px}
  #pbp input[type=color]{width:36px;height:22px;padding:0}
  #pbp .v{color:#8cc8ff;min-width:38px;text-align:right}
  `;
  function panel() {
    if (!document.body) { setTimeout(panel, 100); return; }
    const st = document.createElement("style"); st.textContent = CSS;
    const g = document.createElement("div"); g.id = "pbg"; g.textContent = "⚙";
    const p = document.createElement("div"); p.id = "pbp"; p.className = "hide";
    const o = k => Object.keys(BONES).map(i => `<option value="${i}">${BONES[i]}</option>`).join("");
    p.innerHTML = `
      <div class="c"><div class="t">ESP</div>
        <label><span>เปิด ESP</span><input type="checkbox" data-k="espOn"></label>
        <label><span>กล่อง</span><input type="checkbox" data-k="box"></label>
        <label><span>โครงกระดูก</span><input type="checkbox" data-k="skeleton"></label>
        <label><span>ชื่อ</span><input type="checkbox" data-k="name"></label>
        <label><span>หลอดเลือด</span><input type="checkbox" data-k="hp"></label>
        <label><span>โชว์พวกเดียวกัน</span><input type="checkbox" data-k="showAlly"></label>
      </div>
      <div class="c"><div class="t">ช่วยเล็ง</div>
        <label><span>เปิดช่วยเล็ง</span><input type="checkbox" data-k="aimOn"></label>
        <label><span>โหมดล็อค</span><select data-k="aimMode">
          <option value="auto">auto (จุดใกล้สุด)</option><option value="bone">เลือกจุดเอง</option></select></label>
        <label><span>จุดที่ล็อค</span><select data-k="aimBone">${o()}</select></label>
        <label><span>กดค้างเพื่อเล็ง</span><select data-k="aimHold">
          <option value="always">ตลอดเวลา</option><option value="fire">ตอนกดยิง</option></select></label>
        <label><span>FOV</span><input type="range" data-k="aimFovPx" min="20" max="600" step="10"><i class="v"></i></label>
        <label><span>ความสมูธ</span><input type="range" data-k="aimSmooth" min="1" max="20"><i class="v"></i></label>
        <label><span>โชว์วง FOV</span><input type="checkbox" data-k="showFov"></label>
      </div>
      <div class="c"><div class="t">สี / ขนาด</div>
        <label><span>ศัตรู</span><input type="color" data-k="colorEnemy"></label>
        <label><span>พวกเดียวกัน</span><input type="color" data-k="colorAlly"></label>
        <label><span>โครงกระดูก</span><input type="color" data-k="colorSkel"></label>
        <label><span>ขนาดตัวหนังสือ</span><input type="range" data-k="textSize" min="8" max="24"><i class="v"></i></label>
      </div>`;
    document.head.appendChild(st);
    document.body.appendChild(g); document.body.appendChild(p);
    // sync DOM <-> C
    const fill = () => {
      for (const el of p.querySelectorAll("[data-k]")) {
        const k = el.dataset.k;
        if (el.type === "checkbox") el.checked = !!C[k];
        else el.value = C[k];
        if (el.type === "range") el.parentElement.querySelector(".v").textContent = C[k];
      }
      const bone = p.querySelector('[data-k="aimBone"]');
      bone.closest("label").style.display = C.aimMode === "bone" ? "flex" : "none";
    };
    p.addEventListener("input", e => {
      const el = e.target, k = el.dataset.k; if (!k) return;
      C[k] = el.type === "checkbox" ? el.checked : (el.type === "range" || k === "aimBone" ? +el.value : el.value);
      if (el.type === "range") el.parentElement.querySelector(".v").textContent = C[k];
      if (k === "aimMode") fill();
      save();
    });
    g.addEventListener("click", () => p.classList.toggle("hide"));
    fill();
  }

  /* ---------- boot ---------- */
  window.addEventListener("message", e => {
    if (e.source !== window || !e.data || e.data.__pb !== 1) return;
    if (e.data.type === "frame") frame = String(e.data.data || "");
  });
  window.addEventListener("resize", resize);
  const start = () => {
    resize();
    document.body.appendChild(cv);   // top layer, above the game canvas
    panel();
    pushCfg(); setInterval(pushCfg, 1000);
    requestAnimationFrame(draw);
    // diag: nothing arrives while in a match -> the manager runs us in an isolated world
    // (the pb.attest hook is invisible there), so the customer needs another injection mode
    if (/page=match/.test(location.search)) setTimeout(() => {
      if (frame) return;
      const n = document.createElement("div");
      n.style.cssText = "position:fixed;left:8px;bottom:8px;z-index:2147483647;background:#3a1010;" +
        "color:#ffb4b4;font:12px system-ui;padding:8px 10px;border-radius:8px;max-width:80vw";
      n.textContent = window[Symbol.for("pb.attest")] ? "PB: reader เงียบ (frame ว่าง)" : "PB: สคริปต์ไม่ได้อยู่ใน page world";
      document.body.appendChild(n);
    }, 8000);
  };
  if (document.body) start();
  else document.addEventListener("DOMContentLoaded", start, { once: true });
})();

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

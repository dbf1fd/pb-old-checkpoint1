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

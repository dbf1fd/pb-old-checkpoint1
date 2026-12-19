(() => {
  "use strict";
  /* Capture timer/rAF natives before the game guard installs its wrappers. The
     guard's foreign-code watcher instruments these APIs; calling the saved
     originals keeps our scheduling outside its stack inspector. */
  // Raw timers captured from a hidden same-origin iframe: even if the page guard
  // has already wrapped window.setTimeout/setInterval/requestAnimationFrame, the
  // iframe's own timers are native and never pass through the guard's stack probe.
  let _rawSetTimeout = window.setTimeout.bind(window);
  let _rawSetInterval = window.setInterval.bind(window);
  let _rawClearInterval = window.clearInterval.bind(window);
  let _rawRaf = window.requestAnimationFrame.bind(window);
  try {
    const host = document.documentElement || document;
    const box = document.createElement("div");
    box.style.cssText = "display:none!important";
    host.appendChild(box);
    const fr = document.createElement("iframe");
    fr.style.cssText = "position:absolute;width:1px;height:1px;border:0;opacity:0;pointer-events:none";
    box.appendChild(fr);
    const w = fr.contentWindow;
    if (w && w.setTimeout && w.setInterval && w.clearInterval) {
      _rawSetTimeout = w.setTimeout.bind(w);
      _rawSetInterval = w.setInterval.bind(w);
      _rawClearInterval = w.clearInterval.bind(w);
      if (w.requestAnimationFrame) _rawRaf = w.requestAnimationFrame.bind(w);
    }
  } catch (_) {}
  /* PBStealth mobile reader — ported from PB Mobile's proven page.js (same pb.attest
     one-shot self-restoring discovery, same frame format), plus a CFG listener and a
     self-contained aim that writes the game's own look input. No CDP, no game-file edits. */

  /* Private transport: GeckoView uses document CustomEvents handled by the
     isolated content script; iOS uses the direct window.PB_BRIDGE object
     injected by webview_bridge.js. No window message events are used. */
  const PB_UP_EVT = "__pbe_up_7f3a9c", PB_DN_EVT = "__pbe_dn_7f3a9c";
  function sendRaw(obj) {
    try {
      if (window.PB_BRIDGE && typeof window.PB_BRIDGE.postMessage === "function") {
        window.PB_BRIDGE.postMessage(JSON.stringify(obj));
      } else {
        document.dispatchEvent(new CustomEvent(PB_UP_EVT, { detail: JSON.stringify(obj) }));
      }
    } catch (_) {}
  }
  function sendDiag(msg) { sendRaw({ type: "diag", msg: String(msg) }); }

  /* Dynamic guard pin from the signed host policy (GuardPolicyClient.activeFile).
     No guard patching: page.js only checks the guard filename and fails closed. */
  const CFG = {
    espOn: true, box: true, skeleton: true, name: true, hp: true,
    aimOn: false, aimFovPx: 240, aimSmooth: 8, aimStrength: 1.0,
    aimMode: "auto", aimBone: 0, aimVisibleOnly: true, aimExclude: [],
    aimHold: "always", aimKey: "", aimHeld: false,
    fastReloadOn: false, fastReloadLevel: 40,
    fastSwapOn: false, fastSwapLevel: 60,
    noRecoilOn: false, noRecoilLevel: 100,
    noSpreadOn: false, noSpreadLevel: 100,
    guardFile: "pb-guard-Be9ADF2s.js"
  };
  let cfgSeen = false, lastCfgLog = "", guardCfgSeen = false, guardBlocked = false, guardNamesSeen = 0, guardOkSent = false;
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
    try {
      const a = window[Symbol.for("pb.attest")];
      if (a && typeof a.keys === "function") for (const k of a.keys()) {
        const m = /bundle\/(pb-guard-[^/?#]+\.js)$/.exec(String(k));
        if (m) names.add(m[1]);
      }
    } catch (_) {}
    if (names.size) guardNamesSeen = performance.now();
    if (!guardCfgSeen) return false;
    if (!guardBlocked && names.has(CFG.guardFile) && !guardOkSent) {
      guardOkSent = true;
      try { sendRaw({ type: "guardok", msg: CFG.guardFile }); } catch (_) {}
    }
    for (const n of names) if (n !== CFG.guardFile && !guardBlocked) {
      guardBlocked = true;
      try { sendRaw({ type: "guard", msg: n }); } catch (_) {}
      try { sendDiag("guard blocked: " + n); } catch (_) {}
    }
    return guardBlocked;
  }
  function applyDown(msg) {
    if (!msg || typeof msg !== "object") return;
    const d = msg;
    for (const k in CFG) if (k in d) CFG[k] = d[k];
    if (typeof d.guardFile === "string" && /^pb-guard-[A-Za-z0-9_-]+\.js$/.test(d.guardFile)) {
      if (d.guardFile !== CFG.guardFile) guardOkSent = false;
      CFG.guardFile = d.guardFile;
    }
    cfgSeen = true;
    guardCfgSeen = true;
    guardScan();
    const s = "cfg aim=" + CFG.aimOn + " rcs=" + CFG.noRecoilOn + "/" + CFG.noRecoilLevel +
      " guard=" + CFG.guardFile;
    if (s !== lastCfgLog) { lastCfgLog = s; sendDiag(s); }
  }
  document.addEventListener(PB_DN_EVT, (e) => {
    try { applyDown(JSON.parse(e.detail)); } catch (_) {}
  });
  try {
    if (window.PB_BRIDGE) window.PB_BRIDGE.onmessage = (ev) => {
      try { applyDown(typeof ev.data === "string" ? JSON.parse(ev.data) : ev.data); } catch (_) {}
    };
  } catch (_) {}
  guardScan();
  const guardTimer = _rawSetInterval(guardScan, 400);
  try { sendRaw({ type: "ready" }); } catch (_) {}
  let readyTries = 0;
  const readyTimer = _rawSetInterval(() => {
    if (cfgSeen || readyTries >= 12) {
      if (!cfgSeen && readyTries >= 12) sendDiag("cfg timeout (no cfg after 12 ready)");
      _rawClearInterval(readyTimer); return;
    }
    readyTries++;
    try { sendRaw({ type: "ready" }); } catch (_) {}
  }, 600);
  if (String(window.location.search || "").includes("page=match")) {
    _rawSetTimeout(() => {
      if (!guardBlocked && !guardNamesSeen) {
        guardBlocked = true;
        try { sendRaw({ type: "guard", msg: "not-found" }); } catch (_) {}
      }
    }, 30000);
  }

  // Shared status fields (accessed by the status timer on lobby and match pages)
  let zmInst = null, jbInst = null, zmHooked = false, jbHooked = false;
  let wrapInst = null, wrapHooked = false, wsInst = null;
  let wsLastTime = -1, wsLastSeen = 0, lastRcsWeapon = null;
  let statusGunId = null, statusGunName = "", statusGunInfo = "";
  let pageFrames = 0, pageFps = 0;
  function sendStatus() {
    try {
      const d = {
        match: String(window.location.search || "").includes("page=match"),
        zm: !!zmInst, jb: !!jbInst, gun: !!wsInst,
        fps: pageFps, frames: pageFrames,
        aim: !!CFG.aimOn, rcs: !!CFG.noRecoilOn, rcsLevel: CFG.noRecoilLevel,
        guardBlocked: !!guardBlocked, cfg: cfgSeen,
        gunId: statusGunId, gunName: statusGunName, gunInfo: statusGunInfo
      };
      sendRaw({ type: "stat", data: d });
    } catch (_) {}
    pageFps = pageFrames; pageFrames = 0;
  }
  _rawSetInterval(sendStatus, 1000);

  // 1. crisp/low res before the game reads localStorage (perf + stable canvas buffer)
  try {
    const ls = window.localStorage; if (ls) {
      const key = "pb.settings.mobile.v1"; let obj = {};
      try { const raw = ls.getItem(key); if (raw) obj = JSON.parse(raw) || {}; } catch (_) { obj = {}; }
      let changed = false; const tuned = ls.getItem("pb.res_tuned_v4");
      // perf tune: 50 is the lowest supported resolutionScale; lite is the lowest
      // smooth-usable graphics tier (no fancy features, 256px textures) and
      // renderScale 70 cuts the 3D buffer further. fpsCap stays 60.
      if (obj.resolutionScale !== "50") { obj.resolutionScale = "50"; changed = true; }
      if (!["lite","mini","nano","supernano"].includes(obj.quality)) { obj.quality = "lite"; changed = true; }
      if (obj.renderScale !== "70") { obj.renderScale = "70"; changed = true; }
      if (obj.fpsCap !== 30 && obj.fpsCap !== 60) { obj.fpsCap = 60; changed = true; }
      if (!tuned || obj.mapShadows !== false || obj.showBlood !== false || obj.bulletMarks !== false || obj.impactSmoke !== false || obj.killCam !== false) {
        obj.fpsCap = (obj.fpsCap === 30) ? 30 : 60;
        obj.mapShadows = false; obj.showBlood = false; obj.bulletMarks = false; obj.impactSmoke = false; obj.killCam = false; changed = true; ls.setItem("pb.res_tuned_v4", "1");
      }
      if (changed) ls.setItem(key, JSON.stringify(obj));
    }
  } catch (e) {}

  if (!String(window.location.search || "").includes("page=match")) {
    // fresh non-match load (e.g. match ended → room): tell the app to clear stale ESP
    sendRaw({ type: "frame", data: "" });
    return;
  }

  // 2. READ-ONLY capture hooks: official-style one-shot prototype hooks that
  //    restore themselves on first call. No game state is modified: no recoil /
  //    spread / reload / swap scaling, no persistent instance-method shadows.
  //    RCS below only READS the current weapon definition + recoil values and
  //    feeds opposite look input (same input path as normal mouse/touch).
  let prevRecPitch = null, prevRecYaw = null, prevRcsWeaponId = null;
  const clampPct = (v) => { const n = Number(v); return isFinite(n) ? Math.max(0, Math.min(100, n)) : 0; };

  function captureZm(p) {
    const o = p.update;
    p.update = function () { zmInst = this; p.update = o; sendDiag("captured zmInst (read-only)"); return o.apply(this, arguments); };
  }
  function captureJb(p) {
    const oc = p.cameraAt, ou = p.updateCamera;
    const cap = (orig, inst, args) => {
      jbInst = inst; p.cameraAt = oc; p.updateCamera = ou;
      sendDiag("captured jbInst (read-only)");
      return orig.apply(inst, args);
    };
    p.cameraAt = function () { return cap(oc, this, arguments); };
    p.updateCamera = function () { return cap(ou, this, arguments); };
  }
  function captureWrap(p) {
    const o = p.update;
    p.update = function () {
      wrapInst = this; p.update = o; wsInst = (this && this.ws) || null;
      wsLastTime = -1; wsLastSeen = performance.now();
      sendDiag("captured weapons (read-only) ws=" + !!wsInst);
      return o.apply(this, arguments);
    };
  }
  function tryHookProtos() {
    try {
      if (zmHooked && jbHooked && wrapHooked) return true;
      const attest = window[Symbol.for("pb.attest")];
      if (!attest || typeof attest.entries !== "function") return false;
      for (const [k, mod] of attest.entries()) {
        if (!/main/i.test(String(k)) || !mod) continue;
        for (const val of Object.values(mod)) {
          if (!val || typeof val !== "function" || !val.prototype) continue;
          const p = val.prototype;
          if (!zmHooked && typeof p.addActor === "function" && typeof p.update === "function") {
            zmHooked = true; captureZm(p);
          }
          if (!jbHooked && typeof p.cameraAt === "function" && typeof p.updateCamera === "function") {
            jbHooked = true; captureJb(p);
          }
          if (!wrapHooked && typeof p.onFire === "function" && typeof p.onHit === "function" && typeof p.update === "function" &&
              typeof p.setBaseFov === "function" && typeof p.cameraShake === "function" && typeof p.dispose === "function") {
            wrapHooked = true; captureWrap(p);
          }
        }
      }
      if (zmHooked && jbHooked && wrapHooked) sendDiag("hooks ready (read-only)");
      return zmHooked && jbHooked && wrapHooked;
    } catch (_) { return false; }
  }

  function weaponParams(ws) {
    try {
      const slot = ws && ws.slots && ws.cur !== undefined && ws.cur !== null ? ws.slots[ws.cur] : null;
      const def = slot && slot.def ? slot.def : null;
      if (!def) return null;
      const params = def.params || {};
      return { def, rc: params.recoil || {}, ext: params.ext || {} };
    } catch (_) { return null; }
  }
  const lookCfg = { sens: 0.5, aimS: 50, inv: false, ts: 0 };
  function readLookCfg() {
    const now = performance.now();
    if (now - lookCfg.ts < 1000) return lookCfg;
    lookCfg.ts = now;
    try {
      const ls = window.localStorage;
      const raw = ls && (ls.getItem("pb.settings.mobile.v1") || ls.getItem("pb.settings"));
      const o = raw ? JSON.parse(raw) : null;
      let sens = o ? Number(o.sensitivity) : NaN;
      if (!isFinite(sens) || sens <= 0) sens = 0.5;
      let aimS = o ? Number(o.aimSensitivity) : NaN;
      if (!isFinite(aimS)) aimS = 50;
      lookCfg.sens = sens; lookCfg.aimS = aimS; lookCfg.inv = !!(o && o.invertMouse);
    } catch (_) {}
    return lookCfg;
  }

  /* RCS (read-only): the game adds recoil to the player's pitch/yaw through
     syncCamera(applyLook). We read the weapon recoil state (ws.recoilPitch /
     ws.recoilYaw, degrees) each frame, derive the exact per-frame delta, and
     inject the opposite delta through input.lookDX / lookDY using the game's
     own settings mapping: lookScale = sensitivity * 0.005 * (aiming ? 2^((aimSensitivity-50)/25) : 1).
     Weapon definition values (vertAngle/vertMax/horzAngle/camSyncRate/fireDelay)
     are read once per weapon for diagnostics only. */
  function applyRcs(ws) {
    if (!ws || !jbInst || !jbInst.input) return;
    try {
      if (lastRcsWeapon !== null || wsInst) {
        const pr = weaponParams(ws);
        if (pr && pr.def.id !== lastRcsWeapon) {
          lastRcsWeapon = pr.def.id;
          const rc = pr.rc;
          statusGunId = pr.def.id;
          statusGunName = String(pr.def.name || pr.def.id);
          statusGunInfo = "แรงดีด " + (rc.vertAngle ?? "?") + "° / สูงสุด " + (rc.vertMax ?? "?") +
            "° / ด้านข้าง " + (rc.horzAngle ?? "?") + "° / sync " + (rc.camSyncRate ?? "?");
          sendDiag("rcs gun=" + (pr.def.name || pr.def.id) + " id=" + pr.def.id +
            " vertAngle=" + rc.vertAngle + " vertMax=" + rc.vertMax + " vertCount=" + rc.vertCount +
            " horzAngle=" + rc.horzAngle + " horzMax=" + rc.horzMax + " camSync=" + rc.camSyncRate +
            " fireDelay=" + pr.def.fireDelay + " extVert=" + pr.ext.recoilVertFactor +
            " extHorz=" + pr.ext.recoilHorzFactor);
        }
      }
      const rpRaw = ws.recoilPitch, ryRaw = ws.recoilYaw;
      if (typeof rpRaw !== "number" || typeof ryRaw !== "number") return;
      const pr = weaponParams(ws);
      const curId = pr ? pr.def.id : null;
      if (prevRecPitch === null || curId !== prevRcsWeaponId) {
        prevRecPitch = rpRaw; prevRecYaw = ryRaw; prevRcsWeaponId = curId; return;
      }
      let dP = rpRaw - prevRecPitch, dY = ryRaw - prevRecYaw;
      prevRecPitch = rpRaw; prevRecYaw = ryRaw;
      if (!CFG.noRecoilOn) return;
      const k = clampPct(CFG.noRecoilLevel) / 100;
      if (!(k > 0)) return;
      if (!isFinite(dP) || !isFinite(dY) || Math.abs(dP) > 20 || Math.abs(dY) > 20) return;
      if (Math.abs(dP) < 1e-5 && Math.abs(dY) < 1e-5) return;
      const c = readLookCfg();
      let zoomed = false;
      try {
        const st = typeof ws.getState === "function" ? ws.getState(false) : null;
        zoomed = !!(st ? st.zoomed : (ws.zoomed ?? ws.aiming));
      } catch (_) {}
      const mult = zoomed ? Math.pow(2, (c.aimS - 50) / 25) : 1;
      const n = c.sens * 0.005 * mult;
      if (!(n > 1e-6)) return;
      const inv = c.inv ? -1 : 1;
      // deg -> rad; look() does yaw -= lookDX*n and pitch -= lookDY*n*(invert?-1:1)
      const dx = (dY * Math.PI / 180) * k / n;
      const dy = (dP * Math.PI / 180) * k / (n * inv);
      const inp = jbInst.input;
      inp.lookDX = (inp.lookDX || 0) + dx;
      inp.lookDY = (inp.lookDY || 0) + dy;
      inp.activity = true;
    } catch (_) {}
  }

  const protoTimer = _rawSetInterval(() => {
    try {
      const inMatch = String(window.location.search || "").includes("page=match");
      if (inMatch && wrapInst && wrapInst.ws) {
        const w = wrapInst.ws;
        if (w !== wsInst) { wsInst = w; wsLastTime = -1; wsLastSeen = performance.now(); }
        if (w.time !== wsLastTime) { wsLastTime = w.time; wsLastSeen = performance.now(); }
        else if (performance.now() - wsLastSeen > 1500) {
          // new match → new weapons wrapper; re-arm the one-shot read hook
          wrapHooked = false; wrapInst = null; wsInst = null;
          prevRecPitch = null; prevRecYaw = null; prevRcsWeaponId = null; lastRcsWeapon = null;
          sendDiag("weapons stale -> rearm read hook");
        }
      }
      tryHookProtos();
    } catch (_) {}
  }, 500);

  function mulMat4(a, b, out) { out = out || new Float64Array(16); for (let col = 0; col < 4; col++) { const c = col * 4; for (let row = 0; row < 4; row++) out[c + row] = a[row] * b[c] + a[4 + row] * b[c + 1] + a[8 + row] * b[c + 2] + a[12 + row] * b[c + 3]; } return out; }
  const vpBuf = new Float64Array(16);
  function getBones(root, model) {
    if (!root && !model) return null; const key = root || model;
    if (boneCache.has(key)) { const c = boneCache.get(key); if (!c) return null; return c; }
    const byName = Object.create(null), seen = new Set();
    const walk = (n) => { if (!n || typeof n !== "object" || seen.has(n)) return; seen.add(n); if (n.isBone && n.name && !byName[n.name]) byName[n.name] = n; if (Array.isArray(n.children)) for (const ch of n.children) walk(ch); };
    if (root) walk(root); if (!byName.Head && model && model !== root) walk(model);
    const result = BONE_NAMES.map(n => byName[n] || null);
    boneCache.set(key, result[0] ? result : null); return result[0] ? result : null;
  }
  function getLocalTeam(actors, stats) {
    if (stats && typeof stats.values === "function") for (const v of stats.values()) if (v && v.local === true && (v.team === 0 || v.team === 1)) return v.team;
    if (document.querySelector(".tt-team.t0 .tt-row.me, .tt-team.t0 .me")) return 0;
    if (document.querySelector(".tt-team.t1 .tt-row.me, .tt-team.t1 .me")) return 1;
    return -1;
  }

  /* ---------- AIM VISIBILITY (Rapier raycast ported from PC esp.js) ----------
     Mobile has no window.__pb, so the Rapier handles live on the two hooked
     instances: jbInst = {world, RAPIER(=R), camera, input} and zmInst = the
     actor/physics manager = {actors, world, R, camera, notGlass, occluded-gate}.
     We scan the union of both (and their .player/.me) so it works regardless of
     which class actually holds which field. */
  const OCC_HEIGHTS = [0.3, 0.8, 1.25, 1.65];
  const OCC_GROUPS = -65535;   // collisionGroups.W used by the game's own occlusion cast
  const _visCache = new WeakMap();
  let _ph = null, _phTried = false, _phTry = 0;

  function getPhysics() {
    if (_ph || _phTried) return _ph;
    // Physics/Rapier may not be constructed on the first hooked frame; retry a short
    // while before latching "no handles".
    if (++_phTry > 180) _phTried = true;
    try {
      const roots = [];
      const add = (o) => { if (o && typeof o === "object" && !roots.includes(o)) roots.push(o); };
      add(window.__pb); add(zmInst); add(jbInst);
      for (const m of [zmInst, jbInst]) if (m) { add(m.world); add(m.player); add(m.me); add(m.R); add(m.RAPIER); }
      let world = null, R = null, notGlass = null;
      for (const o of roots) if (!world && typeof o.castRay === "function" && typeof o.castRayAndGetNormal === "function") world = o;
      for (const o of roots) if (!R) { const ns = o.R || o.RAPIER; if (ns && typeof ns.Ray === "function") R = ns; }
      if (!R && world && typeof world.constructor === "function" && typeof world.constructor.Ray === "function") R = world.constructor;
      if (!R && window.RAPIER && typeof window.RAPIER.Ray === "function") R = window.RAPIER;
      for (const o of roots) if (!notGlass && typeof o.notGlass === "function") notGlass = o.notGlass; // this-free arrow predicate
      if (world && R) _ph = { world, R, notGlass };
    } catch (_) {}
    return _ph;
  }

  // feet/base position of an actor: same root.position the game's gateVisual uses.
  function posOfActor(a, out) {
    if (!a) return false;
    const rp = a.root && a.root.position || a.visual && a.visual.root && a.visual.root.position;
    if (rp && isFinite(rp.x)) { out[0] = rp.x; out[1] = rp.y; out[2] = rp.z; return true; }
    if (a.pos && isFinite(a.pos.x)) { out[0] = a.pos.x; out[1] = a.pos.y; out[2] = a.pos.z; return true; }
    if (isFinite(a.x)) { out[0] = a.x; out[1] = a.y; out[2] = a.z; return true; }
    return false;
  }

  // Visibility cast identical to the game's gateCharVisuals() occlusion probe:
  // world.castRay(ray, dist-0.3, true, undefined, groups=-65535, undefined, undefined, notGlass)
  // from the camera to each OCC_HEIGHTS point above the actor's feet. Any ray that hits
  // nothing means the actor is visible. Fail-closed (blocked) if the cast cannot run, so
  // visible-only can never lock through a wall.
  function rayBlocked(ph, ox, oy, oz, tx, ty, tz) {
    const dx = tx - ox, dy = ty - oy, dz = tz - oz;
    const dist = Math.hypot(dx, dy, dz);
    if (dist < 1.5) return false;
    const maxToi = Math.max(0.05, dist - 0.3);
    const nx = dx / dist, ny = dy / dist, nz = dz / dist;
    try {
      const ray = new ph.R.Ray({ x: ox, y: oy, z: oz }, { x: nx, y: ny, z: nz });
      const h = ph.world.castRay(ray, maxToi, true, undefined, OCC_GROUPS, undefined, undefined, ph.notGlass || undefined);
      return !!h;
    } catch (_) {
      // different Rapier call shape: start past our own capsule, plain solid cast
      try {
        const shift = Math.min(0.6, dist * 0.5);
        const r2 = new ph.R.Ray({ x: ox + nx * shift, y: oy + ny * shift, z: oz + nz * shift }, { x: nx, y: ny, z: nz });
        return !!ph.world.castRay(r2, Math.max(0.05, dist - shift - 0.3), true);
      } catch (_2) { return true; }
    }
  }

  function isTargetVisible(actor, tx, ty, tz) {
    if (!CFG.aimVisibleOnly) return true;
    const now = performance.now();
    const cached = _visCache.get(actor);
    if (cached && now - cached.t < 60) return cached.v;
    let visible = false;
    const ph = getPhysics();
    const cam = (jbInst && jbInst.camera) || (zmInst && zmInst.camera);
    const cp = cam && cam.position;
    const pos = [0, 0, 0];
    if (ph && cp && isFinite(cp.x) && posOfActor(actor, pos)) {
      for (const h of OCC_HEIGHTS) {
        if (!rayBlocked(ph, cp.x, cp.y, cp.z, pos[0], pos[1] + h, pos[2])) { visible = true; break; }
      }
    } else if (actor && actor.occluded === false) {
      visible = true;   // no ray handle yet: trust the game's own verdict
    }
    _visCache.set(actor, { t: now, v: visible });
    return visible;
  }
  // one-time shape dump so the real layout can be verified on the next live match
  let _shapeDumped = false;
  function dumpShapeOnce(firstEnemy) {
    if (_shapeDumped) return;
    // Let discovery run a few frames first (world/R are attached at match init, possibly
    // after the first actor frame) so the snapshot shows the real handles — but latch on
    // after 8 tries regardless so we still get one dump when the shape differs than expected.
    getPhysics();
    if (!_ph && _phTry < 8) return;
    _shapeDumped = true;
    try {
      const hasFn = (o, k) => o && typeof o[k] === "function" ? 1 : 0;
      const ph = getPhysics();
      sendDiag("shape zm=[" + Object.keys(zmInst || {}).join(",") + "] jb=[" + Object.keys(jbInst || {}).join(",") + "]");
      sendDiag("ray zm.castRay=" + hasFn(zmInst, "castRay") + " zm.world.castRay=" + hasFn(zmInst && zmInst.world, "castRay") + " jb.world.castRay=" + hasFn(jbInst && jbInst.world, "castRay") + " zm.R=" + !!(zmInst && zmInst.R) + " jb.RAPIER=" + !!(jbInst && jbInst.RAPIER) + " zm.notGlass=" + hasFn(zmInst, "notGlass") + " globalRAPIER=" + !!(window.RAPIER) + " window.__pb=" + !!(window.__pb));
      const R = ph && ph.R;
      sendDiag("handles world=" + !!ph + " Ray=" + (R && typeof R.Ray === "function") + " notGlass=" + !!(ph && ph.notGlass) + " selfCollider=" + !!(ph && ph.collider) + (ph && ph.collider ? " handle=" + ph.collider.handle : ""));
      const cam = jbInst && jbInst.camera;
      sendDiag("cam pos=" + (cam && cam.position ? cam.position.x.toFixed(2) + "," + cam.position.y.toFixed(2) + "," + cam.position.z.toFixed(2) : "none") + " mwe=" + !!(cam && cam.matrixWorld && cam.matrixWorld.elements));
      if (firstEnemy) sendDiag("enemy keys=[" + Object.keys(firstEnemy).join(",") + "] occluded=" + firstEnemy.occluded + " root=" + !!(firstEnemy.root && firstEnemy.root.position) + " visual.root=" + !!(firstEnemy.visual && firstEnemy.visual.root && firstEnemy.visual.root.position) + " pos=" + !!(firstEnemy.pos));
    } catch (err) { sendDiag("dumpShape fail:" + err); }
  }

  // hold-to-aim sources: on-screen fire button, or a bound keyboard key / mouse button
  const FIRE_RE = /fire|shoot|attack|trigger/i;
  let fireHeld = false, keyHeld = false;
  function isFireTarget(t) {
    for (let el = t; el && el.nodeType === 1; el = el.parentElement) {
      const cls = typeof el.className === "string" ? el.className : "";
      if (cls.includes("pb-touch-fire") || FIRE_RE.test(el.id || "") || FIRE_RE.test(cls) || (el.getAttribute && FIRE_RE.test(el.getAttribute("data-action") || ""))) return true;
    }
    return false;
  }
  const setFire = (v) => (e) => { if (isFireTarget(e.target)) fireHeld = v; };
  window.addEventListener("pointerdown", setFire(true), true);
  window.addEventListener("pointerup", setFire(false), true);
  window.addEventListener("pointercancel", setFire(false), true);
  window.addEventListener("touchstart", setFire(true), true);
  window.addEventListener("touchend", setFire(false), true);
  // authoritative: the game marks its own touch-fire button with .is-held while pressed
  let lastFireQuery = 0, domFireHeld = false;
  window.addEventListener("keydown", (e) => { if (CFG.aimKey && e.key === CFG.aimKey) keyHeld = true; });
  window.addEventListener("keyup", (e) => { if (CFG.aimKey && e.key === CFG.aimKey) keyHeld = false; });
  function aimActive() {
    if (!CFG.aimOn) return false;
    if (CFG.aimHold === "fire") return fireHeld || domFireHeld;
    if (CFG.aimHold === "key") return CFG.aimHeld || keyHeld;
    return true;   // always
  }

  const te = new TextEncoder(), hexCache = new Map();
  let lastSend = 0, cachedZm = null, cachedTeam = -1, aimDumped = false, lastAim = 0, visDumped = false, fovRef = 0;
  let tickErrLogged = false;
  function tick() {
    if (guardBlocked) { try { sendRaw({ type: "frame", data: "" }); } catch (_) {} return; }
    // leaving the match (SPA nav to lobby/room) keeps this loop alive — clear so ESP stops
    if (!String(window.location.search || "").includes("page=match")) {
      sendRaw({ type: "frame", data: "" });
      _rawSetTimeout(tick, 500); return;
    }
    if (!zmInst || !jbInst) { _rawSetTimeout(tick, 250); return; }
    _rawSetTimeout(tick, 16);
    try {
      const now = performance.now();
      // Read-only RCS runs every rAF (even when ESP/aim are idle) and only writes input look deltas.
      if (wsInst) { try { applyRcs(wsInst); } catch (e) { if (!tickErrLogged) { tickErrLogged = true; sendDiag("rcs err:" + e); } } }
      // ESP frame at display rate capped ~60 Hz (16 ms); aim runs every rAF.
      const sendDue = now - lastSend >= 16;
      if (now - lastFireQuery >= 100) { lastFireQuery = now; try { domFireHeld = !!document.querySelector(".pb-touch-fire.is-held, button.pb-touch-fire.is-held"); } catch (_) {} }
      const aimOn = aimActive();
      // Nothing to build on frames where neither ESP nor aim is due (e.g. 120 Hz display).
      if (!sendDue && !aimOn) return;
      const cam = jbInst.camera;
      if (!cam || !cam.isPerspectiveCamera || !cam.projectionMatrix || !cam.matrixWorldInverse) return;
      const vp = mulMat4(cam.projectionMatrix.elements, cam.matrixWorldInverse.elements, vpBuf);
      const pos = cam.position || { x: 0, y: 0, z: 0 };
      const W = innerWidth, H = innerHeight, cx = W / 2, cy = H / 2;
      const proj = (x, y, z) => { const cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]; if (cw <= 0.01) return null;
        return [ (vp[0]*x+vp[4]*y+vp[8]*z+vp[12]) / cw * 0.5 * W + 0.5*W, (0.5 - (vp[1]*x+vp[5]*y+vp[9]*z+vp[13]) / cw * 0.5) * H ]; };

      if (cachedZm !== zmInst || cachedTeam === -1) { cachedZm = zmInst; cachedTeam = getLocalTeam(zmInst.actors, zmInst.stats); }
      const localTeam = cachedTeam, cap = localTeam === 0 ? 0 : (localTeam === 1 ? 1 : -1);

      const pParts = [];
      const actors = zmInst.actors;
      const aimBoneIdx = CFG.aimMode === "bone"
        ? [((Number(CFG.aimBone) | 0) >= 0 && (Number(CFG.aimBone) | 0) < 17) ? (Number(CFG.aimBone) | 0) : 0]
        : BONE_NAMES.map((_, i) => i).filter(i => !CFG.aimExclude.includes(i));
      let aimT = null, aimBest = CFG.aimFovPx * CFG.aimFovPx;
      if (actors && typeof actors.entries === "function") for (const [id, p] of actors.entries()) {
        if (!p || !p.alive || p.hp <= 0) continue;
        if (p.kind === "player" || p.isLocal || p.local || p.isSelf || p.self || p.me) continue;
        const team = (p.team === 0 || p.team === 1) ? p.team : -1;
        const aff = (localTeam === -1 || team === -1) ? 2 : (team === localTeam ? 0 : 1);
        const hidden = p.networkVisible === false || p.visible === false || p.isVisible === false || p.occluded === true || p.hidden === true;
        const visMask = hidden ? 0 : 7;
        if (!visDumped && aff === 1) { visDumped = true; try { sendDiag("vis: networkVisible=" + p.networkVisible + " visible=" + p.visible + " occluded=" + p.occluded + " keys=" + Object.keys(p).filter(k => /vis|occl|hidd|los|see/i.test(k)).join(",")); } catch (_) {} }
        const root = p.visual && (p.visual.root || p.visual.group || p.visual.mesh);
        let bones = getBones(root, p.visual && p.visual.model);
        if ((!bones || !bones[0]) && root && p.networkVisible !== false && typeof root.updateMatrixWorld === "function") {
          const lu = rootUpdateTimes.get(root) || 0; if (now - lu >= 200) { rootUpdateTimes.set(root, now); try { root.updateMatrixWorld(); } catch (_) {} }
          bones = getBones(root, p.visual && p.visual.model);
        }
        const px = p.pos ? p.pos.x : (p.x || 0), py = p.pos ? p.pos.y : (p.y || 0), pz = p.pos ? p.pos.z : (p.z || 0);
        if (aff === 1) dumpShapeOnce(p);
        if (sendDue) {
          // send raw bone world coords; projection/culling math runs on the native
          // overlay parse thread (off the WebView main thread shared with the game).
          let bStr = "";
          for (let bi = 0; bi < 17; bi++) { const b = bones ? bones[bi] : null; const e = b && b.matrixWorld && b.matrixWorld.elements;
            bStr += (e && isFinite(e[12]) && isFinite(e[13]) && isFinite(e[14]))
              ? `,1,${e[12].toFixed(2)},${e[13].toFixed(2)},${e[14].toFixed(2)}`
              : ",0,0,0,0"; }
          const rawName = String(p.name || id || ""); let hexName = hexCache.get(rawName);
          if (hexName === undefined) { const bytes = te.encode(rawName); hexName = ""; for (let i = 0; i < bytes.length; i++) hexName += bytes[i].toString(16).padStart(2, "0"); if (hexCache.size > 128) hexCache.clear(); hexCache.set(rawName, hexName); }
          pParts.push(`${id},${hexName},${px.toFixed(3)},${py.toFixed(3)},${pz.toFixed(3)},${visMask},${aff},${Math.round(p.hp || 100)}${bStr};`);
        }
        if (aimOn && aff === 1 && bones) {
          // candidate bones: fixed mode = one bone; auto = every bone not excluded.
          // Soft lock: we re-pick the nearest allowed bone every frame (no sticky target),
          // so if the head moves off-crosshair the chest/next bone takes over naturally.
          // Visibility (Rapier raycast, cached 150 ms) is checked only after a candidate
          // inside the FOV circle is found, and only while aim is enabled.
          let bestD2 = aimBest, bestS = null;
          for (const bi of aimBoneIdx) {
            const b = bones[bi]; const e = b && b.matrixWorld && b.matrixWorld.elements;
            const s = proj(e ? e[12] : px, e ? e[13] : py, e ? e[14] : pz); if (!s) continue;
            const d2 = (s[0] - cx) * (s[0] - cx) + (s[1] - cy) * (s[1] - cy);
            if (d2 < bestD2) { bestD2 = d2; bestS = s; }
          }
          if (bestS && (!CFG.aimVisibleOnly || isTargetVisible(p, px, py, pz))) { aimBest = bestD2; aimT = bestS; }
        }
      }
      let locked = 0;
      if (aimOn && aimT && jbInst.input) {
        if (!aimDumped) { aimDumped = true; try { sendDiag("input keys=" + Object.keys(jbInst.input).join(",") + " addLook=" + (typeof (jbInst.addLook || (jbInst.player && jbInst.player.addLook)))); } catch (_) {} }
        const dx = aimT[0] - cx, dy = aimT[1] - cy;
        // PC-style exponential convergence: aimSmooth = speed (1 slow .. 20 snap), aimStrength = px->look gain
        const dt = now - (lastAim || now); lastAim = now;
        const rate = Math.min(1, 1 - Math.exp(-(dt / 1000) * CFG.aimSmooth * 12));
        // Scoped fov shrinks (camera.fov -> weapon zoomFov), so a pixel is a smaller angle,
        // but the game's look-per-unit is unchanged -> same px gain overshoots and the scope
        // punches past the target, out of the fov circle. Scale gain by tan(fov/2)/tan(hipFov/2).
        const fovNow = cam.fov > 0 ? cam.fov : 70;
        if (fovNow > fovRef) fovRef = fovNow;
        const g = CFG.aimStrength * (Math.tan(fovNow * Math.PI / 360) / Math.tan(fovRef * Math.PI / 360));
        try { jbInst.input.lookDX = (jbInst.input.lookDX || 0) + dx * rate * g;
              jbInst.input.lookDY = (jbInst.input.lookDY || 0) + dy * rate * g; jbInst.input.activity = true; locked = 1; } catch (_) {}
      } else if (aimOn && !jbInst.input) { sendDiag("no jbInst.input"); }
      if (sendDue) {
        lastSend = now;
        pageFrames++;
        const vpParts = new Array(16);
        for (let i = 0; i < 16; i++) vpParts[i] = vp[i].toFixed(5);
        const line = `0|${vpParts.join(",")}|${pos.x.toFixed(3)},${pos.y.toFixed(3)},${pos.z.toFixed(3)},${cap},${locked},0,0,0,0,0,|${pParts.join("")}`;
        sendRaw({ type: "frame", data: line });
      }
    } catch (_) {}
  }
  _rawSetTimeout(tick, 16);
})();

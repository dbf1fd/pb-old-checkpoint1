// ==UserScript==
// @name         YORUR5R5 Mobile
// @namespace    https://shootingpoint.xyz/
// @version      2.2
// @description  ESP + aim assist for shootingpoint.xyz (iOS Safari / Userscripts)
// @match        *://shootingpoint.xyz/*
// @run-at       document-start
// @grant        none
// ==/UserScript==
(() => {
  "use strict";
  /* PBStealth mobile reader — ported from PB Mobile's proven page.js (same pb.attest
     one-shot self-restoring discovery, same frame format), plus a CFG listener and a
     self-contained aim that writes the game's own look input. No CDP, no game-file edits. */

  function sendDiag(msg) { try { window.postMessage({ __pb: 1, type: "diag", data: String(msg) }, "*"); } catch (_) {} }

  // 1. crisp/low res before the game reads localStorage (perf + stable canvas buffer)
  try {
    const ls = window.localStorage; if (ls) {
      const key = "pb.settings.mobile.v1"; let obj = {};
      try { const raw = ls.getItem(key); if (raw) obj = JSON.parse(raw) || {}; } catch (_) { obj = {}; }
      let changed = false; const tuned = ls.getItem("pb.res_tuned_v3");
      if (!obj.resolutionScale || obj.resolutionScale === "auto" || (!tuned && (obj.resolutionScale === "100" || obj.resolutionScale === "75"))) { obj.resolutionScale = "50"; changed = true; }
      if (!obj.quality || obj.quality === "auto" || (!tuned && obj.quality === "medio")) { obj.quality = "baixo"; changed = true; }
      if (!tuned) { obj.fpsCap = 60; obj.mapShadows = false; obj.showBlood = false; obj.bulletMarks = false; obj.impactSmoke = false; obj.killCam = false; changed = true; ls.setItem("pb.res_tuned_v3", "1"); }
      if (changed) ls.setItem(key, JSON.stringify(obj));
    }
  } catch (e) {}

  if (!String(window.location.search || "").includes("page=match")) {
    // fresh non-match load (e.g. match ended → room): tell the app to clear stale ESP
    window.postMessage({ __pb: 1, type: "frame", data: "" }, "*");
    return;
  }

  // config pushed down by the app (content.js → window.__pb_cfg)
  const CFG = {
    espOn: true, box: true, skeleton: true, name: true, hp: true,
    aimOn: false, aimFovPx: 240, aimSmooth: 8, aimStrength: 1.0,   // smooth=1..20 speed, strength=px->look gain
    aimMode: "auto",            // "auto" = nearest allowed bone, soft (no sticky target); "bone" = fixed bone
    aimBone: 0,                 // bone index used when aimMode === "bone"
    aimVisibleOnly: true,       // don't lock through walls (skip networkVisible=false)
    aimExclude: [],             // bone indices never auto-locked
    aimHold: "always",          // "always" | "fire" | "key"
    aimKey: "", aimHeld: false  // "key" mode: app forwards physical-key hold state via aimHeld
  };
  window.addEventListener("message", (e) => {
    if (e.source !== window || !e.data || !e.data.__pb_cfg) return;
    const d = e.data.data || {}; for (const k in CFG) if (k in d) CFG[k] = d[k];
  });

  // 2. one-shot prototype hook on pb.attest to capture live instances, then self-restore
  let zmInst = null, jbInst = null, zmHooked = false, jbHooked = false;
  const boneCache = new WeakMap(), rootUpdateTimes = new WeakMap();
  const BONE_NAMES = ["Head","Spine3","Pelvis","Neck","Spine2","L_UpperArm","L_Forearm","L_Hand","R_UpperArm","R_Forearm","R_Hand","L_Thigh","L_Calf","L_Foot","R_Thigh","R_Calf","R_Foot"];
  function tryHookProtos() {
    try {
      if (zmHooked && jbHooked) return true;
      const attest = window[Symbol.for("pb.attest")];
      if (!attest || typeof attest.entries !== "function") return false;
      for (const [k, mod] of attest.entries()) {
        if (!/main/i.test(String(k)) || !mod) continue;
        for (const val of Object.values(mod)) {
          if (!val || typeof val !== "function" || !val.prototype) continue;
          const p = val.prototype;
          if (!zmHooked && typeof p.addActor === "function" && typeof p.update === "function") {
            zmHooked = true; const o = p.update;
            p.update = function () { zmInst = this; p.update = o; return o.apply(this, arguments); };
          }
          if (!jbHooked && typeof p.updateCamera === "function") {
            jbHooked = true; const oc = p.updateCamera;
            p.updateCamera = function () { jbInst = this; p.updateCamera = oc; return oc.apply(this, arguments); };
          }
        }
      }
      return zmHooked && jbHooked;
    } catch (_) { return false; }
  }
  const protoTimer = setInterval(() => { if (tryHookProtos()) clearInterval(protoTimer); }, 250);

  function mulMat4(a, b) { const out = new Array(16); for (let col = 0; col < 4; col++) { const c = col * 4; for (let row = 0; row < 4; row++) out[c + row] = a[row] * b[c] + a[4 + row] * b[c + 1] + a[8 + row] * b[c + 2] + a[12 + row] * b[c + 3]; } return out; }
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
  const _visCache = new WeakMap();
  let _ph = null, _phTried = false, _phTry = 0, _rayMode = 0; // 0 untested, 1 filtered(excludeCollider+predicate), 2 predicate-only, 4 plain solid, 3 broken

  function getPhysics() {
    if (_ph || _phTried) return _ph;
    // Physics/Rapier may not be constructed on the first hooked frame — retry a short
    // while before permanently latching "no handles" (so we don't strand the aim on
    // the distance heuristic). Each scan is a few array lookups, so retrying is cheap.
    if (++_phTry > 180) _phTried = true;
    try {
      const roots = [];
      const add = (o) => { if (o && typeof o === "object" && !roots.includes(o)) roots.push(o); };
      add(window.__pb); add(zmInst); add(jbInst);
      for (const m of [zmInst, jbInst]) if (m) { add(m.world); add(m.player); add(m.me); add(m.R); add(m.RAPIER); }
      let world = null, R = null, notGlass = null, collider = null;
      for (const o of roots) if (!world && typeof o.castRay === "function" && typeof o.castRayAndGetNormal === "function") world = o;
      for (const o of roots) if (!R) { const ns = o.R || o.RAPIER; if (ns && typeof ns.Ray === "function") R = ns; }
      if (!R && world && typeof world.constructor === "function" && typeof world.constructor.Ray === "function") R = world.constructor;
      if (!R && window.RAPIER && typeof window.RAPIER.Ray === "function") R = window.RAPIER;
      for (const o of roots) if (!notGlass && typeof o.notGlass === "function") notGlass = o.notGlass; // notGlass is a this-free arrow predicate
      collider = (zmInst && zmInst.player && zmInst.player.collider) || (jbInst && jbInst.player && jbInst.player.collider) || (zmInst && zmInst.me && zmInst.me.player && zmInst.me.player.collider) || (jbInst && jbInst.me && jbInst.me.player && jbInst.me.player.collider) || null;
      if (world && R) _ph = { world, R, notGlass, collider };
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

  // true = blocked | false = clear | null = could not probe. Mirrors PC rayBlocked
  // arg order + thresholds so we inherit its proven behavior in the same engine.
  function rayBlocked(ph, ox, oy, oz, tx, ty, tz) {
    const dist = Math.hypot(tx - ox, ty - oy, tz - oz);
    if (dist < 0.05) return false;
    const ndx = (tx - ox) / dist, ndy = (ty - oy) / dist, ndz = (tz - oz) / dist;
    const maxToi = Math.max(0.05, dist - 0.4); // stop short of the body so the target isn't its own blocker
    const mk = () => new ph.R.Ray({ x: ox, y: oy, z: oz }, { x: ndx, y: ndy, z: ndz });
    const toi = (hit) => (hit ? (hit.timeOfImpact ?? hit.toi ?? 0) : Infinity);
    if (_rayMode === 1) { try { const h = ph.world.castRay(mk(), maxToi, true, undefined, undefined, ph.collider, undefined, ph.notGlass); return h ? toi(h) > 0.5 : false; } catch (_) { _rayMode = 0; } }
    else if (_rayMode === 2) { try { const h = ph.world.castRay(mk(), maxToi, true, undefined, undefined, undefined, undefined, ph.notGlass); return h ? toi(h) > 0.2 : false; } catch (_) { _rayMode = 3; return null; } }
    else if (_rayMode === 4) { try { const h = ph.world.castRay(mk(), maxToi, true); return h ? toi(h) > 0.2 : false; } catch (_) { _rayMode = 3; return null; } }
    else if (_rayMode === 3) return null;
    // one-time probe of the call shape, then recurse with the chosen mode
    if (ph.collider && ph.notGlass) { try { ph.world.castRay(mk(), maxToi, true, undefined, undefined, ph.collider, undefined, ph.notGlass); _rayMode = 1; return rayBlocked(ph, ox, oy, oz, tx, ty, tz); } catch (_) {} }
    if (ph.notGlass) { try { ph.world.castRay(mk(), maxToi, true, undefined, undefined, undefined, undefined, ph.notGlass); _rayMode = 2; return rayBlocked(ph, ox, oy, oz, tx, ty, tz); } catch (_) {} }
    _rayMode = 4; return rayBlocked(ph, ox, oy, oz, tx, ty, tz);
  }

  function isTargetVisible(actor, tx, ty, tz) {
    if (!CFG.aimVisibleOnly) return true;
    const now = performance.now();
    const cached = _visCache.get(actor);
    if (cached && now - cached.t < 150) return cached.v;

    // The game computes actor.occluded itself (gateVisual, every 4 frames) with the
    // correct collision groups + notGlass predicate — trusting it is the most faithful
    // and cheapest signal, so a positive "occluded" short-circuits to not-visible.
    if (actor && actor.occluded === true) { _visCache.set(actor, { t: now, v: false }); return false; }

    let visible;
    const ph = getPhysics();
    const cam = jbInst && jbInst.camera;
    const e = cam && (cam.matrixWorld && cam.matrixWorld.elements);
    const cp = cam && cam.position;
    let ox = NaN, oy = NaN, oz = NaN;
    if (cp && isFinite(cp.x)) { ox = cp.x; oy = cp.y; oz = cp.z; }
    else if (e) { ox = e[12]; oy = e[13]; oz = e[14]; }

    if (ph && isFinite(ox)) {
      const pos = [0, 0, 0];
      const havePos = posOfActor(actor, pos);
      if (havePos && Math.hypot(pos[0] - ox, pos[1] - oy, pos[2] - oz) < 1.5) visible = true;
      else {
        // clear along at least one ray = seen. Probe the aim point + (when known) the
        // body column at the game's OCC_HEIGHTS above the actor's feet.
        const targets = havePos
          ? [[pos[0], ty, pos[2]]].concat(OCC_HEIGHTS.map(h => [pos[0], pos[1] + h, pos[2]]))
          : [[tx, ty, tz]];
        let checked = 0, clear = 0;
        for (const t of targets) {
          const b = rayBlocked(ph, ox, oy, oz, t[0], t[1], t[2]);
          if (b === null) continue; checked++; if (!b) { clear++; break; }
        }
        visible = checked > 0 && clear > 0;
      }
    } else if (actor && actor.occluded === false) {
      visible = true; // no ray handle yet: trust the game's clear verdict
    } else {
      // no ray handle AND occluded undefined (fresh/unculled actor): fail-closed for far,
      // allow only very-near targets so we never lock through a wall.
      const d = isFinite(ox) ? Math.hypot(tx - ox, ty - oy, tz - oz) : 999;
      visible = d < 2.5;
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
      sendDiag("cam pos=" + (cam && cam.position ? cam.position.x.toFixed(2) + "," + cam.position.y.toFixed(2) + "," + cam.position.z.toFixed(2) : "none") + " mwe=" + !!(cam && cam.matrixWorld && cam.matrixWorld.elements) + " rayMode=" + _rayMode);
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
  function tick() {
    // leaving the match (SPA nav to lobby/room) keeps this loop alive — clear so ESP stops
    if (!String(window.location.search || "").includes("page=match")) {
      window.postMessage({ __pb: 1, type: "frame", data: "" }, "*");
      setTimeout(tick, 500); return;
    }
    if (!zmInst || !jbInst) { setTimeout(tick, 250); return; }
    requestAnimationFrame(tick);
    try {
      const now = performance.now();
      // Aim runs every rAF; the ESP frame is built/sent at ~30 Hz (halves bridge + overlay cost).
      const sendDue = now - lastSend >= 33;
      let vpStr = null;
      if (now - lastFireQuery >= 100) { lastFireQuery = now; try { domFireHeld = !!document.querySelector(".pb-touch-fire.is-held, button.pb-touch-fire.is-held"); } catch (_) {} }
      const cam = jbInst.camera;
      if (!cam || !cam.isPerspectiveCamera || !cam.projectionMatrix || !cam.matrixWorldInverse) return;
      const vp = mulMat4(cam.projectionMatrix.elements, cam.matrixWorldInverse.elements);
      if (sendDue) { vpStr = new Array(16); for (let i = 0; i < 16; i++) vpStr[i] = vp[i].toFixed(5); }
      const pos = cam.position || { x: 0, y: 0, z: 0 };
      const W = innerWidth, H = innerHeight, cx = W / 2, cy = H / 2;
      const proj = (x, y, z) => { const cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]; if (cw <= 0.01) return null;
        return [ (vp[0]*x+vp[4]*y+vp[8]*z+vp[12]) / cw * 0.5 * W + 0.5*W, (0.5 - (vp[1]*x+vp[5]*y+vp[9]*z+vp[13]) / cw * 0.5) * H ]; };

      if (cachedZm !== zmInst || cachedTeam === -1) { cachedZm = zmInst; cachedTeam = getLocalTeam(zmInst.actors, zmInst.stats); }
      const localTeam = cachedTeam, cap = localTeam === 0 ? 0 : (localTeam === 1 ? 1 : -1);

      const pParts = [];
      const actors = zmInst.actors;
      const aimOn = aimActive();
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
          let bStr = "";
          for (let bi = 0; bi < 17; bi++) { const b = bones ? bones[bi] : null; const e = b && b.matrixWorld && b.matrixWorld.elements;
            bStr += (e && isFinite(e[12])) ? `,1,${e[12].toFixed(2)},${e[13].toFixed(2)},${e[14].toFixed(2)}` : ",0,0,0,0"; }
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
          let idxs;
          if (CFG.aimMode === "bone") { const h = Number(CFG.aimBone) | 0; idxs = [(h >= 0 && h < 17) ? h : 0]; }
          else idxs = BONE_NAMES.map((_, i) => i).filter(i => !CFG.aimExclude.includes(i));
          let bestD2 = aimBest, bestS = null;
          for (const bi of idxs) {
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
        const line = `0|${vpStr.join(",")}|${pos.x.toFixed(3)},${pos.y.toFixed(3)},${pos.z.toFixed(3)},${cap},${locked},0,0,0,0,0,|${pParts.join("")}`;
        window.postMessage({ __pb: 1, type: "frame", data: line }, "*");
      }
    } catch (_) {}
  }
  requestAnimationFrame(tick);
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

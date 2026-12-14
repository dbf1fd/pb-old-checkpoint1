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
  let lastSend = 0, cachedZm = null, cachedTeam = -1, aimDumped = false, lastAim = 0, visDumped = false;
  function tick() {
    // leaving the match (SPA nav to lobby/room) keeps this loop alive — clear so ESP stops
    if (!String(window.location.search || "").includes("page=match")) {
      window.postMessage({ __pb: 1, type: "frame", data: "" }, "*");
      setTimeout(tick, 500); return;
    }
    if (!zmInst || !jbInst) { setTimeout(tick, 250); return; }
    requestAnimationFrame(tick);
    try {
      const now = performance.now(); if (now - lastSend < 16) return; lastSend = now;
      if (now - lastFireQuery >= 100) { lastFireQuery = now; try { domFireHeld = !!document.querySelector(".pb-touch-fire.is-held, button.pb-touch-fire.is-held"); } catch (_) {} }
      const cam = jbInst.camera;
      if (!cam || !cam.isPerspectiveCamera || !cam.projectionMatrix || !cam.matrixWorldInverse) return;
      const vp = mulMat4(cam.projectionMatrix.elements, cam.matrixWorldInverse.elements);
      const vpStr = new Array(16); for (let i = 0; i < 16; i++) vpStr[i] = vp[i].toFixed(5);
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
        let bStr = "";
        for (let bi = 0; bi < 17; bi++) { const b = bones ? bones[bi] : null; const e = b && b.matrixWorld && b.matrixWorld.elements;
          bStr += (e && isFinite(e[12])) ? `,1,${e[12].toFixed(2)},${e[13].toFixed(2)},${e[14].toFixed(2)}` : ",0,0,0,0"; }
        const px = p.pos ? p.pos.x : (p.x || 0), py = p.pos ? p.pos.y : (p.y || 0), pz = p.pos ? p.pos.z : (p.z || 0);
        const rawName = String(p.name || id || ""); let hexName = hexCache.get(rawName);
        if (hexName === undefined) { const bytes = te.encode(rawName); hexName = ""; for (let i = 0; i < bytes.length; i++) hexName += bytes[i].toString(16).padStart(2, "0"); if (hexCache.size > 128) hexCache.clear(); hexCache.set(rawName, hexName); }
        pParts.push(`${id},${hexName},${px.toFixed(3)},${py.toFixed(3)},${pz.toFixed(3)},${visMask},${aff},${Math.round(p.hp || 100)}${bStr};`);
        if (aimOn && aff === 1 && bones && (!CFG.aimVisibleOnly || visMask !== 0)) {
          // candidate bones: fixed mode = one bone; auto = every bone not excluded.
          // Soft lock: we re-pick the nearest allowed bone every frame (no sticky target),
          // so if the head moves off-crosshair the chest/next bone takes over naturally.
          let idxs;
          if (CFG.aimMode === "bone") { const h = Number(CFG.aimBone) | 0; idxs = [(h >= 0 && h < 17) ? h : 0]; }
          else idxs = BONE_NAMES.map((_, i) => i).filter(i => !CFG.aimExclude.includes(i));
          for (const bi of idxs) {
            const b = bones[bi]; const e = b && b.matrixWorld && b.matrixWorld.elements;
            const s = proj(e ? e[12] : px, e ? e[13] : py, e ? e[14] : pz); if (!s) continue;
            const d2 = (s[0] - cx) * (s[0] - cx) + (s[1] - cy) * (s[1] - cy);
            if (d2 < aimBest) { aimBest = d2; aimT = s; }
          }
        }
      }
      let locked = 0;
      if (aimOn && aimT && jbInst.input) {
        if (!aimDumped) { aimDumped = true; try { sendDiag("input keys=" + Object.keys(jbInst.input).join(",") + " addLook=" + (typeof (jbInst.addLook || (jbInst.player && jbInst.player.addLook)))); } catch (_) {} }
        const dx = aimT[0] - cx, dy = aimT[1] - cy;
        // PC-style exponential convergence: aimSmooth = speed (1 slow .. 20 snap), aimStrength = px->look gain
        const dt = now - (lastAim || now); lastAim = now;
        const rate = Math.min(1, 1 - Math.exp(-(dt / 1000) * CFG.aimSmooth * 5));
        const g = CFG.aimStrength;
        try { jbInst.input.lookDX = (jbInst.input.lookDX || 0) + dx * rate * g;
              jbInst.input.lookDY = (jbInst.input.lookDY || 0) + dy * rate * g; jbInst.input.activity = true; locked = 1; } catch (_) {}
      } else if (aimOn && !jbInst.input) { sendDiag("no jbInst.input"); }
      const line = `0|${vpStr.join(",")}|${pos.x.toFixed(3)},${pos.y.toFixed(3)},${pos.z.toFixed(3)},${cap},${locked},0,0,0,0,0,|${pParts.join("")}`;
      window.postMessage({ __pb: 1, type: "frame", data: line }, "*");
    } catch (_) {}
  }
  requestAnimationFrame(tick);
})();

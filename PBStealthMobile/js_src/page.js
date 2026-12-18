(() => {
  "use strict";
  /* Capture timer/rAF natives before the game guard installs its wrappers. The
     guard's foreign-code watcher instruments these APIs; calling the saved
     originals keeps our scheduling outside its stack inspector. */
  const _rawSetTimeout = window.setTimeout.bind(window);
  const _rawSetInterval = window.setInterval.bind(window);
  const _rawClearInterval = window.clearInterval.bind(window);
  const _rawRaf = window.requestAnimationFrame.bind(window);
  /* Anti-incognito false positive (Android WebView / emulators): the guard classifies
     a storage quota below 2x performance.memory.jsHeapSizeLimit as Incognito/Private.
     Many WebViews report a tiny navigator.storage quota or no memory API, so report
     a normal-window quota before the guard module reads it. */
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

  /* PBStealth mobile reader — ported from PB Mobile's proven page.js (same pb.attest
     one-shot self-restoring discovery, same frame format), plus a CFG listener and a
     self-contained aim that writes the game's own look input. No CDP, no game-file edits. */

  function sendDiag(msg) { try { window.postMessage({ __pb: 1, type: "diag", data: String(msg) }, "*"); } catch (_) {} }

  /* Guard pin gate: if the game's anti-cheat bundle changes, stop play until a
     new APK ships with a fresh pin (fail-closed, no play on an unaudited guard). */
  let guardFile = "pb-guard-D-Jsxe01.js";
  let guardCfgSeen = false;
  let guardBlocked = false, guardNamesSeen = 0, guardOkSent = false;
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
    if (!guardBlocked && names.has(guardFile) && !guardOkSent) {
      guardOkSent = true;
      try { window.postMessage({ __pb: 1, type: "guardok", data: guardFile }, "*"); } catch (_) {}
    }
    for (const n of names) if (n !== guardFile && !guardBlocked) {
      guardBlocked = true;
      try { window.postMessage({ __pb: 1, type: "guard", data: n }, "*"); } catch (_) {}
      try { sendDiag("guard blocked: " + n); } catch (_) {}
    }
    return guardBlocked;
  }
  guardScan();
  const guardTimer = _rawSetInterval(guardScan, 400);
  // match page must show the audited guard within 30 s; otherwise fail closed
  if (String(window.location.search || "").includes("page=match")) {
    _rawSetTimeout(() => {
      if (!guardBlocked && !guardNamesSeen) {
        guardBlocked = true;
        try { window.postMessage({ __pb: 1, type: "guard", data: "not-found" }, "*"); } catch (_) {}
      }
    }, 30000);
  }

  /* 9007 guard-report shield (GM Panel detection hardening) — active on lobby/login
     too because guard runs before match. Hooks the chat connection (guard self-report
     transport) via pb.attest ChatClient.attach, then drops only non-heartbeat 9007
     frames so guard-beat heartbeats keep the server guard-silent/stalled checks green. */
  let guardShieldHooked = 0, guardShieldDropped = 0;
  let chatClientHooked = false, chatConn = null, guardShieldRoots = null, guardShieldNextAt = 0;
  const guardShieldMarked = new WeakSet();
  const guardAttestMaps = new WeakSet();
  function isGuardBeatPacket(p) {
    try {
      let b = null;
      if (p instanceof Uint8Array) b = p;
      else if (p instanceof ArrayBuffer) b = new Uint8Array(p);
      else if (p && p.buffer instanceof ArrayBuffer) b = new Uint8Array(p.buffer, p.byteOffset || 0, p.byteLength || p.length || 0);
      if (!b || b.length < 4) return false;
      const n = b[1];
      if (n < 1 || b.length < 2 + n) return false;
      let k = "";
      for (let i = 0; i < n; i++) k += String.fromCharCode(b[2 + i]);
      return k === "guard-beat";
    } catch (_) { return false; }
  }
  function hookGuardConn(o, known) {
    try {
      if (!o || typeof o !== "object" || guardShieldMarked.has(o)) return false;
      if (typeof o.send !== "function") return false;
      if (!known && (typeof o.on !== "function" ||
          !(("closed" in o) || ("rxMessages" in o) || ("ws" in o)))) return false;
      guardShieldMarked.add(o);
      const orig = o.send;
      o.send = function (opcode, payload) {
        try {
          if (opcode === 9007 && !isGuardBeatPacket(payload)) {
            guardShieldDropped++;
            if (guardShieldDropped === 1) sendDiag("guard report shielded");
            return undefined;
          }
        } catch (_) {}
        return orig.apply(this, arguments);
      };
      guardShieldHooked++;
      if (guardShieldHooked === 1) sendDiag("guard shield conn hooked");
      return true;
    } catch (_) { return false; }
  }
  function scanGuardAttestEntry(k, mod) {
    if (chatClientHooked) return;
    try {
      if (!/pb-base/i.test(String(k)) || !mod) return;
      for (const val of Object.values(mod)) {
        if (!val || typeof val !== "function" || !val.prototype) continue;
        const pr = val.prototype;
        if (typeof pr.attach === "function" && typeof pr.detach === "function" &&
            typeof pr.onLine === "function" && Object.getOwnPropertyDescriptor(pr, "connection")) {
          chatClientHooked = true;
          const oa = pr.attach;
          pr.attach = function (conn) {
            try { chatConn = conn || this.conn || null; if (chatConn) hookGuardConn(chatConn, true); } catch (_) {}
            const r = oa.apply(this, arguments);
            try { if (this && this.conn) { chatConn = this.conn; hookGuardConn(chatConn, true); } } catch (_) {}
            return r;
          };
          sendDiag("guard shield chat hook armed");
          return;
        }
      }
    } catch (_) {}
  }
  function armGuardAttestMap() {
    try {
      const sym = Symbol.for("pb.attest");
      let a = globalThis[sym];
      if (!a) { a = new Map(); globalThis[sym] = a; }
      if (!a || guardAttestMaps.has(a)) return;
      guardAttestMaps.add(a);
      const origSet = a.set;
      a.set = function (k, v) {
        const r = origSet.apply(this, arguments);
        try { scanGuardAttestEntry(k, v); } catch (_) {}
        return r;
      };
    } catch (_) {}
  }
  function tryHookGuardChat() {
    if (chatClientHooked) return;
    try {
      const a = globalThis[Symbol.for("pb.attest")];
      if (!a || typeof a.entries !== "function") return;
      for (const [k, mod] of a.entries()) scanGuardAttestEntry(k, mod);
    } catch (_) {}
  }  function guardShieldTick() {
    try {
      if (chatConn) hookGuardConn(chatConn, true);
      const roots = [window.__pb, chatConn];
      if (guardShieldRoots) {
        try { for (const r of guardShieldRoots()) roots.push(r); } catch (_) {}
      }
      const stack = [];
      for (const r of roots) if (r && typeof r === "object") stack.push({ o: r, d: 0 });
      const seen = new Set();
      while (stack.length) {
        const it = stack.pop(), o = it.o, d = it.d;
        if (!o || typeof o !== "object" || seen.has(o) || d > 5) continue;
        seen.add(o);
        hookGuardConn(o, false);
        if (d < 5) {
          let keys;
          try { keys = Object.keys(o); } catch (_) { continue; }
          for (const k of keys) {
            if (d === 0 && k !== "ctx" && /^(scene|world|camera|nav|bots|botWork|remotes)$/.test(k)) continue;
            let v;
            try { v = o[k]; } catch (_) { continue; }
            if (v && typeof v === "object" && !(v instanceof Element)) stack.push({ o: v, d: d + 1 });
          }
        }
      }
    } catch (_) {}
  }
  const guardChatTimer = _rawSetInterval(() => {
    try { tryHookGuardChat(); guardShieldTick(); } catch (_) {}
    if (chatClientHooked && guardShieldHooked > 0) {
      try { _rawClearInterval(guardChatTimer); } catch (_) {}
    }
  }, 100);
  armGuardAttestMap();
  tryHookGuardChat();
  guardShieldTick();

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

  // Guard hot-pin config is needed on every page (lobby/login too), before the match-only early return.
  try {
    const guardCfgListener = (e) => {
      if (e.source !== window || !e.data || !e.data.__pb_cfg) return;
      const d = e.data.data || {};
      if (typeof d.guardFile === "string" && /^pb-guard-[A-Za-z0-9_-]+\.js$/.test(d.guardFile)) guardFile = d.guardFile;
      guardCfgSeen = true;
      try { window.removeEventListener("message", guardCfgListener); } catch (_) {}
      guardScan();
    };
    window.addEventListener("message", guardCfgListener);
    window.postMessage({ __pb: 1, type: "ready" }, "*");
  } catch (_) {}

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
    aimKey: "", aimHeld: false, // "key" mode: app forwards physical-key hold state via aimHeld
    fastReloadOn: false, fastReloadLevel: 40,
    fastSwapOn: false, fastSwapLevel: 60,
    noRecoilOn: false, noRecoilLevel: 100,
    noSpreadOn: false, noSpreadLevel: 100,
    guardFile: "pb-guard-D-Jsxe01.js"
  };
  let cfgSeen = false, lastCfgLog = "";
  window.addEventListener("message", (e) => {
    if (e.source !== window || !e.data || !e.data.__pb_cfg) return;
    const d = e.data.data || {}; for (const k in CFG) if (k in d) CFG[k] = d[k];
    if (typeof CFG.guardFile === "string" && /^pb-guard-[A-Za-z0-9_-]+\.js$/.test(CFG.guardFile)) guardFile = CFG.guardFile;
    guardCfgSeen = true;
    guardScan();
    cfgSeen = true;
    const s = "cfg aim=" + CFG.aimOn + " reload=" + CFG.fastReloadOn + "/" + CFG.fastReloadLevel
      + " swap=" + CFG.fastSwapOn + "/" + CFG.fastSwapLevel
      + " recoil=" + CFG.noRecoilOn + "/" + CFG.noRecoilLevel
      + " spread=" + CFG.noSpreadOn + "/" + CFG.noSpreadLevel;
    if (s !== lastCfgLog) { lastCfgLog = s; sendDiag(s); }
  });
  // Ask the app for the current config on every match document load; retry until it arrives.
  try { window.postMessage({ __pb: 1, type: "ready" }, "*"); } catch (_) {}
  let readyTries = 0;
  const readyTimer = _rawSetInterval(() => {
    if (cfgSeen || readyTries >= 12) {
      if (!cfgSeen && readyTries >= 12) sendDiag("cfg timeout (no cfg after 12 ready)");
      _rawClearInterval(readyTimer); return;
    }
    readyTries++;
    try { window.postMessage({ __pb: 1, type: "ready" }, "*"); } catch (_) {}
  }, 600);

  // 2. one-shot prototype hook on pb.attest to capture live instances, then self-restore
  let zmInst = null, jbInst = null, zmHooked = false, jbHooked = false;
  let wsInst = null, wsHooked = false;
  let gameInst = null, gameHooked = false;
  let wrapInst = null, wrapHooked = false;
  guardShieldRoots = () => [zmInst, jbInst, wsInst, wsInst && wsInst.ctx];
  const assist = { ws: null, st: null, jb: null };
  const clampPct = (v) => { const n = Number(v); return isFinite(n) ? Math.max(0, Math.min(100, n)) : 0; };
  const recoilKeep = () => CFG.noRecoilOn ? 1 - clampPct(CFG.noRecoilLevel) / 100 : 1;
  const spreadKeep = () => CFG.noSpreadOn ? 1 - clampPct(CFG.noSpreadLevel) / 100 : 1;
  const fastRelKeep = () => CFG.fastReloadOn ? 1 - Math.min(90, clampPct(CFG.fastReloadLevel)) / 100 : 1;
  const fastSwapKeep = () => CFG.fastSwapOn ? 1 - Math.min(90, clampPct(CFG.fastSwapLevel)) / 100 : 1;
  const fnum = (v, d) => (typeof v === "number" && isFinite(v) ? v : d);
  function scaleSpreadFields(o, k) {
    if (!(k < 1)) return;
    const keys = ["xhCur", "xhStart", "xhPrev", "spreadNow"];
    for (let i = 0; i < keys.length; i++) {
      const key = keys[i], v = o[key];
      if (typeof v === "number" && v > 0) o[key] = v * k;
    }
    if (typeof o.xhTarget === "number" && o.xhTarget > 0) o.xhTarget *= k;
  }
  function refreshWeapons() {
    try {
      // PC uses pb.pbWeapons() on the main game object; on mobile the main game
      // class is not in pb.attest, but its weapons wrapper (Ys, attested) holds
      // the live J1 controller in .ws and is updated every frame.
      let w = null;
      try { if (wrapInst && wrapInst.ws) w = wrapInst.ws; } catch (_) {}
      if (!w) { const g = gameInst; w = g && typeof g.pbWeapons === "function" ? g.pbWeapons() : null; }
      if (w && w !== wsInst) {
        wsInst = w; wsTimeSeen = -1; wsSeenAt = performance.now();
        sendDiag("assist pbWeapons live ws keys=" + Object.keys(w).slice(0, 6).join(","));
        installAssist();
        sendDiag("assist installed via pbWeapons");
      }
    } catch (e) { sendDiag("refreshWeapons err:" + e); }
  }

  function installAssist() {
    if (!wsInst) return;
    if (assist.ws !== wsInst) {
      assist.ws = wsInst;
      const st = { ws: wsInst };
      assist.st = st;
      if (typeof wsInst.syncCamera === "function") {
        const orig = wsInst.syncCamera; st.origSync = orig;
        wsInst.syncCamera = function (t, e, sc) {
          const k = recoilKeep();
          const ee = fnum(e === undefined ? this.recoilPitch : e, 0) * k;
          const ss = fnum(sc === undefined ? this.recoilYaw : sc, 0) * k;
          return orig.call(this, t, ee, ss);
        };
      }
      if (typeof wsInst.aimRay === "function") {
        const orig = wsInst.aimRay; st.origAim = orig;
        wsInst.aimRay = function () {
          const k = recoilKeep();
          if (!(k < 1)) return orig.call(this);
          const rv = this.recV, rp = this.recoilPitch;
          try {
            if (typeof rv === "number") this.recV = rv * k;
            if (typeof rp === "number") this.recoilPitch = rp * k;
            return orig.call(this);
          } finally { this.recV = rv; this.recoilPitch = rp; }
        };
      }
      if (typeof wsInst.kick === "function") {
        const orig = wsInst.kick; st.origKick = orig;
        wsInst.kick = function () {
          const res = orig.apply(this, arguments);
          const k = spreadKeep();
          if (k < 1) scaleSpreadFields(this, k);
          return res;
        };
      }
      if (typeof wsInst.updateCrosshair === "function") {
        const orig = wsInst.updateCrosshair; st.origXh = orig;
        wsInst.updateCrosshair = function () {
          const res = orig.apply(this, arguments);
          const k = spreadKeep();
          if (k < 1) scaleSpreadFields(this, k);
          return res;
        };
      }
      if (typeof wsInst.reloadTimeOf === "function") {
        const orig = wsInst.reloadTimeOf; st.origReload = orig;
        wsInst.reloadTimeOf = function (def) {
          const base = orig.apply(this, arguments);
          const k = fastRelKeep();
          return typeof base === "number" && k < 1 ? base * Math.max(0.1, k) : base;
        };
      }
      if (typeof wsInst.changeTimeOf === "function") {
        const orig = wsInst.changeTimeOf; st.origChange = orig;
        wsInst.changeTimeOf = function (def) {
          const base = orig.apply(this, arguments);
          const k = fastSwapKeep();
          return typeof base === "number" && k < 1 ? base * Math.max(0.1, k) : base;
        };
      }
    }
    if (jbInst && assist.jb !== jbInst) {
      assist.jb = jbInst;
      if (typeof jbInst.addRecoil === "function") {
        const orig = jbInst.addRecoil;
        jbInst.addRecoil = function (t, e) {
          const k = recoilKeep();
          return orig.call(this, fnum(t, 0) * k, fnum(e, 0) * k);
        };
      }
    }
  }
  const boneCache = new WeakMap(), rootUpdateTimes = new WeakMap();
  const BONE_NAMES = ["Head","Spine3","Pelvis","Neck","Spine2","L_UpperArm","L_Forearm","L_Hand","R_UpperArm","R_Forearm","R_Hand","L_Thigh","L_Calf","L_Foot","R_Thigh","R_Calf","R_Foot"];
  let wsTimeSeen = -1, wsSeenAt = 0, hookLogged = false;
  function tryHookProtos() {
    try {
      if (zmHooked && jbHooked && (wrapHooked || wsHooked || gameHooked)) {
        if (!hookLogged) { hookLogged = true; sendDiag("hooks ready zm=" + zmHooked + " jb=" + jbHooked + " wrap=" + wrapHooked + " ws=" + wsHooked + " game=" + gameHooked); }
        return true;
      }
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
          // Ys (real weapons wrapper, holds .ws = live J1) vs Z1 (offline adapter):
          // both have onFire/onHit/update; Ys also implements setBaseFov/cameraShake/dispose.
          if (!wrapHooked && typeof p.onFire === "function" && typeof p.onHit === "function" && typeof p.update === "function" &&
              typeof p.setBaseFov === "function" && typeof p.cameraShake === "function" && typeof p.dispose === "function") {
            wrapHooked = true; const owr = p.update;
            p.update = function () {
              wrapInst = this; p.update = owr;
              try { sendDiag("assist wrap captured ws=" + !!(this && this.ws)); refreshWeapons(); } catch (e) { sendDiag("wrap err:" + e); }
              return owr.apply(this, arguments);
            };
          }
          if (!gameHooked && typeof p.pbWeapons === "function" && typeof p.update === "function") {
            gameHooked = true; const og = p.update;
            p.update = function () { gameInst = this; p.update = og; try { refreshWeapons(); } catch (_) {} return og.apply(this, arguments); };
          }
          if (!wsHooked && typeof p.aimRay === "function" && typeof p.syncCamera === "function" && typeof p.kick === "function") {
            const cap = typeof p.update === "function" ? "update" : "syncCamera";
            wsHooked = true; const ow = p[cap];
            p[cap] = function () {
              wsInst = this; p[cap] = ow; wsTimeSeen = -1; wsSeenAt = performance.now();
              try {
                sendDiag("assist ws captured reload=" + CFG.fastReloadOn + "/" + CFG.fastReloadLevel + " swap=" + CFG.fastSwapOn + "/" + CFG.fastSwapLevel + " recoil=" + CFG.noRecoilOn + "/" + CFG.noRecoilLevel + " spread=" + CFG.noSpreadOn + "/" + CFG.noSpreadLevel);
                installAssist();
                guardShieldTick();
                sendDiag("assist installed ws");
              } catch (e) { sendDiag("assist install err:" + e); }
              return ow.apply(this, arguments);
            };
          }
        }
      }
      if (zmHooked && jbHooked && (wrapHooked || wsHooked || gameHooked) && !hookLogged) { hookLogged = true; sendDiag("hooks ready zm=" + zmHooked + " jb=" + jbHooked + " wrap=" + wrapHooked + " ws=" + wsHooked + " game=" + gameHooked); }
      return zmHooked && jbHooked && (wrapHooked || wsHooked || gameHooked);
    } catch (e) { sendDiag("hooks err:" + e); return false; }
  }
  /* Each match constructs a new weapon controller (J1), so the one-shot capture
     hook must be re-armed when the captured instance's update time stops advancing.
     It stays a one-call hook (restored right after the call) like the first capture. */
  const protoTimer = _rawSetInterval(() => {
    try {
      const inMatch = String(window.location.search || "").includes("page=match");
      if (inMatch && zmHooked && jbHooked && (wrapHooked || wsHooked || gameHooked)) {
        if (wsInst) {
          if (wsInst.time !== wsTimeSeen) { wsTimeSeen = wsInst.time; wsSeenAt = performance.now(); }
          else if (performance.now() - wsSeenAt > 1500) {
            wsHooked = false; wsInst = null; assist.ws = null; assist.st = null;
            gameHooked = false; gameInst = null; wrapHooked = false; wrapInst = null; sendDiag("ws stale rearm");
          }
        }
      }
      tryHookProtos();
      const gsNow = performance.now();
      if (gsNow >= guardShieldNextAt) { guardShieldNextAt = gsNow + 3000; guardShieldTick(); }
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
  let lastSend = 0, cachedZm = null, cachedTeam = -1, aimDumped = false, lastAim = 0, visDumped = false, fovRef = 0, lastWpnRefresh = 0;
  let tickErrLogged = false;
  function tick() {
    if (guardBlocked) { try { window.postMessage({ __pb: 1, type: "frame", data: "" }, "*"); } catch (_) {} return; }
    // leaving the match (SPA nav to lobby/room) keeps this loop alive — clear so ESP stops
    if (!String(window.location.search || "").includes("page=match")) {
      window.postMessage({ __pb: 1, type: "frame", data: "" }, "*");
      _rawSetTimeout(tick, 500); return;
    }
    if (!zmInst || !jbInst) { _rawSetTimeout(tick, 250); return; }
    _rawRaf(tick);
    try {
      const now = performance.now();
      if (now - lastWpnRefresh >= 200) { lastWpnRefresh = now; try { refreshWeapons(); } catch (e) { if (!tickErrLogged) { tickErrLogged = true; sendDiag("assist tick err:" + e); } } }
      try { installAssist(); } catch (e) { if (!tickErrLogged) { tickErrLogged = true; sendDiag("assist tick err:" + e); } }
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
        const vpParts = new Array(16);
        for (let i = 0; i < 16; i++) vpParts[i] = vp[i].toFixed(5);
        const line = `0|${vpParts.join(",")}|${pos.x.toFixed(3)},${pos.y.toFixed(3)},${pos.z.toFixed(3)},${cap},${locked},0,0,0,0,0,|${pParts.join("")}`;
        window.postMessage({ __pb: 1, type: "frame", data: line }, "*");
      }
    } catch (_) {}
  }
  _rawRaf(tick);
})();

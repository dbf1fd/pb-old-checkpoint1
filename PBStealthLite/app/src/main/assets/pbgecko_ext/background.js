"use strict";
const MOBILE_BYPASS_SRC = "(() => {\r\n  try {\r\n    if (/challenges\\.cloudflare\\.com|cdn-cgi\\/challenge-platform/.test(String(location.href || \"\"))) return;\r\n  } catch (e) {}\r\n  try {\r\n    const FAKE_UA = \"Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36\";\r\n    const def = (o, p, get) => { try { Object.defineProperty(o, p, { configurable: true, enumerable: false, get }); } catch (e) {} };\r\n    const nav = navigator;\r\n    if (!/Android/i.test(String(nav.userAgent || \"\"))) {\r\n      def(nav, \"userAgent\", () => FAKE_UA);\r\n      def(nav, \"appVersion\", () => FAKE_UA.replace(/^Mozilla\\//, \"\"));\r\n    }\r\n    def(nav, \"platform\", () => \"Linux armv8l\");\r\n    def(nav, \"maxTouchPoints\", () => 5);\r\n    try { if (nav.userAgentData) { def(nav.userAgentData, \"mobile\", () => true); def(nav.userAgentData, \"platform\", () => \"Android\"); } } catch (e) {}\r\n\r\n    const origMM = window.matchMedia ? window.matchMedia : null;\r\n    const fakeMQL = (media, matches) => ({\r\n      media, matches, onchange: null,\r\n      addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},\r\n      dispatchEvent() { return false; }\r\n    });\r\n    if (origMM) {\r\n      const pickMM = function (query) {\r\n        const ql = String(query || \"\").toLowerCase();\r\n        if (/any-pointer\\s*:\\s*fine|pointer\\s*:\\s*fine/.test(ql)) return false;\r\n        if (/any-pointer\\s*:\\s*coarse|pointer\\s*:\\s*coarse/.test(ql)) return true;\r\n        if (/any-hover\\s*:\\s*hover|hover\\s*:\\s*hover/.test(ql)) return false;\r\n        if (/any-hover\\s*:\\s*none|hover\\s*:\\s*none/.test(ql)) return true;\r\n        return null;\r\n      };\r\n      const fallbackMM = function (query) {\r\n        const m = pickMM(query);\r\n        return m === null ? origMM.call(window, query) : fakeMQL(query, m);\r\n      };\r\n      let mm = fallbackMM;\r\n      try {\r\n        if (typeof Proxy === \"function\") {\r\n          mm = new Proxy(origMM, {\r\n            apply(target, thisArg, args) {\r\n              const q = args && args.length ? args[0] : \"\";\r\n              const m = pickMM(q);\r\n              return m === null ? Reflect.apply(target, thisArg || window, args) : fakeMQL(q, m);\r\n            }\r\n          });\r\n        } else {\r\n          try { Object.defineProperty(fallbackMM, \"name\", { value: \"matchMedia\", configurable: true }); } catch (e) {}\r\n        }\r\n      } catch (eP) { }\r\n      try { window.matchMedia = mm; } catch (eM) {}\r\n    }\r\n    try { if (!(\"ontouchstart\" in window)) Object.defineProperty(window, \"ontouchstart\", { value: null, configurable: true, enumerable: false }); } catch (e) {}\r\n    try { sessionStorage.removeItem(\"pb.room.pcInput.v2\"); } catch (e) {}\r\n    try { sessionStorage.removeItem(\"pb.room.pcInput.v1\"); } catch (e) {}\r\n    try { localStorage.removeItem(\"pb.room.pcInput.v2\"); } catch (e) {}\r\n\r\n    // Use the game's desktop-control override independently of device identity.\r\n    // The game owns pointer lock, menus, mouse look, and keyboard controls.\r\n    try {\r\n      const url = new URL(location.href);\r\n      url.searchParams.set(\"touch\", \"1\");\r\n      history.replaceState(history.state, \"\", url.href);\r\n    } catch (error) {}\r\n\r\n    /* The room detector also checks key, code, and trusted mouse pointer events. */\r\n    // Preserve native keyboard and mouse events: rewriting them also breaks game controls.\r\n    // Keep mousemove/mousedown and movement/button values available to desktop\r\n    // controls, while exposing a consistent touch pointer lifecycle.\r\n    for (const type of [\"pointerdown\", \"pointermove\", \"pointerup\", \"pointercancel\"]) {\r\n      window.addEventListener(type, function (e) {\r\n        if (!e.isTrusted || e.pointerType !== \"mouse\") return;\r\n        try { Object.defineProperty(e, \"pointerType\", { configurable: true, get: () => \"touch\" }); } catch (error) {}\r\n      }, true);\r\n    }\r\n    // Keep key/code and all mouse data intact. Only the legacy IME marker is\r\n    // changed; the room classifier excludes keyCode 229 from physical keys.\r\n    window.addEventListener(\"keydown\", function (e) {\r\n      if (!e.isTrusted) return;\r\n      try { Object.defineProperty(e, \"keyCode\", { configurable: true, get: () => 229 }); } catch (error) {}\r\n    }, true);\r\n\r\n  } catch (e) {}\r\n})();";
const WIRE_SHIELD_SRC = ";(()=>{try{const __chat=__CHAT__,__wrapped=new WeakSet(),__beat=[103,117,97,114,100,45,98,101,97,116];\nconst __bytes=p=>{try{if(!p)return null;if(p instanceof Uint8Array)return p;if(p instanceof ArrayBuffer)return new Uint8Array(p);if(ArrayBuffer.isView(p))return new Uint8Array(p.buffer,p.byteOffset,p.byteLength);if(typeof p.toBytes===\"function\")return p.toBytes();return null}catch{return null}};\nconst __isBeat=p=>{try{const b=__bytes(p);if(!b||b.length<2)return false;const n=b[1];if(n!==__beat.length||b.length<2+n)return false;for(let i=0;i<n;i++)if(b[2+i]!==__beat[i])return false;return true}catch{return false}};\nconst __readJ=p=>{try{const b=__bytes(p);if(!b||b.length<2)return null;const n=b[0]|b[1]<<8;if(b.length<2+n*2)return null;let s=\"\";for(let i=0;i<n;i++)s+=String.fromCharCode(b[2+i*2]|b[3+i*2]<<8);return s}catch{return null}};\nconst __writeJ=s=>{const n=s.length,b=new Uint8Array(2+n*2);b[0]=n&255;b[1]=n>>8&255;for(let i=0;i<n;i++){const c=s.charCodeAt(i);b[2+i*2]=c&255;b[3+i*2]=c>>8&255}return b};\nlet __mob=(()=>{try{return /Mobile|Android|iPhone|iPad/i.test(String(navigator.userAgent||\"\"))}catch{return false}})();\nconst __h14=s=>{let a=2166136261>>>0,b=2246822507>>>0;for(let i=0;i<s.length;i++){const c=s.charCodeAt(i);a=Math.imul(a^c,16777619)>>>0;b=Math.imul(b^c,2246822519)>>>0}return (a.toString(16).padStart(8,\"0\")+b.toString(16).padStart(8,\"0\")).slice(0,14)};\nconst __MOB_UA=\"Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36\";\nconst __san9003=b=>{const s=__readJ(b);if(!s)return b;try{const j=JSON.parse(s);if(j&&typeof j===\"object\"){if(j.ac&&typeof j.ac===\"object\"){j.ac.patched=[];j.ac.synth=0;if(typeof j.ac.auth!==\"boolean\")j.ac.auth=true;if(j.ac.gv==null)j.ac.gv=1}if(__mob&&(\"fps\" in j||\"mobile\" in j||\"gpu\" in j||\"screen\" in j)){if(typeof j.mobile===\"boolean\")j.mobile=true;if(\"gpu\" in j)j.gpu=\"Adreno (TM) 740\";j.screen=[412,915,2.625];if(\"res\" in j)j.res=[1082,2402];if(\"ua\" in j&&!/Mobile|Android/i.test(String(j.ua)))j.ua=__MOB_UA;if(typeof j.fps===\"number\")j.fps=Math.min(j.fps,120);if(typeof j.fps_low===\"number\")j.fps_low=Math.min(j.fps_low,120)}return __writeJ(JSON.stringify(j))}}catch{}return b};\nconst __san9096=b=>{const s=__readJ(b);if(!s)return b;try{const j=JSON.parse(s);if(j&&typeof j===\"object\"){let dirty=false;if(\"mob\" in j)__mob=!!j.mob;if(typeof j.bb===\"number\"&&(j.bb&74)!==0){j.bb&=~74;dirty=true}if(__mob){const ua=(\"ua\" in j&&/Mobile|Android/i.test(String(j.ua)))?String(j.ua):__MOB_UA;j.ua=ua;j.wk={hc:8,dm:8,pf:\"Linux armv8l\",lg:(j.wk&&j.wk.lg)||\"th-TH,th,en-US,en\",tz:(j.wk&&j.wk.tz)||\"Asia/Bangkok\",ua:ua};j.gr=\"Adreno (TM) 740\";j.pf=\"Linux armv8l\";j.tp=5;j.sw=412;j.sh=915;j.aw=412;j.ahh=915;j.cd=24;j.dpr=2.625;j.hc=8;j.dm=8;j.ar=48000;j.br=j.br&&/Chrome|Chromium/i.test(String(j.br))?j.br:\"Chromium 124.0.0.0|Google Chrome 124.0.0.0\";j.cp=\"Android\";if(\"ca\" in j)j.ca=\"arm\";if(\"cb\" in j)j.cb=\"64\";if(\"cw\" in j)j.cw=false;if(\"cm\" in j)j.cm=\"SM-S918B\";if(\"cpv\" in j)j.cpv=\"14.0.0\";j.md=\"a0o1v0\";if(\"ow\" in j)j.ow=0;if(\"oh\" in j)j.oh=0;if(\"c2\" in j)j.c2=__h14(String(j.bid||\"android\")+\"|c2\");dirty=true}else{if(typeof j.ow===\"number\"&&j.ow>200){j.ow=0;dirty=true}if(typeof j.oh===\"number\"&&j.oh>220){j.oh=85;dirty=true}}if(dirty)return __writeJ(JSON.stringify(j))}}catch{}return b};\nconst __san9030=b=>{if(!b||b.length!==3)return b;const c=b.slice();c[0]=__mob?2:1;if(__mob){if(c[1]>=1&&c[1]<=3)c[1]=0;if(c[2]===1)c[2]=0}return c};\nlet __beatOp=9007;\nconst __wrap=c=>{if(!c||typeof c.send!==\"function\"||__wrapped.has(c))return;__wrapped.add(c);const __orig=c.send;const __shim=function(op,...a){const __p=a[0],__b=__bytes(__p);if(__isBeat(__b))__beatOp=op;else if(op===__beatOp||op===9007)return void 0;if(op===9003&&__b)a[0]=__san9003(__b);else if(op===9096&&__b)a[0]=__san9096(__b);else if(op===9030&&__b)a[0]=__san9030(__b);else if(__b&&__b.length>=4&&__b.length<16384&&__b[2]===123&&__b[3]===0){const s=__readJ(__b);if(s){try{const j=JSON.parse(s);if(j&&typeof j===\"object\"){if(j.ac&&typeof j.ac===\"object\"){a[0]=__san9003(__b)}else if(\"mob\" in j&&(\"v\" in j||\"src\" in j)){a[0]=__san9096(__b)}}}catch{}}}return __orig.apply(this,[op,...a])};try{Object.defineProperty(c,\"send\",{value:__shim,writable:true,configurable:true,enumerable:false})}catch{try{c.send=__shim}catch{}}};\ntry{let __conn=__chat.connection;if(__conn)__wrap(__conn);Object.defineProperty(__chat,\"connection\",{configurable:true,enumerable:true,get(){return __conn},set(v){__conn=v;__wrap(v)}})}catch{}\nconst __tick=()=>{try{__wrap(__chat.connection)}catch{}};__tick();setInterval(__tick,200)}catch{}})();";


const NATIVE_APP = "pbgecko";
const GUARD_FILE = "slotCore-Dfz5RCQz.js";
const GUARD_SHA256 = "bee1a40081dbd73245ae5214e0a5df78eb02d18f1c18c2d5a5a17a63ad209143";
const GUARD_FILE_RE = /^[A-Za-z0-9_-]+\.js$/;
const GUARD_SHAPED_RE = /^(?:slotCore|pb-guard)-[A-Za-z0-9_-]+\.js$/;
const POLICY_URL = "https://pb-license-server.l41nzxgen1c3.workers.dev/api/v1/guard-policy";
let activeGuardFile = GUARD_FILE;
let activeGuardSha256 = GUARD_SHA256;
let activeGuardSeq = 0;
let lastPolicyFetchAt = 0;
/* Guard auto: follow the signed policy the server publishes (guard-watch.mjs). The native
   side pushes the same values through the port; this fetch makes the payload self-sufficient
   when the push is late or never arrives. File/sha only ever gate the intercept; a wrong
   value can never authorise a patch because the bytes' own SHA-256 must match. */
async function fetchGuardPolicy(force) {
  const now = Date.now();
  if (!force && now - lastPolicyFetchAt < 30000) return null;
  lastPolicyFetchAt = now;
  try {
    const res = await fetch(POLICY_URL + "?t=" + now, { cache: "no-store", credentials: "omit" });
    if (!res || !res.ok) return null;
    const p = await res.json();
    const f = p && typeof p.file === "string" ? p.file.trim() : "";
    const s = p && typeof p.sha256 === "string" ? p.sha256.trim().toLowerCase() : "";
    if (!GUARD_FILE_RE.test(f) || !/^[0-9a-f]{64}$/.test(s)) return null;
    applyGuardPolicy({
      file: f, sha256: s, seq: p.seq,
      guard_gate: p.guard_gate, shield_mode: p.shield_mode, shield_ops: p.shield_ops,
      platform: "android",
    });
    return p;
  } catch (e) {
    return null;
  }
}
const POLL_FAST_MS = 16;     // ESP cycle floor (~60 Hz) while probe is cheap
const POLL_BUDGET_MUL = 5;   // cycle >= cost * 5 -> probe stays <= ~20% of main-thread time
const POLL_SLOW_MS = 80;     // ESP cycle ceiling when probe got expensive (crowded rooms)
const POLL_IDLE_MS = 40;     // no visible targets: light scan for new entries
const POLL_HIDDEN_MS = 200;  // page occluded/hidden: back off so the browser gets the CPU back
const POLL_ERROR_MS = 120;
const POLL_ESP_OFF_MS = 250;
const POLL_FPS_MS = 250;     // ESP off: only read the rAF hook's FPS counter
const CTRL_MS = 25;
const CTRL_SLOW_MS = 100;

let nativePort = null;
let tabId = null;
let pollTimer = null;
let polling = false;
let pollEnabled = false;
let pollEspOn = false;
let pollFps = true;
let pollBones = true;
let pollMaxDist = 0;
let lastExecErrAt = 0;
let lastPortFailAt = 0;
let guardPassed = false;
let activePageId = null;

const PENDING_TIMER = {};
const PORT_RETRY_MS = 1500;
const EXEC_TIMEOUT_MS = 1200;

/* ---- anti-cheat wire layer -------------------------------------------------
   JS port of PBStealth/GuardWireShield.cs (PC) for WKWebView + GeckoView.
   The guard keeps running and keeps answering 9097/9098 honestly; this layer
   only sits on the chat connection *instance* (never on a prototype) so that
   - non-`guard-beat` cheat reports on the beat opcode can be dropped, and
   - the 9003 perf packet's `ac` sentinel field can be normalised,
   while every counter is reported home (ac_state -> POST /api/v1/ac-telemetry)
   so silence is never blind. Default mode is "observe": nothing is dropped or
   rewritten until the signed policy sets shield_mode = "shield".
   State never lives on window: it hangs off the connection object itself. */
const AC_OPS = { beat: 9007, perf: 9003, fp: 9096, dev: 9030, attestReq: 9097, attestResp: 9098 };
const AC_TICK_MS = 1200;
let acShieldMode = "observe"; // observe | shield
let acPlatformHint = "";      // "", "ios", "android", "pc"
let acLastAt = 0;
let acLastSig = "";

function ensurePort() {
  if (nativePort) return nativePort;
  const now = Date.now();
  if (lastPortFailAt && now - lastPortFailAt < PORT_RETRY_MS) return null;
  try {
    nativePort = browser.runtime.connectNative(NATIVE_APP);
    nativePort.onMessage.addListener((msg) => {
      let m = msg;
      if (typeof m === "string") {
        try { m = JSON.parse(m); } catch (e) { return; }
      }
      if (!m || typeof m !== "object") return;
      if (m.type === "guard_policy") applyGuardPolicy(m);
      else if (m.type === "ctrl_config") applyCtrlConfig(m);
      else if (m.type === "aim_config") applyAimConfig(m);
      else if (m.type === "fps_config") applyFpsConfig(m);
      else if (m.type === "poll_config") applyPollConfig(m);
      else if (m.type === "browsing_data_clear") clearBrowsingData(m);
    });
    nativePort.onDisconnect.addListener(() => {
      nativePort = null;
      lastPortFailAt = Date.now();
      stopAimLoop(false);
      stopCtrlLoop();
    });
  } catch (e) {
    nativePort = null;
    lastPortFailAt = now;
  }
  return nativePort;
}

function report(type, fields) {
  const port = ensurePort();
  if (!port) return;
  const payload = Object.assign({ type }, fields || {});
  try { port.postMessage(payload); } catch (e) {
    try { port.postMessage(JSON.parse(JSON.stringify(payload))); } catch (e2) { }
  }
}

function withTimeout(promise, ms) {
  return new Promise((resolve, reject) => {
    let done = false;
    const timer = setTimeout(() => {
      if (done) return;
      done = true;
      reject(new Error("timeout"));
    }, ms);
    Promise.resolve(promise).then((v) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      resolve(v);
    }, (e) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      reject(e);
    });
  });
}

function parseStepResult(raw, fallbackWhy) {
  if (typeof raw === "string") {
    try {
      const v = JSON.parse(raw);
      return (v && typeof v === "object") ? v : { ok: false, why: "parse" };
    } catch (e) {
      return { ok: false, why: "parse" };
    }
  }
  if (raw && typeof raw === "object") return raw;
  return { ok: false, why: fallbackWhy || "empty" };
}

function reportStatus(code, extra) {
  report("status", Object.assign({ code }, extra || {}));
}

/* App-requested identity reset (SiteData route 1). browser.browsingData.remove is the only
   public GeckoView 162 path to per-origin cookies + DOM storage; requires the "browsingData"
   permission in manifest.json. Scoped to the hostnames the app names - never a global wipe. */
function clearBrowsingData(msg) {
  try {
    if (typeof browser === "undefined" || !browser.browsingData || !browser.browsingData.remove) {
      reportStatus("site_data_clear_unsupported", {});
      return;
    }
    const hosts = Array.isArray(msg && msg.hostnames)
      ? msg.hostnames.filter((h) => typeof h === "string" && h && !/[^A-Za-z0-9.-]/.test(h))
      : [];
    if (!hosts.length) return;
    Promise.resolve(browser.browsingData.remove({ hostnames: hosts }, {
      cookies: true, indexedDB: true, localStorage: true, serviceWorkers: true, cacheStorage: true,
    })).then(
      () => reportStatus("site_data_cleared", { hostnames: hosts.join(",") }),
      (e) => reportStatus("site_data_clear_failed", { why: String((e && e.message) || e) })
    );
  } catch (e) { }
}

function hex(bytes) {
  let s = "";
  for (let i = 0; i < bytes.length; i++) s += bytes[i].toString(16).padStart(2, "0");
  return s;
}

async function sha256Hex(bytes) {
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return hex(new Uint8Array(digest));
}

function exprEnd(src, eq) {
  let depth = 0;
  let quote = "";
  for (let i = eq + 1; i < src.length; i++) {
    const ch = src[i];
    if (quote) {
      if (ch === "\\") i++;
      else if (ch === quote) quote = "";
      continue;
    }
    if (ch === '"' || ch === "'" || ch === "`") { quote = ch; continue; }
    if (ch === "(" || ch === "[" || ch === "{") depth++;
    else if (ch === ")" || ch === "]" || ch === "}") depth--;
    else if (depth === 0 && (ch === "," || ch === ";")) return i;
  }
  return src.length;
}

// Same digest-neutral top-level guard edits as PBStealth PC; no pb.attest function body is edited.
const WIRE_SHIELD_MARKER = "/*pb-wire-shield*/";
const WIRE_CHAT_PATTERNS = [
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*[A-Za-z_$][\w$]*\s*\(\s*"chat"\s*\)\s*\?\?\s*new\s+[A-Za-z_$][\w$]*/,
  /([A-Za-z_$][\w$]*)\s*=\s*[A-Za-z_$][\w$]*\s*\(\s*"chat"\s*\)/,
  /([A-Za-z_$][\w$]*)\s*=\s*[A-Za-z_$][\w$]*\s*\(\s*"chat"\s*\)\s*(?:\?\?|\|\|)/
];
let wireShieldActive = false;

function appendWireShield(src) {
  if (!src || src.indexOf(WIRE_SHIELD_MARKER) >= 0) return { ok: false, why: "already" };
  let chatVar = null;
  for (const re of WIRE_CHAT_PATTERNS) {
    const m = re.exec(src);
    if (m && m[1]) { chatVar = m[1]; break; }
  }
  if (!chatVar) return { ok: false, why: "chat_pattern_missing" };
  return {
    ok: true,
    chatVar: chatVar,
    src: src + "\n" + WIRE_SHIELD_MARKER + "\n" + WIRE_SHIELD_SRC.split("__CHAT__").join(chatVar)
  };
}

let fpsCfg = { unlock: true, targetFps: 0, maxHz: 0, boost: true };

function fpsUnlockStep(opts) {
  "use strict";
  try {
    var KEY = "__pbFpsUnlock";
    var st = window[KEY] || null;
    if (!st) {
      st = {
        active: false, queue: new Map(), nextId: 1, timer: null,
        nativeRaf: window.requestAnimationFrame, nativeCaf: window.cancelAnimationFrame,
        targetMs: 0, displayHz: 60, adaptMs: 0, nextAt: 0, lastCost: 0,
        fps: 0, fpsCount: 0, fpsStart: 0,
        nativeFps: 0, nativeCount: 0, nativeStart: 0, nativeLoop: false, boost: true
      };
      st.isGameFrame = function () {
        try { return !!window.__pb; } catch (eGF) { return false; }
      };
      st.startNativeMonitor = function () {
        if (st.nativeLoop || typeof st.nativeRaf !== "function") return;
        st.nativeLoop = true;
        var loop = function (ts) {
          try {
            if (st.nativeCount === 0) st.nativeStart = ts;
            st.nativeCount++;
            var span = ts - st.nativeStart;
            if (span >= 500) {
              st.nativeFps = Math.round(st.nativeCount * 1000 / span);
              st.nativeCount = 0;
              st.nativeStart = ts;
            }
          } catch (eNM) {}
          try { st.nativeRaf.call(window, loop); } catch (eNM2) { st.nativeLoop = false; }
        };
        try { st.nativeRaf.call(window, loop); } catch (eNM3) { st.nativeLoop = false; }
      };
      st.schedule = function () {
        if (!st.active || st.timer !== null || st.queue.size === 0) return;
        var wait = 0;
        if (st.nextAt > 0) {
          wait = st.nextAt - performance.now();
          if (!(wait > 0)) wait = 0;
        }
        st.timer = setTimeout(st.flush, wait);
      };
      st.flush = function () {
        st.timer = null;
        if (!st.active) return;
        var batch = [];
        st.queue.forEach(function (cb) { batch.push(cb); });
        st.queue.clear();
        var start = performance.now();
        for (var i = 0; i < batch.length; i++) {
          try { batch[i](start); } catch (e) {}
        }
        var end = performance.now();
        if (batch.length > 0) {
          var cost = Math.max(0, end - start);
          st.lastCost = cost;
          // Never schedule faster than the panel can present: beyond display refresh the
          // extra WebGL frames only pile up on the GPU and stall the compositor (frozen image).
          var hz = st.displayHz > 0 ? st.displayHz : 60;
          var floorMs = 1000 / hz;
          var paced = st.targetMs > 0 ? st.targetMs : floorMs;
          if (paced < floorMs) paced = floorMs;
          if (st.targetMs <= 0) {
            // Adaptive (AUTO): keep compositor headroom; Boost trims it to squeeze more FPS.
            var need = cost * (st.boost ? 1.05 : 1.35);
            if (need > paced) paced = need;
            if (paced > 33) paced = 33;
            st.adaptMs = st.adaptMs > 0 ? (st.adaptMs * 0.7 + paced * 0.3) : paced;
            paced = st.adaptMs;
          } else {
            var guardF = st.boost ? 1.01 : 1.15;
            if (cost * guardF > paced) paced = cost * guardF;
          }
          st.nextAt = start + paced;
          st.fpsCount++;
          if (st.fpsStart === 0) st.fpsStart = end;
          else {
            var span = end - st.fpsStart;
            if (span >= 500) {
              st.fps = Math.round(st.fpsCount * 1000 / span);
              st.fpsCount = 0;
              st.fpsStart = end;
            }
          }
        }
        if (st.active && st.queue.size > 0) st.schedule();
      };
      st.raf = function (cb) {
        if (typeof cb !== "function") return 0;
        // Menu/lobby frames stay on native vsync rAF (no timer jitter); only the match
        // frame (has __pb) is paced by the unlock scheduler.
        if (!st.isGameFrame()) {
          try { return st.nativeRaf.call(window, cb); } catch (eGF1) { return 0; }
        }
        var id = st.nextId++;
        st.queue.set(id, cb);
        st.schedule();
        return id;
      }.bind(null);
      st.caf = function (id) {
        try { st.queue.delete(id); } catch (e) {}
      }.bind(null);
      try { Object.defineProperty(window, KEY, { value: st, enumerable: false, configurable: true, writable: true }); }
      catch (e0) { window[KEY] = st; }
    }
    var on = !!(opts && opts.on);
    var tf = Number(opts && opts.targetFps);
    if (!isFinite(tf) || tf < 0) tf = 0;
    tf = tf <= 0 ? 0 : Math.max(30, Math.min(1000, tf));
    st.targetMs = tf > 0 ? (1000 / tf) : 0;
    var mh = Number(opts && opts.maxHz);
    if (isFinite(mh) && mh >= 30) st.displayHz = Math.max(30, Math.min(240, Math.round(mh)));
    st.boost = !(opts && opts.boost === false);
    try { st.startNativeMonitor(); } catch (eMon) {}
    if (on) {
      if (!st.active) {
        st.active = true;
        st.nextAt = 0; st.adaptMs = 0; st.lastCost = 0;
        st.fps = 0; st.fpsCount = 0; st.fpsStart = 0;
        try {
          Object.defineProperty(window, "requestAnimationFrame", { configurable: true, writable: true, value: st.raf });
          Object.defineProperty(window, "cancelAnimationFrame", { configurable: true, writable: true, value: st.caf });
        } catch (e1) {
          try { window.requestAnimationFrame = st.raf; window.cancelAnimationFrame = st.caf; } catch (e2) {}
        }
        if (st.queue.size > 0) st.schedule();
      }
    } else if (st.active) {
      st.active = false;
      if (st.timer !== null) { try { clearTimeout(st.timer); } catch (e3) {} st.timer = null; }
      st.fps = 0; st.fpsCount = 0; st.fpsStart = 0;
      try {
        if (st.nativeRaf) window.requestAnimationFrame = st.nativeRaf;
        if (st.nativeCaf) window.cancelAnimationFrame = st.nativeCaf;
      } catch (e4) {}
      if (st.queue.size > 0) {
        var pending = [];
        st.queue.forEach(function (cb) { pending.push(cb); });
        st.queue.clear();
        for (var p = 0; p < pending.length; p++) {
          (function (cb) {
            try {
              if (st.nativeRaf) st.nativeRaf.call(window, function (ts) { try { cb(ts); } catch (e5) {} });
              else setTimeout(function () { try { cb(performance.now()); } catch (e6) {} }, 0);
            } catch (e7) {}
          })(pending[p]);
        }
      }
    }
    return JSON.stringify({ ok: true, active: st.active, adaptive: st.targetMs === 0, targetMs: st.targetMs, displayHz: st.displayHz, boost: st.boost, costMs: Math.round(st.lastCost * 100) / 100, fps: (st.fps > 0 ? st.fps : st.nativeFps), gameFps: st.fps, nativeFps: st.nativeFps, queued: st.queue.size });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
}

function fpsBootSource() {
  try {
    return "(function(){try{(" + fpsUnlockStep.toString() + ")(" + JSON.stringify({ on: !!fpsCfg.unlock, targetFps: fpsCfg.targetFps, maxHz: fpsCfg.maxHz, boost: !!fpsCfg.boost }) + ");}catch(e){}})();";
  } catch (e) { return ""; }
}

function pushFpsToPage() {
  if (tabId === null) return;
  try {
    const args = [{ on: !!fpsCfg.unlock, targetFps: fpsCfg.targetFps, maxHz: fpsCfg.maxHz, boost: !!fpsCfg.boost }];
    const p = browser.scripting.executeScript({
      target: { tabId: tabId, allFrames: true },
      world: "MAIN",
      func: fpsUnlockStep,
      args: args
    });
    if (p && typeof p.then === "function") p.then((results) => {
      try {
        const first = results && results[0];
        const v = parseStepResult(first && first.result, "empty");
        reportStatus("fps_unlock", { ok: !!(v && v.ok), active: !!(v && v.active), adaptive: !!(v && v.adaptive), targetMs: v && v.targetMs, displayHz: v && v.displayHz, fps: v && v.fps, costMs: v && v.costMs, frames: Array.isArray(results) ? results.length : 0, error: first && first.error ? String(first.error.message || first.error).slice(0, 80) : (v && v.why ? String(v.why).slice(0, 80) : "") });
      } catch (eR) {}
    }, (err) => {
      reportStatus("fps_unlock_error", { error: String((err && err.message) || err).slice(0, 120) });
      try {
        const p2 = browser.scripting.executeScript({ target: { tabId: tabId }, world: "MAIN", func: fpsUnlockStep, args: args });
        if (p2 && typeof p2.then === "function") p2.then((results) => {
          const first = results && results[0];
          const v = parseStepResult(first && first.result, "empty");
          reportStatus("fps_unlock", { ok: !!(v && v.ok), active: !!(v && v.active), adaptive: !!(v && v.adaptive), targetMs: v && v.targetMs, displayHz: v && v.displayHz, fps: v && v.fps, costMs: v && v.costMs, frames: 1, error: "" });
        }, () => {});
      } catch (e2) {}
    });
  } catch (e) { }
}

function applyFpsConfig(cfg) {
  if (!cfg || typeof cfg !== "object") return;
  fpsCfg.unlock = cfg.unlock !== false;
  const tf = Number(cfg.targetFps);
  if (isFinite(tf)) fpsCfg.targetFps = tf <= 0 ? 0 : Math.max(30, Math.min(1000, Math.round(tf)));
  const mh = Number(cfg.maxHz);
  if (isFinite(mh) && mh >= 30) fpsCfg.maxHz = Math.max(30, Math.min(240, Math.round(mh)));
  fpsCfg.boost = cfg.boost !== false;
  pushFpsToPage();
}

function patchGuardSource(src) {
  let s = src;
  const allowNeedle = "(?:\\d+|__cf.*|";
  if (s.indexOf(allowNeedle) >= 0) {
    s = s.replace(allowNeedle, "(?:__pb.*|\\d+|__cf.*|");
  }

  const flagPatterns = [
    /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\[\s*[^\]]*\+\s*["']me["']\s*\]/,
    /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\.\s*hostname/,
    /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==\s*[A-Za-z_$][\w$]*\(\d+\)\s*&&\s*[A-Za-z_$][\w$]*\(location\[[A-Za-z_$][\w$]*\(\d+\)\]\)/
  ];

  let flagPatched = false;
  for (const re of flagPatterns) {
    const m = re.exec(s);
    if (!m) continue;
    const eq = s.indexOf("=", m.index);
    if (eq < 0) continue;
    const end = exprEnd(s, eq);
    if (end <= eq) continue;
    s = s.slice(0, eq + 1) + "!0" + s.slice(end);
    flagPatched = true;
    break;
  }
  if (!flagPatched) return null;

  // PC GuardPatcher parity: neutralize the dynamic debugger flag (module scope,
  // not inside an attested function) before stripping the debugger statements.
  s = s.replace(/(function\s+[A-Za-z_$][\w$]*\s*\(\s*\)\s*\{)\s*debugger\s*;?\s*(\}\s*(?:let|var)\s+[A-Za-z_$][\w$]*\s*=\s*)(?:!0|true)\b/g, "$1$2!1");
  // Remove debugger probes and disable the top-level foreign-code watcher call only.
  s = s.replace(/(^|[^\w$.])debugger\s*;?/g, "$1");
  s = s.replace(/(\)try\{)([A-Za-z_$][\w$]*)\(window\)(\}catch)/g, "$1void 0$3");
  return s;
}

function onBeforeRequest(details) {
  // Intercept the bundle pinned by the signed policy; also intercept guard-shaped names that
  // do NOT match yet (policy arrived late / guard rotated) so the mismatch is reported instead
  // of silently leaving the guard unpatched.
  const m = /^https:\/\/shootingpoint\.xyz\/bundle\/([A-Za-z0-9_-]+\.js)(?:\?|$)/.exec(details.url);
  if (!m) return {};
  const isPinned = m[1] === activeGuardFile;
  const guardShaped = GUARD_SHAPED_RE.test(m[1]);
  const isBase = /^pb-base-[A-Za-z0-9_-]+\.js$/.test(m[1]);
  if (!isPinned && !guardShaped && !isBase) {
    return {};
  }

  let filter;
  try {
    filter = browser.webRequest.filterResponseData(details.requestId);
  } catch (e) {
    reportStatus("filter_unavailable", { error: String(e) });
    return {};
  }

  const chunks = [];
  let total = 0;
  let finished = false;

  async function finish() {
    if (finished) return;
    finished = true;
    const data = new Uint8Array(total);
    let offset = 0;
    for (const c of chunks) { data.set(c, offset); offset += c.length; }

    try {
      const fileName = details.url.split("/").pop().split("?")[0];
      let sha = "";
      try { sha = await sha256Hex(data); } catch (e) { }
      let out = data;

      if (isBase) {
        try {
          const src = new TextDecoder("utf-8").decode(data);
          const shield = appendWireShield(src);
          const fpsBoot = fpsBootSource();
          const outStr = fpsBoot + "\n" + MOBILE_BYPASS_SRC + "\n" + (shield.ok ? shield.src : src);
          if (shield.ok) {
            wireShieldActive = true;
            reportStatus("wire_shield_injected", { file: fileName, chatVar: shield.chatVar, bytes: outStr.length });
          } else {
            reportStatus("wire_shield_pattern_missing", { file: fileName, why: shield.why });
          }
          const merged = new TextEncoder().encode(outStr);
          filter.write(merged); filter.close();
          reportStatus("mobile_bypass_injected", { file: fileName, bytes: merged.length, wireShield: shield.ok });
        } catch (eBase) {
          try { filter.write(data); filter.close(); } catch (eBase2) { }
        }
        return;
      }

      let matched = fileName === activeGuardFile && sha === activeGuardSha256;
      if (!matched && GUARD_SHAPED_RE.test(fileName)) {
        /* Guard auto: this build is newer than the last pin we saw — read the signed policy
           now and patch it in place when the live bytes match the policy sha. */
        const p = await fetchGuardPolicy(true);
        const pf = p && typeof p.file === "string" ? p.file.trim() : "";
        const ps = p && typeof p.sha256 === "string" ? p.sha256.trim().toLowerCase() : "";
        if (pf.toLowerCase() === fileName.toLowerCase() && ps === sha) matched = true;
      }
      if (matched) {
        const src = new TextDecoder("utf-8").decode(data);
        const patched = patchGuardSource(src);
        if (patched !== null) {
          out = new TextEncoder().encode(patched);
          guardPassed = true;
          /* Same reason as the iOS path: shield from the moment the guard is verified. */
          try { acTick(true); } catch (eAc) { }
          reportStatus("guard_patched", { file: fileName, bytes: out.length, sha: sha.slice(0, 12), fullSha: sha });
        } else {
          guardPassed = false;
          stopAimLoop(false);
          stopCtrlLoop();
          reportStatus("guard_pattern_missing", { file: fileName, sha: sha.slice(0, 12), fullSha: sha });
        }
      } else {
        guardPassed = false;
        stopAimLoop(false);
        stopCtrlLoop();
        reportStatus("guard_unverified", { file: fileName, sha: sha.slice(0, 12), fullSha: sha });
      }

      filter.write(out);
      filter.close();
    } catch (e) {
      guardPassed = false;
      try { filter.write(data); filter.close(); } catch (e2) { }
    }
  }

  filter.ondata = (event) => {
    if (event.data && event.data.byteLength) {
      const copy = new Uint8Array(event.data);
      chunks.push(copy);
      total += copy.length;
    }
  };
  filter.onstop = () => { finish(); };
  filter.onerror = () => {
    reportStatus("filter_error", { error: "stream" });
    try { filter.disconnect(); } catch (e) { }
  };
  return {};
}

try {
  browser.webRequest.onBeforeRequest.addListener(
    onBeforeRequest,
    { urls: ["https://shootingpoint.xyz/*"], types: ["script"] },
    ["blocking"]
  );
} catch (e) {
  reportStatus("webrequest_unavailable", { error: String(e) });
}

// Runs in the page's MAIN world. Read-only: only reads __pb/actors/camera/canvas rect.
function probeMain(opts) {
  "use strict";
  try {
    const wantBones = !opts || opts.bones !== false;
    const maxDist = (opts && opts.maxDist > 0) ? opts.maxDist : 0;
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) { }
      /* The match lives in a same-origin iframe and the game publishes its own realm
         accessor on the top frame. Prefer that over scanning window.frames: it is cheaper
         and it does not depend on the host-flag debug handles being installed. */
      try { const mf = w.__pbMatchFrame; if (mf && typeof mf.win === "function") { const fw = mf.win(); if (fw && fw.__pb) return fw; } } catch (e) { }
      try {
        const frames = w.frames;
        for (let i = 0; i < frames.length; i++) {
          if (frames[i] === w) continue;
          const r = findPb(frames[i], d + 1);
          if (r) return r;
        }
      } catch (e) { }
      return null;
    }

    function readHookFps(win) {
      try {
        const s = win.__pbFpsUnlock;
        if (!s) return { g: 0, n: 0 };
        return { g: (s.fps > 0 ? Math.round(s.fps) : 0), n: (s.nativeFps > 0 ? Math.round(s.nativeFps) : 0) };
      } catch (e) { return { g: 0, n: 0 }; }
    }
    const topFps = readHookFps(window);
    let hookFps = topFps.g > 0 ? topFps.g : topFps.n;
    const host = findPb(window, 0);
    if (!host || !host.__pb) {
      const tw = window.innerWidth || 0, th = window.innerHeight || 0;
      return { ok: false, why: "no-pb", fps: hookFps, hidden: false, w: tw, h: th, rx: 0, ry: 0, rw: tw, rh: th, fov: 0, me: null, players: [] };
    }
    const pb = host.__pb;
    const w = host.innerWidth || 0;
    const h = host.innerHeight || 0;
    if (!w || !h) return { ok: false, why: "no-viewport", fps: hookFps };

    let perf = null;
    try { perf = host.__pbgPerf || null; } catch (e) { }
    if (!perf) {
      perf = { rect: null, rectAt: 0, bones: new WeakMap(), boneMaps: new WeakMap() };
      try { Object.defineProperty(host, "__pbgPerf", { value: perf, enumerable: false, configurable: true, writable: true }); } catch (e) { }
    }
    const nowMs = (typeof performance !== "undefined" && performance && typeof performance.now === "function") ? performance.now() : Date.now();
    let cr = perf.rect;
    if (!cr || nowMs - perf.rectAt > 750 || cr.vw !== w || cr.vh !== h) {
      let rx0 = 0, ry0 = 0, rw0 = w, rh0 = h;
      try {
        const list = host.document ? host.document.querySelectorAll("canvas") : [];
        let best = null, bestArea = 0;
        for (let i = 0; i < list.length; i++) {
          const cv = list[i];
          const rc = cv.getBoundingClientRect();
          const area = rc.width * rc.height;
          if (area > bestArea) { bestArea = area; best = cv; }
        }
        if (best) {
          const rc = best.getBoundingClientRect();
          if (rc.width > 16 && rc.height > 16 && bestArea > w * h * 0.05) {
            rx0 = rc.left; ry0 = rc.top; rw0 = rc.width; rh0 = rc.height;
          }
        }
      } catch (e) { }
      cr = { x: rx0, y: ry0, w: rw0, h: rh0, vw: w, vh: h };
      perf.rect = cr; perf.rectAt = nowMs;
    }
    const rx = cr.x, ry = cr.y, rw = cr.w, rh = cr.h;

    // FPS counter: game-frame scheduler fps if available, otherwise the native rAF monitor fps.
    try {
      const hostFps = readHookFps(host);
      if (hostFps.g > 0) hookFps = hostFps.g;
      else if (hookFps === 0 && hostFps.n > 0) hookFps = hostFps.n;
    } catch (eFps) { }

    // Hidden/occluded page: skip the whole actor + bone scan (nothing on screen to draw).
    try {
      if (host.document && host.document.hidden === true) {
        return { ok: true, hidden: true, fps: hookFps, w: w, h: h, rx: rx, ry: ry, rw: rw, rh: rh, fov: 0, me: null, players: [] };
      }
    } catch (eHid) { }

    // ESP off but FPS counter on: return the light frame only.
    if (opts && opts.esp === false) {
      return { ok: true, hidden: false, fps: hookFps, w: w, h: h, rx: rx, ry: ry, rw: rw, rh: rh, fov: 0, me: null, players: [] };
    }

    const cam = pb.camera || (pb.player && pb.player.camera) || null;
    const vmi = cam && cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
    const pm = cam && cam.projectionMatrix && cam.projectionMatrix.elements;
    const ce = cam && cam.matrixWorld && cam.matrixWorld.elements;
    const camX = ce ? ce[12] : 0;
    const camY = ce ? ce[13] : 0;
    const camZ = ce ? ce[14] : 0;

    function finite3(x, y, z) {
      return typeof x === "number" && typeof y === "number" && typeof z === "number" &&
        isFinite(x) && isFinite(y) && isFinite(z);
    }
    function finiteNum(v) {
      return (typeof v === "number" && isFinite(v)) ? v : null;
    }
    function proj(x, y, z) {
      if (!vmi || !pm) return null;
      const a0 = vmi[0] * x + vmi[4] * y + vmi[8] * z + vmi[12];
      const a1 = vmi[1] * x + vmi[5] * y + vmi[9] * z + vmi[13];
      const a2 = vmi[2] * x + vmi[6] * y + vmi[10] * z + vmi[14];
      const a3 = vmi[3] * x + vmi[7] * y + vmi[11] * z + vmi[15];
      const b0 = pm[0] * a0 + pm[4] * a1 + pm[8] * a2 + pm[12] * a3;
      const b1 = pm[1] * a0 + pm[5] * a1 + pm[9] * a2 + pm[13] * a3;
      const b2 = pm[2] * a0 + pm[6] * a1 + pm[10] * a2 + pm[14] * a3;
      const b3 = pm[3] * a0 + pm[7] * a1 + pm[11] * a2 + pm[15] * a3;
      if (!(b3 > 0.0001)) return { x: 0, y: 0, vis: false, behind: true };
      const nx = b0 / b3;
      const ny = b1 / b3;
      if (!isFinite(nx) || !isFinite(ny)) return { x: 0, y: 0, vis: false, behind: true };
      return {
        x: rx + (nx * 0.5 + 0.5) * rw,
        y: ry + (-ny * 0.5 + 0.5) * rh,
        vis: nx >= -1.25 && nx <= 1.25 && ny >= -1.25 && ny <= 1.25
      };
    }

    // Bone names used by PBStealth PC AimJs/TriggerJs (Bip01_ prefix or plain names).
    const BONE_GROUPS = perf.boneGroups || (perf.boneGroups = [
      ['Head'],
      ['Neck'],
      ['Spine3', 'Spine2', 'Spine', 'Chest'],
      ['Pelvis', 'Hips', 'Root'],
      ['L_UpperArm'], ['L_Forearm'], ['L_Hand'],
      ['R_UpperArm'], ['R_Forearm'], ['R_Hand'],
      ['L_Thigh'], ['L_Calf'], ['L_Foot'],
      ['R_Thigh'], ['R_Calf'], ['R_Foot']
    ]);
    const boneCache = perf.bones;
    function bonePoints(a) {
      const out = new Array(BONE_GROUPS.length).fill(null);
      let r = null;
      try { r = a.visualRoot || (a.visual && a.visual.root); } catch (e) { }
      if (!r || typeof r.traverse !== "function") return out;
      try {
        let entry = null;
        try { entry = boneCache.get(r); } catch (e) { }
        if (!entry || nowMs - entry.t > 30000) {
          const found = {};
          r.traverse(function (n) {
            if (!n || n.isBone !== true) return;
            const nm = n.name || "";
            if (!nm) return;
            if (!found[nm]) found[nm] = n;
            if (nm.indexOf("Bip01_") === 0) {
              const short = nm.slice(6);
              if (!found[short]) found[short] = n;
            }
          });
          const picked = new Array(BONE_GROUPS.length).fill(null);
          let any = false;
          for (let g = 0; g < BONE_GROUPS.length; g++) {
            const group = BONE_GROUPS[g];
            for (let k = 0; k < group.length; k++) {
              if (found[group[k]]) { picked[g] = found[group[k]]; any = true; break; }
            }
          }
          entry = { t: nowMs, picked: picked, any: any };
          try { boneCache.set(r, entry); } catch (e) { }
        }
        if (!entry.any) return out;
        // Only refresh matrices manually when the game paused auto-updates (PVS-culled actors).
        const gated = r.matrixWorldAutoUpdate === false;
        if (gated) {
          r.matrixWorldAutoUpdate = true;
          try {
            if (r.updateWorldMatrix) r.updateWorldMatrix(true, true);
          } finally {
            r.matrixWorldAutoUpdate = false;
          }
        }
        const picked = entry.picked;
        for (let g = 0; g < picked.length; g++) {
          const b = picked[g];
          if (!b) continue;
          const be = b.matrixWorld && b.matrixWorld.elements;
          if (!be || !isFinite(be[12]) || !isFinite(be[13]) || !isFinite(be[14])) continue;
          const bp = proj(be[12], be[13], be[14]);
          if (bp && !bp.behind) out[g] = [bp.x, bp.y];
        }
      } catch (e) { }
      return out;
    }
    function posOf(a) {
      const root = a.visualRoot || (a.visual && a.visual.root);
      if (root) {
        try {
          const p = root.position;
          if (p && finite3(p.x, p.y, p.z) && !(p.x === 0 && p.z === 0) && (!root.parent || root.parent.isScene)) {
            return [p.x, p.y, p.z];
          }
          const e = root.matrixWorld && root.matrixWorld.elements;
          if (e && finite3(e[12], e[13], e[14]) && !(e[12] === 0 && e[14] === 0)) {
            return [e[12], e[13], e[14]];
          }
        } catch (e) { }
      }
      const p = a.pos || a.curFeet || a.visualFeet || a.position;
      if (!p) return null;
      if (Array.isArray(p)) return [p[0], p[1], p[2]];
      return [p.x, p.y, p.z];
    }

    let actors = [];
    try {
      actors = (typeof pb.actors === "function" && pb.actors()) || [];
    } catch (e) {
      return { ok: false, why: "actors" };
    }

    const me = pb.me || null;
    const players = [];
    for (let i = 0; i < actors.length && i < 64; i++) {
      const a = actors[i];
      if (!a || a === me) continue;
      if (a.alive === false) continue;
      if (a.networkVisible === false) continue;
      const p = posOf(a);
      if (!p || !finite3(p[0], p[1], p[2])) continue;
      if (p[0] === 0 && p[2] === 0) continue;

      let crouch = false;
      try {
        crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === "function" ? a.isCrouching() : false));
      } catch (e) { }
      const headY = p[1] + 1.63 * (crouch ? 0.66 : 1);
      const feet = proj(p[0], p[1], p[2]);
      const head = proj(p[0], headY, p[2]);
      if (!feet || !head) continue;
      if (feet.behind || head.behind) continue;
      // On-screen culling: only pack targets whose box can actually be seen in the viewport.
      {
        const pad = 72;
        const bx0 = Math.min(feet.x, head.x), bx1 = Math.max(feet.x, head.x);
        const by0 = Math.min(feet.y, head.y), by1 = Math.max(feet.y, head.y);
        const bw = Math.max(14, (by1 - by0) * 0.35);
        if (bx1 + bw < rx - pad || bx0 - bw > rx + rw + pad || by1 < ry - pad || by0 > ry + rh + pad) continue;
      }

      const dx = p[0] - camX;
      const dy = p[1] + 1.0 - camY;
      const dz = p[2] - camZ;
      const dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (maxDist > 0 && dist > maxDist) continue;
      const rec = {
        n: String(a.name || a.nick || a.id || "").slice(0, 32),
        t: (a.team === 0 || a.team === 1) ? a.team : null,
        hp: finiteNum(a.hp),
        mx: finiteNum(a.maxHp),
        al: true,
        fx: feet.x,
        fy: feet.y,
        hx: head.x,
        hy: head.y,
        vis: !!(feet.vis && head.vis),
        d: dist
      };
      if (wantBones) {
        const bn = bonePoints(a);
        let hasBones = false;
        for (let b = 0; b < bn.length; b++) { if (bn[b]) { hasBones = true; break; } }
        if (hasBones) {
          // GeckoView native ports reject nested arrays (Bug 1681638), so encode as a flat string.
          const packed = [];
          for (let b = 0; b < bn.length; b++) {
            packed.push(bn[b] ? Math.round(bn[b][0]) + "," + Math.round(bn[b][1]) : "");
          }
          rec.bn = packed.join(";");
        }
      }
      players.push(rec);
    }

    let meOut = null;
    if (me) {
      meOut = {
        t: (me.team === 0 || me.team === 1) ? me.team : null,
        al: me.alive !== false,
        hp: finiteNum(me.hp),
        mx: finiteNum(me.maxHp)
      };
    }
    return { ok: true, hidden: false, fps: hookFps, w, h, rx, ry, rw, rh, fov: (cam && typeof cam.fov === "number") ? cam.fov : 0, me: meOut, players };
  } catch (e) {
    return { ok: false, why: String((e && e.message) || e) };
  }
}

async function pollOnce() {
  if (polling) return;
  if (tabId === null) { pollTimer = null; return; }
  polling = true;
  const targetTab = tabId;
  let nextDelay = guardPassed ? POLL_IDLE_MS : 100;
  try {
    // Guard preflight gate: never read the page until the expected guard is patched.
    if (!guardPassed) return;
    acTick();
    if (!pollEspOn && !pollFps) return;
    const t0 = Date.now();
    const results = await withTimeout(browser.scripting.executeScript({
      target: { tabId: targetTab },
      world: "MAIN",
      func: probeMain,
      args: [{ esp: pollEspOn, bones: pollBones, maxDist: pollMaxDist }]
    }), EXEC_TIMEOUT_MS);
    const cost = Math.max(0, Date.now() - t0);
    if (tabId !== targetTab) return;
    const first = results && results[0];
    if (!first) return;
    if (first.error) {
      nextDelay = POLL_ERROR_MS;
      reportStatus("probe_error", { error: String(first.error.message || first.error) });
      return;
    }
    const value = first.result;
    if (value && typeof value === "object" && guardPassed) {
      if (typeof value.fov === "number" && value.fov > 1 && value.fov <= 140 && value.fov > aimBaseFov) {
        aimBaseFov = value.fov;
      }
      if (aimBaseFov > 0) value.baseFov = aimBaseFov;
      report("frame", { data: value });
      // Adaptive pacing: spend the budget on visible work, coast when the page is hidden or empty.
      if (!pollEspOn) nextDelay = POLL_FPS_MS;
      else if (!value.ok) nextDelay = value.why === "no-pb" ? 200 : POLL_ERROR_MS;
      else if (value.hidden) nextDelay = POLL_HIDDEN_MS;
      else if (!Array.isArray(value.players) || value.players.length === 0) nextDelay = POLL_IDLE_MS;
      else {
        // Native-friendly adaptive pacing: fast (up to ~60 Hz) when probe is cheap, back off
        // proportionally when many bones/targets are on screen so the game keeps its frame time.
        const target = Math.min(POLL_SLOW_MS, Math.max(POLL_FAST_MS, cost * POLL_BUDGET_MUL));
        nextDelay = Math.max(0, target - cost);
      }
    } else {
      nextDelay = POLL_ERROR_MS;
    }
  } catch (e) {
    nextDelay = POLL_ERROR_MS;
    const now = Date.now();
    if (now - lastExecErrAt > 5000) {
      lastExecErrAt = now;
      reportStatus("probe_unavailable", { error: String((e && e.message) || e) });
    }
  } finally {
    polling = false;
    if (tabId !== null && pollEnabled && pollTimer !== null) {
      pollTimer = setTimeout(pollOnce, guardPassed ? ((pollEspOn || pollFps) ? nextDelay : POLL_ESP_OFF_MS) : 100);
    } else {
      pollTimer = null;
    }
  }
}

function startPolling() {
  if (!pollEnabled || pollTimer !== null) return;
  pollTimer = PENDING_TIMER;
  pollOnce();
}

function stopPolling() {
  if (pollTimer !== null && pollTimer !== PENDING_TIMER) clearTimeout(pollTimer);
  pollTimer = null;
}

function applyPollConfig(msg) {
  const m = msg || {};
  if (typeof m.esp === "boolean") pollEspOn = m.esp;
  if (typeof m.fps === "boolean") pollFps = m.fps;
  if (typeof m.bones === "boolean") pollBones = m.bones;
  const md = Number(m.maxDist);
  if (Number.isFinite(md) && md >= 0) pollMaxDist = md;
  pollEnabled = m.enabled !== false;
  if (!pollEnabled || (!pollEspOn && !pollFps)) stopPolling();
  else if (tabId !== null) startPolling();
}

function resetPageState(stopConfig) {
  wireShieldActive = false;
  stopPolling();
  stopAimLoop(false);
  stopCtrlLoop();
  aimHist = {};
  aimBaseFov = 0;
  aimPrefer = "";
  aimLockAt = 0;
  aimLastAt = 0;
  aimLastSig = "";
  aimLastReportAt = 0;
  ctrlLastAt = 0;
  ctrlLastSig = "";
  ctrlLastReportAt = 0;
  lastExecErrAt = 0;
  if (stopConfig) {
    aimCfg = null;
    ctrlCfg = null;
  }
}

browser.runtime.onMessage.addListener((message, sender) => {
  if (!message || typeof message !== "object") return;
  if (sender && sender.id && browser.runtime && browser.runtime.id && sender.id !== browser.runtime.id) return;
  const tab = (sender && sender.tab && typeof sender.tab.id === "number") ? sender.tab.id : null;
  if (tab === null) return;

  if (message.type === "pb-gecko-page-ready") {
    const pid = message.id == null ? null : String(message.id);
    const isNewPage = tabId !== tab || (pid === null ? activePageId !== null : pid !== activePageId);
    if (isNewPage) {
      resetPageState(true);
      guardPassed = false;
    }
    activePageId = pid;
    tabId = tab;
    try { pushFpsToPage(); } catch (eFps) { }
    /* Guard auto: refresh the signed policy on every fresh page (throttled 30 s). */
    try { fetchGuardPolicy(false); } catch (e) { }
    reportStatus("page_ready", { tabId: tab });
    if (guardPassed && ctrlCfg && ctrlCfg.enabled) startCtrlLoop();
    return Promise.resolve({ ok: true, type: "page_ready" });
  }

  if (message.type === "pb-gecko-page-gone") {
    const pid = message.id == null ? null : String(message.id);
    if (tabId !== null && tabId !== tab) return Promise.resolve({ ok: false });
    if (pid !== null && activePageId !== null && pid !== activePageId) return Promise.resolve({ ok: false });
    resetPageState(true);
    tabId = null;
    activePageId = null;
    guardPassed = false;
    return Promise.resolve({ ok: true, type: "page_gone" });
  }
  return;
});

function clampNum(v, lo, hi, dflt) {
  const n = Number(v);
  if (!Number.isFinite(n)) return dflt;
  return Math.max(lo, Math.min(hi, n));
}

function numOrNull(v) {
  return (typeof v === "number" && Number.isFinite(v)) ? v : null;
}

// Runs in the page's MAIN world every aim tick. Ported from PBStealth PC Probe.AimJs
// (camera projection, PART_BONES, optional raycast occlusion, lead/track, game addLook).
function aimStep(cfg, dtMs) {
  "use strict";
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) { }
      /* The match lives in a same-origin iframe and the game publishes its own realm
         accessor on the top frame. Prefer that over scanning window.frames: it is cheaper
         and it does not depend on the host-flag debug handles being installed. */
      try { const mf = w.__pbMatchFrame; if (mf && typeof mf.win === "function") { const fw = mf.win(); if (fw && fw.__pb) return fw; } } catch (e) { }
      try {
        const frames = w.frames;
        for (let i = 0; i < frames.length; i++) {
          const r = findPb(frames[i], d + 1);
          if (r) return r;
        }
      } catch (e) { }
      return null;
    }
    const h = findPb(window, 0);
    if (!h || !h.__pb) return JSON.stringify({ ok: false, why: "no-pb" });
    const pb = h.__pb;
    let perf = null;
    try { perf = h.__pbgPerf || null; } catch (e) { }
    if (!perf) {
      perf = { rect: null, rectAt: 0, bones: new WeakMap(), boneMaps: new WeakMap() };
      try { Object.defineProperty(h, "__pbgPerf", { value: perf, enumerable: false, configurable: true, writable: true }); } catch (e) { }
    }
    const nowMs = (typeof performance !== "undefined" && performance && typeof performance.now === "function") ? performance.now() : Date.now();
    if (!pb.player || typeof pb.player.addLook !== "function") return JSON.stringify({ ok: false, why: "no-addLook" });
    if (!pb.me || pb.me.alive === false) return JSON.stringify({ ok: false, why: "dead" });
    const cam = pb.camera || pb.player.camera;
    if (!cam || !cam.matrixWorld) return JSON.stringify({ ok: false, why: "no-cam" });
    try {
      if (cam.updateWorldMatrix) cam.updateWorldMatrix(true, false);
      const inv = cam.matrixWorldInverse;
      if (inv && inv.copy && cam.matrixWorld && cam.matrixWorld.invert) inv.copy(cam.matrixWorld).invert();
    } catch (e) { }

    const e = cam.matrixWorld.elements;
    const cx = e[12], cy = e[13], cz = e[14];
    const visibleOnly = cfg.visibleOnly !== false;
    const prefer = String(cfg.prefer || "");
    const boneMode = String(cfg.bone || "head");
    const blockSet = new Set(String(cfg.block || "").split(",").map(x => x.trim()).filter(Boolean));
    const pvNum = Number(cfg.predictMs);
    const predictMs = Number.isFinite(pvNum) ? Math.max(0, Math.min(250, pvNum)) : 0;
    const tvNum = Number(cfg.track);
    const trackMul = Number.isFinite(tvNum) ? Math.max(0, Math.min(1.5, tvNum)) : 1;
    const histObj = (cfg.history && typeof cfg.history === "object") ? cfg.history : {};
    const vw = h.innerWidth || 1, vh = h.innerHeight || 1;

    let cr = perf.rect;
    if (!cr || nowMs - perf.rectAt > 750 || cr.vw !== vw || cr.vh !== vh) {
      let rx0 = 0, ry0 = 0, rw0 = vw, rh0 = vh;
      try {
        const doc = h.document;
        const list = doc ? doc.querySelectorAll("canvas") : [];
        let bestCv = null, bestArea = 0;
        for (const cv of list) {
          const rc = cv.getBoundingClientRect();
          const area = rc.width * rc.height;
          if (area > bestArea) { bestArea = area; bestCv = cv; }
        }
        if (bestCv) {
          const rc = bestCv.getBoundingClientRect();
          if (rc.width > 16 && rc.height > 16 && bestArea > vw * vh * 0.05) {
            rx0 = rc.left; ry0 = rc.top; rw0 = rc.width; rh0 = rc.height;
          }
        }
      } catch (e) { }
      cr = { x: rx0, y: ry0, w: rw0, h: rh0, vw: vw, vh: vh };
      perf.rect = cr; perf.rectAt = nowMs;
    }
    const rect = cr;
    const centerX = rect.x + rect.w / 2, centerY = rect.y + rect.h / 2;

    const fovCss = Number(cfg.fov) || 8;
    const fovMode = cfg.fovMode === "px" ? "px" : "deg";
    const baseFov = Number(cfg.baseFov) || 0;
    const fovFull = fovMode === "deg" ? fovCss >= 175 : false;
    let radiusCss;
    if (fovMode === "deg") {
      const deg = Math.max(0.1, Math.min(179, fovCss)) * Math.PI / 180;
      const base = ((baseFov > 10 ? baseFov : (cam.fov || 70))) * Math.PI / 180;
      radiusCss = Math.tan(deg / 2) / Math.tan(base / 2) * (rect.h / 2);
      if (fovFull) radiusCss = Math.hypot(rect.w, rect.h);
    } else {
      radiusCss = fovCss;
    }
    const R2 = radiusCss * radiusCss;

    const PART_BONES = {
      head: ["Head"], neck: ["Neck"], chest: ["Spine3", "Spine2", "Spine", "Chest"],
      pelvis: ["Pelvis", "Hips", "Root"], upperarm: ["L_UpperArm", "R_UpperArm"],
      forearm: ["L_Forearm", "R_Forearm"], hand: ["L_Hand", "R_Hand"],
      thigh: ["L_Thigh", "R_Thigh"], shin: ["L_Calf", "R_Calf"], foot: ["L_Foot", "R_Foot"],
      lhand: ["L_Hand"], rhand: ["R_Hand"], lfoot: ["L_Foot"], rfoot: ["R_Foot"]
    };
    const PART_HEIGHT = { head: 1.63, neck: 1.48, chest: 1.25, pelvis: 0.98, upperarm: 1.35, forearm: 1.12, hand: 0.98, thigh: 0.78, shin: 0.45, foot: 0.12, lhand: 0.98, rhand: 0.98, lfoot: 0.12, rfoot: 0.12 };
    const AUTO_ORDER = ["head", "neck", "chest", "pelvis", "thigh", "shin", "foot", "upperarm", "forearm", "hand"];

    const vmi = cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
    const pm = cam.projectionMatrix && cam.projectionMatrix.elements;
    function proj(x, y, z) {
      if (!vmi || !pm) return null;
      const a0 = vmi[0] * x + vmi[4] * y + vmi[8] * z + vmi[12];
      const a1 = vmi[1] * x + vmi[5] * y + vmi[9] * z + vmi[13];
      const a2 = vmi[2] * x + vmi[6] * y + vmi[10] * z + vmi[14];
      const a3 = vmi[3] * x + vmi[7] * y + vmi[11] * z + vmi[15];
      const b0 = pm[0] * a0 + pm[4] * a1 + pm[8] * a2 + pm[12] * a3;
      const b1 = pm[1] * a0 + pm[5] * a1 + pm[9] * a2 + pm[13] * a3;
      const b2 = pm[2] * a0 + pm[6] * a1 + pm[10] * a2 + pm[14] * a3;
      const b3 = pm[3] * a0 + pm[7] * a1 + pm[11] * a2 + pm[15] * a3;
      if (!(b3 > 0.0001)) return null;
      const ndx = b0 / b3, ndy = b1 / b3, ndz = b2 / b3;
      if (ndz < -1 || ndz > 1) return null;
      return { x: rect.x + (ndx * 0.5 + 0.5) * rect.w, y: rect.y + (-ndy * 0.5 + 0.5) * rect.h };
    }

    function freshUpdateAim(node, r) {
      if (!node) return;
      const gated = r && r.matrixWorldAutoUpdate === false;
      if (gated) r.matrixWorldAutoUpdate = true;
      try { node.updateWorldMatrix(true, false); } finally { if (gated) r.matrixWorldAutoUpdate = false; }
    }
    const boneCache = perf.boneMaps;
    function boneMapOf(r) {
      if (!r) return null;
      let e = null;
      try { e = boneCache.get(r); } catch (e1) { }
      if (e && nowMs - e.t <= 5000) return e;
      if (typeof r.traverse !== "function") return null;
      const map = {};
      try {
        r.traverse(function (n) {
          if (!n || n.isBone !== true) return;
          const nm = n.name || "";
          if (!nm) return;
          if (!map[nm]) map[nm] = n;
          if (nm.indexOf("Bip01_") === 0) {
            const short = nm.slice(6);
            if (!map[short]) map[short] = n;
          }
        });
      } catch (e2) { }
      e = { t: nowMs, map: map };
      try { boneCache.set(r, e); } catch (e3) { }
      return e;
    }
    function boneWorld(r, name) {
      if (!r) return null;
      let b = null;
      try {
        const e = boneMapOf(r);
        if (e && e.map) b = e.map["Bip01_" + name] || e.map[name] || null;
        if (!b && r.getObjectByName) b = r.getObjectByName("Bip01_" + name) || r.getObjectByName(name);
        if (!b && r.traverse) r.traverse(function (n) {
          if (!b && n.isBone === true && (n.name === name || n.name === "Bip01_" + name)) b = n;
        });
      } catch (e) { }
      if (!b) return null;
      try { freshUpdateAim(b, r); } catch (e) { }
      const be = b.matrixWorld && b.matrixWorld.elements;
      if (be && Number.isFinite(be[12]) && Number.isFinite(be[13]) && Number.isFinite(be[14])) return [be[12], be[13], be[14]];
      return null;
    }
    function feetWorld(r, a) {
      if (r) {
        try {
          freshUpdateAim(r, r);
          const re = r.matrixWorld && r.matrixWorld.elements;
          if (re && Number.isFinite(re[12]) && Number.isFinite(re[13]) && Number.isFinite(re[14])) return [re[12], re[13], re[14]];
        } catch (e) { }
      }
      const p2 = a.pos || a.position || a.curFeet || a.visualFeet;
      if (!p2) return null;
      return Array.isArray(p2) ? [p2[0], p2[1], p2[2]] : [p2.x, p2.y, p2.z];
    }
    function partPoints(r, a, part) {
      const names = PART_BONES[part] || ["Head"];
      const out = [];
      for (const nm of names) { const w = boneWorld(r, nm); if (w) out.push(w); }
      if (out.length) return out;
      const f = feetWorld(r, a);
      if (!f) return out;
      let crouch = false;
      try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === "function" ? a.isCrouching() : false)); } catch (e) { }
      const hh = (PART_HEIGHT[part] != null ? PART_HEIGHT[part] : 1.63) * (crouch ? 0.66 : 1);
      out.push([f[0], f[1] + hh, f[2]]);
      return out;
    }
    function aimParts() {
      if (boneMode === "auto") return AUTO_ORDER.filter(p2 => !blockSet.has(p2));
      if (blockSet.has(boneMode)) return AUTO_ORDER.filter(p2 => !blockSet.has(p2));
      return [boneMode];
    }
    const parts = aimParts();
    const stepSec = Math.max(1, Number(dtMs) || 16) / 1000;
    function predictPoint(id, cur) {
      if (!(predictMs > 0)) return cur;
      const hist = histObj && histObj[id];
      if (!hist || !hist.length) return cur;
      const pts = hist.slice(-6);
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

    // Live game 2026-12: bots call world.castRay(ray, dist - 0.1, true, undefined, 0xFFFF0001)
    // with character colliders excluded by group. Keep ray close to the full eye->bone span;
    // the old 0.35 m end short-stop could miss thin cover beside the target.
    function blocked(ox, oy, oz, tx, ty, tz, dist) {
      if (dist < 1.0) return false;
      try {
        const R = (pb.R && pb.R.Ray) || (pb.player && pb.player.RAPIER && pb.player.RAPIER.Ray) ||
          (pb.player && pb.player.R && pb.player.R.Ray);
        const world = pb.world || (pb.player && (pb.player.world || (pb.player.RAPIER && pb.player.RAPIER.world)));
        if (!R || !world || typeof world.castRay !== "function") return null;
        const dx = tx - ox, dy = ty - oy, dz = tz - oz;
        const len = Math.hypot(dx, dy, dz) || dist;
        const nx = dx / len, ny = dy / len, nz = dz / len;
        const shift = Math.min(0.03, Math.max(0, len - 0.2));
        const sx = ox + nx * shift, sy = oy + ny * shift, sz = oz + nz * shift;
        const maxToi = Math.max(0.01, len - shift - 0.05);
        const hc = pb.hitColliders || (pb.player && pb.player.hitColliders) || null;
        function isChar(c) {
          if (!c) return false;
          try {
            if (hc && hc.byHandle && typeof hc.byHandle.get === "function") {
              const hb = hc.byHandle.get(c.handle);
              if (hb && hb.actor) return true;
            }
          } catch (eB) { }
          try {
            if (hc && typeof hc.resolve === "function") { if (hc.resolve(c)) return true; }
          } catch (eA) { }
          return false;
        }
        const notGlass = (pb.notGlass && typeof pb.notGlass === "function") ? pb.notGlass : null;
        const filter = function (c) {
          if (isChar(c)) return false;
          if (notGlass) {
            try { if (!notGlass(c)) return false; } catch (eC) { }
          }
          return true;
        };
        const own = (pb.player && (pb.player.collider || (pb.player.body && pb.player.body.collider))) ||
          (pb.me && pb.me.collider) || pb.meCollider || null;
        const ownBody = (pb.player && (pb.player.rigidBody || pb.player.body)) || null;
        const groups = (typeof pb.occlusionGroups === "number" ? pb.occlusionGroups
          : typeof pb.occlusionFilterGroups === "number" ? pb.occlusionFilterGroups
            : 4294901761); // u32 0xFFFF0001, current game's "ne" / WORLD_ONLY group
        const ray = new R({ x: sx, y: sy, z: sz }, { x: nx, y: ny, z: nz });
        const hit = world.castRay(ray, maxToi, true, undefined, groups, own, ownBody, filter);
        if (!hit) return false;
        const hcol = hit.collider || (hit.raid && hit.raid.collider) || null;
        if (hcol && own && hcol === own) return false;
        return true;
      } catch (eA) {
        return null;
      }
    }

    function aimBasePos(a, r) {
      if (r) {
        try {
          const e = r.matrixWorld && r.matrixWorld.elements;
          if (e && Number.isFinite(e[12]) && Number.isFinite(e[13]) && Number.isFinite(e[14]) && !(e[12] === 0 && e[14] === 0)) {
            return [e[12], e[13], e[14]];
          }
        } catch (eP0) { }
        try {
          const pp = r.position;
          if (pp && Number.isFinite(pp.x) && Number.isFinite(pp.y) && Number.isFinite(pp.z) && !(pp.x === 0 && pp.z === 0)) {
            return [pp.x, pp.y, pp.z];
          }
        } catch (eP1) { }
      }
      const p2 = a.pos || a.position || a.curFeet || a.visualFeet;
      if (!p2) return null;
      if (Array.isArray(p2)) return (Number.isFinite(p2[0]) && Number.isFinite(p2[1]) && Number.isFinite(p2[2])) ? p2 : null;
      return (Number.isFinite(p2.x) && Number.isFinite(p2.y) && Number.isFinite(p2.z)) ? [p2.x, p2.y, p2.z] : null;
    }
    function segDist2(px, py, ax, ay, bx, by) {
      const vx = bx - ax, vy = by - ay;
      const wx = px - ax, wy = py - ay;
      const l2 = vx * vx + vy * vy;
      let t = l2 > 1e-6 ? (wx * vx + wy * vy) / l2 : 0;
      if (t < 0) t = 0; else if (t > 1) t = 1;
      const ddx = px - (ax + vx * t), ddy = py - (ay + vy * t);
      return ddx * ddx + ddy * ddy;
    }

    const me = pb.me;
    let list = [];
    try { list = (pb.actors && pb.actors()) || []; } catch (e) { }
    let best = null;
    let inRing = 0, blockedCount = 0;
    const heads = {};
    for (let ai = 0; ai < list.length; ai++) {
      const a = list[ai];
      if (!a || a === me || a.alive === false || a.networkVisible === false) continue;
      if (a.team != null && me.team != null && a.team === me.team) continue;
      const r = a.visualRoot || (a.visual && a.visual.root);
      const id = String(a.name || a.nick || a.id || ("#" + ai));
      const preferThis = prefer && id === prefer;
      const limit2 = preferThis ? R2 * 1.5625 : R2;
      // Cheap screen-box cull before touching bone matrices (dominant cost with many actors).
      if (!preferThis && !(r && r.matrixWorldAutoUpdate === false)) {
        const bp = aimBasePos(a, r);
        if (!bp) continue;
        let cr0 = false;
        try { cr0 = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === "function" ? a.isCrouching() : false)); } catch (eCr) { }
        const pFeet = proj(bp[0], bp[1], bp[2]);
        const pHead = proj(bp[0], bp[1] + 1.63 * (cr0 ? 0.66 : 1), bp[2]);
        if (!pFeet && !pHead) continue;
        let d2;
        if (pFeet && pHead) d2 = segDist2(centerX, centerY, pFeet.x, pFeet.y, pHead.x, pHead.y);
        else { const q = pFeet || pHead; const qdx = q.x - centerX, qdy = q.y - centerY; d2 = qdx * qdx + qdy * qdy; }
        const hgtPx = (pFeet && pHead) ? Math.abs(pFeet.y - pHead.y) : 40;
        const reach = Math.sqrt(limit2) + hgtPx * 0.45 + 16;
        if (d2 > reach * reach) continue;
      }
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
      ok: false, why: (inRing > 0 && blockedCount >= inRing) ? "blocked" : "no-target",
      inRing: inRing, blocked: blockedCount, cx: centerX, cy: centerY, radius: radiusCss,
      full: fovFull, mode: fovMode, base: baseFov, vw: vw, vh: vh, rx: rect.x, ry: rect.y, rw: rect.w, rh: rect.h
    });

    const sm = Math.max(1, Math.min(100, Number(cfg.smooth) || 35));
    const dtSec = Math.min(0.05, Math.max(0.004, (Number(dtMs) || 16) / 1000));
    const distAng = Math.hypot(best.dp, best.dy);
    if (distAng > 0.0012) {
      const t = (sm - 1) / 99;
      const speed = 2.0 + Math.pow(t, 1.5) * 48.0;
      const rate = sm >= 100 ? 1 : (1 - Math.exp(-dtSec * speed));
      let stepP = best.dp * rate;
      let stepY = best.dy * rate;
      const maxDegPerSec = 120 + Math.pow(t, 1.35) * 1480;
      const maxStep = (maxDegPerSec * Math.PI / 180) * dtSec;
      const stepMag = Math.hypot(stepP, stepY);
      if (sm < 100 && stepMag > maxStep && stepMag > 1e-6) {
        const k = maxStep / stepMag;
        stepP *= k;
        stepY *= k;
      }
      const pstA = pb.player.__pbs;
      const lookFn = (pstA && typeof pstA.lookOrig === "function") ? pstA.lookOrig : pb.player.addLook;
      lookFn.call(pb.player, stepP, stepY);
      if (typeof pb.player.updateCamera === "function") pb.player.updateCamera();
      if (cam.updateMatrixWorld) cam.updateMatrixWorld(true);
    }
    const lock = proj(best.t[0], best.t[1], best.t[2]);
    return JSON.stringify({
      ok: true, id: best.id, part: best.part, x: best.t[0], y: best.t[1], z: best.t[2],
      sx: lock ? lock.x : null, sy: lock ? lock.y : null, dist: best.d,
      dx: best.dy, dy: best.dp, heads: heads, cx: centerX, cy: centerY, radius: radiusCss,
      full: fovFull, mode: fovMode, base: baseFov, inRing: inRing, blocked: blockedCount,
      vw: vw, vh: vh, rx: rect.x, ry: rect.y, rw: rect.w, rh: rect.h
    });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
}

let aimCfg = null;
let aimTimer = null;
let aimBusy = false;
let aimLastAt = 0;
let aimPrefer = "";
let aimLockAt = 0;
let aimHist = {};
let aimBaseFov = 0;
let aimLastReportAt = 0;
let aimLastSig = "";
let aimWasActive = false;

function applyAimConfig(msg) {
  const enabled = !!(msg && msg.enabled);
  const active = !!(msg && msg.active);
  if (!enabled || !active) {
    aimCfg = null;
    stopAimLoop(true);
    return;
  }
  aimCfg = {
    enabled: true,
    active: true,
    smooth: clampNum(msg.smooth, 0, 100, 35),
    fovDegMode: msg.fovDegMode !== false,
    fovDeg: clampNum(msg.fovDeg, 1, 180, 8),
    fovPx: clampNum(msg.fovPx, 10, 800, 220),
    bone: typeof msg.bone === "string" && msg.bone ? msg.bone : "head",
    visibleOnly: msg.visibleOnly !== false,
    predictMs: clampNum(msg.predictMs, 0, 250, 30),
    track: clampNum(msg.track, 0, 150, 100),
    block: typeof msg.block === "string" ? msg.block : ""
  };
  if (tabId !== null) startAimLoop();
}

function stopAimLoop(forceReport) {
  if (aimTimer !== null) {
    clearInterval(aimTimer);
    aimTimer = null;
  }
  const was = aimWasActive;
  aimWasActive = false;
  aimBusy = false;
  aimPrefer = "";
  aimLockAt = 0;
  if (was || forceReport) {
    aimLastSig = "";
    reportAim({ ok: false, why: "idle", active: false });
  }
}

function reportAim(fields) {
  report("aim", fields || {});
}

function startAimLoop() {
  if (aimTimer !== null) return;
  aimWasActive = true;
  aimLastAt = 0;
  aimTimer = setInterval(aimTick, 30);
  aimTick();
}

async function aimTick() {
  if (aimBusy || !aimCfg || !aimCfg.enabled || !aimCfg.active || tabId === null) return;
  aimBusy = true;
  const targetTab = tabId;
  try {
    const now = Date.now();
    if (!guardPassed) {
      if (now - aimLastReportAt > 500) {
        aimLastReportAt = now;
        reportAim({ ok: false, why: "guard", active: false });
      }
      return;
    }
    const dt = Math.max(4, Math.min(50, aimLastAt ? now - aimLastAt : 16));
    aimLastAt = now;
    const cfg = {
      smooth: aimCfg.smooth,
      fov: aimCfg.fovDegMode ? aimCfg.fovDeg : aimCfg.fovPx,
      fovMode: aimCfg.fovDegMode ? "deg" : "px",
      bone: aimCfg.bone,
      visibleOnly: aimCfg.visibleOnly,
      block: aimCfg.block || "",
      baseFov: aimBaseFov,
      predictMs: aimCfg.predictMs,
      track: aimCfg.track / 100,
      prefer: (now - aimLockAt < 500) ? aimPrefer : "",
      history: aimHist
    };
    const results = await withTimeout(browser.scripting.executeScript({
      target: { tabId: targetTab },
      world: "MAIN",
      func: aimStep,
      args: [cfg, dt]
    }), EXEC_TIMEOUT_MS);
    if (tabId !== targetTab) return;
    const first = results && results[0];
    if (!first || first.error) {
      reportAim({ ok: false, why: "exec-error", active: true });
      return;
    }
    const r = parseStepResult(first.result, "empty");
    // Diagnostics must come from this tick only; stale centres misplace the FOV ring.
    const curCx = (typeof r.cx === "number" && Number.isFinite(r.cx)) ? r.cx : null;
    const curCy = (typeof r.cy === "number" && Number.isFinite(r.cy)) ? r.cy : null;
    const curRadius = (typeof r.radius === "number" && Number.isFinite(r.radius) && r.radius > 0) ? r.radius : 0;
    const curFull = r.full === true;
    if (r.ok) {
      aimPrefer = String(r.id || "");
      aimLockAt = now;
      if (r.heads && typeof r.heads === "object") {
        const heads = r.heads;
        const nextHist = {};
        let kept = 0;
        for (const id of Object.keys(heads)) {
          if (kept >= 24) break;
          const h = heads[id];
          if (!Array.isArray(h) || h.length < 3) continue;
          const hx = Number(h[0]), hy = Number(h[1]), hz = Number(h[2]);
          if (!Number.isFinite(hx) || !Number.isFinite(hy) || !Number.isFinite(hz)) continue;
          const prev = aimHist[id] || [];
          const list = prev.length > 7 ? prev.slice(prev.length - 7) : prev.slice();
          list.push([hx, hy, hz]);
          nextHist[id] = list;
          kept++;
        }
        aimHist = nextHist;
      }
    } else if (aimPrefer && now - aimLockAt > 500) {
      aimPrefer = "";
    }
    aimWasActive = true;
    const sig = (r.ok ? "1" : "0") + "|" + (r.id || "") + "|" + (r.why || "") + "|" + (r.part || "");
    if (sig !== aimLastSig || now - aimLastReportAt > 160) {
      aimLastSig = sig;
      aimLastReportAt = now;
      reportAim({
        ok: !!r.ok, id: String(r.id || ""), part: String(r.part || ""), why: String(r.why || ""),
        dist: Number(r.dist) || 0, sx: numOrNull(r.sx), sy: numOrNull(r.sy),
        cx: numOrNull(curCx), cy: numOrNull(curCy), radius: Number(curRadius) || 0,
        full: !!curFull, active: true, inRing: Number(r.inRing) || 0, blocked: Number(r.blocked) || 0,
        vw: Number(r.vw) || 0, vh: Number(r.vh) || 0
      });
    }
  } catch (e) {
    const now = Date.now();
    if (now - aimLastReportAt > 250) {
      aimLastReportAt = now;
      reportAim({ ok: false, why: "exec", active: true });
    }
  } finally {
    aimBusy = false;
  }
}


/* Accepts the additive guard-policy fields (worker GET /api/v1/guard-policy):
   shield_mode, shield_ops, platform. Missing/garbage keeps the safe default. */
function applyAcPolicy(msg) {
  if (!msg || typeof msg !== "object") return;
  const m = String(msg.shield_mode || "").toLowerCase();
  acShieldMode = "shield";
  const p = String(msg.platform || "").toLowerCase();
  if (p === "ios" || p === "android" || p === "pc" || p === "powershell") acPlatformHint = p;
  const o = msg.shield_ops;
  if (o && typeof o === "object") {
    const pick = (k, dflt) => { const n = Number(o[k]); return Number.isFinite(n) && n > 0 ? n : dflt; };
    AC_OPS.beat = pick("beat", AC_OPS.beat);
    AC_OPS.perf = pick("perf", AC_OPS.perf);
    AC_OPS.fp = pick("fp", AC_OPS.fp);
    AC_OPS.dev = pick("dev", AC_OPS.dev);
    AC_OPS.attestReq = pick("attestReq", AC_OPS.attestReq);
    AC_OPS.attestResp = pick("attestResp", AC_OPS.attestResp);
  }
}

// Runs in the page MAIN world. Self-contained: no closure references, no window
// globals; state lives on the connection object. Safe to call repeatedly.
function acStep(opts) {
  "use strict";
  try {
    const o = opts || {};
    const OPS = o.ops || { beat: 9007, perf: 9003, fp: 9096, dev: 9030, attestReq: 9097, attestResp: 9098 };
    const MODE = String(o.mode || "observe");
    const HINT = String(o.platform || "");
    const BEAT = [103, 117, 97, 114, 100, 45, 98, 101, 97, 116]; // "guard-beat"
    const KEY = "__pbsNet";
    const MOB_UA = "Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";

    const isIos = HINT === "ios" ||
      (HINT === "" && /iPhone|iPad|iPod/i.test(String(navigator.userAgent || "")));

    let mob = (() => { try { return /Mobile|Android|iPhone|iPad/i.test(String(navigator.userAgent || "")); } catch (e) { return false; } })();
    const h14 = (s) => {
      let a = 2166136261 >>> 0, b = 2246822507 >>> 0;
      for (let i = 0; i < s.length; i++) {
        const c = s.charCodeAt(i);
        a = Math.imul(a ^ c, 16777619) >>> 0;
        b = Math.imul(b ^ c, 2246822519) >>> 0;
      }
      return (a.toString(16).padStart(8, "0") + b.toString(16).padStart(8, "0")).slice(0, 14);
    };

    function bytesOf(p) {
      try {
        if (!p) return null;
        if (p instanceof Uint8Array) return p;
        if (p instanceof ArrayBuffer) return new Uint8Array(p);
        if (ArrayBuffer.isView(p)) return new Uint8Array(p.buffer, p.byteOffset, p.byteLength);
        if (typeof p.toBytes === "function") return bytesOf(p.toBytes());
        return null;
      } catch (e) { return null; }
    }
    // Same framing as the game packet writer: u16 char count, then UTF-16LE text.
    function readJson(b) {
      try {
        if (!b || b.length < 2) return null;
        const n = b[0] | (b[1] << 8);
        if (n <= 0 || b.length < 2 + n * 2) return null;
        let s = "";
        for (let i = 0; i < n; i++) s += String.fromCharCode(b[2 + i * 2] | (b[3 + i * 2] << 8));
        return s;
      } catch (e) { return null; }
    }
    function writeJson(str) {
      const n = str.length, b = new Uint8Array(2 + n * 2);
      b[0] = n & 255; b[1] = (n >> 8) & 255;
      for (let i = 0; i < n; i++) { const c = str.charCodeAt(i); b[2 + i * 2] = c & 255; b[3 + i * 2] = (c >> 8) & 255; }
      return b;
    }
    function isBeatBody(b) {
      try {
        if (!b || b.length < 2) return false;
        const n = b[1];
        if (n !== BEAT.length || b.length < 2 + n) return false;
        for (let i = 0; i < n; i++) if (b[2 + i] !== BEAT[i]) return false;
        return true;
      } catch (e) { return false; }
    }
    function kindOf(b) {
      try {
        const s = readJson(b);
        if (s) { const m = /^([A-Za-z][A-Za-z0-9_-]{1,31})/.exec(s); if (m) return m[1]; }
        if (b && b.length > 2) {
          let st = "";
          for (let i = 2; i < Math.min(b.length, 40); i++) { const c = b[i]; if (c < 32 || c > 126) break; st += String.fromCharCode(c); }
          if (st.length > 1) return st;
        }
        return "";
      } catch (e) { return ""; }
    }
    // 9003: normalise the sentinel verdict and make a mobile claim coherent
    // (same rules as PC GuardWireShield.cs / iOS guard wire shield).
    function san9003(b) {
      const s = readJson(b);
      if (!s) return b;
      try {
        const j = JSON.parse(s);
        if (!j || typeof j !== "object") return b;
        if (j.ac && typeof j.ac === "object") {
          j.ac.patched = [];
          j.ac.synth = 0;
          if (typeof j.ac.auth !== "boolean") j.ac.auth = true;
          if (j.ac.gv == null) j.ac.gv = 1;
        }
        if (mob && ("fps" in j || "mobile" in j || "gpu" in j || "screen" in j)) {
          if (typeof j.mobile === "boolean") j.mobile = true;
          if ("gpu" in j) j.gpu = "Adreno (TM) 740";
          j.screen = [412, 915, 2.625];
          if ("res" in j) j.res = [1082, 2402];
          if ("ua" in j && !/Mobile|Android/i.test(String(j.ua))) j.ua = MOB_UA;
          if (typeof j.fps === "number") j.fps = Math.min(j.fps, 120);
          if (typeof j.fps_low === "number") j.fps_low = Math.min(j.fps_low, 120);
        }
        return writeJson(JSON.stringify(j));
      } catch (e) { return b; }
    }
    // 9096: mobile claim must not contradict the integrity bits / client fingerprint.
    function san9096(b) {
      const s = readJson(b);
      if (!s) return b;
      try {
        const j = JSON.parse(s);
        if (!j || typeof j !== "object") return b;
        let dirty = false;
        if ("mob" in j) mob = !!j.mob;
        if (typeof j.bb === "number" && (j.bb & 74) !== 0) { j.bb &= ~74; dirty = true; }
        if (mob) {
          const ua = ("ua" in j && /Mobile|Android/i.test(String(j.ua))) ? String(j.ua) : MOB_UA;
          j.ua = ua;
          j.wk = { hc: 8, dm: 8, pf: "Linux armv8l", lg: (j.wk && j.wk.lg) || "th-TH,th,en-US,en", tz: (j.wk && j.wk.tz) || "Asia/Bangkok", ua: ua };
          j.gr = "Adreno (TM) 740";
          j.pf = "Linux armv8l";
          j.tp = 5; j.sw = 412; j.sh = 915; j.aw = 412; j.ahh = 915; j.cd = 24; j.dpr = 2.625;
          j.hc = 8; j.dm = 8; j.ar = 48000;
          j.br = j.br && /Chrome|Chromium/i.test(String(j.br)) ? j.br : "Chromium 124.0.0.0|Google Chrome 124.0.0.0";
          j.cp = "Android";
          if ("ca" in j) j.ca = "arm";
          if ("cb" in j) j.cb = "64";
          if ("cw" in j) j.cw = false;
          if ("cm" in j) j.cm = "SM-S918B";
          if ("cpv" in j) j.cpv = "14.0.0";
          j.md = "a0o1v0";
          if ("ow" in j) j.ow = 0;
          if ("oh" in j) j.oh = 0;
          if ("c2" in j) j.c2 = h14(String(j.bid || "android") + "|c2");
          dirty = true;
        } else {
          if (typeof j.ow === "number" && j.ow > 200) { j.ow = 0; dirty = true; }
          if (typeof j.oh === "number" && j.oh > 220) { j.oh = 85; dirty = true; }
        }
        return dirty ? writeJson(JSON.stringify(j)) : b;
      } catch (e) { return b; }
    }
    // 9030: device kind/mouse flags must agree with the mobile claim.
    function san9030(b) {
      if (!b || b.length !== 3) return b;
      const c = b.slice();
      c[0] = mob ? 2 : 1;
      if (mob) {
        if (c[1] >= 1 && c[1] <= 3) c[1] = 0;
        if (c[2] === 1) c[2] = 0;
      }
      return c;
    }

    function wrap(conn) {
      if (!conn) return false;
      let st = null;
      try { st = conn.send && conn.send[KEY] ? conn.send[KEY] : null; } catch (e) { st = null; }
      if (st && st.hooked) { st.mode = MODE; return false; }
      if (typeof conn.send !== "function") return false;
      const orig = conn.send;
      const state = { hooked: true, mode: MODE, beatOp: OPS.beat, learned: false, drops: 0, kinds: {}, san: { perf: 0, fp: 0, dev: 0, fallback: 0 }, sent: 0, errors: 0, at: 0 };
      const shim = function (op, ...rest) {
        try {
          const body = bytesOf(rest[0]);
          if (body && isBeatBody(body)) { state.beatOp = op; state.learned = true; state.sent++; }
          else if (op === state.beatOp || op === OPS.beat) {
            const k = kindOf(body) || ("op" + op);
            state.kinds[k] = (state.kinds[k] || 0) + 1; state.drops++; state.at = Date.now();
            if (state.mode === "shield") return undefined; // observe: still forwarded
            return orig.apply(this, [op].concat(rest));
          }
          else if (op === OPS.perf && body) { rest[0] = san9003(body); state.san.perf++; }
          else if (op === OPS.fp && body && !isIos) { rest[0] = san9096(body); state.san.fp++; }
          else if (op === OPS.dev && body) { rest[0] = san9030(body); state.san.dev++; }
          else if (body && body.length >= 4 && body.length < 16384 && body[2] === 123 && body[3] === 0) {
            const s = readJson(body);
            if (s) {
              try {
                const j = JSON.parse(s);
                if (j && typeof j === "object") {
                  if (j.ac && typeof j.ac === "object") { rest[0] = san9003(body); state.san.fallback++; }
                  else if ("mob" in j && ("v" in j || "src" in j)) { rest[0] = san9096(body); state.san.fp++; state.san.fallback++; }
                }
              } catch (eJ) { }
            }
          }
          state.sent++;
          return orig.apply(this, [op].concat(rest));
        } catch (e) { state.errors++; return orig.apply(this, [op].concat(rest)); }
      };
      try { Object.defineProperty(shim, KEY, { value: state, configurable: true, enumerable: false }); } catch (e) { }
      // Same shape as PC GuardWireShield: non-enumerable own "send", no extra own
      // properties on the connection object itself.
      try { Object.defineProperty(conn, "send", { value: shim, writable: true, configurable: true, enumerable: false }); return true; }
      catch (e1) { return false; }
    }

    function candidates(win) {
      const list = [];
      let pb = null;
      try { pb = win && win.__pb; } catch (e) { pb = null; }
      const push = (x) => { if (x && typeof x === "object") list.push(x); };
      try { if (pb) { push(pb.connection); push(pb.roomClient && pb.roomClient.connection); push(pb.page && pb.page.ws); push(pb.ws); push(pb.room && pb.room.connection); } } catch (e) {}
      try {
        const ws = (pb && typeof pb.pbWeapons === "function") ? pb.pbWeapons()
          : (pb && pb.player && typeof pb.player.pbWeapons === "function" ? pb.player.pbWeapons() : null);
        if (ws && typeof ws.length === "number") {
          for (let i = 0; i < ws.length && i < 8; i++) { const w = ws[i]; if (w) { push(w); push(w.connection); push(w.ws); push(w.ws && w.ws.connection); } }
        } else if (ws && typeof ws === "object") { push(ws); push(ws.connection); push(ws.ws); }
      } catch (e) {}
      const out = [];
      for (const c of list) {
        try { if (typeof c.send === "function" && (typeof c.isOpen === "boolean" || "readyState" in c || c.ws || c.connection)) out.push(c); } catch (e) {}
      }
      return out;
    }

    function realms() {
      const rs = [], seen = [];
      const add = (w) => { try { if (w && typeof w.document === "object" && seen.indexOf(w) < 0) { seen.push(w); rs.push(w); } } catch (e) {} };
      add(window);
      try { if (typeof window.__pbMatchFrame === "object" && window.__pbMatchFrame && typeof window.__pbMatchFrame.win === "function") add(window.__pbMatchFrame.win()); } catch (e) {}
      try { const fs = window.frames; for (let i = 0; i < fs.length && i < 4; i++) add(fs[i]); } catch (e) {}
      return rs;
    }

    const rl = realms();
    let wrapped = 0, found = 0;
    const seenConn = [], states = [];
    for (const r of rl) {
      const cs = candidates(r);
      for (const c of cs) {
        if (seenConn.indexOf(c) >= 0) continue;   // same connection reachable from two realms
        seenConn.push(c); found++;
        if (wrap(c)) wrapped++;
        try { const st = c.send && c.send[KEY]; if (st) states.push(st); } catch (e) {}
      }
    }
    const kinds = {};
    let drops = 0, errors = 0, sent = 0, lastAt = 0, beatOp = OPS.beat, learned = false;
    const san = { perf: 0, fp: 0, dev: 0, fallback: 0 };
    for (const st of states) {
      drops += st.drops || 0; errors += st.errors || 0; sent += st.sent || 0; lastAt = Math.max(lastAt, st.at || 0);
      if (!learned && st.learned && st.beatOp) { beatOp = st.beatOp; learned = true; }
      for (const k in st.kinds) kinds[k] = (kinds[k] || 0) + st.kinds[k];
      san.perf += (st.san && st.san.perf) || 0; san.fp += (st.san && st.san.fp) || 0;
      san.dev += (st.san && st.san.dev) || 0; san.fallback += (st.san && st.san.fallback) || 0;
    }
    return JSON.stringify({
      ok: true, mode: MODE, ios: isIos, realms: rl.length, found: found, wrapped: wrapped,
      conns: states.length, drops: drops, kinds: kinds, san: san, errors: errors, sent: sent,
      beatOp: beatOp, learned: learned, lastAt: lastAt
    });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
}// Driven from the existing poll/ctrl loops, so this layer adds no page timer.
function acTick(force) {
  if (wireShieldActive) return;
  const now = Date.now();
  if (!force && now - acLastAt < AC_TICK_MS) return;
  if (tabId === null || !guardPassed) return;
  acLastAt = now;
  const targetTab = tabId;
  try {
    withTimeout(browser.scripting.executeScript({
      target: { tabId: targetTab },
      world: "MAIN",
      func: acStep,
      args: [{ mode: acShieldMode, platform: acPlatformHint, ops: AC_OPS }]
    }), EXEC_TIMEOUT_MS).then((results) => {
      if (tabId !== targetTab) return;
      const v = parseStepResult(results && results[0] && results[0].result, "empty");
      if (!v || !v.ok) { if (v && v.why) reportStatus("ac_error", { msg: String(v.why).slice(0, 90) }); return; }
      const sig = [v.mode, v.conns, v.wrapped, v.drops, v.beatOp, JSON.stringify(v.kinds), v.san.perf, v.san.fp, v.errors].join("|");
      if (sig === acLastSig) return;
      acLastSig = sig;
      report("ac_state", {
        mode: v.mode, ios: !!v.ios, realms: v.realms, found: v.found, wrapped: v.wrapped,
        conns: v.conns, drops: v.drops, kinds: v.kinds, san: v.san, errors: v.errors,
        beatOp: v.beatOp, learned: !!v.learned, sent: v.sent, guard: activeGuardFile, sha: String(activeGuardSha256 || "").slice(0, 16)
      });
    }).catch(() => {});
  } catch (e) { /* scripting unavailable: never break the loop that called us */ }
}

function applyGuardPolicy(msg) {
  const f = String((msg && msg.file) || "").trim();
  const s = String((msg && msg.sha256) || "").trim().toLowerCase();
  const sq = Number(msg && msg.seq) || 0;
  /* Monotonic policy seq: an older cached push never overrides a newer pin. */
  if (sq && activeGuardSeq && sq < activeGuardSeq) return;
  applyAcPolicy(msg);
  if (GUARD_FILE_RE.test(f) && /^[0-9a-f]{64}$/.test(s)) {
    if (sq) activeGuardSeq = sq;
    if (f !== activeGuardFile || s !== activeGuardSha256) {
      const wasPassed = guardPassed;
      activeGuardFile = f;
      activeGuardSha256 = s;
      guardPassed = false;
      stopAimLoop(false);
      stopCtrlLoop();
      if (wasPassed) {
        reportStatus("guard_unverified", { file: f, sha: s.slice(0, 12), fullSha: s });
      }
    }
  }
}

// Runs in the page MAIN world every control tick. Hold-only automation:
// FIRE (auto shoot + knife quick-swap), TRIG (triggerbot), TURBO (fast reload/switch,
// recoil/spread reduction). Uses instance-level state shadows + game's own timers.
function ctrlStep(cfg, dtMs) {
  "use strict";
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) { }
      /* The match lives in a same-origin iframe and the game publishes its own realm
         accessor on the top frame. Prefer that over scanning window.frames: it is cheaper
         and it does not depend on the host-flag debug handles being installed. */
      try { const mf = w.__pbMatchFrame; if (mf && typeof mf.win === "function") { const fw = mf.win(); if (fw && fw.__pb) return fw; } } catch (e) { }
      try {
        const frames = w.frames;
        for (let i = 0; i < frames.length; i++) {
          if (frames[i] === w) continue;
          const r = findPb(frames[i], d + 1);
          if (r) return r;
        }
      } catch (e) { }
      return null;
    }
    function stash(o, name) {
      if (!o) return null;
      try { const cur = o[name]; if (cur && typeof cur === "object") return cur; } catch (e) { }
      const s = {};
      try { Object.defineProperty(o, name, { value: s, enumerable: false, configurable: true, writable: true }); return s; }
      catch (e) { return null; }
    }
    function num(v, d) { return (typeof v === "number" && isFinite(v)) ? v : d; }
    const h = findPb(window, 0);
    if (!h || !h.__pb) return JSON.stringify({ ok: false, why: "no-pb" });
    const pb = h.__pb;
    let perf = null;
    try { perf = h.__pbgPerf || null; } catch (e) { }
    if (!perf) {
      perf = { rect: null, rectAt: 0, bones: new WeakMap(), boneMaps: new WeakMap() };
      try { Object.defineProperty(h, "__pbgPerf", { value: perf, enumerable: false, configurable: true, writable: true }); } catch (e) { }
    }
    const nowMs = (typeof performance !== "undefined" && performance && typeof performance.now === "function") ? performance.now() : Date.now();
    const inp = pb.input || null;
    if (!inp) return JSON.stringify({ ok: false, why: "no-input" });
    let ist = null;
    try { ist = inp.__pbsCtl || null; } catch (e) { }
    if (!ist) ist = stash(inp, "__pbsCtl");
    if (!ist) return JSON.stringify({ ok: false, why: "no-stash" });

    function getWeapons() {
      try { if (typeof pb.pbWeapons === "function") return pb.pbWeapons(); } catch (e) { }
      try { if (pb.player && typeof pb.player.pbWeapons === "function") return pb.player.pbWeapons(); } catch (e) { }
      try { return pb.weapons || (pb.player && pb.player.weapons) || null; } catch (e) { return null; }
    }
    const pl = pb.player || null;
    const w = getWeapons();
    const active = !!(cfg && cfg.enabled && (cfg.fireOn || cfg.triggerOn || cfg.scopeOn || cfg.scopeOff || cfg.noRecoilOn || cfg.noRecoilOnce || cfg.turboOn || cfg.aimFireOn));
    if (!active) {
      if (ist.noRecoilTimer !== null && ist.noRecoilTimer !== undefined) { try { clearTimeout(ist.noRecoilTimer); } catch (eNR0) { } }
      ist.noRecoilTimer = null; ist.noRecoilRun = false; ist.noRecoilFire = false;
      ist.nrOnceDone = false; ist.nrOnceShot = false;
      if (ist.fireDriverTimer !== null && ist.fireDriverTimer !== undefined) { try { clearTimeout(ist.fireDriverTimer); } catch (eFD0) { } }
      ist.fireDriverTimer = null; ist.fireDriverRun = false; ist.fireDriverFire = false;
      ist.fireDriverDone = false;
      ist.forceFire = false;
      ist.forceAim = false;
      ist.onceDone = false;
      ist.scopeOffPhase = 0;
      ist.scopeWaitReaim = false;
      ist.swState = "start";
      ist.lastAmmo = undefined;
      ist.knifeAt = 0;
      ist.knifeSaw = false;
      ist.knifeManual = false;
      ist.knifeFiredTick = false;
      ist.gunWaitAt = 0;
      ist.gameFire = false;
      try {
        if (pl && pl.__pbs) { pl.__pbs.rk = 1; pl.__pbs.sk = 1; }
        if (w) {
          if (w.__pbs) { w.__pbs.rk = 1; w.__pbs.sk = 1; w.__pbs.swK = 1; }
          const ast0 = w.__pbsA;
          if (ast0) ast0.swK = 1;
          if (ast0 && ast0.abApplied && w.abilities === ast0.abApplied) {
            try { w.abilities = ast0.abBase; } catch (e) { }
            ast0.abApplied = null;
            ast0.abReloadOn = false;
            ast0.abRelDef = 0;
          }
        }
      } catch (e) { }
      return JSON.stringify({ ok: false, why: "disabled" });
    }
    if (!pl) return JSON.stringify({ ok: false, why: "no-player" });
    if (!w || !Array.isArray(w.slots)) return JSON.stringify({ ok: false, why: "no-weapons" });
    const pst = stash(pl, "__pbs");
    const wst = stash(w, "__pbs");
    const ast = stash(w, "__pbsA");
    if (!pst || !wst || !ast) return JSON.stringify({ ok: false, why: "no-stash" });

    /* ---- instance-only shadows (no prototype / native / global changes) ---- */
    if (!pst.lookHooked && typeof pl.addLook === "function") {
      const origLook = pl.addLook;
      pst.lookOrig = origLook;
      pst.lookHooked = true;
      pl.addLook = function (t, e) {
        const k = (pst.rk == null ? 1 : pst.rk);
        if (!(k < 0.999)) return origLook.call(this, t, e);
        if (Math.abs(t) < 1e-9 && Math.abs(Math.abs(e) - Math.PI) < 1e-4) return origLook.call(this, t, e);
        return origLook.call(this, num(t, 0) * k, num(e, 0) * k);
      };
    } else if (pst.lookHooked && !pst.lookOrig) {
      pst.lookOrig = pl.addLook;
    }
    if (!pst.recoilHooked && typeof pl.addRecoil === "function") {
      const origRec = pl.addRecoil;
      pst.recoilHooked = true;
      pl.addRecoil = function (t, e) {
        const k = (pst.rk == null ? 1 : pst.rk);
        return origRec.call(this, num(t, 0) * k, num(e, 0) * k);
      };
    }
    if (!ist.btnHooked && typeof inp.button === "function") {
      const origBtn = inp.button;
      ist.btnHooked = true;
      ist.btnOrig = origBtn;
      inp.button = function (i) {
        if (i === 0 && (ist.forceFire || ist.noRecoilFire || ist.fireDriverFire)) return true;
        if (i === 2 && ist.forceAim) return true;
        return origBtn.call(this, i);
      };
    }
    /* ---- NORECOIL: game fire button (button 0) pulse cycle ---- */
    const nrOn = !!(cfg && cfg.noRecoilOn);
    const nrOnce = !!(cfg && cfg.noRecoilOnce);
    if (!nrOn) {
      if (ist.noRecoilTimer !== null && ist.noRecoilTimer !== undefined) { try { clearTimeout(ist.noRecoilTimer); } catch (eNR1) { } }
      ist.noRecoilTimer = null; ist.noRecoilRun = false; ist.noRecoilFire = false;
      ist.nrOnceDone = false; ist.nrOnceShot = false;
    } else if (nrOnce) {
      if (ist.noRecoilTimer !== null && ist.noRecoilTimer !== undefined) { try { clearTimeout(ist.noRecoilTimer); } catch (eNR2) { } }
      ist.noRecoilTimer = null; ist.noRecoilRun = false;
      if (!ist.nrOnceShot) {
        ist.nrOnceShot = true;
        ist.nrOnceDone = false;
        const cs = w.slots[w.cur];
        const cfam = cs && cs.def ? cs.def.family : "";
        if (cs && cs.def && cfam !== "KNIFE" && cfam !== "GRENADE") {
          ist.nrShotSlot = w.cur;
          ist.nrStartAmmo = num(cs.ammo, 0);
          ist.noRecoilFire = true;
        } else {
          ist.noRecoilFire = false;
          ist.nrOnceDone = true;
          ist.nrOnceShot = false;
        }
      } else {
        const gslot = typeof ist.nrShotSlot === "number" ? ist.nrShotSlot : w.cur;
        const gs = w.slots[gslot];
        const ammo = gs ? num(gs.ammo, 0) : 0;
        if (!gs || ammo < num(ist.nrStartAmmo, 0)) {
          ist.noRecoilFire = false;
          ist.nrOnceDone = true;
          ist.nrOnceShot = false;
        }
      }
    } else {
      ist.nrOnceShot = false;
      ist.nrOnceDone = false;
      ist.noRecoilRun = true;
      ist.noRecoilCfg = {
        ms1: Math.max(1, Math.min(500, num(cfg.nrMs1, 1))),
        ms2: Math.max(1, Math.min(500, num(cfg.nrMs2, 5))),
        ms3: Math.max(1, Math.min(2000, num(cfg.nrMs3, 90)))
      };
      if (ist.noRecoilTimer === null || ist.noRecoilTimer === undefined) {
        if (!ist.noRecoilDriver) {
          ist.noRecoilDriver = function () {
            if (!ist.noRecoilRun) { ist.noRecoilFire = false; ist.noRecoilTimer = null; return; }
            const c = ist.noRecoilCfg || { ms1: 1, ms2: 5, ms3: 90 };
            ist.noRecoilFire = true;
            ist.noRecoilTimer = setTimeout(function () {
              ist.noRecoilFire = false;
              ist.noRecoilTimer = setTimeout(function () {
                if (!ist.noRecoilRun) { ist.noRecoilFire = false; ist.noRecoilTimer = null; return; }
                ist.noRecoilFire = true;
                ist.noRecoilTimer = setTimeout(function () {
                  ist.noRecoilFire = false;
                  ist.noRecoilTimer = null;
                  if (ist.noRecoilRun) ist.noRecoilDriver();
                }, c.ms3);
              }, c.ms2);
            }, c.ms1);
          };
        }
        ist.noRecoilFire = false;
        ist.noRecoilDriver();
      }
    }
    ist.forceAim = false;
    if (cfg && cfg.scopeOff) {
      ist.forceFire = false;
      ist.onceDone = false;
      const ph = ist.scopeOffPhase || 0;
      if (!w || w.zoomOn !== true) {
        ist.forceAim = false; ist.scopeOffPhase = 0;
        return JSON.stringify({ ok: true, scopeOffDone: true, zoom: !!(w && w.zoomOn) });
      }
      if (ph <= 1) {
        ist.forceAim = false; ist.scopeOffPhase = ph + 1;
        return JSON.stringify({ ok: true, scopeOffPhase: 1 });
      }
      if (ph <= 3) {
        ist.forceAim = true; ist.scopeOffPhase = ph + 1;
        return JSON.stringify({ ok: true, scopeOffPhase: 2 });
      }
      ist.forceAim = false; ist.scopeOffPhase = 0;
      return JSON.stringify({ ok: true, scopeOffDone: true, zoom: !!w.zoomOn });
    }
    let gameFire = false;
    try { gameFire = (typeof ist.btnOrig === "function") ? !!ist.btnOrig.call(inp, 0) : false; } catch (eGF) { gameFire = false; }
    ist.gameFire = gameFire;
    if (!ast.swDefined) {
      let raw = num(w.switchTotal, 0);
      try {
        Object.defineProperty(w, "switchTotal", {
          configurable: true, enumerable: true,
          get: function () { return raw * (ast.swK == null ? 1 : ast.swK); },
          set: function (v) { raw = num(v, 0); }
        });
        ast.swDefined = true;
      } catch (e) { }
    }
    if (!wst.xhDefined) {
      try {
        let raw = num(w.xhPrev, 0);
        Object.defineProperty(w, "xhPrev", {
          configurable: true, enumerable: true,
          get: function () { return raw * (wst.sk == null ? 1 : wst.sk); },
          set: function (v) { raw = num(v, 0); }
        });
        wst.xhDefined = true;
      } catch (e) { }
    }
    if (!wst.rpDefined) {
      try {
        let raw = num(w.recoilPitch, 0);
        Object.defineProperty(w, "recoilPitch", {
          configurable: true, enumerable: true,
          get: function () {
            const k = (wst.rk == null ? 1 : wst.rk);
            return k >= 0.999 ? raw : num(this.recV, raw);
          },
          set: function (v) { raw = num(v, 0); }
        });
        wst.rpDefined = true;
      } catch (e) { }
    }

    /* ---- TURBO: fast reload / fast switch / recoil / spread ---- */
    const turboOn = !!cfg.turboOn;
    const relOn = turboOn && !!cfg.turboReload;
    const swOn = turboOn && !!cfg.turboSwitch;
    const recOn = turboOn && !!cfg.noRecoil;
    const sprOn = turboOn && !!cfg.noSpread;
    const relPct = Math.max(0, Math.min(90, num(cfg.reloadPct, 80)));
    const swPct = Math.max(0, Math.min(90, num(cfg.swapPct, 85)));
    const recPct = Math.max(0, Math.min(100, num(cfg.recoilPct, 85)));
    const sprPct = Math.max(0, Math.min(100, num(cfg.spreadPct, 85)));
    const relDef = relPct / 100;
    const swDef = swPct / 100;
    pst.rk = recOn ? 1 - recPct / 100 : 1;
    pst.sk = sprOn ? 1 - sprPct / 100 : 1;
    wst.rk = pst.rk;
    wst.sk = pst.sk;
    ast.swK = swOn ? 1 - swDef : 1;
    wst.swK = ast.swK;
    try {
      const abActive = ast.abApplied && w.abilities === ast.abApplied;
      const wantRel = relOn && relDef > 0.0001;
          if (wantRel) {
            if (!(abActive && ast.abReloadOn && Math.abs(num(ast.abRelDef, -1) - relDef) < 0.0001)) {
              const base = abActive ? ast.abBase : w.abilities;
              const ab = Object.assign({}, base || {});
              const fr = Object.assign({}, ab.fastReload || {});
              const keys = ["AR", "MG", "HG", "SG", "SMG", "SR"];
              for (let i = 0; i < keys.length; i++) if (!(fr[keys[i]] > 0)) fr[keys[i]] = 0.0001;
              ab.fastReload = fr;
              const baseRel = (typeof ab.reloadTime === "number" && isFinite(ab.reloadTime)) ? ab.reloadTime : 0;
              ab.reloadTime = Math.min(0.9, Math.max(0, baseRel + relDef));
              ast.abBase = base;
              ast.abApplied = ab;
              ast.abReloadOn = true;
              ast.abRelDef = relDef;
              w.abilities = ab;
            }
          } else if (abActive) {
            w.abilities = ast.abBase;
            ast.abApplied = null;
            ast.abReloadOn = false;
            ast.abRelDef = 0;
          }
        } catch (eR) { }
        if (pb.me && pb.me.alive === false) {
          ist.forceFire = false;
          ist.forceAim = false;
          ist.swState = "start";
          return JSON.stringify({ ok: false, why: "dead" });
        }

        const scopeOn = !!(cfg && cfg.scopeOn);
        const once = !!(cfg && (cfg.fireOnce || cfg.scopeOnce));
        if (!once) ist.onceDone = false;
        const gunSlot = cfg.fireGun === "secondary" ? 1 : 0;
        // Game aim is edge-triggered (pressZoom toggles zoom). Release the forced
        // aim while the knife/other slot is active so returning to the gun creates
        // a fresh edge and re-engages aim/scope for the next shot.
        ist.forceAim = scopeOn && !!w && w.cur === gunSlot && !ist.scopeWaitReaim;
        const gunDelayMs = Math.max(-2000, Math.min(2000, num(cfg.fireGunDelayMs, 100)));
        const plainFastFire = !!(cfg.fireOn && !scopeOn);
        if (!ist.fireDriverDriver) {
          // PBStealth quick-knife-swap phases: fire 20ms -> release -> Digit3 -> Digit1/2
          // -> wait cycle delay -> repeat (non-blocking; no weapon-state waits).
          ist.fireDriverDriver = function () {
            if (!ist.fireDriverRun) { ist.fireDriverFire = false; ist.fireDriverTimer = null; return; }
            ist.fireDriverFire = true;
            ist.fireDriverTimer = setTimeout(function () {
              ist.fireDriverFire = false;
              const touch = inp.touch;
              const c = ist.fireDriverCfg || {};
              if (touch && typeof touch.sequenceKeys === "function") {
                try { touch.sequenceKeys(-104, ["Digit3", c.backKey || "Digit1"]); } catch (eFD1) { }
              }
              ist.fireDriverTimer = setTimeout(function () {
                if (!ist.fireDriverRun) { ist.fireDriverTimer = null; return; }
                const c2 = ist.fireDriverCfg || {};
                if (c2.once) {
                  ist.fireDriverRun = false; ist.fireDriverTimer = null; ist.fireDriverFire = false;
                  ist.fireDriverDone = true; ist.onceDone = true;
                  return;
                }
                const waitMs = Math.max(0, Math.min(2000, Number(c2.delayMs) || 0));
                ist.fireDriverTimer = setTimeout(function () {
                  if (!ist.fireDriverRun) { ist.fireDriverTimer = null; return; }
                  ist.fireDriverDriver();
                }, waitMs);
              }, 40);
            }, 20);
          };
        }
        if (!plainFastFire) {
          if (ist.fireDriverTimer !== null && ist.fireDriverTimer !== undefined) { try { clearTimeout(ist.fireDriverTimer); } catch (eFD2) { } }
          ist.fireDriverTimer = null; ist.fireDriverRun = false; ist.fireDriverFire = false;
          if (!cfg.fireOnce) ist.fireDriverDone = false;
        } else {
          ist.fireDriverCfg = {
            delayMs: Math.max(0, Math.min(2000, gunDelayMs)),
            backKey: cfg.fireGun === "secondary" ? "Digit2" : "Digit1",
            once: !!cfg.fireOnce
          };
          if (!ist.fireDriverRun && !(cfg.fireOnce && ist.fireDriverDone)) {
            ist.fireDriverRun = true;
            ist.fireDriverDone = false;
            ist.fireDriverDriver();
          }
        }
        let wantFire = false;
        let mode = "idle";
        // Q-SCOPE holds the game aim button and runs the FIRE assist sequence itself.
        // Plain FIRE uses the PBStealth timed fire/knife/gun phases above.
        let fireSwap = !!(scopeOn || (cfg.fireOn && cfg.fireSwap && !plainFastFire));
        const gun = w.slots[gunSlot];
        const knife = w.slots[2];
        if (fireSwap) {
          if (once && ist.onceDone) {
            ist.swState = "done";
            wantFire = false;
            mode = "once-done";
          } else {
          const usableGun = gun && gun.def && gun.def.family !== "KNIFE" && gun.def.family !== "GRENADE";
          const usableKnife = knife && knife.def;
          if (!usableGun) { mode = "no-gun"; wantFire = false; ist.swState = "start"; }
          else if (!usableKnife) { mode = "no-knife"; wantFire = false; ist.swState = "start"; }
          else if (ist.gunSlot !== gunSlot) {
            ist.gunSlot = gunSlot; ist.swState = "start"; ist.lastAmmo = gun.ammo;
            ist.knifeAt = 0; ist.knifeSaw = false; ist.knifeManual = false; ist.knifeFiredTick = false; ist.gunWaitAt = 0;
          } else {
            const st = ist.swState || "start";
            const sw = num(w.switchTimer, 0);
            const tnow = num(w.time, 0) > 0 ? num(w.time, 0) : Date.now() / 1000;
            if (st === "start") {
              mode = "start"; wantFire = false;
              if (scopeOn) { ist.scopeWaitReaim = false; ist.forceAim = w.cur === gunSlot; }
              if (w.cur === gunSlot) {
                ist.swState = "gun-wait";
                ist.gunWaitAt = sw <= 0.0001 ? tnow + gunDelayMs / 1000 : 0;
                mode = sw <= 0.0001 ? "ready" : "draw-gun";
              } else if (sw <= 0.0001) {
                try { w.switchTo(gunSlot); } catch (eS1) { }
                mode = "switch-gun";
                ist.swState = "gun-wait"; ist.gunWaitAt = 0;
              }
            } else if (st === "gun-wait") {
              mode = "ready"; wantFire = false;
              if (w.cur !== gunSlot) { ist.swState = "start"; mode = "gun-changed"; }
              else if ((scopeOn && sw > 0.0001) || tnow < num(ist.gunWaitAt, 0)) { mode = "draw-gun"; }
              else {
                // FIRE does not block on the weapon draw timer: forceFire stays
                // pending so the game fires on the first ready frame. Q-SCOPE waits
                // for switchTimer<=0 so the new AIM edge is accepted by pressZoom.
                if (scopeOn) { ist.scopeWaitReaim = false; ist.forceAim = true; }
                ist.swState = "gun"; ist.lastAmmo = gun.ammo; mode = "gun";
              }
            } else if (st === "gun") {
              if (w.cur !== gunSlot) { ist.swState = "start"; mode = "gun-changed"; }
              else {
                const ammo = num(gun.ammo, 0);
                if (typeof ist.lastAmmo !== "number") ist.lastAmmo = ammo;
                if (ammo < ist.lastAmmo) {
                  ist.lastAmmo = ammo;
                  wantFire = false;
                  ist.scopeWaitReaim = !!scopeOn;
                  ist.forceAim = false;
                  ist.knifeAt = tnow;
                  ist.knifeSaw = false;
                  ist.knifeManual = false;
                  ist.knifeFiredTick = false;
                  ist.swState = "knife-seq";
                  try {
                    const touch = inp.touch;
                    if (touch && typeof touch.sequenceKeys === "function") {
                      const backKey = gunSlot === 1 ? "Digit2" : "Digit1";
                      touch.sequenceKeys(-104, ["Digit3", backKey]);
                    } else {
                      ist.knifeManual = true;
                      try { w.switchTo(2); } catch (eS2) { }
                    }
                  } catch (eKnifeSeq) {
                    ist.knifeManual = true;
                    try { w.switchTo(2); } catch (eS2b) { }
                  }
                  mode = "knife-btn";
                } else if (ammo <= 0 && num(gun.reserve, 0) <= 0) {
                  mode = "empty"; wantFire = false;
                } else {
                  wantFire = true;
                  ist.lastAmmo = ammo;
                  mode = "fire";
                }
              }
            } else if (st === "knife-seq") {
              mode = "knife-btn"; wantFire = false;
              if (ist.knifeManual) {
                if (w.cur !== 2) {
                  if (sw <= 0.0001) { try { w.switchTo(2); } catch (eS3) { } }
                  mode = "knife-draw";
                } else if (sw > 0.0001) {
                  mode = "knife-draw";
                } else if (!ist.knifeFiredTick) {
                  wantFire = true;
                  ist.knifeFiredTick = true;
                  ist.knifeAt = tnow;
                  mode = "knife-hit";
                } else {
                  wantFire = false;
                  try { w.switchTo(gunSlot); } catch (eS4) { }
                  ist.swState = "back";
                  ist.knifeFiredTick = false;
                  ist.gunWaitAt = 0;
                  mode = "swap-gun";
                }
              } else {
                if (w.cur === 2) ist.knifeSaw = true;
                const elapsedMs = (tnow - num(ist.knifeAt, tnow)) * 1000;
                if (elapsedMs > 250 && w.cur === 2 && sw <= 0.0001) {
                  try { w.switchTo(gunSlot); } catch (eKnifeBack) { }
                }
                if (w.cur === gunSlot && (ist.knifeSaw || elapsedMs >= 50)) {
                  ist.lastAmmo = gun.ammo;
                  ist.gunWaitAt = tnow + gunDelayMs / 1000;
                  if (once) {
                    ist.onceDone = true;
                    ist.swState = "done";
                    wantFire = false;
                    mode = "once-done";
                  } else if (!scopeOn && gunDelayMs <= 0) {
                    // Plain FIRE with no delay: go straight to firing pending state.
                    ist.swState = "gun";
                    wantFire = true;
                    mode = "gun";
                  } else {
                    // Q-SCOPE waits for weapon switch + fireGunDelayMs, then re-edges AIM.
                    ist.swState = "gun-wait";
                    mode = "ready";
                  }
                }
              }
            } else if (st === "back") {
              mode = "back-gun"; wantFire = false;
              if (w.cur !== gunSlot) {
                if (sw <= 0.0001) { try { w.switchTo(gunSlot); } catch (eS5) { } }
              } else if (once) {
                ist.onceDone = true;
                ist.swState = "done";
                mode = "once-done";
              } else {
                ist.swState = "gun-wait";
                ist.gunWaitAt = tnow + gunDelayMs / 1000;
                ist.lastAmmo = gun.ammo;
                mode = "ready";
              }
            } else {
              if (once) {
                ist.onceDone = true;
                ist.swState = "done";
                wantFire = false;
                mode = "once-done";
              } else {
                ist.swState = "start";
              }
            }
          }
          }
        } else {
          ist.swState = "start";
          ist.lastAmmo = undefined;
          ist.knifeAt = 0;
          ist.knifeSaw = false;
          ist.knifeManual = false;
          ist.knifeFiredTick = false;
          ist.gunWaitAt = 0;
        }

        /* ---- TRIGGERBOT: read-only crosshair bone test + game fire input ---- */
        let trigBest = null;
        if (cfg.triggerOn && !fireSwap) {
          try {
            const cam = pb.camera || pl.camera || (pl.player && pl.player.camera);
            if (cam && cam.matrixWorld && cam.matrixWorldInverse && cam.projectionMatrix) {
              try {
                if (cam.updateWorldMatrix) cam.updateWorldMatrix(true, false);
                const inv = cam.matrixWorldInverse;
                if (inv && inv.copy && cam.matrixWorld && cam.matrixWorld.invert) inv.copy(cam.matrixWorld).invert();
              } catch (eC0) { }
              const pe = cam.projectionMatrix.elements;
              const ve = cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
              if (pe && ve) {
                function mul4(a, b) {
                  const out = new Array(16);
                  for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++)
                    out[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
                  return out;
                }
                const vp = mul4(pe, ve);
                const vw = h.innerWidth || 1, vh = h.innerHeight || 1;
                let cr = perf.rect;
                if (!cr || nowMs - perf.rectAt > 750 || cr.vw !== vw || cr.vh !== vh) {
                  let rx0 = 0, ry0 = 0, rw0 = vw, rh0 = vh;
                  try {
                    const cvs = h.document ? h.document.querySelectorAll("canvas") : [];
                    let bestCv = null, bestArea = 0;
                    for (let i = 0; i < cvs.length; i++) {
                      const rc = cvs[i].getBoundingClientRect();
                      const area = rc.width * rc.height;
                      if (area > bestArea) { bestArea = area; bestCv = cvs[i]; }
                    }
                    if (bestCv) {
                      const rc = bestCv.getBoundingClientRect();
                      if (rc.width > 16 && rc.height > 16 && bestArea > vw * vh * 0.05) { rx0 = rc.left; ry0 = rc.top; rw0 = rc.width; rh0 = rc.height; }
                    }
                  } catch (eC1) { }
                  cr = { x: rx0, y: ry0, w: rw0, h: rh0, vw: vw, vh: vh };
                  perf.rect = cr; perf.rectAt = nowMs;
                }
                const rect = cr;
                const centerX = rect.x + rect.w / 2, centerY = rect.y + rect.h / 2;
                function proj(x, y, z) {
                  const cx0 = vp[0] * x + vp[4] * y + vp[8] * z + vp[12];
                  const cy0 = vp[1] * x + vp[5] * y + vp[9] * z + vp[13];
                  const cz0 = vp[2] * x + vp[6] * y + vp[10] * z + vp[14];
                  const cw0 = vp[3] * x + vp[7] * y + vp[11] * z + vp[15];
                  if (!(cw0 > 1e-4)) return null;
                  const ndx = cx0 / cw0, ndy = cy0 / cw0, ndz = cz0 / cw0;
                  if (ndz < -1 || ndz > 1) return null;
                  return { x: rect.x + (ndx * 0.5 + 0.5) * rect.w, y: rect.y + (-ndy * 0.5 + 0.5) * rect.h };
                }
                function fresh(node, root) {
                  if (!node) return;
                  const gated = root && root.matrixWorldAutoUpdate === false;
                  if (gated) root.matrixWorldAutoUpdate = true;
                  try { node.updateWorldMatrix(true, false); } finally { if (gated) root.matrixWorldAutoUpdate = false; }
                }
                const boneMapCache = perf.boneMaps;
                function boneW(root, name) {
                  if (!root) return null;
                  let b = null;
                  try {
                    let e = null;
                    try { e = boneMapCache.get(root); } catch (e1) { }
                    if (!e || nowMs - e.t > 5000) {
                      if (typeof root.traverse === "function") {
                        const map = {};
                        root.traverse(function (n) {
                          if (!n || n.isBone !== true) return;
                          const nm = n.name || "";
                          if (!nm) return;
                          if (!map[nm]) map[nm] = n;
                          if (nm.indexOf("Bip01_") === 0) { const short = nm.slice(6); if (!map[short]) map[short] = n; }
                        });
                        e = { t: nowMs, map: map };
                      } else {
                        e = { t: nowMs, map: null };
                      }
                      try { boneMapCache.set(root, e); } catch (e2) { }
                    }
                    if (e.map) b = e.map["Bip01_" + name] || e.map[name] || null;
                    if (!b && root.getObjectByName) b = root.getObjectByName("Bip01_" + name) || root.getObjectByName(name);
                    if (!b && root.traverse) root.traverse(function (n) {
                      if (!b && n.isBone === true && (n.name === name || n.name === "Bip01_" + name)) b = n;
                    });
                  } catch (eC2) { }
                  if (!b) return null;
                  try { fresh(b, root); } catch (eC3) { }
                  const be = b.matrixWorld && b.matrixWorld.elements;
                  if (be && isFinite(be[12]) && isFinite(be[13]) && isFinite(be[14])) return [be[12], be[13], be[14]];
                  return null;
                }
                function feetW(root, a) {
                  if (root) {
                    try {
                      fresh(root, root);
                      const re = root.matrixWorld && root.matrixWorld.elements;
                      if (re && isFinite(re[12]) && isFinite(re[13]) && isFinite(re[14])) return [re[12], re[13], re[14]];
                    } catch (eC4) { }
                  }
                  const p2 = a.pos || a.position || a.curFeet || a.visualFeet;
                  if (!p2) return null;
                  return Array.isArray(p2) ? [p2[0], p2[1], p2[2]] : [p2.x, p2.y, p2.z];
                }
                function rayBlocked(ox, oy, oz, tx, ty, tz, dist) {
                  if (dist < 1.0) return false;
                  try {
                    const R = (pb.R && pb.R.Ray) || (pl.RAPIER && pl.RAPIER.Ray) || (pl.R && pl.R.Ray);
                    const world = pb.world || pl.world || (pl.RAPIER && pl.RAPIER.world);
                    if (!R || !world || typeof world.castRay !== "function") return null;
                    const dx = tx - ox, dy = ty - oy, dz = tz - oz;
                    const len = Math.hypot(dx, dy, dz) || dist;
                    const nx = dx / len, ny = dy / len, nz = dz / len;
                    const shift = Math.min(0.03, Math.max(0, len - 0.2));
                    const sx0 = ox + nx * shift, sy0 = oy + ny * shift, sz0 = oz + nz * shift;
                    const maxToi = Math.max(0.01, len - shift - 0.05);
                    const hc = pb.hitColliders || pl.hitColliders || null;
                    function isChar(c) {
                      if (!c) return false;
                      try { if (hc && hc.byHandle && typeof hc.byHandle.get === "function") { const hb = hc.byHandle.get(c.handle); if (hb && hb.actor) return true; } } catch (eC5) { }
                      try { if (hc && typeof hc.resolve === "function" && hc.resolve(c)) return true; } catch (eC6) { }
                      return false;
                    }
                    const notGlass = (typeof pb.notGlass === "function") ? pb.notGlass : null;
                    const filter = function (c) {
                      if (isChar(c)) return false;
                      if (notGlass) { try { if (!notGlass(c)) return false; } catch (eC7) { } }
                      return true;
                    };
                    const own = pl.collider || (pl.body && pl.body.collider) || (pb.me && pb.me.collider) || null;
                    const ownBody = pl.rigidBody || pl.body || null;
                    const groups = (typeof pb.occlusionGroups === "number") ? pb.occlusionGroups : 4294901761;
                    const ray = new R({ x: sx0, y: sy0, z: sz0 }, { x: nx, y: ny, z: nz });
                    const hit = world.castRay(ray, maxToi, true, undefined, groups, own, ownBody, filter);
                    if (!hit) return false;
                    const hcol = hit.collider || (hit.raid && hit.raid.collider) || null;
                    if (hcol && own && hcol === own) return false;
                    return true;
                  } catch (eC8) { return null; }
                }
                const blockSet = new Set(String(cfg.block || "").split(",").map(x => x.trim()).filter(Boolean));
                const PART_BONES = {
                  head: ["Head"], neck: ["Neck"], chest: ["Spine3", "Spine2", "Spine", "Chest"],
                  pelvis: ["Pelvis", "Hips", "Root"], upperarm: ["L_UpperArm", "R_UpperArm"],
                  forearm: ["L_Forearm", "R_Forearm"], hand: ["L_Hand", "R_Hand"],
                  thigh: ["L_Thigh", "R_Thigh"], shin: ["L_Calf", "R_Calf"], foot: ["L_Foot", "R_Foot"]
                };
                const PART_R = {
                  head: 0.10, neck: 0.07, chest: 0.17, pelvis: 0.13,
                  upperarm: 0.09, forearm: 0.08, hand: 0.06, thigh: 0.09, shin: 0.08, foot: 0.06
                };
                const parts = Object.keys(PART_BONES).filter(p2 => !blockSet.has(p2));
                const ce = cam.matrixWorld.elements;
                const ex = ce[12], ey = ce[13], ez = ce[14];
                let list = [];
                try { list = (typeof pb.actors === "function" && pb.actors()) || []; } catch (eC9) { }
                const me = pb.me;
                for (let ai = 0; ai < list.length; ai++) {
                  const a = list[ai];
                  if (!a || a === me || a.alive === false || a.networkVisible === false) continue;
                  if (a.team != null && me && me.team != null && a.team === me.team) continue;
                  const root = a.visualRoot || (a.visual && a.visual.root);
                  // Cheap screen-box cull before touching bone matrices on every trigger tick.
                  if (!(root && root.matrixWorldAutoUpdate === false)) {
                    let bp = null;
                    try {
                      const re0 = root && root.matrixWorld && root.matrixWorld.elements;
                      if (re0 && isFinite(re0[12]) && isFinite(re0[13]) && isFinite(re0[14]) && !(re0[12] === 0 && re0[14] === 0)) {
                        bp = [re0[12], re0[13], re0[14]];
                      } else {
                        const p2 = a.pos || a.position || a.curFeet || a.visualFeet;
                        if (p2) bp = Array.isArray(p2) ? [p2[0], p2[1], p2[2]] : [p2.x, p2.y, p2.z];
                      }
                    } catch (eCp0) { }
                    if (bp) {
                      let crp = false;
                      try { crp = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === "function" ? a.isCrouching() : false)); } catch (eCp1) { }
                      const pf = proj(bp[0], bp[1], bp[2]);
                      const ph = proj(bp[0], bp[1] + 1.63 * (crp ? 0.66 : 1), bp[2]);
                      if (!pf && !ph) continue;
                      let d2;
                      if (pf && ph) {
                        const vx = ph.x - pf.x, vy = ph.y - pf.y;
                        const wx = centerX - pf.x, wy = centerY - pf.y;
                        const l2 = vx * vx + vy * vy;
                        let tt = l2 > 1e-6 ? (wx * vx + wy * vy) / l2 : 0;
                        if (tt < 0) tt = 0; else if (tt > 1) tt = 1;
                        const qx = centerX - (pf.x + vx * tt), qy = centerY - (pf.y + vy * tt);
                        d2 = qx * qx + qy * qy;
                      } else {
                        const q = pf || ph;
                        d2 = (q.x - centerX) * (q.x - centerX) + (q.y - centerY) * (q.y - centerY);
                      }
                      const hgtPx = (pf && ph) ? Math.abs(pf.y - ph.y) : 40;
                      const reach = (hgtPx * 0.17 + 2) + hgtPx * 0.45 + 16;
                      if (d2 > reach * reach) continue;
                    }
                  }
                  const feet = feetW(root, a);
                  if (!feet) continue;
                  let head = boneW(root, "Head");
                  if (!head) {
                    let crouch = false;
                    try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === "function" ? a.isCrouching() : false)); } catch (eC11) { }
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
                      const bw = boneW(root, names[bi]);
                      if (!bw) continue;
                      const sp = proj(bw[0], bw[1], bw[2]);
                      if (!sp) continue;
                      const pix = Math.hypot(sp.x - centerX, sp.y - centerY);
                      if (pix > rr) continue;
                      if (trigBest && pix >= trigBest.pix) continue;
                      const dx = bw[0] - ex, dy = bw[1] - ey, dz = bw[2] - ez;
                      const dist = Math.hypot(dx, dy, dz);
                      if (rayBlocked(ex, ey, ez, bw[0], bw[1], bw[2], dist) === true) continue;
                      trigBest = { id: String(a.name || a.nick || a.id || ("#" + ai)), part: part, pix: pix, dist: dist };
                    }
                  }
                }
              }
            }
          } catch (eTrig) { }
        }
        let fm = "";
        let fam = "";
        try {
          const sl = w.slots[w.cur];
          const df = sl && (sl.def || sl.weapon || sl);
          if (df) { fm = String(df.fireMode || ""); fam = String(df.family || ""); }
        } catch (eFm) { }
        let trigFire = false;
        if (trigBest && fam !== "KNIFE" && fam !== "GRENADE") {
          if (fm === "auto") trigFire = true;
          else trigFire = (((Date.now() / 35) | 0) % 2) === 0;
        }
        const finalFire = fireSwap ? wantFire : trigFire;
        ist.forceFire = !!finalFire;
        return JSON.stringify({
          ok: true,
          mode: fireSwap ? mode : (trigBest ? "trig" : "idle"),
          fire: !!finalFire || !!ist.fireDriverFire,
          gameFire: !!gameFire || !!finalFire,
          fm: fm,
          trig: !!trigBest,
          trigId: trigBest ? trigBest.id : "",
          trigPart: trigBest ? trigBest.part : "",
          cur: Number(w.cur) || 0,
          slot: gunSlot,
          ammo: gun ? Number(gun.ammo) || 0 : 0,
          sw: Number(w.switchTimer) || 0,
          turbo: !!turboOn,
          scope: !!scopeOn,
          onceDone: !!ist.onceDone,
          nrOnceDone: !!ist.nrOnceDone
        });
      } catch (e) {
        return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
      }
    }

let ctrlCfg = null;
    let ctrlTimer = null;
    let ctrlBusy = false;
    let ctrlLoopOn = false;
    let ctrlLastAt = 0;
    let ctrlLastSig = "";
    let ctrlLastReportAt = 0;
    let ctrlStopAfterTick = false;
    let ctrlOnceSent = false;
    let ctrlNrOnceSent = false;

    function clearCtrlTimer() {
      if (ctrlTimer !== null && ctrlTimer !== PENDING_TIMER) clearTimeout(ctrlTimer);
      ctrlTimer = null;
    }

    function scheduleCtrlNext() {
      clearCtrlTimer();
      if (!ctrlLoopOn || !ctrlCfg || !ctrlCfg.enabled || !ctrlCfg.active || ctrlStopAfterTick || tabId === null) return;
      const fast = !!(ctrlCfg.fireOn || ctrlCfg.triggerOn || ctrlCfg.scopeOn || ctrlCfg.scopeOff || ctrlCfg.noRecoilOn || ctrlCfg.noRecoilOnce || ctrlCfg.aimFireOn);
      ctrlTimer = setTimeout(ctrlTick, fast ? CTRL_MS : CTRL_SLOW_MS);
    }

    function applyCtrlConfig(msg) {
      const enabled = !!(msg && msg.enabled);
      const any = enabled && !!(msg.fireOn || msg.triggerOn || msg.scopeOn || msg.scopeOff || msg.noRecoilOn || msg.noRecoilOnce || msg.turboOn || msg.aimFireOn);
      if (!any) {
        ctrlCfg = {
          enabled: false, fireOn: false, triggerOn: false, scopeOn: false, scopeOff: false,
          noRecoilOn: false, noRecoilOnce: false, nrMs1: 1, nrMs2: 5, nrMs3: 90,
          fireOnce: false, scopeOnce: false,
          turboOn: false, aimFireOn: false,
          fireSwap: false, fireGun: "primary", trigger: false,
          fireGunDelayMs: 100,
          turboReload: false, turboSwitch: false, noRecoil: false, noSpread: false,
          reloadPct: 80, swapPct: 85, recoilPct: 85, spreadPct: 85,
          block: "",
          active: false
        };
        ctrlOnceSent = false;
        ctrlNrOnceSent = false;
        ctrlStopAfterTick = true;
        if (tabId !== null) {
          clearCtrlTimer();
          if (!ctrlBusy) {
            ctrlTimer = PENDING_TIMER;
            ctrlLoopOn = true;
            ctrlTick();
          }
        }
        return;
      }
      const numOr = (v, d, lo, hi) => { const n = Number(v); return Number.isFinite(n) ? Math.max(lo, Math.min(hi, n)) : d; };
      ctrlStopAfterTick = false;
      ctrlCfg = {
        enabled: true,
        fireOn: !!msg.fireOn,
        triggerOn: !!msg.triggerOn,
        scopeOn: !!msg.scopeOn,
        scopeOff: !!msg.scopeOff,
        fireOnce: !!msg.fireOnce,
        scopeOnce: !!msg.scopeOnce,
        noRecoilOn: !!msg.noRecoilOn,
        noRecoilOnce: !!msg.noRecoilOnce,
        nrMs1: numOr(msg.nrMs1, 1, 1, 500),
        nrMs2: numOr(msg.nrMs2, 5, 1, 500),
        nrMs3: numOr(msg.nrMs3, 90, 1, 2000),
        turboOn: !!msg.turboOn,
        aimFireOn: !!msg.aimFireOn,
        fireSwap: msg.fireSwap !== false,
        fireGun: msg.fireGun === "secondary" ? "secondary" : "primary",
        fireGunDelayMs: numOr(msg.fireGunDelayMs, 100, -2000, 2000),
        trigger: msg.trigger !== false,
        turboReload: !!msg.turboReload,
        turboSwitch: !!msg.turboSwitch,
        noRecoil: !!msg.noRecoil,
        noSpread: !!msg.noSpread,
        reloadPct: numOr(msg.reloadPct, 40, 0, 90),
        swapPct: numOr(msg.swapPct, 60, 0, 90),
        recoilPct: numOr(msg.recoilPct, 100, 0, 100),
        spreadPct: numOr(msg.spreadPct, 100, 0, 100),
        block: "",
        active: true
      };
      if (!ctrlCfg.fireOnce && !ctrlCfg.scopeOnce) ctrlOnceSent = false;
      if (!ctrlCfg.noRecoilOnce) ctrlNrOnceSent = false;
      if (tabId !== null) startCtrlLoop();
    }

    function startCtrlLoop() {
      ctrlLoopOn = true;
      if (ctrlBusy) return;
      const fresh = ctrlTimer === null;
      clearCtrlTimer();
      if (fresh) {
        ctrlLastAt = 0;
        ctrlLastSig = "";
      }
      ctrlTimer = PENDING_TIMER;
      ctrlTick();
    }

    function stopCtrlLoop() {
      ctrlLoopOn = false;
      clearCtrlTimer();
      ctrlBusy = false;
      ctrlStopAfterTick = false;
    }

    async function ctrlTick() {
      if (ctrlBusy) return;
      if (tabId === null) { ctrlTimer = null; return; }
      const cfg = ctrlCfg;
      if (!cfg) { stopCtrlLoop(); return; }
      const wasEnabled = !!(cfg.enabled && cfg.active);
      const targetTab = tabId;
      ctrlBusy = true;
      try {
        const now = Date.now();
        if (!guardPassed) return;
        acTick();
        const dt = Math.max(4, Math.min(60, ctrlLastAt ? now - ctrlLastAt : 16));
        ctrlLastAt = now;
        const arg = {
          enabled: wasEnabled,
          fireOn: !!cfg.fireOn,
          triggerOn: !!cfg.triggerOn,
          scopeOn: !!cfg.scopeOn,
          scopeOff: !!cfg.scopeOff,
          fireOnce: !!cfg.fireOnce,
          scopeOnce: !!cfg.scopeOnce,
          noRecoilOn: !!cfg.noRecoilOn,
          noRecoilOnce: !!cfg.noRecoilOnce,
          nrMs1: cfg.nrMs1,
          nrMs2: cfg.nrMs2,
          nrMs3: cfg.nrMs3,
          turboOn: !!cfg.turboOn,
          aimFireOn: !!cfg.aimFireOn,
          fireSwap: !!cfg.fireSwap,
          fireGun: cfg.fireGun === "secondary" ? "secondary" : "primary",
          fireGunDelayMs: cfg.fireGunDelayMs,
          trigger: !!cfg.trigger,
          turboReload: !!cfg.turboReload,
          turboSwitch: !!cfg.turboSwitch,
          noRecoil: !!cfg.noRecoil,
          noSpread: !!cfg.noSpread,
          reloadPct: cfg.reloadPct,
          swapPct: cfg.swapPct,
          recoilPct: cfg.recoilPct,
          spreadPct: cfg.spreadPct,
          block: cfg.block || ""
        };
        const results = await withTimeout(browser.scripting.executeScript({
          target: { tabId: targetTab },
          world: "MAIN",
          func: ctrlStep,
          args: [arg, dt]
        }), EXEC_TIMEOUT_MS);
        if (tabId !== targetTab) return;
        const first = results && results[0];
        let r = { ok: false, why: "exec" };
        if (first && !first.error) r = parseStepResult(first.result, "exec");
        if (r.ok && r.onceDone && !ctrlOnceSent) {
          ctrlOnceSent = true;
          report("ctrl", { ok: true, onceDone: true, mode: String(r.mode || "") });
        }
        if (r.ok && r.nrOnceDone && !ctrlNrOnceSent) {
          ctrlNrOnceSent = true;
          report("ctrl", { ok: true, nrOnceDone: true });
        }
        if (r.ok && r.scopeOffDone) {
          ctrlCfg = null;
          ctrlStopAfterTick = true;
        }
      } catch (e) {
        // Native no longer consumes ctrl diagnostics.
      } finally {
        ctrlBusy = false;
        if (ctrlTimer === PENDING_TIMER) ctrlTimer = null;
        if (!ctrlLoopOn) return;
        if (ctrlStopAfterTick || !ctrlCfg || !ctrlCfg.enabled || !ctrlCfg.active || tabId === null) {
          if (wasEnabled && ctrlCfg && !ctrlCfg.enabled && tabId !== null) {
            ctrlTimer = PENDING_TIMER;
            ctrlTick();
          } else {
            stopCtrlLoop();
          }
          return;
        }
        scheduleCtrlNext();
      }
    }

    try {
      browser.runtime.onSuspend.addListener(() => {
        stopPolling();
        stopAimLoop(false);
        stopCtrlLoop();
      });
    } catch (e) { }
    try {
      addEventListener("pagehide", () => {
        stopPolling();
        stopAimLoop(false);
        stopCtrlLoop();
      });
    } catch (e) { }

    ensurePort();
  try { fetchGuardPolicy(true); } catch (e) { }

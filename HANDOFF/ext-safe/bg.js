// bg.js — CDP engine. Mirrors shootingpoint_runtime.exe architecture:
// attach over the debugger protocol, inject a Symbol-keyed read-only reader,
// receive frames over Runtime.consoleAPICalled, send trusted input via Input.*.
// No content scripts, no page hooks, no guard patch, no in-page canvas.

const GROUP = "pbsafe";
const PREFIX = "PBSD|";

let tabId = null;
let attached = false;
let injecting = false;
let frame = null;
let portSet = new Set();
let attachedAt = 0;

const DEFAULT_SETTINGS = {
  aim: false,
  trigger: false,
  fov: 140,          // px radius around crosshair
  smooth: 6,         // higher = slower
  maxDist: 140,      // meters
  headOffset: 1.15,  // meters above feet
  aimButton: "left",
  markerRange: 90    // radar meters
};
let settings = Object.assign({}, DEFAULT_SETTINGS);

// ---- settings persistence ----
chrome.storage.local.get("settings", (d) => {
  if (d && d.settings) settings = Object.assign({}, DEFAULT_SETTINGS, d.settings);
});

// ---- helpers ----
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function broadcast(msg) {
  for (const p of portSet) {
    try { p.postMessage(msg); } catch (e) { portSet.delete(p); }
  }
}

async function findTab() {
  const patterns = ["*://shootingpoint.xyz/*", "*://*.shootingpoint.xyz/*", "*://*.trycloudflare.com/*"];
  const tabs = await chrome.tabs.query({ url: patterns });
  return (tabs || []).find((t) => t && t.id != null && /^https?:/.test(t.url || "")) || null;
}

function send(method, params) {
  if (tabId == null) return Promise.reject(new Error("no tab"));
  return chrome.debugger.sendCommand({ tabId }, method, params || {});
}

// ---- discovery + producer install ----
const MAP_FILTER = `function(){
  var pmaps = [], smaps = [];
  for (var m of this) {
    if (!m || m.size < 1 || m.size > 64) continue;
    var v = m.values().next().value;
    if (!v || typeof v !== 'object') continue;
    if ('visual' in v && 'team' in v && 'hp' in v && 'alive' in v) pmaps.push(m);
    else if ('local' in v && 'team' in v && 'kills' in v) smaps.push(m);
  }
  if (!pmaps.length) return null;
  var nick = null;
  try { nick = JSON.parse(localStorage.getItem('pb.session.resume') || sessionStorage.getItem('pb.session') || '{}').nickname || null; } catch (e) {}
  var bestSm = smaps.length ? smaps[smaps.length - 1] : null;
  if (nick) {
    var hit = [];
    for (var s of smaps) {
      for (var sv of s.values()) if (sv && sv.local && sv.name === nick) { hit.push(s); break; }
    }
    if (hit.length) bestSm = hit[hit.length - 1];
  }
  if (bestSm && pmaps.length > 1) {
    var names = new Set();
    for (var v2 of bestSm.values()) if (v2 && v2.name) names.add(v2.name);
    var bestP = null, bestScore = 0;
    for (var pm of pmaps) {
      var sc = 0;
      for (var pv of pm.values()) if (pv && pv.name && names.has(pv.name)) sc++;
      if (sc >= bestScore) { bestScore = sc; bestP = pm; }
    }
    if (bestP && bestScore > 0) return bestP;
  }
  for (var i = pmaps.length - 1; i >= 0; i--) {
    var fv = pmaps[i].values().next().value;
    if (fv && (fv.root || (fv.visual && fv.visual.root))) return pmaps[i];
  }
  return pmaps[pmaps.length - 1];
}`;

let readerSrc = null;
async function getReader() {
  if (readerSrc) return readerSrc;
  const res = await fetch(chrome.runtime.getURL("reader.js"), { cache: "no-store" });
  readerSrc = await res.text();
  return readerSrc;
}

async function inject() {
  if (!attached || injecting) return;
  injecting = true;
  try {
    const mp = await send("Runtime.evaluate", { expression: "Map.prototype", objectGroup: GROUP });
    if (!mp.result || !mp.result.objectId) throw new Error("no Map.prototype");

    const q = await send("Runtime.queryObjects", { prototypeObjectId: mp.result.objectId, objectGroup: GROUP });
    if (!q.objects || !q.objects.objectId) throw new Error("queryObjects failed");

    const fm = await send("Runtime.callFunctionOn", {
      objectId: q.objects.objectId,
      functionDeclaration: MAP_FILTER,
      returnByValue: false,
      objectGroup: GROUP
    });
    const pmapId = fm.result && fm.result.objectId;
    if (!pmapId || (fm.result.subtype && fm.result.subtype !== "map")) {
      broadcast({ type: "status", attached, stage: "waiting-for-match" });
      setTimeout(() => { if (attached) inject(); }, 1500);
      return;
    }

    const src = await getReader();
    await send("Runtime.callFunctionOn", {
      objectId: pmapId,
      functionDeclaration: src,
      returnByValue: true,
      objectGroup: GROUP
    });

    try { await send("Runtime.releaseObjectGroup", { objectGroup: GROUP }); } catch (e) {}

    broadcast({ type: "status", attached: true, stage: "reader-installed" });
  } catch (e) {
    console.warn("[pbsafe] inject:", e);
    broadcast({ type: "status", attached, stage: "inject-retry" });
    setTimeout(() => { if (attached) inject(); }, 2000);
  } finally {
    injecting = false;
  }
}

// ---- attach / detach ----
async function attach() {
  if (attached) return;
  const t = await findTab();
  if (!t || t.id == null) {
    broadcast({ type: "status", attached: false, stage: "no-game-tab" });
    return;
  }
  tabId = t.id;
  try {
    await chrome.debugger.attach({ tabId }, "1.3");
  } catch (e) {
    if (!/already attached/i.test(String(e))) {
      console.warn("[pbsafe] attach:", e);
      broadcast({ type: "status", attached: false, stage: "attach-failed" });
      return;
    }
  }
  attached = true;
  attachedAt = Date.now();
  try { await send("Page.enable"); } catch (e) {}
  try { await send("Runtime.enable"); } catch (e) {}
  broadcast({ type: "status", attached: true, stage: "attached" });
  inject();
}

async function detach() {
  if (tabId == null) return;
  try { await chrome.debugger.detach({ tabId }); } catch (e) {}
  attached = false;
  frame = null;
  broadcast({ type: "status", attached: false, stage: "detached" });
}

chrome.debugger.onEvent.addListener((source, method, params) => {
  if (source.tabId !== tabId) return;

  if (method === "Runtime.consoleAPICalled" && params.type === "debug") {
    const a = params.args && params.args[0];
    const s = a && a.value;
    if (typeof s === "string" && s.indexOf(PREFIX) === 0) {
      try { onFrame(JSON.parse(s.slice(PREFIX.length))); } catch (e) {}
    }
    return;
  }
  if (method === "Page.frameNavigated") {
    frame = null;
    setTimeout(() => { if (attached) inject(); }, 1500);
    return;
  }
  if (method === "Runtime.executionContextDestroyed" || method === "Runtime.executionContextsCleared") {
    frame = null;
    return;
  }
});

chrome.debugger.onDetach.addListener((source, reason) => {
  if (source.tabId !== tabId) return;
  attached = false;
  frame = null;
  broadcast({ type: "status", attached: false, stage: "detached:" + reason });
});

// ---- frame ingest ----
let lastIngest = 0;
function onFrame(f) {
  frame = f;
  lastIngest = Date.now();
  if (portSet.size) broadcast({ type: "frame", frame: f });
}

// ---- math ----
function project(cam, x, y, z) {
  if (!cam || !cam.p || !cam.v || !cam.w || !cam.h) return null;
  const V = cam.v, P = cam.p;
  // world -> view (column-major 4x4)
  const vx = V[0] * x + V[4] * y + V[8] * z + V[12];
  const vy = V[1] * x + V[5] * y + V[9] * z + V[13];
  const vz = V[2] * x + V[6] * y + V[10] * z + V[14];
  const vw = V[3] * x + V[7] * y + V[11] * z + V[15];
  // view -> clip
  const cx = P[0] * vx + P[4] * vy + P[8] * vz + P[12] * vw;
  const cy = P[1] * vx + P[5] * vy + P[9] * vz + P[13] * vw;
  const cw = P[3] * vx + P[7] * vy + P[11] * vz + P[15] * vw;
  if (!isFinite(cw) || Math.abs(cw) < 1e-6 || cw <= 0) return null;
  const ndcX = cx / cw, ndcY = cy / cw;
  if (!isFinite(ndcX) || !isFinite(ndcY)) return null;
  return {
    x: (ndcX * 0.5 + 0.5) * cam.w,
    y: (1 - (ndcY * 0.5 + 0.5)) * cam.h,
    depth: cw
  };
}

function dist(a, b) {
  return Math.hypot(a.x - b.x, a.y - b.y, (a.z || 0) - (b.z || 0));
}

// ---- trusted input (CDP injects at the browser input layer: isTrusted=true) ----
let vx = null, vy = null;

async function moveMouse(dx, dy) {
  if (!attached || !frame || !frame.cam) return;
  const w = frame.cam.w, h = frame.cam.h;
  if (!w || !h) return;
  if (vx == null) { vx = w / 2; vy = h / 2; }
  vx += dx; vy += dy;
  let wrap = false;
  if (vx < 16 || vx > w - 16 || vy < 16 || vy > h - 16) { wrap = true; }
  if (wrap) { vx = w / 2; vy = h / 2; }
  try {
    await chrome.debugger.sendCommand({ tabId }, "Input.dispatchMouseEvent", {
      type: "mouseMoved", x: Math.round(vx), y: Math.round(vy), pointerType: "mouse"
    });
  } catch (e) {}
}

async function fire(button) {
  if (!attached || !frame || !frame.cam) return;
  const x = Math.round(vx == null ? frame.cam.w / 2 : vx);
  const y = Math.round(vy == null ? frame.cam.h / 2 : vy);
  try {
    await chrome.debugger.sendCommand({ tabId }, "Input.dispatchMouseEvent", {
      type: "mousePressed", x, y, button: button || "left", clickCount: 1, pointerType: "mouse"
    });
    await sleep(25);
    await chrome.debugger.sendCommand({ tabId }, "Input.dispatchMouseEvent", {
      type: "mouseReleased", x, y, button: button || "left", clickCount: 1, pointerType: "mouse"
    });
  } catch (e) {}
}

function pickTarget() {
  if (!frame || !frame.cam || !frame.players) return null;
  const cam = frame.cam, cx = cam.w / 2, cy = cam.h / 2;
  const localTeam = frame.local ? frame.local.t : null;
  let best = null;
  for (const p of frame.players) {
    if (p.l || !p.a) continue;
    if (p.t != null && localTeam != null && p.t === localTeam) continue;
    if (frame.local && dist(frame.local, p) > settings.maxDist) continue;
    const s = project(cam, p.x, p.y + settings.headOffset, p.z);
    if (!s) continue;
    const d = Math.hypot(s.x - cx, s.y - cy);
    if (d > settings.fov) continue;
    if (!best || d < best.dist) best = { x: s.x, y: s.y, dist: d, p };
  }
  return best;
}

setInterval(async () => {
  if (!attached || !frame || !frame.cam) return;
  if (!settings.aim && !settings.trigger) return;
  const t = pickTarget();
  if (!t) return;
  const cx = frame.cam.w / 2, cy = frame.cam.h / 2;
  if (settings.aim) {
    const dx = (t.x - cx) / Math.max(1, settings.smooth);
    const dy = (t.y - cy) / Math.max(1, settings.smooth);
    if (Math.abs(dx) >= 0.5 || Math.abs(dy) >= 0.5) await moveMouse(dx, dy);
  }
  if (settings.trigger && t.dist < 6 && !frame.local) {
    // only when local player is in range of the target on screen center
    await fire(settings.aimButton);
  }
}, 8);

// ---- panel / messaging ----
chrome.runtime.onConnect.addListener((port) => {
  if (port.name !== "panel") return;
  portSet.add(port);
  try { port.postMessage({ type: "status", attached, stage: attached ? "attached" : "idle" }); } catch (e) {}
  if (frame) { try { port.postMessage({ type: "frame", frame }); } catch (e) {} }
  port.onMessage.addListener((msg) => {
    if (!msg) return;
    if (msg.type === "attach") attach();
    else if (msg.type === "detach") detach();
    else if (msg.type === "settings" && msg.settings) {
      settings = Object.assign(settings, msg.settings);
      chrome.storage.local.set({ settings });
    }
  });
  port.onDisconnect.addListener(() => portSet.delete(port));
});

chrome.runtime.onMessage.addListener((msg, sender, reply) => {
  if (msg && msg.type === "attach") { attach().then(() => reply({ ok: true })); return true; }
  if (msg && msg.type === "detach") { detach().then(() => reply({ ok: true })); return true; }
  if (msg && msg.type === "get") { reply({ attached, settings, frame }); return true; }
});

// ---- keepalive + reattach ----
chrome.alarms.create("pbsafe-keep", { periodInMinutes: 0.5 });
chrome.alarms.onAlarm.addListener((a) => {
  if (a.name !== "pbsafe-keep") return;
  if (!attached) attach();
  else if (frame && Date.now() - lastIngest > 8000) inject(); // reader died -> reinstall
});

// attach on startup / after tab navigation
chrome.tabs.onUpdated.addListener((id, info) => {
  if (info.status === "complete" && tabId === id && attached) setTimeout(() => { frame = null; inject(); }, 1200);
});
chrome.action.onClicked.addListener(() => attach());
attach();

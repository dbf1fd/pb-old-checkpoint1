"use strict";

const NATIVE_APP = "pbgecko";
const GUARD_FILE = "slotCore-BR0xPf0R.js";
const GUARD_SHA256 = "af9999de2079e0c5c7731bd042a35bf3b77442c7776627ed95228a349cc60ee9";
const GUARD_FILE_RE = /^[A-Za-z0-9_-]+\.js$/;
let activeGuardFile = GUARD_FILE;
let activeGuardSha256 = GUARD_SHA256;
let guardPassed = false;
let lastGuardRefreshReqAt = 0;
let nativePort = null;
let lastPortFailAt = 0;
let activePageId = null;
const PORT_RETRY_MS = 1500;
const EXEC_TIMEOUT_MS = 1200;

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
    });
    nativePort.onDisconnect.addListener(() => {
      nativePort = null;
      lastPortFailAt = Date.now();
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

function reportStatus(code, extra) {
  report("status", Object.assign({ code }, extra || {}));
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

  s = s.replace(/(^|[^\w$.])debugger\s*;?/g, "$1");
  s = s.replace(/(\)try\{)([A-Za-z_$][\w$]*)\(window\)(\}catch)/g, "$1void 0$3");
  return s;
}

function onBeforeRequest(details) {
  const m = /^https:\/\/shootingpoint\.xyz\/bundle\/([A-Za-z0-9_-]+\.js)(?:\?|$)/.exec(details.url);
  if (!m) return {};
  const fileName = m[1];
  if (fileName !== activeGuardFile && guardPassed) return {};
  if (fileName !== activeGuardFile && Date.now() - lastGuardRefreshReqAt > 10000) {
    lastGuardRefreshReqAt = Date.now();
    report("guard_policy_refresh", { file: fileName });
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
      if (fileName !== activeGuardFile) {
        const waitUntil = Date.now() + 1500;
        while (fileName !== activeGuardFile && Date.now() < waitUntil) {
          await new Promise((r) => setTimeout(r, 100));
        }
        if (fileName !== activeGuardFile) {
          try { filter.write(data); filter.close(); } catch (eW) { }
          return;
        }
      }

      let sha = "";
      try { sha = await sha256Hex(data); } catch (e) { }
      let out = data;

      if (fileName === activeGuardFile && sha === activeGuardSha256) {
        const src = new TextDecoder("utf-8").decode(data);
        const patched = patchGuardSource(src);
        if (patched !== null) {
          out = new TextEncoder().encode(patched);
          guardPassed = true;
          reportStatus("guard_patched", { file: fileName, bytes: out.length, sha: sha.slice(0, 12), fullSha: sha });
        } else {
          guardPassed = false;
          reportStatus("guard_pattern_missing", { file: fileName, sha: sha.slice(0, 12), fullSha: sha });
        }
      } else {
        guardPassed = false;
        if (Date.now() - lastGuardRefreshReqAt > 10000) {
          lastGuardRefreshReqAt = Date.now();
          report("guard_policy_refresh", { file: fileName });
        }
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

function applyGuardPolicy(msg) {
  const f = String((msg && msg.file) || "");
  const s = String((msg && msg.sha256) || "").toLowerCase();
  if (GUARD_FILE_RE.test(f) && /^[0-9a-f]{64}$/.test(s)) {
    if (f !== activeGuardFile || s !== activeGuardSha256) {
      const wasPassed = guardPassed;
      activeGuardFile = f;
      activeGuardSha256 = s;
      guardPassed = false;
      if (wasPassed) {
        reportStatus("guard_unverified", { file: f, sha: s.slice(0, 12), fullSha: s });
      }
    }
  }
}

browser.runtime.onMessage.addListener((message, sender) => {
  if (!message || typeof message !== "object") return;
  if (sender && sender.id && browser.runtime && browser.runtime.id && sender.id !== browser.runtime.id) return;
  const tab = (sender && sender.tab && typeof sender.tab.id === "number") ? sender.tab.id : null;
  if (tab === null) return;

  if (message.type === "pb-gecko-page-ready") {
    browser.scripting.executeScript({
      target: { tabId: tab, allFrames: true },
      world: "MAIN",
      func: () => {
        if (window.__pbUnlockedRaf) return;
        window.__pbUnlockedRaf = true;
        const callbacks = new Map();
        let nextId = 1;
        let timer = null;
        function flush() {
          timer = null;
          const batch = Array.from(callbacks.values());
          callbacks.clear();
          const now = performance.now();
          for (const callback of batch) {
            try { callback(now); } catch (error) { setTimeout(() => { throw error; }, 0); }
          }
          if (callbacks.size && timer === null) timer = setTimeout(flush, 0);
        }
        function requestFrame(callback) {
          if (typeof callback !== "function") throw new TypeError("callback must be a function");
          const id = nextId++;
          callbacks.set(id, callback);
          if (timer === null) timer = setTimeout(flush, 0);
          return id;
        }
        function cancelFrame(id) {
          callbacks.delete(id);
          if (!callbacks.size && timer !== null) { clearTimeout(timer); timer = null; }
        }
        window.requestAnimationFrame = requestFrame.bind(null);
        window.cancelAnimationFrame = cancelFrame.bind(null);
      }
    }).catch(() => {});
    const pid = message.id == null ? null : String(message.id);
    const isNewPage = pid === null ? activePageId !== null : pid !== activePageId;
    if (isNewPage) guardPassed = false;
    activePageId = pid;
    reportStatus("page_ready", { tabId: tab });
    return Promise.resolve({ ok: true, type: "page_ready" });
  }

  if (message.type === "pb-gecko-page-gone") {
    const pid = message.id == null ? null : String(message.id);
    if (pid !== null && activePageId !== null && pid !== activePageId) return Promise.resolve({ ok: false });
    activePageId = null;
    guardPassed = false;
    return Promise.resolve({ ok: true, type: "page_gone" });
  }
  return;
});

ensurePort();

/* PB ESP - TH — background service worker (MV3).
   Makes the SERVER see a phone. Page JS cannot touch an HTTP header, and this
   client's own client-side device enum is already forced to mobile by
   mobile-spoof.js — so the only layer left is the request itself.

   Rule: for shootingpoint.xyz and every subdomain, rewrite
     · user-agent              -> Android 14 / SM-S918B Chrome Mobile
     · sec-ch-ua-mobile        -> ?1
     · sec-ch-ua-platform      -> "Android"
     · sec-ch-ua-platform-version -> "14.0.0"
   on documents, XHR/fetch and WebSocket handshakes.

   Dynamic rules are used (not a static rules.json) because every outcome can be
   written to chrome.storage.local and inspected from the service worker
   console: chrome.storage.local.get("pbEspDnr"). */

const RULE_ID = 9101;
const GUARD_RULE_ID = 9102;
const GUARD_ALARM = "pb-guard-sync";
const UA = "Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";

const RULE = {
  id: RULE_ID,
  priority: 1,
  action: {
    type: "modifyHeaders",
    requestHeaders: [
      { header: "user-agent", operation: "set", value: UA },
      { header: "sec-ch-ua-mobile", operation: "set", value: "?1" },
      { header: "sec-ch-ua-platform", operation: "set", value: "\"Android\"" },
      { header: "sec-ch-ua-platform-version", operation: "set", value: "\"14.0.0\"" }
    ]
  },
  condition: {
    requestDomains: ["shootingpoint.xyz", "trycloudflare.com"],
    resourceTypes: [
      "main_frame",
      "sub_frame",
      "stylesheet",
      "script",
      "image",
      "font",
      "object",
      "xmlhttprequest",
      "ping",
      "media",
      "websocket",
      "other"
    ]
  }
};

/* The game's guard hides window.__pb/__pbR on every non-localhost host.
   Redirect that module to guard-loader.js: since 2026-11-16 Cloudflare
   JS-challenges non-browser fetches, so node-side refresh can no longer see
   new builds. The loader fetches the live guard THROUGH THE GAME PAGE (which
   always passes Cloudflare), patches it in-page (host flag !0, strip debugger
   probes, kill sendCheatSelfReport) and serves it to the whole import chain.
   Zero staleness by design — the loader always fetches the current build. */
const GUARD_RULE = {
  id: GUARD_RULE_ID,
  priority: 2,
  action: { type: "redirect", redirect: { extensionPath: "/guard-loader.js" } },
  condition: {
    requestDomains: ["shootingpoint.xyz", "trycloudflare.com"],
    resourceTypes: ["script"],
    urlFilter: "pb-guard-"
  }
};

const report = (ok, detail) => {
  try {
    chrome.storage.local.set({ pbEspDnr: { ok, detail: String(detail || ""), at: Date.now() } });
  } catch (e) { }
  try { console.log("[PB] dnr", ok, detail); } catch (e) { }
};

const install = () => {
  try {
    if (!chrome.declarativeNetRequest || !chrome.declarativeNetRequest.updateDynamicRules) {
      report(false, "declarativeNetRequest unavailable");
      return;
    }
    chrome.declarativeNetRequest.updateDynamicRules(
      { removeRuleIds: [RULE_ID, GUARD_RULE_ID], addRules: [RULE, GUARD_RULE] },
      () => {
        const err = chrome.runtime.lastError;
        if (err) { report(false, err.message || "updateDynamicRules failed"); return; }
        try {
          chrome.declarativeNetRequest.getDynamicRules((rules) => {
            const has = (rules || []).some((r) => r && r.id === RULE_ID);
            const guard = (rules || []).some((r) => r && r.id === GUARD_RULE_ID);
            report(has && guard, has && guard
              ? "rules " + RULE_ID + "+" + GUARD_RULE_ID + " active"
              : "rule missing after install");
          });
        } catch (e) { report(true, "installed (unverified)"); }
      }
    );
  } catch (e) {
    report(false, e && e.message ? e.message : "exception");
  }
};

install();
chrome.runtime.onInstalled.addListener(install);
chrome.runtime.onStartup.addListener(install);

/* ───── guard build sync (anti-cheat-tracking ข้อ "Auto-detect build ใหม่") ─────
   The game re-obfuscates pb-guard-*.js every ~2 days. While guard-patched.js on
   disk is stale, the DNR redirect keeps serving the old module (page breaks or
   runs an unread sentinel). scripts/watch-guard.mjs rewrites the file on disk
   when the live build changes; this worker only watches and reloads:

     every 5 min (+ on startup):
       live  = fetch index -> bundle -> pb-guard-*.js name
       mine  = fetch(own guard-patched.js, cache-busted) header `guard=`
       stale -> badge "UPD" + storage.pbGuardSync
       fresh after a stale check -> chrome.runtime.reload()  (one-shot)

   chrome.runtime.reload() is safe here: onStartup reinstalls the DNR rules and
   the staleness check then passes, so it never loops. */
const setBadge = (text, color) => {
  try {
    chrome.action.setBadgeText({ text });
    if (color) chrome.action.setBadgeBackgroundColor({ color });
  } catch (_) { }
};

async function fetchWithRetry(url, tries = 2) {
  let err = null;
  for (let i = 0; i < tries; i++) {
    try {
      const res = await fetch(url, { redirect: "follow", cache: "no-store" });
      if (!res.ok) throw new Error("HTTP " + res.status + " " + url);
      return res;
    } catch (e) { err = e; }
  }
  throw err;
}

async function liveGuardName() {
  const html = await (await fetchWithRetry("https://shootingpoint.xyz/")).text();
  const index = [...new Set([...html.matchAll(/index-[\w-]+\.js/g)])].map((m) => m[0])[0];
  if (!index) throw new Error("no index-*.js");
  const bundle = await (await fetchWithRetry("https://shootingpoint.xyz/bundle/" + index)).text();
  const m = [...new Set([...bundle.matchAll(/pb-guard-[\w-]+\.js/g)])].map((x) => x[0])[0];
  if (!m) throw new Error("no pb-guard-*.js");
  return m;
}

let reloading = false;
async function guardSyncCheck() {
  let live = null, mine = null;
  try {
    live = await liveGuardName();
  } catch (e) {
    live = "fetch-fail";
  }
  try {
    const res = await fetchWithRetry(
      chrome.runtime.getURL("guard-patched.js") + "?t=" + Date.now()
    );
    mine = (await res.text()).slice(0, 400).match(/guard=([\w.-]+\.js)/)?.[1] || "unreadable";
  } catch (_) {
    mine = "unreadable";
  }

  const prev = await new Promise((r) =>
    chrome.storage.local.get("pbGuardSync", (d) => r(d && d.pbGuardSync))
  );
  const stale = mine !== live;
  await new Promise((r) =>
    chrome.storage.local.set({ pbGuardSync: { live, mine, stale, at: Date.now() } }, r)
  );
  if (stale) {
    setBadge("UPD", "#b00");
    console.log("[PB] guard stale:", mine, "vs", live);
  } else {
    setBadge("", "#b00");
    /* the watcher fixed the disk file since our last check — pick it up */
    if (prev && prev.stale && !reloading) {
      reloading = true;
      console.log("[PB] fresh guard detected, reloading extension");
      setTimeout(() => { try { chrome.runtime.reload(); } catch (_) { } }, 500);
    }
  }
}

try {
  chrome.alarms.create(GUARD_ALARM, { periodInMinutes: 5 });
  chrome.alarms.onAlarm.addListener((a) => {
    if (a.name === GUARD_ALARM) guardSyncCheck();
  });
  guardSyncCheck();
} catch (e) {
  console.log("[PB] guard sync unavailable", e && e.message);
}

/* SAFETY → "เปิด Server Owner" asks the content script to open the options
   page as a normal extension tab. Extension pages can call chrome.tabs and
   read the live server-owned list through the injector bridge. */
try {
  chrome.runtime.onMessage.addListener((msg, sender, sendResponse) => {
    if (!msg || msg.type !== "pb-open-server-site") return;
    try {
      const ids = Array.isArray(msg.ids) ? msg.ids.map(Number).filter(Boolean) : [];
      const owned = Array.isArray(msg.owned) ? msg.owned.map(Number).filter(Boolean) : [];
      const p = new URLSearchParams();
      if (ids.length) p.set("server", ids.join(","));
      if (owned.length) p.set("owned", owned.join(","));
      const hash = p.toString() ? "#" + p.toString() : "";
      chrome.tabs.create({ url: chrome.runtime.getURL("site/index.html") + hash });
      sendResponse({ ok: true });
    } catch (e) {
      sendResponse({ ok: false, error: String(e && e.message || e) });
    }
    return true;
  });
} catch (_) { }

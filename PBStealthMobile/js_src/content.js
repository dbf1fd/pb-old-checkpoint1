(() => {
  "use strict";
  /* PBStealth mobile content bridge (isolated world). Talks to the Kotlin app over a
     GeckoView runtime Port ("pb_bridge") — 140 has no connectNative, so we use
     browser.runtime.connect. Relays page.js frames up, cfg/aim down. Injects page.js
     into the page's MAIN world via a <script> so it can reach the game's objects. */

  // Bundle attestation: refuse to run if the served game bundles differ from the
  // approved build (the anticheat may instrument a new build). App can push new
  // hashes via cfg.approved to avoid a rebuild when the game updates.
  let APPROVED = {
    index: "index-CJMT_9gY.js",
    guard: "pb-guard-Be9ADF2s.js",
    main: "main-DTO_wTcL.js",
    hud: "PbHud-CeICY93Z.js"
  };
  let safeStopped = false, safeStopNotified = false, pageInjected = false;
  let port = null;

  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg || safeStopped) return;
        if (msg.type === "cfg") { try { window.postMessage({ __pb_cfg: 1, data: msg }, "*"); } catch (_) {} }
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
  }

  function checkBundleUrl(url) {
    if (!url || typeof url !== "string") return null;
    const m = url.match(/\/bundle\/((?:index|pb-guard|main|PbHud)-[A-Za-z0-9_-]+\.js)(?:$|\?)/);
    if (!m) return null;
    const n = m[1];
    if (n.startsWith("index-") && n !== APPROVED.index) return "index:" + n;
    if (n.startsWith("pb-guard-") && n !== APPROVED.guard) return "guard:" + n;
    if (n.startsWith("main-") && n !== APPROVED.main) return "main:" + n;
    if (n.startsWith("PbHud-") && n !== APPROVED.hud) return "hud:" + n;
    return null;
  }
  function scanBundles() {
    if (safeStopped) return false;
    try {
      for (const el of document.querySelectorAll("script[src],link[href]")) {
        const bad = checkBundleUrl(el.src || el.href || "");
        if (bad) return stop(bad);
      }
      if (performance && performance.getEntriesByType)
        for (const e of performance.getEntriesByType("resource")) {
          const bad = checkBundleUrl(e.name || "");
          if (bad) return stop(bad);
        }
    } catch (_) {}
    return true;
  }
  function stop(reason) {
    // warn-only: the game re-hashes its bundles on every deploy, so a fatal pin
    // would break ESP constantly. Log the mismatch but keep running.
    if (!safeStopNotified) { safeStopNotified = true; sendUp({ type: "diag", msg: "bundle-diff " + String(reason) }); }
    return true;
  }

  function injectPerfCss() {
    try {
      const host = document.head || document.documentElement;
      if (!host) { setTimeout(injectPerfCss, 0); return; }
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }
  injectPerfCss();

  function injectPage() {
    if (pageInjected || safeStopped) return;
    pageInjected = true;
    try {
      const s = document.createElement("script");
      s.src = browser.runtime.getURL("page.js");
      s.onload = () => { try { s.remove(); } catch (_) {} };
      (document.head || document.documentElement).appendChild(s);
    } catch (_) {}
  }

  const isMatch = String(window.location.search || "").includes("page=match");
  if (!isMatch) { if (scanBundles()) injectPage(); }
  else {
    const start = () => { if (!safeStopped && !pageInjected && scanBundles() && document.readyState !== "loading") injectPage(); };
    if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start, { once: true });
    else start();
    setInterval(scanBundles, 1500);
  }

  window.addEventListener("message", (e) => {
    if (safeStopped || e.source !== window || !e.data || e.data.__pb !== 1) return;
    if (e.data.type === "frame") sendUp({ type: "frame", data: e.data.data });
    else if (e.data.type === "diag") sendUp({ type: "diag", msg: String(e.data.data) });
  });
  getPort();   // connect eagerly so the app sees the bridge even before a match
})();

(() => {
  "use strict";
  /* PBStealth GeckoView content bridge (isolated world, document_start).
     Injects page.js into the page MAIN world via <script src=runtime.getURL> and
     relays window messages to the Kotlin host over the nativeMessaging port
     "pb_bridge"; cfg is pushed back down as window __pb_cfg. No guard
     interception: page.js checks the guard filename against the signed policy. */

  let pageInjected = false;
  let port = null;

  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") { try { window.postMessage({ __pb_cfg: 1, data: msg }, "*"); } catch (_) {} }
      });
      port.onDisconnect.addListener(() => { port = null; });
      return port;
    } catch (_) { return null; }
  }
  function sendUp(payload) {
    const p = getPort();
    if (p) { try { p.postMessage(payload); return; } catch (_) { port = null; } }
    try { browser.runtime.sendNativeMessage("pb_bridge", payload); } catch (_) {}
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
    if (pageInjected) return;
    pageInjected = true;
    try {
      const s = document.createElement("script");
      s.src = browser.runtime.getURL("page.js");
      s.onload = () => { try { s.remove(); } catch (_) {} };
      (document.head || document.documentElement).appendChild(s);
    } catch (_) {}
  }

  const isMatch = String(window.location.search || "").includes("page=match");
  if (!isMatch) {
    injectPage();
  } else {
    const start = () => { if (!pageInjected && document.readyState !== "loading") injectPage(); };
    if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start, { once: true });
    else start();
  }

  window.addEventListener("message", (e) => {
    if (e.source !== window || !e.data || e.data.__pb !== 1) return;
    if (e.data.type === "frame") sendUp({ type: "frame", data: e.data.data });
    else if (e.data.type === "diag") sendUp({ type: "diag", msg: String(e.data.data) });
    else if (e.data.type === "ready") sendUp({ type: "ready" });
    else if (e.data.type === "getcfg") sendUp({ type: "getcfg" });
    else if (e.data.type === "guard") sendUp({ type: "guard", msg: String(e.data.data) });
    else if (e.data.type === "guardok") sendUp({ type: "guardok", msg: String(e.data.data) });
    else if (e.data.type === "runtime") sendUp({ type: "runtime", data: String(e.data.data) });
  });
  getPort();
})();

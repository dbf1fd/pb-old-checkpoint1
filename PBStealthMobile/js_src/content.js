(() => {
  "use strict";
  /* PBStealth GeckoView content bridge (isolated world, document_start).
     Runs page.js inline in the page MAIN world at document_start before the
     game guard installs its observers/timers. Page <-> content uses private
     document CustomEvents (no window.postMessage traffic); content <-> host
     uses the nativeMessaging port. No guard interception. */

  const PAGE_SRC = "__PB_PAGE_SRC_JSON__";
  const UP_EVT = "__pbe_up_7f3a9c", DN_EVT = "__pbe_dn_7f3a9c";
  let pageInjected = false;
  let port = null;
  let pendingCfg = null;

  function pushCfg(msg) {
    if (!pageInjected) { pendingCfg = msg; return; }
    try { document.dispatchEvent(new CustomEvent(DN_EVT, { detail: JSON.stringify(msg) })); } catch (_) {}
  }
  function getPort() {
    if (port) return port;
    try {
      port = browser.runtime.connectNative("pb_bridge");
      port.onMessage.addListener((msg) => {
        if (!msg) return;
        if (msg.type === "cfg") pushCfg(msg);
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
      if (!host) return;
      const s = document.createElement("style");
      s.textContent = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      host.appendChild(s);
    } catch (_) {}
  }

  function injectPage() {
    if (pageInjected) return;
    try {
      const host = document.head || document.documentElement;
      if (!host) return;
      // Hidden wrapper: guard's MutationObserver watches direct children of
      // documentElement/head/body for SCRIPT only; a DIV wrapper hides the script.
      const box = document.createElement("div");
      box.style.cssText = "display:none!important";
      host.appendChild(box);
      const s = document.createElement("script");
      s.textContent = "(function(){" + PAGE_SRC + "\n})();";
      box.appendChild(s);
      try { s.remove(); } catch (_) {}
      pageInjected = true;
      if (pendingCfg) { const m = pendingCfg; pendingCfg = null; pushCfg(m); }
    } catch (_) {}
  }

  document.addEventListener(UP_EVT, (ev) => {
    try {
      const p = JSON.parse(ev.detail);
      if (p && typeof p === "object") sendUp(p);
    } catch (_) {}
  });

  injectPerfCss();
  getPort();
  injectPage();
})();

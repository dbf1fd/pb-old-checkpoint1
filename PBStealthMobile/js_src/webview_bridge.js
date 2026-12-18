(() => {
  "use strict";
  /* PBStealth WebView bridge (MAIN world, injected at document start before page.js).
     Relays page.js frame/diag window.postMessage payloads up to Kotlin via the
     PB_BRIDGE WebMessageListener object, and forwards cfg back to page.js. Also
     injects the perf CSS once the document element exists. */

  const BR = window.PB_BRIDGE;
  if (!BR) return;

  function sendUp(payload) {
    try { BR.postMessage(JSON.stringify(payload)); } catch (_) {}
  }

  window.addEventListener("message", (e) => {
    if (e.source !== window || !e.data || e.data.__pb !== 1) return;
    if (e.data.type === "frame") sendUp({ type: "frame", data: e.data.data });
    else if (e.data.type === "diag") sendUp({ type: "diag", msg: String(e.data.data) });
    else if (e.data.type === "ready") sendUp({ type: "ready" });
    else if (e.data.type === "guard") sendUp({ type: "guard", msg: String(e.data.data) });
    else if (e.data.type === "guardok") sendUp({ type: "guardok", msg: String(e.data.data) });
    else if (e.data.type === "runtime") sendUp({ type: "runtime", data: String(e.data.data) });
  });

  try {
    BR.onmessage = (ev) => {
      try {
        const m = JSON.parse(ev.data);
        if (m && m.type === "cfg") window.postMessage({ __pb_cfg: 1, data: m }, "*");
      } catch (_) {}
    };
  } catch (_) {}

  (function injectPerfCss() {
    try {
      const css = "canvas{touch-action:none!important}html,body{overscroll-behavior:none;touch-action:none;-webkit-user-select:none;-webkit-touch-callout:none}*{-webkit-tap-highlight-color:transparent}";
      const add = () => {
        const host = document.head || document.documentElement;
        if (!host) return false;
        const s = document.createElement("style");
        s.textContent = css;
        host.appendChild(s);
        return true;
      };
      if (add()) return;
      const mo = new MutationObserver(() => { if (add()) mo.disconnect(); });
      mo.observe(document, { childList: true, subtree: true });
      document.addEventListener("DOMContentLoaded", () => { add(); mo.disconnect(); }, { once: true });
    } catch (_) {}
  })();
})();

"use strict";
/* Tiny PBStealthLite loader: requests the decrypted payload source from the native
   boot vault over nativeMessaging, evals it once, then reconnects as the payload port. */
(function () {
  /* Account API rejects Gecko/Firefox UA as "unofficial app". Keep the Gecko engine UA
     for documents / Cloudflare Turnstile iframes, and rewrite only the /api/* request
     header so the account server sees Chrome. */
  try {
    var CHROME_UA = "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Mobile Safari/537.36";
    var isGameHost = function (u) {
      try {
        var h = new URL(String(u || "")).hostname.toLowerCase();
        return h === "shootingpoint.xyz" || h.endsWith(".shootingpoint.xyz");
      } catch (e) { return false; }
    };
    browser.webRequest.onBeforeSendHeaders.addListener(function (details) {
      if (!isGameHost(details.url)) return {};
      var h = details.requestHeaders || [];
      var found = false;
      for (var i = 0; i < h.length; i++) {
        if (String(h[i].name || "").toLowerCase() === "user-agent") { h[i].value = CHROME_UA; found = true; }
      }
      if (!found) h.push({ name: "User-Agent", value: CHROME_UA });
      return { requestHeaders: h };
    }, { urls: ["<all_urls>"] }, ["blocking", "requestHeaders"]);
  } catch (e) {}

  var booted = false;
  var tries = 0;
  var retryTimer = null;
  var reconnectTimer = null;
  var MAX_TRIES = 12;

  function scheduleRetry() {
    if (booted || retryTimer !== null || tries >= MAX_TRIES) return;
    var delay = Math.min(3000, 250 * tries);
    retryTimer = setTimeout(function () { retryTimer = null; connect(false); }, delay);
  }

  function bindPort(port, reconnectMode) {
    port.onMessage.addListener(function (msg) {
      if (typeof msg === "string") { try { msg = JSON.parse(msg); } catch (e) { return; } }
      if (!msg) return;
      if (!booted) {
        if (msg.type !== "pb_boot" || typeof msg.code !== "string" || !msg.code) return;
        booted = true;
        if (retryTimer !== null) { clearTimeout(retryTimer); retryTimer = null; }
        (0, eval)(msg.code);
      }
    });
    port.onDisconnect.addListener(function () {
      if (!booted) { scheduleRetry(); return; }
      if (reconnectTimer !== null) return;
      reconnectTimer = setTimeout(function () { reconnectTimer = null; connect(true); }, 1000);
    });
    try {
      port.postMessage({ type: booted || reconnectMode ? "pb_hello" : "pb_boot" });
    } catch (e) {
      try { port.disconnect(); } catch (e2) {}
      if (!booted) scheduleRetry();
    }
  }

  function connect(reconnectMode) {
    if (!booted) {
      if (retryTimer !== null) return;
      if (tries >= MAX_TRIES) return;
    }
    tries++;
    var port;
    try { port = browser.runtime.connectNative("pbgecko"); } catch (e) { if (!booted) scheduleRetry(); return; }
    bindPort(port, !!reconnectMode);
  }

  connect(false);
})();

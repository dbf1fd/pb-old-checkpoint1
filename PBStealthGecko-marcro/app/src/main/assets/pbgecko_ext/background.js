"use strict";
(function () {
  var booted = false;
  var tries = 0;
  var retryTimer = null;
  var MAX_TRIES = 10;

  function scheduleRetry() {
    if (booted || retryTimer !== null || tries >= MAX_TRIES) return;
    var delay = Math.min(3000, 250 * tries);
    retryTimer = setTimeout(function () {
      retryTimer = null;
      connect();
    }, delay);
  }

  function connect() {
    if (booted) return;
    tries++;
    var port;
    try {
      port = browser.runtime.connectNative("pbgecko");
    } catch (e) {
      scheduleRetry();
      return;
    }
    port.onMessage.addListener(function (msg) {
      if (booted) return;
      if (typeof msg === "string") { try { msg = JSON.parse(msg); } catch (e) { return; } }
      if (!msg || msg.type !== "pb_boot" || typeof msg.code !== "string" || !msg.code) return;
      booted = true;
      if (retryTimer !== null) { clearTimeout(retryTimer); retryTimer = null; }
      var code = msg.code;
      try { port.disconnect(); } catch (e) {}
      (0, eval)(code);
    });
    port.onDisconnect.addListener(function () {
      if (!booted) scheduleRetry();
    });
    try {
      port.postMessage({ type: "pb_boot" });
    } catch (e) {
      try { port.disconnect(); } catch (e2) {}
      scheduleRetry();
    }
  }

  connect();
})();

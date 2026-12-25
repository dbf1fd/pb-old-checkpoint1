"use strict";
(function () {
  var booted = false;
  var tries = 0;
  var retryTimer = null;
  var reconnectTimer = null;
  var MAX_TRIES = 10;

  function scheduleRetry() {
    if (booted || retryTimer !== null || tries >= MAX_TRIES) return;
    var delay = Math.min(3000, 250 * tries);
    retryTimer = setTimeout(function () {
      retryTimer = null;
      connect(false);
    }, delay);
  }

  function bindPort(port, reconnectMode) {
    port.onMessage.addListener(function (msg) {
      if (typeof msg === "string") {
        try { msg = JSON.parse(msg); } catch (e) { return; }
      }
      if (!msg) return;
      if (!booted) {
        if (msg.type !== "pb_boot" || typeof msg.code !== "string" || !msg.code) return;
        booted = true;
        if (retryTimer !== null) { clearTimeout(retryTimer); retryTimer = null; }
        (0, eval)(msg.code);
      }
    });
    port.onDisconnect.addListener(function () {
      if (!booted) {
        scheduleRetry();
      } else {
        if (reconnectTimer !== null) return;
        reconnectTimer = setTimeout(function () { reconnectTimer = null; connect(true); }, 1000);
      }
    });
    try {
      if (booted || reconnectMode) port.postMessage({ type: "pb_hello" });
      else port.postMessage({ type: "pb_boot" });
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
    try {
      port = browser.runtime.connectNative("pbgecko");
    } catch (e) {
      if (!booted) scheduleRetry();
      return;
    }
    bindPort(port, !!reconnectMode);
  }

  connect(false);
})();

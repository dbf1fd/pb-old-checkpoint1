"use strict";

// Isolated content script: handshakes with the background worker only.
// Adds no page globals, no DOM, no window.postMessage traffic.
(function () {
  var READY_TYPE = "pb-gecko-page-ready";
  var GONE_TYPE = "pb-gecko-page-gone";
  var REQUEST_TIMEOUT_MS = 1500;
  var MAX_RETRIES = 8;
  var pageId = "p" + Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 10);
  var isTop = false;
  try { isTop = (window.top === window); } catch (eTop) { isTop = false; }

  // Mouse/desktop variant bridge: page MAIN world (pbPointer shim) <-> isolated content <-> background <-> native.
  var PTR_PORT_NAME = "pb-pointer";
  var PTR_OUT_PREFIX = "__pbptr_out:";
  var PTR_IN_PREFIX = "__pbptr_in:";
  var pointerPort = null;
  function connectPointerPort() {
    if (pointerPort) return;
    try {
      var p = browser.runtime.connect({ name: PTR_PORT_NAME });
      pointerPort = p;
      p.onMessage.addListener(function (m) {
        try {
          if (m && m.type === "pb-pointer-in" && Array.isArray(m.cmds)) {
            window.postMessage(PTR_IN_PREFIX + JSON.stringify(m.cmds), "*");
          }
        } catch (ePin) {}
      });
      p.onDisconnect.addListener(function () {
        if (pointerPort === p) pointerPort = null;
        setTimeout(connectPointerPort, 500);
      });
    } catch (eP) {
      pointerPort = null;
      setTimeout(connectPointerPort, 1000);
    }
  }
  try {
    window.addEventListener("message", function (ev) {
      try {
        var d = ev && ev.data;
        if (typeof d !== "string" || d.indexOf(PTR_OUT_PREFIX) !== 0) return;
        var msg = d.slice(PTR_OUT_PREFIX.length);
        if (pointerPort) {
          pointerPort.postMessage({ type: "pb-pointer-out", msg: msg });
        } else {
          var pr = browser.runtime.sendMessage({ type: "pb-pointer-out", msg: msg });
          if (pr && typeof pr.catch === "function") pr.catch(function () {});
        }
      } catch (ePOut) {}
    }, false);
  } catch (eListener) {}
  connectPointerPort();

  var ready = false;
  var retries = 0;
  var retryTimer = null;

  function sendMessage(msg, timeoutMs) {
    return new Promise(function (resolve) {
      var done = false;
      var timer = setTimeout(function () {
        if (done) return;
        done = true;
        resolve(null);
      }, timeoutMs);
      function finish(value) {
        if (done) return;
        done = true;
        clearTimeout(timer);
        resolve(value == null ? null : value);
      }
      try {
        var p = browser.runtime.sendMessage(msg);
        if (p && typeof p.then === "function") {
          p.then(finish, function () { finish(null); });
        } else {
          finish(p);
        }
      } catch (e) {
        finish(null);
      }
    });
  }

  function scheduleReady() {
    if (ready || retryTimer !== null) return;
    retries++;
    if (retries > MAX_RETRIES) return;
    var delay = Math.min(2000, 100 * Math.pow(1.5, retries - 1));
    retryTimer = setTimeout(function () {
      retryTimer = null;
      tryReady();
    }, delay);
  }

  function tryReady() {
    if (ready) return;
    sendMessage({ type: READY_TYPE, id: pageId }, REQUEST_TIMEOUT_MS).then(function (reply) {
      if (ready) return;
      if (reply && reply.ok) {
        ready = true;
        retries = 0;
        return;
      }
      scheduleReady();
    });
  }

  function onPageHide() {
    if (retryTimer !== null) {
      clearTimeout(retryTimer);
      retryTimer = null;
    }
    ready = false;
    try {
      var p = browser.runtime.sendMessage({ type: GONE_TYPE, id: pageId });
      if (p && typeof p.catch === "function") p.catch(function () {});
    } catch (e) {}
  }

  function onPageShow(ev) {
    if (ev && ev.persisted) {
      retries = 0;
      tryReady();
    }
  }

  if (isTop) {
    try {
      window.addEventListener("pagehide", onPageHide, true);
      window.addEventListener("pageshow", onPageShow, true);
    } catch (e) {}
    tryReady();
  }
})();

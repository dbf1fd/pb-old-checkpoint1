"use strict";
(function () {
  var booted = false;
  var tries = 0;
  var retryTimer = null;
  var MAX_TRIES = 10;
  var reconnectTimer = null;

  function scheduleRetry() {
    if (booted || retryTimer !== null || tries >= MAX_TRIES) return;
    var delay = Math.min(3000, 250 * tries);
    retryTimer = setTimeout(function () {
      retryTimer = null;
      connect(false);
    }, delay);
  }

  var gyroTabId = null;
  var GYRO_URL = ["https://shootingpoint.xyz/*", "https://*.shootingpoint.xyz/*"];

  // content.js reports sender.tab.id so gyro injection works without tabs.query ordering.
  try {
    if (browser.runtime.onMessage) {
      browser.runtime.onMessage.addListener(function (message, sender) {
        try {
          if (sender && sender.tab && typeof sender.tab.id === "number") gyroTabId = sender.tab.id;
        } catch (e) {}
        return undefined;
      });
    }
  } catch (e) {}
  try {
    browser.tabs.onRemoved.addListener(function (id) {
      if (id === gyroTabId) gyroTabId = null;
    });
  } catch (e) {}

  function resolveGyroTab() {
    return browser.tabs.query({ url: GYRO_URL }).then(function (tabs) {
      if (tabs && tabs.length) {
        if (gyroTabId !== null) {
          for (var i = 0; i < tabs.length; i++) if (tabs[i].id === gyroTabId) return gyroTabId;
        }
        gyroTabId = tabs[tabs.length - 1].id;
        return gyroTabId;
      }
      if (gyroTabId !== null) return gyroTabId;
      return browser.tabs.query({ active: true }).then(function (act) {
        if (act && act.length) { gyroTabId = act[act.length - 1].id; return gyroTabId; }
        return browser.tabs.query({}).then(function (all) {
          if (all && all.length) { gyroTabId = all[all.length - 1].id; return gyroTabId; }
          return null;
        });
      });
    }).catch(function () { return null; });
  }

  // Native SensorManager samples -> synthetic DeviceMotionEvent in the page MAIN world.
  function dispatchGyroSample(m) {
    var rot = m.rotationRate || {};
    var acc = m.accelerationIncludingGravity || {};
    var iv = Number(m.interval) || 33;
    var alpha = Number(rot.alpha) || 0;
    var beta = Number(rot.beta) || 0;
    var gamma = Number(rot.gamma) || 0;
    var ax = Number(acc.x) || 0;
    var ay = Number(acc.y) || 0;
    var az = Number(acc.z) || 0;
    resolveGyroTab().then(function (tabId) {
      if (tabId === null || tabId === undefined) return;
      return browser.scripting.executeScript({
        target: { tabId: tabId, allFrames: true },
        world: "MAIN",
        func: function (a, b, g, x, y, z, interval) {
          try {
            if (!window.__pbGyroInstalled) {
              window.__pbGyroInstalled = true;
              window.__pbGyroTrustedAt = 0;
              window.addEventListener("devicemotion", function (ev) {
                try {
                  if (!ev || !ev.isTrusted) return;
                  var rr = ev.rotationRate;
                  if (!rr || !Number.isFinite(rr.alpha) || !Number.isFinite(rr.beta)) return;
                  window.__pbGyroTrustedAt = performance.now();
                } catch (e) {}
              }, true);
            }
            var t = window.__pbGyroTrustedAt || 0;
            if (t && (performance.now() - t) < 1500) return;
            var C = window.DeviceMotionEvent;
            if (!C) return;
            window.dispatchEvent(new C("devicemotion", {
              rotationRate: { alpha: a, beta: b, gamma: g },
              accelerationIncludingGravity: { x: x, y: y, z: z },
              interval: interval
            }));
          } catch (e) {}
        },
        args: [alpha, beta, gamma, ax, ay, az, iv]
      });
    }).catch(function () {});
  }

  // Native assist drag active: lock touch-action across the page so Gecko APZ does not
  // steal the synthetic drag as a pan and pointercancel the game's look surface mid-drag.
  function setAssistDrag(active) {
    resolveGyroTab().then(function (tabId) {
      if (tabId === null || tabId === undefined) return;
      return browser.scripting.executeScript({
        target: { tabId: tabId, allFrames: true },
        world: "MAIN",
        func: function (on) {
          try {
            var cls = "_adx";
            var id = "_adxs";
            var st = document.getElementById(id);
            if (on) {
              if (!st) {
                st = document.createElement("style");
                st.id = id;
                st.textContent = "html." + cls + ", html." + cls + " * { touch-action: none !important; }";
                (document.head || document.documentElement).appendChild(st);
              }
              document.documentElement.classList.add(cls);
            } else {
              document.documentElement.classList.remove(cls);
              if (st) { try { st.remove(); } catch (e2) {} }
            }
          } catch (e) {}
        },
        args: [!!active]
      });
    }).catch(function () {});
  }

  function runGyroProbe(port, seq) {
    function finish(obj) {
      try {
        port.postMessage({
          type: "gyro_probe_result", seq: seq,
          hasCtor: !!obj.hasCtor, count: Number(obj.count) || 0,
          trusted: Number(obj.trusted) || 0, frames: Number(obj.frames) || 0,
          error: obj.error || ""
        });
      } catch (e) {}
    }
    resolveGyroTab().then(function (tabId) {
      if (tabId === null || tabId === undefined) { finish({ error: "no-tab" }); return; }
      return browser.scripting.executeScript({
        target: { tabId: tabId, allFrames: true },
        world: "MAIN",
        func: function () {
          try {
            if (window.__pbGyroProbe && window.__pbGyroProbe.stop) { try { window.__pbGyroProbe.stop(); } catch (e) {} }
            var st = { n: 0, trusted: 0, hasCtor: (typeof DeviceMotionEvent !== "undefined") };
            st.h = function (ev) {
              st.n++;
              if (ev && ev.isTrusted) { st.trusted++; try { window.__pbGyroTrustedAt = performance.now(); } catch (e) {} }
            };
            st.stop = function () { try { window.removeEventListener("devicemotion", st.h); } catch (e) {} };
            window.addEventListener("devicemotion", st.h);
            window.__pbGyroProbe = st;
          } catch (e) {}
        }
      }).then(function () {
        setTimeout(function () {
          browser.scripting.executeScript({
            target: { tabId: tabId, allFrames: true },
            world: "MAIN",
            func: function () {
              var r = { hasCtor: (typeof DeviceMotionEvent !== "undefined"), count: 0, trusted: 0 };
              try {
                var st = window.__pbGyroProbe;
                if (st) {
                  r.count = st.n || 0; r.trusted = st.trusted || 0;
                  if (st.hasCtor !== undefined) r.hasCtor = !!st.hasCtor;
                  try { st.stop(); } catch (e) {}
                }
                window.__pbGyroProbe = null;
              } catch (e) {}
              return JSON.stringify(r);
            }
          }).then(function (res) {
            var out = { hasCtor: false, count: 0, trusted: 0, frames: 0, error: "" };
            var list = Array.isArray(res) ? res : [];
            for (var i = 0; i < list.length; i++) {
              var item = list[i] || {};
              if (item.error) { if (!out.error) out.error = String(item.error.message || item.error); continue; }
              var r = item.result;
              if (typeof r === "string") { try { r = JSON.parse(r); } catch (e) { r = null; } }
              if (!r || typeof r !== "object") continue;
              out.frames++;
              if (r.hasCtor) out.hasCtor = true;
              out.count += Number(r.count) || 0;
              out.trusted += Number(r.trusted) || 0;
            }
            if (!out.frames && !out.error) out.error = "no-result";
            finish(out);
          }).catch(function (e) { finish({ error: String(e) }); });
        }, 2500);
      });
    }).catch(function (e) { finish({ error: String(e) }); });
  }

  function bindPort(port, reconnectMode) {
    port.onMessage.addListener(function (msg) {
      if (typeof msg === "string") { try { msg = JSON.parse(msg); } catch (e) { return; } }
      if (!msg) return;
      if (!booted) {
        if (msg.type !== "pb_boot" || typeof msg.code !== "string" || !msg.code) return;
        booted = true;
        if (retryTimer !== null) { clearTimeout(retryTimer); retryTimer = null; }
        var code = msg.code;
        // Keep this loader port open as the native -> extension gyro channel; the payload
        // (eval'd below) opens its own port for aim/cfg/guard traffic.
        (0, eval)(code);
        return;
      }
      if (msg.type === "gyro_sample") dispatchGyroSample(msg);
      else if (msg.type === "assist_drag") setAssistDrag(msg.active);
      else if (msg.type === "gyro_probe") runGyroProbe(port, msg.seq);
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

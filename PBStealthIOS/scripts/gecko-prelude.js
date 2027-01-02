(function () {
  "use strict";
  if (window.__pbGeckoBooted) return;
  window.__pbGeckoBooted = true;

  var _pbPortListeners = [];
  var _pbRuntimeListeners = [];
  var _pbPageId = "ios-" + Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 8);
  var _pbGuardSeen = "";

  // ---- Unified FPS unlock + boost (one toggle) ----
  // Native FpsUnlocker disables WebKit's PreferPageRenderingUpdatesNear60FPSEnabled;
  // this wrapper drives requestAnimationFrame with a MessageChannel scheduler so the
  // game loop can exceed the display refresh rate when the toggle is on.
  function _pbSetFpsUnlocked(_on) {
    // native FpsUnlocker handles WebKit preference; kept for bridge compatibility
  }

  var _pbNativeRaf = (typeof window.requestAnimationFrame === "function") ? window.requestAnimationFrame : null;
  var _pbNativeCaf = (typeof window.cancelAnimationFrame === "function") ? window.cancelAnimationFrame : null;
  var _pbRafQueue = new Map();
  var _pbRafNextId = 1;
  var _pbRafActive = false;
  var _pbRafScheduled = false;
  var _pbRafScheduler = null;
  var _pbRafPort = null;

  try {
    if (typeof MessageChannel === "function") {
      var _pbRafCh = new MessageChannel();
      _pbRafPort = _pbRafCh.port2;
      _pbRafCh.port1.onmessage = function () {
        _pbRafScheduled = false;
        _pbRafFlush();
      };
    }
  } catch (e0) {}

  function _pbRafNow() {
    try { return (typeof performance !== "undefined" && performance && typeof performance.now === "function") ? performance.now() : Date.now(); }
    catch (e) { return Date.now(); }
  }

  function _pbRafSchedule() {
    if (_pbRafScheduled || !_pbRafActive) return;
    _pbRafScheduled = true;
    if (_pbRafPort) {
      try { _pbRafPort.postMessage(0); return; } catch (e1) { _pbRafPort = null; }
    }
    if (_pbRafScheduler === null) {
      _pbRafScheduler = setTimeout(function () { _pbRafScheduler = null; _pbRafScheduled = false; _pbRafFlush(); }, 0);
    }
  }

  function _pbRafFlush() {
    var batch = [];
    _pbRafQueue.forEach(function (cb, id) { batch.push([id, cb]); });
    _pbRafQueue.clear();
    var ts = _pbRafNow();
    for (var i = 0; i < batch.length; i++) {
      try { batch[i][1].call(window, ts); } catch (err) {
        try { setTimeout(function () { throw err; }, 0); } catch (e2) {}
      }
    }
    if (_pbRafActive && _pbRafQueue.size) _pbRafSchedule();
  }

  function _pbRafUnlocked(cb) {
    if (typeof cb !== "function") return 0;
    var id = _pbRafNextId++;
    _pbRafQueue.set(id, cb);
    _pbRafSchedule();
    return id;
  }

  function _pbCafUnlocked(id) {
    if (_pbRafQueue.delete(id) && !_pbRafQueue.size && _pbRafScheduler !== null) {
      try { clearTimeout(_pbRafScheduler); } catch (e3) {}
      _pbRafScheduler = null;
      _pbRafScheduled = false;
    }
  }

  function _pbRafDispatch(cb) {
    if (_pbRafActive) return _pbRafUnlocked(cb);
    if (_pbNativeRaf) return _pbNativeRaf.call(window, cb);
    return 0;
  }
  function _pbCafDispatch(id) {
    if (_pbRafQueue.has(id)) { _pbCafUnlocked(id); return; }
    if (_pbNativeCaf) { try { _pbNativeCaf.call(window, id); } catch (e) {} }
  }
  var _pbRafBound = _pbRafDispatch.bind(null);
  var _pbCafBound = _pbCafDispatch.bind(null);
  // Install once at document start before game scripts capture requestAnimationFrame
  // so toggling the FPS setting later still takes effect.
  try {
    Object.defineProperty(window, "requestAnimationFrame", { configurable: true, writable: true, value: _pbRafBound });
    Object.defineProperty(window, "cancelAnimationFrame", { configurable: true, writable: true, value: _pbCafBound });
  } catch (e4) {
    try { window.requestAnimationFrame = _pbRafBound; window.cancelAnimationFrame = _pbCafBound; } catch (e5) {}
  }

  function _pbSetFpsBoost(on) {
    on = !!on;
    if (on === _pbRafActive) return;
    _pbRafActive = on;
    if (on) {
      if (_pbRafQueue.size) _pbRafSchedule();
    } else {
      if (_pbRafScheduler !== null) {
        try { clearTimeout(_pbRafScheduler); } catch (e7) {}
        _pbRafScheduler = null;
      }
      _pbRafScheduled = false;
      if (_pbRafQueue.size) _pbRafFlush();
    }
  }

  function _pbHex(str) {
    try {
      var bytes = new TextEncoder().encode(String(str == null ? "" : str));
      var out = "";
      for (var i = 0; i < bytes.length && i < 64; i++) out += bytes[i].toString(16).padStart(2, "0");
      return out;
    } catch (e) { return ""; }
  }

  // probeMain frame (screen px, 16 bone groups) -> legacy pipe frame consumed by
  // EspOverlayView.parse (identity VP, normalized coords).
  function _pbFrameToLegacy(data) {
    try {
      if (!data || typeof data !== "object" || data.ok === false) return "ERR";
      var w = Number(data.w) || 1;
      var h = Number(data.h) || 1;
      var meTeam = (data.me && data.me.t != null) ? data.me.t : null;
      var map = [0, 2, 3, 1, 2, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15];
      var rows = [];
      var list = Array.isArray(data.players) ? data.players : [];
      for (var i = 0; i < list.length; i++) {
        var p = list[i];
        if (!p) continue;
        var aff = 1;
        if (p.t === 0 || p.t === 1) aff = (meTeam !== null && p.t === meTeam) ? 0 : 1;
        else aff = 2;
        var fields = [
          String(i), _pbHex(p.n), "0", "0", "0",
          p.vis ? "1" : "0", String(aff), String(Math.round(Number(p.hp) || 0))
        ];
        var pts = String(p.bn || "").split(";");
        for (var b = 0; b < 17; b++) {
          var raw = pts[map[b]];
          var ok = false, nx = 0, ny = 0;
          if (raw) {
            var xy = raw.split(",");
            if (xy.length === 2) {
              var px = Number(xy[0]), py = Number(xy[1]);
              if (isFinite(px) && isFinite(py)) {
                nx = (px / w) * 2 - 1;
                ny = 1 - (py / h) * 2;
                ok = true;
              }
            }
          }
          fields.push(ok ? "1" : "0", String(nx), String(ny), "0");
        }
        rows.push(fields.join(","));
      }
      return "0|1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1|0,0,0,0,0|" + rows.join(";") + ";";
    } catch (e) { return "ERR"; }
  }

  // Independent ESP poll engine. iOS-only: reached through the pack-time patch in
  // pack-ios-payload.mjs / sync-gecko.mjs, so the shared Android runtime keeps setTimeout.
  //
  // Runs on its own timer only — never requestAnimationFrame — so it is not attached to
  // the game's frame loop and never alters the game's frame pacing. Fast probes are
  // clamped to 11-16 ms (60-90 Hz): 11 ms for the 90 Hz ceiling, 16 ms for the 60 Hz floor.
  // Lobby / loading targets (> 20 ms) pass through unchanged.
  var __pbSeq = 0;
  var __pbMinMs = 11;   // 90 Hz ceiling
  var __pbMaxMs = 16;   // 60 Hz floor

  function __pbPollFire(h, fn) {
    if (h.dead) return;
    h.dead = true;
    h.timer = null;
    try { fn(); } catch (e) {}
  }

  window.__pbPoll = {
    schedule: function (fn, minMs) {
      var h = { id: ++__pbSeq, dead: false, timer: null };
      var raw = (typeof minMs === "number" && minMs > 0) ? minMs : __pbMinMs;
      var target = raw <= 20 ? Math.max(__pbMinMs, Math.min(__pbMaxMs, raw)) : raw;
      h.timer = setTimeout(function () { __pbPollFire(h, fn); }, target);
      return h;
    },
    cancel: function (h) {
      if (!h || h.dead) return;
      h.dead = true;
      if (h.timer) { clearTimeout(h.timer); h.timer = null; }
    }
  };

  function postNative(payload) {
    try {
      var out = payload;
      if (payload && payload.type === "frame") {
        var d = payload.data;
        // Match -> fast probe (clamped to 60-90 Hz by __pbPoll); lobby/loading -> back off.
        // Consumed by window.__pbPoll (gecko-prelude.js) through the pack-time patch.
        window.__pbPollMs = (d && d.players && d.players.length) ? 11 : (d && d.ok ? 50 : 150);
        out = { type: "frame_json", data: d };
      }
      try {
        // Plain object: WebKit ships it as a dictionary, so no stringify in the page and no
        // JSON re-parse in Swift.
        window.webkit.messageHandlers.pb.postMessage(out);
      } catch (eClone) {
        try { window.webkit.messageHandlers.pb.postMessage(JSON.stringify(out)); } catch (e2) {}
      }
    } catch (e) {}
  }

  var _pbPort = {
    onMessage: { addListener: function (fn) { if (typeof fn === "function") _pbPortListeners.push(fn); } },
    onDisconnect: { addListener: function () {} },
    postMessage: postNative
  };

  function dispatchRuntimeMessage(message, sender) {
    var s = sender || { id: "pbgecko@ios", tab: { id: 1 } };
    var out = undefined;
    for (var i = 0; i < _pbRuntimeListeners.length; i++) {
      try {
        var r = _pbRuntimeListeners[i](message, s);
        if (r && typeof r.then === "function") out = r;
      } catch (e) {}
    }
    return out;
  }

  var browser = {
    runtime: {
      id: "pbgecko@ios",
      connectNative: function () { return _pbPort; },
      sendMessage: function (msg, sender) { return Promise.resolve(dispatchRuntimeMessage(msg, sender)); },
      onMessage: { addListener: function (fn) { if (typeof fn === "function") _pbRuntimeListeners.push(fn); } },
      onSuspend: { addListener: function () {} }
    },
    scripting: {
      executeScript: function (opts) {
        try {
          var fn = opts && opts.func;
          var args = (opts && opts.args) || [];
          var value = fn.apply(null, args);
          return Promise.resolve(value).then(
            function (v) { return [{ result: v }]; },
            function (e) { return [{ error: { message: String((e && e.message) || e) } }]; }
          );
        } catch (e) {
          return Promise.resolve([{ error: { message: String((e && e.message) || e) } }]);
        }
      }
    },
    webRequest: {
      onBeforeRequest: { addListener: function () {} },
      filterResponseData: function () { throw new Error("webRequest unavailable in WKWebView"); }
    }
  };

  window.__pbGeckoBridge = {
    version: (typeof PB_PAYLOAD_VERSION === "string" ? PB_PAYLOAD_VERSION : ""),
    recv: function (msg) {
      var m = msg;
      if (typeof m === "string") { try { m = JSON.parse(m); } catch (e) { return; } }
      if (!m || typeof m !== "object") return;
      if (m.type === "fps_config") {
        var fpsOn = (m.unlock !== false) || (m.boost === true);
        try { _pbSetFpsUnlocked(fpsOn); } catch (eFps) {}
        try { _pbSetFpsBoost(fpsOn); } catch (eBoost) {}
        return;
      }
      for (var i = 0; i < _pbPortListeners.length; i++) {
        try { _pbPortListeners[i](m); } catch (e) {}
      }
    },
    ready: function () { try { dispatchRuntimeMessage({ type: "pb-gecko-page-ready", id: _pbPageId }); } catch (e) {} },
    gone: function () { try { dispatchRuntimeMessage({ type: "pb-gecko-page-gone", id: _pbPageId }); } catch (e) {} },
    guardOk: function (file, sha) {
      try {
        activeGuardFile = String(file || activeGuardFile);
        activeGuardSha256 = String(sha || activeGuardSha256).toLowerCase();
        guardPassed = true;
        reportStatus("guard_patched", { file: activeGuardFile, bytes: 0, sha: activeGuardSha256.slice(0, 12), fullSha: activeGuardSha256 });
        if (tabId !== null) {
          startPolling();
          if (aimCfg && aimCfg.enabled && aimCfg.active) startAimLoop();
          if (ctrlCfg && ctrlCfg.enabled) startCtrlLoop();
        }
      } catch (e) {}
    },
    guardFail: function (code, file, sha) {
      try {
        guardPassed = false;
        stopAimLoop(false);
        stopCtrlLoop();
        reportStatus(String(code || "guard_unverified"), {
          file: String(file || activeGuardFile || ""),
          sha: String(sha || "").slice(0, 12),
          fullSha: String(sha || "")
        });
      } catch (e) {}
    },
    scanGuard: function () {
      try {
        var name = "";
        var want = "";
        try { want = String(activeGuardFile || ""); } catch (eW) {}
        var pickGuard = function (str) {
          var re = /\/bundle\/([A-Za-z0-9_-]+\.js)/g;
          var mm;
          while ((mm = re.exec(str))) {
            if (!want || mm[1] === want) return mm[1];
          }
          return "";
        };
        var scripts = document.querySelectorAll("script[src]");
        for (var i = 0; i < scripts.length; i++) {
          var src = String(scripts[i].src || "");
          var m = pickGuard(src);
          if (m) { name = m; break; }
        }
        if (!name) {
          var links = document.querySelectorAll("link[href]");
          for (var l = 0; l < links.length; l++) {
            var href = String(links[l].href || "");
            var ml = pickGuard(href);
            if (ml) { name = ml; break; }
          }
        }
        if (!name) {
          try {
            var entries = performance.getEntriesByType("resource") || [];
            for (var j = entries.length - 1; j >= 0; j--) {
              var nm = String(entries[j].name || "");
              var m2 = pickGuard(nm);
              if (m2) { name = m2; break; }
            }
          } catch (e2) {}
        }
        if (!name && typeof window.__pbGuardPatched === "string" && window.__pbGuardPatched) {
          name = window.__pbGuardPatched;
        }
        if (name && name !== _pbGuardSeen) {
          _pbGuardSeen = name;
          try { window.webkit.messageHandlers.pb.postMessage(JSON.stringify({ type: "guard", msg: name })); } catch (e3) {}
        }
        return name;
      } catch (e) { return ""; }
    }
  };

  var _pbFpsInitOn = (window.__pbUnlockFps !== false) || (window.__pbBoostFps === true);
  _pbSetFpsUnlocked(_pbFpsInitOn);
  _pbSetFpsBoost(_pbFpsInitOn);

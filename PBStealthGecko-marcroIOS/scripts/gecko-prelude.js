(function () {
  "use strict";
  // Every marker this runtime needs is installed non-enumerable and is dropped
  // by the epilogue once boot completes: the guard's global audit reads
  // getOwnPropertyNames/getOwnPropertySymbols, so a page-world name is only safe
  // once it is gone (DEV_PLAN AC-2 / Phase 6). The durable fix is a named
  // WKContentWorld; until then keep this list empty at steady state.
  if (window.__pbGeckoBooted) return;
  try { Object.defineProperty(window, "__pbGeckoBooted", { value: true, enumerable: false, configurable: true }); } catch (eBoot) { window.__pbGeckoBooted = true; }

  var _pbPortListeners = [];
  var _pbRuntimeListeners = [];
  var _pbPageId = "ios-" + Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 8);
  var _pbGuardSeen = "";
  var _pbPatchedFile = ""; /* closed over: replaces the old window.__pbGuardPatched */
  // ---- Unlock FPS beyond display refresh (PC-like disable vsync / frame cap) ----
  // Bound function toString() still matches native code regex, so the guard's
  // patchedNatives check (Function.prototype.toString + /\[native code\]/) passes.
  var _pbNativeRaf = (typeof window.requestAnimationFrame === "function") ? window.requestAnimationFrame : null;
  var _pbNativeCaf = (typeof window.cancelAnimationFrame === "function") ? window.cancelAnimationFrame : null;
  var _pbRafQueue = new Map();
  var _pbRafNextId = 1;
  var _pbRafTimer = null;
  var _pbRafActive = false;
  var _pbRafFlushRef = null;

  function _pbRafNow() {
    try { return (typeof performance !== "undefined" && performance && typeof performance.now === "function") ? performance.now() : Date.now(); }
    catch (e) { return Date.now(); }
  }

  function _pbRafFlush() {
    _pbRafTimer = null;
    var batch = [];
    _pbRafQueue.forEach(function (cb, id) { batch.push([id, cb]); });
    _pbRafQueue.clear();
    var ts = _pbRafNow();
    for (var i = 0; i < batch.length; i++) {
      try { batch[i][1].call(window, ts); } catch (err) {
        try { setTimeout(function () { throw err; }, 0); } catch (e2) {}
      }
    }
    if (_pbRafActive && _pbRafQueue.size && _pbRafTimer === null) {
      _pbRafTimer = setTimeout(_pbRafFlush, 0);
    }
  }

  function _pbRafUnlocked(cb) {
    if (typeof cb !== "function") return 0;
    var id = _pbRafNextId++;
    _pbRafQueue.set(id, cb);
    if (_pbRafTimer === null) _pbRafTimer = setTimeout(_pbRafFlush, 0);
    return id;
  }

  function _pbCafUnlocked(id) {
    _pbRafQueue.delete(id);
    if (!_pbRafQueue.size && _pbRafTimer !== null) {
      try { clearTimeout(_pbRafTimer); } catch (e3) {}
      _pbRafTimer = null;
    }
  }

  _pbRafFlushRef = _pbRafFlush;
  var _pbRafBound = _pbRafUnlocked.bind(null);
  var _pbCafBound = _pbCafUnlocked.bind(null);

  function _pbSetFpsUnlocked(on) {
    on = !!on;
    if (on === _pbRafActive) return;
    if (on) {
      _pbRafActive = true;
      try {
        Object.defineProperty(window, "requestAnimationFrame", { configurable: true, writable: true, value: _pbRafBound });
        Object.defineProperty(window, "cancelAnimationFrame", { configurable: true, writable: true, value: _pbCafBound });
      } catch (e4) {
        try { window.requestAnimationFrame = _pbRafBound; window.cancelAnimationFrame = _pbCafBound; } catch (e5) {}
      }
      if (_pbRafQueue.size && _pbRafTimer === null) _pbRafTimer = setTimeout(_pbRafFlush, 0);
    } else {
      _pbRafActive = false;
      try {
        if (_pbNativeRaf) window.requestAnimationFrame = _pbNativeRaf;
        if (_pbNativeCaf) window.cancelAnimationFrame = _pbNativeCaf;
      } catch (e6) {}
      if (_pbRafTimer !== null) {
        try { clearTimeout(_pbRafTimer); } catch (e7) {}
        _pbRafTimer = null;
      }
      if (_pbRafQueue.size) _pbRafFlush(); // run pending callbacks once; they re-register on native rAF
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

  // VSync-aligned poll scheduler. iOS-only: it is reached through the pack-time patch in
  // pack-ios-payload.mjs / sync-gecko.mjs, so the shared Android runtime keeps setTimeout.
  //
  // Why: a free-running 11ms timer is not a divisor of the panel's refresh period, so an ESP
  // update gets shown for 1 frame, then 2, then 1 (the 1-1-2 judder on 120Hz ProMotion).
  // Aligning to requestAnimationFrame and snapping the interval to a whole number of vsyncs
  // makes every update last the same number of frames, and the probe rate automatically drops
  // to the game's real frame rate instead of running ahead of data that never changed.
  var __pbNow = (window.performance && window.performance.now)
    ? function () { return window.performance.now(); }
    : function () { return Date.now(); };
  var __pbLastPollAt = 0;
  var __pbPrevTs = 0;
  var __pbFramePeriod = 0;   // measured vsync period, 0 = not measured yet
  var __pbSeq = 0;

  function __pbPollFire(h, fn) {
    if (h.dead) return;
    h.dead = true;
    if (h.timer) { clearTimeout(h.timer); h.timer = null; }
    if (h.raf) { cancelAnimationFrame(h.raf); h.raf = 0; }
    __pbLastPollAt = __pbNow();
    try { fn(); } catch (e) {}
  }

  window.__pbPoll = {
    schedule: function (fn, minMs) {
      var h = { id: ++__pbSeq, dead: false, timer: null, raf: 0 };
      var target = (typeof minMs === "number" && minMs > 0) ? minMs : 11;
      if (target > 20 || typeof requestAnimationFrame !== "function") {
        // Lobby / loading rates get no benefit from vsync alignment; keep it simple.
        h.timer = setTimeout(function () { __pbPollFire(h, fn); }, target);
        return h;
      }
      var step = function () {
        if (h.dead) return;
        h.raf = requestAnimationFrame(function (ts) {
          if (h.dead) return;
          if (__pbPrevTs) {
            var d = ts - __pbPrevTs;
            if (d > 3 && d < 40) {
              __pbFramePeriod = __pbFramePeriod ? (__pbFramePeriod * 0.7 + d * 0.3) : d;
            }
          }
          __pbPrevTs = ts;
          var period = __pbFramePeriod || 16.7;
          var n = Math.max(1, Math.ceil(target / period - 0.05));
          var gap = n * period;
          // Fire on the first vsync that is due, with half-frame tolerance so the cadence
          // does not drift one frame late forever.
          if (__pbLastPollAt === 0 || ts - __pbLastPollAt >= gap - period * 0.5) {
            __pbPollFire(h, fn);
            return;
          }
          step();
        });
      };
      step();
      // Watchdog: rAF stops firing while the page is throttled or hidden. Fall back to a
      // timer instead of letting the poll loop die until the page comes back.
      h.timer = setTimeout(function () { __pbPollFire(h, fn); }, Math.max(1000, target * 4));
      return h;
    },
    cancel: function (h) {
      if (!h || h.dead) return;
      h.dead = true;
      if (h.timer) { clearTimeout(h.timer); h.timer = null; }
      if (h.raf) { cancelAnimationFrame(h.raf); h.raf = 0; }
    }
  };

  function postNative(payload) {
    try {
      var out = payload;
      if (payload && payload.type === "frame") {
        var d = payload.data;
        // Match -> vsync-aligned probe at ~the panel rate; lobby/loading -> back off.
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
    recv: function (msg) {
      var m = msg;
      if (typeof m === "string") { try { m = JSON.parse(m); } catch (e) { return; } }
      if (!m || typeof m !== "object") return;
      if (m.type === "fps_config") { try { _pbSetFpsUnlocked(m.unlock !== false); } catch (eFps) {} return; }
      for (var i = 0; i < _pbPortListeners.length; i++) {
        try { _pbPortListeners[i](m); } catch (e) {}
      }
    },
    /* Native calls setPatched through the epilogue once the patched guard module
       instantiates; GameViewController polls patchedFile() to prove the executing
       module is ours instead of the server copy (fixes the AC-6 false pass). */
    setPatched: function (file) { try { _pbPatchedFile = String(file || ""); } catch (e) {} },
    patchedFile: function () { return _pbPatchedFile; },
    ready: function () { try { dispatchRuntimeMessage({ type: "pb-gecko-page-ready", id: _pbPageId }); } catch (e) {} },
    gone: function () { try { dispatchRuntimeMessage({ type: "pb-gecko-page-gone", id: _pbPageId }); } catch (e) {} },
    guardOk: function (file, sha) {
      try {
        activeGuardFile = String(file || activeGuardFile);
        activeGuardSha256 = String(sha || activeGuardSha256).toLowerCase();
        guardPassed = true;
        reportStatus("guard_patched", { file: activeGuardFile, bytes: 0, sha: activeGuardSha256.slice(0, 12), fullSha: activeGuardSha256 });
        /* Install the wire shield as soon as the guard gate opens, without waiting
           for a feature loop to start (AC-4): report dropping must be active in the
           lobby too, where unknown-global / automation findings are raised. */
        try { acTick(true); } catch (eAc) {}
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
        if (!name && _pbPatchedFile) {
          name = _pbPatchedFile;
        }
        if (name && name !== _pbGuardSeen) {
          _pbGuardSeen = name;
          try { window.webkit.messageHandlers.pb.postMessage(JSON.stringify({ type: "guard", msg: name })); } catch (e3) {}
        }
        return name;
      } catch (e) { return ""; }
    }
  };

  try {
    var _fps = (window.__pbGuardPreload && typeof window.__pbGuardPreload.fps !== "undefined")
      ? window.__pbGuardPreload.fps !== false
      : window.__pbUnlockFps !== false;
    _pbSetFpsUnlocked(_fps);
  } catch (eFps) { _pbSetFpsUnlocked(true); }

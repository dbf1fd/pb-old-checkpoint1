import Foundation
import WebKit

#if DEBUG
/* DEV_PLAN Phase 4.1 — on-device fingerprint probe.

   Everything in the anti-cheat layer so far is a hypothesis about what the page can see.
   This turns those hypotheses into numbers: the SAME sampler runs (a) inside our
   WKWebView with the cheat runtime injected and (b) in a clean reference context, so the
   PC-side comparator (`PBStealthIOS/scripts/ios-fp-baseline.mjs --diff`) can show exactly
   which window names, DOM nodes, resource-timing entries, stack URLs, native shapes and
   media/storage signals differ from the browser the game expects.

   It is read-only against the page (it never patches, never defines properties, never
   touches the guard) and it is compiled out of Release builds entirely.

   Deliberately NOT read: the `Symbol.for("pb.attest")` Map. The guard traps descriptor
   reads on it (`armStoreTrap`, STORE_TRAP_MIN_READS = 20) and any read is itself a
   finding. We only check whether the symbol key is registered. */

enum AcProbe {

    /// Single source of truth for the sampler. `ios-fp-baseline.mjs --extract` reads this
    /// string back out to produce the plain-JS and bookmarklet variants, so the app probe
    /// and the Mobile Safari baseline can never drift apart.
    static let samplerSource = #"""
(function (tag) {
  "use strict";
  var out = {
    tag: String(tag || "?"),
    at: new Date().toISOString(),
    href: String(location.href || "").slice(0, 160),
    title: String(document.title || "").slice(0, 60)
  };

  function sortedArr(a) { var r = (a || []).slice(); r.sort(); return r; }
  function take(a, n) { return (a || []).slice(0, n || 400); }

  /* --- window shape ------------------------------------------------------- */
  try { out.ownNames = sortedArr(Object.getOwnPropertyNames(window)); } catch (e) { out.ownNamesErr = String(e); }
  try {
    var syms = [];
    var os = Object.getOwnPropertySymbols(window) || [];
    for (var i = 0; i < os.length; i++) {
      var d = "";
      try { d = String(os[i].description || os[i].toString() || ""); } catch (e2) { d = "?"; }
      syms.push(d.replace(/[^\w.:$@#\/-]/g, "?").slice(0, 40));
    }
    out.ownSymbols = sortedArr(syms);
  } catch (e3) { out.ownSymbolsErr = String(e3); }
  try { out.symbolRegistered_pbAttest = (typeof Symbol.keyFor(Symbol.for("pb.attest")) === "string"); } catch (e4) {}

  /* --- cheat/host markers we expect to find in OUR webview only ----------- */
  var markers = ["__pb", "__pbR", "__pbMem", "__pbStop", "__pbGpu", "__pbFx", "__pbPerf",
                 "__pbTexWarm", "__pbRestart", "__pbMatchFrame", "__pbMatchHost", "__pbIosIn",
                 "__pbPortLive", "__pbNativePort", "__pbGeckoBooted", "__pbGeckoBridge",
                 "__pbGuardPreload", "__pbGuardPatched", "__pbUnlockFps", "__pbPoll",
                 "__pbPollMs", "__pbFabFwd", "__pbMemSnap", "__pbAstcAb"];
  out.markers = {};
  for (var m = 0; m < markers.length; m++) {
    var k = markers[m], present = false, enumerable = false;
    try {
      present = (k in window);
      var pd = Object.getOwnPropertyDescriptor(window, k);
      if (pd) enumerable = pd.enumerable === true;
    } catch (e5) {}
    if (present) out.markers[k] = { present: true, enumerable: enumerable };
  }

  /* --- DOM: script / link / canvas / iframe nodes ------------------------- */
  function nodeInfo(n) {
    var o = { tag: String(n.tagName || "").toUpperCase() };
    try { if (n.src) o.src = String(n.src).replace(/^https?:\/\/[^/]+/, "").slice(0, 90); } catch (e) {}
    try { if (n.type) o.type = String(n.type); } catch (e) {}
    try { if (n.rel) o.rel = String(n.rel); } catch (e) {}
    try { if (n.id) o.id = String(n.id); } catch (e) {}
    try { o.inline = (!n.src) ? String(n.textContent || "").length : 0; } catch (e) {}
    try { if (n.crossOrigin != null) o.co = String(n.crossOrigin); } catch (e) {}
    return o;
  }
  try {
    var sc = document.querySelectorAll("script");
    out.scripts = [];
    for (var s = 0; s < sc.length && s < 80; s++) out.scripts.push(nodeInfo(sc[s]));
    var im = document.querySelectorAll('script[type="importmap"]');
    out.importmapNodes = im.length;
    var lp = document.querySelectorAll('link[rel="modulepreload"]');
    out.modulepreload = lp.length;
    var cv = document.querySelectorAll("canvas");
    out.canvases = [];
    for (var c = 0; c < cv.length; c++) {
      var r = cv[c].getBoundingClientRect ? cv[c].getBoundingClientRect() : null;
      out.canvases.push({ w: Math.round(r ? r.width : 0), h: Math.round(r ? r.height : 0), id: cv[c].id || "" });
    }
    var ifr = document.querySelectorAll("iframe");
    out.iframes = [];
    for (var f = 0; f < ifr.length; f++) out.iframes.push({ id: ifr[f].id || "", src: String(ifr[f].src || "").replace(/^https?:\/\/[^/]+/, "").slice(0, 80) });
    out.htmlAttrs = sortedArr((document.documentElement.attributes || []).length ? Array.prototype.map.call(document.documentElement.attributes, function (a) { return a.name; }) : []);
  } catch (e6) { out.domErr = String(e6); }

  /* --- resource timing: blob:/data:/user-script traces -------------------- */
  try {
    var entries = performance.getEntriesByType("resource") || [];
    var odd = [];
    for (var p = 0; p < entries.length; p++) {
      var nm = String(entries[p].name || "");
      if (/^(blob:|data:|user-script:|filesystem:|about:)/i.test(nm) || /\.js\?/.test(nm)) {
        odd.push({ kind: entries[p].initiatorType || "", name: nm.slice(0, 120) });
      }
    }
    out.resourceTotal = entries.length;
    out.oddResources = take(odd, 25);
  } catch (e7) { out.resErr = String(e7); }

  /* --- stack URLs per injection primitive --------------------------------
     This is the number that decides whether the blob/importmap channel and the
     page-world runtime are foreign-code-reportable. We reproduce the guard's own
     collector (Yt extractor + same-origin .js test) on frames we generate here. */
  var YT = /((?:https?|[a-z-]*extension|webkit-masked-url|user-script|app|file|blob|data|content|capacitor|about|resource)(?::|%3A)\S*?|<anonymous>)(?::\d+){1,2}\)?$/i;
  var SAME_JS = /\.(?:m?js|tsx?|wasm)$|^\/(?:cdn-cgi|@vite|@fs|@id|node_modules|src)\//;
  function classify(frames) {
    var res = { raw: [], foreign: [], trusted: 0 };
    var lines = String(frames || "").split("\n");
    for (var L = 0; L < lines.length; L++) {
      var ln = lines[L].trim();
      var mm = YT.exec(ln);
      if (!mm) continue;
      var tok = mm[1];
      res.raw.push(tok.length > 110 ? tok.slice(0, 110) : tok);
      var cls = "unknown";
      try {
        if (/^(https?:|http:)/i.test(tok)) {
          var u = new URL(tok.replace(/:\d+(:\d+)?\)?$/, ""));
          var sameHost = u.hostname === location.hostname ||
                         u.hostname.replace(/^www\./, "") === location.hostname.replace(/^www\./, "");
          cls = (sameHost && SAME_JS.test(u.pathname)) ? "trusted" : "foreign";
        } else if (/^(blob:|data:|file:|about:)/i.test(tok) || /user-script|webkit-masked-url|extension:/i.test(tok)) {
          cls = "foreign";
        } else if (tok === "<anonymous>") {
          cls = "foreign";
        }
      } catch (e) { cls = "foreign"; }
      if (cls === "trusted") res.trusted++; else res.foreign.push(tok.length > 110 ? tok.slice(0, 110) : tok);
    }
    return res;
  }
  out.stacks = {};
  function stackFrom(fn) {
    var e;
    try { fn(); } catch (err) { e = err; }
    if (!e && fn.stackHolder) e = fn.stackHolder;
    return e && e.stack ? String(e.stack) : "";
  }
  try {
    out.stacks.timeout = classify(stackFrom(function () {
      try { setTimeout(function boom() { throw new Error("probe"); }, 0); } catch (e) { }
      var err = new Error("probe");
      try { Error.captureStackTrace(err); } catch (e2) { }
      throw err;
    }));
  } catch (e8) { out.stacks.timeoutErr = String(e8); }
  try {
    out.stacks.raf = classify(stackFrom(function () {
      try { requestAnimationFrame(function boom2() { throw new Error("probe"); }); } catch (e) { }
      var err = new Error("probe"); throw err;
    }));
  } catch (e9) { out.stacks.rafErr = String(e9); }
  try {
    out.stacks.listener = classify(stackFrom(function () {
      var ev = new Error("probe");
      try { window.addEventListener("pb-ac-probe", function () { }); } catch (e) { }
      throw ev;
    }));
  } catch (e10) {}
  try { out.stackTraceLimit = (typeof Error.stackTraceLimit === "number") ? Error.stackTraceLimit : null; } catch (e11) {}

  /* --- native shapes the guard hashes ------------------------------------ */
  var WATCH = ["requestAnimationFrame", "cancelAnimationFrame", "addEventListener",
               "removeEventListener", "dispatchEvent", "send", "now", "fetch",
               "XMLHttpRequest", "WebSocket", "PointerEvent", "TouchEvent",
               "createObjectURL", "revokeObjectURL", "matchMedia", "getElementById"];
  try {
    out.natives = [];
    function tryStr(label, fn) {
      try {
        var f = fn();
        if (typeof f !== "function") return;
        var st = Function.prototype.toString.call(f);
        out.natives.push({ name: label, native: /\[native code\]/.test(st), head: String(st).replace(/\s+/g, " ").slice(0, 70), len: st.length });
      } catch (e) { out.natives.push({ name: label, error: String(e).slice(0, 50) }); }
    }
    for (var w = 0; w < WATCH.length; w++) {
      (function (name) {
        tryStr("window." + name, function () { return window[name]; });
        tryStr("EventTarget.prototype." + name, function () { return EventTarget.prototype[name]; });
        tryStr("WebSocket.prototype." + name, function () { return window.WebSocket && window.WebSocket.prototype[name]; });
        tryStr("Document.prototype." + name, function () { return Document.prototype[name]; });
        tryStr("Element.prototype." + name, function () { return Element.prototype[name]; });
      })(WATCH[w]);
    }
    out.natives = out.natives.filter(function (x) { return !x.error; });
    tryStr("Function.prototype.toString", function () { return Function.prototype.toString; });
    tryStr("performance.now", function () { return performance.now; });
    tryStr("navigator.storage.estimate", function () { return navigator.storage && navigator.storage.estimate; });
  } catch (e12) { out.nativeErr = String(e12); }

  /* --- navigator / screen / webkit --------------------------------------- */
  try {
    var n = navigator;
    out.nav = {
      ua: String(n.userAgent || ""),
      appVersion: String(n.appVersion || "").slice(0, 120),
      platform: String(n.platform || ""),
      vendor: String(n.vendor || ""),
      product: String(n.product || ""),
      maxTouchPoints: n.maxTouchPoints,
      webdriver: !!n.webdriver,
      pdfViewerEnabled: !!n.pdfViewerEnabled,
      hardwareConcurrency: n.hardwareConcurrency,
      deviceMemory: (typeof n.deviceMemory === "number") ? n.deviceMemory : null,
      languages: sortedArr(n.languages || []).join(","),
      hasUAData: (typeof n.userAgentData !== "undefined" && n.userAgentData !== null),
      hasGlobalPrivacyControl: ("globalPrivacyControl" in n),
      hasClipboard: !!n.clipboard,
      hasMediaDevices: !!n.mediaDevices,
      hasServiceWorker: ("serviceWorker" in navigator),
      hasKeyboard: ("keyboard" in navigator),
      plugins: (n.plugins ? n.plugins.length : 0)
    };
  } catch (e13) { out.navErr = String(e13); }
  try {
    out.webkit = { exists: (typeof window.webkit !== "undefined"), keys: [], handlerKeys: [] };
    if (window.webkit) {
      out.webkit.keys = sortedArr(Object.getOwnPropertyNames(window.webkit));
      try { out.webkit.handlerKeys = sortedArr(Object.getOwnPropertyNames(window.webkit.messageHandlers || {})); } catch (e14) {}
      try { out.webkit.hasTempStorage = ("webkitTemporaryStorage" in window.webkit); } catch (e15) {}
    }
  } catch (e16) { out.webkitErr = String(e16); }
  try {
    var sp = window.screen || {};
    out.screen = {
      w: sp.width, h: sp.height, aw: sp.availWidth, ah: sp.availHeight,
      dpr: window.devicePixelRatio, cd: sp.colorDepth, pd: sp.pixelDepth,
      ow: window.outerWidth, oh: window.outerHeight,
      iw: window.innerWidth, ih: window.innerHeight,
      orientation: (sp.orientation && sp.orientation.type) || "",
      isTransparent: (typeof sp.isTransparent === "boolean") ? sp.isTransparent : null
    };
  } catch (e17) { out.screenErr = String(e17); }
  try {
    var queries = ["(pointer: fine)", "(pointer: coarse)", "(any-pointer: fine)", "(any-pointer: coarse)",
                   "(hover: hover)", "(any-hover: hover)", "(any-hover: none)", "(display-mode: standalone)",
                   "(scripting: enabled)", "(update: slow)"];
    out.media = {};
    for (var q = 0; q < queries.length; q++) {
      try { out.media[queries[q]] = !!(window.matchMedia && matchMedia(queries[q]).matches); } catch (e18) { out.media[queries[q]] = null; }
    }
  } catch (e19) { out.mediaErr = String(e19); }

  /* --- private-mode / storage surface (the incognito block risk) ---------- */
  var done = [];
  function push(p, label, fn) {
    try {
      done.push(p.then(function (v) { out[label] = fn(v); }).catch(function (e) { out[label] = { error: String(e).slice(0, 60) }; }));
    } catch (e2) { out[label] = { error: String(e2).slice(0, 60) }; }
  }
  try {
    if (navigator.storage && navigator.storage.estimate) {
      push(navigator.storage.estimate(), "storageEstimate", function (v) {
        return { usage: Number(v.usage || 0), quota: Number(v.quota || 0), ratio: v.quota ? Math.round((v.usage / v.quota) * 1e6) / 1e6 : null };
      });
    } else out.storageEstimate = { absent: true };
  } catch (e20) { out.storageEstimate = { error: String(e20).slice(0, 60) }; }
  try {
    out.storageFlags = {
      hasQueryUsage: !!(window.webkitRequestFileSystem && window.webkitRequestFileSystem.TEMPORARY !== undefined) || typeof (webkitRequestFileSystem && webkitRequestFileSystem) === "function",
      hasTemporaryStorage: ("webkitTemporaryStorage" in window),
      hasPersistentStorage: ("webkitPersistentStorage" in window),
      localWritable: (function () { try { localStorage.setItem("pb-ac-probe", "1"); localStorage.removeItem("pb-ac-probe"); return true; } catch (e) { return false; } })(),
      sessionWritable: (function () { try { sessionStorage.setItem("pb-ac-probe", "1"); sessionStorage.removeItem("pb-ac-probe"); return true; } catch (e) { return false; } })(),
      idbOpenable: ("indexedDB" in window),
      cachesPresent: ("caches" in window),
      gameBid_local: (function () { try { var v = localStorage.getItem("pbweb.mac") || ""; return { len: v.length, head: v.slice(0, 4) }; } catch (e) { return null; } })(),
      gameBid_cookie: (function () { var mm = /(?:^|; )pbweb_bid=([^;]*)/.exec(document.cookie || ""); return mm ? { len: decodeURIComponent(mm[1]).length, head: decodeURIComponent(mm[1]).slice(0, 4) } : null; })(),
      pcInput_storage: (function () { var r = []; try { for (var i = 0; i < sessionStorage.length; i++) { var k = sessionStorage.key(i); if (/pcInput|noMouseSeen|device/i.test(k)) r.push(k); } } catch (e) { } return r; })()
    };
  } catch (e21) { out.storageFlagsErr = String(e21); }

  /* --- audio/video capability (9096 h264/widevine inputs) ----------------- */
  try {
    out.mediaCaps = { MediaSource: !!window.MediaSource, webkitMediaSource: !!window.webkitMediaSource, requestMediaKeys: ("requestMediaKeySystemAccess" in navigator), FairPlay: false };
    if (navigator.requestMediaKeySystemAccess) {
      push(navigator.requestMediaKeySystemAccess("com.apple.fps.1_0", [{ initDataTypes: ["cenc"], videoCapabilities: [{ contentType: 'video/mp4;codecs="avc1.42E01E"' }] }]).then(function () { return true; }, function () { return false; }), "mediaCapsFps", function (v) { return v; });
    }
    if (window.MediaSource && MediaSource.isTypeSupported) {
      out.mediaCaps.h264 = !!MediaSource.isTypeSupported('video/mp4; codecs="avc1.42E01E"');
      out.mediaCaps.vp9 = !!MediaSource.isTypeSupported('video/webm; codecs="vp9"');
    }
  } catch (e22) { out.mediaCapsErr = String(e22); }

  /* --- WebGL renderer string (feeds 9003/9096 gr) ------------------------- */
  try {
    var cv2 = document.createElement("canvas");
    var gl = cv2.getContext("webgl2") || cv2.getContext("webgl");
    if (gl) {
      var dbg = gl.getExtension("WEBGL_debug_renderer_info");
      out.gl = {
        version: String(gl.getParameter(gl.VERSION) || "").slice(0, 80),
        vendor: String(gl.getParameter(gl.VENDOR) || "").slice(0, 60),
        renderer: dbg ? String(gl.getParameter(dbg.UNMASKED_RENDERER_WEBGL) || "").slice(0, 100) : null,
        vendorUnmasked: dbg ? String(gl.getParameter(dbg.UNMASKED_VENDOR_WEBGL) || "").slice(0, 60) : null,
        api: (!!window.WebGL2RenderingContext && gl instanceof WebGL2RenderingContext) ? 2 : 1
      };
      try { gl.getExtension("WEBGL_lose_context").loseContext(); } catch (eGL) { }
    } else out.gl = { absent: true };
  } catch (e23) { out.glErr = String(e23); }

  /* --- devtools timing probes (console.table vs console.log) -------------- */
  try {
    var rows = [];
    for (var r2 = 0; r2 < 12; r2++) rows.push({ id: r2, a: "pb", b: r2 * 3.5, c: [r2, r2 + 1], d: { x: r2 } });
    var t0 = performance.now();
    if (console.table) console.table(rows);
    var tTable = performance.now() - t0;
    var t1 = performance.now();
    if (console.log) console.log(rows);
    var tLog = performance.now() - t1;
    out.consoleTiming = { tableMs: Math.round(tTable * 1000) / 1000, logMs: Math.round(tLog * 1000) / 1000, ratio: tLog > 0 ? Math.round((tTable / tLog) * 100) / 100 : null };
  } catch (e24) { out.consoleTimingErr = String(e24); }

  /* --- game bridge / input channel --------------------------------------- */
  try {
    out.game = {
      matchFrame: !!(window.__pbMatchFrame && typeof window.__pbMatchFrame.win === "function"),
      matchHost: !!window.__pbMatchHost,
      iosIn: (typeof window.__pbIosIn === "function"),
      portLive: !!window.__pbPortLive,
      nativePort: !!window.__pbNativePort,
      pointerHandler: !!(window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.pbPointer),
      pbHandler: !!(window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.pb),
      frameCount: (window.frames ? window.frames.length : 0),
      uaTouch0: /[?&]touch=0/.test(location.search),
      readyState: String(document.readyState || "")
    };
  } catch (e25) { out.gameErr = String(e25); }

  return Promise.all(done).then(function () {
    try { return JSON.stringify(out); } catch (e26) { return JSON.stringify({ tag: out.tag, jsonErr: String(e26) }); }
  });
})
"""#

    /// Runs the sampler in an existing web view and returns the JSON string.
    /// The sampler is read-only; it never mutates the page.
    static func run(in webView: WKWebView, tag: String, completion: @escaping (String?) -> Void) {
        let js = "(\(samplerSource))(\(jsQuote(tag)))"
        webView.evaluateJavaScript(js) { obj, err in
            if let err = err {
                NSLog("PBS_PROBE sampler error (%@): %@", tag, String(err.localizedDescription.prefix(120)))
                completion(nil)
                return
            }
            if let s = obj as? String { completion(s); return }
            /* Some WebKit builds hand the resolved value back as a dictionary. */
            if let d = obj, let data = try? JSONSerialization.data(withJSONObject: d, options: []),
               let s = String(data: data, encoding: .utf8) { completion(s); return }
            completion(nil)
        }
    }

    /// Samples a *clean* WKWebView (no user scripts, no custom UA, default content world)
    /// on the same URL: the closest in-app reference for "what the game sees without us".
    /// The real Mobile Safari baseline comes from the bookmarklet that
    /// `ios-fp-baseline.mjs --extract` generates.
    static func referenceProbe(url: URL, waitSeconds: Double = 12,
                              completion: @escaping (String?) -> Void) {
        let cfg = WKWebViewConfiguration()
        cfg.defaultWebpagePreferences.allowsContentJavaScript = true
        let wv = WKWebView(frame: CGRect(x: 0, y: 0, width: 1280, height: 720), configuration: cfg)
        wv.navigationDelegate = ReferenceHolder.shared
        ReferenceHolder.shared.keep(wv)
        wv.load(URLRequest(url: url))
        DispatchQueue.main.asyncAfter(deadline: .now() + max(3, waitSeconds)) {
            run(in: wv, tag: "reference-webview") { json in
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { ReferenceHolder.shared.release(wv) }
                completion(json)
            }
        }
    }

    private static func jsQuote(_ s: String) -> String {
        let esc = s.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: "\"", with: "\\\"")
        return "\"\(esc)\""
    }

    /// Writes the dump next to the app's documents so it can be pulled out with
    /// Finder -> Files (dev builds) or AirDrop, then fed to the comparator.
    @discardableResult
    static func save(_ json: String, tag: String) -> String {
        let stamp = ISO8601DateFormatter().string(from: Date()).replacingOccurrences(of: ":", with: "-")
        let name = "ac-fp-\(tag)-\(stamp).json"
        let dir = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSTemporaryDirectory())
        let url = dir.appendingPathComponent(name)
        do {
            try json.write(to: url, atomically: true, encoding: .utf8)
            NSLog("PBS_PROBE wrote %@ (%d bytes)", name, json.utf8.count)
            UIPasteboard.general.string = json
            return url.path
        } catch {
            NSLog("PBS_PROBE write failed: %@", String(error.localizedDescription.prefix(120)))
            return ""
        }
    }

    /// One-shot: probe the live game view, log the summary, keep the file for the PC tool.
    static func probeAndSave(_ webView: WKWebView, tag: String) {
        run(in: webView, tag: tag) { json in
            guard let json = json else { return }
            NSLog("PBS_PROBE %@ %@", tag, String(json.prefix(400)))
            let path = save(json, tag: tag)
            if !path.isEmpty { NSLog("PBS_PROBE file: %@", path) }
        }
    }

    private final class ReferenceHolder: NSObject, WKNavigationDelegate {
        static let shared = ReferenceHolder()
        private var retained: [WKWebView] = []
        func keep(_ wv: WKWebView) { retained.append(wv) }
        func release(_ wv: WKWebView) { retained.removeAll { $0 === wv } }
    }
}
#endif

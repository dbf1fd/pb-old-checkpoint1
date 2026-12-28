import UIKit
import WebKit
import QuartzCore
import ObjectiveC

/// Live iOS Unlock FPS + Boost FPS engine for ROGMacroIOS WKWebView.
/// - Disables WebKit's PreferPageRenderingUpdatesNear60FPSEnabled feature flag.
/// - Drives a max-Hz CADisplayLink (ProMotion 120Hz) and nudges _updateVisibleContentRects.
/// - Supports both Vsync-locked (AUTO / <= maxHz) AND Over-Hz / Uncapped MessageChannel rAF
///   (120 / 144 / 240 / UNCAP) with frame-cost guard + compositor yield.
@objcMembers
final class ROGFpsUnlocker: NSObject {
    static let shared = ROGFpsUnlocker()

    private weak var webView: WKWebView?
    private var link: CADisplayLink?
    private var unlockOn = false
    private var boostOn = false
    private var targetFps = 0

    private override init() {
        super.init()
    }

    var maxDisplayHz: Int {
        return max(60, UIScreen.main.maximumFramesPerSecond)
    }

    func configure(_ configuration: WKWebViewConfiguration, unlockFps: Bool) {
        applyWebKit60FpsCap(configuration.preferences, disableCap: unlockFps)
    }

    func apply(webView: WKWebView?, unlockFps: Bool, boostFps: Bool, targetFps: Int) {
        self.webView = webView
        self.unlockOn = unlockFps
        self.boostOn = boostFps
        self.targetFps = targetFps

        if let wv = webView {
            applyWebKit60FpsCap(wv.configuration.preferences, disableCap: unlockFps)
        }

        if unlockFps {
            startDisplayLink()
        } else {
            stopDisplayLink()
        }

        injectLiveJS(into: webView)
    }

    func reapplyToLoadedPage(_ webView: WKWebView) {
        self.webView = webView
        if unlockOn || boostOn {
            injectLiveJS(into: webView)
        }
    }

    func stop() {
        stopDisplayLink()
        webView = nil
    }

    private func startDisplayLink() {
        guard link == nil else { return }
        let maxFps = maxDisplayHz
        let l = CADisplayLink(target: self, selector: #selector(tick))
        if #available(iOS 15.0, *) {
            let hi = Float(maxFps)
            l.preferredFrameRateRange = CAFrameRateRange(minimum: hi, maximum: hi, preferred: hi)
        } else {
            l.preferredFramesPerSecond = maxFps
        }
        l.add(to: .main, forMode: .common)
        link = l
    }

    private func stopDisplayLink() {
        link?.invalidate()
        link = nil
    }

    @objc private func tick() {
        guard let wv = webView else { return }
        let sel = NSSelectorFromString("_updateVisibleContentRects")
        if wv.responds(to: sel) {
            _ = wv.perform(sel)
        }
    }

    private func applyWebKit60FpsCap(_ prefs: WKPreferences, disableCap: Bool) {
        let featuresSel = NSSelectorFromString("_features")
        guard prefs.responds(to: featuresSel),
              let result = prefs.perform(featuresSel),
              let list = result.takeUnretainedValue() as? NSArray else { return }
        let setSel = NSSelectorFromString("_setEnabled:forFeature:")
        guard let cls = object_getClass(prefs),
              let imp = class_getMethodImplementation(cls, setSel) else { return }
        typealias SetEnabledIMP = @convention(c) (AnyObject, Selector, Bool, AnyObject) -> Void
        let setEnabled = unsafeBitCast(imp, to: SetEnabledIMP.self)
        let keySel = NSSelectorFromString("key")
        let nameSel = NSSelectorFromString("name")
        for item in list {
            guard let feature = item as? NSObject else { continue }
            var key = ""
            if feature.responds(to: keySel),
               let s = feature.perform(keySel)?.takeUnretainedValue() as? String {
                key = s
            }
            if key.isEmpty, feature.responds(to: nameSel),
               let s = feature.perform(nameSel)?.takeUnretainedValue() as? String {
                key = s
            }
            if key == "PreferPageRenderingUpdatesNear60FPSEnabled" {
                setEnabled(prefs, setSel, !disableCap, feature)
                return
            }
        }
    }

    static func bootScript(unlockFps: Bool, boostFps: Bool, targetFps: Int, maxHz: Int) -> String {
        let u = unlockFps ? "true" : "false"
        let b = boostFps ? "true" : "false"
        return """
        (function(){
          'use strict';
          var K = '__rogFpsState';
          var st = window[K];
          if (!st) {
            st = {
              active: false, boost: false, targetFps: 0, targetMs: 0, maxHz: \(maxHz),
              nativeRaf: window.requestAnimationFrame.bind(window),
              nativeCaf: window.cancelAnimationFrame.bind(window),
              nativeDpr: window.devicePixelRatio || 1,
              nextId: 1, queue: new Map(), nativeMap: new Map(), vsyncMap: new Map(),
              timer: null, mc: null, nextAt: 0, vsyncNextAt: 0, burstCnt: 0, lastCost: 0,
              fps: 0, fpsCnt: 0, fpsT0: 0, nativeFps: 0, nativeMax: 0, monRunning: false
            };
            try { st.mc = new MessageChannel(); } catch(_) {}
            st.tickFps = function(now){
              if (!st.fpsT0) { st.fpsT0 = now; st.fpsCnt = 0; return; }
              st.fpsCnt++;
              var span = now - st.fpsT0;
              if (span >= 500) {
                st.fps = Math.round(st.fpsCnt * 1000 / span);
                st.fpsCnt = 0; st.fpsT0 = now;
              }
            };
            st.startMonitor = function(){
              if (st.monRunning) return;
              st.monRunning = true;
              var c = 0, t0 = 0;
              var loop = function(ts){
                if (c === 0) { t0 = ts; c = 1; }
                else {
                  c++;
                  var sp = ts - t0;
                  if (sp >= 500) {
                    st.nativeFps = Math.round((c - 1) * 1000 / sp);
                    if (st.nativeFps > st.nativeMax) st.nativeMax = st.nativeFps;
                    c = 0; t0 = ts;
                  }
                }
                try { st.nativeRaf(loop); } catch(_) { st.monRunning = false; }
              };
              try { st.nativeRaf(loop); } catch(_) { st.monRunning = false; }
            };
            // Mode selection:
            // - 'uncapped': targetFps > maxHz (e.g. 90/120/144/240 on 60Hz, or 144/240/UNCAP on 120Hz)
            // - 'skip': targetFps < maxHz (e.g. 60 on 120Hz) using exact vsync skip
            // - 'native': AUTO (0) or targetFps == maxHz using hardware vsync
            st.mode = function(){
              var hz = st.maxHz || 60;
              if (st.targetFps >= 999 || (st.targetFps > 0 && st.targetFps > hz + 2)) return 'uncapped';
              var floorMs = 1000 / hz;
              if (st.targetMs > floorMs * 1.05 && st.nativeMax >= Math.max(45, hz * 0.85)) return 'skip';
              return 'native';
            };
            st.scheduleNative = function(cb){
              var sid = st.nextId++;
              var nid = st.nativeRaf(function(ts){
                st.nativeMap.delete(sid);
                if (st.active) st.tickFps(performance.now());
                try { cb(ts); } catch(_) {}
              });
              st.nativeMap.set(sid, nid);
              return sid;
            };
            st.skipPoll = function(rec, id){
              st.nativeRaf(function(ts){
                if (!rec.on || !st.active) return;
                if (st.mode() !== 'skip') { st.vsyncMap.delete(id); st.scheduleNative(rec.cb); return; }
                var t = st.targetMs || (1000 / Math.max(30, st.maxHz));
                if (st.vsyncNextAt <= 0 || Math.abs(ts - st.vsyncNextAt) > t * 4) st.vsyncNextAt = ts;
                if (ts + 0.5 >= st.vsyncNextAt) {
                  st.vsyncNextAt += t;
                  if (st.vsyncNextAt < ts) st.vsyncNextAt = ts + t;
                  st.vsyncMap.delete(id);
                  st.tickFps(performance.now());
                  try { rec.cb(ts); } catch(_) {}
                } else {
                  st.skipPoll(rec, id);
                }
              });
            };
            st.flush = function(){
              st.timer = null;
              if (!st.active) return;
              var batch = Array.from(st.queue.values());
              st.queue.clear();
              var t0 = performance.now();
              for (var i = 0; i < batch.length; i++) {
                try { batch[i](t0); } catch(_) {}
              }
              var t1 = performance.now();
              if (batch.length > 0) {
                var cost = Math.max(0, t1 - t0);
                st.lastCost = cost;
                var paced = (st.targetFps >= 999) ? 0 : (st.targetMs > 0 ? st.targetMs : 0);
                var guard = st.boost ? 1.03 : 1.12;
                if (cost * guard > paced) paced = cost * guard;
                st.nextAt = t0 + paced;
                st.tickFps(t1);
              }
              if (st.active && st.queue.size > 0) st.scheduleUncapped();
            };
            if (st.mc) st.mc.port1.onmessage = st.flush;
            st.scheduleUncapped = function(){
              if (!st.active || st.timer !== null || st.queue.size === 0) return;
              var wait = st.nextAt > 0 ? (st.nextAt - performance.now()) : 0;
              st.burstCnt = (st.burstCnt + 1) & 3;
              // Yield to touch/compositor every 4th frame or when wait > 1.5ms to prevent UI lockups
              if (wait <= 1.5 && st.mc && st.burstCnt !== 0) {
                st.timer = -1;
                st.mc.port2.postMessage(0);
              } else {
                st.timer = setTimeout(st.flush, Math.max(0, wait));
              }
            };
            st.raf = function(cb){
              if (typeof cb !== 'function') return 0;
              var m = st.mode();
              if (m === 'native') return st.scheduleNative(cb);
              if (m === 'skip') {
                var vid = st.nextId++;
                var rec = { cb: cb, on: true };
                st.vsyncMap.set(vid, rec);
                st.skipPoll(rec, vid);
                return vid;
              }
              var id = st.nextId++;
              st.queue.set(id, cb);
              st.scheduleUncapped();
              return id;
            };
            st.caf = function(id){
              var nid = st.nativeMap.get(id);
              if (nid !== undefined) { st.nativeMap.delete(id); try { st.nativeCaf(nid); } catch(_) {} return; }
              var rec = st.vsyncMap.get(id);
              if (rec) { rec.on = false; st.vsyncMap.delete(id); return; }
              st.queue.delete(id);
            };
            st.applyBoost = function(on){
              st.boost = !!on;
              var styleId = '__rogBoostCss';
              var el = document.getElementById(styleId);
              if (on) {
                if (!el && document.head) {
                  el = document.createElement('style');
                  el.id = styleId;
                  el.textContent = '*{backdrop-filter:none !important;-webkit-backdrop-filter:none !important;box-shadow:none !important;}canvas{image-rendering:optimizeSpeed !important;}';
                  document.head.appendChild(el);
                }
                var targetDpr = st.nativeDpr > 2.2 ? 1.5 : (st.nativeDpr > 1.5 ? 1.35 : st.nativeDpr);
                try { Object.defineProperty(window, 'devicePixelRatio', { configurable: true, get: function(){ return targetDpr; } }); } catch(_) {}
                try { window.dispatchEvent(new Event('resize')); } catch(_) {}
              } else {
                if (el) el.remove();
                try { Object.defineProperty(window, 'devicePixelRatio', { configurable: true, get: function(){ return st.nativeDpr; } }); } catch(_) {}
                try { window.dispatchEvent(new Event('resize')); } catch(_) {}
              }
            };
            window[K] = st;
            window.__rogFpsApply = function(cfg){
              cfg = cfg || {};
              st.maxHz = Math.max(60, Number(cfg.maxHz) || st.maxHz || 60);
              var tf = Number(cfg.targetFps || 0);
              st.targetFps = (isFinite(tf) && tf > 0) ? (tf >= 999 ? 999 : Math.max(30, Math.min(360, Math.round(tf)))) : 0;
              st.targetMs = (st.targetFps > 0 && st.targetFps < 999) ? (1000 / st.targetFps) : 0;
              st.startMonitor();
              st.applyBoost(!!cfg.boost);
              if (cfg.unlock) {
                if (!st.active) {
                  st.active = true;
                  st.nextAt = 0; st.vsyncNextAt = 0; st.fps = 0; st.fpsCnt = 0; st.fpsT0 = 0;
                  try {
                    Object.defineProperty(window, 'requestAnimationFrame', { configurable: true, writable: true, value: st.raf });
                    Object.defineProperty(window, 'cancelAnimationFrame', { configurable: true, writable: true, value: st.caf });
                  } catch(_) {
                    window.requestAnimationFrame = st.raf;
                    window.cancelAnimationFrame = st.caf;
                  }
                }
                if (st.queue.size > 0) st.scheduleUncapped();
              } else if (st.active) {
                st.active = false;
                if (st.timer && st.timer !== -1) { clearTimeout(st.timer); }
                st.timer = null;
                try {
                  window.requestAnimationFrame = st.nativeRaf;
                  window.cancelAnimationFrame = st.nativeCaf;
                } catch(_) {}
                st.queue.forEach(function(cb){ try { st.nativeRaf(cb); } catch(_) {} });
                st.queue.clear();
                st.vsyncMap.forEach(function(rec){ rec.on = false; try { st.nativeRaf(rec.cb); } catch(_) {} });
                st.vsyncMap.clear();
              }
              return { active: st.active, boost: st.boost, fps: st.fps || st.nativeFps, maxHz: st.maxHz, mode: st.mode() };
            };
          }
          window.__rogFpsApply({ unlock: \(u), boost: \(b), targetFps: \(targetFps), maxHz: \(maxHz) });
        })();
        """
    }

    private func injectLiveJS(into webView: WKWebView?) {
        guard let wv = webView else { return }
        let js = Self.bootScript(unlockFps: unlockOn, boostFps: boostOn, targetFps: targetFps, maxHz: maxDisplayHz)
        wv.evaluateJavaScript(js, completionHandler: nil)
    }
}

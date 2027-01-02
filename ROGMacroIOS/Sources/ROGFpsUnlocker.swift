import UIKit
import WebKit
import QuartzCore
import ObjectiveC

/// 100% Pure Native iOS ProMotion High-Refresh Unlocker (ZERO JavaScript injected into game page).
/// - Info.plist CADisableMinimumFrameDurationOnPhone = true opts the app into 120Hz ProMotion.
/// - Toggles WebKit's internal PreferPageRenderingUpdatesNear60FPSEnabled feature flag.
/// - Drives a max-Hz CADisplayLink and nudges _updateVisibleContentRects natively.
@objcMembers
final class ROGFpsUnlocker: NSObject {
    static let shared = ROGFpsUnlocker()

    private weak var webView: WKWebView?
    private var link: CADisplayLink?
    private var unlockOn = false

    private override init() {
        super.init()
    }

    var maxDisplayHz: Int {
        return max(60, UIScreen.main.maximumFramesPerSecond)
    }

    func configure(_ configuration: WKWebViewConfiguration, unlockFps: Bool) {
        applyWebKit60FpsCap(configuration.preferences, disableCap: unlockFps)
    }

    func apply(webView: WKWebView?, unlockFps: Bool) {
        self.webView = webView
        self.unlockOn = unlockFps

        if let wv = webView {
            applyWebKit60FpsCap(wv.configuration.preferences, disableCap: unlockFps)
        }

        if unlockFps {
            startDisplayLink()
        } else {
            stopDisplayLink()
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

    private func featureList(_ prefs: WKPreferences) -> NSArray? {
        let sel = NSSelectorFromString("_features")
        let clsObj: AnyObject = WKPreferences.self
        if clsObj.responds(to: sel),
           let r = clsObj.perform(sel)?.takeUnretainedValue() as? NSArray {
            return r
        }
        if prefs.responds(to: sel),
           let r = prefs.perform(sel)?.takeUnretainedValue() as? NSArray {
            return r
        }
        return nil
    }

    private func applyWebKit60FpsCap(_ prefs: WKPreferences, disableCap: Bool) {
        guard let list = featureList(prefs) else { return }
        let setSel = NSSelectorFromString("_setEnabled:forFeature:")
        guard prefs.responds(to: setSel),
              let cls = object_getClass(prefs),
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
}

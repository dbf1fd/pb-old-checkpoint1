import UIKit
import WebKit
import ObjectiveC

/// Pure native WebKit high-refresh unlock for the ROGMacroIOS WKWebView.
/// - Info.plist CADisableMinimumFrameDurationOnPhone = true opts into ProMotion.
/// - Toggles WebKit's PreferPageRenderingUpdatesNear60FPSEnabled preference only.
///   No CADisplayLink/_updateVisibleContentRects tick: that caused visible ~30fps
///   stutter on some devices; WebKit's native vsync rAF is smooth once the cap is off.
@objcMembers
final class ROGFpsUnlocker: NSObject {
    static let shared = ROGFpsUnlocker()

    private weak var webView: WKWebView?

    private override init() {
        super.init()
    }

    func configure(_ configuration: WKWebViewConfiguration, unlockFps: Bool) {
        applyWebKit60FpsCap(configuration.preferences, disableCap: unlockFps)
    }

    func apply(webView: WKWebView?, unlockFps: Bool) {
        self.webView = webView
        if let wv = webView {
            applyWebKit60FpsCap(wv.configuration.preferences, disableCap: unlockFps)
        }
    }

    func stop() {
        if let wv = webView {
            applyWebKit60FpsCap(wv.configuration.preferences, disableCap: false)
        }
        webView = nil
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
            if key == "PreferPageRenderingUpdatesNear60FPSEnabled" ||
               key.lowercased().contains("near60fps") {
                setEnabled(prefs, setSel, !disableCap, feature)
                return
            }
        }
    }
}

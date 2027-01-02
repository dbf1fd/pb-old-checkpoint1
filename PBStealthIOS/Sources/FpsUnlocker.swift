import UIKit
import WebKit
import ObjectiveC

/// Native WebKit high-refresh preference control for the game WKWebView.
/// - CADisableMinimumFrameDurationOnPhone (Info.plist) opts the app into >60Hz.
/// - Toggles WebKit's PreferPageRenderingUpdatesNear60FPSEnabled feature flag
///   (iOS 16.4+ class method, older instance fallback); no CADisplayLink tick,
///   which caused WebContent to drop to ~30fps on some devices.
final class FpsUnlocker: NSObject {
    static let shared = FpsUnlocker()

    private weak var webView: WKWebView?
    private var featureLogged = false

    private override init() {
        super.init()
    }

    func configure(_ configuration: WKWebViewConfiguration, enabled: Bool) {
        applyWebKitPreference(configuration.preferences, disableCap: enabled)
    }

    func apply(webView: WKWebView?, enabled: Bool) {
        self.webView = webView
        if let wv = webView {
            applyWebKitPreference(wv.configuration.preferences, disableCap: enabled)
        }
    }

    func stop() {
        if let wv = webView {
            applyWebKitPreference(wv.configuration.preferences, disableCap: false)
        }
        webView = nil
    }

    /// WebKit exposes the feature table as +[WKPreferences _features] (iOS 16.4+),
    /// and as an instance method on older builds. Try both through perform(_:)
    /// so a nil/absent feature table returns nil instead of a bogus object pointer.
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

    private func applyWebKitPreference(_ prefs: WKPreferences, disableCap: Bool) {
        guard let list = featureList(prefs) else {
            if !featureLogged {
                featureLogged = true
                NSLog("PBS_FPS webkit features unavailable")
            }
            return
        }
        let setSel = NSSelectorFromString("_setEnabled:forFeature:")
        guard prefs.responds(to: setSel) else { return }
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
            if key == "PreferPageRenderingUpdatesNear60FPSEnabled" ||
               key.lowercased().contains("near60fps") {
                setEnabled(prefs, setSel, !disableCap, feature)
                if !featureLogged {
                    featureLogged = true
                    NSLog("PBS_FPS webkit 60fps cap %@ (%@)", disableCap ? "disabled" : "enabled", key)
                }
                return
            }
        }
        if !featureLogged {
            featureLogged = true
            NSLog("PBS_FPS webkit 60fps feature not found (%ld features)", list.count)
        }
    }
}

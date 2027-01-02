import UIKit
import WebKit
import QuartzCore
import ObjectiveC

/// Best-effort iOS high-refresh unlock for the game WKWebView.
/// - CADisableMinimumFrameDurationOnPhone (Info.plist) opts the app into >60Hz.
/// - Disables WebKit's internal PreferPageRenderingUpdatesNear60FPSEnabled feature.
/// - Drives a max-Hz CADisplayLink and nudges WebContent via private
///   _updateVisibleContentRects so rendering is not parked at 60fps.
final class FpsUnlocker: NSObject {
    static let shared = FpsUnlocker()

    private weak var webView: WKWebView?
    private var link: CADisplayLink?
    private var tickCount = 0
    private var featureLogged = false

    private override init() {
        super.init()
    }

    func configure(_ configuration: WKWebViewConfiguration) {
        applyWebKitPreference(configuration.preferences)
    }

    func start(_ webView: WKWebView) {
        self.webView = webView
        applyWebKitPreference(webView.configuration.preferences)
        if link == nil {
            let screenFps = webView.window?.screen.maximumFramesPerSecond ?? UIScreen.main.maximumFramesPerSecond
            let maxFps = max(60, screenFps)
            let l = CADisplayLink(target: self, selector: #selector(tick))
            if #available(iOS 15.0, *) {
                l.preferredFrameRateRange = CAFrameRateRange(minimum: 60, maximum: Float(maxFps), preferred: Float(maxFps))
            } else {
                l.preferredFramesPerSecond = maxFps
            }
            l.add(to: .main, forMode: .common)
            link = l
            NSLog("PBS_FPS unlock start max=\(maxFps)")
        }
    }

    func stop() {
        link?.invalidate()
        link = nil
        webView = nil
        tickCount = 0
        NSLog("PBS_FPS unlock stop")
    }

    @objc private func tick() {
        guard let wv = webView else { return }
        let sel = NSSelectorFromString("_updateVisibleContentRects")
        if wv.responds(to: sel) { _ = wv.perform(sel) }
        tickCount += 1
        if tickCount == 120 { NSLog("PBS_FPS unlock tick ok") }
    }

    /// WebKit exposes the feature table as +[WKPreferences _features] on current iOS,
    /// and as an instance method on older builds. Try both.
    private func featureList(_ prefs: WKPreferences) -> NSArray? {
        let sel = NSSelectorFromString("_features")
        if prefs.responds(to: sel),
           let r = prefs.perform(sel)?.takeUnretainedValue() as? NSArray {
            return r
        }
        let cls: AnyClass = type(of: prefs)
        guard let method = class_getClassMethod(cls, sel) else { return nil }
        typealias GetFeaturesIMP = @convention(c) (AnyObject, Selector) -> Unmanaged<AnyObject>?
        let fn = unsafeBitCast(method_getImplementation(method), to: GetFeaturesIMP.self)
        let clsObj: AnyObject = unsafeBitCast(cls, to: AnyObject.self)
        guard let obj = fn(clsObj, sel) else { return nil }
        return obj.takeUnretainedValue() as? NSArray
    }

    private func applyWebKitPreference(_ prefs: WKPreferences) {
        guard let list = featureList(prefs) else {
            if !featureLogged {
                featureLogged = true
                NSLog("PBS_FPS webkit features unavailable")
            }
            return
        }
        let setSel = NSSelectorFromString("_setEnabled:forFeature:")
        guard let cls = object_getClass(prefs) else { return }
        let imp = class_getMethodImplementation(cls, setSel)
        guard let imp = imp else { return }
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
                setEnabled(prefs, setSel, false, feature)
                if !featureLogged {
                    featureLogged = true
                    NSLog("PBS_FPS webkit 60fps cap disabled (%@)", key)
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

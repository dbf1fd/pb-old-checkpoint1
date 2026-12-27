import UIKit
import WebKit

/// WKWebView host for web games (shootingpoint.xyz). Attaches LicenseGate & ROGOverlayUI
/// directly as pass-through subviews (no second UIWindow, no dyld constructor crash).
final class ROGGameViewController: UIViewController, WKNavigationDelegate, WKUIDelegate {
    private var webView: WKWebView!
    private var overlayStarted = false

    private static let touchBridgeJS = """
    (function(){
      if (window.__rogTouch) return;
      const active = new Map();
      function fire(type, slot, nx, ny){
        const w = window.innerWidth || document.documentElement.clientWidth || 1;
        const h = window.innerHeight || document.documentElement.clientHeight || 1;
        const x = Math.max(1, Math.min(w - 1, nx * w));
        const y = Math.max(1, Math.min(h - 1, ny * h));
        const pid = 100 + (slot % 4);
        if (type === 'flush'){
          for (const s of Array.from(active.keys())) fire('up', s, 0.5, 0.5);
          return;
        }
        let target = (type === 'down')
          ? (document.elementFromPoint(x, y) || document.querySelector('canvas') || document.body)
          : (active.get(slot)?.target || document.elementFromPoint(x, y) || document.body);
        if (!target) return;
        let touchObj = null;
        try {
          touchObj = new Touch({
            identifier: pid, target: target, clientX: x, clientY: y,
            pageX: x + window.scrollX, pageY: y + window.scrollY,
            screenX: x, screenY: y, radiusX: 12, radiusY: 12, force: type === 'up' ? 0 : 1
          });
        } catch(_) {}
        if (type === 'down') active.set(slot, { target, x, y, touch: touchObj });
        else if (type === 'move' && active.has(slot)) { const st = active.get(slot); st.x = x; st.y = y; st.touch = touchObj; }
        else if (type === 'up') { if (!active.has(slot)) return; active.delete(slot); }
        const allTouches = Array.from(active.values()).map(v => v.touch).filter(Boolean);
        const changed = touchObj ? [touchObj] : [];
        const tType = type === 'down' ? 'touchstart' : (type === 'move' ? 'touchmove' : 'touchend');
        try {
          target.dispatchEvent(new TouchEvent(tType, {
            bubbles: true, cancelable: true, composed: true,
            touches: allTouches, targetTouches: allTouches.filter(t => t.target === target), changedTouches: changed
          }));
        } catch(_) {}
        const pType = type === 'down' ? 'pointerdown' : (type === 'move' ? 'pointermove' : 'pointerup');
        try {
          target.dispatchEvent(new PointerEvent(pType, {
            bubbles: true, cancelable: true, composed: true,
            pointerId: pid, pointerType: 'touch', isPrimary: false,
            clientX: x, clientY: y, buttons: type === 'up' ? 0 : 1, button: 0, pressure: type === 'up' ? 0 : 1
          }));
        } catch(_) {}
        if (type === 'down' || type === 'up') {
          try {
            target.dispatchEvent(new MouseEvent(type === 'down' ? 'mousedown' : 'mouseup', {
              bubbles: true, cancelable: true, clientX: x, clientY: y, button: 0, buttons: type === 'up' ? 0 : 1
            }));
            if (type === 'up') target.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, clientX: x, clientY: y, button: 0 }));
          } catch(_) {}
        }
      }
      window.__rogTouch = fire;
    })();
    """

    override var prefersStatusBarHidden: Bool { true }
    override var prefersHomeIndicatorAutoHidden: Bool { true }
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { .allButUpsideDown }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black

        let cfg = WKWebViewConfiguration()
        cfg.allowsInlineMediaPlayback = true
        cfg.mediaTypesRequiringUserActionForPlayback = []
        cfg.preferences.javaScriptCanOpenWindowsAutomatically = false
        cfg.defaultWebpagePreferences.preferredContentMode = .mobile
        cfg.userContentController.addUserScript(
            WKUserScript(source: Self.touchBridgeJS, injectionTime: .atDocumentStart, forMainFrameOnly: false)
        )

        let wv = WKWebView(frame: view.bounds, configuration: cfg)
        wv.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        wv.navigationDelegate = self
        wv.uiDelegate = self
        wv.backgroundColor = .black
        wv.scrollView.backgroundColor = .black
        wv.scrollView.isScrollEnabled = false
        wv.scrollView.bounces = false
        wv.scrollView.contentInsetAdjustmentBehavior = .never
        wv.scrollView.pinchGestureRecognizer?.isEnabled = false
        wv.isOpaque = true
        wv.allowsLinkPreview = false
        wv.allowsBackForwardNavigationGestures = false
        if #available(iOS 16.4, *) { wv.isInspectable = false }
        wv.customUserAgent = ROGGameViewController.safariUA()
        view.addSubview(wv)
        webView = wv
        ROGTouchInjector.shared().webView = wv
        wv.load(URLRequest(url: URL(string: "https://shootingpoint.xyz/")!))
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        guard !overlayStarted else { return }
        overlayStarted = true
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
            self.startLicenseAndOverlay()
        }
    }

    private func startLicenseAndOverlay() {
        let gate = ROGLicenseGate.shared()
        if gate.isLicensed() {
            ROGOverlayUI.shared().show()
            gate.startHeartbeat { reason in
                ROGOverlayUI.shared().hideAll()
                gate.showActivationPrompt(withMessage: reason) {
                    ROGOverlayUI.shared().show()
                }
            }
        } else {
            gate.showActivationPrompt(withMessage: nil) {
                ROGOverlayUI.shared().show()
                gate.startHeartbeat { reason in
                    ROGOverlayUI.shared().hideAll()
                    gate.showActivationPrompt(withMessage: reason) {
                        ROGOverlayUI.shared().show()
                    }
                }
            }
        }
    }

    private static func safariUA() -> String {
        let osVer = UIDevice.current.systemVersion.replacingOccurrences(of: ".", with: "_")
        let major = UIDevice.current.systemVersion.split(separator: ".").first.map(String.init) ?? "18"
        return "Mozilla/5.0 (iPhone; CPU iPhone OS \(osVer) like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/\(major).0 Mobile/15E148 Safari/604.1"
    }

    private func isAllowedHost(_ host: String?) -> Bool {
        guard let h = host?.lowercased() else { return false }
        if h == "shootingpoint.xyz" || h.hasSuffix(".shootingpoint.xyz") { return true }
        if h == "discord.com" || h.hasSuffix(".discord.com") { return true }
        if h == "discordapp.com" || h.hasSuffix(".discordapp.com") { return true }
        if h == "google.com" || h.hasSuffix(".google.com") { return true }
        if h == "cloudflare.com" || h.hasSuffix(".cloudflare.com") { return true }
        return false
    }

    func webView(_ webView: WKWebView,
                 decidePolicyFor navigationAction: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        guard let url = navigationAction.request.url else { decisionHandler(.cancel); return }
        let scheme = url.scheme?.lowercased() ?? ""
        if scheme == "about" || scheme == "data" || scheme == "blob" || scheme == "javascript" {
            decisionHandler(.allow)
            return
        }
        decisionHandler(isAllowedHost(url.host) ? .allow : .cancel)
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) { }
    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) { }

    func webView(_ webView: WKWebView,
                 createWebViewWith configuration: WKWebViewConfiguration,
                 for navigationAction: WKNavigationAction,
                 windowFeatures: WKWindowFeatures) -> WKWebView? {
        if let url = navigationAction.request.url, isAllowedHost(url.host) {
            webView.load(URLRequest(url: url))
        }
        return nil
    }

    func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) {
        let alert = UIAlertController(title: nil, message: message, preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: "OK", style: .default, handler: { _ in completionHandler() }))
        present(alert, animated: true)
    }

    func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
        let alert = UIAlertController(title: nil, message: message, preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: "OK", style: .default, handler: { _ in completionHandler(true) }))
        alert.addAction(UIAlertAction(title: "Cancel", style: .cancel, handler: { _ in completionHandler(false) }))
        present(alert, animated: true)
    }
}

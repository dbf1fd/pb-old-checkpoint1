import UIKit
import WebKit

/// Pure Safari-clean WKWebView host for shootingpoint.xyz.
/// ZERO JavaScript injection into the game page (no WKUserScript, no evaluateJavaScript on game DOM).
/// All touches are delivered natively via IOHIDEvent (isTrusted === true) and FPS unlock is 100% Native WebKit/CADisplayLink.
final class ROGGameViewController: UIViewController, WKNavigationDelegate, WKUIDelegate {
    private var webView: WKWebView!
    private var overlayStarted = false
    private var serverSwitcherButton: UIButton?
    private static let kUaBuildKey = "rog_ios_ua_build"
    private static let uaBuilds = ["15E148", "15E149", "16A366", "17B84", "18A373", "18B92", "18C66"]

    private static func rotateBrowserUA() {
        let ud = UserDefaults.standard
        let prev = ud.string(forKey: kUaBuildKey) ?? ""
        let pool = uaBuilds.filter { $0 != prev }
        ud.set(pool.randomElement() ?? "18A373", forKey: kUaBuildKey)
    }

    override var prefersStatusBarHidden: Bool { true }
    override var prefersHomeIndicatorAutoHidden: Bool { true }
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { .allButUpsideDown }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(handleDeepCleanBrowser),
            name: Notification.Name("ROGDeepCleanBrowserNotification"),
            object: nil
        )
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(handleApplyFpsConfig),
            name: Notification.Name("ROGApplyFpsConfigNotification"),
            object: nil
        )
        mountFreshWebView()
    }

    deinit {
        ROGFpsUnlocker.shared.stop()
        NotificationCenter.default.removeObserver(self)
    }

    private func applyStoredFpsConfig() {
        let cfg = ROGMacroStore.fpsConfig()
        let unlock = (cfg["unlock"] as? NSNumber)?.boolValue ?? false
        ROGFpsUnlocker.shared.apply(webView: webView, unlockFps: unlock)
    }

    @objc private func handleApplyFpsConfig() {
        applyStoredFpsConfig()
    }

    private func mountFreshWebView() {
        let cfg = WKWebViewConfiguration()
        cfg.processPool = WKProcessPool()
        cfg.allowsInlineMediaPlayback = true
        cfg.mediaTypesRequiringUserActionForPlayback = []
        cfg.preferences.javaScriptCanOpenWindowsAutomatically = false
        cfg.defaultWebpagePreferences.preferredContentMode = .mobile

        let fpsCfg = ROGMacroStore.fpsConfig()
        let fpsUnlock = (fpsCfg["unlock"] as? NSNumber)?.boolValue ?? false
        ROGFpsUnlocker.shared.configure(cfg, unlockFps: fpsUnlock)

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

        if let old = webView {
            old.stopLoading()
            old.navigationDelegate = nil
            old.uiDelegate = nil
            old.removeFromSuperview()
        }
        view.insertSubview(wv, at: 0)
        webView = wv
        ROGTouchInjector.shared().webView = wv
        applyStoredFpsConfig()
        loadActiveGameUrl()
    }

    private func loadActiveGameUrl() {
        let raw = ROGLicenseGate.shared().activeGameUrl
        let target = URL(string: raw) ?? URL(string: "https://shootingpoint.xyz/")!
        webView?.load(URLRequest(url: target, cachePolicy: .reloadIgnoringLocalAndRemoteCacheData, timeoutInterval: 30))
    }

    private func refreshServerSwitcher() {
        serverSwitcherButton?.removeFromSuperview()
        serverSwitcherButton = nil
        let games = ROGLicenseGate.shared().availableGames
        guard games.count > 1 else { return }

        let activeKey = ROGLicenseGate.shared().activeGameKey
        let activeLabel = games.first(where: { ($0["key"] as? String) == activeKey })?["label"] as? String ?? activeKey

        let btn = UIButton(type: .system)
        btn.setTitle("🌐 " + activeLabel + " ▾", for: .normal)
        btn.setTitleColor(.white, for: .normal)
        btn.titleLabel?.font = UIFont.boldSystemFont(ofSize: 11)
        btn.backgroundColor = UIColor(red: 0.08, green: 0.06, blue: 0.14, alpha: 0.82)
        btn.layer.cornerRadius = 13
        btn.layer.borderWidth = 1
        btn.layer.borderColor = UIColor(red: 0.66, green: 0.33, blue: 0.97, alpha: 0.85).cgColor
        btn.contentEdgeInsets = UIEdgeInsets(top: 5, left: 10, bottom: 5, right: 10)
        btn.addTarget(self, action: #selector(handleSwitchServerTapped), for: .touchUpInside)
        btn.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(btn)
        NSLayoutConstraint.activate([
            btn.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor, constant: 6),
            btn.trailingAnchor.constraint(equalTo: view.safeAreaLayoutGuide.trailingAnchor, constant: -10),
            btn.heightAnchor.constraint(equalToConstant: 26)
        ])
        serverSwitcherButton = btn
    }

    @objc private func handleSwitchServerTapped() {
        let games = ROGLicenseGate.shared().availableGames
        guard games.count > 1 else { return }
        let ac = UIAlertController(title: "เลือกเกม / เซิร์ฟเวอร์", message: nil, preferredStyle: .actionSheet)
        let activeKey = ROGLicenseGate.shared().activeGameKey
        for g in games {
            let key = (g["key"] as? String) ?? ""
            let label = (g["label"] as? String) ?? key
            let url = (g["url"] as? String) ?? ""
            guard !key.isEmpty, !url.isEmpty else { continue }
            let title = (key == activeKey) ? "✓ " + label : label
            ac.addAction(UIAlertAction(title: title, style: .default) { [weak self] _ in
                ROGLicenseGate.shared().selectGame(withKey: key, url: url)
                self?.refreshServerSwitcher()
                self?.loadActiveGameUrl()
            })
        }
        ac.addAction(UIAlertAction(title: "ยกเลิก", style: .cancel))
        if let pop = ac.popoverPresentationController, let btn = serverSwitcherButton {
            pop.sourceView = btn
            pop.sourceRect = btn.bounds
        }
        present(ac, animated: true)
    }

    @objc private func handleDeepCleanBrowser() {
        // Pure native wipe (no JS injection): stop page first, wipe all WebKit storage/cookies/cache, rotate UA, mount fresh WKProcessPool.
        webView?.stopLoading()
        webView?.load(URLRequest(url: URL(string: "about:blank")!))

        if let cookies = HTTPCookieStorage.shared.cookies {
            for c in cookies { HTTPCookieStorage.shared.deleteCookie(c) }
        }
        URLCache.shared.removeAllCachedResponses()
        Self.rotateBrowserUA()

        let allTypes = WKWebsiteDataStore.allWebsiteDataTypes()
        WKWebsiteDataStore.default().removeData(ofTypes: allTypes, modifiedSince: .distantPast) { [weak self] in
            DispatchQueue.main.async {
                guard let self = self else { return }
                self.mountFreshWebView()
                let ac = UIAlertController(
                    title: "ล้าง Browser สะอาดแล้ว",
                    message: "ลบแคช คุกกี้ LocalStorage IndexedDB และรีเซ็ตโปรไฟล์เบราว์เซอร์เรียบร้อย กำลังโหลดเกมใหม่",
                    preferredStyle: .alert
                )
                ac.addAction(UIAlertAction(title: "ตกลง", style: .default))
                self.present(ac, animated: true)
            }
        }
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
        gate.showActivationPrompt(withMessage: nil) {
            self.loadActiveGameUrl()
            self.refreshServerSwitcher()
            ROGOverlayUI.shared().show()
            gate.startHeartbeat { reason in
                ROGOverlayUI.shared().hideAll()
                gate.showActivationPrompt(withMessage: reason) {
                    self.loadActiveGameUrl()
                    self.refreshServerSwitcher()
                    ROGOverlayUI.shared().show()
                }
            }
        }
    }

    private static func safariUA() -> String {
        let osVer = UIDevice.current.systemVersion.replacingOccurrences(of: ".", with: "_")
        let major = UIDevice.current.systemVersion.split(separator: ".").first.map(String.init) ?? "18"
        let build = UserDefaults.standard.string(forKey: kUaBuildKey) ?? "15E148"
        return "Mozilla/5.0 (iPhone; CPU iPhone OS \(osVer) like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/\(major).0 Mobile/\(build) Safari/604.1"
    }

    private func isAllowedHost(_ host: String?) -> Bool {
        guard let h = host?.lowercased() else { return false }
        if let activeHost = URL(string: ROGLicenseGate.shared().activeGameUrl)?.host?.lowercased() {
            if h == activeHost || h.hasSuffix("." + activeHost) { return true }
        }
        for g in ROGLicenseGate.shared().availableGames {
            if let u = g["url"] as? String, let gh = URL(string: u)?.host?.lowercased() {
                if h == gh || h.hasSuffix("." + gh) { return true }
            }
        }
        if h == "shootingpoint.xyz" || h.hasSuffix(".shootingpoint.xyz") { return true }
        if h == "pbmobile.ch" || h.hasSuffix(".pbmobile.ch") { return true }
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

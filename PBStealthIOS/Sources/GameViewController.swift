import UIKit
import WebKit
import CryptoKit
import Darwin
import AudioToolbox

final class PaddedLabel: UILabel {
    var insets = UIEdgeInsets(top: 7, left: 16, bottom: 7, right: 16)

    override func drawText(in rect: CGRect) {
        super.drawText(in: rect.inset(by: insets))
    }

    override var intrinsicContentSize: CGSize {
        let s = super.intrinsicContentSize
        return CGSize(width: s.width + insets.left + insets.right, height: s.height + insets.top + insets.bottom)
    }
}

/* WKWebView port of the Android app: the game loads in WKWebView; a document-start
   WKUserScript (bridge shim + decrypted webview.bin = webview_bridge.js + page.js)
   runs in the page main world before game scripts. Frames come up through
   webkit.messageHandlers.pb, cfg goes back through evaluateJavaScript into the
   window.PB_BRIDGE.onmessage shim. No game-file edits. */
final class GameViewController: UIViewController, WKScriptMessageHandler, WKNavigationDelegate, WKUIDelegate, UITextFieldDelegate, UIGestureRecognizerDelegate {
    private static let bridgeShim = """
    (function(){
      if (window.PB_BRIDGE) return;
      window.PB_BRIDGE = {
        postMessage: function(s){ try { window.webkit.messageHandlers.pb.postMessage(String(s)); } catch(e){} },
        onmessage: null
      };
    })();
    """

    private var guardBlocked = false
    private var geckoMode = false
    private var guardRefreshing = false
    private var guardGateView: UIView?
    private var guardGateTitle: UILabel?
    private var guardGateBody: UILabel?
    private var guardGateDetail: UILabel?
    private var guardGateExitBtn: UIButton?
    private var guardGateMode = ""
    private var guardGateEpoch = 0
    private var prefetchedGuardFile = ""
    private var prefetchedGuardSha = ""
    private var prefetchedGuardSrc = ""
    private var guardBadge: PaddedLabel?
    var webView: WKWebView?
    private var overlay: EspOverlayView?
    private var panel: PanelView?
    private var scrim: UIControl?
    private var replyReady = false
    private var securityTimer: Timer?
    private var policyTimer: Timer?
    private var heartbeatTimer: Timer?
    private var heartbeatBusy = false
    private var discordAuthOverlay: UIView?
    private var discordAuthWebView: WKWebView?
    private var discordAuthCloseBtn: UIButton?
    private var sessionKey = ""

    private var keyField: UITextField?
    private var statusLabel: UILabel?
    private var goButton: UIButton?

    private var capturing = false
    private var physKeyHeld = false
    private var gameFireHeld = false
    private var floatSwapHeld = false
    private var floatScopeHeld = false
    private var floatNoRecoilHeld = false
    private var floatTrigHeld = false
    private var floatTrigToggled = false
    private var scopeActiveSent = false
    private var btnSwap: FloatingControlView?
    private var btnScope: FloatingControlView?
    private var btnNoRecoil: FloatingControlView?
    private var btnTrig: FloatingControlView?
    private var editBar: UIView?
    private var editSel = "fire"
    private var editSizeSlider: UISlider?
    private var editAlphaSlider: UISlider?
    private var editSizeLbl: UILabel?
    private var editAlphaLbl: UILabel?
    private var editChips: [UIButton] = []
    private var editBarOffset = CGPoint.zero
    private var gearOffset = CGPoint.zero
    private var allowPortrait = true
    var pointerLockWanted = false
    var iosBridgeMode = ""
    var iosBridgeReady = false

    override var prefersStatusBarHidden: Bool { true }
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { allowPortrait ? .allButUpsideDown : .portrait }
    override var prefersHomeIndicatorAutoHidden: Bool { true }
    override var canBecomeFirstResponder: Bool { true }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        GuardPolicy.loadCache()
        if !Integrity.ok() { showBlocked(); return }
        gate()
        securityTimer = Timer.scheduledTimer(withTimeInterval: 15.0, repeats: true) { [weak self] _ in
            guard let self = self, !self.guardBlocked, self.webView != nil else { return }
            if !Integrity.ok() { self.blockGame() }
        }
        policyTimer = Timer.scheduledTimer(withTimeInterval: 5 * 60, repeats: true) { [weak self] _ in
            self?.pollPolicy()
        }
        heartbeatTimer = Timer.scheduledTimer(withTimeInterval: 60.0, repeats: true) { [weak self] _ in
            self?.pollHeartbeat()
        }
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        becomeFirstResponder()
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        layoutForOrientation()
    }

    private func layoutForOrientation() {
        guard let root = panel?.superview else { return }
        let b = root.bounds
        guard b.width > 1, b.height > 1 else { return }
        applyPanelStyle()
        for btn in [btnSwap, btnScope, btnNoRecoil, btnTrig] {
            guard let v = btn else { continue }
            let r = v.bounds.width / 2 + 4
            let x = max(r, min(b.width - r, v.center.x))
            let y = max(r, min(b.height - r, v.center.y))
            if v.center != CGPoint(x: x, y: y) { v.center = CGPoint(x: x, y: y) }
        }
    }

    func gestureRecognizer(_ gestureRecognizer: UIGestureRecognizer,
                           shouldRecognizeSimultaneouslyWith otherGestureRecognizer: UIGestureRecognizer) -> Bool {
        true
    }

    deinit {
        securityTimer?.invalidate()
        policyTimer?.invalidate()
        heartbeatTimer?.invalidate()
        FpsUnlocker.shared.stop()
    }

    private func blockGame() {
        FpsUnlocker.shared.stop()
        AssetVault.clear()
        webView?.stopLoading()
        webView?.loadHTMLString("", baseURL: nil)
        overlay?.update("")
        showBlocked()
    }

    private func showBlocked() {
        guardBlocked = true
        view.subviews.forEach { $0.removeFromSuperview() }
        let tv = UILabel()
        tv.text = "YORUR5R5 Mobile\n\nIntegrity check failed."
        tv.numberOfLines = 0
        tv.textAlignment = .center
        tv.textColor = .white
        tv.font = .systemFont(ofSize: 20)
        tv.backgroundColor = rgb(24, 28, 38)
        tv.frame = view.bounds
        tv.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(tv)
    }

    // MARK: - License key screen

    private func gate() { showKeyScreen() }

    private func applyOrientation(_ mask: UIInterfaceOrientationMask) {
        if #available(iOS 16.0, *) {
            setNeedsUpdateOfSupportedInterfaceOrientations()
            if mask == .portrait || mask == .landscape, let scene = view.window?.windowScene {
                scene.requestGeometryUpdate(.iOS(interfaceOrientations: mask))
            } else {
                UIViewController.attemptRotationToDeviceOrientation()
            }
        } else {
            if mask == .portrait || mask == .landscape {
                let raw = mask == .portrait ? UIInterfaceOrientation.portrait.rawValue : UIInterfaceOrientation.landscapeRight.rawValue
                UIDevice.current.setValue(raw, forKey: "orientation")
            }
            UIViewController.attemptRotationToDeviceOrientation()
        }
    }

    private func showKeyScreen() {
        FpsUnlocker.shared.stop()
        allowPortrait = true
        applyOrientation(.portrait)
        view.subviews.forEach { $0.removeFromSuperview() }
        let bg = UIView()
        bg.backgroundColor = rgb(14, 17, 26)
        bg.frame = view.bounds
        bg.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(bg)

        // Apple/macOS frosted glass login window
        let card = UIView()
        card.backgroundColor = UIColor(red: 28.0 / 255.0, green: 28.0 / 255.0, blue: 34.0 / 255.0, alpha: 0.86)
        card.layer.cornerRadius = 20
        card.layer.borderWidth = 0.8
        card.layer.borderColor = UIColor(white: 1.0, alpha: 0.14).cgColor
        card.layer.masksToBounds = true
        card.translatesAutoresizingMaskIntoConstraints = false
        bg.addSubview(card)
        NSLayoutConstraint.activate([
            card.centerXAnchor.constraint(equalTo: bg.centerXAnchor),
            card.centerYAnchor.constraint(equalTo: bg.centerYAnchor),
            card.widthAnchor.constraint(lessThanOrEqualToConstant: 370),
            card.leadingAnchor.constraint(greaterThanOrEqualTo: bg.leadingAnchor, constant: 20),
            card.trailingAnchor.constraint(lessThanOrEqualTo: bg.trailingAnchor, constant: -20),
        ])

        // macOS traffic-light titlebar
        let macBar = UIView()
        macBar.backgroundColor = UIColor(white: 1.0, alpha: 0.04)
        macBar.translatesAutoresizingMaskIntoConstraints = false
        card.addSubview(macBar)
        let dots = UIStackView()
        dots.axis = .horizontal
        dots.spacing = 7
        dots.translatesAutoresizingMaskIntoConstraints = false
        for col in [rgb(255, 95, 86), rgb(255, 189, 46), rgb(39, 201, 63)] {
            let d = UIView()
            d.backgroundColor = col
            d.layer.cornerRadius = 5.5
            d.widthAnchor.constraint(equalToConstant: 11).isActive = true
            d.heightAnchor.constraint(equalToConstant: 11).isActive = true
            dots.addArrangedSubview(d)
        }
        macBar.addSubview(dots)
        let barLbl = UILabel()
        barLbl.text = "YORUR5R5 · Login"
        barLbl.font = .systemFont(ofSize: 11, weight: .semibold)
        barLbl.textColor = rgb(152, 152, 159)
        barLbl.translatesAutoresizingMaskIntoConstraints = false
        macBar.addSubview(barLbl)

        let stack = UIStackView()
        stack.axis = .vertical
        stack.spacing = 10
        stack.translatesAutoresizingMaskIntoConstraints = false
        card.addSubview(stack)
        NSLayoutConstraint.activate([
            macBar.topAnchor.constraint(equalTo: card.topAnchor),
            macBar.leadingAnchor.constraint(equalTo: card.leadingAnchor),
            macBar.trailingAnchor.constraint(equalTo: card.trailingAnchor),
            macBar.heightAnchor.constraint(equalToConstant: 36),
            dots.leadingAnchor.constraint(equalTo: macBar.leadingAnchor, constant: 14),
            dots.centerYAnchor.constraint(equalTo: macBar.centerYAnchor),
            barLbl.trailingAnchor.constraint(equalTo: macBar.trailingAnchor, constant: -14),
            barLbl.centerYAnchor.constraint(equalTo: macBar.centerYAnchor),

            stack.topAnchor.constraint(equalTo: macBar.bottomAnchor, constant: 20),
            stack.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 22),
            stack.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -22),
            stack.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -20),
        ])

        let logoWrap = UIView()
        logoWrap.translatesAutoresizingMaskIntoConstraints = false
        let logoView: UIView
        if let path = Bundle.main.path(forResource: "brand_logo", ofType: "png"),
           let img = UIImage(contentsOfFile: path) {
            let iv = UIImageView(image: img)
            iv.contentMode = .scaleAspectFill
            iv.layer.cornerRadius = 18
            iv.layer.masksToBounds = true
            iv.layer.borderWidth = 1.5
            iv.layer.borderColor = UIColor(white: 1.0, alpha: 0.22).cgColor
            logoView = iv
        } else {
            let logo = UILabel()
            logo.text = "PB"
            logo.font = .systemFont(ofSize: 28, weight: .heavy)
            logo.textColor = .white
            logo.textAlignment = .center
            logo.backgroundColor = rgb(10, 132, 255)
            logo.layer.cornerRadius = 18
            logo.layer.masksToBounds = true
            logoView = logo
        }
        logoView.translatesAutoresizingMaskIntoConstraints = false
        logoWrap.addSubview(logoView)
        NSLayoutConstraint.activate([
            logoView.centerXAnchor.constraint(equalTo: logoWrap.centerXAnchor),
            logoView.topAnchor.constraint(equalTo: logoWrap.topAnchor),
            logoView.bottomAnchor.constraint(equalTo: logoWrap.bottomAnchor),
            logoView.widthAnchor.constraint(equalToConstant: 76),
            logoView.heightAnchor.constraint(equalToConstant: 76),
        ])
        let logoRow = logoWrap

        let ver = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.8.0"
        let brand = UILabel()
        brand.text = "YORUR5R5 IOS-v\(ver)"
        brand.font = .systemFont(ofSize: 20, weight: .heavy)
        brand.textColor = rgb(245, 245, 247)
        brand.textAlignment = .center

        let verLabel = PaddedLabel()
        verLabel.insets = UIEdgeInsets(top: 3, left: 10, bottom: 3, right: 10)
        verLabel.text = "shootingpoint(PBMTH)"
        verLabel.font = .systemFont(ofSize: 11, weight: .bold)
        verLabel.textColor = rgb(48, 209, 88)
        verLabel.backgroundColor = rgb(48, 209, 88).withAlphaComponent(0.16)
        verLabel.layer.cornerRadius = 10
        verLabel.layer.masksToBounds = true
        verLabel.textAlignment = .center

        let status = UILabel()
        status.text = "ใส่คีย์เพื่อยืนยันสิทธิ์ใช้งาน"
        status.font = .systemFont(ofSize: 13)
        status.textColor = rgb(152, 152, 159)
        status.textAlignment = .center
        status.numberOfLines = 0

        let key = UITextField()
        key.placeholder = "XXXX-XXXX-XXXX"
        key.textColor = .white
        key.textAlignment = .center
        key.font = .monospacedSystemFont(ofSize: 15, weight: .bold)
        key.backgroundColor = UIColor(white: 1.0, alpha: 0.08)
        key.layer.cornerRadius = 10
        key.layer.borderWidth = 0.6
        key.layer.borderColor = UIColor(white: 1.0, alpha: 0.14).cgColor
        key.autocapitalizationType = .allCharacters
        key.autocorrectionType = .no
        key.returnKeyType = .go
        key.delegate = self
        key.enablesReturnKeyAutomatically = false
        let bar = UIToolbar(frame: CGRect(x: 0, y: 0, width: 0, height: 44))
        bar.items = [
            UIBarButtonItem(barButtonSystemItem: .flexibleSpace, target: nil, action: nil),
            UIBarButtonItem(title: "ซ่อนคีย์บอร์ด", style: .done, target: self, action: #selector(dismissKeyboard)),
        ]
        bar.sizeToFit()
        key.inputAccessoryView = bar
        key.heightAnchor.constraint(equalToConstant: 44).isActive = true

        let go = UIButton(type: .system)
        go.setTitle("ยืนยันและเข้าสู่เกม", for: .normal)
        go.setTitleColor(.white, for: .normal)
        go.titleLabel?.font = .systemFont(ofSize: 15, weight: .bold)
        go.backgroundColor = rgb(10, 132, 255)
        go.layer.cornerRadius = 10
        go.heightAnchor.constraint(equalToConstant: 44).isActive = true
        go.addAction(UIAction { [weak self] _ in self?.confirmKey() }, for: .touchUpInside)

        let clear = UIButton(type: .system)
        clear.setTitle("ล้างแคช / ข้อมูลเว็บ (UNBAN BROWSER)", for: .normal)
        clear.setTitleColor(rgb(220, 224, 232), for: .normal)
        clear.titleLabel?.font = .systemFont(ofSize: 12.5, weight: .semibold)
        clear.backgroundColor = UIColor(white: 1.0, alpha: 0.07)
        clear.layer.cornerRadius = 10
        clear.layer.borderWidth = 0.5
        clear.layer.borderColor = UIColor(white: 1.0, alpha: 0.12).cgColor
        clear.heightAnchor.constraint(equalToConstant: 38).isActive = true
        clear.addAction(UIAction { [weak self] _ in self?.confirmWipe() }, for: .touchUpInside)

        let discord = UIButton(type: .system)
        discord.setTitle("Discord · เข้าร่วมกลุ่ม", for: .normal)
        discord.setTitleColor(rgb(174, 184, 255), for: .normal)
        discord.titleLabel?.font = .systemFont(ofSize: 12, weight: .bold)
        discord.backgroundColor = rgb(88, 101, 242).withAlphaComponent(0.18)
        discord.layer.cornerRadius = 14
        discord.layer.borderWidth = 0.8
        discord.layer.borderColor = rgb(88, 101, 242).withAlphaComponent(0.45).cgColor
        discord.heightAnchor.constraint(equalToConstant: 32).isActive = true
        discord.addAction(UIAction { _ in
            if let u = URL(string: "https://discord.gg/3cHB393Gj4") { UIApplication.shared.open(u) }
        }, for: .touchUpInside)

        let annBox = PaddedLabel()
        annBox.insets = UIEdgeInsets(top: 8, left: 10, bottom: 8, right: 10)
        annBox.font = .systemFont(ofSize: 12, weight: .medium)
        annBox.textColor = rgb(235, 240, 255)
        annBox.backgroundColor = rgb(59, 130, 246).withAlphaComponent(0.16)
        annBox.layer.cornerRadius = 10
        annBox.layer.borderWidth = 0.8
        annBox.layer.borderColor = rgb(59, 130, 246).withAlphaComponent(0.45).cgColor
        annBox.layer.masksToBounds = true
        annBox.numberOfLines = 0
        annBox.textAlignment = .left
        annBox.isHidden = true

        [logoRow, brand, verLabel, annBox, status, key, go, clear, discord].forEach { stack.addArrangedSubview($0) }
        keyField = key
        statusLabel = status
        goButton = go
        fetchPlatformAnnouncement(into: annBox)

        let tap = UITapGestureRecognizer(target: self, action: #selector(dismissKeyboard))
        tap.cancelsTouchesInView = false
        bg.addGestureRecognizer(tap)
    }

    @objc private func dismissKeyboard() {
        view.endEditing(true)
    }

    private func fetchPlatformAnnouncement(into box: PaddedLabel) {
        guard let url = URL(string: License.server + "/api/v1/announcement?platform=ios&t=\(Int(Date().timeIntervalSince1970))") else { return }
        var req = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 5)
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        URLSession.shared.dataTask(with: req) { [weak self, weak box] data, resp, _ in
            guard let self = self, let box = box,
                  let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
                  let data = data,
                  let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
                  (obj["enabled"] as? Bool) == true else { return }
            let title = (obj["title"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let msg = (obj["message"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let kind = (obj["type"] as? String ?? "info").lowercased()
            guard !title.isEmpty || !msg.isEmpty else { return }
            let text = title.isEmpty ? msg : (msg.isEmpty ? title : "\(title)\n\(msg)")
            DispatchQueue.main.async {
                box.text = text
                if kind == "danger" {
                    box.backgroundColor = rgb(239, 68, 68).withAlphaComponent(0.18)
                    box.layer.borderColor = rgb(239, 68, 68).withAlphaComponent(0.55).cgColor
                    box.textColor = rgb(254, 226, 226)
                } else if kind == "warn" {
                    box.backgroundColor = rgb(245, 158, 11).withAlphaComponent(0.18)
                    box.layer.borderColor = rgb(245, 158, 11).withAlphaComponent(0.55).cgColor
                    box.textColor = rgb(254, 243, 199)
                } else {
                    box.backgroundColor = rgb(59, 130, 246).withAlphaComponent(0.16)
                    box.layer.borderColor = rgb(59, 130, 246).withAlphaComponent(0.45).cgColor
                    box.textColor = rgb(235, 240, 255)
                }
                box.isHidden = false
            }
        }.resume()
    }

    func textFieldShouldReturn(_ textField: UITextField) -> Bool {
        textField.resignFirstResponder()
        confirmKey()
        return true
    }

    private func confirmKey() {
        view.endEditing(true)
        let k = keyField?.text?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if k.isEmpty {
            statusLabel?.text = "กรุณาใส่คีย์"
            return
        }
        goButton?.isEnabled = false
        statusLabel?.text = "กำลังตรวจสอบ..."
        License.activate(key: k) { [weak self] r in
            guard let self = self else { return }
            if r.ok {
                guard let raw = Data(base64Encoded: r.assetKeyB64), AssetKeyStore.store(raw) else {
                    self.goButton?.isEnabled = true
                    self.statusLabel?.text = "บันทึกคีย์ข้อมูลไม่สำเร็จ กรุณาลองใหม่"
                    return
                }
                self.sessionKey = k
                Prefs.set("expires", r.expires)
                Prefs.set("plan", r.plan)
                self.statusLabel?.text = "กำลังเตรียมระบบ..."
                AssetVault.loadFromRemote(key: k, hwid: License.hwid()) { [weak self] ok, errMsg in
                    guard let self = self else { return }
                    if !ok {
                        self.sessionKey = ""
                        self.goButton?.isEnabled = true
                        self.statusLabel?.text = errMsg.isEmpty ? "โหลดระบบจากเซิร์ฟเวอร์ไม่สำเร็จ" : errMsg
                        return
                    }
                    DispatchQueue.global().async {
                        GuardPolicy.refreshSync(timeout: 4)
                        DispatchQueue.main.async {
                            self.goButton?.isEnabled = true
                            self.enterGame()
                        }
                    }
                }
            } else {
                self.sessionKey = ""
                self.goButton?.isEnabled = true
                self.statusLabel?.text = r.message
                if r.updateRequired { self.showUpdateRequired(r) }
            }
        }
    }

    private func confirmWipe() {
        let ac = UIAlertController(
            title: "ล้างแคช / ข้อมูลทั้งหมด",
            message: "ล้างคุกกี้ ข้อมูลเว็บ (localStorage/IndexedDB) แคช และประวัติ ข้อมูลที่ล้างแล้วกู้คืนไม่ได้ และเกมจะกลับไปหน้าแรก",
            preferredStyle: .alert)
        ac.addAction(UIAlertAction(title: "ตกลง", style: .default) { [weak self] _ in
            self?.wipeAllWebData()
            self?.statusLabel?.text = "ล้างข้อมูลแล้ว"
        })
        ac.addAction(UIAlertAction(title: "ปิด", style: .cancel))
        present(ac, animated: true)
    }

    private func wipeAllWebData(_ done: (() -> Void)? = nil) {
        let store = WKWebsiteDataStore.default()
        store.removeData(ofTypes: WKWebsiteDataStore.allWebsiteDataTypes(), modifiedSince: .distantPast) {
            store.httpCookieStore.getAllCookies { cookies in
                let group = DispatchGroup()
                for c in cookies {
                    group.enter()
                    store.httpCookieStore.delete(c) { group.leave() }
                }
                group.notify(queue: .main) {
                    URLCache.shared.removeAllCachedResponses()
                    done?()
                }
            }
        }
    }

    private func confirmCleanAll() {
        let ac = UIAlertController(title: I18n.t("cleanConfirmTitle"), message: I18n.t("cleanConfirmMsg"), preferredStyle: .alert)
        ac.addAction(UIAlertAction(title: I18n.t("cleanRun"), style: .default) { [weak self] _ in
            self?.cleanAllAndReload()
        })
        ac.addAction(UIAlertAction(title: I18n.t("cleanCancel"), style: .cancel))
        present(ac, animated: true)
    }

    /* PC CLEANUP parity: wipe cookies/cache/localStorage in the WKWebView data store,
       then rebuild a fresh game WebView while keeping the license. */
    private func cleanAllAndReload() {
        panel?.isHidden = true
        scrim?.isHidden = true
        overlay?.update("")
        wipeAllWebData { [weak self] in
            guard let self = self else { return }
            if self.guardBlocked { return }
            let toast = UIAlertController(title: nil, message: I18n.t("cleanDone"), preferredStyle: .alert)
            self.present(toast, animated: true)
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) {
                toast.dismiss(animated: true) {
                    if self.sessionKey.isEmpty { self.showKeyScreen() } else { self.enterGame() }
                }
            }
        }
    }

    // MARK: - Game WebView

    private func enterGame() {
        allowPortrait = true
        applyOrientation(.allButUpsideDown)
        prefetchGuardAndBuild()
    }

    private func prefetchGuardAndBuild(_ attempt: Int = 0) {
        let snap = GuardPolicy.snapshot
        if !snap.file.isEmpty,
           snap.file.caseInsensitiveCompare(prefetchedGuardFile) == .orderedSame,
           snap.sha.caseInsensitiveCompare(prefetchedGuardSha) == .orderedSame,
           !prefetchedGuardSrc.isEmpty {
            waitForLandscapeAndBuild(0)
            return
        }
        guard !snap.file.isEmpty, let url = URL(string: "https://shootingpoint.xyz/bundle/\(snap.file)") else {
            waitForLandscapeAndBuild(0)
            return
        }
        var req = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalAndRemoteCacheData, timeoutInterval: 6)
        req.setValue(safariUA(), forHTTPHeaderField: "User-Agent")
        req.setValue("*/*", forHTTPHeaderField: "Accept")
        req.setValue("no-cache", forHTTPHeaderField: "Cache-Control")
        URLSession.shared.dataTask(with: req) { [weak self] data, resp, _ in
            guard let self = self else { return }
            if let data = data, let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
               let src = String(data: data, encoding: .utf8) {
                let sha = GuardPolicy.sha256Hex(data)
                DispatchQueue.main.async {
                    if sha.caseInsensitiveCompare(snap.sha) == .orderedSame {
                        self.prefetchedGuardFile = snap.file
                        self.prefetchedGuardSha = sha
                        self.prefetchedGuardSrc = src
                        NSLog("PBS_GUARD prefetched ok: %@ (%ld bytes)", snap.file, data.count)
                    } else {
                        self.prefetchedGuardFile = ""
                        self.prefetchedGuardSha = ""
                        self.prefetchedGuardSrc = ""
                        NSLog("PBS_GUARD prefetch sha mismatch: %@", snap.file)
                    }
                    self.waitForLandscapeAndBuild(0)
                }
                return
            }
            if attempt < 2 {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { [weak self] in
                    self?.prefetchGuardAndBuild(attempt + 1)
                }
            } else {
                NSLog("PBS_GUARD prefetch failed: %@", snap.file)
                DispatchQueue.main.async { [weak self] in
                    self?.waitForLandscapeAndBuild(0)
                }
            }
        }.resume()
    }

    private func waitForLandscapeAndBuild(_ attempt: Int) {
        if (view.bounds.width > 1 && view.bounds.height > 1) || attempt >= 12 {
            buildGame()
        } else {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) { [weak self] in
                self?.waitForLandscapeAndBuild(attempt + 1)
            }
        }
    }

    private func buildGame() {
        allowPortrait = true
        guardBlocked = false
        replyReady = false
        view.subviews.forEach { $0.removeFromSuperview() }

        var injectScripts: [String] = []
        var injectAllFrames: [String] = []
        // Old-iOS WebKit polyfills FIRST (before guard preload / bridge runtime): the game
        // bundle uses DecompressionStream (iOS 16.4+), structuredClone (15.4+), .at()/Object.hasOwn
        // (15.4+) and without them boot/room decode throws and the page stays black on old devices.
        // Inject into all frames too: the online match now runs in /bundle/match/index.html iframe.
        if let polyPath = Bundle.main.path(forResource: "ios-polyfills", ofType: "js"),
           let poly = try? String(contentsOfFile: polyPath, encoding: .utf8), !poly.isEmpty {
            injectAllFrames.append("(function(){try{var h=String(location.hostname||'').toLowerCase();if(!(h==='shootingpoint.xyz'||h.endsWith('.shootingpoint.xyz')))return;}catch(e){return;}\n" + poly + "\n})();")
        }
        guard let gjs = AssetVault.cachedRuntime, gjs.contains("__pbGeckoBridge") else {
            showBlocked()
            return
        }
        geckoMode = true
        let snap = GuardPolicy.snapshot
        var guardPreload = ""
        if !prefetchedGuardSrc.isEmpty,
           prefetchedGuardFile.caseInsensitiveCompare(snap.file) == .orderedSame,
           prefetchedGuardSha.caseInsensitiveCompare(snap.sha) == .orderedSame {
            guardPreload = "(function(){try{var h=String(location.hostname||'').toLowerCase();if(!(h==='shootingpoint.xyz'||h.endsWith('.shootingpoint.xyz')))return;window.__pbGuardPreload={file:\(jsQuote(prefetchedGuardFile)),sha:\(jsQuote(prefetchedGuardSha)),src:\(jsQuote(prefetchedGuardSrc))};}catch(e){}})();"
        }
        var frameGuard = ""
        if let fgPath = Bundle.main.path(forResource: "frame-guard", ofType: "js"),
           let fg = try? String(contentsOfFile: fgPath, encoding: .utf8), !fg.isEmpty {
            frameGuard = fg
        }
        if !guardPreload.isEmpty || !frameGuard.isEmpty {
            // One script so the preload is always set before frame-guard reads it.
            injectAllFrames.append([guardPreload, frameGuard].filter { !$0.isEmpty }.joined(separator: "\n"))
        }
        let fpsEnabledInit = Prefs.bool("unlockFps", true)
        injectScripts.append("window.__pbUnlockFps = \(fpsEnabledInit ? "true" : "false"); window.__pbBoostFps = \(fpsEnabledInit ? "true" : "false");")
        injectScripts.append(gjs)

        let root = UIView()
        root.backgroundColor = .black
        root.frame = view.bounds
        root.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(root)
        let threeTap = UITapGestureRecognizer(target: self, action: #selector(onThreeFingerTap(_:)))
        threeTap.numberOfTouchesRequired = 3
        threeTap.numberOfTapsRequired = 1
        threeTap.cancelsTouchesInView = false
        threeTap.delaysTouchesBegan = false
        threeTap.delaysTouchesEnded = false
        threeTap.delegate = self
        root.addGestureRecognizer(threeTap)

        let cfg = WKWebViewConfiguration()
        let ucc = cfg.userContentController
        ucc.add(self, name: "pb")
        for js in injectAllFrames {
            ucc.addUserScript(WKUserScript(source: js,
                                           injectionTime: .atDocumentStart, forMainFrameOnly: false))
        }
        for js in injectScripts {
            ucc.addUserScript(WKUserScript(source: js,
                                           injectionTime: .atDocumentStart, forMainFrameOnly: true))
        }
        cfg.allowsInlineMediaPlayback = true
        cfg.mediaTypesRequiringUserActionForPlayback = []
        cfg.preferences.javaScriptCanOpenWindowsAutomatically = false
        // Same content mode on every device (iPad was getting the desktop profile).
        cfg.defaultWebpagePreferences.preferredContentMode = .mobile
        FpsUnlocker.shared.configure(cfg, enabled: Prefs.bool("unlockFps", true))

        let wv = WKWebView(frame: root.bounds, configuration: cfg)
        wv.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        wv.navigationDelegate = self
        wv.uiDelegate = self
        wv.backgroundColor = .black
        wv.scrollView.backgroundColor = .black
        wv.scrollView.isScrollEnabled = false
        wv.scrollView.bounces = false
        wv.scrollView.contentInsetAdjustmentBehavior = .never
        wv.scrollView.pinchGestureRecognizer?.isEnabled = false
        // Opaque backing: the game canvas never needs alpha blending against the black root view.
        wv.isOpaque = true
        // Long-press link preview adds haptic/preview latency to hold-to-fire touches.
        wv.allowsLinkPreview = false
        // Edge swipe gestures steal touches that start near the screen edge (float buttons live there).
        wv.allowsBackForwardNavigationGestures = false
        if #available(iOS 16.4, *) { wv.isInspectable = false }
        // Cloudflare Turnstile rejects the bare WKWebView UA (no Version/Safari token)
        wv.customUserAgent = safariUA()
        webView = wv
        refreshFpsUnlock()
        root.addSubview(wv)

        let ov = EspOverlayView(frame: root.bounds)
        ov.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        overlay = ov
        root.addSubview(ov)

        // guard status badge (top-left) — same as Android
        let gb = PaddedLabel()
        gb.text = "Shield: กำลังตรวจสอบ..."
        gb.font = .systemFont(ofSize: 11)
        gb.textColor = rgb(170, 210, 230)
        gb.backgroundColor = UIColor(red: 10.0 / 255.0, green: 14.0 / 255.0, blue: 20.0 / 255.0, alpha: 0.67)
        gb.layer.cornerRadius = 8
        gb.layer.masksToBounds = true
        gb.translatesAutoresizingMaskIntoConstraints = false
        root.addSubview(gb)
        NSLayoutConstraint.activate([
            gb.topAnchor.constraint(equalTo: root.safeAreaLayoutGuide.topAnchor, constant: 8),
            gb.leadingAnchor.constraint(equalTo: root.safeAreaLayoutGuide.leadingAnchor, constant: 10),
        ])
        gb.isHidden = !Prefs.bool("showGuard", true)
        guardBadge = gb

        buildPanel(root: root)
        buildGuardGate(root: root)
        showGuardChecking()

        let injCount = injectScripts.reduce(0) { $0 + $1.count }
        NSLog("PBS inject ok (%@, %ld chars)", geckoMode ? "gecko" : "legacy", injCount)
        wv.load(URLRequest(url: URL(string: "https://shootingpoint.xyz/")!))
    }

    private func buildGuardGate(root: UIView) {
        let gate = UIView(frame: root.bounds)
        gate.backgroundColor = rgb(14, 17, 26)
        gate.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        gate.isUserInteractionEnabled = true
        gate.isHidden = true
        root.addSubview(gate)

        let card = UIView()
        card.backgroundColor = UIColor(red: 28.0 / 255.0, green: 28.0 / 255.0, blue: 32.0 / 255.0, alpha: 0.94)
        card.layer.cornerRadius = 16
        card.layer.borderWidth = 0.8
        card.layer.borderColor = UIColor(white: 1.0, alpha: 0.14).cgColor
        card.translatesAutoresizingMaskIntoConstraints = false
        gate.addSubview(card)

        let title = UILabel()
        title.font = .systemFont(ofSize: 18, weight: .bold)
        title.textColor = rgb(64, 156, 255)
        title.textAlignment = .center
        title.numberOfLines = 0

        let body = UILabel()
        body.font = .systemFont(ofSize: 14)
        body.textColor = rgb(217, 228, 242)
        body.textAlignment = .center
        body.numberOfLines = 0

        let detail = UILabel()
        detail.font = .systemFont(ofSize: 11.5)
        detail.textColor = rgb(152, 152, 159)
        detail.textAlignment = .center
        detail.numberOfLines = 0
        detail.isHidden = true

        let exitBtn = UIButton(type: .system)
        exitBtn.setTitle("ออกจากแอป", for: .normal)
        exitBtn.setTitleColor(.white, for: .normal)
        exitBtn.titleLabel?.font = .systemFont(ofSize: 15, weight: .bold)
        exitBtn.backgroundColor = rgb(255, 69, 58)
        exitBtn.layer.cornerRadius = 10
        exitBtn.heightAnchor.constraint(equalToConstant: 42).isActive = true
        exitBtn.isHidden = true
        exitBtn.addAction(UIAction { _ in exit(0) }, for: .touchUpInside)

        let stack = UIStackView(arrangedSubviews: [title, body, detail, exitBtn])
        stack.axis = .vertical
        stack.spacing = 12
        stack.translatesAutoresizingMaskIntoConstraints = false
        card.addSubview(stack)

        NSLayoutConstraint.activate([
            card.centerXAnchor.constraint(equalTo: gate.centerXAnchor),
            card.centerYAnchor.constraint(equalTo: gate.centerYAnchor),
            card.widthAnchor.constraint(lessThanOrEqualToConstant: 420),
            card.widthAnchor.constraint(greaterThanOrEqualToConstant: 280),
            card.leadingAnchor.constraint(greaterThanOrEqualTo: gate.leadingAnchor, constant: 20),
            card.trailingAnchor.constraint(lessThanOrEqualTo: gate.trailingAnchor, constant: -20),
            stack.topAnchor.constraint(equalTo: card.topAnchor, constant: 24),
            stack.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 24),
            stack.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -24),
            stack.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -24),
        ])

        guardGateView = gate
        guardGateTitle = title
        guardGateBody = body
        guardGateDetail = detail
        guardGateExitBtn = exitBtn
    }

    private func showGuardChecking() {
        guardGateMode = "checking"
        guardGateEpoch += 1
        let epoch = guardGateEpoch
        let en = Prefs.string("lang", "th") == "en"
        guardGateTitle?.text = en ? "Preparing system..." : "กำลังเตรียมระบบ..."
        guardGateTitle?.textColor = rgb(64, 156, 255)
        guardGateBody?.text = en ? "Please wait — verifying security before play." : "กรุณารอสักครู่ กำลังตรวจสอบความปลอดภัยก่อนเข้าเล่น"
        guardGateDetail?.text = ""
        guardGateDetail?.isHidden = true
        guardGateExitBtn?.isHidden = true
        guardGateView?.isHidden = false
        if let g = guardGateView { g.superview?.bringSubviewToFront(g) }
        DispatchQueue.main.asyncAfter(deadline: .now() + 30.0) { [weak self] in
            guard let self = self else { return }
            if epoch == self.guardGateEpoch && self.guardGateMode == "checking" && !self.guardBlocked {
                self.blockGuardHard("guard_timeout", "")
            }
        }
    }

    private func hideGuardGate() {
        guardGateMode = "allowed"
        guardGateEpoch += 1
        guardGateView?.isHidden = true
    }

    private func safariUA() -> String {
        let osVer = UIDevice.current.systemVersion.replacingOccurrences(of: ".", with: "_")
        let major = UIDevice.current.systemVersion.split(separator: ".").first.map(String.init) ?? "18"
        return "Mozilla/5.0 (iPhone; CPU iPhone OS \(osVer) like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/\(major).0 Mobile/15E148 Safari/604.1"
    }

    private func isAllowedHost(_ h: String) -> Bool {
        if h == "shootingpoint.xyz" || h.hasSuffix(".shootingpoint.xyz") { return true }
        if h == "discord.com" || h.hasSuffix(".discord.com") { return true }
        if h == "discordapp.com" || h.hasSuffix(".discordapp.com") { return true }
        return false
    }

    // MARK: - Panel / gear / scrim

    private func buildPanel(root: UIView) {
        let sc = UIControl()
        sc.backgroundColor = .clear
        sc.translatesAutoresizingMaskIntoConstraints = false
        sc.isHidden = true
        sc.addAction(UIAction { [weak self] _ in self?.togglePanel() }, for: .touchUpInside)
        root.addSubview(sc)
        NSLayoutConstraint.activate([
            sc.topAnchor.constraint(equalTo: root.topAnchor),
            sc.leadingAnchor.constraint(equalTo: root.leadingAnchor),
            sc.trailingAnchor.constraint(equalTo: root.trailingAnchor),
            sc.bottomAnchor.constraint(equalTo: root.bottomAnchor),
        ])
        scrim = sc

        let pw = min(500, max(320, root.bounds.width - 28))
        let ph = min(360, max(260, root.bounds.height - 40))
        let p = PanelView(frame: CGRect(x: (root.bounds.width - pw) / 2, y: (root.bounds.height - ph) / 2, width: pw, height: ph))
        p.isHidden = true
        p.host = self
        p.onCfg = { [weak self] in self?.sendCfg() }
        p.onGuardToggle = { [weak self] in self?.refreshGuardBadge() }
        p.onCleanAll = { [weak self] in self?.confirmCleanAll() }
        p.onBindTap = { [weak self] in self?.beginBindCapture() }
        p.onClose = { [weak self] in self?.togglePanel() }
        p.onFloatUpdate = { [weak self] in self?.refreshFloatButtons() }
        p.onStartEditButtons = { [weak self] in self?.enterButtonEditMode() }
        p.onPanelStyleChanged = { [weak self] in self?.applyPanelStyle() }
        p.onExitGame = { exit(0) }
        p.activeKeyText = sessionKey
        p.pickColor = { [weak self] key, label, def, sw in self?.pickColor(key: key, label: label, def: def, swatch: sw) }
        buildFloatButtons(root: root, below: sc)
        buildEditBar(root: root)
        root.addSubview(p)
        panel = p
        applyPanelStyle()
        p.render()

        // Clean rounded frosted MENU pill (clipped inside container so no rectangular border artifact)
        let gearWrap = UIView()
        gearWrap.backgroundColor = UIColor(red: 36.0 / 255.0, green: 36.0 / 255.0, blue: 40.0 / 255.0, alpha: 0.92)
        gearWrap.layer.cornerRadius = 18
        gearWrap.layer.borderWidth = 0.8
        gearWrap.layer.borderColor = UIColor(white: 1.0, alpha: 0.18).cgColor
        gearWrap.clipsToBounds = true
        gearWrap.isUserInteractionEnabled = true
        gearWrap.translatesAutoresizingMaskIntoConstraints = false
        root.addSubview(gearWrap)

        let gearRow = UIStackView()
        gearRow.axis = .horizontal
        gearRow.alignment = .center
        gearRow.spacing = 7
        gearRow.isUserInteractionEnabled = false
        gearRow.translatesAutoresizingMaskIntoConstraints = false
        gearWrap.addSubview(gearRow)

        let gLogo = UIImageView()
        gLogo.contentMode = .scaleAspectFill
        gLogo.layer.cornerRadius = 11
        gLogo.clipsToBounds = true
        gLogo.widthAnchor.constraint(equalToConstant: 22).isActive = true
        gLogo.heightAnchor.constraint(equalToConstant: 22).isActive = true
        if let path = Bundle.main.path(forResource: "brand_logo", ofType: "png"), let img = UIImage(contentsOfFile: path) {
            gLogo.image = img
        } else {
            gLogo.backgroundColor = rgb(10, 132, 255)
        }
        let gLbl = UILabel()
        gLbl.text = "เมนู"
        gLbl.font = .systemFont(ofSize: 13, weight: .bold)
        gLbl.textColor = rgb(245, 245, 247)
        let gDot = UIView()
        gDot.backgroundColor = rgb(10, 132, 255)
        gDot.layer.cornerRadius = 4
        gDot.widthAnchor.constraint(equalToConstant: 8).isActive = true
        gDot.heightAnchor.constraint(equalToConstant: 8).isActive = true
        gearRow.addArrangedSubview(gLogo)
        gearRow.addArrangedSubview(gLbl)
        gearRow.addArrangedSubview(gDot)

        NSLayoutConstraint.activate([
            gearWrap.topAnchor.constraint(equalTo: root.safeAreaLayoutGuide.topAnchor, constant: 8),
            gearWrap.trailingAnchor.constraint(equalTo: root.safeAreaLayoutGuide.trailingAnchor, constant: -12),
            gearRow.topAnchor.constraint(equalTo: gearWrap.topAnchor, constant: 7),
            gearRow.bottomAnchor.constraint(equalTo: gearWrap.bottomAnchor, constant: -7),
            gearRow.leadingAnchor.constraint(equalTo: gearWrap.leadingAnchor, constant: 9),
            gearRow.trailingAnchor.constraint(equalTo: gearWrap.trailingAnchor, constant: -13),
        ])
        gearWrap.addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(onGearTap)))
        gearWrap.addGestureRecognizer(UIPanGestureRecognizer(target: self, action: #selector(onGearPan(_:))))
    }

    private func applyPanelStyle() {
        guard let p = panel, let sv = p.superview else { return }
        let presets: [(CGFloat, CGFloat)] = [(420, 310), (500, 360), (580, 410)]
        let idx = max(0, min(2, Prefs.int("panelSize", 1)))
        let pw = min(presets[idx].0, max(310, sv.bounds.width - 24))
        let ph = min(presets[idx].1, max(250, sv.bounds.height - 32))
        let c = p.center
        p.bounds = CGRect(x: 0, y: 0, width: pw, height: ph)
        p.center = CGPoint(x: max(pw / 2 + 4, min(sv.bounds.width - pw / 2 - 4, c.x)),
                           y: max(ph / 2 + 4, min(sv.bounds.height - ph / 2 - 4, c.y)))
        p.alpha = CGFloat(max(50, min(100, Prefs.int("panelOpacity", 100)))) / 100.0
    }

    private func buildEditBar(root: UIView) {
        let bar = UIView()
        bar.backgroundColor = UIColor(red: 28.0 / 255.0, green: 28.0 / 255.0, blue: 32.0 / 255.0, alpha: 0.92)
        bar.layer.cornerRadius = 12
        bar.layer.borderWidth = 1
        bar.layer.borderColor = rgb(10, 132, 255).cgColor
        bar.isHidden = true
        bar.isUserInteractionEnabled = true
        bar.translatesAutoresizingMaskIntoConstraints = false
        root.addSubview(bar)
        NSLayoutConstraint.activate([
            bar.centerXAnchor.constraint(equalTo: root.centerXAnchor),
            bar.bottomAnchor.constraint(equalTo: root.safeAreaLayoutGuide.bottomAnchor, constant: -8),
            bar.widthAnchor.constraint(equalToConstant: min(275, max(230, root.bounds.width - 32))),
        ])
        bar.addGestureRecognizer(UIPanGestureRecognizer(target: self, action: #selector(onEditBarPan(_:))))

        let st = UIStackView()
        st.axis = .vertical
        st.spacing = 4
        st.translatesAutoresizingMaskIntoConstraints = false
        bar.addSubview(st)
        NSLayoutConstraint.activate([
            st.topAnchor.constraint(equalTo: bar.topAnchor, constant: 6),
            st.leadingAnchor.constraint(equalTo: bar.leadingAnchor, constant: 8),
            st.trailingAnchor.constraint(equalTo: bar.trailingAnchor, constant: -8),
            st.bottomAnchor.constraint(equalTo: bar.bottomAnchor, constant: -6),
        ])

        let topRow = UIStackView()
        topRow.axis = .horizontal
        topRow.spacing = 4
        editChips = []
        for (key, lbl) in [("fire", "FIRE"), ("scope", "Q-SCOPE"), ("norecoil", "NORECOIL"), ("trig", "TRIG")] {
            let b = UIButton(type: .system)
            b.setTitle(lbl, for: .normal)
            b.titleLabel?.font = .systemFont(ofSize: 10.5, weight: .bold)
            b.layer.cornerRadius = 6
            b.contentEdgeInsets = UIEdgeInsets(top: 3, left: 7, bottom: 3, right: 7)
            b.addAction(UIAction { [weak self] _ in
                self?.editSel = key
                self?.syncEditBar()
            }, for: .touchUpInside)
            editChips.append(b)
            topRow.addArrangedSubview(b)
        }
        let spacer = UIView()
        topRow.addArrangedSubview(spacer)
        let done = UIButton(type: .system)
        done.setTitle("เสร็จสิ้น ✓", for: .normal)
        done.setTitleColor(.black, for: .normal)
        done.titleLabel?.font = .systemFont(ofSize: 10.5, weight: .bold)
        done.backgroundColor = rgb(48, 209, 88)
        done.layer.cornerRadius = 6
        done.contentEdgeInsets = UIEdgeInsets(top: 3, left: 8, bottom: 3, right: 8)
        done.addAction(UIAction { [weak self] _ in self?.exitButtonEditMode() }, for: .touchUpInside)
        topRow.addArrangedSubview(done)
        st.addArrangedSubview(topRow)

        let sLbl = UILabel()
        sLbl.font = .monospacedDigitSystemFont(ofSize: 10, weight: .bold)
        sLbl.textColor = rgb(10, 132, 255)
        let sSl = UISlider()
        sSl.minimumValue = 40; sSl.maximumValue = 100
        sSl.minimumTrackTintColor = rgb(10, 132, 255)
        sSl.transform = CGAffineTransform(scaleX: 0.9, y: 0.85)
        sSl.addAction(UIAction { [weak self] _ in
            guard let self = self else { return }
            let v = Int(sSl.value.rounded())
            Prefs.set("float_\(self.editSel)_size", v)
            sLbl.text = "ขนาด \(v)pt"
            self.refreshFloatButtons()
        }, for: .valueChanged)
        let r1 = UIStackView(arrangedSubviews: [sLbl, sSl])
        r1.axis = .horizontal; r1.spacing = 6
        st.addArrangedSubview(r1)

        let aLbl = UILabel()
        aLbl.font = .monospacedDigitSystemFont(ofSize: 10, weight: .bold)
        aLbl.textColor = rgb(10, 132, 255)
        let aSl = UISlider()
        aSl.minimumValue = 20; aSl.maximumValue = 100
        aSl.minimumTrackTintColor = rgb(10, 132, 255)
        aSl.transform = CGAffineTransform(scaleX: 0.9, y: 0.85)
        aSl.addAction(UIAction { [weak self] _ in
            guard let self = self else { return }
            let v = Int(aSl.value.rounded())
            Prefs.set("float_\(self.editSel)_alpha", v)
            aLbl.text = "ความใส \(v)%"
            self.refreshFloatButtons()
        }, for: .valueChanged)
        let r2 = UIStackView(arrangedSubviews: [aLbl, aSl])
        r2.axis = .horizontal; r2.spacing = 6
        st.addArrangedSubview(r2)

        editSizeSlider = sSl; editAlphaSlider = aSl
        editSizeLbl = sLbl; editAlphaLbl = aLbl
        editBar = bar
    }

    @objc private func onEditBarPan(_ g: UIPanGestureRecognizer) {
        guard let bar = g.view else { return }
        let t = g.translation(in: bar.superview)
        switch g.state {
        case .changed:
            bar.transform = CGAffineTransform(translationX: editBarOffset.x + t.x, y: editBarOffset.y + t.y)
        case .ended, .cancelled, .failed:
            editBarOffset.x += t.x
            editBarOffset.y += t.y
        default:
            break
        }
    }

    private func enterButtonEditMode() {
        Prefs.set("editFloatBtns", true)
        panel?.isHidden = true
        scrim?.isHidden = true
        editBar?.isHidden = false
        syncEditBar()
        refreshFloatButtons()
    }

    private func exitButtonEditMode() {
        Prefs.set("editFloatBtns", false)
        editBar?.isHidden = true
        panel?.isHidden = false
        scrim?.isHidden = false
        refreshFloatButtons()
    }

    private func syncEditBar() {
        let keys = ["fire", "scope", "norecoil", "trig"]
        for (i, b) in editChips.enumerated() {
            let on = keys[i] == editSel
            b.backgroundColor = on ? rgb(10, 132, 255) : UIColor(white: 1.0, alpha: 0.1)
            b.setTitleColor(on ? .white : rgb(180, 180, 188), for: .normal)
        }
        let sz = Prefs.int("float_\(editSel)_size", 62)
        let al = Prefs.int("float_\(editSel)_alpha", 92)
        editSizeSlider?.value = Float(sz)
        editAlphaSlider?.value = Float(al)
        editSizeLbl?.text = "ขนาด \(sz)pt"
        editAlphaLbl?.text = "ความใส \(al)%"
    }

    private func buildFloatButtons(root: UIView, below: UIView) {
        let size: CGFloat = 62
        let w = root.bounds.width, h = root.bounds.height

        func makeBtn(_ label: String, color: UIColor, defX: CGFloat, defY: CGFloat, keyPrefix: String,
                     onStart: @escaping () -> Void, onEnd: @escaping () -> Void,
                     onCancel: @escaping () -> Void) -> FloatingControlView {
            let sx = Prefs.int("\(keyPrefix)X", Int(defX))
            let sy = Prefs.int("\(keyPrefix)Y", Int(defY))
            let x = max(4, min(max(4, w - size - 4), CGFloat(sx)))
            let y = max(4, min(max(4, h - size - 4), CGFloat(sy)))
            let b = FloatingControlView(frame: CGRect(x: x, y: y, width: size, height: size))
            b.labelText = label
            b.accentColor = color
            b.onHoldStart = onStart
            b.onHoldEnd = onEnd
            b.onHoldCancel = onCancel
            b.onForwardTouch = { [weak self] pt, phase in self?.forwardFabTouch(pt, phase) }
            b.onMoved = { pt in
                Prefs.set("\(keyPrefix)X", Int(pt.x.rounded()))
                Prefs.set("\(keyPrefix)Y", Int(pt.y.rounded()))
            }
            root.insertSubview(b, belowSubview: below)
            return b
        }

        btnSwap = makeBtn("FIRE", color: rgb(255, 159, 43), defX: max(20, w - 96), defY: max(80, h * 0.56), keyPrefix: "floatFire",
                          onStart: { [weak self] in self?.onFabDown("fire") },
                          onEnd: { [weak self] in self?.onFabUp("fire") },
                          onCancel: { [weak self] in self?.onFabCancel("fire") })
        btnScope = makeBtn("Q-SCOPE", color: rgb(57, 200, 232), defX: max(20, w - 96), defY: max(80, h * 0.40), keyPrefix: "floatScope",
                           onStart: { [weak self] in self?.onFabDown("scope") },
                           onEnd: { [weak self] in self?.onFabUp("scope") },
                           onCancel: { [weak self] in self?.onFabCancel("scope") })
        btnNoRecoil = makeBtn("NORECOIL", color: rgb(179, 136, 255), defX: max(20, w - 96), defY: max(80, h * 0.24), keyPrefix: "floatNoRecoil",
                              onStart: { [weak self] in self?.onFabDown("noRecoil") },
                              onEnd: { [weak self] in self?.onFabUp("noRecoil") },
                              onCancel: { [weak self] in self?.onFabCancel("noRecoil") })
        btnTrig = makeBtn("TRIG", color: rgb(255, 93, 108), defX: max(20, w - 96), defY: max(150, h * 0.72), keyPrefix: "floatTrig",
                          onStart: { [weak self] in
                              guard let self = self else { return }
                              if Prefs.bool("triggerToggle", false) {
                                  self.floatTrigToggled.toggle()
                                  self.btnTrig?.alpha = self.floatTrigToggled ? 1.0 : 0.75
                                  self.btnTrig?.layer.borderWidth = self.floatTrigToggled ? 3.0 : 1.5
                                  self.btnTrig?.layer.borderColor = (self.floatTrigToggled ? rgb(48, 209, 88) : UIColor.white.withAlphaComponent(0.35)).cgColor
                              } else {
                                  self.floatTrigHeld = true
                              }
                              self.sendGeckoCtrlOnly()
                          },
                          onEnd: { [weak self] in
                              guard let self = self else { return }
                              if !Prefs.bool("triggerToggle", false) {
                                  self.floatTrigHeld = false
                                  self.sendGeckoCtrlOnly()
                              }
                          },
                          onCancel: { [weak self] in
                              guard let self = self else { return }
                              if !Prefs.bool("triggerToggle", false) {
                                  self.onFabCancel("trig")
                              }
                          })
        refreshFloatButtons()
    }

    // Hold-only: press starts the assist, release/cancel ends it. No tap one-shot state.
    private func onFabDown(_ key: String) {
        if key == "fire" { floatSwapHeld = true }
        else if key == "scope" { floatScopeHeld = true }
        else if key == "noRecoil" { floatNoRecoilHeld = true }
        sendGeckoCtrlOnly()
        if key == "fire" || key == "scope" { sendGeckoAimOnly() }
    }

    private func onFabUp(_ key: String) {
        if key == "fire" { floatSwapHeld = false }
        else if key == "scope" { floatScopeHeld = false }
        else if key == "noRecoil" { floatNoRecoilHeld = false }
        sendGeckoCtrlOnly()
        if key == "fire" || key == "scope" { sendGeckoAimOnly() }
    }

    /// Hold cancelled because the drag turned into a scroll.
    private func onFabCancel(_ key: String) {
        if key == "fire" { floatSwapHeld = false }
        else if key == "scope" { floatScopeHeld = false }
        else if key == "noRecoil" { floatNoRecoilHeld = false }
        else if key == "trig" { floatTrigHeld = false }
        sendGeckoCtrlOnly()
        if key == "fire" || key == "scope" { sendGeckoAimOnly() }
    }

    private static let fabTouchId = 3883

    /// Feeds a drag that started on a floating assist button into the game page so it rotates
    /// the camera / scrolls (allowScrollWhileAssist) while the button hold stays active.
    /// WKWebView exposes no synthetic UITouch path from native, so the page receives a pointer
    /// event sequence (start/move/end/cancel -> pointerdown/move/up/cancel) pinned to the element
    /// hit at drag start (emulates pointer capture for the game's look surface), plus touch
    /// events when the Touch constructor is usable, with a scroll-offset fallback.
    private func forwardFabTouch(_ pt: CGPoint, _ phase: String) {
        guard let wv = webView else { return }
        let x = Double(max(0, min(wv.bounds.width, pt.x)))
        let y = Double(max(0, min(wv.bounds.height, pt.y)))
        let js = """
        (function(x,y,phase,id){
          try {
            var st = window.__pbFabFwd || (window.__pbFabFwd = {touchOk:(typeof Touch === 'function' && typeof TouchEvent === 'function'), lx:null, ly:null, target:null});
            var ending = (phase === 'end' || phase === 'cancel');
            var el = (phase !== 'start' && st.target && st.target.isConnected)
              ? st.target
              : (document.elementFromPoint(x,y) || document.documentElement);
            if (!el) return;
            if (phase === 'start') st.target = el;
            var pmap = {start:'pointerdown', move:'pointermove', end:'pointerup', cancel:'pointercancel'};
            var tmap = {start:'touchstart', move:'touchmove', end:'touchend', cancel:'touchcancel'};
            var ptype = pmap[phase];
            if (ptype && window.PointerEvent) {
              try {
                el.dispatchEvent(new PointerEvent(ptype, {bubbles:true, cancelable:true, composed:true,
                  pointerId:id, pointerType:'touch', isPrimary:true, clientX:x, clientY:y,
                  screenX:x, screenY:y, button:0, buttons: ending ? 0 : 1}));
              } catch (e) {}
            }
            var touchSent = false;
            if (st.touchOk) {
              try {
                var touch = new Touch({identifier:id, target:el, clientX:x, clientY:y,
                  pageX:x + (window.scrollX || 0), pageY:y + (window.scrollY || 0),
                  screenX:x, screenY:y, radiusX:10, radiusY:10, rotationAngle:0, force: ending ? 0 : 1});
                var active = ending ? [] : [touch];
                el.dispatchEvent(new TouchEvent(tmap[phase], {bubbles:true, cancelable:true, composed:true,
                  touches:active, targetTouches:active, changedTouches:[touch]}));
                touchSent = true;
              } catch (e) {
                st.touchOk = false;
              }
            }
            if (touchSent) { st.lx = null; st.ly = null; if (ending) st.target = null; return; }
            /* Fallback when Touch/TouchEvent cannot be constructed: scroll the nearest scrollable
               ancestor of the element under the finger (or the page itself) by the drag delta. */
            if (st.lx !== null && st.ly !== null && !ending) {
              var dx = x - st.lx, dy = y - st.ly;
              var target = null;
              for (var n = el; n && n.nodeType === 1; n = n.parentElement) {
                var cs = null;
                try { cs = window.getComputedStyle(n); } catch (e) {}
                if (!cs) continue;
                var oy = cs.overflowY, ox = cs.overflowX;
                var scrollY = (oy === 'auto' || oy === 'scroll') && n.scrollHeight > n.clientHeight + 1;
                var scrollX = (ox === 'auto' || ox === 'scroll') && n.scrollWidth > n.clientWidth + 1;
                if (scrollY || scrollX) { target = n; break; }
              }
              if (target) {
                target.scrollLeft -= dx;
                target.scrollTop -= dy;
              } else if (document.scrollingElement) {
                document.scrollingElement.scrollLeft -= dx;
                document.scrollingElement.scrollTop -= dy;
              }
            }
            st.lx = ending ? null : x;
            st.ly = ending ? null : y;
            if (ending) st.target = null;
          } catch (e) {}
        })(\(x),\(y),'\(phase)',\(GameViewController.fabTouchId))
        """
        wv.evaluateJavaScript(js, completionHandler: nil)
    }

    private func refreshFloatButtons() {
        let edit = Prefs.bool("editFloatBtns", false)
        btnSwap?.isHidden = !Prefs.bool("fireSwapOn", true)
        btnScope?.isHidden = !Prefs.bool("scopeOn", true)
        btnNoRecoil?.isHidden = !Prefs.bool("nrPulseOn", true)
        btnTrig?.isHidden = !Prefs.bool("triggerOn", true)
        for (btn, key) in [(btnSwap, "fire"), (btnScope, "scope"), (btnNoRecoil, "norecoil"), (btnTrig, "trig")] {
            guard let b = btn else { continue }
            let sz = CGFloat(Prefs.int("float_\(key)_size", 62))
            let al = CGFloat(Prefs.int("float_\(key)_alpha", 92)) / 100.0
            let c = b.center
            b.bounds = CGRect(x: 0, y: 0, width: sz, height: sz)
            b.center = c
            b.alpha = al
            b.editMode = edit
            b.scrollPassthrough = Prefs.bool("allowScrollWhileAssist", true)
            b.setNeedsDisplay()
        }
    }

    @objc private func onGearPan(_ g: UIPanGestureRecognizer) {
        guard let gear = g.view else { return }
        let t = g.translation(in: gear.superview)
        switch g.state {
        case .changed:
            gear.transform = CGAffineTransform(translationX: gearOffset.x + t.x, y: gearOffset.y + t.y)
        case .ended, .cancelled, .failed:
            gearOffset.x += t.x
            gearOffset.y += t.y
        default:
            break
        }
    }

    @objc private func onGearTap() { togglePanel() }

    @objc private func onThreeFingerTap(_ g: UITapGestureRecognizer) {
        guard g.state == .ended else { return }
        togglePanel()
    }

    private func togglePanel() {
        guard let p = panel, let s = scrim else { return }
        let show = p.isHidden
        if show { layoutForOrientation() }
        p.isHidden = !show
        s.isHidden = !show
    }

    private func pickColor(key: String, label: String, def: Int, swatch: UIButton) {
        let vc = ColorPickerVC(key: key, title: label, def: def) { [weak swatch] color in
            Prefs.set(key, color)
            swatch?.backgroundColor = colorFromArgb(color)
        }
        vc.modalPresentationStyle = .overFullScreen
        vc.modalTransitionStyle = .crossDissolve
        present(vc, animated: true)
    }

    // MARK: - Key hold capture (hardware keyboard, best-effort on iOS)

    private func beginBindCapture() {
        capturing = true
        panel?.setBindLabel(I18n.t("pressKey"))
        DispatchQueue.main.asyncAfter(deadline: .now() + 6) { [weak self] in
            guard let self = self, self.capturing else { return }
            self.capturing = false
            self.panel?.setBindLabel(I18n.t("tapPress"))
        }
    }

    override func pressesBegan(_ presses: Set<UIPress>, with event: UIPressesEvent?) {
        var handled = false
        for p in presses {
            guard let k = p.key else { continue }
            let code = Int(k.keyCode.rawValue)
            if capturing {
                Prefs.set("aimKeyCode", code)
                capturing = false
                panel?.setBindLabel("Key \(code)")
                sendCfg()
                handled = true
                continue
            }
            if code == Prefs.int("aimKeyCode", -1) && !physKeyHeld {
                physKeyHeld = true
                sendCfg()
                handled = true
            }
        }
        if !handled { super.pressesBegan(presses, with: event) }
    }

    override func pressesEnded(_ presses: Set<UIPress>, with event: UIPressesEvent?) {
        var handled = false
        for p in presses {
            guard let k = p.key else { continue }
            if Int(k.keyCode.rawValue) == Prefs.int("aimKeyCode", -1), physKeyHeld {
                physKeyHeld = false
                sendCfg()
                handled = true
            }
        }
        if !handled { super.pressesEnded(presses, with: event) }
    }

    // MARK: - Bridge (page.js <-> native)

    private func jsQuote(_ s: String) -> String {
        if let d = try? JSONSerialization.data(withJSONObject: [s]),
           let arr = String(data: d, encoding: .utf8), arr.count >= 2 {
            return String(arr.dropFirst().dropLast())
        }
        return "\"\""
    }

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        guard message.name == "pb" else { return }
        if !message.frameInfo.isMainFrame { return }
        let first = !replyReady
        replyReady = true
        if first { sendCfg() }
        // The iOS runtime posts plain objects, which arrive as a dictionary: no
        // JSON.stringify in the page and no re-parse here. Older runtimes still sitting in
        // Cloudflare KV post a JSON string, so that path keeps working as a fallback.
        let raw = message.body as? String ?? ""
        let o: [String: Any]
        if let d = message.body as? [String: Any] {
            o = d
        } else if let data = raw.data(using: .utf8),
                  let any = try? JSONSerialization.jsonObject(with: data),
                  let d = any as? [String: Any] {
            o = d
        } else {
            return
        }
        switch o["type"] as? String ?? "" {
        case "frame_json":
            if !guardBlocked, let d = o["data"] as? [String: Any] { overlay?.updateJson(d) }
        case "frame":
            if !guardBlocked { overlay?.update(o["data"] as? String ?? "") }
        case "ctrl":
            let gf = (o["gameFire"] as? Bool) ?? false
            if gf != gameFireHeld {
                gameFireHeld = gf
                if geckoMode && Prefs.bool("aimOn", false) && Prefs.string("aimHold", "hold") == "hold" {
                    sendGeckoAimOnly()
                }
            }
        case "diag":
            NSLog("PBS_WV page: %@", o["msg"] as? String ?? "")
        case "ready", "getcfg":
            sendCfg()
        case "status":
            let code = o["code"] as? String ?? ""
            if code == "page_ready" {
                sendCfg()
                DispatchQueue.main.async { [weak self] in
                    self?.webView?.evaluateJavaScript(
                        "window.__pbGeckoBridge && window.__pbGeckoBridge.scanGuard && window.__pbGeckoBridge.scanGuard()",
                        completionHandler: nil)
                }
            } else if code.hasPrefix("guard_") || code.hasPrefix("probe_") || code.hasPrefix("filter_") || code.hasPrefix("webrequest_") {
                NSLog("PBS_GECKO status: %@ %@", code, o["msg"] as? String ?? "")
            }
        case "guard":
            let name = o["msg"] as? String ?? ""
            if geckoMode {
                if GuardPolicy.isApproved(name) {
                    DispatchQueue.main.async { [weak self] in self?.guardBadge?.text = "Shield: กำลังตรวจสอบ..." }
                    verifyGuardContent(name, attempt: 0)
                } else {
                    blockGuardUpdate(name, "")
                }
            } else {
                blockGuardUpdate(name, "")
            }
        case "guardok":
            let name = o["msg"] as? String ?? ""
            if GuardPolicy.isApproved(name) {
                verifyGuardContent(name, attempt: 0)
            } else {
                blockGuardUpdate(name, "")
            }
        default:
            break
        }
    }

    private func geckoBone(_ raw: String) -> String {
        switch raw {
        case "0": return "head"
        case "3": return "neck"
        case "4": return "chest"
        case "2": return "pelvis"
        case "7", "10": return "hand"
        case "13", "16": return "foot"
        default: return "head"
        }
    }

    private func geckoBlock() -> String {
        let map: [String: String] = [
            "0": "head", "3": "neck", "4": "chest", "1": "chest", "2": "pelvis",
            "5": "upperarm", "8": "upperarm", "6": "forearm", "9": "forearm",
            "7": "hand", "10": "hand", "11": "thigh", "14": "thigh",
            "12": "shin", "15": "shin", "13": "foot", "16": "foot",
        ]
        var seen = Set<String>()
        var out: [String] = []
        for raw in Prefs.strings("aimExclude") {
            if let p = map[raw], seen.insert(p).inserted { out.append(p) }
        }
        return out.joined(separator: ",")
    }

    private func geckoAimMsg() -> [String: Any] {
        let aimOn = Prefs.bool("aimOn", false)
        let aimHold = Prefs.string("aimHold", "hold")
        let aimActive = aimOn && (aimHold == "always" || physKeyHeld || gameFireHeld || floatSwapHeld || floatScopeHeld)
        let aimMode = Prefs.string("aimMode", "auto")
        let degMode = Prefs.bool("aimFovDegMode", false)
        return [
            "type": "aim_config", "enabled": aimOn, "active": aimActive,
            "smooth": max(1, min(100, Prefs.int("aimSmooth", 35))),
            "fovDegMode": degMode, "fovDeg": max(1, min(180, Prefs.int("aimFovDeg", 18))),
            "fovPx": max(10, min(800, Prefs.int("aimFovPx", 140))),
            "bone": aimMode == "bone" ? geckoBone(Prefs.string("aimBone", "0")) : "auto",
            "block": geckoBlock(), "visibleOnly": Prefs.bool("aimVisibleOnly", true),
            "predictMs": max(0, min(250, Prefs.int("aimPredictMs", 30))),
            "track": max(0, min(150, Prefs.int("aimTrack", 100))), "hideLock": false,
        ]
    }

    private func geckoCtrlMsg() -> [String: Any] {
        let aimOn = Prefs.bool("aimOn", false)
        let aimHold = Prefs.string("aimHold", "hold")
        let aimFireOn = aimOn && aimHold == "hold"
        let fr = Prefs.bool("fastReloadOn", false)
        let fs = Prefs.bool("fastSwapOn", false)
        let nr = Prefs.bool("noRecoilOn", false)
        let ns = Prefs.bool("noSpreadOn", false)
        let fireEnabled = Prefs.bool("fireSwapOn", true)
        let scopeEnabled = Prefs.bool("scopeOn", true)
        let nrEnabled = Prefs.bool("nrPulseOn", true)
        let trigEnabled = Prefs.bool("triggerOn", true)
        let fireActive = fireEnabled && floatSwapHeld
        let scopeActive = scopeEnabled && floatScopeHeld
        let nrActive = nrEnabled && floatNoRecoilHeld
        let scopeOff = scopeActiveSent && !scopeActive
        scopeActiveSent = scopeActive
        return [
            "type": "ctrl_config", "enabled": true,
            "fireOn": fireActive,
            "fireOnce": false,
            "fireSwap": fireEnabled,
            "fireGun": Prefs.string("fireGun", "primary"),
            "fireGunDelayMs": max(-2000, min(2000, Prefs.int("fireGunDelayMs", 100))),
            "scopeOn": scopeActive,
            "scopeOnce": false,
            "scopeOff": scopeOff,
            "triggerOn": trigEnabled && (Prefs.bool("triggerToggle", false) ? floatTrigToggled : floatTrigHeld), "trigger": trigEnabled,
            "noRecoilOn": nrActive,
            "noRecoilOnce": false,
            "nrMs1": max(1, min(500, Prefs.int("noRecoilMs1", 1))),
            "nrMs2": max(1, min(500, Prefs.int("noRecoilMs2", 5))),
            "nrMs3": max(1, min(2000, Prefs.int("noRecoilMs3", 90))),
            "turboOn": fr || fs || nr || ns, "aimFireOn": aimFireOn,
            "turboReload": fr, "turboSwitch": fs, "noRecoil": nr, "noSpread": ns,
            "reloadPct": Prefs.int("fastReloadLevel", 40), "swapPct": Prefs.int("fastSwapLevel", 60),
            "recoilPct": Prefs.int("noRecoilLevel", 100), "spreadPct": Prefs.int("noSpreadLevel", 100),
            "block": geckoBlock(),
        ]
    }

    private func sendGeckoAimOnly() {
        if guardBlocked || !geckoMode { return }
        guard let d = try? JSONSerialization.data(withJSONObject: geckoAimMsg()),
              let js = String(data: d, encoding: .utf8) else { return }
        let call = "window.__pbGeckoBridge && window.__pbGeckoBridge.recv && window.__pbGeckoBridge.recv(\(jsQuote(js)))"
        DispatchQueue.main.async { [weak self] in
            self?.webView?.evaluateJavaScript(call, completionHandler: nil)
        }
    }

    private func sendGeckoCtrlOnly() {
        if guardBlocked || !geckoMode { return }
        guard let d = try? JSONSerialization.data(withJSONObject: geckoCtrlMsg()),
              let js = String(data: d, encoding: .utf8) else { return }
        let call = "window.__pbGeckoBridge && window.__pbGeckoBridge.recv && window.__pbGeckoBridge.recv(\(jsQuote(js)))"
        DispatchQueue.main.async { [weak self] in
            self?.webView?.evaluateJavaScript(call, completionHandler: nil)
        }
    }

    private func sendGeckoCfg() {
        var msgs: [[String: Any]] = []
        let gf = GuardPolicy.activeFile
        let gs = GuardPolicy.activeSha
        if GuardPolicy.isValidFile(gf),
           gs.range(of: "^[0-9a-f]{64}$", options: .regularExpression) != nil {
            msgs.append(["type": "guard_policy", "file": gf, "sha256": gs])
        }
        let fpsEnabled = Prefs.bool("unlockFps", true)
        msgs.append(["type": "fps_config", "unlock": fpsEnabled, "boost": fpsEnabled])
        msgs.append(["type": "poll_config", "enabled": true,
                     "esp": Prefs.bool("espOn", true), "bones": true, "maxDist": 0])
        msgs.append(geckoAimMsg())
        msgs.append(geckoCtrlMsg())
        for m in msgs {
            guard let d = try? JSONSerialization.data(withJSONObject: m),
                  let js = String(data: d, encoding: .utf8) else { continue }
            let call = "window.__pbGeckoBridge && window.__pbGeckoBridge.recv && window.__pbGeckoBridge.recv(\(jsQuote(js)))"
            DispatchQueue.main.async { [weak self] in
                self?.webView?.evaluateJavaScript(call, completionHandler: nil)
            }
        }
    }

    private func sendCfg() {
        refreshFpsUnlock()
        if guardBlocked { return }
        if geckoMode { sendGeckoCfg(); return }
        var m: [String: Any] = ["type": "cfg"]
        for k in ["espOn", "box", "skeleton", "name", "hp"] { m[k] = Prefs.bool(k, true) }
        for k in ["aimOn", "fastReloadOn", "fastSwapOn", "noRecoilOn", "noSpreadOn"] { m[k] = Prefs.bool(k, false) }
        m["fastReloadLevel"] = Prefs.int("fastReloadLevel", 40)
        m["fastSwapLevel"] = Prefs.int("fastSwapLevel", 60)
        m["noRecoilLevel"] = Prefs.int("noRecoilLevel", 100)
        m["noSpreadLevel"] = Prefs.int("noSpreadLevel", 100)
        m["aimFovPx"] = Prefs.int("aimFovPx", 240)
        m["aimSmooth"] = Prefs.int("aimSmooth", 8)
        m["aimStrength"] = 1.0
        m["aimMode"] = Prefs.string("aimMode", "auto")
        m["aimBone"] = Prefs.string("aimBone", "0")
        m["aimHold"] = Prefs.string("aimHold", "always")
        m["aimVisibleOnly"] = Prefs.bool("aimVisibleOnly", true)
        m["aimKey"] = Prefs.string("aimKey", "")
        m["aimHeld"] = physKeyHeld
        m["aimExclude"] = Prefs.strings("aimExclude").compactMap { Int($0) }.sorted()
        m["guardFile"] = GuardPolicy.activeFile
        guard let d = try? JSONSerialization.data(withJSONObject: m),
              let js = String(data: d, encoding: .utf8) else { return }
        let call = "window.PB_BRIDGE && window.PB_BRIDGE.onmessage && window.PB_BRIDGE.onmessage({data: \(jsQuote(js))})"
        DispatchQueue.main.async { [weak self] in
            self?.webView?.evaluateJavaScript(call, completionHandler: nil)
        }
    }

    // MARK: - Guard gate

    private func refreshGuardBadge() {
        let show = Prefs.bool("showGuard", true)
        guardBadge?.isHidden = !(show && !guardBlocked)
    }

    private func updateGuardStatus(_ name: String) {
        if guardBlocked { return }
        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            let en = Prefs.string("lang", "th") == "en"
            let txt = en ? "Shield: Active" : "Shield: ป้องกันพร้อมใช้งาน"
            self.guardBadge?.text = txt
            self.guardBadge?.textColor = rgb(120, 240, 150)
            self.panel?.guardStatusText = txt
            self.hideGuardGate()
            self.refreshGuardBadge()
        }
    }

    private func refreshFpsUnlock() {
        if !guardBlocked, geckoMode, let wv = webView,
           Prefs.bool("unlockFps", true) {
            FpsUnlocker.shared.apply(webView: wv, enabled: true)
        } else {
            FpsUnlocker.shared.stop()
        }
    }

    private func pollHeartbeat() {
        guard !guardBlocked, !heartbeatBusy, !sessionKey.isEmpty else { return }
        heartbeatBusy = true
        let k = sessionKey
        License.heartbeat(key: k) { [weak self] r in
            guard let self = self else { return }
            self.heartbeatBusy = false
            if !r.ok {
                if self.sessionKey == k {
                    if r.updateRequired { self.showUpdateRequired(r) }
                    else { self.handleLicenseLost(r.message) }
                }
            } else if self.sessionKey == k {
                Prefs.set("expires", r.expires)
                Prefs.set("plan", r.plan)
            }
        }
    }

    private func handleLicenseLost(_ message: String) {
        let msg = message.isEmpty ? "เซสชันหมดอายุ กรุณาใส่คีย์ใหม่" : message
        sessionKey = ""
        heartbeatBusy = false
        AssetVault.clear()
        webView?.stopLoading()
        webView = nil
        overlay = nil
        guardBlocked = false
        prefetchedGuardFile = ""
        prefetchedGuardSha = ""
        prefetchedGuardSrc = ""
        showKeyScreen()
        statusLabel?.text = msg
    }

    private func pollPolicy() {
        guard !guardBlocked, webView != nil else { return }
        DispatchQueue.global().async { [weak self] in
            let prev = GuardPolicy.snapshot
            GuardPolicy.refreshSync(timeout: 4)
            let cur = GuardPolicy.snapshot
            if prev.file.caseInsensitiveCompare(cur.file) != .orderedSame ||
                prev.sha.caseInsensitiveCompare(cur.sha) != .orderedSame {
                DispatchQueue.main.async { self?.onGuardPolicyChanged() }
            }
        }
    }

    private func onGuardPolicyChanged() {
        if guardBlocked { return }
        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            self.guardBadge?.text = "Shield: กำลังอัปเดต..."
            self.overlay?.update("")
            self.prefetchedGuardFile = ""
            self.prefetchedGuardSha = ""
            self.prefetchedGuardSrc = ""
            self.enterGame()
        }
    }

    /* WKWebView cannot intercept subresource bodies like Android shouldInterceptRequest,
       so fetch the guard ourselves and compare SHA-256 with the signed policy. The loaded
       guard filename is checked by page.js (guardok/guard messages). */
    private func verifyGuardContent(_ name: String, attempt: Int = 0) {
        guard !name.isEmpty, GuardPolicy.isApproved(name) else { return }
        guard let url = URL(string: "https://shootingpoint.xyz/bundle/\(name)") else { return }
        var req = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalAndRemoteCacheData, timeoutInterval: 8)
        req.setValue(safariUA(), forHTTPHeaderField: "User-Agent")
        req.setValue("*/*", forHTTPHeaderField: "Accept")
        req.setValue("no-cache", forHTTPHeaderField: "Cache-Control")
        URLSession.shared.dataTask(with: req) { [weak self] data, resp, _ in
            guard let self = self else { return }
            guard let data = data, let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
                if attempt < 3 {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 1.0) { [weak self] in
                        self?.verifyGuardContent(name, attempt: attempt + 1)
                    }
                } else {
                    NSLog("PBS_GUARD guard fetch failed: %@", name)
                }
                return
            }
            let sha = GuardPolicy.sha256Hex(data)
            DispatchQueue.main.async {
                guard !self.guardBlocked, GuardPolicy.isApproved(name) else { return }
                if sha.caseInsensitiveCompare(GuardPolicy.activeSha) != .orderedSame {
                    NSLog("PBS_GUARD guard sha mismatch: %@ %@", name, sha)
                    self.blockGuardUpdate(name + " sha=" + String(sha.prefix(12)), sha)
                } else if self.geckoMode {
                    self.updateGuardStatus(name)
                    let call = "window.__pbGeckoBridge && window.__pbGeckoBridge.guardOk && window.__pbGeckoBridge.guardOk(\(self.jsQuote(name)), \(self.jsQuote(sha)))"
                    self.webView?.evaluateJavaScript(call, completionHandler: nil)
                }
            }
        }.resume()
    }

    private func blockGuardUpdate(_ actual: String, _ guardSha: String) {
        if guardBlocked || guardRefreshing { return }
        let candidate = actual.split(separator: " ").first.map(String.init) ?? actual
        if GuardPolicy.isValidFile(candidate) {
            /* PC-like hot-pin: on mismatch refresh the signed guard policy once;
               if it approves this guard, reload with the new pin instead of
               locking the customer out. */
            guardRefreshing = true
            DispatchQueue.global().async { [weak self] in
                let ok = GuardPolicy.refreshSync(timeout: 4)
                DispatchQueue.main.async {
                    guard let self = self else { return }
                    self.guardRefreshing = false
                    if ok && GuardPolicy.isApproved(candidate) {
                        self.guardBlocked = false
                        self.guardBadge?.text = "Shield: กำลังอัปเดต..."
                        self.overlay?.update("")
                        self.prefetchedGuardFile = ""
                        self.prefetchedGuardSha = ""
                        self.prefetchedGuardSrc = ""
                        self.enterGame()
                    } else {
                        self.blockGuardHard(actual, guardSha)
                    }
                }
            }
            return
        }
        blockGuardHard(actual, guardSha)
    }

    private func blockGuardHard(_ actual: String, _ guardSha: String) {
        if guardBlocked { return }
        guardBlocked = true
        FpsUnlocker.shared.stop()
        NSLog("PBS_GUARD guard changed: %@", actual)
        let gf = actual.split(separator: " ").first.map(String.init)?.components(separatedBy: "/").last ?? actual
        let gs = guardSha.isEmpty ? (actual.contains("sha=") ? String(actual.components(separatedBy: "sha=").last!.prefix(64)) : "") : guardSha
        let sk = sessionKey
        let ver = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
        DispatchQueue.global().async {
            License.reportGuard(key: sk, guardFile: gf, guardSha: gs, appVersion: ver)
        }
        DispatchQueue.main.async { [weak self] in
            guard let self = self else { return }
            AssetVault.clear()
            self.guardGateMode = "blocked"
            self.guardGateEpoch += 1
            self.webView?.stopLoading()
            self.webView?.loadHTMLString("", baseURL: nil)
            self.webView?.isHidden = true
            self.overlay?.update("")
            self.overlay?.isHidden = true
            self.guardBadge?.isHidden = true
            self.showGuardBlockedDialog(actual)
        }
    }

    private func showUpdateRequired(_ r: License.Result) {
        if view.subviews.contains(where: { $0.tag == 918273 }) { return }
        heartbeatBusy = false
        sessionKey = ""
        guardBlocked = true
        FpsUnlocker.shared.stop()
        AssetVault.clear()
        webView?.stopLoading()
        webView?.loadHTMLString("", baseURL: nil)
        webView?.isHidden = true
        overlay?.update("")
        overlay?.isHidden = true
        guardBadge?.isHidden = true

        let en = Prefs.string("lang", "th") == "en"
        let titleText = en ? "Update required" : "ต้องอัปเดตเวอร์ชันใหม่"
        let defBody = en
            ? "This app version can no longer be used. Please update to the latest version before playing."
            : "แอปเวอร์ชันนี้ไม่สามารถเล่นได้แล้ว กรุณาอัปเดตเป็นเวอร์ชันล่าสุดก่อนเข้าเล่น"
        let bodyText = r.message.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? defBody : r.message
        let latest = r.latestVersion.trimmingCharacters(in: .whitespacesAndNewlines)
        let detail = latest.isEmpty ? "" : (en ? "Latest version: v\(latest)" : "เวอร์ชันล่าสุด: v\(latest)")

        let scrim = UIView(frame: view.bounds)
        scrim.backgroundColor = .black
        scrim.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        scrim.tag = 918273
        view.addSubview(scrim)

        let card = UIView()
        card.backgroundColor = rgb(16, 18, 24)
        card.layer.cornerRadius = 12
        card.translatesAutoresizingMaskIntoConstraints = false
        scrim.addSubview(card)

        let bar = UIView()
        bar.backgroundColor = rgb(64, 156, 255)
        bar.translatesAutoresizingMaskIntoConstraints = false
        card.addSubview(bar)

        let t1 = UILabel()
        t1.text = titleText
        t1.font = .systemFont(ofSize: 20, weight: .semibold)
        t1.textColor = .white
        t1.textAlignment = .center
        t1.numberOfLines = 0

        let t2 = UILabel()
        t2.text = bodyText
        t2.font = .systemFont(ofSize: 14)
        t2.textColor = rgb(184, 192, 208)
        t2.textAlignment = .center
        t2.numberOfLines = 0

        let t3 = UILabel()
        t3.text = detail
        t3.font = .monospacedSystemFont(ofSize: 12, weight: .regular)
        t3.textColor = rgb(138, 147, 166)
        t3.textAlignment = .center
        t3.numberOfLines = 0
        t3.isHidden = detail.isEmpty

        let stack = UIStackView(arrangedSubviews: [t1, t2, t3])
        stack.axis = .vertical
        stack.spacing = 10
        stack.alignment = .fill
        stack.translatesAutoresizingMaskIntoConstraints = false
        card.addSubview(stack)

        let btn = UIButton(type: .system)
        btn.setTitle(en ? "Close" : "ปิด", for: .normal)
        btn.setTitleColor(.white, for: .normal)
        btn.titleLabel?.font = .systemFont(ofSize: 15, weight: .semibold)
        btn.backgroundColor = rgb(35, 41, 54)
        btn.layer.cornerRadius = 8
        btn.translatesAutoresizingMaskIntoConstraints = false
        btn.addAction(UIAction { _ in exit(0) }, for: .touchUpInside)
        card.addSubview(btn)

        let updUrl = r.downloadUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        if !updUrl.isEmpty, let u = URL(string: updUrl), u.scheme == "https" || u.scheme == "http" {
            let up = UIButton(type: .system)
            up.setTitle(en ? "Update now" : "อัปเดตเลย", for: .normal)
            up.setTitleColor(.white, for: .normal)
            up.titleLabel?.font = .systemFont(ofSize: 15, weight: .semibold)
            up.backgroundColor = rgb(64, 156, 255)
            up.layer.cornerRadius = 8
            up.translatesAutoresizingMaskIntoConstraints = false
            up.addAction(UIAction { _ in UIApplication.shared.open(u) }, for: .touchUpInside)
            card.addSubview(up)
            NSLayoutConstraint.activate([
                up.topAnchor.constraint(equalTo: stack.bottomAnchor, constant: 18),
                up.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 24),
                up.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -24),
                up.heightAnchor.constraint(equalToConstant: 42),
                btn.topAnchor.constraint(equalTo: up.bottomAnchor, constant: 10),
            ])
        } else {
            btn.topAnchor.constraint(equalTo: stack.bottomAnchor, constant: 18).isActive = true
        }

        NSLayoutConstraint.activate([
            card.centerXAnchor.constraint(equalTo: scrim.centerXAnchor),
            card.centerYAnchor.constraint(equalTo: scrim.centerYAnchor),
            card.leadingAnchor.constraint(greaterThanOrEqualTo: scrim.leadingAnchor, constant: 24),
            card.trailingAnchor.constraint(lessThanOrEqualTo: scrim.trailingAnchor, constant: -24),
            card.widthAnchor.constraint(lessThanOrEqualToConstant: 480),
            card.widthAnchor.constraint(greaterThanOrEqualToConstant: 320),
            bar.topAnchor.constraint(equalTo: card.topAnchor),
            bar.leadingAnchor.constraint(equalTo: card.leadingAnchor),
            bar.trailingAnchor.constraint(equalTo: card.trailingAnchor),
            bar.heightAnchor.constraint(equalToConstant: 4),
            stack.topAnchor.constraint(equalTo: bar.bottomAnchor, constant: 20),
            stack.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 24),
            stack.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -24),
            btn.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 24),
            btn.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -24),
            btn.heightAnchor.constraint(equalToConstant: 42),
            btn.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -20),
        ])
    }

    private func showGuardBlockedDialog(_ actual: String) {
        let scrim = UIView(frame: view.bounds)
        scrim.backgroundColor = .black
        scrim.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(scrim)

        let card = UIView()
        card.backgroundColor = rgb(16, 18, 24)
        card.layer.cornerRadius = 12
        card.translatesAutoresizingMaskIntoConstraints = false
        scrim.addSubview(card)

        let bar = UIView()
        bar.backgroundColor = rgb(255, 143, 31)
        bar.translatesAutoresizingMaskIntoConstraints = false
        card.addSubview(bar)

        let t1 = UILabel()
        t1.text = "ไม่สามารถเข้าเล่นเกมได้ชั่วคราว"
        t1.font = .systemFont(ofSize: 20, weight: .semibold)
        t1.textColor = .white
        t1.textAlignment = .center
        t1.numberOfLines = 0

        let t2 = UILabel()
        t2.text = "ระบบหยุดให้บริการชั่วคราวเพื่อตรวจสอบความปลอดภัย\nกรุณาอย่าหลีกเลี่ยง และรอประกาศอัปเดตจากแอดมิน"
        t2.font = .systemFont(ofSize: 14)
        t2.textColor = rgb(184, 192, 208)
        t2.textAlignment = .center
        t2.numberOfLines = 0

        let t3 = UILabel()
        t3.text = "ตัวตรวจของเกมมีอัปเดต / กรุณาแจ้งแอดมินหรือเข้าเกมใหม่อีกครั้ง"
        t3.font = .monospacedSystemFont(ofSize: 12, weight: .regular)
        t3.textColor = rgb(138, 147, 166)
        t3.textAlignment = .center
        t3.numberOfLines = 0

        let stack = UIStackView(arrangedSubviews: [t1, t2, t3])
        stack.axis = .vertical
        stack.spacing = 10
        stack.alignment = .fill
        stack.translatesAutoresizingMaskIntoConstraints = false
        card.addSubview(stack)

        let btn = UIButton(type: .system)
        btn.setTitle("ปิด", for: .normal)
        btn.setTitleColor(.white, for: .normal)
        btn.titleLabel?.font = .systemFont(ofSize: 15, weight: .semibold)
        btn.backgroundColor = rgb(35, 41, 54)
        btn.layer.cornerRadius = 8
        btn.translatesAutoresizingMaskIntoConstraints = false
        btn.addAction(UIAction { _ in exit(0) }, for: .touchUpInside)
        card.addSubview(btn)

        NSLayoutConstraint.activate([
            card.centerXAnchor.constraint(equalTo: scrim.centerXAnchor),
            card.centerYAnchor.constraint(equalTo: scrim.centerYAnchor),
            card.leadingAnchor.constraint(greaterThanOrEqualTo: scrim.leadingAnchor, constant: 24),
            card.trailingAnchor.constraint(lessThanOrEqualTo: scrim.trailingAnchor, constant: -24),
            card.widthAnchor.constraint(lessThanOrEqualToConstant: 480),
            card.widthAnchor.constraint(greaterThanOrEqualToConstant: 320),
            bar.topAnchor.constraint(equalTo: card.topAnchor),
            bar.leadingAnchor.constraint(equalTo: card.leadingAnchor),
            bar.trailingAnchor.constraint(equalTo: card.trailingAnchor),
            bar.heightAnchor.constraint(equalToConstant: 4),
            stack.topAnchor.constraint(equalTo: bar.bottomAnchor, constant: 20),
            stack.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 24),
            stack.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -24),
            btn.topAnchor.constraint(equalTo: stack.bottomAnchor, constant: 18),
            btn.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 24),
            btn.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: -24),
            btn.heightAnchor.constraint(equalToConstant: 42),
            btn.bottomAnchor.constraint(equalTo: card.bottomAnchor, constant: -20),
        ])
    }

    // MARK: - WKWebView delegates

    // MARK: - Discord OAuth (in-app WKWebView overlay)

    private func isDiscordHost(_ host: String) -> Bool {
        return host == "discord.com" || host.hasSuffix(".discord.com")
            || host == "discordapp.com" || host.hasSuffix(".discordapp.com")
    }

    private func isDiscordOAuth(url: URL, host: String) -> Bool {
        guard isDiscordHost(host) else { return false }
        let p = url.path.lowercased()
        return p.hasPrefix("/oauth2/authorize") || p.hasPrefix("/api/oauth2/authorize")
    }

    /* Callback the game expects after Discord redirects back to the game origin:
       https://shootingpoint.xyz/?state=...&code=... (or &error=...). Same definition as
       the Android auth-overlay callback check. */
    private func isDiscordAuthCallback(_ url: URL) -> Bool {
        guard let host = url.host?.lowercased(),
              host == "shootingpoint.xyz" || host.hasSuffix(".shootingpoint.xyz") else { return false }
        let comps = URLComponents(url: url, resolvingAgainstBaseURL: false)
        let items = comps?.queryItems ?? []
        let hasState = items.contains(where: { $0.name == "state" && !($0.value ?? "").isEmpty })
        let hasCode = items.contains(where: { ($0.name == "code" || $0.name == "error") && !($0.value ?? "").isEmpty })
        return hasState && hasCode
    }

    /* The game stores its OAuth nonce in sessionStorage (`pb.discord.state`) and compares it
       on the callback page; sessionStorage only survives a same-tab navigation, so the login
       itself must happen in a separate overlay WebView while the main game tab stays on
       shootingpoint.xyz, and the callback URL is then loaded in the main tab. */
    private func startDiscordAuthSession(url: URL) -> Bool {
        closeDiscordAuth()
        let cfg = WKWebViewConfiguration()
        cfg.websiteDataStore = .default()
        cfg.defaultWebpagePreferences.preferredContentMode = .mobile
        let wv = WKWebView(frame: .zero, configuration: cfg)
        wv.customUserAgent = safariUA()
        wv.navigationDelegate = self
        wv.uiDelegate = self
        wv.translatesAutoresizingMaskIntoConstraints = false
        wv.backgroundColor = .black
        wv.isOpaque = true

        let ov = UIView(frame: view.bounds)
        ov.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        ov.backgroundColor = .black
        ov.addSubview(wv)
        NSLayoutConstraint.activate([
            wv.leadingAnchor.constraint(equalTo: ov.leadingAnchor),
            wv.trailingAnchor.constraint(equalTo: ov.trailingAnchor),
            wv.topAnchor.constraint(equalTo: ov.safeAreaLayoutGuide.topAnchor),
            wv.bottomAnchor.constraint(equalTo: ov.bottomAnchor),
        ])

        let bar = UIButton(type: .system)
        bar.setTitle("✕ ปิด / Close", for: .normal)
        bar.setTitleColor(.white, for: .normal)
        bar.titleLabel?.font = .systemFont(ofSize: 14, weight: .bold)
        bar.backgroundColor = UIColor.black.withAlphaComponent(0.65)
        bar.layer.cornerRadius = 14
        bar.contentEdgeInsets = UIEdgeInsets(top: 8, left: 14, bottom: 8, right: 14)
        bar.translatesAutoresizingMaskIntoConstraints = false
        bar.addAction(UIAction { [weak self] _ in self?.closeDiscordAuth() }, for: .touchUpInside)
        ov.addSubview(bar)
        NSLayoutConstraint.activate([
            bar.leadingAnchor.constraint(equalTo: ov.safeAreaLayoutGuide.leadingAnchor, constant: 12),
            bar.topAnchor.constraint(equalTo: ov.safeAreaLayoutGuide.topAnchor, constant: 8),
        ])

        view.addSubview(ov)
        discordAuthOverlay = ov
        discordAuthWebView = wv
        discordAuthCloseBtn = bar
        wv.load(URLRequest(url: url))
        return true
    }

    private func closeDiscordAuth() {
        discordAuthWebView?.stopLoading()
        discordAuthWebView?.navigationDelegate = nil
        discordAuthWebView?.uiDelegate = nil
        discordAuthWebView?.removeFromSuperview()
        discordAuthOverlay?.removeFromSuperview()
        discordAuthWebView = nil
        discordAuthOverlay = nil
        discordAuthCloseBtn = nil
    }

    /* Called when the overlay lands on the shootingpoint callback or window.open target. */
    private func handleDiscordAuthURL(_ url: URL) -> Bool {
        if isDiscordAuthCallback(url) {
            closeDiscordAuth()
            webView?.load(URLRequest(url: url))
            return true
        }
        return false
    }

    func webView(_ webView: WKWebView,
                 decidePolicyFor navigationAction: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        guard let url = navigationAction.request.url else { decisionHandler(.cancel); return }
        if url.scheme == "about" { decisionHandler(.allow); return }

        // Overlay WebView (Discord OAuth login): allow any https page (Discord, its
        // providers), intercept the redirect back to the game callback.
        if webView === discordAuthWebView {
            if handleDiscordAuthURL(url) { decisionHandler(.cancel); return }
            if let sc = url.scheme?.lowercased(), sc == "https" || sc == "http" {
                decisionHandler(.allow)
            } else {
                decisionHandler(.cancel)
            }
            return
        }

        // subframes (Cloudflare Turnstile challenges.cloudflare.com, OAuth widgets) are
        // never host-filtered — Android's shouldOverrideUrlLoading also only sees main frames
        if navigationAction.targetFrame?.isMainFrame == false { decisionHandler(.allow); return }
        guard let host = url.host?.lowercased() else { decisionHandler(.cancel); return }
        if isDiscordHost(host), startDiscordAuthSession(url: url) {
            decisionHandler(.cancel)
            return
        }
        if isAllowedHost(host) {
            // target=_blank / window.open: keep it in this WebView (Android sets
            // setSupportMultipleWindows(false) for the same behaviour)
            if navigationAction.targetFrame == nil {
                webView.load(navigationAction.request)
                decisionHandler(.cancel)
                return
            }
            decisionHandler(.allow)
            return
        }
        NSLog("PBS blocked nav: %@", url.absoluteString)
        decisionHandler(.cancel)
    }

    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration,
                 for navigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        if let url = navigationAction.request.url, let host = url.host?.lowercased() {
            if webView === discordAuthWebView {
                if handleDiscordAuthURL(url) { return nil }
                if let sc = url.scheme?.lowercased(), sc == "https" || sc == "http" {
                    discordAuthWebView?.load(navigationAction.request)
                }
                return nil
            }
            if isDiscordHost(host), startDiscordAuthSession(url: url) {
                return nil
            }
            if isAllowedHost(host) {
                webView.load(navigationAction.request)
            }
        }
        return nil
    }

    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
        if !guardBlocked { webView.reload() }
    }

    func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) {
        let ac = UIAlertController(title: nil, message: message, preferredStyle: .alert)
        ac.addAction(UIAlertAction(title: I18n.t("ok"), style: .default) { _ in completionHandler() })
        present(ac, animated: true)
    }

    func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String,
                 initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
        let ac = UIAlertController(title: nil, message: message, preferredStyle: .alert)
        ac.addAction(UIAlertAction(title: I18n.t("ok"), style: .default) { _ in completionHandler(true) })
        ac.addAction(UIAlertAction(title: I18n.t("close"), style: .cancel) { _ in completionHandler(false) })
        present(ac, animated: true)
    }

    func webView(_ webView: WKWebView, runJavaScriptTextInputPanelWithPrompt prompt: String,
                 defaultText: String?, initiatedByFrame frame: WKFrameInfo,
                 completionHandler: @escaping (String?) -> Void) {
        let ac = UIAlertController(title: nil, message: prompt, preferredStyle: .alert)
        ac.addTextField { $0.text = defaultText }
        ac.addAction(UIAlertAction(title: I18n.t("ok"), style: .default) { _ in
            completionHandler(ac.textFields?.first?.text)
        })
        ac.addAction(UIAlertAction(title: I18n.t("close"), style: .cancel) { _ in completionHandler(nil) })
        present(ac, animated: true)
    }
}

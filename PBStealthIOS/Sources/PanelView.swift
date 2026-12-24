import UIKit
import AudioToolbox

// Apple/macOS Dark Vibrancy 7-tab Dashboard Panel (ported from apk-uxui-preview.html).
final class PanelView: UIView {
    var onCfg: (() -> Void)?
    var onGuardToggle: (() -> Void)?
    var onCleanAll: (() -> Void)?
    var onBindTap: (() -> Void)?
    var onClose: (() -> Void)?
    var onFloatUpdate: (() -> Void)?
    var onStartEditButtons: (() -> Void)?
    var onPanelStyleChanged: (() -> Void)?
    var onExitGame: (() -> Void)?
    var activeKeyText: String = ""
    var guardStatusText: String = "Shield: Active"
    var pickColor: ((String, String, Int, UIButton) -> Void)?
    weak var host: UIViewController?

    private static let cBlue = rgb(10, 132, 255)
    private static let cGreen = rgb(48, 209, 88)
    private static let cRed = rgb(255, 69, 58)
    private static let cText = rgb(245, 245, 247)
    private static let cMuted = rgb(152, 152, 159)
    private static let cRowBg = UIColor(white: 1.0, alpha: 0.065)
    private static let cBorder = UIColor(white: 1.0, alpha: 0.12)

    private var activeTab = 0
    private let tabLabels: [(String, String)] = [
        ("ESP", "ESP"), ("AIM", "AIM"), ("TURBO", "TURBO"),
        ("ช่วยเหลือ", "ASSIST"), ("DISPLAY", "DISPLAY"),
        ("ปุ่ม", "BUTTONS"), ("ข้อมูล", "INFO"),
    ]
    private var tabButtons: [UIButton] = []
    private let langBtn = UIButton(type: .system)
    private let exitBtn = UIButton(type: .system)

    private let scroll = UIScrollView()
    private let content = UIStackView()
    private var excludeBox: UIStackView?
    private var bindButton: UIButton?
    private var dragStart = CGPoint.zero

    private let bones = ["Head", "Neck", "Chest", "Pelvis", "L_Hand", "R_Hand", "L_Foot", "R_Foot"]
    private let boneIdx: [String: Int] = [
        "Head": 0, "Neck": 3, "Chest": 4, "Pelvis": 2,
        "L_Hand": 7, "R_Hand": 10, "L_Foot": 13, "R_Foot": 16,
    ]
    private let allBones = ["Head", "Spine3", "Pelvis", "Neck", "Spine2", "L_UpArm", "L_ForeArm", "L_Hand",
                            "R_UpArm", "R_ForeArm", "R_Hand", "L_Thigh", "L_Calf", "L_Foot", "R_Thigh", "R_Calf", "R_Foot"]

    private func isEn() -> Bool { Prefs.string("lang", "th") == "en" }
    private func tr(_ th: String, _ en: String) -> String { isEn() ? en : th }

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = UIColor(red: 28.0 / 255.0, green: 28.0 / 255.0, blue: 32.0 / 255.0, alpha: 0.82)
        layer.cornerRadius = 18
        layer.borderWidth = 0.8
        layer.borderColor = UIColor(white: 1.0, alpha: 0.15).cgColor
        layer.shadowColor = UIColor.black.cgColor
        layer.shadowOpacity = 0.55
        layer.shadowRadius = 24
        layer.shadowOffset = CGSize(width: 0, height: 10)
        clipsToBounds = false

        let clip = UIView()
        clip.translatesAutoresizingMaskIntoConstraints = false
        clip.layer.cornerRadius = 18
        clip.clipsToBounds = true
        addSubview(clip)

        let blur = UIVisualEffectView(effect: UIBlurEffect(style: .systemUltraThinMaterialDark))
        blur.translatesAutoresizingMaskIntoConstraints = false
        clip.addSubview(blur)

        // Header bar (draggable)
        let header = UIView()
        header.backgroundColor = UIColor(white: 1.0, alpha: 0.04)
        header.translatesAutoresizingMaskIntoConstraints = false
        clip.addSubview(header)
        header.addGestureRecognizer(UIPanGestureRecognizer(target: self, action: #selector(onHeaderPan(_:))))

        let logoIv = UIImageView()
        logoIv.contentMode = .scaleAspectFill
        logoIv.layer.cornerRadius = 10
        logoIv.clipsToBounds = true
        logoIv.translatesAutoresizingMaskIntoConstraints = false
        if let p = Bundle.main.path(forResource: "brand_logo", ofType: "png"), let img = UIImage(contentsOfFile: p) {
            logoIv.image = img
        } else {
            logoIv.backgroundColor = PanelView.cBlue
        }
        header.addSubview(logoIv)

        let ver = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.8.0"
        let titleLbl = UILabel()
        titleLbl.text = "YORUR5R5 IOS-v\(ver)"
        titleLbl.font = .systemFont(ofSize: 15, weight: .bold)
        titleLbl.textColor = PanelView.cText
        titleLbl.translatesAutoresizingMaskIntoConstraints = false
        header.addSubview(titleLbl)

        let closeBtn = UIButton(type: .system)
        closeBtn.setTitle("✕", for: .normal)
        closeBtn.setTitleColor(PanelView.cRed, for: .normal)
        closeBtn.titleLabel?.font = .systemFont(ofSize: 14, weight: .bold)
        closeBtn.backgroundColor = PanelView.cRed.withAlphaComponent(0.18)
        closeBtn.layer.cornerRadius = 8
        closeBtn.layer.borderWidth = 1
        closeBtn.layer.borderColor = PanelView.cRed.withAlphaComponent(0.45).cgColor
        closeBtn.translatesAutoresizingMaskIntoConstraints = false
        closeBtn.addAction(UIAction { [weak self] _ in
            AudioServicesPlaySystemSound(1104)
            self?.onClose?()
        }, for: .touchUpInside)
        header.addSubview(closeBtn)

        let hdrSep = UIView()
        hdrSep.backgroundColor = PanelView.cBorder
        hdrSep.translatesAutoresizingMaskIntoConstraints = false
        clip.addSubview(hdrSep)

        // Left sidebar rail
        let rail = UIView()
        rail.backgroundColor = UIColor(red: 20.0 / 255.0, green: 20.0 / 255.0, blue: 24.0 / 255.0, alpha: 0.56)
        rail.translatesAutoresizingMaskIntoConstraints = false
        clip.addSubview(rail)

        let railSep = UIView()
        railSep.backgroundColor = PanelView.cBorder
        railSep.translatesAutoresizingMaskIntoConstraints = false
        clip.addSubview(railSep)

        let tabScroll = UIScrollView()
        tabScroll.showsVerticalScrollIndicator = false
        tabScroll.translatesAutoresizingMaskIntoConstraints = false
        rail.addSubview(tabScroll)

        let tabStack = UIStackView()
        tabStack.axis = .vertical
        tabStack.spacing = 4
        tabStack.translatesAutoresizingMaskIntoConstraints = false
        tabScroll.addSubview(tabStack)

        for i in 0..<tabLabels.count {
            let b = UIButton(type: .system)
            b.titleLabel?.font = .systemFont(ofSize: 11.5, weight: .bold)
            b.contentHorizontalAlignment = .leading
            b.contentEdgeInsets = UIEdgeInsets(top: 7, left: 9, bottom: 7, right: 6)
            b.layer.cornerRadius = 8
            b.addAction(UIAction { [weak self] _ in
                AudioServicesPlaySystemSound(1104)
                self?.activeTab = i
                self?.updateTabStyles()
                self?.renderTab()
            }, for: .touchUpInside)
            tabButtons.append(b)
            tabStack.addArrangedSubview(b)
        }

        langBtn.titleLabel?.font = .systemFont(ofSize: 11, weight: .bold)
        langBtn.setTitleColor(PanelView.cText, for: .normal)
        langBtn.backgroundColor = PanelView.cRowBg
        langBtn.layer.cornerRadius = 8
        langBtn.layer.borderWidth = 0.5
        langBtn.layer.borderColor = PanelView.cBorder.cgColor
        langBtn.translatesAutoresizingMaskIntoConstraints = false
        langBtn.addAction(UIAction { [weak self] _ in
            AudioServicesPlaySystemSound(1104)
            let next = (self?.isEn() ?? false) ? "th" : "en"
            Prefs.set("lang", next)
            self?.render()
        }, for: .touchUpInside)
        rail.addSubview(langBtn)

        exitBtn.titleLabel?.font = .systemFont(ofSize: 11, weight: .bold)
        exitBtn.setTitleColor(PanelView.cRed, for: .normal)
        exitBtn.backgroundColor = PanelView.cRed.withAlphaComponent(0.16)
        exitBtn.layer.cornerRadius = 8
        exitBtn.layer.borderWidth = 0.5
        exitBtn.layer.borderColor = PanelView.cRed.withAlphaComponent(0.35).cgColor
        exitBtn.translatesAutoresizingMaskIntoConstraints = false
        exitBtn.addAction(UIAction { [weak self] _ in self?.onExitGame?() }, for: .touchUpInside)
        rail.addSubview(exitBtn)

        // Right content scroll
        scroll.showsVerticalScrollIndicator = false
        scroll.backgroundColor = .clear
        scroll.translatesAutoresizingMaskIntoConstraints = false
        clip.addSubview(scroll)

        content.axis = .vertical
        content.spacing = 8
        content.translatesAutoresizingMaskIntoConstraints = false
        scroll.addSubview(content)

        NSLayoutConstraint.activate([
            clip.topAnchor.constraint(equalTo: topAnchor),
            clip.leadingAnchor.constraint(equalTo: leadingAnchor),
            clip.trailingAnchor.constraint(equalTo: trailingAnchor),
            clip.bottomAnchor.constraint(equalTo: bottomAnchor),

            blur.topAnchor.constraint(equalTo: clip.topAnchor),
            blur.leadingAnchor.constraint(equalTo: clip.leadingAnchor),
            blur.trailingAnchor.constraint(equalTo: clip.trailingAnchor),
            blur.bottomAnchor.constraint(equalTo: clip.bottomAnchor),

            header.topAnchor.constraint(equalTo: clip.topAnchor),
            header.leadingAnchor.constraint(equalTo: clip.leadingAnchor),
            header.trailingAnchor.constraint(equalTo: clip.trailingAnchor),
            header.heightAnchor.constraint(equalToConstant: 52),

            logoIv.leadingAnchor.constraint(equalTo: header.leadingAnchor, constant: 12),
            logoIv.centerYAnchor.constraint(equalTo: header.centerYAnchor),
            logoIv.widthAnchor.constraint(equalToConstant: 36),
            logoIv.heightAnchor.constraint(equalToConstant: 36),

            titleLbl.leadingAnchor.constraint(equalTo: logoIv.trailingAnchor, constant: 10),
            titleLbl.centerYAnchor.constraint(equalTo: header.centerYAnchor),
            titleLbl.trailingAnchor.constraint(lessThanOrEqualTo: closeBtn.leadingAnchor, constant: -8),

            closeBtn.trailingAnchor.constraint(equalTo: header.trailingAnchor, constant: -12),
            closeBtn.centerYAnchor.constraint(equalTo: header.centerYAnchor),
            closeBtn.widthAnchor.constraint(equalToConstant: 30),
            closeBtn.heightAnchor.constraint(equalToConstant: 30),

            hdrSep.topAnchor.constraint(equalTo: header.bottomAnchor),
            hdrSep.leadingAnchor.constraint(equalTo: clip.leadingAnchor),
            hdrSep.trailingAnchor.constraint(equalTo: clip.trailingAnchor),
            hdrSep.heightAnchor.constraint(equalToConstant: 0.5),

            rail.topAnchor.constraint(equalTo: hdrSep.bottomAnchor),
            rail.leadingAnchor.constraint(equalTo: clip.leadingAnchor),
            rail.bottomAnchor.constraint(equalTo: clip.bottomAnchor),
            rail.widthAnchor.constraint(equalToConstant: 96),

            railSep.topAnchor.constraint(equalTo: hdrSep.bottomAnchor),
            railSep.leadingAnchor.constraint(equalTo: rail.trailingAnchor),
            railSep.bottomAnchor.constraint(equalTo: clip.bottomAnchor),
            railSep.widthAnchor.constraint(equalToConstant: 0.5),

            tabScroll.topAnchor.constraint(equalTo: rail.topAnchor, constant: 8),
            tabScroll.leadingAnchor.constraint(equalTo: rail.leadingAnchor, constant: 7),
            tabScroll.trailingAnchor.constraint(equalTo: rail.trailingAnchor, constant: -7),
            tabScroll.bottomAnchor.constraint(equalTo: langBtn.topAnchor, constant: -6),

            tabStack.topAnchor.constraint(equalTo: tabScroll.contentLayoutGuide.topAnchor),
            tabStack.leadingAnchor.constraint(equalTo: tabScroll.contentLayoutGuide.leadingAnchor),
            tabStack.trailingAnchor.constraint(equalTo: tabScroll.contentLayoutGuide.trailingAnchor),
            tabStack.bottomAnchor.constraint(equalTo: tabScroll.contentLayoutGuide.bottomAnchor),
            tabStack.widthAnchor.constraint(equalTo: tabScroll.frameLayoutGuide.widthAnchor),

            langBtn.leadingAnchor.constraint(equalTo: rail.leadingAnchor, constant: 7),
            langBtn.trailingAnchor.constraint(equalTo: rail.trailingAnchor, constant: -7),
            langBtn.bottomAnchor.constraint(equalTo: exitBtn.topAnchor, constant: -5),
            langBtn.heightAnchor.constraint(equalToConstant: 28),

            exitBtn.leadingAnchor.constraint(equalTo: rail.leadingAnchor, constant: 7),
            exitBtn.trailingAnchor.constraint(equalTo: rail.trailingAnchor, constant: -7),
            exitBtn.bottomAnchor.constraint(equalTo: rail.bottomAnchor, constant: -8),
            exitBtn.heightAnchor.constraint(equalToConstant: 28),

            scroll.topAnchor.constraint(equalTo: hdrSep.bottomAnchor),
            scroll.leadingAnchor.constraint(equalTo: railSep.trailingAnchor),
            scroll.trailingAnchor.constraint(equalTo: clip.trailingAnchor),
            scroll.bottomAnchor.constraint(equalTo: clip.bottomAnchor),

            content.topAnchor.constraint(equalTo: scroll.contentLayoutGuide.topAnchor, constant: 10),
            content.leadingAnchor.constraint(equalTo: scroll.contentLayoutGuide.leadingAnchor, constant: 12),
            content.trailingAnchor.constraint(equalTo: scroll.contentLayoutGuide.trailingAnchor, constant: -12),
            content.bottomAnchor.constraint(equalTo: scroll.contentLayoutGuide.bottomAnchor, constant: -12),
            content.widthAnchor.constraint(equalTo: scroll.frameLayoutGuide.widthAnchor, constant: -24),
        ])
        updateTabStyles()
    }

    required init?(coder: NSCoder) { fatalError() }

    @objc private func onHeaderPan(_ g: UIPanGestureRecognizer) {
        guard let sv = superview else { return }
        let t = g.translation(in: sv)
        switch g.state {
        case .began:
            dragStart = frame.origin
        case .changed:
            let nx = max(4, min(sv.bounds.width - frame.width - 4, dragStart.x + t.x))
            let ny = max(4, min(sv.bounds.height - frame.height - 4, dragStart.y + t.y))
            frame.origin = CGPoint(x: nx, y: ny)
        default:
            break
        }
    }

    private func updateTabStyles() {
        for (i, b) in tabButtons.enumerated() {
            let on = i == activeTab
            b.setTitle(isEn() ? tabLabels[i].1 : tabLabels[i].0, for: .normal)
            b.backgroundColor = on ? PanelView.cBlue : .clear
            b.setTitleColor(on ? .white : PanelView.cMuted, for: .normal)
        }
        langBtn.setTitle(isEn() ? "ไทย" : "EN", for: .normal)
        exitBtn.setTitle(tr("ปิดเกม", "Exit"), for: .normal)
    }

    func bindLabelText() -> String {
        let savedKey = Prefs.int("aimKeyCode", -1)
        let t = I18n.t("holdKey")
        return savedKey >= 0 ? "\(t): Key \(savedKey)" : "\(t): \(I18n.t("tapPress"))"
    }

    func setBindLabel(_ s: String) {
        bindButton?.setTitle("\(I18n.t("holdKey")): \(s)", for: .normal)
    }

    // ---- helpers ----
    private func sectionHeader(_ text: String) {
        let l = UILabel()
        l.text = text.uppercased()
        l.font = .systemFont(ofSize: 10.5, weight: .bold)
        l.textColor = PanelView.cMuted
        content.addArrangedSubview(l)
    }

    private func rowBox() -> UIStackView {
        let s = UIStackView()
        s.axis = .vertical
        s.spacing = 6
        s.isLayoutMarginsRelativeArrangement = true
        s.layoutMargins = UIEdgeInsets(top: 8, left: 10, bottom: 8, right: 10)
        s.backgroundColor = PanelView.cRowBg
        s.layer.cornerRadius = 11
        s.layer.borderWidth = 0.5
        s.layer.borderColor = PanelView.cBorder.cgColor
        content.addArrangedSubview(s)
        return s
    }

    private func addCheck(_ key: String, label: String, sub: String = "", def: Bool, onChange: @escaping () -> Void) {
        let box = rowBox()
        let row = UIStackView()
        row.axis = .horizontal
        row.spacing = 8
        row.alignment = .center

        let txt = UIStackView()
        txt.axis = .vertical
        txt.spacing = 1
        let l = UILabel()
        l.text = label
        l.font = .systemFont(ofSize: 13, weight: .semibold)
        l.textColor = PanelView.cText
        l.numberOfLines = 0
        txt.addArrangedSubview(l)
        if !sub.isEmpty {
            let sl = UILabel()
            sl.text = sub
            sl.font = .systemFont(ofSize: 10.5)
            sl.textColor = PanelView.cMuted
            sl.numberOfLines = 0
            txt.addArrangedSubview(sl)
        }
        txt.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)

        let sw = UISwitch()
        sw.isOn = Prefs.bool(key, def)
        sw.onTintColor = PanelView.cGreen
        sw.transform = CGAffineTransform(scaleX: 0.82, y: 0.82)
        sw.setContentHuggingPriority(.required, for: .horizontal)
        sw.addAction(UIAction { _ in
            AudioServicesPlaySystemSound(1104)
            Prefs.set(key, sw.isOn)
            onChange()
        }, for: .valueChanged)

        row.addArrangedSubview(txt)
        row.addArrangedSubview(sw)
        box.addArrangedSubview(row)
    }

    private func addSlider(label: String, max: Int, min: Int, cur: Int,
                           onChange: @escaping (Int) -> Void, onDone: @escaping () -> Void,
                           fmt: @escaping (Int) -> String) {
        let box = rowBox()
        let lbl = UILabel()
        lbl.text = label
        lbl.font = .systemFont(ofSize: 12.5, weight: .semibold)
        lbl.textColor = PanelView.cText
        let valLbl = UILabel()
        valLbl.text = fmt(cur)
        valLbl.font = .monospacedDigitSystemFont(ofSize: 12, weight: .bold)
        valLbl.textColor = PanelView.cBlue
        let row = UIStackView(arrangedSubviews: [lbl, valLbl])
        row.axis = .horizontal
        row.spacing = 8
        box.addArrangedSubview(row)
        let s = UISlider()
        s.minimumValue = Float(min)
        s.maximumValue = Float(max)
        s.value = Float(Swift.max(min, Swift.min(max, cur)))
        s.minimumTrackTintColor = PanelView.cBlue
        s.maximumTrackTintColor = UIColor(white: 1.0, alpha: 0.16)
        s.addAction(UIAction { _ in
            let v = Int(s.value.rounded())
            onChange(v)
            valLbl.text = fmt(v)
        }, for: .valueChanged)
        s.addAction(UIAction { _ in onDone() }, for: [.touchUpInside, .touchUpOutside, .touchCancel])
        box.addArrangedSubview(s)
    }

    private func addChips(label: String, items: [String], cur: String,
                          displays: [String]? = nil, onPick: @escaping (String) -> Void) {
        let box = rowBox()
        if !label.isEmpty {
            let l = UILabel()
            l.text = label
            l.font = .systemFont(ofSize: 12, weight: .semibold)
            l.textColor = PanelView.cMuted
            box.addArrangedSubview(l)
        }
        let row = UIStackView()
        row.axis = .horizontal
        row.spacing = 6
        row.distribution = .fillEqually
        let ds = displays ?? items
        var buttons: [UIButton] = []
        for (i, nm) in items.enumerated() {
            let btn = UIButton(type: .system)
            btn.setTitle(i < ds.count ? ds[i] : nm, for: .normal)
            btn.setTitleColor(.white, for: .normal)
            btn.titleLabel?.font = .systemFont(ofSize: 12, weight: .semibold)
            btn.contentEdgeInsets = UIEdgeInsets(top: 7, left: 10, bottom: 7, right: 10)
            btn.backgroundColor = nm == cur ? PanelView.cBlue : UIColor(white: 1.0, alpha: 0.08)
            btn.layer.cornerRadius = 8
            btn.addAction(UIAction { _ in
                AudioServicesPlaySystemSound(1104)
                for (j, bb) in buttons.enumerated() {
                    bb.backgroundColor = items[j] == nm ? PanelView.cBlue : UIColor(white: 1.0, alpha: 0.08)
                }
                onPick(nm)
            }, for: .touchUpInside)
            buttons.append(btn)
            row.addArrangedSubview(btn)
        }
        box.addArrangedSubview(row)
    }

    private func addDropdown(label: String, items: [String], displays: [String],
                             curIdx: Int, onPick: @escaping (String) -> Void) {
        let box = rowBox()
        let l = UILabel()
        l.text = label
        l.font = .systemFont(ofSize: 12, weight: .semibold)
        l.textColor = PanelView.cMuted
        box.addArrangedSubview(l)
        let btn = UIButton(type: .system)
        btn.setTitle(displays[max(0, min(curIdx, displays.count - 1))], for: .normal)
        btn.setTitleColor(PanelView.cText, for: .normal)
        btn.titleLabel?.font = .systemFont(ofSize: 13, weight: .medium)
        btn.backgroundColor = UIColor(white: 1.0, alpha: 0.08)
        btn.contentEdgeInsets = UIEdgeInsets(top: 8, left: 10, bottom: 8, right: 10)
        btn.layer.cornerRadius = 8
        btn.contentHorizontalAlignment = .leading
        btn.addAction(UIAction { [weak self] _ in
            let ac = UIAlertController(title: label, message: nil, preferredStyle: .actionSheet)
            for (i, disp) in displays.enumerated() {
                ac.addAction(UIAlertAction(title: disp, style: .default) { _ in
                    btn.setTitle(disp, for: .normal)
                    onPick(items[i])
                })
            }
            ac.addAction(UIAlertAction(title: I18n.t("close"), style: .cancel))
            ac.popoverPresentationController?.sourceView = btn
            ac.popoverPresentationController?.sourceRect = btn.bounds
            self?.host?.present(ac, animated: true)
        }, for: .touchUpInside)
        box.addArrangedSubview(btn)
    }

    func render() {
        updateTabStyles()
        renderTab()
    }

    private func renderTab() {
        content.arrangedSubviews.forEach { $0.removeFromSuperview() }
        bindButton = nil
        excludeBox = nil
        scroll.setContentOffset(.zero, animated: false)

        switch activeTab {
        case 0: renderEsp()
        case 1: renderAim()
        case 2: renderTurbo()
        case 3: renderAssist()
        case 4: renderDisplay()
        case 5: renderButtons()
        default: renderInfo()
        }
    }

    private func renderEsp() {
        sectionHeader(tr("เป้าหมาย & สิ่งที่แสดง", "ESP · 90Hz"))
        addCheck("espOn", label: I18n.t("espOn"), sub: tr("สลับการแสดงผล ESP ทั้งหมด", "Toggle all ESP drawing"), def: true) { [weak self] in self?.onCfg?() }
        addCheck("box", label: I18n.t("box"), sub: tr("วาดกรอบสัดส่วน Android", "Proportional target box"), def: true) { [weak self] in self?.onCfg?() }
        addCheck("skeleton", label: I18n.t("skeleton"), sub: tr("โครงกระดูก 16 ชิ้นเส้นบาง", "16-bone thin skeleton"), def: true) { [weak self] in self?.onCfg?() }
        addCheck("hp", label: I18n.t("hp"), sub: tr("แถบเลือดด้านซ้ายของกรอบ", "HP bar on left"), def: true) { [weak self] in self?.onCfg?() }
        addCheck("name", label: I18n.t("name"), sub: tr("ชื่อ + ระยะทาง (m)", "Name + distance"), def: true) { [weak self] in self?.onCfg?() }
        addCheck("showAlly", label: I18n.t("ally"), def: true) {}
        addSlider(label: I18n.t("textSize"), max: 20, min: 10, cur: Prefs.int("textSize", 12),
                  onChange: { Prefs.set("textSize", $0) }, onDone: {}, fmt: { "\($0)pt" })

        sectionHeader(tr("สี (พาเลตต์)", "COLORS"))
        let colBox = rowBox()
        let colorRow = UIStackView()
        colorRow.axis = .horizontal
        colorRow.spacing = 8
        colorRow.distribution = .fillEqually
        let defs: [(String, String, Int)] = [
            ("colorEnemy", tr("สีศัตรู", "Enemy"), 0xFF4646),
            ("colorAlly", tr("สีทีม", "Team"), 0x78A0FF),
            ("colorSkel", tr("กระดูก", "Skel"), 0xFFFFFF),
        ]
        for (k, lbl, def) in defs {
            let cell = UIStackView()
            cell.axis = .vertical
            cell.alignment = .center
            cell.spacing = 4
            let sw = UIButton(type: .custom)
            sw.backgroundColor = colorFromArgb(Prefs.int(k, def))
            sw.layer.cornerRadius = 8
            sw.layer.borderWidth = 1.2
            sw.layer.borderColor = UIColor(white: 1.0, alpha: 0.35).cgColor
            sw.widthAnchor.constraint(equalToConstant: 44).isActive = true
            sw.heightAnchor.constraint(equalToConstant: 26).isActive = true
            sw.addAction(UIAction { [weak self, weak sw] _ in
                guard let sw = sw else { return }
                self?.pickColor?(k, lbl, def, sw)
            }, for: .touchUpInside)
            let tl = UILabel()
            tl.text = lbl
            tl.font = .systemFont(ofSize: 11, weight: .semibold)
            tl.textColor = PanelView.cMuted
            cell.addArrangedSubview(sw)
            cell.addArrangedSubview(tl)
            colorRow.addArrangedSubview(cell)
        }
        colBox.addArrangedSubview(colorRow)
    }

    private func renderAim() {
        sectionHeader("AIMBOT")
        addCheck("aimOn", label: I18n.t("aimOn"), sub: tr("เชื่อมปุ่มยิงในเกมหรือปุ่มลอย AIM", "Links to game fire or floating AIM"), def: false) { [weak self] in self?.onCfg?() }

        let curHold = Prefs.string("aimHold", "hold")
        addChips(label: tr("ปุ่มที่ใช้สั่ง Aim", "Aim trigger"), items: ["hold", "always"], cur: curHold,
                 displays: [tr("ปุ่มยิง / กดค้าง", "Fire / Hold"), tr("ตลอดเวลา", "Always")]) { [weak self] v in
            Prefs.set("aimHold", v)
            self?.onCfg?()
        }

        addSlider(label: tr("ความลื่น (Smooth)", "Smooth"), max: 100, min: 0, cur: Prefs.int("aimSmooth", 35),
                  onChange: { Prefs.set("aimSmooth", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0)" })

        let degMode = Prefs.bool("aimFovDegMode", false)
        addChips(label: tr("โหมด FOV", "FOV mode"), items: ["deg", "px"], cur: degMode ? "deg" : "px",
                 displays: [tr("องศา (deg)", "Degrees (deg)"), tr("พิกเซล (px)", "Pixels (px)")]) { [weak self] v in
            Prefs.set("aimFovDegMode", v == "deg")
            self?.onCfg?()
            self?.renderTab()
        }
        if degMode {
            addSlider(label: "FOV (deg)", max: 180, min: 1, cur: Prefs.int("aimFovDeg", 18),
                      onChange: { Prefs.set("aimFovDeg", $0) }, onDone: { [weak self] in self?.onCfg?() },
                      fmt: { "\($0)°" })
        } else {
            addSlider(label: "FOV (px)", max: 800, min: 10, cur: Prefs.int("aimFovPx", 140),
                      onChange: { Prefs.set("aimFovPx", $0) }, onDone: { [weak self] in self?.onCfg?() },
                      fmt: { "\($0) px" })
        }

        // Merged Aim Mode + Target Bone into one dropdown (1:1 with preview)
        let curMode = Prefs.string("aimMode", "auto")
        let curBone = Prefs.string("aimBone", "0")
        let mergedItems = ["auto"] + bones.map { String(boneIdx[$0] ?? 0) }
        let mergedDisplays = ["Auto"] + bones
        let curMergedIdx: Int = (curMode == "auto") ? 0 : (mergedItems.firstIndex(of: curBone) ?? 0)
        addDropdown(label: tr("กระดูกเป้า", "Target bone"), items: mergedItems, displays: mergedDisplays,
                    curIdx: curMergedIdx) { [weak self] v in
            if v == "auto" {
                Prefs.set("aimMode", "auto")
            } else {
                Prefs.set("aimMode", "bone")
                Prefs.set("aimBone", v)
            }
            self?.excludeBox?.isHidden = v != "auto"
            self?.onCfg?()
        }

        let ebox = rowBox()
        ebox.isHidden = curMode != "auto"
        let bm = BodyMapView()
        bm.excludedIndices = Prefs.strings("aimExclude")
        bm.translatesAutoresizingMaskIntoConstraints = false
        bm.heightAnchor.constraint(equalToConstant: 244).isActive = true
        let el = UILabel()
        el.text = "\(tr("คลิกจุดเพื่อห้ามล็อค", "Tap points to never lock")) (\(bm.blockedPartCount)/10)"
        el.font = .systemFont(ofSize: 11.5, weight: .bold)
        el.textColor = PanelView.cBlue
        el.textAlignment = .center
        bm.onChanged = { [weak self, weak el, weak bm] set in
            Prefs.setStrings("aimExclude", set)
            if let bm = bm {
                el?.text = "\(self?.tr("คลิกจุดเพื่อห้ามล็อค", "Tap points to never lock") ?? "") (\(bm.blockedPartCount)/10)"
            }
            self?.onCfg?()
        }
        ebox.addArrangedSubview(el)
        ebox.addArrangedSubview(bm)
        excludeBox = ebox

        addCheck("aimVisibleOnly", label: I18n.t("visOnly"), sub: tr("ไม่ล็อกทะลุกำแพง", "No wall lock"), def: true) { [weak self] in self?.onCfg?() }
        addSlider(label: tr("นำเป้า (Lead)", "Lead"), max: 250, min: 0, cur: Prefs.int("aimPredictMs", 30),
                  onChange: { Prefs.set("aimPredictMs", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0) ms" })
        addSlider(label: "Track", max: 150, min: 0, cur: Prefs.int("aimTrack", 100),
                  onChange: { Prefs.set("aimTrack", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0)%" })
    }

    private func renderTurbo() {
        sectionHeader("TURBO")
        addCheck("fastReloadOn", label: I18n.t("fastReload"), def: false) { [weak self] in self?.onCfg?() }
        addSlider(label: I18n.t("fastReloadLvl"), max: 90, min: 0, cur: Prefs.int("fastReloadLevel", 40),
                  onChange: { Prefs.set("fastReloadLevel", $0) }, onDone: { [weak self] in self?.onCfg?() }, fmt: { "\($0)%" })
        addCheck("fastSwapOn", label: I18n.t("fastSwap"), def: false) { [weak self] in self?.onCfg?() }
        addSlider(label: I18n.t("fastSwapLvl"), max: 90, min: 0, cur: Prefs.int("fastSwapLevel", 60),
                  onChange: { Prefs.set("fastSwapLevel", $0) }, onDone: { [weak self] in self?.onCfg?() }, fmt: { "\($0)%" })
        addCheck("noRecoilOn", label: I18n.t("noRecoil"), def: false) { [weak self] in self?.onCfg?() }
        addSlider(label: I18n.t("noRecoilLvl"), max: 100, min: 0, cur: Prefs.int("noRecoilLevel", 100),
                  onChange: { Prefs.set("noRecoilLevel", $0) }, onDone: { [weak self] in self?.onCfg?() }, fmt: { "\($0)%" })
        addCheck("noSpreadOn", label: I18n.t("noSpread"), def: false) { [weak self] in self?.onCfg?() }
        addSlider(label: I18n.t("noSpreadLvl"), max: 100, min: 0, cur: Prefs.int("noSpreadLevel", 100),
                  onChange: { Prefs.set("noSpreadLevel", $0) }, onDone: { [weak self] in self?.onCfg?() }, fmt: { "\($0)%" })
    }

    private func addNote(_ text: String) {
        let l = UILabel()
        l.text = text
        l.font = .systemFont(ofSize: 11)
        l.textColor = PanelView.cMuted
        l.numberOfLines = 0
        content.addArrangedSubview(l)
    }

    private func renderAssist() {
        sectionHeader(tr("ช่วยเหลือ (ปุ่ม FIRE / TRIG)", "ASSIST (FIRE / TRIG buttons)"))
        addCheck("fireSwapOn", label: tr("เปิดปุ่ม FIRE ช่วยยิง/สับ", "Enable FIRE assist button"),
                 sub: tr("กดค้าง FIRE: ยิง → สับมีดเร็วสุด → กลับปืน → รอดีเลย์ → ยิงซ้ำ; ปิดแล้วปุ่มจะหายจากแท็บ ปุ่ม",
                         "Hold FIRE: shoot → quick knife swap → back to gun → wait delay → repeat; off hides it from BUTTONS"),
                 def: true) { [weak self] in
            self?.onFloatUpdate?(); self?.onCfg?()
        }
        addDropdown(label: tr("ปืนที่ใช้สับ", "Gun to swap"),
                    items: ["primary", "secondary"],
                    displays: [tr("ปืนหลัก → มีด", "Primary → knife"), tr("ปืนรอง → มีด", "Secondary → knife")],
                    curIdx: Prefs.string("fireGun", "primary") == "secondary" ? 1 : 0) { [weak self] v in
            Prefs.set("fireGun", v); self?.onCfg?()
        }
        addSlider(label: tr("ดีเลย์รอให้ยิงซ้ำ", "Re-fire delay"), max: 2000, min: -2000, cur: Prefs.int("fireGunDelayMs", 100),
                  onChange: { Prefs.set("fireGunDelayMs", $0) }, onDone: { [weak self] in self?.onCfg?() }, fmt: { "\($0) ms" })
        addNote(tr("-2000 ถึง 2000 ms (ค่าเริ่มต้น 100) — ค่าติดลบ = จ่อไว้ก่อน/เร็วสุด ปรับละเอียดทีละ 1 ms",
                   "-2000 to 2000 ms (default 100) — negative = queue fire earlier / fastest, 1 ms steps"))
        addCheck("triggerOn", label: tr("เปิดปุ่ม TRIG", "Enable TRIG button"),
                 sub: tr("กดค้างเท่านั้น: ยิงเมื่อศัตรูอยู่ในเส้นเล็งและไม่ติดกำแพง; ปิดแล้วปุ่มจะหายจากแท็บ ปุ่ม",
                         "Hold only: fires when an enemy is under the crosshair with clear line; off hides it from BUTTONS"),
                 def: false) { [weak self] in
            self?.onFloatUpdate?(); self?.onCfg?()
        }
        addCheck("allowScrollWhileAssist",
                 label: tr("เลื่อนหน้าจอได้ขณะใช้ปุ่มช่วย", "Allow scrolling while assist button is active"),
                 sub: tr("ค่าเริ่มต้น: เปิด — กดค้างปุ่ม AIM/SWAP/TRIG แล้วลากนิ้วบนหน้าจอเพื่อเลื่อนมุมมองได้ทันที ปิด = ปุ่มจับท่าแตะไว้ไม่ให้หน้าจอเลื่อน (แบบเดิม)",
                         "Default: ON — hold AIM/SWAP/TRIG and drag on the screen to move the view; OFF = button captures the gesture (old behavior)"),
                 def: true) { [weak self] in
            self?.onFloatUpdate?()
        }
        addNote(tr("ปุ่ม FIRE/TRIG ที่เปิดในหน้านี้จะไปโผล่ในแท็บ ปุ่ม และตั้งค่าขนาด/ความโปร่งใส/ตำแหน่งได้ที่นั่น",
                   "Enabled FIRE/TRIG buttons appear in the BUTTONS tab with size/opacity/position settings"))
    }

    private func renderDisplay() {
        sectionHeader("DISPLAY")
        addCheck("showFov", label: I18n.t("showFov"), sub: tr("แสดงวง FOV รอบจุดเล็ง", "Draw FOV circle"), def: false) {}
        addCheck("showGuard", label: tr("แสดงสถานะความปลอดภัย", "Show Shield status"), sub: tr("แสดงป้ายสถานะความปลอดภัยมุมซ้ายบน", "Show Shield badge top-left"), def: true) { [weak self] in self?.onGuardToggle?() }
    }

    private func renderButtons() {
        sectionHeader(tr("ปุ่มลอยทั้งหมด", "ALL FLOATING BUTTONS"))
        addCheck("floatAimOn", label: tr("ปุ่ม AIM", "AIM button"), sub: tr("แสดง/ซ่อนปุ่มกดค้าง AIM บนจอ", "Show/hide AIM button"), def: false) { [weak self] in self?.onFloatUpdate?() }
        let fireOn = Prefs.bool("fireSwapOn", true)
        if fireOn {
            addNote(tr("ปุ่ม FIRE เปิดอยู่ — ปรับขนาด/ความโปร่งใส/ตำแหน่งที่ปุ่มตั้งค่าด้านล่าง",
                       "FIRE button enabled — adjust size/opacity/position from Customize buttons below"))
        }
        if Prefs.bool("triggerOn", false) {
            addNote(tr("ปุ่ม TRIG เปิดอยู่ — ปรับขนาด/ความโปร่งใส/ตำแหน่งที่ปุ่มตั้งค่าด้านล่าง",
                       "TRIG button enabled — adjust size/opacity/position from Customize buttons below"))
        }
        if !Prefs.bool("floatAimOn", false) && !fireOn && !Prefs.bool("triggerOn", false) {
            let l = UILabel()
            l.text = tr("ยังไม่มีปุ่มที่เปิดใช้ • เปิด Aim หรือเปิด FIRE/TRIG ในแท็บ ช่วยเหลือ",
                        "No active buttons • enable Aim or enable FIRE/TRIG in ASSIST")
            l.font = .systemFont(ofSize: 11.5)
            l.textColor = PanelView.cRed
            l.numberOfLines = 0
            content.addArrangedSubview(l)
        }

        sectionHeader(tr("จัดวาง & ปรับแต่ง", "LAYOUT & STYLE"))
        let btn = UIButton(type: .system)
        btn.setTitle(tr("ตั้งค่าปุ่ม (ปิดแผงเพื่อลาก / ขนาด / ความใส)", "Customize buttons (drag / size / opacity)"), for: .normal)
        btn.setTitleColor(.white, for: .normal)
        btn.titleLabel?.font = .systemFont(ofSize: 12.5, weight: .bold)
        btn.titleLabel?.numberOfLines = 0
        btn.titleLabel?.textAlignment = .center
        btn.backgroundColor = PanelView.cBlue
        btn.layer.cornerRadius = 10
        btn.contentEdgeInsets = UIEdgeInsets(top: 10, left: 12, bottom: 10, right: 12)
        btn.addAction(UIAction { [weak self] _ in
            AudioServicesPlaySystemSound(1104)
            self?.onStartEditButtons?()
        }, for: .touchUpInside)
        content.addArrangedSubview(btn)
    }

    private func infoRow(title: String, sub: String, badge: String, badgeColor: UIColor) {
        let box = rowBox()
        let row = UIStackView()
        row.axis = .horizontal
        row.alignment = .center
        row.spacing = 8
        let txt = UIStackView()
        txt.axis = .vertical
        txt.spacing = 1
        let t = UILabel()
        t.text = title
        t.font = .systemFont(ofSize: 12.5, weight: .semibold)
        t.textColor = PanelView.cText
        let s = UILabel()
        s.text = sub
        s.font = .systemFont(ofSize: 11)
        s.textColor = PanelView.cMuted
        txt.addArrangedSubview(t)
        txt.addArrangedSubview(s)
        let b = PaddedLabel()
        b.insets = UIEdgeInsets(top: 3, left: 8, bottom: 3, right: 8)
        b.text = badge
        b.font = .systemFont(ofSize: 10.5, weight: .bold)
        b.textColor = badgeColor
        b.backgroundColor = badgeColor.withAlphaComponent(0.16)
        b.layer.cornerRadius = 9
        b.layer.masksToBounds = true
        b.setContentHuggingPriority(.required, for: .horizontal)
        row.addArrangedSubview(txt)
        row.addArrangedSubview(b)
        box.addArrangedSubview(row)
    }

    private func renderInfo() {
        sectionHeader(tr("ข้อมูลลิขสิทธิ์ (LICENSE)", "LICENSE INFO"))
        let plan = Prefs.string("plan", "")
        let exp = Prefs.string("expires", "")
        let ver = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.8.0"
        let maskedKey = activeKeyText.isEmpty ? "-" : "••••" + String(activeKeyText.suffix(4))
        infoRow(title: tr("คีย์ที่ใช้งาน", "Active Key"), sub: maskedKey, badge: "ACTIVE", badgeColor: PanelView.cGreen)
        infoRow(title: tr("แพ็กเกจ / วันหมดอายุ", "Plan / Expiry"), sub: "\(plan.isEmpty ? "VIP" : plan) · \(exp.isEmpty ? I18n.t("notlic") : exp)", badge: plan.isEmpty ? "VIP" : plan, badgeColor: PanelView.cBlue)
        infoRow(title: tr("สถานะระบบ / เวอร์ชัน", "System / Version"), sub: "\(guardStatusText) · v\(ver)", badge: "90Hz", badgeColor: PanelView.cGreen)

        sectionHeader(tr("แผงเมนู & ล้างข้อมูล", "PANEL & CLEANUP"))
        addChips(label: tr("ขนาดแผงเมนู", "Panel size"), items: ["0", "1", "2"], cur: String(Prefs.int("panelSize", 1)),
                 displays: [tr("เล็ก", "Small"), tr("กลาง", "Medium"), tr("ใหญ่", "Large")]) { [weak self] v in
            Prefs.set("panelSize", Int(v) ?? 1)
            self?.onPanelStyleChanged?()
        }
        addSlider(label: tr("ความทึบแผงเมนู", "Panel opacity"), max: 100, min: 50, cur: Prefs.int("panelOpacity", 100),
                  onChange: { [weak self] v in Prefs.set("panelOpacity", v); self?.onPanelStyleChanged?() },
                  onDone: {}, fmt: { "\($0)%" })

        let cleanBtn = UIButton(type: .system)
        cleanBtn.setTitle(I18n.t("cleanAll"), for: .normal)
        cleanBtn.setTitleColor(.white, for: .normal)
        cleanBtn.titleLabel?.font = .systemFont(ofSize: 13, weight: .semibold)
        cleanBtn.titleLabel?.numberOfLines = 0
        cleanBtn.titleLabel?.textAlignment = .center
        cleanBtn.backgroundColor = UIColor(white: 1.0, alpha: 0.10)
        cleanBtn.layer.cornerRadius = 10
        cleanBtn.layer.borderWidth = 0.5
        cleanBtn.layer.borderColor = PanelView.cBorder.cgColor
        cleanBtn.contentEdgeInsets = UIEdgeInsets(top: 10, left: 10, bottom: 10, right: 10)
        cleanBtn.addAction(UIAction { [weak self] _ in self?.onCleanAll?() }, for: .touchUpInside)
        content.addArrangedSubview(cleanBtn)
    }
}

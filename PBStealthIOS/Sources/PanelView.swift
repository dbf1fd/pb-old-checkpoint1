import UIKit

// Tactical dark-cyan HUD panel ported from Android PBStealthGecko (HudUi.java).
// Tabbed layout (ESP / AIM / TURBO / MISC) with same pref keys as Android.
final class PanelView: UIView {
    var onCfg: (() -> Void)?
    var onGuardToggle: (() -> Void)?
    var onCleanAll: (() -> Void)?
    var onBindTap: (() -> Void)?
    var onClose: (() -> Void)?
    var onFloatUpdate: (() -> Void)?
    var onStartEditButtons: (() -> Void)?
    var pickColor: ((String, String, Int, UIButton) -> Void)?
    weak var host: UIViewController?

    private static let cBg = UIColor(red: 24.0 / 255.0, green: 26.0 / 255.0, blue: 31.0 / 255.0, alpha: 0.96)
    private static let cCard = UIColor(red: 34.0 / 255.0, green: 37.0 / 255.0, blue: 44.0 / 255.0, alpha: 0.96)
    private static let cCyan = rgb(54, 92, 245)
    private static let cBright = rgb(243, 244, 246)
    private static let cText = rgb(243, 244, 246)
    private static let cMuted = rgb(156, 163, 175)
    private static let cChipOff = UIColor(red: 43.0 / 255.0, green: 47.0 / 255.0, blue: 56.0 / 255.0, alpha: 0.98)
    private static let cChipOn = rgb(54, 92, 245)

    private var activeTab = 0 // 0=ESP, 1=AIM, 2=TURBO, 3=MISC
    private let tabNames = ["ESP", "AIM", "TURBO", "MISC"]
    private var tabButtons: [UIButton] = []

    private let scroll = UIScrollView()
    private let content = UIStackView()
    private var excludeBox: UIStackView?
    private var bindButton: UIButton?

    private let bones = ["Head", "Neck", "Chest", "Pelvis", "L_Hand", "R_Hand", "L_Foot", "R_Foot"]
    private let boneIdx: [String: Int] = [
        "Head": 0, "Neck": 3, "Chest": 4, "Pelvis": 2,
        "L_Hand": 7, "R_Hand": 10, "L_Foot": 13, "R_Foot": 16,
    ]
    private let allBones = ["Head", "Spine3", "Pelvis", "Neck", "Spine2", "L_UpArm", "L_ForeArm", "L_Hand",
                            "R_UpArm", "R_ForeArm", "R_Hand", "L_Thigh", "L_Calf", "L_Foot", "R_Thigh", "R_Calf", "R_Foot"]

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = PanelView.cBg
        layer.cornerRadius = 14
        layer.borderWidth = 1.2
        layer.borderColor = PanelView.cCyan.withAlphaComponent(0.65).cgColor
        layer.shadowColor = PanelView.cCyan.cgColor
        layer.shadowOpacity = 0.25
        layer.shadowRadius = 10
        layer.shadowOffset = .zero

        // Header bar
        let header = UIView()
        header.translatesAutoresizingMaskIntoConstraints = false
        addSubview(header)

        let titleLbl = UILabel()
        titleLbl.text = "YORUR5R5 IOS"
        titleLbl.font = .systemFont(ofSize: 13.5, weight: .bold)
        titleLbl.textColor = PanelView.cBright
        titleLbl.translatesAutoresizingMaskIntoConstraints = false
        header.addSubview(titleLbl)

        let closeBtn = UIButton(type: .system)
        closeBtn.setTitle("✕", for: .normal)
        closeBtn.setTitleColor(PanelView.cMuted, for: .normal)
        closeBtn.titleLabel?.font = .systemFont(ofSize: 16, weight: .bold)
        closeBtn.translatesAutoresizingMaskIntoConstraints = false
        closeBtn.addAction(UIAction { [weak self] _ in self?.onClose?() }, for: .touchUpInside)
        header.addSubview(closeBtn)

        // Tab bar
        let tabBar = UIStackView()
        tabBar.axis = .horizontal
        tabBar.distribution = .fillEqually
        tabBar.spacing = 4
        tabBar.translatesAutoresizingMaskIntoConstraints = false
        addSubview(tabBar)

        for (i, nm) in tabNames.enumerated() {
            let b = UIButton(type: .system)
            b.setTitle(nm, for: .normal)
            b.titleLabel?.font = .systemFont(ofSize: 12, weight: .bold)
            b.layer.cornerRadius = 8
            b.layer.borderWidth = 1
            b.addAction(UIAction { [weak self] _ in
                self?.activeTab = i
                self?.updateTabStyles()
                self?.renderTab()
            }, for: .touchUpInside)
            tabButtons.append(b)
            tabBar.addArrangedSubview(b)
        }

        // Scroll body
        scroll.showsVerticalScrollIndicator = false
        scroll.backgroundColor = .clear
        scroll.translatesAutoresizingMaskIntoConstraints = false
        addSubview(scroll)

        content.axis = .vertical
        content.spacing = 10
        content.translatesAutoresizingMaskIntoConstraints = false
        scroll.addSubview(content)

        NSLayoutConstraint.activate([
            header.topAnchor.constraint(equalTo: topAnchor, constant: 10),
            header.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 12),
            header.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -10),
            header.heightAnchor.constraint(equalToConstant: 26),

            titleLbl.leadingAnchor.constraint(equalTo: header.leadingAnchor),
            titleLbl.centerYAnchor.constraint(equalTo: header.centerYAnchor),

            closeBtn.trailingAnchor.constraint(equalTo: header.trailingAnchor),
            closeBtn.centerYAnchor.constraint(equalTo: header.centerYAnchor),
            closeBtn.widthAnchor.constraint(equalToConstant: 30),

            tabBar.topAnchor.constraint(equalTo: header.bottomAnchor, constant: 8),
            tabBar.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 10),
            tabBar.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -10),
            tabBar.heightAnchor.constraint(equalToConstant: 32),

            scroll.topAnchor.constraint(equalTo: tabBar.bottomAnchor, constant: 8),
            scroll.leadingAnchor.constraint(equalTo: leadingAnchor),
            scroll.trailingAnchor.constraint(equalTo: trailingAnchor),
            scroll.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -8),

            content.topAnchor.constraint(equalTo: scroll.contentLayoutGuide.topAnchor, constant: 4),
            content.leadingAnchor.constraint(equalTo: scroll.contentLayoutGuide.leadingAnchor, constant: 10),
            content.trailingAnchor.constraint(equalTo: scroll.contentLayoutGuide.trailingAnchor, constant: -10),
            content.bottomAnchor.constraint(equalTo: scroll.contentLayoutGuide.bottomAnchor, constant: -8),
            content.widthAnchor.constraint(equalTo: scroll.frameLayoutGuide.widthAnchor, constant: -20),
        ])
        updateTabStyles()
    }

    required init?(coder: NSCoder) { fatalError() }

    private func updateTabStyles() {
        for (i, b) in tabButtons.enumerated() {
            let on = i == activeTab
            b.backgroundColor = on ? PanelView.cChipOn : PanelView.cChipOff
            b.setTitleColor(on ? .white : PanelView.cMuted, for: .normal)
            b.layer.borderColor = (on ? PanelView.cCyan : PanelView.cCyan.withAlphaComponent(0.22)).cgColor
        }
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
    private func smallLabel(_ text: String) -> UILabel {
        let l = UILabel()
        l.text = text
        l.font = .systemFont(ofSize: 12.5)
        l.textColor = PanelView.cMuted
        l.numberOfLines = 0
        return l
    }

    private func card(_ title: String) -> UIStackView {
        let s = UIStackView()
        s.axis = .vertical
        s.spacing = 8
        s.isLayoutMarginsRelativeArrangement = true
        s.layoutMargins = UIEdgeInsets(top: 10, left: 12, bottom: 12, right: 12)
        s.backgroundColor = PanelView.cCard
        s.layer.cornerRadius = 10
        s.layer.borderWidth = 1
        s.layer.borderColor = PanelView.cCyan.withAlphaComponent(0.28).cgColor
        let t = UILabel()
        t.text = title
        t.font = .systemFont(ofSize: 12.5, weight: .bold)
        t.textColor = PanelView.cCyan
        s.addArrangedSubview(t)
        content.addArrangedSubview(s)
        return s
    }

    private func addCheck(_ parent: UIStackView, key: String, label: String, def: Bool, onChange: @escaping () -> Void) {
        let row = UIStackView()
        row.axis = .horizontal
        row.spacing = 8
        row.alignment = .center
        let l = UILabel()
        l.text = label
        l.font = .systemFont(ofSize: 14)
        l.textColor = PanelView.cText
        l.numberOfLines = 0
        l.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        let sw = UISwitch()
        sw.isOn = Prefs.bool(key, def)
        sw.onTintColor = PanelView.cCyan
        sw.transform = CGAffineTransform(scaleX: 0.85, y: 0.85)
        sw.setContentHuggingPriority(.required, for: .horizontal)
        sw.addAction(UIAction { _ in
            Prefs.set(key, sw.isOn)
            onChange()
        }, for: .valueChanged)
        row.addArrangedSubview(l)
        row.addArrangedSubview(sw)
        parent.addArrangedSubview(row)
    }

    private func addSlider(_ parent: UIStackView, label: String, max: Int, min: Int, cur: Int,
                           onChange: @escaping (Int) -> Void, onDone: @escaping () -> Void,
                           fmt: @escaping (Int) -> String) {
        let lbl = smallLabel(label)
        let valLbl = UILabel()
        valLbl.text = fmt(cur)
        valLbl.font = .monospacedDigitSystemFont(ofSize: 12.5, weight: .semibold)
        valLbl.textColor = PanelView.cBright
        let row = UIStackView(arrangedSubviews: [lbl, valLbl])
        row.axis = .horizontal
        row.spacing = 8
        parent.addArrangedSubview(row)
        let s = UISlider()
        s.minimumValue = Float(min)
        s.maximumValue = Float(max)
        s.value = Float(Swift.max(min, Swift.min(max, cur)))
        s.minimumTrackTintColor = PanelView.cCyan
        s.maximumTrackTintColor = PanelView.cChipOff
        s.thumbTintColor = PanelView.cBright
        s.addAction(UIAction { _ in
            let v = Int(s.value.rounded())
            onChange(v)
            valLbl.text = fmt(v)
        }, for: .valueChanged)
        s.addAction(UIAction { _ in onDone() }, for: [.touchUpInside, .touchUpOutside, .touchCancel])
        parent.addArrangedSubview(s)
    }

    private func addChips(_ parent: UIStackView, label: String, items: [String], cur: String,
                          displays: [String]? = nil, onPick: @escaping (String) -> Void) {
        if !label.isEmpty { parent.addArrangedSubview(smallLabel(label)) }
        let row = UIStackView()
        row.axis = .horizontal
        row.spacing = 6
        let ds = displays ?? items
        var buttons: [UIButton] = []
        for (i, nm) in items.enumerated() {
            let btn = UIButton(type: .system)
            btn.setTitle(i < ds.count ? ds[i] : nm, for: .normal)
            btn.setTitleColor(.white, for: .normal)
            btn.titleLabel?.font = .systemFont(ofSize: 12.5, weight: .semibold)
            btn.contentEdgeInsets = UIEdgeInsets(top: 6, left: 12, bottom: 6, right: 12)
            btn.backgroundColor = nm == cur ? PanelView.cChipOn : PanelView.cChipOff
            btn.layer.cornerRadius = 8
            btn.layer.borderWidth = 1
            btn.layer.borderColor = (nm == cur ? PanelView.cCyan : PanelView.cCyan.withAlphaComponent(0.2)).cgColor
            btn.addAction(UIAction { _ in
                for (j, bb) in buttons.enumerated() {
                    let sel = items[j] == nm
                    bb.backgroundColor = sel ? PanelView.cChipOn : PanelView.cChipOff
                    bb.layer.borderColor = (sel ? PanelView.cCyan : PanelView.cCyan.withAlphaComponent(0.2)).cgColor
                }
                onPick(nm)
            }, for: .touchUpInside)
            buttons.append(btn)
            row.addArrangedSubview(btn)
        }
        parent.addArrangedSubview(row)
    }

    private func addDropdown(_ parent: UIStackView, label: String, items: [String], displays: [String],
                             curIdx: Int, onPick: @escaping (String) -> Void) {
        parent.addArrangedSubview(smallLabel(label))
        let btn = UIButton(type: .system)
        btn.setTitle(displays[max(0, min(curIdx, displays.count - 1))], for: .normal)
        btn.setTitleColor(PanelView.cText, for: .normal)
        btn.titleLabel?.font = .systemFont(ofSize: 13.5)
        btn.backgroundColor = PanelView.cChipOff
        btn.contentEdgeInsets = UIEdgeInsets(top: 8, left: 12, bottom: 8, right: 12)
        btn.layer.cornerRadius = 8
        btn.layer.borderWidth = 1
        btn.layer.borderColor = PanelView.cCyan.withAlphaComponent(0.28).cgColor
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
        parent.addArrangedSubview(btn)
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
        default: renderMisc()
        }
    }

    private func renderEsp() {
        let esp = card("ESP")
        addCheck(esp, key: "espOn", label: I18n.t("espOn"), def: true) { [weak self] in self?.onCfg?() }
        addCheck(esp, key: "box", label: I18n.t("box"), def: true) { [weak self] in self?.onCfg?() }
        addCheck(esp, key: "skeleton", label: I18n.t("skeleton"), def: true) { [weak self] in self?.onCfg?() }
        addCheck(esp, key: "name", label: I18n.t("name"), def: true) { [weak self] in self?.onCfg?() }
        addCheck(esp, key: "hp", label: I18n.t("hp"), def: true) { [weak self] in self?.onCfg?() }
        addCheck(esp, key: "showAlly", label: I18n.t("ally"), def: true) {}
        addSlider(esp, label: I18n.t("textSize"), max: 20, min: 10, cur: Prefs.int("textSize", 12),
                  onChange: { Prefs.set("textSize", $0) }, onDone: {}, fmt: { "\($0)pt" })

        let colCard = card("COLORS")
        let colorRow = UIStackView()
        colorRow.axis = .horizontal
        colorRow.spacing = 10
        colorRow.distribution = .fillEqually
        let defs: [(String, String, Int)] = [
            ("colorEnemy", I18n.t("enemy"), 0xFF4646),
            ("colorAlly", I18n.t("allyCol"), 0x78A0FF),
            ("colorSkel", I18n.t("skelCol"), 0xFFFFFF),
        ]
        for (k, lbl, def) in defs {
            let box = UIStackView()
            box.axis = .vertical
            box.alignment = .center
            box.spacing = 4
            let sw = UIButton(type: .custom)
            sw.backgroundColor = colorFromArgb(Prefs.int(k, def))
            sw.layer.cornerRadius = 8
            sw.layer.borderWidth = 1.2
            sw.layer.borderColor = PanelView.cCyan.withAlphaComponent(0.5).cgColor
            sw.widthAnchor.constraint(equalToConstant: 44).isActive = true
            sw.heightAnchor.constraint(equalToConstant: 26).isActive = true
            sw.addAction(UIAction { [weak self, weak sw] _ in
                guard let sw = sw else { return }
                self?.pickColor?(k, lbl, def, sw)
            }, for: .touchUpInside)
            box.addArrangedSubview(sw)
            box.addArrangedSubview(smallLabel(lbl))
            colorRow.addArrangedSubview(box)
        }
        colCard.addArrangedSubview(colorRow)
    }

    private func renderAim() {
        let aim = card("AIM")
        addCheck(aim, key: "aimOn", label: I18n.t("aimOn"), def: false) { [weak self] in self?.onCfg?() }
        addCheck(aim, key: "floatAimOn", label: "ปุ่มลอย AIM บนจอ", def: false) { [weak self] in self?.onFloatUpdate?() }
        addCheck(aim, key: "showFov", label: I18n.t("showFov"), def: false) {}
        addCheck(aim, key: "aimVisibleOnly", label: I18n.t("visOnly"), def: true) { [weak self] in self?.onCfg?() }
        addSlider(aim, label: I18n.t("fov"), max: 600, min: 30, cur: Prefs.int("aimFovPx", 240),
                  onChange: { Prefs.set("aimFovPx", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0)px" })
        addSlider(aim, label: I18n.t("smooth"), max: 20, min: 1, cur: Prefs.int("aimSmooth", 8),
                  onChange: { Prefs.set("aimSmooth", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0)" })

        let curHold = Prefs.string("aimHold", "always")
        let bindBtn = UIButton(type: .system)
        bindBtn.setTitle(bindLabelText(), for: .normal)
        bindBtn.setTitleColor(PanelView.cText, for: .normal)
        bindBtn.titleLabel?.font = .systemFont(ofSize: 13)
        bindBtn.backgroundColor = PanelView.cChipOff
        bindBtn.layer.cornerRadius = 8
        bindBtn.layer.borderWidth = 1
        bindBtn.layer.borderColor = PanelView.cCyan.withAlphaComponent(0.28).cgColor
        bindBtn.contentEdgeInsets = UIEdgeInsets(top: 8, left: 10, bottom: 8, right: 10)
        bindBtn.isHidden = curHold != "hold"
        bindBtn.addAction(UIAction { [weak self] _ in self?.onBindTap?() }, for: .touchUpInside)
        bindButton = bindBtn

        addChips(aim, label: I18n.t("actMode"), items: ["always", "hold"], cur: curHold,
                 displays: [I18n.t("always"), I18n.t("hold")]) { [weak self] v in
            Prefs.set("aimHold", v)
            bindBtn.isHidden = v != "hold"
            self?.onCfg?()
        }
        aim.addArrangedSubview(bindBtn)

        let curMode = Prefs.string("aimMode", "auto")
        let curBone = Prefs.string("aimBone", "0")
        let boneIdxNum = bones.firstIndex { String(boneIdx[$0] ?? 0) == curBone } ?? 0
        let modeItems = ["auto", "bone"]
        let modeDisplays = [I18n.t("auto"), I18n.t("bone")]
        addDropdown(aim, label: I18n.t("aimMode"), items: modeItems, displays: modeDisplays,
                    curIdx: curMode == "bone" ? 1 : 0) { [weak self] v in
            Prefs.set("aimMode", v)
            self?.excludeBox?.isHidden = v != "auto"
            self?.onCfg?()
        }
        let boneVals = bones.map { String(boneIdx[$0] ?? 0) }
        addDropdown(aim, label: I18n.t("targetBone"), items: boneVals, displays: bones, curIdx: boneIdxNum) { [weak self] v in
            Prefs.set("aimBone", v)
            self?.onCfg?()
        }

        let ebox = UIStackView()
        ebox.axis = .vertical
        ebox.spacing = 4
        ebox.isHidden = curMode != "auto"
        ebox.addArrangedSubview(smallLabel(I18n.t("exclude")))
        let sv = UIScrollView()
        sv.showsHorizontalScrollIndicator = false
        let exRow = UIStackView()
        exRow.axis = .horizontal
        exRow.spacing = 6
        exRow.translatesAutoresizingMaskIntoConstraints = false
        sv.addSubview(exRow)
        NSLayoutConstraint.activate([
            exRow.topAnchor.constraint(equalTo: sv.contentLayoutGuide.topAnchor),
            exRow.bottomAnchor.constraint(equalTo: sv.contentLayoutGuide.bottomAnchor),
            exRow.leadingAnchor.constraint(equalTo: sv.contentLayoutGuide.leadingAnchor),
            exRow.trailingAnchor.constraint(equalTo: sv.contentLayoutGuide.trailingAnchor),
            exRow.heightAnchor.constraint(equalTo: sv.frameLayoutGuide.heightAnchor),
            sv.heightAnchor.constraint(equalToConstant: 32),
        ])
        let curEx = Prefs.strings("aimExclude")
        for (idx, nm) in allBones.enumerated() {
            let key = String(idx)
            let btn = UIButton(type: .system)
            btn.setTitle(nm, for: .normal)
            btn.setTitleColor(.white, for: .normal)
            btn.titleLabel?.font = .systemFont(ofSize: 12)
            btn.contentEdgeInsets = UIEdgeInsets(top: 5, left: 9, bottom: 5, right: 9)
            btn.layer.cornerRadius = 6
            let on = curEx.contains(key)
            btn.backgroundColor = on ? rgb(200, 60, 75) : PanelView.cChipOff
            btn.addAction(UIAction { [weak self] _ in
                var set = Prefs.strings("aimExclude")
                if set.contains(key) { set.remove(key) } else { set.insert(key) }
                Prefs.setStrings("aimExclude", set)
                btn.backgroundColor = set.contains(key) ? rgb(200, 60, 75) : PanelView.cChipOff
                self?.onCfg?()
            }, for: .touchUpInside)
            exRow.addArrangedSubview(btn)
        }
        ebox.addArrangedSubview(sv)
        aim.addArrangedSubview(ebox)
        excludeBox = ebox
    }

    private func renderTurbo() {
        let assist = card("ASSIST · ปุ่มลอย")
        addCheck(assist, key: "fireSwapOn", label: "สับมีด-ยิง (ปุ่มลอย SWAP)", def: false) { [weak self] in
            self?.onFloatUpdate?()
            self?.onCfg?()
        }
        addChips(assist, label: "ปืนที่สับ", items: ["primary", "secondary"], cur: Prefs.string("fireGun", "primary"),
                 displays: ["ปืนหลัก", "ปืนรอง"]) { [weak self] v in
            Prefs.set("fireGun", v)
            self?.onCfg?()
        }
        addSlider(assist, label: "ดีเลย์ยิงหลังสับ", max: 500, min: -500, cur: Prefs.int("fireGunDelayMs", 100),
                  onChange: { Prefs.set("fireGunDelayMs", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0)ms" })
        addCheck(assist, key: "triggerOn", label: "ยิงอัตโนมัติ (ปุ่มลอย TRIG)", def: false) { [weak self] in
            self?.onFloatUpdate?()
            self?.onCfg?()
        }

        let turbo = card(I18n.t("turbo"))
        addCheck(turbo, key: "fastReloadOn", label: I18n.t("fastReload"), def: false) { [weak self] in self?.onCfg?() }
        addSlider(turbo, label: I18n.t("fastReloadLvl"), max: 90, min: 0, cur: Prefs.int("fastReloadLevel", 40),
                  onChange: { Prefs.set("fastReloadLevel", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0)%" })
        addCheck(turbo, key: "fastSwapOn", label: I18n.t("fastSwap"), def: false) { [weak self] in self?.onCfg?() }
        addSlider(turbo, label: I18n.t("fastSwapLvl"), max: 90, min: 0, cur: Prefs.int("fastSwapLevel", 60),
                  onChange: { Prefs.set("fastSwapLevel", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0)%" })
        addCheck(turbo, key: "noRecoilOn", label: I18n.t("noRecoil"), def: false) { [weak self] in self?.onCfg?() }
        addSlider(turbo, label: I18n.t("noRecoilLvl"), max: 100, min: 0, cur: Prefs.int("noRecoilLevel", 100),
                  onChange: { Prefs.set("noRecoilLevel", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0)%" })
        addCheck(turbo, key: "noSpreadOn", label: I18n.t("noSpread"), def: false) { [weak self] in self?.onCfg?() }
        addSlider(turbo, label: I18n.t("noSpreadLvl"), max: 100, min: 0, cur: Prefs.int("noSpreadLevel", 100),
                  onChange: { Prefs.set("noSpreadLevel", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0)%" })
    }

    private func renderMisc() {
        let lic = card(I18n.t("license"))
        let plan = Prefs.string("plan", "")
        let exp = Prefs.string("expires", "")
        let licLbl = UILabel()
        licLbl.text = "\(plan) · \(exp.isEmpty ? I18n.t("notlic") : exp)"
        licLbl.font = .systemFont(ofSize: 13.5, weight: .medium)
        licLbl.textColor = rgb(100, 240, 160)
        lic.addArrangedSubview(licLbl)
        addChips(lic, label: I18n.t("language"), items: ["th", "en"], cur: Prefs.string("lang", "th")) { [weak self] v in
            Prefs.set("lang", v)
            self?.render()
        }
        addCheck(lic, key: "showGuard", label: I18n.t("showGuard"), def: true) { [weak self] in self?.onGuardToggle?() }
        let editBtn = UIButton(type: .system)
        editBtn.setTitle("ตั้งค่าปุ่ม (ปิดแผงเพื่อลาก / ขนาด / ความใส)", for: .normal)
        editBtn.setTitleColor(.white, for: .normal)
        editBtn.titleLabel?.font = .systemFont(ofSize: 13, weight: .bold)
        editBtn.backgroundColor = PanelView.cChipOn
        editBtn.layer.cornerRadius = 8
        editBtn.contentEdgeInsets = UIEdgeInsets(top: 9, left: 10, bottom: 9, right: 10)
        editBtn.addAction(UIAction { [weak self] _ in self?.onStartEditButtons?() }, for: .touchUpInside)
        lic.addArrangedSubview(editBtn)

        let data = card(I18n.t("dataTitle"))
        let cleanBtn = UIButton(type: .system)
        cleanBtn.setTitle(I18n.t("cleanAll"), for: .normal)
        cleanBtn.setTitleColor(.white, for: .normal)
        cleanBtn.titleLabel?.font = .systemFont(ofSize: 13.5, weight: .semibold)
        cleanBtn.titleLabel?.numberOfLines = 0
        cleanBtn.titleLabel?.textAlignment = .center
        cleanBtn.backgroundColor = PanelView.cChipOn
        cleanBtn.layer.cornerRadius = 8
        cleanBtn.layer.borderWidth = 1
        cleanBtn.layer.borderColor = PanelView.cCyan.cgColor
        cleanBtn.contentEdgeInsets = UIEdgeInsets(top: 10, left: 10, bottom: 10, right: 10)
        cleanBtn.addAction(UIAction { [weak self] _ in self?.onCleanAll?() }, for: .touchUpInside)
        data.addArrangedSubview(cleanBtn)
    }
}

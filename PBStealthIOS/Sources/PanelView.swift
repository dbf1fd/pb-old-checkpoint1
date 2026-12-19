import UIKit

// Settings panel (port of the Android buildPanel/panel content). Same pref keys as Android.
final class PanelView: UIScrollView {
    var onCfg: (() -> Void)?
    var onGuardToggle: (() -> Void)?
    var onCleanAll: (() -> Void)?
    var onBindTap: (() -> Void)?
    var pickColor: ((String, String, Int, UIButton) -> Void)?
    weak var host: UIViewController?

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
        showsVerticalScrollIndicator = false
        backgroundColor = .clear
        content.axis = .vertical
        content.spacing = 10
        content.translatesAutoresizingMaskIntoConstraints = false
        addSubview(content)
        NSLayoutConstraint.activate([
            content.topAnchor.constraint(equalTo: contentLayoutGuide.topAnchor, constant: 6),
            content.leadingAnchor.constraint(equalTo: contentLayoutGuide.leadingAnchor, constant: 6),
            content.trailingAnchor.constraint(equalTo: contentLayoutGuide.trailingAnchor, constant: -6),
            content.bottomAnchor.constraint(equalTo: contentLayoutGuide.bottomAnchor, constant: -6),
            content.widthAnchor.constraint(equalTo: frameLayoutGuide.widthAnchor, constant: -12),
        ])
    }

    required init?(coder: NSCoder) { fatalError() }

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
        l.font = .systemFont(ofSize: 13)
        l.textColor = rgb(200, 210, 230)
        l.numberOfLines = 0
        return l
    }

    private func card(_ title: String) -> UIStackView {
        let s = UIStackView()
        s.axis = .vertical
        s.spacing = 6
        s.isLayoutMarginsRelativeArrangement = true
        s.layoutMargins = UIEdgeInsets(top: 12, left: 14, bottom: 14, right: 14)
        s.backgroundColor = UIColor(red: 22.0 / 255.0, green: 26.0 / 255.0, blue: 36.0 / 255.0, alpha: 0.95)
        s.layer.cornerRadius = 12
        s.layer.borderWidth = 1
        s.layer.borderColor = UIColor(red: 140.0 / 255.0, green: 200.0 / 255.0, blue: 255.0 / 255.0, alpha: 0.35).cgColor
        let t = UILabel()
        t.text = title
        t.font = .systemFont(ofSize: 14)
        t.textColor = rgb(140, 200, 255)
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
        l.font = .systemFont(ofSize: 15)
        l.textColor = .white
        l.numberOfLines = 0
        l.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        let sw = UISwitch()
        sw.isOn = Prefs.bool(key, def)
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
        valLbl.font = .systemFont(ofSize: 13)
        valLbl.textColor = rgb(140, 200, 255)
        let row = UIStackView(arrangedSubviews: [lbl, valLbl])
        row.axis = .horizontal
        row.spacing = 8
        parent.addArrangedSubview(row)
        let s = UISlider()
        s.minimumValue = Float(min)
        s.maximumValue = Float(max)
        s.value = Float(Swift.max(min, Swift.min(max, cur)))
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
            btn.titleLabel?.font = .systemFont(ofSize: 13)
            btn.contentEdgeInsets = UIEdgeInsets(top: 6, left: 12, bottom: 6, right: 12)
            btn.backgroundColor = nm == cur ? rgb(60, 120, 220) : rgb(45, 50, 64)
            btn.layer.cornerRadius = 8
            btn.addAction(UIAction { _ in
                for (j, bb) in buttons.enumerated() {
                    bb.backgroundColor = items[j] == nm ? rgb(60, 120, 220) : rgb(45, 50, 64)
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
        btn.setTitleColor(.white, for: .normal)
        btn.titleLabel?.font = .systemFont(ofSize: 14)
        btn.backgroundColor = rgb(45, 50, 64)
        btn.contentEdgeInsets = UIEdgeInsets(top: 8, left: 12, bottom: 8, right: 12)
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
        parent.addArrangedSubview(btn)
    }

    // ---- panel content (re-rendered on language change) ----
    func render() {
        content.arrangedSubviews.forEach { $0.removeFromSuperview() }
        bindButton = nil
        excludeBox = nil

        // License + Language card
        let lic = card(I18n.t("license"))
        let plan = Prefs.string("plan", "")
        let exp = Prefs.string("expires", "")
        let licLbl = UILabel()
        licLbl.text = "\(plan) · \(exp.isEmpty ? I18n.t("notlic") : exp)"
        licLbl.font = .systemFont(ofSize: 14)
        licLbl.textColor = rgb(140, 220, 160)
        lic.addArrangedSubview(licLbl)
        addChips(lic, label: I18n.t("language"), items: ["th", "en"], cur: Prefs.string("lang", "th")) { [weak self] v in
            Prefs.set("lang", v)
            self?.render()
        }

        // ESP card
        let esp = card(I18n.t("esp"))
        for (k, l) in [("espOn", I18n.t("espOn")), ("box", I18n.t("box")), ("skeleton", I18n.t("skeleton")),
                       ("name", I18n.t("name")), ("hp", I18n.t("hpBar"))] {
            addCheck(esp, key: k, label: l, def: true) { [weak self] in self?.onCfg?() }
        }

        // Appearance card
        let look = card(I18n.t("appearance"))
        addCheck(look, key: "showAlly", label: I18n.t("showAlly"), def: true) {}
        addCheck(look, key: "showHud", label: I18n.t("showHud"), def: true) {}
        addCheck(look, key: "showGuard", label: I18n.t("showGuard"), def: true) { [weak self] in self?.onGuardToggle?() }
        addSlider(look, label: I18n.t("textSize"), max: 40, min: 14, cur: Prefs.int("textSize", 24),
                  onChange: { Prefs.set("textSize", $0) }, onDone: {}, fmt: { "\($0)" })
        look.addArrangedSubview(smallLabel(I18n.t("colors")))
        let crow = UIStackView()
        crow.axis = .horizontal
        crow.spacing = 8
        for (key, label, def) in [("colorEnemy", I18n.t("cEnemy"), 0xFFFF4646),
                                  ("colorAlly", I18n.t("cAlly"), 0xFF78A0FF),
                                  ("colorSkel", I18n.t("cSkel"), 0xFFFFFFFF)] {
            let c = Prefs.int(key, def)
            let sw = UIButton(type: .system)
            sw.setTitle(label, for: .normal)
            sw.setTitleColor(.black, for: .normal)
            sw.titleLabel?.font = .systemFont(ofSize: 12)
            sw.contentEdgeInsets = UIEdgeInsets(top: 8, left: 10, bottom: 8, right: 10)
            sw.backgroundColor = colorFromArgb(c)
            sw.layer.cornerRadius = 8
            sw.addAction(UIAction { [weak self] _ in
                self?.pickColor?(key, label, def, sw)
            }, for: .touchUpInside)
            crow.addArrangedSubview(sw)
        }
        look.addArrangedSubview(crow)

        // Aim card
        let aim = card(I18n.t("aim"))
        addCheck(aim, key: "aimOn", label: I18n.t("aimOn"), def: false) { [weak self] in self?.onCfg?() }
        let curMode = Prefs.string("aimMode", "auto")
        let lockVals = ["auto"] + bones.map { String(boneIdx[$0] ?? 0) }
        let lockShown = [I18n.t("aimLockAuto")] + bones
        let lockSelRaw = curMode == "bone" ? (lockVals.firstIndex(of: Prefs.string("aimBone", "0")) ?? 0) : 0
        addDropdown(aim, label: I18n.t("aimMode"), items: lockVals, displays: lockShown,
                    curIdx: lockSelRaw < 0 ? 0 : lockSelRaw) { [weak self] v in
            if v == "auto" {
                Prefs.set("aimMode", "auto")
            } else {
                Prefs.set("aimMode", "bone")
                Prefs.set("aimBone", v)
            }
            self?.excludeBox?.isHidden = v != "auto"
            self?.onCfg?()
        }
        addChips(aim, label: I18n.t("aimHold"), items: ["always", "fire", "key"],
                 cur: Prefs.string("aimHold", "always"),
                 displays: [I18n.t("holdAlways"), I18n.t("holdFire"), I18n.t("holdKey2")]) { [weak self] it in
            Prefs.set("aimHold", it)
            self?.bindButton?.isHidden = it != "key"
            self?.onCfg?()
        }
        let bind = UIButton(type: .system)
        bind.setTitle(bindLabelText(), for: .normal)
        bind.setTitleColor(.white, for: .normal)
        bind.titleLabel?.font = .systemFont(ofSize: 13)
        bind.backgroundColor = rgb(45, 50, 64)
        bind.layer.cornerRadius = 8
        bind.contentEdgeInsets = UIEdgeInsets(top: 8, left: 12, bottom: 8, right: 12)
        bind.isHidden = Prefs.string("aimHold", "always") != "key"
        bind.addAction(UIAction { [weak self] _ in self?.onBindTap?() }, for: .touchUpInside)
        bindButton = bind
        aim.addArrangedSubview(bind)
        addSlider(aim, label: I18n.t("fov"), max: 500, min: 0, cur: Prefs.int("aimFovPx", 240),
                  onChange: { Prefs.set("aimFovPx", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0) px" })
        addSlider(aim, label: I18n.t("speed"), max: 20, min: 1, cur: Prefs.int("aimSmooth", 8),
                  onChange: { Prefs.set("aimSmooth", $0) }, onDone: { [weak self] in self?.onCfg?() },
                  fmt: { "\($0)" })
        addCheck(aim, key: "showFov", label: I18n.t("showFov"), def: false) {}
        addCheck(aim, key: "aimVisibleOnly", label: I18n.t("noWall"), def: true) { [weak self] in self?.onCfg?() }

        // Exclude bones (Auto mode only)
        let exclSet = Prefs.strings("aimExclude")
        let ebox = UIStackView()
        ebox.axis = .vertical
        ebox.spacing = 4
        ebox.isHidden = curMode != "auto"
        ebox.addArrangedSubview(smallLabel(I18n.t("excl")))
        let sv = UIScrollView()
        sv.showsHorizontalScrollIndicator = false
        sv.heightAnchor.constraint(equalToConstant: 36).isActive = true
        let exRow = UIStackView()
        exRow.axis = .horizontal
        exRow.spacing = 6
        exRow.translatesAutoresizingMaskIntoConstraints = false
        sv.addSubview(exRow)
        NSLayoutConstraint.activate([
            exRow.topAnchor.constraint(equalTo: sv.contentLayoutGuide.topAnchor),
            exRow.leadingAnchor.constraint(equalTo: sv.contentLayoutGuide.leadingAnchor),
            exRow.trailingAnchor.constraint(equalTo: sv.contentLayoutGuide.trailingAnchor),
            exRow.bottomAnchor.constraint(equalTo: sv.contentLayoutGuide.bottomAnchor),
            exRow.heightAnchor.constraint(equalTo: sv.frameLayoutGuide.heightAnchor),
        ])
        for (i, nm) in allBones.enumerated() {
            let btn = UIButton(type: .system)
            btn.setTitle(nm, for: .normal)
            btn.setTitleColor(.white, for: .normal)
            btn.titleLabel?.font = .systemFont(ofSize: 12)
            btn.contentEdgeInsets = UIEdgeInsets(top: 6, left: 10, bottom: 6, right: 10)
            btn.layer.cornerRadius = 8
            let s = String(i)
            let selected = exclSet.contains(s)
            btn.backgroundColor = selected ? rgb(180, 60, 60) : rgb(45, 50, 64)
            btn.addAction(UIAction { [weak self] _ in
                var cur = Prefs.strings("aimExclude")
                if cur.contains(s) {
                    cur.remove(s)
                    btn.backgroundColor = rgb(45, 50, 64)
                } else {
                    cur.insert(s)
                    btn.backgroundColor = rgb(180, 60, 60)
                }
                Prefs.set("aimExclude", Array(cur))
                self?.onCfg?()
            }, for: .touchUpInside)
            exRow.addArrangedSubview(btn)
        }
        ebox.addArrangedSubview(sv)
        aim.addArrangedSubview(ebox)
        excludeBox = ebox

        // TURBO / RECOIL / SPREAD card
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

        // DATA / 1-click cleanup card (matches Android v1.5.0 / PC CLEANUP tools card)
        let data = card(I18n.t("dataTitle"))
        let cleanBtn = UIButton(type: .system)
        cleanBtn.setTitle(I18n.t("cleanAll"), for: .normal)
        cleanBtn.setTitleColor(.white, for: .normal)
        cleanBtn.titleLabel?.font = .systemFont(ofSize: 14)
        cleanBtn.titleLabel?.numberOfLines = 0
        cleanBtn.titleLabel?.textAlignment = .center
        cleanBtn.backgroundColor = rgb(37, 99, 235)
        cleanBtn.layer.cornerRadius = 8
        cleanBtn.contentEdgeInsets = UIEdgeInsets(top: 10, left: 10, bottom: 10, right: 10)
        cleanBtn.addAction(UIAction { [weak self] _ in self?.onCleanAll?() }, for: .touchUpInside)
        data.addArrangedSubview(cleanBtn)
        let cleanDesc = smallLabel(I18n.t("cleanDesc"))
        cleanDesc.font = .systemFont(ofSize: 12)
        cleanDesc.textColor = rgb(200, 210, 230)
        data.addArrangedSubview(cleanDesc)
    }
}

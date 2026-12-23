import UIKit

// RGB color picker dialog (same role as the Android AlertDialog in pickColor).
final class ColorPickerVC: UIViewController {
    private let prefKey: String
    private let titleText: String
    private let onSave: (Int) -> Void
    private var r: Int
    private var g: Int
    private var b: Int
    private let preview = UIView()

    init(key: String, title: String, def: Int, onSave: @escaping (Int) -> Void) {
        self.prefKey = key
        self.titleText = title
        self.onSave = onSave
        let cur = Prefs.int(key, def)
        self.r = (cur >> 16) & 0xFF
        self.g = (cur >> 8) & 0xFF
        self.b = cur & 0xFF
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { fatalError() }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(white: 0, alpha: 0.65)

        let card = UIStackView()
        card.axis = .vertical
        card.spacing = 10
        card.isLayoutMarginsRelativeArrangement = true
        card.layoutMargins = UIEdgeInsets(top: 16, left: 16, bottom: 16, right: 16)
        card.backgroundColor = rgb(22, 26, 36)
        card.layer.cornerRadius = 12
        card.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(card)
        NSLayoutConstraint.activate([
            card.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            card.centerYAnchor.constraint(equalTo: view.centerYAnchor),
            card.widthAnchor.constraint(equalToConstant: 340),
        ])

        let title = UILabel()
        title.text = titleText
        title.font = .systemFont(ofSize: 16)
        title.textColor = .white
        card.addArrangedSubview(title)

        preview.backgroundColor = rgb(r, g, b)
        preview.heightAnchor.constraint(equalToConstant: 48).isActive = true
        card.addArrangedSubview(preview)

        for (i, name) in ["แดง", "เขียว", "น้ำเงิน"].enumerated() {
            let lbl = UILabel()
            lbl.text = name
            lbl.font = .systemFont(ofSize: 13)
            lbl.textColor = .white
            card.addArrangedSubview(lbl)
            let s = UISlider()
            s.minimumValue = 0
            s.maximumValue = 255
            s.value = Float([r, g, b][i])
            s.tag = i
            s.addAction(UIAction { [weak self] _ in
                guard let self = self else { return }
                let v = Int(s.value.rounded())
                if i == 0 { self.r = v } else if i == 1 { self.g = v } else { self.b = v }
                self.preview.backgroundColor = rgb(self.r, self.g, self.b)
            }, for: .valueChanged)
            card.addArrangedSubview(s)
        }

        let row = UIStackView()
        row.axis = .horizontal
        row.spacing = 10
        row.distribution = .fillEqually
        let ok = UIButton(type: .system)
        ok.setTitle(I18n.t("ok"), for: .normal)
        ok.setTitleColor(.white, for: .normal)
        ok.backgroundColor = rgb(60, 120, 220)
        ok.layer.cornerRadius = 8
        ok.addAction(UIAction { [weak self] _ in
            guard let self = self else { return }
            let c = (0xFF << 24) | (self.r << 16) | (self.g << 8) | self.b
            self.onSave(c)
            self.dismiss(animated: true)
        }, for: .touchUpInside)
        let close = UIButton(type: .system)
        close.setTitle(I18n.t("close"), for: .normal)
        close.setTitleColor(.white, for: .normal)
        close.backgroundColor = rgb(45, 50, 64)
        close.layer.cornerRadius = 8
        close.addAction(UIAction { [weak self] _ in self?.dismiss(animated: true) }, for: .touchUpInside)
        row.addArrangedSubview(ok)
        row.addArrangedSubview(close)
        card.addArrangedSubview(row)
    }
}

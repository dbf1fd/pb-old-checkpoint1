import UIKit

// Native ESP overlay ported from Android PBStealthGecko EspOverlayView.java.
// Consumes probeMain JSON directly (60-90 Hz, no 30fps throttle).
// Draws proportional Android-style box, 16-bone thin skeleton, HP bar, name + distance, and FOV circle.
//
// Perf design (v1.8.2):
//   - JSON parse + bone unpack happen on a serial background queue. While a parse is in
//     flight the arriving frame is dropped instead of queued, so backlog cannot grow.
//   - There is no draw(_:). Geometry is GPU-composited CAShapeLayer paths and labels are a
//     reused view pool, so the full-screen Retina backing store is never re-rasterized.
//   - One CADisplayLink rebuilds at most once per displayed frame, on VSync.
final class EspOverlayView: UIView {
    private static let BONE_COUNT = 16
    private static let MAX_LABELS = 32
    private static let HP_FILL = 0x44FF66
    private static let HP_BG = 0x000000

    // Indices match BONE_GROUPS in background.js.
    private static let SKELETON_EDGES: [(Int, Int)] = [
        (0, 1), (1, 2), (2, 3),
        (2, 4), (4, 5), (5, 6),
        (2, 7), (7, 8), (8, 9),
        (3, 10), (10, 11), (11, 12),
        (3, 13), (13, 14), (14, 15),
    ]

    private struct Player {
        let name: String
        let team: Int
        let hp: Int
        let maxHp: Int
        let visible: Bool
        let fx: CGFloat
        let fy: CGFloat
        let hx: CGFloat
        let hy: CGFloat
        let dist: CGFloat
        let bx: [CGFloat]
        let by: [CGFloat]
        let hasBone: [Bool]
    }

    private struct Snap {
        let w: CGFloat
        let h: CGFloat
        let myTeam: Int
        let players: [Player]
    }

    private static func parseBones(_ packed: String) -> ([CGFloat], [CGFloat], [Bool]) {
        var bx = [CGFloat](repeating: 0, count: BONE_COUNT)
        var by = [CGFloat](repeating: 0, count: BONE_COUNT)
        var has = [Bool](repeating: false, count: BONE_COUNT)
        if packed.isEmpty { return (bx, by, has) }
        let parts = packed.split(separator: ";", omittingEmptySubsequences: false)
        let lim = min(parts.count, BONE_COUNT)
        for k in 0..<lim {
            let p = parts[k]
            if p.isEmpty { continue }
            let xy = p.split(separator: ",", omittingEmptySubsequences: false)
            if xy.count == 2, let x = Double(xy[0]), let y = Double(xy[1]), x.isFinite, y.isFinite {
                bx[k] = CGFloat(x)
                by[k] = CGFloat(y)
                has[k] = true
            }
        }
        return (bx, by, has)
    }

    // Pure function of obj; runs on parseQ, never touches instance state.
    private static func parseJson(_ obj: [String: Any]) -> Snap? {
        guard (obj["ok"] as? Bool) == true else { return nil }
        let w = CGFloat((obj["w"] as? NSNumber)?.doubleValue ?? 0)
        let h = CGFloat((obj["h"] as? NSNumber)?.doubleValue ?? 0)
        guard w > 1, h > 1 else { return nil }
        var myTeam = -1
        if let me = obj["me"] as? [String: Any], let t = me["t"] as? NSNumber {
            myTeam = t.intValue
        }
        var players: [Player] = []
        if let arr = obj["players"] as? [[String: Any]] {
            players.reserveCapacity(arr.count)
            for p in arr {
                let alive = (p["al"] as? Bool) ?? true
                if !alive { continue }
                guard let fxN = p["fx"] as? NSNumber, let fyN = p["fy"] as? NSNumber,
                      let hxN = p["hx"] as? NSNumber, let hyN = p["hy"] as? NSNumber else { continue }
                let fx = CGFloat(fxN.doubleValue), fy = CGFloat(fyN.doubleValue)
                let hx = CGFloat(hxN.doubleValue), hy = CGFloat(hyN.doubleValue)
                guard fx.isFinite && fy.isFinite && hx.isFinite && hy.isFinite else { continue }
                let name = (p["n"] as? String) ?? ""
                let team = (p["t"] as? NSNumber)?.intValue ?? -1
                let hp = (p["hp"] as? NSNumber)?.intValue ?? -1
                let maxHp = (p["mx"] as? NSNumber)?.intValue ?? 100
                let vis = (p["vis"] as? Bool) ?? false
                let dist = CGFloat((p["d"] as? NSNumber)?.doubleValue ?? 0)
                let (bx, by, has) = parseBones((p["bn"] as? String) ?? "")
                players.append(Player(name: name, team: team, hp: hp, maxHp: maxHp > 0 ? maxHp : 100,
                                      visible: vis, fx: fx, fy: fy, hx: hx, hy: hy, dist: dist,
                                      bx: bx, by: by, hasBone: has))
            }
        }
        return Snap(w: w, h: h, myTeam: myTeam, players: players)
    }

    // draw toggles, cached from prefs
    private var pEspOn = true
    private var pBox = true
    private var pSkel = true
    private var pName = true
    private var pHp = true
    private var pAlly = true
    private var pAimOn = false
    private var pShowFov = false
    private var pTextSize: CGFloat = 12
    private var pFovDegMode = false
    private var pFovDeg: CGFloat = 18
    private var pFovPx: CGFloat = 140
    // Raw 0xRRGGBB prefs: layer cache keys need the integer, not the UIColor.
    private var pCEnemy = 0xFF4646
    private var pCAlly = 0x78A0FF
    private var pCSkel = 0xFFFFFF

    private var snap: Snap?

    // MARK: - parse pipeline
    private let parseQ = DispatchQueue(label: "pb-overlay-parse", qos: .userInteractive)
    // Both flags below are main-thread only (WebKit delivers script messages on main).
    private var parsing = false
    private var dirty = false

    // MARK: - render pipeline
    private var link: CADisplayLink?
    private var shapeLayers: [String: CAShapeLayer] = [:]
    private var labelViews: [UILabel] = []
    private let fovLayer = CAShapeLayer()
    private var fovKey = ""
    private var labelFont = UIFont.boldSystemFont(ofSize: 12)

    // CADisplayLink retains its target, so the link talks to a weak proxy instead of self.
    private final class TickProxy: NSObject {
        weak var view: EspOverlayView?
        @objc func fire() { view?.rebuild() }
    }
    private let tickProxy = TickProxy()

    override init(frame: CGRect) {
        super.init(frame: frame)
        isOpaque = false
        backgroundColor = .clear
        isUserInteractionEnabled = false
        wantsLayer = true
        layer.isOpaque = false
        layer.addSublayer(fovLayer)
        fovLayer.fillColor = UIColor.clear.cgColor
        fovLayer.lineCap = .round
        tickProxy.view = self
        loadPrefs()
        NotificationCenter.default.addObserver(self, selector: #selector(prefsChanged),
                                               name: UserDefaults.didChangeNotification, object: nil)
    }

    required init?(coder: NSCoder) { fatalError() }

    deinit {
        link?.invalidate()
        NotificationCenter.default.removeObserver(self)
    }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        if window == nil {
            link?.invalidate()
            link = nil
            return
        }
        guard link == nil else { return }
        let l = CADisplayLink(target: tickProxy, selector: #selector(TickProxy.fire))
        if #available(iOS 15.0, *) {
            // No cap here: probe cadence is now vsync-aligned in the page, so the overlay should
            // be allowed to tick at whatever rate the panel actually runs (60 / 90 / 120).
            l.preferredFrameRateRange = CAFrameRateRange(minimum: 60, maximum: 120, preferred: 120)
        } else {
            l.preferredFramesPerSecond = 90
        }
        // .common, not .default: ESP must keep updating while a finger drags a float button.
        l.add(to: .main, forMode: .common)
        link = l
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        fovKey = ""        // radius is derived from bounds
        dirty = true
    }

    @objc private func prefsChanged() {
        loadPrefs()
        dirty = true
    }

    private func loadPrefs() {
        pEspOn = Prefs.bool("espOn", true)
        pBox = Prefs.bool("box", true)
        pSkel = Prefs.bool("skeleton", true)
        pName = Prefs.bool("name", true)
        pHp = Prefs.bool("hp", true)
        pAlly = Prefs.bool("showAlly", true)
        pAimOn = Prefs.bool("aimOn", false)
        pShowFov = Prefs.bool("showFov", false)
        let ts = CGFloat(max(10, min(20, Prefs.int("textSize", 12))))
        if ts != pTextSize {
            pTextSize = ts
            labelFont = UIFont.boldSystemFont(ofSize: ts)
        }
        pFovDegMode = Prefs.bool("aimFovDegMode", false)
        pFovDeg = CGFloat(Prefs.int("aimFovDeg", 18))
        pFovPx = CGFloat(Prefs.int("aimFovPx", 140))
        pCEnemy = Prefs.int("colorEnemy", 0xFF4646)
        pCAlly = Prefs.int("colorAlly", 0x78A0FF)
        pCSkel = Prefs.int("colorSkel", 0xFFFFFF)
    }

    func update(_ text: String) {
        if text.isEmpty {
            // Main-thread-only flags, so hop even though the bridge already calls on main.
            DispatchQueue.main.async { [weak self] in
                self?.snap = nil
                self?.dirty = true
            }
        }
    }

    func updateJson(_ obj: [String: Any]) {
        guard !parsing else { return }
        parsing = true
        parseQ.async { [weak self] in
            let s = EspOverlayView.parseJson(obj)
            DispatchQueue.main.async {
                guard let self = self else { return }
                self.parsing = false
                self.snap = s
                self.dirty = true
            }
        }
    }

    // MARK: - geometry builder

    private struct Spec {
        let argb: Int
        let alpha: CGFloat
        let width: CGFloat
        let fill: Bool
    }

    private struct Label {
        let text: String
        let x: CGFloat
        let y: CGFloat
        let argb: Int
        let alpha: CGFloat
    }

    // One layer per (kind, color, alpha, width). Boxes/skeleton/HP bars of the same style
    // share a path, so a match costs a handful of layers instead of one per player.
    private struct Builder {
        var paths: [String: CGMutablePath] = [:]
        var specs: [String: Spec] = [:]

        mutating func path(_ kind: String, _ argb: Int, _ alpha: CGFloat, _ width: CGFloat,
                           fill: Bool = false) -> CGMutablePath {
            let k = "\(kind)|\(argb)|\(Int(alpha * 255))|\(Int(width * 10))|\(fill ? 1 : 0)"
            if let m = paths[k] { return m }
            specs[k] = Spec(argb: argb, alpha: alpha, width: width, fill: fill)
            let m = CGMutablePath()
            paths[k] = m
            return m
        }
    }

    // MARK: - rebuild (at most once per displayed frame)

    private func rebuild() {
        guard dirty else { return }
        dirty = false

        var b = Builder()
        var labels: [Label] = []
        let w = bounds.width, h = bounds.height
        let hidden = isHidden || window == nil
        if !hidden, pEspOn, w > 0, h > 0, let s = snap, s.w > 1, s.h > 1 {
            collect(s, w: w, h: h, &b, &labels)
        }

        CATransaction.begin()
        CATransaction.setDisableActions(true)
        for (k, spec) in b.specs {
            let sl = shapeLayer(for: k)
            let color = colorFromArgb(spec.argb).withAlphaComponent(spec.alpha)
            sl.strokeColor = spec.fill ? UIColor.clear.cgColor : color.cgColor
            sl.fillColor = spec.fill ? color.cgColor : UIColor.clear.cgColor
            sl.lineWidth = spec.width
            sl.path = b.paths[k]
        }
        for (k, stale) in shapeLayers where b.specs[k] == nil {
            stale.path = nil
        }
        if shapeLayers.count > 32 { pruneLayers(keeping: b.specs) }
        applyLabels(labels, width: w)
        applyFov(w: w, h: h)
        CATransaction.commit()
    }

    private func pruneLayers(keeping live: [String: Spec]) {
        for (k, layer) in shapeLayers where live[k] == nil {
            layer.removeFromSuperlayer()
            shapeLayers.removeValue(forKey: k)
        }
    }

    private func collect(_ s: Snap, w: CGFloat, h: CGFloat,
                         _ b: inout Builder, _ labels: inout [Label]) {
        let sx = w / s.w
        let sy = h / s.h

        for p in s.players {
            let enemy = s.myTeam < 0 || p.team < 0 || p.team != s.myTeam
            if !enemy && !pAlly { continue }

            let alpha: CGFloat = p.visible ? 1.0 : 0.42
            let base = enemy ? pCEnemy : pCAlly

            // Skeleton (16-bone Android layout, thin 1.0pt lines)
            if pSkel {
                let skel = b.path("skel", pCSkel, alpha, 1.0)
                for (a, e) in EspOverlayView.SKELETON_EDGES {
                    if p.hasBone[a] && p.hasBone[e] {
                        let x1 = p.bx[a] * sx, y1 = p.by[a] * sy
                        let x2 = p.bx[e] * sx, y2 = p.by[e] * sy
                        if abs(x1 - x2) <= w * 0.45 && abs(y1 - y2) <= h * 0.45 {
                            skel.move(to: CGPoint(x: x1, y: y1))
                            skel.addLine(to: CGPoint(x: x2, y: y2))
                        }
                    }
                }
            }

            // Android-style proportional ESP box centered on (fx + hx)/2
            let top = min(p.fy * sy, p.hy * sy)
            let bottom = max(p.fy * sy, p.hy * sy)
            let boxH = max(bottom - top, 10)
            let boxW = max(boxH * 0.45, 10)
            if boxH > h * 0.92 || boxW > w * 0.92 { continue }
            let left = (p.fx + p.hx) * 0.5 * sx - boxW * 0.5

            if pBox {
                b.path("box", base, alpha, 1.2).addRect(CGRect(x: left, y: top, width: boxW, height: boxH))
            }

            // Android-style HP bar (left of box)
            if pHp && p.hp >= 0 && p.maxHp > 0 {
                let ratio = max(0, min(1, CGFloat(p.hp) / CGFloat(p.maxHp)))
                let barW: CGFloat = 3.2
                let barX = left - 5
                b.path("hpBg", EspOverlayView.HP_BG, min(1, alpha * 0.7), 0, fill: true)
                    .addRect(CGRect(x: barX, y: top, width: barW, height: boxH))
                b.path("hp", EspOverlayView.HP_FILL, min(1, alpha + 0.08), 0, fill: true)
                    .addRect(CGRect(x: barX, y: top + boxH * (1 - ratio), width: barW, height: boxH * ratio))
            }

            // Android-style Name + Distance label
            if pName, labels.count < EspOverlayView.MAX_LABELS {
                var label = p.name
                if p.dist > 0 {
                    let dStr = "\(Int(p.dist.rounded()))m"
                    label = label.isEmpty ? dStr : "\(label)  \(dStr)"
                }
                if !label.isEmpty {
                    let ly = max(4, top - labelFont.lineHeight - 3)
                    labels.append(Label(text: label, x: left, y: ly, argb: base, alpha: alpha))
                }
            }
        }
    }

    private func shapeLayer(for key: String) -> CAShapeLayer {
        if let l = shapeLayers[key] { return l }
        let l = CAShapeLayer()
        l.lineCap = .round
        l.lineJoin = .round
        shapeLayers[key] = l
        layer.insertSublayer(l, above: fovLayer)
        return l
    }

    private func applyLabels(_ labels: [Label], width: CGFloat) {
        while labelViews.count < labels.count {
            let l = UILabel()
            l.numberOfLines = 1
            l.font = labelFont
            l.backgroundColor = .clear
            labelViews.append(l)
            addSubview(l)
        }
        for (i, l) in labelViews.enumerated() {
            guard i < labels.count else {
                if !l.isHidden { l.isHidden = true }
                if l.text != nil { l.text = nil }
                continue
            }
            let d = labels[i]
            if l.isHidden { l.isHidden = false }
            if l.font != labelFont { l.font = labelFont }
            if l.text != d.text { l.text = d.text }
            let color = colorFromArgb(d.argb).withAlphaComponent(d.alpha)
            if l.textColor != color { l.textColor = color }
            let w = max(24, min(width - d.x, 200))
            let frame = CGRect(x: d.x, y: d.y, width: w, height: l.font.lineHeight + 2)
            if l.frame != frame { l.frame = frame }
        }
    }

    // FOV radius only changes with prefs or size, so its path is keyed and reused.
    private func applyFov(w: CGFloat, h: CGFloat) {
        guard pAimOn && pShowFov, w > 0, h > 0 else {
            if !fovKey.isEmpty {
                fovLayer.path = nil
                fovKey = ""
            }
            return
        }
        let rad: CGFloat
        if pFovDegMode {
            let d = max(1, min(179, pFovDeg))
            if d >= 175 {
                if fovKey != "off" {
                    fovLayer.path = nil
                    fovKey = "off"
                }
                return
            }
            rad = CGFloat(tan(Double(d) * .pi / 360.0) / tan(35.0 * .pi / 180.0)) * (h * 0.5)
        } else {
            rad = max(5, pFovPx)
        }
        let key = "\(Int(w))x\(Int(h))|\(Int(rad * 10))"
        guard key != fovKey else { return }
        fovKey = key
        fovLayer.strokeColor = UIColor(white: 1, alpha: 0.40).cgColor
        fovLayer.lineWidth = 1.0
        let c = CGMutablePath()
        c.addEllipse(in: CGRect(x: w / 2 - rad, y: h / 2 - rad, width: rad * 2, height: rad * 2))
        fovLayer.path = c
    }
}

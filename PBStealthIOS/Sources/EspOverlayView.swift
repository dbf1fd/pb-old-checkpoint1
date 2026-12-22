import UIKit

// Native ESP overlay ported from Android PBStealthGecko EspOverlayView.java.
// Consumes probeMain JSON directly (60-90 Hz, no 30fps throttle).
// Draws proportional Android-style box, 16-bone thin skeleton, HP bar, name + distance, and FOV circle.
final class EspOverlayView: UIView {
    private static let BONE_COUNT = 16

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
    private var pCEnemy = rgb(255, 70, 70)
    private var pCAlly = rgb(120, 160, 255)
    private var pCSkel = rgb(255, 255, 255)

    private var snap: Snap?

    override init(frame: CGRect) {
        super.init(frame: frame)
        isOpaque = false
        backgroundColor = .clear
        isUserInteractionEnabled = false
        contentMode = .redraw
        loadPrefs()
        NotificationCenter.default.addObserver(self, selector: #selector(prefsChanged),
                                               name: UserDefaults.didChangeNotification, object: nil)
    }

    required init?(coder: NSCoder) { fatalError() }

    deinit { NotificationCenter.default.removeObserver(self) }

    @objc private func prefsChanged() {
        loadPrefs()
        setNeedsDisplay()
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
        pTextSize = max(10, min(20, CGFloat(Prefs.int("textSize", 12))))
        pFovDegMode = Prefs.bool("aimFovDegMode", false)
        pFovDeg = CGFloat(Prefs.int("aimFovDeg", 18))
        pFovPx = CGFloat(Prefs.int("aimFovPx", 140))
        pCEnemy = colorFromArgb(Prefs.int("colorEnemy", 0xFF4646))
        pCAlly = colorFromArgb(Prefs.int("colorAlly", 0x78A0FF))
        pCSkel = colorFromArgb(Prefs.int("colorSkel", 0xFFFFFF))
    }

    func update(_ text: String) {
        if text.isEmpty {
            DispatchQueue.main.async { [weak self] in
                self?.snap = nil
                self?.setNeedsDisplay()
            }
        }
    }

    func updateJson(_ obj: [String: Any]) {
        let s = EspOverlayView.parseJson(obj)
        DispatchQueue.main.async { [weak self] in
            self?.snap = s
            self?.setNeedsDisplay()
        }
    }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        let w = bounds.width, h = bounds.height
        guard w > 0, h > 0 else { return }

        if pEspOn, let s = snap, s.w > 1, s.h > 1 {
            let sx = w / s.w
            let sy = h / s.h
            let font = UIFont.boldSystemFont(ofSize: pTextSize)

            ctx.setLineCap(.round)
            ctx.setLineJoin(.round)

            for p in s.players {
                let enemy = s.myTeam < 0 || p.team < 0 || p.team != s.myTeam
                if !enemy && !pAlly { continue }

                let alpha: CGFloat = p.visible ? 1.0 : 0.42
                let baseColor = enemy ? pCEnemy : pCAlly
                let color = baseColor.withAlphaComponent(alpha)

                // Skeleton (16-bone Android layout, thin 1.0pt lines)
                if pSkel {
                    ctx.setStrokeColor(pCSkel.withAlphaComponent(alpha).cgColor)
                    ctx.setLineWidth(1.0)
                    for (a, b) in EspOverlayView.SKELETON_EDGES {
                        if p.hasBone[a] && p.hasBone[b] {
                            let x1 = p.bx[a] * sx, y1 = p.by[a] * sy
                            let x2 = p.bx[b] * sx, y2 = p.by[b] * sy
                            if abs(x1 - x2) <= w * 0.45 && abs(y1 - y2) <= h * 0.45 {
                                ctx.move(to: CGPoint(x: x1, y: y1))
                                ctx.addLine(to: CGPoint(x: x2, y: y2))
                            }
                        }
                    }
                    ctx.strokePath()
                }

                // Android-style proportional ESP box centered on (fx + hx)/2
                let top = min(p.fy * sy, p.hy * sy)
                let bottom = max(p.fy * sy, p.hy * sy)
                let boxH = max(bottom - top, 10)
                let boxW = max(boxH * 0.45, 10)
                if boxH > h * 0.92 || boxW > w * 0.92 { continue }
                let left = (p.fx + p.hx) * 0.5 * sx - boxW * 0.5

                if pBox {
                    ctx.setStrokeColor(color.cgColor)
                    ctx.setLineWidth(1.2)
                    ctx.stroke(CGRect(x: left, y: top, width: boxW, height: boxH))
                }

                // Android-style HP bar (left of box)
                if pHp && p.hp >= 0 && p.maxHp > 0 {
                    let ratio = max(0, min(1, CGFloat(p.hp) / CGFloat(p.maxHp)))
                    let barW: CGFloat = 3.2
                    let barX = left - 5
                    ctx.setFillColor(UIColor(white: 0, alpha: min(1, alpha * 0.7)).cgColor)
                    ctx.fill(CGRect(x: barX, y: top, width: barW, height: boxH))
                    ctx.setFillColor(rgb(68, 255, 102).withAlphaComponent(min(1, alpha + 0.08)).cgColor)
                    ctx.fill(CGRect(x: barX, y: top + boxH * (1 - ratio), width: barW, height: boxH * ratio))
                }

                // Android-style Name + Distance label
                if pName {
                    var label = p.name
                    if p.dist > 0 {
                        let dStr = "\(Int(p.dist.rounded()))m"
                        label = label.isEmpty ? dStr : "\(label)  \(dStr)"
                    }
                    if !label.isEmpty {
                        let attrs: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: color]
                        let ns = label as NSString
                        let sz = ns.size(withAttributes: attrs)
                        let ly = max(4, top - sz.height - 3)
                        ns.draw(at: CGPoint(x: left, y: ly), withAttributes: attrs)
                    }
                }
            }
        }

        // Android-style subtle white translucent FOV circle (supports both deg and px)
        if pAimOn && pShowFov {
            let rad: CGFloat
            if pFovDegMode {
                let d = max(1, min(179, pFovDeg))
                rad = d >= 175 ? hypot(w, h) : CGFloat(tan(Double(d) * .pi / 360.0) / tan(35.0 * .pi / 180.0)) * (h * 0.5)
            } else {
                rad = max(5, pFovPx)
            }
            if !(pFovDegMode && pFovDeg >= 175) {
                ctx.setStrokeColor(UIColor(white: 1, alpha: 0.40).cgColor)
                ctx.setLineWidth(1.0)
                ctx.strokeEllipse(in: CGRect(x: w / 2 - rad, y: h / 2 - rad, width: rad * 2, height: rad * 2))
            }
        }
    }
}

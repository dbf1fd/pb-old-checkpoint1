import UIKit

// Parses a page.js frame string and draws ESP on a full-screen transparent view.
// Parsing runs on a single background queue; draw(_:) only draws a cached snapshot.
// frame: 0|vp16|camx,camy,camz,team,...|player;player;
// player: id,hexName,px,py,pz,visMask,aff,hp, then 17*(ok,x,y,z). aff 0=ally 1=enemy 2=unknown
final class EspOverlayView: UIView {
    private static let NB = 17
    private static let SKEL: [Int] = [0, 3, 1, 2, 3, 4, 3, 5, 5, 6, 6, 7, 3, 8, 8, 9, 9, 10, 2, 11, 11, 12, 12, 13, 2, 14, 14, 15, 15, 16]

    private struct Snap {
        let n: Int
        let names: [String?]
        let hp: [Int]
        let ally: [Bool]
        let bx: [Float]
        let by: [Float]
        let ok: [Bool]
    }

    private static func hex(_ s: String) -> String {
        if s.isEmpty || s.count % 2 != 0 { return s }
        let chars = Array(s)
        var bytes: [UInt8] = []
        bytes.reserveCapacity(chars.count / 2)
        var i = 0
        while i < chars.count {
            let pair = String(chars[i...i + 1])
            guard let v = UInt8(pair, radix: 16) else { return s }
            bytes.append(v)
            i += 2
        }
        return String(bytes: bytes, encoding: .utf8) ?? s
    }

    private static func parse(_ frame: String) -> Snap? {
        if frame.isEmpty || frame.hasPrefix("ERR") || frame.hasPrefix("NO") || frame.hasPrefix("JSERR") { return nil }
        let seg = frame.split(separator: "|", omittingEmptySubsequences: false).map(String.init)
        if seg.count < 4 { return nil }
        let vpParts = seg[1].split(separator: ",", omittingEmptySubsequences: false).map(String.init)
        if vpParts.count != 16 { return nil }
        var vp = [Float](repeating: 0, count: 16)
        for i in 0..<16 {
            guard let f = Float(vpParts[i]) else { return nil }
            vp[i] = f
        }
        let rows = seg[3].split(separator: ";", omittingEmptySubsequences: false).map(String.init)
        var names = [String?](repeating: nil, count: rows.count)
        var hp = [Int](repeating: 100, count: rows.count)
        var ally = [Bool](repeating: false, count: rows.count)
        let NB = EspOverlayView.NB
        var bx = [Float](repeating: 0, count: rows.count * NB)
        var by = [Float](repeating: 0, count: rows.count * NB)
        var ok = [Bool](repeating: false, count: rows.count * NB)
        var n = 0
        for ps in rows {
            if ps.trimmingCharacters(in: .whitespaces).isEmpty { continue }
            let f = ps.split(separator: ",", omittingEmptySubsequences: false).map(String.init)
            if f.count < 8 { continue }
            names[n] = hex(f[1])
            hp[n] = Int(f[7]) ?? 100
            ally[n] = f[6] == "0"
            let base = n * NB
            var bi = 8, b = 0
            var sumX: Float = 0, sumY: Float = 0, cnt = 0
            while bi + 3 < f.count && b < NB {
                var vis = false
                if f[bi] == "1", let x = Float(f[bi + 1]), let y = Float(f[bi + 2]), let z = Float(f[bi + 3]) {
                    let cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]
                    if cw > 0.05 {
                        let fx = (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / cw * 0.5 + 0.5
                        let fy = 0.5 - (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / cw * 0.5
                        if fx.isFinite && fy.isFinite && fx > -0.08 && fx < 1.08 && fy > -0.08 && fy < 1.08 {
                            bx[base + b] = fx
                            by[base + b] = fy
                            vis = true
                            sumX += fx
                            sumY += fy
                            cnt += 1
                        }
                    }
                }
                ok[base + b] = vis
                bi += 4
                b += 1
            }
            // drop stale/dropped bone outliers far from the body cluster
            if cnt >= 2 {
                let mx = sumX / Float(cnt), my = sumY / Float(cnt)
                for bb in 0..<NB where ok[base + bb] {
                    let dx = bx[base + bb] - mx, dy = by[base + bb] - my
                    if dx > 0.22 || dx < -0.22 || dy > 0.28 || dy < -0.28 { ok[base + bb] = false }
                }
            }
            n += 1
        }
        return Snap(n: n, names: names, hp: hp, ally: ally, bx: bx, by: by, ok: ok)
    }

    // draw toggles, cached from prefs (updated via notification, never read in draw(_:))
    private var pEspOn = true
    private var pBox = true
    private var pSkel = true
    private var pName = true
    private var pHp = true
    private var pAlly = true
    private var pAimOn = false
    private var pShowFov = false
    private var pTextSize: CGFloat = 24
    private var pFovPx: CGFloat = 240
    private var pCEnemy = rgb(255, 70, 70)
    private var pCAlly = rgb(120, 160, 255)
    private var pCSkel = rgb(255, 255, 255)

    private let parseQueue = DispatchQueue(label: "pb.overlay.parse", qos: .userInitiated)
    private let lock = NSLock()
    private var pendingText: String?
    private var parseBusy = false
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
        pTextSize = CGFloat(Prefs.int("textSize", 24))
        pFovPx = CGFloat(Prefs.int("aimFovPx", 240))
        pCEnemy = colorFromArgb(Prefs.int("colorEnemy", 0xFF4646))
        pCAlly = colorFromArgb(Prefs.int("colorAlly", 0x78A0FF))
        pCSkel = colorFromArgb(Prefs.int("colorSkel", 0xFFFFFF))
    }

    func update(_ text: String) {
        if text.isEmpty {
            lock.lock(); pendingText = nil; lock.unlock()
            DispatchQueue.main.async { [weak self] in
                self?.snap = nil
                self?.setNeedsDisplay()
            }
            return
        }
        lock.lock()
        pendingText = text
        if parseBusy { lock.unlock(); return }
        parseBusy = true
        lock.unlock()
        parseQueue.async { [weak self] in self?.drain() }
    }

    private func drain() {
        while true {
            lock.lock()
            let t = pendingText
            pendingText = nil
            lock.unlock()
            guard let t = t else { break }
            let s = EspOverlayView.parse(t)
            DispatchQueue.main.async { [weak self] in
                self?.snap = s
                self?.setNeedsDisplay()
            }
        }
        lock.lock()
        parseBusy = false
        let again = pendingText != nil
        if again { parseBusy = true }
        lock.unlock()
        if again { parseQueue.async { [weak self] in self?.drain() } }
    }

    override func draw(_ rect: CGRect) {
        guard let s = snap, let ctx = UIGraphicsGetCurrentContext() else { return }
        let w = bounds.width, h = bounds.height
        guard w > 0, h > 0 else { return }
        let NB = EspOverlayView.NB
        let showBox = pBox, showSkel = pSkel, showName = pName, showHp = pHp, showAlly = pAlly
        let cEnemy = pCEnemy, cAlly = pCAlly, cSkel = pCSkel
        let font = UIFont.systemFont(ofSize: pTextSize)

        if pEspOn {
            for i in 0..<s.n {
                let ally = s.ally[i]
                if !showAlly && ally { continue }
                let pc = ally ? cAlly : cEnemy
                let base = i * NB
                var cnt = 0
                var minX = CGFloat.greatestFiniteMagnitude
                var maxX = -CGFloat.greatestFiniteMagnitude
                var minY = CGFloat.greatestFiniteMagnitude
                var maxY = -CGFloat.greatestFiniteMagnitude
                var sx = [CGFloat](repeating: 0, count: NB)
                var sy = [CGFloat](repeating: 0, count: NB)
                var okB = [Bool](repeating: false, count: NB)
                for b in 0..<NB {
                    if !s.ok[base + b] { continue }
                    let fx = CGFloat(s.bx[base + b]), fy = CGFloat(s.by[base + b])
                    if !fx.isFinite || !fy.isFinite || fx < -0.08 || fx > 1.08 || fy < -0.08 || fy > 1.08 { continue }
                    let px = fx * w, py = fy * h
                    sx[b] = px
                    sy[b] = py
                    okB[b] = true
                    cnt += 1
                    if px < minX { minX = px }
                    if px > maxX { maxX = px }
                    if py < minY { minY = py }
                    if py > maxY { maxY = py }
                }
                if cnt == 0 { continue }
                // reject absurd box sizes (stale / near-camera bone spike)
                if maxX - minX > w * 0.9 || maxY - minY > h * 0.9 { continue }
                let pad = (maxY - minY) * 0.12
                let left = minX - pad, top = minY - pad, right = maxX + pad, bot = maxY + pad
                if showBox {
                    ctx.setStrokeColor(pc.cgColor)
                    ctx.setLineWidth(2)
                    ctx.stroke(CGRect(x: left, y: top, width: right - left, height: bot - top))
                }
                if showSkel {
                    ctx.setStrokeColor(cSkel.cgColor)
                    ctx.setLineWidth(3)
                    var k = 0
                    while k < EspOverlayView.SKEL.count {
                        let a = EspOverlayView.SKEL[k], b2 = EspOverlayView.SKEL[k + 1]
                        if okB[a] && okB[b2] &&
                            abs(sx[a] - sx[b2]) <= w * 0.45 && abs(sy[a] - sy[b2]) <= h * 0.45 {
                            ctx.move(to: CGPoint(x: sx[a], y: sy[a]))
                            ctx.addLine(to: CGPoint(x: sx[b2], y: sy[b2]))
                            ctx.strokePath()
                        }
                        k += 2
                    }
                }
                if showHp {
                    let bw: CGFloat = 6
                    let bx0 = left - bw - 4
                    let bh = bot - top
                    ctx.setFillColor(UIColor(white: 0, alpha: 160.0 / 255.0).cgColor)
                    ctx.fill(CGRect(x: bx0, y: top, width: bw, height: bh))
                    let frac = CGFloat(max(0, min(100, s.hp[i]))) / 100
                    ctx.setFillColor(rgb(60, 220, 90).cgColor)
                    ctx.fill(CGRect(x: bx0, y: bot - bh * frac, width: bw, height: bh * frac))
                }
                if showName, let nm = s.names[i] {
                    let attrs: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: pc]
                    let str = nm as NSString
                    let sz = str.size(withAttributes: attrs)
                    str.draw(at: CGPoint(x: (left + right) / 2 - sz.width / 2, y: top - 10 - sz.height), withAttributes: attrs)
                }
            }
        }
        if pAimOn && pShowFov {
            ctx.setStrokeColor(UIColor(red: 1, green: 70.0 / 255.0, blue: 70.0 / 255.0, alpha: 120.0 / 255.0).cgColor)
            ctx.setLineWidth(2)
            ctx.strokeEllipse(in: CGRect(x: w / 2 - pFovPx, y: h / 2 - pFovPx, width: pFovPx * 2, height: pFovPx * 2))
        }
    }
}

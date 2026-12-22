import UIKit
import AudioToolbox

// Interactive 10-point mannequin for Auto-Aim "never lock" parts (ported from apk-uxui-preview.html & Android BodyMapView).
final class BodyMapView: UIView {
    var onChanged: ((Set<String>) -> Void)?

    // (partKey, aimExclude bone indices, normalized x/y in 174x240 canvas)
    private static let points: [(String, [String], CGFloat, CGFloat)] = [
        ("head",     ["0"],       87,  32),
        ("neck",     ["3"],       87,  52),
        ("chest",    ["4", "1"],  87,  82),
        ("pelvis",   ["2"],       87, 124),
        ("upperarm", ["5", "8"], 122,  84),
        ("forearm",  ["6", "9"], 130, 118),
        ("hand",     ["7", "10"],136, 146),
        ("thigh",    ["11","14"],102, 152),
        ("shin",     ["12","15"],105, 196),
        ("foot",     ["13","16"],112, 222),
    ]

    var excludedIndices: Set<String> = [] { didSet { setNeedsDisplay() } }

    override init(frame: CGRect) {
        super.init(frame: frame)
        isOpaque = false
        backgroundColor = .clear
        isUserInteractionEnabled = true
    }

    required init?(coder: NSCoder) { fatalError() }

    private func isBlocked(_ indices: [String]) -> Bool {
        indices.contains { excludedIndices.contains($0) }
    }

    var blockedPartCount: Int {
        BodyMapView.points.filter { isBlocked($0.1) }.count
    }

    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
        guard let t = touches.first else { return }
        let p = t.location(in: self)
        let ox = (bounds.width - 174) * 0.5
        let oy = (bounds.height - 240) * 0.5
        for (_, indices, px, py) in BodyMapView.points {
            let dx = p.x - (ox + px)
            let dy = p.y - (oy + py)
            if hypot(dx, dy) <= 16 {
                AudioServicesPlaySystemSound(1104)
                if isBlocked(indices) {
                    indices.forEach { excludedIndices.remove($0) }
                } else {
                    indices.forEach { excludedIndices.insert($0) }
                }
                setNeedsDisplay()
                onChanged?(excludedIndices)
                return
            }
        }
    }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        let ox = (bounds.width - 174) * 0.5
        let oy = (bounds.height - 240) * 0.5

        ctx.setStrokeColor(UIColor(red: 148.0 / 255.0, green: 163.0 / 255.0, blue: 184.0 / 255.0, alpha: 0.9).cgColor)
        ctx.setLineWidth(3)
        ctx.setLineCap(.round)
        ctx.addEllipse(in: CGRect(x: ox + 73, y: oy + 18, width: 28, height: 28))
        ctx.move(to: CGPoint(x: ox + 87, y: oy + 46)); ctx.addLine(to: CGPoint(x: ox + 87, y: oy + 128))
        ctx.move(to: CGPoint(x: ox + 52, y: oy + 84)); ctx.addLine(to: CGPoint(x: ox + 122, y: oy + 84))
        ctx.move(to: CGPoint(x: ox + 52, y: oy + 84)); ctx.addLine(to: CGPoint(x: ox + 44, y: oy + 146))
        ctx.move(to: CGPoint(x: ox + 122, y: oy + 84)); ctx.addLine(to: CGPoint(x: ox + 136, y: oy + 146))
        ctx.move(to: CGPoint(x: ox + 87, y: oy + 128)); ctx.addLine(to: CGPoint(x: ox + 66, y: oy + 222))
        ctx.move(to: CGPoint(x: ox + 87, y: oy + 128)); ctx.addLine(to: CGPoint(x: ox + 112, y: oy + 222))
        ctx.strokePath()

        for (_, indices, px, py) in BodyMapView.points {
            let blk = isBlocked(indices)
            let fill = blk ? rgb(255, 69, 58) : rgb(48, 209, 88)
            let r: CGFloat = 7
            let c = CGRect(x: ox + px - r, y: oy + py - r, width: r * 2, height: r * 2)
            ctx.setFillColor(fill.cgColor)
            ctx.fillEllipse(in: c)
            ctx.setStrokeColor(UIColor.white.cgColor)
            ctx.setLineWidth(1.4)
            ctx.strokeEllipse(in: c)
        }
    }
}

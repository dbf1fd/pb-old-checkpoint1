import UIKit

/// Marcros iOS overlay: crosshair only (no ESP/Aim drawing).
final class EspOverlayView: UIView {
    override init(frame: CGRect) {
        super.init(frame: frame)
        isOpaque = false
        backgroundColor = .clear
        isUserInteractionEnabled = false
        contentMode = .redraw
    }

    required init?(coder: NSCoder) {
        super.init(coder: coder)
        isOpaque = false
        backgroundColor = .clear
        isUserInteractionEnabled = false
    }

    func update(_ text: String) {
        setNeedsDisplay()
    }

    func updateJson(_ obj: [String: Any]) {
        // Frame data is not consumed in the ASSIST-only build.
    }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        if !Prefs.bool("drawCrosshair", true) { return }
        let cx = bounds.midX
        let cy = bounds.midY
        let arm: CGFloat = 6
        ctx.setStrokeColor(UIColor(red: 0.78, green: 1.0, blue: 0.78, alpha: 0.78).cgColor)
        ctx.setLineWidth(1.2)
        ctx.move(to: CGPoint(x: cx - arm, y: cy))
        ctx.addLine(to: CGPoint(x: cx + arm, y: cy))
        ctx.move(to: CGPoint(x: cx, y: cy - arm))
        ctx.addLine(to: CGPoint(x: cx, y: cy + arm))
        ctx.strokePath()
    }
}

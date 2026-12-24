import UIKit

// Draggable circular floating hold button ported from Android FloatingControlView.java.
// In normal mode: immediate press/release hold triggers (AIM / SWAP / TRIG).
// In editMode: drag to reposition and persist coordinates.
final class FloatingControlView: UIView {
    var onHoldStart: (() -> Void)?
    var onHoldEnd: (() -> Void)?
    /// Hold cancelled without the tap / one-shot heuristic (drag release or cancel).
    var onHoldCancel: (() -> Void)?
    var onMoved: ((CGPoint) -> Void)?
    /// Touch stream forwarded to the game web view (superview coordinates, phase start|move|end|cancel).
    var onForwardTouch: ((CGPoint, String) -> Void)?
    /// When true a drag that starts on this button is handed to the game web view so the camera
    /// rotates / page scrolls (allowScrollWhileAssist). Default false keeps the original capture.
    var scrollPassthrough: Bool = false

    var labelText: String = "AIM" { didSet { setNeedsDisplay() } }
    var accentColor: UIColor = rgb(57, 200, 232) { didSet { setNeedsDisplay() } }
    var editMode: Bool = false {
        didSet {
            if editMode && holding {
                holding = false
                onHoldEnd?()
            }
            setNeedsDisplay()
        }
    }

    private var holding = false
    private var dragStart = CGPoint.zero
    private var originStart = CGPoint.zero
    private var forwarding = false
    private var beganPoint = CGPoint.zero
    private let touchSlop: CGFloat = 8

    override init(frame: CGRect) {
        super.init(frame: frame)
        isOpaque = false
        backgroundColor = .clear
        isUserInteractionEnabled = true
        isMultipleTouchEnabled = false
    }

    required init?(coder: NSCoder) { fatalError() }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) {
        guard let t = touches.first else { return }
        forwarding = false
        if editMode {
            dragStart = t.location(in: superview)
            originStart = frame.origin
            setNeedsDisplay()
            return
        }
        beganPoint = superview != nil ? t.location(in: superview) : t.location(in: self)
        if !holding {
            holding = true
            setNeedsDisplay()
            onHoldStart?()
        }
    }

    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent?) {
        guard let t = touches.first, let sv = superview else { return }
        if editMode {
            let p = t.location(in: sv)
            let nx = max(4, min(sv.bounds.width - frame.width - 4, originStart.x + (p.x - dragStart.x)))
            let ny = max(4, min(sv.bounds.height - frame.height - 4, originStart.y + (p.y - dragStart.y)))
            frame.origin = CGPoint(x: nx, y: ny)
            return
        }
        guard scrollPassthrough else { return }
        let p = t.location(in: sv)
        if !forwarding {
            let dx = p.x - beganPoint.x
            let dy = p.y - beganPoint.y
            guard abs(dx) > touchSlop || abs(dy) > touchSlop else { return }
            // Hold stays active while the finger drags across the screen (same as Android
            // v0.3.34: the button keeps firing and the page gets the drag stream).
            forwarding = true
            onForwardTouch?(beganPoint, "start")
            onForwardTouch?(p, "move")
            return
        }
        onForwardTouch?(p, "move")
    }

    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
        if editMode {
            onMoved?(frame.origin)
            return
        }
        if forwarding {
            forwarding = false
            let p = touches.first.map { t in superview != nil ? t.location(in: superview) : t.location(in: self) } ?? beganPoint
            onForwardTouch?(p, "end")
            if holding {
                // A drag release is not a tap: end the hold without the tap heuristic.
                holding = false
                onHoldCancel?()
            }
            setNeedsDisplay()
            return
        }
        if holding {
            holding = false
            setNeedsDisplay()
            onHoldEnd?()
        }
    }

    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) {
        if editMode {
            onMoved?(frame.origin)
            return
        }
        if forwarding {
            forwarding = false
            let p = touches.first.map { t in superview != nil ? t.location(in: superview) : t.location(in: self) } ?? beganPoint
            onForwardTouch?(p, "cancel")
            if holding {
                holding = false
                onHoldCancel?()
            }
            setNeedsDisplay()
            return
        }
        if holding {
            holding = false
            onHoldCancel?()
        }
        setNeedsDisplay()
    }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        let w = bounds.width, h = bounds.height
        guard w > 0, h > 0 else { return }
        let cx = w * 0.5, cy = h * 0.5
        let r = min(w, h) * 0.5 - 2

        let fillColor: UIColor
        if holding {
            fillColor = accentColor.withAlphaComponent(0.86)
        } else if editMode {
            fillColor = UIColor(red: 42.0 / 255.0, green: 51.0 / 255.0, blue: 69.0 / 255.0, alpha: 0.88)
        } else {
            fillColor = UIColor(red: 17.0 / 255.0, green: 24.0 / 255.0, blue: 33.0 / 255.0, alpha: 0.80)
        }

        let circle = CGRect(x: cx - r, y: cy - r, width: r * 2, height: r * 2)
        ctx.setFillColor(fillColor.cgColor)
        ctx.fillEllipse(in: circle)

        let strokeColor: UIColor = holding ? .white : (editMode ? rgb(255, 209, 102) : accentColor)
        ctx.setStrokeColor(strokeColor.cgColor)
        ctx.setLineWidth(editMode ? 2.2 : 1.8)
        ctx.strokeEllipse(in: circle)

        let fontSize = min(14, max(9, r * (labelText.count > 3 ? 0.34 : 0.44)))
        let attrs: [NSAttributedString.Key: Any] = [
            .font: UIFont.boldSystemFont(ofSize: fontSize),
            .foregroundColor: rgb(242, 252, 255),
        ]
        let ns = labelText as NSString
        let sz = ns.size(withAttributes: attrs)
        ns.draw(at: CGPoint(x: cx - sz.width * 0.5, y: cy - sz.height * 0.5), withAttributes: attrs)

        if holding {
            ctx.setFillColor(rgb(99, 246, 255).cgColor)
            let dotR: CGFloat = 3.2
            ctx.fillEllipse(in: CGRect(x: cx + r * 0.56 - dotR, y: cy - r * 0.56 - dotR, width: dotR * 2, height: dotR * 2))
        }
    }
}

import Foundation
import WebKit

/* The game ships its own iOS/WKWebView input bridge in bundle/physicalInput-*.js:

     function Rt(){ const t = window.webkit?.messageHandlers?.pbPointer;
                    return t && typeof t.postMessage == "function" ? t : null }
     function Ft(e, t = window){ t.__pbIosIn = r => { for (const o of r) Ue(o) }; Ie({...}) }
     function Ue(e){ const [t, r, o] = e.split(",");
                     t=="l" -> pointer-lock request/release   t=="m" -> v.move(r, o)
                     t=="b" -> v.button(r, o=="1")            t=="w" -> v.wheel(sign(r)) }
     function un(){ const e = Rt(); if (e) { Ft(e); return }
                    if (!/\bPBMBApp\//.test(navigator.userAgent) || ue) return;
                    window.__pbPortLive = true; ... window.__pbNativePort ... }

   Registering a "pbPointer" script message handler makes the game install
   window.__pbIosIn, which drives its own virtual-input layer: camera and fire
   commands then travel through the game's code path instead of untrusted DOM
   events, which is what made forwardFabTouch an input-synthetic source
   (DEV_PLAN AC-3). Nothing is injected into the page, no prototype is touched,
   and no page-world global is created. Falls back to the DOM path when the
   bridge is absent (older/other game build). */

extension GameViewController {

    static let pointerHandlerName = "pbPointer"

    /// Weak-boxed registration so this channel does not add another
    /// WKUserContentController -> controller retain cycle (IOS-3 family).
    func registerPointerBridge(_ ucc: WKUserContentController) {
        guard Prefs.bool("iosNativeInput", true) else { return }
        ucc.add(PointerMessageBox(self), name: GameViewController.pointerHandlerName)
    }

    /// The game posts "hi" (handshake), "lock" and "unlock" on that channel.
    func handlePointerBridgeMessage(_ body: Any) {
        let text = (body as? String) ?? String(describing: body)
        if text == "lock" { pointerLockWanted = true }
        else if text == "unlock" { pointerLockWanted = false }
    }

    /// One batch of commands, e.g. ["m,12,-3", "b0,1"]. No-op when the game has
    /// not installed __pbIosIn (probeIosInput decides which path is used).
    func pageIosInput(_ cmds: [String]) {
        guard !cmds.isEmpty, let wv = webView else { return }
        var parts: [String] = []
        for c in cmds {
            let esc = c.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: "\"", with: "\\\"")
            parts.append("\"\(esc)\"")
        }
        let js = "try{if(typeof window.__pbIosIn==='function')window.__pbIosIn([\(parts.joined(separator: ","))]);}catch(e){}"
        wv.evaluateJavaScript(js, completionHandler: nil)
    }

    /// Look drag deltas. Game-side move values are mouse-like, so the sensitivity
    /// multiplier keeps the feel comparable to the DOM pointer path.
    func pageIosLookDelta(_ dx: CGFloat, _ dy: CGFloat) {
        let s = CGFloat(max(1, Prefs.int("iosInputSensitivity", 2)))
        let ix = Int((dx * s).rounded())
        let iy = Int((dy * s).rounded())
        if ix == 0 && iy == 0 { return }
        pageIosInput(["m,\(ix),\(iy)"])
    }

    func pageIosButton(_ index: Int, _ down: Bool) {
        pageIosInput(["b\(index),\(down ? 1 : 0)"])
    }

    /// Detects which native-input path this game build offers. Cached in
    /// iosBridgeReady/iosBridgeMode so a drag never pays a round trip.
    func probeIosInput(_ done: ((Bool) -> Void)? = nil) {
        guard let wv = webView else { done?(false); return }
        let js = "(typeof window.__pbIosIn==='function')?(window.__pbPortLive?'port':'handler'):'none'"
        wv.evaluateJavaScript(js) { [weak self] obj, _ in
            guard let self = self else { done?(false); return }
            let v = (obj as? String) ?? "none"
            self.iosBridgeMode = v
            let ok = v != "none"
            self.iosBridgeReady = ok
            if ok { NSLog("PBS_AC ios input bridge: %@", v) }
            done?(ok)
        }
    }
}

/// Weak forwarder for the game's pbPointer channel.
final class PointerMessageBox: NSObject, WKScriptMessageHandler {
    private weak var owner: GameViewController?
    init(_ owner: GameViewController) {
        self.owner = owner
        super.init()
    }
    func userContentController(_ userContentController: WKUserContentController,
                              didReceive message: WKScriptMessage) {
        owner?.handlePointerBridgeMessage(message.body)
    }
}
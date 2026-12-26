import Foundation
import CryptoKit

/* Signed remote guard pin (hot-pin), same ECDSA P-256 policy/key as PC and
   Android v4.6. Policy is accepted only after signature + file/sha/seq checks;
   cached JSON is re-verified on every load. */
enum GuardPolicy {
    private static let POLICY_URL = License.server + "/api/v1/guard-policy"
    private static let PUBLIC_KEY_B64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnxJ8MWPqEYemfLEN1YUoCJ+mCgJ+XJlyZ59nwwVls0TOTYZO3Soj80N0CNkOOJo8CLxAVcJqQapg1Tql3FMBQw=="
    private static let CACHE_KEY = "guardPolicyJson"

    static let DEFAULT_FILE = "slotCore-BR0xPf0R.js"
    static let DEFAULT_SHA = "af9999de2079e0c5c7731bd042a35bf3b77442c7776627ed95228a349cc60ee9"

    private static let lock = NSLock()
    private static var _activeFile = DEFAULT_FILE
    private static var _activeSha = DEFAULT_SHA
    private static var _seq: Int64 = 0
    /* Advisory AC knobs (DEV_PLAN Phase 5.5 / 9.4). They ride the signed policy
       response but are NOT covered by the ECDSA payload, so they can only ever
       relax our own behaviour (gate mode, shield mode, opcode table) - never
       authorise a new file or sha, which is what the signature does cover. */
    private static var _gate = "strict"
    private static var _shieldMode = "observe"
    private static var _shieldOps: [String: Any] = [:]

    static var activeFile: String { lock.lock(); defer { lock.unlock() }; return _activeFile }
    static var activeSha: String { lock.lock(); defer { lock.unlock() }; return _activeSha }
    static var guardGate: String { lock.lock(); defer { lock.unlock() }; return _gate }
    static var shieldMode: String { lock.lock(); defer { lock.unlock() }; return _shieldMode }
    static var shieldOps: [String: Any] { lock.lock(); defer { lock.unlock() }; return _shieldOps }
    /// Extra fields merged into the guard_policy message sent to the payload.
    static var acFields: [String: Any] {
        lock.lock(); defer { lock.unlock() }
        var d: [String: Any] = ["guard_gate": _gate, "shield_mode": _shieldMode, "platform": "ios"]
        if !_shieldOps.isEmpty { d["shield_ops"] = _shieldOps }
        return d
    }
    static var snapshot: (file: String, sha: String) {
        lock.lock(); defer { lock.unlock() }
        return (_activeFile, _activeSha)
    }

    static func isValidFile(_ name: String) -> Bool {
        return name.range(of: "^[A-Za-z0-9_-]+\\.js$", options: .regularExpression) != nil
    }

    static func isApproved(_ name: String) -> Bool {
        return name.caseInsensitiveCompare(activeFile) == .orderedSame
    }
    /* AC-7: guard identity must not depend on a filename. PC identifies the guard
       bundle by content (pb.attest plus one of these markers); the same list is
       mirrored in the payload and in scripts/ac-anchor-check.mjs. Verified literal
       in slotCore-Bt-v408P.js; guard-beat / pb-ac-telemetry-v1 are *decoded*
       string-table entries in that revision, so they must not be used here. */
    static let GUARD_MARKERS = [
        "sendCheatSelfReport", "cheatReportBody", "patchedNatives",
        "ClientSentinel", "GuardBeatTimer", "guardProbes",
    ]

    /// True when a bundle body looks like the anti-cheat guard regardless of its name.
    static func looksLikeGuard(_ body: String) -> Bool {
        if body.isEmpty { return false }
        if !body.contains("pb.attest") { return false }
        for m in GUARD_MARKERS where body.contains(m) { return true }
        return false
    }

    /// Policy-driven gate mode. "off" never blocks play, "observe" logs and keeps
    /// playing, "strict" keeps the original fail-hard behaviour.
    static func gateMode() -> String { return guardGate }

    static func loadCache() {
        guard let text = UserDefaults.standard.string(forKey: CACHE_KEY) else { return }
        _ = parseAndAccept(text)
    }

    /* Blocking refresh; call from a background queue (used on activation and by the 5-min timer). */
    @discardableResult
    static func refreshSync(timeout: TimeInterval = 4) -> Bool {
        loadCache()
        guard let url = URL(string: POLICY_URL + "?t=\(Int(Date().timeIntervalSince1970 * 1000))") else { return false }
        var req = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: timeout)
        req.httpMethod = "GET"
        req.setValue("PBStealth-GuardPolicy/1.6", forHTTPHeaderField: "User-Agent")
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        req.setValue("no-cache", forHTTPHeaderField: "Cache-Control")
        let sem = DispatchSemaphore(value: 0)
        var text: String?
        var ok = false
        URLSession.shared.dataTask(with: req) { data, resp, _ in
            if let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode), let data = data,
               let s = String(data: data, encoding: .utf8) {
                text = s
                ok = true
            }
            sem.signal()
        }.resume()
        if sem.wait(timeout: .now() + timeout + 1) == .timedOut { return false }
        guard ok, let body = text else { return false }
        if parseAndAccept(body) {
            Prefs.set(CACHE_KEY, body)
            return true
        }
        return false
    }

    private static func versionLess(_ a: String, _ b: String) -> Bool {
        let pa = a.trimmingCharacters(in: CharacterSet(charactersIn: "vV")).split(separator: ".").map { Int($0) ?? 0 }
        let pb = b.trimmingCharacters(in: CharacterSet(charactersIn: "vV")).split(separator: ".").map { Int($0) ?? 0 }
        for i in 0..<max(pa.count, pb.count) {
            let x = i < pa.count ? pa[i] : 0
            let y = i < pb.count ? pb[i] : 0
            if x != y { return x < y }
        }
        return false
    }

    private static func parseAndAccept(_ text: String) -> Bool {
        guard let data = text.data(using: .utf8),
              let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return false }
        let sq = (o["seq"] as? NSNumber)?.int64Value ?? 0
        let file = (o["file"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        let sha = (o["sha256"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let minApp = o["min_app"] as? String ?? ""
        let issued = o["issued_at"] as? String ?? ""
        let expires = o["expires_at"] as? String ?? ""
        let notes = o["notes"] as? String ?? ""
        let sig = o["sig"] as? String ?? ""
        guard sq > 0, !sig.isEmpty else { return false }
        guard isValidFile(file) else { return false }
        guard sha.range(of: "^[0-9a-f]{64}$", options: .regularExpression) != nil else { return false }

        lock.lock()
        defer { lock.unlock() }
        if sq < _seq { return false }
        if sq == _seq && !(file.caseInsensitiveCompare(_activeFile) == .orderedSame &&
                           sha.caseInsensitiveCompare(_activeSha) == .orderedSame) { return false }
        let notesHash = sha256Hex(Data(notes.utf8))
        let payload = ["pbstealth-guard-policy-v1", String(sq), file, sha, minApp, issued, expires, notesHash].joined(separator: "\n")
        guard verifyEcdsa(payload: payload, sigB64: sig) else { return false }
        if !expires.isEmpty {
            let iso = ISO8601DateFormatter()
            if let d = iso.date(from: expires), d <= Date() { return false }
        }
        if !minApp.isEmpty {
            let cur = (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String) ?? "0"
            if versionLess(cur, minApp) { return false }
        }
        let gate = (o["guard_gate"] as? String ?? "").lowercased()
        if gate == "strict" || gate == "observe" || gate == "off" { _gate = gate }
        let shield = (o["shield_mode"] as? String ?? "").lowercased()
        if shield == "observe" || shield == "shield" { _shieldMode = shield }
        if let ops = o["shield_ops"] as? [String: Any] { _shieldOps = ops }
        _activeFile = file
        _activeSha = sha
        _seq = sq
        return true
    }

    private static func verifyEcdsa(payload: String, sigB64: String) -> Bool {
        guard let der = Data(base64Encoded: PUBLIC_KEY_B64), der.count >= 65,
              let sigData = Data(base64Encoded: sigB64) else { return false }
        do {
            let pub = try P256.Signing.PublicKey(x963Representation: Data(der.suffix(65)))
            let sig = try P256.Signing.ECDSASignature(derRepresentation: sigData)
            return pub.isValidSignature(sig, for: Data(payload.utf8))
        } catch {
            return false
        }
    }

    static func sha256Hex(_ data: Data) -> String {
        return SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined()
    }
}

import Foundation
import CryptoKit

/* Signed remote guard pin (hot-pin), same ECDSA P-256 policy/key as PC and
   Android v4.6. Policy is accepted only after signature + file/sha/seq checks;
   cached JSON is re-verified on every load. */
enum GuardPolicy {
    private static let POLICY_URL = License.server + "/api/v1/guard-policy"
    private static let PUBLIC_KEY_B64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnxJ8MWPqEYemfLEN1YUoCJ+mCgJ+XJlyZ59nwwVls0TOTYZO3Soj80N0CNkOOJo8CLxAVcJqQapg1Tql3FMBQw=="
    private static let CACHE_KEY = "guardPolicyJson"

    static let DEFAULT_FILE = "slotCore-BVw779Ig.js"
    static let DEFAULT_SHA = "dfc4d6edf7a8c212a1adaf2c46dc10efff55ca55fa95b698b72b6ee9d18e971e"

    private static let lock = NSLock()
    private static var _activeFile = DEFAULT_FILE
    private static var _activeSha = DEFAULT_SHA
    private static var _seq: Int64 = 0

    static var activeFile: String { lock.lock(); defer { lock.unlock() }; return _activeFile }
    static var activeSha: String { lock.lock(); defer { lock.unlock() }; return _activeSha }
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

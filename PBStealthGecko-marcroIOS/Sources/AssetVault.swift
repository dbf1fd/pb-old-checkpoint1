import Foundation
import CryptoKit

/// Zero-payload RAM-only vault for iOS: fetches the encrypted WKUserScript
/// runtime from the license server after license activation, verifies SHA-256,
/// and decrypts AES-256-GCM strictly in RAM. Zero disk writes, no local fallback.
enum AssetVault {
    private static let cert = "c35128116f2cfb553c5006c507ffd1ac010194e2df01b1dd4694017bfa8062eb"
    private static let salt = "yorur-pbgecko-ios-vault-2026"
    private static let aad = Data("pbgecko:ios:v1".utf8)
    private static let magic = Data("PBVAULT1".utf8)
    private static let ivLen = 12
    private static let tagLen = 16

    private static let lock = NSLock()
    private static var _cachedRuntime: String?

    static var isLoaded: Bool {
        lock.lock()
        defer { lock.unlock() }
        guard let s = _cachedRuntime else { return false }
        return !s.isEmpty
    }

    static var cachedRuntime: String? {
        lock.lock()
        defer { lock.unlock() }
        return _cachedRuntime
    }

    static func clear() {
        lock.lock()
        _cachedRuntime = nil
        lock.unlock()
    }

    static func loadFromRemote(key: String, hwid: String, completion: @escaping (Bool, String) -> Void) {
        let trimmed = key.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            DispatchQueue.main.async { completion(false, "กรุณาใส่คีย์ลิขสิทธิ์ก่อน") }
            return
        }
        let body: [String: Any] = [
            "key": trimmed,
            "hwid": hwid,
            "platform": "ios_macro",
            "client": "PBStealthGecko-marcroIOS",
            "app_version": (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String) ?? "",
            "game": "shootingpoint",
        ]
        guard let json = try? JSONSerialization.data(withJSONObject: body),
              let url = URL(string: License.server + "/api/v1/payload") else {
            DispatchQueue.main.async { completion(false, "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้") }
            return
        }
        fetchAttempt(url: url, body: json, attempt: 0, completion: completion)
    }

    private static func fetchAttempt(url: URL, body: Data, attempt: Int,
                                     completion: @escaping (Bool, String) -> Void) {
        var req = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalAndRemoteCacheData, timeoutInterval: 15)
        req.httpMethod = "POST"
        req.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        req.setValue("no-cache", forHTTPHeaderField: "Cache-Control")
        req.httpBody = body

        URLSession.shared.dataTask(with: req) { data, resp, _ in
            guard let http = resp as? HTTPURLResponse else {
                if attempt < 2 {
                    DispatchQueue.global().asyncAfter(deadline: .now() + 0.6 * Double(attempt + 1)) {
                        fetchAttempt(url: url, body: body, attempt: attempt + 1, completion: completion)
                    }
                } else {
                    DispatchQueue.main.async { completion(false, "โหลดระบบจากเซิร์ฟเวอร์ไม่สำเร็จ") }
                }
                return
            }

            if http.statusCode == 423 {
                let msg = serverMessage(data)
                DispatchQueue.main.async { completion(false, msg.isEmpty ? "ระบบปิดปรับปรุงชั่วคราว" : msg) }
                return
            }

            if http.statusCode == 401 || http.statusCode == 403 {
                let msg = serverMessage(data)
                DispatchQueue.main.async {
                    completion(false, msg.isEmpty ? "คีย์ไม่ถูกต้องหรือไม่มีสิทธิ์โหลดระบบ (HTTP \(http.statusCode))" : msg)
                }
                return
            }

            guard (200...299).contains(http.statusCode), let file = data, !file.isEmpty else {
                if attempt < 2 {
                    DispatchQueue.global().asyncAfter(deadline: .now() + 0.6 * Double(attempt + 1)) {
                        fetchAttempt(url: url, body: body, attempt: attempt + 1, completion: completion)
                    }
                } else {
                    DispatchQueue.main.async { completion(false, "โหลดระบบไม่สำเร็จ (HTTP \(http.statusCode))") }
                }
                return
            }

            /* IOS-5 / DEV_PLAN Phase 2.3: fail closed. The worker's POST /api/v1/payload
               always hashes the bytes it serves into x-payload-sha256, so a missing or
               malformed header means this response did not come from that path. This blob is
               the code-injection channel into the game origin, so "unknown" must never be
               executed. allowPayloadShaMissing exists only for the window where an old worker
               is still deployed; it defaults to false. */
            let serverSha = (http.value(forHTTPHeaderField: "X-Payload-Sha256") ?? "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            let actualSha = sha256Hex(file)
            if serverSha.count == 64 {
                if actualSha.caseInsensitiveCompare(serverSha) != .orderedSame {
                    NSLog("PBS_VAULT payload sha mismatch: got %@ want %@", String(actualSha.prefix(16)), String(serverSha.prefix(16)))
                    DispatchQueue.main.async { completion(false, "ตรวจสอบความถูกต้องของระบบไม่ผ่าน") }
                    return
                }
            } else if Prefs.bool("allowPayloadShaMissing", false) {
                NSLog("PBS_VAULT payload sha header absent, accepted by pref (%@)", String(actualSha.prefix(16)))
            } else {
                NSLog("PBS_VAULT payload sha header absent -> rejected")
                DispatchQueue.main.async { completion(false, "ไม่ได้รับรหัสยืนยันไฟล์ระบบ") }
                return
            }

            guard let plain = decryptVault(file), !plain.isEmpty else {
                DispatchQueue.main.async { completion(false, "ถอดรหัสระบบไม่สำเร็จ") }
                return
            }

            lock.lock()
            _cachedRuntime = plain
            lock.unlock()
            DispatchQueue.main.async { completion(true, "") }
        }.resume()
    }

    private static func serverMessage(_ data: Data?) -> String {
        guard let data = data, !data.isEmpty,
              let o = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return "" }
        let msg = (o["message"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if !msg.isEmpty { return msg }
        let reason = (o["reason"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
        if reason == "lockdown" { return "ระบบปิดปรับปรุงชั่วคราว" }
        return reason
    }

    private static func decryptVault(_ file: Data) -> String? {
        guard file.count > magic.count + ivLen + tagLen else { return nil }
        guard file.prefix(magic.count) == magic else { return nil }
        let ivStart = magic.count
        let ivEnd = ivStart + ivLen
        let tagStart = file.count - tagLen
        let iv = file.subdata(in: ivStart..<ivEnd)
        let ct = file.subdata(in: ivEnd..<tagStart)
        let tag = file.subdata(in: tagStart..<file.count)
        let keyBytes = SHA256.hash(data: Data("\(cert):\(salt)".utf8))
        do {
            let box = try AES.GCM.SealedBox(nonce: AES.GCM.Nonce(data: iv),
                                            ciphertext: ct,
                                            tag: tag)
            let plain = try AES.GCM.open(box, using: SymmetricKey(data: Data(keyBytes)), authenticating: aad)
            guard !plain.isEmpty else { return nil }
            return String(data: plain, encoding: .utf8)
        } catch {
            return nil
        }
    }

    private static func sha256Hex(_ data: Data) -> String {
        SHA256.hash(data: data).map { String(format: "%02x", $0) }.joined()
    }
}

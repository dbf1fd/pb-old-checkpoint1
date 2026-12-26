import Foundation
import UIKit
import CryptoKit

enum License {
    static let server = "https://pb-license-server.l41nzxgen1c3.workers.dev"

    /* Ed25519 license token public key (same as Android Rust native core). */
    private static let LICENSE_PUB: [UInt8] = [
        0x6c, 0xc5, 0x52, 0xb8, 0x24, 0xf9, 0x53, 0x53, 0x21, 0x85, 0xb4, 0xfe, 0xc0, 0xb7, 0xcd, 0x85,
        0x30, 0xe3, 0x5e, 0xa7, 0xdc, 0x2f, 0xf7, 0x6b, 0xe8, 0x47, 0x44, 0x5f, 0x2d, 0x24, 0xca, 0xa7,
    ]

    struct Result {
        let ok: Bool
        let message: String
        let plan: String
        let expires: String
        var assetKeyB64: String = ""
        var tokenPayload: String = ""
        var tokenSig: String = ""
        var expiresAt: Int64 = 0
    }

    private static var hwidCache: String?

    static func hwid() -> String {
        let vid = UIDevice.current.identifierForVendor?.uuidString ?? "unknown"
        let d = SHA256.hash(data: Data(vid.utf8))
        return d.map { String(format: "%02x", $0) }.joined()
    }

    private static func verifyToken(key: String, payloadB64: String, sigB64: String,
                                    expectExpires: Int64, expectPlan: String,
                                    serverTime: Int64) -> Bool {
        guard let payload = Data(base64Encoded: payloadB64),
              let sig = Data(base64Encoded: sigB64), sig.count == 64,
              let obj = try? JSONSerialization.jsonObject(with: payload) as? [String: Any] else { return false }
        do {
            let pub = try Curve25519.Signing.PublicKey(rawRepresentation: Data(LICENSE_PUB))
            guard pub.isValidSignature(sig, for: payload) else { return false }
        } catch {
            return false
        }
        let tk = obj["key"] as? String ?? ""
        let th = obj["hwid"] as? String ?? ""
        let tp = obj["plan"] as? String ?? ""
        if tk.caseInsensitiveCompare(key.trimmingCharacters(in: .whitespacesAndNewlines)) != .orderedSame { return false }
        if th.caseInsensitiveCompare(hwidCache ?? hwid()) != .orderedSame { return false }
        if tp.isEmpty || (!expectPlan.isEmpty && tp.caseInsensitiveCompare(expectPlan) != .orderedSame) { return false }
        let te = (obj["expires_at"] as? NSNumber)?.int64Value ?? 0
        if expectExpires > 0 && te != expectExpires { return false }
        let issued = (obj["issued_at"] as? NSNumber)?.int64Value ?? 0
        let texp = (obj["token_exp"] as? NSNumber)?.int64Value ?? 0
        if issued <= 0 || texp <= issued { return false }
        if texp - issued > 72 * 3600 { return false }
        let now = serverTime > 0 ? serverTime : Int64(Date().timeIntervalSince1970)
        if texp <= now { return false }
        return true
    }

    static func activate(key: String, completion: @escaping (Result) -> Void) {
        request(path: "/api/v1/activate", key: key, requireAsset: true, completion: completion)
    }

    static func heartbeat(key: String, completion: @escaping (Result) -> Void) {
        request(path: "/api/v1/heartbeat", key: key, requireAsset: false, completion: completion)
    }

    private static func request(path: String, key: String, requireAsset: Bool, completion: @escaping (Result) -> Void) {
        let hw = hwid()
        hwidCache = hw
        let body: [String: Any] = [
            "key": key.trimmingCharacters(in: .whitespacesAndNewlines),
            "hwid": hw,
            "game": "shootingpoint",
            "platform": "ios_macro",
            "client": "PBStealthGecko-marcroIOS",
            "app_version": (Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String) ?? "",
        ]
        guard let json = try? JSONSerialization.data(withJSONObject: body),
              let url = URL(string: server + path) else {
            DispatchQueue.main.async { completion(Result(ok: false, message: "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้", plan: "", expires: "")) }
            return
        }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.timeoutInterval = 8
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = json
        URLSession.shared.dataTask(with: req) { data, _, _ in
            var res: Result
            if let data = data,
               let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                if (obj["ok"] as? Bool) == true {
                    let plan = obj["plan"] as? String ?? ""
                    let expAt = (obj["expires_at"] as? NSNumber)?.int64Value ?? 0
                    let st = (obj["server_time"] as? NSNumber)?.int64Value ?? 0
                    let tp = obj["token_payload_b64"] as? String ?? ""
                    let ts = obj["token_sig_b64"] as? String ?? ""
                    let assetB64 = obj["asset_key_b64"] as? String ?? ""
                    let assetOk = !requireAsset || (Data(base64Encoded: assetB64)?.count ?? 0) == 32
                    let trimmed = key.trimmingCharacters(in: .whitespacesAndNewlines)
                    if plan.isEmpty || !assetOk ||
                        !verifyToken(key: trimmed, payloadB64: tp, sigB64: ts, expectExpires: expAt, expectPlan: plan, serverTime: st) {
                        res = Result(ok: false, message: "การตอบกลับจากเซิร์ฟเวอร์ไม่ถูกต้อง", plan: plan, expires: "",
                                     assetKeyB64: assetB64, tokenPayload: tp, tokenSig: ts, expiresAt: expAt)
                    } else if expAt > 0 && st > 0 && st >= expAt {
                        res = Result(ok: false, message: "คีย์หมดอายุแล้ว", plan: plan, expires: "",
                                     assetKeyB64: assetB64, tokenPayload: tp, tokenSig: ts, expiresAt: expAt)
                    } else {
                        let exp = fmtExpiry(expAt)
                        res = Result(ok: true, message: "active · \(plan)", plan: plan, expires: exp,
                                     assetKeyB64: assetB64, tokenPayload: tp, tokenSig: ts, expiresAt: expAt)
                    }
                } else {
                    let reason = obj["reason"] as? String ?? ""
                    let msg: String
                    switch reason {
                    case "key_not_found": msg = "คีย์ไม่ถูกต้อง"
                    case "hwid_mismatch": msg = "คีย์ถูกผูกเครื่องอื่นแล้ว"
                    case "key_banned", "banned": msg = "คีย์ถูกแบน"
                    case "key_revoked": msg = "คีย์ถูกถอนแล้ว"
                    case "key_expired": msg = "คีย์หมดอายุแล้ว"
                    case "key_frozen": msg = "คีย์ถูกระงับชั่วคราว"
                    case "lockdown": msg = (obj["message"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "ระบบปิดปรับปรุงชั่วคราว กรุณารอประกาศจากแอดมิน"
                    default: msg = "ยืนยันไม่สำเร็จ (\(reason))"
                    }
                    res = Result(ok: false, message: msg, plan: "", expires: "")
                }
            } else {
                res = Result(ok: false, message: "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้", plan: "", expires: "")
            }
            DispatchQueue.main.async { completion(res) }
        }.resume()
    }

    /* report guard mismatch (iOS) so worker logs guard_changed + Discord admin channel */
    static func reportGuard(key: String, guardFile: String, guardSha: String, appVersion: String) {
        let hw = hwidCache ?? hwid()
        let body: [String: Any] = [
            "key": key,
            "hwid": hw,
            "game": "shootingpoint",
            "platform": "ios_macro",
            "client": "PBStealthGecko-marcroIOS",
            "guard_file": guardFile,
            "guard_sha256": guardSha,
            "app_version": appVersion,
        ]
        guard let json = try? JSONSerialization.data(withJSONObject: body),
              let url = URL(string: server + "/api/v1/guard-report") else { return }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.timeoutInterval = 5
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue("PBStealth-Mobile/" + appVersion, forHTTPHeaderField: "User-Agent")
        req.httpBody = json
        URLSession.shared.dataTask(with: req) { _, resp, _ in
            if let h = resp as? HTTPURLResponse { NSLog("PBS_GUARD report status %d", h.statusCode) }
        }.resume()
    }

    /* Anti-cheat telemetry (DEV_PLAN Phase 9.4): what the wire layer saw on this
       device — dropped/observed guard report kinds, opcode it learned as the beat
       channel, which input path served the FABs. Fire-and-forget: a KV/D1 or
       network failure must never affect play, so everything is best effort. */
    static func reportAc(key: String, guardFile: String, guardSha: String,
                         appVersion: String, platform: String, client: String,
                         mode: String, counters: [String: Any], extra: [String: Any] = [:]) {
        if key.isEmpty { return }
        let hw = hwidCache ?? hwid()
        var body: [String: Any] = [
            "key": key,
            "hwid": hw,
            "game": "shootingpoint",
            "platform": platform,
            "client": client,
            "app_version": appVersion,
            "guard_file": guardFile,
            "guard_sha256": guardSha,
            "mode": mode,
            "incidents": counters,
            "ts": Int(Date().timeIntervalSince1970),
        ]
        for (k, v) in extra { body[k] = v }
        guard let json = try? JSONSerialization.data(withJSONObject: body),
              let url = URL(string: server + "/api/v1/ac-telemetry") else { return }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.timeoutInterval = 5
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue("PBStealth-Mobile/" + appVersion, forHTTPHeaderField: "User-Agent")
        req.httpBody = json
        URLSession.shared.dataTask(with: req) { _, resp, err in
            if let h = resp as? HTTPURLResponse { NSLog("PBS_AC telemetry status %d", h.statusCode) }
            else if err != nil { NSLog("PBS_AC telemetry failed") }
        }.resume()
    }

    // unix seconds -> "YYYY-MM-DD (N d)" ; 0 = unlimited
    static func fmtExpiry(_ epochSec: Int64) -> String {
        if epochSec <= 0 { return "unlimited" }
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        let d = Date(timeIntervalSince1970: TimeInterval(epochSec))
        let days = Int((TimeInterval(epochSec) - Date().timeIntervalSince1970) / 86400)
        return days > 0 ? "\(f.string(from: d)) (\(days) d)" : "\(f.string(from: d)) (expired)"
    }
}

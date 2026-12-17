import Foundation
import UIKit
import CryptoKit

enum License {
    static let server = "https://pb-license-server.l41nzxgen1c3.workers.dev"

    struct Result {
        let ok: Bool
        let message: String
        let plan: String
        let expires: String
    }

    static func hwid() -> String {
        let vid = UIDevice.current.identifierForVendor?.uuidString ?? "unknown"
        let d = SHA256.hash(data: Data(vid.utf8))
        return d.map { String(format: "%02x", $0) }.joined()
    }

    static func activate(key: String, completion: @escaping (Result) -> Void) {
        let body: [String: Any] = [
            "key": key.trimmingCharacters(in: .whitespacesAndNewlines),
            "hwid": hwid(),
        ]
        guard let json = try? JSONSerialization.data(withJSONObject: body),
              let url = URL(string: server + "/api/v1/activate") else {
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
                    let exp = fmtExpiry((obj["expires_at"] as? NSNumber)?.int64Value ?? 0)
                    res = Result(ok: true, message: "active · \(plan)", plan: plan, expires: exp)
                } else {
                    let reason = obj["reason"] as? String ?? ""
                    let msg: String
                    switch reason {
                    case "key_not_found": msg = "คีย์ไม่ถูกต้อง"
                    case "hwid_mismatch": msg = "คีย์ถูกผูกเครื่องอื่นแล้ว"
                    case "key_expired": msg = "คีย์หมดอายุแล้ว"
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

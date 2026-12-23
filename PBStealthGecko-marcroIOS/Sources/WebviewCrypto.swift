import Foundation
import CryptoKit

// PBWV2 | salt(16) | iv(12) | ciphertext+tag (AES-256-GCM).
// Same derivation as PBStealthMobile/scripts/obfuscate.mjs; key material is split
// constants (Android release cert digest + pepper) because iOS sideload re-signs
// the app with a changing certificate.
enum WebviewCrypto {
    private static let certDigestHex = "f1a65087f68ca03ef376a336fca9afb59602cad57bc3b0b48a5df45b58fc8b12"
    private static let pepperHex = "cb8c3147796047eb6b7005fa91c60aad2fac81c491381dda4b3f1de82bcea86c"

    private static func hex(_ s: String) -> Data {
        var out = Data(capacity: s.count / 2)
        var i = s.startIndex
        while i < s.endIndex, let j = s.index(i, offsetBy: 2, limitedBy: s.endIndex) {
            if let b = UInt8(s[i..<j], radix: 16) { out.append(b) }
            i = j
        }
        return out
    }

    static func decrypt(_ data: Data) -> Data? {
        if data.count > 5 + 12 + 16 && data.prefix(5) == Data("PBWV4".utf8) {
            guard let key = AssetKeyStore.load() else { return nil }
            let iv = data.subdata(in: 5..<17)
            let header = data.subdata(in: 0..<17)
            let body = data.subdata(in: 17..<data.count)
            let ct = body.prefix(body.count - 16)
            let tag = body.suffix(16)
            do {
                let box = try AES.GCM.SealedBox(nonce: AES.GCM.Nonce(data: iv),
                                                ciphertext: ct,
                                                tag: tag)
                return try AES.GCM.open(box, using: SymmetricKey(data: key), authenticating: header)
            } catch {
                return nil
            }
        }
        // Legacy PBWV2 (pre-v4.5 asset) kept for old builds.
        guard data.count > 5 + 16 + 12 + 16 else { return nil }
        guard data.prefix(5) == Data("PBWV2".utf8) else { return nil }
        let salt = data.subdata(in: 5..<21)
        let iv = data.subdata(in: 21..<33)
        let header = data.subdata(in: 0..<33)
        let body = data.subdata(in: 33..<data.count)
        let ct = body.prefix(body.count - 16)
        let tag = body.suffix(16)
        var km = Data()
        km.append(hex(certDigestHex))
        km.append(salt)
        km.append(hex(pepperHex))
        km.append(Data("PBStealth.WebView.v2".utf8))
        let key = SHA256.hash(data: km)
        do {
            let box = try AES.GCM.SealedBox(nonce: AES.GCM.Nonce(data: iv),
                                            ciphertext: ct,
                                            tag: tag)
            let plain = try AES.GCM.open(box, using: SymmetricKey(data: Data(key)), authenticating: header)
            return plain
        } catch {
            return nil
        }
    }
}

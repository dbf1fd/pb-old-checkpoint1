import Foundation
import Security

/* Server-issued per-build asset key (32 bytes) stored in the device keychain
   (device-only, not synced), equivalent of Android AssetKeyStore. */
enum AssetKeyStore {
    private static let service = "com.yurur.pbstealth.assetkey"
    private static let account = "asset_key_v1"

    static func store(_ raw: Data) -> Bool {
        guard raw.count == 32 else { return false }
        let base: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(base as CFDictionary)
        var q = base
        q[kSecValueData as String] = raw
        q[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        return SecItemAdd(q as CFDictionary, nil) == errSecSuccess
    }

    static func load() -> Data? {
        let q: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var out: AnyObject?
        let r = SecItemCopyMatching(q as CFDictionary, &out)
        guard r == errSecSuccess, let d = out as? Data, d.count == 32 else { return nil }
        return d
    }
}

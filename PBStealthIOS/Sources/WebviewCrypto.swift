import Foundation
import CommonCrypto

enum WebviewCrypto {
    static let keyB64 = "TW2OmQoCoX/SJA6aQsXEoD6Lszh22rZ8EOhjftkSZ0o="
    static let ivB64 = "K/4TA5r2i/JPyVaHLb+SIQ=="

    static func decrypt(_ data: Data) -> Data? {
        guard let key = Data(base64Encoded: keyB64), let iv = Data(base64Encoded: ivB64) else { return nil }
        var out = Data(count: data.count + kCCBlockSizeAES128)
        var outLen = 0
        let outCap = out.count
        let inCount = data.count
        let status = out.withUnsafeMutableBytes { outPtr -> CCCryptorStatus in
            data.withUnsafeBytes { inPtr in
                key.withUnsafeBytes { keyPtr in
                    iv.withUnsafeBytes { ivPtr in
                        CCCrypt(CCOperation(kCCDecrypt),
                                CCAlgorithm(kCCAlgorithmAES),
                                CCOptions(kCCOptionPKCS7Padding),
                                keyPtr.baseAddress, kCCKeySizeAES256,
                                ivPtr.baseAddress,
                                inPtr.baseAddress, inCount,
                                outPtr.baseAddress, outCap,
                                &outLen)
                    }
                }
            }
        }
        guard status == kCCSuccess else { return nil }
        return out.prefix(outLen)
    }
}

import UIKit

enum Prefs {
    private static var d: UserDefaults { UserDefaults.standard }
    static func bool(_ k: String, _ def: Bool) -> Bool { d.object(forKey: k) == nil ? def : d.bool(forKey: k) }
    static func int(_ k: String, _ def: Int) -> Int { d.object(forKey: k) == nil ? def : d.integer(forKey: k) }
    static func string(_ k: String, _ def: String) -> String { d.string(forKey: k) ?? def }
    static func set(_ k: String, _ v: Any) { d.set(v, forKey: k) }
    static func strings(_ k: String) -> Set<String> { Set(d.stringArray(forKey: k) ?? []) }
    static func setStrings(_ k: String, _ v: Set<String>) { d.set(Array(v).sorted(), forKey: k) }
}

func rgb(_ r: Int, _ g: Int, _ b: Int) -> UIColor {
    UIColor(red: CGFloat(r) / 255, green: CGFloat(g) / 255, blue: CGFloat(b) / 255, alpha: 1)
}

// accepts 0xRRGGBB or 0xAARRGGBB (alpha bits ignored)
func colorFromArgb(_ v: Int) -> UIColor {
    rgb((v >> 16) & 0xFF, (v >> 8) & 0xFF, v & 0xFF)
}

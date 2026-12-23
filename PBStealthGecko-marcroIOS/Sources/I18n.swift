import Foundation

enum I18n {
    static var lang: String { Prefs.string("lang", "th") }

    private static let STR: [String: String] = [
        "esp": "ESP|ESP", "espOn": "เปิด ESP|Enable ESP", "box": "กล่อง|Box",
        "skeleton": "โครงกระดูก|Skeleton", "name": "ชื่อ|Name", "hpBar": "หลอด HP|HP bar",
        "appearance": "ลักษณะ|Appearance", "showAlly": "แสดงทีมเรา (ปิด = ศัตรูอย่างเดียว)|Show allies (off = enemies only)",
        "showHud": "แสดงข้อความสถานะ|Show status text", "textSize": "ขนาดตัวอักษร|Text size",
        "colors": "สี — แตะเพื่อเลือกเอง|Colors — tap to pick", "cEnemy": "สีศัตรู|Enemy",
        "cAlly": "สีทีมเรา|Ally", "cSkel": "สีโครงกระดูก|Skeleton",
        "aim": "Aim|Aim", "aimOn": "เปิด Aim|Enable Aim", "aimMode": "โหมดล็อก|Lock mode",
        "aimLockAuto": "Auto (nearest)|Auto (nearest)", "fov": "FOV (px)|FOV (px)",
        "aimHold": "กดค้างเพื่อเล็ง|Hold to aim",
        "holdAlways": "ตลอด|Always", "holdFire": "ยิง (เมาส์/ยิง)|Fire", "holdKey2": "กดปุ่ม|Key",
        "holdKey": "ปุ่มค้าง|Hold key", "tapPress": "(แตะ → กดปุ่ม)| (tap → press)", "pressKey": "กดปุ่ม…|press a key…",
        "mRight": "เมาส์ขวา|Mouse R", "mMid": "เมาส์กลาง|Mouse M",
        "speed": "ความสมูธ (ต่ำ=ช้า สูง=เร็ว)|Smoothness (low=slow, high=fast)",
        "showFov": "แสดงวง FOV|Show FOV circle", "noWall": "ไม่ล็อกทะลุกำแพง|No wall-lock",
        "excl": "ยกเว้นกระดูก (โหมด auto)|Exclude bones (auto)", "license": "License|License",
        "language": "ภาษา|Language", "unlimited": "ไม่หมดอายุ|no expiry", "notlic": "ยังไม่ activate|not activated",
        "turbo": "TURBO|TURBO",
        "fastReload": "เปิดรีโหลดกระสุนเร็ว|Fast ammo reload", "fastReloadLvl": "ระดับรีโหลด|Reload level",
        "fastSwap": "เปิดสลับอาวุธเร็ว|Fast weapon swap", "fastSwapLvl": "ระดับสลับอาวุธ|Swap level",
        "noRecoil": "RCS ชดเชยแรงดีด (อ่านค่าปืน)|RCS recoil control (read-only)", "noRecoilLvl": "ระดับลดแรงดีด|Recoil level",
        "noSpread": "กระสุนตรง (No Spread)|No spread", "noSpreadLvl": "ระดับลดการกระจาย|Spread level",
        "showGuard": "แสดงสถานะความปลอดภัยมุมซ้ายบน|Show Shield status",
        "dataTitle": "ล้างข้อมูล|CLEANUP",
        "cleanAll": "ล้างข้อมูลคลิกเดียว (แคช + ลายนิ้ว + โปรไฟล์)|1-Click Clean (cache + fingerprint + profile)",
        "cleanDesc": "ปิดเบราว์เซอร์เกม ล้างแคช ล้างลายนิ้วอุปกรณ์/MAC ที่ปลอมไว้ แล้วรีเซ็ตโปรไฟล์ให้เป็นตัวตนใหม่|Closes the game browser, clears cache, clears the spoofed device/MAC fingerprint, then resets the profile to a new identity.",
        "cleanConfirmTitle": "ล้างข้อมูลคลิกเดียว|1-Click Clean",
        "cleanConfirmMsg": "ปิดเกม ล้างแคช ล้างลายนิ้วอุปกรณ์/MAC ที่ปลอมไว้ แล้วรีเซ็ตโปรไฟล์ให้เป็นตัวตนใหม่\n\nข้อมูลที่ล้างแล้วกู้คืนไม่ได้ และเกมจะกลับไปหน้าแรก|Closes the game, clears cache, clears the spoofed device/MAC fingerprint, then resets the profile to a new identity.\n\nThis cannot be undone and the game will reload from a fresh profile.",
        "cleanRun": "ล้างข้อมูล|Clean",
        "cleanCancel": "ยกเลิก|Cancel",
        "cleanDone": "ล้างข้อมูลแล้ว — เกมจะโหลดใหม่|Data cleared — reloading game",
        "ok": "ตกลง|OK", "close": "ปิด|Close",
    ]

    static func t(_ k: String) -> String {
        guard let p = STR[k] else { return k }
        let a = p.split(separator: "|", omittingEmptySubsequences: false).map(String.init)
        if lang == "en" { return a.count > 1 ? a[1] : a[0] }
        return a[0]
    }
}

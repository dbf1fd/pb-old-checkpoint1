# ROGMacroIOS — standalone iOS app (WKWebView host + ROG trigger/macro overlay)

แอป iOS เดี่ยวที่เปิดเกมเว็บ `https://shootingpoint.xyz/` ใน WKWebView (เอนจินเว็บของ iOS)
พร้อมระบบทริกเกอร์/มาโคร ROG (ปุ่มลอย โปรไฟล์ ไทม์ไลน์ มัลติทัช 4 นิ้ว และ license gate) จาก `ROGMacroOverlayIOS/Sources`

## โครงสร้าง
- `Sources/ROGEntry.m`, `ROGOverlayUI.m`, `ROGMacroEngine.m`, `ROGProfileModel.m`, `ROGTouchInjector.m`, `ROGLicenseGate.m` — คัดลอกจาก ROGMacroOverlayIOS (constructor แสดง overlay/license หลังแอป active 1.5 วิ)
- `Sources/ROGAppDelegate.swift`, `ROGSceneDelegate.swift`, `ROGGameViewController.swift` — app shell + WKWebView (landscape, Safari UA ผ่าน Cloudflare, จำกัด host shootingpoint.xyz/discord/google/cloudflare)
- `project.yml` — XcodeGen (bundle `com.yorur.rogmacro`, iOS 15+, v1.2.0)
- **License:** `ROGLicenseGate` ใช้ server `pb-license-server.l41nzxgen1c3.workers.dev` (`game: shootingpoint`, `platform: ios_macro`) heartbeat 5 นาที

## บิลด์
- Codemagic workflow: `ios-rog-macro-unsigned` (root `codemagic.yaml`) → artifact `ROGMacroIOS/dist/ROGMacroIOS-unsigned.ipa`
- หรือบน macOS: `cd ROGMacroIOS && xcodegen generate && xcodebuild ...`

## หมายเหตุ
- ยังไม่ได้ทดสอบบนเครื่อง iOS จริง: การฉีด UITouch/IOHIDEvent เข้า WKWebView (`ROGTouchInjector`) ต้องยืนยันบนอุปกรณ์
- คีย์สำหรับขาย: สร้างใน admin เลือกเกม shootingpoint + แพลตฟอร์ม iOS มาโคร (`ios_macro`) และปลดล็อก HWID ถ้าต้องการให้ใช้ได้ทุกเครื่อง

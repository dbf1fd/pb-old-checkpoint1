# ROGMacroOverlayIOS — Standalone iOS `.ipa` (WKWebView + ROG Trigger & Macro)

แอป iOS เดี่ยว (บิลด์เป็นไฟล์ `.ipa` พร้อมลงได้เลย ไม่ต้องหา `.ipa` เกมมาฉีด `.dylib`) ใช้เอนจิ้น **WKWebView (WebKit)** ของ iOS เปิดเว็บเกม Shooting Point / SFGO / PBMobile / SDPLUS หรือ URL เกมอื่นแบบเต็มจอ 120Hz พร้อมระบบทริกเกอร์และมาโครฝังในตัว

## ฟีเจอร์
- **WKWebView Fullscreen Gaming Engine**: เปิด `https://shootingpoint.xyz/` อัตโนมัติ เปลี่ยนเว็บเกมหรือกรอก URL เองได้จากเมนูหมาป่า (`เว็บเกม`)
- **Multi-Touch DOM/Pointer Bridge (`ROGTouchInjector`)**: ยิง `TouchEvent` + `PointerEvent` แยก `pointerId` (100–103) เข้าเว็บเกมตรงๆ ด้วย Public WebKit API — **เดินนิ้วซ้าย + กดค้างนิ้วขวา + มาโครหลายจุดพร้อมกันได้ 100%** ไม่ตัดนิ้ว และไม่ใช้ Private API ที่เสี่ยงพังตาม iOS ใหม่
- **Cyber Wolf Edge-Peeking Overlay (`ROGOverlayUI`)**: สไปรต์หมาป่าเกาะขอบ บน/ซ้าย/ขวา (`ic_wolf_top/left/right.png`), 5 รูปแบบปุ่มกดยิง, โหมดย้ายปุ่มเฉพาะโปรไฟล์ที่เลือก, ไทม์ไลน์มาโคร, สไลเดอร์ขนาดปุ่ม / ความทึบปุ่ม / ความทึบหมาป่า
- **License Gate (`ROGLicenseGate`)**: เชื่อม `pb-license-server.l41nzxgen1c3.workers.dev` (`game: shootingpoint`, `platform: ios_macro`) พร้อม heartbeat ทุก 5 นาที

## วิธีบิลด์ `.ipa`
### 1. บน macOS (มี Xcode)
```bash
cd ROGMacroOverlayIOS
chmod +x scripts/build-ipa.sh
./scripts/build-ipa.sh
# ได้ไฟล์ build/ROGMacroOverlayIOS-unsigned.ipa
```

### 2. บน Cloud (Codemagic)
ใช้ `ROGMacroOverlayIOS/codemagic.yaml` (workflow `build-rog-macro-ipa`) -> โหลด `ROGMacroOverlayIOS-unsigned.ipa` จาก Artifacts แล้ว Sign ติดตั้งผ่าน ESign / KSign / Sideloadly / AltStore / TrollStore ได้เลย

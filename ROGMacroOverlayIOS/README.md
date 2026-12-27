# ROGMacroOverlayIOS (`.dylib` สำหรับฉีดลง `.ipa` เกม Non-Jailbreak)

โปรเจกต์ iOS Native (Objective-C, ARC, ไม่มี dependency ภายนอก) คอมไพล์เป็น `ROGMacroOverlay.dylib` เพื่อฉีดลง `.ipa` ของเกมใดก็ได้ (Shooting Point, Free Fire, PUBG ฯลฯ) แล้วติดตั้งผ่าน ESign / KSign / Sideloadly / Scarlet / TrollStore

## ฟีเจอร์
- **In-Process Multi-Touch (`ROGTouchInjector`)**: ยิง `UITouch` + `IOHIDEvent` แยกนิ้วจำลอง (4 slots) ตรงเข้าหน้าต่างเกม — เดินนิ้วซ้าย + กดค้างนิ้วขวา + มาโครหลายจุดพร้อมกันได้ 100% ไม่ตัดนิ้ว
- **Pass-Through Floating Window (`ROGOverlayUI`)**: ไอคอนหมาป่าเกาะขอบบน/ซ้าย/ขวา, 5 รูปแบบปุ่มกดยิง, โหมดย้ายปุ่มเฉพาะโปรไฟล์ที่เลือก, ไทม์ไลน์มาโคร, สไลเดอร์ขนาดปุ่ม / ความทึบปุ่ม / ความทึบหมาป่า
- **License Gate (`ROGLicenseGate`)**: เชื่อม `pb-license-server.l41nzxgen1c3.workers.dev` (`game: shootingpoint`, `platform: ios_macro`) พร้อม heartbeat ทุก 5 นาที

## วิธีบิลด์ `.dylib`
### 1. บน macOS (มี Xcode Command Line Tools)
```bash
cd ROGMacroOverlayIOS
make
# ได้ไฟล์ build/ROGMacroOverlay.dylib
```

### 2. บน Cloud (Codemagic)
ใช้ไฟล์ `ROGMacroOverlayIOS/codemagic.yaml` รัน workflow `build-rog-macro-dylib` แล้วโหลด `ROGMacroOverlay.dylib` จาก Artifacts

## วิธีฉีดลง `.ipa`
- **ผ่าน ESign / KSign / Sideloadly (ง่ายสุด):** นำเข้า `.ipa` เกม -> เพิ่ม Library/Dylib เลือก `ROGMacroOverlay.dylib` -> กด Sign & Install (ถ้าอยากใช้รูปหมาป่า ใส่ `ic_wolf_top.png` ลงใน `.app` ด้วยได้)
- **ผ่านสคริปต์บน macOS:**
  ```bash
  chmod +x scripts/inject-ipa.sh
  ./scripts/inject-ipa.sh ShootingPoint.ipa ShootingPoint-ROGMacro.ipa
  ```

# ROG Trigger & Macro (ROGMacroOverlay)

แอปทริกเกอร์ + มาโครสำหรับ Android (AccessibilityService ล้วน ไม่ใช้ ADB bridge / /dev/input) พร้อมระบบคีย์จาก `pb-license-server`

- version: 1.2.0 (versionCode 3)
- package: `com.yorur.rogmacro`
- APK debug: `app/build/outputs/apk/debug/app-debug.apk`

## เปิดใช้งาน / การขาย

1. Admin สร้างคีย์ที่ `https://pb-license-server.l41nzxgen1c3.workers.dev/admin`
   - เกม: `shootingpoint`
   - แพลตฟอร์ม: `APK มาโคร` (`android_macro`)
   - **ปล่อย "ล็อก HWID กับเครื่องแรก" ออกถ้าต้องการให้คีย์เปิดได้ทุกเครื่อง** (ถ้าไม่ปล่อย คีย์จะผูกเครื่องแรกที่เปิด)
2. ลูกค้าเปิดแอป กรอกคีย์ กด "เปิดใช้งาน" (ต้องมีเน็ตครั้งแรก)
3. แอปเก็บคีย์ใน `rog_macro_license` และเช็ค heartbeat ทุก 5 นาที: คีย์ถูกระงับ/หมดอายุ → แอปเด้งกลับหน้าใส่คีย์และซ่อนปุ่มลอยทันที
4. ใช้งาน: เปิดสิทธิ์ Overlay + Accessibility แล้วจึงทำงาน (ปุ่มลอยอยู่เหนือเกม, ปุ่มเพิ่มเสียงกดค้างวน–ปล่อยหยุด, ปุ่มจอกดเริ่ม/หยุด)

## สถาปัตยกรรมไฟล์สำคัญ

- `LicenseGate.java` — activate/heartbeat HTTP ไปที่ `/api/v1/activate` และ `/api/v1/heartbeat` (game=shootingpoint, platform=android_macro, client=ROGMacroOverlay), hwid = SHA-256(android_id + per-install UUID)
- `MainActivity.java` — หน้า license gate (กรอกคีย์) + dashboard เดิม
- `MacroAccessibilityService.java` — เช็ค `LicenseGate.isLicensed` ก่อนแสดง overlay/รับปุ่ม, ผูก lost-listener เพื่อซ่อน overlay เมื่อคีย์หลุด
- `GestureMacroExecutor.java` — ยิง gesture แบบจบในตัวต่อ chunk (ไม่ใช้ `continueStroke` ข้าม gesture) ทำให้โหมดกดค้างทำงานบน Android 8/9+
- `GestureTimeline.java`, `TriggerProfile.java`, `TriggerOverlayManager.java` — โปรไฟล์/ไทม์ไลน์/ปุ่มลอย

## Build

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
$env:ANDROID_HOME='C:\Users\YoruDekD\AppData\Local\Android\Sdk'
& 'C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat' -p ROGMacroOverlay :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon
```

## ข้อจำกัดที่รู้

- คีย์ที่ยัง "ล็อก HWID" อยู่จะเปิดได้เครื่องเดียว (ตั้งใจ) — ต้องปลดล็อกใน admin ต่อคีย์/ตอนสร้างคีย์
- heartbeat ออฟไลน์จะใช้วันหมดอายุที่บันทึกไว้ต่อได้จนถึงวันหมดอายุ
- `shortcut: ` gesture ถูกแบ่งเฉพาะช่วงที่ข้อมูลทัชไม่ทับกัน; ปล่อยค้างระหว่างคีย์ gesture ที่กำลังเล่นจะหยุดหลังจบ chunk ปัจจุบัน (ปกติ ≤ หลายร้อย ms)

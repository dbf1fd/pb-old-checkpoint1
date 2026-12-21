---
title: License, Encryption & OTA Update
tags: [module, license, security, ota]
category: Security
layer: Backend & Distribution
status: active
risk: high
platforms: [PC, Android, iOS]
key_files: "LicenseClient.cs, UpdateService.cs, LicenseClient.java, GuardPolicyClient.java, sync-webview.mjs"
---

# 05 — โมดูล License, การเข้ารหัส และ OTA Update

เชื่อมโยงกับ: [[00-Home-Map]] · [[04-Guard-and-Stealth]] · [[06-Platform-PC]] · [[07-Platform-Android]] · [[08-Platform-iOS]]

## 1. ระบบยืนยันคีย์ (Ed25519)
- ฝั่ง [[06-Platform-PC]] ฝัง Rust DLL (`pbstealth_license_core.dll`) สำหรับตรวจลายเซ็น token
- ฝั่ง [[07-Platform-Android]] ปัจจุบัน (`PBStealthGecko` v0.3.1 build 6): `LicenseClient.java` เรียก `/api/v1/activate` และ `/api/v1/heartbeat` ทุก 60 วินาที; หน้าใส่คีย์ซ่อนข้อความ license server และบังคับใส่คีย์ใหม่ทุกครั้งที่เปิดแอป; มี `Ed25519.java` ตรวจ token
- ฝั่ง [[08-Platform-iOS]] ยืนยันคีย์ผ่าน `/api/v1/activate` เพื่อรับ `asset_key_b64` มาถอดรหัส `webview.bin`

## 2. Signed Guard Policy & รายงานสถานะ
- Worker ให้บริการ `/api/v1/guard-policy` (ECDSA P-256) และ `/api/v1/guard-report`
- Android: `GuardPolicyClient.java` ตรวจลายเซ็น ECDSA P-256 ก่อนใช้, cache ใน `SharedPreferences`, refresh ทุก 5 นาที / ตอน resume / ปุ่มอัปเดตเอง
- PC/iOS: `GuardPolicy.cs` / `GuardPolicy.swift` — ดู [[04-Guard-and-Stealth]]

## 3. การป้องกันโค้ด (Obfuscation & Encryption)
- **PC:** `Obfuscar` ซ่อน string + เปลี่ยนชื่อ symbol ก่อนแพ็กเป็น Single-File `.exe` (`scripts/release.ps1`)
- **Android ปัจจุบัน:** GeckoView host + WebExtension (`background.js` minify จาก `src-readable/background.js`); release build เปิด `minifyEnabled`/`shrinkResources`; ไม่ใช้ `webview.bin` แบบ `PBStealthMobile` เดิมที่ถูกลบแล้ว
- **iOS:** เข้ารหัส `webview_bridge.js + page.js` ด้วย AES-256-GCM (`PBWV4` `webview.bin`) และซิงก์ SHA-256 ผ่าน `PBStealthIOS/scripts/sync-webview.mjs`

## 4. OTA Update & Browser Cleaner
- PC: ตรวจเวอร์ชันอัปเดตอัตโนมัติ (เซ็นลายเซ็น) + ปุ่มล้างแคช/คุกกี้/Storage สะอาด (`Cleaner.cs`, `ProfileRuntime.wipe`)
- Android: ยังไม่มี OTA; `UNBAN BROWSER` อยู่เฉพาะหน้าใส่คีย์และล้างเฉพาะข้อมูล GeckoView (`StorageController.clearData(ClearFlags.ALL)`); บิลด์ส่งลูกค้าแบบแมนนวล (APK local, ไม่อยู่ใน git)

## ไฟล์ที่เกี่ยวข้อง
- `PBStealth/LicenseClient.cs` · `UpdateService.cs` · `Cleaner.cs` · `AntiTamper.cs`
- `native/license_core` · `PBStealthIOS/scripts/sync-webview.mjs`
- `PBStealthGecko/app/src/main/java/com/yorur/pbstealthgecko/LicenseClient.java` · `GuardPolicyClient.java` · `Ed25519.java`

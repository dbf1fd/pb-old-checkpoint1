---
title: Platform — Android (PBStealthGecko)
tags: [platform, android, mobile, gecko]
category: Platform
layer: Client Host
status: active
risk: high
platforms: [Android]
key_files: "MainActivity.java, GuardPolicyClient.java, LicenseClient.java, EspOverlayView.java, src-readable/background.js"
---

# 07 — แพลตฟอร์ม Android (`PBStealthGecko`)

เชื่อมโยงกับ: [[00-Home-Map]] · [[01-ESP-and-PVS]] · [[02-Aim-and-Trigger]] · [[03-Weapon-Mods]] · [[04-Guard-and-Stealth]] · [[05-License-and-OTA]]

## สถานะล่าสุด (v0.3.4 — 2026-12-21)
- **แทนที่ `PBStealthMobile` เดิม** ซึ่งถูกลบออกจาก repo แล้ว; Android ปัจจุบันคือ `PBStealthGecko/`
- **Host:** Java + **GeckoView 162** (`org.mozilla.geckoview:geckoview:162.0.20261214154921`) โหลด `https://shootingpoint.xyz/` โดยตรง (ปิด remote debugging)
- **App identity:** `com.yorur.pbstealthgecko`, minSdk 26, targetSdk 35, compileSdk 37.2, launcher label `YORUR5R5 PBMTH-v0.3.4 (MOBILE)` + adaptive/legacy icon `@mipmap/ic_launcher` (ใช้ `gamepanel_logo` เป็นโลโก้)
- **Embedded WebExtension `pbgecko@local`:** `assets/pbgecko_ext/manifest.json` + `content.js` (obfuscate) + loader `background.js` + `bg.dat` (obfuscated `background.js` เข้ารหัส AES-256-GCM; `AssetVault.java` ถอดใน memory เมื่อ loader ส่ง `pb_boot` ผ่าน native port); รัน `probeMain` / `aimStep` ใน `MAIN` world ผ่าน `browser.scripting.executeScript`
- **Hardening:** R8 (`minifyEnabled true`, `shrinkResources true`, `-repackageclasses 'a'`, `-allowaccessmodification`, `-overloadaggressively`, ลบ `SourceFile`) + JS `javascript-obfuscator` (RC4 string array + hex identifiers + control-flow flattening) + AES-256-GCM asset vault (`bg.dat`, CSP `unsafe-eval` สำหรับ loader)
- **Native overlay & controls:** `EspOverlayView.java`, `FloatingControlView.java`, `EspSettings.java`, `BodyMapView.java`, `GuardPolicy.java`, `Hud*.java`, `BrandView.java`

## Guard & Remote Policy
- `background.js` intercept stream `https://shootingpoint.xyz/bundle/pb-guard-*.js` และแก้ top-level แบบเดียวกับ PC โดยไม่แตะ body ของฟังก์ชันใน `pb.attest`
- Pin ปัจจุบัน: `pb-guard-hF8O43YM.js` / `aeddb0effbc994ee4cf5ee9c9acff8089fb5b2a4286887b4cadf68194eae73e2`
- `GuardPolicyClient.java` ดึง signed policy จาก `/api/v1/guard-policy` ตรวจลายเซ็น ECDSA P-256, cache ใน `SharedPreferences` (`pbgecko_guard_policy`), refresh ทุก 5 นาที / ตอน resume / ปุ่ม `อัปเดต Guard ทันที`
- ถ้า guard ไม่ตรง pin/policy: ส่งไฟล์ต้นฉบับต่อ และ `guardPassed=false` ทำให้ ESP/Aim รอ; รายงาน `guard_patched` + `/api/v1/guard-report` เมื่อ patch สำเร็จ
- ดูรายละเอียดใน [[04-Guard-and-Stealth]]

## License / Key Gate
- `LicenseClient.java`: `/api/v1/activate` (Ed25519) + `/api/v1/heartbeat` ทุก 60 วินาที + `/api/v1/guard-report`
- หน้าใส่คีย์: หัวเรื่อง `YORUR5R5 PBMTH-v0.3.1 (MOBILE)`, คำบรรยาย `ShootingPoint MOBILE`, ซ่อนข้อความ license server, บังคับใส่คีย์ใหม่ทุกครั้งที่เปิดแอป
- `UNBAN BROWSER` อยู่เฉพาะหน้าใส่คีย์: `StorageController.clearData(ClearFlags.ALL)` ล้างเฉพาะข้อมูล GeckoView (ไม่เปลี่ยน MAC/IP จริง)

## ฟีเจอร์ในเกม
- **ESP:** กรอบ/HP/ชื่อ/ระยะ/โครงกระดูก 16 ข้อต่อ 15 เส้น, FOV, crosshair, จุดล็อก + เส้นชี้เป้า, ตัวกรองสี/ทีม/ระยะ/ความทึบ; poll 25 ms + self-scheduling; DISPLAY แยก toggle สถานะ Guard; occlusion raycast ผ่าน RAPIER
- **AIM:** ปิดค่าเริ่มต้น; เลือกโหมด `ปุ่มยิงของเกม (ค่าเริ่มต้น)` หรือ `ปุ่ม AIM กดค้าง`; Smooth, FOV deg/px, กระดูกเป้า + BodyMap 10 ส่วนห้ามล็อก, Visible only, Lead, Track; ต้องผ่าน guard และแอปอยู่ foreground
- **FIRE + AIM:** `ctrlStep` รายงาน `gameFire: !!gameFire || !!finalFire` ทำให้ Aim โหมดปุ่มยิงเกมล็อกตอน FIRE กำลังยิงจริง (ไม่ล็อกตอนพัก/สับมีด) — ดู [[02-Aim-and-Trigger]]
- **ASSIST:** ปุ่มลอย FIRE + TRIG, เลือกปืนหลัก/รอง, ดีเลย์ -2000..2000 ms (step 1), FIRE macro ใช้ `inp.touch.sequenceKeys(-104, ["Digit3", "Digit1"])` (ปืนรอง `Digit2`) + fallback manual, `CTRL_MS = 20`
- **TURBO:** fast reload (`reloadPct` 0-90, บวกเข้า `abilities.reloadTime` cap 0.9, เปิด `fastReload` ทุกตระกูลปืน), fast swap (`ast.swK = 1 - swapPct/100` scale `switchTotal`/`switchTimer`), no recoil/no spread แบบ instance shadow; toggle ในแท็บ ไม่มีปุ่มลอย TURBO — ดู [[03-Weapon-Mods]]
- **UI:** แท็บ `ESP`, `AIM`, `TURBO`, `ช่วยเหลือ` (`ASSIST`), `DISPLAY`, `ปุ่ม` (`BUTTONS`), `ข้อมูล` (`INFO`); สไลเดอร์ step 1; แผงเมนู 420x380 dp โปร่ง 70% ค่าเริ่มต้น; สลับ EN/ไทย; ปุ่มปิดเกมยืนยันก่อน; Back ในเกมปิดเกม

## Build & Release (v0.3.4)
| ไฟล์ | ABI | versionCode | ขนาด | SHA-256 |
| --- | --- | --- | --- | --- |
| `dist\PBStealthGecko-v0.3.4.apk` | `arm64-v8a`, `armeabi-v7a` | 36 (`0.3.4`) | 169,482,299 bytes | `ea74c61197535d15ff7b83a3855cc03bf2036b150f5d12d747e56d77f214db0e` |
| `dist\PBStealthGecko-v0.3.3.apk` | `arm64-v8a`, `armeabi-v7a` | 34 (`0.3.3`) | 169,363,444 bytes | `1b5f6238a63b4ce6472d844a37390fe5a0d23fa9abac27d7d2ad2d7dae772e0f` |
| `dist\PBStealthGecko-v0.3.2.apk` | `arm64-v8a`, `armeabi-v7a` | 32 (`0.3.2`) | 169,310,196 bytes | `7031d618adb78bc9e0ab27b56cc5548476e09d1bde4f3dbe856555db76aed480` |
| `dist\PBStealthGecko-v0.3.1-emu.apk` | + `x86_64` | 31 (`0.3.1-emu`) | 251,903,015 bytes | `e1bb7ec4df43900d3efbce6b6ddab5c57bc34b781d391fb398a5ad8af500408d` |

- v0.3.4: obfuscate `background.js` (RC4 string array + hex identifiers + control-flow flattening) → AES-256-GCM `bg.dat` + loader `background.js` (`pb_boot` ผ่าน native port) + `AssetVault.java` ถอดใน memory + CSP `unsafe-eval`; bump `versionCode 36`, label `v0.3.4`; lint 0 error, sign v2+v3, zipalign 16KB, Java AES-GCM decrypt + Node loader eval test ผ่าน; ยังไม่ทดสอบบนเครื่องจริง (ข้อจำกัด: key อยู่ใน DEX ฝั่ง client, ไม่ใช่ commercial packer)
- v0.3.3: obfuscate `background.js` + `content.js` ด้วย `javascript-obfuscator` (RC4 string array + hex identifiers + control-flow flattening) + เพิ่ม R8 hardening (`-repackageclasses 'a'`, `-allowaccessmodification`, `-overloadaggressively`), zipalign 16 KB, v2+v3 verified
- v0.3.2: แก้ startup crash บน Android 15/17 — ย้าย `applyImmersive()` ไปหลัง `setContentView()` และครอบ `try/catch` ใน `applyImmersive()` + `addFlags()` (ยืนยันลูกค้าเครื่องจริงเปิดได้แล้ว)
- Build 9 (v0.3.1): อัป GeckoView 140 → 162 (Android 16/17, 16KB page, MessageQueue fix), minSdk 26, compileSdk 37.2, AGP 9.2.0, Gradle 9.4.1; ARM APK มี lib 15 ตัวต่อ ABI ครบ; lint 0 error
- Build 8: เลื่อน GeckoRuntime.create ไปหลังใส่คีย์, เพิ่ม crash report screen/handler, กัน prefs เก่าทำให้เด้ง; lint 0 error

- Build 7 แก้ launch crash บน Android 7.0/7.1 (API 24/25): guard `setImportantForAutofill` (API 26), เปลี่ยน `GuardPolicy.java` เป็น `android.util.Base64`, เพิ่ม `POST_NOTIFICATIONS`; lint 0 error

- เซ็นด้วย release keystore แบบ v2+v3 ผ่าน `apksigner verify`; สำเนาอยู่ที่ `C:\Users\YoruDekD\Documents\PB-old-checkpoint1\`
- ห้ามส่งไฟล์ `-emu.apk` ให้ลูกค้ามือถือ (สำหรับ BlueStacks/อีมูเท่านั้น)
- ติดตั้งทับ v0.3.1 เดิมได้; เครื่องที่เคยลง v0.3.0 หรือเก่ากว่า (debug signing) ต้องถอนก่อน
- `dist/`, `app/build/`, `.gradle/`, `keystore.properties`, `local.properties`, `release.keystore` ไม่อยู่ใน git; source commit `0123374` push ไป `origin/ios-v1.4.0-test` แล้ว

## ทดสอบแล้ว / ยังไม่ได้ทดสอบ
- ผ่านแบบ static/synthetic: build Release ทั้งสอง ABI, `node --check` + bun minify, `test_ctrl.js`, `test_fire_aim.js`, `test_probe.js`, `aapt dump badging`, ตรวจ `background.js` ภายใน APK, `apksigner verify`
- **ยังไม่ได้ทดสอบสดบนมือถือ/BlueStacks หรือในแมตช์จริงหลัง build 6** (ผู้ใช้แจ้งให้หยุดทดสอบบนเครื่องและจะเทสเอง): FIRE→AIM, ดีเลย์, ESP, guard patch, launcher icon/name
- ยังไม่มี aim key bind, NEVER LOCK สำหรับกระดูกเจาะจง (แผนภาพเฉพาะ Auto), OTA, plugin
- ฟีเจอร์เชิงรุก (AIM/FIRE/TRIG/TURBO) เสี่ยงโดนแบน; ไม่รับประกันความปลอดภัยบัญชี

## ไฟล์หลัก
- `PBStealthGecko/app/src/main/java/com/yorur/pbstealthgecko/MainActivity.java`
- `GuardPolicyClient.java` · `GuardPolicy.java` · `LicenseClient.java` · `Ed25519.java`
- `EspOverlayView.java` · `EspSettings.java` · `FloatingControlView.java` · `BodyMapView.java`
- `PBStealthGecko/src-readable/background.js`
- `PBStealthGecko/app/src/main/assets/pbgecko_ext/background.js` (loader ที่แพ็กเข้า APK), `bg.dat` (payload เข้ารหัส), `AssetVault.java`, `scripts/pack-ext.mjs`
- `PBStealthGecko/src-readable/background.js` (source of truth; รัน `node scripts\pack-ext.mjs` หลังแก้)
- `PBStealthGecko/README.md`
- `PBStealthGecko/PORTING.md` — porting / handoff guide (สถาปัตยกรรม, contracts, checklist, pitfalls)

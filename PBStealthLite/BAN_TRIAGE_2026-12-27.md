> Historical snapshot (03:13-04:16, 2026-12-27). Current PBStealthLite v1.1.1 state, builds, device-profile V3 and hashes: see `PBStealthLite/README.md`.

# PBStealthLite — ตรวจสถาปัตยกรรม + triage เหตุแบน 03:13 — 2026-12-27

## Target
- Repo: `C:\Users\YoruDekD\Documents\PB-old-checkpoint1` (branch `main`, local HEAD `0194a36a83c77a7380f0de9c674727b3b54cc5db`; `origin/main` = `312a1a8` อยู่ข้างหน้า 1 commit)
- Android package: `com.yorur.pbstealthlite` v`0.1.0-emu` (GeckoView 162, `PBStealthLite/app/`)
- Live guard policy (03:13:28 +07): seq `1798316008393`, file `slotCore-CSImLQ9B.js`, sha `4ad9c019bd2a6498f2380ea4e81aaae361b15dd5f7af495c73f7f4b8387c80f2`, `min_app=0.8.19`, `guard_gate=observe`, `shield_mode=observe`
- Evidence: `PBStealthLite/_guard_live_new.js` (fetched 03:35), D1 `audit_logs`/`ac_incidents`, emulator `emulator-5554`, temp screenshots `pb1.png` (03:14:21), `pb2.png` (03:14:45), `ui7.xml` (03:15:24)

## Build
- Local APK built 04:16: `PBStealthLite/dist/PBStealthLite-v0.1.0-emu-gecko.apk`
- Size: `255,407,160` B
- SHA-256: `30C4180CB67AEC6D1664D212E2D95714AE940D67D1EC13CFFFCBAF12D06ED849`
- Command: `gradle assembleRelease -PuniversalTest` (JAVA_HOME Temurin JDK 21, Gradle 9.7.1) → `BUILD SUCCESSFUL`
- Installed + launched on `emulator-5554` (`adb install -r` Success)
- Clear ALL browser data: startup log `browser_data_clear_requested all flags=512 blankFirst=false` → `browser_data_cleared`; manual menu log `... blankFirst=true` → `browser_data_cleared` → `page_ready` + `guard_patched` (single reload, no duplicate 3.5s reload)
- PC bypass stack 04:16: log `wire_shield_injected` + `mobile_bypass_injected` + `guard_patched`; `ac_state` ไม่มีเมื่อ wire shield ทำงาน (fallback `acStep` ถูกข้าม)
- `node --check` ผ่านทั้ง `background.js` และ `mobile-bypass.js`; `node PBStealthLite/scripts/test-acstep.mjs` → `acstep-test: PASS`
- ยังไม่มี in-match test (login/room/ยิงจริง) — ห้ามสรุปว่า anti-ban ผ่านแล้ว

## Protections
- `MainActivity.java`: GeckoView 162, `remoteDebuggingEnabled(false)`, mobile UA, **`StorageController.clearData(StorageController.ClearFlags.ALL)` (flags=512)** ก่อน `loadUri` ทุกครั้งที่เปิดแอป, native `EspOverlayView` (ไม่ใช่ DOM canvas), `Bridge.java` native port `pbgecko`
- ฟีเจอร์ล้างข้อมูลทั้งหมด: เมนู `Clear ALL browser data` → `clearAllBrowserDataThenLoad(true)`; หยุดหน้าปัจจุบัน + `about:blank` 350ms ก่อน wipe เพื่อกัน page JS เขียน `pbweb_bid`/`pbweb.mac` กลับ; `AtomicBoolean settled` กัน reload ซ้ำจาก fallback 3500ms; ครอบ cookies/localStorage/IndexedDB/cache/service worker/auth/permissions/site settings ผ่าน `ClearFlags.ALL`
- `pbgecko_ext/manifest.json`: MV2, `nativeMessaging`, `webRequest`, `webRequestBlocking`, `scripting`, `browsingData`, host perms shootingpoint + license worker
- `background.js`: `webRequest.filterResponseData` เฉพาะ `types: ["script"]`; patch `slotCore-*` top-level 5 edits (`allowlist`, host flag `!0`, `DynamicDebuggerFlagRe` `Ae(){debugger} let R0=!0` → `Ae(){} let R0=!1`, strip `debugger`, ปิด foreign-watch) — live guard 100 attested fns; `Ae` ไม่อยู่ใน attest, `Se` ถูกแก้เฉพาะ flag นอกฟังก์ชัน, attest คงอยู่
- **PC mobile bypass stack (04:16):** `mobile-bypass.js` = PC `Probe.MobileSpoofJs` 4,240 B (ไม่มี `__pbStealthLiteMobileBypass` window marker, `?touch=1` สำหรับ Android touch controls [PC baseline ใช้ `touch=0`], clear `pb.room.pcInput.v2/v1`, navigator/matchMedia/pointerType/keyCode spoof) prepend เข้า `pb-base-*.js`; append exact PC `GuardWireShield.cs` JS 4,616 B ต่อท้าย `pb-base-*.js` โดย match chat var `gs` → wrap `gs.connection`/`gs.connection.send` ที่ 0ms, sanitize 9003/9096/9030 + drop 9007 non-`guard-beat`; `wireShieldActive=true` → `acStep`/`acTick` fallback ถูกข้าม; `probeMain`/`aimStep` คงเดิม
- **สิ่งที่ mismatch กับสถาปัตยกรรมที่แปะ และแก้แล้ว (อัปเดตตาม PC stack):**
  1. `mobile-bypass.js`/`MOBILE_BYPASS_SRC` ใช้ PC `MobileSpoofJs` โดยปรับ `touch=1` (`mobile-bypass.js:61`) เพื่อให้เกมแสดงปุ่มควบคุมมือถือ (PC baseline ใช้ `touch=0`), ตัด `window.__pbStealthLiteMobileBypass` marker (PC ไม่มี window global)
  2. `acStep` เดิม sanitize แค่ 9007/9003/9096 แบบบางส่วน; ไม่มี 9030 เลย → เพิ่ม `san9030` และทำ `san9003`/`san9096` เต็มตาม `PBStealth/GuardWireShield.cs` (mobile coherence: gpu/screen/ua/bb/wk/c2 ฯลฯ)
  3. `acStep` ไม่ tick เมื่อ ESP ปิด (poll loop return ก่อน `acTick()` + finally หยุดเมื่อ `!pollEspOn`) → แก้ `pollOnce()` ให้ `acTick()` ทำงานทุก 1.2s ขณะ poll enabled แม้ ESP off
  4. `conn.send` wrapper เดิมสร้าง own property แบบ enumerable (ถ้าเดิมเป็น prototype method) → เปลี่ยนเป็น non-enumerable own `send` เหมือน PC; เก็บ state บนตัว shim ไม่เพิ่ม property บน `conn`; อ่าน mode จาก state ทุกครั้ง
- **ยังคงค้าง / ความเสี่ยง:**
  - `applyAcPolicy()` ยัง force `acShieldMode = "shield"` ขณะ live policy เป็น `shield_mode=observe` (fallback `acStep`; เมื่อ wire shield ทำงานจะไม่เรียก `acStep`)
  - ยัง patch guard (`slotCore`) สำหรับ ESP/AIM (`window.__pb`); ยังไม่ใช่ zero-guard-edit `PC-BYPASSMOBILE` mobile-only ล้วน (แบบนั้นจะไม่มี `window.__pb` → ESP/AIM ใช้ไม่ได้)
  - `touch=1` แล้วสำหรับ Android touch controls; ถ้าต้องการ desktop-control mode แบบ PC v0.8.49 ให้สลับกลับเป็น `touch=0`
  - MobileSpoofJs ยัง inject ผ่านการ prepend `pb-base-*.js` (not CDP `addScriptToEvaluateOnNewDocument` document-start)
  - `background.js` ยังมีโค้ด `ctrlStep`/`noRecoil`/`trigger`/`fire`/`turbo`/`scope` ฝังอยู่ (dormant) — Java ไม่ส่ง `ctrl_config` จึงไม่ทำงาน แต่ไม่ตรงคำว่า "เอาเฉพาะ ESP+AIM" 100% ในเชิง source
  - `probeMain`/`aimStep` ยังไม่ทดสอบใน match จริง; HUD ปัจจุบันเป็น `Shield: ACTIVE` + `MENU · ESP ON / AIM OFF` ตามที่ขอเมนู list (ไม่ใช่ปุ่ม Shield/ESP/AIM แยกตามไดอะแกรม)

## Entry chain
1. `MainActivity.onCreate` → `GeckoRuntime` → `wipeSiteDataThenLoad()` → `clearAllBrowserDataThenLoad(false)` → `StorageController.clearData(ClearFlags.ALL)` → `browser_data_cleared` → `loadUri(START_URL)`
2. `installExtensionThenStart()` → `WebExtensionController.installBuiltIn("resource://android/assets/pbgecko_ext/")` → `setMessageDelegate(bridge, "pbgecko")`
3. Page โหลด `pb-base-*.js` → `onBeforeRequest` intercept → prepend PC `MobileSpoofJs` (`?touch=1`) + append exact PC `GuardWireShield` (chat var `gs`) → `wire_shield_injected` + `mobile_bypass_injected`
4. Page โหลด `slotCore-*.js` → fetch policy → sha ตรง → `patchGuardSource` 5 edits → `guard_patched`
5. `pollOnce` (ทุก 11ms) → `scripting.executeScript MAIN` `probeMain` → `report("frame")` → `Bridge` → `EspOverlayView.setFrame` (wire shield ทำงานแล้ว; `acStep` เป็น fallback เมื่อ `wireShieldActive=false`)
6. `MainActivity.showMainMenu/showEspMenu/showAimMenu` → `sendAllConfigs()` → `poll_config`/`aim_config` → `background.js` → `probeMain`/`aimStep`
7. เมนู `Clear ALL browser data` → `clearAllBrowserDataThenLoad(true)` → `about:blank` → `clearData(ClearFlags.ALL)` → `loadUri(START_URL)`

## Key functions
- `PBStealthLite/app/src/main/java/com/yorur/pbstealthlite/MainActivity.java`: `wipeSiteDataThenLoad()` (line 220), `clearAllBrowserDataThenLoad(boolean)` (line 225), `installExtensionThenStart()`, `sendAllConfigs()`, `showMainMenu()` (line 365+, item `Clear ALL browser data` line 377), `showEspMenu()`, `showAimMenu()`
- `PBStealthLite/app/src/main/java/com/yorur/pbstealthlite/EspOverlayView.java`: `setEnabled()`, `setOptions()`, `onDraw()` (box/bones/HP/name/ally/maxDist)
- `PBStealthLite/app/src/main/assets/pbgecko_ext/background.js`:
  - `MOBILE_BYPASS_SRC` line 2 (= exact PC `Probe.MobileSpoofJs`), `WIRE_SHIELD_SRC` line 3 (= exact PC `GuardWireShield.cs` JS)
  - `appendWireShield()` line 218; `patchGuardSource()` line 233; `acStep()` line 1394 (fallback); `san9003()` 1469; `san9096()` 1494; `san9030()` 1531; `wrap()` 1542
  - `pollOnce()` line ~618 (`acTick()` ก่อน gate `!pollEspOn`, reschedule เมื่อ `pollEnabled`)
  - `probeMain()`, `aimStep()` (MAIN world, อ่าน `window.__pb`)
- `PBStealthLite/scripts/test-acstep.mjs`: unit test 9007 beat/non-beat, 9003/9096/9030 sanitize, non-enumerable send

## Offsets
- Guard `slotCore-CSImLQ9B.js` vs `slotCore-Bt-v408P.js` (dump 2026-12-25): ต่างกัน 16 bytes, 2 ranges:
  - `306..313` (`0x132..0x139`): import chunk `pb-base-C8BTsFbo.js` → `pb-base-BA8P0mih.js`
  - `55911..55918` (`0xDA67..0xDA6E`): key ใน `pb.attest` `bundle/slotCore-Bt-v408P.js` → `bundle/slotCore-CSImLQ9B.js`
  - (เทียบ guard live 01:33 `guard-live-check.js`: เพิ่ม `59..66` `0x3B..0x42` vendor-three `UjGwUC_n` → `CeHnj4Kj`, รวม 24 bytes)
  - สรุป: guard รอบ 03:13 เปลี่ยนแค่ chunk/self filename — logic ภายในไม่เปลี่ยน
- `mobile-bypass.js`: PC `MobileSpoofJs` 4,240 B; `url.searchParams.set("touch", "1")` line 61 (Android touch controls); ไม่มี marker window
- `background.js`: `MOBILE_BYPASS_SRC` = exact PC script 4,240 B (line 2); `WIRE_SHIELD_SRC` = exact PC `GuardWireShield` JS 4,616 B (line 3); `appendWireShield()` line 218; `wireShieldActive` line 216; `acTick` skip line 1647; guard dynamic flag patched (live guard offset `22565`: `function Ae(){debugger}let R0=!0` → `function Ae(){}let R0=!1`)
- Live `pb-base` chat match: `const gs=Fe("chat")??new ct` (chatVar `gs`); combined script check 50,556 B `node --check` pass
- `MainActivity.java`: `clearAllBrowserDataThenLoad` lines 225–266; `clearData(ClearFlags.ALL)` line 233; menu item line 377
- APK: `255,407,160 B` sha `30C4180CB67AEC6D1664D212E2D95714AE940D67D1EC13CFFFCBAF12D06ED849`

## Repro steps
1. `cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1`
2. `node --check PBStealthLite\app\src\main\assets\pbgecko_ext\background.js` → exit 0
3. `node --check PBStealthLite\app\src\main\assets\mobile-bypass.js` → exit 0
4. `node PBStealthLite\scripts\test-acstep.mjs` → `acstep-test: PASS`
5. Build: `JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot' gradle assembleRelease -PuniversalTest` ใน `PBStealthLite` → `BUILD SUCCESSFUL`; คัดลอก `app\build\outputs\apk\release\app-release.apk` → `dist\PBStealthLite-v0.1.0-emu-gecko.apk`
6. `adb install -r PBStealthLite\app\build\outputs\apk\release\app-release.apk`; `adb shell am force-stop com.yorur.pbstealthlite`; `adb shell am start -n com.yorur.pbstealthlite/.MainActivity`
7. `adb logcat -d -v time -s PBStealthLite:V PBS_BRIDGE:V` → ต้องเห็น `browser_data_clear_requested all flags=512 blankFirst=false`, `browser_data_cleared`, `extension installed pbgecko@local`, `page_ready`, `wire_shield_injected`, `mobile_bypass_injected`, `guard_patched` (sha `4ad9c019bd2a6498`)
8. `adb shell uiautomator dump /sdcard/ui.xml` → ต้องเห็น `Shield: ACTIVE`, `MENU · ESP ON / AIM OFF`; เปิด `MENU` ต้องเห็น `Clear ALL browser data`; กดแล้ว log ต้องมี `blankFirst=true` + `browser_data_cleared` + `page_ready`/`guard_patched` ครั้งเดียว
9. หลักฐาน triage แบน (อ่านเท่านั้น): recent D1 `audit_logs` มีแค่ `guard_watch_update` ts `1798316012` (03:13:32 +07) และ `ac_incidents` ไม่มีแถวของ `PBStealthLite`; แถวล่าสุด platform `android_macro` คือ `SIXSIX` app `0.5.2-emu` ts `1798309978` (`diag_*`)
10. **ข้อสรุปจากหลักฐาน:** screenshot 03:14 เป็น build ที่มี FAB `FIRE / Q-SCOPE / NORECOIL / TRIG` (`312a1a8` MainActivity) ไม่ใช่ UI lite ปัจจุบัน (`0194a36`); package ปัจจุบัน `firstInstallTime=2026-12-27 03:18:44`, `lastUpdateTime=03:31:39` → ยังพิสูจน์ไม่ได้ว่าแบนเกิดจาก build lite นี้; guard update 03:13 ไม่มี logic ใหม่; สาเหตุแบนฝั่ง game server ต้องทดสอบซ้ำด้วย key/account/IP ใหม่ และเลี่ยง build ที่เปิด pro FAB/emulator mismatch

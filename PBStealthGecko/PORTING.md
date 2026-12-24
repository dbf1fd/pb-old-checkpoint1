# PBStealthGecko — Porting / Handoff Guide

> Current Android port: **PBStealthGecko v0.3.4** (2026-12-21) - GeckoView 162 + embedded WebExtension (AES-256-GCM vault + JS RC4 obfuscated + R8 hardened)
> แทน `PBStealthMobile/PORTING.md` เดิม (WebView/Kotlin) ซึ่งถูกลบออกจาก working tree แล้ว; ยังดูประวัติได้ใน git

## 1. สถาปัตยกรรมย่อ

```text
MainActivity.java (GeckoView host + native overlay + floating buttons + menu UI)
  |
  | ensureBuiltIn("resource://android/assets/pbgecko_ext/", "pbgecko@local")
  | setMessageDelegate(..., "pbgecko")  <-> WebExtension.Port
  v
background.js (WebExtension background, persistent)
  |-- webRequest.onBeforeRequest (script) ดัก https://shootingpoint.xyz/bundle/pb-guard-*.js
  |     -> ตรวจ file + SHA-256 กับ pin/policy -> patch top-level -> ส่ง Status "guard_patched"
  |-- content.js (document_start, isolated) ส่ง "pb-gecko-page-ready"
  |     -> background เก็บ tabId เริ่ม poll
  |-- probeMain() ทุก 25 ms (browser.scripting.executeScript, world:"MAIN")
  |     -> "frame" -> EspOverlayView.Frame.parse(...)
  |-- aimStep(cfg, dtMs) (MAIN world, ตาม tick/โหมด Aim)
  |     -> "aim" -> MainActivity -> overlay
  |-- ctrlStep(cfg, dtMs) ทุก 20 ms (MAIN world: FIRE / TRIG / TURBO)
        -> "ctrl" -> MainActivity
```

กฎเหล็ก: **ห้ามแก้ไฟล์/บันเดิลของเกม**; แก้ได้เฉพาะ host Java, WebExtension, overlay และสคริปต์ของเราเอง

## 2. ไฟล์สำคัญ

| ไฟล์ | หน้าที่ |
| --- | --- |
| `app/src/main/java/com/yorur/pbstealthgecko/MainActivity.java` | GeckoView lifecycle, key gate, WebExtension `pbgecko@local`, native messaging, UI/menu, push config |
| `GuardPolicyClient.java` / `GuardPolicy.java` | signed guard policy ECDSA P-256, cache `SharedPreferences`, refresh 5 นาที/resume/ปุ่มอัปเดต |
| `LicenseClient.java` / `Ed25519.java` | `/api/v1/activate`, `/api/v1/heartbeat` 60 วิ, `/api/v1/guard-report`, ตรวจ token |
| `EspOverlayView.java` / `EspSettings.java` / `BodyMapView.java` | native overlay, กรอบ/กระดูก/HP/สถานะ, settings, แผนภาพห้ามล็อก 10 ส่วน |
| `FloatingControlView.java` / `Hud*.java` / `BrandView.java` | ปุ่มลอย AIM/FIRE/TRIG, เมนู HUD, โลโก้ |
| `assets/pbgecko_ext/manifest.json` | `pbgecko@local`, permissions, content script, background persistent, CSP `script-src 'self' 'unsafe-eval'` |
| `assets/pbgecko_ext/content.js` | isolated content script ส่ง page-ready อย่างเดียว (ไม่สร้าง DOM/global), obfuscate แล้ว |
| `assets/pbgecko_ext/background.js` | loader เล็ก ๆ ที่อยู่ใน APK — ต่อ native port `pbgecko`, ส่ง `pb_boot`, eval source ที่ถอดแล้ว |
| `assets/pbgecko_ext/bg.dat` | obfuscated `background.js` ที่เข้ารหัส AES-256-GCM (`PBVAULT1` + IV + ciphertext + tag) |
| `AssetVault.java` | ถอด `bg.dat` ใน memory (key = SHA-256(CERT:SALT), AAD `pbgecko:bg:v1`); ต้องตรงกับ `scripts/pack-ext.mjs` |
| `src-readable/background.js` | source of truth ของ guard patch, `probeMain`, `aimStep`, `ctrlStep`, config handlers |
| `scripts/pack-ext.mjs` | obfuscate `src-readable/*` (cache `build/ext-obf/`) + encrypt `background.js` → `bg.dat`, copy `content.js` |
| `README.md` | build/sign/ไฟล์ APK/ประวัติ build 9 |

## 3. Contracts ที่ต้องตรงกันเมื่อ port

### 3.1 Handshake
1. `content.js` (document_start, isolated world) ส่ง `{type:"pb-gecko-page-ready"}` ผ่าน `browser.runtime.sendMessage`
2. `background.js` รับ `sender.tab.id`, ตั้ง `tabId`, เริ่ม `pollOnce()` (self-scheduling ทุก `POLL_MS = 25`) และรายงาน `status` code `page_ready`
3. MainActivity ต้องผูก `WebExtension.PortDelegate` กับ native app name `"pbgecko"` และติดตั้ง extension ด้วย `ensureBuiltIn`

### 3.2 Main -> background ผ่าน native port (`bgPort.postMessage`)
| `type` | ฟิลด์หลัก |
| --- | --- |
| `guard_policy` | `file`, `sha256` (ชื่อไฟล์ต้องผ่าน `^pb-guard-[A-Za-z0-9_-]+\.js$`, sha 64 hex) |
| `ctrl_config` | `enabled`, `fireOn`, `fireSwap`, `fireGun`, `fireGunDelayMs`, `triggerOn`, `trigger`, `turboOn`, `aimFireOn`, `turboReload`, `turboSwitch`, `noRecoil`, `noSpread`, `reloadPct`, `swapPct`, `recoilPct`, `spreadPct`, `block` |
| `aim_config` | `enabled`, `active`, `smooth`, `fovDegMode`, `fovDeg`, `fovPx`, `bone`, `block`, `visibleOnly`, `predictMs`, `track`, `hideLock` |

### 3.3 background -> Main (`port.postMessage`)
| `type` | ความหมาย |
| --- | --- |
| `status` | `code`: `page_ready`, `guard_patched` (`file`,`bytes`,`sha`,`fullSha`), `guard_unverified`, `guard_pattern_missing`, `filter_*`, `webrequest_*`, `probe_*` |
| `frame` | `data` = ผล `probeMain()` (viewport, กล้อง, `me`, `players`/กระดูก) -> `EspOverlayView.Frame.parse` |
| `aim` | `ok`, `id`, `part`, `why`, `full`, `sx`, `sy`, `cx`, `cy`, `radius`, `vw`, `vh`, ... |
| `ctrl` | สถานะ FIRE/TRIG/TURBO/Goal, `gameFire`, mode/why สำหรับ debug และ AIM |

### 3.4 Guard gate
- `onBeforeRequest` รับเฉพาะ URL `https://shootingpoint.xyz/bundle/pb-guard-[A-Za-z0-9_-]+\.js(?:\?|$)` และ type `script`
- ต้องได้ทั้ง **fileName ตรง** และ **SHA-256 ตรง** กับ `activeGuardFile` / `activeGuardSha256` จึงเรียก `patchGuardSource(src)`
- edits เป็น top-level digest-neutral: เติม `__pb.*|` ใน allowlist, ตั้ง host flag เป็น `!0`, ลบ `debugger`, ปิด `ForeignWatch` top-level — **ห้ามแตะ body ฟังก์ชันใน `pb.attest`**
- ถ้าไฟล์ไม่ตรงหรือ pattern ไม่ครบ: ส่ง bytes ต้นฉบับต่อทันที และรายงาน `guard_unverified` / `guard_pattern_missing`; MainActivity ตั้ง `guardPassed=false` และกัก ESP/Aim/CTRL ไว้จน patch สำเร็จ
- `applyGuardPolicy` อัปเดต `activeGuardFile` / `activeGuardSha256` จาก signed policy ของ `GuardPolicyClient`

## 4. ตรรกะสำคัญใน `background.js`

- **MAIN-world functions** (`probeMain`, `aimStep`, `ctrlStep`): ถูก serialize ไปรันในหน้าเกมผ่าน `browser.scripting.executeScript` — ต้อง self-contained ห้ามอ้างตัวแปรนอกฟังก์ชันนอกจาก arguments (`cfg`, `dtMs`) และห้ามพึ่ง closure ของ background
- **ESP:** `probeMain()` อ่าน `pb.actors()`/`pb.me`/กล้อง, สร้างกรอบ/กระดูก/HP/ชื่อ/ระยะ แล้วคืน object; `frame` ส่งกลับทุก 25 ms; overlay วาดบน native View
- **AIM:** โหมด `fire` (ปุ่มยิงเกม, ค่าเริ่มต้น) หรือ `hold` (ปุ่ม AIM ค้าง); `ctrlStep` คืน `gameFire: !!gameFire || !!finalFire` เพื่อให้ Aim ล็อกตอน FIRE กำลังยิงจริง ไม่ล็อกตอนพัก/สับมีด; occlusion raycast ผ่าน RAPIER + fallback; BodyMap block list
- **FIRE macro:** sequence ปุ่มเกม `inp.touch.sequenceKeys(-104, ["Digit3", "Digit1"])` (ปืนรอง `Digit2`) แล้วรอเกมกลับปืนหลัก + ดีเลย์ `-2000..2000 ms`; ถ้าไม่มี `sequenceKeys` ใช้ fallback manual; `CTRL_MS = 20`
- **TRIG:** ตรวจเป้ากลางจอ/Visible only แล้วสั่งยิงเมื่อ `triggerOn`
- **TURBO:**
  - fast reload: clone `w.abilities` ปัจจุบัน, เปิด `fastReload` ทุกตระกูลปืน, บวก `reloadPct/100` (0-90, default 80) เข้า `reloadTime` แบบ cap `0.9`; ปิดแล้วคืน `ast.abBase`
  - fast swap: `ast.swK = 1 - swapPct/100` (0-90, default 85) และ scale `switchTotal`/`switchTimer`; **ต้องเก็บ `swK` ใน `ast` ไม่ใช่ `wst`** (บั๊กเดิมที่ทำให้ตัวคูณเป็น 1 ตลอด)
  - no recoil/no spread: shadow เฉพาะ instance (`addLook`, `addRecoil`, `recoilPitch`, `xhPrev`)

## 5. ขั้นตอน port ไปเกมอื่น / เวอร์ชันใหม่

1. ตรวจ engine/host ก่อน: ต้องมี GeckoView ที่รองรับ `webRequestBlocking` + `scripting.executeScript` world MAIN + `WebExtension.Port` native messaging
2. แก้ `manifest.json`: `matches`, host permissions (`https://<domain>/*`), คง `geckoViewAddons`, `nativeMessaging`, `webRequest`, `webRequestBlocking`, `scripting`
3. แก้ `MainActivity.java`: URL เกม, `EXT_LOCATION`, origin/allowlist, native app name, layout/overlay, หน้า key
4. เขียน `probeMain`, `aimStep`, `ctrlStep` ใหม่ตาม DOM/global ของเกมปลายทาง; รักษา contract `frame` / `aim` / `ctrl` กับ Java
5. แก้ `onBeforeRequest` regex + `patchGuardSource()` ให้ตรง guard ใหม่; ห้ามเดา pin — ตรวจไฟล์จริงก่อน
6. อัปเดต `GuardPolicyClient` default + `background.js` pin, URL `/api/v1/guard-policy` (ถ้าใช้เซิร์ฟเวอร์เดิม)
7. ทดสอบ static/synthetic: `node --check`, minify, tests ของ `ctrlStep`, ตรวจ `background.js` ใน APK
8. build + sign + ตรวจ `aapt dump badging` / `apksigner verify`

## 6. Build / sign โดยย่อ

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko
# obfuscate src-readable/* + encrypt background.js -> assets/pbgecko_ext/bg.dat (v0.3.4+)
node .\scripts\pack-ext.mjs
# ต้องมี Android SDK Platform 37.2, AGP 9.2.0, Gradle 9.4.1
# มือถือ ARM (versionCode 30)
& "$env:TEMP\gradle-9.4.1\gradle-9.4.1\bin\gradle.bat" assembleRelease
# อีมู 3 ABI: arm64-v8a, armeabi-v7a, x86_64 (versionCode 31, versionName 0.3.1-emu)
& "$env:TEMP\gradle-9.4.1\gradle-9.4.1\bin\gradle.bat" assembleRelease -PuniversalTest
```

เซ็นด้วย `apksigner` + `keystore.properties` (ดู snippet เต็มใน `README.md`) — ห้าม commit `keystore.properties`, `local.properties`, `release.keystore`, `dist/`, `app/build/`, `.gradle/`

## 7. ข้อควรระวังที่ได้จากงานจริง

- หลังแก้ `src-readable/background.js` ต้องรัน `node scripts\pack-ext.mjs` ทุกครั้ง (obfuscate + AES-GCM → `bg.dat`) ไม่งั้น APK ใช้โค้ดเก่า; อย่าเขียนทับ loader `assets/pbgecko_ext/background.js`
- loader ต้องมี CSP `script-src 'self' 'unsafe-eval'` ใน `manifest.json` จึงจะ `eval` source จาก `pb_boot` ได้; `pb_boot` ต้องถูกตอบก่อน loader disconnect แล้ว background ตัวจริงจึงเปิด port ใหม่และรับ config push
- อย่าให้ `content.js` สร้าง global/DOM เพิ่มในหน้าเกม — ส่ง message อย่างเดียว
- `pollOnce` ต้องกันซ้อน (`polling` flag + `setTimeout` หลังจบ) และหลุดเมื่อ `tabId === null`
- `filterResponseData` ต้องเขียน/ปิด filter ทุก path รวม error; อย่าทิ้ง stream ค้าง
- FIRE + AIM ต้องรายงาน `gameFire` จาก `finalFire` ด้วย ไม่งั้นโหมดปุ่มยิงเกมจะไม่ทำงาน
- ห้ามทดสอบบน BlueStacks/มือถือ/แมตช์จริงเองโดยไม่ได้รับอนุญาตจากผู้ใช้ — งานนี้ผู้ใช้เทสเอง
- ข้อจำกัดที่ยังไม่ยืนยัน: FIRE→AIM, ESP smoothness, guard patch, launcher icon/name บนเครื่องจริงหลัง build 6

## 8. สถานะปัจจุบัน

- v0.3.4 (2026-12-21): obfuscate `background.js` (RC4 string array + control-flow flattening + hex identifiers) แล้วเข้ารหัส AES-256-GCM (`bg.dat`), loader `background.js` ขอ `pb_boot` ผ่าน native port, `AssetVault.java` ถอด source ใน memory, CSP `unsafe-eval`; `versionCode 36`, `versionName 0.3.4`, 169,482,299 bytes, SHA-256 `ea74c61197535d15ff7b83a3855cc03bf2036b150f5d12d747e56d77f214db0e`; lint 0 error / sign v2+v3 / zipalign 16KB / Java+Node decrypt+loader test ผ่าน แต่ยังไม่ทดสอบบนมือถือจริง
- v0.3.3 (2026-12-21): obfuscate JS + R8 hardening; `versionCode 34`, SHA-256 `1b5f6238a63b4ce6472d844a37390fe5a0d23fa9abac27d7d2ad2d7dae772e0f`
- v0.3.2 (2026-12-21): แก้ startup crash Android 15/17 (`applyImmersive` หลัง `setContentView` + try/catch); `versionCode 32`, SHA-256 `7031d618adb78bc9e0ab27b56cc5548476e09d1bde4f3dbe856555db76aed480`
- Build 9 (2026-12-21): อัป GeckoView 140 → 162 (Android 16/17, 16KB page, MessageQueue fix), `minSdk 26`, `compileSdk 37.2`, AGP 9.2.0, Gradle 9.4.1; lint 0 error
  - มือถือ ARM `versionCode 30`, SHA-256 `92eeb895f4632ab1b50ebb8d0990b1f45e69c9e5452bdf85f6ef3122a5f9a59f`
  - อีมู 3 ABI `versionCode 31`, SHA-256 `e1bb7ec4df43900d3efbce6b6ddab5c57bc34b781d391fb398a5ad8af500408d`
- Build 8 (2026-12-21): เลื่อน GeckoRuntime.create ไปหลังคีย์ผ่าน + crash report screen/handler + กัน prefs โหลดพัง; lint 0 error
  - มือถือ ARM `versionCode 28`, SHA-256 `e36f1edf7146d6fd6b9a13b599ff4d9abfc8f793671f4266ec3275a6e49e3458`
  - อีมู `versionCode 29`, SHA-256 `97ed235bbf01060bd572bca54265b2a8026c9caf14f9f9999a6357143290f718`
- Build 7 (2026-12-21): แก้ launch crash บน Android 7.0/7.1 (API 24/25) — guard `setImportantForAutofill` + เปลี่ยน `GuardPolicy.java` เป็น `android.util.Base64`; `POST_NOTIFICATIONS` ใน manifest; lint 0 error
  - มือถือ ARM `versionCode 26`, SHA-256 `e58d661ed712a5afd16940c02df22650a8cbbb0b3f97d3f3ba4944d6de1e3fbc`
  - อีมู `versionCode 27`, SHA-256 `1b63c882ab58968400cc230d011f4d047413b43703ee1033b88f0d6ec873ec7e`
- Source commit ล่าสุด `0123374` push ไป `origin/ios-v1.4.0-test` แล้ว; การแก้ build 7-9 ยังไม่ commit; APK อยู่ใน `dist/` local (ไม่อยู่ใน git)
- รายละเอียดฟีเจอร์/ไฟล์/ประวัติทั้งหมดดู `README.md` และ Obsidian `docs/obsidian-vault/07-Platform-Android.md`

## 9. v0.3.19 (2026-12-24) — gyro + high refresh (port from -marcro v0.3.33)

- High refresh: `applyMaxRefreshRate()` reads `Display.getSupportedModes()` (never hard-coded 60), sets window `preferredDisplayModeId` + `preferredRefreshRate`, walks view tree for `SurfaceView`/`TextureView`, `Surface.setFrameRate(rate, FRAME_RATE_COMPATIBILITY_FIXED_SOURCE, CHANGE_FRAME_RATE_ALWAYS)` on API 31+ (2-arg on API 30), `View.setRequestedFrameRate` on API 35+, re-applies via one `SurfaceHolder.Callback` per SurfaceView; `clearMaxRefreshRate()` calls `Surface.clearFrameRate()` (API 34+ guard), resets window mode on pause/finish/close/setting OFF; only applied when `resumed && inGame`. Setting `unlockHighRefresh` (default ON) in `EspSettings`.
- Gyro: `ensureRuntime()` always writes `files/geckoview-runtime-prefs.yaml` with `device.sensors.enabled/motion.enabled/orientation.enabled: true` (+ x86 software WebRender prefs); `session.setActive(true)` + `geckoView.requestFocus()` right after `geckoView.setSession(session)`; `closeModal()` refocuses geckoView. Native fallback: `SensorManager` `TYPE_GYROSCOPE` (+ optional `TYPE_ACCELEROMETER`) -> `gyroSendLoop` every 33 ms -> `gyro_sample` over `bgPort` -> payload `dispatchGyroSample` (allFrames MAIN-world `scripting.executeScript`, installs trusted-event watcher, skips synthetic within 1.5 s of trusted events, dispatches `new DeviceMotionEvent("devicemotion", {rotationRate, accelerationIncludingGravity, interval})`). Axis map: `alpha = gz`, `beta = gx`, `gamma = gy` (deg/s from rad/s).
- Probe: `sendGyroProbe()` posts `gyro_probe` over `bgPort`; payload two-step sync probe (install counter, 2.5 s, read+clean) replies `gyro_probe_result {seq,hasCtor,count,trusted,frames,error}`; `handleGyroProbeResult` keeps fallback ON on error/no-tab/no-result/`trusted==0`, disables only when `trusted>0` (Gecko path works) or `frames>0 && !hasCtor` (DeviceMotionEvent truly absent). Probe runs 1.5 s after `onPageStop`, 600 ms after `onResume`, 1.2 s on session reuse.
- UI: INFO tab section `ประสิทธิภาพ / ไจโร`: toggles `unlockHighRefresh`, `gyroFallback` + `ตรวจไจโร / ทดสอบ devicemotion` action + diag text (sensor presence, probe counts, bridge state). `EspSettings` keys `unlockHighRefresh=true`, `gyroFallback=true` (load/save/reset).
- Manifest `assets/pbgecko_ext/manifest.json`: permissions add `tabs`, host `https://*.shootingpoint.xyz/*`; content_scripts matches add `https://*.shootingpoint.xyz/*`. Payload is obfuscated+packed into `bg.dat` — **run `node scripts/pack-ext.mjs` after editing `src-readable/background.js`** (`bg.dat` is gitignored).
- Build: `assembleRelease` (ARM, versionCode 66 / `0.3.19`) and `assembleRelease -PuniversalTest` (emu, versionCode 67 / `0.3.19-emu`), zipalign + apksigner (`release.keystore`, alias `pbstealth`, cert SHA-256 `c35128116f2cfb553c5006c507ffd1ac010194e2df01b1dd4694017bfa8062eb`). Artifacts: `dist/PBStealthGecko-v0.3.19.apk` SHA-256 `c92c998b8a306d6601baf231bc308239d547e69891767ba0dca057cf291319f8`; `dist/PBStealthGecko-v0.3.19-emu.apk` SHA-256 `42337cc6b5223e0630b80a6fdd450c9406115126fc96df39d7f5af365928a3d8`. Not device-tested.

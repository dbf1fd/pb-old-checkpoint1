# PBStealthGecko — Porting / Handoff Guide

> Current Android port: **PBStealthGecko v0.4.0** (2026-12-25) - GUARD + FPS UNLOCK ONLY; GeckoView 162 + embedded WebExtension loader + zero-payload guard-only background runtime จาก KV `payload:android:latest` (AES-256-GCM vault, obfuscated, R8 hardened)
> แทน `PBStealthMobile/PORTING.md` เดิม (WebView/Kotlin) ซึ่งถูกลบออกจาก working tree แล้ว; ยังดูประวัติได้ใน git

## 1. สถาปัตยกรรมย่อ (v0.4.0 guard + FPS only)

```text
MainActivity.java (key gate + GeckoView host + guard gate + native high-refresh unlock)
  |
  | ensureBuiltIn("resource://android/assets/pbgecko_ext/", "pbgecko@local")
  | setMessageDelegate(..., "pbgecko")  <-> WebExtension.Port
  v
background.js loader (assets, tiny): connectNative -> pb_boot -> eval payload from RAM
  v
payload background.js (KV payload:android.latest, obfuscated + AES-256-GCM)
  |-- webRequest.onBeforeRequest: intercept /bundle/<slotCore-*.js> only
  |     -> verify SHA-256 against signed policy -> patch top-level guard -> guard_patched
  |-- runtime.onMessage page-ready: inject bound timer-driven requestAnimationFrame in MAIN
  |-- native port: receive guard_policy / send guard_policy_refresh + status
```

ถอด pro systems ทั้งหมด: ESP/AIM/TRIG/TURBO/ASSIST, overlay, floating controls, menu tabs,
gyro fallback bridge, `probeMain`/`aimStep`/`ctrlStep`, `EspSettings`, HUD classes.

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
| `build/android-payload.dat` | obfuscated `background.js` ที่เข้ารหัส AES-256-GCM (`PBVAULT1` + IV + ciphertext + tag) — ไม่อยู่ใน APK (zero-payload); อัป KV `payload:android:latest` |
| `AssetVault.java` | ดึง `/api/v1/payload` (platform `android`) → ตรวจ `X-Payload-Sha256` → ถอดใน memory (key = SHA-256(CERT:SALT), AAD `pbgecko:bg:v1`); ต้องตรงกับ `scripts/pack-ext.mjs` |
| `src-readable/background.js` | source of truth ของ guard patch, `probeMain`, `aimStep`, `ctrlStep`, config handlers |
| `scripts/pack-ext.mjs` | obfuscate `src-readable/*` (cache `build/ext-obf/`) + encrypt `background.js` → `build/android-payload.dat`, copy `content.js`; ลบ `assets/pbgecko_ext/bg.dat` ถ้ามี |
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
| `ctrl_config` | `enabled`, `fireOn`, `fireOnce` (false), `fireSwap`, `fireGun`, `fireGunDelayMs`, `scopeOn`, `scopeOnce` (false), `scopeOff`, `noRecoilOn`, `noRecoilOnce` (false), `nrMs1-3`, `triggerOn`, `trigger`, `turboOn`, `aimFireOn`, `turboReload`, `turboSwitch`, `noRecoil`, `noSpread`, `reloadPct`, `swapPct`, `recoilPct`, `spreadPct`, `block` |
| `assist_drag` | `active` — ส่งไป loader port (`gyroPort`): เปิด/ปิด `html.pb-assist-drag * { touch-action: none !important; }` ในหน้าเกมระหว่าง forwarded assist drag |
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
- **AIM:** โหมด `fire` (ปุ่มยิงเกม, ค่าเริ่มต้น) หรือ `hold` (ปุ่ม AIM ค้าง); `ctrlStep` คืน `gameFire: !!gameFire || !!finalFire || !!ist.fireDriverFire || !!ist.noRecoilFire || !!ist.fireDriverRun || !!ist.noRecoilRun || !!(cfg && cfg.scopeOn)` เพื่อให้ Aim ล็อกตลอดที่ถือ FIRE / Q-SCOPE / NORECOIL (ไม่ล็อกตอนพัก/สับมีด); occlusion raycast ผ่าน RAPIER + fallback; BodyMap block list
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


## 10. v0.3.38 (2026-12-24) — Q-SCOPE/NORECOIL parity + scroll passthrough + Discord diagnostics

- **Assist buttons**: เพิ่ม `scopeFab` (Q-SCOPE) และ `noRecoilFab` (NORECOIL) ใน `buildGameScreenIfNeeded()`; ปุ่ม assist ทุกตัว (FIRE/Q-SCOPE/NORECOIL/TRIG) เป็น hold-only (`onHoldStart`/`onHoldEnd`/`onHoldCancel`), ไม่มี tap one-shot; `pushCtrlConfig` ส่ง `scopeOn`/`scopeOff`/`noRecoilOn`/`nrMs1-3`, `fireOnce/scopeOnce/noRecoilOnce=false`; aimbot ต่อผ่าน `gameFire` → `gameFireHeld` → `pushAimConfig` เหมือนเดิม
- **Settings**: `EspSettings` เพิ่ม `scopeEnabled`, `noRecoilEnabled`, `noRecoilMs1-3`, `noRecoilProfileIndex`, `noRecoilProfiles` (+ `NoRecoilProfile` class + ensure/select/add/rename/delete), `allowScrollWhileAssist`, `aim/fire/scope/noRecoil/trigAllowScroll`, `scopeButtonSize/Opacity`, `noRecoilButtonSize/Opacity`; ASSIST tab มี toggle/sliders/NORECOIL profile actions; BUTTONS tab + edit bar มี scope/norecoil และ toggle "ลากเลื่อนหน้าจอ" ต่อปุ่ม
- **Scroll passthrough**: `FloatingControlView.java` เวอร์ชัน pointer-capture (จาก `PBStealthGecko-marcro` v0.3.35) — drag past slop ยังคง hold ไว้และ emit forwarded single-pointer stream (pointerId 31, real gesture downTime/source); `MainActivity` มี `forwardAssistTouch`, `dispatchAssistCancel`, `notifyAssistDrag`, `resetAssistHoldState`, `cancelAssistGestures` (เรียกใน `onPause`); loader `assets/pbgecko_ext/background.js` มี `setAssistDrag` (`assist_drag` → `touch-action:none`)
- **Discord OAuth**: `isDiscordHostUrl` ดักทุก discord host ที่ main session + fallback `onPageStart` (load `GAME_URL` กลับ + เปิด overlay), log `PBS_DISCORD` ทุกจุด, overlay `onLoadError` log, toast เมื่อเปิด overlay พลาด; `finishDiscordAuth` load callback ใน main session (sessionStorage nonce คงอยู่)
- **Payload / build**: `pack-ext.mjs` เขียน `build/android-payload.dat` (zero-payload, ไม่มี `bg.dat` ใน APK) → อัป KV `payload:android:latest` 97,197 B sha256 `2076d7694f5869925aedf188b5927df4cd19a782001d579f4b2aeca3ae59a8a9`; v0.3.38 versionCode 103 (ARM) / 104 (emu); `dist/PBStealthGecko-v0.3.38.apk` SHA-256 `8295310bfee9b395f3b374cf9677685663846a410d948b19ba69d3e3800158e2`, `dist/PBStealthGecko-v0.3.38-emu.apk` SHA-256 `d4944ea16e69fefd870466b75184c3a0cad4a39ee628b98a7b4311bf58d5a977`; `compileReleaseJavaWithJavac` ผ่าน; ยังไม่ทดสอบบนมือถือจริง (ต้องเก็บ logcat `PBS_DISCORD`)

## 14. v0.3.42 (2026-12-25) — guard-load race, guard-gate reload, safe-defaults notice, Gecko UA

- **Guard-load race (`src-readable/background.js`)**: unknown `/bundle/*.js` was passed through unpatched when the local pin was stale. Now held via `filterResponseData` until signed policy names that file (waits up to 1500 ms), then patched or passed through original. Verified `patchGuardSource` against live guard `slotCore-BR0xPf0R.js` (`af9999de...60ee9`): `OK 56219 -> 56170 allowlist=true`; guard patch bodies and the 4 digest-neutral edits unchanged.
- **Guard-gate dead end (`MainActivity`)**: after a policy refresh on a blocked gate, reload the game once per policy seq (`lastGuardReloadSeq`).
- **Safe-defaults notice**: one-time `guardSafeDefaults` migration had no user notice; `EspSettings.assistsResetNotice` + Toast in `MainActivity` tells the user assists were reset.
- **GeckoView fingerprint**: Chrome-Android `CHROME_UA` override via `setUserAgentOverride` on the main game session and the Discord auth overlay.
- **Version**: ARM `versionCode 110` / `0.3.42`; emu `versionCode 111` / `0.3.42-emu`; manifest label updated.
- **Build**: payload `build/android-payload.dat` 97,668 B sha256 `fb9d88ae1d68c1ae48e81ce89341765a2c87323afe010169b8473f5f436740cb` (plain `background.js` 97,632 B sha256 `0e1f8d46493cbe8f5283fbeb675db557730d587cd15c8848a4c09d5cd76ec4db`; `content.js` unchanged). **NOT yet uploaded** to KV `payload:android:latest` — must upload before users receive the payload fix. `assembleRelease` + `-PuniversalTest` pass, `apksigner verify` v2+v3, `zipalign -c -P 16` pass; APK assets only loader files (no `bg.dat`).
  - `dist/PBStealthGecko-v0.3.42.apk` 169,318,388 B SHA-256 `a50cc9de694d8bc05ac793fbdf0fc0e8595eed2663b6c4d21f18513357a87ff4` (ARM)
  - `dist/PBStealthGecko-v0.3.42-emu.apk` 251,915,303 B SHA-256 `c6473fc398597a451b8733cfb058c6ffb6435d202990140b04bce297da43f7b6` (ARM + x86_64)
- Not tested on device (no adb device attached). Ban rate and Gecko UA effect unverified.

## 14. v0.3.42 (2026-12-25) — guard-load race, blocked-gate retry, reset notice, Chrome UA

- **Guard-load race fixed** (`src-readable/background.js`): an unknown `/bundle/*.js` was passed through unpatched when the signed policy pin was stale. Now held via `filterResponseData`, waits up to 1500 ms for the signed policy to name that file, then patches or passes the original. Guard patch function bodies and the 4 digest-neutral edits are unchanged.
- **Blocked gate retry** (`MainActivity.java`): after a successful policy refresh while the gate is blocked, reload the game once per policy seq (`lastGuardReloadSeq`) instead of dead-ending on the blocked page.
- **Safe-defaults reset notice** (`EspSettings.java`, `MainActivity.java`): one-time `guardSafeDefaults` migration now sets transient `assistsResetNotice`; MainActivity shows a Toast so users know assists were turned off.
- **Fingerprint** (`MainActivity.java`): `CHROME_UA` + `setUserAgentOverride` on the main game session and the Discord auth overlay session.
- **Version**: ARM `versionCode 110` / `versionName 0.3.42`; emu `111` / `0.3.42-emu`; manifest label `0.3.42`.
- **Build**: `assembleRelease` (ARM) + `assembleRelease -PuniversalTest` (emu) pass (JDK 21, Gradle 9.7.1); `apksigner verify` v2+v3, `zipalign -c -P 16` pass; APK assets only loader files (no `bg.dat`).
  - `dist/PBStealthGecko-v0.3.42.apk` 169,318,388 B SHA-256 `A50CC9DE694D8BC05AC793FBDF0FC0E8595EED2663B6C4D21F18513357A87FF4` (ARM)
  - `dist/PBStealthGecko-v0.3.42-emu.apk` 251,915,303 B SHA-256 `C6473FC398597A451B8733CFB058C6FFB6435D202990140B04BCE297DA43F7B6` (ARM + x86_64)
- **Payload**: `build/android-payload.dat` 97,668 B sha256 `fb9d88ae1d68c1ae48e81ce89341765a2c87323afe010169b8473f5f436740cb` — uploaded to KV `payload:android:latest` (read-back verified: 97,668 B, same sha256) via `npx wrangler kv key put "payload:android:latest" --path ... --binding EMERGENCY_KV --remote` from `discoard\license-server\live-download`.
- **Not tested on device** (no adb device attached). Unknown: actual ban rate, whether the Chrome UA changes GeckoView fingerprint scoring, and live guard-race behavior under real network timing.

## 13. v0.3.41 (2026-12-25) — ban-audit hardening (safe defaults, lower guard surface)

- Audit vs PC v0.8.54 baseline: guard patch identical to PC (4 edits, 100 attested fns, none inside; output 56219->56170, allowlist true); live guard policy matches `slotCore-BR0xPf0R.js` / `af9999de...60ee9`; payload fetch `8d9feef2...` in D1 logs.
- **Defaults fixed**: `autoFireEnabled`, `triggerEnabled`, `scopeEnabled`, `noRecoilEnabled`, `turboFastReload`, `turboFastSwitch`, `turboNoRecoil`, `turboNoSpread` all default `false` (PC safe baseline had offensive assists off; v0.3.40 had always-on TURBO/NoRecoil/NoSpread active on entering game). One-time `guardSafeDefaults` migration clears old prefs on upgrade.
- **Guard surface reduced**: removed `pb.remotes.values()`/`pb.bots` fallback from aim and ctrl scans (heap-bait / `automation` exposure per `GUARD_AUDIT_PLAN.md` rows 15/20); loader assist-drag style now neutral ids `_adxs`/`_adx` and removes style when off.
- **Residual risks documented**: server behavioral stats (main ban vector per `ANTIBAN.md`/`GUARD_AUDIT_PLAN.md`), PC v0.8.55/56 `RecoilAssistEnabled=true` live test pending (v0.8.54 baseline false), device/browser telemetry 9003/9030/9096, and GeckoView extension path.
- Payload `build/android-payload.dat` 97,313 B sha256 `8d9feef2b5a455fd345474a6f64958b1c2c0b6ac051e98ee48b17765c4ffaec6` uploaded KV `payload:android:latest` (read-back verified).
- Build v0.3.41: `assembleRelease` + `-PuniversalTest` pass, apksigner v2+v3, zipalign `-P 16` pass; no `bg.dat` in APK. `dist/PBStealthGecko-v0.3.41.apk` SHA-256 `d8dbfafc072b4b71dcbc6740ef6585326138ea00065f73b3da9a0bf8fbb6ed01`; `dist/PBStealthGecko-v0.3.41-emu.apk` SHA-256 `8d13796d74b064495a6917b89432cc2f825f6b7c08607b92fbbc413f40476c8a`.
- Not tested on device.

## 12. v0.3.40 (2026-12-25) — slotCore auto guard + lockdown/platform reporting

- **Guard**: `src-readable/background.js` default pin `slotCore-BR0xPf0R.js` / `af9999de...60ee9`, prefix-agnostic bundle interception (`/bundle/<file>.js`, only active policy file rewritten), `GUARD_FILE_RE = ^[A-Za-z0-9_-]+\.js$`, policy refresh requests on unknown guard/mismatch, `guard_unverified` if policy changes after verification. `GuardPolicyClient.DEFAULT_*` refreshed; `MainActivity` handles `guard_policy_refresh` and refreshes policy on guard failure. Patch regexes unchanged (same PC digest-neutral edits, fail-closed on pattern missing).
- **Lockdown**: `AssetVault` payload fetch parses HTTP 423 server message (and sends `client`/`app_version`); activate/heartbeat already surface server `lockdown` message via `LicenseClient` and kick to key gate.
- **Platform/live**: Android pro sends `platform=mobile`, `client=ShootingPoint MOBILE`, `app_version` on activate/heartbeat/guard-report; payload sends `platform=android` (maps to mobile) + client/version; worker records live + logs platform from request.
- **Build**: payload `build/android-payload.dat` 97,632 B sha256 `5a10c9c7f8a70a4ae6b2f93e59afeca649dfdace252ba20382d74015c20db7ad` uploaded KV `payload:android:latest` (read-back verified); v0.3.40 versionCode 106 (ARM)/107 (emu), label `0.3.40`; `assembleRelease` + `assembleRelease -PuniversalTest` pass, `apksigner verify` v2+v3, `zipalign -c -P 16` pass; APK assets only loader files (no bg.dat).
  - `dist/PBStealthGecko-v0.3.40.apk` 169,318,388 B SHA-256 `307045b83b1f106f961679b88c5da48a42a80433d8df8900f8a15de547a761b0` (ARM)
  - `dist/PBStealthGecko-v0.3.40-emu.apk` 251,915,303 B SHA-256 `474659ed88e75e36fcea9023e9407f089af322af02b914fb6ceb08028ca79c79` (ARM + x86_64)
- Not live-tested on a device (no adb device at build time).

## 11. v0.3.39 (2026-12-24) — in-game `<select>` dropdowns (ChoicePrompt) + high-refresh fix/logging

- **Dropdown fix**: `createSessionAndLoad()` never set a `GeckoSession.PromptDelegate`, so GeckoView auto-dismissed every HTML `<select>` (`ChoicePrompt`) — the in-game settings dropdowns (gyro mode, FPS limit, graphics) opened nothing. Added `installPromptDelegate(GeckoSession)` on the main session and the Discord auth overlay session; `showChoicePrompt(ChoicePrompt)` flattens `choices` (+ nested `items`, skips `disabled`) and shows a native `AlertDialog`: `setSingleChoiceItems` for `SINGLE`/`MENU` (`confirm(Choice)` on pick), `setMultiChoiceItems` + OK (`confirm(String[] ids)`) for `MULTIPLE`, `dismiss()` on cancel; other prompt types unchanged (default dismiss). Logs `PBS_SELECT` (`type`, `n`, `title`). Imports `GeckoSession.PromptDelegate.{ChoicePrompt,PromptResponse}`.
- **High refresh**: `applyMaxRefreshRate()` now prefers the highest-refresh mode at the window's current resolution (`bestSameRes`) and only falls back to `bestAny`; logs `PBS_FPS` (`unlock: current=WxH@Hz chosen=id WxH@Hz target= lpChanged=`, `surface.setFrameRate <rate>`, `clear: window preferred mode reset to default`, failures); re-applies on `onWindowFocusChanged(true)` while `resumed && inGame`.
- **Build**: v0.3.39, `BRAND`/`VERSION_LABEL`/manifest label `0.3.39`, versionCode 104 (ARM) / 105 (emu); no payload change (KV `payload:android:latest` unchanged, sha `2076d769…9A8A9`). `compileReleaseJavaWithJavac` + `assembleRelease` + `assembleRelease -PuniversalTest` pass; `apksigner verify` v2+v3, `zipalign -c -P 16` pass; APK assets only loader files (no `bg.dat`).
  - `dist/PBStealthGecko-v0.3.39.apk` 169,318,388 B SHA-256 `0d2bcd74f4012957fe94141a9cf7e2397151d66a6c62e81d7ed3ceb49fd591a2` (ABIs arm64-v8a, armeabi-v7a)
  - `dist/PBStealthGecko-v0.3.39-emu.apk` 251,915,303 B SHA-256 `87019b237431c9b3f608c3e15e6c60d55b34cd963b123b721a0cfc557a8e304f` (ABIs arm64-v8a, armeabi-v7a, x86_64)
  - Not tested on a device (no adb device attached at build time). If `PBS_FPS` logs panel ≥120Hz but game FPS stays 60, the cap is inside the page → next step is a payload-side override.


## 15. v0.4.0 (2026-12-25) — guard + FPS unlock only (pro systems removed)

- Removed all gameplay assistant systems from source and payload: ESP/AIM/TRIG/TURBO/ASSIST UI and logic, overlay/fabs/menu (`EspOverlayView`, `FloatingControlView`, HUD classes, `BodyMapView`, `EspSettings`), native gyro bridge, and payload `probeMain`/`aimStep`/`ctrlStep`/`pollOnce`/gyro/assist paths. Remaining Java: `MainActivity`, `LicenseClient`, `AssetVault`, `GuardPolicyClient`, `Ed25519`.
- Kept: license key gate, 60s heartbeat/lockdown, signed auto guard policy (`slotCore-*` validation, refresh on launch/resume/5min + on-demand), guard patch on `/bundle/<active file>.js`, native refresh-rate unlock (`PBS_FPS`) and payload bound timer `requestAnimationFrame` unlock on page-ready.
- Payload: `src-readable/background.js` 9,045 B (plain sha256 `f55cf1a6aa496324bd1aa1d71bedc6f0f641afede647a143b6aa67867a82b0df`) -> `build/android-payload.dat` 9,081 B SHA-256 `331a26377c058f24662b70160b3a2a79026bc5fa176a4066cff0abb5747ed5d1`; uploaded `payload:android:latest` (read-back verified). This replaces the old pro payload, so old installs receive guard-only payload on next fetch.
- Guard test: `node scripts\test-guard-bundle.mjs slotCore-BR0xPf0R.js` -> `56219 -> 56170`, `ok:true`, rotation patched after policy refresh.
- Version: ARM versionCode 114 / `0.4.0`, emu versionCode 115 / `0.4.0-emu`; manifest label `YORUR5R5 PBMTH-v0.4.0 (MOBILE)`.
- Build/sign: `assembleRelease` + `assembleRelease -PuniversalTest` pass (JDK21, Gradle 9.7.1); apksigner v2+v3; zipalign `-P 16` pass; APK assets only loader (`background.js`, `content.js`, `manifest.json`), no `bg.dat`; DEX no pro class strings.
  - `dist/PBStealthGecko-v0.4.0.apk` 169,265,140 B SHA-256 `f5d13b63450db92821f147068cdd69c22e2298292dca13c4730f2981e8ad9b3f`
  - `dist/PBStealthGecko-v0.4.0-emu.apk` 251,857,959 B SHA-256 `922f10c5fb427d7994a309f94e7fcbd47fe79937ad6bc7ffcc2a652bcc5571b7`
- Not device-tested (no adb device attached).


## 16. v0.4.1 (2026-12-25) — browser-id reset + guard patch minimized after re-ban

- **Guard**: `patchGuardSource` now only disables top-level foreign-code watcher (`try{Jt(window)}catch` -> `try{void 0}catch`); removed host-flag `g0=!0`, `__pb.*` allowlist, and `debugger` strip edits. No `pb.attest` function body is touched; `check-patch-digest` confirms all 4 legacy anchors are outside attested fns and live test patches `slotCore-BR0xPf0R.js` 56219 -> 56215 with `ok:true`.
- **rAF unlock**: `__pbUnlockedRaf` is defined non-enumerable; bound `requestAnimationFrame` passes guard `patchedNatives` in Firefox/SpiderMonkey harness (patched guard, clean findings; ~240fps).
- **Browser identity reset**: before opening game after key activation, `MainActivity.clearSiteIdentityThenOpen()` calls `StorageController.clearDataFromBaseDomain("shootingpoint.xyz", COOKIES|DOM_STORAGES|AUTH_SESSIONS)` and waits (5s fallback) before creating the game session. This removes `pbweb.mac` localStorage and `pbweb_bid` cookie (game `browserId`) plus stale game login cookies, preventing server `browser-evade` auto-ban from a previously banned browser id; Discord cookies on discord.com are untouched.
- **Ban clue**: game `browserId-CSbIHQT1.js` persists `pbweb.mac`+`pbweb_bid`; GM panel docs mark `browser-evade` as auto-ban for same browser id and `ban-evade` for same IP if any mid-level signal. v0.4.0 only cleared license SharedPreferences, not GeckoView site data.
- **Payload**: plain 7,684 B sha256 `c085f62caea07f2f6b16d5f80a3ee8bf0fd098ef4ec70a98b4cba6e258f3673a` -> `build/android-payload.dat` 7,720 B SHA-256 `2eb7b20e0dab95c24a5b2ca8740888604e9f0e2f27c656d6ec60b7f2895479a3`; uploaded `payload:android:latest` (read-back verified).
- **Version/build**: ARM versionCode 116 / `0.4.1`, emu 117 / `0.4.1-emu`; assembleRelease + universalTest pass; sign v2+v3; zipalign `-P 16` pass; assets only loader 3 files; DEX no pro markers. `dist/PBStealthGecko-v0.4.1.apk` 169,265,140 B SHA-256 `e1befe36ba33ea12397c3f8f24ea10f67e78d6ccf2d25ca6e2aa692a94f4c14d`; `dist/PBStealthGecko-v0.4.1-emu.apk` 251,857,959 B SHA-256 `f0862c93f0485ee347f6e36dac60ccf3f27ef32155aff5f1cd92aa8cea57f489`.
- Not device-tested (no adb device).

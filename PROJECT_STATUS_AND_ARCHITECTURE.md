# YORUR5R5 × HIGHTBLACK — Project Status & Architecture (2026-12-28)

เอกสารสรุประบบทั้งหมดใน workspace `PB-old-checkpoint1` เพื่อให้เห็นภาพรวมทุกแพลตฟอร์ม, ลิงก์ R2/D1, คีย์สโตร์, และขั้นตอนบิลด์ล่าสุด

---

## 1. ภาพรวมผลิตภัณฑ์ทั้งหมด (Products Matrix)

| โฟลเดอร์ | แพลตฟอร์ม | โหมดการทำงาน | Platform Key | Zero-Payload (RAM-Only) | สิทธิ์พิเศษ Android |
|---|---|---|---|---|---|
| `ROGMacroGecko/` | Android (ARM64/ARMv7) | **All-in-One GeckoView 162** (ShootingPoint) | `android_macro_ext` | `InMemoryDexClassLoader` (`POST /api/v1/payload/android-macro`) | **ไม่มี** (`INTERNET` อย่างเดียว — ไม่ติด Play Protect / Restricted Settings) |
| `ROGMacroOverlay/` | Android (ARM64/ARMv7/x86_64) | **External Overlay** (ใช้ได้ทุกเกม/แอป) | `android_macro_ext` | `InMemoryDexClassLoader` (`POST /api/v1/payload/android-macro`) | `Overlay` + `Accessibility` + `Wireless Debugging (Android 11+)` |
| `ROGMacroIOS/` | iOS (IPA) | **Clean WKWebView + Native `UITouch`** (ShootingPoint) | `ios_macro_ext` | R2 `payloads/ios-macro-ext/latest.json` (`POST /api/v1/payload/ios-macro`) | — (Zero JS injection, Clean 100%) |
| `PBStealthLite/` | Android (GeckoView 162) | **PBMB THAILAND v1.1.3** (Full Option + ESP) | `mobile` | KV V3 payload | — |
| `PBStealth/` | Windows (.NET 8) | **PC-FULLOPTION / PC-BYPASSMOBILE** | `pc` / `pc_bypass` | Remote PS loader | — |
| `serverlicens+discoard/` | Cloudflare Workers + D1 + R2 + Supabase | **License Server, Admin/Reseller Web, Discord Bot** | ทั้งหมด | ให้บริการทุก Payload + Download | — |

---

## 2. รายละเอียดแต่ละโมดูลที่อัปเดตล่าสุด

### 2.1 `ROGMacroGecko/` — Android All-in-One ShootingPoint (แนะนำสำหรับลูกค้า ShootingPoint)
- **Package**: `com.yorur.rogmacrogecko` (`versionCode 1`, `versionName 1.0.0`, `minSdk 26`, `targetSdk 35`)
- **Release APK (เครื่องจริง ARM64/ARMv7)**:
  - Local: `ROGMacroGecko/app/build/outputs/apk/release/app-release.apk` (`174,023,797 B`, SHA-256 `babd67ee087674433bbb283cdf2b8c6e46c7e348015639ac191c82d7b6f87870`, `debuggable=false`, เซ็น V1+V2 ด้วย `ROGMacroOverlay/release.jks`)
  - R2: `pb-launchers/downloads/YORUR5R5-ShootingPoint-Macro-v1.0.0.apk`
  - D1 `download_links`: `id = 402` (`game = shootingpoint`, `platform = android_macro_ext`, `label = APK-MACRO_EXTERNAL`, `updated_at = 1798574058`)
  - Live Payload: R2 `pb-launchers/payloads/android-macro-ext/latest.json` (`v1.3.0`, `CoreMacroEngine` RAM-only DEX + 3 พรีเซ็ตโหมดกดค้าง `กล`, `สไน`, `ซอง`)
- **ความสะอาด (Anti-Ban)**:
  - ใช้เอนจิ้น **Mozilla GeckoView 162** (Firefox Android แท้) — **ไม่มี `X-Requested-With`**, **ไม่มี `; wv)`**, **ไม่ฉีด JS** เข้าหน้าเกม
  - มาโครส่ง Native Android `MotionEvent` (`GeckoMacroRunner.java`) ตรงเข้า `GeckoView.onTouchEvent()` พร้อม Aim-Drag เปิดถาวร (`(0.51, 0.50)`) และวางปุ่มบน `rootFrame` โดยตรง (ไม่ใช้ wrapper เต็มจอ) รองรับ 2–4 นิ้วเต็มรูปแบบ
  - รองรับ HTML `<select>` Dropdown (`PromptDelegate`) + Autoplay/Storage (`PermissionDelegate`) + Native 120Hz/144Hz/165Hz (`applyMaxRefreshRate()`, Zero JS Hook)
  - ตรวจ x86/BlueStacks อัตโนมัติเพื่อเปิด `gfx.webrender.software: true` กันจอขาว ส่วนมือถือจริง ARM64/ARMv7 ใช้ Hardware GPU เต็มรูปแบบ (`glMsaaLevel(0)`)
- **UX/UI Studio 4 แท็บ (ตรงตาม `ROGMacroIOS`)**:
  1. **`มาโคร`**: โหมด (แตะเริ่ม/หยุด · กดค้าง · 1 ครั้ง) + ไทม์ไลน์ Logitech G HUB (`MacroTimelineView`)
  2. **`ปุ่มกด`**: รูปทรง สี ขนาด ความทึบ และชื่อปุ่มของโปรไฟล์ที่เลือก
  3. **`เป้ากลาง`**: เป้ากลางจอ 5 รูปแบบ (`+`, `จุด`, `วง`, `T`, `X`), 6 สี, ขนาด `4–36dp`, ความทึบ `20–100%` (`CrosshairOverlayView.java`)
  4. **`ระบบ`**: ความทึบไอคอนหมาป่า, ซ่อนเป้าจุดคลิกตอนเล่นจริง, เอฟเฟกต์ VFX, ปุ่มล้างแคชเบราว์เซอร์ (Aim-Drag เปิดถาวรเป็นค่าเริ่มต้น ถอดสวิตช์เปิด-ปิดออกแล้ว)
- **Mini Dock**: ถอดปุ่ม `✕` ปิด Overlay ออกแล้ว เพื่อกันลูกค้ากดปิดปุ่มหมาป่าหาย

### 2.2 `ROGMacroOverlay/` — Android External Overlay (ใช้ได้กับทุกเกม/แอปในเครื่อง)
- **Package**: `com.yorur.rogmacro` (`versionCode 3`, `versionName 1.2.0`, `minSdk 24`, `targetSdk 35`)
- **Release APK**: `ROGMacroOverlay/app/build/outputs/apk/release/app-release.apk` (`debuggable=false`, เซ็นด้วย `ROGMacroOverlay/release.jks`)
- **ฟีเจอร์ที่เพิ่ม**:
  - **Zero-Payload RAM-Only** (`PayloadRuntime.java` + `CoreMacroEngine.java` แยกไว้ใน `payload-src/` ไม่คอมไพล์ลง APK)
  - **หน้าล็อกอินไลเซนส์คีย์แบบ iOS** บังคับยืนยันคีย์ + โหลด DEX เข้า RAM ทุกครั้งที่เปิดแอป + Heartbeat ทุก 5 นาที
  - **โปรไฟล์เริ่มต้นจากเซิร์ฟเวอร์**: `กล`, `สไน`, `ซอง` (3 โค้ด `ROG1:` ของผู้ใช้)
  - **ตัวเลือกเกม/แอปเป้าหมาย** (`MainActivity.java`): ดึงไอคอนจริง + ค้นหาได้ + การ์ดแสดงเกมที่เลือกอยู่บนหน้า Dashboard
  - **เปิด Multi-Touch บน Android 11+ (Wireless Debugging)**: กดปุ่มสีเหลือง `Multi-Touch` เปิดหน้าต่างจับคู่รหัส 6 หลักพร้อมคู่มือ 3 ภาษา (**TH / EN / ID**) และปุ่มสลับภาษาบนแถบด้านบน
  - **Aim-Drag**: เปิดเป็นค่าเริ่มต้น (`true`) ใน `MacroStore.java`

### 2.3 `ROGMacroIOS/` — iOS Clean External (WKWebView + Native `UITouch`)
- **สถานะ Git**: Push ขึ้น GitHub (`https://github.com/rlrclt/PB-old-checkpoint1`, branch `rog-macro-ios-app`, commit `204cce7`)
- **Zero-Payload**: อัปโหลดขึ้น R2 `pb-launchers/payloads/ios-macro-ext/latest.json` (`76,997 B`)
- **ฟีเจอร์**: ถอด JS injection ออก 100%, ใช้ Native `UITouch` + `UITouchesEvent` (`ROGTouchInjector.m`) พร้อมช่อง Aim-Drag slot `4`, Studio Panel clamp ขอบจอปลอดภัย, เปลี่ยนภาษา TH/EN/ID, คู่มือดีเลย์ Logitech G HUB, ลบ/คืนค่าโปรไฟล์เริ่มต้น, เป้ากลางจอ 5 แบบ
- **เอกสารสถาปัตยกรรม FPS & Anti-Cheat**: `ROGMacroIOS/DOCS_FPS_AND_ANTICHEAT.md`
- **เอกสารสถาปัตยกรรม & เทรน Mobile AI Aimbot (Android & iOS)**: `DOCS_MOBILE_AI_AIMBOT.md`

### 2.4 `serverlicens+discoard/` (`pb-license-server`)
- **Production URL**: `https://pb-license-server.l41nzxgen1c3.workers.dev`
- **Worker Version ล่าสุด**: `42dfc0de-d5cb-45b0-87ee-b5b0f8a2e4fa`
- **ฐานข้อมูล**: Cloudflare D1 `pb-licenses` + Supabase Postgres (ซิงก์ schema ครบ `tiktok_id`, `facebook_id`, `reseller_id`, `hwid_reset_code` + D1 fallback ใน `makeDualD1`)
- **ฟีเจอร์ที่อัปเดต**:
  - **Zero-Payload Endpoints**: `POST /api/v1/payload/ios-macro` และ `POST /api/v1/payload/android-macro`
  - **แผงลูก (`/reseller`)**: ยกระดับ 1:1 เทียบเท่า `/admin` (Key Inspector ครบทุกปุ่ม, ปรับเวลา +/-, ผูก Discord/TikTok/Facebook, รีเซ็ต/ปลดล็อก HWID, ระงับ/แบน/ลบ, กดคีย์เพื่อคัดลอก) + หน้า **ออเดอร์บอท** (`GET /api/reseller/orders`, `POST /api/reseller/orders/decide`)
  - **Discord Bot (`รับโปรแกรม`)**: เพิ่มปุ่ม `🌐 ดาวน์โหลดผ่านเว็บไซต์` (`/get?key=<คีย์>`) ทุกครั้งที่กดรับโปรแกรม

#### ตาราง `download_links` ปัจจุบันของเกม `shootingpoint` (D1 Production)

| ID | Platform | Label | URL / R2 Key | Kind |
|---|---|---|---|---|
| 381 | `pc` | `PC-FULLOPTION` | PowerShell `irm .../ps \| iex` | `text` |
| 382 | `mobile` | `APK โปร` | `r2://downloads/PBMB-THAILAND-v1.1.3-android.apk` | `url` |
| 383 | `ios` | `IOS โปร` | Telegram One iBot | `url` |
| 384 | `pc_bypass` | `PC-BYPASSMOBILE` | PowerShell `irm .../ps/mobile \| iex` | `text` |
| 385 | `ios_macro_ext` | `IOS-MACRO_EXTERNAL` | Telegram One iBot | `url` |
| 402 | `android_macro_ext` | `APK-MACRO_EXTERNAL` | `r2://downloads/YORUR5R5-ShootingPoint-Macro-v1.0.0.apk` | `url` |
| 403 | `android_macro_ext` | `APK-MACRO_OVERLAY (ทุกเกม)` | `r2://downloads/YORUR5R5-ROGMacroOverlay-v1.2.0.apk` | `url` |

---

## 3. เครื่องมือบิลด์และ Keystore บนเครื่องนี้

- **JDK 21**: `C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot`
- **Gradle 9.7.1**: `C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat`
- **Android SDK / d8**: `C:\Users\YoruDekD\AppData\Local\Android\Sdk\build-tools\36.0.0\d8.bat`
- **Release Keystore (ใช้ร่วมกันทั้ง `ROGMacroOverlay` และ `ROGMacroGecko`)**: `ROGMacroOverlay/release.jks` (`alias: yorur_rogmacro`, อายุ 10,000 วัน — **ห้ามลบหรือทำหาย**)

### คำสั่งบิลด์ด่วน (PowerShell)

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
$gradle = 'C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat'

# 1. บิลด์ ROGMacroGecko Release APK (มือถือ Android จริง)
Set-Location C:\Users\YoruDekD\Documents\PB-old-checkpoint1\ROGMacroGecko
& $gradle assembleRelease

# 2. บิลด์ ROGMacroOverlay Release APK (External Overlay)
Set-Location C:\Users\YoruDekD\Documents\PB-old-checkpoint1\ROGMacroOverlay
& $gradle assembleRelease

# 3. อัปโหลดขึ้น R2 (หลังบิลด์ ROGMacroGecko)
Set-Location C:\Users\YoruDekD\Documents\PB-old-checkpoint1\serverlicens+discoard\license-server\live-download
npx wrangler whoami
npx wrangler r2 object put pb-launchers/downloads/YORUR5R5-ShootingPoint-Macro-v1.0.0.apk `
  --file="C:\Users\YoruDekD\Documents\PB-old-checkpoint1\ROGMacroGecko\app\build\outputs\apk\release\app-release.apk" `
  --content-type="application/vnd.android.package-archive" --remote
```


---

## Changelog — 2026-12-29

### 1. Fly Watcher (`scripts/guard-watch.mjs` / `pb-guard-watch-rlrclt`)
- **Resolved HTTP 404 on `/releases/latest`:** Promoted `rlrclt/pb-native-releases@v0.8.31` to `Latest` and added automatic `/releases?per_page=10` + `PATCH make_latest: "true"` fallback in `scripts/guard-watch.mjs`.
- **Loop Anti-Cheat Fail-Closed Gate:** Added structural count guard (`GuardBeat <= 2`, `ClockWatch <= 1`) so any future loop anti-cheat expansion halts auto-approval and alerts Discord.
- **Live Guard Policy:** Updated to `slotCore-TcKBNRmS.js` (`56,201 bytes`, SHA-256 `3561668bbc2faa01c681b1efdabb2b317fc4d6d3a7e5552af68323b1e905fff8`, `seq=1798511846567`). Deployed to Fly (`Machine 78156d1c610dd8`).

### 2. License Server (`pb-license-server` — Version `0d407a10-986f-4736-a850-bf28e91ffa23`)
- Added `/ps/gm-test` route serving `pb-launchers/payloads/gm-test/latest.ps1`.
- Added **Per-Platform Announcement System**:
  - Public: `GET /api/v1/announcement?platform=<pc|ios|android|ios_macro|android_macro>`
  - Admin: `GET/POST /api/admin/announcements` (stored in D1 `bot_settings.platform_announcements`)
  - Admin Console sidebar menu: **`ประกาศหน้าแอป`** (`view-announcements`) for 5 platforms.
- **Outage Compensation:** Added `+3 hours` (`10,800s`) to 139 active/recently-expired keys in D1 `pb-licenses` affected since `2026-12-29 05:56 GMT+7`.

### 3. PBStealth (PC) & PBStealthGMTest
- Added `ForcePopTopMost()` (`SetWindowPos(HWND_TOPMOST)` + `SetForegroundWindow`) to `LicenseForm.cs` & `SettingsForm.cs` in both `PBStealth` and `PBStealthGMTest`; rebuilt and uploaded `/ps`, `/ps/mobile`, and `/ps/gm-test` to R2.
- Cleaned 28 obsolete `0.8.84`–`0.8.89` build artifacts from `PBStealth/dist/`.
- Updated `PBStealthGMTest/GmModule.cs` against live `main-CAe5hCIF.js` (`723 KB`) to use `findPb()` (iframe support) + `pb.pbWeapons().equip(weaponId)` + `w.db` weapon scanner.

### 4. PBStealthLite (Android)
- Fixed `MainActivity.java` `aimHold`: `"hold"` mode now binds strictly to the `FIRE` button (`macroFireHeld || macroFireOne`) instead of arbitrary screen touches (`touchHeld`).
- Changed `unlockFps` default to `false` on first launch (users can still toggle ON manually).
- Updated `GuardPolicyClient.java` fallback to `slotCore-TcKBNRmS.js`.
- Built Release APK (`PBStealthLite/app/build/outputs/apk/release/app-release.apk`, `173,130,700 bytes`, SHA-256 `9c6ae7d2793b9bac53f83b6b0d8be0cca82b3c4c041466f285018b0683124304`) and uploaded to R2 `pb-launchers/downloads/PBMB-THAILAND-v1.1.3-android.apk`.

### 5. PBStealthIOS (iOS)
- Removed JS `requestAnimationFrame` / `cancelAnimationFrame` `setTimeout(0)` hook in `PBStealthIOS/scripts/gecko-prelude.js` (kept native `FpsUnlocker.swift` 120Hz).
- Added live announcement banner on License Key screen (`GameViewController.swift`, fetches `/api/v1/announcement?platform=ios`).
- Added **TRIG Toggle Mode** (`triggerToggle`) in `PanelView.swift` & `GameViewController.swift`.
- Updated `GuardPolicy.swift` fallback to `slotCore-TcKBNRmS.js`. *(Pending push/CI build for new IPA.)*


---

## 2026-12-30 Update — Multi-Touch Fixes, ROGMacroGecko 144Hz/Dropdown, & PBStealthGMTest Findings

### 1. `PBStealthLite` (Android GeckoView) — Multi-Touch Walk-Drop Fix
- **Root Cause**: `MainActivity.java` `forwardTouchToGecko()` synthesized single-pointer `MotionEvent.obtain(..., ACTION_DOWN/UP, x, y, 0)` (`pointerId = 0`), which cancelled the player's left-thumb movement joystick (`pointerId = 0`) in `GeckoView` whenever a macro button was pressed and dragged.
- **Fix (`PBStealthLite/app/src/main/java/com/yorur/pbstealthlite/MainActivity.java`)**:
  - Track active real `GeckoView` pointers via pass-through `geckoView.setOnTouchListener` (`activeGeckoPointers`).
  - Synthesize multi-pointer `MotionEvent` preserving all real pointers + macro drag on dedicated `SYNTH_POINTER_ID = 31` (`ACTION_POINTER_DOWN` / `ACTION_MOVE` / `ACTION_POINTER_UP`).
- **Verification**: Compiled cleanly with Gradle `9.7.1` + JDK 21 (`:app:compileReleaseJavaWithJavac`, `BUILD SUCCESSFUL`). *(Not yet rebuilt into Release APK / uploaded to R2.)*

### 2. `ROGMacroGecko` (`APK-MACRO_EXTERNAL`, D1 `download_links id = 402`) — Real-Phone Multi-Touch, Always-On Aim-Drag, Dropdown, & Native 144Hz (**Customer-Verified on Real Android Phone**)
- **Root-Cause Fix for Real-Phone Multi-Touch Lockout (`MainActivity.java`, `FrameOverlayHost.java`)**:
  - Removed the fullscreen `MATCH_PARENT` `overlayHostView` wrapper `FrameLayout` that sat above `geckoView`. In Android `ViewGroup.dispatchTouchEvent`, once any trigger button inside a fullscreen wrapper held a `TouchTarget`, `getTouchTarget(overlayHostView) != null` caused `rootFrame` to assign **every subsequent finger anywhere on screen** (`ACTION_POINTER_DOWN` — camera drag, walk joystick, ADS) to `overlayHostView` instead of `geckoView` (worked on single-cursor BlueStacks and iOS `ROGPassthroughView.hitTest:`, broke on real multi-touch Android phones when pressing macro first or playing 3–4 finger claw).
  - `FrameOverlayHost` now attaches each small overlay view directly to `rootFrame` (inserted below `licenseOverlay`) with `setMotionEventSplittingEnabled(true)` and enforces `FLAG_NOT_TOUCHABLE` on play-mode reticles, allowing all other fingers to route straight into `geckoView`.
- **GeckoView `PanZoomController` & Multi-Touch Engine (`GeckoMacroRunner.java`)**:
  - Bidirectional multi-touch merger (`realTouches` + `LinkedHashMap` `activeTouches` via `onTargetTouch()` + `dispatchMerged()`) with continuous `gestureDownTime` and monotonic `lastEventTime` so `PanZoomController` (`mLastDownTime` check) never drops moves regardless of finger order.
  - Synthesizes raw screen coordinates + `ev.offsetLocation(-ox, -oy)` so `ev.getRawX() - ev.getX() == ox`, preventing `PanZoomController.onScreenOriginChanged(0, 0)` from shifting taps by notch/cutout width onto adjacent HUD buttons.
  - Calls `targetView.onTouchEvent(ev)` directly (avoids re-entrant `ViewGroup.dispatchTouchEvent`), cleans stale `realTouches` on fresh `ACTION_DOWN`, and handles `MacroStep.Type.DOWN`/`UP` per `targetId`.
- **Always-On Aim-Drag & Scale-Safe Coordinates (`TriggerOverlayManager.java`, `MacroStore.java`)**:
  - Removed Aim-Drag toggle from Settings UI and hardcoded `MacroStore.isAimDragEnabled() = true`.
  - Replaced multi-touch-broken `event.getRawX()`/`getRawY()` with `v.getLocationOnScreen(vLoc) + event.getX(pi) * v.getScaleX()` + `activePid` pointer tracking + `ACTION_POINTER_UP` handling (immune to 0.92x button scale animation and multi-pointer OEM ROM quirks).
  - Anchors immediate `ACTION_DOWN` Aim-Drag at `(0.51f, 0.50f)` right next to the center crosshair — guaranteed clear of `c4 [0.56, 0.42]`, `use [0.56, 0.60]`, and `.pb-touch-move-zone` in both left-stick and right-stick layouts, satisfies `lookSide: "right"` / `"both"`, never clicks HUD buttons, and bypasses `fireDrag=off`.
- **Browser Compatibility & 100% White Native 144Hz (`MainActivity.java`)**:
  - Added `PromptDelegate` (`onChoicePrompt` for HTML `<select>` dropdowns, `onAlertPrompt`, `onButtonPrompt`, `onTextPrompt`) and `PermissionDelegate` (autoplay audio + persistent storage).
  - Added native Android `applyMaxRefreshRate()` (`preferredDisplayModeId` + `preferredRefreshRate` + `geckoView.setRequestedFrameRate`) for 120Hz/144Hz/165Hz displays — **zero JS injection, zero `requestAnimationFrame` hook** (100% safe against `ClockWatch` / loop anti-cheat).
- **Build, Deploy & Verification**:
  - Signed Release APK: `ROGMacroGecko/app/build/outputs/apk/release/app-release.apk` (`174,023,797 B`, SHA-256 `babd67ee087674433bbb283cdf2b8c6e46c7e348015639ac191c82d7b6f87870`).
  - Uploaded to R2 `pb-launchers/downloads/YORUR5R5-ShootingPoint-Macro-v1.0.0.apk` and updated D1 `download_links id = 402` (`updated_at = 1798574058`).
  - Verified live R2 payload `pb-launchers/payloads/android-macro-ext/latest.json` (`v1.3.0`, `CoreMacroEngine` DEX + 3 hold-repeat presets `กล`, `สไน`, `ซอง`).
  - **Device Verification**: Confirmed working by customer on real Android phone (2026-12-30).

### 3. `ROGMacroOverlay` (`APK-MACRO_OVERLAY`, D1 `download_links id = 403`) — Evdev `BTN_TOUCH` Fix
- **Root Cause**: `TouchBridgeServer.java` emitted `EV_KEY BTN_TOUCH = 0` on `releaseMacroSlot` / `releaseAllMacroSlots` / `flushAll`, which cancelled the player's physical walk finger on Slot 0.
- **Fix**: Removed `EV_KEY BTN_TOUCH = 0` emission; only release macro/aim slots (`11..15`) via `ABS_MT_TRACKING_ID = -1`.
- **Build**: Built signed Release APK `ROGMacroOverlay/app/build/outputs/apk/release/app-release.apk` (`25,077,343 B`, SHA-256 `e9156ce8785901db87d7bf3c31222c038d5b2283a57a40f873945225fb42bbcc`). *(Pending R2 upload if requested.)*

### 4. `PBStealthGMTest` (`/ps/gm-test`) — Dedicated GM UI Tab & ShootingPoint Server Authority Findings
- **UI & Catalog**:
  - Extracted 3,692 weapons from `ไฟล์โมเดลเกม/site/data/items.js` into embedded `PBStealthGMTest/weapons_catalog.tsv.gz` (`28,637 B`).
  - Added dedicated **`เสกปืน/ยศ` (`GM SPAWN`)** tab in `PBStealthGMTest/SettingsForm.cs` with real-time search, category filter, double-click equip, Rank preset dropdown (`#53 GM`..`#0`), and live status bar.
  - Updated `PBStealthGMTest/GmModule.cs`: `w.equip(id)` + `w.switchTo(slot)` pulls spawned weapon into hand immediately; `w.db.all()` (`5,799` live items) used for scan & name lookup.
  - Uploaded packed payload to R2 `pb-launchers/payloads/gm-test/latest.ps1` (`2,900,580 B`, SHA-256 `df627b88cf466675083d17ec8ed469f9c728a77ab120b1178fda422ade5887b0`).
- **Verified ShootingPoint Online Server Authority (DO NOT RE-ATTEMPT CLIENT-SIDE SERVER SPOOF)**:
  - Unlike PBNEO (WASM client-trusted `HitDataEntry`), ShootingPoint online matches run **server-authoritative combat** (`9009 COMBAT_REQ` / `9010 COMBAT_ACK`, `pb.net.combat.fire(weaponId)`, `pb.net.setRespawnWeapons([{ itemId, objectId }])`).
  - Live match testing confirmed: sending an unowned `weaponId` directly to `combat.fire` or `setRespawnWeapons` results in **0 damage** (server validates `itemId + objectId` ownership).
  - **Working Mode on Online Matches**: **`เสกปืน (Skin+ยิงตาย)`** — proxies `pb.net.sendFire` and `pb.net.sendState` to report the real owned `origSlots[slot]` weapon ID to the server while rendering the spawned weapon's 3D model, audio, and effects locally. (Best used with same-class weapons so fire-rate matches server checks.)
  - **Rank Spoof Note**: In ShootingPoint matches, `window.__pb` (`pb.net.roster` / `pb.match.actors`) has no `rank` field (`{ slot, name, team }` only); rank is rendered in the Lobby/Profile UI outside `window.__pb`.

---

## 2026-12-31 Update - Live Scan, UA Gate Fixes, PBStealthLite v1.1.5, ROGMacroGecko Macro & PBStealthIOS Payload

### 1. Live website scan (dump-shootingpoint refreshed)
- Re-dumped live ShootingPoint bundle via CDP: `scripts/` 265 scripts, `resources/` 77, `dom-snapshot.html`, `network-resources.json`, `summary.json` updated (stale files pruned).
- New live guard: `slotCore-TcKBNRmS.js` (56,201 B, SHA-256 `3561668bbc2faa01c681b1efdabb2b317fc4d6d3a7e5552af68323b1e905fff8`), live policy `seq=1798511846567`, `guard_gate=observe`, `shield_mode=observe`.
- **Unofficial-app gate found**: `boot-DlH49ojW.js` allows only UA versions `2.1.0`, `2.2.0`, `2.2.1` for `PBMBApp/<ver>`; server rejects Gecko/Firefox UA with `403 {"error":"unofficial app"}` on account API and `wss://shootingpoint.xyz/tcp?target=game...` (`403 Forbidden`); Chrome UA returns validation / `101 Switching Protocols`.
- Fix pattern (PBStealthLite + ROGMacroGecko): keep native Gecko/Firefox UA for documents/Cloudflare Turnstile, use built-in WebExtension `webRequest.onBeforeSendHeaders` to rewrite `User-Agent` to Chrome only for `shootingpoint.xyz` / `*.shootingpoint.xyz` requests (HTTP `/api/*` and `wss://.../tcp`). Native `setUserAgentOverride` is not used (it breaks Turnstile).

### 2. PBStealthLite v1.1.5 (Android, package `com.yorur.pbstealthlite`, versionCode 8)
- UA bridge: `assets/pbgecko_ext/background.js` + `manifest.json` (`webRequest`, `webRequestBlocking`, `<all_urls>`), header rewritten for `shootingpoint.xyz` host incl. WebSocket; native UA override removed.
- AIM: `hold` mode sends `aim_config.active=true` + `fireGate=true`; payload `aimStep()` checks `pb.input.button(0)` (in-game fire) before locking. Floating AIM button is hold-only (no tap toggle; press/hold = aim, release = stop), highlights while held; `aim_config.enabled = aimOn || aimBtnHeld`.
- Payload `payload-android-fulloption` updated: `dist/bg.js` 158,257 B, SHA-256 `d3015ffc12610c8e89afe9ef3d19b501e23caa39428dd091b05d6ea437a1cdf7`; uploaded KV `payload:android-fulloption:latest` + R2 `payloads/android-fulloption/latest.js` (read-back verified).
- Builds:
  - `PBStealthLite/dist/PBMB-THAILAND-v1.1.5-android.apk` - 173,131,548 B, SHA-256 `7c11ca6b656c81d518619421af427c33d5a50799ee04c60684209a358b0bac1d` (ARM real phone)
  - `PBStealthLite/dist/PBMB-THAILAND-v1.1.5-emu.apk` - 255,725,859 B, SHA-256 `ccae6ea1aded850d83ae5230457b82a7702b6521f53a553ffaa2c4583126855b`
  - R2: `pb-launchers/downloads/PBMB-THAILAND-v1.1.5-android.apk`; legacy key `PBMB-THAILAND-v1.1.3-android.apk` overwritten with same v1.1.5 file.

### 3. ROGMacroGecko macro flavor (no aiaim, package `com.yorur.rogmacrogecko`)
- Added built-in extension `app/src/main/assets/pbgecko_ext/` rewriting `User-Agent` to Chrome for `shootingpoint.xyz` requests (HTTP + `wss://.../tcp`); removed native UA override so Turnstile works.
- `MainActivity`: `installUaBridgeThenLoad()` installs extension before loading `GAME_URL`.
- Built macro flavor: `ROGMacroGecko/dist/ROGMacroGecko_MACRO-v1.0.0.apk` - 263,404,622 B, SHA-256 `49de3c23232e09c4cd757605a3d42c596f2e89cb797a466eaa3c2d6d4ea273ef`; uploaded R2 `pb-launchers/downloads/YORUR5R5-ShootingPoint-Macro-v1.0.0.apk` (read-back verified).

### 4. PBStealthIOS payload / scripts
- Fixed `PBStealthIOS/scripts/pack-ios-payload.mjs` source to `serverlicens+discoard/payload-macro/src-readable/background.js`; removed obsolete `PBStealthMobile/sync-webview` step from `build.sh`.
- New `PBStealthIOS/build/ios-payload.dat`: 115,073 B, SHA-256 `c382f9740a6fcb25a6b76301dd3476dbc47af58e51bc2eec01bac747c5354f72`; uploaded KV `payload:ios:latest` + R2 `payloads/ios/latest.dat`.
- Swift updates: TRIG Toggle Mode (`triggerToggle`), platform announcement banner, guard pin `slotCore-TcKBNRmS`, prelude rAF hook removed.
- Commit `779fe76` pushed to `origin/rog-macro-ios-app` and `gitlab/rog-macro-ios-app`.


---

## 2026-01-02 Update - Live Match-Frame Architecture & PBStealthIOS Aim Fix

### Live site changes (Jan 2 2027)
- Guard renamed: `slotCore-BVw779Ig.js` (56,201 B, SHA-256 `dfc4d6edf7a8c212a1adaf2c46dc10efff55ca55fa95b698b72b6ee9d18e971e`), policy `seq=1798860186895`, `min_app=0.8.19`, `guard_gate=observe`, `shield_mode=observe`.
- New bundles: `index-DGXNbrXa.js`, `pb-base-DU9MaEu8.js`, `main-CUS-vuAA.js`, `match-7Ra4EsnQ.js`, `announcementBanner-BgFeuhus.js`.
- Online matches now run inside a same-origin iframe `/bundle/match/index.html` (`pb-match-frame`). The top page installs `__pbMatchFrame.win()` and forwards `__pb`/`__pbR`/`__pbMem`/`__pbStop` via getters when the top guard flag is true. `?play=all` is the direct-match test path (no iframe).

### PBStealthIOS root causes
1. WKUserScript runtime, guard preload and polyfills were `forMainFrameOnly: true`, so the match iframe loaded the unpatched guard (`g0=false`). The iframe never published `window.__pb`; `findPb()` returned null and aim/ESP failed with `no-pb`.
2. `GuardPolicy.swift` fallback pin was stale (`slotCore-TcKBNRmS.js`).
3. Payload `findPb()` preferred the top-frame `__pb` proxy over `__pbMatchFrame.win()`, using the top document viewport/canvas instead of the match realm.

### Changes
- `PBStealthIOS/Resources/frame-guard.js` (new): self-contained guard preload + importmap patch injected into same-origin match iframes (hostname `shootingpoint.xyz`, skips top frame). `patchGuardSource` byte-identical output to payload on the live guard; importmap retries via MutationObserver/setInterval if `documentElement` is not ready at document start.
- `PBStealthIOS/Sources/GameViewController.swift`: injects polyfills, guard preload and frame-guard into all frames (`forMainFrameOnly: false`) under a `shootingpoint.xyz` hostname guard; preload + frame-guard combined in one script so preload is always set first; runtime stays main-frame only.
- `PBStealthIOS/scripts/gecko-epilogue.js`: importmap install fallback when `document.head/documentElement` is not ready at document start.
- `PBStealthIOS/Sources/GuardPolicy.swift`: defaults updated to `slotCore-BVw779Ig.js` / `dfc4d6ed...`.
- `serverlicens+discoard/payload-macro/src-readable/background.js`: guard constants updated to `slotCore-BVw779Ig.js`; `findPb()` in `probeMain`/`aimStep`/`ctrlStep` now prefers `__pbMatchFrame.win()` then `w.__pb` then `window.frames`.
- Rebuilt `PBStealthIOS/build/ios-payload.dat`: 115,553 B, SHA-256 `5585f17923f95ba1e38c6626ac29f2e075f4c8ee3174f280db8854cafff76d37`.

### Verification
- `node --check` on background.js and frame-guard.js; `pack-ios-payload.mjs` vm syntax checks + obfuscation OK.
- Live guard patch parity: `frame-guard.js` patch output === payload `patchGuardSource` output (56,152 chars, `const g0=!0`, `__pb.*` allow regex).
- CDP same-origin iframe test: frame-guard injected importmap into `/bundle/match/index.html`, blob module import loaded `match-7Ra4EsnQ.js`, `__pbGuardPatched` set.
- Direct live `?play=all&touch=1` with patched guard: `__pb` present, `aimStep()` tracked and rotated yaw/pitch via `player.addLook` + `updateCamera()`.

### Remaining deploy steps
- Rebuild unsigned IPA on macOS/CI (Swift + Resources changed; `frame-guard.js` must be bundled).
- Upload new `ios-payload.dat` to KV `payload:ios:latest` + R2 `payloads/ios/latest.dat`.


---

## 2026-01-02 Update 2 - Shared Version System & Force-Update Notice (PBStealthIOS 1.8.6)

### Version system
- Single source of truth: `PBStealthIOS/project.yml` (`MARKETING_VERSION` = `1.8.6`, `CURRENT_PROJECT_VERSION` = `34`).
- `PBStealthIOS/scripts/bump-version.mjs` bumps both fields (`patch` default, `minor`, `major`, `build`, or `set x.y.z`) so the IPA version always moves with the release.
- `PBStealthIOS/scripts/pack-ios-payload.mjs` reads the same fields and stamps `PB_IOS_VERSION`, `PB_IOS_BUILD`, `PB_PAYLOAD_VERSION` (`1.8.6.34`) into the payload runtime, exposed as `__pbGeckoBridge.version`.
- Rebuilt `PBStealthIOS/build/ios-payload.dat`: 115,638 B, SHA-256 `43bcc313cfdc44b121641fa837367911d74bd4fe3907cf71f68e72d955fa8671`; uploaded KV `payload:ios:latest` + R2 `payloads/ios/latest.dat` (read-back verified).

### Update-required gate
- Worker `/api/v1/ios/update/manifest` serves the iOS update manifest (KV `app_update:ios`, mirrored in D1 `bot_settings`).
- Admin `GET/POST /api/admin/app-update?platform=ios` manages the manifest (fields: `versionName`, `versionCode`, `minVersionName`, `minVersionCode`, `force`, `download_url`, `message`, `notes`). POST writes KV + D1.
- Worker gates `POST /api/v1/activate`, `/api/v1/heartbeat`, `/api/v1/payload` for platform `ios` when current version/build is below the manifest minimum or `force` requires the latest. Response HTTP 423: `{ok:false, reason:"lockdown", code:"update_required", update_required:true, min_version, latest_version, download_url, message}`.
  - Old clients (<=1.8.5) map `reason:"lockdown"` to the server `message`, so they get a clear Thai update notice on activation/heartbeat/payload fetch.
  - New 1.8.6 client parses `update_required`, `latest_version`, `download_url` and shows a blocking update dialog (with an Update button when `download_url` is set). Requests now send `app_version` + `app_build`.
- Live manifest set for rollout: `versionName=1.8.6`, `versionCode=34`, `minVersionName=1.8.6`, `minVersionCode=34`, `force=true`, message "มีอัปเดตเวอร์ชันใหม่ v1.8.6 — กรุณาอัปเดตแอปเป็นเวอร์ชันล่าสุดก่อนเล่น" (no download URL yet; update via admin endpoint when ready).
- Worker deployed (Version ID `18a49dbe-21c3-4312-aae1-1ff4ecd2f7da`). Live verification: `/api/v1/ios/update/manifest` = 200; old 1.8.5/33 activate/heartbeat/payload = 423 `update_required`; 1.8.6/34 passes the gate (falls through to normal key validation).

### How to release the next version
```powershell
node PBStealthIOS/scripts/bump-version.mjs        # patch + build bump (or minor/major/build/set x.y.z)
node PBStealthIOS/scripts/pack-ios-payload.mjs   # stamps project.yml version into payload
# build IPA on macOS/Xcode (user builds), upload payload KV/R2, then:
curl.exe -X POST "https://pb-license-server.l41nzxgen1c3.workers.dev/api/admin/app-update?platform=ios" ^
  -H "x-admin-key: <PB_ADMIN_KEY>" -H "Content-Type: application/json" ^
  --data-binary "{"versionName":"1.8.7","versionCode":35,"minVersionName":"1.8.6","minVersionCode":34,"force":false,"download_url":"https://...","message":"..."}"
```


---

## 2026-01-02 Update 3 - iOS 1.8.5 Unblocked & Multi-Layer Payload Encryption (pbfo2)

### iOS update gate
- Per operator request (1.8.6 not yet device-tested): live manifest `app_update:ios` switched to `minVersionName=""`, `minVersionCode=0`, `force=false` (KV + D1). `/api/v1/ios/update/manifest` = 200; 1.8.5/33 and 1.8.6/34 both pass activate/heartbeat gate (no block).
- Re-enable blocking later with `POST /api/admin/app-update?platform=ios` setting `minVersionName`/`minVersionCode`/`force`.

### Android fulloption pbfo2 multi-layer payload
- `payload-android-fulloption/scripts/pack-ext.mjs`: builds `dist/bg.pbf` PBFILE2 = gzip -> HMAC-SHA256 XOR mask -> AES-256-GCM inner (secret+salt, AAD `pbf2:inner:android-fulloption`) + header (magic, plain length, plain SHA-256, salt, IV).
- Worker `/api/v1/payload` android-fulloption: when request has `payload_enc:"pbfo2"`, loads KV `payload:android-fulloption:pbfo2` (R2 `payloads/android-fulloption/latest.pbf` fallback), then encrypts container with **two** AES-256-GCM per-session layers (outer1/outer2 derived from `token_sig_b64|hwid|KEY` and nonce); returns `enc:"pbfo2"`, `nonce`, `iv1_b64`, `iv2_b64`, `ct_b64`, plus plain `sha256`/`bytes`. Legacy clients (no `payload_enc`) still get `pbfo1` from old KV key.
- `PBStealthLite/.../PayloadVault.java`: sends `payload_enc=pbfo2`, decrypts outer2 -> outer1 -> PBFILE2 inner -> XOR -> gzip, verifies header/response SHA-256; keeps pbfo1 fallback. Java decryption verified against Node/worker-format envelopes for both pbfo2 and pbfo1 (158,257 B payload hash match).
- Live artifacts:
  - `dist/bg.pbf`: 42,450 B, SHA-256 `ea724fcd5e62ce68ca4f39af7944581a7c3db4e50f73640a348a95b360ff58a9`
  - KV `payload:android-fulloption:pbfo2` + R2 `payloads/android-fulloption/latest.pbf` read-back verified
  - Worker deployed Version ID `6340b1e9-cfe2-425a-ac82-e5dd1d260b3c`
- PBStealthLite version bumped to `1.1.6` (versionCode `9`); APK rebuild needed for new pbfo2 client.

---

## 2026-01-02 Update 4 - iOS 1.8.7: FIRE/fire-button aim link, FPS unlock + boost, FOV toggle, 3-finger menu, portrait

### Changes
- `PBStealthIOS/Sources/FpsUnlocker.swift`: resolve `_features` both as instance and as class method (`+[WKPreferences _features]`, class_getClassMethod IMP), log feature table/match; disables `PreferPageRenderingUpdatesNear60FPSEnabled` again (previous instance-only lookup always missed -> unlockFps was a no-op).
- `PBStealthIOS/scripts/gecko-prelude.js`: `boostFps` timer-driven `requestAnimationFrame`/`cancelAnimationFrame` override (bound functions keep native `toString()`), `fps_config` handles `unlock` + `boost`, initial `window.__pbBoostFps`.
- `PBStealthIOS/Sources/PanelView.swift`: `showFov` moved from DISPLAY to AIMBOT; new DISPLAY `boostFps` toggle (default off).
- `PBStealthIOS/Sources/GameViewController.swift`: aim active includes `floatSwapHeld`/`floatScopeHeld`; FAB FIRE/Q-SCOPE down/up/cancel send `aim_config`; 3-finger tap recognizer toggles panel; orientation masks `.allButUpsideDown`, game boots in current orientation, `viewDidLayoutSubviews`/`layoutForOrientation` re-clamps panel + floating buttons; added IosInput WIP stored props (`pointerLockWanted`, `iosBridgeMode`, `iosBridgeReady`) and made `webView` internal so untracked `Sources/IosInput.swift` compiles if present.
- `PBStealthIOS/Sources/AppDelegate.swift`: supported orientations `.allButUpsideDown`.
- `serverlicens+discoard/payload-macro/src-readable/background.js`: `ctrlTick` reports `gameFire` changes via `report("ctrl", {gameFire})` (and resets on loop restart / disabled), so in-game fire button + FIRE holds drive iOS aimbot.
- Version bumped `1.8.6 (34)` -> `1.8.7 (35)` via `bump-version.mjs`.

### Artifacts
- `PBStealthIOS/build/ios-payload.dat`: 118,214 B, SHA-256 `7f89655afe89e5929fc50ef06d654a27a11749cabc8d1279c5759df657557aa0`; uploaded KV `payload:ios:latest` + R2 `payloads/ios/latest.dat` (R2 read-back hash verified).
- Live update manifest left unblocked (`minVersionName=""`, `minVersionCode=0`, `force=false`); IPA rebuild on macOS/Xcode pending (user builds).

### 2027-01-02 fix v1.8.8 (36) - iOS key-entry crash
- User device crash report `PBStealthIOS-2027-01-02-121436.ips`: `EXC_BAD_ACCESS` (KERN_INVALID_ADDRESS 0x320) in `swift_unknownObjectRetain` <- `FpsUnlocker.featureList(_:)` <- `applyWebKitPreference` <- `GameViewController.buildGame()`.
- Cause: `_features` class-method IMP declared returning `Unmanaged<AnyObject>?`; Swift optional-of-Unmanaged return ABI is not a single pointer on arm64, so the returned NSArray pointer was garbage. Changed `GetFeaturesIMP` to return non-optional `Unmanaged<AnyObject>` and pass `type(of: prefs)` class. v1.8.7 launcher tests on 27.2.1 confirmed `_features` exists (iOS 16.4+).
- Version bumped `1.8.7 (35)` -> `1.8.8 (36)`; payload rebuilt `1.8.8.36`, 118,223 B, SHA-256 `90695426c1a058156d0c5753270d6a928b838b69f77d7e3463db2c0536526ddd`, uploaded KV `payload:ios:latest` + R2 `payloads/ios/latest.dat`. User must rebuild IPA.

---

## 2027-01-02 Update 5 - PC auto-update published (v0.8.91)

- Built legacy single-file customer exe `PBStealth/dist/YORUR5R5-Pc-v0.8.91.exe` (65,953,538 B, SHA-256 `9b5bf0fb6bb3e0565f03b304205dbd9947aa86284d0329a7b4db4427efc51403`) via `scripts/release.ps1` (Obfuscar + PBVAULT payload + self-contained PBStealthHost).
- Signed `update.json` with the existing ECDSA P-256 update key (via Fly watcher machine env) and verified locally against embedded `UpdateService.PublicKeyB64` (`sig_ok=true`). Uploaded GitHub release `rlrclt/pb-native-releases@v0.8.91` assets `update.json` + exe and marked Latest.
- Live verification: `/api/v1/pc-update/manifest` returns version `0.8.91`, file `YORUR5R5-Pc-v0.8.91.exe`, sha `9b5bf0fb...`, worker proxy `url` + signed `github_url`; `/api/v1/pc-update/file/0.8.91/YORUR5R5-Pc-v0.8.91.exe` GET 200 Content-Length 65,953,538; downloaded file SHA matches. Existing 0.8.31 installs auto-update to 0.8.91 at startup; `/ps` + `/ps/mobile` already serve 0.8.91 payloads.

---

## 2027-01-02 Update 6 - PBStealthLite v1.1.6 release (optional update, old version not blocked)

- Android fulloption payload (`payload-android-fulloption`): fixed `findPb` x3 to prefer `__pbMatchFrame.win()` before `w.__pb`; guard fallback pin `slotCore-BVw779Ig.js` / `dfc4d6ed...`; rebuilt `dist/bg.js` 158,242 B SHA-256 `2ab589132c36d348588163fa2ec420324897f15b4d17dfb01af5b5409c80a77c` + `dist/bg.pbf` 42,471 B SHA-256 `c67220daa76cc349355d49c6788b043d31a612cafc03e172476fabc2fa3d894a`; uploaded KV/R2 pbfo2 + legacy latest.
- PBStealthLite `AndroidManifest.xml` label `PBMB THAILAND v1.1.6`; `GuardPolicyClient` fallback updated to live guard; built signed APKs via Gradle 9.4.1 + JDK 21:
  - `dist/PBMB-THAILAND-v1.1.6-android.apk` 173,132,860 B SHA-256 `1cf2fced1d7116735a67c082c31879684908b921ec422a85afcae1ed9d77bcc9`
  - `dist/PBMB-THAILAND-v1.1.6-emu.apk` 255,727,171 B SHA-256 `214282eeb235c100fdccb3bb2e528d80117fab00ab6e66a6b7f80b187745e7d3`
- R2 `downloads/PBMB-THAILAND-v1.1.6-android.apk`, `...-emu.apk`, legacy `...v1.1.3-android.apk` overwritten with 1.1.6 android (multipart upload via temporary Worker; wrangler large single PUT timed out 524). GitHub latest release `v0.8.91` also carries `PBMB-THAILAND-v1.1.6-emu.apk`; worker OTA file route GET 200 Content-Length 255,727,171.
- OTA manifest `app_update:android-fulloption` written via dual DB (Supabase + D1): `versionCode=9`, `versionName=1.1.6`, `minVersionCode=0`, `minVersionName=""`, `force=false`, file emu APK, sha above; live `/api/v1/android-fulloption/update/manifest` returns ok. Old 1.1.5 remains playable (not blocked); update is offered via normal `hasPendingUpdate`.
- Worker deployed final version `34bb1181-d6ba-45e4-911d-b1181078c6fc` (temp route removed; local worker.js restored unchanged).

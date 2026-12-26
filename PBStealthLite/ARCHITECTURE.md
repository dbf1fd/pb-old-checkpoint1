# PBStealthLite — Architecture

อัปเดต: 2026-12-27
สถานะ: GeckoView emulator build ใช้งานได้ถึงขั้น login/guard/mobile bypass; ESP/AIM ยังไม่ทดสอบในแมตช์จริง

## 1. ภาพรวม

`PBStealthLite` เป็น Android APK ที่ host เกม `https://shootingpoint.xyz/` ด้วย **GeckoView 162**
(ไม่ใช่ Android System WebView) และเติมความสามารถผ่าน **GeckoView WebExtension** โดยไม่แก้ไฟล์เกมบนเซิร์ฟเวอร์

```
Android APK (Java)
 ├─ MainActivity                 GeckoRuntime / GeckoSession, extension install, lifecycle
 ├─ Bridge.java                  WebExtension native messaging port ("pbgecko")
 ├─ EspOverlayView.java          native Canvas overlay (ESP boxes/bones/HP/name)
 ├─ HUD                          TextView buttons: Shield / ESP / AIM
 ├─ StorageController            wipe shootingpoint.xyz before load
 └─ GeckoView 162                libxul.so (ARM + x86_64 in emu build)

assets/pbgecko_ext/
 ├─ manifest.json                MV2 extension permissions
 ├─ content.js                   document_start handshake only (no DOM/global)
 └─ background.js                guard patch, mobile bypass, wire layer, probe/aim

assets/mobile-bypass.js          source copy of mobile spoof injected into pb-base
```

## 2. Data flow

```
GeckoView page (shootingpoint.xyz)
   │  content script handshake (pb-gecko-page-ready)
   ▼
background.js (WebExtension)
   ├─ webRequest.filterResponseData (script only)
   │    ├─ slotCore-*/pb-guard-* → guard patch (4 top-level edits)
   │    └─ pb-base-*             → prepend mobile-bypass.js
   ├─ browser.scripting.executeScript MAIN world
   │    ├─ acStep()              wrap chat conn.send (9007/9003/9096/9030)
   │    ├─ probeMain()           read pb state → ESP frame JSON
   │    └─ aimStep()             call game addLook() when AIM enabled
   └─ browser.runtime.connectNative("pbgecko")
          │  JSON messages: frame / status / ac_state
          ▼
Bridge.java (MessageDelegate / PortDelegate)
          ▼
MainActivity ──► EspOverlayView (draw frame)
             └─► HUD (Shield / ESP / AIM)
             └─► send poll_config / aim_config back via Bridge
```

## 3. Components

### 3.1 MainActivity.java
- สร้าง `GeckoRuntime` (remote debugging off, console off, about:config off) และ `GeckoSession` (mobile UA, mobile viewport, minimal UI)
- ติดตั้ง extension: `WebExtensionController.installBuiltIn("resource://android/assets/pbgecko_ext/")`
- `we.setMessageDelegate(bridge, "pbgecko")`
- ก่อน `loadUri(START_URL)` เรียก `StorageController.clearDataFromBaseDomain("shootingpoint.xyz", COOKIES|DOM_STORAGES|AUTH_SESSIONS)` (await, 3.5 s fallback)
- คุยกับ `Bridge`:
  - รับ `frame` → `EspOverlayView.setFrame()`
  - รับ `status` → อัปเดตปุ่ม Shield (`Shield: ACTIVE` เมื่อ `guard_patched`)
  - รับ `ac_state` → log
  - ส่ง `poll_config` (`esp`, `bones`, `maxDist`) และ `aim_config` (`active`, `smooth=35`, `fovDeg=8`, `bone=auto`, `visibleOnly=true`)

### 3.2 Bridge.java
- implement `WebExtension.MessageDelegate` + `PortDelegate`
- native app name: `pbgecko` (ต้องตรงกับ `NATIVE_APP` ใน `background.js`)
- buffer message ไว้สูงสุด 32 รายการก่อน port เปิด

### 3.3 EspOverlayView.java
- native `View` วาดทับ GeckoView (ไม่สร้าง DOM canvas → ไม่โดน `extra-canvas`)
- parse frame JSON: `players[{fx,fy,hx,hy,hp,mx,n,t,d,bn}]`
- วาด box, HP bar, name+distance, skeleton (ถ้ามี `bn`)

### 3.4 background.js (WebExtension)
- **Guard patch**: intercept เฉพาะ script response ของ `slotCore-*` / `pb-guard-*` ผ่าน `webRequest.filterResponseData`
  - 4 top-level digest-neutral edits: allowlist `__pb.*`, host flag `g0 = !0`, strip `debugger`, disable `try{Jt(window)}catch`
  - ตรวจ SHA-256 กับ signed policy จาก `/api/v1/guard-policy`
  - ไม่แตะฟังก์ชันที่อยู่ใน `pb.attest`
- **Mobile bypass**: intercept `pb-base-*.js` script response แล้ว prepend `MOBILE_BYPASS_SRC` ก่อนโค้ดเดิม
  - ทำก่อนโมดูลเกมทั้งหมด
  - มีเฉพาะ build นี้ (emulator/mobile test)
- **Wire layer (`acStep`)**: รันใน MAIN world ครอบ `conn.send` บน connection instance (non-enumerable)
  - `9007`: เก็บ `guard-beat`; drop report อื่นใน shield mode
  - `9003`: normalize `ac` field
  - `9096`: ไม่ spoof fingerprint (GeckoView ส่งค่าจริง)
  - `9030`: ปล่อยตามที่ detect
  - บังคับ `acShieldMode = "shield"` ใน `applyAcPolicy`
- **Feature loops**:
  - ESP: `probeMain()` ทุก ~11–16 ms ผ่าน `scripting.executeScript` MAIN world → ส่ง `frame`
  - AIM: `aimStep()` ทุก ~30 ms → เรียก `pb.player.addLook()` (ไม่ใช้ synthetic input)
  - ไม่ต่อ `ctrlStep` (TURBO/ASSIST/TRIGGER/NoRecoil/NoSpread)

### 3.5 content.js
- `run_at: document_start` content script ใน isolated world
- ส่ง `pb-gecko-page-ready` / `pb-gecko-page-gone` เท่านั้น; ไม่สร้าง DOM/global/listener ในหน้า

### 3.6 mobile-bypass.js (ฝังใน background.js)
Adapted จาก `PBStealth/Probe.cs` → `MobileSpoofJs`:
- กรอง `challenges.cloudflare.com` / `cdn-cgi/challenge-platform`
- `navigator.userAgent` / `appVersion` (เฉพาะถ้าไม่ใช่ Android UA), `platform="Linux armv8l"`, `maxTouchPoints=5`, `userAgentData.mobile=true`
- `matchMedia`: `pointer:fine`/`any-pointer:fine` = false; `coarse` = true; `hover` = none
- `ontouchstart` ถ้าไม่มี
- ลบ `pb.room.pcInput.v1/v2` (session + local)
- force URL `?touch=1` (เปิด touch controls; **เดิมเป็น `touch=0` ทำให้ปุ่มมือถือไม่ขึ้น**)
- trusted mouse pointer events → `pointerType="touch"`
- trusted keydown → `keyCode=229` (ให้ physical-input detector ไม่จัดเป็น PC)

## 4. Anti-ban invariants

1. `data-guard 9094/9095` ต้องเห็นไฟล์ต้นฉบับ: filter เฉพาะ `types: ["script"]`; page `fetch()` จะได้ bytes จาก server ไม่ถูกแก้
2. ไม่แตะ `Symbol.for("pb.attest")` และไม่แก้ function body ที่ถูก attest (ตรวจด้วย `scripts/check-patch-digest.mjs`)
3. ไม่มี window globals เพิ่มจาก extension (ใช้ instance/property นอก enum); `__pb` ต้องเปิดผ่าน guard patch เท่านั้น
4. ESP วาดด้วย native overlay ไม่ใช่ DOM canvas (`extra-canvas`)
5. AIM เรียก `pb.player.addLook()` ไม่ dispatch synthetic events (`input-synthetic`)
6. Site data wipe ก่อนโหลดทุกครั้ง; package `com.yorur.pbstealthlite` ใหม่ → browser id ใหม่
7. ไม่ spoof `window.chrome` / UA เป็น Chrome บน GeckoView; honest gecko fingerprint
8. `acShieldMode` ถูกบังคับเป็น shield ใน background build นี้

## 5. Build

Requirements: JDK 17+ (ใช้ JDK 21), Android SDK 37.2, Gradle 9.7.1, network for GeckoView AAR

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthLite
# ARM
& 'C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat' assembleRelease
# emulator (ARM + x86_64)
& '...gradle.bat' assembleRelease -PuniversalTest
```

Signing อ่านจาก `local.properties` (gitignored): `keystore.file`, `keystore.password`, `keystore.alias`, `keystore.keyPassword`

Artifacts (local, gitignored):
- Emu: `dist/PBStealthLite-v0.1.0-emu-gecko.apk` — 255,399,512 B
- SHA-256: `B06EAAE130DD825BF1C9F2901BA1B3CB82881F5A168B63FA0346037F58416849`
- เก็บใน `dist/` บนเครื่องเท่านั้น (ไม่อยู่ใน git)

## 6. Verification / logs

```powershell
adb logcat -v time -s PBStealthLite:V PBS_BRIDGE:V
```

Expected (emulator):
```
extension installed pbgecko@local
port connected name=pbgecko
status page_ready
status mobile_bypass_injected
status guard_patched
ac_state {"mode":"observe", ...}   # first tick before policy fetch; subsequent ticks shield
```

HUD ต้องแสดง:
```
Shield: ACTIVE
ESP: ON
AIM: OFF
```

## 7. Known gaps / risks

- ยังไม่ทดสอบ ESP/AIM ใน match จริงบน emulator; touch controls หลังเปลี่ยนเป็น `?touch=1` ยังต้องเทสต์ในเกม
- พึ่งพา GeckoView WebExtension `webRequest.filterResponseData` — ถ้าไม่รองรับจะไม่มี `mobile_bypass_injected`/`guard_patched` (fallback: iOS importmap/blob guard patch หรือ pb-base append)
- `ac_state` tick แรกอาจรายงาน mode `observe` ก่อน fetchGuardPolicy เสร็จ; รอบถัดไปเป็น shield
- ยังไม่มี license gate / payload vault / asset obfuscation ใน PBStealthLite
- ไม่มี TURBO/ASSIST/TRIGGER/NoRecoil/NoSpread — มีเฉพาะ ESP + AIM
- ESP frame parser เป็น basic box/bone/HP; ต้องจูน layout ตามความละเอียดจอ/devicePixelRatio


## 8. Update 2026-12-27 ~03:00 — full PBStealth feature set (minus mobile bypass) + FPS unlock

- **Mobile bypass removed** from page injection (per request: ไม่เอา feature ที่ปรับผ่านมือถือ):
  no more `mobile-bypass.js` / `?touch=1` URL override / navigator/matchMedia spoof /
  pointerType/keyCode event rewrites. `assets/mobile-bypass.js` deleted. Touch controls now follow
  the real Android/GeckoView environment naturally.
- **FPS unlock added**: `pb-base-*.js` script response is prepended with the rAF/cAF unlock
  (ported from `PBStealthIOS/scripts/gecko-prelude.js` `_pbRaf*` block, bound functions keep
  `[native code]` for guard `patchedNatives`). Logcat marker: `fps_unlock_injected`.
  Always on in this build (no toggle yet).
- **HUD / ctrl features**: buttons `Shield`, `ESP`, `AIM`, `TRIG`, `TURBO`, `NR/NS`:
  - `TRIG` → `ctrl_config` `triggerOn:true, trigger:true`
  - `TURBO` → `turboOn:true, turboReload:true, turboSwitch:true` (`reloadPct=80, swapPct=85`)
  - `NR/NS` → `turboOn:true, noRecoil:true, noSpread:true, recoilPct=100, spreadPct:100`
  - AIM config sent as before (`smooth=35, fovDeg=8, bone=auto, visibleOnly=true, predictMs=30, track=100`)
  - `ESP` still drives `poll_config` + `probeMain` frame
- Emu build verified on emulator:
  - logcat: `extension installed pbgecko@local`, `bridge connected`, `status page_ready`,
    `status fps_unlock_injected`, `status guard_patched`, `ac_state mode "shield"` (2nd tick)
  - UI dump: `Shield: ACTIVE`, `ESP: ON`, `AIM: OFF`, `TRIG: OFF`, `TURBO: OFF`, `NR/NS: OFF`
  - artifact: `dist/PBStealthLite-v0.1.0-emu-gecko.apk` — 255,398,351 B
    SHA-256 `5D7476904418BC407C240C3DCF6CFCB4995A5C33D3796AAAC9C3638856AE5AA6`
- Not yet device-tested in-match: ESP drawing, AIM control, TRIG/TURBO/NR/NS behavior, FPS unlock effect.


## 8. Update 2026-12-27 03:10 — full feature port from PBStealthIOS (newer than §3.1/3.4/3.7)

ซอร์สใน working tree ถูกขยายต่อจาก commit `0194a36` (build ผ่าน `assembleRelease -PuniversalTest`):

- `PanelView.java` (40 KB) — 7 แท็บตาม PBStealthIOS: ESP / AIM / TURBO / ASSIST / DISPLAY / BUTTONS / INFO
  (check rows, slider + numeric dialog, chips, dropdown, colour swatches, NORECOIL profiles)
- `FloatingControlView.java` — ปุ่มลอย hold: FIRE / Q-SCOPE / NORECOIL / TRIG, drag/arrange, scroll passthrough
- `BodyMapView.java` — never-lock mannequin 10 จุด (aimExclude)
- `Prefs.java` — typed SharedPreferences
- `EspOverlayView.java` — ขยายจาก box/bones/HP/name เป็น overlay ตาม iOS (visibility alpha, team colours,
  FOV circle, crosshair ฯลฯ)
- `MainActivity.java` — ต่อ Panel/Floating/BodyMap/Prefs; ส่ง `ctrl_config` (turbo/assist/fire/scope/norecoil),
  `fps_config`, `aim_config`, `poll_config`; ส่ง gameFire hold state กลับ
- `background.js` — เพิ่ม `FPS_UNLOCK_SRC` (rAF/timer unlock), `fps_config`, `ctrl_config` full fields,
  `report("ctrl", {gameFire})`; คง guard patch + `MOBILE_BYPASS_SRC` (`touch=1`) + acStep shield;
  ลบไฟล์ต้นฉบับ `assets/mobile-bypass.js` (ฝังใน background.js แล้ว)
- Native messaging / Bridge / SiteData wipe / GeckoView 162 architecture เดิม

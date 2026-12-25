# PBStealthGecko-marcro — Porting / Handoff Guide

Marcros is the ASSIST-only Android GeckoView client for `https://shootingpoint.xyz/`.
Current version: **0.3.36** (`0.3.36-emu` universal, versionCode 98 / 99). App package `com.yorur.pbstealthgecko`.
Removed from this variant: ESP, AIM, TURBO, BodyMap, enemy/team colours, corner status bar, aim FOV/lock UI (plus their native overlay drawing).

## 1. File map

| File | Role |
| --- | --- |
| `app/src/main/java/com/yorur/pbstealthgecko/MainActivity.java` | GeckoView host, key/guard gates, menu tabs (ASSIST/DISPLAY/BUTTONS/INFO), floating buttons (FIRE/Q-SCOPE/NORECOIL/TRIG), numeric input dialog, NORECOIL profile UI, push `ctrl_config` |
| `EspSettings.java` | SharedPreferences (`pbgecko_esp_settings`): crosshair, panel, button size/opacity/pos, ASSIST toggles, `allowScrollWhileAssist`, FIRE gun/delay, NORECOIL timings + saved profiles |
| `EspOverlayView.java` | Native overlay outside DOM — draws crosshair only |
| `FloatingControlView.java` | Circular hold button (aimStyle) / gear button; `setScrollPassthrough(true)` forwards a drag that starts on the button to the GeckoView below (page scroll) |
| `AssetVault.java` | Fetches encrypted payload from license server (`/api/v1/payload`, platform `android_macro`), verifies SHA header, AES-256-GCM decrypt in RAM |
| `GuardPolicy.java`, `GuardPolicyClient.java` | Signed guard policy (ECDSA P-256), local cache, fail-closed guard gate; default pin `pb-guard-hF8O43YM.js` / `aeddb0effbc994ee4cf5ee9c9acff8089fb5b2a4286887b4cadf68194eae73e2` |
| `LicenseClient.java`, `Ed25519.java` | activate / heartbeat / guard-report |
| `app/src/main/assets/pbgecko_ext/background.js` | Tiny loader connecting native port `pbgecko`, requests `pb_boot`, evals decrypted payload code |
| `app/src/main/assets/pbgecko_ext/content.js` | Obfuscated page-ready trigger (isolated world, no DOM/global) |
| `app/src/main/assets/pbgecko_ext/manifest.json` | WebExtension `pbgecko@local` permissions (`nativeMessaging`, `webRequest`, `webRequestBlocking`, `scripting`), CSP `unsafe-eval` |
| `docs/` | Canvas/HTML flow diagrams and sequence editor |

Payload source (`background.js` guard patch + `ctrlStep`/NORECOIL/etc.) is **not in this repo**:
- `C:\Users\YoruDekD\Documents\discoard\payload-macro\src-readable\background.js` (plus `content.js`, `manifest.json`)
- built with `discoard\payload-macro\scripts\pack-ext.mjs` → `dist\bg.dat`
- uploaded to KV `payload:android_macro:latest` on Cloudflare Worker `pb-license-server` (platform list includes `android_macro`)

## 2. Active assist features

- **FIRE (hold)** — PBStealth-style phases: `button(0)` fire 20 ms → release → `touch.sequenceKeys(-104, ["Digit3","Digit1/2"])` → wait `fireGunDelayMs` (after key seq ~40 ms) → repeat. Does not wait weapon `switchTimer`/ammo state. Tap (<260 ms release) = one round then stop.
- **Q-SCOPE (hold)** — forces AIM `button(2)` (pressZoom) plus runs FIRE macro; waits `switchTimer<=0` and delay before issuing a new AIM rising edge on each round (game aim is edge-toggled). Releases with `scopeOff` pulse (button(2) toggle off). Tap = Aim + one round then stop.
- **NORECOIL (hold)** — page-timer cycle on `button(0)` only: press `nrMs1` (1) → release gap `nrMs2` (5) → press `nrMs3` (90) → release → repeat. Tap = one shot (release when ammo drops, `nrOnceDone`). Release stops.
- **TRIG (hold)** — read-only occlusion/bone scan around crosshair using `pb.camera` matrices, `pb.actors()/remotes/bots`, `Bip01_*` bones, `world.castRay`; fires `button(0)` while target valid. Disabled while FIRE macro (`fireSwap`) active.
- **เลื่อนหน้าจอได้ขณะใช้ปุ่มช่วย / Allow scrolling while assist button is active** (ASSIST tab, `allowScrollWhileAssist`, default **ON**) — when ON, a drag that starts on FIRE/Q-SCOPE/NORECOIL/TRIG past touch slop cancels the hold and the gesture is forwarded to GeckoView so the page scrolls; when OFF the button swallows the gesture (previous behavior). Stored as `allowScrollWhileAssist` in `pbgecko_esp_settings`.
  - Forwarding is handed to `MainActivity.dispatchTouchEvent` as soon as the stream starts (`forwardSource`): every subsequent MOVE/UP/CANCEL anywhere on screen is forwarded to GeckoView (window → GeckoView coordinates) until finger up, and `FloatingControlView.cancelForwarding()` resets the button. This fixes scrolling stopping when the finger leaves the button bounds.
  - Multi-touch safety: a second finger (`ACTION_POINTER_DOWN` / `pointerCount > 1`) or a new `ACTION_DOWN` while a forwarded stream is open closes the page stream with `ACTION_CANCEL` (`cancelForwardedStream()`), resets the button and assist hold flags (`resetAssistHoldState()`, no tap/one-shot). `onPause` calls the same path so GeckoView is never left with a stuck touch.
  - Per-button toggles in the BUTTONS tab (`fireAllowScroll`, `scopeAllowScroll`, `noRecoilAllowScroll`, `trigAllowScroll`, default ON each, label "ลากจากปุ่มนี้เพื่อเลื่อนหน้าจอ"). Effective passthrough = `allowScrollWhileAssist && perButton`.
- **DISPLAY** — crosshair toggle only.
- **BUTTONS** — per-button size/opacity, drag arrange mode; positions saved in `pbgecko_positions`.
- **INFO** — panel appearance, key status/expiry, reset defaults.

## 3. Native ↔ payload contract (`ctrl_config`)

Sent from `MainActivity.pushCtrlConfig` over `bgPort`:
`enabled` (`resumed && guardPassed`), `fireOn`, `fireOnce`, `fireSwap` (`autoFireEnabled`), `fireGun` (`primary|secondary`), `fireGunDelayMs`,
`scopeOn`, `scopeOnce`, `scopeOff`, `triggerOn`, `trigger`, `noRecoilOn`, `noRecoilOnce`, `nrMs1`, `nrMs2`, `nrMs3`,
legacy forced-off: `turboOn`, `aimFireOn`, `turbo*`, `noRecoil`, `noSpread`, `block=""`.

Payload → native (`ctrl`): `{ok, onceDone, nrOnceDone, ...}`. Native clears one-shot flags and re-pushes config. Fallback ensures one-shot clears after 3.5 s.

## 4. Build / sign / payload update

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko-marcro
& "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat" assembleRelease -PuniversalTest
# ARM only:
& "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat" assembleRelease
# sign app\build\outputs\apk\release\app-release-unsigned.apk with keystore.properties -> dist\PBStealthGecko-marcro-v<ver>(-emu).apk
# apksigner verify
```

Payload update:
```powershell
cd C:\Users\YoruDekD\Documents\discoard\payload-macro
node scripts\pack-ext.mjs
cd ..\license-server\live-download
npx wrangler deploy   # only when worker.js changed
npx wrangler kv key put "payload:android_macro:latest" --path ..\..\payload-macro\dist\bg.dat --binding EMERGENCY_KV --remote
```
After KV upload, force-stop/reopen the Android app so `AssetVault` re-fetches payload.

## 5. Guard policy / update playbook

1. Inspect new live `pb-guard-*.js` and its SHA-256; do not guess.
2. Update signed guard policy on server (`/api/v1/guard-policy`) and if needed `GuardPolicyClient.DEFAULT_FILE`/`DEFAULT_SHA` plus payload `GUARD_FILE`/`GUARD_SHA256`.
3. Rebuild payload (`pack-ext.mjs`) + upload KV, `wrangler deploy` if worker changed.
4. Test guard gate: fail-closed blocks play; `guard_patched` required before `ctrl_config.enabled=true`.

## 6. Testing / known limits

- Build verified: `assembleRelease` (v0.3.36, versionCode 98) + `assembleRelease -PuniversalTest` (v0.3.36-emu, versionCode 99) + `apksigner verify` v2+v3 + `zipalign -c -P 16` ผ่านทั้งสองตัว; `adb install -r` on BlueStacks x86_64 เคยทดสอบกับ v0.3.24-emu (launch may fail if adb offline; reopen manually) — v0.3.25/v0.3.26/v0.3.36 ยังไม่ได้ติดตั้งทดสอบบนมือถือ/emu จริง
- `NORECOIL` and FIRE phase timings use page timers (MAIN world); effective granularity limited by game frame cadence (~16.7 ms), especially 1 ms / 5 ms values.
- Payload retains legacy dead AIM/TURBO code paths but they are unreachable/forced off.
- `AssetVault` payload decryption key derivation lives in APK; app-level protection does not resist a user with a valid license key and runtime access.

## 12. v0.3.36 (2026-12-24) — in-game `<select>` (ChoicePrompt) + FPS unlock

- `installPromptDelegate(GeckoSession)` on main + Discord auth overlay sessions; `showChoicePrompt(ChoicePrompt)` native AlertDialog (single/multi, nested `items`, skip `disabled`), `confirm(Choice)` / `confirm(String[] ids)` / `dismiss()`; log `PBS_SELECT`.
- `applyMaxRefreshRate()` / `refreshFrameRateForState()` / `clearMaxRefreshRate()` ported from PBStealthGecko v0.3.39: highest-refresh mode at current resolution first, window `preferredDisplayModeId`/`preferredRefreshRate` + `Surface.setFrameRate(FIXED_SOURCE, CHANGE_FRAME_RATE_ALWAYS)` + `View.setRequestedFrameRate` (API 35+), re-apply on surface change / `onWindowFocusChanged` / `onResume` / settings apply, clear on pause/finish/close/off; log `PBS_FPS`. `EspSettings.unlockHighRefresh = true` (save/load/reset), toggle in TAB INFO → PERFORMANCE.
- Build: v0.3.36, versionCode 98 (ARM) / 99 (emu), `dist/PBStealthGecko-marcro-v0.3.36.apk` 169,293,812 B SHA-256 `541adb704b610fa3179a224f2f7c1e59ae547c8c83dc82d82e7ab234258c4e79`, `dist/PBStealthGecko-marcro-v0.3.36-emu.apk` 251,890,727 B SHA-256 `1a185187d651043614adff99a2c38b7cd67aaba8c05f8a43e2c37b26b9414673`; `compileReleaseJavaWithJavac` + `assembleRelease` ARM/universal ผ่าน; apksigner v2+v3, zipalign `-P 16` ผ่าน; not device-tested.

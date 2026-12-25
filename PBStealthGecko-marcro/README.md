# PBStealthGecko-marcro (ASSIST-only mobile build)

Android GeckoView host for `https://shootingpoint.xyz/` with convenience/assist floating buttons only.
No ESP / AIM / TURBO tabs or overlay features are shipped in this variant.

Current build: **v0.3.36** (`com.yorur.pbstealthgecko`, minSdk 26, targetSdk 35, compileSdk 37.2, Java 17, AGP 9.2.0, Gradle 9.7.1)
Brand / label: `YORUR5R5 PBMTH-v0.3.36 (MOBILE)`

> สถานะ handoff ล่าสุด (2026-12-24 ดึก): **v0.3.36** — แก้ dropdown ในเกม (`<select>`) ไม่เปิด: เพิ่ม `GeckoSession.PromptDelegate.onChoicePrompt` → AlertDialog เลือกค่า (single/multi, optgroup, disabled skip) + log `PBS_SELECT`; ปลดล็อค FPS: พอร์ต `applyMaxRefreshRate()` จาก PBStealthGecko (เลือกโหมดรีเฟรชสูงสุดความละเอียดเดียวกันก่อน, `Surface.setFrameRate`, `setRequestedFrameRate`, re-apply ตอน surface/focus/resume, clear ตอน pause/ออกเกม) + toggle `unlockHighRefresh` (default ON) ใน TAB INFO + log `PBS_FPS`; `dist/PBStealthGecko-marcro-v0.3.36.apk` (169,293,812 B, versionCode 98, SHA-256 `541adb704b610fa3179a224f2f7c1e59ae547c8c83dc82d82e7ab234258c4e79`), `dist/PBStealthGecko-marcro-v0.3.36-emu.apk` (251,890,727 B, versionCode 99, SHA-256 `1a185187d651043614adff99a2c38b7cd67aaba8c05f8a43e2c37b26b9414673`); ยังไม่ได้ทดสอบบนมือถือจริง
>
> สถานะ handoff ล่าสุด (2026-12-24): scroll forwarding แบบต่อเนื่องจนยกนิ้ว (Activity `dispatchTouchEvent` เป็นเจ้าของ stream), per-button toggle (`fireAllowScroll`/`scopeAllowScroll`/`noRecoilAllowScroll`/`trigAllowScroll`), multi-touch cancel safety, ส่ง `ACTION_CANCEL` ให้ GeckoView ตอน pause/multi-touch — rebuild ARM (`PBStealthGecko-marcro-v0.3.26.apk`, SHA-256 `93f73edb11944f666bbd4900b66fcef95073a53af96af705e69b69877c3e8034`) และ emu (`PBStealthGecko-marcro-v0.3.26-emu.apk`, SHA-256 `ba9b002aa992faecd3a90e5280417c027d094ff4103f1ad70afd89370769c664`) — ยังไม่ได้ทดสอบบนมือถือจริง
>
> handoff ก่อนหน้า: v0.3.25 (allowScrollWhileAssist) ARM `cd9e1966f831f568e2435e328313d378612818f94144e5e3e9923a5a7941d383` / emu `e4cfc9d263be241bc1671fe98c59867024bfad8dbf72def83683ab9bd844ca34`; v0.3.24 (Discord OAuth) ARM `8B70BACF626B23EFC8AF05B6D0FB4871297170119A91847E9B34F88B204083AA` — ดู `../docs/HANDOFF_2026-12-24.md`

## Features

- **ASSIST tab**
  - **FIRE** (hold): PBStealth-style fast quick-knife macro — fire `button(0)` 20 ms -> `Digit3` (knife) -> `Digit1/2` (gun) -> wait `fireGunDelayMs` -> repeat. Single tap = one round then stop.
  - **Q-SCOPE** (hold): presses game AIM `button(2)` (aim/ADS/sniper scope), then runs the same FIRE macro. Single tap = Aim + one round then stop. Re-issues AIM edge only after weapon switch + delay (game aim is edge-triggered by `pressZoom`).
  - **NORECOIL** (hold): cycles game fire `button(0)` only, per Lua-style macro: press `ms1` (default 1 ms) -> release -> wait `ms2` (5 ms) -> press `ms3` (90 ms) -> release -> repeat. Single tap = one shot (release when ammo drops). Release stops immediately.
    - Delays are configurable via sliders and **direct numeric input** (tap the number box -> numeric dialog).
    - **NORECOIL profiles**: select saved profiles from dropdown; edits auto-save to active profile; add (named), rename, delete; stored as JSON in SharedPreferences. Reset defaults restores single `ค่าเริ่มต้น` profile.
  - **TRIG** (hold): read-only crosshair/bone check + raycast occlusion; fires game `button(0)` only when an enemy is under the crosshair with clear line. Does not run while Q-SCOPE macro is active; tap/hold via same hold listener.
  - **เลื่อนหน้าจอได้ขณะใช้ปุ่มช่วย** (`allowScrollWhileAssist`, default ON): drag that starts on FIRE/Q-SCOPE/NORECOIL/TRIG forwards to the game page and scrolls it (hold is cancelled). Once forwarding starts the Activity `dispatchTouchEvent` owns the rest of the gesture, so scrolling continues while the finger stays down anywhere on screen, even outside the button bounds, until finger up. OFF restores the old behavior where the button swallows the gesture.
  - **Per-button hold+drag scroll** (BUTTONS tab, per button): `fireAllowScroll`, `scopeAllowScroll`, `noRecoilAllowScroll`, `trigAllowScroll` (default ON each, labels "ลากจากปุ่มนี้เพื่อเลื่อนหน้าจอ"). Effective value = `allowScrollWhileAssist && <button>AllowScroll`, so the ASSIST master switch still disables all of them.
  - Per-button toggles, gun selection (primary/secondary), fire re-delay (-2000..2000 ms)
- **DISPLAY tab**: crosshair toggle only (native `EspOverlayView`, no game input)
- **BUTTONS tab**: per-button size 44-96 dp, opacity 30-100%, arrange/drag editor and saved positions for FIRE / Q-SCOPE / NORECOIL / TRIG
- **INFO tab**: menu panel icon/colour/size/opacity, key status/expiry, reset defaults
- Key gate (`LicenseClient` activate/heartbeat/guard-report), guard gate (`GuardPolicy`/`GuardPolicyClient`, signed policy + fail-closed block), UNBAN BROWSER (clear Gecko cache/cookies), TH/EN language, crash report
- Numeric entry dialog for every slider value (tap the number box on any slider card)

## Architecture (zero-payload)

```
APK (PBStealthGecko-marcro)
  MainActivity.java / EspSettings.java / FloatingControlView.java / EspOverlayView.java
  AssetVault.java  (fetches encrypted payload from license server; platform = android_macro)
  assets/pbgecko_ext/background.js  (small native-port loader: pb_boot)
  assets/pbgecko_ext/content.js     (obfuscated page-ready script)
  assets/pbgecko_ext/manifest.json
        |
        | POST /api/v1/payload { platform:"android_macro", key, hwid, game }
        v
Cloudflare Worker + KV  payload:android_macro:latest = dist/bg.dat
        |
        v
WebExtension MAIN-world payload (background.js source in discoard/payload-macro)
  guard intercept/patch (pb-guard-*.js) + ctrl_config/ctrlStep
  FIRE / Q-SCOPE / NORECOIL / TRIG + guard policy handling
```

- Payload source lives separately in `C:\Users\YoruDekD\Documents\discoard\payload-macro\src-readable\background.js` (not in this repo; APK does not bundle `bg.dat`).
- Android requests platform `android_macro` (pro app `PBStealthGecko` keeps platform `android`).
- `guard` default pin currently `pb-guard-hF8O43YM.js` / `aeddb0effbc994ee4cf5ee9c9acff8089fb5b2a4286887b4cadf68194eae73e2` in `GuardPolicyClient.java` and payload. Live guard changes require updating signed policy and both pins.

## Contract summary (native -> payload `ctrl_config`)

`enabled`, `fireOn`, `fireOnce`, `fireSwap`, `fireGun` (`primary|secondary`), `fireGunDelayMs`,
`scopeOn`, `scopeOnce`, `scopeOff`, `triggerOn`, `trigger`,
`noRecoilOn`, `noRecoilOnce`, `nrMs1`, `nrMs2`, `nrMs3`,
plus explicitly disabled legacy fields `turboOn/aimFireOn/turbo*/noRecoil/noSpread=false`, `block=""`.

- `fireOn` / `scopeOn` active only when `resumed && guardPassed` and the corresponding setting is enabled.
- One-shot (`fireOnce`/`scopeOnce`) is triggered when a button is released in <260 ms; payload reports `onceDone` back via `ctrl` and native clears the flag (3.5 s fallback timeout).
- `scopeOff` pulses `button(2)` via payload so the game toggles zoom/scope off on Q-SCOPE release/completion.
- `NORECOIL` uses a page-timer driver in the MAIN world (`ms1 -> ms2 -> ms3` cycle); single tap holds fire until ammo drops (`nrOnceDone` report clears native one-shot).

## Build / sign

Requires JDK 21, Android SDK Platform 37.2, AGP 9.2.0, Gradle 9.7.1.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko-marcro
# EMU universal (arm64-v8a + armeabi-v7a + x86_64) — currently built
& "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat" assembleRelease -PuniversalTest
# ARM only
& "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat" assembleRelease
```

Sign the unsigned `app\build\outputs\apk\release\app-release-unsigned.apk` with the release keystore from `keystore.properties` (never commit `keystore.properties`, `local.properties`, `release.keystore`, `dist/`):
`apksigner sign --ks <ks> --ks-pass ... --key-pass ... --ks-key-alias ... --out dist\PBStealthGecko-marcro-v0.3.36-emu.apk <unsigned>`
then `apksigner verify`.

### Payload build/upload (separate repo)

```powershell
cd C:\Users\YoruDekD\Documents\discoard\payload-macro
node scripts\pack-ext.mjs
cd ..\license-server\live-download
npx wrangler deploy
npx wrangler kv key put "payload:android_macro:latest" --path ..\..\payload-macro\dist\bg.dat --binding EMERGENCY_KV --remote
```

## Current artifacts (local `dist/`, git-ignored)

- `PBStealthGecko-marcro-v0.3.36.apk` — 169,293,812 bytes, SHA-256 `541adb704b610fa3179a224f2f7c1e59ae547c8c83dc82d82e7ab234258c4e79`, versionCode 98, versionName `0.3.36` (ARM: arm64-v8a + armeabi-v7a; in-game `<select>` dropdown via `PromptDelegate`, FPS unlock high-refresh + `PBS_FPS`, log `PBS_SELECT`; signed + `apksigner verify` ผ่าน)
- `PBStealthGecko-marcro-v0.3.36-emu.apk` — 251,890,727 bytes, SHA-256 `1a185187d651043614adff99a2c38b7cd67aaba8c05f8a43e2c37b26b9414673`, versionCode 99, versionName `0.3.36-emu` (universal: arm64-v8a + armeabi-v7a + x86_64; same v0.3.36 changes; signed + `apksigner verify` ผ่าน)
- `PBStealthGecko-marcro-v0.3.26.apk` — 169,293,812 bytes, SHA-256 `93f73edb11944f666bbd4900b66fcef95073a53af96af705e69b69877c3e8034`, versionCode 79, versionName `0.3.26` (เก่า — ARM: arm64-v8a + armeabi-v7a; continuous scroll forwarding + per-button `*AllowScroll` + multi-touch/pause cancel; signed + `apksigner verify` ผ่าน)
- `PBStealthGecko-marcro-v0.3.26-emu.apk` — 251,886,631 bytes (เก่า — ไม่มี dropdown/FPS unlock), SHA-256 `ba9b002aa992faecd3a90e5280417c027d094ff4103f1ad70afd89370769c664`, versionCode 80, versionName `0.3.26-emu` (universal: arm64-v8a + armeabi-v7a + x86_64; signed + `apksigner verify` ผ่าน)
- `PBStealthGecko-marcro-v0.3.25.apk` / `-v0.3.25-emu.apk` — 169,293,812 / 251,886,631 bytes, SHA-256 `cd9e1966f831f568e2435e328313d378612818f94144e5e3e9923a5a7941d383` / `e4cfc9d263be241bc1671fe98c59867024bfad8dbf72def83683ab9bd844ca34`, versionCode 77 / 78, versionName `0.3.25` / `0.3.25-emu` (เก่า — ไม่มี per-button toggle)
- `PBStealthGecko-marcro-v0.3.24-emu.apk` — 251,886,631 bytes, SHA-256 `A00F62C65A54D76215449D10E4FD769AD683AAC1420E4C4B801D9EDDC20F1B28`, versionCode 77, versionName `0.3.24-emu` (เก่า — ไม่มี `allowScrollWhileAssist`)
- `PBStealthGecko-marcro-v0.3.24.apk` — 169,289,716 bytes, SHA-256 `8B70BACF626B23EFC8AF05B6D0FB4871297170119A91847E9B34F88B204083AA`, versionCode 76, versionName `0.3.24` (เก่า — มี Discord OAuth fix แต่ไม่มี `allowScrollWhileAssist`)
- Payload `dist/bg.dat` latest uploaded to `payload:android_macro:latest` as of the PBStealth-style FIRE timing update.

## Testing notes / known limits

- `assembleRelease` + `apksigner verify` + `adb install -r` tested on BlueStacks x86_64. Full match tests are user-run.
- 1 ms / 5 ms NORECOIL / 20 ms FIRE phases are bound by the game page's frame cadence (~60 fps = 16.7 ms) and WebExtension timer clamps; values are configurable.
- Payload contains legacy dormant code for removed AIM/TURBO paths (unreachable; turboOn/aimFireOn forced false and poll/aim config ignored).
- Guard patch modifies game guard script response in memory, not on-disk game files; fail-closed guard policy gates all assist flags.

## Docs in repo

- `PORTING.md` — architecture, contracts, build/update playbook
- `docs/assist-button-flow.canvas` — Obsidian canvas of button/config/payload flow (read with Obsidian)
- `docs/assist-game-ui.html`, `docs/assist-sequence-editor.html` — UX/UI button map and editable sequence builder (static HTML; open locally; sequence editor exports JSON for layout/flow changes)
- `docs/generate-assist-web.mjs` — regenerates the flow web view from the canvas
- `../docs/HANDOFF_2026-12-24.md` — central handoff: artifacts, hashes, live guard policy, KV payloads, pending tests

## Security / distribution notes

- `AssetVault` contains hardcoded CERT/SALT derivation for AES-256-GCM payload decryption; static APK cracking alone does not expose payload plaintext, but anyone with a valid license key/HWID or runtime control can fetch and decrypt the payload. Do not treat payload source as cryptographically hidden.
- Never commit key store files, local properties, `dist/`, or build caches (ignored by root `.gitignore`).

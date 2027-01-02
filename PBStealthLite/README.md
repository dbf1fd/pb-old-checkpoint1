# PBStealthLite (PBMB THAILAND v1.1.6)

Android GeckoView 162 host for the Shooting Point remote payload (`android-fulloption`).
The APK contains only the WebExtension loader; the actual payload is fetched encrypted
(`pbfo2` multi-layer, `pbfo1` legacy fallback) from the license worker and decrypted in RAM.

## 2026-01-02 Release (v1.1.6, versionCode 9)

- **pbfo2 payload client**: `PayloadVault.java` requests `payload_enc=pbfo2` (outer2 -> outer1 -> PBFILE2 inner -> XOR -> gzip), keeps `pbfo1` fallback; old APKs still get `pbfo1`.
- **Android fulloption payload updated**: `findPb` (3 copies) now prefers `w.__pbMatchFrame.win()` before `w.__pb` (live match iframe realm); default guard pin updated to `slotCore-BVw779Ig.js` / `dfc4d6ed...`. Rebuilt `dist/bg.js` 158,242 B SHA-256 `2ab589132c36d348588163fa2ec420324897f15b4d17dfb01af5b5409c80a77c`; `dist/bg.pbf` 42,471 B SHA-256 `c67220daa76cc349355d49c6788b043d31a612cafc03e172476fabc2fa3d894a`.
- **GuardPolicyClient fallback** updated to `slotCore-BVw779Ig.js` / `dfc4d6edf7a8c212a1adaf2c46dc10efff55ca55fa95b698b72b6ee9d18e971e`; label `PBMB THAILAND v1.1.6`.
- **Builds**: `dist/PBMB-THAILAND-v1.1.6-android.apk` 173,132,860 B SHA-256 `1cf2fced1d7116735a67c082c31879684908b921ec422a85afcae1ed9d77bcc9`; `dist/PBMB-THAILAND-v1.1.6-emu.apk` 255,727,171 B SHA-256 `214282eeb235c100fdccb3bb2e528d80117fab00ab6e66a6b7f80b187745e7d3`.
- **Distribution**: R2 `downloads/PBMB-THAILAND-v1.1.6-android.apk`, `...-emu.apk`, legacy `...v1.1.3-android.apk` overwritten with 1.1.6 android; GitHub latest release `v0.8.91` has OTA asset `PBMB-THAILAND-v1.1.6-emu.apk`.
- **OTA manifest** `app_update:android-fulloption` (D1 + Supabase): `versionCode=9`, `versionName=1.1.6`, `file=PBMB-THAILAND-v1.1.6-emu.apk`, `force=false`, `minVersionCode=0` — update offered but old 1.1.5 still playable (not blocked).

## 2026-12-31 Release (v1.1.5)

- **UA bridge (account/websocket gate)**: Gecko UA stays native for documents/Turnstile; built-in extension `assets/pbgecko_ext/background.js` rewrites `User-Agent` to Chrome for `shootingpoint.xyz` / `*.shootingpoint.xyz` requests (HTTP `/api/*` + `wss://.../tcp`). `manifest.json` adds `<all_urls>`.
- **AIM hold**: `aimHold="hold"` sends `fireGate=true`; payload `aimStep()` checks in-game fire `pb.input.button(0)` and locks only while firing. Floating AIM button is hold-only (tap no longer toggles `aimOn`; hold = aim, release = stop).
- **Payload** `payload:android-fulloption:latest`: `dist/bg.js` 158,257 B SHA-256 `d3015ffc12610c8e89afe9ef3d19b501e23caa39428dd091b05d6ea437a1cdf7` (KV + R2 `payloads/android-fulloption/latest.js`).
- **Builds**: `dist/PBMB-THAILAND-v1.1.5-android.apk` 173,131,548 B SHA-256 `7c11ca6b656c81d518619421af427c33d5a50799ee04c60684209a358b0bac1d`; `dist/PBMB-THAILAND-v1.1.5-emu.apk` 255,725,859 B SHA-256 `ccae6ea1aded850d83ae5230457b82a7702b6521f53a553ffaa2c4583126855b` (versionCode 8).
- **R2**: `pb-launchers/downloads/PBMB-THAILAND-v1.1.5-android.apk`; legacy `PBMB-THAILAND-v1.1.3-android.apk` overwritten with v1.1.5.

## Components

- `app/src/main/java/com/yorur/pbstealthlite/` - GeckoView host, license gate, remote payload vault (`PayloadVault`), guard policy, update manager, native ESP overlay, macros, HUD.
- `app/src/main/assets/pb_ui/license.html` - iOS-style key gate + admin announcement / maintenance / update UI.
- `app/src/main/assets/pbgecko_ext/background.js` - zero-payload loader (`pb_boot` -> `eval`, native port `pbgecko`) + shootingpoint UA header bridge.
- `app/src/main/assets/pbgecko_ext/manifest.json` - MV2 built-in extension permissions (`nativeMessaging`, `webRequest`, `webRequestBlocking`, `scripting`, `browsingData`).
- Remote payload source: `serverlicens+discoard/payload-android-fulloption/` (separate server repo). Source of truth: `src-readable/background.js`; pack with `node scripts/pack-ext.mjs` -> `dist/bg.js`; upload to KV `payload:android-fulloption:latest`.

## Builds (2026-12-27)

| Artifact | Target | ABIs | versionCode | Size (B) | SHA-256 |
|---|---|---|---|---:|---|
| `dist/PBMB-THAILAND-v1.1.3-emu.apk` | BlueStacks / emulator | `arm64-v8a`, `armeabi-v7a`, `x86_64` | 6 | 255,725,071 | `948dacea68b323cf938c3345edc744094086a042d5df2c83bfb8c1217b211bc6` |
| `dist/PBMB-THAILAND-v1.1.3-android.apk` | Real Android phones | `arm64-v8a`, `armeabi-v7a` | 6 | 173,130,760 | `e6b9d56ccd870fcdc21dd193c6e577af6cf799218cdb7cfb84a852f4c07ed17b` |

Both: `com.yorur.pbstealthlite`, versionName `1.1.3`, versionCode `6`, label `PBMB THAILAND v1.1.3`,
minSdk 26, targetSdk 35, compileSdk 37.2, signed v2+v3 with the PB release keystore,
zero-payload loader `assets/pbgecko_ext/background.js` = 1,816 B.
`PBStealthLite-v0.1.0-emu-gecko.apk` is a copy of the emu APK.

Both builds use the same applicationId/signing key/versionCode: they cannot coexist on one device
and either installs over older v1.1.1 builds.

### Build commands

```powershell
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthLite
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
$gradle='C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat'

# Emulator / BlueStacks (x86_64 + ARM) - also the published update APK
& $gradle assembleRelease -PuniversalTest
Copy-Item app\build\outputs\apk\release\app-release.apk dist\PBMB-THAILAND-v1.1.2-emu.apk -Force

# Customer real Android (ARM only)
& $gradle assembleRelease
Copy-Item app\build\outputs\apk\release\app-release.apk dist\PBMB-THAILAND-v1.1.2-android.apk -Force
```

## Floating HUD icon for panel toggle (2026-12-27)

- Added `FloatingIconButton.java` and wired it in `MainActivity.java`: a draggable 50dp PB launcher-icon
  button above the game/panel z-order. Single tap opens the settings panel; tapping again closes it.
  The existing 3-finger double-tap gesture still works; the icon is the fallback for devices where it
  does not register.
- Icon is visible only in game UI (hidden on license gate / guard overlay / blocked states), drag position
  is stored in SharedPreferences `hudIconX`/`hudIconY` (percent, default 3/16, clamps to screen), and it
  highlights blue while the panel is open.
- Rebuilt both APKs (emu/universalTest and android customer); payload/KV unchanged (V3
  `9aca970e...`).

## Floating icon drag fix + AIM macro-button mode (2026-12-27, v1.1.3)

- `FloatingIconButton.java`: drag uses `leftMargin/topMargin` as start and tracks `curLeft/curTop`
  so `onDragEnd` reports the real drop point; `isDragging()` exposed.
- `MainActivity.java`: root layout listener only repositions the icon when the root size actually
  changes, and `positionHudIcon()` skips while dragging — dragging no longer snaps back.
- AIM tab now has three activation chips: `กดค้าง` (`hold` = screen touch), `ตลอด` (`always`),
  and `ปุ่ม AIM` (`macro` = hold the HUD/macro AIM button to aim). `aim_config.active`:
  `always` → active when `aimOn`; `hold` → `aimOn && touchHeld`; `macro` → `aimOn && marcoButtons && macroAimOn && macroAimHeld`.
  In `macro` mode a quick tap on HUD AIM does not toggle `aimOn` (hold = aim only); in the other
  modes tap still toggles `aimOn`. Payload unchanged.
- Rebuilt both APKs (emu/universalTest and android customer), version `1.1.3` / versionCode `6`.

## ESP box sizing fix + AIM HUD button (2026-12-27)

- `EspOverlayView.java`: removed the fixed `top = fy - 90f * sy; height = 90f * sy` fallback
  that inflated every distant target whose feet/head projection span was under 18 px into a
  ~180 px box (with matching tall HP bar). Box height is now the projected feet-head span with a
  scaled floor `max(4, 9*sy)`; width floor is `max(3, 4*sy)`. Close targets are unchanged;
  distant targets now get small proportional boxes.
- HUD `AIM` macro button is linked to the AIM switch (`aimOn`) on the AIM tab:
  quick tap toggles `aimOn`, persists it, updates the overlay FOV ring and pushes
  `aim_config`; the panel switch reflects the same state when the panel is opened.
  Holding the button still aims while pressed in hold mode through `touchHeld`; holding
  >=260 ms does not toggle. The button highlights (full-color fill + white 3dp stroke + 1.08x)
  whenever `aimOn` is on. Panel edits to the AIM switch update the button highlight via
  `applyUiConfig -> updateHud -> applyMacroButtons`.
- Panel MARCO subtitle now mentions AIM and that tapping toggles AIM.
- Rebuilt both APKs (emu/universalTest and android customer); payload/KV unchanged (V3
  `9aca970e...`).

## Separate mouse/keyboard variant (2026-12-27)

- `PBStealthLiteMouse/` is a separate Android project/applicationId (`com.yorur.pbstealthlite.mouse`, label `PBMB THAILAND MOUSE v1.1.3`, versionCode 999 so the shared OTA manifest never updates it over the touch APK).
- Native boot identity adds `mouseMode:true`; the shared payload checks it and sets `?touch=0` (desktop controls like PC-BYPASSMOBILE) instead of `?touch=1`. Touch APKs (no flag) keep the old behavior.
- Mouse variant page runtime exposes the game's own `window.webkit.messageHandlers.pbPointer` bridge so `physicalInput` installs its virtual pointer lock (`__pbIosIn`, `requestPointerLock` overrides). No custom pointer-lock/JS hook is added by our code.
- `content.js` (all frames) relays `__pbptr_out:` / `__pbptr_in:` page messages to a `pb-pointer` runtime port; payload background forwards `pointer` lock/unlock ops and `pointer_cmd` batches to/from native Bridge.
- `PBStealthLiteMouse/MainActivity.java` uses `GeckoView.requestPointerCapture()` + `setOnCapturedPointerListener`, `PointerIcon.TYPE_NULL` to hide the system cursor, Choreographer-batched `m,dx,dy`, `b,index,state`, `w,dir` commands, ESC/focus-loss/pause release, and `l,1`/`l,0` lock acknowledgements.
- Mouse APK assets include the updated `pbgecko_ext/content.js` (4,002 B) and `manifest.json` (`all_frames:true`); the touch APK keeps its original extension assets and is unaffected by the branch.

## Unlock FPS scheduler (hybrid vsync, 2026-12-27)

- Fixed targets (`60/90/120/144/240/360`) only skip vsyncs below native rAF; they never
  free-run a timer faster than native vsync. `maxHz` is the actual display refresh rate
  (`Display.getRefreshRate()`) reported by `MainActivity.displayMaxHz()`.
- `fpsUnlockStep` (in `src-readable/background.js`, payload V3) now:
  - AUTO or target >= display Hz -> native rAF directly (vsync-aligned, real delivered FPS).
  - target < display Hz AND native rAF observed near panel rate -> vsync frame-skip wrapper
    (e.g. 60 on 120Hz = every 2nd vsync exact; 30 on 120Hz = every 4th; 90 on 120Hz mixes
    8.33/16.67 ms).
  - native rAF capped below requested target (e.g. 60 on a 120Hz panel, or stale high maxHz)
    -> stays on native rAF; no free-running `setTimeout` loop that inflated the counter while
    stuttering. Timer scheduler remains only for a missing native rAF.
  - all `requestAnimationFrame` ids are synthetic and tracked; `cancelAnimationFrame` now
    cancels native-menu/native/skip callbacks correctly (no leaked duplicate rAF chains).
  - FPS windows count intervals correctly (no +1 boundary frame); status reports
    `mode`/`nativeMax`/`nativePend`.
- Live KV updated: `payload:android-fulloption:latest` 157,790 B sha256 `09ac4a2a...81ad22a`
  (mouse pointer branch + FPS smoothness/cancel/counter fix; touch path unchanged; read-back
  matches). Payload is fetched at app launch, so no APK rebuild is needed for existing v1.1.3
  builds; restart the app / reopen game page to load it.
- Simulated harness: 120Hz AUTO/120 -> 8.33ms exact; 60 -> 16.67ms exact; 30 -> 33.33ms exact;
  90 -> avg 11.14ms (8.33/16.67); 60Hz native rAF while maxHz reports 120 target 120 -> native
  60fps, 0 timer callbacks; cancelAnimationFrame test passes in native and menu modes.

## Remote payload V3 (KV live)

- `dist/bg.js`: 157,790 B, SHA-256 `09ac4a2abef3db429bb7f0ed7a05e8ca45c4201e427e782709529275881ad22a`.
- KV binding `EMERGENCY_KV`, key `payload:android-fulloption:latest` (uploaded and read-back hash verified).
- `dist/content.js`: 3,132 B, SHA-256 `46ba002d48ba79193e6477cb2419af0f0afa32dfcbf4ecc228ddddc81ced3aa9` (pointer relay for the mouse variant; packaged source in `PBStealthLiteMouse/app/src/main/assets/pbgecko_ext/content.js`, 4,002 B).

```powershell
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\serverlicens+discoard\payload-android-fulloption
node scripts\pack-ext.mjs
cd ..\license-server\live-download
npx --no-install wrangler kv key put --binding EMERGENCY_KV "payload:android-fulloption:latest" `
  --path ..\..\payload-android-fulloption\dist\bg.js --remote
```

## Device profile system (V3)

One profile is selected once per HWID / installation and drives every layer
(page bypass, 9003 perf, 9096 fingerprint, 9030 device) so fields stay coherent.

- **38 global/international profiles, 10 brands, total weight 102**:
  - Samsung 32 (31.4%): SM-S918B, SM-S916B, SM-S911B, SM-S928B, SM-S938B, SM-S921B, SM-S926B, SM-A566B, SM-A556B.
  - Xiaomi/Redmi/POCO 24 (23.5%): 2211133G, 23127PN0CG, 2405CPX3DG, 24129PN74G, 2306EPN60G, 2407FPN8EG, 2312DRA50G, 24069PC21G, 2311DRK48G.
  - OPPO 13 (12.7%): CPH2651, CPH2659, CPH2629, CPH2625.
  - vivo 12 (11.8%): V2308, V2415, V2348.
  - realme 12 (11.8%): RMX5011, RMX3851, RMX3840, RMX3921.
  - Small brands 9 (8.8%): Google Pixel 7 / 8 / 8 Pro (3), OnePlus CPH2449 / CPH2581 / CPH2649 (3), ASUS AI2401 (1), Nothing A065 (1), nubia NX769J (1).
  - Removed CN-only models: 23117RK66C (Redmi K70 Pro), V2307A/V2408A (iQOO 12/13), PHZ110 (Find X7), PGFM10 (Find X6), RMX3888 (GT5 Pro), V2241A (vivo X90); replaced CN codes with global/international variants (vivo X100 V2308, X200 V2415, etc.).
- **Tiers** (weight 53 flagship / 27 upper-mid / 22 mid):
  - `tier 3` flagship: Snapdragon 8 Gen 1/2/3/Elite, Dimensity 9000/9200/9300/9400, Exynos 2200/2400, Tensor G2/G3/G4, or WebGL/SoC fallback for real ARM.
  - `tier 2` upper-mid: SM86xx/SM74xx/SM75xx/SM76xx class (8s Gen 3, 7s Gen 2, 7 Gen 3, 7+ Gen 3), Dimensity 7200–8300, Exynos 1580 (Galaxy A56).
  - `tier 1` mid: Exynos 1480 (A55), SM61xx/62xx/63xx, older/weaker Dimensity, or low cores/RAM fallback. Note: the SoC classifier maps 7s Gen 2 (SM7435) to tier 2 for selection; the catalog also contains 7s Gen 2 profiles in tier 1 (Redmi Note 13 Pro 5G, realme 12 Pro+/13 Pro+).
- **Real-hardware matching (point 4):**
  - x86 emulator (BlueStacks / universalTest): never gets a flagship profile. `cores <= 4` or `memMb < 4096` -> tier 1; otherwise tier 2.
  - Real ARM: native SoC identifiers (`Build.SOC_MODEL`, hardware/board) classify tier first; WebGL renderer is fallback; unknown/weak -> upper-mid or mid.
  - `9003` fps/fps_low capped at profile `hz` (90/120/144).
- **HWID determinism (point 3):**
  - `MainActivity.buildBootCodeWithIdentity()` injects `globalThis.__pbBootIdentity = { hwid, emulator, abi, soc, hardware, board, manufacturer, model, sdk, cores, memMb, profileId? }` before payload eval (preserving the `"use strict";` directive).
  - Selection is deterministic: `hash32(hwid + "|pb-device|v3|" + tier)` -> weighted pick in tier pool.
  - The selected `profileId` is reported to native via status `mobile_bypass_injected` and saved in `SharedPreferences("pb_boot_identity")` bound to the current HWID. Next boot injects `profileId`; native `profileId` wins even if extension storage was cleared.
  - Local cache: `localStorage["pbDeviceProfileV3"]` stores `{version:3, seedTag, tier, source, profile}`; saved profile for the same seed is kept even if tier probing drifts.
  - Clearing localStorage keeps the same model via native `profileId`; clearing app data keeps the same model via deterministic HWID (same catalog/weights); changing HWID selects a new profile.
  - Old APK without boot identity falls back to `localStorage["pbDeviceSeedV1"]` installation seed; clearing storage then changes the model, so install the new APK for the full HWID guarantee.
- **Coherence per profile:**
  - UA: Android 14/15/16 + model + `Chrome/159.0.0.0 Mobile Safari/537.36`.
  - UA-CH: `br = Chromium 159|Google Chrome 159|Not_A Brand 24`, full version `159.0.8154.113`, `cp=Android`, `cpv=<android>.0.0`, `cm=model`, `ca=arm`, `cb=64`, `cw=false`.
  - GPU: ANGLE renderer matched to SoC (Adreno 710/720/730/735/740/750/830, Mali-G610/G615/G710/G715/G720/G925-Immortalis, Xclipse 530/540/940).
  - Screen: CSS `sw/sh` + `dpr` + `res = round(sw*dpr) x round(sh*dpr)` (portrait phone presets matched to real device resolutions).
  - Touch/CPU/RAM/Hz: `tp` 5/10, `hc` 8/9/10 (Pixel 8 = 9, Exynos 2400 = 10), `dm=8`, `hz` 90/120/144.
  - Wire shield also normalizes `eng=chromium`, `pl=0`, `bb=177` (Chrome + widevine + h264 + widevineAsked), `md=a0o1v0`, `ow/oh=0`, `c2` hash from `bid`; page runtime defines `navigator.userAgentData`, `plugins/mimeTypes` empty, `pdfViewerEnabled=false`, `vendor=Google Inc.`, `productSub=20030107`, `webdriver=false`, clears Gecko `oscpu/buildID`, matchMedia coarse/hover, trusted pointerType/keyCode overrides.

## Runtime chain

1. `MainActivity` shows the license gate; activation -> `PayloadVault.loadFromRemote()` -> `pbfo1` decrypt in RAM.
2. Built-in extension loader connects native port `pbgecko`, requests `pb_boot`, receives `buildBootCodeWithIdentity()` wrapper + payload code.
3. Payload selects/loads profile V3, intercepts `pb-base-*.js`, prepends `fpsBoot + mobileBypassRuntime` and appends `wireShieldRuntime` (profile JSON embedded), patches guard via signed policy, then drives ESP/AIM.
4. `acStep` fallback sanitizes 9003/9096/9030 and drops non-`guard-beat` 9007; guard beat/attest pass through.

## Verification (latest build)

- `node --check` payload source + dist: PASS.
- Source + obfuscated-dist VM tests: 38 unique/coherent profiles, brand/tier weight distribution, same-HWID deterministic after cleared storage, native `profileId` priority, legacy fallback, 12 tier-mapping cases, bypass/wire/acStep runtime: PASS.
- `gradle assembleRelease -PuniversalTest` and `gradle assembleRelease`: BUILD SUCCESSFUL.
- `apksigner verify`: v2 + v3 signed on both APKs; `aapt2 dump badging`: package/label/version/ABIs confirmed.
- KV read-back: 157,790 B, SHA-256 `09ac4a2abef3db429bb7f0ed7a05e8ca45c4201e427e782709529275881ad22a` matches uploaded `dist/bg.js`.
- Not runtime-tested on emulator/device in this round (operator tests on device).

## Known limitations / risks

- GeckoView engine/TLS/HTTP2/HTTP headers remain Gecko (not Chromium), and IP/ASIC/performance/behavior are still visible; profile spoofing reduces cluster/contradiction but is not invisibility.
- Server-side scoring/ban threshold is not present in the client dump; cannot be proven.
- BlueStacks/x86 is intentionally capped at upper-mid (tier 2) or mid (tier 1); no automatic flagship override for strong PC hosts.
- `profileId` native persistence requires installing the new APK; old APK only has install-seed fallback.
- Profile catalog/weights are fixed for V3; changing catalog order/weights later can alter deterministic mapping for cleared-storage+HWID-only cases unless `profileId` cache is retained.

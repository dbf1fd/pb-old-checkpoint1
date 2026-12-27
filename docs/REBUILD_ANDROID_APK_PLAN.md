# Android APK rebuild — plan (fresh project)

Date: 2026-12-27
Status: **Phase 1 scaffold DONE (builds + signed; pivoted to WebView base after official APK analysis), features not yet implemented**
Decision: ignore `PBStealthGecko-marcro`; build fresh under existing docs.
Scope: Android APK with **ESP + AIM only** (no PC-BYPASSMOBILE, no TURBO/ASSIST/TRIGGER/NoRecoil/NoSpread).

## 1. Project choices

| Item | Value |
|---|---|
| New project dir | `PBStealthLite/` (fresh, based on `PBGeckoPlain`) |
| applicationId / namespace | `com.yorur.pbstealthlite` (new package → fresh Gecko profile + browser id) |
| Engine | Android System WebView shell cloned from official `ShootingPoint.apk` v2.2.0 (see `docs/OFFICIAL_APK_ANALYSIS.md`), minSdk 26, targetSdk 35, compileSdk 37.2 |
| Platform key (default) | `mobile` (Android APK) — server `normalizePlatform("android")` → mobile; change only if the key pool is `android_macro` |
| Signing | PB dev keystore via `local.properties` (copy from PBStealthGecko-marcro; keystore `pbmarcro-dev.jks`) |
| Base artifact | `PBStealthLite/dist/PBStealthLite-v0.1.0-webview-base.apk` (WebView shell) · old Gecko base `PBStealthLite-v0.1.0-base.apk` obsolete |

Baseline verified:
- `gradle.bat assembleRelease` BUILD SUCCESSFUL (JDK 21, Gradle 9.7.1)
- WebView base APK: 648,566 B · SHA-256 `A2AF2235BA715F7C27BCB3C3CE8C803B988FD3F6CED89436D81985577449B2EB`
  (signed, package `com.yorur.pbstealthlite`, UA `... PBMBApp/2.2.0`, PointerBridge + official settings)
- Old GeckoView base APK (172,763,073 B, `36CD6970...DD22`) is kept in dist but superseded.
- Current base has no guard patch/ESP/AIM/license yet (no extension needed for WebView).

## 2. Anti-ban invariants (from docs)

1. **No guard-function body edits.** Use the documented bundle-response channel:
   - intercept only script responses for `https://shootingpoint.xyz/bundle/slotCore-*.js` /
     `pb-guard-*.js` via GeckoView WebExtension `webRequest.filterResponseData`
   - apply only top-level digest-neutral edits (allowlist, host flag, strip `debugger`,
     disable foreign watcher call); verify with `scripts/check-patch-digest.mjs` on every guard rotation
   - no pinning to one filename/hash: follow signed `/api/v1/guard-policy`; optional fallback wire shield
     appended to `pb-base-*.js` per `docs/GUARD_WIRE_SHIELD_2026-12-25.md`
2. **Wire layer (acStep) on chat connection instance only** — no prototypes, no globals:
   - 9007: keep `guard-beat`; drop non-beat reports when policy `shield_mode=shield` (observe otherwise)
   - 9003: normalise `ac` (patched/synth/auth) when shield; leave counters/GPU/fps real
   - 9096: leave truthful (Gecko = chrome/webview/node 0; mob true => no widevine probe)
   - 9030: leave device classification detected (no fake PC/mobile packets)
3. **Site data wipe BEFORE loading the game** — `StorageController.clearDataFromBaseDomain("shootingpoint.xyz",
   COOKIES|DOM_STORAGES|AUTH_SESSIONS)`, await GeckoResult (3.5 s fallback) → fresh `pbweb_bid`/`pbweb.mac`.
4. **Injection surface:** content script handshake-only; game hooks via `browser.scripting.executeScript`
   MAIN world (or equivalent documented path); never add DOM canvas (>25% viewport), never create >2 new
   window globals, never patch WebGL/rAF/WebSocket/perf.now/Function.toString, never dispatch synthetic input,
   never touch `Symbol.for("pb.attest")`, never open DevTools/remote debugging.
5. **ESP** drawn by native `EspOverlayView` above GeckoView (no DOM canvas → no `extra-canvas`).
6. **AIM** via game's `player.addLook()` inside page (no synthetic DOM events, no OS-level input injection);
   keep recoil natural (no-recoil detection: classes 3/4/10/18, >=12 shots, >=60% <0.8°).
7. **Release hygiene:** release build, `debuggable=false`, WebView/Gecko remote debugging off,
   no root/overlay/accessibility hooks, honest UA/device, real ARM device only for validation.
8. **Guard policy prerequisite:** server `ac:config` must have `shield_mode = "shield"`
   (`POST /api/admin/ac-config`, then verify `GET /api/v1/guard-policy`).

Open deviations to remember (from docs):
- Guard patching in script response is the Android path per `docs/APK_ANTICHEAT_MODEL.md §4`;
  `GUARD_WIRE_SHIELD_2026-12-25.md` recommends moving the shield to `pb-base` append if GeckoView
  `filterResponseData` is unavailable. If diag shows `webrequest_unavailable` / `filter_unavailable`,
  switch channel to `pb-base` append.
- In-match chunks are missing from the dump: 5 `match.*` anchors (`docs/AC_ANCHORS.md`) remain
  unverified until one in-match dump is captured.

## 3. Target file layout (new project)

```
PBStealthLite/
  app/build.gradle, src/main/AndroidManifest.xml
  src/main/java/com/yorur/pbstealthlite/
    MainActivity.java        GeckoView host, gate, wipe-before-load, extension install
    ExtBridge.java           nativeMessaging port (browser.runtime.connectNative("pbgecko"))
    GuardPolicyClient.java   signed policy fetch/verify + status
    LicenseClient.java       /api/v1/activate + heartbeat (platform mobile)
    SiteData.java            StorageController wipe
    EspOverlayView.java      native ESP boxes/bones/HP/name/FOV, no DOM
    AimControls.java         hold button/panel (ESP/AIM only)
    PanelView.java           minimal ESP/AIM panel
  app/src/main/assets/pbgecko_ext/
    manifest.json            nativeMessaging + scripting + webRequest + host permission
    content.js               handshake-only, no globals/DOM
    background.js            policy/guard patch + acStep + probeMain + aimStep
  scripts/build.ps1, remap/extract js
```

## 4. Phases

- **Phase 1 — scaffold (DONE this run):** copy PBGeckoPlain base, new package
  `com.yorur.pbstealthlite`, signing, build Release APK base.
- **Phase 2 — GeckoView runtime:** extension install + native bridge, SiteData wipe-before-load,
  guard policy + guard script patch, acStep wire layer, status/diagnostic logcat.
- **Phase 3 — features:** MAIN-world probe + aimStep (from documented JS contract), native ESP
  overlay, minimal ESP/AIM panel + hold button; no TURBO/ASSIST/trigger/no-recoil.
- **Phase 4 — verify/harden:** build ARM + emu test, `check-patch-digest` against live guard,
  static checks (no global/DOM/native hooks), license gate + heartbeat, asset obfuscation/vault,
  final signed APK + README.

## 5. Verification gates per phase

- `node scripts/check-patch-digest.mjs artifacts/live-scan/guard.js` → inside attested fn: none
- `node scripts/ac-wire-test.mjs` (17 assertions) adapted to new background.js
- `gradle.bat assembleRelease` + `assembleRelease -PuniversalTest` build success, apksigner v2+v3
- Device (real ARM): logcat `PBS*`, `GET /api/v1/guard-policy`, D1 `diag_guard_patched`,
  `ac_state mode=shield`; only then open a match.

## 6. Not to do

- Do not edit `PBStealthGecko-marcro/` further.
- Do not use PC-BYPASSMOBILE payload/mode.
- Do not add TURBO/ASSIST/TRIGGER/NoRecoil/NoSpread for this build.
- Do not spoof 9096 bitmask/UA, do not add window globals, do not draw ESP via DOM canvas.


## 7. Reuse PBStealthIOS working runtime (confirmed possible)

`PBStealthIOS` runs the same game in browser mode (Safari UA, no `PBMBApp/` token) and uses
a document-start page-world runtime that already contains the working ESP/AIM + guard bypass:
- `PBStealthIOS/build/ios-runtime.raw.js` (117,184 B, readable; obfuscated copy
  `ios-runtime.obf.js`, packed `ios-payload.dat`): `gecko-prelude.js` +
  `PBStealthGecko/src-readable/background.js` + `gecko-epilogue.js`.
- Contains `probeMain` (ESP frame: players/bones/hp/name/distance), `aimStep`
  (`player.addLook` oscillation, visibleOnly/predict/track), `patchGuardSource` (same 4
  digest-neutral top-level edits), fake `browser`/`webRequest` stubs, `__pbGuardPreload`
  importmap/blob guard patch in `gecko-epilogue`, `window.__pbPoll` fixed-Hz scheduler,
  `window.__pbGeckoBridge` (page world).
- iOS host (`GameViewController.swift`): prefetches signed guard-policy + guard bytes over
  URLSession (verify SHA-256), injects `__pbGuardPreload`, `__pbUnlockFps`, and the combined
  runtime as `WKUserScript(.atDocumentStart, mainFrameOnly)` before creating WKWebView;
  receives `frame`/status via `window.webkit.messageHandlers.pb`; sends aim/ctrl config back
  via `evaluateJavaScript("window.__pbGeckoBridge.recv(...)")`; draws native
  `EspOverlayView`; no game file edits.

### Android GeckoView port mapping

| iOS (WKWebView) | Android GeckoView (PBStealthLite) |
|---|---|
| `WKUserScript(.atDocumentStart)` main world | WebExtension `content_scripts` with `run_at:"document_start"`, `world:"MAIN"` injecting same prelude+runtime+epilogue (verify GeckoView 162 supports MAIN world; fallback: network script-response guard patch) |
| Native `URLSession` prefetch policy + guard | Java/OkHttp prefetch policy + guard SHA check → write `guard-preload.js` into staged XPI (or inject via extension) before session loads game |
| `window.webkit.messageHandlers.pb.postMessage` | MAIN runtime posts to tiny isolated content script via `window.postMessage`; content script forwards to `browser.runtime.connectNative("pbgecko")` → Java `WebExtension.MessageDelegate` port |
| native → `evaluateJavaScript(__pbGeckoBridge.recv)` | Java port → background/content script `window.postMessage` → MAIN runtime bridge listens and calls `recv` |
| Swift `EspOverlayView` frame format | Port parser/draw to Java `EspOverlayView` (same frame pipe from `_pbFrameToLegacy` in prelude) |
| Safari UA / browser mode | GeckoView default Firefox Android UA / browser mode (no PBMBApp token); do not spoof |

### Feature scope for PBStealthLite

- Keep only `probeMain` + `aimStep` + ESP overlay + AIM hold/always controls.
- Do not wire `ctrlStep` (TURBO/ASSIST/TRIGGER/NoRecoil/NoSpread) in the new payload/UI.
- Keep `__pbUnlockFps` optional/off initially (rAF patch is allowed by native shape but not needed for ESP/AIM).
- Runtime already known to work on iOS; Android risk is only the GeckoView injection/bridge plumbing
  (MAIN-world content script support + native port), not the feature JS.


## 8. Emu build + mobile bypass implemented (2026-12-27)

Note: working tree `PBStealthLite` was concurrently changed to a system-WebView shell
(`MainActivity.java` + `PointerBridge.java`, UA `PBMBApp/2.2.0`, empty dependencies).
Built on that base:

- Added `app/src/main/assets/mobile-bypass.js` = PC `Probe.MobileSpoofJs` logic:
  navigator platform/maxTouchPoints/userAgentData, matchMedia coarse/none, ontouchstart,
  clear `pb.room.pcInput.v1/v2`, force URL `?touch=0`, trusted mouse pointerType→touch,
  trusted keydown keyCode→229, idempotent `__pbStealthLiteMobileBypass`.
- `MainActivity.shouldInterceptRequest`: fetches main HTML with same UA/cookies and injects
  `<script>mobile-bypass.js</script>` immediately after `<head>` (runs before all game modules);
  fallback: injects at top of `/bundle/pb-base-*.js` script responses when
  `Sec-Fetch-Dest: script`. Asset fetch errors return null (original response).
- Build command: `gradle.bat assembleRelease -PuniversalTest`
- Artifact: `PBStealthLite/dist/PBStealthLite-v0.1.0-emu-mobilebypass.apk`
  — 651,959 B, SHA-256 `24659F72E376E69D569F7ED63427A2565DC44881397F59975C3D878C57DCAAAE`
  (release signed; system WebView shell; ESP/AIM/guard wire not yet added in this artifact).


## 9. Reverted to GeckoView + emu build (2026-12-27)

- Restored GeckoView 162 base in `PBStealthLite` (removed WebView `PointerBridge`; GeckoView dependency
  `org.mozilla.geckoview:geckoview:162.0.20261214154921`).
- Added clean `Bridge.java`, `EspOverlayView.java`, minimal HUD (ESP / AIM buttons, Shield badge),
  `MainActivity.java`: installBuiltIn `resource://android/assets/pbgecko_ext/`, native port
  `pbgecko`, StorageController wipe of `shootingpoint.xyz` before load (COOKIES|DOM_STORAGES|AUTH_SESSIONS),
  GeckoView session mobile UA mode, no private mode, remote debugging off.
- Extension assets under `app/src/main/assets/pbgecko_ext/` from `payload-macro`: guard patch via
  `webRequest.filterResponseData` (script only), `acStep` wire layer forced to shield mode,
  `probeMain`/aimStep polling over native port; `mobile-bypass.js` embedded and prepended into
  `pb-base-*.js` script responses (script type only) so it runs before game modules.
- Only ESP + AIM controls wired (no TURBO/ASSIST/TRIGGER/NoRecoil/NoSpread sent).
- Emu build: `gradle.bat assembleRelease -PuniversalTest` BUILD SUCCESSFUL
  - `PBStealthLite/dist/PBStealthLite-v0.1.0-emu-gecko.apk` — 255,399,560 B
  - SHA-256 `3B774EB5E493156F09C261DEC9A8B58181242378A6322AE3BF2D969E6C56E720`
  - contains `lib/x86_64/libxul.so`, `assets/pbgecko_ext/{background.js,content.js,manifest.json}`
- Not device/emulator tested (adb emulator offline). Open risk: GeckoView
  `webRequest.filterResponseData` support must be confirmed via logcat
  `mobile_bypass_injected` / `guard_patched`; if unavailable fallback is pb-base/iOS importmap route.


## 10. Current state (2026-12-27) - PBStealthLite v1.1.1 shipped

The plan above is historical (Phase 1 / WebView pivot). Current implementation:

- GeckoView 162 host restored, package `com.yorur.pbstealthlite`, label `PBMB THAILAND v1.1.3` (versionCode 6).
- Zero-payload APK: `assets/pbgecko_ext/background.js` = 1,816 B loader; payload is decrypted
  in RAM from KV `payload:android-fulloption:latest` (`pbfo1`, AES-256-GCM, AAD
  `pbfo1:android-fulloption`). Current payload: `dist/bg.js` 157,790 B, SHA-256
  `09ac4a2abef3db429bb7f0ed7a05e8ca45c4201e427e782709529275881ad22a` (adds `mouseMode` runtime branch for `PBStealthLiteMouse` + FPS smoothness/cancel/counter fix).
- License gate, heartbeat, guard policy, auto-update, announcement/maintenance UI and native
  ESP overlay / macro buttons are implemented (see `PBStealthLite/README.md`).
- Device profile V3: 38 global/international phones, weighted brand mix (Samsung 32, Xiaomi 24,
  OPPO 13, vivo 12, realme 12; Google 3, OnePlus 3, ASUS 1, Nothing 1, nubia 1; total 102).
  Deterministic selection from native HWID + real hardware tier; `MainActivity` injects
  `globalThis.__pbBootIdentity` (hwid/emulator/abi/soc/cores/memMb/profileId) before payload
  eval and persists `profileId` in `SharedPreferences("pb_boot_identity")` bound to HWID.
  x86 emulators never get a flagship tier (tier 2 default, tier 1 when weak).
- Builds:
  - `PBStealthLite/dist/PBMB-THAILAND-v1.1.3-emu.apk` - ABIs arm64-v8a/armeabi-v7a/x86_64,
    versionCode 6, 255,725,071 B, SHA-256 `948dacea68b323cf938c3345edc744094086a042d5df2c83bfb8c1217b211bc6`.
  - `PBStealthLite/dist/PBMB-THAILAND-v1.1.3-android.apk` - ABIs arm64-v8a/armeabi-v7a,
    versionCode 6, 173,130,760 B, SHA-256 `e6b9d56ccd870fcdc21dd193c6e577af6cf799218cdb7cfb84a852f4c07ed17b`.
  - Both signed v2+v3; `apksigner verify` / `aapt2 dump badging` pass.
  - v1.1.3 changes: ESP box sizing fix, AIM HUD button linked to AIM switch + `ปุ่ม AIM` macro mode, floating icon drag fix, in-app update fixes (PackageInstaller prompt, permission retry, streaming SHA-256), hybrid vsync FPS scheduler in payload.
- Full design, field coherence, tier rules, verification and known limits: `PBStealthLite/README.md`.

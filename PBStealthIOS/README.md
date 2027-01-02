# PBStealthIOS — YORUR5R5 Mobile (iOS)

> **Fix (2027-01-02, v1.8.8 build 36):** v1.8.7 crashed right after key entry in `FpsUnlocker.featureList` (`EXC_BAD_ACCESS` in `swift_unknownObjectRetain`, crash log 12:14). Cause: the class-method IMP for `+[WKPreferences _features]` returned `Unmanaged<AnyObject>?`; Swift optional-of-Unmanaged is not a single-pointer C return on arm64 and corrupted the NSArray pointer. Fixed to non-optional `Unmanaged<AnyObject>` and cast to `NSArray`. Payload rebuilt `1.8.8.36`, 118,223 B, SHA-256 `90695426c1a058156d0c5753270d6a928b838b69f77d7e3463db2c0536526ddd`, uploaded KV `payload:ios:latest` + R2 `payloads/ios/latest.dat`. Rebuild IPA needed.

> **Update (2027-01-02, v1.8.7 build 35):** `unlockFps` native fix: `FpsUnlocker.swift` now resolves WebKit `+[WKPreferences _features]` (class method) as well as the instance fallback, so `PreferPageRenderingUpdatesNear60FPSEnabled` is actually disabled. New DISPLAY toggle `boostFps` (default off) restores timer-driven `requestAnimationFrame` past panel Hz; `fps_config` sends `unlock` + `boost`. Floating FIRE/Q-SCOPE holds now drive aim immediately (`geckoAimMsg` includes `floatSwapHeld`/`floatScopeHeld`, FAB edges send `aim_config`) and payload `ctrlTick` reports `gameFire` state changes to native (`GameViewController case ctrl`) so the in-game fire button triggers aimbot. `showFov` moved from DISPLAY to AIMBOT. New 3-finger tap toggles the panel; app+game now allow landscape and portrait (AppDelegate/GameViewController masks `.allButUpsideDown`, layout re-clamps panel/buttons on rotation). Payload rebuilt `1.8.7.35`, 118,214 B, SHA-256 `7f89655afe89e5929fc50ef06d654a27a11749cabc8d1279c5759df657557aa0`, uploaded KV `payload:ios:latest` + R2 `payloads/ios/latest.dat` (read-back verified). Live update gate still unblocked (`minVersionName=""`, `minVersionCode=0`, `force=false`).

> **Update (2026-12-25):** guard support is now prefix-agnostic `slotCore-*` + signed auto-policy like PC. `GuardPolicy.swift` default pin `slotCore-BR0xPf0R.js` / SHA `af9999de...60ee9`, `isValidFile` = `^[A-Za-z0-9_-]+\.js$` (policy + `GameViewController` guard_policy/candidate checks); `gecko-prelude.js` `scanGuard` matches the active policy file instead of `pb-guard-*`; payload built from `PBStealthGecko/src-readable/background.js` (slotCore auto guard, policy refresh on rename/mismatch, safe defaults). Lockdown: `License.swift` now has 60s `heartbeat` (`/api/v1/heartbeat`) + `requireAsset:false` token check; `GameViewController.pollHeartbeat` kicks to key screen with server message on lockdown/key loss; `AssetVault` sends `client=PBStealthIOS` + `app_version` and parses HTTP 423 `message`. Platform reporting already sends `platform=ios` / `client=PBStealthIOS` / `app_version` on activate/heartbeat/guard-report/payload; worker admin Logs + Live users read actual request platform. Payload `build/ios-payload.dat` 108,264 B SHA-256 `3f96bc2d732e204ce1296d0c7996a80defd3ae63a8e3498069c3fc8beeb71bee` uploaded to KV `payload:ios:latest` (read-back verified). **Swift source changes need IPA rebuild on macOS/Xcode; old IPA on device still has old Swift validators/heartbeat and must be rebuilt to use slotCore + lockdown.**
>
> **Unlock FPS (2026-12-25):** Info.plist `CADisableMinimumFrameDurationOnPhone=true`; `FpsUnlocker.swift` disables WebKit `PreferPageRenderingUpdatesNear60FPSEnabled` via runtime selector (best effort), drives a max-Hz `CADisplayLink` (`UIScreen.main.maximumFramesPerSecond`) and calls private `_updateVisibleContentRects` each tick. **Beyond display Hz / 60Hz screens:** `gecko-prelude.js` also replaces `requestAnimationFrame`/`cancelAnimationFrame` with timer-driven bound functions (`setTimeout(0)` ~240fps cap by timer clamp; timestamp `performance.now()`) so game simulation/render loop is not vsync-locked to panel Hz. Bound functions keep `Function.prototype.toString` = `[native code]` so guard `patchedNatives` regex passes; no prototype/native patch. Toggle `fps_config` via Swift `sendGeckoCfg`; Panel DISPLAY `unlockFps` default ON; restoring off returns native rAF and drains pending callbacks. Payload `payload:ios:latest` = 108,264 B sha256 `3f96bc2d...1bee`.

> หมายเหตุ (2026-12-21): Android ปัจจุบันคือ `PBStealthGecko` (GeckoView 140, v0.3.1 build 6) ซึ่งเป็นคนละ host/สถาปัตยกรรมกับแอปนี้; `PBStealthMobile` เดิม (WebView/Kotlin) ถูกลบออกจาก working tree แล้ว — `PBStealthIOS` ยังใช้ `Resources/webview.bin` เดิมที่ sync ไว้ และ build script จะข้ามขั้น regenerate ถ้าไม่มีโฟลเดอร์ `PBStealthMobile`

WKWebView port of the legacy Android WebView app (`PBStealthMobile`, removed from the working tree). Same injected JS as that legacy port (`webview_bridge.js` + `page.js` a.k.a. `webview.bin`; source kept in git history),
same pref keys, same feature set: ESP overlay, aim assist, TURBO (fast
reload/swap, no recoil, no spread), license key screen, guard pin gate +
top-left guard status badge + panel toggle, AES-encrypted webview asset.

We only run our own WKWebView host + runtime page scripts; **game files are
never modified**.

## ASSIST FIRE set + slider numeric input (2026-12-24, commit a07eaee / be65490)

- Floating assist buttons replaced AIM/SWAP/TRIG with the `PBStealthGecko-marcroIOS` set, all **hold-only** (press = active, release/cancel = stop, no tap one-shot): **FIRE** (hold = shoot → quick knife swap → back to gun → delay → repeat), **Q-SCOPE** (hold = Aim/scope + FIRE; `scopeOn`/`scopeOff` re-edge), **NORECOIL** (hold = pulse fire `nrMs1/2/3`, profiles in ASSIST), **TRIG**. Keys: `floatFire`, `floatScope`, `floatNoRecoil`, `floatTrig`; edit-bar chips FIRE / Q-SCOPE / NORECOIL / TRIG. Q-SCOPE/NORECOIL need the rebuilt `build/ios-payload.dat` uploaded to KV `payload:ios:latest`; the old KV payload lacks `scopeOn`/`noRecoilOn`/`scopeOff`/pulse handling.
- `geckoCtrlMsg()` sends `fireOnce`, `scopeOn`, `scopeOnce`, `scopeOff`, `noRecoilOn`, `noRecoilOnce`, `nrMs1-3` + existing TURBO/aimFireOn fields; handles `onceDone`/`nrOnceDone`. ASSIST NORECOIL button uses pref `nrPulseOn` (does not collide with TURBO `noRecoilOn`).
- Has the same `allowScrollWhileAssist` hold+drag scroll passthrough as marcroIOS (toggle in ASSIST, default ON).
- Slider values are tappable buttons -> alert numeric entry (clamped to min/max, updates slider + `onChange`/`onDone`).
- Runtime payload: `PBStealthGecko/src-readable/background.js` carries the marcro ctrlStep fire/Q-SCOPE/NORECOIL logic plus the `gameFire` hold fix (FIRE/Q-SCOPE/NORECOIL holds report gameFire to drive aimbot) alongside pro TURBO/aim/gyro; rebuild with `node scripts/pack-ios-payload.mjs` and upload `build/ios-payload.dat` to KV `payload:ios:latest` (uploaded 2026-12-24, 105,607 B, sha256 `f1b39b041e224aeec852e3aa5a64443eb165ba378470b053e94bff2b1a659e72`; see `../docs/HANDOFF_2026-12-24.md` §11). ESP poll scheduler `window.__pbPoll` (`scripts/gecko-prelude.js`) is now an independent timer engine clamped to 60-90 Hz (11-16 ms), never `requestAnimationFrame`, so it is not attached to the game frame loop; self-check `node scripts/test-poll-scheduler.mjs`.

## Discord OAuth — in-app WKWebView overlay (2026-12-24, supersedes v1.8.1 ASWebAuthenticationSession)

- Game flow (`boot-*.js`): `location.assign("https://discord.com/oauth2/authorize?...&redirect_uri=https://shootingpoint.xyz/...")`, nonce stored in `sessionStorage["pb.discord.state"]`, callback `https://shootingpoint.xyz/?state=..&code|error=..` validated against it (same-tab only).
- `ASWebAuthenticationSession` + `callback: .https(host:path:)` (iOS 17.4+ only) was removed: on iOS < 17.4 it fell through to navigating discord.com in the main WKWebView, and the completion error was ignored with no fallback.
- `Sources/GameViewController.swift` now opens a full-screen overlay `WKWebView` (`.default()` data store, `safariUA()`) for any main-frame navigation to `discord.com`/`discordapp.com`; the overlay allows https navigation and intercepts the callback (`shootingpoint.xyz` host + non-empty `state` + `code|error`), closes itself and loads the callback URL in the main game WebView so `sessionStorage` survives; `✕ ปิด / Close` button; `window.open` inside the overlay is redirected into the overlay.
- `AuthenticationServices` import / `ASWebAuthenticationPresentationContextProviding` conformance removed. Not compiled on macOS yet; source version now `1.8.5` / build `33` (2026-12-25: slotCore auto-guard + lockdown + unlock FPS including beyond-display-Hz rAF).

## Old-iOS black screen fix (2026-12-24)

- Customer report: old iPhone on old iOS -> game enters but screen stays black. The game bundle (`boot-*.js`) decompresses packed room/match asset lists with `DecompressionStream("deflate")` and uses `structuredClone` / `Array.prototype.at` / `Object.hasOwn`; WebKit only ships `DecompressionStream` from iOS 16.4, and the others from iOS 15.4. On older iOS the decode throws and the page stays on the `pb-booting` black screen.
- Fix: `Resources/ios-polyfills.js` injected as the FIRST document-start WKUserScript in `GameViewController.buildGame()` (main frame, before guard preload and bridge runtime). Polyfills (each no-op when native): pure-JS zlib/raw-deflate `DecompressionStream` (gzip header only without optional fields), `structuredClone`, `Array/String.prototype.at`, `Object.hasOwn`, `findLast/findLastIndex`, `String.prototype.replaceAll`, `Promise.any`, `queueMicrotask`, `crypto.randomUUID`.
- Injector code: `Bundle.main.path(forResource: "ios-polyfills", ofType: "js")`; file must stay in `Resources/` (XcodeGen resources build phase). Same file/snippet applied to `PBStealthGecko-marcroIOS`.
- Remaining limit: game renderer is three.js r163+ which requires WebGL2 — all iOS 15-capable devices (iPhone 6s and newer) provide WebGL2; iOS < 15 is not a deployment target. Not compiled/tested on an old device here.

## Current source (v1.2.1 / build 6)

- Restored the pre-PB-JN guard hot-pin path: guard updates are gated again
  (verify policy/loaded guard, report mismatch, pause + dialog on mismatch).
- Shared page.js now carries the heartbeat-preserving opcode 9007 guard-report
  shield (drops non-`guard-beat` reports via chat connection capture, keeps
  `guard-beat` heartbeats flowing); tuning/hook baseline is v4.6 again.
- Android WebView UA appends `PBMBApp/2.2.1` (official app version list in
  site bundle is 2.1.0/2.2.0/2.2.1); iOS keeps its Safari UA.
- Source still carries the Android v4.6 guard hot-pin stack:
  - `Sources/GuardPolicy.swift` — signed ECDSA P-256 `guard-policy.json` fetch Source still carries the Android v4.6 guard hot-pin stack:
  - `Sources/GuardPolicy.swift` — signed ECDSA P-256 `guard-policy.json` fetch
    (on activation + every 5 min), signature/file/sha/seq checks, re-verified
    UserDefaults cache, built-in fallback `pb-guard-D-Jsxe01.js`.
  - `Sources/AssetKeyStore.swift` + `Sources/WebviewCrypto.swift` — PBWV4
    webview asset (AES-256-GCM, key delivered by worker `asset_key_b64` and
    stored in device-only Keychain); legacy PBWV2 still readable.
  - `Sources/License.swift` — activation now verifies the Ed25519 short token
    with CryptoKit (same public key as Android native core), captures the asset
    key, and adds `reportGuard()` → `POST /api/v1/guard-report`.
  - `Sources/GameViewController.swift` — pushes `guardFile` in cfg, checks
    loaded guard name via `guardok`/`guard`, fetches guard bytes and compares
    SHA-256 with the policy, pauses + reports mismatch (guard gate restored),
    5-minute policy timer.
- WKWebView has no `shouldInterceptRequest` equivalent: the loaded guard
  filename is checked by `page.js`, and the guard file bytes are fetched
  separately by the host with no-cache and SHA-256 verified against the signed
  policy (Android intercepts and serves the exact verified bytes; iOS cannot).
- Artifact: `dist/PBStealthIOS-unsigned.ipa` (build output, gitignored).
  Latest build: Codemagic build #12 (`6b256ef76ab779f54a438f62`), commit `21f243d`,
  v1.2.1 build 7, 272,562 bytes, SHA256
  `09a1fdd094bd5f3de7f240be7f287a8f08d02a1bdef649d8307c7bc5a3b77be0`.
  Previous build was commit `8b735ac` (v1.2.1 build 6, 270,328 bytes).
  v1.2.1 build 7 has not yet been device-tested.
  - Note: `obfuscate.mjs` randomizes its string-array transform every run, so
    `webview.bin` and the IPA bytes change on each build even with the same
    source; `sync-webview.mjs` repins `PBWebviewSHA256` automatically.
- Verified on device (v1.1.0): iPhone `YoruDekD` iOS 27.2.1 via Sideloadly +
  free Apple ID: app launches (UIScene lifecycle), passes Cloudflare Turnstile,
  loads the game. In-game feature checks (ESP/aim/TURBO/guard badge) are still
  manual.

## Files

| Path | Role |
|---|---|
| `Sources/AppDelegate.swift` | audio session (playback), idle timer off, landscape lock, UIScene configuration |
| `Sources/SceneDelegate.swift` | UIScene lifecycle — creates the `UIWindow` + `GameViewController` (required by Xcode 26+/iOS 26 SDK or the app crashes at launch) |
| `Sources/GameViewController.swift` | key screen, WKWebView setup, document-start script injection (bridge shim + decrypted webview.bin), guard badge/gate/block screen, cfg push, gear/panel/scrim, nav allowlist, JS dialogs, hardware-key hold capture, Safari-like UA |
| `Sources/EspOverlayView.swift` | Swift port of `EspOverlay.kt` — frame parse on a background queue (view-projection + culling + outlier filter) and CoreGraphics ESP draw |
| `Sources/PanelView.swift` | settings panel (ESP / Appearance / Aim / TURBO / License+Language), same pref keys as Android |
| `Sources/ColorPickerVC.swift` | RGB picker |
| `Sources/Integrity.swift` | release-only jailbreak / debugger / Frida / dyld-env / sandbox-escape checks |
| `Sources/GuardPolicy.swift` | signed guard-policy fetch/verify/cache + 5-min refresh |
| `Sources/AssetKeyStore.swift` | device-only Keychain storage for the 32-byte PBWV4 asset key |
| `Sources/License.swift` | `/api/v1/activate` + Ed25519 token verify, hwid = SHA-256(identifierForVendor), `reportGuard` → `/api/v1/guard-report` |
| `Sources/WebviewCrypto.swift` | PBWV4 AES-256-GCM decrypt (Keychain asset key), legacy PBWV2 fallback |
| `Sources/Prefs.swift`, `I18n.swift` | UserDefaults helpers, th/en strings |
| `Resources/webview.bin` | obfuscated + encrypted JS produced by the legacy `PBStealthMobile/scripts/obfuscate.mjs` (source removed from working tree; file still present in this repo) |
| `Info.plist` | bundle plist, `UIApplicationSceneManifest`, `PBWebviewSHA256` pinned asset hash, landscape only |
| `project.yml` | XcodeGen spec |
| `scripts/sync-webview.mjs` | copies `webview.bin` from the legacy mobile project (or a source path argument) and repins the hash in `Info.plist`; default source path no longer exists after `PBStealthMobile` removal |
| `scripts/build.sh` | macOS build/archive/export (`development`, `ad-hoc`, `enterprise`, `unsigned`) |
| `scripts/ExportOptions-*.plist` | xcodebuild export templates |
| `../codemagic.yaml` (repo root) | Codemagic workflow `iOS unsigned IPA` (mac_mini_m2) |

## Architecture vs Android

- **JS injection**: Android `addDocumentStartJavaScript` → iOS `WKUserScript`
  (`.atDocumentStart`, main frame only). Script order: bridge shim first
  (defines `window.PB_BRIDGE` using `window.webkit.messageHandlers.pb`), then
  the decrypted `webview.bin`.
- **Up (page → native)**: `PB_BRIDGE.postMessage(str)` → `WKScriptMessageHandler`
  (`name: "pb"`). Message types: `frame`, `diag`, `ready`/`getcfg`, `guard`,
  `guardok` — identical to Android.
- **Down (native → page)**: `sendCfg()` calls
  `window.PB_BRIDGE.onmessage({data: <json string>})` via `evaluateJavaScript`;
  the bridge posts `{__pb_cfg: 1, data}` to the page, exactly like the
  `JavaScriptReplyProxy` reply on Android.
- **Overlay**: no system overlay exists on iOS, so the ESP view lives inside our
  own app over the WKWebView (same as Android).
- **Guard gate**: `page.js` already does the pin check; the host blocks the
  screen on `guard` (WebView stopped/hidden, overlay cleared, notice shown) and
  updates the top-left badge on `guardok`. Badge toggle:
  Panel > Appearance > "Show guard status" (pref `showGuard`).
- **Asset integrity**: `PBWebviewSHA256` in Info.plist must match the embedded
  `webview.bin` or the app shows "Integrity check failed".
- **UIScene lifecycle**: `UIApplicationSceneManifest` + `SceneDelegate` must
  stay — building with the iOS 26+ SDK without it crashes at launch.
- **Navigation policy**: `decidePolicyFor` only filters **main-frame**
  navigations (shootingpoint.xyz, discord.com, discordapp.com + `about:`);
  subframe/iframe navigations are always allowed so Cloudflare Turnstile
  (`challenges.cloudflare.com`) and OAuth widgets work. Android's
  `shouldOverrideUrlLoading` only sees main frames, so this matches it.
- **User agent**: `wv.customUserAgent` mimics mobile Safari
  (`Version/<ios>.0 ... Safari/604.1`) — Cloudflare Turnstile rejects the bare
  WKWebView UA (no Safari token).
- **Gear button**: separate `UITapGestureRecognizer` (open/close panel) and
  `UIPanGestureRecognizer` (drag anywhere).

## Known crash/fix history (iOS 27.2.1 test)

1. `WebviewCrypto.decrypt` — Swift exclusivity violation on `out`
   (`overlapping accesses to 'out'`) → copy capacity to a local before
   `withUnsafeMutableBytes` (commit `a96c267`).
2. App opened then closed immediately → missing UIScene lifecycle → added
   `SceneDelegate` + `UIApplicationSceneManifest` (commit `16eceb7`).
3. Cloudflare Turnstile looped after ticking the box → iframe navigations were
   being blocked by the host allowlist + bare WKWebView UA → allow subframes,
   Safari UA, separate gear tap recognizer (commit `63e3814`).

## Build on macOS (Xcode)

Prereqs: macOS + Xcode (15+), `brew install xcodegen`, Node 18+, an Apple
Developer account for on-device signing.

```bash
cd PBStealthIOS
TEAM_ID=ABCDE12345 ./scripts/build.sh development   # dev build
TEAM_ID=ABCDE12345 ./scripts/build.sh ad-hoc       # registered devices
TEAM_ID=ABCDE12345 ./scripts/build.sh enterprise   # enterprise cert
./scripts/build.sh unsigned                        # unsigned IPA (TrollStore / Sideloadly / AltStore)
```

`build.sh` runs `PBStealthMobile/scripts/obfuscate.mjs` only if that legacy
folder exists (skipped now that `PBStealthMobile` is removed), then
`scripts/sync-webview.mjs` (copies asset + repins hash in Info.plist),
`xcodegen generate`, and `xcodebuild` archive/export. ถ้าต้องสร้าง
`webview.bin` ใหม่ ต้องกู้ source legacy `PBStealthMobile/js_src` จาก git
history หรือส่ง source path ให้ `sync-webview.mjs`.

## Build without a Mac

### Codemagic (working route — used for the current IPA)

- Repo mirror: https://gitlab.com/yorur-group/pb-old-checkpoint1 (private),
  branch `webview-ab` (GitHub repo `rlrclt/PB-old-checkpoint1` is still pushed
  too; GitLab is only the CI mirror because GitHub Actions is blocked — see
  below).
- Codemagic app: https://codemagic.io/app/6b2371e7ae8f3f265e7cbb7f, workflow
  **iOS unsigned IPA** from `codemagic.yaml` at repo root, runs on Mac mini M2.
- Push changes to both remotes, then Codemagic → **Start new build** → wait
  ~1.5–2 min → artifact `PBStealthIOS-unsigned.ipa` → download.
- Free tier: 250 macOS M2 minutes/month (~1m35s per build).
- Pull the artifact from the build page or via the Codemagic web API
  (`/api/v3/teams/<team>/builds?app_id=<app>` → `artifacts[].short_lived_download_url`).

### GitHub Actions (configured, currently blocked by account flag)

`.github/workflows/ios.yml` builds the same unsigned IPA on `macos-15` when
pushed to `PBStealthIOS/`, legacy `PBStealthMobile/js_src/` (removed from working tree) or the workflow file,
and via manual dispatch. GitHub currently rejects it for this account:
`Actions has been disabled for this user` (HTTP 422) because the account is
flagged. Support ticket **#5164448** was filed via GitHub Support (SMS
verified, email `l41nzxgen1c3@gmail.com`). Once unflagged the workflow will run
unchanged.

## Install on iPhone from Windows (Sideloadly)

1. Drivers: the Apple Devices app from Microsoft Store (MSIX) or desktop iTunes
   provides `usbmuxd` on port 27015; on first launch Apple Devices asks to
   accept its license agreement.
2. Sideloadly: https://sideloadly.io — `Sideloadly.exe` v0.80 installed to
   `%LOCALAPPDATA%\Sideloadly\sideloadly.exe` (winget manifest 0.60.0 has a
   stale hash; the installer is unsigned NSIS; run with `/S` if silent).
   Pass the IPA path as argument to preload it.
3. Connect iPhone by USB, unlock, **Trust This Computer**.
4. Sideloadly: device = `<name> (iOS) <udid> @USB`, enter Apple ID + password,
   Start, enter the 6-digit 2FA code.
5. Free Apple ID signing expires after 7 days — re-run Sideloadly (or use
   AltStore/SideStore rotation / paid Apple Developer Program for 1 year).
   TrollStore installs the unsigned IPA permanently on supported iOS versions.

## Distribution notes

| Route | Works for | Caveat |
|---|---|---|
| Sideloadly + free Apple ID | any iPhone (USB) | 7-day cert, re-sign weekly |
| `development` / `ad-hoc` | registered devices (UDID) | UDID must be added to the portal; profile expires yearly |
| `enterprise` | any device via link | certificate can be revoked by Apple at any time |
| `unsigned` + TrollStore | iOS versions supported by TrollStore | permanent install, no revoke, user needs TrollStore |
| `unsigned` + AltStore/SideStore | any iPhone | user re-signs with own Apple ID, 7-day expiry |

App Store is not a distribution route for this tool. TestFlight is possible for
internal builds only (90-day expiry).

## Security / anti-crack

- `webview.bin` PBWV4 AES-256-GCM encrypted (key derived from license secret,
  delivered by worker after activation, wrapped in device-only Keychain) +
  SHA-256 pinned in Info.plist; no plaintext JS in the app bundle.
- Guard hot-pin from signed remote policy: ECDSA P-256 verify, guard filename
  checked via page.js, guard bytes SHA-256 checked by host, mismatch blocks play
  and reports to `/api/v1/guard-report` (worker logs `guard_changed` + Discord).
- Release builds are optimised + stripped (Xcode default); no debug symbols ship.
- Jailbreak / debugger / Frida / dyld injection / sandbox-escape checks run every
  15 s in release builds (skipped in DEBUG and Simulator).
- Not included: certificate pinning, DeviceCheck/App Attest, native Rust core
  / native packer. The token public key is in Swift, so a determined reverse
  engineer can still patch checks — same tradeoff as Android, but without the
  separate stripped .so layer.

## Known iOS differences vs Android

- Hardware-key hold (`aimHold = key`) is best-effort only — WKWebView can take
  first responder and swallow key events; use `always` / `fire` in practice.
  Mouse button binding is not implemented on iOS.
- WKWebView is WebKit (not Chromium): game performance differs; ESP projection
  math is identical but the render path is CoreGraphics instead of Canvas.
- No intent URL handling (Android `onNewIntent`): app always opens the lobby.
- iOS hwid = SHA-256(identifierForVendor); a key already bound to an Android
  hwid will be rejected with `hwid_mismatch` until re-issued by the server.
- The Safari-like UA is fixed to iPhone form factor; iPad runs the phone UA /
  landscape layout.

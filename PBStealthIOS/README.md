# PBStealthIOS — YORUR5R5 Mobile (iOS)

WKWebView port of the Android app (`PBStealthMobile`). Same injected JS
(`PBStealthMobile/js_src/webview_bridge.js` + `page.js` a.k.a. `webview.bin`),
same pref keys, same feature set: ESP overlay, aim assist, TURBO (fast
reload/swap, no recoil, no spread), license key screen, guard pin gate +
top-left guard status badge + panel toggle, AES-encrypted webview asset.

We only run our own WKWebView host + runtime page scripts; **game files are
never modified**.

## Current build

- Artifact: `dist/PBStealthIOS-unsigned.ipa` (build output, gitignored)
- Latest verified build: commit `63e3814`, Codemagic build #4, 203,842 bytes
  - SHA256: `EB8A016861C64B38E48ABFA45DECBB3ECD4A4D7915A610F4C3F148041EB9D7B3`
  - Note: `obfuscate.mjs` randomizes its string-array transform every run, so
    `webview.bin` and the IPA bytes change on each build even with the same
    source; `sync-webview.mjs` repins `PBWebviewSHA256` automatically.
- Verified on device: iPhone `YoruDekD` iOS 27.2.1 via Sideloadly + free Apple
  ID: app launches (UIScene lifecycle), passes Cloudflare Turnstile, loads the
  game. In-game feature checks (ESP/aim/TURBO/guard badge) are still manual.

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
| `Sources/License.swift` | license server `/api/v1/activate`, hwid = SHA-256(identifierForVendor) |
| `Sources/WebviewCrypto.swift` | AES-256-CBC decrypt (CommonCrypto) with the same KEY/IV as Android |
| `Sources/Prefs.swift`, `I18n.swift` | UserDefaults helpers, th/en strings |
| `Resources/webview.bin` | obfuscated + encrypted JS produced by `PBStealthMobile/scripts/obfuscate.mjs` |
| `Info.plist` | bundle plist, `UIApplicationSceneManifest`, `PBWebviewSHA256` pinned asset hash, landscape only |
| `project.yml` | XcodeGen spec |
| `scripts/sync-webview.mjs` | copies `webview.bin` from the mobile project and repins the hash in `Info.plist` |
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

`build.sh` runs `PBStealthMobile/scripts/obfuscate.mjs` (regenerates
`webview.bin` from `js_src`), `scripts/sync-webview.mjs` (copies asset +
repins hash in Info.plist), `xcodegen generate`, then `xcodebuild`
archive/export.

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
pushed to `PBStealthIOS/`, `PBStealthMobile/js_src/` or the workflow file,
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

- `webview.bin` AES-256-CBC encrypted (same key/iv as Android) + SHA-256 pinned
  in Info.plist; no plaintext JS in the app bundle.
- Release builds are optimised + stripped (Xcode default); no debug symbols ship.
- Jailbreak / debugger / Frida / dyld injection / sandbox-escape checks run every
  15 s in release builds (skipped in DEBUG and Simulator).
- Not included: certificate pinning, DeviceCheck/App Attest, native packer. Key
  is embedded in the binary, so a determined reverse engineer can still recover
  the JS — same tradeoff as Android.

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

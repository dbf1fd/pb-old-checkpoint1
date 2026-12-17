# PBStealthIOS — YORUR5R5 Mobile (iOS)

WKWebView port of the Android app (`PBStealthMobile`). Same injected JS
(`PBStealthMobile/js_src/webview_bridge.js` + `page.js` a.k.a. `webview.bin`),
same pref keys, same feature set: ESP overlay, aim assist, TURBO (fast
reload/swap, no recoil, no spread), license key screen, guard pin gate +
top-left guard status badge + panel toggle, AES-encrypted webview asset.

We only run our own WKWebView host + runtime page scripts; **game files are
never modified**.

## Files

| Path | Role |
|---|---|
| `Sources/AppDelegate.swift` | window lifecycle, landscape lock, idle timer off, playback audio session |
| `Sources/GameViewController.swift` | key screen, WKWebView setup, document-start script injection (bridge shim + decrypted webview.bin), guard badge/gate/block screen, cfg push, gear/panel/scrim, nav allowlist, JS dialogs, hardware-key hold capture |
| `Sources/EspOverlayView.swift` | Swift port of `EspOverlay.kt` — frame parse on a background queue (view-projection + culling + outlier filter) and CoreGraphics ESP draw |
| `Sources/PanelView.swift` | settings panel (ESP / Appearance / Aim / TURBO / License+Language), same pref keys as Android |
| `Sources/ColorPickerVC.swift` | RGB picker |
| `Sources/Integrity.swift` | release-only jailbreak / debugger / Frida / dyld-env / sandbox-escape checks |
| `Sources/License.swift` | license server `/api/v1/activate`, hwid = SHA-256(identifierForVendor) |
| `Sources/WebviewCrypto.swift` | AES-256-CBC decrypt (CommonCrypto) with the same KEY/IV as Android |
| `Sources/Prefs.swift`, `I18n.swift` | UserDefaults helpers, th/en strings |
| `Resources/webview.bin` | obfuscated + encrypted JS produced by `PBStealthMobile/scripts/obfuscate.mjs` |
| `Info.plist` | bundle plist, `PBWebviewSHA256` pinned asset hash |
| `project.yml` | XcodeGen spec |
| `scripts/sync-webview.mjs` | copies `webview.bin` from the mobile project and repins the hash in `Info.plist` |
| `scripts/build.sh` | macOS build/archive/export (`development`, `ad-hoc`, `enterprise`, `unsigned`) |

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

## Build (macOS required)

Prereqs: macOS + Xcode (15+), `brew install xcodegen`, Node 18+, an Apple
Developer account for on-device signing.

```bash
cd PBStealthIOS

# dev build (needs a connected iPhone + team set in Xcode)
TEAM_ID=ABCDE12345 ./scripts/build.sh development

# ad-hoc IPA (register customer device UDIDs in the portal, 100 devices/year)
TEAM_ID=ABCDE12345 ./scripts/build.sh ad-hoc

# enterprise IPA (Apple Developer Enterprise Program)
TEAM_ID=ABCDE12345 ./scripts/build.sh enterprise

# unsigned IPA (TrollStore, or let AltStore/SideStore re-sign with the user's Apple ID)
./scripts/build.sh unsigned
```

`build.sh` runs `PBStealthMobile/scripts/obfuscate.mjs` (regenerates
`webview.bin` from `js_src`), then `scripts/sync-webview.mjs` (copies asset +
repins hash in Info.plist), `xcodegen generate`, and `xcodebuild` archive/export.

Script-only rebuild (no JS change):

```bash
node scripts/sync-webview.mjs
```

## Distribution notes

| Route | Works for | Caveat |
|---|---|---|
| `development` / `ad-hoc` | registered devices (UDID) | UDID must be added to the portal; profile expires yearly |
| `enterprise` | any device via link | certificate can be revoked by Apple at any time |
| `unsigned` + TrollStore | iOS versions supported by TrollStore | permanent install, no revoke, user needs TrollStore |
| `unsigned` + AltStore/SideStore | any iPhone | user re-signs with own Apple ID, 7-day expiry |

App Store is not a distribution route for this tool. TestFlight is possible for
internal builds only (90-day expiry).

## Build without a Mac (GitHub Actions)

`.github/workflows/ios.yml` builds the app on GitHub's macOS runner:

1. Push to the repo, open **Actions -> "iOS unsigned IPA" -> Run workflow**.
2. The job installs node/xcodegen, regenerates `webview.bin` + pin, runs
   `xcodegen generate`, `xcodebuild` (unsigned), packages the IPA and uploads
   artifact **`PBStealthIOS-unsigned-ipa`**.
3. Download the artifact IPA and install via TrollStore, or re-sign with
   AltStore/SideStore using your own Apple ID.

Cost: private repos get 2,000 Actions minutes/month but macOS runners bill at a
10x multiplier (~200 real macOS minutes/month, one build is ~2-4 min); public
repos are effectively free. Alternatives: Codemagic (free 250-500 macOS M2
minutes/month) or Xcode Cloud (25 compute hours/month, needs the $99 Apple
Developer Program).

If GitHub Actions is unavailable (account-level "Actions disabled"), use the
included `codemagic.yaml`: sign in at codemagic.io with GitHub, add this repo,
run the **iOS unsigned IPA** workflow, download the artifact. Free tier gives
~250 macOS M2 minutes/month.

For a signed `ad-hoc` / `development` IPA from CI you need an Apple Developer
account: add the `.p12` certificate, provisioning profile and team ID as repo
secrets and swap the unsigned `xcodebuild` step for `./scripts/build.sh ad-hoc`
with a keychain setup step.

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
- iOS build cannot be compiled or tested on Windows — the Swift sources were
  written by porting the Kotlin app and have not been compiled yet.

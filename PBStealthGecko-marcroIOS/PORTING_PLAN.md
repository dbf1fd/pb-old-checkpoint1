# PBStealthGecko-marcroIOS — port plan & status

Port of the Android ASSIST-only client `PBStealthGecko-marcro` (v0.3.24) to iOS WKWebView, based on the existing
`PBStealthIOS` WKWebView port and its Gecko-payload bridge (`scripts/gecko-prelude.js` + `gecko-epilogue.js`).
Zero-payload: the runtime JS is fetched from the license server (`platform=ios_macro`) and AES-256-GCM decrypted in RAM.

## Phase 1 — DONE (scaffold + zero-payload backend)

- Folder `PBStealthGecko-marcroIOS/`:
  - `project.yml` target/product `PBStealthGecko-marcroIOS`, version `0.8.20` build `3` (guard `min_app` satisfied; 2026-12-25 slotCore/lockdown/FPS-unlock source update), bundle id `com.yorur.pbstealthgecko.marcro`, Swift 5, iOS 15+, WebKit/CryptoKit/AVFoundation/Security/AuthenticationServices.
  - `Info.plist` display name `YORUR5R5 Marcros` (UIScene lifecycle kept).
  - `Sources/AssetVault.swift` — zero-payload loader; payload request now posts **`platform: "ios_macro"`**; decrypt stays PBVAULT1 AES-256-GCM (`cert/salt yorur-pbgecko-ios-vault-2026`, AAD `pbgecko:ios:v1`) in RAM, no disk fallback.
  - `scripts/pack-ios-payload.mjs` — packages **marcros payload** (`../../discoard/payload-macro/src-readable/background.js`) with WKWebView prelude/epilogue, obfuscates, encrypts → `build/ios-payload.dat`. Validated pack: `99,774 B`, SHA-256 `F07AFAD68048866C6317AA9241BF0E65139404068D343C67AD51CA9D8CEA197B`.
  - `scripts/gecko-prelude.js`, `scripts/gecko-epilogue.js`, `scripts/ios-poll-patch.mjs` — WKWebView adaptation of Gecko extension bridge (`browser.runtime`, `browser.scripting`, `window.__pbGeckoBridge`, guard preload importmap, vsync poll stub).
  - `scripts/build.sh` — no longer calls legacy `sync-webview.mjs`; zero-payload build only (xcodegen + xcodebuild).
- Cloudflare Worker: platform validation now accepts **`ios_macro`** in `POST /api/v1/payload` and `PUT /api/admin/payload` (deployed Worker version `6949b0ca-ed63-4853-a9db-ca6b1986ce5d`).
- KV: `payload:ios_macro:latest` uploaded (`ios-payload.dat` SHA-256 `F07AFAD68048866C6317AA9241BF0E65139404068D343C67AD51CA9D8CEA197B`). APK/IPA stays zero-payload (`Resources/` has no JS runtime).

## Phase 2 — DONE (UI/contract port; verify on macOS)

Copied `Sources/*` are currently the PBStealthIOS v1.8.2 sources (ESP/AIM/TURBO legacy UI + gecko bridge). Need:

1. `Sources/PanelView.swift`
   - Tabs: remove ESP/AIM/TURBO indices; use `ASSIST`, `DISPLAY`, `BUTTONS`, `INFO` (re-index 0..3 in `renderTab`).
   - Remove `renderEsp()`, `renderAim()`, `renderTurbo()`, `BodyMapView`/aim-bone UI references if unused.
   - ASSIST: toggles FIRE, Q-SCOPE, NORECOIL, TRIG; gun dropdown (primary/secondary); `fireGunDelayMs` slider; NORECOIL ms1/ms2/ms3 sliders (1-500/1-500/1-2000) + numeric input; NORECOIL profiles (select/add/rename/delete via `Prefs` JSON).
   - DISPLAY: only crosshair toggle (use Prefs `drawCrosshair`).
   - BUTTONS: size/alpha/arrange for FIRE/Q-SCOPE/NORECOIL/TRIG.
   - INFO: panel colour/size/opacity, key status/expiry/reset.
2. `Sources/GameViewController.swift`
   - Keep WKWebView setup, key gate, `AssetVault.loadFromRemote`, guard preload/policy gate (`guardok`), web bridge, Integrity.
   - Replace legacy floating buttons `btnAim/btnSwap/btnTrig` with `btnFire/btnScope/btnNoRecoil/btnTrig`; labels FIRE/Q-SCOPE/NORECOIL/TRIG; hold/tap (<260 ms) state; pref keys `floatFire*`, `floatScope*`, `floatNoRecoil*`, `floatTrig*`.
   - `sendGeckoCtrl`: emit marcros contract (`fireOn`, `fireOnce`, `fireSwap`, `fireGun`, `fireGunDelayMs`, `scopeOn`, `scopeOnce`, `scopeOff`, `triggerOn`, `trigger`, `noRecoilOn`, `noRecoilOnce`, `nrMs1`, `nrMs2`, `nrMs3`, disabled legacy flags, `block:""`), gated by `resumed/foreground` + `guardPassed`.
   - Handle `ctrl` callback messages (`onceDone`, `nrOnceDone`) to clear tap one-shot flags; 3.5 s fallback timer.
   - Q-SCOPE re-aim must follow payload logic (no extra native changes); `scopeOff` pulse handled by payload.
   - Remove legacy `sendGeckoAimOnly`, old aim/turbo cfg keys, legacy `PB_BRIDGE` path if gecko-only; keep guard preload/evaluate script injection using `AssetVault.cachedRuntime`.
3. `Sources/EspOverlayView.swift`
   - Reduce to crosshair-only overlay (center crosshair drawn when `drawCrosshair`); drop ESP frame parse/draw. Keep API stubs used by GameViewController (`update`/`clear`).
4. `Sources/Prefs.swift` / `I18n.swift`
   - Add keys: `fireSwapOn`, `scopeOn`, `noRecoilOn`, `triggerOn`, `fireGunDelayMs`, `noRecoilMs1/2/3`, `noRecoilProfiles`, `noRecoilProfileIndex`, `drawCrosshair`, `showPanelIcon`, `panelColor/Size/Opacity`; remove ESP/Aim/Turbo defaults.
5. `project.yml` / build
   - Xcode build only on macOS (`xcodegen` + `scripts/build.sh unsigned` → `dist/PBStealthGecko-marcroIOS-unsigned.ipa`); cannot compile Swift on Windows.
   - Verify on device: license/asset fetch `ios_macro`, guard preload, FIRE/Q-SCOPE/NORECOIL/TRIG hold/tap, crosshair, profiles, numeric input.

## Payload notes / bridge differences

- Markcros payload source is WebExtension-style `background.js` (`browser.scripting.executeScript`, `browser.runtime.onMessage`) + `ctrlStep`/`noRecoil` etc. On iOS there is no WebExtension and no `webRequestBlocking`; `gecko-prelude.js` provides shim `browser.*` and `window.__pbGeckoBridge`; `gecko-epilogue.js` patches guard script via importmap from `window.__pbGuardPreload` (GameViewController fetches guard file + SHA from policy before injecting).
- Same payload `ctrlStep` is used; iOS must publish the marcros contract listed above (Android already does).
- Legacy AIM/TURBO/probe code remains dormant inside marcros payload (forced off/ignored); iOS overlay must not depend on frames.
- Do not bundle `ios-payload.dat` in IPA; keep `build/` out of git.

## Guard auto-update (2026-12-23)

- Auto guard path is wired end-to-end: `GuardPolicy.refreshSync()` on activation + every 5 min → `GET /api/v1/guard-policy` (ECDSA P-256 verified) → `guard_policy` message to WKWebView (`GameViewController.swift:1230-1234`) → `window.__pbGuardPreload` + `gecko-epilogue.js` importmap patch.
- Known blocker fixed (2026-12-23): `project.yml` `MARKETING_VERSION` bumped from `0.3.24` to `0.8.19` (`CURRENT_PROJECT_VERSION` `2`) so `GuardPolicy.swift:106` accepts live policy `pb-guard-BpWSZSDd.js` / SHA `ac484ab6c57dd57ddd6bd888d54b957c406ead7e744bbc7ea3a29a5081599e10` (`min_app: 0.8.19`). Fallback pin `pb-guard-hF8O43YM.js` / `aeddb0e...` remains only as default.
- If server `min_app` rises again, bump `MARKETING_VERSION` or align `GuardPolicy.swift` with Android `GuardPolicyClient` (do not enforce version). Payload (`ios_macro`) and Worker need no change.
- `scripts/build.sh` cleaned to zero-payload build only (removed calls to missing legacy `obfuscate.mjs` / `sync-webview.mjs`).

## Zero-payload publish commands

```powershell
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko-marcroIOS
node scripts\pack-ios-payload.mjs
cd C:\Users\YoruDekD\Documents\discoard\license-server\live-download
npx wrangler deploy   # worker accepts android_macro + ios_macro
npx wrangler kv key put "payload:ios_macro:latest" --path C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko-marcroIOS\build\ios-payload.dat --binding EMERGENCY_KV --remote
```

After upload, iOS app force-restart re-fetches payload after license activation.

## Port addendum (2026-12-24, parity with Android)

- `Sources/Prefs.swift` / `PanelView.swift`: new UserDefaults key **`allowScrollWhileAssist`** (default `true` = scrolling allowed), ASSIST tab toggle labeled "เลื่อนหน้าจอได้ขณะใช้ปุ่มช่วย" / "Allow scrolling while assist button is active".
- `Sources/FloatingControlView.swift`: `scrollPassthrough`, `onHoldCancel`, `onForwardTouch`; drag beyond 8 pt touch slop on FIRE/Q-SCOPE/NORECOIL/TRIG **keeps the hold active** (parity with Android v0.3.34) and forwards `start`/`move`/`end`/`cancel` at superview coordinates. On drag release the hold is cleared via `onHoldCancel` (no <260 ms tap/one-shot). Edit mode unchanged.
- `Sources/GameViewController.swift`: `forwardFabTouch(_:_:)` injects a `PointerEvent` + `TouchEvent` sequence into the WKWebView (pointerId 3883; phases start/move/end/cancel → pointerdown/pointermove/pointerup/pointercancel). The element hit at drag start is cached in `window.__pbFabFwd.target` and reused for every move/up/cancel (emulates pointer capture for the game's `.pb-touch-look` surface, which relies on pointer events and `setPointerCapture`). WKWebView has no native synthetic-UITouch dispatch path, so the page must react to DOM pointer/touch events; synthetic events cannot trigger native WKWebView scrolling, but the game rotates the camera in JS from pointermove deltas. If `new Touch()` / `TouchEvent` fails, the script falls back to scrolling the nearest scrollable ancestor (or `document.scrollingElement`) by the drag delta. `onHoldCancel` maps to `onFabCancel(_:)`; `refreshFloatButtons()` applies the pref to all four buttons.
- Removed the top-left guard/status badge entirely: `guardBadge` property + label creation in `enterGame`, all `guardBadge` text/visibility updates, `refreshGuardBadge()`, `showGuard` pref usage and I18n key `showGuard`. `updateGuardStatus` still sets `panel.guardStatusText` (INFO row) and redraws the overlay.
- Not compiled on Windows (no Swift toolchain) — static review only; build on macOS with `xcodegen generate` / `scripts/build.sh`.

## Phase 2 implementation notes
- PanelView tabs reduced to ASSIST / DISPLAY / BUTTONS / INFO; old ESP/AIM/TURBO render functions removed.
- GameViewController floating buttons: FIRE / Q-SCOPE / NORECOIL / TRIG with hold + tap (<260 ms) one-shot, ctrl_config marcros contract, ctrl onceDone/nrOnceDone handling, scopeOff pulse.
- EspOverlayView reduced to crosshair only (reads drawCrosshair).
- Removed BodyMapView.swift. Legacy dead fallback methods (geckoAimMsg/sendGeckoAimOnly/sendCfg legacy) remain unreachable when geckoMode=true; data/poll config no longer sent.
- DONE: numeric input alert on every slider value button + NORECOIL profile CRUD (dropdown/add/rename/delete, JSON in UserDefaults key noRecoilProfiles, index noRecoilProfileIndex) in PanelView; profile auto-saves current ms1/2/3 on slider commit.

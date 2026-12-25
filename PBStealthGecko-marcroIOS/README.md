# PBStealthGecko-marcroIOS

> **Update (2026-12-25): v0.8.20 build 3** — prefix-agnostic `slotCore-*` guard + signed auto policy (`GuardPolicy` default pin `slotCore-BR0xPf0R.js` / `af9999de...60ee9`, generic `^[A-Za-z0-9_-]+\.js$`; prelude `scanGuard` uses active policy file; `blockGuardUpdate` generic + refresh/reload), **lockdown** 60s heartbeat + key-screen kick with server message + payload HTTP 423 message + `client/app_version` in payload request, platform `ios_macro` in activate/heartbeat/guard-report/payload (worker logs/live/admin read request platform), and **unlock FPS beyond vsync/display Hz** via timer-driven bound `requestAnimationFrame` in payload + `CADisableMinimumFrameDurationOnPhone` + `FpsUnlocker.swift` + DISPLAY toggle `unlockFps` (default ON). Payload `payload:ios_macro:latest` = 102,200 B SHA-256 `d0eb8450c83d5b75b6f59eb2353fe045ad3c1374d7e5c38c9d994dc89d721d09` (read-back verified). **Swift source changed → rebuild IPA on macOS/Xcode.**

iOS zero-payload port scaffold of the ASSIST-only `PBStealthGecko-marcro` (v0.3.24).

- Bundle id `com.yorur.pbstealthgecko.marcro`, display `YORUR5R5 Marcros`, app version `0.8.20` build `3` (guard policy `min_app` 0.8.19 satisfied).
- Runtime is **not bundled**: `Sources/AssetVault.swift` fetches `POST /api/v1/payload` with `platform: "ios_macro"`, verifies `X-Payload-Sha256`, AES-256-GCM decrypts in RAM.
- Payload packer: `scripts/pack-ios-payload.mjs` combines the marcros payload (`../../discoard/payload-macro/src-readable/background.js`) with WKWebView bridge prelude/epilogue and writes `build/ios-payload.dat` (not for git/IPA; upload to KV `payload:ios_macro:latest`).
- KV `payload:ios_macro:latest` uploaded; Worker platform validation includes `ios_macro`.

**Status: Phase 1 + Phase 2 UI port applied** — panel tabs are ASSIST / DISPLAY (crosshair) / BUTTONS / INFO; floating buttons are FIRE / Q-SCOPE / NORECOIL / TRIG (hold + tap-one-shot); overlay is crosshair-only; `GameViewController` sends the marcros `ctrl_config` contract. Not compiled on macOS yet (Windows workspace); verify with XcodeGen/build.sh on macOS before shipping. Numeric entry dialogs + NORECOIL profile CRUD are included on iOS too.

## Guard / auto-update status (2026-12-23)

- **Auto guard connected:** `GameViewController` calls `GuardPolicy.refreshSync()` on activation and every 5 minutes (`Sources/GameViewController.swift:381,1274`), sends `guard_policy` into the WKWebView payload (`:1230-1234`), and patches the guard via `window.__pbGuardPreload` + `scripts/gecko-epilogue.js`.
- **Resolved (2026-12-23):** `project.yml` was bumped to `MARKETING_VERSION: "0.8.19"` / `CURRENT_PROJECT_VERSION: "2"`, so live policy `min_app: 0.8.19` is now accepted by `GuardPolicy.swift:106`. The old default pin `pb-guard-hF8O43YM.js` (`GuardPolicy.swift:12-13`) is now only a fallback; after `refreshSync()` the active pin is `pb-guard-BpWSZSDd.js` / SHA `ac484ab6c57dd57ddd6bd888d54b957c406ead7e744bbc7ea3a29a5081599e10`.
- If `min_app` is raised again, bump `MARKETING_VERSION` in `project.yml` or relax the version check in `GuardPolicy.swift` to match Android `GuardPolicyClient`. `PBStealthIOS` pro is `1.8.2`.

## Changes (2026-12-24, ported from Android `PBStealthGecko-marcro`)

- **`allowScrollWhileAssist`** (Prefs key in `UserDefaults`, default **ON** = scrolling allowed) — ASSIST tab toggle "เลื่อนหน้าจอได้ขณะใช้ปุ่มช่วย" / "Allow scrolling while assist button is active". When ON, dragging from FIRE/Q-SCOPE/NORECOIL/TRIG past touch slop (8 pt) keeps the hold active and forwards the touch stream into the WKWebView at the gesture coordinates so the page scrolls — `pointerdown`/`pointermove`/`pointerup`/`pointercancel` always, plus `touchstart`/`touchmove`/`touchend`/`touchcancel` when the `Touch` constructor works; if `Touch` cannot be constructed the injected script falls back to nudging the nearest scrollable ancestor (or `document.scrollingElement`) by the drag delta; when OFF the button swallows the gesture (previous behavior). Implemented in `Sources/FloatingControlView.swift` (`scrollPassthrough`, `onScrollStart`, `onForwardTouch`), `Sources/GameViewController.swift` (`forwardFabTouch`, `onFabCancel`, `refreshFloatButtons`), `Sources/PanelView.swift` (toggle).
- **Removed the top-left "Shield:" status badge** (`guardBadge` `PaddedLabel` in `GameViewController`, pref `showGuard`, I18n key `showGuard`). Guard gate/policy and the INFO tab "System / Version" row are unchanged; nothing is drawn on the left edge of the overlay anymore.

## Handoff (2026-12-24)

- แก้ version เป็น `0.8.19` build `2` ใน `project.yml` แล้วเพื่อให้ผ่าน guard policy `min_app: 0.8.19`; ต้อง build/sign IPA บน macOS (`xcodegen generate` หรือ `./scripts/build.sh unsigned`) และทดสอบ guard บนอุปกรณ์จริง
- ดูสถานะรวมทุกระบบใน `../docs/HANDOFF_2026-12-24.md`

See `PORTING_PLAN.md` for file-by-file tasks, contract, zero-payload publish commands and test checklist.

## Discord OAuth overlay (2026-12-24)

- Same fix as `PBStealthIOS`: `Sources/GameViewController.swift` replaces `ASWebAuthenticationSession` (iOS 17.4+ `.https` callback, error ignored) with an in-app overlay `WKWebView` (`safariUA()`, default data store). `discord.com`/`discordapp.com` main-frame navigation opens the overlay; callback `https://shootingpoint.xyz/?state=..&code|error=..` closes it and loads the URL in the main game WebView (game `sessionStorage["pb.discord.state"]` preserved). Overlay has a `✕ ปิด / Close` button and allows https navigation. Not compiled on macOS; version unchanged (`0.8.19` / build `2`).

## Old-iOS black screen fix (2026-12-24)

- `Resources/ios-polyfills.js` is injected as the first document-start WKUserScript in `GameViewController.buildGame()` (before guard preload / bridge runtime): `DecompressionStream("deflate")` (iOS 16.4+), `structuredClone` / `.at()` / `Object.hasOwn` (iOS 15.4+), `findLast*`, `replaceAll`, `Promise.any`, `queueMicrotask`, `crypto.randomUUID`. Game room/match boot calls `new DecompressionStream("deflate")`; missing on old iOS -> black screen after entering game. Same fix as `PBStealthIOS`. Not compiled/tested on device.

# PBStealthGecko-marcroIOS

iOS zero-payload port scaffold of the ASSIST-only `PBStealthGecko-marcro` (v0.3.24).

- Bundle id `com.yorur.pbstealthgecko.marcro`, display `YORUR5R5 Marcros`, app version `0.8.19` build `2` (Android source parity `0.3.24`; version raised to satisfy guard policy `min_app`).
- Runtime is **not bundled**: `Sources/AssetVault.swift` fetches `POST /api/v1/payload` with `platform: "ios_macro"`, verifies `X-Payload-Sha256`, AES-256-GCM decrypts in RAM.
- Payload packer: `scripts/pack-ios-payload.mjs` combines the marcros payload (`../../discoard/payload-macro/src-readable/background.js`) with WKWebView bridge prelude/epilogue and writes `build/ios-payload.dat` (not for git/IPA; upload to KV `payload:ios_macro:latest`).
- KV `payload:ios_macro:latest` uploaded; Worker platform validation includes `ios_macro`.

**Status: Phase 1 + Phase 2 UI port applied** — panel tabs are ASSIST / DISPLAY (crosshair) / BUTTONS / INFO; floating buttons are FIRE / Q-SCOPE / NORECOIL / TRIG (hold + tap-one-shot); overlay is crosshair-only; `GameViewController` sends the marcros `ctrl_config` contract. Not compiled on macOS yet (Windows workspace); verify with XcodeGen/build.sh on macOS before shipping. Numeric entry dialogs + NORECOIL profile CRUD are included on iOS too.

## Guard / auto-update status (2026-12-23)

- **Auto guard connected:** `GameViewController` calls `GuardPolicy.refreshSync()` on activation and every 5 minutes (`Sources/GameViewController.swift:381,1274`), sends `guard_policy` into the WKWebView payload (`:1230-1234`), and patches the guard via `window.__pbGuardPreload` + `scripts/gecko-epilogue.js`.
- **Resolved (2026-12-23):** `project.yml` was bumped to `MARKETING_VERSION: "0.8.19"` / `CURRENT_PROJECT_VERSION: "2"`, so live policy `min_app: 0.8.19` is now accepted by `GuardPolicy.swift:106`. The old default pin `pb-guard-hF8O43YM.js` (`GuardPolicy.swift:12-13`) is now only a fallback; after `refreshSync()` the active pin is `pb-guard-BpWSZSDd.js` / SHA `ac484ab6c57dd57ddd6bd888d54b957c406ead7e744bbc7ea3a29a5081599e10`.
- If `min_app` is raised again, bump `MARKETING_VERSION` in `project.yml` or relax the version check in `GuardPolicy.swift` to match Android `GuardPolicyClient`. `PBStealthIOS` pro is `1.8.2`.

See `PORTING_PLAN.md` for file-by-file tasks, contract, zero-payload publish commands and test checklist.

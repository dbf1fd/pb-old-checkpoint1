# PBStealthGecko-marcroIOS

iOS zero-payload port scaffold of the ASSIST-only `PBStealthGecko-marcro` (v0.3.24).

- Bundle id `com.yorur.pbstealthgecko.marcro`, display `YORUR5R5 Marcros`, version `0.3.24` build `1`.
- Runtime is **not bundled**: `Sources/AssetVault.swift` fetches `POST /api/v1/payload` with `platform: "ios_macro"`, verifies `X-Payload-Sha256`, AES-256-GCM decrypts in RAM.
- Payload packer: `scripts/pack-ios-payload.mjs` combines the marcros payload (`../../discoard/payload-macro/src-readable/background.js`) with WKWebView bridge prelude/epilogue and writes `build/ios-payload.dat` (not for git/IPA; upload to KV `payload:ios_macro:latest`).
- KV `payload:ios_macro:latest` uploaded; Worker platform validation includes `ios_macro`.

**Status: Phase 1 + Phase 2 UI port applied** — panel tabs are ASSIST / DISPLAY (crosshair) / BUTTONS / INFO; floating buttons are FIRE / Q-SCOPE / NORECOIL / TRIG (hold + tap-one-shot); overlay is crosshair-only; `GameViewController` sends the marcros `ctrl_config` contract. Not compiled on macOS yet (Windows workspace); verify with XcodeGen/build.sh on macOS before shipping. Numeric entry dialogs + NORECOIL profile CRUD are included on iOS too.

See `PORTING_PLAN.md` for file-by-file tasks, contract, zero-payload publish commands and test checklist.

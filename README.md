# PB-old

Reverse-engineering workspace for the shootingpoint.xyz web client and the
external `PBStealth` tool.

## Layout

- `dump/` — static RE evidence: readable guard source, string table, bundle dump,
  protocol notes (`GUARD-ANALYSIS.md`, `GUARD-PROTOCOL.md`, `WS-FRAMING.md`).
- `PBStealth/` — the tool (C# / .NET 8 / WinForms):
  - `Cdp.cs` — raw CDP client (no domain enable)
  - `GuardPatcher.cs` — Fetch response rewrite (host flag + `__pb.*` allowlist)
  - `WindowMap.cs` — browser render-widget screen rect for the overlay
  - `Probe.cs` — state read + angular `addLook` aim
  - `Overlay.cs` / `SettingsForm.cs` / `Program.cs` / `BuiltinEsp.cs`
  - `plugins/` — DLL plugin contract (`PBStealth.Api.IPlugin`) + example
- `PBStealthGecko/` — Android APK on GeckoView 162 (current: v0.3.1 build 9). See `PBStealthGecko/README.md`.
- `PBStealthLite/` — Android GeckoView 162 host for the license-gated, zero-payload `PBMB THAILAND v1.1.3` build (remote `android-fulloption` payload, weighted HWID device profiles V3, license gate, native ESP overlay, macros, in-app update). See `PBStealthLite/README.md`.
- `PBStealthLiteMouse/` — separate Android build `PBMB THAILAND MOUSE v1.1.3` (`com.yorur.pbstealthlite.mouse`) for external mouse/keyboard: payload `touch=0` desktop controls, game `pbPointer` virtual pointer lock bridged through payload/content script, native GeckoView `requestPointerCapture` + hidden pointer icon. See `PBStealthLiteMouse/README.md`.
- `PBStealthIOS/` — iOS port of the tool.
- `ROGMacroGecko/` — Android All-in-One ShootingPoint macro app on GeckoView 162 (`com.yorur.rogmacrogecko`, `INTERNET`-only 1-click install, Zero-Payload RAM-Only `InMemoryDexClassLoader`, 4-tab Studio matching iOS, 5-style Crosshair, Anti-Ban Clear Browser). Live on R2 `downloads/YORUR5R5-ShootingPoint-Macro-v1.0.0.apk` (`download_links id=387`).
- `ROGMacroOverlay/` — Android External Overlay macro app (`com.yorur.rogmacro`, works over any app/game, multi-app picker with icons, Wireless Debugging Android 11+ dialog + TH/EN/ID guide, Zero-Payload RAM-Only).
- `ROGMacroIOS/` — iOS Clean External WKWebView + Native `UITouch` macro app (zero JS injection, TH/EN/ID, 5-style Crosshair, Zero-Payload R2 `payloads/ios-macro-ext/latest.json`). See `ROGMacroIOS/DOCS_FPS_AND_ANTICHEAT.md`.
- `serverlicens+discoard/` — Cloudflare Workers license server (`pb-license-server`), D1/Supabase dual-write, Admin/Reseller consoles, Discord Bot, and R2 payload/download delivery.
- `PROJECT_STATUS_AND_ARCHITECTURE.md` — Master status, R2/D1 inventory, keystore, and build commands (updated 2026-12-29).
- `docs/obsidian-vault/` — Obsidian vault notes (architecture, modules, platforms, build status).
- `site/`, `*.js` (root) — older in-page extension prototype (kept for reference).

Latest Android build (2026-12-29): `PBStealthLite/app/build/outputs/apk/release/app-release.apk` (real Android phones, ARM, `173,130,700 B`, SHA-256 `9c6ae7d2793b9bac53f83b6b0d8be0cca82b3c4c041466f285018b0683124304`, live on R2 `pb-launchers/downloads/PBMB-THAILAND-v1.1.3-android.apk` — includes `FIRE`-bound `aimHold`, `unlockFps=false` default, `slotCore-TcKBNRmS.js` fallback). Emulator build (2026-12-27): `PBStealthLite/dist/PBMB-THAILAND-v1.1.3-emu.apk` (ARM + x86_64, `255,725,071 B`, SHA-256 `948dacea68b323cf938c3345edc744094086a042d5df2c83bfb8c1217b211bc6`). Details/build steps in `PBStealthLite/README.md` and `PBStealthLiteMouse/README.md`.

Previous Android build (2026-12-21, build 9): `PBStealthGecko/dist/PBStealthGecko-v0.3.1.apk` (mobile ARM, versionCode 30) and `PBStealthGecko/dist/PBStealthGecko-v0.3.1-emu.apk` (ARM + x86_64 emulator test, versionCode 31). Local copies in this folder; APKs are excluded from git.

## Build / run

```powershell
cd PBStealth
.\build.ps1
.\bin\Release\net8.0-windows\PBStealth.exe
```

See `PBStealth/README.md` and `PBStealth/REPORT.md`.

## Checkpoints

- `checkpoint-1` — initial tool + guard analysis.

```powershell
# new checkpoint
git add -A
git commit -m "checkpoint N: <summary>"
git tag checkpoint-N

# inspect
git log --oneline --decorate
git tag
```

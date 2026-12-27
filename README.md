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
- `docs/obsidian-vault/` — Obsidian vault notes (architecture, modules, platforms, build status).
- `site/`, `*.js` (root) — older in-page extension prototype (kept for reference).

Latest Android build (2026-12-27): `PBStealthLite/dist/PBMB-THAILAND-v1.1.3-android.apk` (real Android phones, ARM, versionCode 6, 173,130,760 B, SHA-256 `e6b9d56ccd870fcdc21dd193c6e577af6cf799218cdb7cfb84a852f4c07ed17b`) and `PBStealthLite/dist/PBMB-THAILAND-v1.1.3-emu.apk` (BlueStacks/emulator, ARM + x86_64, versionCode 6, 255,725,071 B, SHA-256 `948dacea68b323cf938c3345edc744094086a042d5df2c83bfb8c1217b211bc6`). Both load the live V3 payload from KV (157,790 B, SHA-256 `09ac4a2abef3db429bb7f0ed7a05e8ca45c4201e427e782709529275881ad22a`, includes the `mouseMode` branch for `PBStealthLiteMouse` and the FPS smoothness/cancel fix); details/build steps in `PBStealthLite/README.md` and `PBStealthLiteMouse/README.md`.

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

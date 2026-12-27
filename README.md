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
- `PBStealthLite/` — Android GeckoView 162 host for the license-gated, zero-payload `PBMB THAILAND v1.1.1` build (remote `android-fulloption` payload, weighted HWID device profiles V3, license gate, native ESP overlay, macros). See `PBStealthLite/README.md`.
- `PBStealthIOS/` — iOS port of the tool.
- `docs/obsidian-vault/` — Obsidian vault notes (architecture, modules, platforms, build status).
- `site/`, `*.js` (root) — older in-page extension prototype (kept for reference).

Latest Android build (2026-12-27): `PBStealthLite/dist/PBMB-THAILAND-v1.1.1-android.apk` (real Android phones, ARM, versionCode 3, 173,126,160 B, SHA-256 `59e8985957cf7cadd3e7c9e4c0a2fda09c88d062a5671c74c39440c8051d1fb5`) and `PBStealthLite/dist/PBMB-THAILAND-v1.1.1-emu.apk` (BlueStacks/emulator, ARM + x86_64, versionCode 4, 255,720,471 B, SHA-256 `3c4c97b7c312055c864f2510068a00bd5bb825f12c68ccf6cac59aea5012e0be`). Both load the live V3 payload from KV (151,242 B, SHA-256 `9aca970e89bc87c3c485b8fa65101a72df2bc9215001e70317f6781da5130e75`); details/build steps in `PBStealthLite/README.md`.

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

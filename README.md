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
- `PBStealthIOS/` — iOS port of the tool.
- `docs/obsidian-vault/` — Obsidian vault notes (architecture, modules, platforms, build status).
- `site/`, `*.js` (root) — older in-page extension prototype (kept for reference).

Latest Android build (2026-12-21, build 9): `PBStealthGecko/dist/PBStealthGecko-v0.3.1.apk` (mobile ARM, versionCode 30) and `PBStealthGecko/dist/PBStealthGecko-v0.3.1-emu.apk` (ARM + x86_64 emulator test, versionCode 31). Local copies in this folder; APKs are excluded from git.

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

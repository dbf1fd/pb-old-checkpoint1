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
- `site/`, `*.js` (root) — older in-page extension prototype (kept for reference).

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

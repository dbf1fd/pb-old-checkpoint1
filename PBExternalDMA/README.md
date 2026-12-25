# PBExternalDMA

Standalone external DMA project inside `PB-old-checkpoint1`, with two flows:

- **ESP only (human aim)** — `config.esp-only.json` / `run-esp-only.cmd`
  - DMA reads the browser process memory through MemProcFS `vmm.dll` (FPGA/DMA device).
  - Draws an external click-through overlay (boxes, HP bars, names, distance, crosshair).
  - Does NOT send any mouse/keyboard input to the game. Human plays manually.
- **ESP + aimbot/triggerbot** — `config.aimbot-trigger.json` / `run-aimbot-trigger.cmd`
  - Same DMA ESP plus external `SendInput` mouse movement (hold `AimKey`, default RButton)
    and triggerbot (hold `TriggerKey`, default Shift).
  - Server-side behavioral detection risk is higher than ESP-only; not 0% ban.

## Startup flow

1. Loads config (falls back to the config beside the exe if CWD differs).
2. Launches Chrome/Brave/Edge with a persistent profile to `gameUrl`
   (`launchBrowser: true`, `browserPath` empty = auto-detect, `profileDir` empty =
   `%LOCALAPPDATA%\RuntimeCache\external-profile`). Closing that browser closes the app.
3. Opens the DMA reader (`vmm.dll`) and attaches to the browser PID.
4. Runs the overlay engine. If vmm.dll/DMA or offsets are missing, the overlay
   still opens and draws the error/status text top-left on screen (and console pauses
   on exit) instead of silently closing.

## Requirements

- Windows 10/11 x64, .NET 8 Desktop Runtime (x64) — framework-dependent build.
- **MemProcFS** `vmm.dll` (x64) placed beside `dist\PBExternalDMA.exe` or in PATH.
- DMA hardware (PCILeech/FPGA) or another MemProcFS-supported device.
- `dmaArgs` in config passed to `VMMDLL_Initialize`; default `["-device", "fpga"]`.
  For a second-PC/remote setup use your MemProcFS device string.
- Browser running; target process name defaults to `chrome.exe`. If DMA
  `VMMDLL_PidGetFromName` picks the wrong process, set `pid` in config.

## Build

```powershell
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBExternalDMA
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

The output is `dist\PBExternalDMA.exe`. Put `vmm.dll` next to it.

## Demo (no DMA hardware needed)

```powershell
dist\PBExternalDMA.exe --config config.esp-only.json --demo
```

Shows the overlay with 3 moving synthetic boxes to verify rendering, WDA capture
exclusion, click-through and hotkeys (F8 hide/show overlay, End exit).

## HOTKEYS

- `F8` — toggle overlay visibility
- `F9` — toggle assist input (aimbot/triggerbot) on/off (assist mode)
- `End` — exit the app

## Config / offsets (IMPORTANT)

This project has the real DMA read path and a real pointer-chain/signature
resolver, but **the browser/game-specific offsets are NOT included** because the
game is a browser (WebGL/JS heap); offsets depend on browser build, renderer
process and game bundle. You must fill them in config:

- `moduleName`, `moduleBase`/`moduleSize` (0 = resolve locally from the process),
  optional `baseSignature` (hex with `??` wildcards) + `signatureScanOffset`,
  `signatureScanSize`, `baseSigOffset`.
- `baseChain`: pointer chain from module base/signature match. Each step reads a
  u64 pointer at current address and adds the configured offset. `[]` = use the
  address itself.
- `entityListAddress` (or `entityListOffset` from base) + `entityListChain`:
  final address is either an array of entity pointers (`entityListIsPointerArray: true`)
  or an inline array of entity structs with `entity.stride`.
- `entity.*Offset`: structure offsets for x/y/z (float), health (float,
  0..MaxHealth), team (int32), optional valid flag, optional name UTF-8.
- `viewMatrix` + `projectionMatrix` (or single combined view-projection with
  `separateProjection: false`): glMatrix 4x4 float column-major matrices. Use
  `*Address` + `*Chain` (or `*Offset` from base).
- `localPos*": optional local player xyz for distance/maxDistance filtering.
- `viewportX/Y/Width/Height`: overlay projection rectangle; 0 = primary screen.
- JSON is decimal only (no hex literal); e.g. `32` = `0x20`.

Status log line `status: ok N/M` or an error string tells you which stage failed
(base, matrix, entity list).

## Honest limits

- DMA hides the read from the in-page JS guard and avoids `OpenProcess` handles,
  but **cannot guarantee zero ban**: server-side behavior analytics (aim snap,
  recoil, trigger timing) and human/admin checks (process list, files, hardware,
  configs) still apply.
- ESP-only with human aim has the lowest risk; aimbot/triggerbot is detected by
  behavior if used naturally-obviously.
- Reverse-engineering browser/JS heap offsets is substantial work; without valid
  offsets the app logs a clear error and draws nothing (demo mode still verifies
  the overlay path).
- The overlay window is click-through, hidden from taskbar/Alt+Tab and applies
  `WDA_EXCLUDEFROMCAPTURE` when `hideFromCapture` is true (Win10 2004+).

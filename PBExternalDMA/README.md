# PBExternalDMA

Standalone external project inside `PB-old-checkpoint1` with two flows:

- **ESP only (human aim)** — `config.esp-only.json` / `run-esp-only.cmd`
- **ESP + aimbot/triggerbot** — `config.aimbot-trigger.json` / `run-aimbot-trigger.cmd`

The app launches the game browser, then reads the browser memory from OUTSIDE the
game process (no game file modification, no JS injection, no CDP). Two memory backends:

- `backend: "memory"` (**default, no hardware needed**) — Win32 `ReadProcessMemory`
  on the browser PID (read-only handle). Run as Administrator if OpenProcess is denied.
- `backend: "dma"` — MemProcFS `vmm.dll` + FPGA/DMA hardware (optional).

## Startup flow

1. Load config (falls back to the config beside the exe if cwd differs).
2. Launch Chrome/Brave/Edge with persistent profile to `gameUrl`
   (`launchBrowser: true`, `browserPath` empty = auto-detect, `profileDir` empty =
   `%LOCALAPPDATA%\RuntimeCache\external-profile`). Closing that browser closes the app.
3. Pick browser PID (config `pid`, or largest-memory process matching `processName`;
   launched browser name auto-sets `processName` if config is default `chrome.exe`).
4. Open memory backend, attach, run overlay engine.
5. If backend/offsets are missing, the overlay still opens and draws the error/status
   text top-left (yellow) and console pauses on exit — no silent close.

## Build

```powershell
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBExternalDMA
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

Output: `dist\PBExternalDMA.exe` (framework-dependent, .NET 8 Desktop Runtime x64).

## Run

```powershell
.\dist\PBExternalDMA.exe --config .\config.esp-only.json
```
or `.distPBExternalDMA.exe --config .\config.aimbot-trigger.json`

Useful flags:
- `--backend memory|dma` override config backend
- `--pid <n>` force browser PID
- `--list-processes` list processes matching config `processName` with memory/title
- `--selftest-mem` verify ReadProcessMemory works
- `--demo` synthetic overlay (no memory backend needed)
- `--mode esp|assist` override config mode

Hotkeys: `F8` toggle overlay, `F9` toggle assist input, `End` exit.

## Config / offsets (IMPORTANT)

The project has real memory read + pointer-chain/signature resolver + overlay + input,
but **game-specific offsets are NOT included** (browser/WebGL JS heap layout depends on
browser build and game bundle). Without offsets, ESP will not draw any box and the
overlay status will say which stage failed. Fill in config:

- `processName` (e.g. `chrome.exe`, `brave.exe`), optional `pid`
- `moduleName`, `moduleBase`/`moduleSize` (0 = resolve locally from the process)
- `baseSignature` (hex with `??`) + `signatureScanOffset`/`signatureScanSize`/`baseSigOffset`, `baseChain`
- `entityListAddress` / `entityListOffset` + `entityListChain`
- `entity.*Offset` (x/y/z float, health float, team int32, optional valid/name, stride)
- `viewMatrix*` + `projectionMatrix*` (or combined with `separateProjection: false`)
- `localPos*` (optional, for distance / maxDistance)
- `viewportX/Y/Width/Height` (0 = primary screen)
- JSON is decimal only (`32` = `0x20`)

Understanding pointer chain: each step reads a u64 pointer at current address and
adds the offset; `[]` means current address is used directly (not a pointer).

## Honest limits / ban risk

- ReadProcessMemory is external (no game files touched, JS guard cannot see page
  injection), but it opens a read handle to the browser renderer: OS EDR/admin tools,
  process list, task manager can see this app; some browsers may require running as
  Administrator. DMA backend removes the OS handle but needs hardware.
- No guarantee of zero ban: server-side behavior analytics (aim snap, trigger timing,
  recoil) can detect aimbot/triggerbot; ESP-only + human aim is lowest risk.
- Game guard/server may still flag behavioral patterns; this is not a "never banned"
  guarantee.

## Demo (no backend/hardware)

```powershell
.\dist\PBExternalDMA.exe --config .\config.esp-only.json --demo
```
Shows 3 synthetic boxes to verify overlay rendering, click-through and hotkeys.

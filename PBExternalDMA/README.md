# PBExternalDMA (v0.6.1)

Standalone external ESP + Humanized Aimbot project inside `PB-old-checkpoint1` — **zero game file edits, no triggerbot, capture-excluded Win32 Overlay + Settings GUI (`WDA_EXCLUDEFROMCAPTURE`), OS-level `SendInput` (`isTrusted === true`)**.

## Backends

1. **`silent-heap` (default, recommended)** — Zero-patch read-only V8 heap reader (`SilentCdpClient.cs` + `SilentV8HeapReader.cs`):
   - Launches Chrome/Brave/Edge with `--remote-debugging-port=9225` on dedicated profile `%LOCALAPPDATA%\RuntimeCache\external-heap-profile` (auto-handles Chromium stub handoff exits and reuses port `9225` if already open).
   - **Never enables `Fetch`, `Debugger`, or `Runtime` CDP domains**:
     - `slotCore-*.js` and `pb-base-*.js` run 100% original bytes (`pb.attest` 9097/9098 genuine forever, immune to guard updates).
     - `Se()` debugger loop runs at 0 ms; `Be()` `console.table(j0)` probe runs at <0.1 ms.
     - Zero globals written to `window`; zero prototype hooks.
   - **Honeypot-proof against `slotCore` `Vx()` (`heap probe`)**: inspects `Map` / `Array` entries via V8-internal `Runtime.getProperties` (skips `subtype == "proxy"` and getter accessors without invoking JS traps -> verified `decoyTrips: 0`).
   - Reads live `remotes` / `bots` + `THREE.PerspectiveCamera` (`Bip01_Head`, HP, Name, Distance, Team Red/Green enemy filter).
2. **`v8scan` (pure external RAM scan, no CDP)** — `V8MatrixScanner.cs` + `Win32MemorySource.cs`:
   - Uses `VirtualQueryEx` + `ReadProcessMemory` on the Chromium renderer PID.
   - Scans 128-byte V8 `FixedDoubleArray` (`double[16]`, 4-byte aligned) using exact Three.js `PerspectiveCamera` 136-byte constructor spacing (`-408: matrix == -272: matrixWorld`, `-136: matrixWorldInverse == inv(matrixWorld)`, `0: projectionMatrix`), plus moving skeleton bone clustering (`>= 3` bones).
   - Limit: cannot separate enemy vs teammate (team/HP live on compressed V8 JS objects, not `Matrix4`).
3. **`memory` / `dma`** — Static offset `ReadProcessMemory` or optional MemProcFS `vmm.dll`.

## Build & Run

```powershell
# Build release
powershell -NoProfile -ExecutionPolicy Bypass -File "C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBExternalDMA\build.ps1"

# Run ESP + Aimbot (silent-heap default)
powershell -NoProfile -ExecutionPolicy Bypass -File "C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBExternalDMA\dist\start.ps1"

# Run ESP-only / v8scan / Demo
powershell -NoProfile -ExecutionPolicy Bypass -File "C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBExternalDMA\dist\start.ps1" -Config config.esp-only.json
powershell -NoProfile -ExecutionPolicy Bypass -File "C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBExternalDMA\dist\start.ps1" -Backend v8scan -Attach
powershell -NoProfile -ExecutionPolicy Bypass -File "C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBExternalDMA\dist\start.ps1" -Demo
```

## Hotkeys & GUI

- `Insert` — Show/Hide capture-excluded Settings GUI (`SettingsPanelForm.cs`: ESP toggles, Show Teammates, My Team Filter `auto/red/blue/all`, Aimbot on/off, Bone `head/chest`, Aim Key, FOV/Smooth/MaxStep, Rescan, Save Config)
- `F8` — Toggle ESP Overlay
- `F9` — Toggle Aimbot
- `End` — Exit cleanly

## Recent Commits

- `ce4b295` (v0.2.0): Stripped triggerbot, humanized `AimController` (ease-out, sub-pixel accumulator, deadzone, jitter), added `start.ps1`.
- `3a1fdf6` / `2d58cfe` / `e23cd15` (v0.3.0–v0.5.0): Pure external `V8MatrixScanner` (64-bit `double[16]` 136B Three.js Camera lock + skeleton clustering), `SettingsPanelForm`, Chrome content HWND viewport tracking.
- `a927e13` / `d297044` (v0.6.0–v0.6.1): Zero-patch `SilentV8HeapReader` + `SilentCdpClient` (honeypot-proof `Vx()` bypass, enemy/team/HP/name/`Bip01_Head`), dedicated `external-heap-profile` + Chrome handoff handling.

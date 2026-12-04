# PBStealth

External overlay + input + CDP state reader for the PB web client. No content
script, no DOM canvas, no page globals: the game page is never modified by our
own code. The only in-page change is the guard's host-flag const rewritten
inside the network response (digest-neutral), so the game exposes its own
`window.__pb` for reading.

## Build

```powershell
cd C:\Users\YoruDekD\Documents\PB-old\PBStealth
.\build.ps1
```

Output: `bin\Release\net8.0-windows\PBStealth.exe`

## Run

```powershell
# launches Chrome with a fresh debug profile, arms guard fetch-patch, navigates
.\bin\Release\net8.0-windows\PBStealth.exe

# custom browser / port / url
PBStealth.exe --browser "C:\Program Files\BraveSoftware\Brave-Browser\Application\brave.exe" --port 9222 --url https://shootingpoint.xyz/

# attach to an already-open browser started with --remote-debugging-port=9222
PBStealth.exe --attach --no-fetch

# mobile UA spoof
PBStealth.exe --mobile
```

Hotkeys (global): `Insert` overlay on/off · `F8` settings window · `F9` aim assist · `F10` panic (hide all) · `End` quit
Tray icon: double-click or right-click for Settings / toggles / Exit.

## What it does

- **CDP client** — raw WebSocket, only `Runtime.evaluate`, `Fetch.*`, `Page.navigate`.
  No `Runtime.enable`, no `Debugger.enable`, no `Page.enable`.
- **GuardPatcher** — intercepts `*pb-guard-*.js*` at Response stage and applies
  two digest-neutral source edits: the host-flag const initializer -> `!0`, and
  `__pb.*|` inserted into the `GLOBAL_ALLOW` regex so the debug globals the
  host flag exposes are not counted as unknown globals. Every function body
  stays byte-identical, so the 9097 attest digest matches the shipped build.
  The guard's own `fetch()` integrity checks (XHR) receive the original bytes.
- **Overlay** — `WS_EX_LAYERED|WS_EX_TRANSPARENT|WS_EX_TOPMOST|WS_EX_NOACTIVATE`,
  ARGB bitmap blitted with `UpdateLayeredWindow`. Nothing in the DOM.
  The game viewport's screen rect is read from the browser's
  `Chrome_RenderWidgetHostHWND` child (`WindowMap`), not from
  `window.screenX/Y` — Chrome reports `screenY=1` even when the toolbar puts
  the page at y=81, which shifted the overlay by ~80 px in windowed mode.
- **Input** — `SendInput` for plugin/tool use (`isTrusted == true`). Built-in
  aim assist uses the game's own `player.addLook(pitch, yaw)` (angular, works
  without pointer lock), not pixel mouse movement.
- **Projection** — mirrors the game's nametag math: `pb.camera` world matrix +
  `visualRoot.position` (local), head at +1.8, viewport = innerWidth/Height.
- **Plugins** — `plugins\*.dll` implementing `PBStealth.Api.IPlugin`.
- **Settings GUI** — `F8` or the tray icon opens a small window for ESP toggles,
  colors, aim gain/FOV/max distance and overlay. Changes apply live and are
  written to `config.json` on close.

## Plugin API

Reference `PBStealth.exe` (assembly), implement `PBStealth.Api.IPlugin`:

```csharp
using PBStealth.Api;
public sealed class MyPlugin : IPlugin {
    public string Name => "MyPlugin";
    public void Initialize(IHost host) { host.Log("ready"); }
    public void OnFrame(IHost host) {
        var s = host.Snapshot;
        if (!s.Ok) return;
        float cx = s.Sx(s.W/2f), cy = s.Sy(s.H/2f);
        host.Overlay.Line(cx-40, cy, cx+40, cy, System.Drawing.Color.Yellow, 2f);
    }
    public void Dispose() { }
}
```

Overlay coordinates are **physical screen pixels**. Convert game viewport coords
with `snapshot.Sx()/Sy()`.

## Notes / limits

- `window.__pb` exists only because GuardPatcher forces the host flag. If the
  guard is not intercepted (`--no-fetch`/attach) and the page is on the live
  host, state reads return `no-pb`.
- The probe reads `pb.me`, `pb.player.camera`, `pb.actors()` / `pb.remotes` /
  `pb.bots`. If a future build renames them, adjust `Probe.Js`.
- Do not enable `Debugger`/`Runtime` domains. The guard's `debugger` probe reads
  0 ms only when the debugger domain is off.
- Recoil: aim assist does not change recoil. Do not zero vertical recoil 100%
  for long automatic bursts (server-side `recoil-tamper` check, >60% of 12+
  shots under 0.8°).

# PBStealth — build report

Target: shootingpoint.xyz web client, guard build `pb-guard-DPmxlZ0S`
(external-process tool; no content script, no DOM writes by our code).

## Artifacts

- `bin\Release\net8.0-windows\PBStealth.exe` — main app
- `bin\Release\net8.0-windows\plugins\ExamplePlugin.dll` — sample plugin
- `plugins\Example\` — plugin source template
- `PBStealth.log` — runtime log next to the exe

## Design

| Layer | Implementation | Page footprint |
|---|---|---|
| State | CDP `Runtime.evaluate` (no domain enable) | none |
| Guard exposure | CDP `Fetch` rewrites host-flag const in the `pb-guard` response | network only |
| Overlay | Win32 layered window + `UpdateLayeredWindow` | outside the DOM |
| Input | `SendInput` | `isTrusted == true` |
| Tools | DLL plugin host (`PBStealth.Api.IPlugin`) | none |

## Verified evidence

1. Guard rewrite on the shipped guard:
   ```
   PBStealth.exe --selftest dump\site\bundle\pb-guard-DPmxlZ0S.js
   OK: 45485 -> 45448 bytes, allowlist=True
   allow: True
   host : True
   ```
   Two const-only edits:
   - `const o0=typeof location!==c(639)&&s0(location[c(314)])` -> `const o0=!0`
   - `GLOBAL_ALLOW` regex `(?: |__cf.*|` -> `(?:__pb.*| |__cf.*|`
   No function body changes, so the 9097 attest digest of every listed function
   is unchanged.

1b. Live run (Brave debug port 9222, page reloaded through the fetch patch):
   ```
   cdp attached: https://shootingpoint.xyz/?page=match
   fetch interception armed (pb-guard)
   navigate -> https://shootingpoint.xyz/
   guard patched: pb-guard-DPmxlZ0S.js 45485->45448 bytes (#1) allowlist:True
   ```
   In-page check afterwards: `navigator.webdriver=false`, no cdc/playwright
   keys, `window.__pbAttest` present, `Symbol.for("pb.attest")` store count 78,
   `__pb*` globals = `__pbAttest`, `__pbAssetSource` (both allowlisted).

2. CDP attach + navigate (Chrome 9222):
   ```
   cdp attached: about:blank
   navigate -> about:blank
   ```

3. Plugin host:
   ```
   plugin loaded: ExampleOverlay (ExamplePlugin.dll)
   [plugin] ExamplePlugin initialized
   ```

4. Settings GUI (F8 / tray), verified live:
   ```
   MainWindowTitle : PBStealth Settings
   ```
   Panels: ESP (enable/box/hp/name/distance + enemy/team colors), Aim
   (enable/gain/FOV/max distance), Overlay (draw + live status). Values apply
   immediately; `config.json` is written on Save/Close/Exit.

## Why `window.__pb` exists

`main-CQN1FnzI.js` render setup:
```js
Ce && (window.__pb = U, window.__pbR = i)
```
`Ce` is the guard host flag (`D`/`o0`). GuardPatcher forces `o0 = !0` in the
served module, so the game publishes its own world object. Our tool only reads
it; it never writes page state.

## Detection surface (exe path)

| guard check | status | why |
|---|---|---|
| attest 9097 Prove | pass | guard source unmodified except one const |
| guard-beat | pass | untouched, still sent by the game |
| patchedNatives | pass | no prototype/global patched |
| extra-canvas | pass | overlay is an OS window |
| unknown-global | pass | no page globals created |
| tool-traces | pass | no DOM ids / storage keys |
| automation | pass | raw CDP; no `--enable-automation`, no webdriver |
| input-synthetic | pass | `SendInput` is trusted |
| debugger probe | pass | `Debugger` domain never enabled |
| time/hp/speed/const | pass | no page mutation |
| recoil-tamper | depends on use | do not zero vertical recoil 100% for 12+ auto shots |

## Why it lines up with the game

The shipped nametag renderer (`main-CQN1FnzI.js`, class `qb.place`) does exactly:
```
v.copy(actor.visualRoot.position); v.y += 1.9;
v.project(camera);  screenX=(v.x*.5+.5)*innerWidth; screenY=(-v.y*.5+.5)*innerHeight
```
with `camera = pb.camera`. PBStealth uses the same camera, the same local
position and the same viewport; the box top is the same point as the nametag
anchor. Aim assist reuses the game's `player.addLook(deltaPitch, deltaYaw)`
angle path, so it does not depend on pointer lock or pixel sensitivity.

Screen origin: the overlay uses the browser's `Chrome_RenderWidgetHostHWND`
client rect (`WindowMap`), because `window.screenX/Y` does not include the
browser toolbar. Measured on the live window:
```
RWH 1910x992 origin=5,81      (windowed)
page innerWidth/Height 1910x992, window.screenY = 1   -> old code was 80 px high
RWH 1920x1079 origin=0,0      (F11)
```
`PBStealth.exe --windowtest 1920 1079` -> `ok=True ox=0 oy=0 sx=1 sy=1`.

## Repro

```powershell
cd PB-old\PBStealth
.\build.ps1
.\build-plugin.ps1            # optional sample plugin
.\bin\Release\net8.0-windows\PBStealth.exe
```

Hotkeys: Insert overlay, F9 aim, F10 panic, End quit.

## Limits

- Module-script interception assumes `Fetch.requestPaused` reports
  `resourceType == "Script"` for the guard import (verified on this Chrome via
  the smoke run's fetch arm; the live guard rewrite is not executed here).
- If a future build moves the host flag into the decoder on both sides, the
  third regex covers the `F(N) && G(location[F(M)])` shape; other shapes need
  `GuardPatcher.FlagPatterns` updated.
- The probe reads `pb.me`, `pb.player.camera`, `pb.actors()`/`pb.remotes`/
  `pb.bots`. Renames require editing `Probe.Js`.

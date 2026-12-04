# PBStealth

Chromium → CDP → in-page reader → ImGui overlay, with the game page never touched
by our own DOM code. Two pipelines exist:

- **default (bootstrap)** — WinHTTP WebSocket CDP, single JS payload keyed by
  `Symbol.for(...)`, frame ingest from `Runtime.consoleAPICalled`, ImGui + D3D11 +
  DirectComposition overlay from `pbs_overlay.dll`.
- **--legacy** — the original .NET `ClientWebSocket` + `Runtime.evaluate` per-frame
  probe and GDI+ `UpdateLayeredWindow` overlay (kept while the new path matures).

> **Ban surface:** read [../docs/ANTIBAN.md](../docs/ANTIBAN.md) before testing on a
> real account. The default v0.5.5 path is stealth (Fetch + `Runtime.evaluate` only,
> no Runtime/Target domains, no page globals, aim through `addLook`). `--inject` and
> `--domains` restore the detection surface of the build that got banned.

## Build

```powershell
# overlay helper first (MSVC + CMake)
native\build.ps1

# then the managed app; build.ps1 copies pbs_overlay.dll next to the exe
cd PBStealth
.\build.ps1
```

Output: `PBStealth\bin\Release\net8.0-windows\PBStealth.exe`

### Release-old build (legacy pipeline by default)

```powershell
cd PBStealth
.\build-old.ps1
```

Output: `bin\Release-old\net8.0-windows\PBStealth.exe` — same v0.5.7 code, but
`LegacyMain` (GDI overlay, `Probe.Js`/`AimJs`) is the default. Pass `--stealth`
to use the bootstrap pipeline from that exe. This is the only build folder that
ships; the bootstrap build (`bin\Release`) is not produced unless someone runs
`build.ps1` again.

## Run

```powershell
# launch Chromium, arm CDP, inject the reader, start the overlay
PBStealth.exe

# reuse an already-running Chromium (DevToolsActivePort or port scan 9222-9232)
PBStealth.exe --chrome

# attach without launching anything
PBStealth.exe --attach --port 9222

# explicit launch target + mobile UA
PBStealth.exe --launch-shootingpoint --mobile

# optional DMA backend (vmm.dll)
PBStealth.exe --dma --dma-file "C:\tools\vmm.dll"

# licensing (trial unless --strict-license)
PBStealth.exe --license .\license.dat
PBStealth.exe --mint-license      # writes license.dat bound to this machine
PBStealth.exe --strict-license

# wipe cache + fingerprint + profile (add --launch-shootingpoint to relaunch after)
PBStealth.exe --clean --profile "%TEMP%\pbstealth-profile"

# old pipeline
PBStealth.exe --legacy
```

Hotkeys: `Insert`/`F8` settings window · `F7` overlay · `F9` aim · `F10` panic · `End` quit.

## Aim options (Settings / F8)

| control | config key | notes |
|---|---|---|
| Draw FOV circle | `aimDrawFov` | overlay ring toggle (Insert hides the whole overlay) |
| Draw crosshair | `crosshair` | centre cross drawn on the overlay |
| Status text | `statusText` | top-left version/ESP/aim line (DISPLAY tab) |
| FOV | `aimFovMode` + `aimFovDeg` / `aimFovPx` | `Degrees` (1–180, esp.js-style: pixel radius = tan(fov/2)/tan(baseFov/2)·H/2, 180 = full screen, no ring) or `Pixels` (1–1400 physical px) |
| Smooth | `aimSmooth` | 1–20 (esp.js scale, 6 default) |
| Lead | `aimPredictMs` | 0–250 ms, regression velocity + 2 m clamp like esp.js `predictPoint` |
| Track | `aimTrack` | 0–1.5 multiplier on lead time |
| Visible only | `aimVisibleOnly` | eye→head raycast with the game's Rapier world; blocked targets are skipped (no wall lock) |
| Bone | `aimBone` | `auto` = nearest bone inside the ring; or force head/neck/chest/pelvis/upperarm/forearm/hand/thigh/shin/foot |
| Never lock | `aimBlock` | csv of parts that must never be picked (checkboxes in Settings) |
| Hold to aim | `aimHold` + `aimHoldKey` | click `Key: ...`, then press any key (letters, digits, F1–F12, Shift/Ctrl/Alt/Space/Tab, Mouse4/5, and OEM keys like `[ ] { } ; ' / \`) |

FOV circle = lock area exactly: `AimJs` builds `VP = projection × matrixWorldInverse`
once, projects each bone with it (near/far checked via NDC z), and maps NDC onto
the real game `<canvas>` rect in CSS px — same shape as the reference runtime
(`VP`, `psx=|m00|`, `psy=|m11|`, pixel-radius `fov_radius`, no dpr in the NDC
math). The overlay converts with its own `ScaleX`, so browser zoom or letterboxing
cannot shift the gate. Falls back to the viewport rect when no canvas is found.

Visible check: `world.castRay(eye → Bip01_Head, dist-0.12m)` with the player
collider excluded, the ray origin pushed 0.35 m forward (own weapon/scope can no
longer block it) and hits under 0.45 m treated as self. Falls back to
`pb.sim.traceRay`, then to "visible" (compat mode). When every in-ring target is
blocked the aim returns `why=blocked` instead of `no-target` so the log tells you
it was cover, not FOV. Camera matrices are refreshed (`updateWorldMatrix` +
inverse rebuild) before projecting, so scoped frames use the current view.

## Architecture

```
Bootstrap (args: --chrome --dma --dma-file --launch-shootingpoint --license)
  → BrowserLocator   known paths, DevToolsActivePort, port scan 9222-9232
  → CDP client       WinHTTP WebSocket: Runtime.enable/evaluate/callFunctionOn/
                     queryObjects, Target.setAutoAttach, executionContext tracking
  → Reader payload   one JS block, state under Symbol.for("sffx.state"),
                     Symbol.for("sffx.frame"), Symbol.for("pb.pmap.stream")
  → Frame ingest     console.debug("sffx.frame", json) → Runtime.consoleAPICalled
  → Overlay          pbs_overlay.dll: ImGui + D3D11/DXGI + DComp,
                     WDA_EXCLUDEFROMCAPTURE, click-through, topmost
  → Input            SendInput (OS-level, isTrusted == true)
  → DMA (optional)   vmm.dll / VMMDLL_Initialize / VMMDLL_MemReadEx
```

Nothing is written on `window`; the page sees only the symbol-keyed object your
own reader created.

## Legacy notes

- **GuardPatcher** — intercepts `*pb-guard-*.js*` at the Response stage and
  applies two digest-neutral source edits: host-flag const → `!0`, and
  `__pb.*|` inserted into `GLOBAL_ALLOW`. Function bodies stay byte-identical so
  the attest digest still matches.
- **WindowMap** — viewport screen rect from `Chrome_RenderWidgetHostHWND`
  (Chrome reports `screenY=1` even when the toolbar puts the page at y≈81).
- **Projection** — probe mirrors nametags: camera world matrix + visualRoot world
  translation, head from the real `Bip01_Head` bone (1.63/0.66 fallback).

## License (Cloudflare worker)

Server: `https://pb-license-server.l41nzxgen1c3.workers.dev` (client endpoint
`POST /api/v1/activate {key, hwid}`; hwid = sha256(MachineGuid)).

| place | key |
|---|---|
| config.json | `licenseKey`, `licenseServer` |
| CLI | `--key LIC-...`, `--license-server https://...`, `--strict-license` |
| GUI | TOOLS tab → License key → Activate |

Re-activating on the same machine is idempotent; a different hwid returns
`hwid_mismatch` until an admin resets the HWID. **A valid license is mandatory**:
without it the app starts locked (overlay shows LICENSE REQUIRED, browser/CDP is
not started, ESP/aim are off) and opens TOOLS so the key can be entered. Use
`--allow-trial` only for development. The key is re-checked with the server every
5 minutes and features lock again if the check fails.

Browser choice: DISPLAY → *Play through* lists every Chromium found on the machine
(Chrome/Brave/Edge); *Rescan* re-scans. Auto (scan) keeps the built-in search.

### Code protection

```powershell
cd PBStealth
.\protect.ps1     # build + Obfuscar: symbol renaming + string hiding
```

Output: `bin\Release-old-protected\PBStealth.exe`. This raises the effort needed
to read the IL but is not encryption: a determined attacker can still patch a
client-side check. Real strength comes from server-side validation (already used)
and a signed token verified with a public key. Send the ed25519 public key and I
will add `token_sig_b64` verification; without it the client trusts TLS only.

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

Overlay coordinates are **physical screen pixels**; plugins run on the legacy
pipeline. The new overlay is driven by `pbs_overlay.dll` with game-viewport CSS
coordinates.

## Notes / limits

- `window.__pb` only exists because GuardPatcher forces the host flag; with
  `--attach` on the live host the reader reports `no-pb`.
- The reader reads `pb.me`, `pb.camera`, `pb.actors()` / `pb.remotes` / `pb.bots`.
  If a build renames them, adjust `ReaderPayload.cs` and `Probe.cs` together.
- Do not enable `Debugger`. The guard's `debugger` probe must stay at 0 ms.
- Recoil: aim assist does not touch recoil. Do not zero vertical recoil 100% for
  long bursts (server-side `recoil-tamper` check).

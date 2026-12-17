# PBStealth â€” YORUR5R5 Pc

Current version: **0.8.10** (`Program.Version`, `PBStealth.csproj <Version>`)
Brand: **YORUR5R5 Pc**

Windows Chromium/CDP game companion. We only run our own host application and
runtime page scripts; **the game's files, bundles and assets are never modified**.

Two pipelines exist in the source:

- **legacy (customer build)** â€” `.NET` `ClientWebSocket` CDP + `Runtime.evaluate`
  probe, GDI+ layered overlay, in-page `Probe.js` / `AimJs` / `ItemBoostJs` /
  `AssistJs`, triggerbot (TURBO page), optional document-start mobile spoof.
- **bootstrap (`--stealth`, internal)** â€” WinHTTP WebSocket CDP, single JS
  payload, ImGui + D3D11/DirectComposition overlay from `pbs_overlay.dll`.

The customer release and our tests use the **legacy** pipeline. `build-old.ps1`
defines `LEGACY_DEFAULT`, so double-clicking the exe starts `LegacyMain`.

Generalized bypass methodology for reuse in other games:
[`../docs/BYPASS_PRINCIPLES.md`](../docs/BYPASS_PRINCIPLES.md).

---

## Build & release

### Dev build (legacy default)

```powershell
cd PBStealth
.\build-old.ps1
```

Output: `bin\Release-old\net8.0-windows\PBStealth.exe` (needs .NET 8 runtime).

### Full protected customer release

```powershell
cd ..
powershell -ExecutionPolicy Bypass -File .\scripts\release.ps1
```

`release.ps1` performs:

1. `build-old.ps1` â€” fresh legacy build.
2. Sanity check dev DLL contains `GuardGate`.
3. `protect.ps1` â€” Obfuscar obfuscation (`RenameFields=true`,
   `KeepPublicApi=true`, `RenameProperties/Events=false`, `HideStrings=true`)
   â†’ `bin\Release-old-protected\`.
4. Sanity check protected DLL differs from dev DLL.
5. Self-contained RID build + `protect-single.ps1` (Obfuscar on
   `bin\Release\net8.0-windows\win-x64`) + single-file compressed publish
   (`PublishSingleFile`, `EnableCompressionInSingleFile`,
   `IncludeNativeLibrariesForSelfExtract`, `DebugType=none`)
   â†’ `bin\Release-single\PBStealth.exe`.
6. Sanity check symbol `BrowserLocator` is absent from the single-file exe.

Customer deliverable (single file, no .NET install needed):

`dist\YORUR5R5 Pc v0.8.10.exe`

Copy it from `bin\Release-single\PBStealth.exe` after a release build. Current
build metadata:

- Size: 64.7 MB
- SHA256: `D169347F3A96664E477B5A5B058A84791B34B69F442CD2649201390EF0145A0C`
- Not code-signed (SmartScreen/AV may warn on first run)

The folder build `bin\Release-old-protected\PBStealth.exe` (+ dll, deps,
runtimeconfig, config, `pbs_overlay.dll`) is an internal alternative; the
single-file exe uses the managed GDI overlay and needs no external DLL.

Obfuscation raises reverse-engineering effort (symbol rename + string hiding +
single-file compression); it is **not** a native packer/encryption. Real gating
comes from server license activation and `GuardGate`.

---

## Run / CLI

Normal launch: enter license key in the activation window â†’ choose browser â†’
game opens. Saved browser is preselected next time.

Legacy flags:

| flag | purpose |
|---|---|
| `--mobile` / `--no-mobile` | enable/disable mobile bypass for this run (overrides config `mobileBypass`) |
| `--browser <path>` | override saved browser executable |
| `--profile <dir>` | browser user-data dir (default `%TEMP%\pbstealth-profile`) |
| `--url <url>` | override game URL |
| `--port <n>` | explicit CDP port; otherwise auto-picks a free port starting at 9222 |
| `--attach --port <n>` | attach to existing browser without launching |
| `--no-fetch` | disable guard fetch patcher (debug only) |
| `--no-nav` | do not navigate after attach |
| `--plugins <dir>` | plugin directory (default `<exe dir>\plugins`) |
| `--settings` | open settings window at start |
| `--clean all` | cleanup action (legacy) |
| `--selftest <guard.js>` | guard patch self-test |
| `--evaltest` | CDP probe/aim smoke test |
| `--windowtest <w> <h>` | WindowMap smoke test |
| `--stealth` | run bootstrap pipeline from a legacy-default exe (internal) |

Hotkeys: `Insert`/`F8` settings Â· `F7` overlay on/off Â· `F9` aim assist Â·
`F10` panic hide Â· `End` quit.

Browser launch uses an isolated temp profile with
`--remote-debugging-port=<port> --remote-allow-origins=* --user-data-dir=...
--no-first-run --no-default-browser-check --disable-blink-features=AutomationControlled
--new-window about:blank`; after CDP attaches the host enables guard fetch
interception and navigates to the game URL.

### Ports

If no `--port` is supplied, the host tries `9222`, then `9223â€¦` up to 100
loopback ports, picking the first free one. This avoids collisions such as
LDPlayer `adb.exe` listening on 9222. An explicit `--port` is always honoured.

### Browser picker

`LicenseForm`: after key activation, `BrowserLocator.FindAll()` lists detected
Chromium browsers (Chrome/Brave/Edge/Opera/Vivaldi/Chromium/Yandex) with icon
tiles plus a Browseâ€¦ manual picker. The previously saved `browserPath` is
preselected; fallback picker appears only when no auto browser is available in
the launcher flow.

---

## Features / config keys

Config lives at `%LOCALAPPDATA%\PBStealth\config.json` (hidden); log at
`%LOCALAPPDATA%\PBStealth\PBStealth.log` (hidden). Settings window changes are
saved automatically or via Save.

### ESP / Aim overlay

| control | config key | notes |
|---|---|---|
| Enable ESP | `esp` | box/hp/name/dist/team |
| Aim assist | `aim` | via game's own `pb.player.addLook` |
| Smooth | `aimSmooth` | 1â€“20 |
| FOV mode/value | `aimFovMode` + `aimFovDeg` / `aimFovPx` | deg 1â€“180 or px 1â€“1400 |
| Bone | `aimBone` | auto/head/neck/chest/pelvis/upperarm/forearm/hand/thigh/shin/foot |
| Never lock | `aimBlock` | csv of blocked parts |
| Visible only | `aimVisibleOnly` | eyeâ†’bone Rapier raycast |
| Hold to aim | `aimHold` + `aimHoldKey` | LMB/RMB/MMB/Mouse4/5 and keys |
| Lead / Track | `aimPredictMs` 0â€“250, `aimTrack` 0â€“1.5 | velocity prediction |
| Overlay draw | `overlay` | OS layered window; WDA_EXCLUDEFROMCAPTURE |
| colours/status | `enemyColor`, `teamColor`, `statusText`, `crosshair`, `aimDrawFov`, `showBox/Hp/Name/Dist/Team`, `hideLockLabel` | |

Projection uses actual game canvas rect, camera matrices, `VP` transform and
world-space actor positions; aim path calls game's `addLook` (no synthetic input
injection). Visible check uses world raycast with own collider excluded.

### TURBO â€” reload / swap

| control | config key | notes |
|---|---|---|
| Fast ammo reload | `itemBoostReloadOn`, `itemBoostReload` | percent 0â€“90, default 40 when saved by UI |
| Fast weapon swap | `itemBoostSwapOn`, `itemBoostSwap` | percent 0â€“90 |

`Probe.ItemBoostJs` re-applied every 500 ms (weapon object is recreated on
respawn/swap). It writes only instance-level values: `weapon.itemFx` flags and
instance shadows `reloadTimeOf` / `changeTimeOf`; no prototype, constants,
native, global or shared weapon-definition mutation.

### No recoil / no spread

On the TURBO page section `RECOIL / SPREAD`:

| control | config key | notes |
|---|---|---|
| No recoil | `noRecoilOn`, `noRecoil` | toggle + level 0â€“100% reduction |
| No spread | `noSpreadOn`, `noSpread` | toggle + level 0â€“100% reduction |

`Probe.AssistJs(recoilOn, recoilLevel, spreadOn, spreadLevel)` runs every 400 ms
while enabled and installs/updates non-enumerable instance shadows on the local
weapon system (`__pbs` state):

- **Recoil:** scales applied camera values (`syncCamera` input `recoilPitch` /
  `recoilYaw`), scales the not-yet-applied correction inside `aimRay`, and
  scales pitch/yaw passed to `player.addRecoil`. `recV` / `recH` themselves are
  left natural, so the game's `onRecoil` feed still receives the natural
  vertical recoil value (the guard `recoil-tamper` feed is unchanged).
- **Spread:** after `kick` and `updateCrosshair`, scales `xhCur`, `xhStart`,
  `xhPrev`, `xhTarget` (>0), `spreadNow` by the spread keep factor.
- No prototype, constant, native, global, DOM or game-definition mutation.
- State is stored in non-enumerable `__pbs` own properties on the weapon/player
  objects, not on `window`.

### Mobile bypass (PC â†’ device=mobile / touch)

Toggle on **DISPLAY â†’ MOBILE BYPASS** (`mobileBypass` in config) â€” the host arms
or removes the document-start script on the live CDP target and reloads the game
page automatically (`Page.reload`), so the customer does not restart the app or
re-enter the license key. Or run with `--mobile` at startup. The script must run
before game modules load, so the page reload is required; an active match will
return to the lobby/game page.

Implementation (`Probe.MobileSpoofJs`, injected with CDP
`Page.addScriptToEvaluateOnNewDocument`; also calls
`Emulation.setTouchEmulationEnabled(enabled=true, maxTouchPoints=5)`):

- Skips Cloudflare challenge frames (`challenges.cloudflare.com` /
  `cdn-cgi/challenge-platform`).
- Instance-level overrides on `navigator`: `userAgent` = Android 14 mobile UA,
  `appVersion`, `platform` = `Linux armv8l`, `maxTouchPoints` = 5, and
  `userAgentData.mobile=true` / `platform=Android` when present.
- Instance-level `window.matchMedia` wrapper for device queries:
  `(any-)pointer: fine` â†’ false, `(any-)pointer: coarse` â†’ true,
  `(any-)hover: hover` â†’ false, `(any-)hover: none` â†’ true; other queries pass
  through to native.
- Ensures `ontouchstart` exists on `window`.
- Clears stale session keys `pb.room.pcInput.v2` / `pb.room.pcInput.v1` (and
  localStorage v2) so the game does not seed device=pc from a previous run.
- Registers a first capture `keydown` listener that defines per-event
  `keyCode = 229` (trusted stays true; `code`/`key` unchanged so gameplay
  bindings and chat still work). The game's physical-input check
  (`isPhysicalKey`) rejects `keyCode === 229` as IME composition, so physical
  keyboard use no longer triggers device report `9030 reason=key` or flips
  `physicalInput`.
- HTTP `User-Agent` header is **not** changed (avoids Cloudflare desktopâ†’mobile
  header/fingerprint challenge loop); spoof is JS/runtime only.

Why each piece matters (scan of game bundle):

1. `touchDevice`: touch controls chosen by `?touch=1`, UA mobile regex,
   `maxTouchPoints`, coarse pointer / `ontouchstart`.
2. `qualityTier`: initial touch/device detection checks `userAgentData.mobile`,
   UA (`Android|iPhone|iPad|iPod`), `maxTouchPoints`, mobile GPU
   renderer, or X11+coarse; `testBots.DEVICE = {unknown:0, pc:1, mobile:2}`.
3. `roomInputDevice`: on match start computes device kind from
   `isTouchDevice`/seeds and reports **opcode 9030** (`DEVICE_REQ`) with reason
   `default/frame/remembered/mouseDown/mouseMove/key`; trusted keydown matching
   `Key[A-Z]|Digit\d|Numpad\d` while not pc immediately reports `key` (no
   touch-only exemption). Mouse reports are skipped by `wt()` on touch-only
   hardware, keyboard was the real hole. `reportPcInput` also writes
   `sessionStorage["pb.room.pcInput.v2"]="1"`.
4. `physicalInput`: trusted mouse (`pointerType=mouse` + movement) and trusted
   keydown matching physical codes set `physicalInputActive`, which adds
   `.pb-touch-physical` to touch controls; `isPhysicalKey` requires
   `keyCode !== 229` (neutralised by our event override).
5. `boot` / `matchPage` call `seedTouchInput(lease.touch)` and
   `seedPhysicalInput(lease.physical)` from the server claim â€” server-issued
   lease can still influence touch/physical seed state.
6. Guard: `patchedNatives` checks selected native/prototype functions
   (`EventTarget.prototype.addEventListener`, `WebSocket.send`,
   `performance.now`, rAF, WebGL, `PointerEvent`/`MouseEvent`,
   `Function.prototype.toString`, `Element.prototype.requestPointerLock`);
   `unknownGlobals` flags new string keys on `window` (â‰¥3);
   `toolTraces` flags specific `__esp*`/`__norecoil` style keys + DOM ids +
   storage keys; `input-synthetic` currently inert (game does not feed the
   untrusted counter). This bypass adds no window globals, no DOM ids, no
   storage keys, and patches no prototype/native.
7. Game telemetry outside host control: `9003` perf/GPU/UA fingerprint, `9030`
   device kind, `9096`; mobile UA + desktop GPU/perf can be an inconsistency
   server-side. This is a residual risk, not a client-side guard finding.

No game files are edited by the mobile bypass: the game bundle on disk is
untouched; the script runs only in page memory at document-start.

---

## Guard / anti-cheat notes (legacy pipeline)

- **GuardGate** (Bootstrap/GuardFetchPatcher pipeline only; the legacy `LegacyMain` path shipped in v0.8.10 does not call it) pins the served guard bundle:
  `ExpectedFile = pb-guard-BcmuzLal.js`,
  `ExpectedSha256 = b22be3df3262ef337c5f10d740a6aceb4aa3669a43f840d49ffd9707b3efd864`.
  On launch, every served guard response is hashed; mismatch logs, notifies,
  reports via license server `/api/v1/guard-report`, closes the game browser and
  exits the app. Update the pin with `node scripts/pin-guard.mjs` after auditing a
  new guard build.
- **GuardPatcher** intercepts `*pb-guard-*.js*` at CDP `Fetch` Response stage,
  serves a rewritten JS only for `resourceType=="Script"`:
  - host-flag const â†’ `!0` so the game publishes `window.__pb` (debug world).
  - allowlist regex adds `__pb.*`.
  - strips `debugger;` probe (devtools pause measurement; not in `pb.attest`).
  No function bodies that are in the bundle's `pb.attest` manifest are modified;
  9097/9098 attestation remains intact. `sendCheatSelfReport` is deliberately not
  touched (the reporter sentinel class is dormant in the current audited build;
  rewriting it would break the 9098 digest).
- Do not enable CDP `Debugger` or `Runtime.enable`/`Target` domains in customer
  path; no page globals or DOM overlay (overlay is an OS layered window,
  `WDA_EXCLUDEFROMCAPTURE`). Aim uses game `addLook`; input uses OS-level
  `SendInput`/game APIs.
- `recoil-tamper` in the audited guard checks classes `{3,4,10,18}`, â‰¥12 shots
  and â‰¥60% vertical recoil `<0.8Â°`. Current pinned build has no active sentinel
  import wiring the check, but `AssistJs` still leaves `recV`/`onRecoil` natural
  so the feed stays clean if wired later.
- Logs: `%LOCALAPPDATA%\PBStealth\PBStealth.log`. R8/obfuscar mapping is not
  shipped to customers.

---

## License / activation

- Server: `https://pb-license-server.l41nzxgen1c3.workers.dev` (loaded from
  config `licenseServer`; can be overridden by `--license-server` in bootstrap).
- Legacy startup: `LicenseForm` always asks for the license key (key is never
  persisted to config) â†’ `LicenseClient.Activate(server, key)` â†’ browser picker â†’
  launch. Heartbeat/activate revalidation every 5 minutes; failure locks features.
- `LicenseClient.MinVersion(server, 4000)` rollout gate: if server reports a
  required version newer than `Program.Version`, shows NoticeForm and blocks play;
  offline/worker error fails open. Bump `Program.Version` and
  `PBStealth.csproj <Version>` together when releasing.
- `--allow-trial`, `--license`, `--mint-license`, `--strict-license`,
  `--license-server`, `--key` are bootstrap-pipeline flags (not legacy).

Browser selection: DISPLAY â†’ *Play through* combo lists browsers detected by
`BrowserLocator` (registry App Paths, known install layouts, DevTools ports);
Rescan refreshes. The activation picker is the primary chooser on normal launch.

---

## Plugin API

Reference `PBStealth.exe` (assembly), implement `PBStealth.Api.IPlugin`; plugins
load from `<exe dir>\plugins` on the legacy pipeline and receive `IHost` with
overlay/snapshot. Overlay coordinates are physical screen pixels for the legacy
overlay; bootstrap native overlay uses game-viewport CSS coordinates through
`pbs_overlay.dll`.

## Notes / limits

- `window.__pb` exists only because GuardPatcher forces the host flag; `--attach`
  on a live non-patched host can report no-pb.
- Reader/probe relies on `pb.me`, `pb.camera`, `pb.actors()` / `pb.remotes` /
  `pb.bots`; game renames require updating `Probe.cs` / `ReaderPayload.cs`.
- Recoil/spread/mobile features assume current game chunk function/field names
  (`syncCamera`, `aimRay`, `kick`, `updateCrosshair`, `reloadTimeOf`,
  `changeTimeOf`, `xhCur`, `recV`, `navigator` / `matchMedia`, `pb.room.pcInput.v2`).
  A game/guard update can change these; GuardGate stops play on guard change,
  but a game-only bundle update should trigger re-testing.
- Mobile bypass tested live on the current build (user confirmed working);
  remaining risks: server-issued `lease.physical`, `9003` desktop GPU/perf vs
  mobile UA mismatch, Cloudflare behavior if header/UA spoof is added later,
  and SmartScreen/AV warnings on the unsigned single-file exe.

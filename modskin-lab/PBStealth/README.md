# PBStealth â€” YORUR5R5 Pc

Current version: **0.8.37** (`Program.Version`, `PBStealth.csproj <Version>`)
Brand: **YORUR5R5 Pc**

Windows Chromium/CDP game companion. We only run our own host application and
runtime page scripts; **the game's files, bundles and assets are never modified**.

Two pipelines exist in the source:

- **legacy (customer build)** â€” `.NET` `ClientWebSocket` CDP + `Runtime.evaluate`
  probe, GDI+ layered overlay, in-page `Probe.js` / `AimJs` (read-only) /
  `ItemBoostJs`, triggerbot (TURBO page), optional document-start mobile spoof.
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

1. Verify/build native Rust license core (`native\license_core` ->
   `pbstealth_license_core.dll`, embedded as `PBStealth.Native.license_core.dll`).
2. `build-old.ps1` - fresh legacy build.
3. Sanity check dev DLL contains `GuardGate`.
4. `protect.ps1` - Obfuscar obfuscation (`RenameFields=true`,
   `KeepPublicApi=true`, `RenameProperties/Events=false`, `HideStrings=true`)
   -> `bin\Release-old-protected\`.
5. Sanity check protected DLL differs from dev DLL.
6. `node scripts\pack-pc.mjs` - gzip the protected `PBStealth.dll` and encrypt it
   with AES-256-GCM into `PBStealthHost\payload.bin` (`PBVAULT1` + 12-byte random
   IV + ciphertext + 16-byte tag; key derived client-side in the loader).
7. Self-contained single-file publish of `PBStealthHost` (`PublishSingleFile`,
   `EnableCompressionInSingleFile`, `IncludeNativeLibrariesForSelfExtract`,
   `DebugType=none`) -> `bin\Release-packed\PBStealthHost.exe`. The host decrypts
   `payload.bin` in memory and loads the assembly with `AssemblyLoadContext`.
8. Sanity checks: `BrowserLocator`, `PBStealth.Native.license_core.dll`, and
   `PBStealth.brand.png` are absent from the packed exe.

Customer deliverable (single file, no .NET install needed):

`dist\YORUR5R5 Pc v0.8.37.exe`

Copy it from `bin\Release-packed\PBStealthHost.exe` after a release build. Current
build metadata:

- Version: `0.8.37`
- Size: 67,810,746 bytes (64.7 MB)
- SHA256: `4191cf8bead6d559993d698f5a81233347838756e56ef673de97d69493eac88d`
- Not code-signed (SmartScreen/AV may warn on first run)

The folder build `bin\Release-old-protected\PBStealth.exe` (+ dll, deps,
runtimeconfig, config, `pbs_overlay.dll`) is an internal alternative; the
packed single-file exe uses the managed GDI overlay and ships no extra DLL file
(the embedded native license core is extracted under
`%LOCALAPPDATA%\PBStealth\native` at runtime).

Obfuscation + encryption-at-rest raises reverse-engineering effort (symbol
rename + string hiding inside the obfuscated DLL, gzip + AES-256-GCM payload,
single-file compression, in-memory load); it is **not** a commercial native
packer. The key is derived client-side in the loader and the decrypted assembly
exists in memory at runtime, so a determined reverse engineer can still dump it.
Real gating comes from server license activation and `GuardGate`.

Smoke test on 2026-12-21 (no game/device test): packed exe copied to a temp
folder as `YORUR5R5 Pc v0.8.37.exe` and run with
`--selftest artifacts\live-scan\pb-guard-BcmuzLal.js` returned exit 0 and
`OK: 50326 -> 50281 bytes, allowlist=True` - decryption, assembly load, and
entry-point execution all worked. Still not tested live in a match.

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

Startup gates (legacy, in order): single-instance mutex -> cleanup old
`*.exe.old` -> mandatory signed update check (if a newer valid update cannot be
applied, startup aborts) -> `LicenseForm` key activation + browser picker ->
`LicenseClient.MinVersion` rollout gate -> signed guard policy (`min_app`) ->
browser launch. The license key is never written to config.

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
| Aim assist | `aim` | angular delta via OS-level `SendInput` mouse movement |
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
world-space actor positions; `Probe.AimJs` is read-only and returns the angular
delta. The host converts it to mouse pixels using `pb.settings` sensitivity
(`sensitivity * 0.005` rad/px, `invertMouse` aware) and applies it through
OS-level `SendInput` relative mouse movement. Visible check uses world raycast
with own collider excluded.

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

RCS (recoil control system, open-loop). `Probe.Js` reports mouse-independent
recoil state in radians: weapon `recoilPitch/recoilYaw` and player
`recoilPitch`. While firing (LMB held or triggerbot active, +120 ms grace) the
host computes the view delta from that state (weapon pitch/yaw delta +
player recoilPitch delta: 2.3x up-kick, 0.3x decay) and cancels it with
`SendInput` relative mouse movement, scaled by `noRecoil` and converted with
`pb.settings` sensitivity. No camera feedback, no game method hooks, no
prototype/constant/native/global touched. `noSpread` is removed from the
UI/config; its code (`BuiltinEsp.NoSpread*`, `Probe.AssistJs`) is kept for
re-enable.

### Triggerbot

On the TURBO page:

| control | config key | notes |
|---|---|---|
| Enable triggerbot | `triggerOn` | fires while crosshair is on an allowed visible bone |
| Hold to fire | `triggerHold` + `triggerHoldKey` | optional hold key / mouse button |

`Probe.TriggerJs(AimBlock)` checks every allowed bone part with per-part screen
radius and visibility raycast, honouring the same NEVER LOCK list as aim assist.
Auto weapons hold `SendInput` left-down while aligned; semi/burst/bolt/pump
weapons pulse-click (18 ms down / 22 ms gap) so the game's trigger latch resets.
Released on target loss, hold-key release, browser focus loss, panic (`F10`),
license lock, or exit. Gated to the foreground game browser window.

### Quick knife swap (SWAP page)

APK-style FIRE knife-swap macro. Hold the bound key to fire one shot (20 ms
left click), send `3` (knife), send `1` or `2` (chosen gun) 12 ms later, then wait
the cycle delay and repeat until the key is released. Phases are non-blocking so
the knife-to-gun gap stays fast instead of adding `Tap` sleeps. Mouse binds are
read from the low-level physical hook (`MouseWatch`), which ignores injected
events, so binding the macro to `LMB` does not cancel the cycle when the macro
sends `LeftUp`. If the gun does not finish drawing or the shot is ignored, raise
the cycle delay (game weapon `changeTime` is about 0.5-0.67 s before TURBO; try
500-700 ms, or enable TURBO fast swap). Runs only with
the game window in the foreground, features unlocked and the guard gate passed;
panic (`F10`) and license lock turn it off and release any held input.

| control | config key | notes |
|---|---|---|
| Enable quick knife swap | `knifeSwapOn` | default off |
| Swap key | `knifeSwapKey` | click the key button and press any key/mouse button; default `X` |
| Gun to swap | `knifeSwapGun` | `primary` (Digit1) or `secondary` (Digit2) |
| Cycle delay | `knifeSwapDelayMs` | 0-2000 ms, default 500; must cover the gun draw time |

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

- **GuardGate** compares every served guard bundle against the active pin
  (enforced by `GuardPatcher` in the legacy `LegacyMain` path and by
  `GuardFetchPatcher` in the bootstrap path). Built-in fallback pin:
  `ExpectedFile = pb-guard-hF8O43YM.js`,
  `ExpectedSha256 = 598e8c20d9c9b73a6a57680539e704b45e17026ad6ec53e5eff2da3b0a0365af`.
- **Signed hot-pin policy (`GuardPolicy`)**: optional server policy at
  `/api/v1/guard-policy` is ECDSA P-256 signed with the same key as the update
  manifest. Fields: `seq`, `file`, `sha256`, `min_app`, `issued_at`,
  `expires_at`, `notes`, `sig`. A policy is accepted only when the signature
  verifies, it is not expired, and its `seq` does not go backwards or conflict
  with the active policy. Accepted policies are cached at
  `%LOCALAPPDATA%\PBStealth\guard-policy.json`; refresh runs at startup, every
  5 minutes, and when a match starts. Network failure falls back to cache or
  the built-in pin and never blocks play. `min_app` blocks play when the running
  app is older than required.
- **On mismatch**: every served guard response is hashed; mismatch triggers an
  immediate policy refresh, and if it still does not match, the gate logs,
  notifies the user, reports via `/api/v1/guard-report`, closes the game browser
  and exits the app. If the guard bundle never arrives within 60 seconds the
  gate fails closed. While playing, `GuardGate.MonitorLoaded` checks once per
  second and stops play if the active policy moves to a newer guard. Update the
  built-in pin with `node scripts/pin-guard.mjs` after auditing a new guard
  build.
- **GuardPatcher** intercepts `*pb-guard-*.js*` at CDP `Fetch` Response stage,
  serves a rewritten JS only for `resourceType=="Script"`:
  - host-flag const -> `!0` so the game publishes `window.__pb` (debug world).
  - allowlist regex adds `__pb.*`.
  - strips `debugger;` probe (devtools pause measurement; not in `pb.attest`).
  - disables the top-level foreign-code watcher call (`Xt(window)`) while
    leaving the watcher function body intact.
  No function bodies that are in the bundle's `pb.attest` manifest are modified;
  9097/9098 attestation remains intact. `sendCheatSelfReport` is deliberately not
  touched (the reporter sentinel class is dormant in the current audited build;
  rewriting it would break the 9098 digest).
- Do not enable CDP `Debugger` or `Runtime.enable`/`Target` domains in customer
  path; no page globals or DOM overlay (overlay is an OS layered window,
  `WDA_EXCLUDEFROMCAPTURE`). Aim and RCS use OS-level `SendInput` mouse input;
  no page-side `addLook` camera write. Features (aim/trigger/item/RCS) run only
  after `GuardGate.Passed`; the document-start mobile spoof is armed only after
  the guard bundle is verified and patched, then the page reloads.
- `recoil-tamper` in the audited guard checks classes `{3,4,10,18}`, >=12 shots
  and >=60% vertical recoil `<0.8 deg`. Current pinned build has no active
  sentinel import wiring the check, but `AssistJs` still leaves `recV`/`onRecoil`
  natural so the feed stays clean if wired later.
- **AntiTamper** (release builds only): watches for attached/remote debuggers,
  debugger env vars (`CORECLR_ENABLE_PROFILING`, `DOTNET_STARTUP_HOOKS`, etc.)
  and known RE/debug tool processes (dnSpy, x64dbg, IDA, Frida, Cheat Engine,
  Process Hacker, dotPeek, ILSpy) every 7 seconds; on detection logs, closes
  the game and exits. It is a speed bump, not a security boundary.
- Logs: `%LOCALAPPDATA%\PBStealth\PBStealth.log`. R8/obfuscar mapping is not
  shipped to customers.

---

## License / activation

- Server: `https://pb-license-server.l41nzxgen1c3.workers.dev` (loaded from
  config `licenseServer`; can be overridden by `--license-server` in bootstrap).
- Legacy startup: `LicenseForm` always asks for the license key (key is never
  persisted to config) -> browser picker -> `LicenseClient.Activate(server, key)`
  POSTs `{"key","hwid"}` to `/api/v1/activate`. The server returns an
  Ed25519-signed token (`token_payload_b64`, `token_sig_b64`) plus plan and
  expiry. The token is verified through the embedded native Rust core
  (`pbstealth_license_core.dll`, export `pb_verify_ed25519`, extracted under
  `%LOCALAPPDATA%\PBStealth\native`) and must bind the entered key, machine
  HWID, plan, expiry, and a token lifetime of at most 72 hours.
- Heartbeat: `LicenseClient.Heartbeat` calls `/api/v1/heartbeat` about once per
  minute (`Program.RevalidateIfDue`); failure locks features (ESP/aim/trigger
  off) and marks revalidation as failed. Heartbeat responses are validated with
  the same token checks.
- `LicenseClient.MinVersion(server, 4000)` rollout gate: if server reports a
  required version newer than `Program.Version`, shows NoticeForm and blocks play;
  offline/worker error fails open. Bump `Program.Version` and
  `PBStealth.csproj <Version>` together when releasing.
- `--allow-trial`, `--license`, `--mint-license`, `--strict-license`,
  `--license-server`, `--key` are bootstrap-pipeline flags (not legacy).

Browser selection: DISPLAY -> *Play through* combo lists browsers detected by
`BrowserLocator` (registry App Paths, known install layouts, DevTools ports);
Rescan refreshes. The activation picker is the primary chooser on normal launch.

## Auto-update

- Manifest: `GET /api/v1/pc-update/manifest` on the license worker (GitHub
  release assets are proxied by the worker). Manifest fields: `version`, `file`,
  `sha256`, `url`, `github_url`, `sig`. Signature is ECDSA P-256 over
  `pbstealth-update-v1\n<version>\n<file>\n<sha256>\n<url>` using the embedded
  update/guard-policy public key.
- Startup is a blocking gate (`UpdateService.StartupForceCheck`, before the
  license window): if a newer valid signed update exists, the exe downloads from
  `/api/v1/pc-update/file/<version>/<file>`, verifies SHA-256, then applies
  in place through a temporary `.cmd` (wait for exit, `move /y`, restart) with
  no `*.exe.old` left behind. If an available update cannot be applied, startup
  aborts; an unreachable manifest fails open and lets play continue.
- Background check runs every 6 hours; a manual **Check for updates** button is
  on the activation window, tray menu, and settings.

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

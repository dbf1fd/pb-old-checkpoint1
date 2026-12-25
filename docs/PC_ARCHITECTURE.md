# PC Tool Architecture — PBStealth (YORUR5R5 Pc)


> Current baseline (2026-12-25): **v0.8.54**, live-tested in-game with the
> slotCore guard (`slotCore-BR0xPf0R.js`). Mobile identity uses the game's
> `touch=0` desktop-control override; CDP touch emulation is disabled. Guard
> safety rules: `PBStealth/README.md` + `docs/GUARD_UPDATE_2026-12-25.md`.
> Prior confirmed mobile baseline: v0.8.49 (see [v0.8.49 handoff](PBSTEALTH_0.8.49_HANDOFF.md)).

Reference document for porting the PC companion architecture to another
browser/Chromium WebGL game.

Current build: **v0.8.55**, customer pipeline = **legacy** (`LEGACY_DEFAULT`),
single-file .NET 8 WinForms exe. The customer build also carries mandatory
signed auto-update, Ed25519 license tokens verified by an embedded native Rust
core, and signed guard-policy hot-pin.

Hard rule carried across every game: **never modify the target game's files,
bundles, or assets.** All behaviour lives in our own host process plus runtime
JavaScript injected into the page over CDP.

Related docs:

- `docs/BYPASS_PRINCIPLES.md` — generalized bypass / anti-cheat methodology
- `docs/GUARD_AUDIT_PLAN.md` — how the guard bundle was audited
- `docs/RUNTIME_CONFIG_KEYS.md` — config keys
- `PBStealth/README.md` — this game's feature/build detail

---

## 1. High-level shape

```
┌──────────────────────── Windows host (C#, .NET 8 WinForms, single-file) ───────────────────────┐
│                                                                                                 │
│  Program.LegacyMain                                                                             │
│    ├── UpdateService ──► signed manifest; blocking startup apply + 6 h background check         │
│    ├── LicenseForm / LicenseClient ──► HTTPS license server (activate + 60 s heartbeat + MinVer) │
│    ├── GuardPolicy ──► signed /api/v1/guard-policy hot-pin + cache fallback                     │
│    ├── BrowserLocator ──► find / launch Chrome/Edge with --remote-debugging-port=<free port>    │
│    ├── CdpClient (ClientWebSocket) ──► /json/list ──► page webSocketDebuggerUrl                 │
│    ├── GuardFetchPatcher / GuardPatcher ──► CDP Fetch: rewrite active guard (bundle/*.js)  │
│    ├── Page.navigate(gameUrl) + optional Page.addScriptToEvaluateOnNewDocument(mobile spoof)    │
│    ├── Overlay (GDI+ layered window, click-through, WDA_EXCLUDEFROMCAPTURE)                     │
│    ├── NativeInput (SendInput: mouse move/click, keys)                                          │
│    ├── WindowMap (browser window rect → game canvas physical px)                                │
│    └── ProbeLoop (120 Hz) + AssistLoop (foreground/aim/trigger/boosts)                          │
│           ├── Runtime.evaluate(Probe.Js)               → world snapshot JSON                    │
│           ├── Runtime.evaluate(AimJs(...))             → moves camera via game's own look API   │
│           ├── Runtime.evaluate(TriggerJs(...))         → crosshair-on-bone test                 │
│           ├── Runtime.evaluate(ItemBoostJs(...))       → TURBO reload/swap instance shadows     │
│           ├── Runtime.evaluate(AssistJs(...))          → instance recoil/spread shadows (guard feed natural) │
│           └── draws ESP shapes + drives SendInput triggerbot                                    │
│                                                                                                 │
└─────────────────────────────────────────────────────────────────────────────────────────────────┘
                    │ CDP (loopback WebSocket, JSON-RPC)
                    ▼
┌──────────────────────── Chromium page (game, only touches shipped game) ───────────────────────┐
│  game bundle (obfuscated JS)  +  guard bundle (JS)                                              │
│  window.__pb (debug world exposed when guard host flag forced true)                             │
└─────────────────────────────────────────────────────────────────────────────────────────────────┘
```

Two pipelines exist in the same source:

| pipeline | entry | transport | overlay | status |
|---|---|---|---|---|
| **legacy** | `LegacyMain` | `CdpClient` (ClientWebSocket) + `Runtime.evaluate` | GDI+ `Overlay.cs` | customer release (`LEGACY_DEFAULT`) |
| **bootstrap** | `Bootstrap.Run` (`--stealth`) | `CdpSession` + `WinHttpWs` (winhttp.dll) | `NativeOverlay` (pbs_overlay.dll, ImGui + D3D11/DirectComposition) | internal |

Ports for another game should follow the legacy pipeline; it is the one proven
under customer conditions and needs no native DLL.

---

## 2. Module map (`PBStealth/*.cs`)

| file | responsibility |
|---|---|
| `Program.cs` | entry (`Main`/`LegacyMain`), single-instance + update gate, config save/load, tray, hotkeys, license gate, signed guard policy init, browser launch, 120 Hz `ProbeLoop` + `AssistLoop`, triggerbot state machine, mobile-bypass toggle |
| `Bootstrap.cs` | alternate `--stealth` entry + CLI option parser |
| `BrowserLocator.cs` | enumerate installed Chromium browsers, find free CDP port, launch browser with isolated profile, list CDP targets, window class helpers |
| `Cdp.cs` | legacy `CdpClient`: `ClientWebSocket` JSON-RPC, `EvalAsync` (`Runtime.evaluate`, returnByValue), `ListTargetsAsync` (`/json/list`), `SendAsync` generic command (Fetch, Page, Emulation) |
| `CdpSession.cs` / `WinHttpWs.cs` | bootstrap CDP transport (not used by customer build) |
| `GuardPatcher.cs` | legacy Fetch-stage guard verification + rewrite (host flag, `__pb.*` allowlist, `debugger;` strip, disable foreign-code watcher call); intercept pattern `*bundle/*.js*` matched against `GuardGate.ActiveFile` (policy-driven, prefix-agnostic); fail-closed if guard never arrives in 120 s |
| `GuardFetchPatcher.cs` / `GuardGate.cs` / `GuardPolicy.cs` | bootstrap variants + default fallback pin (`slotCore-CugpYYeR.js` / `a5ec00ba...29d5b`) + signed hot-pin policy with 5-minute refresh, cache, expiry/sequence checks, mid-play monitor; generic `FileRe = ^[A-Za-z0-9_-]+\.js$`; unknown bundle name triggers one throttled policy refresh while gate is open |
| `Probe.cs` | all injected JS payloads + JSON parsers: `Probe.Js` (snapshot), `AimJs` (aim + bone selection + visibility raycast), `TriggerJs` (triggerbot hit test), `ItemBoostJs` (TURBO), `AssistJs` (recoil/spread instance shadows, leaves guard `recV` feed natural), `MobileSpoofJs` (document-start mobile spoof) |
| `BuiltinEsp.cs` | mutable feature state (ESP/Aim/Trigger/TURBO flags + values); `RecoilAssistEnabled=true`, `RecoilAssistMaxLevel=1.0` (NoRecoil/NoSpread enabled) |
| `SettingsForm.cs` | WinForms settings window (pages: AIM, TURBO, DISPLAY, etc.) and keybind capture |
| `Overlay.cs` | GDI+ layered transparent click-through window (`UpdateLayeredWindow`), shapes/text/bar drawing, global hotkeys via `RegisterHotKey` |
| `NativeOverlay.cs` | native ImGui overlay wrapper (bootstrap only) |
| `NativeInput.cs` | `SendInput` mouse/keyboard: `MoveRel`, `MoveTo`, `LeftDown/LeftUp`, `RightDown/RightUp`, `Key`, `Tap` |
| `WindowMap.cs` | resolve game viewport → physical screen rect using browser window handle (Chrome/Edge window classes), `IsForeground` game-window focus check |
| `MouseWatch.cs` | low-level mouse hook (`WH_MOUSE_LL`) for hold-key / activity detection |
| `LicenseForm.cs` / `LicenseClient.cs` | key + browser picker, activation, Ed25519 token verification through embedded `pbstealth_license_core.dll`, 60 s heartbeat, min-version gate |
| `UpdateService.cs` / `UpdateForm.cs` | ECDSA P-256 signed update manifest, blocking startup self-replace without `.old`, 6 h background check / manual update UI |
| `AntiTamper.cs` | release-only debugger / RE-tool watchdog (7 s poll); speed bump, not a security boundary |
| `StealthProbe.cs` | bootstrap-side read-only probe (used by `--stealth` / probe path) |
| `ReaderPayload.cs` | legacy inject frame reader; compiled out under `LEGACY_DEFAULT` (guard `toolTraces` flags `sffx.*` / `pb.pmap.*` symbols) |
| `FrameData.cs` | snapshot data types shared with plugins (`Api.cs`) |
| `Api.cs` / `Plugins.cs` | `IPlugin`/`IHost` contract, plugin loading from `<exe dir>\plugins` |
| `Cleaner.cs` | leftover temp/profile/process cleanup |
| `I18n.cs`, `JsonWrite.cs`, `NoticeForm.cs`, `ScanForm.cs` | helpers/UI |

---

## 3. Startup sequence (legacy / customer)

1. `Program.Main`: 1 ms timer resolution; `AntiTamper.Start()` (release
   builds only) -> `LEGACY_DEFAULT` routes to `LegacyMain` unless `--stealth`.
2. Single-instance mutex; cleanup legacy `*.exe.old`; load config.
3. `UpdateService.StartupForceCheck()` runs before the license window: if a
   newer valid ECDSA-signed update exists, download it from the license worker,
   verify SHA-256, and self-replace through a temporary `.cmd` without leaving
   an `.exe.old` file. A failed mandatory apply aborts startup; an unreachable
   manifest fails open.
4. `LicenseForm`: key + browser picker -> `LicenseClient.Activate` POST
   `/api/v1/activate`. The response token is Ed25519-signed and verified by the
   embedded native Rust core (`pbstealth_license_core.dll`, extracted under
   `%LOCALAPPDATA%\PBStealth\native`); token binds key, HWID, plan, expiry and
   max 72 h lifetime. Key is never persisted. `LicenseClient.MinVersion`
   rollout gate fails open when the worker is unreachable.
5. `GuardPolicy.Initialize` loads cached signed policy and refreshes
   `/api/v1/guard-policy`; start 5-minute auto-refresh and block if `min_app`
   is newer than `Program.Version`.
6. Launch browser (or `--attach`): isolated temp profile
   (`%TEMP%\pbstealth-profile`), free loopback CDP port starting at 9222
   (100-port scan), `--remote-allow-origins=*`,
   `--disable-blink-features=AutomationControlled`, plus new-window `about:blank`.
7. Attach CDP via `/json/list`, pick the `about:blank`/page target, close old
   tabs when launched by us, bring page to front.
8. `GuardPatcher.EnableAsync` arms `Fetch` Response interception for
   `*pb-guard-*.js*`; the gate fails closed if the guard never loads within
   60 seconds.
9. If mobile bypass is active: `Page.addScriptToEvaluateOnNewDocument` with
   `MobileSpoofJs` + `Emulation.setTouchEmulationEnabled(true, maxTouchPoints=5)`.
   The toggle on the live target arms/removes the script and reloads the page.
10. `Page.navigate(gameUrl)`. Each guard response is verified against the
    active pin; mismatch triggers one immediate policy refresh and blocks play
    if it still mismatches. Matching script responses are rewritten in memory.
11. `Overlay` window created (click-through layered, excluded from capture);
    `ProbeLoop` and `AssistLoop` start; tray and plugins initialize;
    `UpdateService.Start` runs the 6-hour background check. License heartbeat
    runs about once per minute; guard policy re-checks on match start and every
    5 minutes.

---

## 4. CDP usage and what is allowed

The host only needs a small CDP surface:

- `Runtime.evaluate` with `returnByValue: true` — all game reads/writes.
- `Fetch.enable` / `Fetch.requestPaused` / `Fetch.fulfillRequest` — intercept guard script.
- `Page.navigate`, `Page.reload`, `Page.addScriptToEvaluateOnNewDocument` — navigation and document-start script.
- `Emulation.setTouchEmulationEnabled` — mobile bypass.

Do **not** enable `Debugger`, `Runtime.enable`, or `Target` domains on the
customer path, and do not set `ignoreDebugger`. Those are cheap anti-debug
signals for the game's guard/telemetry. Snapshot is polled by evaluate, not by
CDP events.

`CdpClient.EvalAsync(js, timeoutMs)` serialises evaluate calls on one socket;
keep JS payloads small and side-effect free (except the deliberate feature
mutations).

---

## 5. Guard / anti-cheat handling pattern

The game ships a guard JS module that (a) hides the debug world unless a host
flag is true, (b) checks patched natives / unknown globals / tool traces /
synthetic input, (c) sends attestation hashes. The host never edits files; it
intercepts the **guard script response** at CDP Fetch Response stage and serves
a rewritten copy only for `resourceType == "Script"` and bundle URLs whose file
name equals the signed-policy `ActiveFile` (default `slotCore-BR0xPf0R.js`; old
`pb-guard-*` prefix is no longer required). Everything else passes through
untouched. Unknown bundle names trigger one throttled policy refresh while the
gate is open, so future guard renames need policy only, not a rebuild.

Typical rewrite (this game):

- force the host/DEBUG flag constant to `true` so the game populates
  `window.__pb`;
- extend the guard's own global-name allowlist with `__pb.*`;
- strip `debugger;` probes;
- disable the top-level foreign-code watcher call (`Xt(window)`), leaving the
  watcher function body untouched.

Rules that keep the patch safe against the game's attestation:

- verify each served bundle against the active pin before rewriting: default
  fallback `slotCore-CugpYYeR.js` / `a5ec00ba...29d5b`, overridden by the
  signed server policy (`/api/v1/guard-policy`, ECDSA P-256, sequence/replay
  and expiry checked, cached locally); a mismatch refreshes the policy once,
  then refuses play;
- never touch function bodies that are in the guard's `pb.attest` manifest;
- never touch the cheat self-report path;
- close the browser / stop features on mismatch, and fail closed if the guard
  bundle never arrives within 120 s; monitor the loaded guard during play and
  stop if the active policy moves to a newer guard;
- re-audit the bundle after any game/guard update (`docs/GUARD_AUDIT_PLAN.md`).

Guard safety hardening (2026-12-25, after auditing `slotCore`):

- NoRecoil/NoSpread enabled in v0.8.55 (full 100%, live recoil test pending):
  guard `recoil-tamper` samples weapon `recV` via `onRecoil`; `AssistJs` scales
  only camera look, instance `recoilPitch` shadow and `xhPrev` spread, leaving
  `recV`/`kick` natural. Disable via `RecoilAssistEnabled=false` if a report
  ever appears.
- Customer `LEGACY_DEFAULT` build compiles out `ReaderPayload`/`--inject`
  (guard `toolTraces` flags `sffx.*`, `pb.pmap.*`, `pb.ui.*` symbols); use
  `Probe`/`StealthProbe` only.
- Do not add guard-blocking code: `ClientSentinel`, heartbeat, self-report and
  attestation functions are attested; `patchedNatives`, `proto-tamper`,
  `const-tamper`, `symbolGlobals` detect wrappers/prototype/constant/clock edits.
- Operational rules: no DevTools/F12, no Playwright/Puppeteer/Selenium, no
  incognito profile, sane aim/trigger settings.

Defensive invariants for injected feature code:

- no new `window` globals, no DOM ids, no storage keys, no prototype/native
  patching — store state in non-enumerable properties on game objects
  (`__pbs` pattern) or private closures;
- keep `Function.prototype.toString` untouched; prefer instance-level shadows
  over prototype overrides;
- never alter values the guard feeds into its own detectors (this game leaves
  `recV`/`onRecoil` natural so `recoil-tamper` stays clean); recoil/spread
  assist restores only camera/spread instances, never `recV`/`kick`;
- lookups that must survive re-instantiation (weapon swap/respawn) are
  re-applied on a short timer (400–500 ms), not once at load.

---

## 6. Data contract: injected JS (`Probe.cs`)

### 6.1 Locating the game object

Find the host object by walking `window` and same/cross-origin frames (depth
3) looking for the debug handle (`window.__pb` here). Then use engine objects:

- camera: `pb.camera` / `pb.player.camera` (`matrixWorld`, `projectionMatrix`, `matrixWorldInverse`)
- local player: `pb.me` (alive, team, position, collider/rigidbody)
- actors: `pb.actors()` else `pb.remotes.values()` + `pb.bots`
- actor visual root: `a.visualRoot` / `a.visual.root` (THREE-like scene graph; bones via `getObjectByName('Bip01_…')` or traversal)
- raycast: `pb.R.Ray` or `pb.player.RAPIER.Ray` + `pb.world.castRay(...)` with own collider/body excluded and character colliders ignored
- weapons: `pb.pbWeapons()` → `slots[cur].def` (`fireMode`, `params`, `family`)
- look API for aim: `pb.player.addLook(dx, dy)` (no synthetic mouse events)

### 6.2 Snapshot (`Probe.Js` → `ParseProbe` / plugin `Snapshot`)

Returns JSON: ok/why, game canvas size + DPR, camera FOV, local player fields,
per-actor name/team/hp/alive/world pos/projected feet+head screen coords/visible
raycast/dist. Projection uses the **actual canvas rect** + `projectionMatrix *
matrixWorldInverse`, so CSS/DPR/window scaling is handled in JS, and the host
maps game CSS coordinates to physical screen pixels with `WindowMap`
(`ox,oy,sx,sy`).

### 6.3 Aim assist (`Probe.AimJs`)

Params from `BuiltinEsp`: FOV (px or deg), smooth, DPR, frame dt, visible-only,
preferred bone, blocked-parts CSV (`AimBlock`, the NEVER LOCK checkboxes), FOV
mode, base FOV, prediction ms, track factor, aim-history JSON.

Inside JS: pick target by FOV / visibility, score bone candidates, apply
velocity prediction (history of head positions), convert desired screen delta
to camera delta, call game's `addLook` with smooth factor. `dryRun` variant
detects only.

### 6.4 Triggerbot (`Probe.TriggerJs(blockCsv)`)

Read-only hit test, does not move camera:

- bone groups (`PART_BONES`) mirror the aim-assist part list:
  head, neck, chest (`Spine3/Spine2/Spine/Chest`), pelvis (`Pelvis/Hips/Root`),
  upperarm (`L/R_UpperArm`), forearm (`L/R_Forearm`), hand (`L/R_Hand`),
  thigh (`L/R_Thigh`), shin (`L/R_Calf`), foot (`L/R_Foot`);
- per-part screen radius scaled by projected body height (`PART_R`, min 4.5 px);
- `AimBlock` CSV excludes blocked parts;
- visibility raycast to the bone itself (own collider excluded);
- returns best part + current weapon `fireMode`.

Host (`ProbeLoop` + `NativeInput`): gate = feature on && snapshot ok && not
locked && hold-key held (if configured) && `WindowMap.IsForeground`. No
artificial delay. `fireMode == "auto"` → hold LMB down; semi/burst/bolt/pump →
pulse click (18 ms down / 22 ms gap) so the game's `triggerLatched` resets and
bolt/sniper follow-up shots fire. Release on target loss, key release, focus
loss, panic (`F10`), license lock, exit.

### 6.5 TURBO (`Probe.ItemBoostJs`)

Shadows instance methods `reloadTimeOf` / `changeTimeOf` on the local weapon and
sets `weapon.itemFx` quick-reload/quick-swap flags from configured percentages
(0–90). Re-applied every 500 ms because the weapon object is recreated. No
prototype/definition mutation.

### 6.6 No recoil / no spread (`Probe.AssistJs`)

Instance shadows on the local weapon/player (`syncCamera`, `aimRay`, `kick`,
`updateCrosshair`, `player.addRecoil`) scale applied recoil/spread state
(`xhCur/xhStart/xhPrev/xhTarget/spreadNow`, pitch/yaw inputs) while leaving the
raw recoil feed (`recV`/`onRecoil`) natural. State stored in non-enumerable
`__pbs`. Re-applied every 400 ms.

### 6.7 Mobile bypass (`Probe.MobileSpoofJs`)

Document-start script (`Page.addScriptToEvaluateOnNewDocument`) + CDP touch
emulation. Instance-level `navigator` / `matchMedia` / `ontouchstart` spoofs,
clears stale pc-input session keys, and overrides per-event `keyCode = 229` for
trusted keydown so the game's physical-input detector ignores the keyboard.
HTTP `User-Agent` header is intentionally **not** spoofed (avoids Cloudflare
challenge loops). Toggle is live: add/remove script on the target and `Page.reload`.

---

## 7. Overlay, input, window mapping

- `Overlay.cs`: borderless topmost WinForms window with
  `WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE`,
  rendered with GDI+ to a bitmap and pushed with `UpdateLayeredWindow`
  (10 ms render timer; `ProbeLoop` polls at 120 Hz / 8 ms pacing).
  `WDA_EXCLUDEFROMCAPTURE` so it is omitted from screen capture.
  Global hotkeys via `RegisterHotKey` (Insert/F8 settings, F7 overlay, F9 aim,
  F10 panic, End quit). Coordinates are physical screen pixels.
- `WindowMap.cs`: find the game browser top-level window (Chrome/Edge/Chromium
  classes), get client rect, derive `(ox, oy, scaleX, scaleY)` from snapshot
  canvas CSS size to physical pixels; `IsForeground` compares
  `GetForegroundWindow()` to that window. Overlay/trigger only act when the game
  browser is foreground.
- `NativeInput.cs`: OS `SendInput` for mouse look/click/keys. OS-level injected
  input has `isTrusted = true` on the page, so the guard's synthetic-input
  counter stays inert; server-side behaviour analysis remains the residual risk
  (see `HANDOFF/BAN_RISK.md`).

---

## 8. Config, license, build/release

- Config: `%LOCALAPPDATA%\PBStealth\config.json`; log `PBStealth.log`;
  signed guard policy cache `guard-policy.json`; all hidden. Per-machine,
  never bundled into the exe.
- License: `LicenseClient` HTTPS activate + token Ed25519 verify through the
  embedded native Rust core (`native/license_core` ->
  `pbstealth_license_core.dll`, resource `PBStealth.Native.license_core.dll`).
  `/api/v1/heartbeat` runs about every 60 seconds; failure locks features (not
  the whole app). `MinVersion` rollout gate fails open; `--strict-license` /
  `--allow-trial` flags are bootstrap-only.
- Auto-update: `UpdateService` checks `/api/v1/pc-update/manifest` (ECDSA
  P-256 signed via the same key as guard policy), downloads through the license
  worker, verifies SHA-256, and self-replaces in place via a temp `.cmd`.
  Startup check is mandatory when an update is available; background check every
  6 h; manual check from activation/tray/settings.
- Guard policy: startup + 5-minute refresh of `/api/v1/guard-policy`; rejected
  on bad signature, expiry, or stale/conflicting `seq`; network failure falls
  back to cache/built-in pin. `min_app` blocks older apps.
- Anti-tamper: release-only watchdog (debugger APIs, debugger env vars, known
  RE tool process names, 7 s poll); detection logs and exits. Not a security
  boundary.
- Build:
  - dev: `PBStealth\build-old.ps1` -> `dotnet build -c Release -p:DefineConstants=LEGACY_DEFAULT`
  - customer: `scripts\release.ps1` -> ensure native license core -> build-old
    -> sanity check dev DLL has `GuardGate` -> Obfuscar (`protect.ps1`,
    `RenameFields`, `HideStrings`, `KeepPublicApi`) -> sanity check protected
    DLL differs -> `node scripts\pack-pc.mjs` gzip + AES-256-GCM encrypts
    `bin\Release-old-protected\PBStealth.dll` into
    `PBStealthHost\payload.bin` (`PBVAULT1` + 12-byte IV + ciphertext +
    16-byte tag) -> self-contained single-file publish of `PBStealthHost`
    (`PublishSingleFile`, `EnableCompressionInSingleFile`,
    `IncludeNativeLibrariesForSelfExtract`, `DebugType=none`) ->
    `bin\Release-packed\PBStealthHost.exe` (loader decrypts payload in memory
    and loads the assembly with `AssemblyLoadContext`) -> copy/rename to
    `dist\YORUR5R5 Pc v<version>.exe`.
  - Bump `Program.Version` + `PBStealth.csproj <Version>` together; release.ps1
    passes the version into `PBStealthHost` publish; update README/REPORT SHA-256.
  - Obfuscation + AES-256-GCM payload is not a commercial native packer; the
    key is client-side in the loader and the decrypted assembly exists in memory
    at runtime. Real gating is server license + signed update/guard policy +
    guard hash pin.
- Never commit `dist/`, keystores, `license.dat`, `dump/`.

---

## 9. Porting checklist for another Chromium/WebGL game

Work in this order and write down each finding in the new repo's docs.

1. **Understand the target game's runtime**
   - Capture the page bundle (`dump/`), identify framework (likely three.js /
     Rapier-like, custom ECS), locate the game object and whether a debug world
     handle exists.
   - Map the guard/anti-cheat JS: what it patches, what it hashes, what it
     reports (device/input/attestation ops).
2. **Find the injection point**
   - Can a host flag be forced at load (as here) to expose the world, or does
     the world need another entry (memory hook, debug namespace, game API)?
   - Patch only the guard fetch response path that is not in the attestation
     manifest. Pin guard file hash. Never enable Debugger/Runtime/Target domains.
3. **Define the probe contract**
   - Implement new `Probe.Js`: camera matrices, canvas rect projection, local
     player, actors/remotes/bots, visibility raycast API, bone names, team/hp.
   - Verify with `--evaltest`-style smoke test before anything else.
4. **Implement features in dependency order**
   - ESP/overlay (proves projection + window mapping);
   - Aim assist via the game's own look API (no synthetic mouse);
   - TURBO instance shadows if the game exposes reload/swap time getters;
   - Recoil/spread instance shadows only if the game has local-only recoil
     functions and the guard does not feed on them;
   - Triggerbot: read-only crosshair-vs-bone test + host SendInput; honor the
     same NEVER LOCK part list as aim assist; branch on weapon fire mode (hold
     vs pulse) to respect the game's trigger latch;
   - Mobile bypass: audit the game's device/input detection and telemetry first;
     spoof at document-start with instance-level overrides only.
5. **Harden for customers**
   - License activate + Ed25519 token + heartbeat server;
   - Guard bundle hash pin + signed hot-pin policy + fail-closed gate;
   - Signed updater with manifest signature + SHA-256 + in-place self-replace;
   - No new window globals/DOM ids/storage keys/prototype patches in injected JS;
   - Release pipeline with obfuscation + single-file; unsigned exe caveat.
6. **Test matrix**
   - `node --check` every injected JS payload (extract from C# raw string);
   - guard patch self-test (`--selftest`), probe smoke (`--evaltest`),
     window map test (`--windowtest`);
   - live match: ESP alignment, aim on each bone part, triggerbot per fire mode
     (auto, semi, bolt/sniper), HAND/FOREARM target, focus-loss release, panic
     hotkey, mobile bypass toggle with page reload.

## 10. Pitfalls seen in this project

- Bones are not always named `Head`; fall back to feet + height, and use the
  skeleton's actual bone names (here `Bip01_*` or plain names).
- Hand/forearm extend sideways from a vertical body box — body-box hit tests
  miss them; use per-bone points.
- Bolt/sniper weapons latch on fire; holding LMB fires once. Pulse click and
  respect `fireMode`.
- Weapon objects are recreated on swap/respawn — reapply shadows on a timer.
- 9222 collides with Android emulator adb; auto-select a free port.
- Spoofing the HTTP `User-Agent` header can trigger Cloudflare loops; prefer
  JS-only UA spoof plus touch emulation.
- Never let a guard update pass silently: pin its hash and stop play on change.
- Triggerbot/auto-fire is the highest server-behaviour risk feature; it is
  gated by foreground + hold key + panic, but the risk is documented in
  `HANDOFF/BAN_RISK.md`, not eliminated.

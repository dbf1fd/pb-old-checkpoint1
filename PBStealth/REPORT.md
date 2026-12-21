# PBStealth — build report (v0.8.26)

Current release: **YORUR5R5 Pc v0.8.26** (`Program.Version = "0.8.26"`,
`PBStealth.csproj <Version>0.8.26</Version>`). Customer pipeline is the legacy
GDI/CDP host behind `LEGACY_DEFAULT`; `--stealth` remains the internal
bootstrap/native-overlay pipeline. No game files are modified.

This build carries the post-0.8.11 hardening work: signed mandatory auto-update,
signed guard-policy hot-pin, Ed25519 license tokens verified through the
embedded native Rust core, release anti-tamper watchdog, 60-second heartbeat
via `/api/v1/heartbeat`, and the smoother 120 Hz probe loop / 10 ms overlay
timer.

## Artifacts

| artifact | path | notes |
|---|---|---|
| customer single-file | `dist\YORUR5R5 Pc v0.8.26.exe` | 65.1 MB, self-contained, obfuscated single-file |
| single-file build output | `bin\Release-single\PBStealth.exe` | same size and SHA256 as dist |
| protected folder build | `bin\Release-old-protected\PBStealth.exe` | + `PBStealth.dll`, deps/runtimeconfig/config, `pbs_overlay.dll` |
| dev/test legacy build | `bin\Release-old\net8.0-windows\PBStealth.exe` | legacy default, .NET 8 runtime required |
| bootstrap build (internal) | `bin\Release\net8.0-windows\PBStealth.exe` | default points to bootstrap; use `--legacy` for old pipeline |
| log | `%LOCALAPPDATA%\PBStealth\PBStealth.log` | hidden |
| config | `%LOCALAPPDATA%\PBStealth\config.json` | hidden |
| guard-policy cache | `%LOCALAPPDATA%\PBStealth\guard-policy.json` | signed hot-pin cache |

Current single-file metadata:

- Size: 68,250,089 bytes (65.1 MB)
- SHA256: `D2DE3905F2EAC10328B26EA472561BDE75FCE6C6ED4F7D5D895C140E7CEAF111`
- Not code-signed (SmartScreen/AV may warn on first run)

Release pipeline: `powershell -File scripts\release.ps1`
→ verify/build native Rust license core (`native\license_core`)
→ `build-old.ps1`
→ sanity check dev DLL contains `GuardGate`
→ `protect.ps1` (Obfuscar field rename + HideStrings)
→ sanity check protected DLL differs from dev DLL
→ RID build + `protect-single.ps1` + single-file publish
→ sanity check `BrowserLocator` absent from the obfuscated single-file exe.
Copy `bin\Release-single\PBStealth.exe` to `dist\YORUR5R5 Pc v0.8.26.exe`
after a release build.

## Pipeline (customer = legacy default)

`Main` → `AntiTamper.Start()` → **legacy** (`LEGACY_DEFAULT`):
single-instance mutex → cleanup legacy `*.exe.old` → blocking signed
`UpdateService.StartupForceCheck()` (abort if a newer valid update cannot be
applied) → `LicenseForm` (key activation + browser picker) → `CheckLicense`
(server `/api/v1/activate`; Ed25519 token verified via embedded native DLL;
key never persisted) → `LicenseClient.MinVersion` rollout gate (fails open) →
`GuardPolicy.Initialize` + 5-minute refresh (signed hot-pin; `min_app` gate) →
`LegacyMain` → `LaunchBrowser` (free CDP port 9222/9223+, isolated temp
profile, about:blank) → `WaitForPort` → CDP `Fetch` guard intercept
(`GuardPatcher`) → optional mobile document-start spoof + touch emulation →
navigate to game URL → `ProbeLoop` (120 Hz probe cadence) + `AssistLoop` →
overlay + plugins. Background checks: license heartbeat every 60 s, guard
policy refresh every 5 min and when a match starts, update check every 6 h.

## Features included

- ESP/aim overlay (layered OS window, `WDA_EXCLUDEFROMCAPTURE`), visible-only
  raycast, bones/blocked parts/FOV/lead. `Probe.AimJs` is read-only and returns
  the angular delta; the host converts it to mouse pixels (from `pb.settings`)
  and sends OS-level `SendInput` relative mouse movement (no `addLook` write).
- Smoother probe/overlay path: 1 ms timer resolution, 120 Hz probe cadence,
  10 ms overlay timer, cached world matrices when not dirty.
- TURBO fast reload/swap (instance-level `itemFx`,
  `reloadTimeOf`/`changeTimeOf` shadows).
- Recoil control system (RCS, open-loop): `Probe.Js` reports mouse-independent
  recoil state in radians: weapon `recoilPitch/recoilYaw` and player
  `recoilPitch`. While firing (plus 120 ms grace) the host cancels the view
  delta: weapon pitch/yaw delta + player recoilPitch delta (2.3x on up-kick,
  0.3x on decay) through OS-level `SendInput` mouse input scaled by
  `noRecoil`. No camera feedback and no game method hooks. No-spread is hidden
  from the UI/config; its code (`BuiltinEsp.NoSpread*`, `Probe.AssistJs`) is
  kept for possible re-enable.
- Triggerbot (TURBO page `triggerOn` / `triggerHold` / `triggerHoldKey`):
  `Probe.TriggerJs(AimBlock)` checks the crosshair against allowed visible
  bone parts with per-part screen radius and visibility raycast, and returns
  the current weapon `fireMode`. Auto weapons hold `SendInput` left-down;
  semi/burst/bolt/pump weapons pulse-click (18 ms down / 22 ms gap). Released
  on target loss, hold-key release, focus loss, panic (F10), lock, or exit.
- Mobile bypass (DISPLAY toggle `mobileBypass` or `--mobile`/`--no-mobile`):
  document-start `Probe.MobileSpoofJs` + CDP touch emulation;
  navigator/matchMedia spoof, clears `pb.room.pcInput.v2`, sets keydown
  `keyCode=229` to keep the physical-input detector from reporting
  `9030 reason=key`; HTTP UA header kept desktop. No game files modified.
- Guard gate + signed hot-pin: built-in fallback pin
  `pb-guard-hF8O43YM.js` / `aeddb0effbc994ee4cf5ee9c9acff8089fb5b2a4286887b4cadf68194eae73e2`;
  optional server policy `/api/v1/guard-policy` is ECDSA P-256 signed,
  sequence-checked, expiry-checked, cached locally, enforced at load and
  monitored mid-play. Guard patch: host flag → `!0`, `__pb.*` allowlist,
  `debugger;` stripped, foreign-code watcher top-level call disabled; no
  `pb.attest` function body rewritten; `sendCheatSelfReport` untouched.
- License server activation + heartbeat (`/api/v1/heartbeat`, 60 s) and
  `MinVersion` rollout gate; Ed25519 activation token binds key + HWID + plan
  + expiry, verified by embedded `pbstealth_license_core.dll`.
- Mandatory startup auto-update + 6-hour background check; manifest is ECDSA
  P-256 signed, downloaded exe verified against signed SHA-256, applied
  in-place through a temporary `.cmd` without leaving `*.exe.old`. Update
  manifest/exe are proxied through the license worker.
- Release-only `AntiTamper` watchdog (debugger/RE-tool detection, 7 s poll;
  speed bump, not a security boundary).
- Browser picker lists Chromium-family browsers and preselects the saved one;
  auto port avoids LDPlayer adb/other collisions; 1-Click Clean from tray.
- Hardening: Obfuscar field rename + string hiding + single-file compressed
  publish; server activation/heartbeat; guard gate + signed policy.

## Verification status

- Release artifacts present and matching:
  `bin\Release-single\PBStealth.exe` and
  `dist\YORUR5R5 Pc v0.8.26.exe` are both 68,250,089 bytes with SHA256
  `D2DE3905...EAF111`.
- Not re-run during this documentation refresh: full release build,
  `--selftest`, `--evaltest`, `--windowtest`, live match checks, updater
  self-replace, and guard-policy transition test. Re-test after any
  game/guard update and refresh the built-in pin with
  `node scripts\pin-guard.mjs` after auditing a new guard build.
- Residual risks unchanged: server telemetry `9003`/`9030`/`9096`,
  server-issued `lease.physical`, behaviour statistics, and SmartScreen/AV
  warnings on the unsigned single-file exe.

## Detection surface summary (current audited guard)

- Client guard checks: `patchedNatives`, `protoTamper`, `unknownGlobals`,
  `toolTraces`, `input-synthetic` (inert), `const-tamper`, `recoil-tamper`
  (sentinel dormant in pinned build), `extra-canvas`, `chams-material`,
  `gl-depth`, `gl-hook`, `time-tamper`, `hp-tamper`, `speed-tamper`,
  `automation`, `attest 9097/9098`.
- Our pages: no DOM overlay, no canvas, no new window globals, no prototype/native
  patches, no storage keys of our own; overlay is OS window; state stored in
  non-enumerable own properties (`__pbs`) on weapon/player instances.
- Residual risks: server telemetry `9003`/`9030`/`9096`, behavior statistics,
  future guard changes, Cloudflare if HTTP UA is ever overridden.

See `README.md` for full config/CLI/detection details.

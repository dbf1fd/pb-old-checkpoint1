# PBStealth — build report (v0.8.11)

Current release: **YORUR5R5 Pc v0.8.11** (`Program.Version = "0.8.11"`,
`PBStealth.csproj <Version>0.8.11</Version>`). TURBO-page triggerbot: immediate
auto-fire via OS-level `SendInput` when the crosshair is on an allowed visible
enemy bone, optional hold key + keybind, gated to the foreground game browser
window. Detection uses `Probe.TriggerJs` (per-part bone points + part radius +
visibility raycast, honours the AIM NEVER LOCK list); auto weapons hold fire,
semi/burst/bolt/pump weapons pulse-click so the game's trigger latch resets.
No game files modified. Full feature/architecture/build documentation is in
`README.md`; this file records the current build facts and verification status.

## Artifacts

| artifact | path | notes |
|---|---|---|
| customer single-file | `dist\YORUR5R5 Pc v0.8.11.exe` | 64.7 MB, self-contained, obfuscated single-file |
| single-file build output | `bin\Release-single\PBStealth.exe` | same SHA256 `2FDDA1BD34CF...7808` |
| protected folder build | `bin\Release-old-protected\PBStealth.exe` | + `PBStealth.dll`, deps/runtimeconfig/config, `pbs_overlay.dll` |
| dev/test legacy build | `bin\Release-old\net8.0-windows\PBStealth.exe` | legacy default, .NET 8 runtime required |
| bootstrap build (internal) | `bin\Release\net8.0-windows\PBStealth.exe` | default points to bootstrap; use `--legacy` for old pipeline |
| log | `%LOCALAPPDATA%\PBStealth\PBStealth.log` | hidden |
| config | `%LOCALAPPDATA%\PBStealth\config.json` | hidden |

Release pipeline: `powershell -File scripts\release.ps1` → `build-old.ps1` →
`protect.ps1` (Obfuscar rename fields + HideStrings) → RID build →
`protect-single.ps1` → single-file publish. Current sanity checks pass
(`GuardGate` present in dev DLL, protected DLL differs, `BrowserLocator` absent
from obfuscated single-file).

## Pipeline (customer = legacy default)

`LicenseForm` (key activation → browser picker) → `LegacyMain` →
`LaunchBrowser` (free CDP port 9222/9223+, temp profile, about:blank) →
`WaitForPort` → CDP `Fetch` guard intercept → optional mobile document-start
spoof + touch emulation → navigate to game URL → `ProbeLoop` (ESP/aim/overlay,
TURBO, recoil/spread) → optional plugins.

## Features included

- ESP/aim overlay (layered OS window, `WDA_EXCLUDEFROMCAPTURE`), aim through
  game `pb.player.addLook`, visible-only raycast, bones/blocked parts/FOV/lead.
- TURBO fast reload/swap (instance-level `itemFx`, `reloadTimeOf`/`changeTimeOf`
  shadows).
- No recoil / no spread (`Probe.AssistJs`, every 400 ms): instance shadows of
  `syncCamera`, `aimRay`, `kick`, `updateCrosshair`, `player.addRecoil`; `recV`
  and `onRecoil` feed left natural for `recoil-tamper` compatibility.
- Triggerbot (TURBO page `triggerOn` / `triggerHold` / `triggerHoldKey`):
  `Probe.TriggerJs(AimBlock)` checks the crosshair against all bone points of
  allowed parts (head, neck, chest, pelvis, upperarm, forearm, hand, thigh,
  shin, foot — the same part list / NEVER LOCK exclusions as aim assist) with
  per-part screen radius and visibility raycast, and returns the current
  weapon `fireMode`. Auto weapons hold `SendInput` left-down while aligned;
  semi/burst/bolt/pump weapons pulse-click (18 ms down / 22 ms gap) so the
  game's `triggerLatched` resets and sniper follow-up shots fire promptly.
  Released on target loss, hold-key release, focus loss, panic (F10), lock, or
  exit. No artificial firing delay.
- Mobile bypass (DISPLAY toggle `mobileBypass` or `--mobile`/`--no-mobile`):
  document-start `Probe.MobileSpoofJs` + CDP touch emulation; navigator/matchMedia
  spoof, clears `pb.room.pcInput.v2`, sets keydown `keyCode=229` to keep the
  physical-input detector from reporting `9030 reason=key`; HTTP UA header kept
  desktop to avoid Cloudflare header/UA mismatch. No game files modified.
- Browser picker lists Chromium-family browsers and preselects the saved one;
  auto port avoids LDPlayer adb/other collisions.
- Hardening: Obfuscar field rename + string hiding + single-file compressed
  publish; server activation/heartbeat; `GuardGate` pin of
  `pb-guard-CUv-jBdl.js` SHA256 `c11a72ce...d19bc`; guard patch is host-flag +
  allowlist + `debugger;` strip (no `_x` body rewrite).

## Verification status

- Compile: `build-old.ps1` and `scripts\release.ps1` succeeded, 0 warnings/errors
  at release time.
- Guard patch self-check and `GuardGate` sanity marker present in release build.
- Recoil/spread JS: syntax checked and behavior verified with a mock weapon/player
  test (recV preserved for guard feed, spread/camera/aim scaled, level update
  without double-wrapping).
- Mobile bypass spoof script: syntax checked; headless Chromium CDP test verified
  spoofed env (`Android` UA, `Linux armv8l`, maxTouchPoints 5, coarse/no fine/no
  hover, `ontouchstart`) and trusted keydown becoming `keyCode=229` while
  preserving `code`/`key`.
- Customer real-device/live test: user confirmed TURBO and mobile bypass work in
  the live game; no customer files (game bundles/assets) were edited.
- Not yet exhaustively verified: server-side `9003` fingerprint coherence
  (desktop GPU/perf vs mobile UA), server-issued `lease.physical`, and future
  guard/game chunk renames. Re-test after any game/guard update; update
  `GuardGate` pin with `node scripts/pin-guard.mjs`.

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
  future guard bundling `ClientSentinel`/`GuardBeatTimer`, Cloudflare if HTTP UA
  is ever overridden.

See `README.md` for full config/CLI/detection details.

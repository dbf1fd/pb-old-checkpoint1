# PBStealth v0.8.49 — mobile identity with desktop controls

Updated: 2026-12-25. The user confirmed this build works in a live match: mobile device icon, desktop controls, and normal mouse capture. Treat v0.8.49 as the confirmed baseline.

## Working behavior

Device identity and control mode must be configured independently. `Probe.MobileSpoofJs` runs at document start and retains the mobile navigator/media-query identity. It also sets `touch=0` with `history.replaceState`, preserving existing query parameters and the URL fragment.

The live game's `touchDevice-y25lt4is.js` was inspected through the running browser. Its `wantsTouchControls()` checks `touch=0` before the mobile UA/touch heuristics and returns false. This selects the game's desktop controls while retaining the mobile identity used by the device classification path.

- Keep `key` and `code` unchanged. Only trusted keydown `keyCode` is marked as `229`.
- Convert trusted mouse `pointerType` to `touch` consistently for pointerdown, pointermove, pointerup, and pointercancel. Preserve movement, buttons, and mouse events.
- Keep CDP `Emulation.setTouchEmulationEnabled` disabled in `Program.ApplyMobileBypass`; JavaScript identity spoofing still supplies the mobile values.
- Let the game manage pointer lock, mouse visibility, menus, and mouse look. The current script contains no custom pointer-lock request or blanket cursor-hiding CSS.
- The toggle reloads the page. A fresh browser/game session is recommended when testing a new EXE.

## Failed approaches and regression checks

Changing every key to `Unidentified` broke keyboard handling. Removing all event adaptations restored controls but allowed PC classification. Restoring the pointer adaptation without selecting desktop controls exposed the touch HUD and left mouse look unusable.

CSS `cursor: none` only hides the cursor; it does not capture mouse movement. Custom canvas/body pointer-lock handlers did not resolve the control-mode mismatch. The body handler also relied on `blocker.dataset.battleActive`; the inspected live page did not expose that marker. Do not restore these handlers as a substitute for `touch=0`.

Retest the room icon after keyboard/mouse input, then enter a match and check mouse look, movement, firing, weapon switching, menus, and capture/release behavior. A build or mocked JavaScript test alone does not establish in-game success.

## FPS and startup

The DISPLAY page contains Show FPS and Unlock FPS settings. Unlock FPS supplies `--disable-frame-rate-limit --disable-gpu-vsync` when launching the browser; restart the game browser after changing it. The user confirmed FPS unlocking works. The program's requestAnimationFrame counter is a browser callback-rate measurement and need not equal the game's rendered-frame counter.

Customer builds must use `LEGACY_DEFAULT`, which starts `LegacyMain` and the activation window. Publishing without it selects the alternate Bootstrap path, which displayed `not activated` and directed users to a removed TOOLS activation control.

## Build and artifact convention

Run from the repository root:

```powershell
& ./PBStealth/build-customer.ps1
```

The script publishes a self-contained win-x64 single-file customer build with `LEGACY_DEFAULT`. Intermediate output goes under `PBStealth/obj/customer-publish`; the user-facing artifact goes directly into `PBStealth/dist/PBStealth-<version>.exe`. Do not create a separate release folder for each version. Keep `Program.Version` and the project Version synchronized.

Confirmed artifact: `PBStealth/dist/PBStealth-0.8.49.exe`

SHA-256: `C482B9EA6A4CB7E02940EA2D2512A32C689DF1359A9D9849A4BDF643BCF70593`

This build script does not run the separate Obfuscar/packed-host release workflow and does not deploy an update or server payload.

## Evidence

- Source: `PBStealth/Probe.cs` (`MobileSpoofJs`), `Program.cs` (`ApplyMobileBypass`, FPS configuration), `BrowserLocator.cs`, `SettingsForm.cs`, `build-customer.ps1`.
- Build succeeded; existing compiler warnings and NU1900 vulnerability-feed connectivity warning remained.
- JavaScript checks verified mobile identity, `touch=0`, preservation of existing URL query/hash, and absence of custom pointer-lock requests.
- Live browser inspection verified the control-mode override exists. The browser connection closed before the attempted live update, so that attempt did not apply a runtime change.
- The user subsequently confirmed v0.8.49 works. Earlier v0.8.45–0.8.48 builds were not confirmed working baselines for this combination.

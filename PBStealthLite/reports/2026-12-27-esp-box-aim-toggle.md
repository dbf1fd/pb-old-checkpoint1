# ESP box size fix + AIM HUD button link — 2026-12-27

## STATUS
DONE

## ROOT CAUSE
- ESP boxes: `EspOverlayView.onDraw` replaced any feet-head projected span below 18 px with a
  fixed `90 * sy` height. With `sy` ~2 (DPR 2) this drew ~180 px boxes plus ~180 px HP bars for
  far targets (screenshot: 52 m target huge box while close 11 m target box ~100 px). Skeleton
  and name stayed projected correctly inside the oversized box.
- AIM button: HUD `AIM` only set `macroAimHeld`, and `aim_config.active` still required
  `aimOn == true` (AIM tab switch, default off). Tapping the HUD button never toggled `aimOn`,
  so it looked disconnected from the AIM page switch.

## CHANGES
- `PBStealthLite/app/src/main/java/com/yorur/pbstealthlite/EspOverlayView.java` —
  removed `18f`/90 px fallback; box height = max(max(4f, 9f*sy), feet-head span);
  width = max(max(3f, 4f*sy), height*0.45f).
- `PBStealthLite/app/src/main/java/com/yorur/pbstealthlite/FloatingMacroButton.java` —
  added `activeVisual` + `setActiveState(boolean)`, unified highlight in `applyVisual()`.
- `PBStealthLite/app/src/main/java/com/yorur/pbstealthlite/MainActivity.java` —
  HUD AIM quick tap calls `toggleAimFromHud()` (toggles `aimOn`, savePrefs, updateHud,
  sendAllConfigs); removed `macroAimHeld` and `aimBtnActive` from `aim_config.active`;
  `applyMacroButton("aim")` mirrors `aimOn` to `setActiveState`; also cleaned a stray
  duplicated tail (lines after final class brace) that broke compilation.
- `PBStealthLite/app/src/main/assets/pb_ui/panel.html` — `marcoSub` mentions AIM button
  toggles AIM.
- `PBStealthLite/README.md` — updated build sizes/hashes + new section.

## BUILD / VERIFY
- Emu: `PBStealthLite/dist/PBMB-THAILAND-v1.1.1-emu.apk`, 255,723,539 B,
  SHA-256 `8bbeb89947bd03df761a95fccdab46899087f57c794fd3c5374ef044dde70f59`,
  versionCode 4, ABIs arm64-v8a / armeabi-v7a / x86_64, `assembleRelease -PuniversalTest`.
- Android: `PBStealthLite/dist/PBMB-THAILAND-v1.1.1-android.apk`, 173,129,228 B,
  SHA-256 `9cdf490cb5e5bcaf22b8d1f6fc6613c714eb2074329cd2c4b43f88d46cc52db9`,
  versionCode 3, ABIs arm64-v8a / armeabi-v7a, `assembleRelease`.
- Both `apksigner verify --print-certs`: cert SHA-256
  `fb084e022fb852def874146db1a989a3b44f2bcadfa67d6fd5ee54b168a67f99` (v2/v3).
- `PBStealthLite-v0.1.0-emu-gecko.apk` refreshed from emu build.
- Payload/KV untouched (V3 `9aca970e89bc87c3c485b8fa65101a72df2bc9215001e70317f6781da5130e75`).
- No on-device/emulator test run (per user instruction).

## COMMITS
none (working tree edits only)

## TEST NOTES
- ESP: far targets should now have tiny boxes proportional to skeleton/body; close targets unchanged.
- AIM: ensure AIM tab switch off, tap HUD AIM -> switch on in panel when opened; tap again -> off.
  In "hold" mode, arm AIM via tap then hold screen (or hold HUD AIM >260 ms) to aim.
- Unverified on device: DPR scaling for min box floors and exact tap timing.

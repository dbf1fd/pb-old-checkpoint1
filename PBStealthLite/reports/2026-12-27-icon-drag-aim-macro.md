# Floating icon drag fix + AIM macro-button mode — 2026-12-27

## STATUS
DONE

## ROOT CAUSE
- Icon drag: `FloatingIconButton` used `getLeft()/getTop()` as drag start and `onDragEnd` read
  `getLeft()/getTop()` before the new margins had been laid out, while the root
  `OnLayoutChangeListener` called `positionHudIcon()` on every root layout pass and reset the
  margins to the saved percent position — drag snapped back.
- AIM mode: `aimHold` only had `hold` (screen touch) and `always`; no way to bind aim activation
  to the HUD/macro `AIM` button.

## CHANGES
- `PBStealthLite/app/src/main/java/com/yorur/pbstealthlite/FloatingIconButton.java` —
  drag starts from `FrameLayout.LayoutParams.leftMargin/topMargin`; tracks `curLeft/curTop`;
  `onDragEnd` passes the drop point; added `isDragging()`.
- `PBStealthLite/app/src/main/java/com/yorur/pbstealthlite/MainActivity.java` —
  root layout listener only runs `positionHudIcon()` when root width/height changes;
  `positionHudIcon()` skips while dragging; restored `macroAimHeld`; `normalizeAimHold`
  accepts `macro`; `aim_config.active` handles `macro` mode
  (`aimOn && marcoButtons && macroAimOn && macroAimHeld`), `hold` uses `touchHeld` only;
  HUD AIM button in `macro` mode does not toggle `aimOn` on quick tap (hold = aim);
  other modes keep the tap-to-toggle `aimOn` behavior.
- `PBStealthLite/app/src/main/assets/pb_ui/panel.html` — AIM tab activation chips are now
  `กดค้าง` / `ตลอด` / `ปุ่ม AIM` (`hold` / `always` / `macro`); `normState` accepts `macro`.
- `PBStealthLite/app/build.gradle`, `AndroidManifest.xml` — versionName `1.1.3`, versionCode `6`,
  label `PBMB THAILAND v1.1.3`.
- `PBStealthLite/README.md` — build table and section updated.

## BUILD / VERIFY
- Emu: `PBStealthLite/dist/PBMB-THAILAND-v1.1.3-emu.apk`, 255,725,071 B,
  SHA-256 `50083c594d5a672d133f1a91007f8a1e5fb8341ad3465dbb3c1e28b1eb3eb14b`,
  versionCode 6, ABIs arm64-v8a / armeabi-v7a / x86_64, `assembleRelease -PuniversalTest`.
- Android: `PBStealthLite/dist/PBMB-THAILAND-v1.1.3-android.apk`, 173,130,760 B,
  SHA-256 `b832d92f8a1b4830e31e31e34cd8eaf40fa075b0a217fa74ebb6eff4db754fa2`,
  versionCode 6, ABIs arm64-v8a / armeabi-v7a, `assembleRelease`.
- Both `apksigner verify` OK; `PBStealthLite-v0.1.0-emu-gecko.apk` refreshed from emu build.
- Payload/KV unchanged; no server/worker/D1 changes.
- No on-device test run.

## COMMITS
none (working tree edits only)

## TEST NOTES
- Icon: touch-hold-drag PB icon; it should follow the finger and stay at the new spot after
  reopening the panel, rotate, or restart. Quick tap still toggles the panel.
- AIM tab: select `ปุ่ม AIM` with AIM toggle on, then hold the HUD `AIM` button to aim; release
  stops aim. `กดค้าง` still uses screen touch; `ตลอด` stays on. In `ปุ่ม AIM` mode quick tap does
  not toggle the AIM switch; switch AIM from the AIM tab.

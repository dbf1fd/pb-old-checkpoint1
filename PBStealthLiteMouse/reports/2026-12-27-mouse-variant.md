# Separate mouse/keyboard APK — 2026-12-27

## STATUS
DONE (built both APKs; on-device not tested)

## FINDINGS
- Touch payload set `?touch=1` and rewrote `pointerType` mouse->touch; game never requested pointer lock and
  its physical-mouse cursor-hide path did not run, so the mouse cursor stayed visible on Android.
- PC-BYPASSMOBILE avoids this by `?touch=0` + desktop browser Pointer Lock; on GeckoView the game's own
  native pointer bridge can be used instead: `physicalInput.un()` installs virtual pointer lock when
  `window.webkit.messageHandlers.pbPointer.postMessage` exists (the iOS/official path), then sends
  `hi/lock/unlock` and consumes `l,1/l,0/m,dx,dy/b,n,state/w,dir` commands through `window.__pbIosIn`.
- Official Android APK exposes a `pbmb-pointer` WebMessageChannel for the same protocol; using the
  iOS-compatible `pbPointer` shim lets the game install its virtual pointer lock without changing
  navigator UA or faking `PBMBApp/`.

## CHANGES
- New separate project `PBStealthLiteMouse/` (copied from PBStealthLite, appId `com.yorur.pbstealthlite.mouse`,
  label `PBMB THAILAND MOUSE v1.1.3`, versionCode 999, same namespace/signing key).
- `PBStealthLiteMouse/.../MainActivity.java`: boot identity `mouseMode:true`; pointer capture bridge
  (requestPointerCapture, setOnCapturedPointerListener, PointerIcon.TYPE_NULL, Choreographer move batches,
  button/scroll mapping, poll for capture ack, l,1/l,0, ESC/focus-loss/pause release, Bridge `pointer` handler).
- Shared payload `serverlicens+discoard/payload-android-fulloption/src-readable/background.js`:
  `mobileBypassRuntime(P, mouseMode)`, `touch=0` when mouseMode, fake `pbPointer` handler +
  `__pbptr_in/out` page listener when mouseMode; pointer relay via `pb-pointer` runtime ports;
  `pointer_cmd` native->page forwarding; `pointer` page->native report. Touch branch unchanged.
- `src-readable/content.js` + `manifest.json`: persistent `pb-pointer` port relay, all_frames, ready
  handshake restricted to top frame; copied into `PBStealthLiteMouse/app/src/main/assets/pbgecko_ext/`.
- Payload rebuilt and uploaded KV; docs updated in `PBStealthLite/README.md`, root `README.md`,
  `docs/REBUILD_ANDROID_APK_PLAN.md`.

## BUILD / VERIFY
- `PBStealthLiteMouse/dist/PBMB-THAILAND-MOUSE-v1.1.3-android.apk` 173,132,352 B
  SHA-256 `adae5f73d1eba12a1019cf95ce1a6e6b76344f09ae6711bc557863f9406ba74b` (arm64-v8a, armeabi-v7a;
  versionCode 999; label `PBMB THAILAND MOUSE v1.1.3`; apksigner v2/v3 OK).
- `PBStealthLiteMouse/dist/PBMB-THAILAND-MOUSE-v1.1.3-emu.apk` 255,726,659 B
  SHA-256 `c29cb86729c45ee8c3f8150f6c5d4ae59ff4765f4382af045a44c57f88c3885b` (adds x86_64).
- APK assets verified: content.js 4,002 B sha `275cefc3...ad0a55f5`, manifest 751 B sha
  `8b5d5fab...e8571b90`; classes2.dex contains pointer_cmd/requestPointerCapture/
  OnCapturedPointerListener/pointerLocked/mouseMode.
- Payload KV `payload:android-fulloption:latest`: 157,790 B SHA-256
  `09ac4a2abef3db429bb7f0ed7a05e8ca45c4201e427e782709529275881ad22a` read-back matches dist/bg.js (rebuilt 2026-12-27 with FPS smoothness fix).
- Node vm test: mouseMode false -> `?touch=1`, no webkit handler; mouseMode true -> `?touch=0`,
  non-enumerable `webkit.messageHandlers.pbPointer`, lock message emitted, `__pbptr_in` calls `__pbIosIn`.
- No on-device test run.

## COMMITS
- root repo `main`: `feat(android): add separate PBStealthLiteMouse v1.1.3 variant + mouse payload docs` (pushed to origin)

## TEST NOTES
- Install mouse APK alongside touch APK (different applicationId; same HWID/key can be entered once).
- Enter a match: cursor should hide and lock on click; move mouse (look), buttons 0/1/2, wheel, keyboard;
  ESC releases capture and shows pointer; check room/mobile identity and no guard block.
- If pointer capture fails, capture poll sends `l,0` after ~1.2s and game rejects lock (pointer visible).

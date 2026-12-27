# Unlock FPS stutter fix (vsync-only pacing, cancel/counter fixes) — 2026-12-27

## STATUS
DONE (payload live; on-device not tested)

## ROOT CAUSE
- `fpsUnlockStep` in `serverlicens+discoard/payload-android-fulloption/src-readable/background.js`
  selected `vsyncMode() === "timer"` whenever native rAF measured below `max(45, displayHz * 0.85)`
  and then paced game callbacks with a free-running `setTimeout` loop at the target rate.
- `MainActivity.displayMaxHz()` (`PBStealthLite/app/src/main/java/com/yorur/pbstealthlite/MainActivity.java`,
  same in `PBStealthLiteMouse`) returned the speculative highest supported mode rate
  (`targetRefreshRate`) instead of the actual display refresh rate. When the window kept
  presenting at 60Hz while `maxHz` was reported 120, the timer scheduler ran ~120 callbacks/s
  with jitter while GeckoView/display still presented 60Hz: HUD counter showed high FPS but
  frames arrived unevenly and GPU work piled up (stutter), unlike PC Chromium where
  `--disable-frame-rate-limit --disable-gpu-vsync` presents uncapped frames.
- `st.caf` only cancelled ids in `vsyncMap`/`queue`; native rAF ids returned for menu frames
  (`!isGameFrame()`) and `"native"` mode were not cancelled, so game `cancelAnimationFrame` calls
  leaked/duplicated rAF chains (inflated FPS + heavier frame load).
- `tickFps` and the native monitor counted the boundary frame at both ends of each window
  (`count * 1000 / span`), over-reporting by ~1 frame per 500ms window (61-62 at 60Hz, 121-122 at 120Hz).

## CHANGES
- `serverlicens+discoard/payload-android-fulloption/src-readable/background.js`:
  - `fpsUnlockStep`: added `nativeMap` synthetic-id tracking + `scheduleNative()`; every
    `requestAnimationFrame` returns a synthetic id and `cancelAnimationFrame` calls `nativeCaf`
    for native callbacks in menu/native modes.
  - `vsyncMode()`: timer only when native rAF is missing; `skip` only when target is below
    display floor AND native rAF is usable; otherwise native rAF (target above native rAF stays
    at real native rate instead of fake timer FPS).
  - fixed FPS window accounting in `tickFps`/native monitor/timer flush; status JSON adds
    `mode`, `nativeMax`, `nativePend`.
  - rebuilt `dist/bg.js` 157,790 B SHA-256 `09ac4a2abef3db429bb7f0ed7a05e8ca45c4201e427e782709529275881ad22a`;
    `dist/content.js` unchanged 3,132 B SHA-256 `46ba002d48ba79193e6477cb2419af0f0afa32dfcbf4ecc228ddddc81ced3aa9`;
    uploaded KV `payload:android-fulloption:latest` and read-back verified.
- `PBStealthLite/.../MainActivity.java` + `PBStealthLiteMouse/.../MainActivity.java`:
  `displayMaxHz()` uses actual `Display.getRefreshRate()` (fallback mode/current target) instead of
  speculative `targetRefreshRate`; `applyMaxRefreshRate()` re-sends config 500ms after the window
  mode request so `maxHz` matches the settled display rate.
- docs updated to new payload hash/size: root `README.md`, `PBStealthLite/README.md`,
  `PBStealthLiteMouse/README.md`, mouse report, `docs/REBUILD_ANDROID_APK_PLAN.md`,
  `serverlicens+discoard/payload-android-fulloption/README.md`.

## BUILD / VERIFY
- `node --check src-readable/background.js`: PASS; `pack-ext.mjs` obfuscation + vm syntax check: PASS.
- Node VM scheduler harness (6/6):
  - 60Hz native rAF + stale `maxHz=120` target 120: mode native, callbacks 120 in 2s (60fps),
    timerFires=0, fps=60, nativeFps=60.
  - 120Hz warm monitor + target 60: mode skip, callbacks 120 in 2s, all gaps 16.67ms, fps=60.
  - 120Hz AUTO/120: mode native, callbacks 240 in 2s, fps=120, nativeFps=120.
  - cancelAnimationFrame cancels native + menu callbacks; disable restores native rAF/cAF and
    pending callback fires once; menu frames not counted as game FPS.
- KV read-back: 157,790 B SHA-256 `09ac4a2abef3db429bb7f0ed7a05e8ca45c4201e427e782709529275881ad22a`
  matches `dist/bg.js`.
- `gradle compileReleaseJavaWithJavac` exit 0 for both PBStealthLite and PBStealthLiteMouse.
- APKs not rebuilt in this pass (payload fix applies to existing v1.1.3 / mouse APKs at next launch).

## COMMITS
- root `main`: `b8e2c6c` fix(android): smooth FPS unlock - native-vsync scheduler, cancelAnimationFrame + counter fixes, actual display Hz
- server `main`: `23b3388` fix(payload): native-vsync-only FPS scheduler, cancel/counter fixes; rebuild android-fulloption payload

## TEST NOTES
- Existing APK users: fully close and reopen app / game page so the new payload is fetched.
- 120Hz phone where Gecko rAF reaches 120: AUTO/120 should read ~120 and be smooth; target 60
  should read ~60 (every 2nd vsync).
- 60Hz phone (or phone whose Gecko rAF stays 60): target 120/144/240 now reads actual ~60 and
  should be smooth; it will not display fake 120/240 anymore.
- If still stuttering, capture logcat `fps_unlock` report fields (`mode`, `displayHz`,
  `nativeFps`, `nativeMax`) to see whether native rAF reaches panel rate; the native
  `displayMaxHz` change ships with the next APK rebuild.

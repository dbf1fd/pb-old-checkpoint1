# Unlock FPS review + hybrid vsync scheduler — 2026-12-27

## STATUS
DONE

## FINDINGS
- `fpsUnlockStep` in `serverlicens+discoard/payload-android-fulloption/src-readable/background.js`
  turns every fixed target into `targetMs = 1000 / targetFps`, with `effective period =
  max(targetMs, 1000 / displayHz)`. So selecting a number caps FPS at that number only if the
  display and GPU can sustain it:
  - 60Hz panel: 60/90/120/144/240/360 all cap near 60.
  - 120Hz panel: 60 caps ~60, 90 ~90 (with 8.33/16.67ms vsync mix), 120+ caps ~120.
  - AUTO = adaptive up to display Hz (floor up to 33ms ≈ 30fps minimum target when frame cost is high).
  - Boost ON lowers the headroom guard (AUTO cost x1.05 vs x1.35; fixed cost x1.01 vs x1.15) and
    sets UI thread priority to DISPLAY.
- Smoothness issue: fixed and AUTO frames were always delivered via `setTimeout` timer pacing,
  which is not phase-locked to display vsync; timer jitter causes micro-stutter even when the
  average FPS equals the target.

## CHANGES
- `serverlicens+discoard/payload-android-fulloption/src-readable/background.js`:
  - native rAF monitor records `nativeMax` (max observed native rAF rate) in addition to `nativeFps`.
  - `nativeUsable()` = `nativeMax >= max(45, displayHz * 0.85)`.
  - `vsyncMode()`: `native` (AUTO or target >= display Hz when native usable), `skip`
    (target below display Hz when native usable), `timer` (fallback when native rAF is capped).
  - `skipPoll()` delivers on vsync grid with accumulated `vsyncNextAt += targetMs`, resets after
    long gaps; cancellation tracked in `vsyncMap`; mode change hands callback back to native rAF.
  - `tickFps()` counts delivered frames in native/skip modes (timer flush keeps its own counter).
  - disable path drains both `queue` and `vsyncMap` callbacks back to native rAF.
- Rebuilt payload `dist/bg.js` 154,618 B, syntax checked; uploaded KV
  `payload:android-fulloption:latest`; read-back hash matches.
- `PBStealthLite/README.md` updated with hash + scheduler notes.

## BUILD / VERIFY
- payload `dist/bg.js` 154,618 B SHA-256
  `e1b25e1d3107acee6430ab744e27c33d7a9dbb1fc532a15f9591d218cdac7e03` (read-back identical).
- Node vm simulation (120Hz vsync, no device):
  - AUTO@120 -> 120 frames/s, avg 8.33ms, all 8.33ms, mode native
  - 120@120 -> 120 frames/s exact, mode native
  - 60@120 -> 60 frames/s, all 16.67ms, mode skip
  - 30@120 -> 30 frames/s, all 33.33ms, mode skip
  - 90@120 -> 90 frames/s, avg 11.14ms (8.33/16.67), mode skip
  - 60@60 -> 59-60 frames/s on 60Hz sim, avg 16.67ms, mode native
  - cancelAnimationFrame in skip mode -> callback called 0 times
- No APK rebuild needed (payload is remote). Existing v1.1.3 APKs pick it up at next launch
  (payload fetcher runs on app start / page load).
- No on-device test run.

## COMMITS
none (working tree edits only)

## TEST NOTES
- On a 120Hz device with Boost ON and target 120: compare with previous build; should be vsync
  locked (smoother, same avg FPS). 60 on 120Hz should land on alternate vsyncs exactly (no beat).
- If a device caps native rAF at 60 on a 120Hz panel, scheduler automatically falls back to the
  timer path (same as before).
- 90Hz/90fps and 90 on 120Hz are not exact vsync divisors; some 8.33/16.67ms alternation is expected.

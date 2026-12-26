# Android (GeckoView) anti-cheat model — verified from the live dump

Evidence: `dump-shootingpoint/resources/shootingpoint.xyz/bundle/` (65 bundles, 2026-12-25),
`artifacts/live-scan/slotCore-Bt-v408P.js`, machine checks in `docs/AC_ANCHORS.md` and
`docs/ATTEST_LISTS.md`. Client that consumes this: `PBStealthGecko-marcro`.

## 1. The 9096 bitmask does not need spoofing on Gecko

`boot-C40Qgx-1.js` @95117 / @108586:

```
re = {chrome:1, webview:2, pdf:4, webdriver:8, widevine:16, h264:32, node:64, widevineAsked:128}
Kr(win, mobile, t):
  chrome   ← typeof win.chrome == "object" && win.chrome
  webview  ← win.chrome?.webview
  pdf      ← navigator.pdfViewerEnabled
  webdriver← navigator.webdriver
  node     ← win.process?.versions?.node || typeof win.require == "function"
  h264     ← MediaSource.isTypeSupported('video/mp4; codecs="avc1.42E01E"')
  widevine / widevineAsked ← only when (!mobile && /Google Chrome|Microsoft Edge|Opera/.test(t.br))
```

- `window.chrome` and `window.chrome.webview` are **Chromium-only** → in GeckoView both bits are 0
  with no action. Do **not** create `window.chrome` — that would *add* the bits and look wrong.
- Because `mob=true`, the Widevine probe never runs, so bits 16/128 stay unset — same as real
  Firefox on Android.
- `t.eng` (engine tag), `t.pl = navigator.plugins.length`, `t.ow/oh = outerWidth - innerWidth`
  are also sent: these are the honest Android tells (an embedded GeckoView has no browser UI, so
  `ow/oh = 0`, and the plugin list differs from desktop Firefox). Leave them truthful; do not
  synthesise a toolbar height.

## 2. What else is in the 9096 body (`Vr()` @110344)

`v, src("login"), mob, ms(collection time)` → `Hr()` system block → `Kr()` browser bits →
mobile path **skips** canvas/font probing (`qr`), audio (`Gr`) and WebGPU (`$r`) →
`tk`/`tst` (server-issued **token** + had-token flag) → `bid` (browser id) → `ar`
(AudioContext sampleRate) → `wk` (blob-worker block: `hc, dm, pf, lg, tz, ua, gr` where `gr` is
`UNMASKED_RENDERER_WEBGL`) → size trim `xr()` to 2900 bytes by deleting `ua`, then `gr`.

Consequences for the APK:
- the GPU string is a real device property: an emulator reporting the host GPU while claiming a
  phone model is the classic mismatch (already recorded for `-emu` builds in
  `docs/GUARD_SLOTCORE_BAN_ANALYSIS_2026-12-25.md` §5).
- `tk` proves the server can bind a fingerprint to a challenge; a client that reuses a fingerprint
  across accounts/IPs is cheap to correlate.

## 3. Device class is capped by a server lease

`boot-*.js`: `const $ = jn(); $ && (Go($.lease.touch), Ln($.lease.physical))` and
`roomInputDevice`: `ne("seeds")?.().localDevice` overrides the client-detected kind, with
`pb.room.noMouseSeen.v1` as the mouse-absence memory. So any "mobile" claim can be reverted by the
server per session; clean profile + fresh id (SiteData reset) is required for the claim to stick.

## 4. Why Android keeps the bundle-patch channel (opposite of iOS)

The guard's frame classifier (`slotCore` @3364) collects URLs matching
`(?:https?|[a-z-]*extension|webkit-masked-url|user-script|app|file|blob|data|content|capacitor|about|resource):…`
and clears a stack as trusted only when the frame is a **same-origin `*.js` under the same host**.

- Android: `browser.webRequest.filterResponseData` (payload `background.js` @170-253) rewrites the
  guard bytes **inside the HTTP response**, so the executing script still has the URL
  `https://shootingpoint.xyz/bundle/slotCore-*.js` → trusted frames, and the cheat code appended to
  `pb-base` also runs from a same-origin `.js`. This is the PC design and it is the right Android design.
- Android's own exposure is the *content script* path: Gecko injects content scripts from
  `moz-extension://<uuid>/content.js`, which matches `[a-z-]*extension` and hits the dedicated
  `extension:` branch of `nx()` (it even special-cases `*.user.js` names — Tampermonkey-style
  detection). `content.js` in this payload therefore stays handshake-only (`browser.runtime.sendMessage`
  of `pb-gecko-page-ready`), adds no globals, no DOM, and all game hooks run through
  `browser.scripting.executeScript` into the MAIN world (frames inherit the injected function's
  origin) — keep it that way, and put any new page-side loop inside `background.js` MAIN-world
  functions rather than the content script.
- iOS has no response-rewrite path, so its equivalent channel produces `blob:` = foreign; that is why
  the iOS plan prefers wire-only while Android keeps patching.

## 5. Start guard is locally enforced

`boot-*.js` @20528:

```
abandonStart(e){ this.phase === "starting" && ( rt("guard"), this.room.giveUp(), this.stopNet(),
                 this.host.status(e, true), this.draw() ) }
```

`rt` = `_t()` exported from `physicalInput-*.js` @3160: when `phase === "load"` it writes a blackbox
record `{why: reason(≤120), room, prep, pend:[path, size, head]×6}` and uploads it; `giveUp()` sends
`BATTLE_GIVEUPBATTLE_REQ` (`roomClient-*.js`). So a failed guard state **quits the match and uploads
evidence**, not just a report. Its callers live in the match chunk → still requires an in-match dump
(`docs/AC_ANCHORS.md` lists the 5 absent `match.*` anchors).

Practical rule for the APK: never start a match while `guardPassed` is false. The payload already
gates `ctrlStep`/`aimStep` on it (`if (!guardPassed) return`) and `MainActivity.onGuardMismatch`
re-queries the signed policy once before tolerating (gate `observe`/`off`) or stopping (`strict`).

## 6. Wire layer parity (implemented)

| Signal | Android behaviour in `acStep()` |
|---|---|
| 9007 | forward `guard-beat`, drop the rest in `shield` mode; opcode learned from the beat body, never edited (HMAC-SHA256 over HKDF `sessionSeed`) |
| 9003 | normalise `ac` → `patched:[]`, `synth:0`, `auth:true`, keep `n`/`gv`; GPU/screen/fps left real |
| 9096 | `isIos=false` → clear `bb` bits 2\|8\|64 (webview/pdf/node) only when a `mob` claim exists; no UA/model rewriting |
| 9030 | left as detected; `localDevice`/lease can still override server-side |
| counters | `ac_state` → `Bridge.handleAc` → `LicenseClient.reportAc` → `POST /api/v1/ac-telemetry` |

Verified by `node scripts/ac-wire-test.mjs` (17 assertions incl. beat-opcode rename, UTF-16 framing,
idempotent re-install, no window globals) and by the payload bundle syntax check.

## 7. Open items for the APK

1. Build + install (needs JDK/Android SDK/GeckoView AAR) and reconcile the four API points in
   `PBStealthGecko-marcro/README.md`.
2. In-match dump → close the 5 `match.*` anchors, list the match-realm attest set, find
   `abandonStart` callers.
3. Decide `-emu` policy: emulator builds carry a real GPU/CPU contradiction with `mob=true`; prefer
   physical ARM devices for shield-mode testing.
4. Publish order: `ac_incidents` table → worker deploy → `payload:android_macro:latest` → canary key
   in `observe` → read `ac_state` → flip `shield`.
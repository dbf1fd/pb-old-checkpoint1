# slotCore guard analysis + v0.4.1 ban fix (2026-12-25)

Live policy: `slotCore-BR0xPf0R.js` / `af9999de2079e0c5c7731bd042a35bf3b77442c7776627ed95228a349cc60ee9` (56,219 B). The older name `slotCore-CugpYYeR.js` has identical guard logic (only chunk imports/self path differ).

## 1. What the live guard checks

Guard source was decoded from the live bundle (string-table replay + inline decode). Checks found:

- **Tamper / injection**
  - `proto-tamper`: player root `updateMatrixWorld` replaced.
  - `extra-canvas`: unexpected canvas >25% viewport.
  - `chams-material`: modified depth material / foreign skinned material.
  - `gl-depth`: depth test ALWAYS after frame.
  - `gl-hook` / `patchedNatives`: WebGL/WebGL2 draw/uniform/depth/tex fns, `WebSocket.send`, `RTCDataChannel.send`, `EventTarget.dispatchEvent/addEventListener`, `MouseEvent`, `PointerEvent`, `requestAnimationFrame`, `performance.now`, `requestPointerLock`, `WebSocket`, `Function.prototype.toString` must be native or guard-marked.
  - `foreign-code`: top-level `Jt(window)` instruments `setTimeout`, `setInterval`, `requestAnimationFrame`, `canvas.getContext`, input listeners and script tags; callbacks whose stack has no trusted same-origin .js frame are reported.
  - `automation`: webdriver, Playwright/Puppeteer/Selenium keys, known tool globals/storage/DOM ids, new Symbols, heap/attest bait probes.
  - `unknown-global`: new `Object.keys(window)` vs baseline (allowlist `__pb.*` only when host flag `g0` is true).
- **Gameplay behaviour (Qe ClientSentinel)**
  - `const-tamper` (pb-base constants frozen), `hp-tamper`, `speed-tamper`, `recoil-tamper` (weapon classes 3/4/10/18, >=12 shots, >=60% vertical recoil <0.8 deg), `input-synthetic` (>=5 untrusted input events), `time-tamper` (page vs Worker clock drift >15% twice over 10s windows). These four runtime checks are skipped when `probe.authoritative()` is true; `pageSignals` still runs.
- **DevTools**
  - `Tn`: F12 / Ctrl+Shift+I/J/C/K / Ctrl+U, `debugger` pause timing, `console.table` vs `console.log` timing -> `sendCheatSelfReport("devtools", ...)` + page reload. Not gated by host flag.
- **Integrity / liveness**
  - 9097 request -> 9098 resp attestation hashes functions listed in `Symbol.for("pb.attest")`; editing any listed function body breaks attestation.
  - `data-guard`: table/script digests checked against server; guard fetch gets original bytes because our webRequest only patches `script` responses.
  - guard-beat (9007), guard-silent/stalled server checks.
- **Reports**: `Qe.report()` pushes finding then `sendCheatSelfReport` over opcode 9007. GM panel auto-ban kinds include `hook-ban`, `tool-ban`, `aim-ban`, `speed-ban`, `behaviour-ban`, `browser-evade`, `ban-evade`, `evade-ban`.

## 2. Local guard verification (Firefox/SpiderMonkey, 127.0.0.1 + 127.0.0.1.nip.io)

Harness imported live guard, constructed `Qe` with probe like game main, ran game-`.js` rAF loop, called guard init functions (`Tn`, `pn`, `mn`), ticked `Qe` 8x, captured findings + console warnings.

| Mode | Guard | rAF override | Findings | Warnings |
|---|---|---|---|---|
| baseline | live | none | [] | [] |
| current | live | timer rAF override (v0.4.0 code) | [] | [] |
| patched-baseline | one-edit patched | none | [] | [] |
| patched-current | one-edit patched | v0.4.0 timer rAF override | [] | [] |
| patched-fixed | one-edit patched | native-timer rAF override + non-enum flag | [] | [] |

Result: with no pro features, guard's client checks stayed clean; bound rAF passes `patchedNatives` (`[native code]` string) even when `Jt(window)` is disabled. v0.4.0's 4-edit patch (allowlist + host flag + debugger + foreign-watch) was already digest-neutral (`check-patch-digest`: 4 edits, none inside attested fn), but forcing host flag true exposed game debug handles (`window.__pb`, `__pb*`) unnecessarily.

## 3. Likely real ban cause

`bundle/browserId-CSbIHQT1.js` creates a 12-hex browser id stored in **localStorage `pbweb.mac` + cookie `pbweb_bid`**, reused across launches. GM panel recon (`docs/GM_PANEL_RECON.md`) records:
- `browser-evade` = auto-ban when a banned account's browser id is seen again.
- `ban-evade` = new account on same IP if the browser page shows any mid-level signal once.

v0.4.0 cleared only `SharedPreferences` license key at startup; it did **not** reset GeckoView site data before opening the game. Installing the new APK over the old package preserves GeckoView storage (`pbweb.mac`/`pbweb_bid`), so a new key/account on the same emulator was tied to the banned browser id -> `browser-evade` auto-ban even with zero pro features and a clean guard. The same IP can additionally trigger `ban-evade`.

## 4. v0.4.1 changes

- Guard patch reduced to **one top-level, attested-neutral edit**: disable the top-level foreign-code watcher call `try{Jt(window)}catch` -> `try{void 0}catch`. No allowlist/host-flag/debugger edits; no function body touched. `window.__pb` debug handles no longer exposed.
- rAF unlock kept; `__pbUnlockedRaf` is now a non-enumerable own property, not a new `Object.keys` global.
- Before opening the game after key activation, native clears GeckoView data for base domain `shootingpoint.xyz` with flags `COOKIES | DOM_STORAGES | AUTH_SESSIONS` (Discord cookies on discord.com are untouched). Next page load generates a fresh random `pbweb_bid`/`pbweb.mac`; stale game login/session cookies are removed too. Fallback opens after 5s if clear hangs.
- `UNBAN BROWSER` button still does full `ClearFlags.ALL`.

## 5. Remaining risks / test guidance

- Test on a **new key / fresh account** after installing v0.4.1 and entering key (auto wipe runs before game).
- If still auto-banned on same PC/IP, switch IP (mobile data/VPN) for test; `ban-evade` can still link same IP if any mid-level signal or old state is seen server-side.
- `-emu` APK on BlueStacks/LDPlayer still has residual server telemetry mismatch (9003 GPU/perf, 9030 device kind, 9096 browser-integrity bitmask; GeckoView/Firefox lacks chrome/webview bits and emulator may expose host GPU). Prefer real ARM device for definitive test.
- Do not reuse banned accounts; do not open DevTools/F12 in game browser.


## 6. v0.4.1 artifacts

- `payload:android:latest`: 7,720 B SHA-256 `2eb7b20e0dab95c24a5b2ca8740888604e9f0e2f27c656d6ec60b7f2895479a3` (read-back verified); plain 7,684 B sha256 `c085f62caea07f2f6b16d5f80a3ee8bf0fd098ef4ec70a98b4cba6e258f3673a`.
- `dist/PBStealthGecko-v0.4.1.apk`: 169,265,140 B SHA-256 `e1befe36ba33ea12397c3f8f24ea10f67e78d6ccf2d25ca6e2aa692a94f4c14d` (ARM vc116).
- `dist/PBStealthGecko-v0.4.1-emu.apk`: 251,857,959 B SHA-256 `f0862c93f0485ee347f6e36dac60ccf3f27ef32155aff5f1cd92aa8cea57f489` (emu vc117).
- Guard patch live test: `slotCore-BR0xPf0R.js` 56,219 -> 56,215 B, `ok:true`.

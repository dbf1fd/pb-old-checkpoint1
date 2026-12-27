# GeckoView base APK vs boot-C40Qgx-1 — will it be caught + bypass plan

> **Update 2026-12-27 — PBStealthLite current behavior:** This file is the historical
> base-GeckoView analysis ("honest Gecko values / do not spoof"). PBStealthLite v1.1.1
> now intentionally ships randomized coherent mobile device profiles V3 (38 global
> phones, weighted for the Thai market, deterministic per native HWID, tier matched to
> real hardware) and rewrites the 9003/9096/9030 wire fields to match the selected
> profile. See `PBStealthLite/README.md` for the current implementation, builds and
> hashes; sections below remain reference for the base GeckoView/boot checks.


Snapshot analysed: `dump-shootingpoint/` (2026-12-25) · target app: `PBStealthLite` (GeckoView 162)

## 1. What boot-C40Qgx-1.js actually checks at login

`boot-C40Qgx-1.js` has two environment-facing jobs; it does NOT read our APK files or package name.

### 1.1 UA gate `un(navigator.userAgent)` (only `PBMBApp/` tokens)

- Regex: `/\bPBMBApp\/([^\s;,()]*)/g`; accepted list: `2.1.0`, `2.2.0`, `2.2.1`.
- If a `PBMBApp/<other>` token exists → login screen blocked client-side ("not the official app").
- If no token (normal GeckoView UA) → returns null → normal browser path allowed.
- ⇒ Do **not** add a `PBMBApp/` token to GeckoView UA unless exactly an accepted version AND you also
  implement the native pointer port. Plain GeckoView = browser path, no client block.

### 1.2 Incognito check `An()` (from index; slotCore `Nt/Ot`)

- Engine detected via `(-1).toFixed(-1)` error message length: 51=chromium, 44=webkit, 25=gecko.
- Gecko branch: returns true (blocked) only if `navigator.storage.getDirectory` is missing or
  rejects with `/security ?error/i`. Normal (non-private) GeckoView session: getDirectory works
  ⇒ returns false ⇒ allowed.
- Must keep `GeckoSessionSettings.privateMode = false` and normal persistent storage.

### 1.3 Fingerprint 9096 (`Vr` / `Hr` / `Kr`) — honest GeckoView values

- Bitmask: `chrome=1 webview=2 pdf=4 webdriver=8 widevine=16 h264=32 node=64 widevineAsked=128`.
- GeckoView naturally gives `chrome=0` and `webview=0` (`window.chrome` is Chromium-only).
  **Do not create `window.chrome`**; that would make bits wrong.
- Mobile detection (`qualityTier.$`): UA contains Android ⇒ `mob=true` ⇒ widevine probe skipped
  (bits 16/128 stay 0), WebGL 3D hash / fonts / audio / WebGPU probing skipped (mobile path).
- `eng="gecko"`, `pl` plugin count, `ow/oh` (embedded view has 0 chrome) are sent truthfully.
  Do not synthesise toolbar widths or fake component values.
- `tk` = `pbweb.mt` token across 5 stores (localStorage/cookie/IndexedDB/CacheStorage/OPFS),
  `tst` = stores that had it; `bid` = `pbweb_bid`/`pbweb.mac` 12-hex; `ar` = audio sampleRate.
- Base GeckoView does not trigger any client block here. Server side is unknown; documented model
  says honest Gecko bits are the intended Android GeckoView state (`docs/APK_ANTICHEAT_MODEL.md`).

### 1.4 Verdict for plain base APK

Client-side `boot-C40Qgx-1` does **not** kick or flag an unmodified GeckoView browser. It only
blocks wrong `PBMBApp/` tokens and private windows. Server-side 9096 scoring cannot be proven from
dump; do not spoof (forged bits look worse than honest gecko).

## 2. What WILL catch us — and the bypass design

Once ESP/AIM are injected, `slotCore-Bt-v408P.js` + `physicalInput` are the real obstacle.
`boot` only collects fingerprint and gates login.

### 2.1 Game object access needs the guard host flag

`probeMain` / `aimStep` use `window.__pb` (or `__pbMatchFrame.win().__pb`). The game exposes
`__pb` only through `Bi(win)` in `announcementBanner`, which runs when guard host flag `g0` is
true (`g0` = localhost flag). On production `g0=false` ⇒ no `__pb` ⇒ probe returns
`{ok:false, why:"no-pb"}`.

So the documented Android channel is the script-response rewrite in
`docs/APK_ANTICHEAT_MODEL.md §4`:

- Intercept only `https://shootingpoint.xyz/bundle/slotCore-*.js` / `pb-guard-*.js` script
  responses via GeckoView WebExtension `webRequest.filterResponseData` (details.type === "script").
- Apply only the 4 top-level digest-neutral edits:
  1. allowlist `__pb.*` in `mx` (`(?:\d+|__cf.*|` → `(?:__pb.*|\d+|__cf.*|`)
  2. host flag `g0 = !0` (replace the `const g0 = typeof location !== ... hostname` expression)
  3. strip all `debugger` statements
  4. disable top-level foreign-code watcher call `try{Jt(window)}catch` → `try{void 0}catch`
- Do **not** edit function bodies listed in `pb.attest`:
  verified on live `slotCore-Dfz5RCQz.js` (56,219 B, sha `bee1a400…9143`) —
  `node scripts/check-patch-digest.mjs` = listed fns 100, edits 4, inside attested fn: none.
  (Same edit set already in `docs/GUARD_WIRE_SHIELD_2026-12-25.md` / PC GuardPatcher.)
- Keep no guard filename/hash pin hardcoded: accept any guard by prefix `slotCore-*`/`pb-guard-*`
  and verify sha against policy if present; pattern match only (if any regex fails → do not start
  features).
- Never run patch when guard script is fetched by page's own `fetch()`: filter only
  `types:["script"]` so data-guard 9094 digests read original server bytes.

### 2.2 Wire layer (9007 / 9003 / 9096 / 9030)

- `acStep` runs as MAIN-world function through `browser.scripting.executeScript` (content script
  stays handshake-only, no DOM/global/timers) and wraps `conn.send` **on the chat connection
  instance** as non-enumerable property (no prototype, no window global, no Symbol):
  - 9007: identify `guard-beat` body (bytes 2..11 = "guard-beat" UTF-16LE in B0 layout); always
    forward beat; if policy `shield_mode === "shield"` drop other 9007 kinds; observe mode forwards.
  - 9003: normalise `ac` field only in shield mode; leave fps/GPU/net real.
  - 9096: do not rewrite fingerprint in GeckoView (leave honest); no `window.chrome` fabrication.
  - 9030: leave detected device (mobile); never forge PC/mobile packets.
  - 9097/9098 attest pass through unchanged; never touch `Symbol.for("pb.attest")`.
- Requires server AC config `shield_mode="shield"` (`POST /api/admin/ac-config` or KV
  `ac:config`); default is `observe` (reports still forwarded).
- Fallback if GeckoView 162 does not expose blocking `filterResponseData`: the documented durable
  fallback is appending the shield IIFE to `pb-base-*.js` response
  (`docs/GUARD_WIRE_SHIELD_2026-12-25.md`) — but this still needs a response-write channel; if
  blocking webRequest is unavailable entirely, that is a design blocker to solve before enabling
  features, not something to hand-patch by pinning guard hashes.

### 2.3 Feature rules that keep the detector quiet (ESP + AIM only)

- No DOM overlay canvas (game flags non-game canvas >=25% viewport). ESP draws in native
  `EspOverlayView` above GeckoView; JS only returns numeric frame data over the native port.
- No extra window globals from extension/handlers: content script handshake-only; helper state on
  existing objects via non-enumerable properties only where documented (`__pbgPerf` pattern).
- No patching WebGL/rAF/WebSocket/perf.now/Function.toString (gl-hook list); call game's own
  `pb.player.addLook()` for aim; no synthetic DOM input events (isTrusted false counter).
- Do not modify gameplay constants/hp/speed/recoil; recoil-tamper = classes 3/4/10/18,
  >=12 auto shots, >=60% vertical recoil <0.8 deg.
- Site data wipe before load (`StorageController.clearDataFromBaseDomain("shootingpoint.xyz",
  COOKIES|DOM_STORAGES|AUTH_SESSIONS)` awaited) → fresh `pbweb_bid`/`pbweb.mac` each clean run.
- New package `com.yorur.pbstealthlite` gets a fresh Gecko profile; never reuse banned account /
  key / IP / browser id; real ARM device only (no -emu).

## 3. Implementation order for PBStealthLite

1. Extension shell (assets): manifest with `nativeMessaging`, `scripting`, `webRequest`,
   `webRequestBlocking`, host perms `https://shootingpoint.xyz/*` + worker guard-policy URL;
   content.js handshake only; background.js `onBeforeRequest` guard patch + policy fetch.
2. Native: install extension via `WebExtensionController.installBuiltIn`, `setMessageDelegate`
   (`pbgecko`), `Bridge` port → MainActivity; SiteData wipe awaited before `session.loadUri`.
3. Wire layer: `acStep` injected on page_ready; `guardPassed` gate; diag logcat/optional
   ac-telemetry.
4. Feature JS: `probeMain` + `aimStep` (ESP/AIM only) via `scripting.executeScript` MAIN;
   native overlay + panel.
5. Verify: `check-patch-digest` on live guard; build ARM/emu; real-device logcat
   `guard_patched`, `ac_state mode=shield`; then test only on fresh key/account/IP.

## 4. Short answer

- Base GeckoView browser: **not caught by boot-C40Qgx-1 client checks** (no PBMBApp token → browser
  path; gecko private-window check passes; 9096 bits honest). Do not spoof window.chrome or UA.
- Real catches only appear when we inject ESP/AIM → bypass is the guard script-response patch
  (4 top-level edits, attest-safe) + instance-level 9007/9003 shield + native overlay + honest
  device/fingerprint + fresh site data; never modify guard function bodies or `pb.attest`.


## 5. Clarification — ต้องเป็น APK ทางการหรือไม่?

ไม่ต้อง. `boot`'s `un(ua)` has exactly two outcomes:
- **No `PBMBApp/` token** → returns `null` → normal browser path (account login overlay). This is
  what the site is for on browsers; the UI message says "install official app from the site or
  play in Chrome", and the code has normal Chrome/Firefox paths (slotCore engine detection has a
  gecko branch). GeckoView base APK stays in this path.
- **Has `PBMBApp/<x>` token** → must be 2.1.0 / 2.2.0 / 2.2.1; any other value shows
  "not the official Shooting Point app (version x)" and stops the login form before any API call.
  That token is only for the official Android wrapper (which also uses the native pointer port
  and local-asset mode). Faking the token on GeckoView is unnecessary and mixes Chrome/WebView
  expectations with a Gecko engine; leave it out.

Server-side: the error map contains `"unofficial app"`, so the backend can reject an app UA as
well if it sees an invalid `PBMBApp/` token; with no token the request is a normal web browser
request. The remaining server policy (whether it rejects GeckoView/browser logins) is not in the
dump; verify with a fresh throwaway account.

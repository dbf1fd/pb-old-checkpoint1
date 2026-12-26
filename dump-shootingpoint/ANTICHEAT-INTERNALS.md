# ShootingPoint (shootingpoint.xyz) — Client Anti-Cheat Internals

Snapshot: 2026-12-25 (dump dir `dump-shootingpoint/`). Scope: only files under `dump-shootingpoint/`.
No server code, no source maps. Live bundle names/hashes are content-versioned and change on redeploy.

---

## TARGET

- URL: `https://shootingpoint.xyz/` — "Point Blank — Web" (Three.js + Rapier WebGL FPS, mobile + PC).
- Dump: login page / shell + eager chunks. The match runs in a same-origin iframe
  (`pb-match-frame`, host API `window.__pbMatchHost`); match-only chunks were NOT captured.
- Extra origin: `https://assets.shootingpoint.xyz` (R2 asset mirror, chosen by
  `GET /api/game/asset-source` + `pb.assetBucket` 0-99). `PBMBApp/` UA forces local assets.

## BUILD / COVERAGE

Deobfuscated artifacts (this session): `_analysis/slotCore-Bt-v408P.deob.js`,
`_analysis/slotCore-Bt-v408P.deob.pretty.js`, scripts `_analysis/deob.mjs`, `_analysis/pretty.mjs`.

```
slotCore-Bt-v408P.js      56219  sha256 39cdd463f79aebca4926bb3892ef90200569f0340963762653c9895e9632c225
boot-C40Qgx-1.js         125305  sha256 680285d1ee792ba6d03bcc506c33f44be9ee4f547adf9652891c0ae35ef2860a
index-D6QME7mf.js         12932  sha256 ab64c83a235a534a814d157888a5488205362ac24ef87bc3c60f6ae20735fb65
pb-base-C8BTsFbo.js       41902  sha256 a5eb81a7b285f40f50d97cd73b9078e6b2b3ff2265987c28754735221cf0f308
storage-HbYdYfWj.js       28072  sha256 d90dab2694dc69f7fd7caf976fc63547a64c962ce23bd896f014c9cb9f377b8b
roomClient-eF-H2jZB.js    56285  sha256 3d42b12777cb261837bd9b13a28a929e6e619693d37fe5ec0e301fcfdd49b561
physicalInput-BnRY6vV2.js 19418  sha256 758bc06557a045c62bcac37c612b3d91285a8dd7611395f3955ce039efd19004
roomInputDevice-B6grv0tJ.js 11546 sha256 503c717430fd0822f73d2f256f1a3342b322bcb2688582796fe2105c8848c138
perfReport-DHx5Y-RB.js   119825  sha256 9a2a84a26b53482a4a71f74fc133033f8ba6feba2f3516bd4bf29ecd5d36a27e
announcementBanner-CqmEvAox.js 136002 sha256 6d08377cdc287033b25e8fc49592b6801a0879fbfbeba396d55a96aff613cf53
accountApi-BFHYjXOx.js     6685  sha256 9ecc2ae15c056c8af5140c2bc05a0815a6044ea9a892e43ef12564b3db8f0eec
```

`slotCore-Bt-v408P.js` is javascript-obfuscator output (base64 string array + rotation + `c()/L()/x()`
decoder proxies). Decoded map: 590 strings, 269 rotation shifts. All anti-cheat logic is readable after
decoding; no wasm crypto obfuscation. `roomInputDevice` is not obfuscated.

**Not in dump (referenced by __vite__mapDeps, never loaded while capturing login page):**
`main-DWXftEfY.js`, `matchPage-B9CRuuTR.js`, `services-DnW1QNiY.js`, `app-Cl9BRX1y.js`,
`app-55ULyyRO.js`, `sharedRenderer-Dm0ZdL8n.js`, `session-DYFFujp8.js`,
`lightMatchTransport-TOTfdSf1.js`, `lockPointer-OIWFREhh.js`, `touchControls-CnVCaihu.js`,
`rendererListeners-VTlcZUCi.js`, `netAdapter-BXLNkzlO.js`, `reportPopup-B1scXSBH.js`, etc.
Consequences:
- The probe object passed to `ClientSentinel` (`new Qe(probe)`) is created in a missing chunk;
  what feeds `hp/maxHp/speed/gl/alive/live/visible/authoritative/untrusted/playerRoots/canvases`
  and `perfReport.sentinel` (`ac` field) is not visible here.
- Who instantiates `ClientSentinel` / `GuardBeatTimer` and how `pb.attest` / `GuardBeat` is wired
  into match lifecycle is in the missing match/main chunks.
- Server ban policy is not present.

## PROTECTIONS (client-visible)

### 1. Module registration / attestation registry (`pb.attest`)

- Every bundle script ends with a self-registration:
  `(globalThis[Symbol.for("pb.attest")]??=new Map).set("bundle/<file>", [ ...function refs... ]);`
  (60+ modules; keys are exact bundle filenames).
- `slotCore` `tt()` walks `window[Symbol.for("pb.attest")]` and up to 16 child frames
  (`frames` arrays, depth <=2). `V(fn)` uses captured `Function.prototype.toString` +
  `Reflect.apply` (immune to later `toString` hooks).
- `slotCore` `mn()` installs a responder on every connection: request opcode **9097**,
  reply opcode **9098**. Request wire format (`Ne`):
  ```
  u8  type = 2
  u8  op      0=Prove, 1=Locate, 2=Dump
  u32 LE id
  u8[16] nonce
  u8  pathLen (<=120; must match bundle/[A-Za-z0-9._-/]+\.js, no "..", no "//" for op != Prove)
  u8[pathLen] path (ASCII)
  u8  realm   (index into matching frame maps)
  u16 LE pick
  ```
  Reply (`hx`):
  ```
  u8  type = 2
  u8  op
  u32 LE id
  u8  chunkCount (<=200)
  per chunk: u8 pathLen, u8[pathLen] path, u16 count, u8 proofCount (<=4),
             proofCount * 12 bytes
  u16 markCount, markCount * u8[4]
  u16 dumpLen (UTF-16 code units), UTF-16LE dump
  ```
  - Prove: per map frame f, per path: `digest = SHA256(concat(u32 LE len + utf8(String(fn))))`
    over <=6000 functions; proof = `SHA256(nonce16 || digest)[0:12]`.
  - Locate: mark per function = `SHA256(utf8(String(fn)))[0:4]`.
  - Dump: `String(fn)` truncated to 6000 chars.
- Store trap `Zx` on `window` and `parent` around `Symbol.for("pb.attest")` Map:
  getter accesses to map entries count reads; >=20 reads or any write =
  `heap probe / attest probe / attest keys` (strong automation markers).
- `window.__pbAttest` is exposed only when debug flag `g0` is true (localhost / 127.0.0.1 / ::1 /
  *.localhost). On prod absent.

### 2. Signed telemetry channel (opcode 9007)

All guard beats and cheat self-reports go through `ax(connection, 9007, payload)`:
- Connection = `ChatClient.connection` (`pb-base` ChatClient.attach(conn) sets `conn`).
- Connection info comes from CONNECT_ACK (2306): `{sessionId u32, sessionSeed u16, modulus[],
  exponent[], serverKey, clientKey}`.
- HKDF key:
  ```
  IKM  = modulus || exponent || u16 LE sessionSeed || u32 LE sessionId
  salt = empty
  info = "pb-ac-telemetry-v1" (UTF-8), hash SHA-256, 32 bytes
  ```
- Per message: `nonce = ++telemetrySigner.nonce` (starts 1 per connection info).
  `HMAC = HMAC-SHA256(key, u32 LE sessionId || u32 LE nonce || payload)[0:16]`
  (imported as 32-byte key, result truncated to first 16 bytes).
- Frame sent: `payload || 0xA1 || u32 LE nonce || hmac16` (21-byte trailer).
  Magic first byte only in trailer; payload itself has no magic.
- If connection closed or not chat-attached, send silently returns false / drops. Signer cached
  on `connection.telemetrySigner` per info object.

Cheat report payload `B0(event, detail, kick)`:
```
u8  kick (0=report, 1=kick)
u8  eventLen, ASCII event
u16 detailLen (<=300 chars), UTF-16LE detail
```
(Initial writer capacity 8 + len + 2*detailLen; no extra type byte.)

Guard beat call: `B0("guard-beat", beatString, 0)`; cheat: `B0(kind, detail, 0)`.

### 3. GuardBeatTimer (class `tn`, export `G`)

- `start()`: `setInterval(1000)` + `visibilitychange` listener.
- Beat every **Y0 = 10000 ms** and immediately on visibilitychange->hidden.
- `activeMs`: accumulates `min(2000, max(0, t - lastAt))` only while visible && wasVisible &&
  `probe.live()` && `probe.alive()`.
- Beat string (`se`), exact:
  ```
  "v1 s=<seq> n=<checks> a=<activeMs> h=<hidden?1:0> g=<guardProbes>"
  ```
  `seq` starts 1; `checks` = probe.checks(); `guardProbes` = `me()` = parent frame's
  `__pbGuardN` (seconds counter maintained by devtools guard on parent page), else -1 on top level.
- `hidden()` = !(probe.visible?.() ?? (typeof document==="undefined" || !document.hidden)).
- Sent over 9007 signed channel; top-level login page has no beat until a consumer starts it.

### 4. DevTools / console guard (`Tn`, run from index entry)

Called unconditionally at index module init (localhost skips via `y0`).
- Captures `keydown` (capture): blocks F12, Ctrl/Cmd+Shift+I/J/C/K, Ctrl/Cmd+U, Alt+Cmd+U
  (`preventDefault + stopImmediatePropagation`), blocks `contextmenu` except on
  input/textarea/select/contenteditable.
- Global 1s interval increments `window.__pbGuardN` (non-enumerable getter) and runs two probes:
  - **Debugger probe** (`ge`): `new Function("debugger;\n//"+rand)` measured with
    `performance.now()`. Fires if elapsed >= **300 ms** and (>=**1000 ms** immediate OR **2** hits).
  - **Console probe** (`ze`): only when `navigator.maxTouchPoints <= 0` AND
    `matchMedia("(pointer: fine)").matches` (`Te(window)` returns false on touch devices).
    Times `console.table(24 objects)` against baseline `Ce()` (min tick over 5 pairs);
    sample >8x baseline for 3 hits. Persists min sample in localStorage `pb.cq.v1`
    (stored-vs-now x>=20*max(grain,stored) for 5 hits also trips).
- On detection: `sendCheatSelfReport("devtools", "DevTools open on the game page (<probe detail>)", false)`
  -> signed 9007 event `devtools`, then `location.replace(location.origin + "/")` after **150 ms**.
  Single shot per page (`Q` flag). Runs even before login; if chat connection absent, report is lost
  but reload still happens.

### 5. Incognito / private-mode guard (`An`, `Nt`, `Ot`) — index before boot

- Engine fingerprint from `(-1).toFixed(-1)` error message length:
  51 -> "chromium", 44 -> "webkit", 25 -> "gecko".
- chromium (and not `navigator.brave`): `navigator.storage.estimate()` quota;
  fails if quota <=0 or `quota < 2 * (performance.memory.jsHeapSizeLimit ?? 2^30)`.
- webkit: `navigator.storage.getDirectory()` / storageWritable; gecko: security error regex.
- `An()` returns true within 1500 ms => index renders localized "cannot play in private window"
  screen and stops boot. Localhost always false.

### 6. Data guard (`pn` / table + script integrity, pb-base 9094/9095)

Starts from index (`N()`). Every **1000 ms** checks if chat connection changed.
- Constants: REQ **9094**, ACK **9095**, row type `Table=0, Script=1`; digest = SHA-256 first
  **16 bytes**; verdicts `Unknown=0, Current=1, Older=2, Foreign=3`; action `None=0`;
  batch <=96 rows; path <=160; ack wait 3000 ms.
- Wire: req body: `u8 type=1, u8 rowCount, rows[u8 kind, u8 flags(bit0 again, bit1 origin),
  u8 pathLen, ascii path, u8[16] digest]`. ACK: `u8 type=1, u8 action, u8 count, count verdict bytes`.
- Tables (`un`): queued raw table captures from fetch; send digests. If verdict not Current/Unknown
  -> refetch via originFetch at `<origin>/assets/<path>?pbSeries=<series>&pbg=<rand>` (no-store,
  same-origin) -> digest -> send again with again=1; if second verdict Current -> `swap(name, bytes)`
  (replaces table data in memory). Null ack aborts and retries next connection change.
- Scripts (`_n`): collects `script[src]` + `link[rel=modulepreload]` + performance resource
  entries whose URL path matches `bundle/[A-Za-z0-9._\-/]+\.js`; fetch force-cache, digest first 16,
  send kind=Script; on Foreign refetch with cache:"reload" and re-submit. Sends every >=**30 s**
  (and >=4 s after table pass). Foreign scripts cannot be swapped, only reported.
- Purpose: detect proxy/extension/CDN modification or stale files. A bit-exact normal browser fetch
  yields only Current/Unknown.

### 7. ClientSentinel (class `Qe`, export `C`) — client-side cheat detector

Constructed in missing match chunk with a probe object. Constructor calls `Mx()` which
freezes `w0` (Be movement/damage constants) and `F0` (Kt gameplay constants); captures
`baseline = JSON.stringify([w0,F0])`; records start canvases; starts ClockWatch (unless clock:false).

`tick(t)` runs when probe says visible && live && alive, at most every **S = 250 ms**.
State resets if gap >4*S. Per tick:
- **input-synthetic**: accumulates `probe.untrusted()` map; when total >= **5** reports
  `input-synthetic` with per-type counts once.
- **time-tamper**: ClockWatch every 10 s hires Worker via Blob
  (`onmessage`: `postMessage([e.data, performance.now()])`), compares page perf/Date deltas
  vs worker perf. Flags when |pageRate/workerRate - 1| > **0.15** for **2** windows
  (window 10 s; valid worker delta between 5 s and 30 s). Skipped when probe.authoritative is true.
  Detail: `page clock X % / Date Y % off a Worker's clock over 2 x 10 s`.
- **const-tamper**: `JSON.stringify([w0,F0]) !== baseline`.
- **hp-tamper**: probe.maxHp() !== expectedMaxHp (captured in constructor), or hp > maxHp+1
  for **2** ticks.
- **speed-tamper**: alive&&live speed > `w0.run.front*1.6` (= **10.4 m/s**) for **4** ticks
  (reports "for 1.0 s (limit 10.4)").
- **gl-depth**: probe.gl() `isEnabled(DEPTH_TEST) && getParameter(DEPTH_FUNC) === ALWAYS`
  for **8** ticks (wallhack depth override).
- **recoil-tamper**: probe reports automatic-weapon shots class in {3,4,10,18};
  once shots >=**12** and >=**60%** have vertical recoil <**0.8 deg**, reports
  "N of M automatic-weapon shots with the vertical recoil under 0.8 deg (no recoil)".
- **gl-hook** (every >=**10 s**): `Lx(scope,parentScope)` compares WebGL/WebGL2 methods
  (`drawArrays, drawElements, drawArraysInstanced, drawElementsInstanced, uniformMatrix4fv,
  uniform3fv, depthFunc, depthMask, enable, disable, useProgram, shaderSource, getParameter,
  readPixels, bufferData, texImage2D`), `WebSocket.prototype.send`, `RTCDataChannel.send`,
  `EventTarget.prototype.dispatchEvent/addEventListener`, `MouseEvent`, `PointerEvent`,
  `requestAnimationFrame`, `performance.now`, `Element.prototype.requestPointerLock`,
  `WebSocket`, `Function.prototype.toString`, plus parent page `WebSocket` / `ws.send`.
  Any function not native and not marked with symbol `pb-own-hook` -> report `gl-hook`
  "patched: ...". (Site's own wrappers carry the symbol via `H0`.)
- **pageSignals** (every >=**10 s**):
  - **proto-tamper**: for each player root with own `updateMatrixWorld`, if it differs from
    the game's wrapped function (`Ta`) and is not `pb-own-hook` -> report.
  - **extra-canvas**: DOM canvases not created by game at start and >=**25%** of viewport
    (overlay heuristic: >=90% viewport + fixed/absolute + pointer-events:none). Game canvases
    registered via `registerGameCanvas(zt)` are exempt. Reports size strings e.g. `1280x720#id`.
  - **chams-material**: traverse <=2000 meshes of player roots:
    - material `colorWrite !== false` and `depthTest === false` unless marked FX no-depth (`Tt`)
    - or `depthFunc === THREE.AlwaysDepth` unless marked chara material (`St`, set by `At`)
    - skinned mesh material not chara-marked -> if seen in two consecutive scans
    Reports `"<type> depthTest off"`, `"<type> depthFunc ALWAYS"`, or
    "N player body material(s) the character loader did not make: <types>".
  - **automation** (`automationTraces`):
    - heap bait traps (`Vx`: Proxy/getter decoy maps `slot1..slot7` with fields
      kind/id/name/team/hp/maxHp/armor/helmetLost/alive/networkVisible/weaponName/weaponId/
      visual/pos/crouch/airborne) — any get/has/keys/desc access increments count -> "heap probe".
    - attest store trap (see #1).
    - Symbol scopes [window, parent]: tool symbol names matching `sffx.|pb.pmap.|pb.ui.|sf.p`
      -> "tool symbols"; new symbols not in baseline -> "new symbols"; symbols whose value
      matches scene regex -> "new symbols".
    - `navigator.webdriver === true` -> "navigator.webdriver".
    - Chromium UA: `Object.getOwnPropertyDescriptor(Navigator.prototype,"webdriver")` missing ->
      "webdriver removed"; non-native getter -> "webdriver getter replaced".
    - own property names on window/document matching:
      `$?cdc_\w+ | $wdc_\w* | __playwright* | __pw* | playwright* | __puppeteer* | puppeteer* |
      __webdriver* | __selenium* | _selenium | callSelenium | _Selenium_IDE_Recorder |
      __driver_\w+ | __fxdriver* | __lastWatir* | _WEBDRIVER_ELEM_CACHE | callPhantom | _phantom |
      __nightmare | domAutomation | domAutomationController`
    - `<html>` attributes `webdriver`, `selenium`, `driver`.
    - Reports when findings exist; refreshes if strong count (>=`heap probe|attest probe|attest keys|tool symbols`)
      increases up to 4.
  - **unknown-global**:
    - Baseline = `Object.keys(window)` captured at slotCore module load.
    - allowlist regex: `^\d+$`, `__cf*`, `_cf*`, `__THREE__`, `webpackChunk*`, `turnstile`,
      `onloadTurnstileCallback`, `dataLayer`, `gtag`, `google_tag_.*`, `_ga*`,
      `__REACT_DEVTOOLS_.*`, `__VUE_DEVTOOLS_.*`, `__REDUX_DEVTOOLS_.*`.
      `^__pb.*$` is allowed only when debug flag `g0` (localhost) is true.
    - New keys (not baseline, not allowlist) count; **>=3** triggers report listing up to 8 keys.
    - Scene handles: any new global whose function source (first 20k chars) matches
      `matrixWorld|projectionMatrix|updateMatrixWorld|uniformMatrix4fv|__THREE__|\.scene\b`, OR
      (for baseline keys with data descriptors) object graph up to depth 4 / 160 nodes / 24 keys per
      level reaches a THREE.Object3D or matching function values.
      Any such "holding the scene" triggers report.
    - Tool traces (`tools`): global own names matching
      `^__(esp|espOpt|silent|silentRmb|silentKey|chams|chamsKey|norecoil|nrInput|nrKey|menu|menuKey|menuRef)$`,
      or exact `__pb` when !g0; DOM ids `__pb_esp`, `pbm`, `pbm-mini`; localStorage keys
      `pb_silent_v1`, `pb_chams`.
  - **foreign-code**:
    - Two token buckets `P0` (40 tokens max, refill 6/s) and per-row dedup; capture wraps
      `setTimeout/setInterval/requestAnimationFrame`, `HTMLCanvasElement.prototype.getContext`,
      and listens (capture) to keydown/keyup/mousedown/mouseup/mousemove/pointerdown/pointerup/
      pointermove/touchstart/touchmove/touchend/click/wheel. Also MutationObserver on
      documentElement/head/body: new inline `<script>` (non JSON/importmap/speculationrules)
      or new external script -> record as foreign code.
    - Stack walk collects script URLs; URL filter:
      - `challenges.cloudflare.com` / `static.cloudflareinsights.com` ignored
      - same host + path matching `\.(m?js|tsx?|wasm)$` or starting `/cdn-cgi|/@vite|/@fs|/@id|node_modules|src`
        -> ignored (normal module code)
      - same host other path -> `"inline"`
      - other http(s) host -> `"url <host><path>"` (truncated 90)
      - extension:// -> `"ext <host>/<file>"` or `userscript \"name\"`; other protocols -> protocol
    - `input` events with `event.isTrusted === false` are recorded as foreign code with
      `input` tag (the listener itself runs on all input event types).
    - First `getContext("2d"/"webgl")*` call stack recorded once per canvas from foreign frames.
    - Up to 24 distinct handlers retained; report throttled to 1 row per 15 s, max **6** rows
      per page, each row once with key from|hash|hasInput.
    - Detail format: `foreign code: <from> | via <via> | [input <n> |] <fnv1a-hash>/<len> | <first70chars>`.
    - Note: any JS-injected helper that calls timers/listeners/input synthesis will appear as
      `inline` (from same-origin path) or `url ...` (other origin), even without modifying game code.
  - **devtools** handled by #4 with report kind `devtools` (kick=false flag still hard reloads page).

Only probes' return data exists in dump; actual instantiation depends on detached match chunk.

### 8. Environment fingerprint (opcode 9096, boot)

Sent once per page load (unless page-transfer resumed) **4 s** after boot when connection open;
JSON UTF-16LE in body `u16 charLen + UTF-16LE JSON`; trimmed to **2900 chars** by `xr` by
progressively deleting: wk.ua duplicate, wk.gr, wk, br, gw, gv, ua truncated 120, gr truncated 80,
ua, gr. Flags bitmask `bb`:
```
chrome=1  webview=2  pdf=4  webdriver=8  widevine=16  h264=32  node=64  widevineAsked=128
```
Collection (mobile flag `mob` true skips WebGL 3D hash, fonts, audio, WebGPU, widevine probe):
- System: `hc` hardwareConcurrency, `dm` deviceMemory, `pf` platform, `ua`, `lg` languages,
  `tz` timezone, `tzo` timezone offset, screen `sw/sh/aw/ahh`, `cd` colorDepth, `dpr`,
  `tp` maxTouchPoints; `br` = sorted `userAgentData.brands`, `cp` platform,
  `cpv` platformVersion, `ca` arch, `cb` bitness, `cm` model, `cw` wow64;
  `md` = `a<audioin>o<audioout>v<videoin>` from enumerateDevices (500 ms timeout).
- `eng` = engine from toFixed error length; `pl` plugins.length; `ow`/`oh` window frame delta;
  `bb` bits above:
  - chrome bit: `typeof window.chrome == "object"`
  - webview bit: `window.chrome?.webview` (WebView2 marker)
  - pdf bit: `navigator.pdfViewerEnabled`
  - webdriver bit: `navigator.webdriver`
  - node bit: `window.process.versions.node` or `window.require`
  - h264 bit: `MediaSource.isTypeSupported('video/mp4; codecs="avc1.42E01E"')`
  - widevine bits: only when `!mob`, brand matches Chrome/Edge/Opera, requestMediaKeySystemAccess
    "com.widevine.alpha" within 800 ms; sets widevineAsked(128), failure clears bit 128
    (`o &= -129`), success sets 16.
- Desktop only: WebGL `gr` unmasked renderer, `gv` vendor, `gp` hash of ~40 GL parameters +
  shader precision formats, `ge` hash of supported extensions, `gn` count;
  WebGL program with deterministic shaders + readPixels -> `r1/r2/r3` hashes (fnv1a-ish `pn`);
  2D canvas art (text/Thai/arcs/multiply) -> `c2` hash (always);
  font presence list (119 names, measureText delta) -> `fl` hash + `fn` count (desktop);
  OfflineAudioContext triangle+compressor rendering -> `ah` hash (desktop);
  WebGPU adapter info `gw` (desktop); Worker with OffscreenCanvas WebGL renderer ->
  `wk` object {hc,dm,pf,lg,tz,ua,gr} (all).
- Token `tk`: 32-hex device token `pbweb.mt` replicated across 5 stores (majority vote, 400 ms
  each): localStorage `pbweb.mt`, cookie `pbweb_mt` (Max-Age 315360000, SameSite=Lax, Secure on
  https), IndexedDB db `pbweb-mt` store `kv` key `mt`, CacheStorage `pbweb-mt` path
  `/__pbweb_mt`, OPFS file `pbweb.mt`. `tst` = ids of stores that already matched chosen token
  when read; random token generated if none.
- `bid` = browserId (12 hex; see #9); `ar` = audio context sampleRate.

### 9. browserId (`browserId-CSbIHQT1.js`)

- Cookie `pbweb_bid` and localStorage `pbweb.mac`, value = 12 hex chars, random first byte
  `(b0 & 0xFE) | 0x02`; persisted 10 years in cookie (SameSite=Lax; Secure on https).
- If localStorage/cookie differ or absent, one is rewritten. Also sent as the 6-byte `mac` field
  in login packet. Account API register/login body field `browser` = same 12-hex.
- Server error strings include `"this browser is banned"` (registration blocked by browser id).

### 10. Physical input & native pointer bridge

`physicalInput-BnRY6vV2.js`:
- `isPhysicalKey(e)`: `e.isTrusted && !isComposing && keyCode!==229 && key!=="Unidentified" &&
  /^(Key[A-Z]|Digit\d|Numpad\w+|F1..F12|Space|Tab|Enter|Escape|Backspace|CapsLock|(Shift|Control|
  Alt)(Left|Right)|Arrow(Up|Down|Left|Right)|Backquote|Minus|Equal|Bracket(Left|Right)|Backslash|
  Semicolon|Quote|Comma|Period|Slash)$/.test(e.code)` and target not input/textarea/select/contenteditable.
- `isPhysicalMouse(e)`: `e.isTrusted && e.pointerType==="mouse" && (e.type==="pointerdown" ||
  non-zero movementX/movementY)`.
- PhysicalInputState `Ke`: "active" requires trusted mouse AND keyboard events (keyboard+mouse
  flags) plus either fine pointer or seeded state; transitions to inactive after fine pointer lost
  for 3 s. Seedable (`seed(t)`) to true (used for page transfer `physical` flag).
- Blackbox crash/perf reporter: localStorage `pb.blackbox.v1` (in-flight state), outbox
  `pb.blackbox.out.v1` (up to 4 entries, sent via perf socket callback every >=21 s when connected);
  captures stage timeline, frame fps, textures/buffers mem estimates (hooks WebGL, AudioBuffer,
  ImageBitmap, wasm memory), visibility/blur, fetch starts/ends, errors/rooms.
  `installBlackBox` is called from boot; `?memprobe=N` allocates N MB test buffers.
- Error ring: captures window error/unhandledrejection/console.error, scrubs URLs tokens, sends in
  bug reports; max 20 errors of 300 chars.
- **Native pointer port** (`un`): active only when `/\bPBMBApp\//.test(navigator.userAgent)`
  or iOS `window.webkit.messageHandlers.pbPointer`. Inline script in HTML listens first:
  `window.addEventListener("message", e => if (e.source===null && e.data==="pbmb-pointer" &&
  e.ports?.length===1 && !window.__pbPortLive) window.__pbNativePort=e.ports[0])`.
  `un()` sets `window.__pbPortLive=true`, takes port or listens for the message, then installs
  virtual pointer lock:
  - page -> native: string `"lock"` / `"unlock"` / `"hi"`
  - native -> page via MessagePort: `"l1"` (locked), `"l0"` (unlock/fail),
    `"m <dx> <dy>"` (relative move, dx/dy numbers; calls native input callback with false),
    `"b <0..4> <0|1>"` (button; calls callback with true on down), `"w <dir>"` (wheel)
  - overrides `Document.prototype.pointerLockElement` and `Element.prototype.requestPointerLock`
    (reject `NotAllowedError "The app did not capture the mouse"` after 1500 ms without `l1`),
    `Document.prototype.exitPointerLock`.
  - roomInputDevice hooks the native callback -> PC input classification.
- `installBlackBox`, `seedPhysicalInput`, `observePhysicalInput` called from boot:
  boot does `Mn()` (native port install), `Go(lease.touch)`, `Ln(lease.physical)`,
  `jo()` escape guard, `Ho()` touch observe, `Os()`, `Pn()`, `Un()` room input device,
  `Bs(playerId)`, `ao()`, `Ds(settings)`, `Wo({busy})`, plus `Nn({send:...})`.

### 11. Room input / device classification (roomInputDevice + testBots)

- Device enum: `unknown=0, pc=1, mobile=2`.
  Reason enum: `default=0, mouseDown=1, mouseMove=2, key=3, remembered=4, frame=5, unplugged=6, quiet=7`.
  Mouse capability enum: `none=0, attached=1, unsure=2`.
- Stored capabilities: localStorage `pb.room.noMouseSeen.v1` ("1" = no hover/fine pointer);
  sessionStorage `pb.room.pcInput.v2` = `<timestamp>[b]` (b = blind).
- Device capability `H()`: if maxTouchPoints<=0 or no matchMedia -> unsure;
  if `(any-pointer: fine)` or `(any-hover: hover)` -> (noMouseSeen ? attached : unsure);
  else none.
- `installRoomInputDevice`:
  - Initial: remembered lease from page transfer or platform (mobile if
    `navigator` matches mobile UA / quality tier mobile, else pc); determines initial device
    (pc if remembered pc, else platform) and reason (remembered / frame / default). If platform
    is pc and navigator says mobile, starts blind pc lease for 60 s.
  - Trusted mouse only (`isTrusted`, `pointerType==="mouse"`, `isPhysicalMouse`) - non-mouse
    pointer events reset counters and set 1 s touch-echo window.
    - no fine pointer (touch-primary): pointerdown ignored; >=**60** stray moves in 4 s window
      -> PC (reason mouseMove).
    - fine pointer: pointerdown -> PC (reason mouseDown); >=**3** moves in 1.5 s -> PC (mouseMove).
  - Trusted keydown: Key[A-Z]/Digit\d/Numpad\d not in input target -> PC (reason key=3).
  - Native pointer callback (PBMBApp MessagePort): moves -> mouseMove/PC; button down -> mouseDown/PC.
  - PC lease renewal: accepted PC input sets last-pc timestamp; pc->mobile downgrade to mobile
    (reason unplugged=6) after 15 s check if no matchMedia fine pointer; quiet downgrade
    (reason quiet=7) when PC input stale >60 s (if no fine pointer 50 s / after remembered lease).
  - When PC input recorded: sets `pb.room.pcInput.v2`, calls localMouse state, updates
    testBots `localDevice`, fires `reportPcInput` hook.
- testBots wire: `DEVICE_REQ = 9030` body 3 bytes:
  `u8 device(0/1/2), u8 reason(0..7), u8 mouse(0/1/2)`; sent right after `BASE_USER_ENTER_REQ`
  (when deviceReady) and on every device change. Also packets for slot device lists:
  header `21570` (`writeTestBots`) and `17494` (`readSlotDevices`, 18 bytes flags).
- Mobile-only rooms: room flag bit `0x10000` (`65536`) means touch-mobile-only. Client check
  `vs(flag, localDevice, ...)`: allowed only when localDevice===mobile (or observer). Entering
  with pc device gets kick code `2147488001` and localized message "This room is for touch-only
  mobile players... (Unplug mouse/keyboard / if still refused wait 5 minutes)" and sessionStorage
  `pb.room.mobileRemoval.v1` set on platform kick. This is policy kick, not ban.
- Escape guard (`escapeGuard`): intercepts trusted Escape keydown only on touch/mobile devices
  (`qualityTier mobile || wantsTouchControls`) to prevent accidental leave; not anti-cheat.

### 12. Touch vs desktop heuristics (touchDevice / qualityTier)

- `qualityTier.$` mobile: UA `Android|iPhone|iPad|iPod` or uaData.mobile or (MacIntel + touch>1).
- Wants touch controls (touchDevice `f`): `?touch=1` true; `?touch=0` false; else first
  observed touch OR qualityTier mobile OR UA /Mobile|Tablet|Silk|Kindle/ OR CSS pointer coarse OR
  (no desktop UA match && maxTouchPoints>0 / any-pointer coarse / ontouchstart in window).
- WebGL renderer mobile-tier regex; quality tiers auto/lite; affects rendering only, not bans.
- Android APK with default WebView UA (Android + Mobile) => mobile tier + touch controls + no
  widevine probe + `mob:true` fingerprint.

### 13. Perf report (opcode 9003) and bug report (9001)

- `perfReport-DHx5Y-RB.js` class `Bc`: every **60 s** sends JSON (UTF-16LE, u16 length) on
  opcode **9003** via chat connection. Fields include: timing array, entry script basename,
  gaps, v=2, secs/frames/fps/fps_low/worst/hitches/causes, cpu/gpu/update/step/render ms,
  steps, multi_step, fx_share/fx_mode, calls/tris/programs/textures, long_tasks/long_ms,
  heap_grow_mb, vis_changes, res, scale, screen, lite tier names, lowpow flag, **mobile**,
  gpu renderer, tier, pace, gfx, build, **ua (200 chars)**, players, bots, room_id, map, mode,
  net/latency summaries, lnet, ping, ice, hold, upload stats, mix, lsync,
  **`ac: this.sentinel?.() ?? null`** (anti-cheat summary callback), lotus,
  textureCheck.
  Exceeding 3000 chars drops gaps/timing/touch details; client logs `[perf-report]`.
- `physicalInput` blackbox outbox `pb.blackbox.out.v1` entries sent via perf socket callback
  when connected (>=21 s apart).
- Bug report: opcode **9001** body `u16 textLen + UTF-16LE text` + `u16 metaLen + UTF-16LE meta`;
  reply **9002** with u32 error (0 ok, else 0x80000000 = 2147483648 fail, 0x80002001 =
  2147491841 = 3 reports/hour limit). Text <=1000 chars; meta JSON <=4000 chars includes
  client_build, user_agent, fps, ping, room/map/mode, last_errors (scrubbed). Boot/main auto-queues
  battle start/disconnect reports into chat queue.
- Server can compare these metrics (fps, ua, mobile flag, gpu) with 9096 fingerprint; no client
  action on mismatch.

### 14. Connection, page transfer, visibility, resume

- Chat connection (`storage-HbYdYfWj.js` `PbConnection`):
  - Gateway: `defaultServerUrl()` = `new URL(VITE_GW_URL="/", location.href)` with scheme
    http->ws, https->wss, trailing slash stripped. Socket URL:
    `<gw>/tcp?target=<auth|gameN>[&admission=<ticket>]`.
  - CONNECT_ACK 2306 payload parse (`re`): u16 skip, u8 skipLen, skip, u16 e, u16 s,
    modulus = readB(s), exponent = readB(e - 2 - s), u8 skip, u16 skip, u16 sessionSeed,
    u32 sessionId. `serverKey = modulus[0:16]`, `clientKey = modulus[16:32]`.
    Telemetry HKDF uses modulus/exponent/sessionSeed/sessionId as in #2.
  - Packet framing: 2-byte u16 LE length; top bit 0x8000 = encrypted, length = code units
    including header; encrypted payload begins with 5-byte header `[r0,r1,r2,padLen, ...]`
    (3 random, pad len; +2? writer writes 4 + len + padLen) and is XORed with custom
    `CMess` keystream keyed by 16-byte `clientKey`; plaintext inside = `opcode u16 || seed u16 ||
    body`. Outgoing seed evolves per packet with `(Math.imul(seed,214013)+2531011|0)>>16 & 32767`
    from sessionSeed. Keepalive: send opcode 2309 every 30 s.
  - Resume: server JSON `{"t":"resume",id,key,ms,n...}` grants resume window (<=120000 ms);
    socket close code not 1000/1008 and (<4000 or >4999) starts reconnect to
    `/tcp?target=...&resume=1` then sends JSON `{t:"resume",id,key,n:rxN}`; replays sentLog /
    waiting; JSON `{"t":"ra","n":rxN}` acks rx; `beat` sets beatSeen; `signalTicket`,
    `enterTicket`, `maintenance`, `resumed`/`resume-no`. Text JSON frames are outside the
    binary opcode framing.
  - Admission HTTP (accountApi): `POST /api/admission/join` {clientKey:`browser_<36hex>:tab_<36hex>`,
    lane:"fresh"}, then poll `/api/admission/status` {token} every 650-1000 ms until state
    "ready"; token sent as `X-PB-Admission` header on non-admission account API calls.
- Page transfer: opcodes 9050/9051 control JSON; validator requires exact expected packet list
  for phase; lease carries {ticket, transferId, expiresAt, serverId, destination, touch,
  physical, resultDisplayed, ...}; sessionStorage `pbweb.pageTransfer.v1`; boot adopts and
  replays buffered packets. `matchsplit` query controls page split.
- Room/game WS opcodes: see constants block. Game target `game<N>`;
  `BASE_USER_ENTER_REQ=2330` body `u8 nameLen, ASCII name, u64 playerId`;
  `BASE_USER_ENTER_ACK=2331` returns u32 error (0 ok). Expected bootstrap packet list:
  `[2331,2371,2395,1061,2369,2453,3082,2319,2383,2363,9070, (3586 if phase!=="lobby"),
  (5127 if phase==="load")]`.
- Kick handlers: `SERVER_MESSAGE_KICK_PLAYER_ACK` **3075** (byte after = 2 => platform kick
  else kick), vote kick **5203**, `SERVER_MESSAGE_KICK_BATTLE_PLAYER_ACK` **3076** -> u32 reason
  -> text `"kick 0x<hex>"`. Boot treats reasons matching `/^kick 0x8000100[ab]$/` as
  "could not join match"; `abandonStart` calls `rt("guard")` marker on start guard fail.
- GM ban opcodes 9072/9073 (`gmBan`) — GM tool, not auto.

### 15. Login / account API / Android app UA policy

- Account API base = same origin (`/`), POST JSON; error body `{error, retryAfterSeconds?}`.
- Endpoints: `/api/login` {username,password,email?,language?,turnstile?,browser?};
  `/api/register`, `/api/register/code`, `/api/register/verify`, `/api/recovery/request`,
  `/api/recovery/confirm`, `/api/discord/config|login|register|link`,
  `/api/account/info` (Bearer token), `/health`, `/api/admission/*`,
  `/api/game/asset-source`.
- Turnstile: loaded from `https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit`
  (and inline script in HTML); login/register pass `turnstile` token if widget ready.
- Session persistence: sessionStorage `pb.session`, localStorage `pb.session.resume` (12 h),
  BroadcastChannel `pb.session.alive`; token stored; `/api/account/info` with Bearer.
- Auth WebSocket: target `auth`, login opcode **1281**, ack **1283**.
  Login packet (`_t`):
  ```
  bytes [0x00,'W','E','B']  (writeB([0,87,69,66]))
  6 bytes mac (browserId 12-hex decoded as pairs)
  21 zero bytes
  u16 LE width, u16 LE height
  10 zero bytes
  u8 len + ASCII "userFileList" (default "c9bb7c4f004ede8ed47e11ca58721167")
  16 zero bytes
  u8 locale (default 9)
  u8 clientVersion major=122, u8 minor=0
  1 zero byte
  u16 LE tokenLen, token bytes
  ```
  Web token = first 16 bytes of SHA-256(`pbweb:<username>:<password>`) (UTF-8), or free text
  `b64:<base64>` in manual login.
  1283 ack: readH skip, u32 verificationKey, 12 skip, u32 skip, u16 skip, 16 skip;
  then u8 count: if >0, readS(a), u8 skip, readS(c) username, u64 playerId; else skip 10;
  then u32 error (0 ok). Known error values (from `be` map): 0 SUCCESS, 0x80000000 FAIL,
  0x80000101 already login, 0x80000102 invalid account, 0x80000106 access level timeout,
  0x80000107 account blocked, 0x80000117 login id/pass incorrect, 0x80000121 IP block,
  0x80000201 channel full, 0x80000202 channel requirement, plus maintenance constant
  `2415853569` = "server maintenance".
- Boot `un(ua)` checks UA against `/\bPBMBApp\/([^\s;,()]*)/g`:
  - accepted versions: **2.1.0, 2.2.0, 2.2.1** (array `cr`); any other `PBMBApp/<token>`
    (or malformed -> "?") returns version string and **login screen is blocked**
    ("This app is not the official Shooting Point app (version X)..."), client-side before API.
  - no `PBMBApp/` token => null => normal browser path (allowed).
  - `Sr()` shows "Download the Android app" link (`/download/pbmb.apk?v=220`) on Android browser
    when not PBMBApp, not referrer `android-app://`, not standalone/fullscreen display-mode;
    sets sessionStorage `pb.inAndroidApp` for android-app referrer.
  - `zt` = has PBMBApp token => Discord OAuth state stored in localStorage too (WebView tab
    navigation); asset source forced "android app" (local assets); inline port listener active.
  - Client UI maps server error `"unofficial app"` with same message; server has such error.
- Boot login retry loop: admission join lane "fresh" before login; retries on busy/network
  up to 3 min (br=180000) every 2-6 s; waits for Turnstile readiness (up to 30 s) before retry;
  admission cancel (`Ue()`) called on bind path and error cleanup.
- Ban screen helper (index): `se(timestamp)` sets sessionStorage `pbBanScreen`, injects fullscreen
  `#pb-ban-screen` (image `/bundle/ban-screen.webp?v=1`, audio `/bundle/ban-scream.mp3?v=1`,
  requires click to dismiss after 3 s min), `ie()` restores it for 120 s on next load.
  Caller for this helper is not in dumped chunks (likely matchPage/main). Index excludes
  transfer errors with code REPLAYED/BANNED/REVOKED from crash reload. Exported constant
  `Be = 2147490305` (0x80001A01) in index has no use in dumped code.

### 16. In-match gates / other observations

- `boot` battle starting flow: `abandonStart(e)` calls `rt("guard")` (bbLoadFail marker) and
  gives up room if guard conditions fail during phase "starting".
- `index` error handler `Q(e)`: returns false for page-transfer error codes REPLAYED/BANNED/
  REVOKED -> refuses auto room-return navigation.
- No root/emulator/Frida/Xposed detection strings found in dumped client JS. `slotCore`
  detects only the signals listed above; server may have more.
- HTML meta includes `ai-use-notice` (site text; no runtime effect).

### 17. HTML inline scripts (dom-snapshot.html)

- Inline #1: early MessagePort capture `window.__pbNativePort` for PBMBApp UA (before modules run;
  comment says fixes Android app mouse capture; "nativePointer.ts takes it at boot").
- Inline #2: language from localStorage `pbweb.language` (th/en/id), 30 s boot slow flag,
  restores `pb-page-returning` cover from sessionStorage `pbweb.pageTransfer.v1` or
  `pb.reloadRejoin.v1`; swallows keydown/keyup while returning.
- Inline #5: zoom guard (gesture events, 2-finger touchmove, dblclick, Ctrl+wheel/zoom keys),
  screen.orientation.lock("landscape") attempts, iOS tip, viewport reset.
- Meta `ai-use-notice` present.

## KEY FUNCTIONS (slotCore decoded names)

| Symbol | Meaning |
|---|---|
| `L/U` | obfuscator string decoder / array (590 strings, rotation target 103586, 269 shifts) |
| `Tn` | devtools guard + key/contextmenu blocker; starts 1s loop (`__pbGuardN`) |
| `Qe` | ClientSentinel class |
| `tn` | GuardBeatTimer class |
| `ax`, `B0`, `zx`, `Qx` | signed opcode-9007 sender, payload encoder, cheat self-report, guard beat |
| `ce/te/ee/ne/ae/re/ie` | HKDF key derivation, HMAC frame, AAD, signing helpers |
| `Lx` | patched native scanner (gl-hook) |
| `px` | chams material scan |
| `Tx`/`Sx` | extra-canvas scan / overlay heuristic |
| `$e`, `Xx`, `qx`, `Ox`, `Yx`, `Vx`, `Zx`, `Hx/Ix` | automation traces, symbol/global/tool scans, heap bait, attest store trap, scene graph scan |
| `pn`, `un`, `_n`, `ln`, `W` | data guard: main loop, table check, script check, collect resources, WS batch exchange |
| `mn`, `Ln`, `nt`, `hx`, `tt`, `Ne`, `Dn/H/et/V` | attest responder, 9097 handler, 9098 packet writer, request parser, function source digest |
| `Mx/_0`, `K0` | freeze gameplay constants w0/F0, baseline JSON |
| `me` | read parent `__pbGuardN` (guardProbes) |
| `Be/Se/Te/ge/ze`, `Ce`, `Me` | console timing probe / devtools pause probe / timing baseline / `pb.cq.v1` store |

## OFFSETS / PROTOCOL CONSTANTS (single block)

```
=== WebSocket opcodes ===
1281 BASE_LOGIN_REQ       1283 BASE_LOGIN_ACK
2306 BASE_CONNECT_ACK     2307/2308 LOGOUT_REQ/ACK  2309 KEEP_ALIVE_REQ
2328/2329 USER_LEAVE     2330/2331 USER_ENTER     2332/2333 CHANNEL_LIST
2334/2335 SELECT_CHANNEL 2399/2400 GAME_SERVER_STATE
2561 LOBBY_LEAVE          2567/2568 ROOMINFOADD     2583/2584 LOBBY_ENTER
2587/2588 ROOMLIST        3074 DISCONNECTIONSUCCESS
3075 KICK_PLAYER_ACK      3076 KICK_BATTLE_PLAYER_ACK   5203 vote kick
9001 BUG_REQ              9002 BUG_ACK            9003 PERF_REPORT
9007 SIGNED_GUARD_EVENT (guard-beat + cheat self-report; HMAC trailer 21B)
9009 COMBAT_REQ           9010 COMBAT_ACK          (version 3, JSON <=48KB)
9030 DEVICE_REQ (3 bytes: device, reason, mouse)
9050/9051 PAGE_TRANSFER control req/ack    9060/9061 light transport
9062 LIGHT_MATCH frame marker
9070 GM_CONTROL           9072/9073 GM_BAN    9094/9095 DATA_GUARD req/ack
9096 FINGERPRINT          9097/9098 ATTEST req/ack
17494 readSlotDevices trailer   21570 writeTestBots header
maintenance error constant 2415853569
mobile-only room flag 0x10000 (65536)
login errors: 0x80000101 already, 0x80000102 invalid acct, 0x80000106 access timeout,
0x80000107 block acct, 0x80000117 bad user/pass, 0x80000121 IP block, 0x80000201 chan full,
0x80000202 chan req; room mobile kick 2147488001 (0x80001101); bug limit 2147491841
(0x80002001); bug fail 2147483648 (0x80000000); index exported const 2147490305 (0x80001A01)
boot kick regex /^kick 0x8000100[ab]$/

=== Guard/telemetry ===
9007 payload: u8 kick,u8 eventLen,event ASCII,u16 detailChars,UTF16LE detail
9007 trailer: 0xA1,u32LE nonce,u8[16] HMAC-SHA256(key,u32LE sid||u32LE nonce||payload)
HKDF: SHA-256, salt empty, info "pb-ac-telemetry-v1", 32B,
      IKM=modulus||exponent||u16LE sessionSeed||u32LE sessionId
guard-beat format: "v1 s=<seq> n=<checks> a=<activeMs> h=<0|1> g=<guardProbes>"
GuardBeatTimer: beat 10000 ms; sample interval 1000 ms; activeMs cap 2000/sample
ClientSentinel: CHECK_MS 250; SPEED_LIMIT = w0.run.front(6.5)*1.6 = 10.4 m/s; SPEED_SAMPLES 4;
  INPUT_SYNTHETIC_MIN 5; TIME_DRIFT 0.15; TIME_WINDOWS 2; TIME_WINDOW_MS 10000;
  HP tolerance 1 / 2 samples; GL_DEPTH_SAMPLES 8; RECOIL_CLASSES {3,4,10,18};
  RECOIL_MIN_SHOTS 12; RECOIL_LOW_SHARE 0.6; RECOIL_FLOOR_DEG 0.8;
  CHAMS_MESH_CAP 2000; EXTRA_CANVAS_SHARE 0.25; OVERLAY_SHARE 0.9;
  UNKNOWN_GLOBAL_MIN 3; STORE_TRAP_MIN_READS 20;
  FOREIGN_ROWS 6; FOREIGN_GAP_MS 15000; GL_HOOK_MS 10000; pageSignals 10000 ms
DevTools guard: interval 1000 ms; debugger pause >=300 ms (2 hits) or >=1000 ms (1 hit);
  console probe only maxTouchPoints==0 && (pointer:fine); ratio 8x, 3 hits, 10 samples,
  stored pb.cq.v1 x20/5 hits; devtools report + location.replace(origin+"/") after 150 ms
Data guard: poll 1000 ms; scripts repeat <=30 s and >=4 s after table pass;
  row digest SHA-256 first 16 bytes; batch<=96; path<=160; ack timeout 3000 ms;
  req 9094 body: u8 1,u8 n,[u8 kind,u8 flags,u8 pathLen,path,u8[16] digest]*n;
  ack 9095: u8 1,u8 action,u8 n,u8[n] verdict (0 Unknown,1 Current,2 Older,3 Foreign)
  pbSeries token in fetch rewrite: "jjk-names-20261225-1" (icons -> "jjk-icons-20261225-2")
Fingerprint 9096: JSON UTF-16LE, u16 charLen prefix, trimmed <=2900 chars; send at boot+4000 ms
  bb bits: chrome1 webview2 pdf4 webdriver8 widevine16 h26432 node64 widevineAsked128
  pbweb.mt token across 5 stores; bid 12 hex (cookie pbweb_bid + ls pbweb.mac)
Bug report: 9001 u16 textLen + UTF16 + u16 metaLen + UTF16, text<=1000, meta<=4000; 3/hour
Perf report: 9003 JSON UTF16, every 60000 ms, ac=sentinel() field
Attest: req 9097 type=2,op,id u32,nonce16,pathLen/path,realm,pick u16;
        ack 9098 type=2,op,id,chunks(<=200): pathLen,path,count,proofCount(<=4),proofs 12B,
        marks count + 4B marks, dumpLen + UTF16 dump; Prove digest truncated 12B under nonce;
        Locate marks 4B; Dump 6000 chars; max funcs/path 6000
Login packet size/order: see section 15. CONNECT_ACK parse: see section 14.

=== Storage keys / cookies ===
pbweb.mt (ls), pbweb_mt (cookie), pbweb-mt (IDB db + CacheStorage), pbweb.mt (OPFS file)
pbweb_bid (cookie), pbweb.mac (ls)
pb.cq.v1 (devtools console baseline)
pb.room.noMouseSeen.v1, pb.room.pcInput.v2, pb.room.mobileRemoval.v1
pb.blackbox.v1, pb.blackbox.out.v1
pb.admission.client (browser_<36hex>), pb.admission.tab (tab_<36hex>)
pb.session, pb.session.resume, pb.session.lost, pb.session.alive
pb.lastRoom.v1, pb.reloadRejoin.v1, pbweb.pageTransfer.v1, pbBanScreen
pbweb.language, pbweb.gw, pbweb.user, pb.iosTip, pb.quality.*, pb.assetBucket,
pb.attest (symbol), pb.ac-telemetry-v1 (HKDF info, not storage)

=== Selectors / globals ===
#pb-match-frame, #pb-ban-screen, #pb-page-return, #pb-boot-retry, #rotate, #ios-tip
window.__pbMatchHost, window.__pbMatchFrame (debug only), window.__pbNativePort,
window.__pbPortLive, window.__pbAssetSource, window.__pbGuardN, window.__pbAttest (debug only),
Symbol.for("pb.attest"), Symbol.for("pb.own-hook")
PBMBApp accepted versions: 2.1.0, 2.2.0, 2.2.1; download /download/pbmb.apk?v=220
legacy userFileList md5: c9bb7c4f004ede8ed47e11ca58721167; clientVersion [122,0]; locale 9
```

## REPRO STEPS (analysis only)

1. Deobfuscate slotCore:
   `bun run _analysis/deob.mjs` (reads only bundle, writes `_analysis/*.deob.js`);
   `bun run _analysis/pretty.mjs slotCore-Bt-v408P.deob.js`.
2. Grep decoded file for `report(`, `sessionSeed`, `attest`, etc. — no need to run target JS.
3. Inspect data guard / attestation frames in `pb-base-C8BTsFbo.js` and `_analysis/slotCore...`.
4. Re-dump lazy chunks by opening the target state in CDP Chrome (port 9222) and re-running
   `node _cdp-dump.mjs` — login page only captured now; lobby/room/match require navigating there
   first. Devtools/remote debugging triggers the page's own devtools guard (report + reload);
   use an isolated throwaway session only.
5. Compare anti-cheat behavior notes to live build only after checking filename/hash changes
   (bundle names are content-hashed on each deploy).

## GAPS / UNKNOWNS

- No server code: exact auto-ban weights, strike counts, IP/network bans, or how
  `9003 ac`, `9096 bb`, `9097` failures, `9094` Foreign verdicts, guard-beat gaps are scored
  are unknown from dump.
- Missing match chunks: `ClientSentinel` probe inputs (hp/speed/untrusted/playerRoots/gl) and
  `perfReport.sentinel` (ac field) implementation are not dumped; only slotCore detector logic is.
- Live bundle at 2026-12-25 may already be superseded (slotCore filename is content-versioned).
- No root/frida/emulator string checks exist in dumped client JS; any such checks would be
  server-side or in missing chunks.

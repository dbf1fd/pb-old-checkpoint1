# iOS anti-cheat model — `shootingpoint.xyz` (verified 2026-12-26)

Source of every claim below is the live dump `dump-shootingpoint/resources/shootingpoint.xyz/bundle/`
(65 JS bundles, 2026-12-25) plus `artifacts/live-scan/slotCore-Bt-v408P.js`. Offsets are byte
positions in those files. Machine-generated evidence: `docs/AC_ANCHORS.md`
(`node scripts/ac-anchor-check.mjs`) and `docs/ATTEST_LISTS.md`
(`node scripts/ac-attest-inventory.mjs --markdown docs/ATTEST_LISTS.md`).
Decoded guard string table: `artifacts/tmp/guard-strings-decoded.txt` (590 entries).

This document replaces the iOS-relevant assumptions in `docs/BYPASS_PRINCIPLES.md` §3.2 and
`docs/ANTIBAN.md` (both still PC/Android-centric) and is the input for DEV_PLAN Phases 4–9.

---

## 1. Guard identification (prefix-agnostic)

Live guard: `slotCore-Bt-v408P.js`, 56,219 B. Byte-identical logic to `slotCore-CugpYYeR.js` /
`slotCore-BR0xPf0R.js`; the diff is three equal-length Vite hash segments (vendor chunk, pb-base
chunk, and the guard's own self-path). Renames are build churn, not new checks.

Content markers that are **literal** in the bundle body (usable for detection):
`pb.attest`, `sendCheatSelfReport` @46343, `cheatReportBody` @46109, `patchedNatives` @46265,
`ClientSentinel` @45541, `GuardBeatTimer` @45728, `guardProbes` @44985.
`guard-beat` and `pb-ac-telemetry-v1` are **decoded string-table entries, not literals** — do not
use them as source-text markers.

The guard registers its attestation set at the tail:

```
;(globalThis[Symbol.for("pb.attest")]??=new Map).set("bundle/slotCore-Bt-v408P.js",[zt,Bt,…])
```

* self-path key always equals `bundle/<filename>` of the registering bundle (verified for all 59 registrations)
* `slotCore` lists 100 references; across the dump: **59 of 65 bundles register, 2,096 references total**
  (`vendor-three` 498, `perfReport` 187, `announcementBanner` 139, `pb-base` 103, `boot` 99,
  `roomClient` 74, `physicalInput` 61)
* 9097 ops `p={Prove:0,Locate:1,Dump:2}` @24221, validator `Ie` @24249 accepts any `bundle/…js` path
  → the server can request a **path-resolved** proof of any function, not only listed ones

Consequence: replacing an *instance* property (e.g. `player.addLook = wrapper`) leaves the captured
digests untouched, but a `Dump`/`Prove` of that path returns the wrapper's source. Instance hooks are
safe against 9098, not against on-demand path proofing.

## 2. Guard internals that constrain our design

| Mechanism | Evidence | What it means for iOS |
|---|---|---|
| New-global screen | `mx=/^(?:\d+\|__cf.*\|_cf.*\|__THREE__\|webpackChunk.*\|turnstile\|…)$/`, `Pe=/^__pb.*$/`, `Ye=(e,t)=>mx.test(e)\|\|t&&Pe.test(e)` @29038-29238; `Ex=3` (`UNKNOWN_GLOBAL_MIN`) | 3 new own names on `window` are enough to report. `__pb*` is tolerated **only when the patched host flag is truthy**. Names outside that family (e.g. `pbsOverlay`, `cheatMenu`) are always reportable |
| Tool-global screen | `Nx=/^__(?:esp\|espOpt\|silent\|silentRmb\|silentKey\|chams\|chamsKey\|norecoil\|nrInput\|nrKey\|menu\|menuKey\|menuRef)$/` @30596 | Cheat-vocabulary globals are instant findings. Our `__pb*` family is **not** in this list — but see §3: the game itself owns those names |
| Symbol screen | `jx=/^(?:sffx\.\|pb\.pmap\.\|pb\.ui\.\|sf\.p$)/` @31793, `Wx` @31905 normalises symbol descriptions | Symbol descriptions *are* read; a bare `Symbol()` (empty description) is the safe form |
| Native-shape test | `kt=/^\s*(?:async\s*)?(?:function\b)?[^{]{0,80}\{\s*\[native code\]\s*\}\s*$/` @15600 | `.bind()` output satisfies it → the rAF override is invisible to `patchedNatives` |
| Frame-URL classifier | `Yt`/`Ut` @3364 collecting `https?\|…extension\|webkit-masked-url\|user-script\|app\|file\|blob\|data\|content\|capacitor\|about\|resource\|<anonymous>`, `nx` @3711, `Rt=/\.(?:m?js\|tsx?\|wasm)$\|^\/(?:cdn-cgi\|@vite\|@fs\|@id\|node_modules\|src)\//`, trusted only if same-origin host **and** `Rt` passes, `Wt` @14830 returns null (=clean) on the first trusted frame | A `blob:` module or a user-script frame is not a same-origin `/bundle/*.js` frame → the guard patch channel and any page-world callback are classifiable. This is why wire-only (no bundle patch) is structurally cheaper |
| Scene deep-walk | `Ue=/matrixWorld\|projectionMatrix\|updateMatrixWorld\|uniformMatrix4fv\|__THREE__\|\.scene\b/` @29285, walker `Hx` @29392 (own names + `get` accessors + `WeakRef`/Map/Set iteration, 24 keys, depth-limited), bait `Ix` @29989, store trap `Kx=20` | Stashes on three.js objects are reachable by the walk. `getOwnPropertyNames` is used, so non-enumerable ≠ invisible |
| Report sink | `L0=9007` @25679, `sendCheatSelfReport` @46343, beat body `v1 s=<seq> n=<checks> a=<activeMs> h=<hidden> g=<guardProbes>`, HMAC-SHA256/HKDF over `modulus`/`exponent`/`sessionSeed`/`sessionId` (`telemetrySigner`) | Drop-only at the connection instance. Editing a 9007 body is self-incriminating |
| Behaviour constants | `RECOIL_CLASSES new Set([3,4,10,18])`, `s0=.8`, `gx=12`, `Cx=.6`, `Dx=5` (input-synthetic min), `bx=.15`/`z0=2`/`E=1e4` (clock), `f0=…speed*1.6`, `u0=8`, `Ax=.9` (overlay share), `Ex=3` | The exact numbers behind the behaviour caps in DEV_PLAN Phase 8.5 |
| No local enforcement in guard | no `location.replace`/`location.reload`/`throw` around findings; only its own `clearInterval` @45152 | Cheat findings are **report-only** from the guard itself. Local blocking lives elsewhere (§4, §5) |
| Debug-handle gate | `const g0=typeof location!==…&&y0(location[…])` @2945 (dev/localhost host test), and `g0&&(window[…]={answer,stores,forget,write,PacketWriter})` @55620 | The guard's own debug handles exist only under the host flag. Forcing `!0` (the PC/iOS patch) exposes them — see §3 |

## 3. The game owns the `__pb*` namespace (correction to BYPASS_PRINCIPLES)

`announcementBanner-*.js` (which is the **match-frame host** module, not a banner) defines:

```
Pi=["__pb","__pbR","__pbMem","__pbStop","__pbGpu","__pbFx","__pbPerf","__pbTexWarm","__pbRestart"]
Di=["__pb","__pbR","__pbMem","__pbStop"]
function Bi(s){ for (const e of Di){ … Object.defineProperty(t,e,{enumerable:!1,get:()=>st?.frameWindow()?.[e], …}); te.add(e) }
              … window.__pbMatchFrame = {win, audit, alive} … }
function xi(s){ for (const e of te) … delete t[e] … }
```

* `window.__pb` in the top frame is a **forwarding getter into the match realm**, installed by the game
  (`Bi`) and removed on teardown (`xi`).
* Therefore our payload's `__pbGeckoBridge` / `__pbGuardPatched` / `__pbPoll` / `__pbUnlockFps` /
  `__pbFabFwd` names sit *inside a namespace the game legitimately owns* — which cuts both ways: the
  patched `__pb.*` allowlist hides them, but a diff of the *expected* `Di` set is also how a
  server-side analyst distinguishes a cheat host from the official app.
* Better handle, needs no patch: **`window.__pbMatchFrame.win()`** returns the match realm directly.
  Use that instead of `window.frames` walking, and prefer names outside `__pb*` for anything that must
  survive without the host flag.

## 4. Match runs in a same-origin iframe

`tt="/bundle/match/index.html"`, `nt="pb-match-frame"`, iframe `title="Point Blank"`,
`style=_i` (fixed inset 0, `z-index:1000`), host API on the top window as `__pbMatchHost`
(`isMine(win)`, `service`, `attach`, `build`, `api`).

Consequences for the iOS client:

1. `WKUserScript(forMainFrameOnly: true)` (`GameViewController.swift:587`) covers the top frame; page
   world access to the match realm happens through `__pbMatchFrame.win()` / the `Di` getters. The
   payload's `findPb(window, depth)` recursion into `window.frames` is the mechanism that works today.
2. The guard's `realm` field on 9097 and `symbolScopes:[window,X()]` show it attests **both realms**.
   A wire shield must therefore be installed on the connection reachable from the *match* realm, not
   the lobby one — implemented as realm enumeration in `acStep()`.
3. Moving the runtime into a named `WKContentWorld` (Phase 6) requires injecting into both realms
   (`forMainFrameOnly:false` equivalent) or bridging through the top frame; cross-realm access from an
   isolated world to page objects still works because `__pbMatchFrame` is exposed on the page world.

## 5. Input: the game ships its own iOS bridge (**key finding**)

`physicalInput-BnRY6vV2.js` @11260:

```
function Rt(){ const t = window.webkit?.messageHandlers?.pbPointer;
               return t && typeof t.postMessage == "function" ? t : null }
function Ft(e, t = window){ t.__pbIosIn = r => { for (const o of r) Ue(o) }; Ie({postMessage:r=>e.postMessage(r),…}) }
function Ue(e){ const [t,r,o] = e.split(",");
                t=="l" -> pointer lock request / release
                t=="m" -> v.move(Number(r), Number(o))      // look delta
                t=="b" -> v.button(r, o=="1")               // mouse button
                t=="w" -> v.wheel(sign(r)) }
function un(){ const e = Rt(); if (e) { Ft(e); return }
               if (!/\bPBMBApp\//.test(navigator.userAgent) || ue) return;
               window.__pbPortLive = true; … "pbmb-pointer" MessagePort … window.__pbNativePort }
```

Registering a **`pbPointer`** script message handler on the `WKWebView` makes the game install
`window.__pbIosIn`, and camera/fire commands then run through the game's own virtual-input layer:

* no synthetic DOM events → `physicalInput` `Xe`/`He`/`pointer()` trust predicates are not involved,
  and the guard's `input-synthetic` counter (`Dx=5`) never increments;
* no private API, no `UITouch`/`UIEvent` synthesis, no jailbreak dependency;
* the fallback DOM path (`forwardFabTouch`) stays for game builds without the bridge.

Implemented: `PBStealthIOS/Sources/IosInput.swift` + `GameViewController.forwardFabTouch` (pref
`iosNativeInput`, default on; `iosInputSensitivity` scales the deltas).

Coherence caveat: `v.move`/`v.button` are mouse-shaped inputs while `9030`/`9096` report a touch
device. `roomInputDevice-*.js` counts mouse moves (`d = l => { if(!l.isTrusted)return; … pointerType
!=="mouse" … }`) and stores `pb.room.noMouseSeen.v1`. Decide the identity per build —
* **official-app identity**: UA carries `PBMBApp/<ver>` + `pbPointer` channel + mouse-shaped input (the configuration the game was written for), or
* **plain mobile Safari identity**: current `safariUA()`, real touches, no `pbPointer`.
Mixing them (Safari UA + native mouse channel) is exactly the mismatch the server can diff.

## 6. `PBMBApp` host-app signalling

* `assetBoot-*.js` @693: `z = e => /\bPBMBApp\//.test(e)` (asset-source behaviour).
* `boot-*.js` @58670: `cr=["2.1.0","2.2.0","2.2.1"]`, `dr=/\bPBMBApp\/([^\s;,()]*)/g`,
  `un(ua)` = first PBMBApp version **not** in `cr`; used at @77410 to show `#pb-acc-app-warn`
  and at @115387 to select the login/bootstrap path.
* `boot-*.js` @60113: `Sr()` detects an Android browser (Android UA **without** `PBMBApp/` +
  `document.referrer` starts with `android-app://`) and prompts `/download/pbmb.apk?v=220`.

So the game supports host apps and **version-checks** them: spoof `PBMBApp/2.2.1` (a known-good
version) or do not use the token at all; an unknown version triggers the update warning UI and a
different login path. Pref `uaPbmbApp` (default off) in the plan; it is a stronger claim than a bare
Safari UA and must be paired with the input identity chosen in §5.

## 7. Fingerprint / telemetry producers (what actually has to stay coherent)

| Opcode | Producer | iOS status |
|---|---|---|
| 9096 fingerprint | `boot-*.js` `Kr(win, …)` @108586, `re={chrome:1,webview:2,pdf:4,webdriver:8,widevine:16,h264:32,node:64,widevineAsked:128}` @95117 | `chrome` = `typeof win.chrome=="object"`, `webview` = `win.chrome?.webview` → **both 0 in WKWebView with no action**; never create `window.chrome`. `pdf`=`navigator.pdfViewerEnabled`, `node`=`win.process?.versions?.node`, `widevineAsked` gated on `/Google Chrome\|Microsoft Edge\|Opera/.test(brandList)` (empty in WebKit). Fields collected: `sw/sh/aw/ahh/cd/dpr/tp/tz/tzo`, UA-CH `br/cp/ca/cb/cm/cpv` (**absent in WebKit → omitted, do not fake**), `md` from mediaDevices, `hc/dm/pf/lg/tz/ua/gr` from a **Worker**, canvas/WebGL hashes, `bid` |
| 9003 perf + sentinel | `perfReport-*.js` `ll=9003` @111570, body `ac:this.sentinel?.()??null` @117223 | sanitizer target; `ac` carries the patched/synth/auth verdict |
| 9030 device kind | `roomInputDevice-*.js` + `roomClient.reportDevice` @20281, `NO_MOUSE_SEEN_STORAGE="pb.room.noMouseSeen.v1"`, `seeds().localDevice` override | honest on a real iPhone; the server can override the claim |
| 9007 reports | guard | drop target (beat kept) |
| 9094/9095 data-guard | guard `Sn`/`ln` fetch of `bundle/*.js` | untouched by design on iOS: we never intercept the network layer, so the guard reads original bytes |
| 9097/9098 attest | guard | answered honestly; our hooks stay off listed functions and off path-resolvable replacements |

## 8. Local enforcement outside the guard

* `boot-*.js` `abandonStart(e)` @20528: `rt("guard")`, `room.giveUp()`, `stopNet()`, `host.status(e,!0)`
  → match start **is** aborted locally when the guard state fails. Its callers are in the match chunk
  (not present in a lobby dump) → Phase 4.2 must be closed with an in-match dump before deleting the
  patch channel.
* devtools detection (`Tn`/`e2`) does a local `location.replace(origin+"/")` — unreachable on iOS
  unless an inspector is attached (`isInspectable = false`, `GameViewController.swift:612`), and the
  `debugger`/`console.table` timing probes need a real debugger; still, the `debugger;` strip is kept.
* server kicks: `3075`/`3076` (room/battle) and `5203` (vote) in `roomClient-*.js`; GM auto-ban kinds
  `hook-ban`, `tool-ban`, `aim-ban`, `speed-ban`, `behaviour-ban`, `browser-evade`, `ban-evade`,
  `evade-ban` (`docs/GM_PANEL_RECON.md`).

## 9. Implemented today

| Piece | File |
|---|---|
| Wire shield port (9007 drop/observe, 9003 `ac` normalise, 9096 android parity, dynamic beat opcode, per-connection state, counters) | `serverlicens+discoard/payload-macro/src-readable/background.js` → `acStep()` / `acTick()` / `applyAcPolicy()`; armed from the guard-pass moment (`gecko-prelude.js` `guardOk` → `acTick(true)`, Gecko `guard_patched` likewise) so lobby findings are covered, not only in-match ones |
| Native iOS input bridge (`pbPointer` + `__pbIosIn`) + capture guard (`UIScreen.isCaptured`, screenshot) | `PBStealthIOS/Sources/IosInput.swift` and `PBStealthGecko-marcroIOS/Sources/IosInput.swift` (+ both `GameViewController.swift`) |
| AC telemetry from client (`ac_state` → `POST /api/v1/ac-telemetry`) | `GameViewController.handleAcStatus`, `License.reportAc` |
| Patched-execution proof (fixes the AC-6 false pass) | `verifyGuardPatched()` + `bridge.patchedFile()/setPatched()` |
| Low-trace injection | `gecko-prelude.js` / `gecko-epilogue.js` (non-enumerable markers, no `__pbGuardPatched`, import-map node removed + blob revoked after 8 s) |
| Gate mode (rename must not brick the fleet) | `GuardPolicy.swift` (`guard_gate`, `shield_mode`, `shield_ops`, `looksLikeGuard`) |
| Backend | `worker.js`: `POST /api/v1/ac-telemetry`, `ac_incidents` (D1), `GET|POST /api/admin/ac-config`, `GET /api/admin/ac-incidents`, policy fields injected into `/api/v1/guard-policy`, 423 lockdown now returns `shield_mode:"observe"` |
| Tooling | `scripts/ac-anchor-check.mjs`, `scripts/ac-attest-inventory.mjs`, `scripts/ac-wire-test.mjs` (17 assertions, all pass) |
| Baseline harness | `Sources/AcProbe.swift` ×2 + `scripts/ios-fp-baseline.mjs` (`--extract` → `build/ac-fp-probe.js` + Safari bookmarklet, `--diff` 15 checks, `--selftest` 9/9). Realm path: `findPb()` tries `__pbMatchFrame.win()` first. `AssetVault`: `X-Payload-Sha256` fail-closed |
| Static tells removed | `Info.plist` (both iOS apps): `LSApplicationQueriesSchemes` jailbreak list deleted; `Integrity.swift` annotated |

## 10. Open items that need a device / an in-match dump

1. **In-match dump** (`node dump-shootingpoint/_cdp-dump.mjs` inside a live match) → close the 5
   `match.*` absent anchors, list the match-realm `pb.attest` set, and find `abandonStart` callers.
2. **Run** the Safari-vs-WKWebView baseline on the same iOS build (tooling exists, the numbers do not yet): `getOwnPropertyNames(window)` diff,
   `window.webkit.messageHandlers` key set, `navigator.storage.estimate()` / `queryUsageAndQuota` /
   `webkitTemporaryStorage` (the guard blocks incognito in TH/ID/EN; the Android workaround needs
   `performance.memory`, which WebKit lacks → possible false positive).
3. Which input identity to ship (§5) — decide, then align UA / `9030` / `NO_MOUSE_SEEN` / `pbPointer`.
4. Whether 9007 dropping alone is enough (i.e. no `LOCAL_ACTION` path from guard findings) → gate for
   deleting the blob/import-map patch channel entirely.
5. Whether the server ever issues path-based `Dump`/`Prove` for hooked members (`addLook` etc.) —
   the 9097 challenge logger answers this in the field.

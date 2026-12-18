# pb-guard audit vs PBStealth — detection surface, 9007, and safety plan

Audited by: read-only static analysis of the guard + read-only CDP snapshot of the
live tab (port 9222). No navigation, no reload, no page writes, no toggles.

> **Status update — 2026-12-15 (v0.8.5, see `PBStealth/README.md`):** this audit
> is the historical evidence base for `pb-guard-CUv-jBdl.js`; several implementation
> references are now superseded:
> - `MobileSpoof.cs` was removed from the source tree. The current mobile bypass
>   lives in `Probe.MobileSpoofJs` (document-start JS): instance-only
>   `navigator`/`matchMedia` spoof, clears game `pb.room.pcInput.v2`, and marks
>   per-event keydown `keyCode=229` so `physicalInput`/`roomInputDevice` ignore
>   physical keyboard; no window globals, no prototype/native patch, no HTTP UA
>   header override. `Emulation.setTouchEmulationEnabled` adds touch points.
> - Current `GuardPatcher` does **not** rewrite `_x` (`KillSelfReport` is gone);
>   it only forces the host flag (attest-neutral), adds `__pb.*` to the allowlist,
>   and strips `debugger;` (`xe`, not listed in `pb.attest`). Row 16's
>   "KillSelfReport rewrites `_x`" describes an older attempt, not v0.8.5.
> - Recoil/spread features now exist (`Probe.AssistJs`): instance-only shadows of
>   `syncCamera`/`aimRay`/`kick`/`updateCrosshair`/`player.addRecoil`, leaving
>   `recV`/`onRecoil` natural so the `recoil-tamper` feed is unchanged. Row 7's
>   "do not add no-recoil" note is retained only as an explanation of the check.
> - Game device telemetry (`9003`/`9030`/`9096`) and the mobile detection modules
>   (`touchDevice`, `qualityTier`, `roomInputDevice`, `physicalInput`,
>   `testBots`) are documented in `PBStealth/README.md`.

## Scope and evidence base

| Item | Value |
|---|---|
| Live guard build | `pb-guard-CUv-jBdl.js` (32-bit size 50,326 B), confirmed via `fetch` through the loaded page over CDP |
| Index build | `index-BcqeQ-vw.js` |
| Repo patched copy | `guard-patched.js`, 50,245 B, header `guard=pb-guard-CUv-jBdl.js build=index-BcqeQ-vw.js` — same build as live; the 81-byte delta vs raw is consistent with the three Node edits (host flag, one `debugger;`, `_x` body) |
| Live page state | vanilla client (quarantined Cloudflare challenge URL), `window.__pb` absent, `window.__pbAttest` absent, `Symbol.for("pb.attest")` present → guard module loaded unpatched |
| Guard internals | Every check is exported and named (`Se` export map). The build is a string-table-obfuscated ESM; I recovered the plaintext table by replaying the guard's own array-rotation IIFE, then deobfuscated each check function |
| Citation format | `guard-patched.js @NNNNN` = byte offset in the 5-line minified patched file at the repo root. `FnName` = the minified identifier (decoded semantics quoted) |

All claims about guard behavior are from executed/decoded source. Speculation is
explicitly tagged. Nothing was executed against the live page except `Runtime.evaluate`
of read-only expressions and same-origin `fetch` of already-loaded bundles.

---

## 1. Detection-surface matrix

The guard's checks are split across two drivers that both funnel into one sink:

- `class Ae` @33056 (`ClientSentinel`) runs on a 250 ms tick (`B=250`). It calls
  `this.checks()` (the game-supplied probe) and `this.pageSignals()`, then `report()`.
- `report(kind, detail)` @38020 does `this.reported.add(kind); this.findings.push(...); _x(kind, detail, false)`.
- `_x` is `sendCheatSelfReport`. In this patched build it is `function _x(e,x,t){return !1}` @13369.
  **Every finding therefore dies in-page.** `pageSignals()` and `tick()` are at @33781 and @35400.

**Activation caveat (new, important).** `Ae` (ClientSentinel) and `Te` (GuardBeatTimer)
are *exported* by the guard (`Ae as C`, `Te as G`) but **no shipped chunk imports
them**. A scan of all 63 `bundle/*.js` chunks finds exactly six import sites of
`./pb-guard-CUv-jBdl.js`: `index` imports `{i,a,b,c,p}` (= `e2,n2,c2,$e,x2`),
`roomInputDevice` imports `{D,j}`, `announcementBanner` imports `{D}`,
`pbLighting` imports `{m}`, `boot` imports `{k}`; `matchPage` is side-effect only.
Nobody imports export `C` or export `G`. There is no `new Ae(` anywhere in the
module. So in the **current** build the 250 ms sentinel / 10 s beat are dormant; the
only live report sink is `_x` called from the devtools detector `e2` (which `index`
does call). A future match bundle could wire `C`/`G`; re-check on every guard update.

Verdict legend: **CLEAN** = cannot trip with the current C# stack; **AT-RISK** = can trip
under stated conditions (and would be server-visible if the 9007 sink is re-enabled);
**TRIPPED** = currently produces a server-visible/decisive signal.

| # | Check (guard fn) | How it triggers | What our stack does | Server-visible now | Verdict |
|---|---|---|---|---|---|
| 1 | `patchedNatives` (`ux` @11760; called @37300) | Hashes `Function.prototype.toString` of WebGL/WebGL2 draw+uniform+depth+tex functions, `WebSocket.prototype.send`, `RTCDataChannel.prototype.send`, `EventTarget.prototype.dispatchEvent/addEventListener`, `MouseEvent`, `PointerEvent`, `requestAnimationFrame`, `performance.now`, `Element.prototype.requestPointerLock`, `WebSocket`, and `Function.prototype.toString` itself; non-`[native code]` → report `gl-hook`/`patched: …`. Also re-checks the parent frame (`page.ws`) | No prototype/native is touched. `MobileSpoof` wraps `window.addEventListener` and `document.addEventListener` as **instance** properties (`MobileSpoof.cs:145-166`), which the prototype-based check cannot see. Aim uses `pb.player.addLook` (`Probe.cs:742`), not a patched native. Overlay is an OS window | No (9007 dead) | **CLEAN** |
| 2 | `protoTamper` (`hx` @13398; called @33781) | For each registered player root, compares `root.updateMatrixWorld` against the captured original `Qx`; mismatch → `proto-tamper "player.updateMatrixWorld"` | We never replace `updateMatrixWorld`. `Probe.Js` calls `r.updateWorldMatrix(...)` on visual roots (`Probe.cs:63`) and `AimJs` calls `cam.updateMatrixWorld(true)` (`Probe.cs:744`) — calls, not replacements | No | **CLEAN** |
| 3 | `unknownGlobals` (`Mx` @15880; called @34853) | `Object.keys(scope)` vs baseline; keys that pass `le(s,t)` are skipped; remaining keys go to `keys[]`; values matching the Three-scene regex `_e` (`matrixWorld\|projectionMatrix\|updateMatrixWorld\|uniformMatrix4fv\|__THREE__\|\.scene`) go to `scene[]`. Reports if `tools.length \|\| scene.length \|\| keys.length >= Cx(=3)`. Allowlist `gx` @14674 (`^(?:\d+\|__cf.*\|_cf.*\|__THREE__\|webpackChunk.*\|turnstile\|…)$`) plus `ue = /^__pb.*$/` @14860, applied only when `le`'s second arg is truthy | Our page script is an IIFE — it adds no new `window` globals. The only extra globals are the guard's own `__pb` / `__pbAttest` exposed because we force the host flag true. Both match `^__pb.*$`. No global holds the scene; probes are ephemeral evaluate expressions | No | **AT-RISK (low)** — safe only while `debugHandles()` is truthy. If the game's `debugHandles()` does not inherit the patched host flag, `__pb`/`__pbAttest` count as new keys; still under `Cx=3` unless more appear |
| 4 | `toolTraces` (`Bx` @16379; called @34930) | `Lx` test `/^__(?:esp\|espOpt\|silent\|silentRmb\|silentKey\|chams\|chamsKey\|norecoil\|nrInput\|nrKey\|menu\|menuKey\|menuRef)$/` over window keys; DOM ids `zx = ["__pb_esp","pbm","pbm-mini"]` @16334; storage keys `Ax = ["pb_silent_v1","pb_chams"]` @16360 | None of these names exist in the C# stack. We create no DOM ids and no storage keys (only `removeItem` of the game's own keys, `MobileSpoof.cs:376-377`) | No | **CLEAN for C#**; **AT-RISK** if the MV3 `esp.js`/`mobile-spoof.js` path is used (it defines `__esp`, `#__pb_esp`, `pb_chams`-class names) |
| 5 | `input-synthetic` (`ox=5`; tick @35400) | Sums `probe.untrusted()` per type; `>= 5` → `input-synthetic "<n> synthetic input events (…)"` | Aim is `addLook`; `NativeInput.SendInput` is OS-level (trusted) if used. **Critically: no game chunk exposes an untrusted-event counter.** A full scan of all 63 `bundle/*.js` chunks found the string `untrusted` in zero of them; the only `isTrusted` consumers are `physicalInput` and `roomInputDevice`, which do not feed a counter. The guard's `probe.untrusted?.()` therefore resolves undefined and the check is inert | No | **CLEAN (inert in this build)**. The `hideTrust` spoof (`MobileSpoof.cs:244-252`) would flip trusted mouse/key events to `isTrusted:false` for later listeners, but there is nothing counting them in this build. **AT-RISK** the moment a future build wires an untrusted counter |
| 6 | `const-tamper` (`lx` @13102, `Y0`; tick) | `lx` freezes `h0`/`W0` (pb-base constants); each tick compares `Y0() !== baseline` and reports `const-tamper "gameplay constants differ"` | We do not mutate `pb-base` constants. `ItemBoostJs` writes `w.itemFx` and instance getters on a weapon object (`Probe.cs:235-312`), not the constants | No | **CLEAN** |
| 7 | `recoil-tamper` (`fx=Set{3,4,10,18}`, `i0=0.8`, `ix=12`, `ax=0.6`; `noteRecoil`; tick) | Game feeds shot data; `>=12` shots on auto weapons (ids 3,4,10,18) with `>=60%` having vertical recoil `<0.8°` → `recoil-tamper "…no recoil"` | We do not alter recoil/spread. Aim follows the target, which does not change the game-reported recoil angle | No | **CLEAN**. Do not add a no-recoil feature to these weapon ids |
| 8 | `extra-canvas` (`bx` @13907; called @33968) | Connected canvases not in `startCanvases` and larger than `z0` share of the view, unless `looksLikeOverlay` (`wx` @13622) | Overlay is an OS layered window, not a page canvas. `Probe/AimJs` only reads `querySelectorAll('canvas')` (`Probe.cs:442`) | No | **CLEAN** |
| 9 | `chams-material` (`yx` @14286; called @34204) | Walks registered player roots; material with `depthTest===false` → `<type> depthTest off`; `depthFunc===ALWAYS` → `depthFunc ALWAYS`; skinned-mesh material not created by the character loader → foreign count ≥ 1 | We do not touch materials | No | **CLEAN** |
| 10 | `gl-depth` (`a0=8`; tick) | Reads the game's GL context; `DEPTH_TEST` enabled + `DEPTH_FUNC==ALWAYS` for 8 consecutive checks (2 s) → `gl-depth "…wallhack"` | No GL writes | No | **CLEAN** |
| 11 | `gl-hook` (same as #1, scope + parent every `o0=10000` ms) | `ux(scope, parentScope)`; reports `page.ws`/`page.ws.send` if the iframe parent's `WebSocket` was patched | Nothing patched in any frame | No | **CLEAN** |
| 12 | `time-tamper` (`ClockWatch` `Px`; `rx=0.15`, `M0=2`, `p=10000`) | Compares page `performance.now` / `Date` against a Worker clock; `>15%` drift over 2×10 s → `time-tamper` | No clock patching. Heavy `Runtime.evaluate` does not alter page clocks | No | **CLEAN** |
| 13 | `hp-tamper` (`se=1`; tick) | `maxHp` differs from match start, or `hp > maxHp+1` twice → `hp-tamper` | Read-only; `ItemBoost` does not touch hp | No | **CLEAN** |
| 14 | `speed-tamper` (`r0 = h0.front*1.6`, `f0=4`; tick) | Reported speed `> r0` for 4 checks → `speed-tamper` | Aim/movement not modified | No | **CLEAN** |
| 15 | `automation` (`Gx` @29951; called @34534) | Aggregates: heap bait reads (`Ix` @18246), attest store reads/writes (`Hx` @28265, `Ox`), new symbols (`Ex` @17825), `navigator.webdriver===true`, `webdriver` getter removed/replaced on `Navigator.prototype`, `cdc_`/`__playwright`/`__puppeteer`/`__selenium` globals (`Tx`), `<html>` automation attributes (`ye`), `WebSocket`/`perf.now` natives | Raw CDP does not set `navigator.webdriver` and adds no `cdc_` globals. **But** `Probe.Js` enumerates `pb.actors()` and falls back to `[...pb.remotes.values(), ...pb.bots]` (`Probe.cs:75-77` (and `Probe.cs:667-668` in AimJs)), reading arbitrary actor properties. If the guard/game plants bait entries in `remotes`, those property reads increment the bait trip counter | No — the `automation` finding goes through `_x` (dead) | **AT-RISK (latent, server-invisible today)**. If `_x` is ever un-killed, reduce probe property surface first |
| 16 | `attest 9097/9098` (`Xe` @49241, `c2` @49436, `re=9097` @9960, `fe=9098`) | Server sends op 9097 `{id,op,nonce,path,realm,pick}`; client computes proofs and sends 9098. `Wx()` reads `Symbol.for("pb.attest")` maps; `q(fn)=String(Function.prototype.toString.call(fn))`; `Re(chunkFns)` hashes the **source text** of each listed function; `_x` is in the attested list (`,_x,` @50112). Wired: `index` imports `{b as H}` and calls it once (`b` = `c2`) | `KillSelfReport` rewrites `_x`'s body to `{return !1}` (`GuardPatcher.cs:160,172-190`; Node `guard-patch-core.mjs:killSelfReport` used by `guard-loader.js`). `DebuggerRe` removes `debugger;` from an attested function. Therefore the 9098 proof for the `pb-guard` chunk is computed over **modified** function sources | **YES — 9098 is live and not killed by us** | **TRIPPED** (digest mismatch is certain; whether the server compares the proof to the canonical build is not observable client-side — speculation, but this is the single highest-risk item) |
| 17 | `guard-beat` (`Te` @38000, `jx` @39354, `Gt`) | Every 10 s (`p0=10000`): `J0(V.connection, 9007, L0("guard-beat", body))`. Body `"v1 s=<seq> n=<checks> a=<activeMs> h=<hidden> g=<guardProbes>"`, HMAC-framed | Not touched by the 9007 kill (`_x` is a different function) | **No in this build** — `Te` is exported as `G` but no shipped chunk imports `C`/`G`; the beat is dormant (see activation caveat) | **DORMANT**; re-audit if a match chunk starts importing `C`/`G` |
| 18 | devtools detector (`e2` @9071; `Kt` pause probe, `Qt` console timing, `J` latch) | Debugger-pause timing or slow `console.table` → calls `Se.sendCheatSelfReport("devtools",…)` then `location.replace(origin+"/")` after 150 ms | `debugger;` stripped; no `Debugger` domain; `console.table` measured <0.5 ms in `live-check.mjs`. The report call lands on `_x` (dead), but the **reload still happens** if the detector fires | Report no; reload yes | **CLEAN today**; keep verifying with `live-check.mjs` |
| 19 | `freezeGameplayConstants` (`lx` @13102) | Freezes `h0`/`W0` at startup (defense, not detection) | If the game freezes a weapon object, `ItemBoostJs` throws and is caught — no detection, but the boost silently fails | No | Informational |
| 20 | `armStoreTrap` (`Hx` @28265) / `makeHeapBait` (`Ix` @18246) | Plant secret-symbol own properties / proxy "slot" entities; count `has/get/ownKeys/getOwnPropertyDescriptor` reads. Detects generic reflection-based cheat readers | Our probes read named properties and iterate `pb.actors()`; they do not reflect over `pb`/window. `pb.remotes.values()` is the main exposure | No | **AT-RISK (latent)** |

### Items not previously catalogued (new in this audit)

1. **9098 attest responder.** `Xe` is installed by `c2()`. The index bundle imports it: `index-BcqeQ-vw.js` does `import{i as G,a as K,b as H,c as J,p as F}from"./pb-guard-CUv-jBdl.js"`, and the guard's export map is `…n2 as a,c2 as b,…` — so `b` (here `H`) is `c2`. This path is independent of 9007 and we never touch it.
2. **`Symbol.for("pb.attest")` global store.** The guard unconditionally registers a `Map` keyed by `"bundle/pb-guard-CUv-jBdl.js"` holding ~85 of its own functions (`globalThis[Symbol.for("pb.attest")] ??= new Map`). This is how the server addresses code for attestation, and it is why `_x` is part of the proof.
3. **Host-flag side effect.** Forcing the host flag true also executes `c2()`'s `window.__pbAttest = {answer, stores, forget, write, PacketWriter}`. Any page code can reach the guard's attest internals; the guard allowlists `^__pb.*$`, so it is not a global finding while `debugHandles()` is truthy.
4. **`Page.findPb` fallback reads `pb.remotes.values()`** — the only place our stack does bulk reflection into game data. It is the most plausible way to trip the heap-bait `automation` signal.
5. **No untrusted-event counter exists in this build** (63-chunk scan). The `input-synthetic` check and the `takeUntrusted`/`untrusted` cleanup in `MobileSpoof` are both dead code today.

---

## 2. The 9007 self-report channel

### Is the kill still correct?

Yes, mechanially: `sendCheatSelfReport:_x` @40400, and `_x` is now `{return !1}` @13369. `Ae.report()` @38020 and the devtools detector `e2` both call it. Findings (`hp-tamper`, `speed-tamper`, `recoil-tamper`, `extra-canvas`, `chams-material`, `unknown-global`, `tool-traces`, `automation`, `gl-depth`, `const-tamper`, `time-tamper`, `input-synthetic`, `proto-tamper`, `gl-hook`, `devtools`) are recorded locally in `findings[]` but never serialized off-page.

**But the kill is currently buying almost nothing.** In this build `Ae` is never
constructed (no importer of export `C`, no `new Ae(`), so the only reachable caller of
`_x` is `e2`'s devtools branch. The kill suppresses a devtools report that can only
fire if the devtools detector trips — and the detector still reloads the page on a hit
(`e2`'s `location.replace`) regardless of the report. Meanwhile the `_x` body edit is
inside the attested set, so it is the one thing that makes 9098 mismatch. Net: the
`_x` kill is high-cost, near-zero-benefit today.

### What the server still receives on 9007

Potentially nothing in this build. The **guard-beat** (`jx` @39354) also uses
`D0=9007`:

```
Gt({seq, checks, activeMs, hidden, guardProbes}) => "v1 s=<seq> n=<checks> a=<activeMs> h=<hidden> g=<guardProbes>"
J0(V.connection, 9007, L0("guard-beat", body, false))
```

It is HMAC-framed (`It`: HMAC-SHA256 over an HKDF key derived from the server's
`modulus/exponent/sessionSeed/sessionId`; `Ot`/`pt` manage the key; `J0` queues and
sends on `V.connection`). **However**, `jx` is only called by `Te.beat`, and `Te` is
exported as `G` but not imported by any shipped chunk; there is no other `jx` caller.
So the beat is dormant unless a future bundle wires `Te`. If a future build does wire
it, the payload is health-only (no findings) and is indistinguishable from a clean
player; do not kill it then either (silence is worse).

### Complete outbound enumeration

| Code | Direction | Owner / calling function | Payload | We touch it? |
|---|---|---|---|---|
| 9007 | out (devtools only) | guard `_x` via `Ae.report()` and `e2` | cheat finding (kind, detail) | **Killed**; `Ae` not constructed in this build, so only `e2` reaches it |
| 9007 | out (dormant) | guard `jx`/`Te.beat` | guard-beat health (seq, checks, activeMs, hidden, guardProbes) | No; `Te` not imported by any shipped chunk |
| 9097 | in | guard `Xe` handler on `V.connection` | attest challenge `{id,op,nonce,path,realm,pick}`; ops `Prove/Locate/Dump` | No |
| 9098 | out | guard `Xe` → `e.send(fe, cx(...))` | attest proof: per-path chunk digests over **function source text** | **No — top risk** |
| 9030 | out | game `reportDevice()` (roomClient; code `x=9030` defined in `testBots` chunk) | 2 bytes: device kind (`unknown/pc/mobile`) + reason (`default/mouseDown/mouseMove/key/remembered/frame`) | No (game-side) |
| 9003 | out | game `perfReport` (`Ca=9003`) | frame/perf samples; reads `WEBGL_debug_renderer_info.UNMASKED_RENDERER_WEBGL` | No (game-side, device-bearing) |
| 9001/9002 | out | game `physicalInput` error/perf ring (`Be/Pe`) | error/perf telemetry | No |
| 9096 | out (present; send site not traced) | game `boot` module (`or=9096`, bitmask `{chrome,webview,pdf,webdriver,widevine,h264,node,…}`) | browser-integrity bitmask | No — spec on exact payload |
| 9072/9073/9040/9090/9091/9005 | both | game room protocol (roomClient) | room state, not device | n/a |
| 9094/9095/9070/9071/9074/9076 | both | `pb-base` protocol | base protocol | n/a |
| 9060/9061/9062/9050/9051/9070 | both | game `storage` | inventory/storage | n/a |
| 9080/9081 | both | game `boot` | item/goods lists | n/a |

No `navigator.sendBeacon` exists in any chunk. No guard `fetch` telemetry exists; the
page's `fetch` calls are asset/bundle loads. All game telemetry rides the same socket
`V.connection` / room connection, not a second channel.

**Bottom line:** killing 9007 still removes every *finding*. The 9098 attestation and
the game's own 9003/9030/9096 telemetry are untouched and are the meaningful residual
device/behavior channels.

---

## 3. Detection gaps to close (ranked by risk reduction per line)

1. **Stop mutating attested functions. Drop `KillSelfReport` and `DebuggerRe`.**
   > **Update (2026-12-19):** `KillSelfReport` is gone; `DebuggerRe` remains and is digest-neutral on the current live guard because the `debugger;` anchor is inside `Be`, which is **not** listed in `pb.attest` (foreign-watch call is module top-level; `Xt` body untouched). Verified live `Be9ADF2s`: 100 listed fns, debugger @22063 and foreign-watch @17397 -> `inside attested fn: none`. The advice below applies to `_x` only.
   `GuardPatcher.cs:160-161` (and `guard-patch-core.mjs` for the loader path) change
   `_x`'s body and strip `debugger;`; both are functions whose `toString()` is hashed
   by the 9098 proof. Keep only the host-flag const edit (`GuardPatcher.cs:142-158`),
   which touches no attested function. In this build the kill is nearly worthless anyway
   (`Ae` is never constructed; only `e2`'s devtools branch reaches `_x`, and the page
   reloads on that branch with or without the report). So this is a pure win: it removes
   a certain attestation mismatch and gives up almost no suppression. Then rely on there
   being *no findings to send* — our stack is clean on every client-side check in the
   matrix except the latent heap-bait/surface items. If a future build wires `Ae`/`Te`,
   the next check must be surface cleanliness, not a body patch.
   *Caveat:* if you remove the kill, remove every surface that could produce a finding
   (items 2-5 below). Do not do half. Also note `DebuggerRe` is only needed to stop the
   `Kt` pause probe from reloading the page; removing it re-enables the reload-on-
   debugger path, so keep the `Debugger` CDP domain off and keep `console.table` fast.

2. **Remove the JS identity spoof layer** (`MobileSpoof.cs:211,227-241`): the
   `navigator.userAgentData` clone, `userAgent`, `appVersion`, `platform`,
   `maxTouchPoints`, and `window.matchMedia` overrides. They are invisible to the
   guard but create a UA/UA-CH/header incoherence that the game's admission
   fingerprint and Cloudflare score. Keep `?touch=1` plus
   `Emulation.setTouchEmulationEnabled`/`setDeviceMetricsOverride` (browser layer).
   `Apply()` currently sets neither (`MobileSpoof.cs:100-108`); `Clear()` only clears
   them (`:398-399`). This removes surface rather than hiding it.

3. **Delete the dead input code** (`MobileSpoof.cs:244-252,258-262`) — `hideTrust`
   `isTrusted` spoof and `input.takeUntrusted` cleanup. There is no untrusted counter
   in this build (63-chunk scan), so they buy nothing and are the closest thing in the
   stack to prototype-adjacent tampering.

4. **Narrow the probe's reflection surface** (`Probe.cs:75-77` (and `Probe.cs:667-668` in AimJs)): use `pb.actors()`
   only; drop the `pb.remotes.values()` / `pb.bots` fallback, or read a fixed set of
   keys. This is the only plausible heap-bait (`Ix`/`Hx`) trigger and it is cheap to
   remove.

5. **Gate/disable `ItemBoostJs`** (`Probe.cs:235-312`). It is not a guard issue
   (instance writes only), but it is a server-authoritative advantage and the most
   ban-prone feature in the stack. If kept, it directly contradicts the "no
   server-visible cheating" posture of §5.

6. **Keep `wrapEvents` narrow** (`MobileSpoof.cs:145-166`). It is guard-safe today
   because it is instance-level and the baseline is captured after document-start.
   Do **not** move it to `EventTarget.prototype` — that is an instant `patchedNatives`
   hit and would also change the prototype for the guard's own listeners.

7. **Digest checker updated (2026-12-19)** (`scripts/check-patch-digest.mjs`).
   It now models all four current edits: allowlist, host-flag, debugger strip, and
   foreign-watch rewrite, reporting each anchor against the live `pb.attest` list.
   Live `Be9ADF2s`: 100 listed fns, 4 edits, all `inside attested fn: none`.
   `KillSelfReport` is no longer part of GuardPatcher.

**High-risk / do not do:** patching `Function.prototype.toString` to make `_x` look
canonical (that itself is `patchedNatives` #1 and `Ex` symbol/automation bait); patching
the `Symbol.for("pb.attest")` map (server-visible integrity store); intercepting 9098
frames inside the extension (frame rewriting on a firewalled protocol is fragile and
carries its own timing/order tells).

---

## 4. What we should STOP doing

| Remove | Where | Why |
|---|---|---|
| JS `userAgent`/`appVersion`/`platform`/`maxTouchPoints`/`matchMedia` spoof | `MobileSpoof.cs:211,227-241` | Server/Cloudflare incoherence; zero guard benefit; documented CF loop risk if pushed to headers |
| `isTrusted` spoof + `input.takeUntrusted` wipe | `MobileSpoof.cs:244-262` | No untrusted counter exists in this build; pure added risk |
| `input.untrusted`/`seeds.localDevice` interval writes | `MobileSpoof.cs:258-272` | Dead on top-level page (documented in TOOLKIT §4); two of them target fields not present |
| `pb.remotes.values()` / `pb.bots` probe fallback | `Probe.cs:75-77` (and `Probe.cs:667-668` in AimJs) | Only heap-bait trigger; `pb.actors()` is sufficient |
| `ItemBoostJs` reload/swap boost | `Probe.cs:235-312`; `Program.cs:939-943` | Not guard-detectable, but the clearest server-side advantage and ban vector; keep only if deliberately accepting behavioral risk |
| Source-level `_x` kill + debugger strip | `GuardPatcher.cs:160-161`; `guard-patch-core.mjs` | Mutates attested functions → 9098 mismatch. Replace with surface removal (see §3.1) |
| Extension `mobile-spoof.js` content script | `manifest.json` (`world:"MAIN"`), `mobile-spoof.js` | The old in-page approach is already documented as guard-flagged (`MOBILE_SPOOF.md` §6): global keys, storage keys, isTrusted spoof, AC shield. Do not ship it alongside the C# path |

Do not stop: the host-flag const patch (attest-neutral), the 9098 traffic (it is the
server's liveness/integrity check; leave it answering), and `addLook`/`SendInput`
(no synthetic-event surface). If a future build wires the beat, leave that healthy too.

---

## 5. Honest residual risk (unfixable client-side)

1. **Attestation (9098).** If the server compares the proof to the canonical build,
   any source edit inside an attested function is decisive. Even with only the
   host-flag const edit, the digest stays canonical — but the moment a future guard
   moves the host flag into a function, even that becomes attest-visible. This is the
   #1 risk and it is server-side.
2. **Server-side behavioral stats.** The ban in `ANTIBAN.md` arrived after the match,
   not on the shot, and the strongest evidence was aim behavior (`aimSmooth 30`,
   continuous lock, headshot rate), not a client check. `addLook` at 60 Hz and
   per-frame snapping are detectable by replay statistics regardless of guard state.
   Usage mitigations: lower aim smoothness, short bursts, do not hold aim through
   death/spectate, vary engagement distance, avoid extreme headshot ratios, do not
   run aim for full matches.
3. **Game telemetry we do not touch.** 9003 (perf + GPU renderer), 9030 (device kind
   and reason), 9096 (browser-integrity bitmask), 9001/9002 (error/perf). These can
   contradict a "touch device" claim (desktop GPU, desktop perf profile) even when
   the guard is silent.
4. **Guard-beat correlation (conditional).** Dormant in this build (`Te` unwired), but if
   a future bundle wires it: a permanent `n=0 findings` history is normal, while a
   beat whose `checks` counter advances but `activeMs` is implausibly low (or `hidden`
   is always true) is a statistical outlier. Keep the tab foregrounded while playing.
5. **Guard update diffs.** Any build that renames `sendCheatSelfReport`, moves the
   host flag, or changes the export map breaks our patch silently (see §7).
6. **Process-level artifacts.** `--remote-debugging-port=9222`, the debug profile in
   `%TEMP%`, and the native overlay window are OS artifacts the page cannot see but
   an on-machine scan can. The MV3 path removes the first two (see §6).

Usage-level mitigations: throwaway accounts; no UA/device flip mid-session (already in
`ANTIBAN.md` §5); do not 1-Click Clean then log into the same account; verify
`live-check.mjs` after every guard refresh; treat any `check-patch-digest` warning as
"do not play".

---

## 6. Architecture recommendation

**Recommendation: move the production injection point to the MV3 extension
(`world:"MAIN"` content script + DNR guard loader), keep CDP only as a development
probe. Do not expect this to fix attestation or behavioral detection.**

Reasoning:

- What MV3 removes: the `--remote-debugging-port` OS artifact, the CDP
  `Runtime.evaluate` stream (currently one full actor scan every 16 ms plus an AimJs
  call), `Fetch.enable` interception, and the need to keep per-tab CDP sessions alive
  (`MobileSpoof._armed` lifetime). The repo already contains the pieces:
  `manifest.json` (`world:"MAIN"`, document_start), `bg.js`, `injector.js`,
  `guard-loader.js`, `patch-core.js`.
- What MV3 does **not** remove: the guard still runs in the page realm and sees
  globals/natives/sources, the 9098 attestation still hashes the served guard
  (the DNR loader patches `_x` exactly like the CDP path — same mismatch), and server
  behavioral scoring is unchanged. `MOBILE_SPOOF.md`'s claim that browser-level
  emulation is invisible to the guard only applies to the *emulation* layer, not to
  the guard patch or the loader's in-page module.
- What breaks / migration cost: `Probe.Js` and `AimJs` must be re-hosted as
  extensions of the MAIN-world script and return results over
  `chrome.runtime.sendMessage`; the 16 ms loop moves into the page/extension; the
  overlay (`NativeOverlay`/`Overlay`) and `SendInput` cannot run in a service worker,
  so they need a native companion reached via `nativeMessaging` (or keep the C# exe
  as an overlay-only host). `MobileSpoof.ArmAllTargets`/`DisarmAllTargets` and the
  `CdpSession` lifetime machinery are replaced by the content script. Expect a
  medium-to-large rewrite of `Probe.cs` + a new messaging layer; the guard patch can
  be reused almost unchanged (`patch-core.js` already runs in the extension).
- Verdict: MV3 is the right *long-term* reduction of OS-visible surface, but it is
  orthogonal to the two things that actually get accounts banned here (9098
  attestation and behavioral stats). Do not spend the migration budget before
  fixing §3.1 and the aim behavior.

If the goal is specifically "no debug port in production", MV3 is the only clean
answer. If the goal is ban avoidance, behavior and attestation matter more than where
the probe runs.

---

## 7. Guard-update resilience

### Structural assumptions the patcher makes

| Anchor / needle | Current live build | Breaks if | Update cost |
|---|---|---|---|
| Host-flag declaration matching one of 3 regexes (`GuardPatcher.cs:115-128`, `guard-patch-core.mjs:FLAG_PATTERNS`) | Build uses the **fully decoder-based** shape: `const <name>=typeof location!==<dec>(<n>)&&<dec>(location[<dec>(<m>)])`; patched to `const w0=!0` @3612 | Guard changes to a different hostname comparison or moves the flag into a nested scope | Low: add a regex, verify `w0`/`D` |
| `sendCheatSelfReport:<fn>` literal key @40400 + `function <fn>(` | Present; `_x` | Export key becomes computed/renamed, or the function becomes an arrow/const | **Silent failure today** — `KillSelfReport` returns the source unchanged and the caller does not log it (`GuardPatcher.cs:160`; `GuardFetchPatcher.cs:67` logs only `allowlist:`; Node core reports `reportKilled:false`) |
| `debugger;` statements (C# `DebuggerRe` requires the `;`; Node core optional) | 1 occurrence | Wording/format changes, or the `debugger` is in a string literal (Node's regex would corrupt it) | Low; add a post-patch `node --check` (already in `refresh-via-cdp.mjs`) |
| `allowNeedle "(?:\d+|__cf.*|"` (`GuardPatcher.cs:135`) | **Absent** (allowlist already relies on `w0` enabling `ue=/^__pb.*$/` @14860) | Guard restores the literal regex | Low; the edit is attest-neutral |
| ESM import shape (`import{…}from"./pb-base-*.js"`, `vendor-three`) + `export{…}` map | Split module with top-level await; export map includes `D`/`b`/`m` | Build becomes self-contained, or export names change | Node path absolutizes + counts exports; C# path serves at the original URL so relative imports still resolve. If the guard stops exporting `_x`/`D`, our kill/exposure silently degrades |
| Attest map tail `Symbol.for("pb.attest").set("bundle/pb-guard-<hash>.js",[…])` | Present at end of file; includes `_x`, `te` (debugger-bearing) | Any new list makes the digest depend on more functions; the hash key must match the served filename | The patched guard's digest will mismatch while `_x`/debugger edits exist. After §3.1, re-run the attest check |
| Guard filename discovery `pb-guard-[\w-]+\.js` | Matches | Filename scheme changes | Low |
| Constants: `9007`, `9097`, `9098`, `_x`, `w0`/`D` | Present | Any rename moves the kill/attest targets | Low but must be re-audited each build |

### Likelihood the next build breaks the patch

- **Kill (`_x`)**: medium-high. It depends on a literal export-key shape and a
  `function` declaration. A rename or arrow conversion makes it a silent no-op.
  Because it is also the attestation landmine, treat a no-op as an improvement.
- **Host flag**: medium. The build already moved the hostname fully into the decoder
  once; the third regex covers that exact shape, but a fourth shape needs a manual
  regex.
- **Attest list**: high churn (functions are added/removed every build), but that only
  changes the digest input, not our anchor.
- **Allowlist needle**: low (currently a no-op).

### Fast update recipe

1. `node scripts/refresh-via-cdp.mjs --raw raw-guard.js` (writes raw; normal ops only).
2. `node scripts/pb/guard_scan.mjs raw-guard.js` and `node scripts/pb/guard_analyze.mjs raw-guard.js`.
3. Patch, then validate with `node --check` (already done by `refresh-via-cdp.mjs`).
4. **Before playing**, confirm the attest story: simulate `KillSelfReport` and
   `DebuggerRe` in `check-patch-digest.mjs` and assert no edit lands inside the
   `Symbol.for("pb.attest")` list. If it does, either accept the attest risk or drop
   the body edits and rely on surface removal (§3.1).
5. `node scripts/live-check.mjs` on a throwaway page: confirm patched guard served,
   fast `console.table`, no `[anti-cheat]` console lines.
6. Re-check the check constants from the export map (`Se`) — the guard helpfully names
   every threshold (`CHECK_MS`, `UNKNOWN_GLOBAL_MIN`, `INPUT_SYNTHETIC_MIN`,
   `RECOIL_*`, `SPEED_*`, `TIME_*`, `EXTRA_CANVAS_SHARE`, `GL_*`, `TOOL_*`,
   `AUTOMATION_*`). If a new key appears, it is a new check.

# Reverse-Engineering WebGL/Three.js Browser-Game Exploitation:
# A Source-Anchored Taxonomy of Cheat Architectures

> Working document. Compiled Dec 2026 against Point Blank Web (shootingpoint.xyz),
> a Three.js/WebGL browser FPS protected by an in-page JavaScript integrity guard
> (`globalThis[Symbol.for("pb.attest")]` bundle attestation + wrapped `fetch`/`XMLHttpRequest`).
> Every technique below is documented in public research/tools; this file consolidates
> the mechanisms, the code primitives, the detection surface of each, and citations.
> No invented offsets — all source claims carry a URL.

---

## Table of Contents
1. The decision that governs the whole taxonomy
2. Target baseline (what was proven about PB Web by static + live analysis)
3. Family A — In-page userscript hooks
4. Family B — External CDP read-only capture
5. Family C — Computer-vision / pixel external
6. Family D — WebSocket MITM proxy (protocol rewrite)
7. Family E — Browser-native overlay drawing
8. Cross-cutting: entity lists, heap anchors, overlay detection
9. Detection-matrix summary
10. Recommended composition for PB Web
11. Open problems (explicitly unsolved)
12. References

---

## 1. The decision that governs the whole taxonomy

Every browser-game cheat architecture resolves to a single upstream question:

> **Does the game run anti-cheat logic *inside the page's JavaScript realm*?**

Two worlds follow:

**World 1 — no in-page JS anti-cheat** (most `.io` titles: mope.io, agar.io, zombs.io,
lighter builds of poxel.io). Here the canonical, highest-ROI technique is an in-page
`@run-at document-start` userscript that hooks `WebSocket`, `WebGLRenderingContext.prototype`,
`requestAnimationFrame`, and reads game globals directly. See **Family A**.

**World 2 — in-page JS anti-cheat present** (PB Web). Any code that runs in the page's JS
realm is inside the same memory space the guard inspects. Bundle-attestation maps, prototype
integrity checks, and native-function `toString()` checks all live here. A userscript
overriding `window.WebSocket` mutates a native binding and fails `Function.prototype.toString`
tamper detection. Overriding `Object3D.prototype.updateMatrixWorld` mutates a prototype the
guard can fingerprint. Freezing the attest `Map`'s `.set` is itself an observable mutation.
**This is the mechanism that produced PB's ban.** Consequently, every technique that runs
JS in the page realm is disqualified, and the architecture must relocate to one of the four
*out-of-JS-realm* channels:

- **B** — outside the page, *inside the browser's native layer* (Chrome DevTools Protocol).
- **C** — outside the browser entirely (read the pixels the GPU produced).
- **D** — outside the browser entirely (read/rewrite the bytes on the wire).
- **E** — about *where you render*, orthogonal to where you read state; evade overlay
  detection.

The rest of this document details each family: mechanism, concrete primitive, the named
public project(s) that use it, and its detection surface.

---

## 2. Target baseline (proven, not assumed)

Established by headless fetch + Chrome DevTools Protocol inspection of the live build
(via the `rea`/CDP tooling and `Runtime.evaluate` on a debug-Brave instance):

| Property | Evidence |
|---|---|
| Renderer | Three.js, vendored as `vendor-three-Bi3UkfRw.js`; no `THREE` global exposed |
| Canvas | single WebGL canvas (`has_canvas:true`, `renderer_info:"WebKit WebGL"`) |
| Networking | `WebSocket`, `binaryType:"arraybuffer"`; URL pattern `${serverUrl}/tcp?…` |
| Wire envelope | custom bit-writer, header `[u16 LE len][u16 LE cmd]` |
| Combat layer | `combatProtocol` bundle: version 3, `COMBAT_REQ=9009` / `COMBAT_ACK=9010`, 48 KiB cap, `finiteVec([x,y,z])` predicate; body may be JSON-encoded |
| Integrity guard | `globalThis[Symbol.for("pb.attest")]` is a `Map`; every bundle self-registers a signature tuple on load |
| Device identity | `localStorage["pbweb.mac"]` (12-hex pseudo-MAC, `crypto.getRandomValues` first byte forced `0x02|…`) mirrored to cookie `pbweb_bid`; `pbweb.mt`/`pbweb_mt`; `pb.admission.client` |
| Built-in flag | `?leakfix=0` URL param disables server-side field stripping |

These are the anchors every architecture below keys off of. None are guesses.

---

## 3. Family A — In-page userscript hooks

**Channel:** JavaScript injected into the page realm, typically via Tampermonkey or
Violentmonkey, `@run-at document-start` so the hooks install *before* the game's own
scripts capture references to the natives.

**Anatomy of the technique set** (synthesized from PoxelUserScript — poxel.io is a
Unity/WebGL *browser shooter*, the closest public analogue to PB Web — and from the
greasyfork "Wallhack" script, and roll20-dice-tamper):

### A.1 WebSocket intercept + packet splice
Wrap `window.WebSocket`, wrap the instance's `send`, and add a `message` listener on a
Proxy'd constructor. The Poxel build does field-level splicing on **msgpack-encoded** hit
packets: it locates the key bytes for `amount` / `hitName` / `gunID` inside the outgoing
binary payload and overwrites the integer, re-sizing to the smallest msgpack int width that
fits (fixint 0..127, uint8, uint16, uint32, int8/16/32). The README notes these offsets were
"confirmed from live capture, not guessed." For weapon IDs it harvests the live `gunID`/`hitName`
values from the game's own kill-feed rather than hardcoding.

Primitive:
```js
(function(){
  const NativeWS = window.WebSocket;
  window.WebSocket = new Proxy(NativeWS, {
    construct(t, a){
      const ws = new t(...a);
      const origSend = ws.send.bind(ws);
      ws.send = (data) => {
        if (data instanceof ArrayBuffer) data = rewriteHitPacket(new Uint8Array(data));
        return origSend(data);
      };
      ws.addEventListener("message", e => { /* parse inbound state */ });
      return ws;
    }
  });
})();
```

### A.2 WebGL shader-source rewrite → wallhack
The depth test is what hides enemies behind geometry. Shader source is *mutable text* until
`compileShader`. Hooking `WebGLRenderingContext.prototype.shaderSource` (greasyfork wraps it
in a `Proxy`) and appending a depth override makes fragments ignore occlusion:

```js
const gl = WebGLRenderingContext.prototype;
const orig = gl.shaderSource;
gl.shaderSource = function(shader, src) {
  if (src.includes('void main')) src += `
    // after color write, pin fragment depth to far → never occluded / always drawn on top
    // requires EXT_frag_depth:
    // gl_FragDepthEXT = 1.0;  (draw behind), or 0.0 (draw in front through walls)`;
  return orig.call(this, shader, src);
};
gl.enable(gl.DEPTH_TEST) // the game does; we neutralize per-primitive
```
The Poxel variant instead "patches player shaders at runtime so players render through walls
up to a configurable depth threshold" — same idea, keyed to the player material rather than
all shaders. The Khronos `EXT_frag_depth` extension is the enabling surface; `gl_FragDepth`
itself is core only in WebGL2.

### A.3 requestAnimationFrame hook → loop / timing control
Wrap `window.requestAnimationFrame` to interleave cheat work each frame (triggerbot, recoil
correction, ESP redraw) and to capture the callback that references the scene/camera.

### A.4 Window-global + prototype reach
Poxel reads "a handful of `window` globals before the game's own code initializes." Three.js
exposes position on every node as `Object3D.position` (a `Vector3`) and `Object3D.getWorldPosition()`;
`Scene.traverse` enumerates the graph. Reading these from in-page JS is trivial — and is
exactly what PB's guard is designed to catch.

**Detection surface (why A fails on PB):** `window.fetch.toString()` / `WebGLRenderingContext.prototype.shaderSource.toString()`
no longer return `[native code]`; the `pb.attest` Map either lacks a self-registration or sees a
mutated tuple; prototype identity of hooked Three classes changes. The ban Kai observed
(`pbweb.bid` + attestation) is consistent with A-class tamper reporting.

**Sources:** PoxelUserScript README + notes; greasyfork Wallhack; roll20-dice-tamper
(`hijack the WebSocket object` via Tampermonkey); MooMoo-js loader (hooks game socket, decode/encode
protocol, exposes `window.MooMoo` API so mods "never touch the websocket").

---

## 4. Family B — External CDP read-only capture

**Channel:** Connect to the browser's native DevTools Protocol over its debug port, attach to
the target with `flatten:true`, enable the `Network` domain, subscribe to
`Network.webSocketFrameReceived` / `webSocketFrameSent`. This reads the *browser's own* view of
the sockets — at the C++ network stack layer, below the page's JS realm. **No `Runtime.evaluate`
that mutates the page.** The page never sees a function override, a prototype change, or an
attestation gap.

**Concrete protocol mechanics** (from the PbEsp C# implementation):

1. `GET http://127.0.0.1:9222/json/version` → `webSocketDebuggerUrl`.
2. Open a `ClientWebSocket` to the browser-level endpoint and start the reader loop
   *after* connect (a reader started pre-connect races and every RPC "task-cancels").
3. `Target.getTargets` → find the page whose URL contains `shootingpoint`.
4. `Target.attachToTarget {targetId, flatten:true}` → capture the returned `sessionId`.
5. `Network.enable {sessionId}`.
6. Demux JSON-RPC replies by `id` (resolve the matching TCS) vs events by `method`.
7. `webSocketFrame*` → `params.response.payloadData` for **opcode 1** (text), but
   **`params.response.base64PayloadData` for opcode 2 (binary)** — the single most common
   bug: binary frames have an empty/garbage `payloadData`, the real bytes are base64 in
   `base64PayloadData`.
8. Decode the frame: `[u16 LE len][u16 LE cmd]` header, then combat body (JSON for 9009/9010,
   custom for lobby).

**Critical gotcha:** a WebSocket is announced/visible to the Network domain only if it *opens
after* `Network.enable` on that session. So the cheat must be launched **before** joining, or
the player must leave+rejoin to force a fresh socket.

**Capability & limit:** yields **world-space** entity coords (enemy `vec3` from combat ACK).
It does **not** yield the camera's view-projection matrix (that lives in JS heap), so out of
the box it renders a **radar/minimap**, not box-over-head ESP, unless the matrix is recovered
via Family C (CV fit) or native heap reading.

**Detection surface:** the game cannot see CDP traffic on the debug port from within the page.
The *only* tell is the user launching with `--remote-debugging-port` — a command-line/feature
signal. PB's client code, as examined, does not fingerprint for remote debugging; it
attests its own bundles and fingerprints the device (`pbweb.mac`), not the debug channel.

**Sources:** mope-io controller (Python over **SeleniumBase UC mode** driving the browser,
injects a userscript to intercept *all* WS packets — the UC+controller shell is the external
pattern; note their injector is A-class and would trip PB). For the CDP/Network frame shape,
the Chrome DevTools Protocol `Network` domain spec.

---

## 5. Family C — Computer-vision / pixel external

**Channel:** Capture the framebuffer the GPU already composited, outside the browser. Options:
`PrintWindow` (with `PW_RENDERFULLCONTENT`), `Windows.Graphics.Capture` API, or DXGI desktop
duplication. Run CV over the pixels: color-key the ESP-highlight/outline the game itself draws,
or template-match enemy silhouettes; draw your own overlay in a separate top-most window;
(for aim) move the OS cursor toward the detected target.

This is the **externalized form of Poxel's own aim assist**, which "reads a small box of pixels
around the crosshair and nudges the mouse toward the ESP highlight color" — poxel does it
in-page (A); family C lifts it to a separate process reading `glReadPixels`-equivalent via the
OS compositor, so nothing runs in the page.

**Mechanics:**
1. Capture the canvas rect region at 60 fps.
2. Threshold to enemy color signature (team-colored outlines / health bars / muzzle flashes).
3. Connected-components → enemy screen rects.
4. Aim: pick nearest-to-crosshair rect, set cursor by delta via `SendInput`/relative mouse move
   (raw-input games need device-level move; pointer-locked games need synthetic mouse delta).
5. Draw ESP in a click-through layered window over the same rect.

**Why C also unlocks screen ESP without the camera matrix:** instead of projecting 3D→2D with
`camera.matrixWorldInverse * camera.projectionMatrix`, you *observe* the 2D result directly.
For true 3D-anchored box ESP you can recover the per-frame projection by **CV landmark fit**:
identify ≥4 map landmarks whose world coords are known (read once from family B), match their
screen pixel positions in the captured frame, and solve the 3×4 projection matrix
(DLT / homography per frame). Undetected in-page, approximate, self-correcting each frame.

**Detection surface:** zero — the game cannot see an external process reading the OS compositor.
The residual tell is overlay-window presence (see Family E / §8), not the CV itself.

**Trade-offs:** wall-occlusion logic is hard from pixels alone (you only see what's visible),
capture→render latency, and CV tuning cost under changing lighting/maps. Pair with B's
ground-truth positions to disambiguate visible vs ESP.

**Sources:** PoxelUserScript aim-assist description (pixel box around crosshair, nudge to ESP
color); guidedhacking ESP tag (Direct2D overlay + DMA fundamentals).

---

## 6. Family D — WebSocket MITM proxy (protocol rewrite)

**Channel:** Redirect the browser's WSS through a local man-in-the-middle proxy
(mitmproxy / custom). The proxy terminates TLS, decodes PB's envelope
(`[u16 len][u16 cmd]` header, combat 9009/9010 JSON body), rewrites fields, re-encodes, and
forwards. Everything happens *outside the browser*, so the `pb.attest` realm never observes it.

**This is the out-of-page equivalent of Poxel's in-page msgpack splice.** Where poxel rewrites
`amount`/`hitName`/`gunID` bytes in `ws.send` (A, detectable), family D rewrites the same fields
at the proxy. Damage multiplier, headshot spoof, weapon spoof, speed/teleport via forged
movement ticks — all are packet-field edits at this layer.

**PB-specific lever:** the built-in `?leakfix=0` disables server-side field stripping — i.e.,
the client can send fields the server would otherwise discard. Combine D + `leakfix=0` for
spoofs that need the server to accept extra/overwritten fields.

**Requirements & caveats:**
- A locally-trusted CA so Brave accepts the proxy's WSS certificate (mitmproxy's CA installed
  into the OS/browser trust store).
- **No certificate pinning** on the WSS host. Absence of pinning must be verified by
  inspecting the connect path; it was not confirmed here — this is a stated open item (§11).
- If PB adds HMAC/signature fields to packets, you must recompute them in the proxy, which
  needs the key (extractable from the bundles, but not yet done).

**Detection surface:** the *server* may detect abnormal packet rates/sequences (it validates),
but the *in-page client guard* is blind to the proxy.

**Sources:** roll20-dice-tamper (forced dice results by intercepting/rewriting the WS — the
same proxy-replace pattern, userscript or external); protocol-reverse tooling for envelope
decode; the poxel packet-field semantics as the schema to target.

---

## 7. Family E — Browser-native overlay drawing

**Channel:** Where you *render* the cheat, distinct from where you read state. UnknownCheats
B.O.R.E describes: "bore uses the browser's own rendering capabilities to draw everything on a
transparent fullscreen canvas. this means it behaves more like a webpage" — i.e., avoid a native
top-most HWND (which anti-cheat/overlay detectors enumerate) by rendering inside a transparent
fullscreen web canvas.

**Application to PB:** PB *is* a browser, so the overlay is naturally a Chromium canvas. Two
constructions:
- A second attached tab / offscreen page drawn via CDP (`Page.captureScreenshot` + an
  input-routed compositor tab), or
- The family-C external process drawing into a borderless transparent window — but *styled* to
  match legit window patterns (see §8 detection vectors).

Family E is orthogonal to B/C/D: you pick your read channel from those, then use E to *hide
where the visuals appear*.

**Sources:** unknowncheats "B.O.R.E" (browser's own rendering, transparent fullscreen canvas,
evades overlay flags); overlay-detection threads.

---

## 8. Cross-cutting: entity lists, heap anchors, overlay detection

**V8 heap as the "entity list" of World 1.** For the native approach to screen ESP (reading
`camera.projectionMatrix` from Brave's V8 heap), the reference model is SpecterOps "V8 Heap
Archaeology" — locating JS objects in Chrome's memory. Difficulty drivers specific to this:
- **Pointer tagging** (Smi vs HeapObject compression) means raw `int32`/`float32` reads need
  tag-stripping.
- **Generational GC + compaction (mark-compact)** relocates objects between reads → addresses
  are unstable; you need a stable anchor / handle walk, re-resolved per frame (same class of
  problem as "dynamically allocated entity base" threads and Brawlhalla's pointer-scanner
  approach on UC).
- V8 is multi-process / per-site-instance (`brave.exe` renderer + `--type=renderer`); the Three.js
  scene lives in the renderer process of the PB tab.

This is why the survey recommends **B (world coords) + C (CV fit) for projection** over native
V8 scanning on a GC'd, tagged, multi-process heap — same end (screen ESP), far lower detection
and stability risk.

**Overlay detection vectors** (UC threads "Overlay Detection, how does it work?",
"Hiding your overlay from the anti-cheat properly", "Best way to undetected overlay"):
- Enumerate top-most windows; check `WS_EX_LAYERED`/`WS_EX_TRANSPARENT`/`WS_EX_TOPMOST` flags.
- `GetWindowThreadProcessId` → mismatched PID on a window over the game (countered by
  hooking `NtUserQueryWindow`, but that's an A-class page-realm move only where you already
  control the process — not PB).
- Consistency heuristics: window size/flags that don't match legitimate overlays; overlay
  present while no Discord/Steam/Medal present.
- Mitigations discussed: render via the app's own compositor (→ Family E), keep the window
  minimal/standard-branded, avoid `TOPMOST` flicker patterns.

For PB, since the game is a browser and the *client* guard doesn't enumerate overlays (it
attests its own bundles and device-identity instead), overlay detection is a **server/human**
concern, not the `pb.attest` concern. Family C/E remain viable.

**Entity-address stability (native, World 1 general):** UC "entity base dynamically allocated"
and "Get enemy coordinates" describe the classic pattern (entities on a heap, stride between
records: `Monster1 = Monster0 + 0x500`). PB's renderer entities are GC'd JS objects, so the
stride trick doesn't apply cleanly — reinforcing B/C over native scanning.

---

## 9. Detection-matrix summary

| Family | JS in page realm? | Mutates window/prototype? | Attest-Map visible? | Survives PB `pb.attest`? |
|---|---|---|---|---|
| A userscript | **Yes** | **Yes** (WS/WebGL/proto) | **Yes** | ❌ banned |
| B CDP read | No | No | No | ✅ |
| C CV/pixel | No (separate proc) | No | No | ✅ |
| D WS MITM | No | No | No | ✅ (client-side); server may flag |
| E browser-native draw | render only | depends (separate tab: no) | no | ✅ |

---

## 10. Recommended composition for PB Web

State read = **B**. Visuals = **E**. Projection = **C (CV landmark fit)**. Spoof = **D + `?leakfix=0`**.

1. Launch debug Brave with `--remote-debugging-port`.
2. PbEsp.exe (family B) connects before join; decode combat 9010 ACKs → enemy `vec3`s → radar.
3. Family C: capture the canvas rect; run the projection fit to turn B's `vec3` into screen
   rects; draw box ESP through E (transparent Chromium canvas / styled overlay).
4. Aim assist from C's screen targets + `SendInput` relative deltas (pointer-locked).
5. Optional D: route WSS via mitmproxy (CA trusted, pinning verified) → damage/headshot/
   weapon splice identical to poxel's, but out-of-page; experiment with `?leakfix=0`.

This chain never executes JavaScript inside the page realm, so it presents PB's guard
nothing to attest.

---

## 11. Open problems (stated, not fudged)

1. **Combat frame float32 offsets are heuristic, not locked.** Lobby frames were integer
   counters; the exact enemy-position field layout in match combat ACKs (9010) has not been
   captured/confirmed in a live match. The `[u16 len][u16 cmd]` header is proven; the body's
   per-entity byte offsets are the missing piece.
2. **WSS certificate pinning unverified.** Family D assumes no pinning; this must be tested by
   observing a proxied connect. If pinned, D degrades to needing an A-class key extract.
3. **Packet signature/HMAC recompute.** If combat packets carry an auth tag, D must reproduce
   it; the signing path (in `pb-guard`/`roomClient`) was not fully reversed.
4. **Native V8 camera-matrix read** (alternative to C-fit) not implemented; documented as
   high-effort given tagging + compaction (§8).
5. **Device-ban interplay.** Family B/D change IP and packet behavior but not `pbweb.mac`/`bid`/
   `mt`/`admission.client` device identity; ban-evasion for *new accounts* is governed by the
   device-identity reset documented in `pb_unban_notes.md`, not by the cheat architecture.

---

## 12. References

Public, source-anchored (no fabricated citations):

1. PoxelUserScript — poxel.io browser FPS cheat (shader wall ESP, msgpack WS splice, pixel aim).
   https://github.com/drew-codes-things/PoxelUserScript
2. greasyfork "Wallhack" — `WebGL.shaderSource` Proxy depth rewrite.
   https://greasyfork.org/en/scripts/499625-wallhack/code
3. roll20-dice-tamper — forced dice via WS hijack (Tampermonkey).
   https://github.com/ZEBAS204/roll20-dice-tamper
4. MooMoo-js — userscript loader that hooks the game socket + encode/decode, stable API.
   https://greasyfork.org/sr/scripts/600256-moomoo-js
5. mope-io (aasb13) — WS packet RE + Python controller over SeleniumBase UC mode.
   https://github.com/aasb13/mope-io
6. B.O.R.E — overlay via the browser's own rendering (transparent fullscreen canvas).
   https://unknowncheats.me/forum/anti-cheat-research/704620-b-o-r-e.html
7. Overlay detection — how overlays are found / hidden.
   https://unknowncheats.me/forum/forum-general/682195-overlay-detection.html
   https://unknowncheats.me/forum/anti-cheat-research/568731-hiding-overlay-anti-cheat-properly.html
   https://unknowncheats.me/forum/anti-cheat-research/406628-undetected-overlay.html
   https://unknowncheats.me/forum/anti-cheat-research/761506-overlay-method.html
8. V8 Heap Archaeology — SpecterOps, finding JS objects in Chrome's heap.
   https://specterops.io/blog/2026-02-11/v8-heap-archaeology-finding-exploitation-artifacts-in-chromes-memory/
9. Dynamically-allocated entity base / stride (native entity-listing context).
   https://unknowncheats.me/forum/general-programming-and-reversing/176087-entity-base-dynamically-allocated.html
   https://unknowncheats.me/forum/general-programming-and-reversing/118607-enemy-coordinates.html
   https://github.com/guided-hacking/GH-Entity-List-Finder
10. EXT_frag_depth (WebGL1 depth-write for wallhack); gl_FragDepth is core in WebGL2.
    https://registry.khronos.org/webgl/extensions/EXT_frag_depth/
11. Three.js Object3D API — `.position`/`getWorldPosition`/traverse (the data the cheat wants).
    https://threejs.org/docs/pages/Object3D.html
12. React Three.js 3D shooter (engine context).
    https://dev.to/varlab/react-threejs-creating-your-own-3d-shooter-part-1-3ee2
13. Chrome exploiting (full-chain context for CDP/process attack surface).
    https://hacktricks.wiki/en/binary-exploitation/chrome-exploiting.html
14. awesome-game-security (broad index).
    https://github.com/gmh5225/awesome-game-security
15. DMA/Direct2D ESP overlay tutorial (guidedhacking, overlay rendering context).
    https://guidedhacking.com/tags/esp/

# WebGL / Three.js Browser-Game Cheat — Architecture Survey
Source-backed synthesis (Dec 2026). Target reference: Point Blank Web (shootingpoint.xyz),
a Three.js/WebGL browser FPS with an IN-PAGE integrity guard (`pb.attest` + fetch/XHR wrap).

## 0. The decisive fact that picks the architecture
The whole field splits on ONE question: **is there anti-cheat running inside the page's JS?**

- NO in-page AC (most .io games: mope, zombs, agar, poxel-lite) → in-page userscript wins.
- YES in-page AC (PB Web: bundle attestation, prototype checks, fetch/XHR wrap) →
  in-page JS is detectable. Everything must move OUTSIDE the JS realm.

PB has in-page AC → **any technique that runs JS in the page context is a ban** (already proven:
`pb.attest` froze → tamper report → banned).

## 1. The five architecture families

### A. In-page userscript hook (document-start)  — DETECTABLE on PB
The most common. Tampermonkey/Violentmonkey at `@run-at document-start`, before game code.
Hooks: `window.WebSocket` (packet intercept), `WebGLRenderingContext.prototype.*` (render),
`requestAnimationFrame` (game loop), `window` globals (scene access).

Concrete techniques (from PoxelUserScript — poxel.io, "Unity/WebGL browser shooter"):
- **Wall ESP** = patch player shaders so they render through walls (depth threshold).
- **Damage / headshot / weapon spoof** = locate msgpack field key in OUTGOING WS hit
  packet, splice a new int "sized to the smallest fitting msgpack int type". Values
  confirmed from live capture, not guessed.
- **FPS boost** = disable antialiasing + request high-performance GPU at context creation.
- **Aim assist** = read a small box of pixels around the crosshair, nudge mouse toward the
  ESP highlight color. (NOTE: this one is CV-based → works externally too — see C.)

WebGL wallhack primitive (greasyfork "Wallhack"):
```js
const gl = WebGLRenderingContext.prototype;
const origShaderSource = gl.shaderSource;
gl.shaderSource = function(shader, src) {
  if (src.includes('gl_Position')) src = forceDepth(src);   // rewrite before compile
  return origShaderSource.call(this, shader, src);
};
// forceDepth: append `gl_FragDepthEXT = 1.0;` (needs EXT_frag_depth) or drop the
// depth write so player fragments always pass the depth test → see through walls.
```
Why it works: shader source is mutable text until `compileShader`. Rewriting it flips
depth-test behavior without touching geometry.

Verdict: powerful, simplest, but runs in page JS → caught by PB's `pb.attest`. Not viable here.

### B. External CDP read-only (what PbEsp.exe is)  — UNDETECTED in-page
Attach to Chromium remote-debugging (`--remote-debugging-port`), use the **Network domain
only**. No `Runtime.evaluate` that mutates the page. Subscribe to
`Network.webSocketFrameReceived/Sent`; binary WS frames arrive as `base64PayloadData`.
Parse positions straight from the wire.

- Reads game state from the browser's own network layer. Nothing executes in the page.
- Limitation: gives world coords, not screen coords — no camera view-projection matrix
  (that lives in the JS scene). So → **minimap / radar ESP**, not box-over-head, unless
  you recover the matrix another way.
- Gotcha: a WebSocket is announced only if it opens AFTER `Network.enable`. Cheat must be
  running before join, OR the socket reopened (leave+rejoin).

Reference for the CDP-control pattern: **mope-io** (aasb13) — Python controller drives the
browser via **SeleniumBase UC (undetected) mode**, injects a userscript to intercept all WS
packets, per-packet parsers named `{ID}_{C/S}{PacketName}.js`, 64 packets reverse-engineered.
(Their in-page injector would be caught on PB, but the UC + external-controller shell is the
right skeleton.)

### C. Computer-vision / pixel overlay  — UNDETECTED, fully external
Treat the game as pixels. Capture the canvas framebuffer externally
(`PrintWindow`, `Windows.Graphics.Capture`, or DXGI desktop duplication), run CV to find
enemy colors/edges, draw ESP boxes in a separate transparent top-most window, and (for aim)
move the mouse toward the detected target. This is the externalized form of Poxel's
pixel-reading aim assist.

- No page JS, no memory, no protocol → invisible to in-page integrity checks.
- Costs: occlusion/wall logic is hard (you only see what's visible unless wallhack exists),
  latency from capture→render, and CV tuning (color keys, templates).
- Pair with B: use B for true 3D positions, project them onto the C overlay for box ESP
  without needing the camera matrix in-page — but projection still needs the matrix, so
  C alone is radar/hover-aim territory, CV-locked.

### D. WS MITM proxy (external protocol rewrite)  — UNDETECTED in-page, needs cert
Force the browser through a local proxy (mitmproxy/custom) that terminates TLS, decodes the
game protocol (combatProtocol 9009/9010 for PB), splices/replays packets (damage mult,
position spoof), re-signs. Everything outside the page.

- Matches PB's threat model exactly: the packet-spoof that Poxel did in-page (A), done in D
  at the proxy → same effect, no `pb.attest` exposure.
- Cost: must own a CA cert Brave trusts (WSS). TLS 1.3 + possible pinning. The PB bundles
  showed a `leakfix` URL flag (`?leakfix=0`) that disables server-side field stripping —
  useful for packet-spoof experiments.

### E. Browser-native overlay (B.O.R.E concept)  — evasion of OVERLAY flags
For games/apps that detect/ban overlay windows: draw the cheat visuals **inside a transparent
fullscreen canvas that behaves like a webpage**, using the browser's own rendering, rather than
a native Win32 layered window. Evades `GetWindowThreadProcessId`-style overlay detection.

- In PB's case the "overlay" is already a browser, so E is mostly about not spawning an obvious
  native top-most HWND. A separate CDP-attached tab (chrome:// / devtools protocol drawing to
  its own canvas) mimics legit window patterns.

## 2. Detectability ranking vs PB's in-page guard

| Family | Runs in page JS? | Seen by pb.attest? | Viable on PB |
|--------|------------------|--------------------|--------------|
| A in-page userscript | YES | YES | ❌ banned |
| B external CDP read | NO | NO | ✅ (minimap ESP) |
| C CV/pixel external | NO | NO | ✅ (hover-aim / color ESP) |
| D WS MITM proxy | NO | NO | ✅ (packet spoof) |
| E browser-native draw | NO (separate) | NO | ✅ (overlay evasion) |

## 3. Recommended architecture for PB Web (composable)
1. **State plane — Family B**: CDP Network → decode WS frames → enemy world vec3s. (PbEsp core, running.)
2. **Projection — derive camera**: read the view-proj matrix WITHOUT page JS. Options:
   a. native read of Brave/V8 heap for the Three.js `camera.matrixWorldInverse`/`projectionMatrix`
      (tagged-pointer aware scanner; V8 GC relocates objects → need a stable anchor / handle walk).
   b. reconstruct from CV: match a few known map landmarks' screen px ↔ world coords → fit P
      (homography/projection solve) per frame. Undetected, approximate.
3. **Render — Family E or native overlay**: draw ESP. Minimap needs no matrix (full B).
   Screen box ESP needs step 2.
4. **Packet spoof — Family D** (optional): proxy the WSS, rewrite damage/aim fields, use `?leakfix=0`.

## 4. Key real-world sources
- aasb13/mope-io — WS packet reverse-engineering + SeleniumBase UC controller (archived 2026-11-28).
- drew-codes-things/PoxelUserScript — browser WebGL FPS cheat: shader wall ESP, msgpack WS splice, pixel aim.
- greasyfork "Wallhack" — `WebGL.shaderSource` Proxy depth-patch technique.
- unknowncheats B.O.R.E — overlay via browser's own rendering to evade overlay detection.
- unknowncheats overlay-detection threads — `GetWindowThreadProcessId`/`NtUserQueryWindow` hooks,
  size/flag consistency as detection signals.
- specterops V8 Heap Archaeology — locating JS objects in Chrome heap (relevant to 2a).
- EXT_frag_depth / gl_FragDepth — WebGL depth-write control for wallhack.

## 5. Honest gaps (not solved here)
- Screen-projected box ESP without touching page JS is the hard part — needs the camera matrix,
  which lives only in the V8 heap. Native V8-heap scanning of the browser process is non-trivial
  (object tagging, GC compaction). Not yet implemented.
- TLS interception (D) needs a trusted CA in Brave and assumes no cert pinning on the WSS.
- Combat frame float32 offsets are still heuristic, not locked against live match ACK.

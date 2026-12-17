# PBStealthMobile â€” porting / handoff guide

Android app + iOS userscript for **shootingpoint.xyz** (browser Three.js + Rapier WebGL game).
Two Android engine variants exist; everything below is what another engineer/AI needs to port the
same architecture to a **different** browser game, or to keep working on this one. Facts marked âœ…
were verified live; âš ï¸ were not.

Repo root for this module: `PBStealthMobile/` (inside the PB-old-checkpoint1 repo).

Hard rule for any port: **never modify the target game's files/bundles.** Only our own host
(Kotlin / Android APIs) and our own injected script (`page.js` + bridge) may change. At runtime we
only read page state and write the game's own input accumulator (`input.lookDX/lookDY`).

## Current release

**v4.1** (versionCode = 22) - dist/YORUR5R5 PB-Mobile v4.1.apk. Changes since v4.0:

- Anti-crack asset encryption: obfuscate.mjs now emits AES-256-CBC encrypted assets/webview.bin (plaintext webview.js and old pb_ext/reader.js removed from APK). MainActivity hash-pins the encrypted asset and decrypts at runtime before injection; failure blocks.
- Guard status badge top-left from lobby and panel toggle (v4.0).


---

## 0. Engine choice â€” read this first

Two working variants, both with the same `page.js` logic / `EspOverlay` / panel:

| | GeckoView variant | WebView variant |
|---|---|---|
| git branch / build | `checkpoint-1` â†’ v2.4 (`versionCode 4`) | `webview-ab` â†’ v2.5-webview (`versionCode 5`) |
| engine | bundled GeckoView 140 (`geckoview-omni`) | Android System WebView (Chromium, system app) |
| injection | WebExtension (`pb_ext`) `content.js` + `runtime.connectNative` port â†’ `<script src=page.js>` MAIN world | `WebViewCompat.addDocumentStartJavaScript` (document start, MAIN world) with combined `webview.js` |
| bridge | WebExtension Port `pb_bridge` (`Bridge.kt`) | `WebViewCompat.addWebMessageListener("PB_BRIDGE", origin)` + `JavaScriptReplyProxy` |
| APK size (debug) | ~350 MB (all ABIs, engine inside) | ~8.8 MB (engine is the phone's WebView) |
| works on old Android / no Play Store | âœ… engine bundled, same everywhere | âŒ needs updated WebView (â‰¥ Chromium 101, recommended â‰¥ 119) |
| touch feel (tested) | improved after v2.4 perf work | âœ… **smoother than v2.4 on a modern phone** (user-tested; features work normally) |
| speed driver | Gecko WebRender/WebGL is slower than Chromium on Android | system Chromium: lower WebGL/touch latency |

**Recommendation:**
- Modern phones / users who can update Android System WebView from Play Store â†’ **WebView variant**
  (lighter APK, smoother touch/WebGL).
- Old phones, Chinese ROMs / no Play Store, or a fleet you cannot QA â†’ **GeckoView variant** (one
  engine for every device, no dependency on the system WebView version).
- Best of both: hybrid â€” bundle GeckoView *and* use WebView when `WebViewCompat.getCurrentWebViewPackage`
  is â‰¥ 101, else fall back to GeckoView (APK goes back to ~350 MB).

Why the system WebView is smoother: it is Chromium (Blink + V8 + Chromium compositor). GeckoView
on Android has higher WebGL/rAF/touch latency than Chromium (Mozilla bugs 1597937, 1662380). The
v2.4 GeckoView perf work (below) closed part of the gap, but Chromium still wins on modern phones.

---

## 1. Architecture (one line)

`page.js` runs in the game page's **MAIN world**, discovers the live game instances with a
one-shot prototype hook, reads actors/bones and projects them with the camera, writes aim by
setting the game's **own look input**, and emits **one frame string**. A thin host (Kotlin overlay
on Android / a canvas + HTML panel in the iOS userscript) only *renders that string* and pushes
config back. Game files are never modified.

```
GeckoView variant (branch checkpoint-1):
  Android:  GeckoView â†’ WebExtension(pb_ext/content.js) â†’ <script> page.js (MAIN world)
            content.js â‡„ native-messaging Port("pb_bridge") â‡„ Kotlin Bridge.kt
            MainActivity: cfg down â†’ window.postMessage({__pb_cfg}); EspOverlay.kt draws frames

WebView variant (branch webview-ab):
  Android:  WebView (system Chromium)
            WebViewCompat.addWebMessageListener("PB_BRIDGE") â†’ window.PB_BRIDGE (MAIN world object)
            WebViewCompat.addDocumentStartJavaScript(assets/webview.js)
              webview.js = webview_bridge.js (PB_BRIDGE transport + perf CSS) + page.js
            page.js window.postMessage {__pb:1,type:"frame",data} â†’ bridge â†’ PB_BRIDGE.postMessage(JSON)
            Kotlin onPostMessage â†’ EspOverlay.update(); cfg back via replyProxy.postMessage(JSON)

iOS:
          one userscript file = js_src/page.js + js_src/ios_ui.js
          same postMessage channel; canvas ESP + HTML panel live in the page (no native)
```

Zero-trace rules (do not break these):
- No `fetch`/XHR rewrite, no `defineProperty` on game objects, no patching bundled files.
- The only thing left behind is the prototype hook, which **restores itself on first call**
  (`p.update = o; return o.apply(this, arguments)`).
- Reads page state + writes the game's own input accumulator (`input.lookDX/lookDY`). That
  is the whole footprint.

---

## 2. File map

| path | role |
|---|---|
| `js_src/page.js` | MAIN-world reader + aim + frame emitter. **The actual cheat logic.** Shared by all variants. |
| `js_src/content.js` | GeckoView isolated-world bridge: port up/down, injects `page.js` via `<script src>` from `browser.runtime.getURL`, injects perf CSS. |
| `js_src/webview_bridge.js` | WebView MAIN-world bridge: `window.PB_BRIDGE` â‡„ `window.postMessage` (frame/diag up, cfg down) + perf CSS (MutationObserver until documentElement exists). |
| `js_src/ios_ui.js` | iOS only: canvas ESP renderer + `âš™` panel + localStorage cfg (same CFG pushed via postMessage) |
| `scripts/obfuscate.mjs` | `js_src/{page,content}.js` â†’ `app/src/main/assets/pb_ext/`; ALSO concatenates `webview_bridge.js` + `page.js` â†’ `app/src/main/assets/webview.js` (all obfuscated). |
| `scripts/build-ios.mjs` | header + page.js + ios_ui.js â†’ `dist/pb-ios.user.js` |
| `scripts/ios-smoke.mjs` | headless test of the userscript (stubbed DOM + synthetic frame, asserts a box + decoded name) |
| `app/src/main/java/.../MainActivity.kt` | Activity: license gate, engine setup (GeckoView on `checkpoint-1`, WebView on `webview-ab`), panel UI, cfg push. |
| `.../EspOverlay.kt` | frame parser (background thread) + immutable snapshot draw (UI thread). Both variants. |
| `.../Bridge.kt` | **GeckoView branch only**: `WebExtension.MessageDelegate` + `PortDelegate` for `pb_bridge`. Deleted on `webview-ab`. |
| `.../License.kt` | `/api/v1/activate` key check (no remember-me: key screen every launch) |
| `app/src/main/assets/pb_ext/{manifest.json,content.js,page.js}` | GeckoView **generated** â€” edit `js_src/` then obfuscate |
| `app/src/main/assets/webview.js` | WebView **generated** â€” edit `js_src/webview_bridge.js` + `js_src/page.js` then obfuscate |
| `app/build.gradle.kts` | `checkpoint-1`: GeckoView 140 `-omni` + pins; `webview-ab`: `androidx.webkit:webkit:1.12.1`, no engine AAR. Release R8 + signingConfig from gitignored `keystore.properties`. |

Current APK builds (gitignored, in `dist/`):
- `YORUR5R5 PB-Mobile v2.4.apk` â€” GeckoView branch, 350 MB, versionCode 4.
- `YORUR5R5 PB-Mobile v2.5-webview.apk` â€” WebView branch, 8.8 MB, versionCode 5, label
  `YORUR5R5 Mobile v2.5 WV`. Tested on a modern phone: smoother touch, all features OK âœ….

---

## 3. Contracts (the parts you must keep in sync when porting)

### Frame string (`page.js` â†’ host)
```
0|<vp16 comma-separated, col-major mul(projection, matrixWorldInverse)>|<camx,camy,camz,cap,locked,0,0,0,0,0,>|<actors>
actor := id,hexName,px,py,pz,visMask,aff,hp, then 17 Ã— (ok,x,y,z) world bone positions
aff: 0 = ally, 1 = enemy, 2 = unknown   (visMask bit0=1 visible, 7 = not flagged hidden)
```
- Empty string = "leave match / clear overlay".
- `hexName` is UTF-8 hex (kept the name out of the hot path as raw unicode).
- The host projects with the same row-major layout as `EspOverlay.kt`'s projection code.
- Sent at **~30 Hz** (`sendDue` = 33 ms) while aim still runs every rAF.

### CFG (`host` â†’ `page.js`, via `window.postMessage({__pb_cfg:1, data:{...}})`)
```
espOn box skeleton name hp
aimOn aimFovPx aimSmooth aimStrength(1.0) aimMode("auto"|"bone") aimBone(0..16)
aimHold("always"|"fire"|"key") aimKey aimHeld aimVisibleOnly aimExclude[]
```
`page.js` only overwrites keys it knows, so extra keys in the payload are harmless.
WebView: cfg JSON includes `"type":"cfg"`; JS bridge strips nothing â€” `page.js` ignores unknown keys.

### Bridge per variant
- **GeckoView**: `content.js: browser.runtime.connectNative("pb_bridge")`; app registers
  `ensureBuiltIn("resource://android/assets/pb_ext/", ...)` and `setMessageDelegate(we, delegate, "pb_bridge")`
  + the same on the session (`session.webExtensionController.setMessageDelegate`). Messages:
  `{type:"frame",data}` up, `{type:"cfg",...}` down, `{type:"diag",msg}` up.
- **WebView**: `WebViewCompat.addWebMessageListener(wv, "PB_BRIDGE", setOf("https://shootingpoint.xyz"), listener)`
  before `loadUrl`; `addDocumentStartJavaScript(wv, script, sameOrigin)` before `loadUrl`. JS side:
  `window.PB_BRIDGE.postMessage(JSON.stringify({type,data}))` up; `PB_BRIDGE.onmessage = ev => ...`
  for cfg down; Kotlin keeps the `JavaScriptReplyProxy` and calls `replyProxy.postMessage(json)`.
  Check `WebViewFeature.isFeatureSupported(DOCUMENT_START_SCRIPT)` and `(WEB_MESSAGE_LISTENER)`
  first â€” otherwise show a clear "update Android System WebView" message, not a black screen.

### User-visible pieces that are NOT in the frame contract
- ESP box is built from **projected bone points** (min/max Â± 12% pad), never from actor `.pos`
  â€” `.pos` is a lagged network value and does not sit on the live skeleton.
- HP bar: left of the box, bottomâ†’top, green `#3cdc5a`; name centred above the box.
- FOV ring centred on screen with radius `aimFovPx` when `aimOn && showFov`.

---

## 4. Performance / touch-lag checklist (learned the hard way, v2.4)

Touch lag on Android was mostly our own hot path, then the engine:
1. **Frame rate**: send ESP frames at ~30 Hz (`sendDue = now - lastSend >= 33`) while keeping aim
   math every rAF. Halves bridge + overlay + GC cost.
2. **Raycast only when aiming**: `isTargetVisible()` must NOT run for every actor every frame when
   aim is off. Gate on `aimOn` + enemy + a candidate bone inside the FOV circle first; cache LOS
   150 ms (`_visCache`). `actor.occluded` short-circuits before raycasts.
3. **Overlay**: parse the frame string on a **background thread** (`parseExec` single-thread
   executor + generation counter to drop stale frames), publish an immutable `Snap` (flat arrays),
   `onDraw` only draws with reused Paint/scratch arrays. Cache `SharedPreferences` via
   `OnSharedPreferenceChangeListener` â€” never read prefs or allocate lists/split in `onDraw`.
4. **GeckoView engine settings** (GeckoView variant): `glMsaaLevel(0)` (WebGL MSAA default is 4
   samples â€” big fillrate save), `inputAutoZoomEnabled(false)`, `doubleTapZoomingEnabled(false)`;
   runtime config file (`configFilePath(filesDir/gecko-perf.yaml)`) with
   `gfx.webrender.software: false`, `gfx.canvas.accelerated: true`. Never force software WebRender
   on real phones; it wrecks WebGL latency.
5. **CSS injection from our script** (both variants): `canvas{touch-action:none!important}`,
   `html,body{overscroll-behavior:none;touch-action:none}`, no user-select/touch-callout/tap-highlight
   â†’ APZ/Chromium doesn't treat touches as pan/zoom candidates. Runtime DOM only, no game files.
6. **Game perf prefs via localStorage** (before game boot): `pb.settings.mobile.v1` â€”
   `resolutionScale: "50"`, `quality: "baixo"`, `fpsCap: 60`, `mapShadows/showBlood/bulletMarks/
   impactSmoke/killCam: false`, sentinel `pb.res_tuned_v3`. Re-verify key names on every game update.
7. **WebView variant**: hardware acceleration is default; system Chromium already has lower input
   latency. No MSAA pref from Gecko applies here (game's own `antialias` setting controls it).
8. If still not enough after this: compare in Chrome on the same phone (baseline) and check
   `WEBGL_debug_renderer_info` â€” software renderer = device/driver problem, not app code.

---

## 5. Porting to a DIFFERENT game â€” checklist

Search the *served* bundles (not the repo) for each; names will differ.

1. **Instance discovery.** This game exposes `window[Symbol.for("pb.attest")]` â†’ Map of
   module path â†’ module exports. We hook prototypes of exported classes: a class whose
   prototype has `addActor` + `update` = the actor manager (`zmInst`), a class whose prototype
   has `updateCamera` = the camera/input owner (`jbInst`). Hook = replace method once, capture
   `this`, restore on first call. Then poll every 250 ms until both are captured.
   - If the target game has no such map: look for `window.__XXX`, a webpack chunk cache, a
     Three.js scene in globals, or an actor list on the renderer. Do **not** enumerate Map
     entries of unknown objects (bait/honeypot objects exist in this game's lobby).
2. **Actors.** `zmInst.actors` is a `Map` of `id â†’ {alive,hp,team,visual:{root,model},pos,networkVisible,...}`.
   Filter `kind === "player"` / `isLocal` / `self`. Team from `zmInst.stats` (local row has
   `local:true`) with a DOM fallback.
3. **Bones.** `getBones(root, model)` walks the support hierarchy for `isBone` nodes by name
   (`BONE_NAMES`, 17 entries â€” see `HANDOFF/BONES_17.md`). Missing bone â†’ skip.
4. **Camera.** `jbInst.camera` (Three.js `PerspectiveCamera`): `projectionMatrix`,
   `matrixWorldInverse`, `position`, `fov`. `vp = mul(projection, matrixWorldInverse)`.
   Crosshair = screen centre `(innerWidth/2, innerHeight/2)`.
5. **Look input.** Here it is `jbInst.input.lookDX/lookDY` (+ `.activity = true`). The game
   applies them once per frame in `frameInput()` (`player.look(lookDX,lookDY,lastZoomed)`) and
   zeroes them. `pumpTouchLook()` does **not** touch them (gyro pump only).
6. **Occlusion / wall-lock.** Prefer the game's own visibility flag (`occluded`, fail-closed),
   else raycast with the game's physics: find `world.castRay`, the `RAPIER` namespace (`Ray`,
   castRay arguments), a `notGlass` predicate, and the local player's collider. Cast at
   `OCC_HEIGHTS = [0.3, 0.8, 1.25, 1.65]` from eye to bone. Keep the "filtered â†’ predicate â†’
   plain" fallback ladder (`_rayMode`) â€” argument shapes differ between Rapier builds.
7. **Aim math** (see Â§6 for the why):
   - screen px error `dx,dy` from crosshair,
   - `rate = 1 - exp(-dt * aimSmooth * 12)` (clamped 1),
   - `gain = 1.0 * tan(fovNow/2) / tan(fovRef/2)`, `fovRef` = running **max** fov seen,
   - `lookDX += dx * rate * gain`, same for Y.
8. **Anticheat bundle pin.** GeckoView `content.js` compares
   `/bundle/(index|pb-guard|main|PbHud)-*.js` names to `APPROVED`. Here it is **warn-only**
   (sends diag, keeps running) because the game re-hashes every deploy and a fatal pin would
   break ESP constantly. Keep that policy unless the target game's guard is stable.
   The WebView variant (`webview_bridge.js`) does not currently include the bundle scan.
9. **Perf prefs.** `page.js` writes `pb.settings.mobile.v1` (resolutionScale 50, quality low,
   shadows/blood off) + a `pb.res_tuned_v3` sentinel before the game boots. Port the key name
   or drop it (it is a nicety, not correctness).
10. **Choosing the engine for the new game**: start on the **WebView** variant if target users
    are modern phones (fast to build, 9 MB, smoothest); keep the **GeckoView** variant for old
    Android / no-Play-Store users. Both load the same `page.js`; only the bridge wrapper + host
    differ. Injection must hit MAIN world before game scripts either way.

Everything game-specific is in `js_src/page.js`; the host (Kotlin / ios_ui.js) is generic.

---

## 6. Why the aim looks the way it does (do not "simplify" these)

The game converts look units to radians with a **fixed** constant:
`yaw -= lookDX * sens * 0.005` (`sens` default 0.5 â†’ 0.0025 rad/unit) and, while aiming,
multiplies by `2 ** ((aimSensitivity - 50) / 25)` (default 50 â†’ 1.0). Source:
`bundle/settings-*.js` + `bundle/pb-base-*.js` (`pb-base` also has `fov:70, fovMin:35, fovMax:80`).

- **Exponential rate, not linear:** `1 - exp(-dt*s*12)` = fraction of the remaining pixel
  error removed per frame (s=1â†’0.18, 5â†’0.63, 8â†’0.80, 12â†’0.91, 20â†’0.98). A linear
  `dx*k` would overshoot and oscillate at any k > 1.
- **Scope/fov normalisation `tan(fovNow/2)/tan(fovRef/2)`: without it, aiming through a scope
  punches past the target (and out of the px FOV circle).** Scoping tweens `camera.fov` down
  to the weapon's `zoomFov`; a pixel is then a smaller angle but `look` per unit is unchanged,
  so the same px gain becomes 2â€“4Ã— too hot. `fovRef` is the max fov ever seen = hip-fire fov.
- **`aimStrength` fixed at 1.0.** The UI has a single "smooth" (speed) control on purpose.
- **Target choice is soft** â€” every frame re-picks the nearest allowed bone inside
  `aimFovPx`, no sticky target, so a head moving off the crosshair naturally hands over to
  the chest.
- **In-game `aimSensitivity` â‰  50** adds an unknown multiplier the page cannot read (settings
  are closure state) â†’ the user compensates with the speed slider. Known limit.

---

## 7. Hard-won pitfalls

### GeckoView / Android
- Use `geckoview-omni` only â€” per-ABI AARs share a capability and cannot coexist.
  Version `140.0.20250616215311` is the newest that compiles on compileSdk 35 / AGP 8.7.3
  (162 wants SDK 37). Pin `androidx.media3` â†’ 1.4.1, `core` â†’ 1.15.0, `appcompat` â†’ 1.7.0,
  `lifecycle` â†’ 2.8.7, `fragment` â†’ 1.8.5 in `resolutionStrategy`.
- Verify any GeckoView API with `javap` on the gradle-transform `classes.jar` **using a
  Windows-style path** (`C:/...`); a unix `/c/...` path makes javap print nothing and looks
  like the member doesn't exist.
- `GeckoResult.then{}` must return a GeckoResult; for fire-and-forget use
  `.accept(v -> ..., e -> ...)`. (`clearData(...)` then `loadUri` is chained exactly so.)
- **Fullscreen:** only `FLAG_FULLSCREEN`. `SYSTEM_UI_FLAG_LAYOUT_*` desyncs GeckoView's GL and
  turns the game canvas black/garbled on emulators. Software WebRender via reflection crashes
  the GPU process â€” do not re-add.
- **Never `recreate()` the Activity to apply a setting** (language, theme) â€” it reloads
  GeckoView â†’ white screen. Re-render the panel in place.
- Mobile UA/viewport must be set explicitly, otherwise the default is desktop UA and the game
  puts the room gate ("mobile touch only") up:
  `GeckoSessionSettings.Builder().userAgentMode(MOBILE).viewportMode(MOBILE)`.
- "Clean browser per launch": `rt.storageController.clearData(StorageController.ClearFlags.ALL)`
  and only load the game in `.accept(...)`. Wipes cookies/localStorage/cache â€” the game sees a
  fresh browser id each launch. (Does not hide WebGL/canvas hardware fingerprint.)
- `Spinner` adapter overrides must take a **non-null** `ViewGroup` parent (nullable â†’ "overrides
  nothing"); tint `getView` white (dark card) and `getDropDownView` black (light popup) or the
  dropdown is white-on-white.
- Mouse buttons: `onGenericMotionEvent` `ACTION_BUTTON_PRESS/RELEASE` + `buttonState`
  (RIGHT=2, MIDDLE=4, BACK/FWD=8/16â€¦). Android left mouse arrives as touch, so LMB is not
  bindable â€” the "fire" hold mode covers it.
- Build env: JDK 21 (`org.gradle.java.home` in gradle.properties). If gradle says
  "Could not connect to the Gradle daemon", kill the java daemons and delete
  `~/.gradle/daemon/8.11.1/registry.bin*`, then rebuild.
- `adb push` of a 200 MB+ APK over TCP (LDPlayer) stalls (~0.5 MB/s) â€” use the emulator's own
  drag-drop install or build an x86_64-only debug APK.
- Emulator: LDPlayer 9 is x86_64/API 28; AVD with host GPU is too slow for the WebGL game.
  Real-device validation is the only trustworthy one.

### WebView / Android
- `androidx.webkit:webkit:1.12.1` is in the gradle cache and compiles on compileSdk 35.
- **`DOCUMENT_START_SCRIPT` needs Chromium/WebView â‰¥ 101** (feature check is literal â€” WebView
  88â€“100 report it under a different API and fail). `WEB_MESSAGE_LISTENER` needs â‰¥ 82, but some
  OEM WebViews (Huawei < 119) report support and silently drop messages â€” check
  `WebViewCompat.getCurrentWebViewPackage(...).versionName` â‰¥ 119 if in doubt.
- Old Android 7â€“9 with an un-updated AOSP WebView (e.g. 88) or no Play Store will fail. The
  current code shows a toast and returns (black screen) â€” improve this if shipping to old
  devices (show current WebView version + Play Store link, or fallback engine).
- `addWebMessageListener` + `addDocumentStartJavaScript` must be called **before `loadUrl()`**;
  the injected JS object (`PB_BRIDGE`) exists before the document-start script runs.
- The injected script runs in MAIN world; keep it self-contained (no `browser.*` APIs â€” that is
  Gecko-only). `webview.js` = `webview_bridge.js` + `page.js`, both IIFEs, obfuscated together.
- WebView renderer process can be killed under low RAM â†’ page reloads/loses injection state.
- Same package id + debug key as the GeckoView build: versionCode must increase to install over
  it (`5 > 4`); downgrading back requires uninstall first.
- Clean browser per launch: `CookieManager.removeAllCookies` + `flush`, `WebStorage.deleteAllData`,
  `clearCache(true)`, `clearHistory()` before `loadUrl`.
- `WebView` default UA on phones is mobile (`â€¦ Android â€¦ Mobile Safari`), so the game's room
  gate passes without an override. Keep `useWideViewPort` + `loadWithOverviewMode` on.

### Shared overlay / bridge
- `EspOverlay` must not consume touches (plain non-clickable `View` on top works â€” touches pass
  through to the engine below). Do not make it clickable/focusable.
- `onSharedPreferenceChanged` fires on the main thread; reload cached fields there, not in `onDraw`.
- `onDetachedFromWindow` must unregister the prefs listener + shut down the parse executor,
  otherwise a recreated Activity leaks/crashes on a dead executor.

### iOS / userscript
- iOS browsers are WebKit-only (alternative engines are EU-only + entitlement + notarization);
  no APK-style sideload and **no proxy**: routing all customers through one IP risks a
  mass ban and adds latency. Userscript (or a WKWebView app) are the only real paths.
- The userscript **must run in the page's world** to see `window[Symbol.for("pb.attest")]`;
  `ios_ui.js` prints a red banner after 8 s on a match page if no frame arrives (isolated world).
- Userscript header: `@match *://shootingpoint.xyz/*`, `@run-at document-start`, `@grant none`.
  Settings use `localStorage` under the game origin (no GM APIs â†’ portable across managers).

### iOS / WKWebView app (`../PBStealthIOS`)
- Native Swift port of the Android app: `WKWebView` + `WKUserScript` at document start
  (bridge shim defining `window.PB_BRIDGE` over `webkit.messageHandlers.pb`, then the
  decrypted `webview.bin`), `EspOverlayView` (CoreGraphics port of `EspOverlay.kt`),
  `PanelView` (same pref keys), `Integrity`, `License`, `WebviewCrypto`.
- Down channel: `evaluateJavaScript("window.PB_BRIDGE.onmessage({data: <json>})")`;
  up channel: `WKScriptMessageHandler` `pb` with the same message types
  (`frame`, `diag`, `ready`/`getcfg`, `guard`, `guardok`).
- `Resources/webview.bin` is the same encrypted asset as Android; hash pinned in
  `Info.plist` (`PBWebviewSHA256`), kept in sync by `PBStealthIOS/scripts/sync-webview.mjs`.
- Build/distribution needs macOS + Xcode + XcodeGen; `scripts/build.sh` supports
  `development`, `ad-hoc`, `enterprise`, and `unsigned` (TrollStore / AltStore re-sign).
  See `PBStealthIOS/README.md`.
- iOS 26+ SDK build requirements: `SceneDelegate` + `UIApplicationSceneManifest` (else
  launch crash); Cloudflare Turnstile needs subframe navigations allowed in
  `decidePolicyFor` (only main-frame hosts are filtered) + a Safari-like
  `customUserAgent`.
- Built without a local Mac via Codemagic (`codemagic.yaml`, Mac mini M2, ~1m35s);
  GitLab mirror `yorur-group/pb-old-checkpoint1` branch `webview-ab` feeds Codemagic.
  GitHub Actions workflow is ready but the GitHub account is flagged (ticket #5164448).
- Current IPA: `PBStealthIOS/dist/PBStealthIOS-unsigned.ipa` (203,842 bytes, SHA256
  `EB8A0168...9D7B3`, commit `63e3814`) — installed on iPhone iOS 27.2.1 via Sideloadly
  (free Apple ID = 7-day cert); app opens and passes Cloudflare into the game.

### Obfuscation / release
- R8/ProGuard does **not** protect `assets/` â€” the real logic is `page.js`/`content.js`/`webview.js`,
  so they go through `scripts/obfuscate.mjs` (hex identifiers + base64 string array, split chunks;
  no control-flow-flattening/dead-code/self-defending/debug-protection).
- Edit `js_src/*`, then `node scripts/obfuscate.mjs` (or `node scripts/build-ios.mjs`) and rebuild.
- Release signing: keystore lives **outside** the repo; `keystore.properties` is gitignored and
  read by `app/build.gradle.kts` (`signingConfigs.release`).
- Never `git add -A` in this repo (keys_out.json, `.wrangler/`, channel ids are ignored files);
  stage explicit paths.
- Full APK anti-crack / anti-tamper / anti-CDP reference (current layers, explicit gaps,
  hardening stack for another app): [`../docs/APK_HARDENING.md`](../docs/APK_HARDENING.md).
- v2.8 hardening: R8 full mode, release non-debuggable, WebView CDP debugging off in
  release (`setWebContentsDebuggingEnabled(BuildConfig.DEBUG)`), `Integrity.kt` debugger +
  Frida + root + emulator checks (release only) with 15 s watchdog, `webview.js` SHA-256
  pin, explicit `isDebuggable = false`. Release APKs intentionally do not run on rooted
  devices or emulators.

---

## 8. Build / ship commands

```
# GeckoView variant (branch checkpoint-1)
git checkout checkpoint-1
cd PBStealthMobile
./gradlew assembleDebug                 # arm64-v8a + x86_64 debug; rename APK to dist/
./gradlew assembleRelease               # customer release (all ABIs, R8, signed, ~650 MB)

# WebView variant (branch webview-ab)
git checkout webview-ab
cd PBStealthMobile
node scripts/obfuscate.mjs              # regenerates pb_ext/* + assets/webview.js
./gradlew assembleDebug                 # ~9 MB APK (needs system WebView â‰¥ 101 at runtime)

# iOS userscript (any branch)
node scripts/build-ios.mjs              # -> dist/pb-ios.user.js
node scripts/ios-smoke.mjs              # headless assert (box + name)
```

APK outputs land in `app/build/outputs/apk/{debug,release}/`; copy/rename into `dist/` with the
version in the filename (APKs are gitignored). Bump `versionCode`/`versionName` in
`app/build.gradle.kts` and `app_name` in `res/values/strings.xml` every build.

---

## 9. Status

âœ… Verified live on a real Android device (GeckoView v2.4): ESP (boxes/skeleton/name/HP, team
filter, colors), Rapier wall-lock, aim modes (auto/bone/exclude), hold modes, FOV, smooth,
mobile-UA room gate, clear-data-per-launch, obfuscated + R8 + signed release APK works.

âœ… Verified by user on a real Android phone (WebView v2.5-webview): smoother touch than v2.4
GeckoView, all features work normally.

âš ï¸ Not verified: WebView variant on old Android / outdated WebView (expected to fail hard â€”
see Â§7); iOS userscript on a real iPhone (page-world injection was not tested); in-game
`aimSensitivity` â‰  50 compensation; some scopes' `zoomK` at very low `zoomFov`.

---

## 0. Engine choice â€” read this first

Two working variants, both with the same `page.js` logic / `EspOverlay` / panel:

| | GeckoView variant | WebView variant |
|---|---|---|
| git branch / build | `checkpoint-1` â†’ v2.4 (`versionCode 4`) | `webview-ab` â†’ v2.5-webview (`versionCode 5`) |
| engine | bundled GeckoView 140 (`geckoview-omni`) | Android System WebView (Chromium, system app) |
| injection | WebExtension (`pb_ext`) `content.js` + `runtime.connectNative` port â†’ `<script src=page.js>` MAIN world | `WebViewCompat.addDocumentStartJavaScript` (document start, MAIN world) with combined `webview.js` |
| bridge | WebExtension Port `pb_bridge` (`Bridge.kt`) | `WebViewCompat.addWebMessageListener("PB_BRIDGE", origin)` + `JavaScriptReplyProxy` |
| APK size (debug) | ~350 MB (all ABIs, engine inside) | ~8.8 MB (engine is the phone's WebView) |
| works on old Android / no Play Store | âœ… engine bundled, same everywhere | âŒ needs updated WebView (â‰¥ Chromium 101, recommended â‰¥ 119) |
| touch feel (tested) | improved after v2.4 perf work | âœ… **smoother than v2.4 on a modern phone** (user-tested; features work normally) |
| speed driver | Gecko WebRender/WebGL is slower than Chromium on Android | system Chromium: lower WebGL/touch latency |

**Recommendation:**
- Modern phones / users who can update Android System WebView from Play Store â†’ **WebView variant**
  (lighter APK, smoother touch/WebGL).
- Old phones, Chinese ROMs / no Play Store, or a fleet you cannot QA â†’ **GeckoView variant** (one
  engine for every device, no dependency on the system WebView version).
- Best of both: hybrid â€” bundle GeckoView *and* use WebView when `WebViewCompat.getCurrentWebViewPackage`
  is â‰¥ 101, else fall back to GeckoView (APK goes back to ~350 MB).

Why the system WebView is smoother: it is Chromium (Blink + V8 + Chromium compositor). GeckoView
on Android has higher WebGL/rAF/touch latency than Chromium (Mozilla bugs 1597937, 1662380). The
v2.4 GeckoView perf work (below) closed part of the gap, but Chromium still wins on modern phones.

---

## 1. Architecture (one line)

`page.js` runs in the game page's **MAIN world**, discovers the live game instances with a
one-shot prototype hook, reads actors/bones and projects them with the camera, writes aim by
setting the game's **own look input**, and emits **one frame string**. A thin host (Kotlin overlay
on Android / a canvas + HTML panel in the iOS userscript) only *renders that string* and pushes
config back. Game files are never modified.

```
GeckoView variant (branch checkpoint-1):
  Android:  GeckoView â†’ WebExtension(pb_ext/content.js) â†’ <script> page.js (MAIN world)
            content.js â‡„ native-messaging Port("pb_bridge") â‡„ Kotlin Bridge.kt
            MainActivity: cfg down â†’ window.postMessage({__pb_cfg}); EspOverlay.kt draws frames

WebView variant (branch webview-ab):
  Android:  WebView (system Chromium)
            WebViewCompat.addWebMessageListener("PB_BRIDGE") â†’ window.PB_BRIDGE (MAIN world object)
            WebViewCompat.addDocumentStartJavaScript(assets/webview.js)
              webview.js = webview_bridge.js (PB_BRIDGE transport + perf CSS) + page.js
            page.js window.postMessage {__pb:1,type:"frame",data} â†’ bridge â†’ PB_BRIDGE.postMessage(JSON)
            Kotlin onPostMessage â†’ EspOverlay.update(); cfg back via replyProxy.postMessage(JSON)

iOS:
          one userscript file = js_src/page.js + js_src/ios_ui.js
          same postMessage channel; canvas ESP + HTML panel live in the page (no native)
```

Zero-trace rules (do not break these):
- No `fetch`/XHR rewrite, no `defineProperty` on game objects, no patching bundled files.
- The only thing left behind is the prototype hook, which **restores itself on first call**
  (`p.update = o; return o.apply(this, arguments)`).
- Reads page state + writes the game's own input accumulator (`input.lookDX/lookDY`). That
  is the whole footprint.

---

## 2. File map

| path | role |
|---|---|
| `js_src/page.js` | MAIN-world reader + aim + frame emitter. **The actual cheat logic.** Shared by all variants. |
| `js_src/content.js` | GeckoView isolated-world bridge: port up/down, injects `page.js` via `<script src>` from `browser.runtime.getURL`, injects perf CSS. |
| `js_src/webview_bridge.js` | WebView MAIN-world bridge: `window.PB_BRIDGE` â‡„ `window.postMessage` (frame/diag up, cfg down) + perf CSS (MutationObserver until documentElement exists). |
| `js_src/ios_ui.js` | iOS only: canvas ESP renderer + `âš™` panel + localStorage cfg (same CFG pushed via postMessage) |
| `scripts/obfuscate.mjs` | `js_src/{page,content}.js` â†’ `app/src/main/assets/pb_ext/`; ALSO concatenates `webview_bridge.js` + `page.js` â†’ `app/src/main/assets/webview.js` (all obfuscated). |
| `scripts/build-ios.mjs` | header + page.js + ios_ui.js â†’ `dist/pb-ios.user.js` |
| `scripts/ios-smoke.mjs` | headless test of the userscript (stubbed DOM + synthetic frame, asserts a box + decoded name) |
| `app/src/main/java/.../MainActivity.kt` | Activity: license gate, engine setup (GeckoView on `checkpoint-1`, WebView on `webview-ab`), panel UI, cfg push. |
| `.../EspOverlay.kt` | frame parser (background thread) + immutable snapshot draw (UI thread). Both variants. |
| `.../Bridge.kt` | **GeckoView branch only**: `WebExtension.MessageDelegate` + `PortDelegate` for `pb_bridge`. Deleted on `webview-ab`. |
| `.../License.kt` | `/api/v1/activate` key check (no remember-me: key screen every launch) |
| `app/src/main/assets/pb_ext/{manifest.json,content.js,page.js}` | GeckoView **generated** â€” edit `js_src/` then obfuscate |
| `app/src/main/assets/webview.js` | WebView **generated** â€” edit `js_src/webview_bridge.js` + `js_src/page.js` then obfuscate |
| `app/build.gradle.kts` | `checkpoint-1`: GeckoView 140 `-omni` + pins; `webview-ab`: `androidx.webkit:webkit:1.12.1`, no engine AAR. Release R8 + signingConfig from gitignored `keystore.properties`. |

Current APK builds (gitignored, in `dist/`):
- `YORUR5R5 PB-Mobile v2.4.apk` â€” GeckoView branch, 350 MB, versionCode 4.
- `YORUR5R5 PB-Mobile v2.5-webview.apk` â€” WebView branch, 8.8 MB, versionCode 5, label
  `YORUR5R5 Mobile v2.5 WV`. Tested on a modern phone: smoother touch, all features OK âœ….

---

## 3. Contracts (the parts you must keep in sync when porting)

### Frame string (`page.js` â†’ host)
```
0|<vp16 comma-separated, col-major mul(projection, matrixWorldInverse)>|<camx,camy,camz,cap,locked,0,0,0,0,0,>|<actors>
actor := id,hexName,px,py,pz,visMask,aff,hp, then 17 Ã— (ok,x,y,z) world bone positions
aff: 0 = ally, 1 = enemy, 2 = unknown   (visMask bit0=1 visible, 7 = not flagged hidden)
```
- Empty string = "leave match / clear overlay".
- `hexName` is UTF-8 hex (kept the name out of the hot path as raw unicode).
- The host projects with the same row-major layout as `EspOverlay.kt`'s projection code.
- Sent at **~30 Hz** (`sendDue` = 33 ms) while aim still runs every rAF.

### CFG (`host` â†’ `page.js`, via `window.postMessage({__pb_cfg:1, data:{...}})`)
```
espOn box skeleton name hp
aimOn aimFovPx aimSmooth aimStrength(1.0) aimMode("auto"|"bone") aimBone(0..16)
aimHold("always"|"fire"|"key") aimKey aimHeld aimVisibleOnly aimExclude[]
```
`page.js` only overwrites keys it knows, so extra keys in the payload are harmless.
WebView: cfg JSON includes `"type":"cfg"`; JS bridge strips nothing â€” `page.js` ignores unknown keys.

### Bridge per variant
- **GeckoView**: `content.js: browser.runtime.connectNative("pb_bridge")`; app registers
  `ensureBuiltIn("resource://android/assets/pb_ext/", ...)` and `setMessageDelegate(we, delegate, "pb_bridge")`
  + the same on the session (`session.webExtensionController.setMessageDelegate`). Messages:
  `{type:"frame",data}` up, `{type:"cfg",...}` down, `{type:"diag",msg}` up.
- **WebView**: `WebViewCompat.addWebMessageListener(wv, "PB_BRIDGE", setOf("https://shootingpoint.xyz"), listener)`
  before `loadUrl`; `addDocumentStartJavaScript(wv, script, sameOrigin)` before `loadUrl`. JS side:
  `window.PB_BRIDGE.postMessage(JSON.stringify({type,data}))` up; `PB_BRIDGE.onmessage = ev => ...`
  for cfg down; Kotlin keeps the `JavaScriptReplyProxy` and calls `replyProxy.postMessage(json)`.
  Check `WebViewFeature.isFeatureSupported(DOCUMENT_START_SCRIPT)` and `(WEB_MESSAGE_LISTENER)`
  first â€” otherwise show a clear "update Android System WebView" message, not a black screen.

### User-visible pieces that are NOT in the frame contract
- ESP box is built from **projected bone points** (min/max Â± 12% pad), never from actor `.pos`
  â€” `.pos` is a lagged network value and does not sit on the live skeleton.
- HP bar: left of the box, bottomâ†’top, green `#3cdc5a`; name centred above the box.
- FOV ring centred on screen with radius `aimFovPx` when `aimOn && showFov`.

---

## 4. Performance / touch-lag checklist (learned the hard way, v2.4)

Touch lag on Android was mostly our own hot path, then the engine:
1. **Frame rate**: send ESP frames at ~30 Hz (`sendDue = now - lastSend >= 33`) while keeping aim
   math every rAF. Halves bridge + overlay + GC cost.
2. **Raycast only when aiming**: `isTargetVisible()` must NOT run for every actor every frame when
   aim is off. Gate on `aimOn` + enemy + a candidate bone inside the FOV circle first; cache LOS
   150 ms (`_visCache`). `actor.occluded` short-circuits before raycasts.
3. **Overlay**: parse the frame string on a **background thread** (`parseExec` single-thread
   executor + generation counter to drop stale frames), publish an immutable `Snap` (flat arrays),
   `onDraw` only draws with reused Paint/scratch arrays. Cache `SharedPreferences` via
   `OnSharedPreferenceChangeListener` â€” never read prefs or allocate lists/split in `onDraw`.
4. **GeckoView engine settings** (GeckoView variant): `glMsaaLevel(0)` (WebGL MSAA default is 4
   samples â€” big fillrate save), `inputAutoZoomEnabled(false)`, `doubleTapZoomingEnabled(false)`;
   runtime config file (`configFilePath(filesDir/gecko-perf.yaml)`) with
   `gfx.webrender.software: false`, `gfx.canvas.accelerated: true`. Never force software WebRender
   on real phones; it wrecks WebGL latency.
5. **CSS injection from our script** (both variants): `canvas{touch-action:none!important}`,
   `html,body{overscroll-behavior:none;touch-action:none}`, no user-select/touch-callout/tap-highlight
   â†’ APZ/Chromium doesn't treat touches as pan/zoom candidates. Runtime DOM only, no game files.
6. **Game perf prefs via localStorage** (before game boot): `pb.settings.mobile.v1` â€”
   `resolutionScale: "50"`, `quality: "baixo"`, `fpsCap: 60`, `mapShadows/showBlood/bulletMarks/
   impactSmoke/killCam: false`, sentinel `pb.res_tuned_v3`. Re-verify key names on every game update.
7. **WebView variant**: hardware acceleration is default; system Chromium already has lower input
   latency. No MSAA pref from Gecko applies here (game's own `antialias` setting controls it).
8. If still not enough after this: compare in Chrome on the same phone (baseline) and check
   `WEBGL_debug_renderer_info` â€” software renderer = device/driver problem, not app code.

---

## 5. Porting to a DIFFERENT game â€” checklist

Search the *served* bundles (not the repo) for each; names will differ.

1. **Instance discovery.** This game exposes `window[Symbol.for("pb.attest")]` â†’ Map of
   module path â†’ module exports. We hook prototypes of exported classes: a class whose
   prototype has `addActor` + `update` = the actor manager (`zmInst`), a class whose prototype
   has `updateCamera` = the camera/input owner (`jbInst`). Hook = replace method once, capture
   `this`, restore on first call. Then poll every 250 ms until both are captured.
   - If the target game has no such map: look for `window.__XXX`, a webpack chunk cache, a
     Three.js scene in globals, or an actor list on the renderer. Do **not** enumerate Map
     entries of unknown objects (bait/honeypot objects exist in this game's lobby).
2. **Actors.** `zmInst.actors` is a `Map` of `id â†’ {alive,hp,team,visual:{root,model},pos,networkVisible,...}`.
   Filter `kind === "player"` / `isLocal` / `self`. Team from `zmInst.stats` (local row has
   `local:true`) with a DOM fallback.
3. **Bones.** `getBones(root, model)` walks the support hierarchy for `isBone` nodes by name
   (`BONE_NAMES`, 17 entries â€” see `HANDOFF/BONES_17.md`). Missing bone â†’ skip.
4. **Camera.** `jbInst.camera` (Three.js `PerspectiveCamera`): `projectionMatrix`,
   `matrixWorldInverse`, `position`, `fov`. `vp = mul(projection, matrixWorldInverse)`.
   Crosshair = screen centre `(innerWidth/2, innerHeight/2)`.
5. **Look input.** Here it is `jbInst.input.lookDX/lookDY` (+ `.activity = true`). The game
   applies them once per frame in `frameInput()` (`player.look(lookDX,lookDY,lastZoomed)`) and
   zeroes them. `pumpTouchLook()` does **not** touch them (gyro pump only).
6. **Occlusion / wall-lock.** Prefer the game's own visibility flag (`occluded`, fail-closed),
   else raycast with the game's physics: find `world.castRay`, the `RAPIER` namespace (`Ray`,
   castRay arguments), a `notGlass` predicate, and the local player's collider. Cast at
   `OCC_HEIGHTS = [0.3, 0.8, 1.25, 1.65]` from eye to bone. Keep the "filtered â†’ predicate â†’
   plain" fallback ladder (`_rayMode`) â€” argument shapes differ between Rapier builds.
7. **Aim math** (see Â§6 for the why):
   - screen px error `dx,dy` from crosshair,
   - `rate = 1 - exp(-dt * aimSmooth * 12)` (clamped 1),
   - `gain = 1.0 * tan(fovNow/2) / tan(fovRef/2)`, `fovRef` = running **max** fov seen,
   - `lookDX += dx * rate * gain`, same for Y.
8. **Anticheat bundle pin.** GeckoView `content.js` compares
   `/bundle/(index|pb-guard|main|PbHud)-*.js` names to `APPROVED`. Here it is **warn-only**
   (sends diag, keeps running) because the game re-hashes every deploy and a fatal pin would
   break ESP constantly. Keep that policy unless the target game's guard is stable.
   The WebView variant (`webview_bridge.js`) does not currently include the bundle scan.
9. **Perf prefs.** `page.js` writes `pb.settings.mobile.v1` (resolutionScale 50, quality low,
   shadows/blood off) + a `pb.res_tuned_v3` sentinel before the game boots. Port the key name
   or drop it (it is a nicety, not correctness).
10. **Choosing the engine for the new game**: start on the **WebView** variant if target users
    are modern phones (fast to build, 9 MB, smoothest); keep the **GeckoView** variant for old
    Android / no-Play-Store users. Both load the same `page.js`; only the bridge wrapper + host
    differ. Injection must hit MAIN world before game scripts either way.

Everything game-specific is in `js_src/page.js`; the host (Kotlin / ios_ui.js) is generic.

---

## 6. Why the aim looks the way it does (do not "simplify" these)

The game converts look units to radians with a **fixed** constant:
`yaw -= lookDX * sens * 0.005` (`sens` default 0.5 â†’ 0.0025 rad/unit) and, while aiming,
multiplies by `2 ** ((aimSensitivity - 50) / 25)` (default 50 â†’ 1.0). Source:
`bundle/settings-*.js` + `bundle/pb-base-*.js` (`pb-base` also has `fov:70, fovMin:35, fovMax:80`).

- **Exponential rate, not linear:** `1 - exp(-dt*s*12)` = fraction of the remaining pixel
  error removed per frame (s=1â†’0.18, 5â†’0.63, 8â†’0.80, 12â†’0.91, 20â†’0.98). A linear
  `dx*k` would overshoot and oscillate at any k > 1.
- **Scope/fov normalisation `tan(fovNow/2)/tan(fovRef/2)`: without it, aiming through a scope
  punches past the target (and out of the px FOV circle).** Scoping tweens `camera.fov` down
  to the weapon's `zoomFov`; a pixel is then a smaller angle but `look` per unit is unchanged,
  so the same px gain becomes 2â€“4Ã— too hot. `fovRef` is the max fov ever seen = hip-fire fov.
- **`aimStrength` fixed at 1.0.** The UI has a single "smooth" (speed) control on purpose.
- **Target choice is soft** â€” every frame re-picks the nearest allowed bone inside
  `aimFovPx`, no sticky target, so a head moving off the crosshair naturally hands over to
  the chest.
- **In-game `aimSensitivity` â‰  50** adds an unknown multiplier the page cannot read (settings
  are closure state) â†’ the user compensates with the speed slider. Known limit.

---

## 7. Hard-won pitfalls

### GeckoView / Android
- Use `geckoview-omni` only â€” per-ABI AARs share a capability and cannot coexist.
  Version `140.0.20250616215311` is the newest that compiles on compileSdk 35 / AGP 8.7.3
  (162 wants SDK 37). Pin `androidx.media3` â†’ 1.4.1, `core` â†’ 1.15.0, `appcompat` â†’ 1.7.0,
  `lifecycle` â†’ 2.8.7, `fragment` â†’ 1.8.5 in `resolutionStrategy`.
- Verify any GeckoView API with `javap` on the gradle-transform `classes.jar` **using a
  Windows-style path** (`C:/...`); a unix `/c/...` path makes javap print nothing and looks
  like the member doesn't exist.
- `GeckoResult.then{}` must return a GeckoResult; for fire-and-forget use
  `.accept(v -> ..., e -> ...)`. (`clearData(...)` then `loadUri` is chained exactly so.)
- **Fullscreen:** only `FLAG_FULLSCREEN`. `SYSTEM_UI_FLAG_LAYOUT_*` desyncs GeckoView's GL and
  turns the game canvas black/garbled on emulators. Software WebRender via reflection crashes
  the GPU process â€” do not re-add.
- **Never `recreate()` the Activity to apply a setting** (language, theme) â€” it reloads
  GeckoView â†’ white screen. Re-render the panel in place.
- Mobile UA/viewport must be set explicitly, otherwise the default is desktop UA and the game
  puts the room gate ("mobile touch only") up:
  `GeckoSessionSettings.Builder().userAgentMode(MOBILE).viewportMode(MOBILE)`.
- "Clean browser per launch": `rt.storageController.clearData(StorageController.ClearFlags.ALL)`
  and only load the game in `.accept(...)`. Wipes cookies/localStorage/cache â€” the game sees a
  fresh browser id each launch. (Does not hide WebGL/canvas hardware fingerprint.)
- `Spinner` adapter overrides must take a **non-null** `ViewGroup` parent (nullable â†’ "overrides
  nothing"); tint `getView` white (dark card) and `getDropDownView` black (light popup) or the
  dropdown is white-on-white.
- Mouse buttons: `onGenericMotionEvent` `ACTION_BUTTON_PRESS/RELEASE` + `buttonState`
  (RIGHT=2, MIDDLE=4, BACK/FWD=8/16â€¦). Android left mouse arrives as touch, so LMB is not
  bindable â€” the "fire" hold mode covers it.
- Build env: JDK 21 (`org.gradle.java.home` in gradle.properties). If gradle says
  "Could not connect to the Gradle daemon", kill the java daemons and delete
  `~/.gradle/daemon/8.11.1/registry.bin*`, then rebuild.
- `adb push` of a 200 MB+ APK over TCP (LDPlayer) stalls (~0.5 MB/s) â€” use the emulator's own
  drag-drop install or build an x86_64-only debug APK.
- Emulator: LDPlayer 9 is x86_64/API 28; AVD with host GPU is too slow for the WebGL game.
  Real-device validation is the only trustworthy one.

### WebView / Android
- `androidx.webkit:webkit:1.12.1` is in the gradle cache and compiles on compileSdk 35.
- **`DOCUMENT_START_SCRIPT` needs Chromium/WebView â‰¥ 101** (feature check is literal â€” WebView
  88â€“100 report it under a different API and fail). `WEB_MESSAGE_LISTENER` needs â‰¥ 82, but some
  OEM WebViews (Huawei < 119) report support and silently drop messages â€” check
  `WebViewCompat.getCurrentWebViewPackage(...).versionName` â‰¥ 119 if in doubt.
- Old Android 7â€“9 with an un-updated AOSP WebView (e.g. 88) or no Play Store will fail. The
  current code shows a toast and returns (black screen) â€” improve this if shipping to old
  devices (show current WebView version + Play Store link, or fallback engine).
- `addWebMessageListener` + `addDocumentStartJavaScript` must be called **before `loadUrl()`**;
  the injected JS object (`PB_BRIDGE`) exists before the document-start script runs.
- The injected script runs in MAIN world; keep it self-contained (no `browser.*` APIs â€” that is
  Gecko-only). `webview.js` = `webview_bridge.js` + `page.js`, both IIFEs, obfuscated together.
- WebView renderer process can be killed under low RAM â†’ page reloads/loses injection state.
- Same package id + debug key as the GeckoView build: versionCode must increase to install over
  it (`5 > 4`); downgrading back requires uninstall first.
- Clean browser per launch: `CookieManager.removeAllCookies` + `flush`, `WebStorage.deleteAllData`,
  `clearCache(true)`, `clearHistory()` before `loadUrl`.
- `WebView` default UA on phones is mobile (`â€¦ Android â€¦ Mobile Safari`), so the game's room
  gate passes without an override. Keep `useWideViewPort` + `loadWithOverviewMode` on.

### Shared overlay / bridge
- `EspOverlay` must not consume touches (plain non-clickable `View` on top works â€” touches pass
  through to the engine below). Do not make it clickable/focusable.
- `onSharedPreferenceChanged` fires on the main thread; reload cached fields there, not in `onDraw`.
- `onDetachedFromWindow` must unregister the prefs listener + shut down the parse executor,
  otherwise a recreated Activity leaks/crashes on a dead executor.

### iOS / userscript
- iOS browsers are WebKit-only (alternative engines are EU-only + entitlement + notarization);
  no APK-style sideload and **no proxy**: routing all customers through one IP risks a
  mass ban and adds latency. Userscript (or a WKWebView app) are the only real paths.
- The userscript **must run in the page's world** to see `window[Symbol.for("pb.attest")]`;
  `ios_ui.js` prints a red banner after 8 s on a match page if no frame arrives (isolated world).
- Userscript header: `@match *://shootingpoint.xyz/*`, `@run-at document-start`, `@grant none`.
  Settings use `localStorage` under the game origin (no GM APIs â†’ portable across managers).

### Obfuscation / release
- R8/ProGuard does **not** protect `assets/` â€” the real logic is `page.js`/`content.js`/`webview.js`,
  so they go through `scripts/obfuscate.mjs` (hex identifiers + base64 string array, split chunks;
  no control-flow-flattening/dead-code/self-defending/debug-protection).
- Edit `js_src/*`, then `node scripts/obfuscate.mjs` (or `node scripts/build-ios.mjs`) and rebuild.
- Release signing: keystore lives **outside** the repo; `keystore.properties` is gitignored and
  read by `app/build.gradle.kts` (`signingConfigs.release`).
- Never `git add -A` in this repo (keys_out.json, `.wrangler/`, channel ids are ignored files);
  stage explicit paths.
- Full APK anti-crack / anti-tamper / anti-CDP reference (current layers, explicit gaps,
  hardening stack for another app): [`../docs/APK_HARDENING.md`](../docs/APK_HARDENING.md).
- v2.8 hardening: R8 full mode, release non-debuggable, WebView CDP debugging off in
  release (`setWebContentsDebuggingEnabled(BuildConfig.DEBUG)`), `Integrity.kt` debugger +
  Frida + root + emulator checks (release only) with 15 s watchdog, `webview.js` SHA-256
  pin, explicit `isDebuggable = false`. Release APKs intentionally do not run on rooted
  devices or emulators.

---

## 8. Build / ship commands

```
# GeckoView variant (branch checkpoint-1)
git checkout checkpoint-1
cd PBStealthMobile
./gradlew assembleDebug                 # arm64-v8a + x86_64 debug; rename APK to dist/
./gradlew assembleRelease               # customer release (all ABIs, R8, signed, ~650 MB)

# WebView variant (branch webview-ab)
git checkout webview-ab
cd PBStealthMobile
node scripts/obfuscate.mjs              # regenerates pb_ext/* + assets/webview.js
./gradlew assembleDebug                 # ~9 MB APK (needs system WebView â‰¥ 101 at runtime)

# iOS userscript (any branch)
node scripts/build-ios.mjs              # -> dist/pb-ios.user.js
node scripts/ios-smoke.mjs              # headless assert (box + name)
```

APK outputs land in `app/build/outputs/apk/{debug,release}/`; copy/rename into `dist/` with the
version in the filename (APKs are gitignored). Bump `versionCode`/`versionName` in
`app/build.gradle.kts` and `app_name` in `res/values/strings.xml` every build.

---

## 9. Status

âœ… Verified live on a real Android device (GeckoView v2.4): ESP (boxes/skeleton/name/HP, team
filter, colors), Rapier wall-lock, aim modes (auto/bone/exclude), hold modes, FOV, smooth,
mobile-UA room gate, clear-data-per-launch, obfuscated + R8 + signed release APK works.

âœ… Verified by user on a real Android phone (WebView v2.5-webview): smoother touch than v2.4
GeckoView, all features work normally.

âš ï¸ Not verified: WebView variant on old Android / outdated WebView (expected to fail hard â€”
see Â§7); iOS userscript on a real iPhone (page-world injection was not tested); in-game
`aimSensitivity` â‰  50 compensation; some scopes' `zoomK` at very low `zoomFov`.

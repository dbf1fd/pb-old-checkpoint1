# APK wrapper anti-ban checklist — shootingpoint.xyz

Scope: Android WebView APK that loads `https://shootingpoint.xyz/` unmodified.
Derived from `ANTICHEAT-INTERNALS.md` (dump 2026-12-25). No server code: this removes known
client-side triggers; it cannot prove server-side ban thresholds.

## 1. Decisions that matter

| Approach | Verdict | Reason (client detector) |
|---|---|---|
| System WebView loads `https://shootingpoint.xyz/` directly, no JS injected | SAFE baseline | normal browser path: UA has no `PBMBApp/` => `un()` returns null; no reports |
| UA `PBMBApp/2.1.0` / `2.2.0` / `2.2.1` (exactly) + normal Chrome/Android UA | allowed, test | accepted versions list; forces local assets, enables early port listener, Discord storage change |
| Any other `PBMBApp/<x>` token | BLOCKED | login screen refuses before API; server also knows `unofficial app` error |
| Desktop UA spoof on Android | risky | flips `mob:false`, widevine probe, touch/device classification; Turnstile mismatch |
| Local HTML / iframe shell / `loadDataWithBaseURL` | do not | wrong origin, no storage/bid, frame/page-transfer breaks; `foreign-code`, attest faults |
| Proxy/MITM/intercept `shouldInterceptRequest`/modify JS or JSON | do not | 9094 data-guard digest verdict Foreign; foreign-code stack URLs; script replacement |
| Inject JS / `evaluateJavascript` helper / polyfill / auto-tap | do not | unknown-global >=3, foreign-code (timers/listeners/input), input-synthetic >=5, gl-hook if patching natives |
| Enable WebView remote debugging / attach DevTools on live account | do not | debugger/console probe -> `devtools` report + reload; automation globals possible |
| Frida/Xposed/LSPosed/native hooking | do not | gl-hook patched natives / devtools / server |
| Clear storage each launch or use fresh random identity per session | do not | breaks `pbweb_bid`/`pbweb.mt`/session; looks like multi-account churn to server |

## 2. Wrapper architecture rules

1. One Activity, one WebView, loads `https://shootingpoint.xyz/` as top-level document.
   Do not host the game inside your own iframe (the game itself creates a same-origin iframe
   `#pb-match-frame` for matches and expects `window.parent === window` on lobby).
2. Never override URL loading to rewrite content. Allow HTTPS navigation generally (Discord OAuth,
   Cloudflare Turnstile), keep external links in the same WebView so cookies/session survive.
   Do not block `shootingpoint.xyz`, `assets.shootingpoint.xyz`, `challenges.cloudflare.com`,
   `static.cloudflareinsights.com`.
3. No `shouldInterceptRequest` response substitution; no custom headers; no caching layer that
   can change bytes. Let Chromium fetch and cache normally.
4. No JavaScript bridge unless unavoidable. If needed, register it before the first page load
   via `addJavascriptInterface` (it then exists in slotCore's window baseline). One name, plain
   methods returning primitives; never store THREE objects/scene/canvas/events on it. Do not
   add 2+ new globals after page load (threshold: 3 new keys), and avoid names `__pb`, `__esp*`,
   `__silent*`, `__chams*`, `__norecoil*`, `__menu*` and DOM ids `__pb_esp`, `pbm`, `pbm-mini`.
5. Never call `evaluateJavascript` on the game page in release. It executes as an inline script
   from the page origin; any timer/listener/input/context call from it can be attributed as
   `foreign code: inline`, and defining globals counts toward unknown-global.
6. Do not dispatch synthetic input from JS (`dispatchEvent`, synthetic TouchEvent/MouseEvent/
   KeyboardEvent) — `isTrusted === false` feeds foreign-code `input` rows and
   `input-synthetic` once total >=5. Only real touch/native input.
7. No DOM overlays/canvases injected into the page. `extra-canvas` reports any non-game canvas
   >=25% viewport; `chams-material` / `gl-depth` watch WebGL state. Native Android overlays are
   outside DOM but pointless and increase risk; do not request `SYSTEM_ALERT_WINDOW`.
8. Do not pause/freeze WebView timers while a match is active. `GuardBeatTimer` sends every 10 s
   over the chat WebSocket; perfReport every 60 s. Backgrounding is allowed (visibilitychange
   produces a hidden beat, then resume protocol), but killing/pausing JS hides heartbeats.
   Handle `onPause` without `webView.pauseTimers()`; restore in `onResume`.
9. Persist WebView data. Do not clear cookies/localStorage/IndexedDB/CacheStorage/OPFS on exit or
   upgrade. Session uses `pb.session`, `pb.session.resume` (12 h), `pbweb_bid` cookie + `pbweb.mac`,
   token `pbweb.mt` replicated over 5 stores (localStorage, cookie, IndexedDB, CacheStorage, OPFS).
10. Never modify or delete `navigator.webdriver` (deleting the property triggers
    "webdriver removed"; replacing getter triggers "webdriver getter replaced"). Plain WebView
    already has `navigator.webdriver === false`.
11. Do not read or write `globalThis[Symbol.for("pb.attest")]`. Store trap reports >=20 reads or
    any write as attest probe. Never patch game functions or bundle scripts — attestation 9097
    compares function-source digests; data guard compares SHA-256 of every `bundle/*.js` and tables.
12. Do not monkey-patch `fetch`, `XMLHttpRequest`, `WebSocket`, `performance.now`, rAF,
    `Function.prototype.toString`, `EventTarget.dispatchEvent`, pointer-lock APIs (gl-hook scans
    them every 10 s) or hook WebGL draw/uniform methods.
13. Keep one consistent UA across app page and Cloudflare Turnstile iframe. Avoid per-request UA
    or CDP `setUserAgentOverride`. If overriding UA in WebView, set it once before
    `loadUrl` and keep Chrome/Android/Mobile components coherent; prefer leaving default UA.
14. Don't change device clock/timezone during a session or spoof performance/Date; ClockWatch
    compares page clock and Worker clock with 0.15 drift over two 10 s windows.
15. Don't request root/overlay/accessibility; no Frida/Xposed/debug builds signed for release.
    Release manifest: `android:debuggable="false"`.
16. Release build: `WebView.setWebContentsDebuggingEnabled(false)` (never true in shipped APK).
    QA with remote debugging must use throwaway account and must not be the build you ship.

## 3. WebView configuration (baseline)

```kotlin
val wv = WebView(this).apply {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.databaseEnabled = true
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.cacheMode = WebSettings.LOAD_DEFAULT
    settings.mediaPlaybackRequiresUserGesture = false
    settings.setSupportZoom(false)
    settings.builtInZoomControls = false
    settings.displayZoomControls = false
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.javaScriptCanOpenWindowsAutomatically = false
    // Keep default UA (contains Android + Mobile + Chrome/... + "; wv)"). No client JS checks "wv".
    // Only if you choose official mode: append " PBMBApp/2.2.1" (never another version).
    webViewClient = WebViewClient() // no URL rewriting, no shouldInterceptRequest override
    webChromeClient = object : WebChromeClient() {
        override fun onShowCustomView(view: View, cb: CustomViewCallback) { /* fullscreen video */ }
        override fun onHideCustomView() {}
    }
    setBackgroundColor(Color.BLACK)
}
CookieManager.getInstance().apply {
    setAcceptCookie(true)
    setAcceptThirdPartyCookies(wv, true) // Turnstile iframe
}
WebView.setWebContentsDebuggingEnabled(false)
```

Manifest:
```xml
<activity
    android:name=".MainActivity"
    android:screenOrientation="sensorLandscape"
    android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboard|keyboardHidden|uiMode"
    android:hardwareAccelerated="true"
    android:launchMode="singleTask"
    android:exported="true">
    ...
</activity>
```
Permissions: `INTERNET`, `ACCESS_NETWORK_STATE` only. No `SYSTEM_ALERT_WINDOW`, no
accessibility service, no `BIND_DEVICE_ADMIN`, no cleartext traffic.

Keep screen on during play (`FLAG_KEEP_SCREEN_ON`) and use immersive fullscreen. Avoid
`Activity.recreate()` on rotation/theme changes: a mid-match recreate kills JS and drops the
connection; the server resume window is <=120 s.

## 4. Official-app UA option (`PBMBApp/`)

If you append `PBMBApp/2.2.1`:
- Client `un()` accepts only `2.1.0`, `2.2.0`, `2.2.1`. Any other value blocks login.
- Effects in page: `zt=true` (Discord OAuth state in localStorage too), asset-source forced
  `local` (skip R2), `Sr()` hides "Download Android app", inline script #1 + physicalInput
  install the native pointer port listener (`window.__pbNativePort`).
- Without native port: page still runs; mouse pointer lock uses standard DOM path, which in
  Android WebView may fail with `NotAllowedError "The app did not capture the mouse"` after
  1500 ms. Touch-only remains fine. No ban report for missing port in dumped code.
- If implementing mouse capture: create MessageChannel in page, post port with
  `window.postMessage("pbmb-pointer","*",[port])` (source must be null to page listener), then
  speak the protocol: page->native `"lock"/"unlock"/"hi"`; native->page `"l1"`, `"l0"`,
  `"m <dx> <dy>"`, `"b <0..4> <0|1>"`, `"w <dir>"`. This moves device class to PC on mouse
  activity (see section 5); do not fake it just to enter PC rooms while playing on touch.
- Do not claim `PBMBApp/` if you cannot keep UA consistent: the same UA is sent for page fetch,
  Turnstile iframe and WebSocket HTTP upgrade. Server may validate the token independently.

## 5. Input & device-class behavior (9030)

- Device is auto-reported as `mobile` on a touch WebView (UA Android/Mobile, trusted touch).
- Trusted DOM mouse/keys (or native pointer port when present) flip local device to `pc` and
  send opcode 9030 = `[device, reason, mouse]` after USER_ENTER and on every change.
- Touch-only rooms (room flag 0x10000) reject PC/mouse devices with localized message and
  sessionStorage `pb.room.mobileRemoval.v1`; that is a room-policy kick, not a ban.
  Rule: if you offer mouse/keyboard in the APK (external mouse, DeX, emulator), let the page
  classify it normally and play PC rooms; don't alter 9030 packets.
- Android WebView touch events are trusted; do not synthesize them. Native `dispatchTouchEvent` /
  accessibility auto-clicker events may arrive untrusted; test on device. Automated botting
  triggers synthetic-input report at >=5 untrusted input events (the match probe feeds
  `untrusted`; the dump lacks the match widget but the counter exists).

## 6. Detector -> violation matrix

| Client signal | What trips it | APK rule |
|---|---|---|
| devtools (9007) | WebView debugging enabled + attached debugger pausing `debugger` >=300 ms (2x) or >=1000 ms (1x); console timing x8 on desktop pointer only | `setWebContentsDebuggingEnabled(false)`; no adb inspect on live accounts |
| gl-hook (9007) | any non-native replacement of WebSocket.send, WebGL methods, rAF, perf.now, dispatchEvent, addEventListener, MouseEvent/PointerEvent, requestPointerLock, Function.toString (unless marked pb-own-hook) | no JS hooks/polyfills; no Frida/Xposed |
| foreign-code (9007) | external/injected script in stack traces, inline `<script>` added to DOM, untrusted input events, first `getContext` from injected code | no JS injection/evaluateJavascript/script tags/synthetic events |
| unknown-global (9007) | >=3 new enumerable window keys after slotCore load; any new global exposing THREE scene/matrix refs; tool globals | minimal pre-load bridge only; no post-load window props; no scene refs |
| automation (9007) | webdriver true/removed/replaced; playwright/puppeteer/selenium globals/attrs; heap bait map probes; pb.attest reads >=20/write | no WebDriver/Appium/UIAutomator globals in page; never touch pb.attest map |
| input-synthetic (9007) | >=5 untrusted input events reported by match probe | real touch only; no JS/accessibility synthesized input |
| proto-tamper | replacing `updateMatrixWorld` on any player root | no JS patches |
| extra-canvas | non-game canvas >=25% viewport | no injected canvas/UI overlay DOM |
| chams-material | player material depthTest off / depthFunc ALWAYS / non-chara skinned material | don't touch rendering; no injected materials |
| gl-depth | WebGL depth func ALWAYS for 2 s | don't alter GL state |
| speed/hp/const/recoil/time tamper | modified gameplay constants/state/clock | wrapper only; don't modify game |
| data-guard 9094 | SHA-256 mismatch of bundle JS/table JSON after proxy/cache/edit | no interception, no offline copy, no MITM |
| attest 9097 | function-source digest mismatch / pb.attest tamper | never edit/patch bundle functions |
| fingerprint 9096 | `bb` flags / UA / device consistency checked server side | keep real WebView values; don't fake navigator or UA pieces |
| perf 9003 `ac` | sentinel summary sent with perf JSON every 60 s | don't block/strip WS; keep chat connection healthy |
| bug 9001 | automatic crash/battle reports carry error ring and context | fine for genuine crashes; don't spam (3/hour) |
| login UA gate | `PBMBApp/<not approved>` blocks login | never use unofficial token; no token = browser path |
| Turnstile | mismatch/broken third-party cookies/blocked challenges script | allow challenges.cloudflare.com, 3P cookies, JS; don't alter UA only for app page |
| guard-beat 9007 | 10 s beats missing if JS paused/throttled/WS dropped | keep foreground during match; don't pause timers; handle resume |

## 7. Storage / session hygiene

- Keep cookies: `pbweb_bid`, `pbweb_mt`; localStorage: `pbweb.mac`, `pbweb.mt`, `pb.session.resume`,
  `pbweb.language`, `pbweb.gw`, `pbweb.user`, `pb.admission.client`, `pb.assetBucket`, quality keys.
- sessionStorage is per WebView instance/tab: `pb.session`, `pb.admission.tab` (also stored in
  the admission header `X-PB-Admission` via clientKey), `pb.web.pageTransfer.v1`,
  `pb.reloadRejoin.v1`, `pbBanScreen`. Do not destroy WebView on rotation/fullscreen toggle.
- Token `pbweb.mt` consistency across 5 stores is part of 9096 (`tk`,`tst`). Blocking OPFS only
  loses one store; blocking all storage breaks fingerprint and session. Test storage APIs.
- Do not import/copy another device's WebView profile or restore cookies across devices.
- Reinstall = new browser id/token. Repeated programmatic reinstalls/registrations from one IP
  hit server errors `this browser is banned`, `sign-up is closed for this network`,
  `sign-up limit reached for this network` (account API), unrelated to client detectors but
  looks like ban.

## 8. QA gate (run before shipping any wrapper build)

1. Inspect WebView UA:
   - `un(navigator.userAgent)` regex: no `PBMBApp/` token => OK; if token present must be in
     {2.1.0, 2.2.0, 2.2.1}.
   - `navigator.webdriver === false` and descriptor exists on Navigator.prototype.
   - `window.chrome` state observed in test WebView, `window.chrome.webview` undefined (bitmask webview=0).
2. Load page with no injected JS: check no `[anti-cheat]`, `[data-guard]`, `[perf-report]`
   warnings in logcat (WebView console messages); those prefixes are emitted when a report fires.
3. Verify login Turnstile renders and passes. If it fails, fix 3P cookies / UA consistency before
   touching anything else.
4. Verify storage: cookie `pbweb_bid` present; after login check localStorage `pb.session`,
   `pbweb.mt`; IndexedDB `pbweb-mt` exists; reload keeps identity.
5. Verify no `evaluateJavascript` or JS bridge calls during normal play (grep release source).
6. Verify rotation/fullscreen/back/background-resume do not recreate WebView; match survives
   orientation change; heartbeat resumes.
7. Verify device class: touch-only shows mobile controls; external mouse (if supported) flips
   page to PC rooms via normal 9030; no manual opcode injection.
8. Use one low-risk test account; never test with devtools open on main account. Release build
   with `debuggable=false`.

## 9. Residual risk

- Server-side scoring thresholds for 9007 events, 9003 `ac`, 9096 `bb`, missing beats, Foreign
  verdicts, attest failures are unknown (no server code in dump).
- Missing match chunks contain the probe wiring for ClientSentinel and perf sentinel; normal
  WebView runs them unmodified, which is the only safe assumption.
- Live bundle updates change hashes/names and may add new checks; re-dump and re-audit before
  each release. The 2026-12-25 dump already differs from later content-hashed filenames.
- Root/emulator/ROM checks are absent from dumped client JS but may exist server-side via UA,
  `bb`, GPU strings (`gr`), hardware facts, or network reputation. Prefer real device + stock
  WebView; avoid emulators for production accounts.

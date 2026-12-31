# Official ShootingPoint.apk — static analysis + PBStealthLite pivot

File: `PBStealthLite/ShootingPoint.apk`
Size: 418,944 B · SHA-256 `21CA6B211E2998CFDB4422A93023B86509F61C154ADD378C1E2E1981AE71FC4E`
Tools: aapt2 36.0.0 + dexdump 36.0.0 (disassembly kept in temp, not committed)

## 1. Identity

- package `xyz.shootingpoint.game` · versionCode 7 · versionName `2.2.0`
- minSdk 24 · targetSdk 36 · compileSdk 36 · 0 native libs (pure DEX + resources)
- launcher `xyz.shootingpoint.game.GameActivity` (landscape, resizeableActivity=false,
  configChanges=0x40001ff0, launchMode singleTask)
- permissions: INTERNET, RECORD_AUDIO, MODIFY_AUDIO_SETTINGS
- uses-feature: OpenGL ES 3.0 required; microphone/touch not required; landscape required
- queries: `com.discord` · activity-alias `DiscordReturn` (disabled, https shootingpoint.xyz/)
- application class `GameApp` (uncaught crash → last-crash.txt → dialog on next start)
- NO GeckoView / Chromium libs: it is a **system WebView shell**

**Conclusion: official Android app is NOT GeckoView. It is a ~419 KB WebView wrapper.**

## 2. WebView configuration (GameActivity.createWebView)

- `WebView` black background, match_parent, focusable + focusableInTouchMode
- settings: JS=true, DOM storage=true, database=true, mediaPlaybackRequiresUserGesture=false,
  useWideViewPort=true, loadWithOverviewMode=true, supportZoom=false,
  builtInZoomControls=false, displayZoomControls=false, allowFileAccess=false,
  allowContentAccess=false, mixedContentMode=1 (NEVER_ALLOW)
- **UA = WebSettings.getUserAgentString() + " PBMBApp/2.2.0"**
  (the JS `un(ua)` accepted list contains 2.2.0; this is the official token)
- CookieManager.acceptCookie=true + acceptThirdPartyCookies(web,true)
- WebViewClient = `GameClient`, WebChromeClient = `GameChrome`
- no `setWebContentsDebuggingEnabled(true)` in DEX; no JS interface injection

### GameClient

- `shouldInterceptRequest` → `AssetCache.open(request)`
- `AssetCache` handles ONLY: method GET, scheme https, host `shootingpoint.xyz`,
  path starts with `/assets/`, and skips Range requests.
  - caches files under app files dir `game-assets` (body + record`*.txt` ETag/SHA-256),
    network fetch uses header `User-Agent` = WebView UA and `Referer: https://shootingpoint.xyz/`
  - serves `WebResourceResponse` 200 with Content-Type/Length + Cache-Control: no-store
  - **does NOT touch `/bundle/` (bundle JS/guard always loads from network unmodified)**
- `shouldOverrideUrlLoading`: only main frame; https discord.com or *.discord.com tries
  Discord app / external; https non-shootingpoint.xyz opens external browser; shootingpoint.xyz
  stays in WebView; custom schemes false.
- `onRenderProcessGone` handled (screen + reload logic).

### GameChrome

- fullscreen custom view via `onShowCustomView/onHideCustomView`
- `onPermissionRequest`: AUDIO_CAPTURE → runtime RECORD_AUDIO permission; otherwise deny/grant flow

## 3. Native pointer bridge (PointerBridge) — matches dump inline script

- `supported()`: SDK_INT >= 26
- `attach()`: `web.setOnCapturedPointerListener(this)`
- `pageFinished(web,url)`: only if `url.startsWith("https://shootingpoint.xyz/")`:
  - `createWebMessageChannel()`; `port = ch[0]`; callback on main handler
  - callback messages from page: `"lock"` → `lock()`, `"unlock"` → `unlock()`
  - `postWebMessage(new WebMessage("pbmb-pointer", [ch[1]]), Uri.parse("https://shootingpoint.xyz"))`
  - page inline script catches MessageEvent.ports[0] into `window.__pbNativePort`
- `lock()`: if hasPointerCapture send `"l,1"`; else requestFocus + requestPointerCapture
- `unlock()`: releasePointerCapture if held
- `onCapturedPointer`:
  - MOVE/HOVER_MOVE: accumulate dx/dy, schedule Choreographer `flush()` → `"m,<intdx>,<intdy>"`
  - BUTTON_PRESS/RELEASE or DOWN/UP: flush then `"b,<btn>,<1|0>"`
    button map: PRIMARY=0, SECONDARY=1, TERTIARY=2, BACK=3, FORWARD=4
  - SCROLL: flush then `"w,<-1|1>"` (sign inverted from vScroll)
  - returns true (consumes)
- `captureChanged(has)`: flush + send `"l,1"` / `"l,0"`
- `onKey`: KEYCODE_ESCAPE DOWN while captured → sets escapeHeld + releasePointerCapture, consume;
  UP clears escapeHeld.
- `Activity.dispatchKeyEvent` forwards to pointer.onKey first;
  `Activity.onPointerCaptureChanged` forwards to pointer.captureChanged.
- `pageStarted` closes port and releases capture.
- Activity onPause/onResume calls web.onPause()/web.onResume(); nickname/emoji etc not native.

## 4. What this means for anti-cheat / our build

1. Official Android identity = Android System WebView (Chromium), **not GeckoView**.
   - Its 9096 fingerprint naturally has Chromium engine, `PBMBApp/2.2.0` UA, WebView bits,
     no widevine on mobile, etc. Cloning the official WebView shell reproduces this fingerprint
     instead of sending `eng="gecko"` / chrome=0.
2. No anti-cheat in native code. All guard/detection is in the web bundle (`slotCore`,
   `boot`, `pb-base`, `physicalInput`) — so bypass work stays in bundle-response/JS layer.
3. PointerBridge is required if we keep `PBMBApp/` UA; it also enables real mouse (PC device class).
   Touch play works with or without it, but the page's nativePointer.js expects the port when UA
   has PBMBApp.
4. Official AssetCache only caches `/assets/`; for PBStealthLite cheat work we add our own
   script-response handler for `/bundle/slotCore-*.js` / `/bundle/pb-base-*.js` (guard patch +
   wire shield), never touching `/assets/` or page `fetch()` requests (must distinguish by
   `Sec-Fetch-Dest: script` vs `empty`; verify on device).
5. Before a modded WebView build: gecko patch script (4 top-level edits) is compatible with
   Chromium-WebView too (same JS), but should be tested with WebView's `shouldInterceptRequest`
   instead of GeckoView extension filter.

## 5. PBStealthLite pivot (done)

`PBStealthLite` was switched from the GeckoView base to a clean system-WebView shell matching the
official configuration:

- removed GeckoView dependency; new `MainActivity.java` + `PointerBridge.java`
- UA default WebView + `" PBMBApp/2.2.0"`; same WebSettings + CookieManager setup
- PointerBridge implements the official comma protocol + postWebMessage handshake
- fullscreen WebChromeClient + mic permission request
- package `com.yorur.pbstealthlite`, dev keystore signing
- new artifact: `PBStealthLite/dist/PBStealthLite-v0.1.0-webview-base.apk`
  - 648,566 B · SHA-256 `A2AF2235BA715F7C27BCB3C3CE8C803B988FD3F6CED89436D81985577449B2EB`
  - signed with dev cert CN=PB Assist Dev (v2+v3)
  - built 33 s; no GeckoView AAR in APK

Still to add (next phases, unchanged):
- guard script patch in `shouldInterceptRequest` + `acStep` wire layer (9007/9003)
- site-data wipe before load (WebView: `WebStorage.deleteAllData` is too broad; use
  `CookieManager.removeAllCookies` + `WebStorage.deleteOrigin` for shootingpoint.xyz?
  WebView origin-scoped API: `WebStorage.getInstance().deleteOrigin(origin)` covers
  localStorage/IndexedDB; cookies per URL via CookieManager; verify)
- MAIN-world ESP probe + AIM (addLook), native EspOverlayView, minimal panel
- license gate + heartbeat (platform mobile) and hardening

## 6. Verification record

- `aapt2 dump badging/xmltree ShootingPoint.apk` (manifest/attrs)
- `dexdump -d classes.dex` → GameActivity/PointerBridge/AssetCache/GameClient/GameChrome/GameApp
- `PBStealthLite` WebView base: `gradle assembleRelease` BUILD SUCCESSFUL; apksigner verify OK

# APK anti-crack / anti-CDP hardening reference

> **Current Android port (2026-12-21): `PBStealthGecko` v0.3.4**
> (`com.yorur.pbstealthgecko`, `versionCode 36`, release-signed v2+v3, GeckoView 162).
> JS `background.js` is obfuscated then AES-256-GCM encrypted in `assets/pbgecko_ext/bg.dat`
> and decrypted in memory by `AssetVault.java` for the loader background script.
> See **Section 14** and `PBStealthGecko/PORTING.md` / `PBStealthGecko/README.md`.
> Sections 1-13 below are kept as historical reference for the removed `PBStealthMobile`
> WebView/Chromium app (`webview-ab`, through v4.8.5/vc148); its paths and artifacts are
> no longer in the working tree.

Legacy reference implementation: **PBStealthMobile** (`PBStealthMobile/`, branch `webview-ab`,
WebView/Chromium variant). Sections 1-5 describe the v4.1 baseline; Section 6 documented
the v4.5/v4.6 hot-pin + hardening state (`versionCode = 27`, `versionName = 4.6`).
This document states what the APK ships, what it does **not** ship, and how to build a
thicker anti-crack / anti-CDP-dump stack when applying the same pattern to another app.

Hard rule for PBStealthMobile: never modify the target game's files/bundles. The APK only
contains our own Kotlin host plus our own injected JS (`assets/webview.js` generated from
`js_src/`). Nothing here depends on modifying the game.

---

## 1. What the current APK actually does (verified in repo)

Current customer APK: `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.1.apk`
(`versionCode=22`, `versionName=4.1`, package `com.yurur.pbstealth`).

### 1.1 Release signing

- `app/build.gradle.kts` reads `keystore.properties` (gitignored; keystore file lives
  **outside** the repo) and wires `signingConfigs.release`.
- Release cert: `CN=YORUR5R5 Mobile, OU=Mobile, O=Yorur, ST=Bangkok, C=TH`
  - cert SHA-256: `f1a65087f68ca03ef376a336fca9afb59602cad57bc3b0b48a5df45b58fc8b12`
- `apksigner verify --print-certs` is run as a build check.
- Same key across releases means a newer `versionCode` installs as an update over older builds.

### 1.2 R8 / resource shrinking

`app/build.gradle.kts` release build type:

```kotlin
isDebuggable = false
isMinifyEnabled = true
isShrinkResources = true
proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
if (hasKeystore) signingConfig = signingConfigs.getByName("release")
```

`gradle.properties` also sets `android.enableR8.fullMode=true` (release build passes with the
current WebView/AndroidX dependencies).

`app/proguard-rules.pro`:

- `-optimizationpasses 5`, `-repackageclasses ''`, `-allowaccessmodification`
- keeps only framework/JNI entry points (`MainActivity`, `Bridge`, GeckoView classes when
  present); everything else is renamed/repackaged
- `-assumenosideeffects android.util.Log { v(...); d(...); i(...); }` removes debug/info
  logs in release so `PBS_WV` / `PBS` diagnostic lines do not leak into logcat
- R8 does **not** touch `assets/`

### 1.3 Manifest surface

`app/src/main/AndroidManifest.xml`:

- only `android.permission.INTERNET`
- `android:allowBackup="false"`, `android:fullBackupContent="false"`
- one exported launcher activity (plus deeplink filter for `https://shootingpoint.xyz`)
- release build relies on AGP's default `android:debuggable="false"` (not written literally
  in the manifest source)
- `WebViewClient.shouldOverrideUrlLoading` keeps navigation inside `shootingpoint.xyz`
  (host allowlist only; not a security boundary)

### 1.4 Runtime tamper / environment check (`Integrity.kt`)

Called first in `MainActivity.onCreate` **before** the license gate and before any WebView,
then re-checked every 15 s by a `Handler` watchdog; failure calls `blockGame()` and shows
`Integrity check failed.`:

```kotlin
if (!Integrity.ok(this)) { showBlocked(); return }
```

`Integrity.ok(ctx)`:

1. If `!BuildConfig.DEBUG`, rejects if `ApplicationInfo.FLAG_DEBUGGABLE` is set.
2. Rejects attached debuggers: `Debug.isDebuggerConnected()`, `Debug.waitingForDebugger()`,
   and a `/proc/self/status` `TracerPid > 0` check.
3. Rejects basic Frida/hooking indicators: `/proc/self/maps` scan for `frida`,
   `gum-js-loop`, `libgadget`, `linjector`; `/proc/self/task/*/comm` scan for `frida`,
   `gum-js-loop`, `pool-frida`.
4. Rejects basic root indicators: existence of common `su` / Superuser / Magisk paths
   (`/system/bin/su`, `/system/xbin/su`, `/sbin/su`, `/su/bin/su`, `/data/adb/magisk`,
   `/sbin/.magisk`, `/data/adb/modules`, `/system/app/Superuser.apk`, `/system/xbin/daemonsu`).
5. Rejects emulator build properties (`goldfish`/`ranchu` hardware, generic/sdk product or
   fingerprint, Genymotion, etc.) in release builds.
6. Fetches package signing certificates and pins SHA-256:
   - API 28+: `PackageManager.GET_SIGNING_CERTIFICATES` → `signingInfo.apkContentsSigners`,
     fallback `signingCertificateHistory`
   - older: `PackageManager.GET_SIGNATURES`
   - `RELEASE_CERT_SHA256 = "f1a65087f68ca03ef376a336fca9afb59602cad57bc3b0b48a5df45b58fc8b12"`
   - `DEBUG_CERT_SHA256 = "5a35e44bebe5f1ae6da75d9fa7d9cec5b80980efbf36d2218fa6f550c2f87644"`
     (accepted only when `BuildConfig.DEBUG`)
7. Any exception/missing cert → `false`.

All environment indicators are skipped in debug builds (`BuildConfig.DEBUG`) so normal
development still works, with the debug signing cert accepted there. Release builds do not
run on rooted devices or emulators (intentional; tell test users).

`MainActivity.buildGame()` also verifies the injected JS asset hash before injection:
`app/build.gradle.kts` computes SHA-256 of `assets/webview.js` at configure time and bakes it
into `BuildConfig.WEBVIEW_JS_SHA256`; a patched/replaced `webview.js` in the APK is rejected
unless the checker/hash in DEX is also patched.

Repacking and re-signing with a different key causes the cert pin to fail. Patching the
checks out in smali and re-signing with the same key is still possible for someone who has
the keystore; these are speed bumps, see Section 2.

### 1.5 JS asset obfuscation (`scripts/obfuscate.mjs`)

R8 does not protect `assets/`, so JS is obfuscated by `javascript-obfuscator` before every
release build:

- Outputs:
  - `app/src/main/assets/webview.js` = `webview_bridge.js` + `page.js` concatenated, obfuscated
  - `app/src/main/assets/pb_ext/page.js` and `pb_ext/content.js` (GeckoView variant)
- Options currently used:
  - `compact: true`
  - `identifierNamesGenerator: "hexadecimal"`, `renameGlobals: true`
  - `stringArray: true`, `stringArrayEncoding: ["base64"]`, `stringArrayThreshold: 0.85`
  - `stringArrayRotate`, `stringArrayShuffle`, `stringArrayCallsTransform` (threshold 0.5)
  - `stringArrayWrappersCount: 2`, wrapper type `variable`, chained calls
  - `numbersToExpressions: true`, `splitStringsChunkLength: 7`
  - explicitly **off**: `controlFlowFlattening`, `deadCodeInjection`, `selfDefending`,
    `debugProtection` (they can break the reader inside the WebView)
- `webview.js` grows ~1.7x (29,851 → ~52,130 bytes in v2.7/v2.8).
- Workflow: edit `js_src/*` → `node scripts/obfuscate.mjs` → `node --check` on outputs →
  `./gradlew assembleRelease --offline`.

### 1.6 License gate / server calls (`License.kt`, `MainActivity.gate`)

- No remember-me: the key is entered on every launch; activation calls
  `POST https://pb-license-server.l41nzxgen1c3.workers.dev/api/v1/activate` with
  `key` + `hwid` (`SHA-256(android_id)`).
- `heartbeat` every 5 minutes while playing (same `key` + `hwid`).
- This is a business/license gate, not attestation: the client handles the response in
  plain Kotlin and can be patched; the server is the only authority on key validity, but the
  app does not prove to the server that it is an untampered binary.

### 1.7 CDP / WebView remote debugging today

- `MainActivity.onCreate` explicitly sets
  `WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)` **before** any WebView is
  created. Release builds (`BuildConfig.DEBUG == false`) therefore disable WebView CDP
  remote debugging at the API level; debug builds keep it enabled for local debugging.
- Release build type sets `isDebuggable = false`; `Integrity.ok` also rejects
  `FLAG_DEBUGGABLE` at runtime.
- Attached debugger indicators (`Debug.isDebuggerConnected()`, `waitingForDebugger()`,
  `TracerPid`) are checked in release; failure blocks the game every 15 s watchdog too.
- The code also clears cookies/WebStorage/cache/history on each launch before loading the game.

### 1.8 Other facts

- WebView variant ships no native protection library (.so) of its own; it uses Android System
  WebView + `androidx.webkit:webkit:1.12.1`. All new anti-Frida/root/emulator/debugger checks
  are Kotlin/JVM checks, not native.
- No certificate pinning for HTTPS: WebView uses system trust; `License.kt`/`heartbeat` use
  plain `HttpURLConnection` against the worker URL with system trust.
- No Play Integrity, no SafetyNet, no key attestation, no server-side nonce challenge.

---

## 2. What is still missing (say this plainly to another AI)

These are **not** present in v3.0. Do not describe the APK as "encrypted" or "unpackable":

- **No APK encryption / packer** — the APK is a normal ZIP with DEX + assets (JS obfuscated
  only; `webview.js` plaintext in APK with hash pin). `unzip` + `jadx`/`apktool` still yield
  readable structure, and `webview.js` can be unzipped and deobfuscated with effort.
- **No native `.so` protector** — no native packer, no JNI-based integrity/string/control-flow
  protection, no anti-debug/integrity checks implemented in C/C++. All new checks are
  JVM/Kotlin and can be hooked on a rooted/instrumented device.
- **No real server-side attestation** — no Play Integrity API / hardware key attestation /
  nonce challenge. Activation + heartbeat are ordinary client-initiated HTTP calls with a
  client `hwid`; the server does not verify the running APK's integrity. (Basic client-side
  anti-Frida/root/emulator/debugger checks now exist, but they are still bypassable.)
- **No certificate pinning on the network side** — `License.kt` uses `HttpURLConnection` with
  default trust; WebView game traffic uses system trust. A user-installed CA or proxy can
  intercept traffic.
- **JS obfuscation can be deobfuscated** if someone is determined; it is deterrence only.
- **Client-side checks (`Integrity.kt`, `BuildConfig.DEBUG`, `WEBVIEW_JS_SHA256`) can be
  patched** by editing smali and re-signing (or by hooking on a rooted device). The
  certificate pin raises the re-signing bar but is not unbypassable.
- **R8 renaming slows reverse engineering; it does not prevent decompilation** — jadx can
  still recover class/method structure, strings that are not encrypted, and logic flow.
- Also absent: asset encryption (only hash pin), split DEX loading, string encryption beyond
  R8/JS obfuscator, Play Store distribution hardening, `FLAG_SECURE` screen-capture blocking,
  native anti-CDP enforcement.

Why this matters: all client-side checks run on hardware the attacker controls. Thick client
hardening only increases cost; real enforcement must include server-side attestation and
server-side feature delivery checks where possible.

---

## 3. Target hardening stack ("thick" anti-crack) for another app

Implement in layers. Do not rely on any single layer. Recommended order from cheapest/most
reliable to most invasive:

### Layer A — build & packaging (must)

1. **Release signing key** outside repo; `keystore.properties` gitignored. Never ship a debug
   or upload key as the runtime pin in production if Play App Signing will re-sign the APK:
   with Play App Signing, pin the **app signing certificate** shown in Play Console, not the
   upload key.
2. **R8 full mode**:
   - `android.enableR8.fullMode=true` in `gradle.properties` (verify with the app's libraries;
     full mode is stricter and can break reflection/JNI — keep rules accordingly).
   - keep only manifest/framework/reflection/JNI entry points; rename everything else; add
     `-repackageclasses ''`, `-allowaccessmodification`.
   - strip logs (`-assumenosideeffects android.util.Log` for v/d/i; consider removing all
     debug strings from release).
   - enable `isShrinkResources = true`, `isMinifyEnabled = true`.
   - consider `android:extractNativeLibs="false"` only if you actually ship native libs and
     test loading on all target ABIs.
3. **Manifest hardening**:
   - `allowBackup=false`, `fullBackupContent=false`, `dataExtractionRules` for Android 12+
     backup exclusions if the app stores license/state.
   - remove unused exported components; prefer explicit exported=false and signature
     permissions.
   - `usesCleartextTraffic=false`; network security config with cleartext disabled.
   - avoid `debuggable=true` in any shipped variant; release build type only.
4. **Asset obfuscation/minification** (JS/HTML/config in `assets/`): use `javascript-obfuscator`
   (or equivalent) with settings compatible with the runtime; stronger settings
   (`controlFlowFlattening`, `deadCodeInjection`, `selfDefending`) only after testing they do
   not break the injected reader/WebView. Obfuscation is deterrence, not encryption.

### Layer B — runtime tamper checks (cheap, bypassable client-side)

Extend `Integrity.kt`-style checks, invoked before any sensitive UI or asset load:

1. **Signing cert pin** (as v4.1 does): compare SHA-256 of signing certificate; reject
   debuggable builds; support API 28+ `apkContentsSigners` and older `GET_SIGNATURES`.
   Include a *set* of allowed cert hashes for key rotation, not one hardcoded string forever.
2. **APK / asset digest check**: hash the APK path (`applicationInfo.sourceDir`) or critical
   assets against expected values baked into the app. Be aware this is a self-check and can
   be patched or fooled; treat as speed bump. For asset integrity, hash the *generated*
   obfuscated JS at build time and verify before injecting.
3. **Debugger detection**:
   - Java: `android.os.Debug.isDebuggerConnected()` and `Debug.waitingForDebugger()` (only
     when `!BuildConfig.DEBUG`; return a blocked state, do not crash loudly).
   - Native: read `/proc/self/status` `TracerPid` (0 = not traced) from JNI, not only Java,
     because Java calls can be hooked. Re-check periodically/randomized, not only at startup.
   - Note: `Debug.waitForDebugger`-style anti-debug can be bypassed by patching/hooking; it
     is a speed bump.
4. **Anti-hook / anti-Frida / root / emulator (RASP)**:
   - prefer a maintained RASP or verify each check on target devices; implement in native
     where possible and combine multiple weak signals (Frida default port 27042, frida
     threads/maps named `frida`/`gum-js-loop`, Magisk/su paths, `ro.debuggable`/
     `ro.secure` build props, emulator props/`Build.FINGERPRINT`, suspicious mounts).
   - **Do not block debug builds**; only enforce in release. Add a config/false-positive
     escape path for support (e.g., allowlist legitimate devices) or risk blocking customers
     like rooted power users and emulator testers.
   - RASP is still client-side; a determined attacker can patch native checks too.
5. **Play Integrity API** (server-side path, if distributed via Play/services available):
   - client requests a nonce-bound integrity token (`StandardIntegrityManager` / classic
     `IntegrityManager`); server calls Google Play Integrity API to decode and verify
     `appIntegrity` (package name, signing cert digest, version), `deviceIntegrity`
     (`MEETS_DEVICE_INTEGRITY` etc.) and `accountDetails`.
   - bind the nonce to the license/session on the server; never trust a boolean returned by
     the client.
   - note: Play Integrity depends on Google Play Services and distribution context; not a fit
     for sideloaded apps on de-Googled devices. Also verify with the actual customer device
     before gating users.
6. **Server-side attestation / session binding**:
   - make the server issue short-lived signed tokens after checking license + integrity
     attestation; client must present a fresh server token for premium features. A patched
     client without a valid server token gets nothing (or limited features).
   - rate-limit activation/heartbeat; bind license to HWID + app signing cert hash +
     optionally Play Integrity verdict; support key revocation.
   - keep license/activation decisions on the server; client-side checks only improve UX and
     raise patch cost.
7. **Network certificate pinning**:
   - for `HttpURLConnection`, pin SPKI SHA-256 via custom `HostnameVerifier`/
     `TrustManager` or switch to OkHttp `CertificatePinner`;
   - for WebView game traffic, WebView does not offer per-host pinning via standard API
     without intercepting; either use `shouldInterceptRequest` carefully (does not cover
     WebSockets/streams fully) or accept system trust for the third-party game and only pin
     your own license/backend endpoints. Do not pin a CDN without a rotation/backup pin.
   - include at least two pins (current + backup); plan rotation before expiry; pin the
     worker's leaf/SPKI or intermediate deliberately; test with proxy to ensure pin failure
     blocks and does not leak.
8. **Screen/UI capture hardening (optional)**: `WindowManager.LayoutParams.FLAG_SECURE`
   blocks screenshots/screen recording and some overlay capture on recent Android; it does
   not stop CDP/instrumentation and can annoy legitimate users.

### Layer C — native protection / packer (higher cost, higher effort)

1. **Commercial/protector options**: DexGuard (R8-based, string/asset encryption, RASP),
   Appdome / Promon / Zimperium / Virbox / Bangcle-style packers + RASP. Evaluate per app:
   cost, ANR/crash risk, WebView/JNI compatibility, Play policy, ability to update without
   breaking WebView injection.
2. **Custom native library** if avoiding vendors:
   - move critical checks (signature, debugger, root/Frida, license token validation, key
     derivation) into `.so` via JNI; use C++ and per-ABI builds (arm64-v8a, armeabi-v7a,
     x86_64 as needed).
   - encrypt strings/asset decryption keys; derive keys from multiple inputs; avoid a single
     trivial key in Java/Kotlin.
   - still: native code is reversible with effort and can be patched/hooked on rooted
     devices. Native protection is cost-raising, not magic.
3. **APK/DEX encryption/packing**: tools that wrap the APK and load encrypted DEX at runtime.
   Tradeoffs: compatibility with Android versions/Play policies, slower cold start, more
   crash surface, anti-analysis arms race; not recommended as the only measure. If used,
   still keep signature pin + server attestation.
4. **Do not** ship the keystore, signing passwords, server secrets, or plaintext license
   signing keys in the repo or in app assets/resources.

### Layer D — detection response

- On integrity failure, show a generic blocked state and do **not** load the WebView/game or
  send sensitive config; avoid printing detailed reasons to logs (release logs stripped).
- Check at multiple points (onCreate, before injecting JS, before premium feature toggles,
  periodic randomized check) so a single early patch does not disable everything.
- Avoid crashing with stack traces (leaks internals); return a blocked UI/disable feature.
- Keep a server-side kill switch/revocation path so a leaked/patched build can be disabled
  via license heartbeat response.

---

## 4. Anti-CDP dump (Chrome DevTools Protocol) — concrete requirements

"CDP dump" = inspecting/controlling the WebView through Chrome DevTools Protocol
(`chrome://inspect`, `adb forward tcp:... localabstract:webview_devtools_remote_<pid>`,
Runtime.evaluate, Network, DOM, HeapProfiler). It exposes injected JS, runtime state,
network traffic and game/ESP internals. Requirements for a WebView-based app:

1. **Never enable WebView debugging in release.**
   Add an explicit call before `WebView` creation, ideally in `Application.onCreate` or early
   `Activity.onCreate`:

   ```kotlin
   // MainActivity.kt, before creating WebView / loading the game
   WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
   ```

   For a customer build this resolves to `false`. v4.1 calls this in
   `MainActivity.onCreate` before any WebView is created.

2. **Keep release non-debuggable.** No `android:debuggable="true"` in release manifest or
   `buildType`; `FLAG_DEBUGGABLE` must be rejected at runtime (already in `Integrity.kt`).
   Debug builds can still be debugged locally; do not distribute debug APKs.

3. **Detect an attached debugger / instrumentation**:
   - `Debug.isDebuggerConnected()` / `Debug.waitingForDebugger()` in release;
   - native `TracerPid` check in `/proc/self/status`;
   - optionally check for a WebView devtools socket if readable on target Android versions
     (`/proc/net/unix` entry `webview_devtools_remote_<pid>`), but `/proc/net` access is
     restricted on newer Android — test on target OS versions and treat as a secondary
     signal, not sole gate.
   - Hide CDP is a moving target on rooted devices: a root user can hook
     `setWebContentsDebuggingEnabled` or WebView internals. Layer signature pin + RASP +
     server attestation.

4. **Do not put secrets in WebView JS.** Even with CDP disabled, assets are extractable
   statically via `unzip`; anything shipped in `webview.js` can be read/deobfuscated
   offline. Keep license/entitlement decisions server-side and do not embed signing keys,
   admin tokens, or long-lived secrets in JS/Kotlin constants. Obfuscation + anti-CDP only
   stop casual live inspection.

5. **CSP / WebView settings (defense-in-depth, not anti-CDP)**:
   - `settings.allowFileAccess = false`, `allowContentAccess = false` (already in v4.1)
   - disable `setSupportMultipleWindows` (already false), restrict navigation to the game
     origin (already host check; tighten to exact origins/schemes as needed)
   - only add `WebMessageListener` for the exact game origin (already `https://shootingpoint.xyz`)
   - do not expose `addJavascriptInterface` bridges to untrusted content.

6. **Verification on a release device**:
   - install the signed release APK (not debug) on a normal device;
   - open `chrome://inspect/#devices` on desktop → the app's WebView must not appear;
   - `adb shell` check no `webview_devtools_remote_*` socket is exposed;
   - `aapt dump xmltree ... AndroidManifest.xml` / package dump confirms not debuggable;
   - on a rooted/emulator test device, verify your RASP/attestation still blocks or degrades
     gracefully (and document that a rooted attacker can still bypass client checks).

---

## 5. Handoff checklist for another AI / another app

1. Copy/adapt these reference files (do not copy hardcoded cert hashes):
   - `PBStealthMobile/app/src/main/java/com/yurur/pbstealth/Integrity.kt`
   - `PBStealthMobile/app/build.gradle.kts`
   - `PBStealthMobile/app/proguard-rules.pro`
   - `PBStealthMobile/app/src/main/AndroidManifest.xml`
   - `PBStealthMobile/scripts/obfuscate.mjs`
   - `PBStealthMobile/js_src/` (if the app injects JS into WebView)
2. Replace package/applicationId, signing config, `RELEASE_CERT_SHA256`, `DEBUG_CERT_SHA256`
   with the target app's own values. Compute SHA-256 from the actual signing certificate DER.
3. Add `WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)` before WebView creation
   if the target app uses WebView; add anti-debug checks in release.
4. Add network certificate pinning for the app's own API endpoints; never pin without backup
   pins and rotation process.
5. If Play-distributed / Play services available, wire Play Integrity on the server side with
   nonce binding; otherwise rely on server-signed session tokens + license checks.
6. Re-run obfuscation before every release build; `node --check` the obfuscated JS; run
   `assembleRelease`; verify signing cert with `apksigner`; test release APK on a clean
   device; verify `chrome://inspect` does not list it; test repacked APK is blocked by
   signature pin.
7. Never commit keystores, `keystore.properties`, API secrets, or release cert private keys.
   Stage explicit paths only (`git add <file>`), never `git add -A`.

### Reference verification commands

```powershell
# version / package / manifest
aapt dump badging "dist\YORUR5R5 PB-Mobile v4.1.apk"
aapt dump xmltree "dist\YORUR5R5 PB-Mobile v4.1.apk" AndroidManifest.xml | Select-String debuggable

# signer identity
apksigner verify --print-certs "dist\YORUR5R5 PB-Mobile v4.1.apk"

# APK file SHA-256
Get-FileHash "dist\YORUR5R5 PB-Mobile v4.1.apk" -Algorithm SHA256

# JS sanity after obfuscation
node scripts/obfuscate.mjs
node --check app\src\main\assets\webview.js
```

### Honest bottom line for the other AI

You can make casual cracking and CDP dumping much harder with the layers above (explicit
WebView debugging off, R8 full mode, cert pin, anti-debug/native RASP, Play Integrity +
server-side tokens, certificate pinning). You **cannot** make a client APK uncrackable or
fully un-dumpable against a determined attacker with root/instrumentation: static assets can
still be unzipped/deobfuscated and runtime checks can be patched or hooked. State this
plainly; design the business logic and entitlement enforcement server-side so a patched
client has nothing valuable to unlock on its own.

---

> **อัปเดต 2026-12-18:** GM Panel recon + รายการตรวจจับ/แบนอัตโนมัติของเกม
> ดู `docs/GM_PANEL_RECON.md`. v4.7-test (plaintext webview.js, guard gate ปิด)
> อยู่ใน `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.7-test.apk`.

## 6. Current state: v4.5 and v4.6 (2026-12-18)

### 6.1 Builds

| version | versionCode | notes |
|---|---|---|
| v4.5 | 26 | native Rust JNI Ed25519+integrity, short token verify, PBWV4 asset, Keystore wrap, thinner skeleton, perf tuning |
| v4.6 | 27 | signed remote guard hot-pin + WebView guard SHA intercept, 5-min policy refresh, guard-report to Discord, lobby guard check fix |

Current local artifact:
- `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.6.apk`
- size 3,914,612 bytes; SHA-256 `0fc3892f30ef6aa9ed6aa8df0fa74571e288924a955fbfc8d979e276ccb3807b`
- signed v2 with release cert digest `f1a65087f68ca03ef376a336fca9afb59602cad57bc3b0b48a5df45b58fc8b12`
- contains `lib/arm64-v8a/libpbstealth_license_core.so` (351,880 B),
  `lib/x86_64/libpbstealth_license_core.so` (424,352 B),
  `assets/webview.bin` 102,826 bytes (PBWV4, asset key derivation unchanged from v4.5:
  `SHA256("pbstealth-asset-v4.5|" + normalized_base64(DER(license-ed25519-private.pem)))`,
  delivered by worker `asset_key_b64`, wrapped by AndroidKeyStore AES-GCM `AssetKeyStore`).

### 6.2 Android guard hot-pin (v4.6)

- `GuardPolicyClient.kt`:
  - GET `/api/v1/guard-policy` on activation (4 s timeout) and every 5 min via `policyWatch`.
  - Verifies ECDSA P-256 with `PUBLIC_KEY_B64` (same key as APK update manifest).
  - Payload: `pbstealth-guard-policy-v1\n<seq>\n<file>\n<sha256>\n<min_app>\n<issued_at>\n<expires_at>\n<sha256(notes)>`.
  - Validates `file` regex, `sha256` 64 hex, monotonic `seq`; cache JSON is re-verified on
    every load; fallback built-in `pb-guard-D-Jsxe01.js` / `8123d743…`.
- `MainActivity.shouldInterceptRequest`: for `/bundle/pb-guard-*`
  - filename must equal active policy file, else block JS + `blockGuardUpdate` + report;
  - download guard and require SHA-256 == active policy sha before returning bytes;
  - sha mismatch → block + report; network failure returns null (WebView fetch) after 2 tries.
- `page.js`:
  - `guardFile` dynamic from app cfg `guardFile`; `guardScan` every 400 ms.
  - Pre-CFG listener before the match-only early return so lobby/login also receives the
    hot-pin and reports `guardok` (bug fixed: lobby previously stuck on `Guard: checking...`).
- Policy change during app lifetime: `onGuardPolicyChanged()` updates guardFile + reloads
  WebView; guard mismatch: `blockGuardUpdate()` stops WebView, shows guard dialog and calls
  `License.reportGuard()` → `POST /api/v1/guard-report` with
  `{key, hwid, guard_file, guard_sha256, app_version, game}`.
  Worker logs `guard_changed` and notifies `DISCORD_GUARD_WEBHOOK`.

### 6.3 Device-test evidence (LDPlayer emulator, 2026-12-18)

- Release v4.6 installs, Integrity passes, reaches key-entry screen.
- Full production activation with a real customer key was not run; a temporary debug test
  build (same WebView/policy/intercept code, local asset key bypass, hooks removed before
  final release build) verified:
  - signed policy fetched + ECDSA verified from worker;
  - live guard `pb-guard-Be9ADF2s.js` (policy seq `1797578026700`) loaded through
    intercept, SHA matched, badge `Guard OK: Be9ADF2s` on lobby;
  - game rotated guards during testing: D-Jsxe01 → 9EEzYgpk → D9NTphcz → Be9ADF2s.
- Guard-report endpoint tested: `POST /api/v1/guard-report` → `{"ok":true}`, D1 row
  `guard_changed` with `app=4.6`; test key deleted from D1.
- Still unverified on device: real activation flow, automatic WebView reload after 5-min
  policy refresh, and the mismatch dialog/report path triggered naturally (policy/guard
  matched throughout).
- Needs rebuild only when game internals change, new anti-cheat detects injected page.js,
  or app/security/license/native changes. Guard-only file/sha changes are handled by
  signed hot-pin without a new APK (existing v4.5 customers must install v4.6 once).


## 7. v4.7 — guard gate removed + auto-update + GM hardening

> **Historical (superseded by §8):** v4.7.1 reverted the v4.7 guard-gate removal and restored the fail-closed intercept/gate baseline. Use §8 for the current Android behavior and artifact.

Release build: `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.7.apk`
(`versionCode 28`, `versionName 4.7`, signed cert
`f1a65087...8b12`, size 3,908,324 bytes, SHA-256
`31a41508026e809de064b60310f1551de30a5b32121466bd61c5f4436c6f3cde`).

Changes from v4.6:
- Removed guard `shouldInterceptRequest`, `fetchAndVerifyGuard`, fail-closed
  `guardBlocked` gate, and page lobby `guardScan`; guard loads directly from
  server so guard updates do not block play.
- `GuardPolicyClient.refresh` stays advisory (badge/log/report only).
- Removed v4.6 extra prototype hooks (`wrapInst/gameInst/pbWeapons/onFire/onHit/
  setBaseFov/cameraShake/dispose`); keeps `zm/jb/ws` hooks, raw timer capture.
- Added heartbeat-preserving 9007 shield: drops non-`guard-beat` guard report
  frames (cheat reports) only; leaves guard-beat heartbeats intact.
- Restored PBWV4 webview encryption/obfuscation; `assets/webview.bin` =
  96,544 bytes, SHA-256
  `08ef3caae2fce397f42e2494261daed6775df61229f02638b14f8c54a94c0879`;
  plaintext `assets/webview.js` removed before release build.
- Auto-update: `UpdateManager.autoCheck(this)` now called in `onCreate` and
  `onResume`; signed manifest `/api/v1/apk-update/manifest` +
  `apk-update.json` remain verified before PackageInstaller prompt.
- GM Panel recon (see `docs/GM_PANEL_RECON.md`) notes detection kinds
  `automation/foreign-code/guard-silent/guard-stalled/browser-evade`; release
  keeps `WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)`.

## 8. v4.7.1–v4.7.4 (2026-12-19) — guard gate restored + GuardPatcher parity + quota fix

> **Historical for v4.7.4:** v4.8.0 supersedes the Android-specific pb.attest hook page and applies the full PC GuardPatcher (host flag + allowlist + debugger + ForeignWatch). See §9.

v4.7 (§7) is historical. Commit `8b735ac` restored the v4.6 guard-gate baseline;
v4.7.1 `21f243d` finalized it with raw timer/rAF capture and the 9007 shield.

- **v4.7.1 (`21f243d`, versionCode 29):** restored `shouldInterceptRequest`,
  signed-policy filename/SHA-256 verify, `blockGuardUpdate` block/reload/report and
  `page.js` guard gate. `page.js` hooks `Symbol.for("pb.attest")` ChatClient to arm the
  heartbeat-preserving 9007 shield (drops non-`guard-beat` frames only; keeps
  `guard-beat`). Removed PBMBApp/2.2.1 UA spoof.
- **v4.7.2 (`fa2c217`, versionCode 30):** after raw guard bytes match the active signed
  policy SHA, `MainActivity.patchGuardBody()` applies the digest-neutral PC GuardPatcher
  edits to the Script response: strip `debugger;` (`(?<![\w$.])debugger\s*;?`) and
  rewrite top-level ForeignWatch call `\)try{Xt(window)}catch` to `\)try{void 0}catch`.
  Host-flag / `__pb` allowlist patches are not applied on Android (no `window.__pb`).
  If neither anchor matches, original verified bytes are served.
- **v4.7.3 (`723bcea`, versionCode 31):** `page.js` overrides
  `navigator.storage.estimate()` to report quota `>= 4 * performance.memory.jsHeapSizeLimit`
  (fallback heap limit 2^30 => 4 GB), fixing the guard Incognito/Private false positive
  on Android WebView/LDPlayer. Own-property instance override only; no new globals,
  prototypes, or storage keys.
- **v4.7.4 (versionCode 32):** guard body patch is limited to script loads using
  `Sec-Fetch-Dest: script`. Guard integrity `fetch()`/`XHR` requests (live guard
  `Sn`/`ln` hash all `bundle/*.js`, including the guard itself, via opcodes
  9094/9095) receive verified **original** bytes, matching PC GuardPatcher's
  `resourceType=="Script"` rule (`docs/BYPASS_PRINCIPLES.md` §4.4). Non-script
  requests still go through filename/SHA verification and block/report on mismatch.

Current artifact:
- `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.7.4.apk` (upload copy:
  `PBStealthMobile/dist/YORUR5R5-PB-Mobile-v4.7.4.apk`)
- `versionCode 32`, `versionName 4.7.4`, label `YORUR5R5 Mobile v4.7.4`
- size 3,928,444 bytes; SHA-256
  `37a463a3a281de201b802f159f33ab1159bb3df80f8f8c1937b7b69b84881832`
- signer cert SHA-256 `f1a65087f68ca03ef376a336fca9afb59602cad57bc3b0b48a5df45b58fc8b12`
- `assets/webview.bin`: 116,647 bytes, SHA-256
  `48212dfb28ae27510c8b4347daf656bafe82974fc62aa4f2212808978cf1897b`
- Guard digest check on live `pb-guard-Be9ADF2s.js`:
  `node scripts/check-patch-digest.mjs pbrecon/live/pb-guard-Be9ADF2s.js` reports
  100 attested fns, 4 edits (global-allow @28533, host-flag:g0 @12824,
  debugger @22063, foreign-watch @17397) — all `inside attested fn: none`.
- Not device-tested on Android/LDPlayer yet (no adb device available).

## 9. v4.8.0 (2026-12-19) — fresh port of PC v0.8.26 to Android

Replaced the legacy mobile hook layer with a fresh port of the PC v0.8.26
reader/aim/assist design onto the existing Android WebView/license shell.

- **GuardPatcher = full PC parity** in `MainActivity.patchGuardBody()`:
  after the raw guard SHA-256 matches the signed policy, the Script response is
  patched with all four PC edits:
  1. allowlist `(?:\d+|__cf.*|` -> `(?:__pb.*|\d+|__cf.*|`
  2. host-flag const -> `!0` (exposes `window.__pb` debug handles)
  3. strip `debugger;`
  4. top-level ForeignWatch `)try{Xt(window)}catch` -> `)try{void 0}catch`
  Host flag missing -> original bytes served. Patch still applies only to
  `Sec-Fetch-Dest: script` requests; guard integrity `fetch()`/`XHR` (opcodes
  9094/9095) receive verified original bytes.
- **New `js_src/page.js`** (fresh port):
  - reads `window.__pb` (`pb.actors()`, `pb.me`, `pb.player`, `pb.camera`,
    `pb.player.addLook`, `pb.pbWeapons()`) like PC `Probe.cs`/`AimJs`/`AssistJs`;
  - no `Symbol.for("pb.attest")` map mutation, no prototype hooks, no
    9007 report shield — the PC-clean stack has no findings to suppress;
  - ESP frame stream to `EspOverlay` keeps the existing bone/skeleton frame
    protocol; aim uses PC `addLook`/visible-raycast logic; recoil/spread/fast
    reload/swap stay instance-level shadows;
  - keeps the instance-only `navigator.storage.estimate` quota fix for Android
    WebView/LDPlayer; no new storage keys.
- **UA**: Android WebView default UA with `; wv)` and `Version/4.0` stripped
  in `MainActivity.buildGame()` so navigator/header look like normal Chrome
  Android (matches iOS's custom Safari UA approach; removes WebView marker
  that game `touchControls` detects).
- Artifact:
  - `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.8.0.apk` (upload:
    `YORUR5R5-PB-Mobile-v4.8.0.apk`)
  - `versionCode 33`, `versionName 4.8.0`, label `YORUR5R5 Mobile v4.8.0`
  - size 3,895,540 bytes; SHA-256
    `ad0e948211a29f0ddb2446fa9dd721fc9b70c46d7456ccc0f889ab74faa7de29`
  - cert `f1a65087...8b12`
  - `assets/webview.bin`: 83,754 bytes, SHA-256
    `d3ee8e95a30490feb82a281c067ae2be637f4549be85a0ae51e16697df37a254`
  - live guard patch test `pb-guard-Be9ADF2s.js`: 56,282 -> 56,233 bytes,
    `node --check` pass; `check-patch-digest.mjs` reports 4 edits, all
    `inside attested fn: none`.
  - Not device-tested yet.

## 10. v4.8.1 (2026-12-19) — host runtime framework additions

- **`RuntimeSupport.kt`**:
  - `GuardRuntime.patch()`: full PC GuardPatcher (allowlist + host flag + debugger +
    ForeignWatch) with all-four-anchor validation; if any anchor is missing the
    verified original bytes are served and the reason is recorded.
  - `ProfileRuntime.normalizeUserAgent()`: strips `; wv)` and `Version/4.0`.
  - `ProfileRuntime.wipe()`: synchronous cookie clear (2s latch), session cookies,
    WebStorage.deleteAllData, WebViewDatabase form/auth/username, cache/history.
  - `RuntimeDiagnostics`: thread-safe JSON snapshot persisted to
    `filesDir/runtime_diag.json`.
- **Page diagnostics**: `page.js` sends a `runtime` report (UA, platform,
  webdriver value/descriptor, chrome/webview flags, `window.__pb` presence +
  keys, actor count, `addLook`/`pbWeapons` availability, `__pbAttest`,
  guard file, cfg flag) every 5 s through `webview_bridge.js`.
- **Host diagnostics**: host records app/Android/device, WebView package+version,
  feature flags, guard policy file/SHA, guard patch metadata; `onPostMessage`
  accepts same-origin subframes and stores `page_runtime` / `last_diag`.
  Tap the **Guard badge** to open the diagnostics dialog (release logs are
  stripped by R8, so this is the durable readback).
- Artifact:
  - `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.8.1.apk`
  - `versionCode 34`, `versionName 4.8.1`, label `YORUR5R5 Mobile v4.8.1`
  - size 3,903,172 bytes; SHA-256
    `e1dd56af0cee05f6e3935b9a44d9cd34841979c1803c7e4fdc483c8e35b50d11`
  - `assets/webview.bin`: 91,136 bytes, SHA-256
    `30d6223b58c39b86464159697ace8d3196e835fded0d4be24267c2ab8e931191`
  - Not device-tested yet.

## 11. v4.8.2 (2026-12-19) — exact PC v0.8.26 JS engine payloads

- Added `PBStealthMobile/js_src/pc_engine.js` generated by
  `scripts/gen-pc-engine.mjs` directly from `PBStealth/Probe.cs` (PC v0.8.26):
  exact `Probe.Js`, `AimJs`, `TriggerJs`, `ItemBoostJs`, `AssistJs` payloads
  exposed in the injected script closure as `PC_ENGINE` (no window globals).
- `page.js`:
  - aim now runs exact PC `PC_ENGINE.aim()` (bone parts, ray-cast visibility,
    addLook, history) instead of the simplified mobile aim;
  - recoil/spread/fast-reload/swap now call exact PC `PC_ENGINE.assist()` and
    `PC_ENGINE.itemBoost()` (instance-level shadows, PC parity);
  - existing ESP frame stream + GuardPatcher + runtime diagnostics kept.
- `obfuscate.mjs` concatenates `pc_engine.js` before `webview_bridge.js`/`page.js`;
  decrypted obfuscated bundle passes `node --check`.
- Artifact:
  - `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.8.2.apk`
  - `versionCode 35`, `versionName 4.8.2`, label `YORUR5R5 Mobile v4.8.2`
  - size 4,016,428 bytes; SHA-256
    `becce75497fbc2525de4a6cde11d56a98a59cd5cd726068d7737f2a35259c25a`
  - `assets/webview.bin`: 204,357 bytes, SHA-256
    `1d4d287e0d37a0616332e9024121f4ab600a818865c1b453b830b6378fa17489`
  - Not device-tested yet.
  - GeckoView not added: PC uses Chromium; Android System WebView is Chromium.

## 12. v4.8.3 (2026-12-19) — audit fixes

- Android guard fetch failure now fails closed: after two attempts
  `fetchAndVerifyGuard` calls `blockGuardUpdate(name + " fetch-failed")` and
  returns `blockedJsResponse()` instead of `null` (no unverified direct load).
- `GuardPolicyClient` rejects expired signed policies and policies whose
  `min_app` is newer than `BuildConfig.VERSION_NAME`. PC `GuardPolicy` now
  rejects expired policies; iOS `GuardPolicy` checks expiry + min_app.
- PC `GuardFetchPatcher` catch blocks the gate and fulfills the block stub
  instead of continuing the raw guard; PC `LicenseClient` always extracts the
  embedded native DLL to a fresh random `FileMode.CreateNew` path (no reuse of
  writable pre-existing file).
- `page.js` only applies PC AssistJs/ItemBoostJs while the matching feature is
  enabled (one neutral pass on disable).
- PC `UpdateService` uses random temp filename, `CreateNew`, streamed SHA-256,
  and escapes `%` in generated batch paths.
- Guard watcher: GitHub workflow schedule disabled (Fly remains single
  scheduler); failed upload restores previous `guard-policy.json` asset.
- iOS userscript build includes `pc_engine.js`; smoke test stub updated.
- Android data wipe runs on a background thread; runtime diagnostics file save
  throttled to 30s.
- Artifact:
  - `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.8.3.apk`
  - `versionCode 36`, `versionName 4.8.3`, label `YORUR5R5 Mobile v4.8.3`
  - size 4,015,564 bytes; SHA-256
    `da069ad614abc5d6177c53082aa4d32e04182d764e86173395a080cdc7bce6d9`
  - `assets/webview.bin`: 203,493 bytes, SHA-256
    `66f6dcf6211a4f773c18a7ce45bf2d8a7d578cce6902a6e770c2c08a58ef868e`
  - Not device-tested yet.

## 13. v4.8.4 (2026-12-19) — browser wipe cleanup

- Android `ProfileRuntime.wipe(context, onDone)` now runs all WebView APIs on
  the main thread with a non-blocking cookie callback (plus 2s fallback):
  `CookieManager.removeAllCookies` -> `removeSessionCookies` + `flush` ->
  `WebStorage.deleteAllData` -> `WebViewDatabase` form/auth -> temp
  `WebView.clearCache(true)`/`clearHistory` -> deletes
  `app_webview[/Default]/{Service Worker,CacheStorage,IndexedDB,Local Storage,
  Session Storage,databases,blob_storage,shared_proto_db,Cache,Code Cache,GPUCache}`.
  The v4.8.3 background `WebView(context)` creation failed silently with no
  Looper, skipping cache/history clear.
- Key screen button clears `pbweb.mac` (localStorage) and `pbweb_bid` (cookie)
  via full storage/cookie wipe; completion toast runs after finish.
- Artifact:
  - `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.8.4.apk`
  - `versionCode 37`, `versionName 4.8.4`, label `YORUR5R5 Mobile v4.8.4`
  - size 4,015,564 bytes; SHA-256
    `5728e69dcec5f0da9a049cc98bc4893352b4a7155b9a83deb2c407bbe20e23c8`
  - `assets/webview.bin`: 203,493 bytes, SHA-256
    `66f6dcf6211a4f773c18a7ce45bf2d8a7d578cce6902a6e770c2c08a58ef868e`


---

## 7. v4.8.5 (vc148) — Android WebView Anti-Ban & PC-Parity Milestone (2026-12-21)

Verified clean (no lobby/match ban) on Android System WebView (`PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.8.5 release.apk`, `3,699,045` bytes, SHA-256 `DB09857D0A80195AAA9A40A4947BA28C04140A7A8EF56CB990EA5237A1A5B27D`).

Key fixes closing all Android-specific detection vectors vs PC:

1. **Console DevTools timing trap (`CONSOLE_PROBE_RE` in `RuntimeSupport.kt`):** Android WebView serializes `console.log` object arrays to strings every second even with DevTools closed, tripping `pb-guard`'s console timing probe (`sendCheatSelfReport("devtools")`). Patched the 1s probe loop (`I++,i.probe(),Q||a.probe()` -> `I++`) while keeping `__pbGuardN` heartbeat intact and `pb.attest` untouched.
2. **Strip `X-Requested-With` (`MainActivity.kt`):** Calls `WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())` so `X-Requested-With: com.yurur.pbstealth` is never sent to `shootingpoint.xyz`.
3. **Zero leaked obfuscator globals (`scripts/obfuscate.mjs`):** Wraps `javascript-obfuscator` output in an outer IIFE `(()=>{ ... })();` so hoisted `_0x...` string-array helpers never leak onto `window` (`unknown-global`).
4. **Whitelisted bridge & zero DOM nodes (`MainActivity.kt`, `page.js`, `webview_bridge.js`):** Renamed Android WebMessageListener from `PB_BRIDGE` to `__pbBridge` (matched by `__pb.*` in `GLOBAL_ALLOW`), added `isMainFrame` + `window !== window.top` guards, and switched perf CSS to `document.adoptedStyleSheets`.
5. **Absent `Sec-Fetch-Dest` fallback (`MainActivity.kt`):** Uses `AtomicReference` (`guardScriptPatchedForUrl`) so first script load is patched and subsequent `fetch()` integrity checks receive verified unmodified `rawBytes`.
6. **PC-parity Aim/Assist/Turbo (`page.js`, `MainActivity.kt`):** Ported exact `Probe.cs` `AssistJs` (`addLook`/`addRecoil`/`recoilPitch`/`xhPrev`), `ItemBoostJs` (`w.abilities`/`w.switchTotal`), and `AimJs` (`addLook(stepP, stepY)` via `lookOrig`, smooth 1..100 default 35, `maxDegPerSec` cap, deadzone `0.0012`).

---

## 14. Current Android port — PBStealthGecko v0.3.4 (2026-12-21)

> ใช้ GeckoView 162 + embedded WebExtension (`pbgecko@local`) แทน Android System WebView;
> source อยู่ใน `PBStealthGecko/` (ดู `PBStealthGecko/PORTING.md` สำหรับ handoff/contracts)

- **Package / version:** `com.yorur.pbstealthgecko`, `minSdk 26`, `targetSdk 35`, `compileSdk 37.2`
  - มือถือ ARM: `versionCode 36`, `versionName 0.3.4`, 169,482,299 bytes, SHA-256
    `ea74c61197535d15ff7b83a3855cc03bf2036b150f5d12d747e56d77f214db0e`
  - v0.3.3: `versionCode 34`, 169,363,444 bytes, SHA-256 `1b5f6238a63b4ce6472d844a37390fe5a0d23fa9abac27d7d2ad2d7dae772e0f`
  - v0.3.2: `versionCode 32`, 169,310,196 bytes, SHA-256 `7031d618adb78bc9e0ab27b56cc5548476e09d1bde4f3dbe856555db76aed480`
- **v0.3.4 encryption/pack:** obfuscate `background.js` + `content.js` with `javascript-obfuscator` (RC4 string array + hex identifiers + control-flow flattening) → encrypt obfuscated `background.js` with AES-256-GCM (`PBVAULT1` + 12-byte IV + ciphertext + 16-byte tag, random IV) into `assets/pbgecko_ext/bg.dat`; tiny loader `assets/pbgecko_ext/background.js` requests `pb_boot` over native port, `AssetVault.java` decrypts in memory, loader evaluates it under CSP `script-src 'self' 'unsafe-eval'`; key = SHA-256(cert SHA-256 + salt). APK has no plaintext background implementation. Signature: release cert `c35128116f2cfb553c5006c507ffd1ac010194e2df01b1dd4694017bfa8062eb`, v2+v3 verified, zipalign 16KB; lint 0 errors.
- **Honest limit:** this is encryption-at-rest plus obfuscation, not a commercial APK packer; the AES key derivation is in client DEX and the decrypted JS exists in memory/extension context at runtime. Not live-tested on Android 15/17 after v0.3.2 fix (v0.3.2 customer-confirmed openable on real Android 15/17).
- **v0.3.2 startup fix:** moved `applyImmersive()` after `setContentView()` and wrapped it + `addFlags()` in try/catch; customer confirmed the app opens on real Android 15/17.
- **Build 9 fix:** upgrade GeckoView `140.0.20250707120347` → `162.0.20261214154921` for Android 16/17 (16KB page support v144+, Android 17 MessageQueue fix v151+), `minSdk 26`, compileSdk 37.2, AGP 9.2.0, Gradle 9.4.1; ARM APK has all 15 libs per ABI matching the AAR, arm64 PT_LOAD align `0x4000`; lint 0 errors. Still not live-tested on Android 17+.
- **Build 8 fix:** defer `GeckoRuntime.create` until after license key, add crash report screen + uncaught handler (`pbgecko_crash`), wrap prefs loads (`EspSettings.load`, `GuardPolicyClient.loadCached`) to survive old/corrupt prefs; lint 0 errors.
- **Build 7 fix:** launch crash on Android 7.0/7.1 (API 24/25): guarded `setImportantForAutofill` (API 26) and replaced `java.util.Base64` (API 26) with `android.util.Base64` in `GuardPolicy.java`; added `POST_NOTIFICATIONS`; lint 0 errors.
- **Launcher:** label `YORUR5R5 PBMTH-v0.3.1 (MOBILE)` + adaptive/legacy icon `@mipmap/ic_launcher`
  (`gamepanel_logo` เป็นโลโก้)
- **Signing / packaging:** release keystore (secrets local, gitignored), v2+v3 verified by
  `apksigner verify`; release build เปิด `minifyEnabled true` + `shrinkResources true`; ไม่มี `Integrity.kt`
  หรือ `webview.bin` แบบ legacy แล้ว
- **Guard:** `background.js` ดัก stream `https://shootingpoint.xyz/bundle/pb-guard-*.js` ผ่าน
  `webRequest.filterResponseData`, ตรวจชื่อไฟล์ + SHA-256 กับ pin/policy
  (`pb-guard-hF8O43YM.js` / `aeddb0effbc994ee4cf5ee9c9acff8089fb5b2a4286887b4cadf68194eae73e2`),
  patch top-level แบบ digest-neutral, ไม่แตะ `pb.attest`; `GuardPolicyClient.java` ดึง signed
  policy จาก `/api/v1/guard-policy` (ECDSA P-256, cache `SharedPreferences`, refresh 5 นาที/resume/ปุ่ม),
  รายงาน `/api/v1/guard-report`; ไม่ตรง pin/policy -> ส่งไฟล์ต้นฉบับและ `guardPassed=false` (ฟีเจอร์รอ)
- **License:** `LicenseClient.java` เรียก `/api/v1/activate`, `/api/v1/heartbeat` ทุก 60 วิ;
  หน้าใส่คีย์ซ่อนข้อความ license server และบังคับกรอกใหม่ทุกครั้งที่เปิดแอป
- **ฟีเจอร์:** GeckoView WebExtension รัน `probeMain`/`aimStep`/`ctrlStep` ใน `MAIN` world ผ่าน
  `browser.scripting.executeScript`; native overlay `EspOverlayView.java`; AIM มีโหมดปุ่มยิงเกม
  (ค่าเริ่มต้น)/ปุ่ม AIM ค้าง + FIRE macro (`sequenceKeys(-104, ["Digit3","Digit1"])`) + TRIG +
  TURBO (reload/swap/no recoil/no spread); `ctrlStep` รายงาน `gameFire: !!gameFire || !!finalFire`
- **ตรวจแล้ว (static/synthetic):** build Release ทั้งสอง ABI, `node --check` + bun minify,
  `test_ctrl.js` / `test_fire_aim.js` / `test_probe.js`, `aapt dump badging`, ตรวจ `background.js`
  ภายใน APK, `apksigner verify` ผ่าน v2+v3
- **ยังไม่ได้ทดสอบ:** มือถือ/BlueStacks/ในแมตช์จริงหลัง build 6 (ผู้ใช้เทสเอง) — FIRE→AIM, ESP,
  guard patch, launcher icon/name ยังไม่ยืนยันสด
- **Source commit:** `0123374` (`origin/ios-v1.4.0-test`); APK อยู่ใน `dist/` local เท่านั้น (ไม่อยู่ใน git)

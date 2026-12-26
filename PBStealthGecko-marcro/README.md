# PBStealthGecko-marcro (rebuilt 2026-12-26)

ASSIST-only Android client: GeckoView + zero-payload WebExtension bridge + signed guard policy +
AC telemetry. The original module (`PBStealthGecko-marcro` v0.3.x/v0.4.1) is **not present in this
checkout**, so this tree was reconstructed from the contracts that still exist:

| Contract source | Used for |
|---|---|
| `serverlicens+discoard/payload-macro/src-readable/{background.js,content.js,manifest.json}` | the JS side of the bridge: message shapes, `connectNative("pbgecko")`, guard patch, `acStep` wire layer |
| `serverlicens+discoard/payload-macro/scripts/pack-ext.mjs` | AES-256-GCM envelope (`PBVAULT1`, CERT/SALT/AAD) → `AssetVault.java` |
| `docs/APK_HARDENING.md` §1, §14 | R8 / manifest / hwid / wipe / policy-client behaviour |
| `docs/GUARD_UPDATE_2026-12-25.md` §3 | platform key `android_macro`, prefix-agnostic guard file |
| `PBGeckoPlain/` | the author's GeckoView runtime/session/prompt/immersive patterns (same engine version) |
| `docs/IOS_ANTICHEAT_MODEL.md` | what the guard sees, so the Android wiring sends the same fields |

## Layout

```
app/src/main/java/com/yorur/pbstealthgecko/marcro/
  MainActivity.java        gate UI, GeckoView, fab buttons (hold/tap), panel, heartbeat, guard mismatch flow
  LicenseClient.java       activate / heartbeat / guard-report / ac-telemetry, hwid
  AssetVault.java          payload fetch + X-Payload-Sha256 fail-closed + PBVAULT1 decrypt + staging
  GuardPolicyClient.java   ECDSA P-256 policy, monotonic seq, prefix-agnostic file, gate/shield fields
  Bridge.java              JSON protocol both directions, queue-until-connected, ac_state sink
  PortDelegate.java        the GeckoView port adapter (see "Must verify")
  PortDelegatePorts.java   optional newer-API holder, referenced by reflection only
  SiteData.java            game-origin browser-id reset (pbweb.mac / pbweb_bid)
  Integrity.java           debuggable / debugger / TracerPid / root / maps scan
  Prefs.java               typed SharedPreferences
app/src/main/assets/pbgecko_ext/   staged by scripts/sync-ext-assets.mjs (manifest + content.js)
scripts/sync-ext-assets.mjs        copies payload-macro assets into the APK
```

## Must match (silent breakage if changed)

| Value | Where it must be equal |
|---|---|
| `Bridge.NATIVE_APP = "pbgecko"` | `NATIVE_APP` in `payload-macro/src-readable/background.js` |
| `BuildConfig.VAULT_CERT` / `VAULT_SALT` / `VAULT_AAD` | the same three constants in `scripts/pack-ext.mjs` |
| `BuildConfig.PAYLOAD_PLATFORM = "android_macro"` | accepted platform list in `worker.js` `POST /api/v1/payload` |
| `X509_PUBLIC_KEY_B64` in `GuardPolicyClient` | the ECDSA key the Fly watcher signs with (`scripts/guard-watch.mjs`) |
| `AssetVault.MAGIC = "PBVAULT1"`, IV 12, tag 16 | `pack-ext.mjs` packing order |
| message `type` strings | `applyGuardPolicy` / `applyCtrlConfig` / `onMessage` handlers in background.js |
| `GuardPolicyClient.DEFAULT_FILE`/`DEFAULT_SHA` | current live pin (`slotCore-*` + sha) — fallback only |

## Build

```powershell
# prerequisites on the build machine: JDK 17+, Android SDK 37, Gradle 9.x, network to
# dl.google.com / repo.maven.apache.org / maven.mozilla.org
cd PBStealthGecko-marcro
node scripts\sync-ext-assets.mjs
# local.properties: keystore.file / keystore.password / keystore.alias / keystore.keyPassword
gradle.bat assembleRelease                       # ARM only
gradle.bat assembleRelease -PuniversalTest       # + x86_64 for emulators
```

Verify after building:

```powershell
& "$env:ANDROID_HOME\build-tools\37.0.2\apksigner.bat" verify --print-certs app\build\outputs\apk\release\app-release.apk
& 'C:\Program Files\Git\usr\bin\grep.exe' -c "pb-guard-" app\build\outputs\apk\release\app-release.apk 2>$null   # expect 0 stale pins
Get-FileHash app\build\outputs\apk\release\app-release.apk -Algorithm SHA256
```

## Build status (2026-12-26)

`scripts/setup-build-env.ps1` + `scripts/build.ps1` were run on this machine (Temurin JDK 21.0.13+2,
Gradle 9.7.1, AGP 9.2.0, compileSdk `platforms;android-37.2`, build-tools 37.0.0, GeckoView
162.0.20261214154921):

- `assembleRelease` **BUILD SUCCESSFUL**, R8 minified, resources shrunk, lint-vital passed, signing v2+v3 (v1 off, minSdk 26)
- built 21:34 (marker fix) and 21:52 (XPI install fix); `dist/`:
  - `PBAssist-marcro-0.4.0-dev-key.apk` — 160.8 MB, arm64-v8a + armeabi-v7a, vc11,
    SHA-256 `9D0D4CC226C142D9BA6FCBA2CE77668B5515904AFCF52BEC98E14551BEBCFDA6` (21:34 build,
    predates the XPI install fix — rebuild before using it)
  - `PBAssist-marcro-0.4.0-emu.apk` — 239.5 MB, + x86_64 (`-PuniversalTest`), vc12, 21:52,
    SHA-256 `DD25FA727A3AD2088DE8EE6C88EC6FEEE37F991BC356A9B7BB47F1542FDB13D8`
  - `PBAssist-marcro-0.4.0-emu-debug.apk` — 262 MB, debuggable (keeps `android.util.Log`), 21:52,
    SHA-256 `63B5A485A4B8031BA23D835562C4B51D47BEA04889C7F05986AA23E4C36EE044`
  - dev keystore `CN=PB Assist Dev`, cert SHA-256 `db9dda47…872c`; replace with the real key
    before release
- **extension install fix (21:45)**: the first emu test reached `install()` and surfaced
  `InstallException`. Two causes: (1) `AssetVault.stage` only wrote `background.js` into
  `filesDir/pbext` — `manifest.json` and `content.js` (shipped in APK assets) were never copied
  there; (2) GeckoView `install(file://…)` -> `AddonManager.getInstallForURL` ->
  `LocalAddonInstall.loadManifest` reads a **zip archive**, so a directory URI cannot work.
  Now `AssetVault.stage` copies `assets/pbgecko_ext/{manifest.json,content.js}`, writes
  `background.js`, zips the three into `filesDir/pbext.xpi` and returns that file;
  `MainActivity` calls `wec.install("file://…/pbext.xpi", id)`, and the error path now logs and
  displays the `InstallException.code` (ErrorCodes: -2 network, -3 hash, -4 corrupt, -5 file
  access, -6 signedstate required, -9 incorrect id, -12 incompatible …). The runtime pref file
  also sets `xpinstall.signatures.required: false` — GeckoView's `geckoview-prefs.js` defaults
  it to true, but this AAR is built with `MOZ_REQUIRE_SIGNING=false` (checked in
  `modules/AppConstants.sys.mjs`) so the pref is honoured and an unsigned XPI installs.
- **platform hint**: `guard_policy.platform` now sends `"android"` (the payload's
  `applyAcPolicy` vocabulary) instead of `android_macro`, which the payload silently ignored.
- **marker-check bug (fixed 21:30)**: `AssetVault.loadFromRemote` gated the decrypted runtime on
  `plain.contains("function ctrlStep") || plain.contains("function probeMain")`. pack-ext runs
  `javascript-obfuscator --rename-globals`, so those identifiers are hex-renamed in every
  shipped payload and the gate rejected everything with "ระบบไม่ครบองค์ประกอบ" on device. The
  gate now matches literals that survive obfuscation (`--string-array false`): `"pbgecko"`,
  `"guard_policy"`, `"ctrl_config"` — verified against both the live 12-25 payload and the
  new local pack (`artifacts/tmp/vault-marker-check.mjs`).
- manifest now requests `browsingData` and background.js handles `browsing_data_clear`
  (`browser.browsingData.remove({hostnames}, {cookies, indexedDB, localStorage, serviceWorkers,
  cacheStorage})` → status `site_data_cleared` / `site_data_clear_failed` / `_unsupported`).
  The payload currently live in KV predates this handler and ignores the message.
- `aapt2 dump badging`: package `com.yorur.pbstealthgecko.marcro` v0.4.0 (vc11), minSdk 26,
  targetSdk 35, **no `application-debuggable`**, label "PB Assist", permissions
  INTERNET + ACCESS_NETWORK_STATE (+ GeckoView's WAKE_LOCK / MODIFY_AUDIO_SETTINGS)
- assets contain only `pbgecko_ext/manifest.json` + `content.js` — **no`background.js`**
  (zero-payload holds), and no `pb-guard-*` / `slotCore-*` filename strings in the asset table
- dex still carries the soft strings `PBS_BRIDGE` and the fallback pin `slotCore-BR0xPf0R.js`
  (log tag + default policy constant). Randomise them before a public release if the
  Admin PC Checker-style forensic scan matters to you.
- API corrections proven by the compiler: `MessageDelegate` is an **interface**
  (`onConnect(Port)`, `onMessage(String,Object,MessageSender)`), `Port.postMessage` takes
  **only `org.json.JSONObject`**, there is **no** `runtime.registerWebExtension` /
  `Builder.webExtensions()` in 162 — use `getWebExtensionController().install(uri, id)` and
  `extensionsWebAPIEnabled(true)`; `LoadRequest.uri` is a **String**; `ContentDelegate` has no
  `onTitle`; `GeckoWebStorage` is gone, per-origin clearing goes through
  `StorageController.clearDataFromBaseDomain` (hidden in 162 → extension `browsingData` route).
- **Still unverified on device**: whether `install("file://…/pbext/", id)` is accepted for an
  unpacked local directory in a *release* (non-debuggable) build. If logcat shows
  `extension install failed`, the fallbacks are (a) `installBuiltIn("resource://android/assets/…")`
  which needs the runtime inside assets, or (b) zip the folder into an unsigned `.xpi` and install
  that. Test with a debug build first (`assembleDebug`) where temporary installs are allowed.

## Must verify against the GeckoView AAR you build with

The port surface moved between GeckoView releases. These four calls are the only parts written
from API memory rather than from code in this repo, and each fails **loudly**:

1. `WebExtension.MessageBuilder().setName(...).setDelegate(...).setNative(boolean)` — `setNative` is
   invoked reflectively (`MainActivity.registerExtension`), so a missing method only logs
   `MessageBuilder.setNative unavailable`.
2. `WebExtension.Builder().setMessageBuilder(String name, MessageBuilder)` — direct call; compile
   error if the signature differs in your AAR (fix here, not elsewhere).
3. `WebExtension.MessageDelegate` callback names (`onConnect(session, port)` / `onPortMessage`) —
   written without `@Override`, so a rename shows up as **"port connected" never appearing in
   logcat** instead of a build failure. If that happens, implement `GeckoRuntime.PortsDelegate`
   in `PortDelegatePorts.of()` (reflection hook already in place) and call `bridge.setPort(port)`.
4. `GeckoRuntimeSettings.Builder.webExtensions(true)` — if your AAR puts this on
   `GeckoSessionSettings` instead, move the call into `createSession()`.
5. `GeckoRuntime.getWebStorage().clear()` — wrapped in try/catch (`SiteData`); if it is unavailable,
   the browser-id reset must move to a profile-directory wipe before `GeckoRuntime.create`.

Runtime smoke check after install: logcat filter `PBS` should show
`payload ok <n>B sha=…` → `extension registered` → `port connected` → `bridge status guard_patched`
→ `ac_state {...}`. No `port connected` = item 1–3 above.

## Publish (NOT run — deliberate)

```powershell
# only after your own device test passes
node serverlicens+discoard\payload-macro\scripts\pack-ext.mjs
npx wrangler kv key put "payload:android_macro:latest" --path serverlicens+discoard\payload-macro\dist\bg.dat --binding EMERGENCY_KV --remote
```

## Honest limits

- Never compiled or installed: this tree has no JDK/Android SDK on the machine that wrote it.
- `X-Payload-Sha256` is fail-closed here; `allowPayloadShaMissing` (default false) exists for the
  window where a deployed worker predates that header.
- Android keeps the guard-patch channel (`filterResponseData`), because on Gecko the patched
  bundle keeps a **same-origin `/bundle/*.js` frame URL**, which the guard's own classifier accepts
  — the opposite of the iOS `blob:` situation. See `docs/APK_ANTICHEAT_MODEL.md`.
- The wire layer ships in `observe` mode; nothing is dropped until the signed policy says
  `shield_mode: "shield"` (worker `/api/admin/ac-config`).
- Server-side behavioural detection and the P2P host worker are out of scope, same as iOS.
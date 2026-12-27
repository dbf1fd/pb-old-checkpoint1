# PBStealthLiteMouse (PBMB THAILAND MOUSE v1.1.3)

Separate Android build of PBStealthLite for players using an external mouse/keyboard
(phone/tablet with OTG mouse or DeX-style setup). Same license backend, guard policy,
wire shield, V3 device profile and native ESP/AIM overlay as PBStealthLite, but:

- applicationId `com.yorur.pbstealthlite.mouse` (can coexist with `com.yorur.pbstealthlite`)
- label `PBMB THAILAND MOUSE v1.1.3`, versionName `1.1.3`, versionCode `999` (in-app OTA
  update disabled by design because the shared `android-fulloption` update manifest targets
  the touch APK package)
- native boot identity adds `mouseMode: true` -> payload `mobileBypassRuntime(P, mouseMode)`
  sets `?touch=0` (desktop controls like PC-BYPASSMOBILE) instead of `?touch=1`
- payload exposes the game's own native pointer bridge (`window.webkit.messageHandlers.pbPointer`)
  with the same virtual pointer-lock path used by the official app / iOS build:
  `physicalInput` installs its own `requestPointerLock` / `pointerLockElement` overrides and
  `window.__pbIosIn`; no page prototypes or game files are modified by our code.

## Mouse/keyboard bridge flow

1. Game calls `requestPointerLock()` -> its virtual pointer layer posts `lock` to the fake
   `pbPointer` handler -> page `window.postMessage("__pbptr_out:lock")`.
2. `assets/pbgecko_ext/content.js` (all frames) relays the message over a persistent
   `browser.runtime.connect({name:"pb-pointer"})` port to the payload background.
3. Payload background forwards `{"type":"pointer","op":"lock"}` to native via the
   `pbgecko` native port -> `MainActivity` calls `geckoView.requestPointerCapture()` and
   hides the pointer icon (`PointerIcon.TYPE_NULL`).
4. Native capture poll sends `l,1` (or `l,0` on timeout/release) plus captured
   `m,dx,dy` (Choreographer-batched relative moves), `b,<0..4>,<1|0>` buttons and
   `w,<-1|1>` wheel back through Bridge -> payload -> content -> page
   `window.__pbIosIn([...])` -> game virtual input.
5. ESC (or window focus loss / Activity pause) releases pointer capture and sends `l,0`.

## Build

```powershell
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthLiteMouse
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
$gradle='C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat'

# Emulator / BlueStacks (x86_64 + ARM)
& $gradle assembleRelease -PuniversalTest
Copy-Item app\build\outputs\apk\release\app-release.apk dist\PBMB-THAILAND-MOUSE-v1.1.3-emu.apk -Force

# Real Android phones (ARM)
& $gradle assembleRelease
Copy-Item app\build\outputs\apk\release\app-release.apk dist\PBMB-THAILAND-MOUSE-v1.1.3-android.apk -Force
```

## Builds (2026-12-27)

| Artifact | Target | ABIs | versionCode | Size (B) | SHA-256 |
|---|---|---|---:|---:|---|
| `dist/PBMB-THAILAND-MOUSE-v1.1.3-android.apk` | Real Android phones | `arm64-v8a`, `armeabi-v7a` | 999 | 173,132,352 | `adae5f73d1eba12a1019cf95ce1a6e6b76344f09ae6711bc557863f9406ba74b` |
| `dist/PBMB-THAILAND-MOUSE-v1.1.3-emu.apk` | BlueStacks / emulator | `arm64-v8a`, `armeabi-v7a`, `x86_64` | 999 | 255,726,659 | `c29cb86729c45ee8c3f8150f6c5d4ae59ff4765f4382af045a44c57f88c3885b` |

- Package `com.yorur.pbstealthlite.mouse`, versionName `1.1.3`, label `PBMB THAILAND MOUSE v1.1.3`, signed v2+v3 (same PB release keystore).
- APK extension assets verified: `content.js` 4,002 B SHA-256 `275cefc347f47d52919fe33dba18d3f8c706fdd112351c69898f4d24ad0a55f5`, `manifest.json` 751 B SHA-256 `8b5d5fab02d517a7b4d7a593d57028c555766136bad1575e5f1d1d0368571b90` (`all_frames:true`).
- Shared payload live: `payload:android-fulloption:latest` 157,790 B SHA-256 `09ac4a2abef3db429bb7f0ed7a05e8ca45c4201e427e782709529275881ad22a` (KV read-back match). Touch APK path unchanged (`mouseMode` absent -> `touch=1`, no pointer bridge).
- `PBStealthLiteMouse\dist` holds the two client APKs only; the executable payload is the shared KV object above (downloaded and decrypted at app launch, not bundled in the APK).

## Notes / limits

- License key is per app data: installing the mouse build separately requires entering the
  same license key once; HWID uses Android ID + manufacturer + model so it matches the touch
  install on the same device.
- The shared payload stays `platform=android-fulloption`; KV update affects both APKs but the
  `mouseMode` branch keeps the normal touch APK on `touch=1` and does not install the fake
  pointer bridge when the flag is absent.
- Not verified on a physical device in this workspace. Test on device: lock on match entry,
  cursor hidden, mouse look/fire/ADS/weapon switch, ESC unlock, keyboard movement/chat,
  popup/panel toggle.

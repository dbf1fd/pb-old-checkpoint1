# PBGeckoPlain

Minimal plain GeckoView Firefox browser for testing `https://shootingpoint.xyz/` with no license, no guard, no WebExtension, no payload, no overlay, no FPS unlock, no patching.

- Package: `com.yorur.pbgeckoplain` (separate from `com.yorur.pbstealthpro`, so fresh app data / fresh browser id).
- URL opened directly on launch: `https://shootingpoint.xyz/`.
- UI: GeckoView fullscreen landscape; native alert dialog for `<select>`; target=_blank/Discord links load in the same session.
- Runtime prefs: sensors enabled for game gyro, x86 software WebRender fallback for emulators; remote debugging and console output off.
- No `assets/pbgecko_ext`, no `slotCore` references in DEX.

Build (JDK 21, Gradle 9.7.1):

```powershell
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBGeckoPlain
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
& 'C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat' assembleRelease
& 'C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat' assembleRelease -PuniversalTest
```

Artifacts (signed with PBStealthGecko release keystore):

- `dist/PBGeckoPlain-v0.1.0.apk`: 172,776,828 B, SHA-256 `96af61ddf521f050ee1ea2bb9d922c0da447371ac609de24096b1a2d27e5a0ca` (ARM vc1)
- `dist/PBGeckoPlain-v0.1.0-emu.apk`: 255,373,743 B, SHA-256 `af2ca6d74b2db369c4dafc9e7245311d0b022e16c210402444171a48feac70f6` (ARM+x86_64 emu vc2)
- Signature v2+v3 verified; zipalign `-P 16` verified.
- Not device-tested (no adb device).

# ROGMacroGecko (Android GeckoView macro browser)

## 2026-12-31 - macro flavor (no aiaim) login/playability fix

- **Flavor**: `macro` (package `com.yorur.rogmacrogecko`, versionName `1.0.0`, versionCode `1`); the `aiaim` flavor is separate (`applicationIdSuffix .aiaim`).
- **Problem**: ShootingPoint `/api/login` and `wss://shootingpoint.xyz/tcp` reject Gecko/Firefox UA with `403 unofficial app`. Native `setUserAgentOverride(Chrome)` breaks Cloudflare Turnstile.
- **Fix**: built-in WebExtension `app/src/main/assets/pbgecko_ext/` (`manifest.json` + `background.js`) rewrites `User-Agent` to Chrome only for `shootingpoint.xyz` / `*.shootingpoint.xyz` requests (HTTP/WSS), leaving documents/Turnstile on native Gecko UA. `MainActivity.installUaBridgeThenLoad()` installs the extension before loading `GAME_URL`.
- **Build**: `ROGMacroGecko/dist/ROGMacroGecko_MACRO-v1.0.0.apk` - 263,404,622 B, SHA-256 `49de3c23232e09c4cd757605a3d42c596f2e89cb797a466eaa3c2d6d4ea273ef`; R2 `pb-launchers/downloads/YORUR5R5-ShootingPoint-Macro-v1.0.0.apk` (read-back verified).
- **Build commands**:
  - `gradle assembleMacroRelease` (macro/no-aiaim) or `gradle assembleAiaimRelease` (aiaim flavor)
  - JDK 25 + Gradle 9.4.1; compileSdk 37.2.

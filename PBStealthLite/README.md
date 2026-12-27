# PBStealthLite (PBMB THAILAND v1.1.1)

Android GeckoView 162 host for the Shooting Point remote payload (`android-fulloption`).
The APK contains only the WebExtension loader; the actual payload is fetched encrypted
(`pbfo1`) from the license worker and decrypted in RAM.

## Components

- `app/src/main/java/com/yorur/pbstealthlite/` - GeckoView host, license gate, remote payload vault (`PayloadVault`), guard policy, update manager, native ESP overlay, macros, HUD.
- `app/src/main/assets/pb_ui/license.html` - iOS-style key gate + admin announcement / maintenance / update UI.
- `app/src/main/assets/pbgecko_ext/background.js` - 1,816 B zero-payload loader (`pb_boot` -> `eval`, native port `pbgecko`).
- `app/src/main/assets/pbgecko_ext/manifest.json` - MV2 built-in extension permissions (`nativeMessaging`, `webRequest`, `webRequestBlocking`, `scripting`, `browsingData`).
- Remote payload source: `serverlicens+discoard/payload-android-fulloption/` (separate server repo). Source of truth: `src-readable/background.js`; pack with `node scripts/pack-ext.mjs` -> `dist/bg.js`; upload to KV `payload:android-fulloption:latest`.

## Builds (2026-12-27)

| Artifact | Target | ABIs | versionCode | Size (B) | SHA-256 |
|---|---|---|---|---:|---|
| `dist/PBMB-THAILAND-v1.1.1-emu.apk` | BlueStacks / emulator | `arm64-v8a`, `armeabi-v7a`, `x86_64` | 4 | 255,720,471 | `3c4c97b7c312055c864f2510068a00bd5bb825f12c68ccf6cac59aea5012e0be` |
| `dist/PBMB-THAILAND-v1.1.1-android.apk` | Real Android phones (customers) | `arm64-v8a`, `armeabi-v7a` | 3 | 173,126,160 | `59e8985957cf7cadd3e7c9e4c0a2fda09c88d062a5671c74c39440c8051d1fb5` |

Both: `com.yorur.pbstealthlite`, versionName `1.1.1`, label `PBMB THAILAND v1.1.1`,
minSdk 26, targetSdk 35, compileSdk 37.2, signed v2+v3 with the PB release keystore,
zero-payload loader `assets/pbgecko_ext/background.js` = 1,816 B.
`PBStealthLite-v0.1.0-emu-gecko.apk` is a copy of the emu APK.

Both builds use the same applicationId/signing key: they cannot coexist on one device.
If a device already has the emu build (versionCode 4), uninstall it before installing the
customer Android build (versionCode 3).

### Build commands

```powershell
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthLite
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
$gradle='C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-9.7.1-bin\1w1c7tv4s851m17nbqdsro2tv\gradle-9.7.1\bin\gradle.bat'

# Emulator / BlueStacks (x86_64 + ARM)
& $gradle assembleRelease -PuniversalTest
Copy-Item app\build\outputs\apk\release\app-release.apk dist\PBMB-THAILAND-v1.1.1-emu.apk -Force

# Customer real Android (ARM only)
& $gradle assembleRelease
Copy-Item app\build\outputs\apk\release\app-release.apk dist\PBMB-THAILAND-v1.1.1-android.apk -Force
```

## Remote payload V3 (KV live)

- `dist/bg.js`: 151,242 B, SHA-256 `9aca970e89bc87c3c485b8fa65101a72df2bc9215001e70317f6781da5130e75`.
- KV binding `EMERGENCY_KV`, key `payload:android-fulloption:latest` (uploaded and read-back hash verified).
- `dist/content.js`: 1,823 B, SHA-256 `9c7c05de53c05fcabeba607aaffa37962279ce994aeb375639bad786bbaa4584`.

```powershell
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\serverlicens+discoard\payload-android-fulloption
node scripts\pack-ext.mjs
cd ..\license-server\live-download
npx --no-install wrangler kv key put --binding EMERGENCY_KV "payload:android-fulloption:latest" `
  --path ..\..\payload-android-fulloption\dist\bg.js --remote
```

## Device profile system (V3)

One profile is selected once per HWID / installation and drives every layer
(page bypass, 9003 perf, 9096 fingerprint, 9030 device) so fields stay coherent.

- **38 global/international profiles, 10 brands, total weight 102**:
  - Samsung 32 (31.4%): SM-S918B, SM-S916B, SM-S911B, SM-S928B, SM-S938B, SM-S921B, SM-S926B, SM-A566B, SM-A556B.
  - Xiaomi/Redmi/POCO 24 (23.5%): 2211133G, 23127PN0CG, 2405CPX3DG, 24129PN74G, 2306EPN60G, 2407FPN8EG, 2312DRA50G, 24069PC21G, 2311DRK48G.
  - OPPO 13 (12.7%): CPH2651, CPH2659, CPH2629, CPH2625.
  - vivo 12 (11.8%): V2308, V2415, V2348.
  - realme 12 (11.8%): RMX5011, RMX3851, RMX3840, RMX3921.
  - Small brands 9 (8.8%): Google Pixel 7 / 8 / 8 Pro (3), OnePlus CPH2449 / CPH2581 / CPH2649 (3), ASUS AI2401 (1), Nothing A065 (1), nubia NX769J (1).
  - Removed CN-only models: 23117RK66C (Redmi K70 Pro), V2307A/V2408A (iQOO 12/13), PHZ110 (Find X7), PGFM10 (Find X6), RMX3888 (GT5 Pro), V2241A (vivo X90); replaced CN codes with global/international variants (vivo X100 V2308, X200 V2415, etc.).
- **Tiers** (weight 53 flagship / 27 upper-mid / 22 mid):
  - `tier 3` flagship: Snapdragon 8 Gen 1/2/3/Elite, Dimensity 9000/9200/9300/9400, Exynos 2200/2400, Tensor G2/G3/G4, or WebGL/SoC fallback for real ARM.
  - `tier 2` upper-mid: SM86xx/SM74xx/SM75xx/SM76xx class (8s Gen 3, 7s Gen 2, 7 Gen 3, 7+ Gen 3), Dimensity 7200–8300, Exynos 1580 (Galaxy A56).
  - `tier 1` mid: Exynos 1480 (A55), SM61xx/62xx/63xx, older/weaker Dimensity, or low cores/RAM fallback. Note: the SoC classifier maps 7s Gen 2 (SM7435) to tier 2 for selection; the catalog also contains 7s Gen 2 profiles in tier 1 (Redmi Note 13 Pro 5G, realme 12 Pro+/13 Pro+).
- **Real-hardware matching (point 4):**
  - x86 emulator (BlueStacks / universalTest): never gets a flagship profile. `cores <= 4` or `memMb < 4096` -> tier 1; otherwise tier 2.
  - Real ARM: native SoC identifiers (`Build.SOC_MODEL`, hardware/board) classify tier first; WebGL renderer is fallback; unknown/weak -> upper-mid or mid.
  - `9003` fps/fps_low capped at profile `hz` (90/120/144).
- **HWID determinism (point 3):**
  - `MainActivity.buildBootCodeWithIdentity()` injects `globalThis.__pbBootIdentity = { hwid, emulator, abi, soc, hardware, board, manufacturer, model, sdk, cores, memMb, profileId? }` before payload eval (preserving the `"use strict";` directive).
  - Selection is deterministic: `hash32(hwid + "|pb-device|v3|" + tier)` -> weighted pick in tier pool.
  - The selected `profileId` is reported to native via status `mobile_bypass_injected` and saved in `SharedPreferences("pb_boot_identity")` bound to the current HWID. Next boot injects `profileId`; native `profileId` wins even if extension storage was cleared.
  - Local cache: `localStorage["pbDeviceProfileV3"]` stores `{version:3, seedTag, tier, source, profile}`; saved profile for the same seed is kept even if tier probing drifts.
  - Clearing localStorage keeps the same model via native `profileId`; clearing app data keeps the same model via deterministic HWID (same catalog/weights); changing HWID selects a new profile.
  - Old APK without boot identity falls back to `localStorage["pbDeviceSeedV1"]` installation seed; clearing storage then changes the model, so install the new APK for the full HWID guarantee.
- **Coherence per profile:**
  - UA: Android 14/15/16 + model + `Chrome/159.0.0.0 Mobile Safari/537.36`.
  - UA-CH: `br = Chromium 159|Google Chrome 159|Not_A Brand 24`, full version `159.0.8154.113`, `cp=Android`, `cpv=<android>.0.0`, `cm=model`, `ca=arm`, `cb=64`, `cw=false`.
  - GPU: ANGLE renderer matched to SoC (Adreno 710/720/730/735/740/750/830, Mali-G610/G615/G710/G715/G720/G925-Immortalis, Xclipse 530/540/940).
  - Screen: CSS `sw/sh` + `dpr` + `res = round(sw*dpr) x round(sh*dpr)` (portrait phone presets matched to real device resolutions).
  - Touch/CPU/RAM/Hz: `tp` 5/10, `hc` 8/9/10 (Pixel 8 = 9, Exynos 2400 = 10), `dm=8`, `hz` 90/120/144.
  - Wire shield also normalizes `eng=chromium`, `pl=0`, `bb=177` (Chrome + widevine + h264 + widevineAsked), `md=a0o1v0`, `ow/oh=0`, `c2` hash from `bid`; page runtime defines `navigator.userAgentData`, `plugins/mimeTypes` empty, `pdfViewerEnabled=false`, `vendor=Google Inc.`, `productSub=20030107`, `webdriver=false`, clears Gecko `oscpu/buildID`, matchMedia coarse/hover, trusted pointerType/keyCode overrides.

## Runtime chain

1. `MainActivity` shows the license gate; activation -> `PayloadVault.loadFromRemote()` -> `pbfo1` decrypt in RAM.
2. Built-in extension loader connects native port `pbgecko`, requests `pb_boot`, receives `buildBootCodeWithIdentity()` wrapper + payload code.
3. Payload selects/loads profile V3, intercepts `pb-base-*.js`, prepends `fpsBoot + mobileBypassRuntime` and appends `wireShieldRuntime` (profile JSON embedded), patches guard via signed policy, then drives ESP/AIM.
4. `acStep` fallback sanitizes 9003/9096/9030 and drops non-`guard-beat` 9007; guard beat/attest pass through.

## Verification (latest build)

- `node --check` payload source + dist: PASS.
- Source + obfuscated-dist VM tests: 38 unique/coherent profiles, brand/tier weight distribution, same-HWID deterministic after cleared storage, native `profileId` priority, legacy fallback, 12 tier-mapping cases, bypass/wire/acStep runtime: PASS.
- `gradle assembleRelease -PuniversalTest` and `gradle assembleRelease`: BUILD SUCCESSFUL.
- `apksigner verify`: v2 + v3 signed on both APKs; `aapt2 dump badging`: package/label/version/ABIs confirmed.
- KV read-back: 151,242 B, SHA-256 `9aca970e...` matches uploaded `dist/bg.js`.
- Not runtime-tested on emulator/device in this round (operator tests on device).

## Known limitations / risks

- GeckoView engine/TLS/HTTP2/HTTP headers remain Gecko (not Chromium), and IP/ASIC/performance/behavior are still visible; profile spoofing reduces cluster/contradiction but is not invisibility.
- Server-side scoring/ban threshold is not present in the client dump; cannot be proven.
- BlueStacks/x86 is intentionally capped at upper-mid (tier 2) or mid (tier 1); no automatic flagship override for strong PC hosts.
- `profileId` native persistence requires installing the new APK; old APK only has install-seed fallback.
- Profile catalog/weights are fixed for V3; changing catalog order/weights later can alter deterministic mapping for cleared-storage+HWID-only cases unless `profileId` cache is retained.

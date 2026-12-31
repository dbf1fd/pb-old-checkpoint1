# PBStealthGecko-marcro — guard stuck "Shield: กำลังตรวจสอบ..." + ban triage — solo — 2026-12-27 01:45
## STATUS
DONE (0.5.1 built/signed, payload uploaded; ban cause not provable from server logs alone — user must retest with fresh key/account)
## ROOT CAUSE
- Server D1 (`audit_logs`): 01:00–01:02 Thai, key sixsix, app `PBStealthGecko-marcro 0.5.0-emu` (hwid 2150d7d1) and `0.5.0` (hwid aef8d7bf) activated and fetched `payload:android_macro:latest` sha 9781e44c…; no `ac_incidents` rows for android (acTick is gated on `guardPassed`), so the guard was never patched.
- `payload-macro/src-readable/background.js` fallback pin was `slotCore-BR0xPf0R.js` while the live guard is `slotCore-Dfz5RCQz.js` (`bee1a400…9143`, policy seq 1798265268971, sig verified with the APK pubkey). If the guard request beat `guard_policy`, `onBeforeRequest` matched nothing and stayed silent → badge stuck at "Shield: กำลังตรวจสอบ...".
- `SiteData` fired the wipe async right before `loadUri` → race could reuse the old `pbweb_bid` (browser-evade, the v0.4.1 ban rule).
- For reference: same key on iOS 1.8.6 at 00:53 logged 2× `guard_unpatched` on the new guard (iOS build also not patched).
## CHANGES
- serverlicens+discoard/payload-macro/src-readable/background.js — pin = slotCore-Dfz5RCQz.js / bee1a400…; guard-shaped intercept + guard_unverified report
- serverlicens+discoard/payload-macro/README.md — payload hash + notes
- PBStealthGecko-marcro/.../SiteData.java — public StorageController API, returns GeckoResult
- PBStealthGecko-marcro/.../MainActivity.java — loadGameAfterWipe wait, badge failure statuses, policy-updated status
- PBStealthGecko-marcro/app/build.gradle — 0.5.1 (vc15 ARM / vc16 emu)
- PBStealthGecko-marcro/README.md — 0.5.1 section
## BUILD / VERIFY
- payload dist/bg.dat 104,748 B sha 02364E8E959E7D8131F312471F9567B817FE4626ECBBA1488101663E88E1EC69 → KV payload:android_macro:latest put ok
- APK ARM 168,611,924 B sha DC5C22EFAC4B1975B8165A52480916B9946D65FB31E17139AEBF0853A2D55631
- APK emu 251,206,223 B sha 9931F21B3CE5361E3E465A51FA3575AD747F881D9D850E7B00FFB8E9C5A39530
- build successful both variants; apksigner v2+v3 ok; not device-tested
## COMMITS
none (working tree)
## TEST NOTES
- Retest on a real ARM device only (no emulator build), fresh key + fresh game account, different IP from the banned tests. Uninstall old app / clear data first.
- logcat filter: `PBS`, `PBS_BRIDGE`, `PBS_GUARD` — expect `policy active … slotCore-Dfz5RCQz.js`, `payload ok`, `extension installed`, `bridge status guard_patched`, badge "Shield: Active".
- If badge shows `Shield: guard_pattern_missing` / `guard_unverified` after retest, send logcat.
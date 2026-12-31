# PBStealthGecko-marcro — guard auto wiring — solo — 2026-12-27 02:30
## STATUS
DONE (0.5.2 built + payload uploaded; needs one device run)
## ROOT CAUSE
- 0.5.1 still stuck on "Shield: กำลังตรวจสอบ..." (badge never reached guard_patched). Client only knew the guard from the native guard_policy push + baked pin; it did not follow the guard auto output itself.
- Payload now reads /api/v1/guard-policy itself (startup, page_ready, mismatch), monotonic seq, patches newly rotated guard in place when bytes match policy sha.
## CHANGES
- serverlicens+discoard/payload-macro/src-readable/background.js — fetchGuardPolicy, seq guard, guard-shaped recheck/patch
- serverlicens+discoard/payload-macro/src-readable/manifest.json — worker origin permission
- PBStealthGecko-marcro/.../LicenseClient.java — reportAcEvent (diag kind)
- PBStealthGecko-marcro/.../MainActivity.java — seq in guard_policy, policy refresh on page start, diag rows for every stage
- PBStealthGecko-marcro/app/build.gradle — 0.5.2 (vc17/18)
- README.md, payload-macro/README.md — updated
## BUILD / VERIFY
- payload dist/bg.dat 106,404 B sha D5DD58A5BFF364227300B9B35E210B4BD4D6288402E7AF6296BB0B8A0377471E → KV ok; ac-wire-test 17/17
- APK ARM 168,613,572 B sha 07371C45CBF9720F79DE5D7AE42F6ABCF931B091909B42F059C2E92F0F238F7B
- APK emu 251,207,887 B sha 7C9F65F4235102B8B943CF35E7F77798474446F83FC3016C25D9B5C5CE1F583D
## COMMITS
none
## TEST NOTES
- Install 0.5.2 ARM on real device; after entering key + game, check badge; also D1 ac_incidents mode='diag' shows stage events (diag_policy_ok, diag_ext_installed, diag_bridge_connected, diag_page_ready, diag_guard_patched / diag_guard_unverified / diag_webrequest_unavailable ...).
END

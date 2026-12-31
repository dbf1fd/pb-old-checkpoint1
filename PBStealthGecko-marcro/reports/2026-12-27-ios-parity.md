# PBStealthGecko-marcro — PBStealthIOS parity (systems + UX/UI) — solo — 2026-12-27 01:15
## STATUS
DONE (built + signed; not device-tested)
## FINDINGS
- The 2026-12-26 rebuild was ASSIST-only with a 5-row panel; PBStealthIOS has 7 tabs
  (ESP/AIM/TURBO/ASSIST/DISPLAY/BUTTONS/INFO), ESP/AIM/TURBO payload channels, edit bar,
  numeric slider input, NORECOIL profiles, Discord OAuth overlay, ChoicePrompt, FPS unlock.
- payload-macro/src-readable/background.js still carried probeMain/aimStep/applyAimConfig/applyPollConfig
  and ctrlStep turbo logic, but the port message router ignored aim_config/poll_config and
  applyCtrlConfig forced turboOn/aimFireOn false (+ zeroed turbo fields).
## CHANGES
- PBStealthGecko-marcro/app/src/main/java/com/yorur/pbstealthgecko/marcro/MainActivity.java — rewritten: iOS-style gate, gear pill, edit bar, shield badge, ESP/AIM/TURBO/ASSIST/DISPLAY/BUTTONS/INFO wiring, Discord OAuth overlay, ChoicePrompt, crash report, FPS unlock, clean-all, scroll passthrough
- PanelView.java — new: 7-tab dark-vibrancy dashboard (rows: check/slider+numeric dialog/chips/dropdown/action/info/colour swatches, NORECOIL profiles, BodyMap)
- EspOverlayView.java — new: crosshair + ESP (box/16-bone/HP/name+dist/team colour) + FOV circle, background frame parse
- FloatingControlView.java — new: circular hold buttons, edit drag, scroll passthrough
- BodyMapView.java, ColorPicker.java, I18n.java — new helpers
- Prefs.java — added getSet/setSet/getCsv for aimExclude
- app/build.gradle — version 0.5.0 (vc13 ARM / vc14 emu) + header comment
- README.md — 2026-12-27 parity section + build status
- serverlicens+discoard/payload-macro/src-readable/background.js — route aim_config/poll_config; applyCtrlConfig accepts turboOn/aimFireOn/turboReload/turboSwitch/noRecoil/noSpread/levels
- serverlicens+discoard/payload-macro/README.md — contract + payload hashes updated
## BUILD / VERIFY
- payload: node scripts/pack-ext.mjs → dist/bg.dat 104,637 B SHA-256 9781E44C99E78CFF9F81B51B37ABEC952EF8CB31DB4400E76AE1F72BE8BAD816; KV put payload:android_macro:latest ok (key list confirmed)
- Android: assembleRelease (v0.5.0 vc13) + assembleRelease -PuniversalTest (v0.5.0-emu vc14) BUILD SUCCESSFUL; apksigner v2+v3 verified
  - dist/PBAssist-marcro-0.5.0-dev-key.apk 168,610,784 B SHA-256 B325ADAF306C705F97F641E14824215BECB85CAE16162500E5E7926A634468FF
  - dist/PBAssist-marcro-0.5.0-emu.apk 251,205,119 B SHA-256 A3DC9D166772B6F7B255E887CE9524FE43172C4D80C47CF5034007B6AE732EC7
- dev keystore created at %LOCALAPPDATA%\pbdev\keys\pbmarcro-dev.jks (CN=PB Assist Dev, cert SHA-256 fb084e02…7f99)
## COMMITS
none (working tree only)
## TEST NOTES
- Install PBAssist-marcro-0.5.0-dev-key.apk (ARM) or -emu.apk (x86_64); entering a valid key should pull the new android_macro payload (bg.dat 104,637 B).
- logcat PBS: expect guard_patched then periodic ac_state; PBS_FPS unlock target; PBS_SELECT on game <select>.
- Verify on device: ESP boxes/bones/HP/names, AIM hold/always, TURBO toggles, ASSIST FIRE/Q-SCOPE/NORECOIL/TRIG + profiles, numeric slider dialog, edit bar drag/size/opacity, allowScrollWhileAssist drag, crosshair, FOV circle, DISCORD overlay callback, clean-all reload.
- Known unverified: payload aim/ESP/TURBO re-enabled code was not live-tested on a device; if frames don't arrive check POLL_MS/guardPassed path in logcat.
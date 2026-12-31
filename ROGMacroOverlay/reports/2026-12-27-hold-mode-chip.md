# ROGMacroOverlay — hold mode chip (กดค้าง) — solo — 2026-12-27 19:11
## STATUS
DONE (debug 1.2.0 built; screen-hold verified on emulator shows Android cancels physical touch, fallback added; real device untested)
## FINDINGS
- Mode selector had only "แตะเริ่ม/หยุด" (TOGGLE_LOOP, with HOLD_REPEAT shown as selected) and "1 ครั้ง" (ONCE); no way to pick HOLD_REPEAT.
- On BlueStacks Android 9 (Pie64) a real touch held on the floating button gets ACTION_CANCEL as soon as the first `dispatchGesture` runs (InputDispatcher pie: "Conflicting pointer actions: Switched to a different device" — one touch device per display), so pure hold-to-stop cannot rely on the touch UP there.
## CHANGES
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/MainActivity.java — hero mode chips now แตะเริ่ม/หยุด / กดค้าง / 1 ครั้ง (exact mode match); shortMode + help text updated
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/TriggerOverlayManager.java — studio chips same 3 modes; attachPlayTouch: HOLD_REPEAT = start loop on DOWN, stop on UP, tap again stops; ACTION_CANCEL after self-injection keeps loop alive (next tap/key stops); styleProfileBtn shows "\nกดค้าง"; shortMode updated
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/TriggerProfile.java — modeLabel for HOLD_REPEAT/TOGGLE_LOOP
- ROGMacroOverlay/app/src/androidTest/java/com/yorur/rogmacro/StandaloneInstrumentation.java — added testHoldWithRealTouch + seedLicense debug arg (test APK only)
- ROGMacroOverlay/app/src/debug/java/com/yorur/rogmacro/GestureTestActivity.java — per-side counters for hold-touch test
## BUILD / VERIFY
- BUILD SUCCESSFUL :app:assembleDebug
- app/build/outputs/apk/debug/app-debug.apk 13,855,524 B SHA-256 D8AB4188489D55AA88967C152A61C1315B7A03F72FFA2DFF6CF528A659F25658
- Emulator Pie64: seed license + swipe hold on trigger button → PLAY_TOUCH cancel right after first injected gesture (`LOCAL_STOP cycles=0` before fallback)
## COMMITS
none
## TEST NOTES
- ตั้งโหมด "กดค้าง" → ปุ่มลอยกดค้าง = วน, ปล่อย = หยุด (Vol+/F2 กดค้างเหมือนเดิม); "แตะเริ่ม/หยุด" และ "1 ครั้ง" พฤติกรรมเดิม
- ถ้ามือถือจริง Android ยกเลิกทัชตอนปุ่มถูกแตะค้าง (เหมือนอีมูเลเตอร์) ให้แตะปุ่มอีกครั้งเพื่อหยุด — ตรวจสอบบนเครื่องจริง

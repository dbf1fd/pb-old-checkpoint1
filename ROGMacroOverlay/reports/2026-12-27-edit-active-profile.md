# ROGMacroOverlay — edit mode shows only selected profile — solo — 2026-12-27 18:56
## STATUS
DONE (debug 1.2.0 rebuilt; not device-tested)
## ROOT CAUSE
- `TriggerOverlayManager.rebuildTriggerWindows()` looped every enabled profile in `editMode` too, so target pucks and trigger buttons of all profiles showed together during edit and were easy to drag by mistake.
## CHANGES
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/TriggerOverlayManager.java — in `editMode`, build buttons/pucks only for `editingProfile()` (the active profile id stored by dashboard selection); normal mode still shows all enabled profiles.
## BUILD / VERIFY
- BUILD SUCCESSFUL :app:assembleDebug
- app/build/outputs/apk/debug/app-debug.apk 13,861,553 B SHA-256 CF681150F5F797E0ECEB9BE48DCFA6E771F8E55F3F32E80477EC190D1DF89543
## COMMITS
none
## TEST NOTES
- เลือกโปรไฟล์ใน dashboard → กด "✥ ย้ายปุ่ม" → ต้องเห็นเฉพาะปุ่มและจุดเป้าของโปรไฟล์นั้น; ออกจาก edit (✓) แล้วกลับมาเห็นครบทุกโปรไฟล์ที่เปิดไว้

# ROGMacroOverlay — accessibility pill stale "แตะเปิด" — solo — 2026-12-27 19:14
## STATUS
DONE (debug 1.2.0 rebuilt)
## ROOT CAUSE
- `MainActivity.refreshStatus()` (ที่อัปเดต pill Accessibility/APK เดียว) ถูกเรียกแค่ onCreate/onResume เท่านั้น; ตอนผู้ใช้เปิด Accessibility service ใน Settings แล้วกลับแอป onResume อาจทำงานก่อน `MacroAccessibilityService.onServiceConnected()` ทำให้ pill ค้างที่ "แตะเปิด" ทั้งที่ service ต่อแล้ว
- `MacroAccessibilityService.onServiceConnected()` ตั้ง `instance = this` หลังสร้าง `TriggerOverlayManager`; ถ้าขั้นตอนนั้น throw จะทำให้ `isRunning()` เป็น false ตลอด (pill ขึ้น `แตะเปิด` ตลอด)
## CHANGES
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/MainActivity.java — status ticker อัปเดต pill ทุก 0.7s ตอน onResume, หยุดใน onPause/onDestroy
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/MacroAccessibilityService.java — ตั้ง instance ก่อน init, ครอบ try/catch และ log `service init failed`
## BUILD / VERIFY
- BUILD SUCCESSFUL :app:assembleDebug
- app/build/outputs/apk/debug/app-debug.apk 13,855,961 B SHA-256 8164EAC7AB0B5ED001C1AA8A1094B73EB565C992778CCF416296488DA8863E44
## COMMITS
none
## TEST NOTES
- อัปเดตแอปแล้ว Android จะถอด Accessibility service ออกจากรายการอัตโนมัติ → ต้องเปิดสวิตช์ Use service ใหม่หลังติดตั้ง
- เปิด service แล้วกลับเข้าแอป: pill "Accessibility" ต้องเด้งเป็น "พร้อม" ภายใน ~1 วิ; ถ้ายังไม่พร้อมให้ดู logcat tag ROGMacro (service init failed)

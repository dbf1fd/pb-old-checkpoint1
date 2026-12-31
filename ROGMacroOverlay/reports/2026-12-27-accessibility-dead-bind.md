# ROGMacroOverlay — Accessibility เปิดไว้แต่ service ไม่ติด — solo — 2026-12-27 19:24
## STATUS
DONE (debug 1.2.0 rebuilt + in-app hint added; root cause reproduced on Pie64)
## ROOT CAUSE
- Settings detail page แสดง "Use service" ON และ `enabled_accessibility_services` มี `com.yorur.rogmacro/com.yorur.rogmacro.MacroAccessibilityService` แต่ `AccessibilityManagerService` ยังถือ `ConnectionRecord{... CR FGSA DEAD com.yorur.rogmacro/.MacroAccessibilityService}` ไม่ bind ใหม่หลัง force-stop/ลงทับ APK → `onServiceConnected` ไม่ถูกเรียก `isRunning()` false
- ตอนเปิดสวิตช์จาก Settings มี dialog ยืนยัน "Use ROG Trigger & Macro Engine? ... Perform gestures / Observe text you type" ต้องกด OK ไม่งั้น service ไม่เริ่มแม้สวิตช์ขึ้น ON
- (เทียบ ROG Phone: AirTrigger/Game Genie macro เป็น system app ใช้สิทธิ์ระดับระบบ ไม่ผ่าน AccessibilityService — แอป third-party ทำไม่ได้)
## CHANGES
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/MainActivity.java — `accessibilityEnabledInSettings()`; pill แสดง "○ Accessibility เปิดไว้แต่ไม่ติด · ปิด/เปิดใหม่" เมื่อ setting เปิดแต่ service ไม่เชื่อม; checkReady Toast แนะนำปิด/เปิด Use service ใหม่
## BUILD / VERIFY
- BUILD SUCCESSFUL :app:assembleDebug
- app/build/outputs/apk/debug/app-debug.apk 13,856,383 B SHA-256 AC56569DF69E4EC2B5B89A78A135A1696FCE8389578731E3BB7652F6EBB09B03
## COMMITS
none
## TEST NOTES
- หลังติดตั้ง/อัปเดต APK: Settings > Accessibility > ROG Trigger & Macro Engine > ปิด Use service > เปิดใหม่ > กด OK ใน dialog ยืนยัน
- ถ้า pill ยังขึ้น "เปิดไว้แต่ไม่ติด": ปิด/เปิด Use service อีกครั้ง หรือรีเครื่อง; เก็บ logcat `adb logcat -s ROGMacro AndroidRuntime` ส่งมา

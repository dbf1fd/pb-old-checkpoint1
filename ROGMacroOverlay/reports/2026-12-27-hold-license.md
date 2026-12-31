# ROGMacroOverlay — hold trigger fix + license gate — solo — 2026-12-27 18:58
## STATUS
DONE (debug 1.2.0 built + installed on Pie64 emulator; logic test ผ่าน, real touch test รอผู้ใช้ทดสอบเอง)
## ROOT CAUSE
- โหมดกดค้าง (HOLD_REPEAT) วนทริกเกอร์ไม่ทำงาน: `GestureMacroExecutor` แบ่ง touch เป็นชิ้น 20ms ด้วย `continueStroke`. บน Android 9 `MotionEventInjector.injectEventsMainThread` แปลง continuation gesture ที่ตำแหน่งปัดเป็นจำนวนเต็มแล้วไม่มีการเลื่อน → `getMotionEventsFromGestureSteps` คืน events ว่าง → `notifyService(false)` → touch ถูกยกเลิกหลังชิ้นแรก (logcat: `LOCAL_CANCEL cursor=20`, activity: downs=1 ups=0 cancels=1)
- แอปไม่มีระบบคีย์/license มาก่อน และ manifest ขาด INTERNET
## CHANGES
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/GestureMacroExecutor.java — เขียนใหม่: จัดกลุ่ม touch ที่ทับเวลาเป็น chunk แล้วยิง GestureDescription เดียวจบต่อ chunk (DOWN..UP เต็ม, ไม่มี continueStroke), คุม loop/gap/once/toggle/cancel เดิมทั้งหมด
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/LicenseGate.java — ใหม่: activate/heartbeat/http + hwid + prefs (`rog_macro_license`) + lost listener
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/MainActivity.java — หน้า license gate (กรอกคีย์/สถานะ/error), เรียก startHeartbeat, onResume/onPause กัน crash ตอน uiBuilt=false
- ROGMacroOverlay/app/src/main/java/com/yorur/rogmacro/MacroAccessibilityService.java — กัน overlay/ปุ่มเมื่อ `!LicenseGate.isLicensed`, ผูก lost listener ซ่อน overlay + stopAll
- ROGMacroOverlay/app/src/main/AndroidManifest.xml — เพิ่ม `android.permission.INTERNET`
- ROGMacroOverlay/app/build.gradle — versionCode 3 / versionName 1.2.0
- ROGMacroOverlay/app/src/androidTest/java/com/yorur/rogmacro/StandaloneInstrumentation.java — แก้ assertion เดิมที่คาดหวัง continueStroke release
- ROGMacroOverlay/README.md — วิธีสร้างคีย์ (game=shootingpoint, platform=android_macro, ปลดล็อก HWID เพื่อเปิดได้ทุกเครื่อง) + build
## BUILD / VERIFY
- BUILD SUCCESSFUL: :app:assembleDebug + :app:assembleDebugAndroidTest
- APK: ROGMacroOverlay/app/build/outputs/apk/debug/app-debug.apk 13,730,233 B SHA-256 6E0DF139BCE6FBD11E329A1644586F15EE91AEBA366D20BA3ECF7DDE33558A7E (debug, v1.2.0)
- Emulator Pie64 (Android 9, 127.0.0.1:5555): lifecycle checks ผ่าน (16 cycles hold repeat, toggle, cancel, once, master gate); real-gesture instrumentation ติดที่ Accessibility service ไม่ reconnect ใน进程中 test (ปัญหาเดิมของ emulator) — ยังไม่ได้ยืนยันทัชจริง trênเครื่อง
- License test: หน้า gate แสดงผล, กรอกคีย์ผิด `TEST-INVALID-0000-0000` → ได้ "ไม่พบคีย์นี้" จาก server จริง (HTTP 403 key_not_found)
## COMMITS
none (ROGMacroOverlay ยัง untracked ทั้งโฟลเดอร์)
## TEST NOTES
- ติดตั้ง app-debug.apk บนมือถือ/อีมูเลเตอร์ → หน้าใส่คีย์ต้องเด้งก่อน; กรอกคีย์จริงที่สร้างจาก admin (เกม shootingpoint, platform android_macro, ปลดล็อก HWID ถ้าต้องการทุกเครื่อง) → เปิดใช้งานสำเร็จแล้วเข้า dashboard
- ทดสอบโหมดกดค้าง: ปุ่มเพิ่มเสียงกดค้าง (และปุ่มโปรไฟล์แบบแตะเริ่ม/หยุด) ต้องยิงซ้ำวนต่อเนื่อง ปล่อยแล้วหยุด; ตรวจ logcat `LOCAL_CYCLE` / ไม่มี `LOCAL_CANCEL cursor=...`
- ยังไม่ทดสอบ: real device hold tap, heartbeat revoke ระหว่างใช้งาน, คีย์หมดอายุ

# ROGMacroIOS — สถาปัตยกรรม Anti-Ban & ข้อจำกัดการปลดล็อก FPS บน iOS

> เอกสารอ้างอิงสำหรับทีมพัฒนาและผู้ที่จะมาทำฟีเจอร์ Unlock FPS / Touch Injection ต่อในอนาคต  
> อัปเดตล่าสุด: 2026-12-28 (ตรงกับ `ROGMacroIOS` commit `6be8744`)

---

## 1. สถาปัตยกรรมปัจจุบันของ `ROGMacroIOS` (สายสะอาด 100% / External)

`ROGMacroIOS` ถูกออกแบบให้ **ไม่ฉีด JavaScript เข้าหน้าเกมแม้แต่บรรทัดเดียว** และ **ไม่แก้ไขไฟล์เกม** เพื่อลดความเสี่ยงแบนให้ต่ำที่สุดและไม่ต้องคอยอัปเดตตาม Guard ทุกครั้งที่เกมอัปเดต:

- **เกม WebView (`Sources/ROGGameViewController.swift`)**:
  - โหลด `https://shootingpoint.xyz/` แบบบริสุทธิ์ ไม่มี `WKUserScript` และไม่มี `evaluateJavaScript` ลงหน้าเกม
  - ระบบล้าง Browser (`ROGDeepCleanBrowserNotification`) ใช้ API Native ล้วน (`WKWebsiteDataStore.removeData`, `HTTPCookieStorage`, `URLCache`, `WKProcessPool` ใหม่)
- **ระบบส่งทัช (`Sources/ROGTouchInjector.m`)**:
  - ใช้ **Native iOS `IOHIDEvent`** (`dlopen` `IOKit` + `IOHIDEventCreateDigitizerFingerEvent` + `UIApplication._enqueueHIDEvent:`) รองรับ 4 slot พร้อมกัน (finger ID `10..13`)
  - ฝั่งเว็บเกมได้รับ **`event.isTrusted === true`** แท้ๆ เหมือนนิ้วแตะจอจริง ไม่ใช่ `dispatchEvent` ของ JS
- **ระบบปลดล็อก FPS (`Sources/ROGFpsUnlocker.swift`)**:
  - ใช้ **Native iOS ProMotion ล้วน**:
    - `Info.plist`: `CADisableMinimumFrameDurationOnPhone = true`
    - ปิด WebKit internal feature flag `PreferPageRenderingUpdatesNear60FPSEnabled`
    - ขับ `CADisplayLink` ด้วย `CAFrameRateRange(minimum: maxHz, maximum: maxHz, preferred: maxHz)` และ nudge `_updateVisibleContentRects`
  - **ผลลัพธ์จริง**:
    - เครื่องจอ **ProMotion 120Hz** (iPhone Pro / iPad Pro): ปลดจาก 60 → **120 FPS แท้**
    - เครื่องจอ **60Hz**: วิ่งเต็ม **60 FPS**

---

## 2. ทำไมปลด FPS เกิน 60 บนจอ 60Hz แบบ "ไม่แตะเกม" ถึงทำไม่ได้

มีข้อจำกัดทางเทคนิคตรงๆ 3 ข้อ (ตรวจสอบยืนยันแล้วจากทั้ง iOS WebKit และโค้ด Guard ของเกม):

1. **ข้อจำกัดระดับฮาร์ดแวร์/OS ของ iOS**:
   - บน iOS แอปทั่วไปไม่สามารถใส่เอนจิ้นเบราว์เซอร์ที่มี JIT เองได้ (ต้องใช้ `WKWebView` / `WebKit.framework` ของ Apple)
   - `WebContent` process ผูก `requestAnimationFrame` เข้ากับ `CADisplayLink` ของฮาร์ดแวร์จอโดยตรง ไม่มี flag `--disable-gpu-vsync` แบบ Chrome บน PC
   - เครื่องจอ 60Hz (`UIScreen.main.maximumFramesPerSecond == 60`) ล็อกที่ 60Hz ตายตัว ปรับระดับ Native iOS ยังไงก็ไม่เกิน 60
2. **วิธีเดียวที่ปั่น FPS เกิน 60 บนจอ 60Hz ได้คือ JS Hook**:
   - ต้องฉีด JS เข้าไปครอบ `window.requestAnimationFrame` (ใช้ `MessageChannel` / `setTimeout` ขับลูปแทน vsync)
3. **ShootingPoint Guard ดักจับ JS แปลกปลอมตรงๆ** (หลักฐานใน `pbrecon/live/guard-full-deob.js` บรรทัด 4):
   - Guard ครอบ `setTimeout`, `setInterval`, `requestAnimationFrame` แล้วตรวจ stack trace — โค้ดที่รันจาก `<anonymous>` (`WKUserScript` / `evaluateJavaScript`) จะถูกส่งรายงานเป็น:
     - `foreign code: anon | via raf+timer`
   - Guard ครอบ `HTMLCanvasElement.prototype.getContext` — โค้ด spoof canvas (`toDataURL` + `getContext('2d')`) จะถูกจับเป็น:
     - `foreign code: anon | via canvas`
   - Guard ดัก `window.addEventListener(..., { capture: true })` ทุก input event แล้วเช็ค `!event.isTrusted` — การยิง `dispatchEvent(new TouchEvent/PointerEvent/MouseEvent)` จะถูกจับเป็น:
     - `foreign code: anon | via input`

> **ข้อควรระวังเพิ่มเติม (Stutter / Fake FPS)**: ต่อให้ปั่น `requestAnimationFrame` เกิน Hz จอได้ ตัว CoreAnimation/Metal ของ iOS ยังคงสแกนภาพออกจอที่ 60Hz/120Hz เท่าเดิม หากปั่นโดยไม่มี frame-cost guard และ compositor yield จะทำให้เฟรมไปกองในคิว GPU ตัวเลข FPS สูงแต่ภาพจริงกระตุก (ดูรายงานการแก้ฝั่ง Android ได้ที่ `PBStealthLite/reports/2026-12-27-fps-unlock-stutter-fix.md`)

---

## 3. แนวทางเปรียบเทียบสำหรับผู้ที่จะพัฒนาต่อ

| แนวทาง | FPS บนจอ 60Hz | FPS บนจอ 120Hz | ต้องตามอัปเดตตาม Guard เกม | ความเสี่ยงแบน |
| --- | --- | --- | --- | --- |
| **External สะอาด 100% (`ROGMacroIOS` ปัจจุบัน)** | 60 FPS | 120 FPS แท้ | ไม่ต้อง | ต่ำมาก (ไม่แตะ JS/DOM เกมเลย) |
| **Guard Patch + JS rAF Unlocker (แบบ `PBStealthIOS` / `PBStealthLite`)** | ปั่นเกิน 60 ได้ (JS loop) | 120+ (JS loop) | ต้องอัปเดตทุกครั้งที่ `slotCore-*.js` เปลี่ยน | มีความเสี่ยง (ไม่ใช่ 0%) |

### หากในอนาคตต้องการสร้างโหมด Over-Hz (>60 FPS บนจอ 60Hz)
ห้ามนำ JS hook ใส่ตรงๆ ลงใน `ROGMacroIOS` โดยไม่มี Guard Patch เด็ดขาด — ต้องแยกเป็นสาขา/โปรเจกต์ที่รองรับครบชุดเหมือน `PBStealthIOS` / `PBStealthLite`:
1. **Guard Patch + Policy Gate**: ดักและ patch `slotCore-*.js` (ปิด `foreign watch` โดยคง `pb.attest` ครบ) และผูกเช็ค SHA-256 policy จาก `pb-license-server` ก่อนทำงาน
2. **Wire Shield**: Sanitize แพ็กเก็ต telemetry (`9003`, `9096`, `9030`) และกรอง `9007` (คงเฉพาะ `guard-beat`)
3. **rAF Scheduler**: ใช้ native-vsync เมื่อ `target <= maxHz` และใช้ `MessageChannel` + frame-cost guard + compositor yield เฉพาะเมื่อผู้ใช้เลือก Over-Hz เอง
4. **ห้ามส่ง `isTrusted === false`**: คง `ROGTouchInjector.m` แบบ Native `IOHIDEvent` ไว้เสมอ

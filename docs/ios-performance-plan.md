# แผนการ Optimize ระบบ iOS (`PBStealthIOS` v1.8.2+)

## เป้าหมาย
เพิ่มความลื่นไหลของตัวเกมใน `WKWebView` และลดภาระ CPU/Main Thread ของ Overlay + Bridge ให้วิ่งนิ่ง **60–90 Hz (ProMotion 90–120 Hz)** โดยไม่แย่งทรัพยากรเกมและไม่หน่วงการทัช

---

## Phase 1: GPU-Backed Overlay + VSync (`EspOverlayView.swift`)
**ปัญหาเดิม:** `UIView.draw(_:)` วาดบน CPU เต็มหน้าจอ Retina 3x ทุก 11ms + `NSString.draw` สร้าง allocation ทุกเฟรม

**สิ่งที่จะแก้:**
1. **ย้ายการวาดเส้นไป `CAShapeLayer` (GPU/Metal):**
   - แยก layer ย่อย: `enemyBoxLayer`, `allyBoxLayer`, `skelLayer`, `hpBgLayer`, `hpFillLayer`, `fovLayer`
   - อัปเดตเฉพาะ `CGMutablePath` ใน `CATransaction.setDisableActions(true)` → ลดภาระ CPU ลง ~60–75%
2. **Sync เฟรมด้วย `CADisplayLink`:**
   - ตั้ง `preferredFrameRateRange = CAFrameRateRange(minimum: 60, maximum: 120, preferred: 90)` (iOS 15+)
   - `updateJson()` แค่เก็บ `pendingSnap` + ตั้ง flag `dirty = true` แล้วให้ `CADisplayLink` วาดตรงจังหวะ VSync (ไม่วาดซ้อนเกินจอ)
3. **Reuse `CATextLayer` Pool สำหรับชื่อ + ระยะทาง:**
   - สร้าง pool สูงสุด 32 `CATextLayer` นำกลับมาใช้ซ้ำแทนการเรียก `NSString.draw(at:)` บน CPU ทุกเฟรม

---

## Phase 2: JS ↔ Swift Bridge Zero-Stringify (`gecko-epilogue.js` + `GameViewController.swift`)
**ปัญหาเดิม:** ทุก 11ms ต้อง `JSON.stringify` (JS) → ส่ง String → `JSONSerialization` (Swift) → parse ซ้ำ

**สิ่งที่จะแก้:**
1. **Direct Object Bridge:**
   - ฝั่ง JS ส่ง `webkit.messageHandlers.pb.postMessage(obj)` ตรงๆ (ไม่ต้อง `JSON.stringify`)
   - ฝั่ง Swift (`userContentController`) รับ `message.body as? [String: Any]` โดยตรง (คง fallback `String` ไว้เพื่อ backward compatibility)
2. **Adaptive Polling:**
   - ในแมตช์ (มี `players.length > 0` หรือ `me.al === true`): วิ่ง `11ms` (~90 Hz)
   - หน้า Lobby / โหลดแมพ: ลดเหลือ `120–150ms` ลดความร้อนและประหยัดแบต
3. **Dedupe `evaluateJavaScript`:**
   - แคช `lastAimJson` และ `lastCtrlJson` ใน `GameViewController.swift` ไม่ยิง `evaluateJavaScript` ซ้ำเมื่อค่าเหมือนเดิม

---

## Phase 3: WKWebView Engine Tuning (`GameViewController.swift`)
**สิ่งที่จะแก้:**
1. `wv.isOpaque = true` — ลดงาน alpha blending ของ GPU compositor
2. `wv.allowsLinkPreview = false` — ปิด 3D Touch / Haptic preview ที่หน่วงตอนกดค้างบนจอ
3. `wv.allowsBackForwardNavigationGestures = false` — ปิด edge swipe gesture ที่กวนตอนลากนิ้วขอบจอ
4. `cfg.defaultWebpagePreferences.preferredContentMode = .mobile` — บังคับโหมดมือถือสม่ำเสมอทุกอุปกรณ์ (รวม iPad)
5. อัปโหลด `ios-payload.dat` ตัวใหม่ขึ้น Cloudflare KV (`payload:ios:latest`) หลังปรับ `gecko-epilogue.js`

---

## ลำดับการดำเนินการและตรวจ QA
1. แก้ `EspOverlayView.swift` (Phase 1)
2. แก้ `GameViewController.swift` + `gecko-epilogue.js` (Phase 2 & 3)
3. รัน `node PBStealthIOS/scripts/pack-ios-payload.mjs` + อัปโหลด `payload:ios:latest` ขึ้น Cloudflare KV
4. บัมป์ `PBStealthIOS/project.yml` เป็น `1.8.2` build `30`
5. เรียก QA ตรวจ Swift syntax / memory / Zero-Payload / OPSEC แล้ว push ขึ้น `gitlab/ios-v1.4.0-test` เพื่อ build IPA

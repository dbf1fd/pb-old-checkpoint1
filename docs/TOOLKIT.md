# PB TOOLKIT — เครื่องมือของเรา + บทเรียน CDP ที่ค้นเจอเอง

เครื่องมือชุดนี้เกิดจากงานจริงตลอดการพัฒนา PBStealth (mobile bypass, guard patch,
diagnosis loop) — จัดระเบียบให้เรียกใช้ง่ายแทนการเขียน ad-hoc ใน temp ทุกครั้ง

---

## 1. ตัวเครื่องมือ

| ไฟล์ | หน้าที่ | วิธีเรียก |
|---|---|---|
| `scripts/pb/cdp.mjs` | CDP client ย่อม (list targets / evaluate / arm script) — import ได้จากทุกสคริปต์ | library |
| `scripts/pb/state.mjs` | **อ่านสถานะหน้าเกมแบบ read-only** — ธง mobile, pcInput flag, touch param, UA-CH, verdict ที่เกมจะตัดสิน | `node scripts/pb/state.mjs` |
| `scripts/pb/arm.mjs` | arm/remove document-start script บน**ทุกแท็บเกม** (ทดสอบ PageScript รุ่นใหม่โดยไม่ต้อง build exe) | `node scripts/pb/arm.mjs --file script.js` |
| `scripts/release.ps1` | pipeline ปล่อย exe ลูกค้า + **sanity check กัน dll/exe stale** | `powershell -File scripts/release.ps1` |
| `scripts/refresh-via-cdp.mjs` | ดึง guard build ล่าสุดจากหน้าเกม (node fetch โดน CF 403 ต้องใช้ทาง CDP) | `node scripts/refresh-via-cdp.mjs` |
| `scripts/live-check.mjs` | ตรวจ anti-cheat stack สด (patched guard, fast console.table) | `node scripts/live-check.mjs` |

เงื่อนไขใช้งาน: เปิดเบราว์เซอร์ debug ด้วย `scripts\brave-debug.cmd` (port 9222) ก่อนเสมอ

---

## 2. กับดัก CDP ที่เราค้นเจอเอง (สำคัญ — อ่านก่อนเขียนสคริปต์ใหม่)

### 2.1 `Page.addScriptToEvaluateOnNewDocument` ต้องมี `Page.enable` ก่อน
- ไม่เปิด → คำสั่ง**ตอบสำเร็จพร้อม identifier** แต่ script ไม่มีวันรัน (เงียบสุด ๆ)
- เคสจริง: ธง mobile ไม่ติดหลายรอบทั้งที่โค้ดถูกทุกอย่าง — ต้นเหตุคือข้อนี้
- `cdp.mjs` แก้ให้แล้วใน `addNewDocumentScript()`

### 2.2 ปิด WebSocket session = script ที่ arm ไว้ถูกลบ
- `addScriptToEvaluateOnNewDocument` ผูกกับ **session** — ปิด connection → Chromium ลบ registration
- เคสจริง: exe ต่อ CdpClient ชั่วคราว arm เสร็จแล้ว dispose → script หายก่อน document ใหม่
- แก้: exe เก็บ connection รายแท็บไว้ตลอดอายุโปรแกรม (`MobileSpoof._armed`), `arm.mjs` ก็ค้าง process ไว้

### 2.3 ทุกอย่างเป็น target-scoped
- arm ผ่าน connection ไหน = ผลกับ**แท็บนั้นเท่านั้น** — มี 2 แท็บเกมก็ต้อง arm ทั้งคู่
- exe แก้แล้วด้วย `ArmAllTargets` (re-arm ทุก 10 วิ สำหรับแท็บใหม่)

### 2.4 `navigator.userAgentData` พิเศษสุด
- คืน object ใหม่ทุกครั้งที่อ่าน → `defineProperty` บน instance **ไม่มีผล**
- native getters ตรวจ receiver (brand-check) → `Object.create(proto)` เลียนแบบโยน `Illegal invocation`
- ทางที่ถูก: แทนที่ property บน `navigator` เองด้วย **plain object** (getter ธรรมดา) + ค่า snapshot

### 2.5 Cloudflare บนเครื่องนี้ (ยืนยันจากการวัดสด)
- **ปลอม UA ที่ชั้น HTTP/CDP (`Emulation.setUserAgentOverride`) = CF challenge วนลูป** — GPU/แรม desktop กับ UA mobile = incoherent ตรงจุดที่ CF ให้คะแนน
- ปลอม**เฉพาะชั้น JS** (in-page) ยังผ่าน — header จริงคือสิ่งที่ CF ถ่วงน้ำหนักหลัก
- `Page.addScriptToEvaluateOnNewDocument` inject ก่อน page scripts ทุกตัว → เหมาะกับงานนี้

### 2.6 deploy trap ของ build
- `PBStealth.exe` เป็นแค่ apphost — **โค้ดจริงอยู่ใน `PBStealth.dll`** — copy เฉพาะ exe = รันโค้ดเก่า
- `release.ps1` เช็ค marker `ArmAllTargets` ใน dll + เทียบ hash dev/protected กันข้ามขั้นตอนให้แล้ว

---

## 3. สถาปัตยกรรม mobile bypass (สรุปสายเดียวจบ)

```
toggle (TURBO page)
  └─ Program.ApplyMobileSpoof(on)                    [semaphore กันกดรัว]
       ├─ on:  MobileSpoof.ArmAllTargets(port)       # Page.enable + arm PageScript ทุกแท็บ
       │       + CleanDeviceFlags (ลบ pcInput.v2, pbweb_periph)
       │       + Page.navigate(url + "?touch=1")     # reload ให้ค่ามีผล
       └─ off: MobileSpoof.Clear + DisarmAllTargets  # ถอดครบทุกแท็บ
               + Page.navigate(url ไม่มี touch)

PageScript (document_start, main world, instance-level เท่านั้น):
  ├─ userAgentData clone (mobile:true) บน navigator  ← §2.4
  ├─ UA/appVersion/platform/maxTouchPoints           ← เฉพาะชั้น JS
  ├─ matchMedia coarse↑/fine↓ + ontouchstart         ← looksTouchOnly()
  ├─ addEventListener wrap (drop PC-input detector)  ← prototype ไม่ถูกแตะ
  ├─ isTrusted layer (mouse/key)                     ← ปลอดภัยเพราะ 9007 ตายแล้ว
  ├─ input.takeUntrusted cleanup (500 ms)
  └─ seeds.localDevice = 2 (ถ้ามี host — ตายบนหน้า top-level)
```

ขอบเขตที่ยึด: ไม่ปลอม isTrusted แบบไม่ตัดช่องรายงาน, ไม่แตะ prototype/natives,
ไม่สร้าง window global / storage key ใหม่, ไม่แตะ viewport (CF)

---

## 4. งานค้าง / จุดที่หยุด

- **mobile bypass**: ป้ายอุปกรณ์ใน lobby ยังโชว์ PC — ทุกเลเยอร์ identity แล้วเสร็จ
  สงสัยเหลืออยู่ที่ server-side member stamp (ดู request 9030 `[device][reason]` ใน
  `roomClient-*.js reportDevice()`) — ป้ายมาจากค่าที่ server เก็บ ไม่ใช่ client JS
- `arm.mjs --remove` ยังไม่รู้ identifier ข้ามรอบ (session-scoped) — ปิด process = ลบเอง

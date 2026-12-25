# PB TOOLKIT — เครื่องมือของเรา + บทเรียน CDP ที่ค้นเจอเอง


> Current baseline (2026-12-25): **v0.8.49**, confirmed by the user in-game. See [v0.8.49 handoff](PBSTEALTH_0.8.49_HANDOFF.md). Mobile identity uses the game's `touch=0` desktop-control override; CDP touch emulation is disabled. Older descriptions of enabled touch emulation below are historical.

เครื่องมือชุดนี้เกิดจากงานจริงตลอดการพัฒนา PBStealth (mobile bypass, guard patch,
diagnosis loop) — จัดระเบียบให้เรียกใช้ง่ายแทนการเขียน ad-hoc ใน temp ทุกครั้ง

---

## 1. ตัวเครื่องมือ

| ไฟล์ | หน้าที่ | วิธีเรียก |
|---|---|---|
| `scripts/pb/cdp.mjs` | CDP client ย่อม (list targets / evaluate / arm script) — import ได้จากทุกสคริปต์ | library |
| `scripts/pin-guard.mjs` | **อัปเดต pin ของ guard** — ดึง bundle จากแท็บเกม คำนวณ sha256 แล้วเขียนทับ `GuardGate.cs` | `node scripts/pin-guard.mjs` |
| `scripts/pb/arm.mjs` | arm/remove document-start script บน**ทุกแท็บเกม** | `node scripts/pb/arm.mjs --file script.js` |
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

## 3. สถาปัตยกรรมปัจจุบัน (v0.8.5 — mobile bypass กลับมาแล้ว)

> อัปเดต 2026-12-15: release ลูกค้าปัจจุบันคือ `YORUR5R5 Pc v0.8.5` (legacy
> default + single-file obfuscated) — ดูรายละเอียดรวมที่ `PBStealth/README.md`.
> Mobile bypass เปิดได้จาก DISPLAY → MOBILE BYPASS (`mobileBypass`) หรือ `--mobile`;
> ใช้ document-start `Probe.MobileSpoofJs` (navigator/matchMedia spoof, clear
> `pb.room.pcInput.v2`, keydown `keyCode=229`) + `Emulation.setTouchEmulationEnabled`
> โดยไม่แก้ไฟล์เกมและไม่แตะ prototype/native/window global.

```
license gate (LicenseForm)
  ├─ คีย์ → ยืนยันกับ worker
  └─ เลือกเบราว์เซอร์ (icon tile, registry App Paths + path list; จำตัวล่าสุด)

Program (legacy default) / Bootstrap (--stealth)
  ├─ launch browser (port 9222; ถ้าชน auto เลื่อน 9223+) → attach CDP
  ├─ (mobile) Page.enable + addScriptToEvaluateOnNewDocument(MobileSpoofJs)
  │           + Emulation.setTouchEmulationEnabled
  ├─ Fetch interception (*pb-guard-*.js*)
  │    ├─ GuardGate.Matches(file, sha256)     ← pin ใน GuardGate.cs
  │    │     └─ ไม่ตรง → บล็อก + report worker + NoticeForm + ปิดเบราเซอร์
  │    └─ GuardPatcher.PatchGuard             ← allowlist + host flag + strip debugger
  └─ ProbeLoop → Probe.Js / AimJs / ItemBoostJs / AssistJs (recoil/spread) / overlay
```

อัปเดต pin เมื่อ guard เปลี่ยน: `node scripts/pin-guard.mjs` แล้ว `scripts\release.ps1`

ขอบเขตที่ยึด: ไม่แตะ prototype/natives, ไม่แก้ source ของฟังก์ชันที่อยู่ใน
`Symbol.for("pb.attest")`, ไม่สร้าง window global / storage key ใหม่

---

## 4. งานค้าง / จุดที่หยุด

- **ยืนยันว่า guard gate บล็อกจริง**: ต้องเปิดเกมกับ exe ที่ build สดหนึ่งครั้ง — ทางผ่าน
  ต้องขึ้น log `guard ok` และ `__pb` ต้องโผล่ (ESP ไม่ค้างที่ "รอเกม")
- `arm.mjs --remove` ยังไม่รู้ identifier ข้ามรอบ (session-scoped) — ปิด process = ลบเอง

# ANTIBAN — ทำไมตัวเก่าโดนแบน และ v0.5.5 ต่างตรงไหน

> **อัปเดต 2026-12-15:** เอกสารนี้เป็นประวัติของ v0.5.5; build ลูกค้าปัจจุบันคือ
> `YORUR5R5 Pc v0.8.5` — ดูสถานะ/ฟีเจอร์/ความเสี่ยงล่าสุดรวมที่
> `PBStealth/README.md` (mobile bypass, recoil/spread, guard gate, release).


> เอกสารนี้แยก **ข้อเท็จจริงที่วัดได้** ออกจาก **สมมติฐาน** ชัดเจน.
> ณ วันที่เขียน: Release-old (`976f086`) เทสในแมตช์จริงแล้วยังไม่โดนแบน,
> v0.5.5 (stealth path) ยังไม่ได้เทสกับบัญชีจริง.

> **อัปเดต 2026-12-18:** GM Panel recon — รายการตรวจจับโปร/แบนอัตโนมัติของเกม
> และ API ฝั่ง PB Admin อยู่ใน `docs/GM_PANEL_RECON.md` (ไม่มี IP-unban API;
> มีแค่ account/browser-ban).

---

## 1. TL;DR

| build | สถานะ | detection surface |
|---|---|---|
| `976f086` Release-old (GDI, Probe/AimJs) | เทสแมตช์แล้ว ไม่โดน (ณ วันที่เขียน) | Fetch rewrite + `Runtime.evaluate` อ่านค่าอย่างเดียว + `player.addLook` |
| bootstrap เดิม (`d628a66`..`afff444`) | **โดนแบน** | เพิ่ม `Runtime.enable`, `Page.enable`, `Target.setAutoAttach`, console frame 76 ครั้ง/วินาที, global symbol state, `SendInput` aim |
| v0.5.5 stealth (default) | ยังไม่เทสจริง | เท่ากับ Release-old: Fetch + evaluate + `addLook`, ไม่มี domain, ไม่มี global |

สรุป: ตัวที่โดนคือตัวที่ **เปิด CDP domain และทิ้งร่องรอยในหน้าเว็บ** ตัวที่ไม่โดนคือตัวที่
แตะหน้าเว็บแค่ "อ่านค่า" ผ่าน evaluate เปล่า ๆ.

---

## 2. ข้อเท็จจริงที่ตรวจแล้ว (ไม่ใช่สมมติฐาน)

1. **ไม่มีไฟล์เกมถูกแก้** — Release-old เขียนดิสก์แค่ `PBStealth.log`, `config.json`,
   Chrome profile ใน `%TEMP%\pbstealth-profile`. ไม่มี DLL inject, extension, registry.
2. **Guard patch ไม่ทำให้ attest digest เพี้ยน** (ใน bundle ที่ดัมป์ไว้):
   ```
   scripts/check-patch-digest.mjs dump/site/bundle/pb-guard-DPmxlZ0S.js
   listed fns: 85, edits: 1
   global-allow @ 21211 -> inside attested fn: none
   ```
   จุดที่แก้ (regex allowlist) ไม่ตกในฟังก์ชันที่ถูก attest → `fn.toString()` digest ไม่เปลี่ยน.
3. **Ban มาหลังจบแมตช์/ตอนซื้อของ** ไม่ใช่ตอนยิง → เป็นการตัดสินฝั่งเซิร์ฟเวอร์จาก
   telemetry ที่เก็บไว้ทั้งแมตช์ (ไม่ใช่ client-side kick ทันที).
4. **Aim ทำงานจริงในรอบที่โดน**: log `PBStealth.log` 23:22:38 มี `AimJs` ถูกเรียกทุก ~30ms
   และ `config.json` ขณะนั้นคือ `aim:true, aimSmooth:30, aimFov:62, maxDist:660`
   (`smooth 30` = ค่าเร่งสุด กล้องเข้าเป้าเกือบทันที).
5. **ก่อนรอบนั้นมีการกด 1-Click Clean** (23:18:17–23:18:32): ล้าง cache 150 MB,
   fingerprint 5 โฟลเดอร์, profile 120 MB แล้วล็อกอินใหม่ด้วย device ใหม่ทันที.

---

## 3. ทำไม build เดิม "โดน" — เรียงตามน้ำหนักหลักฐาน

### 3.1 (น่าจะที่สุด) พฤติกรรมการเล่น/สถิติ
Ban เกิดหลังแมตช์ ไม่ใช่ตอนต่อสู้. `addLook` เป็น API ของเกมเอง (isTrusted) จึงไม่ถูกจับ
จาก input layer แต่ **ผลลัพธ์** (ความแม่น, snap ต่อเฟรม, headshot rate, การเล็งที่นิ่งผิดมนุษย์)
ถูกเก็บเป็น telemetry แล้วตรวจย้อนหลัง.
ตัวเร่ง: `aimSmooth 30` + เปิด aim ตลอด + ใช้ในแมตช์จริง.

### 3.2 ร่องรอย CDP ที่ build เดิมเพิ่มเข้ามา (≠ Release-old)
- `Runtime.enable` → เปิด `Runtime.consoleAPICalled` และ execution-context events
- `Page.enable` → event lifecycle ทั้งหน้า
- `Target.setAutoAttach` (flatten) → browser ต้อง attach target เพิ่ม
- console frame **~76 ครั้ง/วินาที** (`console.debug("sffx.frame", json)`) — ช่องทางที่เกม
  เห็นได้ถ้ามีใคร hook `console` หรือวัด load
- state ค้างในหน้าใต้ `Symbol.for("sffx.state"/"sffx.frame"/"pb.pmap.stream")`
  → `Object.getOwnPropertySymbols(globalThis)` เห็นทันที (symbol ไม่ช่วยซ่อนจาก anti-cheat)
- aim ผ่าน `SendInput` (OS-level) แทน `addLook`

ข้อ 3.2 เป็นสิ่งที่ "ตัวที่โดน" มี แต่ Release-old ไม่มี. จะพิสูจน์ว่าเป็นสาเหตุตรง ๆ
ต้องเทสแบบแยกตัวแปร (ยังไม่ได้ทำ).

### 3.3 Device churn จาก 1-Click Clean
ล้าง cookie/localStorage/fingerprint แล้วล็อกอินใหม่ด้วยโปรไฟล์ว่าง + UA mobile spoof
ในเวลาไล่เลี่ยกัน เป็น pattern ที่ระบบ anti-fraud มักให้คะแนนเสี่ยง — แต่ยังเป็นสมมติฐาน.

### สิ่งที่ตัดออกแล้ว
- ไฟล์เกม/ไบนารี → ไม่มีการแตะ (ข้อ 2.1)
- Guard attestation → patch ไม่แตะฟังก์ชันที่ attest (ข้อ 2.2)
- Extension/DLL injection → ไม่มีในโค้ด

---

## 4. v0.5.5 ทำอะไรให้ "ไม่โดน"

`Bootstrap` default = stealth (`--inject` เท่านั้นที่จะเปิดโหมดเดิม):

| อย่างที่เอาออก | แทนด้วย |
|---|---|
| `Runtime.enable` / `Page.enable` / `Target.setAutoAttach` | ไม่เรียกเลย (เหลือเฉพาะ `Fetch.enable` + `Page.navigate` ตอนเริ่ม) |
| console frame 76/s | `Runtime.evaluate` IIFE เปล่า ๆ (`StealthProbe.Js`) ทุก ~12ms — ไม่มี event, ไม่มี console |
| global symbol state | ไม่มีอะไรค้างในหน้า; probe คืน JSON ออกมาเป็นค่า return |
| `SendInput` aim | `pb.player.addLook()` ผ่าน `Probe.AimJs` (ทางเดียวกับ Release-old) |
| overlay ในหน้าเกม | `pbs_overlay.dll` วาดนอกโปรเซส (D3D11 + DComp + `WDA_EXCLUDEFROMCAPTURE`) |

ผลคือ detection surface ของ v0.5.5 = Release-old + overlay ใหม่. ยังมี
`Runtime.evaluate` และ Fetch rewrite เหมือนเดิม ซึ่งเป็นส่วนที่เทสแล้วไม่โดน.

---

## 5. Checklist ก่อนเทส

1. **ห้ามเปิด `--inject` / `--domains` กับบัญชีจริง** — สอง flag นี้คือของที่ build เดิมใช้
2. ตรวจ guard ก่อนทุกครั้งที่เกมออก build ใหม่:
   `node scripts/check-patch-digest.mjs dump/site/bundle/pb-guard-*.js`
   ถ้า `inside attested fn:` ไม่ใช่ `none` → **อย่าเทส**
3. Aim: ใช้ `addLook` เท่านั้น, `aimSmooth` 6–10 (อย่า 30), ไม่เปิด aim ตอน spectate/ตาย
   (ตอนนี้มี log noise `parse: 'd' ...` จาก `dead` — ยังไม่แก้ใน Release-old)
4. อย่ากด 1-Click Clean แล้วล็อกอินใหม่เข้าบัญชีเดิมทันที — ทำตอนยังไม่ล็อกอิน
   หรือแยกบัญชีทดสอบ
5. อย่าสลับ UA mobile/normal และ profile ไปมาในบัญชีเดียวกันระหว่างเซสชัน
6. อย่ารันไบนารีใหม่ทับโฟลเดอร์ Release-old ระหว่างเทส — คนละ build คนละ commit
7. Log โต ~6 KB/s ตอน aim ค้างสถานะตาย; ปิด aim (F9) เมื่อจบแมตช์

---

## 6. ข้อควรระวัง / ข้อจำกัด

- **ยังไม่รู้สาเหตุ ban แบบ 100%** — หลักฐานชี้ behavior + CDP surface; ห้ามสรุปว่า
  "stealth = ปลอดภัย" จนกว่าจะมีข้อมูลหลายเซสชัน
- ตัวเลข "ไม่โดน" ของ Release-old คือ ณ เวลาหนึ่ง ไม่ใช่การรับประกัน
- `Runtime.evaluate` ยังเป็นร่องรอยที่ inspectable ได้ (แม้ไม่เปิด domain) — Release-old
  ใช้มานานและไม่โดน แต่ไม่ใช่ศูนย์ความเสี่ยง
- Guard patch ต้องตรวจ digest ทุกครั้งที่ bundle เปลี่ยน (hash ไฟล์เกมใหม่อาจเลื่อนตำแหน่ง)
- Overlay ใหม่ (`pbs_overlay.dll`) เป็น native DLL นอกโปรเซส browser — ไม่ได้เข้าไปในเกม
  แต่ยังเป็น artifact ที่สแกนได้บนเครื่อง
- ถ้าเกมเพิ่มการตรวจจับ `Runtime.evaluate` (เช่น timing/stack probe) ทั้งสอง build
  จะเสี่ยงเท่ากัน — ต้องรอผลเทสจริง

---

## 7. ประวัติ

- `976f086` — aim อ่านกระดูกหัวจริง + 1-Click Clean (ใช้เทส, ไม่โดน ณ 23:4x)
- `d628a66`..`afff444` — bootstrap เดิม (Runtime/console/symbol/SendInput) → โดนแบน
- `735148e` / tag `v0.5.5` — stealth default, ถอด domain/console/symbol/SendInput
- `v0.5.6` — Aim UI: FOV circle toggle, FOV 1–1400, hold key, Visible Check
  (`aim_visible_only` semantics: eye→head raycast, skip blocked; `sim.traceRay` fallback)

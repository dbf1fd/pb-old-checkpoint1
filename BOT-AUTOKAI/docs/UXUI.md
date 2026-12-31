# BOT-AUTOKAI — UX/UI Prototype

> ไฟล์ต้นแบบ interactive (แยก 2 ฝั่ง):
> - `docs/uxui-admin.html` — ฝั่งแอดมิน (Operator Dashboard)
> - `docs/uxui-customer.html` — ฝั่งลูกค้า (Customer Portal)
> เปิดในเบราว์เซอร์ได้เลย — แท็บกดได้, chip คำสั่งในห้องกดแล้วขึ้น log
> วันที่: 2026-12-24

## 1. ภาพรวมผลิตภัณฑ์ — 3 surface

| Surface | ใครใช้ | อยู่ที่ไหน |
|---|---|---|
| **Operator Dashboard** | เจ้าของระบบ (เรา) | เว็บ (Go orchestrator serve) — คุมทุกระบบ |
| **Bot Agent (tray)** | เครื่องฟาร์ม (Windows) | Rust agent — ไม่มีหน้า UI หลัก, tray + เข้าหน้า dashboard |
| **หน้าลูกค้า (จองคิว)** | ลูกค้าที่ฝากปั้ม/เช่าห้อง | เว็บหน้าเดียว (ส่งลิงก์/Facebook) |

## 2. เมนู + หน้าจอ

### 2.1 แดชบอร์ด (Fleet)
- **การ์ดสรุป 4 ใบ**: บอทออนไลน์ (x/y), ห้องที่เปิดขาย, คิวรอ, รายได้วันนี้
- **แฟลตบอท (Fleet)**: การ์ดต่อบอท — ชื่อ, บทบาท (หัวห้อง), สถานะ (ยืนไก่ / รอพร้อม / ว่าง / รีสตาร์ท), ห้อง, บัญชี, ping
- ปุ่มลัด: เริ่มทั้งหมด / หยุดทั้งหมด
- **การ์ดห้อง (Room card)** ต่อห้องที่เปิดอยู่:
  - Room ID + password (share ให้ลูกค้า), สถานะ, เวลาเหลือ + progress bar
  - chip คำสั่งในเกม: `#W #E #FR #R #S #Y #D #A #M #BM` — กดแล้วส่งคำสั่งไปไก่ทุกตัวในห้อง + log ขึ้น
  - log สดของห้อง

### 2.2 ห้องเช่า / คิว (Rooms & Queue)
- ตารางคิว: ลูกค้า, แบบ (8 ไก่ / 3 ไก่), เวลาเริ่ม, ระยะเวลา, สถานะ (รอคิว / กำลังเช่า / ใกล้หมด / รอยืนยัน), การกระทำ (เริ่มเลย / ต่อเวลา / ปิดก่อนเวลา / ยกเลิก)
- toggle พฤติกรรมอัตโนมัติ: เริ่มคิวตามเวลา, หมดเวลาสั่ง `#E` + ปิดห้อง, ต่อคิวถัดไป

### 2.3 บอท (Bots)
- ตารางบอท: บัญชี, สถานะ, ห้อง, state (`IDLE → LOGIN → LOBBY → JOIN/CREATE → READY_WAIT → IN_MATCH → RESULT → REJOIN`), input ล่าสุด (`lookDX`/`down`), uptime
- แผงคำสั่งด่วน + รายละเอียด state machine + note auto-rejoin / auto-OK / anti-AFK

### 2.4 บัญชีลูกค้า (Accounts)
- ตาราง: บัญชี, Discord, `browserId (pbweb_bid)`, proxy/IP, สถานะ, ใช้ล่าสุด
- ปุ่ม: เพิ่มบัญชี (Discord OAuth), นำเข้า CSV, ส่งออก, แก้, ลบ
- บัญชีที่ถูกแบน = `profile ทิ้งถาวร` (ห้าม reuse ตาม §9 `browser-evade`)

### 2.5 กิจกรรม (Activity)
- timeline: alert (หลุด/rejoin), match, room, queue, system, guard health

### 2.6 หน้าลูกค้า (Customer)
- จอง: เลือก 3/8 ไก่, ระยะเวลา (1/2/4 ชม.), ราคารวม, ปุ่มจองคิว / แจ้ง Facebook
- สถานะคิวลูกค้า: สถานะ, เวลาเหลือ, Room ID + password (ปุ่มคัดลอก), คำสั่งในเกม
- (อนาคต: EXP calculator แบบหน้าไก่เรนโบว์)

### 2.7 ตั้งค่า (Settings)
- **ฟาร์ม**: Auto Ready+Start, Auto Rejoin, Anti-AFK, Auto OK popup, อ่านคำสั่งแชท
- **Human-like**: หน่วง 180–420 ms, เดิน smooth, สุ่มจังหวะ/ตำแหน่ง, smoothing การหัน
- **Stealth/Transport**: โหมด input (CDP Input ต่อ page), ไม่เปิด devtools/debug port, แยก profile+browserId ต่อบัญชี

## 3. Flow หลัก

```
Operator: เพิ่มบัญชี (OAuth) → ตั้งคิว/กดเริ่ม → ระบบสร้างห้อง (หัวห้อง) → ปล่อยไก่ join+ready
        → ได้ Room ID/password → ส่งให้ลูกค้า → ลูกค้าเข้าห้องยิงไก่ → หมดเวลา → #E + ปิดห้อง → คิวถัดไป
```
- Operator แค่กดเริ่ม/หยุด — ไม่ต้องคลิกในหน้าต่างเกมเอง (input ผ่าน CDP Input ต่อ page §14)
- ลูกค้าได้ Room ID ทางแชท/หน้าเว็บ ไม่ต้อง login เข้าระบบเรา

## 4. สี / สถานะ
- ok = เขียว (`ยืนไก่`, `กำลังเช่า`), warn = เหลือง (`ใกล้หมด`, `รอพร้อม`), bad = แดง (`รีสตาร์ท`, `ถูกแบน`), info = ฟ้า (`รอคิว`), dim = เทา (`ว่าง`)
- ธีมมืด (`#0b0d12` bg / `#151923` card / `#5b8cff` accent)

## 4.5 อัปเดต v0.2 (2026-12-24) — แยก 2 ฝั่งใน sidebar

ต้นแบบใน `uxui-prototype.html` แยกเป็น 2 กลุ่มตาม `CUSTOMER-FLOW.md`:

**แอดมิน (Operator)**: แดชบอร์ด · ออเดอร์/คิว (state machine + auto queue) · Allocator (จับคู่บอท↔ออเดอร์) · บอท · บัญชี (FARM/CUSTOMER) · กิจกรรม · ตั้งค่า (room_name_template `#K-{seq}`, seq, channel, password policy, warm_pool_min, SELF timer rule, ASSISTED toggle)

**ลูกค้า (Portal)**: 1 เข้าสู่ระบบ (email/Discord) → 2 แพ็กเกจ (3/8 ไก่ + โหมด) → 3 ตั้งค่าออเดอร์ (โหมด SELF/ASSISTED, ระยะเวลา, ชื่อห้อง default/custom, บัญชีฝากปั้ม, ราคารวม) → 4 สถานะออเดอร์ (timeline + การ์ดห้อง: Server/Channel, ชื่อห้อง, Room ID, Password, timer, ปุ่มคัดลอก, ต่อเวลา/หยุด) → 5 ประวัติ

## 5. ที่ยังไม่ทำในต้นแบบ
- หน้า agent tray จริง, หน้า login/license, หน้า error/empty state
- responsive mobile ของหน้าลูกค้า (prototype ย่อได้แค่ breakpoint เดียว)
- การเชื่อมข้อมูลจริง (ตอนนี้เป็น mock data)

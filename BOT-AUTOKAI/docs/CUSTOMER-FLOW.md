# BOT-AUTOKAI — ฝั่งลูกค้า / ฝั่งแอดมิน + โลจิกการจอง การจัดสรรบอท และการสร้างห้อง

> วันที่: 2026-12-24
> ต่อจาก: `docs/PLAN.md` (สถาปัตยกรรม), `docs/UXUI.md` (ต้นแบบจอ)

---

## 1. แยก 2 ฝั่ง

| | ฝั่งลูกค้า (Customer Portal) | ฝั่งแอดมิน (Operator Dashboard) |
|---|---|---|
| ใครเข้า | ลูกค้า login เว็บ | เจ้าของระบบ (เรา) |
| หน้า | Login → เลือกแพ็กเกจ → สร้างออเดอร์ → สถานะ/ห้อง/เวลา → ต่อเวลา → ประวัติ | แดชบอร์ด fleet, คิว/ออเดอร์, บัญชี, บอท, ตั้งค่า, log |
| สิทธิ์ | เห็นแค่ order ของตัวเอง; เห็น Room ID/pw เมื่อสถานะ `ACTIVE` | เห็นทุกอย่าง, override ได้ทุก state, ตั้งค่า template/ราคา |
| สื่อสาร | WS/SSE ต่อ order (order_update, room_ready, expiry_warning) | WS fleet events + alert |

ทั้งสองฝั่งคุยกับ **Orchestrator (Go)** ตัวเดียว — เป็นเจ้าของ state ทั้งหมด (single source of truth):
`Customer → API/WS → Orchestrator → (WS) → Agents (Rust) → Bot Brain (JS)`

---

## 2. หน้าจอฝั่งลูกค้า (screens)

1. **Login / ลงทะเบียน** — อีเมล หรือ Discord OAuth (ใช้ identity เดียวกันก็ได้)
2. **แพ็กเกจ** — การ์ด `3 ไก่` / `8 ไก่` + ระยะเวลา (1/2/4 ชม.) + ราคา
3. **ตั้งค่าออเดอร์**
   - เลือกโหมด: **ปั้มเอง (Self)** / **ฝากปั้ม (Assisted)**
   - ระยะเวลา
   - ชื่อห้อง: ใช้ค่าเริ่มต้น หรือกำหนดเอง (optional)
   - โหมด Assisted → เลือก/เพิ่ม "บัญชีที่จะฝากปั้ม" (Discord OAuth ครั้งเดียว)
   - ช่องทางจ่าย / ยอดเงิน
4. **สถานะออเดอร์** — timeline + การ์ดห้อง (เมื่อ `ACTIVE`):
   - Server / Channel, ชื่อห้อง, **ID ห้อง**, **รหัสห้อง**, เวลาเหลือ, ปุ่มคัดลอก
   - คำสั่งในเกม (`#W #E #FR ...`) + ปุ่ม ต่อเวลา / หยุด
5. **ประวัติ / ใบเสร็จ**

---

## 3. หน้าจอฝั่งแอดมิน (เพิ่มจากต้นแบบเดิม)

- **คิว/ออเดอร์**: ใครรออยู่, กำลังจัดสรรบอทตัวไหน, override (hold/resume/cancel/reassign)
- **Allocator view**: เห็นว่าออเดอร์นี้ดึงบอทตัวไหน หัวห้องคือใคร อยู่เอเจนต์/machine ไหน
- **Settings**: `room_name_template`, `room_password_policy`, `default_server_channel`, ราคา, `warm_pool_min` ฯลฯ
- **Assisted config**: เปิด/ปิดโหมดฝากปั้ม, ต้นทุน/เวลาต่อรอบ, กติกา human-like

---

## 4. Entities (data model)

```
Customer   { id, auth, display_name, discord, balance, created_at }
Package    { id, bots:int(3|8), duration_min, price, modes:[SELF,ASSISTED] }
Order      { id, customer_id, package_id, mode, duration_min,
             room_name_pref?, account_ref?,             # ASSISTED: บัญชีลูกค้า
             status, price, paid, start_at?, assigned_room_id,
             created_at, activated_at, expires_at }
Room       { id, code,                    # #K-204
             order_id, head_bot_id, member_bot_ids[],
             game_room_id, game_room_pw, server_channel,
             state, created_at, started_at, expires_at }   # started = clock เริ่ม
Bot        { id, agent_id, account_id, status, lock_order_id? }
Agent      { id, machine, online, slots }
Account    { id, kind: FARM|CUSTOMER, discord_id, browser_id, proxy,
             status: FREE|IN_USE|BANNED }
```

---

## 5. Order state machine

```
CREATED ──pay──▶ CONFIRMED ──(มี resources?)──▶ QUEUED ──▶ ASSIGNING ──▶ PROVISIONING
                                                               │              │
                                                               │              ├─ fail ─▶ retry (≤2) ─▶ FAILED(refund)
                                                               ▼              ▼
                                                              รอคิว          ACTIVE ──▶ EXPIRING ──▶ ENDING ──▶ CLOSED
                                                                              ▲  │            (T-5m แจ้ง)
                                                                              │  └─ extend ──┘ expires_at += duration
                                                                              └── cancel/stop early (admin/ลูกค้า)
```

| state | ลูกค้าเห็น | ระบบทำ |
|---|---|---|
| `CREATED` | รอชำระเงิน | — |
| `CONFIRMED` | ยืนยันแล้ว | ตรวจ resources; ถ้าไม่พอ → `QUEUED` (FIFO) |
| `QUEUED` | รอคิว + เวลารอโดยประมาณ | รอ event `bot.released`/`agent.online` → allocate อีกครั้ง |
| `ASSIGNING` | กำลังจัดสรรบอท | allocator (atomic lock) เลือกบอท N ตัว + ตั้งหัวห้อง |
| `PROVISIONING` | กำลังสร้างห้อง | ส่งคำสั่ง agent: start/login → head `room.create` → รอ `room.created` → member `join` + `ready` |
| `ACTIVE` | โชว์ Server/Channel, ชื่อห้อง, ID, รหัส, เวลาเหลือ | เริ่มจับเวลา; นับถอยหลัง; แจ้งเตือน T-10/T-5/T-1 นาที |
| `EXPIRING` | ใกล้หมด + ปุ่มต่อเวลา | T-5m แจ้ง |
| `ENDING` | กำลังปิด | head สั่ง `#E` → ไก่ออก → ปิดห้อง → ปล่อยบอทคืน pool |
| `CLOSED` | ประวัติ/ใบเสร็จ | ปิด order |
| `FAILED` | แจ้ง + คืนเงิน | retry ไม่ผ่าน → FAILED → refund |
| `CANCELLED` | ยกเลิก | ก่อน `PROVISIONING` เท่านั้น (คืนเงินเต็ม) |

---

## 6. Allocator logic (เลือกจอ/บอทที่ว่าง)

Trigger: order `CONFIRMED` หรือมี bot/agent ว่างใหม่.

```
need = order.package.bots                # 3 หรือ 8
exclude = accounts/agents ที่ BANNED / unhealthy
candidates = Bot[] where status==IDLE AND agent.online AND account.status==FREE
             AND agent ไม่ติด cooldown (เช่น เพิ่งแบน)

ถ้า candidates.size < need → คงสถานะ QUEUED (FIFO) + แสดงคิว
ถ้าพอ:
  1. จัดกลุ่ม prefer อยู่ machine/agent เดียวกัน (ping ต่ำ) → ถ้าไม่พอ ค่อยข้าม agent
  2. กัน 1 ตัวเป็น head_bot: prefer account ที่มี boost premium (ถ้ามี), uptime สูงสุด, ไม่เพิ่ง crash
  3. atomic transaction: lock ทุกตัว (status=ASSIGNED, lock_order_id=order.id)
     → กันอยู่ concurrent order อื่นมารวมตัวเดียวกัน (CAS)
  4. สร้าง Room record: code = Templating(seq) → #K-204
  5. order → PROVISIONING; ส่งคำสั่ง provisioning
```

- **Warm pool**: เก็บบอทที่ login ค้าง lobby ไว้ `warm_pool_min` ตัว → provisioning เร็ว (ไม่ต้อง login ใหม่)
- **failover**: ระหว่าง `ACTIVE` ถ้าบอทตัวไหนตาย → allocator หา bot ว่างตัวใหม่มาลงแทน (join ห้องเดิม) โดยไม่ปิด order; ไม่มีตัวแทน → alert admin

---

## 7. Room naming + password

- **Template (ค่าเริ่มต้นตั้งได้ที่ Settings)**: `room_name_template = "#K-{seq}"` → `#K-201`, `#K-202`, ...
  - `seq` = counter ต่อ prefix เก็บใน DB (ไม่ reuse เลขห้องที่ยัง active)
  - prefix เปลี่ยนได้ (เช่น `PB`, `N` ตามแบบที่ลูกค้าเห็น)
- **ลูกค้ากำหนดเองได้**: `room_name_pref` (max length ~20, ตัวอักษรที่เกมรับ) — ถ้าชนชื่อห้อง active → เติม suffix `-2` หรือปฏิเสธแจ้งลูกค้า
- **Password**: `auto` (สุ่ม 4 หลัก) หรือลูกค้าตั้งเอง; เก็บใน Room record และโชว์ในหน้า order
- **Server/Channel**: `default_server_channel` ใน Settings; admin เปลี่ยนต่อออเดอร์ได้; head bot ส่งค่าตอน `room.create`

---

## 8. Provisioning sequence (ลำดับจริง)

```
ลูกค้า                 Orchestrator                 Agents / Bots (in game)
  │ POST /orders          │                              │
  │──────────────────────▶│ CONFIRMED → ASSIGN          │
  │                       │ lock bots N ตัว + head       │
  │                       │──────── start/login ────────▶│ (warm = อยู่ lobby แล้ว)
  │                       │◀─────── bot.state=lobby ─────│
  │                       │──── room.create(head, name,  │
  │                       │     pw, slots=N, channel) ──▶│ head_bot สร้างห้องในเกม
  │                       │◀── room.created(roomId) ─────│
  │                       │──── join(roomId, pw) ───────▶│ สมาชิกทุกตัว join + ready
  │                       │◀──── all_ready ──────────────│
  │  WS room_ready        │ store game_room_id/pw/server │
  │◀──────────────────────│ Room 상태 = ACTIVE, started_at = now
  │  (โชว์การ์ดห้อง)        │                              │
  │ [SELF] ลูกค้าเข้าเกมเอง  │                              │
  │ [ASSISTED] head สั่งเริ่ม │                              │
  └───────────────────────┴──────────────────────────────┘
```

- **Timeout**: each step ≤ ~15–20s; `room.create` fail → retry ≤2 (เปลี่ยน head ได้) → `FAILED` + refund + alert admin
- **Self vs Assisted**:

| | ปั้มเอง (SELF) | ฝากปั้ม (ASSISTED) |
|---|---|---|
| ใครอยู่ในห้อง | ลูกค้า (บัญชีตัวเอง) + ไก่ N ตัว | บอทเล่นบัญชีลูกค้า (shooter) + ไก่ N ตัว |
| ต้องมี account ลูกค้าใน pool | ไม่ | ใช่ (เพิ่ม/OAuth ครั้งเดียว) |
| สิ่งที่ลูกค้าเห็น | การ์ดห้อง + วิธีเข้า | การ์ดห้อง + สถานะ/EXP (ไม่ต้องเข้าเอง) |
| ต้องใช้ input layer (§10) | ไม่ (อีกฝั่งเป็นลูกค้าเล่นจริง) | ใช่: เดิน/หัน/ยิง human-like |
| เวลาเริ่มนับ | ตอน `ACTIVE` (หรือตอนลูกค้า join — config) | ตอน `ACTIVE` |

---

## 9. Timer / expiry / extend

- `expires_at = started_at + duration_min` (นับตอน `ACTIVE`)
- แจ้งเตือน WS: T-10m, T-5m, T-1m (หน้า order + ลูกค้าเห็นปุ่มต่อเวลา)
- หมดเวลา: `ENDING` → head bot `#E` (ไก่ออกจากห้อง) → ปิดห้อง → ปล่อยบอทเป็น `IDLE` (ยัง warm lobby) → `CLOSED`
- **ต่อเวลา**: `POST /orders/:id/extend {duration_min}` → ชำระ → `expires_at += duration_min`; ถ้ากำลัง `EXPIRING` ต่อกลับเป็น `ACTIVE`; ถ้า `CLOSED` ต้องสร้างออเดอร์ใหม่
- **หยุดก่อนเวลา**: ลูกค้า/admin สั่ง → `ENDING` (ไม่คืนเงินถาวร หรือคืนตามนโยบาย — ตั้งใน Settings)

---

## 10. API (โครง)

**Customer**
```
POST /api/auth/login                 # email หรือ discord oauth
GET  /api/packages
POST /api/orders        { package_id, mode, duration_min, room_name?, start_at?, account_ref? }
GET  /api/orders/:id
POST /api/orders/:id/extend { duration_min }
POST /api/orders/:id/cancel
WS   /ws/customer?token=...          # events: order_update, room_ready, expiry_warning, closed
```
**Admin**
```
GET  /api/admin/fleet
GET  /api/admin/orders?status=...
POST /api/admin/orders/:id/{hold|resume|cancel|reassign-head}
GET  /api/admin/allocator            # bot↔order mapping
PATCH /api/admin/settings            # room_name_template, password policy, channel, pricing, warm_pool_min
GET/PATCH /api/admin/accounts        # pool
```

---

## 11. Edge cases / กติกา

1. **บอทไม่พอ** → `QUEUED` FIFO; แสดงเวลาโดยประมาณ; admin เห็น queue
2. **บอทตาย/หลุดระหว่าง ACTIVE** → auto-replace โดยบอทว่าง (join ห้องเดิม) ถ้าไม่มี → alert admin
3. **room.create fail** → retry เปลี่ยน head ≤2 → `FAILED` + refund
4. **ชื่อห้องชน** → suffix หรือแจ้งลูกค้าเลือกใหม่
5. **ลูกค้าไม่เข้าเกม (SELF)** → เวลาเดินอยู่; แสดงแจ้งเตือน; admin ขอปิดได้
6. **บัญชีโดนแบน** → account `BANNED` + profile ทิ้งถาวร (ไม่ reuse), ถ้าอยู่ระหว่าง order → replace bot
7. **ลูกค้าฝากบัญชีใน ASSISTED** → ต้อง isolate profile + browserId ต่อบัญชี (ดู PLAN §9)
8. **ออเดอร์ซ้อน** → ลูกค้าคนเดียวมีหลาย order ได้ (ห้องคนละห้อง ห้ามใช้บอทตัวเดียวกัน)
9. **จ่ายเงินไม่สำเร็จ** → `CREATED` ปิดตัวเองหลัง TTL
10. **Start time ล่วงหน้า** → `start_at` → `QUEUED` จนถึงเวลา

---

## 12. ยังต้องตัดสินใจ

- ช่วงเริ่มนับเวลาใน SELF: นับจาก `ACTIVE` (ห้องพร้อม) หรือรอลูกค้า join ก่อน
- Assisted: บัญชีลูกค้าเก็บแบบไหน (session cookie จาก OAuth / ให้ลูกค้า paste token / ต้อง login ใหม่ทุก order)
- นโยบายคืนเงินเมื่อหยุดก่อนเวลา / FAILED
- ราคาและแพ็กเกจจริง (3/8 ไก่, ต่อชั่วโมง)

---

## 13. หัวหน้ากลุ่ม (Head Bot) + server restart / auto-recreate

### ในกลุ่มบอทมีหัวหน้า 1 ตัวเสมอ
- ทุก order = 1 กลุ่ม: **head bot (1 ตัว) + member bots (N-1 ตัว)** — head ถูกเลือกตอน `ASSIGNING` (uptime สูงสุด, ไม่เพิ่ง crash)
- หน้าที่ head:
  - สร้างห้องในเกม (`room.create`: ชื่อห้องตาม template/ลูกค้า, รหัส, slot, channel)
  - คุม `ready` ของสมาชิก + กด `start`
  - สั่ง `#E` ตอน `ENDING`
  - แจ้ง room id/password กลับ orchestrator ทุกครั้งที่ห้องถูกสร้างใหม่

### ใครสร้างห้อง — bot สร้าง ไม่ใช่ลูกค้า (ตัดสินใจ)
| ทาง | ใช้ได้ไหม |
|---|---|
| **head bot สร้างห้อง** ✅ | SELF + ASSISTED ทำงาน auto ได้ ไม่ต้องรอลูกค้าออนไลน์; ห้องมีชื่อ/รหัสตาม template; restart แล้วสร้างใหม่เองได้ |
| ลูกค้าสร้างห้องให้ bot join ❌ | ต้องรอลูกค้าเข้าเกม/ส่ง room id — ขัดกับ auto; ASSISTED ลูกค้าไม่เข้าเกมเลย |

### Server restart / หลุดทั้งห้อง — ลำดับการกู้
```
agent ทุกตัว eventsession/ws closed (state != IN_MATCH)
  → orchestrator ตั้ง Room.state = RECONNECTING (order ยังไม่ปิด; timer freeze ทันที)
  → ทุกบอท reconnect/login ใหม่แบบ backoff (2s→5s→10s, สูงสุด 60s)
  → รอ lobby พร้อม (warm pool)
  → head bot สร้างห้องใหม่ (ชื่อเดิม template, รหัสใหม่/auto)
  → ได้ roomId ใหม่ → orchestrator update Room.game_room_id/pw
  → push WS order_update 🔁 พร้อมห้องใหม่ให้ลูกค้า (หน้า status เปลี่ยน)
  → members join + ready → ACTIVE อีกครั้ง, timer เดินต่อ
```
- **Head bot ตาย/หลุดค้าง**: orchestrator **promote** สมาชิกที่เหลือ 1 ตัวเป็น head → ตัวใหม่สร้างห้องใหม่ → ที่เหลือ join
- **server ล่มทั้งระบบ**: ทุกบอท fail → global backoff + alert admin; เมื่อ server กลับมา ลำดับเดิม (head สร้างห้อง)
- **timer (ตัดสินใจแล้ว 2026-12-24)**: ระหว่าง `RECONNECTING` → **freeze timer** (หยุดนับ) ชดเชยลูกค้า; ต่อเมื่อกลับมา `ACTIVE` (`expires_at += downtime`) — ไม่มีตัวเลือกให้ปิดใน Settings
- **notification**: ลูกค้าเห็น banner "ห้องถูกสร้างใหม่ — Room ID ใหม่: …" + push

---

## 14. ASSISTED — ลูกค้าส่งอะไร และหน้าจอ live mirror + ควบคุม

### 1) ลูกค้าเชื่อมบัญชีได้ 2 วิธี
เกมมี 2 ทาง login (ยืนยันจาก `accountApi-*.js`: `/api/login`, `/api/register`, `/api/discord/login`, `/api/discord/register`, `/api/discord/link`):

| วิธี | ข้อมูลที่ลูกค้าส่ง | การเก็บ |
|---|---|---|
| **A. Discord OAuth** | ไม่ส่งรหัส — กด "เชื่อมต่อ Discord (OAuth)" → authorize | session/`pb.session` ลง profile แยกของบัญชี |
| **B. Username / Password** (บัญชีเกมแบบเก่า) | ชื่อผู้ใช้ + รหัสผ่าน (ช่อง password) | เก็บ **เข้ารหัส AES-GCM** ใน account pool (key แยก OS keychain) · แสดงแบบปิด · ใช้เฉพาะตอน login · ลบได้หลังจบ order |

- **B (user/pass)**: agent กรอกฟอร์ม login ของเกม (หรือเรียก `/api/login` ผ่านหน้า) → ได้ session `pb.session` เก็บใน profile; ครั้งถัดไปใช้ session ก่อน ถ้าหมดอายุค่อย login ด้วยรหัสที่เก็บไว้
- **A (OAuth)**: ลูกค้ากด authorize ในเบราว์เซอร์ตัวเอง → callback `/?code=...&state=...` → แลก session → เก็บใน profile
- ทั้งสองแบบ: **1 บัญชี = 1 profile + browserId คงที่ + proxy แยก**
- ระหว่างออเดอร์ ASSISTED: ลูกค้าห้าม login เล่นบัญชีเดียวกันจากที่อื่น (2 session ชนกัน)
- session หมดอายุ → ระบบแจ้งลูกค้า (banner หน้าสถานะ) ให้ re-auth หรือ login ใหม่ด้วยรหัสที่เก็บไว้
- รหัสผ่านห้ามอยู่ใน log/URL/plaintext file — เข้ารหัสเท่านั้น

### 2) หน้าจอ mirror (ลูกค้าดูบัญชีตัวเองเล่น)
- agent (Rust) จับภาพ WebView2 ของบัญชีลูกค้า: `CapturePreviewAsync` หรือ CDP `Page.captureScreenshot` → JPEG
- ส่งเฟรมผ่าน WS: `agent → orchestrator → /ws/customer (order owner)` เท่านั้น (สิทธิ์ตาม order)
- ฝั่ง portal เล่นใน `<canvas>`/`<img>` — ค่าเริ่มต้น **1 fps** (กดขยายเต็มจอได้); เพิ่มได้ถึง ~3–5 fps ถ้าต้องการ
- หนึ่ง order = หนึ่งสตรีม (เฉพาะ shooter = บัญชีลูกค้า) — bandwidth ~30–80 KB/เฟรม
- ระหว่าง stream: โชว์สถานะบอท (`IN_MATCH`, script farm-A), แมตช์ #, kill, EXP ประมาณ

### 3) ควบคุมหน้าจอจาก portal (manual override)
- ค่าเริ่มต้น = **ดูอย่างเดียว**
- ปุ่ม "ขอควบคุมด้วยมือ": 
  1. orchestrator สั่ง shooter bot `pause script` (หยุดส่ง input)
  2. portal ส่ง click/move/key จาก `<canvas>` → WS → orchestrator → agent → **CDP `Input.dispatchMouseEvent` / `dispatchKeyEvent`** เข้าหน้าเกมของบัญชีลูกค้า (trusted, isTrusted=true, ไม่ต้องมี focus)
  3. ปุ่ม "คืนให้บอท" → resume script
- ต้องมี lock: ระหว่าง manual override ห้าม script ทำงานพร้อมกัน (กัน input ชน)
- ถ้าใช้ desktop แยก/SendInput แทน CDP Input → manual override ต้องส่งต่อเป็น SendInput ไป desktop ของบอท (ทำได้ แต่ซับซ้อนกว่า)

---

## 15. ฝั่งลูกค้า — สั่งการ shooter (เดิน / หัน / ยิง)

- อยู่ในหน้าสถานะออเดอร์ (ASSISTED) — การ์ด "สั่งการ shooter"
- ปุ่ม:
  - เดิน: ▲ KeyW / ◀ KeyA / ▼ KeyS / ▶ KeyD (กดค้าง = hold)
  - หันหน้า: ซ้าย/ขวา (lookDX ∓60), เงย/ก้ม (lookDY ∓40)
  - ยิง: `ยิง` (Mouse0 hold 350ms), `เล็ง` (Mouse2), `ปาระเบิด` (#BM)
  - `หยุด` (release all keys) / `คืนให้บอท` (resume script)
- การทำงาน: portal → WS → orchestrator → agent → **CDP Input** dispatch เข้าหน้าเกมของบัญชีลูกค้า (trusted, ไม่ต้อง focus)
- ระหว่างสั่งด้วยมือ: script หยุดชั่วคราว (lock) จนกด "คืนให้บอท"
- SELF: ลูกค้าเล่นเองจาก Room ID/pw; ใช้คำสั่งแชทในเกม `#FR #D #A #M #BM` แทน

### 15.1 คำสั่งแชทที่ลูกค้า (SELF) ใช้สั่งบอทได้

| คำสั่ง | ทำงาน |
|---|---|
| กระซิบ `#W` หาหัวห้อง | ขอให้ไก่ย้ายหัวห้อง/ให้ยิง (อยู่ทีมแดง) |
| `#E` | สั่งไก่ออกจากห้อง |
| `#FR` | สั่งให้ไก่ยิงปืน |
| `#R` / `#S` / `#Y` | กดพร้อมแบบสุ่ม / ตลอด / ไม่กด |
| `#D` / `#A` / `#M` / `#BM` | ชิดขวา / ชิดซ้าย / อยู่เฉย / ปาระเบิด |

- ลูกค้าพิมพ์ในช่องแชทของเกม (หรือกด chip คัดลอกจากหน้าสถานะออเดอร์ `#chat-cmds`)
- orchestrator/head bot อ่านข้อความแชทในห้อง (ผ่าน DOM/AX ของหน้าเกม) → ตรวจว่าเป็นคำสั่งของห้องตัวเอง → ส่งคำสั่งไปไก่ทุกตัวผ่าน CDP Input
- `#W` = กระซิบกับหัวห้อง (ทำงานเฉพาะทีมแดง ตามกติกาเกม)
- คำสั่งจะทำงานเฉพาะเมื่อขึ้นต้นด้วย `#` + code ที่รู้จัก; ข้อความอื่นไม่ทำอะไร

### 13.1 หลุดทั้งห้อง — ASSISTED vs SELF

- **ASSISTED (ฝากปั้ม)**: บัญชีลูกค้าถูกเล่นโดย agent ของเรา (shooter) เหมือนบอทตัวอื่น → หลุดแล้ว **reconnect + head bot สร้างห้องใหม่ + shooter (บัญชีลูกค้า) join เอง + ไก่ join + script เล่นต่อ** โดยลูกค้าไม่ต้องทำอะไร (portal แจ้ง Room ID ใหม่ / สถานะ)
- **SELF (ปั้มเอง)**: ลูกค้าเป็นคนเล่นเอง (client ของลูกค้า ไม่ใช่บอทเรา) → หลุดและห้องถูกสร้างใหม่ได้ Room ID/pw ใหม่ → ต้อง **push แจ้งลูกค้าให้เข้าใหม่ด้วยรหัสใหม่** (portal banner + notification); บอทฝั่งเราสร้างห้อง + ไก่รอ ready เอง
- timer: freeze ระหว่าง `RECONNECTING` ทุกโหมด (ชดเชย) — §13

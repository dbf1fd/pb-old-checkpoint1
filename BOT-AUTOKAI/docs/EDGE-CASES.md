# BOT-AUTOKAI — Edge cases / Popup / Auto-click checklist (ครบจบทีเดียว)

> วันที่: 2026-12-24
> หลัก: Zero-Injection (§16 PLAN) · ทุกการกระทำเป็นการอ่าน DOM/AX + `Page.captureScreenshot` + ส่ง `CDP Input` (trusted) เท่านั้น
> หลักการตัดสิน: **popup ที่รู้จักใน allowlist → กดเอง; popup แปลกหน้า → ไม่กดมั่ว → screenshot + alert admin**

---

## 1. หลักการ auto-click popup (central "PopupHandler")

1. ทุก 500–1000 ms: อ่าน `Accessibility.getFullAXTree` / `DOM` (dialog/modal) + screenshot ตรวจว่ามี modal
2. จับคู่ **rule table** (ข้อความ/role/ปุ่ม) → action:
   | rule | ตัวอย่างข้อความในเกม | ปุ่มที่กด | หมายเหตุ |
   |---|---|---|---|
   | `dismiss-ok` | OK, ตกลง, ยืนยัน, Close, ปิด, รับ, รับรางวัล, Continue | ปุ่ม confirm | popup ทั่วไป (ยศ/เลเวล/รางวัล/แจ้งเตือน) |
   | `login-bonus` (multi-step) | daily login, เช็คอิน, ของขวัญรายวัน | 1) กด **รับ/รับรางวัล** → 2) รอ state เปลี่ยน → 3) กด **X / ปิด / Close** ของ popup → 4) ยืนยัน modal หายจริง (loop จนไม่เหลือ modal, สูงสุด 5 รอบ) | อย่ากดซื้อ/เติมเงิน; "รับ" อย่างเดียวไม่ปิดหน้าต่าง |
   | `result-return` | จบแมตช์ / Result / Scoreboard | OK / กลับ lobby / ต่อไป | ดู §4 |
   | `ready-countdown` | `STR_TBL_GUI_READY_NOTICE_START_COUNTDOWN` / `PRE_GAME_START_ALARM` | รอ (ไม่กด) | countdown เริ่มเกมเอง |
   | `countdown-aborted` | `...COUNTDOWN_ABORTED` / `_BY_ROOM_MASTER` | OK → กลับ ready | head ต้องกด ready/start ใหม่ |
   | `kick-by-vote` | `STR_ACK_FORCIBLYREMOVE_KICKED_BY_VOTE` / `HUD_FORCIBLYREMOVE_RESULT_*` | OK → leave room → rejoin/เปลี่ยน ห้อง | โดนโหวตเตะ (stranger) |
   | `room-full / join-fail` | ห้องเต็ม / รหัสผิด / ห้องปิด | ปิด → join ใหม่/สร้างใหม่ | retry |
   | `maintenance` | ปิดปรับปรุง / maintenance | ปิด → รอ + `RECONNECTING` | timer freeze |
   | `session-expired` | หมดอายุ / login ใหม่ | ปิด → แจ้งลูกค้า re-auth | ห้ามเดารหัส |
   | **`unknown`** | ไม่ตรง rule ใด | **ห้ามกด** → screenshot + alert admin | admin กดจาก dashboard (manual override) |
3. **ห้ามกดโดยเด็ดขาด**: ปุ่มซื้อ/เติมเงิน/ใช้ไอเทมที่เสียเงิน, ปุ่มแชร์/บุ๊กมาร์ก, ปุ่มสมัคร/ลิงก์นอก, ปุ่มลบ/ส่งของ, ปุ่มยอมรับข้อตกลงที่เปลี่ยนบัญชี, ฟอร์มแก้ชื่อ/ข้อมูลส่วนตัว
4. กดด้วย `CDP Input.dispatchMouseEvent` ที่พิกัดกลาง element จาก `DOM.getBoxModel`/bounding rect (trusted, ไม่ต้อง focus); หลังกดรอ state เปลี่ยนแล้วอ่านใหม่
5. **rule แบบหลายขั้นตอน (sequence)**: rule เก็บ `steps[]` เช่น `[click "รับ", wait 600ms, click close]` — หลังทุก step ตรวจ modal ใหม่; จบเมื่อไม่มี modal หรือครบ 5 รอบ; ถ้ายังเหลือ modal → ตาม unknown rule
6. **ปุ่ม X ปิด**: หาในลำดับ — `aria-label`/`title` (`close`, `ปิด`), `button` ที่มี text `× X ✕`, element `.close`/`.btn-close` ใน dialog, icon button มุมบนขวาของ dialog; สุดท้าย fallback = พิกัดมุมบนขวาของ dialog bounding box (offset −14, +14) — กดทีละวิธี + ตรวจว่า modal หายจริง
7. ถ้า modal ปิดไม่ได้ใน 5 วิ → screenshot + retry; 3 ครั้งไม่ผ่าน → alert admin + หยุด order นั้น

---

## 2. Popup / dialog ที่ต้องรองรับ — รายการทั้งหมด

### 2.1 ก่อนเข้าเกม
- Cloudflare / challenge หน้าเว็บ → รอผ่านเอง (ห้าม automate)
- แจ้งประกาศ / announcement banner (`.announcementBanner` มีใน bundle) → ปิด (X/ยืนยัน)
- Login popup: daily reward/events/patch notes → **กดรับ → รอ → กด X ปิด** (loop จน modal หาย — ดู rule `login-bonus`)
- หน้าเลือก server / channel ไม่มีช่อง `EXPFARM` (server maintenance/rename) → retry + fallback index + alert
- ห้อง/server เต็ม (`room full`) → retry / ช่องสำรอง

### 2.2 Lobby / สร้างห้อง
- `Criar sala` → map/mode dialog → confirm; ชื่อห้องซ้ำ/ไม่ผ่าน validation → เติม suffix `-2` หรือใช้ default template
- error ข้อความจาก roomClient: "สร้างห้องไม่สำเร็จ: ห้องในช่องนี้เต็มแล้ว หรือกดสร้างถี่เกินไป รอสักครู่แล้วลองใหม่" → รอ ~2.5 วิ×3 retry (ตาม bundle มี retry 3 รอบ 2e3 ms + delay 2500)
- popup "room password" ตอน join (member bots) → พิมพ์รหัส
- "ถูกเชิญเข้า clan/friend" → ปฏิเสธ/ปิด
- "room master / หัวห้อง" เปลี่ยน: หัวห้อง = head bot; ถ้ามีคนขอเป็นหัวห้อง (`ROOM_REQUEST_MAIN_REQ 3611` — ตรงกับ `#W` กระซิบขอหัวห้อง) → นโยบายตาม setting: ให้/ไม่ให้ (ค่าเริ่มต้น: member ทั่วไป ดู §5)

### 2.3 ในห้องก่อนเริ่ม
- Ready countdown เริ่ม/ยกเลิก (`READY_NOTICE_START_COUNTDOWN`, `COUNTDOWN_ABORTED_BY_ROOM_MASTER`)
- `STR_TBL_GUI_READYROOM_STOP_GET_AWAY` / `STR_TBL_INGAME_HUD_READY_FOR_GAME` — สถานะพร้อม
- ผู้เล่นนอก (stranger) join:
  - ถ้า slot เหลือ: ปล่อย (เขามายิงไก่ = ลูกค้า)
  - ถ้าเป็นคนที่กำลัง vote kick (`STR_ACK_FORCIBLYREMOVE_*`) → ถูกเตะ → กลับเข้าใหม่ (rejoin) หรือถ้าซ้ำๆ → สร้างห้องใหม่
  - room เต็มเพราะ stranger → ตั้ง limit/slot lock ตอนสร้าง (room option) ถ้าเกมรองรับ; ไม่งั้นห้องใหม่
- popup vote kick ที่ initiator → ปฏิเสธ (`REJECT`)

### 2.4 ระหว่างแมตช์
- AFK kick / inactivity → anti-AFK (ขยับ/กดคีย์เบาๆ ตาม jitter)
- Respawning / death: ไก่ถูกยิง → ตาย → รอ respawn (ถ้าโหมดมี) — ไม่ต้องทำอะไร; ตรวจ state
- popup กลางเกม: reward/achievement/level-up → OK (dismiss-ok) แต่ **ไม่กด中断/leave**
- disconnect/network popup → ปิด → ตรวจ reconnect
- หมดเวลาแมตช์ / ครบเป้า → ไป result

### 2.5 จบแมตช์ (Result)
- Scoreboard/Result → `Continue`/`OK`/`กลับ lobby` → ไปหน้า room (AUTO)
- Level-up / rank-up / medal popup (`Auto OK`) → รับ + ปิด หลายอันเรียงได้ (loop จนไม่มี modal)
- "ใช้ไอเทม EXP?/รับรางวัล?" → ตาม allowlist เท่านั้น
- popup "ออกจากห้อง?" ถ้าเป็นระหว่าง result → OK (ออก); ระหว่างเกม → ยกเลิก
- หลังกลับ room: ทุกตัว ready ใหม่ → head bot กด `start` เมื่อครบ; ถ้า countdown abort → กด ready ใหม่
- ถ้าลูกค้า (SELF) ออก/หลุดหลังจบแมตช์ → รอ config `wait_customer_rejoin` (เช่น 60s) แล้วค่อย start ห้องถัดไป (ถ้าไม่กลับ → ตั้งค่า: เล่นต่อ/หยุด)

### 2.6 หลังออเดอร์
- `ending`: head `#E` / everyone leaves room → disband; ปลด bots → IDLE/warm lobby; ตรวจไม่มีห้องค้าง
- log ทุก auto-action: {time, bot, popup text, ปุ่มที่กด, screenshot path}

---

## 3. Room/Server edge cases

| สถานการณ์ | การจัดการ |
|---|---|
| server restart / ทุกตัวหลุด | `RECONNECTING` → timer freeze → reconnect backoff → head สร้างห้องใหม่ → join ใหม่ → push room id ใหม่ (§13) |
| head bot ตาย/หลุดค้าง | promote สมาชิกที่เหลือเป็น head → สร้าง/คุมห้องต่อ |
| head bot โดน vote kick | rejoin ทันที (มีรหัสห้อง); ถ้าไม่ได้ → สร้างห้องใหม่; สมาชิก join ตาม |
| ห้องหาย (master ออก / server ปิด) | head ตรวจ room state → สร้างใหม่ทันที |
| สร้างห้องถี่เกิน/ห้องเต็ม | retry 2.5s ×3 → เปลี่ยนช่อง/รอ → alert admin |
| server 001 / EXPFARM ไม่มี | fallback index (CH2) → ถ้าไม่เจอ → alert admin (ไม่เดา server อื่นเอง นอก config) |
| บัญชีลูกค้า session หมด | banner portal → ลูกค้า re-auth (OAuth/password) → agent login ใหม่ |
| บัญชีโดน flag/ban | หยุด order นั้นทันที + alert admin + ทิ้ง profile (ไม่ reuse) |
| หลายบอทเข้าห้องพร้อมกัน | join แบบ staggered 0.3–0.8 วิ ต่อตัว; ready หลังถึง room |
| หน้าเว็บ reload/อัปเดต bundle | รอ guard พร้อม แล้ว login/กลับห้องต่อ |

---

## 4. Match loop state (ฝั่ง agent — external)

```
LOBBY_READY → CREATED_ROOM → WAITING_MEMBERS → ALL_READY → STARTING
  → IN_MATCH → RESULT_SCREEN → (dismiss popups) → BACK_TO_ROOM → (loop)
  ↘ DISCONNECTED → RECONNECTING → REJOIN / RECREATE
  ↘ KICKED → REJOIN (มีรหัส) หรือ RECREATE
  ↘ ORDER_ENDING → LEAVE_ROOM → IDLE
```
- ทุก state มี timeout (เช่น WAITING_MEMBERS 60s, RESULT 30s) → เกิน → escalate
- popup handler ทำงานในทุก state (ยกเว้น rule ที่ห้ามกดระหว่าง IN_MATCH)

---

## 5. Setting ที่ต้องมี (admin)

- `auto_popup_rules` — เปิด/ปิดราย rule + allowlist text ของปุ่ม
- `unknown_popup_action` — `alert_only` (default) / `dismiss_first`
- `room_slot_limit` / `room_password_policy`
- `wait_customer_rejoin_sec` (SELF)
- `head_handover` — ให้ stranger เป็นหัวห้องได้ไหม (default ปฏิเสธ)
- `afk_action_interval_sec`
- `retry_limits` — room create / join / popup
- `screenshot_on_popup` (default เปิด, เก็บหลักฐาน)

---

## 6. สิ่งที่ห้ามทำ (ย้ำ)

- ❌ inject JS/DOM patch/synthetic event (§16)
- ❌ กดปุ่มเงิน/ซื้อ/ไอเทม/ลบ/ข้อมูลส่วนตัว
- ❌ เดา popup ใหม่เองโดยไม่มี rule (ให้ admin review)
- ❌ เข้าห้อง/server ที่อยู่นอก config
- ❌ ใช้ profile/บัญชีที่ banned ต่อ
- ❌ แชทสุ่ม/ตอบคำถามคนแปลกหน้าเป็น bot (ห้าม پاسخอัตโนมัตินอกจากคำสั่ง `#` ที่รู้จัก)

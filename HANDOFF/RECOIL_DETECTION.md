# RECOIL DETECTION — เซิร์ฟ/guard ไม่ให้ใช้ no-recoil ยังไง

สแกนจาก `guard-patched.js` (source จริง), `dump/guard-strings.txt`, และ strings ของ
`shootingpoint_runtime.exe`. คำตอบ: **มีตัวจับ no-recoil ฝั่ง client guard ชื่อ `recoil-tamper`**
และรายงานขึ้นเซิร์ฟเวอร์; อีกชั้นคือ license server ของ tool ที่อาจไม่เปิดฟีเจอร์ให้ตาม plan.

---

## 1. guard จับ no-recoil ยังไง (observed)

จาก `guard-patched.js` (ฟังก์ชัน `ClientSentinel`) — ค่าคงที่:

```
RECOIL_CLASSES   = Set { 3, 4, 10, 18 }   // ประเภท/คลาสอาวุธที่เช็ค (น่าจะปืนอัตโนมัติ)
RECOIL_FLOOR_DEG = 0.8                     // องศา recoil ขั้นต่ำ
RECOIL_MIN_SHOTS = 12                      // จำนวนนัดขั้นต่ำ
RECOIL_LOW_SHARE = 0.6                     // สัดส่วนขั้นต่ำ
```

ตรรกะ (ถอดจาก `[r(434)]` = `noteRecoil`):

```js
noteRecoil(weaponClass, verticalRecoilDeg, hidden) {
  if (hidden) return;
  if (!RECOIL_CLASSES.has(weaponClass)) return;
  if (!canSee || !isOpen) return;
  recoilShots++;
  if (verticalRecoilDeg < RECOIL_FLOOR_DEG) recoilLow++;   // นัดที่ recoil ต่ำผิดปกติ
}
```

ตอนตรวจ (ทุก ~250 ms):

```
if (recoilShots >= 12 && recoilLow >= recoilShots * 0.6)
    report("recoil-tamper", ...)
```

ข้อความที่รายงาน (จาก `guard-strings.txt`):

```
" automatic-weapon shots with the vertical recoil under "
" deg (no recoil)"
kind = "recoil-tamper"
```

ความหมาย: ถ้ายิงด้วยอาวุธคลาส {3,4,10,18} **ติดกัน ≥12 นัด** และ **≥60% ของนัดมี vertical recoil < 0.8°**
→ จัดเป็น no-recoil → ยิงรายงาน `recoil-tamper`.

> ตัวนับ `recoilShots/recoilLow` สะสมใน sentinel (ต่อ session/match) — ไม่ใช่ต่อนัดเดียว.
> no-recoil ที่ทำต่อเนื่องจะข้าม 12 นัดเร็วมาก.

## 2. รายงานไปไหน

- ผ่าน `sendCheatSelfReport` → opcode **9007** (`CHEAT_CLIENT_REQ`), body + HMAC trailer
  (`GUARD-PROTOCOL.md` §5), kind = `recoil-tamper`.
- เซิร์ฟเวอร์เป็นผู้ตัดสินว่าจะ kick/flag/ban.
- ใน repo นี้ `guard-patched.js` ถูก patch ให้ `sendCheatSelfReport` คืน `false` (ไม่ส่ง) —
  **ดังนั้นการเทสต์ด้วยไฟล์ patch จะไม่เห็นรายงาน**; guard จริงส่ง.

## 3. อีกชั้น: license server ของ tool

strings ของ `shootingpoint_runtime.exe`:

```
features
runtime_config / runtime_signature
plan (daily / weekly / monthly)
Missing or invalid signed runtime configuration
rcs_enabled / weapon_aware_rcs / rcs_strength
Enable recoil control / Recoil Control & Auto-Spray
```

แปลว่า tool รับ config ที่ **เซิร์ฟเวอร์ sign มา** (`runtime_config` + `features`) — ถ้า plan/license
ไม่เปิด RCS ค่า `rcs_enabled` ก็ถูกบังคับปิด. ดังนั้น "เซิฟไม่ให้ใช้" อาจหมายถึง:
1. **เกม** ไม่ให้ (guard `recoil-tamper` → รายงาน) หรือ
2. **license server ของ tool** ไม่เปิดฟีเจอร์ให้ตาม plan.

## 4. สรุปคำตอบ

- **ใช่ — no-recoil ถูกตรวจจับ.** guard มี `recoil-tamper` ชัดเจน: ≥12 นัด, ≥60% ต่ำกว่า 0.8°,
  อาวุธคลาส {3,4,10,18} → รายงาน 9007.
- รายงานถูก sign/HMAC และส่งขึ้นเซิร์ฟเวอร์; การโดนขึ้นกับ server (kick/flag/ban).
- tool เองก็มี license gating (`features`/`runtime_config`) — อาจปิด RCS ตาม plan.
- ถ้าจะลดความเสี่ยง: อย่าใช้ no-recoil; ถ้าจำเป็นต้องชดเชย ให้ชดเชยบางส่วนเพื่อให้ recoil ยัง ≥0.8°
  ใน ≥40% ของนัด และหลีกเลี่ยงคลาส {3,4,10,18} — แต่ยังเสี่ยงจาก server-side behavior + รายงานคน.
- ทางปลอดภัยสุด: **ESP/Radar อ่านอย่างเดียว** (ไม่แตะ recoil/aim).

## 5. ข้อจำกัด

- ตัวเลข 12/0.8/0.6/คลาส เป็นของบิลด์ `pb-guard-DPmxlZ0S` (2026-12-04); เกมอัปเดตอาจเปลี่ยน.
- ยังไม่ยืนยันว่า server ตอบอะไรหลังได้ `recoil-tamper` (kick/flag/ban) — ต้องดูฝั่ง server หรือทดสอบ
  บน throwaway account.
- `recoilShots` reset เมื่อใด (ต่อ match/sentinel) ยังไม่ยืนยัน 100% — โค้ดดูสะสมใน sentinel.
- ws capture ไม่มี string `recoil` เพราะ guard frame ถูกซ่อน/เข้ารหัสที่ชั้น wire (ดู `WS-FRAMING.md`).

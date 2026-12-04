# WS framing — shootingpoint.xyz (จาก ws_frames.jsonl, 2026-12-04)

ถอดจาก `ws_frames.jsonl` (243 `ws_msg`) โดยตรง. ตรวจด้วย PowerShell scan ที่ `C:\Users\YoruDekD\AppData\Local\Temp\opencode\wsscan*.ps1`.

## 0. ข้อจำกัดของ capture

- field `hex` ถูก cap ที่ 512 hex char (256 byte). ใช้ field `len` สำหรับขนาดจริงเสมอ.
- message ที่ `len > 256` จะเห็นแค่ header ของเฟรมแรก. เฟรมที่ต่อท้ายตรวจไม่ได้.
- endpoint: `/tcp?target=auth` (auth) และ `/tcp?target=game1` (game).

## 1. Text frame (JSON)

- ไม่มี header binary. ข้อความขึ้นต้นด้วย `{`.
- field `t` คือ type. ที่เห็น:
  - `{"t":"maintenance","enabled":false,"isGM":false}` (S>C)
  - `{"t":"enterTicket","pid":"<pid>","ticket":"<token>"}` (S>C)
  - `{"t":"enter","ticket":"<token>"}` (C>S)
- `ticket` เป็น base64url-like string. ยังไม่ decode.

## 2. Binary S>C (server → client)

```
u16LE  L            ความยาว body = L + 1
u16LE  op
u8[L+1] body        byte แรกของ body ใช้เป็น version/ค่าคงที่ (เช่น 2 สำหรับ 9097)
```

- เฟรมเดียว total = `L + 5`. ไม่มี trailer.
- ตัวอย่างยืนยันเต็ม: msg 42 `op=0x2389` (9097), `L=30`, total 35 = 4 + 31. body byte 0 = `02` (version), byte 1 = `00` (Prove), bytes 2..5 = `id`, bytes 6..21 = `nonce` (16). byte 22 = `pathLen` = 0. ที่เหลือเป็น 0 (realm, pick, padding). ตรงกับ `Ce()` ใน `GUARD-PROTOCOL.md` §2.
- message อาจมีหลายเฟรมต่อกัน. ตัวอย่าง msg 5 (104 byte) = เฟรม `L=70` (75 byte, op `0x0503`) + เฟรม `L=24` (29 byte, op `0x0425`). 75 + 29 = 104.

### 2.1 op ที่เห็น (S>C)

| op (hex) | dec | หมายเหตุ |
|---|---|---|
| 0x2389 | 9097 | attest request. decode ตรงกับ `Ce()` |
| 0x2387 | 9095 | `Ls` (asset-table verdict) ตาม `claude/pb-opcodes.md`. ยังไม่ decode body |
| 0x0902, 0x090f, 0x0919, 0x091d, 0x091f, 0x0960, 0x0425, 0x0503, 0x0e02 | — | ยังไม่ map |

## 3. Binary C>S (client → server)

```
u16LE  (0x8000 | L) บิตสูงเป็น flag ฝั่ง client
u8[L+1] payload     ไม่มี op ที่อ่านได้ใน plaintext
```

- เฟรมเดียว total = `L + 3`. ตรวจ 122/122 message ที่เป็น C>S binary. ไม่มีข้อยกเว้น.
- ขนาดที่เห็นบ่อย: 19 byte (`L = 16`). payload ดูสุ่มทุกครั้ง.
- byte สุดท้ายของ payload เป็น `00` ใน 115/122 message. ความหมายยังไม่รู้.
- ตัวอย่าง: `10 80 19 1c 8f 08 9d 50 04 7d 47 3c cd 0f b7 19 16 47 00`.

## 4. Guard ใน capture

- ค้นหา `guard-beat` (ASCII และ UTF-16LE), `v1 s=` และ `pb-ac` ใน hex ทั้ง 243 message. **ไม่พบเลย**.
- `guard-beat` ควรมาทุก 10 วินาทีตาม `GUARD-PROTOCOL.md` §6 และควรเป็น C>S. ไม่เห็นใน capture.
- ยังสรุปไม่ได้ว่าเป็นเพราะ (a) capture ไม่ได้ครอบ guard ที่ทำงาน, (b) payload C>S ถูกเข้ารหัสที่ชั้นอื่น, หรือ (c) เหตุผลอื่น.

## 4.5 ผล HP scan (ไม่พบ)

- `value-scan.mjs`: `first u8 110` → 0, `first u8 <78/45/37/76/77/41>` ตามลำดับ → 0 กับ 4 opcode.
- `first f32 110` → 0 กับ 4 opcode.
- สรุป: HP ไม่อยู่เป็นค่า u8/f32 ใน S>C 4 opcode ที่เห็นช่วงนั้น. ไม่ได้ตรวจ u16/u32 ตรง ๆ แต่ u8 ครอบ byte ต่ำของ u16 แล้ว.
- ที่ยังไม่ลอง: ค่าแบบ scaled/percent, C>S, socket อื่น (ยังไม่พบ RTCDataChannel ใน bundle).

## 5. ยังไม่ยืนยัน

- C>S payload เข้ารหัสหรือไม่ และที่ชั้นไหน. ถ้าใช่ `GUARD-PROTOCOL.md` §7 ต้องแก้ใหม่.
- ความหมายของ `0x8000` flag และ byte `00` ท้ายเฟรม C>S.
- op S>C ส่วนใหญ่ยังไม่ map.
- เฟรมที่ต่อท้ายใน message ที่ `len > 256` ตรวจไม่ได้จาก capture นี้.
- ยืนยันแล้วจาก live capture ใน lobby (§6): guard beat ไม่เห็นใน lobby.

## 6. Live capture ใน lobby (`ws_live.jsonl`, 150 s, passive)

- วิธี: CDP `Network.enable` อย่างเดียว ฟัง `Network.webSocketFrame*`. ไม่มี Runtime/Debugger/Console/Page, ไม่ evaluate. script: `C:\Users\YoruDekD\AppData\Local\Temp\opencode\wscap.mjs`.
- ไม่มี `Runtime.enable` จึงไม่มี console/debugger probe ที่ guard วัด.
- C>S ทั้งหมดเป็น 19 byte ทุก 30 s: `10 80 <b2> ...` (`b2` เปลี่ยนทุกครั้ง: 0x28, 0x2f, 0x04, 0x1c, 0x23, 0x2c). น่าจะ keepalive. ไม่มี op อ่านได้.
- S>C ที่เห็น framing ตรง `u16 L, u16 op, L+1 body` (total = L+5):
  - 154 byte: L=149, op `0x0e04` (3588)
  - 479 byte: L=474, op `0x0e0d` (3597), ซ้ำ 2 ครั้ง
  - 765 byte: L=760, op `0x0e0b` (3595)
  - op ตระกูล `0x0e0x` ปรากฏทั้งใน capture เดิม (`0x0e02`) และ lobby นี้.
- ไม่มี 9007 ใน C>S ตลอด 150 s. guard beat ควรเกิดทุก 10 s ถ้าทำงานใน lobby. ยังไม่ trace ว่า `start()` ของ guard beat ถูกเรียกเฉพาะตอนแมตช์หรือไม่.

## 7. Live capture ในแมตช์ (`ws_match.jsonl`, 120 s, passive, Network only)

- 272 frame: binary 270 (opcode 2), text 2 (opcode 1). ไม่มี JS evaluate.
- ไม่พบ `guard`, `v1 s=`, `pb-ac`, `beat` ใน binary เลย (ทั้ง S>C และ C>S).

### 7.1 Text (C>S, JSON)

- `{"t":"clientEvent","kind":"bb-m2"}` ที่ t=744.1
- `{"t":"clientEvent","kind":"bb-m3"}` ที่ t=804.1
- `bb-m2` มาพร้อมกับ 9097 (attest request) ที่ t=744.1. ความหมายยังไม่รู้.

### 7.2 S>C binary

| ความถี่ | frame | หมายเหตุ |
|---|---|---|
| ทุก 1 s | 25 byte, op `0x2350` (9040) | `L=20`. byte 4 = เวลาที่เหลือ mod 256, ลดทีละ 1 s. ยืนยันแล้วกับนาฬิกาในเกม (`match-timer.mjs`). byte 8/14 เพิ่มทีละ 1 ราว ทุก ~20 s. byte 18 เพิ่มเป็น step. ยังไม่รู้ความหมาย. |
| ~45 s | 35 byte, op `0x2389` (9097) | attest Prove (ดู §2). ตามด้วย C>S ~4 KB (9098 answer) ภายใน 0–50 ms |
| ~ตามที่ server ส่ง | 105, 14, 177, 35 byte | ยังไม่ map |

### 7.3 C>S binary

| ความถี่ | ขนาด (byte) | `b5` | หมายเหตุ |
|---|---|---|---|
| ทุก 0.5 s | 43 (120 ครั้ง) | `03` | `L=40`. ตัวหลักของ C>S ในแมตช์ ยังไม่รู้ว่าคืออะไร |
| ทุก ~10–11 s | 107 | `03` (ช่วงหลัง) / `05` (ช่วงแรก) | ผู้สมัครเป็น guard beat (ยังไม่ยืนยัน) |
| ทุก ~10–11 s | 115 | `09` → `07` → `05` | ผู้สมัครเป็น guard beat อีกชุด (ยังไม่ยืนยัน) |
| ~45 s | 3747 / 3763 / 4091 | `02` / `08` / `09` | 9098 answer (ตาม §2–3 ของ GUARD-PROTOCOL) |
| ไม่แน่นอน | 171 | `06` | ยังไม่ map |
| ~30 s | 19 | `08` | keepalive (ดู §6) |

- `b5` (byte index 5 ของ payload หลัง header 2 byte) คงที่ต่อชนิด frame ในหลายกรณี. ถ้าเป็น type byte ก็ใช้แยกชนิดได้. ยังไม่พิสูจน์.

### 7.4 ยังไม่ได้ทำ

- ยืนยันว่า 107/115 คือ 9007. ทางตรวจ: ถ้า `W0` payload = `35 + 2D` byte (D = จำนวนตัวอักษร `detail`), total = `37 + 2D`. 107 ⇒ D=35, 115 ⇒ D=39. ทั้งคู่อยู่ในช่วงที่ `Dt()` จะให้ได้. ต้องมี plaintext หรือ key ถึงจะยืนยัน.
- ที่มาของ `0x2350` timer และ `b5` ต้อง cross-check กับ state ในเกม.

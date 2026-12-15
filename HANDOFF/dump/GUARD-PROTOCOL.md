# Guard wire format — pb-guard-DPmxlZ0S (2026-12-04)

ถอดจาก `pb-guard-pretty.js` (root) โดยตรง. เลขบรรทัดอ้างอิงไฟล์นี้. ข้อที่ยังไม่ได้ตรวจอยู่ใน §8.

## 1. Domain separation

| opcode | ทิศทาง | ความหมาย | ตัวสร้าง/ตัวอ่าน |
|---|---|---|---|
| 9007 | client → server | cheat report + heartbeat (ลงลายมือ HMAC) | `w0()` + `W0(conn, 9007, frame)`; `d0` = 9007 (line 555) |
| 9097 | server → client | attest request (Prove/Locate/Dump) | `Ce(reader)` (line 1584) |
| 9098 | client → server | attest answer | `Ax(writer, result)` (line 1611) |

guard ไม่เข้ารหัส payload เอง. 9007 เป็น plaintext + HMAC trailer. ดู §5.

## 2. Attest request (9097) — `Ce()`

```
u8   version        = 2            (Cx, line 1529)
u8   op             0=Prove 1=Locate 2=Dump   (M, ตาม claude/pb-opcodes.md; ใช้จริงที่ line 1590, 1598)
u32  id             (readD)
u8[16] nonce        (B, line 1530)
u8   pathLen        <= 120         (g0, line 1537)
u8[pathLen] path    (readS)
u8   realm
u16  pick           (readH)
```
- ความยาวขั้นต่ำ = 10 + 16 bytes; ไม่ผ่านให้ `null` (line 1587).
- `Prove` ไม่ต้องมี path ที่ valid. `Locate` / `Dump` ต้องผ่าน `ge(path)` (line 1598).
- กฎ `ge(path)` (line 1545): `length <= 120`, regex `^bundle/[A-Za-z0-9._\-/]+\.js$`, ไม่มี `..`, ไม่มี `//`.

## 3. Attest answer (9098) — `Ax()` และ build ของ result

```
u8   version = 2
u8   op
u32  id
u8   chunkCount          <= 200 (zx, line 1535)
  per chunk:
    u8   pathLen         <= 120
    u8[] path            (writeS, fixed width)
    u16  count           min(65535, count)   // จำนวน fn ใน list แรกของ path
    u8   proofCount      <= 4 (vx, line 1534)
    per proof: 12 bytes  (Dx, line 1531)
u16  markCount = marksLen / 4     (v = 4, line 1533)
u8[] marks                         (cap a0*v = 24000 bytes, line 1536)
u16  dumpLen                       จำนวน code unit, cap 6000 (Lx, line 1538)
u16[dumpLen*2 bytes] dump          UTF-16LE: writeU เขียน 2 byte ต่อ code unit (ดู §8)
```

### 3.1 ความหมายของแต่ละ op (`Bx`/`Z`/`S`/`Tx`, line 1637–1800)

- `x` = maps ที่พบจาก `window` (รวม `frames`, depth ≤ 2, ≤ 16 children). ทุก map คือ `globalThis[Symbol.for("pb.attest")]` ของ realm นั้น.
- `Z(x, path)` = maps ที่มี key `path`, ตัดเหลือ 4 (vx).
- `S(map, path)` = list ของ fn ของ path นั้น, ตัดที่ 6000 (a0).
- `realm` = index ลงใน `Z(x, path)`. `pick` = index ลงใน list ของ realm นั้น.

| op | ผลลัพธ์ |
|---|---|
| Prove (0) | chunk ต่อ path key (`string`) ที่พบใน maps, ≤ 200 chunks. `count` = จำนวน fn ของ list แรก. proof ต่อ map ที่มี path (≤ 4). |
| Locate (1) | `marks` = ต่อ fn ใน `S(Z[realm], path)`: `SHA-256(UTF8(U(fn)))[0:4]` ต่อกันเป็น bytes. ไม่มี chunks. |
| Dump (2) | `dump` = `U(S(Z[realm], path)[pick])` ตัดที่ 6000 ตัวอักษร. ไม่มีข้อความ fn = `""`. |

Prove ใช้ `Te` / `ze` (§4) และ `ye()`:

```
proof_d = SHA-256( nonce[0:16] ‖ digest_d[0:32] )[0:12]     // ye(), line 1560; Y(), line 1628
digest_d = fn-list digest ของ S(Z[d][path]) — ดู §4
```

## 4. Digest ที่ใช้เป็น proof

```
list   = globalThis[Symbol.for("pb.attest")].get("bundle/<file>")  // S(), line 1668, cap 6000
bytes  = concat( for fn in list: u32LE(len(UTF8(U(fn)))) ‖ UTF8(U(fn)) )   // Mx(), line 1547
digest = SHA-256(bytes)                                                    // Y(), line 1628
```
- `U(fn)` = `String(Reflect.apply(Function.prototype.toString, fn, []))` (line 1659). ไม่ใช่ function คืน `null` แล้ว encode เป็น `""`.
- `ze(list)` (line 1680) กับ `Te(list, pauser)` (line 1741) ให้ผลเดียวกัน. `Te` ยอมให้ event loop หยุดพักระหว่างทาง. ผลถูก cache ใน `q: WeakMap` (`{fns, digest}`), `Tx()` คืนค่า cache.
- digest เปลี่ยนเมื่อ source ฟังก์ชันใด ๆ ใน list เปลี่ยน. ดู AGENTS.md.

## 5. Cheat report / heartbeat (9007) — `w0()` + `W0()`

### 5.1 Key

```
ikm     = modulus ‖ exponent ‖ u16LE(sessionSeed) ‖ u32LE(sessionId)   // ht(), line 220
key     = HKDF-SHA256(ikm, salt = "", info = "pb-ac-telemetry-v1", L = 32)  // _t(), line 242
hmacKey = HMAC-SHA256 import ของ key                                    // wt(), line 255
```
- `info` = `connection.info` (`gt()`, line 272–284). ค่า `modulus`, `exponent`, `sessionSeed`, `sessionId` ถูกส่งมาทางฝั่ง server (ยืนยันว่าถูกอ่านจาก `info` เท่านั้น). ที่มาของ `info` ดู §8.

### 5.2 Body — `w0(kind, detail, kick)` (line 650)

```
u8   flag           1 = kick (จาก param ของ $0), 0 = ปกติ (gx ส่ง false)
u8   kindLen        writeC(len), ไม่มี cap. kind > 255 byte จะ overflow
     kind           UTF-8, fixed width (writeS)
u16  detailLen      จำนวน code unit
     detail         UTF-16LE (writeU). ตัดที่ 300 ตัวอักษร (l0 = 300, line 652)
```
- `kind` ไม่ถูกตัด. ตัดเฉพาะ `detail`.

### 5.3 Frame — `W0(conn, 9007, body)` (line 287)

```
ctr     = ++telemetrySigner.nonce                                    // เริ่ม 0 (nonce, line 298–299)
mac     = HMAC-SHA256(hmacKey, u32LE(info.sessionId) ‖ u32LE(ctr) ‖ body)  // dt(), line 228; index 702 = sessionId
trailer = [0xA1] ‖ u32LE(ctr) ‖ mac[0:16]                            // lt(), line 235, รวม 21 byte
frame   = body ‖ trailer                                             // line 305–306
send(9007, frame)                                                    // line 308
```
- ถ้า key ยังไม่พร้อมหรือ sign พัง → ส่ง `frame = body` ไม่มี trailer (line 305). ฝั่ง server ต้องรับมือ frame ไม่ลงลายมือ.
- `W0` ต่อคิวด้วย `telemetrySigner.queue` ทำให้ `nonce` เรียงตามลำดับส่ง.
- ถ้า connection เปลี่ยนระหว่าง sign จะไม่ส่ง (line 304).

## 6. Heartbeat — `gx()` / `Dt()`

- `L0 = 10000` (line 313): beat ทุก 10 วินาที (`nextBeatAt`, line 1174, 1192). ไม่ใช่ทุก 1 วินาที.
- `bx = 1000` (line 1157): tick ของ sampler. sampler เก็บ `activeMs` และ `hidden`.
- ส่งผ่าน `gx(payload)` (line 1207): `w0("guard-beat", payload, false)` → `W0` → opcode 9007. `kind` = `yt = "guard-beat"` (line 312). flag = 0.
- payload (`Dt()`, line 317), คั่นด้วย space ไม่ใช่ `|`:
  ```
  v1 s=<seq> n=<checks> a=<activeMs> h=<0|1> g=<guardProbes>
  ```
  `v` + `Ct` (= 1, line 314). ค่าตัวเลขผ่าน `E()` (line 315): clamp เป็น int32, ไม่ใช่ตัวเลข = -1.
- ส่งเฉพาะตอน `connection.isOpen` (line 1210).

## 7. ผลต่อการ sniff

- ในชั้น guard: 9007 body เป็น plaintext และ trailer เป็น HMAC ไม่ใช่ความลับ.
- ชั้น wire: C>S binary ใน `ws_frames.jsonl` ไม่มี op ที่อ่านได้ และ `guard-beat` / `v1 s=` ไม่พบใน plaintext เลย. ดู `WS-FRAMING.md` §3–§4. ยังไม่รู้ว่า encrypt ที่ชั้นไหน.
- grep ใน `site/bundle/` ไม่พบ `AES`, `ECDH`, `encrypt(`.
- sniff ได้โดยไม่ต้องรู้ key: จังหวะ beat (ทุก 10 s), ความยาว frame, `kind`, flag kick, การเกิด 9097/9098, การมี trailer หรือไม่.
- verify trailer ต้องใช้ key. key มาจาก `modulus`, `exponent`, `sessionSeed`, `sessionId` ใน `info`.
- ระวัง hook `crypto.subtle` / `send` ชน `patchedNatives` (ดู `GUARD-ANALYSIS.md`).

## 8. ยังไม่ยืนยัน

- ที่มาของ `connection.info`. grep `.info =` / `["info"] =` ใน `claude/pb-base.pretty.js` และ `site/bundle/` ไม่พบการ assign. น่าจะมาจากแพ็กเก็ต server ที่ยังไม่ trace.
- `writeU` byte order: ยืนยันแล้วว่า LE ใน `claude/pb-base.pretty.js` line 582 (`s[a*2]=i&255`, `s[a*2+1]=i>>8`) แต่ยังไม่ได้เทียบกับ `readU` และ `site/bundle/` (minified).
- ความหมาย `realm` เมื่อมีมากกว่า 1 map (ยังไม่พบ case ที่ realm > 0 จริง).
- framing ของ `ws_msg`: S>C และ C>S decode แล้วบางส่วนใน `WS-FRAMING.md`. ที่ยังไม่รู้คือ payload ของ C>S ว่าเข้ารหัสหรือไม่ และ guard frame อยู่ตรงไหนใน C>S.
- framing ของ `W0` ก่อน `send()` (ชั้น connection) ยังไม่ได้ดู.

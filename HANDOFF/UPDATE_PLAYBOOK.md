# UPDATE PLAYBOOK — เกมอัปเดตแล้วต้องทำยังไง

เอกสารนี้เป็นกลาง (ไม่ผูกกับ implementation ตัวใดตัวหนึ่ง) — ใช้ได้กับ overlay tool ที่อ่าน state
ผ่าน CDP แบบ read-only. tool แบบนี้ไม่ได้ patch guard และไม่ได้อ้างชื่อ/แฮช bundle เลย
ดังนั้นการที่เกม re-obfuscate guard หรือเปลี่ยนชื่อ `pb-guard-*.js`/`index-*.js` **ไม่ทำให้พัง**.
จุดที่พังได้จริงมีไม่กี่อย่าง (ดู §1). งานหลักตอนเกมอัปเดต =
(1) ตรวจว่าจุดที่พังได้ยังเหมือนเดิม (2) ดูว่า guard เพิ่มการตรวจจับอะไรใหม่.

---

## 1. อะไรทน / อะไรพัง

**ทน (ไม่ต้องกังวล):**
- ชื่อ/แฮชของ `bundle/*.js`, `pb-guard-*.js` — tool ไม่ได้อ้างถึง
- guard ถูก obfuscate ใหม่ — tool ไม่ได้แก้ guard
- `pb.attest` digest — tool ไม่อ่าน/ไม่แก้ bundle
- ลำดับ opcode / protocol — tool อ่าน object ใน page ไม่ได้อ่าน packet

**พังได้ (ต้องตรวจหลังอัปเดต):**
| จุดพัง | อาการ | แก้ที่ |
|---|---|---|
| โครงสร้าง player (Map + field `visual.root`, `team`, `hp`, `alive`, `local`, `name`) | `players map not found` หรือเฟรมว่าง | reader JS ฝั่งหา player |
| ทางไป scene/camera (`visual.root`→`Scene`→`PerspectiveCamera`) | ESP ไม่ขึ้น แต่ radar ขึ้น | reader JS ฝั่ง frame |
| ชื่อกระดูก (`Bip01_*`) | skeleton หายเฉพาะจุด | `BONES_17.md` + reader |
| CDP ยังใช้ได้ (เกมไม่เพิ่ม fingerprint debug port) | ต่อไม่ได้ / ถูก flag | เปลี่ยนช่องทาง (ดู §4) |
| overlay detection (เกมเริ่มสแกนหน้าต่าง) | — | overlay แบบ native/NULL |

---

## 2. ขั้นตอนหลังเกมอัปเดต (ทำตามลำดับ)

### 2.1 ตรวจ build ใหม่
```powershell
# node v24 มีอยู่แล้ว
node C:\shootingpoint_runtime\scripts\refresh-via-cdp.mjs --check
# หรือดูชื่อ guard ล่าสุดเทียบของเก่า
node C:\shootingpoint_runtime\scripts\watch-guard.mjs --interval 30
```
หมายเหตุ: Cloudflare JS-challenge ทำให้ `node fetch` ตรง ๆ ได้ 403 — ต้องใช้
`refresh-via-cdp.mjs` ที่ fetch ผ่านหน้าเกม (debug browser).

### 2.2 re-dump guard + เทียบ strings
```powershell
node C:\shootingpoint_runtime\scripts\dump-guard-strings.mjs
node C:\shootingpoint_runtime\scripts\diff-guard-strings.mjs <old-strings.txt> <new-strings.txt>
```
มองหาคำใหม่ที่เกี่ยวกับ: `debug`, `devtools`, `webdriver`, `remote`, `CDP`, `Runtime`,
`overlay`, `SendInput`, `process`, `DevToolsActivePort`, `debug port`, และ `kind` ใหม่.
- ไม่มีอะไรเกี่ยวกับ debug/CDP/process → ช่องทาง read-only ยังปลอดภัย.
- มี → ไป §4.

### 2.3 ทดสอบ reader กับบิลด์ใหม่
เปิด browser ด้วย debug port เอง แล้วรัน tool แบบไม่ให้มันเปิด browser (ถ้ามี flag เช่น `--no-browser`).
ดู status:
- `ok` = reader ยังใช้ได้
- `players map not found` = โครงสร้าง player เปลี่ยน → §3
- `frame lost` = field/สเปกเปลี่ยน
- ESP ไม่ขึ้นแต่ radar ขึ้น = camera path เปลี่ยน → §3

### 2.4 ถ้า field เปลี่ยน — แก้ reader JS (ไม่ต้อง rebuild)
ถ้า reader JS เป็นไฟล์แยกข้างตัว tool (โหลดจากดิสก์) → แก้ได้เลยแล้วปิด/เปิด tool.
ถ้า reader ฝังในไบนารี → ต้อง rebuild. เก็บไฟล์ reader แยกไว้จะอัปเดตง่ายกว่า.

### 2.5 ตรวจกระดูก (ถ้าใช้ skeleton)
ใช้ snippet ใน `BONES_17.md` §4 ยิงผ่าน CDP ดูว่ายังได้ 17 จุด.
ถ้ามี `null` เยอะ = ชื่อ `Bip01_*` เปลี่ยน → เพิ่ม fallback `includes()` แบบ `esp.js:1430`.

### 2.6 ทดสอบบน throwaway account
เล่น 1 match, ดูว่ามี kick / self-report / พฤติกรรมผิดปกติ. อย่าเทสต์บนบัญชีหลัก.

---

## 3. ถ้าโครงสร้าง player เปลี่ยน

reader หา Map ที่มี value เป็น player record. ถ้าเกมย้ายไปโครงอื่น:
1. เปิด debug browser + หน้าเกม
2. สำรวจด้วย CDP `Runtime.evaluate` / `queryObjects(Map.prototype)` แล้วดู value shape
3. ปรับเงื่อนไข: `'visual' in v || 'hp' in v || 'team' in v` → field ใหม่
4. ถ้าไม่ใช่ Map แล้ว: อาจเป็น Array/Set/WeakMap หรือ object ใต้ `pb.attest` — เปลี่ยนตัวหา container.

field ที่อ่าน: `v.name`, `v.team`, `v.hp`, `v.alive`, `v.local`, `v.visual.root`.
ถ้าชื่อเปลี่ยน ให้ map ใหม่ (คงชื่อ output เดิม เช่น `n/t/hp/a/me/x/y/z`).

---

## 4. ถ้า guard เริ่มจับ debug port / CDP / overlay

สัญญาณ: strings ใหม่มี `remote`, `devtools`, `webdriver`, `CDP`, `debug port`, `process`, `overlay`;
หรือโดน flag ทั้งที่ใช้แค่ ESP (อ่านอย่างเดียว).

ทางเลือก (เรียงตามความยาก):
1. **ซ่อน debug port**: เปิดเฉพาะตอนใช้, ปิดเมื่อเลิก, ลอง `--remote-debugging-pipe`,
   ใช้ profile แยกที่ไม่มี extension.
2. **ย้ายช่องทางอ่าน**: external CV (จับ pixel จาก OS compositor) — ไม่แตะ browser เลย
   (ดู `WEBGL_CHEAT_ARCHITECTURES_DEEP.md` Family C).
3. **DMA**: อ่าน memory ผ่าน hardware (ต้องมี vmm.dll/FPGA) — ซับซ้อน/แพง.
4. **Network MITM**: อ่าน/แก้ packet นอก browser (Family D) — เสี่ยง server-side.

ถ้าเกมแค่ re-obfuscate guard/เปลี่ยนชื่อไฟล์ → **ไม่ต้องทำอะไร** (tool ไม่ได้พึ่งสิ่งนั้น).

---

## 5. Checklist หลังอัปเดต

- [ ] `refresh-via-cdp.mjs --check` ผ่าน / รู้ชื่อ guard ใหม่
- [ ] diff guard strings — ไม่มีคำเกี่ยวกับ debug/CDP/process/overlay ใหม่
- [ ] tool ต่อ CDP ได้ status `ok`
- [ ] players map เจอ, เฟรมมี players
- [ ] ESP ขึ้นถูกตำแหน่ง (ถ้าเยื้อง = viewport/จอไม่เต็ม)
- [ ] radar ขึ้น (fallback)
- [ ] skeleton 17 จุด (ถ้าใช้) — ไม่ null เยอะ
- [ ] ทดสอบ 1 match บน throwaway account — ไม่มี kick
- [ ] อัปเดต `GUARD-ANALYSIS.md` / `BONES_17.md` ถ้ามีการเปลี่ยน

## 6. เก็บเวอร์ชัน

- เก็บ build + reader JS ที่ทดสอบผ่านไว้ต่อบิลด์
- repo ใช้ checkpoint/tag ได้ (ดู `README.md`):
  ```powershell
  git add -A; git commit -m "checkpoint: <build date>"; git tag checkpoint-<n>
  ```
- เก็บ snapshot `dump\site\` ของบิลด์ที่ทดสอบผ่านไว้เทียบครั้งหน้า.

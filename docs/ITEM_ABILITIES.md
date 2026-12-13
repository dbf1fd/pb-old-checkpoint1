# ITEM ABILITIES — Option A (ใช้ item จริง, ไม่ tamper)

ทาง A = ใช้ stat ที่เกมมีอยู่แล้ว: `WeaponReloadTime`, `WeaponSwapTime`, `QuickChangeWeapon`,
`FastReload_<FAM>`, `quickChangeReload`. **ไม่แก้โค้ด/ไฟล์/constant** → guard ไม่มีอะไรจับ.

---

## 1. item ที่ยืนยันได้จากไบนารี (static table)

จาก `dump/site/bundle/charEquip-BMHqW3BR.js` — ตาราง `ut` (item id → ability):

| item id | ability | ผล |
|---|---|---|
| `1600026` | `WeaponSwapTime: .5` | swap เร็วขึ้น ~50% (เปิด quickChangeWeapon) |
| `1600165` | `WeaponSwapTime: .5` | swap เร็วขึ้น ~50% |
| `1600206` | `WeaponSwapTime: .15` | swap เร็วขึ้น ~15% |
| `1600027` | `WeaponReloadTime: .25` | reload เร็วขึ้น ~25% (เปิด quickChangeReload) |
| `1600166` | `WeaponReloadTime: .25` | reload เร็วขึ้น ~25% |

การ map ในเกม (`charEquip`):
```js
if (t.WeaponSwapTime)   e.quickChangeWeapon = true;
if (t.WeaponReloadTime) e.quickChangeReload = true;
```
และ `avatarCombat` สะสม `a.swapTime += n`, `a.reloadTime += n`, `a.quickChange += n`
จาก stat ของ item ที่ equip.

> ชื่อ item ไม่ได้อยู่ใน `site/data/items.js` (PB_INDEX) — ดูชื่อจริงใน armory/loadout ตาม id.
> ตาราง static นี้ครอบเฉพาะ item กลุ่ม avatar/character; item อาวุธ/gear ที่มี stat พวกนี้มาจาก
> server (`PC_EQUIP`) — ใช้สคริปต์ §2 อ่านตอนรัน.

## 2. อ่าน item ที่ครอบครองตอนรัน (read-only)

สคริปต์: `scripts/scan-items.js` (ไม่เขียนอะไรเลย).

วิธีใช้ (ในหน้าเกม console หรือ CDP `Runtime.evaluate` แบบ `awaitPromise:true`):
```js
// วาง body ของ scan-items.js (async IIFE) แล้ว await
const result = await (async () => { /* ...ตามไฟล์... */ })();
console.log(result);
```
หรือโหลด:
```js
await (await fetch("http://127.0.0.1:8000/scan-items.js")).text()
```
(ต้อง serve ไฟล์ผ่าน http; file:// ใช้ในหน้าเว็บไม่ได้)

ผลลัพธ์: array ของ item ที่มี stat reload/swap พร้อม `reloadMul` / `swapMul` (ยิ่งต่ำยิ่งเร็ว)
เรียงจาก bonus มากไปน้อย.

หลักการทำงาน:
1. หา `avatarData-*.json` จาก `performance.getEntriesByType("resource")`
2. `fetch(url, {credentials:"include"})` (same-origin, read-only)
3. อ่าน `PC_EQUIP` → `it.ability` → `WeaponReloadTime` / `WeaponSwapTime` / `QuickChangeWeapon` / `FastReload_<FAM>`
4. คำนวณ `reloadMul = max(0.1, 1 - min(0.9, r))`, `swapMul = qc ? max(0.1, 1 - min(0.9, s)) : 1`

## 3. วิธี equip (ถูกกติกา)

- เข้า **armory / loadout / respawn menu** ในเกม แล้วเลือก item จาก id ที่สคริปต์แนะนำ.
- ไม่มี auto-equip จากสคริปต์ (นั่นจะเป็นการเขียน loadout ฝั่ง server = ไม่ใช่ A).
- ถ้า item ยังไม่ครอบครอง: ต้องซื้อ/รับจากเกมตามปกติ.

## 4. ทำไม guard ไม่จับ

| check | ผล |
|---|---|
| `const-tamper` (freeze `be`/`Ot`) | ไม่กระทบ — stat อยู่ใน item ability ไม่ใช่ `be`/`Ot` |
| `patchedNatives` | ไม่กระทบ — ไม่มีการแทนฟังก์ชัน |
| `protoTamper` | ไม่กระทบ — ไม่แตะ prototype/attest |
| `unknownGlobals` / `toolTraces` | ไม่กระทบ — สคริปต์ไม่สร้าง global/DOM/storage |
| `input-synthetic` | ไม่กระทบ — ไม่มี input spoof |
| `recoil-tamper` | ไม่กระทบ — ไม่แตะ `recV` |

สคริปต์อ่าน `avatarData` (same-origin) และ `PC_EQUIP` เท่านั้น.

## 5. ข้อจำกัด / ที่ยังไม่ยืนยัน

- ตาราง static มีแค่ 5 item (avatar กลุ่ม 160xxxx); item อื่นต้องอ่านจาก `PC_EQUIP` ตอนรัน.
- สูตรจริงของเกม (`Kg`, `Gg`, `Ki`, `V1`) อาจให้ผลต่างจาก `1 - stat` เล็กน้อย; ใช้ค่านี้เพื่อจัดอันดับ.
- `FastReload_<FAM>` mapping: `Assault=AR, MG=MG, Pistol=HG, SG=SG, SMG=SMG, Sniper=SR`
  (จาก `avatarCombat`).
- stat stack หลาย item อาจมี cap — ยังไม่ยืนยัน.
- ต้องมี item จริง; ถ้าไม่มี = ใช้ A ไม่ได้.

---

## 6. ต้อง "equip" ไหม หรือมีใน inventory ก็พอ

จากโค้ดจริง (`boot-BswvnbV8.js`, `announcementBanner`, `main`):

```js
// ตอนเริ่มแมตช์
itemEffects: r ? itemEffectsOf(r.items(), r.equipPairs()[P.Beret]?.itemId) : void 0

// items() = inventory ทั้งหมด (ไม่ใช่แค่ที่ equip)
items(){ return [...this.s.inventory.values()].sort(...) }

// $e = itemEffectsOf: วน item ใน inventory
for (const n of e) {
  if (n.equip === mt /* 1 = Secondary slot */ || dt(a, ft[n.itemId])) continue;
  ...
}

// ฝั่ง weapon system
setItemEffects(t){ this.itemFx = {...t} }        // จาก items() (inventory)
setPartAbilities(t){ this.abilities = t }        // จาก avatar parts + itemFx
applyLocalParts(head, face, beret){
  const i = qg(Yg({charaId, head, face, beret}), this.itemFx);
  this.pbWeapons()?.setPartAbilities(i);
}
changeTimeOf(def){ return this.abilities && !this.obsDef
  ? def.params.changeTime * Kg(!!this.itemFx.quickChangeWeapon, this.abilities)
  : def.params.changeTime / V1(this.itemFx) }
reloadTimeOf(def){ return this.abilities
  ? def.params.reloadTime * Gg(def.family, !!this.itemFx.quickChangeReload, this.abilities)
  : def.params.reloadTime / Ki(this.itemFx) }
```

สรุป:
- ระบบดึง **inventory ทั้งหมด** (`items()`) เข้า `itemFx` ไม่ใช่เฉพาะที่ equip
- `itemFx` ถูก merge เข้า `abilities` (`qg(parts, itemFx)`) แล้วสูตร reload/swap ใช้ `abilities`
- **จึงมีแนวโน้มว่า "มี item ใน inventory ก็ได้ผล" ไม่ต้อง equip** — ยกเว้น:
  - item ที่ `equip === 1` (ช่อง Secondary) ถูก `$e` ข้าม
  - **beret** ถูกส่งแยกจาก `equipPairs()[Beret]` → ต้องสวม beret
  - avatar parts (head/face) ที่ให้ stat เฉพาะเมื่อสวม
- item กลุ่ม `160xxxx` (charEquip) เป็น avatar/character group — ถ้าเป็น chara/part ต้องเลือก/สวม;
  ถ้าเป็น item ทั่วไปใน inventory ควรได้ผลโดยไม่ต้อง equip.
- **ยืนยันในเกมก่อนใช้**: ใช้สคริปต์ read-only เทียบ swap/reload ก่อน-หลังมี/สวม item; อย่าแก้ค่าตัวเลข.

> หมายเหตุ: `scan-items.js` อ่าน `PC_EQUIP` (avatar equip) — ถ้าต้องการ item effects จาก inventory
> ต้องอ่าน `items()` ของ player state (แหล่งเดียวกับ `itemEffectsOf`) ซึ่งไม่ใช่ `PC_EQUIP`.


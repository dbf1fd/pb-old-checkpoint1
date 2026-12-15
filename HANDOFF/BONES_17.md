# BONES 17 — ตำแหน่งจุด / ชื่อ / การดึง xyz

ที่มา: JS ที่ฝังใน `shootingpoint_runtime.exe` (`.rdata`) — `jointNames` (17 จุด) และ `BONE_NAMES`
(ลิสต์คู่ขนาน 17 จุด) บวกกับ `esp.js` (การค้นหาแบบยืดหยุ่น). ชื่อ/index เป็น **observed** จากของจริง.
ค่า xyz เป็น **runtime** ล้วน ๆ — ไม่มีค่าคงที่ในไบนารี; ดึงได้จาก `bone.matrixWorld` ทุกเฟรม.

---

## 1. rig อยู่ที่ไหน

```
player.visual.root     // Object3D รากของตัวละคร (fallback: player.root)
player.visual.model    // SkinnedMesh / model ที่มี bones (fallback: player.model)
player.head            // field อ้างอิงหัว (optional)
```

ค้นกระดูก 2 ทาง (exe ใช้ทั้งคู่):

```js
// A) traverse + isBone
root.traverse(n => {
  if (n.isBone === true) {
    const idx = jointIndices.get(n.name);   // n.name = "Bip01_Head" ...
    if (idx !== undefined) joints[idx] = n;
  }
});

// B) getObjectByName
jointNames.forEach((name, index) => { joints[index] = root.getObjectByName(name); });
```

ชื่อ node จริงมี prefix **`Bip01_`** (exe สร้างด้วย `"Bip01_" + name`):
`Bip01_Head`, `Bip01_Spine2`, `Bip01_Pelvis`, …

**world position ของแต่ละกระดูก** (ยืนยันจาก exe ที่อ่าน `neck[12],[13],[14]`):

```js
const e = bone.matrixWorld.elements;   // Matrix4 column-major
const x = e[12], y = e[13], z = e[14]; // translation = ตำแหน่ง world
// ก่อนอ่าน ควรอัปเดต world matrix: bone.updateWorldMatrix(true, false);
```

---

## 2. ตาราง 17 จุด (`jointNames` — ตัวที่สตรีมจริง)

> `jointNames` (exe): maps `"Bip01_"+name`. count = 17.
> คอลัมน์ **parent (วาด)** = การต่อเส้นสำหรับ skeleton (มาจากกายวิภาค; ไม่ได้ระบุในไบนารี —
> ถ้าต้องการเป๊ะใช้ `bone.parent` จริงตอนรัน).

| idx | name (suffix) | node name | บทบาท | parent (วาด) |
|----:|---------------|-----------|-------|--------------|
| 0  | Head       | `Bip01_Head`       | หัว      | 3 Neck |
| 1  | Spine2     | `Bip01_Spine2`     | อกบน    | 4 Spine |
| 2  | Pelvis     | `Bip01_Pelvis`     | สะโพก/ราก | — |
| 3  | Neck       | `Bip01_Neck`       | คอ      | 1 Spine2 |
| 4  | Spine      | `Bip01_Spine`      | อกล่าง | 2 Pelvis |
| 5  | L_UpperArm | `Bip01_L_UpperArm` | ไหล่ซ้าย | 3 Neck |
| 6  | L_Forearm  | `Bip01_L_Forearm`  | แขนซ้าย | 5 L_UpperArm |
| 7  | L_Hand     | `Bip01_L_Hand`     | มือซ้าย | 6 L_Forearm |
| 8  | R_UpperArm | `Bip01_R_UpperArm` | ไหล่ขวา | 3 Neck |
| 9  | R_Forearm  | `Bip01_R_Forearm`  | แขนขวา | 8 R_UpperArm |
| 10 | R_Hand     | `Bip01_R_Hand`     | มือขวา | 9 R_Forearm |
| 11 | L_Thigh    | `Bip01_L_Thigh`    | ต้นขาซ้าย | 2 Pelvis |
| 12 | L_Calf     | `Bip01_L_Calf`     | น่องซ้าย | 11 L_Thigh |
| 13 | L_Foot     | `Bip01_L_Foot`     | เท้าซ้าย | 12 L_Calf |
| 14 | R_Thigh    | `Bip01_R_Thigh`    | ต้นขาขวา | 2 Pelvis |
| 15 | R_Calf     | `Bip01_R_Calf`     | น่องขวา | 14 R_Thigh |
| 16 | R_Foot     | `Bip01_R_Foot`     | เท้าขวา | 15 R_Calf |

**คู่เส้นสำหรับวาด (ตามตารางนี้):**
```
2-4-1-3-0                 (Pelvis-Spine-Spine2-Neck-Head)
3-5-6-7                   (Neck-L_UpperArm-L_Forearm-L_Hand)
3-8-9-10                  (Neck-R_UpperArm-R_Forearm-R_Hand)
2-11-12-13                (Pelvis-L_Thigh-L_Calf-L_Foot)
2-14-15-16                (Pelvis-R_Thigh-R_Calf-R_Foot)
```
exe ใช้ `joints[3]` (Neck) เป็นจุดอ้างอิงเวลาคำนวณทิศ.

---

## 3. ลิสต์คู่ขนาน `BONE_NAMES` (17 จุด)

exe มีอีก array ชื่อ `BONE_NAMES` (ใช้ `getBones()` หาจาก `model` แทน `root`).
ต่างจาก `jointNames` ตรงแกนหลัง: `Spine3/Spine2` แทน `Spine2/Spine`. ยังเป็น 17 จุด:

| idx | name |
|----:|------|
| 0  | Head |
| 1  | Spine3 |
| 2  | Pelvis |
| 3  | Neck |
| 4  | Spine2 |
| 5  | L_UpperArm |
| 6  | L_Forearm |
| 7  | L_Hand |
| 8  | R_UpperArm |
| 9  | R_Forearm |
| 10 | R_Hand |
| 11 | L_Thigh |
| 12 | L_Calf |
| 13 | L_Foot |
| 14 | R_Thigh |
| 15 | R_Calf |
| 16 | R_Foot |

> ถ้าชื่อในเกมไม่ตรงเป๊ะ: `esp.js` จับแบบหลวม — lowercase, strip spaces และเทียบแบบ `includes`
> (`/head|skull/`, `/neck/`, `/spine|chest|torso|body/`, `/thigh|upperleg|leg1/`, ฯลฯ).
> `BONE_NAMES` ของ esp.js (map กลุ่ม) อยู่ที่ `esp.js:1430`.

---

## 4. ดึง 17×xyz จริง (copy ใช้ได้)

```js
// ใส่ใน page ผ่าน CDP callFunctionOn โดยให้ this = player record (หรือ player.visual.root)
function () {
  const root = this.visual?.root || this.root;
  if (!root) return null;
  const names = ["Head","Spine2","Pelvis","Neck","Spine",
    "L_UpperArm","L_Forearm","L_Hand","R_UpperArm","R_Forearm","R_Hand",
    "L_Thigh","L_Calf","L_Foot","R_Thigh","R_Calf","R_Foot"]
    .map(n => "Bip01_" + n);

  const found = new Map();          // name -> bone
  if (typeof root.traverse === "function") {
    root.traverse(n => { if (n.isBone === true && !found.has(n.name)) found.set(n.name, n); });
  }
  const out = [];
  for (const nm of names) {
    let b = found.get(nm);
    if (!b && root.getObjectByName) b = root.getObjectByName(nm);
    if (b) {
      try { b.updateWorldMatrix(true, false); } catch (e) {}
      const e = b.matrixWorld && b.matrixWorld.elements;
      out.push(e ? [ +e[12].toFixed(3), +e[13].toFixed(3), +e[14].toFixed(3) ] : null);
    } else out.push(null);
  }
  return out; // 17 รายการ: [x,y,z] หรือ null
}
```

ผลลัพธ์ = array 17 ช่องตามลำดับ idx ข้างบน. ช่องที่ `null` = ไม่พบกระดูกนั้น (บางตัวละคร/model
อาจไม่มีครบ). ห้าม hardcode xyz — ต้องอ่านสดทุกเฟรมเพราะเป็น world transform.

---

## 5. ต่อเข้า reader_frame.js (ถ้าจะวาด skeleton)

`reader_frame.js` ปัจจุบันส่งแค่ root position. เพิ่มได้โดยในลูป player:

```js
const root = v.visual && v.visual.root;
const bones = root ? (function(){
  const names = ["Bip01_Head","Bip01_Spine2","Bip01_Pelvis","Bip01_Neck","Bip01_Spine",
    "Bip01_L_UpperArm","Bip01_L_Forearm","Bip01_L_Hand",
    "Bip01_R_UpperArm","Bip01_R_Forearm","Bip01_R_Hand",
    "Bip01_L_Thigh","Bip01_L_Calf","Bip01_L_Foot",
    "Bip01_R_Thigh","Bip01_R_Calf","Bip01_R_Foot"];
  const m = new Map();
  root.traverse(n => { if (n.isBone && !m.has(n.name)) m.set(n.name, n); });
  return names.map(nm => {
    const b = m.get(nm) || (root.getObjectByName && root.getObjectByName(nm));
    if (!b) return null;
    const e = b.matrixWorld.elements; return [e[12], e[13], e[14]];
  });
})() : null;
// แล้วใส่ใน out.players.push({ ..., bones: bones });
```

แล้ว overlay แปลงแต่ละจุดด้วย `Project(x,y,z)` + วาดเส้นตามคู่ใน §2.

---

## 6. ข้อควรระวัง

- `matrixWorld` อาจค้างถ้าไม่ได้อัปเดต: เรียก `bone.updateWorldMatrix(true, false)`
  (esp.js ทำแบบนี้ใน `boneWorld`) หรือ `scene.updateMatrixWorld()`.
- ชื่อกระดูกขึ้นกับ asset ของเกม; ถ้าเปลี่ยนบิลด์/โมเดล ให้ fallback เป็น `getObjectByName`
  และ matching แบบ `includes` (เหมือน `esp.js`).
- 17 คือจำนวนที่ exe ใช้; โมเดลบางตัวอาจมีกระดูกมากกว่านั้น — ลิสต์นี้คือชุดที่สตรีม/วาด.
- index 0..16 ตรงตาม `jointNames`; อย่าสลับกับ `BONE_NAMES` (ลำดับ Spine ต่างกัน).
- ค่า xyz ทั้งหมดเป็น runtime; เอกสารนี้ให้ "ช่อง" ไม่ใช่ "ค่า".

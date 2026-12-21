# PBStealth Gecko v0.3.1

> v0.3.0: เพิ่ม license server จริง (`ShootingPoint MOBILE`), heartbeat 60 วิ, guard policy ECDSA P-256 + auto refresh, panel เมนูย่อ/ตั้งสี/ความโปร่ง/ไอคอนได้ (INFO), FOV ตรงกลางจอตอนกดค้าง, ปุ่มลอยวงกลม FIRE (ยิง+สับมีดอัตโนมัติกดค้าง), TRIG (triggerbot กดค้าง), TURBO (รีโหลดเร็ว/เปลี่ยนปืนเร็ว/โนรีคอย/กระสุนตรง กดค้าง) แท็บ TURBO ใหม่.
> ยังไม่ได้ทดสอบในแมตช์สด/มือถือจริง; FIRE/TRIG/TURBO เป็นฟีเจอร์เชิงรุก เสี่ยงแบนสูง


Android host บน GeckoView 140 ตามแนวทาง "สถาปัตยกรรมจาก PB JN 1.3 + ตรรกะภายในแบบ PBStealth PC" — ESP อ่านอย่างเดียว, native overlay, WebExtension ฝังในแอป และ Aim assist แบบกดปุ่มค้าง

## สิ่งที่อยู่ในบิลด์นี้

- GeckoView 140 โหลด `https://shootingpoint.xyz/` โดยตรง (ปิด remote debugging)
- Built-in WebExtension `pbgecko@local`:
  - intercept เฉพาะ `pb-guard-*.js` ที่โหลดเป็น script และแก้เฉพาะเมื่อไฟล์ + SHA-256 ตรง pin `pb-guard-hF8O43YM.js` / `aeddb0effbc994ee4cf5ee9c9acff8089fb5b2a4286887b4cadf68194eae73e2`
  - top-level edits แบบเดียวกับ PBStealth PC; ไม่แตะ body ของฟังก์ชันใน `pb.attest`; ถ้า guard เปลี่ยนจะส่งไฟล์ต้นฉบับต่อและ ESP/Aim รอ (fail-open)
  - background รัน `probeMain` และ `aimStep` ใน `MAIN` world ผ่าน `browser.scripting.executeScript`
- ESP overlay:
  - กรอบเป้าหมาย, หลอดเลือด HP, ชื่อผู้เล่น, ระยะทาง, โครงกระดูก 16 ข้อต่อ / 15 เส้น, สถานะมุมจอ 2 บรรทัด (`PBStealth Gecko v0.2.3  ESP:ON  AIM:ON [wait] ...` + guard)
  - ตัวกรอง/สี: ศัตรู/ทีมเดียวกัน, เฉพาะในจอ, ระยะสูงสุด, สีศัตรู/ทีม, สีตอนอยู่นอกจอ, ความหนากรอบ, ความทึบ, ความหนาเส้นกระดูก, โครงกระดูกเฉพาะในจอ
  - วง FOV, crosshair, จุดล็อก + เส้นชี้เป้า (ปิดได้ในแท็บ DISPLAY)
- UI แบบเรียบง่าย + เมนูตามแนว PBStealth PC:
  - หน้าใส่คีย์แบบเดิม รับคีย์อะไรก็ได้ที่ไม่ว่าง ไม่บันทึกตัวคีย์ (เก็บแค่ 4 ตัวท้าย + เวลาหมดอายุใน `pbgecko_key_session`) — ตัวจับเวลาเดโม 24 ชม. ในเครื่อง ยังไม่ต่อ license server
  - แท็บซ้าย: `ESP`, `AIM`, `DISPLAY`, `ปุ่ม`, `ข้อมูล` (EN: `BUTTONS`, `INFO`) — ด้านขวาเป็นรายการของแท็บ เลื่อนได้
  - ปุ่มเฟืองลอยลากย้ายได้ แตะเปิดเมนู; แผงเมนูเล็กลง (สูงสุด 420 x 380 dp) ลากย้ายได้จากแถบหัวข้อ และโปร่ง **70%** เป็นค่าเริ่มต้น (ปรับได้ 40-100% ในแท็บ DISPLAY)
  - ค่าตัวเลขปรับด้วย **สไลเดอร์ (SeekBar)** ได้แก่ Smooth, FOV, Lead, Track, ความทึบ ESP, ความทึบแผงเมนู, ขนาดปุ่ม AIM
  - ตัวเลือกแบบ **ดรอปดาวน์** ได้แก่ ระยะสูงสุด, ความหนากรอบ/กระดูก, โหมด FOV, กระดูกเป้า, ตำแหน่งปุ่ม AIM
  - `ESP`: เป้าหมาย, สิ่งที่แสดง, สีและหน้าตา, โครงกระดูก
  - `AIM`: เปิด Aim (ค่าเริ่มต้นปิด), Smooth 1-100, FOV deg/px, กระดูกเป้า (head/neck/chest/pelvis/auto), Visible only, Lead, Track — **Aim ทำงานเฉพาะตอนกดปุ่ม AIM ค้างเท่านั้น ไม่มีโหมดอัตโนมัติ**
  - เมื่อเลือกกระดูกเป้าเป็น `auto` จะแสดงแผนภาพร่างกายแบบ PC (10 ส่วน: head, neck, chest, pelvis, upperarm, forearm, hand, thigh, shin, foot) คลิกจุดเพื่อห้ามล็อก จุดที่ห้ามจะเป็นสีแดง + X และนับ `ห้ามล็อค X/10 ส่วน`; ส่งรายการผ่าน `aimBlock` ไปยัง `aimStep`
  - `DISPLAY`: วาด overlay, crosshair, แถบสถานะมุมจอ, วง FOV, จุดล็อก Aim (ค่าเริ่มต้นเปิดทั้งหมด) + สไลเดอร์ความทึบแผงเมนู (ค่าเริ่มต้น 70%)
  - `ปุ่ม`: ตั้งค่าปุ่ม AIM ทรง **วงกลม** — สไลเดอร์ขนาด 44-96 dp, ดรอปดาวน์ตำแหน่ง (ซ้าย/ขวา บน/กลาง/ล่าง/กำหนดเอง), และโหมด `จัดตำแหน่งปุ่ม AIM` (ลากปุ่มบนจอแล้วกดบันทึก/ยกเลิก)
  - ในโหมดเล่นปกติ ปุ่ม AIM จะไม่เลื่อนเมื่อกดค้าง (กันมือลื่น); ย้ายได้เฉพาะในโหมดจัดตำแหน่ง
  - แถบล่างซ้ายของเมนู: ปุ่มสลับภาษา `EN`/`ไทย` และปุ่ม `ปิดเกม` สีแดง (ถามยืนยันแล้วปิดแอปทันที)
  - ในเมนูเกมไม่มีปุ่ม clear cache/UNBAN และไม่มีปุ่มออกกลับไปหน้าใส่คีย์; ปุ่ม Back ในเกมปิดเกมทันที
- Aim assist (พอร์ตแกนจาก `Probe.AimJs` ของ PBStealth PC):
  - อ่าน `pb.actors()`, เลือกกระดูกเป้าตาม `PART_BONES`/`Bip01_` และฉายด้วยกล้องเกม
  - คำนวณ yaw/pitch delta, เลือกเป้าใกล้จุดเล็งก่อน, hysteresis 1.25x FOV, เรียก `pb.player.addLook` (หรือ `__pbs.lookOrig`) แล้ว refresh กล้อง
  - **อัปเดต occlusion (v0.2.3)**: raycast ผ่าน RAPIER ของเกมตามรูปแบบเกมสดปี 2026 — `world.castRay(ray, len, true, undefined, 0xFFFF0001, ownCollider, ownBody, filter)`; เลือก `pb.R.Ray`/`player.RAPIER.Ray` และ `pb.world`/`player.world` เป็น fallback; เริ่ม ray ห่างจากกล้อง 0.03 ม. และหยุดก่อนกระดูกเป้า 0.05 ม. แทนการหยุดสั้น 0.35 ม. แบบเดิมที่อาจพลาดกำแพงบางใกล้เป้า; exclude own collider/rigid body and all character colliders via `hitColliders`; ถ้าเกมยังมี `pb.notGlass` ใช้ตัดกระจกด้วย; ถ้าไม่มี ray API จะ fail-open เหมือนเดิม
  - Lead/Track ใช้ history 8 samples ต่อ actor; Smooth 1-100 แบบ PC
  - ต้องผ่าน guard pin และแอปอยู่เบื้องหลังไม่ได้ (`resumed == false` จะหยุด)
  - ค่า FOV/centre ในการรายงานแต่ละ tick เป็นค่าปัจจุบันเท่านั้น (ไม่ค้างค่าเก่าข้ามหน้า) — ตอนไม่กด Aim วง FOV จะอยู่กึ่งกลางจอตรง crosshair
- `UNBAN BROWSER` อยู่เฉพาะหน้าใส่คีย์: `StorageController.clearData(ClearFlags.ALL)` ล้าง cache/cookies/DOM/permissions/site data ใน GeckoView เท่านั้น; ไม่เปลี่ยน MAC ฮาร์ดแวร์หรือ IP จริง และอาจถูกมองเป็นการหลบเลี่ยงแบนได้

## สิ่งที่ยังไม่ได้ทำ / ยังไม่ได้ทดสอบ

- ยังไม่ได้ทดสอบบิลด์มือถือ ARM (`0.2.3`) บนมือถือ Android จริง
- ทดสอบสดบน BlueStacks 5 (Pie64, Android 9, 1600x900, x86_64) ด้วย universal `0.2.3` (`versionCode 11`): ติดตั้งทับแล้วเปิดถึงหน้า lobby สำเร็จ, สถานะแสดง `PBStealth Gecko v0.2.3`, ค่า settings เดิมยังอยู่, guard ยังขึ้น `patched hF8O43YM`, ไม่พบ FATAL EXCEPTION
- ทดสอบ occlusion แบบ synthetic ด้วย Node (`test_occlusion.js`) ผ่าน: กำแพงบาง 0.15 ม. หน้าเป้าบล็อก, own body/enemy hitbox ไม่บล็อก, `visibleOnly=false` ข้ามกำแพงได้, กระจกถูกตัดเมื่อมี `pb.notGlass`, fallback API เก่า (`player.RAPIER.Ray` + `player.world`), `byHandle` fallback, และ fail-open เมื่อไม่มี world
- ยังไม่ได้ยืนยันสดในแมตช์: การบล็อกล็อกผ่านกำแพง/กำแพงบางของ occlusion ใหม่, การล็อกเป้า/ขยับกล้องจริงด้วยการกด AIM ค้าง, โหมดจัดตำแหน่งปุ่ม (ลาก + บันทึก/ยกเลิก), การย้ายปุ่มตาม dropdown ตำแหน่ง, แท็บ DISPLAY หลังเพิ่มสไลเดอร์ความทึบแผง, dialog ยืนยัน `ปิดเกม`, การรีเซ็ตค่าเริ่มต้นครบทุกค่าใหม่, การหมดอายุคีย์ 24 ชม.
- ยังไม่ได้เชื่อม Aim กับปุ่มยิงของเกม (triggerbot/fire-button) — ทำเฉพาะปุ่มลอย AIM แบบกดค้าง
- ยังไม่มี aim key bind, NEVER LOCK สำหรับโหมดกระดูกเจาะจง (แผนภาพแสดงเฉพาะ Auto), triggerbot, no-recoil, no-spread, item boost, visibility exploit, mobile spoof, license server, OTA หรือ plugin
- Aim เป็นฟีเจอร์เชิงรุก (ส่งคำสั่งขยับกล้องผ่าน `addLook`) เสี่ยงถูกตรวจ/แบนสูงกว่า ESP อ่านอย่างเดียว และไม่มีการรับประกันว่าไม่โดนแบน
- APK เซ็นด้วย debug keystore ของเครื่องเพื่อทดสอบ ต้องเปลี่ยนเป็น release keystore ก่อนแจกจ่าย

## ไฟล์บิลด์

### บิลด์มือถือ (ARM เท่านั้น)

- ไฟล์: `dist\PBStealthGecko-v0.3.0.apk`
- สำเนา: `C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko-v0.3.0.apk`
- ABI: `arm64-v8a`, `armeabi-v7a`
- `versionCode 12`, `versionName 0.3.0`
- ขนาด: 150,318,230 bytes (~143.4 MB)
- SHA-256: `04121d6140cf5cc1acf3ac8f3b0867f52379632e0cfda507fc6dde40b25e8d44`

### บิลด์ทดสอบ universal (4 ABI)

- ไฟล์: `dist\PBStealthGecko-v0.3.0-universal-test.apk`
- สำเนา: `C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko-v0.3.0-universal-test.apk`
- ABI: `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`
- `versionCode 13`, `versionName 0.3.0-universal-test`
- ขนาด: 300,757,810 bytes (~286.8 MB)
- SHA-256: `db83b456ed7e9686eaca4eda4c14c9c64e769a8d231e8c4754909b207b4fc8d7`
- หมายเหตุ: universal ลงชื่อแบบ v2-only (`--v3-signing-enabled false`) เพราะ apksigner v3 รายงาน CHUNKED_SHA256 mismatch กับ APK ใหญ่ไฟล์นี้; `apksigner verify` ผ่าน
- ใช้สำหรับ BlueStacks 5 / อีมู x86_64; ห้ามใช้แทนบิลด์มือถือ

## Build

ต้องใช้ JDK 21 (หรือ 17+) และ Android SDK 35 รันคำสั่งจากโฟลเดอร์ `PBStealthGecko`

### บิลด์มือถือ (ARM เท่านั้น)

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
cd C:\Users\YoruDekD\OpenBot\Agents\agent-534df1d9-928b-45fe-bcc0-3fb73f862239\PBStealthGecko
& 'C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-8.11.1-bin\bpt9gzteqjrbo1mjrsomdt32c\gradle-8.11.1\bin\gradle.bat' --offline assembleRelease
```

### บิลด์ทดสอบ universal (4 ABI)

```powershell
& 'C:\Users\YoruDekD\.gradle\wrapper\dists\gradle-8.11.1-bin\bpt9gzteqjrbo1mjrsomdt32c\gradle-8.11.1\bin\gradle.bat' --offline assembleRelease -PuniversalTest
```

### Sign (debug keystore สำหรับทดสอบ)

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\build-tools\35.0.0\apksigner.bat" sign `
  --ks "$env:USERPROFILE\.android\debug.keystore" --ks-pass pass:android `
  --key-pass pass:android --ks-key-alias androiddebugkey `
  --out dist\PBStealthGecko-v0.2.3.apk `
  app\build\outputs\apk\release\app-release-unsigned.apk
```

## อัปเดต guard pin

ถ้าเกมออก guard ใหม่:

1. ตรวจ guard ใหม่ก่อน (ห้ามเดา)
2. แก้ `GUARD_FILE` และ `GUARD_SHA256` ใน `app/src/main/assets/pbgecko_ext/background.js`
3. ตรวจว่า top-level edits ไม่ตกในฟังก์ชันที่อยู่ใน `pb.attest`
4. rebuild และทดสอบบนบัญชี/อุปกรณ์แยก

ถ้าไม่แก้ pin แอปจะไม่แก้ guard ใหม่ และ ESP/Aim จะรอโดยไม่แก้ guard


## v0.3.1 (2026-12-21, build 6)

- ชื่อแอป (launcher label): `YORUR5R5 PBMTH-v0.3.1 (MOBILE)` + ไอคอนแอป `@mipmap/ic_launcher` (adaptive icon ใช้ `gamepanel_logo` เป็นโลโก้, มี legacy PNG ครบทุกความหนาแน่น)
- FIRE + AIM: `ctrlStep` รายงาน `gameFire` เป็นจริงเมื่อ `finalFire` (ปุ่ม FIRE สั่งยิง) ด้วย จึงทำให้ Aim โหมด `ปุ่มยิงของเกม` ล็อกเป้าตอนกดปุ่ม FIRE ค้างและกำลังยิงจริง (ไม่ล็อกตอนพัก/สับมีด)
- หน้าใส่คีย์: หัวเรื่อง `YORUR5R5 PBMTH-v0.3.1 (MOBILE)`, คำบรรยาย `ShootingPoint MOBILE`, ซ่อนข้อมูล license server, บังคับใส่คีย์ใหม่ทุกครั้งที่เปิดแอป
- AIM: dropdown เลือก `ปุ่มยิงของเกม (ค่าเริ่มต้น)` หรือ `ปุ่ม AIM กดค้าง`
- แท็บ `ช่วยเหลือ / ASSIST`: FIRE + TRIG + `ปืนที่ใช้สับ` + `ดีเลย์รอให้ยิงซ้ำ` (-2000..2000 ms, step 1 ms; ค่าติดลบ = จ่อ fire ไว้ก่อน/เร็วสุด) + toggle เปิด/ปิดปุ่ม
- FIRE macro: กดค้าง FIRE → ยิง → เรียกปุ่ม `สับมีด 3 → 1` ของเกมผ่าน `inp.touch.sequenceKeys(-104, ["Digit3", "Digit1"])` (ปืนรองใช้ `Digit2`) → รอเกมกลับปืนหลัก → รอดีเลย์ → ยิงซ้ำ; ลด `CTRL_MS` เป็น 20ms; fallback manual ถ้าไม่มี touch sequence
- TURBO: แก้บั๊ก fast weapon swap — เดิมเก็บ `swK` ผิด stash (`wst`) แต่ getter อ่าน `ast.swK` ทำให้ตัวคูณเป็น 1 ตลอด; ตอนนี้เก็บ `ast.swK` แล้ว scale `switchTotal`/`switchTimer` จริงทุกครั้งที่สลับอาวุธ, toggle ทำงานตลอดเวลา ไม่เกี่ยวกับลูป FIRE, เอาปุ่มลอย TURBO ออก
- สไลเดอร์ทั้งหมดปรับละเอียด step 1 (ขนาด/ความโปร่งใส/Opacity/FOV px/Lead/Track/TURBO %/ดีเลย์/แผงเมนู)
- ปุ่ม: AIM/FIRE/TRIG ตั้งค่าขนาด/ความโปร่งใส/ตำแหน่งแยกกันได้ในแท็บปุ่มและโหมดจัดตำแหน่ง
- ESP: ลบ `เฉพาะที่อยู่ในจอ`/`แสดงเฉพาะในจอ`; poll 25ms + self-scheduling + proj optimize + gated matrix update; DISPLAY แยก toggle สถานะ Guard
- ไฟล์:
  - มือถือ ARM: `dist\PBStealthGecko-v0.3.1.apk` — `versionCode 24`, `0.3.1`, 148,569,185 bytes, SHA-256 `7f784cf537e8b0788b8bbe91966aaeed3544ee352580259518a295451fa6c3da`
  - อีมู universal 4 ABI: `dist\PBStealthGecko-v0.3.1-emu.apk` — `versionCode 25`, `0.3.1-emu`, 299,008,765 bytes, SHA-256 `4a44b6cf0210fa36a325239cf3452f8a8016f4a49484ccc392196a117d8bf972`
  - สำเนาทั้งสองอยู่ที่ `C:\Users\YoruDekD\Documents\PB-old-checkpoint1\` และเซ็น v2+v3 ผ่าน `apksigner verify`
- ทดสอบแล้ว: build Release ผ่านทั้งสอง ABI, `node --check` + bun minify-syntax/whitespace ผ่าน, test_ctrl (FIRE sequence Digit3→Digit1/Digit2, fallback, ดีเลย์ 0/400, fast swap `switchTotal`/`switchTimer` scale, aim gameFire, turbo %) + test_fire_aim (FIRE รายงาน gameFire=true ตอนกำลังยิง) + test_probe ผ่าน, `aapt dump badging` ยืนยัน label/versionCode/ABI และตรวจ APK ภายในมี background.js ใหม่
- ยังไม่ได้ทดสอบบน BlueStacks/มือถือ (ผู้ใช้แจ้งให้หยุดทดสอบบนเครื่องและจะเทสเอง); ยังไม่ได้ทดสอบสดในแมตช์จริง
- หมายเหตุ: ถ้าเครื่องเคยลง v0.3.0 หรือเก่ากว่า (debug signing) ต้องถอนก่อนติดตั้ง; v0.3.1 เซ็นคีย์เดียวกันติดตั้งทับได้


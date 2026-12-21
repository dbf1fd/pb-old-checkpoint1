---
title: Aimbot, BodyMap & Triggerbot
tags: [module, aim, trigger]
category: Feature
layer: Combat & Input
status: active
risk: medium
platforms: [PC, Android, iOS, Extension]
key_files: "Probe.cs, BodyMap.cs, NativeInput.cs, PBStealthGecko/src-readable/background.js"
---

# 02 — โมดูล Aimbot, BodyMap และ Triggerbot

เชื่อมโยงกับ: [[00-Home-Map]] · [[01-ESP-and-PVS]] · [[03-Weapon-Mods]] · [[04-Guard-and-Stealth]] · [[06-Platform-PC]] · [[07-Platform-Android]] · [[08-Platform-iOS]]

## 1. Aimbot / Aim Assist
- คำนวณมุมเป้าจากกระดูกเป้าหมาย (ใช้ `freshUpdate` อัปเดตกระดูกตัวไกลเช่นเดียวกับ [[01-ESP-and-PVS]])
- รองรับวง FOV ทั้งแบบองศา (`deg`) และพิกเซล (`px`), ปรับ `Smooth`, `Predict (ms)`, `Track` และระบบล็อกเป้าเดิม (Hysteresis)
- **Visible Only:** ยิง Raycast เช็กกำแพงทึบ (ทะลุกระจกได้, ไม่ล็อกทะลุกำแพง)
- ข้ามตัว `networkVisible === false` และไม่ล็อก Ghost จาก `net.__pbsSnd`

## 2. BodyMap (จุดห้ามล็อก `NEVER LOCK`)
- ไฟล์ `PBStealth/BodyMap.cs` บน [[06-Platform-PC]] แสดงหุ่นจำลองแบบคลิกเลือกส่วนที่ไม่ให้ Aim/Trigger ล็อก (ศีรษะ, คอ, อก, แขน, มือ, ขา, เท้า)
- Android [[07-Platform-Android]] (`BodyMapView.java` + `background.js`) แสดงแผนภาพ 10 ส่วน (head, neck, chest, pelvis, upperarm, forearm, hand, thigh, shin, foot) เมื่อเลือกกระดูกเป้า `auto`; จุดที่ห้ามเป็นสีแดง + X และนับ `ห้ามล็อค X/10 ส่วน`

## 3. Triggerbot
- PC: ตรวจจับเมื่อเป้ากลางจอทับกระดูกศัตรูที่มองเห็นจริง แล้วส่งคลิกยิงระดับ OS (`NativeInput.cs` / `SendInput`)
- Android build 6: ปุ่มลอย `TRIG` กดค้างในแท็บ `ช่วยเหลือ / ASSIST` (ต้องผ่าน guard และอยู่ foreground) ส่งสถานะผ่าน `triggerOn` เข้า `ctrlStep`

## 4. FIRE + AIM บน Android (v0.3.1 build 6)
- Aim มีโหมด `ปุ่มยิงของเกม (ค่าเริ่มต้น)` หรือ `ปุ่ม AIM กดค้าง`; ค่าเริ่มต้น Aim ปิด
- FIRE macro กดค้างในแท็บ `ช่วยเหลือ / ASSIST`: ยิง → สับมีดด้วย `inp.touch.sequenceKeys(-104, ["Digit3", "Digit1"])` (ปืนรอง `Digit2`) → รอเกมกลับปืนหลัก → รอดีเลย์ -2000..2000 ms → ยิงซ้ำ; `CTRL_MS = 20`
- จุดเชื่อมสำคัญ: `ctrlStep` รายงาน `gameFire: !!gameFire || !!finalFire` ทำให้ Aim โหมดปุ่มยิงเกมล็อกเป้าตอน FIRE กำลังยิงจริงเท่านั้น (ไม่ล็อกตอนพัก/สับมีด/รอดีเลย์)
- ยังไม่ได้ยืนยันในแมตช์จริง: ดีเลย์การเชื่อม FIRE→AIM ประมาณรอบ control/aim tick (~20-30 ms) + report round trip

## ไฟล์ที่เกี่ยวข้อง
- `PBStealth/Probe.cs` (`AimJs`, `TriggerJs`) · `PBStealth/BodyMap.cs` · `PBStealth/NativeInput.cs`
- `PBStealthGecko/src-readable/background.js` (`ctrlStep`, `aimStep`)
- `PBStealthGecko/app/src/main/java/com/yorur/pbstealthgecko/BodyMapView.java` · `FloatingControlView.java` · `MainActivity.java`
- `PBStealthIOS/Sources/EspOverlayView.swift` · `PanelView.swift`

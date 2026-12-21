---
title: ESP & Server PVS Culling
tags: [module, esp, pvs]
category: Feature
layer: Client Render & Net
status: active
risk: low
platforms: [PC, Android, iOS, Extension]
key_files: "Probe.cs, StealthProbe.cs, PBStealthGecko/src-readable/background.js, esp.js"
---

# 01 — โมดูล ESP และระบบจับศัตรูไกล (PVS)

เชื่อมโยงกับ: [[00-Home-Map]] · [[04-Guard-and-Stealth]] · [[06-Platform-PC]] · [[07-Platform-Android]] · [[08-Platform-iOS]] · [[09-Platform-Extension]]

## 1. Live ESP (ศัตรูในระยะ PVS)
- อ่านพิกัดและกระดูก 17 ชิ้นจาก `window.__pb` (เปิดผ่าน [[04-Guard-and-Stealth]])
- แก้บั๊ก `setMatrixGate(false)` ด้วยการปลด `root.matrixWorldAutoUpdate` ชั่วคราวตอนอัปเดตเมทริกซ์ (`freshUpdate` / `freshRootMatrix`)
- ข้ามตัวที่ `networkVisible === false` เพื่อไม่ให้วาดกล่องหลอกที่ `(0, 0, 0)`

## 2. PVS Ghost & Sound Cue (`net.__pbsSnd`)
- เซิร์ฟเวอร์เกม (`light-v1`) ตัด `posRot` ของตัวไกลนอก PVS แต่ยังส่งพิกัด 3D ผ่าน event:
  - เสียงเดิน / เสียงยิง (`lightPvs`, `combat.onEvent`)
  - ปาระเบิด (`throwCbs`) และโดนยิง (`hitCbs`)
  - พิกัดสุดท้ายก่อนหลุดสายตา (`last-seen`)
- เก็บ state ไว้บน non-enumerable `net.__pbsSnd` (ไม่สร้าง global บน `window` ไม่โดน [[04-Guard-and-Stealth]] จับ)
- กรองคนตายด้วย `aux.dead` และลบ slot ทันทีเมื่อรับ `killCbs` / `leaveCbs`

## 3. Skeleton & Fallback Box (มือถือ / iOS)
- Android [[07-Platform-Android]] (`PBStealthGecko`: `src-readable/background.js` + `EspOverlayView.java`) แสดงกรอบ/HP/ชื่อ/ระยะ/โครงกระดูก 16 ข้อต่อ 15 เส้น, FOV, crosshair, จุดล็อก + เส้นชี้เป้า และตัวกรองสี/ทีม/ระยะ/ความหนา/ความทึบ; poll 25 ms + self-scheduling + proj optimize + gated matrix update
- iOS (`EspOverlayView.swift`) คำนวณกรอบจากกระดูก 17 ชิ้น
- ถ้าตัวไกลเป็น LOD ไม่มีกระดูก sẽสร้างจุดอ้างอิง 2 จุด (`synthBoxBones`) ให้อัตโนมัติ
- Android v0.3.1 build 6 ลบตัวกรอง `เฉพาะที่อยู่ในจอ`/`แสดงเฉพาะในจอ`; DISPLAY แยก toggle สถานะ Guard; ยังไม่ได้ทดสอบความลื่นสดในแมตช์จริง

## ไฟล์ที่เกี่ยวข้อง
- `PBStealth/Probe.cs` · `PBStealth/StealthProbe.cs` · `PBStealth/BuiltinEsp.cs`
- `PBStealthGecko/src-readable/background.js` · `PBStealthGecko/app/src/main/java/com/yorur/pbstealthgecko/EspOverlayView.java` · `EspSettings.java`
- `PBStealthIOS/Sources/EspOverlayView.swift`
- `esp.js`

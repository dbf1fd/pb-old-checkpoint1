---
title: Weapon Mods (No Recoil / Spread / Reload / Swap)
tags: [module, weapon]
category: Feature
layer: Combat & Input
status: active
risk: medium
platforms: [PC, Android, iOS]
key_files: "Probe.cs (AssistJs), PBStealthGecko/src-readable/background.js"
---

# 03 — โมดูลช่วยยิงและปรับแต่งปืน

เชื่อมโยงกับ: [[00-Home-Map]] · [[02-Aim-and-Trigger]] · [[04-Guard-and-Stealth]] · [[06-Platform-PC]] · [[07-Platform-Android]] · [[08-Platform-iOS]]

## 1. No Recoil & No Spread
- ปรับระดับลดแรงดีดและการกระจายเป้าได้ 0–100%
- ใช้วิธี shadow เฉพาะบน instance ของปืน (`pb.player.addRecoil`, `w.syncCamera`, `addLook`, `recoilPitch`, `xhPrev`) **ไม่แก้ prototype หรือค่าคงที่ของเกม** เพื่อหลบการตรวจ `const-tamper` และ `recoil-tamper` ใน [[04-Guard-and-Stealth]]

## 2. Fast Reload & Fast Swap
- ปรับลด `reloadTime` และ `changeTime` แยกอิสระ (0–90%) เลียนแบบไอเท็มโบนัสของเกม
- Android `PBStealthGecko` v0.3.1 build 6 (แท็บ `TURBO`, toggle เปิด/ปิด ไม่มีปุ่มลอยแยก):
  - **Fast reload:** clone `w.abilities` ปัจจุบัน, บวก `reloadPct` (0-90, default 80) เข้า `abilities.reloadTime` แบบ cap ที่ `0.9` และเปิด `fastReload` ให้ทุกตระกูลปืน (`AR`, `MG`, `HG`, `SG`, `SMG`, `SR`); stack กับโบนัสไอเท็มของเกม
  - **Fast swap:** scale `switchTotal`/`switchTimer` ผ่าน instance accessor ด้วย `ast.swK = 1 - swapPct/100` (0-90, default 85) คูณกับ `changeTimeOf(def)` ที่รวมโบนัสไอเท็มแล้ว (multiplicative overlap กับไอเท็ม — คงพฤติกรรมนี้ไว้ก่อน)
  - **No recoil / No spread:** ใช้ shadow บน instance ของปืน; toggle ทำงานตลอดเวลา ไม่ผูกกับลูป FIRE
  - ปิด TURBO แล้วคืน `w.abilities` เดิมจาก `ast.abBase`

## ไฟล์ที่เกี่ยวข้อง
- `PBStealth/Probe.cs` (`AssistJs`, `AimJs`)
- `PBStealthGecko/src-readable/background.js` (`ctrlStep` ส่วน TURBO)
- `PBStealthGecko/app/src/main/java/com/yorur/pbstealthgecko/MainActivity.java` (แท็บ TURBO / ค่า settings)

---
title: Anti-Cheat Guard & Stealth Gate
tags: [module, security, guard, anticheat]
category: Security
layer: Guard & Network
status: active
risk: critical
platforms: [PC, Android, iOS, Extension]
key_files: "GuardPatcher.cs, background.js, GuardPolicyClient.java, GuardPolicy.swift, patch-core.js"
---

# 04 — โมดูลกันแบน, Guard Patcher และ Guard Gate

เชื่อมโยงกับ: [[00-Home-Map]] · [[05-License-and-OTA]] · [[01-ESP-and-PVS]] · [[06-Platform-PC]] · [[07-Platform-Android]] · [[08-Platform-iOS]] · [[09-Platform-Extension]]

## 1. 4-Point Digest-Neutral Guard Patcher
แพตช์ไฟล์ `pb-guard-*.js` เฉพาะตอนเบราว์เซอร์/host โหลดเป็น `Script` (ถ้า guard เรียก `fetch()` มาเช็ก hash เอง จะส่งไฟล์ต้นฉบับให้):
1. `GLOBAL_ALLOW` — เติม `__pb.*|` ไม่ให้ฟ้อง global แปลกปลอม
2. `host-flag` — เปลี่ยนเป็น `!0` เพื่อเปิด `window.__pb`
3. `debugger` — ตัด `debugger` ตัว fallback (อยู่นอก `pb.attest`)
4. `ForeignWatch` — ปิดการเรียก top-level `)try{Xt(window)}catch` → `)try{void 0}catch`

> ไม่แตะ body ของฟังก์ชันใน `globalThis[Symbol.for("pb.attest")]` ทำให้ผ่านการตรวจ Prove / Locate / Dump ได้

## 2. Signed Guard Policy (ECDSA P-256 Hot-Pin)
- เทียบชื่อไฟล์ + SHA-256 ของ `pb-guard-*.js` กับ policy ที่เซ็นด้วย ECDSA P-256 จาก `/api/v1/guard-policy`
- ถ้าเกมออก guard ใหม่ที่ไม่ตรง pin ระบบจะไม่แพตช์และกักฟีเจอร์ไว้ (`guardPassed=false`) จนได้ policy ใหม่

## 3. Android ปัจจุบัน — `PBStealthGecko` (v0.3.1 build 6)
- **Pin ใน `background.js`:** `pb-guard-hF8O43YM.js` / `aeddb0effbc994ee4cf5ee9c9acff8089fb5b2a4286887b4cadf68194eae73e2`
- **Stream interception:** ดักเฉพาะ `https://shootingpoint.xyz/bundle/pb-guard-*.js` (GeckoView WebExtension) แล้วแพตช์ top-level แบบเดียวกับ PC
- **`GuardPolicyClient.java`:** ดึง signed policy จาก `/api/v1/guard-policy` ตรวจ ECDSA P-256, cache ใน `SharedPreferences` (`pbgecko_guard_policy`), refresh ทุก 5 นาที / ตอน resume / ปุ่ม `อัปเดต Guard ทันที`; ค่า default ตรงกับ pin ใน `background.js`
- **สถานะในแอป:** รายงาน `guard_patched` (ไฟล์, bytes, sha) กลับ host Java ผ่าน native messaging และส่ง `/api/v1/guard-report`; แอปแสดงสถานะ guard และมี toggle `แสดงสถานะ Guard` ในแท็บ DISPLAY
- **ผลเมื่อ guard ไม่ตรง:** `background.js` ส่งไฟล์ต้นฉบับต่อ และ ESP/Aim รอ (`guardPassed=false`) ไม่ patch เอง
- **ที่ยังไม่ยืนยัน:** ยังไม่ได้ทดสอบสดว่า patch guard ทำงานในเกมจริงหลัง build 6 (ทดสอบเฉพาะ static/synthetic)

## ไฟล์ที่เกี่ยวข้อง
- `PBStealth/GuardPatcher.cs` · `GuardFetchPatcher.cs` · `GuardGate.cs` · `GuardPolicy.cs`
- `PBStealthGecko/src-readable/background.js` · `PBStealthGecko/app/src/main/assets/pbgecko_ext/background.js`
- `PBStealthGecko/app/src/main/java/com/yorur/pbstealthgecko/GuardPolicyClient.java` · `GuardPolicy.java`
- `PBStealthIOS/Sources/GuardPolicy.swift`
- `patch-core.js` · `scripts/guard-patch-core.mjs` · `scripts/guard-watch.mjs` · `scripts/check-patch-digest.mjs`

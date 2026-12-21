---
title: Platform — Chrome Extension
tags: [platform, extension, browser]
category: Platform
layer: Client Host
status: active
risk: medium
platforms: [Extension]
key_files: "manifest.json, guard-loader.js, patch-core.js, esp.js"
---

# 09 — แพลตฟอร์ม Chrome Extension

เชื่อมโยงกับ: [[00-Home-Map]] · [[01-ESP-and-PVS]] · [[02-Aim-and-Trigger]] · [[04-Guard-and-Stealth]]

## สถาปัตยกรรม
- `guard-loader.js` ดึง `pb-guard-*.js` สดจากหน้าเกม, แพตช์ 4 จุดด้วย `patch-core.js`, re-export ครบทั้ง 17 ตัว และลงทะเบียน overlay `<canvas>` เข้า `registerGameCanvas` (`e`)
- `esp.js` วาด ESP (Live + PVS Ghost เส้นประ) + Aimbot + เมนูลอยบนหน้าเว็บ

## ไฟล์หลัก
- `manifest.json` · `guard-loader.js` · `patch-core.js` · `guard-patched.js` · `esp.js`

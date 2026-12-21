---
title: PBStealth — Home Map (MOC)
tags: [moc, pbstealth, architecture]
---

# PBStealth — แผนผังความเชื่อมโยงระบบ

เปิด **Graph View** (`Ctrl + G`) เพื่อดูความเชื่อมโยงระหว่างโมดูล, เปิด [[PBStealth-Architecture.canvas]] เพื่อดูผังภาพรวม หรือเปิด [[PBStealth-Modules.base]] เพื่อดูฐานข้อมูลแบบตาราง/การ์ด

## โฟลว์การทำงานหลัก
1. [[05-License-and-OTA]] ยืนยันคีย์ลูกค้า (Ed25519) + heartbeat 60 วิ + ดึง Guard Policy (ECDSA P-256)
2. [[04-Guard-and-Stealth]] ดักตรวจ SHA-256 และแพตช์ `pb-guard-*.js` 4 จุด (Digest-Neutral) เพื่อเปิด `window.__pb`; ถ้าไม่ตรง pin/policy ฟีเจอร์จะรอ
3. [[01-ESP-and-PVS]] อ่านพิกัดสด + จับพิกัดตัวไกลนอก PVS (`net.__pbsSnd`) ส่งขึ้น Overlay
4. [[02-Aim-and-Trigger]] และ [[03-Weapon-Mods]] คำนวณเล็ง/ยิง/ลดดีดแบบปลอดภัยต่อ `pb-guard` (รวม FIRE + AIM และ TURBO บน Android build 6)

## แพลตฟอร์มทั้งหมด
- [[06-Platform-PC]] — Windows (`PBStealth.exe` + ImGui / GDI)
- [[07-Platform-Android]] — Android APK (`PBStealthGecko` v0.3.1 build 6, GeckoView 140)
- [[08-Platform-iOS]] — iOS IPA (`PBStealthIOS`)
- [[09-Platform-Extension]] — Chrome Extension (`esp.js` + `guard-loader.js`)

> หมายเหตุ: `PBStealthMobile` เดิมถูกลบออกจาก repo แล้ว; Android ปัจจุบันคือ `PBStealthGecko` — คู่มือ port/handoff อยู่ที่ `PBStealthGecko/PORTING.md`

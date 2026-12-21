---
title: Platform — iOS (PBStealthIOS)
tags: [platform, ios, mobile]
category: Platform
layer: Client Host
status: active
risk: low
platforms: [iOS]
key_files: "GameViewController.swift, EspOverlayView.swift, GuardPolicy.swift"
---

# 08 — แพลตฟอร์ม iOS (`PBStealthIOS`)

เชื่อมโยงกับ: [[00-Home-Map]] · [[01-ESP-and-PVS]] · [[02-Aim-and-Trigger]] · [[03-Weapon-Mods]] · [[04-Guard-and-Stealth]] · [[05-License-and-OTA]] · [[07-Platform-Android]]

## สถาปัตยกรรม
- พอร์ตระบบเดียวกับ [[07-Platform-Android]] ลง `WKWebView`
- ใช้ `webview.bin` ชุดเดียวกัน (ซิงก์ด้วย `sync-webview.mjs` พร้อมฝัง `PBWebviewSHA256` ใน `Info.plist`)
- ตรวจลายเซ็น `guard-policy` ด้วย `CryptoKit` (`GuardPolicy.swift`) และวาด ESP บน `EspOverlayView.swift`

## ไฟล์หลัก
- `PBStealthIOS/Sources/GameViewController.swift` · `GuardPolicy.swift` · `EspOverlayView.swift` · `PanelView.swift` · `WebviewCrypto.swift`
- `PBStealthIOS/Resources/webview.bin` · `PBStealthIOS/Info.plist`

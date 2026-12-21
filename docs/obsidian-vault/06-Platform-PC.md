---
title: Platform — PC (Windows)
tags: [platform, pc, windows]
category: Platform
layer: Client Host
status: active
risk: low
platforms: [PC]
key_files: "Program.cs, Bootstrap.cs, SettingsForm.cs, release.ps1"
---

# 06 — แพลตฟอร์ม PC (`PBStealth.exe`)

เชื่อมโยงกับ: [[00-Home-Map]] · [[01-ESP-and-PVS]] · [[02-Aim-and-Trigger]] · [[03-Weapon-Mods]] · [[04-Guard-and-Stealth]] · [[05-License-and-OTA]]

## 2 โหมดการทำงาน
1. **Bootstrap (Default Dev):** เชื่อมเบราว์เซอร์ผ่าน WinHTTP CDP → อ่านเฟรมด้วย `StealthProbe.cs` → วาดผ่าน ImGui/D3D11 Native Overlay (`pbs_overlay.dll`)
2. **Legacy / Customer Single-File (`LEGACY_DEFAULT`):** อ่านเฟรมด้วย `Probe.cs` → วาดผ่าน GDI Layered Window (`Overlay.cs`, `BuiltinEsp.cs`) พร้อมหน้าต่างตั้งค่า `SettingsForm.cs` + `BodyMap.cs`

## ไฟล์หลัก
- `PBStealth/Program.cs` · `Bootstrap.cs` · `SettingsForm.cs` · `BodyMap.cs`
- `PBStealth/Probe.cs` · `StealthProbe.cs` · `BuiltinEsp.cs` · `Overlay.cs`
- `scripts/release.ps1` → Obfuscar (`PBStealth/bin/Release-old-protected/PBStealth.dll`) → `scripts/pack-pc.mjs` (gzip + AES-256-GCM → `PBStealthHost/payload.bin`) → single-file publish `PBStealth/bin/Release-packed/PBStealthHost.exe`
- `PBStealthHost/Program.cs` · `PBStealthHost/PBStealthHost.csproj` (loader: ถอด `payload.bin` ใน memory แล้ว `AssemblyLoadContext.LoadFromStream` จากนั้นเรียก entry point ของ `PBStealth`)

## สถานะล่าสุด (v0.8.37 — 2026-12-21)
- ลูกค้า: `dist\YORUR5R5 Pc v0.8.37.exe` (single-file self-contained, 67,810,746 bytes, SHA-256 `4191cf8bead6d559993d698f5a81233347838756e56ef673de97d69493eac88d`)
- Obfuscar (RenameFields + HideStrings) → gzip → AES-256-GCM (`PBVAULT1`) → loader ถอดใน memory; exe ไม่มี plaintext `PBStealth.dll` / `license_core.dll` / `brand.png`
- ทดสอบเฉพาะ `--selftest` บน temp copy: ผ่าน (`OK: 50326 -> 50281 bytes, allowlist=True`); ยังไม่ทดสอบในเกม/แมตช์จริง
- ข้อจำกัด: key อยู่ใน loader ฝั่ง client และ decrypt แล้วอยู่ใน memory ไม่ใช่ commercial packer

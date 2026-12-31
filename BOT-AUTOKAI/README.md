# BOT-AUTOKAI — โปรแกรมสร้างจอ browser หลายจอ (Point Blank Web / shootingpoint.xyz)

> สถานะ: **v0.1 — in-app screen creator** (2026-12-24)
> โปรแกรมหลัก = `dist\BOT-AUTOKAI.exe` : WinForms + WebView2 — เปิดจอเกมหลายจอในหน้าต่างเดียว คล้าย PBAutoFarm แต่เขียนใหม่ให้เสถียรกว่า

## BOT-AUTOKAI.exe (โปรแกรมหลัก)

- หน้าต่างเดียวมี toolbar: `＋ เพิ่มจอ` · `▶ เปิดทั้งหมด` · `■ ปิดทั้งหมด` · `⚙ ตั้งค่าเริ่มต้น` + จำนวนจอ
- แต่ละจอ = การ์ด (card) ใน `FlowLayoutPanel`: ชื่อจอ · สถานะ · พื้นที่ WebView2 · ปุ่ม `▶ เปิด` `■ ปิด` `⟳` `🔑 บัญชี` `🗑`
- **เพิ่ม/แก้จอ**: ชื่อจอ, Username/Password หลัก, Username/Password สำรอง, auto-relogin, FPS lock (30/60/120/ไม่จำกัด), Resolution (640×360 / 854×480 / 960×540 / 1280×720)
- config: `%LOCALAPPDATA%\BOT-AUTOKAI\screens.json` · WebView2 data: `%LOCALAPPDATA%\BOT-AUTOKAI\wv2`

### ความเสถียร + ประหยัด RAM (เทียบของเก่า)
| จุด | ทำยังไง |
|---|---|
| 1 shared WebView2 environment | browser + GPU process เดียวสำหรับทุกจอ; แยก cookie/localStorage/browserId ต่อจอด้วย **`CoreWebView2ControllerOptions.ProfileName`** (profile `p-<name>`) — ถ้า profile ไม่รองรับ fallback เป็น environment + user-data dir ต่อจอ |
| flags | `--disable-background-timer-throttling --disable-renderer-backgrounding --disable-backgrounding-occluded-windows --disable-features=CalculateNativeWinOcclusion,msWebOOUI,msPdfOOUI --disable-extensions --disable-component-update --no-first-run --mute-audio --disable-background-networking --js-flags=--max-old-space-size=256` |
| crash | `ProcessFailed` → reload อัตโนมัติ; `NavigationCompleted` fail 3 ครั้ง → ปิด controller + เปิดใหม่ |
| เปิดจอ | ไม่เปิดอัตโนมัติ (กด ▶ เอง หรือ ▶ เปิดทั้งหมด) — กัน RAM/GPU spike ตอนเปิด |
| input | trusted CDP เท่านั้น (Zero-Injection — §16) ไม่มี inject/แก้ guard |

### ยังไม่ทำใน v0.1 (ต่อจากนี้)
- auto-login / auto-relogin (ใช้รหัสหลัก→สำรอง) — ต้องอ่านหน้า login ด้วย DOM/AX + CDP Input
- สร้างห้อง (`server 001 → EXPFARM → lobby → Criar sala`), popup handler, chat parser
- mirror / ส่งสถานะไป orchestrator (ดูส่วนล่าง — backend มีแล้ว)
- script เดิน/หัน/ยิง (walk profiles / recorder แบบ PBAutoFarm)
- vault รหัสเข้ารหัส (ตอนนี้เก็บ screens.json plaintext ใน LocalAppData)

## ส่วน supporting (ทำไว้ก่อนหน้า — ยังใช้ได้)
- `dist\orchestrator.exe` (Go, 10 MB): REST+SSE+UI embed+allocator+timer — server side สำหรับ portal/admin/queue (README เดิมเก็บไว้ใน docs/PLAN.md §22)
- `dist\BOT-AUTOKAI-Agent.exe` (C#): agent headless ต่อ orchestrator (สำหรับ multi-machine farm ในอนาคต)
- `dist\BOT-AUTOKAI-Proto.exe` + `dist\ui\`: ดู UI prototype (Admin / Customer / Flows)
- `docs\`: PLAN.md (§1–23) · CUSTOMER-FLOW.md · EDGE-CASES.md · UXUI.md · uxui-*.html

## Source
```
BOT-AUTOKAI/
  app/            ← BOT-AUTOKAI.exe (Program.cs, App.csproj)  ★ โปรแกรมหลัก
  orchestrator/   ← Go backend
  agent-cs/       ← C# agent
  proto-app/      ← UI prototype shell
  docs/           ← เอกสาร + flow diagrams
  dist/           ← ไฟล์รันจริง
```

Build (app):
```
cd BOT-AUTOKAI\app
dotnet publish -c Release -r win-x64 --self-contained false -p:PublishSingleFile=true -p:IncludeNativeLibrariesForSelfExtract=true -o ..\dist
```

อ้างอิงของเก่า: `C:\Users\YoruDekD\Desktop\PBAutoFarm\HANDOFF.md` — selector เกม (`.rs-box`, `input.rs-in[data-in="name"]`, `button[data-save]`, …) ใช้ต่อยอดในเฟสถัดไปได้

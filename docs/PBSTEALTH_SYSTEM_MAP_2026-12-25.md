# PBStealth — System Map / คู่มือจดจำระบบ (2026-12-25)

> Current version: **v0.8.68** (customer PC build, `LEGACY_DEFAULT`)
> Repo: `C:\Users\YoruDekD\Documents\PB-old-checkpoint1`
> Branch: `pbstealthgecko-pro`

---

## 1. ภาพรวมโปรเจกต์

PBStealth PC = โปรแกรมช่วยเล่น/อ่าน狀態เกมผ่าน Chromium CDP + overlay OS + SendInput
โครงหลักมี 2 pipeline:

| Pipeline | ใช้เมื่อ | ลักษณะ |
|---|---|---|
| **Legacy (ลูกค้า)** | build ด้วย `LEGACY_DEFAULT` / `build-customer.ps1` / `build-old.ps1` | WinForms GDI overlay + Probe.js อ่าน state + SendInput + CDP Fetch guard patch |
| **Bootstrap (internal)** | `--stealth` หรือ build ที่ไม่ define `LEGACY_DEFAULT` | WinHTTP CDP + ImGui overlay (`pbs_overlay.dll`) + `GuardFetchPatcher` |

Customer release ใช้ **legacy** เป็นหลัก

---

## 2. Guard / Anti-cheat bypass stack

### 2.1 พฤติกรรมของ guard ปัจจุบัน
- Live guard: `slotCore-*.js` (~56 KB) มี `Symbol.for("pb.attest")` + ฟังก์ชัน guard
- Guard checks:
  - `patchedNatives` / `gl-hook` (WebGL, WebSocket, EventTarget, rAF, performance.now, requestPointerLock, addEventListener, Function.toString)
  - `proto-tamper`, `extra-canvas`, `chams-material`, `gl-depth`
  - `automation` (webdriver/playwright/puppeteer/selenium/tool symbols)
  - `unknown-global`, `foreign-code`, `devtools`
  - `input-synthetic`, `time-tamper`, `const-tamper`, `hp-tamper`, `speed-tamper`, `recoil-tamper`
  - `pb.attest` 9097/9098, `data-guard` 9094/9095, `guard-beat` 9007
- Guard รายงาน cheat ผ่าน opcode **9007** ไปที่ chat connection

### 2.2 GuardPatcher / GuardFetchPatcher
- ดัก `Fetch.enable` pattern `*bundle/*.js*` ที่ stage Response
- อ่าน body ของทุก bundle script
- ตรวจ guard ด้วย content markers (ไม่ pin ชื่อ/SHA):
  - `pb.attest` + marker ใดก็ได้ใน:
    `sendCheatSelfReport`, `cheatReportBody`, `sendGuardBeat`, `guardProbes`, `patchedNatives`, `guard-beat`, `pb-ac-telemetry-v1`, `GuardBeatTimer`, `ClientSentinel`
- เจอ guard → `GuardGate.MarkOk` + best-effort `GuardPatcher.PatchGuard`
  - patch allowlist `__pb.*` (ถ้ามี anchor)
  - host flag const → `!0` (ถ้ามี)
  - strip `debugger`
  - disable top-level foreign-code watcher `fn(window)`
  - หา anchor ไม่เจอ → serve original guard ไม่ block
- ถ้าไม่เจอ guard ภายใน 55 วิ → `GuardGate.MarkBypass` (fail-open)
- `ScanForm` timeout 66 วิ → `MarkBypass`
- `GuardGate.MonitorLoaded`: policy mismatch = log เท่านั้น (ไม่ stop play)
- `GuardPolicy`: signed policy ECDSA; ใช้จริงแค่ `min_app` (บังคับอัปเดตแอป)
- **patches only `resourceType=="Script"`**; guard fetch/XHR จึงเห็น original bytes (9094/9095)

### 2.3 GuardWireShield (`pb-base-*.js` top-level)

> **Update 2026-12-27:** The hardcoded `Adreno (TM) 740 / SM-S918B / Chrome 124` values
> below describe the 2026-12-25 PC snapshot. PBStealthLite Android payload V3 now drives
> 9003/9096/9030 from a per-HWID weighted device profile (38 global phones, tiers 3/2/1)
> and normalizes `eng=chromium`, `pl=0`, `bb=177`. See `PBStealthLite/README.md`.
- หา chat singleton regex 3 แบบ:
  - `x=fn("chat")??new C`
  - `x=fn("chat")`
  - `x=fn("chat")??` / `||`
- Append top-level IIFE ต่อท้าย pb-base **ไม่แก้ function ใน `pb.attest`**
- Wrap `chat.connection.send` instance (non-enumerable)
- **9007**: beat = kind `guard-beat` ผ่าน; non-beat ถูก drop
  - เรียน beat opcode dynamic (`__beatOp` เริ่ม 9007)
- **9003** perfReport: sanitize `ac` → `patched:[], synth:0`, preserve `auth` (ถ้าไม่ใช่ bool → true), คง `n`/`gv`; ถ้า mobile → `mobile=true, gpu=Adreno (TM) 740, screen=[412,915,2.625], res=[1082,2402], ua mobile, fps/fps_low≤120`
- **9096** fingerprint: cache `mob`; ถ้า mobile → ลบ `wk`, `gr=Adreno (TM) 740`, `pf=Linux armv8l`, `tp=5`, `sw/sh=412/915`, `aw/ahh=412/915`, `cd=24`, `dpr=2.625`, `hc=8`, `dm=8`, `ar=48000`, `br=Chromium 124|Google Chrome 124`, `cp=Android`, `ca=arm`, `cb=64`, `cw=false`, `cm=SM-S918B`, `cpv=14.0.0`, `md=a0o1v0`, `c2` hash จาก bid, `ua` mobile
- **9030**: device/reason/mouse coherent กับ `mob`; mobile → `[2,0,0]`, desktop → `[1, reason, mouse]`
  - `mob` init จาก UA ตอนติดตั้ง (กัน race ก่อน 9096)
- Fallback unknown opcode + UTF-16 JSON: object มี `ac` → sanitize; มี `mob+v/src` → sanitize 9096

---

## 3. Anticheat ช่องอื่นที่ค้นพบ (นอก guard)

| ช่อง | ไฟล์ | สถานะ |
|---|---|---|
| 9003 perfReport + `ac` heartbeat | `perfReport-DHx5Y-RB.js` | ถูก GuardWireShield sanitize |
| 9096 browser fingerprint | `boot-C40Qgx-1.js` | mobile sanitize แล้ว; desktop ปล่อยตรง |
| 9030 device/input | `testBots-DAlnNvuw.js`, `roomClient` | coherent แล้ว |
| P2P host worker anti-cheat (`aim-*`, `pvs-*`, `fast-reload`, `fast-swap`, `rate`, `trigger-rate`, `ammo-*` ฯลฯ) | `worker-yMB_xnTT.js`, `session-DYFFujp8.js` | open-P2P ใช้ behavior caps + ปิด ItemBoost/KnifeSwap; server-hosted ยังเสี่ยง behavior |
| Server-side behavior | server/GM panel | client bypass ไม่ได้; คุม human settings |
| Admin PC Checker (forensic) | filesystem/registry/Defender/prefetch/extension | ดูข้อ 6 |

---

## 4. ฟีเจอร์ PRO / TURBO

### 4.1 ฟีเจอร์
- ESP overlay (box/skeleton/HP/name/dist/weapon)
- Aim assist (FOV/smooth/bone/predict/track)
- Triggerbot (SendInput)
- NoRecoil / NoSpread (`Probe.AssistJs`)
- ItemBoost reload/swap (`Probe.ItemBoostJs`)
- KnifeSwap
- FPS overlay/unlock
- Mobile Bypass (`Probe.MobileSpoofJs`)
- CaptureGuard (`WDA_EXCLUDEFROMCAPTURE`)
- Remote settings / plugins / AntiTamper

### 4.2 `Probe.AssistJs` (NoRecoil/NoSpread)
- hook instance `pb.player.addLook`/`addRecoil` (ไม่ใช่ prototype)
- shadow `w.xhPrev` (spread) + `w.recoilPitch` (aimRay)
- ไม่แตะ `w.recV`/onRecoil → guard recoil-tamper feed natural
- `BuiltinEsp.MaxNoSpread = 0.60f` (ลด spread สูงสุด 60%, เหลือ natural 40%)
- `MaxNoRecoil = 0.85f`

### 4.3 `Probe.ItemBoostJs` (reload/swap)
- reload: `abilities.fastReload` ครบ 6 family + `abilities.reloadTime` getter
  - cap สัมพัทธ์/absolute: `MaxItemReload=0.85f`, `MaxItemReloadMs=2500f`
  - ตัวอย่าง 2.5s → ~0.375s; 4.3s → ~1.8s; 0.7s → ~0.105s
- swap: shadow `w.switchTotal` getter
  - `MaxItemSwap=0.65f`, `MaxItemSwapMs=500f`
- **ความเสี่ยง**: reload เกิน 350ms budget ของ worker `fast-reload` ถ้า server/lightMatch ตรวจ timing เข้ม

### 4.4 TURBO / behavior caps
- `BuiltinEsp.ClampSafety()` รันทุก config load/save:
  - AimFov ≤25° / ≤450px, smooth 4..60, predict ≤80ms, track ≤1.0
  - Item reload ≤85%, swap ≤65% (absolute 2500ms/500ms)
  - Recoil/Spread ≤85%
  - KnifeSwapDelay ≥350ms
  - Trigger down 25ms, gap 75ms
- `p2pSafe = snap.Ok && !snap.Authoritative && !snap.LightMatch`
  - true เฉพาะ open-P2P/client-hosted
  - ใน p2pSafe: AimFov ≤15°, smooth ≤50°, trigger gap 150ms, ปิด ItemBoost + KnifeSwap
- Server/lightMatch ปกติ (authoritative=true หรือ lightMatch=true) ได้ TURBO เต็มตาม caps

### 4.5 Mobile Bypass
- launch browser mobile UA + `--touch-events=enabled` (+ mobile UA)
- `Probe.MobileSpoofJs` document-start:
  - instance getters: userAgent/appVersion/platform/maxTouchPoints/userAgentData (non-enumerable)
  - `matchMedia` = `Proxy(origMM, {apply})` → toString ยัง `[native code]`
  - `ontouchstart`, storage clear `pb.room.pcInput.*`, URL `touch=0` via history.replaceState
  - pointer events pointerType→touch, keydown keyCode→229 (instance event property)
- guard ปล่อยให้ผ่าน: 9096/9003/9030 sanitize ตามข้อ 2.3
- ความเสี่ยงที่ยังเหลือ:
  - navigator own-property descriptors / matchMedia identity ถ้าเกมเพิ่ม check
  - account/IP/browserId เดิม (ban-evade/browser-evade)
  - server-side behavior checks

---

## 5. External vs Inject (สถานะจริง)

### External / OS-level
- `Overlay.cs` WinForms layered window (GDI+), `FpsOverlay.cs`
- `CaptureGuard.cs` (`WDA_EXCLUDEFROMCAPTURE`)
- `NativeInput.cs` SendInput (trusted), `MouseWatch.cs` WH_MOUSE_LL hook
- browser launch Process.Start + CDP WebSocket
- network license/policy/update, local encrypted state

### CDP Fetch JS response rewrite (in-memory script)
- `GuardPatcher` / `GuardFetchPatcher`: guard source patch + pb-base GuardWireShield append
- ไม่แก้ไฟล์ดิสก์ ไม่ลง DLL เข้า browser/game

### In-page JS injection (CDP)
- `Probe.Js` / `SkeletonJs` / `AimJs` / `TriggerJs` / `ItemBoostJs` / `AssistJs` ผ่าน `Runtime.evaluate`
- `FpsCounterJs` + `MobileSpoofJs` ผ่าน `Page.addScriptToEvaluateOnNewDocument`
- `ReaderPayload.Js` compile out ใน `LEGACY_DEFAULT` (มีเฉพาะ `--stealth`)

**สรุป: ไม่ใช่ external 100%** — ยังมี CDP Runtime.evaluate + document-start script + Fetch rewrite

---

## 6. Forensic footprint / Admin PC Checker

Admin scanner (PB / ShootingPoint PC Checker) ตรวจ:
- ไฟล์เกม `.3Pack` header, Proxy DLL ใน game dir
- UserAssist / MUICache ของ exe
- Windows Defender exclusions
- Browser extensions, Prefetch ratios, process history

สิ่งที่ PBStealth ทำแล้ว:
- ไม่แตะ game directory / ไม่มี Proxy DLL / ไม่มี extension / ไม่ขอ Defender exclusion
- state folder: `%LOCALAPPDATA%\RuntimeCache` (hidden)
  - `state.dat` = AES-256-GCM encrypted config
  - `cache.dat` = encrypted guard policy cache
  - `profile\` = persistent browser profile
  - `trace.log` = เขียนเฉพาะเมื่อ env `PBSTEALTH_LOG=1`
- migrate old `%LOCALAPPDATA%\PBStealth` config/policy แล้วลบ old log/config/native folder
- native license DLL extract `%TEMP%\svc-xxxxxxxxxx.dll` + clean on exit + stale >6h startup
- UpdateService temp `upd-*`
- browser port สุ่ม 40000-61000 (attach 9222), ลบ `--remote-allow-origins=*`, ลบ `--disable-blink-features=AutomationControlled`
- profile เดิม `pbstealth-profile`/`cr-*` ถูก adopt มาเป็น persistent profile ครั้งแรก
- **1-Click Clean** (Settings/Tray) = kill browser + ClearCache + ClearFingerprint + ResetProfile
  - เปลี่ยน identity/cookies/localStorage/pbweb.mac/pbweb.bid เฉพาะตอนกดปุ่มนี้

---

## 7. ไฟล์สำคัญ

| ไฟล์ | หน้าที่ |
|---|---|
| `PBStealth/Program.cs` | main, license, config, ProbeLoop/AssistLoop, browser launch, profile |
| `PBStealth/Probe.cs` | Probe.Js, AimJs, TriggerJs, ItemBoostJs, AssistJs, MobileSpoofJs, FpsCounterJs |
| `PBStealth/BuiltinEsp.cs` | ESP/aim/trigger state, ClampSafety caps |
| `PBStealth/GuardPatcher.cs` | legacy path Fetch guard patch + GuardWireShield append |
| `PBStealth/GuardFetchPatcher.cs` | bootstrap path Fetch patch |
| `PBStealth/GuardGate.cs` | guard state/passed/block/bypass status |
| `PBStealth/GuardPolicy.cs` | signed hot-pin policy (advisory + min_app) |
| `PBStealth/GuardWireShield.cs` | pb-base shield + 9007/9003/9096/9030 + opcode fallback |
| `PBStealth/SecureStore.cs` | encrypted generic local state |
| `PBStealth/Cleaner.cs` | cache/fingerprint/profile cleaning (1-Click Clean) |
| `PBStealth/BrowserLocator.cs` | find/launch browser, port/profile args |
| `PBStealth/NativeInput.cs` | SendInput OS input |
| `PBStealth/Overlay.cs` / `Plugins.cs` | GDI/ImGui overlay |
| `PBStealth/CaptureGuard.cs` | WDA_EXCLUDEFROMCAPTURE |
| `PBStealth/LicenseClient.cs` | license server + native Ed25519 verify |
| `PBStealth/UpdateService.cs` | auto update manifest/exe |
| `PBStealth/README.md` | build/version history + artifact hashes |
| `docs/EXTERNAL_GUARD_BYPASS_PLAN_2026-12-25.md` | external-only plan + Admin checker notes |
| `docs/GUARD_WIRE_SHIELD_2026-12-25.md` | guard wire shield research/PoC |
| `docs/GUARD_SLOTCORE_BAN_ANALYSIS_2026-12-25.md` | slotCore guard analysis/ban notes |
| `PBStealth/scripts/brave-debug.cmd` | launch Brave debug port 9222 (dev scan) |

---

## 8. CLI / Env / Paths

CLI flags (Legacy):
- `--url <url>`, `--port <n>`, `--attach`, `--browser <path>`, `--profile <path>`
- `--no-fetch`, `--mobile`, `--no-mobile`, `--ua <ua>`, `--no-nav`, `--settings`
- `--clean <cache|print|profile|all>`
- `--selftest <guard.js>`, `--evaltest`, `--leakprobe` (dev)
- Bootstrap: `--stealth`, `--legacy`, `--no-overlay`, `--sendinput`, `--strict-license`, `--allow-trial`, `--dma`, etc.

Env:
- `PBSTEALTH_LOG=1` → เปิด file log `%LOCALAPPDATA%\RuntimeCache\trace.log`
- `PBSTEALTH_PREAUTH_KEY` → preauth license (dev)

Paths:
- config: `%LOCALAPPDATA%\RuntimeCache\state.dat`
- guard policy cache: `...\RuntimeCache\cache.dat`
- browser profile: `...\RuntimeCache\profile`
- log (optional): `...\RuntimeCache\trace.log`
- old `%LOCALAPPDATA%\PBStealth` ถูก migrate/ลบอัตโนมัติ

---

## 9. Build / Release

- Customer standalone exe:
  `powershell -ExecutionPolicy Bypass -File .\PBStealth\build-customer.ps1`
  → `PBStealth/dist/PBStealth-<version>.exe`
- Full protected release:
  `powershell -ExecutionPolicy Bypass -File .\scripts\release.ps1`
  → dev, protected DLL (`bin/Release-old-protected`), payload.bin, packed host exe
- Pack/upload PC payload:
  `PBStealthHost\pack-pc-payload.ps1` → KV `payload:pc:latest`
  (ปัจจุบัน **ยังไม่อัป KV** รอเทสเครื่องก่อน)
- Latest v0.8.68 artifacts:
  - `PBStealth/dist/PBStealth-0.8.68.exe` — 67,833,362 B — SHA-256 `87c0ed4eefa3b2fe5a66f61a627b491511883c784e4acbe3aa50a8c09728a2f4`
  - `PBStealth/bin/Release-old-protected/PBStealth.dll` — 2,559,488 B — SHA-256 `19d09742924812c2d244ddf637324756ae4dfdef9ebd55a5dadb44e91af18557`
  - `PBStealth/bin/Release-packed/PBStealthHost.exe` — 65,953,527 B — SHA-256 `b09df1ed973cce6e090a438c9a3447e7e559a0feec90dd2ac428bd57286d0cac`
  - `PBStealthHost/payload.bin` (local) — 1,982,695 B — SHA-256 `a942b80e0dcb763dd1eb2c7a8e2deb1ea6d3239e56fe127b06e1ad9f80d0208e`

---

## 10. Pre-flight checklist ก่อนเทส/ปล่อย

1. ใช้ `PBStealth-0.8.68.exe` หรือ build ใหม่; อย่าใช้ payload KV เก่า
2. ตรวจว่าผ่าน GuardGate (log ไม่มี block; ถ้าไม่ผ่านทุกฟีเจอร์จะ lock)
3. ถ้าเคยโดนแบน: กด 1-Click Clean + ใช้บัญชี/IP ใหม่
4. อย่าเปิด DevTools/F12; อย่าใช้ Playwright/Puppeteer/headless/incognito
5. ตั้ง aim/trigger/ItemBoost ให้สมจริง; open-P2P ปิด ItemBoost/KnifeSwap อัตโนมัติ
6. ตรวจ mobile bypass: 9096/9003 mobile fields, 9030 device=2
7. ถ้าเจออาการ ให้เปิด `PBSTEALTH_LOG=1` แล้วดู `RuntimeCache\trace.log`
8. Admin PC Checker: ระวัง config/log/old tools/Defender exclusions/ProxyDLL ในเครื่อง

---

## 11. Known risks / pending

- **Mobile spoof ยังไม่ coherent 100%**: 9003/9096 sanitized แต่ navigator descriptor own-property, matchMedia Proxy, event property overrides ยังตรวจจับได้ถ้าเกมเพิ่ม check
- **Account/IP/browserId เดิม**: ban-evade/browser-evade ยังเสี่ยง; ต้อง 1-Click Clean + fresh account/IP
- **Server-side behavior**: aim/trigger/ItemBoost timing/statistics ยังถูกตรวจแยก; ItemBoost 85% เสี่ยง fast-reload สูง
- **P2P worker**: open-P2P ปิด ItemBoost/KnifeSwap แต่ worker ยังจับ aim/pvs/rate จากพฤติกรรม
- **Forensic**: exe/prefetch/UserAssist/MUICache ยังมีร่องรอยตามธรรมชาติ; config/log ลดความเสี่ยงแล้วแต่ไม่ invisible 100%
- **KV payload** ยังไม่ upload; **live-test** ยังไม่ได้ทำ
- งานค้างอื่น: iOS IPA rebuild (ต้อง macOS/Xcode), Android payload/APK บางตัว, PC recoil live test, admin UI smoke test

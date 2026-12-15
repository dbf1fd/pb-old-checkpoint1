# สถาปัตยกรรม `shootingpoint_runtime.exe` (ละเอียด)

เอกสารนี้อธิบายสถาปัตยกรรมจากของจริง: PE header, import table (Ghidra), strings, และ JS ที่ฝังใน `.rdata`.
แยกชัดเจนระหว่าง **observed** (อ่านได้จากไบนารี) กับ **inferred** (อนุมานจากโครงสร้าง).
ไม่มี offset/ชื่อฟังก์ชันที่เดา — จุดที่กู้ไม่ได้จะบอกว่า "กู้ไม่ได้".

---

## 0. ภาพรวม

`shootingpoint_runtime.exe` = **native C++ (MSVC) Win32 console app** — ไม่ใช่ .NET, ไม่ใช่ extension.
ทำหน้าที่เป็น **external overlay + CDP client** และมีโหมด **DMA (hardware)** เป็นทางเลือก.
ตัวโปรเซสไม่ได้ inject DLL เข้า browser, ไม่มี `ReadProcessMemory`/`WriteProcessMemory`/`CreateRemoteThread`.
มัน "คุย" กับ Chromium ผ่าน DevTools Protocol (WinHTTP WebSocket) แล้วฉีด JS ก้อนเดียวเพื่ออ่าน state,
วาด overlay ในหน้าต่างแยก และยิงด้วย `SendInput`.

ชื่อภายในที่พบ: `SFPlus Stealth CDP Runtime Locator`, `sfplus_runtime`, `shootingpoint_runtime starting (argc=`,
`sffx.*` (symbol namespace), `pb-pmap`, `pb-gun`.

---

## 1. ข้อมูลไบนารี (observed)

```
Format        : PE32+ x86_64
Compiler      : MSVC C++ (VCRUNTIME140 / MSVCP140, RTTI .?AV<lambda_...>)
ImageBase     : 0x140000000
EntryPoint    : 0x1400F6750 (RVA 0xF6750, .text)
Subsystem     : 3 = CONSOLE
Sections      : .text / .rdata / .data / .pdata / .rsrc / .reloc
DllChar       : 0xC160 (HIGH_ENTROPY_VA, DYNAMICBASE, NX, GUARD_CF, TERMINAL_SERVER_AWARE)
Imports       : 378 | Exports: 0 | Functions (Ghidra auto): 1907
```

DLL → บทบาท:

| DLL | บทบาท |
|---|---|
| `WINHTTP.DLL` | WebSocket client ไป CDP (`WinHttpWebSocketCompleteUpgrade/Send/Receive`) |
| `WS2_32.DLL` | socket/TCP ทั่วไป |
| `USER32.DLL` | `SendInput`, window/keyboard, `SetWindowDisplayAffinity` |
| `KERNEL32.DLL` | process/memory/thread พื้นฐาน, `OpenProcess` |
| `D3D11 / DXGI / D2D1 / DCOMP / DWRITE / D3DCOMPILER_47` | render overlay (ImGui + D3D11) |
| `BCRYPT / CRYPT32` | ตรวจ signature ของ license |
| `IPHLPAPI` | enum network adapter |
| `ADVAPI32 / OLE32 / OLEAUT32 / SHELL32` | registry/COM/shell |
| `vmm.dll` (dynamic, ไม่โผล่ IAT) | DMA hardware (โหลดตอนรัน) |

---

## 2. แผนผังชั้น

```
┌──────────────────────────────────────────────────────────────────────┐
│ Sffx/Brave/Chrome/Edge (Chromium)                                     │
│   renderer page: shootingpoint.xyz                                    │
│     - Player Map (three.js objects)                                   │
│     - injected reader JS  ── console.debug ──┐                        │
└─────────────────────────────────────────────┼────────────────────────┘
                                               │ CDP page WebSocket
                                               ▼
┌──────────────────────────────────────────────────────────────────────┐
│ shootingpoint_runtime.exe                                             │
│                                                                       │
│  [Bootstrap/WinMain]                                                  │
│      ├─ arg parse (--chrome, --dma, --dma-file, --launch-shootingpoint)│
│      ├─ license init/verify                                          │
│      ├─ BrowserLocator  (paths, DevToolsActivePort, port scan)        │
│      └─ threads: CDP reader · frame ingest · overlay render · DMA     │
│                                                                       │
│  [CDP Client]  WinHTTP WebSocket                                      │
│      Runtime.enable / evaluate / callFunctionOn / queryObjects /      │
│      getIsolateId / releaseObjectGroup / Target.setAutoAttach         │
│                                                                       │
│  [Frame ingest]  parse frame line → entity list + camera + HUD        │
│                                                                       │
│  [Overlay]  ImGui over D3D11/DXGI (+D2D/DComp/DWrite)                 │
│      WDA_EXCLUDEFROMCAPTURE, click-through, bind to game HWND         │
│      menu: Aim/ESP/Radar/License/Updater                              │
│                                                                       │
│  [Input]  SendInput (aim/trigger/anti-recoil)                         │
│                                                                       │
│  [DMA]  vmm.dll (VMMDLL_*), optional: Zero-CDP hardware mode          │
└──────────────────────────────────────────────────────────────────────┘
```

---

## 3. Bootstrap / entry (observed strings)

- `shootingpoint_runtime starting (argc=`
- args ที่พบ: `--chrome`, `--launch-shootingpoint`, `--dma`, `--dma-file`.
- `[chrome_debug]`, `chrome_debug.log`, `chrome_debug: ` (logging).
- `SHOOTINGPOINT_LICENSE_KEY`, `PB_LICENSE_KEY`, `license_key.txt`, `license_key.tmp`.
- `[!] License not active yet. Press INSERT in-game to enter your LIC-... key`
- `The overlay will close and restart with the previous .exe.` (relaunch/update)

Entry ที่ `0x1400F6750`; ชื่อฟังก์ชันภายในกู้ไม่ได้ (ไม่มี PDB/symbol) — ที่เหลือยืนยันจาก string/JS.

---

## 4. Browser discovery + CDP transport (observed)

Strings:

```
[+] Attaching stealth CDP (port ...
Attaching CDP target on port
[!] No CDP targets found across all browser ports (
CDP target list exceeds 1 MiB
No CDP targets found (
DevToolsActivePort
Found ShootingPoint contextId=
CDP: play executionContextDestroyed cid=
```

Browser path ที่ค้น:

```
\BraveSoftware\Brave-Browser\Application\brave.exe
\Google\Chrome\Application\chrome.exe
\Microsoft\Edge\Application\msedge.exe
+ Program Files / Program Files (x86)
brave.exe chrome.exe chromium.exe msedge.exe opera.exe vivaldi.exe thorium.exe ...
```

CDP commands ที่ปรากฏ:

```
Runtime.enable
Runtime.evaluate
Runtime.callFunctionOn
Runtime.queryObjects
Runtime.releaseObjectGroup
Runtime.getIsolateId
Runtime.executionContextCreated / Destroyed / Cleared
Target.setAutoAttach
```

แนวทาง: หา target ที่ URL เป็น shootingpoint → ต่อ page-level WebSocket → เปิด `Runtime` เพื่อรับ
`executionContext*` (track contextId) → ฉีด reader ผ่าน `Runtime.evaluate`/`callFunctionOn` →
ดึงเฟรมกลับทาง `Runtime.consoleAPICalled` (ค่าเริ่มต้น) หรือ poll (`Runtime.evaluate` อ่านค่า).

---

## 5. In-page reader (JS ที่ฝังใน .rdata) — หัวใจของสถาปัตยกรรม

### 5.1 หลักการซ่อนตัว

ความเห็นในโค้ด (observed):

```
Keep our state on the game's own global object instead of window, so
Object.getOwnPropertySymbols(window) shows nothing that is ours.
Nothing of ours may show up in Object.keys(window): the anti-cheat
guard diffs that list against its baseline every 250 ms. State lives
under a symbol, and the CDP binding is read once and deleted below.
Frames leave through Runtime.consoleAPICalled: no property on window,
no binding to add, nothing for the guard's Object.keys diff to see.
The console function is captured once, so a later console.debug override
by the page cannot silence the frame channel.
```

คีย์ทั้งหมดเป็น **Symbol** (ไม่นับใน `Object.keys`):

```
Symbol.for("sffx.state")      // host object: ctx, hud, transport, emitStats, ...
Symbol.for("sffx.frame")      // ฟังก์ชัน emit เฟรม
Symbol.for("pb.pmap.stream")  // state ของ producer (pmap/smap/cam/gen/boneCache)
Symbol.for("sf.p")            // product/lease/allyHudMap
Symbol.for("pb.attest")       // อ่านอย่างเดียว เพื่อหา module ของเกม
```

การเข้าถึง state ใช้ `globalThis[Symbol.for(...)]` / `window[Symbol.for("pb.pmap.stream")]`
(state object) — ไม่มี string key บน `window`.

### 5.2 การ acqu ข้อมูล (discovery pipeline)

จาก strings:

```
Discovery: querying Map.prototype in ctx=
Discovery: Map.prototype lookup returned no objectId
Discovery: queryObjects(Map) returned empty
Discovery: cached_players hit / miss
Discovery: playersMap not found yet (will retry)
Discovery: PointBlank playersMap acquired -> launching 17-bone + team stream
HUD: yy.prototype not found (retry in 5 s)
HUD: yy instance attached to sffx.state
```

ลำดับ:

1. `Runtime.evaluate("Map.prototype")` → `Runtime.queryObjects(Map.prototype)` → ได้ทุก Map.
2. `Runtime.callFunctionOn` กับ array ของ Map → กรองหา Map ที่ value มี field player
   (`visual`/`hp`/`team`/`alive`, หรือ match ชื่อจาก `pmap` hint) → ได้ **playersMap**.
3. หา HUD class `yy` ผ่าน `pb.attest.get("bundle/main-*.js")` (read-only) แล้ว `queryObjects`
   หา instance → `sffx.state.hud`.
4. หา camera: `sffx.state?.ctx?.camera` (และ fallback จาก scene/root).
5. เริ่ม **frame producer** (ดู §5.3).

### 5.3 Frame producer

Signature (observed):

```js
function(playersMap, allyHudMap, generation, lease, checkVisibility = true) { ... }
```

owner/state:

```js
{ handle:0, cam, emit, playersMap, allyHudMap, lease, generation,
  checkVisibility, peekMs:550, expiresAt:null, lastActivity:0 }
```

- **lease/generation**: เฟรมผูกกับ `generation` และ `expiresAt`; ถ้า context เปลี่ยน/หมดอายุ → producer ถูกแทน.
  `emit(generation + "|DEAD")` เมื่อหมด; `gen` ป้องกันเฟรมข้ามรอบ.
- **bones**: 17 จุด (ดู `BONES_17.md`) — `Bip01_Head` … `Bip01_R_Foot`;
  world pos = `bone.matrixWorld.elements[12..14]`.
- **visibility / wall check**: `sim.traceRay(eye, endpoint)` ผ่าน collision meshes
  (`buildMapMeshes(cam)`, `colMeshes`, `bvhIdx`), ray budget = 2 เมื่อ `checkVisibility`;
  `colLoading/colReady` คุมจังหวะ build.
- **peek predictor**: เก็บ position history ต่อผู้เล่น (`peekMs:550`) เพื่อทำนายตำแหน่ง.
- **team stream**: `localTeam` จาก player ที่ `local===true`.

### 5.4 สอง transport (ไม่มี window property ทั้งคู่)

```
Frame transport: Runtime.consoleAPICalled (no window property)
Poll frame transport
```

- **console**: `console.debug` ที่ capture ไว้ (native) → CDP event `Runtime.consoleAPICalled`.
  ถ้าเกม override `console.debug` ทีหลัง ก็ไม่ตัดช่อง เพราะ capture ไว้แล้ว.
- **poll**: `sffx.state.transport = "poll"` → เก็บเฟรมล่าสุดใน `state.frame` ให้ฝั่ง exe อ่านผ่าน
  `Runtime.evaluate` (เหมาะกับกรณีไม่อยากได้ console event).

### 5.5 รูปแบบเฟรม (observed, exact)

```js
const frameLine = `${st.gen}|${vp.map(v => v.toFixed(6)).join(",")}|${lx.toFixed(3)},${ly.toFixed(3)},${lz.toFixed(3)},${cap},pb_gun|${pstr}|${cPitch.toFixed(6)},${cYaw.toFixed(6)},${psx.toFixed(5)},${psy.toFixed(5)}#pbmeta|${mstr}#pbhud|${hstr}#pbblips|${blipStr}`;
```

ถอดเป็นส่วน:

```
gen | vp(joined) | lx,ly,lz,cap,pb_gun | players | pitch,yaw,psx,psy
   #pbmeta|...   #pbhud|...   #pbblips|...
```

- `vp` = view/projection matrix (หรือชุดค่าที่ใช้ proj) — 6 ตำแหน่งทศนิยม.
- `lx,ly,lz` = ตำแหน่ง local player, `cap` = ?, `pb_gun` = อาวุธ.
- `pstr` = ข้อมูลผู้เล่น (bone/team/hp ภายใน), `mstr` = map meta, `hstr` = HUD, `blipStr` = radar blips.
- มี telemetry: `Frame format v2: pitch=%.4f yaw=%.4f proj=%.3f/%.3f`,
  `#pbstats|console|avg|max|fps|bytes`, `#pbstats|` รายงานทุก ~10 วิ.

> หมายเหตุ: `vp.map(...).join(",")` กับ `#pbmeta`/`#pbhud`/`#pbblips` เป็นสัญญาณว่าเฟรมถูกออกแบบ
> ให้ parse ฝั่ง native แบบ delimiter ไม่ใช่ JSON (ลด overhead).

---

## 6. Overlay / rendering (observed)

Strings:

```
Uses WDA_EXCLUDEFROMCAPTURE on overlay and panel.
Overlay bound game window: title='
Overlay initialized: menu_available=
struct PS_INPUT { float4 pos : SV_POSITION; ... }   // D3D11 pixel shader (ImGui)
##AimBones ##bonemode ##BoneOpts ##StealthCard ##LicenseCard ##LicenseKeyInput
##NavWindowingOverlay ##RecoilCard ##AimMain ##AimFOV ##AimLeftCol
Insert / Esc: Close | F8: Aim | F7: Bone | Auto Save
Aimbot, triggerbot, recoil and auto-spray
Stealth & Controls / Recoil & Spray / Overlay Radar / License & Updates
```

องค์ประกอบ:

- **D3D11 + DXGI swapchain** วาด overlay; ใช้ **D2D1/DComp/DWrite** สำหรับ text/panel;
  **D3DCompiler_47** คอมไพล์ shader; เป็น **ImGui** (เห็น `##id`, `PS_INPUT`, `NavWindowingOverlay`).
- **WDA_EXCLUDEFROMCAPTURE** ทั้ง overlay และ panel → ไม่ติด screen capture/stream ส่วนใหญ่.
- **bind กับหน้าต่างเกม**: `Overlay bound game window: title='...'` — หา HWND ของ browser/game
  แล้ววาง overlay ตามตำแหน่ง/ขนาด (ไม่ใช่ fullscreen จอเฉย ๆ).
- **click-through**: overlay ไม่รับ mouse; เมนู ImGui เปิดด้วย `Insert`/`Esc`.
- ฟีเจอร์ในเมนู: Aimbot, triggerbot, recoil/auto-spray, ESP (enemy/teammate), Radar, bone target,
  aim FOV ring, visible check, peek predictor, license, updater.

---

## 7. Aim / input (observed + inferred)

Strings: `Aim pre (hitscan)`, `Aim warning cone`, `aim_enabled`, `aim_lead_ms`, `aim_prediction`,
`aim_visible_only`, `aim_warn_deg`, `Aimbot`, `Two-stage aim`, `Nearest Bone`, `Fixed Bone`,
`Smart Pre-Bone`, `Target Bone (F7 cycles)`, `Predicts target movement based on frame latency, Smooth, and scope`,
`F8 - Aim`, `F7 - Bone`, `Visible Check##aim`, `Draw Aim FOV`.

- ใช้อินพุตระดับ OS: `SendInput` → event `isTrusted=true` (ไม่ติด `input-synthetic` ของ guard).
- aim คำนวณจาก world→screen ด้วย camera จากเฟรม, bone ที่เลือก, smoothing, lead/prediction,
  visible check (raycast), warning cone/FOV.
- ไม่มี hook `isTrusted` / ไม่แก้ event ใน page (ต่างจาก extension เก่า).

---

## 8. DMA path — "Zero-CDP" (observed)

Strings:

```
[+] vmm.dll detected next to executable -> auto-entering Zero-CDP DMA mode.
[+] Zero-CDP DMA hardware mode active (Press Ctrl+C to stop).
DMA hardware session initialized (vmm.dll + FPGA)
DMA:FPGA | Scanning browser GPU uniform rings
VMMDLL_Initialize / PidGetFromName / PidList / Map_GetPteU / Map_GetVadU /
MemReadEx / MemSearch / Scatter_Initialize / Scatter_PrepareEx / Scatter_ExecuteRead
--dma / --dma-file
Streaming zero-CDP DMA fixture from:
```

- ถ้ามี `vmm.dll` ข้าง exe → โหมด DMA (อ่าน memory ของ browser ผ่าน FPGA/hardware) โดยไม่ต้อง CDP.
- `--dma-file` = replay fixture (ไฟล์) สำหรับทดสอบโดยไม่ต้องมี hardware.
- DMA อ่าน GPU uniform rings / memory; เสี่ยง/ซับซ้อน แต่ไม่ทิ้งร่องรอย CDP ใน page.

---

## 9. License / update (observed)

```
Verifying license with server...
[+] License ACTIVE (
[!] License status:
SHOOTINGPOINT_LICENSE_KEY / PB_LICENSE_KEY / license_key.txt / license_key.tmp
shootingpoint-license-v1
Invalid license signature encoding / Invalid license timestamp
Signed license receipt expired or has invalid time
Server did not provide a signed license receipt
Downloading and verifying update... please wait.
```

- key `LIC-...` ใส่ผ่าน ImGui (`INSERT`) หรือ env `SHOOTINGPOINT_LICENSE_KEY`.
- ตรวจ signed receipt ด้วย `BCRYPT`/`CRYPT32`, verify กับ server, เก็บ `license_key.txt`.

---

## 10. ทำไม guard มองไม่เห็น (anti-detection design)

| กลไก | ผลกับ `pb-guard` |
|---|---|
| state ใต้ `Symbol.for(...)` บน `globalThis` | `Object.keys(window)` diff ไม่เจอ (Symbol ไม่ถูกนับ) |
| เฟรมออกทาง `console.debug` ที่ capture ไว้ | ไม่มี property/binding บน window; `console.debug` ไม่ถูก override |
| ฉีด JS เฉพาะผ่าน `Runtime.evaluate`/`callFunctionOn` | ไม่มี script tag / ไม่มี global ชื่อ string |
| overlay เป็น HWND แยก + `WDA_EXCLUDEFROMCAPTURE` | ไม่มี canvas ใน page → `extraCanvases`/`chamsScan` ไม่จับ |
| ไม่ hook prototype/native | `patchedNatives`/`protoTamper` ผ่าน |
| อ่าน `pb.attest` อย่างเดียว (ไม่แก้ bundle) | attest digest ตรง (ไม่เหมือน extension ที่ patch guard) |
| ไม่ใช้ `Runtime.enable`? (ใช้เฉพาะ executionContext) | ไม่เพิ่มร่องรอยใน page; `Object.keys` ไม่เปลี่ยน |
| `SendInput` ระดับ OS | `isTrusted=true` → ไม่เข้า `input-synthetic` |
| ไม่มี `ReadProcessMemory`/`WriteProcessMemory`/`CreateRemoteThread` | ไม่มี memory injection ให้สแกน (CDP path) |

**Tell ที่เหลือ (ไม่ใช่ guard แต่เป็น risk):**
- command-line `--remote-debugging-port` (ถ้าเกมเริ่ม fingerprint)
- `chrome.debugger` infobar (ถ้าใช้ extension path)
- process name / overlay window (ถ้าเกมเริ่ม enum window/process)
- `Runtime.enable` ทำให้ CDP ส่ง event — ในบิลด์นี้ guard ไม่ได้วัด

---

## 11. Threading model (inferred)

ไม่ได้ decompile เธรดจริง — อนุมานจากโครงสร้าง:

- **main thread**: message loop + ImGui overlay render (D3D11 present), input hotkeys.
- **CDP reader thread**: WinHTTP WebSocket recv loop → dispatch `Runtime.consoleAPICalled` /
  `executionContext*` → parse frame.
- **frame producer**: รันใน page (rAF/timer) ตาม lease/generation; ส่งเฟรมออก.
- **DMA worker** (ถ้าเปิด): thread อ่าน vmm.dll + scatter.
- **updater/license**: งาน network แยก.

---

## 12. Verified vs inferred

| ข้อ | สถานะ |
|---|---|
| PE header, entry, sections, DllChar, imports count | observed |
| DLL/API ที่ใช้ (WinHTTP, D3D11, SendInput, vmm.dll) | observed |
| frame line format, symbols, transports, 17-bone, traceRay | observed (JS ฝังใน .rdata) |
| overlay เป็น ImGui+D3D11+WDA | observed (strings/shader) |
| license flow (BCRYPT/CRYPT32/server) | observed (strings) |
| DMA flow (VMMDLL_*) | observed (strings/imports) |
| ชื่อฟังก์ชันภายใน / ตำแหน่งฟังก์ชัน | **กู้ไม่ได้** (ไม่มี PDB) |
| เธรด/ลำดับเรียกที่แน่นอน | inferred |
| ค่า threshold/พารามิเตอร์ภายใน | observed บางตัว (string), ที่เหลือ inferred |

---

## 13. สรุปสถาปัตยกรรมเป็นประโยคเดียว

> exe เป็น **ตัวอ่าน state นอก page**: ต่อ CDP ผ่าน WinHTTP, ฉีด JS ที่เก็บทุกอย่างใต้ Symbol,
> รับเฟรมผ่าน `console.debug`/poll, วาด overlay แยก HWND ที่ซ่อนจาก capture, ยิงด้วย `SendInput`,
> และมี DMA (`vmm.dll`) เป็นทางเลือก — จึงไม่เหลือร่องรอยให้ guard ที่อยู่ใน page ตรวจ.

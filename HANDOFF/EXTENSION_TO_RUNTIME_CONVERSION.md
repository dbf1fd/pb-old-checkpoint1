# EXTENSION → RUNTIME — แปลง extension JS ให้เดินแบบ `shootingpoint_runtime.exe` (pb-guard-clean)

เขียนจากของจริง: PE ของ `shootingpoint_runtime.exe` (Ghidra 12.2 headless + static parse) เทียบกับ
`pb-guard-patched` ที่ถอดได้ (`guard-patched.js`) และ extension root JS ทั้งชุด (`bg.js`, `mobile-spoof.js`,
`injector.js`, `esp.js`). ไม่มี offset/ชื่อฟังก์ชันที่เดา — ทุกบรรทัดมีที่มา.

---

## 0. คำตอบสั้น

`shootingpoint_runtime.exe` ไม่ใช่ extension และไม่เคยแตะ page realm. มันคุย **CDP** จากโปรเซสนอก
(WinHTTP WebSocket), ฉีด JS แค่ก้อนเดียวที่เก็บ state ใต้ `Symbol.for(...)`, ดึงเฟรมออกทาง
`console.debug` → `Runtime.consoleAPICalled`, วาด overlay ใน HWND แยก (ImGui + D3D11,
`WDA_EXCLUDEFROMCAPTURE`), และเล็งด้วย `SendInput`. guard จึงไม่เห็น global/canvas/hook/attest mismatch.

Extension ถูกแบนเพราะมันทำตรงข้ามทั้งหมด: อยู่ใน MAIN world, patch guard, สร้าง canvas ในหน้า,
ตั้ง global ชื่อ string, hook native, spoof input. **การจะ "ทำให้เหมือน exe" = ย้ายงานออกจาก page realm
ไม่ใช่ปรับหน้านิดหน่อย.** ส่วนที่ port ได้จริงมี 4 อย่าง: (1) state ใต้ Symbol, (2) อ่านผ่าน `pb.attest`,
(3) เฟรมทาง `console.debug`, (4) overlay/อินพุตนอกหน้า. ส่วน `guard-loader.js`/`patch-core.js`/DNR redirect
คือตัวที่ทำให้แบนหนักที่สุด — ต้องลบ.

---

## 1. Target facts (ตรวจแล้ว)

```
Target      : C:\shootingpoint_runtime\shootingpoint_runtime.exe
SHA-256     : d2ed6064c1e33499c5296a933453e40316f9f10c02c05b1ffb5a1122be28bf5a
Format      : PE32+  x86_64  (MSVC C++; VCRUNTIME140 / MSVCP140, RTTI .?AV<lambda_...>)
ImageBase   : 0x140000000
EntryPoint  : 0x1400F6750   (RVA 0xF6750, อยู่ใน .text)
Subsystem   : 3 = CONSOLE
Sections    : .text RVA 0x1000 sz 0xFBAF1 | .rdata 0xFD000 sz 0x8EC92 | .data 0x18C000 | .pdata 0x18D000 | .rsrc 0x196000 | .reloc 0x197000
DllChar     : 0xC160  (HIGH_ENTROPY_VA, DYNAMICBASE, NX_COMPAT, GUARD_CF, TERMINAL_SERVER_AWARE)
Imports     : 378   Exports: 0   Functions (Ghidra): 1907
```

DLL ที่โหลด:

```
WINHTTP (WinHttpOpen/Connect/OpenRequest/WebSocketCompleteUpgrade/Send/Receive/Close)
WS2_32  (WSAStartup, connect)            USER32  (SendInput)
KERNEL32 (OpenProcess)                   IPHLPAPI (adapter enum)
D3D11 / DXGI / D2D1 / DCOMP / DWRITE / D3DCOMPILER_47   (ImGui overlay)
BCRYPT / CRYPT32 (license sign/verify)   ADVAPI32 / OLE32 / OLEAUT32 / SHELL32
```

ไม่มี `ReadProcessMemory` / `WriteProcessMemory` / `CreateRemoteThread` / `VirtualAllocEx` เลย.
⇒ **ไม่ inject เข้า browser, ไม่อ่าน process memory.** ทั้งหมดคือ CDP + overlay + SendInput.
(DMA เป็นทางเลือก: โหลด `vmm.dll` แบบ dynamic, import `VMMDLL_*` ไม่โผล่ใน IAT.)

Strings ที่ยืนยันเจตนา:

```
SFPlus Stealth CDP Runtime Locator
Frame transport: Runtime.consoleAPICalled (no window property)
  "no property on window, no binding to add, nothing for the guard's Object.keys diff to see"
  "Nothing of ours may show up in Object.keys(window): the anti-cheat guard diffs that list
   against its baseline every 250 ms. State lives under a symbol, and the CDP binding is read
   once and deleted below."
Runtime.evaluate / Runtime.callFunctionOn / Runtime.queryObjects / Runtime.enable
Runtime.consoleAPICalled / Runtime.executionContextCreated
Target.setAutoAttach     SendInput     WDA_EXCLUDEFROMCAPTURE
```

JS ที่ exe ฉีด (ฝังใน .rdata, ยืนยันจากไบต์):

```js
// key ที่ใช้ — ทั้งหมดเป็น Symbol ไม่มี string key บน window
Symbol.for("sffx.state")     // host object เก็บ ctx/hud/pmap
Symbol.for("sffx.frame")     // ฟังก์ชัน emit เฟรม
Symbol.for("pb.pmap.stream") // ตัวอ่าน players Map ของเกม
Symbol.for("sf.p")           // product/lease

// เฟรมออกทาง console.debug (native ที่ capture ไว้ — ไม่ override)
const consoleDebug = (typeof console.debug === "function" ? console.debug : console.log).bind(console);
const pbEmit = (line) => {
  const s = globalThis[Symbol.for("sffx.state")];
  if (s && s.transport === "poll") { s.frame = line; return; }   // โหมด poll
  consoleDebug(line);                                            // โหมด consoleAPICalled
};
Object.defineProperty(globalThis, Symbol.for("sffx.frame"), { value: pbEmit, configurable: true });
```

```js
// หา object ของเกมจาก attest map ของ guard เอง (อ่านเฉย ๆ ไม่แก้)
(() => {
  const att = globalThis[Symbol.for('pb.attest')];
  if (!att || typeof att.get !== 'function') return null;
  const mods = att.get('bundle/main-<hash>.js');
  const list = Array.isArray(mods) ? mods : [mods];
  for (const mod of list) {
    if (typeof mod === 'function' && mod.name === 'yy' && mod.prototype) return mod.prototype;
    for (const n in mod) { const f = mod[n];
      if (typeof f === 'function' && f.name === 'yy' && f.prototype) return f.prototype; }
  }
  return null;
})()
```

```js
// หา players Map ผ่าน queryObjects(Map.prototype) แล้ว callFunctionOn กรอง
function(){
  const pmaps = [], smaps = [];
  for (const m of this) {                       // this = ทุก Map instance
    if (!m || m.size < 1 || m.size > 64) continue;
    const v = m.values().next().value;
    if (!v || typeof v !== 'object') continue;
    if ('visual' in v && 'team' in v && 'hp' in v && 'alive' in v) pmaps.push(m);
    else if ('local' in v && 'team' in v && 'kills' in v) smaps.push(m);
  }
  if (!pmaps.length) return null;
  // ... match smap ด้วย nickname จาก localStorage['pb.session.resume'] (อ่านอย่างเดียว)
  return pmaps[pmaps.length - 1];
}
```

---

## 2. guard วัดอะไร (จาก `guard-patched.js` — ชื่อ export จริง)

registry ที่ guard freeze (`qx`): `ClientSentinel`, `patchedNatives`, `protoTamper`, `unknownGlobals`,
`extraCanvases`, `chamsScan`, `toolTraces`, `automationTraces`, `sendCheatSelfReport`,
`sendGuardBeat`, `GuardBeatTimer`, `ClockWatch`, `ClockSamples`, และค่าคงที่:
`UNKNOWN_GLOBAL_MIN=3`, `EXTRA_CANVAS_SHARE=0.25`, `CHECK_MS=250`, `GUARD_SAMPLE_MS=1000`,
`RECOIL_FLOOR_DEG=0.9`, `GL_NATIVES` (16 ตัว), `CHEAT_CLIENT_REQ=9007`.

| check (export) | วัด | ตัวที่ทำให้ extension โดน |
|---|---|---|
| `unknownGlobals` (`D0`) | `Object.keys(window)` เทียบ baseline ทุก 250 ms, ใหม่ ≥3 = `unknown-global` | `__pbMobileSpoofActive`, `__pbRetryDevicePatch`, `__pbMobileState`, `__pbSetLocalDevice`, `__pbMatchHost`… (≥3 ทันที) |
| `toolTraces` (`B0`) | regex global `^__(esp\|silent\|chams\|norecoil\|menu…)$` + DOM id list + storage key list | `__esp*`, `__espSkelColor`, storage `pbFakeMobile`/`pbEspMenu` |
| `patchedNatives` (`h0`) | `toString` ของ WebGL 16 ตัว, `WebSocket.send`, `EventTarget.prototype.addEventListener`, rAF, `performance.now`, `Function.prototype.toString`, `setTimeout` ต้องมี `[native code]` | `console.table` override, `matchMedia`, navigator getters, periph `addEventListener` wrapper |
| `extraCanvases` (`_0`) | canvas ที่ไม่ใช่ของเกม และไม่ styling overlay, พื้นที่ ≥25% จอ | canvas ESP ใน `esp.js` (`document.createElement("canvas")` + append body) |
| `chamsScan` (`C0`) | `depthTest`/`depthWrite` ของ material + ชื่อ material แปลก | ถ้า esp แก้ material ทำ wallhack |
| `automationTraces` (`I0`) | `navigator.webdriver`, `$cdc_*`, playwright/puppeteer/selenium | (extension ไม่โดนข้อนี้) |
| `protoTamper` (`g0`) | `Function.prototype.toString` ของ fn ที่ freeze | hook ใดก็ตามที่ทำให้ toString เพี้ยน |
| attest 9097/9098 | digest `SHA-256(fn.toString())` ของ `bundle/<file>` | **patch guard / redirect guard** = digest เพี้ยน |

---

## 3. ตารางแปลง: extension → exe

| ส่วนของ extension (ไฟล์) | โดน check | exe ทำอะไรแทน | ต้องแปลงเป็น |
|---|---|---|---|
| `bg.js` `GUARD_RULE` (DNR redirect `pb-guard-*` → `guard-loader.js`), `guard-loader.js`, `patch-core.js`, `guard-patched.js` | attest digest (9097/9098) + `sendCheatSelfReport` ถูก kill | **ไม่แตะ guard เลย**; อ่าน `globalThis[Symbol.for('pb.attest')]` เพื่อหา object | **ลบทิ้ง.** ไม่ redirect, ไม่ patch, ไม่ kill self-report. อ่าน attest map อย่างเดียว |
| `mobile-spoof.js` (navigator/matchMedia/DPR/`console.table`/`ontouchstart`/periph `addEventListener`/`isTrusted`) | `patchedNatives`, `unknownGlobals`, `input-synthetic` | ไม่มี override ในหน้า; spoof ที่ชั้น browser: `Emulation.setUserAgentOverride`, `Emulation.setDeviceMetricsOverride`, `Emulation.setTouchEmulationEnabled` | ย้ายไป CDP `Emulation.*`; ลบ MAIN-world patch ทั้งหมด |
| globals ชื่อ string: `__pbMobileSpoofActive`, `__pbRetryDevicePatch`, `__pbMobileState`, `__pbSetLocalDevice`, `__pbMatchHost`, `__pbSession`, `__pbRecoilChunks`, `__pbScanRecoil`, `__pbProbe`, `__pbEvecFail`, `__pbViteScanDone`, `__esp*`, `__skelWarned` | `unknownGlobals` (≥3), `toolTraces` | ทุก state ใต้ `Symbol.for(...)` — `Object.keys` มองไม่เห็น | เปลี่ยนทุก `window.__x =` → `globalThis[Symbol.for("x")] =`; ห้าม string key บน window |
| `esp.js` canvas + menu DOM (`createElement("canvas")`, append body, 2D ctx) | `extraCanvases` (≥25% จอ), `toolTraces` (DOM id) | overlay = HWND แยก (ImGui + D3D11), `WDA_EXCLUDEFROMCAPTURE`, click-through | วาดนอกหน้า ไม่มี canvas ใน page |
| `esp.js` อ่าน `window.__pb`/`__pbR` + material depth | `chamsScan`, และ `__pb` ถูกซ่อนนอก localhost | อ่าน scene/camera ผ่าน attest object (read-only) + `traceRay` ของเกม | ห้ามแก้ `depthTest/depthWrite`; อ่าน camera/scene จาก attest/`queryObjects` |
| `mobile-spoof.js` spoof `isTrusted`, kill `input.takeUntrusted`, ลบ `input.untrusted`, ลบ `pb.room.pcInput.v1` | `input-synthetic`, `recoil-tamper` | `SendInput` = OS event, `isTrusted=true` จริง | เล็ง/ยิงจากโปรเซสนอกด้วย `SendInput`; ลบ input spoof ในหน้า |
| storage keys `pbFakeMobile`, `pbMobileOff`, `pbweb_periph`, `pbEspMenu`, config | `toolTraces` (storage list) + pcInput detector | ไม่เขียน storage (อ่าน `pb.session.resume` เฉย ๆ) | เก็บ config ในแอปนอก; ไม่เขียน storage ราย session |
| `injector.js` (สร้าง `<script>` ฝัง esp.js ใน page) | ทุกข้อข้างบน (เพราะผลคือโค้ดใน page) | ฉีดผ่าน `Runtime.evaluate` อย่างเดียว | ไม่มี content script MAIN world |

> เส้นแบ่งเดียว: **โค้ดที่รันใน page realm ถูกตรวจ; โค้ดที่อยู่ฝั่ง CDP/โปรเซสนอกไม่ถูกตรวจ.**
> extension ปัจจุบันเอาโค้ดเข้า page (`world:"MAIN"` + `injector.js` + `esp.js`) จึงแพ้ตั้งแต่โครงสร้าง.

---

## 4. ถ้าจะเก็บเป็น extension: port ด้วย `chrome.debugger`

แทน content script MAIN world ด้วย debugger API — extension process พูด CDP เอง, ไม่ต้องมีโค้ดใน page
นอกจากก้อนที่ฉีดผ่าน `Runtime.evaluate` (Symbol-keyed เหมือน exe). `chrome.debugger` ไม่ตั้ง
`navigator.webdriver` และไม่มี `$cdc_*`.

```js
// manifest: "permissions": ["debugger", "tabs"], host_permissions ตามเดิม; ลบ content_scripts/injector/esp ออก
const VERSION = { major: 1, minor: 3 };            // chrome.debugger protocol 1.3

async function attach(tabId) {
  await chrome.debugger.attach({ tabId }, "1.3");
  await chrome.debugger.sendCommand({ tabId }, "Runtime.enable");
  chrome.debugger.onEvent.addListener(onEvent);
}

async function send(tabId, method, params = {}) {
  return chrome.debugger.sendCommand({ tabId }, method, params);
}

// 1) ฉีด reader แบบ symbol-keyed (คัดลอก pattern จาก exe — ไม่ใส่ string key บน window)
async function injectReader(tabId) {
  const src = `(() => {
    const S = Symbol.for("sffx.state"), F = Symbol.for("sffx.frame");
    const host = globalThis[S] || (globalThis[S] = {});
    if (typeof globalThis[F] === "function") return 1;
    const dbg = (console.debug || console.log).bind(console);
    const emit = (line) => { const s = globalThis[S];
      if (s && s.transport === "poll") { s.frame = line; return; }
      dbg(line); };
    Object.defineProperty(globalThis, F, { value: emit, configurable: true });
    return 1;
  })()`;
  const r = await send(tabId, "Runtime.evaluate", { expression: src, returnByValue: true });
  return r.result && r.result.value;
}

// 2) ดักเฟรมจาก console.debug
function onEvent(source, method, params) {
  if (method === "Runtime.consoleAPICalled" && params.type === "debug") {
    const line = (params.args || []).map(a => a.value ?? "").join(" ");
    if (line.startsWith("PBFRAME|")) renderOverlay(line);   // parse + วาดนอกหน้า
  }
}

// 3) ตัวอ่าน players Map ผ่าน queryObjects + callFunctionOn (เหมือน exe)
async function acquirePlayers(tabId) {
  const ev = await send(tabId, "Runtime.evaluate", { expression: "Map.prototype", objectGroup: "pb" });
  const q = await send(tabId, "Runtime.queryObjects", { prototypeObjectId: ev.result.objectId, objectGroup: "pb" });
  const fn = `function(){ /* filter 'visual'/'team'/'hp'/'alive' → return best map */ }`;
  const found = await send(tabId, "Runtime.callFunctionOn", {
    objectId: q.objects.objectId, functionDeclaration: fn, returnByValue: false, objectGroup: "pb"
  });
  await send(tabId, "Runtime.releaseObjectGroup", { objectGroup: "pb" });
  return found.result.objectId;   // เก็บเป็น objectId ใช้ต่อ (หรืออ่านค่าแล้วปล่อย)
}
```

ข้อจำกัดของการเก็บเป็น extension:
- overlay ยังต้องเป็นหน้าต่างแยก (extension popup/offscreen + native host วาด) — **ห้าม canvas ในหน้า** ไม่งั้น `extraCanvases` จับ.
- `SendInput` ทำจาก extension ตรง ๆ ไม่ได้ ต้องมี native host (หรือใช้ exe ที่มีอยู่แล้ว). ถ้าใช้ JS `dispatchEvent` เล็ง = `isTrusted=false` → `input-synthetic`.
- `chrome.debugger` ขึ้น infobar "started debugging" — เป็น tell ระดับผู้ใช้ ไม่ใช่ tell ที่ guard วัด.

---

## 5. ต้องลบ / ต้องเก็บ (สรุปเป็นไฟล์)

ลบ:
```
bg.js         → บล็อก GUARD_RULE (id 9102) + guardSyncCheck ทั้งหมด
guard-loader.js / patch-core.js / guard-patched.js      ← ตัวการ attest mismatch
manifest.json → content_scripts (ทั้ง injector.js และ mobile-spoof.js world:MAIN); web_accessible esp.js
injector.js   → ทั้งไฟล์
mobile-spoof.js → navigator/matchMedia/DPR/console.table/addEventListener/isTrusted/global ทั้งหมด
esp.js        → in-page canvas + DOM panel + window.__pb* ทั้งหมด
```

เก็บ/แปลง (ถ้าใช้ exe โดยตรง ไม่ต้องทำอะไร — มันทำครบแล้ว):
```
state ใต้ Symbol.for()        เก็บ
อ่าน pb.attest map            เก็บ
console.debug → consoleAPICalled เก็บ
queryObjects(Map) + callFunctionOn เก็บ
Emulation.* สำหรับ mobile     เพิ่ม (แทน navigator patch)
SendInput สำหรับ aim          เก็บ (ฝั่ง native)
overlay HWND + WDA_EXCLUDEFROMCAPTURE เก็บ
```

---

## 6. Repro / verify

```powershell
# static (ทำแล้ว)
#   Ghidra: imports=378 exports=0 functions=1907, entry 0x1400F6750
#   dump: dump\ghidra_peinfo.txt, dump\runtime_strings.txt, dump\runtime_inject_blob.txt
# provider ให้ REA ใช้ Ghidra (ตั้งแล้ว, ต้อง restart MCP ถึงจะเห็น):
[Environment]::GetEnvironmentVariable("GHIDRA_INSTALL_DIR","User")   # = C:\Tools\Ghidra\ghidra_12.2_PUBLIC
```

ตรวจว่า build ใหม่รอด (ทำบน throwaway account เท่านั้น):
1. เปิด Brave ด้วย `--remote-debugging-port=9222 --user-data-dir=<ใหม่>`.
2. รัน `shootingpoint_runtime.exe` (หรือ extension ที่ port แล้ว) ก่อน join match.
3. ในหน้าเกม เปิด console ดู `pb-guard`: `Object.keys(window)` ต้องไม่มี key ใหม่; ไม่มี canvas เพิ่ม; `console.table` ยัง native.
4. เล่น 1 match, ดูว่าไม่มี `unknown-global` / `extra-canvas` / `proto-tamper` / kick. ถ้า kick ให้ดู `kind` ที่ 9007 ส่ง (แต่ถ้าใช้ exe, self-report ไม่ถูกแตะและไม่ควรมี trigger).

---

## 7. ยังไม่ยืนยัน / ขอบเขต

- ไม่ได้ decompile ทีละฟังก์ชันของ exe — ยืนยันจาก PE header, imports, strings, และ JS ที่ฝังใน `.rdata` (ซึ่งพอระบุสถาปัตยกรรมได้ครบ). จำนวนฟังก์ชัน 1907 จาก Ghidra auto-analysis; ชื่อฟังก์ชันภายในไม่ถูกกู้ (ไม่มี PDB/symbol).
- hash ของ `bundle/main-*.js` ใน JS ที่ฝัง (`main-CkCrBIwz.js`) เป็นของบิลด์ตอน exe ถูกคอมไพล์ — บิลด์ปัจจุบันอาจต่าง; exe น่าจะ resolve ชื่อใหม่ตอนรัน (มี queryObjects fallback). ยืนยันชื่อจริงจาก `dump/site/` ก่อน hardcode.
- guard ฝั่ง server (digest ที่ server เก็บ, hit/damage validation, การ correlate guard-beat) ไม่เห็นจาก client — exe เลี่ยง client-side ได้ แต่ server-side ยังเป็นความเสี่ยงเดิม.
- `chrome.debugger` infobar และ remote-debugging port เป็น tell ระดับผู้ใช้/command-line ไม่ใช่ tell ที่ `pb-guard` วัดในบิลด์นี้; ถ้าเกมเพิ่มการ fingerprint debug port ในอนาคต ต้องรันใหม่.

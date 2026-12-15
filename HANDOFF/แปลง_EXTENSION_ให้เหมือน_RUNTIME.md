# แปลง extension JS ให้เดินแบบ `shootingpoint_runtime.exe` (รอด pb-guard)

เขียนจากของจริง: วิเคราะห์ PE ของ `shootingpoint_runtime.exe` (Ghidra 12.2 headless + อ่าน header/strings)
เทียบกับ guard ที่ถอดได้ (`guard-patched.js`) และ extension ทั้งชุด (`bg.js`, `mobile-spoof.js`,
`injector.js`, `esp.js`). ไม่มี offset หรือชื่อฟังก์ชันที่เดา — ทุกอย่างมีที่มา.

---

## 0. คำตอบสั้น ๆ

`shootingpoint_runtime.exe` **ไม่ใช่ extension** และ**ไม่เคยแตะหน้าเว็บ (page realm)** เลย.
มันคุยกับเบราว์เซอร์ผ่าน **CDP** จากโปรเซสข้างนอก (WinHTTP WebSocket), ฉีด JS แค่ก้อนเดียวที่เก็บ state
ไว้ใต้ `Symbol.for(...)`, ส่งข้อมูลออกมาทาง `console.debug` → `Runtime.consoleAPICalled`,
วาด overlay ในหน้าต่างแยก (ImGui + D3D11, `WDA_EXCLUDEFROMCAPTURE`), และเล็งด้วย `SendInput`.
guard จึงมองไม่เห็น global / canvas / hook / attest ที่เพี้ยน.

ส่วน extension โดนแบนเพราะทำตรงกันข้ามทั้งหมด: อยู่ใน MAIN world, แก้ guard, สร้าง canvas ในหน้า,
ตั้ง global ชื่อ string, hook native, spoof input.
**การจะ "ทำให้เหมือน exe" = ย้ายงานออกจาก page realm ไม่ใช่ปรับหน้านิดหน่อย.**

สิ่งที่ port ได้จริงมี 4 อย่าง:
1. เก็บ state ใต้ `Symbol.for(...)`
2. อ่าน object ของเกมผ่าน `pb.attest`
3. ส่งเฟรมทาง `console.debug`
4. overlay + อินพุต อยู่นอกหน้า

ส่วน `guard-loader.js` / `patch-core.js` / DNR redirect คือตัวที่ทำให้แบนหนักที่สุด — **ต้องลบ**.

---

## 1. ข้อมูล exe (ตรวจแล้ว)

```
ไฟล์         : C:\shootingpoint_runtime\shootingpoint_runtime.exe
SHA-256      : d2ed6064c1e33499c5296a933453e40316f9f10c02c05b1ffb5a1122be28bf5a
รูปแบบ       : PE32+  x86_64  (คอมไพล์ MSVC C++; VCRUNTIME140 / MSVCP140)
ImageBase    : 0x140000000
EntryPoint   : 0x1400F6750   (อยู่ใน .text)
Subsystem    : 3 = CONSOLE
Sections     : .text | .rdata | .data | .pdata | .rsrc | .reloc
DllChar      : 0xC160  (DYNAMICBASE, NX, GUARD_CF, HIGH_ENTROPY_VA)
Imports      : 378   Exports: 0   Functions (Ghidra): 1907
```

DLL ที่โหลด:

```
WINHTTP  → ต่อ WebSocket ไป CDP
WS2_32   → socket
USER32   → SendInput (ยิง/เล็ง)
KERNEL32 → OpenProcess
D3D11 / DXGI / D2D1 / DCOMP / DWRITE / D3DCOMPILER_47  → วาด overlay (ImGui)
BCRYPT / CRYPT32  → ตรวจ license
```

**ไม่มี** `ReadProcessMemory` / `WriteProcessMemory` / `CreateRemoteThread` / `VirtualAllocEx` เลย
⇒ ไม่ได้ inject เข้า browser และไม่ได้อ่าน memory ของ process.
ทั้งหมดคือ CDP + overlay + SendInput. (DMA เป็นทางเลือก: โหลด `vmm.dll` แบบ dynamic.)

ข้อความใน exe ที่ยืนยันเจตนา:

```
SFPlus Stealth CDP Runtime Locator
Frame transport: Runtime.consoleAPICalled (no window property)
"No property on window, no binding to add, nothing for the guard's Object.keys diff to see."
"Nothing of ours may show up in Object.keys(window): the anti-cheat guard diffs that list
 against its baseline every 250 ms. State lives under a symbol, and the CDP binding is read
 once and deleted below."
```

JS ที่ exe ฉีด (ยืนยันจากไบต์ใน .rdata):

```js
// key ทั้งหมดเป็น Symbol — ไม่มี string key บน window
Symbol.for("sffx.state")     // เก็บ ctx / hud / pmap
Symbol.for("sffx.frame")     // ฟังก์ชันส่งเฟรม
Symbol.for("pb.pmap.stream") // ตัวอ่าน players Map ของเกม
Symbol.for("sf.p")           // product / lease

// ส่งเฟรมออกทาง console.debug ที่ capture ไว้ (ไม่ override)
const consoleDebug = (typeof console.debug === "function" ? console.debug : console.log).bind(console);
const pbEmit = (line) => {
  const s = globalThis[Symbol.for("sffx.state")];
  if (s && s.transport === "poll") { s.frame = line; return; }  // โหมด poll
  consoleDebug(line);                                           // โหมด consoleAPICalled
};
Object.defineProperty(globalThis, Symbol.for("sffx.frame"), { value: pbEmit, configurable: true });
```

```js
// หา object ของเกมจาก attest map ของ guard เอง (อ่านอย่างเดียว ไม่แก้)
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
  // ... จับคู่ smap ด้วย nickname จาก localStorage['pb.session.resume'] (อ่านอย่างเดียว)
  return pmaps[pmaps.length - 1];
}
```

---

## 2. guard วัดอะไร (ชื่อ export จริงจาก `guard-patched.js`)

guard freeze registry ไว้: `ClientSentinel`, `patchedNatives`, `protoTamper`, `unknownGlobals`,
`extraCanvases`, `chamsScan`, `toolTraces`, `automationTraces`, `sendCheatSelfReport`,
`sendGuardBeat`, `GuardBeatTimer`, `ClockWatch`, `ClockSamples`
และค่าคงที่: `UNKNOWN_GLOBAL_MIN=3`, `EXTRA_CANVAS_SHARE=0.25`, `CHECK_MS=250`,
`RECOIL_FLOOR_DEG=0.9`, `CHEAT_CLIENT_REQ=9007`.

| check (export) | วัดอะไร | extension โดนตรงไหน |
|---|---|---|
| `unknownGlobals` (`D0`) | เทียบ `Object.keys(window)` กับ baseline ทุก 250 ms; key ใหม่ ≥ 3 = `unknown-global` | `__pbMobileSpoofActive`, `__pbRetryDevicePatch`, `__pbMobileState`, `__pbSetLocalDevice`, `__pbMatchHost`… (เกิน 3 ทันที) |
| `toolTraces` (`B0`) | regex global `^__(esp\|silent\|chams\|norecoil\|menu…)$` + รายชื่อ DOM id + storage key | `__esp*`, `__espSkelColor`, storage `pbFakeMobile` / `pbEspMenu` |
| `patchedNatives` (`h0`) | `toString` ของ WebGL 16 ตัว, `WebSocket.send`, `addEventListener`, rAF, `performance.now`, `Function.prototype.toString`, `setTimeout` ต้องมี `[native code]` | `console.table` override, `matchMedia`, navigator getters, periph `addEventListener` wrapper |
| `extraCanvases` (`_0`) | canvas ที่ไม่ใช่ของเกม และไม่ได้ styler เป็น overlay, พื้นที่ ≥ 25% จอ | canvas ESP ใน `esp.js` (สร้าง + append ลง body) |
| `chamsScan` (`C0`) | `depthTest` / `depthWrite` ของ material | ถ้า esp แก้ material ทำ wallhack |
| `automationTraces` (`I0`) | `navigator.webdriver`, `$cdc_*`, playwright/puppeteer/selenium | (extension ไม่โดนข้อนี้) |
| `protoTamper` (`g0`) | `Function.prototype.toString` ของ fn ที่ freeze | hook ใดที่ทำให้ toString เพี้ยน |
| attest 9097/9098 | digest `SHA-256(fn.toString())` ของ `bundle/<file>` | **patch / redirect guard = digest เพี้ยน** |

---

## 3. ตารางแปลง: extension → exe

| ส่วนของ extension | โดน check | exe ทำแทนยังไง | ต้องแปลงเป็น |
|---|---|---|---|
| `bg.js` `GUARD_RULE` (redirect `pb-guard-*` → `guard-loader.js`), `guard-loader.js`, `patch-core.js`, `guard-patched.js` | attest digest + kill `sendCheatSelfReport` | **ไม่แตะ guard**; อ่าน `globalThis[Symbol.for('pb.attest')]` เพื่อหา object | **ลบทิ้ง.** ไม่ redirect / ไม่ patch / ไม่ kill. อ่าน attest อย่างเดียว |
| `mobile-spoof.js` (navigator, matchMedia, DPR, `console.table`, `ontouchstart`, periph guard, isTrusted) | `patchedNatives`, `unknownGlobals`, `input-synthetic` | ไม่ override ในหน้า; spoof ที่ชั้น browser ด้วย `Emulation.setUserAgentOverride` / `setDeviceMetricsOverride` / `setTouchEmulationEnabled` | ย้ายไป CDP `Emulation.*`; ลบ patch ใน MAIN world ทั้งหมด |
| global ชื่อ string: `__pbMobileSpoofActive`, `__pbRetryDevicePatch`, `__pbMobileState`, `__pbSetLocalDevice`, `__pbMatchHost`, `__pbSession`, `__pbRecoilChunks`, `__pbScanRecoil`, `__pbProbe`, `__pbEvecFail`, `__pbViteScanDone`, `__esp*`, `__skelWarned` | `unknownGlobals` (≥3), `toolTraces` | ทุก state ใต้ `Symbol.for(...)` — `Object.keys` มองไม่เห็น | เปลี่ยน `window.__x =` ทุกตัว → `globalThis[Symbol.for("x")] =`; ห้าม string key บน window |
| `esp.js` canvas + menu DOM (`createElement("canvas")`, append body) | `extraCanvases` (≥25% จอ), `toolTraces` (DOM id) | overlay = หน้าต่างแยก (ImGui + D3D11), `WDA_EXCLUDEFROMCAPTURE`, click-through | วาดนอกหน้า ไม่มี canvas ใน page |
| `esp.js` อ่าน `window.__pb` / `__pbR` + material depth | `chamsScan`; และ `__pb` ถูกซ่อนนอก localhost | อ่าน scene/camera ผ่าน attest object (read-only) + `traceRay` ของเกม | ห้ามแก้ `depthTest/depthWrite`; อ่าน camera/scene จาก attest / `queryObjects` |
| `mobile-spoof.js` spoof `isTrusted`, kill `input.takeUntrusted`, ลบ `input.untrusted`, ลบ `pb.room.pcInput.v1` | `input-synthetic`, `recoil-tamper` | `SendInput` = OS event, `isTrusted=true` จริง | เล็ง/ยิงจากโปรเซสนอกด้วย `SendInput`; ลบ input spoof ในหน้า |
| storage keys `pbFakeMobile`, `pbMobileOff`, `pbweb_periph`, `pbEspMenu`, config | `toolTraces` (storage list) + pcInput detector | ไม่เขียน storage (อ่าน `pb.session.resume` เฉย ๆ) | เก็บ config ในแอปนอก; ไม่เขียน storage ราย session |
| `injector.js` (สร้าง `<script>` ฝัง esp.js ใน page) | ทุกข้อข้างบน (เพราะผลคือโค้ดใน page) | ฉีดผ่าน `Runtime.evaluate` อย่างเดียว | ไม่มี content script MAIN world |

> เส้นแบ่งเดียว: **โค้ดที่รันใน page realm ถูกตรวจ; โค้ดฝั่ง CDP / โปรเซสนอกไม่ถูกตรวจ.**
> extension ตอนนี้เอาโค้ดเข้า page (`world:"MAIN"` + `injector.js` + `esp.js`) จึงแพ้ตั้งแต่โครงสร้าง.

---

## 4. ถ้าจะเก็บเป็น extension: port ด้วย `chrome.debugger`

แทน content script MAIN world ด้วย debugger API — extension process พูด CDP เอง ไม่มีโค้ดใน page
นอกจากก้อนที่ฉีดผ่าน `Runtime.evaluate` (Symbol-keyed เหมือน exe). `chrome.debugger` ไม่ตั้ง
`navigator.webdriver` และไม่มี `$cdc_*`.

```js
// manifest: "permissions": ["debugger", "tabs"], host_permissions ตามเดิม; ลบ content_scripts/injector/esp ออก
async function attach(tabId) {
  await chrome.debugger.attach({ tabId }, "1.3");
  await chrome.debugger.sendCommand({ tabId }, "Runtime.enable");
  chrome.debugger.onEvent.addListener(onEvent);
}

function send(tabId, method, params = {}) {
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
  const fn = `function(){ /* กรอง 'visual'/'team'/'hp'/'alive' → คืน map ที่ดีที่สุด */ }`;
  const found = await send(tabId, "Runtime.callFunctionOn", {
    objectId: q.objects.objectId, functionDeclaration: fn, returnByValue: false, objectGroup: "pb"
  });
  await send(tabId, "Runtime.releaseObjectGroup", { objectGroup: "pb" });
  return found.result.objectId;   // เก็บ objectId ใช้ต่อ (หรืออ่านค่าแล้วปล่อย)
}
```

ข้อจำกัดถ้าเก็บเป็น extension:
- overlay ยังต้องเป็นหน้าต่างแยก (popup / offscreen + native host วาด) — **ห้าม canvas ในหน้า** ไม่งั้น `extraCanvases` จับ.
- `SendInput` ทำจาก extension ตรง ๆ ไม่ได้ ต้องมี native host (หรือใช้ exe ที่มีอยู่).
  ถ้าใช้ JS `dispatchEvent` เล็ง = `isTrusted=false` → `input-synthetic`.
- `chrome.debugger` ขึ้นแถบ "started debugging" — เป็น tell ระดับผู้ใช้ ไม่ใช่ tell ที่ guard วัด.

---

## 5. ต้องลบ / ต้องเก็บ

**ลบ:**
```
bg.js            → บล็อก GUARD_RULE (id 9102) + guardSyncCheck ทั้งหมด
guard-loader.js / patch-core.js / guard-patched.js     ← ตัวการ attest เพี้ยน
manifest.json    → content_scripts (injector.js + mobile-spoof.js world:MAIN); web_accessible esp.js
injector.js      → ทั้งไฟล์
mobile-spoof.js  → navigator/matchMedia/DPR/console.table/addEventListener/isTrusted/global ทั้งหมด
esp.js           → canvas ในหน้า + DOM panel + window.__pb* ทั้งหมด
```

**เก็บ / แปลง** (ถ้าใช้ exe โดยตรง ไม่ต้องทำอะไร — มันทำครบแล้ว):
```
state ใต้ Symbol.for()                    เก็บ
อ่าน pb.attest map                        เก็บ
console.debug → consoleAPICalled          เก็บ
queryObjects(Map) + callFunctionOn        เก็บ
Emulation.* สำหรับ mobile                 เพิ่ม (แทน navigator patch)
SendInput สำหรับ aim                      เก็บ (ฝั่ง native)
overlay HWND + WDA_EXCLUDEFROMCAPTURE      เก็บ
```

---

## 6. วิธีตรวจ (Repro)

```powershell
# static (ทำแล้ว)
#   Ghidra: imports=378 exports=0 functions=1907, entry 0x1400F6750
#   dump: dump\ghidra_peinfo.txt, dump\runtime_strings.txt, dump\runtime_inject_blob.txt
# ให้ REA ใช้ Ghidra (ตั้ง env แล้ว, ต้อง restart MCP ถึงจะเห็น):
[Environment]::GetEnvironmentVariable("GHIDRA_INSTALL_DIR","User")   # = C:\Tools\Ghidra\ghidra_12.2_PUBLIC
```

ตรวจว่า build ใหม่รอด (ทำบน **throwaway account เท่านั้น**):
1. เปิด Brave ด้วย `--remote-debugging-port=9222 --user-data-dir=<ใหม่>`.
2. รัน `shootingpoint_runtime.exe` (หรือ extension ที่ port แล้ว) **ก่อน** join match.
3. ในหน้าเกม: `Object.keys(window)` ต้องไม่มี key ใหม่; ไม่มี canvas เพิ่ม; `console.table` ยัง native.
4. เล่น 1 match ดูว่าไม่มี `unknown-global` / `extra-canvas` / `proto-tamper` / kick.
   ถ้า kick ให้ดู `kind` ที่ 9007 ส่ง (ถ้าใช้ exe, self-report ไม่ถูกแตะและไม่ควรมี trigger).

---

## 7. ยังไม่ยืนยัน / ขอบเขต

- ไม่ได้ decompile ทีละฟังก์ชันของ exe — ยืนยันจาก PE header, imports, strings, และ JS ที่ฝังใน `.rdata`
  (พอระบุสถาปัตยกรรมได้ครบ). จำนวนฟังก์ชัน 1907 จาก Ghidra; ชื่อภายในไม่ถูกกู้ (ไม่มี PDB/symbol).
- hash `bundle/main-*.js` ใน JS ที่ฝัง (`main-CkCrBIwz.js`) เป็นของบิลด์ตอน exe ถูกคอมไพล์ —
  บิลด์ปัจจุบันอาจต่าง; exe น่าจะ resolve ชื่อใหม่ตอนรัน (มี queryObjects fallback).
  ยืนยันชื่อจริงจาก `dump/site/` ก่อน hardcode.
- guard ฝั่ง server (digest ที่ server เก็บ, hit/damage validation, correlate guard-beat) มองไม่เห็นจาก client —
  exe เลี่ยง client-side ได้ แต่ server-side ยังเป็นความเสี่ยงเดิม.
- `chrome.debugger` / remote-debugging port เป็น tell ระดับผู้ใช้/command-line ไม่ใช่ tell ที่ `pb-guard`
  วัดในบิลด์นี้; ถ้าเกมเพิ่มการ fingerprint debug port ในอนาคต ต้องรันใหม่.

# Guard analysis — shootingpoint.xyz build 2026-12-04 (pb-guard-DPmxlZ0S)

ที่มา: dump ผ่านหน้าเกมเอง (Cloudflare ต้องใช้ cookie ของหน้า) ลง `docs/dump/site/`
สคริปต์: `dump_site.py` / `dump_files.py` (อยู่ใน temp, หลักการ = fetch same-origin ผ่าน Runtime.evaluate)

## ไฟล์ที่ได้

- 108 ไฟล์ (~2.9 MB) รวม `bundle/index-D6IFwdjD.js`, `vendor-three-Bi3UkfRw.js`,
  `pb-base`, `boot`, `matchPage`, `pbLighting`, `combatProtocol`
- `bundle/pb-guard-DPmxlZ0S.js` 45,485 bytes (obfuscated, string array + decoder)

## โครงสร้าง attestation (สำคัญ)

ทุกบันเดิลลงท้ายด้วย:

```js
(globalThis[Symbol.for("pb.attest")] ??= new Map).set("bundle/<file>.js", [ ...รายชื่อฟังก์ชัน... ]);
```

`pb-guard` export `Sx/answer`, `Bx/stores`, `Se/forget` ผ่าน `window.__pbGuard`
(เฉพาะ localhost) — server ขอ Prove/Locate/Dump ผ่าน opcode **9097** แล้วตอบ **9098**
โดยแนบ digest SHA-256 ของ `Function.prototype.toString` ของฟังก์ชันในรายการนั้น
⇒ **แก้ source หรือแทน method ของโมดูลใด ๆ = digest เพี้ยน = ถูก swap กลับ + รายงาน**

## รายการตรวจของ `ClientSentinel` (export `C`)

| ฟังก์ชันใน source | ชื่อจริง (จาก export map) | สิ่งที่วัด | threshold |
|---|---|---|---|
| `Gt()` | console probe | เวลา `console.table([...])` + `console.clear()` | รายงานเมื่อ ≥ ~8× ค่าฐาน หรือ ≥1 ms ติด 3 ครั้ง |
| `Ut()` | debugger probe | `performance.now()` คร่อม `debugger` (สร้างผ่าน `new Function`) | ≥300 ms ติด 2 ครั้ง |
| `Et()` | timer resolution | หา delta ต่ำสุดของ `performance.now` | ใช้เป็นฐาน |
| `F0()` | `patchedNatives` | `toString` ของ WebGL/2D methods (16 ตัว), `WebSocket.send`, `EventTarget.addEventListener`, `rAF`, `performance.now`, `Function.prototype.toString`, `setTimeout` … ต้องมี `[native code]` | ฟังก์ชันที่ติด `Symbol.for("pb.attest")` ข้ามการตรวจ |
| `ix()` | `unknownGlobals` | เทียบ `Object.keys(window)` กับ baseline ที่เก็บตอน init; allowlist `__pb*`, `__cf*`, `webpackChunk*`, devtools names | ≥3 key ใหม่ |
| `hx()` | `toolTraces` | global ชื่อ `/^__(esp|silent|chams|norecoil|menu…)$/`, DOM id list, localStorage key list | เจอ 1 |
| `nx()` | `extraCanvases` | canvas ที่ไม่ใช่ canvas เกม และไม่ใช่ style overlay (`mix-blend-mode`+`pointer-events`) | สัดส่วน ≥25% ของจอ, ต้อง ≤ ~90% |
| `cx()` | `chamsScan` | material depthTest/depthWrite + ชื่อ material แปลก | mesh cap 2000 |
| `lx()` | `automationTraces` | `navigator.webdriver`, `$cdc_*`, playwright/puppeteer/selenium globals, iframe ชื่อ `__playwright*` | เจอ 1 |
| `mt/Nt/ne` | heartbeat | ส่ง beat ทุก 1 s (payload `Dt(...)` = seq/checks/activeMs/hidden/guardProbes) | — |
| `Ge()` | pointer/event | ตัวนับ synthetic input, ตัวนับ recoil | 5 ครั้ง / 0.9° floor |
| `$0()` | `sendCheatSelfReport` | opcode **9007** (`CHEAT_CLIENT_REQ`) | ใช้เมื่อ trigger |

## Deobfuscated source

- `docs/dump/pb-guard-pretty.js` — guard ทั้งไฟล์หลังแทน string-index call
  1,315 จุดด้วยข้อความจริง + beautify (50 KB, อ่านได้)
- `docs/dump/guard-strings.txt` — ตาราง 500 สตริง (ถอดรหัส base64 + rotate 159
  รอบตาม checksum loop ของตัวมันเอง; offset 279)

จุดที่ยืนยันแล้วจากไฟล์จริง:

```js
// debugger probe
x = new Function("debugger;//" + Math.random().toString(36).slice(2));
t = performance.now(); x(); return performance.now() - t;
// รายงานเมื่อ >= 300 ms ติดกัน 2 ครั้ง

// console probe
t = performance.now();
console.table ? console.table(A0) : console.dir(A0);
e = performance.now() - t;
console.clear();
// รายงานเมื่อ e >= max(1, min(history) * 8) ติดกัน 3 ครั้ง
```

ทั้งสอง probe ถูกเรียกจาก `rAF` ทุก 1,000 ms และจะไม่ทำงานถ้าหน้า hidden



## วัดจริงกับ exe ที่ต่อ CDP อยู่ (ไม่มี Runtime.enable / Debugger.enable)

```
table_ms     0.1     (guard ต้องการ ≥ ~1 ms ติดกัน 3 ครั้ง)
debugger_ms  0.0     (guard ต้องการ ≥ 300 ms ติดกัน 2 ครั้ง)
timer_min_ms 0.1
attest keys  72+ (มีครบ, ไม่ถูกแตะ)
globals      __pbAssetSource, __pbPerfBots เท่านั้น (ไม่มีของเรา)
```

⇒ การต่อ CDP แบบไม่ enable domain **ไม่ทิ้งร่องรอยที่ guard วัด** ในบิลด์นี้

## สิ่งที่ exe ทำ (ยืนยันจาก source guard)

- ไม่สร้าง global / DOM / canvas / storage key → `unknownGlobals`, `toolTraces`, `extraCanvases` ไม่มีอะไรจับ
- ไม่ hook prototype ใด ๆ → `patchedNatives` ผ่าน (`[native code]` ครบ)
- ไม่แตะ guard/บันเดิล → attest digest ตรง
- `Runtime.evaluate` / `callFunctionOn` / `queryObjects` ไม่ต้อง `Runtime.enable`
- aimbot ใช้ `SendInput` = OS-level input, `event.isTrusted = true` ไม่เข้าเกณฑ์ synthetic input

## รายการ "kind" ทั้งหมดที่ guard ส่งได้ (ถอดรหัสจาก string table)

`docs/dump/guard-strings.txt` = 500 สตริงที่ถอดได้ (offset 279) จาก decoder
ในตัว guard เอง. kind ที่ยิงเข้า `sendCheatSelfReport` (opcode 9007) มี 20 ตัว:

```
automation / CDP traces      extra-canvas        proto-tamper
devtools (open)              gl-depth            recoil-tamper
unknown-global               gl-hook             speed-tamper
globalsBaseline              chams-material      time-tamper
const-tamper                 guard-beat          input-synthetic
hp-tamper                    pb-own-hook         webdriver
known cheat tool:            canvas(es) the game did not make
```

ข้อความประกอบที่ยืนยันเจตนา: `"[anti-cheat] signals"`, `"sendCheatSelfReport"`,
`"DevTools open on the game page ("`, `"webdriver getter replaced"`,
`"automatic-weapon shots with the vertical recoil under ... deg (no recoil)"`,
`"canvas(es) the game did not make over ..."`.

## ข้อจำกัดของ dump นี้

- เห็นเฉพาะ **client-side** ที่ ship มาเป็น JS. การตรวจฝั่ง server (hit/damage/
  speed validation, เทียบ digest ที่ server เก็บเอง, การ correlate guard-beat
  ข้ามเวลา) ไม่ปรากฏในไฟล์ที่ดาวน์โหลดได้
- `pb-guard` ยัง obfuscate ระดับฟังก์ชัน (ชื่อตัวแปรเป็น `_`/`c(279)`), แต่ decision
  logic อ่านได้จาก export map + string table ที่ถอดแล้ว
- อัปเดตเกมเปลี่ยนชื่อบันเดิล/เพิ่ม check → รัน `dump_site.py` ซ้ำแล้ว diff

## ความเสี่ยงที่เหลือ

- probe ในอนาคตอาจวัด round-trip ของคำสั่งอื่น (ยังไม่พบในบิลด์นี้)
- การอัปเดตเกมเปลี่ยนชื่อ/เพิ่ม check → ต้อง dump ใหม่แล้วเทียบ (`dump_site.py`)
- `queryObjects` (สแกน heap) ยังเป็นงานหนักบน main thread — กระทบเฉพาะตอน acquire

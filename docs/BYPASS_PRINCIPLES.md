# หลักการทำงานของ Mobile / Device Bypass (ใช้ซ้ำได้กับเกมอื่น)


> Current baseline (2026-12-25): **v0.8.49**, confirmed by the user in-game. See [v0.8.49 handoff](PBSTEALTH_0.8.49_HANDOFF.md). Mobile identity uses the game's `touch=0` desktop-control override; CDP touch emulation is disabled. Older descriptions of enabled touch emulation below are historical.

เอกสารนี้สรุปหลักการของ bypass ที่ใช้ใน `PBStealth` v0.8.5 และสกัดออกมาเป็น
แพตเทิร์นกลางสำหรับพอร์ตไปเกมเว็บ/Electron/WASM อื่น ๆ. รายละเอียดเฉพาะเกม PB ดูที่
`PBStealth/README.md`; รายการ deterrent/ข้อจำกัดฝั่ง server ดูที่
`PBStealth/REPORT.md` และ `HANDOFF/BAN_RISK.md`.

> เป้าหมายทั่วไป: ทำให้เกมเห็น/client-side detector เข้าใจว่าเครื่องเราเป็นอุปกรณ์
> ประเภทหนึ่ง (เช่น mobile/touch) ขณะที่ผู้ใช้ยังใช้ peripherals ตามจริง และ
> **ไม่แก้ไฟล์เกม**. Bypass เป็นเรื่องของความสอดคล้อง (coherence) ของ fingerprint,
> event semantics และ telemetry มากกว่าการซ่อนตัวในไฟล์เดียว.

---

## 1. แนวคิดหลัก 5 ข้อ

1. **Fingerprint coherence ก่อน** — ทุกค่าที่ detector อ่านต้องเล่าเรื่องเดียวกัน:
   UA, UA-CH (`userAgentData`), `platform`, `maxTouchPoints`, media queries
   (`pointer/any-pointer/hover`), `ontouchstart`, event `pointerType`, storage,
   telemetry device kind. Spoof แค่ UA อย่างเดียวจะขัดกับ GPU/media/event จนโดนจับ.
2. **Spoof ที่ชั้นที่ detector อ่านจริง** — อ่าน `navigator.userAgent` ก็ให้
   instance getter บน `navigator`; อ่าน `matchMedia` ก็ให้ wrapper บน `window`;
   อ่าน event property ก็ให้แก้ event instance; ไม่ไปยุ่ง
   `Navigator.prototype`/`Event.prototype`/native `[native code]` ถ้าเลี่ยงได้.
3. **Document-start timing** — โมดูลเกมมักตัดสิน device ตั้งแต่ import/초기화
   (`const isTouch = detect(navigator)`), เก็บผลไว้ใน module closure. ต้องฉีดสคริปต์
   ก่อน game module ตัวแรกทำงาน: CDP `Page.addScriptToEvaluateOnNewDocument`
   (หรือ extension `world:"MAIN"`, `run_at:"document_start"`).
4. **แยก "สิ่งที่เกมใช้เล่น" ออกจาก "สิ่งที่เกมใช้ตรวจจับ"** — อย่าทำให้ event/API
   ทั้งหมดเสียหาย. ตัวอย่าง PB: `keydown` ยังต้องมี `code`/`key` ครบเพื่อคุมเกม/
   แชท แต่ detector ดู `keyCode !== 229` เป็น IME composition จึงใส่ `keyCode=229`
   เฉพาะ event instance (trusted ยังเป็น true, gameplay ยังทำงาน).
5. **จำกัด detection surface ของตัวเราเอง** — ไม่เพิ่ม window global/String key,
   ไม่สร้าง DOM id, ไม่เขียน storage key ใหม่, ไม่ patch prototype/native,
   ไม่แก้ source ฟังก์ชันที่อยู่ใน attest manifest, ไม่เปิด CDP `Runtime.enable`/
   `Debugger.enable` ใน production. State ภายในเก็บใต้ non-enumerable
   property/Symbol บน object ที่เกมถืออยู่ หรือใน closure.

---

## 2. ชั้นข้อมูลที่ต้องสอดคล้องกัน (Coherence Map)

เวลาจะ "เป็น mobile" ให้ไล่ตรวจทุกช่อง:

| ช่อง | ตัวอย่างที่ detector อ่าน | วิธี spoof ที่ปลอดภัยกว่า | หมายเหตุ |
|---|---|---|---|
| UA / UA-CH | `navigator.userAgent`, `userAgentData.mobile/platform` | instance getter บน `navigator` + `userAgentData` | อย่าเปลี่ยน HTTP header/CDP UA override ถ้าเลี่ยงได้ — Cloudflare/anti-bot มักจับ UA desktop→mobile mismatch |
| Platform/touch | `navigator.platform`, `maxTouchPoints`, `ontouchstart in window` | instance getter + `Object.defineProperty(window,"ontouchstart",...)` (non-enum) | ค่าให้ตรงกับ UA (Android → `Linux armv8l`) |
| Media | `matchMedia("(pointer: coarse)")`, `(any-pointer: fine)`, `(any-hover: hover)`, `(hover: none)` | wrapper `window.matchMedia` ที่คืน MQL object ปลอมเฉพาะ query ที่ต้องคุม | query อื่น pass-through ไปตัวจริง |
| CSS-level touch | media query ที่ browser ใช้กับ CSS | CDP `Emulation.setTouchEmulationEnabled(maxTouchPoints=N)` | ไม่เปลี่ยน UA header; เสริมให้ CSS/native coherence |
| Pointer events | `event.pointerType`, `movementX/Y`, `isTrusted` | ปล่อย mouse เป็น mouse; ถ้าต้องซ่อนให้ neutralize detector ตามเงื่อนไข ไม่แก้ prototype | บางเกมใช้ `isTrusted=true` จริงจาก OS input |
| Keyboard | `event.code`, `key`, `keyCode`, `isComposing` | เก็บ `code`/`key` ให้ gameplay; ใช้ `keyCode=229` หรือค่าเฉพาะที่ detector มองข้าม | อย่าปิด `isTrusted` ทั้ง global ถ้าเกมนับ untrusted/anti-cheat probe |
| Storage/state | `sessionStorage` key เช่น `pb.room.pcInput.v2`, `localStorage` device seed | ลบ/อ่าน-clears key ของเกมตอน document-start | อย่าใช้ storage key ใหม่ของเราเอง |
| Server claim/lease | `lease.touch`, `lease.physical`, device kind | ต้องเข้าใจว่า server อาจส่งseed/lease มา override ฝั่ง client; ต้องทดสอบทั้ง flow | บางเกม server เก็บ device จาก telemetry รอบก่อน — ต้อง clean profile/account |
| Telemetry | perf/GPU/UA/device packets (`9003`, `9030`, `9096`) | หลีกเลี่ยงการไปแก้ packet; รับรู้ว่าเป็น residual risk | server เห็น desktop GPU + mobile UA = inconsistency |

---

## 3. ลำดับการทำงานที่แนะนำ (Runtime Flow)

```
Browser launch (แยก profile ชั่วคราว)
  └─ remote debugging port (หา free port: 9222 → 9223+ ถ้าชน)
CDP attach (about:blank)
  ├─ Page.enable
  ├─ Page.addScriptToEvaluateOnNewDocument( bypassScript )   ← document-start
  ├─ Emulation.setTouchEmulationEnabled(enabled, maxTouchPoints)  ← optional, ไม่แตะ UA header
  ├─ (ถ้ามี) guard/network interception ที่ต้องทำก่อน navigation
  └─ Page.navigate(gameUrl)
Bypass script (รันก่อน module เกม)
  ├─ ตรวจ URL ว่าไม่ใช่ challenge iframe (เช่น challenges.cloudflare.com) → return
  ├─ spoof navigator / userAgentData / matchMedia / ontouchstart
  ├─ clear stale device state keys ของเกม
  └─ เพิ่ม capture listener ที่ neutralize detector-specific conditions
Runtime host (C#/etc.)
  ├─ อ่าน state ผ่าน game API ที่มีอยู่ (ไม่แก้ไฟล์)
  └─ feature hooks ทำที่ instance object (non-enumerable state)
```

### 3.1 CDP/Extension script placement

- **CDP**: `Page.enable` → `Page.addScriptToEvaluateOnNewDocument({source})` →
  `Page.navigate`. สคริปต์จะรันทุก document/iframe ที่เกิดหลังคำสั่ง; ต้องมี
  filter สำหรับ challenge/third-party iframe.
- **Extension (ถ้าจะเลี่ยง debug port)**: MV3 content script `world:"MAIN"`,
  `run_at:"document_start"`; ส่งผลออกทาง `chrome.runtime.sendMessage` หรือ
  `window.postMessage` แบบ symbol key. ระวัง manifest globals/storage keys และ
  DOM element ที่ guard อาจนับเป็น tool trace.

### 3.2 หลีกเลี่ยง detection จากตัว bypass เอง

- Guard ที่ตรวจ `patchedNatives` จะ hash `Function.prototype.toString` ของ
  native สำคัญ (`addEventListener`, `WebSocket.send`, `performance.now`, rAF,
  WebGL, PointerEvent/MouseEvent ฯลฯ). อย่า replace property บน prototype ของ
  class เหล่านั้น. ถ้าจำเป็นให้ wrap บน **instance** ที่เราคุม (`navigator`,
  `window`, `document`, object ใน `pb`).
- Guard ที่ตรวจ `unknownGlobals` จะเทียบ `Object.keys(window)` กับ baseline.
  อย่าตั้ง `window.__myName = ...`. ถ้าจำเป็นต้องเก็บ state ใช้
  `globalThis[Symbol.for("unique.namespace")]`, non-enumerable property บน
  object ของเกม, หรือ closure.
- Guard ที่ตรวจ `toolTraces` มองชื่อ global/DOM id/storage key ที่รู้จัก.
  ใช้ชื่อสุ่ม/ไม่ผูกกับ cheat tool, อย่าสร้าง DOM node.
- Guard ที่ตรวจ attestation จะ hash source ของฟังก์ชันใน `Symbol.for("pb.attest")`
  — อย่าแก้ body ฟังก์ชันที่อยู่ใน manifest; patch ได้เฉพาะ edit ที่ digest-neutral
  (const/initializer/allowlist หรือ anchor อยู่นอกฟังก์ชันที่ระบุใน manifest เช่น
  debugger strip / ForeignWatch top-level call) และต้องรัน
  `scripts/check-patch-digest.mjs` ยืนยัน `inside attested fn: none` ทุกครั้งที่ guard เปลี่ยน

---

## 4. แพตเทิร์นโค้ดที่ใช้ซ้ำได้

### 4.1 Document-start spoof (instance-only)

```js
(() => {
  try {
    // 1) ข้าม challenge / third-party security frame
    if (/challenges\.cloudflare\.com|cdn-cgi\/challenge-platform/.test(String(location.href || ""))) return;

    // 2) navigator instance getters (ไม่แตะ prototype)
    const FAKE_UA = "Mozilla/5.0 (Linux; Android 14; SM-S918B) Android Chrome/124 Mobile Safari/537.36";
    const def = (o, p, get) => { try { Object.defineProperty(o, p, { configurable: true, enumerable: true, get }); } catch (e) {} };
    def(navigator, "userAgent", () => FAKE_UA);
    def(navigator, "appVersion", () => FAKE_UA.replace(/^Mozilla\//, ""));
    def(navigator, "platform", () => "Linux armv8l");
    def(navigator, "maxTouchPoints", () => 5);
    try { if (navigator.userAgentData) {
      def(navigator.userAgentData, "mobile", () => true);
      def(navigator.userAgentData, "platform", () => "Android");
    } } catch (e) {}

    // 3) matchMedia instance wrapper — ควบคุมเฉพาะ query ที่เกี่ยวกับ device
    const origMM = window.matchMedia?.bind(window);
    const fakeMQL = (media, matches) => ({
      media, matches, onchange: null,
      addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
      dispatchEvent() { return false; }
    });
    if (origMM) {
      window.matchMedia = function (query) {
        const ql = String(query || "").toLowerCase();
        let m = null;
        if (/any-pointer\s*:\s*fine|pointer\s*:\s*fine/.test(ql)) m = false;
        else if (/any-pointer\s*:\s*coarse|pointer\s*:\s*coarse/.test(ql)) m = true;
        else if (/any-hover\s*:\s*hover|hover\s*:\s*hover/.test(ql)) m = false;
        else if (/any-hover\s*:\s*none|hover\s*:\s*none/.test(ql)) m = true;
        return m === null ? origMM(query) : fakeMQL(query, m);
      };
    }

    // 4) ontouchstart + ล้าง state เกมที่ค้างจาก session ก่อน
    if (!("ontouchstart" in window))
      Object.defineProperty(window, "ontouchstart", { value: null, configurable: true, enumerable: false });
    try { sessionStorage.removeItem("game.device.pcInput"); } catch (e) {}
  } catch (e) {}
})();
```

### 4.2 Neutralize physical-input detector โดยไม่พัง gameplay

```js
// ต้องลงทะเบียนก่อน module เกม (document-start)
// detector ใช้ keyCode !== 229 ตรวจ "IME composing" → เราตั้ง keyCode=229
// ส่วน gameplay ใช้ event.code / event.key ยังทำงานปกติ
window.addEventListener("keydown", function (e) {
  try { Object.defineProperty(e, "keyCode", { configurable: true, get: () => 229 }); } catch (_) {}
}, true);
```

หลักการเลือก field:
- หา field ที่ **detector ใช้ตัดสิน** แต่ **gameplay ไม่ใช้** (เช่น `keyCode`,
  `isComposing` ใช้กับ detector บางตัวแต่ gameplay อาจใช้; `code`/`key` ต้องเก็บ).
- หลีกเลี่ยงการเปลี่ยน `isTrusted` ทั้ง global; ถ้าจำเป็นให้ neutralize เฉพาะ
  detector path (เช่น detector ใช้ `isTrusted && pointerType==="mouse"` และ
  `matchMedia("(any-pointer: fine)")` → ทำให้ query นั้น false + key detector
  เงียบ) และทดสอบว่า gameplay/chat/pointer-lock ยังทำงาน.

### 4.3 Runtime device override (instance-level)

ถ้าเกมมี state object เช่น `testBots.setLocalDevice(2)` / `seeds.localDevice`
แต่ไม่ได้ expose global:
- หา object เป้าหมายจาก API ที่เกม expose อยู่แล้ว (`pb.pbWeapons()`,
  `pb.player`, `room.devices`, `localStorage`/`sessionStorage` key)
- เขียนเฉพาะ instance/enumerated state ที่เกมใช้จริง; เก็บ wrapper/state เดิมใน
  non-enumerable property (`Object.defineProperty(o, "__x", { value: state,
  enumerable: false })`) หรือ WeakMap ในสคริปต์ที่ค้างอยู่
- re-apply ตามรอบ (เช่น 400–500 ms) เพราะ object อาจถูกสร้างใหม่ตอน respawn/
  match change — อย่า install wrapper ซ้อนหลายชั้นโดยไม่เช็ค flag เดิม.

### 4.4 Guard/attestation compatibility

- ก่อนแก้ guard: hash bundle และ pin ไว้ (`GuardGate.ExpectedFile`/`ExpectedSha256`)
  เพื่อให้ผู้ใช้หยุดเล่นเมื่อ guard เปลี่ยนและยังไม่ audit.
- แก้เฉพาะ source edit ที่ digest-neutral (const initializer/allowlist regex)
  และหลีกเลี่ยงการแก้ function body ที่อยู่ใน manifest ที่ guard attest
  (`Symbol.for("pb.attest")`).
- ถ้าจำเป็นต้อง patch response: จำกัดเฉพาะ `resourceType=="Script"` และ URL
  ของ bundle นั้น; request อื่น (`fetch()` integrity check, XHR) ต้องไม่ถูกแตะ.
  Android WebView ไม่มี `resourceType`: กรองด้วย `Sec-Fetch-Dest: script` ก่อน patch
  (v4.7.4+); request อื่นได้ verified original bytes. Guard live `Sn`/`ln` hash
  `bundle/*.js` รวม guard เองผ่าน original fetch (opcodes 9094/9095).
- ตรวจ결과ด้วย live probe (`navigator.webdriver`, `Object.keys(window)`,
  storage keys, native `[native code]`, attest store count) ก่อนถือว่า безопасно.
- หลีกเลี่ยงการเปิด CDP `Runtime.enable`, `Debugger.enable`, `Target.*` ใน
  production path; `Runtime.evaluate` แบบไม่ enable domain ยังเห็นได้น้อยกว่า.
- จำกัด `Runtime.evaluate` frequency — guard อาจนับเวลา/time drift หรือจำนวน
  attach等重要; ใช้ interval ที่จำเป็น (16 ms loop เฉพาะตอนเกม live).

---

## 5. ขั้นตอน port ไปเกม جدید (Checklist)

1. **เก็บ baseline**: เปิดเกมด้วย browser profile ว่าง, attach CDP (read-only),
   บันทึก bundles/ชื่อ chunk/hash, `navigator`/media/storage/event/telemetry.
2. **หา device decision point**: ค้น bundle ด้วยคำหลัก `touch`, `mobile`,
   `pointer: coarse`, `maxTouchPoints`, `userAgentData`, `ontouchstart`,
   `device`, `isTouch`, `physical`, `keyboard`, `mouse`, `input`, `reportDevice`,
   `9030` / packet opcodes; ระบุว่าตัดสินครั้งเดียวตอนโหลด (constant) หรือทุก event.
3. **หา telemetry path**: WebSocket packet/HTTP endpoint ที่รายงาน device kind,
   input-synthetic, fingerprint; เข้าใจว่า server เก็บ state ข้าม session ไหม.
4. **ออกแบบ coherence map** (ตาราง §2): ค่าที่ต้อง spoof และค่าที่ปล่อยจริง.
5. **ทำ document-start script**: navigator + matchMedia + ontouchstart +
   storage clear + detector-specific event neutralization; filter challenge frames.
6. **ทำ host layer**: CDP `Page.addScriptToEvaluateOnNewDocument`,
   `Emulation.setTouchEmulationEnabled`, free port, temp profile, guard pin,
   guard patch เฉพาะ digest-neutral; หลีกเลี่ยง UA header override.
7. **ทดสอบเป็นขั้นตอน**:
   - headless/blank page: ตรวจ spoof env + trusted keydown/pointer.
   - live lobby: ตรวจ device state/telemetry ไม่เป็น pc โดยที่ gameplay ยังคุมได้.
   - match จริง: ทดสอบ mouse look/fire/aim/chat/pointer lock; ตรวจว่าไม่มี
     `.pb-touch-physical` flip, ไม่มี 9030 reason key/mouse, ไม่มี reload
     configuration ที่ไม่ตั้งใจ.
   - re-test after respawn/weapon swap/room change (object recreation).
8. **เก็บ log/rollback**: feature toggle + CLI override + config; ถ้า guard
   เปลี่ยนให้ guard gate block; ถ้า script error ให้ fail closed เฉพาะ spoof
   (ไม่ทำให้เกมพัง).
9. **จัดทำเอกสาร & review**: อัปเดต README/REPORT + mapping ของ field/ฟังก์ชันที่
   ผูกกับ build ปัจจุบัน; ระบุ residual risks.

---

## 6. กับดักที่เจอบ่อย

- **Spoof UA แต่ `matchMedia("(pointer: fine)")` ยัง true** → detector ยังถือ
  desktop; ต้องคุมทุก media query ที่ detector อ่าน.
- **Keyboard detector ไม่มี touch-only exemption** — mouse move อาจถูกข้ามบน
  touch-only แต่ `keydown` มักไม่ถูกข้าม; ต้อง neutralize keydown โดยตรง.
- **`lease` / server claim override** — ถึง client spoof ผ่าน แต่ server ส่ง
  `lease.physical=true` หรือ device เดิมจาก session ก่อน ก็ forcing กลับได้; ต้อง
  ทดสอบทั้ง flow และอาจต้อง clean profile/hwid/device state ตาม game.
- **แก้ event property ผิด** — ตั้ง `isTrusted=false` ทั้ง global ทำให้เกมนับ
  synthetic/untrusted หรือพัง pointer-lock/click; เลือก field ที่ detector ใช้
  แต่ gameplay ไม่ใช้.
- **Patch prototype/native** — guard `patchedNatives` มอง `toString` ของ
  `EventTarget.prototype.addEventListener`, `WebSocket.send`, `performance.now`,
  WebGL, `PointerEvent` ฯลฯ; ใช้ instance wrapper เท่านั้น.
- **เพิ่ม global/storage/DOM** — guard `unknownGlobals`/`toolTraces` จับง่าย;
  ใช้ symbol/non-enumerable/instance state.
- **CF header/UA mismatch** — overriding HTTP UA header หรือ CDP
  `Emulation.setUserAgentOverride` บน desktop GPU/TLS/Fingerprint ทำให้ CF
  challenge loop; ใช้ JS spoof + ปล่อย header desktop หรือถ้าจำเป็นให้ทำ
  browser-level coherent profile ทั้งชุด (UA+client hints+platform+screen).
- **Wrapper ซ้อน / respawn** — re-apply โดยเช็ค flag `hooked`; ถ้า object ใหม่
  ให้ติดตั้งใหม่ แต่ถ้า object เดิมห้าม wrap ซ้ำ.
- **Test ขาด**: ต้อง test trusted event จริง (CDP `Input.dispatchKeyEvent`,
  mouse/real OS) ไม่ใช่แค่ synthetic DOM event เพราะ detector ใช้ `isTrusted`.

---

## 7. Case study ย่อ: PBStealth v0.8.5

- ไฟล์: `PBStealth/Probe.cs` → `MobileSpoofJs` (document-start),
  `Program.cs` (`Page.enable`/`addScriptToEvaluateOnNewDocument`/
  `Emulation.setTouchEmulationEnabled`, `--mobile`/config `mobileBypass`,
  clear port fallback), `SettingsForm.cs` (toggle), `GuardGate.cs`/`GuardPatcher.cs`.
- เกม PB ตัดสิน device จาก `touchDevice` (UA/maxTouch/coarse), `qualityTier`
  (UA/UA-CH/maxTouch/GPU/coarse), `roomInputDevice` (9030 report reason
  frame/remembered/key/mouse), `physicalInput` (trusted key/mouse),
  `testBots.DEVICE={unknown,pc,mobile}`; server ส่ง `lease.touch`/
  `lease.physical` มา seed.
- Bypass ของ PB: spoof navigator/matchMedia/ontouchstart, clear
  `pb.room.pcInput.v2/v1`, keydown `keyCode=229`, touch emulation 5 points,
  ไม่แตะไฟล์เกม/HTTP UA header/prototype/native/window globals.
- เกม PB ยังใช้ `event.code`/`key` ทำงานปกติเพราะเราแก้แค่ `keyCode` ของ event
  instance; `keydown` capture listener ต้องลงก่อน game module.

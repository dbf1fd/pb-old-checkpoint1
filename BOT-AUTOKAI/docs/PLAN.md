# BOT-AUTOKAI — แผนออกแบบระบบปล่อยบอท ("ปั้มไก่") สำหรับ shootingpoint.xyz

> วันที่: 2026-12-24
> Target: Point Blank — Web (`https://shootingpoint.xyz/`)
> สถานะ: แผน (ยังไม่เริ่มโค้ด)
> อ้างอิงจาก: `pbrecon/`, `sorcegame/`, `HANDOFF/`, `docs/GM_PANEL_RECON.md`, `docs/ANTIBAN.md`, `scripts/pb/`

---

## 1. ภาพรวม — "ปั้มไก่" ทำงานยังไง

"ไก่" = ตัวละครบอทที่ยืนอยู่ในห้อง. คนจริงเข้าไปยิงไก่เก็บ EXP/ยศ. บอทถูกสั่งผ่านแชทในเกม:

| คำสั่ง | ทำงาน |
|---|---|
| กระซิบ `#W` หาหัวห้อง | ขอให้ไก่ย้ายหัวห้อง/ให้ยิง (อยู่ทีมแดง) |
| `#E` | สั่งไก่ออกจากห้อง |
| `#FR` | สั่งให้ไก่ยิงปืน |
| `#R` / `#S` / `#Y` | กดพร้อมแบบสุ่ม / ตลอด / ไม่กด |
| `#D` / `#A` / `#M` / `#BM` | ชิดขวา / ชิดซ้าย / อยู่เฉย / ปาระเบิด |

โมเดลบริการ (ยุคเก่า): เปิดห้องไก่ 3 หรือ 8 ตัว, หัวห้องเป็นบอท, ให้เช่าตามชั่วโมง 50–150 บาท/ชม.
อ้างอิง: [ไก่เรนโบว์ rental](http://www.kairainbow.shop/rental.html), [worm-xpro ปั้มไก่](http://worm-xpro.ueuo.com/Pum.html), [ไก่ฟรุตโตะ](http://fruitthat.blogspot.com/), [Overclockzone 2010](https://forum.overclockzone.com/forums/forum/game-forums/online-games/354422) ฯลฯ

เว็บเกมเป้าหมาย (`shootingpoint.xyz`):
- client เป็นเว็บ three.js + Vite bundle; login ผ่าน Discord OAuth
- data plane: WebSocket `/tcp?target=auth` (auth) และ `/tcp?target=game1` (game) — binary framing (ดู `HANDOFF/dump/WS-FRAMING.md`)
- anti-cheat `pb-guard` รันใน page: report 9007 (HMAC), attest 9097/9098, guard-beat
- GM Panel (`pbrecon/gmpanel/`) มี detection list ฝั่ง server + client และ auto-ban

---

## 2. ข้อกำหนดจาก anti-cheat ที่ดีไซน์ต้องเคารพ

ที่มาของข้อมูล: `docs/GM_PANEL_RECON.md`, `HANDOFF/BAN_RISK.md`, `docs/ANTIBAN.md`

| Detection | ผลต่อดีไซน์ |
|---|---|
| `automation` (CDP / Puppeteer / Playwright / chromedriver) | บอทที่ login จริง **ห้าม**ใช้ Puppeteer/Playwright/webdriver flag; อย่าเปิด `--remote-debugging-port` ค้างไว้ |
| `input-synthetic` (`isTrusted=false`) | ห้าม `dispatchEvent`/JS synthetic click — เรียกฟังก์ชันเกมตรงๆ หรือ OS-level input (`SendInput`) |
| `unknown-global`, `proto-tamper`, `extra-canvas`, `toolTraces` | state ใต้ `Symbol.for()`, ไม่มี key บน `window`, ไม่มี overlay DOM/canvas ในหน้า |
| `browser-evade` (same browser as banned account → auto ban) | **1 บอท = 1 profile** — ห้าม reuse profile, แบนแล้วทิ้ง profile นั้น |
| `ban-evade` (IP เดียวกับบัญชีที่แบน + สัญญาณ cheat) | แยก IP ต่อบอท (residential proxy / ต่างเครื่อง) |
| `ai-kill-rate`, `ai-score`, `ai-result` | server ตรวจห้องบอท/behavior — สุ่มจังหวะ/ตำแหน่ง, ไม่เป็น pattern ตายตัว |
| `aim-gate`, `aim-snap`, `speed`, `teleport`, `hp-over`, `damage`, `rate`, ... | server-side validation ระหว่างแมตช์ — บอทต้องไม่แก้ค่าใดๆ ฝั่ง client |
| `guard-silent`, `guard-stalled` | ห้าม patch/block guard; guard ต้องทำงานปกติทุกตัว |

หลักการ: **อยู่นอก page + อ่านอย่างเดียว + ไม่แก้ค่า server** = เสี่ยงต่ำสุด.
Guard digest 9097/9098 ผูกกับ `fn.toString()` ของ bundle — ห้ามแก้ shipped bundle ใน runtime.
(`attest` → `globalThis[Symbol.for("pb.attest")]`)

---

## 3. ของเดิมในโปรเจกต์ที่ reuse ได้

| ของเดิม | ใช้ทำอะไร |
|---|---|
| `pbrecon/live/` (`roomClient-Du4v11pK.js`, `main-BetRq_ws.js`, `boot-*`, `app-*`, `pb-base-*`) | bundle สดของเว็บเกม — แหล่งข้อมูล room/lobby/chat/ready/opcode |
| `pbrecon/gmpanel/` + `docs/GM_PANEL_RECON.md` | รายการ detection และ auto-ban (ใช้กำหนดข้อห้ามดีไซน์) |
| `HANDOFF/` + `dump/` | guard protocol 9007/9097/9098, WS framing, 17 bones, `ARCHITECTURE_shootingpoint_runtime.md` (CDP reader/overlay), `BAN_RISK.md` |
| `scripts/pb/cdp.mjs` | CDP helper (listPages, connect, evaluate, addScriptToEvaluateOnNewDocument) |
| `PBStealth/` (C#) | runtime PC: CDP + overlay + SendInput |
| `PBStealthGecko-marcro/`, `PBStealthGecko-marcroIOS/` | แอป WebView จริง + assist/macro + guard patch/payload — สายที่รันบนมือถือได้ |
| zero-payload worker (Cloudflare KV/D1) | license/payload delivery — reuse เป็น backend orchestrator ได้ |
| `sorcegame/` | PB mobile APK + Point-Blank-Portable (server local เก่า) — ใช้ดู logic ห้อง/แชทเท่านั้น ไม่ใช่ client เว็บ |

---

## 4. สถาปัตยกรรมที่เสนอ — 3 ชั้น

```
┌─ Orchestrator (control plane) ─────────────────────────────┐
│  Node + WS (reuse Cloudflare Worker/KV/D1 ที่มี)            │
│  account pool · bot registry · room rental timer            │
│  command queue · watchdog · operator dashboard             │
└───────────────▲──────────────────────────────▲──────────────┘
                │ WS outbound (bot → server)   │ WS (operator UI)
┌───────────────┴─────────────┐   ┌────────────┴───────────┐
│  Bot Agent (ต่อ 1 บอท)       │   │  Operator Dashboard   │
│  WebView2/CEF host          │   │  ดูสถานะ, เริ่ม/หยุด,   │
│  + profile แยก (user-data)   │   │  สั่ง #E/#FR, ปล่อยห้อง  │
└───────────────┬─────────────┘   └───────────────────────┘
                │ in-page (Symbol state, ไม่มี global)
┌───────────────┴─────────────┐
│  Bot Brain (JS ในหน้าเกม)    │
│  state machine:             │
│  lobby → join/create room   │
│  → ready → in-match (ยืนไก่) │
│  → result → auto rejoin     │
│  chat parser: #W #E #FR #R  │
│  #S #Y #D #A #M #BM         │
└─────────────────────────────┘
```

### 4.1 Bot Brain (JS ในหน้าเกม)
- "เรียกฟังก์ชันเกมเอง ไม่สร้าง DOM event": locate `roomClient`/game functions (queryObjects แบบ runtime เดิม หรืออ่าน module ที่เกมเก็บไว้) → เรียก `ready`/`joinRoom`/`sendChat` โดยตรง → WS packet ออกทาง socket ของเกมเอง server เห็นเป็น traffic ปกติ, ไม่มี `isTrusted=false`
- แชท: อ่านจาก object ของเกม (มี `chatOpen`, `chatUi`, `whisper` ใน main bundle)
- state เก็บใต้ `Symbol.for("bak.state")`; ส่งเฟรมออกทาง `console.debug` ที่ capture ไว้ (แบบเดียวกับ `sffx` ใน runtime เดิม); poll fallback
- ห้าม global ชื่อ string, ห้าม prototype hook, ห้าม DOM overlay
- lease/generation: เมื่อ execution context เปลี่ยน (SPA reload/route) producer ต้องถูกต่ออายุหรือแทนที่

### 4.2 Bot Agent (host ต่อ 1 บอท)
- WebView2/CEF ต่อ instance มี `--user-data-dir` แยก, fingerprint/device id แยก
- ทางเลือก scale: WebView2 หลาย instance บน session เดียว vs VM ต่อบอท (แบบปั้มไก่ยุคเก่า)
  - WebView2: เบา, ใช้ได้ถ้าบอทไม่ต้อง SendInput (ยืนไก่/กด Ready ผ่านฟังก์ชันเกมตรงๆ)
  - VM ต่อบอท: หนัก แต่ชัวร์เรื่อง fingerprint/focus/input
- heartbeat → orchestrator, รับ command (start/stop/#cmd), auto-relogin

### 4.3 Head bot
- ตัวเดียวสร้างห้อง (Kill Bots / mode ที่เปิด), ตั้งรหัส, กด Start
- ไก่ตัวอื่น join + ready ตามคำสั่ง orchestrator
- เผย room id/password ให้คนเช่า (dashboard/Facebook แชท)

### 4.4 Orchestrator + Dashboard
- account pool: Discord OAuth ต่อบัญชี (ผ่าน flow เดิมที่มีใน PBStealth/Gecko), ทำครั้งเดียวต่อบัญชี, เก็บ session/production cookie + device id (เข้ารหัส)
- bot registry: bot ↔ account ↔ machine ↔ room
- rental timer: เริ่ม/หมดเวลา → สั่ง `#E` อัตโนมัติ
- command queue: ส่งคำสั่งรายตัว/ทั้งห้อง
- watchdog: heartbeat ขาด → restart/rejoin

---

## 5. โครงสร้างโฟลเดอร์ `BOT-AUTOKAI/`

```
BOT-AUTOKAI/
  docs/           # แผน, recon notes, protocol map, ban-risk
  agent/          # WebView2/CEF host (C# หรือ Electron) + profile manager
  bot/            # in-page JS: state machine, chat parser, stealth helpers
  orchestrator/   # Node server + WS + SQLite/KV + REST
  dashboard/      # operator UI
  accounts/       # pool store (gitignored, เข้ารหัส)
```

---

## 6. แผนทำ 5 เฟส

| เฟส | งาน | ผ่านเมื่อ |
|---|---|---|
| 0 — Recon | แกะ `roomClient`/`main` จาก `pbrecon/live/`: หา op/ฟังก์ชัน create room, join, ready, chat, leave, mode "Kill Bots"; live capture ด้วย throwaway account | ได้ protocol map ห้อง+แชท (`docs/room-protocol.md`) |
| 1 — บอทเดี่ยว | 1 WebView + bot brain: login → lobby → join/create room → ready → start → ยืนเฉย → จบ → rejoin | รันต่อเนื่อง 30 นาทีด้วย throwaway, guard ไม่ report |
| 2 — 8 ไก่/เครื่อง | head bot + 7 ไก่, orchestrator จ่าย room id, ready พร้อมกัน | ห้องเต็ม 8 ตัว, เกมเริ่ม/จบ/rejoin อัตโนมัติ |
| 3 — คำสั่ง + เช่า | chat parser ครบ `#W #E #FR #R #S #Y #D #A #M #BM`, rental timer, dashboard | พิมพ์คำสั่งในเกมแล้วไก่ทำตาม + หมดเวลาเตะออก |
| 4 — Scale | account pool, แยก profile/IP, watchdog auto-relogin, multi-machine | 2 เครื่องขึ้นไป, crash แล้วกลับมาเองใน < 1 นาที |

### รายละเอียดเฟส 0 (recon) — จุดเริ่ม
- ไฟล์: `pbrecon/live/roomClient-Du4v11pK.js`, `pbrecon/live/main-BetRq_ws.js`, `pbrecon/live/app-C3Esp6NO.js`, `pbrecon/live/boot-DDqtIdtB.js`
- grep เจอแล้ว: `readyIntentPending` (5), `chat`, `chatOpen`, `chatUi`, `whisper`, `"enter"`, `"kick"`
- opcode ที่เห็นใน roomClient: 3611, 3612, 3615, 3616, 3619, 3622, 3629, 3637, 3639, 3640, 3657, 3659, 3666, 3667, 3671, 9005, 9040, 9072, 9073, 9090, 9091
- ต้องยืนยัน: mode ที่เปิดห้องบอทในเวอร์ชันเว็บ, payload ของ packet create/join/ready/chat, วิธีอ่านข้อความแชท (DOM vs object)
- เครื่องมือ: `scripts/pb/cdp.mjs` + throwaway account + capture แบบ passive (Network only, ไม่ evaluate) ตามแบบ `HANDOFF/dump/WS-FRAMING.md` §6

---

## 7. ข้อที่ต้องตัดสินใจก่อนเขียนโค้ด

1. Host บน PC: **WebView2/CEF หลาย instance** (เบา, ต้องพิสูจน์ว่าไม่ทริก `automation`) หรือ **VM ต่อบอท** (หนัก, ชัวร์เรื่อง fingerprint/focus) — แนะนำเริ่ม WebView2 เพราะ reuse guard-patch/assist จาก `PBStealthGecko` ได้ทันที
2. ไก่ต้อง**ยิง/ขยับได้** (`#FR`, `#D`, `#A`, `#BM`) หรือยืนเฉยอย่างเดียว — ถ้าต้องขยับต้องแก้ input layer (OS-level input)
3. จำนวนบอทเป้าหมายต่อ 1 เครื่อง (8?) และจะเปิดให้คนนอกเช่าหรือใช้เอง

---

## 8. ยังไม่ยืนยัน / ความเสี่ยงที่เปิดอยู่

- ยังไม่ได้แกะ op/ฟังก์ชันห้องจาก `roomClient-Du4v11pK.js` — เฟส 0 คือการทำส่วนนี้
- ระบบ OAuth ผ่าน Discord: ยังไม่ยืนยันว่ามี rate limit/แบนบัญชีเมื่อบอทหลายตัว login จาก IP เดียว
- WebView2 (Chromium embedded) มี `navigator.webdriver=false` ปกติ แต่ยังไม่ทดสอบกับ guard จริง
- `ai-result` / `ai-score`: server อาจ flag ห้องที่บอทตายซ้ำ pattern เดิม
- WebView2 หลาย instance บน Windows session เดียว: ต้องทดสอบ memory/CPU ต่อ 8 ตัว
- `sorcegame/Point-Blank-Portable-V1.1` เป็นเกม PC server local คนละโปรโตคอลกับเว็บ — ใช้ดู logic/intent เท่านั้น

---

## 9. บัญชีลูกค้า (ฝากปั้ม/ยิงให้) — แยก "pointer" ตัวตนของบราวเซอร์

### ตัว pointer คืออะไร (จาก bundle)
`HANDOFF/dump/site/bundle/browserId-Caoh3xU0.js`:
- สร้าง 6 random bytes → hex 12 ตัว (`^[0-9a-f]{12}$`, byte แรก `& 0xFE | 0x02`)
- เก็บ 2 ที่: `localStorage["pbweb.mac"]` และ cookie `pbweb_bid` (`Max-Age=315360000` = 10 ปี, `Path=/`, `SameSite=Lax`, `Secure` บน https)
- ตอนโหลด: อ่าน `pbweb.mac` ก่อน ถ้าไม่ valid ใช้ cookie; ถ้า valid sync กลับทั้งสองที่
- ส่งไปกับ server ตอน login/เกม; GM panel มี `/api/players/:id/browser-bans`, `/browser-ban`, `/browser-unban` และ field `data.current` = browserId ปัจจุบันของบัญชี
- auto-ban จาก `docs/GM_PANEL_RECON.md`:
  - `browser-evade`: บราวเซอร์เดียวกับบัญชีที่ถูกแบน → แบนอัตโนมัติ
  - `ban-evade`: บัญชีใหม่ IP เดียวกับบัญชีที่แบน + มีสัญญาณ cheat ระดับกลางอย่างน้อย 1 ครั้ง → แบนอัตโนมัติ
- `docs/ANTIBAN.md` §3.3: reset device id ทุกครั้ง (device churn) เป็นสาเหตุที่สงสัยว่าโดนแบน

### ปัญหาเมื่อรับลูกค้าหลายคน
ถ้าบัญชีลูกค้าหลายคน login ผ่าน profile/เครื่องเดียวของเรา → ทุกบัญชีถูก server เห็นว่าผูก browserId เดียวกัน → แบนตัวเดียวลามทั้งลิสต์ และ GM เห็นว่าเป็นเครือข่ายเดียว

### กติกาการออกแบบ
1. **1 บัญชีลูกค้า = 1 profile + 1 browserId คงที่** — `user-data-dir` แยกต่อบัญชี, เก็บ browserId ใน account pool; ห้าม reuse profile ข้ามบัญชี; ห้าม regenerate ต่อ session (churn)
2. **กำหนด browserId ได้** — เขียน `pbweb.mac` + cookie `pbweb_bid` ก่อนหน้าเกมโหลด; สร้าง deterministic จาก `HMAC(secret, accountId)` → 12 hex (byte แรก `& 0xFE | 0x02`) เก็บ mapping account↔bid
3. **แยก IP ต่อบัญชี** — sticky residential proxy ต่อ account; หลีกเลี่ยง datacenter ASN (blacklist per `BAN_RISK.md`); อย่าให้บัญชีใหม่ใช้ IP เดียวกับบัญชีที่ถูกแบน
4. **ตัวเลือก clone pointer ลูกค้า** — ให้ลูกค้ารัน snippet ในเบราว์เซอร์ตัวเองเพื่อคืนค่า `pbweb_bid`/`pbweb.mac` แล้วใช้ค่านั้นใน profile ของเขา → server เห็นบัญชีเป็นบราวเซอร์เดิมของลูกค้าตลอด (ระวัง: id ต้องไม่ซ้ำข้ามลูกค้า)
5. **บัญชีโดนแบน → ทิ้ง profile+browserId นั้นถาวร** ไม่งั้น `browser-evade` ลามบัญชีถัดไป; บัญชีใหม่ได้ profile+id ใหม่
6. **Automation hygiene** — ไม่มี CDP/webdriver flag, ไม่มี synthetic event, fingerprint ภายใน profile สม่ำเสมอ (UA/จอ/lang)

### ยังไม่ยืนยัน
- server correlate browserId กับ IP/how ตรงไหน — ข้อมูลจาก GM panel JS และ auto-ban list เท่านั้น ยังไม่มี packet capture ตอน login
- การเปลี่ยน `pbweb_bid` กลางอายุบัญชี server flag หรือไม่ (น่าจะ flag ถ้าเปลี่ยนบ่อย)

---

## 10. Input layer — ตัดสินใจสาย "call ฟังก์ชันเกมในหน้า"

ตัดสินใจ (2026-12-24): ใช้ทาง **call ฟังก์ชัน/แตะ state ของ input ในหน้า** เป็นหลัก (ไม่ใช้ `SendInput` บน desktop ผู้ใช้) — บอททำงานได้โดยไม่แย่งเมาส์/คีย์บอร์ดเครื่องผู้ใช้; `SendInput`/desktop แยก/VM เป็น fallback

### สิ่งที่พบใน bundle (`pbrecon/live/main-BetRq_ws.js`)

input object (instance class ใน main bundle) มี field:

| field | ความหมาย |
|---|---|
| `down` / `pressed` (Set) | keyboard code ที่กดค้าง / กดในเฟรมนี้ (เช่น `"KeyW"`, `"Space"`, `"ShiftLeft"`) |
| `mouse` / `mousePressed` (Set) | ปุ่มเมาส์ 0/1/2 ที่กดค้าง / กดในเฟรมนี้ |
| `lookDX`, `lookDY` (number) | delta การหันหน้าสะสมต่อเฟรม — เกมอ่านใน `updateStep`/`player.look(lookDX, lookDY, ...)` แล้ว zero กลับเป็น 0 |
| `rawWheel` (number) | wheel delta |
| `locked` (getter) | `document.pointerLockElement === this.lockTarget` (หรือ touch mode) — ถ้าไม่ locked เกมจะไม่รับ mouse/look |
| `chatOpen` | ถ้าเปิดแชทอยู่ `mousePressed`/`pressed` จะถูก clear และไม่รับ input |
| `touch.*` (`turn`, `button`, `key`, `keyPressed`, `movement`) | ทาง touch/mobile ของเกม |

method ที่มี: `physicalHeld(t)`, `physicalPressed(t)`, `menuKeyPressed(t)`, `keyPressed(t)`, `setChatOpen(t)`, `touchMovement`, `remove`/clear ต่าง ๆ

- key binding lookup: `Ti(code, J().bindings)` — `J()` = settings; `bindings` map action→physical code (เช่น `"Mouse0"` = fire)
- **ตัวนับ untrusted events**: document listeners (`mousemove/pointermove/mousedown/pointerdown/mouseup/pointerup/click/keydown/keyup/wheel`) เพิ่ม `this.untrusted[c]` เมื่อ `!h.isTrusted` → **ห้าม `dispatchEvent`/JS synthetic event เด็ดขาด** (นี่คือ `input-synthetic` ของ guard)
- mouse move handler: `this.lookDX += c.movementX; this.lookDY += c.movementY; this.noteLook(...)` เฉพาะเมื่อ `this.locked`
- mousedown handler: `this.mouse.add(c.button); this.mousePressed.add(c.button)` เฉพาะเมื่อ `this.locked && !this.chatOpen`
- look ถูกใช้: `updateStep`: `const a=this.input; e.look && this.look(a.lookDX,a.lookDY,!!e.aiming); ... t.lookDX=0; t.lookDY=0`

### แนวทาง Bot Brain (input)
1. หา reference ของ input object + player/controller object (`this.input` ใน game loop class) ด้วย `queryObjects`/callback แบบ runtime เดิม
2. เดิน: `input.down.add("KeyW")` / delete เมื่อจะหยุด; ผ่าน `physicalHeld` → ตัวละครเดิน
3. หันหน้า: เขียน `input.lookDX += dx; input.lookDY += dy` (แบบเดียวกับ handler ทำ) — ต้องให้ `locked` เป็นจริง
4. ยิง: `input.mouse.add(0)` / `input.mousePressed.add(0)` ตาม bindings (or call path ที่เกมใช้)
5. `locked` ต้องจริง (pointer lock) — ไม่มี pointer lock เกมไม่อ่าน look/mouse; ต้องให้หน้าต่างเกมมี focus แล้วคลิก/canvas `requestPointerLock` หนึ่งครั้ง (ทำครั้งเดียวตอนเริ่ม)
6. หลีกเลี่ยง synthetic DOM event — แตะ state/เรียก method ตรงเท่านั้น; ถ้าต้องใช้ real event ให้ใช้ OS input (fallback)

### ยังต้องทำในเฟส 0
- ชื่อ instance/variable ของ input object และ player controller ในบิลด์ปัจจุบัน
- path การยิงจริง: ใครอ่าน `mouse`/`mousePressed` เป็น fire, และ combat/aiming state
- `locked` lifecycle: ต้องคลิก canvas แรกเข้าเกมไหม, หลัง respawn/จบรอบ pointer lock หลุดไหม
- background run: ตรวจ rAF/WebGL throttling เมื่อหน้าต่างไม่ focused/ถูก occlude (flags WebView2/CEF)

---

## 11. Tech stack ที่เลือก — Rust + Go

ตัดสินใจ (2026-12-24): เขียนด้วย **Rust (agent) + Go (orchestrator)** ได้

| ส่วน | ภาษา | เหตุผล |
|---|---|---|
| **Bot Agent** (host WebView2/CEF + profile + native fallback) | **Rust** | `webview2-com` (Windows WebView2 COM) / `wry`+`tao` — เรียก `AddScriptToExecuteOnDocumentCreated` (document-start inject), ตั้ง user-data-dir ต่อบอท, `WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS`, จับ `ConsoleMessageReceived` เป็น channel; `windows` crate สำหรับ SendInput (`SendInput`) และ win32; binary เดียว, memory ต่ำ, ควบคุม profile/fingerprint ได้ |
| **Orchestrator + Dashboard** | **Go** | WebSocket server (nhooyr/gorilla), REST, concurrency (goroutine per bot), `embed` dashboard static, SQLite (`modernc.org/sqlite`), single binary |
| **Bot Brain** (JS ในหน้าเกม) | JS | language-agnostic — ฉีดจาก Rust agent; logic ตาม §10 |
| **Account pool / license / crypto** | Rust หรือ Go | Ed25519 / AES-GCM มีทั้งสองภาษา |

### ทางเลือกฝั่ง Rust agent
- `webview2-com` ตรง ๆ = คุมได้ทุกอย่าง (args, document-start script, console event, user data dir, DevTools ปิด) — แนะนำ
- `wry` = API ง่าย (`initialization_script`, `with_user_data_folder`) แต่ expose console message/argument ไม่ครบทุกอย่าง
- CEF (`cef` crate) = ทางเลือกถ้าต้องการ profile/args ละเอียดกว่า; หนักกว่า

### ข้อควรระวัง
- agent ต้องไม่เปิด remote debugging port / ไม่ใช้ CDP → ไม่ผ่าน `automation` detection
- inject JS ฝั่ง document-start — ต้องให้ guard เห็น environment ปกติ (ห้าม global ชื่อ string; state ใต้ Symbol; ส่งออกทาง console ที่ capture ไว้)
- WebView2 บน Windows ต้องมี Evergreen runtime; profile แยกโฟลเดอร์ต่อบอท (`user_data_folder`)
- Go orchestrator: อย่าเก็บ credential plaintext — เข้ารหัส account pool (AES-GCM key แยกไฟล์/OS keychain)

---

## 12. Bot Brain JS โดนจับไหม — วิเคราะห์กับ guard (`HANDOFF/dump/pb-guard-pretty.js`)

> ข้อสรุป: injection เองไม่ใช่สิ่งที่ guard หา; สิ่งที่ guard และ server หา คือ **สัญญาณที่โค้ดที่ฉีดทิ้งไว้**. ถ้าทำตาม §10 + section นี้ = อยู่ใต้เกณฑ์ทุกข้อที่ guard วัด (เหมือนที่ `HANDOFF/ARCHITECTURE_shootingpoint_runtime.md` §10 ยืนยันกับ runtime เดิม)

### รายการตรวจของ guard และเงื่อนไขトリガー

| check / kind | guard วัดอะไร (source) | เงื่อนไขที่ trigger | บอทเราต้องทำ |
|---|---|---|---|
| `unknown-global` | `ix()` — `Object.keys(window)` เทียบ baseline `Ft` (เก็บตอน guard load) + allowlist `rx` (`__cf*`, `__THREE__`, `webpackChunk*`, turnstile, gtag, ...) | ≥ **3** key ใหม่ (`fx = 3`) หรือ global ที่ถือ THREE scene (`Jt()`: function source มี `matrixWorld\|projectionMatrix\|\.scene\b\|...` หรือ object graph ถึง scene ภายใน depth 4/24 keys) | เก็บ state ใต้ `Symbol.for(...)` เท่านั้น — `Object.keys(window)` ไม่เปลี่ยน |
| `unknown-global` (toolTraces) | `hx()` — global ชื่อ `/^__(esp\|silent\|chams\|norecoil\|menu…)$/`, DOM id `__pb_esp`/`pbm`/`pbm-mini`, localStorage `pb_silent_v1`/`pb_chams` | เจอ 1 | ห้ามใช้ชื่อ/คีย์ אלו |
| `gl-hook` / `patchedNatives` | `F0()` — `toString` ของ WebGL/2D 16 ตัว, `WebSocket.send`, `addEventListener`, `rAF`, `performance.now`, `Function.prototype.toString`, `setTimeout` ต้องมี `[native code]` | function ที่ถูก replace | ห้าม override native/prototype ใดๆ; ไม่แตะ `addEventListener` |
| `proto-tamper` | `xx()` — method/prototype ของ player roots | ถูกแทน | ไม่แก้ prototype ของ class เกม — แตะเฉพาะ field state (`down`, `lookDX`) |
| `input-synthetic` | `Ge()` — ตัวนับ `!isTrusted` ใน document listeners (`mousedown`/`pointerdown`/`keydown`/`mousemove`/...) | สะสม ≥ **5** (`X0 = 5`) | ห้าม `dispatchEvent`; แตะ state `input.down`/`lookDX`/`mouse` (§10) → 0 event |
| `automation` | `lx()` — `navigator.webdriver`, `$cdc_*`, `$wdc_*`, `__playwright*`, `__puppeteer*`, `__selenium*`, `phantom`, `domAutomation` ... (`dx` regex) | เจอ 1 | WebView2 + document-start injection ไม่แตะค่าพวกนี้; **ห้ามใช้ CDP/Puppeteer/Playwright/webdriver** |
| `extra-canvas` | `nx()` — canvas ที่เกมไม่ได้สร้าง, area ≥ 25% จอ, ไม่ใช่ overlay pointer-events:none | เจอ | ไม่มี overlay DOM/canvas ในหน้า (overlay อยู่ฝั่ง Rust/แยก HWND ถ้าจะมี) |
| `chams-material` | `cx()` — `depthTest/depthWrite` ใน material ของ player body | แก้ material | ห้ามแตะ material/three objects |
| `const-tamper` / `hp-tamper` / `speed-tamper` / `time-tamper` / `gl-depth` / `recoil-tamper` | `m0()` ค่าคงที่เกม, hp, speed ต่อเนื่อง, เทียบ clock กับ Worker, depth test ALWAYS, นัด automatic ที่ recoil ต่ำกว่าเกณฑ์ | ตามค่า | ห้ามแก้ค่าเกม/clock/recoil; ห้ามดัด `performance.now` |
| `devtools (open)` | `debug` handle detection | devtools เปิด | ปิด DevTools ใน WebView2 (`AreDevToolsEnabled=false`) |
| `guard-silent` / `guard-stalled` | heartbeat `/ guard-beat` ขาด | ไม่ส่ง beat | ห้าม block/patch guard fetch; guard ต้องโหลดและทำงานปกติ |
| `attest` 9097/9098 | digest SHA-256 ของ `fn.toString()` ของฟังก์ชันใน `pb.attest` | แก้/แทน method ของ bundle | ห้ามแก้ bundle/guard — อ่านอย่างเดียว |

### `foreign-code` (GM panel CHEAT_KINDS)
- `pbrecon/gmpanel/pages-care.js` มี kind `foreign-code` แต่ใน guard pretty ปัจจุบันยังหา logic ตรงกันไม่เจอ (ที่เจอคือ `cx()` foreign material → kind `chams-material`)
- = ยังไม่ยืนยันว่า trigger อะไร — **ถือเป็นความเสี่ยงที่ยังเปิด** (ดูข้อถัดไป)

### จุดที่ยังไม่ยืนยัน
1. **WebView2 fingerprint** — `window.chrome.webview` มีอยู่ก่อน script หน้า (อยู่ใน baseline → ไม่ทริก `unknown-global`) แต่ server อาจ fingerprint WebView2/UA (`Edg/...`) ได้ — ยังไม่มี capture ฝั่ง server
2. `foreign-code` — trigger ไม่ชัด
3. **server-side behavior kinds** (ไม่ใช่ JS injection): `aim-origin`, `aim-dir`, `aim-snap`, `aim-lock`, `aim-accuracy`, `aim-headshot`, `wall-shot`, `speed-move`, `fire-rate`, `rate`, `fast-reload`, `fast-switch`, `fire-origin`, `ai-kill-rate`, `ai-score`, `ai-result` — บอทต้องเดิน/หัน/ยิงแบบ human-like และไม่ยิงทะลุกำแพง; โดนจากพฤติกรรม ไม่ว่า inject ยังไง
4. `time-tamper` เทียบ `performance.now`/`Date` กับ Worker clock — ห้ามแก้เวลา/clock
5. guard อัปเดตบิลด์ → ต้องรัน `UPDATE_PLAYBOOK.md` / dump guard ใหม่แล้ว diff (threshold/kind อาจเปลี่ยน)

### สรุปคำตอบ
- document-start injection ของ Bot Brain **ไม่ใช่สัญญาณที่ guard จับโดยตัวมันเอง** — ไม่มี check "มีสคริปต์แปลกในหน้า" ในบิลด์นี้ (ไม่มี `document.scripts` scan, ไม่มี stack scan)
- ตัวที่จับได้ถ้าทำผิด: global ชื่อ string บน window, DOM/localStorage ชื่อ cheat, override native, synthetic DOM event, แก้ bundle, เปิด devtools/CDP
- ทำตาม §10/§12 → ผ่าน client guard เหมือน runtime เดิม; ความเสี่ยงที่เหลือ = server behavior heuristics + WebView2 fingerprint (ยังไม่ทดสอบ) + `foreign-code` (ยังไม่ชัด)

---

## 13. ทางเลือก "ไม่ฮุก" — ไม่ inject JS เข้าเกมเลย

> ทำได้. คือใช้เบราว์เซอร์จริง + input ระดับ OS + อ่านสถานะจากภายนอก. client guard เห็นแค่ "คนเล่นจริง" (isTrusted input, ไม่มีโค้ดแปลกในหน้า)

| ทาง | อ่านสถานะ | สั่งการ | ข้อดี | ข้อจำกัด |
|---|---|---|---|---|
| **A. External CDP read-only + SendInput** (แนว `PBStealth`/runtime เดิม) | `Runtime.evaluate`/`callFunctionOn`/`queryObjects` ผ่าน CDP — อ่าน DOM/แชท/object เกม | `SendInput` คีย์+เมาส์ (isTrusted=true) | ข้อมูลครบแม่น; วัดจริงในบิลด์นี้แล้วว่าไม่ทิ้งร่องรอย guard (`GUARD-ANALYSIS` §"วัดจริงกับ exe") | ต้องมี CDP attach (ห้าม Puppeteer/webdriver flag); SendInput ต้องมี focus → 1 bot/desktop หรือ session/VM แยก |
| **B. Pure external — screen capture + vision** (macro-style) | จับภาพหน้าจอ (template matching/OCR) เช่น ปุ่ม Ready, กล่องแชท | `SendInput` | ไม่แตะ browser/หน้าเกมเลย; guard ไม่มีอะไรจับได้ | ช้ากว่า, เปราะ (window size/ภาษา), ต้องหน้าต่าง visible/focus; แชทอ่านด้วย OCR |
| **C. Browser extension (ไม่แก้ guard)** | content script อ่าน DOM | ส่ง native message → host ยิง `SendInput` | ข้อมูล DOM ครบ, ไม่ inject ผ่าน CDP | ต้องมี native host; extension ต้องไม่ hook native/ไม่สร้าง global |

### กติกาที่ทุกทางต้อง соблюдать
- ห้าม Puppeteer/Playwright/webdriver flags (`automation` check) — ถ้าใช้ CDP ให้ต่อแบบ minimal (`scripts/pb/cdp.mjs`), ไม่ `Runtime.enable` ถ้าไม่จำเป็น, ไม่เปิด debug port ค้าง
- `SendInput` ต้องมี focus: 1 bot/desktop/session/VM — หรือใช้ desktop แยก (`CreateDesktop`/`SetThreadDesktop`)
- ไม่มี overlay DOM/canvas ในหน้า (overlay แยก HWND ถ้าจะมี)
- server behavior heuristics (`aim-*`, `speed-move`, `fire-rate`, `ai-kill-rate`, `ai-score`, `ai-result`) ยังใช้เหมือนเดิม — ต้องเดิน/หัน/ยิงแบบ human-like

### ข้อสรุป
- ทาง A = สายที่โปรเจกต์มีของเดิมรองรับ และวัดผ่าน guard แล้วในบิลด์ 2026-12-04
- ทาง B = "ไม่แตะเกมเลย" แต่แลกด้วยความเปราะ + focus
- ทาง Bot Brain (§10) = เร็ว/แม่นที่สุด แต่ต้อง соблюдать Symbol-state/no-global/no-synthetic (§12)
- ทั้งสามทางไม่ได้หลบ server validation — ต้องออกแบบพฤติกรรมให้ไม่เป็น bot pattern

---

## 14. หลายบอทบนเครื่องเดียวแบบอัตโนมัติ (Focus > 1 bot/desktop)

เป้าหมาย: ระบบเปิด/ปิดหลายจอเองอัตโนมัติ ไม่มีการคลิกเอง

### ทางที่แนะนำ: CDP `Input.dispatchKeyEvent` / `dispatchMouseEvent` ต่อบอท
- ต่อ CDP แยกต่อ page/บอท (browser process แยก + `--user-data-dir` แยก + port/pipe แยก ต่อบอท)
- ส่ง event เข้าที่ page นั้นตรงๆ — **ไม่ขึ้นกับ focus เลย**, ไม่แย่งผู้ใช้
- CDP Input events เป็น trusted ใน Blink (`event.isTrusted === true`) → ไม่เข้า `input-synthetic`
- ต้องปิด background throttling: `--disable-background-timer-throttling --disable-renderer-backgrounding --disable-backgrounding-occluded-windows --disable-features=CalculateNativeWinOcclusion`
- ยังต้องคงกติกา §12: ไม่ `Runtime.enable` ถ้าไม่จำเป็น (อ่านด้วย `Runtime.evaluate` อย่างเดียว), ไม่เปิด debug port ค้าง, ไม่ webdriver flag
- ⚠️ verify ระยะเฟส 1: listener ในหน้าเช็ก `isTrusted` = true, `untrusted` counter ในเกมยัง 0

### ทางสำรอง: Desktop แยก (`CreateDesktop` + `SetThreadDesktop`)
- สร้าง desktop ซ่อน (ไม่-active) ต่อกลุ่มบอท; รัน browser/agent บน desktop นั้น
- input queue แยกต่อ desktop → `SendInput` ไปลง desktop ของบอท ไม่โดน desktop ผู้ใช้
- หลายบอทบน desktop เดียวกัน: automation thread เรียก `SetForegroundWindow(bot_hwnd)` สลับตัวแล้ว `SendInput` (round-robin) — focus ภายใน desktop นั้น
- ต้อง disable occlusion/throttling flags เหมือนข้างบน (Chromium คิดว่าถูก occlude บน inactive desktop → rAF/WebGL หยุด)
- ข้อจำกัด: thread ที่จะ `SetThreadDesktop` ต้องสร้างก่อนสร้าง window; ต้องมี worker thread/process ต่อ desktop

### ทาง fallacy — ห้ามใช้
- `SetForegroundWindow` บน desktop ผู้ใช้ = แย่ง focus ผู้ใช้ (นี่คือสิ่งที่ไม่อยาก)
- `PostMessage(WM_KEYDOWN/WM_MOUSEMOVE)` → Chromium ไม่แปลงเป็น trusted input ของหน้า, เชื่อถือไม่ได้

### ข้อสรุป
- ทำได้: "CDP Input ต่อ page" = หลายบอท/เครื่อง โดยไม่แย่ง focus เลย → เหมาะกับ auto เปิด-ปิดหลายจอ
- fallback: desktop ซ่อน + round-robin focus (SendInput)
- ต้องทดสอบจริงเฟส 1: isTrusted + guard untrusted counter + background throttling

---

## 15. เปรียบเทียบการควบคุมหน้าจอ — PC (PBStealth) vs Mobile bypass (GeckoView payload) + ข้อตัดสินใจ

อ้างอิงจากของจริง: `PBStealth/README.md`, `Probe.cs`, `NativeInput.cs`, `GuardPatcher.cs`, `WindowMap.cs`; `PBStealthGecko-marcro/PORTING.md`, `MainActivity.java`, payload `ctrl_config` contract, `content.js`/`background.js`

| | PC — PBStealth (CDP + SendInput) | Mobile bypass — GeckoView + WebExtension payload |
|---|---|---|
| ตัวรัน | C# host ต่อ Brave/Chrome ผ่าน `--remote-debugging-port`, อ่าน state ด้วย CDP `Runtime.evaluate`/`queryObjects` | แอป Android host GeckoView + extension payload (`bg.dat` จาก license server), native bridge `pbgecko` |
| สั่ง input | `SendInput` OS-level (aim/trigger/RCS) → ต้องมี focus หน้าต่าง; หรือ CDP `Input.dispatch*` | **เรียก API ในหน้าโดยตรง**: `button(0)` ยิง, `button(2)` AIM, `touch.sequenceKeys(...)`, `pb.actors()/remotes/bots`, `pb.camera`, `Bip01_*`, `world.castRay` → ไม่ต้อง focus |
| อ่าน state | CDP evaluate (ทำได้, `Probe.cs`) | `pb.*` API พร้อมใช้ (TRIG ใช้ bone scan + occlusion อยู่แล้ว) |
| มิเรอร์หน้าจอ | CDP `Page.captureScreenshot` / WebView2 `CapturePreviewAsync` ง่าย | จับ surface/MediaProjection ของแอป (ต้องทำต่อเอง) |
| หลาย instance | หลาย browser profile + port บน PC เดียว; CDP Input ต่อ page ไม่ต้องโฟกัส | 1 แอป = 1 GeckoSession → ต้องหลาย device/emulator |
| guard | GuardPatcher patch `pb-guard-*.js` ที่ CDP Fetch (host flag `__pb`, strip `debugger`, kill watcher) — เสี่ยงสูงตาม `BAN_RISK.md`; ทาง runtime อ่านอย่างเดียวไม่ patch | guard policy จาก server + payload ทำงานในหน้า |
| ฟีเจอร์ที่มีแล้ว | ESP/aim/trigger/RCS/mobile-spoof/RemoteServer | FIRE, Q-SCOPE, NORECOIL, TRIG ครบ |

หมายเหตุ: `MOBILE BYPASS` ใน `PBStealth/README.md` (~278) = spoof UA/touch ให้เกมมองเป็นมือถือ — ไม่เกี่ยวกับความง่ายในการควบคุม

### ข้อตัดสินใจ (2026-12-24)
- **เลือก PC — Rust agent + WebView2** เป็น backend หลัก
  1. Scale: 8+ บอท/เครื่อง; mobile = 1 device/emulator ต่อ 1 บอท
  2. Stack: Rust agent + Go orchestrator; WS/portal/mirror (`CapturePreviewAsync`/`Page.captureScreenshot`) ตาม §11, §14
  3. Input: CDP `Input.dispatchMouseEvent`/`dispatchKeyEvent` ต่อ page (trusted, ไม่ต้อง focus) — multi-bot auto
  4. ก๊อปความง่ายของ mobile: Bot Brain เรียก API เกมในหน้าแบบ `pb.actors()/camera/button()` (สไตล์ payload marcros) ตาม script (§10) แทนการพึ่ง SendInput
  5. Guard: **ไม่ก๊อป GuardPatcher** (patch guard ที่ CDP Fetch = เสี่ยงสูงตาม `BAN_RISK.md`); ใช้ทางอ่านอย่างเดียว + เรียกฟังก์ชันเกม + Symbol state (§12)
- Mobile (GeckoView) = secondary backend ระยะหลัง ถ้าต้อง mass บน android emulator

---

## 16. Zero-Injection mode (ตัดสินใจ 2026-12-24 — แทน Bot Brain injection ใน §10/§15)

> เงื่อนไขความปลอดภัย: บัญชีลูกค้า (ASSISTED) ห้ามโดนแบน → **ไม่มีการ inject code ใดๆ เข้าเกม/หน้าเกมทุกกรณี**

### ห้าม (ไม่ทำเด็ดขาด)
- ❌ document-start script / `Page.addScriptToEvaluateOnNewDocument` / extension content script
- ❌ Bot Brain JS ที่ฝังในหน้า (state machine ในหน้า, `Symbol.for` state, console channel)
- ❌ patch/rewrite `pb-guard-*.js`, `GuardPatcher`, `GuardFetchPatcher`, strip `debugger`
- ❌ สร้าง global / DOM element / localStorage key / canvas ในหน้า
- ❌ override prototype/native, `dispatchEvent` synthetic input
- ❌ แก้ค่าเกม/clock/recoil/HP/speed

### ทำได้ (external-only)
| งาน | วิธี (ไม่แตะโค้ดในหน้า) | หมายเหตุ |
|---|---|---|
| อ่าน UI lobby/room/dialog/chat | **CDP DOM/Accessibility protocol**: `DOM.getDocument`, `DOM.querySelectorAll`, `Accessibility.getFullAXTree` — อ่านล้วน ไม่ execute JS | 0 บรรทัด JS ในหน้า |
| อ่านภาพ/สถานะในเกม | `Page.captureScreenshot` (CDP) / WebView2 `CapturePreviewAsync` → วิเคราะห์ภาพ (template/OCR/สี) | ไม่ execute JS |
| (ทางเลือก) อ่าน state เกมจาก object | CDP `Runtime.evaluate` แบบ **read-only, ไม่ติดตั้งอะไร, ไม่สร้าง global** — วัดแล้วในบิลด์ 2026-12-04 ว่า guard ไม่จับ (`GUARD-ANALYSIS`) | **ปิดไว้โดย default**; เปิดเฉพาะเมื่อจำเป็น (ดูข้อ "ต้องตัดสินใจ") |
| สั่งกด/พิมพ์/เดิน/ยิง | **CDP `Input.dispatchMouseEvent` / `dispatchKeyEvent`** (trusted, isTrusted=true, ไม่ต้อง focus) | browser input pipeline — ไม่ใช่ script ในหน้า |
| ทางเลือก input | OS `SendInput` + desktop/session แยก | ต้องมี focus; ใช้เมื่อ CDP Input ใช้ไม่ได้ |
| มิเรอร์หน้าจอลูกค้า / manual override | `Page.captureScreenshot` + CDP Input จาก portal (ดู CUSTOMER-FLOW §14) | ไม่ inject |

### Script executor — อยู่ฝั่ง Rust agent ไม่ใช่ในหน้า
- script = ลำดับ step ภายนอก: `click(selector|xy)`, `type(text)`, `key(code, holdMs)`, `wait(ms)`, `screenshot-check(region, expect)`, `if(cond) ...`
- ใช้ DOM/AX (selector) หรือ screenshot analysis เป็นเงื่อนไข
- เดิน/หัน/ยิงของ shooter (ASSISTED): ส่งเป็น CDP Input events (mouseDown/mouseMove/mouseUp/keyDown/keyUp) ตามสคริปต์ที่ตั้ง — เหมือน macro ภายนอก ไม่มีโค้ดในหน้า
- ทุก step มี jitter/smoothing/human-like (§ Settings)

### ผลต่อ guard (จาก §12)
- `unknown-global`, `toolTraces`, `patchedNatives`, `proto-tamper`, `input-synthetic`, `extra-canvas`, `chams-material`, `attest`, `guard-silent` → **ไม่มี trigger เพราะไม่มีอะไรถูก inject/แก้/dispatch synthetic**
- `automation` → ไม่มี `navigator.webdriver`/`$cdc_*`; CDP attach แบบ minimal (ไม่ `Runtime.enable`, ไม่เปิด debug port ค้าง) — วัดในบิลด์ 2026-12-04 แล้ว
- `devtools (open)` → ปิด DevTools (`AreDevToolsEnabled=false` / ไม่เปิด devtools)
- server behavior heuristics (`aim-*`, `fire-rate`, `ai-*`) → คุมด้วย script/jitter

### ต้องตัดสินใจ (1 ข้อ)
- shooter ASSISTED จะใช้ **screenshot/vision ล้วน** (ไม่ execute JS เลย 100%) หรืออนุญาต **Runtime.evaluate read-only** (ไม่ติดตั้งอะไร, วัดแล้ว guard ไม่จับ) เพื่ออ่านตำแหน่งไก่/bone แม่นขึ้น

---

## 17. การแพ็กเป็น .exe vs หน้าเว็บ

| ชิ้น | รูปแบบ final | ใครรัน | build |
|---|---|---|---|
| **Bot Agent** | `bot-agent.exe` (Rust, Windows) | เครื่องฟาร์ม (1 ตัวต่อเครื่อง) — host WebView2 หลายบอท, tray icon, WS ไป orchestrator | `cargo build --release` → `target/release/bot-agent.exe` |
| **Orchestrator** | `orchestrator.exe` (Go single binary, embed static) | เครื่อง server / เครื่องแอดมิน | `go build -o orchestrator.exe` |
| **Dashboard + Customer Portal** | static HTML/JS ที่ orchestrator serve (embed) → เปิดผ่านเบราว์เซอร์ `http://<host>:8080/admin` / `/` | แอดมิน/ลูกค้า | `uxui-admin.html`, `uxui-customer.html` ต่อ API ของ orchestrator |
| (ทางเลือก) Admin desktop wrapper | Tauri/WebView2 ห่อหน้า admin — ไม่จำเป็น | — | — |

- ไฟล์ที่เห็น (`uxui-admin.html`, `uxui-customer.html`) = ดีไซน์ของหน้าเว็บที่ orchestrator serve ไม่ใช่ตัวโปรแกรม
- ผู้ใช้ปลายทาง (แอดมิน/ลูกค้า) ไม่ต้องลง exe — เปิดเว็บ; exe อยู่ฝั่งเครื่องฟาร์ม + server เท่านั้น
- แจกจ่าย: zip/mini-installer ที่มี `bot-agent.exe` + `config.json` (orchestrator url, agent id) — หรือ build ตัวติดตั้ง MSI/NSSM service ทีหลัง
- WebView2 Evergreen runtime: ต้องมีในเครื่องฟาร์ม (Windows 11/10 มีให้อยู่แล้วบางเครื่อง; ถ้าไม่มี installer แยก)

---

## 18. ระบบตั้งค่าสคริปต์การเดิน/หัน/ยิง (Admin → Script)

- หน้าจอ admin: **สคริปต์ (Script)** — รายการสคริปต์ (farm-A / farm-B / stand-only), แก้ไข step, ค่า human-like, ผูกกับออเดอร์
- โครงสร้าง step (รันฝั่ง Rust agent — ส่งเป็น CDP Input, Zero-Injection §16):
  | step | ตัวอย่าง | แปลงเป็น |
  |---|---|---|
  | `move` | `KeyW hold 1200 ms` | CDP Input keyDown(KeyW) … keyUp (หรือค้างตาม hold) |
  | `turn` | `lookDX +140 · lookDY −10` | mouseMoved deltas (smoothing แบ่ง ≤25 px/step) |
  | `aim` | `nearest chicken · Bip01_Head` | อ่าน bone (read-only) หรือ vision → คำนวณ turn delta |
  | `fire` | `Mouse0 hold 350 ms · burst 3` | mousePressed/mouseReleased ยิงเป็นชุด |
  | `wait` | `900 ms ±120` | sleep + jitter |
  | `loop` | `กลับไป step 2 · จนจบแมตช์ / #E` | วนจน state RESULT หรือคำสั่ง stop |
  | `chat` | `#FR / #D / #A / #M / #BM` | พิมพ์ลงช่องแชท (keyboard) |
- ค่า human-like ต่อสคริปต์: jitter เวลา, smoothing การหัน, burst length, สุ่มจุดยืน, stop-on-match-end
- การผูก: default ASSISTED → farm-A · SELF → stand-only · per-order override · ตาม map
- executor ทั้งหมดอยู่ฝั่ง agent — ไม่มีโค้ดในหน้า (Zero-Injection)

---

## 19. สร้างห้องในเกม — ข้อมูลจาก pbrecon และสิ่งที่ยังต้อง capture

### มีใน `pbrecon/live` แล้ว (mechanics — ยืนยันจาก bundle)
- **server list**: `getServers()` (`roomClient-Du4v11pK.js`, คลาส `bs`) → `{index, online, ip, port, type, maxPlayers, players, channelTypes[11]}`
- **channel list**: `getChannels(serverId)` → `BASE_GET_CHANNELLIST_REQ/ACK` → `{channelPlayers[], maxPerChannel}` ; UI แสดงเป็น `S{server.index} · CH{channelId+1}` (`channelId` เริ่ม 0 → CH2 = index 1)
- **เลือก channel / เข้า lobby**: `selectChannel(t)` = `BASE_SELECT_CHANNEL_REQ` (writeD serverId + writeH channel index) → `enterLobby()`
- **lobby**: ปุ่ม `Criar sala` → เลือก map `TeamDeathmatch` (`Criar sala` / "Escolha o mapa") → `ROOM_CREATE_REQ 3592` / `ROOM_CREATE_ACK 3593`
  - payload มี `password` + `ai{count, level, type}` + `cdFlag`
  - op อื่นในห้อง: `ROOM_JOIN_REQ 3585/3586`, `ROOM_GET_SLOTINFO_ACK 3595`, `ROOM_GET_PLAYERINFO 3596/3597`, `ROOM_CHANGE_ROOMINFO_REQ 3640`, `ROOM_CHANGE_SLOT_REQ 3604`, `ROOM_REQUEST_MAIN_REQ 3611/3612`, etc.
- **UI ของ lobby/server**: `app-C3Esp6NO.js` — `pickServer`, `channelId`, server picker page (`.pg.sv-page`), `enter()` ตรวจ `channelTypes[channelId]===4` (clan channel) ฯลฯ

### ยังไม่มีใน repo (dynamic จาก server — ต้อง capture)
- ไม่มีข้อความ `EXPFARM`, `server 001` ใน `pbrecon/` — server list + channel name มาจาก server live; client parse แค่ `index` + `channelTypes` (ไม่ parse ชื่อ channel)
- ต้อง recon 1 รอบด้วย throwaway/dev: login → server list (ได้ index/ชื่อ server) → channel list (CH2 = index 1 ตรวจชื่อ EXPFARM มาจาก DOM ไหน) → selectChannel → enter lobby → กด `Criar sala` → เลือก map/mode → กรอกชื่อ/รหัส → confirm → อ่าน room id/room list entry

### สิ่งที่ agent ต้องทำต่อ (Zero-Injection — DOM/AX + CDP Input)
1. หลัง login → รอหน้าเลือก server → หา element ข้อความ `001` → click
2. หน้า channel → หา `EXPFARM` (หรือ `CH2` fallback) → click → ปุ่ม enter
3. lobby → click `Criar sala` → เลือก map/mode → ใส่ชื่อห้อง (template `#K-{seq}` หรือชื่อลูกค้า) + รหัสผ่าน → click confirm
4. อ่านข้อมูลห้อง (room id / name / pw / slot) จาก DOM ที่แสดง (room list/sala) → ส่งกลับ orchestrator → โชว์ใน portal
5. ถ้าหาชื่อไม่เจอ → fallback ตาม index; server maintenance/rename → retry + alert

### งานเฟส 0 ที่เพิ่ม
- capture payload จริงของ `getServers`/`getChannels` (server 001, CH EXPFARM) และ DOM selector ของหน้า server/channel/lobby/create-room
- บันทึก `docs/room-protocol.md` (DOM path + op + ฟิลด์)

---

## 20. Browser engine + ลด RAM + กันหลุด (หลายจอต่อเครื่อง)

### เอนจินที่เลือก: **Chromium ผ่าน WebView2** (Evergreen Runtime)
| ตัวเลือก | ข้อดี | ข้อเสีย |
|---|---|---|
| **WebView2** ✅ | ใช้ runtime ที่มีในเครื่อง (ไม่ต้อง bundle ~150MB), อัปเดตอัตโนมัติ, ฝังใน Rust agent ได้, CDP-style control ไม่ต้องเปิด debug port (ใช้ WebView2 API: CapturePreview, ExecuteScript? — อ่าน DOM ผ่าน `CoreWebView2`/DevTools protocol แบบไม่เปิด port), กิน RAM น้อยกว่า Electron | ต้องมี Evergreen Runtime; คุม args ได้ผ่าน `AdditionalBrowserArguments` |
| CEF | คุมทุกอย่าง, เวอร์ชันล็อก | ต้อง bundle (~150MB/แอป), ต้องอัปเดตเอง, setup ยาก |
| Electron | ง่าย | หนักสุดต่อ instance (Node + Chromium), ไม่เหมาะ 8+ จอ |
| GeckoView (Android) | — | secondary backend เท่านั้น (§15) |

- **1 บอท = 1 WebView2 environment + user-data-dir แยก** (`CoreWebView2Environment.CreateAsync(null, userDataFolder)`) → profile/cookies/localStorage/browserId แยกกันจริง
- ข้อจำกัดที่ต้องรู้: WebView2 controls ที่ใช้ environment เดียวกันจะใช้ cookie jar → **ห้ามแชร์ environment ระหว่างบัญชี** (จะโดน `browser-evade`)
- ทางเลือกประหยัดสุดถ้าอนุญาตแชร์ jar: 1 agent process + N `CoreWebView2` ใน environment เดียว (memory ต่ำกว่า) แต่ใช้ได้แค่กรณีที่ยอมให้ทุกบอท same browserId — **ไม่ใช้กับบัญชีลูกค้า**

### Flags ที่ต้องใส่ (`AdditionalBrowserArguments`)
```
--disable-background-timer-throttling
--disable-renderer-backgrounding
--disable-backgrounding-occluded-windows
--disable-features=CalculateNativeWinOcclusion,msWebOOUI,msPdfOOUI
--disable-extensions --disable-component-update --no-first-run --no-default-browser-check
--autoplay-policy=no-user-gesture-required
--js-flags=--max-old-space-size=256        (ลด heap ต่อ renderer)
--window-size=640,360                       (จอเล็ก = GPU/fillrate น้อย)
```
- **ห้าม `--remote-debugging-port`** (automation detection + port ค้าง)
- อย่า minimize/hide หน้าต่างโดยไม่มี flags ข้างบน — Chromium จะ throttle rAF → เกมค้าง → WS หลุด

### แนวทางลด RAM (เปิดหลายจอ)
1. ตั้งคุณภาพกราฟิกในเกมต่ำสุด + ขนาด canvas เล็ก (640×360–854×480)
2. `--js-flags=--max-old-space-size=256` ต่อ renderer; `--disable-extensions`; ไม่มี DevTools
3. **ไม่ stream/mirror ตลอด** — `CapturePreviewAsync`/screenshot เฉพาะเมื่อ: ลูกค้าเปิด LIVE, admin เปิดจอรวม, หรือ popup ต้อง evidence (1 fps เฉพาะ shooter ที่มีคนดู)
4. **recycle instance** ทุก 4–6 ชม. หรือเมื่อ working set > cap (เช่น 450MB) → ปิด WebView2 แล้วเปิด profile เดิมใหม่ (session `pb.session` ต่อเอง)
5. วัด RAM ต่อ env: process `msedgewebview2.exe` ที่ command line มี user-data-dir ของบอท → sum working set
6. ลำดับ start แบบ staggered (0.5–1.5 วิ ต่อบอท) — กัน CPU/GPU spike ตอนเปิดพร้อมกัน
7. 1 agent process ต่อเครื่อง (ไม่ spawn exe แยกต่อบอท) — โค้ด Rust loop เดียว, Tokio tasks ต่อบอท
8. งบ RAM ประมาณ: browser ~50–70MB + renderer (three.js) ~120–220MB + gpu ~60–100MB + utility ~30MB ≈ **250–420MB/บอท**
   → 8 บอท ≈ 2–3.4 GB (+OS) → แนะนำเครื่อง **16GB / 8-core / SSD** สำหรับ 8 จอ; 8GB → 4 จอ/เครื่องหรือ 2 เครื่อง

### กันหลุด (disconnect resilience)
- **WebView2 `ProcessFailed` event** → ถ้า browser/renderer crash: reload ก่อน → ไม่ผ่าน → recreate environment (profile เดิม) → รายงาน orchestrator (`RECONNECTING`)
- **Heartbeat ใน agent**: ตรวจ DOM/URL/ping หน้าเกมทุก 3–5 วิ (เช่น ยังอยู่หน้า lobby/room/ไม่ขึ้น reconnect modal); ค้าง 3 ครั้ง → reload; reload 3 ครั้ง fail → recreate → alert
- **WS หลุดจากเกม** (server ping timeout / เน็ต): page แสดง reconnect → agent ตรวจ state → reload หน้า (session `pb.session` resume อัตโนมัติ — มีใน `accountApi`: `pb.session` / `pb.session.resume`) → กลับ lobby
- **Server restart**: ทุกตัวหลุดพร้อมกัน → ระบบ `RECONNECTING` + timer freeze (§13), reconnect backoff 2s→5s→10s (max 60s) — อย่าให้ทุกบอท retry ถี่พร้อมกัน (jitter)
- **Network**: ใช้ proxy ต่อบัญชีแบบ sticky; ตรวจ proxy health; อย่าตั้ง timeout สั้นเกิน; keepalive ของเกม (19-byte ทุก 30s) ต้องวิ่ง — อย่าให้ tab ถูก throttle
- **Session**: เก็บ profile ถาวรต่อบัญชี (รันที่ disk ไม่ใช่ temp); หลัง reload `pb.session` ต่อเอง — ถ้า session หมดอายุ → login ใหม่ (รอ OAuth/รหัสที่เก็บไว้) → `session-expired` banner ให้ลูกค้า
- **Watchdog ฝั่ง orchestrator**: agent heartbeat ขาด > 15 วิ → mark agent offline → alert; agent reconnect → resync state จาก orchestrator (source of truth)
- **Crash isolation**: 1 renderer ตายไม่ควรลากทุกบอท — แยก environment ต่อบอท + agent ไม่ crash ตาม (จับ exception ใน task นั้น)
- **GPU**: ถ้าเครื่อง GPU อ่อน/ไดรเวอร์ crash บ่อย → ลอง `--use-angle=swiftshader` (software) สำหรับบางจอ (CPU สูงขึ้น, RAM ลดลง)
- **OS**: ปิด Windows sleep/hibernate ตอน farm (`powercfg`), ตั้ง High performance, อัปเดต WebView2 runtime

---

## 21. สร้างจอใหม่ (Admin) + Vault รหัสต่อจอ + รหัสสำรอง + auto-relogin

### สร้างจอใหม่ (bot instance)
- หน้า **บอท** → ปุ่ม `+ สร้างจอใหม่` → ฟอร์ม: agent (เครื่องฟาร์ม), ชื่อจอ (BOT-xx), บัญชีในพูล, proxy, username + รหัสผ่านหลัก + รหัสผ่านสำรอง, Discord OAuth (ทางเลือก)
- สร้าง = สร้าง `CoreWebView2Environment` ใหม่ + `user_data_dir` ต่อบอท (profile + browserId ใหม่) → lock บัญชี → เริ่มแบบ staggered 0.5–1.5 วิ
- agent รับคำสั่ง `screen.create{botId, accountId, proxy}` → เตรียม env + เปิดหน้าเกม → รายงาน state

### Vault รหัสต่อจอ (credential vault)
- เก็บ **เข้ารหัส AES-GCM** ใน vault ฝั่งเครื่องฟาร์ม (key แยกใน OS keychain/DPAPI) — **ห้ามเก็บ/KV/R2/log/URL/WS plaintext**
- orchestrator เก็บแค่ reference (`vault_id`) → agent ดึงรหัสจาก vault local ตอนใช้
- แก้/rotate/ลบ ต่อบัญชีได้; ลบ vault ต่อบัญชีเมื่อจบ order ASSISTED (ตามนโยบายลูกค้า)
- admin เท่านั้นที่เห็น/แก้ (UI แสดงเป็น ●●●); ทุกการเรียกใช้รหัส log แบบไม่ระบุตัวอักษร

### auto-relogin + รหัสสำรอง
```
หลุด/รีสตาร์ท/หน้า login ปรากฏ (DOM/AX ตรวจ)
  → กรอก username + รหัสหลัก (CDP Input) → กด login
  → สำเร็จ → state ต่อ (LOBBY → กลับห้อง/สร้างห้อง)
  → ล้มเหลว (ยังเห็นหน้า login / error) → ลองรหัสสำรอง (ครั้งที่ 1)
  → สำเร็จ → ปักธง use_backup → alert admin "รหัสหลักผิด ใช้สำรองอยู่"
  → สำรองก็ผิด → หยุดจอนั้น + alert + ไม่ retry ถี่ (attempt limit 3/นาที ต่อจอ)
```
- ตัวเลือกต่อจอ: `auto_relogin` (default on), `backup_enabled`, `attempt_limit`
- หน้า login ตรวจด้วย DOM/AX (ไม่ใช่ inject); การพิมพ์ใช้ CDP `Input.insertText` / `dispatchKeyEvent` (trusted)
- สถานะรหัสโชว์ในตารางบอท: `หลัก` / `สำรอง (หลักผิด)` / `OAuth`

### 21.1 FPS lock + resolution ต่อจอ

- ทุกจอมีค่าต่อตัวเอง: `fps_cap` (30 · 60 · 120 · ไม่จำกัด) และ `resolution` (640×360 · 854×480 · 960×540 · 1280×720 · custom)
- ตั้งตอน `+ สร้างจอใหม่` หรือแก้ต่อจอภายหลัง (ตารางบอทคอลัมน์ `FPS / จอ`)

วิธี apply (ฝั่ง agent):
- **resolution**: ตั้งขนาด WebView2 window/control (`--window-size=W,H` + resize control) และ CDP `Emulation.setDeviceMetricsOverride {width, height, deviceScaleFactor:1, mobile:false}` ให้ viewport ตรง; เกมใช้ canvas ตาม viewport → GPU/fillrate ลดตามพื้นที่
- **fps_cap**: ลำดับที่ลอง
  1. ตั้งในเกมผ่าน UI Settings (ถ้าเกมมีตัวเลือก FPS limit) — ผ่าน DOM/AX + CDP Input (Zero-Injection)
  2. ไม่มีในเกม → agent throttle จังหวะส่ง input/script ตาม cap (ไม่ใช่การแก้ rAF) + ลดภาระ capture/mirror ให้ตรง cap
  3. (ทางเลือก) รัน แต่ละจอให้ display refresh ตรง — ทำได้เฉพาะกรณีแยก desktop/display จริง
- ผลกับ RAM/CPU: จอ 640×360 @30fps = เบาที่สุด (~150–220MB); 854×480 @60 (~250–350MB); 1280×720 @60 (~350–500MB)
- ค่า default ใน Settings: resolution 854×480, fps 60; ตั้ง per-bot override ได้
- ✅ สรุป (2026-12-24): เกมล็อก FPS ตาม refresh ของเครื่อง — ไม่มี FPS limit setting ในเกม; คุมจาก **ฝั่ง browser/agent** แทน: window size + `Emulation.setDeviceMetricsOverride` (resolution), flags (`--disable-background-timer-throttling` etc.), และ cadence ของ input/capture; `fps_cap` = config ของ agent (ไม่ใช่ setting ในเกม)

---

## 22. สถานะ implementation (MVP — 2026-12-24)

- **orchestrator/** Go (stdlib only) → `dist/orchestrator.exe` 10 MB: REST + SSE + embedded UI + allocator + timer + `state.json` — **ทำงานจริง ทดสอบผ่าน** (agent register → bots → order → PROVISIONING → room events → ACTIVE → timer)
- **agent-cs/** C# (.NET 8 + WebView2) → `dist/BOT-AUTOKAI-Agent.exe` 1.4 MB: register/heartbeat/commands/events + `screen.create` → WebView2 ต่อจอ + `profiles/<name>` + low-RAM flags — ทดสอบกับ orchestrator ผ่าน
- **Rust agent**: เลื่อนออกไป — เครื่องนี้ไม่มี `cargo/rustc`; ใช้ C# เป็น host ชั่วคราว (WebView2 API เดียวกัน; ย้ายเป็น Rust ภายหลังได้โดย logic ไม่เปลี่ยน) — PLAN §11
- **UI**: ยัง mock data — ต้อง wire `/api/state` + `/api/events` (SSE)
- **Game automation**: ยังไม่ implement — ต้องทำ Zero-Injection DOM/AX + CDP Input (ดู PLAN §16, §19, EDGE-CASES.md)
- README การรัน: `BOT-AUTOKAI/README.md`

---

## 23. โปรแกรมหลัก = in-app screen creator (BOT-AUTOKAI.exe) — 2026-12-24

ทิศทางจริง: โปรแกรมเดียว (WinForms + WebView2) สร้างจอ browser หลายจอ **ในหน้าต่างแอปเดียว** คล้าย PBAutoFarm (`C:\Users\YoruDekD\Desktop\PBAutoFarm`) แต่เขียนใหม่ให้เสถียร + RAM ต่ำกว่า

- source: `app/Program.cs` + `app/App.csproj` → `dist/BOT-AUTOKAI.exe` (1.4 MB)
- features v0.1 (ทดสอบแล้ว): เพิ่ม/แก้/ลบจอ (ชื่อ, user/pass หลัก+สำรอง, auto-relogin, FPS lock, resolution), การ์ดต่อจอ (WebView2 พรีวิวในแอป), ▶ เปิด / ■ ปิด / ⟳ / 🔑 / 🗑, ▶ เปิดทั้งหมด / ■ ปิดทั้งหมด, บันทึก `%LOCALAPPDATA%\BOT-AUTOKAI\screens.json`
- WebView2: **shared environment เดียว** + `CoreWebView2ControllerOptions.ProfileName = "p-<name>"` (แยก cookie/localStorage/browserId ต่อจอ, browser+GPU process เดียว) — fallback own env ต่อจอถ้า profile ไม่รองรับ
- flags low-RAM (§20) + `--mute-audio --disable-background-networking`; ProcessFailed → reload; fail 3 ครั้ง → recreate
- ยังไม่ทำ: auto-login/relogin, สร้างห้อง (`.rs-box` selectors จาก PBAutoFarm HANDOFF §5), popup handler, chat parser, mirror, scripts, vault เข้ารหัส
- orchestrator (Go) + agent-cs ยังเก็บไว้เป็น backend/portal/multi-machine ในอนาคต (ไม่ใช่โปรแกรมหลัก)

### 23.1 DPI / Scale ต่อจอ (2026-12-24)
- `ScreenCfg.Dpi` (%): default 100 · แก้ในหน้าต่างเพิ่ม/แก้จอช่อง **DPI / Scale %** (combo: 50% 75% 100% 125% 150% หรือพิมพ์เอง 25–300)
- apply: `CoreWebView2Controller.RasterizationScale = Dpi / 100.0` (เทียบเท่า devicePixelRatio/DPI ของจอ — ค่าน้อย = CSS pixel เล็กลง → UI เกมเล็กลง เหมาะกับจอ resolution ต่ำ) + re-apply หลัง NavigationCompleted และตอนแก้ config
- CLI: `BOT-AUTOKAI.exe --open-all` = เปิดทุกจอทันทีตอนเริ่ม (default = ไม่เปิดอัตโนมัติ)

---

## 24. บอทฝั่งจอ — implementation (2026-12-24, `app/BotFlow.cs` + `app/Program.cs`)

- **Actor ต่อจอ**: `_opLock` (SemaphoreSlim) + timer เดียว 500ms `ActorTick` → `ProbeAllJs` (read-only `Runtime.evaluate`) → `ApplyProbe` → ทีละ step (login / nav / lobby create-join / room ready-start / dialog ปิด / popup). `ProvisionAsync` ตั้ง `Bot.Role` head/member, head สร้างห้องผ่าน actor, member join, แล้ว ACTIVE
- **Probe**: screen = `create_dialog | room | lobby | channel | server | login | match | unknown`; room: caption, nick ใน `rrRedNicknameN/rrBlueNicknameN` เทียบ `cfg.User`, `rrRedStateN/rrBlueStateN` (`HOST`,`READY`), `rrStart/rrChange/rrLeave`, ปุ่ม ready (`[data-name*=ready]` หรือ text พร้อม)
- **แชท**: `[data-name=rrTextBox] .cx-lines > div` (ห้อง) / `lbTextBox` (lobby) → dedup fp → `MainForm.OnChatCmd` → `BroadcastCmd(orderId)` → `EnqueueCmd` ทุกจอใน order. portal `/api/orders/{id}/cmd` เข้า `BroadcastCmd` ตัวเดียวกัน
- **คำสั่ง**: `#FR` ยิงชุด jitter, `#D`/`#A` strafe D/A 450–750ms, `#M` ปล่อยปุ่ม, `#BM` KeyG, `#R/#S/#Y` readyMode random/always/never, `#W` ตาม `cfg.WAction` (`swap` กด rrChange / `reject`), `#E` rrLeave + จบ order
- **Auto-start** (`cfg.AutoStart`, default on): host รอผู้เล่น ≥ max(2, จำนวนบอท order) + 0.6–4s → `rrStart` (ถ้าปุ่ม disabled กด ready ก่อน); member กด ready ตาม readyMode
- **Settings ต่อจอ**: `AutoStart`, `WAction`, `RoomKills/RoomTime/RoomPeople` (0=default; กด `[data-opt] [data-pick]` ถ้ามีใน `.rs-box`)
- **Join**: `input[name=lbRoomSearch]` (fallback `lobbyRoomSearch`) → แถว `lbSlotTitleN` → `lbEnter` → pw → verify `rrRoomWin`

### ยังต้อง capture จากจอจริง
1. ปุ่ม ready ของ member ใน `rrRoomWin` (data-name + state text)
2. `#W` whisper แสดงในแท็บไหน (all vs whisper)
3. `[data-opt]` kills/time/people ใน `.rs-box`

### 24.1 ASSISTED (ฝากปั้ม) — 2026-12-24
- `/customer` เลือก ASSISTED → ช่อง `บัญชีเกมลูกค้า user/pass` (ต้องกรอก) → `POST /api/orders {mode:"ASSISTED", custUser, custPass}`
- `SpawnShooterCard`: สร้างการ์ดชั่วคราวชื่อ `ลูกค้า-<customer>` (profile แยกตามชื่อการ์ด = ต่อลูกค้า, ไม่บันทึกใน screens.json) login บัญชีลูกค้า, role `shooter`, `AssignOrder("shooter", …, extra:1)`
- Provision: shooter online → head สร้างห้อง → shooter `JoinOrderRoomAsync` → members join → ACTIVE; `OrderTick` เช็ค online ทั้ง head และ shooter (หลุดตัวใด → RECONNECTING/freeze); `BroadcastCmd` ส่งถึง `Bots` + `Shooter`; `ReleaseOrder` ปิด/ลบการ์ด shooter ใน 1.5 วิ
- shooter ในห้อง: join/ready เหมือน member (`RoomStepAsync`), ไม่มี anti-AFK, รับ `#FR/#D/#A/#M/#BM` ผ่าน `ExecCmdAsync` (Input.dispatch* เท่านั้น)
- manual pad ใน `/customer`: ปุ่ม hold W/A/S/D + ยิง/ระเบิด/หยุด → `POST /api/orders/{id}/input {type:"key",code,down}` / `{type:"fire"|"bomb"|"stop"}` → `ScreenCard.RawKeyAsync` (`KeyMap`) / `EnqueueCmd`; mirror `<img>` ชี้จอ shooter (`o.shooter`) refresh 1.5 วิ
- ยังไม่ทำ: OAuth flow, interactive click/aim บนภาพ mirror (มีแค่ปุ่มคีย์), persist orders, สลับ shooter team อัตโนมัติ (ใช้ `#W` swap)

---

## 25. โปรแกรมลูกค้าแยก + rs-box ช้าลง (2026-12-24)

### 25.1 `BOT-AUTOKAI-Customer.exe` (`customer/CustomerApp.csproj`, `customer/Program.cs`)
- process แยก; WebView2 ของตัวเอง (`%LOCALAPPDATA%\BOT-AUTOKAI\customer\wv2-<ProfileKey(customer)>`) — คลิก/พิมพ์ในหน้าเกมได้เอง; ถ้าพิมพ์/โฟกัส input ในหน้า login → auto-login หยุด 60 วิ (`LoginProbeJs.focused` + `_autoPausedUntil`)
- หน้าต่าง: ชื่อลูกค้า, ช่อง username/password + แสดงรหัส + auto login + `💾 บันทึกรหัส` (บันทึก `customer/customer.json` + `POST main /api/shooter/creds`), สถานะออเดอร์, ปุ่ม hold W/A/S/D + ยิง/ระเบิด/หยุด/พร้อม, log
- local HTTP `http://127.0.0.1:7766` (busy → ไล่พอร์ตถึง 7789): `GET /shot` (PNG), `GET /state`, `POST /input`, `POST /cmd`, `POST /order {action:join|leave}`, `POST /creds`
- ลงทะเบียน main: `POST /api/shooter/register {customer,user,pass,port}` + heartbeat 2 วิ; poll `/api/state` หาออเดอร์ ASSISTED ของตัวเอง → lobby → `lbRoomSearch` → join + ready; actor probe ใช้ `BotJs.ProbeAllJs` (ไฟล์ร่วม `app/BotJs.cs`)
- ไม่ปิดตัวเองเมื่อออเดอร์ fail/จบ; main เปิดได้จากปุ่ม toolbar `▶ เปิดโปรแกรมลูกค้า`

### 25.2 main exe (`app/Program.cs`)
- ลบ `SpawnShooterCard`/`RemoveShooterCard` (ไม่มีการ์ด shooter ใน main อีก) → `ShooterClient` registry (`_shooters`, key customer) + proxy `ShooterPostAsync/ShooterGetRawAsync/ShooterShotAsync/TellShooterJoinAsync`
- API: `POST /api/shooter/register|heartbeat|creds`, `POST /api/orders/{id}/creds`, `GET /api/orders/{id}/shot` (proxy PNG), `POST /api/orders/{id}/input` (ASSISTED → proxy customer exe), `/cmd` → `BroadcastCmd` forward ไป client ด้วย; `StateSnapshot` เพิ่ม `shooters[]`, `orders[].shooterOnline`
- `CreateOrder` ASSISTED: ต้องมี client online (≤10 วิ) + creds (กรอกหรือจาก client); `ProvisionAsync`: head สร้างห้อง → `TellShooterJoinAsync` (post join + poll `/state.inRoom` ≤30 วิ ×2) → members join; `OrderTick`: online = head && ShooterOnline; RECONNECTING → ACTIVE → สั่ง client join ใหม่; `ReleaseOrder`: `POST client /order {action:leave}` (ไม่ kill)
- `CustomerHtml`: mirror ASSISTED ใช้ `/api/orders/{id}/shot`, โชว์ shooter online/offline, กล่อง `บัญชีเกมลูกค้า (แก้ได้)` → `POST /api/orders/{id}/creds`

### 25.3 rs-box (`CreateRoomAsync`)
- รอ grid นิ่ง: `mapCount`+`modeCount` >0 เท่ากัน 2 รอบติด (≤7 วิ) + settle 800–1200ms; เพิ่ม `RsProbeJs`: `modeOn[]`, `mapOn[]` (class on/sel/active หรือ aria-pressed/aria-selected), `mapCount`, `modeCount`
- เลือก mode/map: click → wait ตรวจ selected (≤1.8 วิ) → retry 1 ครั้งด้วยพิกัดสด → ยังไม่ติด = `AbortRsAsync` (กด `rs-x`/Esc) ไม่กด save; map `random` ข้าม
- options kills/time/people: click → ตรวจ `.on`/aria-pressed → ช้าลง 400–700ms ต่อตัว
- ตรวจ `.rs-sum` ต้องมีและตรง mode/map ก่อน save; human pause 600–1000ms ก่อนกด `button[data-save]`

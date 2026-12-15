# BAN RISK — ฟีเจอร์ไหนไม่ควรใช้

อ้างอิง: `pb-guard` ที่ถอดได้ (`guard-patched.js`), `GUARD-ANALYSIS.md`, `GUARD-PROTOCOL.md`,
และพฤติกรรมฝั่ง server ที่อนุมานจาก validation. แยก 3 ชั้นที่ทำให้แบน:
**(A) client guard ใน page**, **(B) server validation/heuristic**, **(C) รายงานจากคน/รีเพลย์**.

> หลักเดียว: **อยู่นอก page + อ่านอย่างเดียว + ไม่แก้ค่า server** = เสี่ยงต่ำสุด.
> แตะ page realm / แก้ค่า server / พฤติกรรมดูไม่เป็นมนุษย์ = เสี่ยงสูง.

---

## ระดับความเสี่ยง

### 🔴 สูงสุด — ตรวจเจอแน่ / แบนไว

| ฟีเจอร์ | ชั้นที่จับ | หลักฐาน |
|---|---|---|
| patch/redirect `pb-guard-*.js`, kill `sendCheatSelfReport`, strip `debugger` | A: attest 9097/9098 digest เพี้ยน + guard-beat ขาด | digest = SHA256(`fn.toString`) ของ `bundle/<file>` |
| in-page hook prototype / override native (`WebSocket.send`, `addEventListener`, `requestAnimationFrame`, `performance.now`) | A: `patchedNatives`, `protoTamper` | ต้องมี `[native code]` |
| สร้าง global ชื่อ string ใน page (`__pb*`, `__esp*`, `__x`) | A: `unknownGlobals` (ใหม่ ≥3), `toolTraces` | `Object.keys(window)` diff ทุก 250 ms |
| canvas ESP ในหน้า / DOM menu | A: `extraCanvases` (≥25% จอ), `toolTraces` DOM id | `looksLikeOverlay` |
| chams/wallhack แก้ `depthTest`/`depthWrite` | A: `chamsScan`, `gl-depth` | material depth |
| แก้ speed/teleport/damage/hp/ammo | B: `speed-tamper`/`hp-tamper` + server validate | server-side |
| ใช้ Playwright/Selenium/webdriver | A: `automationTraces` (`navigator.webdriver`, `$cdc_*`) | — |

### 🟠 สูง — client guard อาจไม่จับ แต่ server/คนจับ

| ฟีเจอร์ | ชั้นที่จับ | เหตุผล |
|---|---|---|
| aim snap / triggerbot / auto-fire / FOV ใหญ่ / ล็อกหัวข้ามกำแพง | B + C | พฤติกรรมไม่เป็นมนุษย์: snap 180°, headshot rate, reaction time, การเล็งผ่านกำแพง |
| no-recoil / recoil compensation | B + C | server วิเคราะห์ recoil pattern; `recoil-tamper` ใน guard ถ้าแก้ฝั่ง client |
| แก้ packet (damage/weapon/hit) ผ่าน MITM | B | server validate; `?leakfix=0` ไม่ได้กัน validation |
| ใช้ debug port + automation blend (ติดตั้ง extension เสริม) | A | อาจเปิด `automationTraces` โดยไม่ตั้งใจ |

### 🟡 กลาง — ขึ้นกับพฤติกรรม/การใช้งาน

| ฟีเจอร์ | ชั้นที่จับ | เหตุผล |
|---|---|---|
| mobile spoof / device spoof | B | fingerprint ขัดกัน (UA vs touch vs client) + เกี่ยวกับ device ban อยู่แล้ว |
| เปิดหลายบัญชี / reset `pbweb.mac` | B | server correlate device/IP; VPN/datacenter ASN ถูก blacklist |
| อ่าน combat packet ผ่าน proxy (Family D) | B | rate/sequence ผิดปกติ; pinning ยังไม่ยืนยัน |
| ESP/skeleton ที่เห็นผ่านกำแพงแล้วเล่นตาม (prefire) | C | คนดูรีเพลย์เห็นพฤติกรรม |

### 🟢 ต่ำ — read-only + นอก page

| ฟีเจอร์ | เหตุผล |
|---|---|
| ESP กล่อง/ชื่อ/HP/ระยะ | overlay อยู่นอก page; `WDA_EXCLUDEFROMCAPTURE` กัน capture; guard มองไม่เห็น |
| Radar | เหมือนกัน |
| Skeleton (17 จุด) แบบอ่านอย่างเดียว | อ่าน `matrixWorld` ผ่าน CDP; ไม่เขียน page |
| CDP `Runtime.evaluate`/`queryObjects`/`callFunctionOn` | ไม่มี `Runtime.enable`, ไม่เขียน global, ไม่แตะ prototype (ในบิลด์นี้) |

---

## สรุปคำแนะนำ

**ใช้ได้ (เสี่ยงต่ำ):** ESP, Radar, Skeleton — อ่านอย่างเดียว, overlay นอกหน้า, ไม่มี SendInput.
คือสิ่งที่ exe ตอนนี้ทำ (ESP + Radar) — client guard ในบิลด์นี้จับไม่ได้.

**ไม่ควรใช้:** guard patch, in-page hook/canvas/global, chams, speed/teleport/damage/hp, automation framework,
aim snap/triggerbot/auto-fire, no-recoil. ทั้งหมดนี้ไม่ใช่แค่ "โดน guard" แต่ server + คนดูก็จับ.

**ถ้าจำเป็นต้องมี aim:** ทำแบบ human-like เท่านั้น — FOV เล็ก, smoothing สูง, ไม่ auto-fire, ไม่ snap,
ไม่ล็อกข้ามกำแพง. แต่ยังเสี่ยงจาก B/C อยู่ดี; ปลอดภัยสุดคือไม่มี aim.

## ข้อควรระวังเฉพาะบิลด์นี้

- overlay ถูกกันจาก screen capture (`WDA_EXCLUDEFROMCAPTURE`) แต่ **อย่าสตรีม/แชร์จอ** — บางวิธี capture
  อาจเห็นได้ และคนดูเห็นพฤติกรรมเอง.
- อย่าเปิด `--remote-debugging-port` ค้างไว้ตอนไม่ได้ใช้; ถ้าเกมเพิ่ม fingerprint debug port ในอนาคต
  แม้แต่ read-only CDP ก็เสี่ยง.
- `FreshProfile` ล้างคุกกี้/device id ทุกครั้ง — ดีต่อการเริ่ม device ใหม่ แต่ไม่ใช่การกันแบนใน-match.
- server-side validation/digest ยังอยู่; exe ไม่ได้ bypass ฝั่ง server.

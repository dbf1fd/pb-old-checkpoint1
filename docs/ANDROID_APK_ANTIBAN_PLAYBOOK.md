# Android APK — anti-ban playbook (current state)

อัปเดต: 2026-12-27 · ขอบเขต: `PBStealthGecko-marcro` (GeckoView APK, platform key `android_macro`)
ไม่รวม PC-BYPASSMOBILE / PC payload

## 0. สรุปสั้น

- ตัว APK ปัจจุบัน: `PBStealthGecko-marcro` v0.5.2 (ARM vc17 / emu vc18) build + sign แล้ว
  แต่ **ยังไม่เคย device-test** — `dist/PBAssist-marcro-0.5.2-dev-key.apk`
  (168,613,572 B, SHA-256 `07371C45CBF9720F79DE5D7AE42F6ABCF931B091909B42F059C2E92F0F238F7B`)
- สิ่งที่ยังขวาง "เล่นได้ไม่โดนแบน":
  1. **live policy ยังเป็น `shield_mode = "observe"`** → ชั้น `acStep()` ยังไม่ทิ้ง 9007
     non-guard-beat และยัง normalize 9003 `ac` แค่ observe; ต้องเปลี่ยน server AC config เป็น
     `shield_mode = "shield"` ก่อน
  2. **ยังไม่มี device run** ของ 0.5.2 → ยังไม่ยืนยันว่า GeckoView `webRequest.filterResponseData`
     ทำงานจริง (ถ้าไม่ทำงานจะได้ `webrequest_unavailable` / `filter_unavailable` และ
     `guardPassed=false` → ฟีเจอร์หยุด แต่ไม่ใช่ ban)
  3. `PBStealthGecko-marcro` ยังเป็น 7-tab (ESP/AIM/TURBO/ASSIST/...) — ถ้าเอาแค่ ESP+AIM
     ให้ปิด TURBO/ASSIST/TRIGGER/NoRecoil/NoSpread ใน panel หรือตัดออกในรอบถัดไป
  4. working tree ไม่ได้ commit; `PBStealthGecko` (pro) ถูก delete ใน working tree เหลือแต่ marcro

หลักฐาน live ที่ตรวจล่าสุด (read-only):
- `GET /api/v1/guard-policy` → `seq 1798265268971`, `file slotCore-Dfz5RCQz.js`,
  `sha bee1a400...9143`, `guard_gate "observe"`, `shield_mode "observe"`
- live guard `slotCore-Dfz5RCQz.js` (56,219 B) sha ตรง policy
- `node scripts/check-patch-digest.mjs <live guard>` → listed fns 100, edits 4,
  inside attested fn: **none** (global-allow, host-flag:g0, debugger, foreign-watch)
- `adb devices` → `emulator-5554 offline` (ไม่มี real device ให้ทดสอบตอนนี้)

## 1. ขั้นตอนให้ APK เล่นได้แบบไม่โดนแบน

### A. เปิด shield ที่ server (จำเป็น)

Worker default = `guard_gate: "observe"`, `shield_mode: "observe"`
(`serverlicens+discoard/license-server/live-download/worker.js` `AC_CONFIG_DEFAULTS`)

```
POST /api/admin/ac-config
{"guard_gate":"observe","shield_mode":"shield"}
```
(ต้อง auth admin ตาม worker; หรือเขียน KV `EMERGENCY_KV` key `ac:config` ค่าเดียวกัน)

จากนั้นเช็ค:
```
curl https://pb-license-server.l41nzxgen1c3.workers.dev/api/v1/guard-policy
# ต้องเห็น "shield_mode":"shield" และ "guard_gate":"observe"
```
- เริ่มด้วย `guard_gate: observe` ก่อน (canary) แล้วค่อยเปลี่ยน `strict` เมื่อ stable
- `shield_mode = shield` ทำให้ `acStep` ทิ้ง `9007` ที่ไม่ใช่ `guard-beat`, normalize
  `9003.ac`, เติม `9096` ตาม policy; `guard-beat` / `9097-9098` / normal ops ผ่านตามเดิม

### B. ติดตั้ง/รัน

1. ใช้ **real ARM device** + APK ARM เท่านั้น (ห้าม `-emu`; emulator GPU/CPU mismatch กับ `mob=true`)
2. ถ้าเคยลงเวอร์ชันเก่า: uninstall/clear app data ก่อน (กัน Gecko profile ค้าง `pbweb_bid`/`pbweb.mac`)
3. ใช้ **key ใหม่ + account ใหม่ + IP ที่ไม่เคยโดนแบน** (browser id เดิม/IP เดิม = `browser-evade`/`ban-evade`)
4. เข้า key แล้วรอ `SiteData` wipe `shootingpoint.xyz` (COOKIES|DOM_STORAGES|AUTH_SESSIONS) เสร็จ **ก่อน**
   เกมโหลด (0.5.1+ await แล้ว) → ได้ `pbweb_bid`/`pbweb.mac` ใหม่
5. ดู badge: ต้องเป็น **Shield: Active** ก่อนเข้าเกม/ไม่เริ่ม match ถ้ายัง "กำลังตรวจสอบ..."
   หรือ `guard_unverified` / `guard_pattern_missing`

### C. ตรวจ logcat / D1 ก่อนเล่นจริง

- logcat: `adb logcat -s PBS PBS_BRIDGE PBS_GUARD`
  ต้องเห็น: `policy active ... slotCore-Dfz5RCQz.js`, `payload ok`, `extension installed`,
  `guard_patched`, `bridge status`, `ac_state ... mode=shield`
- D1 `ac_incidents` (platform `android_macro`, mode `diag`): ดู `kind` เป็น
  `diag_policy_ok`, `diag_ext_installed`, `diag_bridge_connected`, `diag_page_start`,
  `diag_page_ready`, `diag_guard_patched`, `diag_site_data_cleared`, `diag_ac_error`
- ถ้าเจอ `diag_webrequest_unavailable` / `diag_filter_unavailable` / `diag_filter_error`:
  GeckoView ไม่รองรับ blocking `webRequest.filterResponseData` → guard patch ไม่ทำงาน
  (ฟีเจอร์ถูก gate ด้วย `guardPassed=false`) ต้องเปลี่ยนช่อง patch เป็นวิธี wire-shield ในหัวข้อ 2
- ถ้าเจอ `diag_guard_pattern_missing`: live guard เปลี่ยนโครงสร้าง regex ไม่ match →
  ห้ามเริ่ม match, อัปเดต `patchGuardSource` ฝั่ง payload ก่อน

### D. ใช้ฟีเจอร์เท่าที่จำเป็น (ลด surface)

- เปิดเฉพาะ **ESP + AIM**; ปิด TURBO / ASSIST / TRIGGER / NoRecoil / NoSpread ไว้ก่อน
  (NoRecoil/no-spread มี `recoil-tamper` ตรวจที่ ≥12 shots และ ≥60% ของクラス 3/4/10/18
  ต่ำกว่า 0.8°; triggerbot/aim behavior ตรวจฝั่ง server ได้)
- ESP วาดด้วย `EspOverlayView.java` (native view เหนือ GeckoView) — ไม่สร้าง DOM canvas
  จึงไม่โดน `extra-canvas`; frame มาจาก payload ผ่าน bridge
- AIM ใช้ path ของเกม (`player.addLook`) ไม่ใช้ synthetic DOM input
- อย่าเปิด DevTools/F12, อย่าต่อ CDP/debug, อย่าแก้ UA/navigator/device bits เอง
- ฟีเจอร์ทุกตัวถูก gate ด้วย `guardPassed`; อย่าไป bypass gate นี้

## 2. สถาปัตยกรรม guard ที่ถูกต้อง (อ่านก่อนแก้โค้ด)

มี 2 แนวทางใน repo:

- **A (ที่ payload-macro ทำอยู่ตอนนี้)**: intercept script response ของ `slotCore-*` แล้วแก้
  top-level 4 จุด (allowlist, host-flag=`!0`, strip `debugger`, ปิด foreign watch)
  + `acStep` ครอบ `conn.send` บน connection instance
  - ตรวจ digest แล้ว: ทั้ง 4 จุดอยู่นอกฟังก์ชันที่ `pb.attest` ระบุ (live guard 100 fns, none)
  - ยังต้องพึ่ง `filterResponseData` (GeckoView) และ regex ต้อง match guard รุ่นใหม่
- **B (ทนกว่า ตาม `docs/GUARD_WIRE_SHIELD_2026-12-25.md`)**: ไม่แตะ guard เลย;
  append IIFE เล็ก ๆ เข้า response ของ `pb-base-*.js` (same-origin .js → foreign-code ไม่ฟ้อง)
  หา chat singleton `gs=Fe("chat")??new ct`, wrap `connection.send` แบบ non-enumerable
  บน instance, drop เฉพาะ opcode 9007 ที่ไม่ใช่ `guard-beat`, ปล่อย `guard-beat`, `9098`,
  normal ops ผ่าน; guard ยังตอบ 9097/9098 ตามจริง
  - ไม่ pin ชื่อ/แฮช guard; ไม่พึ่ง regex โครงสร้าง guard
  - ข้อดี: guard code ยังถูก attest 100%, ไม่มี `guard_pattern_missing`, เปลี่ยน guard กี่รอบก็รอด
  - ต้องแก้ `background.js` ให้ intercept `pb-base-*.js` แทน guard + ปลด policy/badge gate

ถ้า 0.5.2 ยังโดนหรือ guard patch ใช้ไม่ได้ ให้ย้ายไปแนวทาง B.

## 3. เอกสาร (อ่านตามลำดับ)

Root: `C:\Users\YoruDekD\Documents\PB-old-checkpoint1\`

**canonical / ล่าสุด**
- `docs/APK_ANTICHEAT_MODEL.md` — Android GeckoView anti-cheat model + open items (§7)
- `docs/GUARD_WIRE_SHIELD_2026-12-25.md` — วิธี durable shield (pb-base append); ห้ามพึ่ง deterministic guard patch
- `docs/GUARD_SLOTCORE_BAN_ANALYSIS_2026-12-25.md` — สาเหตุ ban เดิม (browser-evade จาก `pbweb_bid`/`pbweb.mac` ซ้ำ) + v0.4.1 site-data wipe
- `docs/GUARD_UPDATE_2026-12-25.md` — guard rotation/policy pipeline + status แต่ละ client
- `PBStealthGecko-marcro/README.md` — APK ปัจจุบัน 0.5.2, layout, contracts, build/sign, สถานะ
- `PBStealthGecko-marcro/reports/2026-12-27-guard-stuck-ban.md`
- `PBStealthGecko-marcro/reports/2026-12-27-guard-auto.md`
- `PBStealthGecko-marcro/reports/2026-12-27-ios-parity.md`
- `serverlicens+discoard/payload-macro/README.md` — payload contract / hashes / KV
- `docs/AC_ANCHORS.md`, `docs/ATTEST_LISTS.md` — anchor map + attest inventory (5 match anchors ยังขาด)
- `docs/IOS_ANTICHEAT_MODEL.md` — server/worker AC contract (guard_gate/shield_mode/shield_ops/ac_incidents)
- `dump-shootingpoint/ANTICHEAT-INTERNALS.md` — decoded guard internals (snapshot 2026-12-25)
- `dump-shootingpoint/APK-ANTIBAN-CHECKLIST.md` — checklist สำหรับ WebView wrapper (ใช้กับ GeckoView ได้บางหัวข้อ)

**ประวัติ / เก่า (อย่าใช้เป็นคู่มือหลัก)**
- `docs/APK_HARDENING.md` — hardening/anti-CDP + legacy WebView §14 (pro v0.3.4, 2026-12-21)
- `docs/ANTIBAN.md` — PC v0.5.5 lessons (2026-12-15)
- `HANDOFF/*` — 2026-12-04/05 runtime docs (เก่ากว่า guard ปัจจุบันมาก)

## 4. สิ่งที่ต้องทำต่อ (ไม่มี fixer team แล้ว → ทำเอง)

1. ตั้ง `shield_mode=shield` ที่ server แล้วยืนยัน `GET /api/v1/guard-policy`
2. ติดตั้ง 0.5.2 ARM บน real device + key/account/IP ใหม่; อ่าน logcat/D1 `diag_*`
3. ถ้า guard patch ล้มเหลว → ย้าย payload ไปแนวทาง B (`pb-base` append wire shield)
4. เก็บ in-match dump 1 ครั้งเพื่อปิด 5 `match.*` anchors (`docs/AC_ANCHORS.md`)
5. ถ้าต้องการแค่ ESP+AIM → ปิด/ตัด TURBO/ASSIST ใน payload+panel (หรือเพิ่ม feature flag)
6. ทดสอบแล้ว commit; อย่าใช้ banned account/IP/browser id ซ้ำ

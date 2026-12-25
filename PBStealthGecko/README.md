# PBStealth Gecko v0.3.5 (MOBILE)

> อัปเดตล่าสุด (2026-12-25): **v0.4.1** (ARM `versionCode 116` / emu `117`) — แก้ ban ซ้ำหลัง v0.4.0: guard patch เหลือ **1 top-level edit** (ปิด foreign-code watcher `try{Jt(window)}catch` → `try{void 0}catch`; ไม่แตะ host flag/allowlist/debugger/function body ใดใน `pb.attest`; live guard 56219→56215), `__pbUnlockedRaf` เป็น non-enumerable, และก่อนเปิดเกมจะล้าง GeckoView site data ของ `shootingpoint.xyz` (`COOKIES|DOM_STORAGES|AUTH_SESSIONS`) เพื่อล้าง `pbweb.mac`/`pbweb_bid` (browser id เดิมที่ทำให้ server auto-ban `browser-evade`) + game login cookies; Discord cookies ไม่ถูกล้าง. Payload ใหม่ 7,720 B SHA-256 `2eb7b20e0dab95c24a5b2ca8740888604e9f0e2f27c656d6ec60b7f2895479a3` อัป KV `payload:android:latest` (read-back verified); APK `dist\PBStealthGecko-v0.4.1.apk` 169,265,140 B SHA-256 `e1befe36ba33ea12397c3f8f24ea10f67e78d6ccf2d25ca6e2aa692a94f4c14d`, emu 251,857,959 B SHA-256 `f0862c93f0485ee347f6e36dac60ccf3f27ef32155aff5f1cd92aa8cea57f489`; sign v2+v3, zipalign `-P 16` ผ่าน; ยังไม่ทดสอบบนอุปกรณ์จริง — ดู `docs/GUARD_SLOTCORE_BAN_ANALYSIS_2026-12-25.md`.
>

> อัปเดตล่าสุด (2026-12-25): **v0.4.0** (ARM `versionCode 114` / emu `versionCode 115`) — **GUARD + FPS UNLOCK ONLY**: ตัดระบบโปรทั้งหมดออก (ESP/AIM/TURBO/ASSIST, overlay/fabs/menu, native gyro fallback, payload aim/ctrl/poll/gyro) + ลบ 17 คลาส Java ฝั่งโปร; เหลือ license gate, signed auto guard (`slotCore-*`), guard patch, native refresh-rate unlock และ rAF timer unlock ใน payload. Payload ใหม่ 9,081 B SHA-256 `331a26377c058f24662b70160b3a2a79026bc5fa176a4066cff0abb5747ed5d1` อัป KV `payload:android:latest` (read-back verified); APK `dist\PBStealthGecko-v0.4.0.apk` 169,265,140 B SHA-256 `f5d13b63450db92821f147068cdd69c22e2298292dca13c4730f2981e8ad9b3f`, emu 251,857,959 B SHA-256 `922f10c5fb427d7994a309f94e7fcbd47fe79937ad6bc7ffcc2a652bcc5571b7`; sign v2+v3, zipalign `-P 16` ผ่าน; live guard `slotCore-BR0xPf0R.js` patch OK (56219→56170); ยังไม่ทดสอบบนมือถือจริง.
>

> **แยก applicationId (2026-12-24):** `PBStealthGecko` ใช้ applicationId `com.yorur.pbstealthpro` แยกจาก `PBStealthGecko-marcro` (`com.yorur.pbstealthgecko`) — ติดตั้ง coexist ได้ ไม่ชนเรื่อง versionCode/signature/data; แอปเก่า `com.yorur.pbstealthgecko` (<= v0.3.18) จะอยู่แยกและต้องติดตั้งคีย์/ข้อมูลใหม่ (hwid ยังผูก Android ID เดิม คีย์เดิมใช้ได้). namespace ของ Java ยังเป็น `com.yorur.pbstealthgecko`; `assets/pbgecko_ext/bg.dat` ถูก ignore ใน git (zero-payload ไม่ใช้ — อย่ารัน `scripts/pack-ext.mjs` ใน variant นี้)
>
> อัปเดตล่าสุด (2026-12-25): **v0.3.42** (ARM `versionCode 110` / emu `versionCode 111`): แก้ 4 จุดที่ทำให้เข้าเกมแล้วโดนแบน/สคริปต์ทำงานไม่ครบ — (1) guard-load race: `/bundle/*.js` ที่ยังไม่รู้จักถูกปล่อยผ่านแบบไม่ patch เมื่อ pin เก่า → ตอนนี้ hold ด้วย `filterResponseData` รอ signed policy ระบุไฟล์นั้นนานสุด 1500 ms แล้วจึง patch หรือปล่อย original; (2) guard gate ที่ถูกบล็อกแล้ว refresh policy จะ reload เกมหนึ่งครั้งต่อ seq (กัน dead end); (3) Toast แจ้งเมื่อ migration `guardSafeDefaults` รีเซ็ต assist ครั้งแรก; (4) GeckoView ใช้ Chrome-Android UA (`CHROME_UA` + `setUserAgentOverride`) ทั้ง main session และ Discord overlay; guard patch/4 digest-neutral edits เดิมไม่แตะ (ทดสอบกับ live guard `slotCore-BR0xPf0R.js` `af9999de...60ee9`: `OK 56219 -> 56170 allowlist=true`); payload `build/android-payload.dat` 97,668 B sha256 `fb9d88ae1d68c1ae48e81ce89341765a2c87323afe010169b8473f5f436740cb` (**ยังไม่อัป KV `payload:android:latest` — ต้องอัปก่อนผู้ใช้ได้รับ fix**); `dist\PBStealthGecko-v0.3.42.apk` (169,318,388 B, SHA-256 `a50cc9de694d8bc05ac793fbdf0fc0e8595eed2663b6c4d21f18513357a87ff4`), `dist\PBStealthGecko-v0.3.42-emu.apk` (251,915,303 B, SHA-256 `c6473fc398597a451b8733cfb058c6ffb6435d202990140b04bce297da43f7b6`); sign v2+v3, zipalign `-P 16` ผ่าน; ยังไม่ได้ทดสอบบนมือถือจริง (ไม่มี adb device), อัตราการโดนแบนและผลของ UA override ยังไม่ยืนยัน
>
> อัปเดตล่าสุด (2026-12-25): **v0.3.42** (ARM `versionCode 110` / emu `versionCode 111`): แก้ 4 ต้นเหตุที่ทำให้เข้าเกมแล้วโดนแบน/สคริปต์ทำงานไม่ครบ — (1) ปิดช่องโหว่ guard โหลดก่อน policy: `/bundle/*.js` ที่ยังไม่รู้จักถูกพักไว้ด้วย `filterResponseData` รอ signed policy ระบุไฟล์นั้นนานสุด 1500 ms แล้วจึง patch หรือส่งต้นฉบับ; (2) หน้าจอ guard block ไม่ค้างอีกต่อไป: หลัง refresh policy สำเร็จจะ reload เกมหนึ่งครั้งต่อ policy seq; (3) migration `guardSafeDefaults` แจ้งผู้ใช้ผ่าน Toast `assistsResetNotice`; (4) GeckoView override UA เป็น Chrome-Android บน main session และ Discord overlay (`CHROME_UA`, `setUserAgentOverride`); guard patch เดิม 4 edits digest-neutral ไม่แตะ; payload `build/android-payload.dat` 97,668 B sha256 `fb9d88ae1d68c1ae48e81ce89341765a2c87323afe010169b8473f5f436740cb` อัป KV `payload:android:latest` (read-back ตรง); `dist\PBStealthGecko-v0.3.42.apk` (169,318,388 B, SHA-256 `A50CC9DE694D8BC05AC793FBDF0FC0E8595EED2663B6C4D21F18513357A87FF4`), `dist\PBStealthGecko-v0.3.42-emu.apk` (251,915,303 B, SHA-256 `C6473FC398597A451B8733CFB058C6FFB6435D202990140B04BCE297DA43F7B6`); sign v2+v3, zipalign `-P 16` ผ่าน; assets มีแค่ loader (ไม่มี `bg.dat`); ยังไม่ได้ทดสอบบนมือถือจริง
>
> อัปเดตล่าสุด (2026-12-25): **v0.3.41** (ARM `versionCode 108` / emu `versionCode 109`): hardening หลังโดนแบน — ปิด offensive defaults ทั้งหมด (`autoFireEnabled/triggerEnabled/scopeEnabled/noRecoilEnabled/turboFastReload/turboFastSwitch/turboNoRecoil/turboNoSpread=false`) + migration `guardSafeDefaults` รีเซ็ตค่าที่เคยเปิดอัตโนมัติให้ปิดหนึ่งครั้ง; ลบ `pb.remotes.values()`/`pb.bots` fallback ออกจาก probe/aim/ctrl (ลด heap-bait surface ตาม `GUARD_AUDIT_PLAN.md`); เปลี่ยน loader DOM id/class เป็น `_adxs`/`_adx` และลบ style ตอนปิด; guard patch/auto policy เดิม (4 edits digest-neutral, 100 attested fns, none inside); payload `build/android-payload.dat` 97,313 B sha256 `8d9feef2b5a455fd345474a6f64958b1c2c0b6ac051e98ee48b17765c4ffaec6` อัป KV `payload:android:latest` (read-back ตรง); `dist\PBStealthGecko-v0.3.41.apk` (169,318,388 B, SHA-256 `d8dbfafc072b4b71dcbc6740ef6585326138ea00065f73b3da9a0bf8fbb6ed01`), `dist\PBStealthGecko-v0.3.41-emu.apk` (251,915,303 B, SHA-256 `8d13796d74b064495a6917b89432cc2f825f6b7c08607b92fbbc413f40476c8a`); sign v2+v3, zipalign `-P 16` ผ่าน; ยังไม่ได้ทดสอบบนมือถือจริง
>
> อัปเดตล่าสุด (2026-12-25): **v0.3.40** (ARM `versionCode 106` / emu `versionCode 107`): อัปเดต guard เป็น `slotCore-*` แบบ prefix-agnostic + signed auto guard policy (`GuardPolicyClient` default pin `slotCore-BR0xPf0R.js` / `af9999de...60ee9`, refresh on launch/resume/5min + on-demand `guard_policy_refresh`, `guard_unverified` block on mismatch); payload `src-readable/background.js` ใหม่ → `build/android-payload.dat` 97,632 B sha256 `5a10c9c7f8a70a4ae6b2f93e59afeca649dfdace252ba20382d74015c20db7ad` อัป KV `payload:android:latest` (read-back ตรง); lockdown/423 message ฝั่ง payload fetch + platform/client/app_version ส่งครบ (mobile); `dist\PBStealthGecko-v0.3.40.apk` (169,318,388 B, SHA-256 `307045b83b1f106f961679b88c5da48a42a80433d8df8900f8a15de547a761b0`), `dist\PBStealthGecko-v0.3.40-emu.apk` (251,915,303 B, SHA-256 `474659ed88e75e36fcea9023e9407f089af322af02b914fb6ceb08028ca79c79`); sign v2+v3, zipalign `-P 16` ผ่าน; ยังไม่ได้ทดสอบบนมือถือจริง
>
> อัปเดตล่าสุด (2026-12-24): **v0.3.39** (ARM `versionCode 104` / emu `versionCode 105`): แก้ dropdown ในเกม (`<select>`) ไม่เปิด — เพิ่ม `GeckoSession.PromptDelegate` `onChoicePrompt` แสดง AlertDialog เลือกค่า + log `PBS_SELECT`; `applyMaxRefreshRate()` เลือกโหมดรีเฟรชสูงสุดที่ความละเอียดเดียวกับหน้าจอปัจจุบัน (fallback bestAny) + re-apply ตอน `onWindowFocusChanged` + log `PBS_FPS` (`unlock:` / `surface.setFrameRate` / `clear:`); `dist\\PBStealthGecko-v0.3.39.apk` (169,318,388 B, SHA-256 `0d2bcd74f4012957fe94141a9cf7e2397151d66a6c62e81d7ed3ceb49fd591a2`), `dist\\PBStealthGecko-v0.3.39-emu.apk` (251,915,303 B, SHA-256 `87019b237431c9b3f608c3e15e6c60d55b34cd963b123b721a0cfc557a8e304f`); payload เดิม (KV `payload:android:latest` ไม่เปลี่ยน); ยังไม่ได้ทดสอบบนมือถือจริง
>
> อัปเดตล่าสุด (2026-12-24): **v0.3.38** (ARM `versionCode 103` / emu `versionCode 104`): เพิ่มปุ่มช่วยเหลือ Q-SCOPE + NORECOIL (hold-only เท่า iOS), ส่ง ctrl ใหม่ (`scopeOn/scopeOff/noRecoilOn/nrMs1-3`, `fireOnce/scopeOnce/noRecoilOnce=false`), ปุ่มช่วยเหลือลากเลื่อนหน้าจอได้ (port pointer-capture + forwarded touch จาก marcro v0.3.35 + `assist_drag` touch-action lock ใน loader), Discord OAuth ดักทุก discord host + log `PBS_DISCORD` + fallback `onPageStart`, `pack-ext.mjs` เขียน payload ไป `build/android-payload.dat` (zero-payload, ไม่อัป `bg.dat` ใน assets), อัป KV `payload:android:latest` 97,197 B sha256 `2076d7694f5869925aedf188b5927df4cd19a782001d579f4b2aeca3ae59a8a9`; `dist\\PBStealthGecko-v0.3.38.apk` (169,318,388 B, SHA-256 `8295310bfee9b395f3b374cf9677685663846a410d948b19ba69d3e3800158e2`), `dist\\PBStealthGecko-v0.3.38-emu.apk` (251,911,207 B, SHA-256 `d4944ea16e69fefd870466b75184c3a0cad4a39ee628b98a7b4311bf58d5a977`); ยังไม่ได้ทดสอบบนมือถือจริง
>
> อัปเดตก่อนหน้า (2026-12-24): **v0.3.36** (ARM `versionCode 99` / emu `versionCode 100`) — แก้ปัญหาติดตั้ง v0.3.19 ไม่ผ่าน: v0.3.19 ใช้ `versionCode 66` ต่ำกว่า `PBStealthGecko-marcro` ที่ใช้ package `com.yorur.pbstealthgecko` เดียวกัน (`versionCode 93–98`) → Android ปฏิเสธการติดตั้งเป็น downgrade (และถ้ามี marcro ติดอยู่จะทับไม่ได้); 0.3.18 (`64`) ติดตั้งได้เพราะทดสอบบนเครื่องที่ยังไม่มี marcro. v0.3.36 bump versionCode 99/100 (สูงกว่า marcro ทั้งหมด), ลบ `assets/pbgecko_ext/bg.dat` ที่ pack-ext สร้างเกินมา (zero-payload ไม่ใช้), zipalign `-P 16` + sign v2/v3 คีย์เดิม `c35128116f2cfb553c5006c507ffd1ac010194e2df01b1dd4694017bfa8062eb`: `dist\\PBStealthGecko-v0.3.36.apk` (169,306,100 B, SHA-256 `b53fc70446bac9d37ab3eb7705c4419a0c3e8bf0bb9228cb10f7ad7a91e51655`), `dist\\PBStealthGecko-v0.3.36-emu.apk` (251,903,015 B, SHA-256 `faa51f96ab00af473639a4d0e568f1d53033ba2c1a01eb65f06156e76e52153e`) — ยังไม่ได้ทดสอบติดตั้งบนเครื่องจริง
>
> อัปเดตล่าสุด 2026-12-24 — **v0.3.19** (ARM `versionCode 66` / emu `versionCode 67`): พอร์ตแก้ไข gyro + ปลดล็อค FPS >60Hz จากสาย -marcro
> - high refresh: `applyMaxRefreshRate()` (Window `preferredDisplayModeId`/`preferredRefreshRate` จาก `Display.getSupportedModes()` + `Surface.setFrameRate(..., FIXED_SOURCE, CHANGE_FRAME_RATE_ALWAYS)` API 30/31+ + `View.setRequestedFrameRate` API 35+, re-apply ผ่าน `SurfaceHolder.Callback`, clear ตอน pause/ออกเกม/ปิดสวิตช์) — toggle `unlockHighRefresh` (default ON) ในแท็บ INFO
> - gyro: `ensureRuntime()` เขียน `geckoview-runtime-prefs.yaml` เปิด `device.sensors.enabled/motion/orientation` ทุกเครื่อง (x86 ยังคง software WR); `session.setActive(true)` + `geckoView.requestFocus()` ตอนสร้าง session และ `closeModal()` คืน focus; probe 2.5 วิ หลัง `onPageStop`/resume + native fallback `SensorManager` (TYPE_GYROSCOPE/ACCELEROMETER) -> `gyro_sample` (~30Hz) -> payload `background.js` dispatch `DeviceMotionEvent` synthetic ใน MAIN world ทุก frame; แกน `alpha=gz, beta=gx, gamma=gy`; probe error/no-result → เปิด fallback ต่อ (ปิดเฉพาะ frames>0 และไม่มี DeviceMotionEvent); toggle `gyroFallback` + ปุ่ม `ตรวจไจโร` ในแท็บ INFO; manifest เพิ่ม `tabs` + `https://*.shootingpoint.xyz/*`; payload obfuscate+pack ใหม่เป็น `bg.dat`
> - build/sign แล้ว: `dist\\PBStealthGecko-v0.3.19.apk` (SHA-256 `c92c998b8a306d6601baf231bc308239d547e69891767ba0dca057cf291319f8`, 169,396,283 bytes) และ `dist\\PBStealthGecko-v0.3.19-emu.apk` (SHA-256 `42337cc6b5223e0630b80a6fdd450c9406115126fc96df39d7f5af365928a3d8`, 251,989,102 bytes); `apksigner verify` v2+v3, cert SHA-256 `c35128116f2cfb553c5006c507ffd1ac010194e2df01b1dd4694017bfa8062eb` (คีย์เดียวกับ v0.3.18, ติดตั้งทับได้); ยังไม่ได้ทดสอบบนมือถือจริง

> อัปเดตล่าสุด 2026-12-23 — **v0.3.18** (ARM `versionCode 64` / emu `versionCode 65`): เพิ่ม Discord OAuth interception ฝั่ง Android
> - main `GeckoSession.NavigationDelegate` ดัก `discord.com/oauth2/authorize` → เปิด auth overlay (`GeckoView`/`GeckoSession` ตัวที่สอง ใช้ `GeckoRuntime` เดียวกัน)
> - auth session ดัก callback `https://shootingpoint.xyz/?...state...&code|error...` → ปิด overlay → `mainSession.loadUri(callbackUrl)`; `sessionStorage state` เดิมยังอยู่
> - main `onPageStart` แสดง guard gate เฉพาะ host `shootingpoint.xyz`; ไม่ไปทับหน้า Discord แล้ว
> - build/sign แล้ว: `dist\PBStealthGecko-v0.3.18.apk` (SHA-256 `B53F7AE5A08EB6BD1B126996FAF80A31E8F2116EC1240AEEDFE867D9FE1CAEB1`) และ `dist\PBStealthGecko-v0.3.18-emu.apk` (SHA-256 `A5BA8A9D19B6E9D6351D0F36D58ACC6684B1EF8CC5696851EFC728BA8BEE8017`)
> - ตรวจแล้ว: `assembleRelease` ทั้ง 2 build, `apksigner verify` v2+v3, `zipalign -c -P 16`, `aapt2`; ยังไม่ได้ทดสอบ OAuth บนเครื่องจริง
> - เอกสารส่งต่องานรวม: `../docs/HANDOFF_2026-12-24.md` (artifacts, live guard policy, KV payloads, pending tests)

> สถานะก่อนหน้า: v0.3.5 (2026-12-21) — มือถือ ARM `versionCode 38` / universal `versionCode 39`
> v0.3.5 ปรับ performance สำหรับอาการกระตุก/หน่วง: ลด obfuscation ที่หนักใน hot loop (`background.js` เหลือ compact + hex identifiers + rename-globals, ยังเข้ารหัส `bg.dat` AES-256-GCM), cache canvas rect + โครงกระดูกในฝั่งเกม, ctrl loop แบบ adaptive (ช้า 90 ms ตอนเปิดแค่ TURBO, เร็ว 20 ms ตอน FIRE/TRIG/AIM), ลด polling ตอนแอปอยู่เบื้องหลัง, ลด invalidate/สร้างสถานะ overlay ซ้ำ; v0.3.4 แพ็ก `bg.dat` AES-256-GCM + loader ผ่าน native port; FIRE/TRIG/TURBO/AIM เป็นฟีเจอร์เชิงรุก เสี่ยงแบนสูง

Android host บน GeckoView 162 ตามแนวทาง "สถาปัตยกรรมจาก PB JN 1.3 + ตรรกะภายในแบบ PBStealth PC" — ESP อ่านอย่างเดียว, native overlay, WebExtension ฝังในแอป และ Aim assist แบบกดปุ่มค้าง/ปุ่มยิงเกม

คู่มือ port/handoff (สถาปัตยกรรม, contracts, checklist, pitfalls): `PORTING.md`

## สรุปบิลด์ปัจจุบัน (v0.3.5)

- แอป: `com.yorur.pbstealthgecko`, `minSdk 26`, `targetSdk 35`, `compileSdk 37.2`, GeckoView `162.0.20261214154921`
- Launcher label: `YORUR5R5 PBMTH-v0.3.5 (MOBILE)` + ไอคอน `@mipmap/ic_launcher` (adaptive icon ใช้ `gamepanel_logo` เป็นโลโก้, มี legacy PNG ครบทุกความหนาแน่น)
- GeckoView โหลด `https://shootingpoint.xyz/` โดยตรง (ปิด remote debugging)
- Built-in WebExtension `pbgecko@local` (`assets/pbgecko_ext/`):
  - `src-readable/background.js` ถูก obfuscate แบบเบา (compact + hex identifiers + rename-globals เท่านั้น; ตัด control-flow flattening/RC4 string array/numbers-to-expressions ออกจาก hot loop เพื่อลดภาระ CPU) แล้วเข้ารหัสทั้งไฟล์ด้วย AES-256-GCM เก็บเป็น `assets/pbgecko_ext/bg.dat`; ใน APK ไม่มี `background.js` ตัวจริงเป็น plaintext
  - `assets/pbgecko_ext/background.js` เป็น loader เล็ก ๆ ต่อ native port `pbgecko` แล้วขอ `pb_boot`; `AssetVault.java` ถอด `bg.dat` ใน memory แล้วส่ง source กลับให้ loader `eval` ภายใต้ CSP `script-src 'self' 'unsafe-eval'` (`manifest.json`)
  - `content.js` เป็น isolated content script ขนาดเล็กที่ obfuscate แล้ว (ไม่มี logic สำคัญ)
  - ฝั่ง Java (`classes.dex`) เปิด R8 (`minifyEnabled true`, `shrinkResources true`) พร้อม `-repackageclasses 'a'`, `-allowaccessmodification`, `-overloadaggressively` และลบชื่อ `SourceFile`
  - intercept เฉพาะ stream `https://shootingpoint.xyz/bundle/pb-guard-*.js` และแก้เฉพาะเมื่อชื่อไฟล์ + SHA-256 ตรง pin `pb-guard-hF8O43YM.js` / `aeddb0effbc994ee4cf5ee9c9acff8089fb5b2a4286887b4cadf68194eae73e2`
  - top-level edits แบบเดียวกับ PBStealth PC; ไม่แตะ body ของฟังก์ชันใน `pb.attest`; ถ้า guard เปลี่ยนจะส่งไฟล์ต้นฉบับต่อและ ESP/Aim จะรอ (`guardPassed=false`) จนได้ pin/policy ใหม่
  - background รัน `probeMain`, `aimStep` และ `ctrlStep` ใน `MAIN` world ผ่าน `browser.scripting.executeScript`; cache canvas rect (รีเฟรชทุก 750 ms) และ cache node โครงกระดูกต่อ `visualRoot` (`WeakMap`, รีเฟรชทุก 5 s) ใช้ร่วมกันทั้ง 3 ตัว; แอปอยู่เบื้องหลังจะหยุด poll (`poll_config`) และ ctrl loop ปรับจังหวะอัตโนมัติ (90 ms เมื่อเปิดแค่ TURBO, 20 ms เมื่อ FIRE/TRIG/AIM ทำงาน)
- Remote guard policy:
  - `GuardPolicyClient.java` ดึง signed policy จาก `/api/v1/guard-policy` บน license server ตรวจลายเซ็น ECDSA P-256 ก่อนใช้
  - cache ใน `SharedPreferences` (`pbgecko_guard_policy`), refresh ทุก 5 นาที / ตอน resume / ปุ่ม `อัปเดต Guard ทันที`
  - ค่า default เป็น pin เดียวกับ `background.js`; ถ้าเกมออก guard ใหม่ก่อนเซิร์ฟเวอร์อัปเดต policy แอปจะรอและไม่ patch เอง (fail-closed ต่อฟีเจอร์)
  - รายงานผล patch กลับเซิร์ฟเวอร์ผ่าน `/api/v1/guard-report` และ heartbeat
- License / key gate:
  - `LicenseClient.java` เรียก `/api/v1/activate` และ `/api/v1/heartbeat` ทุก 60 วินาที; หน้าใส่คีย์ซ่อนข้อความเรื่อง license server และบังคับใส่คีย์ใหม่ทุกครั้งที่เปิดแอป
  - `UNBAN BROWSER` อยู่เฉพาะหน้าใส่คีย์: `StorageController.clearData(ClearFlags.ALL)` ล้าง cache/cookies/DOM/permissions/site data ใน GeckoView เท่านั้น; ไม่เปลี่ยน MAC ฮาร์ดแวร์หรือ IP จริง และอาจถูกมองเป็นการหลบเลี่ยงแบนได้
- ESP overlay:
  - กรอบเป้าหมาย, หลอดเลือด HP, ชื่อผู้เล่น, ระยะทาง, โครงกระดูก 16 ข้อต่อ / 15 เส้น, สถานะมุมจอ 2 บรรทัด + guard
  - ตัวกรอง/สี: ศัตรู/ทีมเดียวกัน, ระยะสูงสุด, สีศัตรู/ทีม, สีตอนอยู่นอกจอ, ความหนากรอบ, ความทึบ, ความหนาเส้นกระดูก, โครงกระดูกเฉพาะในจอ
  - วง FOV, crosshair, จุดล็อก + เส้นชี้เป้า (ปิดได้ในแท็บ DISPLAY)
  - ลบ `เฉพาะที่อยู่ในจอ`/`แสดงเฉพาะในจอ`; poll 30 ms + self-scheduling + proj แบบ scalar + cached canvas rect/bones + gated matrix update; overlay อัปเดตสถานะไม่เกิน ~4 Hz และลด invalidate ซ้ำ; DISPLAY แยก toggle `แสดงสถานะ Guard`
  - occlusion ใช้ raycast ผ่าน RAPIER ของเกม (`world.castRay(ray, len, true, undefined, 0xFFFF0001, ownCollider, ownBody, filter)`), fallback `pb.R.Ray`/`player.RAPIER.Ray`, `pb.world`/`player.world`; fail-open ถ้าไม่มี ray API; `visibleOnly=false` ข้ามกำแพงได้
- AIM:
  - ค่าเริ่มต้นปิด; dropdown เลือกโหมด `ปุ่มยิงของเกม (ค่าเริ่มต้น)` หรือ `ปุ่ม AIM กดค้าง`
  - Smooth 1-100, FOV deg/px, กระดูกเป้า (head/neck/chest/pelvis/auto), Visible only, Lead, Track
  - `auto` แสดงแผนภาพร่างกาย 10 ส่วน (head, neck, chest, pelvis, upperarm, forearm, hand, thigh, shin, foot) คลิกห้ามล็อกได้ นับ `ห้ามล็อค X/10 ส่วน`
  - FIRE + AIM: `ctrlStep` รายงาน `gameFire: !!gameFire || !!finalFire` ทำให้ Aim โหมด `ปุ่มยิงของเกม` ล็อกเป้าตอนกด FIRE ค้างและกำลังยิงจริง; ไม่ล็อกตอนพัก/สับมีด
  - Aim ต้องผ่าน guard pin และแอปต้องอยู่ foreground (`resumed == true`)
- TURBO (toggle ในแท็บ TURBO, ไม่มีปุ่มลอยแยก):
  - **Fast reload:** clone `w.abilities` ปัจจุบัน, บวก `reloadPct` (0-90, default 80) เข้า `abilities.reloadTime` แบบ cap ที่ `0.9` และเปิด `fastReload` ให้ทุกตระกูลปืน; stack กับโบนัสไอเท็มของเกม
  - **Fast swap:** scale `switchTotal`/`switchTimer` ด้วย `ast.swK = 1 - swapPct/100` (0-90, default 85) คูณกับ `changeTimeOf(def)` ที่รวมโบนัสไอเท็มแล้ว (คูณซ้อนกับไอเท็ม)
  - **No recoil / No spread:** shadow เฉพาะ instance ของปืน (`addRecoil`/`addLook`/`recoilPitch`/`xhPrev`) ไม่แก้ prototype หรือค่าคงที่เกม; ใช้ได้ตลอดเวลา ไม่ขึ้นกับลูป FIRE
- แท็บ `ช่วยเหลือ / ASSIST`:
  - FIRE + TRIG + `ปืนที่ใช้สับ` (หลัก/รอง) + `ดีเลย์รอให้ยิงซ้ำ` (-2000..2000 ms, step 1 ms; ค่าติดลบ = จ่อ fire ไว้ก่อน/เร็วสุด) + toggle เปิด/ปิดปุ่ม
  - FIRE macro: กดค้าง FIRE → ยิง → เรียกปุ่ม `สับมีด 3 → 1` ของเกมผ่าน `inp.touch.sequenceKeys(-104, ["Digit3", "Digit1"])` (ปืนรองใช้ `Digit2`) → รอเกมกลับปืนหลัก → รอดีเลย์ → ยิงซ้ำ; `CTRL_MS = 20` (ตอนเปิดแค่ TURBO จะวนช้าลงเป็น 90 ms); fallback manual ถ้าไม่มี touch sequence
- UI:
  - แท็บซ้าย: `ESP`, `AIM`, `TURBO`, `ช่วยเหลือ` (`ASSIST`), `DISPLAY`, `ปุ่ม` (`BUTTONS`), `ข้อมูล` (`INFO`)
  - แผงเมนูสูงสุด 420 x 380 dp, ลากย้ายได้, โปร่ง 70% เป็นค่าเริ่มต้น (ปรับได้ 40-100%)
  - สไลเดอร์ทั้งหมด step 1 (Smooth, FOV, Lead, Track, Opacity, TURBO %, ดีเลย์, ขนาด/ความโปร่งใส, แผงเมนู)
  - ปุ่ม AIM/FIRE/TRIG ตั้งขนาด/ความโปร่งใส/ตำแหน่งแยกกันได้; ปุ่ม AIM ไม่เลื่อนตอนกดค้าง ย้ายได้เฉพาะโหมดจัดตำแหน่ง
  - สลับภาษา `EN`/`ไทย`, ปุ่ม `ปิดเกม` สีแดงถามยืนยัน, ปุ่ม Back ในเกมปิดเกมทันที; ไม่มีปุ่ม clear cache/UNBAN ในเมนูเกม

## สิ่งที่ยังไม่ได้ทำ / ยังไม่ได้ทดสอบ

- ยังไม่ได้ทดสอบ v0.3.5 บนมือถือ Android จริงหรือ BlueStacks (ผู้ใช้แจ้งให้หยุดทดสอบบนเครื่องและจะเทสเอง); v0.3.2 ได้รับแจ้งจากลูกค้าว่าเปิดใช้งานบนเครื่องจริง Android 15/17 ได้แล้ว
- ยังไม่ได้ทดสอบสดในแมตช์จริง: ผลของ performance optimization ต่อความลื่น/อาการกระตุก, การถอด `bg.dat` ผ่าน `pb_boot` บน GeckoView, FIRE→AIM ล็อกเป้าระหว่างยิง, ดีเลย์จริง, การ patch guard, ชื่อ/ไอคอนบน launcher
- ที่ทดสอบผ่านแล้วเป็น static/synthetic: `node --check` (source + obfuscated), `test_ctrl.js`, `test_fire_aim.js`, `test_probe.js`, `test_aim.js`, `test_occlusion.js`, test cache reuse, test adaptive scheduler/poll pause (mock), `lintVitalRelease`, `aapt2 dump badging`, `apksigner verify`, `zipalign -c -P 16`, ตรวจ `bg.dat` hash ใน APK ตรง asset
- ยังไม่มี aim key bind, NEVER LOCK สำหรับโหมดกระดูกเจาะจง (แผนภาพแสดงเฉพาะ Auto), OTA หรือ plugin
- Aim/FIRE/TRIG/TURBO เป็นฟีเจอร์เชิงรุก เสี่ยงถูกตรวจ/แบนสูงกว่า ESP อ่านอย่างเดียว และไม่มีการรับประกันว่าไม่โดนแบน

## ไฟล์บิลด์ (v0.3.5)

- มือถือ ARM (`arm64-v8a`, `armeabi-v7a`):
  - `dist\PBStealthGecko-v0.3.5.apk`
  - `versionCode 38`, `versionName 0.3.5`, 169,383,995 bytes
  - SHA-256: `3877da84ee462f6e2da01a1960c030d3b0d1dde976c376ed4db6902ce50bc103`
  - สำเนาอยู่ที่ `C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko-v0.3.5.apk`
- อีมู universal 3 ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64`):
  - `dist\PBStealthGecko-v0.3.5-emu.apk`
  - `versionCode 39`, `versionName 0.3.5-emu`, 251,976,814 bytes
  - SHA-256: `3212994c893fda75ab225e0529829c94901a837a1cbdbe8d96306a12af0dce7e`
  - สำเนาอยู่ที่ `C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko-v0.3.5-emu.apk`
  - สำหรับ BlueStacks 5 / อีมู x86_64 เท่านั้น; ห้ามส่งให้ลูกค้ามือถือ; GeckoView 162 ไม่มี lib x86 32-bit
- บิลด์ก่อนหน้า (v0.3.4):
  - `dist\PBStealthGecko-v0.3.4.apk`, `versionCode 36`, 169,482,299 bytes, SHA-256: `ea74c61197535d15ff7b83a3855cc03bf2036b150f5d12d747e56d77f214db0e`
- บิลด์ก่อนหน้า (v0.3.3 — obfuscate JS + R8 hardening):
  - `dist\PBStealthGecko-v0.3.3.apk`, `versionCode 34`, 169,363,444 bytes, SHA-256: `1b5f6238a63b4ce6472d844a37390fe5a0d23fa9abac27d7d2ad2d7dae772e0f`
- บิลด์ก่อนหน้า (v0.3.2 — แก้ Android 15/17 startup crash, ลูกค้าเปิดได้แล้ว):
  - `dist\PBStealthGecko-v0.3.2.apk`, `versionCode 32`, 169,310,196 bytes, SHA-256: `7031d618adb78bc9e0ab27b56cc5548476e09d1bde4f3dbe856555db76aed480`
- บิลด์ก่อนหน้า (v0.3.1-emu):
  - `dist\PBStealthGecko-v0.3.1-emu.apk`, `versionCode 31`, SHA-256: `e1bb7ec4df43900d3efbce6b6ddab5c57bc34b781d391fb398a5ad8af500408d`
- สำเนาทั้งสองอยู่ที่ `C:\Users\YoruDekD\Documents\PB-old-checkpoint1\`
- เซ็นด้วย release keystore แบบ v2+v3 ผ่าน `apksigner verify`; ติดตั้งทับ v0.3.4 ได้; เครื่องที่เคยลง v0.3.0 หรือเก่ากว่า (debug signing) ต้องถอนก่อน
- ไฟล์ `dist/`, `app/build/`, `.gradle/`, `keystore.properties`, `local.properties`, `release.keystore` ไม่อยู่ใน git; source อยู่ที่ commit `0123374` บน `origin/ios-v1.4.0-test`

## Build

ต้องใช้ JDK 21, Android SDK Platform 37.2, Android Gradle Plugin 9.2.0 และ Gradle 9.4.1 รันคำสั่งจากโฟลเดอร์ `PBStealthGecko`

### บิลด์มือถือ (ARM เท่านั้น)

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot'
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko
node scripts\pack-ext.mjs
& "$env:TEMP\gradle-9.4.1\gradle-9.4.1\bin\gradle.bat" assembleRelease
```

`node scripts\pack-ext.mjs` จะ obfuscate `src-readable/background.js` (cache ที่ `build/ext-obf/`) แล้วเข้ารหัสเป็น `app\src\main\assets\pbgecko_ext\bg.dat` พร้อมคัดลอก `content.js` ที่ obfuscate แล้ว; loader `assets\pbgecko_ext\background.js` และ `manifest.json` ไม่ถูกเขียนทับ

### บิลด์ทดสอบ universal (3 ABI: ARM + x86_64)

```powershell
& "$env:TEMP\gradle-9.4.1\gradle-9.4.1\bin\gradle.bat" assembleRelease -PuniversalTest
```

### เซ็นด้วย release keystore

อ่านค่าจาก `keystore.properties` โดยไม่พิมพ์รหัสผ่านลงเอกสารหรือ commit:

```powershell
$proj = 'C:\Users\YoruDekD\Documents\PB-old-checkpoint1\PBStealthGecko'
$props = @{}
Get-Content (Join-Path $proj 'keystore.properties') | ForEach-Object {
  $kv = $_ -split '=', 2
  if ($kv.Count -eq 2) { $props[$kv[0].Trim()] = $kv[1].Trim() }
}
$ks = $props['storeFile']
if (-not [System.IO.Path]::IsPathRooted($ks)) { $ks = Join-Path $proj $ks }
& "$env:LOCALAPPDATA\Android\Sdk\build-tools\35.0.0\apksigner.bat" sign `
  --ks $ks --ks-pass "pass:$($props['storePassword'])" --key-pass "pass:$($props['keyPassword'])" `
  --ks-key-alias $props['keyAlias'] `
  --out (Join-Path $proj 'dist\PBStealthGecko-v0.3.5.apk') `
  (Join-Path $proj 'app\build\outputs\apk\release\app-release-unsigned.apk')
```

เปลี่ยนชื่อ `--out` เป็น `PBStealthGecko-v0.3.5-emu.apk` สำหรับบิลด์ universal และตรวจด้วย `apksigner verify --verbose`

## อัปเดต guard pin

1. ตรวจ guard ใหม่ก่อน (ห้ามเดา)
2. อัปเดต signed policy ฝั่งเซิร์ฟเวอร์เป็นหลัก; ถ้าต้อง hardcode ให้แก้ `GuardPolicyClient.DEFAULT_FILE`/`DEFAULT_SHA` และ `GUARD_FILE`/`GUARD_SHA256` ใน `src-readable/background.js`
3. รัน `node scripts\pack-ext.mjs` เพื่อ obfuscate `src-readable/background.js` ใหม่แล้วเข้ารหัสเป็น `app/src/main/assets/pbgecko_ext/bg.dat` (loader/manifest คงเดิม)
4. ตรวจว่า top-level edits ไม่ตกในฟังก์ชันที่อยู่ใน `pb.attest` แล้ว rebuild + ทดสอบบนบัญชี/อุปกรณ์แยก

ถ้าไม่แก้ pin/policy แอปจะไม่แก้ guard ใหม่ และ ESP/Aim จะรอโดยไม่แก้ guard

## ประวัติ v0.3.4 (2026-12-21)

- แพ็ก JS หลัก: obfuscated `background.js` (RC4 string array + hex identifiers + control-flow flattening) → AES-256-GCM เป็น `assets/pbgecko_ext/bg.dat` (magic `PBVAULT1` + IV 12 bytes + ciphertext + tag 16 bytes; random IV ต่อบิลด์)
- `AssetVault.java` ถอดใน memory เมื่อ loader `assets/pbgecko_ext/background.js` ส่ง `pb_boot` ผ่าน native port `pbgecko`; ตัวจริงค่อยเปิด native port ใหม่และได้ config push ตามปกติ
- `manifest.json` เพิ่ม CSP `script-src 'self' 'unsafe-eval'; object-src 'self';` สำหรับ loader eval เท่านั้น; `content.js` ยัง obfuscate แยกและไม่มี logic สำคัญ
- `MainActivity.handleNativeMessage` ตอบ `pb_boot`; bump `versionCode` เป็น 36 (ARM) / 37 (universal), `versionName`/label `0.3.4`
- ตรวจแล้ว: `lintRelease` ผ่าน 0 error, build Release ARM, release sign v2+v3 ผ่าน, `zipalign -c -P 16` ผ่าน, `aapt2` label/version/ABI ถูกต้อง; `bg.dat` ใน APK hash ตรงกับต้นฉบับ; ทดสอบ decrypt ด้วย Java AES/GCM แล้วได้ plaintext hash `534196fb66e9592ab51589fc21a370c81e5e76b2a649a2455ee07d7911b65c48`; ทดสอบ loader eval ด้วย Node mock ผ่าน (background ลงทะเบียน `runtime.onMessage` และเปิด port ที่สอง)
- ข้อจำกัด: เป็น encryption-at-rest + obfuscation ไม่ใช่ commercial packer; key material และ DEX ยังอยู่ฝั่ง client (reverse DEX/ถอดที่ runtime ได้ถ้าพยายามพอ) และยังไม่ได้ทดสอบสดบนมือถือ Android 15/17 หรือ BlueStacks หลัง v0.3.4

## ประวัติ v0.3.1 (2026-12-21, build 9)

- อัป GeckoView `140.0.20250707120347` → `162.0.20261214154921` เพื่อรองรับ Android 16/17: รวม 16KB page (v144+), Android 17 MessageQueue fix (v151+) และ local network access handling (v155+)
- `minSdk 26` (GeckoView 162 กำหนด), `compileSdk 37.2`, AGP `9.2.0`, Gradle `9.4.1`; ลด ABI ของอีมูเป็น `arm64-v8a`, `armeabi-v7a`, `x86_64` เพราะ GeckoView 162 ไม่มี x86 32-bit
- ตรวจ lib ใน APK: `arm64-v8a` 15 ตัว และ `armeabi-v7a` 15 ตัว ตรงกับ AAR ของ GeckoView 162; `libxul.so` arm64 156,136,328 bytes / armv7 119,219,616 bytes; arm64 ELF PT_LOAD align `0x4000` ครบทุกตัว
- `lintRelease` ผ่าน 0 error; build Release + sign v2+v3, `aapt2`, `apksigner verify`, `zipalign -c -P 16` ผ่าน
- ยังไม่ได้ทดสอบสดบนมือถือ Android 17+; สาเหตุเด้งของ build 8 ยังไม่ยืนยันด้วย logcat แต่ GeckoView 140 เก่ากว่าจุดที่ Mozilla แก้ Android 17

## ประวัติ v0.3.1 (2026-12-21, build 8)

- เลื่อน `runtime = ensureRuntime()` ออกจาก `onCreate` ไปตอนกดเข้าสู่เกมหลังคีย์ผ่าน (`applyLicenseSuccess`) และครอบ try/catch; ถ้า Gecko init ล้มเหลวจะแสดงหน้า crash report แทนการเด้งออก
- เพิ่ม `Thread.setDefaultUncaughtExceptionHandler` บันทึก crash ลง `pbgecko_crash` และแสดงหน้า crash report พร้อม device/Android/ABI/stack trace ในรอบถัดไป; ครอบ startup ใน `onCreate`
- ครอบ `EspSettings.load` และ `GuardPolicyClient.loadCached` ด้วย try/catch กัน prefs เก่าหรือข้อมูลเพี้ยนทำให้เด้ง
- `gradle --offline lintRelease` ผ่าน 0 error, build Release + sign v2+v3, `aapt2`, `apksigner`, `zipalign -P 16` ผ่าน

## ประวัติ v0.3.1 (2026-12-21, build 7)

- แก้ launch crash บน Android 7.0/7.1 (API 24/25): guard `View.setImportantForAutofill` ด้วย `Build.VERSION.SDK_INT >= 26` ในหน้าใส่คีย์ และเปลี่ยน `GuardPolicy.java` จาก `java.util.Base64` เป็น `android.util.Base64`
- เพิ่ม `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` ให้ lint ผ่าน (GeckoView/ExoPlayer อ้างถึง notification)
- Bump `versionCode` เป็น 26 (ARM) / 27 (universal) เพื่อให้ติดตั้งทับ build 6 ได้; `versionName` และ launcher label คงเดิม
- ตรวจแล้ว: `gradle --offline lintRelease` ผ่าน 0 error, build Release + sign v2+v3 ผ่าน, `aapt2 dump badging`, `apksigner verify`, `zipalign -c -P 16` ผ่าน, DEX ไม่มี `Ljava/util/Base64;`

## ประวัติ v0.3.1 (2026-12-21, build 6)

- ชื่อแอป (launcher label): `YORUR5R5 PBMTH-v0.3.1 (MOBILE)` + ไอคอนแอป `@mipmap/ic_launcher` (adaptive icon ใช้ `gamepanel_logo` เป็นโลโก้, มี legacy PNG ครบทุกความหนาแน่น)
- FIRE + AIM: `ctrlStep` รายงาน `gameFire` เป็นจริงเมื่อ `finalFire` (ปุ่ม FIRE สั่งยิง) ด้วย จึงทำให้ Aim โหมด `ปุ่มยิงของเกม` ล็อกเป้าตอนกดปุ่ม FIRE ค้างและกำลังยิงจริง (ไม่ล็อกตอนพัก/สับมีด)
- หน้าใส่คีย์: หัวเรื่อง `YORUR5R5 PBMTH-v0.3.1 (MOBILE)`, คำบรรยาย `ShootingPoint MOBILE`, ซ่อนข้อมูล license server, บังคับใส่คีย์ใหม่ทุกครั้งที่เปิดแอป
- AIM: dropdown เลือก `ปุ่มยิงของเกม (ค่าเริ่มต้น)` หรือ `ปุ่ม AIM กดค้าง`
- แท็บ `ช่วยเหลือ / ASSIST`: FIRE + TRIG + `ปืนที่ใช้สับ` + `ดีเลย์รอให้ยิงซ้ำ` (-2000..2000 ms, step 1 ms) + toggle เปิด/ปิดปุ่ม
- FIRE macro: กดค้าง FIRE → ยิง → เรียกปุ่ม `สับมีด 3 → 1` ของเกมผ่าน `inp.touch.sequenceKeys(-104, ["Digit3", "Digit1"])` (ปืนรองใช้ `Digit2`) → รอเกมกลับปืนหลัก → รอดีเลย์ → ยิงซ้ำ; `CTRL_MS` 20 ms; fallback manual ถ้าไม่มี touch sequence
- TURBO: แก้บั๊ก fast weapon swap — เดิมเก็บ `swK` ผิด stash (`wst`) แต่ getter อ่าน `ast.swK` ทำให้ตัวคูณเป็น 1 ตลอด; ตอนนี้เก็บ `ast.swK` แล้ว scale `switchTotal`/`switchTimer` จริงทุกครั้งที่สลับอาวุธ, toggle ทำงานตลอดเวลา ไม่เกี่ยวกับลูป FIRE, เอาปุ่มลอย TURBO ออก
- สไลเดอร์ทั้งหมดปรับละเอียด step 1 (ขนาด/ความโปร่งใส/Opacity/FOV px/Lead/Track/TURBO %/ดีเลย์/แผงเมนู)
- ปุ่ม: AIM/FIRE/TRIG ตั้งค่าขนาด/ความโปร่งใส/ตำแหน่งแยกกันได้ในแท็บปุ่มและโหมดจัดตำแหน่ง
- ESP: ลบ `เฉพาะที่อยู่ในจอ`/`แสดงเฉพาะในจอ`; poll 25 ms + self-scheduling + proj optimize + gated matrix update; DISPLAY แยก toggle สถานะ Guard
- ตรวจแล้ว: build Release ผ่านทั้งสอง ABI, `node --check` + bun minify ผ่าน, `test_ctrl` / `test_fire_aim` / `test_probe` ผ่าน, `aapt dump badging` ยืนยัน label/versionCode/ABI, ตรวจ `background.js` ภายใน APK มี `!!gameFire||!!finalFire`, `apksigner verify` ผ่าน v2+v3
- ยังไม่ได้ทดสอบบน BlueStacks/มือถือ (ผู้ใช้แจ้งให้หยุดทดสอบบนเครื่องและจะเทสเอง); ยังไม่ได้ทดสอบสดในแมตช์จริง

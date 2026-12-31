# Plan: Zero-Payload Remote Asset Delivery (License-Gated per Platform)

## เป้าหมาย
ย้ายไฟล์ payload / runtime JS (`bg.dat`, `gecko_runtime.js`, `webview.bin`, `content.js`, `manifest.json`) ออกจากตัว APK / IPA ทั้งหมด ไปเก็บบนระบบ License Server (`C:\Users\YoruDekD\Documents\discoard\license-server\live-download`) แยกตามแพลตฟอร์ม (`android`, `ios`, `pc`) โดยจะส่งให้เครื่องลูกค้าเฉพาะเมื่อ **License Key + HWID + แพลตฟอร์ม + วันหมดอายุ** ผ่านการตรวจสอบบนเซิร์ฟเวอร์เท่านั้น เพื่อป้องกันการแตกไฟล์ APK/IPA ขโมยซอร์สโค้ด

---

## 1. สถาปัตยกรรมระบบ (Zero-Payload Binary)

### ฝั่ง Binary (APK / IPA ที่แจกลูกค้า)
- **ไม่มี** `bg.dat`, `gecko_runtime.js`, `webview.bin`, `content.js` ฝังอยู่ในแอปเลย (แตกไฟล์ออกมาก็เห็นแค่ shell UI + License client + public key)
- แอปมีหน้าที่แค่:
  1. แสดงหน้าใส่ License Key
  2. ส่ง `POST /api/v1/activate` (key + hwid + platform + app_version)
  3. ถ้าผ่าน → เซิร์ฟเวอร์คืน `session_token` (อายุสั้น 60 วินาที, single-use) + `asset_key` (AES-256-GCM key เฉพาะรอบ) + `payload_sha256`
  4. แอปเรียก `GET /api/v1/payload?platform=android|ios|pc&v=<version>` พร้อม `Authorization: Bearer <session_token>` + `X-HWID`
  5. ถอดรหัส AES-256-GCM ใน RAM (หรือไฟล์ชั่วคราวใน `cacheDir` เฉพาะ Android GeckoView แล้วลบ/เขียนทับทันทีเมื่อปิดแอป) และตรวจ `SHA-256` + ลายเซ็น Ed25519 ก่อนรัน

### ฝั่ง Server (`discoard` Cloudflare Worker)
- **Storage:** เก็บไฟล์ payload ที่เข้ารหัสแล้วแยกตามแพลตฟอร์มใน **Cloudflare R2** (หรือ KV / D1 blob ถ้าขนาด < 25MB — `bg.dat` ~83KB, `gecko_runtime.js` ~90KB สามารถเก็บใน **KV** หรือ **R2** ได้สบายและเร็วมาก)
  - `payload/android/latest.enc` (bundle: `manifest.json` + `content.js` + `bg.dat` เข้ารหัส AES-256-GCM)
  - `payload/ios/latest.enc` (`gecko_runtime.js` เข้ารหัส AES-256-GCM)
  - `payload/pc/latest.enc` (สำหรับ PC ในอนาคต)
- **Strict License Gate (ไม่ผ่าน = 403 ทันที, ไม่ส่งข้อมูลแม้แต่ byte เดียว):**
  - ตรวจ `key` มีอยู่จริง, ไม่ถูก revoke/ban, ไม่หมดอายุ
  - ตรวจ `hwid` ตรงกับที่ผูกไว้ (หรือผูกครั้งแรกตามกฎ `key-hwid-lock`)
  - ตรวจ `platform` ตรงกับสิทธิ์ของคีย์ (`schema.platform.sql` / `schema.game-platforms.sql`)
  - ตรวจ `session_token` (HMAC-SHA256 + timestamp + nonce กัน replay, ใช้ได้ครั้งเดียวใน 60 วิ)
  - Rate limit ตาม IP + Key (กัน brute-force / scraping) และ log ทุกการโหลดลง D1 (`download_events`)

---

## 2. แผนการเปลี่ยนแปลงแยกตามโปรเจกต์

### A. Server (`C:\Users\YoruDekD\Documents\discoard`)
1. **`license-server/live-download/wrangler.toml`**
   - เพิ่ม binding `PAYLOAD_KV` (หรือ `PAYLOAD_R2`) สำหรับเก็บไฟล์ payload แยกแพลตฟอร์ม
2. **`license-server/live-download/worker.js`**
   - อัปเดต `POST /api/v1/activate` (หรือ `/api/v1/verify`): ออก `payload_token` (อายุ 60 วิ, ผูก `key + hwid + platform`), `payload_version`, `payload_sha256`
   - เพิ่ม `GET /api/v1/payload`:
     - บังคับตรวจ `payload_token` + `key` + `hwid` + `platform` + `not expired` + `not banned`
     - ถ้าไม่ผ่าน → คืน `403 Forbidden` (ไม่ส่งไฟล์เด็ดขาด)
     - ถ้าผ่าน → อ่านไฟล์จาก `PAYLOAD_KV` / `PAYLOAD_R2` ตาม `platform` (`android` / `ios` / `pc`) แล้วสตรีมกลับ (เข้ารหัสด้วย key ที่ผูกกับ session หรือ `assetKeyB64` ที่มีอยู่แล้ว)
   - เพิ่ม Admin endpoint `POST /api/admin/payload/upload` (เฉพาะ Admin auth) เพื่ออัปโหลด/อัปเดตไฟล์ payload แต่ละแพลตฟอร์มได้โดยไม่ต้องแก้โค้ด Worker
3. **สคริปต์อัปโหลด (`scripts/publish-payload.mjs`)**
   - รันคำสั่งเดียวเพื่อแพ็ค + เข้ารหัส + อัปโหลด `android` (`bg.dat` + `content.js`) และ `ios` (`gecko_runtime.js`) ขึ้นเซิร์ฟเวอร์ `discoard` พร้อมอัปเดต `sha256` อัตโนมัติ

### B. Android (`PBStealthGecko`)
1. **ลบไฟล์ที่ฝังออก:** ลบ `app/src/main/assets/pbgecko_ext/bg.dat` (และ `content.js`) ออกจาก APK assets
2. **`LicenseClient.java` / `AssetVault.java`:**
   - หลัง `activate` ผ่าน ให้เรียก `GET /api/v1/payload?platform=android` ด้วย `payload_token`
   - ตรวจ `SHA-256` + ถอดรหัสด้วย `assetKey` → เขียนลงโฟลเดอร์ส่วนตัวของแอป (`getFilesDir()/ext_runtime/` โหมด `MODE_PRIVATE`) แล้วสั่ง GeckoView โหลด extension จาก `file://...` (หรือลบโฟลเดอร์นี้ทิ้งทันทีใน `onDestroy` / เมื่อคีย์หมดอายุ)
   - ถ้าโหลดไม่ผ่านหรือคีย์ไม่ถูก → ไม่เข้าเกมและไม่สร้างไฟล์ใดๆ

### C. iOS (`PBStealthIOS`)
1. **ลบไฟล์ที่ฝังออก:** ลบ `Resources/gecko_runtime.js` และ `Resources/webview.bin` ออกจาก IPA bundle (ปรับ `codemagic.yaml` ไม่ให้เช็คไฟล์ `gecko_runtime.js` ใน repo)
2. **`License.swift` / `GameViewController.swift`:**
   - หลัง `License.activate` ผ่าน → เรียก `GET /api/v1/payload?platform=ios` ด้วย `payload_token`
   - ตรวจ `SHA-256` → ถอดรหัสด้วย `WebviewCrypto.decrypt` **ใน RAM ล้วนๆ** (ไม่ต้องเขียนลงดิสก์เลย!)
   - ส่งสตริง JS ที่ถอดรหัสแล้วเข้า `WKUserScript` โดยตรงใน `buildGame()`
   - เมื่อปิดแอปหรือคีย์หลุด → สตริงหายไปจาก RAM ทันที ไม่มีไฟล์ตกค้างบนเครื่อง

---

## 3. ข้อดีด้านความปลอดภัย
- **แตก APK / IPA ไปก็ว่างเปล่า:** ไม่มีโค้ด ESP / Aimbot / Turbo / Guard patcher อยู่ในไฟล์ติดตั้ง
- **อัปเดตฟีเจอร์ / แก้บั๊ก / แก้ Guard ได้ทันที (OTA):** อัปโหลด payload ใหม่ขึ้นเซิร์ฟเวอร์ครั้งเดียว ลูกค้าเข้าเกมรอบหน้าได้ของใหม่ทันทีโดยไม่ต้องโหลด APK/IPA ใหม่
- **แยกสิทธิ์ตามแพลตฟอร์มชัดเจน:** คีย์ Android โหลดของ iOS ไม่ได้, คีย์หมดอายุ/โดนแบนโหลดไม่ได้เด็ดขาด
- **ฝั่ง iOS ไม่เขียนไฟล์ลงดิสก์เลย (RAM-only):** ถอดรหัสและฉีดเข้า `WKWebView` จากหน่วยความจำโดยตรง

---

## 4. ลำดับการลงมือทำ (หลังอนุมัติ)
1. เพิ่ม KV/R2 binding + route `/api/v1/payload` + `/api/admin/payload/upload` ใน `discoard/license-server/live-download/worker.js` และ deploy
2. เขียนสคริปต์ `publish-payload.mjs` แพ็ค, obfuscate, เข้ารหัส และอัปโหลด payload `android` และ `ios` ขึ้นเซิร์ฟเวอร์
3. อัปเดต `PBStealthIOS` ให้โหลด `gecko_runtime.js` จากเซิร์ฟเวอร์เข้า RAM-only (พร้อม ECDH + TLS Pinning) แล้วลบไฟล์ออกจาก `Resources/`
4. อัปเดต `PBStealthGecko` ให้โหลด `pbgecko_ext` แบบเข้ารหัสจากเซิร์ฟเวอร์หลังผ่านคีย์ แล้วลบ `bg.dat` ออกจาก `assets/`
5. ทดสอบทั้งเคสคีย์ถูก (โหลดผ่าน + ฟีเจอร์ติดครบ) และคีย์ผิด/หมดอายุ/ผิดแพลตฟอร์ม/replay token (ต้องได้ `403` และไม่มีไฟล์ลงเครื่อง)

---

## 5. ผลการรีเสิร์ชและตรวจช่องโหว่ของ Plan (OWASP MASVS / Anti-Extraction Audit)

จากการเทียบแผนเดิมกับมาตรฐาน **OWASP MASVS (`MASVS-NETWORK`, `MASVS-RESILIENCE`)** และแนวทางป้องกันการดึงซอร์สจาก `WKWebView` / `GeckoView` พบ **6 ช่องโหว่** ที่ต้องอุดเพิ่มในแผนนี้:

| # | ช่องโหว่ที่พบในแผนเดิม | วิธีที่คนแคร็กใช้ | มาตรการอุดช่องโหว่ที่เพิ่มเข้าแผน |
|---|---|---|---|
| **1** | **MITM ดักจับ HTTPS** (Burp / Charles / HTTP Toolkit) | ลง Root CA ปลอมแล้วดัก response จาก `/api/v1/payload` | 1) ทำ **Public Key (SPKI) Pinning** บน iOS (`URLSessionDelegate`) และ Android (`network_security_config` / `TrustManager`)<br>2) **E2E ECDH Envelope Encryption:** แอปสร้าง keypair ชั่วคราว (X25519/P-256) ส่ง public key ไปตอน `/activate` → เซิร์ฟเวอร์เข้ารหัส payload ด้วย shared secret เฉพาะรอบ (ต่อให้ทะลุ TLS ได้ ข้อมูลก็ยังเป็น ciphertext อ่านไม่ออก) |
| **2** | **ฝั่ง iOS ยังไม่ได้ Obfuscate** (`gecko_runtime.js` เป็น plaintext) | ใช้ Frida hook `WKUserScript` / `evaluateJavaScript` หรือ dump RAM (`fridump`) | รัน `javascript-obfuscator` (RC4 string-array + control-flow flattening) กับ **ทั้ง iOS และ Android** ก่อนเข้ารหัสขึ้นเซิร์ฟเวอร์ |
| **3** | **Android เขียนไฟล์ลงดิสก์** (`getFilesDir()/ext_runtime/`) | เครื่อง Root ก๊อปไฟล์ออกจากโฟลเดอร์แอปตอนเกมเปิด | เก็บ `bg.dat` แบบ **เข้ารหัสไว้บนดิสก์ตลอด** ถอดรหัสเฉพาะใน RAM ผ่านคีย์ชั่วคราวที่ส่งทาง native port และลบโฟลเดอร์ทิ้งทันทีเมื่อปิดแอป |
| **4** | **ลูกค้ารายจริงซื้อคีย์แล้วเอาไป Dump แจก** | ซื้อคีย์แท้ 1 คีย์เพื่อผ่าน License Gate แล้ว dump โค้ด | **Per-Key Forensic Watermark:** ฝั่ง Worker แทรกลายน้ำ (`key_id` + `hwid_hash` แบบเข้ารหัส) ลงใน payload ก่อนส่งกลับ หากมีโค้ดหลุดจะรู้ทันทีว่าหลุดจากคีย์ไหนเพื่อแบนถาวร |
| **5** | **Frida / Debugger / Repackaging** | แก้ไบนารีข้ามเช็คคีย์ หรือเกาะ Frida ดักฟังก์ชันถอดรหัส | ตรวจ **App Integrity** ก่อนขอ payload: Android เช็ค Signing Cert SHA-256 + `Debug.isDebuggerConnected()` + พอร์ต Frida (`27042`); iOS ใช้ `Integrity.ok()` + `P_TRACED` + ตรวจ `FridaGadget` |
| **6** | **Token Replay / Brute-Force Scraping** | ยิง `/api/v1/payload` ซ้ำด้วย token เดิมหรือสุ่มคีย์ | บังคับ **Single-Use Nonce (`jti`)** อายุสั้น 30–60 วิ (ใช้แล้ว mark หมดอายุทันทีใน KV/D1) + Rate Limit ต่อ IP/Key + ล็อกคีย์อัตโนมัติถ้าโหลดถี่ผิดปกติ |

> **ข้อจำกัดตามหลักความจริง (Client-Side Reality):** โค้ด JS ที่ต้องรันในเครื่องลูกค้าไม่สามารถกันการ dump RAM ได้ 100% บนเครื่องที่ Root/Jailbreak เต็มรูปแบบ แต่การซ้อน 6 ชั้นนี้ (**Zero-Payload Binary + E2E ECDH + TLS Pinning + Heavy Obfuscation + RAM-Only + Forensic Watermark**) จะทำให้การแคร็ก/ขโมยซอร์สยากมากจนไม่คุ้มทำ และตามจับต้นตอได้ทันทีครับ


# SOFTWARE ARCHITECTURE V2 — PRODUCTION READY

> **บทบาทผู้วิเคราะห์:** Senior Software Architect & QA Engineer  
> **เอกสารต้นทางที่วิเคราะห์:** `docs/zero-payload-plan.canvas` (V1)  
> **วันที่จัดทำ:** 2026-12-23  
> **ขอบเขต:** แพลตฟอร์ม Android, iOS, PC และระบบ License / Release Management ส่วนกลาง (`discoard` Cloudflare Worker)

---

## 1. Architecture Review (วิเคราะห์สถาปัตยกรรมเดิมจาก V1)

### ข้อดีของระบบเดิม (`zero-payload-plan.canvas`)
1. **แยกศูนย์กลางการยืนยันสิทธิ์ (Centralized License Gate):** ใช้ Cloudflare Worker ตรวจสอบสิทธิ์และแยกสิทธิ์ตามแพลตฟอร์ม (`android`, `ios`, `pc`) ทำให้บริหารจัดการการเปิด/ปิดสิทธิ์และวันหมดอายุจากจุดเดียวได้
2. **ลดขนาดและการพึ่งพาไฟล์ในตัวติดตั้ง:** แยก configuration / runtime module ออกจากตัวติดตั้งหลัก ช่วยให้สามารถอัปเดตเฉพาะส่วนที่จำเป็นได้เร็วกว่าการออกบิลด์ใหม่ทั้งแอป
3. **มีโครงสร้าง Audit Log พื้นฐาน:** มีการบันทึกเหตุการณ์ลง D1 (`download_events`) ช่วยตรวจสอบย้อนหลังได้เมื่อเกิดปัญหา

### ข้อเสียและจุดเสี่ยงของระบบเดิม (V1)
1. **Single Point of Failure & Bottleneck ที่ D1/KV:** การใช้ Single-Use Nonce (`jti`) เขียนลง D1/KV ทุกครั้งที่โหลดพร้อมกับแทรก Watermark/เข้ารหัสใหม่ทุกคำขอ (Per-Request Dynamic Crypto) จะกิน CPU Time ของ Cloudflare Worker สูงมากเมื่อมีผู้ใช้พร้อมกันจำนวนมาก (เสี่ยงชน Worker CPU limit และ D1 write contention)
2. **ความเสี่ยงด้านนโยบายแพลตฟอร์ม (App Store / Play Store Compliance):** การดาวน์โหลดโค้ดที่รันได้ (Executable Code) จากภายนอกเพื่อเปลี่ยนพฤติกรรมหลักของแอปโดยไม่ผ่านระบบรีวิว ขัดต่อข้อกำหนดของ Apple App Store (Guideline 2.5.2) และ Google Play (Device and Network Abuse) รวมถึงกลไกซ่อนโค้ดหรือหลบเลี่ยงการตรวจจับของแพลตฟอร์มจะทำให้แอปถูกปฏิเสธหรือถอดถอน
3. **ขาดระบบ Versioning & Rollback ที่ชัดเจน:** V1 อ้างอิงแค่ `latest.enc` ตัวเดียว ไม่มี Semantic Versioning, Manifest ที่ลงลายเซ็น, หรือกลไก Rollback อัตโนมัติเมื่อเวอร์ชันใหม่เกิด Crash
4. **ขาดแผนรับมือความล้มเหลว (Resilience & Offline/Degraded Mode):** ไม่มี Circuit Breaker, Retry with Exponential Backoff, หรือ Last-Known-Good (LKG) Fallback หากเครือข่ายผู้ใช้สะดุดหรือ Edge มีปัญหา แอปจะเข้าใช้งานไม่ได้ทันที
5. **Memory Lifecycle ไม่ชัดเจน:** การเก็บ/ถอดรหัสสตริงขนาดใหญ่ใน RAM โดยไม่คุม lifecycle อาจทำให้เกิด Memory Spike หรือ Memory Leak บนอุปกรณ์ RAM ต่ำ (เช่น Android 3–4GB หรือ iOS WebContent process limit)

---

## 2. สถาปัตยกรรมใหม่ (Architecture V2 — Production Ready)

V2 ปรับแนวคิดจาก *"Dynamic Per-Request Obfuscated Code Push"* เป็น **"Signed Immutable Release + Edge-Cached Content Delivery + Transparent License Entitlement"** ที่โปร่งใส ตรวจสอบได้ รองรับทราฟฟิกสูง และเคารพข้อกำหนดของทุกแพลตฟอร์ม

```mermaid
flowchart LR
    subgraph Clients["Clients (Android / iOS / PC)"]
        AND["Android App\n(Kotlin/Java + Native UI)"]
        IOS["iOS App\n(Swift/UIKit)"]
        PC["PC App\n(.NET / Desktop)"]
    end

    subgraph Edge["Cloudflare Edge (Global CDN + Worker)"]
        WAF["WAF + Rate Limiter\n(Per IP / Per Key)"]
        API["License & Entitlement API\n(Cloudflare Worker)"]
        CDN["Signed Immutable Bundle CDN\n(Cloudflare R2 + Edge Cache)"]
    end

    subgraph Data["Data & Observability"]
        D1["Cloudflare D1\n(Licenses, Devices, Audit)"]
        KV["Cloudflare KV\n(Read-Heavy Entitlement Cache)"]
        OBS["Telemetry & Crash Logs\n(Sentry / Logpush)"]
    end

    AND & IOS & PC -->|"1. HTTPS TLS 1.3\nPOST /api/v2/auth/entitlement"| WAF
    WAF --> API
    API <--> KV
    API <--> D1
    API -->|"2. Short-lived Signed URL\n+ Release Manifest (SemVer + SHA-256)"| AND & IOS & PC
    AND & IOS & PC -->|"3. GET Immutable Asset\n(ETag / Cache-Control)"| CDN
    AND & IOS & PC -.->|"4. Crash / Health Metrics"| OBS
```

### หลักการออกแบบสำคัญของ V2
- **โปร่งใสและปฏิบัติตามนโยบายแพลตฟอร์ม:** โค้ด Executable หลักของแอปต้องคอมไพล์และส่งตรวจผ่านช่องทางมาตรฐานของแต่ละแพลตฟอร์ม ส่วนที่โหลดจากเซิร์ฟเวอร์จำกัดเฉพาะ **Configuration, Feature Flags, UI Themes/Localization, และ Data Assets** ที่ปลอดภัยและตรวจสอบได้ (หลีกเลี่ยงกลไกซ่อนโค้ดหรือหลบเลี่ยงการตรวจสอบของแพลตฟอร์ม)
- **Immutable Versioned Artifacts:** ทุก Release ถูกเก็บแบบ Immutable เช่น `/releases/{platform}/{semver}/manifest.json` พร้อม SHA-256 checksum และ Ed25519 signature แทนการใช้ `latest` ทับไฟล์เดิม

---

## 3. การวิเคราะห์เชิงลึกทั้ง 10 ด้าน

### 3.1 Performance Optimization
- **ลด Round-Trip:** รวมการตรวจ License + รับ Release Manifest + Feature Flags ไว้ใน `POST /api/v2/auth/entitlement` เพียง 1 คำขอ (ลด latency จาก 2–3 RTT เหลือ 1 RTT)
- **HTTP Caching & Delta/ETag:** ใช้ `ETag` และ `If-None-Match` สำหรับ asset/config เพื่อให้ไคลเอนต์ไม่ต้องดาวน์โหลดซ้ำถ้าเวอร์ชันไม่เปลี่ยน (ได้ `304 Not Modified`)
- **UI & Rendering Isolation:** แยกงาน Network, JSON Parsing และ State Calculation ออกจาก Main/UI Thread เสมอ เพื่อให้เฟรมเรตฝั่งไคลเอนต์คงที่ (60–90 Hz) ไม่เกิด frame drop

### 3.2 Server Scalability (รองรับผู้ใช้งานพร้อมกันจำนวนมาก)
- **แยก Read Path ออกจาก Write Path:**
  - Read-heavy (ตรวจสิทธิ์คีย์): อ่านจาก **Cloudflare KV** (TTL 60–300s) แทนการยิง D1 ทุกครั้ง
  - Write-heavy (Audit Log / Heartbeat): ส่งเข้า **Cloudflare Queues** แล้วเขียนลง D1 แบบ Batch เพื่อลด lock contention
- **Offload การส่งไฟล์ไปที่ R2 + CDN:** ใช้ Signed URL อายุสั้นจาก Worker แล้วให้ R2/CDN เป็นผู้ส่งไฟล์จริง Worker ไม่ต้องแบก bandwidth หรือเข้ารหัสไฟล์ซ้ำทุกคำขอ

### 3.3 Memory Management (ลด Crash & Memory Leak)
- **Android:** หลีกเลี่ยงการเก็บ `Context` / `Activity` ใน static reference; ใช้ `WeakReference` ใน callback; คืนทรัพยากร `Canvas`/`Bitmap` และยกเลิก `Handler`/`Timer` ทุกตัวใน `onDestroy()`
- **iOS:** ใช้ `[weak self]` ในทุก closure (`URLSession`, `Timer`, `UIAction`); ล้าง `WKUserContentController` message handlers ใน `deinit` (แก้ retain cycle ยอดนิยมของ `WKWebView`); จำกัดขนาด cache ในหน่วยความจำ
- **PC:** ใช้ `using` / `IDisposable` กับทุก Stream, HTTPClient (ใช้ `IHttpClientFactory` / singleton `HttpClient` เพื่อกัน socket exhaustion), และ GDI/D3D resources

### 3.4 License Management
- **Entitlement Token (JWT / PASETO ลงลายเซ็น Ed25519):** เซิร์ฟเวอร์ออกโทเคนอายุสั้น (เช่น 15–60 นาที) ที่ระบุ `plan`, `platform`, `expires_at`, `device_id_hash`
- **ความเป็นส่วนตัว (Privacy by Design):** ไม่เก็บข้อมูลส่วนตัวหรือ Hardware ID ดิบ ให้ใช้ **Salted One-Way Hash (SHA-256)** ของ App-Scoped Installation ID แทน เพื่อให้สอดคล้องกับนโยบายความเป็นส่วนตัวของ iOS/Android
- **Graceful Revocation:** เมื่อแอดมินระงับคีย์ ให้ลบ cache ใน KV ทันที + บังคับตรวจซ้ำเมื่อโทเคนหมดอายุ

### 3.5 Version Control & Rollback
- **Semantic Versioning (`MAJOR.MINOR.PATCH`):** ทุก Release ต้องมี `manifest.json` ระบุ `min_app_version`, `max_app_version`, `sha256`, `created_at`, `changelog`
- **Staged Rollout (Canary):** ปล่อยเวอร์ชันใหม่ให้กลุ่มทดสอบ 5% → 25% → 100%
- **Instant Rollback:** เปลี่ยน pointer ใน KV (`channel:stable` → `v1.7.6`) กลับไปเวอร์ชันก่อนหน้าได้ภายใน < 5 วินาที โดยไม่ต้อง re-upload ไฟล์
- **Last-Known-Good (LKG):** ไคลเอนต์เก็บ config/asset เวอร์ชันล่าสุดที่ทำงานผ่านไว้ 1 ชุด หากเวอร์ชันใหม่โหลดพังหรือ crash ระหว่างบูต ให้สลับกลับ LKG อัตโนมัติ

### 3.6 Error Handling & Resilience
- **Typed Error Codes:** กำหนดรหัสข้อผิดพลาดมาตรฐานฝั่ง API (`ERR_KEY_INVALID`, `ERR_KEY_EXPIRED`, `ERR_PLATFORM_MISMATCH`, `ERR_RATE_LIMITED`, `ERR_SERVER_BUSY`) เพื่อให้แอปแสดงข้อความภาษาไทย/อังกฤษที่เข้าใจง่าย
- **Retry with Exponential Backoff + Jitter:** สำหรับ `5xx` / timeout (สูงสุด 3 ครั้ง) และไม่ retry สำหรับ `4xx` (`401`/`403`)
- **Circuit Breaker:** หากเซิร์ฟเวอร์ล่มต่อเนื่อง แอปหยุดยิงซ้ำชั่วคราวเพื่อป้องกัน Thundering Herd

### 3.7 Cross-Platform Compatibility
- **Shared API Contract (OpenAPI 3.1 / JSON Schema):** Android, iOS และ PC ใช้ Schema เดียวกัน 100% ลดปัญหา field ไม่ตรงกัน (เช่น กรณีค่า default `aimHold` หรือหน่วย `deg`/`px` ไม่ตรงกันข้ามแพลตฟอร์ม)
- **Feature Capability Matrix:** ระบุชัดเจนใน `manifest.json` ว่าฟีเจอร์ใดรองรับบน `android`, `ios`, `pc` เพื่อป้องกันการเรียก API ที่แพลตฟอร์มนั้นไม่มี

### 3.8 Automated Testing (QA Strategy)
- **Unit Tests:** ทดสอบการคำนวณสิทธิ์, การตรวจลายเซ็น Ed25519, การ parse manifest, และ state transition ของ License
- **Contract Tests:** ทดสอบ API Schema ของ Worker กับโมเดลของทั้ง Android (Java/Kotlin), iOS (Swift) และ PC (C#)
- **Load & Stress Tests (k6):** จำลองผู้ใช้งานพร้อมกัน 1,000–10,000 concurrent users บน `/api/v2/auth/entitlement` เพื่อวัด p95/p99 latency และ error rate
- **Memory & Stability Tests:** ทดสอบ LeakCanary (Android), Instruments Leaks/Allocations (iOS), และ soak test เปิดใช้งานต่อเนื่อง 2 ชั่วโมง

### 3.9 Production Readiness & Security Limitations
- **ข้อจำกัดที่ต้องยอมรับตามความจริง:** ไม่มีระบบฝั่งไคลเอนต์ใดที่ปลอดภัย 100% และ **ห้ามกล่าวอ้างว่าระบบปลอดภัย 100%** โดยไม่มีผลการทดสอบจริง (Penetration Test / Load Test / Crash-Free Rate) รองรับ
- **Observability:** ต้องมี Dashboard ติดตาม Request Rate, Error Rate (4xx/5xx), p95 Latency, Crash-Free Session Rate, และ Alert เมื่อ error rate > 1%

---

## 4. เกณฑ์วัดประสิทธิภาพที่ตรวจสอบได้ (Verifiable SLOs & KPIs)

| หมวดหมู่ | ตัวชี้วัด (Metric) | เป้าหมาย (Target) | วิธีตรวจสอบ |
|---|---|---|---|
| **API Latency** | `POST /api/v2/auth/entitlement` (p95) | `< 150 ms` | Cloudflare Analytics + k6 |
| **Asset Delivery** | CDN Cache Hit Ratio | `>= 95%` | Cloudflare R2/Cache Analytics |
| **Scalability** | Concurrent Users (Sustained) | `>= 5,000 RPS` โดย Error `< 0.1%` | k6 Load Test Report |
| **Stability** | Crash-Free Sessions (Android / iOS / PC) | `>= 99.5%` | Sentry / Crashlytics |
| **Memory** | Peak Memory Overhead (Overlay/UI) | `< 80 MB` (Android/iOS) และ Leak = `0` | LeakCanary / Xcode Instruments |
| **UI Responsiveness** | Frame Pacing / Janky Frames | `>= 60 FPS` (Jank `< 1%`) | Android GPU Profiler / Xcode Core Animation |
| **Recovery** | Rollback Time (MTTR) | `< 1 นาที` | Rollback Drill Test |

---

## 5. Development Roadmap (จัดลำดับความสำคัญ)

### Phase 1 — P0: Foundation & Contract (สัปดาห์ที่ 1)
1. ออกแบบ **OpenAPI 3.1 Contract** สำหรับ `/api/v2/auth/entitlement` และ `manifest.json` (SemVer + SHA-256 + Ed25519)
2. แยก Storage เป็น **Cloudflare R2 (Immutable Releases)** + **KV (Entitlement Cache)** + **Queues → D1 (Async Audit)**
3. เพิ่ม WAF Rate Limiting และ Typed Error Codes

### Phase 2 — P1: Cross-Platform Client Integration & Resilience (สัปดาห์ที่ 2)
1. อัปเดตไคลเอนต์ Android, iOS, PC ให้ใช้ API v2 + ETag caching + Retry with Backoff + LKG Fallback
2. ตรวจสอบและอุดจุดเสี่ยง Memory Leak (`WeakReference`, `WKUserContentController` cleanup, `IDisposable`)
3. ปรับการใช้ Device Identifier เป็น Salted App-Scoped Hash เพื่อความเป็นส่วนตัวและสอดคล้องกับนโยบายแพลตฟอร์ม

### Phase 3 — P2: Automated QA, Load Testing & Rollout (สัปดาห์ที่ 3)
1. เขียน Unit + Contract Tests ใน CI/CD (GitHub Actions / GitLab CI / Codemagic)
2. รัน **k6 Load Test** + **LeakCanary / Instruments** + **Rollback Drill**
3. ทำ Staged Rollout (5% → 25% → 100%) พร้อม Dashboard มอนิเตอร์และ Alerting ก่อนเปิด Production เต็มรูปแบบ

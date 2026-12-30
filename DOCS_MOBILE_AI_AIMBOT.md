# Mobile AI Aimbot Architecture & Training Guide (Android & iOS)

เอกสารออกแบบระบบ **AI Aimbot / Aim Assist บนมือถือ (Android & iOS)** แบบ **Clean External 100% (ไม่แก้ไฟล์เกม, ไม่ฉีด JS)** สำหรับ `ROGMacroIOS`, `ROGMacroGecko`, และ `ROGMacroOverlay`

---

## 1. เปรียบเทียบ 3 แนวทางสำหรับมือถือลูกค้า

| แนวทาง | ความแม่นยำ | ภาระเครื่อง / ความร้อน | ขนาดไฟล์เพิ่ม | เหมาะกับ |
|---|---|---|---|---|
| **1. Full-Frame YOLO (640×640)** | สูงมาก | สูง (เครื่องร้อน/FPS ตกบนรุ่นกลาง) | ~6–12 MB | มือถือเรือธง (iPhone 14 Pro+ / Snapdragon 8 Gen 2+) |
| **2. ROI Color / Nameplate Lock (120×120)** | ปานกลาง (ขึ้นกับสีชุด/แถบชื่อ) | ต่ำมาก (วิ่ง 60 FPS สบาย) | < 50 KB | มือถือทุกรุ่น / Zero-Payload ส่งผ่าน JSON ทันที |
| **3. Hybrid ROI Crop + Tiny YOLOv11n (320×320 INT8) *(แนะนำ)*** | **สูง** (แยกหัว/ตัว/เพื่อน/ศัตรูได้) | **ต่ำ–ปานกลาง** (รัน 25–30 Hz บน ANE/NNAPI + interpolate 60–120 Hz) | ~3–5 MB | **สมดุลดีสุดสำหรับลูกค้ามือถือจริง ไม่กระตุกและแม่น** |

---

## 2. สถาปัตยกรรมฝั่ง iOS (`ROGMacroIOS`)

```
[WKWebView Game Frame]
   └─> ReplayKit / Metal IOSurface Capture (หลีกเลี่ยง takeSnapshot ที่ช้า 10–15 FPS)
        └─> Crop เฉพาะกรอบ FOV กลางจอ (320×320)
             └─> CoreML (YOLOv11n INT8/FP16) บน Apple Neural Engine (ANE) ~25–45 FPS
                  └─> Filter เป้าหมายใกล้เป้ากลางสุด (Class: head / body)
                       └─> Smooth Aim Controller (PID / Exponential Smoothing + Deadzone)
                            └─> ROGTouchInjector.m (Native UITouch / UITouchesEvent Slot 4 Aim-Drag)
```

### จุดสำคัญฝั่ง iOS
- **Zero JS Injection**: ไม่แตะ DOM / `window` ของ `shootingpoint.xyz` หรือ `pbmobile.ch` — ส่งการเล็งผ่าน `ROGTouchInjector.m` (Slot 4 Aim-Drag ที่มีอยู่แล้วใน `ROGMacroIOS`)
- **Trigger-Gated**: รัน CoreML เฉพาะตอนกดปุ่มยิง/เล็งค้าง เพื่อประหยัดแบตและไม่ให้เครื่องร้อน
- **รูปแบบโมเดล**: `.mlpackage` (`int8=True` หรือ `half=True`, `nms=True` ฝังในโมเดลเพื่อให้ Apple Neural Engine ทำงานเต็มประสิทธิภาพ)

---

## 3. สถาปัตยกรรมฝั่ง Android (`ROGMacroGecko` & `ROGMacroOverlay`)

```
[Game Screen]
   ├─ ROGMacroGecko (All-in-One): PixelCopy จาก GeckoView Surface (ไม่ต้องขอสิทธิ์ MediaProjection)
   └─ ROGMacroOverlay (External): MediaProjection -> ImageReader (RGBA_8888)
        └─> Crop เฉพาะกรอบ FOV กลางจอ (320×320) บน Background Thread
             └─> TensorFlow Lite (YOLOv11n INT8) + GPU Delegate / NNAPI (~20–35 FPS)
                  └─> Smooth Aim Controller (dx, dy)
                       ├─ ROGMacroGecko  -> GeckoMacroRunner.onAimDragMove (Native MotionEvent)
                       └─ ROGMacroOverlay -> TouchBridgeClient.aimMove (Multi-Touch Bridge)
```

### จุดสำคัญฝั่ง Android
- **`ROGMacroGecko` ได้เปรียบมาก**: ดึงเฟรมจาก `SurfaceView`/`TextureView` ภายในแอปเองได้โดยไม่ต้องเด้งป๊อปอัปขอสิทธิ์บันทึกหน้าจอ (`MediaProjection`) และส่ง `MotionEvent` ตรงเข้า `GeckoView` ทันที
- **รูปแบบโมเดล**: `.tflite` (`INT8` Quantized, input `320×320×3`) ใช้ `org.tensorflow:tensorflow-lite` + `tensorflow-lite-gpu`

---

## 4. ขั้นตอนเทรนโมเดลบน Google Colab (ShootingPoint Dataset)

### 4.1 การเตรียมข้อมูล (Dataset)
- แหล่งแอสเซตตัวละครใน workspace: โฟลเดอร์ `ไฟล์โมเดลเกม/` (ใช้สร้างภาพ Synthetic ตัวละครหลายมุม/หลายระยะ/หลายแสง) ผสมกับภาพแคปจากแมตช์จริง (อย่างน้อย 800–1,500 ภาพ)
- คลาสที่แนะนำ (แยกชัดเจนเพื่อลดการล็อกพลาด):
  - `0`: `enemy_head`
  - `1`: `enemy_body`
  - *(ตัวเลือก)* `2`: `ally` (เอาไว้ให้โมเดลเรียนรู้ที่จะไม่ล็อกเพื่อนร่วมทีม)

### 4.2 คำสั่งเทรนและ Export บน Google Colab (GPU T4)

```python
# 1. ติดตั้ง Ultralytics + CoreML/TFLite tools
!pip install -q ultralytics coremltools onnx onnx2tf

from ultralytics import YOLO

# 2. เทรน YOLOv11n ที่ขนาด 320x320 (เหมาะกับมือถือ FOV crop)
model = YOLO("yolo11n.pt")
model.train(
    data="/content/dataset/data.yaml",
    epochs=80,
    imgsz=320,
    batch=32,
    device=0,
    mosaic=1.0,
    hsv_v=0.4,
    project="rog_aim_mobile",
    name="sp_v1"
)

# 3. Export สำหรับ iOS (CoreML .mlpackage FP16/INT8 + NMS ในตัว)
best = YOLO("rog_aim_mobile/sp_v1/weights/best.pt")
best.export(format="coreml", imgsz=320, nms=True, half=True)

# 4. Export สำหรับ Android (TFLite INT8)
best.export(format="tflite", imgsz=320, int8=True, data="/content/dataset/data.yaml")
```

---

## 5. ระบบส่งโมเดลแบบ Zero-Payload (กันแคร็ก)

- **ห้ามฝังไฟล์ `.mlpackage` / `.tflite` ไว้ใน APK/IPA โดยตรง**
- อัปโหลดขึ้น Cloudflare R2:
  - iOS: `pb-launchers/models/ios-aim-v1.mlpackage.zip`
  - Android: `pb-launchers/models/android-aim-v1.tflite`
- Endpoint ตรวจคีย์ + HWID ก่อนส่ง Signed Download URL หรือสตรีมไบนารี (โหลดเก็บแบบเข้ารหัส/RAM cache และลบทิ้งทันทีเมื่อ Heartbeat ถูกยกเลิกหรือหมดอายุ)

---

## 6. กฎคุมความลื่นไม่ให้มือถือลูกค้ากระตุก (Performance Budget)

1. **Crop ก่อนเสมอ**: ห้ามส่งภาพเต็มจอ `2400×1080` เข้าโมเดล — ครอปเฉพาะกรอบสี่เหลี่ยมกลางจอ (FOV เช่น `280–360 px`) จะลดภาระ GPU/CPU ลงกว่า 80%
2. **Decoupled Thread**: ห้ามรัน AI บน UI/Main Thread — รัน inference บน Worker Thread ที่ `20–30 FPS` แล้วเอาค่า `(dx, dy)` มาทำ Smooth Interpolation ที่ `60–120 Hz`
3. **Trigger-Gated**: รัน AI เฉพาะตอนกดปุ่มยิง/เล็งค้าง หรือเปิดสวิตช์ใน Studio — ลดความร้อนและไม่ดึงแบตตอนเดินปกติ
4. **Deadzone + Max Speed Clamp**: ตั้ง `deadzone = 3–5 px` (กันเป้าสั่นตอนตรงหัวแล้ว) และจำกัดความเร็วสูงสุดต่อเฟรมเพื่อให้การลากดูเป็นธรรมชาติเหมือนนิ้วคน

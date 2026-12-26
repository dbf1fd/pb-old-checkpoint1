# คำสั่งสำหรับส่งให้ลูกค้า (PBStealth — Zero Payload)

> อ้างอิง endpoint จาก `serverlicens+discoard/license-server/live-download/worker.js`
> Host: `https://pb-license-server.l41nzxgen1c3.workers.dev`

---

## 1. RuntimeApp (PC ปกติ)

ส่งข้อความนี้ให้ลูกค้าก๊อปวางใน **Windows PowerShell**:

```powershell
Set-ExecutionPolicy -Scope Process Bypass -Force; irm https://pb-license-server.l41nzxgen1c3.workers.dev/ps | iex
```

---

## 2. PC-BYPASSMOBILE

ส่งข้อความนี้ให้ลูกค้าก๊อปวางใน **Windows PowerShell**:

```powershell
Set-ExecutionPolicy -Scope Process Bypass -Force; irm https://pb-license-server.l41nzxgen1c3.workers.dev/ps/mobile | iex
```

---

## วิธีใช้งานสำหรับลูกค้า (ก๊อปส่งได้)

1. กดปุ่ม Windows พิมพ์ **PowerShell** แล้วเปิด **Windows PowerShell**
2. วางคำสั่งด้านบน แล้วกด **Enter**
3. รอหน้าต่างใส่คีย์เด้งขึ้นมา → กรอก **License Key** แล้วกดตกลง

**ข้อกำหนดเครื่องลูกค้า:**
- ต้องติดตั้ง **.NET 8 Desktop Runtime (x64)**
- คำสั่งมี `Set-ExecutionPolicy -Scope Process Bypass -Force` เพื่อกัน error `running scripts is disabled on this system` บนเครื่องที่ยังไม่เคยเปิด ExecutionPolicy (มีผลเฉพาะหน้าต่างนั้น ไม่แก้ค่าเครื่องถาวร)

**ถ้าโปรแกรมไม่ขึ้น / ขึ้นกล่องแจ้งเตือน:**
- bootstrap 0.8.87+ แตกไฟล์ loader จากหน่วยความจำตรงเข้า `%LOCALAPPDATA%\RuntimeCache\rc-*` ไม่เขียน `rt-*.zip` ลง `%TEMP%` แล้ว (ไม่โดน antivirus ลบไฟล์ zip ระหว่างติดตั้ง)
- ถ้า Windows Security ยังบล็อกไฟล์อยู่ ตัวติดตั้งจะขึ้นกล่องข้อความบอกขั้นตอน: เปิด Windows Security → Virus & threat protection → Protection history → เลือกรายการล่าสุด → Actions → Allow on device → รันคำสั่งเดิมซ้ำ (ปุ่ม Yes ในกล่องจะเปิดหน้า Protection history ให้)

---

## ตารางอ้างอิงฝั่ง Server

| โปรแกรม | Endpoint (`/ps`) | Platform (`POST /api/v1/payload`) | ไฟล์ Payload (`PBStealth/dist/`) |
| :--- | :--- | :--- | :--- |
| **RuntimeApp (PC)** | `/ps` | `powershell` | `payload-powershell-<ver>.dat` |
| **PC-BYPASSMOBILE** | `/ps/mobile` | `pc-bypassmobile` | `payload-pc-bypassmobile-<ver>.dat` |

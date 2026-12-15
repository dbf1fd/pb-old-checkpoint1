# RUNTIME CONFIG KEYS — ค่าทั้งหมดของ `shootingpoint_runtime.exe`

ที่มา: บล็อก string ต่อเนื่องใน `.rdata` (ยืนยันจากไบต์จริง) — เป็น schema ของ config ที่ overlay อ่าน.
**ค่า default ไม่อยู่ในไบนารี** (config จริงมาจาก signed `runtime_config` ฝั่ง server + `features` ใน license
receipt). เอกสารนี้ให้ "ชื่อคีย์ + กลุ่ม + ความหมาย"; ค่าที่เป็นไปได้ระบุเท่าที่เห็น.

## 0. ภาพรวม

- keys ทั้งหมด (ตัด `poll`/`console` ซึ่งเป็น *ค่า* ของ `frame_transport`): **55 คีย์**
  (ESP 10 + Aim 19 + Trigger 6 + RCS/Spray 7 + Radar 10 + Display 3)
- `runtime_config` / `runtime_signature` / `features` → เซิร์ฟเวอร์ส่งมา (signed) และถูกตรวจก่อนใช้
- `streamproof` คุม `WDA_EXCLUDEFROMCAPTURE`

---

## 1. ESP (element toggles) — 10 ตัว

บล็อก: `enabled visible_only box health_bar bones skeleton lines radar offscreen peek`

| key | ความหมาย (จาก label/บริบท) |
|---|---|
| `enabled` | เปิด ESP (`Enable ESP`) |
| `visible_only` | ESP แสดงเฉพาะที่มองเห็น (เทียบกับทะลุกำแพง) |
| `box` | กล่องรอบตัว |
| `health_bar` | หลอดเลือด |
| `bones` | bone markers (จุดกระดูก) |
| `skeleton` | เส้นโครงกระดูก |
| `lines` | เส้น (snapline ไปเป้า) |
| `radar` | จุดบน ESP หลัก |
| `offscreen` | ลูกศรชี้เป้านอกจอ |
| `peek` | ตัวบอกการ peek |

label ที่เกี่ยวข้อง: `Enemy ESP`, `Teammate ESP`, `Enemies, teammates and live ESP preview`,
`Enemies`, `Teammates`, `ESP OFF`, `Bone markers`.

---

## 2. Aim

| key | ความหมาย / label |
|---|---|
| `aim_enabled` | `Enable Aim Assist` (F8) |
| `bone` | กระดูกเป้า (`Target Bone (F7 cycles)`) |
| `bone_mode` | โหมดเลือกกระดูก: `Fixed Bone` / `Nearest Bone` / `Smart Pre-Bone` |
| `smooth` | ความลื่นในการเล็ง |
| `fov_radius` | รัศมี FOV (`FOV radius`) |
| `dynamic_fov` | `Dynamic FOV` |
| `aim_visible_only` | **`Visible Check`** — "Requires a clear ray from camera to the enemy" (ตัวที่ **ไม่ล็อคหลังกำแพง**) |
| `projectile_speed` | ความเร็วกระสุน (ชดเชยการนำเป้า) |
| `hold_key` | ปุ่มที่ต้องกดค้าง (`##HoldKey`) |
| `draw_fov` | `Draw Aim FOV` |
| `aim_warn_deg` | `Aim warning cone` (กรวยเตือน FOV) |
| `aim_prediction` | เปิดทำนายการเคลื่อนที่ |
| `aim_lead_ms` | เวลานำเป้า (ms) — "Predicts target movement based on frame latency, Smooth, and scope" |
| `two_stage_aim` | เล็งสองจังหวะ (`Aim pre (hitscan)`) |
| `near_radius` | รัศมีโซนใกล้ |
| `peek_horizon_ms` | หน้าต่างเวลาทำนายการ peek |
| `backtrack_ms` | ย้อนตำแหน่งเป้า (ms) |
| `backtrack_ghost` | แสดง ghost ของ backtrack |
| `facing_flip` | "If enemies' facing ticks point backwards, enable this." |

---

## 3. Triggerbot

| key | ความหมาย / label |
|---|---|
| `trigger_enabled` | `Enable Triggerbot` |
| `trigger_radius` | รัศมีที่ยิง |
| `trigger_delay_ms` | ดีเลย์ก่อนยิง (ms) |
| `predictive_trigger` | ยิงล่วงหน้าจากการทำนาย |
| `trigger_lead_ms` | เวลานำของการ trigger (ms) |
| `trigger_key` | `Trigger key` |

---

## 4. Recoil / Spray (RCS)

| key | ความหมาย / label |
|---|---|
| `rcs_enabled` | `Enable recoil control` |
| `weapon_aware_rcs` | ชดเชย recoil ตามอาวุธ |
| `rcs_strength` | ความแรงชดเชย |
| `auto_spray` | `Auto-spray learned pattern` |
| `spray_strength` | `Spray strength` |
| `spray_gain` | อัตราเพิ่มการชดเชย |
| `spray_auto_gain` | เพิ่มอัตโนมัติ |

---

## 5. Radar

| key | ความหมาย / label |
|---|---|
| `radar_enabled` | `Enable mini radar` |
| `radar_window` | `Overlay Radar` (หน้าต่าง radar) |
| `radar_size` | ขนาด |
| `radar_zoom_m` | ระยะซูม (เมตร) |
| `radar_x`, `radar_y` | ตำแหน่งจอ |
| `radar_grid` | ตาราง grid |
| `radar_fov` | FOV บน radar |
| `radar_scheme` | ชุดสี (เช่น `Acid`, `AcidPol`) |
| `radar_sound` | เสียง cue |

label: `Overlay Radar`, `Enemy radar dots`, `Radar window, cues and frame transport`.

---

## 6. Display / transport

| key | ความหมาย / ค่า |
|---|---|
| `hud_panel` | `Control Panel` (แผงควบคุม) |
| `streamproof` | ซ่อน overlay จาก capture (`WDA_EXCLUDEFROMCAPTURE`) |
| `frame_transport` | `console` \| `poll` (ช่องทางรับเฟรม) |

---

## 7. ปุ่ม (ค่าของ `hold_key` / `trigger_key`)

```
LMB · RMB · MMB · Mouse 4 · Mouse 5
LShift · RShift · LCtrl · RCtrl · LAlt · RAlt
Space · Tab · Caps · F
```

---

## 8. License / runtime config (signed — ไม่ใช่ค่าท้องถิ่น)

ฟิลด์ที่เซิร์ฟเวอร์ส่ง/ตรวจ (ไม่ใช่ setting ที่ผู้ใช้ปรับ):

```
operation console nonce product plan
license_id key_sha256 device_sha256
expires_at issued_at not_after
runtime_config runtime_signature
receipt receipt_signature
features signature_alg (ed25519)
```

`features` = รายการฟีเจอร์ที่ license เปิด; `runtime_config` = config ที่เซิร์ฟเวอร์ sign มา
(ค่าจริงจึงไม่ฝังในไบนารี). ถ้า `runtime_config` ไม่ valid → "Missing or invalid signed runtime configuration".

---

## 9. หมายเหตุ

- รายชื่อคีย์เป็น **observed** จาก string block; ความหมายบางตัว **inferred** จาก label/บริบท
  (ทำเครื่องหมายด้วย label ที่เห็นจริง).
- `poll`/`console` ไม่ใช่คีย์ แต่เป็นค่าของ `frame_transport`.
- ไม่พบ default values ในไบนารี; อย่าเดาตัวเลข.
- `aim_visible_only` = Visible Check = ตัว "ไม่ล็อคหลังกำแพง" (raycast จากกล้องถึงเป้า).

---

## 10. ตัวอย่าง config + โค้ด

ไฟล์ตัวอย่าง (flat ตามชื่อคีย์จริง 55 ตัว): `runtime_config.example.json`
> ค่าในไฟล์เป็น **ตัวอย่าง** ไม่ใช่ default จากไบนารี. `runtime_config` จริงเป็น signed JSON
> ที่เซิร์ฟเวอร์ส่งมา; โครงสร้างจริงอาจ nested หรือ flat ตามที่เซิร์ฟเวอร์กำหนด.

### 10.1 JSON (ย่อ — ดูครบในไฟล์ `.json`)
```json
{
  "enabled": true, "visible_only": false, "box": true, "health_bar": true,
  "bones": false, "skeleton": true, "lines": false, "radar": true,
  "offscreen": true, "peek": true,

  "aim_enabled": false, "bone": "Head", "bone_mode": "Nearest Bone",
  "smooth": 6.0, "fov_radius": 90.0, "dynamic_fov": true,
  "aim_visible_only": true, "projectile_speed": 900.0, "hold_key": "RMB",
  "draw_fov": true, "aim_warn_deg": 12.0, "aim_prediction": true,
  "aim_lead_ms": 35, "two_stage_aim": false, "near_radius": 220.0,
  "peek_horizon_ms": 550, "backtrack_ms": 0, "backtrack_ghost": false,
  "facing_flip": false,

  "trigger_enabled": false, "trigger_radius": 4.0, "trigger_delay_ms": 30,
  "predictive_trigger": false, "trigger_lead_ms": 20, "trigger_key": "LMB",

  "rcs_enabled": false, "weapon_aware_rcs": true, "rcs_strength": 5.0,
  "auto_spray": false, "spray_strength": 3.0, "spray_gain": 1.0,
  "spray_auto_gain": false,

  "radar_enabled": true, "radar_window": true, "radar_size": 200,
  "radar_zoom_m": 60.0, "radar_x": 40, "radar_y": 40, "radar_grid": true,
  "radar_fov": true, "radar_scheme": "Acid", "radar_sound": false,

  "hud_panel": true, "streamproof": true, "frame_transport": "console"
}
```

### 10.2 C# — class + load/save
```csharp
// target: .NET 8, System.Text.Json
public sealed class RuntimeConfig
{
    // ESP
    public bool enabled { get; set; } = true;
    public bool visible_only { get; set; }
    public bool box { get; set; } = true;
    public bool health_bar { get; set; } = true;
    public bool bones { get; set; }
    public bool skeleton { get; set; } = true;
    public bool lines { get; set; }
    public bool radar { get; set; } = true;
    public bool offscreen { get; set; } = true;
    public bool peek { get; set; } = true;

    // Aim
    public bool aim_enabled { get; set; }
    public string bone { get; set; } = "Head";
    public string bone_mode { get; set; } = "Nearest Bone"; // Fixed Bone | Nearest Bone | Smart Pre-Bone
    public double smooth { get; set; } = 6.0;
    public double fov_radius { get; set; } = 90.0;
    public bool dynamic_fov { get; set; } = true;
    public bool aim_visible_only { get; set; } = true;
    public double projectile_speed { get; set; } = 900.0;
    public string hold_key { get; set; } = "RMB";
    public bool draw_fov { get; set; } = true;
    public double aim_warn_deg { get; set; } = 12.0;
    public bool aim_prediction { get; set; } = true;
    public int aim_lead_ms { get; set; } = 35;
    public bool two_stage_aim { get; set; }
    public double near_radius { get; set; } = 220.0;
    public int peek_horizon_ms { get; set; } = 550;
    public int backtrack_ms { get; set; }
    public bool backtrack_ghost { get; set; }
    public bool facing_flip { get; set; }

    // Trigger
    public bool trigger_enabled { get; set; }
    public double trigger_radius { get; set; } = 4.0;
    public int trigger_delay_ms { get; set; } = 30;
    public bool predictive_trigger { get; set; }
    public int trigger_lead_ms { get; set; } = 20;
    public string trigger_key { get; set; } = "LMB";

    // Recoil / Spray
    public bool rcs_enabled { get; set; }
    public bool weapon_aware_rcs { get; set; } = true;
    public double rcs_strength { get; set; } = 5.0;
    public bool auto_spray { get; set; }
    public double spray_strength { get; set; } = 3.0;
    public double spray_gain { get; set; } = 1.0;
    public bool spray_auto_gain { get; set; } // type uncertain (bool|double)

    // Radar
    public bool radar_enabled { get; set; } = true;
    public bool radar_window { get; set; } = true;
    public int radar_size { get; set; } = 200;
    public double radar_zoom_m { get; set; } = 60.0;
    public int radar_x { get; set; } = 40;
    public int radar_y { get; set; } = 40;
    public bool radar_grid { get; set; } = true;
    public bool radar_fov { get; set; } = true;
    public string radar_scheme { get; set; } = "Acid";
    public bool radar_sound { get; set; }

    // Display
    public bool hud_panel { get; set; } = true;
    public bool streamproof { get; set; } = true;
    public string frame_transport { get; set; } = "console"; // console | poll

    public static RuntimeConfig Load(string path)
    {
        if (!File.Exists(path)) return new RuntimeConfig();
        var opt = new JsonSerializerOptions
        {
            ReadCommentHandling = JsonCommentHandling.Skip,
            AllowTrailingCommas = true,
            PropertyNameCaseInsensitive = true
        };
        return JsonSerializer.Deserialize<RuntimeConfig>(File.ReadAllText(path), opt) ?? new RuntimeConfig();
    }

    public void Save(string path) =>
        File.WriteAllText(path, JsonSerializer.Serialize(this, new JsonSerializerOptions { WriteIndented = true }));
}
```

ใช้:
```csharp
var cfg = RuntimeConfig.Load(Path.Combine(AppContext.BaseDirectory, "runtime_config.json"));

if (cfg.enabled && cfg.box)      DrawBox(target);
if (cfg.enabled && cfg.skeleton) DrawSkeleton(player);
if (cfg.enabled && cfg.bones)    DrawBoneMarkers(player);

if (cfg.aim_enabled)
{
    var keyDown = KeyHeld(cfg.hold_key);            // "RMB" | "LMB" | "Shift" ...
    if (keyDown)
    {
        var target = PickBone(cfg.bone, cfg.bone_mode, cfg.fov_radius);
        if (target is not null)
        {
            bool blocked = cfg.aim_visible_only && !HasClearRay(target); // Visible Check
            if (!blocked) MoveTo(target, cfg.smooth);
        }
    }
}
```

### 10.3 JavaScript — อ่าน/ใช้ (เช่นใน overlay หรือ reader)
```js
// ถ้า config เป็น JSON ที่ parse แล้ว
function applyConfig(cfg, state) {
  state.esp.enabled   = !!cfg.enabled;
  state.esp.visibleOnly = !!cfg.visible_only;
  state.esp.box       = !!cfg.box;
  state.esp.skeleton  = !!cfg.skeleton;
  state.esp.bones     = !!cfg.bones;
  state.esp.healthBar = !!cfg.health_bar;
  state.esp.offscreen = !!cfg.offscreen;

  state.aim.enabled   = !!cfg.aim_enabled;
  state.aim.bone      = cfg.bone || "Head";
  state.aim.boneMode  = cfg.bone_mode || "Nearest Bone";
  state.aim.smooth    = Number(cfg.smooth) || 0;
  state.aim.fov       = Number(cfg.fov_radius) || 0;
  state.aim.visibleOnly = !!cfg.aim_visible_only;   // Visible Check
  state.aim.prediction  = !!cfg.aim_prediction;
  state.aim.leadMs      = Number(cfg.aim_lead_ms) || 0;

  state.radar.enabled = !!cfg.radar_enabled;
  state.radar.size    = Number(cfg.radar_size) || 0;
  state.radar.zoomM   = Number(cfg.radar_zoom_m) || 0;

  state.transport     = cfg.frame_transport === "poll" ? "poll" : "console";
  return state;
}

// ใช้ Visible Check
function canLock(target, cfg, hasClearRay) {
  if (!cfg.aim_visible_only) return true;
  return hasClearRay(target); // raycast กล้อง -> กระดูกเป้า ไม่ชนกำแพง
}
```

### 10.4 หมายเหตุ type
- `spray_auto_gain` — ไม่ชัดว่า bool หรือ number (ชื่อมีทั้ง "auto"/"gain"); ตัวอย่างใส่ `false`.
- `bone` = ชื่อกระดูก (เช่น `"Head"`, `"Neck"`, `"Pelvis"`…) ตาม `BONES_17.md`.
- `hold_key`/`trigger_key` = `LMB RMB MMB Mouse 4 Mouse 5 LShift RShift LCtrl RCtrl LAlt RAlt Space Tab Caps F`.
- `frame_transport` = `console` | `poll`.
- `bone_mode` = `Fixed Bone` | `Nearest Bone` | `Smart Pre-Bone`.
- ค่าตัวเลขทั้งหมดเป็น "ตัวอย่าง"; ไม่ใช่ default จากไบนารี.

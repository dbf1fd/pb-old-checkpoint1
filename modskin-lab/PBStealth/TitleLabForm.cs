using System.Drawing;
using System.Globalization;
using System.Text.Json;

namespace PBStealth;

/// <summary>
/// Title buff lab (experiment only): controls the client-side titleFx live state
/// via CDP Runtime.evaluate + the game's own attest-registered seed function.
/// Sliders in Thai; presets loaded from titles-data.json (44 titles).
/// Risk: values outside natural title ranges can trip guard (recoil/speed/unknown-global).
/// </summary>
public sealed class TitleLabForm : Form
{
    sealed class FieldDef
    {
        public string Key;        // rt property (titleFx live)
        public string Thai;       // label
        public int MinInt, MaxInt;
        public double Scale;      // value = int / Scale
        public string Fmt;        // "0.0000"
        public TrackBar Bar;
        public Label Val;
    }

    sealed class TitleInfo
    {
        public int Id, Set, Slot, ClassId;
        public override string ToString() => $"#{Id} · ช่อง {Slot} · กลุ่ม {ClassId} · ชุด {Set}";
    }

    readonly List<FieldDef> _fields = new();
    readonly List<TitleInfo> _titles = new();
    static readonly Color ColBg = Color.FromArgb(18, 22, 30);
    static readonly Color ColFg = Color.FromArgb(228, 235, 246);
    static readonly Color ColDim = Color.FromArgb(150, 165, 190);
    static readonly Color ColGold = Color.FromArgb(255, 205, 100);
    static readonly Color ColGreen = Color.FromArgb(120, 225, 160);
    readonly ComboBox _preset = new() { DropDownStyle = ComboBoxStyle.DropDownList };
    readonly Label _status = new();
    readonly Label _info = new();

    public TitleLabForm()
    {
        Text = "Title Lab — ทดลองบัพฉายา (ปรับสไลเดอร์ได้)";
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        ClientSize = new Size(900, 680);
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;
        MinimizeBox = false;
        BackColor = ColBg;
        ForeColor = ColFg;
        Font = new Font("Segoe UI", 9.5f);

        var head = new Label
        {
            Text = "ทดลองบัพฉายา — ค่าจะถูกส่งเข้า titleFx live ของเกมผ่าน CDP (client-side เท่านั้น)",
            Left = 14, Top = 12, Width = 870, Height = 24,
            Font = new Font("Segoe UI", 10.5f, FontStyle.Bold), ForeColor = Color.FromArgb(90, 220, 255),
        };
        Controls.Add(head);

        // fields (same 13 keys as titleFx live state)
        AddField("fireSpeed", "ช่วงเวลายิง (fireDelay, วิ)  [ลบ = ยิงเร็วขึ้น]", -60, 60, 10000, "0.0000");
        AddField("hitRate", "Hit Rate (ลดความคลาด) [ลบ = ดีขึ้น]", -10, 10, 1, "0");
        AddField("reactionControl", "ควบคุมแรงสะท้อนปืน (recoil)", -15, 15, 1, "0");
        AddField("dpd", "DPD Rate (ลบ = ดาเมจระยะไกลดีขึ้น)", -50, 50, 1, "0");
        AddField("firstShot", "จังหวะกระสุนนัดแรก", -25, 25, 100, "0.00");
        AddField("range", "ระยะยิง (+)", -5, 20, 1, "0");
        AddField("throwSpeed", "ความเร็วขว้าง", -5, 10, 1, "0");
        AddField("bombTime", "เวลาระเบิด (วิ)", -50, 100, 100, "0.00");
        AddField("bombRange", "รัศมีระเบิด", -30, 30, 10, "0.0");
        AddField("move", "ความเร็วเคลื่อนที่ (Move)", -20, 30, 100, "0.00");
        AddField("jump", "พลังกระโดด (Jump)", -20, 30, 100, "0.00");
        AddField("accel", "ความคล่องตัว (Accel)  [ลบ = ดีขึ้น]", -70, 20, 100, "0.00");
        AddField("fall", "ลดดาเมจตอนล้ม (Fall)", 0, 90, 100, "0.00");

        // right panel: preset + actions
        var pv = new Panel { Left = 610, Top = 44, Width = 276, Height = 590, BackColor = Color.FromArgb(24, 30, 42) };
        Controls.Add(pv);
        pv.Controls.Add(new Label { Text = "พรีเซ็ตฉายา (44 ตัว)", Left = 12, Top = 10, AutoSize = true, ForeColor = ColGold, Font = new Font("Segoe UI", 9.5f, FontStyle.Bold) });
        _preset.SetBounds(12, 36, 252, 28);
        _preset.SelectedIndexChanged += (_, _) => OnPresetChanged();
        pv.Controls.Add(_preset);

        var btnApply = new Button { Text = "ส่งค่าเข้าเกม (Apply)", Left = 12, Top = 80, Width = 252, Height = 40, BackColor = Color.FromArgb(30, 90, 170), ForeColor = Color.White, FlatStyle = FlatStyle.Flat };
        btnApply.Click += (_, _) => ApplyToGame();
        pv.Controls.Add(btnApply);

        var btnReset = new Button { Text = "รีเซ็ตเป็น 0 ทั้งหมด (Reset)", Left = 12, Top = 130, Width = 252, Height = 34 };
        btnReset.Click += (_, _) => { ResetFields(); _status.Text = "รีเซ็ตสไลเดอร์เป็น 0 แล้ว (ยังไม่ส่ง — กด Apply)"; };
        pv.Controls.Add(btnReset);

        var btnZero = new Button { Text = "รีเซ็ต + ส่งเข้าเกม (0)", Left = 12, Top = 170, Width = 252, Height = 34 };
        btnZero.Click += (_, _) => { ResetFields(); ApplyToGame(); };
        pv.Controls.Add(btnZero);

        _status.SetBounds(12, 214, 252, 110);
        _status.ForeColor = ColGreen;
        pv.Controls.Add(_status);

        _info.SetBounds(12, 330, 252, 190);
        _info.ForeColor = ColDim;
        pv.Controls.Add(_info);

        pv.Controls.Add(new Label
        {
            Text = "หมายเหตุ:\n• ค่ามีผลฝั่ง client (recoil/spread/fire delay/move/throw/bomb)\n• เกินค่าฉายาจริง = เสี่ยง guard (recoil-tamper / speed-tamper / unknown-global)\n• ไม่มีผลดาเมจดิบ (ดาเมจคำนวณฝั่ง server; DPD/Range ช่วยระยะไกล)",
            Left = 12, Top = 528, Width = 252, Height = 56,
            ForeColor = ColGold,
        });

        var close = new Button { Text = "ปิด", Left = 774, Top = 640, Width = 112, Height = 30, DialogResult = DialogResult.OK };
        Controls.Add(close);
        AcceptButton = null;
        CancelButton = close;

        LoadTitles();
        _preset.Items.Add("— กำหนดเอง (ค่าปัจจุบัน) —");
        foreach (var t in _titles) _preset.Items.Add(t);
        _preset.SelectedIndex = 0;
    }

    void AddField(string key, string thai, int min, int max, double scale, string fmt)
    {
        int idx = _fields.Count;
        int y = 44 + idx * 45;
        var lbl = new Label { Text = thai, Left = 14, Top = y, Width = 470, Height = 20, ForeColor = ColFg };
        var bar = new TrackBar
        {
            Left = 14, Top = y + 18, Width = 470, Height = 24,
            Minimum = min, Maximum = max, TickFrequency = 1, SmallChange = 1, LargeChange = Math.Max(1, (max - min) / 20),
            BackColor = ColBg,
        };
        var val = new Label { Text = "0", Left = 492, Top = y + 18, Width = 100, Height = 22, ForeColor = ColGold, TextAlign = ContentAlignment.MiddleRight };
        var f = new FieldDef { Key = key, Thai = thai, MinInt = min, MaxInt = max, Scale = scale, Fmt = fmt, Bar = bar, Val = val };
        bar.ValueChanged += (_, _) => val.Text = (bar.Value / scale).ToString(fmt, CultureInfo.InvariantCulture);
        _fields.Add(f);
        Controls.Add(lbl);
        Controls.Add(bar);
        Controls.Add(val);
    }

    static string FindDataFile()
    {
        var dir = AppContext.BaseDirectory;
        for (int i = 0; i < 10 && !string.IsNullOrEmpty(dir); i++)
        {
            var p = Path.Combine(dir, "titles-data.json");
            if (File.Exists(p)) return p;
            dir = Directory.GetParent(dir)?.FullName;
        }
        return "";
    }

    void LoadTitles()
    {
        try
        {
            string p = FindDataFile();
            if (p.Length == 0) { _status.Text = "ไม่พบ titles-data.json"; return; }
            using var doc = JsonDocument.Parse(File.ReadAllText(p));
            if (doc.RootElement.TryGetProperty("titles", out var arr) && arr.ValueKind == JsonValueKind.Array)
            {
                foreach (var t in arr.EnumerateArray())
                {
                    var ti = new TitleInfo
                    {
                        Id = GetInt(t, "id"), Set = GetInt(t, "set"), Slot = GetInt(t, "slot"), ClassId = GetInt(t, "classId"),
                    };
                    if (ti.Id > 0) _titles.Add(ti);
                }
            }
        }
        catch (Exception e) { _status.Text = "โหลด titles-data ไม่ได้: " + e.Message; }
    }

    static int GetInt(JsonElement e, string n) =>
        e.TryGetProperty(n, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt32() : 0;

    void OnPresetChanged()
    {
        if (_preset.SelectedItem is not TitleInfo ti) return;
        ResetFields();
        try
        {
            string p = FindDataFile();
            if (p.Length == 0) return;
            using var doc = JsonDocument.Parse(File.ReadAllText(p));
            foreach (var t in doc.RootElement.GetProperty("titles").EnumerateArray())
            {
                if (GetInt(t, "id") != ti.Id) continue;
                foreach (var k in new[] { "plus", "minus" })
                {
                    if (!t.TryGetProperty(k, out var arr) || arr.ValueKind != JsonValueKind.Array) continue;
                    foreach (var e in arr.EnumerateArray())
                    {
                        string raw = e.TryGetProperty("raw", out var r) && r.ValueKind == JsonValueKind.String ? r.GetString() ?? "" : "";
                        double val = e.TryGetProperty("value", out var vv) && vv.ValueKind == JsonValueKind.Number ? vv.GetDouble() : 0;
                        AddFieldValue(raw, val);
                    }
                }
                break;
            }
            _status.Text = $"โหลดพรีเซ็ต #{ti.Id} (ช่อง {ti.Slot}) — ปรับสไลเดอร์ต่อได้ แล้วกด Apply";
            _info.Text = BuildFieldSummary();
        }
        catch (Exception e) { _status.Text = "preset error: " + e.Message; }
    }

    void AddFieldValue(string raw, double val)
    {
        string key =
            raw.StartsWith("Fire_Speed_", StringComparison.Ordinal) ? "fireSpeed" :
            raw.StartsWith("Target_Decl", StringComparison.Ordinal) ? "hitRate" :
            raw.StartsWith("Weapon_Reaction_Control_", StringComparison.Ordinal) ? "reactionControl" :
            raw.StartsWith("DPD_Rate_", StringComparison.Ordinal) ? "dpd" :
            raw.StartsWith("First_Shot_Rate_", StringComparison.Ordinal) ? "firstShot" :
            raw.StartsWith("Fire_Range_", StringComparison.Ordinal) ? "range" :
            raw.StartsWith("Throw_Speed_", StringComparison.Ordinal) ? "throwSpeed" :
            raw.StartsWith("Bomb_Time_", StringComparison.Ordinal) ? "bombTime" :
            raw.StartsWith("Bomb_Range_", StringComparison.Ordinal) ? "bombRange" :
            raw.StartsWith("Move_Ability_", StringComparison.Ordinal) ? "move" :
            raw.StartsWith("Jump_Ability_", StringComparison.Ordinal) ? "jump" :
            raw.StartsWith("AddSpeed_Ability_", StringComparison.Ordinal) ? "accel" :
            raw.StartsWith("FallDown_Damage_", StringComparison.Ordinal) ? "fall" : null;
        if (key == null) return;
        var f = _fields.FirstOrDefault(x => x.Key == key);
        if (f == null) return;
        int add = (int)Math.Round(val * f.Scale);
        f.Bar.Value = Math.Clamp(f.Bar.Value + add, f.MinInt, f.MaxInt);
    }

    void ResetFields() { foreach (var f in _fields) f.Bar.Value = Math.Clamp(0, f.MinInt, f.MaxInt); }

    string BuildFieldSummary() =>
        string.Join("\n", _fields.Where(f => f.Bar.Value != 0)
            .Select(f => $"{f.Key} = {(f.Bar.Value / f.Scale).ToString(f.Fmt, CultureInfo.InvariantCulture)}"));

    void ApplyToGame()
    {
        var eval = Program.PageEval;
        if (eval == null) { _status.Text = "ยังไม่ได้ต่อเกม (CDP ยังไม่ attach) — เข้าเกมก่อนแล้วค่อยกด Apply"; return; }
        var parts = new List<string>();
        foreach (var f in _fields)
        {
            double v = f.Bar.Value / f.Scale;
            parts.Add($"{f.Key}:{v.ToString("0.########", CultureInfo.InvariantCulture)}");
        }
        string obj = "{" + string.Join(",", parts) + "}";
        string js = @"(function(v){
          try{
            var m = globalThis[Symbol.for('pb.attest')];
            if(!m) return 'no-attest';
            var arr = m.get('bundle/titleFx-Bd8ijtk2.js');
            if(!arr || !arr.length) return 'no-titlefx';
            var seed = null;
            for (var i=0;i<arr.length;i++){
              var f = arr[i]; if (typeof f !== 'function') continue;
              var isSum = false, isNum = false;
              try { var o = f([]); if (o && typeof o === 'object') isSum = true; } catch(e){}
              if (!isSum) { try { var r = f(1); if (typeof r === 'number') isNum = true; } catch(e){} }
              if (!isSum && !isNum && f.length === 1) seed = f;
            }
            if(!seed) return 'no-seed';
            seed(v);
            return 'ok';
          }catch(e){ return 'err:' + (e && e.message || e); }
        })(" + obj + ")";
        try
        {
            string res = eval(js);
            _status.Text = res == "ok"
                ? "ส่งค่าเข้าเกมแล้ว ✔ (titleFx live ถูกอัปเดต)"
                : "ผลลัพธ์: " + (res ?? "(null)");
            _info.Text = BuildFieldSummary();
        }
        catch (Exception e)
        {
            _status.Text = "ส่งค่าไม่สำเร็จ: " + e.Message;
        }
    }
}

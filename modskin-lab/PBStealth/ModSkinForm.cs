using System.Drawing;
using System.Text.Json;

namespace PBStealth;

/// <summary>
/// Lab-only picker. Clear two-step flow:
///   STEP 1 = the weapon you are HOLDING in game (that weapon's model gets replaced)
///   STEP 2 = the mod model you will SEE instead (a .glb in mods\)
/// Apply writes the mapping to modskin.json (live). Preview is a rough image.
/// </summary>
public sealed class ModSkinForm : Form
{
    sealed class Weapon
    {
        public string Slug;
        public string Name;
        public int ItemId;
        public string Family;
        public string Path;
        public override string ToString() => $"{Name}   ·   {Slug}   ·   itemId {ItemId}";
    }

    readonly List<Weapon> _weapons = new();
    readonly ComboBox _weapon = new() { DropDownStyle = ComboBoxStyle.DropDownList };
    readonly TextBox _filter = new() { PlaceholderText = "ค้นหาปืนที่ถือ (เช่น m1887, gsl2015, zombie)" };
    readonly ComboBox _mod = new() { DropDownStyle = ComboBoxStyle.DropDownList };
    readonly TextBox _srvSearch = new() { PlaceholderText = "ค้นหาโมเดล server เช่น m1887, zombie, 870", Visible = false };
    readonly ComboBox _srvWeapon = new() { DropDownStyle = ComboBoxStyle.DropDownList, Visible = false };
    readonly CheckBox _useServer = new() { Text = "ใช้โมเดลจริงจาก server (server asset)", Left = 320, Top = 250, Width = 270, Height = 26 };
    readonly PictureBox _preview = new() { SizeMode = PictureBoxSizeMode.Zoom, BackColor = Color.FromArgb(14, 18, 26) };
    readonly Label _previewCaption = new();
    readonly Label _targetLine = new();
    readonly Label _status = new();
    readonly Label _info = new();
    readonly CheckBox _enabled = new();

    static readonly Color ColBg = Color.FromArgb(20, 24, 32);
    static readonly Color ColFg = Color.FromArgb(225, 232, 242);
    static readonly Color ColDim = Color.FromArgb(150, 165, 190);
    static readonly Color ColGold = Color.FromArgb(255, 205, 100);
    static readonly Color ColGreen = Color.FromArgb(120, 225, 160);
    static readonly Color ColCyan = Color.FromArgb(90, 220, 255);

    public ModSkinForm()
    {
        Text = "ModSkin Lab — เลือกปืนที่ถือ + skin ที่จะเห็น";
        StartPosition = FormStartPosition.CenterScreen;
        TopMost = true;
        ClientSize = new Size(900, 600);
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;
        MinimizeBox = false;
        BackColor = ColBg;
        ForeColor = ColFg;
        Font = new Font("Segoe UI", 9.5f);

        // ---------------- STEP 1: weapon you hold (target) ----------------
        var h1 = new Label
        {
            Text = "STEP 1 — ปืนที่คุณถืออยู่ในเกม (กระบอกนี้จะถูกเปลี่ยนหน้าตา)",
            Left = 14, Top = 14, Width = 860, Height = 24,
            Font = new Font("Segoe UI", 10.5f, FontStyle.Bold), ForeColor = ColCyan,
        };
        Controls.Add(h1);
        Controls.Add(new Label { Text = "ค้นหาปืนที่ถือ / held weapon:", Left = 14, Top = 42, AutoSize = true, ForeColor = ColDim });
        _filter.SetBounds(14, 64, 420, 26);
        _filter.TextChanged += (_, _) => FillWeapons();
        Controls.Add(_filter);

        var btnCurrent = new Button { Text = "Use current weapon (auto)", Left = 446, Top = 63, Width = 190, Height = 28 };
        btnCurrent.Click += (_, _) => AutoSelectCurrent(true);
        Controls.Add(btnCurrent);

        _weapon.SetBounds(14, 98, 560, 28);
        _weapon.SelectedIndexChanged += (_, _) => OnWeaponChanged();
        Controls.Add(_weapon);

        _targetLine.SetBounds(14, 132, 600, 22);
        _targetLine.ForeColor = ColGreen;
        Controls.Add(_targetLine);

        // ---------------- STEP 2: mod model you will see ----------------
        var h2 = new Label
        {
            Text = "STEP 2 — โมเดลที่จะเห็นแทน (skin .glb ใน mods\\)",
            Left = 14, Top = 166, Width = 860, Height = 24,
            Font = new Font("Segoe UI", 10.5f, FontStyle.Bold), ForeColor = ColCyan,
        };
        Controls.Add(h2);
        Controls.Add(new Label { Text = "เลือกไฟล์ mod (skin ที่จะเห็น):", Left = 14, Top = 194, AutoSize = true, ForeColor = ColDim });
        _mod.SetBounds(14, 216, 560, 28);
        _mod.SelectedIndexChanged += (_, _) => OnModChanged();
        Controls.Add(_mod);

        _srvSearch.SetBounds(14, 216, 170, 26);
        _srvSearch.TextChanged += (_, _) => FillServerWeapons();
        Controls.Add(_srvSearch);
        _srvWeapon.SetBounds(190, 216, 384, 28);
        _srvWeapon.SelectedIndexChanged += (_, _) => OnModChanged();
        Controls.Add(_srvWeapon);
        _useServer.CheckedChanged += (_, _) => ToggleServerMode();
        Controls.Add(_useServer);

        var btnReload = new Button { Text = "Reload mods", Left = 14, Top = 252, Width = 130, Height = 28 };
        btnReload.Click += (_, _) => { FillMods(null); OnWeaponChanged(); };
        Controls.Add(btnReload);
        var btnFolder = new Button { Text = "Open mods folder", Left = 152, Top = 252, Width = 150, Height = 28 };
        btnFolder.Click += (_, _) =>
        {
            try { if (Directory.Exists(ModSkin.Folder)) System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo("explorer.exe", ModSkin.Folder) { UseShellExecute = true }); } catch { }
        };
        Controls.Add(btnFolder);

        // ---------------- right: preview ----------------
        var pvHead = new Label { Text = "PREVIEW (rough)", Left = 600, Top = 14, Width = 286, Height = 22, Font = new Font("Segoe UI", 10.5f, FontStyle.Bold), ForeColor = ColFg };
        Controls.Add(pvHead);
        _preview.SetBounds(600, 42, 286, 190);
        Controls.Add(_preview);
        _previewCaption.SetBounds(600, 238, 286, 36);
        _previewCaption.ForeColor = ColDim;
        Controls.Add(_previewCaption);

        // ---------------- action row ----------------
        var btnApply = new Button { Text = "Apply mapping (live)", Left = 14, Top = 296, Width = 210, Height = 38, BackColor = Color.FromArgb(30, 90, 170), ForeColor = Color.White, FlatStyle = FlatStyle.Flat };
        btnApply.Click += (_, _) =>
        {
            if (_weapon.SelectedItem is Weapon w)
            {
                string value = null;
                if (_useServer.Checked)
                {
                    if (_srvWeapon.SelectedItem is Weapon sw) value = "server:assets/weapons/models/" + sw.Slug + ".glb";
                }
                else if (_mod.SelectedItem != null) value = _mod.SelectedItem.ToString();
                if (value != null && ModSkin.ApplyMapping(w.Slug, value))
                {
                    OnWeaponChanged();
                    string shown = value.StartsWith("server:", StringComparison.OrdinalIgnoreCase) ? "SERVER " + value[7..] : value;
                    _status.Text = $"SAVED: ถือ {w.Name} → เห็น {shown}  (ถ้าเกมโหลดโมเดลไปแล้ว ให้สลับปืน/Reload หน้า 1 ครั้ง)";
                }
                else _status.Text = "Apply failed — ดู log (modskin: ...)";
            }
            else _status.Text = "ต้องเลือกปืนที่ถือ (STEP 1) และ mod (STEP 2) ก่อน";
        };
        Controls.Add(btnApply);

        var btnRemove = new Button { Text = "Remove mapping", Left = 232, Top = 296, Width = 150, Height = 38 };
        btnRemove.Click += (_, _) =>
        {
            if (_weapon.SelectedItem is Weapon w)
            {
                bool ok = ModSkin.RemoveKey(w.Slug);
                OnWeaponChanged();
                _status.Text = ok ? $"REMOVED: {w.Slug} (กลับไปใช้โมเดลเดิมของเกม)" : $"ไม่มี mapping ของ {w.Slug}";
            }
        };
        Controls.Add(btnRemove);

        _enabled.SetBounds(14, 344, 240, 24);
        _enabled.Text = "ModSkin enabled (เปิด/ปิดการสลับ)";
        _enabled.Checked = ModSkin.Enabled;
        _enabled.CheckedChanged += (_, _) => { ModSkin.SetEnabled(_enabled.Checked); _status.Text = "ModSkin " + (ModSkin.Enabled ? "ENABLED" : "DISABLED"); };
        Controls.Add(_enabled);

        _status.SetBounds(14, 374, 860, 24);
        _status.ForeColor = ColGreen;
        Controls.Add(_status);

        _info.SetBounds(14, 402, 860, 74);
        _info.ForeColor = ColDim;
        Controls.Add(_info);

        var note = new Label
        {
            Text = "MODEL / ASSET ONLY — ค่าดาเมจ, recoil, rate of fire, spread, กระสุน, ข้อมูล server ไม่เปลี่ยน\n"
                 + "STEP 1 = ปืนที่ถือ (ถูกเปลี่ยน) · STEP 2 = หน้าตาที่จะเห็นแทน · หลัง Apply ต้องให้เกมโหลดโมเดลใหม่ (สลับปืน หรือ Ctrl+R)",
            Left = 14, Top = 482, Width = 860, Height = 44,
            ForeColor = ColGold,
        };
        Controls.Add(note);

        var close = new Button { Text = "Close", Left = 766, Top = 544, Width = 120, Height = 34, DialogResult = DialogResult.OK };
        Controls.Add(close);
        AcceptButton = null;
        CancelButton = close;

        LoadCatalog();
        FillWeapons();
        FillMods(null);
        OnWeaponChanged();
        Shown += (_, _) => AutoSelectCurrent(false);
    }

    void LoadCatalog()
    {
        try
        {
            string root = ModSkin.LabRoot;
            string cat = Path.Combine(root, "weapons-catalog.json");
            if (File.Exists(cat))
            {
                using var doc = JsonDocument.Parse(File.ReadAllText(cat));
                if (doc.RootElement.TryGetProperty("items", out var items) && items.ValueKind == JsonValueKind.Array)
                {
                    foreach (var it in items.EnumerateArray())
                    {
                        string slug = Str(it, "slug"), name = Str(it, "name"), path = Str(it, "path"), family = Str(it, "family");
                        int id = 0;
                        if (it.TryGetProperty("itemId", out var idv) && idv.ValueKind == JsonValueKind.Number) id = idv.GetInt32();
                        if (slug.Length == 0) continue;
                        _weapons.Add(new Weapon { Slug = slug, Name = name.Length > 0 ? name : slug, ItemId = id, Family = family, Path = path.Length > 0 ? path : "/assets/weapons/models/" + slug + ".glb" });
                    }
                }
            }
        }
        catch { }
        _weapons.Sort((a, b) => string.Compare(a.Name, b.Name, StringComparison.OrdinalIgnoreCase));
    }

    static string Str(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";

    void FillWeapons()
    {
        string q = _filter.Text.Trim();
        object keep = _weapon.SelectedItem;
        var shown = _weapons.Where(w => q.Length == 0
            || w.Name.Contains(q, StringComparison.OrdinalIgnoreCase)
            || w.Slug.Contains(q, StringComparison.OrdinalIgnoreCase)
            || w.ItemId.ToString().Contains(q)).ToList();
        _weapon.BeginUpdate();
        _weapon.Items.Clear();
        foreach (var w in shown) _weapon.Items.Add(w);
        _weapon.EndUpdate();
        if (keep is Weapon kw && shown.Contains(kw)) _weapon.SelectedItem = kw;
        else if (shown.Count > 0) _weapon.SelectedIndex = 0;
    }

    void FillMods(string select)
    {
        _mod.BeginUpdate();
        _mod.Items.Clear();
        foreach (var f in ModSkin.ListModFiles()) _mod.Items.Add(f);
        _mod.EndUpdate();
        if (select != null && _mod.Items.Contains(select)) _mod.SelectedItem = select;
        else if (_mod.Items.Count > 0) _mod.SelectedIndex = 0;
    }

    void ToggleServerMode()
    {
        bool on = _useServer.Checked;
        _mod.Visible = !on;
        _srvSearch.Visible = on;
        _srvWeapon.Visible = on;
        if (on) FillServerWeapons();
        OnModChanged();
    }

    void FillServerWeapons()
    {
        string q = _srvSearch.Text.Trim();
        object keep = _srvWeapon.SelectedItem;
        var shown = _weapons.Where(w => q.Length == 0
            || w.Name.Contains(q, StringComparison.OrdinalIgnoreCase)
            || w.Slug.Contains(q, StringComparison.OrdinalIgnoreCase)
            || w.ItemId.ToString().Contains(q)).ToList();
        _srvWeapon.BeginUpdate();
        _srvWeapon.Items.Clear();
        foreach (var w in shown) _srvWeapon.Items.Add(w);
        _srvWeapon.EndUpdate();
        if (keep is Weapon kw && shown.Contains(kw)) _srvWeapon.SelectedItem = kw;
        else if (shown.Count > 0) _srvWeapon.SelectedIndex = 0;
    }

    string CurrentStep2Value()
    {
        if (_useServer.Checked)
        {
            if (_srvWeapon.SelectedItem is Weapon sw) return "server:assets/weapons/models/" + sw.Slug + ".glb";
            return null;
        }
        return _mod.SelectedItem?.ToString();
    }

    string CurrentStep2Label()
    {
        if (_useServer.Checked)
        {
            if (_srvWeapon.SelectedItem is Weapon sw) return "server model: " + sw.Name + " (" + sw.Slug + ")";
            return "(ยังไม่เลือกโมเดล server)";
        }
        return _mod.SelectedItem?.ToString() ?? "(ยังไม่เลือก mod)";
    }

    void SelectMappedIntoUi(string mapped)
    {
        if (mapped == null) return;
        if (mapped.StartsWith("server:", StringComparison.OrdinalIgnoreCase))
        {
            if (!_useServer.Checked) { _useServer.Checked = true; }
            FillServerWeapons();
            string slug = Path.GetFileNameWithoutExtension(mapped[7..]);
            var sw = _weapons.FirstOrDefault(w => string.Equals(w.Slug, slug, StringComparison.OrdinalIgnoreCase));
            if (sw != null && _srvWeapon.Items.Contains(sw)) _srvWeapon.SelectedItem = sw;
        }
        else
        {
            if (_useServer.Checked) { _useServer.Checked = false; }
            if (_mod.Items.Contains(mapped)) _mod.SelectedItem = mapped;
        }
    }

    void OnWeaponChanged()
    {
        if (_weapon.SelectedItem is not Weapon w)
        {
            _targetLine.Text = "ยังไม่ได้เลือกปืนที่ถือ (STEP 1)";
            _info.Text = "";
            _preview.Image = null;
            return;
        }
        _targetLine.Text = $"ปืนที่ถือ (STEP 1 / target): {w.Name}  ·  slug {w.Slug}  ·  จะถูกเปลี่ยนหน้าตา";
        string mapped = ModSkin.MappingFor(w.Slug);
        if (mapped != null)
        {
            SelectMappedIntoUi(mapped);
            if (mapped.StartsWith("server:", StringComparison.OrdinalIgnoreCase))
                _status.Text = $"มี mapping แล้ว: {w.Name} → {mapped[7..]} (server asset)";
            else
                _status.Text = $"มี mapping แล้ว: ถือ {w.Name} → เห็น {mapped}";
        }
        else
        {
            _status.Text = "ยังไม่มี mapping ของปืนนี้ — เลือก mod (STEP 2) แล้วกด Apply mapping";
        }
        _info.Text = $"STEP 1 ปืนที่ถือ: {w.Slug} (itemId {w.ItemId}, family {w.Family})  →  เปลี่ยนไฟล์ /assets/weapons/models/{w.Slug}.glb\n"
                   + $"STEP 2 จะเห็นแทน: {CurrentStep2Label()}\n"
                   + $"config: {ModSkin.ConfigPath}  ·  rules: {ModSkin.RuleCount}  ·  enabled: {ModSkin.Enabled}";
        LoadPreview(w, mapped != null ? mapped : CurrentStep2Value());
    }

    void OnModChanged()
    {
        if (_weapon.SelectedItem is Weapon w)
        {
            string mapped = ModSkin.MappingFor(w.Slug);
            _info.Text = $"STEP 1 ปืนที่ถือ: {w.Slug} (itemId {w.ItemId}, family {w.Family})  →  เปลี่ยนไฟล์ /assets/weapons/models/{w.Slug}.glb\n"
                       + $"STEP 2 จะเห็นแทน: {CurrentStep2Label()}\n"
                       + $"config: {ModSkin.ConfigPath}  ·  rules: {ModSkin.RuleCount}  ·  enabled: {ModSkin.Enabled}";
            LoadPreview(w, mapped != null ? mapped : CurrentStep2Value());
        }
    }

    void LoadPreview(Weapon w, string modFile)
    {
        try
        {
            string root = ModSkin.LabRoot;
            string pic = null;
            string shownName = "(none)";
            if (!string.IsNullOrEmpty(modFile))
            {
                if (modFile.StartsWith("server:", StringComparison.OrdinalIgnoreCase))
                {
                    string srel = modFile[7..];
                    shownName = "server:" + srel;
                    string stem = Path.GetFileNameWithoutExtension(srel);
                    foreach (var cand in new[] { stem + ".png", stem + "-diff.png" })
                    {
                        string p = Path.Combine(root, "preview", cand);
                        if (File.Exists(p)) { pic = p; break; }
                    }
                }
                else
                {
                    string stem = Path.GetFileNameWithoutExtension(modFile);
                    shownName = modFile;
                    foreach (var cand in new[] { stem + ".png", stem + "-diff.png" })
                    {
                        string p = Path.Combine(root, "preview", cand);
                        if (File.Exists(p)) { pic = p; break; }
                    }
                }
            }
            _previewCaption.Text = "from: " + shownName;
            if (pic != null)
            {
                using var fs = new FileStream(pic, FileMode.Open, FileAccess.Read);
                var old = _preview.Image;
                _preview.Image = Image.FromStream(fs);
                old?.Dispose();
                return;
            }
            var bmp = new Bitmap(286, 190);
            using (var g = Graphics.FromImage(bmp))
            {
                g.Clear(Color.FromArgb(26, 32, 44));
                using var pen = new Pen(Color.FromArgb(80, 140, 220), 2);
                g.DrawRectangle(pen, 1, 1, bmp.Width - 3, bmp.Height - 3);
                using var f1 = new Font("Segoe UI", 12f, FontStyle.Bold);
                using var f2 = new Font("Segoe UI", 8.5f);
                using var b1 = new SolidBrush(Color.FromArgb(230, 238, 250));
                using var b2 = new SolidBrush(Color.FromArgb(140, 160, 190));
                g.DrawString(w.Name, f1, b1, 12, 28);
                g.DrawString("held: " + w.Slug, f2, b2, 12, 62);
                g.DrawString("will look like: " + shownName, f2, b2, 12, 86);
                g.DrawString("(ใส่ <ชื่อmod>.png ใน preview\\ เพื่อโชว์รูปจริง)", f2, b2, 12, 152);
            }
            var old2 = _preview.Image;
            _preview.Image = bmp;
            old2?.Dispose();
        }
        catch { }
    }

    /// <summary>Read the weapon the player is holding (HUD dataset id, sim ctx weaponId, or latest weapon .glb requested).</summary>
    void AutoSelectCurrent(bool announce)
    {
        string id = DetectCurrentWeaponId();
        if (string.IsNullOrEmpty(id))
        {
            if (announce) _status.Text = "อ่านปืนที่ถือไม่ได้ (เกมยังไม่ attached/ready?) — เลือกใน STEP 1 เองได้เลย";
            return;
        }
        Weapon hit = _weapons.FirstOrDefault(w => w.ItemId.ToString() == id)
                     ?? _weapons.FirstOrDefault(w => string.Equals(w.Slug, id, StringComparison.OrdinalIgnoreCase));
        if (hit == null)
        {
            if (announce) _status.Text = $"ปืนที่ได้ id '{id}' ไม่อยู่ในรายชื่อลูกซอง — เลือกเองใน STEP 1";
            return;
        }
        _filter.Text = "";
        FillWeapons();
        _weapon.SelectedItem = hit;
        OnWeaponChanged();
        _status.Text = $"ตรวจพบปืนที่ถือ: {hit.Name} ({hit.Slug}) — เลือก mod ใน STEP 2 แล้วกด Apply";
    }

    static string DetectCurrentWeaponId()
    {
        try
        {
            var eval = Program.PageEval;
            if (eval == null) return "";
            string js = @"(function(){
              try { var h = document.querySelector('.hud-weapon-art'); if (h && h.dataset && h.dataset.id) return String(h.dataset.id); } catch(e){}
              try { var st = globalThis[Symbol.for('sffx.state')]; var c = st && st.ctx;
                    var sim = c ? (typeof c.sim === 'function' ? c.sim() : c.sim) : null;
                    var w = sim && (sim.weaponId || sim.wid); if (w) return String(w); } catch(e){}
              try { var e = performance.getEntriesByType('resource') || [];
                    for (var i = e.length - 1; i >= 0; i--) {
                      var n = String(e[i].name || '');
                      var m = n.match(/\/assets\/weapons\/models\/([A-Za-z0-9_-]+)\.glb/i);
                      if (m) return m[1];
                    } } catch(e){}
              return '';
            })()";
            string v = eval(js);
            if (string.IsNullOrEmpty(v)) return "";
            v = v.Trim().Trim('"');
            return v == "''" || v == "null" || v == "undefined" ? "" : v;
        }
        catch { return ""; }
    }
}

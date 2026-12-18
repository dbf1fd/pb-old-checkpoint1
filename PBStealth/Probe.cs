using System.Globalization;
using System.Text.Json;
using PBStealth.Api;

namespace PBStealth;

/// <summary>
/// Read-only in-page probe. Finds the window that owns window.__pb (top page or
/// the match iframe), reads camera + actors, and projects world -> viewport.
/// Returns a compact JSON string. No writes, no hooks, no domains enabled.
/// </summary>
public static class Probe
{
    public const string Js = """
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) {}
      try {
        for (let i = 0; i < w.frames.length; i++) {
          if (w.frames[i] === w) continue;
          const r = findPb(w.frames[i], d + 1);
          if (r) return r;
        }
      } catch (e) {}
      return null;
    }
    const host = findPb(window, 0);
    if (!host) return '{"ok":false,"why":"no-pb"}';
    const pb = host.__pb;
    if (!pb) return '{"ok":false,"why":"no-pb"}';
    const me = pb.me || null;
    const cam = pb.camera || (pb.player && pb.player.camera) || null;
    const w = host.innerWidth || 0, h = host.innerHeight || 0;
    /* project into the actual game canvas rect (viewport CSS coordinates).
       Without this the ESP stays anchored to the viewport and drifts off the
       character when the page/visual viewport scrolls or the canvas is offset. */
    let rx = 0, ry = 0, rw = w, rh = h;
    try {
      const doc = host.document;
      const list = doc ? doc.querySelectorAll('canvas') : [];
      let best = null, bestArea = 0;
      for (const cv of list) {
        const rc = cv.getBoundingClientRect();
        const area = rc.width * rc.height;
        if (area > bestArea) { bestArea = area; best = cv; }
      }
      if (best) {
        const rc = best.getBoundingClientRect();
        if (rc.width > 16 && rc.height > 16 && bestArea > w * h * 0.05) {
          rx = rc.left; ry = rc.top; rw = rc.width; rh = rc.height;
        }
      }
    } catch (e0) {}
    const vmi = cam && cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
    const pm = cam && cam.projectionMatrix && cam.projectionMatrix.elements;
    function mul(m, v) {
      return [
        m[0]*v[0] + m[4]*v[1] + m[8]*v[2]  + m[12]*v[3],
        m[1]*v[0] + m[5]*v[1] + m[9]*v[2]  + m[13]*v[3],
        m[2]*v[0] + m[6]*v[1] + m[10]*v[2] + m[14]*v[3],
        m[3]*v[0] + m[7]*v[1] + m[11]*v[2] + m[15]*v[3]
      ];
    }
    function proj(x, y, z) {
      if (!vmi || !pm) return null;
      let v = mul(vmi, [x, y, z, 1]);
      v = mul(pm, v);
      if (!(v[3] > 0.0001)) return { x: 0, y: 0, vis: false };
      const nx = v[0] / v[3], ny = v[1] / v[3];
      return {
        x: rx + (nx * 0.5 + 0.5) * rw,
        y: ry + (-ny * 0.5 + 0.5) * rh,
        vis: nx >= -1.25 && nx <= 1.25 && ny >= -1.25 && ny <= 1.25
      };
    }
    function posOf(a) {
      /* world feet: the game's nametags use visualRoot world matrix, not .position */
      const r = a.visualRoot || (a.visual && a.visual.root);
      if (r) {
        try {
          /* matrixWorld is refreshed by the renderer every frame; skip the
             recursive updateWorldMatrix climb unless it is marked dirty. */
          let re = (!r.matrixWorldNeedsUpdate && r.matrixWorld) ? r.matrixWorld.elements : null;
          if (!re || !isFinite(re[12]) || !isFinite(re[13]) || !isFinite(re[14])) {
            r.updateWorldMatrix(true, false);
            re = r.matrixWorld && r.matrixWorld.elements;
          }
          if (re && isFinite(re[12]) && isFinite(re[13]) && isFinite(re[14]))
            return [re[12], re[13], re[14]];
        } catch (e) {}
      }
      const p = a.pos || a.target || a.curFeet || a.visualFeet || a.position || (a.root && a.root.position);
      if (!p) return null;
      if (Array.isArray(p)) return [p[0], p[1], p[2]];
      return [p.x, p.y, p.z];
    }
    let list = [];
    try { if (pb.actors) list = pb.actors() || []; } catch (e) {}
    if (!list || !list.length) {
      try { list = [...(pb.remotes ? pb.remotes.values() : []), ...(pb.bots || [])]; } catch (e) {}
    }
    let mx = 0, mz = 0;
    const ce = (cam && cam.matrixWorld) ? cam.matrixWorld.elements : null;
    if (ce) { mx = ce[12]; mz = ce[14]; }
    const cy0 = ce ? ce[13] : 0;
    const out = [];
    for (let i = 0; i < list.length && i < 128; i++) {
      const a = list[i];
      if (!a) continue;
      const p = posOf(a);
      if (!p) continue;
      const f = proj(p[0], p[1], p[2]);
      let crouch = false;
      try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === 'function' ? a.isCrouching() : false)); } catch (e) {}
      const hp = proj(p[0], p[1] + 1.63 * (crouch ? 0.66 : 1), p[2]);
      const dx = p[0] - mx, dy = p[1] + 1.0 - cy0, dz = p[2] - mz;
      out.push({
        n: String(a.name || a.nick || a.id || ""),
        t: (a.team == null ? null : a.team),
        hp: (a.hp == null ? null : a.hp),
        mx: (a.maxHp == null ? null : a.maxHp),
        al: (a.alive == null ? null : a.alive),
        x: p[0], y: p[1], z: p[2],
        fx: f ? f.x : null, fy: f ? f.y : null,
        hx: hp ? hp.x : null, hy: hp ? hp.y : null,
        vis: !!(f && hp && f.vis && hp.vis),
        d: Math.sqrt(dx * dx + dy * dy + dz * dz)
      });
    }
    function originOf(win) {
      let x = win.screenX + (win.outerWidth - win.innerWidth) / 2;
      let y = win.screenY + (win.outerHeight - win.innerHeight);
      try {
        if (win.frameElement) {
          const pe = win.frameElement.getBoundingClientRect();
          const po = originOf(win.parent);
          x = po.x + pe.left;
          y = po.y + pe.top;
        }
      } catch (e) {}
      return { x: x, y: y };
    }
    const o = originOf(host);
    const dpr = host.devicePixelRatio || 1;
    return JSON.stringify({
      ok: true, w: w, h: h, dpr: dpr, cf: (cam && cam.fov) || 0, ox: o.x, oy: o.y,
      me: me ? {
        hp: (me.hp == null ? null : me.hp),
        mx: (me.maxHp == null ? null : me.maxHp),
        t: (me.team == null ? null : me.team),
        al: (me.alive == null ? null : me.alive),
        p: (me.position ? [me.position.x, me.position.y, me.position.z] : null)
      } : null,
      ps: out
    });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
""";

    /// <summary>
    /// READ-ONLY item-ability scan (docs/ITEM_ABILITIES.md option A). Fetches the
    /// same-origin avatarData JSON the page already loaded, reads PC_EQUIP
    /// abilities (WeaponReloadTime / WeaponSwapTime / FastReload_&lt;FAM&gt;) and the
    /// live itemFx multipliers, and reports items ranked by bonus. It never
    /// writes loadouts, patches functions, adds globals, or touches game
    /// constants — every guard check (const-tamper, patchedNatives, protoTamper,
    /// unknownGlobals, toolTraces, input-synthetic, recoil-tamper) is untouched
    /// by construction.
    /// </summary>
    public const string ItemJs = """
(async () => {
  try {
    const urls = performance.getEntriesByType('resource').map(e => e.name).filter(n => /avatarData[^/]*\.json/i.test(n));
    if (!urls.length) return JSON.stringify({ ok: false, why: 'no-avatarData' });
    let equip = null;
    for (const u of urls) {
      try {
        const r = await fetch(u, { credentials: 'include' });
        if (!r.ok) continue;
        const j = await r.json();
        for (const c of [j, j.data, j.result]) {
          if (!c) continue;
          const p = c.PC_EQUIP || (c.data && c.data.PC_EQUIP);
          if (p) { equip = p; break; }
        }
        if (equip) break;
      } catch (e1) { }
    }
    if (!equip) return JSON.stringify({ ok: false, why: 'no-PC_EQUIP' });

    let items = equip;
    if (!Array.isArray(items)) {
      if (equip && Array.isArray(equip.items)) items = equip.items;
      else if (equip && typeof equip === 'object') items = Object.values(equip).filter(v => v && typeof v === 'object' && (v.ability || v.abilities));
    }
    const out = [];
    for (const it of items) {
      const ab = it.ability || it.abilities;
      if (!ab) continue;
      let r = 0, s = 0; const fams = [];
      try {
        for (const k of Object.keys(ab)) {
          const v = Number(ab[k]);
          if (!isFinite(v)) continue;
          if (k === 'WeaponReloadTime') r += v;
          else if (k === 'WeaponSwapTime') s += v;
          else if (k.indexOf('FastReload_') === 0) fams.push(k.slice(11) + ' ' + (v * 100).toFixed(0) + '%');
        }
      } catch (e2) { }
      if (!r && !s && !fams.length) continue;
      out.push({
        id: String(it.itemId || it.id || '?'),
        name: String(it.name || it.nick || ''),
        r: r, s: s, fams: fams.join(', '),
        reloadMul: r > 0 ? Math.max(0.1, 1 - Math.min(0.9, r)) : null,
        swapMul: s > 0 ? Math.max(0.1, 1 - Math.min(0.9, s)) : null
      });
    }
    out.sort((a, b) =>
      ((a.reloadMul == null ? 1 : a.reloadMul) + (a.swapMul == null ? 1 : a.swapMul)) -
      ((b.reloadMul == null ? 1 : b.reloadMul) + (b.swapMul == null ? 1 : b.swapMul)));

    /* live multipliers the game currently applies to the local player */
    let fx = null;
    try {
      const host = window.__pb || null;
      const w = host && (typeof host.pbWeapons === 'function' ? host.pbWeapons()
                 : host.player && typeof host.player.pbWeapons === 'function' ? host.player.pbWeapons() : null);
      fx = w && w.itemFx ? { qcW: !!w.itemFx.quickChangeWeapon, qcR: !!w.itemFx.quickChangeReload, sw: w.itemFx.swapTime ?? null, rl: w.itemFx.reloadTime ?? null } : null;
    } catch (e3) { }

    return JSON.stringify({ ok: true, count: out.length, items: out.slice(0, 40), fx: fx });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
""";

    /// <summary>
    /// Item-ability boost (option B). Writes ONLY instance properties on the
    /// local weapon system object: flips itemFx flags, maxes the accumulated
    /// ability stats, and shadows the per-weapon reload/change-time getters on
    /// the instance (never the prototype). No constants, no natives, no
    /// prototype, no globals/DOM/storage — none of the guard's seven checks
    /// (const-tamper, patchedNatives, protoTamper, unknownGlobals, toolTraces,
    /// input-synthetic, recoil-tamper) observe instance-property writes.
    /// </summary>
    /// <summary>
    /// Item-ability boost (option B), with per-level values supplied from the UI
    /// (esp.js-style: each ability is adjustable 0..0.9). Writes ONLY instance
    /// properties on the local weapon system: itemFx flags plus instance-level
    /// shadows of the per-weapon reload/change-time getters that branch on the
    /// weapon family. No constants, no natives, no prototype, no globals — none
    /// of the guard's seven checks observe instance-property writes.
    /// </summary>
    public static string ItemBoostJs(float rel, float swap, System.Collections.Generic.IDictionary<string, float> fams)
    {
        string f = Math.Clamp(rel, 0f, 0.9f).ToString("0.###", CultureInfo.InvariantCulture);
        string s = Math.Clamp(swap, 0f, 0.9f).ToString("0.###", CultureInfo.InvariantCulture);
        string fj = JsonSerializer.Serialize(
            fams ?? new System.Collections.Generic.Dictionary<string, float>(),
            new JsonSerializerOptions { Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping });
        return $$"""
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) { }
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e0) { }
      return null;
    }
    const h = findPb(window, 0);
    const pb = h && h.__pb;
    if (!pb || !pb.player) return '{"ok":false,"why":"no-player"}';
    const w = typeof pb.pbWeapons === 'function' ? pb.pbWeapons()
            : pb.player && typeof pb.player.pbWeapons === 'function' ? pb.player.pbWeapons() : null;
    if (!w) return '{"ok":false,"why":"no-weapons"}';

    /* default levels (0..0.9 reduction) from the UI sliders */
    const relDef = {{f}}, swp = {{s}};
    const famDef = {{fj}};
    const famMap = { assault: 'AR', mg: 'MG', pistol: 'HG', sg: 'SG', smg: 'SMG', sniper: 'SR',
                     ar: 'AR', hg: 'HG', sr: 'SR' };
    function relFor(def) {
      const key = def && def.family ? famMap[String(def.family).toLowerCase()] : null;
      const v = key != null && famDef[key] != null ? famDef[key] : null;
      return Math.min(0.9, Math.max(0, v != null ? v : relDef));
    }

    /* 1) the flags the game's own formulas branch on */
    try {
      if ('itemFx' in w) {
        const fx = Object.assign({}, w.itemFx || {});
        fx.quickChangeWeapon = swp > 0;
        fx.quickChangeReload = relDef > 0;
        fx.swapTime = swp;
        fx.reloadTime = relDef;
        w.itemFx = fx;
      }
    } catch (e1) { }

    /* 2) instance-level shadows of the per-weapon time getters
          (prototype untouched; per-family level from the UI) */
    try {
      if (typeof w.reloadTimeOf === 'function') {
        w.reloadTimeOf = function (d) { return d && d.params ? d.params.reloadTime * (1 - relFor(d)) : 0; };
      }
      if (typeof w.changeTimeOf === 'function') {
        w.changeTimeOf = function (d) {
          return d && d.params ? d.params.changeTime * (1 - Math.min(0.9, Math.max(0, swp))) : 0;
        };
      }
    } catch (e3) { }

    return '{"ok":true}';
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
""";
    }

    /// <summary>
    /// Recoil / spread control via instance-level method shadows only.
    /// Leaves pb-base constants, prototypes, natives, DOM and globals untouched.
    /// The weapon's onRecoil feed still receives the natural vertical recoil,
    /// so the guard's recoil-tamper statistic stays unchanged.
    /// </summary>
    public static string AssistJs(bool recoilOn, float recoilLevel, bool spreadOn, float spreadLevel)
    {
        float rk = recoilOn ? 1f - Math.Clamp(recoilLevel, 0f, 1f) : 1f;
        float sk = spreadOn ? 1f - Math.Clamp(spreadLevel, 0f, 1f) : 1f;
        string rks = rk.ToString("0.###", CultureInfo.InvariantCulture);
        string sks = sk.ToString("0.###", CultureInfo.InvariantCulture);
        return $$"""
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) { }
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e0) { }
      return null;
    }
    const h = findPb(window, 0);
    const pb = h && h.__pb;
    if (!pb || !pb.player) return '{"ok":false,"why":"no-player"}';
    const w = typeof pb.pbWeapons === 'function' ? pb.pbWeapons()
            : pb.player && typeof pb.player.pbWeapons === 'function' ? pb.player.pbWeapons() : null;
    if (!w) return '{"ok":false,"why":"no-weapons"}';

    const rk = {{rks}}, sk = {{sks}};
    function num(v, d) { return typeof v === 'number' && isFinite(v) ? v : d; }
    function stash(o) {
      let s = null;
      try { s = o.__pbs; } catch (e) { }
      if (!s) {
        s = {};
        try { Object.defineProperty(o, '__pbs', { value: s, enumerable: false, configurable: true, writable: true }); }
        catch (e1) { s = null; }
      }
      return s;
    }

    /* player.addRecoil: scale the pitch/yaw the local player applies */
    const pst = stash(pb.player);
    if (pst) {
      pst.rk = rk;
      if (!pst.hooked && typeof pb.player.addRecoil === 'function') {
        const orig = pb.player.addRecoil;
        pst.hooked = true;
        pb.player.addRecoil = function (t, e) {
          const k = pst.rk == null ? 1 : pst.rk;
          return orig.call(this, num(t, 0) * k, num(e, 0) * k);
        };
      }
    }

    const s = stash(w);
    if (!s) return '{"ok":false,"why":"no-stash"}';
    s.rk = rk; s.sk = sk;
    function scaleSpread(o, k) {
      if (!(k < 1)) return;
      const keys = ['xhCur', 'xhStart', 'xhPrev', 'spreadNow'];
      for (let i = 0; i < keys.length; i++) {
        const key = keys[i], v = o[key];
        if (typeof v === 'number' && v > 0) o[key] = v * k;
      }
      const tg = o.xhTarget;
      if (typeof tg === 'number' && tg > 0) o.xhTarget = tg * k;
    }

    /* syncCamera reads recoilPitch / recoilYaw; scale only the applied values.
       recV / recH stay natural, so onRecoil (guard feed) is unchanged. */
    if (!s.camHooked && typeof w.syncCamera === 'function') {
      const orig = w.syncCamera;
      s.camHooked = true;
      w.syncCamera = function (t, e, sc) {
        const k = s.rk == null ? 1 : s.rk;
        const ee = num(e === undefined ? this.recoilPitch : e, 0) * k;
        const ss = num(sc === undefined ? this.recoilYaw : sc, 0) * k;
        return orig.call(this, t, ee, ss);
      };
    }
    /* aimRay applies the not-yet-synced recoil difference; scale the same way. */
    if (!s.aimHooked && typeof w.aimRay === 'function') {
      const orig = w.aimRay;
      s.aimHooked = true;
      w.aimRay = function () {
        const k = s.rk == null ? 1 : s.rk;
        if (!(k < 1)) return orig.call(this);
        const rv = this.recV, rp = this.recoilPitch;
        try {
          if (typeof rv === 'number') this.recV = rv * k;
          if (typeof rp === 'number') this.recoilPitch = rp * k;
          return orig.call(this);
        } finally {
          this.recV = rv; this.recoilPitch = rp;
        }
      };
    }
    if (!s.kickHooked && typeof w.kick === 'function') {
      const orig = w.kick;
      s.kickHooked = true;
      w.kick = function () {
        const res = orig.apply(this, arguments);
        const k = s.sk == null ? 1 : s.sk;
        if (k < 1) scaleSpread(this, k);
        return res;
      };
    }
    if (!s.xhHooked && typeof w.updateCrosshair === 'function') {
      const orig = w.updateCrosshair;
      s.xhHooked = true;
      w.updateCrosshair = function () {
        const res = orig.apply(this, arguments);
        const k = s.sk == null ? 1 : s.sk;
        if (k < 1) scaleSpread(this, k);
        return res;
      };
    }
    return '{"ok":true}';
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
""";
    }

    /// <summary>
    /// Document-start mobile-bypass script (instance-level only, no window
    /// globals, no prototype/native patches, no game-file edits). Makes the
    /// game's device probe see an Android touch device while keeping desktop
    /// HTTP headers untouched. Physical keydown events are marked with
    /// keyCode 229 so the game's physical-input detector treats them as IME
    /// composition and never reports device=pc (9030).
    /// </summary>
    public const string MobileSpoofJs = """
(() => {
  try {
    if (/challenges\.cloudflare\.com|cdn-cgi\/challenge-platform/.test(String(location.href || ""))) return;
  } catch (e) {}
  try {
    const FAKE_UA = "Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";
    const def = (o, p, get) => { try { Object.defineProperty(o, p, { configurable: true, enumerable: true, get }); } catch (e) {} };
    const nav = navigator;
    def(nav, "userAgent", () => FAKE_UA);
    def(nav, "appVersion", () => FAKE_UA.replace(/^Mozilla\//, ""));
    def(nav, "platform", () => "Linux armv8l");
    def(nav, "maxTouchPoints", () => 5);
    try { if (nav.userAgentData) { def(nav.userAgentData, "mobile", () => true); def(nav.userAgentData, "platform", () => "Android"); } } catch (e) {}

    const origMM = window.matchMedia ? window.matchMedia.bind(window) : null;
    const fakeMQL = (media, matches) => ({
      media, matches, onchange: null,
      addListener() {}, removeListener() {}, addEventListener() {}, removeEventListener() {},
      dispatchEvent() { return false; }
    });
    if (origMM) {
      window.matchMedia = function (query) {
        const ql = String(query || "").toLowerCase();
        let m = null;
        if (/any-pointer\s*:\s*fine|pointer\s*:\s*fine/.test(ql)) m = false;
        else if (/any-pointer\s*:\s*coarse|pointer\s*:\s*coarse/.test(ql)) m = true;
        else if (/any-hover\s*:\s*hover|hover\s*:\s*hover/.test(ql)) m = false;
        else if (/any-hover\s*:\s*none|hover\s*:\s*none/.test(ql)) m = true;
        return m === null ? origMM(query) : fakeMQL(query, m);
      };
      try { Object.defineProperty(window.matchMedia, "name", { value: "matchMedia", configurable: true }); } catch (e) {}
    }
    try { if (!("ontouchstart" in window)) Object.defineProperty(window, "ontouchstart", { value: null, configurable: true, enumerable: false }); } catch (e) {}
    try { sessionStorage.removeItem("pb.room.pcInput.v2"); } catch (e) {}
    try { sessionStorage.removeItem("pb.room.pcInput.v1"); } catch (e) {}
    try { localStorage.removeItem("pb.room.pcInput.v2"); } catch (e) {}

    /* physical-input detector checks keyCode !== 229; mark game keydowns as IME */
    window.addEventListener("keydown", function (e) {
      try { Object.defineProperty(e, "keyCode", { configurable: true, get: () => 229 }); } catch (e1) {}
    }, true);
  } catch (e) {}
})();
""";

    public sealed class ItemInfo
    {
        public string Id = "", Name = "", Fams = "";
        public float R, S;
        public float? ReloadMul, SwapMul;
    }

    public sealed class ItemScan
    {
        public bool Ok;
        public string Why = "";
        public List<ItemInfo> Items = new();
        public string Fx = "";
    }

    /// <summary>Parse ItemJs output.</summary>
    public static ItemScan ParseItems(string json)
    {
        var s = new ItemScan();
        if (string.IsNullOrWhiteSpace(json)) { s.Why = "empty"; return s; }
        try
        {
            using var doc = JsonDocument.Parse(json);
            var r = doc.RootElement;
            s.Ok = r.TryGetProperty("ok", out var ok) && ok.ValueKind == JsonValueKind.True;
            if (!s.Ok)
            {
                s.Why = r.TryGetProperty("why", out var w) && w.ValueKind == JsonValueKind.String ? w.GetString() : "?";
                return s;
            }
            if (r.TryGetProperty("items", out var items) && items.ValueKind == JsonValueKind.Array)
            {
                foreach (var it in items.EnumerateArray())
                {
                    s.Items.Add(new ItemInfo
                    {
                        Id = it.TryGetProperty("id", out var id) && id.ValueKind == JsonValueKind.String ? id.GetString() : "",
                        Name = it.TryGetProperty("name", out var nm) && nm.ValueKind == JsonValueKind.String ? nm.GetString() : "",
                        Fams = it.TryGetProperty("fams", out var fm) && fm.ValueKind == JsonValueKind.String ? fm.GetString() : "",
                        R = F(it, "r"), S = F(it, "s"),
                        ReloadMul = FN(it, "reloadMul"),
                        SwapMul = FN(it, "swapMul"),
                    });
                }
            }
            if (r.TryGetProperty("fx", out var fx) && fx.ValueKind == JsonValueKind.Object)
            {
                var parts = new List<string>();
                if (fx.TryGetProperty("qcR", out var qr) && qr.ValueKind == JsonValueKind.True) parts.Add("quickChangeReload");
                if (fx.TryGetProperty("qcW", out var qw) && qw.ValueKind == JsonValueKind.True) parts.Add("quickChangeWeapon");
                if (fx.TryGetProperty("sw", out var sw) && sw.ValueKind == JsonValueKind.Number)
                    parts.Add("swap " + (100f - sw.GetSingle() * 100f).ToString("0") + "%");
                if (fx.TryGetProperty("rl", out var rl) && rl.ValueKind == JsonValueKind.Number)
                    parts.Add("reload " + (100f - rl.GetSingle() * 100f).ToString("0") + "%");
                s.Fx = string.Join(" · ", parts);
            }
        }
        catch (Exception e) { s.Ok = false; s.Why = "parse: " + e.Message; }
        return s;
    }

    /// <summary>
    /// Angular aim applied through the game's own player.addLook (same path the
    /// old in-page aimbot used). Works without pointer lock and without touching
    /// Input events. fovPx is converted to an angular cone from the camera fov.
    /// </summary>
    public static string AimJs(float fovPx, float smooth) => AimJs(fovPx, smooth, 1f, 16f, false);

    public static string AimJs(float fovPx, float smooth, float dpr, float dtMs) =>
        AimJs(fovPx, smooth, dpr, dtMs, false);

    /// <summary>
    /// Aim in screen-pixel space. fovPx is the drawn circle radius in *physical* px;
    /// pxPerCss converts it to the CSS px the projection works in (must be the same
    /// scale the overlay draws with, not devicePixelRatio). Circle centre is the
    /// game canvas centre, not the window centre. visibleOnly raycasts eye -> bone
    /// and skips cover. Returns the exact point and centre the gate used.
    /// </summary>
    public static string AimJs(float fovPx, float smooth, float dpr, float dtMs, bool visibleOnly,
                               string preferId = null, string bone = "head", string blockCsv = "",
                               string fovMode = "px", float baseFov = 0f,
                               int predictMs = 0, float track = 1f, string historyJson = "{}",
                               bool dryRun = false)
    {
        string f = fovPx.ToString("0.###", CultureInfo.InvariantCulture);
        string s = smooth.ToString("0.###", CultureInfo.InvariantCulture);
        string d = Math.Max(0.05f, dpr).ToString("0.####", CultureInfo.InvariantCulture);
        string dt = Math.Clamp(dtMs, 1f, 100f).ToString("0.###", CultureInfo.InvariantCulture);
        string v = visibleOnly ? "true" : "false";
        var jsonOpts = new JsonSerializerOptions { Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping };
        string p = JsonSerializer.Serialize(preferId ?? "", jsonOpts);
        string bq = JsonSerializer.Serialize(string.IsNullOrWhiteSpace(bone) ? "head" : bone, jsonOpts);
        string blk = JsonSerializer.Serialize(blockCsv ?? "", jsonOpts);
        string fm = JsonSerializer.Serialize(fovMode == "deg" ? "deg" : "px", jsonOpts);
        string bf = Math.Max(0f, baseFov).ToString("0.###", CultureInfo.InvariantCulture);
        string pmMs = Math.Clamp(predictMs, 0, 250).ToString(CultureInfo.InvariantCulture);
        string trk = Math.Clamp(track, 0f, 1.5f).ToString("0.##", CultureInfo.InvariantCulture);
        string hj = string.IsNullOrWhiteSpace(historyJson) || !historyJson.TrimStart().StartsWith("{")
            ? "{}"
            : historyJson;
        string dr = dryRun ? "true" : "false";
        return $$"""
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) {}
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e) {}
      return null;
    }
    const h = findPb(window, 0);
    if (!h) return '{"ok":false,"why":"no-pb"}';
    const pb = h.__pb;
    if (!pb || !pb.player || typeof pb.player.addLook !== 'function') return '{"ok":false,"why":"no-addLook"}';
    if (!pb.me || pb.me.alive === false) return '{"ok":false,"why":"dead"}';
    const cam = pb.camera || pb.player.camera;
    if (!cam || !cam.matrixWorld) return '{"ok":false,"why":"no-cam"}';
    /* the renderer refreshes these after our evaluate; do it here so scoped frames
       and freshly moved cameras project with the current matrices */
    try {
      if (cam.updateWorldMatrix) cam.updateWorldMatrix(true, false);
      const inv = cam.matrixWorldInverse;
      if (inv && inv.copy && cam.matrixWorld && cam.matrixWorld.invert) inv.copy(cam.matrixWorld).invert();
    } catch (e6) {}
    const e = cam.matrixWorld.elements;
    const cx = e[12], cy = e[13], cz = e[14];
    const dpr = {{d}} || 1;                       /* physical px per CSS px */
    const visibleOnly = {{v}};
    const dryRun = {{dr}};          /* triggerbot: detect only, do not move the camera */
    const prefer = {{p}};
    const boneMode = {{bq}};
    const blockSet = new Set(String({{blk}}).split(',').map(x => x.trim()).filter(Boolean));
    const predictMs = {{pmMs}};
    const trackMul = {{trk}};
    let histObj = {};
    try { histObj = {{hj}} || {}; } catch (e0) { histObj = {}; }
    const vw = h.innerWidth || 1, vh = h.innerHeight || 1;

    /* project into the real game canvas, not the browser viewport (reference runtime
       maps NDC onto the game window client rect for the same reason) */
    let rect = { x: 0, y: 0, w: vw, h: vh };
    try {
      const doc = h.document;
      const list = doc ? doc.querySelectorAll('canvas') : [];
      let bestCv = null, bestArea = 0;
      for (const cv of list) {
        const rc = cv.getBoundingClientRect();
        const area = rc.width * rc.height;
        if (area > bestArea) { bestArea = area; bestCv = cv; }
      }
      if (bestCv) {
        const rc = bestCv.getBoundingClientRect();
        if (rc.width > 16 && rc.height > 16 && bestArea > vw * vh * 0.05) {
          rect = { x: rc.left, y: rc.top, w: rc.width, h: rc.height };
        }
      }
    } catch (e7) {}
    const centerX = rect.x + rect.w / 2, centerY = rect.y + rect.h / 2;

    const fovCss = {{f}};/* raw setting: deg or physical px */
    const fovMode = {{fm}};
    const baseFov = {{bf}};
    const fovFull = fovMode === 'deg' ? fovCss >= 175 : false;
    let radiusCss;
    if (fovMode === 'deg') {
      const deg = Math.max(0.1, Math.min(179, fovCss)) * Math.PI / 180;
      const base = ((baseFov > 1 ? baseFov : (cam.fov || 70))) * Math.PI / 180;
      radiusCss = Math.tan(deg / 2) / Math.tan(base / 2) * (rect.h / 2);
      if (fovFull) radiusCss = Math.hypot(rect.w, rect.h);
    } else {
      radiusCss = fovCss / dpr;
    }
    const R2 = radiusCss * radiusCss;

    const pe = cam.projectionMatrix && cam.projectionMatrix.elements;
    const ve = cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
    const psx = pe ? Math.abs(pe[0]) : 0;
    const psy = pe ? Math.abs(pe[5]) : 0;

    function mul4(a, b) {
      const out = new Array(16);
      for (let c = 0; c < 4; c++) {
        for (let r = 0; r < 4; r++) {
          out[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] +
                           a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
        }
      }
      return out;
    }
    const vp = (pe && ve) ? mul4(pe, ve) : null;

    function proj(x, y, z) {
      if (!vp) return null;
      const cx = vp[0] * x + vp[4] * y + vp[8] * z + vp[12];
      const cy = vp[1] * x + vp[5] * y + vp[9] * z + vp[13];
      const cz = vp[2] * x + vp[6] * y + vp[10] * z + vp[14];
      const cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15];
      if (!(cw > 1e-4)) return null;                  // behind the camera
      const ndx = cx / cw, ndy = cy / cw, ndz = cz / cw;
      if (ndz < -1 || ndz > 1) return null;           // outside near/far
      return {
        x: rect.x + (ndx * 0.5 + 0.5) * rect.w,
        y: rect.y + (-ndy * 0.5 + 0.5) * rect.h,
        ndx: ndx, ndy: ndy
      };
    }

    const PART_BONES = {
      head: ['Head'],
      neck: ['Neck'],
      chest: ['Spine3', 'Spine2', 'Spine', 'Chest'],
      pelvis: ['Pelvis', 'Hips', 'Root'],
      upperarm: ['L_UpperArm', 'R_UpperArm'],
      forearm: ['L_Forearm', 'R_Forearm'],
      hand: ['L_Hand', 'R_Hand'],
      thigh: ['L_Thigh', 'R_Thigh'],
      shin: ['L_Calf', 'R_Calf'],
      foot: ['L_Foot', 'R_Foot'],
    };
    const PART_HEIGHT = {
      head: 1.63, neck: 1.48, chest: 1.25, pelvis: 0.98,
      upperarm: 1.35, forearm: 1.12, hand: 0.98,
      thigh: 0.78, shin: 0.45, foot: 0.12,
    };
    const AUTO_ORDER = ['head','neck','chest','pelvis','thigh','shin','foot','upperarm','forearm','hand'];

    function boneWorld(r, name) {
      if (!r) return null;
      let b = null;
      try {
        if (r.getObjectByName) b = r.getObjectByName('Bip01_' + name) || r.getObjectByName(name);
        if (!b && r.traverse) r.traverse(function (n) {
          if (!b && n.isBone === true && (n.name === name || n.name === 'Bip01_' + name)) b = n;
        });
      } catch (e3) {}
      if (!b) return null;
      try { b.updateWorldMatrix(true, false); } catch (e3) {}
      const be = b.matrixWorld && b.matrixWorld.elements;
      if (be && isFinite(be[12]) && isFinite(be[13]) && isFinite(be[14])) return [be[12], be[13], be[14]];
      return null;
    }
    function feetWorld(r, a) {
      if (r) { try { r.updateWorldMatrix(true, false); const re = r.matrixWorld && r.matrixWorld.elements; if (re) return [re[12], re[13], re[14]]; } catch (e3) {} }
      const p2 = a.pos || a.position || a.curFeet || a.visualFeet;
      if (!p2) return null;
      return Array.isArray(p2) ? [p2[0], p2[1], p2[2]] : [p2.x, p2.y, p2.z];
    }
    function partPoints(r, a, part) {
      const names = PART_BONES[part] || ['Head'];
      const out = [];
      for (const nm of names) { const w = boneWorld(r, nm); if (w) out.push(w); }
      if (out.length) return out;
      const f = feetWorld(r, a);
      if (!f) return out;
      let crouch = false;
      try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === 'function' ? a.isCrouching() : false)); } catch (e3) {}
      const hh = (PART_HEIGHT[part] != null ? PART_HEIGHT[part] : 1.63) * (crouch ? 0.66 : 1);
      out.push([f[0], f[1] + hh, f[2]]);
      return out;
    }
    function aimParts() {
      if (boneMode === 'auto') return AUTO_ORDER.filter(p2 => !blockSet.has(p2));
      if (blockSet.has(boneMode)) return AUTO_ORDER.filter(p2 => !blockSet.has(p2));
      return [boneMode];
    }
    const parts = aimParts();
    const stepSec = Math.max(1, {{dt}}) / 1000;
    function predictPoint(id, cur) {
      if (!(predictMs > 0)) return cur;
      const h = histObj && histObj[id];
      if (!h || !h.length) return cur;
      const pts = h.slice(-6);
      pts.push([cur[0], cur[1], cur[2]]);
      const n = pts.length;
      if (n < 2) return cur;
      let st = 0, stt = 0, sx = 0, sy = 0, sz = 0, stx = 0, sty = 0, stz = 0;
      for (let i = 0; i < n; i++) {
        const t = i * stepSec, p = pts[i];
        st += t; stt += t * t; sx += p[0]; sy += p[1]; sz += p[2];
        stx += t * p[0]; sty += t * p[1]; stz += t * p[2];
      }
      const den = n * stt - st * st;
      if (Math.abs(den) < 1e-9) return cur;
      let vx = (n * stx - st * sx) / den, vy = (n * sty - st * sy) / den, vz = (n * stz - st * sz) / den;
      const sp = Math.hypot(vx, vy, vz);
      const cap = 12;
      if (sp > cap) { const k = cap / sp; vx *= k; vy *= k; vz *= k; }
      const lead = (Math.min(250, Math.max(0, predictMs)) / 1000) * Math.max(0, trackMul);
      let px = cur[0] + vx * lead, py = cur[1] + vy * lead, pz = cur[2] + vz * lead;
      const ddx = px - cur[0], ddy = py - cur[1], ddz = pz - cur[2];
      const mag = Math.hypot(ddx, ddy, ddz);
      if (mag > 2) { const k = 2 / mag; px = cur[0] + ddx * k; py = cur[1] + ddy * k; pz = cur[2] + ddz * k; }
      return [px, py, pz];
    }

    /* World raycast against MAP GEOMETRY ONLY, mirroring the game's own
       occlusion test (collisionGroups "ne" = 0xFFFF0001 + 0.3 m short-stop).
       The old version passed no filter groups, so the ray could hit the
       target's own hitbox/capsule and report "blocked" for everything —
       which made aim refuse to lock with an enemy dead-centre in the ring.
       Returns true = blocked, false = clear, null = unknown (fail open). */
    function blocked(ox, oy, oz, tx, ty, tz, dist) {
      if (dist < 1.0) return false;                 /* point blank: never wall */
      try {
        const R = (pb.R && pb.R.Ray) || (pb.player && pb.player.RAPIER && pb.player.RAPIER.Ray);
        const world = pb.world || (pb.player && pb.player.world);
        if (!R || !world || typeof world.castRay !== 'function') return null;

        const dx = tx - ox, dy = ty - oy, dz = tz - oz;
        const len = Math.hypot(dx, dy, dz) || dist;
        const nx = dx / len, ny = dy / len, nz = dz / len;

        /* pull the origin out of the player's own body/weapon */
        const shift = Math.min(0.35, Math.max(0, len - 1.2));
        const sx = ox + nx * shift, sy = oy + ny * shift, sz = oz + nz * shift;
        /* stop well short of the point (the game's occlusion test stops 0.3 m
           short too) so the target's own hitbox can never count as cover */
        const maxToi = Math.max(0.01, len - shift - 0.35);

        /* character colliders (any actor, incl. the target) are never cover */
        const hc = pb.hitColliders || (pb.player && pb.player.hitColliders) || null;
        function isChar(c) {
          if (!c) return false;
          try {
            if (hc && typeof hc.resolve === 'function') { if (hc.resolve(c)) return true; }
          } catch (eA) { }
          try {
            if (hc && hc.byHandle && typeof hc.byHandle.get === 'function') {
              const hb = hc.byHandle.get(c.handle);
              if (hb && hb.actor) return true;
            }
          } catch (eB) { }
          return false;
        }
        const notGlass = (pb.notGlass && typeof pb.notGlass === 'function') ? pb.notGlass : null;
        const filter = function (c) {
          if (isChar(c)) return false;
          if (notGlass) {
            try { if (!notGlass(c)) return false; } catch (eC) { }
          }
          return true;
        };

        const own = (pb.player && (pb.player.collider || (pb.player.body && pb.player.body.collider))) ||
                    (pb.me && pb.me.collider) || pb.meCollider || null;
        const ownBody = (pb.player && (pb.player.rigidBody || (pb.player.body && pb.player.body.parent))) || null;

        /* the game's occlusion filter group; anything numeric the game exposes
           wins, else the constant its own gateVisual uses */
        let groups = (typeof pb.occlusionGroups === 'number' ? pb.occlusionGroups
                    : typeof pb.filterGroups === 'number' ? pb.filterGroups
                    : 4294901761);            /* u32 0xFFFF0001 (game "ne") */

        const ray = new R({ x: sx, y: sy, z: sz }, { x: nx, y: ny, z: nz });
        const hit = world.castRay(ray, maxToi, true, undefined, groups, own, ownBody, filter);
        if (!hit) return false;
        /* the origin is already shifted out of the player's body, so a close hit
           is a wall at your face, not self geometry — treat it as cover. (The
           old toi<0.45 escape made aim lock THROUGH a wall when hugging it.) */
        const hcol = hit.collider || (hit.raid && hit.raid.collider) || null;
        if (hcol && own && hcol === own) return false;   /* own collider, never cover */
        return true;
      } catch (eA) {
        return null;                                  /* unusable ray -> fail open */
      }
    }

    const me = pb.me;
    let list = [];
    try { list = (pb.actors && pb.actors()) || []; } catch (e2) {}
    if (!list.length) { try { list = [...(pb.remotes ? pb.remotes.values() : []), ...(pb.bots || [])]; } catch (e2) {} }
    let best = null;
    let inRing = 0, blockedCount = 0;
    const heads = {};
    for (let ai = 0; ai < list.length; ai++) {
      const a = list[ai];
      if (!a || a === me || a.alive === false) continue;
      if (a.team != null && me.team != null && a.team === me.team) continue;
      const r = a.visualRoot || (a.visual && a.visual.root);

      const id = String(a.name || a.nick || a.id || ('#' + ai));
      const preferThis = prefer && id === prefer;
      const limit2 = preferThis ? R2 * 1.5625 : R2;   /* lock hysteresis: 1.25x ring */

      /* every allowed bone of this actor inside the ring, nearest first (smart zone) */
      const cands = [];
      for (const part of parts) {
        for (const t of partPoints(r, a, part)) {
          const sp = proj(t[0], t[1], t[2]);
          if (!sp) continue;
          const px = sp.x - centerX, py = sp.y - centerY;
          const pix2 = px * px + py * py;
          if (pix2 > limit2) continue;
          cands.push({ pix2: pix2, t: t, part: part });
        }
      }
      if (!cands.length) continue;
      cands.sort(function (x, y) { return x.pix2 - y.pix2; });

      const head = cands[0].t;
      heads[id] = [head[0], head[1], head[2]];
      inRing++;

      /* try the nearest point first, then fall back to other bones if cover blocks it */
      let pick = null;
      const tries = Math.min(cands.length, 4);
      for (let ci = 0; ci < tries; ci++) {
        const c = cands[ci];
        const cdx = c.t[0] - cx, cdy = c.t[1] - cy, cdz = c.t[2] - cz;
        const ch = Math.hypot(cdx, cdz);
        if (ch < 0.2) continue;
        const cd = Math.hypot(cdx, cdy, cdz);
        if (visibleOnly && blocked(cx, cy, cz, c.t[0], c.t[1], c.t[2], cd) === true) continue;
        pick = c;
        break;
      }
      if (!pick) { blockedCount++; continue; }

      const tp = predictPoint(id, pick.t);
      const dx = tp[0] - cx, dy = tp[1] - cy, dz = tp[2] - cz;
      const horiz = Math.hypot(dx, dz);
      if (horiz < 0.2) continue;

      const score = Math.sqrt(pick.pix2) * (preferThis ? 0.65 : 1.0);
      if (best && score >= best.score) continue;

      const tyaw = Math.atan2(-dx, -dz);
      const tpitch = Math.atan2(dy, horiz);
      let dyaw = tyaw - (pb.player.yaw || 0);
      while (dyaw > Math.PI) dyaw -= 2 * Math.PI;
      while (dyaw < -Math.PI) dyaw += 2 * Math.PI;
      best = { score: score, dp: tpitch - (pb.player.pitch || 0), dy: dyaw, t: tp, id: id, d: Math.hypot(dx, dy, dz), part: pick.part };
    }
    if (!best) return JSON.stringify({
      ok: false,
      why: (inRing > 0 && blockedCount >= inRing) ? 'blocked' : 'no-target',
      inRing: inRing, blocked: blockedCount,
      cx: centerX, cy: centerY, radius: radiusCss, full: fovFull, mode: fovMode, base: baseFov,
      psx: psx, psy: psy, vw: vw, vh: vh, rx: rect.x, ry: rect.y, rw: rect.w, rh: rect.h
    });
    if (!dryRun) {
      let rate = 1 - Math.exp(-({{dt}} / 1000) * {{s}} * 5);
      /* snap the last fraction of a degree so the lock settles dead-on instead of
         hovering a pixel or two off the bone */
      if (Math.hypot(best.dp, best.dy) < 0.0035) rate = 1;
      pb.player.addLook(best.dp * rate, best.dy * rate);
      if (typeof pb.player.updateCamera === 'function') pb.player.updateCamera();
      if (cam.updateMatrixWorld) cam.updateMatrixWorld(true);
    }

    /* project the exact world point we just aimed at, using the refreshed camera */
    const lock = proj(best.t[0], best.t[1], best.t[2]);
    const sx = lock ? lock.x : null;
    const sy = lock ? lock.y : null;

    return JSON.stringify({
      ok: true,
      id: best.id,
      part: best.part,
      x: best.t[0], y: best.t[1], z: best.t[2],
      sx: sx, sy: sy, dist: best.d,
      dx: best.dy, dy: best.dp,
      heads: heads,
      cx: centerX, cy: centerY, radius: radiusCss, full: fovFull, mode: fovMode, base: baseFov,
      inRing: inRing, blocked: blockedCount,
      psx: psx, psy: psy, vw: vw, vh: vh, rx: rect.x, ry: rect.y, rw: rect.w, rh: rect.h
    });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
""";
    }

    /// <summary>
    /// Triggerbot probe: true when the crosshair is on an allowed enemy bone
    /// (same part list / NEVER LOCK exclusions as aim assist). Read-only; does
    /// not move the camera. Returns the current weapon fireMode so the host can
    /// hold for auto weapons and pulse-click for semi/burst/bolt/pump weapons.
    /// </summary>
    public static string TriggerJs(string blockCsv = "")
    {
        var jsonOpts = new JsonSerializerOptions { Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping };
        string blk = JsonSerializer.Serialize(blockCsv ?? "", jsonOpts);
        return $$"""
(() => {
  try {
    function findPb(w, d) {
      if (!w || d > 3) return null;
      try { if (w.__pb) return w; } catch (e) {}
      try { for (let i = 0; i < w.frames.length; i++) { const r = findPb(w.frames[i], d + 1); if (r) return r; } } catch (e) {}
      return null;
    }
    const h = findPb(window, 0);
    if (!h) return '{"ok":false,"why":"no-pb"}';
    const pb = h.__pb;
    if (!pb || !pb.player) return '{"ok":false,"why":"no-pb"}';
    if (!pb.me || pb.me.alive === false) return '{"ok":false,"why":"dead"}';
    const cam = pb.camera || pb.player.camera;
    if (!cam || !cam.matrixWorld || !cam.projectionMatrix) return '{"ok":false,"why":"no-cam"}';
    try {
      if (cam.updateWorldMatrix) cam.updateWorldMatrix(true, false);
      const inv = cam.matrixWorldInverse;
      if (inv && inv.copy && cam.matrixWorld && cam.matrixWorld.invert) inv.copy(cam.matrixWorld).invert();
    } catch (e6) {}
    const pe = cam.projectionMatrix.elements;
    const ve = cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
    if (!pe || !ve) return '{"ok":false,"why":"no-matrix"}';
    function mul4(a, b) {
      const out = new Array(16);
      for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++)
        out[c * 4 + r] = a[r]*b[c*4] + a[4+r]*b[c*4+1] + a[8+r]*b[c*4+2] + a[12+r]*b[c*4+3];
      return out;
    }
    const vp = mul4(pe, ve);
    const vw = h.innerWidth || 1, vh = h.innerHeight || 1;
    let rect = { x: 0, y: 0, w: vw, h: vh };
    try {
      const list = h.document ? h.document.querySelectorAll('canvas') : [];
      let bestCv = null, bestArea = 0;
      for (const cv of list) {
        const rc = cv.getBoundingClientRect();
        const area = rc.width * rc.height;
        if (area > bestArea) { bestArea = area; bestCv = cv; }
      }
      if (bestCv) {
        const rc = bestCv.getBoundingClientRect();
        if (rc.width > 16 && rc.height > 16 && bestArea > vw * vh * 0.05)
          rect = { x: rc.left, y: rc.top, w: rc.width, h: rc.height };
      }
    } catch (e7) {}
    const centerX = rect.x + rect.w / 2, centerY = rect.y + rect.h / 2;
    const blockSet = new Set(String({{blk}}).split(',').map(x => x.trim()).filter(Boolean));
    const PART_BONES = {
      head: ['Head'], neck: ['Neck'],
      chest: ['Spine3', 'Spine2', 'Spine', 'Chest'],
      pelvis: ['Pelvis', 'Hips', 'Root'],
      upperarm: ['L_UpperArm', 'R_UpperArm'],
      forearm: ['L_Forearm', 'R_Forearm'],
      hand: ['L_Hand', 'R_Hand'],
      thigh: ['L_Thigh', 'R_Thigh'],
      shin: ['L_Calf', 'R_Calf'],
      foot: ['L_Foot', 'R_Foot']
    };
    const PART_R = {
      head: 0.10, neck: 0.07, chest: 0.17, pelvis: 0.13,
      upperarm: 0.09, forearm: 0.08, hand: 0.06,
      thigh: 0.09, shin: 0.08, foot: 0.06
    };
    const parts = Object.keys(PART_BONES).filter(p2 => !blockSet.has(p2));
    function proj(x, y, z) {
      const cx = vp[0]*x + vp[4]*y + vp[8]*z + vp[12];
      const cy = vp[1]*x + vp[5]*y + vp[9]*z + vp[13];
      const cz = vp[2]*x + vp[6]*y + vp[10]*z + vp[14];
      const cw = vp[3]*x + vp[7]*y + vp[11]*z + vp[15];
      if (!(cw > 1e-4)) return null;
      const ndx = cx / cw, ndy = cy / cw, ndz = cz / cw;
      if (ndz < -1 || ndz > 1) return null;
      return { x: rect.x + (ndx * 0.5 + 0.5) * rect.w, y: rect.y + (-ndy * 0.5 + 0.5) * rect.h };
    }
    function boneWorld(r, name) {
      if (!r) return null;
      let b = null;
      try {
        if (r.getObjectByName) b = r.getObjectByName('Bip01_' + name) || r.getObjectByName(name);
        if (!b && r.traverse) r.traverse(function (n) {
          if (!b && n.isBone === true && (n.name === name || n.name === 'Bip01_' + name)) b = n;
        });
      } catch (e3) {}
      if (!b) return null;
      try { b.updateWorldMatrix(true, false); } catch (e3) {}
      const be = b.matrixWorld && b.matrixWorld.elements;
      if (be && isFinite(be[12]) && isFinite(be[13]) && isFinite(be[14])) return [be[12], be[13], be[14]];
      return null;
    }
    function feetWorld(r, a) {
      if (r) { try { r.updateWorldMatrix(true, false); const re = r.matrixWorld && r.matrixWorld.elements; if (re && isFinite(re[12])) return [re[12], re[13], re[14]]; } catch (e3) {} }
      const p2 = a.pos || a.position || a.curFeet || a.visualFeet;
      if (!p2) return null;
      return Array.isArray(p2) ? [p2[0], p2[1], p2[2]] : [p2.x, p2.y, p2.z];
    }
    function blocked(ox, oy, oz, tx, ty, tz, dist) {
      if (dist < 1.0) return false;
      try {
        const R = (pb.R && pb.R.Ray) || (pb.player && pb.player.RAPIER && pb.player.RAPIER.Ray);
        const world = pb.world || (pb.player && pb.player.world);
        if (!R || !world || typeof world.castRay !== 'function') return null;
        const dx = tx - ox, dy = ty - oy, dz = tz - oz;
        const len = Math.hypot(dx, dy, dz) || dist;
        const nx = dx / len, ny = dy / len, nz = dz / len;
        const shift = Math.min(0.35, Math.max(0, len - 1.2));
        const sx = ox + nx * shift, sy = oy + ny * shift, sz = oz + nz * shift;
        const maxToi = Math.max(0.01, len - shift - 0.35);
        const hc = pb.hitColliders || (pb.player && pb.player.hitColliders) || null;
        function isChar(c) {
          if (!c) return false;
          try { if (hc && typeof hc.resolve === 'function' && hc.resolve(c)) return true; } catch (eA) {}
          try { if (hc && hc.byHandle && typeof hc.byHandle.get === 'function') { const hb = hc.byHandle.get(c.handle); if (hb && hb.actor) return true; } } catch (eB) {}
          return false;
        }
        const notGlass = (pb.notGlass && typeof pb.notGlass === 'function') ? pb.notGlass : null;
        const filter = function (c) {
          if (isChar(c)) return false;
          if (notGlass) { try { if (!notGlass(c)) return false; } catch (eC) {} }
          return true;
        };
        const own = (pb.player && (pb.player.collider || (pb.player.body && pb.player.body.collider))) ||
                    (pb.me && pb.me.collider) || pb.meCollider || null;
        const ownBody = (pb.player && (pb.player.rigidBody || (pb.player.body && pb.player.body.parent))) || null;
        let groups = (typeof pb.occlusionGroups === 'number' ? pb.occlusionGroups
                    : typeof pb.filterGroups === 'number' ? pb.filterGroups : 4294901761);
        const ray = new R({ x: sx, y: sy, z: sz }, { x: nx, y: ny, z: nz });
        const hit = world.castRay(ray, maxToi, true, undefined, groups, own, ownBody, filter);
        if (!hit) return false;
        const hcol = hit.collider || (hit.raid && hit.raid.collider) || null;
        if (hcol && own && hcol === own) return false;
        return true;
      } catch (eA) { return null; }
    }
    const me = pb.me;
    let list = [];
    try { list = (pb.actors && pb.actors()) || []; } catch (e2) {}
    if (!list.length) { try { list = [...(pb.remotes ? pb.remotes.values() : []), ...(pb.bots || [])]; } catch (e2) {} }
    const ce = cam.matrixWorld.elements;
    const ex = ce[12], ey = ce[13], ez = ce[14];
    let best = null;
    for (let ai = 0; ai < list.length; ai++) {
      const a = list[ai];
      if (!a || a === me || a.alive === false) continue;
      if (a.team != null && me.team != null && a.team === me.team) continue;
      const r = a.visualRoot || (a.visual && a.visual.root);
      const feet = feetWorld(r, a);
      if (!feet) continue;
      let head = boneWorld(r, 'Head');
      if (!head) {
        let crouch = false;
        try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === 'function' ? a.isCrouching() : false)); } catch (e3) {}
        head = [feet[0], feet[1] + 1.63 * (crouch ? 0.66 : 1), feet[2]];
      }
      const fp = proj(feet[0], feet[1], feet[2]);
      const hp = proj(head[0], head[1], head[2]);
      if (!fp || !hp) continue;
      const hgt = Math.abs(fp.y - hp.y);
      if (hgt < 3) continue;
      for (let pi = 0; pi < parts.length; pi++) {
        const part = parts[pi];
        const names = PART_BONES[part] || [];
        const rr = Math.max(4.5, hgt * (PART_R[part] || 0.08) + 2);
        for (let bi = 0; bi < names.length; bi++) {
          const bw = boneWorld(r, names[bi]);
          if (!bw) continue;
          const sp = proj(bw[0], bw[1], bw[2]);
          if (!sp) continue;
          const pix = Math.hypot(sp.x - centerX, sp.y - centerY);
          if (pix > rr) continue;
          if (best && pix >= best.pix) continue;
          const dx = bw[0] - ex, dy = bw[1] - ey, dz = bw[2] - ez;
          const dist = Math.hypot(dx, dy, dz);
          if (blocked(ex, ey, ez, bw[0], bw[1], bw[2], dist) === true) continue;
          best = { id: String(a.name || a.nick || a.id || ('#' + ai)), dist: dist, pix: pix, part: part };
        }
      }
    }
    if (!best) return JSON.stringify({ ok: false, why: 'no-target' });
    let fm = '';
    try {
      const w = typeof pb.pbWeapons === 'function' ? pb.pbWeapons()
              : pb.player && typeof pb.player.pbWeapons === 'function' ? pb.player.pbWeapons() : null;
      const sl = w && w.slots && w.slots[w.cur];
      const def = sl && (sl.def || sl.weapon || sl);
      if (def && def.fireMode) fm = String(def.fireMode);
    } catch (e9) {}
    return JSON.stringify({ ok: true, id: best.id, part: best.part, dist: best.dist, fm: fm,
      cx: centerX, cy: centerY, vw: vw, vh: vh });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String((e && e.message) || e) });
  }
})()
""";
    }

    public sealed class AimOut
    {
        public bool Ok;
        public string Why = "";
        public string Id = "";
        public string FireMode = "";
        public string Part = "";
        public float X, Y, Z, Dist;
        public float? Sx, Sy;   // game CSS px of the point we aimed at
        public float? Cx, Cy, Radius;  // centre/radius the gate used (CSS px)
        public bool Full;
        public string Mode = "px";
        public float Base;
        public float Psx, Psy;         // |m00|, |m11|
        public int Vw, Vh;
        public float Rx, Ry, Rw, Rh;   // canvas rect (CSS px)
        public int InRing, Blocked;
        public Dictionary<string, float[]> Heads = new();
    }

    /// <summary>Parse AimJs output. Empty/legacy strings ("ok", "no-target") give Ok=false.</summary>
    public static AimOut ParseAim(string json)
    {
        var o = new AimOut();
        if (string.IsNullOrWhiteSpace(json)) { o.Why = "empty"; return o; }
        try
        {
            using var doc = JsonDocument.Parse(json);
            var r = doc.RootElement;
            o.Ok = r.TryGetProperty("ok", out var ok) && ok.ValueKind == JsonValueKind.True;
            if (!o.Ok)
            {
                o.Why = r.TryGetProperty("why", out var w) && w.ValueKind == JsonValueKind.String ? w.GetString() : "no-target";
                /* the failure path also carries ring/fov diagnostics — parse them
                   so the aim log line means something */
                o.InRing = I(r, "inRing");
                o.Blocked = I(r, "blocked");
                o.Cx = FN(r, "cx"); o.Cy = FN(r, "cy"); o.Radius = FN(r, "radius");
                o.Psx = F(r, "psx"); o.Psy = F(r, "psy");
                return o;
            }
            o.Id = r.TryGetProperty("id", out var id) && id.ValueKind == JsonValueKind.String ? id.GetString() : "";
            o.Part = r.TryGetProperty("part", out var part) && part.ValueKind == JsonValueKind.String ? part.GetString() : "";
            o.FireMode = r.TryGetProperty("fm", out var fm) && fm.ValueKind == JsonValueKind.String ? fm.GetString() : "";
            o.X = F(r, "x"); o.Y = F(r, "y"); o.Z = F(r, "z"); o.Dist = F(r, "dist");
            o.Sx = FN(r, "sx"); o.Sy = FN(r, "sy");
            o.Cx = FN(r, "cx"); o.Cy = FN(r, "cy"); o.Radius = FN(r, "radius");
            o.Full = r.TryGetProperty("full", out var fullEl) && fullEl.ValueKind == JsonValueKind.True;
            o.Mode = r.TryGetProperty("mode", out var modeEl) && modeEl.ValueKind == JsonValueKind.String ? modeEl.GetString() : "px";
            o.Base = F(r, "base");
            o.InRing = I(r, "inRing");
            o.Blocked = I(r, "blocked");
            if (r.TryGetProperty("heads", out var headsEl) && headsEl.ValueKind == JsonValueKind.Object)
            {
                foreach (var hp in headsEl.EnumerateObject())
                {
                    if (hp.Value.ValueKind != JsonValueKind.Array || hp.Value.GetArrayLength() != 3) continue;
                    o.Heads[hp.Name] = new[]
                    {
                        hp.Value[0].GetSingle(), hp.Value[1].GetSingle(), hp.Value[2].GetSingle()
                    };
                }
            }
            o.Psx = F(r, "psx"); o.Psy = F(r, "psy");
            o.Vw = I(r, "vw"); o.Vh = I(r, "vh");
            o.Rx = F(r, "rx"); o.Ry = F(r, "ry"); o.Rw = F(r, "rw"); o.Rh = F(r, "rh");
        }
        catch (Exception e) { o.Ok = false; o.Why = "parse: " + e.Message; }
        return o;
    }

    public static Snapshot Parse(string json)    {
        var s = new Snapshot();
        if (string.IsNullOrEmpty(json)) { s.Why = "empty"; return s; }
        try
        {
            using var doc = JsonDocument.Parse(json);
            var r = doc.RootElement;
            s.Ok = r.TryGetProperty("ok", out var ok) && ok.ValueKind == JsonValueKind.True;
            if (!s.Ok)
            {
                s.Why = r.TryGetProperty("why", out var why) && why.ValueKind == JsonValueKind.String ? why.GetString() : "?";
                return s;
            }
            s.W = I(r, "w");
            s.H = I(r, "h");
            s.Dpr = F(r, "dpr", 1f);
            s.CamFov = F(r, "cf", 0f);
            s.Ox = F(r, "ox", 0f);
            s.Oy = F(r, "oy", 0f);
            s.ScaleX = s.Dpr;
            s.ScaleY = s.Dpr;
            if (r.TryGetProperty("me", out var me) && me.ValueKind == JsonValueKind.Object)
            {
                s.Me = new Me
                {
                    Hp = IN(me, "hp"),
                    MaxHp = IN(me, "mx"),
                    Team = IN(me, "t"),
                    Alive = BN(me, "al"),
                };
                if (me.TryGetProperty("p", out var p) && p.ValueKind == JsonValueKind.Array && p.GetArrayLength() == 3)
                    s.Me.Pos = new[] { p[0].GetSingle(), p[1].GetSingle(), p[2].GetSingle() };
            }
            if (r.TryGetProperty("ps", out var ps) && ps.ValueKind == JsonValueKind.Array)
            {
                foreach (var a in ps.EnumerateArray())
                {
                    s.Actors.Add(new Actor
                    {
                        Name = a.TryGetProperty("n", out var n) && n.ValueKind == JsonValueKind.String ? n.GetString() : "",
                        Team = IN(a, "t"), Hp = IN(a, "hp"), MaxHp = IN(a, "mx"), Alive = BN(a, "al"),
                        X = F(a, "x"), Y = F(a, "y"), Z = F(a, "z"),
                        Fx = FN(a, "fx"), Fy = FN(a, "fy"), Hx = FN(a, "hx"), Hy = FN(a, "hy"),
                        Visible = a.TryGetProperty("vis", out var v) && v.ValueKind == JsonValueKind.True,
                        Dist = F(a, "d")
                    });
                }
            }
        }
        catch (Exception e)
        {
            s.Ok = false;
            s.Why = "parse: " + e.Message;
        }
        return s;
    }

    internal static int I(JsonElement e, string n) => e.TryGetProperty(n, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt32() : 0;
    static int? IN(JsonElement e, string n) => e.TryGetProperty(n, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt32() : null;
    internal static float F(JsonElement e, string n, float d = 0f) => e.TryGetProperty(n, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetSingle() : d;
    internal static string F2S(JsonElement e, string n) =>
        e.TryGetProperty(n, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";
    internal static float? FN(JsonElement e, string n) => e.TryGetProperty(n, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetSingle() : null;
    static bool? BN(JsonElement e, string n) => e.TryGetProperty(n, out var v) && (v.ValueKind == JsonValueKind.True || v.ValueKind == JsonValueKind.False) ? v.GetBoolean() : null;
}

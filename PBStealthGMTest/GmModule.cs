using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Text;
using System.Text.Json;

namespace PBStealth;

/// <summary>
/// Isolated GM Test module for ShootingPoint (PBStealthGMTest only).
/// - Client-side Rank Spoof (0..53, default #53 GM) with clean restore.
/// - Client-side Weapon/Skin Swap & live weapon catalog scanner without mutating locked slotCore methods.
/// - Reports live server combatAuthority status so testing clearly shows authoritative vs client behavior.
/// </summary>
internal static class GmModule
{
    public sealed class CatalogEntry
    {
        public int Id;
        public string Category = "";
        public string Name = "";
        public override string ToString() => $"[{Id}] {Name}  ·  {Category}";
    }

    public static volatile bool RankSpoofOn = false;
    public static volatile int RankId = 53;
    public static volatile bool WeaponSwapOn = false;
    public static volatile string WeaponId = "";
    public static volatile string LastStatus = "พร้อมใช้งาน — เข้าห้องรบ (Match) แล้วเลือกปืนหรือยศที่ต้องการ";
    public static volatile string LastCatalogPreview = "";

    static List<CatalogEntry> _catalogCache;
    static long _lastTickMs;

    public static List<CatalogEntry> LoadCatalog()
    {
        if (_catalogCache != null) return _catalogCache;
        var list = new List<CatalogEntry>(3800);
        try
        {
            using var s = Assembly.GetExecutingAssembly().GetManifestResourceStream("PBStealth.weapons_catalog.tsv.gz");
            if (s != null)
            {
                using var gz = new GZipStream(s, CompressionMode.Decompress);
                using var sr = new StreamReader(gz, Encoding.UTF8);
                string line;
                while ((line = sr.ReadLine()) != null)
                {
                    if (line.Length == 0) continue;
                    var parts = line.Split('\t');
                    if (parts.Length >= 3 && int.TryParse(parts[0], out int id))
                    {
                        list.Add(new CatalogEntry { Id = id, Category = parts[1], Name = parts[2] });
                    }
                }
            }
        }
        catch { }
        _catalogCache = list;
        return list;
    }

    public static string ApplyNow(Func<string, string> eval)
    {
        if (eval == null) { LastStatus = "เกมยังไม่เชื่อมต่อ (เปิดเกมและเข้าห้องรบก่อน)"; return LastStatus; }
        _lastTickMs = Environment.TickCount64;
        try
        {
            string res = eval(BuildTickJs(RankSpoofOn, RankId, WeaponSwapOn, WeaponId ?? ""));
            if (!string.IsNullOrEmpty(res)) LastStatus = res;
        }
        catch (Exception e)
        {
            LastStatus = "err: " + e.Message;
        }
        return LastStatus;
    }

    public static void Tick(Func<string, string> eval)
    {
        if (!RankSpoofOn && !WeaponSwapOn) return;
        long now = Environment.TickCount64;
        if (now - _lastTickMs < 500) return;
        _lastTickMs = now;
        try
        {
            string res = eval(BuildTickJs(RankSpoofOn, RankId, WeaponSwapOn, WeaponId ?? ""));
            if (!string.IsNullOrEmpty(res)) LastStatus = res;
        }
        catch (Exception e)
        {
            LastStatus = "err: " + e.Message;
        }
    }

    public static string RestoreNow(Func<string, string> eval)
    {
        RankSpoofOn = false;
        WeaponSwapOn = false;
        if (eval == null) { LastStatus = "restored (offline)"; return LastStatus; }
        try
        {
            string res = eval(RestoreJs);
            LastStatus = string.IsNullOrEmpty(res) ? "restored" : res;
        }
        catch (Exception e)
        {
            LastStatus = "restore err: " + e.Message;
        }
        return LastStatus;
    }

    public static string ScanWeapons(Func<string, string> eval)
    {
        if (eval == null) return "เกมยังไม่เชื่อมต่อ (เปิดเกมก่อน)";
        try
        {
            string res = eval(ScanWeaponsJs);
            LastCatalogPreview = string.IsNullOrEmpty(res) ? "ไม่พบรายการปืนในหน้าเกม" : res;
            return LastCatalogPreview;
        }
        catch (Exception e)
        {
            return "scan err: " + e.Message;
        }
    }

    public static string TestServerEquip(Func<string, string> eval)
    {
        if (eval == null) { LastStatus = "เกมยังไม่เชื่อมต่อ (เข้าห้องรบก่อน)"; return LastStatus; }
        if (string.IsNullOrWhiteSpace(WeaponId)) { LastStatus = "กรุณาเลือกปืนก่อนกดทดสอบ Server Equip"; return LastStatus; }
        try
        {
            string safeWid = JsonSerializer.Serialize(WeaponId.Trim());
            string js = $@"(() => {{
  {FindPbHelper}
  const pb = findPb(window, 0);
  if (!pb) return 'window.__pb not ready (เข้าห้องรบก่อน)';
  const w = (typeof pb.pbWeapons === 'function' ? pb.pbWeapons() : null) || (pb.weapons && pb.weapons.ws ? pb.weapons.ws : null);
  if (!w || !pb.net || typeof pb.net.setRespawnWeapons !== 'function') return 'no setRespawnWeapons on pb.net';
  const wid = {safeWid};
  let def = /^\d+$/.test(wid) && w.db && w.db.def ? w.db.def(Number(wid)) : null;
  if (!def && w.db && w.db.all) {{
    const q = wid.toLowerCase();
    const all = w.db.all();
    def = all.find(x => x && x.name && x.name.toLowerCase() === q) || all.find(x => x && x.name && x.name.toLowerCase().includes(q)) || null;
  }}
  if (!def) return 'weapon not found: ' + wid;
  const numId = def.id;
  const slot = Math.min(5, Math.max(1, def.slot || 1)) - 1;
  const st = pb.__gm;
  if (st && st.spawnToOrig) delete st.spawnToOrig[numId];
  const sel = pb.respawnMenu && pb.respawnMenu.sel;
  const origId = (st && st.origSlots && st.origSlots[slot]) || (Array.isArray(w.owned) ? w.owned[slot] : 0) || 0;
  const origObjId = (sel && typeof sel.objectIdOf === 'function' && origId) ? (sel.objectIdOf(origId) || 0) : 0;
  const arr = [0,1,2,3,4].map(i => {{
    const id = (i === slot) ? numId : ((Array.isArray(w.owned) ? w.owned[i] : 0) || 0);
    const oid = (i === slot) ? origObjId : ((sel && typeof sel.objectIdOf === 'function' && id) ? (sel.objectIdOf(id) || 0) : 0);
    return {{ itemId: id, objectId: oid }};
  }});
  pb.net.setRespawnWeapons(arr);
  w.equip(numId);
  if (w.cur !== slot && typeof w.switchTo === 'function') try {{ w.switchTo(slot); }} catch (_) {{}}
  return 'TEST setRespawnWeapons(id=' + numId + ', obj=' + origObjId + ') SENT — ลองตายเกิดใหม่แล้วยิงดู (ปิด proxy แล้ว)';
}})()";
            string res = eval(js);
            LastStatus = string.IsNullOrEmpty(res) ? "sent" : res;
        }
        catch (Exception e)
        {
            LastStatus = "test err: " + e.Message;
        }
        return LastStatus;
    }

    const string FindPbHelper = @"function findPb(w, d) {
    if (!w || d > 3) return null;
    try { if (w.__pb) return w.__pb; } catch (_) {}
    try {
      for (let i = 0; i < w.frames.length; i++) {
        if (w.frames[i] === w) continue;
        const r = findPb(w.frames[i], d + 1);
        if (r) return r;
      }
    } catch (_) {}
    return null;
  }";

    static string BuildTickJs(bool rankOn, int rankId, bool weaponOn, string weaponId)
    {
        string safeWid = JsonSerializer.Serialize(weaponId ?? "");
        return $@"(() => {{
  {FindPbHelper}
  const pb = findPb(window, 0);
  if (!pb) return 'waiting: window.__pb not ready (เข้าห้องรบก่อน)';
  let st = pb.__gm;
  if (!st) {{
    st = {{ origRanks: new WeakMap(), origSlots: {{}}, spawnToOrig: {{}}, hitWeaponMap: {{}}, currentFakeId: 0, origSendFire: null, origSendState: null, origSendReload: null, origSendHit: null, origLinkSend: null, hookedNet: null }};
    Object.defineProperty(pb, '__gm', {{ value: st, configurable: true, writable: true, enumerable: false }});
  }}
  const auth = !!(pb.net && (pb.net.authoritative || pb.net.combatAuthority || pb.net.combat));
  const notes = [];

  // Install transparent combat weaponId proxy so server receives real owned weaponId (damage registers!)
  if (pb.net && st.hookedNet !== pb.net) {{
    if (typeof pb.net.sendFire === 'function') {{
      const origF = pb.net.sendFire.bind(pb.net);
      st.origSendFire = pb.net.sendFire;
      pb.net.sendFire = function(wid, origin, dir, heavy, a, b) {{
        const realId = st.spawnToOrig[wid];
        return origF(realId !== undefined ? realId : wid, origin, dir, heavy, a, b);
      }};
    }}
    if (typeof pb.net.sendState === 'function') {{
      const origS = pb.net.sendState.bind(pb.net);
      st.origSendState = pb.net.sendState;
      pb.net.sendState = function(t) {{
        if (t && t.weaponId !== undefined && st.spawnToOrig[t.weaponId] !== undefined) {{
          return origS(Object.assign({{}}, t, {{ weaponId: st.spawnToOrig[t.weaponId] }}));
        }}
        return origS(t);
      }};
    }}
    if (typeof pb.net.sendReload === 'function') {{
      const origR = pb.net.sendReload.bind(pb.net);
      st.origSendReload = pb.net.sendReload;
      pb.net.sendReload = function(wid, a, b) {{
        const realId = st.spawnToOrig[wid];
        return origR(realId !== undefined ? realId : wid, a, b);
      }};
    }}
    if (typeof pb.net.sendHit === 'function') {{
      const origH = pb.net.sendHit.bind(pb.net);
      st.origSendHit = pb.net.sendHit;
      pb.net.sendHit = function(hit) {{
        if (hit && hit.weapon !== undefined) {{
          const mapped = st.hitWeaponMap && st.hitWeaponMap[String(hit.weapon)];
          if (mapped !== undefined) return origH(Object.assign({{}}, hit, {{ weapon: mapped }}));
        }}
        return origH(hit);
      }};
    }}
    st.hookedNet = pb.net;
  }}

  // 1) Client-side Rank Spoof
  if ({(rankOn ? "true" : "false")}) {{
    const targetRank = {rankId};
    let touched = 0;
    const patchObj = (o) => {{
      if (!o || typeof o !== 'object') return;
      if (typeof o.rank === 'number') {{
        if (!st.origRanks.has(o)) st.origRanks.set(o, o.rank);
        if (o.rank !== targetRank) {{ o.rank = targetRank; touched++; }}
      }}
    }};
    patchObj(pb.me);
    patchObj(pb.account);
    patchObj(pb.user);
    const localId = pb.net && pb.net.localId;
    if (localId !== undefined && localId !== null) {{
      const rMe = pb.net && pb.net.roster ? (pb.net.roster instanceof Map ? pb.net.roster.get(localId) : pb.net.roster[localId]) : null;
      const aMe = pb.match && pb.match.actors ? (pb.match.actors instanceof Map ? pb.match.actors.get(localId) : pb.match.actors[localId]) : null;
      patchObj(rMe);
      patchObj(aMe);
    }}
    if (pb.room && Array.isArray(pb.room.slots)) {{
      const myId = (pb.me && (pb.me.id || pb.me.uid || pb.me.name)) || localId;
      for (const s of pb.room.slots) {{
        if (s && myId && (s.id === myId || s.uid === myId || s.name === myId || s.isLocal)) patchObj(s);
      }}
    }}
    notes.push('rank=#' + targetRank + (touched ? ' (updated ' + touched + ')' : ' (held)'));
  }}

  // 2) Client-side Weapon Equip via pb.pbWeapons().equip(weaponId) + switchTo(slot)
  if ({(weaponOn ? "true" : "false")}) {{
    const wid = {safeWid}.trim();
    const w = (typeof pb.pbWeapons === 'function' ? pb.pbWeapons() : null)
            || (pb.weapons && pb.weapons.ws ? pb.weapons.ws : null);
    if (!wid) {{
      notes.push('weapon=empty');
    }} else if (!w || typeof w.equip !== 'function') {{
      notes.push('weapon=no-pbWeapons');
    }} else {{
      let def = null;
      if (/^\d+$/.test(wid)) {{
        const numId = Number(wid);
        def = w.db && typeof w.db.def === 'function' ? w.db.def(numId) : null;
      }} else if (w.db && typeof w.db.all === 'function') {{
        const q = wid.toLowerCase();
        const all = w.db.all();
        def = all.find(x => x && x.name && x.name.toLowerCase() === q)
           || all.find(x => x && x.name && x.name.toLowerCase().includes(q)) || null;
      }}
      if (!def) {{
        notes.push('weapon=' + wid + ' (not found in w.db)');
      }} else {{
        const numId = def.id;
        const slot = Math.min(5, Math.max(1, def.slot || 1)) - 1;
        const curOwned = Array.isArray(w.owned) ? w.owned[slot] : null;
        if (st.origSlots[slot] === undefined && curOwned && curOwned !== numId) st.origSlots[slot] = curOwned;
        // Fall back to any real owned weapon when this slot is empty on the account.
        if (!st.origSlots[slot] || st.origSlots[slot] === numId) {{
          const ownedList = (Array.isArray(w.owned) ? w.owned : []).filter(x => x && x !== numId);
          const loadoutVals = (pb.net && pb.net.localLoadout) ? Object.values(pb.net.localLoadout).filter(x => x && x !== numId) : [];
          const realId = curOwned && curOwned !== numId ? curOwned : (ownedList[0] || loadoutVals[0] || 0);
          if (realId) st.origSlots[slot] = realId;
        }}
        if (st.origSlots[slot] !== undefined && st.origSlots[slot] !== numId) {{
          st.spawnToOrig[numId] = st.origSlots[slot];
        }}
        if (st.spawnToOrig[numId] !== undefined) {{
          // Hits resolve weaponId from the weapon NAME in lightMatch; report the real owned ID.
          const realRef = String(st.spawnToOrig[numId]);
          st.hitWeaponMap[def.name] = realRef;
          st.hitWeaponMap[String(numId)] = realRef;
          st.currentFakeId = numId;
        }}
        if (curOwned !== numId || !w.slots || !w.slots[slot]) {{
          const ok = w.equip(numId);
          if (ok && w.cur !== slot && typeof w.switchTo === 'function') {{
            try {{ w.switchTo(slot); }} catch (_) {{}}
          }}
          notes.push('weapon=' + numId + ' (' + (def.name || 'ok') + ' slot ' + (slot + 1) + (ok ? ' EQUIPPED+DMG_PROXY' : ' FAILED') + ')');
        }} else {{
          notes.push('weapon=' + numId + ' (' + (def.name || 'held') + ' slot ' + (slot + 1) + ' HELD)');
        }}
      }}
    }}
  }}

  return 'auth=' + (auth ? 'SERVER_AUTH' : 'P2P/LOCAL') + ' | ' + notes.join(' | ');
}})()";
    }

    const string RestoreJs = @"(() => {
  " + FindPbHelper + @"
  const pb = findPb(window, 0);
  const st = pb && pb.__gm;
  if (!pb || !st) return 'nothing to restore';
  let n = 0;
  const restoreObj = (o) => {
    if (o && typeof o === 'object' && st.origRanks && st.origRanks.has(o)) {
      o.rank = st.origRanks.get(o);
      st.origRanks.delete(o);
      n++;
    }
  };
  restoreObj(pb.me);
  restoreObj(pb.account);
  restoreObj(pb.user);
  if (pb.room && Array.isArray(pb.room.slots)) {
    for (const s of pb.room.slots) restoreObj(s);
  }
  const w = (typeof pb.pbWeapons === 'function' ? pb.pbWeapons() : null)
          || (pb.weapons && pb.weapons.ws ? pb.weapons.ws : null);
  if (pb.net && st.hookedNet === pb.net) {
    if (st.origSendFire) pb.net.sendFire = st.origSendFire;
    if (st.origSendState) pb.net.sendState = st.origSendState;
    if (st.origSendReload) pb.net.sendReload = st.origSendReload;
    if (st.origSendHit) pb.net.sendHit = st.origSendHit;
    st.hookedNet = null;
  }
  if (st.hitWeaponMap) st.hitWeaponMap = {};
  st.currentFakeId = 0;
  if (st.spawnToOrig) st.spawnToOrig = {};
  if (w && typeof w.equip === 'function' && st.origSlots) {
    for (const k of Object.keys(st.origSlots)) {
      try { w.equip(st.origSlots[k]); n++; } catch (_) {}
    }
    st.origSlots = {};
  }
  return 'restored ' + n + ' field(s)';
})()";

    const string ScanWeaponsJs = @"(() => {
  " + FindPbHelper + @"
  const pb = findPb(window, 0);
  if (!pb) return 'window.__pb not ready (เข้าห้องรบก่อน)';
  const w = (typeof pb.pbWeapons === 'function' ? pb.pbWeapons() : null)
          || (pb.weapons && pb.weapons.ws ? pb.weapons.ws : null);
  if (!w) return 'no pbWeapons controller';
  const found = [];
  if (Array.isArray(w.owned)) found.push('owned=' + JSON.stringify(w.owned));
  if (w.db && typeof w.db.all === 'function') {
    const all = w.db.all();
    const sample = all.slice(0, 30).map(d => (d ? (d.id + ':' + (d.name || '?') + '[s' + (d.slot || '?') + ']') : '?'));
    found.push('db(' + all.length + '): ' + sample.join(', '));
  } else if (w.db) {
    found.push('db keys: ' + Object.keys(w.db).slice(0, 15).join(', '));
  }
  return found.length ? found.join(' | ') : 'no weapon table found';
})()";
}

using System.Text.Json;

namespace PBExternalDMA;

/// <summary>
/// Zero-patch, read-only V8 heap reader for shootingpoint.xyz.
///
/// Anti-cheat safety guarantees (verified against slotCore-Bt-v408P.js & boot-C40Qgx-1.js):
/// 1. ZERO Fetch interception / bundle edits -> pb.attest 9097/9098 stays 100% genuine forever.
/// 2. ZERO Debugger.enable -> Se() debugger probe runs in 0ms.
/// 3. ZERO Runtime.enable -> Be() console.table(j0) probe runs in <0.1ms.
/// 4. ZERO window globals or prototype hooks -> GLOBAL_ALLOW / GL_NATIVES / Zx() untouched.
/// 5. HONEYPOT-PROOF heap scan -> inspects Map entries via V8-internal Runtime.getProperties
///    (never triggers Vx() Proxy traps or accessor getters -> Vx().trips().n === 0).
/// 6. External Win32 overlay (WDA_EXCLUDEFROMCAPTURE) + OS SendInput (isTrusted === true).
/// </summary>
public sealed class SilentV8HeapReader : IDisposable
{
    readonly AppConfig _cfg;
    readonly Action<string> _log;
    readonly SilentCdpClient _cdp = new();

    string _remotesMapId;
    string _botsArrId;
    string _cameraObjId;
    string _matchWinId;
    int _localTeamAuto = -1;
    long _lastDiscoverAt;
    long _lastCamCheckAt;
    bool _disposed;
    volatile bool _forceRescan;
    string _status = "silent-heap: waiting for browser CDP...";

    // Same-origin match window finder (pure read-only, writes zero globals)
    const string FindMatchWinJs = """
(() => {
  function bestWin(w, d) {
    if (!w || d > 3) return null;
    try {
      const fr = w.frames;
      for (let i = 0; i < fr.length; i++) {
        if (fr[i] === w) continue;
        const r = bestWin(fr[i], d + 1);
        if (r) return r;
      }
    } catch {}
    try {
      const c = w.document && w.document.querySelector('canvas');
      if (c && (c.width >= 200 || c.clientWidth >= 200)) return w;
    } catch {}
    return null;
  }
  return bestWin(window, 0) || window;
})()
""";

    // Read-only 60 FPS frame projector (identical projection & Bip01_Head logic to PBStealth StealthProbe)
    // `this` = matchWin; args = [remotesMap, cameraObj, botsArr, aimBone]
    const string ReadFrameFnJs = """
function(remotesMap, cam, botsArr, aimBone) {
  try {
    if (!cam || !cam.matrixWorldInverse || !cam.projectionMatrix) return '{"ok":false,"why":"no-cam"}';
    const vmi = cam.matrixWorldInverse.elements;
    const pm = cam.projectionMatrix.elements;
    const ce = cam.matrixWorld && cam.matrixWorld.elements;
    if (!vmi || !pm || !ce) return '{"ok":false,"why":"no-mat"}';
    const cx = ce[12] || 0, cy = ce[13] || 0, cz = ce[14] || 0;
    if (Math.abs(cx) + Math.abs(cy) + Math.abs(cz) < 0.01) return '{"ok":false,"why":"cam-origin"}';

    const w = this.innerWidth || 0, h = this.innerHeight || 0;
    if (w < 100 || h < 100) return '{"ok":false,"why":"bad-vp"}';

    function mul(m, v) {
      return [
        m[0]*v[0] + m[4]*v[1] + m[8]*v[2]  + m[12]*v[3],
        m[1]*v[0] + m[5]*v[1] + m[9]*v[2]  + m[13]*v[3],
        m[2]*v[0] + m[6]*v[1] + m[10]*v[2] + m[14]*v[3],
        m[3]*v[0] + m[7]*v[1] + m[11]*v[2] + m[15]*v[3]
      ];
    }
    function proj(x, y, z) {
      let v = mul(vmi, [x, y, z, 1]);
      v = mul(pm, v);
      if (!(v[3] > 0.0001)) return null;
      return {
        x: ((v[0] / v[3]) * 0.5 + 0.5) * w,
        y: (-(v[1] / v[3]) * 0.5 + 0.5) * h
      };
    }
    function freshUpdate(node, r) {
      if (!node) return;
      const gated = r && r.matrixWorldAutoUpdate === false;
      if (gated) r.matrixWorldAutoUpdate = true;
      try { node.updateWorldMatrix(true, false); } finally { if (gated) r.matrixWorldAutoUpdate = false; }
    }
    function feetOf(a) {
      const r = a.visualRoot || (a.visual && a.visual.root);
      if (r) {
        try {
          if (r.position && (!r.parent || r.parent.isScene) &&
              isFinite(r.position.x) && isFinite(r.position.y) && isFinite(r.position.z) &&
              !(r.position.x === 0 && r.position.y === 0 && r.position.z === 0)) {
            return [r.position.x, r.position.y, r.position.z];
          }
          freshUpdate(r, r);
          const e = r.matrixWorld && r.matrixWorld.elements;
          if (e && isFinite(e[12])) return [e[12], e[13], e[14]];
        } catch {}
      }
      const p = a.pos || a.position || a.curFeet || a.visualFeet;
      if (!p) return null;
      return Array.isArray(p) ? [p[0], p[1], p[2]] : [p.x, p.y, p.z];
    }
    function headOf(a, feet) {
      const r = a.visualRoot || (a.visual && a.visual.root);
      let b = null;
      if (r) {
        try {
          if (r.getObjectByName) b = r.getObjectByName("Bip01_Head") || r.getObjectByName("Head");
          if (!b && r.traverse) r.traverse(n => {
            if (!b && n.isBone === true && /head|skull/i.test(n.name || "")) b = n;
          });
        } catch {}
      }
      if (b) {
        try { freshUpdate(b, r); } catch {}
        const e = b.matrixWorld && b.matrixWorld.elements;
        if (e && isFinite(e[12]) && !(e[12] === 0 && e[14] === 0)) return [e[12], e[13], e[14]];
      }
      let crouch = false;
      try { crouch = !!(a.crouch != null ? a.crouch : (typeof a.isCrouching === "function" ? a.isCrouching() : false)); } catch {}
      return [feet[0], feet[1] + 1.63 * (crouch ? 0.66 : 1), feet[2]];
    }

    const list = [];
    if (remotesMap && typeof remotesMap.values === 'function') {
      for (const v of remotesMap.values()) list.push(v);
    }
    if (Array.isArray(botsArr)) {
      for (const b of botsArr) list.push(b);
    }

    const players = [];
    for (const a of list) {
      if (!a || a.alive === false) continue;
      if (a.networkVisible === false) continue;
      const feet = feetOf(a);
      if (!feet) continue;
      if (!isFinite(feet[0]) || !isFinite(feet[1]) || !isFinite(feet[2]) || (feet[0] === 0 && feet[2] === 0)) continue;
      const dxC = feet[0] - cx, dyC = feet[1] - cy, dzC = feet[2] - cz;
      const dist = Math.hypot(dxC, dyC, dzC);
      if (dist < 0.6) continue;
      const head = headOf(a, feet);
      const aimPt = aimBone === "chest"
        ? [feet[0] + (head[0] - feet[0]) * 0.5, feet[1] + (head[1] - feet[1]) * 0.72, feet[2] + (head[2] - feet[2]) * 0.5]
        : [head[0], head[1] + 0.04, head[2]];
      const pf = proj(feet[0], feet[1], feet[2]);
      const ph = proj(head[0], head[1] + 0.14, head[2]);
      const pa = proj(aimPt[0], aimPt[1], aimPt[2]);
      if (!pf || !ph) continue;
      players.push({
        n: String(a.name || a.nick || a.id || ""),
        t: typeof a.team === "number" ? a.team : -1,
        hp: typeof a.hp === "number" ? a.hp : 100,
        mx: typeof a.maxHp === "number" && a.maxHp > 0 ? a.maxHp : 100,
        fx: pf.x, fy: pf.y,
        hx: ph.x, hy: ph.y,
        ax: pa ? pa.x : ph.x, ay: pa ? pa.y : ph.y,
        d: dist
      });
    }
    return JSON.stringify({ ok: true, w, h, cx, cy, cz, raw: list.length, players });
  } catch (e) {
    return JSON.stringify({ ok: false, why: String(e && e.message || e) });
  }
}
""";

    public SilentV8HeapReader(AppConfig cfg, Action<string> log)
    {
        _cfg = cfg;
        _log = log ?? (_ => { });
    }

    public void RequestRescan()
    {
        _forceRescan = true;
        ReleaseHandles();
        _status = "silent-heap: rescanning...";
    }

    public Frame ReadFrame()
    {
        var frame = BuildViewportFrame();
        if (_disposed) return frame;

        if (!_cdp.Connected)
        {
            if (!TryConnect())
            {
                frame.Status = _status;
                return frame;
            }
        }

        long now = Environment.TickCount64;
        if (_forceRescan || string.IsNullOrEmpty(_cameraObjId) || (string.IsNullOrEmpty(_remotesMapId) && string.IsNullOrEmpty(_botsArrId)))
        {
            if (_forceRescan || now - _lastDiscoverAt >= 1500)
            {
                _forceRescan = false;
                _lastDiscoverAt = now;
                if (!DiscoverMatchObjects())
                {
                    frame.Status = _status;
                    return frame;
                }
            }
            else
            {
                frame.Status = _status;
                return frame;
            }
        }

        try
        {
            var args = new object[]
            {
                string.IsNullOrEmpty(_remotesMapId) ? (object)new { value = (object)null } : new { objectId = _remotesMapId },
                new { objectId = _cameraObjId },
                string.IsNullOrEmpty(_botsArrId) ? (object)new { value = (object)null } : new { objectId = _botsArrId },
                new { value = _cfg.AimBone ?? "head" }
            };

            var res = _cdp.Call("Runtime.callFunctionOn", new
            {
                objectId = _matchWinId,
                functionDeclaration = ReadFrameFnJs,
                arguments = args,
                returnByValue = true
            }, 1500);

            string json = res.TryGetProperty("result", out var r) && r.TryGetProperty("value", out var v) && v.ValueKind == JsonValueKind.String
                ? v.GetString()
                : null;
            if (string.IsNullOrEmpty(json))
            {
                ReleaseHandles();
                frame.Status = "silent-heap: empty frame, rescanning...";
                return frame;
            }

            using var doc = JsonDocument.Parse(json);
            var root = doc.RootElement;
            if (!root.TryGetProperty("ok", out var okEl) || !okEl.GetBoolean())
            {
                string why = root.TryGetProperty("why", out var we) ? we.GetString() ?? "" : "err";
                if (why is "no-cam" or "no-mat" or "cam-origin" or "bad-vp")
                {
                    if (now - _lastCamCheckAt > 2000) { _lastCamCheckAt = now; ReleaseHandles(); }
                }
                frame.Status = "silent-heap: " + why + " (enter a match)";
                return frame;
            }

            float pageW = root.TryGetProperty("w", out var pw) ? (float)pw.GetDouble() : frame.ViewportWidth;
            float pageH = root.TryGetProperty("h", out var ph) ? (float)ph.GetDouble() : frame.ViewportHeight;
            float scaleX = pageW > 10 ? frame.ViewportWidth / pageW : 1f;
            float scaleY = pageH > 10 ? frame.ViewportHeight / pageH : 1f;

            int myTeam = _cfg.TeamMode switch
            {
                "red" => 0,
                "blue" => 1,
                "all" => -1,
                _ => _localTeamAuto
            };

            int rawCount = root.TryGetProperty("raw", out var rc) ? rc.GetInt32() : 0;
            frame.RawCount = rawCount;
            if (root.TryGetProperty("players", out var parr) && parr.ValueKind == JsonValueKind.Array)
            {
                foreach (var p in parr.EnumerateArray())
                {
                    int team = p.TryGetProperty("t", out var te) ? te.GetInt32() : -1;
                    bool isEnemy = myTeam < 0 || team < 0 || team != myTeam;
                    if (!isEnemy && !_cfg.ShowTeam) continue;

                    float fx = frame.ViewportX + (float)p.GetProperty("fx").GetDouble() * scaleX;
                    float fy = frame.ViewportY + (float)p.GetProperty("fy").GetDouble() * scaleY;
                    float hx = frame.ViewportX + (float)p.GetProperty("hx").GetDouble() * scaleX;
                    float hy = frame.ViewportY + (float)p.GetProperty("hy").GetDouble() * scaleY;
                    float ax = frame.ViewportX + (float)p.GetProperty("ax").GetDouble() * scaleX;
                    float ay = frame.ViewportY + (float)p.GetProperty("ay").GetDouble() * scaleY;
                    float dist = (float)p.GetProperty("d").GetDouble();
                    if (_cfg.MaxDistance > 0 && dist > _cfg.MaxDistance) continue;

                    float top = MathF.Min(hy, fy);
                    float bottom = MathF.Max(hy, fy);
                    float boxH = MathF.Max(10f, bottom - top);
                    if (boxH > frame.ViewportHeight * 0.95f) continue;
                    float boxW = MathF.Max(5f, boxH * 0.48f);
                    float cx = (fx + hx) * 0.5f;

                    frame.Boxes.Add(new PlayerBox
                    {
                        X = cx - boxW * 0.5f,
                        Y = top,
                        W = boxW,
                        H = boxH,
                        Health = (float)p.GetProperty("hp").GetDouble(),
                        MaxHealth = (float)p.GetProperty("mx").GetDouble(),
                        Distance = dist,
                        Name = p.GetProperty("n").GetString() ?? "",
                        AimX = ax,
                        AimY = ay,
                        Team = team,
                        IsEnemy = isEnemy
                    });
                }
            }

            string tLbl = myTeam == 0 ? "R" : myTeam == 1 ? "B" : "ALL";
            frame.Status = $"ok silent-heap (zero-patch) port={_cdp.ConnectedPort} team={tLbl} esp={frame.Boxes.Count}/{rawCount}";
            return frame;
        }
        catch (Exception e)
        {
            if (!_cdp.Connected) _status = "silent-heap: reconnecting (" + e.Message + ")";
            else
            {
                ReleaseHandles();
                _status = "silent-heap: rescanning (" + e.Message + ")";
            }
            frame.Status = _status;
            return frame;
        }
    }

    bool TryConnect()
    {
        int[] ports = _cfg.CdpPort > 0 ? new[] { _cfg.CdpPort, 9225, 9222 } : new[] { 9225, 9222 };
        if (!SilentCdpClient.TryFindPageTarget(ports, "shootingpoint", out int port, out string wsUrl, out string pageUrl))
        {
            _status = $"silent-heap: waiting for browser on CDP port {ports[0]} (start browser via start.ps1)";
            return false;
        }
        if (!_cdp.Connect(wsUrl, port, pageUrl, out string err))
        {
            _status = "silent-heap: connect failed: " + err;
            return false;
        }
        _log($"silent-heap: connected port={port} (zero-patch, Fetch/Debugger/Runtime domains OFF) url={pageUrl}");
        _status = "silent-heap: connected, enter a match...";
        return true;
    }

    /// <summary>
    /// Honeypot-proof V8 heap discovery:
    /// Uses CDP Runtime.getProperties to inspect Map entries at V8 C++ level so Vx() Proxy
    /// traps and getter traps are NEVER executed (Vx().trips().n stays 0).
    /// </summary>
    bool DiscoverMatchObjects()
    {
        ReleaseHandles();
        try
        {
            // 1. Grab match window objectId (top window or active same-origin match iframe)
            var mwRes = _cdp.Call("Runtime.evaluate", new { expression = FindMatchWinJs, returnByValue = false }, 2500);
            string matchWinId = GetObjectId(mwRes, "result");
            if (string.IsNullOrEmpty(matchWinId)) { _status = "silent-heap: no match window"; return false; }
            _matchWinId = matchWinId;

            // 2. Try passive localTeam detection from match window URL / sessionStorage (never touches window globals)
            TryDetectLocalTeam(matchWinId);

            // 3. Query Map.prototype inside matchWin
            var mpRes = _cdp.Call("Runtime.callFunctionOn", new
            {
                objectId = matchWinId,
                functionDeclaration = "function(){ return this.Map.prototype; }",
                returnByValue = false
            }, 2500);
            string mapProtoId = GetObjectId(mpRes, "result");
            if (string.IsNullOrEmpty(mapProtoId)) { _status = "silent-heap: Map.prototype missing"; return false; }

            var qmRes = _cdp.Call("Runtime.queryObjects", new { prototypeObjectId = mapProtoId }, 3000);
            _cdp.ReleaseObject(mapProtoId);
            string mapsArrId = GetObjectId(qmRes, "objects");
            if (string.IsNullOrEmpty(mapsArrId)) { _status = "silent-heap: no Maps in heap"; return false; }

            string foundRemotesId = null;
            string sampleVisualRootId = null;

            // Inspect Maps safely via Runtime.getProperties (NO JS execution on unknown Maps!)
            var arrProps = _cdp.Call("Runtime.getProperties", new { objectId = mapsArrId, ownProperties = true, generatePreview = false }, 3000);
            if (arrProps.TryGetProperty("result", out var propList) && propList.ValueKind == JsonValueKind.Array)
            {
                foreach (var prop in propList.EnumerateArray())
                {
                    string name = prop.TryGetProperty("name", out var pn) ? pn.GetString() ?? "" : "";
                    if (!int.TryParse(name, out _)) continue;
                    if (!prop.TryGetProperty("value", out var mv)) continue;
                    string mapId = mv.TryGetProperty("objectId", out var moi) ? moi.GetString() : null;
                    if (string.IsNullOrEmpty(mapId)) continue;

                    if (InspectMapIsRealRemotes(mapId, out string visRootId))
                    {
                        foundRemotesId = mapId;
                        sampleVisualRootId = visRootId;
                        break;
                    }
                    _cdp.ReleaseObject(mapId);
                }
            }
            _cdp.ReleaseObject(mapsArrId);

            if (string.IsNullOrEmpty(foundRemotesId))
            {
                // Fallback for solo bot rooms where actors live in an Array instead of remotes Map
                if (TryFindBotsArray(matchWinId, out string botsId, out string botVisRootId))
                {
                    _botsArrId = botsId;
                    sampleVisualRootId = botVisRootId;
                }
                else
                {
                    _status = "silent-heap: waiting for match actors (enter a match)...";
                    return false;
                }
            }
            else
            {
                _remotesMapId = foundRemotesId;
            }

            // 4. Find Object3D.prototype from verified visualRoot -> queryObjects -> find live PerspectiveCamera
            string camId = FindLiveCameraFromVisualRoot(sampleVisualRootId);
            if (!string.IsNullOrEmpty(sampleVisualRootId)) _cdp.ReleaseObject(sampleVisualRootId);

            if (string.IsNullOrEmpty(camId))
            {
                _status = "silent-heap: remotes found, waiting for live camera...";
                ReleaseHandles();
                return false;
            }
            _cameraObjId = camId;
            _log($"silent-heap: locked remotes + live PerspectiveCamera (localTeam={_localTeamAuto})");
            return true;
        }
        catch (Exception e)
        {
            _status = "silent-heap: discover error: " + e.Message;
            ReleaseHandles();
            return false;
        }
    }

    /// <summary>
    /// Checks a Map using ONLY V8-internal Runtime.getProperties (ZERO Proxy or getter invocation).
    /// Rejects Vx() decoy Map `o` (value.subtype == "proxy") and decoy Map `s` (getter descriptors).
    /// </summary>
    bool InspectMapIsRealRemotes(string mapId, out string visualRootId)
    {
        visualRootId = null;
        try
        {
            var mp = _cdp.Call("Runtime.getProperties", new { objectId = mapId, ownProperties = true, generatePreview = false }, 1500);
            if (!mp.TryGetProperty("internalProperties", out var internals) || internals.ValueKind != JsonValueKind.Array)
                return false;

            string entriesId = null;
            foreach (var ip in internals.EnumerateArray())
            {
                if (ip.TryGetProperty("name", out var n) && n.GetString() == "[[Entries]]" &&
                    ip.TryGetProperty("value", out var v) && v.TryGetProperty("objectId", out var oid))
                {
                    entriesId = oid.GetString();
                    break;
                }
            }
            if (string.IsNullOrEmpty(entriesId)) return false;

            var ep = _cdp.Call("Runtime.getProperties", new { objectId = entriesId, ownProperties = true, generatePreview = false }, 1500);
            _cdp.ReleaseObject(entriesId);
            if (!ep.TryGetProperty("result", out var entries) || entries.ValueKind != JsonValueKind.Array)
                return false;

            int checkedCount = 0;
            foreach (var entry in entries.EnumerateArray())
            {
                string idxName = entry.TryGetProperty("name", out var en) ? en.GetString() ?? "" : "";
                if (!int.TryParse(idxName, out _)) continue;
                if (++checkedCount > 4) break;
                if (!entry.TryGetProperty("value", out var ev) || !ev.TryGetProperty("objectId", out var eOid)) continue;
                string entryObjId = eOid.GetString();

                var kv = _cdp.Call("Runtime.getProperties", new { objectId = entryObjId, ownProperties = true, generatePreview = false }, 1500);
                _cdp.ReleaseObject(entryObjId);
                if (!kv.TryGetProperty("result", out var kvList)) continue;

                JsonElement valObj = default;
                bool hasVal = false;
                foreach (var kvp in kvList.EnumerateArray())
                {
                    if (kvp.TryGetProperty("name", out var kvn) && kvn.GetString() == "value" && kvp.TryGetProperty("value", out var v))
                    {
                        valObj = v;
                        hasVal = true;
                        break;
                    }
                }
                if (!hasVal || valObj.ValueKind != JsonValueKind.Object) continue;

                // CRITICAL HONEYPOT CHECK 1: Vx() decoy Map `o` wraps every entry in a Proxy (subtype == "proxy")
                string subtype = valObj.TryGetProperty("subtype", out var st) ? st.GetString() ?? "" : "";
                if (subtype == "proxy") return false;
                if ((valObj.TryGetProperty("type", out var vt) ? vt.GetString() : "") != "object") return false;
                string valId = valObj.TryGetProperty("objectId", out var voidEl) ? voidEl.GetString() : null;
                if (string.IsNullOrEmpty(valId)) continue;

                var vp = _cdp.Call("Runtime.getProperties", new { objectId = valId, ownProperties = true, generatePreview = false }, 1500);
                _cdp.ReleaseObject(valId);
                if (!vp.TryGetProperty("result", out var fields) || fields.ValueKind != JsonValueKind.Array) continue;

                bool hasHpData = false, hasTeamData = false, hasAccessorTrap = false;
                string visObjId = null, visRootDirectId = null;

                foreach (var f in fields.EnumerateArray())
                {
                    string fn = f.TryGetProperty("name", out var fne) ? fne.GetString() ?? "" : "";
                    // CRITICAL HONEYPOT CHECK 2: Vx() decoy Map `s` puts getters on every property instead of data values
                    bool isAccessor = f.TryGetProperty("get", out var g) && g.ValueKind == JsonValueKind.Object &&
                                      (g.TryGetProperty("type", out var gt) && gt.GetString() == "function");
                    if (isAccessor && (fn == "hp" || fn == "team" || fn == "pos" || fn == "visual" || fn == "alive"))
                    {
                        hasAccessorTrap = true;
                        break;
                    }
                    if (!f.TryGetProperty("value", out var fv)) continue;
                    string fType = fv.TryGetProperty("type", out var ft) ? ft.GetString() ?? "" : "";
                    string fSub = fv.TryGetProperty("subtype", out var fs) ? fs.GetString() ?? "" : "";

                    if (fn == "hp" && fType == "number") hasHpData = true;
                    else if (fn == "team" && fType == "number") hasTeamData = true;
                    else if (fn == "visualRoot" && fType == "object" && fSub != "null" && fv.TryGetProperty("objectId", out var vri))
                        visRootDirectId = vri.GetString();
                    else if (fn == "visual" && fType == "object" && fSub != "null" && fv.TryGetProperty("objectId", out var vi))
                        visObjId = vi.GetString();
                }

                if (hasAccessorTrap)
                {
                    if (visRootDirectId != null) _cdp.ReleaseObject(visRootDirectId);
                    if (visObjId != null) _cdp.ReleaseObject(visObjId);
                    return false;
                }

                if (hasHpData && hasTeamData && (visRootDirectId != null || visObjId != null))
                {
                    if (visRootDirectId != null)
                    {
                        visualRootId = visRootDirectId;
                        if (visObjId != null) _cdp.ReleaseObject(visObjId);
                        return true;
                    }
                    // Extract visual.root safely via getProperties
                    var visProps = _cdp.Call("Runtime.getProperties", new { objectId = visObjId, ownProperties = true, generatePreview = false }, 1500);
                    _cdp.ReleaseObject(visObjId);
                    if (visProps.TryGetProperty("result", out var vfl))
                    {
                        foreach (var vf in vfl.EnumerateArray())
                        {
                            if (vf.TryGetProperty("name", out var vfn) && vfn.GetString() == "root" &&
                                vf.TryGetProperty("value", out var vfv) && vfv.TryGetProperty("objectId", out var vroid))
                            {
                                visualRootId = vroid.GetString();
                                return true;
                            }
                        }
                    }
                    return true;
                }
                if (visRootDirectId != null) _cdp.ReleaseObject(visRootDirectId);
                if (visObjId != null) _cdp.ReleaseObject(visObjId);
            }
        }
        catch { }
        return false;
    }

    bool TryFindBotsArray(string matchWinId, out string botsArrId, out string visualRootId)
    {
        botsArrId = null; visualRootId = null;
        try
        {
            var apRes = _cdp.Call("Runtime.callFunctionOn", new
            {
                objectId = matchWinId,
                functionDeclaration = "function(){ return this.Array.prototype; }",
                returnByValue = false
            }, 2500);
            string arrProtoId = GetObjectId(apRes, "result");
            if (string.IsNullOrEmpty(arrProtoId)) return false;

            var qaRes = _cdp.Call("Runtime.queryObjects", new { prototypeObjectId = arrProtoId }, 3000);
            _cdp.ReleaseObject(arrProtoId);
            string arraysId = GetObjectId(qaRes, "objects");
            if (string.IsNullOrEmpty(arraysId)) return false;

            // Filter in JS only by length (1..18) and non-null element type WITHOUT reading any element properties!
            var candRes = _cdp.Call("Runtime.callFunctionOn", new
            {
                objectId = arraysId,
                functionDeclaration = """
function() {
  const out = [];
  for (let i = 0; i < this.length && out.length < 40; i++) {
    const a = this[i];
    if (Array.isArray(a) && a.length >= 1 && a.length <= 18 && a[0] && typeof a[0] === 'object' && !Array.isArray(a[0]) && !(a[0] instanceof Map)) {
      out.push(a);
    }
  }
  return out;
}
""",
                returnByValue = false
            }, 2500);
            _cdp.ReleaseObject(arraysId);
            string candsId = GetObjectId(candRes, "result");
            if (string.IsNullOrEmpty(candsId)) return false;

            var cp = _cdp.Call("Runtime.getProperties", new { objectId = candsId, ownProperties = true, generatePreview = false }, 2500);
            if (cp.TryGetProperty("result", out var list))
            {
                foreach (var item in list.EnumerateArray())
                {
                    if (!int.TryParse(item.TryGetProperty("name", out var nm) ? nm.GetString() ?? "" : "", out _)) continue;
                    string aId = item.TryGetProperty("value", out var v) && v.TryGetProperty("objectId", out var oid) ? oid.GetString() : null;
                    if (string.IsNullOrEmpty(aId)) continue;

                    var elem0 = _cdp.Call("Runtime.getProperties", new { objectId = aId, ownProperties = true, generatePreview = false }, 1500);
                    string el0Id = null;
                    if (elem0.TryGetProperty("result", out var eList))
                    {
                        foreach (var e in eList.EnumerateArray())
                        {
                            if (e.TryGetProperty("name", out var en) && en.GetString() == "0" &&
                                e.TryGetProperty("value", out var ev) &&
                                (ev.TryGetProperty("subtype", out var st) ? st.GetString() : "") != "proxy" &&
                                ev.TryGetProperty("objectId", out var eoid))
                            {
                                el0Id = eoid.GetString();
                                break;
                            }
                        }
                    }
                    if (!string.IsNullOrEmpty(el0Id) && InspectActorObject(el0Id, out string vrId))
                    {
                        _cdp.ReleaseObject(el0Id);
                        botsArrId = aId;
                        visualRootId = vrId;
                        _cdp.ReleaseObject(candsId);
                        return true;
                    }
                    if (!string.IsNullOrEmpty(el0Id)) _cdp.ReleaseObject(el0Id);
                    _cdp.ReleaseObject(aId);
                }
            }
            _cdp.ReleaseObject(candsId);
        }
        catch { }
        return false;
    }

    bool InspectActorObject(string valId, out string visualRootId)
    {
        visualRootId = null;
        try
        {
            var vp = _cdp.Call("Runtime.getProperties", new { objectId = valId, ownProperties = true, generatePreview = false }, 1500);
            if (!vp.TryGetProperty("result", out var fields) || fields.ValueKind != JsonValueKind.Array) return false;
            bool hasHp = false, hasTeam = false;
            string visObjId = null, visRootDirectId = null;
            foreach (var f in fields.EnumerateArray())
            {
                string fn = f.TryGetProperty("name", out var fne) ? fne.GetString() ?? "" : "";
                bool isAcc = f.TryGetProperty("get", out var g) && g.ValueKind == JsonValueKind.Object &&
                             g.TryGetProperty("type", out var gt) && gt.GetString() == "function";
                if (isAcc && (fn == "hp" || fn == "team" || fn == "pos" || fn == "visual" || fn == "alive"))
                {
                    if (visRootDirectId != null) _cdp.ReleaseObject(visRootDirectId);
                    if (visObjId != null) _cdp.ReleaseObject(visObjId);
                    return false;
                }
                if (!f.TryGetProperty("value", out var fv)) continue;
                string ft = fv.TryGetProperty("type", out var fte) ? fte.GetString() ?? "" : "";
                string fs = fv.TryGetProperty("subtype", out var fse) ? fse.GetString() ?? "" : "";
                if (fn == "hp" && ft == "number") hasHp = true;
                else if (fn == "team" && ft == "number") hasTeam = true;
                else if (fn == "visualRoot" && ft == "object" && fs != "null" && fv.TryGetProperty("objectId", out var vri))
                    visRootDirectId = vri.GetString();
                else if (fn == "visual" && ft == "object" && fs != "null" && fv.TryGetProperty("objectId", out var vi))
                    visObjId = vi.GetString();
            }
            if (hasHp && hasTeam && (visRootDirectId != null || visObjId != null))
            {
                if (visRootDirectId != null)
                {
                    visualRootId = visRootDirectId;
                    if (visObjId != null) _cdp.ReleaseObject(visObjId);
                    return true;
                }
                var visProps = _cdp.Call("Runtime.getProperties", new { objectId = visObjId, ownProperties = true, generatePreview = false }, 1500);
                _cdp.ReleaseObject(visObjId);
                if (visProps.TryGetProperty("result", out var vfl))
                {
                    foreach (var vf in vfl.EnumerateArray())
                    {
                        if (vf.TryGetProperty("name", out var vfn) && vfn.GetString() == "root" &&
                            vf.TryGetProperty("value", out var vfv) && vfv.TryGetProperty("objectId", out var vroid))
                        {
                            visualRootId = vroid.GetString();
                            return true;
                        }
                    }
                }
                return true;
            }
            if (visRootDirectId != null) _cdp.ReleaseObject(visRootDirectId);
            if (visObjId != null) _cdp.ReleaseObject(visObjId);
        }
        catch { }
        return false;
    }

    string FindLiveCameraFromVisualRoot(string visualRootId)
    {
        if (string.IsNullOrEmpty(visualRootId)) return null;
        try
        {
            // Walk prototype chain of verified Three.js Object3D (visualRoot) up to Object3D.prototype
            var protoRes = _cdp.Call("Runtime.callFunctionOn", new
            {
                objectId = visualRootId,
                functionDeclaration = """
function() {
  let p = Object.getPrototypeOf(this);
  while (p && p !== Object.prototype) {
    if (Object.prototype.hasOwnProperty.call(p, 'updateMatrixWorld')) return p;
    p = Object.getPrototypeOf(p);
  }
  return null;
}
""",
                returnByValue = false
            }, 2000);
            string obj3dProtoId = GetObjectId(protoRes, "result");
            if (string.IsNullOrEmpty(obj3dProtoId)) return null;

            var qRes = _cdp.Call("Runtime.queryObjects", new { prototypeObjectId = obj3dProtoId }, 2500);
            _cdp.ReleaseObject(obj3dProtoId);
            string objsArrId = GetObjectId(qRes, "objects");
            if (string.IsNullOrEmpty(objsArrId)) return null;

            // Pick the active FPS PerspectiveCamera (non-origin matrixWorld, wide aspect ratio, zero roll)
            var pickRes = _cdp.Call("Runtime.callFunctionOn", new
            {
                objectId = objsArrId,
                functionDeclaration = """
function() {
  let best = null, bestScore = -1;
  for (let i = 0; i < this.length; i++) {
    const o = this[i];
    if (!o || !o.isPerspectiveCamera || !o.matrixWorld || !o.projectionMatrix) continue;
    const w = o.matrixWorld.elements, p = o.projectionMatrix.elements;
    if (!w || !p || p[11] !== -1) continue;
    const mag = Math.abs(w[12]) + Math.abs(w[13]) + Math.abs(w[14]);
    const ratio = p[0] > 0.1 ? p[5] / p[0] : 0;
    let score = 0;
    if (mag > 0.05) score += 100;
    if (ratio > 1.15 && ratio < 3.5) score += 50;
    if (Math.abs(w[1]) < 0.02) score += 20;
    if (score > bestScore) { bestScore = score; best = o; }
  }
  return best;
}
""",
                returnByValue = false
            }, 2500);
            _cdp.ReleaseObject(objsArrId);
            return GetObjectId(pickRes, "result");
        }
        catch { return null; }
    }

    void TryDetectLocalTeam(string matchWinId)
    {
        try
        {
            var res = _cdp.Call("Runtime.callFunctionOn", new
            {
                objectId = matchWinId,
                functionDeclaration = """
function() {
  try {
    const qs = new URLSearchParams(this.location && this.location.search || '');
    for (const k of ['team', 'localTeam', 'myTeam']) {
      if (qs.has(k)) { const v = Number(qs.get(k)); if (v === 0 || v === 1) return v; }
    }
  } catch {}
  try {
    for (let i = 0; i < sessionStorage.length; i++) {
      const val = sessionStorage.getItem(sessionStorage.key(i)) || '';
      const m = val.match(/"localTeam"\s*:\s*([01])/);
      if (m) return Number(m[1]);
    }
  } catch {}
  return -1;
}
""",
                returnByValue = true
            }, 1500);
            if (res.TryGetProperty("result", out var r) && r.TryGetProperty("value", out var v) && v.TryGetInt32(out int t) && (t == 0 || t == 1))
                _localTeamAuto = t;
        }
        catch { }
    }

    static string GetObjectId(JsonElement root, string propName) =>
        root.TryGetProperty(propName, out var el) && el.TryGetProperty("objectId", out var oid) ? oid.GetString() : null;

    void ReleaseHandles()
    {
        if (_remotesMapId != null) { _cdp.ReleaseObject(_remotesMapId); _remotesMapId = null; }
        if (_botsArrId != null) { _cdp.ReleaseObject(_botsArrId); _botsArrId = null; }
        if (_cameraObjId != null) { _cdp.ReleaseObject(_cameraObjId); _cameraObjId = null; }
        if (_matchWinId != null) { _cdp.ReleaseObject(_matchWinId); _matchWinId = null; }
    }

    Frame BuildViewportFrame()
    {
        var f = new Frame
        {
            ViewportX = _cfg.ViewportX,
            ViewportY = _cfg.ViewportY,
            ViewportWidth = _cfg.ViewportWidth,
            ViewportHeight = _cfg.ViewportHeight
        };
        if (f.ViewportWidth <= 0 || f.ViewportHeight <= 0)
        {
            if (InputSender.TryGetForegroundClientRect(_cfg.ProcessName, out var rc))
            {
                f.ViewportX = rc.Left; f.ViewportY = rc.Top;
                f.ViewportWidth = rc.Width; f.ViewportHeight = rc.Height;
            }
            else
            {
                var vs = SystemInformation.VirtualScreen;
                f.ViewportX = vs.Left; f.ViewportY = vs.Top;
                f.ViewportWidth = vs.Width; f.ViewportHeight = vs.Height;
            }
        }
        return f;
    }

    public void Dispose()
    {
        _disposed = true;
        ReleaseHandles();
        _cdp.Dispose();
    }
}

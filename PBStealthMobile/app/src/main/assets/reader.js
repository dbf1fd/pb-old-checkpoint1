/* PBStealth mobile frame reader. Runs as Runtime.callFunctionOn with the player
   map's objectId as `this` — no page global, no injection (same shape as PB
   Mobile's reader: const pmap = this).
   Returns "vp|cam|players" — players separated by ';',
   fields per player: id,name,px,py,pz,hp,aff,team,b1x,y,z,b2x,... */
function(pmap) {
  if (!pmap || typeof pmap.values !== 'function') return "NO_PB";
  let list = [];
  try { list = [...pmap.values()]; } catch (e) { return "ERR map"; }
  let cam = null;
  try {
    for (const a of list) {
      let root = a && a.visual && a.visual.root; if (!root) continue;
      while (root && root.parent) root = root.parent;
      const walk = (o, d) => {
        if (!o || d > 5) return;
        if (o.isPerspectiveCamera === true && (o.far || 0) >= 100) { if (!cam || (o.far || 0) > (cam.far || 0)) cam = o; }
        if (Array.isArray(o.children)) for (const c of o.children) walk(c, d + 1);
      };
      walk(root, 0); if (cam) break;
    }
  } catch (e3) { return "ERR cam"; }
  if (!cam) return "NO_CAM";
  const mul4 = (a, b) => { const o = new Array(16); for (let r = 0; r < 4; r++) for (let c = 0; c < 4; c++) o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3]; return o; };
  let vp = null, ce = null;
  try { vp = mul4(cam.projectionMatrix.elements, cam.matrixWorldInverse.elements); ce = cam.matrixWorld.elements; } catch (e4) { return "ERR vp"; }
  const BONES = ['Head', 'Spine3', 'Pelvis', 'Neck', 'Spine2', 'L_UpperArm', 'L_Forearm', 'L_Hand', 'R_UpperArm', 'R_Forearm', 'R_Hand', 'L_Thigh', 'L_Calf', 'L_Foot', 'R_Thigh', 'R_Calf', 'R_Foot'];
  const boneOf = (root, model) => {
    const key = root || model;
    let c = boneOf._c && boneOf._c.get(key);
    if (c) return c;
    const by = Object.create(null); const seen = new Set();
    const walk = (n) => { if (!n || typeof n !== 'object' || seen.has(n)) return; seen.add(n); if (n.isBone && n.name && !by[n.name]) by[n.name] = n; if (Array.isArray(n.children)) for (const ch of n.children) walk(ch); };
    if (root) walk(root); if (!by.Head && model && model !== root) walk(model);
    const arr = BONES.map(n => by[n] || null);
    if (arr[0]) { if (!boneOf._c) boneOf._c = new WeakMap(); boneOf._c.set(key, arr); }
    return arr;
  };
  let pstr = '';
  for (let i = 0; i < list.length; i++) {
    const p = list[i];
    if (!p || p.alive === false) continue;
    /* local player: camera holder — never draw it */
    if (p.local === true || p.isLocal === true || p.isSelf === true || p.self === true || p.me === true) continue;
    if (typeof p.hp === 'number' && p.hp <= 0) continue;
    const root = p.visualRoot || (p.visual && p.visual.root); if (!root) continue;
    const pe = root.matrixWorld && root.matrixWorld.elements;
    const px = pe ? pe[12] : (p.x || 0), py = pe ? pe[13] : (p.y || 0), pz = pe ? pe[14] : (p.z || 0);
    if (!Number.isFinite(px)) continue;
    const aff = 1;   /* team detection needs the local player; MVP draws all as enemy */
    let b = '';
    const bones = boneOf(root, p.visual && p.visual.model);
    if (bones) for (const bo of bones) {
      const be = bo && bo.matrixWorld && bo.matrixWorld.elements;
      b += (be && Number.isFinite(be[12])) ? `,${be[12].toFixed(2)},${be[13].toFixed(2)},${be[14].toFixed(2)}` : ',0,0,0';
    }
    const nm = String(p.name || p.nick || p.id || '#' + i).slice(0, 24);
    pstr += `${i}|${nm}|${px.toFixed(3)}|${py.toFixed(3)}|${pz.toFixed(3)}|${Math.round(p.hp || 100)}|${aff}|${p.team == null ? 9 : p.team}${b};`;
  }
  return `${vp.map(v => (Number.isFinite(v) ? v : 0).toFixed(6)).join(',')}|${ce[12].toFixed(3)},${ce[13].toFixed(3)},${ce[14].toFixed(3)}|${pstr}`;
}

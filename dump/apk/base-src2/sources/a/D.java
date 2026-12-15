package a;

import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.Process;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class D {
    public long A;
    public long B;
    public long C;
    public long D;
    public long E;
    public long F;
    public z G;

    /* renamed from: a, reason: collision with root package name */
    public final C0008i f2a;
    public final G b;
    public volatile boolean c = false;
    public boolean d;
    public Thread e;
    public final AtomicInteger f;
    public LocalSocket g;
    public InputStream h;
    public OutputStream i;
    public volatile int j;
    public final HashSet k;
    public final HashSet l;
    public int m;
    public int n;
    public int o;
    public int p;
    public String q;
    public String r;
    public String s;
    public boolean t;
    public boolean u;
    public long v;
    public long w;
    public long x;
    public long y;
    public boolean z;

    public D(C0008i c0008i, G g) {
        this.d = true;
        Executors.newSingleThreadExecutor(new C());
        this.f = new AtomicInteger(1);
        this.j = 0;
        this.k = new HashSet();
        this.l = new HashSet();
        this.m = -1;
        this.n = -1;
        this.o = -1;
        this.p = -1;
        this.q = "";
        this.r = "";
        this.s = "";
        this.t = false;
        this.u = false;
        this.v = 0L;
        this.w = 0L;
        this.x = 0L;
        this.y = 0L;
        this.z = false;
        this.A = 3000L;
        this.B = 0L;
        this.C = 0L;
        this.D = 0L;
        this.E = 0L;
        this.F = 0L;
        this.G = null;
        this.f2a = c0008i;
        this.b = g;
        this.d = c0008i.n;
    }

    public static String a() {
        return "webview_devtools_remote_" + Process.myPid();
    }

    public static String b() {
        return "function(genStr, checkVisArg){\n  const pmap = this;\n  const sym = Symbol.for('" + AbstractC0003d.c(new byte[]{27, -24, -121, -72, -118, 103, 85, 106, 16, -10, -45, -91, -66, -109}, 107) + "');\n  const SKEY_STATE = Symbol.for('" + AbstractC0003d.c(new byte[]{92, 40, 11, -12, -123, -71, -99, 105, 83, 35}, 47) + "');\n  const SKEY_FRAME = Symbol.for('" + AbstractC0003d.c(new byte[]{61, 11, -22, -45, -28, -113, 122, 70, 43, 0}, 78) + "');\n  const smapRef = globalThis[Symbol.for('" + AbstractC0003d.c(new byte[]{13, -2, -107, -86, -108, 121, 71, 120, 6, -7, -46, -94}, 125) + "')] || null;\n  const pbEmit = (line) => {\n    const s = globalThis[SKEY_STATE] || (globalThis[SKEY_STATE] = {});\n    s.transport = 'poll';\n    s.frame = line;\n  };\n  try { Object.defineProperty(globalThis, SKEY_FRAME, {value: pbEmit, configurable: true}); } catch (_) {}\n  let st = globalThis[sym];\n  if (!st) {\n    st = { pmap, smap: smapRef, cam: null, localTeam: null, gen: String(genStr), boneCache: new WeakMap(), rafInstalled: false, lastSentAt: 0, expiresAt: performance.now() + 3500, checkVisibility: !!checkVisArg, mapMeshes: [], colMeshes: [], colLoading: false, colReady: false, bvhIdx: 0, lastMeshCheckAt: 0, visCache: new Map(), aimSafe: null, lastSafeScanAt: 0 };\n    globalThis[sym] = st;\n  } else {\n    st.pmap = pmap; if (smapRef) st.smap = smapRef; st.cam = null; st.gen = String(genStr); st.expiresAt = performance.now() + 3500; st.checkVisibility = !!checkVisArg; st.localTeam = null;\n  }\n  const scanAimSafe = () => {\n    const iw = window.innerWidth || 0, ih = window.innerHeight || 0;\n    if (iw <= 0 || ih <= 0) return { x: -1, y: -1, w: iw, h: ih };\n    const isSafe = (x, y) => {\n      if (x < 0 || x >= iw || y < 0 || y >= ih) return false;\n      const els = document.elementsFromPoint(x, y);\n      if (!els || !els.length || !els.some(e => e.tagName === 'CANVAS')) return false;\n      for (let i = 0; i < els.length; i++) {\n        const e = els[i];\n        if (e.tagName === 'CANVAS' || e.tagName === 'BODY' || e.tagName === 'HTML') break;\n        if (e.tagName === 'BUTTON' || e.tagName === 'A' || e.tagName === 'INPUT' || e.tagName === 'SELECT') return false;\n        if (e.getAttribute && e.getAttribute('role') === 'button') return false;\n        const cls = (e.className && typeof e.className === 'string') ? e.className : '';\n        if (/btn|button|fire|shoot|jump|reload|crouch|scope|ads|menu|pause|pad|stick|joy/i.test(cls)) return false;\n      }\n      return true;\n    };\n    let fallback = null;\n    const xs = [0.70, 0.62, 0.78, 0.55, 0.84];\n    const ys = [0.35, 0.48, 0.25, 0.58];\n    for (const yf of ys) {\n      for (const xf of xs) {\n        const cx = iw * xf, cy = ih * yf;\n        if (!isSafe(cx, cy)) continue;\n        if (!fallback) fallback = { x: cx, y: cy, w: iw, h: ih };\n        if (isSafe(cx - 28, cy) && isSafe(cx + 28, cy) && isSafe(cx, cy - 28) && isSafe(cx, cy + 28)) {\n          return { x: cx, y: cy, w: iw, h: ih };\n        }\n      }\n    }\n    return fallback || { x: iw * 0.70, y: ih * 0.35, w: iw, h: ih };\n  };\n  const updateLocalTeam = () => {\n    if (st.smap && typeof st.smap.values === 'function') {\n      for (const v of st.smap.values()) {\n        if (v && v.local === true && (v.team === 0 || v.team === 1)) { st.localTeam = v.team; return; }\n      }\n    }\n    try {\n      if (document.querySelector('.tt-team.t0 .tt-row.me, .tt-team.t0 .me')) { st.localTeam = 0; return; }\n      if (document.querySelector('.tt-team.t1 .tt-row.me, .tt-team.t1 .me')) { st.localTeam = 1; return; }\n    } catch {}\n    if (st.localTeam !== null) return;\n    for (const p of st.pmap.values()) {\n      if (!p || (p.team !== 0 && p.team !== 1)) continue;\n      if (p.isLocal || p.local || p.isSelf || p.self || p.me) { st.localTeam = p.team; return; }\n    }\n    try {\n      const nicks = new Set();\n      for (const store of [localStorage, sessionStorage]) {\n        if (!store) continue;\n        for (let i = 0; i < store.length; i++) {\n          const k = store.key(i);\n          const raw = k ? store.getItem(k) : null;\n          if (!raw || raw[0] !== '{') continue;\n          try {\n            const parsed = JSON.parse(raw);\n            const n = parsed?.nickname || parsed?.name || parsed?.username || parsed?.playerName || parsed?.user?.nickname;\n            if (typeof n === 'string' && n.trim()) nicks.add(n.trim().toLowerCase());\n          } catch {}\n        }\n      }\n      if (nicks.size > 0) {\n        for (const p of st.pmap.values()) {\n          if (p && typeof p.name === 'string' && nicks.has(p.name.trim().toLowerCase()) && (p.team === 0 || p.team === 1)) { st.localTeam = p.team; return; }\n        }\n        for (const t of [0, 1]) {\n          const rows = document.querySelectorAll(`.tt-team.t${t} .tt-row .nm`);\n          for (let i = 0; i < rows.length; i++) {\n            const rn = rows[i].textContent?.trim().toLowerCase();\n            if (rn && nicks.has(rn)) { st.localTeam = t; return; }\n          }\n        }\n      }\n    } catch {}\n  };\n  const findCam = () => {\n    const cams = [];\n    for (const p of st.pmap.values()) {\n      let root = p?.visual?.root;\n      while (root && root.parent) root = root.parent;\n      if (!root) continue;\n      const walk = (o, d) => {\n        if (!o || d > 5) return;\n        if (o.isPerspectiveCamera === true && o.far >= 100) cams.push(o);\n        if (Array.isArray(o.children)) for (const c of o.children) walk(c, d + 1);\n      };\n      walk(root, 0);\n      if (cams.length) break;\n    }\n    if (!cams.length) return null;\n    cams.sort((a, b) => (b.far || 0) - (a.far || 0));\n    return cams[0];\n  };\n  const buildMapMeshes = (cam) => {\n    let scene = cam; while (scene && scene.parent) scene = scene.parent;\n    if (!scene) return [];\n    const playerRoots = new Set();\n    for (const p of st.pmap.values()) { if (p?.visual?.root) playerRoots.add(p.visual.root); }\n    const list = [];\n    const walk = (o) => {\n      if (!o || o.visible === false || playerRoots.has(o)) return;\n      if (o.isMesh && !o.isSkinnedMesh && o.geometry?.attributes?.position && o.matrixWorld?.elements) {\n        const mat = o.material;\n        const isGlass = mat && mat.transparent && typeof mat.opacity === 'number' && mat.opacity < 0.75;\n        if (!isGlass) {\n          const pos = o.geometry.attributes.position;\n          const count = pos.count | 0;\n          if (count >= 12 && count <= 150000) {\n            if (!o.geometry.boundingBox && typeof o.geometry.computeBoundingBox === 'function') o.geometry.computeBoundingBox();\n            const bb = o.geometry.boundingBox; const m = o.matrixWorld.elements;\n            if (bb) {\n              let minX=Infinity,minY=Infinity,minZ=Infinity,maxX=-Infinity,maxY=-Infinity,maxZ=-Infinity;\n              const xs=[bb.min.x,bb.max.x], ys=[bb.min.y,bb.max.y], zs=[bb.min.z,bb.max.z];\n              for (let ix=0;ix<2;ix++) for (let iy=0;iy<2;iy++) for (let iz=0;iz<2;iz++) {\n                const x=xs[ix], y=ys[iy], z=zs[iz];\n                const wx=m[0]*x+m[4]*y+m[8]*z+m[12], wy=m[1]*x+m[5]*y+m[9]*z+m[13], wz=m[2]*x+m[6]*y+m[10]*z+m[14];\n                if (wx<minX) minX=wx; if (wx>maxX) maxX=wx;\n                if (wy<minY) minY=wy; if (wy>maxY) maxY=wy;\n                if (wz<minZ) minZ=wz; if (wz>maxZ) maxZ=wz;\n              }\n              const maxExt = Math.max(maxX-minX, maxY-minY, maxZ-minZ);\n              if (maxExt >= 0.4 && maxExt <= 450.0) {\n                const triCount = o.geometry.index ? ((o.geometry.index.count/3)|0) : ((count/3)|0);\n                list.push({ triCount, minX, minY, minZ, maxX, maxY, maxZ });\n              }\n            }\n          }\n        }\n      }\n      if (Array.isArray(o.children)) for (const c of o.children) walk(c);\n    };\n    walk(scene);\n    return list;\n  };\n  const buildMeshBvh = (arr, idx, triCount) => {\n    if (triCount <= 24) return null;\n    const triIdx = new Int32Array(triCount);\n    const cx = new Float32Array(triCount), cy = new Float32Array(triCount), cz = new Float32Array(triCount);\n    const tMinX = new Float32Array(triCount), tMaxX = new Float32Array(triCount);\n    const tMinY = new Float32Array(triCount), tMaxY = new Float32Array(triCount);\n    const tMinZ = new Float32Array(triCount), tMaxZ = new Float32Array(triCount);\n    for (let t = 0; t < triCount; t++) {\n      triIdx[t] = t;\n      let i0, i1, i2;\n      if (idx) { i0 = idx[t*3]*3; i1 = idx[t*3+1]*3; i2 = idx[t*3+2]*3; }\n      else { i0 = t*9; i1 = i0+3; i2 = i0+6; }\n      const x0=arr[i0], y0=arr[i0+1], z0=arr[i0+2], x1=arr[i1], y1=arr[i1+1], z1=arr[i1+2], x2=arr[i2], y2=arr[i2+1], z2=arr[i2+2];\n      tMinX[t]=Math.min(x0,x1,x2); tMaxX[t]=Math.max(x0,x1,x2);\n      tMinY[t]=Math.min(y0,y1,y2); tMaxY[t]=Math.max(y0,y1,y2);\n      tMinZ[t]=Math.min(z0,z1,z2); tMaxZ[t]=Math.max(z0,z1,z2);\n      cx[t]=(x0+x1+x2)/3; cy[t]=(y0+y1+y2)/3; cz[t]=(z0+z1+z2)/3;\n    }\n    const build = (start, end, depth) => {\n      let minX=Infinity,minY=Infinity,minZ=Infinity,maxX=-Infinity,maxY=-Infinity,maxZ=-Infinity;\n      for (let k=start;k<end;k++) { const t=triIdx[k]; if(tMinX[t]<minX)minX=tMinX[t]; if(tMaxX[t]>maxX)maxX=tMaxX[t]; if(tMinY[t]<minY)minY=tMinY[t]; if(tMaxY[t]>maxY)maxY=tMaxY[t]; if(tMinZ[t]<minZ)minZ=tMinZ[t]; if(tMaxZ[t]>maxZ)maxZ=tMaxZ[t]; }\n      const cnt = end - start;\n      if (cnt <= 8 || depth >= 16) return { minX, minY, minZ, maxX, maxY, maxZ, start, cnt, left: null, right: null };\n      const dx=maxX-minX, dy=maxY-minY, dz=maxZ-minZ;\n      const cArr = (dx>=dy && dx>=dz) ? cx : (dy>=dz ? cy : cz);\n      const midVal = (dx>=dy && dx>=dz) ? (minX+maxX)*0.5 : (dy>=dz ? (minY+maxY)*0.5 : (minZ+maxZ)*0.5);\n      let i=start, j=end-1;\n      while (i <= j) { if (cArr[triIdx[i]] < midVal) i++; else { const tmp=triIdx[i]; triIdx[i]=triIdx[j]; triIdx[j]=tmp; j--; } }\n      if (i <= start || i >= end) i = (start + end) >> 1;\n      return { minX, minY, minZ, maxX, maxY, maxZ, start: 0, cnt: 0, left: build(start, i, depth+1), right: build(i, end, depth+1) };\n    };\n    return { root: build(0, triCount, 0), triIdx };\n  };\n  const loadCollision = async () => {\n    if (st.colLoading || st.colReady) return;\n    st.colLoading = true;\n    try {\n      const sceneNames = new Set();\n      let rootScene = st.cam; while (rootScene && rootScene.parent) rootScene = rootScene.parent;\n      const collectNames = (o, d) => { if (!o || d > 3) return; if (typeof o.name === 'string' && o.name.trim()) sceneNames.add(o.name.trim().toLowerCase()); if (Array.isArray(o.children)) for (const c of o.children) collectNames(c, d+1); };\n      if (rootScene) collectNames(rootScene, 0);\n      let best = null, bestD = Infinity;\n      let sMinX=Infinity, sMinZ=Infinity, sMaxX=-Infinity, sMaxZ=-Infinity, triSum=0;\n      for (const m of st.mapMeshes) {\n        const ext = Math.max(m.maxX-m.minX, m.maxY-m.minY, m.maxZ-m.minZ);\n        if (ext < 220) { if(m.minX<sMinX)sMinX=m.minX; if(m.maxX>sMaxX)sMaxX=m.maxX; if(m.minZ<sMinZ)sMinZ=m.minZ; if(m.maxZ>sMaxZ)sMaxZ=m.maxZ; triSum += m.triCount||0; }\n      }\n      const idxList = await fetch('https://assets.shootingpoint.xyz/assets/maps/index.json').then(r => r.json());\n      for (const m of idxList) {\n        if (!m || !m.assetBase) continue;\n        const idL=(m.id||'').toLowerCase(), nmL=(m.name||'').toLowerCase(), pkL=(m.pack||'').toLowerCase();\n        if ((idL && sceneNames.has(idL)) || (nmL && sceneNames.has(nmL)) || (pkL && sceneNames.has(pkL))) { best = m; break; }\n      }\n      if (!best && Number.isFinite(sMinX)) {\n        for (const m of idxList) {\n          if (!m || !m.bounds || !m.assetBase) continue; const b = m.bounds;\n          const d = Math.abs(b.min[0]-sMinX)+Math.abs(b.max[0]-sMaxX)+Math.abs(b.min[2]-sMinZ)+Math.abs(b.max[2]-sMaxZ)+(m.tris ? Math.abs(m.tris-triSum)*0.002 : 0);\n          if (d < bestD) { bestD = d; best = m; }\n        }\n      }\n      if (!best) { st.colLoading = false; return; }\n      const ab = await fetch('https://assets.shootingpoint.xyz' + best.assetBase + '/collision.glb').then(r => r.arrayBuffer());\n      const dv = new DataView(ab); const jLen = dv.getUint32(12, true);\n      const gltf = JSON.parse(new TextDecoder().decode(new Uint8Array(ab, 20, jLen)));\n      const binOff = 20 + jLen + 8;\n      const meshes = []; const accs = gltf.accessors || []; const bvs = gltf.bufferViews || [];\n      const meshMat = new Map();\n      for (const n of (gltf.nodes || [])) { if (n && typeof n.mesh === 'number') meshMat.set(n.mesh, String(n.extras?.material || n.name || '').toUpperCase()); }\n      const skipRe = /^(CLOTH|GLA|CLIP|FENCE|WIRE|NET|LEAF|WATER|GRASS|TRIGGER|INVIS|NONE|TH_BARBEDWIRE)/;\n      const gltfMeshes = gltf.meshes || [];\n      for (let mi = 0; mi < gltfMeshes.length; mi++) {\n        if (skipRe.test(meshMat.get(mi) || '')) continue;\n        for (const prim of (gltfMeshes[mi].primitives || [])) {\n          const pAcc = accs[prim.attributes?.POSITION], iAcc = prim.indices !== undefined ? accs[prim.indices] : null;\n          if (!pAcc) continue; const pBv = bvs[pAcc.bufferView]; if (!pBv) continue;\n          const pOff = binOff + (pBv.byteOffset || 0) + (pAcc.byteOffset || 0);\n          const arr = new Float32Array(ab, pOff, pAcc.count * 3);\n          let idx = null, triCount = (pAcc.count / 3) | 0;\n          if (iAcc) { const iBv = bvs[iAcc.bufferView]; if (iBv) { const iOff = binOff + (iBv.byteOffset || 0) + (iAcc.byteOffset || 0); idx = iAcc.componentType === 5125 ? new Uint32Array(ab, iOff, iAcc.count) : new Uint16Array(ab, iOff, iAcc.count); triCount = (iAcc.count / 3) | 0; } }\n          const mn = pAcc.min || [-999,-999,-999], mx = pAcc.max || [999,999,999];\n          if (triCount > 0) meshes.push({ arr, idx, triCount, bvh: null, minX: mn[0], minY: mn[1], minZ: mn[2], maxX: mx[0], maxY: mx[1], maxZ: mx[2] });\n        }\n      }\n      st.colMeshes = meshes; st.bvhIdx = 0; st.colReady = true;\n    } catch {}\n    st.colLoading = false;\n  };\n  const bvhStack = new Array(64);\n  const hitWorldBox = (b, ox, oy, oz, dx, dy, dz, maxT) => {\n    let tmin = 0, tmax = maxT;\n    if (Math.abs(dx) < 1e-8) { if (ox < b.minX || ox > b.maxX) return false; } else { const invD = 1/dx; let t1=(b.minX-ox)*invD, t2=(b.maxX-ox)*invD; if(t1>t2){const t=t1;t1=t2;t2=t;} if(t1>tmin)tmin=t1; if(t2<tmax)tmax=t2; if(tmin>tmax)return false; }\n    if (Math.abs(dy) < 1e-8) { if (oy < b.minY || oy > b.maxY) return false; } else { const invD = 1/dy; let t1=(b.minY-oy)*invD, t2=(b.maxY-oy)*invD; if(t1>t2){const t=t1;t1=t2;t2=t;} if(t1>tmin)tmin=t1; if(t2<tmax)tmax=t2; if(tmin>tmax)return false; }\n    if (Math.abs(dz) < 1e-8) { if (oz < b.minZ || oz > b.maxZ) return false; } else { const invD = 1/dz; let t1=(b.minZ-oz)*invD, t2=(b.maxZ-oz)*invD; if(t1>t2){const t=t1;t1=t2;t2=t;} if(t1>tmin)tmin=t1; if(t2<tmax)tmax=t2; if(tmin>tmax)return false; }\n    return true;\n  };\n  const testTri = (arr, idx, t, lox, loy, loz, ldx, ldy, ldz, maxT) => {\n    let i0, i1, i2;\n    if (idx) { i0=idx[t*3]*3; i1=idx[t*3+1]*3; i2=idx[t*3+2]*3; } else { i0=t*9; i1=i0+3; i2=i0+6; }\n    const ax=arr[i0], ay=arr[i0+1], az=arr[i0+2];\n    const e1x=arr[i1]-ax, e1y=arr[i1+1]-ay, e1z=arr[i1+2]-az;\n    const e2x=arr[i2]-ax, e2y=arr[i2+1]-ay, e2z=arr[i2+2]-az;\n    const px=ldy*e2z-ldz*e2y, py=ldz*e2x-ldx*e2z, pz=ldx*e2y-ldy*e2x;\n    const det=e1x*px+e1y*py+e1z*pz; if (det > -1e-6 && det < 1e-6) return false;\n    const invDet = 1/det, tx=lox-ax, ty=loy-ay, tz=loz-az;\n    const u = (tx*px+ty*py+tz*pz)*invDet; if (u < 0 || u > 1) return false;\n    const qx=ty*e1z-tz*e1y, qy=tz*e1x-tx*e1z, qz=tx*e1y-ty*e1x;\n    const v = (ldx*qx+ldy*qy+ldz*qz)*invDet; if (v < 0 || u + v > 1) return false;\n    const dist = (e2x*qx+e2y*qy+e2z*qz)*invDet;\n    return dist > 0.05 && dist < maxT;\n  };\n  const rayHitsMesh = (m, ox, oy, oz, dx, dy, dz, maxT) => {\n    const arr = m.arr, idx = m.idx;\n    if (!m.bvh) {\n      if (m.triCount > 24) return false;\n      for (let t = 0; t < m.triCount; t++) if (testTri(arr, idx, t, ox, oy, oz, dx, dy, dz, maxT)) return true;\n      return false;\n    }\n    const triIdx = m.bvh.triIdx; let sp = 0, triChecks = 0; bvhStack[sp++] = m.bvh.root;\n    while (sp > 0) {\n      const node = bvhStack[--sp];\n      if (!hitWorldBox(node, ox, oy, oz, dx, dy, dz, maxT)) continue;\n      if (node.cnt > 0) {\n        for (let k = 0; k < node.cnt; k++) { if (++triChecks > 2048) return false; if (testTri(arr, idx, triIdx[node.start+k], ox, oy, oz, dx, dy, dz, maxT)) return true; }\n      } else { if (node.left) bvhStack[sp++] = node.left; if (node.right) bvhStack[sp++] = node.right; }\n    }\n    return false;\n  };\n  const isPointVisible = (camPos, tx, ty, tz) => {\n    const dx0=tx-camPos[0], dy0=ty-camPos[1], dz0=tz-camPos[2];\n    const dist = Math.hypot(dx0, dy0, dz0);\n    if (!Number.isFinite(dist) || dist < 0.4) return true;\n    const maxT = dist - 0.16; if (maxT <= 0.05) return true;\n    const invD = 1.0/dist, dx=dx0*invD, dy=dy0*invD, dz=dz0*invD;\n    const meshes = st.colMeshes;\n    for (let i = 0; i < meshes.length; i++) {\n      const m = meshes[i];\n      if (!hitWorldBox(m, camPos[0], camPos[1], camPos[2], dx, dy, dz, maxT)) continue;\n      if (rayHitsMesh(m, camPos[0], camPos[1], camPos[2], dx, dy, dz, maxT)) return false;\n    }\n    return true;\n  };\n  const traceMask = (camPos, px, py, pz, bones) => {\n    let b0x=px, b0y=py+1.60, b0z=pz, b1x=px, b1y=py+1.25, b1z=pz, b2x=px, b2y=py+0.90, b2z=pz;\n    if (bones) {\n      const e0 = bones[0]?.matrixWorld?.elements; if (e0 && Number.isFinite(e0[12])) { b0x=e0[12]; b0y=e0[13]; b0z=e0[14]; }\n      const e1 = bones[1]?.matrixWorld?.elements || bones[4]?.matrixWorld?.elements; if (e1 && Number.isFinite(e1[12])) { b1x=e1[12]; b1y=e1[13]; b1z=e1[14]; }\n      const e2 = bones[2]?.matrixWorld?.elements; if (e2 && Number.isFinite(e2[12])) { b2x=e2[12]; b2y=e2[13]; b2z=e2[14]; }\n    }\n    return (isPointVisible(camPos, b0x, b0y, b0z) ? 1 : 0) | (isPointVisible(camPos, b1x, b1y, b1z) ? 2 : 0) | (isPointVisible(camPos, b2x, b2y, b2z) ? 4 : 0);\n  };\n  const BONE_NAMES = ['Head','Spine3','Pelvis','Neck','Spine2','L_UpperArm','L_Forearm','L_Hand','R_UpperArm','R_Forearm','R_Hand','L_Thigh','L_Calf','L_Foot','R_Thigh','R_Calf','R_Foot'];\n  const getBones = (root, model) => {\n    if (!root && !model) return null;\n    const key = root || model;\n    let cached = st.boneCache.get(key);\n    if (cached && cached[0]) return cached;\n    const byName = Object.create(null); const seen = new Set();\n    const walk = (n) => { if (!n || typeof n !== 'object' || seen.has(n)) return; seen.add(n); if (n.isBone && n.name && !byName[n.name]) byName[n.name] = n; if (Array.isArray(n.children)) for (const c of n.children) walk(c); };\n    if (root) walk(root); if (!byName.Head && model && model !== root) walk(model);\n    cached = BONE_NAMES.map(name => byName[name] || null);\n    if (cached[0]) st.boneCache.set(key, cached);\n    return cached;\n  };\n  const encodeName = (s) => { if (!s) return ''; const bytes = new TextEncoder().encode(String(s).slice(0,24)); let o=''; for (let i=0;i<bytes.length;i++) o += bytes[i].toString(16).padStart(2,'0'); return o; };\n  const mul4 = (a, b) => { const o=new Array(16); for(let r=0;r<4;r++) for(let c=0;c<4;c++) o[c*4+r]=a[r]*b[c*4]+a[4+r]*b[c*4+1]+a[8+r]*b[c*4+2]+a[12+r]*b[c*4+3]; return o; };\n  if (!st.rafInstalled) {\n    st.rafInstalled = true;\n    const tick = () => {\n      const nowMs = performance.now();\n      if (nowMs > st.expiresAt) { st.rafInstalled = false; pbEmit(st.gen + '|DEAD'); return; }\n      requestAnimationFrame(tick);\n      if (nowMs - st.lastSentAt < 13) return;\n      st.lastSentAt = nowMs;\n      if (!st.cam || !st.cam.parent) {\n        st.cam = findCam(); st.mapMeshes = []; st.colMeshes = []; st.colReady = false; st.colLoading = false; st.bvhIdx = 0;\n      }\n      if (st.checkVisibility && st.cam && !st.colReady && !st.colLoading && (nowMs - st.lastMeshCheckAt) >= 800) {\n        st.lastMeshCheckAt = nowMs;\n        st.mapMeshes = buildMapMeshes(st.cam);\n        if (st.mapMeshes.length > 0) loadCollision();\n      }\n      if (st.checkVisibility && st.colReady && st.bvhIdx < st.colMeshes.length) {\n        const bm = st.colMeshes[st.bvhIdx++];\n        if (bm && !bm.bvh && bm.triCount > 24) bm.bvh = buildMeshBvh(bm.arr, bm.idx, bm.triCount);\n      }\n      const cam = st.cam;\n      if (!cam || !cam.matrixWorldInverse || !cam.projectionMatrix) return;\n      const vp = mul4(cam.projectionMatrix.elements, cam.matrixWorldInverse.elements);\n      const ce = cam.matrixWorld.elements;\n      const lx = ce[12], ly = ce[13], lz = ce[14];\n      const fwdX = -ce[8], fwdY = -ce[9], fwdZ = -ce[10];\n      const camPos = [lx, ly, lz];\n      updateLocalTeam();\n      let rayBudget = st.checkVisibility ? 2 : 0;\n      let pstr = '';\n      for (const [k, p] of st.pmap.entries()) {\n        if (!p || !p.alive || (typeof p.hp === 'number' && p.hp <= 0)) continue;\n        if (p.local || p.isLocal || p.isSelf || p.self || p.me) continue;\n        const root = p.visual?.root; if (!root) continue;\n        const pe = root.matrixWorld?.elements;\n        const px = pe ? pe[12] : (p.x || 0), py = pe ? pe[13] : (p.y || 0), pz = pe ? pe[14] : (p.z || 0);\n        if (!Number.isFinite(px) || !Number.isFinite(py) || !Number.isFinite(pz)) continue;\n        const aff = st.localTeam === null ? 2 : (p.team === st.localTeam ? 0 : 1);\n        let bones = getBones(root, p.visual?.model);\n        if ((!bones || !bones[0]?.matrixWorld?.elements) && p.networkVisible !== false && typeof root.updateMatrixWorld === 'function') {\n          root.updateMatrixWorld(true); bones = getBones(root, p.visual?.model);\n        }\n        let visMask = 7;\n        if (p.networkVisible === false) {\n          visMask = 0;\n        } else if (st.checkVisibility && st.colReady && st.colMeshes.length > 0 && aff === 1) {\n          const cachedVis = st.visCache.get(k);\n          const inFront = ((px - lx) * fwdX + (py - ly) * fwdY + (pz - lz) * fwdZ) > -1.0;\n          if (!inFront) { visMask = cachedVis ? cachedVis.mask : 7; }\n          else if (cachedVis && (nowMs - cachedVis.at) < 85) { visMask = cachedVis.mask; }\n          else if (rayBudget > 0) {\n            rayBudget--;\n            visMask = traceMask(camPos, px, py, pz, bones);\n            st.visCache.set(k, { mask: visMask, at: nowMs });\n          } else if (cachedVis) { visMask = cachedVis.mask; }\n        }\n        let bstr = '';\n        if (bones) {\n          for (let bi = 0; bi < bones.length; bi++) {\n            const be = bones[bi]?.matrixWorld?.elements;\n            if (be && Number.isFinite(be[12])) bstr += `,1,${be[12].toFixed(2)},${be[13].toFixed(2)},${be[14].toFixed(2)}`;\n            else bstr += ',0,0,0,0';\n          }\n        }\n        pstr += `${k},${encodeName(p.name)},${px.toFixed(3)},${py.toFixed(3)},${pz.toFixed(3)},${visMask},${aff},${Math.round(p.hp||100)}${bstr};`;\n      }\n      if (!st.aimSafe || (nowMs - st.lastSafeScanAt) >= 600) {\n        st.lastSafeScanAt = nowMs;\n        st.aimSafe = scanAimSafe();\n      }\n      const sf = st.aimSafe;\n      const vpStr = vp.map(v => Number.isFinite(v) ? v.toFixed(5) : '0').join(',');\n      pbEmit(`${st.gen}|${vpStr}|${lx.toFixed(3)},${ly.toFixed(3)},${lz.toFixed(3)},${document.pointerLockElement?1:0},,${sf.x.toFixed(1)},${sf.y.toFixed(1)},${sf.w},${sf.h}|${pstr}`);\n    };\n    requestAnimationFrame(tick);\n  }\n  return 'started';\n}";
    }

    public static String e(String str) {
        if (str == null || str.isEmpty()) {
            return null;
        }
        int indexOf = str.indexOf("://");
        if (indexOf < 0) {
            return str.startsWith("/") ? str : "/".concat(str);
        }
        int indexOf2 = str.indexOf(47, indexOf + 3);
        return indexOf2 >= 0 ? str.substring(indexOf2) : "/";
    }

    /* JADX WARN: Removed duplicated region for block: B:130:0x013d A[SYNTHETIC] */
    /* JADX WARN: Removed duplicated region for block: B:44:0x0110 A[Catch: all -> 0x0109, TryCatch #5 {all -> 0x0109, blocks: (B:3:0x000b, B:4:0x005a, B:8:0x0063, B:15:0x0071, B:18:0x007b, B:20:0x0080, B:22:0x0086, B:24:0x008e, B:26:0x0094, B:29:0x009a, B:31:0x00a4, B:33:0x00b5, B:35:0x00bf, B:39:0x00d3, B:42:0x00eb, B:44:0x0110, B:117:0x011c, B:119:0x012f, B:122:0x0137, B:51:0x015a, B:59:0x017a, B:61:0x0182, B:70:0x01a4, B:105:0x01ca, B:73:0x01d1, B:75:0x01d7, B:80:0x01ea, B:84:0x01fd, B:91:0x0205, B:98:0x0225, B:107:0x023d, B:139:0x009d, B:150:0x0146, B:152:0x014c, B:157:0x0155), top: B:2:0x000b, inners: #0, #4 }] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public static String f() {
        JSONArray jSONArray;
        InputStream inputStream;
        int read;
        int i;
        LocalSocket localSocket = new LocalSocket();
        try {
            localSocket.connect(new LocalSocketAddress(a(), LocalSocketAddress.Namespace.ABSTRACT));
            Log.i("PB_CDP", "fetchTargetWsPath: connected to " + a());
            localSocket.setSoTimeout(3000);
            OutputStream outputStream = localSocket.getOutputStream();
            outputStream.write("GET /json/list HTTP/1.1\r\nHost: localhost\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            outputStream.flush();
            InputStream inputStream2 = localSocket.getInputStream();
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            byte[] bArr = new byte[4096];
            long uptimeMillis = SystemClock.uptimeMillis() + 3000;
            int i2 = -1;
            int i3 = -1;
            int i4 = -1;
            while (true) {
                int i5 = 0;
                if (SystemClock.uptimeMillis() >= uptimeMillis) {
                    break;
                }
                try {
                    read = inputStream2.read(bArr);
                } catch (IOException e) {
                    inputStream = inputStream2;
                    String message = e.getMessage();
                    if (message == null) {
                        throw e;
                    }
                    if (!message.contains("Try again")) {
                        throw e;
                    }
                }
                if (read == i2) {
                    break;
                }
                if (read == 0) {
                    inputStream = inputStream2;
                    inputStream2 = inputStream;
                    i2 = -1;
                } else {
                    byteArrayOutputStream.write(bArr, 0, read);
                    byte[] byteArray = byteArrayOutputStream.toByteArray();
                    if (i3 < 0) {
                        int i6 = 0;
                        while (true) {
                            if (i6 > byteArray.length - 4) {
                                i3 = -1;
                                break;
                            }
                            if (byteArray[i6] == 13 && byteArray[i6 + 1] == 10 && byteArray[i6 + 2] == 13 && byteArray[i6 + 3] == 10) {
                                i3 = i6 + 4;
                                break;
                            }
                            i6++;
                        }
                        if (i3 >= 0) {
                            String[] split = new String(byteArray, 0, i3, StandardCharsets.US_ASCII).split("\r\n");
                            int length = split.length;
                            int i7 = 0;
                            while (true) {
                                if (i7 >= length) {
                                    inputStream = inputStream2;
                                    i = -1;
                                    break;
                                }
                                String str = split[i7];
                                int indexOf = str.indexOf(58);
                                if (indexOf > 0) {
                                    inputStream = inputStream2;
                                    if (str.substring(i5, indexOf).trim().equalsIgnoreCase("Content-Length")) {
                                        try {
                                            i = Integer.parseInt(str.substring(indexOf + 1).trim());
                                            break;
                                        } catch (NumberFormatException unused) {
                                            continue;
                                        }
                                    } else {
                                        continue;
                                    }
                                } else {
                                    inputStream = inputStream2;
                                }
                                i7++;
                                inputStream2 = inputStream;
                                i5 = 0;
                            }
                            Log.i("PB_CDP", "fetchTargetWsPath: headerEndBytes=" + i3 + " contentLength=" + i);
                            i4 = i;
                            if (i3 < 0) {
                                int length2 = byteArray.length - i3;
                                if (i4 >= 0 && length2 >= i4) {
                                    break;
                                }
                                if (i4 < 0 && length2 > 0) {
                                    String trim = new String(byteArray, i3, length2, StandardCharsets.UTF_8).trim();
                                    if (trim.startsWith("[") && trim.endsWith("]")) {
                                        try {
                                            jSONArray = new JSONArray(trim);
                                            break;
                                        } catch (Exception unused2) {
                                            continue;
                                        }
                                    }
                                }
                            } else {
                                continue;
                            }
                            inputStream2 = inputStream;
                            i2 = -1;
                        }
                    }
                    inputStream = inputStream2;
                    if (i3 < 0) {
                    }
                    inputStream2 = inputStream;
                    i2 = -1;
                }
            }
            jSONArray = null;
            if (i3 < 0) {
                Log.i("PB_CDP", "fetchTargetWsPath: null (no header end, totalBytes=" + byteArrayOutputStream.size() + ")");
                try {
                    localSocket.close();
                    return null;
                } catch (IOException unused3) {
                    return null;
                }
            }
            byte[] byteArray2 = byteArrayOutputStream.toByteArray();
            int length3 = byteArray2.length - i3;
            if (length3 <= 0) {
                Log.i("PB_CDP", "fetchTargetWsPath: null (empty body, headerEndBytes=" + i3 + ")");
                try {
                    localSocket.close();
                    return null;
                } catch (IOException unused4) {
                    return null;
                }
            }
            if (i4 < 0 || length3 < i4) {
                i4 = length3;
            }
            String trim2 = new String(byteArray2, i3, i4, StandardCharsets.UTF_8).trim();
            Log.i("PB_CDP", "fetchTargetWsPath: bodyLen=" + trim2.length());
            if (jSONArray == null) {
                try {
                    jSONArray = new JSONArray(trim2);
                } catch (Exception e2) {
                    Log.i("PB_CDP", "fetchTargetWsPath: null (json err: " + e2.getMessage() + ")");
                    try {
                        localSocket.close();
                        return null;
                    } catch (IOException unused5) {
                        return null;
                    }
                }
            }
            String str2 = null;
            for (int i8 = 0; i8 < jSONArray.length(); i8++) {
                JSONObject jSONObject = jSONArray.getJSONObject(i8);
                if ("page".equals(jSONObject.optString("type", ""))) {
                    String optString = jSONObject.optString("webSocketDebuggerUrl", "");
                    String optString2 = jSONObject.optString("url", "");
                    String e3 = e(optString);
                    if (e3 != null) {
                        if (optString2.contains("shootingpoint")) {
                            Log.i("PB_CDP", "fetchTargetWsPath: target=" + e3);
                            try {
                                localSocket.close();
                            } catch (IOException unused6) {
                            }
                            return e3;
                        }
                        if (str2 == null) {
                            str2 = e3;
                        }
                    }
                }
            }
            Log.i("PB_CDP", "fetchTargetWsPath: fallback=" + str2);
            try {
                localSocket.close();
            } catch (IOException unused7) {
            }
            return str2;
        } catch (Throwable th) {
            try {
                localSocket.close();
            } catch (IOException unused8) {
            }
            throw th;
        }
    }

    public final void c() {
        try {
            LocalSocket localSocket = this.g;
            if (localSocket != null) {
                localSocket.close();
            }
        } catch (IOException unused) {
        }
        this.g = null;
        this.h = null;
        this.i = null;
    }

    public final boolean d(String str) {
        int read;
        LocalSocket localSocket = new LocalSocket();
        localSocket.connect(new LocalSocketAddress(a(), LocalSocketAddress.Namespace.ABSTRACT));
        localSocket.setSoTimeout(4);
        this.g = localSocket;
        this.h = localSocket.getInputStream();
        this.i = localSocket.getOutputStream();
        byte[] bArr = new byte[16];
        new SecureRandom().nextBytes(bArr);
        this.i.write(("GET " + str + " HTTP/1.1\r\nHost: localhost\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: " + Base64.encodeToString(bArr, 2) + "\r\nSec-WebSocket-Version: 13\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        this.i.flush();
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        long uptimeMillis = SystemClock.uptimeMillis() + 3000;
        while (SystemClock.uptimeMillis() < uptimeMillis) {
            try {
                read = this.h.read();
            } catch (IOException unused) {
            }
            if (read < 0) {
                return false;
            }
            byteArrayOutputStream.write(read);
            byte[] byteArray = byteArrayOutputStream.toByteArray();
            int length = byteArray.length;
            if (length >= 4 && byteArray[length - 4] == 13 && byteArray[length - 3] == 10 && byteArray[length - 2] == 13 && byteArray[length - 1] == 10) {
                String str2 = new String(byteArray, StandardCharsets.US_ASCII);
                int indexOf = str2.indexOf("\r\n");
                Log.i("PB_CDP", "WS handshake status: " + (indexOf > 0 ? str2.substring(0, indexOf) : str2.trim()));
                return str2.contains("101");
            }
        }
        return false;
    }

    public final void g() {
        try {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("contextId", this.j);
            jSONObject.put("expression", "(() => { const h = globalThis[Symbol.for('" + AbstractC0003d.c(new byte[]{92, 40, 11, -12, -123, -71, -99, 105, 83, 35}, 47) + "')] || (globalThis[Symbol.for('" + AbstractC0003d.c(new byte[]{92, 40, 11, -12, -123, -71, -99, 105, 83, 35}, 47) + "')] = {}); h.transport = 'poll'; })()");
            jSONObject.put("silent", true);
            m("Runtime.evaluate", jSONObject);
            JSONObject jSONObject2 = new JSONObject();
            jSONObject2.put("objectId", this.q);
            jSONObject2.put("functionDeclaration", b());
            JSONArray jSONArray = new JSONArray();
            jSONArray.put(new JSONObject().put("value", String.valueOf(this.v)));
            jSONArray.put(new JSONObject().put("value", this.f2a.n));
            jSONObject2.put("arguments", jSONArray);
            this.d = this.f2a.n;
            jSONObject2.put("silent", true);
            jSONObject2.put("returnByValue", true);
            m("Runtime.callFunctionOn", jSONObject2);
            Log.i("PB_CDP", "Stream Started");
            this.b.a("ESP Stream Active");
        } catch (Exception unused) {
        }
    }

    public final int h() {
        long uptimeMillis = SystemClock.uptimeMillis() + 2000;
        while (SystemClock.uptimeMillis() < uptimeMillis) {
            try {
                int read = this.h.read();
                if (read >= 0) {
                    return read;
                }
                throw new IOException("EOF");
            } catch (IOException e) {
                if (e.getMessage() != null && e.getMessage().contains("EOF")) {
                    throw e;
                }
            }
        }
        throw new IOException("Read timeout");
    }

    public final void i(byte[] bArr, int i) {
        int read;
        long uptimeMillis = SystemClock.uptimeMillis() + 3000;
        int i2 = 0;
        while (i2 < i) {
            if (SystemClock.uptimeMillis() > uptimeMillis) {
                throw new IOException("Read timeout");
            }
            try {
                read = this.h.read(bArr, i2, i - i2);
            } catch (IOException e) {
                if (e.getMessage() == null) {
                    continue;
                } else if (e.getMessage().contains("EOF")) {
                    throw e;
                }
            }
            if (read < 0) {
                throw new IOException("EOF");
            }
            i2 += read;
        }
    }

    public final void j() {
        this.j = 0;
        this.k.clear();
        this.l.clear();
        this.p = -1;
        this.o = -1;
        this.n = -1;
        this.m = -1;
        this.q = "";
        this.r = "";
        this.s = "";
        this.t = false;
        this.u = false;
        this.G = null;
    }

    public final void k() {
        this.v++;
        this.u = false;
        this.q = "";
        this.r = "";
        this.t = false;
        this.z = false;
        this.p = -1;
        this.o = -1;
        this.n = -1;
        this.m = -1;
    }

    /* JADX WARN: Removed duplicated region for block: B:175:0x00cf A[SYNTHETIC] */
    /* JADX WARN: Removed duplicated region for block: B:33:0x00d3  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public final void l() {
        String str;
        String str2;
        String str3;
        String str4;
        String str5;
        String optString;
        int read;
        m("Runtime.enable", new JSONObject());
        while (this.c) {
            int i = 0;
            while (true) {
                String str6 = "PB_CDP";
                if (i >= 8) {
                    str = "PB_CDP";
                    break;
                }
                try {
                    read = this.h.read();
                } catch (IOException unused) {
                    str3 = "PB_CDP";
                }
                if (read < 0) {
                    throw new IOException("EOF");
                }
                int i2 = read & 15;
                int h = h();
                boolean z = (h & 128) != 0;
                long j = h & 127;
                if (j == 126) {
                    j = ((h() & 255) << 8) | (h() & 255);
                } else if (j == 127) {
                    j = 0;
                    int i3 = 0;
                    while (i3 < 8) {
                        j = (j << 8) | (h() & 255);
                        i3++;
                        str6 = str6;
                    }
                }
                str3 = str6;
                byte[] bArr = new byte[4];
                if (z) {
                    i(bArr, 4);
                }
                if (j > 4194304) {
                    throw new IOException("Frame too big: " + j);
                }
                int i4 = (int) j;
                byte[] bArr2 = new byte[i4];
                i(bArr2, i4);
                if (z) {
                    for (int i5 = 0; i5 < i4; i5++) {
                        bArr2[i5] = (byte) (bArr2[i5] ^ bArr[i5 & 3]);
                    }
                }
                if (i2 == 8) {
                    throw new IOException("WS Close");
                }
                if (i2 != 9 && (i2 == 1 || i2 == 0)) {
                    str4 = new String(bArr2, StandardCharsets.UTF_8);
                    if (str4 != null) {
                        str = str3;
                        break;
                    }
                    try {
                        JSONObject jSONObject = new JSONObject(str4);
                        if (jSONObject.has("method")) {
                            String string = jSONObject.getString("method");
                            JSONObject optJSONObject = jSONObject.optJSONObject("params");
                            if (optJSONObject != null) {
                                if ("Runtime.executionContextCreated".equals(string)) {
                                    JSONObject optJSONObject2 = optJSONObject.optJSONObject("context");
                                    if (optJSONObject2 != null) {
                                        this.k.add(Integer.valueOf(optJSONObject2.optInt("id", 0)));
                                    }
                                } else if ("Runtime.executionContextDestroyed".equals(string)) {
                                    int optInt = optJSONObject.optInt("executionContextId", 0);
                                    this.k.remove(Integer.valueOf(optInt));
                                    if (optInt == this.j) {
                                        this.j = 0;
                                        k();
                                    }
                                } else if ("Runtime.executionContextsCleared".equals(string)) {
                                    this.k.clear();
                                    this.j = 0;
                                    k();
                                }
                            }
                        } else if (jSONObject.has("id")) {
                            int i6 = jSONObject.getInt("id");
                            JSONObject optJSONObject3 = jSONObject.optJSONObject("result");
                            if (optJSONObject3 == null) {
                                if (i6 == this.p) {
                                    this.p = -1;
                                }
                                if (this.l.remove(Integer.valueOf(i6)) && this.l.isEmpty() && this.j == 0) {
                                    this.t = false;
                                }
                            } else {
                                if (i6 == this.p) {
                                    this.p = -1;
                                    JSONObject optJSONObject4 = optJSONObject3.optJSONObject("result");
                                    optString = optJSONObject4 != null ? optJSONObject4.optString("value", "") : "";
                                    if (!optString.isEmpty() && !optString.equals(this.s)) {
                                        this.s = optString;
                                        long uptimeMillis = SystemClock.uptimeMillis();
                                        z b = z.b(optString, this.v, uptimeMillis);
                                        if (b != null) {
                                            if ("DEAD".equals(b.k)) {
                                                k();
                                            } else {
                                                this.D = uptimeMillis;
                                                if (b.m.isEmpty()) {
                                                    z zVar = this.G;
                                                    if (zVar != null && uptimeMillis - this.E < 400) {
                                                        b.m.addAll(zVar.m);
                                                    }
                                                } else {
                                                    this.E = uptimeMillis;
                                                    this.G = b;
                                                }
                                                G g = this.b;
                                                C0009j c0009j = g.f5a.c;
                                                c0009j.b = b;
                                                c0009j.postInvalidate();
                                                g.f5a.j.e = b;
                                            }
                                        }
                                    }
                                } else if (this.l.remove(Integer.valueOf(i6))) {
                                    JSONObject optJSONObject5 = optJSONObject3.optJSONObject("result");
                                    int optInt2 = optJSONObject5 != null ? optJSONObject5.optInt("value", 0) : 0;
                                    if (optInt2 > 0 && this.j == 0) {
                                        this.j = optInt2;
                                        this.y = SystemClock.uptimeMillis();
                                        this.z = true;
                                        this.l.clear();
                                        str5 = str3;
                                        try {
                                            Log.i(str5, "Found playContextId=" + this.j);
                                            this.b.a("Match ctx=" + this.j + " (warmup 4s)");
                                        } catch (Exception e) {
                                            e = e;
                                            Log.w(str5, "parse msg err: " + e.getMessage());
                                            i++;
                                        }
                                    } else if (this.l.isEmpty()) {
                                        if (this.j != 0) {
                                        }
                                        this.t = false;
                                    }
                                } else {
                                    String str7 = str3;
                                    if (i6 == this.m) {
                                        JSONObject optJSONObject6 = optJSONObject3.optJSONObject("result");
                                        optString = optJSONObject6 != null ? optJSONObject6.optString("objectId", "") : "";
                                        if (!optString.isEmpty()) {
                                            long uptimeMillis2 = SystemClock.uptimeMillis();
                                            if (uptimeMillis2 >= this.x) {
                                                long j2 = this.A;
                                                this.x = uptimeMillis2 + j2;
                                                this.A = Math.min(j2 + 1500, 10000L);
                                                Log.i(str7, "Querying Objects");
                                                JSONObject jSONObject2 = new JSONObject();
                                                jSONObject2.put("prototypeObjectId", optString);
                                                jSONObject2.put("objectGroup", "pbmb-discovery");
                                                this.n = m("Runtime.queryObjects", jSONObject2);
                                            }
                                        }
                                        this.t = false;
                                    } else if (i6 == this.n) {
                                        JSONObject optJSONObject7 = optJSONObject3.optJSONObject("objects");
                                        optString = optJSONObject7 != null ? optJSONObject7.optString("objectId", "") : "";
                                        if (!optString.isEmpty()) {
                                            this.r = optString;
                                            JSONObject jSONObject3 = new JSONObject();
                                            jSONObject3.put("objectId", this.r);
                                            jSONObject3.put("functionDeclaration", "function(){  let nick = null;  try {    const raw = localStorage.getItem('pb.session.resume') || sessionStorage.getItem('pb.session');    if (raw) { const o = JSON.parse(raw); nick = o?.nickname || o?.name || o?.username || null; }  } catch {}  const pmaps = [], smaps = [];  for (const m of this) {    if (!m || m.size < 1 || m.size > 64) continue;    const v = m.values().next().value;    if (!v || typeof v !== 'object') continue;    if ('visual' in v && 'team' in v && 'hp' in v && 'alive' in v) pmaps.push(m);    else if ('local' in v && 'team' in v && 'kills' in v) smaps.push(m);  }  let chosenSmap = null;  if (smaps.length) {    for (let i = smaps.length - 1; i >= 0; i--) {      for (const sv of smaps[i].values()) {        if (sv && sv.local === true && (sv.team === 0 || sv.team === 1)) { chosenSmap = smaps[i]; break; }      }      if (chosenSmap) break;    }    if (!chosenSmap) chosenSmap = smaps[smaps.length - 1];  }  try { globalThis[Symbol.for('" + AbstractC0003d.c(new byte[]{13, -2, -107, -86, -108, 121, 71, 120, 6, -7, -46, -94}, 125) + "')] = chosenSmap; } catch {}  if (!pmaps.length) return null;  for (let i = pmaps.length - 1; i >= 0; i--) { const v = pmaps[i].values().next().value; if (v?.visual?.root?.parent) return pmaps[i]; }  return pmaps[pmaps.length - 1];}");
                                            jSONObject3.put("returnByValue", false);
                                            this.o = m("Runtime.callFunctionOn", jSONObject3);
                                        }
                                        this.t = false;
                                    } else if (i6 == this.o) {
                                        JSONObject optJSONObject8 = optJSONObject3.optJSONObject("result");
                                        optString = optJSONObject8 != null ? optJSONObject8.optString("objectId", "") : "";
                                        this.q = optString;
                                        if (optString.isEmpty()) {
                                            this.t = false;
                                        } else {
                                            this.t = false;
                                            this.u = true;
                                            long uptimeMillis3 = SystemClock.uptimeMillis();
                                            this.D = uptimeMillis3;
                                            this.E = uptimeMillis3;
                                            this.v++;
                                            g();
                                        }
                                    }
                                }
                            }
                        }
                    } catch (Exception e2) {
                        e = e2;
                        str5 = str3;
                    }
                    i++;
                }
                str4 = null;
                if (str4 != null) {
                }
            }
            long uptimeMillis4 = SystemClock.uptimeMillis();
            if (this.p >= 0 && uptimeMillis4 - this.B >= 300) {
                this.p = -1;
            }
            if (this.u && this.p < 0 && this.j > 0 && uptimeMillis4 >= this.C) {
                JSONObject jSONObject4 = new JSONObject();
                jSONObject4.put("contextId", this.j);
                jSONObject4.put("expression", "globalThis[Symbol.for('" + AbstractC0003d.c(new byte[]{92, 40, 11, -12, -123, -71, -99, 105, 83, 35}, 47) + "')]?.frame ?? ''");
                jSONObject4.put("returnByValue", true);
                jSONObject4.put("silent", true);
                this.p = m("Runtime.evaluate", jSONObject4);
                this.B = uptimeMillis4;
                this.C = 8 + uptimeMillis4;
            }
            boolean z2 = this.f2a.n;
            if (!this.u || this.j <= 0 || (uptimeMillis4 - this.F < 800 && z2 == this.d)) {
                str2 = "returnByValue";
            } else {
                JSONObject jSONObject5 = new JSONObject();
                jSONObject5.put("contextId", this.j);
                str2 = "returnByValue";
                jSONObject5.put("expression", "(() => { const pb = globalThis[Symbol.for('" + AbstractC0003d.c(new byte[]{27, -24, -121, -72, -118, 103, 85, 106, 16, -10, -45, -91, -66, -109}, 107) + "')]; if (pb) { pb.expiresAt = performance.now() + 2500; pb.checkVisibility = " + (z2 ? "true" : "false") + "; } })()");
                jSONObject5.put("silent", true);
                m("Runtime.evaluate", jSONObject5);
                this.F = uptimeMillis4;
                this.d = z2;
            }
            if (this.z && this.j > 0 && uptimeMillis4 - this.y >= 4000) {
                this.z = false;
                if (this.j != 0) {
                    try {
                        Log.i(str, "Querying MapProto");
                        JSONObject jSONObject6 = new JSONObject();
                        jSONObject6.put("contextId", this.j);
                        jSONObject6.put("expression", "Map.prototype");
                        jSONObject6.put("objectGroup", "pbmb-discovery");
                        this.m = m("Runtime.evaluate", jSONObject6);
                    } catch (Exception unused2) {
                    }
                }
            }
            if (this.u && !this.t && uptimeMillis4 - this.D >= 12000) {
                k();
            }
            if (this.t && uptimeMillis4 - this.w >= 12000) {
                this.j = 0;
                k();
            }
            if (!this.u && !this.t && !this.k.isEmpty() && uptimeMillis4 - this.w >= 600) {
                this.t = true;
                this.j = 0;
                this.l.clear();
                this.w = uptimeMillis4;
                Iterator it = new ArrayList(this.k).iterator();
                while (it.hasNext()) {
                    int intValue = ((Integer) it.next()).intValue();
                    JSONObject jSONObject7 = new JSONObject();
                    jSONObject7.put("contextId", intValue);
                    jSONObject7.put("expression", "((location.hostname.includes('shootingpoint') && (location.href.includes('match') || !!globalThis[Symbol.for('sffx.state')]?.ctx?.camera)) || location.href.includes('play.html')) ? " + intValue + " : 0");
                    jSONObject7.put("silent", true);
                    String str8 = str2;
                    jSONObject7.put(str8, true);
                    int m = m("Runtime.evaluate", jSONObject7);
                    if (m >= 0) {
                        this.l.add(Integer.valueOf(m));
                    }
                    str2 = str8;
                }
            }
        }
    }

    public final synchronized int m(String str, JSONObject jSONObject) {
        if (this.i == null) {
            return -1;
        }
        int andIncrement = this.f.getAndIncrement();
        try {
            JSONObject jSONObject2 = new JSONObject();
            jSONObject2.put("id", andIncrement);
            jSONObject2.put("method", str);
            jSONObject2.put("params", jSONObject);
            n(jSONObject2.toString());
            return andIncrement;
        } catch (Exception unused) {
            return -1;
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:7:0x0056 A[LOOP:0: B:6:0x0054->B:7:0x0056, LOOP_END] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public final void n(String str) {
        int i;
        int i2;
        byte[] bytes = str.getBytes(StandardCharsets.UTF_8);
        int length = bytes.length;
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream(length + 14);
        byteArrayOutputStream.write(129);
        if (length <= 125) {
            i = length | 128;
        } else {
            if (length > 65535) {
                byteArrayOutputStream.write(255);
                for (int i3 = 56; i3 >= 0; i3 -= 8) {
                    byteArrayOutputStream.write((int) ((length >> i3) & 255));
                }
                byte[] bArr = new byte[4];
                new SecureRandom().nextBytes(bArr);
                byteArrayOutputStream.write(bArr);
                for (i2 = 0; i2 < length; i2++) {
                    byteArrayOutputStream.write(bytes[i2] ^ bArr[i2 & 3]);
                }
                this.i.write(byteArrayOutputStream.toByteArray());
                this.i.flush();
            }
            byteArrayOutputStream.write(254);
            byteArrayOutputStream.write((length >> 8) & 255);
            i = length & 255;
        }
        byteArrayOutputStream.write(i);
        byte[] bArr2 = new byte[4];
        new SecureRandom().nextBytes(bArr2);
        byteArrayOutputStream.write(bArr2);
        while (i2 < length) {
        }
        this.i.write(byteArrayOutputStream.toByteArray());
        this.i.flush();
    }
}

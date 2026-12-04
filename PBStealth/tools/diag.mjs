const list = await (await fetch("http://127.0.0.1:9222/json/list")).json();
const page = list.find(t => t.type === "page" && t.url.includes("shootingpoint"));
if (!page) { console.log("no game target"); process.exit(1); }

const expr = `(() => {
  function findPb(w,d){ if(!w||d>3) return null; try{ if(w.__pb) return w; }catch(e){} try{ for(let i=0;i<w.frames.length;i++){ const r=findPb(w.frames[i],d+1); if(r) return r; } }catch(e){} return null; }
  const h = findPb(window,0);
  if(!h) return JSON.stringify({ok:false,why:'no-pb'});
  const pb = h.__pb;
  const cam = pb.player && pb.player.camera;
  const rc = h.__pbR && h.__pbR.domElement;
  const cr = rc ? rc.getBoundingClientRect() : null;
  function rectOf(el){ if(!el) return null; const r=el.getBoundingClientRect(); return {l:r.left,t:r.top,w:r.width,h:r.height}; }
  let list=[]; try{ list = (pb.actors && pb.actors()) || []; }catch(e){}
  if(!list.length){ try{ list=[...(pb.remotes?pb.remotes.values():[]),...(pb.bots||[])]; }catch(e){} }
  function posOf(a){ const r=a.visualRoot||(a.visual&&a.visual.root); if(r&&r.matrixWorld){ try{ r.updateWorldMatrix(true,false); const e=r.matrixWorld.elements; return [e[12],e[13],e[14]]; }catch(e){} } const p=a.pos||a.target||a.curFeet||a.visualFeet||a.position; if(!p) return null; return Array.isArray(p)?[p[0],p[1],p[2]]:[p.x,p.y,p.z]; }
  const out=[];
  for(const a of list){ const p=posOf(a); if(!p) continue; out.push({n:a.name,t:a.team,hp:a.hp,mx:a.maxHp,al:a.alive,x:+p[0].toFixed(2),y:+p[1].toFixed(2),z:+p[2].toFixed(2)}); }
  return JSON.stringify({
    ok:true,
    win:{ iw:h.innerWidth, ih:h.innerHeight, ow:h.outerWidth, oh:h.outerHeight, sx:h.screenX, sy:h.screenY, dpr:h.devicePixelRatio, sw:h.screen.width, sh:h.screen.height },
    doc:{ cw:document.documentElement.clientWidth, ch:document.documentElement.clientHeight, scrollX:scrollX, scrollY:scrollY },
    canvasRect: cr?{l:cr.left,t:cr.top,w:cr.width,h:cr.height}:null,
    canvasWH: rc?{w:rc.width,h:rc.height}:null,
    renderer:{ has:!!rc, tag: rc?rc.tagName:null, cls: rc?rc.className:null },
    lock: document.pointerLockElement ? document.pointerLockElement.tagName : null,
    cam: cam?{ isPersp:cam.isPerspectiveCamera===true, fov:cam.fov, aspect:cam.aspect, near:cam.near, far:cam.far,
               pos:[+cam.position.x.toFixed(2),+cam.position.y.toFixed(2),+cam.position.z.toFixed(2)],
               view: cam.view ? {fullW:cam.view.fullWidth,fullH:cam.view.fullHeight,offX:cam.view.offsetX,offY:cam.view.offsetY,w:cam.view.width,h:cam.view.height}:null,
               mwi: cam.matrixWorldInverse?Array.from(cam.matrixWorldInverse.elements):null,
               pm: cam.projectionMatrix?Array.from(cam.projectionMatrix.elements):null } : null,
    nameTags: pb.nameTags ? Object.keys(pb.nameTags) : null,
    acts: out
  });
})()`;

const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
const reply = await new Promise((res) => { ws.onmessage = (e) => { const m = JSON.parse(e.data); if (m.id === 1) res(m); }; ws.send(JSON.stringify({ id: 1, method: "Runtime.evaluate", params: { expression: expr, returnByValue: true, silent: true } })); });
ws.close();
const r = reply.result;
if (r.exceptionDetails) { console.log("JS ERR", JSON.stringify(r.exceptionDetails)); process.exit(1); }
const v = JSON.parse(r.result.value);
console.log(JSON.stringify(v, null, 2));

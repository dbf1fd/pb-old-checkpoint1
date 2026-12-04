const list = await (await fetch("http://127.0.0.1:9222/json/list")).json();
const page = list.find(t => t.type === "page" && t.url.includes("shootingpoint"));
if (!page) { console.log("no target"); process.exit(1); }
const expr = `(() => {
  function findPb(w,d){ if(!w||d>3) return null; try{ if(w.__pb) return w; }catch(e){} try{ for(let i=0;i<w.frames.length;i++){ const r=findPb(w.frames[i],d+1); if(r) return r; } }catch(e){} return null; }
  const h=findPb(window,0); if(!h) return JSON.stringify({ok:false,why:'no-pb'});
  const pb=h.__pb;
  const cam=pb.camera||(pb.player&&pb.player.camera);
  if(!cam||!cam.matrixWorld) return JSON.stringify({ok:false,why:'no-cam'});
  const nt=pb.nameTags;
  const doc=h.document;
  const W=h.innerWidth,H=h.innerHeight;
  const e=cam.matrixWorld.elements, ce=cam.matrixWorldInverse&&cam.matrixWorldInverse.elements, pm=cam.projectionMatrix.elements;
  function mul(m,v){return[m[0]*v[0]+m[4]*v[1]+m[8]*v[2]+m[12]*v[3],m[1]*v[0]+m[5]*v[1]+m[9]*v[2]+m[13]*v[3],m[2]*v[0]+m[6]*v[1]+m[10]*v[2]+m[14]*v[3],m[3]*v[0]+m[7]*v[1]+m[11]*v[2]+m[15]*v[3]];}
  function proj(x,y,z){ if(!ce||!pm) return null; let v=mul(ce,[x,y,z,1]); v=mul(pm,v); if(!(v[3]>0.0001)) return {x:0,y:0,z:0,ok:false}; return {x:(v[0]/v[3]*.5+.5)*W,y:(-v[1]/v[3]*.5+.5)*H,z:v[2]/v[3],ok:true}; }
  const tags=[];
  if(nt&&nt.root){ for(const el of nt.root.children){ const t=(el.textContent||'').trim(); const r=el.getBoundingClientRect(); tags.push({t,x:+r.left.toFixed(1),y:+r.top.toFixed(1),w:+r.width.toFixed(1),h:+r.height.toFixed(1),tr:el.style.transform}); } }
  let list=[]; try{list=(pb.actors&&pb.actors())||[]}catch(err){}
  if(!list.length){try{list=[...(pb.remotes?pb.remotes.values():[]),...(pb.bots||[])]}catch(err){}}
  const actors=[];
  for(const a of list){
    const r=a.visualRoot||(a.visual&&a.visual.root);
    const p=(r&&r.position)?[r.position.x,r.position.y,r.position.z]:(a.position?[a.position.x,a.position.y,a.position.z]:null);
    if(!p) continue;
    const f=proj(p[0],p[1],p[2]);
    const hd=proj(p[0],p[1]+1.8,p[2]);
    actors.push({n:a.name,t:a.team,pos:p.map(v=>+v.toFixed(2)),feet:f?{x:+f.x.toFixed(1),y:+f.y.toFixed(1),ok:f.ok}:null,head:hd?{x:+hd.x.toFixed(1),y:+hd.y.toFixed(1),ok:hd.ok}:null});
  }
  return JSON.stringify({ok:true,W,H,dpr:h.devicePixelRatio,camIsPlayer:cam===pb.player.camera,camPos:[cam.position.x,cam.position.y,cam.position.z].map(v=>+v.toFixed(2)),camFov:cam.fov,camAspect:cam.aspect,ntCam:nt.cam?[+nt.cam.x.toFixed(2),+nt.cam.y.toFixed(2),+nt.cam.z.toFixed(2)]:null,ntView:nt.view?[nt.view.width,nt.view.height]:null,ntDpr:nt.dpr,lock:doc.pointerLockElement?doc.pointerLockElement.tagName:null,tags,actors});
})()`;
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
const reply = await new Promise((res) => { ws.onmessage = (e) => { const m = JSON.parse(e.data); if (m.id === 1) res(m); }; ws.send(JSON.stringify({ id: 1, method: "Runtime.evaluate", params: { expression: expr, returnByValue: true, silent: true } })); });
ws.close();
const r = reply.result;
if (r.exceptionDetails) { console.log("JS ERR", JSON.stringify(r.exceptionDetails)); }
else console.log(JSON.stringify(JSON.parse(r.result.value), null, 2));

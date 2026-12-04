const list = await (await fetch("http://127.0.0.1:9222/json/list")).json();
const page = list.find(t => t.type === "page" && t.url.includes("shootingpoint"));
if (!page) { console.log("no target"); process.exit(1); }
const expr = `(() => {
  function findPb(w,d){ if(!w||d>3) return null; try{ if(w.__pb) return w; }catch(e){} try{ for(let i=0;i<w.frames.length;i++){ const r=findPb(w.frames[i],d+1); if(r) return r; } }catch(e){} return null; }
  const h=findPb(window,0); if(!h) return JSON.stringify({ok:false});
  const pb=h.__pb; const cam=pb.camera||pb.player.camera;
  const W=h.innerWidth,H=h.innerHeight;
  const ce=cam.matrixWorldInverse.elements, pm=cam.projectionMatrix.elements;
  function mul(m,v){return[m[0]*v[0]+m[4]*v[1]+m[8]*v[2]+m[12]*v[3],m[1]*v[0]+m[5]*v[1]+m[9]*v[2]+m[13]*v[3],m[2]*v[0]+m[6]*v[1]+m[10]*v[2]+m[14]*v[3],m[3]*v[0]+m[7]*v[1]+m[11]*v[2]+m[15]*v[3]];}
  function our(x,y,z){ let v=mul(ce,[x,y,z,1]); v=mul(pm,v); if(!(v[3]>0)) return null; return [ (v[0]/v[3]*.5+.5)*W, (-v[1]/v[3]*.5+.5)*H, v[3] ]; }
  const V = cam.position.constructor;
  function three(x,y,z){ const v=new V(x,y,z); v.project(cam); return [ (v.x*.5+.5)*W, (-v.y*.5+.5)*H, v.z ]; }
  // camera forward point 10m
  const fwd=new V(0,0,-1); cam.getWorldDirection(fwd); const fp=cam.position.clone().addScaledVector(fwd,10);
  // actor list
  let list=[]; try{list=pb.actors()||[]}catch(e){}
  const acts=[];
  for(const a of list){ const r=a.visualRoot; if(!r||!r.position) continue; const p=r.position; const y=p.y+1.9;
    acts.push({n:a.name,t:a.team,pos:[+p.x.toFixed(2),+p.y.toFixed(2),+p.z.toFixed(2)],our:our(p.x,y,p.z)?.map(v=>+v.toFixed(1)),three:three(p.x,y,p.z).map(v=>+v.toFixed(1))}); }
  const f=our(fp.x,fp.y,fp.z), t=three(fp.x,fp.y,fp.z);
  return JSON.stringify({ok:true,W,H,camPos:[+cam.position.x.toFixed(2),+cam.position.y.toFixed(2),+cam.position.z.toFixed(2)],camRot:[+cam.rotation.x.toFixed(3),+cam.rotation.y.toFixed(3),+cam.rotation.z.toFixed(3)],fwd:[+fwd.x.toFixed(2),+fwd.y.toFixed(2),+fwd.z.toFixed(2)],center:[W/2,H/2],fwdOur:f?.map(v=>+v.toFixed(1)),fwdThree:t.map(v=>+v.toFixed(1)),acts});
})()`;
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
const reply = await new Promise((res) => { ws.onmessage = (e) => { const m = JSON.parse(e.data); if (m.id === 1) res(m); }; ws.send(JSON.stringify({ id: 1, method: "Runtime.evaluate", params: { expression: expr, returnByValue: true, silent: true } })); });
ws.close();
const r = reply.result;
if (r.exceptionDetails) console.log("JS ERR", JSON.stringify(r.exceptionDetails));
else console.log(JSON.stringify(JSON.parse(r.result.value), null, 2));

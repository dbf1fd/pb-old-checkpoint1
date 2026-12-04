const list = await (await fetch("http://127.0.0.1:9222/json/list")).json();
const page = list.find(t => t.type === "page" && t.url.includes("shootingpoint"));
if (!page) { console.log("no game target"); process.exit(1); }

const expr = `(() => {
  function f(w,d){ if(!w||d>3) return null; try{ if(w.__pb) return w; }catch(e){} try{ for(let i=0;i<w.frames.length;i++){ const r=f(w.frames[i],d+1); if(r) return r; } }catch(e){} return null; }
  const h = f(window,0);
  if(!h) return JSON.stringify({ok:false, why:'no-pb', top:!!window.__pb});
  const pb = h.__pb;
  return JSON.stringify({
    ok:true,
    keys:Object.keys(pb).slice(0,50),
    me: pb.me ? {hp:pb.me.hp, max:pb.me.maxHp, team:pb.me.team, alive:pb.me.alive} : null,
    remotes: pb.remotes ? pb.remotes.size : null,
    bots: pb.bots ? pb.bots.length : null,
    actors: (typeof pb.actors==='function') ? (pb.actors()||[]).length : null,
    camera: !!(pb.player && pb.player.camera),
    renderer: !!h.__pbR
  });
})()`;

const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
const reply = await new Promise((res) => {
  ws.onmessage = (e) => { const m = JSON.parse(e.data); if (m.id === 1) res(m); };
  ws.send(JSON.stringify({ id: 1, method: "Runtime.evaluate", params: { expression: expr, returnByValue: true, awaitPromise: true, silent: true } }));
});
ws.close();
const r = reply.result;
if (r.exceptionDetails) { console.log("JS ERR", JSON.stringify(r.exceptionDetails)); }
else console.log(r.result.value);

const list = await (await fetch("http://127.0.0.1:9222/json/list")).json();
const page = list.find(t => t.type === "page" && t.url.includes("shootingpoint"));
if (!page) { console.log("no game target"); process.exit(1); }

const expr = `(() => {
  const frames = [];
  function walk(w, d) {
    if (!w || d > 4) return;
    let href = '?'; try { href = w.location.href; } catch (e) { href = 'x-origin'; }
    let pb = false, pbR = false, mh = false;
    try { pb = !!w.__pb; } catch (e) {}
    try { pbR = !!w.__pbR; } catch (e) {}
    try { mh = !!w.__pbMatchHost; } catch (e) {}
    frames.push({ d, href, pb, pbR, mh });
    try { for (let i = 0; i < w.frames.length; i++) walk(w.frames[i], d + 1); } catch (e) {}
  }
  walk(window, 0);
  return JSON.stringify({
    href: location.href,
    title: document.title,
    hidden: document.hidden,
    canvas: document.querySelectorAll('canvas').length,
    frames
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
if (r.exceptionDetails) console.log("JS ERR", JSON.stringify(r.exceptionDetails));
else console.log(JSON.stringify(JSON.parse(r.result.value), null, 2));

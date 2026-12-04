const list = await (await fetch("http://127.0.0.1:9222/json/list")).json();
const page = list.find(t => t.type === "page" && t.url.includes("shootingpoint"));
if (!page) { console.log("no target"); process.exit(1); }
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
let id = 0; const pending = new Map();
ws.onmessage = (e) => { const m = JSON.parse(e.data); if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id); } };
function cmd(method, params = {}) { const i = ++id; return new Promise(res => { pending.set(i, res); ws.send(JSON.stringify({ id: i, method, params })); }); }

const win = await cmd("Browser.getWindowForTarget", { targetId: page.id });
let bounds = null;
if (win.result && win.result.windowId != null) {
  const b = await cmd("Browser.getWindowBounds", { windowId: win.result.windowId });
  bounds = b.result ? b.result.bounds : b;
}
const ev = await cmd("Runtime.evaluate", { expression: `JSON.stringify({
  screenX: screen.screenX, screenY: screen.screenY,
  winScreenX: window.screenX, winScreenY: window.screenY,
  screenAvailLeft: screen.availLeft, screenAvailTop: screen.availTop,
  ow: outerWidth, oh: outerHeight, iw: innerWidth, ih: innerHeight,
  dpr: devicePixelRatio, zoom: (visualViewport ? visualViewport.scale : null),
  vvOffX: (visualViewport ? visualViewport.offsetLeft : null), vvOffY: (visualViewport ? visualViewport.offsetTop : null),
  sw: screen.width, sh: screen.height, aw: screen.availWidth, ah: screen.availHeight,
  cw: document.documentElement.clientWidth, ch: document.documentElement.clientHeight
})`, returnByValue: true, silent: true });
ws.close();
console.log("windowForTarget:", JSON.stringify(win.result));
console.log("bounds:", JSON.stringify(bounds));
console.log("page:", ev.result && ev.result.result ? ev.result.result.value : JSON.stringify(ev));

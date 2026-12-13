// scripts/pb/fetch_guard_clean.mjs - fetch the live guard through a FRESH tab
// (bypasses any Fetch interception the running PBStealth.exe session installed
// on its own tab). Saves raw + prints the import-line health.
import fs from "node:fs";

const list = await (await fetch("http://127.0.0.1:9222/json/version")).json();
const browserWs = list.webSocketDebuggerUrl;
const ws = new WebSocket(browserWs);
let seq = 0; const pending = new Map();
const send = (m, p = {}) => new Promise((res, rej) => { const i = ++seq; pending.set(i, { res, rej }); ws.send(JSON.stringify({ id: i, method: m, params: p })); setTimeout(() => { if (pending.has(i)) { pending.delete(i); rej(new Error(m + " timeout")); } }, 15000); });
ws.onmessage = e => { const d = JSON.parse(e.data); if (d.id && pending.has(d.id)) { const { res, rej } = pending.get(d.id); pending.delete(d.id); d.error ? rej(new Error(d.error.message)) : res(d.result); } };
await new Promise(r => { ws.onopen = r; });

const { targetId } = await send("Target.createTarget", { url: "https://shootingpoint.xyz/?touch=1" });
const { sessionId } = await send("Target.attachToTarget", { targetId, flatten: true });
// subsequent sends must carry sessionId
const sendS = (m, p = {}) => new Promise((res, rej) => {
  const i = ++seq;
  pending.set(i, { res, rej });
  ws.send(JSON.stringify({ id: i, method: m, params: p, sessionId }));
  setTimeout(() => { if (pending.has(i)) { pending.delete(i); rej(new Error(m + " timeout")); } }, 15000);
});

await sendS("Page.enable", {});
// wait until the game actually loads (title turns to "Point Blank")
for (let i = 0; i < 30; i++) {
  await new Promise(r => setTimeout(r, 1000));
  try {
    const t = await sendS("Runtime.evaluate", { expression: "document.title", returnByValue: true });
    if ((t.result?.value || "").includes("Point Blank")) break;
  } catch { }
}
const origin = "https://shootingpoint.xyz";
const FETCH = `(async () => {
  const g = "${origin}/bundle/";
  const home = await fetch("${origin}/").then(r => r.text());
  const index = (home.match(/index-[\w-]+\.js/) || [])[0];
  const bundle = await fetch(g + index).then(r => r.text());
  const guard = (bundle.match(/pb-guard-[\w-]+\.js/) || [])[0];
  const src = await fetch(g + guard, { cache: "no-store" }).then(r => r.text());
  const im = (src.slice(0, 4000).match(/import\{[^}]{0,400}\}/) || [""])[0];
  return { guard, srcLen: src.length, importHead: im, src };
})()`;
const r = await sendS("Runtime.evaluate", { expression: FETCH, returnByValue: true, awaitPromise: true });
if (r.exceptionDetails) { console.error("eval err:", r.exceptionDetails.exception?.description?.slice(0, 200)); process.exit(2); }
const v = r.result.value;
console.log("guard:", v.guard, "· rawLen:", v.srcLen);
console.log("importHead:", v.importHead.slice(0, 240).replace(/\s+/g, " "));
const dup = /i as \$x:i as \$x/.test(v.src);
console.log("dup `i as $x:i as $x` in RAW from fresh tab:", dup);
fs.writeFileSync("guard-raw-latest.js", v.src);
console.log("raw saved: guard-raw-latest.js");
await sendS("Page.close", {});
ws.close();
process.exit(0);

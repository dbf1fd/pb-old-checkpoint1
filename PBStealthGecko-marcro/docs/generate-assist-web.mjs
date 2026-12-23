// Generates assist-button-flow.html from assist-button-flow.canvas (read-only web view).
import { readFileSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const dir = dirname(fileURLToPath(import.meta.url));
const canvas = JSON.parse(readFileSync(join(dir, "assist-button-flow.canvas"), "utf8"));
const nodes = canvas.nodes || [];
const edges = canvas.edges || [];

const colors = { "1": "#ff5d6c", "2": "#ff9f43", "3": "#ffd166", "4": "#30d158", "5": "#4cc9f0", "6": "#b388ff" };

function esc(s) {
  return String(s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
}
function md(text) {
  const out = [];
  let inList = false;
  for (const raw of String(text || "").split("\n")) {
    const line = raw.trim();
    if (!line) { if (inList) { out.push("</ul>"); inList = false; } continue; }
    if (line.startsWith("## ")) {
      if (inList) { out.push("</ul>"); inList = false; }
      out.push(`<h3>${esc(line.slice(3))}</h3>`);
    } else if (line.startsWith("- ")) {
      if (!inList) { out.push("<ul>"); inList = true; }
      out.push(`<li>${esc(line.slice(2))}</li>`);
    } else {
      if (inList) { out.push("</ul>"); inList = false; }
      out.push(`<p>${esc(line)}</p>`);
    }
  }
  if (inList) out.push("</ul>");
  return out.join("");
}

const minX = Math.min(...nodes.map((n) => n.x)) - 60;
const minY = Math.min(...nodes.map((n) => n.y)) - 60;
const maxX = Math.max(...nodes.map((n) => n.x + n.width)) + 60;
const maxY = Math.max(...nodes.map((n) => n.y + n.height)) + 60;
const W = maxX - minX, H = maxY - minY;
const byId = new Map(nodes.map((n) => [n.id, n]));

function anchor(n, side) {
  const cx = n.x - minX + n.width / 2;
  const cy = n.y - minY + n.height / 2;
  switch (side) {
    case "top": return [cx, n.y - minY];
    case "bottom": return [cx, n.y - minY + n.height];
    case "left": return [n.x - minX, cy];
    case "right": return [n.x - minX + n.width, cy];
    default: return [cx, cy];
  }
}

const nodeHtml = nodes.map((n) => {
  const left = n.x - minX, top = n.y - minY;
  const c = colors[n.color] || "#8cb4cc";
  if (n.type === "group") {
    return `<div class="node group" style="left:${left}px;top:${top}px;width:${n.width}px;height:${n.height}px;--c:${c}">
      <div class="group-label">${esc(n.label || "")}</div></div>`;
  }
  return `<div class="node card" style="left:${left}px;top:${top}px;width:${n.width}px;height:${n.height}px;--c:${c}">
    <div class="card-body">${md(n.text)}</div></div>`;
}).join("\n");

const edgeSvg = edges.map((e) => {
  const a = byId.get(e.fromNode), b = byId.get(e.toNode);
  if (!a || !b) return "";
  const [x1, y1] = anchor(a, e.fromSide || "right");
  const [x2, y2] = anchor(b, e.toSide || "left");
  const dx = Math.abs(x2 - x1), dy = Math.abs(y2 - y1);
  const c1 = e.fromSide === "top" || e.fromSide === "bottom" ? [x1, y1 + (e.fromSide === "top" ? -1 : 1) * Math.max(60, dy * 0.5)] : [x1 + (e.fromSide === "left" ? -1 : 1) * Math.max(70, dx * 0.45), y1];
  const c2 = e.toSide === "top" || e.toSide === "bottom" ? [x2, y2 + (e.toSide === "top" ? -1 : 1) * Math.max(60, dy * 0.5)] : [x2 + (e.toSide === "left" ? -1 : 1) * Math.max(70, dx * 0.45), y2];
  const c = colors[e.color || "5"] || "#4cc9f0";
  const lx = (x1 + 3 * c1[0] + 3 * c2[0] + x2) / 8;
  const ly = (y1 + 3 * c1[1] + 3 * c2[1] + y2) / 8;
  const labelW = Math.min(360, Math.max(70, String(e.label || "").length * 6.5 + 16));
  return `<g class="edge">
    <path d="M ${x1} ${y1} C ${c1[0]} ${c1[1]}, ${c2[0]} ${c2[1]}, ${x2} ${y2}" fill="none" stroke="${c}" stroke-width="2.2" marker-end="url(#arrow-${e.color || "5"})"/>
    ${e.label ? `<rect x="${lx - labelW / 2}" y="${ly - 11}" width="${labelW}" height="22" rx="5" fill="#08111fd9" stroke="${c}66"/>
    <text x="${lx}" y="${ly + 4}" text-anchor="middle" class="edge-label" fill="${c}">${esc(e.label)}</text>` : ""}
  </g>`;
}).join("\n");

const markers = Object.entries(colors).map(([k, c]) =>
  `<marker id="arrow-${k}" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M 0 1 L 9 5 L 0 9 z" fill="${c}"/></marker>`
).join("");

const html = `<!doctype html>
<html lang="th"><head><meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>PBStealthGecko-marcro · Assist Button Flow</title>
<style>
  *{box-sizing:border-box} html,body{margin:0;height:100%;background:#050b14;color:#e8f4ff;font-family:"Segoe UI","Noto Sans Thai",Tahoma,sans-serif;overflow:hidden}
  #toolbar{position:fixed;z-index:20;left:12px;top:12px;display:flex;gap:8px;align-items:center;background:#0b1728e6;border:1px solid #2cdbff55;border-radius:12px;padding:8px 12px;backdrop-filter:blur(6px)}
  #toolbar h1{font-size:14px;margin:0 10px 0 0;color:#7cf7ff;font-weight:700;letter-spacing:.02em}
  #toolbar button{background:#12263f;color:#e8f4ff;border:1px solid #2cdbff66;border-radius:8px;padding:6px 10px;cursor:pointer;font-size:12px}
  #toolbar button:hover{background:#1a3557}
  #hint{position:fixed;right:14px;bottom:12px;z-index:20;font-size:12px;color:#7f9db5;background:#0b1728cc;padding:6px 10px;border-radius:8px;border:1px solid #24405a}
  #viewport{position:absolute;inset:0;cursor:grab} #viewport.dragging{cursor:grabbing}
  #world{position:absolute;left:0;top:0;width:${W}px;height:${H}px;transform-origin:0 0}
  svg#edges{position:absolute;left:0;top:0;width:${W}px;height:${H}px;overflow:visible;pointer-events:none}
  .edge path{opacity:.92} .edge-label{font-size:11px;font-weight:600;paint-order:stroke;stroke:#08111f;stroke-width:3px}
  .node{position:absolute;border-radius:10px}
  .node.group{border:1.5px dashed var(--c);background:color-mix(in srgb,var(--c) 6%,transparent);border-radius:16px}
  .group-label{position:absolute;left:14px;top:-11px;background:#07111f;color:var(--c);font-size:12px;font-weight:700;padding:2px 9px;border:1px solid var(--c);border-radius:8px;white-space:nowrap}
  .node.card{background:#0b1626f2;border:1.5px solid var(--c);box-shadow:0 0 18px color-mix(in srgb,var(--c) 12%,transparent);overflow:hidden}
  .card-body{padding:9px 12px;font-size:12px;line-height:1.42;height:100%;overflow:hidden}
  .card-body h3{margin:0 0 5px;color:var(--c);font-size:13px;font-weight:700}
  .card-body ul{margin:0;padding-left:16px} .card-body li{margin:1px 0;color:#d5e8f8}
  .card-body p{margin:2px 0;color:#d5e8f8}
  .legend{display:inline-flex;gap:8px;align-items:center;font-size:11px;color:#9db8cc}
  .dot{width:9px;height:9px;border-radius:50%;display:inline-block}
</style></head><body>
<div id="toolbar">
  <h1>PBStealthGecko-marcro · Assist Button Flow</h1>
  <button id="fit">Fit</button>
  <button id="zoomIn">+</button>
  <button id="zoomOut">−</button>
  <span class="legend"><span class="dot" style="background:#ff9f43"></span>FIRE/Q-SCOPE macro
    <span class="dot" style="background:#4cc9f0"></span>aim/scope
    <span class="dot" style="background:#ff5d6c"></span>TRIG/guard
    <span class="dot" style="background:#b388ff"></span>settings/ctrl_config</span>
</div>
<div id="hint">ลากเพื่อเลื่อน · ล้อเมาส์เพื่อซูม · เปิด/ปิด read-only</div>
<div id="viewport"><div id="world">
  <svg id="edges" viewBox="0 0 ${W} ${H}"><defs>${markers}</defs>${edgeSvg}</svg>
  ${nodeHtml}
</div></div>
<script>
const vp=document.getElementById('viewport'), world=document.getElementById('world');
let scale=1, tx=0, ty=0, drag=null;
function apply(){ world.style.transform='translate('+tx+'px,'+ty+'px) scale('+scale+')'; }
function fit(){
  const W=${W}, H=${H}, vw=innerWidth, vh=innerHeight;
  const top=64, pad=30;
  scale=Math.min((vw-pad*2)/W,(vh-top-pad)/H);
  scale=Math.max(0.25,Math.min(2,scale));
  tx=(vw-W*scale)/2; ty=top+(vh-top-H*scale)/2;
  apply();
}
vp.addEventListener('mousedown',e=>{drag={x:e.clientX,y:e.clientY,tx,ty};vp.classList.add('dragging');});
addEventListener('mousemove',e=>{if(!drag)return;tx=drag.tx+e.clientX-drag.x;ty=drag.ty+e.clientY-drag.y;apply();});
addEventListener('mouseup',()=>{drag=null;vp.classList.remove('dragging');});
vp.addEventListener('wheel',e=>{
  e.preventDefault();
  const k=e.deltaY<0?1.12:1/1.12;
  const ns=Math.max(0.2,Math.min(3,scale*k));
  const mx=e.clientX, my=e.clientY;
  tx=mx-(mx-tx)*(ns/scale); ty=my-(my-ty)*(ns/scale); scale=ns; apply();
},{passive:false});
document.getElementById('fit').onclick=fit;
document.getElementById('zoomIn').onclick=()=>{scale=Math.min(3,scale*1.15);apply();};
document.getElementById('zoomOut').onclick=()=>{scale=Math.max(0.2,scale/1.15);apply();};
addEventListener('resize',fit);
fit();
</script></body></html>
`;
writeFileSync(join(dir, "assist-button-flow.html"), html);
console.log("wrote assist-button-flow.html", html.length, "bytes");

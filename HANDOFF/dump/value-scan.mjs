// value scanner for S>C binary frames (Cheat-Engine style, passive).
// source: CDP Network domain only. no Runtime/Debugger/Console/Page, no evaluate, no JS in page.
// usage: node value-scan.mjs [page-id]
//   page-id optional. default: first page target from http://127.0.0.1:9222/json/list
// commands (type: u8 u16 u32 i32 f32). value may be wrapped in <> e.g. <75>:
//   first <type> <value>     collect every offset of every opcode whose current value == value
//   next  <type> <value>     keep candidates whose current value == value (f32 tolerance 0.001)
//   changed | same | up | down   keep candidates by change since the last command
//   list [n]                 show candidates with current value
//   stats                    opcodes seen, frame counts
//   reset                    clear candidates
//   save <file>              write candidates to json
//   quit
// candidate key = opcode + offset + type. frame length can vary, so length is not part of the key.
import { createInterface } from "node:readline";
import { writeFileSync } from "node:fs";

const CDP = "http://127.0.0.1:9222";
const SIZE = { u8: 1, u16: 2, u32: 4, i32: 4, f32: 4 };

const latest = new Map(); // op -> { t, b, n }
let frameCount = 0;
let cands = []; // { op, off, type, last }

const readVal = (b, off, type) => {
  if (!b || off + SIZE[type] > b.length) return null;
  switch (type) {
    case "u8": return b[off];
    case "u16": return b.readUInt16LE(off);
    case "u32": return b.readUInt32LE(off);
    case "i32": return b.readInt32LE(off);
    case "f32": return b.readFloatLE(off);
  }
  return null;
};
const eq = (v, target, type) => v !== null && (type === "f32" ? Math.abs(v - target) < 0.001 : v === target);
const parseVal = (s) => {
  const v = Number((s ?? "").replace(/[<>\s]/g, ""));
  return Number.isFinite(v) ? v : null;
};

const onFrame = (payloadB64) => {
  const b = Buffer.from(payloadB64, "base64");
  if (b.length < 4) return;
  const op = b.readUInt16LE(2);
  const g = latest.get(op) ?? { t: 0, b, n: 0 };
  g.t = Date.now() / 1000;
  g.b = b;
  g.n++;
  latest.set(op, g);
  frameCount++;
};

const currentOf = (c) => readVal(latest.get(c.op)?.b, c.off, c.type);

const cmdFirst = (type, value) => {
  if (!SIZE[type] || value === null) return console.log("usage: first <u8|u16|u32|i32|f32> <value>");
  cands = [];
  for (const [op, g] of latest) {
    for (let off = 0; off + SIZE[type] <= g.b.length; off++) {
      const v = readVal(g.b, off, type);
      if (eq(v, value, type)) cands.push({ op, off, type, last: v });
    }
  }
  console.log(`first ${type}=${value}: ${cands.length} candidates across ${latest.size} opcodes`);
};

const cmdNext = (type, value) => {
  if (!SIZE[type] || value === null) return console.log("usage: next <u8|u16|u32|i32|f32> <value>");
  const before = cands.length;
  cands = cands.filter((c) => c.type === type && eq(currentOf(c), value, type));
  cands.forEach((c) => (c.last = currentOf(c)));
  console.log(`next ${type}=${value}: ${before} -> ${cands.length}`);
};

const cmdFilter = (kind) => {
  const before = cands.length;
  cands = cands.filter((c) => {
    const v = currentOf(c);
    if (v === null || c.last === null) return false;
    const keep =
      kind === "changed" ? v !== c.last :
      kind === "same" ? v === c.last :
      kind === "up" ? v > c.last :
      kind === "down" ? v < c.last : false;
    c.last = v;
    return keep;
  });
  console.log(`${kind}: ${before} -> ${cands.length}`);
};

const hex = (n) => "0x" + n.toString(16).padStart(4, "0");
const cmdList = (n = 30) => {
  if (!cands.length) return console.log("no candidates");
  cands.slice(0, n).forEach((c, i) => {
    console.log(`${String(i).padStart(3)}  op=${hex(c.op)} off=${c.off} ${c.type}=${currentOf(c)}`);
  });
};

const cmdStats = () => {
  console.log(`frames=${frameCount} opcodes=${latest.size} candidates=${cands.length}`);
  [...latest].sort((a, b) => b[1].n - a[1].n).slice(0, 30).forEach(([op, g]) => {
    console.log(`  op=${hex(op)} n=${g.n} len=${g.b.length} t=${g.t.toFixed(1)}`);
  });
};

const pageWs = async () => {
  const pid = process.argv[2];
  if (pid) return `ws://127.0.0.1:9222/devtools/page/${pid}`;
  const list = await (await fetch(`${CDP}/json/list`)).json();
  const page = list.find((t) => t.type === "page");
  if (!page) throw new Error("no page target. is brave-debug running?");
  return `ws://127.0.0.1:9222/devtools/page/${page.id}`;
};

const main = async () => {
  const url = await pageWs();
  const ws = new WebSocket(url);
  ws.onopen = () => {
    ws.send(JSON.stringify({ id: 1, method: "Network.enable", params: { maxTotalBufferSize: 0, maxResourceBufferSize: 0 } }));
    console.log(`attached ${url} (Network only). type 'help' for commands`);
  };
  ws.onmessage = (ev) => {
    const msg = JSON.parse(ev.data);
    if (msg.method === "Network.webSocketFrameReceived" && msg.params.response.opcode === 2) {
      onFrame(msg.params.response.payloadData);
    }
  };
  ws.onerror = () => { console.error("ws error. page may be reloading"); process.exit(2); };
  ws.onclose = () => { console.log("ws closed"); process.exit(0); };

  const rl = createInterface({ input: process.stdin, output: process.stdout, prompt: "scan> " });
  rl.prompt();
  rl.on("line", (line) => {
    const [cmd, ...a] = line.trim().split(/\s+/);
    switch (cmd) {
      case "first": cmdFirst(a[0], parseVal(a[1])); break;
      case "next": cmdNext(a[0], parseVal(a[1])); break;
      case "changed": case "same": case "up": case "down": cmdFilter(cmd); break;
      case "list": cmdList(Number(a[0] ?? 30)); break;
      case "stats": cmdStats(); break;
      case "reset": cands = []; console.log("cleared"); break;
      case "save": writeFileSync(a[0], JSON.stringify(cands, null, 1)); console.log(`saved ${cands.length} -> ${a[0]}`); break;
      case "help": console.log("first|next <type> <value>, changed|same|up|down, list [n], stats, reset, save <file>, quit"); break;
      case "quit": case "exit": ws.close(); process.exit(0); break;
      case "": break;
      default: console.log(`unknown: ${cmd}`);
    }
    rl.prompt();
  });
};

main().catch((e) => { console.error(e.message); process.exit(1); });

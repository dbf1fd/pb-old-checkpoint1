// match timer reader. passive: CDP Network domain only. no Runtime/Debugger/Console/Page, no evaluate.
// source: S>C op 0x2350, len 25, byte[4] = seconds remaining mod 256, decrements 1/s (ws_hp.jsonl, t 317..541).
// usage: node match-timer.mjs <page ws url> [--anchor <mm:ss>] [--seconds <n>]
//   --anchor  remaining time shown in game at the first frame, e.g. 2:10. without it, shows mod-256 value only.
//   --seconds run length, 0 = forever (default 0).
import { writeFileSync } from "node:fs";

const args = process.argv.slice(2);
const PAGE_WS = args[0];
if (!PAGE_WS) { console.error("usage: node match-timer.mjs <page ws url> [--anchor mm:ss] [--seconds n]"); process.exit(1); }
const opt = (name) => { const i = args.indexOf(name); return i >= 0 ? args[i + 1] : null; };
const anchorArg = opt("--anchor");
const runSeconds = Number(opt("--seconds") ?? 0);
const STATE_FILE = "C:\\Users\\YoruDekD\\Desktop\\dump\\timer_state.json";

const parseMmSs = (s) => { const [m, sec] = s.split(":").map(Number); return m * 60 + sec; };
const fmt = (sec) => `${Math.floor(sec / 60)}:${String(sec % 60).padStart(2, "0")}`;

let rem = anchorArg ? parseMmSs(anchorArg) : null; // full remaining seconds, unwrapped
let lastRaw = null;
let frames = 0;

const ws = new WebSocket(PAGE_WS);
let id = 0;
const send = (method, params = {}) => ws.send(JSON.stringify({ id: ++id, method, params }));

const publish = (raw) => {
  const shown = rem === null ? `mod256=${raw}` : fmt(rem);
  const state = { t: Date.now() / 1000, raw, remaining_s: rem, shown, anchored: anchorArg !== null };
  writeFileSync(STATE_FILE, JSON.stringify(state));
  console.log(`${new Date().toISOString()} raw=${raw} remaining=${shown}`);
};

ws.onopen = () => {
  send("Network.enable", { maxTotalBufferSize: 0, maxResourceBufferSize: 0 });
  if (runSeconds > 0) setTimeout(() => { console.log(`done frames=${frames}`); ws.close(); process.exit(0); }, runSeconds * 1000);
};

ws.onmessage = (ev) => {
  const msg = JSON.parse(ev.data);
  if (msg.method !== "Network.webSocketFrameReceived") return;
  const r = msg.params.response;
  if (r.opcode !== 2) return;
  const b = Buffer.from(r.payloadData, "base64");
  if (b.length !== 25 || b.readUInt16LE(2) !== 0x2350) return;
  frames++;
  const raw = b[4];
  if (lastRaw === null) {
    lastRaw = raw;
    if (rem === null) console.log(`first raw=${raw}, no anchor, shows mod256`);
    publish(raw);
    return;
  }
  if (raw === lastRaw) return;
  const elapsed = (lastRaw - raw + 256) % 256; // seconds since last change, wrap-safe
  lastRaw = raw;
  if (rem !== null) rem = Math.max(0, rem - elapsed);
  publish(raw);
};

ws.onerror = () => { console.error("ws error, page target may be reloading. retry."); process.exit(2); };
ws.onclose = () => { console.log("ws closed"); process.exit(0); };

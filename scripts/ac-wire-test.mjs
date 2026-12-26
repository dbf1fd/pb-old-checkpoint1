// Functional test for the payload wire shield (acStep) without a browser.
// Extracts the self-contained acStep function out of the payload source, runs it
// in a vm sandbox against a fake game realm + connection, and asserts the
// documented semantics. usage: node scripts/ac-wire-test.mjs
import fs from "node:fs";
import vm from "node:vm";

const SRC = "serverlicens+discoard/payload-macro/src-readable/background.js";
const text = fs.readFileSync(SRC, "utf8");

function extract(name) {
  const i = text.indexOf("function " + name + "(");
  if (i < 0) throw new Error(name + " not found in " + SRC);
  let j = text.indexOf("{", i), depth = 0, q = "";
  for (let k = j; k < text.length; k++) {
    const c = text[k];
    if (q) { if (c === "\\") k++; else if (c === q) q = ""; continue; }
    if (c === '"' || c === "'" || c === "`") { q = c; continue; }
    if (c === "/" && text[k + 1] === "/") { k = text.indexOf("\n", k); continue; }
    if (c === "/" && text[k + 1] === "*") { k = text.indexOf("*/", k) + 1; continue; }
    if (c === "{") depth++;
    else if (c === "}") { depth--; if (depth === 0) return text.slice(i, k + 1); }
  }
  throw new Error("unbalanced body for " + name);
}

/* ---- fake game realm ------------------------------------------------------ */
function frame(str) { // game writer framing: u16 length + UTF-16LE payload
  const b = new Uint8Array(2 + str.length * 2);
  b[0] = str.length & 255; b[1] = (str.length >> 8) & 255;
  for (let i = 0; i < str.length; i++) { const c = str.charCodeAt(i); b[2 + i * 2] = c & 255; b[3 + i * 2] = (c >> 8) & 255; }
  return b;
}
const beatMarker = (() => { const s = "guard-beat"; const b = new Uint8Array(2 + s.length); b[0] = 0; b[1] = s.length; for (let i = 0; i < s.length; i++) b[2 + i] = s.charCodeAt(i); return b; })();

function makeConn() {
  const sent = [];
  return {
    sent, isOpen: true, readyState: 1,
    send(op, body) { this.sent.push({ op, body: body && body.slice ? body.slice() : body }); return true; }
  };
}

function buildContext({ mode, platform, withMatchFrame }) {
  const conn = makeConn();
  const weaponConn = makeConn();
  const win = {
    frames: [], top: null, document: { querySelectorAll: () => [] },
    __pb: {
      connection: conn,
      pbWeapons: () => [{ ws: weaponConn }],
      player: {}
    }
  };
  win.top = win;
  if (withMatchFrame) { win.__pbMatchFrame = { win: () => matchWin }; }
  const matchWin = withMatchFrame ? { frames: [], top: win, document: { querySelectorAll: () => [] }, __pb: { connection: conn } } : null;
  const sandbox = {
    window: win, self: win, navigator: { userAgent: platform === "ios" ? "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1" : "Mozilla/5.0 (X11; Linux aarch64) Chrome/124 Mobile Safari/537.36" },
    Object, JSON, Date, Math, Number, String, Array, Uint8Array, ArrayBuffer, Symbol, WeakMap, Map, Set, RegExp, Error, Boolean, parseInt, parseFloat, isFinite, isNaN,
    performance: { now: () => Date.now() },
  };
  vm.createContext(sandbox);
  vm.runInContext(extract("acStep"), sandbox);
  return { sandbox, conn, weaponConn, win, matchWin };
}

const OPS = { beat: 9007, perf: 9003, fp: 9096, dev: 9030 };
const results = [];
function check(name, cond, detail) { results.push([cond ? "PASS" : "FAIL", name, detail || ""]); }

/* 1. observe mode: nothing dropped, 9003 normalised, counters collected */
{
  const { sandbox, conn, weaponConn } = buildContext({ mode: "observe", platform: "ios", withMatchFrame: true });
  const r = JSON.parse(vm.runInContext(`acStep({mode:"observe", platform:"ios", ops:${JSON.stringify(OPS)}})`, sandbox));
  check("observe: install reports wrapped>=1", r.ok && r.wrapped >= 1, JSON.stringify(r));
  check("observe: ios detection", r.ios === true);
  check("observe: two realms visible", r.realms >= 2, "realms=" + r.realms);
  const gl = { timing: [1, 2, 3], ac: { patched: ["addEventListener"], synth: 7, auth: 0, gv: 1 } };
  conn.send(9003, frame(JSON.stringify(gl)));
  check("observe: 9003 ac normalised in flight", JSON.stringify(conn.sent.at(-1).body).length > 0 && readFrame(conn.sent.at(-1).body).ac.patched.length === 0 && readFrame(conn.sent.at(-1).body).ac.synth === 0 && readFrame(conn.sent.at(-1).body).ac.auth === true, readFrame(conn.sent.at(-1).body).ac && JSON.stringify(readFrame(conn.sent.at(-1).body).ac));
  conn.send(9007, beatMarker);
  check("observe: guard-beat forwarded", conn.sent.at(-1) && conn.sent.at(-1).op === 9007);
  conn.send(9007, frame("devtools:debugger pause 12ms"));
  check("observe: cheat report still forwarded", conn.sent.length === 3);
  const r2 = JSON.parse(vm.runInContext(`acStep({mode:"observe", platform:"ios", ops:${JSON.stringify(OPS)}})`, sandbox));
  check("observe: idempotent (no double wrap)", r2.wrapped === 0, "second call wrapped=" + r2.wrapped);
  check("observe: counters counted the cheat report", r2.drops >= 1 && r2.kinds && r2.kinds.devtools === 1, JSON.stringify({ d: r2.drops, k: r2.kinds }));
  check("observe: beat opcode learned", r2.beatOp === 9007);
  const keys = Object.keys(conn);
  check("no enumerable leak on connection", keys.indexOf("__pbsNet") < 0 && keys.indexOf("send") >= 0, keys.join(","));
  check("no window globals created", Object.keys(sandbox.window).every(k => !/^__pb(Gecko|Poll|Guard|Unlock|Fab)/.test(k)), Object.keys(sandbox.window).join(","));
  check("weapon conn also wrapped", Object.getOwnPropertyNames(weaponConn).includes("__pbsNet"));
}

/* 2. shield mode: cheat report dropped, beat forwarded */
{
  const { sandbox, conn } = buildContext({ mode: "shield", platform: "ios", withMatchFrame: false });
  vm.runInContext(`acStep({mode:"shield", platform:"ios", ops:${JSON.stringify(OPS)}})`, sandbox);
  conn.send(9007, beatMarker);
  const afterBeat = conn.sent.length;
  const out = conn.send(9007, frame('gl-hook:{"a":1}'));
  check("shield: cheat report dropped", conn.sent.length === afterBeat && out === undefined);
  const r = JSON.parse(vm.runInContext(`acStep({mode:"shield", platform:"ios", ops:${JSON.stringify(OPS)}})`, sandbox));
  check("shield: kind recorded", r.mode === "shield" && r.kinds && r.kinds["gl-hook"] === 1, JSON.stringify(r.kinds));
}

/* 3. opcode rename resilience: beat observed on 9112 -> that op gets shielded */
{
  const { sandbox, conn } = buildContext({ mode: "shield", platform: "android", withMatchFrame: false });
  vm.runInContext(`acStep({mode:"shield", platform:"android", ops:${JSON.stringify(OPS)}})`, sandbox);
  conn.send(9112, beatMarker);
  conn.send(9112, frame("unknown-global: 4 new global(s): x"));
  const r = JSON.parse(vm.runInContext(`acStep({mode:"shield", platform:"android", ops:${JSON.stringify(OPS)}})`, sandbox));
  check("renamed beat opcode learned + dropped", r.beatOp === 9112 && r.drops >= 1, JSON.stringify({ beatOp: r.beatOp, drops: r.drops }));
}

/* 4. 9096: untouched on ios, integrity bits cleared on android */
{
  const ios = buildContext({ mode: "shield", platform: "ios", withMatchFrame: false });
  vm.runInContext(`acStep({mode:"shield", platform:"ios", ops:${JSON.stringify(OPS)}})`, ios.sandbox);
  const fp = { v: 1, src: "boot", mob: true, bb: 42, ua: "Mozilla/5.0 (iPhone" };
  ios.conn.send(9096, frame(JSON.stringify(fp)));
  const gotIos = readFrame(ios.conn.sent.at(-1).body);
  check("ios: 9096 passed through byte-equal", gotIos.bb === 42, JSON.stringify(gotIos));
  const an = buildContext({ mode: "shield", platform: "android", withMatchFrame: false });
  vm.runInContext(`acStep({mode:"shield", platform:"android", ops:${JSON.stringify(OPS)}})`, an.sandbox);
  an.conn.send(9096, frame(JSON.stringify(fp)));
  const gotAn = readFrame(an.conn.sent.at(-1).body);
  check("android: webview/node/pdf bits cleared", (gotAn.bb & 74) === 0 && gotAn.mob === true, "bb=" + gotAn.bb);
}

function readFrame(b) {
  const n = b[0] | (b[1] << 8);
  let s = "";
  for (let i = 0; i < n; i++) s += String.fromCharCode(b[2 + i * 2] | (b[3 + i * 2] << 8));
  return JSON.parse(s);
}

let bad = 0;
for (const [st, name, detail] of results) { if (st === "FAIL") bad++; console.log(`${st}  ${name}${detail ? "   [" + detail + "]" : ""}`); }
console.log("\n" + (results.length - bad) + "/" + results.length + " passed");
process.exit(bad ? 1 : 0);
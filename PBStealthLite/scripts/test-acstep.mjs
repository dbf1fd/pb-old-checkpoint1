// Self-check for the MAIN-world acStep wire shield (no Android/browser required).
// Run: node PBStealthLite/scripts/test-acstep.mjs
import vm from "node:vm";
import assert from "node:assert/strict";
import fs from "node:fs";
import { fileURLToPath } from "node:url";

const bgPath = fileURLToPath(new URL("../app/src/main/assets/pbgecko_ext/background.js", import.meta.url));
const bg = fs.readFileSync(bgPath, "utf8");
const start = bg.indexOf("function acStep(opts) {");
const marker = "// Driven from the existing poll/ctrl loops";
const stop = bg.indexOf(marker, start);
if (start < 0 || stop < 0) throw new Error("acStep block not found");
let end = stop;
while (end > start && /\s/.test(bg[end - 1])) end--;
const src = bg.slice(start, end);

function frame(obj) {
  const str = JSON.stringify(obj), n = str.length, out = new Uint8Array(2 + n * 2);
  out[0] = n & 255; out[1] = (n >> 8) & 255;
  for (let i = 0; i < n; i++) { const c = str.charCodeAt(i); out[2 + i * 2] = c & 255; out[3 + i * 2] = (c >> 8) & 255; }
  return out;
}
function unframe(u8) {
  const n = u8[0] | (u8[1] << 8);
  let str = "";
  for (let i = 0; i < n; i++) str += String.fromCharCode(u8[2 + i * 2] | (u8[3 + i * 2] << 8));
  return str;
}

const calls = [];
const conn = { readyState: 1, send: (op, body) => { calls.push([op, body]); return "ok"; } };
const win = { document: {}, frames: [], __pb: { connection: conn } };
const nav = { userAgent: "Mozilla/5.0 (Linux; Android 15; SM-A057F) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36" };
Object.defineProperty(globalThis, "window", { value: win, configurable: true, writable: true });
Object.defineProperty(globalThis, "navigator", { value: nav, configurable: true, writable: true });
Object.defineProperty(globalThis, "location", { value: { href: "https://shootingpoint.xyz/?touch=1" }, configurable: true, writable: true });
Object.defineProperty(globalThis, "document", { value: {}, configurable: true, writable: true });
vm.runInThisContext(src + "\n;globalThis.__acStep = acStep;");
const acStep = globalThis.__acStep;
const opts = { mode: "shield", platform: "android", ops: { beat: 9007, perf: 9003, fp: 9096, dev: 9030 } };

const r1 = JSON.parse(acStep(opts));
assert.equal(r1.ok, true);
assert.equal(r1.wrapped, 1);
assert.equal(r1.found, 1);
assert.equal(Object.getOwnPropertyDescriptor(conn, "send").enumerable, false);
assert.equal(Object.keys(conn).includes("send"), false);
const beat = new Uint8Array([0, 10, 103, 117, 97, 114, 100, 45, 98, 101, 97, 116]); // guard-beat envelope
conn.send(9007, beat);
assert.equal(calls.length, 1);
conn.send(9007, frame("cheat:gl-hook"));
assert.equal(calls.length, 1, "non-beat 9007 dropped in shield");
conn.send(9003, frame({ fps: 240, fps_low: 240, mobile: false, gpu: "SwiftShader", screen: [1920, 1080, 1], ac: { patched: [1, 2], synth: 3 } }));
conn.send(9096, frame({ v: 1, mob: true, bb: 74, bid: "abc123", c2: "old", wk: { lg: "en-US" } }));
conn.send(9030, new Uint8Array([1, 2, 1]));
assert.deepEqual(calls.map((x) => x[0]), [9007, 9003, 9096, 9030]);

const j9003 = JSON.parse(unframe(calls[1][1]));
assert.deepEqual(j9003.ac.patched, []); assert.equal(j9003.ac.synth, 0); assert.equal(j9003.ac.auth, true); assert.equal(j9003.ac.gv, 1);
assert.equal(j9003.mobile, true); assert.equal(j9003.gpu, "Adreno (TM) 740"); assert.deepEqual(j9003.screen, [412, 915, 2.625]);
assert.equal(j9003.fps, 120); assert.equal(j9003.fps_low, 120);

const j9096 = JSON.parse(unframe(calls[2][1]));
assert.equal(j9096.bb, 0); assert.equal(j9096.gr, "Adreno (TM) 740"); assert.equal(j9096.cp, "Android");
assert.equal(j9096.tp, 5); assert.equal(j9096.sw, 412); assert.equal(j9096.sh, 915); assert.equal(j9096.c2.length, 14);
assert.match(j9096.ua, /Mobile/);
assert.deepEqual(Array.from(calls[3][1]), [2, 0, 0]);

const r2 = JSON.parse(acStep(opts));
assert.equal(r2.wrapped, 0); assert.equal(r2.conns, 1); assert.equal(r2.learned, true); assert.equal(r2.beatOp, 9007);
assert.ok(r2.san.perf >= 1 && r2.san.fp >= 1 && r2.san.dev >= 1);
console.log("acstep-test: PASS");

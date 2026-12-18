// Smoke test for dist/pb-ios.user.js: loads the userscript in a stubbed browser,
// feeds one synthetic frame, and asserts the canvas ESP actually drew a box + name.
// Run: node scripts/build-ios.mjs && node scripts/ios-smoke.mjs
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import vm from "node:vm";
import assert from "node:assert";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const src = readFileSync(join(root, "dist", "pb-ios.user.js"), "utf8");

const calls = [];
const el = (tag) => ({
  tagName: tag, style: {}, dataset: {}, classList: { toggle() {}, add() {} }, checked: false, value: "", type: "text",
  textContent: "", innerHTML: "",
  appendChild() {}, addEventListener() {}, setAttribute() {}, remove() {},
  querySelector: () => el("x"), querySelectorAll: () => [], closest: () => el("x"),
  getContext: () => el("ctx"),
  setTransform() {}, clearRect() {}, beginPath() {}, moveTo() {}, lineTo() {}, arc() {},
  stroke() {}, fillRect() {}, strokeRect(...a) { calls.push(["strokeRect", ...a]); },
  fillText(t) { calls.push(["fillText", t]); },
});

const listeners = {};
const rafs = [];
const store = {};
const ctx = {
  window: {
    innerWidth: 800, innerHeight: 600, devicePixelRatio: 2, location: { search: "?page=match" },
    postMessage() {}, addEventListener: (t, f) => ((listeners[t] ||= []).push(f)),
    localStorage: { getItem: (k) => store[k] ?? null, setItem: (k, v) => (store[k] = v) },
    requestAnimationFrame: (f) => (rafs.push(f), 0),
    setTimeout: () => 0, setInterval: () => 0, clearTimeout() {}, clearInterval() {},
  },
  document: {
    body: el("body"), head: el("head"), createElement: el, addEventListener() {}, readyState: "complete",
    querySelector: () => el("x"), querySelectorAll: () => [],
  },
  localStorage: { getItem: () => null, setItem() {} },
  performance, TextEncoder, console, location: { search: "?page=match" },
  requestAnimationFrame: (f) => (rafs.push(f), 0),
  setTimeout: () => 0, setInterval: () => 0, clearTimeout() {},
};
ctx.window.localStorage = ctx.localStorage;
ctx.globalThis = ctx;
vm.createContext(ctx);
vm.runInContext(src, ctx);

// one enemy, all 17 bones valid, in front of the camera (vp = identity)
const vp = [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1].map((v) => v.toFixed(5)).join(",");
const bones = Array.from({ length: 17 }, (_, i) => `,1,${(i % 2 ? 0.1 : -0.1)},${0.4 - i * 0.05},2`).join("");
const frame = `0|${vp}|0,0,0,0,0,0,0,0,0,0,|7,4a65727279,0,0,2,7,1,64${bones};`;

for (const f of listeners.message || []) f({ source: ctx.window, data: { __pb: 1, type: "frame", data: frame } });
// run the queued rAF callbacks once: page.js schedules its own tick first, then draw()
const queue = rafs.splice(0);
for (const f of queue) f();

const box = calls.find((c) => c[0] === "strokeRect");
const name = calls.find((c) => c[0] === "fillText");
assert.ok(box, "no box drawn");
assert.ok(box[3] > 0 && box[4] > 0, "box has no area");
assert.ok(name && name[1] === "Jerry", `name not decoded: ${name && name[1]}`);
assert.ok(calls.filter((c) => c[0] === "strokeRect").length === 1, "should draw exactly one box");
console.log("ios smoke OK:", box.slice(1).map((n) => Math.round(n)).join(","), "name=", name[1]);

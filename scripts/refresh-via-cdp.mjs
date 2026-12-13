#!/usr/bin/env node
/*
 * scripts/refresh-via-cdp.mjs — refresh guard-patched.js through the REAL browser.
 *
 * Since 2026-11-16 Cloudflare JS-challenges every non-browser request, so
 * refresh-guard.mjs / watch-guard.mjs (node fetch) always get HTTP 403 and can
 * no longer see a new build. The guard-loader keeps the game working in-page,
 * but the on-disk guard-patched.js still goes stale — and this is the only path
 * that can pull the live source today.
 *
 * This script drives the debug browser over CDP (brave-debug.cmd, port 9222),
 * asks the ALREADY-LOADED game page to fetch index + bundle + guard through its
 * own Cloudflare-passing network stack, then patches the result with the same
 * core as refresh-guard.mjs.
 *
 * Usage:
 *   start scripts\brave-debug.cmd                 # once (port 9222, page open)
 *   node scripts\refresh-via-cdp.mjs              # fetch, patch, write
 *   node scripts\refresh-via-cdp.mjs --check      # exit 1 if stale
 *   node scripts\refresh-via-cdp.mjs --port 9223
 *   node scripts\refresh-via-cdp.mjs --sync ..\pb-esp-ext-cf
 *   node scripts\refresh-via-cdp.mjs --url https://mirror.trycloudflare.com
 *
 * Exit codes: 0 ok/up-to-date, 1 stale (--check), 2 fetch/parse/CDP error.
 */
import { readFile, writeFile } from "node:fs/promises";
import { copyFileSync, unlinkSync } from "node:fs";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import path from "node:path";
import { patchGuard, patchedHeader } from "./guard-patch-core.mjs";

const ROOT = fileURLToPath(new URL("..", import.meta.url));
const argv = process.argv.slice(2);
const opt = {
  port: 9222,
  out: path.join(ROOT, "guard-patched.js"),
  check: false,
  sync: "",
  url: "", // optional page filter (mirror)
  raw: "", // optional path to also save the unpatched guard source
};
for (let i = 0; i < argv.length; i++) {
  const a = argv[i];
  const val = () => argv[++i];
  if (a === "--check") opt.check = true;
  else if (a === "--port") opt.port = Number(val()) || 9222;
  else if (a === "--out") opt.out = path.resolve(val() || opt.out);
  else if (a === "--sync") opt.sync = path.resolve(val() || "");
  else if (a === "--url") opt.url = val() || "";
  else if (a === "--raw") opt.raw = path.resolve(val() || "");
  else if (a === "-h" || a === "--help") {
    console.log(
      "node scripts/refresh-via-cdp.mjs [--check] [--port 9222] [--out file] [--sync dir] [--url host]",
    );
    process.exit(0);
  } else {
    console.error("unknown argument: " + a);
    process.exit(2);
  }
}

class Cdp {
  constructor(wsUrl) {
    this.ws = new WebSocket(wsUrl);
    this.pending = new Map();
    this.seq = 0;
    this.ws.onmessage = (ev) => {
      const m = JSON.parse(ev.data);
      if (m.id && this.pending.has(m.id)) {
        const p = this.pending.get(m.id);
        this.pending.delete(m.id);
        m.error ? p.reject(new Error(m.error.message)) : p.resolve(m.result);
      }
    };
  }
  ready() {
    return new Promise((res, rej) => {
      this.ws.onopen = res;
      this.ws.onerror = () => rej(new Error("CDP connect failed"));
    });
  }
  send(method, params = {}) {
    const id = ++this.seq;
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject });
      this.ws.send(JSON.stringify({ id, method, params }));
    });
  }
  close() {
    try {
      this.ws.close();
    } catch (_) {}
  }
}

const list = await fetch(`http://127.0.0.1:${opt.port}/json/list`)
  .then((r) => r.json())
  .catch(() => {
    console.error(
      `CDP ${opt.port} ไม่ตอบ — เปิด scripts\\brave-debug.cmd และเปิดหน้าเกมก่อน`,
    );
    process.exit(2);
  });
const pages = list.filter(
  (t) => t.type === "page" && /shootingpoint|trycloudflare/i.test(t.url),
);
const target = opt.url
  ? pages.find((t) => t.url.includes(opt.url))
  : pages[0];
if (!target) {
  console.error("ไม่พบหน้าเกมที่ port " + opt.port + (opt.url ? " (filter " + opt.url + ")" : ""));
  process.exit(2);
}
console.log("page: " + target.url);

const cdp = new Cdp(target.webSocketDebuggerUrl);
await cdp.ready();

const FETCH = `(async () => {
  const origin = location.origin;
  const home = await fetch(origin + "/").then(r => r.text());
  const index = (home.match(/index-[\\w-]+\\.js/) || [])[0];
  if (!index) return { err: "no index in html (len " + home.length + ")" };
  const bundle = await fetch(origin + "/bundle/" + index).then(r => r.text());
  const guard = (bundle.match(/pb-guard-[\\w-]+\\.js/) || [])[0];
  if (!guard) return { err: "no pb-guard in bundle", index };
  const src = await fetch(origin + "/bundle/" + guard).then(r => r.text());
  return { origin, index, guard, src };
})()`;

const r = await cdp.send("Runtime.evaluate", {
  expression: FETCH,
  returnByValue: true,
  awaitPromise: true,
});
if (r.exceptionDetails) {
  console.error("page eval error: " + (r.exceptionDetails.text || ""));
  process.exit(2);
}
const v = r.result && r.result.value;
if (!v || v.err) {
  console.error("fetch ผ่านหน้าเกมล้มเหลว: " + (v && v.err ? v.err : "no result"));
  process.exit(2);
}
console.log("index: " + v.index);
console.log("guard: " + v.guard);
console.log("guard source: " + v.src.length + " bytes");

if (opt.raw) {
  await writeFile(opt.raw, v.src);
  console.log("raw saved: " + opt.raw);
}

let currentHeader = "";
try {
  currentHeader = (await readFile(opt.out, "utf8")).slice(0, 400);
} catch {}
const already = patchedHeader(currentHeader) === v.guard;

if (opt.check) {
  cdp.close();
  if (already) {
    console.log("guard-patched.js ตรงกับ build ล่าสุด — ไม่ต้องทำอะไร");
    process.exit(0);
  }
  console.log(
    "guard-patched.js เก่า/ไม่ตรงกับ build ล่าสุด — รัน `node scripts\\refresh-via-cdp.mjs`",
  );
  process.exit(1);
}

const p = patchGuard(v.src, v.guard, v.index);
if (!p.ok) {
  cdp.close();
  console.error("patch ไม่ผ่าน: " + p.reason);
  process.exit(2);
}
const { patched, meta } = p;

if (meta.reportKilled) console.log("self-report (9007): neutralized at source (" + meta.reportFn + ")");
else console.warn("WARNING: sendCheatSelfReport ยังรอด — เช็ค export map ด้วยมือ");
console.log("debugger statements stripped: " + meta.dbgStripped);

await writeFile(opt.out, patched);
/* the guard is an ES module (top-level await) - check as .mjs, not CJS */
const esmPath = opt.out.replace(/\.js$/, ".mjs");
copyFileSync(opt.out, esmPath);
const chk = spawnSync(process.execPath, ["--check", esmPath], { encoding: "utf8" });
try { unlinkSync(esmPath); } catch { }
if (chk.status !== 0) {
  console.error("syntax check ไม่ผ่าน:\n" + (chk.stderr || chk.stdout));
  process.exit(2);
}

console.log("flag: " + meta.flag + " -> !0");
console.log("exports: " + meta.exports + " · bytes: " + meta.bytes);
console.log("wrote: " + opt.out);

if (opt.sync) {
  await writeFile(path.join(opt.sync, "guard-patched.js"), patched);
  console.log("synced: " + path.join(opt.sync, "guard-patched.js"));
}

/* live validation: import the FRESH build through the guard-loader (DNR redirect)
   if the extension is in this profile — otherwise just confirm module parses
   in a blob. Either way it proves the patched source is loadable ESM. */
const VALIDATE = `(async () => {
  try {
    const blob = new Blob([${JSON.stringify(patched)}], { type: "text/javascript" });
    const url = URL.createObjectURL(blob);
    const m = await import(url);
    URL.revokeObjectURL(url);
    return { ok: true, exports: Object.keys(m).length, hostFlag: m.D === true };
  } catch (e) { return { ok: false, why: String(e) }; }
})()`;
const vres = await cdp.send("Runtime.evaluate", {
  expression: VALIDATE,
  returnByValue: true,
  awaitPromise: true,
});
cdp.close();
const vv = vres.result && vres.result.value;
if (vv && vv.ok) {
  console.log(
    `live eval: PASS · exports ${vv.exports} · hostFlag ${vv.hostFlag}`,
  );
} else {
  console.log("live eval: FAIL — " + (vv ? vv.why : "no result"));
  process.exit(1);
}

console.log("\nต่อไป: reload extension (brave://extensions → reload) แล้ว F5 ในเกม");

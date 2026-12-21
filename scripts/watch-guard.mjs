#!/usr/bin/env node
/*
 * scripts/watch-guard.mjs — daemon that closes the "stale build" window.
 *
 * The game re-obfuscates its guard ~2x / 2 days. A stale guard-patched.js means
 * the redirected module no longer matches the index the page loaded (load fail
 * or, worse, a sentinel we have not read yet). This watcher:
 *
 *   1. polls https://shootingpoint.xyz/ for index-*.js -> pb-guard-*.js
 *   2. when the guard filename changes, patches the new source and rewrites
 *      guard-patched.js in place (same patch core as refresh-guard.mjs)
 *   3. keeps the last working copy on any patch failure — stale beats broken
 *
 * bg.js (service worker) polls its own guard-patched.js header against the live
 * build every 5 minutes; once it sees the watcher's fresh copy it calls
 * chrome.runtime.reload() itself — no version bump, no manual reload.
 *
 * Run:
 *   node scripts\watch-guard.mjs                 # poll every 60 s
 *   node scripts\watch-guard.mjs --interval 30   # faster polling
 *   node scripts\watch-guard.mjs --once          # single check (cron-friendly)
 *   node scripts\watch-guard.mjs --sync ../pb-esp-ext-cf
 *
 * Keep it running while playing:  start /b node scripts\watch-guard.mjs
 */
import { readFile, writeFile, rename, mkdir, unlink } from "node:fs/promises";
import { existsSync } from "node:fs";
import { fileURLToPath } from "node:url";
import path from "node:path";
import { patchGuard, firstGuardName, patchedHeader } from "./guard-patch-core.mjs";

const UA =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
  "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
const ROOT = fileURLToPath(new URL("..", import.meta.url));

const argv = process.argv.slice(2);
const opt = { interval: 60, once: false, sync: "", out: path.join(ROOT, "guard-patched.js") };
for (let i = 0; i < argv.length; i++) {
  const a = argv[i];
  const val = () => argv[++i];
  if (a === "--interval") opt.interval = Math.max(5, Number(val()) || 60);
  else if (a === "--once") opt.once = true;
  else if (a === "--sync") opt.sync = path.resolve(val() || "");
  else if (a === "--out") opt.out = path.resolve(val() || opt.out);
  else if (a === "-h" || a === "--help") {
    console.log("node scripts/watch-guard.mjs [--interval sec] [--once] [--sync dir]");
    process.exit(0);
  } else { console.error("unknown argument: " + a); process.exit(2); }
}

const stamp = () => new Date().toISOString().slice(11, 19);

/* single-instance lock: a stale lock from a dead process is ignored */
const LOCK = path.join(ROOT, ".watch-guard.lock");
const alive = (pid) => {
  try { process.kill(pid, 0); return true; } catch (e) { return e.code === "EPERM"; }
};
if (existsSync(LOCK)) {
  try {
    const pid = Number((await readFile(LOCK, "utf8")).trim());
    if (pid && alive(pid)) {
      console.log(`[${stamp()}] watch-guard รันอยู่แล้ว (pid ${pid}) — ปิดตัวเอง`);
      process.exit(0);
    }
  } catch (_) { }
}
await writeFile(LOCK, String(process.pid));
const rmLock = () => { try { unlink(LOCK); } catch (_) { } };
process.on("SIGINT", () => { rmLock(); process.exit(0); });
process.on("exit", rmLock);

async function get(url, tries = 3) {
  let err = null;
  for (let i = 0; i < tries; i++) {
    try {
      const res = await fetch(url, {
        headers: { "user-agent": UA, "accept": "*/*" },
        redirect: "follow",
      });
      if (!res.ok) throw new Error(`HTTP ${res.status} ${url}`);
      return res;
    } catch (e) { err = e; }
    if (i < tries - 1) await new Promise((r) => setTimeout(r, 2000));
  }
  throw err;
}

/* rewrite only after the new file passes a syntax check */
async function writePatched(patched) {
  const tmp = opt.out + ".tmp";
  await writeFile(tmp, patched);
  const { spawnSync } = await import("node:child_process");
  const chk = spawnSync(process.execPath, ["--check", tmp], { encoding: "utf8" });
  if (chk.status !== 0) {
    const err = new Error("syntax check ไม่ผ่าน:\n" + (chk.stderr || chk.stdout));
    try { await rename(tmp, tmp + ".bad"); } catch {}
    throw err;
  }
  await rename(tmp, opt.out);
}

let state = { live: null, mine: null };
const last = { index: "" };
let cfSeen = 0;      // จำนวนครั้งที่โดนน Cloudflare challenge (ใช้ลดความถี่ + กันสแปม)
let slow = false;    // true = โดน challenge อยู่ จะถ่างรอบเป็น 1 ชม.
try { state.mine = patchedHeader(await readFile(opt.out, "utf8")); } catch {}
if (state.mine) console.log(`[${stamp()}] guard-patched.js ปัจจุบัน = ${state.mine}`);

async function tick() {
  let live = null;
  try {
    const home = await get("https://shootingpoint.xyz/");
    const index = [...(await home.text()).matchAll(/index-[\w-]+\.js/g)].map((m) => m[0])[0];
    if (!index) throw new Error("ไม่พบ index-*.js ในหน้าแรก");
    const indexText = await (await get(`https://shootingpoint.xyz/bundle/${index}`)).text();
    live = firstGuardName(indexText);
    if (!live) throw new Error("index ไม่ได้อ้าง pb-guard-*.js");
    last.index = index;
  } catch (e) {
    const cf = /Cloudflare JS challenge|HTTP 403/.test(String(e.message));
    if (!cf) console.log(`[${stamp()}] fetch ล้มเหลว (คงไฟล์เดิม): ${e.message}`);
    if (cf) {
      /* ตั้งแต่ 2026-11-20 หน้าแรกอยู่หลัง Cloudflare JS challenge: node fetch อ่านไม่ได้
         แต่ไม่เป็นอันตราย — guard-loader.js ในหน้าเกมดึง build สดมาแพตช์เองทุกครั้ง
         จึงลดความถี่ลงเหลือชั่วโมงละครั้ง และไม่สแปมข้อความเดิมซ้ำ */
      cfSeen++;
      if (cfSeen === 1 || cfSeen % 12 === 0) {
        console.log(`[${stamp()}] โดนน Cloudflare challenge ที่หน้าแรก (HTTP 403) — node อ่าน index.html ไม่ได้`);
        console.log(`[${stamp()}]   ไม่มีผลต่อการใช้งาน: guard-loader.js ในหน้าเกมแพตช์ build สดเองทุกครั้ง`);
        console.log(`[${stamp()}]   ถ้าจะรีเฟชจาก shell: เปิด scripts\\brave-debug.cmd + เข้าหน้าเกม แล้วรัน node scripts\\refresh-via-cdp.mjs`);
      }
      slow = true;
    }
    return false;
  }
  if (live === state.mine) {
    console.log(`[${stamp()}] ตรงกับ build ล่าสุด (${live})`);
    return true;
  }

  console.log(`[${stamp()}] build ใหม่: ${live} (ของเรา: ${state.mine || "none"}) — กำลังแพตช์`);
  let src;
  try {
    src = await (await get(`https://shootingpoint.xyz/bundle/${live}`)).text();
  } catch (e) {
    console.log(`[${stamp()}] fetch guard ล้มเหลว (คงไฟล์เดิม): ${e.message}`);
    return false;
  }
  try {
    const r = patchGuard(src, live, last.index || "");
    if (!r.ok) throw new Error(r.reason);
    await writePatched(r.patched);
    if (opt.sync && existsSync(opt.sync)) {
      await writeFile(path.join(opt.sync, "guard-patched.js"), r.patched);
      console.log(`[${stamp()}] synced: ${path.join(opt.sync, "guard-patched.js")}`);
    }
    state.mine = live;
    console.log(
      `[${stamp()}] แพตช์เสร็จ: allowlist ${r.meta.allowPatched} · debugger ${r.meta.dbgStripped} จุด · ` +
      `foreign-watch ${r.meta.foreignWatchPatched} จุด · attested ${r.meta.attested} · exports ${r.meta.exports}` +
      ` · ${r.meta.bytes} bytes`,
    );
    console.log(`[${stamp()}] รอ bg.js ตรวจแล้ว reload extension เอง (≤5 นาที)`);
    return true;
  } catch (e) {
    /* keep the last working copy — stale beats broken */
    console.error(`[${stamp()}] แพตช์ build ใหม่ไม่ผ่าน (คงไฟล์เดิม): ${e.message}`);
    console.error(`[${stamp()}] รันด้วยมือ: node scripts\\dump-guard-strings.mjs + deob + refresh`);
    return false;
  }
}

if (opt.once) {
  process.exit((await tick()) ? 0 : 1);
}

console.log(`[${stamp()}] watch-guard: poll ทุก ${opt.interval} วินาที`);
await tick();

/* เร่ง/ถ่างรอบเอง: ถ้าโดนน Cloudflare challenge ติดกันหลายรอบ จะถ่างเป็น 1 ชม.
   (ไม่มีประโยชน์ที่จะถามหน้าแรกถี่ ๆ เพราะในหน้าเกมมี guard-loader จัดการอยู่แล้ว) */
const loop = async () => {
  let fails = 0;
  for (;;) {
    const ok = await tick().catch((e) => { console.error(`[${stamp()}] tick error:`, e.message); return false; });
    fails = ok ? 0 : fails + 1;
    const wait = slow && fails >= 3 ? 3600 : opt.interval;
    await new Promise((r) => setTimeout(r, wait * 1000));
  }
};
loop();

#!/usr/bin/env node
/*
 * scripts/refresh-guard.mjs — one command for a new game build.
 *
 *  1. read the live index-*.js
 *  2. find the pb-guard-*.js it imports
 *  3. patch it via guard-patch-core (host flag -> !0, strip debugger; probes,
 *     neutralize sendCheatSelfReport so no 9007 ever leaves the page)
 *  4. write guard-patched.js + syntax check it
 *
 * Usage:
 *   node scripts/refresh-guard.mjs            # fetch, patch, write
 *   node scripts/refresh-guard.mjs --check    # exit 1 if guard-patched is stale
 *   node scripts/refresh-guard.mjs --out x.js
 *   node scripts/refresh-guard.mjs --sync ../pb-esp-ext-cf
 *
 * For fully automatic refresh, run scripts/watch-guard.mjs in the background.
 *
 * Exit codes: 0 ok/up-to-date, 1 stale (--check), 2 fetch/parse error.
 */
import { readFile, writeFile } from "node:fs/promises";
import { copyFileSync, unlinkSync } from "node:fs";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import path from "node:path";
import { patchGuard, firstGuardName, patchedHeader } from "./guard-patch-core.mjs";

const UA =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
  "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

const ROOT = fileURLToPath(new URL("..", import.meta.url));
const argv = process.argv.slice(2);
const opt = {
  base: "https://shootingpoint.xyz",
  out: path.join(ROOT, "guard-patched.js"),
  check: false,
  sync: "",
};
for (let i = 0; i < argv.length; i++) {
  const a = argv[i];
  const val = () => argv[++i];
  if (a === "--check") opt.check = true;
  else if (a === "--out") opt.out = path.resolve(val() || opt.out);
  else if (a === "--sync") opt.sync = path.resolve(val() || "");
  else if (a === "--base") opt.base = (val() || opt.base).replace(/\/+$/, "");
  else if (a === "-h" || a === "--help") {
    console.log(
      "node scripts/refresh-guard.mjs [--check] [--out file] [--sync dir] [--base url]",
    );
    process.exit(0);
  } else {
    console.error("unknown argument: " + a);
    process.exit(2);
  }
}

async function get(url, tries = 3) {
  let err = null;
  for (let i = 0; i < tries; i++) {
    try {
      const res = await fetch(url, {
        headers: { "user-agent": UA, "accept": "*/*" },
        redirect: "follow",
      });
      if (res.status === 403) {
        // since 2026-11-20 the site serves a Cloudflare JS challenge to plain fetch:
        // only a real browser can read index.html. Point at the CDP refresher.
        throw new Error(
          "HTTP 403 (Cloudflare JS challenge) ที่ " + url +
          " — node fetch อ่าน index.html ไม่ได้แล้ว" +
          " · extension ยังอัปเดตเองในหน้าเกมได้ (guard-loader.js ดึง build สดทุกครั้ง)" +
          " · ถ้าจะรีเฟชจาก shell: เปิด scripts\\brave-debug.cmd + เข้าหน้าเกม แล้วรัน node scripts\\refresh-via-cdp.mjs"
        );
      }
      if (!res.ok) throw new Error(`HTTP ${res.status} ${url}`);
      return res;
    } catch (e) {
      err = e;
      if (err && /Cloudflare JS challenge/.test(String(err.message))) break;
    }
  }
  throw err;
}

async function fetchBuildNames() {
  const home = await get(opt.base + "/");
  const html = await home.text();
  const index = [...html.matchAll(/index-[\w-]+\.js/g)].map((m) => m[0])[0];
  if (!index) throw new Error("ไม่พบ index-*.js ในหน้าแรก");
  const indexText = await (await get(`${opt.base}/bundle/${index}`)).text();
  const guard = firstGuardName(indexText);
  if (!guard) throw new Error("index ไม่ได้อ้าง pb-guard-*.js");
  return { index, guard };
}

async function main() {
  const { index, guard } = await fetchBuildNames();
  console.log(`index: ${index}`);
  console.log(`guard: ${guard}`);

  let currentHeader = "";
  try {
    currentHeader = (await readFile(opt.out, "utf8")).slice(0, 400);
  } catch {}
  const already = patchedHeader(currentHeader) === guard;

  if (opt.check) {
    if (already) {
      console.log("guard-patched.js ตรงกับ build ล่าสุด — ไม่ต้องทำอะไร");
      process.exit(0);
    }
    console.log(
      "guard-patched.js เก่า/ไม่ตรงกับ build ล่าสุด — รัน `node scripts/refresh-guard.mjs`",
    );
    process.exit(1);
  }

  const src = await (await get(`${opt.base}/bundle/${guard}`)).text();
  const r = patchGuard(src, guard, index);
  if (!r.ok) throw new Error(r.reason);
  const { patched, meta } = r;

  if (meta.reportKilled) console.log("self-report (9007): neutralized at source");
  else console.warn("WARNING: sendCheatSelfReport ยังรอด — เช็ค export map ด้วยมือ");
  if (meta.dbgStripped) console.log(`debugger statements stripped: ${meta.dbgStripped}`);

  await writeFile(opt.out, patched);

  /* the guard is an ES module (top-level await) - check as .mjs, not CJS */
const esmPath = opt.out.replace(/\.js$/, ".mjs");
copyFileSync(opt.out, esmPath);
const chk = spawnSync(process.execPath, ["--check", esmPath], { encoding: "utf8" });
try { unlinkSync(esmPath); } catch { }
  if (chk.status !== 0) {
    throw new Error("syntax check ไม่ผ่าน:\n" + (chk.stderr || chk.stdout));
  }

  console.log(`flag: ${meta.flag} -> !0`);
  console.log(`decl: ${meta.decl.slice(0, 160)}`);
  console.log(`exports: ${meta.exports} · bytes: ${meta.bytes}`);
  console.log(`wrote: ${opt.out}`);

  if (opt.sync) {
    await writeFile(path.join(opt.sync, "guard-patched.js"), patched);
    console.log(`synced: ${path.join(opt.sync, "guard-patched.js")}`);
  }

  console.log("\nต่อไป: reload extension + F5 (หรือรอ bg.js reload เองผ่าน watch-guard.mjs)");
}

main().catch((e) => {
  console.error("refresh-guard failed:", e.message);
  process.exit(2);
});

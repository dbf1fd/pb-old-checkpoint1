#!/usr/bin/env node
// Central guard-bundle resolver.
// Finds the live guard module without relying on its file-name prefix:
// reads /index.html modulepreload/script list (fallback: index-*.js static
// imports), fetches candidates, and detects the guard by its pb.attest markers.
//
// Usage:
//   node scripts/pb/guard-resolve.mjs [--base https://shootingpoint.xyz] [--json] [--out file]
//   node scripts/pb/guard-resolve.mjs --policy https://pb-license-server.../api/v1/guard-policy
//
// Exported for guard-watch.mjs, refresh-guard.mjs, pin-guard.mjs and any future tooling.
import { createHash } from "node:crypto";
import { writeFileSync } from "node:fs";

export const DEFAULT_BASE = "https://shootingpoint.xyz";
const UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

// Guard module identity markers. Keep prefix-agnostic on purpose.
export const GUARD_MARKERS = [
  'Symbol.for("pb.attest")',
  "sendCheatSelfReport",
  "cheatReportBody",
  'typeof location',
];

// Safe bundle file name allowed in signed policy and payload intercept.
export function isGuardFile(name) {
  return /^[A-Za-z0-9_-]+\.js$/.test(String(name || ""));
}

export function isGuardSource(src) {
  const s = String(src || "");
  return s.includes("Symbol.for(\"pb.attest\")") && s.includes("sendCheatSelfReport") && s.includes("cheatReportBody");
}

// Extract the guard's own bundle path from its pb.attest Map.set("bundle/<file>", ...).
export function guardFileFromSource(src) {
  const m = /Symbol\.for\("pb\.attest"\)[\s\S]{0,200}?\.set\(\s*"bundle\/([A-Za-z0-9_-]+\.js)"/.exec(String(src || ""));
  return m ? m[1] : null;
}

export function candidateUrlsFromHtml(html, base) {
  const origin = String(base || DEFAULT_BASE).replace(/\/+$/, "");
  const urls = new Set();
  const push = (href) => {
    if (!href || !/\.js(\?|$)/.test(href)) return;
    try {
      const u = new URL(href, origin + "/");
      if (u.origin === new URL(origin).origin && /\/bundle\//.test(u.pathname)) urls.add(u.href);
    } catch {}
  };
  for (const m of String(html || "").matchAll(/modulepreload[^>]*href="([^"]+\.js)"/g)) push(m[1]);
  for (const m of String(html || "").matchAll(/<script[^>]*\bsrc="([^"]+\.js)"/g)) push(m[1]);
  return [...urls];
}

async function fetchText(url, tries = 3, timeoutMs = 20000) {
  let err = null;
  for (let i = 0; i < tries; i++) {
    try {
      const res = await fetch(url, {
        headers: { "user-agent": UA, "accept": "*/*", "cache-control": "no-cache" },
        redirect: "follow",
        signal: AbortSignal.timeout(timeoutMs),
      });
      if (res.status === 403) throw new Error("HTTP 403 Cloudflare challenge for " + url + " (try scripts/refresh-via-cdp.mjs)");
      if (!res.ok) throw new Error("HTTP " + res.status + " " + url);
      return await res.text();
    } catch (e) {
      err = e;
      if (/Cloudflare challenge/.test(String(e.message))) break;
      await new Promise((r) => setTimeout(r, 400 * (i + 1)));
    }
  }
  throw err;
}

async function mapPool(items, limit, fn) {
  const out = new Array(items.length);
  let next = 0;
  async function worker() {
    for (;;) {
      const i = next++;
      if (i >= items.length) return;
      out[i] = await fn(items[i], i);
    }
  }
  await Promise.all(Array.from({ length: Math.min(limit, items.length) }, worker));
  return out;
}

// Resolve live guard: { file, url, sha256, bytes, markers, index, candidates, source }
export async function resolveGuard({ base = DEFAULT_BASE, timeoutMs = 20000, fetchTextFn = fetchText } = {}) {
  const origin = String(base).replace(/\/+$/, "");
  const html = await fetchTextFn(origin + "/index.html", 3, timeoutMs);
  const indexM = html.match(/index-[A-Za-z0-9_-]+\.js/);
  const index = indexM ? indexM[0] : "";

  let urls = candidateUrlsFromHtml(html, origin);
  // Fallback when index.html has no modulepreload tags: parse entry index-*.js static imports.
  if (urls.length < 2 && index) {
    const indexText = await fetchTextFn(origin + "/bundle/" + index, 3, timeoutMs);
    const set = new Set();
    for (const m of indexText.matchAll(/(?:from|import\()\s*["']\.\/([A-Za-z0-9_-]+\.js)["']/g)) {
      set.add(new URL("/bundle/" + m[1], origin + "/").href);
    }
    urls = [...set];
  }
  if (!urls.length) throw new Error("no bundle candidates found from " + origin + "/index.html");

  const hits = [];
  await mapPool(urls, 4, async (u) => {
    if (hits.length) return; // fail fast: already found guard
    let text;
    try { text = await fetchTextFn(u, 1, timeoutMs); } catch { return; }
    if (!isGuardSource(text)) return;
    const file = u.split("/").pop().split("?")[0];
    const declared = guardFileFromSource(text);
    if (declared && declared !== file) return; // pb.attest self-path must match file name
    const buf = Buffer.from(text, "utf8");
    hits.push({
      file,
      url: u,
      sha256: createHash("sha256").update(buf).digest("hex"),
      bytes: buf.length,
      markers: GUARD_MARKERS.filter((m) => text.includes(m)),
      index,
      candidates: urls.length,
      source: text,
    });
  });
  if (!hits.length) throw new Error("no guard bundle matched markers among " + urls.length + " candidates from " + origin + "/index.html");
  return hits[0];
}

async function main() {
  const args = process.argv.slice(2);
  const arg = (n, d) => { const i = args.indexOf(n); return i >= 0 && args[i + 1] ? args[i + 1] : d; };
  const base = arg("--base", DEFAULT_BASE);
  const policyUrl = arg("--policy", "");
  const out = arg("--out", "");
  const asJson = args.includes("--json");
  const r = await resolveGuard({ base });
  if (out) writeFileSync(out, r.source);
  const outObj = { ...r };
  delete outObj.source;
  if (policyUrl) {
    try {
      const res = await fetch(policyUrl + (policyUrl.includes("?") ? "&" : "?") + "t=" + Date.now(), { headers: { "user-agent": UA }, signal: AbortSignal.timeout(15000) });
      const p = await res.json();
      outObj.policy = { seq: p.seq, file: p.file, sha256: p.sha256 };
      outObj.in_sync = String(p.file || "").toLowerCase() === r.file.toLowerCase() && String(p.sha256 || "").toLowerCase() === r.sha256;
    } catch (e) {
      outObj.policy_error = String(e.message || e);
    }
  }
  if (asJson) { console.log(JSON.stringify(outObj, null, 2)); return; }
  console.log("file    " + r.file);
  console.log("url     " + r.url);
  console.log("bytes   " + r.bytes);
  console.log("sha256  " + r.sha256);
  console.log("markers " + r.markers.join(", "));
  console.log("index   " + r.index + " (candidates " + r.candidates + ")");
  if (outObj.policy) console.log("policy  " + outObj.policy.file + " " + String(outObj.policy.sha256).slice(0, 12) + " in_sync=" + outObj.in_sync);
  if (out) console.log("wrote   " + out);
}

const isMain = process.argv[1] && /guard-resolve\.mjs$/i.test(process.argv[1]);
if (isMain) main().catch((e) => { console.error("guard-resolve failed:", e.message || e); process.exit(1); });

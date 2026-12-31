#!/usr/bin/env node
// Auto hot-pin watcher: discovers the live pb-guard build, runs the structural
// compatibility gate, signs guard-policy.json and uploads it to the latest
// release in rlrclt/pb-native-releases (served by worker /api/v1/guard-policy).
//
// Usage:
//   node scripts/guard-watch.mjs [--dry-run] [--force] [--key path]
// Env:
//   GUARD_SIGN_KEY  ECDSA P-256 private PEM (update-private.pem contents)
//   GH_TOKEN        token with contents:write on rlrclt/pb-native-releases (upload)
//   ALERT_WEBHOOK_URL optional webhook (Discord `content` JSON) on gate failure
import { readFileSync, writeFileSync, unlinkSync, existsSync } from "node:fs";
import { spawnSync } from "node:child_process";
import { tmpdir } from "node:os";
import { join } from "node:path";
import crypto from "node:crypto";
import { resolveGuard, isGuardFile } from "./pb/guard-resolve.mjs";

const SITE = "https://shootingpoint.xyz";
const POLICY_URL = "https://pb-license-server.l41nzxgen1c3.workers.dev/api/v1/guard-policy";
const RELEASE_REPO = "rlrclt/pb-native-releases";
const ASSET_NAME = "guard-policy.json";
const UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
const args = process.argv.slice(2);
const hasFlag = (f) => args.includes(f);
const argVal = (f, d) => { const i = args.indexOf(f); return i >= 0 && args[i + 1] ? args[i + 1] : d; };
const DRY = hasFlag("--dry-run");
const FORCE = hasFlag("--force");
const LOOP = hasFlag("--loop");
const INTERVAL = Math.max(15, Number(argVal("--interval", process.env.WATCH_INTERVAL || "60")) || 60);
const KEY_PATH = argVal("--key", "");

const log = (...a) => console.log("[" + new Date().toISOString() + "]", ...a);
const die = (msg) => {
  if (LOOP) throw new Error(msg);
  console.error("ERROR: " + msg);
  process.exit(1);
};
const sha256 = (buf) => crypto.createHash("sha256").update(buf).digest("hex");

async function getText(url) {
  const res = await fetch(url, {
    headers: { "user-agent": UA, "accept": "*/*", "cache-control": "no-cache", "pragma": "no-cache" },
    redirect: "follow",
    signal: AbortSignal.timeout(15000),
  });
  if (!res.ok) throw new Error("HTTP " + res.status + " " + url);
  return await res.text();
}

const GUARD_EVENT_URL = process.env.GUARD_EVENT_URL || "https://pb-license-server.l41nzxgen1c3.workers.dev/api/v1/guard-watch-event";
const GUARD_EVENT_TOKEN = process.env.GUARD_EVENT_TOKEN || "";
let lastNotifyKey = "", lastNotifyAt = 0;
async function notifyWorker(status, detail, extra = {}) {
  if (!GUARD_EVENT_TOKEN) { log("notify skipped: GUARD_EVENT_TOKEN missing"); return; }
  const key = status + "|" + detail;
  const now = Date.now();
  if (status !== "check" && key === lastNotifyKey && now - lastNotifyAt < 30 * 60 * 1000) return;
  lastNotifyKey = key; lastNotifyAt = now;
  try {
    const res = await fetch(GUARD_EVENT_URL, {
      method: "POST",
      headers: { "content-type": "application/json", "x-guard-token": GUARD_EVENT_TOKEN },
      body: JSON.stringify({ status, detail, force: FORCE || false, urgent: status === "ok", ...extra }),
      signal: AbortSignal.timeout(8000),
    });
    if (!res.ok) log("notify worker failed: HTTP " + res.status);
  } catch (e) { log("notify worker error:", e.message); }
}

const state = {
  startedAt: Date.now(),
  run: 0,
  fails: 0,
  lastOkAt: 0,
  lastChangeAt: 0,
  lastGuard: "",
  lastIndex: "",
  pending: null,
};
function checkMeta(extra = {}) {
  return {
    run: state.run,
    uptime_s: Math.floor((Date.now() - state.startedAt) / 1000),
    fails: state.fails,
    next_s: LOOP ? INTERVAL : 0,
    last_change_at: state.lastChangeAt ? new Date(state.lastChangeAt).toISOString() : "",
    ...extra,
  };
}
function policyAgeSec(cur) {
  const t = Date.parse(cur && cur.issued_at ? cur.issued_at : "");
  return Number.isFinite(t) ? Math.max(0, Math.floor((Date.now() - t) / 1000)) : -1;
}

let lastAlertKey = "", lastAlertAt = 0;
async function alert(msg) {
  const now = Date.now();
  if (msg === lastAlertKey && now - lastAlertAt < 30 * 60 * 1000) {
    log("ALERT (suppressed repeat):", msg);
    return;
  }
  lastAlertKey = msg; lastAlertAt = now;
  log("ALERT:", msg);
  const url = process.env.ALERT_WEBHOOK_URL || "";
  if (!url) return;
  try {
    await fetch(url, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ content: "PBStealth guard-watch: " + msg }),
      signal: AbortSignal.timeout(8000),
    });
  } catch (e) { log("alert post failed:", e.message); }
}

/* ---------- structural gate (mirrors PBStealth/GuardPatcher.cs) ---------- */
const ALLOW_NEEDLE = "(?:\\d+|__cf.*|";
const ALLOW_REPLACE = "(?:__pb.*|\\d+|__cf.*|";
const FLAG_PATTERNS = [
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\[\s*[^\]]*\+\s*["']me["']\s*\]/,
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\.\s*hostname/,
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==\s*[A-Za-z_$][\w$]*\(\d+\)\s*&&\s*[A-Za-z_$][\w$]*\(location\[[A-Za-z_$][\w$]*\(\d+\)\]\)/,
];
const DEBUGGER_RE = /(?<![\w$.])debugger\s*;?/g;
const FOREIGN_WATCH_RE = /(\)try\{)([A-Za-z_$][\w$]*)(\(window\))(\}catch)/g;

function exprEnd(s, eq) {
  let depth = 0, quote = "";
  for (let i = eq + 1; i < s.length; i++) {
    const c = s[i];
    if (quote) { if (c === "\\") i++; else if (c === quote) quote = ""; continue; }
    if (c === '"' || c === "'" || c === "`") { quote = c; continue; }
    if (c === "(" || c === "[" || c === "{") depth++;
    else if (c === ")" || c === "]" || c === "}") depth--;
    else if (depth === 0 && (c === "," || c === ";")) return i;
  }
  return s.length;
}

function attestList(src) {
  const re = /Symbol\.for\("pb\.attest"\)[\s\S]*?\.set\(\s*"bundle\/[^"]+"\s*,\s*\[([\s\S]*?)\]\s*\)/;
  const m = re.exec(src);
  if (!m) return null;
  return m[1].split(",").map((s) => s.trim()).filter(Boolean);
}

function insideFn(s, name, index) {
  const esc = name.replace(/\$/g, "\\$");
  const defs = [
    new RegExp("function\\s+" + esc + "\\s*\\(", "g"),
    new RegExp("(?:const|let|var)\\s+" + esc + "\\s*=\\s*(?:async\\s*)?function\\b", "g"),
    new RegExp("(?:const|let|var)\\s+" + esc + "\\s*=\\s*(?:async\\s*)?\\(", "g"),
    new RegExp("(?:const|let|var)\\s+" + esc + "\\s*=\\s*[A-Za-z_$][\\w$]*\\s*=>", "g"),
  ];
  for (const re of defs) {
    let m;
    while ((m = re.exec(s))) {
      const start = m.index;
      const open = s.indexOf("{", start);
      if (open < 0) continue;
      let depth = 0, quote = "";
      for (let i = open; i < s.length; i++) {
        const c = s[i];
        if (quote) { if (c === "\\") i++; else if (c === quote) quote = ""; continue; }
        if (c === '"' || c === "'" || c === "`") { quote = c; continue; }
        if (c === "{") depth++;
        else if (c === "}") { depth--; if (depth === 0) { if (index >= start && index <= i) return true; break; } }
      }
    }
  }
  return false;
}

function gate(src) {
  const fail = (m) => ({ ok: false, reason: m });
  const edits = [];

  // 1) global allowlist needle
  const allowAt = src.indexOf(ALLOW_NEEDLE);
  if (allowAt < 0) return fail("allowlist needle not found");
  edits.push({ name: "allowlist", at: allowAt });

  // 2) host flag const -> !0
  let flag = null;
  for (const re of FLAG_PATTERNS) {
    const m = re.exec(src);
    if (!m) continue;
    const eq = src.indexOf("=", m.index);
    if (eq < 0) continue;
    const end = exprEnd(src, eq);
    if (end <= eq) continue;
    flag = { name: m[1], at: m.index, eq, end };
    break;
  }
  if (!flag) return fail("host flag pattern not found");

  // 3) all debugger statements (must sit outside attested fns)
  const dbg = [...src.matchAll(DEBUGGER_RE)].map((m) => m.index);
  if (dbg.length === 0) return fail("no debugger probe found (unexpected build shape)");

  // 4) foreign-code watcher top-level call
  const fw = [...src.matchAll(FOREIGN_WATCH_RE)].map((m) => m.index);
  if (fw.length === 0) return fail("foreign-code watcher call not found");

  // 5) attestation compatibility: edits must not land inside pb.attest listed fns
  const listed = attestList(src);
  if (!listed || listed.length === 0) return fail("pb.attest manifest not found");
  const editAnchors = [
    ["allowlist", allowAt],
    ["host-flag", flag.at],
    ...[...src.matchAll(DEBUGGER_RE)].map((m) => ["debugger", m.index]),
    ...fw.map((i) => ["foreign-watch", i]),
  ];
  for (const [name, at] of editAnchors) {
    const hits = listed.filter((n) => insideFn(src, n, at));
    if (hits.length) return fail(name + " edit inside attested fn: " + hits.join(","));
  }

  // 5b) loop anti-cheat structural guard (fail-closed if new GuardBeat/ClockWatch loops appear)
  const guardBeatCount = (src.match(/GuardBeat/g) || []).length;
  const clockWatchCount = (src.match(/ClockWatch/g) || []).length;
  if (guardBeatCount > 2) return fail("unexpected GuardBeat loop expansion: count=" + guardBeatCount);
  if (clockWatchCount > 1) return fail("unexpected ClockWatch loop expansion: count=" + clockWatchCount);

  // apply exact patched source
  let s = src.replace(ALLOW_NEEDLE, ALLOW_REPLACE);
  s = s.slice(0, flag.eq + 1) + "!0" + s.slice(flag.end);
  const dbgCount = (s.match(DEBUGGER_RE) || []).length;
  s = s.replace(DEBUGGER_RE, "");
  let fwCount = 0;
  s = s.replace(FOREIGN_WATCH_RE, (m, a, b, c, d) => { fwCount++; return a + "void 0" + c + d; });
  if (fwCount === 0) return fail("foreign watcher rewrite did not apply");
  if (s.length >= src.length) return fail("patch did not shrink/alter guard as expected");

  // export count unchanged
  const exp = (x) => { const m = x.match(/export\{[^}]*\}/g); return m ? m[m.length - 1].slice(7, -1).split(",").filter(Boolean).length : 0; };
  if (exp(src) !== exp(s)) return fail("export count changed: " + exp(src) + " -> " + exp(s));

  return {
    ok: true,
    patched: s,
    meta: { flag: flag.name, dbgStripped: dbgCount, fwRewritten: fwCount, exports: exp(s), bytes: s.length, attested: listed.length },
  };
}

function syntaxOk(patched) {
  const tmp = join(tmpdir(), "pb-guard-gate-" + process.pid + "-" + Date.now() + ".mjs");
  try {
    writeFileSync(tmp, patched);
    const r = spawnSync(process.execPath, ["--check", tmp], { encoding: "utf8" });
    return r.status === 0 ? null : (r.stderr || r.stdout || "syntax check failed");
  } finally { try { unlinkSync(tmp); } catch {} }
}

/* ---------- main ---------- */
function loadKey() {
  if (KEY_PATH) return readFileSync(KEY_PATH, "utf8");
  const b64 = process.env.GUARD_SIGN_KEY_B64 || "";
  if (b64) return Buffer.from(b64, "base64").toString("utf8");
  let pem = process.env.GUARD_SIGN_KEY || "";
  if (pem) return pem.replace(/\\n/g, "\n");
  const def = join(process.env.LOCALAPPDATA || "", "PBStealth", "update-private.pem");
  if (existsSync(def)) return readFileSync(def, "utf8");
  return "";
}

function buildPolicy({ file, sha, minApp, seq, notes }) {
  const key = loadKey();
  if (!key) die("signing key missing (GUARD_SIGN_KEY / --key / LOCALAPPDATA)");
  const issuedAt = new Date().toISOString();
  const expiresAt = "";
  const notesHash = sha256(Buffer.from(notes, "utf8"));
  const payload = ["pbstealth-guard-policy-v1", String(seq), file, sha, minApp, issuedAt, expiresAt, notesHash].join("\n");
  const sig = crypto.sign("sha256", Buffer.from(payload, "utf8"), key).toString("base64");
  return { seq, file, sha256: sha, min_app: minApp, issued_at: issuedAt, expires_at: expiresAt, notes, sig };
}

async function uploadPolicy(jsonText, dry) {
  if (dry) {
    const out = join(tmpdir(), ASSET_NAME);
    writeFileSync(out, jsonText);
    log("dry-run: wrote local", out, "(not uploaded)");
    return;
  }
  const token = process.env.GH_TOKEN || process.env.GITHUB_TOKEN || "";
  if (!token) die("GH_TOKEN missing for release upload");
  const ghHeaders = {
    "Authorization": "Bearer " + token,
    "Accept": "application/vnd.github+json",
    "X-GitHub-Api-Version": "2022-11-28",
    "User-Agent": "PBStealth-guard-watch",
  };
  let rel = null;
  const relRes = await fetch("https://api.github.com/repos/" + RELEASE_REPO + "/releases/latest", {
    headers: ghHeaders, signal: AbortSignal.timeout(15000),
  });
  if (relRes.ok) {
    rel = await relRes.json();
  } else if (relRes.status === 404) {
    log("releases/latest returned 404; falling back to /releases list");
    const listRes = await fetch("https://api.github.com/repos/" + RELEASE_REPO + "/releases?per_page=10", {
      headers: ghHeaders, signal: AbortSignal.timeout(15000),
    });
    if (!listRes.ok) die("resolve releases list failed: HTTP " + listRes.status);
    const list = await listRes.json();
    rel = (Array.isArray(list) ? list : []).find((r) => r && !r.draft) || (Array.isArray(list) ? list[0] : null);
    if (!rel) die("no releases found in " + RELEASE_REPO);
    try {
      await fetch("https://api.github.com/repos/" + RELEASE_REPO + "/releases/" + rel.id, {
        method: "PATCH",
        headers: { ...ghHeaders, "Content-Type": "application/json" },
        body: JSON.stringify({ draft: false, prerelease: false, make_latest: "true" }),
        signal: AbortSignal.timeout(15000),
      });
    } catch {}
  } else {
    die("resolve latest release failed: HTTP " + relRes.status);
  }
  const old = (rel.assets || []).find((a) => a.name === ASSET_NAME);
  let oldBody = null;
  if (old && old.url) {
    try {
      const g = await fetch(old.url, {
        headers: { ...ghHeaders, "Accept": "application/octet-stream" },
        signal: AbortSignal.timeout(15000),
      });
      if (g.ok) oldBody = Buffer.from(await g.arrayBuffer());
    } catch {}
    const del = await fetch(old.url, { method: "DELETE", headers: ghHeaders, signal: AbortSignal.timeout(15000) });
    if (!del.ok && del.status !== 404) die("delete old guard-policy asset failed: HTTP " + del.status);
  }
  const uploadUrl = "https://uploads.github.com/repos/" + RELEASE_REPO + "/releases/" + rel.id + "/assets?name=" + encodeURIComponent(ASSET_NAME);
  const up = await fetch(uploadUrl, {
    method: "POST",
    headers: { ...ghHeaders, "Content-Type": "application/json" },
    body: jsonText,
    signal: AbortSignal.timeout(30000),
  });
  if (!up.ok) {
    const t = await up.text().catch(() => "");
    if (oldBody) {
      try {
        const restore = await fetch(uploadUrl, {
          method: "POST",
          headers: { ...ghHeaders, "Content-Type": "application/json" },
          body: oldBody,
          signal: AbortSignal.timeout(30000),
        });
        if (restore.ok) log("upload failed; restored previous guard-policy asset");
      } catch {}
    }
    die("release upload failed: HTTP " + up.status + " " + t.slice(0, 200));
  }
  log("uploaded", ASSET_NAME, "to", RELEASE_REPO + "@" + (rel.tag_name || "latest"));
}

async function waitWorker(file, sha) {
  for (let i = 0; i < 20; i++) {
    try {
      const t = await getText(POLICY_URL + "?t=" + Date.now());
      const p = JSON.parse(t);
      if (String(p.file || "").toLowerCase() === file.toLowerCase() && String(p.sha256 || "").toLowerCase() === sha.toLowerCase()) {
        log("worker policy live:", p.file, p.sha256.slice(0, 12), "seq=" + p.seq);
        return true;
      }
    } catch (e) { log("poll worker:", e.message); }
    await new Promise((r) => setTimeout(r, 3000));
  }
  return false;
}

async function main() {
  const t0 = Date.now();
  state.run++;
  const policyText = await getText(POLICY_URL + "?t=" + Date.now());
  let cur;
  try { cur = JSON.parse(policyText); } catch { die("current policy not JSON"); }
  if (!cur.file || !cur.sha256) die("current policy missing file/sha256");
  log("current policy:", cur.file, String(cur.sha256).slice(0, 12), "seq=" + cur.seq, "min_app=" + (cur.min_app || ""));

  const resolved = await resolveGuard({ base: SITE });
  const indexFile = resolved.index || "?";
  const guardFile = resolved.file;
  if (!isGuardFile(guardFile)) die("bad guard filename: " + guardFile);
  const guardSrc = resolved.source;
  const guardSha = resolved.sha256;
  log("index:", indexFile);
  log("guard:", guardFile, "candidates:", resolved.candidates);
  log("guard bytes:", resolved.bytes, "sha256:", guardSha);

  if (!FORCE && String(cur.file).toLowerCase() === guardFile.toLowerCase() && String(cur.sha256).toLowerCase() === guardSha) {
    state.fails = 0;
    state.pending = null;
    state.lastOkAt = Date.now();
    const indexChanged = !!state.lastIndex && state.lastIndex !== indexFile;
    state.lastGuard = guardFile;
    state.lastIndex = indexFile;
    await notifyWorker("check", "guard=" + guardFile + " | index=" + indexFile + " | sha=" + guardSha.slice(0, 16) + " | policy_seq=" + cur.seq + " | ตรงกัน ไม่มีการเปลี่ยนแปลง", {
      check: checkMeta({
        state: "unchanged",
        guard: guardFile,
        index: indexFile,
        sha16: guardSha.slice(0, 16),
        policy_seq: cur.seq,
        policy_age_s: policyAgeSec(cur),
        ms: Date.now() - t0,
        candidates: resolved.candidates,
        index_changed: indexChanged,
      }),
    });
    log("up to date — no policy change");
    return;
  }

  // Debounce guard flips: require two identical reads before re-signing policy.
  if (!FORCE) {
    const p = state.pending;
    if (p && p.file === guardFile && p.sha === guardSha) {
      p.count++;
      log("guard change confirmed (" + p.count + "/2):", guardFile, guardSha.slice(0, 12));
    } else {
      state.pending = { file: guardFile, sha: guardSha, count: 1 };
      log("new guard seen (1/2), confirming on next run:", guardFile, guardSha.slice(0, 12));
      await notifyWorker("check", "guard=" + guardFile + " | index=" + indexFile + " | sha=" + guardSha.slice(0, 16) + " | policy=" + cur.file + " " + String(cur.sha256).slice(0, 12) + " | พบ guard ใหม่ รอยืนยันรอบถัดไป (1/2)", {
        check: checkMeta({
          state: "pending",
          guard: guardFile,
          index: indexFile,
          sha16: guardSha.slice(0, 16),
          policy_seq: cur.seq,
          policy_age_s: policyAgeSec(cur),
          ms: Date.now() - t0,
          candidates: resolved.candidates,
        }),
      });
      return;
    }
  }

  const g = gate(guardSrc);
  if (!g.ok) {
    state.pending = null;
    await alert("gate FAILED for " + guardFile + " (" + guardSha.slice(0, 12) + "): " + g.reason);
    await notifyWorker("fail", "ตรวจ guard ไม่ผ่าน: " + guardFile + " | index=" + indexFile + " | sha=" + guardSha.slice(0, 16) + " | เหตุผล: " + g.reason, {
      check: checkMeta({ state: "error", guard: guardFile, index: indexFile, sha16: guardSha.slice(0, 16), policy_seq: cur.seq, ms: Date.now() - t0, candidates: resolved.candidates }),
    });
    die("structural gate failed: " + g.reason);
  }
  const syn = syntaxOk(g.patched);
  if (syn) {
    state.pending = null;
    await alert("gate syntax FAILED for " + guardFile + ": " + syn);
    await notifyWorker("fail", "ตรวจ syntax guard ไม่ผ่าน: " + guardFile + " | index=" + indexFile + " | sha=" + guardSha.slice(0, 16) + " | เหตุผล: " + String(syn).slice(0, 120), {
      check: checkMeta({ state: "error", guard: guardFile, index: indexFile, sha16: guardSha.slice(0, 16), policy_seq: cur.seq, ms: Date.now() - t0, candidates: resolved.candidates }),
    });
    die("patched guard syntax check failed: " + syn);
  }
  log("gate OK:", JSON.stringify(g.meta));

  const curSeq = Number.isFinite(Number(cur.seq)) ? Number(cur.seq) : 0;
  const seq = Math.max(Date.now(), curSeq + 1);
  const minApp = String(cur.min_app || "0.8.19");
  const notes = "auto guard rebuild; index=" + indexFile + " gate=" + g.meta.flag + " dbg=" + g.meta.dbgStripped + " fw=" + g.meta.fwRewritten;
  const policy = buildPolicy({ file: guardFile, sha: guardSha, minApp, seq, notes });
  const jsonText = JSON.stringify(policy, null, 2) + "\n";
  log("new policy:", JSON.stringify({ seq, file: guardFile, sha256: guardSha, min_app: minApp, notes }));

  await uploadPolicy(jsonText, DRY);
  if (DRY) return;
  const live = await waitWorker(guardFile, guardSha);
  if (!live) {
    await alert("worker did not serve policy " + guardFile + " " + guardSha.slice(0, 12) + " after upload");
    await notifyWorker("fail", "อัปโหลด policy แล้ว แต่ worker ยังไม่เห็น: " + guardFile + " | sha=" + guardSha.slice(0, 16) + " | seq=" + seq);
    die("worker did not pick up new policy in time");
  }
  await notifyWorker("ok", "อัปเดต guard สำเร็จ: " + guardFile + " | index=" + indexFile + " | sha=" + guardSha.slice(0, 16) + " | seq=" + seq + " | min_app=" + minApp + " | gate=" + g.meta.flag + " | dbg=" + g.meta.dbgStripped + " | fw=" + g.meta.fwRewritten, {
    check: checkMeta({
      state: "changed",
      guard: guardFile,
      index: indexFile,
      sha16: guardSha.slice(0, 16),
      policy_seq: seq,
      last_change_at: new Date().toISOString(),
      old_file: cur.file,
      old_sha16: String(cur.sha256 || "").slice(0, 16),
      ms: Date.now() - t0,
      candidates: resolved.candidates,
    }),
  });
  state.pending = null;
  state.fails = 0;
  state.lastOkAt = Date.now();
  state.lastChangeAt = Date.now();
  state.lastGuard = guardFile;
  state.lastIndex = indexFile;
  log("DONE: guard policy updated");
}

if (LOOP) {
  log("guard-watch loop every", INTERVAL, "s");
  (async () => {
    for (;;) {
      try { await main(); } catch (e) {
        state.fails++;
        const msg = e && e.message ? e.message : String(e);
        console.error("[" + new Date().toISOString() + "] run error:", msg);
        await notifyWorker("check", "ตรวจ guard ไม่สำเร็จ: " + msg.slice(0, 220), {
          check: checkMeta({ state: "error", error: msg.slice(0, 180) }),
        });
      }
      await new Promise((r) => setTimeout(r, INTERVAL * 1000));
    }
  })();
} else {
  main().catch(async (e) => {
    await alert("watcher error: " + (e && e.message ? e.message : String(e)));
    console.error(e);
    process.exit(1);
  });
}

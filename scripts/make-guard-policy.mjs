// Signs a guard-policy.json for the PC signed hot-pin endpoint.
// Usage: node scripts/make-guard-policy.mjs --file pb-guard-D-Jsxe01.js --sha256 <64hex> --min-app 0.8.18 [--seq <ms>] [--notes "..."] [--issued-at ISO] [--expires-at ISO] [--out guard-policy.json]
// Signing key (outside repo): %LOCALAPPDATA%\PBStealth\update-private.pem
import { readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import crypto from "node:crypto";
import { isGuardFile } from "./pb/guard-resolve.mjs";

const arg = (n, d) => { const i = process.argv.indexOf(n); return i >= 0 ? process.argv[i + 1] : d; };
const file = arg("--file", "");
const sha = (arg("--sha256", "") || "").toLowerCase();
if (!isGuardFile(file)) { console.error("--file must be a bundle file name (e.g. pb-guard-*.js or slotCore-*.js)"); process.exit(1); }
if (!/^[0-9a-f]{64}$/.test(sha)) { console.error("--sha256 must be 64 hex chars"); process.exit(1); }
const minApp = arg("--min-app", "");
const seq = Number(arg("--seq", String(Date.now())));
if (!Number.isSafeInteger(seq) || seq <= 0) { console.error("--seq must be a positive integer"); process.exit(1); }
const issuedAt = arg("--issued-at", new Date().toISOString());
const expiresAt = arg("--expires-at", "");
const notes = arg("--notes", "");
const out = arg("--out", "guard-policy.json");
const keyPath = arg("--key", join(process.env.LOCALAPPDATA || "", "PBStealth", "update-private.pem"));

const notesHash = crypto.createHash("sha256").update(Buffer.from(notes, "utf8")).digest("hex").toLowerCase();
const payload = ["pbstealth-guard-policy-v1", String(seq), file, sha, minApp, issuedAt, expiresAt, notesHash].join("\n");
const sig = crypto.sign("sha256", Buffer.from(payload, "utf8"), readFileSync(keyPath, "utf8")).toString("base64");
const policy = { seq, file, sha256: sha, min_app: minApp, issued_at: issuedAt, expires_at: expiresAt, notes, sig };
writeFileSync(out, JSON.stringify(policy, null, 2) + "\n");
console.log("seq     ", seq);
console.log("file    ", file);
console.log("sha256  ", sha);
console.log("min_app ", minApp || "(none)");
console.log("notes   ", notes || "(none)");
console.log("signed  ", keyPath);
console.log("wrote   ", out);

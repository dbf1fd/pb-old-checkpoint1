// Creates the signed update.json asset for a PC release.
// Usage: node scripts/make-update-manifest.mjs --version 0.8.14 --exe <path> [--file YORUR5R5-Pc-v0.8.14.exe] [--out <path>]
// Signing key (outside repo): %LOCALAPPDATA%\PBStealth\update-private.pem
import { readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import crypto from "node:crypto";

const arg = (n, d) => { const i = process.argv.indexOf(n); return i >= 0 ? process.argv[i + 1] : d; };
const version = (arg("--version", "") || "").replace(/^v/i, "");
if (!version) { console.error("--version required"); process.exit(1); }
const exePath = arg("--exe", "");
if (!exePath) { console.error("--exe required"); process.exit(1); }
const file = arg("--file", "YORUR5R5-Pc-v" + version + ".exe");
const url = arg("--url", "https://github.com/rlrclt/pb-native-releases/releases/download/v" + version + "/" + encodeURIComponent(file));
const out = arg("--out", "update.json");
const keyPath = arg("--key", join(process.env.LOCALAPPDATA || "", "PBStealth", "update-private.pem"));
const sha = crypto.createHash("sha256").update(readFileSync(exePath)).digest("hex").toLowerCase();
const payload = "pbstealth-update-v1\n" + version + "\n" + file + "\n" + sha + "\n" + url;
const sig = crypto.sign("sha256", Buffer.from(payload, "utf8"), readFileSync(keyPath, "utf8")).toString("base64");
const manifest = { version, file, sha256: sha, url, sig };
writeFileSync(out, JSON.stringify(manifest, null, 2) + "\n");
console.log("version", version);
console.log("file   ", file);
console.log("url    ", url);
console.log("sha256 ", sha);
console.log("signed with", keyPath);
console.log("wrote  ", out);

// Copies the encrypted webview.bin produced by PBStealthMobile/scripts/obfuscate.mjs
// into PBStealthIOS/Resources and pins its SHA-256 in Info.plist (PBWebviewSHA256).
// Run from anywhere: node PBStealthIOS/scripts/sync-webview.mjs [source.bin]
import { readFileSync, writeFileSync, mkdirSync, copyFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import crypto from "node:crypto";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const srcDefault = join(root, "..", "PBStealthMobile", "app", "src", "main", "assets", "webview.bin");
const src = process.argv[2] ? process.argv[2] : srcDefault;
const dstDir = join(root, "Resources");
mkdirSync(dstDir, { recursive: true });
const dst = join(dstDir, "webview.bin");
copyFileSync(src, dst);
const sha = crypto.createHash("sha256").update(readFileSync(dst)).digest("hex");

const plistPath = join(root, "Info.plist");
let plist = readFileSync(plistPath, "utf8");
const re = /(<key>PBWebviewSHA256<\/key>\s*<string>)[^<]*(<\/string>)/;
if (!re.test(plist)) throw new Error("PBWebviewSHA256 key missing in Info.plist");
plist = plist.replace(re, `$1${sha}$2`);
writeFileSync(plistPath, plist, "utf8");
console.log(`webview.bin -> Resources (${readFileSync(dst).length} bytes), sha256=${sha}`);

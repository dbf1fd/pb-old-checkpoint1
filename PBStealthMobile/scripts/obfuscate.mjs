// Obfuscates the clean JS in js_src/ and writes an AES-256-CBC encrypted
// webview.bin asset (bridge + page.js). No plaintext JS is shipped in assets.
// Run: node scripts/obfuscate.mjs   (run before APK release build)
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import crypto from "node:crypto";
import JavaScriptObfuscator from "javascript-obfuscator";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const ASSETS = join(root, "app", "src", "main", "assets");
mkdirSync(ASSETS, { recursive: true });
const opts = {
  compact: true,
  identifierNamesGenerator: "hexadecimal",
  renameGlobals: true,
  stringArray: true,
  stringArrayEncoding: ["base64"],
  stringArrayThreshold: 0.85,
  stringArrayRotate: true,
  stringArrayShuffle: true,
  stringArrayCallsTransform: true,
  stringArrayCallsTransformThreshold: 0.5,
  stringArrayWrappersCount: 2,
  stringArrayWrappersType: "variable",
  stringArrayWrappersChainedCalls: true,
  numbersToExpressions: true,
  controlFlowFlattening: false,
  deadCodeInjection: false,
  selfDefending: false,
  debugProtection: false,
  splitStringsChunkLength: 7,
  target: "browser",
};
const wvSrc = readFileSync(join(root, "js_src", "webview_bridge.js"), "utf8") + "\n" +
              readFileSync(join(root, "js_src", "page.js"), "utf8");
const wvOut = JavaScriptObfuscator.obfuscate(wvSrc, opts).getObfuscatedCode();
const KEY = Buffer.from("TW2OmQoCoX/SJA6aQsXEoD6Lszh22rZ8EOhjftkSZ0o=", "base64");
const IV = Buffer.from("K/4TA5r2i/JPyVaHLb+SIQ==", "base64");
const cipher = crypto.createCipheriv("aes-256-cbc", KEY, IV);
const enc = Buffer.concat([cipher.update(wvOut, "utf8"), cipher.final()]);
writeFileSync(join(ASSETS, "webview.bin"), enc);
console.log(`webview.bin: ${wvSrc.length} -> ${wvOut.length} (js) -> ${enc.length} (encrypted)`);

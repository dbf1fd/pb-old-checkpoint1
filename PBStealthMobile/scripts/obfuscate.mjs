// Obfuscates the clean JS in js_src/ and writes an AES-256-GCM encrypted
// webview.bin asset (bridge + page.js). No plaintext JS is shipped in assets.
// Key is derived from the APK signing certificate (SHA-256) + per-build salt +
// pepper, so re-signing the APK with another key cannot decrypt the asset.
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
  stringArrayEncoding: ["rc4"],
  stringArrayThreshold: 1,
  stringArrayRotate: true,
  stringArrayShuffle: true,
  stringArrayCallsTransform: true,
  stringArrayCallsTransformThreshold: 1,
  stringArrayWrappersCount: 3,
  stringArrayWrappersType: "variable",
  stringArrayWrappersChainedCalls: true,
  stringArrayIndexShift: true,
  stringArrayIndexesType: ["hexadecimal-number"],
  numbersToExpressions: true,
  controlFlowFlattening: true,
  controlFlowFlatteningThreshold: 0.35,
  deadCodeInjection: true,
  deadCodeInjectionThreshold: 0.15,
  selfDefending: false,
  debugProtection: false,
  splitStringsChunkLength: 4,
  target: "browser",
};
const wvSrc = readFileSync(join(root, "js_src", "webview_bridge.js"), "utf8") + "\n" +
              readFileSync(join(root, "js_src", "page.js"), "utf8");
const wvOut = JavaScriptObfuscator.obfuscate(wvSrc, opts).getObfuscatedCode();

const RELEASE_CERT_SHA256 = "f1a65087f68ca03ef376a336fca9afb59602cad57bc3b0b48a5df45b58fc8b12";
const PEPPER = Buffer.from("cb8c3147796047eb6b7005fa91c60aad2fac81c491381dda4b3f1de82bcea86c", "hex");
const MAGIC = Buffer.from("PBWV2", "ascii"); // 5 bytes header
const salt = crypto.randomBytes(16);
const iv = crypto.randomBytes(12);
const certDigest = Buffer.from(RELEASE_CERT_SHA256, "hex");
const key = crypto.createHash("sha256")
  .update(Buffer.concat([certDigest, salt, PEPPER, Buffer.from("PBStealth.WebView.v2", "utf8")]))
  .digest();
const header = Buffer.concat([MAGIC, salt, iv]);
const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
cipher.setAAD(header);
const enc = Buffer.concat([header, cipher.update(wvOut, "utf8"), cipher.final(), cipher.getAuthTag()]);
writeFileSync(join(ASSETS, "webview.bin"), enc);
console.log(`webview.bin: ${wvSrc.length} -> ${wvOut.length} (js) -> ${enc.length} (encrypted, gcm)`);

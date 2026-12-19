// Obfuscates the clean JS in js_src/ and writes an AES-256-GCM encrypted
// webview.bin asset (PBWV4). Data key is derived from the license signing secret
// (same derivation as worker /api/v1/activate asset_key_b64), delivered only
// after activation and wrapped by AndroidKeyStore on-device.
// Run: node scripts/obfuscate.mjs   (run before APK release build)
import { readFileSync, writeFileSync, mkdirSync, existsSync, unlinkSync } from "node:fs";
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
  stringArrayCallsTransformThreshold: 0.75,
  stringArrayWrappersCount: 3,
  stringArrayWrappersType: "variable",
  stringArrayWrappersChainedCalls: true,
  stringArrayIndexShift: true,
  stringArrayIndexesType: ["hexadecimal-number"],
  numbersToExpressions: true,
  controlFlowFlattening: false,
  deadCodeInjection: false,
  selfDefending: false,
  debugProtection: false,
  splitStringsChunkLength: 4,
  target: "browser",
};
const wvSrc = readFileSync(join(root, "js_src", "webview_bridge.js"), "utf8") + "\n" +
              readFileSync(join(root, "js_src", "page.js"), "utf8");
const wvOut = JavaScriptObfuscator.obfuscate(wvSrc, opts).getObfuscatedCode();

const keyPath = process.env.PB_ASSET_KEY_FILE || join(process.env.LOCALAPPDATA || "", "PBStealth", "license-ed25519-private.pem");
if (!existsSync(keyPath)) {
  // CI/macOS runners have no private key: keep the committed webview.bin asset.
  if (!existsSync(join(ASSETS, "webview.bin"))) throw new Error("license private key not found and no committed webview.bin: " + keyPath);
  console.log("webview.bin: private key not found - reusing committed asset");
  process.exit(0);
}
const pem = readFileSync(keyPath, "utf8");
const derB64 = pem.replace(/-----BEGIN [^-]+-----/g, "").replace(/-----END [^-]+-----/g, "").replace(/\s+/g, "");
const key = crypto.createHash("sha256").update("pbstealth-asset-v4.5|" + derB64).digest();
const MAGIC = Buffer.from("PBWV4", "ascii"); // 5 bytes header
const iv = crypto.randomBytes(12);
const header = Buffer.concat([MAGIC, iv]);
const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
cipher.setAAD(header);
const enc = Buffer.concat([header, cipher.update(wvOut, "utf8"), cipher.final(), cipher.getAuthTag()]);
writeFileSync(join(ASSETS, "webview.bin"), enc);
console.log(`webview.bin: ${wvSrc.length} -> ${wvOut.length} (js) -> ${enc.length} (PBWV4 gcm)`);

// ---- GeckoView WebExtension (assets/pb_ext) ----
// page.js is embedded inline inside content.js (injected at document_start before
// the guard installs its DOM observer; no moz-extension <script src> in the DOM).
const EXT = join(ASSETS, "pb_ext");
mkdirSync(EXT, { recursive: true });
const pageOut = JavaScriptObfuscator.obfuscate(
  readFileSync(join(root, "js_src", "page.js"), "utf8"), opts).getObfuscatedCode();
writeFileSync(join(EXT, "page.js"), pageOut);
const contentTpl = readFileSync(join(root, "js_src", "content.js"), "utf8");
if (!contentTpl.includes('"__PB_PAGE_SRC_JSON__"')) throw new Error("page placeholder missing in content.js");
writeFileSync(join(EXT, "content.js"), contentTpl.replace('"__PB_PAGE_SRC_JSON__"', () => JSON.stringify(pageOut)));
writeFileSync(join(EXT, "manifest.json"), readFileSync(join(root, "js_src", "pb_manifest.json"), "utf8"));
try { unlinkSync(join(EXT, "background.js")); } catch (_) {}
console.log("pb_ext: page.js embedded in content.js + manifest.json -> " + EXT);

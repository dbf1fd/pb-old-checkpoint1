// Generates PBStealthIOS/Resources/gecko_runtime.js from the Android Gecko
// runtime source (PBStealthGecko/src-readable/background.js). The WKUserScript
// shim (gecko-prelude.js / gecko-epilogue.js) provides the subset of WebExtension
// APIs background.js uses: runtime.connectNative/runtime.onMessage,
// scripting.executeScript (same MAIN world) and a no-op webRequest (the iOS guard
// gate is verified natively then reported via __pbGeckoBridge.guardOk).
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { applyIosPollPatch } from "./ios-poll-patch.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, "..", "..");
const srcPath = resolve(root, "PBStealthGecko", "src-readable", "background.js");
const outPath = resolve(root, "PBStealthIOS", "Resources", "gecko_runtime.js");
const preludePath = resolve(here, "gecko-prelude.js");
const epiloguePath = resolve(here, "gecko-epilogue.js");

const bgRaw = readFileSync(srcPath, "utf8");
if (!bgRaw.includes("function probeMain") || !bgRaw.includes("function aimStep") || !bgRaw.includes("function ctrlStep")) {
  throw new Error("PBStealthGecko/src-readable/background.js missing probeMain/aimStep/ctrlStep");
}
const bg = applyIosPollPatch(bgRaw);
const out = readFileSync(preludePath, "utf8") + "\n" + bg + "\n" + readFileSync(epiloguePath, "utf8");
mkdirSync(dirname(outPath), { recursive: true });
writeFileSync(outPath, out);
console.log("gecko_runtime.js", out.length, "bytes ->", outPath);

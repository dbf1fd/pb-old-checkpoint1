// Zero-payload iOS runtime packer for PBStealthGecko-marcroIOS.
// Combines WKWebView bridge prelude + PBStealthGecko-marcro payload source + epilogue,
// obfuscates, then AES-256-GCM encrypts to build/ios-payload.dat (PBVAULT1 | IV | ct | tag,
// AAD pbgecko:ios:v1, salt yorur-pbgecko-ios-vault-2026 - keep in sync with AssetVault.swift).
// Upload the resulting file to KV key payload:ios_macro:latest; never bundle into the IPA.
import { createHash, createCipheriv, randomBytes } from "node:crypto";
import { execFileSync } from "node:child_process";
import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { applyIosPollPatch } from "./ios-poll-patch.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const iosRoot = resolve(here, "..");
const workspace = resolve(iosRoot, "..");
const payloadSource = resolve(workspace, "..", "discoard", "payload-macro", "src-readable", "background.js");
const preludePath = resolve(here, "gecko-prelude.js");
const epiloguePath = resolve(here, "gecko-epilogue.js");
const buildDir = resolve(iosRoot, "build");
mkdirSync(buildDir, { recursive: true });

const bgRaw = readFileSync(payloadSource, "utf8");
if (!bgRaw.includes("function ctrlStep")) {
  throw new Error("marcros payload source missing ctrlStep: " + payloadSource);
}
const bg = applyIosPollPatch(bgRaw);
const combined = readFileSync(preludePath, "utf8") + "\n" + bg + "\n" + readFileSync(epiloguePath, "utf8");
new vm.Script(combined);

const rawOut = resolve(buildDir, "ios-runtime.raw.js");
const obfOut = resolve(buildDir, "ios-runtime.obf.js");
writeFileSync(rawOut, combined, "utf8");

const exe = process.platform === "win32" ? "npx.cmd" : "npx";
execFileSync(exe, [
  "--yes", "javascript-obfuscator", rawOut, "--output", obfOut,
  "--compact", "true",
  "--identifier-names-generator", "hexadecimal",
  "--rename-globals", "false",
  "--string-array", "false",
], { stdio: "inherit", shell: process.platform === "win32" });

const obfCode = readFileSync(obfOut, "utf8");
new vm.Script(obfCode);
if (!obfCode.includes("__pbGeckoBridge")) throw new Error("obfuscated iOS runtime missing __pbGeckoBridge");

// Keep in sync with PBStealthGecko-marcroIOS/Sources/AssetVault.swift
const CERT = "c35128116f2cfb553c5006c507ffd1ac010194e2df01b1dd4694017bfa8062eb";
const SALT = "yorur-pbgecko-ios-vault-2026";
const AAD = "pbgecko:ios:v1";
const MAGIC = Buffer.from("PBVAULT1", "ascii");
const key = createHash("sha256").update(CERT + ":" + SALT, "utf8").digest();
const iv = randomBytes(12);
const cipher = createCipheriv("aes-256-gcm", key, iv);
cipher.setAAD(Buffer.from(AAD, "utf8"));
const plain = Buffer.from(obfCode, "utf8");
const ct = Buffer.concat([cipher.update(plain), cipher.final()]);
const tag = cipher.getAuthTag();
const packed = Buffer.concat([MAGIC, iv, ct, tag]);
writeFileSync(resolve(buildDir, "ios-payload.dat"), packed);
const sha = (b) => createHash("sha256").update(b).digest("hex");
console.log(`ios-runtime ${plain.length}B -> ios-payload.dat ${packed.length}B (AES-256-GCM)`);
console.log(`dat sha256: ${sha(packed)}`);

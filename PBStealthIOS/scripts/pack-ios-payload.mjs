// Builds, obfuscates, and encrypts the iOS WKUserScript runtime (gecko-prelude +
// Android background.js + gecko-epilogue) into PBStealthIOS/build/ios-payload.dat
// using AES-256-GCM (PBVAULT1 | 12B IV | ciphertext | 16B tag, AAD = pbgecko:ios:v1).
// Output stays outside PBStealthIOS/Resources/ so the IPA remains zero-payload.
import { createHash, createCipheriv, randomBytes } from "node:crypto";
import { execFileSync } from "node:child_process";
import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { applyIosPollPatch } from "./ios-poll-patch.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, "..", "..");
const srcPath = resolve(root, "serverlicens+discoard", "payload-macro", "src-readable", "background.js");
const preludePath = resolve(here, "gecko-prelude.js");
const epiloguePath = resolve(here, "gecko-epilogue.js");
const buildDir = resolve(root, "PBStealthIOS", "build");
mkdirSync(buildDir, { recursive: true });

const bgRaw = readFileSync(srcPath, "utf8");
if (!bgRaw.includes("function probeMain") || !bgRaw.includes("function aimStep") || !bgRaw.includes("function ctrlStep")) {
  throw new Error("payload-macro/src-readable/background.js missing probeMain/aimStep/ctrlStep");
}
const bg = applyIosPollPatch(bgRaw);

// Version stamp comes from project.yml (single source for IPA + payload).
const projectYml = readFileSync(resolve(root, "PBStealthIOS", "project.yml"), "utf8");
const mv = /^\s*MARKETING_VERSION:\s*"([^"]+)"/m.exec(projectYml);
const cb = /^\s*CURRENT_PROJECT_VERSION:\s*"([^"]+)"/m.exec(projectYml);
if (!mv || !cb) throw new Error("PBStealthIOS/project.yml missing MARKETING_VERSION / CURRENT_PROJECT_VERSION");
const iosVersion = mv[1];
const iosBuild = parseInt(cb[1], 10) || 0;
const payloadVersion = `${iosVersion}.${iosBuild}`;
const versionHeader = `var PB_IOS_VERSION=${JSON.stringify(iosVersion)},PB_IOS_BUILD=${iosBuild},PB_PAYLOAD_VERSION=${JSON.stringify(payloadVersion)};\n`;

const combined = versionHeader + readFileSync(preludePath, "utf8") + "\n" + bg + "\n" + readFileSync(epiloguePath, "utf8");
new vm.Script(combined); // syntax check before obfuscation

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
], {
  stdio: "inherit",
  shell: process.platform === "win32",
});

const obfCode = readFileSync(obfOut, "utf8");
new vm.Script(obfCode); // syntax check after obfuscation
if (!obfCode.includes("__pbGeckoBridge")) {
  throw new Error("obfuscated iOS runtime missing __pbGeckoBridge");
}

// Keep in sync with PBStealthIOS/Sources/AssetVault.swift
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

const datOut = resolve(buildDir, "ios-payload.dat");
writeFileSync(datOut, packed);

const sha = (b) => createHash("sha256").update(b).digest("hex");
console.log(`ios-runtime ${plain.length}B -> ios-payload.dat ${packed.length}B (AES-256-GCM)`);
console.log(`ios version: v${iosVersion} (${iosBuild}) / payload ${payloadVersion}`);
console.log(`dat sha256: ${sha(packed)}`);

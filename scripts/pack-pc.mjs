#!/usr/bin/env node
// Pack the obfuscated PBStealth.dll into PBStealthHost/payload.bin:
// gzip -> AES-256-GCM (PBVAULT1 + 12-byte IV + ciphertext + 16-byte tag).
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { createHash, createCipheriv, createDecipheriv, randomBytes } from "node:crypto";
import { gzipSync, gunzipSync } from "node:zlib";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, "..");
const input = resolve(process.argv[2] || resolve(root, "PBStealth/bin/Release-old-protected/PBStealth.dll"));
const output = resolve(process.argv[3] || resolve(root, "PBStealthHost/payload.bin"));

const MAGIC = Buffer.from("PBVAULT1", "ascii");
const AAD = Buffer.from("pbstealth:pc:v1", "utf8");
const SALT = "yorur-pbstealth-pc-vault-2026";
const SECRET = "pbstealth-host-2f9c4e7a1b6d8053";

const dll = readFileSync(input);
const gz = gzipSync(dll, { level: 9 });
const key = createHash("sha256").update(`${SECRET}:${SALT}`, "utf8").digest();
const iv = randomBytes(12);
const cipher = createCipheriv("aes-256-gcm", key, iv, { authTagLength: 16 });
cipher.setAAD(AAD);
const ciphertext = Buffer.concat([cipher.update(gz), cipher.final()]);
const tag = cipher.getAuthTag();
const blob = Buffer.concat([MAGIC, iv, ciphertext, tag]);
mkdirSync(dirname(output), { recursive: true });
writeFileSync(output, blob);

// Self-check: decrypt + gunzip must reproduce the exact input bytes.
const d = createDecipheriv("aes-256-gcm", key, blob.subarray(8, 20), { authTagLength: 16 });
d.setAAD(AAD);
d.setAuthTag(blob.subarray(blob.length - 16));
const roundtrip = gunzipSync(Buffer.concat([d.update(blob.subarray(20, blob.length - 16)), d.final()]));
if (!roundtrip.equals(dll)) throw new Error("pack round-trip mismatch");

const sha = (b) => createHash("sha256").update(b).digest("hex");
console.log(`dll=${dll.length} gz=${gz.length} payload=${blob.length}`);
console.log(`dll_sha256=${sha(dll)}`);
console.log(`payload_sha256=${sha(blob)}`);
console.log(`out=${output}`);

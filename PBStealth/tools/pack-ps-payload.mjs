#!/usr/bin/env node
// Pack an obfuscated RuntimeCore.dll into the /ps KV payload blob consumed by
// PBStealthLoader.Unpack: GZip -> AES-256-GCM with XOR-masked magic/key/aad
// (magic8 | iv12 | ciphertext | tag16). The worker wraps this blob again per
// request with ECDH pbv2.
// Keep the four mask arrays in sync with PBStealthLoader/Program.cs
// (VaultMask / VaultKeyXor / VaultMagicXor / VaultAadXor).
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { gzipSync, gunzipSync } from "node:zlib";
import { createHash, createCipheriv, createDecipheriv, randomBytes } from "node:crypto";
import { dirname, resolve } from "node:path";

if (process.argv.length < 4) {
  console.error("usage: node pack-ps-payload.mjs <RuntimeCore.dll> <out.dat>");
  process.exit(1);
}

const MASK = [
  0x5A, 0xC3, 0x19, 0xE7, 0x42, 0x8B, 0xD4, 0x31, 0x6F, 0xA8, 0x0E, 0x95, 0x2C, 0xF1, 0x73, 0xB6,
  0x1D, 0x84, 0xE2, 0x49, 0xC7, 0x3A, 0x90, 0x55, 0xAF, 0x62, 0x18, 0xDD, 0x7E, 0x04, 0xB9, 0x26,
];
const KEY_XOR = [
  0xC3, 0xC6, 0x35, 0x5D, 0xA1, 0xCE, 0xCA, 0x9A, 0xD0, 0x11, 0x3E, 0x68, 0xE5, 0x9A, 0x6E, 0x81,
  0x18, 0x74, 0x06, 0x12, 0x17, 0x6A, 0x06, 0x5C, 0x68, 0x23, 0x52, 0xEB, 0x61, 0x4D, 0x4A, 0xD4,
];
const MAGIC_XOR = [0x0A, 0x81, 0x4F, 0xA6, 0x17, 0xC7, 0x80, 0x00];
const AAD_XOR = [0x2A, 0xA1, 0x6A, 0x93, 0x27, 0xEA, 0xB8, 0x45, 0x07, 0x92, 0x7E, 0xF6, 0x16, 0x87, 0x42];

const unmask = (arr) => Buffer.from(arr.map((v, i) => v ^ MASK[i % MASK.length]));
const magic = unmask(MAGIC_XOR);
const key = unmask(KEY_XOR);
const aad = unmask(AAD_XOR);

const input = resolve(process.argv[2]);
const output = resolve(process.argv[3]);
const dll = readFileSync(input);
const gz = gzipSync(dll, { level: 9 });
const iv = randomBytes(12);
const cipher = createCipheriv("aes-256-gcm", key, iv, { authTagLength: 16 });
cipher.setAAD(aad);
const ct = Buffer.concat([cipher.update(gz), cipher.final()]);
const tag = cipher.getAuthTag();
const blob = Buffer.concat([magic, iv, ct, tag]);

// Self-check: same decrypt path as PBStealthLoader.Unpack.
const d = createDecipheriv("aes-256-gcm", key, blob.subarray(8, 20), { authTagLength: 16 });
d.setAAD(aad);
d.setAuthTag(blob.subarray(blob.length - 16));
const plain = gunzipSync(Buffer.concat([d.update(blob.subarray(20, blob.length - 16)), d.final()]));
if (!plain.equals(dll)) throw new Error("pack round-trip mismatch");

mkdirSync(dirname(output), { recursive: true });
writeFileSync(output, blob);
const sha = (b) => createHash("sha256").update(b).digest("hex");
console.log(`dll=${dll.length} gz=${gz.length} payload=${blob.length}`);
console.log(`dll_sha256=${sha(dll)}`);
console.log(`payload_sha256=${sha(blob)}`);
console.log(`out=${output}`);

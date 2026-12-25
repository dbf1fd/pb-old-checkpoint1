#!/usr/bin/env node
// Guard-update-proof bypass: inject a heartbeat-preserving 9007 shield into the
// game's pb-base module as top-level code. The guard module is left untouched
// (no filename pin, no source patch, no function-body edit, attestation intact).
//
// Works because:
// - guard reports cheat findings via pb-base chat connection.send(9007, body)
// - guard-beat also uses 9007; body starts [flag u8][kindLen u8][kind utf8]...
// - appending top-level statements to pb-base does not change any function
//   source hashed by Symbol.for("pb.attest") / 9097-9098.
import fs from "node:fs";

export const CHAT_SINGLETON_RE =
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*[A-Za-z_$][\w$]*\("chat"\)\s*\?\?\s*new\s+[A-Za-z_$][\w$]*/;

export function chatSingletonName(src) {
  const m = CHAT_SINGLETON_RE.exec(String(src || ""));
  return m ? m[1] : null;
}

export function makeShieldSource(chatVar) {
  return `
;(()=>{try{const __chat=${chatVar},__wrapped=new WeakSet(),__beat=[103,117,97,114,100,45,98,101,97,116];
const __isBeat=p=>{try{let b=null;if(p instanceof Uint8Array)b=p;else if(p instanceof ArrayBuffer)b=new Uint8Array(p);else if(ArrayBuffer.isView(p))b=new Uint8Array(p.buffer,p.byteOffset,p.byteLength);if(!b||b.length<2)return false;const n=b[1];if(n!==__beat.length||b.length<2+n)return false;for(let i=0;i<n;i++)if(b[2+i]!==__beat[i])return false;return true}catch{return false}};
const __wrap=c=>{if(!c||typeof c.send!=="function"||__wrapped.has(c))return;__wrapped.add(c);const __orig=c.send;const __shim=function(op,...a){if(op===9007&&!__isBeat(a[0]))return void 0;return __orig.apply(this,[op,...a])};try{Object.defineProperty(c,"send",{value:__shim,writable:true,configurable:true,enumerable:false})}catch{try{c.send=__shim}catch{}}};
const __tick=()=>{try{__wrap(__chat.connection)}catch{}};__tick();setInterval(__tick,200)}catch{}})();
`;
}

export function patchPbBase(src) {
  const name = chatSingletonName(src);
  if (!name) return { patched: false, reason: "chat singleton not found" };
  if (String(src).includes("__chat.connection")) return { patched: false, reason: "already patched" };
  return { patched: true, chatVar: name, source: String(src) + makeShieldSource(name) };
}

if (process.argv[1] && process.argv[1].endsWith("guard-wire-shield.mjs")) {
  const [inFile, outFile] = process.argv.slice(2);
  if (!inFile || !outFile) { console.error("usage: node guard-wire-shield.mjs <pb-base.js> <out.js>"); process.exit(2); }
  const src = fs.readFileSync(inFile, "utf8");
  const r = patchPbBase(src);
  if (!r.patched) { console.error("NOT PATCHED: " + r.reason); process.exit(1); }
  fs.writeFileSync(outFile, r.source);
  console.log("patched chat singleton=" + r.chatVar + " +" + (r.source.length - src.length) + " bytes -> " + outFile);
}

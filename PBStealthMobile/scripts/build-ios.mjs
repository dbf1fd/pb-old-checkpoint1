// Builds the iOS Safari userscript: js_src/page.js (reader + aim) + js_src/ios_ui.js
// (canvas ESP + settings panel) into one file with a userscript header.
// Run: node scripts/build-ios.mjs   ->  dist/pb-ios.user.js
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const header = `// ==UserScript==
// @name         YORUR5R5 Mobile
// @namespace    https://shootingpoint.xyz/
// @version      2.2
// @description  ESP + aim assist for shootingpoint.xyz (iOS Safari / Userscripts)
// @match        *://shootingpoint.xyz/*
// @run-at       document-start
// @grant        none
// ==/UserScript==
`;
const engine = readFileSync(join(root, "js_src", "pc_engine.js"), "utf8");
const page = readFileSync(join(root, "js_src", "page.js"), "utf8");
const ui = readFileSync(join(root, "js_src", "ios_ui.js"), "utf8");
mkdirSync(join(root, "dist"), { recursive: true });
writeFileSync(join(root, "dist", "pb-ios.user.js"), header + engine + "\n" + page + "\n" + ui);
console.log(`dist/pb-ios.user.js: ${(header.length + engine.length + page.length + ui.length)} bytes`);

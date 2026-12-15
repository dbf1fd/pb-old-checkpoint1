/*
 * scripts/install-autostart.mjs — register the watch-guard daemon as a hidden
 * Startup entry for the current user. Works from any install location.
 * Run from INSTALL.cmd (which sets EXTDIR) or directly:
 *   node scripts\install-autostart.mjs
 */
import { writeFileSync, mkdirSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = path.dirname(path.dirname(fileURLToPath(import.meta.url)));
const dir = process.env.EXTDIR ? process.env.EXTDIR.replace(/[\\]+$/, "") : ROOT;

const startup = path.join(
  process.env.APPDATA || path.join(process.env.HOME || "", "AppData", "Roaming"),
  "Microsoft", "Windows", "Start Menu", "Programs", "Startup",
);

const vbs =
  "' PB ESP: run watch-guard.mjs hidden at logon (guard auto-refresh daemon).\r\n" +
  "' If a copy is already running, the script's lock file makes the new one exit.\r\n" +
  "Set sh = CreateObject(\"WScript.Shell\")\r\n" +
  `sh.CurrentDirectory = "${dir}"\r\n` +
  "sh.Run \"cmd /c node scripts\\watch-guard.mjs\", 0, False\r\n";

const target = path.join(startup, "pb-esp-autostart.vbs");
mkdirSync(startup, { recursive: true });
writeFileSync(target, vbs, "utf8");
console.log("  startup: " + target);
console.log("  โฟลเดอร์ที่รัน: " + dir);

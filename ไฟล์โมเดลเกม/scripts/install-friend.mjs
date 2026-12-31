/*
 * scripts/install-friend.mjs — the real one-click installer (Thai UI, UTF-8).
 *  1. check/patch the latest game build
 *  2. register the hidden Startup autostart entry
 *  3. start the watcher daemon now (hidden, survives this process)
 *  4. open the extensions page in the FRIEND'S default browser — Chrome,
 *     Brave, Opera, Edge, Vivaldi all support this extension (Chromium MV3);
 *     we resolve the default browser from the registry and open its own
 *     extensions page. PB_INSTALL_NO_OPEN skips the launch (prints instead).
 */
import { spawn, spawnSync } from "node:child_process";
import path from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = path.dirname(path.dirname(fileURLToPath(import.meta.url)));
process.chdir(ROOT);

/* ── default browser → its own extensions page ──────────────────────────── */

const EXT_PAGE = {
  ChromeHTML: "chrome://extensions",
  BraveHTML: "brave://extensions",
  BraveBHTML: "brave://extensions",
  OperaStable: "opera://extensions",
  OperaGXStable: "opera://extensions",
  MSEdgeHTM: "edge://extensions",
  MSEdgeBHTML: "edge://extensions",
  VivaldiStable: "vivaldi://extensions",
};

const reg = (key, value) => {
  const r = spawnSync("reg", ["query", key, "/v", value], { encoding: "utf8" });
  if (r.status !== 0) return null;
  const m = r.stdout.match(/REG_SZ\s+(.*)/);
  return m ? m[1].trim() : null;
};

function defaultBrowser() {
  try {
    const progId = reg(
      "HKCU\\Software\\Microsoft\\Windows\\Shell\\Associations\\UrlAssociations\\https\\UserChoice",
      "ProgId",
    );
    if (!progId) return null;
    const page = EXT_PAGE[progId] || "chrome://extensions";
    /* the ProgId's open command holds the real exe path */
    const cmd = reg(`HKCU\\Software\\Classes\\${progId}\\shell\\open\\command`, "(Default)")
      || reg(`HKCR\\${progId}\\shell\\open\\command`, "(Default)");
    if (!cmd) return { progId, page, exe: null };
    const q = cmd.match(/"([^"]+\.exe)"/i);
    return { progId, page, exe: q ? q[1] : null };
  } catch (_) {
    return null;
  }
}

function openExtensionsPage() {
  const b = defaultBrowser();
  if (process.env.PB_INSTALL_NO_OPEN) {
    console.log(`      ข้าม (PB_INSTALL_NO_OPEN) — ตัวเลือกเบราว์เซอร์ที่จะเปิด: ` +
      (b ? `${b.progId} → ${b.page}` : "ไม่พบ default browser → ให้เปิดเอง"));
    return;
  }
  if (b && b.exe && b.page) {
    /* passing the page URL as an argument opens it in THAT browser directly,
       even when it is not the default protocol handler */
    spawn(b.exe, [b.page], { detached: true, stdio: "ignore", windowsHide: false }).unref();
    console.log(`      เปิดหน้า ${b.page} ใน ${b.progId}`);
    return;
  }
  /* fallback: no registry hit — open the page in whatever IS the default */
  spawn("cmd", ["/c", "start", "", "chrome://extensions"], {
    detached: true, stdio: "ignore", windowsHide: true,
  }).unref();
  console.log("      เปิดหน้า extensions ผ่านเบราว์เซอร์ default (ถ้าเปิดไม่ขึ้น พิมพ์เองที่ address bar: ชื่อเบราว์เซอร์ของคุณ + ://extensions)");
}

/* ── main flow ──────────────────────────────────────────────────────────── */

console.log("[1/4] เช็ค build เกมล่าสุด ...");
const chk = spawnSync(process.execPath, ["scripts/watch-guard.mjs", "--once"], {
  encoding: "utf8",
  stdio: "inherit",
});
if (chk.status !== 0) {
  console.log("      เช็คไม่สำเร็จ แต่ติดตั้งต่อได้ - ตัวอัปเดตอัตโนมัติจะแก้ให้เองหลังจากนี้");
}

console.log("[2/4] ตั้งรันอัตโนมัติตอนเปิดเครื่อง ...");
spawnSync(process.execPath, ["scripts/install-autostart.mjs"], { stdio: "inherit" });

console.log("[3/4] เริ่มตัวอัปเดตทำงานทันที (ซ่อนหน้าต่าง) ...");
const daemon = spawn("cmd", ["/c", "node scripts\\watch-guard.mjs"], {
  cwd: ROOT,
  detached: true,
  stdio: "ignore",
  windowsHide: true,
});
daemon.unref();

console.log("[4/4] เปิดหน้าติดตั้ง extension ...");
openExtensionsPage();

console.log(`
==================================================
  ติดตั้งระบบเสร็จแล้ว!
  ใช้ได้กับ Chrome / Brave / Opera / Edge / Vivaldi
  เหลือขั้นสุดท้าย ทำในหน้า extensions ที่เพิ่งเปิด:
    1) เปิดสวิตช์ โหมดนักพัฒนา (Developer mode) มุมขวาบน
    2) กด โหลด extension ที่ยังไม่ได้แพ็ก (Load unpacked)
    3) เลือกโฟลเดอร์ที่แตก zip นี้ไว้:
       ${ROOT}
    4) เปิดเกม shootingpoint.xyz ได้เลย
  ถ้าหน้านี้ไม่เปิดเอง: พิมพ์ใน address bar เอง เช่น
    brave://extensions หรือ opera://extensions หรือ edge://extensions
==================================================`);

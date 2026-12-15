// Point Blank Web — combat packet decoder + scene grab
// Inject into game page console (F12) or via CDP Runtime.evaluate.
// Requires being INSIDE a match (BATTLE_START_GAME). Decodes combatProtocol frames live.

(function () {
  "use strict";
  const COMBAT_REQ = 9009; // 0x2331
  const COMBAT_ACK = 9010; // 0x2332

  // ---- combat wire decode: [uint16 cmd LE][uint16 len LE][JSON] ----
  function decodeCombat(buf) {
    try {
      const dv = new DataView(buf);
      const cmd = dv.getUint16(0, true);
      const len = dv.getUint16(2, true);
      const body = new Uint8Array(buf, 4, Math.min(len, buf.byteLength - 4));
      const json = JSON.parse(new TextDecoder("utf-8").decode(body));
      return { cmd, len, json };
    } catch (e) {
      return null;
    }
  }

  // ---- WebSocket hook (must run before join match) ----
  if (!window.__pbDec) {
    const NW = window.WebSocket;
    window.__pbDec = { log: [], last: null, sockets: [] };
    window.WebSocket = function (url, proto) {
      const ws = proto !== undefined ? new NW(url, proto) : new NW(url);
      window.__pbDec.sockets.push({ url, ws });
      // sniff inbound binary = server state / combat ACK
      ws.addEventListener("message", (ev) => {
        if (typeof ev.data === "string") return; // control/text plane
        const rec = decodeCombat(ev.data);
        if (!rec) return;
        if (rec.cmd === COMBAT_ACK || rec.cmd === COMBAT_REQ) {
          window.__pbDec.last = rec;
          window.__pbDec.log.push(rec);
          if (window.__pbDec.log.length > 3000) window.__pbDec.log.shift();
        }
      });
      return ws;
    };
    window.WebSocket.prototype = NW.prototype;
    console.log("[pb] combat decoder armed. join a match.");
  }

  // ---- helpers to read captured data ----
  window.__pbDump = (n = 5) =>
    (window.__pbDec.log.slice(-n).map(r => JSON.stringify(r.json)).join("\n"));
  window.__pbEnemyVecs = () => {
    const s = window.__pbDec.last;
    if (!s) return "no combat frame yet";
    console.log("sample combat JSON keys:", Object.keys(s.json));
    console.log(s.json);
    return s.json;
  };

  console.log("[pb] ready. call __pbEnemyVecs() after shooting; __pbDump(10) to see recent.");
})();

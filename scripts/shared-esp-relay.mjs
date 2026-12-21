// scripts/shared-esp-relay.mjs
// Zero-dependency Shared ESP Relay for pooling PVS-visible enemy positions
// across teammates / spectator accounts in the same match room.
// Usage: node scripts/shared-esp-relay.mjs [--port 8787] [--host 0.0.0.0]
import http from "node:http";

const arg = (name, def) => {
  const i = process.argv.indexOf(name);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : def;
};
const PORT = Number(arg("--port", process.env.PORT || "8787"));
const HOST = arg("--host", "0.0.0.0");
const TTL_MS = 3000;
const MAX_ROOMS = 256;
const MAX_ACTORS_PER_ROOM = 32;

// rooms: Map<roomId, Map<actorId, { id, name, team, hp, x, y, z, sender, at }>>
const rooms = new Map();

function prune(now) {
  for (const [roomId, map] of rooms) {
    for (const [aid, rec] of map) {
      if (now - rec.at > TTL_MS) map.delete(aid);
    }
    if (map.size === 0) rooms.delete(roomId);
  }
}

const server = http.createServer((req, res) => {
  res.setHeader("Content-Type", "application/json; charset=utf-8");
  if (req.method === "GET" && req.url === "/health") {
    prune(Date.now());
    res.end(JSON.stringify({ ok: true, rooms: rooms.size }));
    return;
  }
  if (req.method !== "POST" || req.url !== "/sync") {
    res.statusCode = 404;
    res.end('{"ok":false,"err":"not_found"}');
    return;
  }
  let body = "";
  req.on("data", (chunk) => {
    body += chunk;
    if (body.length > 65536) req.destroy();
  });
  req.on("end", () => {
    try {
      const msg = JSON.parse(body || "{}");
      const room = String(msg.room || "").trim().slice(0, 64);
      const sender = String(msg.sender || "").trim().slice(0, 48);
      if (!room || !sender) {
        res.statusCode = 400;
        res.end('{"ok":false,"err":"missing_room_or_sender"}');
        return;
      }
      const now = Date.now();
      prune(now);
      let map = rooms.get(room);
      if (!map) {
        if (rooms.size >= MAX_ROOMS) {
          const oldest = rooms.keys().next().value;
          if (oldest) rooms.delete(oldest);
        }
        map = new Map();
        rooms.set(room, map);
      }
      if (Array.isArray(msg.actors)) {
        for (const a of msg.actors) {
          if (!a || a.id == null) continue;
          const x = Number(a.x), y = Number(a.y), z = Number(a.z);
          if (!Number.isFinite(x) || !Number.isFinite(y) || !Number.isFinite(z)) continue;
          if (x === 0 && z === 0) continue;
          const id = String(a.id).slice(0, 32);
          if (map.size < MAX_ACTORS_PER_ROOM || map.has(id)) {
            map.set(id, {
              id,
              name: String(a.name || id).slice(0, 32),
              team: a.team === 0 || a.team === 1 ? a.team : null,
              hp: Number.isFinite(Number(a.hp)) ? Number(a.hp) : 100,
              x, y, z,
              sender,
              at: now,
            });
          }
        }
      }
      const peers = [];
      for (const rec of map.values()) {
        if (rec.sender !== sender && now - rec.at <= TTL_MS) {
          peers.push({
            id: rec.id, name: rec.name, team: rec.team, hp: rec.hp,
            x: rec.x, y: rec.y, z: rec.z, ageMs: now - rec.at,
          });
        }
      }
      res.end(JSON.stringify({ ok: true, peers }));
    } catch {
      res.statusCode = 400;
      res.end('{"ok":false,"err":"bad_json"}');
    }
  });
});

server.listen(PORT, HOST, () => {
  console.log(`[shared-esp-relay] listening on http://${HOST}:${PORT} (TTL=${TTL_MS}ms)`);
});

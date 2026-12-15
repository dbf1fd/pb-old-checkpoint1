function () {
  // READ-ONLY page reader. Runs with `this` = the game's players Map.
  // All state lives under Symbols. No string keys on window, no prototype edits,
  // no canvas, no storage writes, no guard mutation.
  var pmap = this;
  var SKEY = Symbol.for("pbsafe.state");
  var host = globalThis[SKEY] || (globalThis[SKEY] = {});
  host.pmap = pmap;
  if (host.timer) return 1;                      // already running

  var dbg = (typeof console.debug === "function" ? console.debug : console.log).bind(console);
  var num = function (v) { return typeof v === "number" && isFinite(v) ? v : null; };

  function worldPos(node) {
    try {
      if (!node) return null;
      var m = node.matrixWorld && node.matrixWorld.elements;
      if (m && m.length >= 16) {
        // column-major: translation = [12],[13],[14]
        var x = m[12], y = m[13], z = m[14];
        if (isFinite(x) && isFinite(y) && isFinite(z)) return [x, y, z];
      }
      if (node.position && isFinite(node.position.x)) {
        return [node.position.x, node.position.y, node.position.z];
      }
    } catch (e) {}
    return null;
  }

  function findCamera() {
    // 1) reuse a camera another producer may have published under a symbol
    try {
      var st = globalThis[Symbol.for("sffx.state")];
      var c = st && st.ctx && st.ctx.camera;
      if (c && (c.isCamera || c.isPerspectiveCamera)) return c;
    } catch (e) {}

    // 2) climb from a player root to the scene root, then BFS for a camera
    try {
      var root = null;
      for (var val of pmap.values()) {
        var vis = val && val.visual;
        var r = vis && (vis.root || vis.mesh || vis.model);
        if (r) { root = r; break; }
      }
      if (!root) return null;
      var top = root, up = 0;
      while (top && top.parent && up++ < 64) top = top.parent;
      var stack = [top], n = 0;
      while (stack.length && n++ < 5000) {
        var o = stack.pop();
        if (!o) continue;
        if (o.isCamera || o.isPerspectiveCamera) return o;
        var ch = o.children;
        if (ch) for (var i = 0; i < ch.length; i++) stack.push(ch[i]);
      }
    } catch (e) {}
    return null;
  }

  function camData(cam) {
    if (!cam) return null;
    try {
      var p = cam.projectionMatrix && cam.projectionMatrix.elements;
      var v = cam.matrixWorldInverse && cam.matrixWorldInverse.elements;
      return {
        p: p ? Array.prototype.slice.call(p) : null,
        v: v ? Array.prototype.slice.call(v) : null,
        pos: cam.position ? [cam.position.x, cam.position.y, cam.position.z] : null,
        fov: num(cam.fov),
        aspect: num(cam.aspect),
        near: num(cam.near),
        far: num(cam.far),
        w: (typeof innerWidth === "number" ? innerWidth : 0),
        h: (typeof innerHeight === "number" ? innerHeight : 0)
      };
    } catch (e) { return null; }
  }

  function readPlayers() {
    var out = [];
    try {
      for (var v of pmap.values()) {
        if (!v || typeof v !== "object") continue;
        var pos = null;
        var vis = v.visual;
        if (vis) pos = worldPos(vis.root || vis.mesh || vis.model);
        if (!pos) pos = worldPos(v.root || v.mesh);
        if (!pos && v.pos) pos = [v.pos.x, v.pos.y, v.pos.z];
        if (!pos) continue;
        var team = (v.team === 0 || v.team === 1) ? v.team : null;
        out.push({
          n: v.name || (vis && vis.name) || "",
          t: team,
          hp: num(v.hp),
          a: v.alive !== false,
          l: v.local === true,
          x: pos[0], y: pos[1], z: pos[2]
        });
        if (out.length >= 64) break;
      }
    } catch (e) {}
    return out;
  }

  var camTick = 0, cam = null;
  function tick() {
    try {
      if (!(typeof document !== "undefined" && document.hidden)) {
        if (++camTick % 6 === 0) cam = camData(findCamera());
        var players = readPlayers();
        var local = null;
        for (var i = 0; i < players.length; i++) {
          if (players[i].l) { local = players[i]; break; }
        }
        dbg("PBSD|" + JSON.stringify({
          now: performance.now(), players: players, local: local, cam: cam
        }));
      }
    } catch (e) {}
    host.timer = requestAnimationFrame(tick);
  }
  host.timer = requestAnimationFrame(tick);
  return 1;
}

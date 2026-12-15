(() => {
  "use strict";
  /* iOS/Safari userscript UI. Runs in the page's own world (right after the inlined
     page.js reader), so it replaces both the Android native overlay and the native
     settings panel: parses page.js's frame string, draws ESP on a canvas, and keeps a
     CFG pushed into page.js over window.postMessage. Settings persist in localStorage
     under the game's own origin (no GM API needed -> works in any userscript manager). */

  const KEY = "pb.ios.cfg.v1";
  const DEF = {
    espOn: true, box: true, skeleton: true, name: true, hp: true, showAlly: false, showFov: true,
    aimOn: false, aimMode: "auto", aimBone: 0, aimHold: "fire", aimFovPx: 240, aimSmooth: 8,
    colorEnemy: "#ff4646", colorAlly: "#78a0ff", colorSkel: "#ffffff", textSize: 12
  };
  const C = { ...DEF };
  try { const raw = localStorage.getItem(KEY); if (raw) Object.assign(C, JSON.parse(raw)); } catch (_) {}

  function pushCfg() {
    // aimStrength is 1.0: scoped-fov normalisation already happens inside page.js
    try {
      window.postMessage({ __pb_cfg: 1, data: {
        espOn: C.espOn, box: C.box, skeleton: C.skeleton, name: C.name, hp: C.hp,
        aimOn: C.aimOn, aimMode: C.aimMode, aimBone: C.aimBone, aimHold: C.aimHold,
        aimFovPx: C.aimFovPx, aimSmooth: C.aimSmooth, aimStrength: 1.0,
        aimVisibleOnly: true, aimExclude: [], aimHeld: false
      } }, "*");
    } catch (_) {}
  }
  function save() { try { localStorage.setItem(KEY, JSON.stringify(C)); } catch (_) {} pushCfg(); }

  /* ---------- frame parse (same format as EspOverlay.kt) ---------- */
  const SKEL = [0, 3, 1, 2, 3, 4, 3, 5, 5, 6, 6, 7, 3, 8, 8, 9, 9, 10, 2, 11, 11, 12, 12, 13, 2, 14, 14, 15, 15, 16];
  const BONES = ["Head", "Spine3", "Pelvis", "Neck", "Spine2", "L_UpperArm", "L_Forearm", "L_Hand",
    "R_UpperArm", "R_Forearm", "R_Hand", "L_Thigh", "L_Calf", "L_Foot", "R_Thigh", "R_Calf", "R_Foot"];
  let frame = "";

  function hexName(s) {
    if (!s || s.length % 2) return s || "";
    try {
      let out = "";
      for (let i = 0; i < s.length; i += 2) out += String.fromCharCode(parseInt(s.substr(i, 2), 16));
      return decodeURIComponent(escape(out));
    } catch (_) { return s; }
  }

  function parse(text) {
    if (!text || /^(ERR|NO|JSERR)/.test(text)) return null;
    const seg = text.split("|");
    if (seg.length < 4) return null;
    const vp = seg[1].split(",").map(Number);
    if (vp.length !== 16 || vp.some(v => !isFinite(v))) return null;
    const out = [];
    for (const ps of seg[3].split(";")) {
      if (!ps) continue;
      const f = ps.split(",");
      if (f.length < 8) continue;
      const bones = [];
      for (let bi = 8; bi + 3 < f.length; bi += 4)
        bones.push({ ok: f[bi] === "1", x: +f[bi + 1], y: +f[bi + 2], z: +f[bi + 3] });
      out.push({ name: hexName(f[1]), hp: +f[7], ally: f[6] === "0", bones });
    }
    return { vp, out };
  }

  /* ---------- canvas overlay ---------- */
  const cv = document.createElement("canvas");
  cv.style.cssText = "position:fixed;left:0;top:0;width:100%;height:100%;pointer-events:none;z-index:2147483645";
  const ctx = cv.getContext("2d");
  let dpr = 1, W = 0, H = 0;
  function resize() {
    dpr = Math.min(window.devicePixelRatio || 1, 3);
    W = window.innerWidth; H = window.innerHeight;
    cv.width = Math.round(W * dpr); cv.height = Math.round(H * dpr);
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  function draw() {
    requestAnimationFrame(draw);
    if (!ctx) return;
    ctx.clearRect(0, 0, W, H);
    if (!C.espOn && !(C.aimOn && C.showFov)) return;
    const p = parse(frame);
    if (!p) { if (C.aimOn && C.showFov) ring(); return; }
    const vp = p.vp;
    const proj = (x, y, z) => {
      const cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15];
      if (cw <= 0.01) return null;
      return [((vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / cw * 0.5 + 0.5) * W,
              (0.5 - (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / cw * 0.5) * H];
    };
    ctx.lineWidth = 1.5;
    ctx.font = C.textSize + "px system-ui,-apple-system,sans-serif";
    ctx.textAlign = "center";
    for (const pl of p.out) {
      if (pl.ally && !C.showAlly) continue;
      const col = pl.ally ? C.colorAlly : C.colorEnemy;
      // box + name come from the live skeleton (actor .pos is a lagged network value)
      const sc = pl.bones.map(b => (b.ok ? proj(b.x, b.y, b.z) : null));
      const pts = sc.filter(Boolean);
      if (!pts.length) continue;
      let x0 = Infinity, x1 = -Infinity, y0 = Infinity, y1 = -Infinity;
      for (const q of pts) { if (q[0] < x0) x0 = q[0]; if (q[0] > x1) x1 = q[0]; if (q[1] < y0) y0 = q[1]; if (q[1] > y1) y1 = q[1]; }
      const pad = (y1 - y0) * 0.12;
      const left = x0 - pad, top = y0 - pad, right = x1 + pad, bot = y1 + pad;
      if (C.box) { ctx.strokeStyle = col; ctx.strokeRect(left, top, right - left, bot - top); }
      if (C.skeleton) {
        ctx.strokeStyle = C.colorSkel; ctx.beginPath();
        for (let i = 0; i < SKEL.length; i += 2) {
          const a = sc[SKEL[i]], b = sc[SKEL[i + 1]];
          if (a && b) { ctx.moveTo(a[0], a[1]); ctx.lineTo(b[0], b[1]); }
        }
        ctx.stroke();
      }
      if (C.hp) {
        const bw = 4, bx = left - bw - 3, bh = bot - top;
        ctx.fillStyle = "rgba(0,0,0,0.6)"; ctx.fillRect(bx, top, bw, bh);
        const fr = Math.max(0, Math.min(100, pl.hp)) / 100;
        ctx.fillStyle = "#3cdc5a"; ctx.fillRect(bx, bot - bh * fr, bw, bh * fr);
      }
      if (C.name) { ctx.fillStyle = col; ctx.fillText(pl.name, (left + right) / 2, top - 4); }
    }
    if (C.aimOn && C.showFov) ring();
  }
  function ring() {
    ctx.strokeStyle = "rgba(255,70,70,0.47)"; ctx.lineWidth = 1.5;
    ctx.beginPath(); ctx.arc(W / 2, H / 2, C.aimFovPx, 0, Math.PI * 2); ctx.stroke();
  }

  /* ---------- settings panel ---------- */
  const CSS = `
  #pbg{position:fixed;top:8px;right:8px;z-index:2147483647;width:40px;height:40px;border-radius:20px;
    background:rgba(22,26,36,.92);color:#8cc8ff;font:22px/40px system-ui;text-align:center;
    box-shadow:0 2px 8px #0008;user-select:none}
  #pbp{position:fixed;top:54px;right:8px;z-index:2147483647;width:min(320px,92vw);max-height:78vh;overflow:auto;
    background:rgba(22,26,36,.97);border:1px solid rgba(140,200,255,.35);border-radius:12px;color:#fff;
    font:13px/1.5 system-ui,-apple-system,sans-serif;padding:10px}
  #pbp.hide{display:none}
  #pbp .c{border:1px solid rgba(140,200,255,.22);border-radius:10px;padding:8px;margin-bottom:8px}
  #pbp .t{color:#8cc8ff;font-size:12px;letter-spacing:.5px;margin-bottom:4px}
  #pbp label{display:flex;align-items:center;gap:8px;padding:2px 0}
  #pbp label span{flex:1;color:#c8d2e6}
  #pbp input[type=range]{flex:1.4}
  #pbp select,#pbp input[type=color]{background:#2d3240;color:#fff;border:0;border-radius:6px;padding:3px 6px}
  #pbp input[type=color]{width:36px;height:22px;padding:0}
  #pbp .v{color:#8cc8ff;min-width:38px;text-align:right}
  `;
  function panel() {
    if (!document.body) { setTimeout(panel, 100); return; }
    const st = document.createElement("style"); st.textContent = CSS;
    const g = document.createElement("div"); g.id = "pbg"; g.textContent = "⚙";
    const p = document.createElement("div"); p.id = "pbp"; p.className = "hide";
    const o = k => Object.keys(BONES).map(i => `<option value="${i}">${BONES[i]}</option>`).join("");
    p.innerHTML = `
      <div class="c"><div class="t">ESP</div>
        <label><span>เปิด ESP</span><input type="checkbox" data-k="espOn"></label>
        <label><span>กล่อง</span><input type="checkbox" data-k="box"></label>
        <label><span>โครงกระดูก</span><input type="checkbox" data-k="skeleton"></label>
        <label><span>ชื่อ</span><input type="checkbox" data-k="name"></label>
        <label><span>หลอดเลือด</span><input type="checkbox" data-k="hp"></label>
        <label><span>โชว์พวกเดียวกัน</span><input type="checkbox" data-k="showAlly"></label>
      </div>
      <div class="c"><div class="t">ช่วยเล็ง</div>
        <label><span>เปิดช่วยเล็ง</span><input type="checkbox" data-k="aimOn"></label>
        <label><span>โหมดล็อค</span><select data-k="aimMode">
          <option value="auto">auto (จุดใกล้สุด)</option><option value="bone">เลือกจุดเอง</option></select></label>
        <label><span>จุดที่ล็อค</span><select data-k="aimBone">${o()}</select></label>
        <label><span>กดค้างเพื่อเล็ง</span><select data-k="aimHold">
          <option value="always">ตลอดเวลา</option><option value="fire">ตอนกดยิง</option></select></label>
        <label><span>FOV</span><input type="range" data-k="aimFovPx" min="20" max="600" step="10"><i class="v"></i></label>
        <label><span>ความสมูธ</span><input type="range" data-k="aimSmooth" min="1" max="20"><i class="v"></i></label>
        <label><span>โชว์วง FOV</span><input type="checkbox" data-k="showFov"></label>
      </div>
      <div class="c"><div class="t">สี / ขนาด</div>
        <label><span>ศัตรู</span><input type="color" data-k="colorEnemy"></label>
        <label><span>พวกเดียวกัน</span><input type="color" data-k="colorAlly"></label>
        <label><span>โครงกระดูก</span><input type="color" data-k="colorSkel"></label>
        <label><span>ขนาดตัวหนังสือ</span><input type="range" data-k="textSize" min="8" max="24"><i class="v"></i></label>
      </div>`;
    document.head.appendChild(st);
    document.body.appendChild(g); document.body.appendChild(p);
    // sync DOM <-> C
    const fill = () => {
      for (const el of p.querySelectorAll("[data-k]")) {
        const k = el.dataset.k;
        if (el.type === "checkbox") el.checked = !!C[k];
        else el.value = C[k];
        if (el.type === "range") el.parentElement.querySelector(".v").textContent = C[k];
      }
      const bone = p.querySelector('[data-k="aimBone"]');
      bone.closest("label").style.display = C.aimMode === "bone" ? "flex" : "none";
    };
    p.addEventListener("input", e => {
      const el = e.target, k = el.dataset.k; if (!k) return;
      C[k] = el.type === "checkbox" ? el.checked : (el.type === "range" || k === "aimBone" ? +el.value : el.value);
      if (el.type === "range") el.parentElement.querySelector(".v").textContent = C[k];
      if (k === "aimMode") fill();
      save();
    });
    g.addEventListener("click", () => p.classList.toggle("hide"));
    fill();
  }

  /* ---------- boot ---------- */
  window.addEventListener("message", e => {
    if (e.source !== window || !e.data || e.data.__pb !== 1) return;
    if (e.data.type === "frame") frame = String(e.data.data || "");
  });
  window.addEventListener("resize", resize);
  const start = () => {
    resize();
    document.body.appendChild(cv);   // top layer, above the game canvas
    panel();
    pushCfg(); setInterval(pushCfg, 1000);
    requestAnimationFrame(draw);
    // diag: nothing arrives while in a match -> the manager runs us in an isolated world
    // (the pb.attest hook is invisible there), so the customer needs another injection mode
    if (/page=match/.test(location.search)) setTimeout(() => {
      if (frame) return;
      const n = document.createElement("div");
      n.style.cssText = "position:fixed;left:8px;bottom:8px;z-index:2147483647;background:#3a1010;" +
        "color:#ffb4b4;font:12px system-ui;padding:8px 10px;border-radius:8px;max-width:80vw";
      n.textContent = window[Symbol.for("pb.attest")] ? "PB: reader เงียบ (frame ว่าง)" : "PB: สคริปต์ไม่ได้อยู่ใน page world";
      document.body.appendChild(n);
    }, 8000);
  };
  if (document.body) start();
  else document.addEventListener("DOMContentLoaded", start, { once: true });
})();

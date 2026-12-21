'use strict';
// [RECRIADO] Transport policy only. Saving never moves or disconnects an active match.
// [RECRIADO] (2026-11-09, owner: "make this page choose it too") + the match server (VPS, game-server/src/edge): the share of new WebRTC matches
// played there, and how it is doing now (online, round trip, its processes, matches and players on it).
// [RECRIADO] (2026-11-09, owner: "which one am I choosing? make the VPS look like an add-on, UI only") Two separate steps: 1. how players connect
// (one choice), 2. where a match runs (the VPS share, an add-on on top of step 1, with the main machine as its fallback). A summary reads them
// left to right. Same API and the same saves as before.
// [RECRIADO] (2026-11-10, owner: "VPS 100%, or VPS + WebSocket / VPS + WebRTC / VPS + both; don't force me onto WebRTC") Step 2 works with every
// choice of step 1 once the game sends WebSocket matches to a VPS (its answer has `edge.websocket`); 100% reads "VPS only", the main machine
// taking new matches only while no VPS answers (owner: "use home as backup"), said in red when it happens. A game from before that keeps the
// old wording: there step 2 needs WebRTC or both.
// [RECRIADO] (2026-11-19, owner: "ทำต่อตรงให้หน่อย") Step 2 also chooses how many VPS matches let the players' pages reach the VPS straight,
// without the Cloudflare TURN hop (matchTransportConfig.ts PAGE_DIRECT_SHARES). Shown only when the game's answer has `edge.pageDirect`.
(() => {
  const { $, $$, api, esc, icon, card, act } = window.GM;
  window.GM.page('system/match-transport', async ({ el, acts }) => {
    let data = await api('/api/settings/match-transport');
    // a game process from before the match server answers without `edge`: the page works as before and says why the VPS step is not there yet
    const hasEdge = !!data.edge;
    if (!hasEdge) data.edge = { percent: 0, shares: [], configured: false, ready: false };
    // a game process from before VPS WebSocket matches answers without `edge.websocket`: there WebSocket matches stay on the main machine
    const hasWs = hasEdge && typeof data.edge.websocket === 'number';
    // a game process from before the straight connection answers without `edge.pageDirect`: no such control
    const hasPage = hasEdge && !!data.edge.pageDirect;
    let selected = data.mode, saved = data.mode, edgeSel = data.edge.percent, edgeSaved = data.edge.percent, busy = false;
    let pageSel = hasPage ? data.edge.pageDirect.percent : 0, pageSaved = pageSel;
    acts.innerHTML = `<button type="button" class="btn go lg" id="transportSave" disabled>${icon('check')}บันทึกการเชื่อมต่อ</button>`;

    const name = mode => data.options.find(o => o.id === mode)?.name || mode;
    const shortName = mode => ({ websocket: 'WebSocket อย่างเดียว', webrtc: 'WebRTC อย่างเดียว', both: 'WebRTC + WebSocket สำรอง' })[mode] || name(mode);
    const edgeLabel = p => p === 0 ? 'ปิด' : p === 100 && hasWs ? 'VPS เท่านั้น' : `${p}%`;
    const edgeDesc = p => p === 0 ? 'ไม่ใช้ VPS · ทุกแมตช์เล่นที่เครื่องหลักเหมือนเดิม'
      : p === 100 ? (hasWs ? 'ทุกแมตช์ใหม่เล่นบน VPS เท่านั้น · เครื่องหลักรับแมตช์ใหม่เฉพาะตอนที่ VPS ไม่ตอบทุกเครื่อง (สำรองชั่วคราว)'
        : 'ทุกแมตช์ใหม่ไปเล่นบน VPS · ตำแหน่งและการยิงไม่ผ่านเน็ตเครื่องหลัก')
      : `สุ่มประมาณ ${p} ใน 100 แมตช์ใหม่ไปเล่นบน VPS · ที่เหลือเล่นที่เครื่องหลัก · ใช้ลองก่อนเปิดทั้งหมด`;
    /** VPS + the way players connect, as the owner names the choices */
    const combo = mode => ({ websocket: 'VPS + WebSocket', webrtc: 'VPS + WebRTC', both: 'VPS + ทั้งคู่' })[mode] || 'VPS';
    const arrow = `<span style="color:var(--muted);font-size:16px;line-height:1">→</span>`;
    const step = (n, text) => `<span style="display:inline-grid;place-items:center;width:20px;height:20px;border-radius:50%;background:var(--panel-3);color:var(--bright);font-size:11px;font-weight:600">${n}</span><span style="color:var(--muted);font-size:12px">${text}</span>`;
    const vpsUsed = (mode, edge) => hasEdge && edge > 0 && (hasWs || mode !== 'websocket');
    const pageLabel = p => p === 0 ? 'ปิด' : `${p}%`;
    const pageDesc = p => p === 0 ? 'ปิด · ผู้เล่นทุกคนวิ่งผ่าน Cloudflare TURN ของค่ายเน็ตตัวเองก่อนถึง VPS (แบบเดิม)'
      : p === 100 ? 'ทุกแมตช์ VPS ใหม่: ผู้เล่นต่อตรงเข้า VPS ได้ ไม่ต้องอ้อมผ่าน Cloudflare · เน็ตไหนต่อตรงไม่ได้ จะผ่าน Cloudflare TURN เองเหมือนเดิม'
      : `สุ่มราว ${p} ใน 100 แมตช์ VPS ใหม่ให้ผู้เล่นต่อตรง · ที่เหลือผ่าน Cloudflare TURN แบบเดิม · ใช้เทียบปิงก่อนเปิดทั้งหมด`;

    el.innerHTML =
      `<div id="transportFlow" class="card" style="padding:14px 16px;margin-bottom:18px" role="status" aria-live="polite"></div>` +
      card({ title: '1 · ผู้เล่นต่อเข้ามาด้วยอะไร', desc: 'เลือกได้ 1 อย่าง · ทางรับส่งข้อมูลระหว่างเครื่องผู้เล่นกับเซิร์ฟเวอร์', ico: 'online', tone: 't-teal', body:
        `<div role="radiogroup" aria-label="ทางส่งข้อมูลแมตช์">${data.options.map(o =>
          `<label class="setting"><span class="grow"><b>${esc(o.name)}</b><small>${esc(o.description)}</small></span>
          <input type="radio" name="matchTransport" value="${esc(o.id)}" ${o.id === selected ? 'checked' : ''}></label>`).join('')}</div>` }) +
      card({ title: '2 · แมตช์ไปเล่นที่ไหน', desc: hasWs ? 'ตัวเสริมต่อจากข้อ 1 ใช้ได้ทุกแบบ · เซิร์ฟเวอร์แมตช์ (VPS) · ถ้า VPS ไม่ตอบทุกเครื่อง ใช้เครื่องหลักสำรอง'
        : 'ตัวเสริมต่อจากข้อ 1 · เซิร์ฟเวอร์แมตช์ (VPS) · ถ้า VPS ไม่ตอบ ใช้เครื่องหลักแทนเอง', ico: 'server', tone: 't-violet',
        cls: 'edge-step', body:
        `<div id="edgeWarn"></div>
        <div id="edgeLive" style="display:flex;flex-wrap:wrap;align-items:center;gap:8px;margin-bottom:14px"></div>
        <div style="display:flex;flex-wrap:wrap;align-items:center;gap:12px">
          <b style="font-size:13px">สัดส่วนแมตช์ใหม่ที่ไปเล่นบน VPS</b>
          <div class="seg" id="edgeSeg" role="radiogroup" aria-label="สัดส่วนแมตช์บน VPS">${data.edge.shares.map(p =>
            `<button type="button" role="radio" data-edge="${p}" aria-checked="${p === edgeSel}" class="${p === edgeSel ? 'on' : ''}">${esc(edgeLabel(p))}</button>`).join('')}</div>
        </div>
        <p id="edgeDesc" class="hint" style="margin-top:8px"></p>
        <p class="hint mt">ใช้กับแมตช์ที่เริ่มใหม่เท่านั้น แมตช์ที่กำลังเล่นอยู่ที่เดิมจนจบ · ไม่ต้องรีสตาร์ท</p>
        ${hasWs ? `<p class="hint">WebSocket: ผู้เล่นต่อตรงเข้า VPS (ชื่อ m1, m2 ... .shootingpoint.xyz) ไม่ผ่านเน็ตเครื่องหลัก · ทั้งคู่: ถ้า WebRTC ไม่ติด ลอง WebSocket ของ VPS ก่อน</p>
        <p class="hint">ผู้เล่นที่ต่อ VPS ไม่ได้เลย (หรือเปิดหน้าเกมเก่าค้างไว้) ยังเล่นต่อได้ผ่านเครื่องหลัก เป็นทางสุดท้าย</p>`
          : `<p class="hint">ใช้ได้เมื่อข้อ 1 เป็น WebRTC หรือทั้งคู่ · ผู้เล่นที่ตกไปใช้ WebSocket ยังส่งข้อมูลผ่านเครื่องหลัก</p>`}
        <p class="hint">ล็อกอิน ล็อบบี้ ร้านค้า ฐานข้อมูล การนับคิลและการแบน ทำที่เครื่องหลักเสมอ</p>
        ${hasPage ? `<div style="margin-top:16px;padding-top:14px;border-top:1px solid var(--panel-3)">
          <div style="display:flex;flex-wrap:wrap;align-items:center;gap:12px">
            <b style="font-size:13px">ผู้เล่นต่อตรงเข้า VPS (ไม่อ้อมผ่าน Cloudflare TURN)</b>
            <div class="seg" id="pageDirectSeg" role="radiogroup" aria-label="สัดส่วนแมตช์ VPS ที่ผู้เล่นต่อตรง">${data.edge.pageDirect.shares.map(p =>
              `<button type="button" role="radio" data-page="${p}" aria-checked="${p === pageSel}" class="${p === pageSel ? 'on' : ''}">${esc(pageLabel(p))}</button>`).join('')}</div>
          </div>
          <p id="pageDirectDesc" class="hint" style="margin-top:8px"></p>
          <p class="hint">มีผลเฉพาะแมตช์ WebRTC ที่เล่นบน VPS · ปิงลดลงสำหรับผู้เล่นที่เส้น Cloudflare ของค่ายเน็ตอ้อมไกล · ผู้เล่นจะเห็นที่อยู่ของ VPS (ซึ่งเปิดใน DNS อยู่แล้ว) · ที่อยู่ของเครื่องหลักยังซ่อนเหมือนเดิม</p>
        </div>` : ''}` }) +
      `<p class="hint mt">บันทึกแล้วใช้กับแมตช์ที่เริ่มใหม่ รวมถึงการเริ่มแมตช์ใหม่ในห้องเดิม · แมตช์ที่กำลังเล่นและผู้ที่เข้าไปสมทบใช้ค่าเดิมจนจบ</p>
       <p class="hint">“ทั้งคู่” ใช้ WebSocket สำรองเฉพาะตอนเชื่อมก่อนเข้าแมตช์ ไม่ส่งข้อมูลซ้ำสองทาง และไม่สลับทางกลางแมตช์เมื่อ WebRTC หลุด</p>
       <p class="hint">ค่าที่บันทึกยังอยู่หลังรีสตาร์ทเซิร์ฟเวอร์</p>`;

    /** where a new match goes with these choices, left to right */
    const flow = (mode, edge, page) => {
      const vpsOn = vpsUsed(mode, edge);
      const direct = vpsOn && hasPage && page > 0 && mode !== 'websocket'
        ? `<span class="tag green">ต่อตรง ${page === 100 ? 'ทุกแมตช์ VPS' : `${page}% ของแมตช์ VPS`}</span>` : '';
      const where = !hasEdge ? `<span class="tag">เครื่องหลัก</span>`
        : vpsOn ? (hasWs ? `<span class="tag violet">${esc(combo(mode))} · ${edge === 100 ? 'VPS เท่านั้น' : `${edge}% ของแมตช์`}</span>`
          : `<span class="tag violet">VPS ${edge === 100 ? 'ทุกแมตช์' : `${edge}% ของแมตช์`}</span>`) + (edge < 100 ? `<span class="tag">ที่เหลือ: เครื่องหลัก</span>` : '')
        : `<span class="tag">เครื่องหลัก</span>`;
      const fallback = vpsOn ? `<span style="color:var(--muted);font-size:12px;margin-left:6px">${hasWs ? 'ถ้า VPS ไม่ตอบทุกเครื่อง' : 'ถ้า VPS ไม่ตอบ'}</span>${arrow}<span class="tag">เครื่องหลัก${hasWs ? ' (สำรอง)' : ''}</span>` : '';
      return `<div style="display:flex;flex-wrap:wrap;align-items:center;gap:8px">
        ${step(1, 'ผู้เล่นต่อด้วย')}<span class="tag blue">${esc(shortName(mode))}</span>${arrow}
        ${step(2, 'แมตช์เล่นที่')}${where}${direct}${fallback}</div>`;
    };
    /** [RECRIADO] (2026-11-10) one VPS's match WebSockets: ready, or why not */
    const wsChip = v => {
      if (!hasWs || !v.ok) return '';
      if (v.match === false) return `<span class="chip">WebSocket ผู้เล่น: VPS ยังเป็นโค้ดเก่า · ใช้ได้หลังรีสตาร์ทครั้งถัดไป</span>`;
      if (!v.ws) return `<span class="chip">WebSocket ผู้เล่น: ยังไม่ได้ตั้งชื่อ (PB_MATCH_EDGE${v.n > 1 ? `_${esc(v.n)}` : ''}_WS)</span>`;
      return `<span class="chip">WebSocket ผู้เล่น: พร้อม · ${esc(String(v.ws).replace(/^wss?:\/\//, ''))} · ตัวรับ ${esc(v.matchHosts ?? 0)}</span>`;
    };
    // [RECRIADO] (2026-11-09, owner: "renting another machine") one row a VPS (`edges`); a game process from before several VPS answers
    // edgeLive / edgeNow for its one VPS, shown as before
    const live = () => {
      const e = data.edge, now = data.edgeNow || { rooms: 0, players: 0 };
      if (!hasEdge) return `<span class="tag">เลือกได้หลังรีสตาร์ทเซิร์ฟเวอร์ครั้งถัดไป</span><span class="hint">เซิร์ฟเวอร์ยังเป็นเวอร์ชันก่อนมีระบบนี้</span>`;
      if (!e.configured) return `<span class="tag">ยังไม่ได้ตั้งค่า VPS</span><span class="hint">deploy/edge/deploy.sh</span>`;
      const all = Array.isArray(data.edges) && data.edges.length ? data.edges : [{ ...(data.edgeLive || {}), rooms: now.rooms, players: now.players }];
      // [RECRIADO] (owner 2026-12-16 "ทำไมยังเหลือ VPS อ่ะ") the machine at home runs several match programs (10, 11, 12.. on one address): one row
      const ten = all.find(v => v.n === 10), home = ten?.address ? all.filter(v => v.n >= 10 && v.address === ten.address) : [];
      const sum = (list, k) => list.reduce((a, v) => a + (Number(v[k]) || 0), 0), up = home.filter(v => v.ok);
      const rows = home.length < 2 ? all : [...all.filter(v => !home.includes(v)), { ...(up[0] || ten), n: 10, ok: up.length > 0, ms: Math.max(0, ...up.map(v => Number(v.ms) || 0)),
        workers: sum(up, 'workers'), hosts: sum(up, 'hosts'), matchHosts: sum(up, 'matchHosts'), rooms: sum(home, 'rooms'), players: sum(home, 'players') }];
      const many = rows.length > 1;
      // matches still played to their end on a machine that takes no new ones (its address is out of the settings, so it has no row)
      const oldRooms = now.rooms - sum(rows, 'rooms'), oldPlayers = now.players - sum(rows, 'players');
      return rows.map(v => {
        // [RECRIADO] (owner 2026-12-16; named NODE 1 since 12-17, LOCAL 1 before) machine 10 is the owner's own one at home, not a rented VPS
        const label = v.n === 10 ? 'NODE 1' : v.n ? `VPS ${v.n}` : 'VPS';
        const state = v.ok ? `<span class="tag green">● ${esc(label)} ออนไลน์ · ตอบใน ${esc(v.ms)} ms</span>`
          : `<span class="tag red">● ${esc(label)} ออฟไลน์ · ${many ? 'แมตช์ใหม่ไปเครื่องที่ออนไลน์' : 'แมตช์ใหม่ใช้เครื่องหลัก'}</span>`;
        const parts = v.ok ? `<span class="chip">ตัวประมวลผลแมตช์ ${esc(v.workers)}</span><span class="chip">ตัวรับส่ง UDP ${esc(v.hosts)}</span>${wsChip(v)}` : '';
        return `<div style="display:flex;flex-wrap:wrap;align-items:center;gap:8px;width:100%">${state}${parts}` +
          `<span class="chip">ตอนนี้บน ${esc(label)}: ${esc(v.rooms ?? 0)} แมตช์ · ${esc(v.players ?? 0)} คน</span>${v.address ? `<span class="hint">${esc(v.address)}</span>` : ''}</div>`;
      }).join('') + (many ? `<div class="hint" style="width:100%">มีเครื่องแมตช์ ${rows.length} เครื่อง · แมตช์ใหม่ไปเครื่องที่มีคนน้อยกว่า · รวมตอนนี้ ${esc(now.rooms)} แมตช์ · ${esc(now.players)} คน</div>` : '') +
        (oldRooms > 0 ? `<div class="hint" style="width:100%">ห้องเก่าบนเครื่องที่พักไว้ ยังเล่นไม่จบ ${esc(oldRooms)} แมตช์ · ${esc(Math.max(0, oldPlayers))} คน · ไม่มีห้องใหม่ไปที่นั่น</div>` : '');
    };
    /** [RECRIADO] (2026-11-10, owner: "use home as backup") red while the saved choice wants a VPS and none can take the match: home carries it */
    const warn = () => {
      if (!hasWs || !data.edge.configured || edgeSaved === 0) return '';
      const box = text => `<div class="tag red" style="display:block;white-space:normal;line-height:1.5;padding:8px 12px;margin-bottom:12px">${text}</div>`;
      if (!data.edge.ready) return box('● VPS ไม่ตอบทุกเครื่อง · แมตช์ใหม่เล่นที่เครื่องหลักชั่วคราว (สำรอง) จนกว่า VPS จะกลับมา');
      if (saved === 'websocket' && !data.edge.websocket) return box('● ยังไม่มี VPS ที่รับ WebSocket ผู้เล่นได้ · แมตช์ WebSocket ใหม่เล่นที่เครื่องหลักชั่วคราว (สำรอง)');
      return '';
    };
    const paint = () => {
      const changed = selected !== saved || edgeSel !== edgeSaved || pageSel !== pageSaved;
      $('#transportFlow', el).innerHTML =
        `<div style="font-size:12px;color:var(--muted);margin-bottom:8px">${changed ? 'ที่เลือกไว้ · <b style="color:var(--warn)">ยังไม่บันทึก</b>' : 'แมตช์ใหม่ตอนนี้'}</div>` +
        flow(selected, edgeSel, pageSel) +
        (changed ? `<div style="font-size:12px;color:var(--muted);margin-top:8px">ที่บันทึกอยู่: ${esc(shortName(saved))}${hasEdge ? ` · VPS ${esc(edgeLabel(edgeSaved))}` : ''}${hasPage ? ` · ต่อตรง ${esc(pageLabel(pageSaved))}` : ''}</div>` : '');
      $('#edgeWarn', el).innerHTML = warn();
      $('#edgeLive', el).innerHTML = live();
      $('#edgeDesc', el).textContent = hasEdge ? edgeDesc(edgeSel) + (!hasWs && selected === 'websocket' && edgeSel > 0 ? ' · แต่ข้อ 1 เป็น WebSocket อย่างเดียว จึงไม่ส่งแมตช์ไป VPS' : '') : '';
      if (hasPage) {
        $('#pageDirectDesc', el).textContent = pageDesc(pageSel) + (pageSel > 0 && (edgeSel === 0 || selected === 'websocket')
          ? ' · ตอนนี้ยังไม่มีผล เพราะไม่มีแมตช์ WebRTC บน VPS' : '');
        $$('#pageDirectSeg button', el).forEach(b => {
          const p = Number(b.dataset.page), on = p === pageSel;
          b.classList.toggle('on', on); b.setAttribute('aria-checked', String(on));
          b.disabled = busy || (!data.edge.configured && p > 0);
        });
      }
      $('#transportSave', acts).disabled = busy || !changed;
      $$('input[name="matchTransport"]', el).forEach(input => { input.disabled = busy; });
      $$('#edgeSeg button', el).forEach(b => {
        const p = Number(b.dataset.edge), on = p === edgeSel;
        b.classList.toggle('on', on); b.setAttribute('aria-checked', String(on));
        b.disabled = busy || (!data.edge.configured && p > 0);
      });
    };
    el.onchange = event => {
      if (event.target.matches('input[name="matchTransport"]')) { selected = event.target.value; paint(); }
    };
    el.onclick = event => {
      const b = event.target.closest('#edgeSeg button');
      if (b && !b.disabled) { edgeSel = Number(b.dataset.edge); paint(); }
      const pb = event.target.closest('#pageDirectSeg button');
      if (pb && !pb.disabled) { pageSel = Number(pb.dataset.page); paint(); }
    };
    $('#transportSave', acts).onclick = async event => {
      const body = {};
      if (selected !== saved) body.mode = selected;
      if (edgeSel !== edgeSaved) body.edge = edgeSel;
      if (hasPage && pageSel !== pageSaved) body.pageDirect = pageSel;
      busy = true; paint();
      await act(event.currentTarget, () => api('/api/settings/match-transport', { method: 'POST', body }), result => {
        data = result; saved = result.mode; edgeSaved = result.edge.percent; edgeSel = edgeSaved; selected = saved;
        if (hasPage && result.edge.pageDirect) { pageSaved = result.edge.pageDirect.percent; pageSel = pageSaved; }
      });
      busy = false; paint();
    };
    // the VPS status refreshes while this page is open
    const timer = hasEdge && setInterval(async () => {
      if (!el.isConnected) { clearInterval(timer); return; }
      if (busy) return;
      try {
        const fresh = await api('/api/settings/match-transport');
        data.edgeLive = fresh.edgeLive; data.edgeNow = fresh.edgeNow; data.edges = fresh.edges;
        data.edge = { ...data.edge, ready: fresh.edge.ready, configured: fresh.edge.configured, websocket: fresh.edge.websocket };
        paint();
      } catch { /* next tick */ }
    }, 5000);
    paint();
  });
})();

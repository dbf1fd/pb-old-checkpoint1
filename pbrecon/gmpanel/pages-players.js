'use strict';
// Pages: home, player list, rankings, one player (action tiles), send gifts, new-player kit.
(() => {
  const G = window.GM;
  const { R, $, $$, view, state, api, esc, fmt, dt, debounce, toast, act, modal, formModal, every, busyTyping, icon, card, numBox, tiles, empty, loading,
    switchBox, seg, tag, charaHp, tbl, rankIcon, catName, itemName, itemPic, itemSearch, itemGrant, playerPicker, itemBrowser, basket, loginText, whereText, accessTag, statusTags,
    playerName, who, itemState, logTable, REPORT_TYPES, uptime, setQuery, goPlayer, ACTIONS, can } = G;

  // ------------------------------------------------------------------ player list

  const FILTERS = [['all', 'ทุกคน'], ['online', 'ออนไลน์'], ['staff', 'GM / MOD'], ['banned', 'ถูกแบน'], ['muted', 'ปิดแชต']];

  G.page('players/list', async ({ el, params }) => {
    const q = state.playerQuery;
    if (FILTERS.some(f => f[0] === params.get('filter'))) { q.filter = params.get('filter'); q.page = 0; }
    el.innerHTML = `<div class="toolbar"><label class="search">${icon('search')}<input type="search" id="pq" placeholder="พิมพ์ชื่อในเกม ชื่อบัญชี หรือ ID" value="${esc(q.q)}"></label>
        <span id="pf">${seg(FILTERS, q.filter, 'f')}</span></div><div id="plist">${loading}</div>`;
    const load = async quiet => {
      let data;
      try { data = await api(`/api/players?q=${encodeURIComponent(q.q)}&filter=${q.filter}&page=${q.page}`); }
      catch (e) { if (!quiet && $('#plist')) $('#plist').innerHTML = `<div class="err-box">${esc(e.message)}</div>`; return; }
      const list = $('#plist'); if (!list) return;
      const pagesN = Math.max(1, Math.ceil(data.total / data.size));
      list.innerHTML = data.rows.length ? card({ flush: true, body: tbl('<th>ผู้เล่น</th><th>ยศ</th><th class="r">Gold</th><th class="r">Cash</th><th class="r">Diamond</th><th>สถานะ</th><th>อยู่ที่ / เข้าเกมล่าสุด</th><th></th>',
          data.rows.map(p => `<tr class="go-row" data-player="${p.id}"><td>${who(p, `${esc(p.username)} · ID ${p.id}`)}</td>
            <td class="small">${esc(R.name(p.rank))}<div class="muted">EXP ${fmt(p.exp)}</div></td>
            <td class="r tn">${fmt(p.gold)}</td><td class="r tn">${fmt(p.cash)}</td><td class="r tn">${fmt(p.diamonds)}</td><td>${statusTags(p)}</td>
            <td class="small muted">${p.online ? esc(whereText(p.online)) : esc(loginText(p.lastLogin))}</td>
            <td class="r"><a class="btn sm go" href="#/player/${p.id}">จัดการ</a></td></tr>`).join('')) }) +
          `<div class="pager"><span class="muted">${fmt(data.total)} คน · หน้า ${data.page + 1} จาก ${pagesN}</span>
            <button type="button" class="btn sm" data-pg="${data.page - 1}" ${data.page <= 0 ? 'disabled' : ''}>‹ ก่อนหน้า</button>
            <button type="button" class="btn sm" data-pg="${data.page + 1}" ${data.page + 1 >= pagesN ? 'disabled' : ''}>ถัดไป ›</button></div>`
        : card({ body: empty(q.q || q.filter !== 'all' ? 'ไม่พบผู้เล่นตามที่ค้นหา' : 'ยังไม่มีบัญชีผู้เล่น', 'players') });
    };
    $('#pq').oninput = debounce(() => { q.q = $('#pq').value.trim(); q.page = 0; load(); }, 300);
    if (q.q) $('#pq').focus();
    el.onclick = e => {
      const f = e.target.closest('[data-f]');
      if (f) { q.filter = f.dataset.f; q.page = 0; $$('#pf [data-f]').forEach(x => x.classList.toggle('on', x === f)); setQuery('players/list', q.filter === 'all' ? '' : 'filter=' + q.filter); load(); return; }
      const pg = e.target.closest('[data-pg]'); if (pg) { q.page = Number(pg.dataset.pg); load(); return; }
      goPlayer(e);
    };
    await load();
    every(8000, () => { if (!busyTyping()) load(true); });
  });

  // ------------------------------------------------------------------ rankings

  const TOP_BY = [['exp', 'EXP'], ['kills', 'คิล'], ['wins', 'ชนะ'], ['gold', 'Gold'], ['cash', 'Cash'], ['diamonds', 'Diamond'], ['tags', 'Tags']];
  G.page('players/top', async ({ el, params }) => {
    let by = TOP_BY.some(t => t[0] === params.get('by')) ? params.get('by') : 'exp';
    el.innerHTML = `<div class="toolbar"><span class="muted">เรียงตาม</span><span id="tby">${seg(TOP_BY, by, 'by')}</span></div><div id="tlist">${loading}</div>`;
    const load = async () => {
      const rows = await api(`/api/top?by=${by}`);
      if (!$('#tlist')) return;
      $('#tlist').innerHTML = rows.length ? card({ flush: true, body: tbl(`<th class="r">อันดับ</th><th>ผู้เล่น</th><th>ยศ</th><th class="r">${esc(TOP_BY.find(x => x[0] === by)[1])}</th>`,
        rows.map((p, i) => `<tr class="go-row" data-player="${p.id}"><td class="r tn"><b>${i + 1}</b></td><td>${who(p, `${esc(p.username)} · ID ${p.id}`)}</td>
          <td class="small">${esc(R.name(p.rank))} ${accessTag(p.access)}</td><td class="r tn"><b>${fmt(p[by])}</b></td></tr>`).join('')) })
        : card({ body: empty('ยังไม่มีผู้เล่นที่ตั้งชื่อในเกม', 'trophy') });
    };
    el.onclick = e => {
      const b = e.target.closest('[data-by]');
      if (b) { by = b.dataset.by; $$('#tby [data-by]').forEach(x => x.classList.toggle('on', x === b)); setQuery('players/top', 'by=' + by); load().catch(err => toast(err.message, true)); return; }
      goPlayer(e);
    };
    await load();
  });

  // ------------------------------------------------------------------ one player

  // the last field: the GM right the tab needs (game-server/src/gm/users.ts)
  const ALL_TABS = [
    ['overview', 'ดูข้อมูล', 'user', 't-blue', 'บัญชี สถิติ ของที่ใส่', 'players'],
    ['items', 'ไอเทม', 'gift', 't-green', 'ให้ไอเทม เพิ่มวัน ลบ', 'give'],
    ['money', 'เงิน', 'coin', 't-amber', 'ให้ / หัก Gold Cash Tags', 'give'],
    ['rank', 'ยศ / EXP', 'star', 't-violet', 'เปลี่ยนยศ ตั้ง EXP', 'profile'],
    ['punish', 'ลงโทษ', 'ban', 't-red', 'แบน ปิดแชต', 'punish'],
    ['account', 'บัญชี', 'key', 't-teal', 'สิทธิ์ GM ชื่อ รหัสผ่าน ลบบัญชี', ['profile', 'wipe']],
    ['history', 'ประวัติ GM', 'history', 't-gray', 'GM ทำอะไรกับคนนี้', 'players']
  ];
  let TABS = ALL_TABS;
  const onPlayerPage = id => location.hash.startsWith(`#/player/${id}`);

  G.page('player', async ({ parts }) => {
    const id = String(parts[1] || '');
    if (!/^\d+$/.test(id)) { location.hash = '#/players/list'; return; }
    TABS = ALL_TABS.filter(t => [].concat(t[5]).some(can));
    const tab = parts[2];
    if (tab && TABS.some(t => t[0] === tab)) state.playerTab = tab;
    else if (!state.player || state.player.id !== id) state.playerTab = 'overview';
    if (!TABS.some(t => t[0] === state.playerTab)) state.playerTab = 'overview';
    state.player = await api(`/api/players/${id}`);
    renderPlayer();
    every(10000, async () => {
      try {
        const p = await api(`/api/players/${id}`);
        if (!state.player || state.player.id !== id || !onPlayerPage(id)) return;
        const key = x => JSON.stringify([x.online, x.rank, x.gold, x.cash, x.tags, x.diamonds, x.exp, x.access, x.inventory.length, x.bannedUntil, x.mutedUntil, x.nickname]);
        const changed = key(p) !== key(state.player);
        state.player = p;
        if (changed) renderHead();
      } catch (e) { /* background refresh */ }
    });
  });

  async function reloadPlayer() {
    if (!state.player) return;
    const p = await api(`/api/players/${state.player.id}`);
    if (!onPlayerPage(p.id)) return;
    state.player = p;
    renderPlayer();
  }

  function renderPlayer() {
    const p = state.player;
    document.title = `${playerName(p)} · PB GM Control`;
    view.innerHTML = `<a href="#/players/list" class="back">${icon('back')}กลับไปรายชื่อผู้เล่น</a><div id="phead"></div>
      <div class="ask" style="margin-top:18px">เลือกงานที่จะทำกับผู้เล่นคนนี้</div><div id="ptiles"></div><div id="ptab"></div>`;
    renderHead();
    const drawTiles = () => { $('#ptiles').innerHTML = tiles(TABS.map(([k, label, ico, tone, desc]) => ({ data: `data-tab="${k}"`, ico, tone, title: label, desc, on: k === state.playerTab })), 'acttiles'); };
    drawTiles();
    $('#ptiles').onclick = e => {
      const b = e.target.closest('[data-tab]'); if (!b) return;
      state.playerTab = b.dataset.tab;
      drawTiles();
      setQuery(`player/${p.id}/${state.playerTab}`);
      renderTab();
    };
    renderTab();
  }

  function renderHead() {
    const p = state.player;
    const head = $('#phead'); if (!head) return;
    head.innerHTML = `<section class="card"><div class="profile">${rankIcon(p.rank, 'lg')}
        <div class="grow"><h1>${esc(p.nickname || '(ยังไม่ตั้งชื่อ)')} ${statusTags(p)}</h1>
        <div class="meta"><span>ID ${p.id}</span><span>${p.discord ? `Discord ${esc(p.discord.name || p.discord.id)}` : `บัญชี ${esc(p.username)}`}</span><span>${esc(R.name(p.rank))}</span>
          <span>${p.online ? esc(whereText(p.online)) : 'เข้าเกมล่าสุด ' + esc(loginText(p.lastLogin))}</span></div></div>
        <div class="acts">
          ${can('message') ? `<button type="button" class="btn" data-head="message">${icon('mail')}ส่งจดหมาย</button>` : ''}
          ${can('punish') ? `<button type="button" class="btn bad" data-head="kick" ${p.online ? '' : 'disabled title="ผู้เล่นออฟไลน์"'}>${icon('door')}เตะออกจากเกม</button>` : ''}
          <button type="button" class="btn sq" data-head="refresh" title="รีเฟรช" aria-label="รีเฟรช">${icon('refresh')}</button></div></div>
      <div class="money">
        <div><span>EXP</span><b>${fmt(p.exp)}</b></div><div><span>Gold</span><b>${fmt(p.gold)}</b></div>
        <div><span>Cash</span><b>${fmt(p.cash)}</b></div><div><span>Diamond</span><b>${fmt(p.diamonds)}</b></div><div><span>Tags</span><b>${fmt(p.tags)}</b></div>
        <div><span>ไอเทม</span><b>${fmt(p.inventory.length)} ชิ้น</b></div>
        ${p.stats ? `<div><span>แมตช์ / ชนะ</span><b>${fmt(p.stats.matches)} / ${fmt(p.stats.wins)}</b></div><div><span>คิล / ตาย</span><b>${fmt(p.stats.kills)} / ${fmt(p.stats.deaths)}</b></div>` : ''}
      </div></section>`;
    head.onclick = async e => {
      const b = e.target.closest('[data-head]'); if (!b) return;
      if (b.dataset.head === 'refresh') { await reloadPlayer(); return; }
      if (b.dataset.head === 'kick') {
        if (await modal({ title: `เตะ ${playerName(p)} ออกจากเกม?`, text: 'หลุดออกทันที แต่ไม่ได้แบน เข้าเกมใหม่ได้', ok: 'เตะออก', danger: true }))
          await act(b, () => api(`/api/players/${p.id}/kick`, { method: 'POST', body: {} }), reloadPlayer);
        return;
      }
      if (b.dataset.head === 'message') {
        const text = await modal({ title: `ส่งจดหมายถึง ${playerName(p)}`, text: 'เข้ากล่องจดหมายในเกม (ออนไลน์อยู่จะเห็นทันที)', ok: 'ส่งจดหมาย', input: { type: 'textarea', max: 200, placeholder: 'พิมพ์ข้อความ…' } });
        if (text && text.trim()) await act(b, () => api(`/api/players/${p.id}/message`, { method: 'POST', body: { text } }));
      }
    };
  }

  function renderTab() {
    const el = $('#ptab');
    el.onclick = null; el.onchange = null; el.oninput = null;
    ({ overview: tabOverview, rank: tabRank, items: tabItems, money: tabMoney, punish: tabPunish, account: tabAccount, history: tabHistory })[state.playerTab](el);
  }

  function tabOverview(el) {
    const p = state.player;
    const ip = (p.online && p.online.ip) || (p.ip && p.ip !== '0' ? p.ip : '-');
    el.innerHTML = `<div class="cols2"><div class="stack">
      ${card({ title: 'บัญชี', ico: 'user', tone: 't-blue', body: `<dl class="kv">
        <dt>ชื่อบัญชี</dt><dd>${esc(p.username)}</dd><dt>อีเมล</dt><dd>${esc(p.email || '-')}</dd><dt>IP ล่าสุด</dt><dd>${esc(ip)}</dd>
        <dt>แคลน</dt><dd>${esc(p.clan || '-')}</dd><dt>สมัครเมื่อ</dt><dd>${esc(dt(p.createdAt) || '-')}</dd>
        <dt>เข้าเกมล่าสุด</dt><dd>${esc(loginText(p.lastLogin))}</dd><dt>จดหมายในกล่อง</dt><dd>${fmt(p.messages)} / 100</dd></dl>` })}
      ${card({ title: 'สถิติการเล่น', ico: 'chart', tone: 't-orange', body: p.stats ? `<dl class="kv">
        <dt>แมตช์</dt><dd>${fmt(p.stats.matches)}</dd><dt>ชนะ / แพ้</dt><dd>${fmt(p.stats.wins)} / ${fmt(p.stats.loses)}</dd>
        <dt>คิล / ตาย</dt><dd>${fmt(p.stats.kills)} / ${fmt(p.stats.deaths)}${p.stats.deaths ? ` (K/D ${(p.stats.kills / p.stats.deaths).toFixed(2)})` : ''}</dd>
        <dt>เฮดช็อต</dt><dd>${fmt(p.stats.headshots)}</dd><dt>แอสซิสต์</dt><dd>${fmt(p.stats.assists)}</dd></dl>` : empty('ยังไม่เคยเล่นแมตช์', 'chart') })}
      ${card({ title: `ตัวละคร (${p.characters.length})`, ico: 'players', tone: 't-gray', flush: true, body: p.characters.length ? tbl('', p.characters.map(c => `<tr>
        <td><div class="who">${itemPic(c.id, 6)}<div><b>${esc(c.name)}</b><small>รหัส ${c.id} · ช่อง ${c.slot + 1}</small></div></div></td></tr>`).join('')) : empty('ยังไม่มีตัวละคร', 'user') })}
      ${(p.nicknames || []).length ? card({ title: 'ประวัติเปลี่ยนชื่อ', ico: 'history', tone: 't-gray', flush: true, body: tbl('', p.nicknames.map(n => `<tr>
        <td class="small muted tn nw">${esc(dt(n.at))}</td><td>${esc(n.from || '(ว่าง)')} → <b>${esc(n.to)}</b></td><td class="small muted">${esc(n.by)}</td></tr>`).join('')) }) : ''}
    </div><div class="stack">
      ${card({ title: 'ของที่ใส่อยู่', ico: 'shield', tone: 't-gray', flush: true, body: p.equipment.length ? tbl('', p.equipment.map(eq => `<tr><td class="small muted nw">${esc(eq.label || eq.slot)}</td>
        <td><div class="who">${itemPic(eq.id)}<div><b>${esc(eq.name)}</b><small>${eq.id}</small></div></div></td></tr>`).join('')) : empty('ยังไม่มีข้อมูล', 'shield') })}
    </div></div>`;
  }

  function tabRank(el) {
    const p = state.player;
    const valid = new Set(state.rankInfo.valid.filter(R.isGameRank));
    const expOf = r => state.rankInfo.exp[String(r)];
    const cur = expOf(p.rank);
    let chosen = null;
    el.innerHTML = card({ title: 'EXP', desc: cur ? `ยศนี้เริ่มที่ ${fmt(cur.total)} EXP · ต้องการอีก ${fmt(cur.next)} เพื่อเลื่อนยศ` : '', ico: 'chart', tone: 't-violet', body: `<div class="row">
        <span class="grow">ตอนนี้มี <b class="tn">${fmt(p.exp)}</b> EXP</span>
        <input type="number" id="mexp" class="n" min="0" value="${p.exp}" style="width:200px"><button type="button" class="btn go" id="msaveexp">บันทึก EXP</button></div>` }) +
      `<div class="mt">${card({ title: 'เปลี่ยนยศ', desc: 'กดเลือกยศใหม่ แล้วกด “เปลี่ยนยศ” ที่แถบด้านล่าง', ico: 'star', tone: 't-violet', body: `<div class="rank-groups">${R.groups.map(group => {
        const ranks = R.list.filter(rank => group.members.includes(rank.group) && valid.has(rank.id));
        if (!ranks.length) return '';
        return `<div class="rank-group"><h3>${esc(group.title)}</h3><div class="rank-grid">${ranks.map(rank => `<button type="button" class="rank-tile ${rank.id === p.rank ? 'current' : ''}" data-rank="${rank.id}">
          ${rankIcon(rank.id, 'md')}<b>${esc(R.name(rank.id))}</b><small>ยศ ${rank.id}${rank.id === p.rank ? ' · ปัจจุบัน' : ''}</small></button>`).join('')}</div></div>`;
      }).join('')}</div>` })}</div><div class="savebar hidden" id="rankBar"></div>`;
    el.insertAdjacentHTML('beforeend', card({title:'ฉายา',desc:'ปลดล็อกฉายาทั้งหมดของผู้เล่นนี้ พร้อมอัปเดตให้บัญชีที่ออนไลน์',body:'<button type="button" class="btn go" id="unlockTitles">ปลดล็อกฉายาทั้งหมด</button>'}));
    $('#unlockTitles',el).onclick=async e=>{ if(await modal({title:`ปลดล็อกฉายาทั้งหมดให้ ${p.nickname}?`,ok:'ปลดล็อก'})) await act(e.target,()=>api(`/api/players/${p.id}/titles`,{method:'POST',body:{}}),reloadPlayer); };
    const bar = $('#rankBar', el);
    $('#msaveexp', el).onclick = e => act(e.target, () => api(`/api/players/${p.id}/exp`, { method: 'POST', body: { exp: Number($('#mexp', el).value) || 0 } }), reloadPlayer);
    el.onclick = async e => {
      const tile = e.target.closest('[data-rank]');
      if (tile) {
        chosen = Number(tile.dataset.rank);
        $$('.rank-tile', el).forEach(t => t.classList.toggle('selected', t === tile));
        const ex = expOf(chosen);
        bar.classList.remove('hidden');
        bar.innerHTML = `${rankIcon(p.rank, 'md')}<span>→</span>${rankIcon(chosen, 'md')}<div><b>${esc(R.name(chosen))}</b><div class="small muted">ยศ ${chosen}</div></div>
          <label class="check small"><input type="checkbox" id="syncExp" ${ex ? 'checked' : 'disabled'}> ปรับ EXP ให้ตรงยศ${ex ? ` (${fmt(ex.total)})` : ''}</label>
          <span class="grow"></span><button type="button" class="btn plain" data-cancel>ยกเลิก</button><button type="button" class="btn go" data-apply>เปลี่ยนยศ</button>`;
        return;
      }
      if (e.target.closest('[data-cancel]')) { chosen = null; bar.classList.add('hidden'); $$('.rank-tile', el).forEach(t => t.classList.remove('selected')); return; }
      const apply = e.target.closest('[data-apply]');
      if (apply && chosen != null) await act(apply, () => api(`/api/players/${p.id}/rank`, { method: 'POST', body: { rank: chosen, syncExp: !!($('#syncExp', el) || {}).checked } }), reloadPlayer);
    };
  }

  function tabMoney(el) {
    const p = state.player;
    let mode = 'add';
    el.innerHTML = `<div class="grid g2">
      ${card({ title: 'ให้หรือหักเงิน', desc: 'ใส่เฉพาะช่องที่ต้องการ ช่องที่ว่างจะไม่เปลี่ยน', ico: 'coin', tone: 't-amber', body: `<div class="stack s">
        <div id="mmode">${seg([['add', 'เพิ่ม / หัก จากยอดเดิม'], ['set', 'ตั้งเป็นยอดใหม่']], mode, 'm')}</div>
        <div class="form f3">
          <label class="field"><span>Gold <small>มี ${fmt(p.gold)}</small></span><input type="number" class="n" id="mgold" placeholder="ไม่เปลี่ยน"></label>
          <label class="field"><span>Cash <small>มี ${fmt(p.cash)}</small></span><input type="number" class="n" id="mcash" placeholder="ไม่เปลี่ยน"></label>
          <label class="field"><span>Diamond <small>มี ${fmt(p.diamonds)}</small></span><input type="number" class="n" id="mdiamonds" step="1" placeholder="ไม่เปลี่ยน"></label>
          <label class="field"><span>Tags <small>มี ${fmt(p.tags)}</small></span><input type="number" class="n" id="mtags" placeholder="ไม่เปลี่ยน"></label></div>
        <p class="hint" id="mhint">ใส่ตัวเลขติดลบเพื่อหักออก เช่น -5000</p><p class="hint">Diamond balance only. Purchases and other uses are not enabled yet.</p>
        <div><button type="button" class="btn go lg" id="msave">${icon('check')}บันทึก</button></div></div>` })}
      ${card({ title: 'เติมด่วน', desc: 'กดปุ่มเดียว เพิ่มให้ทันที', ico: 'gift', tone: 't-green', body: `<div class="chips-pick" id="mquick">
          <button type="button" class="btn" data-q='{"gold":100000}'>+100,000 Gold</button><button type="button" class="btn" data-q='{"gold":1000000}'>+1,000,000 Gold</button>
          <button type="button" class="btn" data-q='{"cash":10000}'>+10,000 Cash</button><button type="button" class="btn" data-q='{"cash":100000}'>+100,000 Cash</button>
          <button type="button" class="btn" data-q='{"diamonds":100}'>+100 Diamond</button><button type="button" class="btn" data-q='{"diamonds":1000}'>+1,000 Diamond</button>
          <button type="button" class="btn" data-q='{"tags":100}'>+100 Tags</button></div>` })}</div>`;
    $('#mmode', el).onclick = e => {
      const b = e.target.closest('[data-m]'); if (!b) return;
      mode = b.dataset.m;
      $$('#mmode [data-m]', el).forEach(x => x.classList.toggle('on', x === b));
      $('#mhint', el).textContent = mode === 'add' ? 'ใส่ตัวเลขติดลบเพื่อหักออก เช่น -5000' : 'ตัวเลขในช่องจะกลายเป็นยอดใหม่ของผู้เล่น';
    };
    const num = id => { const v = $(id, el).value.trim(); return v === '' ? null : Number(v); };
    $('#msave', el).onclick = e => {
      const body = { gold: num('#mgold'), cash: num('#mcash'), tags: num('#mtags'), diamonds: num('#mdiamonds'), mode };
      if (body.gold == null && body.cash == null && body.tags == null && body.diamonds == null) { toast('ใส่ตัวเลขอย่างน้อยหนึ่งช่อง', true); return; }
      act(e.target.closest('button'), () => api(`/api/players/${p.id}/currency`, { method: 'POST', body }), reloadPlayer);
    };
    $('#mquick', el).onclick = e => {
      const b = e.target.closest('[data-q]'); if (!b) return;
      act(b, () => api(`/api/players/${p.id}/currency`, { method: 'POST', body: { ...JSON.parse(b.dataset.q), mode: 'add' } }), reloadPlayer);
    };
  }

  function tabItems(el) {
    const p = state.player;
    el.innerHTML = `<div class="give">
        <div class="give-main">${card({ title: 'ให้ไอเทม', desc: 'กดที่ไอเทมเพื่อใส่ตะกร้า แล้วกดให้ครั้งเดียว — ออนไลน์อยู่ก็เข้ากระเป๋าทันที', ico: 'gift', tone: 't-green', body: '<div id="grant"></div>' })}</div>
        <aside class="give-side" id="pbasket"></aside>
      </div>
      <div class="mt">${card({ title: 'กระเป๋า', ico: 'box', tone: 't-gray', id: 'invCard', flush: true, acts: `<label class="search">${icon('search')}<input type="search" id="invq" placeholder="ค้นหาในกระเป๋า"></label>
          <select id="invc"></select>`, body: '<div id="invlist"></div>' })}</div>`;
    const bk = basket($('#pbasket', el), {
      verb: 'ให้',
      target: () => ({ label: playerName(p), count: 1 }),
      send: line => api(`/api/players/${p.id}/items`, { method: 'POST', body: { itemId: line.item.id, mode: line.mode, amount: line.mode === 'permanent' ? 1 : line.amount } }),
      after: async () => { await refreshInventory(); }
    });
    const browser = itemBrowser($('#grant', el), { onPick: item => bk.addItem(item), isPicked: bk.has });
    bk.onChange(() => browser.mark());
    const fillClasses = () => {
      const sel = $('#invc', el), keep = sel.value;
      const classes = [...new Set(state.player.inventory.map(i => i.cls))].sort((a, b) => a - b);
      sel.innerHTML = `<option value="0">ทุกหมวด</option>${classes.map(c => `<option value="${c}">${esc(catName(c))}</option>`).join('')}`;
      if (classes.includes(Number(keep))) sel.value = keep;
      $('#invCard h2').textContent = `กระเป๋า (${fmt(state.player.inventory.length)} ชิ้น)`;
    };
    const draw = () => {
      const inv = state.player.inventory;
      const q = $('#invq', el).value.trim().toLowerCase(), c = Number($('#invc', el).value);
      const rows = inv.filter(i => (!c || i.cls === c) && (!q || String(i.id).includes(q) || (i.name || '').toLowerCase().includes(q)));
      $('#invlist', el).innerHTML = rows.length ? tbl('<th>ไอเทม</th><th>สถานะ</th><th class="r">ทำอะไรได้</th>', rows.map(i => `<tr>
          <td><div class="who">${itemPic(i.id, i.cls)}<div><b>${esc(itemName(i))}</b><small>${i.id} · ${esc(catName(i.cls))}</small></div></div></td>
          <td><span class="tags">${itemState(i)}${i.shown === false ? tag('เกมไม่แสดง', 'amber') : ''}</span></td>
          <td class="r"><div class="row nw end">
            ${i.equip !== 3 && !(i.equip === 1 && i.count < 3600) ? `<button type="button" class="btn sm" data-ext="${i.objectId}">${icon('plus')}เพิ่มวัน</button>` : ''}
            ${i.equip === 1 && i.count < 3600 ? `<button type="button" class="btn sm" data-units="${i.objectId}">${icon('pencil')}จำนวน</button>` : ''}
            ${i.equip !== 3 ? `<button type="button" class="btn sm good" data-perm="${i.objectId}">ทำให้ถาวร</button>` : ''}
            <button type="button" class="btn sm bad" data-del="${i.objectId}">${icon('trash')}ลบ</button></div></td></tr>`).join(''))
        : empty(inv.length ? 'ไม่พบไอเทมตามที่ค้นหา' : 'กระเป๋าว่าง', 'box');
    };
    // after a change only the bag and the header numbers are redrawn, so a half-sent basket stays as it is
    const refreshInventory = async () => {
      const fresh = await api(`/api/players/${p.id}`);
      if (!onPlayerPage(p.id) || state.playerTab !== 'items') return;
      state.player = fresh;
      renderHead();
      fillClasses();
      draw();
    };
    $('#invq', el).oninput = draw;
    $('#invc', el).onchange = draw;
    fillClasses();
    draw();
    $('#invlist', el).onclick = async e => {
      const b = e.target.closest('button'); if (!b) return;
      const objectId = b.dataset.ext || b.dataset.units || b.dataset.perm || b.dataset.del;
      const item = state.player.inventory.find(i => String(i.objectId) === objectId); if (!item) return;
      const path = `/api/players/${p.id}/items/${objectId}`;
      if (b.dataset.del) {
        if (await modal({ title: `ลบ ${itemName(item)}?`, text: 'หายจากกระเป๋าทันที ถ้าใส่อยู่จะเปลี่ยนเป็นของพื้นฐานให้', ok: 'ลบไอเทม', danger: true }))
          await act(b, () => api(path, { method: 'DELETE' }), refreshInventory);
      } else if (b.dataset.perm) {
        await act(b, () => api(path, { method: 'POST', body: { action: 'permanent', value: 0 } }), refreshInventory);
      } else if (b.dataset.ext) {
        const days = await modal({ title: `เพิ่มวันให้ ${itemName(item)}`, text: 'ใส่จำนวนวันที่จะเพิ่ม', ok: 'เพิ่มวัน', input: { type: 'number', value: 30, min: 1, max: 3650 } });
        if (days) await act(b, () => api(path, { method: 'POST', body: { action: 'extend', value: Number(days) } }), refreshInventory);
      } else if (b.dataset.units) {
        const units = await modal({ title: `ตั้งจำนวน ${itemName(item)}`, ok: 'บันทึก', input: { type: 'number', value: item.count, min: 1, max: 1000000 } });
        if (units) await act(b, () => api(path, { method: 'POST', body: { action: 'units', value: Number(units) } }), refreshInventory);
      }
    };
  }

  const BAN_DAYS = '<option value="1">1 วัน</option><option value="3">3 วัน</option><option value="7" selected>7 วัน</option><option value="30">30 วัน</option><option value="90">90 วัน</option><option value="0">ถาวร</option>';
  G.BAN_DAYS = BAN_DAYS;

  function tabPunish(el) {
    const p = state.player;
    const banned = p.access < 0 || p.bannedUntil || p.autoBan;
    el.innerHTML = `<div class="grid g2">
      ${card({ title: 'แบน', desc: 'ถูกเตะออกทันที และเข้าเกมไม่ได้จนหมดเวลา', ico: 'ban', tone: 't-red', body: `<div class="stack s">
        ${banned ? `<div class="row">${tag(p.access < 0 ? 'แบนถาวรอยู่' : p.bannedUntil ? `แบนอยู่ถึง ${esc(dt(p.bannedUntil))}` : 'ระบบกันโกงแบนอัตโนมัติ', 'red')}
          <button type="button" class="btn sm good" id="unban">${icon('check')}ปลดแบน</button></div>` : ''}
        <div class="form"><label class="field"><span>นานเท่าไร</span><select id="banDays">${BAN_DAYS}</select></label>
          <label class="field"><span>เหตุผล</span><input id="banReason" maxlength="200" placeholder="เช่น ใช้โปรแกรมโกง"></label></div>
        <div><button type="button" class="btn bad solid lg" id="ban">${icon('ban')}แบนผู้เล่นคนนี้</button></div></div>` })}
      ${card({ title: 'ปิดแชต', desc: 'ยังเล่นได้ แต่พิมพ์แชต กระซิบ และส่งจดหมายไม่ได้', ico: 'mute', tone: 't-amber', body: `<div class="stack s">
        ${p.mutedUntil ? `<div class="row">${tag(`ปิดแชตอยู่ถึง ${esc(dt(p.mutedUntil))}`, 'amber')}<button type="button" class="btn sm good" id="unmute">${icon('check')}เปิดแชตให้</button></div>` : ''}
        <div class="form"><label class="field"><span>นานเท่าไร</span><select id="muteMin">
          <option value="10">10 นาที</option><option value="30" selected>30 นาที</option><option value="60">1 ชั่วโมง</option><option value="360">6 ชั่วโมง</option><option value="1440">1 วัน</option><option value="10080">7 วัน</option><option value="43200">30 วัน</option></select></label>
          <label class="field"><span>เหตุผล</span><input id="muteReason" maxlength="200" placeholder="เช่น ด่าทอผู้อื่น"></label></div>
        <div><button type="button" class="btn lg" id="mute">${icon('mute')}ปิดแชต</button></div></div>` })}
    </div>
    <div class="mt">${card({ title: 'ประวัติการแบนและปิดแชต', ico: 'history', tone: 't-gray', flush: true, body: p.bans.length ? tbl('<th>ประเภท</th><th>ตั้งแต่</th><th>ถึง</th><th>เหตุผล</th>', p.bans.map(b =>
      `<tr><td>${b.type === 'MUTE' ? tag('ปิดแชต', 'amber') : tag(b.type === 'BROWSER' ? 'แบนเบราว์เซอร์' : 'แบน', 'red')}</td><td class="small tn">${esc(dt(b.start))}</td><td class="small tn">${esc(dt(b.end))} ${b.active ? tag('มีผลอยู่', 'red') : ''}</td><td class="small">${esc(b.reason)}</td></tr>`).join('')) : empty('ไม่เคยถูกแบนหรือปิดแชต', 'check') })}</div>`;
    $('#mute', el).onclick = async e => {
      const minutes = Number($('#muteMin', el).value), reason = $('#muteReason', el).value.trim();
      if (await modal({ title: `ปิดแชต ${playerName(p)}?`, text: `${$('#muteMin', el).selectedOptions[0].textContent}${reason ? ' · ' + reason : ''}`, ok: 'ปิดแชต' }))
        await act(e.target.closest('button'), () => api(`/api/players/${p.id}/mute`, { method: 'POST', body: { minutes, reason } }), reloadPlayer);
    };
    const unmute = $('#unmute', el);
    if (unmute) unmute.onclick = e => act(e.target.closest('button'), () => api(`/api/players/${p.id}/mute`, { method: 'POST', body: { minutes: 0 } }), reloadPlayer);
    $('#ban', el).onclick = async e => {
      const days = Number($('#banDays', el).value), reason = $('#banReason', el).value.trim();
      if (await modal({ title: `แบน ${playerName(p)} ${days ? days + ' วัน' : 'ถาวร'}?`, text: 'ถูกเตะออกและเข้าเกมไม่ได้จนหมดเวลาหรือปลดแบน', ok: 'แบน', danger: true }))
        await act(e.target.closest('button'), () => api(`/api/players/${p.id}/ban`, { method: 'POST', body: { days, reason } }), reloadPlayer);
    };
    const micBox = document.createElement('div'); // [RECRIADO] (owner 2026-11-26) mic ban, its own card like the browser ban
    micBox.className = 'mt'; el.append(micBox);
    // a GM page newer than the running server (the page goes live on save, the routes at the next restart): say so instead of a bare 404
    drawMicBans(micBox, p).catch(e => { if (micBox.isConnected) micBox.textContent = /\(404\)|not found/i.test(e.message) ? 'แบนไมค์: ใช้ได้หลังรีสตาร์ตเซิร์ฟเวอร์ครั้งถัดไป' : e.message; });
    const browserBox = document.createElement('div');
    browserBox.className = 'mt'; el.append(browserBox);
    drawBrowserBans(browserBox, p).catch(e => { if (browserBox.isConnected) browserBox.textContent = e.message; });
    const unban = $('#unban', el);
    if (unban) unban.onclick = e => act(e.target.closest('button'), () => api(`/api/players/${p.id}/unban`, { method: 'POST', body: {} }), reloadPlayer);
  }

  // [RECRIADO] (owner 2026-11-26 "เพิ่มแบนไมค์ผู้เล่นในแผง GM") Mic ban: the player still plays and chats, but the team voice is refused by the
  // server (every PvP match, VPS ones included) and the game's mic button says until when. A new ban replaces the active one.
  async function drawMicBans(el, p) {
    const data = await api(`/api/players/${p.id}/mic-bans`);
    if (!el.isConnected) return;
    const why = b => b.liftedAt ? tag(b.liftedBy && b.liftedBy.endsWith('(replaced)') ? 'ถูกแทนที่' : 'ปลดแล้ว') : b.active ? tag('มีผลอยู่', 'red') : tag('สิ้นสุดแล้ว');
    el.innerHTML = card({ title: 'แบนไมค์', desc: 'ยังเล่นและพิมพ์แชตได้ แต่ใช้ไมค์คุยกับทีมไม่ได้', ico: 'mic', tone: 't-amber', body: `<div class="stack s">
      ${data.until ? `<div class="row">${tag(data.permanent ? 'แบนไมค์ถาวรอยู่' : `แบนไมค์อยู่ถึง ${esc(dt(data.until))}`, 'amber')}<button type="button" class="btn sm good" id="micUnban">${icon('check')}ปลดแบนไมค์</button></div>` : ''}
      <div class="form"><label class="field"><span>นานเท่าไร</span><select id="micBanMin">
        <option value="10">10 นาที</option><option value="30">30 นาที</option><option value="60" selected>1 ชั่วโมง</option><option value="360">6 ชั่วโมง</option><option value="1440">1 วัน</option><option value="10080">7 วัน</option><option value="43200">30 วัน</option><option value="0">ถาวร</option></select></label>
        <label class="field"><span>เหตุผล</span><input id="micBanReason" maxlength="200" placeholder="เช่น เปิดเพลงรบกวน ด่าทอผ่านไมค์"></label></div>
      <div><button type="button" class="btn lg" id="micBan">${icon('mic')}แบนไมค์</button></div>
      ${data.rows.length ? tbl('<th>ตั้งแต่</th><th>ถึง</th><th>เหตุผล</th><th>GM</th>', data.rows.map(b => `<tr>
        <td class="small tn">${esc(dt(b.start))}</td><td class="small tn">${esc(dt(b.liftedAt || b.end))} ${why(b)}</td><td class="small">${esc(b.reason)}</td>
        <td class="small muted">${esc(b.gm)}${b.liftedBy ? ` · ปลดโดย ${esc(b.liftedBy.replace(/ \(replaced\)$/, ''))}` : ''}</td></tr>`).join('')) : empty('ไม่เคยถูกแบนไมค์', 'check')}</div>` });
    $('#micBan', el).onclick = async e => {
      const minutes = Number($('#micBanMin', el).value), reason = $('#micBanReason', el).value.trim();
      const span = $('#micBanMin', el).selectedOptions[0].textContent;
      if (await modal({ title: `แบนไมค์ ${playerName(p)} ${span}?`, text: `${data.until ? 'แทนที่การแบนไมค์ที่มีผลอยู่ · ' : ''}ออนไลน์อยู่จะถูกปิดไมค์ทันที${reason ? ' · ' + reason : ''}`, ok: 'แบนไมค์', danger: true }))
        await act(e.target.closest('button'), () => api(`/api/players/${p.id}/mic-ban`, { method: 'POST', body: { minutes, reason } }), reloadPlayer);
    };
    const lift = $('#micUnban', el);
    if (lift) lift.onclick = async e => {
      if (await modal({ title: `ปลดแบนไมค์ ${playerName(p)}?`, text: 'ใช้ไมค์คุยกับทีมได้ทันที ประวัติยังเก็บไว้', ok: 'ปลดแบนไมค์' }))
        await act(e.target.closest('button'), () => api(`/api/players/${p.id}/mic-unban`, { method: 'POST', body: {} }), reloadPlayer);
    };
  }

  // [RECRIADO] Browser storage IDs are resettable; never present these as hardware IDs.
  async function drawBrowserBans(el, p) {
    const data = await api(`/api/players/${p.id}/browser-bans`);
    if (!el.isConnected) return;
    el.innerHTML = card({ title: 'แบนเบราว์เซอร์', ico: 'ban', tone: 't-red', body: `
      <p class="hint">บล็อกทุกบัญชีที่ใช้รหัสเบราว์เซอร์นี้ ไม่ใช่ HWID จริง ล้างข้อมูลเว็บหรือเปลี่ยนเบราว์เซอร์เพื่อหลบได้ ผู้ใช้เบราว์เซอร์ร่วมกันจะได้รับผลด้วย</p>
      <p>รหัสที่เข้าเกมล่าสุด: <b>${esc(data.current || 'ยังไม่มี — ผู้เล่นต้องเข้าเกมก่อน')}</b></p>
      <div class="form"><label class="field"><span>นานเท่าไร</span><select id="browserBanDays">${BAN_DAYS}</select></label>
      <label class="field"><span>เหตุผล</span><input id="browserBanReason" maxlength="200" placeholder="เหตุผลการแบนเบราว์เซอร์"></label></div>
      <button type="button" class="btn bad" id="browserBan" ${data.current ? '' : 'disabled'}>แบนเบราว์เซอร์นี้</button>
      <p class="hint">แบนบัญชีและแบนเบราว์เซอร์แยกกัน หากต้องการทั้งสองอย่างให้ใช้ทั้งสองปุ่ม</p>
      ${data.rows.length ? tbl('<th>รหัสเบราว์เซอร์</th><th>ถึง</th><th>เหตุผล</th><th></th>', data.rows.map(b => `<tr>
        <td>${esc(b.browserId)}</td><td>${esc(dt(b.end))} ${b.active ? tag('มีผลอยู่', 'red') : tag('สิ้นสุดแล้ว')}</td><td>${esc(b.reason)}</td>
        <td>${b.active ? `<button type="button" class="btn sm good" data-browser-unban="${esc(b.id)}">ปลดแบนเบราว์เซอร์</button>` : ''}</td></tr>`).join('')) : empty('ยังไม่มีประวัติแบนเบราว์เซอร์', 'check')}` });
    $('#browserBan', el).onclick = async e => {
      const days = Number($('#browserBanDays', el).value), reason = $('#browserBanReason', el).value.trim();
      if (await modal({ title: `แบนเบราว์เซอร์ ${days ? days + ' วัน' : 'ถาวร'}?`, text: `รหัส ${data.current} · ทุกบัญชีที่กำลังใช้รหัสนี้จะถูกเตะออกและเข้าเกมไม่ได้ รวมผู้ใช้เบราว์เซอร์ร่วมกัน`, ok: 'แบนเบราว์เซอร์', danger: true }))
        await act(e.target.closest('button'), () => api(`/api/players/${p.id}/browser-ban`, { method: 'POST', body: { browserId: data.current, days, reason } }), reloadPlayer);
    };
    el.onclick = async e => {
      const b = e.target.closest('[data-browser-unban]'); if (!b) return;
      if (await modal({ title: 'ปลดแบนเบราว์เซอร์รายการนี้?', text: 'โทษแบนบัญชีและรายการแบนเบราว์เซอร์อื่นยังคงเดิม', ok: 'ปลดแบนเบราว์เซอร์' }))
        await act(b, () => api(`/api/players/${p.id}/browser-unban`, { method: 'POST', body: { id: b.dataset.browserUnban } }), reloadPlayer);
    };
  }

  function tabAccount(el) {
    const p = state.player;
    const levels = [[0, 'ผู้เล่นทั่วไป'], [2, 'VIP'], [50, 'Moderator (MOD)'], [100, 'Game Master (GM)']];
    // profile right: access level, nickname, password · wipe right: the delete card
    el.innerHTML = (can('profile') ? `<div class="grid g3">
      ${card({ title: 'ระดับสิทธิ์', desc: 'GM ใช้คำสั่ง GM ในเกมได้ · ออนไลน์อยู่มีผลทันที', ico: 'shield', tone: 't-teal', body: `<div class="stack s">
        <select id="acc" style="width:100%">${levels.map(([v, t]) => `<option value="${v}" ${p.access === v ? 'selected' : ''}>${esc(t)}</option>`).join('')}${levels.some(l => l[0] === p.access) ? '' : `<option value="" selected disabled>ระดับ ${p.access}</option>`}</select>
        ${p.access < 0 ? '<p class="hint">บัญชีนี้ถูกแบนถาวร — ปลดแบนในหัวข้อ “ลงโทษ” ก่อน</p>' : ''}
        <div><button type="button" class="btn go" id="accSave">บันทึกสิทธิ์</button></div></div>` })}
      ${card({ title: 'ชื่อในเกม', desc: 'ต้องไม่ซ้ำกับคนอื่น', ico: 'pencil', tone: 't-blue', body: `<div class="stack s"><input id="nick" maxlength="20" value="${esc(p.nickname)}" style="width:100%">
        <div><button type="button" class="btn go" id="nickSave">เปลี่ยนชื่อ</button></div></div>` })}
      ${card({ title: 'อีเมลกู้รหัสผ่าน', desc: p.recoveryEmailReady ? 'ผูกอีเมลแล้ว' : 'ยังไม่ได้ยืนยันอีเมล', ico: 'pencil', tone: 't-blue', body: `<div class="stack s">
        <label class="field"><span>อีเมลของผู้เล่น</span><input id="recoveryEmail" type="email" maxlength="254" required value="${esc(/@(?:webclient|discord)\.local$/i.test(p.email) ? '' : p.email || '')}"></label>
        <div><button type="button" class="btn go" id="emailSave">บันทึกอีเมล</button></div></div>` })}
      ${p.discord ? card({ title: 'Discord', desc: 'บัญชีนี้เข้าเกมด้วย Discord', ico: 'key', tone: 't-amber', body: `<div class="stack s"><p>ผูกกับ <b>${esc(p.discord.name || '-')}</b> <span class="hint">(ID ${esc(p.discord.id)})</span></p>
        <p class="hint">Discord ของผู้เล่นโดนแฮกหรือเข้าไม่ได้: ยกเลิกการผูก แล้วส่งชื่อบัญชีกับรหัสใหม่ให้ผู้เล่น เขาล็อกอินด้วยรหัสได้ และผูก Discord ใหม่เองได้</p>
        <div><button type="button" class="btn bad" id="dcUnlink">${icon('key')}ยกเลิกการผูก Discord</button></div></div>` })
      : card({ title: 'รหัสผ่าน', desc: 'สำหรับผู้เล่นที่ลืมรหัส', ico: 'key', tone: 't-amber', body: `<div class="stack s"><p class="hint">สุ่มรหัสใหม่ แล้วส่งให้ผู้เล่นใช้ล็อกอินหน้าเกมและเว็บไซต์${p.hasPassword === false ? ' (บัญชีนี้ยังไม่มีรหัสผ่านเว็บ)' : ''}</p>
        <div><button type="button" class="btn" id="pwReset">${icon('key')}รีเซ็ตรหัสผ่าน</button></div></div>` })}
    </div>` : '') + (can('wipe') ? `<div class="${can('profile') ? 'mt' : ''}">${card({ title: 'ลบบัญชีถาวร', desc: 'ย้อนคืนไม่ได้ — ชื่อบัญชีและชื่อในเกมว่างให้คนอื่นสมัครใช้ได้', ico: 'trash', tone: 't-red', body: `<div class="stack s">
        <p>ลบทุกอย่างของ <b>${esc(p.username)}</b>: ไอเทม ตัวละคร เงิน ยศ สถิติ จดหมายในกล่อง เพื่อน (รวมในรายชื่อของคนอื่น) ประวัติแบน และรหัสผ่านเว็บ${p.clan ? ` · ถ้าเป็นหัวแคลน <b>${esc(p.clan)}</b> แคลนจะถูกปิด สมาชิกออกจากแคลนทั้งหมด` : ''}</p>
        <p class="hint">ประวัติการทำงาน GM ยังเก็บไว้ (มีบรรทัดการลบนี้ด้วย)${p.online ? ' · ผู้เล่นออนไลน์อยู่ จะถูกเตะออกก่อนลบ' : ''}</p>
        <div><button type="button" class="btn bad solid" id="wipe">${icon('trash')}ลบบัญชีนี้ถาวร</button></div></div>` })}</div>` : '');
    if (can('wipe')) $('#wipe', el).onclick = () => formModal({
      title: `ลบบัญชี ${p.username} ถาวร?`, ok: 'ลบถาวร', danger: true,
      html: `<div class="stack s"><p>ทุกอย่างของบัญชีนี้จะหายไป และย้อนคืนไม่ได้</p>
        <label class="field"><span>พิมพ์ชื่อบัญชี <b>${esc(p.username)}</b> เพื่อยืนยัน</span><input name="confirm" autocomplete="off" spellcheck="false"></label></div>`,
      onSubmit: async form => {
        const typed = form.elements.confirm.value.trim();
        if (typed.toLowerCase() !== String(p.username).trim().toLowerCase()) { toast(`พิมพ์ ${p.username} ให้ตรงก่อน`, true); return false; }
        const r = await api(`/api/players/${p.id}`, { method: 'DELETE', body: { confirm: typed } });
        toast(r.message);
        state.player = null;
        location.hash = '#/players/list';
      }
    });
    if (!can('profile')) return;
    $('#emailSave', el).onclick = async e => {
      const field = $('#recoveryEmail', el);
      if (!field.reportValidity()) return;
      const email = field.value.trim();
      if (!await modal({ title: 'ยืนยันอีเมลของผู้เล่น', text: `เมื่อตรวจสอบเจ้าของบัญชีแล้ว ให้ยืนยันว่า ${email} เป็นอีเมลสำหรับกู้รหัสผ่านของ ${p.username} ลิงก์เดิมจะหมดอายุทันที`, ok: 'ยืนยันอีเมล' })) return;
      await act(e.target, () => api(`/api/players/${p.id}/email`, { method: 'POST', body: { email } }), reloadPlayer);
    };
    $('#accSave', el).onclick = e => {
      const v = $('#acc', el).value;
      if (v === '') { toast('เลือกระดับสิทธิ์ก่อน', true); return; }
      act(e.target, () => api(`/api/players/${p.id}/access`, { method: 'POST', body: { level: Number(v) } }), reloadPlayer);
    };
    $('#nickSave', el).onclick = e => act(e.target, () => api(`/api/players/${p.id}/nickname`, { method: 'POST', body: { nickname: $('#nick', el).value } }), reloadPlayer);
    if (p.discord) $('#dcUnlink', el).onclick = async e => {
      if (!await modal({ title: `ยกเลิกการผูก Discord ของ ${p.nickname || p.id}?`, text: `Discord ${p.discord.name || p.discord.id} จะเข้าบัญชีนี้ไม่ได้อีก ระบบจะสุ่มชื่อบัญชีกับรหัสผ่านใหม่ให้ (เกมที่เล่นอยู่ไม่หลุด)`, ok: 'ยกเลิกการผูก', danger: true })) return;
      const result = await act(e.target.closest('button'), () => api(`/api/players/${p.id}/discord-unlink`, { method: 'POST', body: {} }));
      if (result && result.password)
        await modal({ title: 'ชื่อบัญชีและรหัสผ่านใหม่', cancel: false, ok: 'ปิด',
          html: `<p>ส่งให้ผู้เล่นใช้ล็อกอินหน้าเกม (ช่องชื่อผู้ใช้ / รหัสผ่าน) จากนั้นผูก Discord ใหม่ได้ที่ปุ่ม "เข้าสู่ระบบด้วย Discord" &gt; "ผูกบัญชีเดิม"</p>
            <p>ชื่อผู้ใช้</p><div class="secret"><code>${esc(result.username)}</code><button type="button" class="btn sm" data-copy="${esc(result.username)}">คัดลอก</button></div>
            <p>รหัสผ่าน</p><div class="secret"><code>${esc(result.password)}</code><button type="button" class="btn sm" data-copy="${esc(result.password)}">คัดลอก</button></div>
            <p class="hint">หน้านี้จะไม่แสดงรหัสนี้อีก</p>` });
      await reloadPlayer();
    };
    if (!p.discord) $('#pwReset', el).onclick = async e => {
      if (!await modal({ title: `รีเซ็ตรหัสผ่านของ ${p.username}?`, text: 'รหัสเดิมใช้ไม่ได้ทันที (เกมที่เล่นอยู่ไม่หลุด)', ok: 'รีเซ็ต' })) return;
      const result = await act(e.target.closest('button'), () => api(`/api/players/${p.id}/password`, { method: 'POST', body: {} }));
      if (result && result.password)
        await modal({ title: 'รหัสผ่านใหม่', cancel: false, ok: 'ปิด',
          html: `<p>ส่งรหัสนี้ให้ <b>${esc(p.username)}</b> ใช้ล็อกอินหน้าเกมและเว็บไซต์</p>
            <div class="secret"><code>${esc(result.password)}</code><button type="button" class="btn sm" data-copy="${esc(result.password)}">คัดลอก</button></div>
            <p class="hint">หน้านี้จะไม่แสดงรหัสนี้อีก</p>` });
      await reloadPlayer();
    };
  }

  async function tabHistory(el) {
    el.innerHTML = loading;
    try { el.innerHTML = card({ title: 'สิ่งที่ GM ทำกับผู้เล่นคนนี้', ico: 'history', tone: 't-gray', flush: true, body: logTable(await api(`/api/logs?player=${state.player.id}`), { player: false }) }); }
    catch (e) { el.innerHTML = `<div class="err-box">${esc(e.message)}</div>`; }
  }

  // ------------------------------------------------------------------ send gifts

  G.page('give/send', async ({ el, params }) => {
    const preset = (params.get('to') || '').split(',').filter(n => /^\d+$/.test(n));
    let mode = ['online', 'all'].includes(params.get('mode')) ? params.get('mode') : 'pick';
    // item / money need the give right, mail the message right
    const WHAT = [['item', 'ไอเทม'], ['money', 'Gold / Cash / Tags'], ['mail', 'จดหมาย']].filter(([k]) => can(k === 'mail' ? 'message' : 'give'));
    let what = WHAT[0][0];
    const status = state.status || await api('/api/status');
    el.innerHTML = `<div class="give">
        <div class="give-main">
          ${card({ title: '1. ผู้รับ', ico: 'players', tone: 't-blue', body: `<div class="stack s">
            <div id="gmode">${seg([['pick', 'เลือกเอง'], ['online', `ทุกคนที่ออนไลน์ (<span id="gOnline">${fmt(status.online)}</span>)`], ['all', 'ทุกบัญชี']], mode, 'g')}</div>
            <div id="gpick"></div><p class="hint" id="gmodeHint"></p></div>` })}
          ${card({ title: '2. เลือกของ', ico: 'gift', tone: 't-green', cls: 'mt', acts: `<div id="gwhat">${seg(WHAT, what, 'w')}</div>`, body: '<div id="gbody"></div>' })}
        </div>
        <aside class="give-side" id="gbasket"></aside>
      </div>`;
    const initial = [];
    for (const id of preset) {
      try { const p = await api(`/api/players/${id}`); initial.push({ id: p.id, nickname: p.nickname, username: p.username, rank: p.rank }); } catch (e) { /* skip unknown id */ }
    }
    const picker = playerPicker($('#gpick'), { initial, onChange: () => updateHint() });
    const target = () => {
      if (mode === 'online') return { target: 'online', ids: [], label: `ทุกคนที่ออนไลน์ (${fmt(state.onlineCount)} คน)`, count: state.onlineCount, error: state.onlineCount ? '' : 'ตอนนี้ไม่มีผู้เล่นออนไลน์' };
      if (mode === 'all') return { target: 'all', ids: [], label: `ทุกบัญชี (${fmt(status.stats.accounts)} บัญชี)`, count: status.stats.accounts };
      const names = picker.get().map(playerName);
      return { target: 'ids', ids: picker.get().map(p => p.id), label: names.length <= 3 ? names.join(', ') : `${names.slice(0, 3).join(', ')} และอีก ${names.length - 3} คน`, count: names.length };
    };
    const bk = basket($('#gbasket'), {
      target,
      send: (line, t) => {
        const who = { target: t.target, ids: t.ids };
        if (line.kind === 'item') return api('/api/bulk/items', { method: 'POST', body: { ...who, itemId: line.item.id, mode: line.mode, amount: line.mode === 'permanent' ? 1 : line.amount } });
        if (line.kind === 'money') return api('/api/bulk/currency', { method: 'POST', body: { ...who, gold: line.gold ? line.sign * line.gold : null, cash: line.cash ? line.sign * line.cash : null, tags: line.tags ? line.sign * line.tags : null, diamonds: line.diamonds ? line.sign * line.diamonds : null } });
        return api('/api/bulk/message', { method: 'POST', body: { ...who, text: line.text } });
      }
    });
    const updateHint = () => {
      const t = target();
      $('#gmodeHint').innerHTML = mode === 'pick' ? '' : `ทุกคนในกลุ่มนี้ได้ครบทุกรายการในตะกร้า${mode === 'all' ? ' (ไม่รวมบัญชีที่แบนถาวร)' : ''} — คนที่ออฟไลน์ได้รับตอนเข้าเกมครั้งถัดไป`;
      bk.refresh();
      return t;
    };
    const setMode = next => {
      mode = next;
      $$('#gmode [data-g]').forEach(b => b.classList.toggle('on', b.dataset.g === mode));
      $('#gpick').classList.toggle('hidden', mode !== 'pick');
      updateHint();
    };
    let browser = null;
    bk.onChange(() => browser && browser.mark());
    const drawWhat = () => {
      $$('#gwhat [data-w]').forEach(b => b.classList.toggle('on', b.dataset.w === what));
      const body = $('#gbody');
      browser = null;
      if (what === 'item') {
        browser = itemBrowser(body, { onPick: item => bk.addItem(item), isPicked: bk.has });
      } else if (what === 'money') {
        body.innerHTML = `<div class="stack s" style="max-width:640px"><div id="gsign">${seg([['1', 'ให้เพิ่ม'], ['-1', 'หักออก']], '1', 's')}</div>
          <div class="form f3">
            <label class="field"><span>Gold</span><input type="number" class="n" id="ggold" min="0" placeholder="0"></label>
            <label class="field"><span>Cash</span><input type="number" class="n" id="gcash" min="0" placeholder="0"></label>
            <label class="field"><span>Diamond</span><input type="number" class="n" id="gdiamonds" min="0" step="1" placeholder="0"></label>
            <label class="field"><span>Tags</span><input type="number" class="n" id="gtags" min="0" placeholder="0"></label></div>
          <div><button type="button" class="btn go" id="gmoney">${icon('plus')}ใส่ตะกร้า</button></div></div>`;
        let sign = 1;
        $('#gsign').onclick = e => { const b = e.target.closest('[data-s]'); if (!b) return; sign = Number(b.dataset.s); $$('#gsign [data-s]').forEach(x => x.classList.toggle('on', x === b)); };
        $('#gmoney').onclick = () => {
          const v = id => Math.abs(Number($(id).value) || 0);
          const line = { kind: 'money', sign, gold: v('#ggold'), cash: v('#gcash'), tags: v('#gtags'), diamonds: v('#gdiamonds') };
          if (!line.gold && !line.cash && !line.tags && !line.diamonds) { toast('ใส่ตัวเลขอย่างน้อยหนึ่งช่อง', true); return; }
          bk.setLine(line);
          $$('#ggold,#gcash,#gtags,#gdiamonds').forEach(i => { i.value = ''; });
        };
      } else {
        body.innerHTML = `<div class="stack s" style="max-width:640px"><textarea id="gtext" maxlength="200" placeholder="เช่น ขอบคุณที่เล่นเซิร์ฟเรา"></textarea>
          <p class="hint">เข้ากล่องจดหมายในเกมของแต่ละคน (สูงสุด 200 ตัวอักษร)</p>
          <div><button type="button" class="btn go" id="gmail">${icon('plus')}ใส่ตะกร้า</button></div></div>`;
        $('#gmail').onclick = () => {
          const text = $('#gtext').value.trim();
          if (!text) { toast('พิมพ์ข้อความก่อน', true); return; }
          bk.setLine({ kind: 'mail', text });
          $('#gtext').value = '';
        };
      }
    };
    $('#gmode').onclick = e => { const b = e.target.closest('[data-g]'); if (b) setMode(b.dataset.g); };
    $('#gwhat').onclick = e => { const b = e.target.closest('[data-w]'); if (b && b.dataset.w !== what) { what = b.dataset.w; drawWhat(); } };
    setMode(mode);
    drawWhat();
    every(5000, () => { if ($('#gOnline')) $('#gOnline').textContent = fmt(state.onlineCount); if (mode === 'online') updateHint(); });
  });

  // ------------------------------------------------------------------ new-player kit

  const grantText = it => (it.mode === 'permanent' ? 'ถาวร' : it.mode === 'days' ? `${fmt(it.amount)} วัน` : `${fmt(it.amount)} ชิ้น`);
  const GRANT_MODES = [['permanent', 'ถาวร'], ['days', 'กำหนดวัน'], ['units', 'จำนวนชิ้น']];
  /** classes the server accepts as a basic item: weapons, characters, head / face / beret (starter.ts BASIC_CLASSES) */
  const BASIC_CLASSES = new Set([1, 2, 3, 4, 5, 6, 7, 8, 27]);
  const val = (form, name) => (form.elements[name] ? form.elements[name].value : '').trim();

  G.page('give/starter', async ({ el, acts }) => {
    // slots: the default kit (server shared/defaultKit.ts), 8 equipment slots the game falls back to; id 0 = not chosen yet
    let kit, items, basics, slots, basicsChanged = false;
    const take = k => { kit = k; items = k.items.map(i => ({ ...i })); basics = k.basics.map(b => ({ ...b })); slots = k.kit.map(s => ({ ...s })); basicsChanged = false; };
    take(await api('/api/starter'));
    acts.innerHTML = `<button type="button" class="btn go lg" data-stsave>${icon('check')}บันทึก</button>`;
    const moneyField = (key, label) => `<label class="field"><span>${label}</span><input type="number" class="n" data-money="${key}" min="0" value="${kit[key]}"></label>`;
    el.innerHTML = `<div class="tip">${icon('bulb')}<div id="stSum"></div></div>
      ${card({ title: '1. เงินเริ่มต้น', desc: `แก้ตัวเลขได้เลย · ค่าเดิมของเกม Gold ${fmt(kit.defaults.gold)} · Cash ${fmt(kit.defaults.cash)}`, ico: 'coin', tone: 't-amber',
        body: `<div class="form f3" style="max-width:900px">${moneyField('gold', 'Gold')}${moneyField('cash', 'Cash')}${moneyField('tags', 'Tags')}</div>` })}
      ${card({ title: '2. ชุดเริ่มต้น (ต้องเลือกให้ครบ)', desc: 'ของที่ผู้เล่นใส่ตอนเริ่ม และเกมใช้แทนเวลาของในช่องหายไป — ขาดช่องไหนเกมจะบั๊ก จึงต้องเลือกครบ 8 ช่องถึงจะบันทึกได้ (ของที่เลือกจะอยู่ในของพื้นฐานให้ทุกคน)',
        ico: 'shield', tone: 't-red', id: 'stKit', cls: 'mt' })}
      ${card({ title: '3. ไอเทมแจกตอนสมัคร', desc: 'ให้ครั้งเดียว เข้ากระเป๋าทันทีหลังสมัคร (สูงสุด 20 ชิ้น)', ico: 'gift', tone: 't-green', id: 'stItems', flush: true, cls: 'mt',
        acts: `<button type="button" class="btn go sm" data-additem>${icon('plus')}เพิ่มไอเทม</button>` })}
      ${card({ title: '4. ของพื้นฐาน', desc: 'ทุกบัญชีมีถาวร รวมบัญชีเก่า (เห็นตอนเข้าเกมครั้งถัดไป)', ico: 'box', tone: 't-blue', id: 'stBasics', cls: 'mt',
        acts: `<button type="button" class="btn sm" data-gamebasics>${icon('refresh')}คืนค่าของเกม</button><button type="button" class="btn go sm" data-addbasic>${icon('plus')}เพิ่ม</button>` })}
      <div class="savebar hidden" id="stBar"><span class="grow" id="stBarText"></span>
        <button type="button" class="btn plain" data-stundo>ยกเลิกการแก้ไข</button><button type="button" class="btn go" data-stsave>${icon('check')}บันทึก</button></div>`;
    const money = () => Object.fromEntries($$('[data-money]').map(i => [i.dataset.money, Number(i.value) || 0]));
    const dirty = on => $('#stBar').classList.toggle('hidden', !on);
    const missing = () => slots.filter(s => !s.id);
    const slotOf = id => slots.find(s => s.id === id);
    const drawSum = () => {
      const m = money();
      $('#stSum').innerHTML = `บัญชีใหม่จะได้: <b>Gold ${fmt(m.gold)}</b> · <b>Cash ${fmt(m.cash)}</b>${m.tags ? ` · <b>Tags ${fmt(m.tags)}</b>` : ''} · ชุดเริ่มต้น <b>${slots.length - missing().length}/${slots.length}</b> ช่อง · ไอเทมแจก <b>${fmt(items.length)}</b> ชิ้น · ของพื้นฐาน <b>${fmt(basics.length)}</b> ชิ้น`;
    };
    // save stays disabled until every slot of the default kit holds an item
    const drawSave = () => {
      const m = missing(), names = m.map(s => s.label).join(', ');
      $$('[data-stsave]').forEach(b => { b.disabled = m.length > 0; b.title = m.length ? `เลือกชุดเริ่มต้นให้ครบก่อน: ${names}` : ''; });
      $('#stBarText').innerHTML = m.length ? `<b>ยังเลือกชุดเริ่มต้นไม่ครบ</b> <span class="muted small">ขาด ${esc(names)} — บันทึกไม่ได้จนกว่าจะเลือกครบ</span>`
        : '<b>มีการแก้ไขที่ยังไม่บันทึก</b> <span class="muted small">ผู้เล่นยังได้ของแบบเดิมจนกว่าจะกดบันทึก</span>';
    };
    const row = (pic, title, sub, tags, buttons) => `<tr><td><div class="who">${pic}<div><b>${esc(title)}</b><small>${sub}</small></div></div></td>
      <td class="nw">${tags}</td><td class="r"><div class="row nw end">${buttons}</div></td></tr>`;
    const draw = () => {
      $('#stKit .card-b').innerHTML = `<div class="kit">${slots.map((s, i) => `<button type="button" class="kit-slot ${s.id ? '' : 'missing'}" data-kit="${i}" title="${s.id ? 'เปลี่ยน' : 'เลือก'}${esc(s.label)}">
          <span class="kit-label">${esc(s.label)}</span>${s.id
            ? `${itemPic(s.id, s.cls)}<b>${esc(s.name || 'ไอเทม ' + s.id)}</b><small>${s.id}${s.shown === false ? ' · เกมไม่แสดง' : ''}</small>`
            : `<span class="pic none">${icon('alert')}</span><b>ยังไม่ได้เลือก</b><small>กดเพื่อเลือก</small>`}</button>`).join('')}</div>`;
      $('#stItems .card-b').innerHTML = items.length ? tbl('', items.map((it, i) => row(itemPic(it.itemId, it.cls), it.name || 'ไอเทม ' + it.itemId, `${it.itemId} · ${esc(catName(it.cls))}`,
          tag(esc(grantText(it)), 'blue') + (it.shown === false ? ' ' + tag('เกมไม่แสดง', 'amber') : ''),
          `<button type="button" class="btn sm" data-editst="${i}">${icon('pencil')}แก้</button><button type="button" class="btn sm bad" data-rmst="${i}">${icon('trash')}เอาออก</button>`)).join(''))
        : empty('ยังไม่มี — กดปุ่ม “เพิ่มไอเทม” ที่หัวกล่องนี้', 'gift');
      $('#stBasics .card-b').innerHTML = `<p class="hint" style="margin-bottom:14px">เอาออกได้ทุกชิ้น · ป้ายสีเขียว = อยู่ในชุดเริ่มต้น เอาออกแล้วต้องเลือกช่องนั้นใหม่ก่อนบันทึก · ตัวละครที่เอาออก ผู้เล่นจะเสียช่องตัวละครนั้นตอนเข้าเกมครั้งถัดไป</p>` +
        (basics.length ? `<div class="kit basics">${basics.map((b, i) => { const s = slotOf(b.id); return `<div class="kit-slot">
            <span class="kit-label">${esc(catName(b.cls))}</span>${itemPic(b.id, b.cls)}<b title="${esc(b.name)}">${esc(b.name)}</b><small>${b.id}</small>
            <span class="tags">${s ? tag(`ชุดเริ่มต้น · ${esc(s.label)}`, 'green') : ''}${b.shown === false ? tag('เกมไม่แสดง', 'amber') : ''}</span>
            <button type="button" class="btn sm sq plain kit-rm" data-rmbasic="${i}" title="เอาออก" aria-label="เอา ${esc(b.name)} ออก">${icon('trash')}</button></div>`; }).join('')}</div>`
          : empty('ไม่มีของพื้นฐาน — เลือกชุดเริ่มต้นให้ครบ แล้วของจะมาอยู่ที่นี่', 'box'));
      drawSum();
      drawSave();
    };
    const changed = () => { dirty(true); draw(); };
    draw();

    // one slot: items that fit it (the server decides), the basic ones first; picking one not basic yet adds it to the basics
    const pickSlot = i => {
      const s = slots[i];
      return formModal({
        title: `เลือก${s.label}ของชุดเริ่มต้น`, okHidden: true,
        html: `<p class="hint">ผู้เล่นใหม่ใส่ชิ้นนี้ตอนเริ่ม และเกมใช้แทนเวลาของในช่อง${esc(s.label)}หายไป ชิ้นที่เลือกจะเป็นของพื้นฐานของทุกบัญชี</p>
          <label class="search">${icon('search')}<input type="search" data-q placeholder="พิมพ์ชื่อไอเทม หรือรหัส"></label><div class="results" data-r></div>`,
        setup: (form, close) => {
          const q = $('[data-q]', form), results = $('[data-r]', form);
          let list = [];
          const search = async () => {
            results.innerHTML = '<div class="hint">กำลังค้นหา…</div>';
            try {
              const own = new Set(basics.map(b => b.id));
              list = (await api(`/api/starter/choices?slot=${encodeURIComponent(s.key)}&q=${encodeURIComponent(q.value.trim())}`))
                .sort((a, b) => Number(own.has(b.id)) - Number(own.has(a.id)));
              results.innerHTML = list.length ? list.map((item, j) => `<button type="button" data-i="${j}" class="${item.id === s.id ? 'on' : ''}">${itemPic(item.id, item.cls)}<span class="name">${esc(itemName(item))}</span>${charaHp(item)}
                  ${own.has(item.id) ? tag('ของพื้นฐาน', 'green') : ''}${item.shown === false ? tag('เกมไม่แสดง', 'amber') : ''}<span class="mono small muted">${item.id}</span></button>`).join('')
                : '<div class="hint">ไม่พบไอเทมที่ใส่ช่องนี้ได้</div>';
            } catch (e) { results.innerHTML = `<div class="err-box">${esc(e.message)}</div>`; }
          };
          q.oninput = debounce(search, 250);
          search();
          results.onclick = e => {
            const b = e.target.closest('[data-i]'); if (!b) return;
            const item = list[Number(b.dataset.i)];
            if (!basics.some(x => x.id === item.id)) {
              if (basics.length >= 40) { toast('ของพื้นฐานใส่ได้สูงสุด 40 ชิ้น — เอาชิ้นอื่นออกก่อน', true); return; }
              basics.push({ id: item.id, name: itemName(item), cls: item.cls, shown: item.shown });
              items = items.filter(x => x.itemId !== item.id); // a basic item needs no signup copy
              basicsChanged = true;
            }
            Object.assign(s, { id: item.id, name: itemName(item), cls: item.cls, shown: item.shown });
            changed();
            close(true);
          };
        }
      });
    };

    const addItem = () => formModal({
      title: 'เพิ่มไอเทมแจกตอนสมัคร', okHidden: true, html: '<div data-g></div>',
      setup: (form, close) => itemGrant($('[data-g]', form), (item, mode, amount) => {
        if (items.some(x => x.itemId === item.id)) { toast('ไอเทมนี้อยู่ในรายการแล้ว', true); return; }
        if (basics.some(b => b.id === item.id)) { toast('ไอเทมนี้เป็นของพื้นฐาน ทุกคนมีอยู่แล้ว', true); return; }
        if (items.length >= 20) { toast('ใส่ได้สูงสุด 20 ชิ้น', true); return; }
        items.push({ itemId: item.id, name: itemName(item), cls: item.cls, mode, amount: mode === 'permanent' ? 1 : amount, shown: true });
        changed();
        close(true);
      }, 'เพิ่มในรายการ')
    });
    const editItem = i => {
      const it = items[i];
      return formModal({
        title: it.name || `ไอเทม ${it.itemId}`, ok: 'ตกลง',
        html: `<div class="form"><label class="field"><span>ให้แบบไหน</span><select name="mode">${GRANT_MODES.map(([k, l]) => `<option value="${k}" ${k === it.mode ? 'selected' : ''}>${l}</option>`).join('')}</select></label>
          <label class="field"><span>กี่วัน / กี่ชิ้น <small>(ถาวรไม่ใช้)</small></span><input type="number" name="amount" min="1" value="${it.amount}"></label></div>`,
        onSubmit: form => {
          it.mode = val(form, 'mode');
          it.amount = it.mode === 'permanent' ? 1 : Math.max(1, Number(val(form, 'amount')) || 1);
          changed();
        }
      });
    };
    const addBasic = () => formModal({
      title: 'เพิ่มของพื้นฐาน', okHidden: true,
      html: '<p class="hint">ทุกบัญชีจะมีไอเทมนี้ถาวร (รวมบัญชีเก่า) — ได้เฉพาะอาวุธ ตัวละคร หมวก หน้ากาก และเบเร่ต์</p><div data-s></div>',
      setup: (form, close) => itemSearch($('[data-s]', form), item => {
        if (!BASIC_CLASSES.has(item.cls)) { toast('ของพื้นฐานได้เฉพาะอาวุธ ตัวละคร หมวก หน้ากาก และเบเร่ต์', true); return; }
        if (basics.some(b => b.id === item.id)) { toast('ไอเทมนี้เป็นของพื้นฐานอยู่แล้ว', true); return; }
        if (basics.length >= 40) { toast('ของพื้นฐานใส่ได้สูงสุด 40 ชิ้น', true); return; }
        basics.push({ id: item.id, name: itemName(item), cls: item.cls, shown: true });
        items = items.filter(x => x.itemId !== item.id); // a basic item needs no signup copy
        basicsChanged = true;
        changed();
        close(true);
      }, { variants: true })
    });

    el.oninput = e => { if (e.target.closest('[data-money]')) { dirty(true); drawSum(); } };
    view.onclick = async e => {
      if (e.target.closest('[data-additem]')) { await addItem(); return; }
      if (e.target.closest('[data-addbasic]')) { await addBasic(); return; }
      const ks = e.target.closest('[data-kit]'); if (ks) { await pickSlot(Number(ks.dataset.kit)); return; }
      const ed = e.target.closest('[data-editst]'); if (ed) { await editItem(Number(ed.dataset.editst)); return; }
      const rm = e.target.closest('[data-rmst]'); if (rm) { items.splice(Number(rm.dataset.rmst), 1); changed(); return; }
      const rb = e.target.closest('[data-rmbasic]');
      if (rb) {
        const [b] = basics.splice(Number(rb.dataset.rmbasic), 1);
        const s = slotOf(b.id);
        if (s) { Object.assign(s, { id: 0, name: '', cls: 0, shown: true }); toast(`เอา ${b.name} ออกแล้ว — เลือก${s.label}ของชุดเริ่มต้นใหม่ก่อนบันทึก`, true); }
        basicsChanged = true;
        changed();
        return;
      }
      if (e.target.closest('[data-gamebasics]')) {
        if (!await modal({ title: 'คืนของพื้นฐานและชุดเริ่มต้นเป็นของเดิมของเกม?', text: `ของพื้นฐาน ${fmt(kit.gameBasics.length)} ชิ้นและชุดเริ่มต้น ${fmt(kit.gameKit.length)} ช่องตามข้อมูลเกม — ยังไม่บันทึกจนกว่าจะกด “บันทึก”`, ok: 'คืนค่า' })) return;
        basics = kit.gameBasics.map(g => ({ ...g }));
        slots = kit.gameKit.map(s => ({ ...s }));
        items = items.filter(x => !basics.some(b => b.id === x.itemId)); // a basic item needs no signup copy
        basicsChanged = true;
        changed();
        return;
      }
      if (e.target.closest('[data-stundo]')) { take(kit); $$('[data-money]').forEach(i => { i.value = kit[i.dataset.money]; }); dirty(false); draw(); return; }
      const save = e.target.closest('[data-stsave]');
      if (save) {
        const m = missing();
        if (m.length) { toast(`เลือกชุดเริ่มต้นให้ครบก่อน: ${m.map(s => s.label).join(', ')}`, true); $('#stKit').scrollIntoView({ block: 'center', behavior: 'smooth' }); return; }
        const body = { ...money(), items: items.map(i => ({ itemId: i.itemId, mode: i.mode, amount: i.amount })), kit: Object.fromEntries(slots.map(s => [s.key, s.id])) };
        if (basicsChanged) body.basics = basics.map(b => b.id);
        await act(save, () => api('/api/starter', { method: 'POST', body }), async () => { take(await api('/api/starter')); dirty(false); draw(); });
      }
    };
  });
})();

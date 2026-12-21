'use strict';
// [RECRIADO] Editable display population; saving applies through normal lobby/status polls.
(() => {
  const G = window.GM;
  const { $, $$, api, esc, icon, card, switchBox, tbl, rankIcon, act, modal, toast } = G;
  G.page('system/lobby-population', async ({ el, acts }) => {
    let data = await api('/api/settings/lobby-population');
    let policy = structuredClone(data.policy), saved = JSON.stringify(policy), tab = 'players', query = '', page = 0;
    const pageSize = 20;
    const statuses = [['auto', 'สลับอัตโนมัติ'], ['waiting', 'รอเริ่ม'], ['playing', 'กำลังเล่น']];
    const select = (values, value, attrs) => `<select ${attrs}>${values.map(([id, label]) => `<option value="${esc(id)}" ${String(id) === String(value) ? 'selected' : ''}>${esc(label)}</option>`).join('')}</select>`;
    const input = (key, label, min, max) => `<label class="field"><span>${label}</span><input type="number" data-global="${key}" value="${policy[key]}" min="${min}" max="${max}" step="1" required></label>`;
    const rowInput = (kind, index, key, value, max, placeholder = '') => `<input data-kind="${kind}" data-index="${index}" data-key="${key}" value="${esc(value)}" maxlength="${max}" placeholder="${esc(placeholder)}" aria-label="${kind === 'players' ? 'ผู้เล่น' : 'ห้อง'} ${index + 1} ${key}" ${key !== 'name' ? 'required' : ''}>`;
    const attrs = (kind, index, key) => `data-kind="${kind}" data-index="${index}" data-key="${key}" aria-label="${kind === 'players' ? 'ผู้เล่น' : 'ห้อง'} ${index + 1} ${key}"`;
    // A panel page can load before the server restarts into the version that sends the pool.
    const namePool = () => data.namePool || [];
    // Ranks 10-22, จ่าสิบตรี 3 to ร้อยโท 2: the owner's range for new display players.
    const newRank = () => 10 + Math.floor(Math.random() * 13);
    function shuffled(list) {
      const out = [...list];
      for (let i = out.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [out[i], out[j]] = [out[j], out[i]]; }
      return out;
    }
    function expand() {
      const taken = new Set(policy.players.map(p => p.nickname.toLowerCase()));
      const spare = shuffled(namePool().filter(name => !taken.has(name.toLowerCase())));
      while (policy.players.length < policy.playerCount && policy.players.length < data.limits.players) {
        const i = policy.players.length, base = data.defaults.players[i % data.defaults.players.length].nickname;
        let nickname = spare.pop() || base, n = Math.floor(i / data.defaults.players.length) + 1;
        while (policy.players.some(p => p.nickname.toLowerCase() === nickname.toLowerCase())) nickname = `${base}_${++n}`;
        policy.players.push({ nickname, rank: newRank() });
      }
      while (policy.rooms.length < policy.roomCount && policy.rooms.length < data.limits.rooms) {
        const i = policy.rooms.length, sample = structuredClone(data.defaults.rooms[i % data.defaults.rooms.length]);
        const owners = policy.rooms.map(r => r.leaderName), count = Math.max(1, policy.players.length), start = i * 8 % count;
        const owner = Array.from({ length: count }, (_, k) => policy.players[(start + k) % count]?.nickname).find(name => name && !owners.includes(name));
        sample.leaderName = owner || policy.players[start]?.nickname || sample.leaderName;
        policy.rooms.push(sample);
      }
    }
    function mark() {
      const changed = JSON.stringify(policy) !== saved || !!data.warning;
      $('#populationSave').disabled = !changed;
      $('[data-summary]', el).textContent = `${policy.enabled ? 'เปิดอยู่' : 'ปิดอยู่'} · ผู้เล่น ${policy.playerCount} คน · ห้องเต็ม ${policy.roomCount} ห้อง · ${changed ? 'ยังไม่บันทึก' : 'บันทึกแล้ว'}`;
    }
    function rows() {
      const count = tab === 'players' ? policy.playerCount : policy.roomCount;
      const list = policy[tab].slice(0, count).map((row, index) => ({ row, index })).filter(({ row }) =>
        (tab === 'players' ? row.nickname : `${row.name} ${row.leaderName}`).toLowerCase().includes(query));
      const pages = Math.max(1, Math.ceil(list.length / pageSize)); page = Math.min(page, pages - 1);
      $$('[data-pop-tab]', el).forEach(b => b.classList.toggle('on', b.dataset.popTab === tab));
      $('[data-add]', el).textContent = tab === 'players' ? 'เพิ่มผู้เล่น' : 'เพิ่มห้อง';
      $('[data-paste]', el).hidden = tab !== 'players';
      $('[data-reroll]', el).hidden = tab !== 'players';
      $('[data-room-hint]', el).hidden = tab !== 'rooms';
      const head = tab === 'players' ? '<th>#</th><th>ชื่อในเกม</th><th>ยศ</th><th></th>'
        : '<th>#</th><th>ชื่อห้อง / เจ้าของห้อง</th><th>แผนที่</th><th>จำนวนคน</th><th>สถานะ / สัญญาณ</th><th></th>';
      const body = list.slice(page * pageSize, (page + 1) * pageSize).map(({ row: r, index: i }) => {
        const remove = `<button type="button" class="btn sm plain" data-remove="${i}" aria-label="ลบ${tab === 'players' ? 'ผู้เล่น' : 'ห้อง'}ลำดับ ${i + 1}">${icon('trash')}</button>`;
        if (tab === 'players') return `<tr><td>${i + 1}</td><td>${rowInput(tab, i, 'nickname', r.nickname, data.limits.nickname)}</td><td><div class="population-rank"><span data-rank-preview="${i}">${rankIcon(r.rank)}</span>${select(G.R.list.filter(r => r.id <= 51).map(r => [r.id, G.R.name(r.id)]), r.rank, attrs(tab, i, 'rank'))}</div></td><td>${remove}</td></tr>`;
        return `<tr><td>${i + 1}</td><td class="population-names">${rowInput(tab, i, 'name', r.name, data.limits.roomName, `ห้องของ ${r.leaderName}`.slice(0, 22))}
          <label class="population-owner"><small>เจ้าของ</small>${rowInput(tab, i, 'leaderName', r.leaderName, data.limits.nickname)}</label></td>
          <td>${select(data.maps.map(m => [m.id, m.name]), r.mapId, attrs(tab, i, 'mapId'))}</td>
          <td>${select(data.slots.map(n => [n, `${n}/${n}`]), r.slots, attrs(tab, i, 'slots'))}</td>
          <td>${select(statuses, r.status, attrs(tab, i, 'status'))}<label class="population-owner"><small>สัญญาณ</small>${select([1, 2, 3, 4, 5].map(n => [n, `${n}/5`]), r.ping, attrs(tab, i, 'ping'))}</label></td><td>${remove}</td></tr>`;
      }).join('');
      $('[data-rows]', el).innerHTML = body ? tbl(head, body) : '<div class="empty"><p>ไม่มีรายการตามที่ค้นหา</p></div>';
      $('[data-pager]', el).innerHTML = `<span class="muted">${list.length} รายการ · หน้า ${page + 1}/${pages}</span><button type="button" class="btn sm" data-page="-1" ${!page ? 'disabled' : ''}>ก่อนหน้า</button><button type="button" class="btn sm" data-page="1" ${page + 1 >= pages ? 'disabled' : ''}>ถัดไป</button>`;
    }
    function render() {
      acts.innerHTML = `<button type="button" class="btn go lg" id="populationSave">${icon('check')}บันทึกและใช้ค่าใหม่</button>`;
      el.classList.add('population-page');
      el.innerHTML = `<form data-pop-form><fieldset data-pop-editor>
        ${data.warning ? `<div class="err-box">${esc(data.warning)}</div>` : ''}
        <div class="population-summary" data-summary role="status" aria-live="polite"></div>
        ${card({ title: 'ผู้เล่นออนไลน์และห้องจำลอง', desc: 'ตัวเลขบนล็อบบี้รวมผู้เล่นจริงกับจำนวนจำลองที่ตั้งไว้', ico: 'players', tone: 't-blue', body: `
          <div class="setting"><span class="grow"><b>เปิดข้อมูลจำลอง</b><small>ตั้งจำนวนเป็น 0 เพื่อปิดเฉพาะผู้เล่นหรือเฉพาะห้อง</small></span>${switchBox(policy.enabled, 'data-global="enabled" aria-label="เปิดข้อมูลจำลอง"')}</div>
          <div class="form f3">${input('playerCount', 'ผู้เล่นจำลอง (คน)', 0, data.limits.players)}${input('roomCount', 'ห้องจำลอง (ห้อง)', 0, data.limits.rooms)}
          <label class="field"><span>แชนแนล</span><input type="number" data-channel value="${policy.channelId + 1}" min="1" max="255" required></label>
          ${input('serverId', 'เซิร์ฟเวอร์', 1, 254)}${input('waitSeconds', 'เวลารอเริ่ม (วินาที)', 10, 600)}
          <label class="field"><span>เวลาเล่นต่อรอบ</span>${select(data.playTimes.map(n => [n, `${n / 60} นาที`]), policy.playSeconds, 'data-global="playSeconds"')}</label></div>
          <p class="hint">สถานะอัตโนมัติสลับรอเริ่ม / กำลังเล่นคนละจังหวะ บันทึกแล้วล็อบบี้และตัวนับด้านบนจะอัปเดตเอง ผู้เล่นยังเล่นต่อได้</p>` })}
        ${card({ title: 'แก้ไขรายละเอียด', desc: 'ลดจำนวนแล้วรายละเอียดที่ซ่อนไว้ยังอยู่ เพิ่มจำนวนกลับมาเพื่อใช้ต่อได้', ico: 'gear', body: `
          <div class="toolbar"><div class="seg"><button type="button" data-pop-tab="players">ผู้เล่นจำลอง</button><button type="button" data-pop-tab="rooms">ห้องจำลอง</button></div>
          <label class="search">${icon('search')}<input type="search" data-pop-query placeholder="ค้นหาชื่อ" value="${esc(query)}"></label>
          <button type="button" class="btn" data-reroll>สุ่มชื่อใหม่ทั้งหมด</button><button type="button" class="btn" data-paste>วางรายชื่อหลายคน</button><button type="button" class="btn" data-add></button></div>
          <p class="hint" data-room-hint>เว้นชื่อห้องว่างไว้เพื่อใช้ “ห้องของ ชื่อเจ้าของ” ห้องจำลองแสดงเต็มตามจำนวนที่นั่ง</p>
          <div data-rows></div><div class="pager" data-pager></div>` })}
        </fieldset></form>`;
      $('[data-pop-form]', el).onsubmit = e => e.preventDefault();
      $('#populationSave').onclick = async e => {
        if (!$('[data-pop-form]', el).reportValidity()) return;
        expand();
        const snapshot = structuredClone(policy), editor = $('[data-pop-editor]', el);
        editor.disabled = true;
        try {
          await act(e.currentTarget, () => api('/api/settings/lobby-population', { method: 'POST', body: snapshot }), async () => {
            data = await api('/api/settings/lobby-population'); policy = structuredClone(data.policy); saved = JSON.stringify(policy); render();
          });
        } finally { editor.disabled = false; mark(); }
      };
      rows(); mark();
    }
    el.oninput = e => {
      const t = e.target;
      if (t.matches('[data-pop-query]')) { query = t.value.toLowerCase(); page = 0; rows(); return; }
      if (t.dataset.global) policy[t.dataset.global] = t.type === 'checkbox' ? t.checked : t.valueAsNumber ?? Number(t.value);
      if (t.matches('[data-channel]')) policy.channelId = t.valueAsNumber - 1;
      if (t.dataset.kind) {
        const row = policy[t.dataset.kind][Number(t.dataset.index)], key = t.dataset.key;
        row[key] = ['rank', 'mapId', 'slots', 'ping'].includes(key) ? Number(t.value) : t.value;
        if (key === 'rank') $(`[data-rank-preview="${t.dataset.index}"]`, el).innerHTML = rankIcon(row.rank);
        if (key === 'leaderName') t.closest('tr').querySelector('[data-key=name]').placeholder = `ห้องของ ${row.leaderName}`.slice(0, 22);
      }
      mark();
    };
    el.onchange = e => {
      // Selects and checkboxes also emit input in supported browsers.
      if (e.target.matches('[data-global=playerCount],[data-global=roomCount]')) { expand(); page = 0; rows(); }
    };
    el.onclick = async e => {
      const t = e.target.closest('button'); if (!t) return;
      if (t.dataset.popTab) { tab = t.dataset.popTab; page = 0; query = ''; $('[data-pop-query]', el).value = ''; rows(); }
      if (t.dataset.page) { page += Number(t.dataset.page); rows(); }
      if (t.hasAttribute('data-add')) {
        const key = tab === 'players' ? 'playerCount' : 'roomCount', max = tab === 'players' ? data.limits.players : data.limits.rooms;
        if (policy[key] >= max) { toast(`เพิ่มได้สูงสุด ${max} รายการ`, true); return; }
        policy[key]++; expand(); $(`[data-global=${key}]`, el).value = policy[key];
        query = ''; $('[data-pop-query]', el).value = ''; page = Math.floor((policy[key] - 1) / pageSize); rows(); mark();
      }
      if (t.dataset.remove !== undefined) {
        policy[tab].splice(Number(t.dataset.remove), 1);
        const key = tab === 'players' ? 'playerCount' : 'roomCount'; policy[key]--;
        $(`[data-global=${key}]`, el).value = policy[key]; rows(); mark();
      }
      if (t.hasAttribute('data-reroll')) {
        const pool = namePool();
        if (pool.length < policy.players.length) { toast('เซิร์ฟเวอร์ยังไม่มีคลังชื่อใหม่ กรุณารีสตาร์ตเซิร์ฟเวอร์ก่อน', true); return; }
        const ok = await modal({ title: 'สุ่มชื่อใหม่ทั้งหมด', ok: 'สุ่มชื่อ',
          text: `สุ่มชื่อไม่ซ้ำให้ผู้เล่นจำลอง ${policy.playerCount} คนจากคลัง ${pool.length} ชื่อ ชื่อที่ตั้งเองจะถูกแทนที่ เจ้าของห้องจำลองจะได้ชื่อใหม่ด้วย ส่วนยศไม่เปลี่ยน กดบันทึกด้านบนเพื่อใช้จริง` });
        if (!ok) return;
        const next = shuffled(pool);
        policy.players.forEach((p, i) => { p.nickname = next[i]; });
        policy.rooms.forEach((r, i) => { r.leaderName = next[i]; });
        page = 0; query = ''; render();
      }
      if (t.hasAttribute('data-paste')) {
        const value = await modal({ title: 'วางรายชื่อผู้เล่น', text: 'หนึ่งชื่อในแต่ละบรรทัด รายชื่อนี้จะแทนรายการผู้เล่นจำลองทั้งหมด กดบันทึกด้านบนเพื่อใช้จริง', ok: 'ใช้รายชื่อนี้',
          input: { type: 'textarea', max: 20000, value: policy.players.slice(0, policy.playerCount).map(p => p.nickname).join('\n') } });
        if (value === null) return;
        const names = value.split(/\r?\n/).map(n => n.trim()).filter(Boolean);
        if (names.length > data.limits.players || new Set(names.map(n => n.toLowerCase())).size !== names.length || names.some(n => n.length > data.limits.nickname)) {
          toast('รายชื่อต้องไม่ซ้ำ ชื่อละไม่เกิน 32 ตัวอักษร สูงสุด 500 คน', true); return;
        }
        policy.players = names.map((nickname, i) => ({ nickname, rank: policy.players.find(p => p.nickname === nickname)?.rank ?? newRank() }));
        policy.playerCount = names.length; page = 0; query = ''; render();
      }
    };
    render();
  });
})();

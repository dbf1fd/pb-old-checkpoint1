'use strict';
// "ร้านค้า & อีเวนต์ / Season Pass": the Season Challenge seasons (game-server/src/gm/season.ts).
// A season opens and closes by itself at its start / end, so next month's season can wait in the list. Saving reaches the game
// at once (no "ส่งเข้าเกม"): online players see the running season change in their lobby box.
(() => {
  const G = window.GM;
  const { $, $$, api, esc, fmt, toLocalInput, fromLocalInput, toast, act, modal, formModal, icon, card, empty, loading, switchBox, seg, tag, tbl, itemPic, itemSearch, itemName, rankIcon, can } = G;

  const MAX_LEVELS = 100;
  const NAME_MAX = 20;
  const MONTHS = ['ม.ค.', 'ก.พ.', 'มี.ค.', 'เม.ย.', 'พ.ค.', 'มิ.ย.', 'ก.ค.', 'ส.ค.', 'ก.ย.', 'ต.ค.', 'พ.ย.', 'ธ.ค.'];
  const pad2 = n => String(n).padStart(2, '0');
  const when = iso => {
    if (!iso) return '—';
    const d = new Date(iso);
    return `${d.getDate()} ${MONTHS[d.getMonth()]} ${d.getFullYear()} · ${pad2(d.getHours())}:${pad2(d.getMinutes())}`;
  };
  /** "3 วัน 4 ชม." / "5 ชม. 20 นาที" / "12 นาที" */
  const span = ms => {
    const m = Math.max(0, Math.round(ms / 60000)), d = Math.floor(m / 1440), h = Math.floor((m % 1440) / 60), mi = m % 60;
    if (d) return h ? `${d} วัน ${h} ชม.` : `${d} วัน`;
    if (h) return mi ? `${h} ชม. ${mi} นาที` : `${h} ชม.`;
    return `${mi} นาที`;
  };
  const STATUS = {
    live: ['กำลังเปิด', 'green'], soon: ['รอเปิด', 'blue'], ended: ['จบแล้ว', ''], off: ['ปิดไว้', 'amber']
  };
  const statusTag = s => tag(STATUS[s][0], STATUS[s][1]);
  const term = g => (!g || !g.count ? '' : g.count >= 86400 ? `${fmt(Math.round(g.count / 86400))} วัน` : g.count >= 3600 ? `${fmt(Math.round(g.count / 3600))} ชม.` : g.count > 1 ? `${fmt(g.count)} ชิ้น` : '');
  /** local "YYYY-MM-DDTHH:mm" plus whole days / calendar months */
  const addTo = (local, { days = 0, months = 0 }) => {
    const d = new Date(local || Date.now());
    if (months) d.setMonth(d.getMonth() + months);
    if (days) d.setDate(d.getDate() + days);
    return toLocalInput(d.toISOString());
  };
  const nextHour = () => { const d = new Date(); d.setMinutes(0, 0, 0); d.setHours(d.getHours() + 1); return toLocalInput(d.toISOString()); };
  const statusAt = (ed, now = Date.now()) => {
    const s = new Date(ed.start).getTime(), e = new Date(ed.end).getTime();
    if (!ed.enabled) return 'off';
    if (now < s) return 'soon';
    if (now >= e) return 'ended';
    return 'live';
  };

  G.page('shop/season', async ({ el, acts, params }) => {
    let info = null;
    let ed = null; // the season being edited, null = the list
    let dirty = false;
    let tab = params.get('tab') === 'players' ? 'players' : 'setup';
    const pq = { season: 0, who: 'premium', q: '', page: 0 };

    const load = async () => { info = await api('/api/seasons'); };
    const byStart = () => [...info.seasons].sort((a, b) => new Date(a.start) - new Date(b.start));

    // ------------------------------------------------------------ list

    const runningSeason = () => info.seasons.find(s => s.running);
    const tabs = () => {
      const live = runningSeason();
      return `<div class="subtabs ss-tabs"><button type="button" data-tab="setup" class="${tab === 'setup' ? 'on' : ''}">${icon('gear')}ตั้งค่าซีซัน</button>
        <button type="button" data-tab="players" class="${tab === 'players' ? 'on' : ''}">${icon('players')}ผู้เล่นที่มีบัตรพรีเมียม${live && live.buyers ? `<span class="n">${fmt(live.buyers)}</span>` : ''}</button></div>`;
    };
    const draw = () => (tab === 'players' ? drawPlayers() : drawList());

    // ------------------------------------------------------------ players tab

    async function drawPlayers() {
      ed = null; dirty = false;
      acts.innerHTML = '';
      const list = byStart();
      if (!pq.season || !list.some(s => s.id === pq.season)) pq.season = (runningSeason() || list[list.length - 1] || { id: 0 }).id;
      const s = list.find(x => x.id === pq.season);
      el.innerHTML = `${tabs()}${card({ title: 'ผู้เล่นใน Season Pass', ico: 'players', tone: 't-blue', flush: true,
        desc: 'ค้นหาด้วยชื่อหรือ UID · กด “ยกเลิกบัตร” เพื่อเอาบัตรพรีเมียมคืน (ของที่ได้ไปแล้วยังอยู่ · เลือกคืน Diamond ได้)',
        body: `<div class="toolbar ss-tools">
            <label class="row nw small"><span class="muted">ซีซัน</span><select data-pseason>${list.map(x => `<option value="${x.id}" ${x.id === pq.season ? 'selected' : ''}>${esc(x.name)}${x.running ? ' (กำลังเปิด)' : ''}</option>`).join('')}</select></label>
            <span data-who>${seg([['premium', 'มีบัตรพรีเมียม'], ['all', 'ทุกคนที่เล่น']], pq.who, 'pwho')}</span>
            <label class="search grow">${icon('search')}<input type="search" data-pq placeholder="ชื่อผู้เล่น ชื่อบัญชี หรือ UID" value="${esc(pq.q)}"></label>
          </div><div data-plist>${s ? loading : empty('ยังไม่มีซีซัน', 'calendar')}</div>` })}`;
      if (s) await loadPlayers();
    }
    async function loadPlayers() {
      const box = $('[data-plist]', el);
      if (!box) return;
      const s = info.seasons.find(x => x.id === pq.season);
      try {
        const r = await api(`/api/seasons/${pq.season}/players?who=${pq.who}&q=${encodeURIComponent(pq.q)}&page=${pq.page}`);
        if (!$('[data-plist]', el) || tab !== 'players') return;
        const pages = Math.max(1, Math.ceil(r.total / r.size));
        const row = p => `<tr>
            <td><a class="ss-who" href="#/player/${esc(p.id)}">${rankIcon(p.rank, 'md')}<span><b>${esc(p.nickname || '(ยังไม่ตั้งชื่อ)')}</b><small>${esc(p.username)}</small></span></a></td>
            <td class="mono">${esc(p.id)}</td>
            <td>เลเวล <b>${fmt(p.level)}</b>${s ? `<span class="muted"> / ${s.levels.length}</span>` : ''}</td>
            <td>${fmt(p.exp)}</td>
            <td>${p.premium ? tag('พรีเมียม', 'amber') : tag('ฟรี')}</td>
            <td>${p.online ? tag('ออนไลน์', 'green') : '<span class="muted small">ออฟไลน์</span>'}</td>
            <td class="r"><div class="ss-acts end">${p.level > 0 || p.exp > 0 ? `<button type="button" class="btn sm good" data-reset="${esc(p.id)}">${icon('refresh')}รีเซ็ตเลเวล</button>` : ''}
              ${p.premium ? `<button type="button" class="btn sm bad" data-revoke="${esc(p.id)}" data-nick="${esc(p.nickname)}">ยกเลิกบัตร</button>` : ''}</div></td></tr>`;
        $('[data-plist]', el).innerHTML = r.players.length
          ? tbl('<th>ผู้เล่น</th><th>UID</th><th>ความคืบหน้า</th><th>EXP ซีซัน</th><th>บัตร</th><th>สถานะ</th><th></th>', r.players.map(row).join(''))
            + `<div class="row ss-pager"><span class="muted small grow">ทั้งหมด ${fmt(r.total)} คน</span>${pages > 1 ? `<button type="button" class="btn sm good" data-ppage="${pq.page - 1}" ${pq.page <= 0 ? 'disabled' : ''}>ก่อนหน้า</button>
              <span class="small">หน้า ${pq.page + 1} / ${pages}</span><button type="button" class="btn sm good" data-ppage="${pq.page + 1}" ${pq.page + 1 >= pages ? 'disabled' : ''}>ถัดไป</button>` : ''}</div>`
          : empty(pq.q ? 'ไม่พบผู้เล่นที่ค้นหา' : pq.who === 'premium' ? 'ยังไม่มีใครซื้อบัตรพรีเมียมในซีซันนี้' : 'ยังไม่มีใครเล่นซีซันนี้', 'players');
      } catch (e) { box.innerHTML = `<div class="err-box">${esc(e.message)}</div>`; }
    }
    async function revoke(button) {
      const id = button.dataset.revoke, nick = button.dataset.nick || `UID ${id}`;
      const s = info.seasons.find(x => x.id === pq.season);
      const price = s ? s.price : 0;
      const choice = await formModal({
        title: `ยกเลิกบัตรพรีเมียมของ ${nick}?`, ok: 'ยกเลิกบัตร', danger: true,
        html: `<p>ผู้เล่นจะเหลือบัตรฟรี เลเวลถัดไปได้แค่รางวัลฟรี · ของพรีเมียมที่ได้ไปแล้วยังอยู่ในกระเป๋า · ซื้อบัตรใหม่ได้ภายหลัง (ไม่ได้ของซ้ำ)</p>
          ${can('give') && price > 0 ? `<label class="setting ss-switch"><span><b>คืน ${fmt(price)} Diamond ให้ผู้เล่น</b><small>ราคาบัตรของซีซันนี้</small></span>${switchBox(false, 'name="refund"')}</label>` : ''}`,
        onSubmit: form => ({ refund: !!(form.elements.refund && form.elements.refund.checked) })
      });
      if (!choice) return;
      await act(button, () => api(`/api/seasons/players/${id}/revoke`, { method: 'POST', body: choice }), async () => { await load(); await loadPlayers(); });
    }
    /** level back to 0: a popup lists what the season gave the player; the GM ticks what to take back from the inventory */
    async function resetLevel(button) {
      button.disabled = true;
      let r;
      try { r = await api(`/api/seasons/players/${button.dataset.reset}/rewards`); }
      catch (e) { toast(e.message, true); return; }
      finally { if (button.isConnected) button.disabled = false; }
      const nick = r.nickname || `UID ${r.id}`, mayTake = can('give');
      const held = r.items.filter(i => i.owned.length);
      const levelsText = i => {
        const free = i.levels.filter(l => l.track === 'free').map(l => l.level), prem = i.levels.filter(l => l.track === 'premium').map(l => l.level);
        return [free.length ? `ฟรี เลเวล ${free.join(', ')}` : '', prem.length ? `พรีเมียม เลเวล ${prem.join(', ')}` : ''].filter(Boolean).join(' · ');
      };
      const itemRow = i => `<label class="ss-take ${i.owned.length ? '' : 'gone'}">
          ${mayTake && i.owned.length ? `<input type="checkbox" name="take" value="${esc(i.owned.map(o => o.objectId).join(','))}">` : '<span class="ss-take-x"></span>'}
          ${itemPic(i.itemId, null, 'sm')}<span class="ss-take-name"><b>${esc(i.name)}</b><small>${esc(levelsText(i))}${term(i) ? ` · ครั้งละ ${term(i)}` : ''}</small></span>
          ${i.owned.length ? tag('มีในกระเป๋า', 'green') : '<span class="muted small">ไม่มีแล้ว</span>'}</label>`;
      const choice = await formModal({
        title: `รีเซ็ตเลเวลซีซันของ ${nick}?`, ok: 'รีเซ็ตเลเวล', danger: true,
        html: `<p>เลเวล <b>${fmt(r.level)}</b> → 0 · EXP ซีซัน <b>${fmt(r.exp)}</b> → 0 · ผ่านเลเวลอีกครั้งจะได้ของรางวัลอีกครั้ง</p>
          ${r.premium ? `<label class="setting ss-switch"><span><b>เก็บบัตรพรีเมียมไว้</b><small>ปิด = ยกเลิกบัตรพรีเมียมด้วย (ไม่คืน Diamond)</small></span>${switchBox(true, 'name="keepPremium"')}</label>` : ''}
          <div class="ss-take-h"><b>ของที่ได้จากซีซันนี้ ${fmt(r.items.length)} อย่าง</b>${mayTake && held.length ? `<span class="grow"></span>
            <button type="button" class="btn sm plain" data-all="1">เลือกทั้งหมด</button><button type="button" class="btn sm plain" data-all="0">ไม่เลือก</button>` : ''}</div>
          ${r.items.length ? `<div class="ss-take-list">${r.items.map(itemRow).join('')}</div>` : '<p class="hint">ยังไม่ได้ของรางวัลจากซีซันนี้</p>'}
          <p class="hint" data-takesum>${mayTake ? (held.length ? 'ติ๊กของที่จะดึงคืน · ไม่ติ๊ก = ผู้เล่นเก็บไว้ · ดึงคืน = ลบไอเทมนั้นทั้งชิ้นออกจากกระเป๋า (รวมที่ได้จากทางอื่น เช่น ซื้อเอง)' : 'ผู้เล่นไม่มีของจากซีซันนี้ในกระเป๋าแล้ว')
            : 'บัญชี GM นี้ไม่มีสิทธิ์ “ให้ของ / เงิน” จึงดึงของคืนไม่ได้ — รีเซ็ตได้แค่เลเวล'}</p>`,
        setup: form => {
          const sum = () => {
            const n = $$('[name=take]:checked', form).length, el2 = $('[data-takesum]', form);
            if (mayTake && held.length) el2.innerHTML = n ? `จะดึงคืน <b>${n}</b> อย่าง (ลบไอเทมนั้นทั้งชิ้นออกจากกระเป๋า)` : 'ไม่ได้ติ๊ก = ผู้เล่นเก็บของไว้ทั้งหมด';
          };
          form.addEventListener('click', e => { const b = e.target.closest('[data-all]'); if (b) { $$('[name=take]', form).forEach(c => { c.checked = b.dataset.all === '1'; }); sum(); } });
          form.addEventListener('change', sum);
        },
        onSubmit: form => ({
          take: $$('[name=take]:checked', form).flatMap(c => c.value.split(',')),
          keepPremium: form.elements.keepPremium ? form.elements.keepPremium.checked : true
        })
      });
      if (!choice) return;
      await act(button, () => api(`/api/seasons/players/${r.id}/reset`, { method: 'POST', body: choice }), async () => { await load(); await loadPlayers(); });
    }
    const reloadPlayers = G.debounce(() => { pq.page = 0; loadPlayers(); }, 300);

    function drawList() {
      ed = null; dirty = false;
      acts.innerHTML = `<button type="button" class="btn go lg" data-new>${icon('plus')}เพิ่มซีซันใหม่</button>`;
      const now = Date.now(), list = byStart();
      const live = list.find(s => s.running), next = list.filter(s => s.status === 'soon').sort((a, b) => new Date(a.start) - new Date(b.start))[0];
      const nowCard = `<div class="ss-now">
        <div class="ss-now-main ${live ? 'on' : ''}">
          <span class="ss-dot"></span>
          ${live ? `<div><small>ตอนนี้ผู้เล่นเห็น</small><b>${esc(live.name)}</b>
              <span>ปิดเองใน <b>${span(new Date(live.end) - now)}</b> · ${when(live.end)}</span>
              <div class="ss-bar"><i style="width:${Math.min(100, Math.max(0, (now - new Date(live.start)) / (new Date(live.end) - new Date(live.start)) * 100)).toFixed(1)}%"></i></div></div>`
            : `<div><small>ตอนนี้</small><b>ไม่มีซีซันเปิด</b><span>ผู้เล่นจะไม่เห็นกล่อง Season Pass ในล็อบบี้</span></div>`}
        </div>
        <div class="ss-now-next">${next ? `<small>ซีซันถัดไป</small><b>${esc(next.name)}</b><span>เปิดเองในอีก <b>${span(new Date(next.start) - now)}</b> · ${when(next.start)}</span>`
          : `<small>ซีซันถัดไป</small><b class="muted">ยังไม่ได้ตั้ง</b><span>กด “เพิ่มซีซันใหม่” เพื่อตั้งล่วงหน้า — ถึงเวลาแล้วเปิดเอง</span>`}</div>
      </div>`;
      const row = s => {
        const days = Math.round((new Date(s.end) - new Date(s.start)) / 86400e3);
        return `<div class="ss-row ${s.status}" data-id="${s.id}">
          <div class="ss-when"><span>${when(s.start)}</span><i>ถึง</i><span>${when(s.end)}</span></div>
          <div class="ss-what"><div class="row nw">${statusTag(s.status)}<b>${esc(s.name)}</b><span class="muted small">#${s.id}</span></div>
            <small>${days} วัน · ${s.levels.length} เลเวล · ${s.premium ? `พรีเมียม ${fmt(s.price)} Diamond` : 'ไม่มีพรีเมียม'}${s.maxDaily ? ` · EXP ต่อวันไม่เกิน ${fmt(s.maxDaily)}` : ''}
            ${s.players || s.buyers ? ` · ผู้เล่น ${fmt(s.players)} คน (ซื้อพรีเมียม ${fmt(s.buyers)})` : ''}</small>
            ${s.status === 'soon' ? `<small class="ss-hint">เปิดเองในอีก ${span(new Date(s.start) - now)}</small>` : s.status === 'live' ? `<small class="ss-hint">เหลือเวลา ${span(new Date(s.end) - now)}</small>` : ''}</div>
          <div class="ss-acts">
            <button type="button" class="btn sm good" data-edit="${s.id}">${icon('pencil')}แก้ไข</button>
            <button type="button" class="btn sm plain" data-copy-next="${s.id}" title="สร้างซีซันใหม่ต่อจากซีซันนี้ ใช้เลเวลและรางวัลเดิม">${icon('plus')}ทำซีซันต่อ</button>
            <button type="button" class="btn sm sq plain" data-del="${s.id}" title="ลบซีซัน">${icon('trash')}</button>
          </div></div>`;
      };
      el.innerHTML = `${tabs()}${nowCard}
        ${card({ title: 'ซีซันทั้งหมด', desc: 'เรียงตามวันเริ่ม · ถึงวันเริ่มเปิดเอง ถึงวันจบปิดเอง — ตั้งซีซันเดือนหน้ารอไว้ได้เลย', ico: 'calendar', tone: 't-violet',
          flush: true, body: list.length ? `<div class="ss-list">${list.map(row).join('')}</div>` : empty('ยังไม่มีซีซัน — กด “เพิ่มซีซันใหม่”', 'calendar') })}
        ${card({ title: 'ราคาซื้อเลเวล', desc: 'ราคาต่อ 1 เลเวล (Diamond) · ข้ามหลายเลเวลจ่ายตามจำนวนเลเวลที่ได้ เช่น ยังไม่ผ่านเลเวลไหนแล้วซื้อ LEVEL 50 = 50 เท่า · ใช้กับทุกซีซัน', ico: 'coin', tone: 't-orange',
          body: `<form class="row" data-lp><label class="field" style="max-width:220px"><span>Diamond ต่อเลเวล</span><input type="number" min="1" step="1" name="price" value="${info.levelPrice || ''}"></label>
            <button type="submit" class="btn good" style="align-self:flex-end">${icon('check')}บันทึกราคา</button></form>` })}`;
    }

    // ------------------------------------------------------------ editor

    const fromSeason = s => {
      let prev = 0;
      return {
        id: s.id, name: s.name, enabled: s.enabled, free: s.free, premium: s.premium, price: s.price, maxDaily: s.maxDaily,
        start: toLocalInput(s.start), end: toLocalInput(s.end),
        levels: s.levels.map(l => { const inc = l.exp - prev; prev = l.exp; return { inc, free: l.free, a: l.a, b: l.b }; })
      };
    };
    /** a new season after `base` (or after the last one): same levels and rewards, starting when it ends */
    function newSeason(base) {
      const list = byStart(), from = base || list[list.length - 1];
      const lastEnd = list.reduce((m, s) => Math.max(m, new Date(s.end).getTime()), 0);
      const startMs = Math.max(base ? new Date(base.end).getTime() : lastEnd, Date.now());
      const start = startMs > Date.now() ? toLocalInput(new Date(startMs).toISOString()) : nextHour();
      const e = from ? fromSeason(from) : { free: true, premium: true, price: 10000, maxDaily: 0, levels: Array.from({ length: 50 }, (_, i) => ({ inc: 500 * (i + 1), free: null, a: null, b: null })) };
      return { ...e, id: 0, name: `ซีซัน ${info.seasons.length + 1}`, enabled: true, start, end: addTo(start, { months: 1 }) };
    }

    const lvTotal = i => ed.levels.slice(0, i + 1).reduce((n, l) => n + (Number(l.inc) || 0), 0);
    const rewardCell = (i, k) => {
      const g = ed.levels[i][k];
      if (!g) return `<button type="button" class="ss-rw none" data-pick="${i}:${k}">${icon('plus')}<span>เลือก</span></button>`;
      return `<div class="ss-rw ${g.shown === false || g.missing ? 'warn' : ''}" title="${esc(g.name)}${g.missing ? ' — ไม่พบในร้าน' : g.shown === false ? ' — เกมเวอร์ชันเว็บไม่แสดงไอเทมนี้' : ''}">
        <button type="button" class="ss-rw-pick" data-pick="${i}:${k}">${itemPic(g.itemId, null, 'sm')}<span><b>${esc(g.name)}</b>${term(g) ? `<small>${term(g)}</small>` : ''}</span></button>
        <button type="button" class="ss-x" data-clear="${i}:${k}" title="เอาออก">×</button></div>`;
    };
    const levelRows = () => ed.levels.map((l, i) => `<tr data-lv="${i}">
        <td class="ss-lv">${i + 1}</td>
        <td><input type="number" min="1" step="1" data-inc="${i}" value="${l.inc}"></td>
        <td class="ss-total muted" data-total="${i}">${fmt(lvTotal(i))}</td>
        <td class="ss-free ${ed.free ? '' : 'dim'}">${rewardCell(i, 'free')}</td>
        <td class="ss-prem ${ed.premium ? '' : 'dim'}">${rewardCell(i, 'a')}</td>
        <td class="ss-prem ${ed.premium ? '' : 'dim'}">${rewardCell(i, 'b')}</td>
        <td><button type="button" class="btn sm sq plain" data-rm="${i}" title="ลบเลเวลนี้">${icon('trash')}</button></td></tr>`).join('');

    function summary() {
      const s = new Date(ed.start), e = new Date(ed.end), now = Date.now();
      if (!ed.start || !ed.end || Number.isNaN(s.getTime()) || Number.isNaN(e.getTime())) return '<span class="bad-text">ใส่วันเวลาเริ่มและจบ</span>';
      if (e <= s) return '<span class="bad-text">วันจบต้องอยู่หลังวันเริ่ม</span>';
      const st = statusAt(ed, now);
      const clash = ed.enabled && info.seasons.find(o => o.id !== ed.id && o.enabled && s < new Date(o.end) && new Date(o.start) < e);
      const what = st === 'off' ? 'ปิดไว้ — จะไม่เปิดแม้ถึงเวลา' : st === 'soon' ? `จะเปิดเองในอีก <b>${span(s - now)}</b>` : st === 'live' ? `<b>เปิดทันที</b>ที่กดบันทึก · ปิดเองในอีก ${span(e - now)}` : 'เวลานี้ผ่านไปแล้ว — ซีซันจะไม่เปิด';
      return `${statusTag(st)} <span>${what}</span> <span class="muted">· ยาว ${span(e - s)}</span>${clash ? `<div class="bad-text">ช่วงเวลาทับกับ “${esc(clash.name)}” (${when(clash.start)} – ${when(clash.end)})</div>` : ''}`;
    }

    function drawEditor() {
      acts.innerHTML = `<button type="button" class="btn plain" data-back>${icon('back')}กลับไปรายการ</button>`;
      const others = byStart().filter(s => s.id !== ed.id);
      el.innerHTML = `<form class="ss-ed" data-ed autocomplete="off">
        <div class="ss-steps">
        ${card({ title: '1 · ชื่อและเวลา', desc: 'ถึงวันเริ่มเปิดเอง ถึงวันจบปิดเอง', ico: 'calendar', tone: 't-violet', body: `
          <div class="form">
            <label class="field full"><span>ชื่อซีซัน <small data-namec>${ed.name.length}/${NAME_MAX} ตัวอักษร · ผู้เล่นเห็นชื่อนี้</small></span><input name="name" maxlength="${NAME_MAX}" value="${esc(ed.name)}" placeholder="เช่น ซีซันพฤศจิกายน"></label>
            <label class="field"><span>เริ่ม</span><input type="datetime-local" name="start" value="${ed.start}"></label>
            <label class="field"><span>จบ</span><input type="datetime-local" name="end" value="${ed.end}"></label>
            <div class="field full"><span>ตั้งเร็ว</span><div class="row">
              <button type="button" class="btn sm good" data-start="now">เริ่มตอนนี้</button>
              ${others.length ? '<button type="button" class="btn sm good" data-start="after">เริ่มต่อจากซีซันล่าสุด</button>' : ''}
              <span class="ss-sep"></span><span class="muted small">ยาว</span>
              ${[['d', 7, '7 วัน'], ['d', 14, '14 วัน'], ['m', 1, '1 เดือน'], ['m', 2, '2 เดือน'], ['m', 3, '3 เดือน']].map(([k, n, l]) => `<button type="button" class="btn sm good" data-len="${k}${n}">${l}</button>`).join('')}
            </div></div>
            <div class="field full ss-sum" data-sum>${summary()}</div>
            <label class="setting full ss-switch"><span><b>เปิดใช้งาน</b><small>ปิดสวิตช์ = ซีซันนี้จะไม่เปิด แม้ถึงเวลา</small></span>${switchBox(ed.enabled, 'name="enabled"')}</label>
          </div>` })}
        ${card({ title: '2 · บัตรและ EXP', desc: 'รางวัลฟรีได้ทุกคน · พรีเมียมต้องซื้อบัตรด้วย Diamond', ico: 'ticket', tone: 't-orange', body: `
          <div class="form">
            <label class="setting full ss-switch"><span><b>รางวัลฟรี</b><small>ทุกคนได้ของช่อง “ฟรี” เมื่อผ่านเลเวล</small></span>${switchBox(ed.free, 'name="free"')}</label>
            <label class="setting full ss-switch"><span><b>บัตรพรีเมียม</b><small>คนที่ซื้อบัตรได้ของช่อง “พรีเมียม 1, 2” เพิ่ม (ซื้อทีหลังก็ได้ของเลเวลที่ผ่านมาแล้ว)</small></span>${switchBox(ed.premium, 'name="premium"')}</label>
            <label class="field"><span>ราคาบัตรพรีเมียม <small>Diamond</small></span><input type="number" min="0" step="1" name="price" value="${ed.price}"></label>
            <label class="field"><span>EXP ซีซันสูงสุดต่อวัน <small>0 = ไม่จำกัด</small></span><input type="number" min="0" step="1" name="maxDaily" value="${ed.maxDaily}"></label>
            <p class="hint full">ผู้เล่นได้ EXP ซีซันจากการเล่นจบแมตช์ (ประมาณ 15% ของ EXP ที่ได้ในแมตช์)</p>
          </div>` })}
        </div>
        ${card({ title: `3 · เลเวลและของรางวัล`, desc: '“EXP เลเวลนี้” = EXP ซีซันที่ต้องเก็บเพื่อผ่านเลเวลนั้น · กดช่องของรางวัลเพื่อเลือกไอเทม', ico: 'gift', tone: 't-green',
          acts: `<span class="tag" data-lvcount>${ed.levels.length} เลเวล</span>`, flush: true, body: `
          <div class="toolbar ss-tools">
            <button type="button" class="btn sm good" data-addlv>${icon('plus')}เพิ่มเลเวล</button>
            <button type="button" class="btn sm good" data-autoexp>ตั้ง EXP ทีเดียวทุกเลเวล</button>
            ${others.length ? `<label class="row nw small"><span class="muted">คัดลอกเลเวล + รางวัลจาก</span><select data-copyfrom><option value="">— เลือกซีซัน —</option>${others.map(s => `<option value="${s.id}">${esc(s.name)} (${s.levels.length} เลเวล)</option>`).join('')}</select></label>` : ''}
          </div>
          <div class="tbl ss-tbl"><table><thead><tr><th>เลเวล</th><th>EXP เลเวลนี้</th><th>EXP รวม</th><th>ฟรี</th><th>พรีเมียม 1</th><th>พรีเมียม 2</th><th></th></tr></thead>
            <tbody data-rows>${levelRows()}</tbody></table></div>` })}
        <div class="savebar ss-save"><span class="grow" data-dirty>${ed.id ? `แก้ไข <b>${esc(ed.name)}</b>` : 'ซีซันใหม่'} · บันทึกแล้วมีผลในเกมทันที</span>
          ${ed.id ? `<button type="button" class="btn plain" data-back>ยกเลิก</button>` : ''}
          <button type="submit" class="btn go lg">${icon('check')}บันทึกซีซัน</button></div>
      </form>`;
    }
    const redrawRows = () => {
      $('[data-rows]', el).innerHTML = levelRows();
      $('[data-lvcount]', el).textContent = `${ed.levels.length} เลเวล`;
    };
    const redrawSum = () => { const s = $('[data-sum]', el); if (s) s.innerHTML = summary(); };
    const touch = () => {
      dirty = true;
      const d = $('[data-dirty]', el);
      if (d) d.innerHTML = `<b class="ss-unsaved">ยังไม่ได้บันทึก</b> · บันทึกแล้วมีผลในเกมทันที`;
    };

    function openEditor(e) { ed = e; dirty = false; drawEditor(); window.scrollTo(0, 0); }
    async function leaveEditor() {
      if (dirty && !(await modal({ title: 'ออกโดยไม่บันทึก?', text: 'สิ่งที่แก้ไว้ในซีซันนี้จะหายไป', ok: 'ออกเลย', danger: true }))) return;
      drawList();
    }

    function pickReward(i, k) {
      const label = k === 'free' ? 'ฟรี' : k === 'a' ? 'พรีเมียม 1' : 'พรีเมียม 2';
      return formModal({
        title: `เลือกของรางวัล · เลเวล ${i + 1} · ${label}`, okHidden: true,
        html: '<p class="hint">ค้นหาไอเทม แล้วเลือกแบบ (ระยะเวลา / จำนวน)</p><div data-s></div><div data-v></div>',
        setup: (form, close) => {
          itemSearch($('[data-s]', form), async item => {
            const box = $('[data-v]', form);
            box.innerHTML = loading;
            try {
              const goods = await api(`/api/goods?item=${item.id}`);
              if (!goods.length) { box.innerHTML = '<div class="err-box" style="margin-top:12px">ไอเทมนี้ยังไม่มีในร้านที่เกมใช้อยู่ — ตั้งราคาในหน้า “ไอเทมในร้าน” แล้วกด “ส่งเข้าเกม” ก่อน (ซ่อนไว้ก็ได้)</div>'; return; }
              if (goods.length === 1) { close({ ...goods[0], name: itemName(item) || goods[0].name, shown: true }); return; }
              box.innerHTML = `<div class="field" style="margin-top:12px"><span>เลือกแบบของ ${esc(itemName(item))}</span><div class="chips-pick">${goods.map((g, n) =>
                `<button type="button" class="btn sm" data-g="${n}">${esc(term(g) || g.name)}</button>`).join('')}</div></div>`;
              box.onclick = ev => { const b = ev.target.closest('[data-g]'); if (b) close({ ...goods[Number(b.dataset.g)], name: itemName(item) || goods[0].name, shown: true }); };
            } catch (err) { box.innerHTML = `<div class="err-box">${esc(err.message)}</div>`; }
          });
        }
      }).then(g => { if (g && g.goodId) { ed.levels[i][k] = g; touch(); redrawRows(); } });
    }

    function autoExp() {
      const first = ed.levels[0] ? ed.levels[0].inc : 500;
      const step = ed.levels[1] ? ed.levels[1].inc - ed.levels[0].inc : 500;
      return formModal({
        title: 'ตั้ง EXP ทีเดียวทุกเลเวล', ok: 'ใช้ค่านี้',
        html: `<div class="form">
          <label class="field"><span>จำนวนเลเวล <small>1–${MAX_LEVELS}</small></span><input type="number" name="n" min="1" max="${MAX_LEVELS}" value="${ed.levels.length || 50}"></label>
          <label class="field"><span>EXP เลเวลแรก</span><input type="number" name="first" min="1" value="${first}"></label>
          <label class="field"><span>เพิ่มขึ้นทุกเลเวล <small>0 = ทุกเลเวลเท่ากัน</small></span><input type="number" name="step" min="0" value="${Math.max(0, step)}"></label>
          <p class="hint full" data-prev></p></div>
          <p class="hint">ของรางวัลที่ตั้งไว้ยังอยู่ครบ (เลเวลที่เกินจะถูกตัดออก)</p>`,
        setup: form => {
          const prev = () => {
            const n = Number(form.elements.n.value) || 0, f = Number(form.elements.first.value) || 0, s = Number(form.elements.step.value) || 0;
            let total = 0;
            for (let i = 0; i < n; i++) total += f + s * i;
            $('[data-prev]', form).innerHTML = n > 0 ? `ตัวอย่าง: ${[0, 1, 2].filter(i => i < n).map(i => fmt(f + s * i)).join(', ')}${n > 3 ? ' …' : ''} · เลเวลสุดท้ายต้องใช้ EXP รวม <b>${fmt(total)}</b>` : '';
          };
          form.oninput = prev; prev();
        },
        onSubmit: form => {
          const n = Number(form.elements.n.value), f = Number(form.elements.first.value), s = Number(form.elements.step.value) || 0;
          if (!(n >= 1 && n <= MAX_LEVELS) || !(f >= 1) || s < 0) { toast(`ใส่จำนวนเลเวล 1–${MAX_LEVELS} และ EXP มากกว่า 0`, true); return false; }
          ed.levels = Array.from({ length: n }, (_, i) => ({ ...(ed.levels[i] || { free: null, a: null, b: null }), inc: Math.round(f + s * i) }));
          touch(); redrawRows();
          return true;
        }
      });
    }

    async function save(button) {
      const levels = [];
      let total = 0;
      for (let i = 0; i < ed.levels.length; i++) {
        const inc = Math.round(Number(ed.levels[i].inc));
        if (!(inc > 0)) { toast(`EXP เลเวล ${i + 1} ต้องมากกว่า 0`, true); return; }
        total += inc;
        const l = ed.levels[i];
        levels.push({ exp: total, free: l.free ? l.free.goodId : 0, a: l.a ? l.a.goodId : 0, b: l.b ? l.b.goodId : 0 });
      }
      const body = { id: ed.id || undefined, name: ed.name, enabled: ed.enabled, free: ed.free, premium: ed.premium, price: Number(ed.price) || 0,
        maxDaily: Number(ed.maxDaily) || 0, start: fromLocalInput(ed.start), end: fromLocalInput(ed.end), levels };
      await act(button, () => api('/api/seasons', { method: 'POST', body }), async () => { await load(); drawList(); });
    }

    // ------------------------------------------------------------ events

    async function onButton(t) {
      const d = t.dataset;
      if (d.tab) {
        if (d.tab === tab) return;
        tab = d.tab;
        G.setQuery('shop/season', tab === 'players' ? 'tab=players' : '');
        draw(); return;
      }
      if (d.revoke) { await revoke(t); return; }
      if (d.reset) { await resetLevel(t); return; }
      if (d.ppage !== undefined) { pq.page = Math.max(0, Number(d.ppage)); await loadPlayers(); return; }
      if (d.pwho) { pq.who = d.pwho; $$('[data-pwho]', el).forEach(b => b.classList.toggle('on', b.dataset.pwho === pq.who)); pq.page = 0; await loadPlayers(); return; }
      if (d.edit) { const s = info.seasons.find(x => x.id === Number(d.edit)); if (s) openEditor(fromSeason(s)); }
      else if (d.copyNext) { const s = info.seasons.find(x => x.id === Number(d.copyNext)); if (s) { openEditor(newSeason(s)); touch(); } }
      else if (d.del) {
        const s = info.seasons.find(x => x.id === Number(d.del));
        if (!s) return;
        const ok = await modal({ title: `ลบซีซัน “${s.name}”?`, danger: true, ok: 'ลบซีซัน',
          text: s.status === 'live' ? 'ซีซันนี้กำลังเปิดอยู่ — ลบแล้วผู้เล่นจะไม่เห็น Season Pass จนกว่าซีซันถัดไปจะเปิด (ของที่ผู้เล่นได้ไปแล้วยังอยู่)'
            : 'ลบแล้วเอาคืนไม่ได้ (ของที่ผู้เล่นได้ไปแล้วยังอยู่)' });
        if (ok) await act(t, () => api(`/api/seasons/${s.id}`, { method: 'DELETE' }), async () => { await load(); drawList(); });
      }
      else if (d.back !== undefined) await leaveEditor();
      else if (d.start) {
        const f = $('[data-ed]', el);
        // moving the start keeps the length
        const len = new Date(ed.end) - new Date(ed.start);
        if (d.start === 'now') { const n = new Date(); n.setSeconds(0, 0); ed.start = toLocalInput(n.toISOString()); }
        else { const last = info.seasons.filter(s => s.id !== ed.id).reduce((m, s) => Math.max(m, new Date(s.end).getTime()), 0); if (last) ed.start = toLocalInput(new Date(last).toISOString()); }
        ed.end = toLocalInput(new Date(new Date(ed.start).getTime() + (len > 0 ? len : 30 * 86400e3)).toISOString());
        f.elements.start.value = ed.start; f.elements.end.value = ed.end;
        touch(); redrawSum();
      }
      else if (d.len) {
        const f = $('[data-ed]', el), n = Number(d.len.slice(1));
        ed.end = addTo(ed.start, d.len[0] === 'm' ? { months: n } : { days: n });
        f.elements.end.value = ed.end;
        touch(); redrawSum();
      }
      else if (d.addlv !== undefined) {
        if (ed.levels.length >= MAX_LEVELS) { toast(`ใส่ได้สูงสุด ${MAX_LEVELS} เลเวล`, true); return; }
        const last = ed.levels[ed.levels.length - 1], prev = ed.levels[ed.levels.length - 2];
        ed.levels.push({ inc: last ? last.inc + (prev ? Math.max(0, last.inc - prev.inc) : 0) : 500, free: null, a: null, b: null });
        touch(); redrawRows();
        const rows = $$('[data-lv]', el); if (rows.length) rows[rows.length - 1].scrollIntoView({ block: 'nearest' });
      }
      else if (d.autoexp !== undefined) await autoExp();
      else if (d.rm) {
        if (ed.levels.length <= 1) { toast('ซีซันต้องมีอย่างน้อย 1 เลเวล', true); return; }
        ed.levels.splice(Number(d.rm), 1); touch(); redrawRows();
      }
      else if (d.pick) { const [i, k] = d.pick.split(':'); await pickReward(Number(i), k); }
      else if (d.clear) { const [i, k] = d.clear.split(':'); ed.levels[Number(i)][k] = null; touch(); redrawRows(); }
      else if (d.new !== undefined) { openEditor(newSeason(null)); touch(); }
    }
    // the header buttons (new / back) live outside the page body
    for (const root of [el, acts]) root.onclick = e => { const b = e.target.closest('button'); if (b && root.contains(b) && b.type !== 'submit') onButton(b); };
    el.oninput = e => {
      const t = e.target;
      if (t.matches('[data-pq]')) { pq.q = t.value; reloadPlayers(); return; }
      if (!ed) return;
      if (t.dataset.inc !== undefined) {
        ed.levels[Number(t.dataset.inc)].inc = Number(t.value);
        ed.levels.forEach((_, i) => { const c = $(`[data-total="${i}"]`, el); if (c) c.textContent = fmt(lvTotal(i)); });
        touch(); return;
      }
      if (!t.name) return;
      if (t.type === 'checkbox') ed[t.name] = t.checked;
      else ed[t.name] = t.value;
      if (t.name === 'name') $('[data-namec]', el).textContent = `${t.value.length}/${NAME_MAX} ตัวอักษร · ผู้เล่นเห็นชื่อนี้`;
      if (t.name === 'free') $$('.ss-free', el).forEach(c => c.classList.toggle('dim', !t.checked));
      if (t.name === 'premium') $$('.ss-prem', el).forEach(c => c.classList.toggle('dim', !t.checked));
      touch(); redrawSum();
    };
    el.onchange = e => {
      const t = e.target;
      if (t.matches('[data-pseason]')) { pq.season = Number(t.value); pq.page = 0; loadPlayers(); return; }
      if (ed && t.matches('[data-copyfrom]') && t.value) {
        const s = info.seasons.find(x => x.id === Number(t.value));
        t.value = '';
        if (!s) return;
        ed.levels = fromSeason(s).levels; touch(); redrawRows();
        toast(`คัดลอก ${s.levels.length} เลเวลจาก “${s.name}” แล้ว — อย่าลืมกดบันทึก`);
      }
    };
    el.addEventListener('submit', e => {
      e.preventDefault();
      const f = e.target;
      if (f.matches('[data-ed]')) save($('button[type=submit]', f));
      else if (f.matches('[data-lp]')) act($('button[type=submit]', f), () => api('/api/seasons/level-price', { method: 'POST', body: { price: Number(f.elements.price.value) } }), async () => { await load(); });
    });
    // keep the countdowns of the list fresh
    G.every(30000, async () => { if (ed || tab !== 'setup') return; try { await load(); drawList(); } catch (err) { /* next tick */ } });

    await load();
    draw();
  });
})();

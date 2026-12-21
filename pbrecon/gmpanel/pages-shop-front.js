'use strict';
// [RECRIADO] Shop front order (ร้านค้า & อีเวนต์ > ลำดับหน้าร้าน): the goods the GM wants players to see first, in the GM's order
// (game-server/src/shared/shopFront.ts). Players read the list every time they open the shop, so a save needs no "ส่งเข้าเกม".
// Pinning never enables, prices or grants anything: a hidden good stays hidden. Reordering uses buttons and a typed position,
// not drag and drop: the shared selection guard (bundle/pb-selection.js) cancels every drag that does not start in a text field.
(() => {
  const G = window.GM;
  const { $, $$, api, esc, fmt, dt, icon, card, empty, loading, tag, itemPic, catName, charaHp, debounce, toast, act, modal } = G;
  const SHOWN = 50;

  G.page('shop/front', async ({ el, acts }) => {
    let data = await api('/api/shop/front');
    const classes = (await api('/api/shop/summary')).classes;
    let list = data.rows.map(r => ({ ...r }));
    let coupons = null, flash = 0, found = new Map(), searchVersion = 0;
    const q = { q: '', cls: 0 };
    const ids = () => list.map(r => r.id);
    const unchanged = () => list.length === data.ids.length && list.every((r, i) => r.id === data.ids[i]);
    const position = id => list.findIndex(r => r.id === id);

    acts.innerHTML = `<button type="button" class="btn" id="frontUndo">${icon('back')}ยกเลิกที่แก้</button>
      <button type="button" class="btn go lg" id="frontSave">${icon('check')}บันทึกและใช้ทันที</button>`;
    el.classList.add('front-page');
    el.innerHTML = `<div class="front-summary" data-summary role="status" aria-live="polite"></div>
      <div class="front-layout">
        ${card({ title: 'สินค้าที่ปักไว้หน้าร้าน', desc: 'บนสุด = ผู้เล่นเห็นก่อน', ico: 'star', tone: 't-violet', cls: 'front-list-card',
          acts: `<button type="button" class="btn sm" data-default>ใช้ลำดับเริ่มต้นของระบบ</button><button type="button" class="btn sm bad" data-clear>${icon('trash')}ล้างทั้งหมด</button>`,
          body: '<div data-list></div>' })}
        ${card({ title: 'เพิ่มสินค้าเข้าหน้าร้าน', desc: 'ค้นหาจากสินค้าที่มีในร้าน', ico: 'search', tone: 't-teal', cls: 'front-add',
          body: `<div class="toolbar"><label class="search">${icon('search')}<input type="search" data-q placeholder="ค้นหาชื่อไอเทม หรือรหัส"></label>
            <select data-cls aria-label="หมวดสินค้า"><option value="0">ทุกหมวด</option>${classes.map(c => `<option value="${c.cls}">${esc(catName(c.cls))}</option>`).join('')}</select></div>
            <div data-results>${loading}</div>` })}
      </div>`;

    function paintSummary() {
      const n = list.length, dirty = !unchanged();
      const hidden = list.filter(r => r.known && !r.visible).length, gone = list.filter(r => !r.known).length;
      const note = [hidden ? `${fmt(hidden)} รายการซ่อนขายอยู่ (ผู้เล่นยังไม่เห็น)` : '', gone ? `${fmt(gone)} รายการไม่มีในร้านแล้ว — เอาออกได้` : ''].filter(Boolean).join(' · ');
      const state = dirty ? 'แก้ไว้ ยังไม่บันทึก — กด “บันทึกและใช้ทันที”'
        : data.custom ? `บันทึกล่าสุดโดย ${esc(data.updatedBy)} · ${esc(dt(data.updatedAt))}` : 'ยังใช้ลำดับเริ่มต้นของระบบ — ยังไม่เคยบันทึกเอง';
      const box = $('[data-summary]', el);
      box.className = `front-summary ${dirty ? 'dirty' : ''}`;
      box.innerHTML = `ปักหมุดไว้ <b>${fmt(n)}</b> จาก ${fmt(data.max)} รายการ · ${state}${note ? `<br><span class="muted">${esc(note)}</span>` : ''}
        <br><span class="muted">ผู้เล่นเห็นลำดับใหม่เมื่อเปิดร้านครั้งถัดไป ไม่ต้องกด “ส่งเข้าเกม” · สินค้าที่ไม่ได้ปักเรียงตามปกติต่อจากรายการนี้ · การปักไม่เปิดขายหรือแก้ราคาให้</span>`;
      $('#frontSave').disabled = !dirty;
      $('#frontUndo').disabled = !dirty;
    }

    const stateTag = r => !r.known ? tag('ไม่มีในร้านแล้ว', 'red') : !r.visible ? tag('ซ่อนขายอยู่', 'amber') : '';
    const row = (r, i) => `<li class="front-row ${r.known ? '' : 'gone'} ${r.visible ? '' : 'dim'} ${r.id === flash ? 'just' : ''}" data-id="${r.id}">
        <input type="number" class="n front-pos" min="1" max="${list.length}" value="${i + 1}" data-pos="${r.id}" aria-label="ตำแหน่งของ ${esc(r.name || r.id)}">
        <div class="who">${itemPic(r.id, r.cls)}<div><b>${esc(r.name || '(ไม่มีชื่อ)')}</b><small>${r.id} · ${esc(catName(r.cls))}</small>${charaHp(r)}</div></div>
        <span class="front-tags">${stateTag(r)}</span>
        <span class="front-btns">
          <button type="button" class="btn sm sq" data-move="up" data-id="${r.id}" ${i === 0 ? 'disabled' : ''} aria-label="เลื่อนขึ้น" title="เลื่อนขึ้น">${icon('up')}</button>
          <button type="button" class="btn sm sq" data-move="down" data-id="${r.id}" ${i === list.length - 1 ? 'disabled' : ''} aria-label="เลื่อนลง" title="เลื่อนลง">${icon('down')}</button>
          <button type="button" class="btn sm sq" data-move="top" data-id="${r.id}" ${i === 0 ? 'disabled' : ''} aria-label="ไปบนสุด" title="ไปบนสุด">${icon('top')}</button>
          <button type="button" class="btn sm sq bad" data-move="del" data-id="${r.id}" aria-label="เอาออกจากหน้าร้าน" title="เอาออกจากหน้าร้าน">${icon('trash')}</button>
        </span></li>`;
    function paintList() {
      $('[data-list]', el).innerHTML = list.length ? `<ol class="front-list">${list.map(row).join('')}</ol>`
        : empty('ยังไม่ได้ปักสินค้า — ร้านเรียงตามปกติ ค้นหาสินค้าทางขวาแล้วกด “ปักหน้าสุด”', 'shop');
      if (flash) { const id = flash; flash = 0; setTimeout(() => $$('.front-row.just', el).forEach(x => Number(x.dataset.id) === id && x.classList.remove('just')), 1600); }
    }

    function resultRow(r) {
      const at = position(r.id);
      return `<li class="front-hit ${r.visible ? '' : 'dim'}"><div class="who">${itemPic(r.id, r.cls)}<div><b>${esc(r.name || '(ไม่มีชื่อ)')}</b><small>${r.id} · ${esc(catName(r.cls))}</small>${charaHp(r)}</div></div>
        <span class="front-tags">${r.visible ? '' : tag('ซ่อนขายอยู่', 'amber')}${at >= 0 ? tag(`ปักแล้ว · ลำดับ ${at + 1}`, 'violet') : ''}</span>
        <span class="front-btns"><button type="button" class="btn sm" data-add="front" data-id="${r.id}">${icon('top')}ปักหน้าสุด</button>
          ${at >= 0 ? '' : `<button type="button" class="btn sm" data-add="end" data-id="${r.id}">${icon('plus')}ต่อท้าย</button>`}</span></li>`;
    }
    function paintResults(rows, total) {
      $('[data-results]', el).innerHTML = rows.length
        ? `<ul class="front-hits">${rows.map(resultRow).join('')}</ul>${total > rows.length ? `<p class="hint">แสดง ${fmt(rows.length)} จาก ${fmt(total)} รายการ — พิมพ์ชื่อให้เจาะจงขึ้นเพื่อค้นหา</p>` : ''}`
        : empty('ไม่พบสินค้าตามที่ค้นหา', 'search');
    }
    const lastRows = { rows: [], total: 0 };
    async function search() {
      const version = ++searchVersion;
      try {
        const [items, fx] = await Promise.all([api(`/api/shop?q=${encodeURIComponent(q.q)}&cls=${q.cls}&state=all&page=0`), coupons ? coupons : api('/api/shop/effects')]);
        if (version !== searchVersion || !el.isConnected) return;
        coupons = fx;
        // [RECRIADO] (owner 2026-11-22) the same search as the item list (game-server/src/gm/store.ts itemMatcher): the game's name, the
        // old coupon name, the id; spaces / dots / dashes / underscores / brackets do not count
        const needle = q.q.toLowerCase(), loose = s => String(s || '').toLowerCase().replace(/[\s._\-()[\]/+'"]+/g, ''), l = loose(needle);
        const hit = c => !needle || String(c.id).startsWith(needle) || [c.name, c.oldName].some(n => !!n && (String(n).toLowerCase().includes(needle) || (!!l && loose(n).includes(l))));
        const fits = (!q.cls || q.cls === 17) ? fx.filter(hit) : [];
        const rows = [...items.rows.map(r => ({ id: r.id, kind: 'item', known: true, name: r.name, cls: r.cls, hp: r.hp, visible: r.visible })),
          ...fits.map(c => ({ id: c.id, kind: 'coupon', known: true, name: c.name, cls: 17, hp: null, visible: c.visible }))];
        found = new Map(rows.map(r => [r.id, r]));
        lastRows.rows = rows.slice(0, SHOWN); lastRows.total = items.total + fits.length;
        paintResults(lastRows.rows, lastRows.total);
      } catch (e) { if (version === searchVersion && el.isConnected) $('[data-results]', el).innerHTML = `<div class="err-box">${esc(e.message)}</div>`; }
    }

    const paint = () => { paintList(); paintSummary(); paintResults(lastRows.rows, lastRows.total); };
    const move = (from, to) => { const [r] = list.splice(from, 1); list.splice(Math.max(0, Math.min(list.length, to)), 0, r); };

    el.onclick = async e => {
      const mv = e.target.closest('[data-move]');
      if (mv) {
        const id = Number(mv.dataset.id), i = position(id); if (i < 0) return;
        const how = mv.dataset.move;
        if (how === 'del') list.splice(i, 1); else if (how === 'up') move(i, i - 1); else if (how === 'down') move(i, i + 1); else if (how === 'top') move(i, 0);
        flash = how === 'del' ? 0 : id; paint();
        if (how !== 'del') [`[data-move="${how}"][data-id="${id}"]`, `[data-pos="${id}"]`].map(sel => $(sel, el)).find(x => x && !x.disabled)?.focus();
        return;
      }
      const add = e.target.closest('[data-add]');
      if (add) {
        const id = Number(add.dataset.id), r = found.get(id); if (!r) return;
        const at = position(id);
        if (at < 0 && list.length >= data.max) { toast(`ปักหมุดได้สูงสุด ${fmt(data.max)} รายการ`, true); return; }
        if (at >= 0) list.splice(at, 1);
        if (add.dataset.add === 'front') list.unshift({ ...r }); else list.push({ ...r });
        flash = id; paint();
        if (add.dataset.add === 'front') $('.front-list-card', el)?.scrollIntoView({ block: 'nearest' });
        return;
      }
      if (e.target.closest('[data-clear]')) {
        if (!list.length) return;
        if (await modal({ title: `เอาสินค้าที่ปักไว้ออกทั้งหมด ${fmt(list.length)} รายการ?`, text: 'ร้านจะกลับไปเรียงตามปกติ ไม่มีของชิ้นไหนหน้าสุด · ยังไม่มีผลกับผู้เล่นจนกว่าจะกด “บันทึกและใช้ทันที”', ok: 'เอาออกทั้งหมด', danger: true })) { list = []; paint(); }
        return;
      }
      const def = e.target.closest('[data-default]');
      if (def) {
        if (await modal({ title: 'ใช้ลำดับเริ่มต้นของระบบ?', text: 'แทนที่รายการที่ปักไว้ตอนนี้ด้วยชุดเริ่มต้น (Element of Water, Brazuca, Arcade) · ยังไม่มีผลจนกว่าจะกด “บันทึกและใช้ทันที”', ok: 'ใช้ลำดับเริ่มต้น' }))
          await act(def, async () => { const d = await api('/api/shop/front?defaults=1'); list = d.rows.map(r => ({ ...r })); paint(); return { message: 'ใส่ลำดับเริ่มต้นแล้ว — ยังไม่บันทึก' }; });
      }
    };
    el.onchange = e => {
      const box = e.target.closest('[data-pos]'); if (!box) return;
      const id = Number(box.dataset.pos), i = position(id), want = Math.trunc(Number(box.value));
      if (i < 0) return;
      if (!Number.isFinite(want) || want < 1) { box.value = i + 1; return; }
      move(i, Math.min(want, list.length) - 1); flash = id; paint();
    };
    el.onkeydown = e => { if (e.key === 'Enter' && e.target.matches('[data-pos]')) { e.preventDefault(); e.target.blur(); } };
    $('[data-q]', el).oninput = debounce(() => { q.q = $('[data-q]', el).value.trim(); search(); }, 300);
    $('[data-cls]', el).onchange = e => { q.cls = Number(e.target.value); search(); };
    $('#frontUndo').onclick = () => { list = data.rows.map(r => ({ ...r })); paint(); };
    $('#frontSave').onclick = async e => {
      await act(e.currentTarget, () => api('/api/shop/front', { method: 'POST', body: { ids: ids(), revision: data.revision } }),
        r => { data = r; list = r.rows.map(x => ({ ...x })); paint(); });
      paintSummary(); // act() re-enables the button when it ends: put the saved state back
    };

    paintList(); paintSummary();
    await search();
  });
})();

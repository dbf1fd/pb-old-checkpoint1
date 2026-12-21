'use strict';
// Pages of "ร้านค้า & อีเวนต์" and "ระบบ": shop items, coupons, events, servers, rules, rank table, GM history, GM users.
// Shop / event / server edits land in SQL and reach the players with "ส่งเข้าเกม" (game-server/src/gm/admin.ts).
(() => {
  const G = window.GM;
  const { R, $, $$, view, api, esc, fmt, dt, toLocalInput, fromLocalInput, nowLocal, debounce, toast, act, modal, formModal, icon, card, empty, loading,
    switchBox, seg, tag, tbl, rankIcon, catName, itemPic, itemName, itemSearch, applyPending, refreshStatus, setQuery, logTable, ACTIONS, route } = G;

  const DAY = 86400;
  const TAGS = ['ไม่มีป้าย', 'New', 'Hot'];
  const tagOf = t => (t ? tag(esc(TAGS[t] || t), 'blue') : '');
  const { charaHp } = G;
  const tagOptions = sel => TAGS.map((t, i) => `<option value="${i}" ${i === sel ? 'selected' : ''}>${t}</option>`).join('');
  const dur = (count, consume) => (count === 0 ? "ถาวร" : consume === 1 ? `${fmt(count)} ชิ้น` : count % DAY === 0 ? `${count / DAY} วัน` : `${Math.round(count / 3600)} ชม.`);
  const price = v => [v.cash ? `${fmt(v.cash)} Cash` : '', v.gold ? `${fmt(v.gold)} Gold` : ''].filter(Boolean).join(' / ') || 'ฟรี';
  const applyBtn = scope => `<button type="button" class="btn go lg" data-apply="${scope}">${icon('sync')}ส่งเข้าเกม</button>`;
  /** sale periods offered for timed goods, in seconds (a goods row keeps any other period it already has) */
  const SPANS = [1, 3, 7, 15, 30, 90, 365].map(d => d * DAY);
  const val = (form, name) => (form.elements[name] ? form.elements[name].value : '').trim();
  const num = (form, name) => Number(val(form, name)) || 0;
  const chk = (form, name) => !!(form.elements[name] && form.elements[name].checked);
  const when = (form, name) => fromLocalInput(val(form, name));
  // [RECRIADO] (2026-11-19) limited goods (game-server/src/shared/shopLimits.ts): a row's limit / sale end chips; the server sends
  // `limit` (null = none) only when it has the feature, an older server sends nothing and the list shows nothing
  const saleOver = l => !!l?.endsAt && new Date(l.endsAt) <= new Date();
  const limitTags = l => !l || (!l.perAccount && !l.endsAt) ? '' : `<div class="chips" style="margin-top:4px">${l.perAccount ? tag(`จำกัด ${fmt(l.perAccount)} ชิ้น/ไอดี`, 'violet') : ''}${l.endsAt
    ? tag(saleOver(l) ? `หมดเวลาขายแล้ว · ${esc(dt(l.endsAt))}` : `ขายถึง ${esc(dt(l.endsAt))}`, saleOver(l) ? 'red' : 'amber') : ''}</div>`;

  // Item search -> one of its shop variants (a good id): the login event hands out shop goods.
  function goodPicker(root, onPick) {
    root.innerHTML = '<div data-s></div><div data-v></div>';
    itemSearch($('[data-s]', root), async item => {
      const box = $('[data-v]', root);
      box.innerHTML = '<div class="loading">กำลังโหลด…</div>';
      try {
        const goods = await api(`/api/goods?item=${item.id}`);
        box.innerHTML = goods.length ? `<div class="field" style="margin-top:12px"><span>เลือกแบบของ ${esc(itemName(item))}</span><div class="chips-pick">${goods.map(g => `<button type="button" class="btn sm" data-g='${esc(JSON.stringify(g))}'>${esc(g.name)}</button>`).join('')}</div></div>`
          : '<div class="err-box" style="margin-top:12px">ไอเทมนี้ยังไม่มีในร้านที่เกมใช้อยู่ — ตั้งราคาในหน้า “ไอเทมในร้าน” แล้วกด “ส่งเข้าเกม” ก่อน (ซ่อนไว้ก็ได้)</div>';
      } catch (e) { box.innerHTML = `<div class="err-box">${esc(e.message)}</div>`; }
    });
    root.addEventListener('click', e => { const b = e.target.closest('[data-g]'); if (b) { onPick(JSON.parse(b.dataset.g)); $('[data-v]', root).innerHTML = ''; } });
  }

  // ------------------------------------------------------------------ shop items

  const starButton = (r, kind, saved) => {
    const on = (kind === 'coupon' ? saved.coupons : saved.items).includes(r.id);
    const label = `${on ? 'เอาดาวออก' : 'ติดดาว'}: ${r.name || r.id}`;
    return `<button type="button" class="btn sq shop-star ${on ? 'is-starred' : ''}" data-star="${r.id}" data-kind="${kind}" data-on="${on ? '1' : '0'}" aria-pressed="${on}" aria-label="${esc(label)}" title="${esc(label)}">${icon('star')}</button>`;
  };

  // Pin = keep this good at the very front of the shop (page ลำดับหน้าร้าน). Null until the running server knows the list, so an older server just shows no pin column.
  const pinButton = (r, pinned) => {
    const label = `${pinned ? 'เอาออกจากหน้าร้าน' : 'ปักไว้หน้าร้าน'}: ${r.name || r.id}`;
    return `<button type="button" class="btn sq shop-pin ${pinned ? 'is-pinned' : ''}" data-pin="${r.id}" data-on="${pinned ? '1' : '0'}" aria-pressed="${pinned}" aria-label="${esc(label)}" title="${esc(label)}">${icon('pin')}</button>`;
  };

  async function shopItemsPage({ el, acts, params }, favoritesOnly = false) {
    acts.innerHTML = applyBtn('shop');
    let favorites = await api('/api/shop/favorites');
    let pinned = G.state.me?.features?.includes('shop-front') ? new Set((await api('/api/shop/front').catch(() => ({ ids: null }))).ids ?? []) : null;
    let summary = favoritesOnly ? (await api('/api/shop/favorites/list?page=0')).summary : await api('/api/shop/summary');
    const q = { q: params?.get('q') || '', cls: 0, state: 'all', page: 0 };
    const url = (page, filter = q) => `${favoritesOnly ? '/api/shop/favorites/list' : '/api/shop'}?q=${encodeURIComponent(filter.q)}&cls=${filter.cls}&state=${filter.state}&page=${page}`;
    el.innerHTML = `<div class="toolbar">
        <label class="search">${icon('search')}<input type="search" data-q value="${esc(q.q)}" placeholder="ค้นหาชื่อไอเทม หรือรหัส"></label>
        <select data-cls><option value="0">ทุกหมวด</option>${summary.classes.map(c => `<option value="${c.cls}">${esc(catName(c.cls))} (${fmt(c.visible)}/${fmt(c.total)})</option>`).join('')}</select>
        <span data-state>${seg([['all', 'ทั้งหมด'], ['visible', 'เปิดขาย'], ['hidden', 'ซ่อนอยู่']], 'all', 's')}</span>
        <span class="grow"></span>
        <button type="button" class="btn" data-bulkstar="1">${icon('star')}ติดดาวทั้งหมดในรายการ</button>
        <button type="button" class="btn" data-bulkstar="0">เอาดาวออกทั้งหมดในรายการ</button>
        <button type="button" class="btn good" data-bulk="1">${icon('check')}เปิดขายทั้งหมดในรายการ</button>
        <button type="button" class="btn bad" data-bulk="0">ซ่อนทั้งหมดในรายการ</button></div>
      <p class="hint" style="margin-bottom:14px" data-sum></p><div data-list>${loading}</div>`;
    const drawSum = () => {
      $('[data-sum]', el).innerHTML = favoritesOnly
        ? `ติดดาวไว้ <b>${fmt(summary.total)}</b> รายการ · เปิดขาย ${fmt(summary.visible)} รายการ · ดาวคงอยู่แม้ซ่อนการขาย`
        : `เปิดขายอยู่ <b>${fmt(summary.visible)}</b> จาก ${fmt(summary.total)} รายการ · ติดดาวไว้ ${fmt(favorites.items.length + favorites.coupons.length)} รายการ`;
      if (pinned) $('[data-sum]', el).innerHTML += ` · ปักหน้าร้านไว้ ${fmt(pinned.size)} รายการ — <a class="link" href="#/shop/front">จัดลำดับหน้าร้าน</a>`;
      const select = $('[data-cls]', el);
      select.innerHTML = `<option value="0">ทุกหมวด</option>${summary.classes.map(c => `<option value="${c.cls}">${esc(catName(c.cls))} (${fmt(c.visible)}/${fmt(c.total)})</option>`).join('')}`;
      select.value = String(q.cls);
    };
    const refreshSummary = async () => {
      favorites = await api('/api/shop/favorites');
      summary = favoritesOnly ? (await api('/api/shop/favorites/list?page=0')).summary : await api('/api/shop/summary'); drawSum();
    };
    drawSum();
    const matchingRows = async (filter = { ...q }) => {
      const rows = [];
      for (let page = 0; page < 100; page++) {
        const d = await api(url(page, filter));
        rows.push(...d.rows);
        if (!d.rows.length || rows.length >= d.total) break;
      }
      return rows;
    };
    let loadVersion = 0;
    const load = async () => {
      const version = ++loadVersion;
      const [data, saved] = await Promise.all([api(url(q.page)), api('/api/shop/favorites')]);
      if (version !== loadVersion || !el.isConnected) return;
      favorites = saved;
      const list = $('[data-list]', el); if (!list) return;
      const pagesN = Math.max(1, Math.ceil(data.total / data.size));
      if (q.page >= pagesN) { q.page = pagesN - 1; return load(); }
      list.innerHTML = data.rows.length ? card({ flush: true, cls: 'sticky-head', body: tbl(`<th>ดาว</th>${pinned ? '<th>ปัก</th>' : ''}<th>ขาย</th><th>ไอเทม</th><th>ราคา</th><th>ป้าย</th><th class="r">ลด</th><th></th>`,
          data.rows.map(r => `<tr data-row="${r.kind === 'coupon' ? 'coupon:' : ''}${r.id}" class="${r.visible ? '' : 'dim'}"><td>${starButton(r, r.kind || 'item', favorites)}</td>${pinned ? `<td>${pinButton(r, pinned.has(r.id))}</td>` : ''}<td>${switchBox(r.visible, `data-vis="${r.id}" data-kind="${r.kind || 'item'}"`)}</td>
            <td><div class="who">${itemPic(r.id, r.cls)}<div><b>${esc(r.name || '(ไม่มีชื่อ)')}</b><small>${r.id} · ${esc(catName(r.cls))}</small>${charaHp(r)}</div></div></td>
            <td><div class="chips">${r.variants.map(v => `<span class="chip">${esc(dur(v.count, r.consume))} · ${esc(price(v))}</span>`).join('') || '<span class="muted small">ไม่มีราคา</span>'}</div>${r.kind === 'coupon' ? '' : limitTags(r.limit)}</td>
            <td>${tagOf(r.tag)}</td><td class="r tn">${r.discount ? r.discount + '%' : ''}</td>
            <td class="r"><button type="button" class="btn sm" data-edit="${r.id}" data-kind="${r.kind || 'item'}">${icon('pencil')}แก้ราคา</button></td></tr>`).join('')) }) +
          `<div class="pager"><span class="muted">พบ ${fmt(data.total)} รายการ · หน้า ${data.page + 1} จาก ${pagesN}</span>
            <button type="button" class="btn sm" data-pg="${data.page - 1}" ${data.page <= 0 ? 'disabled' : ''}>‹ ก่อนหน้า</button><button type="button" class="btn sm" data-pg="${data.page + 1}" ${data.page + 1 >= pagesN ? 'disabled' : ''}>ถัดไป ›</button></div>`
        : card({ body: empty(favoritesOnly ? 'ไม่มีรายการติดดาวตรงกับตัวกรองนี้' : 'ไม่พบไอเทมตามที่ค้นหา', favoritesOnly ? 'star' : 'shop') });
    };
    const starRows = async (rows, favorite) => {
      for (const kind of ['item', 'coupon']) {
        const ids = rows.filter(r => (r.kind || 'item') === kind).map(r => r.id);
        if (ids.length) await api('/api/shop/favorites', { method: 'POST', body: { kind, ids, favorite } });
      }
      await refreshSummary(); await load();
    };
    $('[data-q]', el).oninput = debounce(() => { q.q = $('[data-q]', el).value.trim(); q.page = 0; load(); }, 300);
    $('[data-cls]', el).onchange = e => { q.cls = Number(e.target.value); q.page = 0; load(); };
    el.onclick = async e => {
      const s = e.target.closest('[data-s]'); if (s) { q.state = s.dataset.s; q.page = 0; $$('[data-s]', el).forEach(x => x.classList.toggle('on', x === s)); load(); return; }
      const pg = e.target.closest('[data-pg]'); if (pg) { q.page = Number(pg.dataset.pg); load(); return; }
      const star = e.target.closest('[data-star]');
      if (star) { await act(star, () => starRows([{ id: Number(star.dataset.star), kind: star.dataset.kind }], star.dataset.on !== '1')); return; }
      const pin = e.target.closest('[data-pin]');
      if (pin) {
        await act(pin, () => api('/api/shop/front/pin', { method: 'POST', body: { ids: [Number(pin.dataset.pin)], pinned: pin.dataset.on !== '1' } }),
          async r => { pinned = new Set(r.ids); drawSum(); await load(); });
        return;
      }
      const bulkstar = e.target.closest('[data-bulkstar]');
      if (bulkstar) {
        await act(bulkstar, async () => {
          const rows = await matchingRows(), favorite = bulkstar.dataset.bulkstar === '1';
          if (!rows.length) { toast('ไม่มีรายการตามตัวกรองนี้', true); return; }
          if (await modal({ title: `${favorite ? 'ติดดาว' : 'เอาดาวออก'} ${fmt(rows.length)} รายการ?`, text: 'ใช้กับทุกหน้าที่ตรงกับตัวกรองปัจจุบัน', ok: favorite ? 'ติดดาว' : 'เอาดาวออก' })) {
            await starRows(rows, favorite); toast('บันทึกรายการติดดาวแล้ว');
          }
        }); return;
      }
      const bulk = e.target.closest('[data-bulk]');
      if (bulk) {
        const visible = bulk.dataset.bulk === '1';
        const filter = { ...q };
        let rows;
        bulk.disabled = true;
        try { rows = await matchingRows(filter); } catch (err) { toast(err.message, true); return; } finally { bulk.disabled = false; }
        if (!rows.length) { toast('ไม่มีไอเทมตามการค้นหานี้', true); return; }
        const scope = [filter.cls ? `หมวด ${catName(filter.cls)}` : 'ทุกหมวด', filter.q ? `คำค้น “${filter.q}”` : '', filter.state === 'visible' ? 'ที่เปิดขายอยู่' : filter.state === 'hidden' ? 'ที่ซ่อนอยู่' : ''].filter(Boolean).join(' · ');
        if (await modal({ title: `${visible ? 'เปิดขาย' : 'ซ่อน'} ${fmt(rows.length)} รายการ?`, text: `ทุกไอเทมที่ตรงกับการค้นหาตอนนี้ (${scope}) — ผู้เล่นเห็นเมื่อกด “ส่งเข้าเกม”`, ok: visible ? 'เปิดขายทั้งหมด' : 'ซ่อนทั้งหมด', danger: !visible }))
          await act(bulk, async () => {
            const ids = rows.filter(r => r.kind !== 'coupon').map(r => r.id);
            if (ids.length) await api('/api/shop/visible', { method: 'POST', body: { ids, cls: 0, visible } });
            for (const r of rows.filter(r => r.kind === 'coupon')) await setCouponVisibility(r.id, visible);
          }, async () => { await refreshSummary(); await load(); await refreshStatus(); });
        return;
      }
      const edit = e.target.closest('[data-edit]');
      if (edit && await (edit.dataset.kind === 'coupon' ? editCoupon(Number(edit.dataset.edit)) : editItem(Number(edit.dataset.edit)))) { await refreshSummary(); await load(); await refreshStatus(); }
    };
    el.onchange = async e => {
      const box = e.target.closest('[data-vis]'); if (!box) return;
      const id = Number(box.dataset.vis), visible = box.checked;
      box.disabled = true;
      try {
        if (box.dataset.kind === 'coupon') await setCouponVisibility(id, visible);
        else await api('/api/shop/visible', { method: 'POST', body: { ids: [id], cls: 0, visible } });
        await refreshSummary(); await load(); await refreshStatus();
      }
      catch (err) { toast(err.message, true); box.checked = !visible; }
      finally { box.disabled = false; }
    };
    await load();
  }
  G.page('shop/items', ctx => shopItemsPage(ctx));
  G.page('shop/favorites', ctx => shopItemsPage(ctx, true));

  async function editItem(id) {
    const r = await api(`/api/shop/${id}`);
    const variantRow = (v = { count: r.consume === 1 ? 1 : DAY, cash: 0, gold: 0 }) => {
      const spans = SPANS.includes(v.count) ? SPANS : [...SPANS, v.count].sort((a, b) => a - b);
      return `<tr><td>${r.consume === 1 ? `<input type="number" data-qty min="1" value="${v.count}" class="n w-s">` : `<select data-span class="w-s">${spans.map(s => `<option value="${s}" ${s === v.count ? 'selected' : ''}>${dur(s, 2)}</option>`).join('')}</select>`}</td>
        <td><input type="number" data-cash min="0" value="${v.cash}" class="n w-s"></td><td><input type="number" data-gold min="0" value="${v.gold}" class="n w-s"></td>
        <td><button type="button" class="btn sm bad" data-rmv>${icon('trash')}</button></td></tr>`;
    };
    return formModal({
      title: r.name || `ไอเทม ${r.id}`,
      html: `<div class="row">${itemPic(r.id, r.cls, 'lg')}<div><div class="muted">รหัส ${r.id} · ${esc(catName(r.cls))}</div>${charaHp(r)}
          <label class="check" style="margin-top:10px"><input type="checkbox" name="visible" ${r.visible ? 'checked' : ''}> เปิดขายในร้าน</label></div></div>
        <div class="field"><span>ราคาแต่ละแบบ <small>(สูงสุด 4 แบบ · ${r.consume === 1 ? 'ขายเป็นชิ้น' : 'ขายเป็นระยะเวลา'})</small></span>
          <div class="tbl"><table class="edit-tbl"><thead><tr><th>${r.consume === 1 ? 'จำนวนชิ้น' : 'ระยะเวลา'}</th><th>ราคา Cash</th><th>ราคา Gold</th><th></th></tr></thead><tbody data-variants>${r.variants.map(variantRow).join('')}</tbody></table></div>
          <div><button type="button" class="btn sm" data-addv>${icon('plus')}เพิ่มแบบ</button></div></div>
        <div class="form"><label class="field"><span>ป้ายในร้าน</span><select name="tag">${tagOptions(r.tag)}</select></label>
          <label class="field"><span>ส่วนลด (%) <small>ราคาที่ผู้เล่นจ่ายจะลดลง</small></span><input type="number" name="discount" min="0" max="90" value="${r.discount}"></label></div>
        ${r.limit ? limitSection(r.limit) : ''}`,
      setup: form => {
        form.addEventListener('click', e => {
          if (e.target.closest('[data-addv]')) {
            const body = $('[data-variants]', form);
            if (body.children.length >= 4) { toast('ใส่ได้สูงสุด 4 แบบ', true); return; }
            body.insertAdjacentHTML('beforeend', variantRow());
          }
          const rm = e.target.closest('[data-rmv]'); if (rm) rm.closest('tr').remove();
        });
        // the end time is only taken when "กำหนดเวลาสิ้นสุด" is ticked
        const hasEnd = form.elements.limitHasEnd;
        if (hasEnd) hasEnd.addEventListener('change', () => { form.elements.limitEnd.disabled = !hasEnd.checked; });
      },
      onSubmit: async form => {
        const variants = $$('[data-variants] tr', form).map(tr => ({
          count: Number($(r.consume === 1 ? '[data-qty]' : '[data-span]', tr).value),
          cash: Number($('[data-cash]', tr).value) || 0, gold: Number($('[data-gold]', tr).value) || 0
        }));
        // [RECRIADO] (2026-11-19) the limit section goes in the same save (an older server sends no `limit`: then none is sent)
        let limit;
        if (r.limit) {
          const perAccount = Number(val(form, 'limitPer') || 0);
          if (!Number.isInteger(perAccount) || perAccount < 0 || perAccount > 1000) throw Error('จำนวนที่ซื้อได้ต่อไอดีต้องเป็น 0–1,000 (0 = ไม่จำกัด)');
          let endsAt = null;
          if (chk(form, 'limitHasEnd')) { endsAt = when(form, 'limitEnd'); if (!endsAt) throw Error('เลือกวันและเวลาสิ้นสุดการขาย หรือเอาติ๊ก “กำหนดเวลาสิ้นสุด” ออก'); }
          limit = { perAccount, endsAt, newRound: chk(form, 'limitRound') };
        }
        toast((await api(`/api/shop/${id}`, { method: 'POST', body: { visible: chk(form, 'visible'), tag: num(form, 'tag'), discount: num(form, 'discount'), variants, ...(limit ? { limit } : {}) } })).message);
      }
    });
  }

  // [RECRIADO] (2026-11-19) the item editor's limit section (game-server/src/shared/shopLimits.ts): per-account limit, sale end (or none),
  // a new counting round, this round's sales and what the running game uses (the save reaches players with "ส่งเข้าเกม", like a price)
  function limitSection(l) {
    const live = l.live;
    const liveText = !live ? 'ไม่จำกัด' : `${live.perAccount ? `จำกัด ${fmt(live.perAccount)} ชิ้น/ไอดี` : 'ไม่จำกัดจำนวน'} · ${live.endsAt ? `ขายถึง ${dt(live.endsAt)}` : 'ไม่มีเวลาสิ้นสุด'}`;
    return `<div class="field"><span>จำกัดการซื้อ / เวลาขาย <small>ผู้เล่นเห็นป้าย “จำกัด … ชิ้น/ไอดี” และเวลาที่เหลือบนสินค้า · มีผลในเกมเมื่อกด “ส่งเข้าเกม”</small></span>
      <div class="form">
        <label class="field"><span>ซื้อได้ต่อไอดี (ชิ้น) <small>0 = ไม่จำกัด · ทุกราคา/ระยะเวลานับรวมกัน · ซื้อ 1 ครั้ง = 1 ชิ้น</small></span>
          <input type="number" name="limitPer" min="0" max="1000" step="1" value="${Number(l.perAccount) || 0}"></label>
        <div class="field"><span>สิ้นสุดการขาย <small>ถึงเวลานี้สินค้าหายจากร้านเอง</small></span>
          <label class="check"><input type="checkbox" name="limitHasEnd" style="width:auto" ${l.endsAt ? 'checked' : ''}> กำหนดเวลาสิ้นสุด <small class="muted">(ไม่ติ๊ก = ขายตลอด ไม่มีเวลาสิ้นสุด)</small></label>
          <input type="datetime-local" name="limitEnd" value="${esc(toLocalInput(l.endsAt) || nowLocal(3))}" ${l.endsAt ? '' : 'disabled'}></div>
      </div>
      ${l.perAccount ? `<label class="check"><input type="checkbox" name="limitRound" style="width:auto"> เริ่มนับยอดซื้อรอบใหม่ — ทุกไอดีกลับมาซื้อได้ครบจำนวนอีกครั้ง</label>` : ''}
      <p class="hint">รอบนี้ขายไปแล้ว ${fmt(l.sold)} ชิ้น · ${fmt(l.buyers)} ไอดี · ที่เกมใช้อยู่ตอนนี้: ${esc(liveText)}</p></div>`;
  }

  // ------------------------------------------------------------------ coupons

  async function setCouponVisibility(id, visible) {
    const r = (await api('/api/shop/effects')).find(x => x.id === id);
    if (!r) throw Error('ไม่พบคูปอง');
    return api(`/api/shop/effects/${id}`, { method: 'POST', body: { ...r, visible } });
  }

  async function editCoupon(id) {
    const r = (await api('/api/shop/effects')).find(x => x.id === id);
    if (!r) throw Error('ไม่พบคูปอง');
    const save = (r, patch) => api(`/api/shop/effects/${r.id}`, { method: 'POST', body: { ...r, ...patch } });
      const row = (v = { days: 1, cash: 0, gold: 0 }) => `<tr><td><input type="number" data-days min="1" max="100" value="${v.days}" class="n w-s"></td><td><input type="number" data-cash min="0" value="${v.cash}" class="n w-s"></td><td><input type="number" data-gold min="0" value="${v.gold}" class="n w-s"></td><td><button type="button" class="btn sm bad" data-rmv>${icon('trash')}</button></td></tr>`;
      return formModal({
        title: r.name,
        html: `<label class="check"><input type="checkbox" name="visible" ${r.visible ? 'checked' : ''}> เปิดขายในร้าน</label>
          <div class="field"><span>ราคาแต่ละแบบ</span><div class="tbl"><table class="edit-tbl"><thead><tr><th>จำนวนวัน</th><th>ราคา Cash</th><th>ราคา Gold</th><th></th></tr></thead><tbody data-variants>${r.variants.map(row).join('')}</tbody></table></div>
          <div><button type="button" class="btn sm" data-addv>${icon('plus')}เพิ่มแบบ</button></div></div>
          <div class="form"><label class="field"><span>ป้ายในร้าน</span><select name="tag">${tagOptions(r.tag)}</select></label><label class="field"><span>ส่วนลด (%)</span><input type="number" name="discount" min="0" max="90" value="${r.discount}"></label></div>`,
        setup: form => form.addEventListener('click', ev => {
          if (ev.target.closest('[data-addv]')) $('[data-variants]', form).insertAdjacentHTML('beforeend', row());
          const rm = ev.target.closest('[data-rmv]'); if (rm) rm.closest('tr').remove();
        }),
        onSubmit: async form => {
          const variants = $$('[data-variants] tr', form).map(tr => ({ days: Number($('[data-days]', tr).value), cash: Number($('[data-cash]', tr).value) || 0, gold: Number($('[data-gold]', tr).value) || 0 }));
          toast((await save(r, { visible: chk(form, 'visible'), tag: num(form, 'tag'), discount: num(form, 'discount'), variants })).message);
        }
      });
  }

  G.page('shop/coupons', async ({ el, acts }) => {
    acts.innerHTML = applyBtn('shop');
    let rows = [];
    let favorites;
    const load = async () => {
      [rows, favorites] = await Promise.all([api('/api/shop/effects'), api('/api/shop/favorites')]);
      el.innerHTML = rows.length ? card({ flush: true, cls: 'sticky-head', body: tbl('<th>ดาว</th><th>ขาย</th><th>คูปอง</th><th>ราคา</th><th>ป้าย</th><th class="r">ลด</th><th></th>',
        rows.map(r => `<tr class="${r.visible ? '' : 'dim'}"><td>${starButton(r, 'coupon', favorites)}</td><td>${switchBox(r.visible, `data-fx="${r.id}"`)}</td>
          <td><div class="who">${itemPic(r.id, 17)}<div><b>${esc(r.name)}</b><small>${r.id}${r.oldName && r.oldName !== r.name ? ` · ${esc(r.oldName)}` : ''}</small></div></div></td>
          <td><div class="chips">${r.variants.map(v => `<span class="chip">${v.days} วัน · ${esc(price(v))}</span>`).join('')}</div></td>
          <td>${tagOf(r.tag)}</td><td class="r tn">${r.discount ? r.discount + '%' : ''}</td>
          <td class="r"><button type="button" class="btn sm" data-fxedit="${r.id}">${icon('pencil')}แก้ราคา</button></td></tr>`).join('')) })
        : card({ body: empty('ไม่มีคูปองที่เกมเวอร์ชันเว็บแสดงได้', 'ticket') });
    };
    const save = (r, patch) => api(`/api/shop/effects/${r.id}`, { method: 'POST', body: { visible: r.visible, tag: r.tag, discount: r.discount, variants: r.variants, ...patch } });
    el.onchange = async e => {
      const box = e.target.closest('[data-fx]'); if (!box) return;
      const r = rows.find(x => x.id === Number(box.dataset.fx));
      box.disabled = true;
      try { await save(r, { visible: box.checked }); r.visible = box.checked; box.closest('tr').classList.toggle('dim', !box.checked); await refreshStatus(); }
      catch (err) { toast(err.message, true); box.checked = !box.checked; }
      finally { box.disabled = false; }
    };
    el.onclick = async e => {
      const star = e.target.closest('[data-star]');
      if (star) {
        await act(star, () => api('/api/shop/favorites', { method: 'POST', body: { kind: 'coupon', ids: [Number(star.dataset.star)], favorite: star.dataset.on !== '1' } }), load);
        return;
      }
      const b = e.target.closest('[data-fxedit]'); if (!b) return;
      if (await editCoupon(Number(b.dataset.fxedit))) { await load(); await refreshStatus(); }
    };
    await load();
  });

  // ------------------------------------------------------------------ events

  const KINDS = [
    ['boost', 'บูสต์ EXP / Gold', 'star', 'ทุกแมตช์ได้ EXP / Gold เพิ่มเป็น % ในช่วงเวลา — เปิดซ้อนกันหลายอัน เซิร์ฟเวอร์ใช้อันที่รหัสน้อยที่สุด'],
    ['login', 'ล็อกอินรับของ', 'gift', 'เข้าเกมในช่วงอีเวนต์ได้ของเข้ากระเป๋าวันละครั้ง (สูงสุด 4 ชิ้น)'],
    ['rankup', 'โบนัสตามยศ', 'trophy', 'ผู้เล่นยศที่ตั้งไว้ได้ EXP / Gold เพิ่มเป็น % ทุกแมตช์ในช่วงอีเวนต์']
  ];
  const statusOf = e => (e.active ? tag('กำลังเปิด', 'green') : new Date(e.begin) > new Date() ? tag('รอเริ่ม', 'blue') : tag('จบแล้ว'));
  const pct = n => `+${fmt(n)}%`;

  G.page('shop/events', async ({ el, acts, params }) => {
    let kind = KINDS.some(k => k[0] === params.get('kind')) ? params.get('kind') : 'boost';
    acts.innerHTML = `<button type="button" class="btn lg" id="evNew">${icon('plus')}สร้างอีเวนต์</button>${applyBtn('events')}`;
    let data = await api('/api/events');
    const summary = (k, e) => {
      switch (k) {
        case 'boost': return e.mode ? `EXP <b>${pct(e.exp)}</b> · Gold <b>${pct(e.gold)}</b> ทุกแมตช์` : tag('ไม่มีผลในเกม (ประเภทเก่า) — กดแก้ไขแล้วบันทึกเพื่อให้ใช้ได้', 'amber');
        case 'login': return e.goods.length ? `<div class="chips">${e.goods.map(g => `<span class="chip">${esc(g.name)}${g.shown === false ? ' · เกมไม่แสดง' : ''}</span>`).join('')}</div>` : '<span class="muted">ยังไม่มีของรางวัล</span>';
        case 'rankup': {
          const ranks = e.ranks.filter(r => R.isGameRank(r.rank));
          return ranks.length ? `${fmt(ranks.length)} ยศ · ${ranks.slice(0, 3).map(r => `${esc(R.name(r.rank))} EXP ${pct(r.exp)} / Gold ${pct(r.gold)}`).join(' · ')}${ranks.length > 3 ? ' …' : ''}` : '<span class="muted">ยังไม่มีโบนัส</span>';
        }
        default: return '';
      }
    };
    const draw = () => {
      setQuery('shop/events', 'kind=' + kind);
      const meta = KINDS.find(k => k[0] === kind);
      const rows = data[kind];
      el.innerHTML = `<div class="subtabs">${KINDS.map(k => { const n = data[k[0]].filter(e => e.active).length; return `<button type="button" data-k="${k[0]}" class="${k[0] === kind ? 'on' : ''}">${icon(k[2])}${esc(k[1])}${n ? `<span class="n">${n}</span>` : ''}</button>`; }).join('')}</div>
        <p class="hint" style="margin-bottom:16px">${esc(meta[3])}</p>` + (rows.length ? `<div class="grid fill">${rows.map(e => card({
          title: e.name || meta[1], desc: `#${e.id} · ${dt(e.begin) || '?'} → ${dt(e.end) || '?'}`, ico: meta[2], tone: e.active ? 't-green' : 't-gray', acts: statusOf(e),
          body: `<div class="stack s">${summary(kind, e) ? `<div>${summary(kind, e)}</div>` : ''}
            <div class="row"><button type="button" class="btn sm" data-evedit="${e.id}">${icon('pencil')}แก้ไข</button><button type="button" class="btn sm bad" data-evdel="${e.id}">${icon('trash')}ลบ</button></div></div>` })).join('')}</div>`
        : card({ body: empty('ยังไม่มีอีเวนต์ประเภทนี้ — กด “สร้างอีเวนต์” ด้านบน', 'calendar') }));
    };
    const reload = async () => { data = await api('/api/events'); draw(); await refreshStatus(); };
    $('#evNew').onclick = async () => { if (await editEvent(kind, null)) await reload(); };
    el.onclick = async e => {
      const k = e.target.closest('[data-k]'); if (k) { kind = k.dataset.k; draw(); return; }
      const ed = e.target.closest('[data-evedit]');
      if (ed) { if (await editEvent(kind, data[kind].find(x => x.id === Number(ed.dataset.evedit)))) await reload(); return; }
      const del = e.target.closest('[data-evdel]');
      if (del && await modal({ title: `ลบอีเวนต์ #${del.dataset.evdel}?`, ok: 'ลบ', danger: true })) await act(del, () => api(`/api/events/${kind}/${del.dataset.evdel}`, { method: 'DELETE' }), reload);
    };
    draw();
  });

  function editEvent(kind, e) {
    e = e || {};
    const meta = KINDS.find(k => k[0] === kind);
    const goods = (e.goods || []).map(g => ({ ...g }));
    const ranks = (e.ranks || []).filter(r => R.isGameRank(r.rank)).map(r => ({ ...r })); // rows of ranks the game lacks are dropped on save
    const rankOptions = sel => R.list.filter(r => R.isGameRank(r.id)).map(r => `<option value="${r.id}" ${r.id === sel ? 'selected' : ''}>${r.id} · ${esc(R.name(r.id))}</option>`).join('');
    const rankRow = r => `<tr><td><select data-rank>${rankOptions(r.rank)}</select></td><td><input type="number" class="n w-s" data-rexp min="0" max="1000" value="${r.exp}"></td>
      <td><input type="number" class="n w-s" data-rgold min="0" max="1000" value="${r.gold}"></td><td><button type="button" class="btn sm bad" data-rmv>${icon('trash')}</button></td></tr>`;
    const head = `<div class="form"><label class="field full"><span>ชื่ออีเวนต์ <small>(ไว้ดูในหลังบ้าน)</small></span><input name="name" maxlength="29" value="${esc(e.name || '')}" required></label>
      <label class="field"><span>เริ่ม</span><input type="datetime-local" name="begin" value="${esc(toLocalInput(e.begin) || nowLocal())}" required></label>
      <label class="field"><span>สิ้นสุด</span><input type="datetime-local" name="end" value="${esc(toLocalInput(e.end) || nowLocal(7))}" required></label></div>`;
    const html = head + ({
      boost: () => `<div class="form"><label class="field"><span>EXP เพิ่ม (%)</span><input type="number" name="exp" min="0" max="1000" value="${e.exp ?? 100}"></label>
        <label class="field"><span>Gold เพิ่ม (%)</span><input type="number" name="gold" min="0" max="1000" value="${e.gold ?? 100}"></label></div>
        <p class="hint">เช่น 100% = ได้เพิ่มอีกเท่าตัวจากรางวัลปกติของแมตช์ · EXP รวมโบนัสแล้วไม่เกิน “EXP สูงสุดต่อแมตช์”</p>`,
      login: () => `<div class="field"><span>ของรางวัล <small>(สูงสุด 4 ชิ้น)</small></span><div class="chips" data-goods></div></div><div data-gp></div>`,
      rankup: () => `<div class="field"><span>โบนัสต่อยศ <small>(% ต่อแมตช์)</small></span><div class="tbl"><table class="edit-tbl"><thead><tr><th>ยศ</th><th>EXP %</th><th>Gold %</th><th></th></tr></thead><tbody data-ranks></tbody></table></div>
        <div class="row"><button type="button" class="btn sm" data-addrank>${icon('plus')}เพิ่มยศ</button><button type="button" class="btn sm plain" data-fillranks>ใส่ทุกยศ 1–50 (10%)</button></div></div>`
    })[kind]();
    return formModal({
      title: `${e.id ? 'แก้ไข' : 'สร้าง'}: ${meta[1]}`, html,
      setup: form => {
        const drawGoods = () => {
          const g = $('[data-goods]', form);
          if (g) g.innerHTML = goods.length ? goods.map((x, i) => `<span class="chip">${esc(x.name)}<button type="button" data-rmg="${i}" title="เอาออก">×</button></span>`).join('') : '<span class="hint">ค้นหาไอเทมด้านล่างแล้วเลือกแบบ</span>';
        };
        const syncRanks = () => $$('[data-ranks] tr', form).forEach((tr, i) => { if ($('[data-rank]', tr)) ranks[i] = { rank: Number($('[data-rank]', tr).value), exp: Number($('[data-rexp]', tr).value) || 0, gold: Number($('[data-rgold]', tr).value) || 0 }; });
        const drawRanks = () => { const t = $('[data-ranks]', form); if (t) t.innerHTML = ranks.map(rankRow).join('') || '<tr><td colspan="4" class="hint">ยังไม่มียศ</td></tr>'; };
        form.syncRanks = syncRanks;
        drawGoods(); drawRanks();
        const gp = $('[data-gp]', form);
        if (gp) goodPicker(gp, g => { if (goods.length >= 4) { toast('ใส่ได้สูงสุด 4 ชิ้น', true); return; } if (!goods.some(x => x.goodId === g.goodId)) goods.push(g); drawGoods(); });
        form.addEventListener('click', ev => {
          const rmg = ev.target.closest('[data-rmg]'); if (rmg) { goods.splice(Number(rmg.dataset.rmg), 1); drawGoods(); }
          if (ev.target.closest('[data-addrank]')) { syncRanks(); ranks.push({ rank: ranks.length ? Math.min(54, Math.max(...ranks.map(r => r.rank)) + 1) : 1, exp: 10, gold: 10 }); drawRanks(); }
          if (ev.target.closest('[data-fillranks]')) { ranks.length = 0; for (let i = 1; i <= 50; i++) ranks.push({ rank: i, exp: 10, gold: 10 }); drawRanks(); }
          const rmv = ev.target.closest('[data-rmv]'); if (rmv) { syncRanks(); ranks.splice([...rmv.closest('tbody').children].indexOf(rmv.closest('tr')), 1); drawRanks(); }
        });
      },
      onSubmit: async form => {
        if (form.syncRanks) form.syncRanks();
        const body = { id: e.id || 0, name: val(form, 'name'), begin: when(form, 'begin'), end: when(form, 'end') };
        if (kind === 'boost') Object.assign(body, { exp: num(form, 'exp'), gold: num(form, 'gold') });
        if (kind === 'login') body.goods = goods.map(g => g.goodId);
        if (kind === 'rankup') body.ranks = ranks;
        toast((await api(`/api/events/${kind}`, { method: 'POST', body })).message);
      }
    });
  }

  // ------------------------------------------------------------------ servers

  G.page('system/servers', async ({ el, acts }) => {
    acts.innerHTML = applyBtn('channels');
    el.innerHTML = `<p class="hint" style="margin-bottom:16px">ตั้งชื่อเซิร์ฟเวอร์เองได้ (เว้นว่าง = ชื่อเดิมตามประเภท เช่น "เซิฟเวอร์ทั่วไป 001") · ปิด "เปิดให้เข้า" = ซ่อนจากผู้เล่น · เซิร์ฟเวอร์ย่อย = ช่องในเซิร์ฟเวอร์ (1–10) · ปิด "ให้สร้างห้องบอท" = ผู้เล่นสร้างห้องเล่นกับบอท (AI) ในช่องนั้นไม่ได้ · กดบันทึกแล้วมีผลทันที ผู้เล่นเห็นเมื่อกลับไปหน้าเลือกเซิร์ฟเวอร์ · เพิ่ม / ลบได้ทุกอันโดยไม่ต้องรีสตาร์ต</p>
      ${card({ title: 'เพิ่มเซิร์ฟเวอร์', ico: 'plus', tone: 't-blue', body: `<div class="srv-form">
        <label class="field"><span>ชื่อ <small>(เว้นว่างได้)</small></span><input id="srvNewName" maxlength="40" placeholder="เช่น เซิร์ฟมือใหม่"></label>
        <label class="field"><span>คัดลอกค่าจาก</span><select id="srvCopy"></select></label>
        <button type="button" class="btn go" id="srvAdd">${icon('plus')}เพิ่มเซิร์ฟเวอร์</button></div>` })}
      <div id="srvBody" class="mt">${loading}</div>
      <div class="mt">${card({ title: 'เครื่องมือระบบ', desc: 'ใช้เมื่อแก้ฐานข้อมูลเองนอกหน้านี้ หรือค่าในเกมไม่ตรงกับที่ตั้งไว้', ico: 'sync', tone: 't-amber', body: `<div class="row">
        <button type="button" class="btn" data-apply="">${icon('sync')}ส่งการแก้ไขที่ค้างทั้งหมด</button>
        <button type="button" class="btn bad" id="reloadAll">${icon('refresh')}รีโหลดข้อมูลทั้งหมดจากฐานข้อมูล</button>
        <span class="hint">โหลดร้านค้า อีเวนต์ ยศ แผนที่ และสิทธิ์ GM ใหม่ — ผู้เล่นไม่หลุด</span></div>` })}</div>`;
    $('#reloadAll').onclick = async e => {
      if (await modal({ title: 'รีโหลดข้อมูลทั้งหมด?', text: 'เซิร์ฟเวอร์โหลดตารางตั้งค่าทุกอย่างใหม่ และส่งร้านค้าใหม่ให้คนที่ออนไลน์', ok: 'รีโหลด' }))
        await act(e.target.closest('button'), () => api('/api/reload-all', { method: 'POST', body: {} }), refreshStatus);
    };
    const label = s => s.name ? `${s.name} (เซิร์ฟเวอร์ ${s.id})` : `เซิร์ฟเวอร์ ${s.id}`;
    const opts = (list, cur) => list.map(t => `<option ${t === cur ? 'selected' : ''}>${esc(t)}</option>`).join('');
    const draw = async () => {
      const d = await api('/api/servers');
      $('#srvCopy').innerHTML = d.servers.length ? d.servers.map(s => `<option value="${s.id}">${esc(label(s))} · ${esc(s.type)}</option>`).join('') : '<option value="0">ค่าเริ่มต้น (Public)</option>';
      $('#srvBody').innerHTML = d.servers.length ? `<div class="stack">${d.servers.map(s => {
        const chans = d.channels.filter(c => c.serverId === s.id);
        // every listable channel has a row; the ones past the count stay hidden until the count goes up
        const rows = chans.map(c => `<div class="srv-form srv-ch" data-chrow="${s.id}" data-ch="${c.id}" ${c.id >= s.channelCount ? 'hidden' : ''}>
          <label class="field"><span>ชื่อช่อง ${c.id + 1} <small>(ออนไลน์ ${fmt(c.online)})</small></span><input data-cname maxlength="40" value="${esc(c.name)}" placeholder="ช่อง ${c.id + 1}"></label>
          <label class="field"><span>ประเภทช่อง</span><select data-ctype>${opts(d.channelTypes, c.type)}</select></label>
          <label class="field"><span>ห้องสูงสุดในช่อง</span><input type="number" class="n" data-crooms min="1" max="${d.maxRooms || 300}" value="${c.maxRooms}"></label>
          ${'botRooms' in c ? `<div class="field" title="ปิด = ผู้เล่นสร้างห้องเล่นกับบอท (AI) ในช่องนี้ไม่ได้ · ห้องบอทที่เปิดอยู่แล้วไม่ถูกปิด · GM ยังสร้างได้"><span>ให้สร้างห้องบอท</span>${switchBox(c.botRooms !== false, 'data-cbots')}</div>` : ''}</div>`).join('');
        const count = Array.from({ length: d.maxChannels }, (_, i) => `<option value="${i + 1}" ${i + 1 === s.channelCount ? 'selected' : ''}>${i + 1}</option>`).join('');
        return card({ title: esc(label(s)), desc: `${s.state ? 'ผู้เล่นเห็น' : 'ซ่อนอยู่'} · ออนไลน์ ${fmt(s.online)} คน · ${s.channelCount} เซิร์ฟเวอร์ย่อย`, ico: 'server', tone: s.state ? 't-green' : 't-gray',
          acts: `<button type="button" class="btn bad sm" data-sdel="${s.id}" title="ลบเซิร์ฟเวอร์นี้">${icon('trash')}ลบ</button><span class="small muted">เปิดให้เข้า</span>${switchBox(s.state, `data-sstate="${s.id}"`)}`,
          body: `<div class="srv-form">
          <label class="field"><span>ชื่อเซิร์ฟเวอร์ <small>(เว้นว่าง = ชื่อเดิม)</small></span><input data-sname="${s.id}" maxlength="40" value="${esc(s.name)}" placeholder="เช่น เซิร์ฟเวอร์หลัก"></label>
          <label class="field"><span>ประเภท</span><select data-stype="${s.id}">${opts(d.serverTypes, s.type)}</select></label>
          <label class="field"><span>ผู้เล่นสูงสุด</span><input type="number" class="n" data-smax="${s.id}" min="1" value="${s.maxPlayers}"></label>
          <label class="field"><span>ผู้เล่นต่อช่อง</span><input type="number" class="n" data-scp="${s.id}" min="1" value="${s.channelPlayers}"></label>
          <label class="field"><span>จำนวนเซิร์ฟเวอร์ย่อย</span><select data-scount="${s.id}">${count}</select></label>
          <button type="button" class="btn go" data-ssave="${s.id}">${icon('check')}บันทึก</button></div>
          <div class="mt small muted">เซิร์ฟเวอร์ย่อย (ช่อง)</div>${rows || '<p class="hint">เซิร์ฟเวอร์นี้ยังไม่มีช่อง</p>'}` });
      }).join('')}</div>` : card({ body: empty('ไม่มีเซิร์ฟเวอร์เกม · กดเพิ่มเซิร์ฟเวอร์ด้านบน', 'server') });
    };
    await draw();
    const after = async () => { await draw(); await refreshStatus(); };
    $('#srvAdd').onclick = async e => {
      const from = $('#srvCopy').value, name = $('#srvNewName').value.trim();
      if (await modal({ title: `เพิ่มเซิร์ฟเวอร์${name ? ` "${name}"` : ''}?`, text: `คัดลอกประเภท จำนวนผู้เล่น และช่องจาก${$('#srvCopy').selectedOptions[0]?.textContent || 'ค่าเริ่มต้น'} · เซิร์ฟเวอร์ใหม่ยังซ่อนอยู่จนกว่าจะเปิดสวิตช์ "เปิดให้เข้า"`, ok: 'เพิ่ม' }))
        await act(e.target.closest('button'), () => api('/api/servers', { method: 'POST', body: { copyFrom: Number(from), name } }), async () => { $('#srvNewName').value = ''; await after(); });
    };
    $('#srvBody').onchange = e => {
      const sc = e.target.closest('[data-scount]'); if (!sc) return;
      for (const r of $$(`[data-chrow="${sc.dataset.scount}"]`)) r.hidden = Number(r.dataset.ch) >= Number(sc.value);
    };
    $('#srvBody').onclick = async e => {
      const del = e.target.closest('[data-sdel]');
      if (del) {
        const id = del.dataset.sdel, name = $(`[data-sname="${id}"]`)?.value.trim();
        if (await modal({ title: `ลบเซิร์ฟเวอร์ ${id}${name ? ` "${name}"` : ''}?`, text: 'ลบเซิร์ฟเวอร์และเซิร์ฟเวอร์ย่อยทั้งหมดของมันถาวร · ต้องไม่มีผู้เล่นอยู่ (ปิดสวิตช์ก่อน รอให้ออกหมด)', ok: 'ลบ', danger: true }))
          await act(del, () => api(`/api/servers/${id}`, { method: 'DELETE' }), after);
        return;
      }
      const ss = e.target.closest('[data-ssave]'); if (!ss) return;
      const id = ss.dataset.ssave, count = Number($(`[data-scount="${id}"]`).value);
      const channels = $$(`[data-chrow="${id}"]`).filter(r => Number(r.dataset.ch) < count).map(r => ({
        id: Number(r.dataset.ch), name: $('[data-cname]', r).value, type: $('[data-ctype]', r).value, maxRooms: Number($('[data-crooms]', r).value),
        botRooms: $('[data-cbots]', r)?.checked, // no switch (a server process older than it) = absent = the stored value stays
      }));
      await act(ss, () => api(`/api/servers/${id}`, { method: 'POST', body: {
        state: $(`[data-sstate="${id}"]`).checked, name: $(`[data-sname="${id}"]`).value, type: $(`[data-stype="${id}"]`).value,
        maxPlayers: Number($(`[data-smax="${id}"]`).value), channelPlayers: Number($(`[data-scp="${id}"]`).value), channelCount: count, channels,
      } }), after);
    };
  });

  // ------------------------------------------------------------------ lobby scenery

  G.page('system/showroom', async ({ el, acts }) => {
    const data = await api('/api/settings/showroom');
    let selected = data.selectedId, saved = data.selectedId;
    acts.innerHTML = `<button type="button" class="btn go lg" id="showroomSave" disabled>${icon('check')}ใช้ฉากที่เลือก</button>`;
    el.innerHTML = `<div class="showroom-selection" aria-live="polite"></div>
      <div class="showroom-grid" role="radiogroup" aria-label="ฉากพื้นหลังล็อบบี้">
      ${data.options.map(s => `<label class="showroom-option" data-showroom="${s.id}">
        <input type="radio" name="showroom" value="${s.id}" ${s.id === selected ? 'checked' : ''}>
        <img src="${esc(s.previewUrl)}" alt="${esc(s.name)}" loading="lazy" width="1280" height="720">
        <span class="showroom-caption"><b><span class="showroom-number">${String(s.id).padStart(2, '0')}</span>${esc(s.name)}</b>
          <small>${esc(s.description)}</small><span class="showroom-active">กำลังใช้งาน</span></span></label>`).join('')}</div>
      <p class="hint mt">เลือกได้ทั้งฉาก 3 มิติจากเกมต้นฉบับและภาพพื้นหลัง PBMB Tournament · บันทึกแล้วล็อบบี้จะเปลี่ยนอัตโนมัติเมื่อโหลดฉากเสร็จ</p>`;
    const paint = () => {
      if (!$('.showroom-grid', el)) return;
      const item = data.options.find(s => s.id === selected);
      $('.showroom-selection', el).textContent = selected === saved ? `ฉากที่ใช้อยู่: ${item.name}` : `เลือก: ${item.name} · กด “ใช้ฉากที่เลือก” เพื่อบันทึก`;
      $$('[data-showroom]', el).forEach(card => {
        card.classList.toggle('on', Number(card.dataset.showroom) === selected);
        card.classList.toggle('saved', Number(card.dataset.showroom) === saved);
      });
      $('#showroomSave').disabled = selected === saved;
    };
    el.onchange = e => { if (e.target.matches('input[name="showroom"]')) { selected = Number(e.target.value); paint(); } };
    $('#showroomSave').onclick = e => {
      const requested = selected;
      act(e.target.closest('button'), () => api('/api/settings/showroom', { method: 'POST', body: { id: requested } }), () => { saved = requested; }).then(paint);
    };
    paint();
  });

  // ------------------------------------------------------------------ rules

  G.page('system/rules', async ({ el, acts }) => {
    acts.innerHTML = `<button type="button" class="btn go lg" id="rulesSave">${icon('check')}บันทึก</button>`;
    const d = await api('/api/settings/ini');
    const groups = [
      ['รางวัลต่อแมตช์', 'coin', 't-amber', ['MaxExpReward', 'MaxGoldReward', 'WinCashPerBattle', 'MaxCashReward']],
      ['แคลน', 'players', 't-blue', ['MinCreateRank', 'MinCreateGold', 'MaxActiveClans']],
      ['การเชื่อมต่อและห้อง', 'online', 't-teal', ['MaxLatency', 'MaxRepeatLatency', 'IntervalEnterRoomAfterKickSeconds', 'ConnectionThrottleSeconds']],
      ['ชื่อในเกม', 'pencil', 't-violet', ['MinNickSize', 'MaxNickSize']]
    ];
    const used = new Set(groups.flatMap(g => g[3]));
    const rest = d.rows.filter(r => !used.has(r.key));
    if (rest.length) groups.push(['อื่น ๆ', 'gear', 't-gray', rest.map(r => r.key)]);
    const setting = r => `<label class="setting"><span class="grow"><b>${esc(r.label)}</b>${r.hint ? `<small>${esc(r.hint)}</small>` : ''}</span>
      ${r.kind === 'bool' ? switchBox(r.value, `data-ini="${r.key}" data-kind="bool"`) : `<input type="number" class="n" data-ini="${r.key}" data-kind="${r.kind}" min="${r.min}" max="${r.max}" value="${r.value}">`}</label>`;
    el.innerHTML = `<div class="masonry">
      ${groups.map(([title, ico, tone, keys]) => card({ title, ico, tone, body: keys.map(k => d.rows.find(r => r.key === k)).filter(Boolean).map(setting).join('') })).join('')}
      </div><p class="hint mt">เก็บไฟล์เดิมสำรองไว้ใน .local/gm-panel/backups ทุกครั้งที่บันทึก</p>`;
    $('#rulesSave').onclick = e => act(e.target.closest('button'), async () => {
      const values = {};
      $$('[data-ini]', el).forEach(i => { values[i.dataset.ini] = i.dataset.kind === 'bool' ? i.checked : Number(i.value); });
      return api('/api/settings/ini', { method: 'POST', body: { values } });
    });
  });

  // ------------------------------------------------------------------ rank table

  G.page('system/ranks', async ({ el }) => {
    const rows = (await api('/api/settings/ranks')).filter(r => R.isGameRank(r.id) && r.id <= 56);
    const chips = list => list.map((g, i) => `<span class="chip">${esc(g.name)}${g.shown === false ? ' · เกมไม่แสดง' : g.inShop === false ? ' · ไม่มีในร้าน' : ''}<button type="button" data-rmrw="${i}" title="เอาออก">×</button></span>`).join('') || '<span class="muted small">—</span>';
    el.innerHTML = `<p class="hint" style="margin-bottom:16px">แก้ได้หลายแถว แถวที่แก้จะมีแถบสีเหลือง แล้วกด “บันทึกทั้งหมด” ที่แถบด้านล่างครั้งเดียว · ยศ 51 ขึ้นไปไม่เลื่อนอัตโนมัติ · ยศใหม่ 52-56 (นายพลอาวุโส) อยู่ท้ายตาราง<br>ผู้เล่นขึ้นยศถัดไปเมื่อ EXP ถึง “EXP สะสม + EXP เลื่อนยศ” ของยศที่เขาอยู่ ตัวเลขนี้ควรเท่ากับ EXP สะสมของยศถัดไป ถ้าไม่เท่ากันจะมีข้อความสีเหลืองใต้แถวนั้น</p>` +
      `<div class="note rank-gap-summary hidden" id="rankGapNote"></div>` +
      card({ flush: true, cls: 'sticky-head', body: tbl('<th>ยศ</th><th>EXP สะสม</th><th>EXP เลื่อนยศ</th><th>Gold ตอนเลื่อนยศ</th><th>ของรางวัล (สูงสุด 4)</th>',
        rows.map(r => (r.id === 52 ? `<tr class="rank-sep"><td colspan="5" style="padding:14px 16px;background:var(--panel-2);border-top:1px solid var(--accent-line)"><b>นายพลอาวุโส · ยศใหม่จากเกม PC (มีเอฟเฟกต์แสงวิ่ง)</b> <span class="muted small">เซิร์ฟเวอร์ไม่เลื่อนยศเหล่านี้ให้เอง: ให้ยศกับผู้เล่นที่หน้าผู้เล่น → แท็บ “ยศ / EXP” · ช่องในตารางนี้ใช้เก็บ EXP / Gold / ของรางวัลของยศ</span></td></tr>` : '') + `<tr data-rank="${r.id}"><td><div class="who">${rankIcon(r.id, 'md')}<div><b>${esc(R.name(r.id))}</b><small>ยศ ${r.id}</small></div></div></td>
          <td><input type="number" class="n w-s" data-total min="0" value="${r.totalExp}"></td><td><input type="number" class="n w-s" data-next min="0" value="${r.nextExp}"></td><td><input type="number" class="n w-s" data-gold min="0" value="${r.goldUp}"></td>
          <td><div class="row"><span class="chips" data-rw>${chips(r.rewards)}</span><button type="button" class="btn sm" data-addrw>${icon('plus')}เพิ่ม</button></div></td></tr>`
          + (r.id <= 50 ? `<tr class="rank-gap hidden" data-gap="${r.id}"><td colspan="5"></td></tr>` : '')).join('')) }) +
      `<div class="savebar hidden" id="rankBar"><span class="grow" id="rankBarText"></span><button type="button" class="btn plain" data-rundo>ยกเลิกการแก้ไข</button>
        <button type="button" class="btn go" data-rsaveall>${icon('check')}บันทึกทั้งหมด</button></div>`;
    const rewards = Object.fromEntries(rows.map(r => [r.id, r.rewards.map(g => ({ ...g }))]));
    const dirty = new Set();
    const touch = id => {
      dirty.add(id);
      $(`[data-rank="${id}"]`, el).classList.add('dirty');
      $('#rankBar').classList.remove('hidden');
      $('#rankBarText').innerHTML = `<b>แก้ไข ${fmt(dirty.size)} ยศ</b> <span class="muted small">ยังไม่มีผลจนกว่าจะกดบันทึก</span>`;
    };
    const drawRw = id => { $('[data-rw]', $(`[data-rank="${id}"]`, el)).innerHTML = chips(rewards[id]); };
    // [RECRIADO] (2026-11-20, owner: 5 stars typed as 30 M, the game promoted at 40 M) a yellow line under every rank whose two cells
    // do not meet (PBRanks.chainGaps: the game promotes at EXP สะสม + EXP เลื่อนยศ of the rank the player holds; the next row's
    // EXP สะสม only starts that rank's bar). It follows what is typed, saved or not, and never blocks the save.
    const gapRows = () => rows.map(r => { const tr = $(`[data-rank="${r.id}"]`, el); return { id: r.id, total: Number($('[data-total]', tr).value), next: Number($('[data-next]', tr).value) }; });
    const gapLine = g => {
      const from = esc(R.name(g.id)), to = esc(R.name(g.to));
      const fix = g.fix ? ` · ถ้าต้องการให้ขึ้น ${to} ที่ ${fmt(g.start)} ให้ใส่ EXP เลื่อนยศของ ${from} เป็น <b>${fmt(g.fix)}</b>` : ` · EXP สะสมของ ${to} ต้องมากกว่าของ ${from}`;
      return g.exit === null
        ? `${icon('alert')}<b>ไม่ต่อกัน</b> · EXP เลื่อนยศเป็น 0 เกมจะไม่ให้ผู้เล่นขึ้น ${to} จาก EXP เอง${fix}`
        : `${icon('alert')}<b>ไม่ต่อกัน</b> · ผู้เล่นขึ้น ${to} เมื่อ EXP ถึง <b>${fmt(g.exit)}</b> (${fmt(g.total)} + ${fmt(g.next)}) แต่แถว ${to} ตั้ง EXP สะสมไว้ ${fmt(g.start)}${fix}`;
    };
    const paintGaps = () => {
      const gaps = R.chainGaps(gapRows()), by = new Map(gaps.map(g => [g.id, g]));
      $$('[data-gap]', el).forEach(tr => {
        const g = by.get(Number(tr.dataset.gap));
        tr.classList.toggle('hidden', !g);
        if (g) $('td', tr).innerHTML = gapLine(g);
      });
      const note = $('#rankGapNote', el);
      note.classList.toggle('hidden', !gaps.length);
      if (gaps.length) note.innerHTML = `${icon('alert')}<b>ตัวเลขไม่ต่อกัน ${fmt(gaps.length)} ยศ</b>: ${gaps.slice(0, 5).map(g => `${esc(R.name(g.id))} (ยศ ${g.id})`).join(', ')}${gaps.length > 5 ? ` และอีก ${fmt(gaps.length - 5)} ยศ` : ''} · ผู้เล่นขึ้นยศถัดไปเมื่อ EXP ถึง EXP สะสม + EXP เลื่อนยศ ของยศที่เขาอยู่ ไม่ใช่ EXP สะสมของยศถัดไป · ยังกดบันทึกได้ตามปกติ`;
      return gaps.length;
    };
    el.oninput = e => { const tr = e.target.closest('[data-rank]'); if (tr && e.target.matches('input')) { touch(Number(tr.dataset.rank)); paintGaps(); } };
    el.onclick = async e => {
      if (e.target.closest('[data-rundo]')) { route(); return; }
      const all = e.target.closest('[data-rsaveall]');
      if (all) {
        all.disabled = true;
        let saved = 0, failed = '';
        for (const id of [...dirty]) {
          const tr = $(`[data-rank="${id}"]`, el);
          try {
            await api(`/api/settings/ranks/${id}`, { method: 'POST', body: { title: '', totalExp: Number($('[data-total]', tr).value), nextExp: Number($('[data-next]', tr).value), goldUp: Number($('[data-gold]', tr).value), rewards: rewards[id].map(g => g.itemId) } });
            dirty.delete(id); tr.classList.remove('dirty'); saved++;
          } catch (err) { failed = `${R.name(id)}: ${err.message}`; break; }
        }
        all.disabled = false;
        if (failed) { toast(`บันทึกแล้ว ${saved} ยศ · ไม่สำเร็จ ${failed}`, true); $('#rankBarText').innerHTML = `<b>เหลือ ${fmt(dirty.size)} ยศที่ยังไม่บันทึก</b>`; }
        else {
          const left = paintGaps();
          toast(`บันทึกตารางยศแล้ว ${saved} ยศ${left ? ` · ยังมี ${fmt(left)} ยศที่ตัวเลขไม่ต่อกัน (ดูข้อความสีเหลือง)` : ''}`);
          $('#rankBar').classList.add('hidden');
        }
        return;
      }
      const tr = e.target.closest('[data-rank]'); if (!tr) return;
      const id = Number(tr.dataset.rank);
      const rm = e.target.closest('[data-rmrw]'); if (rm) { rewards[id].splice(Number(rm.dataset.rmrw), 1); drawRw(id); touch(id); return; }
      if (e.target.closest('[data-addrw]')) {
        if (rewards[id].length >= 4) { toast('ใส่ได้สูงสุด 4 ชิ้น', true); return; }
        await formModal({ title: `ของรางวัลเลื่อนยศ: ${R.name(id)}`, okHidden: true, html: '<p class="hint">ผู้เล่นได้แบบแรกที่ร้านค้าตั้งไว้</p><div data-s></div>',
          setup: (form, close) => itemSearch($('[data-s]', form), item => { rewards[id].push({ itemId: item.id, name: itemName(item) }); drawRw(id); touch(id); close(true); }) });
      }
    };
    paintGaps();
  });

  // ------------------------------------------------------------------ GM history

  G.page('system/logs', async ({ el }) => {
    let page = 0, rows = [], done = false;
    const f = { q: '', actor: '', action: '' };
    el.innerHTML = `<div class="toolbar"><label class="search">${icon('search')}<input type="search" id="lq" placeholder="ค้นหารายละเอียด ชื่อผู้เล่น หรือ ID"></label>
        <select id="lactor"></select><select id="laction"></select></div>
      ${card({ flush: true, id: 'logList', body: loading })}<div class="pager"><span class="muted" id="lcount"></span><button type="button" class="btn sm" id="lmore">โหลดเพิ่ม</button></div>`;
    const fill = (sel, values, label, name) => {
      const cur = sel.value;
      sel.innerHTML = `<option value="">${label}</option>` + values.map(v => `<option value="${esc(v)}" ${v === cur ? 'selected' : ''}>${esc(name(v))}</option>`).join('');
    };
    const draw = () => {
      const q = f.q.toLowerCase();
      const shown = rows.filter(l => (!f.actor || l.actor === f.actor) && (!f.action || l.action === f.action)
        && (!q || [l.detail, l.nickname, l.playerId, l.actor].some(v => String(v || '').toLowerCase().includes(q))));
      fill($('#lactor'), [...new Set(rows.map(l => l.actor))].sort(), 'GM ทุกคน', v => v);
      fill($('#laction'), [...new Set(rows.map(l => l.action))].sort(), 'ทุกการกระทำ', v => ACTIONS[v] || v);
      $('#logList .card-b').innerHTML = logTable(shown);
      $('#lcount').textContent = `แสดง ${fmt(shown.length)} จาก ${fmt(rows.length)} รายการที่โหลดมา`;
      $('#lmore').disabled = done;
      $('#lmore').textContent = done ? 'โหลดครบแล้ว' : 'โหลดเพิ่ม';
    };
    const more = async () => {
      const next = await api(`/api/logs?page=${page}`);
      rows = rows.concat(next); page++; done = next.length < 100;
      if ($('#logList')) draw();
    };
    $('#lq').oninput = debounce(() => { f.q = $('#lq').value.trim(); draw(); }, 200);
    $('#lactor').onchange = e => { f.actor = e.target.value; draw(); };
    $('#laction').onchange = e => { f.action = e.target.value; draw(); };
    $('#lmore').onclick = e => { e.target.disabled = true; more().catch(err => { toast(err.message, true); e.target.disabled = false; }); };
    await more();
  });

  // ------------------------------------------------------------------ GM users (the owner only, game-server/src/gm/users.ts)

  const USERNAME_RE = /^[A-Za-z0-9_.-]{3,24}$/;
  const PW_ALPHABET = 'abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789';
  const randomPassword = () => Array.from(crypto.getRandomValues(new Uint32Array(12)), n => PW_ALPHABET[n % PW_ALPHABET.length]).join('');

  G.page('system/gms', async ({ el, acts }) => {
    let data = await api('/api/gm-users');
    const permName = key => (data.perms.find(p => p.key === key) || { label: key }).label;
    const permBoxes = on => `<div class="perm-grid">${data.perms.map(p => `<label class="perm-box"><input type="checkbox" name="perm" value="${p.key}" ${on.includes(p.key) ? 'checked' : ''}>
        <span><b>${esc(p.label)}</b><small>${esc(p.desc)}</small></span></label>`).join('')}</div>
      <div class="row"><button type="button" class="btn sm" data-allperm>เลือกทุกสิทธิ์</button><button type="button" class="btn sm plain" data-noperm>ไม่เลือกเลย</button></div>`;
    const wirePerms = form => {
      form.addEventListener('click', e => {
        const all = e.target.closest('[data-allperm]'), none = e.target.closest('[data-noperm]');
        if (all || none) $$('input[name=perm]', form).forEach(i => { i.checked = !!all; });
      });
    };
    const picked = form => $$('input[name=perm]:checked', form).map(i => i.value);
    const passwordField = (label, required) => `<label class="field"><span>${label}</span><div class="row nw"><input name="password" type="text" maxlength="64" autocomplete="new-password" class="grow" ${required ? 'required' : ''}>
      <button type="button" class="btn" data-genpw>${icon('refresh')}สุ่มรหัส</button></div></label>`;
    const wirePassword = form => { $('[data-genpw]', form).onclick = () => { form.elements.password.value = randomPassword(); }; };
    const checkPassword = (pw, required) => {
      if (!pw && !required) return true;
      if (pw.length < 6 || pw.length > 64) { toast('รหัสผ่านต้องยาว 6-64 ตัวอักษร', true); return false; }
      return true;
    };
    // the owner hands the login to the new GM: shown once, with a copy button
    const handOver = (username, password, title) => modal({ title, cancel: false, ok: 'ปิด',
      html: `<p>ส่งข้อมูลนี้ให้ GM ใช้เข้าหน้านี้ที่ <code>${esc(location.origin + location.pathname)}</code></p>
        <div class="secret"><code>${esc(username)}</code><button type="button" class="btn sm" data-copy="${esc(username)}">คัดลอกชื่อ</button></div>
        <div class="secret"><code>${esc(password)}</code><button type="button" class="btn sm" data-copy="${esc(password)}">คัดลอกรหัส</button></div>
        <p class="hint">หน้านี้จะไม่แสดงรหัสนี้อีก</p>` });

    acts.innerHTML = `<button type="button" class="btn go lg" data-newgm>${icon('plus')}สร้างผู้ใช้ GM</button>`;
    const draw = () => {
      const users = data.users;
      el.innerHTML = card({ title: 'บัญชีเจ้าของ', desc: 'ทุกสิทธิ์ และเป็นบัญชีเดียวที่จัดการผู้ใช้ GM ได้', ico: 'shield', tone: 't-red',
          body: `<div class="who"><span class="pic none">${icon('key')}</span><div><b>${esc(data.owner)}</b>
            <small>เปลี่ยนชื่อ / รหัสได้ที่ .local/gm-panel.ini (User, Password) แล้วรีสตาร์ทเซิร์ฟเวอร์</small></div></div>` })
        + `<div class="mt">${card({ title: `ผู้ใช้ GM (${fmt(users.length)})`, desc: 'GM แต่ละคนเห็นเฉพาะเมนูที่มีสิทธิ์ — เปลี่ยนสิทธิ์หรือลบแล้วมีผลทันที แม้กำลังเปิดหน้านี้อยู่', ico: 'players', tone: 't-blue', flush: true,
          body: users.length ? tbl('<th>ผู้ใช้</th><th>สิทธิ์</th><th>สร้างเมื่อ</th><th>เข้าล่าสุด</th><th></th>', users.map((u, i) => `<tr>
              <td class="nw"><b>${esc(u.username)}</b></td>
              <td>${u.perms.length === data.perms.length ? tag('ทุกสิทธิ์', 'green') : u.perms.length ? `<span class="tags">${u.perms.map(k => tag(esc(permName(k)), 'blue')).join(' ')}</span>` : tag('ยังไม่มีสิทธิ์', 'amber')}</td>
              <td class="small muted nw">${esc(dt(u.createdAt))}${u.createdBy ? `<div>โดย ${esc(u.createdBy)}</div>` : ''}</td>
              <td class="small muted nw">${u.lastLogin ? esc(dt(u.lastLogin)) : 'ยังไม่เคยเข้า'}</td>
              <td class="r"><div class="row nw end"><button type="button" class="btn sm" data-editgm="${i}">${icon('pencil')}แก้สิทธิ์</button>
                <button type="button" class="btn sm" data-pwgm="${i}">${icon('key')}เปลี่ยนรหัส</button>
                <button type="button" class="btn sm bad" data-rmgm="${i}">${icon('trash')}ลบ</button></div></td></tr>`).join(''))
            : empty('ยังไม่มีผู้ใช้ GM — กด “สร้างผู้ใช้ GM” ด้านบน', 'players') })}</div>`;
    };
    const reload = async () => { data = await api('/api/gm-users'); draw(); };
    draw();

    const create = () => formModal({
      title: 'สร้างผู้ใช้ GM', ok: 'สร้างผู้ใช้',
      html: `<div class="stack s"><div class="form">
          <label class="field"><span>ชื่อผู้ใช้ <small>(3-24 ตัว a-z 0-9 _ . -)</small></span><input name="username" maxlength="24" autocomplete="off" required></label>
          ${passwordField('รหัสผ่าน <small>(6-64 ตัว)</small>', true)}</div>
        <div class="field"><span>ให้ทำอะไรได้บ้าง</span></div>${permBoxes(['players'])}</div>`,
      setup: form => { wirePerms(form); wirePassword(form); form.elements.password.value = randomPassword(); },
      onSubmit: async form => {
        const username = form.elements.username.value.trim(), password = form.elements.password.value;
        if (!USERNAME_RE.test(username)) { toast('ชื่อผู้ใช้ต้องยาว 3-24 ตัว ใช้ได้เฉพาะ a-z A-Z 0-9 _ . -', true); return false; }
        if (!checkPassword(password, true)) return false;
        const perms = picked(form);
        if (!perms.length) { toast('เลือกสิทธิ์อย่างน้อย 1 อย่าง', true); return false; }
        const r = await api('/api/gm-users', { method: 'POST', body: { username, password, perms } });
        toast(r.message);
        await reload();
        setTimeout(() => handOver(username, password, `สร้าง ${username} แล้ว`), 0); // after this dialog closes (one dialog at a time)
      }
    });
    const editPerms = u => formModal({
      title: `สิทธิ์ของ ${u.username}`, ok: 'บันทึกสิทธิ์',
      html: `<p class="hint">มีผลทันที ถ้า ${esc(u.username)} เปิดหน้านี้อยู่ เมนูจะเปลี่ยนตามภายในไม่กี่วินาที</p>${permBoxes(u.perms)}`,
      setup: wirePerms,
      onSubmit: async form => {
        const r = await api(`/api/gm-users/${u.id}`, { method: 'POST', body: { perms: picked(form) } });
        toast(r.message);
        await reload();
      }
    });
    const changePassword = u => formModal({
      title: `เปลี่ยนรหัสของ ${u.username}`, ok: 'เปลี่ยนรหัส',
      html: `<div class="stack s"><p class="hint">รหัสเดิมใช้ไม่ได้ทันทีที่บันทึก (ที่เปิดหน้าอยู่ไม่หลุด)</p>${passwordField('รหัสใหม่ <small>(6-64 ตัว)</small>', true)}</div>`,
      setup: form => { wirePassword(form); form.elements.password.value = randomPassword(); },
      onSubmit: async form => {
        const password = form.elements.password.value;
        if (!checkPassword(password, true)) return false;
        const r = await api(`/api/gm-users/${u.id}`, { method: 'POST', body: { password } });
        toast(r.message);
        await reload();
        setTimeout(() => handOver(u.username, password, `รหัสใหม่ของ ${u.username}`), 0);
      }
    });

    acts.onclick = e => { if (e.target.closest('[data-newgm]')) create(); };
    view.onclick = async e => {
      const ed = e.target.closest('[data-editgm]'); if (ed) { await editPerms(data.users[Number(ed.dataset.editgm)]); return; }
      const pw = e.target.closest('[data-pwgm]'); if (pw) { await changePassword(data.users[Number(pw.dataset.pwgm)]); return; }
      const rm = e.target.closest('[data-rmgm]');
      if (rm) {
        const u = data.users[Number(rm.dataset.rmgm)];
        if (!await modal({ title: `ลบผู้ใช้ GM ${u.username}?`, text: 'บัญชีนี้เข้าหน้านี้ไม่ได้อีก และถ้าเปิดค้างอยู่จะถูกออกจากระบบทันที — ประวัติการทำงานยังอยู่', ok: 'ลบผู้ใช้', danger: true })) return;
        await act(rm, () => api(`/api/gm-users/${u.id}`, { method: 'DELETE' }), reload);
      }
    };
  });
})();

'use strict';
// [RECRIADO] Shared "pick items into a basket, send once" controls for every page that hands out items:
// itemBrowser = category tabs + search + picture grid, basket = the lines to send with one confirm.
(() => {
  const G = window.GM;
  const { $, $$, api, esc, fmt, toast, modal, icon, catName, itemName, itemPic, charaHp, debounce } = G;

  const MODES = [['permanent', 'ถาวร'], ['days', 'วัน'], ['units', 'ชิ้น']];
  // classes that are kept forever by default; everything else follows its first shop duration / count
  const PERMANENT_CLASSES = new Set([1, 2, 3, 4, 6, 7, 8, 27]);
  const suggest = item => {
    if (PERMANENT_CLASSES.has(item.cls)) return { mode: 'permanent', amount: 1 };
    const first = (item.counts || [])[0] || 1;
    if (first >= 3600) return { mode: 'days', amount: Math.max(1, Math.round(first / 86400)) };
    return { mode: 'units', amount: first };
  };
  const grantText = line => (line.mode === 'permanent' ? 'ถาวร' : line.mode === 'days' ? `${fmt(line.amount)} วัน` : `${fmt(line.amount)} ชิ้น`);

  async function classes() {
    if (!G.state.classes) {
      try { G.state.classes = await api('/api/catalog/classes'); } catch (e) { G.state.classes = [1, 2, 3, 4, 5, 6, 7, 8, 16, 17]; }
    }
    return G.state.classes;
  }

  // the sale copies of a PC weapon (server webclient.ts classifyVariants): the standard item is the one the shop sells;
  // the others are the same weapon handed out another way. The list lives in core.js, shared with itemSearch({ variants: true }).
  const VARIANTS = G.VARIANTS;
  const variantName = v => (VARIANTS.find(([k]) => k === v) || VARIANTS[0])[1];

  // Category tabs + search over a grid of item pictures. Browsing works without typing anything.
  // `onPick(item)`; `isPicked(id)` marks items already chosen.
  function itemBrowser(root, { onPick, isPicked = () => false, start = 1 } = {}) {
    root.innerHTML = `<div class="ib"><div class="ib-bar"><div class="ib-cats seg" data-cats></div>
        <label class="search ib-q">${icon('search')}<input type="search" data-q placeholder="ค้นหาชื่อไอเทม หรือรหัส เช่น AK, Kriss, 103004"></label></div>
      <div class="ib-vars seg hidden" data-vars style="margin-top:8px"></div>
      <div class="ib-grid" data-r>${G.loading}</div><p class="hint ib-more hidden" data-more></p></div>`;
    const q = $('[data-q]', root), grid = $('[data-r]', root), more = $('[data-more]', root), cats = $('[data-cats]', root), vars = $('[data-vars]', root);
    // all = every item of the category (or the search); items = the ones of the chosen variant group
    let cls = 0, all = [], items = [], shown = 0, query = '', variant = 'standard';
    const PAGE = 120;
    const mark = () => $$('[data-i]', grid).forEach(b => b.classList.toggle('in', isPicked(items[Number(b.dataset.i)].id)));
    const tile = (item, i) => `<button type="button" class="ib-item" data-i="${i}" title="${esc(itemName(item))} · รหัส ${item.id}">
        ${itemPic(item.id, item.cls)}<b>${esc(itemName(item))}</b><small>${item.id}${query ? ` · ${esc(catName(item.cls))}` : ''}${item.noShop ? ' · ไม่มีในร้าน เลือกระยะเวลาเอง' : ''}</small>${charaHp(item)}<i>${icon('check')}</i></button>`;
    // a whole category can hold ~700 pictures: draw them in pages while the grid is scrolled down
    const drawMore = () => {
      if (shown >= items.length) return;
      const next = items.slice(shown, shown + PAGE);
      grid.insertAdjacentHTML('beforeend', next.map((item, j) => tile(item, shown + j)).join(''));
      shown += next.length;
      mark();
    };
    // One variant group at a time, browsing and searching alike: the standard items first (or the first group that has items)
    const show = () => {
      const count = {};
      for (const i of all) count[i.variant || 'standard'] = (count[i.variant || 'standard'] || 0) + 1;
      if (!count[variant]) variant = count.standard ? 'standard' : (VARIANTS.find(([k]) => count[k]) || VARIANTS[0])[0];
      const groups = VARIANTS.filter(([k]) => count[k]);
      vars.classList.toggle('hidden', groups.length < 2);
      vars.innerHTML = groups.map(([k, label]) => `<button type="button" data-v="${k}" class="${k === variant ? 'on' : ''}">${esc(label)} <small>${fmt(count[k])}</small></button>`).join('');
      items = all.filter(i => (i.variant || 'standard') === variant);
      grid.scrollTop = 0;
      shown = 0;
      grid.innerHTML = items.length ? '' : `<div class="hint ib-none">ไม่พบไอเทม${query ? ` “${esc(query)}”` : 'ในหมวดนี้'} — มีเฉพาะไอเทมที่เกมเวอร์ชันเว็บแสดงได้</div>`;
      drawMore();
      more.classList.toggle('hidden', !items.length);
      const where = query ? `ค้นหา “${query}”` : catName(cls), whole = query ? 'พบทั้งหมด' : 'ทั้งหมวด';
      const head = groups.length > 1
        ? `${where} · ${variantName(variant)} ${fmt(items.length)} ชิ้น (${whole} ${fmt(all.length)} ชิ้น)`
        : `${query ? `พบ ${fmt(items.length)} ชิ้น` : `${catName(cls)} ทั้งหมด ${fmt(items.length)} ชิ้น`}${items.length && variant !== 'standard' ? ` · ${variantName(variant)}` : ''}`;
      more.textContent = `${head}${all.length >= 5000 ? ' (แสดง 5,000 ชิ้นแรก — พิมพ์ชื่อหรือรหัสเพื่อหาชิ้นอื่น)' : ''} · มีเฉพาะไอเทมที่เกมเวอร์ชันเว็บแสดงได้`;
    };
    const load = debounce(async () => {
      const typed = q.value.trim();
      if (typed !== query) variant = 'standard'; // a new search opens on its standard items too
      query = typed;
      // a search looks in every category; the tab only narrows browsing
      const c = query ? 0 : cls;
      $$('[data-c]', cats).forEach(x => x.classList.toggle('on', !query && Number(x.dataset.c) === cls));
      try {
        all = await api(`/api/catalog?q=${encodeURIComponent(query)}&cls=${c}&limit=5000`);
        show();
      } catch (e) { grid.innerHTML = `<div class="err-box">${esc(e.message)}</div>`; }
    }, 200);
    vars.onclick = e => {
      const b = e.target.closest('[data-v]'); if (!b) return;
      variant = b.dataset.v;
      show();
    };
    grid.onscroll = () => { if (grid.scrollTop + grid.clientHeight > grid.scrollHeight - 400) drawMore(); };
    classes().then(list => {
      cls = list.includes(start) ? start : list[0] || 0;
      cats.innerHTML = list.map(c => `<button type="button" data-c="${c}" class="${c === cls ? 'on' : ''}">${esc(catName(c))}</button>`).join('');
      load();
    });
    cats.onclick = e => {
      const b = e.target.closest('[data-c]'); if (!b) return;
      cls = Number(b.dataset.c);
      $$('[data-c]', cats).forEach(x => x.classList.toggle('on', x === b));
      q.value = '';
      variant = 'standard'; // every category opens on its standard items
      load();
    };
    q.oninput = load;
    // the mouse wheel anywhere on the picker card scrolls the item grid, never the whole page
    const box = root.closest('.card') || root;
    box.onwheel = e => {
      if (!grid.isConnected || e.ctrlKey) return;
      e.preventDefault();
      const step = e.deltaMode === 1 ? 40 : e.deltaMode === 2 ? grid.clientHeight : 1;
      grid.scrollTop += e.deltaY * step;
    };
    grid.onclick = e => { const b = e.target.closest('[data-i]'); if (b) { onPick(items[Number(b.dataset.i)]); mark(); } };
    return { mark, focus: () => q.focus() };
  }

  // The lines to hand out and one "send all" button.
  // target() -> { label, count, error }  · send(line) posts one line, throws on failure
  // · after(sentCount) refreshes the page · money / mail lines are allowed when the page adds them.
  function basket(root, { title = 'ตะกร้า', target, send, after, verb = 'ส่ง' }) {
    let lines = [];
    let seq = 0;
    root.innerHTML = `<section class="card basket"><header class="card-h"><span class="ico">${icon('gift')}</span><div class="words"><h2 data-title></h2></div>
        <button type="button" class="btn sm plain" data-clear>ล้าง</button></header>
      <div class="bk-to" data-to></div><div class="bk-lines" data-lines></div>
      <div class="bk-foot"><button type="button" class="btn go lg full" data-send></button><p class="hint" data-why></p></div></section>`;
    const box = $('[data-lines]', root);
    const draw = () => {
      const t = target();
      $('[data-title]', root).textContent = lines.length ? `${title} (${lines.length})` : title;
      $('[data-to]', root).innerHTML = `<span class="muted">${verb}ให้</span> ${t.count ? `<b>${esc(t.label)}</b>` : '<span class="bk-need">ยังไม่ได้เลือกผู้รับ</span>'}`;
      box.innerHTML = lines.length ? lines.map(line => `<div class="bk-line ${line.failed ? 'failed' : ''}" data-line="${line.key}">${lineBody(line)}
          <button type="button" class="btn sm sq plain" data-rm="${line.key}" title="เอาออก" aria-label="เอาออก">×</button>${line.failed ? `<p class="bk-err">${esc(line.failed)}</p>` : ''}</div>`).join('')
        : `<div class="bk-empty">${icon('gift')}<p>กดที่ไอเทมเพื่อใส่ตะกร้า<br><span class="muted">ใส่ได้หลายชิ้น แล้วกด${verb}ครั้งเดียว</span></p></div>`;
      const send = $('[data-send]', root);
      send.innerHTML = `${icon('gift')}${verb}${lines.length ? `ทั้งหมด ${lines.length} รายการ` : ''}`;
      const why = !lines.length ? '' : t.error || (!t.count ? 'เลือกผู้รับก่อน' : '');
      send.disabled = !lines.length || !!why;
      $('[data-why]', root).textContent = why;
      $('[data-clear]', root).classList.toggle('hidden', !lines.length);
    };
    const lineBody = line => {
      if (line.kind === 'money') return `<span class="pic none">${icon('coin')}</span><div class="bk-name"><b>${moneyText(line)}</b><small>${line.sign < 0 ? 'หักออกจากยอดเดิม' : 'บวกเพิ่มจากยอดเดิม'}</small></div>`;
      if (line.kind === 'mail') return `<span class="pic none">${icon('mail')}</span><div class="bk-name"><b>จดหมาย</b><small class="bk-text">${esc(line.text)}</small></div>`;
      return `${itemPic(line.item.id, line.item.cls)}<div class="bk-name"><b>${esc(itemName(line.item))}</b><small>${line.item.id}</small>${charaHp(line.item)}</div>
        <div class="bk-how"><select data-mode="${line.key}" aria-label="ให้แบบไหน">${MODES.map(([k, l]) => `<option value="${k}" ${k === line.mode ? 'selected' : ''}>${l}</option>`).join('')}</select>
          <input type="number" class="n ${line.mode === 'permanent' ? 'hidden' : ''}" data-amount="${line.key}" min="1" value="${line.amount}" aria-label="${line.mode === 'days' ? 'กี่วัน' : 'กี่ชิ้น'}"></div>`;
    };
    const moneyText = line => [['Gold', line.gold], ['Cash', line.cash], ['Diamond', line.diamonds], ['Tags', line.tags]].filter(x => x[1]).map(([k, n]) => `${line.sign < 0 ? '−' : '+'}${fmt(n)} ${k}`).join(' · ');
    const find = key => lines.find(l => String(l.key) === String(key));
    root.onclick = async e => {
      const rm = e.target.closest('[data-rm]');
      if (rm) { lines = lines.filter(l => String(l.key) !== rm.dataset.rm); draw(); changed(); return; }
      if (e.target.closest('[data-clear]')) { lines = []; draw(); changed(); return; }
      if (e.target.closest('[data-send]')) await sendAll(e.target.closest('[data-send]'));
    };
    root.onchange = e => {
      const m = e.target.closest('[data-mode]');
      if (m) {
        const line = find(m.dataset.mode);
        const was = line.mode;
        line.mode = m.value;
        // a fresh duration starts at 30 days / 1 piece, not at whatever the previous mode left behind
        if (line.mode === 'days' && (was !== 'days' || line.amount > 3650)) line.amount = 30;
        if (line.mode === 'units' && was !== 'units') line.amount = 1;
        draw();
      }
    };
    root.oninput = e => {
      const a = e.target.closest('[data-amount]');
      if (a) find(a.dataset.amount).amount = Math.max(1, parseInt(a.value, 10) || 1);
    };
    let changed = () => {};
    const sendAll = async button => {
      const t = target();
      if (!lines.length || !t.count || t.error) { draw(); return; }
      const list = lines.map(l => `<li>${l.kind === 'item' ? `${itemPic(l.item.id, l.item.cls)}<span><b>${esc(itemName(l.item))}</b> <span class="muted">${grantText(l)}</span></span>`
        : l.kind === 'money' ? `<span class="pic none">${icon('coin')}</span><span><b>${moneyText(l)}</b></span>` : `<span class="pic none">${icon('mail')}</span><span><b>จดหมาย</b> <span class="muted">${esc(l.text)}</span></span>`}</li>`).join('');
      const ok = await modal({ title: `${verb} ${lines.length} รายการ ให้ ${t.label}?`, ok: `${verb}เลย`,
        html: `<ul class="bk-confirm">${list}</ul>${t.count > 1 ? `<p class="hint">ทุกคนได้ครบทุกรายการ · คนที่ออฟไลน์ได้รับตอนเข้าเกมครั้งถัดไป</p>` : ''}` });
      if (!ok) return;
      button.disabled = true;
      let sent = 0;
      for (const line of [...lines]) {
        try { await send(line, t); sent++; lines = lines.filter(l => l !== line); }
        catch (err) { line.failed = err.message; }
        draw();
      }
      if (sent && !lines.length) toast(`${verb}ครบ ${sent} รายการแล้ว`);
      else if (sent) toast(`${verb}ได้ ${sent} รายการ · ไม่สำเร็จ ${lines.length} รายการ (ยังอยู่ในตะกร้า)`, true);
      else toast(`${verb}ไม่สำเร็จ — ดูข้อความสีแดงในตะกร้า`, true);
      button.disabled = false;
      draw();
      changed();
      if (sent && after) await after(sent);
    };
    draw();
    return {
      has: id => lines.some(l => l.kind === 'item' && l.item.id === id),
      addItem(item) {
        const old = lines.find(l => l.kind === 'item' && l.item.id === item.id);
        if (old) { toast(`${itemName(item)} อยู่ในตะกร้าแล้ว — แก้จำนวนในตะกร้าได้`); return; }
        lines.push({ key: ++seq, kind: 'item', item, ...suggest(item) });
        draw(); changed();
      },
      // one money line and one mail line at most; a new one replaces the old
      setLine(line) {
        lines = lines.filter(l => l.kind !== line.kind);
        lines.push({ key: ++seq, ...line });
        draw(); changed();
      },
      refresh: draw,
      onChange(fn) { changed = fn; },
      lines: () => lines
    };
  }

  Object.assign(G, { itemBrowser, basket, grantText });
})();

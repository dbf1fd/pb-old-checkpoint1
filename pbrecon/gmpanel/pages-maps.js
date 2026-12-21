'use strict';
// [RECRIADO] Map rotation: which maps each room mode may use (game-server/src/shared/mapRotation.ts). The page lists only the maps a
// mode supports (the server sends them), so a Bomb map can never be put in Deathmatch. Picking a map while the mode uses
// "every map" or "its parent's maps" turns it into its own list, starting from what it had.
// (2026-11-14, owner: "ขนาดแมป ... จะได้เลือกถูกว่าเปิดดีไหม") Every picture carries what the map costs a player to download (the server
// reads the web build's table, src/shared/mapSizes.ts), the header sums up the maps that are on, and the grid can be sorted by size.
(() => {
  const G = window.GM;
  const { $, $$, api, esc, icon, switchBox, act, toast } = G;
  const GROUPS = [['main', 'โหมดหลัก'], ['special', 'โหมดอาวุธพิเศษ'], ['ai', 'ฝึกกับบอท']];
  /** "5.6 MB", "35 MB": the rule of web-client/src/shared/mapSize.ts (one decimal under 10 MB, none above), the one the players read */
  const MB = 1048576;
  const mb = bytes => `${(Math.max(0, bytes) / MB).toFixed(bytes < 10 * MB ? 1 : 0)} MB`;

  G.page('system/maps', async ({ el, acts }) => {
    let data = await api('/api/settings/map-rotation');
    let policy = structuredClone(data.policy), saved = structuredClone(data.policy);
    let current = data.modes[0].key, query = '', show = 'all', order = 'default';
    const mapOf = new Map(data.maps.map(m => [m.mapId, m]));
    const def = key => data.modes.find(m => m.key === key);
    /** the small size tag on a map picture: what travels, amber / red for the big ones, "—" when the last web build does not list the map */
    const sizeChip = x => !data.sizesKnown ? '' : x.size ? `<span class="maps-size ${x.size.tier}">${esc(x.size.label)}</span>` : '<span class="maps-size none">—</span>';
    const sizeTitle = x => !data.sizesKnown ? '' : x.size
      ? ` · โหลดจริง ≈ ${x.size.label} (บีบอัดแล้ว) · ไฟล์ในเครื่อง ${mb(x.size.bytes)}`
      : ' · ยังไม่มีขนาด (แมปนี้ยังไม่อยู่ในการ build ฝั่งเว็บล่าสุด)';
    /** the header's one line about the maps that are on: average, the biggest, how many are amber / red */
    const sizeLine = ids => {
      if (!data.sizesKnown) return 'ยังไม่มีตารางขนาดแมป — ต้อง build ฝั่งเว็บก่อน ขนาดถึงจะขึ้น';
      const sized = ids.map(id => mapOf.get(id)).filter(x => x && x.size);
      if (!sized.length) return 'แมปที่เปิดอยู่ยังไม่มีขนาดในตาราง';
      const sum = sized.reduce((s, x) => s + x.size.wire, 0), top = sized.reduce((a, b) => (b.size.wire > a.size.wire ? b : a));
      const big = sized.filter(x => x.size.tier === 'huge').length, large = sized.filter(x => x.size.tier === 'large').length;
      return `ขนาดโหลดของแมปที่เปิด: เฉลี่ย <b>${mb(sum / sized.length)}</b> · ใหญ่สุด <b>${esc(top.name)} ${mb(top.size.wire)}</b>`
        + ` · <span class="large">เหลือง ≥ ${mb(data.sizeTiers.large)}: ${large} แมป</span> · <span class="huge">แดง ≥ ${mb(data.sizeTiers.huge)}: ${big} แมป</span>`;
    };
    /** the maps the mode uses now (src/shared/mapRotation.ts allowedMapIds) */
    const allowed = key => {
      const d = def(key), m = policy.modes[key];
      if (m.source === 'custom') return d.supported.filter(id => m.maps.includes(id));
      if (m.source === 'parent' && d.parent) { const up = new Set(allowed(d.parent)); return d.supported.filter(id => up.has(id)); }
      return d.supported;
    };
    const dirty = key => JSON.stringify(policy.modes[key]) !== JSON.stringify(saved.modes[key]);
    const changed = () => data.modes.filter(m => dirty(m.key)).length;
    const problems = () => data.modes.filter(m => policy.modes[m.key].enabled && !allowed(m.key).length);
    const sourceText = key => {
      const d = def(key), m = policy.modes[key];
      return m.source === 'all' ? 'ทุกแมปที่รองรับ' : m.source === 'parent' ? `ตาม${def(d.parent).label}` : 'เลือกเอง';
    };

    acts.innerHTML = `<button type="button" class="btn" id="mapsUndo">${icon('back')}ยกเลิกที่แก้</button>
      <button type="button" class="btn go lg" id="mapsSave">${icon('check')}บันทึกและใช้ทันที</button>`;
    el.classList.add('maps-page');
    el.innerHTML = `<div class="maps-summary" data-summary role="status" aria-live="polite"></div>
      <div class="maps-layout">
        <nav class="maps-rail card" aria-label="เลือกโหมด" data-rail></nav>
        <section class="maps-editor card" data-editor></section>
      </div>`;

    function paintRail() {
      $('[data-rail]', el).innerHTML = GROUPS.map(([g, label]) => {
        const list = data.modes.filter(m => m.group === g);
        return `<div class="maps-rail-h">${esc(label)}</div>` + list.map(m => {
          const p = policy.modes[m.key], n = allowed(m.key).length, bad = p.enabled && !n;
          return `<button type="button" class="maps-mode ${m.key === current ? 'on' : ''} ${p.enabled ? '' : 'off'}" data-mode="${esc(m.key)}" aria-current="${m.key === current}">
            <span class="maps-dot ${bad ? 'bad' : p.enabled ? 'ok' : ''}"></span>
            <span class="maps-mode-t"><b>${esc(m.label)}</b><small>${p.enabled ? `${n}/${m.supported.length} แมป · ${esc(sourceText(m.key))}` : 'ปิดโหมดนี้อยู่'}</small></span>
            ${dirty(m.key) ? '<span class="maps-edited" title="ยังไม่บันทึก">แก้แล้ว</span>' : ''}</button>`;
        }).join('');
      }).join('');
    }

    function paintEditor() {
      const d = def(current), m = policy.modes[current], list = allowed(current), on = new Set(list);
      const sources = [['all', 'ทุกแมปที่รองรับ'], ...(d.parent ? [['parent', `ตาม${def(d.parent).label}`]] : []), ['custom', 'เลือกเอง']];
      const same = data.modes.filter(x => x.key !== current && x.supported.some(id => d.supported.includes(id)));
      const q = query.trim().toLowerCase();
      const maps = d.supported.map(id => mapOf.get(id)).filter(Boolean)
        .filter(x => !q || x.name.toLowerCase().includes(q) || String(x.mapId) === q)
        .filter(x => show === 'all' || (show === 'on') === on.has(x.mapId));
      // biggest first; a map without a size goes last
      if (order === 'size') maps.sort((a, b) => (b.size ? b.size.wire : -1) - (a.size ? a.size.wire : -1) || a.name.localeCompare(b.name, 'en'));
      const hint = m.source === 'all' ? 'ใช้ทุกแมปที่โหมดนี้รองรับ แมปใหม่ที่รองรับจะเข้ามาเอง — กดที่แมปเพื่อเอาออก แล้วระบบจะเปลี่ยนเป็น “เลือกเอง” ให้'
        : m.source === 'parent' ? `ใช้แมปชุดเดียวกับ${esc(def(d.parent).label)} (แก้ที่โหมดนั้นแล้วโหมดนี้เปลี่ยนตาม) — กดที่แมปเพื่อแยกเป็นชุดของโหมดนี้เอง`
        : 'กดที่แมปเพื่อเปิด / ปิด แมปที่ปิดจะไม่อยู่ในรายการตอนสร้างห้องและสุ่มแมป';
      $('[data-editor]', el).innerHTML = `
        <header class="maps-head">
          <div><h2>${esc(d.label)}</h2><p class="muted">รองรับ ${d.supported.length} แมป · เปิดอยู่ <b data-count>${list.length}</b> แมป</p>
            <p class="muted maps-sizeline" data-sizeline>${sizeLine(list)}</p></div>
          <label class="maps-open"><span>${m.enabled ? 'เปิดให้สร้างห้อง' : 'ปิดโหมดนี้อยู่'}</span>${switchBox(m.enabled, 'data-enabled aria-label="เปิดโหมดนี้ให้สร้างห้อง"')}</label>
        </header>
        ${!m.enabled ? '<div class="maps-note">ผู้เล่นจะไม่เห็นโหมดนี้ตอนสร้างห้อง ห้องที่เปิดอยู่แล้วเล่นต่อได้จนจบ</div>' : ''}
        ${m.enabled && !list.length ? '<div class="err-box">โหมดนี้ยังไม่มีแมปเลย — เลือกอย่างน้อย 1 แมป หรือปิดโหมดนี้</div>' : ''}
        <div class="maps-source"><span class="muted">แมปที่ใช้</span>
          <div class="seg">${sources.map(([k, l]) => `<button type="button" data-source="${k}" class="${k === m.source ? 'on' : ''}">${esc(l)}</button>`).join('')}</div></div>
        <p class="hint">${hint}</p>
        <div class="toolbar maps-tools">
          <label class="search">${icon('search')}<input type="search" data-query placeholder="ค้นหาชื่อแมป" value="${esc(query)}" aria-label="ค้นหาชื่อแมป"></label>
          <div class="seg">${[['all', `ทั้งหมด ${d.supported.length}`], ['on', `เปิด ${list.length}`], ['off', `ปิด ${d.supported.length - list.length}`]]
            .map(([k, l]) => `<button type="button" data-show="${k}" class="${k === show ? 'on' : ''}">${l}</button>`).join('')}</div>
          ${data.sizesKnown ? `<div class="seg" role="group" aria-label="เรียงแมป">${[['default', 'เรียงปกติ'], ['size', 'ใหญ่ → เล็ก']]
            .map(([k, l]) => `<button type="button" data-order="${k}" class="${k === order ? 'on' : ''}">${l}</button>`).join('')}</div>` : ''}
          <button type="button" class="btn sm" data-bulk="on">${icon('check')}เปิดทั้งหมด</button>
          <button type="button" class="btn sm" data-bulk="off">${icon('trash')}ปิดทั้งหมด</button>
          ${same.length ? `<select data-copy aria-label="คัดลอกแมปจากโหมดอื่น"><option value="">คัดลอกจากโหมด…</option>${same.map(x => `<option value="${esc(x.key)}">${esc(x.label)}</option>`).join('')}</select>` : ''}
        </div>
        <div class="maps-grid" data-grid>${maps.length ? maps.map(x => `
          <button type="button" class="maps-card ${on.has(x.mapId) ? 'on' : ''}" data-map="${x.mapId}" aria-pressed="${on.has(x.mapId)}" title="${esc(x.name)} · แมป #${x.mapId}${esc(sizeTitle(x))}">
            <span class="maps-pic"><img src="${esc(x.thumb)}" alt="" loading="lazy" width="332" height="176"><span class="maps-tick">${icon('check')}</span>${sizeChip(x)}</span>
            <span class="maps-name"><b>${esc(x.name)}</b><small>#${x.mapId}</small></span></button>`).join('')
          : `<div class="empty">${icon('search')}<p>ไม่มีแมปตามที่ค้นหา / กรอง</p></div>`}</div>`;
    }

    function paintSummary() {
      const open = data.modes.filter(m => policy.modes[m.key].enabled).length, n = changed(), bad = problems();
      $('[data-summary]', el).className = `maps-summary ${bad.length ? 'bad' : n ? 'dirty' : ''}`;
      $('[data-summary]', el).innerHTML = `เปิด <b>${open}/${data.modes.length}</b> โหมด · ` + (bad.length
        ? `ยังบันทึกไม่ได้: ${bad.map(m => esc(m.label)).join(', ')} ไม่มีแมปเลย`
        : n ? `แก้ไว้ ${n} โหมด ยังไม่บันทึก — กด “บันทึกและใช้ทันที”` : 'บันทึกแล้ว · ผู้เล่นเห็นค่านี้ตอนเปิดหน้าสร้างห้อง');
      $('#mapsSave').disabled = !n || !!bad.length;
      $('#mapsUndo').disabled = !n;
    }
    const paint = () => { paintRail(); paintEditor(); paintSummary(); };
    const light = () => { paintRail(); paintSummary(); };

    /** a pick that edits the list: from "all" / "parent" the mode becomes its own list, starting from what it used */
    const setMaps = ids => { const m = policy.modes[current]; m.source = 'custom'; m.maps = [...new Set(ids)]; };

    el.onclick = e => {
      const t = e.target.closest('button'); if (!t) return;
      if (t.dataset.mode) { current = t.dataset.mode; query = ''; show = 'all'; paint(); $('[data-editor]', el).scrollIntoView({ block: 'nearest' }); return; }
      if (t.dataset.source) {
        const m = policy.modes[current];
        if (t.dataset.source === 'custom' && m.source !== 'custom') m.maps = allowed(current);
        m.source = t.dataset.source; paint(); return;
      }
      if (t.dataset.show) { show = t.dataset.show; paintEditor(); return; }
      if (t.dataset.order) { order = t.dataset.order; paintEditor(); return; }
      if (t.dataset.bulk) {
        // the buttons act on what the grid shows (a search narrows them)
        const shown = $$('[data-map]', el).map(b => Number(b.dataset.map)), now = new Set(allowed(current));
        shown.forEach(id => (t.dataset.bulk === 'on' ? now.add(id) : now.delete(id)));
        setMaps([...now]); paint(); return;
      }
      if (t.dataset.map) {
        const id = Number(t.dataset.map), now = new Set(allowed(current)), wasCustom = policy.modes[current].source === 'custom';
        if (now.has(id)) now.delete(id); else now.add(id);
        setMaps([...now]);
        if (show !== 'all' || !wasCustom || now.size <= 1) paintEditor();
        else {
          // repaint this card and the counters only: the grid keeps its pictures and the page its scroll
          const d = def(current), onNow = now.has(id);
          t.classList.toggle('on', onNow); t.setAttribute('aria-pressed', onNow);
          $('[data-count]', el).textContent = now.size;
          $('[data-sizeline]', el).innerHTML = sizeLine([...now]);
          $$('[data-show]', el).forEach(b => { if (b.dataset.show === 'on') b.textContent = `เปิด ${now.size}`; if (b.dataset.show === 'off') b.textContent = `ปิด ${d.supported.length - now.size}`; });
        }
        light();
      }
    };
    el.onchange = e => {
      const t = e.target;
      if (t.matches('[data-enabled]')) { policy.modes[current].enabled = t.checked; paint(); }
      if (t.matches('[data-copy]') && t.value) {
        const from = def(t.value), label = from.label, supported = new Set(def(current).supported);
        const ids = allowed(t.value).filter(id => supported.has(id));
        setMaps(ids); paint();
        toast(`คัดลอกแมปจาก${label}แล้ว ${ids.length} แมป (เฉพาะแมปที่โหมดนี้รองรับ) — กดบันทึกเพื่อใช้จริง`);
      }
    };
    el.oninput = e => {
      if (!e.target.matches('[data-query]')) return;
      query = e.target.value;
      const pos = e.target.selectionStart;
      paintEditor();
      const box = $('[data-query]', el); box.focus(); box.setSelectionRange(pos, pos);
    };
    $('#mapsUndo').onclick = () => { policy = structuredClone(saved); paint(); toast('ยกเลิกสิ่งที่แก้แล้ว กลับเป็นค่าที่บันทึกไว้'); };
    $('#mapsSave').onclick = e => {
      const body = structuredClone(policy);
      act(e.currentTarget, () => api('/api/settings/map-rotation', { method: 'POST', body }), async () => {
        data = await api('/api/settings/map-rotation');
        policy = structuredClone(data.policy); saved = structuredClone(data.policy);
      }).then(paint);
    };
    paint();
  });
})();

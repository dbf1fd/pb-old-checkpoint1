'use strict';
// [RECRIADO] Original death clips stay installed; this page controls the game's server policy.
(() => {
  const G = window.GM;
  const { $, $$, api, esc, icon, act, tag, switchBox, toast } = G;
  G.page('system/death-animations', async ({ el, acts }) => {
    const data = await api('/api/settings/death-animations');
    let enabled = new Set(data.enabled), ragdoll = data.ragdoll, family = 'male', stance = 'all', state = 'all', query = '';
    let saved = JSON.stringify({ enabled: data.options.filter(c => enabled.has(c.name)).map(c => c.name), ragdoll });
    acts.innerHTML = `<button type="button" class="btn go lg" id="deathSave" disabled>${icon('check')}บันทึกท่าที่เปิด</button>`;
    el.innerHTML = `<div class="toolbar">
      <label>ตัวละคร <select data-family><option value="male">ชาย</option><option value="female">หญิง</option></select></label>
      <select data-stance aria-label="ท่าตั้งต้น"><option value="all">ยืนและย่อ · 30 ท่า</option><option value="Stand">ยืน · 15 ท่า</option><option value="Sit">ย่อ · 15 ท่า</option></select>
      <select data-state aria-label="สถานะท่า"><option value="all">ทั้งหมด</option><option value="on">เปิดอยู่</option><option value="off">ปิดอยู่</option></select>
      <label class="search">${icon('search')}<input type="search" data-query placeholder="ค้นหาชื่อท่า เช่น FrontA2"></label>
      <button type="button" class="btn" data-only-a2>เลือกเฉพาะ FrontA2</button></div>
      <div class="death-policy-summary" role="status"></div>
      <p class="hint">ใช้กับตัวละครชายและหญิงทุกตัว · ถ้าทิศหรือท่าย่อไม่มีท่าที่เปิดไว้ เกมจะใช้หนึ่งในท่าที่เปิด · ปิดท่าแล้วไฟล์ยังอยู่ เปิดกลับได้ทุกเมื่อ</p>
      <div class="setting death-physics"><span class="grow"><b>อนุญาตฟิสิกส์ล้ม (ragdoll)</b><small>ผู้เล่นที่เปิดฟิสิกส์จะใช้การล้มตามแรงกระแทกแทนคลิปที่เลือก · ปิดไว้เพื่อให้ใช้เฉพาะท่าที่เปิดด้านล่าง</small></span>${switchBox(ragdoll, 'data-ragdoll aria-label="อนุญาตฟิสิกส์ล้ม"')}</div>
      <div class="death-animation-grid" data-clips></div>`;
    const body = () => ({ enabled: data.options.filter(c => enabled.has(c.name)).map(c => c.name), ragdoll });
    const paint = () => {
      const changed = JSON.stringify(body()) !== saved;
      $('.death-policy-summary', el).textContent = `เปิด ${enabled.size} / ${data.options.length} ท่า${enabled.size === 1 ? ' · ' + [...enabled][0] : ''} · ${changed ? 'ยังไม่บันทึก' : 'บันทึกแล้ว'}${!enabled.size ? ' · ต้องเปิดอย่างน้อย 1 ท่า' : ''}`;
      $('#deathSave').disabled = !changed || !enabled.size;
      $$('[data-clip]', el).forEach(card => {
        const on = enabled.has(card.dataset.clip);
        card.classList.toggle('on', on);
        $('[data-enabled]', card).checked = on;
        $('[data-label]', card).innerHTML = tag(on ? 'เปิดใช้งาน' : 'ปิดไว้', on ? 'green' : '');
      });
      $('[data-ragdoll]', el).checked = ragdoll;
    };
    const draw = () => {
      const rows = data.options.filter(c => (stance === 'all' || c.name.startsWith(stance))
        && (state === 'all' || enabled.has(c.name) === (state === 'on')) && c.name.toLowerCase().includes(query));
      $('[data-clips]', el).innerHTML = rows.map(c => {
        const preview = c.previews[family], match = /^(Stand|Sit)_Death(Front|Back|Left|Right)(.*)$/.exec(c.name);
        const direction = { Front: 'ด้านหน้า', Back: 'ด้านหลัง', Left: 'ด้านซ้าย', Right: 'ด้านขวา' };
        return `<article class="death-animation-card ${enabled.has(c.name) ? 'on' : ''}" data-clip="${esc(c.name)}">
          <header><b>${family === 'male' ? 'M' : 'F'}${String(c.number).padStart(2, '0')}</b><span data-label></span><div class="death-switch">${switchBox(enabled.has(c.name), `data-enabled aria-label="เปิด ${esc(c.name)}" ${c.available ? '' : 'disabled'}`)}</div></header>
          <h3>${esc(c.name)}</h3>
          ${preview.videoUrl ? `<div class="death-video"><video controls loop muted playsinline preload="none" ${preview.posterUrl ? `poster="${esc(preview.posterUrl)}"` : ''} aria-label="วิดีโอ ${esc(c.name)} ชุด${family === 'male' ? 'ชาย' : 'หญิง'}"><source src="${esc(preview.videoUrl)}" type="video/mp4"></video><button type="button" class="death-video-cover" data-play aria-label="เล่นวิดีโอ ${esc(c.name)}">${preview.posterUrl ? `<img src="${esc(preview.posterUrl)}" alt="ภาพตัวอย่าง ${esc(c.name)}" loading="lazy">` : ''}<span>▶ เล่นวิดีโอ</span></button></div>` : '<div class="death-video-missing">ยังไม่มีวิดีโอพรีวิว</div>'}
          <p>${match[1] === 'Stand' ? 'ยืน' : 'ย่อ'} · ${direction[match[2]]} · แบบ ${match[3]} · ${preview.duration.toFixed(2)} วินาที${c.available ? '' : ' · ยังไม่ติดตั้งคลิป'}</p></article>`;
      }).join('') || '<p class="hint">ไม่พบท่าตามที่เลือก</p>';
      paint();
    };
    el.onchange = e => {
      if (e.target.matches('[data-enabled]')) { const name = e.target.closest('[data-clip]').dataset.clip; e.target.checked ? enabled.add(name) : enabled.delete(name); paint(); }
      else if (e.target.matches('[data-ragdoll]')) { ragdoll = e.target.checked; paint(); }
      else if (e.target.matches('[data-family]')) { family = e.target.value; draw(); }
      else if (e.target.matches('[data-stance]')) { stance = e.target.value; draw(); }
      else if (e.target.matches('[data-state]')) { state = e.target.value; draw(); }
    };
    $('[data-query]', el).oninput = e => { query = e.target.value.toLowerCase().trim(); draw(); };
    el.onclick = e => { const button = e.target.closest('[data-play]'); if (button) $('video', button.parentElement).play().catch(() => toast('เปิดวิดีโอไม่สำเร็จ กรุณาลองอีกครั้ง', true)); };
    $('[data-only-a2]', el).onclick = () => { enabled = new Set(['Stand_DeathFrontA2']); ragdoll = false; draw(); };
    $('#deathSave').onclick = e => {
      const requested = body();
      act(e.target.closest('button'), () => api('/api/settings/death-animations', { method: 'POST', body: requested }), () => { saved = JSON.stringify(requested); }).then(paint);
    };
    // One video at a time; replacing the list also stops old playback.
    el.addEventListener('play', e => { if (e.target.tagName === 'VIDEO') $$('video', el).forEach(v => { if (v !== e.target) v.pause(); }); }, true);
    el.addEventListener('playing', e => { if (e.target.tagName === 'VIDEO') $('[data-play]', e.target.parentElement).hidden = true; }, true);
    draw();
  });
})();

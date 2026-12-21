'use strict';
// [RECRIADO] Scoreboard: the end-of-match window look every player sees (src/game/pbHud/crossFinalSkins.css). The cards draw a
// small HTML model of each look (scoreboard.css), so the page needs no screenshots of game art.
(() => {
  const G = window.GM;
  const { $, $$, api, esc, icon, act } = G;
  const rows = (team, list) => list.map(([n, name, k, d, exp, me]) =>
    `<div class="sb-row ${team}${me ? ' me' : ''}"><span>${n}</span><span>${name}</span><span>${k}</span><span>${d}</span><span>${exp}</span></div>`).join('');
  const head = '<div class="sb-head"><span>#</span><span>ผู้เล่น</span><span>คิล</span><span>ตาย</span><span>EXP</span></div>';
  const mini = id => `<div class="sb-mini sb-${id}" aria-hidden="true">
      <div class="sb-t"><b>ผลการแข่งขัน</b><small>MATCH RESULT</small></div>
      <div class="sb-team red win"><span class="sb-name">ทีมแดง<i>ชนะ</i></span><span class="sb-tot"><small>TOTAL</small><b>50</b></span></div>
      ${head}${rows('red', [[1, '[GM] CallmeD4ddy', 34, 1, 120, true], [2, 'ชาเย็น', 5, 2, 64], [3, 'IronFalcon', 4, 4, 58]])}
      <div class="sb-team blue lose"><span class="sb-name">ทีมฟ้า<i>แพ้</i></span><span class="sb-tot"><small>TOTAL</small><b>20</b></span></div>
      ${head}${rows('blue', [[1, 'NightOwl', 8, 5, 70], [2, 'StormRider', 3, 5, 41]])}
      <div class="sb-ok">ยืนยัน</div></div>`;

  G.page('system/scoreboard', async ({ el, acts }) => {
    const data = await api('/api/settings/scoreboard');
    let selected = data.skin, saved = data.skin;
    acts.innerHTML = `<button type="button" class="btn go lg" id="scoreboardSave" disabled>${icon('check')}ใช้แบบที่เลือก</button>`;
    el.innerHTML = `<div class="showroom-selection" aria-live="polite"></div>
      <div class="sb-grid" role="radiogroup" aria-label="หน้าตาหน้าผลการแข่งขัน">
      ${data.options.map(o => `<label class="sb-option" data-skin="${esc(o.id)}">
        <input type="radio" name="scoreboard" value="${esc(o.id)}" ${o.id === selected ? 'checked' : ''}>
        ${mini(o.id)}
        <span class="showroom-caption"><b><span class="sb-letter">${esc(o.label)}</span>${esc(o.name)}</b>
          <small>${esc(o.description)}</small><span class="showroom-active">กำลังใช้งาน</span></span></label>`).join('')}</div>
      <p class="hint mt">ภาพในการ์ดเป็นตัวอย่างย่อ ตัวอักษรและไอคอนยศในเกมเป็นของจริง · บันทึกแล้วมีผลกับแมตช์ที่จบหลังจากนี้ ผู้เล่นไม่ต้องรีเฟรช</p>`;
    const nameOf = id => { const o = data.options.find(x => x.id === id); return o.label === o.name ? o.name : `${o.label} · ${o.name}`; };
    const paint = () => {
      if (!$('.sb-grid', el)) return;
      $('.showroom-selection', el).textContent = selected === saved ? `Scoreboard ที่ใช้อยู่: ${nameOf(saved)}` : `เลือก: ${nameOf(selected)} · กด “ใช้แบบที่เลือก” เพื่อบันทึก`;
      $$('[data-skin]', el).forEach(card => {
        card.classList.toggle('on', card.dataset.skin === selected);
        card.classList.toggle('saved', card.dataset.skin === saved);
      });
      $('#scoreboardSave').disabled = selected === saved;
    };
    el.onchange = e => { if (e.target.matches('input[name="scoreboard"]')) { selected = e.target.value; paint(); } };
    $('#scoreboardSave').onclick = e => {
      const requested = selected;
      act(e.target.closest('button'), () => api('/api/settings/scoreboard', { method: 'POST', body: { skin: requested } }), () => { saved = requested; }).then(paint);
    };
    paint();
  });
})();

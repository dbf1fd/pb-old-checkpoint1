'use strict';
// [RECRIADO] (owner 2026-11-26) Cumulative top-up editor: baht ladder, rewards per tier, a player lookup and the claim receipts.
(() => {
  const G = window.GM;
  const { $, $$, api, esc, icon, toast, act, itemPic, itemSearch, can, modal } = G;
  const baht = n => '฿' + Number(n).toLocaleString('en-US');
  const rewardText = r => r.kind === 'item' ? `${r.name || r.itemId} · ${r.mode === 'permanent' ? 'ถาวร' : `${r.amount} ${r.mode === 'days' ? 'วัน' : 'ชิ้น'}`}` : `${r.amount.toLocaleString()} ${r.kind === 'point' ? 'Point' : 'Cash'}`;
  const thaiDate = iso => iso ? new Date(Date.parse(iso) + 7 * 3600000).toISOString().slice(0, 16) : '';
  const isoDate = value => value ? new Date(`${value}:00+07:00`).toISOString() : '';
  G.page('shop/cumulative-topup', async ({ el, acts }) => {
    // The panel files go live as soon as they are saved, the server code only at its next restart: until then say so instead of failing.
    let saved;
    try { saved = await api('/api/cumulative-topup'); }
    catch (e) { acts.innerHTML = ''; el.innerHTML = `<div class="card dl-heading"><div><span class="tag">CUMULATIVE TOP-UP</span><h2>ยังใช้งานไม่ได้</h2><p>ระบบเติมเงินสะสมฝั่งเซิร์ฟเวอร์จะเริ่มทำงานหลังรีสตาร์ตเซิร์ฟเวอร์ครั้งถัดไป — หลังจากนั้นเข้าหน้านี้ใหม่เพื่อตั้งขั้นยอด รางวัล และเปิดกิจกรรม<br><small>(${esc(e.message || 'ไม่พบคำสั่งนี้')})</small></p></div></div>`; return; }
    let cfg = structuredClone(saved.config), selected = 0, dirty = false;
    const itemNames = new Map(cfg.tiers.flatMap(t => t.rewards.filter(r => r.kind === 'item').map(r => [r.itemId, r.name])));
    const touch = () => { dirty = true; $('[data-ct-dirty]', acts).textContent = 'มีการแก้ไขที่ยังไม่บันทึก'; };
    acts.innerHTML = `<span class="hint" data-ct-dirty>บันทึกแล้วมีผลทันที</span><button class="btn go" data-ct-save ${can('give') ? '' : 'disabled'}>${icon('check')}บันทึกและใช้ทันที</button>`;
    function field(label, name, type = 'text', extra = '') {
      const value = type === 'datetime-local' ? thaiDate(cfg[name]) : cfg[name];
      return `<label class="field"><span>${label}</span><input data-config="${name}" type="${type}" value="${esc(value)}" ${extra}></label>`;
    }
    function draw() {
      const tier = cfg.tiers[selected];
      el.innerHTML = `<div class="dl-heading card"><div><span class="tag">CUMULATIVE TOP-UP</span><h2>เติมเงินสะสม · PB MOBILE TH</h2><p>นับยอดเติมเงินที่สำเร็จแล้วของแต่ละบัญชี (รวมรายการที่ GM เพิ่มยอดให้ด้วยมือ) · ถึงขั้นไหนผู้เล่นกดรับรางวัลขั้นนั้นได้ครั้งเดียว · ไม่มี Diamond เป็นรางวัล</p></div><b>${cfg.tiers.length}<small> ขั้น</small></b></div>
        <div class="dl-settings card"><h3>กิจกรรมและช่วงนับยอด</h3><div class="dl-fields">
          ${field('ชื่อบนหน้าต่าง', 'title', 'text', 'maxlength="80" required')}${field('รหัสกิจกรรม', 'campaign', 'text', 'pattern="[a-z0-9][a-z0-9-]{0,47}" required')}
          ${field('เริ่มนับยอด (เวลาไทย; ว่าง = นับตั้งแต่เริ่มมีระบบเติมเงิน)', 'startsAt', 'datetime-local')}${field('หยุดนับยอด (เวลาไทย; ว่าง = ไม่จำกัด)', 'endsAt', 'datetime-local')}</div>
          <label class="field"><span>คำอธิบาย</span><textarea data-config="description" maxlength="400" rows="2">${esc(cfg.description)}</textarea></label>
          <div class="dl-switches"><label class="dl-toggle"><input type="checkbox" data-config="enabled" ${cfg.enabled ? 'checked' : ''}><span>เปิดกิจกรรม (ปิด = ไม่มีการ์ดในเมนูกิจกรรม)</span></label></div>
          <p class="hint">ยอดที่เติมนอกช่วงเวลาไม่ถูกนับ · หลังหยุดนับยอด ผู้เล่นยังกดรับรางวัลที่ปลดล็อกไว้ได้จนกว่าจะปิดสวิตช์ · ใช้รหัสเดิมเพื่อแก้รางวัลโดยคงประวัติการรับ · ขั้นที่มีคนรับแล้วลบหรือเปลี่ยนยอดไม่ได้ (เพิ่มขั้นใหม่ได้) ต้องเริ่มใหม่ด้วยรหัสกิจกรรมใหม่</p></div>
        <div class="dl-editor"><aside class="card dl-days"><h3>ขั้นยอดเติม</h3>${cfg.tiers.map((t, i) => `<button type="button" class="dl-day ${i === selected ? 'selected' : ''}" data-tier="${i}"><b>${String(i + 1).padStart(2, '0')}</b><span>${baht(t.amountBaht)}<small>${esc(t.label || 'ไม่มีชื่อ')} · ${t.rewards.length} รายการ</small></span></button>`).join('')}<button type="button" class="btn" data-add-tier ${cfg.tiers.length >= 20 ? 'disabled' : ''}>+ เพิ่มขั้น (สูงสุด 20)</button></aside>
        <section class="card dl-rewards"><div class="row"><h3 class="grow">ขั้นที่ ${selected + 1}</h3><button type="button" class="btn sm" data-remove-tier ${cfg.tiers.length === 1 ? 'disabled' : ''}>ลบขั้นนี้</button></div>
          <div class="dl-fields"><label class="field"><span>ยอดเติมสะสมที่ต้องถึง (บาท)</span><input data-tier-amount type="number" min="1" max="10000000" step="1" value="${tier.amountBaht}"></label><label class="field"><span>ชื่อขั้น (ไม่บังคับ เช่น รางวัลใหญ่)</span><input data-tier-label maxlength="60" value="${esc(tier.label)}"></label></div>
          <div class="dl-reward-list">${tier.rewards.map((r, i) => `<div class="dl-reward" data-reward="${i}">${r.kind === 'item' ? itemPic(r.itemId, Math.floor(r.itemId / 100000)) : `<strong class="dl-money">${r.kind === 'cash' ? 'C' : 'P'}</strong>`}<div class="grow"><b>${esc(r.kind === 'item' ? itemNames.get(r.itemId) || r.name || r.itemId : r.kind === 'cash' ? 'Cash' : 'Point')}</b>${r.kind === 'item' ? `<small>รหัส ${r.itemId}</small>` : ''}</div>
            ${r.kind === 'item' ? `<select data-reward-mode="${i}">${[['days', 'วัน'], ['units', 'ชิ้น'], ['permanent', 'ถาวร']].map(([k, v]) => `<option value="${k}" ${r.mode === k ? 'selected' : ''}>${v}</option>`).join('')}</select>` : ''}<input aria-label="จำนวนรางวัล ${i + 1}" data-reward-amount="${i}" type="number" min="1" max="1000000" value="${r.amount}" ${r.mode === 'permanent' ? 'disabled' : ''}><button type="button" class="btn sm" data-remove-reward="${i}">ลบ</button></div>`).join('')}</div>
          <div class="row"><button type="button" class="btn" data-money="point" ${tier.rewards.length >= 8 ? 'disabled' : ''}>+ Point</button><button type="button" class="btn" data-money="cash" ${tier.rewards.length >= 8 ? 'disabled' : ''}>+ Cash</button></div>
          <h4>เพิ่มไอเทม / คูปอง / อุปกรณ์</h4><div data-ct-items></div><p class="hint">สูงสุด 8 รายการต่อขั้น · ของแบบวันเริ่มนับเวลาตอนผู้เล่นกดรับ · คูปองคลาส 17 ให้เป็นชิ้น · ผู้เล่นได้ครบทุกรายการของขั้นที่รับ</p>
          <div class="dl-summary"><b>ผู้เล่นจะได้รับเมื่อยอดสะสมถึง ${baht(tier.amountBaht)}:</b> ${tier.rewards.map(r => esc(rewardText({ ...r, name: itemNames.get(r.itemId) || r.name }))).join(' + ') || 'ยังไม่มีรางวัล'}</div></section></div>
        <section class="card dl-preview"><h3>ตรวจยอดของผู้เล่น</h3><p>ดูยอดสะสมที่ระบบนับให้ และขั้นที่รับไปแล้ว ใช้ตอบผู้เล่นที่ถามว่าทำไมยังรับรางวัลไม่ได้</p><div class="row"><label class="field grow"><span>รหัสผู้เล่น (UID)</span><input data-ct-player inputmode="numeric" pattern="[0-9]+" placeholder="เช่น 16"></label><button type="button" class="btn" data-ct-check>${icon('eye')}ตรวจยอด</button></div><div data-ct-result></div></section>
        <section class="card dl-history"><div class="row"><h3 class="grow">ประวัติการรับล่าสุด</h3><button class="btn sm" type="button" data-history>โหลดประวัติ</button></div><div data-ct-history></div></section>`;
      $$('[data-config]', el).forEach(input => { input.onchange = () => { const key = input.dataset.config; cfg[key] = input.type === 'checkbox' ? input.checked : input.type === 'datetime-local' ? isoDate(input.value) : input.value; touch(); }; });
      $('[data-tier-label]', el).oninput = e => { tier.label = e.target.value; touch(); };
      $('[data-tier-amount]', el).onchange = e => {
        tier.amountBaht = Math.max(1, Math.floor(Number(e.target.value) || 1));
        cfg.tiers.sort((a, b) => a.amountBaht - b.amountBaht); selected = cfg.tiers.indexOf(tier); touch(); draw();
      };
      $$('[data-tier]', el).forEach(b => b.onclick = () => { selected = Number(b.dataset.tier); draw(); });
      $('[data-add-tier]', el).onclick = () => {
        const last = cfg.tiers[cfg.tiers.length - 1].amountBaht;
        cfg.tiers.push({ label: '', amountBaht: last + (last >= 1000 ? 1000 : 100), rewards: [{ kind: 'point', amount: 1000 }] }); selected = cfg.tiers.length - 1; touch(); draw();
      };
      $('[data-remove-tier]', el).onclick = async () => { if (cfg.tiers.length > 1 && await modal({ title: `ลบขั้น ${baht(tier.amountBaht)}?`, body: 'ยังไม่มีผลจนกดบันทึก (ถ้ามีผู้เล่นรับขั้นนี้ไปแล้ว ระบบจะไม่ให้บันทึก)', ok: 'ลบขั้นนี้', danger: true })) { cfg.tiers.splice(selected, 1); selected = Math.max(0, selected - 1); touch(); draw(); } };
      $$('[data-money]', el).forEach(b => b.onclick = () => { if (tier.rewards.length < 8) { tier.rewards.push({ kind: b.dataset.money, amount: b.dataset.money === 'cash' ? 100 : 1000 }); touch(); draw(); } });
      $$('[data-reward-amount]', el).forEach(input => input.onchange = () => { tier.rewards[Number(input.dataset.rewardAmount)].amount = Number(input.value); touch(); });
      $$('[data-reward-mode]', el).forEach(input => input.onchange = () => { const r = tier.rewards[Number(input.dataset.rewardMode)]; r.mode = input.value; if (r.mode === 'permanent') r.amount = 1; touch(); draw(); });
      $$('[data-remove-reward]', el).forEach(b => b.onclick = () => { tier.rewards.splice(Number(b.dataset.removeReward), 1); touch(); draw(); });
      itemSearch($('[data-ct-items]', el), item => { if (tier.rewards.length >= 8) { toast('เพิ่มได้สูงสุด 8 รายการ', true); return; } itemNames.set(item.id, item.name); tier.rewards.push({ kind: 'item', itemId: item.id, mode: item.cls === 17 || item.consume === 1 ? 'units' : 'days', amount: 1 }); touch(); draw(); }, { variants: true });
      $('[data-ct-check]', el).onclick = e => act(e.currentTarget, async () => {
        const pid = $('[data-ct-player]', el).value.trim(); if (!/^\d{1,18}$/.test(pid)) { toast('ใส่รหัสผู้เล่น (UID) ก่อน', true); return; }
        const s = await api(`/api/cumulative-topup/player/${pid}`);
        $('[data-ct-result]', el).innerHTML = `<p><b>ยอดสะสมที่นับได้ ${baht(s.totalSatang / 100)}</b> · สถานะกิจกรรม: ${{ off: 'ปิดอยู่', upcoming: 'ยังไม่ถึงช่วงนับยอด', live: 'กำลังนับยอด', ended: 'หยุดนับยอดแล้ว' }[s.phase]}</p><div class="table-wrap"><table><thead><tr><th>ขั้น</th><th>ยอดถึงแล้ว</th><th>รับแล้ว</th></tr></thead><tbody>${s.tiers.map(t => `<tr><td>${baht(t.amountBaht)}</td><td>${t.reached ? 'ถึงแล้ว' : 'ยังไม่ถึง'}</td><td>${t.claimed ? 'รับแล้ว' : t.reached ? 'ยังไม่รับ' : '-'}</td></tr>`).join('')}</tbody></table></div>`;
      });
      $('[data-history]', el).onclick = e => act(e.currentTarget, async () => {
        const pid = $('[data-ct-player]', el).value.trim(), result = await api('/api/cumulative-topup/history' + (pid ? '?owner=' + encodeURIComponent(pid) : ''));
        $('[data-ct-history]', el).innerHTML = result.rows.length ? `<div class="table-wrap"><table><thead><tr><th>ผู้เล่น</th><th>ขั้น</th><th>รหัสกิจกรรม</th><th>รางวัลที่รับจริง</th><th>เวลา</th></tr></thead><tbody>${result.rows.map(r => `<tr><td>${esc(r.nickname)} <small>#${esc(r.owner_id)}</small></td><td>${baht(r.amount_baht)}</td><td>${esc(r.campaign)}</td><td>${r.rewards.map(x => esc(rewardText(x))).join(' + ')}</td><td>${esc(thaiDate(r.claimed_at).replace('T', ' '))}</td></tr>`).join('')}</tbody></table></div>` : '<p class="hint">ยังไม่มีประวัติการรับรางวัล</p>';
      });
    }
    $('[data-ct-save]', acts).onclick = async e => {
      const clean = structuredClone(cfg); for (const t of clean.tiers) for (const r of t.rewards) delete r.name;
      await act(e.currentTarget, async () => {
        toast((await api('/api/cumulative-topup', { method: 'POST', body: { config: clean, revision: saved.revision } })).message);
        saved = await api('/api/cumulative-topup'); cfg = structuredClone(saved.config); selected = Math.min(selected, cfg.tiers.length - 1); dirty = false; $('[data-ct-dirty]', acts).textContent = 'บันทึกแล้ว · ใช้ในเกมทันที'; draw();
      });
    };
    draw();
  });
})();

// [RECRIADO] Owner-managed nickname effects. Preview uses the exact same CSS builder as the game.
import * as effects from './name-color-effects.js';
const { nameColorStyleCss, nameColorClassId } = effects;
const G = window.GM;
const { $, $$, api, esc, icon, act, toast, itemPic, itemSearch, can } = G;
const PATTERNS = { wave: 'สีวิ่ง · แบบเดิม', reverse: 'สีวิ่งย้อนกลับ', bounce: 'วิ่งไป–กลับ', fade: 'เฟดสลับสี', pulse: 'สว่าง–หรี่', blink: 'กระพริบ', shimmer: 'คลื่นสีแบบกว้าง', static: 'สีคงที่' };

G.page('system/name-colors', async ({ el, acts }) => {
  let data = await api('/api/settings/name-colors');
  const itemNames = new Map((data.roleItemDetails || []).map(item => [item.id, item.name]));
  let categories = structuredClone(data.categories), categoriesOpen = false;
  let draft = structuredClone(data.items[0] || { id: 'color-new', name: '', roleId: '', enabled: true,
    colors: ['#ff2a1f', '#ffb347', '#ff2a1f'], pattern: 'wave', periodPx: 160, durationMs: 2500, preview: '', categoryId: data.categories[1]?.id || 'all', roleItems: [] });
  let example = 'PBMobile_TH';
  acts.innerHTML = `<button type="button" class="btn" data-nc-sync>${icon('sync')}ดึงชื่อยศจาก Discord ตอนนี้</button><button type="button" class="btn go" data-nc-new>${icon('plus')}เพิ่มสีชื่อ</button>`;
  // [RECRIADO] owner 2026-11-15: a color can be automatic for the first N places of the all-time top-up board (no Discord role)
  const AUTO = 'auto-topup', autoMax = data.autoTopupMax || 100;
  const roleName = item => data.roles.find(r => r.id === (item.displayRoleId || item.roleId))?.name || item.name || (item.autoTopupTop ? 'ท็อปเติมเงิน' : 'เลือกยศ Discord');
  const css = document.createElement('style'); el.appendChild(css);
  const updatePreview = () => {
    const safeId = /^[a-z][a-z0-9-]{0,47}$/.test(draft.id) ? draft.id : 'preview';
    const style = { ...draft, id: safeId };
    const previews = data.patterns.map(pattern => ({ ...style, id: `preview-${pattern}`, pattern }));
    css.textContent = [style, ...previews].map(nameColorStyleCss).join('\n');
    const live = $('[data-nc-live]', el); if (live) { live.className = nameColorClassId(safeId); live.textContent = example; }
    const heading = $('[data-nc-heading]', el); if (heading) heading.textContent = roleName(draft);
    $$('[data-nc-pattern]', el).forEach(card => {
      card.classList.toggle('selected', card.dataset.ncPattern === draft.pattern);
      const text = card.querySelector('b'); text.className = nameColorClassId(`preview-${card.dataset.ncPattern}`); text.textContent = example;
    });
  };
  function draw() {
    const initialQuery = $('[data-nc-loan-search] [data-q]', el)?.value || '';
    const initialClass = $('[data-nc-loan-search] [data-c]', el)?.value || '0';
    const auto = !!draft.autoTopupTop;
    el.innerHTML = `<p class="hint">ชื่อในการ์ดใช้ชื่อยศจาก Discord (สีอัตโนมัติจากท็อปเติมเงินใช้ชื่อที่ตั้งเอง) · ดึงครั้งเดียวตอนเปิดเซิร์ฟเวอร์ หรือกดปุ่มด้านบน · ผู้เล่นที่เปิดเกมอยู่รับข้อมูลใหม่ภายในรอบอัปเดตไม่เกิน 1 นาที</p>
      <p class="hint">ดึงชื่อยศล่าสุด: ${data.rolesUpdatedAt ? esc(new Date(data.rolesUpdatedAt).toLocaleString('th-TH')) : 'ยังไม่เคยดึง'}</p>
      <details class="card gm-nc-categories" ${categoriesOpen ? 'open' : ''}><summary>จัดการหัวข้อและหมวดหมู่สีชื่อ</summary><form data-nc-categories-form>
      <p class="hint">เปลี่ยนชื่อ เพิ่ม ลบ หรือเรียงหมวดได้ · หมวดแรกแสดงทุกสีเสมอ · ย้ายสีชื่อออกก่อนลบหมวดที่มีรายการ</p>
      ${categories.map((c, i) => `<div class="gm-nc-category-row"><input aria-label="ชื่อหมวด ${esc(c.id)}" data-nc-category-name="${i}" value="${esc(c.name)}" maxlength="30" required><button type="button" class="btn sm" data-nc-category-up="${i}" ${i <= 1 ? 'disabled' : ''} aria-label="เลื่อนหมวดขึ้น">↑</button><button type="button" class="btn sm" data-nc-category-down="${i}" ${i === 0 || i === categories.length - 1 ? 'disabled' : ''} aria-label="เลื่อนหมวดลง">↓</button><button type="button" class="btn sm" data-nc-category-delete="${i}" ${i === 0 || data.items.some(s => s.categoryId === c.id) ? 'disabled' : ''}>ลบ</button></div>`).join('')}
      <div class="row"><button type="button" class="btn" data-nc-category-add ${categories.length >= 16 ? 'disabled' : ''}>+ เพิ่มหมวด</button><button type="submit" class="btn go">บันทึกหมวดหมู่</button></div></form></details>
      <div class="gm-nc-layout"><aside class="card gm-nc-list">${data.items.map(s => `<button type="button" class="btn ${s.id === draft.id ? 'on' : ''}" data-nc-pick="${esc(s.id)}"><span>${esc(roleName(s))}</span><small>${s.enabled ? 'เปิด' : 'ปิด'}${s.autoTopupTop ? ` · อัตโนมัติท็อป ${s.autoTopupTop}` : ''} · ${esc(s.id)}</small></button>`).join('')}</aside>
      <form class="card gm-nc-editor"><h3 data-nc-heading></h3><div class="gm-nc-fields">
      <label class="field"><span>รหัสสีชื่อ</span><input name="id" pattern="[a-z][a-z0-9-]{0,47}" maxlength="48" value="${esc(draft.id)}" ${data.items.some(s => s.id === draft.id) ? 'readonly' : ''} required></label>
      <label class="field"><span>ยศที่ใช้ตรวจสิทธิ์</span><select name="roleId" required><option value="">เลือกยศ</option>${data.autoTopupSupported ? `<option value="${AUTO}" ${auto ? 'selected' : ''}>อัตโนมัติ: ท็อปเติมเงิน (ไม่ใช้ Discord)</option>` : ''}${data.roles.map(r => `<option value="${r.id}" ${!auto && r.id === draft.roleId ? 'selected' : ''}>${esc(r.name)}</option>`).join('')}</select></label>
      ${auto ? `<label class="field"><span>จำนวนอันดับท็อปเติมเงิน</span><input name="autoTopupTop" type="number" min="1" max="${autoMax}" step="1" value="${draft.autoTopupTop}" required><small class="hint">นับยอดเติมสะสมตลอด ลำดับเดียวกับกระดานอันดับเติมเงินในเกม · หลุดอันดับแล้วใช้ไม่ได้เอง · ผู้เล่นกดใช้เองในกระเป๋า</small></label>
      <label class="field"><span>ชื่อสีที่แสดงในเกม</span><input name="autoName" maxlength="100" value="${esc(draft.name)}" required></label>
      <label class="field"><span>ยศ Discord ที่ให้อัตโนมัติ</span><select name="autoDiscordRoleId"><option value="">ไม่ให้ยศ</option>${data.roles.map(r => `<option value="${r.id}" ${r.id === draft.autoDiscordRoleId ? 'selected' : ''}>${esc(r.name)}</option>`).join('')}</select><small class="hint">ใส่ให้คนที่ติดอันดับและผูก Discord ไว้ ถอดออกเมื่อหลุดอันดับ (ตรวจทุก 2 นาที) · ใช้ยศเฉพาะของสีนี้เท่านั้น ยศนี้ไม่ให้สิทธิ์ใช้สี</small></label>` : ''}
      ${data.displayRoleSupported && !auto ? `<label class="field"><span>ยศที่แสดงชื่อในเกม</span><select name="displayRoleId"><option value="">ใช้ชื่อยศที่ตรวจสิทธิ์</option>${data.roles.map(r => `<option value="${r.id}" ${r.id === draft.displayRoleId ? 'selected' : ''}>${esc(r.name)}</option>`).join('')}</select><small class="hint">ใช้กับชื่อสีและป้ายใต้ไอเทม · สิทธิ์รับของยังตรวจจากยศด้านบน</small></label>` : ''}
      <label class="field"><span>หมวดหมู่</span><select name="categoryId">${data.categories.map(c => `<option value="${c.id}" ${c.id === draft.categoryId ? 'selected' : ''}>${esc(c.name)}${c.id === 'all' ? ' · แสดงเฉพาะหมวดรวม' : ''}</option>`).join('')}</select></label>
      <label class="field"><span>สถานะ</span><select name="enabled"><option value="1" ${draft.enabled ? 'selected' : ''}>เปิดใช้งาน</option><option value="0" ${!draft.enabled ? 'selected' : ''}>ปิดใช้งาน</option></select></label>
      <label class="field"><span>ชื่อสำหรับทดลอง</span><input name="example" value="${esc(example)}" maxlength="30"></label>
      <label class="field"><span>ระยะเวลาต่อรอบ (วินาที)</span><input name="seconds" type="number" min="1" max="20" step="0.1" value="${draft.durationMs / 1000}" required></label>
      <label class="field"><span>ความกว้างลาย (พิกเซล)</span><input name="periodPx" type="number" min="40" max="800" step="1" value="${draft.periodPx}" required></label></div>
      ${auto ? '<section class="gm-nc-loans"><h3>ไอเทมที่ใช้ได้ขณะมียศนี้</h3><p class="hint">สีอัตโนมัติจากท็อปเติมเงินยังไม่รองรับไอเทมตามยศ</p></section>' : effects.isRoleEquipment ? `<section class="gm-nc-loans"><h3>ไอเทมที่ใช้ได้ขณะมียศนี้</h3>
      <p class="hint">เลือกอาวุธ ตัวละคร หรืออุปกรณ์ได้สูงสุด 32 รายการ · ถอดยศแล้วคืนเฉพาะของจากยศ ของที่ผู้เล่นซื้อเองยังอยู่ · ไม่ต้องเลือกใช้สีชื่อก่อน</p>
      <div data-nc-loans>${(draft.roleItems || []).length ? draft.roleItems.map(id => `<div class="gm-nc-loan">${itemPic(id, Math.floor(id / 100000))}<div><b>${esc(itemNames.get(id) || `ไอเทม ${id}`)}</b><small>${id} · ใช้ได้ขณะมียศ</small></div><button type="button" class="btn sm" data-nc-loan-remove="${id}" ${can('give') ? '' : 'disabled'}>นำออก</button></div>`).join('') : '<p class="hint">ยังไม่ได้ผูกไอเทมกับยศนี้</p>'}</div>
      ${can('give') ? '<div data-nc-loan-search></div>' : '<p class="hint">ต้องมีสิทธิ์แจกของจึงจะเพิ่มหรือนำไอเทมออกได้</p>'}</section>` : ''}
      <div class="gm-nc-swatches">${draft.colors.map((c, i) => `<label><input type="color" value="${c}" data-nc-color="${i}"><span>${c}</span></label>`).join('')}<button type="button" class="btn sm" data-nc-add ${draft.colors.length >= 12 ? 'disabled' : ''}>+ สี</button><button type="button" class="btn sm" data-nc-remove ${draft.colors.length <= 1 ? 'disabled' : ''}>− สีท้าย</button></div>
      <div class="gm-nc-patterns">${data.patterns.map(p => `<button type="button" data-nc-pattern="${p}" class="gm-nc-pattern"><b></b><span>${PATTERNS[p]}</span></button>`).join('')}</div>
      <div class="gm-nc-preview"><strong data-nc-live></strong></div>
      <div class="row"><button type="submit" class="btn go lg">${icon('check')}บันทึกและใช้ทันที</button></div>
      <p class="hint">ผู้เล่นเห็นชื่อจริงเคลื่อนไหวในการ์ด แถวละ 3 ช่อง · ${auto ? `มีสิทธิ์เมื่อติดอันดับ 1–${draft.autoTopupTop} ของกระดานเติมเงิน (สะสมตลอด) · ไม่ใส่ให้เอง ผู้เล่นกดใช้ในกระเป๋า > สีชื่อ` : 'มีสิทธิ์เมื่อบัญชีเกมผูกกับ Discord และมียศที่เลือก'}</p></form></div>`;
    el.appendChild(css); updatePreview();
    const search = $('[data-nc-loan-search]', el);
    if (search) itemSearch(search, item => {
      draft.roleItems ??= [];
      if (draft.roleItems.includes(item.id)) { toast('มีไอเทมนี้แล้ว', true); return; }
      if (draft.roleItems.length >= 32) { toast('เพิ่มได้สูงสุด 32 รายการ', true); return; }
      draft.roleItems.push(item.id); itemNames.set(item.id, item.name); draw();
    }, { accept: item => effects.isRoleEquipment(item.id) && !(draft.roleItems || []).includes(item.id), initialQuery, initialClass,
      emptyText: 'ไม่เหลือไอเทมที่ยังไม่ได้เพิ่มสำหรับคำค้นนี้' });
    $('.gm-nc-categories', el).ontoggle = e => { categoriesOpen = e.currentTarget.open; };
    const categoryForm = $('[data-nc-categories-form]', el);
    categoryForm.oninput = e => { if (e.target.dataset.ncCategoryName !== undefined) categories[Number(e.target.dataset.ncCategoryName)].name = e.target.value; };
    categoryForm.onsubmit = async e => {
      e.preventDefault();
      await act($('button[type=submit]', categoryForm), () => api('/api/settings/name-colors/categories', { method: 'POST', body: { categories, revision: data.revision } }), async () => {
        data = await api('/api/settings/name-colors'); categories = structuredClone(data.categories);
        if (!data.categories.some(c => c.id === draft.categoryId)) draft.categoryId = 'all';
        draw();
      });
    };
    const form = $('.gm-nc-editor', el);
    form.oninput = e => {
      const t = e.target;
      if (t.dataset.ncColor !== undefined) { draft.colors[Number(t.dataset.ncColor)] = t.value; t.nextElementSibling.textContent = t.value; }
      else if (t.name === 'id') draft.id = t.value;
      else if (t.name === 'roleId') {
        if (t.value === AUTO) { // automatic: no Discord role, no role items, a name of its own (kept from the old role name)
          draft.roleId = ''; draft.autoTopupTop ||= 3; delete draft.displayRoleId; draft.roleItems = [];
          if (!draft.name) draft.name = 'ท็อปเติมเงิน';
          draw(); return;
        }
        const wasAuto = !!draft.autoTopupTop;
        delete draft.autoTopupTop; delete draft.autoDiscordRoleId; draft.roleId = t.value; draft.name = roleName(draft);
        if (wasAuto) { draw(); return; }
      }
      else if (t.name === 'autoTopupTop') draft.autoTopupTop = Math.max(1, Math.min(autoMax, Math.round(Number(t.value)) || 1));
      else if (t.name === 'autoName') draft.name = t.value;
      else if (t.name === 'autoDiscordRoleId') { if (t.value) draft.autoDiscordRoleId = t.value; else delete draft.autoDiscordRoleId; }
      else if (t.name === 'displayRoleId') { if (t.value) draft.displayRoleId = t.value; else delete draft.displayRoleId; draft.name = roleName(draft); }
      else if (t.name === 'enabled') draft.enabled = t.value === '1';
      else if (t.name === 'categoryId') draft.categoryId = t.value;
      else if (t.name === 'example') example = t.value;
      else if (t.name === 'seconds') draft.durationMs = Math.max(1000, Math.min(20000, Number(t.value) * 1000 || 2500));
      else if (t.name === 'periodPx') draft.periodPx = Math.max(40, Math.min(800, Number(t.value) || 160));
      updatePreview();
    };
    form.onsubmit = async e => {
      e.preventDefault(); draft.name = roleName(draft); draft.preview = '';
      await act($('button[type=submit]', form), () => api('/api/settings/name-colors', { method: 'POST', body: { item: draft, revision: data.revision } }), async () => {
        data = await api('/api/settings/name-colors'); draft = structuredClone(data.items.find(s => s.id === draft.id)); draw();
      });
    };
  }
  el.onclick = e => {
    const t = e.target.closest('button'); if (!t) return;
    if (t.disabled) return;
    if (t.dataset.ncLoanRemove && can('give')) { draft.roleItems = (draft.roleItems || []).filter(id => id !== Number(t.dataset.ncLoanRemove)); draw(); }
    if (t.hasAttribute('data-nc-category-add')) { categories.push({ id: `category-${Date.now().toString(36)}`, name: 'หมวดใหม่' }); categoriesOpen = true; draw(); }
    if (t.dataset.ncCategoryDelete !== undefined) { categories.splice(Number(t.dataset.ncCategoryDelete), 1); draw(); }
    if (t.dataset.ncCategoryUp !== undefined || t.dataset.ncCategoryDown !== undefined) {
      const up = t.dataset.ncCategoryUp !== undefined, i = Number(up ? t.dataset.ncCategoryUp : t.dataset.ncCategoryDown), j = i + (up ? -1 : 1);
      if (i > 0 && j > 0 && j < categories.length) { [categories[i], categories[j]] = [categories[j], categories[i]]; draw(); }
    }
    if (t.dataset.ncPick) { draft = structuredClone(data.items.find(s => s.id === t.dataset.ncPick)); draw(); }
    if (t.dataset.ncPattern) { draft.pattern = t.dataset.ncPattern; updatePreview(); }
    if (t.hasAttribute('data-nc-add') && draft.colors.length < 12) { draft.colors.push(draft.colors[0]); draw(); }
    if (t.hasAttribute('data-nc-remove') && draft.colors.length > 1) { draft.colors.pop(); draw(); }
  };
  $('[data-nc-new]', acts).onclick = () => {
    draft = { id: `color-${Date.now().toString(36)}`, name: '', roleId: '', enabled: true, colors: ['#ff2a1f', '#ffb347', '#ff2a1f'], pattern: 'wave', periodPx: 160, durationMs: 2500, preview: '', categoryId: data.categories[1]?.id || 'all', roleItems: [] }; draw();
  };
  $('[data-nc-sync]', acts).onclick = e => act(e.currentTarget, () => api('/api/settings/name-colors/refresh-roles', { method: 'POST', body: {} }), async () => { data = await api('/api/settings/name-colors'); draw(); });
  draw();
});

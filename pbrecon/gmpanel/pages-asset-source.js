'use strict';
// [RECRIADO] (2026-11-08) Where players load /assets/ from: this machine, Cloudflare R2, or a mix (game-server/src/shared/assetSource.ts).
// Saving never touches a match or a connection: the page reads the setting when it loads, so it applies to the next page load.
(() => {
  const { $, $$, api, esc, icon, card, act } = window.GM;
  const MODES = [
    { id: 'local', name: 'จากเครื่องนี้อย่างเดียว', description: 'ผู้เล่นโหลดไฟล์จากเซิร์ฟเวอร์เหมือนเดิม (ค่าเริ่มต้น และเป็นทางกลับถ้า R2 มีปัญหา)' },
    { id: 'r2', name: 'จาก R2 (Cloudflare)', description: 'ผู้เล่นทุกคนโหลดไฟล์จาก R2 ถ้าเปิด “ลองจากเครื่องถ้า R2 โหลดไม่ได้” ไฟล์ที่ R2 ให้ไม่ได้จะถูกขอจากเครื่องแทน' },
    { id: 'both', name: 'ผสม', description: 'แบ่งผู้เล่นตามสัดส่วน: กลุ่มหนึ่งใช้ R2 (มีสำรองจากเครื่อง) ที่เหลือใช้เครื่องนี้ ใช้ทดลองทีละน้อยและแบ่งภาระ' },
  ];
  const bytes = (n) => n >= 2 ** 30 ? `${(n / 2 ** 30).toFixed(2)} GiB` : n >= 2 ** 20 ? `${(n / 2 ** 20).toFixed(1)} MiB` : `${Math.round(n / 1024)} KiB`;
  const when = (iso) => iso ? new Date(iso).toLocaleString('th-TH') : '—';

  window.GM.page('system/asset-source', async ({ el, acts }) => {
    let data = await api('/api/settings/asset-source');
    let saved = data.policy, busy = false;
    let mode = saved.mode;
    acts.innerHTML = `<button type="button" class="btn go lg" id="assetSave" disabled>${icon('check')}บันทึกแหล่งโหลด</button>`;
    el.innerHTML = `<div class="showroom-selection" id="assetStatus" role="status" aria-live="polite"></div>` +
      card({ title: 'ผู้เล่นโหลดไฟล์เกม (assets) จากที่ไหน', ico: 'online', tone: 't-teal', body:
        `<div role="radiogroup" aria-label="แหล่งโหลด assets">${MODES.map((o) =>
          `<label class="setting"><span class="grow"><b>${esc(o.name)}</b><small>${esc(o.description)}</small></span>
          <input type="radio" name="assetMode" value="${o.id}" ${o.id === mode ? 'checked' : ''}></label>`).join('')}</div>` }) +
      card({ title: 'ที่อยู่ R2 และตัวเลือก', ico: 'gear', body:
        `<label class="field"><span>ที่อยู่ไฟล์บน R2</span>
          <input id="assetBase" type="url" value="${esc(saved.r2Base)}" placeholder="https://assets.shootingpoint.xyz" maxlength="200" autocomplete="off" spellcheck="false">
          <small>ต้องเป็น https://ชื่อโดเมน เท่านั้น ไม่มีเส้นทางต่อท้าย และห้ามใช้โดเมนเก่าที่เลิกใช้แล้ว</small></label>
         <label class="field mt"><span>สัดส่วนผู้เล่นที่ใช้ R2 (โหมดผสม) — %</span>
          <input id="assetPercent" type="number" min="0" max="100" step="1" value="${esc(String(saved.percentR2))}"><small>แต่ละเครื่องอยู่กลุ่มเดิมเสมอ เปลี่ยนตัวเลขแล้วคนที่เข้ากลุ่มจะเพิ่มหรือลดตามนั้น</small></label>
         <label class="setting mt"><span class="grow"><b>ลองจากเครื่องถ้า R2 โหลดไม่ได้</b><small>ไฟล์ที่ R2 ให้ไม่ได้ (ต่อไม่ติด ช้าเกินไป ไม่พบ) จะถูกขอจากเครื่องนี้แทน และถ้าพลาดซ้ำๆ หน้านั้นจะกลับไปใช้เครื่องนี้ทั้งหมด</small></span>
          <input id="assetFailover" type="checkbox" ${saved.failover ? 'checked' : ''}></label>
         <label class="field mt"><span>ไฟล์ที่ส่งไป R2</span>
          <select id="assetKinds"><option value="all">ทุกไฟล์ใน assets</option><option value="heavy">เฉพาะไฟล์ใหญ่ (โมเดล รูป เสียง) — json และไฟล์เล็กยังโหลดจากเครื่อง</option></select></label>` }) +
      card({ title: 'ตรวจ R2', ico: 'check', body:
        `<div class="row"><button type="button" class="btn" id="assetTest">${icon('online')}ทดสอบ R2</button>
          <button type="button" class="btn" id="assetSync">${icon('refresh')}ตรวจว่าไฟล์ในเครื่องตรงกับ R2 ไหม</button></div>
         <div id="assetInfo" class="mt"></div><div id="assetTestOut" class="mt"></div><div id="assetSyncOut" class="mt"></div>` }) +
      `<p class="hint mt">บันทึกแล้วใช้กับการเปิดหน้าเกมครั้งถัดไป หน้าที่เปิดอยู่ใช้ค่าเดิมจนกว่าจะรีโหลด · แมตช์และการเชื่อมต่อเกมไม่ถูกแตะ</p>
       <p class="hint">ต้องกด “ทดสอบ R2” ให้ผ่านก่อนจึงบันทึกโหมด R2 หรือผสมได้ (ผลทดสอบใช้ได้ 24 ชั่วโมง) ส่วน “จากเครื่อง” บันทึกได้เสมอ เป็นทางกลับทันที</p>
       <p class="hint">เซิร์ฟเวอร์เกมอ่านไฟล์จากเครื่องนี้เสมอ ถ้าแก้ไฟล์ในเครื่อง ต้องอัปขึ้น R2 ด้วย (scripts/r2-sync.mjs) ไม่งั้นผู้เล่นที่ใช้ R2 จะได้ไฟล์เก่า</p>
       <p class="hint">คนที่เล่นผ่านแอป Android ใช้โหมด “จากเครื่อง” เสมอ (แอปเก็บไฟล์ในเครื่องผู้เล่นเอง)</p>`;

    const base = $('#assetBase', el), percent = $('#assetPercent', el), failover = $('#assetFailover', el), kinds = $('#assetKinds', el);
    kinds.value = saved.kinds;
    const form = () => ({ mode, r2Base: base.value.trim(), percentR2: Number(percent.value), failover: failover.checked, kinds: kinds.value });
    const same = () => { const f = form(); return f.mode === saved.mode && f.r2Base === saved.r2Base && f.percentR2 === saved.percentR2 && f.failover === saved.failover && f.kinds === saved.kinds; };
    const name = (m) => MODES.find((o) => o.id === m)?.name || m;
    const info = () => {
      const s = data.sync, t = data.lastTest;
      $('#assetInfo', el).innerHTML =
        `<p class="hint">${s ? `ไฟล์ที่อัปขึ้น R2 ล่าสุด: ${esc(String(s.files))} ไฟล์ · ${bytes(s.stored)} · เมื่อ ${esc(when(s.syncedAt))} · bucket ${esc(s.bucket || '—')}` : 'ยังไม่เคยอัปไฟล์ขึ้น R2 (ยังไม่มีรายการอัป)'}</p>` +
        `<p class="hint">${t ? `ทดสอบ R2 ล่าสุด: ${t.ok ? 'ผ่าน' : 'ไม่ผ่าน'} · ${esc(t.base)} · ${esc(when(t.at))}${t.ok && !t.fresh ? ' (เกิน 24 ชั่วโมง ต้องทดสอบใหม่)' : ''}` : 'ยังไม่เคยทดสอบ R2'}</p>` +
        (data.siteOrigin ? '' : '<p class="hint">ยังไม่พบที่อยู่เว็บเกม (https) ใน PB_WEB_ORIGINS จึงยังตรวจ CORS ไม่ได้</p>');
    };
    const paint = () => {
      const f = form();
      $('#assetStatus', el).textContent = same() ? `ค่าที่บันทึก: ${name(saved.mode)}${saved.mode === 'both' ? ` · R2 ${saved.percentR2}%` : ''}` : `เลือก: ${name(f.mode)} · ยังไม่บันทึก`;
      $('#assetSave', acts).disabled = busy || same();
      $$('input,select', el).forEach((x) => { x.disabled = busy; });
      percent.disabled = busy || mode !== 'both';
      info();
    };
    el.onchange = (event) => { if (event.target.matches('input[name="assetMode"]')) mode = event.target.value; paint(); };
    el.oninput = paint;

    $('#assetSave', acts).onclick = async (event) => {
      busy = true; paint();
      await act(event.currentTarget, () => api('/api/settings/asset-source', { method: 'POST', body: form() }), (result) => { saved = result.policy; data = { ...data, ...result }; mode = saved.mode; });
      busy = false; paint();
    };
    $('#assetTest', el).onclick = async (event) => {
      busy = true; paint(); $('#assetTestOut', el).textContent = 'กำลังทดสอบ… (ดึงไฟล์ตัวอย่างหลายชนิดจาก R2 มาเทียบกับที่อัปไว้)';
      const result = await act(event.currentTarget, () => api('/api/settings/asset-source/test', { method: 'POST', body: { r2Base: base.value.trim() } }), null);
      if (result) {
        $('#assetTestOut', el).innerHTML = `<p><b>${result.ok ? 'ผ่าน' : 'ไม่ผ่าน'}</b> · ${result.passed}/${result.tested} ไฟล์ถูกต้อง${result.origin ? ` · CORS ${result.corsOk ? 'ผ่าน' : 'ไม่ผ่าน'} (ส่งแบบเว็บ ${esc(result.origin)})` : ' · ไม่ได้ตรวจ CORS'}</p>
          <div class="tbl"><table><thead><tr><th>ไฟล์</th><th>ผล</th><th>เวลา</th></tr></thead><tbody>${result.results.map((r) =>
            `<tr><td>${esc(r.path)}</td><td>${r.ok ? 'ผ่าน' : esc(r.problem || `HTTP ${r.status}`)}</td><td>${r.ms} ms</td></tr>`).join('')}</tbody></table></div>`;
        data = await api('/api/settings/asset-source');
      } else $('#assetTestOut', el).textContent = '';
      busy = false; paint();
    };
    $('#assetSync', el).onclick = async (event) => {
      $('#assetSyncOut', el).textContent = 'กำลังตรวจไฟล์ในเครื่อง…';
      const r = await act(event.currentTarget, () => api('/api/settings/asset-source/sync'), null);
      if (!r) { $('#assetSyncOut', el).textContent = ''; return; }
      const ex = (label, list) => list.length ? `<p class="hint">${label}: ${list.map(esc).join(', ')}${list.length < 8 ? '' : ' …'}</p>` : '';
      $('#assetSyncOut', el).innerHTML = `<p><b>${r.added + r.changed + r.removed === 0 && r.uploaded ? 'ตรงกัน' : 'ยังไม่ตรงกัน'}</b> · ไฟล์ในเครื่อง ${r.total} · อัปแล้ว ${r.uploaded} · ใหม่ยังไม่อัป ${r.added} · แก้แล้วยังไม่อัป ${r.changed} · ลบแล้วยังอยู่บน R2 ${r.removed} (ตรวจใน ${r.ms} ms · ตรวจเฉพาะขนาดกับเวลาแก้)</p>` +
        ex('ใหม่', r.examples.added) + ex('แก้แล้ว', r.examples.changed) + ex('ลบแล้ว', r.examples.removed) +
        ((r.added || r.changed || r.removed) ? '<p class="hint">รันเครื่องมืออัป: node scripts/r2-sync.mjs sync (ถ้ามีไฟล์ถูกลบเพิ่ม --prune)</p>' : '');
    };
    paint();
  });
})();

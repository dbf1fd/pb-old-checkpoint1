'use strict';
// [RECRIADO] Box authoring shares the normal shop catalog. No automatic listing or made-up artwork.
(() => {
  const G = window.GM, { $, $$, api, esc, toast, itemPic, itemBrowser, charaHp } = G;
  const base = new URL('.', document.currentScript.src);
  const imageUrl = image => new URL(image.replace(/^\//, ''), base).href;
  G.page('shop/boxes', async ({ el, acts }) => {
    let boxes = (await api('/api/custom-boxes')).boxes, id = 0, revision = 0, dirty = false, saving = false, selectedGroup = 0;
    const packsEnabled = G.state.me.features.includes('custom-box-packs');
    const premiumEnabled = G.state.me.features.includes('premium-packs');
    let cfg = { kind: 'random', name: '', description: '', image: '', rewards: [] };
    const names = new Map(), hps = new Map();
    const prizeAt = key => { const [g,p] = key.split(':').map(Number); return cfg.rewards[g].prizes[p]; };
    // The prize picker is the one the "give items" pages use (category tabs, picture grid, one tab per sale copy of a weapon, standard
    // first), so a weapon shows once instead of once per copy. It is built once and moved back in after every redraw, which keeps the
    // category, search, tab and scroll the GM was on while adding several items.
    const pickerHost = document.createElement('div');
    let pickerReady = false;
    const pickItem = item => {
      if ([18,28].includes(Math.floor(item.id/100000))) return toast('ไม่รองรับกล่องซ้อนกล่อง', true);
      names.set(item.id, item.name); hps.set(item.id, item.hp);
      const cls = Math.floor(item.id/100000), equipment = cls >= 1 && cls <= 15 || cls === 27 || cls >= 30 && cls <= 35;
      addPrize({ kind: 'item', itemId: item.id, mode: equipment ? 'days' : 'units', amount: 1 });
    };
    const addPrize = prize => { if (!cfg.rewards.length) cfg.rewards.push({rate:100,prizes:[]}); const g=cfg.rewards[selectedGroup] || cfg.rewards[0]; if(g.prizes.length>=20) return toast('หนึ่งชุดใส่ได้สูงสุด 20 รายการ',true); g.prizes.push(prize); touch(); draw(); };
    const touch = () => { dirty = true; $('[data-box-status]', acts).textContent = 'มีการแก้ไขที่ยังไม่บันทึก'; };
    const sync = () => { G.state.customBoxes = boxes; G.state.classes = null; };
    sync();
    acts.innerHTML = '<span class="hint" data-box-status>สร้างกล่องแล้วเลือกเปิดขายในร้านค้า</span><button class="btn go" data-box-save>บันทึกกล่อง</button>';
    function total() {
      if (cfg.kind === 'pack') { const n=cfg.rewards[0]?.prizes.length || 0; $('[data-rate-total]',el).textContent=`${n} รายการ · ได้ครบ`; $('[data-rate-total]',el).classList.toggle('valid',n>0); return; }
      const sum = cfg.rewards.reduce((n,r) => n + Math.round(Number(r.rate) * 10000), 0) / 10000;
      $('[data-rate-total]', el).textContent = `${sum.toLocaleString('en-US', { maximumFractionDigits: 4 })}% / 100%`;
      $('[data-rate-total]', el).classList.toggle('valid', sum === 100);
    }
    async function select(box) {
      if (dirty && !window.confirm('มีการแก้ไขที่ยังไม่บันทึก ต้องการละทิ้งหรือไม่?')) return;
      id = box?.id || 0; revision = box?.revision || 0;
      cfg = box ? structuredClone(({ kind: box.kind || 'random', name: box.name, description: box.description, image: box.image, rewards: box.rewards, ...(box.premium ? {premium:box.premium} : {}) })) : { kind: 'random', name: '', description: '', image: '', rewards: [] };
      dirty = false; selectedGroup = 0; $('[data-box-status]', acts).textContent = id ? `รหัส ${id} · รุ่น ${revision}` : 'กล่องใหม่ · ยังไม่เปิดขาย'; draw();
    }
    async function history() {
      const host=$('[data-box-history]',el), target=id;
      if (!host || !id) return;
      try {
        const {rows}=await api(`/api/custom-boxes/openings?boxId=${id}`);
        if (id!==target || !host.isConnected) return;
        host.innerHTML=rows.length ? `<div class="table-wrap"><table><thead><tr><th>เวลา</th><th>UID ผู้เล่น</th><th>รางวัลที่ได้รับ</th></tr></thead><tbody>${rows.map(r=>`<tr><td>${esc(G.dt(r.opened_at))}</td><td>${esc(r.owner_id)}</td><td>${r.reward.prizes.map(p=>esc(p.kind==='point' ? `${p.amount} Point` : `${names.get(p.itemId)||p.itemId} · ${p.mode==='permanent'?'ถาวร':`${p.amount} ${p.mode==='days'?'วัน':'ชิ้น'}`}`)).join('<br>')}</td></tr>`).join('')}</tbody></table></div>` : '<p class="hint">ยังไม่มีรายการเปิดกล่องนี้</p>';
      } catch(err) { if(host.isConnected) host.textContent=err.message; }
    }
    function draw() {
      const gridTop = $('[data-r]', pickerHost)?.scrollTop || 0;
      const pack = cfg.kind === 'pack';
      $('[data-box-save]',acts).textContent=pack ? 'บันทึกแพ็ก' : 'บันทึกกล่อง';
      el.innerHTML = `<div class="cb-layout"><aside class="card cb-list"><div class="row"><h3 class="grow">กล่อง / แพ็ก (${boxes.length})</h3><button class="btn sm" data-new-box>+ สร้าง</button></div>
        ${boxes.length ? boxes.map(b => `<button class="cb-choice ${b.id === id ? 'selected' : ''}" data-box="${b.id}"><img src="${esc(imageUrl(b.image))}" alt=""><span>${esc(b.name)}<small>#${b.id} · ${b.kind === 'pack' ? `แพ็ก · ${b.rewards[0].prizes.length} รายการ` : `สุ่ม · ${b.rewards.length} ชุด`}</small></span></button>`).join('') : '<p class="hint">ยังไม่มีกล่องที่สร้างเอง<br>ใส่ชื่อ รูป และรางวัลเพื่อเริ่มต้น</p>'}</aside>
        <div class="cb-editor"><section class="card"><div class="row"><h2 class="grow">${id ? 'แก้ไข' : 'สร้าง'}${pack ? 'แพ็กไอเทม' : 'กล่องสุ่ม'}</h2>${id ? `<a class="btn" href="#/shop/items?q=${id}">จัดการในร้านค้า</a>` : ''}</div>
        ${packsEnabled ? `<label class="field cb-kind"><span>ประเภท</span><select data-box-kind><option value="random" ${pack ? '' : 'selected'}>กล่องสุ่ม — เลือกชุดรางวัลตามเรต</option><option value="pack" ${pack ? 'selected' : ''}>แพ็กไอเทม — ได้ทุกชิ้นแน่นอน</option></select><small>${pack ? 'เปิด 1 แพ็ก ได้ของทุกรายการที่กำหนดไว้ครบแน่นอน' : 'เลือกแพ็กไอเทมเมื่อต้องการให้ของทุกชิ้นแน่นอน โดยไม่ต้องตั้งเรต'}</small></label>` : ''}
        <div class="cb-details"><label class="cb-upload">${cfg.image ? `<img src="${esc(imageUrl(cfg.image))}" alt="รูปกล่อง">` : '<span>เลือกรูปกล่อง</span>'}<input type="file" data-box-image accept="image/png,image/jpeg,image/webp,image/gif"><small>PNG / JPG / WebP / GIF · สูงสุด 10 MB<br>ใช้ภาพนิ่ง จัดพอดีกรอบโดยไม่ตัดภาพ</small></label>
        <div><label class="field"><span>ชื่อกล่อง</span><input data-box-name maxlength="80" value="${esc(cfg.name)}" placeholder="ชื่อที่แสดงในร้านค้าและกระเป๋า"></label>
        <label class="field"><span>คำอธิบาย</span><textarea data-box-description maxlength="400" rows="3">${esc(cfg.description)}</textarea></label>
        <p class="hint">บันทึกแล้วกล่องจะปรากฏในหน้า “ไอเทมในร้าน” ทันที ตั้งราคา จำนวน และเปิด/ปิดขายจากหน้านั้นได้เหมือนไอเทมปกติ</p></div></div></section>
        ${pack && premiumEnabled ? `<section class="card cb-premium"><h3>ร้านพรีเมียม · เพชร</h3><p class="hint">ราคา 1 แพ็ก · ผู้ซื้อได้รับแพ็กในกระเป๋าแล้วกดเปิดเพื่อรับของครบชุด พรีวิวในร้านจะแสดงสล็อตของทุกชิ้นและสลับรูปอัตโนมัติ</p><div class="row"><label class="field"><span>ราคาเพชรต่อแพ็ก</span><input data-pack-price type="number" min="1" max="2147483647" step="1" value="${cfg.premium?.diamonds || ''}" placeholder="กำหนดราคาเอง"></label><label><input data-pack-sale type="checkbox" ${cfg.premium?.enabled ? 'checked' : ''}> เปิดขายแพ็กในร้านพรีเมียม</label></div><p class="hint">บันทึกแล้วมีผลกับร้านพรีเมียมทันที · การเปิด/ปิดขายและราคา Point/Cash ในร้านปกติจัดการแยกกัน</p></section>` : ''}
        <section class="card"><div class="row"><div class="grow"><h3>${pack ? 'ของในแพ็ก' : 'ของรางวัลและเรต'}</h3><p class="hint">${pack ? 'เปิด 1 แพ็ก ได้รับของทุกรายการด้านล่างครบแน่นอน' : 'เปิด 1 กล่อง สุ่มได้ 1 ชุด และได้รับของทุกชิ้นในชุดนั้น · เรตรวม 100%'}</p></div><strong class="cb-total" data-rate-total></strong></div>
        <div class="cb-rewards">${cfg.rewards.map((g,gi) => `<section class="cb-group ${gi === selectedGroup ? 'selected' : ''}">${pack ? '<b>ได้รับครบทุกชิ้น</b>' : `<div class="row"><button class="btn ${gi === selectedGroup ? 'go' : ''}" data-select-group="${gi}">ชุดที่ ${gi+1}${gi === selectedGroup ? ' · กำลังเพิ่มของในชุดนี้' : ''}</button><span class="grow"></span><label>เรตชุด (%) <input aria-label="เรตชุด ${gi+1}" type="number" min="0.0001" max="100" step="0.0001" data-rate="${gi}" value="${g.rate}"></label><button class="btn sm" data-remove-group="${gi}">ลบชุด</button></div>`}
        ${g.prizes.map((r,pi) => `<div class="cb-reward">${r.kind === 'item' ? itemPic(r.itemId) : '<b class="cb-point">P</b>'}<div class="grow"><b>${esc(r.kind === 'item' ? names.get(r.itemId) || `ไอเทม ${r.itemId}` : 'Point')}</b>${r.kind === 'item' ? `<small>#${r.itemId}</small>${charaHp({ cls: Math.floor(r.itemId/100000), hp: hps.get(r.itemId) })}` : ''}</div>
        ${r.kind === 'item' ? `<label>รูปแบบ<select data-mode="${gi}:${pi}">${[['days','วัน'],['units','ชิ้น'],['permanent','ถาวร']].map(([k,v]) => `<option value="${k}" ${r.mode === k ? 'selected' : ''}>${v}</option>`).join('')}</select></label>` : ''}
        <label>จำนวน<input aria-label="จำนวนชุด ${gi+1} รางวัล ${pi+1}" type="number" min="1" max="1000000" data-amount="${gi}:${pi}" value="${r.amount}" ${r.mode === 'permanent' ? 'disabled' : ''}></label><button class="btn sm" data-remove="${gi}:${pi}">นำออก</button></div>`).join('') || '<p class="hint">เพิ่ม Point หรือค้นหาไอเทมด้านล่างเพื่อใส่ในชุดนี้</p>'}</section>`).join('') || '<p class="hint">เลือกรางวัลจากช่องค้นหาด้านล่างเพื่อสร้างชุดแรก</p>'}</div>
        <div class="row">${pack ? '' : `<button class="btn" data-add-group ${cfg.rewards.length >= 100 ? 'disabled' : ''}>+ เพิ่มชุดสุ่ม</button>`}<button class="btn" data-add-point>+ เพิ่ม Point ${pack ? 'ในแพ็ก' : `ในชุดที่ ${selectedGroup+1}`}</button></div><h4>ค้นหาไอเทมเพื่อเพิ่ม${pack ? 'ในแพ็ก' : `ในชุดที่ ${selectedGroup+1}`}</h4><div data-box-picker></div>
        <p class="hint">${pack ? 'สูงสุด 20 รายการต่อแพ็ก · กำหนดจำนวนและระยะเวลาของแต่ละรายการได้' : 'สูงสุด 100 ชุด · ชุดละ 20 รายการ · เรตของทุกชุดรวม 100%'} · การหักกล่องและแจกทุกชิ้นเกิดพร้อมกัน</p></section>${id ? '<section class="card"><div class="row"><h3 class="grow">ประวัติเปิดสำเร็จล่าสุด 50 ครั้ง</h3><button class="btn sm" data-history-refresh>รีเฟรช</button></div><div data-box-history>กำลังโหลด…</div></section>' : ''}</div></div>`;
      total();
      void history();
      // built while detached on purpose: the browser then puts its wheel handler on pickerHost, which outlives the redraw
      if (!pickerReady) { pickerReady = true; itemBrowser(pickerHost, { onPick: pickItem }); }
      $('[data-box-picker]', el).replaceWith(pickerHost);
      const grid = $('[data-r]', pickerHost); if (grid) grid.scrollTop = gridTop; // a detached grid forgets its scroll
    }
    el.oninput = e => {
      const t = e.target;
      if (t.matches('[data-box-name]')) cfg.name = t.value;
      else if (t.matches('[data-box-description]')) cfg.description = t.value;
      else if (t.matches('[data-pack-price]')) { cfg.premium ??= {enabled:false,diamonds:0}; cfg.premium.diamonds=Number(t.value); }
      else if (t.matches('[data-rate]')) { cfg.rewards[Number(t.dataset.rate)].rate = Number(t.value); total(); }
      else if (t.matches('[data-amount]')) prizeAt(t.dataset.amount).amount = Number(t.value);
      else return;
      touch();
    };
    el.onchange = async e => {
      const t = e.target;
      if (t.matches('[data-pack-sale]')) { cfg.premium ??= {enabled:false,diamonds:0}; cfg.premium.enabled=t.checked; touch(); return; }
      if (t.matches('[data-box-kind]')) {
        if (!packsEnabled) return;
        if (t.value === 'pack') {
          const prizes = cfg.rewards.flatMap(g=>g.prizes);
          if (prizes.length > 20) { t.value=cfg.kind; return toast('แพ็กใส่ได้สูงสุด 20 รายการ กรุณานำรายการส่วนเกินออกก่อน',true); }
          cfg.rewards=[{rate:100,prizes}]; selectedGroup=0;
        }
        if (t.value !== 'pack' && cfg.premium) cfg.premium.enabled=false;
        cfg.kind=t.value; touch(); draw(); return;
      }
      if (t.matches('[data-mode]')) { const r = prizeAt(t.dataset.mode); r.mode = t.value; if (r.mode === 'permanent') r.amount = 1; touch(); draw(); }
      if (t.matches('[data-box-image]') && t.files[0]) {
        try {
          const file = t.files[0];
          if (file.size > 10 * 1024 * 1024 || !['image/png','image/jpeg','image/webp','image/gif'].includes(file.type)) throw Error('รองรับ PNG / JPG / WebP / GIF ขนาดไม่เกิน 10 MB');
          const bitmap = await createImageBitmap(file), canvas = document.createElement('canvas'); canvas.width = canvas.height = 256;
          const ctx = canvas.getContext('2d'), scale = Math.min(256 / bitmap.width, 256 / bitmap.height);
          ctx.drawImage(bitmap, (256-bitmap.width*scale)/2, (256-bitmap.height*scale)/2, bitmap.width*scale, bitmap.height*scale); bitmap.close();
          cfg.image = (await api('/api/custom-boxes/upload', { method: 'POST', body: { data: canvas.toDataURL('image/png') } })).image; touch(); draw();
        } catch (err) { toast(err.message, true); }
      }
    };
    el.onclick = e => {
      const t = e.target.closest('button'); if (!t || saving) return;
      if (t.hasAttribute('data-history-refresh')) void history();
      else if (t.hasAttribute('data-new-box')) void select(null);
      else if (t.hasAttribute('data-box')) void select(boxes.find(b => b.id === Number(t.dataset.box)));
      else if (t.hasAttribute('data-remove')) { const [g,p]=t.dataset.remove.split(':').map(Number); cfg.rewards[g].prizes.splice(p,1); touch(); draw(); }
      else if (t.hasAttribute('data-select-group')) { selectedGroup=Number(t.dataset.selectGroup); draw(); }
      else if (t.hasAttribute('data-remove-group')) { cfg.rewards.splice(Number(t.dataset.removeGroup),1); selectedGroup=Math.max(0,Math.min(selectedGroup,cfg.rewards.length-1)); touch(); draw(); }
      else if (t.hasAttribute('data-add-group') && cfg.rewards.length<100) { cfg.rewards.push({rate:cfg.rewards.length ? 0 : 100,prizes:[]}); selectedGroup=cfg.rewards.length-1; touch(); draw(); }
      else if (t.hasAttribute('data-add-point')) addPrize({kind:'point',amount:100});
    };
    $('[data-box-save]', acts).onclick = async () => {
      if (saving) return;
      if (!cfg.name.trim() || !cfg.image || !cfg.rewards.length || cfg.rewards.some(g=>!g.prizes.length)) return toast('กรุณาใส่ชื่อ รูป และของรางวัล', true);
      if (cfg.premium?.enabled && (!Number.isSafeInteger(cfg.premium.diamonds) || cfg.premium.diamonds<=0)) return toast('กรุณากำหนดราคาเพชรมากกว่า 0 ก่อนเปิดขายแพ็ก',true);
      if (cfg.rewards.some(r => !Number.isFinite(r.rate) || r.rate <= 0) || cfg.rewards.reduce((n,r) => n+Math.round(r.rate*10000),0) !== 1000000) return toast('ทุกรางวัลต้องมีเรตมากกว่า 0 และรวมเท่ากับ 100%', true);
      saving = true; el.inert = true; $('[data-box-save]', acts).disabled = true;
      try {
        const config=Object.fromEntries(Object.entries(cfg).filter(([k])=>(packsEnabled || k!=='kind') && (premiumEnabled || k!=='premium')));
        const { box } = await api(`/api/custom-boxes/${id}`, { method: 'POST', body: { revision, config } });
        boxes = boxes.filter(b => b.id !== box.id).concat(box).sort((a,b) => a.id-b.id); sync(); dirty = false;
        await select(box); toast(`บันทึก${cfg.kind === 'pack' ? 'แพ็ก' : 'กล่อง'}แล้ว · เลือกจัดการในร้านค้าเพื่อตั้งราคาและเปิดขาย`); await G.refreshStatus();
      } catch (err) { toast(err.message, true); }
      finally { saving = false; el.inert = false; $('[data-box-save]', acts).disabled = false; }
    };
    const catalog = await api('/api/catalog?limit=5000'); for (const i of catalog) names.set(i.id,i.name);
    for (const i of await api('/api/catalog?cls=6&limit=5000')) hps.set(i.id, i.hp);
    draw();
  });
})();

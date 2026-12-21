'use strict';
// [RECRIADO] Detailed attendance editor, account-targeted preview, and immutable grant receipts.
(() => {
  const G = window.GM;
  const { $, $$, api, esc, icon, toast, act, itemPic, itemSearch, can, modal } = G;
  const rewardText = r => r.kind === 'item' ? `${r.name || r.itemId} · ${r.mode === 'permanent' ? 'ถาวร' : `${r.amount} ${r.mode === 'days' ? 'วัน' : 'ชิ้น'}`}` : `${r.amount.toLocaleString()} ${r.kind === 'point' ? 'Point' : 'Cash'}`;
  const thaiDate = iso => iso ? new Date(Date.parse(iso) + 7 * 3600000).toISOString().slice(0,16) : '';
  const isoDate = value => value ? new Date(`${value}:00+07:00`).toISOString() : '';
  G.page('shop/daily-login', async ({ el, acts }) => {
    let saved = await api('/api/daily-login'), cfg = structuredClone(saved.config), selected = 0, dirty = false;
    const itemNames = new Map(cfg.days.flatMap(d => d.rewards.filter(r => r.kind === 'item').map(r => [r.itemId,r.name])));
    const touch = () => { dirty = true; $('[data-dl-dirty]', acts).textContent = 'มีการแก้ไขที่ยังไม่บันทึก'; };
    acts.innerHTML = `<span class="hint" data-dl-dirty>บันทึกแล้วมีผลทันที</span><button class="btn go" data-dl-save ${can('give') ? '' : 'disabled'}>${icon('check')}บันทึกและใช้ทันที</button>`;
    function field(label, name, type = 'text', extra = '') {
      const value = type === 'datetime-local' ? thaiDate(cfg[name]) : cfg[name];
      return `<label class="field"><span>${label}</span><input data-config="${name}" type="${type}" value="${esc(value)}" ${extra}></label>`;
    }
    function toggle(label,name) { return `<label class="dl-toggle"><input type="checkbox" data-config="${name}" ${cfg[name] ? 'checked' : ''}><span>${label}</span></label>`; }
    function draw() {
      const day = cfg.days[selected];
      el.innerHTML = `<div class="dl-heading card"><div><span class="tag">DAILY LOGIN</span><h2>เสบียงรายวัน · PB MOBILE TH</h2><p>เช็กชื่อวันละ 1 ครั้งต่อบัญชี ใช้เวลาไทยจากเซิร์ฟเวอร์ · เงินและของเข้าพร้อมกัน · ไม่มี Diamond</p></div><b>${cfg.days.length}<small> วัน / รอบ</small></b></div>
        <div class="dl-settings card"><h3>กิจกรรมและการนับวัน</h3><div class="dl-fields">
          ${field('ชื่อบนหน้าต่าง','title','text','maxlength="80" required')}${field('รหัสกิจกรรม','campaign','text','pattern="[a-z0-9][a-z0-9-]{0,47}" required')}
          ${field('เริ่มกิจกรรม (เวลาไทย; ว่าง = เริ่มทันที)','startsAt','datetime-local')}${field('จบกิจกรรม (เวลาไทย; ว่าง = ไม่จำกัด)','endsAt','datetime-local')}
          ${field('เปลี่ยนวันเวลา (0–23 น. เวลาไทย)','resetHour','number','min="0" max="23"')}${field('สีเน้นหน้าต่าง','accent','color')}
          ${field('ยศขั้นต่ำ','minRank','number','min="0" max="99"')}${field('ยศสูงสุด','maxRank','number','min="0" max="99"')}</div>
          <label class="field"><span>คำอธิบาย</span><textarea data-config="description" maxlength="400" rows="2">${esc(cfg.description)}</textarea></label>
          <div class="dl-switches">${toggle('เปิดกิจกรรม','enabled')}${toggle('เปิดหน้าต่างอัตโนมัติวันละครั้ง','autoPopup')}${toggle('ต้องมาต่อเนื่อง (ขาดวันเริ่มใหม่)','consecutive')}${toggle('ครบแล้วเริ่มรอบใหม่ในวันถัดไป','repeat')}</div>
          <p class="hint">ใช้รหัสเดิมเพื่อแก้รางวัลโดยคงวันสะสม · เปลี่ยนรหัสเมื่อเริ่มกิจกรรมใหม่ (ผู้ที่รับวันนี้แล้วยังรับซ้ำไม่ได้) · เปลี่ยนจำนวนวันหลังมีคนรับแล้วต้องใช้รหัสใหม่</p></div>
        <div class="dl-editor"><aside class="card dl-days"><h3>รางวัลแต่ละวัน</h3>${cfg.days.map((d,i) => `<button type="button" class="dl-day ${i === selected ? 'selected' : ''}" data-day="${i}"><b>${String(i+1).padStart(2,'0')}</b><span>${esc(d.label || `วันที่ ${i+1}`)}<small>${d.rewards.length} รายการ · ${d.mode === 'all' ? 'รับทั้งหมด' : 'เลือก 1'}</small></span></button>`).join('')}<button type="button" class="btn" data-add-day ${cfg.days.length >= 31 ? 'disabled' : ''}>+ เพิ่มวัน (สูงสุด 31)</button></aside>
        <section class="card dl-rewards"><div class="row"><h3 class="grow">วันที่ ${selected+1}</h3><button type="button" class="btn sm" data-move="-1" ${selected === 0 ? 'disabled' : ''}>↑</button><button type="button" class="btn sm" data-move="1" ${selected === cfg.days.length-1 ? 'disabled' : ''}>↓</button><button type="button" class="btn sm" data-remove-day ${cfg.days.length === 1 ? 'disabled' : ''}>ลบวันนี้</button></div>
          <div class="dl-fields"><label class="field"><span>ชื่อรางวัลวันนี้</span><input data-day-label maxlength="60" value="${esc(day.label)}"></label><label class="field"><span>วิธีรับ</span><select data-day-mode><option value="all" ${day.mode === 'all' ? 'selected' : ''}>รับทุกรายการ</option><option value="choice" ${day.mode === 'choice' ? 'selected' : ''}>เลือกเพียง 1 รายการ (แบบ PC)</option></select></label></div>
          <div class="dl-reward-list">${day.rewards.map((r,i) => `<div class="dl-reward" data-reward="${i}">${r.kind === 'item' ? itemPic(r.itemId,Math.floor(r.itemId/100000)) : `<strong class="dl-money">${r.kind === 'cash' ? 'C' : 'P'}</strong>`}<div class="grow"><b>${esc(r.kind === 'item' ? itemNames.get(r.itemId) || r.name || r.itemId : r.kind === 'cash' ? 'Cash' : 'Point')}</b>${r.kind === 'item' ? `<small>รหัส ${r.itemId}</small>` : ''}</div>
            ${r.kind === 'item' ? `<select data-reward-mode="${i}">${[['days','วัน'],['units','ชิ้น'],['permanent','ถาวร']].map(([k,v]) => `<option value="${k}" ${r.mode===k?'selected':''}>${v}</option>`).join('')}</select>` : ''}<input aria-label="จำนวนรางวัล ${i+1}" data-reward-amount="${i}" type="number" min="1" max="1000000" value="${r.amount}" ${r.mode === 'permanent' ? 'disabled' : ''}><button type="button" class="btn sm" data-remove-reward="${i}">ลบ</button></div>`).join('')}</div>
          <div class="row"><button type="button" class="btn" data-money="point" ${day.rewards.length >= 8 ? 'disabled' : ''}>+ Point</button><button type="button" class="btn" data-money="cash" ${day.rewards.length >= 8 ? 'disabled' : ''}>+ Cash</button></div>
          <h4>เพิ่มไอเทม / คูปอง / อุปกรณ์</h4><div data-dl-items></div><p class="hint">สูงสุด 8 รายการต่อวัน · ของรายวันเริ่มนับเวลาเมื่อเปิดใช้ · คูปองคลาส 17 ให้เป็นชิ้น · การเลือกของไม่เปลี่ยนร้านค้า</p>
          <div class="dl-summary"><b>ผู้เล่นจะได้รับ${day.mode === 'choice' ? ' 1 รายการจาก' : ''}:</b> ${day.rewards.map(r => esc(rewardText({...r,name:itemNames.get(r.itemId)||r.name}))).join(' + ') || 'ยังไม่มีรางวัล'}</div></section></div>
        <section class="card dl-preview"><h3>เปิดหน้าต่างในเกมเพื่อดูตัวอย่าง</h3><p>แสดงสถานะจริง รวมของที่รับไปแล้ววันนี้ · ปุ่มรับถูกปิด · ไม่เลื่อนวัน ไม่แจกของ ไม่หักสิทธิ์เปิดตามปกติ</p><div class="row"><label class="field grow"><span>รหัสผู้เล่นที่ออนไลน์ (UID)</span><input data-preview-player inputmode="numeric" pattern="[0-9]+" placeholder="เช่น 16"></label><button type="button" class="btn" data-preview>${icon('eye')}เปิดหน้าต่างให้ผู้เล่น</button></div><p class="hint">ใช้ค่าที่บันทึกแล้ว ผู้เล่นต้องใช้หน้าเกมรุ่นล่าสุด · เปิดในล็อบบี้/ห้องที่ยังไม่เริ่มแข่ง ภายใน 15 วินาที · คำสั่งรอได้ 10 นาที</p></section>
        <section class="card dl-history"><div class="row"><h3 class="grow">ประวัติการรับล่าสุด</h3><button class="btn sm" type="button" data-history>โหลดประวัติ</button></div><div data-dl-history></div></section>`;
      $$('[data-config]',el).forEach(input => { input.onchange = () => { const key = input.dataset.config; cfg[key] = input.type === 'checkbox' ? input.checked : input.type === 'number' ? Number(input.value) : input.type === 'datetime-local' ? isoDate(input.value) : input.value; touch(); }; });
      $('[data-day-label]',el).oninput = e => { day.label=e.target.value; touch(); };
      $('[data-day-mode]',el).onchange = e => { day.mode=e.target.value; touch(); draw(); };
      $$('[data-day]',el).forEach(b => b.onclick = () => { selected=Number(b.dataset.day); draw(); });
      $('[data-add-day]',el).onclick = () => { cfg.days.push({label:'',mode:'all',rewards:[{kind:'point',amount:1000}]}); selected=cfg.days.length-1; touch(); draw(); };
      $('[data-remove-day]',el).onclick = async () => { if (cfg.days.length > 1 && await modal({title:`ลบรางวัลวันที่ ${selected+1}?`,body:'วันถัดไปจะเลื่อนขึ้นมาแทน ยังไม่มีผลจนกดบันทึก',ok:'ลบวันนี้',danger:true})) { cfg.days.splice(selected,1); selected=Math.max(0,selected-1); touch(); draw(); } };
      $$('[data-move]',el).forEach(b=>b.onclick=()=>{const n=selected+Number(b.dataset.move); [cfg.days[n],cfg.days[selected]]=[cfg.days[selected],cfg.days[n]];selected=n;touch();draw();});
      $$('[data-money]',el).forEach(b=>b.onclick=()=>{if(day.rewards.length<8){day.rewards.push({kind:b.dataset.money,amount:b.dataset.money==='cash'?100:1000});touch();draw();}});
      $$('[data-reward-amount]',el).forEach(input=>input.onchange=()=>{day.rewards[Number(input.dataset.rewardAmount)].amount=Number(input.value);touch();});
      $$('[data-reward-mode]',el).forEach(input=>input.onchange=()=>{const r=day.rewards[Number(input.dataset.rewardMode)];r.mode=input.value;if(r.mode==='permanent')r.amount=1;touch();draw();});
      $$('[data-remove-reward]',el).forEach(b=>b.onclick=()=>{day.rewards.splice(Number(b.dataset.removeReward),1);touch();draw();});
      itemSearch($('[data-dl-items]',el),item=>{if(day.rewards.length>=8){toast('เพิ่มได้สูงสุด 8 รายการ',true);return;}itemNames.set(item.id,item.name);day.rewards.push({kind:'item',itemId:item.id,mode:item.cls===17 || item.consume===1?'units':'days',amount:1});touch();draw();},{variants:true});
      $('[data-preview]',el).onclick = async e => {
        const pid=$('[data-preview-player]',el).value.trim();if(!/^\d{1,18}$/.test(pid)){toast('ใส่รหัสผู้เล่น (UID) ก่อน',true);return;}
        if(dirty){toast('มีการแก้ไขที่ยังไม่บันทึก กรุณาบันทึกก่อนเปิดตัวอย่าง',true);return;}
        await act(e.currentTarget,async()=>{toast((await api(`/api/daily-login/preview/${pid}`,{method:'POST',body:{}})).message);});
      };
      $('[data-history]',el).onclick = async e => act(e.currentTarget,async()=>{
        const pid=$('[data-preview-player]',el).value.trim(), result=await api('/api/daily-login/history'+(pid?'?owner='+encodeURIComponent(pid):''));
        $('[data-dl-history]',el).innerHTML=result.rows.length?`<div class="table-wrap"><table><thead><tr><th>ผู้เล่น</th><th>วัน</th><th>รอบ / วันที่</th><th>รางวัลที่รับจริง</th></tr></thead><tbody>${result.rows.map(r=>`<tr><td>${esc(r.nickname)} <small>#${esc(r.owner_id)}</small></td><td>${esc(r.date)}</td><td>${r.cycle} / ${r.day}</td><td>${r.rewards.map(x=>esc(rewardText(x))).join(' + ')}</td></tr>`).join('')}</tbody></table></div>`:'<p class="hint">ยังไม่มีประวัติการรับรางวัล</p>';
      });
    }
    $('[data-dl-save]',acts).onclick = async e => {
      const clean=structuredClone(cfg); for(const d of clean.days)for(const r of d.rewards)delete r.name;
      await act(e.currentTarget,async()=>{
        toast((await api('/api/daily-login',{method:'POST',body:{config:clean,revision:saved.revision}})).message);
        saved=await api('/api/daily-login');cfg=structuredClone(saved.config);dirty=false;$('[data-dl-dirty]',acts).textContent='บันทึกแล้ว · ใช้ในเกมทันที';draw();
      });
    };
    draw();
  });
})();

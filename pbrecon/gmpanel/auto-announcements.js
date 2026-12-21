'use strict';
// [RECRIADO] Per-message schedules share the game's existing announcement renderer and artwork library.
(() => {
  const G = window.GM, base = new URL('.', document.currentScript.src);
  const imageUrl = id => new URL('announcement-badges/' + encodeURIComponent(id) + '.png', base).href;
  const days = ['อา.', 'จ.', 'อ.', 'พ.', 'พฤ.', 'ศ.', 'ส.'];
  const clock = value => value ? new Intl.DateTimeFormat('th-TH', { timeZone:'Asia/Bangkok', day:'2-digit', month:'short', hour:'2-digit', minute:'2-digit', second:'2-digit' }).format(new Date(value)) : '—';
  const duration = seconds => seconds % 3600 === 0 ? `${seconds/3600} ชม.` : seconds % 60 === 0 ? `${seconds/60} นาที` : `${seconds} วินาที`;
  G.installAutoAnnouncements = async (root, rooms = []) => {
    const { api, esc, toast, act } = G;
    let data = await api('/api/auto-announcements'), catalog = await api('/api/announcement-badges');
    let entries = structuredClone(data.entries), dirty = false, busy = false, closed = false;
    let delivery = data.delivery || 'rotation';
    let closeEditor = null;
    let drag = null, dragFrame = 0;
    root.innerHTML = G.card({ title:'ประกาศอัตโนมัติ', desc:'ตั้งเวลาที่เซิร์ฟเวอร์ · ปิดหน้านี้ได้ · เวลาไทย (UTC+7)', ico:'megaphone', id:'autoAnnouncements', body:`
      <div class="auto-ann-toolbar"><div class="row">${G.switchBox(data.enabled, 'id="autoAnnEnabled" aria-label="เปิดระบบประกาศอัตโนมัติ"')}<div><b id="autoAnnMasterLabel"></b><small class="muted" id="autoAnnSummary"></small></div></div><button type="button" class="btn go" id="autoAnnAdd">${G.icon('plus')}เพิ่มประกาศ</button></div>
      <div class="auto-ann-flow"><label class="field"><span>การวนประกาศ</span><select id="autoAnnDelivery"><option value="rotation">วนทีละข้อความตามลำดับ (แนะนำ)</option><option value="independent">แยกเวลาแต่ละข้อความ</option></select></label><p class="hint auto-ann-policy" id="autoAnnPolicy"></p></div>
      <div id="autoAnnList"></div>
      <span id="autoAnnReorderStatus" class="auto-ann-reorder-status" role="status" aria-live="polite"></span>
      <div class="auto-ann-save"><span class="hint" id="autoAnnDirty"></span><div class="row"><button type="button" class="btn" id="autoAnnReload">โหลดรายการล่าสุด</button><button type="button" class="btn go" id="autoAnnSave" disabled>บันทึกตารางประกาศ</button></div></div>` });
    const $ = selector => root.querySelector(selector);
    const option = (value, label, selected) => `<option value="${esc(value)}" ${value===selected?'selected':''}>${esc(label)}</option>`;
    function status(entry) {
      if (entry.lastError) return `ส่งล่าสุดไม่สำเร็จ: ${entry.lastError}`;
      return entry.lastRunAt ? `ส่งล่าสุด ${clock(entry.lastRunAt)} · ${entry.lastRecipients} คน` : 'ยังไม่ได้ส่ง';
    }
    function header() {
      $('#autoAnnEnabled').checked = data.enabled;
      $('#autoAnnMasterLabel').textContent = data.enabled ? 'เปิดระบบประกาศอัตโนมัติ' : 'ระบบประกาศอัตโนมัติปิดอยู่';
      $('#autoAnnSummary').textContent = `${entries.filter(e=>e.enabled).length} รายการเปิดใช้งาน / ทั้งหมด ${entries.length} รายการ`;
      $('#autoAnnSave').disabled = !dirty || busy || !!drag;
      for(const id of ['autoAnnAdd','autoAnnReload','autoAnnDelivery','autoAnnEnabled'])$('#'+id).disabled=busy||!!drag;
      $('#autoAnnDelivery').value=delivery;
      $('#autoAnnPolicy').textContent=delivery==='rotation'
        ?'ข้อความ 1 → รอตามระยะห่าง → ข้อความ 2 → วนกลับข้อความ 1 · ข้ามข้อความที่ปิดไว้ · รายการที่กำหนดเวลาประจำวันยังส่งตามเวลาไทย'
        :'แต่ละข้อความนับเวลาแยกกัน · ประกาศที่ถึงเวลาพร้อมกันจะเข้าคิว แสดงทีละอันจนอันก่อนออกจบ';
      $('#autoAnnDirty').textContent = dirty ? 'มีการแก้ไขที่ยังไม่ได้บันทึก' : 'บันทึกแล้ว · การปิดระบบหรือปิดรายข้อความจะเก็บรายการไว้';
    }
    function markDirty() { dirty = true; header(); }
    function badgeOptions(entry) {
      const missing = !catalog.options.some(o=>o.id===entry.badgeId);
      return (missing ? option(entry.badgeId,'ภาพเดิมถูกลบแล้ว · ใช้ภาพ A แทน',entry.badgeId) : '') + catalog.options.map(o=>option(o.id,o.name,entry.badgeId)).join('');
    }
    function preview(article, entry) {
      const chosen = catalog.options.find(o=>o.id===entry.badgeId), image = chosen || catalog.options[0];
      article.querySelector('.auto-ann-preview img').src = imageUrl(image.id);
      article.querySelector('.ann-badge-crop').classList.toggle('builtin', image.builtIn);
      article.querySelector('.auto-ann-preview-text').textContent = entry.text || 'ข้อความประกาศจะแสดงตรงนี้';
      article.querySelector('.auto-ann-count').textContent = `${entry.text.length}/200`;
    }
    const schedule = e => e.mode==='daily'?`${e.time} น. · ${e.days.map(d=>days[d]).join(' ')}`:`${delivery==='rotation'?'เว้น':'ทุก'} ${duration(e.intervalSeconds)}`;
    function editorHtml(e) {
      return `<div class="auto-ann-editor">
          <label class="check"><input type="checkbox" data-key="enabled" ${e.enabled?'checked':''}>เปิดใช้งานข้อความนี้</label>
          <div class="auto-ann-preview ann-badge-preview"><span class="ann-badge-crop"><img alt="ภาพหัวประกาศ"></span><span class="auto-ann-preview-text"></span></div>
          <div class="auto-ann-fields"><label class="field"><span>ชื่อรายการ (ใช้ดูในพาแนล)</span><input data-key="name" maxlength="60" required value="${esc(e.name)}"></label><label class="field"><span>ภาพหัวประกาศ</span><select data-key="badgeId">${badgeOptions(e)}</select></label></div>
          <label class="field"><span>ข้อความประกาศ <small class="muted auto-ann-count"></small></span><textarea data-key="text" maxlength="200" rows="2" required>${esc(e.text)}</textarea></label>
          <div class="auto-ann-fields"><label class="field"><span>รูปแบบเวลา</span><select data-key="mode">${option('interval','วนซ้ำตามระยะเวลา',e.mode)}${option('daily','เวลาประจำวัน',e.mode)}</select></label><label class="field"><span>ส่งถึง</span><select data-key="scope">${option('all','ทุกคนออนไลน์',e.scope)}${option('channel','เฉพาะแชนเนล',e.scope)}${option('room','เฉพาะห้อง',e.scope)}</select></label></div>
          <div class="auto-ann-fields" data-when="interval" ${e.mode==='interval'?'':'hidden'}><label class="field"><span>${delivery==='rotation'?'รอก่อนส่งข้อความถัดไป':'ประกาศทุก'} (วินาที)</span><input type="number" data-key="intervalSeconds" min="10" max="604800" value="${e.intervalSeconds}"><small class="muted">300 วินาที = 5 นาที · ต่ำสุด 10 วินาที</small></label><label class="field"><span>หน่วงรอบแรกหลังเปิด (วินาที)</span><input type="number" data-key="delaySeconds" min="0" max="604800" value="${e.delaySeconds}"><small class="muted">${delivery==='rotation'?'ใช้ค่าของข้อความแรกที่เปิดอยู่เมื่อเริ่มระบบเท่านั้น · 0 = เริ่มทันที':'0 = ส่งในรอบตรวจถัดไป ภายในประมาณ 1 วินาที'}</small></label></div>
          <div data-when="daily" ${e.mode==='daily'?'':'hidden'}><label class="field"><span>เวลาประกาศ (เวลาไทย)</span><input type="time" data-key="time" value="${esc(e.time)}"></label><div class="auto-ann-days" role="group" aria-label="วันที่ประกาศ">${days.map((d,n)=>`<label class="check"><input type="checkbox" data-day="${n}" ${e.days.includes(n)?'checked':''}>${d}</label>`).join('')}</div></div>
          <div class="auto-ann-fields" data-scope="channel" ${e.scope==='channel'?'':'hidden'}><label class="field"><span>เซิร์ฟเวอร์</span><input type="number" data-key="serverId" min="1" max="255" value="${e.serverId}"></label><label class="field"><span>แชนเนล</span><input type="number" data-key="channelId" min="1" max="256" value="${e.channelId+1}"></label></div>
          <label class="field" data-scope="room" ${e.scope==='room'?'':'hidden'}><span>ห้องที่จะประกาศ</span><select data-key="room"><option value="">เลือกห้อง</option>${e.room&&!rooms.some(r=>r.key===e.room)?option(e.room,'ห้องเดิมปิดไปแล้ว · เลือกห้องใหม่',e.room):''}${rooms.map(r=>option(r.key,`${r.name} · เซิร์ฟ ${r.serverId} / แชนเนล ${r.channelId+1}`,e.room)).join('')}</select><small class="muted">หากห้องปิดไป ระบบจะข้ามและแจ้งผลส่งไม่สำเร็จ · โหลดหน้าใหม่เพื่ออัปเดตรายชื่อห้อง</small></label>
          <div class="auto-ann-fields"><label class="field"><span>เวลาแสดง</span><select data-display-mode>${option('auto','อัตโนมัติ · อ่านจบหนึ่งรอบ',e.displaySeconds===null?'auto':'custom')}${option('custom','กำหนดเวลาแสดงขั้นต่ำ',e.displaySeconds===null?'auto':'custom')}</select></label><label class="field" data-display-seconds ${e.displaySeconds===null?'hidden':''}><span>แสดงอย่างน้อย (วินาที)</span><input type="number" data-key="displaySeconds" min="5" max="120" value="${e.displaySeconds??10}"></label></div>
          <p class="hint">ข้อความยาวจะเลื่อนไปซ้ายจนอ่านจบก่อนหาย แม้เวลาขั้นต่ำที่กำหนดจะสั้นกว่า · เพิ่มภาพได้ใน “ภาพหัวประกาศ” ด้านบน</p>
          <small class="muted auto-ann-last-result">${esc(status(e))}</small>
        </div>`;
    }
    function render() {
      $('#autoAnnList').innerHTML = entries.length ? `<p class="hint auto-ann-list-hint" id="autoAnnReorderHint">กดที่แถวรายการเพื่อเปิดป๊อปอัปตั้งค่า · ลากที่จับหน้าแถวเพื่อเรียงลำดับ แล้วกดบันทึกตาราง</p>` + entries.map((e,i)=>`<article class="auto-ann-entry" data-index="${i}" data-entry-id="${esc(e.id)}">
        <button type="button" class="auto-ann-drag" ${entries.length<2?'disabled':''} aria-label="เรียงลำดับ ${esc(e.name)} · ลำดับ ${i+1} จาก ${entries.length}" aria-describedby="autoAnnReorderHint" aria-keyshortcuts="ArrowUp ArrowDown Home End" title="ลากเพื่อเรียงลำดับ หรือใช้ปุ่มลูกศรขึ้น–ลง"><svg viewBox="0 0 12 20" aria-hidden="true"><circle cx="3" cy="4" r="1.5"/><circle cx="9" cy="4" r="1.5"/><circle cx="3" cy="10" r="1.5"/><circle cx="9" cy="10" r="1.5"/><circle cx="3" cy="16" r="1.5"/><circle cx="9" cy="16" r="1.5"/></svg><span aria-hidden="true">${i+1}</span></button>
        <label class="check"><input type="checkbox" data-key="enabled" ${e.enabled?'checked':''} aria-label="เปิดข้อความ ${esc(e.name)}"><span>เปิด</span></label>
        <button type="button" class="auto-ann-open" data-action="edit" aria-haspopup="dialog" title="ตั้งค่า ${esc(e.name)}"><b>${esc(e.name)}</b><span>แก้ไข</span></button>
        <small class="muted auto-ann-schedule">${esc(schedule(e))}</small>
        <small class="muted auto-ann-next" data-next="${esc(e.id)}" title="${esc(status(e))}">${data.enabled&&e.enabled?`ถัดไป ${clock(e.nextRunAt)}`:'หยุดส่ง'}</small>
        <button type="button" class="btn sm bad" data-action="delete" aria-label="ลบรายการ ${esc(e.name)}">ลบ</button>
        </article>`).join('') : '<div class="auto-ann-empty"><b>ยังไม่มีประกาศอัตโนมัติ</b><p class="hint">กด “เพิ่มประกาศ” เพื่อตั้งค่าในป๊อปอัป พร้อมค่าเริ่มต้นที่พร้อมใช้</p></div>';
      header();
    }
    const list=$('#autoAnnList');
    function focusHandle(id){root.querySelector(`[data-entry-id="${id}"] .auto-ann-drag`)?.focus({preventScroll:true});}
    function announceOrder(id){const index=entries.findIndex(e=>e.id===id);$('#autoAnnReorderStatus').textContent=`${entries[index].name} ลำดับ ${index+1} จาก ${entries.length} · กดบันทึกตารางเพื่อใช้ลำดับใหม่`;}
    function moveDraggedRow(){
      if(!drag?.active)return;
      drag.ghost.style.top=`${drag.y-drag.offset}px`;
      const target=[...list.querySelectorAll('.auto-ann-entry')].find(row=>row!==drag.row&&drag.y<row.getBoundingClientRect().top+row.getBoundingClientRect().height/2);
      if(target){if(drag.row.nextElementSibling!==target)list.insertBefore(drag.row,target);}else if(list.lastElementChild!==drag.row)list.append(drag.row);
    }
    function dragScroll(){
      if(!drag?.active)return;
      const edge=64,speed=drag.y<edge?-Math.ceil((edge-drag.y)/4):drag.y>innerHeight-edge?Math.ceil((drag.y-innerHeight+edge)/4):0;
      if(speed)window.scrollBy(0,Math.max(-22,Math.min(22,speed)));
      moveDraggedRow();dragFrame=requestAnimationFrame(dragScroll);
    }
    function endDrag(cancel=false){
      if(!drag)return;
      const current=drag;drag=null;cancelAnimationFrame(dragFrame);dragFrame=0;
      window.removeEventListener('pointermove',dragMove);window.removeEventListener('pointerup',dragEnd);window.removeEventListener('pointercancel',dragCancel);window.removeEventListener('keydown',dragEscape);
      if(list.hasPointerCapture(current.pointerId))list.releasePointerCapture(current.pointerId);
      current.ghost?.remove();current.row.classList.remove('is-dragging');
      if(closed)return;
      if(current.active&&!cancel){
        const ids=[...list.querySelectorAll('.auto-ann-entry')].map(row=>row.dataset.entryId);
        if(ids.some((id,i)=>id!==entries[i].id)){const byId=new Map(entries.map(e=>[e.id,e]));entries=ids.map(id=>byId.get(id));markDirty();}
      }
      render();focusHandle(current.id);if(current.active&&!cancel)announceOrder(current.id);
    }
    function dragMove(e){
      if(!drag||e.pointerId!==drag.pointerId)return;
      drag.y=e.clientY;
      if(!drag.active&&Math.abs(e.clientY-drag.startY)>=5){
        drag.active=true;const rect=drag.row.getBoundingClientRect(),ghost=drag.row.cloneNode(true);
        ghost.classList.add('auto-ann-drag-ghost');ghost.setAttribute('aria-hidden','true');ghost.inert=true;
        Object.assign(ghost.style,{left:`${rect.left}px`,width:`${rect.width}px`,height:`${rect.height}px`});
        drag.ghost=ghost;document.body.append(ghost);drag.row.classList.add('is-dragging');dragFrame=requestAnimationFrame(dragScroll);
      }
      if(drag.active){e.preventDefault();moveDraggedRow();}
    }
    function dragEnd(e){if(drag&&e.pointerId===drag.pointerId)endDrag();}
    function dragCancel(e){if(drag&&e.pointerId===drag.pointerId)endDrag(true);}
    function dragEscape(e){if(e.key==='Escape'){e.preventDefault();endDrag(true);}}
    list.onpointerdown=e=>{
      const handle=e.target.closest('.auto-ann-drag');if(!handle||handle.disabled||e.button!==0||!e.isPrimary||busy||drag)return;
      const row=handle.closest('.auto-ann-entry'),rect=row.getBoundingClientRect();
      handle.focus({preventScroll:true});drag={id:row.dataset.entryId,row,pointerId:e.pointerId,startY:e.clientY,y:e.clientY,offset:e.clientY-rect.top,active:false,ghost:null};
      list.setPointerCapture(e.pointerId);header();
      window.addEventListener('pointermove',dragMove,{passive:false});window.addEventListener('pointerup',dragEnd);window.addEventListener('pointercancel',dragCancel);window.addEventListener('keydown',dragEscape);
    };
    list.onkeydown=e=>{
      const handle=e.target.closest('.auto-ann-drag');if(!handle||busy||drag||!['ArrowUp','ArrowDown','Home','End'].includes(e.key))return;
      e.preventDefault();const index=Number(handle.closest('.auto-ann-entry').dataset.index);
      const target=e.key==='Home'?0:e.key==='End'?entries.length-1:Math.max(0,Math.min(entries.length-1,index+(e.key==='ArrowUp'?-1:1)));
      if(target===index)return;
      const [entry]=entries.splice(index,1);entries.splice(target,0,entry);markDirty();render();focusHandle(entry.id);announceOrder(entry.id);
    };
    async function persist(nextEntries) {
      busy=true;header();
      try {
        const result=await api('/api/auto-announcements',{method:'POST',body:{revision:data.revision,delivery,entries:nextEntries.map(e=>({...e,id:e.id.startsWith('draft-')?'':e.id}))}});
        data=result;delivery=result.delivery;entries=structuredClone(result.entries);dirty=false;render();toast(result.message);
      }finally{busy=false;header();}
    }
    async function editEntry(original, isNew = false) {
      const entry=structuredClone(original), trigger=document.activeElement;
      const refreshPreview=()=>{const form=document.querySelector('.auto-ann-dialog');if(form){form.querySelector('[data-key="badgeId"]').innerHTML=badgeOptions(entry);preview(form,entry)}};
      document.addEventListener('auto-announcement-artwork-ready',refreshPreview);
      try {
        await G.formModal({title:isNew?'เพิ่มประกาศอัตโนมัติ':`ตั้งค่า ${original.name}`,html:editorHtml(entry),ok:'บันทึกรายการ',
          setup:(form,close)=>{
            closeEditor=close;form.classList.add('auto-ann-dialog');form.setAttribute('aria-label',isNew?'เพิ่มประกาศอัตโนมัติ':`ตั้งค่า ${original.name}`);
            preview(form,entry);
            form.addEventListener('keydown',e=>{
              if(e.key!=='Tab')return;
              const fields=[...form.querySelectorAll('input,select,textarea,button')].filter(el=>!el.disabled&&el.getClientRects().length);
              const first=fields[0],last=fields[fields.length-1];
              if(e.shiftKey&&document.activeElement===first){e.preventDefault();last.focus();}
              else if(!e.shiftKey&&document.activeElement===last){e.preventDefault();first.focus();}
            });
            form.oninput=e=>{
              const input=e.target,key=input.dataset.key;
              if(input.dataset.day!==undefined)entry.days=[...form.querySelectorAll('[data-day]:checked')].map(i=>Number(i.dataset.day));
              else if(input.hasAttribute('data-display-mode'))entry.displaySeconds=input.value==='auto'?null:Number(form.querySelector('[data-key="displaySeconds"]').value)||10;
              else if(key)entry[key]=input.type==='checkbox'?input.checked:input.type==='number'?Number(input.value)-(key==='channelId'?1:0):input.value;
              else return;
              form.querySelectorAll('[data-when]').forEach(el=>el.hidden=el.dataset.when!==entry.mode);
              form.querySelectorAll('[data-scope]').forEach(el=>el.hidden=el.dataset.scope!==entry.scope);
              form.querySelector('[data-display-seconds]').hidden=entry.displaySeconds===null;
              preview(form,entry);
            };
          },
          onSubmit:async()=>{
            if(!entry.name.trim()||!entry.text.trim()||!entry.days.length){toast('กรอกชื่อ ข้อความ และเลือกวันอย่างน้อยหนึ่งวันให้ครบ',true);return false;}
            await persist(isNew?[...entries,entry]:entries.map(e=>e.id===entry.id?entry:e));
            return true;
          }
        });
      }finally{
        closeEditor=null;document.removeEventListener('auto-announcement-artwork-ready',refreshPreview);
        const replacement=root.querySelector(`[data-index="${entries.findIndex(e=>e.id===original.id)}"] [data-action="edit"]`);
        if(!closed)(trigger?.isConnected?trigger:replacement||$('#autoAnnAdd')).focus();
      }
    }
    $('#autoAnnList').oninput=e=>{
      const input=e.target,article=input.closest('.auto-ann-entry');if(!article||input.dataset.key!=='enabled')return;
      entries[Number(article.dataset.index)].enabled=input.checked;markDirty();
    };
    $('#autoAnnList').onclick = async e => {
      if(drag||busy||closeEditor){e.preventDefault();return;}
      const article=e.target.closest('.auto-ann-entry');if(!article)return;
      const entry=entries[Number(article.dataset.index)];
      if(e.target.closest('[data-action="delete"]')) {
        if(await G.modal({title:'ลบรายการประกาศนี้?',text:entry.name+' · ถ้าต้องการหยุดชั่วคราว ให้ปิดข้อความแทนการลบ',ok:'ลบรายการ',danger:true})) {
          entries.splice(Number(article.dataset.index),1);markDirty();render();
        }
      } else if(e.target.closest('[data-action="edit"]')||!e.target.closest('button,input,label,select,textarea,a')) await editEntry(entry);
    };
    $('#autoAnnAdd').onclick = () => {
      if(entries.length>=50){toast('เพิ่มได้สูงสุด 50 รายการ',true);return;}
      const entry={...structuredClone(data.defaults),id:'',name:`ประกาศ ${entries.length+1}`,nextRunAt:null,lastRunAt:null,lastRecipients:0,lastError:''};
      // Temporary identifiers are UI-only; the server generates persistent identifiers when saved.
      entry.id='draft-'+crypto.randomUUID();void editEntry(entry,true);
    };
    $('#autoAnnSave').onclick = async () => {
      if(!entries.every(e=>e.text.trim()&&e.name.trim()&&e.days.length)){toast('กรอกชื่อ ข้อความ และเลือกวันอย่างน้อยหนึ่งวันให้ครบ',true);return;}
      try{await persist(entries);}catch(e){toast(e.message,true);}
    };
    $('#autoAnnDelivery').onchange=e=>{delivery=e.target.value;markDirty();render();};
    $('#autoAnnEnabled').onchange = async e => {
      const enabled=e.target.checked;
      if(enabled&&dirty){toast('บันทึกตารางประกาศก่อนเปิดระบบ',true);header();return;}
      e.target.disabled=true;
      try {
        const result=await api('/api/auto-announcements/enabled',{method:'POST',body:{enabled,revision:data.revision}});
        data=result;if(!dirty){entries=structuredClone(result.entries);delivery=result.delivery;}render();toast(result.message);
      }catch(error){toast(error.message,true);header();}finally{e.target.disabled=false;}
    };
    $('#autoAnnReload').onclick = async buttonEvent => {
      if(dirty&&!await G.modal({title:'โหลดรายการล่าสุด?',text:'การแก้ไขที่ยังไม่ได้บันทึกจะถูกแทนที่',ok:'โหลดรายการ'}))return;
      await act(buttonEvent.target,()=>api('/api/auto-announcements'),result=>{data=result;delivery=result.delivery;entries=structuredClone(result.entries);dirty=false;render()});
    };
    const refreshBadges = async () => {
      try { catalog=await api('/api/announcement-badges');if(closed)return;
        const form=document.querySelector('.auto-ann-dialog');
        if(form)document.dispatchEvent(new Event('auto-announcement-artwork-ready'));
      }catch(e){toast(e.message,true);}
    };
    document.addEventListener('announcement-badges-changed',refreshBadges);
    G.onPageLeave(()=>{closed=true;endDrag(true);if(closeEditor)closeEditor(null);document.removeEventListener('announcement-badges-changed',refreshBadges)});
    G.every(10000,async()=>{
      if(busy)return;
      try {
        const current=await api('/api/auto-announcements');if(closed)return;
        if(current.revision!==data.revision){$('#autoAnnDirty').textContent='ตารางถูกแก้จากหน้าอื่น · โหลดรายการล่าสุดก่อนบันทึก';return;}
        current.entries.forEach(entry=>{
          const next=root.querySelector(`[data-next="${entry.id}"]`);
          if(next){next.textContent=current.enabled&&entry.enabled?`ถัดไป ${clock(entry.nextRunAt)}`:'หยุดส่ง';next.title=status(entry);}
        });
      }catch(e){if(!closed)$('#autoAnnDirty').textContent='อัปเดตสถานะไม่ได้ · '+e.message;}
    });
    render();
  };
})();

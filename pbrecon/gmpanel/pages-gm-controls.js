'use strict';
// [RECRIADO] The sole home of the retired in-game GM controls. No chat command interpreter.
(() => {
  const G = window.GM;
  const { $, api, esc, toast, act, modal, card, can } = G;
  G.page('system/gm-controls', async ({ el }) => {
    const [accounts, live] = await Promise.all([can('system')?api('/api/gm-controls'):Promise.resolve([]), api('/api/rooms')]);
    el.innerHTML = `<div class="grid g2">
      ${card({title:'ผู้สังเกตการณ์ GM',desc:'เลือกบัญชีเกม GM ที่ออนไลน์ · โหมดเข้าห้องมีผลเมื่อเข้าห้อง/กดพร้อมครั้งถัดไป',body:`
        <label class="field"><span>บัญชีเกม</span><select id="gmAccount"><option value="">เลือกบัญชี GM</option>${accounts.map(p=>`<option value="${p.id}">${esc(p.nickname)} · ID ${p.id}</option>`).join('')}</select></label>
        <div id="gmPrefs" class="stack s"></div><button type="button" id="gmSave" class="btn go mt">บันทึกการควบคุม</button>
        <div class="hint mt">การซ่อนตัว การแสดงชื่อ/HP และกล้องพิเศษตั้งจากหน้านี้เท่านั้น ไม่มีคีย์ลัด GM ในเกม</div>`})}
      ${card({title:'กล้องผู้สังเกตการณ์',desc:'บัญชีที่เลือกต้องอยู่ในแมตช์ในฐานะผู้สังเกตการณ์ GM',body:`<div class="row">
        <button class="btn" data-camera="prevTarget">ผู้เล่นก่อนหน้า</button><button class="btn" data-camera="nextTarget">ผู้เล่นถัดไป</button>
        <button class="btn" data-camera="viewFirst">มุมมองบุคคลที่หนึ่ง</button><button class="btn" data-camera="viewThird">มุมมองบุคคลที่สาม</button><button class="btn" data-camera="viewFly">กล้องอิสระ</button></div>
        <label class="field mt"><span>ช่องตำแหน่งกล้อง</span><select id="gmPosition">${Array.from({length:10},(_,n)=>`<option>${n}</option>`).join('')}</select></label>
        <div class="row"><button class="btn" data-camera="savePos">จำตำแหน่ง</button><button class="btn" data-camera="gotoPos">ไปตำแหน่งที่จำ</button></div>
        <div class="form mt"><label class="field"><span>ทีมผู้เล่นที่ต้องการดู</span><select id="gmTeam"><option value="0">แดง</option><option value="1">น้ำเงิน</option></select></label>
        <label class="field"><span>ลำดับผู้เล่นในทีม</span><select id="gmSeat">${Array.from({length:8},(_,n)=>`<option>${n+1}</option>`).join('')}</select></label></div>
        <button class="btn" data-camera="pickPlayer">ดูผู้เล่นที่เลือก</button>`})}
      ${card({title:'จัดการห้อง',desc:'กติกาและบอตเปลี่ยนได้เมื่อห้องยังไม่เริ่มแมตช์',body:`
        <label class="field"><span>ห้อง</span><select id="gmRoom"><option value="">เลือกห้อง</option>${live.rooms.map(r=>`<option value="${r.key}">${esc(r.name)} · เซิร์ฟ ${r.serverId} / แชนเนล ${r.channelId+1}</option>`).join('')}</select></label>
        <div class="form mt"><label class="field"><span>เวลา (นาที)</span><select id="gmMinutes">${[3,5,7,10,15,20,25,30].map(n=>`<option ${n===10?'selected':''}>${n}</option>`).join('')}</select></label>
        <label class="field"><span>อาวุธที่ใช้ได้</span><select id="gmWeapons">${[[511,'ทุกประเภท'],[31,'Assault Rifle'],[47,'SMG'],[79,'Sniper'],[143,'Shotgun'],[271,'Machine Gun']].map(([v,t])=>`<option value="${v}">${t}</option>`).join('')}<option value="custom">กำหนดชุดอาวุธเอง</option></select></label>
        <label class="field"><span>รหัสชุดอาวุธที่กำหนดเอง (0–2047, +1024 = RPG-7)</span><input id="gmWeaponsCustom" type="number" min="0" max="2047" value="511"></label>
        <label class="field"><span>Kill cam (0–255)</span><input id="gmKillcam" type="number" min="0" max="255" value="0"></label></div>
        <label class="check"><input id="gmCompetitive" type="checkbox"> โหมดแข่งขัน</label>
        <div class="row mt">${can('rooms')?'<button id="gmRoomSave" class="btn go">บันทึกกติกาห้อง</button>':''}<button id="gmBotsAdd" class="btn">เติมบอตทดสอบ</button><button id="gmBotsRemove" class="btn">นำบอตออก</button></div>
        <label class="field mt"><span>ผู้เล่นที่ต้องการให้เป็นหัวห้อง</span><select id="gmLeader"></select></label>${can('rooms')?'<button id="gmLeaderSave" class="btn">เปลี่ยนหัวห้อง</button>':''}
        ${can('give')?'<div class="form mt"><label class="field"><span>ทีมรับ Cash</span><select id="gmCashTeam"><option value="0">แดง</option><option value="1">น้ำเงิน</option></select></label><label class="field"><span>Cash ต่อคน (ติดลบเพื่อหัก)</span><input id="gmCash" type="number" value="0"></label></div><button id="gmCashSend" class="btn">ปรับ Cash ให้ทั้งทีม</button>':''}`})}
      ${card({title:'งาน GM อื่น ๆ',body:`<div class="stack s"><a class="btn" href="#/players/list">เตะ แบน ปิดแชต เงิน ไอเทม และฉายา</a><a class="btn" href="#/care/announce">ประกาศทุกคน / เฉพาะห้อง / แชนเนล</a><a class="btn" href="#/care/reports">รายงานผู้เล่น</a><a class="btn" href="#/care/bugs">รายงานบั๊ก</a><a class="btn" href="#/home/overview">รีโหลดข้อมูลเกมและร้านค้า</a></div>`})}</div>`;
    const selected = () => { const id=$('#gmAccount').value; if(!id) throw new Error('เลือกบัญชี GM ก่อน'); return id; };
    const selectedRoom = () => { const key=$('#gmRoom').value; if(!key) throw new Error('เลือกห้องก่อน'); return key; };
    $('#gmAccount').disabled=!can('system'); $('#gmSave').disabled=!can('system');
    for(const b of el.querySelectorAll('[data-camera]')) b.disabled=!can('system');
    $('#gmBotsAdd').disabled=!can('system'); $('#gmBotsRemove').disabled=!can('system');
    $('#gmAccount').onchange=()=>{
      const p=accounts.find(x=>x.id===$('#gmAccount').value);
      $('#gmPrefs').innerHTML=p?`${[['observer','ผู้สังเกตการณ์'],['stealth','เข้าห้องแบบซ่อนตัว'],['hud','แสดง HUD'],['nicks','แสดงชื่อและ HP'],['ids','แสดงหมายเลขสล็อต']].map(([k,t])=>`<label class="check"><input type="checkbox" data-pref="${k}" ${p[k]?'checked':''}> ${t}</label>`).join('')}<label class="field"><span>ขนาดชื่อ (6–18)</span><input id="gmNickSize" type="number" min="6" max="18" value="${p.nickSize}"></label><label class="field"><span>ความเร็วกล้อง (0.1–30)</span><input id="gmFlySpeed" type="number" min="0.1" max="30" step="0.1" value="${p.flySpeed}"></label>`:'';
    };
    $('#gmSave').onclick=e=>act(e.target,async()=>{
      const id=selected(),body={nickSize:Number($('#gmNickSize').value),flySpeed:Number($('#gmFlySpeed').value)};
      for(const input of el.querySelectorAll('[data-pref]')) body[input.dataset.pref]=input.checked;
      const result=await api(`/api/gm-controls/${id}`,{method:'POST',body});
      const saved=(await api('/api/gm-controls')).find(p=>p.id===id); if(saved)Object.assign(accounts.find(p=>p.id===id),saved);
      $('#gmAccount').onchange(); return result;
    });
    for(const button of el.querySelectorAll('[data-camera]')) button.onclick=()=>act(button,()=>api(`/api/gm-controls/${selected()}/camera`,{method:'POST',body:{action:button.dataset.camera,position:Number($(button.dataset.camera==='pickPlayer'?'#gmSeat':'#gmPosition').value),team:Number($('#gmTeam').value)}}));
    $('#gmRoom').onchange=()=>{
      const r=live.rooms.find(x=>x.key===$('#gmRoom').value);
      $('#gmLeader').innerHTML=r?r.slots.filter(s=>s.slotId<16).map(s=>`<option value="${s.playerId}">${esc(s.nickname)}</option>`).join(''):'';
      if(r){ $('#gmMinutes').value=String(r.minutes); $('#gmWeapons').value=[511,31,47,79,143,271].includes(r.weapons)?String(r.weapons):'custom'; $('#gmWeaponsCustom').value=String(r.weapons); $('#gmKillcam').value=String(r.killcam); $('#gmCompetitive').checked=!!r.competitive; }
    };
    const roomAction=(button,suffix,body,confirm)=>button&&(button.onclick=()=>act(button,async()=>{ if(confirm&&!await modal({title:confirm,ok:'ยืนยัน',danger:true})) return; return api(`/api/rooms/${selectedRoom()}/${suffix}`,{method:'POST',body:body()}); }));
    roomAction($('#gmRoomSave'),'options',()=>({minutes:Number($('#gmMinutes').value),weapons:Number($('#gmWeapons').value==='custom'?$('#gmWeaponsCustom').value:$('#gmWeapons').value),killcam:Number($('#gmKillcam').value),competitive:$('#gmCompetitive').checked}),'เปลี่ยนกติกาห้องนี้?');
    roomAction($('#gmBotsAdd'),'test-bots',()=>({enabled:true}),'เติมบอตทดสอบในห้องนี้?');
    roomAction($('#gmBotsRemove'),'test-bots',()=>({enabled:false}),'นำบอตทดสอบออกจากห้องนี้?');
    roomAction($('#gmLeaderSave'),'leader',()=>({playerId:$('#gmLeader').value}),'เปลี่ยนหัวห้องนี้?');
    roomAction($('#gmCashSend'),'team-cash',()=>({team:Number($('#gmCashTeam').value),amount:Number($('#gmCash').value)}),'ปรับ Cash ให้ผู้เล่นทุกคนในทีมที่เลือก?');
  });
})();

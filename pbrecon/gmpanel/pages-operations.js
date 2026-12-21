'use strict';
// [RECRIADO] PB operations inside the txAdmin-adapted shell. All actions use the existing permission-checked PB API.
(() => {
 const G = window.GM;
 const { $, $$, api, esc, fmt, dt, icon, card, can, every, modal, act, toast, uptime, rankIcon, whereText, state, refreshStatus } = G;
 const clock = value => new Date(value).toLocaleTimeString('th-TH', { hour:'2-digit', minute:'2-digit', second:'2-digit' });
 const metric = (label, value, hint, ico) => `<div class="card ops-metric"><small>${icon(ico)}${label}</small><strong>${value}</strong><p>${hint}</p></div>`;
 const modules = [
  ['system/community-links','message','ลิงก์ Discord','เปลี่ยนลิงก์ปุ่มบนคอมและมือถือ','system','community-links'],
  ['system/lobby-population','players','ผู้เล่นและห้องจำลอง','จำนวน รายชื่อ ยศ และสถานะห้อง','system','lobby-population'],
  ['system/servers','server','Server settings','ช่อง จำนวนผู้เล่น และห้อง','system'],
  ['system/match-transport','online','การเชื่อมต่อแมตช์','WebRTC / WebSocket / ทั้งคู่','system','match-transport'],
  ['system/asset-source','online','แหล่งโหลด Assets','จากเครื่อง / R2 / ผสม','system','asset-source'],
  ['give/send','gift','ให้ของและเงิน','ไอเทม Gold Cash และจดหมาย','give'],
  ['give/starter','userPlus','ผู้เล่นใหม่','ชุดเริ่มต้นและของพื้นฐาน','starter'],
  ['shop/items','shop','ร้านค้า & อีเวนต์','สินค้า คูปอง และกิจกรรม','shop'],
  ['system/showroom','flag','ฉากล็อบบี้','เลือกฉากจากเกมต้นฉบับ','system'],
  ['system/death-animations','battle','อนิเมชันการตาย','วิดีโอตัวอย่างและตั้งค่าท่า','system'],
  ['system/scoreboard','trophy','Scoreboard','เลือกหน้าผลการแข่งขัน','system'],
  ['system/rules','gear','กติกาและรางวัล','ตั้งค่าระบบเกม PB','system'],
  ['system/gms','shield','Admin Manager','บัญชี GM และสิทธิ์การใช้งาน','owner']
 ];
 async function reload(button) {
  if (await modal({title:'รีโหลดข้อมูลเกม?',text:'โหลดร้านค้า อีเวนต์ ยศ แผนที่ และสิทธิ์ GM ใหม่ ผู้เล่นยังอยู่ในเกมได้',ok:'รีโหลดข้อมูล'}))
   await act(button,()=>api('/api/reload-all',{method:'POST',body:{}}),refreshStatus);
 }
 async function restart(button) {
  const confirm=await modal({title:'รีสตาร์ตเซิร์ฟเวอร์เกม',text:'ผู้เล่นทุกคนจะหลุดจากเกม และ GM ต้องเข้าสู่ระบบใหม่ โปรเซสเกมจะเปิดกลับอัตโนมัติ พิมพ์ RESTART เพื่อยืนยัน',input:{max:7,placeholder:'RESTART'},ok:'รีสตาร์ต',danger:true});
  if(confirm===null) return;
  if(confirm!=='RESTART') { toast('กรุณาพิมพ์ RESTART ให้ตรง',true);return; }
  const result=await act(button,()=>api('/api/runtime/restart',{method:'POST',body:{confirm}}));
  if(result) { button.disabled=true; button.textContent='กำลังรีสตาร์ต…'; }
 }
 G.page('home/overview',async({el,acts})=>{
  $('.intro h1').textContent='Dashboard';
  acts.innerHTML='<span class="ops-status" id="opsFresh">LIVE · อัปเดตอัตโนมัติ</span>';
  el.innerHTML=`<div class="ops-metrics" id="opsMetrics"></div><div class="ops-grid"><div class="ops-stack">
   <div class="card ops-control"><div class="ops-server-name">${icon('server')}<div><b>Point Blank Web</b><small id="opsUptime">กำลังเชื่อมต่อ…</small></div></div><div class="row">${can('system')?'<a class="btn" href="#/system/servers">ตั้งค่าเซิร์ฟเวอร์</a><button class="btn" id="opsReload">รีโหลดข้อมูล</button>':''}${can('owner')?'<button class="btn bad hidden" id="opsRestart">รีสตาร์ต</button>':''}</div></div>
   ${can('system')?card({title:'Maintenance · ปิดปรับปรุง',ico:'gear',body:'<div class="row"><span class="grow" id="opsMaintenanceStatus" role="status">กำลังอ่านสถานะ…</span><label class="switch"><input type="checkbox" role="switch" id="opsMaintenance" aria-label="Maintenance · ปิดปรับปรุง" disabled><span></span></label></div><p class="hint mt">เมื่อเปิด ทุกคนล็อกอินและสมัครสมาชิกได้ตามปกติ แต่จะพบประกาศปิดปรับปรุงที่หน้าเลือกเซิร์ฟเวอร์ เฉพาะบัญชีเกมที่มีสิทธิ์ GM เท่านั้นที่ยืนยันเข้าเกมได้ ผู้เล่นที่อยู่ในเกมแล้วเล่นต่อได้</p><p class="hint">มีผลทันที และจำสถานะไว้หลังรีสตาร์ต</p>'}):''}
   ${can('system')?card({title:'Server performance',ico:'chart',acts:'<a class="btn sm" href="#/home/performance">เปิด Analytics</a>',body:'<div id="opsChart"></div>'}):''}
   ${card({title:'PB Management',ico:'gear',desc:'ระบบเกมทั้งหมดในแผงควบคุมเดียว',body:`<div class="ops-modules">${modules.filter(m=>can(m[4])&&(!m[5]||state.me?.features?.includes(m[5]))).map(([href,ico,title,desc])=>`<a class="ops-module" href="#/${href}">${icon(ico)}<div><b>${title}</b><small>${desc}</small></div></a>`).join('')||'<p class="hint">เมนูจะแสดงตามสิทธิ์ที่เจ้าของกำหนดให้</p>'}</div>`})}
  </div><div class="ops-stack">
   ${can('players')?card({title:'Online players',ico:'players',id:'opsPlayers',flush:true,acts:'<a class="btn sm" href="#/players/list?filter=online">ทั้งหมด</a>',body:''}):''}
   ${card({title:'Quick actions',ico:'list',body:`<div class="stack s">${[
    ['players/list','players','ค้นหาผู้เล่น','players'],['care/rooms','battle','ห้องและแมตช์','rooms'],['care/announce','megaphone','ส่งประกาศ','message'],['care/bans','ban','แบน / ปิดแชต','punish'],['care/anticheat','alert','ตรวจจับโกง','reports'],['care/reports','flag','รายงานผู้เล่น','reports'],['home/console','code','เปิด Live Console','system']
   ].filter(x=>can(x[3])).map(([url,ico,label])=>`<a class="btn full" href="#/${url}">${icon(ico)}${label}</a>`).join('')}</div>`})}
   ${can('system')?card({title:'Server information',ico:'server',body:'<dl class="ops-details" id="opsInfo"></dl>'}):''}
   ${can('logs')?card({title:'Admin activity',ico:'history',id:'opsActivity',flush:true,acts:'<a class="btn sm" href="#/system/logs">ดูทั้งหมด</a>',body:''}):''}
  </div></div>`;
  const graph=can('system')?new window.PBPerformanceChart($('#opsChart')):null;
  if(graph)G.onPageLeave(()=>graph.destroy());
  if($('#opsReload')) $('#opsReload').onclick=e=>reload(e.currentTarget);
  if($('#opsRestart')) $('#opsRestart').onclick=e=>restart(e.currentTarget);
  let maintenanceBusy=false;
  const showMaintenance=enabled=>{
   const toggle=$('#opsMaintenance');if(!toggle)return;
   toggle.checked=enabled;toggle.disabled=false;
   $('#opsMaintenanceStatus').textContent=enabled?'กำลังปิดปรับปรุง · เฉพาะ GM เข้าได้':'เปิดให้บริการตามปกติ';
   $('#opsMaintenanceStatus').style.color=enabled?'var(--bad)':'var(--green)';
  };
  if($('#opsMaintenance'))$('#opsMaintenance').onchange=async e=>{
   const toggle=e.currentTarget,enabled=toggle.checked;maintenanceBusy=true;
   try {
    const result=await act(toggle,()=>api('/api/maintenance',{method:'POST',body:{enabled}}));
    if(el.isConnected){
     if(result)showMaintenance(result.enabled);
     else {toggle.disabled=true;try {showMaintenance((await api('/api/maintenance')).enabled);}catch {$('#opsMaintenanceStatus').textContent='อ่านสถานะไม่สำเร็จ กำลังเชื่อมต่อใหม่…';}}
    }
   }finally{maintenanceBusy=false;}
  };
  let running=false;
  const load=async()=>{
   if(running||!el.isConnected)return; running=true;
   try {
    const [s,m,p,logs]=await Promise.all([api('/api/status'),can('system')?api('/api/monitor'):null,can('players')?api('/api/players?filter=online'):null,can('logs')?api('/api/logs'):null]);
    if(!el.isConnected)return;
    const t=m?.latest;
    $('#opsMetrics').innerHTML=metric('PLAYERS ONLINE',fmt(s.online),`ในแมตช์ ${fmt(s.inBattle)} · ในล็อบบี้ ${fmt(s.inLobby)}`,'players')+metric('ACTIVE ROOMS',fmt(s.rooms),`กำลังแข่ง ${fmt(s.playing)} ห้อง`,'battle')+
      (m?metric('PROCESS CPU',t?`${t.cpu.toFixed(1)}<small style="display:inline"> %</small>`:'—',`CPU ทั้งเครื่อง · ${m.cores} logical cores`,'chart')+metric('PROCESS MEMORY',t?`${fmt(Math.round(t.rssMB))}<small style="display:inline"> MB</small>`:'—',`RAM ทั้งเครื่อง ${fmt(Math.round(m.totalMemoryMB/1024))} GB`,'server'):
       metric('TOTAL ACCOUNTS',fmt(s.stats.accounts),`สมัครวันนี้ ${fmt(s.stats.createdToday)}`,'userPlus')+metric('BANNED PLAYERS',fmt(s.stats.bannedPermanent+s.stats.bannedTemporary),'รายการแบนปัจจุบัน','ban'))+
      (s.stats.cheats24h!=null&&can('reports')?metric('ANTI-CHEAT 24H',fmt(s.stats.cheats24h),`เตะออกอัตโนมัติ ${fmt(s.stats.cheatKicks24h)} ครั้ง · <a href="#/care/anticheat">ดูรายงาน</a>`,'alert'):'');
    $('#opsUptime').textContent=`ออนไลน์ · เปิดมา ${uptime(s.uptimeSeconds)}`;
    if(!maintenanceBusy)showMaintenance(s.maintenance);
    $('#opsFresh').textContent=`LIVE · ${clock(s.serverTime)}`;$('#opsFresh').style.color='';
    if(m){graph.setData(m);$('#opsInfo').innerHTML=`<dt>Game runtime</dt><dd>Node ${esc(m.node)}</dd><dt>Uptime</dt><dd>${uptime(m.uptimeSeconds)}</dd><dt>Process ID</dt><dd>${m.pid}</dd><dt>Event loop</dt><dd>${t?t.loopMs.toFixed(1):'—'} ms</dd><dt>เก็บกราฟในหน่วยความจำ</dt><dd>15 นาทีล่าสุด</dd>`;
     if($('#opsRestart')){$('#opsRestart').classList.toggle('hidden',!m.restartAvailable);$('#opsRestart').disabled=m.restartPending;}}
    if(p)$('#opsPlayers .card-b').innerHTML=p.rows.length?p.rows.slice(0,12).map(x=>`<a class="ops-player" href="#/player/${x.id}">${rankIcon(x.rank)}<div><b>${esc(x.nickname||x.username)}</b><small>ID ${esc(x.id)} · ${esc(whereText(x.online))}</small></div><span class="ops-status">ONLINE</span></a>`).join(''):`<div class="ops-empty">${icon('players')}ยังไม่มีผู้เล่นออนไลน์<br><small>รายชื่อจะปรากฏเมื่อผู้เล่นเข้าเกม</small></div>`;
    if(logs)$('#opsActivity .card-b').innerHTML=logs.length?`<div class="lines">${logs.slice(0,5).map(l=>`<div class="line"><span class="tag">${esc(G.ACTIONS[l.action]||l.action)}</span><span class="grow"><span class="small detail">${esc(l.detail)}</span><small>${esc(l.actor)} · ${esc(dt(l.at))}</small></span></div>`).join('')}</div>`:'<div class="ops-empty">ยังไม่มีประวัติการทำงาน</div>';
   } catch(e){if(el.isConnected){graph?.setStale();$('#opsFresh').textContent='ขาดการเชื่อมต่อ · ข้อมูลล่าสุด';$('#opsFresh').style.color='var(--bad)';toast(e.message,true);}}finally{running=false;}
  };await load();if(el.isConnected)every(5000,load);
 });
 G.page('home/performance',async({el})=>{
  $('.intro h1').textContent='Performance analytics';
  $('.intro p').textContent='ติดตามโหลดเซิร์ฟเวอร์ เปรียบเทียบแนวโน้ม และตรวจสอบค่ารายจุดจากข้อมูลจริง';
  el.innerHTML='<div class="ops-metrics" id="perfMetrics"></div>'+card({title:'Telemetry overview',ico:'chart',desc:'ประสิทธิภาพของโปรเซสเกม',body:'<div id="performanceMain" data-chart="cpu"></div>'})+'<div class="perf-analysis-grid">'+[['rssMB','Memory usage'],['loopMs','Event loop delay'],['online','Player activity']].map(([key,title])=>card({title,ico:'chart',body:`<div data-chart="${key}"></div>`})).join('')+`</div><div class="perf-analysis-note">${icon('chart')}<div><b>อ่านข้อมูลได้ตรงกับที่เซิร์ฟเวอร์วัด</b><br>CPU คือสัดส่วนของทั้งเครื่อง · RAM คือหน่วยความจำโปรเซสเกม · P95 คือค่าที่ 95% ของตัวอย่างไม่เกิน · เส้นขาดหมายถึงช่วงที่ไม่มีข้อมูล<br><span id="perfHint">ข้อมูลจริงทุก 5 วินาที เก็บ 15 นาทีล่าสุด และเริ่มใหม่เมื่อรีสตาร์ตเซิร์ฟเวอร์</span></div></div>`;
  const graphs=$$('[data-chart]',el).map(node=>new window.PBPerformanceChart(node,{key:node.dataset.chart,compact:node.id!=='performanceMain',selectable:node.id==='performanceMain'}));
  G.onPageLeave(()=>graphs.forEach(graph=>graph.destroy()));
  let busy=false;
  const load=async()=>{if(busy)return;busy=true;try{const m=await api('/api/monitor');if(!el.isConnected)return;const t=m.latest;
   $('#perfMetrics').innerHTML=metric('CPU',t?t.cpu.toFixed(1)+' %':'—','สัดส่วนของ CPU ทั้งเครื่อง','chart')+metric('MEMORY (RSS)',t?fmt(Math.round(t.rssMB))+' MB':'—','หน่วยความจำของโปรเซสเกม','server')+metric('HEAP USED',t?fmt(Math.round(t.heapMB))+' MB':'—',m.heapLimitMB?`เพดาน ${fmt(Math.round(m.heapLimitMB))} MB (เกิน 75% เซิร์ฟเริ่มค้าง ควรรีสตาร์ต)`:'หน่วยความจำ JavaScript','code')+metric('HOST MEMORY',(m.usedMemoryMB/1024).toFixed(1)+' GB',`ทั้งหมด ${(m.totalMemoryMB/1024).toFixed(1)} GB`,'server');
   graphs.forEach(graph=>graph.setData(m));
   $('#perfHint').textContent=`อัปเดต ${clock(new Date())} · ข้อมูลจริงทุก 5 วินาที เก็บ 15 นาทีล่าสุดในหน่วยความจำ เริ่มใหม่เมื่อรีสตาร์ต`;
  }catch(e){if(el.isConnected){graphs.forEach(graph=>graph.setStale());$('#perfHint').textContent='ขาดการเชื่อมต่อ · '+e.message;}}finally{busy=false;}};await load();if(el.isConnected)every(5000,load);
 });
 G.page('home/console',async({el,acts})=>{
  acts.innerHTML='<span class="ops-status" id="consoleStatus">LIVE</span>';
  el.innerHTML=`<div class="card"><div class="console-toolbar"><input type="search" id="logSearch" placeholder="ค้นหาในบันทึก…" aria-label="ค้นหาในบันทึก"><select id="logSource" aria-label="แหล่งบันทึก"><option value="stdout">Server output</option><option value="stderr">Server errors</option></select><button class="btn sm" id="logPause">พักการอัปเดต</button><label class="small"><input type="checkbox" id="logFollow" checked> เลื่อนตาม</label></div><div class="console-output" id="consoleOutput" role="log" aria-label="บันทึกเซิร์ฟเวอร์"></div><form class="console-form" id="consoleForm"><span>❯</span><input id="consoleCommand" autocomplete="off" spellcheck="false" maxlength="210" placeholder="พิมพ์ help เพื่อดูคำสั่ง" aria-label="คำสั่งเซิร์ฟเวอร์"><button class="btn go" type="submit">ส่งคำสั่ง</button></form></div><p class="hint mt">บันทึก 200 บรรทัดล่าสุดต่อแหล่ง · อัปเดตทุก 3 วินาที · คำสั่ง: help, status, players, rooms, reload, announce ข้อความ</p>`;
  let data=null,paused=false,busy=false,replies=[],history=[],pos=0;
  function draw(){if(!el.isConnected||!data)return;const source=$('#logSource').value;const q=$('#logSearch').value.toLowerCase();const log=data[source];const lines=log.lines.filter(x=>x.toLowerCase().includes(q));const output=$('#consoleOutput');const top=output.scrollTop;
   output.innerHTML=lines.map(x=>`<div class="${source==='stderr'?'stderr':''}">${esc(x)}</div>`).join('')||`<span class="muted">${!log.available?'ยังไม่มีไฟล์บันทึกของ Start-Web':q?'ไม่พบบรรทัดที่ตรงกับคำค้น':'ยังไม่มีบันทึกในแหล่งนี้'}</span>`;
   output.innerHTML+=replies.map(x=>`<div class="console-reply">${esc(x)}</div>`).join('');output.scrollTop=$('#logFollow').checked?output.scrollHeight:top;
  }
  const load=async()=>{if(paused||busy)return;busy=true;try{data=await api('/api/console');if(!el.isConnected)return;draw();$('#consoleStatus').textContent=`LIVE · ${clock(data.at)}`;$('#consoleStatus').style.color='';}catch(e){if(el.isConnected){$('#consoleStatus').textContent='ขาดการเชื่อมต่อ';$('#consoleStatus').style.color='var(--bad)';}}finally{busy=false;}};
  $('#logSearch').oninput=draw;$('#logSource').onchange=draw;$('#logPause').onclick=e=>{paused=!paused;e.currentTarget.textContent=paused?'อัปเดตต่อ':'พักการอัปเดต';$('#consoleStatus').textContent=paused?'PAUSED':'LIVE';if(!paused)load();};
  $('#consoleCommand').onkeydown=e=>{if(e.key==='ArrowUp'||e.key==='ArrowDown'){e.preventDefault();pos=Math.max(0,Math.min(history.length,pos+(e.key==='ArrowUp'?-1:1)));e.currentTarget.value=history[pos]||'';}};
  $('#consoleForm').onsubmit=async e=>{e.preventDefault();const input=$('#consoleCommand'),cmd=input.value.trim();if(!cmd)return;const button=$('button',e.currentTarget);button.disabled=true;history.push(cmd);history=history.slice(-50);pos=history.length;input.value='';let reply='';
   try{const [name,...args]=cmd.split(/\s+/);
    if(name==='help')reply='help · status · players · rooms · reload · announce ข้อความ';
    else if(name==='status'){const s=await api('/api/status');reply=`RUNNING | ผู้เล่น ${s.online} | ห้อง ${s.rooms} | กำลังแข่ง ${s.playing} | เปิดมา ${uptime(s.uptimeSeconds)}`;}
    else if(name==='players'){const p=await api('/api/players?filter=online');reply=`ออนไลน์ ${p.total} คน\n`+p.rows.map(x=>`${x.id}  ${x.nickname||x.username}  ${whereText(x.online)}`).join('\n');}
    else if(name==='rooms')reply=JSON.stringify(await api('/api/rooms'),null,2);
    else if(name==='reload'){await reload(button);reply='ดูผลการรีโหลดจากข้อความแจ้งเตือน';}
    else if(name==='announce'){const text=args.join(' ');if(!text)throw Error('พิมพ์ announce ตามด้วยข้อความ');if(await modal({title:'ส่งประกาศถึงทุกคน?',text,ok:'ส่งประกาศ'}))reply=(await api('/api/announce',{method:'POST',body:{text}})).message;else reply='ยกเลิก';}
    else throw Error('ไม่รู้จักคำสั่งนี้ พิมพ์ help เพื่อดูคำสั่งที่ใช้ได้');
   }catch(error){reply='ERROR: '+error.message;}finally{if(el.isConnected){replies.push(`[${clock(new Date())}] > ${cmd}\n${reply}`);replies=replies.slice(-30);draw();button.disabled=false;input.focus();}}
  };await load();if(el.isConnected)every(3000,load);
 });
})();

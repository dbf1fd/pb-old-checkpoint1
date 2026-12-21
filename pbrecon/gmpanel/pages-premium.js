'use strict';
// GM-authored premium inventory. Search uses the same catalog as the normal GM shop; every product starts as a draft.
(() => {
  const G=window.GM, {$,$$,api,esc,fmt,dt,itemPic,charaHp,toast}=G;
  const hpOf=x=>charaHp({cls:Math.trunc(x.id/100000),hp:x.hp});
  const groups={rifle:'ไรเฟิล',smg:'SMG',sniper:'สไนเปอร์',shotgun:'ลูกซอง',pistol:'ปืนพก',melee:'มีด',throwable:'ระเบิด',character:'ตัวละคร',equipment:'อุปกรณ์',item:'ไอเทม',pack:'แพ็ก'};
  const terms=[[1,'1 วัน'],[3,'3 วัน'],[7,'7 วัน'],[30,'30 วัน'],[0,'ถาวร']];
  const thaiDate=value=>value?new Date(Date.parse(value)+7*3600000).toISOString().slice(0,16):'';
  const inputDate=(g,key)=>g['_'+key]??thaiDate(g.saleWindow?.[key]);
  const saleWindowOf=g=>{
    if(g._startsAt===undefined&&g._endsAt===undefined)return g.saleWindow;
    const start=inputDate(g,'startsAt'),end=inputDate(g,'endsAt');
    if(!start&&!end)return undefined;
    const startsAt=Date.parse(start+':00+07:00'),endsAt=Date.parse(end+':00+07:00');
    if(!Number.isFinite(startsAt)||!Number.isFinite(endsAt)||endsAt<=startsAt)throw new Error(`${g.name}: กำหนดเวลาเริ่มและสิ้นสุดให้ครบ โดยเวลาสิ้นสุดต้องอยู่หลังเวลาเริ่ม`);
    return {startsAt:new Date(startsAt).toISOString(),endsAt:new Date(endsAt).toISOString()};
  };
  G.page('shop/premium',async({el,acts})=>{
    let saved=await api('/api/premium-shop'),rows=structuredClone(saved.goods),enabled=saved.config.enabled,dirty=false,saving=false,alive=true;
    let query='',cls=0,page=0,variant='standard',searchVersion=0,timer,found=[],filter='',category='all';
    G.onPageLeave(()=>{alive=false;clearTimeout(timer);searchVersion++;});
    acts.innerHTML='<span class="hint" data-premium-dirty>บันทึกแล้วมีผลทันที</span><button class="btn go" data-premium-save>บันทึกการตั้งค่า</button>';
    const touch=()=>{dirty=true;$('[data-premium-dirty]',acts).textContent='มีการแก้ไขที่ยังไม่บันทึก';};
    const count=()=>{$('[data-premium-count]',el).textContent=`${fmt(rows.length)} รายการ · เปิดขาย ${fmt(rows.filter(g=>g.enabled).length)} · ฉบับร่าง ${fmt(rows.filter(g=>!g.enabled).length)}`;};
    const rowOf=node=>rows.find(g=>g.id===Number(node.closest('[data-id]').dataset.id));
    function table(){
      const list=rows.filter(g=>(category==='all'||g.group===category)&&(!filter||`${g.name} ${g.id}`.toLowerCase().includes(filter)));
      const host=$('[data-premium-rows]',el);
      host.innerHTML=list.length?`<div class="table-wrap"><table class="pm-table"><thead><tr><th>เปิดขาย</th><th>สินค้า</th><th>แนะนำ</th><th>แบบที่ขาย / ราคาเพชร</th><th>ช่วงเวลาขาย · เวลาไทย (UTC+7)</th><th></th></tr></thead><tbody>${list.map(g=>`<tr data-id="${g.id}">
        <td><label class="pm-sale"><input type="checkbox" data-on ${g.enabled?'checked':''} aria-label="เปิดขาย ${esc(g.name)}"><span>${g.enabled?'ขาย':'ฉบับร่าง'}</span></label></td>
        <td><div class="pm-good">${itemPic(g.id,Math.trunc(g.id/100000))}<div><b>${esc(g.name)}</b><small>${esc(groups[g.group]||'ไอเทม')} · #${g.id}</small>${hpOf(g)}${g.sellable===false?'<small class="pm-warn">ไอเทมนี้ยังไม่พร้อมแสดงในเกม</small>':''}</div></div></td>
        <td><input type="checkbox" data-featured ${g.featured?'checked':''} aria-label="แนะนำ ${esc(g.name)}"></td>
        <td><div class="pm-offers">${g.saleMode==='units'?`${g.prices.map((p,i)=>`<div class="pm-offer"><input data-qty="${i}" type="number" min="1" max="1000000" value="${p.quantity}" aria-label="จำนวนชิ้น"><span>ชิ้น</span><input data-qty-price="${i}" type="number" min="1" max="1000000" value="${p.diamonds||''}" placeholder="เพชร" aria-label="ราคาเพชรตามจำนวน"><span>เพชร</span><button type="button" class="btn sm" data-qty-remove="${i}" aria-label="ลบตัวเลือกจำนวน ${p.quantity} ชิ้น">×</button></div>`).join('')}<button class="btn sm" type="button" data-qty-add>+ เพิ่มจำนวน</button>`:terms.map(([days,label])=>{
          if(days===0&&g.permanent===false)return '';
          const price=g.prices.find(p=>p.days===days&&!p.quantity);
          return `<div class="pm-offer"><label class="pm-term"><input type="checkbox" data-term="${days}" ${price?'checked':''} aria-label="เลือก ${label} สำหรับ ${esc(g.name)}"><span>${label}</span></label><input class="pm-price" type="number" min="1" max="1000000" inputmode="numeric" data-days="${days}" ${price?'':'disabled'} value="${price?.diamonds||''}" placeholder="เพชร" aria-label="ราคา ${label} สำหรับ ${esc(g.name)}"></div>`;
        }).join('')}</div></td>
        <td><div class="pm-schedule"><label>เริ่ม <input type="datetime-local" data-sale-start step="60" value="${esc(inputDate(g,'startsAt'))}" ${saved.scheduledSales?'':'disabled'} aria-label="เวลาเริ่มขาย ${esc(g.name)} (เวลาไทย)"></label><label>ถึง <input type="datetime-local" data-sale-end step="60" value="${esc(inputDate(g,'endsAt'))}" ${saved.scheduledSales?'':'disabled'} aria-label="เวลาสิ้นสุดขาย ${esc(g.name)} (เวลาไทย)"></label><button class="btn sm" type="button" data-sale-clear ${saved.scheduledSales?'':'disabled'} title="ล้างช่วงเวลา ขายตามสวิตช์รายชิ้น" aria-label="ล้างช่วงเวลาขาย ${esc(g.name)}">ล้าง</button></div></td>
        <td><button class="btn sm" type="button" data-remove>นำออก</button></td></tr>`).join('')}</tbody></table></div>`:'<div class="pm-empty">ยังไม่มีรายการในมุมมองนี้ · ค้นหาไอเทมด้านบนแล้วกดเพิ่มได้เลย</div>';
      $$('[data-on]',host).forEach(t=>t.onchange=()=>{rowOf(t).enabled=t.checked;t.nextElementSibling.textContent=t.checked?'ขาย':'ฉบับร่าง';touch();count();});
      $$('[data-featured]',host).forEach(t=>t.onchange=()=>{rowOf(t).featured=t.checked;touch();});
      for(const [selector,key] of [['[data-sale-start]','startsAt'],['[data-sale-end]','endsAt']])$$(selector,host).forEach(t=>t.oninput=()=>{rowOf(t)['_'+key]=t.value;touch();});
      $$('[data-sale-clear]',host).forEach(t=>t.onclick=()=>{const g=rowOf(t);g._startsAt='';g._endsAt='';touch();table();});
      $$('[data-term]',host).forEach(t=>t.onchange=()=>{const g=rowOf(t),days=Number(t.dataset.term);g.prices=g.prices.filter(p=>p.days!==days);if(t.checked)g.prices.push({days,diamonds:0});touch();table();if(t.checked)$(`[data-id="${g.id}"] [data-days="${days}"]`,host)?.focus();});
      $$('[data-days]',host).forEach(t=>t.oninput=()=>{rowOf(t).prices.find(p=>p.days===Number(t.dataset.days)).diamonds=Number(t.value);touch();});
      $$('[data-qty]',host).forEach(t=>t.oninput=()=>{rowOf(t).prices[Number(t.dataset.qty)].quantity=Number(t.value);touch();});
      $$('[data-qty-price]',host).forEach(t=>t.oninput=()=>{rowOf(t).prices[Number(t.dataset.qtyPrice)].diamonds=Number(t.value);touch();});
      $$('[data-qty-add]',host).forEach(t=>t.onclick=()=>{const g=rowOf(t);let quantity=1;while(g.prices.some(p=>p.quantity===quantity))quantity++;g.prices.push({days:0,quantity,diamonds:0});touch();table();});
      $$('[data-qty-remove]',host).forEach(t=>t.onclick=()=>{rowOf(t).prices.splice(Number(t.dataset.qtyRemove),1);touch();table();});
      $$('[data-remove]',host).forEach(t=>t.onclick=()=>{rows=rows.filter(g=>g.id!==rowOf(t).id);touch();table();count();paintResults();});
      count();
    }
    function add(item){
      if(rows.some(g=>g.id===item.id))return;
      rows.push({...item,enabled:false,featured:false,prices:[],saleMode:item.saleMode||'period',permanent:item.permanent??item.group!=='item'});
      touch();table();paintResults();
    }
    // The picker lists the GM item catalogue (/api/catalog, which knows each item's sale-copy group). The sale terms of a product
    // (group, period or units, permanent) stay the server's: the premium catalogue row of the chosen id is read when it is added.
    const seedOf=async id=>{
      const row=(await api(`/api/premium-shop/catalog?q=${id}&cls=0&page=0`)).rows.find(x=>x.id===id);
      if(!row)throw new Error(`ไม่พบไอเทม #${id} ในร้านพรีเมียม`);
      return row;
    };
    function paintResults(){
      $('[data-pm-results]',el).innerHTML=found.length?found.map(item=>{const added=rows.some(g=>g.id===item.id);return `<button type="button" class="pm-candidate" data-add-id="${item.id}" ${added?'disabled':''}>${itemPic(item.id,Math.trunc(item.id/100000))}<span><b>${esc(item.name||item.key)}</b><small>${esc(G.catName(item.cls))} · #${item.id}</small>${hpOf(item)}<em>${added?'เพิ่มแล้ว':'+ เพิ่มสินค้า'}</em></span></button>`;}).join(''):'<p class="hint">ไม่พบไอเทม ลองเปลี่ยนคำค้นหรือหมวด</p>';
      $$('[data-add-id]',el).forEach(b=>b.onclick=async()=>{
        b.disabled=true;
        try{add(await seedOf(Number(b.dataset.addId)));}catch(e){toast(e.message,true);b.disabled=false;}
      });
    }
    // One group of sale copies at a time (the standard items first, a tab per other group), like the give-item picker.
    function paintVariants(counts){
      const bar=$('[data-pm-vars]',el),groups=G.VARIANTS.filter(([k])=>counts?.[k]);
      bar.classList.toggle('hidden',groups.length<2);
      bar.innerHTML=groups.map(([k,label])=>`<button type="button" data-v="${k}" class="${k===variant?'on':''}">${esc(label)} <small>${fmt(counts[k])}</small></button>`).join('');
    }
    // Every hit of the current search; the tabs and pages are cut from it, so they need no new request.
    let hits={key:'',list:[]};
    async function catalogHits(){
      const key=`${query}\n${cls}`;
      if(hits.key===key)return hits.list;
      const get=c=>api(`/api/catalog?q=${encodeURIComponent(query)}&cls=${c}&limit=5000`);
      // the endpoint stops at 5000 rows, so "every category, no search" is read one category at a time
      const lists=!query&&!cls?await Promise.all((saved.classes||[]).map(get)):[await get(cls)];
      const list=lists.flat().sort((a,b)=>Number(!a.name)-Number(!b.name)||a.name.localeCompare(b.name)||a.id-b.id);
      hits={key,list};return list;
    }
    async function search(){
      const version=++searchVersion;found=[];
      $('[data-pm-results]',el).innerHTML='<p class="hint">กำลังค้นหา…</p>';
      try{
        const list=await catalogHits();
        if(!alive||version!==searchVersion)return;
        const kind=i=>i.variant||'standard',counts={};
        for(const i of list)counts[kind(i)]=(counts[kind(i)]||0)+1;
        // the standard items first, or the first group that has any
        if(!counts[variant])variant=counts.standard?'standard':(G.VARIANTS.find(([k])=>counts[k])||G.VARIANTS[0])[0];
        const items=list.filter(i=>kind(i)===variant),size=24,last=Math.max(0,Math.ceil(items.length/size)-1);
        page=Math.min(page,last);found=items.slice(page*size,(page+1)*size);
        paintResults();paintVariants(counts);
        $('[data-pm-pages]',el).textContent=`${fmt(items.length)} รายการ · หน้า ${page+1} / ${last+1}`;
        $('[data-prev]',el).disabled=page===0;$('[data-next]',el).disabled=page>=last;
      }catch(e){if(alive&&version===searchVersion)$('[data-pm-results]',el).textContent=e.message;}
    }
    function draw(){
      el.innerHTML=`<section class="card tp-settings"><div class="row pm-tools"><div class="grow"><h2>ร้านพรีเมียม</h2><p class="hint">เพิ่มสินค้า → เลือกเฉพาะระยะเวลาหรือจำนวนที่ขาย → ตั้งราคาเพชร → ติ๊กเปิดขายเมื่อพร้อม</p></div><label class="pm-shop-switch"><input type="checkbox" data-premium-enabled ${enabled?'checked':''}> เปิดร้านให้ผู้เล่นซื้อ</label></div><p class="hint">เพิ่มสินค้าและบันทึกฉบับร่างได้โดยไม่เปิดขาย ราคาและสถานะขายแยกจากร้านปกติ · <a href="#/shop/boxes">จัดการแพ็กไอเทม</a></p></section>
      <section class="card tp-settings"><h3>ค้นหาและเพิ่มไอเทม</h3><div class="row pm-tools"><label class="search grow"><input type="search" data-catalog-q placeholder="ค้นหาชื่อหรือรหัส เช่น AUG, มีด, 103036" aria-label="ค้นหาไอเทมเพื่อเพิ่ม"></label><select data-catalog-cls aria-label="หมวดไอเทม"><option value="0">ทุกหมวด</option>${(saved.classes||[]).map(c=>`<option value="${c}">${esc(G.catName(c))}</option>`).join('')}</select><button class="btn" type="button" data-add-page>เพิ่มทั้งหมดในหน้านี้</button></div><div class="ib-vars seg hidden" data-pm-vars style="margin-bottom:8px"></div><div class="pm-candidates" data-pm-results></div><div class="row pm-pager"><span class="hint grow" data-pm-pages></span><button class="btn sm" data-prev>ก่อนหน้า</button><button class="btn sm" data-next>ถัดไป</button></div></section>
      <section class="card tp-settings"><div class="row pm-tools"><h3 class="grow">รายการที่เลือก</h3><span class="hint" data-premium-count></span><select data-filter><option value="all">ทุกหมวด</option>${Object.entries(groups).map(([k,v])=>`<option value="${k}">${v}</option>`).join('')}</select><input data-search placeholder="กรองรายการที่เลือก" aria-label="กรองรายการที่เลือก"></div><p class="hint">ติ๊กเฉพาะช่วงที่ต้องการขาย เช่น 7 วันอย่างเดียว หรือ 30 วัน + ถาวร ช่องที่ไม่ติ๊กจะไม่ปรากฏให้ผู้เล่นซื้อ</p><div data-premium-rows></div></section>
      <section class="card tp-ledger"><div class="row"><h3 class="grow">การขายล่าสุด</h3><span class="hint">${fmt(saved.totalSales)} รายการ · ${fmt(saved.totalDiamonds)} เพชร</span></div>${saved.sales.length?`<div class="table-wrap"><table><thead><tr><th>เวลา</th><th>ผู้เล่น</th><th>สินค้า</th><th>แบบที่ซื้อ</th><th>เพชร</th></tr></thead><tbody>${saved.sales.map(s=>`<tr><td>${esc(dt(s.at))}</td><td>${esc(s.nickname)}</td><td>${esc(s.name)}</td><td>${s.quantity?`${fmt(s.quantity)} ชิ้น`:s.days?`${s.days} วัน`:'ถาวร'}</td><td>${fmt(s.diamonds)}</td></tr>`).join('')}</tbody></table></div>`:'<p class="hint">ยังไม่มีการขาย</p>'}</section>`;
      $('[data-premium-enabled]',el).onchange=e=>{enabled=e.target.checked;touch();};
      $('[data-catalog-q]',el).value=query;$('[data-catalog-cls]',el).value=String(cls);
      $('[data-catalog-q]',el).oninput=e=>{query=e.target.value.trim();page=0;variant='standard';clearTimeout(timer);timer=setTimeout(search,250);};
      $('[data-catalog-cls]',el).onchange=e=>{cls=Number(e.target.value);page=0;variant='standard';void search();};
      $('[data-pm-vars]',el).onclick=e=>{const b=e.target.closest('[data-v]');if(b&&b.dataset.v!==variant){variant=b.dataset.v;page=0;void search();}};
      $('[data-prev]',el).onclick=()=>{page=Math.max(0,page-1);void search();};$('[data-next]',el).onclick=()=>{page++;void search();};
      $('[data-add-page]',el).onclick=async e=>{
        const button=e.currentTarget,todo=found.filter(item=>!rows.some(g=>g.id===item.id));
        if(!todo.length)return toast('เพิ่มครบทุกชิ้นในหน้านี้แล้ว');
        button.disabled=true;
        try{for(const seed of await Promise.all(todo.map(item=>seedOf(item.id))))add(seed);toast('เพิ่มไว้เป็นฉบับร่างแล้ว');}
        catch(err){toast(err.message,true);}finally{button.disabled=false;}
      };
      $('[data-filter]',el).value=category;$('[data-filter]',el).onchange=e=>{category=e.target.value;table();};
      $('[data-search]',el).value=filter;$('[data-search]',el).oninput=e=>{filter=e.target.value.trim().toLowerCase();table();};
      table();void search();
      const scheduleHint=document.createElement('p');scheduleHint.className='hint';scheduleHint.textContent=saved.scheduledSales?'ตั้งวัน–เวลาเริ่มและสิ้นสุดเพื่อจำกัดช่วงขายและแสดงนับถอยหลังในเกม · เว้นว่างทั้งคู่ = ไม่จำกัดเวลา · ตารางเลื่อนแนวนอนได้':'ช่องตั้งเวลารออัปเดตเซิร์ฟเวอร์ · ยังแก้ราคาและรายการสินค้าได้ตามเดิม';$('[data-premium-rows]',el).before(scheduleHint);
    }
    $('[data-premium-save]',acts).onclick=async e=>{
      if(saving||!dirty)return;
      const invalid=rows.find(g=>g.enabled&&(!g.prices.length||g.prices.some(p=>!Number.isSafeInteger(p.diamonds)||p.diamonds<=0)));
      if(invalid)return toast(`${invalid.name}: ตั้งราคาให้แบบที่เลือกก่อนเปิดขาย หรือปิดสวิตช์รายชิ้นเพื่อบันทึกฉบับร่าง`,true);
      let goods;
      try{goods=rows.map(g=>({id:g.id,enabled:g.enabled,featured:g.featured,prices:g.prices,...(saved.scheduledSales?{saleWindow:saleWindowOf(g)}:{})}));}catch(err){return toast(err.message,true);}
      saving=true;el.inert=true;e.currentTarget.disabled=true;
      try{
        await api('/api/premium-shop',{method:'POST',body:{revision:saved.revision,config:{enabled,goods}}});
        saved=await api('/api/premium-shop');if(!alive)return;rows=structuredClone(saved.goods);enabled=saved.config.enabled;dirty=false;draw();$('[data-premium-dirty]',acts).textContent='บันทึกแล้ว';toast('บันทึกแล้ว · ใช้เฉพาะสินค้าและแบบที่เลือก');
      }catch(err){toast(err.message,true);}finally{saving=false;el.inert=false;const button=$('[data-premium-save]',acts);if(button)button.disabled=false;}
    };
    draw();
  });
})();

'use strict';
// [RECRIADO] Live PB telemetry chart. Samples are real; rAF animates their presentation only.
// No chart dependencies, synthetic readings, or animation work while hidden/paused/detached.
(() => {
 const METRICS = {
  cpu: {label:'CPU',title:'Process CPU',unit:'%',color:'#7baff8',floor:1},
  rssMB: {label:'Memory',title:'Process memory',unit:'MB',color:'#a99af4',floor:16},
  loopMs: {label:'Latency',title:'Event loop delay',unit:'ms',color:'#67cbbb',floor:10},
  online: {label:'Players',title:'Online players',unit:'คน',color:'#dfb675',floor:1}
 };
 const time = at => new Date(at).toLocaleTimeString('th-TH',{hour:'2-digit',minute:'2-digit',second:'2-digit'});
 const number = (n,key) => n.toLocaleString('en-US',{minimumFractionDigits:key==='online'?0:1,maximumFractionDigits:key==='online'?1:Math.abs(n)<1?2:1});
 function cleanSamples(input,key) {
  const byTime=new Map();
  for(const s of input||[]) { const at=Date.parse(s.at); if(Number.isFinite(at)&&Number.isFinite(s[key])&&s[key]>=0)byTime.set(at,{...s,t:at}); }
  return [...byTime.values()].sort((a,b)=>a.t-b.t).slice(-180);
 }
 function stats(rows,key) {
  const values=rows.map(s=>s[key]).sort((a,b)=>a-b);
  return values.length?{last:rows.at(-1)[key],min:values[0],max:values.at(-1),avg:values.reduce((a,b)=>a+b,0)/values.length,p95:values[Math.ceil(values.length*.95)-1]}:null;
 }
 function axisMax(value,floor) {
  const raw=Math.max(value*1.15,floor),power=10**Math.floor(Math.log10(raw/4));
  const step=[1,2,2.5,5,10].map(n=>n*power).find(n=>n>=raw/4)||10*power;
  return Math.ceil(raw/step)*step;
 }
 // Monotone cubic Hermite interpolation: no peaks or negative values invented by curve overshoot.
 function linePath(points,step=false) {
  if(!points.length)return '';
  const f=n=>Number(n.toFixed(2));
  let path=`M${f(points[0].x)},${f(points[0].y)}`;
  if(step) { for(let i=1;i<points.length;i++)path+=`H${f(points[i].x)}V${f(points[i].y)}`; return path; }
  const slopes=points.slice(1).map((p,i)=>(p.y-points[i].y)/Math.max(.001,p.x-points[i].x));
  const tangents=points.map((_,i)=>i===0?slopes[0]||0:i===points.length-1?slopes[i-1]:slopes[i-1]*slopes[i]<=0?0:2/(1/slopes[i-1]+1/slopes[i]));
  slopes.forEach((d,i)=>{if(d===0){tangents[i]=tangents[i+1]=0;return;}const length=Math.hypot(tangents[i]/d,tangents[i+1]/d);if(length>3){tangents[i]*=3/length;tangents[i+1]*=3/length;}});
  for(let i=1;i<points.length;i++){const a=points[i-1],b=points[i],dx=(b.x-a.x)/3;path+=`C${f(a.x+dx)},${f(a.y+tangents[i-1]*dx)} ${f(b.x-dx)},${f(b.y-tangents[i]*dx)} ${f(b.x)},${f(b.y)}`;}
  return path;
 }
 const math={cleanSamples,stats,axisMax,linePath};
 globalThis.PBPerformanceMath=math;
 if(typeof document==='undefined')return;
 let serial=0;
 class PerformanceChart {
  constructor(host,{key='cpu',compact=false,selectable=true}={}) {
   this.host=host;this.key=key;this.compact=compact;this.range=300000;this.samples=[];this.paused=false;this.stale=false;this.frame=0;this.dead=false;this.index=null;this.geometry=null;
   this.uid=`perf-${++serial}`;this.motion=matchMedia('(prefers-reduced-motion: reduce)');
   host.classList.add('perf-chart');if(compact)host.classList.add('perf-compact');
   host.innerHTML=`<div class="perf-toolbar">${selectable?`<div class="perf-tabs" role="group" aria-label="ข้อมูลบนกราฟ">${Object.entries(METRICS).map(([k,m])=>`<button type="button" data-metric="${k}" aria-pressed="${k===key}"><i style="--series:${m.color}"></i>${m.label}</button>`).join('')}</div>`:`<span class="perf-series-label"></span>`}<div class="perf-actions"><div class="perf-ranges" role="group" aria-label="ช่วงเวลา">${[1,5,15].map(m=>`<button type="button" data-range="${m}" aria-pressed="${m===5}">${m}m</button>`).join('')}</div><button type="button" class="perf-pause" aria-label="พักกราฟ" aria-pressed="false" title="พักกราฟ"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M8 5v14M16 5v14"/></svg></button>${compact?'':'<button type="button" class="perf-export" title="ดาวน์โหลด CSV ของช่วงที่เลือก" aria-label="ดาวน์โหลดข้อมูล CSV"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3v12m-5-5 5 5 5-5M5 16v5h14v-5"/></svg></button>'}</div></div>
    <div class="perf-headline"><div><span class="perf-metric-title"></span><div class="perf-current"><strong>—</strong><span></span><small class="perf-delta"></small></div></div><span class="perf-live"><i></i><span>รอข้อมูล</span></span></div>
    <div class="perf-plot" tabindex="0" role="img" aria-label="กราฟประสิทธิภาพ กดลูกศรซ้ายขวาเพื่อดูค่ารายจุด"><svg class="perf-svg" aria-hidden="true"><defs><linearGradient id="${this.uid}-fill" x1="0" x2="0" y1="0" y2="1"><stop offset="0" stop-color="var(--series)" stop-opacity=".24"/><stop offset="1" stop-color="var(--series)" stop-opacity=".015"/></linearGradient></defs><g class="perf-grid"></g><path class="perf-area" fill="url(#${this.uid}-fill)"/><path class="perf-line"/><line class="perf-average"/><text class="perf-average-label">AVG</text><circle class="perf-halo" r="8"/><circle class="perf-end" r="3.5"/><g class="perf-crosshair" visibility="hidden"><line/><circle r="4"/></g></svg><div class="perf-tooltip" hidden><span></span><strong></strong><small></small></div><div class="perf-empty">กำลังเก็บข้อมูลเซิร์ฟเวอร์…</div></div>
    <div class="perf-statistics">${[['avg','ค่าเฉลี่ย'],['max','สูงสุด'],['p95','P95'],['min','ต่ำสุด']].map(([k,label])=>`<div><span title="${k==='p95'?'95% ของตัวอย่างมีค่าไม่เกินค่านี้':label}">${label}</span><b data-stat="${k}">—</b></div>`).join('')}</div><div class="perf-foot"><span class="perf-sample-info">ยังไม่มีตัวอย่าง</span><span>ข้อมูลทุก 5 วินาที</span></div><span class="perf-a11y" aria-live="polite"></span>`;
   this.q=s=>host.querySelector(s);this.plot=this.q('.perf-plot');this.svg=this.q('.perf-svg');
   this.events=new AbortController();const opts={signal:this.events.signal};
   host.addEventListener('click',e=>{
    const metric=e.target.closest('[data-metric]'),range=e.target.closest('[data-range]');
    if(metric){this.key=metric.dataset.metric;this.index=null;this.geometry=null;this.render(true);}
    if(range){this.range=Number(range.dataset.range)*60000;this.index=null;this.render(true);}
    if(e.target.closest('.perf-pause')){this.paused=!this.paused;this.host.classList.toggle('is-paused',this.paused);this.q('.perf-pause').setAttribute('aria-pressed',String(this.paused));this.q('.perf-pause').setAttribute('aria-label',this.paused?'อัปเดตกราฟต่อ':'พักกราฟ');this.q('.perf-pause').title=this.paused?'อัปเดตกราฟต่อ':'พักกราฟ';if(this.paused){cancelAnimationFrame(this.frame);this.render(false);}else{this.samples=this.pending||this.samples;this.render(true);}}
    if(e.target.closest('.perf-export'))this.export();
   },opts);
   this.plot.addEventListener('pointermove',e=>{const box=this.plot.getBoundingClientRect();this.selectAt(e.clientX-box.left);},opts);
   this.plot.addEventListener('pointerdown',e=>{const box=this.plot.getBoundingClientRect();this.selectAt(e.clientX-box.left);},opts);
   this.plot.addEventListener('pointerleave',e=>{if(e.pointerType!=='touch')this.hideTooltip();},opts);
   this.plot.addEventListener('blur',()=>this.hideTooltip(),opts);
   this.plot.addEventListener('keydown',e=>{if(!this.rows?.length)return;if(['ArrowLeft','ArrowRight','Home','End','Escape'].includes(e.key)){e.preventDefault();if(e.key==='Escape'){this.hideTooltip();return;}const i=this.index??this.rows.length-1;this.index=e.key==='Home'?0:e.key==='End'?this.rows.length-1:Math.max(0,Math.min(this.rows.length-1,i+(e.key==='ArrowLeft'?-1:1)));this.tooltip(true);}},opts);
   document.addEventListener('visibilitychange',()=>{if(document.hidden)cancelAnimationFrame(this.frame);else this.render(false);},opts);
   this.motion.addEventListener('change',()=>this.render(false),opts);
   this.observer=new ResizeObserver(()=>this.render(false));this.observer.observe(this.plot);
   this.render(false);
  }
  setData(data) {if(this.dead)return;this.stale=false;this.pending=data.samples||[];if(!this.paused)this.samples=this.pending;this.render(!this.paused);}
  setStale() {this.stale=true;this.updateStatus();}
  updateStatus() {const age=this.rows?.length?Date.now()-this.rows.at(-1).t:0;const old=this.stale||age>15000;this.host.classList.toggle('is-stale',old);this.q('.perf-live span').textContent=this.paused?'PAUSED':old?'ข้อมูลล่าสุด · ขาดการเชื่อมต่อ':this.rows?.length?'LIVE':'รอข้อมูล';}
  render(animate) {
   if(this.dead||!this.host.isConnected)return;cancelAnimationFrame(this.frame);
   const meta=METRICS[this.key], all=cleanSamples(this.samples,this.key),end=all.at(-1)?.t||Date.now();
   this.rows=all.filter(s=>s.t>=end-this.range);const rows=this.rows,summary=stats(rows,this.key);this.summary=summary;
   this.host.style.setProperty('--series',meta.color);
   this.q('.perf-metric-title').textContent=meta.title;
   if(this.q('.perf-series-label'))this.q('.perf-series-label').textContent=meta.label;
   this.q('.perf-current strong').textContent=summary?number(summary.last,this.key):'—';this.q('.perf-current > span').textContent=meta.unit;
   const diff=rows.length>1?rows.at(-1)[this.key]-rows.at(-2)[this.key]:null;
   this.q('.perf-delta').textContent=diff===null?'':`${diff>0?'↗ +':diff<0?'↘ ':''}${number(diff,this.key)} ${meta.unit} จากจุดก่อน`;
   this.host.querySelectorAll('[data-metric]').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.metric===this.key)));
   this.host.querySelectorAll('[data-range]').forEach(b=>b.setAttribute('aria-pressed',String(Number(b.dataset.range)*60000===this.range)));
   this.host.querySelectorAll('[data-stat]').forEach(b=>b.textContent=summary?`${number(summary[b.dataset.stat],this.key)} ${meta.unit}`:'—');
   this.q('.perf-sample-info').textContent=rows.length?`${rows.length} ตัวอย่าง · ${time(rows[0].t)} – ${time(end)}`:'ตัวอย่างแรกจะพร้อมภายใน 5 วินาที';
   this.q('.perf-empty').hidden=!!rows.length;this.updateStatus();
   if(this.q('.perf-export'))this.q('.perf-export').disabled=!rows.length;
   const w=this.plot.clientWidth,h=this.plot.clientHeight;
   if(w<1||h<1||document.hidden)return;
   const left=6,right=w<420?45:58,top=14,bottom=h-30,plotW=w-left-right;
   const start=rows.length?Math.min(rows[0].t,end-30000):end-this.range, span=Math.max(1,end-start);
   const scaleMax=axisMax(summary?.max||0,meta.floor),max=this.key==='online'?Math.ceil(scaleMax):scaleMax,x=t=>left+(t-start)/span*plotW,y=v=>bottom-v/max*(bottom-top);
   this.svg.setAttribute('viewBox',`0 0 ${w} ${h}`);
   const ticks=this.key==='online'?[...new Set(Array.from({length:5},(_,i)=>Math.round(i*max/4)))]:[0,.25,.5,.75,1].map(t=>t*max);
   this.q('.perf-grid').innerHTML=ticks.map(v=>`<line x1="${left}" x2="${w-right}" y1="${y(v)}" y2="${y(v)}"/><text x="${w-right+12}" y="${y(v)+4}">${number(v,this.key)}</text>`).join('')+[0,.5,1].map(t=>`<text x="${left+t*plotW}" y="${h-6}" text-anchor="${t===0?'start':t===1?'end':'middle'}">${time(start+t*span)}</text>`).join('');
   const average=this.q('.perf-average');average.setAttribute('x1',left);average.setAttribute('x2',w-right);average.setAttribute('y1',y(summary?.avg||0));average.setAttribute('y2',y(summary?.avg||0));average.style.display=summary?'':'none';
   const label=this.q('.perf-average-label');label.setAttribute('x',left+4);label.setAttribute('y',Math.max(top+8,y(summary?.avg||0)-6));label.style.display=summary?'':'none';
   const target=rows.map(s=>({x:x(s.t),y:y(s[this.key]),t:s.t})),old=this.geometry;
   const changed=old?.length>0&&target.length>0&&(old.at(-1).t!==target.at(-1).t||old.at(-1).y!==target.at(-1).y||old.length!==target.length);
   this.geometry=target;this.bounds={left,right,top,bottom,w,h,x,y};
   this.plot.setAttribute('aria-label',`${meta.title}: ${summary?number(summary.last,this.key):'ยังไม่มีข้อมูล'} ${meta.unit} กดลูกศรซ้ายขวาดูค่ารายจุด`);
   this.hideTooltip();
   const paint=points=>{
    const segments=[];let segment=[];
    points.forEach((p,i)=>{if(i&&p.t-points[i-1].t>12500){segments.push(segment);segment=[];}segment.push(p);});if(segment.length)segments.push(segment);
    this.q('.perf-line').setAttribute('d',segments.map(s=>linePath(s,this.key==='online')).join(''));
    this.q('.perf-area').setAttribute('d',segments.map(s=>`${linePath(s,this.key==='online')}L${s.at(-1).x},${bottom}L${s[0].x},${bottom}Z`).join(''));
    for(const selector of ['.perf-end','.perf-halo']){const dot=this.q(selector);dot.style.display=points.length?'':'none';if(points.length){dot.setAttribute('cx',points.at(-1).x);dot.setAttribute('cy',points.at(-1).y);}}
   };
   if(!animate||!changed||this.paused||this.motion.matches){paint(target);return;}
   const previous=new Map(old.map(p=>[p.t,p])),from=target.map(p=>previous.get(p.t)||old.at(-1)),began=performance.now();
   const frame=now=>{if(this.dead||!this.host.isConnected||document.hidden)return;const progress=Math.min(1,(now-began)/850),ease=1-(1-progress)**3;paint(target.map((p,i)=>({...p,x:from[i].x+(p.x-from[i].x)*ease,y:from[i].y+(p.y-from[i].y)*ease})));if(progress<1)this.frame=requestAnimationFrame(frame);};
   this.frame=requestAnimationFrame(frame);
  }
  selectAt(x) {if(!this.geometry?.length)return;let nearest=0;this.geometry.forEach((p,i)=>{if(Math.abs(p.x-x)<Math.abs(this.geometry[nearest].x-x))nearest=i;});this.index=nearest;this.tooltip(false);}
  tooltip(announce) {
   if(this.index===null||!this.rows?.[this.index]||!this.bounds)return;
   // Hover shows the exact sample, not an interpolated reading.
   const s=this.rows[this.index],p=this.geometry[this.index],m=METRICS[this.key],b=this.bounds,tip=this.q('.perf-tooltip'),cross=this.q('.perf-crosshair');
   cross.setAttribute('visibility','visible');const line=cross.querySelector('line');for(const [k,v] of Object.entries({x1:p.x,x2:p.x,y1:b.top,y2:b.bottom}))line.setAttribute(k,v);const dot=cross.querySelector('circle');dot.setAttribute('cx',p.x);dot.setAttribute('cy',p.y);
   tip.hidden=false;tip.querySelector('span').textContent=time(s.t);tip.querySelector('strong').textContent=`${number(s[this.key],this.key)} ${m.unit}`;tip.querySelector('small').textContent=m.title;
   tip.style.left=`${Math.max(4,Math.min(b.w-tip.offsetWidth-4,p.x+16))}px`;tip.style.top=`${Math.max(4,Math.min(b.h-tip.offsetHeight-32,p.y-55))}px`;
   if(announce)this.q('.perf-a11y').textContent=`${time(s.t)} ${m.title} ${number(s[this.key],this.key)} ${m.unit}`;
  }
  hideTooltip(){this.index=null;this.q('.perf-tooltip').hidden=true;this.q('.perf-crosshair').setAttribute('visibility','hidden');}
  export() {
   if(!this.rows?.length)return;
   const columns=['at','cpu','rssMB','heapMB','loopMs','online','rooms'];
   const csv=[columns.join(','),...this.rows.map(s=>columns.map(k=>s[k]).join(','))].join('\r\n');
   const url=URL.createObjectURL(new Blob([csv],{type:'text/csv;charset=utf-8'})),a=document.createElement('a');a.href=url;a.download=`pb-performance-${new Date().toISOString().replace(/[:.]/g,'-')}.csv`;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
  }
  destroy(){this.dead=true;cancelAnimationFrame(this.frame);this.events.abort();this.observer.disconnect();}
 }
 globalThis.PBPerformanceChart=PerformanceChart;
})();

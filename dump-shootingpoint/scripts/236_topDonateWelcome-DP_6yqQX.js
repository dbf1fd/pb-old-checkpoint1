import{ap as q}from"./pb-base-DU9MaEu8.js";import{r as U,s as F}from"./heroRank-BOQQO3W2.js";import{e as R}from"./assets-GKPPOp-c.js";import{b as y}from"./language-AXrBy8oO.js";import{M as V}from"./qualityTier-BFvRRhyR.js";const r=e=>+e.toFixed(2),T=e=>e*Math.PI/180;function b(e,t,s,a,l=5,i=-90){let o="";for(let d=0;d<l*2;d++){const n=d%2?a:s,p=T(i+d*180/l);o+=`${d?"L":"M"}${r(e+n*Math.cos(p))} ${r(t+n*Math.sin(p))}`}return o+"Z"}const $=(e,t=!0)=>`<linearGradient id="${e}" x1="0" y1="0" x2="${t?0:1}" y2="${t?1:0}">
  <stop offset="0" style="stop-color:var(--m1)"/><stop offset=".32" style="stop-color:var(--m2)"/><stop offset=".56" style="stop-color:var(--m3)"/>
  <stop offset=".78" style="stop-color:var(--m2)"/><stop offset="1" style="stop-color:var(--m4)"/></linearGradient>`,A=e=>`<radialGradient id="${e}" cx=".5" cy=".36" r=".72"><stop offset="0" style="stop-color:var(--deep1)"/><stop offset="1" style="stop-color:var(--deep2)"/></radialGradient>`;function C(e,t,s){const a=t===5?"M10 64 L6 24 L20 42 L33 14 L47 40 L60 4 L73 40 L87 14 L100 42 L114 24 L110 64 Z":"M14 64 L8 26 L34 44 L60 8 L86 44 L112 26 L106 64 Z",l=t===5?[[6,24],[33,14],[60,4],[87,14],[114,24]]:[[8,26],[60,8],[112,26]];return`<svg class="tdw-crown" viewBox="-2 -4 124 78" style="${s}" aria-hidden="true"><defs>${$(`${e}k`)}</defs>
    <path d="${a}" fill="url(#${e}k)" stroke="var(--m4)" stroke-width="2.5" stroke-linejoin="round"/>
    <path d="M24 50 L96 50" stroke="var(--m1)" stroke-width="1.5" opacity=".6"/>
    <rect x="8" y="56" width="104" height="13" rx="3" fill="url(#${e}k)" stroke="var(--m4)" stroke-width="2.5"/>
    ${l.map(([i,o])=>`<circle cx="${i}" cy="${o}" r="5" class="tdw-gem" stroke="var(--m4)" stroke-width="1.5"/>`).join("")}
    <circle cx="36" cy="62.5" r="3.4" class="tdw-gem tdw-gem-b"/><circle cx="60" cy="62.5" r="4.2" class="tdw-gem"/><circle cx="84" cy="62.5" r="3.4" class="tdw-gem tdw-gem-b"/>
  </svg>`}const B=(e,t)=>`<svg class="tdw-crown" viewBox="0 0 60 60" style="${t}" aria-hidden="true"><defs>${$(`${e}k`)}</defs>
  <path d="${b(30,31.5,28,12)}" fill="url(#${e}k)" stroke="var(--m4)" stroke-width="2.5" stroke-linejoin="round"/>
  <path d="${b(30,31.5,15,6.5)}" fill="var(--m1)" opacity=".45"/></svg>`;function D(e,t,s,a,l,i){const n=c=>[e+a*s*Math.cos(T(c)),t+s*Math.sin(T(c))],[p,m]=n(84),[u,k]=n(-46);let w="";for(let c=0;c<l;c++){const h=c/(l-1),f=84+-130*h,[x,g]=n(f),L=a===1?f-90:270-f,v=1-h*.38;for(const M of[-36,36])w+=`<ellipse rx="${r(14*v)}" ry="${r(5.2*v)}" transform="translate(${r(x)} ${r(g)}) rotate(${r(L+M*a)}) translate(${r(12*v)} 0)"/>`}return`<g class="tdw-laurel" fill="url(#${i})" stroke="var(--m4)" stroke-width="1.1">
    <path d="M${r(p)} ${r(m)} A${s} ${s} 0 0 ${a===1?0:1} ${r(u)} ${r(k)}" fill="none" stroke="url(#${i})" stroke-width="3"/>${w}</g>`}function P(e,t,s,a){const l=(c,h)=>`M0 0 C${r(c*.28)} ${r(-h)} ${r(c*.78)} ${r(-h*.9)} ${r(c)} 0 C${r(c*.76)} ${r(h*.55)} ${r(c*.3)} ${r(h*.62)} 0 0Z`,i=c=>[s*.62*c,-s*.42*c+s*.16*c*c],o=(c,h,f,x,g,L,v,M,G,N)=>{let W="";for(let E=c-1;E>=0;E--){const S=c===1?1:E/(c-1),Z=v+(M-v)*S,[O,j]=i(Z),H=h+(f-h)*S,I=x+(g-x)*S;W+=`<path class="${G}" d="${l(H,L)}" transform="translate(${r(O)} ${r(j)}) rotate(${r(I)})" fill="url(#${N})" stroke="var(--m4)" stroke-width="1.3"/>`}return W};let d=o(10,s*.4,s*.62,80,-14,10,.08,1,"tdw-feather",`${e}w`);t>=2&&(d+=o(8,s*.25,s*.38,70,-6,9,.1,.9,"tdw-feather tdw-feather-2",`${e}x`)),t>=3&&(d+=o(7,s*.13,s*.2,58,4,7.5,.08,.78,"tdw-feather tdw-feather-3",`${e}w`));const[n,p]=i(1);d+=`<path d="M0 0 Q${r(n*.55)} ${r(p*1.15)} ${r(n)} ${r(p)}" fill="none" stroke="var(--m1)" stroke-width="4.5" stroke-linecap="round" opacity=".9"/>`;const m=-14,u=-s*.5,k=s*1.3,w=s;return`<svg class="tdw-wing" viewBox="${r(m)} ${r(u)} ${r(k)} ${r(w)}" style="${a};width:${r(k)}px;height:${r(w)}px;--ox:${r(-m)}px;--oy:${r(-u)}px" aria-hidden="true">
    <defs>${$(`${e}w`)}${$(`${e}x`,!1)}</defs>${d}</svg>`}const z=e=>["","1ST","2ND","3RD"][e];function _(e,t){let s="";for(let a=0;a<e;a++){const l=(a*37+11)%100,i=(a*53+29)%100,o=a*.37%2.4,d=.55+a*7%5*.12;s+=`<i class="${t}" style="left:${l}%;top:${i}%;animation-delay:${r(o)}s;--s:${r(d)}"></i>`}return s}const K={A:(e,t)=>`<div class="tdw-a">
    <div class="tdw-rays"></div><div class="tdw-halo"></div>
    <div class="tdw-sparks">${_(e.place===1?16:e.place===2?10:6,"tdw-spark")}</div>
    <div class="tdw-crest-box">
      <svg class="tdw-crest" viewBox="0 0 260 300" aria-hidden="true"><defs>${$(`${t}m`)}${$(`${t}h`,!1)}${A(`${t}d`)}</defs>
        ${D(130,178,104,-1,9,`${t}m`)}${D(130,178,104,1,9,`${t}m`)}
        <circle cx="130" cy="178" r="84" fill="url(#${t}m)" stroke="var(--m4)" stroke-width="3"/>
        <circle cx="130" cy="178" r="71" fill="url(#${t}d)" stroke="var(--m1)" stroke-width="2" stroke-opacity=".7"/>
        <circle cx="130" cy="178" r="63" fill="none" stroke="url(#${t}h)" stroke-width="1.5" stroke-dasharray="3 5" opacity=".8"/>
        <text x="130" y="213" text-anchor="middle" class="tdw-num" fill="url(#${t}m)" stroke="var(--m4)" stroke-width="2">${e.place}</text>
      </svg>
      <i class="tdw-crest-shine"></i>
      ${e.place===1?C(t,5,"left:70px;top:18px;width:120px"):e.place===2?C(t,3,"left:88px;top:47px;width:84px"):B(t,"left:102px;top:40px;width:56px")}
    </div>
    <div class="tdw-ribbon"><i class="tdw-ribbon-tail tdw-ribbon-l"></i><i class="tdw-ribbon-tail tdw-ribbon-r"></i>
      <div class="tdw-ribbon-face"><span class="tdw-who"><span data-rank></span><b class="tdw-nick"></b></span></div></div>
    <div class="tdw-lines"><b class="tdw-title"></b><span class="tdw-dot"></span><span class="tdw-entered"></span><span class="tdw-clan"></span></div>
    <div class="tdw-thanks"></div>
  </div>`,B:(e,t)=>`<div class="tdw-b">
    <div class="tdw-b-plate">
      <i class="tdw-hazard tdw-hazard-top"></i><i class="tdw-hazard tdw-hazard-bottom"></i><i class="tdw-b-sweep"></i>
      <div class="tdw-b-place"><b>${e.place}</b><em>${z(e.place)}</em></div>
      <div class="tdw-b-text">
        <div class="tdw-b-kicker"><span class="tdw-kicker"></span><i></i><span class="tdw-title"></span></div>
        <div class="tdw-who"><span data-rank></span><b class="tdw-nick"></b></div>
        <div class="tdw-b-foot"><span class="tdw-entered"></span><span class="tdw-clan"></span></div>
        <div class="tdw-thanks"></div>
      </div>
    </div>
    <div class="tdw-b-medal"><i class="tdw-b-shock"></i>
      <svg viewBox="0 0 160 250" aria-hidden="true"><defs>${$(`${t}m`)}${A(`${t}d`)}
        <clipPath id="${t}c"><path d="M42 0H118V96L80 118L42 96Z"/></clipPath></defs>
        <g clip-path="url(#${t}c)"><rect x="40" y="0" width="80" height="120" class="tdw-ribbon-base"/>
          <rect x="52" y="0" width="9" height="120" class="tdw-ribbon-stripe"/><rect x="99" y="0" width="9" height="120" class="tdw-ribbon-stripe"/>
          <rect x="73" y="0" width="14" height="120" class="tdw-ribbon-core"/><rect x="40" y="0" width="80" height="120" fill="url(#${t}d)" opacity=".25"/></g>
        <path d="M42 0H118V96L80 118L42 96Z" fill="none" stroke="#0009" stroke-width="2"/>
        <circle cx="80" cy="124" r="9" fill="none" stroke="url(#${t}m)" stroke-width="5"/>
        <path d="${b(80,184,64,e.place===1?50:e.place===2?53:56,e.place===1?16:e.place===2?12:8,-90)}" fill="url(#${t}m)" stroke="var(--m4)" stroke-width="2.5" stroke-linejoin="round"/>
        <circle cx="80" cy="184" r="41" fill="url(#${t}d)" stroke="var(--m1)" stroke-width="2"/>
        <path d="${b(80,184,37,15)}" fill="var(--m2)" opacity=".16"/>
        <text x="80" y="207" text-anchor="middle" class="tdw-num" fill="url(#${t}m)" stroke="var(--m4)" stroke-width="1.6">${e.place}</text>
      </svg></div>
  </div>`,C:e=>`<div class="tdw-c">
    <div class="tdw-c-band"><i class="tdw-c-edge tdw-c-edge-top"></i><i class="tdw-c-edge tdw-c-edge-bottom"></i>
      <div class="tdw-c-streaks">${Array.from({length:e.place===1?7:e.place===2?5:4},(t,s)=>`<i style="top:${10+s*12}%;animation-delay:${r(.3+s*.21)}s"></i>`).join("")}</div></div>
    <div class="tdw-c-num"><b>${e.place}</b><small>${z(e.place)}</small></div>
    <div class="tdw-c-body">
      <div class="tdw-c-kicker"><span class="tdw-kicker"></span><i></i><span class="tdw-title"></span></div>
      <div class="tdw-who"><span data-rank></span><b class="tdw-nick"></b></div>
      <div class="tdw-c-foot"><span class="tdw-entered"></span><span class="tdw-clan"></span></div>
      <div class="tdw-thanks"></div>
    </div>
  </div>`,D:(e,t)=>{const s=e.place===1?290:e.place===2?250:215,a=4-e.place,l=46,i=136,o=14,d=s*.5;return`<div class="tdw-d">
    <div class="tdw-d-pillar"></div><div class="tdw-halo"></div>
    <div class="tdw-embers">${_(e.place===1?18:e.place===2?12:8,"tdw-ember")}</div>
    <div class="tdw-d-emblem">
      ${P(`${t}r`,a,s,`left:${390+l-o}px;top:${r(i-d)}px`)}
      <div class="tdw-wing-mirror" style="left:${r(390-l+o-s*1.3)}px;top:${r(i-d)}px;width:${r(s*1.3)}px;height:${s}px">${P(`${t}l`,a,s,"left:0;top:0")}</div>
      <svg class="tdw-shield" viewBox="-75 -142 150 234" aria-hidden="true"><defs>${$(`${t}m`)}${A(`${t}d`)}</defs>
        <path d="M0 -84 L66 -60 L62 8 C56 50 28 72 0 86 C-28 72 -56 50 -62 8 L-66 -60 Z" fill="url(#${t}m)" stroke="var(--m4)" stroke-width="3" stroke-linejoin="round"/>
        <path d="M0 -70 L52 -51 L49 6 C44 40 22 58 0 70 C-22 58 -44 40 -49 6 L-52 -51 Z" fill="url(#${t}d)" stroke="var(--m1)" stroke-width="1.6" stroke-opacity=".7"/>
        <text x="0" y="36" text-anchor="middle" class="tdw-num" fill="url(#${t}m)" stroke="var(--m4)" stroke-width="2">${e.place}</text>
      </svg>
      ${e.place===1?C(t,5,"left:342px;top:2px;width:96px"):e.place===2?B(t,"left:367px;top:16px;width:46px"):""}
    </div>
    <div class="tdw-d-plate"><div class="tdw-d-kicker"><span class="tdw-kicker"></span><i></i><span class="tdw-title"></span></div>
      <div class="tdw-who"><span data-rank></span><b class="tdw-nick"></b></div>
      <div class="tdw-d-foot"><span class="tdw-entered"></span><span class="tdw-clan"></span></div></div>
    <div class="tdw-thanks"></div>
  </div>`}};function Q(e,t){return`<div class="tdw-backdrop"></div><div class="tdw-stage">${K[e.style](e,t)}</div>`}const X={A:[620,450],B:[880,300],C:[1e3,290],D:[780,440]};function Y(e,t,s){const[a,l]=X[e],i=Math.min(t*.94/a,s*.86/l,Math.max(.8,Math.min(t/1280,s/720)*1.05));return Math.max(.3,Math.min(1.3,+i.toFixed(3)))}const J={1:8e3,2:7e3,3:6500},tt=700,et=4;let st=0;function at(e){const t=document.createElement("i");return t.className="tdw-rank",t.style.cssText=U(e,F(34)),t}function rt(e){return{kicker:"TOP DONATE",title:y(`ผู้สนับสนุนอันดับ ${e.place}`,`No.${e.place} Supporter`,`Pendukung No.${e.place}`),entered:y("เข้าสู่เซิร์ฟเวอร์แล้ว","has entered the server","telah masuk ke server"),thanks:y("ขอบคุณที่ร่วมสนับสนุนเซิร์ฟเวอร์ของเรา","Thank you for supporting our server","Terima kasih telah mendukung server kami")}}function dt(e){e.querySelectorAll(".tdw-nick").forEach(t=>{const s=t.closest(".tdw-who");if(!s)return;t.style.fontSize="";const a=parseFloat(getComputedStyle(s).maxWidth)||s.clientWidth,l=s.scrollWidth-t.scrollWidth,i=a-l;if(i>0&&t.scrollWidth>i){const o=parseFloat(getComputedStyle(t).fontSize);t.style.fontSize=`${Math.max(o*.4,o*i/t.scrollWidth).toFixed(1)}px`}})}function lt(e){R();const t=document.createElement("section");t.className="tdw",t.dataset.style=e.style,t.dataset.place=String(e.place),t.setAttribute("role","status");const s=`tdw${++st}_`;t.innerHTML=Q(e,s);const a=rt(e),l=(o,d)=>t.querySelectorAll(o).forEach(n=>{n.textContent=d});l(".tdw-kicker",a.kicker),l(".tdw-title",a.title),l(".tdw-entered",a.entered),l(".tdw-thanks",a.thanks),l(".tdw-nick",e.nick),t.querySelectorAll(".tdw-clan").forEach(o=>{o.textContent=e.clan?y(`แคลน ${e.clan}`,`Clan ${e.clan}`,`Klan ${e.clan}`):"",o.hidden=!e.clan}),t.querySelectorAll("[data-rank]").forEach(o=>o.replaceWith(at(e.rank))),t.setAttribute("aria-label",`${a.title} ${e.nick} ${a.entered}`);const i=()=>dt(t);return{root:t,fit:i,play(){i(),t.classList.remove("tdw-out"),t.offsetWidth,t.classList.add("tdw-in"),document.fonts?.ready.then(i)},leave(){t.classList.add("tdw-out")}}}function ht(e={}){if(document.getElementById("pb-tdw"))return;const t=document.createElement("div");t.id="pb-tdw",t.dataset.device=V?"mobile":"pc",t.hidden=!0,t.setAttribute("aria-live","polite"),document.body.append(t);const s=[];let a=null;const l=()=>{const d=a?.card.root.dataset.style;d&&t.style.setProperty("--tdw-scale",String(Y(d,innerWidth,innerHeight)))},i=()=>{s.length=0,a&&(a.timers.forEach(clearTimeout),a.card.root.remove(),a=null),t.hidden=!0},o=()=>{if(a||!s.length){t.hidden=!a;return}const d=s.shift();if(e.busy?.()){s.length=0,t.hidden=!0;return}const n=lt(d),p=J[d.place]??6500;a={card:n,nick:d.nick,timers:[]},t.append(n.root),t.hidden=!1,l(),n.play(),a.timers.push(setTimeout(()=>n.leave(),p-tt)),a.timers.push(setTimeout(()=>{n.root.remove(),a=null,o()},p))};q.on(d=>{document.hidden||e.busy?.()||a?.nick===d.nick||s.some(n=>n.nick===d.nick)||s.length>=et||(s.push(d),o())}),document.addEventListener("visibilitychange",()=>{document.hidden&&i()}),window.addEventListener("pagehide",i),window.addEventListener("resize",l)}export{lt as c,ht as i,Y as t};

;(globalThis[Symbol.for("pb.attest")]??=new Map).set("bundle/topDonateWelcome-DP_6yqQX.js",[b,$,A,C,B,D,P,_,Q,Y,at,rt,dt,lt,ht]);

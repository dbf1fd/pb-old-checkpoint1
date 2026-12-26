  import{
t as ct,a as rt,O as at,f as it
}
from"./vendor-three-CeHnj4Kj.js";
  import{
b as ft,_ as ot,P as w0,a as F0,u as st,i as ut,c as K,d as Z,o as lt,t as _t,s as ht,m as T0,D as Y,e as G,f as n0,g as c0,p as bt,h as dt,j as p0,k as wt,l as yt,w as gt,r as Ct,C as Dt,n as vt,q as Lt,v as Mt
}
from"./pb-base-C8BTsFbo.js";
const c=L;
  (function(e,t){
  const x=L,n=e();
  for(;
  ;
    )try{
    if(-parseInt("105248SLDAHQ")/1+parseInt("370674KAVCDk")/2+parseInt("33QNXFNG")/3*(-parseInt("37628qgBsck")/4)+parseInt("15vtNxoW")/5*(parseInt("224538JrGSxZ")/6)+parseInt("334628HegSoH")/7+-parseInt("144472xRhSVo")/8*(-parseInt("45ivEiJU")/9)+-parseInt("5990PuGjkG")/10*(parseInt("2266ENoKYh")/11)===t)break;
  n.push(n.shift())
  }
    catch{
  n.push(n.shift())
  }
}
)(U,103586);
const $0=new WeakSet;
  function zt(...e){
  const t=L;
for(const x of e)x&&$0["add"](x)
}
const Bt=e=>typeof e==="object"&&e!==null&&$0["has"](e),Q0=new WeakSet;
  function At(e){
return Q0["add"](e),e
}
const St=e=>typeof e==="object"&&e!==null&&Q0["has"](e),xx=new WeakSet;
  function Tt(e){
return xx["add"](e),e
}
  const pt=e=>typeof e==="object"&&e!==null&&xx["has"](e),m0=globalThis["WeakRef"],mt=e=>m0?new m0(e):{
deref:()=>e
}
;
let tx=null,r0=null;
  function Et(e,t){
tx=mt(e),r0=t
}
  function Ht(){
  const e=c,t=tx?.["deref"]();
  let x=[];
    if(t&&r0)try{
  x=r0(t)
  }
    catch{
  x=[]
  }
  let n=[];
    if(a0)try{
  n=Array["from"](a0())
  }
    catch{
  n=[]
  }
return n["length"]?[...x,...n]:x
}
let a0=null;
  function Bn(e){
a0=e
}
  function It(){
  const e=c;
  let t=0;
    try{
  (-1)["toFixed"](-1)
  }
    catch(x){
  t=String(x["message"]??"")["length"]
  }
return e(t===51?638:t===44?754:t===25?610:755)
}
  function Ot(){
  const e=c,t=navigator,x=performance["memory"];
    return{
      engine:It(),brave:!!t["brave"],quota:async()=>{
        const n=e,r=await t["storage"]?.["estimate"]?.()["catch"](()=>{
      }
      );
      if(typeof r?.["quota"]==="number")return r["quota"];
      const a=t["webkitTemporaryStorage"];
    if(a)return new Promise(i=>a["queryUsageAndQuota"]((f,o)=>i(o),()=>i(void 0)))
    }
      ,heapLimit:typeof x?.["jsHeapSizeLimit"]==="number"?x["jsHeapSizeLimit"]:void 0,getDirectory:typeof t["storage"]?.["getDirectory"]==="function"?()=>t["storage"]["getDirectory"]():void 0,storageWritable:()=>{
      const n=e;
        try{
      return localStorage["setItem"]("pb.privcheck","1"),localStorage["removeItem"]("pb.privcheck"),!0
      }
        catch{
      return!1
      }
    }
  }
}
const E0=e=>e instanceof Error?e["name"]+" "+e["message"]:String(e);
  async function Nt(e){
  const t=c;
    switch(e["engine"]){
      case "chromium":{
      if(e["brave"])return!1;
      const x=await e["quota"]();
    return!x||x<=0?!1:x<2*(e["heapLimit"]??2**30)
    }
    case "webkit":if(!e["getDirectory"])return!e["storageWritable"]();
      try{
    return await e["getDirectory"](),!1
    }
      catch(x){
    return/unknown transient reason/i["test"](E0(x))
    }
    case "gecko":if(!e["getDirectory"])return!1;
      try{
    return await e["getDirectory"](),!1
    }
      catch(x){
    return/security ?error/i["test"](E0(x))
    }
  default:return!1
  }
}
  function y0(e){
  const t=c;
return e==="localhost"||e==="127.0.0.1"||e==="[::1]"||e==="::1"||e["endsWith"](".localhost")
}
  async function An(e=1500,t=Ot){
  const x=c;
  if(typeof location!=="undefined"&&y0(location["hostname"]))return!1;
    try{
  return await Promise["race"]([Nt(t()),new Promise(n=>setTimeout(()=>n(!1),e))])
  }
    catch{
  return!1
  }
}
  function Sn(e){
  const t=c;
    return e==="en"?{
  message:"Point Blank cannot be played in a private / incognito window. Please open the game in a normal browser window.",retry:"Try again"
  }
    :e==="id"?{
  message:"Point Blank tidak bisa dimainkan di jendela pribadi / incognito. Silakan buka game di jendela browser biasa.",retry:"Coba lagi"
  }
    :{
  message:"ไม่สามารถเล่นในโหมดไม่ระบุตัวตน (Incognito / Private) ได้ กรุณาเปิดเกมในหน้าต่างปกติของเบราว์เซอร์",retry:"ลองอีกครั้ง"
  }
}
const g0=typeof location!=="undefined"&&y0(location["hostname"]),ex=Symbol("pb-own-hook");
  function H0(e){
  const t=c;
    try{
      Object["defineProperty"](e,ex,{
    value:!0,enumerable:!1,configurable:!1,writable:!1
    }
  )
  }
    catch{
  }
return e
}
  const k=e=>typeof e==="function"&&e[ex]===!0,Gt=24,I0=70,O0=90,Pt=2e4,Yt=/((?:https?|[a-z-]*extension|webkit-masked-url|user-script|app|file|blob|data|content|capacitor|about|resource)(?::|%3A)\S*?|<anonymous>)(?::\d+){
1,2
}
\)?$/i;
  function Ut(e){
  const t=c,x=[];
    for(const n of e["split"](`
`)){
    const r=Yt["exec"](n["trim"]());
  r&&x["push"](r[1])
  }
return x
}
const N0=e=>/^[\d.:[\]]+$/["test"](e)?e:e["split"](".")["slice"](-2)["join"]("."),jt=/^(?:challenges\.cloudflare\.com|static\.cloudflareinsights\.com)$/,Rt=/\.(?:m?js|tsx?|wasm)$|^\/(?:cdn-cgi|@vite|@fs|@id|node_modules|src)\//;
  function nx(e,t){
  const x=c;
  if(e==="<anonymous>")return "anon";
  let n;
    try{
  n=new URL(e)
  }
    catch{
  return e["slice"](0,20)
  }
  if(n["protocol"]==="http:"||n["protocol"]==="https:")return jt["test"](n["hostname"])?null:n["host"]===t["host"]||N0(n["hostname"])===N0(t["hostname"])?Rt["test"](n["pathname"])?null:"inline":("url "+n["hostname"]+n["pathname"])["slice"](0,O0);
    if(/extension:$/["test"](n["protocol"])){
    const r=n["pathname"]["split"]("/")["pop"]()??"",a=n["searchParams"]["get"]("name")??(/\.user\.js$/i["test"](r)?r:null);
      if(a!==null){
      let i=a;
        try{
      i=decodeURIComponent(a)
      }
        catch{
      }
    return "userscript \""+cx(i["replace"](/\.user\.js$/i,""),60)+'"'
    }
  return("ext "+(n["host"]||"?")+"/"+r)["slice"](0,O0)
  }
return n["protocol"]["replace"](/:$/,"")
}
const cx=(e,t)=>e["replace"](/[|"\u0000-\u001f\s]+/g," ")["trim"]()["slice"](0,t);function L(e,t){e=e-336;const x=U();let n=x[e];if(L.lAWzsE===void 0){var r=function(f){const o="abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789+/=";let s="",u="";for(let l=0,_,w,D=0;w=f.charAt(D++);~w&&(_=l%4?_*64+w:w,l++%4)?s+=String.fromCharCode(255&_>>(-2*l&6)):0)w=o.indexOf(w);for(let l=0,_=s.length;l<_;l++)u+="%"+("00"+s.charCodeAt(l).toString(16)).slice(-2);return decodeURIComponent(u)};L.tVDFDj=r,L.qJncEf={},L.lAWzsE=!0}const a=x[0];L.pAjhZO!==a&&(L.qJncEf={},L.pAjhZO=a);const i=L.qJncEf[e];return i===void 0?(n=L.tVDFDj(n),L.qJncEf[e]=n):n=i,n}function U(){const e=["uLrdrgf0yunOyw5UzwW","ignHBNzHCYHLCYKGDgHLigDHBwuGzgLKig5VDcbTywTLig92zxiG","D3mUC2vUza","z2v0","rhvTCa","D3jPDgvt","AgvPz2H0","ChjVB2y","yw5VBG","yxv0Ag9YAxrHDgL2zq","ChvZAa","yxjYyxLcDwzMzxi","rwXLBwvUDa","z2XVyMfSCW","C2vUDa","y29UC3qTDgfTCgvY","zMLUzgLUz3m","Bg9JywXtDg9YywDL","y2fWDhvYzvn0ywnRvhjHy2u","Dw5RBM93BI1NBg9IywW","zMLSDgvY","Cg9PBNrLCM1VDMu","EcWGD3jPDhrLBIa","CMfUzg9T","ihGG","C2HPzNrlzxK","Bwf0zxjPywW","C2v0vwLUDdmY","DxnLCKfNzw50","y29UBMvJDgLVBG","zw5JB2rL","AxnpCgvU","BwvTB3j5","CMvJB2LSu2HVDhm","BwvZC2fNzq","igf1Dg9TyxrPyY13zwfWB24GC2HVDhmGD2L0Acb0AguGDMvYDgLJywWGCMvJB2LSihvUzgvYia","D2vIzhjPDMvY","C3rVCeLTBwvKAwf0zvbYB3bHz2f0Aw9U","CgfNzs53CY5Zzw5K","igrLChrOrNvUyYbbtfDbwvm","z2v0rgLYzwn0B3j5","BMf2","Cg9ZAxrPB24","ug9PBNqGqMXHBMSGy2fUBM90igjLihbSyxLLzcbPBIbHihbYAxzHDguGlYbPBMnVz25PDg8GD2LUzg93lIbqBgvHC2uGB3bLBIb0AguGz2fTzsbPBIbHig5VCM1HBcbICM93C2vYihDPBMrVDY4","yxnRzwrbDa","Bwv0yuTLEq","z2v0t3DUuhjVCgvYDhLezxnJCMLWDg9Y","C2v0","ChjLDMvUDerLzMf1Bhq","ihWGDMLHia","y2XPy2S","ywXS","ig9Mia","Bwf4sha","DMLH","rxjYB3i","BM8TC3rVCMu","yw5ZD2vY","BgfZDa","CMvHzfm","s2v5sW","ug9PBNrLCKv2zw50","AgL0CW","C3bLzwq","ug9PBNqGqMXHBMSGDgLKywSGyMLZysbKAw1HAw5Ryw4GzgKGAMvUzgvSysbWCMLIywrPic8GAw5JB2DUAxrVlIbtAwXHA2fUigj1A2eGz2fTzsbKAsbQzw5KzwXHigjYB3DZzxiGyMLHC2eU","C3rVCMfNzvDYAxrHyMXL","CMvZB3vYy2u","CxvLCNLtzwXLy3rVCKfSBa","Bw91C2v1Ca","C2HPzNq","ig5LDYbNBg9IywWOCYK6ia","Ag9VA0f0","y2H1BMTZ","Dg91y2HLBMq","Dw5PzM9YBu1HDhjPEdrMDG","CMvHzeq","D2fPDa","Dg9Rzw5Z","Dg9VBa","DMLZAwjPBgL0Evn0yxrL","zxn0Aw1HDgu","zNjLC2G","Cg9ZDe1LC3nHz2u","C2HHzgvYu291CMnL","C2LNBMfSqxq","C3rHCNq","y29Kzq","DxjSia","txv0yxrPB25pyNnLCNzLCG","C2vHCMnOugfYyw1Z","Cgf1C2vZ","zgvYzwy","zgLNzxn0","zM9YzwLNBI1JB2rL","revqveHFrLvoqW","C3rYAw5NAwz5","ChjVDg8TDgfTCgvY","D2vIA2L0","B3rOzxi","Aw5JBhvKzxm","yM9VBgvHBG","D2vIzhjPDMvYihjLBw92zwq","mta1mJq4u0XequHr","Aw5MBW","C2v0vwLUDde2","w2fUDgKTy2HLyxrDihnLBMq","ig92zxiGDgHLig1HEca","CgjT","D3jPDgvv","zMfZDa","zhjHD0vSzw1LBNrZsw5ZDgfUy2vK","vgfIBgu","y2fUDMfZ","CgiTywmTDgvSzw1LDhj5lxyX","u2nYAxb0","Aw5SAw5L","Bwf4igHWia","zNjLzxPL","quXxqvLt","DgvYBwLUyxrL","y2HHBxmTBwf0zxjPywW","v2vIr0Xszw5KzxjPBMDdB250zxH0","C3bSAxq","C2vUzenOzwf0u2vSzLjLCg9YDa","C2vJB25K","seTerG","mtv2De54B1C","icuGlYbeyxrLia","B25wAxnPyMLSAxr5","u0Hblti1nG","C3rHCNrZv2L0Aa","z3vHCMrqCM9Izxm","ChjVDg9JB2W","C3rHy2S","Dw50CNvZDgvK","C3jJ","ihm9","Ahr0Chm6","zxH0ia","zM9Y","CMvHza","zgvWDgHuzxn0","Cg9YDdi","CMvWBgfJzq","DxbKyxrLtwf0CML4v29YBgq","CgXHEwvYuM9VDhm","z2WTAg9VAW","CMvHzeG","Cg9PBNrLCKv2zw50CW","D3jPDgve","zNjVBq","CgfYzw50","Bwf4","yMvHDa","z2v0vwLUDdmY","ChjVB2zZ","x19WyKD1yxjKtG","C3rVCMvK","z2XVyMfSCYa","CMvXDwvZDefUAw1HDgLVBKzYyw1L","Dgv4Dc9QyxzHC2nYAxb0","zw50CMLLCW","C2v0vgLTzw91Da","zNjHBwvZ","AxnuCNvZDgvK","BM9Uzq","CMf3","w2fUDgKTy2HLyxrDihnPz25HBhm","mtq0ndCYEfjOu1zV","ihmGkhDHBgXOywnRkq","igrLChrOvgvZDcbVzMy","A2v5CW","zgv0zwn0zwq","yxv0B21HDgLVBLn0CM9UzW","BM9Uy2u","Dg9VBcbZEw1IB2XZoIa","Cg9W","zw5NAw5L","D2vIA2L0vgvTCg9Yyxj5u3rVCMfNzq","zgvIDwC","D3jPDgvc","zg9JDw1LBNq","BgvU","DgfN","BMf2AwDHDg9Y","zxzLCNK","z2v0q29UDgv4Da","A2v5CZOG","D2LKDgG","zgf0zq","D2fPDezVCG","CM91BMq","sfrntenHBNzHC0vSzw1LBNq","C3rVCMfNzsa","w2rHDgeTz3vHCMrDia","C3LTyM9SqMfZzwXPBMu","Bwf0y2HnzwrPyq","ig1ZigfNywLUC3qG","CMvTB3rL","s2v5qW","mZCWnJC0s0fwq0rR","CNrJlNnLBMq","zxHWB25LBNq","CMvZzxq","CgXHEwvYigjVzhKGzhjHD24GDgHYB3vNAcb3ywXSCZOG","zMLUywXSEq","lMXVy2fSAg9ZDa","Ag9ZDa","CMvWB3j0","y2HLy2TdB3vUDa","AxnnzxnO","z2v0ugfYyw1LDgvY","Dhj1BMm","zgvIDwDNzxi7lY8","CxvLCNLvC2fNzufUzff1B3rH","y2XLyxi","khbVAw50zxi6igzPBMuP","BM90zvjLy29PBa","Ahr0CdO","BgfZDezVCMvPz24","rJeY","CMvJB2LStg93","C3vIyxjYyxK","DMfSDwvZ","yxbWBhK","BgvUz3rO","Dw5KzwzPBMvK","DgLTzxi","mti3lJaUmc4X","Dg9tDhjPBMC","BM9Kzu5HBwu","zxHWzwn0zwrnyxHiCa","zM9YzwLNBG","zgvYAxzLqML0CW","zgv0zwn0","mZm0nJi4sgvNu29i","DhjPChm","ig1Z","zMXVB3i","C2XPy2u","x19WyKf0DgvZDa","y29UDgv4Dg1LBNu","CMvHzhm","yNL0zxm","AM9PBG","CgiTB3DUlwHVB2S","wZO6mv0","DgLJAW","D3jPDgvZ","C2vXDwvUy2u","D29YA2vY","z2XVyMfSC0jHC2vSAw5L","tMf2AwDHDg9Y","rgv2vg9VBhmGB3bLBIbVBIb0AguGz2fTzsbWywDLicG","zhjHD0fYCMf5CW","Dg91y2HZDgfYDa","BMv4DejLyxrbDa","BwvHC3vYzq","yNjHDMu","ChjVyMu","yNvMzMvY","zhjPDMvY","AgvHCeXPBwL0","DhLWzq","C2nYAxb0w3nYy10","pgfUB255Bw91CZ4","igrLzYaOBM8GCMvJB2LSkq","s2v5sG","v2vHA1jLzG","D2HLzwW","BM9Kzvr5Cgu","Cgf1C2u","ig0VCYbMB3iG","B2jQzwn0","zhvTCa","Ag9SzgLUzYb0AguGC2nLBMu6ia","BgfZDfnHBxbSzq","Bg9N","y3jLyxrLt2jQzwn0vvjm","rxzLBNruyxjNzxq","C2v0sxrLBq","AgfZAa","A2v5","CMvWB3j0zwq","igC9","se1bqW","Bg9JywXOB3n0","igG9","AgvHCNrIzwf0","AxntA2LUBMvKtwvZAa","tw91C2vfDMvUDa","zg9Tia","icHRAwnRkq","vhj5igfNywLU","y29SB3jxCML0zq","C29YDa","BwfYA3m","BM8Gv2vIq3j5ChrV","C2vUza","DgLTzs10yw1Wzxi","CgiUy3eUDJe","CgXHEwvYlNvWzgf0zu1HDhjPEfDVCMXK","C2nLBMu","CgvUzgLUzW","BgLUA1TYzwW9iM1VzhvSzxbYzwXVywqIxq","A25VD24Gy2HLyxqGDg9VBdOG","icH0AguGBwf0y2GGC3rHCNrLzcb3AxrOia","DgfRzq","C3DHChbLza","AgLKzgvU","zg9JDw1LBNrfBgvTzw50","B2jZzxj2zq","Dg9VBhm","C3rHCNrdyw52yxnLCW","AgfZ","C3rHy2TuCMfJzuXPBwL0","C3bLzwqTDgfTCgvY","zgvWDgGGDgvZDcbbtfDbwvmGywz0zxiGDgHLigzYyw1LigzVCIa","AxngAw5PDgu","x19WyG","DgfYz2v0","z3vHCMqTyMvHDa","ywrK","ywnRtxm","C3LTyM9S","CgLJAW","yxv0B21HDgLVBIaVieneucb0CMfJzxm6ia","D2fYBG","w2fUDgKTy2HLyxrDia","yxv0B21HDgLVBG","x19WyL9LC3a","ihbSyxLLCIbIB2r5ig1HDgvYAwfSkhmPihrOzsbJAgfYywn0zxiGBg9HzgvYigrPzcbUB3qGBwfRztOG","z2v0sxrLBq","C2XPy2vnCW","zML4zwq","AgfZqxr0CMLIDxrL","zgvMAw5LuhjVCgvYDhK","v2vIr0WYuMvUzgvYAw5Nq29UDgv4Da","Cg9YDde","zgvWDgHnyxnR","DgfIBgu","CMvTB3zLsxrLBq","y2vPBa","CgfKu3rHCNq","Cgf0Ag5HBwu","zM9YzwLNBLnPz25HBa","y2XVy2S","Dgv4sw1Hz2uYra","DMLZAwjSzq","AxndB25Uzwn0zwq","zgvWDgHgDw5J","C2v0sw50zxj2ywW","DhjPChbLza","zxH0CMeTy2fUDMfZ","ANnizwfWu2L6zuXPBwL0","B3zLCG","oIb0AguGCgfNzsDZignVChKGD2fZig5VDcb0AguGC2vYDMvYj3m7ihrOAxmGB3jPz2LUj3mGy29WEsbPCYbPBIb1C2u","BMvLzgvK","BMfTzq","DhjHDMvYC2u","Dw50CNvZDgvKvg90ywW","u0nssvbu","mZnrtLHgtKC","D3jPDgvd","khvUBMfTzwqP","zNjHBwu","zgLZywjSzq","C2vUDezVCMvPz24","vw5RBM93BG","AxndB250zw50rwrPDgfIBgu","icuGB2zMigeGv29YA2vYj3mGy2XVy2SGB3zLCIa","B3jPz2LU","y2fUDMfZzxm","tg9JyxrL","AhjLzG","icuGB2yGDgHLihnJCMvLBJOG","ndvPDKvPsLu","Cg9PBNrLCMrVD24","yxr0zxn0igTLExm6ia","zg9J","C3rVCMvKsgL0CW","oJOX","ywrKzwroB2rLCW","C2LNBG","DhjPBq","Cgf0y2HLzdOG","ihmGkgXPBwL0ia","B3DUs2v5CW","zhjHD0fYCMf5C0LUC3rHBMnLza","rM9YzwLNBG","pgH0BwWG","CgjFC2LSzw50x3yX","zNjVBNq","Cgf1C2vnCW","Bw9KDwX1CW","y2fUDMfZtgLZDa","BMv4Def0","BMf2AwDHDg9YlNDLyMrYAxzLCG","Ahr0CdOVl2XVy2fSAg9ZDc8","BMf2uhjVDg8","ihn5BNrOzxrPyYbPBNb1DcbLDMvUDhmGka","CMvXDwvZDfbVAw50zxjmB2nR","mJi0ntm4sNjhu3HA","z2v0rw50CMLLC0j5vhLWzq","Dg91y2HTB3zL","Dgv4DenVBNrLBNq","Dg9gAxHLza","CgvYzM9YBwfUy2u","y2HHCKnVzgvbDa","AgvHCcbWCM9IztOGyMfPDcbTyxbZihjLywqG","yM9KEq","C2fTCgXL","CgfNzsbJBg9JAYa","yxr0zxn0","mZC2mJHXz0jZy2S","BgL2zq","CMvTB3zLrxzLBNrmAxn0zw5LCG","zgvIDwDiyw5KBgvZ","B25LCNjVCG","C2fTCgXLCW","zMLYzwq","yNvMzMvYrgf0yq","BNvTyMvY","s2v5vq","Dw50CNvZDgvKqNLuExbL","Ag9ZDg5HBwu","4lMe4lIH4lMi4lIQ4lIY4lIH4lIY4lIJ4lIw4lMa4lIL4lMi4lIz4lMd4lIz4lMc4lIR4lIH4lIu4lMe4lIH4lMi4lIJ4lIW4lIA4lI44lIv4lIX4lIN4lIv4lIzicHjBMnVz25PDg8GlYbqCML2yxrLksdGUytGUjtGUyKG4lIb4lIJ4lI44lIt4lIY4lMa4lIB4lI04lIu4lMa4lIb4lIH4lMd4lIz4lIR4lIz4lMj4lIY4lIv4lMi4lIY4lIh4lIB4lIb4lIv4lI04lIc4lIT4lIh4lMa4lIA4lIJ4lIY4lIN4lMm4lMa4lIl4lIT4lIJ4lMm","BwLU","AhbpDMvY","Cgf0Aa","q29IysbSywDP","Dg9tDhjPBMDuywC","w2fUDgKTy2HLyxrDigzVCMvPz24GD2f0y2G","EcaO","CNvU","DxnLCNnJCMLWDcaI","DgvZDa","l2fZC2v0CY8","Bwf4vg91y2HqB2LUDhm","ywX0s2v5","CgfNzs53CW","z2WTzgvWDgG","C2L6zq","zNvUy3rPB24","D2vIzhjPDMvYigDLDhrLCIbYzxbSywnLza","CxvVDge","ihWGAw5WDxqG","B25TzxnZywDL","AxngCM96zw4","D3jPDgvi","AxnbCNjHEq","tM9Uzq","C3rVCMfNzq","BgfZDfbHDgnOzwq","zM9Yy2uTy2fJAgu","C2fTzs1VCMLNAw4","C2f2zq","DgfNtMfTzq","D2fZsgLKzgvU","AgfZt3DUuhjVCgvYDhK","AhaTDgfTCgvY","DxnLCNnJCMLWDca","CMv2B2TLt2jQzwn0vvjm","ywn0AxzLtxm","CMvTywLUAw5N","Aw1WB3j0s2v5","CgvYzI5UB3C","ywjZ","BgfZDev4DhjHq2fUDMfZzxm","A2v5Dxa","AxnfBMfIBgvK","zMLYC3q","CMvHzem","AhaG","CgjTlw1PBMK","s2v5sq","ywjZB2X1Dgu","DMvYzgLJDhm","AgvHza","4lIL4lIT4lIh4lIT4lI14lIb4lIe4lIJ4lIX4lMj4lIh","B3zLCMXHEq","yMfZzwXPBMu","ywrKrxzLBNrmAxn0zw5LCG","ywn0Aw9U","C3rVCMvKqxrtDgfYDa","CgfNzq","q3vYCMvUDa","zw5KC1DPDgG","zgvZy3jPChrPB24","y3j5ChrV","CgiUChjPDMnOzwnR","zM9YzwLNBIbJB2rLoIa","C3rVCa","zgvIDwDNzxiGCgf1C2uG","Bw91C2vKB3DU","DgHLBG","y3rYBeTLEq","C2vSzw5PDw0","ig49","z2v0rwXLBwvUDej5swq","C2vZC2LVBKLK","DgvSzw1LDhj5u2LNBMvY","Bg9JyxrPB24","jNbIzZ0","y2HLy2TZ","zxHLyW","C3DHCa","C2vX","zhjHD0vSzw1LBNrZ","CMvSB2fK","y2fSBa","ChjVDg90ExbL","DxnLuhjVz3jHBq","A2v5zg93BG","zgv2Dg9VBhm","v2vIu29JA2v0","C3rYAw5N","ige9","mJi2nKvoB0TzAa","C2vZC2LVBLnLzwq","DMLLD0fYzwe","p3bIu2vYAwvZpq","z2v0t3DUuhjVCgvYDhLoyw1LCW","B25ezxrLy3q","z2WY","Dg9cExrLCW","CMvHzfbPEgvSCW","CMvJB2LSlxrHBxbLCG","y291BNq","A2v5rM9Y","yxr0zxn0ihbYB2jLoIbMCMfTzsbYzwfKia","zM9YrwfJAa","Bw91C2vTB3zL","CMvWBgfJzwq6ia","AxnwAwv3","D2LU","yMfPDa","CMvHBg0","CxvLDwu","CgfYzw50u2nVCgu","C2XVDa","z2v0qM91BMrPBMDdBgLLBNrszwn0","CgjFy2HHBxm","z2vJA28","BgfZDef0","BM93","DMfSDwu","zgLZCgf0y2HfDMvUDa","Bwf0y2HLCW","uhjVDMu","zgf0yq","z3jHAw4","tw9KDwXL","ntK5mfb1r2PRrW","y29UC29Szsa","BMv3ihn5BwjVBhm6ia","C2nVCgu","revqveHFvevtva","CgfNzvnPz25HBhm","Aw11Ba","ihWG","w2rHDgeTz3vHCMrD","CMfJzq","BwfW","zgvZyW","B25TzxnZywDLpwz1BMn0Aw9UkguPE3bVC3rnzxnZywDLkfTLlMrHDgeSCgvYzM9YBwfUy2uUBM93kcLDkx0","zM5Z","ywXPDMu","Aw5WDxqTC3LUDgHLDgLJ","zgvWDgHbBhDHExm","C2vLBG","y2HYB21PDw0","CMvZB2X2zq","C3LTyM9Su2nVCgvZ","yMLUza","zM9YzwLNBKf0","Cg9PBNrLCNvW","CgvYzG","zw5HyMXL","Dw5PzM9YBtnMDG","y2XVC2u","Aw5WDxq","C3vIDgXL","rNvUy3rPB24","DMLZAwjPBgL0EwnOyw5Nzq","CMfM","DgHLigDHBwvWBgf5ignVBNn0yw50CYbKAwzMzxiGzNjVBsb0AguGyNvPBgqNCW","z2v0t3DUuhjVCgvYDhLtEw1IB2XZ","y2f0y2G","CgiUyxr0zxn0"];return U=function(){return e},U()}function Wt(e,t){let x=null;for(const n of Ut(e)){const r=nx(n,t);if(r===null)return null;x??=r}return x}function qt(e){const t=c,x=e["slice"](0,Pt)["replace"](/\s+/g,"");let n=2166136261;for(let r=0;r<x["length"];r++)n^=x["charCodeAt"](r),n=Math["imul"](n,16777619);return{hash:(n>>>0)["toString"](16)["padStart"](8,"0"),len:e["length"],head:cx(e["slice"](0,I0*4),I0)}}const Vt=e=>"foreign code: "+e["from"]+" | via "+[...e["via"]]["sort"]()["join"]("+")+(e["input"]?" | input "+e["input"]:"")+" | "+(e["hash"]||"-")+"/"+e["len"]+" | "+e["head"],Kt=6,G0=40;class P0{["tokens"]=G0;at=-1/0;["take"](t){const x=c;return this.at===-1/0&&(this.at=t),this["tokens"]=Math["min"](G0,this["tokens"]+Math["max"](0,t-this.at)/1e3*Kt),this.at=t,this["tokens"]<1?!1:(this["tokens"]--,!0)}}const P=new Map,Zt=()=>[...P["values"]()],kt=/^\s*(?:async\s*)?(?:function\b)?[^{]{0,80}\{\s*\[native code\]\s*\}\s*$/;function F(e,t,x,n=0){const r=c,a=x===null||kt["test"](x)?{hash:"",len:0,head:""}:qt(x),i=e+"|"+a["hash"];let f=P["get"](i);if(!f){if(P["size"]>=Gt)return null;P["set"](i,f={from:e,via:new Set,...a,input:0})}return f["via"]["add"](t),f["input"]+=n,f}const Xt=["keydown","keyup","mousedown","mouseup","mousemove","pointerdown","pointerup","pointermove","touchstart","touchmove","touchend","click","wheel"];function Jt(e){const t=c,x=e["Error"],n=x["captureStackTrace"],r=e["performance"]["now"]["bind"](e["performance"]),a=e["Function"]["prototype"]["toString"],i=Reflect["apply"],f={host:e["location"]["host"],hostname:e["location"]["hostname"]},o=new P0,s=new P0,u=g=>{const b=t;if(typeof n!=="function")return(new x()["stack"]??"")["split"](`
`)["slice"](3)["join"](`
`);const h=x["stackTraceLimit"],d={};try{x["stackTraceLimit"]=10}catch{}n(d,g);try{h!==void 0&&(x["stackTraceLimit"]=h)}catch{}return typeof d["stack"]==="string"?d["stack"]:""},l=new WeakSet,_=(g,b,h,d,y=0)=>{const v=t;try{const M=typeof d==="function"?d:null;if(M&&l["has"](M)||!g["take"](r()))return;M&&l["add"](M);const B=Wt(u(h),f);B!==null&&F(B,b,M?String(i(a,M,[])):typeof d==="string"?d:null,y)}catch{}},w=(g,b)=>{const h=t;try{if(k(b)||/\[native code\]/["test"](String(i(a,b,[]))))return H0(g)}catch{return H0(g)}return g},D=(g,b)=>{const h=t,d=e[g];if(typeof d!=="function")return;const y=w(function(...v){return _(o,b,y,v[0]),i(d,this??e,v)},d);try{e[g]=y}catch{}};D("setTimeout","timer"),D("setInterval","timer"),D("requestAnimationFrame","raf");const C=e["HTMLCanvasElement"]?.["prototype"];if(C&&typeof C["getContext"]==="function"){const g=C["getContext"],b=new WeakSet,h=w(function(...d){const y=t;return!b["has"](this)&&(b["add"](this),_(s,"canvas",h,null)),i(g,this,d)},g);C["getContext"]=h}const z=g=>{const b=t;g["isTrusted"]||_(s,"input",z,null,1)};for(const g of Xt)e["addEventListener"](g,z,{capture:!0,passive:!0});if(typeof e["MutationObserver"]==="function"){const g=new e["MutationObserver"](b=>{const h=t;for(const d of b)for(const y of Array["from"](d["addedNodes"])){if(y["nodeName"]!=="SCRIPT")continue;const v=y;try{if(v["src"]){const M=nx(v["src"],f);M!==null&&F(M,"tag",null)}else v["textContent"]?.["trim"]()&&!/^(?:application\/(?:ld\+)?json|importmap|speculationrules)$/["test"](v["type"])&&F("inline","tag",v["textContent"])}catch{}}});for(const b of[e["document"]["documentElement"],e["document"]["head"],e["document"]["body"]])b&&g["observe"](b,{childList:!0})}}if(typeof window!=="undefined"&&typeof document!=="undefined"&&typeof HTMLCanvasElement!=="undefined")try{Jt(window)}catch(e){console["warn"]("[anti-cheat] foreign watch",e)}const Ft=161,rx=16,$t=5+rx,Qt="pb-ac-telemetry-v1",xe=32;function te(e,t,x,n){const r=c,a=new Uint8Array(e["length"]+t["length"]+6);a["set"](e,0),a["set"](t,e["length"]);const i=new DataView(a["buffer"],e["length"]+t["length"],6);return i["setUint16"](0,x&65535,!0),i["setUint32"](2,n>>>0,!0),a}function ee(e,t,x){const n=c,r=new Uint8Array(8+x["length"]),a=new DataView(r["buffer"]);return a["setUint32"](0,e>>>0,!0),a["setUint32"](4,t>>>0,!0),r["set"](x,8),r}function ne(e,t){const x=c,n=new Uint8Array($t);return n[0]=Ft,new DataView(n["buffer"])["setUint32"](1,e>>>0,!0),n["set"](t["subarray"](0,rx),5),n}const C0=()=>globalThis["crypto"]?.["subtle"]??null,j=e=>e["slice"]()["buffer"];async function ce(e,t,x,n){const r=c,a=C0();if(!a)throw new Error("no WebCrypto");const i=await a["importKey"]("raw",j(te(e,t,x,n)),"HKDF",!1,["deriveBits"]),f=await a["deriveBits"]({name:"HKDF",hash:"SHA-256",salt:new ArrayBuffer(0),info:j(new TextEncoder()["encode"](Qt))},i,xe*8);return new Uint8Array(f)}async function re(e){const t=c,x=C0();if(!x)throw new Error("no WebCrypto");return x["importKey"]("raw",j(e),{name:"HMAC",hash:"SHA-256"},!1,["sign"])}async function ae(e,t,x,n){const r=c,a=C0();if(!a)throw new Error("no WebCrypto");const i=new Uint8Array(await a["sign"]("HMAC",e,j(ee(t,x,n))));return ne(x,i)}function ie(e,t){const x=c,n=e["telemetrySigner"];if(n&&n["info"]===t)return n;const r=ce(t["modulus"],t["exponent"],t["sessionSeed"],t["sessionId"])["then"](re);r["catch"](()=>{});const a={info:t,nonce:0,key:r,queue:Promise["resolve"]()};return e["telemetrySigner"]=a,a}function ax(e,t,x){const n=c,r=e["info"];if(!r||!e["isOpen"])return Promise["resolve"](!1);const a=ie(e,r),i=ft(x)["slice"]();let f=!1;return a["queue"]=a["queue"]["then"](async()=>{const o=n;let s=null;try{const l=await a["key"],_=++a["nonce"];s=await ae(l,r["sessionId"],_,i)}catch{s=null}if(!e["isOpen"]||e["info"]!==r)return;const u=s?new Uint8Array(i["length"]+s["length"]):i;s&&(u["set"](i,0),u["set"](s,i["length"]));try{e["send"](t,u),f=!0}catch{}})["catch"](()=>{}),a["queue"]["then"](()=>f)}const fe="guard-beat",Y0=1e4,oe=1,O=e=>Number["isFinite"](e)?Math["max"](-1,Math["min"](2**31-1,Math["trunc"](e))):-1;function se(e){const t=c;return"v"+oe+" s="+O(e["seq"])+" n="+O(e["checks"])+" a="+O(e["activeMs"])+" h="+(e["hidden"]?1:0)+" g="+O(e["guardProbes"])}const ue=300,le=2,_e=1e3,he=1e3,be=8,de=1,we=3,U0=10;function ye(e){const t=c;if(e["key"]==="F12"||e["code"]==="F12")return!0;const x=!!(e["ctrlKey"]||e["metaKey"]),n=e["code"]??"";return!!(x&&(e["shiftKey"]||e["metaKey"]&&e["altKey"])&&["KeyI","KeyJ","KeyC","KeyK"]["includes"](n)||x&&!e["shiftKey"]&&n==="KeyU"||e["metaKey"]&&e["altKey"]&&n==="KeyU")}class ge{["hits"]=0;["fired"]=!1;["measure"];["onDetect"];["pauseMs"];["needed"];constructor(t,x,n=ue,r=le){const a=c;this["measure"]=t,this["onDetect"]=x,this["pauseMs"]=n,this["needed"]=r}get["detected"](){return this["fired"]}["probe"](){const t=c;if(this["fired"])return;const x=this["measure"]();if(!(x>=this["pauseMs"])){this["hits"]=0;return}x<_e&&++this["hits"]<this["needed"]||(this["fired"]=!0,this["onDetect"](x))}}function Ce(e=()=>performance["now"](),t=5){const x=c;let n=1/0;for(let r=0;r<t;r++){const a=e();let i=e(),f=0;for(;i===a&&f++<2e5;)i=e();i>a&&(n=Math["min"](n,i-a))}return Number["isFinite"](n)?n:0}const De=20,ve=2,Le=5,$="pb.cq.v1";function Me(e){return{read:()=>{const t=L;try{const x=Number(e?.["getItem"]($));return e?.["getItem"]($)!=null&&Number["isFinite"](x)&&x>=0?x:null}catch{return null}},save:t=>{const x=L;try{e?.["setItem"]($,String(Math["round"](t*1e3)/1e3))}catch{}}}}class ze{["samples"]=[];["hits"]=0;["storedHits"]=0;["fired"]=!1;["measure"];["onDetect"];["grain"];["stored"];["storedAtStart"];constructor(t,x,n=0,r=null){const a=c;this["measure"]=t,this["onDetect"]=x,this["grain"]=Number["isFinite"](n)&&n>0?n:0,this["stored"]=r,this["storedAtStart"]=r?r["read"]():null}get["detected"](){return this["fired"]}["probe"](){const t=c;if(this["fired"])return;const x=this["measure"]();if(!Number["isFinite"](x))return;if(this["storedAtStart"]!==null){const a=Math["max"](ve,Math["max"](this["grain"],this["storedAtStart"])*De);if(this["storedHits"]=x>=a?this["storedHits"]+1:0,this["storedHits"]>=Le){this["fired"]=!0,this["onDetect"](x,this["storedAtStart"]);return}}const n=Math["max"](this["grain"],this["samples"]["length"]?Math["min"](...this["samples"]):x);if(!(this["samples"]["length"]>=3&&x>=Math["max"](de,n*be))){if(this["hits"]=0,this["samples"]["push"](x),this["samples"]["length"]>U0&&this["samples"]["shift"](),this["stored"]&&this["samples"]["length"]>=U0){const a=Math["min"](...this["samples"]),i=this["stored"]["read"]();(i===null||a<i)&&this["stored"]["save"](a)}return}++this["hits"]<we||(this["fired"]=!0,this["onDetect"](x,n))}}const j0=Array["from"]({length:24},(e,t)=>({id:t,a:"pb",b:t*3.5,c:[t,t+1],d:{x:t}}));function Be(){const e=c,t=console,x=performance["now"]();t["table"]?t["table"](j0):t["log"](j0);const n=performance["now"]()-x;try{console["clear"]()}catch{}return n}function Ae(){debugger}let R0=!0;function Se(){const e=c;let t=Ae;if(R0)try{t=new Function("debugger;
  //"+Math["random"]()["toString"](36)["slice"](2))}catch{R0=!1}const x=performance["now"]();return t(),performance["now"]()-x}function Te(e){const t=c;try{return!e||(e["navigator"]["maxTouchPoints"]??0)>0?!1:!!e["matchMedia"]?.("(pointer: fine)")["matches"]}catch{return!1}}const pe=e=>{const t=c,x=e;return!!x&&(x["isContentEditable"]||/^(INPUT|TEXTAREA|SELECT)$/["test"](x["tagName"]??""))};let W0=!1,Q=!1;const ix="__pbGuardN";let I=-1;function me(e=typeof window==="undefined"?void 0:window){const t=c;if(I>=0||!e)return I;try{const x=e["parent"];if(!x||x===e)return-1;const n=x[ix];return typeof n==="number"&&Number["isFinite"](n)?n:-1}catch{return-1}}function Tn(e={}){const t=c,x=e["win"]??(typeof window==="undefined"?void 0:window);if(!x||W0||y0(x["location"]["hostname"]))return!1;if(W0=!0,x["addEventListener"]("keydown",o=>{const s=t;ye(o)&&(o["preventDefault"](),o["stopImmediatePropagation"]())},{capture:!0}),x["addEventListener"]("contextmenu",o=>{const s=t;pe(o["target"])||o["preventDefault"]()},{capture:!0}),e["detect"]===!1)return!0;const n=o=>{const s=t;Q||(Q=!0,ot(()=>Promise["resolve"]()["then"](()=>en),void 0)["then"](u=>u["sendCheatSelfReport"]("devtools","DevTools open on the game page ("+o+")",!1))["catch"](()=>!1)["finally"](()=>setTimeout(()=>{const u=s;try{x["location"]["replace"](x["location"]["origin"]+"/")}catch{}},150)))},r=new ge(Se,o=>n("debugger pause "+Math["round"](o)+" ms"));let a=null;try{a=x["localStorage"]}catch{a=null}const i=Te(x)?Me(a):null,f=new ze(Be,(o,s)=>n("console "+o["toFixed"](1)+" ms against "+s["toFixed"](2)+" ms"),Ce(),i);I=0;try{Object["defineProperty"](x,ix,{get:()=>I,configurable:!0,enumerable:!1})}catch{}return x["setInterval"](()=>{const o=t;I++,f["probe"](),Q||r["probe"]()},he),!0}const Ee=9097,He=9098,fx=2,m=16,ox=12,q0=32,T=4,sx=4,ux=200,i0=6e3,D0=120,lx=6e3,v0="pb.attest",p={Prove:0,Locate:1,Dump:2},Ie=e=>e["length"]<=D0&&/^bundle\/[A-Za-z0-9._\-/]+\.js$/["test"](e)&&!e["includes"]("..")&&!e["includes"]("//");function _x(e){const t=c;let x=0;for(const a of e)x+=4+a["length"];const n=new Uint8Array(x);let r=0;for(const a of e)n[r]=a["length"]&255,n[r+1]=a["length"]>>>8&255,n[r+2]=a["length"]>>>16&255,n[r+3]=a["length"]>>>24,n["set"](a,r+4),r+=4+a["length"];return n}function Oe(e,t){const x=c,n=new Uint8Array(m+q0);return n["set"](e["subarray"](0,m),0),n["set"](t["subarray"](0,q0),m),n}function Ne(e){const t=c;try{if(e["remaining"]<10+m||e["readC"]()!==fx)return null;const x=e["readC"](),n=e["readD"]()>>>0;if(x!==p["Prove"]&&x!==p["Locate"]&&x!==p["Dump"])return null;const r=new Uint8Array(m);for(let s=0;s<m;s++)r[s]=e["readC"]();const a=e["readC"]();if(a>D0||e["remaining"]<a+3)return null;const i=e["readS"](a),f=e["readC"](),o=e["readH"]();return x!==p["Prove"]&&!Ie(i)?null:{id:n,op:x,nonce:r,path:i,realm:f,pick:o}}catch{return null}}function hx(e,t){const x=c,n=t["chunks"]["slice"](0,ux),r=t["dump"]["slice"](0,lx),a=t["marks"]["subarray"](0,i0*T);e["writeC"](fx)["writeC"](t.op)["writeD"](t.id>>>0)["writeC"](n["length"]);for(const i of n){const f=i["path"]["slice"](0,D0),o=i["proofs"]["slice"](0,sx);e["writeC"](f["length"])["writeS"](f,f["length"])["writeH"](Math["min"](65535,i["count"]))["writeC"](o["length"]);for(const s of o)for(let u=0;u<ox;u++)e["writeC"](s[u]??0)}return e["writeH"](a["length"]/T|0)["writeB"](a["subarray"](0,(a["length"]/T|0)*T)),e["writeH"](r["length"])["writeU"](r,r["length"]*2)}const L0=9007,M0=300,S=250,f0=w0["run"]["front"]*1.6,o0=4,E=1e4,bx=.15,z0=2,Ge=1,dx=6,wx=15e3,yx=new Set([3,4,10,18]),s0=.8,gx=12,Cx=.6,Dx=5,u0=8,l0=1e4,vx=["drawArrays","drawElements","drawArraysInstanced","drawElementsInstanced","uniformMatrix4fv","uniform3fv","depthFunc","depthMask","enable","disable","useProgram","shaderSource","getParameter","readPixels","bufferData","texImage2D"];function Lx(e=globalThis,t=null){const x=c,n=[],r=u=>{const l=L;if(k(u))return!0;try{return/\[native code\]/["test"](Function["prototype"]["toString"]["call"](u))}catch{return!0}};for(const[u,l]of[["WebGLRenderingContext","gl"],["WebGL2RenderingContext","gl2"]]){const _=e[u]?.["prototype"];if(_)for(const w of vx){const D=_[w];typeof D==="function"&&!r(D)&&n["push"](l+"."+w)}}const a=e["WebSocket"]?.["prototype"]?.["send"];typeof a==="function"&&!r(a)&&n["push"]("ws.send");const i=e["RTCDataChannel"]?.["prototype"]?.["send"];typeof i==="function"&&!r(i)&&n["push"]("rtc.send");const f=e,o=[["dispatchEvent",f["EventTarget"]?.["prototype"]?.["dispatchEvent"]],["MouseEvent",f["MouseEvent"]],["PointerEvent",f["PointerEvent"]],["raf",f["requestAnimationFrame"]],["perf.now",f["performance"]?.["now"]],["requestPointerLock",f["Element"]?.["prototype"]?.["requestPointerLock"]],["addEventListener",f["EventTarget"]?.["prototype"]?.["addEventListener"]],["ws",f["WebSocket"]]];for(const[u,l]of o)typeof l==="function"&&!r(l)&&n["push"](u);const s=f["Function"]?.["prototype"]?.["toString"];if(typeof s==="function")try{/\[native code\]/["test"](s["call"](s))||n["push"]("toString")}catch{n["push"]("toString")}if(t&&t!==e)try{const u=t["WebSocket"],l=u?.["prototype"]?.["send"];typeof l==="function"&&!r(l)&&n["push"]("page.ws.send"),typeof u==="function"&&!r(u)&&n["push"]("page.ws")}catch{}return n}function X(){const e=c;try{return typeof window!=="undefined"&&ut()?window["parent"]:null}catch{return null}}function _0(e){const t=c;if(e&&typeof e==="object"&&!Object["isFrozen"](e)){Object["freeze"](e);for(const x of Object["keys"](e))_0(e[x])}return e}let V0=!1;function Mx(){V0||(V0=!0,_0(w0),_0(F0))}const K0=()=>JSON["stringify"]([w0,F0]);function B0(e,t,x){const n=c,r=t["slice"](0,M0);return new Z(8+e["length"]+r["length"]*2)["writeC"](x?1:0)["writeC"](e["length"])["writeS"](e,e["length"])["writeH"](r["length"])["writeU"](r,r["length"]*2)["toBytes"]()}function zx(e,t,x){const n=c,r=K["connection"],a=t["slice"](0,M0);if(console["warn"]("[anti-cheat] "+e+(x?" (kick)":"")+": "+a),!r||!r["isOpen"])return!1;try{return ax(r,L0,B0(e,a,x)),!0}catch(i){return console["warn"]("[anti-cheat] send",i),!1}}function Bx(e=[],t){const x=c,n=ct(t);let r=0;for(const a of e){if(++r>64)break;if(!Object["prototype"]["hasOwnProperty"]["call"](a,"updateMatrixWorld"))continue;const i=a["updateMatrixWorld"];if(i!==st&&!k(i)){n["push"]("player.updateMatrixWorld");break}}return n}const A0=.25,Ax=.9;function Sx(e,t,x){const n=c;if(!(t>=x*Ax))return!1;if(typeof e["overlay"]==="boolean")return e["overlay"];try{if(typeof getComputedStyle!=="function"||typeof e["nodeType"]!=="number")return!1;const r=getComputedStyle(e);return(r["position"]==="fixed"||r["position"]==="absolute")&&r["pointerEvents"]==="none"}catch{return!1}}function Tx(e,t,x){const n=c,r=[];if(!(x>0))return r;for(const a of e){if(a["isConnected"]===!1||Bt(a))continue;let i=0,f=0;try{const u=a["getBoundingClientRect"]();i=u["width"],f=u["height"]}catch{continue}const o=i*f;if(!(o>=x*A0)||t(a)&&!Sx(a,o,x))continue;let s="";try{typeof a.id==="string"&&a.id&&(s="#"+a.id["slice"](0,24))}catch{}r["push"](Math["round"](i)+"x"+Math["round"](f)+s)}return r}const h0=2e3;function px(e,t=St,x=pt){const n=c,r=[],a=[];let i=0;for(const f of e){if(i>h0)break;f["traverse"](o=>{const s=n,u=o;if(!u["isMesh"]||++i>h0)return;const l=Array["isArray"](u["material"])?u["material"]:[u["material"]];for(const _ of l)!_||_["colorWrite"]===!1||(_["depthTest"]===!1?x(_)||r["push"](_["type"]+" depthTest off"):_["depthFunc"]===rt&&r["push"](_["type"]+" depthFunc ALWAYS"),u["isSkinnedMesh"]&&!t(_)&&a["push"](_))})}return{depth:r,foreign:a}}const mx=/^(?:\d+|__cf.*|_cf.*|__THREE__|webpackChunk.*|turnstile|onloadTurnstileCallback|dataLayer|gtag|google_tag_.*|_ga.*|__REACT_DEVTOOLS_.*|__VUE_DEVTOOLS_.*|__REDUX_DEVTOOLS_.*)$/,Pe=/^__pb.*$/,Ye=(e,t)=>mx["test"](e)||t&&Pe["test"](e),Ex=3,Ue=/matrixWorld|projectionMatrix|updateMatrixWorld|uniformMatrix4fv|__THREE__|\.scene\b/,je=4,Re=160,x0=24;function Hx(e){const t=new WeakSet;let x=Re;const n=(r,a)=>{const i=L;if(r instanceof at)return!0;if(!r||typeof r!=="object"||a<=0||--x<0||t["has"](r)||ArrayBuffer["isView"](r)||r instanceof ArrayBuffer)return!1;t["add"](r);try{let f=0;if(r instanceof Map||r instanceof Set){for(const s of r["values"]()){if(++f>x0)break;if(n(s,a-1))return!0}return!1}const o=Array["isArray"](r)?Array["from"]({length:Math["min"](r["length"],x0)},(s,u)=>String(u)):Object["keys"](r);for(const s of o){if(++f>x0)break;const u=Object["getOwnPropertyDescriptor"](r,s);if(u&&"value"in u&&n(u["value"],a-1))return!0}}catch{}return!1};return n(e,je)}function Ix(e){const t=c;try{return typeof e==="function"?Ue["test"](Function["prototype"]["toString"]["call"](e)["slice"](0,2e4)):Hx(e)}catch{}return!1}const We=(()=>{const e=c;try{return new Set(typeof window==="undefined"?[]:Object["keys"](window))}catch{return new Set}})();function Ox(e,t=We,x=g0){const n=c,r=[],a=[];let i;try{i=Object["keys"](e)}catch{return{keys:r,scene:a}}for(const f of i){if(Ye(f,x))continue;if(t["has"](f)){try{const s=Object["getOwnPropertyDescriptor"](e,f);s&&"value"in s&&Hx(s["value"])&&a["push"](f)}catch{}continue}r["push"](f);let o;try{o=e[f]}catch{continue}Ix(o)&&a["push"](f)}return{keys:r,scene:a}}const Nx=/^__(?:esp|espOpt|silent|silentRmb|silentKey|chams|chamsKey|norecoil|nrInput|nrKey|menu|menuKey|menuRef)$/,Gx=["__pb_esp","pbm","pbm-mini"],Px=["pb_silent_v1","pb_chams"];function Yx(e){const t=c,x=[],n=e["debug"]??g0;let r=[];try{r=e["scope"]?Object["getOwnPropertyNames"](e["scope"]):[]}catch{r=[]}const a=r["filter"](o=>Nx["test"](o)||!n&&o==="__pb");a["length"]&&x["push"]("globals "+a["slice"](0,6)["join"](", "));const i=[];for(const o of Gx)try{e["doc"]?.["getElementById"](o)&&i["push"]("#"+o)}catch{}i["length"]&&x["push"]("dom "+i["join"](", "));const f=[];for(const o of Px)try{e["storage"]?.["getItem"](o)!==null&&e["storage"]?.["getItem"](o)!==void 0&&f["push"](o)}catch{}return f["length"]&&x["push"]("storage "+f["join"](", ")),x}function qe(e){const t=c;let x=null;try{x=typeof localStorage==="undefined"?null:localStorage}catch{x=null}return{scope:e,doc:typeof document==="undefined"?null:document,storage:x}}const Ux=/^(?:\$?cdc_\w+|\$wdc_\w*|__playwright\w*|__pw\w+|playwright\w*|__puppeteer\w*|puppeteer\w*|__webdriver\w*|__selenium\w*|_selenium|callSelenium|_Selenium_IDE_Recorder|__driver_\w+|__fxdriver\w*|__lastWatir\w+|_WEBDRIVER_ELEM_CACHE|callPhantom|_phantom|__nightmare|domAutomation|domAutomationController)$/,Ve=["webdriver","selenium","driver"],Ke=new Set([v0]),jx=/^(?:sffx\.|pb\.pmap\.|pb\.ui\.|sf\.p$)/,Rx=e=>{const t=c;try{return e?Object["getOwnPropertySymbols"](e):[]}catch{return[]}};function Wx(e){const t=c;let x="";try{x=Symbol["keyFor"](e)??e["description"]??""}catch{x=""}return x["replace"](/[^\w.:$@#/-]/g,"?")["slice"](0,32)||"(unnamed)"}const Ze=(()=>{const e=c,t=new Set;if(typeof window==="undefined")return t;for(const x of[window,X()])for(const n of Rx(x))t["add"](n);return t})();function qx(e,t=Ze){const x=c,n=[],r=[],a=new Set;for(const i of e)for(const f of Rx(i)){if(a["has"](f))continue;a["add"](f);let o;try{o=Symbol["keyFor"](f)}catch{o=void 0}if(o!==void 0&&Ke["has"](o))continue;const s=Wx(f);if(jx["test"](s)){n["push"](s);continue}if(!t["has"](f)){r["push"](s);continue}try{const u=Object["getOwnPropertyDescriptor"](i,f);u&&"value"in u&&Ix(u["value"])&&r["push"](s)}catch{}}return{tool:n,fresh:r}}const ke=6;function Vx(){const e=c;let t=0,x=!1;const n=[],r=(u,l)=>{const _=L;if(!x||(t++,n["length"]>=ke))return;const w=(u+" "+(typeof l==="symbol"?"@@"+(l["description"]??""):String(l)))["replace"](/[^\w @.*-]/g,"?")["slice"](0,24);n["includes"](w)||n["push"](w)},a=u=>({kind:"remote",id:"slot"+u,name:"",team:u&1,hp:100,maxHp:100,armor:100,helmetLost:!1,alive:!0,networkVisible:!1,weaponName:"",weaponId:0,visual:null,pos:{x:0,y:0,z:0},crouch:!1,airborne:!1}),i={has:(u,l)=>{const _=e;return r("has",l),Reflect["has"](u,l)},get:(u,l,_)=>{const w=e;return r("get",l),Reflect["get"](u,l,_)},ownKeys:u=>{const l=e;return r("keys","*"),Reflect["ownKeys"](u)},getOwnPropertyDescriptor:(u,l)=>{const _=e;return r("desc",l),Reflect["getOwnPropertyDescriptor"](u,l)}},f=u=>{const l=e,_={};for(const[w,D]of Object["entries"](u))Object["defineProperty"](_,w,{enumerable:!0,configurable:!0,get:()=>(r("get",w),D),set:()=>{r("set",w)}});return _},o=new Map,s=new Map;for(let u=1;u<=4;u++)o["set"]("slot"+u,new Proxy(a(u),i));for(let u=5;u<=7;u++)s["set"]("slot"+u,f(a(u)));return x=!0,{maps:[o,s],trips:()=>({n:t,seen:n["slice"]()})}}const Xe=(()=>{try{return Vx()}catch{return null}})(),N="frame",Kx=20,b0=6;function Zx(e,t=()=>[]){const x=c;let n=0,r=0;const a=[],i=Symbol["for"](v0),f=()=>(n++,void 0),o=()=>{r++},s=b=>(typeof b==="symbol"?"@@"+Wx(b):String(b)["replace"](/[^\w.:$@#/-]/g,"?"))["slice"](0,24)||"(unnamed)",u=(b,h)=>{const d=x;b["length"]<b0&&!b["includes"](h)&&b["push"](h)},l=b=>{const h=x;try{const d=b?b[i]:null;return d&&typeof d==="object"?d:null}catch{return null}},_=(b,h)=>{const d=x;try{return Object["getOwnPropertyDescriptor"](b,h)}catch{return}},w=b=>{const h=x;try{const d=b?.["get"]?b["get"][i]:null;return typeof d==="function"?d:null}catch{return null}},D=()=>{const b=x,h=l(e());if(!h)return;let d;try{d=Reflect["ownKeys"](h)}catch{return}let y=!1;for(const v of d){if(v===N){const M=_(h,v);if(M?.["get"]===f){y=!0;continue}if(w(M))continue}u(a,s(v))}if(!y)try{Object["defineProperty"](h,N,{configurable:!0,enumerable:!1,get:f,set:o})}catch{}},C=()=>{const b=x;return D(),{reads:n,writes:r,keys:a["slice"]()}};f[i]=C;const z=b=>typeof b==="number"&&Number["isFinite"](b)&&b>0?Math["floor"](b):0,g=b=>{const h=x,d=l(b);if(!d)return null;try{const y=_(d,N);if(y?.["get"]===f)return null;const v=w(y);if(v){const B=v();return{reads:z(B?.["reads"]),writes:z(B?.["writes"]),keys:Array["isArray"](B?.["keys"])?B["keys"]["slice"](0,b0)["map"](s):[]}}const M=[];for(const B of Reflect["ownKeys"](d))B===N&&y&&!("value"in y)||u(M,s(B));return{reads:0,writes:0,keys:M}}catch{return null}};return D(),{trips:()=>{const b=x,h=C();for(const d of t()){const y=g(d);if(y){h["reads"]+=y["reads"],h["writes"]+=y["writes"];for(const v of y["keys"])u(h["keys"],v)}}return h}}}const Je=(()=>{const e=c;try{return typeof window==="undefined"?null:Zx(()=>window,()=>[X()])}catch{return null}})(),kx=/^(?:heap probe|attest probe|attest keys|tool symbols):/,Fe=4;function Xx(e){const t=c,x=[];e["bait"]&&e["bait"].n>0&&x["push"]("heap probe: bait maps read "+e["bait"].n+"x ("+e["bait"]["seen"]["join"](", ")+")"),e["attest"]&&((e["attest"]["reads"]>=Kx||e["attest"]["writes"]>0)&&x["push"]("attest probe: frame read "+e["attest"]["reads"]+"x, written "+e["attest"]["writes"]+"x"),e["attest"]["keys"]["length"]&&x["push"]("attest keys: "+e["attest"]["keys"]["slice"](0,b0)["join"](", ")));const n=qx(e["symbolScopes"]??[e["scope"]],e["symbolBaseline"]);n["tool"]["length"]&&x["push"]("tool symbols: "+n["tool"]["slice"](0,6)["join"](", ")),n["fresh"]["length"]&&x["push"]("new symbols: "+n["fresh"]["slice"](0,6)["join"](", "));try{e["nav"]?.["webdriver"]===!0&&x["push"]("navigator.webdriver")}catch{}const r=/Chrom(?:e|ium)\/\d+/["test"](e["nav"]?.["userAgent"]??"");if(e["navProto"]&&r){let f;try{f=Object["getOwnPropertyDescriptor"](e["navProto"],"webdriver")}catch{f=void 0}if(!f)x["push"]("webdriver removed");else if(typeof f["get"]==="function"&&!k(f["get"]))try{/\[native code\]/["test"](Function["prototype"]["toString"]["call"](f["get"]))||x["push"]("webdriver getter replaced")}catch{x["push"]("webdriver getter replaced")}}const a=new Set;for(const f of[e["scope"],e["doc"]]){if(!f)continue;let o=[];try{o=Object["getOwnPropertyNames"](f)}catch{o=[]}for(const s of o)Ux["test"](s)&&a["add"](s)}a["size"]&&x["push"]("keys: "+[...a]["slice"](0,6)["join"](", "));const i=e["doc"]?.["documentElement"];if(i)for(const f of Ve)try{i["hasAttribute"](f)&&x["push"]("<html "+f+">")}catch{}return x}function $e(){const e=c;if(typeof window==="undefined")return{};const t=window["Navigator"];return{nav:typeof navigator==="undefined"?null:navigator,navProto:t?.["prototype"]??null,scope:window,doc:typeof document==="undefined"?null:document,symbolScopes:[window,X()],bait:Xe?.["trips"]()??null,attest:Je?.["trips"]()??null}}class Jx{["last"]=null;["over"]=0;["tripped"]=null;["reset"](){const t=c;this["last"]=null,this["over"]=0,this["tripped"]=null}["sample"](t,x,n){const r=c;if(![t,x,n]["every"](Number["isFinite"])){this["reset"]();return}const a=this["last"];if(this["last"]={page:t,date:x,worker:n},!a)return;const i=n-a["worker"],f=t-a["page"];if(i<E*.5||i>E*3||f<=0||f>E*3){this["over"]=0;return}const o=f/i-1,s=(x-a["date"])/i-1;Math["abs"](o)>bx?++this["over"]>=z0&&(this["tripped"]??={perf:o,date:s}):this["over"]=0}}class Fx{["worker"]=null;["pending"]=null;["sequence"]=0;["askedAt"]=-1/0;["samples"]=new Jx;get["tripped"](){const t=c;return this["samples"]["tripped"]}constructor(){const t=c;try{if(typeof Worker==="undefined"||typeof Blob==="undefined"||typeof URL==="undefined")return;const x=URL["createObjectURL"](new Blob(["onmessage=function(e){
postMessage([e.data,performance.now()])
}
"],{type:"text/javascript"}));this["worker"]=new Worker(x),URL["revokeObjectURL"](x),this["worker"]["onmessage"]=n=>this["answer"](n["data"][0],n["data"][1]),this["worker"]["onerror"]=()=>{this["stop"]()}}catch{this["worker"]=null}}["tick"](t=performance["now"]()){const x=c;!this["worker"]||this["pending"]||t-this["askedAt"]<E||(this["askedAt"]=t,this["pending"]={id:++this["sequence"],page:t},this["worker"]["postMessage"](this["pending"].id))}["answer"](t,x){const n=c;if(t!==this["pending"]?.id)return;const r=this["pending"]["page"];this["pending"]=null;const a=performance["now"](),i=Date["now"]();if(a-r>1e3||a<r||typeof document!=="undefined"&&document["hidden"]){this["reset"]();return}this["samples"]["sample"](a,i,x)}["reset"](){const t=c;this["pending"]=null,this["askedAt"]=-1/0,this["samples"]["reset"]()}["stop"](){const t=c;this["worker"]?.["terminate"](),this["worker"]=null,this["reset"]()}}class Qe{["probe"];["clock"];["baseline"];["expectedMaxHp"];["reported"]=new Set;["nextAt"]=0;["fast"]=0;["hpOver"]=0;["depthAlways"]=0;["hookAt"]=0;["signalAt"]=0;["startCanvases"]=new WeakSet;["lastExtraCanvases"]=0;["lastForeign"]=new WeakSet;["automationStrong"]=0;["sentForeign"]=new Set;["foreignAt"]=-1/0;["lastSample"]=null;["findings"]=[];constructor(t,x={}){const n=c;Mx(),this["probe"]=t,this["baseline"]=K0(),this["expectedMaxHp"]=t["maxHp"](),this["clock"]=x["clock"]===!1?null:new Fx,this["nextAt"]=(x["now"]??performance["now"]())+S;for(const r of this["canvasList"]())this["startCanvases"]["add"](r)}["canvasList"](){const t=c;if(this["probe"]["canvases"])return this["probe"]["canvases"]();try{return typeof document==="undefined"?[]:Array["from"](document["querySelectorAll"]("canvas"))}catch{return[]}}["pageSignals"](t){const x=c;this["foreignSignal"](t);const n=()=>this["probe"]["playerRoots"]?.()??Ht();if(!this["reported"]["has"]("proto-tamper")){const r=Bx(n());r["length"]&&this["report"]("proto-tamper","replaced: "+r["join"](", "))}if(!this["reported"]["has"]("extra-canvas")){const r=this["probe"]["viewArea"]?.()??(typeof innerWidth==="number"?innerWidth*innerHeight:0),a=Tx(this["canvasList"](),i=>this["startCanvases"]["has"](i),r);a["length"]&&this["lastExtraCanvases"]&&this["report"]("extra-canvas",a["length"]+" canvas(es) the game did not make over "+A0*100+" % of the screen: "+a["slice"](0,4)["join"](", ")),this["lastExtraCanvases"]=a["length"]}if(!this["reported"]["has"]("chams-material")){const{depth:r,foreign:a}=px(n()),i=a["filter"](f=>this["lastForeign"]["has"](f));this["lastForeign"]=new WeakSet(a),r["length"]?this["report"]("chams-material","player body drawn through walls: "+[...new Set(r)]["slice"](0,4)["join"](", ")):i["length"]&&this["report"]("chams-material",i["length"]+" player body material(s) the character loader did not make: "+[...new Set(i["map"](f=>f["type"]))]["slice"](0,4)["join"](", "))}if(!this["reported"]["has"]("automation")||this["automationStrong"]<Fe){const r=Xx(this["probe"]["automation"]?.()??$e()),a=r["filter"](i=>kx["test"](i))["length"];r["length"]&&(a>this["automationStrong"]||!this["reported"]["has"]("automation"))&&(this["automationStrong"]=a,this["report"]("automation","automation / CDP traces: "+r["join"](";
")))}if(!this["reported"]["has"]("unknown-global")){const r=this["probe"]["globals"]?this["probe"]["globals"]():typeof window==="undefined"?null:window,a=r?Ox(r,this["probe"]["globalsBaseline"]?.(),this["probe"]["debugHandles"]?.()):{keys:[],scene:[]},i=Yx(this["probe"]["tools"]?.()??qe(r));if(i["length"]||a["scene"]["length"]||a["keys"]["length"]>=Ex){const f=[i["length"]?"known cheat tool: "+i["join"](";
"):"",a["scene"]["length"]?"holding the scene: "+a["scene"]["slice"](0,4)["join"](", "):""]["filter"](Boolean)["join"](" | ");this["report"]("unknown-global",""+(f?f+" | ":"")+a["keys"]["length"]+" new global(s): "+a["keys"]["slice"](0,8)["join"](", "))}}}["foreignSignal"](t){const x=c;if(this["sentForeign"]["size"]>=dx||t-this["foreignAt"]<wx)return;const n=i=>i["from"]+"|"+i["hash"]+"|"+(i["input"]>0?"input":""),r=i=>i["input"]>0?0:i["from"]["startsWith"]("userscript ")?1:2,a=(this["probe"]["foreign"]?.()??Zt())["filter"](i=>!this["sentForeign"]["has"](n(i)))["sort"]((i,f)=>r(i)-r(f))[0];a&&(this["sentForeign"]["add"](n(a)),this["foreignAt"]=t,this["report"]("foreign-code",Vt(a)))}["tick"](t=performance["now"]()){const x=c;if(!(this["probe"]["visible"]?.()??(typeof document==="undefined"||!document["hidden"]))||!this["probe"]["live"]()||!this["probe"]["alive"]()){this["fast"]=this["hpOver"]=this["depthAlways"]=0,this["lastSample"]=null,this["clock"]?.["reset"](),this["nextAt"]=t+S;return}if(t<this["nextAt"])return;this["lastSample"]!==null&&t-this["lastSample"]>S*4&&(this["fast"]=this["hpOver"]=this["depthAlways"]=0,this["clock"]?.["reset"]()),this["lastSample"]=t,this["nextAt"]=t+S,this["checks"]++;const r=this["probe"]["authoritative"]?.()??!1,a=this["probe"]["untrusted"]?.();if(a)for(const[o,s]of Object["entries"](a))this["untrustedTotal"]+=s,this["untrustedByType"][o]=(this["untrustedByType"][o]??0)+s;if(!this["reported"]["has"]("input-synthetic")&&this["untrustedTotal"]>=Dx&&this["report"]("input-synthetic",this["untrustedTotal"]+" synthetic input events ("+Object["entries"](this["untrustedByType"])["map"](([o,s])=>o+" "+s)["join"](", ")+")"),r||this["clock"]?.["tick"](t),this["clock"]?.["tripped"]&&!this["reported"]["has"]("time-tamper")){const o=this["clock"]["tripped"];this["report"]("time-tamper","page clock "+(o["perf"]*100)["toFixed"](0)+" % / Date "+(o["date"]*100)["toFixed"](0)+" % off a Worker's clock over "+z0+" x "+E/1e3+" s")}!r&&!this["reported"]["has"]("const-tamper")&&K0()!==this["baseline"]&&this["report"]("const-tamper","the gameplay constants differ from the build's");const i=this["probe"].hp(),f=this["probe"]["maxHp"]();if(!r&&!this["reported"]["has"]("hp-tamper")&&(f!==this["expectedMaxHp"]?this["report"]("hp-tamper","max hp "+f+" (the match started with "+this["expectedMaxHp"]+")"):i>f+Ge?++this["hpOver"]>=2&&this["report"]("hp-tamper","hp "+i+" over the max "+f):this["hpOver"]=0),!r&&!this["reported"]["has"]("speed-tamper")){const o=this["probe"]["alive"]()&&this["probe"]["live"]()?this["probe"]["speed"]():0;o>f0?++this["fast"]>=o0&&this["report"]("speed-tamper",o["toFixed"](1)+" m/s for "+o0*S/1e3+" s (limit "+f0["toFixed"](1)+")"):this["fast"]=0}if(!this["reported"]["has"]("gl-depth")){const o=this["probe"].gl?.();let s=!1;if(o)try{s=o["isEnabled"](o["DEPTH_TEST"])&&o["getParameter"](o["DEPTH_FUNC"])===o["ALWAYS"]}catch{s=!1}s?++this["depthAlways"]>=u0&&this["report"]("gl-depth","depth test ALWAYS after the frame for "+u0*S/1e3+" s (wallhack)"):this["depthAlways"]=0}if(!this["reported"]["has"]("recoil-tamper")&&this["recoilShots"]>=gx&&this["recoilLow"]>=this["recoilShots"]*Cx&&this["report"]("recoil-tamper",this["recoilLow"]+" of "+this["recoilShots"]+" automatic-weapon shots with the vertical recoil under "+s0+" deg (no recoil)"),!this["reported"]["has"]("gl-hook")&&t>=this["hookAt"]){this["hookAt"]=t+l0;const o=Lx(this["probe"]["scope"]?.()??(typeof document==="undefined"?{}:globalThis),this["probe"]["parentScope"]?this["probe"]["parentScope"]():X());this["lastPatched"]=o,o["length"]&&this["report"]("gl-hook","patched: "+o["join"](", "))}if(t>=this["signalAt"]){this["signalAt"]=t+l0;try{this["pageSignals"](t)}catch(o){console["warn"]("[anti-cheat] signals",o)}}}["heartbeat"](){const t=c;return{n:this["checks"],patched:this["lastPatched"],synth:this["untrustedTotal"],auth:this["probe"]["authoritative"]?.()??!1,gv:1}}get["checkCount"](){return this["checks"]}["checks"]=0;["recoilShots"]=0;["recoilLow"]=0;["lastPatched"]=[];["untrustedTotal"]=0;["untrustedByType"]={};["noteRecoil"](t,x,n){const r=c;n||!yx["has"](t)||!this["probe"]["live"]()||!this["probe"]["alive"]()||(this["recoilShots"]++,x>=s0||this["recoilLow"]++)}["report"](t,x){const n=c;this["reported"]["add"](t),this["findings"]["push"]({kind:t,detail:x}),zx(t,x,!1)}["stop"](){const t=c;this["clock"]?.["stop"]()}}const $x=1e3,xn=2e3;class tn{["probe"];["timer"]=null;["lastAt"]=null;["nextBeatAt"];["activeMs"]=0;["seq"]=0;["wasHidden"]=!1;["onVisibility"]=()=>{const t=c;this["hidden"]()&&this["beat"](performance["now"]())};["sent"]=0;constructor(t,x=performance["now"]()){const n=c;this["probe"]=t,this["nextBeatAt"]=x+Y0}["hidden"](){const t=c;return!(this["probe"]["visible"]?.()??(typeof document==="undefined"||!document["hidden"]))}["start"](){const t=c;this["timer"]||(this["timer"]=setInterval(()=>{const x=t;try{this["sample"](performance["now"]())}catch{}},$x),typeof document!=="undefined"&&document["addEventListener"]("visibilitychange",this["onVisibility"]))}["sample"](t){const x=c,n=this["hidden"]();this["lastAt"]!==null&&!n&&!this["wasHidden"]&&this["probe"]["live"]()&&this["probe"]["alive"]()&&(this["activeMs"]+=Math["min"](xn,Math["max"](0,t-this["lastAt"]))),this["lastAt"]=t,this["wasHidden"]=n,t>=this["nextBeatAt"]&&this["beat"](t)}["beat"](t){const x=c;this["nextBeatAt"]=t+Y0;const n=se({seq:++this["seq"],checks:this["probe"]["checks"](),activeMs:Math["round"](this["activeMs"]),hidden:this["hidden"](),guardProbes:this["probe"]["guardProbes"]?this["probe"]["guardProbes"]():me()});(this["probe"]["send"]?this["probe"]["send"](n):Qx(n))&&this["sent"]++}["stop"](){const t=c;this["timer"]&&clearInterval(this["timer"]),this["timer"]=null,typeof document!=="undefined"&&document["removeEventListener"]("visibilitychange",this["onVisibility"])}}function Qx(e){const t=c,x=K["connection"];if(!x||!x["isOpen"])return!1;try{return ax(x,L0,B0(fe,e,!1)),!0}catch{return!1}}const en=Object["freeze"](Object["defineProperty"]({__proto__:null,AUTOMATION_KEY:Ux,AUTOMATION_STRONG:kx,CHAMS_MESH_CAP:h0,CHEAT_CLIENT_REQ:L0,CHEAT_DETAIL_MAX:M0,CHECK_MS:S,ClientSentinel:Qe,ClockSamples:Jx,ClockWatch:Fx,EXTRA_CANVAS_SHARE:A0,FOREIGN_GAP_MS:wx,FOREIGN_ROWS:dx,GLOBAL_ALLOW:mx,GL_DEPTH_SAMPLES:u0,GL_HOOK_MS:l0,GL_NATIVES:vx,GUARD_SAMPLE_MS:$x,GuardBeatTimer:tn,INPUT_SYNTHETIC_MIN:Dx,OVERLAY_SHARE:Ax,RECOIL_CLASSES:yx,RECOIL_FLOOR_DEG:s0,RECOIL_LOW_SHARE:Cx,RECOIL_MIN_SHOTS:gx,SPEED_LIMIT_MPS:f0,SPEED_SAMPLES:o0,STORE_TRAP_MIN_READS:Kx,TIME_DRIFT:bx,TIME_WINDOWS:z0,TIME_WINDOW_MS:E,TOOL_DOM_IDS:Gx,TOOL_GLOBAL:Nx,TOOL_STORAGE_KEYS:Px,TOOL_SYMBOL:jx,UNKNOWN_GLOBAL_MIN:Ex,armStoreTrap:Zx,automationTraces:Xx,chamsScan:px,cheatReportBody:B0,extraCanvases:Tx,fnPrint:it,freezeGameplayConstants:Mx,looksLikeOverlay:Sx,makeHeapBait:Vx,markCharaMaterial:At,markFxNoDepthMaterial:Tt,patchedNatives:Lx,protoTamper:Bx,registerGameCanvas:zt,registerPlayerRoots:Et,sendCheatSelfReport:zx,sendGuardBeat:Qx,symbolGlobals:qx,toolTraces:Yx,unknownGlobals:Ox},Symbol["toStringTag"],{value:"Module"})),nn=1e3,cn=4e3,rn=3e4,an=3e3,fn=new Uint32Array([1116352408,1899447441,3049323471,3921009573,961987163,1508970993,2453635748,2870763221,3624381080,310598401,607225278,1426881987,1925078388,2162078206,2614888103,3248222580,3835390401,4022224774,264347078,604807628,770255983,1249150122,1555081692,1996064986,2554220882,2821834349,2952996808,3210313671,3336571891,3584528711,113926993,338241895,666307205,773529912,1294757372,1396182291,1695183700,1986661051,2177026350,2456956037,2730485921,2820302411,3259730800,3345764771,3516065817,3600352804,4094571909,275423344,430227734,506948616,659060556,883997877,958139571,1322822218,1537002063,1747873779,1955562222,2024104815,2227730452,2361852424,2428436474,2756734187,3204031479,3329325298]),A=(e,t)=>e>>>t|e<<32-t;function xt(e){const t=c,x=new Uint32Array([1779033703,3144134277,1013904242,2773480762,1359893119,2600822924,528734635,1541459225]),n=e["length"],r=Math["ceil"]((n+9)/64)*64,a=new Uint8Array(r);a["set"](e),a[n]=128;const i=new DataView(a["buffer"]);i["setUint32"](r-8,Math["floor"](n/536870912)),i["setUint32"](r-4,n*8>>>0);const f=new Uint32Array(64);for(let u=0;u<r;u+=64){for(let h=0;h<16;h++)f[h]=i["getUint32"](u+h*4);for(let h=16;h<64;h++){const d=f[h-15],y=f[h-2];f[h]=f[h-16]+(A(d,7)^A(d,18)^d>>>3)+f[h-7]+(A(y,17)^A(y,19)^y>>>10)>>>0}let l=x[0],_=x[1],w=x[2],D=x[3],C=x[4],z=x[5],g=x[6],b=x[7];for(let h=0;h<64;h++){const d=b+(A(C,6)^A(C,11)^A(C,25))+(C&z^~C&g)+fn[h]+f[h]>>>0,y=(A(l,2)^A(l,13)^A(l,22))+(l&_^l&w^_&w)>>>0;b=g,g=z,z=C,C=D+d>>>0,D=w,w=_,_=l,l=d+y>>>0}x[0]=x[0]+l>>>0,x[1]=x[1]+_>>>0,x[2]=x[2]+w>>>0,x[3]=x[3]+D>>>0,x[4]=x[4]+C>>>0,x[5]=x[5]+z>>>0,x[6]=x[6]+g>>>0,x[7]=x[7]+b>>>0}const o=new Uint8Array(32),s=new DataView(o["buffer"]);for(let u=0;u<8;u++)s["setUint32"](u*4,x[u]);return o}async function R(e){const t=c,x=globalThis["crypto"]?.["subtle"];if(x)try{return new Uint8Array(await x["digest"]("SHA-256",e))["subarray"](0,c0)}catch{}return xt(e)["subarray"](0,c0)}async function W(e,t,x=an){const n=c;if(!t["length"])return{action:n0["None"],verdicts:[]};const r=[];let a=n0["None"];for(let i=0;i<t["length"];i+=p0){const f=t["slice"](i,i+p0),o=e["waitFor"](wt,x);try{e["send"](yt,gt(new Z(2+f["length"]*60),f))}catch{return o["catch"](()=>{}),null}let s;try{s=Ct(await o)}catch{return null}if(!s||s["verdicts"]["length"]!==f["length"])return null;a=s["action"],r["push"](...s["verdicts"])}return{action:a,verdicts:r}}async function d0(e,t,x){const n=c;try{const r=await e(t,x);return r.ok?new Uint8Array(await r["arrayBuffer"]()):null}catch{return null}}function on(e,t,x){const n=c;return e+"/assets/"+t+"?pbSeries="+encodeURIComponent(Dt)+"&pbg="+encodeURIComponent(x)}const sn=()=>""+Date["now"]()["toString"](36)+Math["floor"](Math["random"]()*2147483647)["toString"](36);async function un(e,t,x){const n=c;if(!t["length"])return[];const r=[];for(const l of t)r["push"]({kind:Y["Table"],path:l["path"],digest:await R(l["bytes"]),again:!1,origin:!!l["origin"]});const a=await W(e,r,x["ackMs"]);if(!a)return null;const i=t["map"]((l,_)=>({path:l["path"],first:a["verdicts"][_],swapped:!1})),f=i["filter"](l=>l["first"]!==G["Current"]&&l["first"]!==G["Unknown"]);if(!f["length"]||a["action"]===n0["None"])return i;const o=[];for(const l of f)o["push"]({o:l,bytes:await d0(x["get"],on(x["origin"],l["path"],sn()),{cache:"no-store",credentials:"same-origin"})});const s=[];for(const l of o)s["push"]({kind:Y["Table"],path:l.o["path"],digest:l["bytes"]?await R(l["bytes"]):new Uint8Array(c0),again:!0});const u=await W(e,s,x["ackMs"]);if(!u)return i;for(let l=0;l<o["length"];l++){const _=o[l];if(_.o["second"]=u["verdicts"][l],!(!_["bytes"]||u["verdicts"][l]!==G["Current"]))try{x["swap"](_.o["path"],await bt(_["bytes"])),_.o["swapped"]=!0}catch{}}return i}function ln(e=typeof document==="undefined"?null:document,t=typeof performance==="undefined"?[]:performance["getEntriesByType"]("resource"),x=typeof location==="undefined"?"http://localhost/":location["href"]){const n=c,r=new Map,a=i=>{const f=L;if(i)try{const o=new URL(i,x),s=decodeURIComponent(o["pathname"])["slice"](1);vt(s)&&!r["has"](s)&&r["set"](s,o["origin"]+o["pathname"])}catch{}};if(e){for(const i of Array["from"](e["querySelectorAll"]("script[src]")))a(i["src"]);for(const i of Array["from"](e["querySelectorAll"]("link[rel=\"modulepreload\"]")))a(i["href"])
}
for(const i of t)a(i["name"]);
return r
}
  async function _n(e,t,x,n){
  const r=c,a=[...t]["filter"](([u])=>!x["has"](u));
  if(!a["length"])return 0;
  const i=[],f=[];
    for(const[u,l]of a){
      const _=await d0(n["get"],l,{
    cache:"force-cache",credentials:"same-origin"
    }
    );
      x["add"](u),_&&(i["push"]({
    kind:Y["Script"],path:u,digest:await R(_),again:!1
    }
  ),f["push"](l),await new Promise(w=>setTimeout(w,0)))
  }
  const o=await W(e,i,n["ackMs"]);
  if(!o)return null;
  const s=[];
  for(let u=0;
  u<i["length"];
    u++){
    if(o["verdicts"][u]!==G["Foreign"])continue;
      const l=await d0(n["get"],f[u],{
    cache:"reload",credentials:"same-origin"
    }
    );
      l&&s["push"]({
    kind:Y["Script"],path:i[u]["path"],digest:await R(l),again:!0
    }
  )
  }
return s["length"]&&await W(e,s,n["ackMs"]),i["length"]
}
let Z0=!1;
  function pn(){
  const e=c;
  if(Z0||typeof window==="undefined")return!1;
  Z0=!0;
    const t=(l,_)=>dt()(l,_),x=window["location"]["origin"],n=()=>{
    const l=e,_=K["connection"];
  return _&&_["isOpen"]?_:null
  }
  ;
  let r=null,a=0,i=!1,f=0,o=null;
  const s=new Set;
    Lt(()=>{
    const l=n();
  return!!l&&l!==o
  }
  );
    const u=async()=>{
    const l=e;
    if(i)return;
    const _=n();
    if(!_)return;
    const w=Date["now"]();
      if(_!==r&&(r=_,a=w,s["clear"](),f=0),_!==o){
      i=!0;
        try{
        const D=_t();
          if(D["length"]){
            const C=await un(_,D,{
              get:t,origin:x,swap:(z,g)=>{
            ht(z,g)
            }
          }
          );
            if(C===null){
            o=_,T0();
          return
          }
        for(const z of C)z["swapped"]&&console["warn"]("[data-guard] "+z["path"]+": the page's copy was not the server's; this origin's copy is in use")
        }
          T0(),w-a>=cn&&w-f>=rn&&(f=w,await _n(_,ln(),s,{
        get:t
        }
      )===null&&(o=_))
      }
        catch(D){
      console["warn"]("[data-guard]",D)
      }
        finally{
      i=!1
      }
    }
  }
  ;
    return window["setInterval"](()=>{
  u()
  }
    ,nn),lt(()=>{
  u()
  }
),!0
}
const hn=Function["prototype"]["toString"],bn=Reflect["apply"];
  async function q(e){
  const t=c,x=globalThis["crypto"]?.["subtle"];
    if(x)try{
  return new Uint8Array(await x["digest"]("SHA-256",e))
  }
    catch{
  }
return xt(e)
}
  function tt(e=typeof window==="undefined"?null:window){
    const t=c,x=Symbol["for"](v0),n=[],r=new Set,a=(i,f)=>{
    const o=t;
      if(!(!i||r["has"](i))){
      r["add"](i);
        try{
        const s=i[x];
        if((s instanceof Map||s&&typeof s["get"]==="function"&&typeof s["forEach"]==="function")&&n["push"](s),f>=2)return;
        const u=i["frames"]??i,l=Number(u["length"])||0;
        for(let _=0;
        _<Math["min"](l,16);
      _++)a(u[_],f+1)
      }
        catch{
      }
    }
  }
  ;
return a(e,0),n
}
const S0=new TextEncoder;
  function V(e){
  const t=c;
    try{
  return typeof e==="function"?String(bn(hn,e,[])):null
  }
    catch{
  return null
  }
}
  function H(e,t){
  const x=c,n=e?.["get"](t);
return Array["isArray"](n)?n["length"]>i0?n["slice"](0,i0):n:[]
}
let J=new WeakMap;
  function et(e){
  const t=c,x=J["get"](e);
return x&&x["fns"]["length"]===e["length"]&&x["fns"]["every"]((n,r)=>n===e[r])?x["digest"]:null
}
  async function dn(e){
  const t=c,x=et(e);
  if(x)return x;
  const n=e["slice"](),r=await q(_x(n["map"](a=>S0["encode"](V(a)??""))));
    return J["set"](e,{
  fns:n,digest:r
  }
),r
}
const t0=(e,t)=>e["filter"](x=>x["has"](t))["slice"](0,sx),wn=3,yn=50,k0=typeof requestAnimationFrame==="function"?requestAnimationFrame["bind"](globalThis):null,X0=typeof MessageChannel==="function"?MessageChannel:null,e0=()=>performance["now"]();
  function gn(){
    return new Promise(e=>{
    const t=L;
    let x=!0;
      const n=()=>{
    x&&(x=!1,e())
    }
      ,r=()=>{
      const i=L;
        if(!X0){
        setTimeout(n,0);
      return
      }
      const f=new X0;
        f["port1"]["onmessage"]=()=>{
        const o=i;
      f["port1"]["close"](),n()
      }
    ,f["port2"]["postMessage"](0)
    }
    ,a=typeof document!=="undefined"&&document["visibilityState"]==="hidden";
      if(!k0||a){
      r();
    return
    }
  k0(r),setTimeout(n,yn)
  }
)
}
  class Cn{
  at=e0();
  ms;
  ["wait"];
  ["pauses"]=0;
    constructor(t,x){
    const n=c;
  this.ms=t,this["wait"]=x
  }
    ["over"](){
  return e0()-this.at>=this.ms
  }
    async["pause"](){
    const t=c;
  this["pauses"]++,await this["wait"](),this.at=e0()
  }
}
  async function Dn(e,t){
  const x=c,n=et(e);
  if(n)return n;
  const r=e["slice"](),a=[];
  for(const f of r)t["over"]()&&await t["pause"](),a["push"](S0["encode"](V(f)??""));
  t["over"]()&&await t["pause"]();
  const i=await q(_x(a));
    return J["set"](e,{
  fns:r,digest:i
  }
),i
}
  function vn(){
J=new WeakMap
}
  async function nt(e,t,x){
    const n=c,r={
  id:e.id,op:e.op,chunks:[],marks:new Uint8Array(0),dump:""
  }
  ;
    if(e.op===p["Dump"]){
    const s=t0(t,e["path"])[e["realm"]];
  return r["dump"]=(s?V(H(s,e["path"])[e["pick"]])??"":"")["slice"](0,lx),r
  }
    if(e.op===p["Locate"]){
    const s=await Promise["all"](H(t0(t,e["path"])[e["realm"]],e["path"])["map"](u=>q(S0["encode"](V(u)??""))));
  return r["marks"]=new Uint8Array(s["length"]*T),s["forEach"]((u,l)=>r["marks"]["set"](u["subarray"](0,T),l*T)),r
  }
  const a=x?.["sliceMs"]??(Mt("proof")?wn:0),i=a>0?new Cn(a,x?.["pause"]??gn):null,f=[];
    for(const s of t)s["forEach"]((u,l)=>{
    const _=n;
  typeof l==="string"&&!f["includes"](l)&&f["push"](l)
  }
  );
  const o=[];
    for(const s of f["slice"](0,ux)){
      const u=t0(t,s),l={
    path:s,count:H(u[0],s)["length"],proofs:[]
    }
    ;
    r["chunks"]["push"](l);
    for(let _=0;
    _<u["length"];
      _++){
      let w;
        i?(i["over"]()&&await i["pause"](),w=await Dn(H(u[_],s),i)):w=await dn(H(u[_],s)),o["push"](q(Oe(e["nonce"],w))["then"](D=>{
        const C=n;
      l["proofs"][_]=D["subarray"](0,ox)
      }
    ))
    }
  }
return await Promise["all"](o),x&&(x["pauses"]=i?i["pauses"]:0),r
}
  function Ln(e,t=()=>tt()){
    return e.on((x,n)=>{
    const r=L;
    if(x!==Ee)return;
    const a=Ne(n);
      a&&nt(a,t())["then"](i=>{
      const f=r;
    e["isOpen"]&&e["send"](He,hx(new Z(1024),i))
    }
      )["catch"](()=>{
    }
  )
  }
)
}
let J0=!1;
  function mn(){
  const e=c;
  if(J0||typeof window==="undefined")return!1;
  J0=!0;
  let t=null,x=null;
    const n=()=>{
    const r=e,a=K["connection"];
      if(a!==t&&(x?.(),t=a,x=null,a&&typeof a.on==="function"))try{
    x=Ln(a)
    }
      catch{
    t=null
    }
  }
  ;
    return n(),window["setInterval"](n,500),g0&&(window["__pbAttest"]={
  answer:nt,stores:tt,forget:vn,write:hx,PacketWriter:Z
  }
),!0
}
  export{
Qe as C,g0 as D,tn as G,pn as a,mn as b,An as c,St as d,zt as e,Et as f,y0 as g,Tt as h,Tn as i,H0 as j,It as k,At as m,Sn as p,Bn as r
}
;
;
(globalThis[Symbol.for("pb.attest")]??=new Map).set("bundle/slotCore-Bt-v408P.js",[zt,Bt,St,pt,Ht,It,Ot,E0,Nt,y0,An,Sn,H0,Ut,N0,nx,cx,L,Wt,qt,Vt,P0,F,Jt,te,ee,ne,ce,re,ae,ie,ax,O,se,ye,ge,Ce,Me,ze,Be,Se,Te,pe,me,Tn,Ie,_x,Oe,Ne,hx,Lx,X,_0,Mx,B0,zx,Bx,Sx,Tx,px,Hx,Ix,Ox,Yx,qe,Rx,Wx,qx,Vx,Zx,Xx,$e,Jx,Fx,Qe,tn,Qx,xt,R,W,d0,on,sn,un,ln,_n,pn,q,tt,V,H,et,dn,t0,gn,Cn,Dn,nt,Ln,mn]);

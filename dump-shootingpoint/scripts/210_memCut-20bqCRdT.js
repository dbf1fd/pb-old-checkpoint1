const r=["rate","ktx","hud"];function a(t,c=!0){const e=new URLSearchParams(t),n=e.get("memcut"),s=n==="0"?!1:n==="1"?!0:c,o=new Set(s?r:[]);for(const u of(e.get("memcutx")??"").split(","))o.delete(u.trim());return o}let m=null;const f=()=>m??=a(typeof location>"u"?"":location.search);function l(t){return f().has(t)}export{l as m};

;(globalThis[Symbol.for("pb.attest")]??=new Map).set("bundle/memCut-20bqCRdT.js",[a,f]);

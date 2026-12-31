import{l as r}from"./qualityTier-Bz253zn9.js";import{w as a}from"./touchDevice-DF2UNOhY.js";function i(){try{return r(navigator)||a()}catch{return!1}}function o(e,n=i){return!e.isTrusted||e.code!=="Escape"&&e.key!=="Escape"||e.defaultPrevented||!n()?!1:(e.preventDefault(),!0)}let t=!1;function d(){t||typeof window>"u"||typeof window.addEventListener!="function"||(t=!0,window.addEventListener("keydown",e=>{o(e)}))}export{d as i};

;(globalThis[Symbol.for("pb.attest")]??=new Map).set("bundle/escapeGuard-BIBvjD-W.js",[i,o,d]);

const o=e=>Number.isFinite(e)&&e>0&&e<180;function t(e){const n=e.extType?.toLowerCase();return n==="silencer"||n==="directmelee"||n==="crossfire"||n==="grenadelauncher"?"none":n==="3dscope"?e.zoomType===3&&(e.maxScopeLevel??1)>0?"lens":"none":e.zoomType===3&&o(e.fovOnScope)&&(e.maxScopeLevel??1)>0?"scope":(e.zoomType===2||e.zoomType===4&&n==="steadyaim")&&o(e.fovOnZoom)?"zoom":"none"}export{t as w};

;(globalThis[Symbol.for("pb.attest")]??=new Map).set("bundle/aimMode-Bq3ggx_I.js",[t]);

import{aa as P,Z as H,ad as Q,j as Z,a6 as m,K as q,T as J,aQ as Y,ah as ee,aR as te,ae,N as se,bb as oe,a2 as ie,b1 as ne,bc as re,d as ce,p as le,bd as pe}from"./vendor-three-9kvY8qaC.js";import{P as R,z as fe,d as ue,E as he,F as ge}from"./pbLighting-BEMphYxt.js";const o={checked:!1,ok:!1,why:"",wideChecked:!1,wideOk:!1,wideWhy:""},de=()=>o.checked&&o.ok,ye=()=>de()&&o.wideChecked&&o.wideOk,we=`precision highp float;
in vec3 position;
in vec2 uv;
in float pbLayer;
out vec2 vUv;
out float vPbLayer;
void main() { vUv = uv; vPbLayer = pbLayer; gl_Position = vec4(position.xy, 0.0, 1.0); }`,be=(e,u)=>`precision highp float;
precision highp sampler2D;
in vec2 vUv;
in float vPbLayer;
out vec4 result;
${e}
#define PB_TOON
${ge}
uniform float pbToonLayers[${u}];
void main() {
  result = pbMultiMap(vUv, vPbLayer);
  if (pbToonLayers[int(vPbLayer + 0.5)] > 0.5)
    result.rgb = pbToon(result.rgb, vec3(0., 0., 1.), vec3(0., 0., 1.), 0.0);
}`,O=e=>[(20+e*30)%256,((250-e*30)%256+256)%256,(e*97+40)%256,255];function U(e,u,s){const c=e.getContext();if(typeof c.texStorage3D!="function")return"webgl1";if(c.isContextLost())return"context-lost";if(c.getParameter(c.MAX_TEXTURE_IMAGE_UNITS)<s+4)return"texture-units";const h=16,g=s,A=e.getRenderTarget(),B=e.getActiveCubeFace(),E=e.getActiveMipmapLevel(),I=e.getViewport(new P),$=e.getScissor(new P),F=e.getScissorTest(),W=e.autoClear,N=e.xr.enabled,D=e.getClearColor(new H),G=e.getClearAlpha(),w=new Q(h,g,{depthBuffer:!1,stencilBuffer:!1}),v=[],y=[],T=[],M=[];for(let a=0;a<s;a++){const n=-1+2*a/s,r=-1+2*(a+1)/s,t=a*4;v.push(-1,n,0,1,n,0,1,r,0,-1,r,0),y.push(0,0,3,0,3,3,0,3),T.push(a,a,a,a),M.push(t,t+1,t+2,t,t+2,t+3)}const f=new Z;f.setAttribute("position",new m(v,3)),f.setAttribute("uv",new m(y,2)),f.setAttribute("pbLayer",new m(T,1)),f.setIndex(M);const C=[],L={};for(let a=0;a<s;a++){const n=O(a),r=new Uint8Array(4*4*4);for(let l=0;l<16;l++)r.set(n,l*4);const t=new q(r,4,4,J,Y);t.wrapS=t.wrapT=ee,t.minFilter=te,t.magFilter=ae,t.generateMipmaps=!0,t.colorSpace=se,t.needsUpdate=!0,C.push(t),L[`pbMap${a}`]={value:t}}const k=Array.from({length:s},(a,n)=>n%2),x=new oe({glslVersion:re,vertexShader:we,fragmentShader:be(u,s),uniforms:{...L,pbToonLayers:{value:k}},depthTest:!1,depthWrite:!1,blending:ne,side:ie}),S=new ce,_=new le(f,x),V=new pe;_.frustumCulled=!1,S.add(_);try{for(let t=0;t<16&&c.getError()!==c.NO_ERROR;t++);e.xr.enabled=!1,e.autoClear=!1,e.setRenderTarget(w),e.setScissorTest(!1),e.setClearColor(0,0),e.clear(),e.render(S,V);const a=new Uint8Array(h*g*4);e.readRenderTargetPixels(w,0,0,h,g,a);const n=c.getError();if(n!==c.NO_ERROR)return`gl-${n}`;let r=0;for(let t=0;t<g;t++)for(let l=0;l<h;l++){const K=(t*h+l)*4,i=O(t);if(k[t]){const p=i[0]*.27+i[1]*.63+i[2]*.1,X=(Math.max(i[0],i[1],i[2])-Math.min(i[0],i[1],i[2]))/255,b=Math.min(1,Math.max(0,(X-.36)/(.84-.36))),j=1.46-.22*b*b*(3-2*b),z=.675+.042+.332;for(let d=0;d<3;d++)i[d]=Math.min(255,Math.max(0,(p+(i[d]-p)*j)*z))}for(let p=0;p<4;p++)if(Math.abs(a[K+p]-i[p])>3){r++;break}}return r?`pixels-${r}`:""}catch(a){return`check-${a instanceof Error?a.name:"error"}`}finally{e.setRenderTarget(A,B,E),e.setViewport(I),e.setScissor($),e.setScissorTest(F),e.setClearColor(D,G),e.autoClear=W,e.xr.enabled=N,f.dispose(),x.dispose(),w.dispose();for(const a of C)a.dispose()}}function Te(e,u=!1){if(!o.checked){o.checked=!0;const s=U(e,fe,R);o.ok=!s,o.why=s,s&&console.warn(`[charMerge] multi-picture bodies off: ${s}`)}if(u&&o.ok&&!o.wideChecked){o.wideChecked=!0;const s=U(e,he,ue);o.wideOk=!s,o.wideWhy=s,s&&console.warn(`[charMerge] bodies with more than ${R} pictures keep the head as its own draw: ${s}`)}return o.ok}export{ye as a,Te as b,de as c,o as d};

;(globalThis[Symbol.for("pb.attest")]??=new Map).set("bundle/charaMultiCheck-2LIhByrN.js",[be,O,U,Te]);

import{an as ye,aO as De,ao as _e,ax as xe,av as we,ae as Fe,G as Ae,H as Se,Z as h,aP as U,D as ee,aQ as Ee,V as u,b as N,a1 as I,m as x,aR as Be,N as ae,J as Te,K as Ue,aG as Re,aS as Ce,aT as Ne}from"./vendor-three-Bi3UkfRw.js";import{g as $,c as le}from"./settings-B8_jGZBF.js";import{l as Ie,d as ze}from"./compressedTex-DNUSWUy8.js";import{b as Oe}from"./assetMap-CTKsw6o0.js";import{m as X}from"./pb-guard-DPmxlZ0S.js";function We(e,a=e){const r=e.userData.pbWorldRender;if(r?.version===1){if(r.blend){const{src:t,dst:n,op:i}=r.blend;if(t!==5||n!==3&&n!==6||i!==1)throw new Error("Unsupported map blend state");a.transparent=!0,a.blending=ye,a.blendEquation=De,a.blendSrc=_e,a.blendDst=n===3?xe:we,a.premultipliedAlpha=!1}if(r.alphaTest!==void 0){a.alphaTest=r.alphaTest;const t=a.uniforms;t?.alphaTest&&(t.alphaTest.value=r.alphaTest)}r.depthWrite!==void 0&&(a.depthWrite=r.depthWrite),r.depthTest!==void 0&&(a.depthTest=r.depthTest)}}const c=typeof location>"u"||new URLSearchParams(location.search).get("pblight")!=="1",o={pbAmbient:{value:new u(1,1,1)},pbLightDir:{value:new u(0,1,0)},pbLightDiffuse:{value:new I(0,0,0,1)},pbLightSpecular:{value:new I(0,0,0,1)},pbEnvMap:{value:null},pbHasEnv:{value:0},pbEnvAvg:{value:Array.from({length:6},()=>new u)},pbFogMode:{value:0},pbFogColor:{value:new u(1,1,1)},pbFogParams:{value:new u(1,1e3,1)}},P=new Set;let z=!1;function pe(e){const a=$();return e.userData.pbFullLook?{...a,normalMap:!0,specularMap:!0,reflection:!0}:a}function w(e){const a={};if(e.userData.pbArray&&(a.PB_ARRAY=""),e.userData.pbMulti&&(a.PB_MULTI=""),e.userData.pbMultiWide&&(a.PB_MULTI_WIDE=""),c)a.PBM_LIGHT="",e.userData.pbFullLook&&(a.PBM_VIEW="");else if(!e.userData.pbLowEnvironment){const n=pe(e),i=e.uniforms,p=o.pbHasEnv.value>0;n.normalMap&&i.hasNormal.value&&(a.PB_NORMAL=""),i.hasSpec.value&&(a.PB_SPECMAP="",n.specularMap&&(a.PB_SPEC="")),n.reflection&&(i.hasEmissive.value&&(a.PB_EMISSIVE=""),i.hasRef.value&&p&&(a.PB_REFLECT="")),n.ibl&&p&&(a.PB_IBL=""),n.rimLight&&(a.PB_RIM="")}const r=e.defines??{},t=Object.keys(a);t.length===Object.keys(r).length&&t.every(n=>n in r)||(e.defines=a,e.needsUpdate=!0)}function j(){for(const e of P)w(e)}const A=new Set,re=new WeakMap,O=new WeakMap;function q(e){const a=pe(e);let r=re.get(e);r||re.set(e,r=new Set);const t=(n,i,p,l)=>{if(!n||typeof i!="string"||r.has(p))return;r.add(p);const s=Ie(i).then(f=>{if(!f)throw new Error(`Material texture could not load: ${i}`);e.userData.pbKeepCanvas&&(f.userData.pbKeepCanvas=!0),e.uniforms[p].value=f,e.uniforms[l].value=1,w(e)});let v=O.get(e);v||O.set(e,v=new Map),v.set(p,s),s.catch(()=>{r.delete(p)})};t(!c&&a.normalMap,e.userData.pbNormalUrl,"normalMap","hasNormal"),t(!c&&(a.specularMap||a.ibl),e.userData.pbSpecUrl,"specMap","hasSpec"),t(!c&&a.reflection,e.userData.pbRefUrl,"refMap","hasRef"),t(!c&&a.reflection,e.userData.pbEmissiveUrl,"emissiveMap","hasEmissive")}let W=null,G=null,ue=Promise.resolve();function E(){if(c)return;const e=W,a=$();!e||e===G||!(a.reflection||a.ibl||z)||(G=e,ue=ze(e).then(r=>{if(e!==W)return r?.tex.dispose();if(o.pbEnvMap.value=r?.tex??null,o.pbHasEnv.value=r?1:0,r)for(let t=0;t<6;t++)o.pbEnvAvg.value[t].fromArray(r.avg,t*3);j()}))}async function ia(e){const a=new Set;e.traverse(r=>{const t=r.material;for(const n of Array.isArray(t)?t:t?[t]:[])if(A.has(n)){q(n);for(const i of O.get(n)?.values()??[])a.add(i)}}),E(),await Promise.all([...a,ue])}function te(e){W=e,G=null,o.pbEnvMap.value?.dispose(),o.pbEnvMap.value=null,o.pbHasEnv.value=0,j(),E()}le(()=>{for(const e of A)q(e);j(),E()});let K=null,S=new u(.588,.588,.588);const B=new Set;function oa(){return K}const Ge=new Set(["deadtown"]);async function sa(e){let a=null;const r=/\/maps\/([^/]+)\/lighting\.json$/.exec(e)?.[1];if(!Oe(e)||r&&Ge.has(r))return ne(null),te(null),null;try{const t=await fetch(e),n=t.headers.get("content-type")??"";t.ok&&!n.includes("text/html")&&(a=await t.json())}catch{a=null}return ne(a),te(a?.envRef?e.replace(/lighting.json$/,a.envRef):null),a}function ne(e){if(K=e,he=!c&&e?.lightVolume?Je(e.lightVolume):null,!e)return;o.pbAmbient.value.fromArray(e.ambient),S=new u().fromArray(e.defaultDiffuse),e.light?(o.pbLightDir.value.fromArray(e.light.dirToLight).normalize(),o.pbLightDiffuse.value.fromArray(e.light.diffuse),o.pbLightSpecular.value.fromArray(e.light.specular)):o.pbLightDiffuse.value.set(0,0,0,1);const a=e.fog.find(r=>r.index===0);o.pbFogMode.value=a&&a.enable?a.mode:0,a&&(o.pbFogColor.value.set(a.color[0]/255,a.color[1]/255,a.color[2]/255),o.pbFogParams.value.set(a.near,a.far,a.density));for(const r of B)r.reset()}function la(e,a){e.toneMapping=Fe,e.toneMappingExposure=1;const r=c?void 0:K?.fog.find(t=>t.index===0);if(r&&r.enable){const t=new h().setRGB(r.color[0]/255,r.color[1]/255,r.color[2]/255,N);a.fog=r.mode===3?new Ce(t,r.near,r.far):r.mode===2?new Ne(t,r.density):null}else a.fog=null}function pa(){const e=new Ae;if(e.name="pbFallbackLights",c){e.add(new Se(new h().setRGB(1,1,1,U),new h().setRGB(80/255,80/255,90/255,U),Math.PI));const i=new ee(new h().setRGB(1,1,1,U),.6*Math.PI);return i.position.set(30,60,20),e.add(i),e}const a=o.pbAmbient.value,r=o.pbLightDiffuse.value,t=S;e.add(new Ee(new h().setRGB(a.x,a.y,a.z,N),Math.PI));const n=new ee(new h().setRGB(Math.min(1,r.x*t.x),Math.min(1,r.y*t.y),Math.min(1,r.z*t.z),N),Math.PI);return n.position.copy(o.pbLightDir.value).multiplyScalar(50),e.add(n),e}const Y=`
vec3 pbmLin(vec3 c) { return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(vec3(0.04045), c)); }
vec3 pbmOut(vec3 c) { c = clamp(c, 0.0, 1.0); return mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, step(vec3(0.0031308), c)); }
uniform int pbFogMode;
uniform vec3 pbFogColor;
uniform vec3 pbFogParams;
varying float vPbFogDepth;
vec3 pbFog(vec3 c) {
  if (pbFogMode == 0) return c;
  float z = vPbFogDepth, f;
  if (pbFogMode == 3) f = (pbFogParams.y - z) / (pbFogParams.y - pbFogParams.x);
  else if (pbFogMode == 1) f = exp(-pbFogParams.z * z);
  else f = exp(-(pbFogParams.z * z) * (pbFogParams.z * z));
  return mix(pbFogColor, c, clamp(f, 0.0, 1.0));
}`,ve=`
#ifdef PB_LUX_OFF
varying vec3 vPbView;
#endif`,fe=`
#ifdef PB_LUX_OFF
varying vec3 vPbView;
vec3 pbFlatLight() {
  vec3 n = normalize(cross(dFdx(vPbView), dFdy(vPbView))); // view space, towards the camera (either side of a face)
  n = (vec4(n, 0.0) * viewMatrix).xyz; // world space: the view rotation's transpose
  return mix(vec3(0.31373, 0.31373, 0.35294), vec3(1.0), 0.5 * n.y + 0.5) + 0.6 * max(dot(n, vec3(0.428571, 0.857143, 0.285714)), 0.0);
}
#endif`,Ve=`
#include <common>
#ifndef USE_UV1
attribute vec2 uv1;
#endif
varying vec2 vPbUv;
varying vec2 vPbUv1;
varying float vPbFogDepth;
${ve}
void main() {
  vPbUv = uv;
  vPbUv1 = uv1;
  #include <begin_vertex>
  #include <project_vertex>
  vPbFogDepth = -mvPosition.z; // table fog: view-space depth (W-friendly projection)
#ifdef PB_LUX_OFF
  vPbView = mvPosition.xyz;
#endif
}`,ke=`
uniform sampler2D map;
uniform sampler2D luxMap;
uniform vec4 pbLightDiffuse;
uniform float alphaTest;
varying vec2 vPbUv;
varying vec2 vPbUv1;
${Y}
${fe}
void main() {
  vec4 D = texture2D(map, vPbUv);
#ifdef PB_LUX_OFF
  float a = D.a * pbLightDiffuse.a;
  if (a <= alphaTest) discard;
#ifdef PBM_LIGHT
  gl_FragColor = vec4(pbmOut(pbmLin(D.rgb) * pbFlatLight()), a);
#else
  gl_FragColor = vec4(pbFog(clamp(D.rgb * pbFlatLight(), 0.0, 1.0)), a);
#endif
#else
  vec3 L = texture2D(luxMap, vPbUv1).rgb;
  float a = D.a * pbLightDiffuse.a;
  if (a <= alphaTest) discard;
#ifdef PBM_LIGHT
  gl_FragColor = vec4(pbmOut(pbmLin(D.rgb) * pbmLin(L) * 4.59), a); return; // MeshBasicMaterial + lightMap 4.59
#endif
  vec3 c = 2.0 * D.rgb * (L * ((L + D.rgb) * 0.3 + 1.0)); // Phong_DLX_Dir_
  gl_FragColor = vec4(pbFog(clamp(c, 0.0, 1.0)), a);
#endif
}`,J=`
#include <common>
#include <skinning_pars_vertex>
varying vec2 vPbUv;
varying vec3 vPbNormal;
varying vec3 vPbWorldPos;
varying float vPbFogDepth;
#if defined(PB_ARRAY) || defined(PB_MULTI)
attribute float pbLayer;
varying float vPbLayer;
#endif
void main() {
  vPbUv = uv;
#if defined(PB_ARRAY) || defined(PB_MULTI)
  vPbLayer = pbLayer;
#endif
  #include <beginnormal_vertex>
  #include <skinbase_vertex>
  #include <skinnormal_vertex>
  #include <defaultnormal_vertex>
  #include <begin_vertex>
  #include <skinning_vertex>
  #include <project_vertex>
  vPbNormal = inverseTransformDirection(transformedNormal, viewMatrix); // vs_1_1: normalised per vertex
  vPbWorldPos = (modelMatrix * vec4(transformed, 1.0)).xyz;
  vPbFogDepth = -mvPosition.z;
}`,V=8,He=`
uniform sampler2D pbMap0;
uniform sampler2D pbMap1;
uniform sampler2D pbMap2;
uniform sampler2D pbMap3;
uniform sampler2D pbMap4;
uniform sampler2D pbMap5;
uniform sampler2D pbMap6;
uniform sampler2D pbMap7;
vec4 pbMultiMap(vec2 uv, float layer) {
  vec2 dx = dFdx(uv), dy = dFdy(uv);
  int l = int(layer + 0.5);
  if (l == 0) return textureGrad(pbMap0, uv, dx, dy);
  if (l == 1) return textureGrad(pbMap1, uv, dx, dy);
  if (l == 2) return textureGrad(pbMap2, uv, dx, dy);
  if (l == 3) return textureGrad(pbMap3, uv, dx, dy);
  if (l == 4) return textureGrad(pbMap4, uv, dx, dy);
  if (l == 5) return textureGrad(pbMap5, uv, dx, dy);
  if (l == 6) return textureGrad(pbMap6, uv, dx, dy);
  return textureGrad(pbMap7, uv, dx, dy);
}`,D=12,$e=`
${Array.from({length:D},(e,a)=>`uniform sampler2D pbMap${a};`).join(`
`)}
vec4 pbMultiMap(vec2 uv, float layer) {
  vec2 dx = dFdx(uv), dy = dFdy(uv);
  int l = int(layer + 0.5);
${Array.from({length:D-1},(e,a)=>`  if (l == ${a}) return textureGrad(pbMap${a}, uv, dx, dy);`).join(`
`)}
  return textureGrad(pbMap${D-1}, uv, dx, dy);
}`,Q=`
uniform sampler2D map;
uniform float hasMap;
uniform sampler2D normalMap;
uniform sampler2D specMap;
#ifdef PB_MULTI
#ifdef PB_MULTI_WIDE
${$e}
uniform float pbAlphaTests[${D}];
#else
${He}
uniform float pbAlphaTests[${V}];
#endif
varying float vPbLayer;
#define PB_MAP(uv) pbMultiMap(uv, vPbLayer)
#define PB_NORMAL_MAP(uv) texture2D(normalMap, uv)
#define PB_SPEC_MAP(uv) texture2D(specMap, uv)
#define PB_ALPHA_TEST pbAlphaTests[int(vPbLayer + 0.5)]
#elif defined(PB_ARRAY)
uniform sampler2DArray mapArr;
uniform sampler2DArray normalArr;
uniform sampler2DArray specArr;
varying float vPbLayer;
#define PB_MAP(uv) texture(mapArr, vec3(uv, vPbLayer))
#define PB_NORMAL_MAP(uv) texture(normalArr, vec3(uv, vPbLayer))
#define PB_SPEC_MAP(uv) texture(specArr, vec3(uv, vPbLayer))
#define PB_ALPHA_TEST alphaTest
#else
#define PB_MAP(uv) texture2D(map, uv)
#define PB_NORMAL_MAP(uv) texture2D(normalMap, uv)
#define PB_SPEC_MAP(uv) texture2D(specMap, uv)
#define PB_ALPHA_TEST alphaTest
#endif
uniform sampler2D refMap;
uniform samplerCube pbEnvMap;
uniform vec3 pbEnvAvg[6];
uniform sampler2D emissiveMap;
uniform vec3 emissiveColor;
uniform vec3 baseColor;
uniform vec3 pbAmbient;
uniform vec3 pbLightDir;
uniform vec4 pbLightDiffuse;
uniform vec4 pbLightSpecular;
uniform vec4 mtlDiffuse;
uniform vec3 mtlSpecular;
uniform float mtlShininess;
uniform float alphaTest;
uniform float useFog;
varying vec2 vPbUv;
varying vec3 vPbNormal;
varying vec3 vPbWorldPos;
${Y}
float d3dPow(float x, float y) { return y <= 0.0 ? 1.0 : pow(x, y); }
void main() {
  vec4 D = hasMap > 0.5 ? PB_MAP(vPbUv) : vec4(1.0);
  D.rgb *= baseColor;
  vec3 N = vPbNormal;                        // interpolated, not renormalised (ps_2_x uses t1 directly)
#ifdef PB_NORMAL
  {
    // Phong_DN*: n = x*T - y*B + sqrt(1-x^2-y^2)*N. The vertex tangent/binormal in the
    // i3 VA30 are not reliable (zero in half the triangles), so the frame comes from screen derivatives (cotangent frame).
    // [INFERIDO] sign: in the vertex data T = +dP/du and B = -dP/dv (measured on Weapon_AK-47_PBIC2013, B only where non-zero), so
    // -y*B = +y*dP/dv: the D3D map is a GL map with G flipped; uv here is the glTF/D3D one (v down), no flip needed.
    vec3 Ng = normalize(vPbNormal);
    vec3 dp1 = dFdx(vPbWorldPos), dp2 = dFdy(vPbWorldPos);
    vec2 duv1 = dFdx(vPbUv), duv2 = dFdy(vPbUv);
    vec3 dp2perp = cross(dp2, Ng), dp1perp = cross(Ng, dp1);
    vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
    vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;
    float inv = inversesqrt(max(max(dot(T, T), dot(B, B)), 1e-20));
    vec2 xy = PB_NORMAL_MAP(vPbUv).rg * 2.0 - 1.0;
    N = normalize(xy.x * T * inv + xy.y * B * inv + sqrt(max(1.0 - dot(xy, xy), 0.0)) * Ng); // bytecode: nrm r1.xyz
  }
#endif
  vec3 L = pbLightDir;
  vec4 LD = pbLightDiffuse * mtlDiffuse;     // g_vLightDiffuse0
  float a = D.a * LD.a;
  if (a <= PB_ALPHA_TEST) discard;
#ifdef PBM_LIGHT
  {
    // MeshLambertMaterial: D * (hemisphere + directional), linear; the viewmodel's lights are in its camera's frame
#ifdef PBM_VIEW
    vec3 Nl = normalize((viewMatrix * vec4(N, 0.0)).xyz), Ld = vec3(0.0, 1.0, 0.0);
    float Li = 0.5;
#else
    vec3 Nl = normalize(N), Ld = vec3(0.4286, 0.8571, 0.2857);
    float Li = 0.6;
#endif
    vec3 irr = mix(vec3(0.3137, 0.3137, 0.3529), vec3(1.0), 0.5 * Nl.y + 0.5) + Li * max(dot(Nl, Ld), 0.0);
    gl_FragColor = vec4(pbmOut(pbmLin(D.rgb) * irr), a);
    return;
  }
#endif
  float nl = dot(L, N);
  float ndl = clamp(nl, 0.0, 1.0);
  vec3 R = 2.0 * nl * N - L;
  vec3 V = normalize(cameraPosition - vPbWorldPos);
  float rv = clamp(dot(R, V), 0.0, 1.0);
  // d3dPow: ps_2_x pow = exp2(y * log2(x)) with the D3D9 rule 0 * anything = 0, so pow(0, 0) = 1. GLSL pow(0, 0) is NaN:
  // spec maps with alpha 0 (as-50_beyond_spec, coltppython_holder_spec 100 %) painted every R.V = 0 texel black.
#ifdef PB_SPEC
  vec4 S = PB_SPEC_MAP(vPbUv);               // Phong_*S*: specMap.rgb*2 * pow(R.V, specMap.a*255)
  vec3 spec = S.rgb * 2.0 * d3dPow(rv, S.a * 255.0);
#else
  vec3 spec = d3dPow(rv, mtlShininess) * pbLightSpecular.rgb * mtlSpecular; // g_vLightSpecular0
#endif
  vec3 k = (D.rgb + ndl) * 0.3 + 1.0;
  vec3 c = LD.rgb * (ndl * (D.rgb * k + spec)) + D.rgb * pbAmbient;   // Phong_D_Dir_
#ifdef PB_EMISSIVE
  c += texture2D(emissiveMap, vPbUv).rgb * emissiveColor * 4.0; // Phong_*E*: E * g_vMtlEmissive * 4
#endif
#ifdef PB_REFLECT
  {
    // Phong_*RM*: rgb += texCUBE(g_texReflect, g_mInvView * reflect(nrm(viewPos), N)) * reflectMask.rgb (additive, unlit). Done in world space:
    // the world coordinates are the D3D ones (cubemap +Y face = sky, measured), so no axis swap. [INFERIDO] face orientation / no x flip.
    vec3 Rw = reflect(normalize(vPbWorldPos - cameraPosition), normalize(N));
    c += textureCube(pbEnvMap, Rw).rgb * texture2D(refMap, vPbUv).rgb;
  }
#endif
#if defined(PB_RIM) || defined(PB_IBL)
  {
    // DX11 "máximo" (ini [DX11] RimLight / IBL): only booleans exist in the clients, the HLSL is encrypted.
    // Everything below is [RECRIADO]; constants are conservative guesses, not exe values.
    vec3 Nn = normalize(N);
    float mapLight = clamp(dot(pbAmbient + pbLightDiffuse.rgb, vec3(0.3333)), 0.0, 1.0); // dark map = no neon
#ifdef PB_IBL
    {
      // IBL diffuse: the env_ref.dds has no mips, so the CPU averaged each face (pbEnvAvg, cubeFaceAverages); blend the 6 colours by N^2
      // per axis (sign picks +/- face, same GL face order as the reflection sample) x albedo.
      vec3 w2 = Nn * Nn;
      vec3 irr = w2.x * (Nn.x >= 0.0 ? pbEnvAvg[0] : pbEnvAvg[1]) + w2.y * (Nn.y >= 0.0 ? pbEnvAvg[2] : pbEnvAvg[3]) + w2.z * (Nn.z >= 0.0 ? pbEnvAvg[4] : pbEnvAvg[5]);
      c += D.rgb * irr * 0.35;
      // IBL specular: sharp sample along reflect(V) x existing spec map (or its mean without one), fresnel-weighted.
      vec3 Vi = normalize(cameraPosition - vPbWorldPos);
      float fres = 0.04 + 0.96 * pow(1.0 - clamp(dot(Nn, Vi), 0.0, 1.0), 5.0);
#ifdef PB_SPECMAP
      vec3 sc = PB_SPEC_MAP(vPbUv).rgb;
#else
      vec3 sc = vec3(0.5);
#endif
      c += textureCube(pbEnvMap, reflect(-Vi, Nn), 2.0).rgb * sc * (0.25 + fres) * 0.5;
    }
#endif
#ifdef PB_RIM
    // Rim: pow(1-N.V, 3) * color * 0.5, additive, scaled by map light (ambient + directional).
    {
      float rim = pow(1.0 - clamp(dot(Nn, normalize(cameraPosition - vPbWorldPos)), 0.0, 1.0), 3.0);
      c += rim * vec3(0.85, 0.9, 1.0) * 0.5 * mapLight;
    }
#endif
  }
#endif
  c = clamp(c, 0.0, 1.0);
  gl_FragColor = vec4(useFog > 0.5 ? pbFog(c) : c, a);
}`;function k(e){return e?(e.colorSpace!==ae&&(e.colorSpace=ae,e.needsUpdate=!0),e):null}function F(e,a){return a.name=e.name,a.side=e.side,a.transparent=e.transparent,a.opacity=e.opacity,a.depthWrite=e.depthWrite,a.depthTest=e.depthTest,a.blending=e.blending,a.toneMapped=!1,a.userData.pb=!0,a}const H=new Set;function ce(e){const a=$().mapShadows===!1,r=e.defines??{};if("PB_LUX_OFF"in r===a)return;const t={...r};a?t.PB_LUX_OFF="":delete t.PB_LUX_OFF,e.defines=t,e.needsUpdate=!0}function de(e){return e.userData.pbMapShadows=!0,H.add(e),e.addEventListener("dispose",()=>H.delete(e)),ce(e),e}le(()=>{for(const e of H)ce(e)});function ua(e,a=!0){const r=e.aoMap??e.lightMap,t=new x({vertexShader:Ve,fragmentShader:ke,uniforms:{map:{value:k(e.map)},luxMap:{value:k(r)},alphaTest:{value:e.alphaTest>0?e.alphaTest:-1},pbLightDiffuse:o.pbLightDiffuse,pbFogMode:o.pbFogMode,pbFogColor:o.pbFogColor,pbFogParams:o.pbFogParams}});return c&&(t.defines={PBM_LIGHT:""}),F(e,t),We(e,t),a?de(t):t}const Xe=`
#include <common>
#ifndef USE_UV1
attribute vec2 uv1;
#endif
attribute vec2 pbLayer;
varying vec2 vPbUv;
varying vec2 vPbUv1;
varying vec2 vPbLayer;
varying float vPbFogDepth;
${ve}
void main() {
  vPbUv = uv;
  vPbUv1 = uv1;
  vPbLayer = pbLayer;
  #include <begin_vertex>
  #include <project_vertex>
  vPbFogDepth = -mvPosition.z;
#ifdef PB_LUX_OFF
  vPbView = mvPosition.xyz;
#endif
}`,je=`
uniform sampler2DArray mapArr;
uniform sampler2DArray luxArr;
uniform vec4 pbLightDiffuse;
uniform float alphaTest;
varying vec2 vPbUv;
varying vec2 vPbUv1;
varying vec2 vPbLayer;
${Y}
${fe}
void main() {
  vec4 D = texture(mapArr, vec3(vPbUv, vPbLayer.x));
#ifdef PB_LUX_OFF
  float a = D.a * pbLightDiffuse.a;
  if (a <= alphaTest) discard;
#ifdef PBM_LIGHT
  gl_FragColor = vec4(pbmOut(pbmLin(D.rgb) * pbFlatLight()), a);
#else
  gl_FragColor = vec4(pbFog(clamp(D.rgb * pbFlatLight(), 0.0, 1.0)), a);
#endif
#else
  vec3 L = texture(luxArr, vec3(vPbUv1, vPbLayer.y)).rgb;
  float a = D.a * pbLightDiffuse.a;
  if (a <= alphaTest) discard;
#ifdef PBM_LIGHT
  gl_FragColor = vec4(pbmOut(pbmLin(D.rgb) * pbmLin(L) * 4.59), a); return; // MeshBasicMaterial + lightMap 4.59
#endif
  vec3 c = 2.0 * D.rgb * (L * ((L + D.rgb) * 0.3 + 1.0)); // Phong_DLX_Dir_
  gl_FragColor = vec4(pbFog(clamp(c, 0.0, 1.0)), a);
#endif
}`;function va(e,a,r){const t=new x({vertexShader:Xe,fragmentShader:je,uniforms:{mapArr:{value:a},luxArr:{value:r},alphaTest:{value:e.uniforms.alphaTest.value},pbLightDiffuse:o.pbLightDiffuse,pbFogMode:o.pbFogMode,pbFogColor:o.pbFogColor,pbFogParams:o.pbFogParams}});return c&&(t.defines={PBM_LIGHT:""}),F(e,t),e.userData.pbMapShadows?de(t):t}const _=new WeakMap;class be{diffuse={value:new I(.588,.588,.588,1)};specular={value:new u(0,0,0)};shininess={value:12.8};materials=new Map;bindMaterial(a,r){const t=(r&&this.materials.get(r))??a.transparent;this.materials.set(a,t),_.set(a,this),this.blendMaterial(a,t),a.addEventListener("dispose",()=>{this.materials.delete(a),_.delete(a)})}blendMaterial(a,r){const t=this.diffuse.value.w<1||r;a.transparent!==t&&(a.transparent=t,a.needsUpdate=!0)}setAlpha(a){const r=this.diffuse.value.w<1;if(this.diffuse.value.w=a,r!==a<1)for(const[t,n]of this.materials)this.blendMaterial(t,n)}releaseMaterials(){for(const a of this.materials.keys())_.delete(a);this.materials.clear()}t=1;prev=new u;target=new u;primed=!1;reset(){this.primed=!1,this.t=1}update(a,r){if(c)return;const t=this.diffuse.value;if(!this.primed){se(a,this.target),this.prev.copy(this.target),t.set(this.target.x,this.target.y,this.target.z,t.w),this.primed=!0,this.t=0;return}if(this.t+=r,this.t>=ie){this.prev.copy(this.target),se(a,this.target),this.t=0;return}const n=Math.min(1,this.t*(1/ie));t.set(this.prev.x+(this.target.x-this.prev.x)*n,this.prev.y+(this.target.y-this.prev.y)*n,this.prev.z+(this.target.z-this.prev.z)*n,t.w)}}const me=new be;B.add(me);function fa(){const e=new be;return B.add(e),e}function ca(e){e!==me&&(B.delete(e),e.releaseMaterials())}function qe(e,a,r=!1,t=!1){const n=e,i=!!n.userData.pbLowEnvironment,p=k(n.map),l=n.color?n.color.clone():new h(1,1,1);p||l.convertLinearToSRGB();const s=new x({vertexShader:J,fragmentShader:Q,uniforms:{map:{value:p},hasMap:{value:p?1:0},normalMap:{value:null},hasNormal:{value:0},specMap:{value:null},hasSpec:{value:0},refMap:{value:null},hasRef:{value:0},emissiveMap:{value:null},hasEmissive:{value:0},emissiveColor:{value:new u().fromArray(n.userData.pbEmissiveColor??[1,1,1])},pbEnvMap:o.pbEnvMap,pbHasEnv:o.pbHasEnv,baseColor:{value:new u(l.r,l.g,l.b)},alphaTest:{value:n.alphaTest>0?n.alphaTest:-1},useFog:{value:r?1:0},mtlDiffuse:a.diffuse,mtlSpecular:a.specular,mtlShininess:a.shininess,pbEnvAvg:o.pbEnvAvg,pbAmbient:o.pbAmbient,pbLightDir:o.pbLightDir,pbLightDiffuse:o.pbLightDiffuse,pbLightSpecular:o.pbLightSpecular,pbFogMode:o.pbFogMode,pbFogColor:o.pbFogColor,pbFogParams:o.pbFogParams}});return s.userData.pbLowEnvironment=i,t&&!i&&(s.userData.pbFullLook=!0,z||(z=!0,E())),P.add(X(s)),s.addEventListener("dispose",()=>{P.delete(s),A.delete(s)}),!i&&(n.userData.pbNormalUrl||n.userData.pbSpecUrl||n.userData.pbRefUrl||n.userData.pbEmissiveUrl)&&(s.userData.pbNormalUrl=n.userData.pbNormalUrl,s.userData.pbSpecUrl=n.userData.pbSpecUrl,s.userData.pbRefUrl=n.userData.pbRefUrl,s.userData.pbEmissiveUrl=n.userData.pbEmissiveUrl,A.add(s),q(s)),w(s),F(e,s),a.bindMaterial(s),s}function da(e,a,r,t){const n=e.uniforms,i=new x({vertexShader:J,fragmentShader:Q,uniforms:{...Object.fromEntries(Object.entries(n).map(([p,l])=>[p,l])),map:{value:null},hasMap:{value:1},normalMap:{value:null},hasNormal:{value:r?1:0},specMap:{value:null},hasSpec:{value:t?1:0},refMap:{value:null},hasRef:{value:0},emissiveMap:{value:null},hasEmissive:{value:0},mapArr:{value:a},normalArr:{value:r},specArr:{value:t},baseColor:{value:n.baseColor.value.clone()},alphaTest:{value:n.alphaTest.value},useFog:{value:n.useFog.value},emissiveColor:{value:n.emissiveColor.value.clone()}}});return i.userData.pbArray=!0,i.userData.pbLowEnvironment=!!e.userData.pbLowEnvironment,P.add(X(i)),i.addEventListener("dispose",()=>P.delete(i)),w(i),F(e,i),_.get(e)?.bindMaterial(i,e),i}let y=null;function Ke(){return y||(y=new Te(new Uint8Array([255,255,255,255]),1,1,Ue,Re),y.name="pb-multi-spare",y.needsUpdate=!0),y}function ba(e,a,r){const t=e.uniforms,n=a.length>V,i=n?D:V,p={};for(let s=0;s<i;s++)p[`pbMap${s}`]={value:a[s]??(n?Ke():a[0])};const l=new x({vertexShader:J,fragmentShader:Q,uniforms:{...Object.fromEntries(Object.entries(t).filter(([s])=>!/^pbMap\d+$/.test(s))),map:{value:null},hasMap:{value:1},normalMap:{value:null},hasNormal:{value:0},specMap:{value:null},hasSpec:{value:0},refMap:{value:null},hasRef:{value:0},emissiveMap:{value:null},hasEmissive:{value:0},...p,pbAlphaTests:{value:Array.from({length:i},(s,v)=>r[v]??-1)},baseColor:{value:t.baseColor.value.clone()},alphaTest:{value:-1},useFog:{value:t.useFog.value},emissiveColor:{value:t.emissiveColor.value.clone()}}});return l.userData.pbMulti=!0,n&&(l.userData.pbMultiWide=!0),l.userData.pbMultiSlots=Math.min(a.length,i),l.userData.pbLowEnvironment=!!e.userData.pbLowEnvironment,P.add(X(l)),l.addEventListener("dispose",()=>P.delete(l)),w(l),F(e,l),_.get(e)?.bindMaterial(l,e),l}function ma(e,a){const r=new Map;e.traverse(t=>{const n=t;if(!n.isMesh)return;const i=p=>{if(p.userData.pb||!p.colorWrite)return p;let l=r.get(p);return l||(l=qe(p,a),r.set(p,l)),l};n.material=Array.isArray(n.material)?n.material.map(i):i(n.material)})}const ie=.033,Ye=1,M=.5,m=4,ge=(e,a)=>(e+32768)*65536+(a+32768);let he=null;function Je(e){const a=Float32Array.from(e.positions),r=Uint32Array.from(e.tris),t=new Float32Array(e.colors.length);for(let i=0;i<t.length;i++)t[i]=e.colors[i]*2/255;const n=new Map;for(let i=0;i<r.length/3;i++){let p=1/0,l=1/0,s=-1/0,v=-1/0;for(let f=0;f<3;f++){const d=r[i*3+f]*3;p=Math.min(p,a[d]),s=Math.max(s,a[d]),l=Math.min(l,a[d+2]),v=Math.max(v,a[d+2])}for(let f=Math.floor(p/m);f<=Math.floor(s/m);f++)for(let d=Math.floor(l/m);d<=Math.floor(v/m);d++){const L=ge(f,d);let g=n.get(L);g||n.set(L,g=[]),g.push(i)}}return{p:a,t:r,c:t,grid:n,seen:new Uint32Array(r.length/3),stamp:0}}const Qe=new u,R=new u,Ze=new u,C=new u,oe=new Be;function se(e,a=new u){const r=he;if(!r)return a.copy(S);const t=e.x,n=e.y+Ye,i=e.z,p=M*M;C.set(t,n,i);const l=r.seen,s=++r.stamp;let v=0,f=0,d=0,L=0;for(let g=Math.floor((t-M)/m);g<=Math.floor((t+M)/m);g++)for(let T=Math.floor((i-M)/m);T<=Math.floor((i+M)/m);T++){const Z=r.grid.get(ge(g,T));if(Z)for(const b of Z){if(l[b]===s)continue;l[b]=s;const Pe=r.t[b*3]*3,Me=r.t[b*3+1]*3,Le=r.t[b*3+2]*3;oe.set(Qe.fromArray(r.p,Pe),R.fromArray(r.p,Me),Ze.fromArray(r.p,Le)),oe.closestPointToPoint(C,R),!(R.distanceToSquared(C)>p)&&(f+=r.c[b*3],d+=r.c[b*3+1],L+=r.c[b*3+2],v++)}}return v?a.set(f/v,d/v,L/v):a.copy(S)}export{V as P,c as a,ba as b,D as c,da as d,ma as e,fa as f,ca as g,ia as h,me as i,qe as j,pa as k,sa as l,We as m,ua as n,He as o,va as p,la as q,oa as r,se as s,$e as t};

;(globalThis[Symbol.for("pb.attest")]??=new Map).set("bundle/pbLighting-DvukbF9B.js",[We,pe,w,q,E,ia,te,sa,ne,la,pa,k,F,ce,de,ua,va,be,fa,ca,qe,da,Ke,ba,ma,Je,se]);

import fs from "node:fs";
const cs = fs.readFileSync("C:/Users/YoruDekD/Documents/PB-old-checkpoint1/PBStealth/Probe.cs","utf8").replace(/\r\n/g,"\n");
function extractConst(name){
  const start=cs.indexOf("public const string "+name+" = \"\"\"");
  if(start<0) throw new Error("missing "+name);
  const a=cs.indexOf("\"\"\"",start)+3;
  const b=cs.indexOf("\n\"\"\";",a);
  return cs.slice(a,b).replace(/^\n/,"");
}
function extractMethod(sig){
  const start=cs.indexOf(sig);
  if(start<0) throw new Error("missing sig "+sig);
  const rest=cs.slice(start);
  const m=/return \$\$\"\"\"\n([\s\S]*?)\n\s*\"\"\";/.exec(rest);
  if(!m) throw new Error("missing raw return "+sig);
  return m[1];
}
function rep(code,map){
  return code.replace(/\{\{([A-Za-z0-9_]+)\}\}/g,(m,k)=>{ if(!(k in map)) throw new Error("placeholder "+k); return map[k]; });
}
const probeJs = extractConst("Js");
const aimJs = rep(extractMethod("public static string AimJs(float fovPx, float smooth, float dpr, float dtMs, bool visibleOnly"), {
  f:"F",s:"S",d:"D",dt:"DT",v:"V",p:"P",bq:"BQ",blk:"BLK",fm:"FM",bf:"BF",pmMs:"PMMS",trk:"TRK",hj:"HJ",dr:"DR"
});
const triggerJs = rep(extractMethod("public static string TriggerJs("), { blk:"BLK" });
const itemJs = rep(extractMethod("public static string ItemBoostJs("), { f:"F", s:"S", fj:"FJ" });
const assistJs = rep(extractMethod("public static string AssistJs("), { rks:"RK", sks:"SK" });
const out = `/* Generated from PBStealth/Probe.cs (PC v0.8.26) — do not edit by hand.
   Exposes the exact PC Probe/AimJs/TriggerJs/ItemBoostJs/AssistJs payloads in
   the page closure under PC_ENGINE; no globals are added to window. */
const PC_ENGINE = (() => {
  function num(x, d) { const v = Number(x); return isFinite(v) ? v : d; }
  function clamp(x, a, b) { return Math.max(a, Math.min(b, x)); }
  function probe() { return (
${probeJs}
  ); }
  function aim(o) {
    o = o || {};
    const F = num(o.fovPx, 220), S = num(o.smooth, 8), D = Math.max(0.05, num(o.dpr, 1));
    const DT = clamp(num(o.dtMs, 16), 1, 100), V = !!o.visibleOnly;
    const P = JSON.stringify(o.prefer || ""), BQ = JSON.stringify(o.bone || "head");
    const BLK = JSON.stringify(o.block || ""), FM = JSON.stringify(o.fovMode === "deg" ? "deg" : "px");
    const BF = Math.max(0, num(o.baseFov, 0));
    const PMMS = clamp(num(o.predictMs, 0), 0, 250), TRK = clamp(num(o.track, 1), 0, 1.5);
    const HJ = (o.history && typeof o.history === "object") ? o.history : {};
    const DR = !!o.dryRun;
    return (
${aimJs}
    );
  }
  function trigger(o) {
    o = o || {};
    const BLK = JSON.stringify(o.block || "");
    return (
${triggerJs}
    );
  }
  function itemBoost(o) {
    o = o || {};
    const F = clamp(num(o.reload, 0), 0, 0.9), S = clamp(num(o.swap, 0), 0, 0.9);
    const FJ = (o.families && typeof o.families === "object") ? o.families : {};
    return (
${itemJs}
    );
  }
  function assist(o) {
    o = o || {};
    const RK = o.recoilOn ? 1 - clamp(num(o.recoilLevel, 0), 0, 1) : 1;
    const SK = o.spreadOn ? 1 - clamp(num(o.spreadLevel, 0), 0, 1) : 1;
    return (
${assistJs}
    );
  }
  return { probe, aim, trigger, itemBoost, assist };
})();
`;
fs.writeFileSync("C:/Users/YoruDekD/Documents/PB-old-checkpoint1/PBStealthMobile/js_src/pc_engine.js", out);
console.log("pc_engine.js", out.length);

using System.Text;
using System.Text.RegularExpressions;

namespace PBStealth;

/// <summary>
/// Guard-update-proof bypass shared by pc-fulloption and pc-bypassmobile.
/// The guard keeps running (attestation 9097/9098 and guard-beat stay genuine) but every
/// cheat report it sends on opcode 9007 is dropped at the game chat connection. The same
/// wrapper sanitizes the 9003 perf report (ac + profile fields), caches the 9096 mob flag,
/// rewrites 9096/9003/9030 from the deterministic DeviceProfile V3 (weighted mobile
/// catalog, HWID/tier bound) so every field is coherent with Chrome 159 Android, and
/// keeps 9030 device/reason/mouse coherent with it. Appended as top-level code to pb-base,
/// so no guard filename/SHA pin or function-body edit is required and
/// Symbol.for("pb.attest") digests stay unchanged.
/// </summary>
public static class GuardWireShield
{
    static readonly Regex[] ChatPatterns =
    {
        new(@"const\s+([A-Za-z_$][\w$]*)\s*=\s*[A-Za-z_$][\w$]*\s*\(\s*""chat""\s*\)\s*\?\?\s*new\s+[A-Za-z_$][\w$]*", RegexOptions.Compiled),
        new(@"([A-Za-z_$][\w$]*)\s*=\s*[A-Za-z_$][\w$]*\s*\(\s*""chat""\s*\)", RegexOptions.Compiled),
        new(@"([A-Za-z_$][\w$]*)\s*=\s*[A-Za-z_$][\w$]*\s*\(\s*""chat""\s*\)\s*(?:\?\?|\|\|)", RegexOptions.Compiled),
    };

    const string Marker = "/*pb-wire-shield*/";

    static readonly string[] GuardMarkers =
    {
        "sendCheatSelfReport", "cheatReportBody", "sendGuardBeat", "guardProbes",
        "patchedNatives", "guard-beat", "pb-ac-telemetry-v1", "GuardBeatTimer", "ClientSentinel"
    };

    /// <summary>Guard module detection by content, independent of file name. Uses
    /// pb.attest presence plus any guard-specific marker so renamed/minified builds
    /// still pass the gate.</summary>
    public static bool IsGuardSource(string body)
    {
        if (string.IsNullOrEmpty(body)) return false;
        bool attest = body.Contains("pb.attest", StringComparison.Ordinal)
            && (body.Contains("Symbol.for(\"pb.attest\")", StringComparison.Ordinal)
                || body.Contains("Symbol.for('pb.attest')", StringComparison.Ordinal)
                || body.Contains("pb.attest", StringComparison.Ordinal));
        if (!attest) return false;
        foreach (var m in GuardMarkers)
            if (body.Contains(m, StringComparison.Ordinal)) return true;
        return false;
    }

    /// <summary>Append the heartbeat-preserving 9007 shield + profile wire sanitizer to pb-base.</summary>
    public static bool TryPatch(string src, out string patched, out string chatVar)
    {
        patched = null;
        chatVar = null;
        if (string.IsNullOrEmpty(src) || src.Contains(Marker)) return false;
        Match m = null;
        foreach (var re in ChatPatterns)
        {
            m = re.Match(src);
            if (m.Success && m.Groups[1].Success) break;
        }
        if (m == null || !m.Success || !m.Groups[1].Success) return false;
        chatVar = m.Groups[1].Value;
        patched = src + MakeShield(chatVar, DeviceProfile.Active);
        return true;
    }

    static string MakeShield(string chatVar, DeviceProfile profile)
    {
        const string js = """
;(()=>{try{const __chat=__CHAT__,__P=__PROFILE__,__wrapped=new WeakSet(),__beat=[103,117,97,114,100,45,98,101,97,116];
const __bytes=p=>{try{if(!p)return null;if(p instanceof Uint8Array)return p;if(p instanceof ArrayBuffer)return new Uint8Array(p);if(ArrayBuffer.isView(p))return new Uint8Array(p.buffer,p.byteOffset,p.byteLength);if(typeof p.toBytes==="function")return p.toBytes();return null}catch{return null}};
const __isBeat=p=>{try{const b=__bytes(p);if(!b||b.length<2)return false;const n=b[1];if(n!==__beat.length||b.length<2+n)return false;for(let i=0;i<n;i++)if(b[2+i]!==__beat[i])return false;return true}catch{return false}};
const __readJ=p=>{try{const b=__bytes(p);if(!b||b.length<2)return null;const n=b[0]|b[1]<<8;if(b.length<2+n*2)return null;let s="";for(let i=0;i<n;i++)s+=String.fromCharCode(b[2+i*2]|b[3+i*2]<<8);return s}catch{return null}};
const __writeJ=s=>{const n=s.length,b=new Uint8Array(2+n*2);b[0]=n&255;b[1]=n>>8&255;for(let i=0;i<n;i++){const c=s.charCodeAt(i);b[2+i*2]=c&255;b[3+i*2]=c>>8&255}return b};
let __mob=(()=>{try{return /Mobile|Android|iPhone|iPad/i.test(String(navigator.userAgent||""))}catch{return false}})();
const __h14=s=>{let a=2166136261>>>0,b=2246822507>>>0;for(let i=0;i<s.length;i++){const c=s.charCodeAt(i);a=Math.imul(a^c,16777619)>>>0;b=Math.imul(b^c,2246822519)>>>0}return (a.toString(16).padStart(8,"0")+b.toString(16).padStart(8,"0")).slice(0,14)};
const __MOB_UA=__P.ua;
const __san9003=b=>{const s=__readJ(b);if(!s)return b;try{const j=JSON.parse(s);if(j&&typeof j==="object"){if(j.ac&&typeof j.ac==="object"){j.ac.patched=[];j.ac.synth=0;if(typeof j.ac.auth!=="boolean")j.ac.auth=true;if(j.ac.gv==null)j.ac.gv=1}if(__mob&&("fps" in j||"mobile" in j||"gpu" in j||"screen" in j)){if(typeof j.mobile==="boolean")j.mobile=true;if("gpu" in j)j.gpu=__P.gpu;j.screen=[__P.sw,__P.sh,__P.dpr];if("res" in j)j.res=[__P.resW,__P.resH];if("ua" in j)j.ua=__MOB_UA;if(typeof j.fps==="number")j.fps=Math.min(j.fps,__P.hz);if(typeof j.fps_low==="number")j.fps_low=Math.min(j.fps_low,__P.hz)}return __writeJ(JSON.stringify(j))}}catch{}return b};
const __san9096=b=>{const s=__readJ(b);if(!s)return b;try{const j=JSON.parse(s);if(j&&typeof j==="object"){let dirty=false;if("mob" in j)__mob=!!j.mob;if(__mob){if(j.bb!==177){j.bb=177;dirty=true}const ua=__MOB_UA;j.ua=ua;j.wk={hc:__P.hc,dm:__P.dm,pf:__P.pf,lg:(j.wk&&j.wk.lg)||"th-TH,th,en-US,en",tz:(j.wk&&j.wk.tz)||"Asia/Bangkok",ua:ua};j.gr=__P.gpu;j.pf=__P.pf;j.tp=__P.tp;j.sw=__P.sw;j.sh=__P.sh;j.aw=__P.sw;j.ahh=__P.sh;j.cd=24;j.dpr=__P.dpr;j.hc=__P.hc;j.dm=__P.dm;j.ar=48000;j.br=__P.br;j.cp="Android";if("ca" in j)j.ca="arm";if("cb" in j)j.cb="64";if("cw" in j)j.cw=false;if("cm" in j)j.cm=__P.model;if("cpv" in j)j.cpv=__P.cpv;j.md="a0o1v0";j.eng="chromium";j.pl=0;if("ow" in j)j.ow=0;if("oh" in j)j.oh=0;if("c2" in j)j.c2=__h14(String(j.bid||"android")+"|c2");dirty=true}else{if(typeof j.bb==="number"&&(j.bb&74)!==0){j.bb&=~74;dirty=true}if(typeof j.ow==="number"&&j.ow>200){j.ow=0;dirty=true}if(typeof j.oh==="number"&&j.oh>220){j.oh=85;dirty=true}}if(dirty)return __writeJ(JSON.stringify(j))}}catch{}return b};
const __san9030=b=>{if(!b||b.length!==3)return b;const c=b.slice();c[0]=__mob?2:1;if(__mob){if(c[1]>=1&&c[1]<=3)c[1]=0;if(c[2]===1)c[2]=0}return c};
let __beatOp=9007;
const __wrap=c=>{if(!c||typeof c.send!=="function"||__wrapped.has(c))return;__wrapped.add(c);const __orig=c.send;const __shim=function(op,...a){const __p=a[0],__b=__bytes(__p);if(__isBeat(__b))__beatOp=op;else if(op===__beatOp||op===9007)return void 0;if(op===9003&&__b)a[0]=__san9003(__b);else if(op===9096&&__b)a[0]=__san9096(__b);else if(op===9030&&__b)a[0]=__san9030(__b);else if(__b&&__b.length>=4&&__b.length<16384&&__b[2]===123&&__b[3]===0){const s=__readJ(__b);if(s){try{const j=JSON.parse(s);if(j&&typeof j==="object"){if(j.ac&&typeof j.ac==="object"){a[0]=__san9003(__b)}else if("mob" in j&&("v" in j||"src" in j)){a[0]=__san9096(__b)}}}catch{}}}return __orig.apply(this,[op,...a])};try{Object.defineProperty(c,"send",{value:__shim,writable:true,configurable:true,enumerable:false})}catch{try{c.send=__shim}catch{}}};
try{let __conn=__chat.connection;if(__conn)__wrap(__conn);Object.defineProperty(__chat,"connection",{configurable:true,enumerable:true,get(){return __conn},set(v){__conn=v;__wrap(v)}})}catch{}
const __tick=()=>{try{__wrap(__chat.connection)}catch{}};__tick();setInterval(__tick,200)}catch{}})();
""";
        return "\n" + Marker + "\n" + js.Replace("__CHAT__", chatVar).Replace("__PROFILE__", profile.ToJsJson());
    }
}

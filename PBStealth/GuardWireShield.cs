using System.Text;
using System.Text.RegularExpressions;

namespace PBStealth;

/// <summary>
/// Guard-update-proof bypass. The guard keeps running (attestation 9097/9098 and
/// guard-beat stay genuine) but every cheat report it sends on opcode 9007 is
/// dropped at the game chat connection. The same wrapper sanitizes the 9003
/// perf-report guard heartbeat (`ac`, preserving auth), caches the 9096 `mob`
/// flag, sanitizes 9096 mobile-desktop contradictions, and keeps 9030
/// device/reason/mouse coherent with it. The shield is appended as
/// top-level code to the pb-base module, so no guard filename/SHA pin or
/// function-body edit is required and Symbol.for("pb.attest") digests stay unchanged.
/// </summary>
public static class GuardWireShield
{
    static readonly Regex ChatSingletonRe = new(
        @"const\s+([A-Za-z_$][\w$]*)\s*=\s*[A-Za-z_$][\w$]*\(""chat""\)\s*\?\?\s*new\s+[A-Za-z_$][\w$]*",
        RegexOptions.Compiled);

    const string Marker = "/*pb-wire-shield*/";

    /// <summary>Guard module detection by content, independent of file name.</summary>
    public static bool IsGuardSource(string body)
    {
        if (string.IsNullOrEmpty(body)) return false;
        return body.Contains("Symbol.for(\"pb.attest\")", StringComparison.Ordinal)
            && body.Contains("sendCheatSelfReport", StringComparison.Ordinal)
            && body.Contains("cheatReportBody", StringComparison.Ordinal);
    }

    /// <summary>Append the heartbeat-preserving 9007 shield to a pb-base bundle.</summary>
    public static bool TryPatch(string src, out string patched, out string chatVar)
    {
        patched = null;
        chatVar = null;
        if (string.IsNullOrEmpty(src) || src.Contains(Marker)) return false;
        var m = ChatSingletonRe.Match(src);
        if (!m.Success) return false;
        chatVar = m.Groups[1].Value;
        patched = src + MakeShield(chatVar);
        return true;
    }

    static string MakeShield(string chatVar)
    {
        const string js = """
;(()=>{try{const __chat=__CHAT__,__wrapped=new WeakSet(),__beat=[103,117,97,114,100,45,98,101,97,116];
const __bytes=p=>{try{if(!p)return null;if(p instanceof Uint8Array)return p;if(p instanceof ArrayBuffer)return new Uint8Array(p);if(ArrayBuffer.isView(p))return new Uint8Array(p.buffer,p.byteOffset,p.byteLength);if(typeof p.toBytes==="function")return p.toBytes();return null}catch{return null}};
const __isBeat=p=>{try{const b=__bytes(p);if(!b||b.length<2)return false;const n=b[1];if(n!==__beat.length||b.length<2+n)return false;for(let i=0;i<n;i++)if(b[2+i]!==__beat[i])return false;return true}catch{return false}};
const __readJ=p=>{try{const b=__bytes(p);if(!b||b.length<2)return null;const n=b[0]|b[1]<<8;if(b.length<2+n*2)return null;let s="";for(let i=0;i<n;i++)s+=String.fromCharCode(b[2+i*2]|b[3+i*2]<<8);return s}catch{return null}};
const __writeJ=s=>{const n=s.length,b=new Uint8Array(2+n*2);b[0]=n&255;b[1]=n>>8&255;for(let i=0;i<n;i++){const c=s.charCodeAt(i);b[2+i*2]=c&255;b[3+i*2]=c>>8&255}return b};
let __mob=(()=>{try{return /Mobile|Android|iPhone|iPad/i.test(String(navigator.userAgent||""))}catch{return false}})();
const __san9003=b=>{const s=__readJ(b);if(!s)return b;try{const j=JSON.parse(s);if(j&&typeof j==="object"&&j.ac&&typeof j.ac==="object"){j.ac.patched=[];j.ac.synth=0;if(typeof j.ac.auth!=="boolean")j.ac.auth=true;if(j.ac.gv==null)j.ac.gv=1;return __writeJ(JSON.stringify(j))}}catch{}return b};
const __san9096=b=>{const s=__readJ(b);if(!s)return b;try{const j=JSON.parse(s);if(j&&typeof j==="object"){if("mob" in j)__mob=!!j.mob;if(__mob){delete j.wk;delete j.gr;j.pf="Linux armv8l";j.tp=5;if("ca" in j)j.ca="arm";if("cb" in j)j.cb="64";if("cw" in j)j.cw=false;if("cm" in j)j.cm="SM-S918B";if("cpv" in j)j.cpv="14.0.0";if("md" in j)j.md="a0o1v0";return __writeJ(JSON.stringify(j))}}}catch{}return b};
const __san9030=b=>{if(!b||b.length!==3)return b;const c=b.slice();c[0]=__mob?2:1;if(__mob){if(c[1]>=1&&c[1]<=3)c[1]=0;if(c[2]===1)c[2]=0}return c};
const __wrap=c=>{if(!c||typeof c.send!=="function"||__wrapped.has(c))return;__wrapped.add(c);const __orig=c.send;const __shim=function(op,...a){const __p=a[0],__b=__bytes(__p);if(op===9007&&!__isBeat(__b))return void 0;if(op===9003&&__b)a[0]=__san9003(__b);else if(op===9096&&__b)a[0]=__san9096(__b);else if(op===9030&&__b)a[0]=__san9030(__b);return __orig.apply(this,[op,...a])};try{Object.defineProperty(c,"send",{value:__shim,writable:true,configurable:true,enumerable:false})}catch{try{c.send=__shim}catch{}}};
const __tick=()=>{try{__wrap(__chat.connection)}catch{}};__tick();setInterval(__tick,200)}catch{}})();
""";
        return "\n" + Marker + "\n" + js.Replace("__CHAT__", chatVar);
    }
}

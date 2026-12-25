using System.Text;
using System.Text.RegularExpressions;

namespace PBStealth;

/// <summary>
/// Guard-update-proof bypass. The guard keeps running (attestation 9097/9098 and
/// guard-beat stay genuine) but every cheat report it sends on opcode 9007 is
/// dropped at the game chat connection. The shield is appended as top-level
/// code to the pb-base module, so no guard filename/SHA pin or function-body
/// edit is required and Symbol.for("pb.attest") digests stay unchanged.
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
const __isBeat=p=>{try{let b=null;if(p instanceof Uint8Array)b=p;else if(p instanceof ArrayBuffer)b=new Uint8Array(p);else if(ArrayBuffer.isView(p))b=new Uint8Array(p.buffer,p.byteOffset,p.byteLength);if(!b||b.length<2)return false;const n=b[1];if(n!==__beat.length||b.length<2+n)return false;for(let i=0;i<n;i++)if(b[2+i]!==__beat[i])return false;return true}catch{return false}};
const __wrap=c=>{if(!c||typeof c.send!=="function"||__wrapped.has(c))return;__wrapped.add(c);const __orig=c.send;const __shim=function(op,...a){if(op===9007&&!__isBeat(a[0]))return void 0;return __orig.apply(this,[op,...a])};try{Object.defineProperty(c,"send",{value:__shim,writable:true,configurable:true,enumerable:false})}catch{try{c.send=__shim}catch{}}};
const __tick=()=>{try{__wrap(__chat.connection)}catch{}};__tick();setInterval(__tick,200)}catch{}})();
""";
        return "\n" + Marker + "\n" + js.Replace("__CHAT__", chatVar);
    }
}

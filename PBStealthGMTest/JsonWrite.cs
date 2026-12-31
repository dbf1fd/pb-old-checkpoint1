using System.Collections;
using System.Globalization;
using System.Reflection;
using System.Text;

namespace PBStealth;

/// <summary>
/// Tiny JSON writer for CDP payloads. System.Text.Json builds a full contract
/// (including a deserialization constructor) for every type it meets, which
/// throws once the assembly is obfuscated — anonymous types are the usual
/// victim. This walks public properties only, so obfuscation cannot break it.
/// </summary>
internal static class JsonWrite
{
    public static string Value(object v)
    {
        var sb = new StringBuilder(256);
        Write(sb, v);
        return sb.ToString();
    }

    static void Write(StringBuilder sb, object v)
    {
        switch (v)
        {
            case null: sb.Append("null"); return;
            case string s: Quote(sb, s); return;
            case bool b: sb.Append(b ? "true" : "false"); return;
            case int i: sb.Append(i.ToString(CultureInfo.InvariantCulture)); return;
            case long l: sb.Append(l.ToString(CultureInfo.InvariantCulture)); return;
            case double d: sb.Append(Number(d)); return;
            case float f: sb.Append(Number(f)); return;
            case decimal m: sb.Append(m.ToString(CultureInfo.InvariantCulture)); return;
            case IDictionary dict:
                sb.Append('{');
                bool first = true;
                foreach (DictionaryEntry e in dict)
                {
                    if (!first) sb.Append(',');
                    first = false;
                    Quote(sb, Convert.ToString(e.Key, CultureInfo.InvariantCulture) ?? "");
                    sb.Append(':');
                    Write(sb, e.Value);
                }
                sb.Append('}');
                return;
            case IEnumerable seq:
                sb.Append('[');
                bool f2 = true;
                foreach (var item in seq)
                {
                    if (!f2) sb.Append(',');
                    f2 = false;
                    Write(sb, item);
                }
                sb.Append(']');
                return;
            default:
                sb.Append('{');
                bool f3 = true;
                foreach (var p in v.GetType().GetProperties(BindingFlags.Public | BindingFlags.Instance))
                {
                    if (p.GetIndexParameters().Length > 0) continue;
                    object val;
                    try { val = p.GetValue(v); } catch { continue; }
                    if (!f3) sb.Append(',');
                    f3 = false;
                    Quote(sb, p.Name);
                    sb.Append(':');
                    Write(sb, val);
                }
                sb.Append('}');
                return;
        }
    }

    static string Number(double d)
    {
        if (double.IsNaN(d) || double.IsInfinity(d)) return "null";
        return d.ToString("R", CultureInfo.InvariantCulture);
    }

    static void Quote(StringBuilder sb, string s)
    {
        sb.Append('"');
        foreach (char c in s)
        {
            switch (c)
            {
                case '"': sb.Append("\\\""); break;
                case '\\': sb.Append("\\\\"); break;
                case '\n': sb.Append("\\n"); break;
                case '\r': sb.Append("\\r"); break;
                case '\t': sb.Append("\\t"); break;
                default:
                    if (c < 0x20) sb.Append("\\u").Append(((int)c).ToString("x4"));
                    else sb.Append(c);
                    break;
            }
        }
        sb.Append('"');
    }
}

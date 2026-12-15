package a;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class B {
    public static final HashSet o = new HashSet(Arrays.asList("version", "valid", "operation", "nonce", "product", "plan", "license_id", "key_sha256", "device_sha256", "expires_at", "issued_at", "not_after"));

    /* renamed from: a, reason: collision with root package name */
    public final Context f1a;
    public final String b;
    public final byte[] c;
    public volatile n e;
    public volatile String h;
    public volatile String i;
    public volatile String j;
    public volatile long k;
    public final Handler d = new Handler(Looper.getMainLooper());
    public volatile boolean f = false;
    public volatile boolean g = false;
    public volatile boolean l = false;
    public final SecureRandom m = new SecureRandom();
    public final RunnableC0000a n = new RunnableC0000a(this, 1);

    public B(Context context) {
        String str;
        byte[] bArr;
        byte[] bArr2;
        this.h = "UNLICENSED";
        this.i = "";
        String str2 = "-";
        this.j = "-";
        long j = 0;
        this.k = 0L;
        Context applicationContext = context.getApplicationContext();
        this.f1a = applicationContext;
        try {
            str = Settings.Secure.getString(applicationContext.getContentResolver(), "android_id");
        } catch (Exception unused) {
            str = "";
        }
        str = str == null ? "" : str;
        String str3 = str + ":" + this.f1a.getPackageName();
        Charset charset = StandardCharsets.UTF_8;
        try {
            bArr = MessageDigest.getInstance("SHA-256").digest(str3.getBytes(charset));
        } catch (Exception unused2) {
            bArr = new byte[32];
        }
        this.b = n(bArr);
        try {
            bArr2 = MessageDigest.getInstance("SHA-256").digest((str3 + ":" + AbstractC0003d.c(new byte[]{23, -13, -3, -84, -126, -96, 125, 91, 59, 36, -20, -117}, 100)).getBytes(charset));
        } catch (Exception unused3) {
            bArr2 = new byte[32];
        }
        this.c = bArr2;
        try {
            SharedPreferences sharedPreferences = this.f1a.getSharedPreferences(AbstractC0003d.c(new byte[]{23, -13, -3, -84, -126, -96, 125, 91, 59, 36, -20, -117}, 100), 0);
            String d = d(sharedPreferences.getString(AbstractC0003d.c(new byte[]{-23, -2, -94, -77, -111, Byte.MAX_VALUE}, 130), ""));
            String d2 = d(sharedPreferences.getString(AbstractC0003d.c(new byte[]{-45, -99, -120, 100}, 163), ""));
            try {
                j = Long.parseLong(d(sharedPreferences.getString(AbstractC0003d.c(new byte[]{-16, -21, -89, -127}, 149), "0")));
            } catch (Exception unused4) {
            }
            if (!h(d) || j <= System.currentTimeMillis() / 1000) {
                return;
            }
            this.i = d;
            if (!d2.isEmpty()) {
                str2 = d2;
            }
            this.j = str2;
            this.k = j;
            this.h = "CHECKING";
        } catch (Exception unused5) {
        }
    }

    public static String a(Object obj) {
        if (obj == null || obj == JSONObject.NULL) {
            return "null";
        }
        if ((obj instanceof Boolean) || (obj instanceof Number)) {
            return obj.toString();
        }
        if (obj instanceof String) {
            return f((String) obj);
        }
        int i = 0;
        if (obj instanceof JSONArray) {
            JSONArray jSONArray = (JSONArray) obj;
            StringBuilder sb = new StringBuilder("[");
            while (i < jSONArray.length()) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(a(jSONArray.opt(i)));
                i++;
            }
            sb.append(']');
            return sb.toString();
        }
        if (!(obj instanceof JSONObject)) {
            return f(obj.toString());
        }
        JSONObject jSONObject = (JSONObject) obj;
        ArrayList arrayList = new ArrayList();
        Iterator<String> keys = jSONObject.keys();
        while (keys.hasNext()) {
            arrayList.add(keys.next());
        }
        Collections.sort(arrayList);
        StringBuilder sb2 = new StringBuilder("{");
        while (i < arrayList.size()) {
            if (i > 0) {
                sb2.append(',');
            }
            String str = (String) arrayList.get(i);
            sb2.append(f(str));
            sb2.append(':');
            sb2.append(a(jSONObject.opt(str)));
            i++;
        }
        sb2.append('}');
        return sb2.toString();
    }

    public static boolean b(String str, String str2) {
        if (str == null || str.length() != str2.length()) {
            return false;
        }
        int i = 0;
        for (int i2 = 0; i2 < str.length(); i2++) {
            i |= str.charAt(i2) ^ str2.charAt(i2);
        }
        return i == 0;
    }

    public static byte[] c(String str) {
        if (str == null || str.length() != 86) {
            return null;
        }
        try {
            byte[] decode = Base64.decode(str, 11);
            if (decode == null) {
                return null;
            }
            if (decode.length == 64) {
                return decode;
            }
            return null;
        } catch (Exception unused) {
            return null;
        }
    }

    public static String f(String str) {
        String str2;
        StringBuilder sb = new StringBuilder(str.length() + 2);
        sb.append('\"');
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt == '\f') {
                str2 = "\\f";
            } else if (charAt == '\r') {
                str2 = "\\r";
            } else if (charAt == '\"') {
                str2 = "\\\"";
            } else if (charAt != '\\') {
                switch (charAt) {
                    case '\b':
                        str2 = "\\b";
                        break;
                    case '\t':
                        str2 = "\\t";
                        break;
                    case '\n':
                        str2 = "\\n";
                        break;
                    default:
                        if (charAt < ' ' || charAt > '~') {
                            str2 = String.format(Locale.US, "\\u%04x", Integer.valueOf(charAt));
                            break;
                        } else {
                            sb.append(charAt);
                            break;
                        }
                }
            } else {
                str2 = "\\\\";
            }
            sb.append(str2);
        }
        sb.append('\"');
        return sb.toString();
    }

    public static boolean h(String str) {
        return str.startsWith("LIC-") && str.length() >= 20 && str.length() <= 120;
    }

    public static long j(String str) {
        if (str == null || str.length() < 20 || str.length() > 60) {
            return -1L;
        }
        try {
            String substring = str.substring(0, 19);
            String substring2 = str.substring(19);
            if (substring2.startsWith(".")) {
                int i = 1;
                while (i < substring2.length() && Character.isDigit(substring2.charAt(i))) {
                    i++;
                }
                substring2 = substring2.substring(i);
            }
            if (!"Z".equals(substring2) && !"+00:00".equals(substring2) && !"-00:00".equals(substring2)) {
                return -1L;
            }
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            simpleDateFormat.setLenient(false);
            simpleDateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date parse = simpleDateFormat.parse(substring);
            if (parse != null) {
                return parse.getTime() / 1000;
            }
            return -1L;
        } catch (Exception unused) {
            return -1L;
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Removed duplicated region for block: B:45:0x00b3  */
    /* JADX WARN: Type inference failed for: r2v0 */
    /* JADX WARN: Type inference failed for: r2v1, types: [java.net.HttpURLConnection] */
    /* JADX WARN: Type inference failed for: r2v2 */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public static java.lang.String l(java.lang.String r5, java.lang.String r6, java.lang.String r7, int[] r8, java.lang.StringBuilder r9) {
        /*
            java.lang.String r0 = "application/json"
            java.lang.String r1 = "https://"
            r2 = 0
            java.net.URL r3 = new java.net.URL     // Catch: java.lang.Throwable -> L9c java.lang.Exception -> L9e
            java.lang.StringBuilder r4 = new java.lang.StringBuilder     // Catch: java.lang.Throwable -> L9c java.lang.Exception -> L9e
            r4.<init>(r1)     // Catch: java.lang.Throwable -> L9c java.lang.Exception -> L9e
            r4.append(r5)     // Catch: java.lang.Throwable -> L9c java.lang.Exception -> L9e
            r4.append(r6)     // Catch: java.lang.Throwable -> L9c java.lang.Exception -> L9e
            java.lang.String r5 = r4.toString()     // Catch: java.lang.Throwable -> L9c java.lang.Exception -> L9e
            r3.<init>(r5)     // Catch: java.lang.Throwable -> L9c java.lang.Exception -> L9e
            java.net.URLConnection r5 = r3.openConnection()     // Catch: java.lang.Throwable -> L9c java.lang.Exception -> L9e
            javax.net.ssl.HttpsURLConnection r5 = (javax.net.ssl.HttpsURLConnection) r5     // Catch: java.lang.Throwable -> L9c java.lang.Exception -> L9e
            java.lang.String r6 = "POST"
            r5.setRequestMethod(r6)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r6 = 7000(0x1b58, float:9.809E-42)
            r5.setConnectTimeout(r6)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r5.setReadTimeout(r6)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r6 = 1
            r5.setDoOutput(r6)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            java.lang.String r6 = "Content-Type"
            r5.setRequestProperty(r6, r0)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            java.lang.String r6 = "Accept"
            r5.setRequestProperty(r6, r0)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            java.nio.charset.Charset r6 = java.nio.charset.StandardCharsets.UTF_8     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            byte[] r6 = r7.getBytes(r6)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            java.io.OutputStream r7 = r5.getOutputStream()     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r7.write(r6)     // Catch: java.lang.Throwable -> L90
            r7.close()     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            int r6 = r5.getResponseCode()     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r7 = 0
            r8[r7] = r6     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r8 = 200(0xc8, float:2.8E-43)
            if (r6 < r8) goto L63
            r8 = 300(0x12c, float:4.2E-43)
            if (r6 >= r8) goto L63
            java.io.InputStream r6 = r5.getInputStream()     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            goto L67
        L5e:
            r6 = move-exception
            r2 = r5
            goto Lb1
        L61:
            r6 = move-exception
            goto La0
        L63:
            java.io.InputStream r6 = r5.getErrorStream()     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
        L67:
            if (r6 != 0) goto L6d
            r5.disconnect()
            return r2
        L6d:
            java.io.ByteArrayOutputStream r8 = new java.io.ByteArrayOutputStream     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r8.<init>()     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r0 = 2048(0x800, float:2.87E-42)
            byte[] r0 = new byte[r0]     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
        L76:
            int r1 = r6.read(r0)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r3 = -1
            if (r1 == r3) goto L81
            r8.write(r0, r7, r1)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            goto L76
        L81:
            java.lang.String r6 = new java.lang.String     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            byte[] r7 = r8.toByteArray()     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            java.nio.charset.Charset r8 = java.nio.charset.StandardCharsets.UTF_8     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r6.<init>(r7, r8)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
            r5.disconnect()
            return r6
        L90:
            r6 = move-exception
            if (r7 == 0) goto L9b
            r7.close()     // Catch: java.lang.Throwable -> L97
            goto L9b
        L97:
            r7 = move-exception
            r6.addSuppressed(r7)     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
        L9b:
            throw r6     // Catch: java.lang.Throwable -> L5e java.lang.Exception -> L61
        L9c:
            r6 = move-exception
            goto Lb1
        L9e:
            r6 = move-exception
            r5 = r2
        La0:
            java.lang.Class r6 = r6.getClass()     // Catch: java.lang.Throwable -> L5e
            java.lang.String r6 = r6.getSimpleName()     // Catch: java.lang.Throwable -> L5e
            r9.append(r6)     // Catch: java.lang.Throwable -> L5e
            if (r5 == 0) goto Lb0
            r5.disconnect()
        Lb0:
            return r2
        Lb1:
            if (r2 == 0) goto Lb6
            r2.disconnect()
        Lb6:
            throw r6
        */
        throw new UnsupportedOperationException("Method not decompiled: a.B.l(java.lang.String, java.lang.String, java.lang.String, int[], java.lang.StringBuilder):java.lang.String");
    }

    public static String n(byte[] bArr) {
        char[] charArray = "0123456789abcdef".toCharArray();
        char[] cArr = new char[bArr.length * 2];
        for (int i = 0; i < bArr.length; i++) {
            byte b = bArr[i];
            int i2 = i * 2;
            cArr[i2] = charArray[(b & 255) >>> 4];
            cArr[i2 + 1] = charArray[b & 15];
        }
        return new String(cArr);
    }

    public final String d(String str) {
        if (str == null || str.isEmpty()) {
            return "";
        }
        byte[] decode = Base64.decode(str, 2);
        byte[] bArr = new byte[decode.length];
        for (int i = 0; i < decode.length; i++) {
            byte b = decode[i];
            byte[] bArr2 = this.c;
            bArr[i] = (byte) (b ^ bArr2[i % bArr2.length]);
        }
        return new String(bArr, StandardCharsets.UTF_8);
    }

    public final String e(String str) {
        if (str == null || str.isEmpty()) {
            return "";
        }
        byte[] bytes = str.getBytes(StandardCharsets.UTF_8);
        byte[] bArr = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            byte b = bytes[i];
            byte[] bArr2 = this.c;
            bArr[i] = (byte) (b ^ bArr2[i % bArr2.length]);
        }
        return Base64.encodeToString(bArr, 2);
    }

    public final boolean g() {
        if (!this.f || AbstractC0003d.b()) {
            return false;
        }
        return this.k > System.currentTimeMillis() / 1000;
    }

    public final void i(Runnable runnable) {
        this.d.post(new RunnableC0005f(this, runnable, 2));
    }

    public final boolean k(String str, String str2, String str3, boolean z) {
        String str4;
        if (AbstractC0003d.a(this.f1a)) {
            this.f = false;
            this.h = "TAMPERED";
            return false;
        }
        try {
            byte[] bArr = new byte[32];
            this.m.nextBytes(bArr);
            String n = n(bArr);
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("license_key", str3);
            jSONObject.put("device_id", this.b);
            jSONObject.put("product", AbstractC0003d.c(new byte[]{90, 32, 8, -23, -47, -83, -115, 101, 81, 47, 54, 16, -23}, 41));
            jSONObject.put("nonce", n);
            jSONObject.put("runtime_config_version", 2);
            String jSONObject2 = jSONObject.toString();
            int[] iArr = {0};
            StringBuilder sb = new StringBuilder();
            String l = l(AbstractC0003d.c(new byte[]{96, 69, -69, Byte.MIN_VALUE, -1, -35, 62, 4, 120, 92, -87, -111, -4}, 81), str, jSONObject2, iArr, sb);
            if (l == null && iArr[0] == 0) {
                sb.setLength(0);
                l = l(AbstractC0003d.c(new byte[]{86, 48, 27, -14, -40, -90, -111, 61, 65, 57, 31, -32, -38, -92, -126, 108, 90, 38, 1, -23, -46, -21, Byte.MIN_VALUE, 102, 84}, 58), str, jSONObject2, iArr, sb);
            }
            int i = iArr[0];
            if (i == 401 || i == 403) {
                this.f = false;
                this.h = "KEY INVALID / EXPIRED";
                if ("validate".equals(str2)) {
                    m("", "-", 0L);
                }
                return false;
            }
            if (l == null || i != 200) {
                if (z) {
                    if (sb.length() > 0) {
                        str4 = "NET: ".concat(String.valueOf(sb));
                    } else {
                        str4 = "HTTP " + iArr[0];
                    }
                    this.h = str4;
                }
                return false;
            }
            JSONObject jSONObject3 = new JSONObject(l);
            StringBuilder sb2 = new StringBuilder();
            if (p(jSONObject3, str2, n, str3, System.currentTimeMillis() / 1000, sb2)) {
                return true;
            }
            this.f = false;
            this.h = sb2.length() > 0 ? sb2.toString() : "RECEIPT REJECTED";
            if ("validate".equals(str2)) {
                m("", "-", 0L);
            }
            return false;
        } catch (Exception e) {
            if (z) {
                this.h = "ERROR: " + (e.getMessage() != null ? e.getMessage() : "unknown");
            }
            return false;
        }
    }

    public final void m(String str, String str2, long j) {
        this.f1a.getSharedPreferences(AbstractC0003d.c(new byte[]{23, -13, -3, -84, -126, -96, 125, 91, 59, 36, -20, -117}, 100), 0).edit().putString(AbstractC0003d.c(new byte[]{-23, -2, -94, -77, -111, Byte.MAX_VALUE}, 130), e(str)).putString(AbstractC0003d.c(new byte[]{-45, -99, -120, 100}, 163), e(str2)).putString(AbstractC0003d.c(new byte[]{-16, -21, -89, -127}, 149), e(String.valueOf(j))).apply();
    }

    public final void o(String str) {
        String trim = str != null ? str.trim() : "";
        o oVar = null;
        int i = 0;
        if (h(trim)) {
            new Thread(new A(this, trim, oVar, i), "pb-lic-val").start();
            return;
        }
        this.f = false;
        this.h = "UNLICENSED";
        i(null);
    }

    public final boolean p(JSONObject jSONObject, String str, String str2, String str3, long j, StringBuilder sb) {
        byte[] bArr;
        boolean z;
        byte[] bArr2;
        byte[] bArr3;
        if (!"ed25519".equals(jSONObject.optString("signature_alg", ""))) {
            sb.append("NO ED25519 RECEIPT");
            return false;
        }
        JSONObject optJSONObject = jSONObject.optJSONObject("receipt");
        if (optJSONObject != null) {
            int length = optJSONObject.length();
            HashSet hashSet = o;
            if (length == hashSet.size()) {
                Iterator it = hashSet.iterator();
                while (it.hasNext()) {
                    String str4 = (String) it.next();
                    if (!optJSONObject.has(str4)) {
                        sb.append("MISSING ");
                        sb.append(str4);
                        return false;
                    }
                }
                byte[] c = c(jSONObject.optString("signature", ""));
                if (c == null) {
                    sb.append("BAD SIG ENCODING");
                    return false;
                }
                String c2 = AbstractC0003d.c(new byte[]{126, 4, -68, -106, -5, -37, 103, 67, 91, 58, 73, -7, -125, -30, -51, 32, 6, 52, 70, -15, -46, -79, -63, 113, 78, 122, 9, -68, -109, -4, -48, 49, 67, 115, 0, -77, -109, -12, -47, 49, 40, 11, 63, 74, -87, -119, -69, -53, 113, 84, 98, 66, -10, -42, -76, -62, 54, 79, 47, 84, -72, -110, -81, -36}, 71);
                if ((c2.length() & 1) == 0) {
                    int length2 = c2.length() / 2;
                    byte[] bArr4 = new byte[length2];
                    int i = 0;
                    while (i < length2) {
                        int i2 = i * 2;
                        int i3 = length2;
                        int digit = Character.digit(c2.charAt(i2), 16);
                        int digit2 = Character.digit(c2.charAt(i2 + 1), 16);
                        if (digit >= 0 && digit2 >= 0) {
                            bArr4[i] = (byte) ((digit << 4) | digit2);
                            i++;
                            length2 = i3;
                        }
                    }
                    bArr = bArr4;
                    if (bArr != null || bArr.length != 32) {
                        sb.append("BAD PUBKEY");
                        return false;
                    }
                    String a2 = a(optJSONObject);
                    Charset charset = StandardCharsets.UTF_8;
                    if (!AbstractC0007h.e(c, bArr, a2.getBytes(charset))) {
                        sb.append("INVALID SIGNATURE");
                        return false;
                    }
                    if (optJSONObject.optInt("version", -1) != 1) {
                        z = false;
                    } else {
                        if (optJSONObject.optBoolean("valid", false)) {
                            String optString = optJSONObject.optString("operation", "");
                            String optString2 = optJSONObject.optString("product", "");
                            String optString3 = optJSONObject.optString("nonce", "");
                            String optString4 = optJSONObject.optString("device_sha256", "");
                            String optString5 = optJSONObject.optString("key_sha256", "");
                            String optString6 = optJSONObject.optString("plan", "");
                            String optString7 = optJSONObject.optString("license_id", "");
                            String optString8 = optJSONObject.optString("issued_at", "");
                            byte[] bArr5 = bArr;
                            String optString9 = optJSONObject.optString("not_after", "");
                            String optString10 = optJSONObject.optString("expires_at", "");
                            try {
                                bArr2 = MessageDigest.getInstance("SHA-256").digest(this.b.getBytes(charset));
                            } catch (Exception unused) {
                                bArr2 = new byte[32];
                            }
                            String n = n(bArr2);
                            try {
                                bArr3 = MessageDigest.getInstance("SHA-256").digest(str3.getBytes(charset));
                            } catch (Exception unused2) {
                                bArr3 = new byte[32];
                            }
                            String n2 = n(bArr3);
                            if (!str.equals(optString) || !AbstractC0003d.c(new byte[]{90, 32, 8, -23, -47, -83, -115, 101, 81, 47, 54, 16, -23}, 41).equals(optString2) || !b(optString3, str2) || !b(optString4, n) || !b(optString5, n2)) {
                                sb.append("RECEIPT MISMATCH");
                                return false;
                            }
                            if (optString7.isEmpty() || optString7.length() > 128 || !("daily".equals(optString6) || "weekly".equals(optString6) || "monthly".equals(optString6))) {
                                sb.append("INVALID METADATA");
                                return false;
                            }
                            long j2 = j(optString8);
                            long j3 = j(optString9);
                            long j4 = j(optString10);
                            if (j2 <= 0 || j3 <= 0 || j4 <= 0) {
                                sb.append("BAD TIMESTAMP");
                                return false;
                            }
                            if (j2 <= j + 30 && j <= j3) {
                                long j5 = j3 - j2;
                                if (j5 > 0 && j5 <= 120 && j4 > j) {
                                    if (jSONObject.has("runtime_config")) {
                                        JSONObject optJSONObject2 = jSONObject.optJSONObject("runtime_config");
                                        byte[] c3 = c(jSONObject.optString("runtime_signature", ""));
                                        if (optJSONObject2 == null || c3 == null) {
                                            sb.append("BAD RUNTIME SIG");
                                            return false;
                                        }
                                        if (!AbstractC0007h.e(c3, bArr5, a(optJSONObject2).getBytes(charset))) {
                                            sb.append("RUNTIME SIG FAIL");
                                            return false;
                                        }
                                        if (!AbstractC0003d.c(new byte[]{90, 32, 8, -23, -47, -83, -115, 101, 81, 47, 54, 16, -23}, 41).equals(optJSONObject2.optString("product", "")) || !optString7.equals(optJSONObject2.optString("license_id", "")) || !optString10.equals(optJSONObject2.optString("expires_at", "")) || !jSONObject.optString("signature", "").equals(optJSONObject2.optString("receipt_signature", ""))) {
                                            sb.append("RUNTIME BIND FAIL");
                                            return false;
                                        }
                                    }
                                    this.i = str3;
                                    this.j = optString6;
                                    this.k = j4;
                                    this.f = true;
                                    this.h = "ACTIVE";
                                    m(str3, optString6, j4);
                                    return true;
                                }
                            }
                            sb.append("EXPIRED OR CLOCK SKEW");
                            return false;
                        }
                        z = false;
                    }
                    sb.append("LICENSE INVALID");
                    return z;
                }
                bArr = null;
                if (bArr != null) {
                }
                sb.append("BAD PUBKEY");
                return false;
            }
        }
        sb.append("BAD RECEIPT FIELDS");
        return false;
    }
}

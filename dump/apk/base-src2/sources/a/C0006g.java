package a;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import java.nio.charset.StandardCharsets;

/* renamed from: a.g, reason: case insensitive filesystem */
/* loaded from: classes.dex */
public final class C0006g {

    /* renamed from: a, reason: collision with root package name */
    public final Context f14a;
    public final String b;
    public final Handler c = new Handler(Looper.getMainLooper());
    public volatile boolean d = false;
    public volatile boolean e = false;
    public volatile String f = "IDLE";
    public volatile String g = "";
    public volatile String h = "";
    public volatile String i = "/api/v1/update/download";

    public C0006g(Context context) {
        String str;
        Context applicationContext = context.getApplicationContext();
        this.f14a = applicationContext;
        String str2 = "2.3.0";
        try {
            PackageInfo packageInfo = applicationContext.getPackageManager().getPackageInfo(applicationContext.getPackageName(), 0);
            if (packageInfo != null && (str = packageInfo.versionName) != null && !str.isEmpty()) {
                str2 = packageInfo.versionName;
            }
        } catch (Exception unused) {
        }
        this.b = str2;
    }

    public static String b(String str) {
        StringBuilder sb = new StringBuilder(str.length());
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt == '\"' || charAt == '\\') {
                sb.append('\\');
            }
            sb.append(charAt);
        }
        return sb.toString();
    }

    /* JADX WARN: Removed duplicated region for block: B:17:0x0042  */
    /* JADX WARN: Removed duplicated region for block: B:21:0x0054 A[LOOP:0: B:9:0x002c->B:21:0x0054, LOOP_END] */
    /* JADX WARN: Removed duplicated region for block: B:22:0x0050 A[SYNTHETIC] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public static boolean c(String str, String str2) {
        int i;
        int i2;
        if (str != null && !str.isEmpty()) {
            String[] split = str.replaceFirst("^v", "").split("\\.");
            if (str2 == null) {
                str2 = "0";
            }
            String[] split2 = str2.replaceFirst("^v", "").split("\\.");
            int max = Math.max(split.length, split2.length);
            for (int i3 = 0; i3 < max; i3++) {
                if (i3 < split.length) {
                    try {
                        i = Integer.parseInt(split[i3].replaceAll("[^0-9]", ""));
                    } catch (Exception unused) {
                    }
                    if (i3 < split2.length) {
                        try {
                            i2 = Integer.parseInt(split2[i3].replaceAll("[^0-9]", ""));
                        } catch (Exception unused2) {
                        }
                        if (i != i2) {
                            return i > i2;
                        }
                    }
                    i2 = 0;
                    if (i != i2) {
                    }
                }
                i = 0;
                if (i3 < split2.length) {
                }
                i2 = 0;
                if (i != i2) {
                }
            }
        }
        return false;
    }

    public static String e(byte[] bArr) {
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

    public static boolean f(String str, String str2, String str3, String str4) {
        if (str4 != null && str4.length() == 86) {
            try {
                byte[] decode = Base64.decode(str4, 11);
                if (decode != null && decode.length == 64) {
                    String c = AbstractC0003d.c(new byte[]{126, 4, -68, -106, -5, -37, 103, 67, 91, 58, 73, -7, -125, -30, -51, 32, 6, 52, 70, -15, -46, -79, -63, 113, 78, 122, 9, -68, -109, -4, -48, 49, 67, 115, 0, -77, -109, -12, -47, 49, 40, 11, 63, 74, -87, -119, -69, -53, 113, 84, 98, 66, -10, -42, -76, -62, 54, 79, 47, 84, -72, -110, -81, -36}, 71);
                    byte[] bArr = null;
                    if ((c.length() & 1) == 0) {
                        int length = c.length() / 2;
                        byte[] bArr2 = new byte[length];
                        int i = 0;
                        while (true) {
                            if (i >= length) {
                                bArr = bArr2;
                                break;
                            }
                            int i2 = i * 2;
                            int digit = Character.digit(c.charAt(i2), 16);
                            int digit2 = Character.digit(c.charAt(i2 + 1), 16);
                            if (digit < 0 || digit2 < 0) {
                                break;
                            }
                            bArr2[i] = (byte) (digit2 | (digit << 4));
                            i++;
                        }
                    }
                    if (bArr != null && bArr.length == 32) {
                        return AbstractC0007h.e(decode, bArr, ("{\"filename\":\"" + b(str) + "\",\"sha256\":\"" + b(str2) + "\",\"version\":\"" + b(str3) + "\"}").getBytes(StandardCharsets.UTF_8));
                    }
                }
            } catch (Exception unused) {
            }
        }
        return false;
    }

    public final void a(String str, String str2, Runnable runnable) {
        if (this.e) {
            return;
        }
        this.e = true;
        this.f = "CHECKING...";
        d(runnable);
        new Thread(new RunnableC0004e(this, str, str2, runnable, 1), "pb-upd-chk").start();
    }

    public final void d(Runnable runnable) {
        if (runnable != null) {
            this.c.post(runnable);
        }
    }
}

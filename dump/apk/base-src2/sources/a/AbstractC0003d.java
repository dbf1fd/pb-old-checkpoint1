package a;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.os.Debug;
import java.io.BufferedReader;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/* renamed from: a.d, reason: case insensitive filesystem */
/* loaded from: classes.dex */
public abstract class AbstractC0003d {

    /* renamed from: a, reason: collision with root package name */
    public static volatile boolean f11a = false;

    public static boolean a(Context context) {
        SigningInfo signingInfo;
        SigningInfo signingInfo2;
        if (context == null) {
            return f11a;
        }
        boolean z = true;
        boolean z2 = Debug.isDebuggerConnected() || Debug.waitingForDebugger();
        ApplicationInfo applicationInfo = context.getApplicationInfo();
        if (applicationInfo != null && (applicationInfo.flags & 2) != 0) {
            z2 = true;
        }
        String[] strArr = {c(new byte[]{43, 28, 24, -124, -86}, 77), c(new byte[]{73, 98, 124, -20, -60, -14}, 49), c(new byte[]{23, 98, 64, -8, -36, -21, -55, -80, -94}, 100), c(new byte[]{20, 112, 78, -15, -40, -14, -33}, 120)};
        try {
            BufferedReader bufferedReader = new BufferedReader(new FileReader(c(new byte[]{28, 34, 3, -1, -52, -31, -98, 105, 71, 44, 70, -27, -58, -74, -106}, 51)));
            loop0: while (true) {
                try {
                    String readLine = bufferedReader.readLine();
                    if (readLine == null) {
                        bufferedReader.close();
                        break;
                    }
                    String lowerCase = readLine.toLowerCase(Locale.US);
                    for (int i = 0; i < 4; i++) {
                        if (lowerCase.contains(strArr[i])) {
                            bufferedReader.close();
                            z2 = true;
                            break loop0;
                        }
                    }
                } finally {
                    try {
                        bufferedReader.close();
                    } catch (Throwable th) {
                        th.addSuppressed(th);
                    }
                }
            }
        } catch (Exception unused) {
        }
        try {
            PackageManager packageManager = context.getPackageManager();
            String packageName = context.getPackageName();
            Signature[] signatureArr = null;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo packageInfo = packageManager.getPackageInfo(packageName, 134217728);
                if (packageInfo != null) {
                    signingInfo = packageInfo.signingInfo;
                    if (signingInfo != null) {
                        signingInfo2 = packageInfo.signingInfo;
                        signatureArr = signingInfo2.getApkContentsSigners();
                    }
                }
            } else {
                PackageInfo packageInfo2 = packageManager.getPackageInfo(packageName, 64);
                if (packageInfo2 != null) {
                    signatureArr = packageInfo2.signatures;
                }
            }
            if (signatureArr != null && signatureArr.length != 0) {
                MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
                String c = c(new byte[]{56, 76, -85, -119, -68, -108, 33, 87, 96, 22, -92, -123, -24, -119, 106, 28, 120, 90, -20, -104, -85, -122, 50, 68, 125, 5, -78, -59, -11, -26, -101, 124, 13, 107, 30, -3, -35, -18, -64, 36, 1, 106, 71, -13, -123, -83, -33, 52, 25, 124, 94, -22, -54, -94, -33, 54, 70, 112, 86, -32, -58, -37, -20, -98}, 92);
                int length = signatureArr.length;
                int i2 = 0;
                while (true) {
                    if (i2 >= length) {
                        break;
                    }
                    byte[] digest = messageDigest.digest(signatureArr[i2].toByteArray());
                    char[] charArray = "0123456789abcdef".toCharArray();
                    char[] cArr = new char[digest.length * 2];
                    for (int i3 = 0; i3 < digest.length; i3++) {
                        byte b = digest[i3];
                        int i4 = i3 * 2;
                        cArr[i4] = charArray[(b & 255) >>> 4];
                        cArr[i4 + 1] = charArray[b & 15];
                    }
                    String str = new String(cArr);
                    if (str.length() == c.length()) {
                        int i5 = 0;
                        for (int i6 = 0; i6 < str.length(); i6++) {
                            i5 |= str.charAt(i6) ^ c.charAt(i6);
                        }
                        if (i5 == 0) {
                            z = z2;
                            break;
                        }
                    }
                    i2++;
                }
            }
        } catch (Exception unused2) {
        }
        f11a = z;
        return z;
    }

    public static boolean b() {
        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
            f11a = true;
        }
        return f11a;
    }

    public static String c(byte[] bArr, int i) {
        byte[] bArr2 = new byte[bArr.length];
        for (int i2 = 0; i2 < bArr.length; i2++) {
            bArr2[i2] = (byte) ((bArr[i2] & 255) ^ (((i2 * 31) + i) & 255));
        }
        return new String(bArr2, StandardCharsets.UTF_8);
    }
}

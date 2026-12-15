package a;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/* loaded from: classes.dex */
public final class z {
    public static final int[][] n = {new int[]{0, 3}, new int[]{3, 1}, new int[]{1, 4}, new int[]{4, 2}, new int[]{3, 5}, new int[]{5, 6}, new int[]{6, 7}, new int[]{3, 8}, new int[]{8, 9}, new int[]{9, 10}, new int[]{2, 11}, new int[]{11, 12}, new int[]{12, 13}, new int[]{2, 14}, new int[]{14, 15}, new int[]{15, 16}};
    public double c;
    public double d;
    public double e;

    /* renamed from: a, reason: collision with root package name */
    public final double[] f31a = new double[16];
    public boolean b = false;
    public boolean f = false;
    public float g = -1.0f;
    public float h = -1.0f;
    public float i = 0.0f;
    public float j = 0.0f;
    public String k = "Waiting for match...";
    public long l = 0;
    public final ArrayList m = new ArrayList();

    public static double a(String str, double d) {
        try {
            double parseDouble = Double.parseDouble(str);
            return Double.isFinite(parseDouble) ? parseDouble : d;
        } catch (Exception unused) {
            return d;
        }
    }

    /* JADX WARN: Can't wrap try/catch for region: R(23:51|(2:55|(21:57|(1:(2:59|(1:62)(2:100|63))(2:101|102))|64|65|66|67|(1:69)(1:97)|70|71|72|(1:74)(1:94)|75|(1:77)(1:93)|78|79|80|81|(2:86|82)|88|89|48))|103|64|65|66|67|(0)(0)|70|71|72|(0)(0)|75|(0)(0)|78|79|80|81|(3:84|86|82)|90|88|89|48) */
    /* JADX WARN: Code restructure failed: missing block: B:92:0x01d9, code lost:
    
        r11 = 100;
     */
    /* JADX WARN: Code restructure failed: missing block: B:96:0x01c2, code lost:
    
        r11 = r14;
     */
    /* JADX WARN: Code restructure failed: missing block: B:99:0x01af, code lost:
    
        r8 = 7;
     */
    /* JADX WARN: Removed duplicated region for block: B:108:0x00ff  */
    /* JADX WARN: Removed duplicated region for block: B:38:0x00fa  */
    /* JADX WARN: Removed duplicated region for block: B:49:0x0127  */
    /* JADX WARN: Removed duplicated region for block: B:69:0x01b5  */
    /* JADX WARN: Removed duplicated region for block: B:74:0x01c5  */
    /* JADX WARN: Removed duplicated region for block: B:77:0x01cd  */
    /* JADX WARN: Removed duplicated region for block: B:93:0x01cf  */
    /* JADX WARN: Removed duplicated region for block: B:94:0x01c7  */
    /* JADX WARN: Removed duplicated region for block: B:97:0x01b7  */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public static z b(String str, long j, long j2) {
        long j3;
        String str2;
        String substring;
        int i;
        int indexOf;
        String substring2;
        int i2;
        int i3;
        String str3;
        String str4;
        long j4;
        int i4;
        if (str.isEmpty()) {
            return null;
        }
        String str5 = j + "|";
        if (!str.startsWith(str5)) {
            return null;
        }
        String substring3 = str.substring(str5.length());
        if ("DEAD".equals(substring3)) {
            z zVar = new z();
            zVar.k = "DEAD";
            return zVar;
        }
        int indexOf2 = substring3.indexOf(124);
        int indexOf3 = indexOf2 >= 0 ? substring3.indexOf(124, indexOf2 + 1) : -1;
        if (indexOf2 < 0 || indexOf3 < 0) {
            return null;
        }
        z zVar2 = new z();
        zVar2.l = j2;
        String str6 = ",";
        String[] split = substring3.substring(0, indexOf2).split(",");
        if (split.length < 16) {
            return null;
        }
        int i5 = 0;
        while (true) {
            j3 = 0;
            if (i5 >= 16) {
                break;
            }
            zVar2.f31a[i5] = a(split[i5], 0.0d);
            i5++;
        }
        char c = 1;
        zVar2.b = true;
        String[] split2 = substring3.substring(indexOf2 + 1, indexOf3).split(",", -1);
        int i6 = 2;
        if (split2.length >= 3) {
            zVar2.c = a(split2[0], 0.0d);
            zVar2.d = a(split2[1], 0.0d);
            zVar2.e = a(split2[2], 0.0d);
            zVar2.f = true;
            if (split2.length >= 4) {
                "1".equals(split2[3]);
            }
            if (split2.length >= 5) {
                String str7 = split2[4];
            }
            if (split2.length >= 9) {
                str2 = "1";
                zVar2.g = (float) a(split2[5], -1.0d);
                zVar2.h = (float) a(split2[6], -1.0d);
                zVar2.i = (float) a(split2[7], 0.0d);
                zVar2.j = (float) a(split2[8], 0.0d);
                int i7 = indexOf3 + 1;
                int indexOf4 = substring3.indexOf(124, i7);
                substring = indexOf4 >= 0 ? substring3.substring(i7) : substring3.substring(i7, indexOf4);
                i = 0;
                while (i < substring.length() && (indexOf = substring.indexOf(59, i)) >= 0) {
                    substring2 = substring.substring(i, indexOf);
                    int i8 = indexOf + 1;
                    if (!substring2.isEmpty()) {
                        String[] split3 = substring2.split(str6);
                        if (split3.length >= 8) {
                            y yVar = new y();
                            String str8 = split3[0];
                            String str9 = split3[c];
                            String str10 = "";
                            if (str9 != null && !str9.isEmpty()) {
                                int length = str9.length();
                                if ((length & 1) == 0) {
                                    byte[] bArr = new byte[length / 2];
                                    int i9 = 0;
                                    while (true) {
                                        if (i9 >= length) {
                                            str10 = new String(bArr, StandardCharsets.UTF_8);
                                            break;
                                        }
                                        int digit = Character.digit(str9.charAt(i9), 16);
                                        int digit2 = Character.digit(str9.charAt(i9 + 1), 16);
                                        if (digit < 0 || digit2 < 0) {
                                            break;
                                        }
                                        bArr[i9 / 2] = (byte) (digit2 | (digit << 4));
                                        i9 += 2;
                                    }
                                    yVar.f30a = str10;
                                    yVar.b = a(split3[i6], 0.0d);
                                    yVar.c = a(split3[3], 0.0d);
                                    yVar.d = a(split3[4], 0.0d);
                                    int i10 = Integer.parseInt(split3[5]);
                                    yVar.e = i10;
                                    yVar.f = i10 != 0;
                                    int i11 = Integer.parseInt(split3[6]);
                                    yVar.g = i11 == i6;
                                    yVar.h = i11 != 1;
                                    int i12 = Integer.parseInt(split3[7]);
                                    yVar.i = i12;
                                    i2 = 8;
                                    i3 = 0;
                                    while (i3 < 17 && (i4 = i2 + 3) < split3.length) {
                                        String str11 = str2;
                                        boolean equals = str11.equals(split3[i2]);
                                        int i13 = i3;
                                        double a2 = a(split3[i2 + 1], 0.0d);
                                        double a3 = a(split3[i2 + 2], 0.0d);
                                        double a4 = a(split3[i4], 0.0d);
                                        x xVar = yVar.j[i13];
                                        xVar.f29a = equals;
                                        xVar.b = a2;
                                        xVar.c = a3;
                                        xVar.d = a4;
                                        i2 += 4;
                                        i3 = i13 + 1;
                                        str6 = str6;
                                        str2 = str11;
                                    }
                                    str3 = str6;
                                    str4 = str2;
                                    j4 = 0;
                                    zVar2.m.add(yVar);
                                    str2 = str4;
                                    i = i8;
                                    j3 = j4;
                                    c = 1;
                                    i6 = 2;
                                    str6 = str3;
                                }
                            }
                            yVar.f30a = str10;
                            yVar.b = a(split3[i6], 0.0d);
                            yVar.c = a(split3[3], 0.0d);
                            yVar.d = a(split3[4], 0.0d);
                            int i102 = Integer.parseInt(split3[5]);
                            yVar.e = i102;
                            yVar.f = i102 != 0;
                            int i112 = Integer.parseInt(split3[6]);
                            yVar.g = i112 == i6;
                            yVar.h = i112 != 1;
                            int i122 = Integer.parseInt(split3[7]);
                            yVar.i = i122;
                            i2 = 8;
                            i3 = 0;
                            while (i3 < 17) {
                                String str112 = str2;
                                boolean equals2 = str112.equals(split3[i2]);
                                int i132 = i3;
                                double a22 = a(split3[i2 + 1], 0.0d);
                                double a32 = a(split3[i2 + 2], 0.0d);
                                double a42 = a(split3[i4], 0.0d);
                                x xVar2 = yVar.j[i132];
                                xVar2.f29a = equals2;
                                xVar2.b = a22;
                                xVar2.c = a32;
                                xVar2.d = a42;
                                i2 += 4;
                                i3 = i132 + 1;
                                str6 = str6;
                                str2 = str112;
                            }
                            str3 = str6;
                            str4 = str2;
                            j4 = 0;
                            zVar2.m.add(yVar);
                            str2 = str4;
                            i = i8;
                            j3 = j4;
                            c = 1;
                            i6 = 2;
                            str6 = str3;
                        }
                    }
                    str3 = str6;
                    j4 = j3;
                    str4 = str2;
                    str2 = str4;
                    i = i8;
                    j3 = j4;
                    c = 1;
                    i6 = 2;
                    str6 = str3;
                }
                zVar2.k = "LIVE";
                return zVar2;
            }
        }
        str2 = "1";
        int i72 = indexOf3 + 1;
        int indexOf42 = substring3.indexOf(124, i72);
        if (indexOf42 >= 0) {
        }
        i = 0;
        while (i < substring.length()) {
            substring2 = substring.substring(i, indexOf);
            int i82 = indexOf + 1;
            if (!substring2.isEmpty()) {
            }
            str3 = str6;
            j4 = j3;
            str4 = str2;
            str2 = str4;
            i = i82;
            j3 = j4;
            c = 1;
            i6 = 2;
            str6 = str3;
        }
        zVar2.k = "LIVE";
        return zVar2;
    }

    public static boolean c(double[] dArr, double d, double d2, double d3, float f, float f2, float[] fArr) {
        double d4 = (dArr[8] * d3) + (dArr[4] * d2) + (dArr[0] * d) + dArr[12];
        double d5 = (dArr[9] * d3) + (dArr[5] * d2) + (dArr[1] * d) + dArr[13];
        double d6 = (dArr[11] * d3) + (dArr[7] * d2) + (dArr[3] * d) + dArr[15];
        if (Double.isFinite(d6) && d6 > 0.05d) {
            double d7 = d4 / d6;
            double d8 = d5 / d6;
            if (Double.isFinite(d7) && Double.isFinite(d8) && d7 >= -1.35d && d7 <= 1.35d && d8 >= -1.35d && d8 <= 1.35d) {
                fArr[0] = (float) (((d7 * 0.5d) + 0.5d) * f);
                fArr[1] = (float) ((0.5d - (d8 * 0.5d)) * f2);
                return true;
            }
        }
        return false;
    }
}

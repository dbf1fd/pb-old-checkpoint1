package a;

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
        To view partially-correct add '--show-bad-code' argument
    */
    public static a.z b(java.lang.String r21, long r22, long r24) {
        /*
            Method dump skipped, instructions count: 585
            To view this dump add '--comments-level debug' option
        */
        throw new UnsupportedOperationException("Method not decompiled: a.z.b(java.lang.String, long, long):a.z");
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

package a;

import android.os.SystemClock;
import android.webkit.WebView;

/* renamed from: a.a, reason: case insensitive filesystem */
/* loaded from: classes.dex */
public final class RunnableC0000a implements Runnable {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f9a;
    public final /* synthetic */ Object b;

    public /* synthetic */ RunnableC0000a(Object obj, int i) {
        this.f9a = i;
        this.b = obj;
    }

    /* JADX WARN: Code restructure failed: missing block: B:181:0x03cf, code lost:
    
        if (r28 == false) goto L189;
     */
    /* JADX WARN: Code restructure failed: missing block: B:70:0x028b, code lost:
    
        if (r4 == false) goto L141;
     */
    /* JADX WARN: Code restructure failed: missing block: B:71:0x028e, code lost:
    
        r2 = r1.n;
        r4 = r2[0] - r26;
        r2 = r2[1] - r27;
        r3 = (float) java.lang.Math.hypot(r4, r2);
     */
    /* JADX WARN: Code restructure failed: missing block: B:72:0x02a3, code lost:
    
        if (r3 >= r29) goto L141;
     */
    /* JADX WARN: Code restructure failed: missing block: B:73:0x02a5, code lost:
    
        r23 = r2;
        r8 = r3;
        r22 = r4;
        r15 = true;
     */
    /* JADX WARN: Removed duplicated region for block: B:158:0x0321  */
    /* JADX WARN: Removed duplicated region for block: B:164:0x0363  */
    /* JADX WARN: Removed duplicated region for block: B:167:0x038a  */
    /* JADX WARN: Removed duplicated region for block: B:176:0x037b  */
    @Override // java.lang.Runnable
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public final void run() {
        boolean z;
        C0009j c0009j;
        float f;
        float f2;
        float f3;
        float max;
        float f4;
        float f5;
        float f6;
        float f7;
        float f8;
        float f9;
        float f10;
        float f11;
        int i;
        float[] fArr;
        z zVar;
        boolean z2;
        z zVar2;
        float f12;
        z zVar3;
        float f13;
        boolean z3;
        y yVar;
        double[] dArr;
        int i2;
        int i3;
        boolean c;
        boolean z4;
        float[] fArr2;
        double d;
        double d2;
        RunnableC0000a runnableC0000a = this;
        switch (runnableC0000a.f9a) {
            case 0:
                C0001b c0001b = (C0001b) runnableC0000a.b;
                if (c0001b.i) {
                    char c2 = 0;
                    if (!c0001b.h || AbstractC0003d.b() || !c0001b.b.p || c0001b.b.w) {
                        z = false;
                        c0009j = c0001b.c;
                    } else if (c0001b.b.u != 1 || c0001b.f) {
                        z zVar4 = c0001b.e;
                        long uptimeMillis = SystemClock.uptimeMillis();
                        if (zVar4 != null && zVar4.b && uptimeMillis - zVar4.l <= 500) {
                            int width = c0001b.f10a.getWidth();
                            int height = c0001b.f10a.getHeight();
                            if (width > 0 && height > 0) {
                                float f14 = width;
                                float f15 = f14 * 0.5f;
                                float f16 = height;
                                float f17 = 0.5f * f16;
                                float f18 = c0001b.b.r;
                                int i4 = 0;
                                boolean z5 = false;
                                float f19 = 0.0f;
                                float f20 = 0.0f;
                                while (i4 < zVar4.m.size()) {
                                    y yVar2 = (y) zVar4.m.get(i4);
                                    if (yVar2.i > 0 && ((yVar2.h || !yVar2.g) && !(c0001b.b.n && c0001b.b.o && yVar2.f))) {
                                        double[] dArr2 = zVar4.f31a;
                                        float[] fArr3 = c0001b.n;
                                        int i5 = c0001b.b.t;
                                        int i6 = 3;
                                        if (i5 == 0) {
                                            x[] xVarArr = yVar2.j;
                                            x xVar = xVarArr[c2];
                                            x xVar2 = xVarArr[3];
                                            if (xVar == null || !xVar.f29a) {
                                                f9 = f14;
                                                f10 = f17;
                                                f11 = f15;
                                                i = i4;
                                                fArr = fArr3;
                                                zVar2 = zVar4;
                                                z2 = z5;
                                                f12 = f18;
                                                y yVar3 = yVar2;
                                                c = z.c(dArr2, yVar3.b, yVar3.c + 1.45d, yVar3.d, f9, f16, fArr);
                                                break;
                                            } else {
                                                f9 = f14;
                                                double d3 = xVar.b;
                                                i = i4;
                                                double d4 = xVar.c;
                                                double d5 = xVar.d;
                                                if (xVar2 != null) {
                                                    z4 = z5;
                                                    f10 = f17;
                                                    f11 = f15;
                                                    if (xVar2.f29a) {
                                                        double d6 = ((d3 - xVar2.b) * 0.5d) + d3;
                                                        double d7 = ((d4 - xVar2.c) * 0.5d) + d4;
                                                        d2 = ((d5 - xVar2.d) * 0.5d) + d5;
                                                        fArr2 = fArr3;
                                                        d = d7;
                                                        d3 = d6;
                                                        c = z.c(dArr2, d3, d, d2, f9, f16, fArr2);
                                                        zVar2 = zVar4;
                                                        z2 = z4;
                                                        f12 = f18;
                                                        break;
                                                    }
                                                } else {
                                                    f10 = f17;
                                                    f11 = f15;
                                                    z4 = z5;
                                                }
                                                fArr2 = fArr3;
                                                d = d4;
                                                d2 = d5;
                                                c = z.c(dArr2, d3, d, d2, f9, f16, fArr2);
                                                zVar2 = zVar4;
                                                z2 = z4;
                                                f12 = f18;
                                            }
                                        } else {
                                            f9 = f14;
                                            f10 = f17;
                                            f11 = f15;
                                            i = i4;
                                            fArr = fArr3;
                                            boolean z6 = z5;
                                            if (i5 == 1) {
                                                x xVar3 = yVar2.j[4];
                                                if (xVar3 == null || !xVar3.f29a) {
                                                    zVar = zVar4;
                                                    z2 = z6;
                                                } else {
                                                    z2 = z6;
                                                    c = z.c(dArr2, xVar3.b, xVar3.c, xVar3.d, f9, f16, fArr);
                                                    zVar2 = zVar4;
                                                    f12 = f18;
                                                }
                                            } else {
                                                zVar = zVar4;
                                                z2 = z6;
                                                boolean z7 = c0001b.b.n && (i3 = yVar2.e) > 0 && i3 < 7;
                                                float f21 = Float.MAX_VALUE;
                                                int i7 = 0;
                                                boolean z8 = false;
                                                while (true) {
                                                    int i8 = 2;
                                                    if (i7 < (z7 ? 2 : 1)) {
                                                        int i9 = 0;
                                                        while (i9 < 17) {
                                                            if (i7 == 0 && z7) {
                                                                int i10 = yVar2.e;
                                                                if (i9 != 0) {
                                                                }
                                                                z3 = z7;
                                                                zVar3 = zVar;
                                                                f13 = f18;
                                                                yVar = yVar2;
                                                                dArr = dArr2;
                                                                i2 = i9;
                                                                i9 = i2 + 1;
                                                                yVar2 = yVar;
                                                                f18 = f13;
                                                                zVar = zVar3;
                                                                z7 = z3;
                                                                dArr2 = dArr;
                                                                i8 = 2;
                                                                i6 = 3;
                                                                break;
                                                            }
                                                            x xVar4 = yVar2.j[i9];
                                                            if (xVar4 != null && xVar4.f29a) {
                                                                zVar3 = zVar;
                                                                f13 = f18;
                                                                z3 = z7;
                                                                yVar = yVar2;
                                                                dArr = dArr2;
                                                                i2 = i9;
                                                                if (z.c(dArr2, xVar4.b, xVar4.c, xVar4.d, f9, f16, c0001b.o)) {
                                                                    float[] fArr4 = c0001b.o;
                                                                    float hypot = (float) Math.hypot(fArr4[0] - f11, fArr4[1] - f10);
                                                                    if (hypot < f21) {
                                                                        float[] fArr5 = c0001b.o;
                                                                        fArr[0] = fArr5[0];
                                                                        fArr[1] = fArr5[1];
                                                                        f21 = hypot;
                                                                        z8 = true;
                                                                    }
                                                                }
                                                                i9 = i2 + 1;
                                                                yVar2 = yVar;
                                                                f18 = f13;
                                                                zVar = zVar3;
                                                                z7 = z3;
                                                                dArr2 = dArr;
                                                                i8 = 2;
                                                                i6 = 3;
                                                            }
                                                            z3 = z7;
                                                            zVar3 = zVar;
                                                            f13 = f18;
                                                            yVar = yVar2;
                                                            dArr = dArr2;
                                                            i2 = i9;
                                                            i9 = i2 + 1;
                                                            yVar2 = yVar;
                                                            f18 = f13;
                                                            zVar = zVar3;
                                                            z7 = z3;
                                                            dArr2 = dArr;
                                                            i8 = 2;
                                                            i6 = 3;
                                                        }
                                                        boolean z9 = z7;
                                                        zVar2 = zVar;
                                                        f12 = f18;
                                                        y yVar4 = yVar2;
                                                        double[] dArr3 = dArr2;
                                                        if (z8) {
                                                            break;
                                                        } else {
                                                            i7++;
                                                            yVar2 = yVar4;
                                                            f18 = f12;
                                                            zVar = zVar2;
                                                            z7 = z9;
                                                            dArr2 = dArr3;
                                                            i6 = 3;
                                                        }
                                                    }
                                                }
                                            }
                                            zVar2 = zVar;
                                            f12 = f18;
                                            y yVar32 = yVar2;
                                            c = z.c(dArr2, yVar32.b, yVar32.c + 1.45d, yVar32.d, f9, f16, fArr);
                                        }
                                    } else {
                                        zVar2 = zVar4;
                                        f9 = f14;
                                        f10 = f17;
                                        f11 = f15;
                                        f12 = f18;
                                        i = i4;
                                        z2 = z5;
                                    }
                                    z5 = z2;
                                    f18 = f12;
                                    i4 = i + 1;
                                    f14 = f9;
                                    f15 = f11;
                                    f17 = f10;
                                    zVar4 = zVar2;
                                    c2 = 0;
                                }
                                z zVar5 = zVar4;
                                float f22 = f14;
                                float f23 = f15;
                                float f24 = f18;
                                boolean z10 = z5;
                                if (!z10 || f24 < 1.5f) {
                                    c0001b.c.d = z10;
                                    break;
                                } else {
                                    c0001b.c.d = true;
                                    float max2 = Math.max(1.0f, c0001b.b.s);
                                    float f25 = f19 / max2;
                                    float f26 = f20 / max2;
                                    float hypot2 = (float) Math.hypot(f25, f26);
                                    if (hypot2 > 24.0f) {
                                        float f27 = 24.0f / hypot2;
                                        f25 *= f27;
                                        f26 *= f27;
                                    }
                                    float f28 = f26;
                                    float f29 = f25;
                                    WebView webView = c0001b.f10a;
                                    if (webView != null) {
                                        long uptimeMillis2 = SystemClock.uptimeMillis();
                                        float f30 = zVar5.g;
                                        if (f30 > 0.0f) {
                                            float f31 = zVar5.i;
                                            if (f31 > 0.0f) {
                                                f = (f22 / f31) * f30;
                                                f2 = zVar5.h;
                                                if (f2 > 0.0f) {
                                                    float f32 = zVar5.j;
                                                    if (f32 > 0.0f) {
                                                        f3 = (f16 / f32) * f2;
                                                        float f33 = f3;
                                                        float f34 = f22 * 0.12f;
                                                        float f35 = 0.15f * f16;
                                                        max = Math.max(f23, f - f34);
                                                        float min = Math.min(0.9f * f22, f34 + f);
                                                        float max3 = Math.max(0.18f * f16, f33 - f35);
                                                        float min2 = Math.min(f16 * 0.72f, f35 + f33);
                                                        if (c0001b.j) {
                                                            f4 = f33;
                                                            f5 = f;
                                                        } else {
                                                            c0001b.k = uptimeMillis2;
                                                            c0001b.l = f;
                                                            c0001b.m = f33;
                                                            f4 = f33;
                                                            f5 = f;
                                                            c0001b.b(webView, 0, uptimeMillis2, uptimeMillis2, f, f4);
                                                            c0001b.j = true;
                                                        }
                                                        float f36 = c0001b.l;
                                                        f6 = f36 + f29;
                                                        float f37 = c0001b.m;
                                                        float f38 = f37 + f28;
                                                        if (f6 >= max || f6 > min || f38 < max3 || f38 > min2) {
                                                            c0001b.b(webView, 1, c0001b.k, uptimeMillis2, f36, f37);
                                                            c0001b.k = uptimeMillis2;
                                                            c0001b.l = f5;
                                                            float f39 = f4;
                                                            c0001b.m = f39;
                                                            c0001b.b(webView, 0, uptimeMillis2, uptimeMillis2, f5, f39);
                                                            f7 = c0001b.l + f29;
                                                            f8 = c0001b.m + f28;
                                                        } else {
                                                            f7 = f6;
                                                            f8 = f38;
                                                        }
                                                        c0001b.l = f7;
                                                        c0001b.m = f8;
                                                        c0001b.b(webView, 2, c0001b.k, uptimeMillis2, f7, f8);
                                                    }
                                                }
                                                f3 = 0.35f * f16;
                                                float f332 = f3;
                                                float f342 = f22 * 0.12f;
                                                float f352 = 0.15f * f16;
                                                max = Math.max(f23, f - f342);
                                                float min3 = Math.min(0.9f * f22, f342 + f);
                                                float max32 = Math.max(0.18f * f16, f332 - f352);
                                                float min22 = Math.min(f16 * 0.72f, f352 + f332);
                                                if (c0001b.j) {
                                                }
                                                float f362 = c0001b.l;
                                                f6 = f362 + f29;
                                                float f372 = c0001b.m;
                                                float f382 = f372 + f28;
                                                if (f6 >= max) {
                                                }
                                                c0001b.b(webView, 1, c0001b.k, uptimeMillis2, f362, f372);
                                                c0001b.k = uptimeMillis2;
                                                c0001b.l = f5;
                                                float f392 = f4;
                                                c0001b.m = f392;
                                                c0001b.b(webView, 0, uptimeMillis2, uptimeMillis2, f5, f392);
                                                f7 = c0001b.l + f29;
                                                f8 = c0001b.m + f28;
                                                c0001b.l = f7;
                                                c0001b.m = f8;
                                                c0001b.b(webView, 2, c0001b.k, uptimeMillis2, f7, f8);
                                            }
                                        }
                                        f = 0.7f * f22;
                                        f2 = zVar5.h;
                                        if (f2 > 0.0f) {
                                        }
                                        f3 = 0.35f * f16;
                                        float f3322 = f3;
                                        float f3422 = f22 * 0.12f;
                                        float f3522 = 0.15f * f16;
                                        max = Math.max(f23, f - f3422);
                                        float min32 = Math.min(0.9f * f22, f3422 + f);
                                        float max322 = Math.max(0.18f * f16, f3322 - f3522);
                                        float min222 = Math.min(f16 * 0.72f, f3522 + f3322);
                                        if (c0001b.j) {
                                        }
                                        float f3622 = c0001b.l;
                                        f6 = f3622 + f29;
                                        float f3722 = c0001b.m;
                                        float f3822 = f3722 + f28;
                                        if (f6 >= max) {
                                        }
                                        c0001b.b(webView, 1, c0001b.k, uptimeMillis2, f3622, f3722);
                                        c0001b.k = uptimeMillis2;
                                        c0001b.l = f5;
                                        float f3922 = f4;
                                        c0001b.m = f3922;
                                        c0001b.b(webView, 0, uptimeMillis2, uptimeMillis2, f5, f3922);
                                        f7 = c0001b.l + f29;
                                        f8 = c0001b.m + f28;
                                        c0001b.l = f7;
                                        c0001b.m = f8;
                                        c0001b.b(webView, 2, c0001b.k, uptimeMillis2, f7, f8);
                                    }
                                }
                                runnableC0000a = this;
                                ((C0001b) runnableC0000a.b).d.postDelayed(runnableC0000a, 16L);
                                break;
                            } else {
                                c0009j = c0001b.c;
                                z = false;
                            }
                        } else {
                            z = false;
                            c0009j = c0001b.c;
                        }
                    } else {
                        c0001b.c.d = false;
                        c0001b.a();
                        ((C0001b) runnableC0000a.b).d.postDelayed(runnableC0000a, 16L);
                    }
                    c0009j.d = z;
                    c0001b.a();
                    runnableC0000a = this;
                    ((C0001b) runnableC0000a.b).d.postDelayed(runnableC0000a, 16L);
                }
                break;
            default:
                if (((B) runnableC0000a.b).l) {
                    String str = ((B) runnableC0000a.b).i;
                    if (!str.isEmpty()) {
                        ((B) runnableC0000a.b).o(str);
                    }
                    ((B) runnableC0000a.b).d.postDelayed(runnableC0000a, 75000L);
                    break;
                }
                break;
        }
    }
}

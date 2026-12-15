package a;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/* renamed from: a.j, reason: case insensitive filesystem */
/* loaded from: classes.dex */
public final class C0009j extends View {
    public int A;

    /* renamed from: a, reason: collision with root package name */
    public final C0008i f17a;
    public volatile z b;
    public volatile String c;
    public volatile boolean d;
    public volatile boolean e;
    public final Paint f;
    public final Paint g;
    public final Paint h;
    public final Paint i;
    public final Paint j;
    public final Paint k;
    public final Paint l;
    public final Paint m;
    public final Paint n;
    public final Paint o;
    public final Paint p;
    public final Paint q;
    public final Paint r;
    public final Paint s;
    public final float[] t;
    public final float[] u;
    public final float[] v;
    public final float[] w;
    public final boolean[] x;
    public long y;
    public int z;

    public C0009j(Context context, C0008i c0008i) {
        super(context);
        this.c = "CDP: starting";
        this.d = false;
        this.e = false;
        Paint paint = new Paint(1);
        this.f = paint;
        Paint paint2 = new Paint(1);
        this.g = paint2;
        Paint paint3 = new Paint(1);
        this.h = paint3;
        Paint paint4 = new Paint(1);
        this.i = paint4;
        Paint paint5 = new Paint(1);
        this.j = paint5;
        Paint paint6 = new Paint(1);
        this.k = paint6;
        Paint paint7 = new Paint(1);
        this.l = paint7;
        Paint paint8 = new Paint(1);
        this.m = paint8;
        Paint paint9 = new Paint(1);
        this.n = paint9;
        Paint paint10 = new Paint(1);
        this.o = paint10;
        Paint paint11 = new Paint(1);
        this.p = paint11;
        Paint paint12 = new Paint(1);
        this.q = paint12;
        Paint paint13 = new Paint(1);
        this.r = paint13;
        Paint paint14 = new Paint(1);
        this.s = paint14;
        this.t = new float[2];
        this.u = new float[2];
        this.v = new float[17];
        this.w = new float[17];
        this.x = new boolean[17];
        this.y = System.nanoTime();
        this.z = 0;
        this.A = 0;
        this.f17a = c0008i;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        float f = getResources().getDisplayMetrics().density;
        Paint.Style style = Paint.Style.STROKE;
        paint.setStyle(style);
        paint.setStrokeWidth(f * 1.8f);
        paint.setStrokeCap(Paint.Cap.SQUARE);
        paint2.setStyle(style);
        paint2.setStrokeWidth(3.4f * f);
        paint2.setColor(-1342177280);
        paint3.setStyle(style);
        paint3.setStrokeWidth(1.5f * f);
        Paint.Cap cap = Paint.Cap.ROUND;
        paint3.setStrokeCap(cap);
        paint4.setStyle(style);
        paint4.setStrokeWidth(3.0f * f);
        paint4.setColor(-1610612736);
        paint4.setStrokeCap(cap);
        paint5.setColor(-788743);
        paint5.setTextSize(11.0f * f);
        paint5.setFakeBoldText(true);
        paint5.setShadowLayer(2.5f * f, 0.0f, 1.0f * f, -872415232);
        Paint.Style style2 = Paint.Style.FILL;
        paint6.setStyle(style2);
        paint6.setColor(-1727394544);
        paint7.setStyle(style2);
        paint7.setColor(-1341452782);
        paint8.setStyle(style2);
        paint9.setStyle(style);
        paint9.setStrokeWidth(1.4f * f);
        paint9.setColor(-1441744511);
        paint10.setStyle(style2);
        paint10.setColor(-670429936);
        paint11.setStyle(style);
        float f2 = 1.2f * f;
        paint11.setStrokeWidth(f2);
        paint11.setColor(-15681151);
        paint12.setColor(-15681151);
        paint12.setTextSize(12.5f * f);
        paint12.setFakeBoldText(true);
        paint13.setColor(-2695451);
        paint13.setTextSize(f * 10.5f);
        paint14.setStyle(style);
        paint14.setStrokeWidth(f2);
    }

    public static void a(Canvas canvas, float f, float f2, float f3, float f4, float f5, float f6, Paint paint) {
        float f7 = f + f5;
        canvas.drawLine(f, f2, f7, f2, paint);
        float f8 = f2 + f6;
        canvas.drawLine(f, f2, f, f8, paint);
        float f9 = f3 - f5;
        canvas.drawLine(f9, f2, f3, f2, paint);
        canvas.drawLine(f3, f2, f3, f8, paint);
        canvas.drawLine(f, f4, f7, f4, paint);
        float f10 = f4 - f6;
        canvas.drawLine(f, f10, f, f4, paint);
        canvas.drawLine(f9, f4, f3, f4, paint);
        canvas.drawLine(f3, f10, f3, f4, paint);
    }

    /* JADX WARN: Code restructure failed: missing block: B:101:0x01da, code lost:
    
        r13 = r44 + 1;
        r14 = r7;
        r3 = r40;
        r2 = r41;
        r12 = r42;
        r5 = r43;
        r7 = r45;
        r15 = r46;
     */
    /* JADX WARN: Code restructure failed: missing block: B:103:0x01d5, code lost:
    
        r48.x[r44] = false;
     */
    /* JADX WARN: Code restructure failed: missing block: B:105:0x01c6, code lost:
    
        r41 = r2;
        r40 = r3;
        r43 = r5;
        r45 = r7;
        r42 = r12;
        r44 = r13;
        r7 = r14;
        r46 = r15;
     */
    /* JADX WARN: Code restructure failed: missing block: B:107:0x01ee, code lost:
    
        r41 = r2;
        r40 = r3;
        r43 = r5;
        r45 = r7;
        r42 = r12;
        r7 = r14;
        r46 = r15;
     */
    /* JADX WARN: Code restructure failed: missing block: B:108:0x0200, code lost:
    
        if (r4 >= 2) goto L131;
     */
    /* JADX WARN: Code restructure failed: missing block: B:110:0x021a, code lost:
    
        if (a.z.c(r46, r7.b, r7.c, r7.d, r8, r6, r48.t) != false) goto L124;
     */
    /* JADX WARN: Code restructure failed: missing block: B:111:0x021c, code lost:
    
        r21 = r6;
        r38 = r8;
        r37 = r40;
        r7 = r43;
        r22 = r45;
        r8 = r49;
     */
    /* JADX WARN: Code restructure failed: missing block: B:112:0x0516, code lost:
    
        r1 = r28;
        r2 = r29;
     */
    /* JADX WARN: Code restructure failed: missing block: B:115:0x0249, code lost:
    
        if (a.z.c(r46, r7.b, r7.c + 1.85d, r7.d, r8, r6, r48.u) != false) goto L127;
     */
    /* JADX WARN: Code restructure failed: missing block: B:116:0x024c, code lost:
    
        r2 = r48.t;
        r5 = r2[0];
        r2 = r2[1];
        r11 = r48.u[1];
        r3 = java.lang.Math.abs(r2 - r11);
     */
    /* JADX WARN: Code restructure failed: missing block: B:117:0x0260, code lost:
    
        if (r3 >= 4.0f) goto L130;
     */
    /* JADX WARN: Code restructure failed: missing block: B:118:0x0262, code lost:
    
        r3 = 4.0f;
     */
    /* JADX WARN: Code restructure failed: missing block: B:119:0x0263, code lost:
    
        r3 = (r3 * 0.48f) * 0.5f;
        r12 = r5 - r3;
        r5 = r5 + r3;
        r3 = java.lang.Math.min(r11, r2);
        r13 = java.lang.Math.max(r11, r2);
        r11 = r3;
        r14 = r12;
        r12 = r5;
     */
    /* JADX WARN: Code restructure failed: missing block: B:121:0x02bb, code lost:
    
        if (r12 < 0.0f) goto L123;
     */
    /* JADX WARN: Code restructure failed: missing block: B:123:0x02bf, code lost:
    
        if (r14 > r8) goto L123;
     */
    /* JADX WARN: Code restructure failed: missing block: B:125:0x02c3, code lost:
    
        if (r13 < 0.0f) goto L123;
     */
    /* JADX WARN: Code restructure failed: missing block: B:127:0x02c7, code lost:
    
        if (r11 <= r6) goto L145;
     */
    /* JADX WARN: Code restructure failed: missing block: B:129:0x02cd, code lost:
    
        if (r1 == false) goto L164;
     */
    /* JADX WARN: Code restructure failed: missing block: B:130:0x02cf, code lost:
    
        r5 = 2;
     */
    /* JADX WARN: Code restructure failed: missing block: B:131:0x02d0, code lost:
    
        if (r4 < 2) goto L163;
     */
    /* JADX WARN: Code restructure failed: missing block: B:132:0x02d2, code lost:
    
        r2 = r41;
        r48.h.setColor(r2);
        r17 = a.z.n;
        r4 = 0;
     */
    /* JADX WARN: Code restructure failed: missing block: B:134:0x02de, code lost:
    
        if (r4 >= 16) goto L249;
     */
    /* JADX WARN: Code restructure failed: missing block: B:135:0x02e0, code lost:
    
        r1 = r17[r4];
        r18 = r1[0];
        r19 = r1[1];
        r1 = r48.x;
     */
    /* JADX WARN: Code restructure failed: missing block: B:136:0x02ec, code lost:
    
        if (r1[r18] == false) goto L157;
     */
    /* JADX WARN: Code restructure failed: missing block: B:138:0x02f0, code lost:
    
        if (r1[r19] == false) goto L157;
     */
    /* JADX WARN: Code restructure failed: missing block: B:139:0x02f2, code lost:
    
        r1 = r48.v;
        r3 = r1[r18];
        r5 = r48.w;
        r10 = r2;
        r37 = r40;
        r38 = r4;
        r20 = 2;
        r47 = r43;
        r21 = r6;
        r49.drawLine(r3, r5[r18], r1[r19], r5[r19], r48.i);
        r1 = r48.v;
        r2 = r1[r18];
        r3 = r48.w;
        r49.drawLine(r2, r3[r18], r1[r19], r3[r19], r48.h);
     */
    /* JADX WARN: Code restructure failed: missing block: B:141:0x033f, code lost:
    
        r4 = r38 + 1;
        r2 = r10;
        r5 = r20;
        r6 = r21;
        r40 = r37;
        r43 = r47;
     */
    /* JADX WARN: Code restructure failed: missing block: B:142:0x0334, code lost:
    
        r10 = r2;
        r38 = r4;
        r20 = r5;
        r21 = r6;
        r37 = r40;
        r47 = r43;
     */
    /* JADX WARN: Code restructure failed: missing block: B:145:0x034d, code lost:
    
        r10 = r2;
        r21 = r6;
        r37 = r40;
        r47 = r43;
     */
    /* JADX WARN: Code restructure failed: missing block: B:146:0x035b, code lost:
    
        if (r48.x[0] == false) goto L162;
     */
    /* JADX WARN: Code restructure failed: missing block: B:147:0x035d, code lost:
    
        r1 = java.lang.Math.max(r42 * 3.5f, java.lang.Math.min(r42 * 14.0f, java.lang.Math.max(12.0f, r13 - r11) * 0.085f));
        r9 = r49;
        r9.drawCircle(r48.v[0], r48.w[0], r1, r48.i);
        r9.drawCircle(r48.v[0], r48.w[0], r1, r48.h);
     */
    /* JADX WARN: Code restructure failed: missing block: B:148:0x03ac, code lost:
    
        if (r30 == false) goto L167;
     */
    /* JADX WARN: Code restructure failed: missing block: B:149:0x03ae, code lost:
    
        r17 = (r12 - r14) * 0.28f;
        r18 = (r13 - r11) * 0.22f;
        r48.f.setColor(r10);
        r2 = r14;
        r3 = r11;
        r4 = r12;
        r5 = r13;
        r15 = r7;
        r22 = r45;
        r38 = r8;
        a(r49, r2, r3, r4, r5, r17, r18, r48.g);
        a(r49, r2, r3, r4, r5, r17, r18, r48.f);
     */
    /* JADX WARN: Code restructure failed: missing block: B:150:0x03e4, code lost:
    
        if (r32 == false) goto L177;
     */
    /* JADX WARN: Code restructure failed: missing block: B:151:0x03e6, code lost:
    
        r1 = 3.2f * r42;
        r7 = (r14 - r1) - (r42 * 3.5f);
        r8 = java.lang.Math.max(0.0f, java.lang.Math.min(1.0f, r15.i / 100.0f));
        r16 = r7 + r1;
        r49.drawRect(r7 - 1.0f, r11 - 1.0f, r16 + 1.0f, r13 + 1.0f, r48.l);
     */
    /* JADX WARN: Code restructure failed: missing block: B:152:0x041f, code lost:
    
        if (r8 <= 0.6f) goto L172;
     */
    /* JADX WARN: Code restructure failed: missing block: B:153:0x0421, code lost:
    
        r1 = -15681151;
     */
    /* JADX WARN: Code restructure failed: missing block: B:154:0x0430, code lost:
    
        r48.m.setColor(r1);
        r49.drawRect(r7, r13 - ((r13 - r11) * r8), r16, r13, r48.m);
     */
    /* JADX WARN: Code restructure failed: missing block: B:156:0x0429, code lost:
    
        if (r8 <= 0.3f) goto L175;
     */
    /* JADX WARN: Code restructure failed: missing block: B:157:0x042b, code lost:
    
        r1 = -680437;
     */
    /* JADX WARN: Code restructure failed: missing block: B:158:0x042e, code lost:
    
        r1 = -1096636;
     */
    /* JADX WARN: Code restructure failed: missing block: B:159:0x0445, code lost:
    
        if (r31 != false) goto L181;
     */
    /* JADX WARN: Code restructure failed: missing block: B:160:0x0447, code lost:
    
        if (r33 == false) goto L180;
     */
    /* JADX WARN: Code restructure failed: missing block: B:161:0x044a, code lost:
    
        r8 = r9;
        r41 = r10;
        r7 = r47;
     */
    /* JADX WARN: Code restructure failed: missing block: B:162:0x04f6, code lost:
    
        if (r34 == 0) goto L203;
     */
    /* JADX WARN: Code restructure failed: missing block: B:163:0x04f8, code lost:
    
        r48.s.setColor((r41 & 16777215) | (-2013265920));
        r49.drawLine(r22, r21 - 2.0f, (r14 + r12) * 0.5f, r13, r48.s);
     */
    /* JADX WARN: Code restructure failed: missing block: B:164:0x0451, code lost:
    
        r1 = new java.lang.StringBuilder();
     */
    /* JADX WARN: Code restructure failed: missing block: B:165:0x0456, code lost:
    
        if (r31 == false) goto L188;
     */
    /* JADX WARN: Code restructure failed: missing block: B:166:0x0458, code lost:
    
        r2 = r15.f30a;
     */
    /* JADX WARN: Code restructure failed: missing block: B:167:0x045a, code lost:
    
        if (r2 == null) goto L188;
     */
    /* JADX WARN: Code restructure failed: missing block: B:169:0x0460, code lost:
    
        if (r2.isEmpty() != false) goto L188;
     */
    /* JADX WARN: Code restructure failed: missing block: B:170:0x0462, code lost:
    
        r1.append(r15.f30a);
     */
    /* JADX WARN: Code restructure failed: missing block: B:171:0x0467, code lost:
    
        if (r33 == false) goto L196;
     */
    /* JADX WARN: Code restructure failed: missing block: B:172:0x0469, code lost:
    
        r7 = r47;
     */
    /* JADX WARN: Code restructure failed: missing block: B:173:0x046d, code lost:
    
        if (r7.f == false) goto L195;
     */
    /* JADX WARN: Code restructure failed: missing block: B:174:0x046f, code lost:
    
        r2 = r15.b - r7.c;
        r4 = r15.c - r7.d;
        r41 = r10;
        r6 = r11;
        r8 = r15.d - r7.e;
        r2 = (int) java.lang.Math.round(java.lang.Math.sqrt((r8 * r8) + ((r4 * r4) + (r2 * r2))));
     */
    /* JADX WARN: Code restructure failed: missing block: B:175:0x0493, code lost:
    
        if (r1.length() <= 0) goto L194;
     */
    /* JADX WARN: Code restructure failed: missing block: B:176:0x0495, code lost:
    
        r1.append(' ');
     */
    /* JADX WARN: Code restructure failed: missing block: B:177:0x049a, code lost:
    
        r1.append('[');
        r1.append(r2);
        r1.append("m]");
     */
    /* JADX WARN: Code restructure failed: missing block: B:179:0x04b5, code lost:
    
        if (r1.length() <= 0) goto L200;
     */
    /* JADX WARN: Code restructure failed: missing block: B:180:0x04b7, code lost:
    
        r1 = r1.toString();
        r2 = r48.j.measureText(r1);
        r3 = ((r14 + r12) * 0.5f) - (r2 * 0.5f);
        r11 = r6 - (5.0f * r42);
        r5 = 4.0f * r42;
        r2 = (r2 + r3) + r5;
        r5 = 3.0f * r42;
        r8 = r49;
        r8.drawRoundRect(new android.graphics.RectF(r3 - r5, r11 - (11.0f * r42), r2, r11 + r5), r5, r5, r48.k);
        r8.drawText(r1, r3, r11, r48.j);
     */
    /* JADX WARN: Code restructure failed: missing block: B:181:0x04f4, code lost:
    
        r8 = r49;
     */
    /* JADX WARN: Code restructure failed: missing block: B:182:0x04a8, code lost:
    
        r41 = r10;
        r6 = r11;
     */
    /* JADX WARN: Code restructure failed: missing block: B:183:0x04ac, code lost:
    
        r41 = r10;
        r6 = r11;
        r7 = r47;
     */
    /* JADX WARN: Code restructure failed: missing block: B:184:0x03df, code lost:
    
        r15 = r7;
        r38 = r8;
        r22 = r45;
     */
    /* JADX WARN: Code restructure failed: missing block: B:185:0x0390, code lost:
    
        r9 = r49;
     */
    /* JADX WARN: Code restructure failed: missing block: B:186:0x0393, code lost:
    
        r9 = r49;
        r21 = r6;
        r37 = r40;
        r10 = r41;
        r47 = r43;
     */
    /* JADX WARN: Code restructure failed: missing block: B:187:0x03a0, code lost:
    
        r9 = r49;
        r21 = r6;
        r37 = r40;
        r10 = r41;
        r47 = r43;
     */
    /* JADX WARN: Code restructure failed: missing block: B:188:0x0279, code lost:
    
        r2 = r36 - r38;
        r3 = java.lang.Math.max(r42 * 4.0f, 0.12f * r2);
        r12 = r42 * 6.0f;
        r2 = java.lang.Math.max(r12, r2 * 0.16f);
        r5 = r38 - (0.8f * r3);
        r3 = (r3 * 0.4f) + r36;
        r11 = r39 - r2;
        r2 = r37 + r2;
     */
    /* JADX WARN: Code restructure failed: missing block: B:189:0x02a7, code lost:
    
        if ((r2 - r11) >= (r42 * 12.0f)) goto L135;
     */
    /* JADX WARN: Code restructure failed: missing block: B:190:0x02a9, code lost:
    
        r11 = (r11 + r2) * 0.5f;
        r14 = r11 - r12;
        r13 = r3;
        r12 = r11 + r12;
     */
    /* JADX WARN: Code restructure failed: missing block: B:191:0x02b2, code lost:
    
        r11 = r5;
     */
    /* JADX WARN: Code restructure failed: missing block: B:192:0x02b4, code lost:
    
        r12 = r2;
        r13 = r3;
        r14 = r11;
     */
    /* JADX WARN: Code restructure failed: missing block: B:193:0x0144, code lost:
    
        r2 = -1096636;
     */
    /* JADX WARN: Code restructure failed: missing block: B:194:0x0147, code lost:
    
        r2 = -15681151;
     */
    /* JADX WARN: Code restructure failed: missing block: B:195:0x0130, code lost:
    
        r34 = r11;
     */
    /* JADX WARN: Code restructure failed: missing block: B:196:0x0122, code lost:
    
        r2 = r2.m;
     */
    /* JADX WARN: Code restructure failed: missing block: B:197:0x0116, code lost:
    
        r2 = r2.l;
     */
    /* JADX WARN: Code restructure failed: missing block: B:198:0x010a, code lost:
    
        r2 = r2.k;
     */
    /* JADX WARN: Code restructure failed: missing block: B:199:0x00ff, code lost:
    
        r1 = r1.j;
     */
    /* JADX WARN: Code restructure failed: missing block: B:200:0x00f5, code lost:
    
        r1 = r1.i;
     */
    /* JADX WARN: Code restructure failed: missing block: B:202:0x00e9, code lost:
    
        if (r48.f17a.h == false) goto L41;
     */
    /* JADX WARN: Code restructure failed: missing block: B:47:0x00db, code lost:
    
        if (r48.f17a.f16a == false) goto L41;
     */
    /* JADX WARN: Code restructure failed: missing block: B:48:0x00de, code lost:
    
        r28 = r1;
        r29 = r2;
     */
    /* JADX WARN: Code restructure failed: missing block: B:49:0x00ec, code lost:
    
        r1 = r48.f17a;
     */
    /* JADX WARN: Code restructure failed: missing block: B:50:0x00ee, code lost:
    
        if (r13 == 0) goto L61;
     */
    /* JADX WARN: Code restructure failed: missing block: B:51:0x00f0, code lost:
    
        r1 = r1.b;
     */
    /* JADX WARN: Code restructure failed: missing block: B:52:0x00f2, code lost:
    
        r30 = r1;
     */
    /* JADX WARN: Code restructure failed: missing block: B:53:0x00f8, code lost:
    
        r1 = r48.f17a;
     */
    /* JADX WARN: Code restructure failed: missing block: B:54:0x00fa, code lost:
    
        if (r13 == 0) goto L65;
     */
    /* JADX WARN: Code restructure failed: missing block: B:55:0x00fc, code lost:
    
        r1 = r1.c;
     */
    /* JADX WARN: Code restructure failed: missing block: B:56:0x0101, code lost:
    
        r2 = r48.f17a;
     */
    /* JADX WARN: Code restructure failed: missing block: B:57:0x0103, code lost:
    
        if (r13 == 0) goto L70;
     */
    /* JADX WARN: Code restructure failed: missing block: B:58:0x0105, code lost:
    
        r2 = r2.d;
     */
    /* JADX WARN: Code restructure failed: missing block: B:59:0x0107, code lost:
    
        r31 = r2;
     */
    /* JADX WARN: Code restructure failed: missing block: B:60:0x010d, code lost:
    
        r2 = r48.f17a;
     */
    /* JADX WARN: Code restructure failed: missing block: B:61:0x010f, code lost:
    
        if (r13 == 0) goto L75;
     */
    /* JADX WARN: Code restructure failed: missing block: B:62:0x0111, code lost:
    
        r2 = r2.e;
     */
    /* JADX WARN: Code restructure failed: missing block: B:63:0x0113, code lost:
    
        r32 = r2;
     */
    /* JADX WARN: Code restructure failed: missing block: B:64:0x0119, code lost:
    
        r2 = r48.f17a;
     */
    /* JADX WARN: Code restructure failed: missing block: B:65:0x011b, code lost:
    
        if (r13 == 0) goto L80;
     */
    /* JADX WARN: Code restructure failed: missing block: B:66:0x011d, code lost:
    
        r2 = r2.f;
     */
    /* JADX WARN: Code restructure failed: missing block: B:67:0x011f, code lost:
    
        r33 = r2;
     */
    /* JADX WARN: Code restructure failed: missing block: B:68:0x0125, code lost:
    
        if (r13 == 0) goto L85;
     */
    /* JADX WARN: Code restructure failed: missing block: B:70:0x012b, code lost:
    
        if (r48.f17a.g == false) goto L85;
     */
    /* JADX WARN: Code restructure failed: missing block: B:71:0x012d, code lost:
    
        r34 = r10;
     */
    /* JADX WARN: Code restructure failed: missing block: B:73:0x0135, code lost:
    
        if (r13 == 0) goto L94;
     */
    /* JADX WARN: Code restructure failed: missing block: B:75:0x013b, code lost:
    
        if (r48.f17a.n == false) goto L93;
     */
    /* JADX WARN: Code restructure failed: missing block: B:77:0x013f, code lost:
    
        if (r14.f == false) goto L93;
     */
    /* JADX WARN: Code restructure failed: missing block: B:78:0x0141, code lost:
    
        r2 = -680437;
     */
    /* JADX WARN: Code restructure failed: missing block: B:79:0x0149, code lost:
    
        r15 = r5.f31a;
        r4 = r11;
        r36 = -3.4028235E38f;
        r37 = -3.4028235E38f;
        r38 = Float.MAX_VALUE;
        r39 = Float.MAX_VALUE;
        r13 = r4;
     */
    /* JADX WARN: Code restructure failed: missing block: B:81:0x015d, code lost:
    
        if (r13 >= 17) goto L245;
     */
    /* JADX WARN: Code restructure failed: missing block: B:82:0x015f, code lost:
    
        r11 = r14.j[r13];
     */
    /* JADX WARN: Code restructure failed: missing block: B:83:0x0163, code lost:
    
        if (r11 == null) goto L116;
     */
    /* JADX WARN: Code restructure failed: missing block: B:85:0x0167, code lost:
    
        if (r11.f29a == false) goto L116;
     */
    /* JADX WARN: Code restructure failed: missing block: B:86:0x0169, code lost:
    
        r41 = r2;
        r40 = r3;
        r42 = r12;
        r43 = r5;
        r44 = r13;
        r45 = r7;
        r7 = r14;
        r46 = r15;
     */
    /* JADX WARN: Code restructure failed: missing block: B:87:0x0190, code lost:
    
        if (a.z.c(r15, r11.b, r11.c, r11.d, r8, r6, r48.t) == false) goto L117;
     */
    /* JADX WARN: Code restructure failed: missing block: B:88:0x0192, code lost:
    
        r48.x[r44] = true;
        r2 = r48.v;
        r5 = r48.t;
        r2[r44] = r5[0];
        r48.w[r44] = r5[1];
        r4 = r4 + 1;
        r2 = r5[0];
     */
    /* JADX WARN: Code restructure failed: missing block: B:89:0x01ac, code lost:
    
        if (r2 >= r39) goto L107;
     */
    /* JADX WARN: Code restructure failed: missing block: B:90:0x01ae, code lost:
    
        r39 = r2;
     */
    /* JADX WARN: Code restructure failed: missing block: B:92:0x01b2, code lost:
    
        if (r2 <= r37) goto L110;
     */
    /* JADX WARN: Code restructure failed: missing block: B:93:0x01b4, code lost:
    
        r37 = r2;
     */
    /* JADX WARN: Code restructure failed: missing block: B:94:0x01b6, code lost:
    
        r3 = r5[1];
     */
    /* JADX WARN: Code restructure failed: missing block: B:95:0x01bb, code lost:
    
        if (r3 >= r38) goto L113;
     */
    /* JADX WARN: Code restructure failed: missing block: B:96:0x01bd, code lost:
    
        r38 = r3;
     */
    /* JADX WARN: Code restructure failed: missing block: B:98:0x01c1, code lost:
    
        if (r3 <= r36) goto L247;
     */
    /* JADX WARN: Code restructure failed: missing block: B:99:0x01c3, code lost:
    
        r36 = r3;
     */
    @Override // android.view.View
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    public final void onDraw(Canvas canvas) {
        Canvas canvas2;
        float f;
        char c;
        int i;
        int i2;
        String str;
        int i3;
        Canvas canvas3 = canvas;
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        int i4 = 1;
        this.z++;
        long nanoTime = System.nanoTime();
        int i5 = 0;
        if (nanoTime - this.y >= 1000000000) {
            this.A = this.z;
            this.z = 0;
            this.y = nanoTime;
        }
        float f2 = getResources().getDisplayMetrics().density;
        float f3 = width;
        float f4 = f3 * 0.5f;
        float f5 = height;
        float f6 = f5 * 0.5f;
        boolean z = this.e && !AbstractC0003d.b();
        if (z && this.f17a.p && this.f17a.q) {
            this.n.setColor(this.d ? -583740519 : -2012169855);
            canvas3.drawCircle(f4, f6, this.f17a.r, this.n);
        }
        z zVar = this.b;
        boolean z2 = z && zVar != null && zVar.b && SystemClock.uptimeMillis() - zVar.l <= 2000;
        int i6 = -1096636;
        if (z2) {
            i = 0;
            i2 = 0;
            int i7 = 0;
            while (i7 < zVar.m.size()) {
                y yVar = (y) zVar.m.get(i7);
                if (yVar.i > 0) {
                    int i8 = (yVar.h || !yVar.g) ? i4 : i5;
                    if (i8 != 0) {
                        i++;
                    } else {
                        i2++;
                    }
                    i7 = r37 + 1;
                    zVar = r7;
                    canvas3 = r8;
                    f5 = r21;
                    f4 = r22;
                    f3 = r38;
                    f2 = r42;
                    i4 = 1;
                    i5 = 0;
                }
                int i9 = i7;
                float f7 = f5;
                float f8 = f4;
                float f9 = f3;
                Canvas canvas4 = canvas3;
                float f10 = f2;
                z zVar2 = zVar;
                i7 = i9 + 1;
                zVar = zVar2;
                canvas3 = canvas4;
                f5 = f7;
                f4 = f8;
                f3 = f9;
                f2 = f10;
                i4 = 1;
                i5 = 0;
            }
            canvas2 = canvas3;
            f = f2;
            c = 2;
        } else {
            canvas2 = canvas3;
            f = f2;
            c = 2;
            i = 0;
            i2 = 0;
        }
        if (this.f17a.v) {
            float f11 = f * 14.0f;
            RectF rectF = new RectF(f11, f11, (245.0f * f) + f11, (56.0f * f) + f11);
            float f12 = 8.0f * f;
            canvas2.drawRoundRect(rectF, f12, f12, this.o);
            canvas2.drawRoundRect(rectF, f12, f12, this.p);
            String str2 = this.f17a.t == 0 ? "HEAD" : this.f17a.t == 1 ? "CHEST" : "NEAR";
            float f13 = (10.0f * f) + f11;
            canvas2.drawText("PB MOBILE  |  " + this.A + " FPS", f13, (17.0f * f) + f11, this.q);
            Object[] objArr = new Object[5];
            objArr[0] = Integer.valueOf(i);
            objArr[1] = Integer.valueOf(i2);
            objArr[c] = this.f17a.p ? "ON" : "OFF";
            objArr[3] = str2;
            objArr[4] = this.f17a.n ? "ON" : "OFF";
            canvas2.drawText(String.format("E:%d  T:%d  AIM:%s (%s)  VIS:%s", objArr), f13, (34.0f * f) + f11, this.r);
            if (AbstractC0003d.b()) {
                str = "TAMPERED";
            } else {
                if (!this.e) {
                    str = "LOCKED (LICENSE)";
                    i3 = -680437;
                    this.r.setColor(i3);
                    canvas2.drawText(str, f13, (49.0f * f) + f11, this.r);
                    this.r.setColor(-2695451);
                }
                str = z2 ? "LIVE" : this.c;
                if (str.length() > 30) {
                    str = str.substring(0, 30);
                }
                i6 = z2 ? -13315175 : -6511697;
            }
            i3 = i6;
            this.r.setColor(i3);
            canvas2.drawText(str, f13, (49.0f * f) + f11, this.r);
            this.r.setColor(-2695451);
        }
    }
}

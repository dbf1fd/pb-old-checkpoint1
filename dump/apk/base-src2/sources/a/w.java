package a;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/* loaded from: classes.dex */
public final class w {

    /* renamed from: a, reason: collision with root package name */
    public final Context f28a;
    public final C0008i b;
    public final View c;
    public final B d;
    public final C0006g e;
    public final Runnable f;
    public final Runnable g;
    public final TextView h;
    public final FrameLayout i;
    public LinearLayout j;
    public LinearLayout k;
    public LinearLayout l;
    public LinearLayout m;
    public final LinearLayout n;
    public final View o;
    public boolean p;
    public TextView s;
    public TextView t;
    public TextView u;
    public TextView v;
    public TextView w;
    public final TextView x;
    public TextView y;
    public TextView z;
    public final TextView[] q = new TextView[4];
    public final View[] r = new View[4];
    public int A = 0;

    public w(Context context, FrameLayout frameLayout, C0008i c0008i, C0009j c0009j, B b, C0006g c0006g, E e, E e2) {
        this.p = false;
        this.f28a = context;
        this.b = c0008i;
        this.c = c0009j;
        this.d = b;
        this.e = c0006g;
        this.f = e;
        this.g = e2;
        TextView textView = new TextView(context);
        textView.setText("PB");
        textView.setTextColor(-15681151);
        textView.setTextSize(2, 11.0f);
        Typeface typeface = Typeface.DEFAULT_BOLD;
        textView.setTypeface(typeface);
        textView.setGravity(17);
        textView.setPadding(j(11), j(6), j(11), j(6));
        textView.setBackground(o(-267842544, -15681151, 1, 16));
        textView.setElevation(j(8));
        final float[] fArr = new float[4];
        final boolean[] zArr = new boolean[1];
        textView.setOnTouchListener(new View.OnTouchListener() { // from class: a.k
            @Override // android.view.View.OnTouchListener
            public final boolean onTouch(View view, MotionEvent motionEvent) {
                w wVar = w.this;
                wVar.getClass();
                int actionMasked = motionEvent.getActionMasked();
                float[] fArr2 = fArr;
                boolean[] zArr2 = zArr;
                if (actionMasked == 0) {
                    fArr2[0] = motionEvent.getRawX();
                    fArr2[1] = motionEvent.getRawY();
                    fArr2[2] = view.getTranslationX();
                    fArr2[3] = view.getTranslationY();
                    zArr2[0] = false;
                } else if (actionMasked != 1) {
                    if (actionMasked != 2) {
                        return false;
                    }
                    float rawX = motionEvent.getRawX() - fArr2[0];
                    float rawY = motionEvent.getRawY() - fArr2[1];
                    if (Math.hypot(rawX, rawY) > wVar.j(6)) {
                        zArr2[0] = true;
                        view.setTranslationX(fArr2[2] + rawX);
                        view.setTranslationY(fArr2[3] + rawY);
                    }
                } else if (!zArr2[0]) {
                    wVar.q();
                }
                return true;
            }
        });
        this.h = textView;
        FrameLayout frameLayout2 = new FrameLayout(context);
        frameLayout2.setClickable(true);
        frameLayout2.setFocusable(true);
        frameLayout2.setBackground(o(-267842544, -15681151, 1, 12));
        frameLayout2.setElevation(j(14));
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setBackgroundColor(-15920616);
        linearLayout2.setPadding(j(12), j(8), j(10), j(8));
        View view = new View(context);
        view.setBackground(o(-15681151, 0, 0, 4));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(j(8), j(8));
        layoutParams.rightMargin = j(8);
        linearLayout2.addView(view, layoutParams);
        TextView textView2 = new TextView(context);
        textView2.setText("SHOOTINGPOINT MOBILE");
        textView2.setTextColor(-788743);
        textView2.setTextSize(2, 12.0f);
        textView2.setTypeface(typeface);
        linearLayout2.addView(textView2);
        TextView textView3 = new TextView(context);
        textView3.setText("v2.3");
        textView3.setTextColor(-15681151);
        textView3.setTextSize(2, 10.0f);
        textView3.setTypeface(typeface);
        textView3.setPadding(j(6), j(2), j(6), j(2));
        textView3.setBackground(o(-16363973, -15681151, 1, 6));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams2.leftMargin = j(8);
        linearLayout2.addView(textView3, layoutParams2);
        TextView textView4 = new TextView(context);
        this.x = textView4;
        textView4.setText("! UPDATE");
        this.x.setTextColor(-680437);
        this.x.setTextSize(2, 10.0f);
        this.x.setTypeface(typeface);
        this.x.setPadding(j(6), j(2), j(6), j(2));
        this.x.setBackground(o(-13426176, -680437, 1, 6));
        this.x.setVisibility(8);
        this.x.setOnClickListener(new l(this, 0));
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-2, -2);
        layoutParams3.leftMargin = j(6);
        linearLayout2.addView(this.x, layoutParams3);
        linearLayout2.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1.0f));
        TextView textView5 = new TextView(context);
        textView5.setText("X");
        textView5.setTextColor(-7035976);
        textView5.setTextSize(2, 12.0f);
        textView5.setTypeface(typeface);
        textView5.setGravity(17);
        int i = 3;
        textView5.setPadding(j(9), j(3), j(9), j(3));
        textView5.setBackground(o(-15261653, -14800581, 1, 6));
        textView5.setOnClickListener(new l(this, 1));
        linearLayout2.addView(textView5);
        int i2 = -1;
        linearLayout.addView(linearLayout2, new LinearLayout.LayoutParams(-1, -2));
        View view2 = new View(context);
        view2.setBackgroundColor(-14800581);
        linearLayout.addView(view2, new LinearLayout.LayoutParams(-1, j(1)));
        LinearLayout linearLayout3 = new LinearLayout(context);
        linearLayout3.setOrientation(0);
        LinearLayout linearLayout4 = new LinearLayout(context);
        linearLayout4.setOrientation(1);
        linearLayout4.setBackgroundColor(-15920616);
        linearLayout4.setPadding(j(6), j(8), j(6), j(8));
        String[] strArr = {"ESP", "AIMBOT", "LICENSE", "SYSTEM"};
        final int i3 = 0;
        while (i3 < 4) {
            LinearLayout linearLayout5 = new LinearLayout(context);
            linearLayout5.setOrientation(0);
            linearLayout5.setGravity(16);
            LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(i2, j(34));
            layoutParams4.bottomMargin = j(5);
            View view3 = new View(context);
            view3.setBackgroundColor(-15681151);
            LinearLayout.LayoutParams layoutParams5 = new LinearLayout.LayoutParams(j(i), j(20));
            layoutParams5.rightMargin = j(6);
            linearLayout5.addView(view3, layoutParams5);
            TextView textView6 = new TextView(context);
            textView6.setText(strArr[i3]);
            textView6.setTextSize(2, 11.0f);
            textView6.setTypeface(Typeface.DEFAULT_BOLD);
            textView6.setPadding(j(8), j(6), j(8), j(6));
            linearLayout5.addView(textView6, new LinearLayout.LayoutParams(0, -2, 1.0f));
            linearLayout5.setOnClickListener(new View.OnClickListener() { // from class: a.m
                @Override // android.view.View.OnClickListener
                public final void onClick(View view4) {
                    w.this.p(i3);
                }
            });
            this.q[i3] = textView6;
            this.r[i3] = view3;
            linearLayout4.addView(linearLayout5, layoutParams4);
            i3++;
            strArr = strArr;
            i2 = -1;
            i = 3;
        }
        this.n = linearLayout4;
        linearLayout3.addView(linearLayout4, new LinearLayout.LayoutParams(j(96), -1));
        View view4 = new View(context);
        view4.setBackgroundColor(-14800581);
        this.o = view4;
        linearLayout3.addView(view4, new LinearLayout.LayoutParams(j(1), -1));
        ScrollView scrollView = new ScrollView(context);
        scrollView.setPadding(j(10), j(8), j(10), j(8));
        FrameLayout frameLayout3 = new FrameLayout(context);
        this.j = g();
        this.k = f();
        this.l = h();
        this.m = i();
        frameLayout3.addView(this.j);
        frameLayout3.addView(this.k);
        frameLayout3.addView(this.l);
        frameLayout3.addView(this.m);
        scrollView.addView(frameLayout3);
        linearLayout3.addView(scrollView, new LinearLayout.LayoutParams(0, -1, 1.0f));
        linearLayout.addView(linearLayout3, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        frameLayout2.addView(linearLayout, new FrameLayout.LayoutParams(-1, -1));
        B b2 = this.d;
        boolean z = b2 == null || b2.g();
        this.n.setVisibility(z ? 0 : 8);
        this.o.setVisibility(z ? 0 : 8);
        p(z ? 0 : 2);
        m();
        this.i = frameLayout2;
        boolean z2 = (b == null || b.g()) ? false : true;
        this.p = !z2;
        this.b.w = z2;
        frameLayout2.setVisibility(z2 ? 0 : 8);
        DisplayMetrics displayMetrics = context.getResources().getDisplayMetrics();
        int max = Math.max(j(340), displayMetrics.widthPixels - j(32));
        int max2 = Math.max(j(220), displayMetrics.heightPixels - j(28));
        int min = Math.min(j(460), max);
        int min2 = Math.min(j(285), max2);
        FrameLayout.LayoutParams layoutParams6 = new FrameLayout.LayoutParams(-2, -2);
        layoutParams6.gravity = 8388661;
        layoutParams6.topMargin = j(12);
        layoutParams6.rightMargin = j(14);
        FrameLayout.LayoutParams layoutParams7 = new FrameLayout.LayoutParams(min, min2);
        layoutParams7.gravity = 17;
        frameLayout.addView(frameLayout2, layoutParams7);
        frameLayout.addView(this.h, layoutParams6);
    }

    public static void a(w wVar) {
        B b;
        C0006g c0006g = wVar.e;
        if (c0006g == null || (b = wVar.d) == null) {
            return;
        }
        String str = b.i;
        String str2 = wVar.d.b;
        o oVar = new o(wVar, 8);
        if (c0006g.e || !c0006g.d) {
            return;
        }
        c0006g.e = true;
        c0006g.f = "DOWNLOADING...";
        c0006g.d(oVar);
        new Thread(new RunnableC0004e(c0006g, str, str2, oVar, 0), "pb-upd-dl").start();
    }

    public final void b(LinearLayout linearLayout, String str, final String[] strArr, int i, final n nVar) {
        Context context = this.f28a;
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setBackground(o(-15261653, 0, 0, 6));
        linearLayout2.setPadding(j(8), j(6), j(8), j(6));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = j(3);
        linearLayout2.setLayoutParams(layoutParams);
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextColor(-788743);
        textView.setTextSize(2, 11.0f);
        linearLayout2.addView(textView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        final int[] iArr = {Math.max(0, Math.min(strArr.length - 1, i))};
        final TextView textView2 = new TextView(context);
        textView2.setText(strArr[iArr[0]]);
        textView2.setTextColor(-15681151);
        textView2.setTextSize(2, 10.0f);
        textView2.setTypeface(Typeface.DEFAULT_BOLD);
        textView2.setPadding(j(9), j(3), j(9), j(3));
        textView2.setBackground(o(-16363973, -15681151, 1, 5));
        textView2.setOnClickListener(new View.OnClickListener() { // from class: a.r
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                w wVar = w.this;
                wVar.getClass();
                int[] iArr2 = iArr;
                int i2 = iArr2[0] + 1;
                String[] strArr2 = strArr;
                int length = i2 % strArr2.length;
                iArr2[0] = length;
                textView2.setText(strArr2[length]);
                ((n) nVar).a(iArr2[0]);
                wVar.b.a(wVar.f28a);
                wVar.c.invalidate();
            }
        });
        linearLayout2.addView(textView2);
        linearLayout.addView(linearLayout2);
    }

    public final TextView c(LinearLayout linearLayout, String str, String str2) {
        Context context = this.f28a;
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setBackground(o(-15261653, 0, 0, 6));
        linearLayout2.setPadding(j(8), j(5), j(8), j(5));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = j(3);
        linearLayout2.setLayoutParams(layoutParams);
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextColor(-7035976);
        textView.setTextSize(2, 11.0f);
        linearLayout2.addView(textView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView textView2 = new TextView(context);
        textView2.setText(str2);
        textView2.setTextColor(-788743);
        textView2.setTextSize(2, 11.0f);
        textView2.setTypeface(Typeface.DEFAULT_BOLD);
        linearLayout2.addView(textView2);
        linearLayout.addView(linearLayout2);
        return textView2;
    }

    public final void d(LinearLayout linearLayout, String str, int i, int i2, int i3, n nVar) {
        Context context = this.f28a;
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(1);
        linearLayout2.setBackground(o(-15261653, 0, 0, 6));
        linearLayout2.setPadding(j(8), j(4), j(8), j(6));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = j(3);
        linearLayout2.setLayoutParams(layoutParams);
        LinearLayout linearLayout3 = new LinearLayout(context);
        linearLayout3.setOrientation(0);
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextColor(-788743);
        textView.setTextSize(2, 11.0f);
        linearLayout3.addView(textView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView textView2 = new TextView(context);
        textView2.setText(String.valueOf(i3));
        textView2.setTextColor(-15681151);
        textView2.setTextSize(2, 11.0f);
        textView2.setTypeface(Typeface.DEFAULT_BOLD);
        linearLayout3.addView(textView2);
        linearLayout2.addView(linearLayout3);
        SeekBar seekBar = new SeekBar(context);
        int i4 = i2 - i;
        seekBar.setMax(i4);
        seekBar.setProgress(Math.max(0, Math.min(i4, i3 - i)));
        seekBar.setOnSeekBarChangeListener(new s(this, i, textView2, nVar));
        linearLayout2.addView(seekBar);
        linearLayout.addView(linearLayout2);
    }

    public final void e(LinearLayout linearLayout, String str, boolean z, final n nVar) {
        Context context = this.f28a;
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setBackground(o(-15261653, 0, 0, 6));
        linearLayout2.setPadding(j(8), j(6), j(8), j(6));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = j(3);
        linearLayout2.setLayoutParams(layoutParams);
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextColor(-788743);
        textView.setTextSize(2, 11.0f);
        linearLayout2.addView(textView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        final v vVar = new v(context, z);
        View.OnClickListener onClickListener = new View.OnClickListener() { // from class: a.q
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                w wVar = w.this;
                v vVar2 = vVar;
                t tVar = nVar;
                wVar.getClass();
                boolean z2 = !vVar2.f27a;
                vVar2.f27a = z2;
                vVar2.invalidate();
                n nVar2 = (n) tVar;
                switch (nVar2.f21a) {
                    case 0:
                        ((w) nVar2.b).b.p = z2;
                        break;
                    case 1:
                        ((w) nVar2.b).b.o = z2;
                        break;
                    case 2:
                        ((w) nVar2.b).b.q = z2;
                        break;
                    case 3:
                    case 4:
                    case 5:
                    case 6:
                    default:
                        ((w) nVar2.b).b.j = z2;
                        break;
                    case 7:
                        ((w) nVar2.b).b.f16a = z2;
                        break;
                    case 8:
                        ((w) nVar2.b).b.k = z2;
                        break;
                    case 9:
                        ((w) nVar2.b).b.l = z2;
                        break;
                    case 10:
                        ((w) nVar2.b).b.m = z2;
                        break;
                    case 11:
                        ((w) nVar2.b).b.v = z2;
                        break;
                    case 12:
                        ((w) nVar2.b).b.n = z2;
                        break;
                    case 13:
                        ((w) nVar2.b).b.b = z2;
                        break;
                    case 14:
                        ((w) nVar2.b).b.c = z2;
                        break;
                    case 15:
                        ((w) nVar2.b).b.d = z2;
                        break;
                    case 16:
                        ((w) nVar2.b).b.e = z2;
                        break;
                    case 17:
                        ((w) nVar2.b).b.f = z2;
                        break;
                    case 18:
                        ((w) nVar2.b).b.g = z2;
                        break;
                    case 19:
                        ((w) nVar2.b).b.h = z2;
                        break;
                    case 20:
                        ((w) nVar2.b).b.i = z2;
                        break;
                }
                wVar.b.a(wVar.f28a);
                wVar.c.invalidate();
            }
        };
        linearLayout2.setOnClickListener(onClickListener);
        vVar.setOnClickListener(onClickListener);
        linearLayout2.addView(vVar);
        linearLayout.addView(linearLayout2);
    }

    public final LinearLayout f() {
        LinearLayout linearLayout = new LinearLayout(this.f28a);
        linearLayout.setOrientation(1);
        LinearLayout l = l("AIMBOT (TOUCH)");
        e(l, "Enable Aimbot", this.b.p, new n(this, 0));
        e(l, "Visible Check Only", this.b.o, new n(this, 1));
        e(l, "Show FOV Circle", this.b.q, new n(this, 2));
        b(l, "Target Bone", new String[]{"Head", "Chest", "Nearest"}, this.b.t, new n(this, 3));
        b(l, "Aim Mode", new String[]{"Always", "While Firing"}, this.b.u, new n(this, 4));
        d(l, "FOV Radius (px)", 40, 420, (int) this.b.r, new n(this, 5));
        d(l, "Smoothness (x0.1)", 10, 120, Math.round(this.b.s * 10.0f), new n(this, 6));
        linearLayout.addView(l);
        return linearLayout;
    }

    public final LinearLayout g() {
        LinearLayout linearLayout = new LinearLayout(this.f28a);
        linearLayout.setOrientation(1);
        LinearLayout linearLayout2 = new LinearLayout(this.f28a);
        linearLayout2.setOrientation(0);
        LinearLayout l = l("ENEMY ESP");
        e(l, "Master", this.b.f16a, new n(this, 7));
        e(l, "Box", this.b.b, new n(this, 13));
        e(l, "Skeleton", this.b.c, new n(this, 14));
        e(l, "Name", this.b.d, new n(this, 15));
        e(l, "Health", this.b.e, new n(this, 16));
        e(l, "Distance", this.b.f, new n(this, 17));
        e(l, "Snapline", this.b.g, new n(this, 18));
        LinearLayout l2 = l("TEAM ESP");
        e(l2, "Master", this.b.h, new n(this, 19));
        e(l2, "Box", this.b.i, new n(this, 20));
        e(l2, "Skeleton", this.b.j, new n(this, 21));
        e(l2, "Name", this.b.k, new n(this, 8));
        e(l2, "Health", this.b.l, new n(this, 9));
        e(l2, "Distance", this.b.m, new n(this, 10));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams.rightMargin = j(6);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2, 1.0f);
        linearLayout2.addView(l, layoutParams);
        linearLayout2.addView(l2, layoutParams2);
        linearLayout.addView(linearLayout2);
        LinearLayout l3 = l("HUD & VISIBILITY");
        e(l3, "Show HUD Card", this.b.v, new n(this, 11));
        e(l3, "Visibility Check (ESP & Aim)", this.b.n, new n(this, 12));
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams3.topMargin = j(6);
        linearLayout.addView(l3, layoutParams3);
        return linearLayout;
    }

    public final LinearLayout h() {
        Context context = this.f28a;
        LinearLayout linearLayout = new LinearLayout(context);
        final int i = 1;
        linearLayout.setOrientation(1);
        LinearLayout l = l("LICENSE ACTIVATION");
        this.t = c(l, "Status", "UNLICENSED");
        this.u = c(l, "Plan", "-");
        this.v = c(l, "Key", "-");
        this.w = c(l, "Remaining", "-");
        final EditText editText = new EditText(context);
        editText.setHint("LIC-XXXX-XXXX-XXXX-XXXX");
        editText.setHintTextColor(-7035976);
        editText.setTextColor(-788743);
        editText.setTextSize(2, 11.0f);
        editText.setSingleLine(true);
        editText.setInputType(524289);
        editText.setBackground(o(-15261653, -14800581, 1, 6));
        editText.setPadding(j(10), j(7), j(10), j(7));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = j(4);
        layoutParams.bottomMargin = j(6);
        l.addView(editText, layoutParams);
        LinearLayout linearLayout2 = new LinearLayout(context);
        final int i2 = 0;
        linearLayout2.setOrientation(0);
        TextView k = k("ACTIVATE", true, new Runnable(this) { // from class: a.p
            public final /* synthetic */ w b;

            {
                this.b = this;
            }

            @Override // java.lang.Runnable
            public final void run() {
                switch (i2) {
                    case 0:
                        w wVar = this.b;
                        EditText editText2 = editText;
                        B b = wVar.d;
                        if (b != null) {
                            String obj = editText2.getText().toString();
                            o oVar = new o(wVar, 10);
                            String trim = obj != null ? obj.trim() : "";
                            if (B.h(trim)) {
                                b.g = true;
                                b.h = "CHECKING";
                                b.i(null);
                                new Thread(new A(b, trim, oVar, 1), "pb-lic-act").start();
                            } else {
                                b.f = false;
                                b.h = "INVALID KEY FORMAT";
                                b.i(oVar);
                            }
                            wVar.m();
                            break;
                        }
                        break;
                    default:
                        w wVar2 = this.b;
                        EditText editText3 = editText;
                        wVar2.getClass();
                        editText3.setText("");
                        B b2 = wVar2.d;
                        if (b2 != null) {
                            b2.f = false;
                            b2.i = "";
                            b2.j = "-";
                            b2.k = 0L;
                            b2.h = "UNLICENSED";
                            b2.f1a.getSharedPreferences(AbstractC0003d.c(new byte[]{23, -13, -3, -84, -126, -96, 125, 91, 59, 36, -20, -117}, 100), 0).edit().clear().apply();
                            b2.i(null);
                            wVar2.m();
                            break;
                        }
                        break;
                }
            }
        });
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams2.rightMargin = j(6);
        linearLayout2.addView(k, layoutParams2);
        linearLayout2.addView(k("CLEAR", false, new Runnable(this) { // from class: a.p
            public final /* synthetic */ w b;

            {
                this.b = this;
            }

            @Override // java.lang.Runnable
            public final void run() {
                switch (i) {
                    case 0:
                        w wVar = this.b;
                        EditText editText2 = editText;
                        B b = wVar.d;
                        if (b != null) {
                            String obj = editText2.getText().toString();
                            o oVar = new o(wVar, 10);
                            String trim = obj != null ? obj.trim() : "";
                            if (B.h(trim)) {
                                b.g = true;
                                b.h = "CHECKING";
                                b.i(null);
                                new Thread(new A(b, trim, oVar, 1), "pb-lic-act").start();
                            } else {
                                b.f = false;
                                b.h = "INVALID KEY FORMAT";
                                b.i(oVar);
                            }
                            wVar.m();
                            break;
                        }
                        break;
                    default:
                        w wVar2 = this.b;
                        EditText editText3 = editText;
                        wVar2.getClass();
                        editText3.setText("");
                        B b2 = wVar2.d;
                        if (b2 != null) {
                            b2.f = false;
                            b2.i = "";
                            b2.j = "-";
                            b2.k = 0L;
                            b2.h = "UNLICENSED";
                            b2.f1a.getSharedPreferences(AbstractC0003d.c(new byte[]{23, -13, -3, -84, -126, -96, 125, 91, 59, 36, -20, -117}, 100), 0).edit().clear().apply();
                            b2.i(null);
                            wVar2.m();
                            break;
                        }
                        break;
                }
            }
        }), new LinearLayout.LayoutParams(0, -2, 1.0f));
        l.addView(linearLayout2);
        linearLayout.addView(l);
        LinearLayout l2 = l("APP UPDATE");
        C0006g c0006g = this.e;
        c(l2, "Version", "v" + (c0006g != null ? c0006g.b : "2.3.0"));
        this.y = c(l2, "Status", "IDLE");
        LinearLayout linearLayout3 = new LinearLayout(context);
        linearLayout3.setOrientation(0);
        TextView k2 = k("CHECK UPDATE", false, new o(this, 2));
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams3.rightMargin = j(6);
        linearLayout3.addView(k2, layoutParams3);
        TextView k3 = k("INSTALL UPDATE", true, new o(this, 3));
        this.z = k3;
        k3.setVisibility(8);
        linearLayout3.addView(this.z, new LinearLayout.LayoutParams(0, -2, 1.0f));
        l2.addView(linearLayout3);
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams4.topMargin = j(6);
        linearLayout.addView(l2, layoutParams4);
        n();
        return linearLayout;
    }

    public final LinearLayout i() {
        Context context = this.f28a;
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        LinearLayout l = l("SYSTEM & CDP");
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setBackground(o(-15261653, 0, 0, 6));
        linearLayout2.setPadding(j(10), j(8), j(10), j(8));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.bottomMargin = j(6);
        TextView textView = new TextView(context);
        textView.setText("CDP Status");
        textView.setTextColor(-7035976);
        textView.setTextSize(2, 11.0f);
        linearLayout2.addView(textView, new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView textView2 = new TextView(context);
        this.s = textView2;
        textView2.setText("Connecting CDP...");
        this.s.setTextColor(-15681151);
        this.s.setTextSize(2, 11.0f);
        this.s.setTypeface(Typeface.DEFAULT_BOLD);
        linearLayout2.addView(this.s);
        l.addView(linearLayout2, layoutParams);
        LinearLayout linearLayout3 = new LinearLayout(context);
        linearLayout3.setOrientation(0);
        TextView k = k("Reconnect CDP", true, new o(this, 4));
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams2.rightMargin = j(6);
        linearLayout3.addView(k, layoutParams2);
        linearLayout3.addView(k("Reset Defaults", false, new o(this, 5)), new LinearLayout.LayoutParams(0, -2, 1.0f));
        l.addView(linearLayout3);
        linearLayout.addView(l);
        LinearLayout l2 = l("APP UPDATE");
        C0006g c0006g = this.e;
        c(l2, "Version", "v" + (c0006g != null ? c0006g.b : "2.3.0"));
        this.y = c(l2, "Status", "IDLE");
        LinearLayout linearLayout4 = new LinearLayout(context);
        linearLayout4.setOrientation(0);
        TextView k2 = k("CHECK UPDATE", false, new o(this, 6));
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams3.rightMargin = j(6);
        linearLayout4.addView(k2, layoutParams3);
        TextView k3 = k("INSTALL UPDATE", true, new o(this, 7));
        this.z = k3;
        k3.setVisibility(8);
        linearLayout4.addView(this.z, new LinearLayout.LayoutParams(0, -2, 1.0f));
        l2.addView(linearLayout4);
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams4.topMargin = j(6);
        linearLayout.addView(l2, layoutParams4);
        n();
        return linearLayout;
    }

    public final int j(int i) {
        return Math.round(TypedValue.applyDimension(1, i, this.f28a.getResources().getDisplayMetrics()));
    }

    public final TextView k(String str, boolean z, Runnable runnable) {
        TextView textView = new TextView(this.f28a);
        textView.setText(str);
        textView.setTextColor(z ? -15681151 : -788743);
        int i = 2;
        textView.setTextSize(2, 11.0f);
        textView.setTypeface(Typeface.DEFAULT_BOLD);
        textView.setGravity(17);
        textView.setPadding(j(10), j(9), j(10), j(9));
        textView.setBackground(o(z ? -16363973 : -15261653, z ? -15681151 : -14800581, 1, 7));
        textView.setOnClickListener(new l(runnable, i));
        return textView;
    }

    public final LinearLayout l(String str) {
        Context context = this.f28a;
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        linearLayout.setBackground(o(-15525342, -14800581, 1, 8));
        linearLayout.setPadding(j(8), j(6), j(8), j(6));
        TextView textView = new TextView(context);
        textView.setText(str);
        textView.setTextColor(-15681151);
        textView.setTextSize(2, 10.0f);
        textView.setTypeface(Typeface.DEFAULT_BOLD);
        textView.setPadding(j(2), 0, 0, j(4));
        linearLayout.addView(textView);
        return linearLayout;
    }

    public final void m() {
        if (this.d == null) {
            return;
        }
        o oVar = new o(this, 0);
        TextView textView = this.t;
        if (textView != null) {
            textView.post(oVar);
        }
    }

    public final void n() {
        if (this.e == null) {
            return;
        }
        o oVar = new o(this, 1);
        TextView textView = this.y;
        if (textView == null && (textView = this.x) == null) {
            return;
        }
        textView.post(oVar);
    }

    public final GradientDrawable o(int i, int i2, int i3, int i4) {
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i);
        gradientDrawable.setCornerRadius(j(i4));
        if (i3 > 0) {
            gradientDrawable.setStroke(j(i3), i2);
        }
        return gradientDrawable;
    }

    public final void p(int i) {
        B b = this.d;
        if (b != null && !b.g()) {
            i = 2;
        }
        this.A = i;
        this.j.setVisibility(i == 0 ? 0 : 8);
        this.k.setVisibility(i == 1 ? 0 : 8);
        this.l.setVisibility(i == 2 ? 0 : 8);
        this.m.setVisibility(i == 3 ? 0 : 8);
        int i2 = 0;
        while (true) {
            if (i2 >= 4) {
                return;
            }
            boolean z = i2 == i;
            this.r[i2].setVisibility(z ? 0 : 4);
            TextView[] textViewArr = this.q;
            textViewArr[i2].setTextColor(z ? -15681151 : -7035976);
            textViewArr[i2].setBackground(z ? o(-15525342, -14800581, 1, 6) : null);
            i2++;
        }
    }

    public final void q() {
        FrameLayout frameLayout;
        int i;
        this.b.w = !r0.w;
        if (this.b.w) {
            Runnable runnable = this.g;
            if (runnable != null) {
                runnable.run();
            }
            B b = this.d;
            if (b != null && !b.g()) {
                p(2);
            }
            m();
            this.i.bringToFront();
            this.h.bringToFront();
            frameLayout = this.i;
            i = 0;
        } else {
            frameLayout = this.i;
            i = 8;
        }
        frameLayout.setVisibility(i);
        this.c.invalidate();
    }
}

package a;

import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/* loaded from: classes.dex */
public final /* synthetic */ class o implements Runnable {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f22a;
    public final /* synthetic */ w b;

    public /* synthetic */ o(w wVar, int i) {
        this.f22a = i;
        this.b = wVar;
    }

    @Override // java.lang.Runnable
    public final void run() {
        StringBuilder sb;
        String str;
        B b;
        B b2;
        int i = 9;
        switch (this.f22a) {
            case 0:
                w wVar = this.b;
                boolean g = wVar.d.g();
                LinearLayout linearLayout = wVar.n;
                if (linearLayout != null) {
                    linearLayout.setVisibility(g ? 0 : 8);
                }
                View view = wVar.o;
                if (view != null) {
                    view.setVisibility(g ? 0 : 8);
                }
                if (!g) {
                    wVar.p(2);
                } else if (!wVar.p) {
                    wVar.p(0);
                }
                wVar.p = g;
                TextView textView = wVar.t;
                if (textView != null) {
                    B b3 = wVar.d;
                    b3.getClass();
                    textView.setText(AbstractC0003d.b() ? "TAMPERED" : b3.g ? "CHECKING" : b3.g() ? "ACTIVE" : b3.h);
                    wVar.t.setTextColor(g ? -15681151 : -680437);
                }
                TextView textView2 = wVar.u;
                String str2 = "-";
                if (textView2 != null) {
                    B b4 = wVar.d;
                    textView2.setText((b4.j == null || b4.j.isEmpty()) ? "-" : b4.j.toUpperCase(Locale.US));
                }
                TextView textView3 = wVar.v;
                if (textView3 != null) {
                    String str3 = wVar.d.i;
                    if (str3 == null || str3.isEmpty()) {
                        str = "-";
                    } else if (str3.length() <= 10) {
                        str = "LIC-****";
                    } else {
                        str = str3.substring(0, 8) + "..." + str3.substring(str3.length() - 4);
                    }
                    textView3.setText(str);
                }
                TextView textView4 = wVar.w;
                if (textView4 != null) {
                    B b5 = wVar.d;
                    if (b5.g()) {
                        long currentTimeMillis = b5.k - (System.currentTimeMillis() / 1000);
                        if (currentTimeMillis <= 0) {
                            str2 = "0m";
                        } else {
                            long j = currentTimeMillis / 86400;
                            long j2 = (currentTimeMillis % 86400) / 3600;
                            long j3 = (currentTimeMillis % 3600) / 60;
                            if (j > 0) {
                                str2 = j + "d " + j2 + "h";
                            } else {
                                if (j2 > 0) {
                                    sb = new StringBuilder();
                                    sb.append(j2);
                                    sb.append("h ");
                                } else {
                                    j3 = Math.max(1L, j3);
                                    sb = new StringBuilder();
                                }
                                sb.append(j3);
                                sb.append("m");
                                str2 = sb.toString();
                            }
                        }
                    }
                    textView4.setText(str2);
                }
                wVar.c.invalidate();
                break;
            case 1:
                w wVar2 = this.b;
                boolean z = wVar2.e.d;
                TextView textView5 = wVar2.y;
                if (textView5 != null) {
                    textView5.setText(wVar2.e.f);
                    wVar2.y.setTextColor(z ? -15681151 : -7035976);
                }
                TextView textView6 = wVar2.z;
                if (textView6 != null) {
                    textView6.setVisibility(z ? 0 : 8);
                }
                TextView textView7 = wVar2.x;
                if (textView7 != null) {
                    if (!z) {
                        textView7.setVisibility(8);
                        break;
                    } else {
                        textView7.setText("! UPDATE v" + wVar2.e.g);
                        wVar2.x.setVisibility(0);
                        break;
                    }
                }
                break;
            case 2:
                w wVar3 = this.b;
                C0006g c0006g = wVar3.e;
                if (c0006g != null && (b = wVar3.d) != null) {
                    c0006g.a(b.i, wVar3.d.b, new o(wVar3, i));
                    break;
                }
                break;
            case 3:
                w.a(this.b);
                break;
            case 4:
                Runnable runnable = this.b.f;
                if (runnable != null) {
                    runnable.run();
                    break;
                }
                break;
            case 5:
                w wVar4 = this.b;
                C0008i c0008i = wVar4.b;
                c0008i.f16a = true;
                c0008i.b = true;
                c0008i.c = true;
                c0008i.d = true;
                c0008i.e = true;
                c0008i.f = true;
                c0008i.g = false;
                c0008i.h = false;
                c0008i.i = true;
                c0008i.j = false;
                c0008i.k = true;
                c0008i.l = true;
                c0008i.m = false;
                c0008i.n = true;
                c0008i.o = true;
                c0008i.p = true;
                c0008i.q = true;
                c0008i.r = 180.0f;
                c0008i.s = 4.5f;
                c0008i.t = 0;
                c0008i.u = 0;
                c0008i.v = true;
                wVar4.b.a(wVar4.f28a);
                if (wVar4.j.getParent() instanceof FrameLayout) {
                    FrameLayout frameLayout = (FrameLayout) wVar4.j.getParent();
                    frameLayout.removeAllViews();
                    wVar4.j = wVar4.g();
                    wVar4.k = wVar4.f();
                    wVar4.l = wVar4.h();
                    wVar4.m = wVar4.i();
                    frameLayout.addView(wVar4.j);
                    frameLayout.addView(wVar4.k);
                    frameLayout.addView(wVar4.l);
                    frameLayout.addView(wVar4.m);
                    wVar4.p(wVar4.A);
                    wVar4.m();
                }
                wVar4.c.invalidate();
                break;
            case 6:
                w wVar5 = this.b;
                C0006g c0006g2 = wVar5.e;
                if (c0006g2 != null && (b2 = wVar5.d) != null) {
                    c0006g2.a(b2.i, wVar5.d.b, new o(wVar5, i));
                    break;
                }
                break;
            case 7:
                w.a(this.b);
                break;
            case 8:
                this.b.n();
                break;
            case 9:
                this.b.n();
                break;
            default:
                this.b.m();
                break;
        }
    }
}

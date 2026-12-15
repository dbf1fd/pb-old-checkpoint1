package a;

import android.content.Intent;
import android.net.Uri;
import android.widget.TextView;
import xyz.shootingpoint.mobile.MainActivity;

/* renamed from: a.f, reason: case insensitive filesystem */
/* loaded from: classes.dex */
public final /* synthetic */ class RunnableC0005f implements Runnable {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f13a;
    public final /* synthetic */ Object b;
    public final /* synthetic */ Object c;

    public /* synthetic */ RunnableC0005f(Object obj, Object obj2, int i) {
        this.f13a = i;
        this.b = obj;
        this.c = obj2;
    }

    @Override // java.lang.Runnable
    public final void run() {
        switch (this.f13a) {
            case 0:
                C0006g c0006g = (C0006g) this.b;
                Runnable runnable = (Runnable) this.c;
                c0006g.getClass();
                try {
                    Intent intent = new Intent("android.intent.action.VIEW");
                    intent.setDataAndType(Uri.parse("content://xyz.shootingpoint.mobile.apkprovider/update.apk"), "application/vnd.android.package-archive");
                    intent.addFlags(268435457);
                    c0006g.f14a.startActivity(intent);
                    break;
                } catch (Exception unused) {
                    c0006g.f = "INSTALL ERR";
                    c0006g.d(runnable);
                    return;
                }
            case 1:
                w wVar = (w) this.b;
                String str = (String) this.c;
                TextView textView = wVar.s;
                if (str == null) {
                    str = "Unknown";
                }
                textView.setText(str);
                break;
            default:
                B b = (B) this.b;
                Runnable runnable2 = (Runnable) this.c;
                if (b.e != null) {
                    MainActivity mainActivity = (MainActivity) b.e.b;
                    int i = MainActivity.q;
                    mainActivity.getClass();
                    boolean z = !AbstractC0003d.a(mainActivity) && mainActivity.f.g();
                    C0009j c0009j = mainActivity.c;
                    c0009j.e = z;
                    c0009j.postInvalidate();
                    C0001b c0001b = mainActivity.j;
                    c0001b.h = z;
                    if (!z) {
                        c0001b.f = false;
                        c0001b.a();
                    }
                    mainActivity.d.m();
                    if (z && !mainActivity.i) {
                        mainActivity.i = true;
                        mainActivity.g.a(mainActivity.f.i, mainActivity.f.b, new E(mainActivity, 2));
                    }
                }
                if (runnable2 != null) {
                    runnable2.run();
                    break;
                }
                break;
        }
    }
}

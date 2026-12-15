package a;

import android.os.SystemClock;
import android.util.Log;
import xyz.shootingpoint.mobile.MainActivity;

/* loaded from: classes.dex */
public final /* synthetic */ class E implements Runnable {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f3a;
    public final /* synthetic */ Object b;

    public /* synthetic */ E(Object obj, int i) {
        this.f3a = i;
        this.b = obj;
    }

    @Override // java.lang.Runnable
    public final void run() {
        String f;
        switch (this.f3a) {
            case 0:
                D d = ((MainActivity) this.b).h;
                if (d != null) {
                    Log.i("PB_CDP", "Force reconnect requested");
                    d.c();
                    return;
                }
                return;
            case 1:
                MainActivity mainActivity = (MainActivity) this.b;
                mainActivity.p = -1;
                C0001b c0001b = mainActivity.j;
                if (c0001b != null) {
                    c0001b.f = false;
                    c0001b.a();
                    return;
                }
                return;
            case 2:
                ((MainActivity) this.b).d.n();
                return;
            default:
                D d2 = (D) this.b;
                while (d2.c) {
                    try {
                        try {
                            d2.b.a("Connecting CDP...");
                            f = D.f();
                        } catch (Exception e) {
                            Log.w("PB_CDP", "CDP loop error: " + e.getMessage());
                        }
                        if (f != null && d2.d(f)) {
                            Log.i("PB_CDP", "Connected");
                            d2.b.a("CDP Connected");
                            d2.l();
                            d2.c();
                            d2.j();
                            if (d2.c) {
                                SystemClock.sleep(1000L);
                            }
                        }
                        SystemClock.sleep(1000L);
                    } finally {
                        d2.c();
                        d2.j();
                    }
                }
                return;
        }
    }
}

package a;

import android.widget.TextView;
import xyz.shootingpoint.mobile.MainActivity;

/* loaded from: classes.dex */
public final class G {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ MainActivity f5a;

    public G(MainActivity mainActivity) {
        this.f5a = mainActivity;
    }

    public final void a(String str) {
        MainActivity mainActivity = this.f5a;
        C0009j c0009j = mainActivity.c;
        c0009j.getClass();
        c0009j.c = str != null ? str : "";
        c0009j.postInvalidate();
        w wVar = mainActivity.d;
        TextView textView = wVar.s;
        if (textView != null) {
            textView.post(new RunnableC0005f(wVar, str, 1));
        }
    }
}

package a;

import android.view.View;

/* loaded from: classes.dex */
public final /* synthetic */ class l implements View.OnClickListener {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f19a;
    public final /* synthetic */ Object b;

    public /* synthetic */ l(Object obj, int i) {
        this.f19a = i;
        this.b = obj;
    }

    @Override // android.view.View.OnClickListener
    public final void onClick(View view) {
        int i = this.f19a;
        Object obj = this.b;
        switch (i) {
            case 0:
                w wVar = (w) obj;
                wVar.p(2);
                wVar.n();
                break;
            case 1:
                ((w) obj).q();
                break;
            default:
                ((Runnable) obj).run();
                break;
        }
    }
}

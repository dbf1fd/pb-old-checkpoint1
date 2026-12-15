package a;

/* loaded from: classes.dex */
public final /* synthetic */ class n implements t, u {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f21a;
    public final /* synthetic */ Object b;

    public /* synthetic */ n(Object obj, int i) {
        this.f21a = i;
        this.b = obj;
    }

    public final void a(int i) {
        switch (this.f21a) {
            case 3:
                ((w) this.b).b.t = i;
                break;
            case 4:
                ((w) this.b).b.u = i;
                break;
            case 5:
                ((w) this.b).b.r = i;
                break;
            default:
                ((w) this.b).b.s = i / 10.0f;
                break;
        }
    }
}

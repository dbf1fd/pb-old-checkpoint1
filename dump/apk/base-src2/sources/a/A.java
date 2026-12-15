package a;

/* loaded from: classes.dex */
public final /* synthetic */ class A implements Runnable {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f0a;
    public final /* synthetic */ B b;
    public final /* synthetic */ String c;
    public final /* synthetic */ Runnable d;

    public /* synthetic */ A(B b, String str, o oVar, int i) {
        this.f0a = i;
        this.b = b;
        this.c = str;
        this.d = oVar;
    }

    @Override // java.lang.Runnable
    public final void run() {
        switch (this.f0a) {
            case 0:
                B b = this.b;
                String str = this.c;
                Runnable runnable = this.d;
                b.getClass();
                if (!b.k(AbstractC0003d.c(new byte[]{54, 78, 54, 26, -4, -48, -78, -122, 116}, 25), "validate", str, false) && !b.f) {
                    b.k(AbstractC0003d.c(new byte[]{92, -13, -46, -92, -122, 120, 76, 56, 14}, 115), "activate", str, true);
                }
                b.i(runnable);
                break;
            default:
                B b2 = this.b;
                String str2 = this.c;
                Runnable runnable2 = this.d;
                b2.getClass();
                b2.k(AbstractC0003d.c(new byte[]{92, -13, -46, -92, -122, 120, 76, 56, 14}, 115), "activate", str2, true);
                b2.g = false;
                b2.i(runnable2);
                break;
        }
    }
}

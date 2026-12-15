package a;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.webkit.WebView;

/* renamed from: a.b, reason: case insensitive filesystem */
/* loaded from: classes.dex */
public final class C0001b {

    /* renamed from: a, reason: collision with root package name */
    public volatile WebView f10a;
    public final C0008i b;
    public final C0009j c;
    public volatile z e;
    public final Handler d = new Handler(Looper.getMainLooper());
    public volatile boolean f = false;
    public volatile boolean g = false;
    public volatile boolean h = false;
    public boolean i = false;
    public boolean j = false;
    public long k = 0;
    public float l = 0.0f;
    public float m = 0.0f;
    public final float[] n = new float[2];
    public final float[] o = new float[2];
    public final RunnableC0000a p = new RunnableC0000a(this, 0);

    public C0001b(WebView webView, C0008i c0008i, C0009j c0009j) {
        this.f10a = webView;
        this.b = c0008i;
        this.c = c0009j;
    }

    public final void a() {
        if (this.j) {
            WebView webView = this.f10a;
            if (webView != null) {
                b(webView, 1, this.k, SystemClock.uptimeMillis(), this.l, this.m);
            }
            this.j = false;
        }
    }

    public final void b(WebView webView, int i, long j, long j2, float f, float f2) {
        MotionEvent obtain = MotionEvent.obtain(j, j2, i, f, f2, 0);
        obtain.setSource(4098);
        this.g = true;
        try {
            webView.dispatchTouchEvent(obtain);
        } finally {
            this.g = false;
            obtain.recycle();
        }
    }
}

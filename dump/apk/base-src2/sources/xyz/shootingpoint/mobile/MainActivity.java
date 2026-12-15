package xyz.shootingpoint.mobile;

import a.AbstractC0003d;
import a.B;
import a.C0001b;
import a.C0006g;
import a.C0008i;
import a.C0009j;
import a.D;
import a.E;
import a.G;
import a.I;
import a.J;
import a.n;
import a.w;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebMessagePort;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;
import xyz.shootingpoint.mobile.MainActivity;

/* loaded from: classes.dex */
public class MainActivity extends Activity {
    public static final /* synthetic */ int q = 0;

    /* renamed from: a, reason: collision with root package name */
    public FrameLayout f32a;
    public WebView b;
    public C0009j c;
    public w d;
    public C0008i e;
    public B f;
    public C0006g g;
    public D h;
    public C0001b j;
    public View k;
    public WebChromeClient.CustomViewCallback l;
    public PermissionRequest m;
    public WebMessagePort n;
    public volatile boolean i = false;
    public volatile boolean o = false;
    public int p = -1;

    public static String c(Intent intent) {
        Uri data;
        if (intent != null && (data = intent.getData()) != null && "https".equalsIgnoreCase(data.getScheme()) && "shootingpoint.xyz".equalsIgnoreCase(data.getHost())) {
            return data.toString();
        }
        return null;
    }

    public final void a() {
        getWindow().getDecorView().setSystemUiVisibility(5894);
    }

    public final void b(WebView webView) {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setUserAgentString(settings.getUserAgentString() + " PBMBApp/2.2.0");
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);
        webView.setOnTouchListener(new View.OnTouchListener() { // from class: a.F
            /* JADX WARN: Code restructure failed: missing block: B:17:0x0029, code lost:
            
                r0.p = -1;
                r0.j.f = false;
             */
            @Override // android.view.View.OnTouchListener
            /*
                Code decompiled incorrectly, please refer to instructions dump.
            */
            public final boolean onTouch(View view, MotionEvent motionEvent) {
                MainActivity mainActivity = MainActivity.this;
                C0001b c0001b = mainActivity.j;
                if (c0001b == null || !c0001b.g) {
                    int actionMasked = motionEvent.getActionMasked();
                    int actionIndex = motionEvent.getActionIndex();
                    int pointerId = motionEvent.getPointerId(actionIndex);
                    if (actionMasked == 0 || actionMasked == 5) {
                        if (motionEvent.getX(actionIndex) >= view.getWidth() * 0.45f) {
                            mainActivity.p = pointerId;
                            mainActivity.j.f = true;
                        }
                    } else if (actionMasked != 1) {
                    }
                }
                return false;
            }
        });
        webView.setWebViewClient(new I(this));
        webView.setWebChromeClient(new J(this));
    }

    @Override // android.app.Activity
    public void onBackPressed() {
        C0008i c0008i = this.e;
        if (c0008i == null || !c0008i.w) {
            WebView webView = this.b;
            if (webView == null || !webView.canGoBack()) {
                super.onBackPressed();
            } else {
                this.b.goBack();
            }
        }
    }

    @Override // android.app.Activity
    @SuppressLint({"SetJavaScriptEnabled"})
    public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        getWindow().addFlags(128);
        a();
        int i = 1;
        WebView.setWebContentsDebuggingEnabled(true);
        C0008i c0008i = new C0008i();
        c0008i.f16a = true;
        c0008i.b = true;
        c0008i.c = true;
        c0008i.d = true;
        c0008i.e = true;
        c0008i.f = true;
        int i2 = 0;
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
        c0008i.w = false;
        this.e = c0008i;
        SharedPreferences sharedPreferences = getApplicationContext().getSharedPreferences("sp_mob_cfg", 0);
        c0008i.f16a = sharedPreferences.getBoolean("enemyEsp", c0008i.f16a);
        c0008i.b = sharedPreferences.getBoolean("enemyBox", c0008i.b);
        c0008i.c = sharedPreferences.getBoolean("enemySkeleton", c0008i.c);
        c0008i.d = sharedPreferences.getBoolean("enemyName", c0008i.d);
        c0008i.e = sharedPreferences.getBoolean("enemyHealth", c0008i.e);
        c0008i.f = sharedPreferences.getBoolean("enemyDistance", c0008i.f);
        c0008i.g = sharedPreferences.getBoolean("enemySnapline", c0008i.g);
        c0008i.h = sharedPreferences.getBoolean("teamEsp", c0008i.h);
        c0008i.i = sharedPreferences.getBoolean("teamBox", c0008i.i);
        c0008i.j = sharedPreferences.getBoolean("teamSkeleton", c0008i.j);
        c0008i.k = sharedPreferences.getBoolean("teamName", c0008i.k);
        c0008i.l = sharedPreferences.getBoolean("teamHealth", c0008i.l);
        c0008i.m = sharedPreferences.getBoolean("teamDistance", c0008i.m);
        c0008i.n = sharedPreferences.getBoolean("visibilityCheck", c0008i.n);
        c0008i.o = sharedPreferences.getBoolean("aimVisibleOnly", c0008i.o);
        c0008i.p = sharedPreferences.getBoolean("aimEnabled", c0008i.p);
        c0008i.q = sharedPreferences.getBoolean("showFov", c0008i.q);
        c0008i.r = sharedPreferences.getFloat("aimFovPx", c0008i.r);
        c0008i.s = sharedPreferences.getFloat("aimSmooth", c0008i.s);
        c0008i.t = sharedPreferences.getInt("aimBone", c0008i.t);
        c0008i.u = sharedPreferences.getInt("aimMode", c0008i.u);
        c0008i.v = sharedPreferences.getBoolean("showHud", c0008i.v);
        boolean a2 = AbstractC0003d.a(this);
        this.f = new B(this);
        this.g = new C0006g(this);
        FrameLayout frameLayout = new FrameLayout(this);
        this.f32a = frameLayout;
        frameLayout.setBackgroundColor(-16777216);
        WebView webView = new WebView(this);
        this.b = webView;
        webView.setBackgroundColor(-16777216);
        b(this.b);
        C0009j c0009j = new C0009j(this, this.e);
        this.c = c0009j;
        this.j = new C0001b(this.b, this.e, c0009j);
        boolean z = !a2 && this.f.g();
        C0009j c0009j2 = this.c;
        c0009j2.e = z;
        c0009j2.postInvalidate();
        C0001b c0001b = this.j;
        c0001b.h = z;
        if (!z) {
            c0001b.f = false;
            c0001b.a();
        }
        this.f32a.addView(this.b, new FrameLayout.LayoutParams(-1, -1));
        this.f32a.addView(this.c, new FrameLayout.LayoutParams(-1, -1));
        this.d = new w(this, this.f32a, this.e, this.c, this.f, this.g, new E(this, i2), new E(this, i));
        setContentView(this.f32a);
        this.f.e = new n(this, 22);
        B b = this.f;
        if (!b.l) {
            b.l = true;
            if (!b.i.isEmpty()) {
                b.o(b.i);
            }
            b.d.postDelayed(b.n, 75000L);
        }
        this.h = new D(this.e, new G(this));
        this.j.getClass();
        D d = this.h;
        if (!d.c) {
            d.c = true;
            Thread thread = new Thread(new E(d, 3), "pb-cdp-worker");
            d.e = thread;
            thread.setDaemon(true);
            d.e.start();
        }
        C0001b c0001b2 = this.j;
        if (!c0001b2.i) {
            c0001b2.i = true;
            c0001b2.d.post(c0001b2.p);
        }
        String c = c(getIntent());
        WebView webView2 = this.b;
        if (c == null) {
            c = "https://shootingpoint.xyz/";
        }
        webView2.loadUrl(c);
    }

    @Override // android.app.Activity
    public void onDestroy() {
        B b = this.f;
        if (b != null) {
            b.l = false;
            b.d.removeCallbacks(b.n);
        }
        C0001b c0001b = this.j;
        if (c0001b != null) {
            c0001b.i = false;
            c0001b.d.removeCallbacks(c0001b.p);
            c0001b.a();
        }
        D d = this.h;
        if (d != null) {
            d.c = false;
            d.c();
            Thread thread = d.e;
            if (thread != null) {
                thread.interrupt();
            }
        }
        WebMessagePort webMessagePort = this.n;
        if (webMessagePort != null) {
            try {
                webMessagePort.close();
            } catch (Exception unused) {
            }
            this.n = null;
        }
        WebView webView = this.b;
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }

    @Override // android.app.Activity
    public void onNewIntent(Intent intent) {
        WebView webView;
        super.onNewIntent(intent);
        setIntent(intent);
        String c = c(intent);
        if (c == null || (webView = this.b) == null) {
            return;
        }
        webView.loadUrl(c);
    }

    @Override // android.app.Activity
    public void onPause() {
        super.onPause();
        this.p = -1;
        C0001b c0001b = this.j;
        if (c0001b != null) {
            c0001b.f = false;
            c0001b.a();
        }
        WebView webView = this.b;
        if (webView != null) {
            webView.onPause();
        }
    }

    @Override // android.app.Activity
    public void onRequestPermissionsResult(int i, String[] strArr, int[] iArr) {
        PermissionRequest permissionRequest;
        super.onRequestPermissionsResult(i, strArr, iArr);
        if (i != 1001 || (permissionRequest = this.m) == null) {
            return;
        }
        if (iArr.length <= 0 || iArr[0] != 0) {
            permissionRequest.deny();
        } else {
            permissionRequest.grant(permissionRequest.getResources());
        }
        this.m = null;
    }

    @Override // android.app.Activity
    public void onResume() {
        super.onResume();
        WebView webView = this.b;
        if (webView != null) {
            webView.onResume();
        }
        a();
    }

    @Override // android.app.Activity, android.view.Window.Callback
    public void onWindowFocusChanged(boolean z) {
        super.onWindowFocusChanged(z);
        if (z) {
            a();
        }
    }
}

package a;

import android.graphics.Bitmap;
import android.net.Uri;
import android.util.Log;
import android.webkit.WebMessage;
import android.webkit.WebMessagePort;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import xyz.shootingpoint.mobile.MainActivity;

/* loaded from: classes.dex */
public final class I extends WebViewClient {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ MainActivity f6a;

    public I(MainActivity mainActivity) {
        this.f6a = mainActivity;
    }

    @Override // android.webkit.WebViewClient
    public void onPageFinished(WebView webView, String str) {
        super.onPageFinished(webView, str);
        Log.i("PB_WEB", "onPageFinished: " + str);
        if (str == null || !str.startsWith("https://shootingpoint.xyz")) {
            return;
        }
        int i = MainActivity.q;
        MainActivity mainActivity = this.f6a;
        mainActivity.getClass();
        try {
            WebMessagePort webMessagePort = mainActivity.n;
            if (webMessagePort != null) {
                try {
                    webMessagePort.close();
                } catch (Exception unused) {
                }
                mainActivity.n = null;
            }
            WebMessagePort[] createWebMessageChannel = webView.createWebMessageChannel();
            WebMessagePort webMessagePort2 = createWebMessageChannel[0];
            mainActivity.n = webMessagePort2;
            webMessagePort2.setWebMessageCallback(new K(mainActivity));
            webView.postWebMessage(new WebMessage("pbmb-pointer", new WebMessagePort[]{createWebMessageChannel[1]}), Uri.parse("https://shootingpoint.xyz/"));
        } catch (Exception unused2) {
        }
    }

    @Override // android.webkit.WebViewClient
    public void onPageStarted(WebView webView, String str, Bitmap bitmap) {
        super.onPageStarted(webView, str, bitmap);
        Log.i("PB_WEB", "onPageStarted: " + str);
    }

    @Override // android.webkit.WebViewClient
    public void onReceivedError(WebView webView, WebResourceRequest webResourceRequest, WebResourceError webResourceError) {
        super.onReceivedError(webView, webResourceRequest, webResourceError);
        if (webResourceError != null) {
            int errorCode = webResourceError.getErrorCode();
            String valueOf = String.valueOf(webResourceError.getDescription());
            Log.w("PB_WEB", "onReceivedError: " + errorCode + " " + valueOf + " url=" + String.valueOf(webResourceRequest != null ? webResourceRequest.getUrl() : ""));
        }
    }

    @Override // android.webkit.WebViewClient
    public void onReceivedHttpError(WebView webView, WebResourceRequest webResourceRequest, WebResourceResponse webResourceResponse) {
        super.onReceivedHttpError(webView, webResourceRequest, webResourceResponse);
        if (webResourceResponse != null) {
            int statusCode = webResourceResponse.getStatusCode();
            String reasonPhrase = webResourceResponse.getReasonPhrase();
            Log.w("PB_WEB", "onReceivedHttpError: " + statusCode + " " + reasonPhrase + " url=" + String.valueOf(webResourceRequest != null ? webResourceRequest.getUrl() : ""));
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:14:0x005f  */
    /* JADX WARN: Removed duplicated region for block: B:22:0x0051 A[EXC_TOP_SPLITTER, SYNTHETIC] */
    /* JADX WARN: Removed duplicated region for block: B:9:0x0044  */
    @Override // android.webkit.WebViewClient
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public boolean onRenderProcessGone(android.webkit.WebView r7, android.webkit.RenderProcessGoneDetail r8) {
        /*
            r6 = this;
            int r0 = android.os.Build.VERSION.SDK_INT
            r1 = 26
            r2 = 0
            r3 = 1
            if (r0 < r1) goto L12
            if (r8 == 0) goto L12
            boolean r8 = a.H.a(r8)
            if (r8 == 0) goto L12
            r8 = r3
            goto L13
        L12:
            r8 = r2
        L13:
            java.lang.StringBuilder r0 = new java.lang.StringBuilder
            java.lang.String r1 = "Renderer crash (didCrash="
            r0.<init>(r1)
            r0.append(r8)
            java.lang.String r4 = ")"
            r0.append(r4)
            java.lang.String r0 = r0.toString()
            java.lang.String r5 = "PB_MAIN"
            android.util.Log.e(r5, r0)
            xyz.shootingpoint.mobile.MainActivity r0 = r6.f6a
            a.j r0 = r0.c
            java.lang.StringBuilder r5 = new java.lang.StringBuilder
            r5.<init>(r1)
            r5.append(r8)
            r5.append(r4)
            java.lang.String r8 = r5.toString()
            r0.getClass()
            if (r8 == 0) goto L44
            goto L46
        L44:
            java.lang.String r8 = ""
        L46:
            r0.c = r8
            r0.postInvalidate()
            xyz.shootingpoint.mobile.MainActivity r8 = r6.f6a
            android.webkit.WebMessagePort r8 = r8.n
            if (r8 == 0) goto L59
            r8.close()     // Catch: java.lang.Exception -> L54
        L54:
            xyz.shootingpoint.mobile.MainActivity r8 = r6.f6a
            r0 = 0
            r8.n = r0
        L59:
            xyz.shootingpoint.mobile.MainActivity r8 = r6.f6a
            android.webkit.WebView r0 = r8.b
            if (r7 != r0) goto L99
            android.widget.FrameLayout r7 = r8.f32a
            r7.removeView(r0)
            xyz.shootingpoint.mobile.MainActivity r7 = r6.f6a     // Catch: java.lang.Exception -> L6b
            android.webkit.WebView r7 = r7.b     // Catch: java.lang.Exception -> L6b
            r7.destroy()     // Catch: java.lang.Exception -> L6b
        L6b:
            android.webkit.WebView r7 = new android.webkit.WebView
            xyz.shootingpoint.mobile.MainActivity r8 = r6.f6a
            r7.<init>(r8)
            r8 = -16777216(0xffffffffff000000, float:-1.7014118E38)
            r7.setBackgroundColor(r8)
            xyz.shootingpoint.mobile.MainActivity r8 = r6.f6a
            r8.b(r7)
            xyz.shootingpoint.mobile.MainActivity r8 = r6.f6a
            r8.b = r7
            a.b r8 = r8.j
            r8.a()
            r8.f10a = r7
            xyz.shootingpoint.mobile.MainActivity r8 = r6.f6a
            android.widget.FrameLayout r8 = r8.f32a
            android.widget.FrameLayout$LayoutParams r0 = new android.widget.FrameLayout$LayoutParams
            r1 = -1
            r0.<init>(r1, r1)
            r8.addView(r7, r2, r0)
            java.lang.String r8 = "https://shootingpoint.xyz/"
            r7.loadUrl(r8)
        L99:
            return r3
        */
        throw new UnsupportedOperationException("Method not decompiled: a.I.onRenderProcessGone(android.webkit.WebView, android.webkit.RenderProcessGoneDetail):boolean");
    }

    @Override // android.webkit.WebViewClient
    public boolean shouldOverrideUrlLoading(WebView webView, WebResourceRequest webResourceRequest) {
        Uri url = webResourceRequest.getUrl();
        if (url == null) {
            return false;
        }
        String scheme = url.getScheme();
        return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) ? false : true;
    }
}

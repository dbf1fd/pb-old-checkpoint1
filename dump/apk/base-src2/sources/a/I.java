package a;

import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebMessage;
import android.webkit.WebMessagePort;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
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
    */
    public boolean onRenderProcessGone(WebView webView, RenderProcessGoneDetail renderProcessGoneDetail) {
        boolean z;
        String str;
        WebMessagePort webMessagePort;
        WebView webView2;
        boolean didCrash;
        if (Build.VERSION.SDK_INT >= 26 && renderProcessGoneDetail != null) {
            didCrash = renderProcessGoneDetail.didCrash();
            if (didCrash) {
                z = true;
                Log.e("PB_MAIN", "Renderer crash (didCrash=" + z + ")");
                C0009j c0009j = this.f6a.c;
                str = "Renderer crash (didCrash=" + z + ")";
                c0009j.getClass();
                if (str == null) {
                    str = "";
                }
                c0009j.c = str;
                c0009j.postInvalidate();
                webMessagePort = this.f6a.n;
                if (webMessagePort != null) {
                    try {
                        webMessagePort.close();
                    } catch (Exception unused) {
                    }
                    this.f6a.n = null;
                }
                MainActivity mainActivity = this.f6a;
                webView2 = mainActivity.b;
                if (webView == webView2) {
                    mainActivity.f32a.removeView(webView2);
                    try {
                        this.f6a.b.destroy();
                    } catch (Exception unused2) {
                    }
                    WebView webView3 = new WebView(this.f6a);
                    webView3.setBackgroundColor(-16777216);
                    this.f6a.b(webView3);
                    MainActivity mainActivity2 = this.f6a;
                    mainActivity2.b = webView3;
                    C0001b c0001b = mainActivity2.j;
                    c0001b.a();
                    c0001b.f10a = webView3;
                    this.f6a.f32a.addView(webView3, 0, new FrameLayout.LayoutParams(-1, -1));
                    webView3.loadUrl("https://shootingpoint.xyz/");
                }
                return true;
            }
        }
        z = false;
        Log.e("PB_MAIN", "Renderer crash (didCrash=" + z + ")");
        C0009j c0009j2 = this.f6a.c;
        str = "Renderer crash (didCrash=" + z + ")";
        c0009j2.getClass();
        if (str == null) {
        }
        c0009j2.c = str;
        c0009j2.postInvalidate();
        webMessagePort = this.f6a.n;
        if (webMessagePort != null) {
        }
        MainActivity mainActivity3 = this.f6a;
        webView2 = mainActivity3.b;
        if (webView == webView2) {
        }
        return true;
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

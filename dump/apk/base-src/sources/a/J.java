package a;

import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.widget.FrameLayout;
import xyz.shootingpoint.mobile.MainActivity;

/* loaded from: classes.dex */
public final class J extends WebChromeClient {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ MainActivity f7a;

    public J(MainActivity mainActivity) {
        this.f7a = mainActivity;
    }

    @Override // android.webkit.WebChromeClient
    public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
        if (consoleMessage != null) {
            Log.i("PB_WEB", String.valueOf(consoleMessage.messageLevel()) + ": " + consoleMessage.message() + " @" + consoleMessage.sourceId() + ":" + consoleMessage.lineNumber());
        }
        return super.onConsoleMessage(consoleMessage);
    }

    @Override // android.webkit.WebChromeClient
    public void onHideCustomView() {
        MainActivity mainActivity = this.f7a;
        View view = mainActivity.k;
        if (view != null) {
            mainActivity.f32a.removeView(view);
            mainActivity.k = null;
        }
        WebChromeClient.CustomViewCallback customViewCallback = mainActivity.l;
        if (customViewCallback != null) {
            customViewCallback.onCustomViewHidden();
            mainActivity.l = null;
        }
        mainActivity.c.bringToFront();
        w wVar = mainActivity.d;
        if (wVar != null) {
            wVar.i.bringToFront();
            wVar.h.bringToFront();
        }
        mainActivity.a();
    }

    @Override // android.webkit.WebChromeClient
    public void onPermissionRequest(PermissionRequest permissionRequest) {
        Uri origin = permissionRequest.getOrigin();
        if (origin == null || !"shootingpoint.xyz".equalsIgnoreCase(origin.getHost())) {
            permissionRequest.deny();
            return;
        }
        String[] resources = permissionRequest.getResources();
        int length = resources.length;
        int i = 0;
        while (true) {
            if (i >= length) {
                break;
            }
            if ("android.webkit.resource.AUDIO_CAPTURE".equals(resources[i])) {
                MainActivity mainActivity = this.f7a;
                if (mainActivity.checkSelfPermission("android.permission.RECORD_AUDIO") != 0) {
                    mainActivity.m = permissionRequest;
                    mainActivity.requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 1001);
                    return;
                }
            } else {
                i++;
            }
        }
        permissionRequest.grant(permissionRequest.getResources());
    }

    @Override // android.webkit.WebChromeClient
    public void onShowCustomView(View view, WebChromeClient.CustomViewCallback customViewCallback) {
        MainActivity mainActivity = this.f7a;
        if (mainActivity.k != null) {
            onHideCustomView();
        }
        mainActivity.k = view;
        mainActivity.l = customViewCallback;
        mainActivity.f32a.addView(view, new FrameLayout.LayoutParams(-1, -1));
        mainActivity.c.bringToFront();
        w wVar = mainActivity.d;
        if (wVar != null) {
            wVar.i.bringToFront();
            wVar.h.bringToFront();
        }
        mainActivity.a();
    }
}

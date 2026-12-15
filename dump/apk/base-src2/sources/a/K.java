package a;

import android.webkit.WebMessage;
import android.webkit.WebMessagePort;
import xyz.shootingpoint.mobile.MainActivity;

/* loaded from: classes.dex */
public final class K extends WebMessagePort.WebMessageCallback {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ MainActivity f8a;

    public K(MainActivity mainActivity) {
        this.f8a = mainActivity;
    }

    @Override // android.webkit.WebMessagePort.WebMessageCallback
    public final void onMessage(WebMessagePort webMessagePort, WebMessage webMessage) {
        float f;
        float f2;
        int i;
        if (webMessage == null || webMessage.getData() == null) {
            return;
        }
        MainActivity mainActivity = this.f8a;
        String data = webMessage.getData();
        int i2 = MainActivity.q;
        mainActivity.getClass();
        String[] split = data.split(",");
        if (split.length == 0) {
            return;
        }
        String str = split[0];
        if ("l".equals(str) && split.length >= 2) {
            mainActivity.o = "1".equals(split[1]);
            return;
        }
        if ("b".equals(str) && split.length >= 3) {
            try {
                i = Integer.parseInt(split[1].trim());
            } catch (Exception unused) {
                i = -1;
            }
            boolean equals = "1".equals(split[2]);
            if (i == 0) {
                mainActivity.j.f = equals;
                return;
            }
            return;
        }
        if (!"m".equals(str) || split.length < 3) {
            if (!"w".equals(str) || split.length < 2) {
                return;
            }
            try {
                Integer.parseInt(split[1].trim());
                return;
            } catch (Exception unused2) {
                return;
            }
        }
        try {
            f = Float.parseFloat(split[1].trim());
        } catch (Exception unused3) {
            f = 0.0f;
        }
        try {
            f2 = Float.parseFloat(split[2].trim());
        } catch (Exception unused4) {
            f2 = 0.0f;
        }
        if (mainActivity.o) {
            return;
        }
        if (f == 0.0f && f2 == 0.0f) {
            return;
        }
        mainActivity.o = true;
    }
}

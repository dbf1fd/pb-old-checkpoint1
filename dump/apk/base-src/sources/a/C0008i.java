package a;

import android.content.Context;
import android.content.SharedPreferences;

/* renamed from: a.i, reason: case insensitive filesystem */
/* loaded from: classes.dex */
public final class C0008i {

    /* renamed from: a, reason: collision with root package name */
    public volatile boolean f16a;
    public volatile boolean b;
    public volatile boolean c;
    public volatile boolean d;
    public volatile boolean e;
    public volatile boolean f;
    public volatile boolean g;
    public volatile boolean h;
    public volatile boolean i;
    public volatile boolean j;
    public volatile boolean k;
    public volatile boolean l;
    public volatile boolean m;
    public volatile boolean n;
    public volatile boolean o;
    public volatile boolean p;
    public volatile boolean q;
    public volatile float r;
    public volatile float s;
    public volatile int t;
    public volatile int u;
    public volatile boolean v;
    public volatile boolean w;

    public final void a(Context context) {
        if (context == null) {
            return;
        }
        SharedPreferences.Editor edit = context.getApplicationContext().getSharedPreferences("sp_mob_cfg", 0).edit();
        edit.putBoolean("enemyEsp", this.f16a);
        edit.putBoolean("enemyBox", this.b);
        edit.putBoolean("enemySkeleton", this.c);
        edit.putBoolean("enemyName", this.d);
        edit.putBoolean("enemyHealth", this.e);
        edit.putBoolean("enemyDistance", this.f);
        edit.putBoolean("enemySnapline", this.g);
        edit.putBoolean("teamEsp", this.h);
        edit.putBoolean("teamBox", this.i);
        edit.putBoolean("teamSkeleton", this.j);
        edit.putBoolean("teamName", this.k);
        edit.putBoolean("teamHealth", this.l);
        edit.putBoolean("teamDistance", this.m);
        edit.putBoolean("visibilityCheck", this.n);
        edit.putBoolean("aimVisibleOnly", this.o);
        edit.putBoolean("aimEnabled", this.p);
        edit.putBoolean("showFov", this.q);
        edit.putFloat("aimFovPx", this.r);
        edit.putFloat("aimSmooth", this.s);
        edit.putInt("aimBone", this.t);
        edit.putInt("aimMode", this.u);
        edit.putBoolean("showHud", this.v);
        edit.apply();
    }
}

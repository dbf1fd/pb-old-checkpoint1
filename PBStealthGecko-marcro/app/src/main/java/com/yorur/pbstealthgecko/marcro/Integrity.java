package com.yorur.pbstealthgecko.marcro;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Debug;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Locale;

/* Cheap, honest environment gate (docs/APK_HARDENING.md §B). These checks slow an analyst
   down; they do not stop a root attacker. They run before any network call and the verdict
   is reported to the backend (not only enforced locally), so a wave of modified devices is
   visible to the operator instead of being silently blocked. */
public final class Integrity {
    private static final String TAG = "PBS";
    private static final String[] ROOT_PATHS = {
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/system/app/Superuser.apk",
        "/system/etc/magisk", "/data/adb/magisk", "/data/adb/modules", "/dev/.magisk",
        "/system/bin/debugglerserver", "/data/local/tmp/frida-server", "/data/local/frida",
    };
    private static final String[] BAD_MAP_TOKENS = {
        "frida", "gum-js-loop", "gadget", "linjector", "xposed", "substrate", "libhooker",
        "magisk", "zygisk", "riru", "data/adb", "lsposed", "gum", "cutter",
    };

    private Integrity() {}

    public static class Verdict {
        public boolean debuggable;
        public boolean debugger;
        public boolean tracer;
        public boolean rootish;
        public boolean injected;
        public String detail = "";

        public boolean clean() {
            return !debuggable && !debugger && !tracer && !rootish && !injected;
        }
        public String flags() {
            StringBuilder sb = new StringBuilder();
            if (debuggable) sb.append("debuggable,");
            if (debugger) sb.append("debugger,");
            if (tracer) sb.append("tracer,");
            if (rootish) sb.append("root,");
            if (injected) sb.append("injected,");
            return sb.length() == 0 ? "clean" : sb.substring(0, sb.length() - 1);
        }
    }

    public static Verdict check(Context ctx) {
        Verdict v = new Verdict();
        try {
            v.debuggable = (ctx.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            v.debugger = Debug.isDebuggerConnected() || Debug.waitingForDebugger();
            v.tracer = tracerPid() > 0;
            v.rootish = rootPaths();
            v.injected = mapsLooksInjected(v);
        } catch (Throwable t) {
            Log.w(TAG, "integrity check error: " + t.getClass().getSimpleName());
        }
        return v;
    }

    private static int tracerPid() {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/status"))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("TracerPid:")) {
                    return Integer.parseInt(line.substring(10).trim());
                }
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private static boolean rootPaths() {
        for (String p : ROOT_PATHS) {
            try { if (new File(p).exists()) return true; } catch (Throwable ignored) {}
        }
        return false;
    }

    private static boolean mapsLooksInjected(Verdict v) {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/self/maps"))) {
            String line;
            int hits = 0;
            while ((line = br.readLine()) != null) {
                String l = line.toLowerCase(Locale.ROOT);
                for (String t : BAD_MAP_TOKENS) {
                    if (l.contains(t)) { hits++; if (v.detail.isEmpty()) v.detail = t; break; }
                }
                if (hits >= 2) return true;
            }
            return hits > 0;
        } catch (Exception ignored) {
            return false;
        }
    }
}
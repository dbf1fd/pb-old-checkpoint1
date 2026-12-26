package com.yorur.pbstealthlite;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashSet;
import java.util.Set;

public final class Prefs {
    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("pbs_prefs", Context.MODE_PRIVATE);
    }
    private Prefs() {}
    public static boolean bool(Context c, String k, boolean d) { return sp(c).getBoolean(k, d); }
    public static int integer(Context c, String k, int d) { return sp(c).getInt(k, d); }
    public static String string(Context c, String k, String d) { return sp(c).getString(k, d); }
    public static void putBool(Context c, String k, boolean v) { sp(c).edit().putBoolean(k, v).apply(); }
    public static void putInt(Context c, String k, int v) { sp(c).edit().putInt(k, v).apply(); }
    public static void putString(Context c, String k, String v) { sp(c).edit().putString(k, v).apply(); }
    public static Set<String> strings(Context c, String k) {
        return new HashSet<>(sp(c).getStringSet(k, new HashSet<>()));
    }
    public static void putStrings(Context c, String k, Set<String> v) { sp(c).edit().putStringSet(k, v).apply(); }
}

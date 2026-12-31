package com.yorur.pbstealthgecko.marcro;

import android.content.Context;
import android.content.SharedPreferences;

/* Small typed wrapper over SharedPreferences with defaults supplied at read time, so new
   switches (iosNativeInput / allowPayloadShaMissing / autoWipeIdentity equivalents) need no
   migration and never crash an old profile. */
public final class Prefs {
    private static final String FILE = "pbmarcro";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static boolean getBool(Context c, String k, boolean def) {
        try { return sp(c).getBoolean(k, def); } catch (Exception e) { return def; }
    }

    public static void setBool(Context c, String k, boolean v) {
        try { sp(c).edit().putBoolean(k, v).apply(); } catch (Exception ignored) {}
    }

    public static int getInt(Context c, String k, int def) {
        try { return sp(c).getInt(k, def); } catch (Exception e) { return def; }
    }

    public static void setInt(Context c, String k, int v) {
        try { sp(c).edit().putInt(k, v).apply(); } catch (Exception ignored) {}
    }

    public static String getString(Context c, String k, String def) {
        try { return sp(c).getString(k, def); } catch (Exception e) { return def; }
    }

    public static void setString(Context c, String k, String v) {
        try { sp(c).edit().putString(k, v).apply(); } catch (Exception ignored) {}
    }

    /** Sorted comma-joined set (aimExclude bone indices); empty when unset. */
    public static String getCsv(Context c, String k) {
        return getString(c, k, "");
    }

    public static java.util.Set<String> getSet(Context c, String k) {
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (String s : getCsv(c, k).split(",")) {
            String t = s.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    public static void setSet(Context c, String k, java.util.Set<String> v) {
        java.util.TreeSet<String> sorted = new java.util.TreeSet<>(v);
        StringBuilder sb = new StringBuilder();
        for (String s : sorted) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        setString(c, k, sb.toString());
    }
}
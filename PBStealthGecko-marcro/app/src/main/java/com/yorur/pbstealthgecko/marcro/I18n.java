package com.yorur.pbstealthgecko.marcro;

import android.content.Context;

/** Two-language helper mirroring the iOS client: "lang" pref is "th" or "en". */
public final class I18n {
    private I18n() {}

    public static boolean isEn(Context c) {
        return "en".equals(Prefs.getString(c, "lang", "th"));
    }

    public static String tr(Context c, String th, String en) {
        return isEn(c) ? en : th;
    }
}

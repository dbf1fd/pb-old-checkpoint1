package com.yorur.pbstealthgecko.marcro;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.mozilla.geckoview.GeckoRuntime;

/* Browser-identity reset for the game origin.

   browserId-*.js persists a 12-hex id in localStorage pbweb.mac + cookie pbweb_bid, and the GM
   panel auto-bans a returning banned id (browser-evade) - the same trap that cost Android v0.4.0
   users a ban wave (docs/GUARD_SLOTCORE_BAN_ANALYSIS_2026-12-25.md §3). The old client cleared
   COOKIES | DOM_STORAGES | AUTH_SESSIONS for the base domain shootingpoint.xyz only, leaving
   discord.com intact.

   In geckoview 162 the per-origin entry point is StorageController.clearDataFromBaseDomain(String,long)
   with StorageController$ClearFlags (COOKIES=1, DOM_STORAGES=16, AUTH_SESSIONS=32) - but GeckoRuntime
   does not expose StorageController publicly, so we reach it through the extension instead: the
   payload runs browser.browsingData.remove({hostnames:["shootingpoint.xyz"]},{cookies,storage})
   and Gecko performs the purge. The reflective StorageController path is kept for AARs that do
   expose it. Returns true when a clear was requested by either route. */
public final class SiteData {
    private static final String TAG = "PBS_AC";
    public static final String GAME_HOST = "shootingpoint.xyz";

    private SiteData() {}

    public static boolean wipeGameSiteData(GeckoRuntime runtime, Bridge bridge) {
        boolean asked = false;

        /* Route 1: extension browsingData API (works on 162 without extra reflection). */
        if (bridge != null && bridge.isConnected()) {
            try {
                JSONObject m = new JSONObject();
                m.put("type", "browsing_data_clear");
                JSONArray hosts = new JSONArray();
                hosts.put(GAME_HOST);
                m.put("hostnames", hosts);
                m.put("flags", "cookies,storage,auth");
                bridge.send(m);
                asked = true;
                Log.i(TAG, "site data reset requested through extension");
            } catch (Exception ignored) {}
        }

        /* Route 2: direct StorageController when the AAR exposes it. */
        if (runtime != null) {
            try {
                Object sc = null;
                for (String getter : new String[]{"getStorageController", "getWebStorage"}) {
                    try {
                        java.lang.reflect.Method md = runtime.getClass().getMethod(getter);
                        sc = md.invoke(runtime);
                        if (sc != null) break;
                    } catch (NoSuchMethodException ignored) {}
                }
                if (sc != null) {
                    final long flags = 1L | 16L | 32L; /* COOKIES | DOM_STORAGES | AUTH_SESSIONS */
                    for (String name : new String[]{"clearDataFromBaseDomain", "clearDataFromHost"}) {
                        try {
                            java.lang.reflect.Method md = sc.getClass().getMethod(name, String.class, long.class);
                            md.invoke(sc, GAME_HOST, flags);
                            asked = true;
                            Log.i(TAG, "site data reset via StorageController." + name);
                            break;
                        } catch (NoSuchMethodException ignored) {}
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "storage controller path unavailable: " + t.getClass().getSimpleName());
            }
        }

        if (!asked) {
            Log.w(TAG, "no site-data reset route available (extension offline and controller hidden)");
        }
        return asked;
    }
}
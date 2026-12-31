package com.yorur.pbstealthgecko.marcro;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.StorageController;

/* Browser-identity reset for the game origin.

   browserId-*.js persists a 12-hex id in localStorage pbweb.mac + cookie pbweb_bid, and the GM
   panel auto-bans a returning banned id (browser-evade). GeckoView 162 exposes the public
   StorageController API (verified via javap on the AAR):
       runtime.getStorageController().clearDataFromBaseDomain("shootingpoint.xyz", flags)
   flags = COOKIES | DOM_STORAGES | AUTH_SESSIONS (1 | 16 | 32) - discord.com stays intact.
   The caller MUST wait for the returned GeckoResult before loading the game, otherwise the
   page can create a fresh id from the not-yet-cleared storage (race that reuses a banned id). */
public final class SiteData {
    private static final String TAG = "PBS_AC";
    public static final String GAME_HOST = "shootingpoint.xyz";
    public static final long FLAGS = StorageController.ClearFlags.COOKIES
            | StorageController.ClearFlags.DOM_STORAGES
            | StorageController.ClearFlags.AUTH_SESSIONS;

    private SiteData() {}

    /** Clears game-origin cookies + DOM storage + auth sessions. Null when unavailable. */
    public static GeckoResult<Void> wipeGameSiteData(GeckoRuntime runtime) {
        if (runtime == null) return null;
        try {
            StorageController sc = runtime.getStorageController();
            if (sc == null) return null;
            Log.i(TAG, "site data reset requested for " + GAME_HOST + " flags=" + FLAGS);
            return sc.clearDataFromBaseDomain(GAME_HOST, FLAGS);
        } catch (Throwable t) {
            Log.w(TAG, "storage controller unavailable: " + t.getClass().getSimpleName());
            return null;
        }
    }

    /** Best-effort extension route (browsingData.remove); used as a backup only. */
    public static boolean requestExtensionClear(Bridge bridge) {
        if (bridge == null || !bridge.isConnected()) return false;
        try {
            JSONObject m = new JSONObject();
            m.put("type", "browsing_data_clear");
            JSONArray hosts = new JSONArray();
            hosts.put(GAME_HOST);
            m.put("hostnames", hosts);
            m.put("flags", "cookies,storage,auth");
            bridge.send(m);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }
}

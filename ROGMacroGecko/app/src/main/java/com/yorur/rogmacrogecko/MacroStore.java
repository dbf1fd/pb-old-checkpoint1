package com.yorur.rogmacrogecko;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class MacroStore {
    public static final String DEFAULT_TARGET_PACKAGE = "xyz.shootingpoint.game";
    private static final String PREF = "rog_macro_store_v7";
    private static final String LEGACY_PREF_V6 = "rog_macro_store_v6";

    private static final String KEY_TARGET_PKG = "target_pkg";
    private static final String KEY_AUTO_SHOW = "auto_show_target";
    private static final String KEY_MASTER_GATE = "master_gate";
    private static final String KEY_OVERLAY_ON = "overlay_on";
    private static final String KEY_HIDE_PUCKS = "hide_pucks_play";
    private static final String KEY_AIM_DRAG = "aim_drag_v2";
    private static final String KEY_VFX_ON = "vfx_enabled";
    private static final String KEY_WOLF_ALPHA = "wolf_alpha";
    private static final String KEY_VFX_BG = "vfx_bg_style"; // 0=Aurora, 1=Neon Grid, 2=Static
    private static final String KEY_SAVED_APPS = "saved_apps_json";
    private static final String KEY_PROFILES = "profiles_json";
    private static final String KEY_ACTIVE_PROFILE = "active_profile_id";
    private static final String KEY_PAYLOAD_SEEDED = "payload_defaults_seeded_v1";
    private static final String KEY_LANG = "ui_lang";
    private static final String KEY_XH_ON = "xh_enabled";
    private static final String KEY_XH_STYLE = "xh_style";
    private static final String KEY_XH_SIZE = "xh_size_dp";
    private static final String KEY_XH_COLOR = "xh_color";
    private static final String KEY_XH_ALPHA = "xh_alpha";

    public static final class SavedApp {
        public final String packageName;
        public final String label;

        public SavedApp(String packageName, String label) {
            this.packageName = packageName == null ? "" : packageName.trim();
            this.label = (label == null || label.trim().isEmpty()) ? this.packageName : label.trim();
        }
    }

    private MacroStore() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static String getTargetPackage(Context ctx) {
        return prefs(ctx).getString(KEY_TARGET_PKG, DEFAULT_TARGET_PACKAGE);
    }

    public static void setTargetPackage(Context ctx, String pkg) {
        prefs(ctx).edit().putString(KEY_TARGET_PKG, pkg == null ? "" : pkg.trim()).apply();
    }

    public static List<SavedApp> loadSavedApps(Context ctx) {
        List<SavedApp> out = new ArrayList<>();
        String raw = prefs(ctx).getString(KEY_SAVED_APPS, "");
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) {
                        String pkg = o.optString("pkg", "").trim();
                        String lbl = o.optString("label", pkg).trim();
                        if (!pkg.isEmpty()) out.add(new SavedApp(pkg, lbl));
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (out.isEmpty()) {
            out.add(new SavedApp(DEFAULT_TARGET_PACKAGE, "Shooting Point"));
            saveSavedApps(ctx, out);
        }
        return out;
    }

    public static void saveSavedApps(Context ctx, List<SavedApp> apps) {
        JSONArray arr = new JSONArray();
        if (apps != null) {
            for (SavedApp a : apps) {
                try {
                    JSONObject o = new JSONObject();
                    o.put("pkg", a.packageName);
                    o.put("label", a.label);
                    arr.put(o);
                } catch (Exception ignored) {
                }
            }
        }
        prefs(ctx).edit().putString(KEY_SAVED_APPS, arr.toString()).apply();
    }

    public static void addSavedApp(Context ctx, String pkg, String label) {
        if (pkg == null || pkg.trim().isEmpty()) return;
        String cleanPkg = pkg.trim();
        List<SavedApp> list = loadSavedApps(ctx);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).packageName.equals(cleanPkg)) {
                list.set(i, new SavedApp(cleanPkg, label));
                saveSavedApps(ctx, list);
                setTargetPackage(ctx, cleanPkg);
                return;
            }
        }
        list.add(new SavedApp(cleanPkg, label));
        saveSavedApps(ctx, list);
        setTargetPackage(ctx, cleanPkg);
    }

    public static void removeSavedApp(Context ctx, String pkg) {
        List<SavedApp> list = loadSavedApps(ctx);
        if (list.size() <= 1) return;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).packageName.equals(pkg)) list.remove(i);
        }
        saveSavedApps(ctx, list);
        if (pkg != null && pkg.equals(getTargetPackage(ctx)) && !list.isEmpty()) {
            setTargetPackage(ctx, list.get(0).packageName);
        }
    }

    public static SavedApp getSelectedApp(Context ctx) {
        List<SavedApp> list = loadSavedApps(ctx);
        String target = getTargetPackage(ctx);
        for (SavedApp a : list) {
            if (a.packageName.equals(target)) return a;
        }
        SavedApp first = list.get(0);
        setTargetPackage(ctx, first.packageName);
        return first;
    }

    public static boolean isSavedAppPackage(Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        for (SavedApp a : loadSavedApps(ctx)) {
            if (a.packageName.equals(pkg)) return true;
        }
        return false;
    }

    public static boolean isAutoShowForTarget(Context ctx) {
        return prefs(ctx).getBoolean(KEY_AUTO_SHOW, false);
    }

    public static void setAutoShowForTarget(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_AUTO_SHOW, on).apply();
    }

    public static boolean isMasterGateOn(Context ctx) {
        return prefs(ctx).getBoolean(KEY_MASTER_GATE, true);
    }

    public static void setMasterGateOn(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_MASTER_GATE, on).apply();
    }

    public static boolean isOverlayEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_OVERLAY_ON, true);
    }

    public static void setOverlayEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_OVERLAY_ON, on).apply();
    }

    public static boolean isHidePucksInPlayMode(Context ctx) {
        return prefs(ctx).getBoolean(KEY_HIDE_PUCKS, false);
    }

    public static void setHidePucksInPlayMode(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_HIDE_PUCKS, on).apply();
    }

    public static boolean isAimDragEnabled(Context ctx) {
        return true;
    }

    public static void setAimDragEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_AIM_DRAG, on).apply();
    }

    public static boolean isVfxEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_VFX_ON, true);
    }

    public static float getWolfAlpha(Context ctx) {
        return OpacitySlider.clamp(prefs(ctx).getFloat(KEY_WOLF_ALPHA, 1f));
    }

    public static void setWolfAlpha(Context ctx, float alpha) {
        prefs(ctx).edit().putFloat(KEY_WOLF_ALPHA, OpacitySlider.clamp(alpha)).apply();
    }

    public static void setVfxEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_VFX_ON, on).apply();
    }

    public static int getVfxBgStyle(Context ctx) {
        return prefs(ctx).getInt(KEY_VFX_BG, 0);
    }

    public static void setVfxBgStyle(Context ctx, int style) {
        prefs(ctx).edit().putInt(KEY_VFX_BG, style).apply();
    }

    public static String getLang(Context ctx) {
        return prefs(ctx).getString(KEY_LANG, "th");
    }

    public static void setLang(Context ctx, String lang) {
        if (!"en".equals(lang) && !"id".equals(lang)) lang = "th";
        prefs(ctx).edit().putString(KEY_LANG, lang).apply();
    }

    public static boolean isCrosshairEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_XH_ON, false);
    }

    public static void setCrosshairEnabled(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_XH_ON, on).apply();
    }

    public static int getCrosshairStyle(Context ctx) {
        return prefs(ctx).getInt(KEY_XH_STYLE, 0);
    }

    public static void setCrosshairStyle(Context ctx, int style) {
        prefs(ctx).edit().putInt(KEY_XH_STYLE, Math.max(0, Math.min(4, style))).apply();
    }

    public static int getCrosshairSize(Context ctx) {
        return prefs(ctx).getInt(KEY_XH_SIZE, 12);
    }

    public static void setCrosshairSize(Context ctx, int sizeDp) {
        prefs(ctx).edit().putInt(KEY_XH_SIZE, Math.max(4, Math.min(36, sizeDp))).apply();
    }

    public static int getCrosshairColor(Context ctx) {
        return prefs(ctx).getInt(KEY_XH_COLOR, 0xFF22C55E);
    }

    public static void setCrosshairColor(Context ctx, int color) {
        prefs(ctx).edit().putInt(KEY_XH_COLOR, color).apply();
    }

    public static float getCrosshairAlpha(Context ctx) {
        return OpacitySlider.clamp(prefs(ctx).getFloat(KEY_XH_ALPHA, 0.92f));
    }

    public static void setCrosshairAlpha(Context ctx, float alpha) {
        prefs(ctx).edit().putFloat(KEY_XH_ALPHA, OpacitySlider.clamp(alpha)).apply();
    }

    public static String getActiveProfileId(Context ctx) {
        return prefs(ctx).getString(KEY_ACTIVE_PROFILE, "prof_1590");
    }

    public static void setActiveProfileId(Context ctx, String id) {
        prefs(ctx).edit().putString(KEY_ACTIVE_PROFILE, id == null ? "" : id).apply();
    }

    public static List<TriggerProfile> loadProfiles(Context ctx) {
        String raw = prefs(ctx).getString(KEY_PROFILES, "");
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                List<TriggerProfile> out = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) out.add(TriggerProfile.fromJson(o));
                }
                if (!out.isEmpty()) {
                    if (ensureNoButtonOverlap(out)) {
                        saveProfiles(ctx, out);
                    }
                    return out;
                }
            } catch (Exception ignored) {
            }
        }

        // Migrate existing user profiles from v6 while separating the 2 default buttons so both show cleanly side-by-side
        float trigX = 0.84f, trigY = 0.18f, tgtX = 0.86f, tgtY = 0.62f;
        int sizeDp = 82;
        try {
            SharedPreferences old = ctx.getApplicationContext().getSharedPreferences(LEGACY_PREF_V6, Context.MODE_PRIVATE);
            String oldJson = old.getString(KEY_PROFILES, "");
            if (oldJson != null && !oldJson.isEmpty()) {
                JSONArray arr = new JSONArray(oldJson);
                List<TriggerProfile> migrated = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) migrated.add(TriggerProfile.fromJson(o));
                }
                if (!migrated.isEmpty()) {
                    TriggerProfile first = migrated.get(0);
                    first.enabled = true;
                    if ("กดค้าง".equals(first.badge)) first.badge = "ยิงคู่";
                    if (migrated.size() >= 2) {
                        TriggerProfile second = migrated.get(1);
                        second.enabled = true;
                        second.color = 0xFFE11D48;
                        if ("สไน".equals(second.badge) || "กดค้าง".equals(second.badge)) second.badge = "สไน 3-1";
                    }
                    ensureNoButtonOverlap(migrated);
                    setHidePucksInPlayMode(ctx, old.getBoolean(KEY_HIDE_PUCKS, false));
                    setAimDragEnabled(ctx, old.getBoolean(KEY_AIM_DRAG, true));
                    saveProfiles(ctx, migrated);
                    setActiveProfileId(ctx, old.getString(KEY_ACTIVE_PROFILE, migrated.get(0).id));
                    return migrated;
                }
            }
        } catch (Exception ignored) {
        }

        List<TriggerProfile> defaults = buildDefaultsFromPayload();
        if (defaults.isEmpty()) {
            defaults = TriggerProfile.createDefaultProfiles(trigX, trigY, tgtX, tgtY, sizeDp);
        }
        saveProfiles(ctx, defaults);
        setActiveProfileId(ctx, defaults.get(0).id);
        return defaults;
    }

    /** Seeds default profiles from server-delivered ROG1 payload on first payload login (replacing old built-in defaults). */
    public static void seedFromPayloadIfEmpty(Context ctx) {
        if (prefs(ctx).getBoolean(KEY_PAYLOAD_SEEDED, false)) {
            String raw = prefs(ctx).getString(KEY_PROFILES, "");
            if (raw != null && !raw.isEmpty()) return;
        }
        List<TriggerProfile> defaults = buildDefaultsFromPayload();
        if (!defaults.isEmpty()) {
            saveProfiles(ctx, defaults);
            setActiveProfileId(ctx, defaults.get(0).id);
            prefs(ctx).edit().putBoolean(KEY_PAYLOAD_SEEDED, true).apply();
        }
    }

    public static List<TriggerProfile> buildDefaultsFromPayload() {
        List<TriggerProfile> out = new ArrayList<>();
        List<PayloadRuntime.DefaultPreset> presets = PayloadRuntime.getDefaultPresets();
        if (presets == null || presets.isEmpty()) return out;
        int[] palette = new int[]{ 0xFF8B5CF6, 0xFFE11D48, 0xFF06B6D4 };
        for (int i = 0; i < presets.size(); i++) {
            PayloadRuntime.DefaultPreset dp = presets.get(i);
            try {
                List<TriggerProfile> imported = ProfileCodec.importFromText(dp.code);
                if (!imported.isEmpty()) {
                    TriggerProfile p = imported.get(0);
                    p.id = "prof_def_" + (i + 1);
                    if (!dp.label.isEmpty()) {
                        p.name = dp.label;
                        p.badge = dp.label;
                    }
                    p.enabled = true;
                    p.color = palette[i % palette.length];
                    out.add(p);
                }
            } catch (Exception ignored) {}
        }
        ensureNoButtonOverlap(out);
        return out;
    }

    /**
     * Ensures no two enabled profile buttons sit stacked on top of each other.
     * Returns true if any button coordinate was nudged apart.
     */
    public static boolean ensureNoButtonOverlap(List<TriggerProfile> list) {
        if (list == null || list.size() < 2) return false;
        boolean changed = false;
        float[][] offsets = new float[][]{
                {-0.13f, 0.00f}, {0.00f, -0.18f}, {0.13f, 0.00f}, {0.00f, 0.18f},
                {-0.13f, -0.18f}, {-0.26f, 0.00f}, {0.13f, -0.18f}, {-0.13f, 0.18f}
        };
        List<TriggerProfile> placed = new ArrayList<>();
        for (TriggerProfile p : list) {
            if (!p.enabled) continue;
            if (overlapsAny(p.triggerX, p.triggerY, placed)) {
                for (float[] off : offsets) {
                    float cx = Math.max(0.08f, Math.min(0.92f, p.triggerX + off[0]));
                    float cy = Math.max(0.12f, Math.min(0.88f, p.triggerY + off[1]));
                    if (!overlapsAny(cx, cy, placed)) {
                        p.triggerX = cx;
                        p.triggerY = cy;
                        changed = true;
                        break;
                    }
                }
            }
            placed.add(p);
        }
        return changed;
    }

    private static boolean overlapsAny(float x, float y, List<TriggerProfile> placed) {
        for (TriggerProfile o : placed) {
            if (Math.abs(x - o.triggerX) < 0.07f && Math.abs(y - o.triggerY) < 0.09f) {
                return true;
            }
        }
        return false;
    }

    public static void saveProfiles(Context ctx, List<TriggerProfile> list) {
        JSONArray arr = new JSONArray();
        for (TriggerProfile p : list) {
            try {
                arr.put(p.toJson());
            } catch (Exception ignored) {
            }
        }
        prefs(ctx).edit().putString(KEY_PROFILES, arr.toString()).apply();
    }

    public static TriggerProfile getActiveProfile(Context ctx, List<TriggerProfile> profiles) {
        if (profiles == null || profiles.isEmpty()) {
            profiles = loadProfiles(ctx);
        }
        String activeId = getActiveProfileId(ctx);
        for (TriggerProfile p : profiles) {
            if (p.id.equals(activeId)) return p;
        }
        setActiveProfileId(ctx, profiles.get(0).id);
        return profiles.get(0);
    }

    // Compatibility aliases
    public static List<TriggerProfile> loadTriggers(Context ctx) {
        return loadProfiles(ctx);
    }

    public static void saveTriggers(Context ctx, List<TriggerProfile> list) {
        saveProfiles(ctx, list);
    }
}

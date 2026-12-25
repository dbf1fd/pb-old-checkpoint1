package com.yorur.pbstealthgecko;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/** Persistent ESP, overlay, aim and turbo settings. Local prefs only. */
public final class EspSettings {
    private static final String PREFS = "pbgecko_esp_settings";

    public static final int[] DISTANCE_STEPS = {0, 50, 100, 150, 200, 250, 300};

    public boolean espEnabled = true;
    public boolean showEnemies = true;
    public boolean showTeam = true;
    public int maxDistance = 0;

    public boolean showBox = true;
    public boolean showHp = true;
    public boolean showName = true;
    public boolean showDist = true;
    public boolean showStatus = true;
    public boolean showGuardStatus = true;

    public int enemyColor = 0xFFFF4040;
    public int teamColor = 0xFF40DC80;
    public boolean dimOffscreen = true;
    public int boxThickness = 2;
    public int opacity = 100;

    public boolean skeletonEnabled = true;
    public int skeletonThickness = 2;

    // Display tab: all default ON, reset restores them to ON.
    public boolean overlayEnabled = true;
    public boolean drawCrosshair = true;
    public boolean aimDrawFov = true;
    public boolean aimShowLock = true;

    // Aim tab: default OFF. Trigger default is the game's fire button; "button" = hold the AIM button.
    public boolean aimEnabled = false;
    public String aimTrigger = "fire";
    public int aimSmooth = 35;
    public boolean aimFovDegMode = true;
    public int aimFovDeg = 8;
    public int aimFovPx = 220;
    public String aimBone = "head";
    public String aimBlock = "";
    public boolean aimVisibleOnly = true;
    public int aimPredictMs = 30;
    public int aimTrack = 100;

    // Button layout tab + panel appearance. Every floating button has its own size/opacity/position.
    public int aimButtonSize = 64;
    public int aimButtonOpacity = 100;
    public int fireButtonSize = 64;
    public int fireButtonOpacity = 100;
    public int trigButtonSize = 64;
    public int trigButtonOpacity = 100;
    public int scopeButtonSize = 64;
    public int scopeButtonOpacity = 100;
    public int noRecoilButtonSize = 64;
    public int noRecoilButtonOpacity = 100;
    public int panelOpacity = 92;
    public int panelColor = 0xFF1C1C20;
    public int panelSize = 0;
    public boolean showPanelIcon = true;

    // Assist tab: FIRE + TRIG floating buttons; TURBO features are always-on toggles.
    public boolean autoFireEnabled = false;
    public String autoFireGun = "primary";
    public int fireGunDelayMs = 100;
    public boolean triggerEnabled = false;
    public boolean scopeEnabled = false;
    public boolean noRecoilEnabled = false;
    public int noRecoilMs1 = 1;
    public int noRecoilMs2 = 5;
    public int noRecoilMs3 = 90;
    public int noRecoilProfileIndex = 0;
    // Drag starting on an assist button scrolls the page (default); per-button combined: global && per-button.
    public boolean allowScrollWhileAssist = true;
    public boolean aimAllowScroll = true;
    public boolean fireAllowScroll = true;
    public boolean scopeAllowScroll = true;
    public boolean noRecoilAllowScroll = true;
    public boolean trigAllowScroll = true;
    public boolean turboFastReload = false;
    public boolean turboFastSwitch = false;
    public boolean turboNoRecoil = false;
    public boolean turboNoSpread = false;
    public int turboReloadPct = 80;
    public int turboSwapPct = 85;
    public int turboRecoilPct = 85;
    public int turboSpreadPct = 85;

    // Performance / gyro: both default ON (high-refresh request + native gyro fallback bridge).
    public boolean unlockHighRefresh = true;
    public boolean gyroFallback = true;

    public static final class NoRecoilProfile {
        public String name;
        public int ms1;
        public int ms2;
        public int ms3;

        public NoRecoilProfile(String name, int ms1, int ms2, int ms3) {
            this.name = name == null ? "" : name;
            this.ms1 = ms1;
            this.ms2 = ms2;
            this.ms3 = ms3;
        }
    }

    public final ArrayList<NoRecoilProfile> noRecoilProfiles = new ArrayList<>();

    public void ensureNoRecoilProfiles() {
        if (noRecoilProfiles.isEmpty()) {
            noRecoilProfiles.add(new NoRecoilProfile("ค่าเริ่มต้น", noRecoilMs1, noRecoilMs2, noRecoilMs3));
        }
        noRecoilProfileIndex = clamp(noRecoilProfileIndex, 0, noRecoilProfiles.size() - 1);
    }

    public void selectNoRecoilProfile(int idx) {
        ensureNoRecoilProfiles();
        noRecoilProfileIndex = clamp(idx, 0, noRecoilProfiles.size() - 1);
        NoRecoilProfile p = noRecoilProfiles.get(noRecoilProfileIndex);
        noRecoilMs1 = clamp(p.ms1, 1, 500);
        noRecoilMs2 = clamp(p.ms2, 1, 500);
        noRecoilMs3 = clamp(p.ms3, 1, 2000);
    }

    public void addNoRecoilProfile(String name) {
        ensureNoRecoilProfiles();
        String nm = name == null ? "" : name.trim();
        if (nm.isEmpty()) nm = "โปรไฟล์ " + (noRecoilProfiles.size() + 1);
        noRecoilProfiles.add(new NoRecoilProfile(nm, noRecoilMs1, noRecoilMs2, noRecoilMs3));
        noRecoilProfileIndex = noRecoilProfiles.size() - 1;
    }

    public void renameNoRecoilProfile(int idx, String name) {
        ensureNoRecoilProfiles();
        int i = clamp(idx, 0, noRecoilProfiles.size() - 1);
        String nm = name == null ? "" : name.trim();
        if (!nm.isEmpty()) noRecoilProfiles.get(i).name = nm;
    }

    public boolean deleteNoRecoilProfile(int idx) {
        ensureNoRecoilProfiles();
        if (noRecoilProfiles.size() <= 1) return false;
        int i = clamp(idx, 0, noRecoilProfiles.size() - 1);
        noRecoilProfiles.remove(i);
        if (i < noRecoilProfileIndex) noRecoilProfileIndex--;
        selectNoRecoilProfile(noRecoilProfileIndex);
        return true;
    }

    public static EspSettings load(Context context) {
        try {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        EspSettings s = new EspSettings();
        s.espEnabled = p.getBoolean("espEnabled", s.espEnabled);
        s.showEnemies = p.getBoolean("showEnemies", s.showEnemies);
        s.showTeam = p.getBoolean("showTeam", s.showTeam);
        s.maxDistance = clamp(p.getInt("maxDistance", s.maxDistance), 0, 300);
        s.showBox = p.getBoolean("showBox", s.showBox);
        s.showHp = p.getBoolean("showHp", s.showHp);
        s.showName = p.getBoolean("showName", s.showName);
        s.showDist = p.getBoolean("showDist", s.showDist);
        s.showStatus = p.getBoolean("showStatus", s.showStatus);
        s.showGuardStatus = p.getBoolean("showGuardStatus", s.showGuardStatus);
        s.enemyColor = p.getInt("enemyColor", s.enemyColor);
        s.teamColor = p.getInt("teamColor", s.teamColor);
        s.dimOffscreen = p.getBoolean("dimOffscreen", s.dimOffscreen);
        s.boxThickness = clamp(p.getInt("boxThickness", s.boxThickness), 1, 3);
        s.opacity = clamp(p.getInt("opacity", s.opacity), 50, 100);
        s.skeletonEnabled = p.getBoolean("skeletonEnabled", s.skeletonEnabled);
        s.skeletonThickness = clamp(p.getInt("skeletonThickness", s.skeletonThickness), 1, 3);

        s.overlayEnabled = p.getBoolean("overlayEnabled", s.overlayEnabled);
        s.drawCrosshair = p.getBoolean("drawCrosshair", s.drawCrosshair);
        s.aimDrawFov = p.getBoolean("aimDrawFov", s.aimDrawFov);
        s.aimShowLock = p.getBoolean("aimShowLock", s.aimShowLock);

        s.aimEnabled = p.getBoolean("aimEnabled", s.aimEnabled);
        String aimTrig = p.getString("aimTrigger", s.aimTrigger);
        s.aimTrigger = "button".equals(aimTrig) ? "button" : "fire";
        s.aimSmooth = clamp(p.getInt("aimSmooth", s.aimSmooth), 1, 100);
        s.aimFovDegMode = p.getBoolean("aimFovDegMode", s.aimFovDegMode);
        s.aimFovDeg = clamp(p.getInt("aimFovDeg", s.aimFovDeg), 1, 180);
        s.aimFovPx = clamp(p.getInt("aimFovPx", s.aimFovPx), 10, 1400);
        String bone = p.getString("aimBone", s.aimBone);
        if (bone != null && !bone.isEmpty()) s.aimBone = bone;
        s.aimBlock = p.getString("aimBlock", s.aimBlock);
        if (s.aimBlock == null) s.aimBlock = "";
        s.aimVisibleOnly = p.getBoolean("aimVisibleOnly", s.aimVisibleOnly);
        s.aimPredictMs = clamp(p.getInt("aimPredictMs", s.aimPredictMs), 0, 250);
        s.aimTrack = clamp(p.getInt("aimTrack", s.aimTrack), 0, 150);

        s.aimButtonSize = clamp(p.getInt("aimButtonSize", s.aimButtonSize), 44, 96);
        s.aimButtonOpacity = clamp(p.getInt("aimButtonOpacity", s.aimButtonOpacity), 30, 100);
        s.fireButtonSize = clamp(p.getInt("fireButtonSize", s.fireButtonSize), 44, 96);
        s.fireButtonOpacity = clamp(p.getInt("fireButtonOpacity", s.fireButtonOpacity), 30, 100);
        s.trigButtonSize = clamp(p.getInt("trigButtonSize", s.trigButtonSize), 44, 96);
        s.trigButtonOpacity = clamp(p.getInt("trigButtonOpacity", s.trigButtonOpacity), 30, 100);
        s.panelOpacity = clamp(p.getInt("panelOpacity", s.panelOpacity), 40, 100);
        s.panelColor = p.getInt("panelColor", s.panelColor);
        s.panelSize = clamp(p.getInt("panelSize", s.panelSize), 0, 2);
        s.showPanelIcon = p.getBoolean("showPanelIcon", s.showPanelIcon);

        s.autoFireEnabled = p.getBoolean("autoFireEnabled", s.autoFireEnabled);
        String gun = p.getString("autoFireGun", s.autoFireGun);
        s.autoFireGun = "secondary".equals(gun) ? "secondary" : "primary";
        s.fireGunDelayMs = clamp(p.getInt("fireGunDelayMs", s.fireGunDelayMs), -2000, 2000);
        s.triggerEnabled = p.getBoolean("triggerEnabled", s.triggerEnabled);
        s.scopeEnabled = p.getBoolean("scopeEnabled", s.scopeEnabled);
        s.noRecoilEnabled = p.getBoolean("noRecoilEnabled", s.noRecoilEnabled);
        s.allowScrollWhileAssist = p.getBoolean("allowScrollWhileAssist", s.allowScrollWhileAssist);
        s.aimAllowScroll = p.getBoolean("aimAllowScroll", s.aimAllowScroll);
        s.fireAllowScroll = p.getBoolean("fireAllowScroll", s.fireAllowScroll);
        s.scopeAllowScroll = p.getBoolean("scopeAllowScroll", s.scopeAllowScroll);
        s.noRecoilAllowScroll = p.getBoolean("noRecoilAllowScroll", s.noRecoilAllowScroll);
        s.trigAllowScroll = p.getBoolean("trigAllowScroll", s.trigAllowScroll);
        s.noRecoilMs1 = clamp(p.getInt("noRecoilMs1", s.noRecoilMs1), 1, 500);
        s.noRecoilMs2 = clamp(p.getInt("noRecoilMs2", s.noRecoilMs2), 1, 500);
        s.noRecoilMs3 = clamp(p.getInt("noRecoilMs3", s.noRecoilMs3), 1, 2000);
        String pj = p.getString("noRecoilProfiles", "");
        if (pj != null && !pj.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(pj);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String nm = o.optString("name", "");
                    if (nm.isEmpty()) nm = "โปรไฟล์ " + (s.noRecoilProfiles.size() + 1);
                    s.noRecoilProfiles.add(new NoRecoilProfile(nm,
                            clamp(o.optInt("ms1", 1), 1, 500),
                            clamp(o.optInt("ms2", 5), 1, 500),
                            clamp(o.optInt("ms3", 90), 1, 2000)));
                }
            } catch (Throwable ignored) {
            }
        }
        s.noRecoilProfileIndex = p.getInt("noRecoilProfileIndex", 0);
        s.ensureNoRecoilProfiles();
        s.selectNoRecoilProfile(s.noRecoilProfileIndex);
        s.turboFastReload = p.getBoolean("turboFastReload", s.turboFastReload);
        s.turboFastSwitch = p.getBoolean("turboFastSwitch", s.turboFastSwitch);
        s.turboNoRecoil = p.getBoolean("turboNoRecoil", s.turboNoRecoil);
        s.turboNoSpread = p.getBoolean("turboNoSpread", s.turboNoSpread);
        s.turboReloadPct = clamp(p.getInt("turboReloadPct", s.turboReloadPct), 0, 90);
        s.turboSwapPct = clamp(p.getInt("turboSwapPct", s.turboSwapPct), 0, 90);
        s.turboRecoilPct = clamp(p.getInt("turboRecoilPct", s.turboRecoilPct), 0, 100);
        s.turboSpreadPct = clamp(p.getInt("turboSpreadPct", s.turboSpreadPct), 0, 100);
        s.unlockHighRefresh = p.getBoolean("unlockHighRefresh", s.unlockHighRefresh);
        s.gyroFallback = p.getBoolean("gyroFallback", s.gyroFallback);
        if (!p.getBoolean("guardSafeDefaults", false)) {
            s.autoFireEnabled = false;
            s.triggerEnabled = false;
            s.scopeEnabled = false;
            s.noRecoilEnabled = false;
            s.turboFastReload = false;
            s.turboFastSwitch = false;
            s.turboNoRecoil = false;
            s.turboNoSpread = false;
            p.edit().putBoolean("guardSafeDefaults", true).apply();
        }
        return s;
        } catch (Throwable e) {
            return new EspSettings();
        }
    }

    public void save(Context context) {
        ensureNoRecoilProfiles();
        NoRecoilProfile active = noRecoilProfiles.get(noRecoilProfileIndex);
        active.ms1 = clamp(noRecoilMs1, 1, 500);
        active.ms2 = clamp(noRecoilMs2, 1, 500);
        active.ms3 = clamp(noRecoilMs3, 1, 2000);
        JSONArray arr = new JSONArray();
        for (int i = 0; i < noRecoilProfiles.size(); i++) {
            NoRecoilProfile pr = noRecoilProfiles.get(i);
            try {
                JSONObject o = new JSONObject();
                o.put("name", pr.name);
                o.put("ms1", pr.ms1);
                o.put("ms2", pr.ms2);
                o.put("ms3", pr.ms3);
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("espEnabled", espEnabled)
                .putBoolean("showEnemies", showEnemies)
                .putBoolean("showTeam", showTeam)
                .putInt("maxDistance", maxDistance)
                .putBoolean("showBox", showBox)
                .putBoolean("showHp", showHp)
                .putBoolean("showName", showName)
                .putBoolean("showDist", showDist)
                .putBoolean("showStatus", showStatus)
                .putBoolean("showGuardStatus", showGuardStatus)
                .putInt("enemyColor", enemyColor)
                .putInt("teamColor", teamColor)
                .putBoolean("dimOffscreen", dimOffscreen)
                .putInt("boxThickness", boxThickness)
                .putInt("opacity", opacity)
                .putBoolean("skeletonEnabled", skeletonEnabled)
                .putInt("skeletonThickness", skeletonThickness)
                .putBoolean("overlayEnabled", overlayEnabled)
                .putBoolean("drawCrosshair", drawCrosshair)
                .putBoolean("aimDrawFov", aimDrawFov)
                .putBoolean("aimShowLock", aimShowLock)
                .putBoolean("aimEnabled", aimEnabled)
                .putString("aimTrigger", aimTrigger)
                .putInt("aimSmooth", aimSmooth)
                .putBoolean("aimFovDegMode", aimFovDegMode)
                .putInt("aimFovDeg", aimFovDeg)
                .putInt("aimFovPx", aimFovPx)
                .putString("aimBone", aimBone)
                .putString("aimBlock", aimBlock)
                .putBoolean("aimVisibleOnly", aimVisibleOnly)
                .putInt("aimPredictMs", aimPredictMs)
                .putInt("aimTrack", aimTrack)
                .putInt("aimButtonSize", aimButtonSize)
                .putInt("aimButtonOpacity", aimButtonOpacity)
                .putInt("fireButtonSize", fireButtonSize)
                .putInt("fireButtonOpacity", fireButtonOpacity)
                .putInt("trigButtonSize", trigButtonSize)
                .putInt("trigButtonOpacity", trigButtonOpacity)
                .putInt("scopeButtonSize", scopeButtonSize)
                .putInt("scopeButtonOpacity", scopeButtonOpacity)
                .putInt("noRecoilButtonSize", noRecoilButtonSize)
                .putInt("noRecoilButtonOpacity", noRecoilButtonOpacity)
                .putInt("panelOpacity", panelOpacity)
                .putInt("panelColor", panelColor)
                .putInt("panelSize", panelSize)
                .putBoolean("showPanelIcon", showPanelIcon)
                .putBoolean("autoFireEnabled", autoFireEnabled)
                .putString("autoFireGun", autoFireGun)
                .putInt("fireGunDelayMs", fireGunDelayMs)
                .putBoolean("triggerEnabled", triggerEnabled)
                .putBoolean("scopeEnabled", scopeEnabled)
                .putBoolean("noRecoilEnabled", noRecoilEnabled)
                .putBoolean("allowScrollWhileAssist", allowScrollWhileAssist)
                .putBoolean("aimAllowScroll", aimAllowScroll)
                .putBoolean("fireAllowScroll", fireAllowScroll)
                .putBoolean("scopeAllowScroll", scopeAllowScroll)
                .putBoolean("noRecoilAllowScroll", noRecoilAllowScroll)
                .putBoolean("trigAllowScroll", trigAllowScroll)
                .putInt("noRecoilMs1", noRecoilMs1)
                .putInt("noRecoilMs2", noRecoilMs2)
                .putInt("noRecoilMs3", noRecoilMs3)
                .putInt("noRecoilProfileIndex", noRecoilProfileIndex)
                .putString("noRecoilProfiles", arr.toString())
                .putBoolean("turboFastReload", turboFastReload)
                .putBoolean("turboFastSwitch", turboFastSwitch)
                .putBoolean("turboNoRecoil", turboNoRecoil)
                .putBoolean("turboNoSpread", turboNoSpread)
                .putInt("turboReloadPct", turboReloadPct)
                .putInt("turboSwapPct", turboSwapPct)
                .putInt("turboRecoilPct", turboRecoilPct)
                .putInt("turboSpreadPct", turboSpreadPct)
                .putBoolean("unlockHighRefresh", unlockHighRefresh)
                .putBoolean("gyroFallback", gyroFallback)
                .apply();
    }

    public void reset() {
        EspSettings d = new EspSettings();
        espEnabled = d.espEnabled;
        showEnemies = d.showEnemies;
        showTeam = d.showTeam;
        maxDistance = d.maxDistance;
        showBox = d.showBox;
        showHp = d.showHp;
        showName = d.showName;
        showDist = d.showDist;
        showStatus = d.showStatus;
        showGuardStatus = d.showGuardStatus;
        enemyColor = d.enemyColor;
        teamColor = d.teamColor;
        dimOffscreen = d.dimOffscreen;
        boxThickness = d.boxThickness;
        opacity = d.opacity;
        skeletonEnabled = d.skeletonEnabled;
        skeletonThickness = d.skeletonThickness;
        overlayEnabled = d.overlayEnabled;
        drawCrosshair = d.drawCrosshair;
        aimDrawFov = d.aimDrawFov;
        aimShowLock = d.aimShowLock;
        aimEnabled = d.aimEnabled;
        aimTrigger = d.aimTrigger;
        aimSmooth = d.aimSmooth;
        aimFovDegMode = d.aimFovDegMode;
        aimFovDeg = d.aimFovDeg;
        aimFovPx = d.aimFovPx;
        aimBone = d.aimBone;
        aimBlock = d.aimBlock;
        aimVisibleOnly = d.aimVisibleOnly;
        aimPredictMs = d.aimPredictMs;
        aimTrack = d.aimTrack;
        aimButtonSize = d.aimButtonSize;
        aimButtonOpacity = d.aimButtonOpacity;
        fireButtonSize = d.fireButtonSize;
        fireButtonOpacity = d.fireButtonOpacity;
        trigButtonSize = d.trigButtonSize;
        trigButtonOpacity = d.trigButtonOpacity;
        scopeButtonSize = d.scopeButtonSize;
        scopeButtonOpacity = d.scopeButtonOpacity;
        noRecoilButtonSize = d.noRecoilButtonSize;
        noRecoilButtonOpacity = d.noRecoilButtonOpacity;
        panelOpacity = d.panelOpacity;
        panelColor = d.panelColor;
        panelSize = d.panelSize;
        showPanelIcon = d.showPanelIcon;
        autoFireEnabled = d.autoFireEnabled;
        autoFireGun = d.autoFireGun;
        fireGunDelayMs = d.fireGunDelayMs;
        triggerEnabled = d.triggerEnabled;
        scopeEnabled = d.scopeEnabled;
        noRecoilEnabled = d.noRecoilEnabled;
        allowScrollWhileAssist = d.allowScrollWhileAssist;
        aimAllowScroll = d.aimAllowScroll;
        fireAllowScroll = d.fireAllowScroll;
        scopeAllowScroll = d.scopeAllowScroll;
        noRecoilAllowScroll = d.noRecoilAllowScroll;
        trigAllowScroll = d.trigAllowScroll;
        noRecoilMs1 = d.noRecoilMs1;
        noRecoilMs2 = d.noRecoilMs2;
        noRecoilMs3 = d.noRecoilMs3;
        noRecoilProfiles.clear();
        noRecoilProfiles.add(new NoRecoilProfile("ค่าเริ่มต้น", noRecoilMs1, noRecoilMs2, noRecoilMs3));
        noRecoilProfileIndex = 0;
        turboFastReload = d.turboFastReload;
        turboFastSwitch = d.turboFastSwitch;
        turboNoRecoil = d.turboNoRecoil;
        turboNoSpread = d.turboNoSpread;
        turboReloadPct = d.turboReloadPct;
        turboSwapPct = d.turboSwapPct;
        turboRecoilPct = d.turboRecoilPct;
        turboSpreadPct = d.turboSpreadPct;
        unlockHighRefresh = d.unlockHighRefresh;
        gyroFallback = d.gyroFallback;
    }

    public static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static int nextDistance(int current, int dir) {
        int idx = 0;
        for (int i = 0; i < DISTANCE_STEPS.length; i++) {
            if (DISTANCE_STEPS[i] == current) { idx = i; break; }
        }
        idx = clamp(idx + dir, 0, DISTANCE_STEPS.length - 1);
        return DISTANCE_STEPS[idx];
    }

    public static String distanceLabel(int meters) {
        return meters <= 0 ? "ไม่จำกัด" : meters + " ม.";
    }
}

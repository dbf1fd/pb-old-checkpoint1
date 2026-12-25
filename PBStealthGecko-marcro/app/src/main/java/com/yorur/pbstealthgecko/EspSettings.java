package com.yorur.pbstealthgecko;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/** Persistent ASSIST, crosshair and panel settings. Local prefs only. */
public final class EspSettings {
    private static final String PREFS = "pbgecko_esp_settings";

    public boolean drawCrosshair = true;

    // Every floating button has its own size/opacity/position.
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
    // Request the display's max refresh mode while in game (unlock FPS above 60Hz).
    public boolean unlockHighRefresh = true;

    // ASSIST tab: FIRE + TRIG floating buttons.
    public boolean autoFireEnabled = true;
    public String autoFireGun = "primary";
    public int fireGunDelayMs = 100;
    public boolean triggerEnabled = true;
    public boolean scopeEnabled = true;
    // NORECOIL: tap = one shot; hold = cycle (press ms1 -> release -> ms2 -> press ms3 -> release -> repeat)
    public boolean noRecoilEnabled = true;
    // true = drag starting on an assist button scrolls the page (default); false = button swallows the gesture
    public boolean allowScrollWhileAssist = true;
    // Per-button hold+drag scroll (combined with allowScrollWhileAssist: effective = global && per-button)
    public boolean fireAllowScroll = true;
    public boolean scopeAllowScroll = true;
    public boolean noRecoilAllowScroll = true;
    public boolean trigAllowScroll = true;
    public int noRecoilMs1 = 1;
    public int noRecoilMs2 = 5;
    public int noRecoilMs3 = 90;
    public int noRecoilProfileIndex = 0;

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
            s.drawCrosshair = p.getBoolean("drawCrosshair", s.drawCrosshair);
            s.fireButtonSize = clamp(p.getInt("fireButtonSize", s.fireButtonSize), 44, 96);
            s.fireButtonOpacity = clamp(p.getInt("fireButtonOpacity", s.fireButtonOpacity), 30, 100);
            s.trigButtonSize = clamp(p.getInt("trigButtonSize", s.trigButtonSize), 44, 96);
            s.trigButtonOpacity = clamp(p.getInt("trigButtonOpacity", s.trigButtonOpacity), 30, 100);
            s.scopeButtonSize = clamp(p.getInt("scopeButtonSize", s.scopeButtonSize), 44, 96);
            s.scopeButtonOpacity = clamp(p.getInt("scopeButtonOpacity", s.scopeButtonOpacity), 30, 100);
            s.noRecoilButtonSize = clamp(p.getInt("noRecoilButtonSize", s.noRecoilButtonSize), 44, 96);
            s.noRecoilButtonOpacity = clamp(p.getInt("noRecoilButtonOpacity", s.noRecoilButtonOpacity), 30, 100);
            s.panelOpacity = clamp(p.getInt("panelOpacity", s.panelOpacity), 40, 100);
            s.panelColor = p.getInt("panelColor", s.panelColor);
            s.panelSize = clamp(p.getInt("panelSize", s.panelSize), 0, 2);
            s.showPanelIcon = p.getBoolean("showPanelIcon", s.showPanelIcon);
            s.unlockHighRefresh = p.getBoolean("unlockHighRefresh", s.unlockHighRefresh);
            s.autoFireEnabled = p.getBoolean("autoFireEnabled", s.autoFireEnabled);
            String gun = p.getString("autoFireGun", s.autoFireGun);
            s.autoFireGun = "secondary".equals(gun) ? "secondary" : "primary";
            s.fireGunDelayMs = clamp(p.getInt("fireGunDelayMs", s.fireGunDelayMs), -2000, 2000);
            s.triggerEnabled = p.getBoolean("triggerEnabled", s.triggerEnabled);
            s.scopeEnabled = p.getBoolean("scopeEnabled", s.scopeEnabled);
            s.noRecoilEnabled = p.getBoolean("noRecoilEnabled", s.noRecoilEnabled);
            s.allowScrollWhileAssist = p.getBoolean("allowScrollWhileAssist", s.allowScrollWhileAssist);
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
                .putBoolean("drawCrosshair", drawCrosshair)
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
                .putBoolean("unlockHighRefresh", unlockHighRefresh)
                .putBoolean("autoFireEnabled", autoFireEnabled)
                .putString("autoFireGun", autoFireGun)
                .putInt("fireGunDelayMs", fireGunDelayMs)
                .putBoolean("triggerEnabled", triggerEnabled)
                .putBoolean("scopeEnabled", scopeEnabled)
                .putBoolean("noRecoilEnabled", noRecoilEnabled)
                .putBoolean("allowScrollWhileAssist", allowScrollWhileAssist)
                .putBoolean("fireAllowScroll", fireAllowScroll)
                .putBoolean("scopeAllowScroll", scopeAllowScroll)
                .putBoolean("noRecoilAllowScroll", noRecoilAllowScroll)
                .putBoolean("trigAllowScroll", trigAllowScroll)
                .putInt("noRecoilMs1", noRecoilMs1)
                .putInt("noRecoilMs2", noRecoilMs2)
                .putInt("noRecoilMs3", noRecoilMs3)
                .putInt("noRecoilProfileIndex", noRecoilProfileIndex)
                .putString("noRecoilProfiles", arr.toString())
                .apply();
    }

    public void reset() {
        EspSettings d = new EspSettings();
        drawCrosshair = d.drawCrosshair;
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
        unlockHighRefresh = d.unlockHighRefresh;
        autoFireEnabled = d.autoFireEnabled;
        autoFireGun = d.autoFireGun;
        fireGunDelayMs = d.fireGunDelayMs;
        triggerEnabled = d.triggerEnabled;
        scopeEnabled = d.scopeEnabled;
        noRecoilEnabled = d.noRecoilEnabled;
        allowScrollWhileAssist = d.allowScrollWhileAssist;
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
    }

    public static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}

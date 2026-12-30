package com.yorur.rogmacrogecko;

import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * A complete Macro Profile containing:
 * - Trigger button placement & size
 * - Mode (HOLD Loop / ONCE Single-shot / TOGGLE Loop) + loop gap
 * - Named draggable screen TargetPoints (e.g. "ยิง", "3", "1")
 * - Ordered MacroStep timeline (TAP / DOWN / UP / SLEEP) referencing those TargetPoints
 */
public class TriggerProfile {
    public static final int MODE_ONCE = 0;
    public static final int MODE_HOLD_REPEAT = 1;
    public static final int MODE_TOGGLE_LOOP = 2;

    public static final int STYLE_ROG_RING = 0;
    public static final int STYLE_GLASS = 1;
    public static final int STYLE_HEX = 2;
    public static final int STYLE_PILL = 3;
    public static final int STYLE_GHOST = 4;

    public String id;
    public String name;
    public String badge;
    public boolean enabled = true;
    public boolean showButton = true;
    public float triggerX = 0.24f;
    public float triggerY = 0.20f;
    public float targetX = 0.86f; // Primary target shortcut kept in sync with targets.get(0)
    public float targetY = 0.62f;
    public int sizeDp = 76;
    public float alpha = 0.90f;
    public int color = 0xFF8B5CF6;
    public int buttonStyle = STYLE_ROG_RING;
    public int mode = MODE_HOLD_REPEAT;
    public long repeatGapMs = 5L;
    public int hardwareKey = KeyEvent.KEYCODE_VOLUME_UP;
    public boolean blockWhenSecondaryHeld = false;

    public List<TargetPoint> targets = new ArrayList<>();
    public List<MacroStep> steps = new ArrayList<>();

    public TriggerProfile(String id, String name, String badge) {
        this.id = id;
        this.name = name;
        this.badge = badge;
    }

    public void ensureTargetsValid() {
        if (targets.isEmpty()) {
            targets.add(new TargetPoint("p1", "ยิง", TargetPoint.PALETTE[0], targetX, targetY));
        } else {
            targetX = targets.get(0).x;
            targetY = targets.get(0).y;
        }
    }

    public TargetPoint findTarget(String targetId) {
        ensureTargetsValid();
        if (targetId != null) {
            for (TargetPoint tp : targets) {
                if (tp.id.equals(targetId)) return tp;
            }
        }
        return targets.get(0);
    }

    public int targetIndexOf(String targetId) {
        ensureTargetsValid();
        if (targetId != null) {
            for (int i = 0; i < targets.size(); i++) {
                if (targets.get(i).id.equals(targetId)) return i;
            }
        }
        return 0;
    }

    public TargetPoint addNewTarget() {
        ensureTargetsValid();
        int n = targets.size() + 1;
        String newId = "p" + (System.currentTimeMillis() % 100000L) + "_" + n;
        String label = String.valueOf(n);
        int col = TargetPoint.PALETTE[(n - 1) % TargetPoint.PALETTE.length];
        float nx = Math.max(0.20f, Math.min(0.88f, 0.72f - (n - 2) * 0.11f));
        float ny = Math.max(0.20f, Math.min(0.86f, 0.78f - ((n % 2) * 0.12f)));
        TargetPoint tp = new TargetPoint(newId, label, col, nx, ny);
        targets.add(tp);
        return tp;
    }

    public String modeLabel() {
        switch (mode) {
            case MODE_HOLD_REPEAT: return "กดค้างวน ปล่อยหยุด";
            case MODE_TOGGLE_LOOP: return "แตะเริ่ม/หยุด";
            default: return "กด 1 ครั้ง";
        }
    }

    public boolean isLoopMode() {
        return mode == MODE_HOLD_REPEAT || mode == MODE_TOGGLE_LOOP;
    }

    public String hardwareKeyLabel() {
        if (hardwareKey == KeyEvent.KEYCODE_VOLUME_UP) return "Vol+";
        if (hardwareKey == KeyEvent.KEYCODE_VOLUME_DOWN) return "Vol-";
        return "จออย่างเดียว";
    }

    public boolean isPureMoveLoop() {
        if (steps == null || steps.isEmpty()) return false;
        boolean hasMove = false;
        for (MacroStep s : steps) {
            if (s.type == MacroStep.Type.MOVE_REL) hasMove = true;
            else if (s.type != MacroStep.Type.SLEEP) return false;
        }
        return hasMove;
    }

    public long totalDurationMs() {
        long sum = 0L;
        for (MacroStep s : steps) {
            if (s.type == MacroStep.Type.TAP || s.type == MacroStep.Type.SLEEP || s.type == MacroStep.Type.SWIPE || s.type == MacroStep.Type.MOVE_REL) {
                sum += Math.max(1L, s.durationMs);
            }
        }
        return sum;
    }

    public String summaryLine() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) sb.append(" → ");
            MacroStep s = steps.get(i);
            if (s.type == MacroStep.Type.SLEEP) {
                sb.append(s.durationMs).append("ms");
            } else {
                String lbl = findTarget(s.targetId).label;
                if (s.type == MacroStep.Type.TAP) sb.append(lbl).append("(").append(s.durationMs).append("ms)");
                else if (s.type == MacroStep.Type.DOWN) sb.append(lbl).append("▼");
                else if (s.type == MacroStep.Type.UP) sb.append(lbl).append("▲");
                else sb.append(s.describe());
            }
        }
        return sb.length() > 0 ? sb.toString() : "ว่าง";
    }

    public JSONObject toJson() throws JSONException {
        ensureTargetsValid();
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("badge", badge);
        o.put("enabled", enabled);
        o.put("showButton", showButton);
        o.put("triggerX", triggerX);
        o.put("triggerY", triggerY);
        o.put("targetX", targets.get(0).x);
        o.put("targetY", targets.get(0).y);
        o.put("sizeDp", sizeDp);
        o.put("alpha", alpha);
        o.put("color", color);
        o.put("buttonStyle", buttonStyle);
        o.put("mode", mode);
        o.put("repeatGapMs", repeatGapMs);
        o.put("hardwareKey", hardwareKey);
        o.put("blockWhenSecondaryHeld", blockWhenSecondaryHeld);

        JSONArray tArr = new JSONArray();
        for (TargetPoint tp : targets) tArr.put(tp.toJson());
        o.put("targets", tArr);

        JSONArray sArr = new JSONArray();
        for (MacroStep s : steps) sArr.put(s.toJson());
        o.put("steps", sArr);
        return o;
    }

    public static TriggerProfile fromJson(JSONObject o) {
        TriggerProfile p = new TriggerProfile(
                o.optString("id", "prof_" + System.currentTimeMillis()),
                o.optString("name", "โปรไฟล์"),
                o.optString("badge", "กดค้าง")
        );
        p.enabled = o.optBoolean("enabled", true);
        p.showButton = o.optBoolean("showButton", true);
        p.triggerX = clamp01((float) o.optDouble("triggerX", 0.24));
        p.triggerY = clamp01((float) o.optDouble("triggerY", 0.20));
        p.targetX = clamp01((float) o.optDouble("targetX", 0.86));
        p.targetY = clamp01((float) o.optDouble("targetY", 0.62));
        p.sizeDp = Math.max(44, Math.min(130, o.optInt("sizeDp", 76)));
        p.alpha = OpacitySlider.clamp((float) o.optDouble("alpha", 0.90));
        p.color = o.optInt("color", 0xFF8B5CF6);
        p.buttonStyle = Math.max(STYLE_ROG_RING, Math.min(STYLE_GHOST, o.optInt("buttonStyle", STYLE_ROG_RING)));
        p.mode = o.optInt("mode", MODE_HOLD_REPEAT);
        p.repeatGapMs = Math.max(1L, o.optLong("repeatGapMs", 5L));
        p.hardwareKey = o.optInt("hardwareKey", KeyEvent.KEYCODE_VOLUME_UP);
        p.blockWhenSecondaryHeld = o.optBoolean("blockWhenSecondaryHeld", false);

        JSONArray tArr = o.optJSONArray("targets");
        if (tArr != null) {
            for (int i = 0; i < tArr.length(); i++) {
                JSONObject to = tArr.optJSONObject(i);
                if (to != null) p.targets.add(TargetPoint.fromJson(to));
            }
        }
        p.ensureTargetsValid();

        JSONArray sArr = o.optJSONArray("steps");
        if (sArr != null) {
            for (int i = 0; i < sArr.length(); i++) {
                JSONObject so = sArr.optJSONObject(i);
                if (so != null) p.steps.add(MacroStep.fromJson(so));
            }
        }
        return p;
    }

    private static float clamp01(float v) {
        return Math.max(0.02f, Math.min(0.98f, v));
    }

    public static TriggerProfile createDefaultDoubleShot(float savedTrigX, float savedTrigY, float savedTgtX, float savedTgtY, int savedSizeDp) {
        TriggerProfile p1 = new TriggerProfile("prof_1590", "ยิงคู่ 1/5/90", "ยิงคู่");
        p1.enabled = true;
        p1.triggerX = savedTrigX;
        p1.triggerY = savedTrigY;
        p1.sizeDp = savedSizeDp;
        p1.color = 0xFF8B5CF6;
        p1.mode = MODE_HOLD_REPEAT;
        p1.repeatGapMs = 5L;
        p1.targets.add(new TargetPoint("p1", "ยิง", TargetPoint.PALETTE[0], savedTgtX, savedTgtY));
        p1.steps.add(MacroStep.tap("p1", 1));
        p1.steps.add(MacroStep.sleep(5));
        p1.steps.add(MacroStep.tap("p1", 90));
        p1.ensureTargetsValid();
        return p1;
    }

    public static TriggerProfile createDefaultSniper31(float savedTrigX, float savedTrigY, float savedTgtX, float savedTgtY, int savedSizeDp) {
        TriggerProfile p2 = new TriggerProfile("prof_qs31", "สลับสไน 3-1", "สไน 3-1");
        p2.enabled = true;
        // Offset horizontally from Profile 1 so both buttons appear cleanly side-by-side without overlapping
        p2.triggerX = savedTrigX > 0.50f ? Math.max(0.10f, savedTrigX - 0.14f) : Math.min(0.90f, savedTrigX + 0.14f);
        p2.triggerY = savedTrigY;
        p2.sizeDp = savedSizeDp;
        p2.color = 0xFFE11D48;
        p2.mode = MODE_HOLD_REPEAT;
        p2.repeatGapMs = 5L;
        p2.targets.add(new TargetPoint("p1", "ยิง", TargetPoint.PALETTE[0], savedTgtX, savedTgtY));
        p2.targets.add(new TargetPoint("p3", "3", TargetPoint.PALETTE[1], 0.68f, 0.84f));
        p2.targets.add(new TargetPoint("p2", "1", TargetPoint.PALETTE[2], 0.56f, 0.84f));
        p2.steps.add(MacroStep.tap("p1", 59));
        p2.steps.add(MacroStep.sleep(5));
        p2.steps.add(MacroStep.down("p3"));
        p2.steps.add(MacroStep.sleep(17));
        p2.steps.add(MacroStep.down("p2"));
        p2.steps.add(MacroStep.sleep(1));
        p2.steps.add(MacroStep.up("p3"));
        p2.steps.add(MacroStep.sleep(175));
        p2.steps.add(MacroStep.up("p2"));
        p2.ensureTargetsValid();
        return p2;
    }

    /**
     * Resets this profile's steps, targets, mode, and loop gap back to its factory defaults
     * while preserving the user's trigger button position, button size, and primary fire crosshair.
     */
    public void resetToFactoryDefault() {
        ensureTargetsValid();
        float fireX = targets.get(0).x;
        float fireY = targets.get(0).y;
        TriggerProfile fresh = "prof_qs31".equals(id)
                ? createDefaultSniper31(triggerX, triggerY, fireX, fireY, sizeDp)
                : createDefaultDoubleShot(triggerX, triggerY, fireX, fireY, sizeDp);
        this.mode = fresh.mode;
        this.repeatGapMs = fresh.repeatGapMs;
        this.targets = fresh.targets;
        this.steps = fresh.steps;
        ensureTargetsValid();
    }

    public static List<TriggerProfile> createDefaultProfiles(float savedTrigX, float savedTrigY, float savedTgtX, float savedTgtY, int savedSizeDp) {
        List<TriggerProfile> list = new ArrayList<>();
        list.add(createDefaultDoubleShot(savedTrigX, savedTrigY, savedTgtX, savedTgtY, savedSizeDp));
        list.add(createDefaultSniper31(savedTrigX, savedTrigY, savedTgtX, savedTgtY, savedSizeDp));
        return list;
    }

    public static List<TriggerProfile> createDefaults() {
        return createDefaultProfiles(0.24f, 0.20f, 0.86f, 0.62f, 76);
    }
}

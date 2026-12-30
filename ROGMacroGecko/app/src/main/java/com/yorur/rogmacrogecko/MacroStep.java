package com.yorur.rogmacrogecko;

import org.json.JSONException;
import org.json.JSONObject;

public class MacroStep {
    public enum Type {
        TAP,      // Press targetId for durationMs, then release
        SLEEP,    // Wait durationMs
        DOWN,     // Press targetId down (stays held until matching UP)
        UP,       // Release targetId
        SWIPE,
        MOVE_REL
    }

    public Type type;
    public String targetId = "p1";
    public long durationMs;
    public float dx;
    public float dy;
    public float endDx;
    public float endDy;

    public MacroStep(Type type, long durationMs) {
        this.type = type;
        this.durationMs = Math.max(1L, durationMs);
    }

    public static MacroStep tap(long holdMs) {
        return tap("p1", holdMs);
    }

    public static MacroStep tap(String targetId, long holdMs) {
        MacroStep s = new MacroStep(Type.TAP, Math.max(1L, holdMs));
        s.targetId = targetId == null ? "p1" : targetId;
        return s;
    }

    public static MacroStep down(String targetId) {
        MacroStep s = new MacroStep(Type.DOWN, 1L);
        s.targetId = targetId == null ? "p1" : targetId;
        return s;
    }

    public static MacroStep up(String targetId) {
        MacroStep s = new MacroStep(Type.UP, 1L);
        s.targetId = targetId == null ? "p1" : targetId;
        return s;
    }

    public static MacroStep tapOffset(long holdMs, float dx, float dy) {
        MacroStep s = new MacroStep(Type.TAP, Math.max(1L, holdMs));
        s.dx = dx;
        s.dy = dy;
        return s;
    }

    public static MacroStep sleep(long ms) {
        return new MacroStep(Type.SLEEP, Math.max(1L, ms));
    }

    public static MacroStep swipe(float dx, float dy, float endDx, float endDy, long durationMs) {
        MacroStep s = new MacroStep(Type.SWIPE, Math.max(10L, durationMs));
        s.dx = dx;
        s.dy = dy;
        s.endDx = endDx;
        s.endDy = endDy;
        return s;
    }

    public static MacroStep moveRel(float dx, float dy, long delayMs) {
        MacroStep s = new MacroStep(Type.MOVE_REL, Math.max(1L, delayMs));
        s.dx = dx;
        s.dy = dy;
        return s;
    }

    public MacroStep copy() {
        MacroStep c = new MacroStep(type, durationMs);
        c.targetId = targetId;
        c.dx = dx;
        c.dy = dy;
        c.endDx = endDx;
        c.endDy = endDy;
        return c;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("type", type.name());
        if (targetId != null && !targetId.isEmpty()) o.put("targetId", targetId);
        o.put("durationMs", durationMs);
        if (dx != 0f) o.put("dx", dx);
        if (dy != 0f) o.put("dy", dy);
        if (endDx != 0f) o.put("endDx", endDx);
        if (endDy != 0f) o.put("endDy", endDy);
        return o;
    }

    public static MacroStep fromJson(JSONObject o) {
        Type t;
        try {
            t = Type.valueOf(o.optString("type", "TAP"));
        } catch (Exception e) {
            t = Type.TAP;
        }
        MacroStep s = new MacroStep(t, o.optLong("durationMs", 10L));
        s.targetId = o.optString("targetId", "p1");
        s.dx = (float) o.optDouble("dx", 0.0);
        s.dy = (float) o.optDouble("dy", 0.0);
        s.endDx = (float) o.optDouble("endDx", 0.0);
        s.endDy = (float) o.optDouble("endDy", 0.0);
        return s;
    }

    public String describe() {
        if (type == Type.TAP) return "Tap(" + targetId + ":" + durationMs + "ms)";
        if (type == Type.DOWN) return "Down(" + targetId + ")";
        if (type == Type.UP) return "Up(" + targetId + ")";
        if (type == Type.SLEEP) return "Sleep(" + durationMs + "ms)";
        if (type == Type.MOVE_REL) return "Move(" + Math.round(dx) + "," + Math.round(dy) + "/" + durationMs + "ms)";
        return "Swipe(" + durationMs + "ms)";
    }
}

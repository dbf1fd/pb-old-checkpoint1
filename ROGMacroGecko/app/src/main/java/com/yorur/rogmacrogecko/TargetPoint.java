package com.yorur.rogmacrogecko;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * A named draggable click target point on screen (e.g., "ยิง", "3", "1").
 * Each target gets its own color-coded crosshair reticle and hardware multi-touch slot.
 */
public class TargetPoint {
    public static final int[] PALETTE = new int[]{
            0xFFF59E0B, // Amber (Fire)
            0xFFE11D48, // Crimson (Key 3 / Knife)
            0xFF06B6D4, // Cyan (Key 1 / Primary)
            0xFF22C55E, // Emerald (Key 2 / Scope)
            0xFFA855F7  // Violet (Extra)
    };

    public String id;
    public String label;
    public int color;
    public float x;
    public float y;

    public TargetPoint(String id, String label, int color, float x, float y) {
        this.id = id;
        this.label = label;
        this.color = color;
        this.x = clamp01(x);
        this.y = clamp01(y);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("label", label);
        o.put("color", color);
        o.put("x", x);
        o.put("y", y);
        return o;
    }

    public static TargetPoint fromJson(JSONObject o) {
        return new TargetPoint(
                o.optString("id", "p1"),
                o.optString("label", "ยิง"),
                o.optInt("color", PALETTE[0]),
                (float) o.optDouble("x", 0.85),
                (float) o.optDouble("y", 0.65)
        );
    }

    private static float clamp01(float v) {
        return Math.max(0.02f, Math.min(0.98f, v));
    }
}

package com.yorur.pbstealthlite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native ESP overlay (port of PBStealthIOS EspOverlayView.swift, drawn above GeckoView). */
public final class EspOverlayView extends View {
    private static final int BONE_COUNT = 16;
    private static final int MAX_LABELS = 32;
    private static final int HP_FILL = 0x44FF66;
    private static final int HP_BG = 0x000000;
    private static final int[][] SKELETON_EDGES = {
            {0, 1}, {1, 2}, {2, 3},
            {2, 4}, {4, 5}, {5, 6},
            {2, 7}, {7, 8}, {8, 9},
            {3, 10}, {10, 11}, {11, 12},
            {3, 13}, {13, 14}, {14, 15}
    };

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fovPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private volatile JSONObject frame;
    private volatile boolean enabled = true;

    private boolean pEspOn = true, pBox = true, pSkel = true, pName = true, pHp = true, pAlly = true;
    private boolean pAimOn = false, pShowFov = false, pFovDegMode = false;
    private float pTextSize = 12, pFovDeg = 18, pFovPx = 140;
    private int pCEnemy = 0xFF4646, pCAlly = 0x78A0FF, pCSkel = 0xFFFFFF;

    public EspOverlayView(Context ctx) {
        super(ctx);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
        fovPaint.setStyle(Paint.Style.STROKE);
        fovPaint.setColor(0x66FFFFFF);
        fovPaint.setStrokeWidth(dp(1f));
        textPaint.setFakeBoldText(true);
        reloadPrefs();
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    public void reloadPrefs() {
        Context c = getContext();
        pEspOn = Prefs.bool(c, "espOn", true);
        pBox = Prefs.bool(c, "box", true);
        pSkel = Prefs.bool(c, "skeleton", true);
        pName = Prefs.bool(c, "name", true);
        pHp = Prefs.bool(c, "hp", true);
        pAlly = Prefs.bool(c, "showAlly", true);
        pAimOn = Prefs.bool(c, "aimOn", false);
        pShowFov = Prefs.bool(c, "showFov", false);
        pTextSize = Math.max(10, Math.min(20, Prefs.integer(c, "textSize", 12)));
        pFovDegMode = Prefs.bool(c, "aimFovDegMode", false);
        pFovDeg = Math.max(1, Math.min(180, Prefs.integer(c, "aimFovDeg", 18)));
        pFovPx = Math.max(10, Math.min(800, Prefs.integer(c, "aimFovPx", 140)));
        pCEnemy = Prefs.integer(c, "colorEnemy", 0xFF4646) & 0xFFFFFF;
        pCAlly = Prefs.integer(c, "colorAlly", 0x78A0FF) & 0xFFFFFF;
        pCSkel = Prefs.integer(c, "colorSkel", 0xFFFFFF) & 0xFFFFFF;
        textPaint.setTextSize(pTextSize * getResources().getDisplayMetrics().scaledDensity);
        invalidate();
    }

    public void setEnabled(boolean on) {
        enabled = on;
        if (!on) frame = null;
        invalidate();
    }

    public void setFrame(JSONObject data) {
        frame = data;
        invalidate();
    }

    public void clearFrame() {
        frame = null;
        invalidate();
    }

    private static int withAlpha(int rgb, float alpha) {
        int a = (int) Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    @Override protected void onDraw(Canvas c) {
        if (!enabled) return;
        int vw = getWidth(), vh = getHeight();
        if (vw <= 0 || vh <= 0) return;
        if (pAimOn && pShowFov) drawFov(c, vw, vh);
        JSONObject f = frame;
        if (!pEspOn || f == null) return;
        try {
            double fw = f.optDouble("w", 0);
            double fh = f.optDouble("h", 0);
            if (!(fw > 1) || !(fh > 1)) return;
            float sx = vw / (float) fw;
            float sy = vh / (float) fh;
            JSONObject me = f.optJSONObject("me");
            int meTeam = (me != null && me.has("t") && !me.isNull("t")) ? me.optInt("t", -1) : -1;
            JSONArray players = f.optJSONArray("players");
            if (players == null) return;
            int labels = 0;
            for (int i = 0; i < players.length(); i++) {
                JSONObject p = players.optJSONObject(i);
                if (p == null) continue;
                if (p.has("al") && !p.optBoolean("al", true)) continue;
                float fx = (float) p.optDouble("fx", 0) * sx;
                float fy = (float) p.optDouble("fy", 0) * sy;
                float hx = (float) p.optDouble("hx", 0) * sx;
                float hy = (float) p.optDouble("hy", 0) * sy;
                int team = (p.has("t") && !p.isNull("t")) ? p.optInt("t", -1) : -1;
                boolean ally = meTeam >= 0 && team >= 0 && team == meTeam;
                if (!ally && !pAlly) continue;
                boolean visible = p.optBoolean("vis", false);
                float alpha = visible ? 1f : 0.42f;
                int base = ally ? pCAlly : pCEnemy;

                if (pSkel) {
                    float[] bx = new float[BONE_COUNT], by = new float[BONE_COUNT];
                    boolean[] has = new boolean[BONE_COUNT];
                    parseBones(p.optString("bn", ""), bx, by, has);
                    strokePaint.setColor(withAlpha(pCSkel, alpha));
                    strokePaint.setStrokeWidth(dp(1.2f));
                    for (int[] e : SKELETON_EDGES) {
                        if (!has[e[0]] || !has[e[1]]) continue;
                        float x1 = bx[e[0]] * sx, y1 = by[e[0]] * sy;
                        float x2 = bx[e[1]] * sx, y2 = by[e[1]] * sy;
                        if (Math.abs(x1 - x2) <= vw * 0.45f && Math.abs(y1 - y2) <= vh * 0.45f) {
                            c.drawLine(x1, y1, x2, y2, strokePaint);
                        }
                    }
                }
                float top = Math.min(fy, hy);
                float bottom = Math.max(fy, hy);
                float boxH = Math.max(bottom - top, dp(10));
                float boxW = Math.max(boxH * 0.45f, dp(10));
                if (boxH > vh * 0.92f || boxW > vw * 0.92f) continue;
                float left = (fx + hx) * 0.5f - boxW * 0.5f;
                if (pBox) {
                    strokePaint.setColor(withAlpha(base, alpha));
                    strokePaint.setStrokeWidth(dp(1.2f));
                    rect.set(left, top, left + boxW, top + boxH);
                    c.drawRect(rect, strokePaint);
                }
                if (pHp) {
                    double hp = p.optDouble("hp", Double.NaN);
                    double mx = p.optDouble("mx", 100);
                    if (!Double.isNaN(hp) && hp >= 0 && mx > 0) {
                        float ratio = (float) Math.max(0, Math.min(1, hp / mx));
                        float barW = dp(3.2f);
                        float barX = left - dp(5);
                        fillPaint.setColor(withAlpha(HP_BG, Math.min(1f, alpha * 0.7f)));
                        rect.set(barX, top, barX + barW, top + boxH);
                        c.drawRect(rect, fillPaint);
                        fillPaint.setColor(withAlpha(HP_FILL, Math.min(1f, alpha + 0.08f)));
                        rect.set(barX, top + boxH * (1f - ratio), barX + barW, top + boxH);
                        c.drawRect(rect, fillPaint);
                    }
                }
                if (pName && labels < MAX_LABELS) {
                    String name = p.optString("n", "");
                    double d = p.optDouble("d", -1);
                    if (d > 0) {
                        String ds = Math.round(d) + "m";
                        name = name.isEmpty() ? ds : name + "  " + ds;
                    }
                    if (!name.isEmpty()) {
                        labels++;
                        textPaint.setColor(withAlpha(base, alpha));
                        float baseline = Math.max(textPaint.getTextSize() + dp(2), top - dp(3));
                        c.drawText(name, left, baseline, textPaint);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private void parseBones(String packed, float[] bx, float[] by, boolean[] has) {
        if (packed == null || packed.isEmpty()) return;
        String[] parts = packed.split(";", -1);
        int lim = Math.min(parts.length, BONE_COUNT);
        for (int k = 0; k < lim; k++) {
            String s = parts[k];
            if (s == null || s.isEmpty()) continue;
            int comma = s.indexOf(',');
            if (comma <= 0 || comma >= s.length() - 1) continue;
            try {
                float x = Float.parseFloat(s.substring(0, comma));
                float y = Float.parseFloat(s.substring(comma + 1));
                if (Float.isFinite(x) && Float.isFinite(y)) {
                    bx[k] = x; by[k] = y; has[k] = true;
                }
            } catch (Throwable ignored) {}
        }
    }

    private void drawFov(Canvas c, int vw, int vh) {
        float rad;
        if (pFovDegMode) {
            float d = Math.max(1, Math.min(179, pFovDeg));
            if (d >= 175) return;
            rad = (float) (Math.tan(Math.toRadians(d / 2.0)) / Math.tan(Math.toRadians(35.0)) * (vh * 0.5));
        } else {
            rad = Math.max(dp(5), pFovPx * getResources().getDisplayMetrics().density);
        }
        c.drawCircle(vw * 0.5f, vh * 0.5f, rad, fovPaint);
    }
}

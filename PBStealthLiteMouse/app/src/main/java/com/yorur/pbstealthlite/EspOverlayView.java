package com.yorur.pbstealthlite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native ESP overlay (drawn above GeckoView, no DOM canvas). Consumes probeMain frame JSON. */
public final class EspOverlayView extends View {
    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hpPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fovPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private volatile JSONObject frame;
    private volatile boolean enabled = true;
    private volatile boolean optBox = true, optBones = true, optHp = true, optName = true, optAlly = true;
    private volatile boolean optShowFov = true, optAimOn = false, optAimDegMode = true;
    private volatile int optMaxDist = 0;
    private volatile int optTextSize = 12;
    private volatile int optAimFovDeg = 8, optAimFovPx = 220;
    private volatile int optColorEnemy = 0xFFFF453A;
    private volatile int optColorAlly = 0xFF64D2FF;
    private volatile int optColorSkel = 0xFFFFFFFF;
    private volatile boolean optCrosshairOn = true;
    private volatile String optCrosshairStyle = "cross";
    private volatile int optCrosshairSize = 8;
    private volatile int optCrosshairColor = 0xFF30D158;
    private volatile int optFovColor = 0xFFFFFFFF;
    private volatile boolean optFovRgb = false;
    private volatile boolean optShowFps = true;
    private volatile String optFpsCorner = "tr";
    private volatile String optFpsStyle = "pill";
    private final float[] fovHsv = new float[3];
    private final RectF fpsBgRect = new RectF();
    private final RectF boxRect = new RectF();
    private final float[] boneX = new float[16];
    private final float[] boneY = new float[16];
    private final boolean[] boneHas = new boolean[16];
    private final float[] boneSeg = new float[60];
    private volatile double lastGameFov = 70.0;

    public EspOverlayView(Context ctx) {
        super(ctx);
        setWillNotDraw(false);
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(1f);
        hpPaint.setStyle(Paint.Style.FILL);
        bgPaint.setStyle(Paint.Style.FILL);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(26f);
        fovPaint.setStyle(Paint.Style.STROKE);
        fovPaint.setStrokeWidth(1.5f);
    }

    public void setEnabled(boolean on) {
        enabled = on;
        invalidate();
    }

    public void setOptions(boolean box, boolean bones, boolean hp, boolean name, boolean ally, int maxDist) {
        optBox = box; optBones = bones; optHp = hp; optName = name; optAlly = ally; optMaxDist = maxDist;
        invalidate();
    }

    public void setStyle(int textSize, int enemyColor, int allyColor, int skelColor) {
        optTextSize = Math.max(10, Math.min(20, textSize));
        optColorEnemy = 0xFF000000 | (enemyColor & 0xFFFFFF);
        optColorAlly = 0xFF000000 | (allyColor & 0xFFFFFF);
        optColorSkel = 0xFF000000 | (skelColor & 0xFFFFFF);
        invalidate();
    }

    public void setFps(boolean show, String corner, String style) {
        optShowFps = show;
        optFpsCorner = corner == null ? "tr" : corner;
        optFpsStyle = style == null ? "pill" : style;
        invalidate();
    }

    public void setFov(boolean showFov, boolean aimOn, boolean degMode, int fovDeg, int fovPx, int fovColor, boolean fovRgb) {
        optShowFov = showFov;
        optAimOn = aimOn;
        optAimDegMode = degMode;
        optAimFovDeg = Math.max(1, Math.min(179, fovDeg));
        optAimFovPx = Math.max(10, Math.min(1400, fovPx));
        optFovColor = 0xFF000000 | (fovColor & 0xFFFFFF);
        optFovRgb = fovRgb;
        invalidate();
    }

    public void setCrosshair(boolean on, String style, int size, int color) {
        optCrosshairOn = on;
        optCrosshairStyle = style == null ? "cross" : style;
        optCrosshairSize = Math.max(4, Math.min(24, size));
        optCrosshairColor = 0xFF000000 | (color & 0xFFFFFF);
        invalidate();
    }

    public void setFrame(JSONObject data) {
        frame = data;
        postInvalidateOnAnimation();
    }

    @Override protected void onDraw(Canvas c) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        JSONObject f = frame;
        float sx = 1f, sy = 1f;
        float centerX = getWidth() * 0.5f, centerY = getHeight() * 0.5f;
        float halfH = getHeight() * 0.5f;
        float rectW = getWidth(), rectH = getHeight();
        boolean haveRect = false;
        float w = 0, h = 0;
        if (f != null) {
            try {
                double gw = f.optDouble("w", 0);
                double gh = f.optDouble("h", 0);
                if (gw > 1 && gh > 1) {
                    sx = getWidth() / (float) gw;
                    sy = getHeight() / (float) gh;
                    double rx = f.optDouble("rx", 0), ry = f.optDouble("ry", 0);
                    double rw = f.optDouble("rw", gw), rh = f.optDouble("rh", gh);
                    if (rw > 1 && rh > 1) {
                        centerX = (float) ((rx + rw * 0.5) * sx);
                        centerY = (float) ((ry + rh * 0.5) * sy);
                        rectW = (float) (rw * sx);
                        rectH = (float) (rh * sy);
                        halfH = rectH * 0.5f;
                        haveRect = true;
                    }
                }
                double fov = f.optDouble("fov", 0);
                double baseFov = f.optDouble("baseFov", 0);
                // Hip/base FOV from the page (max seen). Scoped FOV must not shrink the base,
                // otherwise the FOV ring balloons while aiming through a scope.
                if (baseFov > 10 && baseFov < 179) lastGameFov = baseFov;
                else if (fov > 10 && fov < 179 && fov >= lastGameFov) lastGameFov = fov;
                w = (float) gw; h = (float) gh;
            } catch (Throwable ignored) {}
        }

        // Crosshair (UXUI Tools): toggle, 5 styles, size and colour.
        if (optCrosshairOn) {
            float sz = Math.max(4f, Math.min(24f, optCrosshairSize));
            float gap = Math.max(2f, Math.round(sz * 0.36f));
            drawCrosshair(c, optCrosshairStyle, centerX, centerY, sz, gap, 3.2f, 0x94000000);
            drawCrosshair(c, optCrosshairStyle, centerX, centerY, sz, gap, 1.6f, optCrosshairColor);
        }

        // FOV ring is independent of the ESP master toggle (as in the UXUI reference).
        if (optShowFov) {
            float radius;
            if (optAimDegMode) {
                if (optAimFovDeg >= 175) {
                    radius = (float) Math.hypot(rectW, rectH);
                } else {
                    double deg = optAimFovDeg * Math.PI / 180.0;
                    double base = (lastGameFov > 10 ? lastGameFov : 70.0) * Math.PI / 180.0;
                    double ratio = Math.tan(deg / 2.0) / Math.tan(base / 2.0);
                    radius = (float) (ratio * halfH);
                }
            } else {
                radius = optAimFovPx * sx;
            }
            if (radius < 12f) radius = 12f;
            fovPaint.setStrokeWidth(Math.max(1f, getHeight() / 720f * 1.1f));
            if (optFovRgb) {
                long tick = SystemClock.uptimeMillis();
                fovHsv[0] = (tick % 2400L) * 360f / 2400f;
                fovHsv[1] = 0.85f;
                fovHsv[2] = 1f;
                fovPaint.setColor(Color.HSVToColor(optAimOn ? 0xFF : 0xCC, fovHsv));
            } else {
                fovPaint.setColor((optAimOn ? 0xFF000000 : 0xCC000000) | (optFovColor & 0xFFFFFF));
            }
            c.drawCircle(centerX, centerY, radius, fovPaint);
            if (optFovRgb && isAttachedToWindow()) postInvalidateOnAnimation();
        }

        if (optShowFps && f != null && f.has("fps")) drawFpsCounter(c, f.optInt("fps", 0));
        if (!enabled || f == null) return;
        try {
            if (!haveRect && (w <= 1 || h <= 1)) return;
            float uiScale = Math.max(1f, getHeight() / 540f);
            textPaint.setTextSize(optTextSize * uiScale);
            JSONObject me = f.optJSONObject("me");
            int meTeam = me != null && me.has("t") ? me.optInt("t", -1) : -1;
            JSONArray players = f.optJSONArray("players");
            if (players == null) return;
            boxPaint.setStrokeWidth(1f);
            for (int i = 0; i < players.length(); i++) {
                JSONObject p = players.optJSONObject(i);
                if (p == null) continue;
                float fx = (float) p.optDouble("fx", 0) * sx;
                float fy = (float) p.optDouble("fy", 0) * sy;
                float hx = (float) p.optDouble("hx", 0) * sx;
                float hy = (float) p.optDouble("hy", 0) * sy;
                if (fx == 0 && fy == 0 && hx == 0 && hy == 0) continue;
                float top = Math.min(fy, hy);
                float bottom = Math.max(fy, hy);
                // Scale the minimum with the view; a fixed 90px fallback blew distant boxes up.
                float height = Math.max(Math.max(4f, 9f * sy), bottom - top);
                float width = Math.max(Math.max(3f, 4f * sy), height * 0.45f);
                float cx = (fx + hx) * 0.5f;
                float left = cx - width * 0.5f;
                float right = cx + width * 0.5f;
                int vw = getWidth(), vh = getHeight();
                if (right < -24f || left > vw + 24f || top + height < -24f || top > vh + 24f) continue;
                int team = p.has("t") && !p.isNull("t") ? p.optInt("t", -1) : -1;
                boolean ally = meTeam >= 0 && team == meTeam;
                if (ally && !optAlly) continue;
                int col = ally ? optColorAlly : optColorEnemy;
                boxPaint.setColor(col);
                if (optBox) {
                    boxRect.set(left, top, right, top + height);
                    c.drawRect(boxRect, boxPaint);
                }
                double hp = p.optDouble("hp", Double.NaN);
                double mx = p.optDouble("mx", Double.NaN);
                if (optHp && !Double.isNaN(hp) && !Double.isNaN(mx) && mx > 0) {
                    float frac = (float) Math.max(0, Math.min(1, hp / mx));
                    float bw = 6f;
                    bgPaint.setColor(Color.argb(180, 0, 0, 0));
                    c.drawRect(left - bw - 3f, top, left - 3f, top + height, bgPaint);
                    hpPaint.setColor(ally ? optColorAlly : 0xFF5AE65A);
                    c.drawRect(left - bw - 3f, top + height * (1f - frac), left - 3f, top + height, hpPaint);
                }
                String name = p.optString("n", "");
                double d = p.optDouble("d", -1);
                if (optMaxDist > 0 && d >= 0 && d > optMaxDist) continue;
                if (d >= 0) name = name + (name.isEmpty() ? "" : " ") + Math.round(d) + "m";
                if (optName && !name.isEmpty()) c.drawText(name, left, Math.max(textPaint.getTextSize(), top - 8f), textPaint);
                String bn = p.optString("bn", "");
                if (optBones && !bn.isEmpty()) drawBones(c, bn, sx, sy, optColorSkel);
            }
        } catch (Throwable ignored) {}
    }

    private void drawFpsCounter(Canvas c, int fps) {
        float sc = Math.max(1f, getHeight() / 540f);
        float ts = 11f * sc;
        float padH = 7f * sc, padV = 4f * sc;
        String label = (fps > 0 ? fps : "--") + " FPS";
        textPaint.setTextSize(ts);
        textPaint.setColor(Color.WHITE);
        float tw = textPaint.measureText(label);
        float bw = tw + padH * 2f, bh = ts + padV * 2f;
        float margin = 10f * sc;
        String corner = optFpsCorner == null ? "tr" : optFpsCorner;
        boolean leftSide = corner.endsWith("l");
        boolean bottom = corner.startsWith("b");
        float left = leftSide ? margin : (getWidth() - margin - bw);
        float top = bottom ? (getHeight() - margin - bh) : margin;
        float baseline = top + padV + ts * 0.84f;
        String style = optFpsStyle == null ? "pill" : optFpsStyle;
        if ("plain".equals(style)) {
            textPaint.setColor(0xCC000000);
            c.drawText(label, left + padH + 1.5f * sc, baseline + 1.5f * sc, textPaint);
            textPaint.setColor(fps > 0 ? 0xFFFFFFFF : 0x99FFFFFF);
            c.drawText(label, left + padH, baseline, textPaint);
        } else if ("glass".equals(style)) {
            fpsBgRect.set(left, top, left + bw, top + bh);
            float rr = 8f * sc;
            bgPaint.setColor(0x731A2436);
            c.drawRoundRect(fpsBgRect, rr, rr, bgPaint);
            fovPaint.setStyle(Paint.Style.STROKE);
            fovPaint.setStrokeWidth(Math.max(1f, sc));
            fovPaint.setColor(0x66FFFFFF);
            c.drawRoundRect(fpsBgRect, rr, rr, fovPaint);
            textPaint.setColor(fps > 0 ? 0xFFEAF2FF : 0x99FFFFFF);
            c.drawText(label, left + padH, baseline, textPaint);
        } else {
            fpsBgRect.set(left, top, left + bw, top + bh);
            float rr = 7f * sc;
            bgPaint.setColor(0x99000000);
            c.drawRoundRect(fpsBgRect, rr, rr, bgPaint);
            textPaint.setColor(fps > 0 ? 0xFF7CFF8A : 0x99FFFFFF);
            c.drawText(label, left + padH, baseline, textPaint);
        }
        textPaint.setColor(Color.WHITE);
    }

    private void drawCrosshair(Canvas c, String style, float cx, float cy, float sz, float gap, float strokeW, int col) {
        crossPaint.setColor(col);
        crossPaint.setStrokeWidth(strokeW);
        crossPaint.setStrokeCap(Paint.Cap.ROUND);
        crossPaint.setStyle(Paint.Style.STROKE);
        String st = style == null ? "cross" : style;
        if ("dot".equals(st)) {
            crossPaint.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy, Math.max(2f, sz * 0.34f), crossPaint);
            return;
        }
        if ("circle".equals(st)) {
            c.drawCircle(cx, cy, sz, crossPaint);
            crossPaint.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, cy, Math.max(1.4f, strokeW * 0.85f), crossPaint);
            return;
        }
        if ("x".equals(st)) {
            float d1 = gap * 0.75f, d2 = sz * 0.82f;
            c.drawLine(cx - d2, cy - d2, cx - d1, cy - d1, crossPaint);
            c.drawLine(cx + d1, cy + d1, cx + d2, cy + d2, crossPaint);
            c.drawLine(cx + d2, cy - d2, cx + d1, cy - d1, crossPaint);
            c.drawLine(cx - d1, cy + d1, cx - d2, cy + d2, crossPaint);
            return;
        }
        c.drawLine(cx - sz, cy, cx - gap, cy, crossPaint);
        c.drawLine(cx + gap, cy, cx + sz, cy, crossPaint);
        if (!"tshape".equals(st)) {
            c.drawLine(cx, cy - sz, cx, cy - gap, crossPaint);
        }
        c.drawLine(cx, cy + gap, cx, cy + sz, crossPaint);
    }

    // probeMain packs BONE_GROUPS in this exact order (16 groups):
    // 0 Head, 1 Neck, 2 Chest, 3 Pelvis, 4 L_UpperArm, 5 L_Forearm, 6 L_Hand,
    // 7 R_UpperArm, 8 R_Forearm, 9 R_Hand, 10 L_Thigh, 11 L_Calf, 12 L_Foot,
    // 13 R_Thigh, 14 R_Calf, 15 R_Foot.
    private final int[][] boneLinks = {
            {0,1}, {1,2}, {2,3},
            {2,4}, {4,5}, {5,6},
            {2,7}, {7,8}, {8,9},
            {3,10}, {10,11}, {11,12},
            {3,13}, {13,14}, {14,15}
    };

    private static float parseCoord(String s, int from, int to) {
        boolean neg = false;
        int i = from;
        if (i < to && s.charAt(i) == '-') { neg = true; i++; }
        float val = 0f;
        while (i < to) {
            char ch = s.charAt(i);
            if (ch < '0' || ch > '9') break;
            val = val * 10f + (ch - '0');
            i++;
        }
        return neg ? -val : val;
    }

    private void drawBones(Canvas c, String bn, float sx, float sy, int col) {
        try {
            for (int k = 0; k < 16; k++) boneHas[k] = false;
            int len = bn.length();
            int start = 0;
            int seg = 0;
            while (seg < 16 && start <= len) {
                int end = bn.indexOf(';', start);
                if (end < 0) end = len;
                if (end > start) {
                    int comma = bn.indexOf(',', start);
                    if (comma > start && comma < end) {
                        boneX[seg] = parseCoord(bn, start, comma) * sx;
                        boneY[seg] = parseCoord(bn, comma + 1, end) * sy;
                        boneHas[seg] = true;
                    }
                }
                seg++;
                if (end >= len) break;
                start = end + 1;
            }
            Paint lp = boxPaint;
            int old = lp.getColor();
            float oldW = lp.getStrokeWidth();
            lp.setColor(0xFF000000 | (col & 0xFFFFFF));
            lp.setStrokeWidth(1f);
            int segCount = 0;
            for (int li = 0; li < boneLinks.length; li++) {
                int[] link = boneLinks[li];
                if (boneHas[link[0]] && boneHas[link[1]]) {
                    boneSeg[segCount++] = boneX[link[0]];
                    boneSeg[segCount++] = boneY[link[0]];
                    boneSeg[segCount++] = boneX[link[1]];
                    boneSeg[segCount++] = boneY[link[1]];
                }
            }
            if (segCount > 0) c.drawLines(boneSeg, 0, segCount, lp);
            if (boneHas[0] && boneHas[1]) {
                float dx = boneX[0] - boneX[1], dy = boneY[0] - boneY[1];
                float rr = Math.max(2f, (float) Math.hypot(dx, dy) * 0.55f);
                c.drawCircle(boneX[0], boneY[0], rr, lp);
            }
            lp.setStrokeWidth(oldW);
            lp.setColor(old);
        } catch (Throwable ignored) {}
    }
}

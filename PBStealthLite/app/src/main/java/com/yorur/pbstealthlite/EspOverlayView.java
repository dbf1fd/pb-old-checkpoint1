package com.yorur.pbstealthlite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import org.json.JSONArray;
import org.json.JSONObject;

/** Native ESP overlay (drawn above GeckoView, no DOM canvas). Consumes probeMain frame JSON. */
public final class EspOverlayView extends View {
    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hpPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private volatile JSONObject frame;
    private volatile boolean enabled = true;
    private volatile boolean optBox = true, optBones = true, optHp = true, optName = true, optAlly = true;
    private volatile int optMaxDist = 0;
    private volatile int optTextSize = 12;
    private volatile int optColorEnemy = 0xFFFF453A;
    private volatile int optColorAlly = 0xFF64D2FF;
    private volatile int optColorSkel = 0xFFFFFFFF;

    public EspOverlayView(Context ctx) {
        super(ctx);
        setWillNotDraw(false);
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(3f);
        hpPaint.setStyle(Paint.Style.FILL);
        bgPaint.setStyle(Paint.Style.FILL);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(26f);
    }

    public void setEnabled(boolean on) {
        enabled = on;
        if (!on) frame = null;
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

    public void setFrame(JSONObject data) {
        frame = data;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        JSONObject f = frame;
        if (!enabled || f == null) return;
        try {
            double w = f.optDouble("w", 0);
            double h = f.optDouble("h", 0);
            if (!(w > 1) || !(h > 1)) return;
            float sx = getWidth() / (float) w;
            float sy = getHeight() / (float) h;
            float uiScale = Math.max(1f, getHeight() / 540f);
            textPaint.setTextSize(optTextSize * uiScale);
            JSONObject me = f.optJSONObject("me");
            int meTeam = me != null && me.has("t") ? me.optInt("t", -1) : -1;
            JSONArray players = f.optJSONArray("players");
            if (players == null) return;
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
                float height = Math.max(24f, bottom - top);
                if (bottom - top < 18f) { top = fy - 90f * sy; height = 90f * sy; }
                float width = Math.max(18f, height * 0.45f);
                float cx = (fx + hx) * 0.5f;
                float left = cx - width * 0.5f;
                float right = cx + width * 0.5f;
                int team = p.has("t") && !p.isNull("t") ? p.optInt("t", -1) : -1;
                boolean ally = meTeam >= 0 && team == meTeam;
                if (ally && !optAlly) continue;
                int col = ally ? optColorAlly : optColorEnemy;
                boxPaint.setColor(col);
                if (optBox) {
                    RectF r = new RectF(left, top, right, top + height);
                    c.drawRect(r, boxPaint);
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

    private final int[] boneOrder = {0, 2, 3, 1, 2, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
    private final int[][] boneLinks = {{0,1},{1,2},{2,3},{2,4},{4,5},{5,6},{2,7},{7,8},{8,9},{2,10},{10,11},{11,12},{0,13},{13,14},{14,15}};

    private void drawBones(Canvas c, String bn, float sx, float sy, int col) {
        try {
            String[] groups = bn.split(";", -1);
            float[][] pts = new float[17][];
            for (int i = 0; i < 17 && i < boneOrder.length; i++) {
                int gi = boneOrder[i];
                if (gi >= groups.length) continue;
                String raw = groups[gi];
                if (raw == null || raw.isEmpty()) continue;
                String[] xy = raw.split(",");
                if (xy.length != 2) continue;
                pts[i] = new float[]{(float) Double.parseDouble(xy[0]) * sx, (float) Double.parseDouble(xy[1]) * sy};
            }
            Paint lp = boxPaint;
            int old = lp.getColor();
            lp.setColor(0xFF000000 | (col & 0xFFFFFF));
            lp.setStrokeWidth(2f);
            for (int[] link : boneLinks) {
                float[] a = pts[link[0]], b = pts[link[1]];
                if (a != null && b != null) c.drawLine(a[0], a[1], b[0], b[1], lp);
            }
            lp.setStrokeWidth(3f);
            lp.setColor(old);
        } catch (Throwable ignored) {}
    }
}

package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Native overlay outside the page DOM. Draws read-only ESP boxes/skeleton from probe JSON. */
public final class EspOverlayView extends View {
    private static final int BONE_COUNT = 16;

    // Indices match BONE_GROUPS in background.js.
    private static final int[][] SKELETON_EDGES = {
            {0, 1}, {1, 2}, {2, 3},
            {2, 4}, {4, 5}, {5, 6},
            {2, 7}, {7, 8}, {8, 9},
            {3, 10}, {10, 11}, {11, 12},
            {3, 13}, {13, 14}, {14, 15}
    };

    public static final class Player {
        public String name = "";
        public int team = -1;
        public int hp = -1;
        public int maxHp = -1;
        public boolean alive = true;
        public boolean visible;
        public float fx;
        public float fy;
        public float hx;
        public float hy;
        public float dist;
        public final float[] bx = new float[BONE_COUNT];
        public final float[] by = new float[BONE_COUNT];
        public final boolean[] hasBone = new boolean[BONE_COUNT];
    }

    public static final class Frame {
        public boolean ok;
        public String why = "";
        public float w;
        public float h;
        public int myTeam = -1;
        public final List<Player> players = new ArrayList<>();

        public static Frame parse(JSONObject o) {
            Frame f = new Frame();
            if (o == null) {
                f.why = "null-frame";
                return f;
            }
            f.ok = o.optBoolean("ok", false);
            f.why = o.optString("why", "");
            f.w = (float) o.optDouble("w", 0);
            f.h = (float) o.optDouble("h", 0);
            JSONObject me = o.optJSONObject("me");
            if (me != null && me.has("t") && !me.isNull("t")) {
                f.myTeam = me.optInt("t", -1);
            }
            JSONArray arr = o.optJSONArray("players");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject p = arr.optJSONObject(i);
                    if (p == null) continue;
                    Player pl = new Player();
                    pl.name = p.optString("n", "");
                    pl.team = (p.has("t") && !p.isNull("t")) ? p.optInt("t", -1) : -1;
                    pl.hp = (p.has("hp") && !p.isNull("hp")) ? p.optInt("hp", -1) : -1;
                    pl.maxHp = (p.has("mx") && !p.isNull("mx")) ? p.optInt("mx", -1) : -1;
                    pl.alive = p.optBoolean("al", true);
                    pl.visible = p.optBoolean("vis", false);
                    pl.fx = (float) p.optDouble("fx", Double.NaN);
                    pl.fy = (float) p.optDouble("fy", Double.NaN);
                    pl.hx = (float) p.optDouble("hx", Double.NaN);
                    pl.hy = (float) p.optDouble("hy", Double.NaN);
                    pl.dist = (float) p.optDouble("d", 0);
                    String packed = p.optString("bn", "");
                    if (!packed.isEmpty()) {
                        String[] chunks = packed.split(";", -1);
                        for (int k = 0; k < BONE_COUNT && k < chunks.length; k++) {
                            String chunk = chunks[k];
                            if (chunk.isEmpty()) continue;
                            int comma = chunk.indexOf(',');
                            if (comma <= 0) continue;
                            try {
                                float x = Float.parseFloat(chunk.substring(0, comma));
                                float y = Float.parseFloat(chunk.substring(comma + 1));
                                if (Float.isFinite(x) && Float.isFinite(y)) {
                                    pl.bx[k] = x;
                                    pl.by[k] = y;
                                    pl.hasBone[k] = true;
                                }
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    }
                    if (pl.alive && !Float.isNaN(pl.fx) && !Float.isNaN(pl.fy)
                            && !Float.isNaN(pl.hx) && !Float.isNaN(pl.hy)) {
                        f.players.add(pl);
                    }
                }
            }
            return f;
        }
    }

    private final float density;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Frame frame;
    private String status = "ESP waiting";
    private String[] statusRaw = new String[] { "ESP waiting" };
    private EspSettings settings = new EspSettings();
    private boolean aimEnabled, aimActive, aimOk, aimFull;
    private String aimLockId = "", aimWhy = "";
    private float aimCx = Float.NaN, aimCy = Float.NaN, aimRadius = 0f;
    private float aimSx = Float.NaN, aimSy = Float.NaN;
    private float aimVw = 0f, aimVh = 0f;

    public EspOverlayView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        fill.setStyle(Paint.Style.FILL);
        text.setStyle(Paint.Style.FILL);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextSize(12f * density);
        pill.setColor(0x99000000);
    }

    public void setFrame(Frame frame) {
        this.frame = frame;
        invalidate();
    }

    public void setStatus(String status) {
        String s = status == null ? "" : status;
        if (s.equals(this.status)) return;
        this.status = s;
        this.statusRaw = s.isEmpty() ? new String[0] : s.split("\n", -1);
        invalidate();
    }

    public void setSettings(EspSettings value) {
        this.settings = value == null ? new EspSettings() : value;
        invalidate();
    }

    public void setAimViewport(float vw, float vh) {
        if (aimVw == vw && aimVh == vh) return;
        aimVw = vw;
        aimVh = vh;
        invalidate();
    }

    public void setAimState(boolean enabled, boolean active, boolean ok, String id, String why,
                            float cx, float cy, float radius, boolean full, float sx, float sy) {
        aimEnabled = enabled;
        aimActive = active;
        aimOk = ok;
        aimLockId = id == null ? "" : id;
        aimWhy = why == null ? "" : why;
        aimCx = cx;
        aimCy = cy;
        aimRadius = radius;
        aimFull = full;
        aimSx = sx;
        aimSy = sy;
        invalidate();
    }

    private float fallbackFovRadius(EspSettings s) {
        if (!s.aimFovDegMode) return s.aimFovPx;
        int deg = EspSettings.clamp(s.aimFovDeg, 1, 180);
        if (deg >= 175) return (float) Math.hypot(getWidth(), getHeight());
        double ratio = Math.tan(Math.toRadians(deg / 2.0)) / Math.tan(Math.toRadians(35.0));
        return (float) (ratio * getHeight() / 2.0);
    }

    private void drawCrosshairAt(Canvas canvas, float cx, float cy) {
        stroke.setColor(0xC800FFC8);
        stroke.setStrokeWidth(Math.max(1f, 1.2f * density));
        float arm = 6f * density;
        canvas.drawLine(cx - arm, cy, cx + arm, cy, stroke);
        canvas.drawLine(cx, cy - arm, cx, cy + arm, stroke);
    }

    private float dp(float v) {
        return v * density;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final EspSettings s = settings;
        if (!s.overlayEnabled) return;

        if (s.espEnabled && frame != null && frame.ok && frame.w > 0 && frame.h > 0) {
            final float sx = getWidth() / frame.w;
            final float sy = getHeight() / frame.h;
            final int baseOpacity = Math.round(255f * EspSettings.clamp(s.opacity, 50, 100) / 100f);

            for (Player p : frame.players) {
                final boolean enemy = frame.myTeam < 0 || p.team < 0 || p.team != frame.myTeam;
                if (enemy && !s.showEnemies) continue;
                if (!enemy && !s.showTeam) continue;
                if (s.maxDistance > 0 && p.dist > s.maxDistance) continue;

                final int alpha = (!p.visible && s.dimOffscreen)
                        ? Math.max(24, Math.round(baseOpacity * 0.40f))
                        : baseOpacity;
                final int base = enemy ? s.enemyColor : s.teamColor;
                final int color = withAlpha(base, alpha);

                if (s.skeletonEnabled) {
                    drawSkeleton(canvas, p, sx, sy, color, s.skeletonThickness * density);
                }

                float left = (p.fx + p.hx) * 0.5f * sx;
                float top = Math.min(p.fy * sy, p.hy * sy);
                float bottom = Math.max(p.fy * sy, p.hy * sy);
                float boxH = Math.max(bottom - top, dp(10));
                float boxW = Math.max(boxH * 0.45f, dp(10));
                left -= boxW * 0.5f;

                if (s.showBox) {
                    stroke.setColor(color);
                    stroke.setStrokeWidth(Math.max(1f, s.boxThickness * density));
                    canvas.drawRect(left, top, left + boxW, top + boxH, stroke);
                }

                if (s.showHp && p.hp >= 0 && p.maxHp > 0) {
                    float ratio = Math.max(0f, Math.min(1f, p.hp / (float) p.maxHp));
                    float barX = left - dp(5);
                    float barW = Math.max(dp(3), 3.2f * density);
                    fill.setColor(withAlpha(0xFF000000, Math.min(255, Math.round(alpha * 0.7f))));
                    canvas.drawRect(barX, top, barX + barW, top + boxH, fill);
                    fill.setColor(withAlpha(0xFF44FF66, Math.min(255, alpha + 20)));
                    canvas.drawRect(barX, top + boxH * (1f - ratio), barX + barW, top + boxH, fill);
                }

                boolean hideLockedLabel = s.aimEnabled && !s.aimShowLock && aimOk &&
                        !aimLockId.isEmpty() && aimLockId.equals(p.name);
                StringBuilder label = new StringBuilder();
                if (s.showName && !p.name.isEmpty()) label.append(p.name);
                if (s.showDist && p.dist > 0) {
                    if (label.length() > 0) label.append("  ");
                    label.append(Math.round(p.dist)).append("m");
                }
                if (label.length() > 0 && !hideLockedLabel) {
                    text.setTextSize(12f * density);
                    text.setColor(color);
                    canvas.drawText(label.toString(), left, Math.max(dp(20), top - dp(4)), text);
                }
            }
        }

        float centerX = getWidth() / 2f;
        float centerY = getHeight() / 2f;
        if (s.aimEnabled) {
            // Game reports CSS pixels of its viewport; map them onto the overlay view.
            float scaleX = aimVw > 1f ? getWidth() / aimVw : 1f;
            float scaleY = aimVh > 1f ? getHeight() / aimVh : 1f;
            float acx = centerX;
            float acy = centerY;
            float rad = aimRadius > 1f ? aimRadius * scaleY : fallbackFovRadius(s);
            float maxRad = (float) Math.hypot(getWidth(), getHeight()) * 1.15f;
            if (rad > maxRad) rad = maxRad;
            boolean full = aimFull && s.aimFovDegMode && s.aimFovDeg >= 175;
            if (s.aimDrawFov && !full) {
                stroke.setColor(0x66FFFFFF);
                stroke.setStrokeWidth(Math.max(1f, density));
                canvas.drawCircle(acx, acy, Math.max(1f, rad), stroke);
            }
            if (s.drawCrosshair) drawCrosshairAt(canvas, acx, acy);
            if (s.aimShowLock && aimOk && Float.isFinite(aimSx) && Float.isFinite(aimSy)) {
                float tx = aimSx * scaleX;
                float ty = aimSy * scaleY;
                stroke.setColor(0x6000FFCC);
                stroke.setStrokeWidth(Math.max(1f, density));
                canvas.drawLine(acx, acy, tx, ty, stroke);
                stroke.setColor(0xE600FFCC);
                stroke.setStrokeWidth(Math.max(1f, 1.5f * density));
                canvas.drawCircle(tx, ty, 5f * density, stroke);
            }
        } else if (s.drawCrosshair) {
            drawCrosshairAt(canvas, centerX, centerY);
        }

        if ((s.showStatus || s.showGuardStatus) && status != null && !status.isEmpty()) {
            text.setTextSize(10.5f * density);
            Paint.FontMetrics fm = text.getFontMetrics();
            String[] raw = statusRaw;
            int shown = 0;
            float maxW = 0;
            for (int i = 0; i < raw.length; i++) {
                String line = raw[i];
                if (line.isEmpty()) continue;
                if (i == 0 && !s.showStatus) continue;
                if (i > 0 && !s.showGuardStatus) continue;
                shown++;
                float w = text.measureText(line);
                if (w > maxW) maxW = w;
            }
            if (shown == 0) return;
            float lineH = fm.descent - fm.ascent + dp(2);
            float pad = dp(6);
            float x = dp(8);
            float y = dp(8);
            float boxW = maxW + pad * 2;
            float boxH = lineH * shown + pad * 2 - dp(2);
            canvas.drawRoundRect(x, y, x + boxW, y + boxH, dp(7), dp(7), pill);
            text.setColor(0xFFDCE8FF);
            int row = 0;
            for (int i = 0; i < raw.length; i++) {
                String line = raw[i];
                if (line.isEmpty()) continue;
                if (i == 0 && !s.showStatus) continue;
                if (i > 0 && !s.showGuardStatus) continue;
                canvas.drawText(line, x + pad, y + pad - fm.ascent + row * lineH, text);
                row++;
            }
        }
    }

    private void drawSkeleton(Canvas canvas, Player p, float sx, float sy, int color, float width) {
        stroke.setColor(color);
        stroke.setStrokeWidth(Math.max(1f, width));
        for (int[] edge : SKELETON_EDGES) {
            int a = edge[0];
            int b = edge[1];
            if (!p.hasBone[a] || !p.hasBone[b]) continue;
            canvas.drawLine(p.bx[a] * sx, p.by[a] * sy, p.bx[b] * sx, p.by[b] * sy, stroke);
        }
    }
}

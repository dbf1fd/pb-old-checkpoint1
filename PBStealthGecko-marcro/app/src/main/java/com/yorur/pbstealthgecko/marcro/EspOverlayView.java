package com.yorur.pbstealthgecko.marcro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Native overlay outside the page DOM: center crosshair, ESP (box / 16-bone skeleton / HP /
    name + distance) from probeMain frames, and the aim FOV circle. Port of EspOverlayView.swift.
    Frame parsing runs on a serial background thread; a frame arriving while a parse is in flight
    is dropped (no backlog). */
public final class EspOverlayView extends View {
    private static final int BONE_COUNT = 16;
    private static final int[][] EDGES = {
        {0, 1}, {1, 2}, {2, 3},
        {2, 4}, {4, 5}, {5, 6},
        {2, 7}, {7, 8}, {8, 9},
        {3, 10}, {10, 11}, {11, 12},
        {3, 13}, {13, 14}, {14, 15},
    };

    private static final class Player {
        String name = "";
        int team = -1, hp = -1, maxHp = 100;
        boolean visible;
        float fx, fy, hx, hy, dist;
        final float[] bx = new float[BONE_COUNT];
        final float[] by = new float[BONE_COUNT];
        final boolean[] has = new boolean[BONE_COUNT];
    }

    private static final class Snap {
        float w, h;
        int myTeam = -1;
        Player[] players = new Player[0];
    }

    private final float density;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final AtomicBoolean parsing = new AtomicBoolean(false);
    private final Handler main = new Handler(Looper.getMainLooper());

    private volatile Snap snap;
    private boolean espOn = true, box = true, skel = true, showName = true, showHp = true, ally = true;
    private boolean aimOn = false, showFov = false, fovDegMode = false, drawCrosshair = true;
    private int fovDeg = 18, fovPx = 140;
    private float textSize = 12f;
    private int cEnemy = 0xFF4646, cAlly = 0x78A0FF, cSkel = 0xFFFFFF;

    public EspOverlayView(Context ctx) {
        super(ctx);
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        fill.setStyle(Paint.Style.FILL);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        reloadPrefs();
    }

    public void reloadPrefs() {
        Context c = getContext();
        espOn = Prefs.getBool(c, "espOn", true);
        box = Prefs.getBool(c, "box", true);
        skel = Prefs.getBool(c, "skeleton", true);
        showName = Prefs.getBool(c, "name", true);
        showHp = Prefs.getBool(c, "hp", true);
        ally = Prefs.getBool(c, "showAlly", true);
        aimOn = Prefs.getBool(c, "aimOn", false);
        showFov = Prefs.getBool(c, "showFov", false);
        fovDegMode = Prefs.getBool(c, "aimFovDegMode", false);
        drawCrosshair = Prefs.getBool(c, "drawCrosshair", true);
        fovDeg = clamp(Prefs.getInt(c, "aimFovDeg", 18), 1, 180);
        fovPx = clamp(Prefs.getInt(c, "aimFovPx", 140), 10, 800);
        textSize = clamp(Prefs.getInt(c, "textSize", 12), 10, 20);
        cEnemy = Prefs.getInt(c, "colorEnemy", 0xFF4646);
        cAlly = Prefs.getInt(c, "colorAlly", 0x78A0FF);
        cSkel = Prefs.getInt(c, "colorSkel", 0xFFFFFF);
        invalidate();
    }

    public void clear() {
        snap = null;
        invalidate();
    }

    /** JSONObject form of the payload "frame" message ({ok,w,h,me,players}). */
    public void updateFrame(final JSONObject data) {
        if (data == null) { clear(); return; }
        if (!parsing.compareAndSet(false, true)) return;
        try {
            exec.execute(() -> {
                Snap s = parse(data);
                main.post(() -> {
                    parsing.set(false);
                    snap = s;
                    invalidate();
                });
            });
        } catch (Throwable t) {
            parsing.set(false);
        }
    }

    private static Snap parse(JSONObject o) {
        if (o == null || !o.optBoolean("ok", false)) return null;
        float w = (float) o.optDouble("w", 0);
        float h = (float) o.optDouble("h", 0);
        if (!(w > 1) || !(h > 1)) return null;
        Snap s = new Snap();
        s.w = w;
        s.h = h;
        JSONObject me = o.optJSONObject("me");
        if (me != null && !me.isNull("t")) s.myTeam = me.optInt("t", -1);
        JSONArray arr = o.optJSONArray("players");
        if (arr == null) return s;
        java.util.ArrayList<Player> list = new java.util.ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject p = arr.optJSONObject(i);
            if (p == null) continue;
            if (!p.optBoolean("al", true)) continue;
            if (p.isNull("fx") || p.isNull("fy") || p.isNull("hx") || p.isNull("hy")) continue;
            Player pl = new Player();
            pl.fx = (float) p.optDouble("fx", 0);
            pl.fy = (float) p.optDouble("fy", 0);
            pl.hx = (float) p.optDouble("hx", 0);
            pl.hy = (float) p.optDouble("hy", 0);
            if (!Float.isFinite(pl.fx) || !Float.isFinite(pl.fy)
                    || !Float.isFinite(pl.hx) || !Float.isFinite(pl.hy)) continue;
            pl.name = p.isNull("n") ? "" : p.optString("n", "");
            pl.team = p.optInt("t", -1);
            pl.hp = p.optInt("hp", -1);
            pl.maxHp = Math.max(1, p.optInt("mx", 100));
            pl.visible = p.optBoolean("vis", false);
            pl.dist = (float) p.optDouble("d", 0);
            String packed = p.isNull("bn") ? "" : p.optString("bn", "");
            if (!packed.isEmpty()) {
                String[] parts = packed.split(";", -1);
                int lim = Math.min(parts.length, BONE_COUNT);
                for (int k = 0; k < lim; k++) {
                    String part = parts[k];
                    if (part.isEmpty()) continue;
                    int comma = part.indexOf(',');
                    if (comma <= 0) continue;
                    try {
                        float x = Float.parseFloat(part.substring(0, comma));
                        float y = Float.parseFloat(part.substring(comma + 1));
                        if (Float.isFinite(x) && Float.isFinite(y)) {
                            pl.bx[k] = x; pl.by[k] = y; pl.has[k] = true;
                        }
                    } catch (Throwable ignored) {}
                }
            }
            list.add(pl);
        }
        s.players = list.toArray(new Player[0]);
        return s;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float d = density;

        if (drawCrosshair) {
            stroke.setColor(0xC800FFC8);
            stroke.setStrokeWidth(Math.max(1f, 1.2f * d));
            float arm = 6f * d;
            canvas.drawLine(w / 2f - arm, h / 2f, w / 2f + arm, h / 2f, stroke);
            canvas.drawLine(w / 2f, h / 2f - arm, w / 2f, h / 2f + arm, stroke);
        }

        if (aimOn && showFov) drawFov(canvas, w, h);

        Snap s = snap;
        if (!espOn || s == null || s.players.length == 0) return;
        float sx = w / s.w, sy = h / s.h;

        for (Player p : s.players) {
            boolean enemy = s.myTeam < 0 || p.team < 0 || p.team != s.myTeam;
            if (!enemy && !ally) continue;
            int alpha = p.visible ? 255 : 107;
            int base = withAlpha(enemy ? cEnemy : cAlly, alpha);

            if (skel) {
                stroke.setColor(withAlpha(cSkel, alpha));
                stroke.setStrokeWidth(1.0f * d);
                for (int[] e : EDGES) {
                    int a = e[0], b = e[1];
                    if (!p.has[a] || !p.has[b]) continue;
                    float x1 = p.bx[a] * sx, y1 = p.by[a] * sy;
                    float x2 = p.bx[b] * sx, y2 = p.by[b] * sy;
                    if (Math.abs(x1 - x2) <= w * 0.45f && Math.abs(y1 - y2) <= h * 0.45f) {
                        canvas.drawLine(x1, y1, x2, y2, stroke);
                    }
                }
            }

            float top = Math.min(p.fy * sy, p.hy * sy);
            float bottom = Math.max(p.fy * sy, p.hy * sy);
            float boxH = Math.max(bottom - top, 10f * d);
            float boxW = Math.max(boxH * 0.45f, 10f * d);
            if (boxH > h * 0.92f || boxW > w * 0.92f) continue;
            float left = (p.fx + p.hx) * 0.5f * sx - boxW * 0.5f;

            if (box) {
                stroke.setColor(base);
                stroke.setStrokeWidth(1.2f * d);
                canvas.drawRect(left, top, left + boxW, top + boxH, stroke);
            }

            if (showHp && p.hp >= 0 && p.maxHp > 0) {
                float ratio = Math.max(0f, Math.min(1f, (float) p.hp / (float) p.maxHp));
                float barW = 3.2f * d;
                float barX = left - 5f * d;
                fill.setColor(withAlpha(0x000000, Math.min(255, Math.round(alpha * 0.7f))));
                canvas.drawRect(barX, top, barX + barW, top + boxH, fill);
                fill.setColor(withAlpha(0x44FF66, Math.min(255, alpha + 20)));
                canvas.drawRect(barX, top + boxH * (1f - ratio), barX + barW, top + boxH, fill);
            }

            if (showName) {
                String label = p.name;
                if (p.dist > 0) {
                    String ds = Math.round(p.dist) + "m";
                    label = label.isEmpty() ? ds : label + "  " + ds;
                }
                if (!label.isEmpty()) {
                    text.setColor(base);
                    text.setTextSize(textSize * d);
                    Paint.FontMetrics fm = text.getFontMetrics();
                    float th = fm.descent - fm.ascent;
                    float ly = Math.max(4f * d, top - th - 3f * d) - fm.ascent;
                    canvas.drawText(label, left, ly, text);
                }
            }
        }
    }

    private void drawFov(Canvas canvas, int w, int h) {
        float rad;
        if (fovDegMode) {
            int deg = clamp(fovDeg, 1, 179);
            if (deg >= 175) return;
            rad = (float) (Math.tan(deg * Math.PI / 360.0) / Math.tan(35.0 * Math.PI / 180.0)) * (h * 0.5f);
        } else {
            rad = Math.max(5f * density, fovPx * density);
        }
        stroke.setColor(0x66FFFFFF);
        stroke.setStrokeWidth(1.0f * density);
        canvas.drawCircle(w / 2f, h / 2f, rad, stroke);
    }

    private static int withAlpha(int color, int alpha) {
        return (clamp(alpha, 0, 255) << 24) | (color & 0x00FFFFFF);
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}

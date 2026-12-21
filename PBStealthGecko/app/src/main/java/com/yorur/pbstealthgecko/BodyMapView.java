package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.HashSet;
import java.util.Set;

/** PC-style mannequin map for the Auto "never lock" body-part list. */
public final class BodyMapView extends View {
    public interface Listener {
        void onBlockedChanged(String csv, int blockedCount, int total);
    }

    private static final String[] KEYS = {
            "head", "neck", "chest", "pelvis", "upperarm",
            "forearm", "hand", "thigh", "shin", "foot"
    };
    private static final float[][] POINTS = {
            {87, 55}, {87, 88}, {87, 135}, {87, 212}, {127, 137},
            {137, 201}, {143, 251}, {103, 259}, {106, 338}, {116, 385}
    };

    private final Set<String> blocked = new HashSet<>();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private Listener listener;
    private String caption = "คลิกจุดเพื่อห้ามล็อค";
    private float scale = 1f;
    private float offX;
    private float offY;
    private float mapTop;

    public BodyMapView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
        setContentDescription("แผนภาพเลือกส่วนที่ห้ามล็อก");
        text.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        text.setTextAlign(Paint.Align.CENTER);
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setCaption(String value) {
        caption = value == null ? "" : value;
        invalidate();
    }

    public void setBlockedCsv(String csv) {
        blocked.clear();
        if (csv != null) {
            for (String s : csv.split(",")) {
                String k = s.trim();
                if (!k.isEmpty()) blocked.add(k);
            }
        }
        invalidate();
    }

    public String getBlockedCsv() {
        StringBuilder sb = new StringBuilder();
        for (String key : KEYS) {
            if (!blocked.contains(key)) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(key);
        }
        return sb.toString();
    }

    public int getBlockedCount() {
        return blocked.size();
    }

    public int getTotalCount() {
        return KEYS.length;
    }

    private void updateLayout(float w, float h) {
        float d = getResources().getDisplayMetrics().density;
        mapTop = 24f * d;
        float availW = Math.max(1f, w - 8f * d);
        float availH = Math.max(1f, h - mapTop - 4f * d);
        scale = Math.min(availW / 174f, availH / 440f);
        offX = (w - 174f * scale) / 2f;
        offY = mapTop + (availH - 440f * scale) / 2f;
    }

    private void polygon(float... xy) {
        path.reset();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        path.close();
    }

    private void limb(Canvas canvas, float x1, float y1, float x2, float y2, float width, int lineColor, int fillColor) {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(lineColor);
        stroke.setStrokeWidth(width + 2.4f);
        canvas.drawLine(x1, y1, x2, y2, stroke);
        stroke.setColor(fillColor);
        stroke.setStrokeWidth(width);
        canvas.drawLine(x1, y1, x2, y2, stroke);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        updateLayout(w, h);

        rect.set(0, 0, w, h);
        fill.setColor(0xFF10131A);
        canvas.drawRoundRect(rect, 10f * d, 10f * d, fill);
        stroke.setColor(0xFF2A3347);
        stroke.setStrokeWidth(1f * d);
        canvas.drawRoundRect(rect, 10f * d, 10f * d, stroke);

        text.setColor(0xFF96A0B4);
        text.setTextSize(10f * d);
        canvas.drawText(caption, w / 2f, 16f * d, text);

        canvas.save();
        canvas.translate(offX, offY);
        canvas.scale(scale, scale);

        final int fillNormal = 0xFF243047;
        final int lineNormal = 0xFF3B4A66;
        final int fillBlocked = 0xFF5E2630;
        final int lineBlocked = 0xFFF87171;

        for (String key : KEYS) {
            boolean blk = blocked.contains(key);
            int fc = blk ? fillBlocked : fillNormal;
            int lc = blk ? lineBlocked : lineNormal;
            fill.setColor(fc);
            stroke.setColor(lc);
            stroke.setStrokeWidth(1.8f);
            switch (key) {
                case "head":
                    rect.set(69, 35, 105, 77);
                    canvas.drawOval(rect, fill);
                    canvas.drawOval(rect, stroke);
                    break;
                case "neck":
                    rect.set(79, 70, 95, 100);
                    canvas.drawRoundRect(rect, 3f, 3f, fill);
                    canvas.drawRoundRect(rect, 3f, 3f, stroke);
                    break;
                case "chest":
                    polygon(52, 105, 60, 95, 114, 95, 122, 105, 110, 158, 106, 194, 68, 194, 64, 158);
                    canvas.drawPath(path, fill);
                    canvas.drawPath(path, stroke);
                    break;
                case "pelvis":
                    polygon(68, 188, 106, 188, 112, 218, 97, 236, 87, 231, 77, 236, 62, 218);
                    canvas.drawPath(path, fill);
                    canvas.drawPath(path, stroke);
                    break;
                case "upperarm":
                    limb(canvas, 118, 102, 134, 170, 15f, lc, fc);
                    limb(canvas, 56, 102, 40, 170, 15f, lc, fc);
                    break;
                case "forearm":
                    limb(canvas, 134, 170, 140, 232, 13f, lc, fc);
                    limb(canvas, 40, 170, 34, 232, 13f, lc, fc);
                    break;
                case "hand":
                    rect.set(136, 236, 151, 260);
                    canvas.drawOval(rect, fill);
                    canvas.drawOval(rect, stroke);
                    rect.set(23, 236, 38, 260);
                    canvas.drawOval(rect, fill);
                    canvas.drawOval(rect, stroke);
                    break;
                case "thigh":
                    limb(canvas, 101, 218, 105, 300, 18f, lc, fc);
                    limb(canvas, 73, 218, 69, 300, 18f, lc, fc);
                    break;
                case "shin":
                    limb(canvas, 105, 300, 107, 376, 13f, lc, fc);
                    limb(canvas, 69, 300, 67, 376, 13f, lc, fc);
                    break;
                case "foot":
                    limb(canvas, 107, 378, 125, 386, 11f, lc, fc);
                    limb(canvas, 67, 378, 49, 386, 11f, lc, fc);
                    break;
                default:
                    break;
            }
        }

        for (int i = 0; i < KEYS.length; i++) {
            boolean blk = blocked.contains(KEYS[i]);
            float x = POINTS[i][0];
            float y = POINTS[i][1];
            float r = 6.5f;
            if (blk) {
                fill.setColor(0x46F87171);
                canvas.drawCircle(x, y, r + 5f, fill);
            }
            fill.setColor(blk ? 0xFFEF4444 : 0xFF3B82F6);
            canvas.drawCircle(x, y, r, fill);
            stroke.setColor(blk ? 0xFFFFE4E6 : 0xFFE6EDF3);
            stroke.setStrokeWidth(1.4f);
            canvas.drawCircle(x, y, r, stroke);
            if (blk) {
                stroke.setColor(0xFFFFFFFF);
                stroke.setStrokeWidth(2f);
                float q = r * 0.42f;
                canvas.drawLine(x - q, y - q, x + q, y + q, stroke);
                canvas.drawLine(x + q, y - q, x - q, y + q, stroke);
            }
        }
        canvas.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() != MotionEvent.ACTION_DOWN) return true;
        if (scale <= 0f) return true;
        float lx = (event.getX() - offX) / scale;
        float ly = (event.getY() - offY) / scale;
        int bestIdx = -1;
        float bestD2 = 24f * 24f;
        for (int i = 0; i < POINTS.length; i++) {
            float dx = lx - POINTS[i][0];
            float dy = ly - POINTS[i][1];
            float d2 = dx * dx + dy * dy;
            if (d2 < bestD2) {
                bestD2 = d2;
                bestIdx = i;
            }
        }
        if (bestIdx < 0) return true;
        String key = KEYS[bestIdx];
        if (!blocked.remove(key)) blocked.add(key);
        invalidate();
        if (listener != null) listener.onBlockedChanged(getBlockedCsv(), blocked.size(), KEYS.length);
        sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED);
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
}

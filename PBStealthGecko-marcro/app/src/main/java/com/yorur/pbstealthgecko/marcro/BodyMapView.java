package com.yorur.pbstealthgecko.marcro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Interactive 10-point mannequin for Auto-Aim "never lock" parts (port of BodyMapView.swift). */
public final class BodyMapView extends View {
    public interface OnChanged { void changed(Set<String> excluded); }

    private static final Object[][] POINTS = {
        {"head",     new String[]{"0"},          87f,  32f},
        {"neck",     new String[]{"3"},          87f,  52f},
        {"chest",    new String[]{"4", "1"},     87f,  82f},
        {"pelvis",   new String[]{"2"},          87f, 124f},
        {"upperarm", new String[]{"5", "8"},    122f,  84f},
        {"forearm",  new String[]{"6", "9"},    130f, 118f},
        {"hand",     new String[]{"7", "10"},   136f, 146f},
        {"thigh",    new String[]{"11", "14"},  102f, 152f},
        {"shin",     new String[]{"12", "15"},  105f, 196f},
        {"foot",     new String[]{"13", "16"},  112f, 222f},
    };

    private final float density;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Set<String> excluded = new HashSet<>();
    private OnChanged onChanged;

    public BodyMapView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        fill.setStyle(Paint.Style.FILL);
    }

    public void setOnChanged(OnChanged l) { this.onChanged = l; }

    public void setExcluded(Set<String> set) {
        excluded.clear();
        if (set != null) excluded.addAll(set);
        invalidate();
    }

    private static boolean isBlocked(Object[] p, Set<String> ex) {
        for (String s : (String[]) p[1]) if (ex.contains(s)) return true;
        return false;
    }

    public int blockedPartCount() {
        int n = 0;
        for (Object[] p : POINTS) if (isBlocked(p, excluded)) n++;
        return n;
    }

    private float ox() { return (getWidth() - 174f * density) * 0.5f; }
    private float oy() { return (getHeight() - 240f * density) * 0.5f; }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            float x = e.getX(), y = e.getY();
            float ox = ox(), oy = oy();
            for (Object[] p : POINTS) {
                float dx = x - (ox + (Float) p[2] * density);
                float dy = y - (oy + (Float) p[3] * density);
                if (Math.hypot(dx, dy) <= 16f * density) {
                    String[] idx = (String[]) p[1];
                    boolean blocked = isBlocked(p, excluded);
                    if (blocked) excluded.removeAll(Arrays.asList(idx));
                    else excluded.addAll(Arrays.asList(idx));
                    invalidate();
                    if (onChanged != null) onChanged.changed(new HashSet<>(excluded));
                    return true;
                }
            }
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = density;
        float ox = ox(), oy = oy();

        stroke.setColor(0xE694A3B8);
        stroke.setStrokeWidth(3f * d);
        canvas.drawCircle(ox + 87f * d, oy + 32f * d, 14f * d, stroke);
        canvas.drawLine(ox + 87f * d, oy + 46f * d, ox + 87f * d, oy + 128f * d, stroke);
        canvas.drawLine(ox + 52f * d, oy + 84f * d, ox + 122f * d, oy + 84f * d, stroke);
        canvas.drawLine(ox + 52f * d, oy + 84f * d, ox + 44f * d, oy + 146f * d, stroke);
        canvas.drawLine(ox + 122f * d, oy + 84f * d, ox + 136f * d, oy + 146f * d, stroke);
        canvas.drawLine(ox + 87f * d, oy + 128f * d, ox + 66f * d, oy + 222f * d, stroke);
        canvas.drawLine(ox + 87f * d, oy + 128f * d, ox + 112f * d, oy + 222f * d, stroke);

        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setColor(0xFFFFFFFF);
        edge.setStrokeWidth(1.4f * d);
        for (Object[] p : POINTS) {
            boolean blk = isBlocked(p, excluded);
            fill.setColor(blk ? 0xFFFF453A : 0xFF30D158);
            float cx = ox + (Float) p[2] * d, cy = oy + (Float) p[3] * d, r = 7f * d;
            canvas.drawCircle(cx, cy, r, fill);
            canvas.drawCircle(cx, cy, r, edge);
        }
    }
}

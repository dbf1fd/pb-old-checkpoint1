package com.yorur.pbstealthlite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import java.util.HashSet;
import java.util.Set;

/** 10-point mannequin for Auto-Aim exclude (port of PBStealthIOS BodyMapView.swift). */
public final class BodyMapView extends View {
    private static final String[] KEYS = {"head","neck","chest","pelvis","upperarm","forearm","hand","thigh","shin","foot"};
    private static final String[][] IDX = {
            {"0"},{"3"},{"4","1"},{"2"},{"5","8"},{"6","9"},{"7","10"},{"11","14"},{"12","15"},{"13","16"}
    };
    private static final float[][] PT = {
            {87,32},{87,52},{87,82},{87,124},{122,84},{130,118},{136,146},{102,152},{105,196},{112,222}
    };
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Set<String> excluded = new HashSet<>();
    private Runnable onChanged;

    public BodyMapView(Context c) {
        super(c);
        setBackgroundColor(Color.TRANSPARENT);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(3));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(Color.argb(230, 148, 163, 184));
        dot.setStyle(Paint.Style.FILL);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(dp(1.4f));
        ring.setColor(Color.WHITE);
    }
    private float dp(float v){ return v * getResources().getDisplayMetrics().density; }
    public void setExcluded(Set<String> s) { excluded = s == null ? new HashSet<>() : new HashSet<>(s); invalidate(); }
    public void setOnChanged(Runnable r) { onChanged = r; }
    public Set<String> getExcluded() { return new HashSet<>(excluded); }
    public int blockedCount() {
        int n = 0;
        for (String[] ids : IDX) for (String id : ids) if (excluded.contains(id)) { n++; break; }
        return n;
    }
    private boolean isBlocked(String[] ids) { for (String id : ids) if (excluded.contains(id)) return true; return false; }

    @Override protected void onDraw(Canvas cv) {
        float ox = (getWidth() - dp(174)) * 0.5f, oy = (getHeight() - dp(240)) * 0.5f;
        float[] lines = {87,46,87,128, 52,84,122,84, 52,84,44,146, 122,84,136,146, 87,128,66,222, 87,128,112,222};
        cv.drawOval(ox+dp(73), oy+dp(18), ox+dp(101), oy+dp(46), stroke);
        for (int i = 0; i < lines.length; i += 4)
            cv.drawLine(ox+dp(lines[i]), oy+dp(lines[i+1]), ox+dp(lines[i+2]), oy+dp(lines[i+3]), stroke);
        for (int i = 0; i < 10; i++) {
            float x = ox + dp(PT[i][0]), y = oy + dp(PT[i][1]);
            dot.setColor(isBlocked(IDX[i]) ? Color.rgb(255,69,58) : Color.rgb(48,209,88));
            cv.drawCircle(x, y, dp(7), dot);
            cv.drawCircle(x, y, dp(7), ring);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            float ox = (getWidth() - dp(174)) * 0.5f, oy = (getHeight() - dp(240)) * 0.5f;
            float px = e.getX(), py = e.getY();
            for (int i = 0; i < 10; i++) {
                float dx = px - (ox + dp(PT[i][0])), dy = py - (oy + dp(PT[i][1]));
                if (Math.hypot(dx, dy) <= dp(16)) {
                    if (isBlocked(IDX[i])) for (String id : IDX[i]) excluded.remove(id);
                    else for (String id : IDX[i]) excluded.add(id);
                    invalidate();
                    if (onChanged != null) onChanged.run();
                    return true;
                }
            }
            return true;
        }
        return super.onTouchEvent(e);
    }
}

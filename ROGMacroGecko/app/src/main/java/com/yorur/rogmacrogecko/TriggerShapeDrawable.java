package com.yorur.rogmacrogecko;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Custom vector-crisp drawables for selectable Floating Fire Button UI styles:
 * - STYLE_GLASS (1): Translucent dark obsidian circle with glowing accent border & subtle inner ring
 * - STYLE_HEX (2): Chamfered ROG octagon / bevel shield with neon rim & corner accents
 * - STYLE_PILL (3): Horizontal ROG AirTrigger shoulder capsule
 * - STYLE_GHOST (4): Ultra-minimal transparent outline ring (zero screen obstruction)
 */
public class TriggerShapeDrawable extends Drawable {
    private final int style;
    private final int accentColor;
    private final boolean firing;
    private final boolean editMode;
    private final float density;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path hexPath = new Path();
    private final RectF rectF = new RectF();

    public TriggerShapeDrawable(int style, int accentColor, boolean firing, boolean editMode, float density) {
        this.style = style;
        this.accentColor = accentColor;
        this.firing = firing;
        this.editMode = editMode;
        this.density = density;

        int ringCol = editMode ? 0xFFFDE047 : (firing ? 0xFFFF2A55 : accentColor);

        fillPaint.setStyle(Paint.Style.FILL);
        if (firing) {
            fillPaint.setColor(0xD8991B1B);
        } else if (editMode) {
            fillPaint.setColor(0xCC1C1408);
        } else if (style == TriggerProfile.STYLE_GHOST) {
            fillPaint.setColor(0x3608070F);
        } else if (style == TriggerProfile.STYLE_GLASS) {
            fillPaint.setColor(0xAA0C0A18);
        } else {
            fillPaint.setColor(0xCC0D0A1A);
        }

        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(density * (firing ? 5.5f : 3.5f));
        glowPaint.setColor((ringCol & 0x00FFFFFF) | (firing ? 0x77000000 : 0x44000000));

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(density * (firing ? 2.6f : (style == TriggerProfile.STYLE_GHOST ? 1.6f : 2.0f)));
        strokePaint.setColor(ringCol);
        if (editMode) {
            strokePaint.setPathEffect(new DashPathEffect(new float[]{density * 6f, density * 4f}, 0f));
        }

        innerPaint.setStyle(Paint.Style.STROKE);
        innerPaint.setStrokeWidth(density * 1.0f);
        innerPaint.setColor(firing ? 0x99FECACA : 0x44FFFFFF);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        float pad = density * 4f;
        float l = b.left + pad;
        float t = b.top + pad;
        float r = b.right - pad;
        float bt = b.bottom - pad;
        float w = r - l;
        float h = bt - t;
        float cx = (l + r) * 0.5f;
        float cy = (t + bt) * 0.5f;

        if (style == TriggerProfile.STYLE_HEX) {
            float cut = Math.min(w, h) * 0.22f;
            buildHexPath(hexPath, l, t, r, bt, cut);
            canvas.drawPath(hexPath, fillPaint);
            canvas.drawPath(hexPath, glowPaint);
            canvas.drawPath(hexPath, strokePaint);
            float inPad = density * 4.5f;
            buildHexPath(hexPath, l + inPad, t + inPad, r - inPad, bt - inPad, Math.max(4f, cut - inPad * 0.5f));
            canvas.drawPath(hexPath, innerPaint);
        } else if (style == TriggerProfile.STYLE_PILL) {
            float rad = h * 0.5f;
            rectF.set(l, t, r, bt);
            canvas.drawRoundRect(rectF, rad, rad, fillPaint);
            canvas.drawRoundRect(rectF, rad, rad, glowPaint);
            canvas.drawRoundRect(rectF, rad, rad, strokePaint);
            float inPad = density * 4f;
            rectF.set(l + inPad, t + inPad, r - inPad, bt - inPad);
            canvas.drawRoundRect(rectF, Math.max(4f, rad - inPad), Math.max(4f, rad - inPad), innerPaint);
        } else {
            // STYLE_GLASS & STYLE_GHOST (crisp circle)
            float radius = Math.min(w, h) * 0.5f;
            canvas.drawCircle(cx, cy, radius, fillPaint);
            canvas.drawCircle(cx, cy, radius, glowPaint);
            canvas.drawCircle(cx, cy, radius, strokePaint);
            if (style == TriggerProfile.STYLE_GLASS) {
                canvas.drawCircle(cx, cy, Math.max(4f, radius - density * 4.5f), innerPaint);
            }
        }
    }

    private static void buildHexPath(Path p, float l, float t, float r, float bt, float c) {
        p.reset();
        p.moveTo(l + c, t);
        p.lineTo(r - c, t);
        p.lineTo(r, t + c);
        p.lineTo(r, bt - c);
        p.lineTo(r - c, bt);
        p.lineTo(l + c, bt);
        p.lineTo(l, bt - c);
        p.lineTo(l, t + c);
        p.close();
    }

    @Override
    public void setAlpha(int alpha) {
        fillPaint.setAlpha(alpha);
        strokePaint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        strokePaint.setColorFilter(colorFilter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}

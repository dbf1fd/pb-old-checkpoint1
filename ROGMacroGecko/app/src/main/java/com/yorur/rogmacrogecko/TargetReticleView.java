package com.yorur.rogmacrogecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * Tactical crosshair reticle using the custom ic_target_reticle PNG asset tinted per target color,
 * paired with a crisp dark center badge displaying the target label ("ยิง", "3", "1").
 */
public class TargetReticleView extends View {
    private final Drawable reticleDrawable;
    private final Paint badgeFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pillRect = new RectF();

    private String badge = "ยิง";
    private int accentColor = 0xFFF59E0B;
    private boolean editMode = false;

    public TargetReticleView(Context ctx) {
        super(ctx);
        float d = ctx.getResources().getDisplayMetrics().density;

        Drawable raw = ctx.getDrawable(R.drawable.ic_target_reticle);
        this.reticleDrawable = raw != null ? raw.mutate() : null;

        badgeFill.setStyle(Paint.Style.FILL);
        badgeFill.setColor(0xEB07060C);

        badgeStroke.setStyle(Paint.Style.STROKE);
        badgeStroke.setStrokeWidth(d * 1.3f);

        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(d * 9.5f);
    }

    public void configure(String badge, int accentColor, boolean editMode) {
        this.badge = badge == null ? "ยิง" : badge;
        this.accentColor = accentColor;
        this.editMode = editMode;
        int tint = editMode ? 0xFFFDE047 : accentColor;
        if (reticleDrawable != null) {
            reticleDrawable.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
        }
        badgeStroke.setColor(tint);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (reticleDrawable != null) {
            reticleDrawable.setBounds(0, 0, w, h);
            reticleDrawable.draw(canvas);
        }

        if (badge != null && !badge.isEmpty()) {
            float d = getResources().getDisplayMetrics().density;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float tw = textPaint.measureText(badge);
            float pw = Math.max(d * 18f, tw + d * 8f);
            float ph = d * 15f;
            pillRect.set(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f);
            float rad = d * 5f;
            canvas.drawRoundRect(pillRect, rad, rad, badgeFill);
            canvas.drawRoundRect(pillRect, rad, rad, badgeStroke);
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float ty = cy - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(badge, cx, ty, textPaint);
        }
    }
}

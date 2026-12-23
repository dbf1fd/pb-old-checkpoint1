package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Native overlay outside the page DOM. Draws only the crosshair. */
public final class EspOverlayView extends View {
    private final float density;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private EspSettings settings = new EspSettings();

    public EspOverlayView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setSettings(EspSettings value) {
        this.settings = value == null ? new EspSettings() : value;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (settings == null || !settings.drawCrosshair) return;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        stroke.setColor(0xC800FFC8);
        stroke.setStrokeWidth(Math.max(1f, 1.2f * density));
        float arm = 6f * density;
        canvas.drawLine(cx - arm, cy, cx + arm, cy, stroke);
        canvas.drawLine(cx, cy - arm, cx, cy + arm, stroke);
    }
}

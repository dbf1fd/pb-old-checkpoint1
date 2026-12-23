package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/** Lightweight Canvas icon view. */
public final class HudIconView extends View {
    private final String icon;
    private final float sizeDp;
    private final int color;

    public HudIconView(Context context, String icon, float sizeDp, int color) {
        super(context);
        this.icon = icon;
        this.sizeDp = sizeDp;
        this.color = color;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int px = Math.round(sizeDp * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(px, widthMeasureSpec), resolveSize(px, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        HudUi.drawIcon(canvas, icon, getWidth() / 2f, getHeight() / 2f, size, color);
    }
}

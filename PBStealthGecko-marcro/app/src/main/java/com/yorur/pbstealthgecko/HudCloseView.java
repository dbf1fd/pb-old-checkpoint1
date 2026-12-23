package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** 48dp touch-target close button with a neon X. */
public final class HudCloseView extends View {
    public HudCloseView(Context context) {
        super(context);
        setClickable(true);
        setFocusable(true);
        setContentDescription("ปิด");
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int px = Math.round(48f * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(px, widthMeasureSpec), resolveSize(px, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        if (isPressed()) {
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(0x3300D8FF);
            canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, 22f * density, bg);
        }
        HudUi.drawIcon(canvas, "close", getWidth() / 2f, getHeight() / 2f, 23f * density, 0xFFE9FDFF);
    }
}

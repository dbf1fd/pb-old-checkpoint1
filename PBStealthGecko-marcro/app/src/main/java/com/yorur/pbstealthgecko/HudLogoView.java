package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.View;

/** Wing emblem used in the key panel, menu panel and floating pill. */
public final class HudLogoView extends View {
    private final Bitmap logo;
    private final RectF dst = new RectF();

    public HudLogoView(Context context) {
        super(context);
        logo = BitmapFactory.decodeResource(context.getResources(), R.drawable.gamepanel_logo);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float density = getResources().getDisplayMetrics().density;
        int dw = Math.round(250f * density);
        int dh = Math.round(180f * density);
        setMeasuredDimension(resolveSize(dw, widthMeasureSpec), resolveSize(dh, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        dst.set(0, 0, getWidth(), getHeight());
        HudUi.drawWings(canvas, logo, dst);
    }
}

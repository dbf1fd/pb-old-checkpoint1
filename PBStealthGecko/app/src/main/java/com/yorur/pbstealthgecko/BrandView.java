package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

/** Italic white/cyan GAME PANEL wordmark. */
public final class BrandView extends View {
    private float sizeSp = 32f;
    private boolean centered = true;

    public BrandView(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setSizeSp(float value) {
        sizeSp = value;
        requestLayout();
        invalidate();
    }

    public void setCentered(boolean value) {
        centered = value;
        requestLayout();
        invalidate();
    }

    private float sizePx() {
        return sizeSp * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float px = sizePx();
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setTypeface(HudUi.brandTypeface());
        pt.setTextSize(px);
        pt.setFakeBoldText(true);
        float textW = pt.measureText("GAME PANEL");
        int desiredW = (int) Math.ceil(textW + getPaddingLeft() + getPaddingRight() + px * 0.4f);
        int desiredH = (int) Math.ceil(px * 1.35f + getPaddingTop() + getPaddingBottom());
        setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec), resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float px = sizePx();
        float cy = getHeight() / 2f + px * 0.03f;
        if (centered) {
            HudUi.drawBrand(canvas, getWidth() / 2f, cy, px, false);
        } else {
            HudUi.drawBrand(canvas, getPaddingLeft(), cy, px, true);
        }
    }
}

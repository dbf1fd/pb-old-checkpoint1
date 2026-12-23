package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

/** Small spaced tagline with optional horizontal lines (e.g. PLAY • CONTROL • WIN). */
public final class TaglineView extends View {
    private final String text;
    private final float sizeSp;
    private final float lineLenDp;
    private final float spacingEm;
    private final int color;

    public TaglineView(Context context, String text, float sizeSp, float lineLenDp, float spacingEm, int color) {
        super(context);
        this.text = text;
        this.sizeSp = sizeSp;
        this.lineLenDp = lineLenDp;
        this.spacingEm = spacingEm;
        this.color = color;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float density = getResources().getDisplayMetrics().density;
        float px = sizeSp * density;
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        pt.setTextSize(px);
        pt.setLetterSpacing(spacingEm);
        float tw = pt.measureText(text);
        float lines = lineLenDp > 0 ? (lineLenDp + 15f) * density : 0f;
        int desiredW = (int) Math.ceil(tw + lines * 2f + getPaddingLeft() + getPaddingRight() + px * 0.4f);
        int desiredH = (int) Math.ceil(px * 1.8f + getPaddingTop() + getPaddingBottom());
        setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec), resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float px = sizeSp * density;
        HudUi.drawLabelWithLines(canvas, getWidth() / 2f, getHeight() / 2f, text, px,
                spacingEm * px, lineLenDp * density, 8f * density, color);
    }
}

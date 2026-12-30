package com.yorur.rogmacrogecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.View;

/**
 * Center-screen 5-style Crosshair overlay matching PBStealthLite & ROGMacroIOS:
 * 0 = Plus (+), 1 = Dot, 2 = Circle, 3 = T-Cross, 4 = X-Cross
 */
public final class CrosshairOverlayView extends View {
    public static final int STYLE_PLUS = 0;
    public static final int STYLE_DOT = 1;
    public static final int STYLE_CIRCLE = 2;
    public static final int STYLE_T = 3;
    public static final int STYLE_X = 4;

    private final Paint outlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private boolean enabled;
    private int style = STYLE_PLUS;
    private int sizeDp = 12;
    private int color = 0xFF22C55E;
    private float alpha = 0.92f;

    public CrosshairOverlayView(Context ctx) {
        super(ctx);
        setClickable(false);
        setFocusable(false);
        outlinePaint.setColor(0xCC000000);
        outlinePaint.setStrokeCap(Paint.Cap.ROUND);
        mainPaint.setStrokeCap(Paint.Cap.ROUND);
        reloadFromStore();
    }

    public void reloadFromStore() {
        Context ctx = getContext();
        enabled = MacroStore.isCrosshairEnabled(ctx);
        style = MacroStore.getCrosshairStyle(ctx);
        sizeDp = MacroStore.getCrosshairSize(ctx);
        color = MacroStore.getCrosshairColor(ctx);
        alpha = MacroStore.getCrosshairAlpha(ctx);
        setVisibility(enabled ? VISIBLE : GONE);
        invalidate();
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!enabled) return;
        float cx = getWidth() * 0.5f;
        float cy = getHeight() * 0.5f;
        if (cx <= 0 || cy <= 0) return;

        int a = Math.max(25, Math.min(255, Math.round(alpha * 255f)));
        int drawColor = (color & 0x00FFFFFF) | (a << 24);
        int outColor = (Math.round(a * 0.75f) << 24);

        float arm = dp(Math.max(4, Math.min(36, sizeDp)));
        float thick = dp(2.0f);
        float gap = dp(3.0f);

        outlinePaint.setColor(outColor);
        outlinePaint.setStyle(Paint.Style.STROKE);
        outlinePaint.setStrokeWidth(thick + dp(2.0f));

        mainPaint.setColor(drawColor);
        mainPaint.setStyle(Paint.Style.STROKE);
        mainPaint.setStrokeWidth(thick);

        switch (style) {
            case STYLE_DOT: {
                float r = Math.max(dp(2.2f), arm * 0.28f);
                outlinePaint.setStyle(Paint.Style.FILL);
                mainPaint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, r + dp(1.1f), outlinePaint);
                canvas.drawCircle(cx, cy, r, mainPaint);
                break;
            }
            case STYLE_CIRCLE: {
                canvas.drawCircle(cx, cy, arm, outlinePaint);
                canvas.drawCircle(cx, cy, arm, mainPaint);
                outlinePaint.setStyle(Paint.Style.FILL);
                mainPaint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, dp(2.4f), outlinePaint);
                canvas.drawCircle(cx, cy, dp(1.5f), mainPaint);
                break;
            }
            case STYLE_T: {
                drawLinePair(canvas, cx - gap - arm, cy, cx - gap, cy);
                drawLinePair(canvas, cx + gap, cy, cx + gap + arm, cy);
                drawLinePair(canvas, cx, cy + gap, cx, cy + gap + arm);
                break;
            }
            case STYLE_X: {
                float d1 = gap * 0.75f;
                float d2 = (gap + arm) * 0.72f;
                drawLinePair(canvas, cx - d2, cy - d2, cx - d1, cy - d1);
                drawLinePair(canvas, cx + d1, cy - d1, cx + d2, cy - d2);
                drawLinePair(canvas, cx - d2, cy + d2, cx - d1, cy + d1);
                drawLinePair(canvas, cx + d1, cy + d1, cx + d2, cy + d2);
                break;
            }
            case STYLE_PLUS:
            default: {
                drawLinePair(canvas, cx - gap - arm, cy, cx - gap, cy);
                drawLinePair(canvas, cx + gap, cy, cx + gap + arm, cy);
                drawLinePair(canvas, cx, cy - gap - arm, cx, cy - gap);
                drawLinePair(canvas, cx, cy + gap, cx, cy + gap + arm);
                break;
            }
        }
    }

    private void drawLinePair(Canvas c, float x1, float y1, float x2, float y2) {
        c.drawLine(x1, y1, x2, y2, outlinePaint);
        c.drawLine(x1, y1, x2, y2, mainPaint);
    }
}

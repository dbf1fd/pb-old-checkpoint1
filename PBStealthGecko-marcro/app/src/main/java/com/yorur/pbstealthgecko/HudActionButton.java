package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/** Neon gradient primary action button ("เข้าสู่เกม"). */
public final class HudActionButton extends View {
    private final String label;
    private final String icon;

    public HudActionButton(Context context, String label, String icon) {
        super(context);
        this.label = label;
        this.icon = icon;
        setClickable(true);
        setFocusable(true);
        setContentDescription(label);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredH = Math.round(54f * getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(Math.round(240f * getResources().getDisplayMetrics().density), widthMeasureSpec),
                resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float pad = 2f * density;
        RectF r = new RectF(pad, pad, w - pad, h - pad);
        Path p = HudUi.cutPath(r, 10f * density);

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(r.left, 0, r.right, 0,
                new int[]{0xFF0066D8, 0xFF00A9F5, 0xFF45ECFF, 0xFF00A9F5, 0xFF0066D8},
                new float[]{0f, 0.28f, 0.5f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        if (isPressed()) fill.setAlpha(220);
        canvas.drawPath(p, fill);

        canvas.save();
        canvas.clipPath(p);
        Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        gloss.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                new int[]{0x66FFFFFF, 0x12000000, 0x00000000, 0x4D00143C},
                new float[]{0f, 0.45f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(r, gloss);
        canvas.restore();

        HudUi.neonStroke(canvas, p, 0xFFC5FDFF, 2.2f * density, 4.5f * density, 0xFF00E5FF);

        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        tp.setTextSize(17f * density);
        float tw = tp.measureText(label);
        float iconSize = 21f * density;
        float gap = 10f * density;
        float total = iconSize + gap + tw;
        float startX = (w - total) / 2f;
        float cy = h / 2f;
        HudUi.drawIcon(canvas, icon, startX + iconSize / 2f, cy, iconSize, 0xFFFFFFFF);
        tp.setColor(0xFFFFFFFF);
        tp.setShadowLayer(4f * density, 0, 1f * density, 0xB300285F);
        Paint.FontMetrics fm = tp.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(label, startX + iconSize + gap, baseline, tp);
    }
}

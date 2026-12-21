package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Procedural dark-blue smoke background from the GAME PANEL mockup. */
public final class SmokeBackgroundView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public SmokeBackgroundView(Context context) {
        super(context);
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{0xFF020812, 0xFF041224, 0xFF020710},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        drawGlow(canvas, w * 0.16f, h * 0.24f, w * 0.42f, h * 0.50f, -0.25f, 0xCC005ADC);
        drawGlow(canvas, w * 0.55f, 0f, w * 0.38f, h * 0.34f, 0.10f, 0xBB0096FF);
        drawGlow(canvas, w * 0.88f, h * 0.80f, w * 0.40f, h * 0.50f, 0.30f, 0xCC2846EB);
        drawGlow(canvas, w * 0.24f, h * 0.96f, w * 0.36f, h * 0.30f, -0.10f, 0xAA00AAFF);
        drawGlow(canvas, w * 0.62f, h * 0.55f, w * 0.30f, h * 0.35f, 0.40f, 0x880078DC);
        drawGlow(canvas, w * 0.12f, h * 0.36f, w * 0.28f, h * 0.24f, -0.55f, 0x990082FF);
        drawGlow(canvas, w * 0.75f, h * 0.28f, w * 0.32f, h * 0.22f, -0.35f, 0x88007DFF);
        drawGlow(canvas, w * 0.90f, h * 0.62f, w * 0.30f, h * 0.30f, 0.30f, 0xAA505AF0);

        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, w * 0.0012f));
        paint.setColor(0x2E00B4FF);
        float[][] lines = {
                {0, h * 0.86f, w * 0.10f, h * 0.86f, w * 0.18f, h * 0.72f, w * 0.26f, h * 0.72f},
                {w, h * 0.12f, w * 0.93f, h * 0.12f, w * 0.86f, h * 0.24f, w * 0.78f, h * 0.24f},
                {w * 0.02f, h * 0.15f, w * 0.08f, h * 0.15f, w * 0.12f, h * 0.08f, w * 0.18f, h * 0.08f},
                {w * 0.72f, h * 0.95f, w * 0.86f, h * 0.95f, w * 0.92f, h * 0.84f, w * 0.97f, h * 0.84f}
        };
        for (float[] l : lines) {
            android.graphics.Path p = new android.graphics.Path();
            p.moveTo(l[0], l[1]);
            p.lineTo(l[2], l[3]);
            p.lineTo(l[4], l[5]);
            p.lineTo(l[6], l[7]);
            canvas.drawPath(p, paint);
        }
        paint.setStyle(Paint.Style.FILL);

        // Deterministic floating particles, matching the mockup's procedural dust.
        long seed = 20261221L;
        int count = Math.max(36, Math.round(w * h / (6200f * getResources().getDisplayMetrics().density)));
        for (int i = 0; i < count; i++) {
            seed = (seed * 1664525L + 1013904223L) & 0xFFFFFFFFL;
            float rx = (seed >>> 8) / 16777216f;
            seed = (seed * 1664525L + 1013904223L) & 0xFFFFFFFFL;
            float ry = (seed >>> 8) / 16777216f;
            seed = (seed * 1664525L + 1013904223L) & 0xFFFFFFFFL;
            float rr = (seed >>> 8) / 16777216f;
            seed = (seed * 1664525L + 1013904223L) & 0xFFFFFFFFL;
            float ra = (seed >>> 8) / 16777216f;
            float x = rx * w;
            float y = ry * h;
            float radius = (0.5f + rr * 1.5f) * getResources().getDisplayMetrics().density;
            int alpha = Math.round((0.06f + ra * 0.34f) * 255f);
            paint.setColor(ra > 0.35f ? Color.argb(alpha, 140, 235, 255) : Color.argb(alpha, 255, 255, 255));
            canvas.drawCircle(x, y, radius, paint);
        }

        // Vignette.
        paint.setShader(new RadialGradient(w * 0.5f, h * 0.5f, Math.max(w, h) * 0.72f,
                new int[]{0x00000000, 0x9E000000}, new float[]{0.35f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private void drawGlow(Canvas canvas, float cx, float cy, float rx, float ry, float rot, int color) {
        if (rx <= 0 || ry <= 0) return;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate((float) Math.toDegrees(rot));
        canvas.scale(rx, ry);
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        int a = Color.alpha(color);
        paint.setShader(new RadialGradient(0, 0, 1f,
                new int[]{Color.argb(a, r, g, b), Color.argb(Math.round(a * 0.42f), r, g, b), 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(0, 0, 1f, paint);
        canvas.restore();
        paint.setShader(null);
    }
}

package com.yorur.rogmacrogecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import java.util.Collections;
import java.util.List;

/**
 * Lightweight, non-interactive overlay that draws the AI Aimbot FOV circle,
 * live detected bounding boxes (HEAD/BODY + confidence %), aim lock line,
 * and a compact telemetry HUD so the user can visually verify AI tracking.
 */
public class AiFovOverlayView extends View {

    public static class DetBox {
        public final float left, top, right, bottom;
        public final float score;
        public final int cls; // 0 = head, 1 = body
        public final boolean skippedAlly;

        public DetBox(float left, float top, float right, float bottom, float score, int cls, boolean skippedAlly) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.score = score;
            this.cls = cls;
            this.skippedAlly = skippedAlly;
        }
    }

    private final Paint fovPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint targetPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hudBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private volatile boolean showFov = false;
    private volatile boolean showDebug = true;
    private volatile int fovPx = 300;
    private volatile boolean hasTarget = false;
    private volatile float targetScreenX = 0f;
    private volatile float targetScreenY = 0f;
    private volatile List<DetBox> boxes = Collections.emptyList();
    private volatile String hudText = "";

    public AiFovOverlayView(Context ctx) {
        super(ctx);
        setClickable(false);
        setFocusable(false);

        fovPaint.setStyle(Paint.Style.STROKE);
        fovPaint.setStrokeWidth(2.5f);

        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(2.5f);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.5f);
        linePaint.setColor(0xEE4ADE80);

        targetPaint.setStyle(Paint.Style.FILL);
        targetPaint.setColor(0xFFEF4444);

        textPaint.setColor(0xFFFFFFFF);
        textPaint.setTextSize(26f);
        textPaint.setFakeBoldText(true);

        hudBgPaint.setStyle(Paint.Style.FILL);
        hudBgPaint.setColor(0xBB090714);
    }

    public void updateState(boolean enabled, boolean debugOn, int fovPx, boolean hasTarget, float tx, float ty, List<DetBox> dets, String hud) {
        this.showFov = enabled;
        this.showDebug = debugOn;
        this.fovPx = fovPx;
        this.hasTarget = hasTarget;
        this.targetScreenX = tx;
        this.targetScreenY = ty;
        this.boxes = (dets != null) ? dets : Collections.emptyList();
        this.hudText = (hud != null) ? hud : "";
        postInvalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!showFov) return;
        float cx = getWidth() * 0.5f;
        float cy = getHeight() * 0.5f;
        float radius = Math.max(40f, fovPx * 0.5f);

        // 1. FOV Circle
        fovPaint.setColor(hasTarget ? 0xCC4ADE80 : 0x9938BDF8);
        canvas.drawCircle(cx, cy, radius, fovPaint);

        if (!showDebug) return;

        // 2. Detected bounding boxes
        List<DetBox> list = boxes;
        for (int i = 0; i < list.size(); i++) {
            DetBox b = list.get(i);
            if (b.skippedAlly) {
                boxPaint.setColor(0xCC38BDF8);
            } else if (b.cls == 0) {
                boxPaint.setColor(0xEEEF4444);
            } else {
                boxPaint.setColor(0xEEF59E0B);
            }
            canvas.drawRect(b.left, b.top, b.right, b.bottom, boxPaint);
            String lbl = (b.skippedAlly ? "ALLY " : (b.cls == 0 ? "HEAD " : "BODY ")) + Math.round(b.score * 100f) + "%";
            textPaint.setTextSize(22f);
            textPaint.setColor(boxPaint.getColor());
            canvas.drawText(lbl, b.left, Math.max(24f, b.top - 6f), textPaint);
        }

        // 3. Aim lock line + red dot
        if (hasTarget) {
            canvas.drawLine(cx, cy, targetScreenX, targetScreenY, linePaint);
            canvas.drawCircle(targetScreenX, targetScreenY, 8f, targetPaint);
        }

        // 4. Live AI Telemetry HUD pill (top-center)
        String hud = hudText;
        if (hud != null && !hud.isEmpty()) {
            textPaint.setTextSize(24f);
            textPaint.setColor(hasTarget ? 0xFF4ADE80 : 0xFFE2E8F0);
            float tw = textPaint.measureText(hud);
            float px = (getWidth() - tw) * 0.5f;
            float py = 92f;
            canvas.drawRoundRect(px - 16f, py - 26f, px + tw + 16f, py + 10f, 12f, 12f, hudBgPaint);
            canvas.drawText(hud, px, py, textPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }
}

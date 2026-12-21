package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

/** Draggable neon "เมนู" pill shown over the game. Tap opens the menu; drag moves it. */
public final class MenuPillView extends View {
    private final Bitmap logo;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF logoRect = new RectF();
    private final int touchSlop;
    private boolean pressed;
    private boolean dragging;
    private float downRawX;
    private float downRawY;
    private float startTx;
    private float startTy;

    public MenuPillView(Context context) {
        super(context);
        logo = BitmapFactory.decodeResource(context.getResources(), R.drawable.gamepanel_logo);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true);
        setFocusable(true);
        setContentDescription("เปิดเมนู");
        setElevation(8f * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float density = getResources().getDisplayMetrics().density;
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        tp.setTextSize(22f * density);
        float padL = 15f * density;
        float logoW = 62f * density;
        float sepGap = 11f * density;
        float iconBlock = 30f * density;
        float textGap = 7f * density;
        float padR = 17f * density;
        float desiredW = padL + logoW + sepGap * 2f + 1.2f * density + iconBlock + textGap
                + tp.measureText("เมนู") + padR;
        int desiredH = Math.round(56f * density);
        setMeasuredDimension(resolveSize(Math.round(desiredW), widthMeasureSpec),
                resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float inset = 2f * density;
        RectF r = new RectF(inset, inset, w - inset, h - inset);
        Path p = HudUi.cutPath(r, 12f * density);

        paint.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                new int[]{0xF20B2340, 0xF206172C}, null, Shader.TileMode.CLAMP));
        canvas.drawPath(p, paint);
        paint.setShader(null);
        HudUi.neonStroke(canvas, p, pressed ? 0xFFE6FEFF : 0xFFC6FCFF, 1.8f * density,
                4.2f * density, 0xFF00D8FF);

        float padL = 15f * density;
        float logoW = 62f * density;
        float cy = h / 2f;
        logoRect.set(padL, cy - 22f * density, padL + logoW, cy + 22f * density);
        HudUi.drawWings(canvas, logo, logoRect);

        float sepX = padL + logoW + 11f * density;
        Paint sep = new Paint(Paint.ANTI_ALIAS_FLAG);
        sep.setShader(new LinearGradient(0, 14f * density, 0, h - 14f * density,
                new int[]{0x0D00E5FF, 0xCC50EBFF, 0x0D00E5FF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(sepX, 14f * density, sepX + 1.2f * density, h - 14f * density, sep);

        float iconCx = sepX + 1.2f * density + 11f * density + 13f * density;
        HudUi.drawIcon(canvas, "menu", iconCx, cy, 27f * density, 0xFFEAF8FF);

        float textX = iconCx + 13f * density + 7f * density;
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        paint.setTextSize(22f * density);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setShadowLayer(5f * density, 0, 0, 0xCC00D2FF);
        Paint.FontMetrics fm = paint.getFontMetrics();
        canvas.drawText("เมนู", textX, cy - (fm.ascent + fm.descent) / 2f + 1f * density, paint);
        paint.clearShadowLayer();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                startTx = getTranslationX();
                startTy = getTranslationY();
                dragging = false;
                pressed = true;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (!dragging && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                    dragging = true;
                    pressed = false;
                    bringToFront();
                }
                if (dragging && getParent() instanceof View) {
                    View parent = (View) getParent();
                    float minX = -getLeft();
                    float maxX = parent.getWidth() - getRight();
                    float minY = -getTop();
                    float maxY = parent.getHeight() - getBottom();
                    setTranslationX(Math.max(minX, Math.min(maxX, startTx + dx)));
                    setTranslationY(Math.max(minY, Math.min(maxY, startTy + dy)));
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
                pressed = false;
                invalidate();
                if (!dragging) performClick();
                dragging = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                pressed = false;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Button");
    }
}

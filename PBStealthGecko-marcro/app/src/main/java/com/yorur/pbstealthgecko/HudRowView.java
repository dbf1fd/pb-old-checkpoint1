package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** Rounded neon row used for menu actions and ESP settings controls. */
public final class HudRowView extends View {
    public enum Mode { CHEVRON, TOGGLE, STEPPER, SWATCH, SWATCH_PAIR }

    public interface Listener {
        void onRowClick(HudRowView row);
        void onRowToggle(HudRowView row);
        void onRowStep(HudRowView row, int delta);
    }

    private final String icon;
    private final String title;
    private final String subtitle;
    private final Mode mode;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rowRect = new RectF();

    private Listener listener;
    private boolean toggleOn;
    private boolean splitToggle;
    private boolean canDecrease = true;
    private boolean canIncrease = true;
    private String valueText = "";
    private int[] swatches = new int[]{0xFFFF4040};
    private final RectF toggleHit = new RectF();
    private final RectF minusHit = new RectF();
    private final RectF plusHit = new RectF();
    private boolean pressed;
    private int downZone = -1;

    public HudRowView(Context context, String icon, String title, String subtitle, Mode mode) {
        super(context);
        this.icon = icon == null ? "diamond" : icon;
        this.title = title == null ? "" : title;
        this.subtitle = subtitle == null ? "" : subtitle;
        this.mode = mode;
        setClickable(true);
        setFocusable(true);
        updateDescription();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setSplitToggle(boolean value) {
        splitToggle = value;
    }

    public void setToggle(boolean on) {
        toggleOn = on;
        updateDescription();
        invalidate();
    }

    public boolean isToggleOn() {
        return toggleOn;
    }

    public void setStepper(String value, boolean canDec, boolean canInc) {
        valueText = value == null ? "" : value;
        canDecrease = canDec;
        canIncrease = canInc;
        updateDescription();
        invalidate();
    }

    public void setSwatches(int... colors) {
        if (colors != null && colors.length > 0) swatches = colors.clone();
        updateDescription();
        invalidate();
    }

    private void updateDescription() {
        StringBuilder sb = new StringBuilder(title);
        if (!subtitle.isEmpty()) sb.append(", ").append(subtitle);
        if (mode == Mode.TOGGLE) sb.append(toggleOn ? ", เปิด" : ", ปิด");
        else if (mode == Mode.STEPPER && !valueText.isEmpty()) sb.append(", ").append(valueText);
        setContentDescription(sb.toString());
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float density = getResources().getDisplayMetrics().density;
        int desiredH = Math.round((subtitle.isEmpty() ? 48f : 58f) * density);
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec),
                resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float density = getResources().getDisplayMetrics().density;
        float cy = h / 2f;
        toggleHit.set(w - 16f * density - 78f * density, cy - 24f * density,
                w - 12f * density, cy + 24f * density);
        minusHit.set(w - 132f * density - 22f * density, cy - 24f * density,
                w - 132f * density + 22f * density, cy + 24f * density);
        plusHit.set(w - 22f * density - 22f * density, cy - 24f * density,
                w - 22f * density + 22f * density, cy + 24f * density);
    }

    private int zoneAt(float x, float y) {
        if (mode == Mode.TOGGLE && toggleHit.contains(x, y)) return 1;
        if (mode == Mode.STEPPER) {
            if (minusHit.contains(x, y)) return 2;
            if (plusHit.contains(x, y)) return 3;
        }
        return 0;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downZone = zoneAt(event.getX(), event.getY());
                pressed = true;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                boolean inside = zoneAt(event.getX(), event.getY()) == downZone;
                if (pressed != inside) {
                    pressed = inside;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                pressed = false;
                invalidate();
                int upZone = zoneAt(event.getX(), event.getY());
                if (upZone == downZone) activate(upZone);
                downZone = -1;
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = false;
                downZone = -1;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void activate(int zone) {
        playSoundEffect(android.view.SoundEffectConstants.CLICK);
        if (zone == 2 && !canDecrease) return;
        if (zone == 3 && !canIncrease) return;
        if (zone == 1) {
            if (listener != null) listener.onRowToggle(this);
        } else if (zone == 2) {
            if (listener != null) listener.onRowStep(this, -1);
        } else if (zone == 3) {
            if (listener != null) listener.onRowStep(this, 1);
        } else {
            if (mode == Mode.TOGGLE && !splitToggle) {
                if (listener != null) listener.onRowToggle(this);
            } else if (listener != null) {
                listener.onRowClick(this);
            }
        }
        sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (listener != null) {
            if (mode == Mode.TOGGLE && !splitToggle) listener.onRowToggle(this);
            else listener.onRowClick(this);
        }
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Button");
        if (mode == Mode.TOGGLE) {
            info.setCheckable(true);
            info.setChecked(toggleOn);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        rowRect.set(3f * density, 3f * density, w - 3f * density, h - 3f * density);
        HudUi.drawRowSurface(canvas, rowRect, density, pressed);

        float cy = h / 2f;
        float iconSize = 22f * density;
        HudUi.drawIcon(canvas, icon, 28f * density, cy, iconSize, HudUi.ICON);

        float textX = 54f * density;
        float rightEdge = w - 38f * density;
        if (mode == Mode.TOGGLE) rightEdge = w - 16f * density - 64f * density;
        else if (mode == Mode.STEPPER) rightEdge = w - 132f * density - 24f * density;
        else if (mode == Mode.SWATCH) rightEdge = w - 44f * density;
        else if (mode == Mode.SWATCH_PAIR) rightEdge = w - 66f * density;
        float maxTextW = Math.max(20f * density, rightEdge - textX);

        boolean hasSub = !subtitle.isEmpty();
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        textPaint.setTextSize(14.5f * density);
        textPaint.setColor(0xFFF2FCFF);
        CharSequence titleOut = TextUtils.ellipsize(title, textPaint, maxTextW, TextUtils.TruncateAt.END);
        float titleY = hasSub ? cy - 8f * density : cy - (textPaint.ascent() + textPaint.descent()) / 2f;
        canvas.drawText(titleOut.toString(), textX, titleY, textPaint);

        if (hasSub) {
            textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            textPaint.setTextSize(12f * density);
            textPaint.setColor(0xFF93B8CE);
            CharSequence subOut = TextUtils.ellipsize(subtitle, textPaint, maxTextW, TextUtils.TruncateAt.END);
            float subY = cy + 10f * density - (textPaint.ascent() + textPaint.descent()) / 2f + 2f * density;
            canvas.drawText(subOut.toString(), textX, subY, textPaint);
        }

        switch (mode) {
            case TOGGLE:
                HudUi.drawToggle(canvas, w - 16f * density - 58f * density, cy - 15f * density, density, toggleOn);
                break;
            case CHEVRON:
                HudUi.drawIcon(canvas, "chevron", w - 24f * density, cy, 18f * density, HudUi.BRIGHT);
                break;
            case SWATCH:
                drawSwatch(canvas, w - 28f * density, cy, 11f * density, swatches[0], true);
                break;
            case SWATCH_PAIR:
                drawSwatch(canvas, w - 48f * density, cy, 9f * density, swatches[0], false);
                drawSwatch(canvas, w - 25f * density, cy, 9f * density,
                        swatches.length > 1 ? swatches[1] : 0xFF40DC80, false);
                break;
            case STEPPER:
                drawStepButton(canvas, w - 132f * density, cy, density, false, canDecrease);
                drawStepButton(canvas, w - 22f * density, cy, density, true, canIncrease);
                Paint vp = new Paint(Paint.ANTI_ALIAS_FLAG);
                vp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                vp.setTextSize(12.5f * density);
                vp.setColor(0xFFEAF8FF);
                vp.setTextAlign(Paint.Align.CENTER);
                Paint.FontMetrics fm = vp.getFontMetrics();
                canvas.drawText(valueText, w - 77f * density, cy - (fm.ascent + fm.descent) / 2f, vp);
                break;
            default:
                break;
        }
    }

    private void drawSwatch(Canvas canvas, float cx, float cy, float radius, int color, boolean ring) {
        float density = getResources().getDisplayMetrics().density;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        canvas.drawCircle(cx, cy, radius, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth((ring ? 1.8f : 1.3f) * density);
        p.setColor(ring ? 0xFFCCFDFF : 0xCCE8FCFF);
        canvas.drawCircle(cx, cy, radius, p);
    }

    private void drawStepButton(Canvas canvas, float cx, float cy, float density, boolean plus, boolean enabled) {
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(enabled ? 0xFF10304E : 0xFF0A1B2C);
        canvas.drawCircle(cx, cy, 15f * density, fill);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(1.5f * density);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(enabled ? 0xFF4DE8FF : 0x556B8EA6);
        canvas.drawCircle(cx, cy, 15f * density, stroke);
        float arm = 5.2f * density;
        canvas.drawLine(cx - arm, cy, cx + arm, cy, stroke);
        if (plus) canvas.drawLine(cx, cy - arm, cx, cy + arm, stroke);
    }
}

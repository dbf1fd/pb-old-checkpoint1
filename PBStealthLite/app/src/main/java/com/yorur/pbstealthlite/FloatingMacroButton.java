package com.yorur.pbstealthlite;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.TextView;

/** Draggable circular assist button (port of PBStealthGecko-marcroIOS FloatingControlView). */
public final class FloatingMacroButton extends TextView {
    public interface Listener {
        void onHoldChanged(boolean held);
        void onTap();
        void onMoved(int x, int y);
        void onDragEnd(int x, int y, int parentW, int parentH, int size);
        void onGameTouch(float rawX, float rawY, int action);
    }

    private final Listener listener;
    private final GradientDrawable bg;
    private final int touchSlop;
    private float baseAlpha = 0.92f;
    private int colorRgb = 0xFFFFFF;
    private boolean pressedVisual = false;
    private boolean activeVisual = false;
    private float downRawX, downRawY;
    private int startLeft, startTop;
    private boolean dragging, holdActive;
    private boolean dragEnabled = false, actionsEnabled = true;
    private boolean forwarding = false;
    private long downAt;

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public FloatingMacroButton(Context ctx, String label, int color, Listener l) {
        super(ctx);
        listener = l;
        touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop() + dp(ctx, 4);
        setText(label);
        setTextColor(Color.WHITE);
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        setTypeface(Typeface.DEFAULT_BOLD);
        setGravity(Gravity.CENTER);
        setMaxLines(2);
        setSingleLine(false);
        setIncludeFontPadding(false);
        setPadding(0, 0, 0, 0);
        colorRgb = color & 0xFFFFFF;
        bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(colorRgb | 0xD9000000);
        bg.setStroke(Math.max(1, dp(ctx, 1)), 0x66FFFFFF);
        setBackground(bg);
        setElevation(dp(ctx, 4));
        setClickable(true);
        setFocusable(false);
        setAlpha(baseAlpha);
    }

    public void setButtonColor(int rgb) {
        colorRgb = rgb & 0xFFFFFF;
        applyVisual();
    }

    public void setActiveState(boolean active) {
        if (activeVisual == active) return;
        activeVisual = active;
        applyVisual();
    }

    private void styleBg(boolean highlight) {
        int strokeUnit = Math.max(1, dp(getContext(), 1));
        bg.setColor(colorRgb | (highlight ? 0xFF000000 : 0xD9000000));
        bg.setStroke(highlight ? strokeUnit * 3 : strokeUnit, highlight ? 0xFFFFFFFF : 0x66FFFFFF);
    }

    private void applyVisual() {
        boolean highlight = pressedVisual || activeVisual;
        styleBg(highlight);
        setScaleX(highlight ? 1.08f : 1f);
        setScaleY(highlight ? 1.08f : 1f);
        invalidate();
    }

    private void setPressedVisual(boolean pressed) {
        if (pressedVisual == pressed) return;
        pressedVisual = pressed;
        applyVisual();
    }

    public void setButtonAlpha(float a) {
        baseAlpha = Math.max(0.2f, Math.min(1f, a));
        setAlpha(baseAlpha);
    }

    /** HUD edit mode: drag moves the button; normal mode: touch only fires/holds. */
    public void setEditMode(boolean edit) {
        dragEnabled = edit;
        actionsEnabled = !edit;
        if (!edit) {
            dragging = false;
            holdActive = false;
            forwarding = false;
        }
    }

    public void setButtonSizeDp(int sizeDp) {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(7f, Math.min(13f, 9f * sizeDp / 58f)));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = e.getRawX();
                downRawY = e.getRawY();
                startLeft = getLeft();
                startTop = getTop();
                dragging = false;
                forwarding = false;
                downAt = SystemClock.uptimeMillis();
                if (actionsEnabled) {
                    holdActive = true;
                    setPressedVisual(true);
                    listener.onHoldChanged(true);
                } else {
                    holdActive = false;
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getRawX() - downRawX;
                float dy = e.getRawY() - downRawY;
                if (dragEnabled && !dragging && Math.hypot(dx, dy) > touchSlop) {
                    dragging = true;
                }
                if (!dragEnabled && actionsEnabled) {
                    float dist = (float) Math.hypot(dx, dy);
                    if (!forwarding && dist > touchSlop) {
                        forwarding = true;
                        listener.onGameTouch(downRawX, downRawY, MotionEvent.ACTION_DOWN);
                        listener.onGameTouch(e.getRawX(), e.getRawY(), MotionEvent.ACTION_MOVE);
                    } else if (forwarding) {
                        listener.onGameTouch(e.getRawX(), e.getRawY(), MotionEvent.ACTION_MOVE);
                    }
                }
                if (dragging && getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) getLayoutParams();
                    int pw = getParent() instanceof android.view.View ? ((android.view.View) getParent()).getWidth() : 0;
                    int ph = getParent() instanceof android.view.View ? ((android.view.View) getParent()).getHeight() : 0;
                    int nx = startLeft + Math.round(dx);
                    int ny = startTop + Math.round(dy);
                    if (pw > 0) nx = Math.max(0, Math.min(Math.max(0, pw - getWidth()), nx));
                    if (ph > 0) ny = Math.max(0, Math.min(Math.max(0, ph - getHeight()), ny));
                    if (lp.leftMargin != nx || lp.topMargin != ny) {
                        lp.leftMargin = nx;
                        lp.topMargin = ny;
                        setLayoutParams(lp);
                        listener.onMoved(nx, ny);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                setPressedVisual(false);
                if (dragging) {
                    dragging = false;
                    int pw = getParent() instanceof android.view.View ? ((android.view.View) getParent()).getWidth() : 0;
                    int ph = getParent() instanceof android.view.View ? ((android.view.View) getParent()).getHeight() : 0;
                    listener.onDragEnd(getLeft(), getTop(), pw, ph, getWidth());
                } else if (actionsEnabled) {
                    long dur = SystemClock.uptimeMillis() - downAt;
                    boolean wasForwarding = forwarding;
                    forwarding = false;
                    if (wasForwarding) listener.onGameTouch(e.getRawX(), e.getRawY(), MotionEvent.ACTION_UP);
                    if (holdActive) {
                        holdActive = false;
                        listener.onHoldChanged(false);
                    }
                    if (!wasForwarding && dur < 260L) listener.onTap();
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                setPressedVisual(false);
                dragging = false;
                if (forwarding) {
                    forwarding = false;
                    listener.onGameTouch(e.getRawX(), e.getRawY(), MotionEvent.ACTION_CANCEL);
                }
                if (holdActive) {
                    holdActive = false;
                    listener.onHoldChanged(false);
                }
                return true;
            }
            default:
                return super.onTouchEvent(e);
        }
    }
}

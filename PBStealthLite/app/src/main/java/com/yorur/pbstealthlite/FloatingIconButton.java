package com.yorur.pbstealthlite;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Floating PB launcher icon: single tap opens/closes the settings panel (fallback for devices
 * where the 3-finger double-tap is unreliable); drag moves it anywhere and persists the spot.
 */
public final class FloatingIconButton extends ImageView {
    public interface Listener {
        void onToggle();
        void onMoved(int x, int y);
        void onDragEnd(int x, int y, int parentW, int parentH, int size);
    }

    private final Listener listener;
    private final GradientDrawable bg;
    private final int touchSlop;
    private final int stroke;
    private float downRawX, downRawY;
    private int startLeft, startTop;
    private int curLeft, curTop;
    private boolean dragging;
    private boolean active;
    private long downAt;

    public boolean isDragging() { return dragging; }

    private static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public FloatingIconButton(Context ctx, Listener l) {
        super(ctx);
        listener = l;
        touchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop() + dp(ctx, 3);
        stroke = Math.max(1, dp(ctx, 2));
        setImageResource(R.mipmap.ic_launcher);
        setScaleType(ScaleType.CENTER_CROP);
        setPadding(dp(ctx, 5), dp(ctx, 5), dp(ctx, 5), dp(ctx, 5));
        bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xE6141822);
        bg.setStroke(stroke, 0xCC64D2FF);
        setBackground(bg);
        setElevation(dp(ctx, 10));
        setClipToOutline(true);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        setClickable(true);
        setFocusable(false);
        setContentDescription("PB menu");
        setAlpha(0.92f);
    }

    /** Highlights the icon while the panel is open. */
    public void setActive(boolean on) {
        if (active == on) return;
        active = on;
        bg.setColor(active ? 0xF20A84FF : 0xE6141822);
        bg.setStroke(stroke, active ? 0xFFFFFFFF : 0xCC64D2FF);
        invalidate();
    }

    private void setPressedVisual(boolean pressed) {
        setScaleX(pressed ? 1.08f : 1f);
        setScaleY(pressed ? 1.08f : 1f);
        setAlpha(pressed ? 1f : 0.92f);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = e.getRawX();
                downRawY = e.getRawY();
                if (getLayoutParams() instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams lp0 = (FrameLayout.LayoutParams) getLayoutParams();
                    startLeft = lp0.leftMargin;
                    startTop = lp0.topMargin;
                } else {
                    startLeft = getLeft();
                    startTop = getTop();
                }
                curLeft = startLeft;
                curTop = startTop;
                dragging = false;
                downAt = SystemClock.uptimeMillis();
                setPressedVisual(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getRawX() - downRawX;
                float dy = e.getRawY() - downRawY;
                if (!dragging && Math.hypot(dx, dy) > touchSlop) dragging = true;
                if (dragging && getLayoutParams() instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
                    View parent = getParent() instanceof View ? (View) getParent() : null;
                    int pw = parent != null ? parent.getWidth() : 0;
                    int ph = parent != null ? parent.getHeight() : 0;
                    int nx = startLeft + Math.round(dx);
                    int ny = startTop + Math.round(dy);
                    if (pw > 0) nx = Math.max(0, Math.min(Math.max(0, pw - getWidth()), nx));
                    if (ph > 0) ny = Math.max(0, Math.min(Math.max(0, ph - getHeight()), ny));
                    if (lp.leftMargin != nx || lp.topMargin != ny) {
                        lp.leftMargin = nx;
                        lp.topMargin = ny;
                        curLeft = nx;
                        curTop = ny;
                        setLayoutParams(lp);
                        if (listener != null) listener.onMoved(nx, ny);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                setPressedVisual(false);
                if (dragging) {
                    dragging = false;
                    View parent = getParent() instanceof View ? (View) getParent() : null;
                    int pw = parent != null ? parent.getWidth() : 0;
                    int ph = parent != null ? parent.getHeight() : 0;
                    if (listener != null) listener.onDragEnd(curLeft, curTop, pw, ph, getWidth());
                } else if (SystemClock.uptimeMillis() - downAt < 480L) {
                    performClick();
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                setPressedVisual(false);
                dragging = false;
                return true;
            default:
                return super.onTouchEvent(e);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (listener != null) listener.onToggle();
        return true;
    }
}

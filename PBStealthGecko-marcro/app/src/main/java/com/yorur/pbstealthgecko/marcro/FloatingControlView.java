package com.yorur.pbstealthgecko.marcro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Draggable circular hold button (port of FloatingControlView.swift over the Android
    forwarding machinery of v0.3.36).

    Normal mode: press = hold (active until release / cancel), a drag past touch slop with
    scrollPassthrough forwards the gesture to the page so the screen scrolls and the hold ends
    via onHoldCancel on release (no tap heuristic).
    Edit mode: drag to reposition, released position reported through onMoved. */
public final class FloatingControlView extends View {
    public interface Listener {
        void onHoldStart();
        void onHoldEnd();
        void onHoldCancel();
        void onMoved(int x, int y);
        /** Touch stream for the game page (parent coordinates, copies — callee recycles). */
        void onForwardTouch(MotionEvent event);
    }

    private final int touchSlop;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Listener listener;
    private String labelText = "AIM";
    private int accentColor = 0xFF39C8E8;
    private boolean holding;
    private boolean pressed;
    private boolean dragging;
    private boolean editMode;
    private boolean scrollPassthrough;
    private boolean forwarding;
    private MotionEvent downEvent;
    private float downRawX, downRawY;
    private int startX, startY, lastX, lastY;

    public FloatingControlView(Context context) {
        super(context);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true);
        setFocusable(true);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    public void setListener(Listener l) { this.listener = l; }
    public void setLabel(String label) { this.labelText = label == null ? "" : label; invalidate(); }
    public void setAccent(int color) { this.accentColor = color; invalidate(); }
    public void setEditMode(boolean v) {
        if (editMode != v) {
            editMode = v;
            if (editMode && holding) { holding = false; if (listener != null) listener.onHoldEnd(); }
            invalidate();
        }
    }
    public boolean isEditMode() { return editMode; }

    public void setScrollPassthrough(boolean v) {
        scrollPassthrough = v;
        if (!v && forwarding) {
            endForwarding();
            forwarding = false;
            if (holding) { holding = false; if (listener != null) listener.onHoldCancel(); }
            invalidate();
        }
    }

    public void setHolding(boolean v) {
        if (holding != v) { holding = v; invalidate(); }
    }

    /** Ends a forwarding gesture taken over by the window dispatcher. Silent (no callbacks). */
    public void cancelForwarding() {
        if (forwarding || holding || pressed || dragging || downEvent != null) {
            forwarding = false;
            dragging = false;
            pressed = false;
            holding = false;
            endForwarding();
            invalidate();
        }
    }

    private MotionEvent toParent(MotionEvent e) {
        e.offsetLocation(getX(), getY());
        return e;
    }

    private void endForwarding() {
        forwarding = false;
        if (downEvent != null) { downEvent.recycle(); downEvent = null; }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) / 2f - 2f * d;

        int tint = (accentColor & 0x00FFFFFF) | 0xFF000000;
        int holdFill = (accentColor & 0x00FFFFFF) | 0xDB000000;
        int fill = holding ? holdFill : (editMode ? 0xE02A3345 : 0xCC111821);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth((editMode ? 2.2f : 1.8f) * d);
        paint.setColor(holding ? 0xFFFFFFFF : (editMode ? 0xFFFFD166 : tint));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFF2FCFF);
        float scale = labelText.length() > 3 ? 0.34f : 0.44f;
        paint.setTextSize(Math.min(14f * d, Math.max(9f * d, r * scale)));
        Paint.FontMetrics fm = paint.getFontMetrics();
        canvas.drawText(labelText, cx, cy - (fm.ascent + fm.descent) / 2f, paint);
        if (holding) {
            paint.setColor(0xFF63F6FF);
            canvas.drawCircle(cx + r * 0.56f, cy - r * 0.56f, 3.2f * d, paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                startX = Math.round(getX());
                startY = Math.round(getY());
                lastX = startX;
                lastY = startY;
                dragging = false;
                forwarding = false;
                pressed = true;
                endForwarding();
                if (!editMode) {
                    holding = true;
                    if (listener != null) listener.onHoldStart();
                    if (scrollPassthrough) downEvent = MotionEvent.obtain(event);
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (editMode) {
                    float dx = event.getRawX() - downRawX;
                    float dy = event.getRawY() - downRawY;
                    if (!dragging && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) dragging = true;
                    if (dragging && getParent() instanceof View) {
                        View parent = (View) getParent();
                        int maxX = Math.max(0, parent.getWidth() - getWidth());
                        int maxY = Math.max(0, parent.getHeight() - getHeight());
                        int nx = Math.max(0, Math.min(maxX, Math.round(startX + dx)));
                        int ny = Math.max(0, Math.min(maxY, Math.round(startY + dy)));
                        if (nx != lastX || ny != lastY) {
                            lastX = nx; lastY = ny;
                            setX(nx); setY(ny);
                        }
                    }
                    return true;
                }
                if (scrollPassthrough) {
                    float adx = event.getRawX() - downRawX;
                    float ady = event.getRawY() - downRawY;
                    if (!forwarding && (Math.abs(adx) > touchSlop || Math.abs(ady) > touchSlop)) {
                        if (downEvent == null) return true;
                        // Hold stays active while the finger drags across the screen (iOS parity);
                        // the hold ends through onHoldCancel on release / cancel.
                        forwarding = true;
                        if (listener != null) listener.onForwardTouch(toParent(MotionEvent.obtain(downEvent)));
                        invalidate();
                    }
                    if (forwarding) {
                        if (listener != null) listener.onForwardTouch(toParent(MotionEvent.obtain(event)));
                        return true;
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (editMode) {
                    if (dragging && listener != null) listener.onMoved(lastX, lastY);
                    dragging = false;
                    pressed = false;
                    invalidate();
                    return true;
                }
                if (forwarding) {
                    if (listener != null) listener.onForwardTouch(toParent(MotionEvent.obtain(event)));
                    endForwarding();
                    dragging = false;
                    pressed = false;
                    if (holding) { holding = false; if (listener != null) listener.onHoldCancel(); }
                    invalidate();
                    return true;
                }
                if (holding) { holding = false; if (listener != null) listener.onHoldEnd(); }
                endForwarding();
                dragging = false;
                pressed = false;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (forwarding) {
                    if (listener != null) {
                        MotionEvent cancel = MotionEvent.obtain(event);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        listener.onForwardTouch(toParent(cancel));
                    }
                    endForwarding();
                    dragging = false;
                    pressed = false;
                    if (holding) { holding = false; if (listener != null) listener.onHoldCancel(); }
                    invalidate();
                    return true;
                }
                if (holding) { holding = false; if (listener != null) listener.onHoldCancel(); }
                endForwarding();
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
}

package com.yorur.pbstealthlite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/** Draggable circular hold button — port of PBStealthIOS FloatingControlView.swift. */
public final class FloatingControlView extends View {
    public interface Listener {
        void onHold(String key, boolean down);
        void onForward(String key, String phase, float rawX, float rawY);
    }

    private final String key, label;
    private final int accentColor;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean pressed, editMode, forwarding;
    private boolean scrollPassthrough = true;
    private float downRawX, downRawY, beganRawX, beganRawY;
    private int startMarginX, startMarginY;
    private Listener listener;

    public FloatingControlView(Context c, String key, String label, int accentColor) {
        super(c);
        this.key = key;
        this.label = label;
        this.accentColor = accentColor & 0xFFFFFF;
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setFakeBoldText(true);
        setClickable(true);
        setFocusable(false);
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    public String getKey() { return key; }
    public void setListener(Listener l) { listener = l; }
    public void setScrollPassthrough(boolean on) { scrollPassthrough = on; }

    public void setEditMode(boolean on) {
        if (editMode == on) return;
        if (on && pressed) releaseHold();
        editMode = on;
        invalidate();
    }
    public boolean isEditMode() { return editMode; }

    public void setDiameter(int px) {
        ViewGroup.LayoutParams lp = getLayoutParams();
        if (lp != null && lp.width != px) {
            lp.width = px; lp.height = px;
            setLayoutParams(lp);
        }
    }

    public void savePosition() {
        ViewGroup.LayoutParams lp = getLayoutParams();
        if (lp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams f = (FrameLayout.LayoutParams) lp;
            Prefs.putInt(getContext(), "float_" + key + "_x", f.leftMargin);
            Prefs.putInt(getContext(), "float_" + key + "_y", f.topMargin);
        }
    }

    private void releaseHold() {
        if (!pressed) return;
        pressed = false;
        invalidate();
        if (listener != null) listener.onHold(key, false);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float rawX = e.getRawX(), rawY = e.getRawY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                forwarding = false;
                if (editMode) {
                    downRawX = rawX; downRawY = rawY;
                    ViewGroup.LayoutParams lp = getLayoutParams();
                    if (lp instanceof FrameLayout.LayoutParams) {
                        startMarginX = ((FrameLayout.LayoutParams) lp).leftMargin;
                        startMarginY = ((FrameLayout.LayoutParams) lp).topMargin;
                    }
                    setPressed(true);
                    invalidate();
                    return true;
                }
                beganRawX = rawX; beganRawY = rawY;
                if (!pressed) {
                    pressed = true;
                    invalidate();
                    if (listener != null) listener.onHold(key, true);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (editMode) {
                    ViewGroup.LayoutParams lp = getLayoutParams();
                    if (lp instanceof FrameLayout.LayoutParams) {
                        FrameLayout.LayoutParams f = (FrameLayout.LayoutParams) lp;
                        float dx = rawX - downRawX, dy = rawY - downRawY;
                        int nx = Math.round(startMarginX + dx), ny = Math.round(startMarginY + dy);
                        int maxX = Integer.MAX_VALUE, maxY = Integer.MAX_VALUE;
                        if (getParent() instanceof View) {
                            View pv = (View) getParent();
                            maxX = pv.getWidth() - getWidth();
                            maxY = pv.getHeight() - getHeight();
                        }
                        int pad = Math.round(dp(4));
                        f.leftMargin = Math.max(pad, maxX > pad ? Math.min(maxX - pad, nx) : nx);
                        f.topMargin = Math.max(pad, maxY > pad ? Math.min(maxY - pad, ny) : ny);
                        setLayoutParams(f);
                    }
                    return true;
                }
                if (scrollPassthrough) {
                    if (!forwarding) {
                        float dx = rawX - beganRawX, dy = rawY - beganRawY;
                        if (Math.hypot(dx, dy) <= dp(8)) return true;
                        forwarding = true;
                        if (listener != null) {
                            listener.onForward(key, "start", beganRawX, beganRawY);
                            listener.onForward(key, "move", rawX, rawY);
                        }
                    } else if (listener != null) {
                        listener.onForward(key, "move", rawX, rawY);
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (editMode) {
                    savePosition();
                    setPressed(false);
                    invalidate();
                    return true;
                }
                if (forwarding) {
                    forwarding = false;
                    if (listener != null) listener.onForward(key, "end", rawX, rawY);
                }
                releaseHold();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (editMode) {
                    savePosition();
                    setPressed(false);
                    invalidate();
                    return true;
                }
                if (forwarding) {
                    forwarding = false;
                    if (listener != null) listener.onForward(key, "cancel", rawX, rawY);
                }
                releaseHold();
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w * 0.5f, cy = h * 0.5f;
        float r = Math.min(w, h) * 0.5f - dp(2);
        if (r <= 0) return;

        int fillColor;
        if (pressed) fillColor = Color.argb(219, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor));
        else if (editMode) fillColor = Color.argb(224, 42, 51, 69);
        else fillColor = Color.argb(204, 17, 24, 33);
        fill.setColor(fillColor);
        c.drawCircle(cx, cy, r, fill);

        int strokeColor = pressed ? Color.WHITE : (editMode ? Color.rgb(255, 209, 102) : accentColor);
        stroke.setColor(strokeColor);
        stroke.setStrokeWidth(dp(editMode ? 2.2f : 1.8f));
        c.drawCircle(cx, cy, r, stroke);

        float fontSize = Math.min(dp(14), Math.max(dp(9), r * (label.length() > 3 ? 0.34f : 0.44f)));
        text.setTextSize(fontSize);
        text.setColor(Color.rgb(242, 252, 255));
        Paint.FontMetrics fm = text.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) * 0.5f;
        c.drawText(label, cx, baseline, text);

        if (pressed) {
            fill.setColor(Color.rgb(99, 246, 255));
            float dotR = dp(3.2f);
            c.drawCircle(cx + r * 0.56f, cy - r * 0.56f, dotR, fill);
        }
    }
}

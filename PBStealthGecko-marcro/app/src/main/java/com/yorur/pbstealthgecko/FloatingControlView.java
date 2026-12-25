package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Small draggable floating control: gear opens the menu, AIM is a circular hold button. */
public final class FloatingControlView extends View {
    public interface Listener {
        void onTap();
        void onHoldStart();
        void onHoldEnd();
        void onMoved(int x, int y);

        /** Hold ended because the gesture turned into a scroll drag (no tap heuristic). */
        default void onScrollStart() {
            onHoldEnd();
        }

        /** Touch stream forwarded to the page below so the screen scrolls (parent coordinates). */
        default void onForwardTouch(MotionEvent event) {
            event.recycle();
        }
    }

    private final boolean aimStyle;
    private final int touchSlop;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private Listener listener;
    private String labelText;
    private int accentColor = 0xFF39C8E8;
    private boolean pressed;
    private boolean holding;
    private boolean dragging;
    private boolean editMode;
    private boolean scrollPassthrough;
    private boolean forwarding;
    private MotionEvent downEvent;
    private float downRawX;
    private float downRawY;
    private int startX;
    private int startY;
    private int lastX;
    private int lastY;

    public FloatingControlView(Context context, boolean aimStyle) {
        super(context);
        this.aimStyle = aimStyle;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true);
        setFocusable(true);
        setContentDescription(aimStyle ? "ปุ่มกดค้าง Aim" : "เปิดเมนู");
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setLabel(String label) {
        this.labelText = label;
        setContentDescription(label == null ? "ปุ่มกดค้าง" : label + " กดค้าง");
        invalidate();
    }

    public void setAccent(int color) {
        this.accentColor = color;
        invalidate();
    }

    public void setEditMode(boolean value) {
        if (editMode != value) {
            editMode = value;
            if (editMode) {
                holding = false;
                pressed = false;
            }
            invalidate();
        }
    }

    public boolean isEditMode() {
        return editMode;
    }

    /**
     * When true a drag that starts on this button is handed to the page below instead of being
     * swallowed, so the screen still scrolls while the assist button is active. Default false keeps
     * the original capture behavior.
     */
    public void setScrollPassthrough(boolean value) {
        if (scrollPassthrough != value) {
            scrollPassthrough = value;
            if (!value && forwarding) {
                if (listener != null && downEvent != null) {
                    MotionEvent cancel = MotionEvent.obtain(downEvent);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    listener.onForwardTouch(toParent(cancel));
                }
                endForwarding();
                invalidate();
            }
        }
    }

    public boolean isScrollPassthrough() {
        return scrollPassthrough;
    }

    /**
     * Ends a forwarding gesture that was taken over by the window dispatcher (finger moved outside
     * the button bounds and the Activity now owns the stream). Silent: no tap/hold callbacks.
     */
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

    private MotionEvent toParent(MotionEvent event) {
        event.offsetLocation(getX(), getY());
        return event;
    }

    private void endForwarding() {
        forwarding = false;
        if (downEvent != null) {
            downEvent.recycle();
            downEvent = null;
        }
    }

    public void setHolding(boolean value) {
        if (holding != value) {
            holding = value;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) / 2f - 1.5f * d;
        paint.setStyle(Paint.Style.FILL);

        if (aimStyle) {
            int tint = (accentColor & 0x00FFFFFF) | 0xFF000000;
            int holdFill = (accentColor & 0x00FFFFFF) | 0xDD000000;
            int idleFill = (pressed ? 0xDD163A52 : (editMode ? 0xDD2A3345 : 0xCC111821));
            paint.setColor(holding ? holdFill : idleFill);
            canvas.drawCircle(cx, cy, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth((editMode ? 2.2f : 1.8f) * d);
            paint.setColor(holding ? 0xFFFFFFFF : (editMode ? 0xFFFFD166 : tint));
            canvas.drawCircle(cx, cy, r, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFF2FCFF);
            String label = labelText == null ? "AIM" : labelText;
            float scale = label.length() > 3 ? 0.30f : 0.40f;
            paint.setTextSize(Math.min(15f * d, Math.max(8f * d, r * scale)));
            Paint.FontMetrics fm = paint.getFontMetrics();
            canvas.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, paint);
            if (holding) {
                paint.setColor(0xFF63F6FF);
                canvas.drawCircle(cx + r * 0.58f, cy - r * 0.58f, 3f * d, paint);
            }
            return;
        }

        paint.setColor(pressed ? 0xEE16324A : 0xCC111821);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.6f * d);
        paint.setColor(pressed ? 0xFF8CF8FF : 0xFF39C8E8);
        canvas.drawCircle(cx, cy, r, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFE8F8FF);
        for (int i = 0; i < 8; i++) {
            canvas.save();
            canvas.rotate(i * 45f, cx, cy);
            canvas.drawRoundRect(cx - 2.2f * d, cy - r * 0.72f,
                    cx + 2.2f * d, cy - r * 0.40f, 1.2f * d, 1.2f * d, paint);
            canvas.restore();
        }
        canvas.drawCircle(cx, cy, r * 0.44f, paint);
        paint.setColor(pressed ? 0xEE16324A : 0xCC111821);
        canvas.drawCircle(cx, cy, r * 0.19f, paint);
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
                pressed = true;
                endForwarding();
                if (aimStyle && !editMode) {
                    holding = true;
                    if (listener != null) listener.onHoldStart();
                    if (scrollPassthrough) downEvent = MotionEvent.obtain(event);
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (aimStyle && !editMode) {
                    if (scrollPassthrough) {
                        float adx = event.getRawX() - downRawX;
                        float ady = event.getRawY() - downRawY;
                        if (!forwarding && (Math.abs(adx) > touchSlop || Math.abs(ady) > touchSlop)) {
                            // No captured DOWN (setting toggled mid-gesture, MOVE without DOWN):
                            // cannot open a valid touch stream for the page, stay in hold mode.
                            if (downEvent == null) return true;
                            if (holding) {
                                holding = false;
                                if (listener != null) listener.onScrollStart();
                            }
                            pressed = false;
                            forwarding = true;
                            if (listener != null) {
                                listener.onForwardTouch(toParent(MotionEvent.obtain(downEvent)));
                            }
                            invalidate();
                        }
                        if (forwarding) {
                            if (listener != null) {
                                listener.onForwardTouch(toParent(MotionEvent.obtain(event)));
                            }
                            return true;
                        }
                    }
                    // Hold mode never moves the button; layout changes happen only in edit mode.
                    return true;
                }
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (!dragging && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                    dragging = true;
                    if (aimStyle && holding) {
                        holding = false;
                        if (listener != null) listener.onHoldEnd();
                    }
                }
                if (dragging && getParent() instanceof View) {
                    View parent = (View) getParent();
                    int maxX = Math.max(0, parent.getWidth() - getWidth());
                    int maxY = Math.max(0, parent.getHeight() - getHeight());
                    int nx = Math.max(0, Math.min(maxX, Math.round(startX + dx)));
                    int ny = Math.max(0, Math.min(maxY, Math.round(startY + dy)));
                    if (nx != lastX || ny != lastY) {
                        lastX = nx;
                        lastY = ny;
                        setX(nx);
                        setY(ny);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (forwarding) {
                    if (listener != null) {
                        listener.onForwardTouch(toParent(MotionEvent.obtain(event)));
                    }
                    endForwarding();
                    dragging = false;
                    pressed = false;
                    invalidate();
                    return true;
                }
                if (dragging) {
                    if (listener != null) listener.onMoved(lastX, lastY);
                } else if (aimStyle) {
                    if (holding) {
                        holding = false;
                        if (listener != null) listener.onHoldEnd();
                    }
                } else {
                    performClick();
                }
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
                    invalidate();
                    return true;
                }
                if (aimStyle && holding) {
                    holding = false;
                    if (listener != null) listener.onHoldEnd();
                }
                endForwarding();
                dragging = false;
                pressed = false;
                invalidate();
                return true;
            default:
                if (forwarding) {
                    if (listener != null) {
                        listener.onForwardTouch(toParent(MotionEvent.obtain(event)));
                    }
                    return true;
                }
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (!aimStyle && listener != null) listener.onTap();
        return true;
    }
}

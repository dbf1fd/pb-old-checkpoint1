package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;

import java.util.Collections;

/**
 * Small draggable floating control: gear opens the menu, AIM is a circular hold button.
 *
 * <p>Gesture ownership is modelled as pointer capture, not as a hit-test: the pointer that lands
 * with ACTION_DOWN is locked to this view for the whole gesture (activePointerId survives until
 * ACTION_UP / ACTION_CANCEL / that pointer lifting). Movement is computed from the captured
 * pointer's raw position only — there is no bounds/contains/hover check anywhere, so a drag keeps
 * producing deltas and forwarded page touch events after the finger leaves the button, anywhere on
 * screen. Extra fingers (ACTION_POINTER_DOWN) never change the captured pointer and never cancel
 * the gesture; a non-active pointer lifting is ignored.
 */
public final class FloatingControlView extends View {
    public interface Listener {
        void onTap();
        void onHoldStart();
        void onHoldEnd();
        void onMoved(int x, int y);

        /** Hold aborted without a tap (system cancel, gesture superseded). */
        default void onHoldCancel() {
            onHoldEnd();
        }

        /**
         * The captured gesture turned into a scroll drag. The hold stays active: the assist action
         * keeps repeating while the finger drags the page, and ends on release/cancel.
         */
        default void onScrollStart() {
        }

        /** Single-pointer touch stream for the page below, in screen/window coordinates. */
        default void onForwardTouch(MotionEvent event) {
            event.recycle();
        }

        /** Forwarded scroll gesture finished (UP or CANCEL already emitted). */
        default void onForwardEnd() {
        }
    }

    /**
     * API-safe raw X/Y for any pointer index. MotionEvent.getRawX(int)/getRawY(int) only exist
     * from API 29; on API 26-28 they throw NoSuchMethodError. Raw position of any pointer is the
     * view-local coordinate plus the view-window offset, and that offset is the same for every
     * pointer in one event, so it can be derived from pointer 0 (getRawX() is API 1+).
     */
    private static float rawXOf(MotionEvent event, int pointerIndex) {
        return event.getX(pointerIndex) + (event.getRawX() - event.getX(0));
    }

    private static float rawYOf(MotionEvent event, int pointerIndex) {
        return event.getY(pointerIndex) + (event.getRawY() - event.getY(0));
    }

    private static float historicalRawXOf(MotionEvent event, int pointerIndex, int h) {
        return event.getHistoricalX(pointerIndex, h) + (event.getRawX() - event.getX(0));
    }

    private static float historicalRawYOf(MotionEvent event, int pointerIndex, int h) {
        return event.getHistoricalY(pointerIndex, h) + (event.getRawY() - event.getY(0));
    }

    private static final int INVALID_POINTER = -1;
    /** Non-zero synthetic pointer id (31) so the forwarded stream never collides with a real
     *  finger's pointer id (0/1...) that GeckoView receives for other touches on screen. */
    public static final int FORWARD_POINTER_ID = 31;

    private final boolean aimStyle;
    private final int touchSlop;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private Listener listener;
    private String labelText;
    private int accentColor = 0xFF39C8E8;

    // Visual state only — never consulted for gesture ownership.
    private boolean pressed;
    private boolean holding;
    private boolean editMode;
    private boolean scrollPassthrough;

    // Pointer capture / drag state. Independent of pressed/hover/bounds.
    private int activePointerId = INVALID_POINTER;
    private boolean gestureActive;
    private boolean dragging;
    private float anchorRawX;
    private float anchorRawY;
    private float lastRawX;
    private float lastRawY;
    private int startX;
    private int startY;
    private int lastX;
    private int lastY;

    // Forwarded page-touch stream. Built as a full-fidelity single-pointer touch (real gesture
    // downTime, real source/deviceId/metaState, TOOL_TYPE_FINGER, pressure/size 1) so GeckoView
    // treats it exactly like a real finger gesture — identical for every consecutive drag.
    private boolean forwarding;
    private long forwardDownTime;
    private float forwardStartRawX;
    private float forwardStartRawY;
    private int forwardSource = InputDevice.SOURCE_TOUCHSCREEN;
    private int forwardDeviceId = -1;
    private int forwardMetaState;
    private int forwardToolType = MotionEvent.TOOL_TYPE_FINGER;
    /** Last eventTime sent on the forwarded stream (keeps timestamps monotonic for VelocityTracker). */
    private long forwardLastEventTime;
    private final MotionEvent.PointerProperties[] fwdProps = new MotionEvent.PointerProperties[1];
    private final MotionEvent.PointerCoords[] fwdCoords = new MotionEvent.PointerCoords[1];

    public FloatingControlView(Context context, boolean aimStyle) {
        super(context);
        this.aimStyle = aimStyle;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        fwdProps[0] = new MotionEvent.PointerProperties();
        fwdProps[0].id = FORWARD_POINTER_ID;
        fwdProps[0].toolType = MotionEvent.TOOL_TYPE_FINGER;
        fwdCoords[0] = new MotionEvent.PointerCoords();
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
            if (editMode) abortGesture(SystemClock.uptimeMillis());
            invalidate();
        }
    }

    public boolean isEditMode() {
        return editMode;
    }

    /**
     * When true a drag that starts on this button is handed to the page below instead of being
     * swallowed, so the screen still scrolls while the assist button is active. Default false keeps
     * the original hold-only behavior. The captured pointer still owns the gesture either way.
     */
    public void setScrollPassthrough(boolean value) {
        if (scrollPassthrough != value) {
            scrollPassthrough = value;
            if (!value && forwarding) {
                // Setting toggled off mid-drag: close the page stream cleanly, keep the gesture.
                emitForward(MotionEvent.ACTION_CANCEL, SystemClock.uptimeMillis(), lastRawX, lastRawY);
                forwarding = false;
                forwardDownTime = 0L;
                if (listener != null) listener.onForwardEnd();
            }
            invalidate();
        }
    }

    public boolean isScrollPassthrough() {
        return scrollPassthrough;
    }

    /** True while a pointer is captured by this view. */
    public boolean isGestureActive() {
        return gestureActive;
    }

    /**
     * Aborts any in-flight captured gesture silently (no tap/hold callbacks; a forwarded page
     * stream gets an ACTION_CANCEL). Used for lifecycle teardown (Activity onPause).
     */
    public void cancelGesture() {
        if (gestureActive || forwarding || pressed || holding) abortGesture(SystemClock.uptimeMillis());
    }

    /**
     * Keep assist buttons near the screen edge from losing the gesture to the system back/home
     * edge swipe, which delivers ACTION_CANCEL to the window.
     */
    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            setSystemGestureExclusionRects(Collections.singletonList(
                    new Rect(0, 0, right - left, bottom - top)));
        }
    }

    public void setHolding(boolean value) {
        if (holding != value) {
            holding = value;
            invalidate();
        }
    }

    // ---- pointer capture plumbing -------------------------------------------------------------

    private void capturePointer(ViewParent parent) {
        gestureActive = true;
        if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
    }

    private void releaseCapture() {
        gestureActive = false;
        activePointerId = INVALID_POINTER;
        dragging = false;
        ViewParent parent = getParent();
        if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
    }

    @Override
    protected void onDetachedFromWindow() {
        abortGesture(SystemClock.uptimeMillis());
        super.onDetachedFromWindow();
    }

    private void emitForward(int action, long eventTime, float rawX, float rawY) {
        if (listener == null) return;
        final long downTime = forwardDownTime > 0L ? forwardDownTime : eventTime;
        if (action == MotionEvent.ACTION_MOVE) {
            // Drop MOVE samples with a non-increasing timestamp: emitting a different position at
            // the same timestamp gives VelocityTracker a zero-dt delta (huge/NaN velocity spike).
            if (eventTime <= forwardLastEventTime) return;
        } else if (action == MotionEvent.ACTION_DOWN) {
            if (eventTime < downTime) eventTime = downTime;
            forwardLastEventTime = eventTime;
        } else {
            // UP/CANCEL must be strictly later than the last MOVE timestamp.
            if (eventTime < downTime) eventTime = downTime;
            if (eventTime <= forwardLastEventTime) eventTime = forwardLastEventTime + 1L;
            forwardLastEventTime = eventTime;
        }
        if (eventTime > forwardLastEventTime) forwardLastEventTime = eventTime;
        fwdProps[0].id = FORWARD_POINTER_ID;
        fwdProps[0].toolType = forwardToolType;
        fwdCoords[0].x = rawX;
        fwdCoords[0].y = rawY;
        fwdCoords[0].pressure = 1.0f;
        fwdCoords[0].size = 1.0f;
        MotionEvent ev = MotionEvent.obtain(downTime, eventTime, action, 1,
                fwdProps, fwdCoords, forwardMetaState, 0, 1f, 1f,
                forwardDeviceId, 0, forwardSource, 0);
        listener.onForwardTouch(ev);
    }

    private void beginForwarding(long fallbackDownTime, float rawX, float rawY) {
        // Keep `holding` true unless the listener suppresses the hold during scroll.
        if (holding && listener != null) listener.onScrollStart();
        pressed = false;
        forwarding = true;
        // DOWN anchors at the ORIGINAL touch-down point with the REAL gesture downTime; the
        // slop-crossing MOVE (sent by the caller for this same event) carries the real elapsed
        // time -> strictly increasing timestamps (no zero-dt VelocityTracker spike), continuous
        // scroll from touch-down (no discarded movement -> a quick drag-release is not a tap).
        final long downAt = forwardDownTime > 0L ? forwardDownTime : fallbackDownTime;
        emitForward(MotionEvent.ACTION_DOWN, downAt, forwardStartRawX, forwardStartRawY);
    }

    /** Clears every bit of gesture state so the next DOWN starts from a clean slate. */
    private void clearGestureState() {
        gestureActive = false;
        activePointerId = INVALID_POINTER;
        dragging = false;
        forwardStartRawX = 0f;
        forwardStartRawY = 0f;
        forwardLastEventTime = 0L;
    }

    private void finishGesture(long eventTime, float rawX, float rawY) {
        final boolean wasForwarding = forwarding;
        final boolean wasDragging = dragging;
        final boolean wasHolding = holding;
        releaseCapture();
        clearGestureState();
        pressed = false;
        if (wasForwarding) {
            emitForward(MotionEvent.ACTION_UP, eventTime, rawX, rawY);
            forwarding = false;
            forwardDownTime = 0L;
            if (listener != null) listener.onForwardEnd();
            if (wasHolding && aimStyle) {
                // A scroll drag release is not a tap: end the hold without the tap heuristic.
                holding = false;
                if (listener != null) listener.onHoldCancel();
            }
        } else if (wasDragging) {
            if (listener != null) listener.onMoved(lastX, lastY);
        } else if (aimStyle) {
            if (wasHolding) {
                holding = false;
                if (listener != null) listener.onHoldEnd();
            }
        } else {
            // Captured pointer released without a drag: tap (also when it is lifted via
            // ACTION_POINTER_UP while another finger stays down).
            performClick();
        }
        invalidate();
    }

    private void abortGesture(long eventTime) {
        if (!gestureActive && !forwarding && !pressed && !holding) return;
        final boolean wasForwarding = forwarding;
        final boolean wasHolding = holding;
        final float rawX = lastRawX;
        final float rawY = lastRawY;
        releaseCapture();
        clearGestureState();
        pressed = false;
        if (wasForwarding) {
            emitForward(MotionEvent.ACTION_CANCEL, eventTime, rawX, rawY);
            forwarding = false;
            forwardDownTime = 0L;
            if (listener != null) listener.onForwardEnd();
        }
        if (wasHolding && aimStyle) {
            holding = false;
            if (listener != null) listener.onHoldCancel();
        }
        invalidate();
    }

    // ---- rendering ----------------------------------------------------------------------------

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

    // ---- touch handling -----------------------------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        final int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN: {
                if (gestureActive || forwarding) abortGesture(event.getEventTime());
                final int index = event.getActionIndex();
                activePointerId = event.getPointerId(index);
                anchorRawX = rawXOf(event, index);
                anchorRawY = rawYOf(event, index);
                lastRawX = anchorRawX;
                lastRawY = anchorRawY;
                startX = Math.round(getX());
                startY = Math.round(getY());
                lastX = startX;
                lastY = startY;
                dragging = false;
                pressed = true;
                // Snapshot the real gesture identity so the forwarded stream is a proper finger
                // touch with the real downTime/downTime/source/deviceId.
                forwardDownTime = event.getDownTime();
                forwardLastEventTime = forwardDownTime;
                forwardMetaState = event.getMetaState();
                forwardDeviceId = event.getDeviceId();
                int src = event.getSource();
                forwardSource = src != 0 ? src : InputDevice.SOURCE_TOUCHSCREEN;
                int tt = event.getToolType(index);
                forwardToolType = tt == MotionEvent.TOOL_TYPE_STYLUS || tt == MotionEvent.TOOL_TYPE_ERASER
                        ? tt : MotionEvent.TOOL_TYPE_FINGER;
                capturePointer(getParent());
                if (aimStyle && !editMode) {
                    holding = true;
                    if (listener != null) listener.onHoldStart();
                    forwardStartRawX = anchorRawX;
                    forwardStartRawY = anchorRawY;
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!gestureActive) return true;
                final int idx = event.findPointerIndex(activePointerId);
                if (idx < 0) return true; // captured pointer absent -> ignore, never cancel
                final float rawX = rawXOf(event, idx);
                final float rawY = rawYOf(event, idx);
                lastRawX = rawX;
                lastRawY = rawY;
                if (aimStyle && !editMode) {
                    if (scrollPassthrough) {
                        if (!forwarding
                                && (Math.abs(rawX - forwardStartRawX) > touchSlop
                                || Math.abs(rawY - forwardStartRawY) > touchSlop)) {
                            beginForwarding(event.getEventTime(), rawX, rawY);
                        }
                        if (forwarding) {
                            // Replay batched historical samples (with their real timestamps) before
                            // the current point: high-refresh frames deliver several samples per
                            // MotionEvent; dropping them made APZ velocity/jitter unstable.
                            final int hs = event.getHistorySize();
                            for (int h = 0; h < hs; h++) {
                                emitForward(MotionEvent.ACTION_MOVE, event.getHistoricalEventTime(h),
                                        historicalRawXOf(event, idx, h),
                                        historicalRawYOf(event, idx, h));
                            }
                            emitForward(MotionEvent.ACTION_MOVE, event.getEventTime(), rawX, rawY);
                        }
                        return true;
                    }
                    // Hold mode never moves the button; movement is still tracked by the captured
                    // pointer so leaving the bounds cannot end the gesture.
                    return true;
                }
                float dx = rawX - anchorRawX;
                float dy = rawY - anchorRawY;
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
            case MotionEvent.ACTION_POINTER_DOWN: {
                // Extra finger: the captured pointer keeps the gesture, nothing changes.
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP: {
                if (!gestureActive) return true;
                final int upIndex = event.getActionIndex();
                if (event.getPointerId(upIndex) != activePointerId) return true;
                finishGesture(event.getEventTime(),
                        rawXOf(event, upIndex), rawYOf(event, upIndex));
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (!gestureActive) return true;
                final int idx = event.findPointerIndex(activePointerId);
                if (idx < 0) {
                    finishGesture(event.getEventTime(), lastRawX, lastRawY);
                } else {
                    finishGesture(event.getEventTime(), rawXOf(event, idx), rawYOf(event, idx));
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                abortGesture(event.getEventTime());
                return true;
            }
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (!aimStyle && listener != null) listener.onTap();
        return true;
    }
}

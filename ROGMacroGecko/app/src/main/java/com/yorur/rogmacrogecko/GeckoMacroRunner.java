package com.yorur.rogmacrogecko;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure Native Android MotionEvent macro executor targeting GeckoView directly.
 * Zero JS injection, gated on RAM-only PayloadRuntime.
 * Merges real physical touchscreen pointers (e.g. left-thumb walk joystick) with
 * synthetic macro/aim pointers bidirectionally so neither ever cancels the other.
 */
public final class GeckoMacroRunner {
    public interface GameFireListener {
        void onGameFireChanged(boolean held);
    }

    private final View targetView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, RunState> runs = new HashMap<>();
    private final Map<String, ActiveTouch> activeTouches = new LinkedHashMap<>();
    private final SparseArray<ActiveTouch> realTouches = new SparseArray<>();
    private GameFireListener gameFireListener;
    private boolean lastGameFireHeld = false;
    private float aiTriggerNx = 0.840f;
    private float aiTriggerNy = 0.635f;
    private float aiTriggerRadiusPx = 110f;
    private boolean dispatchingSynth = false;
    private long gestureDownTime = 0L;
    private long lastEventTime = 0L;

    private static final class ActiveTouch {
        final int pointerId;
        final long downTime;
        float x;
        float y;

        ActiveTouch(int pointerId, long downTime, float x, float y) {
            this.pointerId = pointerId;
            this.downTime = downTime;
            this.x = x;
            this.y = y;
        }
    }

    private static final class RunState {
        long gen;
        boolean running;
        boolean holdLoop;
        boolean toggleLoop;
        int stepIndex;
        Runnable pending;
    }

    public GeckoMacroRunner(View targetView) {
        this.targetView = targetView;
        if (targetView != null) {
            targetView.setOnTouchListener((v, ev) -> onTargetTouch(ev));
        }
    }

    public void setGameFireListener(GameFireListener l) {
        this.gameFireListener = l;
    }

    public synchronized void setAiTriggerZone(float nx, float ny, float radiusPx) {
        this.aiTriggerNx = Math.max(0f, Math.min(1f, nx));
        this.aiTriggerNy = Math.max(0f, Math.min(1f, ny));
        this.aiTriggerRadiusPx = Math.max(32f, radiusPx);
    }

    private void updateGameFireState() {
        GameFireListener l = gameFireListener;
        if (l == null || targetView == null) return;
        int w = targetView.getWidth();
        int h = targetView.getHeight();
        if (w < 100 || h < 100) return;
        float cx = aiTriggerNx * w;
        float cy = aiTriggerNy * h;
        float rSq = aiTriggerRadiusPx * aiTriggerRadiusPx;
        boolean held = false;
        for (int i = 0; i < realTouches.size(); i++) {
            ActiveTouch rt = realTouches.valueAt(i);
            float dx = rt.x - cx;
            float dy = rt.y - cy;
            if (dx * dx + dy * dy <= rSq) {
                held = true;
                break;
            }
        }
        if (held != lastGameFireHeld) {
            lastGameFireHeld = held;
            l.onGameFireChanged(held);
        }
    }

    /**
     * Tracks physical fingers currently held on GeckoView (e.g. walk joystick / right-thumb look)
     * and merges them with active synthetic macro/aim pointers under a single continuous
     * gestureDownTime so GeckoView's PanZoomController never drops moves regardless of touch order.
     */
    private synchronized boolean onTargetTouch(MotionEvent ev) {
        if (dispatchingSynth || ev == null) return false;
        final int act = ev.getActionMasked();
        final long now = ev.getEventTime();
        final boolean hasSynth = !activeTouches.isEmpty();

        if (act == MotionEvent.ACTION_DOWN) {
            if (hasSynth && realTouches.size() > 0) {
                for (int i = realTouches.size() - 1; i >= 0; i--) {
                    int oldPid = realTouches.keyAt(i);
                    dispatchMerged(now, oldPid, false, true);
                    realTouches.removeAt(i);
                }
            } else {
                realTouches.clear();
            }
            int pid = ev.getPointerId(0);
            ActiveTouch rt = new ActiveTouch(pid, ev.getDownTime(), ev.getX(0), ev.getY(0));
            realTouches.put(pid, rt);
            updateGameFireState();
            if (!hasSynth) {
                gestureDownTime = ev.getDownTime();
                lastEventTime = Math.max(lastEventTime, now);
                return false;
            }
            if (gestureDownTime == 0L) gestureDownTime = ev.getDownTime();
            dispatchMerged(now, pid, true, false);
            return true;
        }
        if (act == MotionEvent.ACTION_POINTER_DOWN) {
            int idx = ev.getActionIndex();
            int pid = ev.getPointerId(idx);
            ActiveTouch rt = new ActiveTouch(pid, ev.getDownTime(), ev.getX(idx), ev.getY(idx));
            realTouches.put(pid, rt);
            updateGameFireState();
            boolean mustRewrite = hasSynth || (gestureDownTime != 0L && gestureDownTime != ev.getDownTime());
            if (!mustRewrite) {
                lastEventTime = Math.max(lastEventTime, now);
                return false;
            }
            dispatchMerged(now, pid, true, false);
            return true;
        }
        if (act == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < ev.getPointerCount(); i++) {
                int pid = ev.getPointerId(i);
                ActiveTouch rt = realTouches.get(pid);
                if (rt != null) {
                    rt.x = ev.getX(i);
                    rt.y = ev.getY(i);
                } else {
                    realTouches.put(pid, new ActiveTouch(pid, ev.getDownTime(), ev.getX(i), ev.getY(i)));
                }
            }
            boolean mustRewrite = hasSynth || (gestureDownTime != 0L && gestureDownTime != ev.getDownTime());
            if (!mustRewrite) {
                lastEventTime = Math.max(lastEventTime, now);
                return false;
            }
            dispatchMerged(now, -1, false, false);
            return true;
        }
        if (act == MotionEvent.ACTION_POINTER_UP) {
            int idx = ev.getActionIndex();
            int pid = ev.getPointerId(idx);
            boolean mustRewrite = hasSynth || (gestureDownTime != 0L && gestureDownTime != ev.getDownTime());
            if (mustRewrite) {
                ActiveTouch rt = realTouches.get(pid);
                if (rt != null) {
                    rt.x = ev.getX(idx);
                    rt.y = ev.getY(idx);
                    dispatchMerged(now, pid, false, true);
                }
                realTouches.remove(pid);
                updateGameFireState();
                if (realTouches.size() == 0 && activeTouches.isEmpty()) gestureDownTime = 0L;
                return true;
            }
            realTouches.remove(pid);
            updateGameFireState();
            lastEventTime = Math.max(lastEventTime, now);
            return false;
        }
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            boolean mustRewrite = hasSynth || (gestureDownTime != 0L && gestureDownTime != ev.getDownTime());
            if (mustRewrite) {
                for (int i = realTouches.size() - 1; i >= 0; i--) {
                    int pid = realTouches.keyAt(i);
                    dispatchMerged(now, pid, false, true);
                    realTouches.removeAt(i);
                }
                updateGameFireState();
                if (realTouches.size() == 0 && activeTouches.isEmpty()) gestureDownTime = 0L;
                return true;
            }
            realTouches.clear();
            updateGameFireState();
            if (activeTouches.isEmpty()) gestureDownTime = 0L;
            lastEventTime = Math.max(lastEventTime, now);
            return false;
        }
        return false;
    }

    public synchronized void onTriggerDown(TriggerProfile profile) {
        if (profile == null || targetView == null) return;
        int stepCount = (profile.steps == null) ? 0 : profile.steps.size();
        if (!PayloadRuntime.isReady() || !PayloadRuntime.canExecute(stepCount, profile.enabled, true)) return;

        RunState st = runs.get(profile.id);
        if (st == null) {
            st = new RunState();
            runs.put(profile.id, st);
        }

        if (profile.mode == TriggerProfile.MODE_TOGGLE_LOOP) {
            if (st.toggleLoop) {
                stopTrigger(profile.id);
                return;
            }
            st.gen++;
            st.toggleLoop = true;
            st.holdLoop = false;
            st.stepIndex = 0;
            runStep(profile, st, st.gen);
            return;
        }

        if (profile.mode == TriggerProfile.MODE_HOLD_REPEAT && st.holdLoop) return;
        if (profile.mode == TriggerProfile.MODE_ONCE && st.running) return;

        st.gen++;
        st.holdLoop = (profile.mode == TriggerProfile.MODE_HOLD_REPEAT);
        st.toggleLoop = false;
        st.stepIndex = 0;
        if (st.pending != null) {
            handler.removeCallbacks(st.pending);
            st.pending = null;
        }
        runStep(profile, st, st.gen);
    }

    public synchronized void onTriggerUp(TriggerProfile profile) {
        if (profile == null) return;
        if (profile.mode == TriggerProfile.MODE_HOLD_REPEAT) {
            stopTrigger(profile.id);
        }
    }

    public synchronized void stopTrigger(String profileId) {
        RunState st = runs.get(profileId);
        if (st != null) {
            st.gen++;
            st.holdLoop = false;
            st.toggleLoop = false;
            st.running = false;
            if (st.pending != null) {
                handler.removeCallbacks(st.pending);
                st.pending = null;
            }
        }
        String prefix = "m_" + profileId;
        for (String k : activeTouches.keySet().toArray(new String[0])) {
            if (k.equals(prefix) || k.startsWith(prefix + "_")) {
                releaseTouch(k);
            }
        }
    }

    public synchronized void stopAll() {
        for (String id : runs.keySet()) {
            RunState st = runs.get(id);
            if (st != null) {
                st.gen++;
                st.holdLoop = false;
                st.toggleLoop = false;
                st.running = false;
                if (st.pending != null) {
                    handler.removeCallbacks(st.pending);
                    st.pending = null;
                }
            }
        }
        for (String k : activeTouches.keySet().toArray(new String[0])) {
            releaseTouch(k);
        }
    }

    /** Forward Aim-Drag movement on a trigger button directly to GeckoView using a dedicated pointer slot. */
    public synchronized void onAimDragDown(String slotKey, float x, float y) {
        pressTouch("aim_" + slotKey, x, y);
    }

    public synchronized void onAimDragMove(String slotKey, float x, float y) {
        moveTouch("aim_" + slotKey, x, y);
    }

    public synchronized void onAimDragUp(String slotKey) {
        releaseTouch("aim_" + slotKey);
    }

    private void runStep(TriggerProfile profile, RunState st, long gen) {
        if (gen != st.gen) return;
        List<MacroStep> steps = profile.steps;
        if (st.stepIndex >= steps.size()) {
            if (!(st.holdLoop || st.toggleLoop)) {
                st.running = false;
                return;
            }
            st.stepIndex = 0;
            long gap = Math.max(1L, profile.repeatGapMs);
            schedule(st, gen, gap, () -> runStep(profile, st, gen));
            return;
        }

        MacroStep step = steps.get(st.stepIndex);
        st.running = true;
        if (step.type == MacroStep.Type.SLEEP) {
            st.stepIndex++;
            schedule(st, gen, Math.max(1L, step.durationMs), () -> runStep(profile, st, gen));
            return;
        }

        int w = Math.max(1, targetView.getWidth());
        int h = Math.max(1, targetView.getHeight());
        float nx = profile.targetX;
        float ny = profile.targetY;
        if (step.targetId != null && !step.targetId.isEmpty() && profile.targets != null) {
            for (TargetPoint tp : profile.targets) {
                if (step.targetId.equals(tp.id)) {
                    nx = tp.x;
                    ny = tp.y;
                    break;
                }
            }
        }
        float[] pt = PayloadRuntime.computeTapPoint(nx, ny, w, h);
        if (pt == null) {
            st.running = false;
            return;
        }
        float tx = Math.max(1f, Math.min(w - 1f, pt[0] + step.dx));
        float ty = Math.max(1f, Math.min(h - 1f, pt[1] + step.dy));
        long dur = Math.max(1L, step.durationMs);
        String tid = (step.targetId != null && !step.targetId.isEmpty()) ? step.targetId : "p1";
        String touchKey = "m_" + profile.id + "_" + tid;

        if (step.type == MacroStep.Type.DOWN) {
            pressTouch(touchKey, tx, ty);
            st.stepIndex++;
            runStep(profile, st, gen);
            return;
        }
        if (step.type == MacroStep.Type.UP) {
            releaseTouch(touchKey);
            st.stepIndex++;
            runStep(profile, st, gen);
            return;
        }

        pressTouch(touchKey, tx, ty);
        st.stepIndex++;
        schedule(st, gen, dur, () -> {
            releaseTouch(touchKey);
            runStep(profile, st, gen);
        });
    }

    private void schedule(RunState st, long gen, long delayMs, Runnable action) {
        Runnable r = () -> {
            synchronized (GeckoMacroRunner.this) {
                st.pending = null;
                if (gen == st.gen) action.run();
            }
        };
        st.pending = r;
        handler.postDelayed(r, delayMs);
    }

    private int allocatePointerId() {
        for (int id = 10; id < 28; id++) {
            boolean used = (realTouches.get(id) != null);
            if (!used) {
                for (ActiveTouch at : activeTouches.values()) {
                    if (at.pointerId == id) { used = true; break; }
                }
            }
            if (!used) return id;
        }
        return 29;
    }

    private void pressTouch(String key, float x, float y) {
        if (activeTouches.containsKey(key)) releaseTouch(key);
        long now = SystemClock.uptimeMillis();
        if (realTouches.size() == 0 && activeTouches.isEmpty()) {
            gestureDownTime = now;
        } else if (gestureDownTime == 0L) {
            gestureDownTime = now;
        }
        int pid = allocatePointerId();
        ActiveTouch added = new ActiveTouch(pid, gestureDownTime, x, y);
        activeTouches.put(key, added);
        dispatchMerged(now, pid, true, false);
    }

    private void moveTouch(String key, float x, float y) {
        ActiveTouch t = activeTouches.get(key);
        if (t == null) return;
        t.x = x;
        t.y = y;
        dispatchMerged(SystemClock.uptimeMillis(), t.pointerId, false, false);
    }

    private void releaseTouch(String key) {
        ActiveTouch t = activeTouches.get(key);
        if (t == null) return;
        long now = SystemClock.uptimeMillis();
        dispatchMerged(now, t.pointerId, false, true);
        activeTouches.remove(key);
        if (realTouches.size() == 0 && activeTouches.isEmpty()) {
            gestureDownTime = 0L;
        }
    }

    private void dispatchMerged(long eventTime, int focusPointerId, boolean isDown, boolean isUp) {
        int realCount = realTouches.size();
        int synthCount = activeTouches.size();
        int count = realCount + synthCount;
        if (count <= 0) return;

        if (gestureDownTime == 0L) gestureDownTime = eventTime;
        long downTime = gestureDownTime;
        if (eventTime < downTime) eventTime = downTime;
        if (eventTime < lastEventTime) eventTime = lastEventTime;
        lastEventTime = eventTime;

        int[] loc = new int[2];
        targetView.getLocationOnScreen(loc);
        float ox = loc[0];
        float oy = loc[1];

        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[count];
        int focusIdx = 0;
        int i = 0;

        for (int r = 0; r < realCount; r++) {
            ActiveTouch t = realTouches.valueAt(r);
            if (t.pointerId == focusPointerId) focusIdx = i;
            MotionEvent.PointerProperties pp = new MotionEvent.PointerProperties();
            pp.id = t.pointerId;
            pp.toolType = MotionEvent.TOOL_TYPE_FINGER;
            props[i] = pp;

            MotionEvent.PointerCoords pc = new MotionEvent.PointerCoords();
            // Store raw screen coordinates then offsetLocation(-ox, -oy) so
            // ev.getRawX() - ev.getX() == ox, preventing GeckoView PanZoomController
            // from calling onScreenOriginChanged(0, 0) and shifting taps on notch screens!
            pc.x = t.x + ox;
            pc.y = t.y + oy;
            pc.pressure = 1.0f;
            pc.size = 1.0f;
            coords[i] = pc;
            i++;
        }

        for (ActiveTouch t : activeTouches.values()) {
            if (t.pointerId == focusPointerId) focusIdx = i;
            MotionEvent.PointerProperties pp = new MotionEvent.PointerProperties();
            pp.id = t.pointerId;
            pp.toolType = MotionEvent.TOOL_TYPE_FINGER;
            props[i] = pp;

            MotionEvent.PointerCoords pc = new MotionEvent.PointerCoords();
            pc.x = t.x + ox;
            pc.y = t.y + oy;
            pc.pressure = 1.0f;
            pc.size = 1.0f;
            coords[i] = pc;
            i++;
        }

        int action;
        if (isDown) {
            action = (count == 1)
                    ? MotionEvent.ACTION_DOWN
                    : (MotionEvent.ACTION_POINTER_DOWN | (focusIdx << MotionEvent.ACTION_POINTER_INDEX_SHIFT));
        } else if (isUp) {
            action = (count == 1)
                    ? MotionEvent.ACTION_UP
                    : (MotionEvent.ACTION_POINTER_UP | (focusIdx << MotionEvent.ACTION_POINTER_INDEX_SHIFT));
        } else {
            action = MotionEvent.ACTION_MOVE;
        }

        MotionEvent ev = MotionEvent.obtain(
                downTime, eventTime, action, count, props, coords,
                0, 0, 1.0f, 1.0f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        );
        if (ox != 0f || oy != 0f) {
            ev.offsetLocation(-ox, -oy);
        }
        dispatchingSynth = true;
        try {
            // Call onTouchEvent directly (GeckoView -> PanZoomController.onTouchEvent)
            // instead of re-entrant ViewGroup.dispatchTouchEvent.
            targetView.onTouchEvent(ev);
        } finally {
            dispatchingSynth = false;
            ev.recycle();
        }
    }
}

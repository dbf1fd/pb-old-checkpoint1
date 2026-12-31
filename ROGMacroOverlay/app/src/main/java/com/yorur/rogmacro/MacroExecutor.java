package com.yorur.rogmacro;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Interruptible Hold-Loop Executor for Press(1ms) -> Sleep(5ms) -> Press(90ms):
 * - Runs step-by-step using pure single-stroke startTime=0 gestures (100% compatible with
 *   Android 8/9+ StrokeDescription.continueStroke).
 * - Long presses (e.g. 90ms) are sliced into 15ms continuous continueStroke chunks so releasing
 *   the hold key stops IMMEDIATELY mid-cycle instead of waiting for the 90ms click to finish.
 */
public class MacroExecutor {
    private static final String TAG = "ROGMacro";
    private static final long HOLD_SLICE_MS = 15L;

    private final AccessibilityService service;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean secondaryHeld = new AtomicBoolean(false);
    private final Set<String> heldTriggerIds = new HashSet<>();
    private final Map<String, RunState> activeRuns = new HashMap<>();

    public interface OnStateChange {
        void onMacroActivity(String triggerId, boolean active);
    }

    private OnStateChange listener;

    private static class RunState {
        long generation;
        boolean running;
        boolean holdLoop;
        boolean toggleLoop;
        Runnable pendingNext;
        int stepIndex;
        float curX;
        float curY;
        long remainingHoldMs;
        GestureDescription.StrokeDescription activeStroke;
        int cyclesDone;
    }

    public MacroExecutor(AccessibilityService service) {
        this.service = service;
    }

    public void setListener(OnStateChange listener) {
        this.listener = listener;
    }

    public void setSecondaryHeld(boolean held) {
        secondaryHeld.set(held);
    }

    public boolean isSecondaryHeld() {
        return secondaryHeld.get();
    }

    public synchronized boolean isToggleRunning(String triggerId) {
        RunState st = activeRuns.get(triggerId);
        return st != null && st.toggleLoop;
    }

    private boolean isBlockedBySecondary(TriggerProfile profile) {
        if (!profile.blockWhenSecondaryHeld) return false;
        if (secondaryHeld.get()) return true;
        for (String id : heldTriggerIds) {
            if (!id.equals(profile.id)) return true;
        }
        return false;
    }

    public synchronized void onTriggerDown(TriggerProfile profile, int screenW, int screenH, boolean masterGateOn) {
        if (profile == null) return;
        int stepCount = (profile.steps == null) ? 0 : profile.steps.size();
        if (!PayloadRuntime.isReady() || !PayloadRuntime.canExecute(stepCount, profile.enabled, masterGateOn)) return;
        heldTriggerIds.add(profile.id);
        if (isBlockedBySecondary(profile)) return;

        RunState st = activeRuns.get(profile.id);
        if (st == null) {
            st = new RunState();
            activeRuns.put(profile.id, st);
        }

        if (profile.mode == TriggerProfile.MODE_TOGGLE_LOOP) {
            if (st.toggleLoop) {
                stopTrigger(profile.id);
                return;
            }
            st.generation++;
            st.toggleLoop = true;
            st.holdLoop = false;
            resetCycleState(st);
            if (!st.running) {
                runStep(profile, st, screenW, screenH, st.generation);
            }
            return;
        }

        // Ignore duplicate DOWN while already holding
        if (profile.mode == TriggerProfile.MODE_HOLD_REPEAT && st.holdLoop) return;
        if (profile.mode == TriggerProfile.MODE_ONCE && st.running) return;

        st.generation++;
        st.holdLoop = (profile.mode == TriggerProfile.MODE_HOLD_REPEAT);
        st.toggleLoop = false;
        resetCycleState(st);
        if (st.pendingNext != null) {
            mainHandler.removeCallbacks(st.pendingNext);
            st.pendingNext = null;
        }
        runStep(profile, st, screenW, screenH, st.generation);
    }

    public synchronized void onTriggerUp(TriggerProfile profile) {
        if (profile == null) return;
        heldTriggerIds.remove(profile.id);
        RunState st = activeRuns.get(profile.id);
        if (st == null) return;
        if (profile.mode == TriggerProfile.MODE_HOLD_REPEAT && (st.holdLoop || st.running || st.activeStroke != null)) {
            long wasRemaining = st.remainingHoldMs;
            int stepAtStop = st.stepIndex;
            st.generation++;
            st.holdLoop = false;
            st.running = false;
            st.remainingHoldMs = 0L;
            if (st.pendingNext != null) {
                mainHandler.removeCallbacks(st.pendingNext);
                st.pendingNext = null;
            }
            releaseContinuousStrokeNow(st);
            notifyState(profile.id, false);
            Log.d(TAG, "HOLD_STOP immediate id=" + profile.id
                    + " cycles=" + st.cyclesDone
                    + " step=" + stepAtStop
                    + " abortedRemainingMs=" + wasRemaining);
        }
    }

    public synchronized void stopTrigger(String triggerId) {
        RunState st = activeRuns.get(triggerId);
        if (st == null) return;
        st.generation++;
        st.holdLoop = false;
        st.toggleLoop = false;
        st.running = false;
        st.remainingHoldMs = 0L;
        if (st.pendingNext != null) {
            mainHandler.removeCallbacks(st.pendingNext);
            st.pendingNext = null;
        }
        releaseContinuousStrokeNow(st);
        notifyState(triggerId, false);
    }

    public synchronized void stopAll() {
        heldTriggerIds.clear();
        for (Map.Entry<String, RunState> e : activeRuns.entrySet()) {
            RunState st = e.getValue();
            st.generation++;
            st.holdLoop = false;
            st.toggleLoop = false;
            st.running = false;
            st.remainingHoldMs = 0L;
            if (st.pendingNext != null) {
                mainHandler.removeCallbacks(st.pendingNext);
                st.pendingNext = null;
            }
            releaseContinuousStrokeNow(st);
            notifyState(e.getKey(), false);
        }
    }

    private void resetCycleState(RunState st) {
        st.stepIndex = 0;
        st.activeStroke = null;
        st.remainingHoldMs = 0L;
        st.cyclesDone = 0;
    }

    private void runStep(TriggerProfile profile, RunState st, int screenW, int screenH, long gen) {
        if (gen != st.generation) return;
        List<MacroStep> steps = profile.steps;
        if (st.stepIndex >= steps.size()) {
            st.cyclesDone++;
            Log.d(TAG, "HOLD_CYCLE COMPLETED id=" + profile.id + " cycle=" + st.cyclesDone
                    + " at=(" + Math.round(st.curX) + "," + Math.round(st.curY) + ")");
            if (!(st.holdLoop || st.toggleLoop)) {
                st.running = false;
                notifyState(profile.id, false);
                return;
            }
            st.stepIndex = 0;
            long gap = Math.max(1L, profile.repeatGapMs);
            Runnable next = () -> {
                synchronized (MacroExecutor.this) {
                    st.pendingNext = null;
                    if (gen == st.generation && (st.holdLoop || st.toggleLoop)) {
                        runStep(profile, st, screenW, screenH, gen);
                    }
                }
            };
            st.pendingNext = next;
            mainHandler.postDelayed(next, gap);
            return;
        }

        MacroStep step = steps.get(st.stepIndex);
        if (step.type == MacroStep.Type.SLEEP) {
            st.stepIndex++;
            long waitMs = Math.max(1L, step.durationMs);
            st.running = true;
            notifyState(profile.id, true);
            Runnable next = () -> {
                synchronized (MacroExecutor.this) {
                    st.pendingNext = null;
                    if (gen == st.generation && (st.holdLoop || st.toggleLoop || profile.mode == TriggerProfile.MODE_ONCE)) {
                        runStep(profile, st, screenW, screenH, gen);
                    }
                }
            };
            st.pendingNext = next;
            mainHandler.postDelayed(next, waitMs);
            return;
        }

        float[] pt = PayloadRuntime.computeTapPoint(profile.targetX, profile.targetY, screenW, screenH);
        if (pt == null) return;
        float baseX = pt[0];
        float baseY = pt[1];
        float sx = clampCoord(baseX + step.dx, screenW);
        float sy = clampCoord(baseY + step.dy, screenH);

        long totalDur = Math.max(1L, step.durationMs);
        boolean useSlices = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && (st.holdLoop || st.toggleLoop)
                && step.type == MacroStep.Type.TAP
                && totalDur > HOLD_SLICE_MS;

        long chunkDur = useSlices ? HOLD_SLICE_MS : totalDur;
        st.remainingHoldMs = useSlices ? (totalDur - chunkDur) : 0L;
        boolean willContinue = useSlices && st.remainingHoldMs > 0L;

        float endY = Math.min(screenH - 1f, sy + 0.2f);
        Path path = new Path();
        path.moveTo(sx, sy);
        path.lineTo(sx, endY);
        st.curX = sx;
        st.curY = endY;

        GestureDescription.StrokeDescription stroke;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            stroke = new GestureDescription.StrokeDescription(path, 0L, chunkDur, willContinue);
        } else {
            stroke = new GestureDescription.StrokeDescription(path, 0L, chunkDur);
        }

        st.activeStroke = willContinue ? stroke : null;
        st.running = true;
        notifyState(profile.id, true);

        boolean accepted = service.dispatchGesture(
                new GestureDescription.Builder().addStroke(stroke).build(),
                new AccessibilityService.GestureResultCallback() {
                    @Override
                    public void onCompleted(GestureDescription gestureDescription) {
                        onStrokeDone(profile, st, screenW, screenH, gen, false);
                    }

                    @Override
                    public void onCancelled(GestureDescription gestureDescription) {
                        Log.w(TAG, "stroke CANCELLED id=" + profile.id + " step=" + st.stepIndex + " gen=" + gen);
                        onStrokeDone(profile, st, screenW, screenH, gen, true);
                    }
                },
                mainHandler
        );

        if (!accepted) {
            Log.w(TAG, "stroke REJECTED id=" + profile.id);
            st.activeStroke = null;
            st.remainingHoldMs = 0L;
            st.running = false;
            st.holdLoop = false;
            st.toggleLoop = false;
            notifyState(profile.id, false);
        }
    }

    private void dispatchNextHoldSlice(TriggerProfile profile, RunState st, int screenW, int screenH, long gen) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || st.activeStroke == null) {
            st.stepIndex++;
            runStep(profile, st, screenW, screenH, gen);
            return;
        }
        long slice = PayloadRuntime.computeSliceMs(st.remainingHoldMs, HOLD_SLICE_MS);
        st.remainingHoldMs -= slice;
        boolean willContinue = st.remainingHoldMs > 0L;

        float baseY = clampCoord(profile.targetY * screenH, screenH);
        float nextY = (Math.abs(st.curY - baseY) < 0.1f) ? Math.min(screenH - 1f, baseY + 0.2f) : baseY;
        Path p = new Path();
        p.moveTo(st.curX, st.curY);
        p.lineTo(st.curX, nextY);
        st.curY = nextY;

        GestureDescription.StrokeDescription nextStroke =
                st.activeStroke.continueStroke(p, 0L, Math.max(1L, slice), willContinue);
        st.activeStroke = willContinue ? nextStroke : null;
        st.running = true;

        boolean accepted = service.dispatchGesture(
                new GestureDescription.Builder().addStroke(nextStroke).build(),
                new AccessibilityService.GestureResultCallback() {
                    @Override
                    public void onCompleted(GestureDescription gestureDescription) {
                        onStrokeDone(profile, st, screenW, screenH, gen, false);
                    }

                    @Override
                    public void onCancelled(GestureDescription gestureDescription) {
                        Log.w(TAG, "holdSlice CANCELLED id=" + profile.id + " rem=" + st.remainingHoldMs + " gen=" + gen);
                        onStrokeDone(profile, st, screenW, screenH, gen, true);
                    }
                },
                mainHandler
        );

        if (!accepted) {
            st.activeStroke = null;
            st.remainingHoldMs = 0L;
            st.running = false;
            notifyState(profile.id, false);
        }
    }

    private synchronized void onStrokeDone(TriggerProfile profile, RunState st, int screenW, int screenH, long gen, boolean cancelled) {
        if (gen != st.generation) return;
        st.running = false;

        boolean shouldKeepGoing = !cancelled && (st.holdLoop || st.toggleLoop || profile.mode == TriggerProfile.MODE_ONCE);
        if (!shouldKeepGoing) {
            st.remainingHoldMs = 0L;
            releaseContinuousStrokeNow(st);
            notifyState(profile.id, false);
            return;
        }

        if (st.activeStroke != null && st.remainingHoldMs > 0L) {
            dispatchNextHoldSlice(profile, st, screenW, screenH, gen);
            return;
        }

        // Current step finished — move to next step
        st.stepIndex++;
        runStep(profile, st, screenW, screenH, gen);
    }

    private void releaseContinuousStrokeNow(RunState st) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && st.activeStroke != null) {
            try {
                Path endPath = new Path();
                endPath.moveTo(st.curX, st.curY);
                endPath.lineTo(st.curX, Math.max(1f, st.curY - 0.1f));
                GestureDescription.StrokeDescription finish = st.activeStroke.continueStroke(endPath, 0L, 1L, false);
                service.dispatchGesture(new GestureDescription.Builder().addStroke(finish).build(), null, null);
            } catch (Exception ignored) {
            }
            st.activeStroke = null;
        }
    }

    private static float clampCoord(float v, int max) {
        if (max <= 2) return 1f;
        return Math.max(1f, Math.min(max - 2f, v));
    }

    private void notifyState(String triggerId, boolean active) {
        if (listener != null) {
            mainHandler.post(() -> listener.onMacroActivity(triggerId, active));
        }
    }
}

package com.yorur.rogmacro;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * A single Accessibility gesture stream, with cancellable hold and tap-to-toggle sessions.
 * Each dispatched gesture carries complete DOWN..UP strokes; overlapping touches are grouped
 * into one multi-stroke gesture. Strokes are never split with continueStroke because Android 9
 * MotionEventInjector fails a continuation gesture that produces no motion event, which
 * cancelled every hold loop after the first slice.
 */
final class GestureMacroExecutor {
    interface Dispatcher {
        boolean dispatch(GestureDescription gesture, AccessibilityService.GestureResultCallback callback, Handler handler);
    }

    interface Listener { void onStateChanged(String id, boolean active); }

    private static final class Chunk {
        final long start;
        final long end;
        final List<GestureTimeline.Touch> touches;

        Chunk(long start, long end, List<GestureTimeline.Touch> touches) {
            this.start = start;
            this.end = end;
            this.touches = touches;
        }
    }

    private static final class Run {
        final String id;
        final int mode;
        final long gap;
        final List<Chunk> chunks;
        int chunkIndex;
        long cursor;
        long cycles;
        boolean inFlight;
        Runnable pending;

        Run(TriggerProfile profile, int mode, List<Chunk> chunks) {
            this.id = profile.id;
            this.mode = mode;
            this.gap = Math.max(1L, profile.repeatGapMs);
            this.chunks = chunks;
        }
    }

    private final Dispatcher dispatcher;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Run current;
    private Listener listener;
    private Consumer<String> errorListener;
    private String interruptedId;
    private long interruptedAt;

    GestureMacroExecutor(AccessibilityService service) { this(service::dispatchGesture); }
    GestureMacroExecutor(Dispatcher dispatcher) { this.dispatcher = dispatcher; }
    void setListener(Listener listener) { this.listener = listener; }
    void setErrorListener(Consumer<String> listener) { this.errorListener = listener; }
    boolean isRunning(String id) { return current != null && current.id.equals(id); }

    boolean consumeInterruptedPress(String id) {
        boolean recent = id.equals(interruptedId) && SystemClock.uptimeMillis() - interruptedAt < 500L;
        interruptedId = null;
        return recent;
    }

    void onTriggerDown(TriggerProfile profile, int width, int height, boolean enabled) {
        onTriggerDown(profile, width, height, enabled, profile.mode);
    }

    void onTriggerDown(TriggerProfile profile, int width, int height, boolean enabled, int mode) {
        if (!enabled || !profile.enabled || profile.steps.isEmpty()) return;
        if (isRunning(profile.id)) {
            if (mode == TriggerProfile.MODE_TOGGLE_LOOP) stopAll();
            return;
        }
        stopAll();
        interruptedId = null;
        try {
            GestureTimeline timeline = GestureTimeline.compile(profile, width, height);
            Run run = new Run(profile, mode, chunkTimeline(timeline));
            current = run;
            notifyState(run, true);
            next(run);
        } catch (IllegalArgumentException error) {
            stopAll();
            reportError(error.getMessage());
        }
    }

    void onTriggerUp(TriggerProfile profile) {
        if (isRunning(profile.id) && current.mode == TriggerProfile.MODE_HOLD_REPEAT) stopAll();
    }

    void stopAll() {
        Run old = current;
        current = null;
        if (old == null) return;
        if (old.pending != null) handler.removeCallbacks(old.pending);
        // No continuing strokes: an in-flight complete gesture releases its own fingers at its end.
        notifyState(old, false);
        Log.d("ROGMacro", "LOCAL_STOP id=" + old.id + " cycles=" + old.cycles);
    }

    /** Groups touches whose lifetimes overlap into separate complete gestures, in time order. */
    private static List<Chunk> chunkTimeline(GestureTimeline timeline) {
        List<GestureTimeline.Touch> sorted = new ArrayList<>(timeline.touches);
        Collections.sort(sorted, (a, b) -> Long.compare(a.start, b.start));
        List<Chunk> chunks = new ArrayList<>();
        List<GestureTimeline.Touch> group = new ArrayList<>();
        long start = 0L, end = 0L;
        for (GestureTimeline.Touch touch : sorted) {
            if (group.isEmpty()) {
                start = touch.start;
                end = touch.end;
                group.add(touch);
            } else if (touch.start <= end) {
                end = Math.max(end, touch.end);
                group.add(touch);
            } else {
                chunks.add(new Chunk(start, end, new ArrayList<>(group)));
                group.clear();
                start = touch.start;
                end = touch.end;
                group.add(touch);
            }
        }
        if (!group.isEmpty()) chunks.add(new Chunk(start, end, group));
        return chunks;
    }

    private void next(Run run) {
        if (current != run) return;
        if (run.chunkIndex >= run.chunks.size()) {
            run.cycles++;
            Log.d("ROGMacro", "LOCAL_CYCLE id=" + run.id + " cycle=" + run.cycles);
            if (run.mode == TriggerProfile.MODE_ONCE) {
                stopAll();
                return;
            }
            run.chunkIndex = 0;
            run.cursor = 0L;
            schedule(run, run.gap);
            return;
        }
        Chunk chunk = run.chunks.get(run.chunkIndex);
        long wait = chunk.start - run.cursor;
        if (wait > 0L) {
            run.cursor = chunk.start;
            schedule(run, wait);
            return;
        }
        dispatchChunk(run, chunk);
    }

    private void dispatchChunk(Run run, Chunk chunk) {
        if (current != run) return;
        final long chunkEnd = chunk.end;
        try {
            GestureDescription.Builder builder = new GestureDescription.Builder();
            for (GestureTimeline.Touch touch : chunk.touches) {
                Path path = new Path();
                path.moveTo(touch.xAt(touch.start), touch.yAt(touch.start));
                path.lineTo(touch.xAt(touch.end), touch.yAt(touch.end));
                builder.addStroke(new GestureDescription.StrokeDescription(path,
                        touch.start - chunk.start, Math.max(1L, touch.end - touch.start)));
            }
            run.inFlight = true;
            boolean accepted = dispatcher.dispatch(builder.build(), new AccessibilityService.GestureResultCallback() {
                @Override public void onCompleted(GestureDescription gesture) {
                    run.inFlight = false;
                    if (current != run) return;
                    run.cursor = chunkEnd;
                    run.chunkIndex++;
                    next(run);
                }

                @Override public void onCancelled(GestureDescription gesture) {
                    Log.d("ROGMacro", "LOCAL_CANCEL id=" + run.id + " cursor=" + run.cursor);
                    run.inFlight = false;
                    if (current == run) {
                        interruptedId = run.id;
                        interruptedAt = SystemClock.uptimeMillis();
                        stopAll();
                    }
                }
            }, handler);
            if (!accepted) {
                run.inFlight = false;
                stopAll();
                reportError("Android ไม่รับคำสั่งสัมผัส กรุณาตรวจสิทธิ์ Accessibility");
            }
        } catch (RuntimeException error) {
            run.inFlight = false;
            stopAll();
            reportError("รันมาโครไม่ได้: " + error.getMessage());
        }
    }

    private void schedule(Run run, long delay) {
        run.pending = () -> { run.pending = null; next(run); };
        handler.postDelayed(run.pending, delay);
    }

    private void notifyState(Run run, boolean active) {
        if (listener != null) listener.onStateChanged(run.id, active);
    }

    private void reportError(String message) {
        Log.w("ROGMacro", message);
        if (errorListener != null) errorListener.accept(message);
    }
}

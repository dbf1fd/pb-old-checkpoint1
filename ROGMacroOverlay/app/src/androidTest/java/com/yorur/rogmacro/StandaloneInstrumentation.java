package com.yorur.rogmacro;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Point;
import android.os.Bundle;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.os.Handler;
import android.os.SystemClock;

/** Device-side regression tests using the real Android gesture builder and a controlled dispatcher. */
public final class StandaloneInstrumentation extends Instrumentation {
    private int passed;
    private Bundle startArgs;

    @Override public void onCreate(Bundle args) { startArgs = args; super.onCreate(args); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        if (startArgs != null && "true".equals(String.valueOf(startArgs.get("seedLicense")))) {
            android.content.SharedPreferences p = getTargetContext().getApplicationContext()
                    .getSharedPreferences("rog_macro_license", android.content.Context.MODE_PRIVATE);
            p.edit().putString("key", "DEV-LOCAL-TEST").putLong("expires_at", 4102444800L).apply();
            result.putString("stream", "SEEDED\n");
            finish(Activity.RESULT_OK, result);
            return;
        }
        try {
            testTimeline();
            testLifecycle();
            testRealGestures();
            testHoldWithRealTouch();
            result.putString("stream", "PASS: " + passed + " standalone regression checks\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", "FAIL: " + android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        passed++;
    }

    private TriggerProfile profile(int mode) {
        TriggerProfile profile = new TriggerProfile("test", "test", "test");
        profile.mode = mode;
        profile.repeatGapMs = 1L;
        profile.targets.add(new TargetPoint("p1", "A", 0, .2f, .3f));
        profile.steps.add(MacroStep.tap("p1", 65));
        return profile;
    }

    private void testTimeline() {
        TriggerProfile sniper = TriggerProfile.createDefaultSniper31(.8f, .2f, .7f, .6f, 76);
        GestureTimeline timeline = GestureTimeline.compile(sniper, 1000, 1000);
        check(timeline.touches.size() == 3, "Sniper needs three touch strokes");
        check(timeline.duration == 257L, "Sniper timeline duration");
        GestureTimeline.Touch second = timeline.touches.get(1);
        GestureTimeline.Touch third = timeline.touches.get(2);
        check(second.start == 64L && second.end == 82L, "DOWN/UP target 3 timing");
        check(third.start == 81L && third.end == 257L, "DOWN/UP target 1 timing");
        check(second.x == 680f && third.x == 560f, "Named targets retain separate coordinates");
        check(second.end > third.start, "Overlapping fingers retained");
        TriggerProfile open = profile(TriggerProfile.MODE_ONCE);
        open.steps.clear();
        open.steps.add(MacroStep.down("p1"));
        GestureTimeline openTimeline = GestureTimeline.compile(open, 1000, 1000);
        check(openTimeline.touches.get(0).end == 1L, "Unpaired DOWN released at cycle end");
        TriggerProfile imported = TriggerProfile.fromJson(toJson(profile(TriggerProfile.MODE_HOLD_REPEAT)));
        check(imported.mode == TriggerProfile.MODE_HOLD_REPEAT, "Stored profile mode remains unchanged");
    }

    private org.json.JSONObject toJson(TriggerProfile profile) {
        try { return profile.toJson(); } catch (Exception failure) { throw new AssertionError(failure); }
    }

    private static final class Fake implements GestureMacroExecutor.Dispatcher {
        int dispatches;
        int releases;
        boolean accept = true;
        GestureDescription gesture;
        AccessibilityService.GestureResultCallback callback;

        @Override public boolean dispatch(GestureDescription gesture, AccessibilityService.GestureResultCallback callback, Handler handler) {
            dispatches++;
            if (callback == null) { releases++; return true; }
            this.gesture = gesture;
            this.callback = callback;
            return accept;
        }

        void complete() {
            AccessibilityService.GestureResultCallback cb = callback;
            GestureDescription sent = gesture;
            callback = null;
            if (cb != null) cb.onCompleted(sent);
        }

        void cancel() {
            AccessibilityService.GestureResultCallback cb = callback;
            callback = null;
            if (cb != null) cb.onCancelled(gesture);
        }
    }

    private void main(Runnable runnable) {
        final Throwable[] error = new Throwable[1];
        runOnMainSync(() -> { try { runnable.run(); } catch (Throwable failure) { error[0] = failure; } });
        if (error[0] != null) throw new AssertionError(error[0]);
    }

    private void testLifecycle() {
        Fake fake = new Fake();
        GestureMacroExecutor[] ref = new GestureMacroExecutor[1];
        TriggerProfile hold = profile(TriggerProfile.MODE_HOLD_REPEAT);
        main(() -> {
            ref[0] = new GestureMacroExecutor(fake);
            ref[0].onTriggerDown(hold, 1000, 1000, true);
            check(ref[0].isRunning(hold.id), "Hold starts on key down");
        });
        for (int i = 0; i < 16; i++) { main(fake::complete); SystemClock.sleep(3L); }
        main(() -> {
            check(fake.dispatches >= 12, "Hold repeats through multiple cycles");
            ref[0].onTriggerUp(hold);
            check(!ref[0].isRunning(hold.id), "Key up stops the session");
            fake.complete(); // the in-flight gesture ends by itself; it must not queue another cycle
        });
        int stoppedCount = fake.dispatches;
        SystemClock.sleep(40L);
        main(() -> {
            check(fake.dispatches == stoppedCount, "No queued restart after release");
            ref[0].onTriggerDown(hold, 1000, 1000, true, TriggerProfile.MODE_TOGGLE_LOOP);
            check(ref[0].isRunning(hold.id), "Screen override starts loop for old HOLD profiles");
            ref[0].onTriggerUp(hold);
            check(ref[0].isRunning(hold.id), "Screen release does not stop toggle loop");
            ref[0].onTriggerDown(hold, 1000, 1000, true, TriggerProfile.MODE_TOGGLE_LOOP);
            check(!ref[0].isRunning(hold.id), "Second toggle stops loop");
            fake.complete();
            ref[0].onTriggerDown(hold, 1000, 1000, true);
            fake.cancel();
            check(!ref[0].isRunning(hold.id), "Android cancellation clears running state");
            check(ref[0].consumeInterruptedPress(hold.id), "Stopping touch is not mistaken for a new start");
            ref[0].onTriggerDown(hold, 1000, 1000, true);
            check(ref[0].isRunning(hold.id), "Can restart after cancellation");
            ref[0].stopAll();
            fake.complete();
            fake.accept = false;
            ref[0].onTriggerDown(hold, 1000, 1000, true);
            check(!ref[0].isRunning(hold.id), "Rejected gesture clears state");
            fake.accept = true;
            ref[0].onTriggerDown(hold, 1000, 1000, false);
            check(!ref[0].isRunning(hold.id), "Master gate blocks start");
        });
        TriggerProfile once = profile(TriggerProfile.MODE_ONCE);
        main(() -> ref[0].onTriggerDown(once, 1000, 1000, true));
        for (int i = 0; i < 5; i++) { main(fake::complete); SystemClock.sleep(3L); }
        main(() -> check(!ref[0].isRunning(once.id), "Once finishes without repeating"));
        main(() -> {
            TriggerProfile slow = profile(TriggerProfile.MODE_HOLD_REPEAT);
            slow.repeatGapMs = 100L;
            ref[0].onTriggerDown(slow, 1000, 1000, true);
            for (int i = 0; i < 4; i++) fake.complete();
            ref[0].onTriggerUp(slow);
        });
        int beforeGap = fake.dispatches;
        SystemClock.sleep(150L);
        main(() -> check(fake.dispatches == beforeGap, "Release during repeat gap cancels next cycle"));
    }

    private void injectTouch(int action, float x, float y, long downTime) {
        MotionEvent event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        getUiAutomation().injectInputEvent(event, true);
        event.recycle();
    }

    /** True hold: starts the loop on finger DOWN and keeps it while the finger stays down. */
    private void testHoldWithRealTouch() throws Exception {
        Intent intent = new Intent(getTargetContext(), GestureTestActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        GestureTestActivity activity = (GestureTestActivity) startActivitySync(intent);
        MacroAccessibilityService service = null;
        for (int i = 0; i < 50 && service == null; i++) {
            service = MacroAccessibilityService.getInstance();
            if (service == null) SystemClock.sleep(100L);
        }
        check(service != null, "Service connected for hold touch test");
        final MacroAccessibilityService connected = service;
        java.lang.reflect.Field managerField = MacroAccessibilityService.class.getDeclaredField("overlayManager");
        managerField.setAccessible(true);
        TriggerOverlayManager manager = (TriggerOverlayManager) managerField.get(connected);
        GestureMacroExecutor[] runner = new GestureMacroExecutor[1];
        Point size = connected.getScreenSize();
        TriggerProfile hold = profile(TriggerProfile.MODE_HOLD_REPEAT);
        hold.targets.get(0).x = .5f;
        hold.targets.get(0).y = .5f;
        hold.repeatGapMs = 20L;
        try {
            main(() -> {
                manager.hideAll();
                runner[0] = new GestureMacroExecutor(connected);
            });
            SystemClock.sleep(400L);
            main(activity::resetCounts);
            long downTime = SystemClock.uptimeMillis();
            injectTouch(MotionEvent.ACTION_DOWN, 100f, 400f, downTime);
            SystemClock.sleep(80L);
            check(activity.lowDowns == 1, "Physical finger DOWN delivered: " + activity.lowDowns);
            main(() -> runner[0].onTriggerDown(hold, size.x, size.y, true, TriggerProfile.MODE_HOLD_REPEAT));
            SystemClock.sleep(600L);
            injectTouch(MotionEvent.ACTION_UP, 100f, 400f, downTime);
            SystemClock.sleep(120L);
            main(() -> runner[0].onTriggerUp(hold));
            check(activity.highDowns >= 3, "Hold ran repeated macro taps while finger down: " + activity.highDowns);
            check(activity.lowCancels == 0, "Macro injection did not cancel the physical finger: cancels=" + activity.lowCancels);
            check(activity.lowUps == 1, "Physical finger UP still delivered: " + activity.lowUps);
        } finally {
            main(() -> {
                if (runner[0] != null) runner[0].stopAll();
                activity.finish();
            });
        }
    }

    private void testRealGestures() throws Exception {
        Intent intent = new Intent(getTargetContext(), GestureTestActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        GestureTestActivity activity = (GestureTestActivity) startActivitySync(intent);
        MacroAccessibilityService service = null;
        for (int i = 0; i < 50 && service == null; i++) {
            service = MacroAccessibilityService.getInstance();
            if (service == null) SystemClock.sleep(100L);
        }
        check(service != null, "Accessibility service connected for real gesture tests");
        final MacroAccessibilityService connectedService = service;
        java.lang.reflect.Field managerField = MacroAccessibilityService.class.getDeclaredField("overlayManager");
        managerField.setAccessible(true);
        TriggerOverlayManager manager = (TriggerOverlayManager) managerField.get(service);
        GestureMacroExecutor[] runner = new GestureMacroExecutor[1];
        Point size = service.getScreenSize();
        TriggerProfile loop = profile(TriggerProfile.MODE_HOLD_REPEAT);
        loop.targets.get(0).x = .3f;
        loop.targets.get(0).y = .5f;
        loop.repeatGapMs = 20L;
        try {
            main(() -> {
                manager.hideAll();
                runner[0] = new GestureMacroExecutor(connectedService);
            });
            // Let WindowManager finish removing the overlay input windows before injecting into the test activity.
            SystemClock.sleep(500L);
            main(() -> {
                activity.resetCounts();
                runner[0].onTriggerDown(loop, size.x, size.y, true);
            });
            SystemClock.sleep(1200L);
            main(() -> {
                check(activity.downs >= 3, "Real hold generates repeated touches: downs=" + activity.downs
                        + " ups=" + activity.ups + " cancels=" + activity.cancels);
                runner[0].onTriggerUp(loop);
            });
            SystemClock.sleep(250L);
            int count = activity.downs;
            SystemClock.sleep(300L);
            main(() -> {
                check(activity.downs == count, "Real hold stops creating touches after release");
                check(activity.downs == activity.ups, "No stuck real pointer after hold release");
                activity.resetCounts();
                TriggerProfile multiple = new TriggerProfile("multi", "multi", "multi");
                multiple.mode = TriggerProfile.MODE_ONCE;
                multiple.targets.add(new TargetPoint("a", "A", 0, .3f, .5f));
                multiple.targets.add(new TargetPoint("b", "B", 0, .6f, .5f));
                multiple.steps.add(MacroStep.down("a"));
                multiple.steps.add(MacroStep.sleep(100));
                multiple.steps.add(MacroStep.down("b"));
                multiple.steps.add(MacroStep.sleep(100));
                multiple.steps.add(MacroStep.up("a"));
                multiple.steps.add(MacroStep.sleep(100));
                multiple.steps.add(MacroStep.up("b"));
                runner[0].onTriggerDown(multiple, size.x, size.y, true);
            });
            SystemClock.sleep(1500L);
            main(() -> {
                check(activity.maxPointers == 2, "Real DOWN/UP overlaps two independent fingers");
                check(activity.downs == 2 && activity.ups == 2, "Real multi-target run releases both fingers");
                check(activity.cancels == 0, "Continued multi-target gestures do not cancel each other");
            });
        } finally {
            main(() -> {
                if (runner[0] != null) runner[0].stopAll();
                activity.finish();
                connectedService.refreshOverlayVisibility();
            });
        }
    }
}

package com.yorur.rogmacro;

import android.app.Activity;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;

/** Internal debug-only target for verifying real Accessibility gestures without interacting with another app. */
public final class GestureTestActivity extends Activity {
    public volatile int downs;
    public volatile int ups;
    public volatile int cancels;
    public volatile int maxPointers;
    public volatile float lastDownX;
    /** Separate counters for a real finger held near x=100 vs injected macro touches. */
    public volatile int lowDowns, lowUps, lowCancels, highDowns;

    @Override public void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        View target = new View(this);
        target.setBackgroundColor(0xFF161126);
        target.setOnTouchListener((view, event) -> {
            maxPointers = Math.max(maxPointers, event.getPointerCount());
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                downs++;
                lastDownX = event.getRawX();
                if (event.getX() < 300f) lowDowns++; else highDowns++;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
                ups++;
                if (event.getX() < 300f) lowUps++;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                cancels++;
                if (event.getX() < 300f) lowCancels++;
            }
            return true;
        });
        setContentView(target);
    }

    public void resetCounts() {
        downs = ups = cancels = maxPointers = 0;
        lowDowns = lowUps = lowCancels = highDowns = 0;
    }
}

package com.yorur.rogmacrogecko;

import android.view.View;

/**
 * In-app TouchBridgeClient adapter targeting GeckoView directly via GeckoMacroRunner.
 * Always reports isConnected() == true so TriggerOverlayManager runs full Multi-Touch + Aim-Drag natively.
 */
public final class TouchBridgeClient {
    public interface MacroDoneListener {
        void onMacroDone();
    }

    private final GeckoMacroRunner runner;
    private final View targetView;
    private MacroDoneListener macroDoneListener;
    private String activeProfileId;

    public TouchBridgeClient(GeckoMacroRunner runner, View targetView) {
        this.runner = runner;
        this.targetView = targetView;
    }

    public boolean isConnected() {
        return true;
    }

    public void setMacroDoneListener(MacroDoneListener l) {
        this.macroDoneListener = l;
    }

    public boolean startMacroProfile(TriggerProfile profile, int rotation, boolean holdLoop) {
        if (profile == null) return false;
        this.activeProfileId = profile.id;
        runner.onTriggerDown(profile);
        return true;
    }

    public void stopHold() {
        if (activeProfileId != null) {
            runner.stopTrigger(activeProfileId);
            activeProfileId = null;
        } else {
            runner.stopAll();
        }
        if (macroDoneListener != null) macroDoneListener.onMacroDone();
    }

    public void notifyTriggerReleased() {
        if (macroDoneListener != null) macroDoneListener.onMacroDone();
    }

    public void flushAll() {
        activeProfileId = null;
        runner.stopAll();
        if (macroDoneListener != null) macroDoneListener.onMacroDone();
    }

    public boolean aimDownRaw(float rawX, float rawY) {
        int[] loc = new int[2];
        targetView.getLocationOnScreen(loc);
        int w = Math.max(1, targetView.getWidth());
        int h = Math.max(1, targetView.getHeight());
        float lx = rawX - loc[0];
        float ly = rawY - loc[1];
        // Only start trigger-button aim drag on the right half (look zone);
        // left-half claw trigger buttons leave camera rotation to the player's right thumb.
        if (lx < w * 0.5f) return false;
        lx = Math.max(1f, Math.min(w - 1f, lx));
        ly = Math.max(1f, Math.min(h - 1f, ly));
        runner.onAimDragDown("aim", lx, ly);
        return true;
    }

    public void aimMoveRaw(float rawX, float rawY) {
        int[] loc = new int[2];
        targetView.getLocationOnScreen(loc);
        int w = Math.max(1, targetView.getWidth());
        int h = Math.max(1, targetView.getHeight());
        float lx = Math.max(1f, Math.min(w - 1f, rawX - loc[0]));
        float ly = Math.max(1f, Math.min(h - 1f, rawY - loc[1]));
        runner.onAimDragMove("aim", lx, ly);
    }

    public void aimDown(float nx, float ny, int rotation) {
        int w = Math.max(1, targetView.getWidth());
        int h = Math.max(1, targetView.getHeight());
        runner.onAimDragDown("aim", nx * w, ny * h);
    }

    public void aimMove(float nx, float ny, int rotation) {
        int w = Math.max(1, targetView.getWidth());
        int h = Math.max(1, targetView.getHeight());
        runner.onAimDragMove("aim", nx * w, ny * h);
    }

    public void aimUp() {
        runner.onAimDragUp("aim");
    }
}

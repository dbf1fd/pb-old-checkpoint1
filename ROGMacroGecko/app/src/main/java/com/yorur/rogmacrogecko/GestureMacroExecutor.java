package com.yorur.rogmacrogecko;

/**
 * Adapter bridging TriggerOverlayManager's GestureMacroExecutor calls to GeckoMacroRunner.
 */
public final class GestureMacroExecutor {
    public interface OnStateChange {
        void onMacroActivity(String triggerId, boolean active);
    }

    public interface OnError {
        void onError(String message);
    }

    private final GeckoMacroRunner runner;
    private OnStateChange listener;
    private OnError errorListener;

    public GestureMacroExecutor(GeckoMacroRunner runner) {
        this.runner = runner;
    }

    public void setListener(OnStateChange listener) {
        this.listener = listener;
    }

    public void setErrorListener(OnError listener) {
        this.errorListener = listener;
    }

    public void onTriggerDown(TriggerProfile profile, int screenW, int screenH, boolean masterGate, int modeOverride) {
        if (profile == null || !masterGate) return;
        runner.onTriggerDown(profile);
        if (listener != null) listener.onMacroActivity(profile.id, true);
    }

    public void onTriggerUp(TriggerProfile profile) {
        if (profile == null) return;
        runner.onTriggerUp(profile);
        if (listener != null) listener.onMacroActivity(profile.id, false);
    }

    public boolean isRunning(String profileId) {
        return false;
    }

    public boolean consumeInterruptedPress(String profileId) {
        return false;
    }

    public void stopAll() {
        runner.stopAll();
        if (listener != null) listener.onMacroActivity(null, false);
    }
}

package com.yorur.rogmacrogecko;

import android.app.Activity;
import android.content.ContextWrapper;
import android.graphics.Point;
import android.view.View;

/**
 * In-app host shim replacing AccessibilityService for TriggerOverlayManager inside ROGMacroGecko.
 */
public final class MacroAccessibilityService extends ContextWrapper {
    private final Activity activity;
    private final FrameOverlayHost overlayHost;
    private final View rootView;
    private Runnable onCrosshairChanged;
    private Runnable onClearBrowser;

    public MacroAccessibilityService(Activity activity, FrameOverlayHost overlayHost, View rootView) {
        super(activity);
        this.activity = activity;
        this.overlayHost = overlayHost;
        this.rootView = rootView;
    }

    public void setHostCallbacks(Runnable onCrosshairChanged, Runnable onClearBrowser) {
        this.onCrosshairChanged = onCrosshairChanged;
        this.onClearBrowser = onClearBrowser;
    }

    public void notifyCrosshairChanged() {
        if (onCrosshairChanged != null) onCrosshairChanged.run();
    }

    public void clearBrowserData() {
        if (onClearBrowser != null) onClearBrowser.run();
    }

    public static boolean isRunning() {
        return true;
    }

    public FrameOverlayHost getOverlayHost() {
        return overlayHost;
    }

    public Point getScreenSize() {
        int w = rootView != null && rootView.getWidth() > 0 ? rootView.getWidth()
                : activity.getResources().getDisplayMetrics().widthPixels;
        int h = rootView != null && rootView.getHeight() > 0 ? rootView.getHeight()
                : activity.getResources().getDisplayMetrics().heightPixels;
        return new Point(w, h);
    }

    @SuppressWarnings("deprecation")
    public int getDisplayRotation() {
        try {
            if (activity.getWindowManager() != null && activity.getWindowManager().getDefaultDisplay() != null) {
                return activity.getWindowManager().getDefaultDisplay().getRotation();
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    public void setForceVisible(boolean force) {
        // Always visible inside the in-app GeckoView host.
    }
}

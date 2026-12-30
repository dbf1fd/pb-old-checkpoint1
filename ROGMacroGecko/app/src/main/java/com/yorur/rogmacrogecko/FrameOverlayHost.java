package com.yorur.rogmacrogecko;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;

/**
 * In-app WindowManager replacement backed by a FrameLayout inside MainActivity.
 * Allows TriggerOverlayManager to run 100% identically inside GeckoView with zero SYSTEM_ALERT_WINDOW permission.
 */
public final class FrameOverlayHost {
    private final FrameLayout container;
    private final View topAnchorView;

    public FrameOverlayHost(FrameLayout container) {
        this(container, null);
    }

    public FrameOverlayHost(FrameLayout container, View topAnchorView) {
        this.container = container;
        this.topAnchorView = topAnchorView;
        if (container != null) {
            container.setMotionEventSplittingEnabled(true);
        }
    }

    public void addView(View view, WindowManager.LayoutParams lp) {
        if (view == null || container == null) return;
        if (view.getParent() instanceof ViewGroup) {
            ((ViewGroup) view.getParent()).removeView(view);
        }
        if (lp != null && (lp.flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0) {
            view.setClickable(false);
            view.setFocusable(false);
            view.setOnTouchListener(null);
        }
        FrameLayout.LayoutParams flp = toFrameLp(lp);
        int insertIdx = (topAnchorView != null) ? container.indexOfChild(topAnchorView) : -1;
        if (insertIdx >= 0) {
            container.addView(view, insertIdx, flp);
        } else {
            container.addView(view, flp);
        }
    }

    public void updateViewLayout(View view, WindowManager.LayoutParams lp) {
        if (view == null || container == null) return;
        if (view.getParent() != container) return;
        view.setLayoutParams(toFrameLp(lp));
    }

    public void removeViewImmediate(View view) {
        if (view == null || container == null) return;
        if (view.getParent() == container) {
            container.removeView(view);
        }
    }

    private FrameLayout.LayoutParams toFrameLp(WindowManager.LayoutParams lp) {
        int w = (lp != null) ? lp.width : FrameLayout.LayoutParams.WRAP_CONTENT;
        int h = (lp != null) ? lp.height : FrameLayout.LayoutParams.WRAP_CONTENT;
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(w, h);
        flp.gravity = Gravity.TOP | Gravity.START;
        if (lp != null) {
            int g = lp.gravity;
            if ((g & Gravity.CENTER_HORIZONTAL) == Gravity.CENTER_HORIZONTAL
                    && (g & Gravity.START) == 0 && (g & Gravity.LEFT) == 0) {
                flp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                flp.topMargin = lp.y;
            } else {
                flp.leftMargin = lp.x;
                flp.topMargin = lp.y;
            }
        }
        return flp;
    }
}

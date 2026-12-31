package com.yorur.rogmacro;

import android.accessibilityservice.AccessibilityService;
import android.content.res.Configuration;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashMap;
import java.util.Map;

public class MacroAccessibilityService extends AccessibilityService {
    private static volatile MacroAccessibilityService instance;

    private GestureMacroExecutor executor;
    private TouchBridgeClient touchBridge;
    private final Map<Integer, TriggerProfile> heldKeys = new HashMap<>();
    private TriggerOverlayManager overlayManager;
    private String currentForegroundPkg = "";
    private boolean forceVisible;
    private volatile Runnable bridgeUiWatcher;

    public static MacroAccessibilityService getInstance() {
        return instance;
    }

    public static boolean isRunning() {
        return instance != null;
    }

    public static void setBridgeUiWatcher(Runnable r) {
        MacroAccessibilityService svc = instance;
        if (svc != null) svc.bridgeUiWatcher = r;
    }

    public static boolean isBridgeConnected() {
        return instance != null && instance.touchBridge != null && instance.touchBridge.isConnected();
    }

    private final java.util.function.Consumer<String> licenseLostListener = msg -> {
        if (touchBridge != null) touchBridge.flushAll();
        if (executor != null) executor.stopAll();
        if (overlayManager != null) overlayManager.hideAll();
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        try {
            executor = new GestureMacroExecutor(this);
            touchBridge = new TouchBridgeClient();
            // Hybrid mode: uses TouchBridge (evdev multi-touch) when activated via Wireless ADB,
            // and falls back seamlessly to GestureMacroExecutor (Accessibility) otherwise.
            overlayManager = new TriggerOverlayManager(this, executor, touchBridge);
            touchBridge.setStatusListener(ok -> {
                if (overlayManager != null) overlayManager.updateTriggerAppearance();
                Runnable w = bridgeUiWatcher;
                if (w != null) w.run();
            });
            LicenseGate.addLostListener(licenseLostListener);
            LicenseGate.startHeartbeat(getApplicationContext());
            refreshOverlayVisibility();
        } catch (Throwable error) {
            android.util.Log.w("ROGMacro", "service init failed: " + error);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkgCs = event.getPackageName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();
        if (pkg.isEmpty() || pkg.equals("com.android.systemui")) return;
        currentForegroundPkg = pkg;
        refreshOverlayVisibility();
    }

    @Override
    public void onInterrupt() {
        heldKeys.clear();
        if (touchBridge != null) touchBridge.flushAll();
        if (executor != null) executor.stopAll();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (touchBridge != null) touchBridge.flushAll();
        if (executor != null) executor.stopAll();
        if (overlayManager != null) overlayManager.onOrientationChanged();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        LicenseGate.removeLostListener(licenseLostListener);
        heldKeys.clear();
        if (touchBridge != null) {
            touchBridge.flushAll();
            touchBridge.close();
        }
        if (executor != null) executor.stopAll();
        if (overlayManager != null) overlayManager.hideAll();
        instance = null;
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event == null || executor == null || overlayManager == null) return false;

        int code = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_UP) {
            TriggerProfile held = heldKeys.remove(code);
            if (held != null) {
                if (touchBridge != null && touchBridge.isConnected()) {
                    touchBridge.stopHold();
                    overlayManager.setVisualActive((String) null);
                } else {
                    executor.onTriggerUp(held);
                }
                return true;
            }
        }
        if (!LicenseGate.isLicensed(this) || !overlayManager.isVisible() || overlayManager.isEditMode()
                || !MacroStore.isOverlayEnabled(this)) return false;
        // Caps Lock toggles Master Gate (matching Lua IsKeyLockOn("Capslock"))
        if (code == KeyEvent.KEYCODE_CAPS_LOCK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                boolean next = !MacroStore.isMasterGateOn(this);
                MacroStore.setMasterGateOn(this, next);
                if (!next) {
                    if (touchBridge != null) touchBridge.flushAll();
                    executor.stopAll();
                }
                overlayManager.refreshBarState();
            }
            return false;
        }

        if (!MacroStore.isMasterGateOn(this)) return false;

        boolean isMainHoldKey = (code == KeyEvent.KEYCODE_VOLUME_UP
                || code == KeyEvent.KEYCODE_F2);
        TriggerProfile matched = isMainHoldKey ? overlayManager.activeProfile() : null;
        if (matched == null) return false;

        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() == 0 && !heldKeys.containsKey(code)) {
                if (!heldKeys.isEmpty()) return true;
                heldKeys.put(code, matched);
                executor.stopAll();
                if (touchBridge != null && touchBridge.isConnected()) {
                    touchBridge.startMacroProfile(matched, getDisplayRotation(), false);
                    overlayManager.setVisualActive(matched.id);
                } else {
                    Point sz = getScreenSize();
                    executor.onTriggerDown(matched, sz.x, sz.y, true, TriggerProfile.MODE_HOLD_REPEAT);
                }
            }
            return true;
        }
        return false;
    }

    public void setForceVisible(boolean force) {
        this.forceVisible = force;
        refreshOverlayVisibility();
    }

    public void setEditMode(boolean edit) {
        if (overlayManager == null) return;
        if (edit) {
            MacroStore.setOverlayEnabled(this, true);
            this.forceVisible = true;
            refreshOverlayVisibility();
        }
        overlayManager.setEditMode(edit);
    }

    public boolean isEditMode() {
        return overlayManager != null && overlayManager.isEditMode();
    }

    public void reloadConfigAndShow() {
        if (overlayManager != null) {
            overlayManager.reloadFromStore();
            refreshOverlayVisibility();
        }
    }

    public void updateOverlayOpacity(String profileId, float alpha) {
        if (overlayManager != null) overlayManager.updateOverlayOpacity(profileId, alpha);
    }

    public void refreshOverlayVisibility() {
        if (overlayManager == null) return;
        if (!LicenseGate.isLicensed(this)) {
            overlayManager.hideAll();
            return;
        }
        if (!Settings.canDrawOverlays(this) || !MacroStore.isOverlayEnabled(this)) {
            overlayManager.hideAll();
            return;
        }
        boolean autoTarget = MacroStore.isAutoShowForTarget(this);
        String targetPkg = MacroStore.getTargetPackage(this);
        boolean shouldShow = forceVisible || !autoTarget || targetPkg.isEmpty()
                || targetPkg.equals(currentForegroundPkg)
                || MacroStore.isSavedAppPackage(this, currentForegroundPkg)
                || getPackageName().equals(currentForegroundPkg);
        if (shouldShow) {
            overlayManager.show();
        } else {
            overlayManager.hideAll();
        }
    }

    @SuppressWarnings("deprecation")
    public int getDisplayRotation() {
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm != null && wm.getDefaultDisplay() != null) {
            return wm.getDefaultDisplay().getRotation();
        }
        return 0;
    }

    @SuppressWarnings("deprecation")
    public Point getScreenSize() {
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        Point pt = new Point(1080, 2400);
        if (wm == null) return pt;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Rect b = wm.getMaximumWindowMetrics().getBounds();
            pt.x = b.width();
            pt.y = b.height();
        } else if (wm.getDefaultDisplay() != null) {
            wm.getDefaultDisplay().getRealSize(pt);
        }
        return pt;
    }
}

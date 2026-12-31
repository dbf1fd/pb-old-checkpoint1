package com.yorur.rogmacrogecko;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * YORUR5R5XHIGHTBLACK · Trigger Studio Floating Overlay:
 * - Panda Mouse Pro-style magnetic edge icon bubble (snaps to Top / Left / Right edge, taps to unfold compact dock).
 * - Custom YORUR5R5XHIGHTBLACK UI Pack assets (bg_studio_frame, bg_studio_header, bg_mini_dock, btn_trigger_idle/active/edit, ic_target_reticle, line icons).
 * - Persistent 2-column ROG × G HUB Studio window mounted ONCE & updated in-place (zero center jump, 60fps smooth).
 * - Simultaneous multi-profile buttons + clean FLUSH_ALL evdev release on close/hide/edit.
 */
public class TriggerOverlayManager {
    private static final int MIN_BTN_DP = 44;
    private static final int MAX_BTN_DP = 130;

    private static final int EDGE_LEFT = 0;
    private static final int EDGE_RIGHT = 1;
    private static final int EDGE_TOP = 2;

    private static final int COL_SURFACE = 0xFF121020;
    private static final int COL_SURFACE2 = 0xFF1A1530;
    private static final int COL_BORDER = 0xFF2D2548;
    private static final int COL_VIOLET = 0xFFA855F7;
    private static final int COL_MAGENTA = 0xFFEC4899;
    private static final int COL_CYAN = 0xFF00D8FF;

    private static final int[] BUTTON_COLORS = new int[]{
            0xFFA855F7, // YORUR Violet
            0xFFFF234D, // ROG Crimson
            0xFF00D8FF, // G HUB Cyan
            0xFFF59E0B, // Amber
            0xFF22C55E  // Emerald
    };

    private final MacroAccessibilityService service;
    private final GestureMacroExecutor executor;
    private final TouchBridgeClient touchBridge;
    private final FrameOverlayHost wm;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private List<TriggerProfile> profiles = new ArrayList<>();
    private String pendingNewTargetId;
    private boolean visible = false;
    private boolean editMode = false;
    private boolean popupOpen = false;
    private boolean pandaMenuOpen = false;
    private boolean pandaTucked = false;
    private int pandaEdge = EDGE_TOP;
    private ValueAnimator pandaSnapAnim;
    private final Runnable autoTuckRunnable = this::tuckPandaIntoEdge;
    private int activeTab = 0; // 0 = Macro, 1 = Button Style & Profile, 2 = HUD & System
    private boolean renameBarOpen = false;
    private String activeRunningProfileId = null;

    // Persistent popup position — NEVER snaps back to center!
    private int savedPopupX = Integer.MIN_VALUE;
    private int savedPopupY = Integer.MIN_VALUE;

    // Cyber Wolf edge-peeking icon (Top / Left / Right flush sprites) + expandable dock + edit-mode top pill
    private FrameLayout pandaBubbleView;
    private WindowManager.LayoutParams pandaBubbleLp;
    private ImageView pandaWolfIcon;
    private View pandaStatusDot;
    private LinearLayout pandaMenuView;
    private WindowManager.LayoutParams pandaMenuLp;
    private LinearLayout editTopPillView;

    // Persistent Studio Window (mounted ONCE)
    private LinearLayout popupRoot;
    private WindowManager.LayoutParams popupLp;
    private ImageView studioHeaderVfx;
    private TextView btnTabMacro;
    private TextView btnTabButton;
    private TextView btnTabCrosshair;
    private TextView btnTabSettings;
    private TextView btnTabAiAim;
    private AiAimbotEngine aiAimbot;

    public void setAiAimbot(AiAimbotEngine engine) {
        this.aiAimbot = engine;
    }
    private LinearLayout studioProfileList;
    private TextView tvRailCount;
    private LinearLayout popupRenameBar;
    private EditText etRenameProfile;
    private LinearLayout studioRightPane;
    private MacroTimelineView cachedTimeline;

    private static final class TriggerBtnHolder {
        final FrameLayout root;
        final ImageView ivBg;
        final ImageView ivOrbitVfx;
        final ImageView ivBurstVfx;
        final TextView tvLabel;

        TriggerBtnHolder(FrameLayout root, ImageView ivBg, ImageView ivOrbitVfx, ImageView ivBurstVfx, TextView tvLabel) {
            this.root = root;
            this.ivBg = ivBg;
            this.ivOrbitVfx = ivOrbitVfx;
            this.ivBurstVfx = ivBurstVfx;
            this.tvLabel = tvLabel;
        }
    }

    private final Map<String, TriggerBtnHolder> triggerBtnHolders = new HashMap<>();
    private final Map<String, WindowManager.LayoutParams> triggerBtnLps = new HashMap<>();
    private final List<View> targetPuckViews = new ArrayList<>();

    public TriggerOverlayManager(MacroAccessibilityService service, GestureMacroExecutor executor) {
        this(service, executor, null);
    }

    public TriggerOverlayManager(MacroAccessibilityService service, GestureMacroExecutor executor, TouchBridgeClient touchBridge) {
        this.service = service;
        this.executor = executor;
        this.touchBridge = touchBridge;
        this.wm = service.getOverlayHost();
        this.profiles = MacroStore.loadProfiles(service);
        this.executor.setListener((id, active) -> setVisualActive(active ? id : null));
        this.executor.setErrorListener(message -> Toast.makeText(service, message, Toast.LENGTH_LONG).show());
        if (this.touchBridge != null) {
            this.touchBridge.setMacroDoneListener(() -> setVisualActive((String) null));
        }
    }

    public void setVisualActive(boolean active) {
        setVisualActive(active ? editingProfile().id : null);
    }

    public void setVisualActive(String profileId) {
        activeRunningProfileId = profileId;
        updateAllTriggerAppearances();
    }

    public boolean isVisible() {
        return visible;
    }

    public boolean isEditMode() {
        return editMode;
    }

    public List<TriggerProfile> getTriggers() {
        return profiles;
    }

    public TriggerProfile activeProfile() {
        return editingProfile();
    }

    private TriggerProfile editingProfile() {
        if (profiles == null || profiles.isEmpty()) {
            profiles = MacroStore.loadProfiles(service);
        }
        TriggerProfile p = MacroStore.getActiveProfile(service, profiles);
        p.ensureTargetsValid();
        return p;
    }

    public void setEditMode(boolean on) {
        if (editMode == on && visible) return;
        editMode = on;
        if (editMode) {
            hardStopAndFlush();
            popupOpen = false;
            removePopupPanel();
            hidePandaMenu();
            showEditTopPill();
        } else {
            removeEditTopPill();
            MacroStore.saveProfiles(service, profiles);
        }
        if (visible) {
            refreshBarState();
            rebuildTriggerWindows();
        }
    }

    public void reloadFromStore() {
        profiles = MacroStore.loadProfiles(service);
        if (visible) {
            rebuildTriggerWindows();
            if (popupOpen) refreshPopupInPlace();
            refreshBarState();
        }
    }

    public void show() {
        if (wm == null) return;
        if (visible) {
            refreshBarState();
            return;
        }
        profiles = MacroStore.loadProfiles(service);
        visible = true;
        addPandaBubble();
        rebuildTriggerWindows();
    }

    public void hideAll() {
        uiHandler.removeCallbacks(autoTuckRunnable);
        cancelPandaAnim();
        hardStopAndFlush();
        if (!visible) return;
        visible = false;
        editMode = false;
        popupOpen = false;
        pandaTucked = false;
        removePopupPanel();
        hidePandaMenu();
        removeEditTopPill();
        removeTriggerWindows();
        if (pandaBubbleView != null) {
            safeRemove(pandaBubbleView);
            pandaBubbleView = null;
            pandaBubbleLp = null;
            pandaWolfIcon = null;
            pandaStatusDot = null;
        }
    }

    private void hardStopAndFlush() {
        activeRunningProfileId = null;
        if (touchBridge != null) touchBridge.flushAll();
        executor.stopAll();
        updateAllTriggerAppearances();
    }

    public void onOrientationChanged() {
        if (!visible) return;
        Point sz = service.getScreenSize();
        if (pandaBubbleView != null && pandaBubbleLp != null) {
            applyWolfEdgeGeometry(false);
        }
        hidePandaMenu();
        rebuildTriggerWindows();
        if (popupOpen && popupRoot != null && popupLp != null) {
            int pw = Math.max(dp(360), popupLp.width);
            popupLp.x = clampInt(popupLp.x, dp(8), Math.max(dp(8), sz.x - pw - dp(8)));
            popupLp.y = clampInt(popupLp.y, dp(8), Math.max(dp(8), sz.y - dp(220)));
            savedPopupX = popupLp.x;
            savedPopupY = popupLp.y;
            safeUpdate(popupRoot, popupLp);
        }
    }

    public void refreshBarState() {
        applyWolfOpacity();
        if (pandaStatusDot != null) {
            boolean mtReady = touchBridge != null && touchBridge.isConnected();
            boolean accReady = MacroAccessibilityService.isRunning();
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(mtReady ? 0xFF22C55E : (accReady ? 0xFF38BDF8 : 0xFFF59E0B));
            dotBg.setStroke(dp(2), 0xFF07060C);
            pandaStatusDot.setBackground(dotBg);
        }
        if (pandaBubbleView != null) {
            boolean active = (pandaMenuOpen || popupOpen || editMode);
            pandaBubbleView.setAlpha(active ? 1.0f : (pandaTucked ? 0.72f : 0.92f));
            if (active) {
                uiHandler.removeCallbacks(autoTuckRunnable);
            } else {
                scheduleAutoTuck();
            }
        }
    }

    private void applyWolfOpacity() {
        // Keep user opacity on the artwork, separate from the parent's idle/touch animations.
        float alpha = MacroStore.getWolfAlpha(service);
        if (pandaWolfIcon != null) pandaWolfIcon.setAlpha(alpha);
        if (pandaStatusDot != null) pandaStatusDot.setAlpha(alpha);
    }

    public void updateOverlayOpacity(String profileId, float alpha) {
        for (TriggerProfile p : profiles) {
            if (!p.id.equals(profileId)) continue;
            p.alpha = OpacitySlider.clamp(alpha);
            TriggerBtnHolder holder = triggerBtnHolders.get(p.id);
            if (holder != null) holder.root.setAlpha(p.alpha);
            break;
        }
        applyWolfOpacity();
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, service.getResources().getDisplayMetrics()));
    }

    private GradientDrawable pillBg(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(9));
        d.setColor(fill);
        d.setStroke(dp(1), stroke);
        return d;
    }

    @SuppressWarnings("deprecation")
    private WindowManager.LayoutParams baseOverlayParams(int w, int h, int flags) {
        int overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                w, h,
                overlayType,
                flags | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return lp;
    }

    // =========================================================================
    // 1. CYBER WOLF EDGE-PEEKING ICON (DEDICATED TOP / LEFT / RIGHT SPRITES)
    // =========================================================================
    private void cancelPandaAnim() {
        if (pandaSnapAnim != null) {
            pandaSnapAnim.cancel();
            pandaSnapAnim = null;
        }
    }

    private void scheduleAutoTuck() {
        uiHandler.removeCallbacks(autoTuckRunnable);
        if (visible && !pandaMenuOpen && !popupOpen && !editMode && pandaBubbleView != null) {
            uiHandler.postDelayed(autoTuckRunnable, 2000L);
        }
    }

    private int wolfWidthPx(int edge) {
        return edge == EDGE_TOP ? dp(78) : dp(48);
    }

    private int wolfHeightPx(int edge) {
        return edge == EDGE_TOP ? dp(48) : dp(78);
    }

    private void updateWolfSpriteForEdge(int edge) {
        if (pandaWolfIcon == null) return;
        if (edge == EDGE_LEFT) {
            pandaWolfIcon.setImageResource(R.drawable.ic_wolf_left);
        } else if (edge == EDGE_RIGHT) {
            pandaWolfIcon.setImageResource(R.drawable.ic_wolf_right);
        } else {
            pandaWolfIcon.setImageResource(R.drawable.ic_wolf_top);
        }
        if (pandaStatusDot != null) {
            FrameLayout.LayoutParams dlp = (FrameLayout.LayoutParams) pandaStatusDot.getLayoutParams();
            if (edge == EDGE_LEFT) dlp.gravity = Gravity.BOTTOM | Gravity.START;
            else if (edge == EDGE_RIGHT) dlp.gravity = Gravity.BOTTOM | Gravity.END;
            else dlp.gravity = Gravity.TOP | Gravity.END;
            pandaStatusDot.setLayoutParams(dlp);
        }
    }

    private void animatePandaTo(final int targetX, final int targetY, final float targetAlpha, int durationMs) {
        if (pandaBubbleView == null || pandaBubbleLp == null) return;
        cancelPandaAnim();
        final int sx = pandaBubbleLp.x;
        final int sy = pandaBubbleLp.y;
        final float sa = pandaBubbleView.getAlpha();
        pandaSnapAnim = ValueAnimator.ofFloat(0f, 1f);
        pandaSnapAnim.setDuration(durationMs);
        pandaSnapAnim.setInterpolator(new DecelerateInterpolator());
        pandaSnapAnim.addUpdateListener(a -> {
            if (pandaBubbleView == null || pandaBubbleLp == null) return;
            float f = (float) a.getAnimatedValue();
            pandaBubbleLp.x = Math.round(sx + (targetX - sx) * f);
            pandaBubbleLp.y = Math.round(sy + (targetY - sy) * f);
            pandaBubbleView.setAlpha(sa + (targetAlpha - sa) * f);
            safeUpdate(pandaBubbleView, pandaBubbleLp);
        });
        pandaSnapAnim.start();
    }

    private void applyWolfEdgeGeometry(boolean animate) {
        if (pandaBubbleView == null || pandaBubbleLp == null) return;
        Point cur = service.getScreenSize();
        int wPx = wolfWidthPx(pandaEdge);
        int hPx = wolfHeightPx(pandaEdge);
        pandaBubbleLp.width = wPx;
        pandaBubbleLp.height = hPx;
        updateWolfSpriteForEdge(pandaEdge);

        int tx;
        int ty;
        if (pandaEdge == EDGE_TOP) {
            tx = clampInt(pandaBubbleLp.x, dp(16), Math.max(dp(16), cur.x - wPx - dp(16)));
            ty = 0; // Flush with top edge!
        } else if (pandaEdge == EDGE_RIGHT) {
            tx = Math.max(0, cur.x - wPx); // Flush with right edge!
            ty = clampInt(pandaBubbleLp.y, dp(16), Math.max(dp(16), cur.y - hPx - dp(16)));
        } else {
            tx = 0; // Flush with left edge!
            ty = clampInt(pandaBubbleLp.y, dp(16), Math.max(dp(16), cur.y - hPx - dp(16)));
        }

        if (animate) {
            animatePandaTo(tx, ty, 0.92f, 180);
        } else {
            pandaBubbleLp.x = tx;
            pandaBubbleLp.y = ty;
            safeUpdate(pandaBubbleView, pandaBubbleLp);
        }
    }

    private void tuckPandaIntoEdge() {
        if (pandaBubbleView == null || pandaBubbleLp == null || pandaMenuOpen || popupOpen || editMode) return;
        pandaTucked = true;
        pandaBubbleView.animate().alpha(0.70f).setDuration(220).start();
    }

    private void popPandaOutImmediate() {
        if (pandaBubbleView == null || pandaBubbleLp == null) return;
        uiHandler.removeCallbacks(autoTuckRunnable);
        cancelPandaAnim();
        pandaTucked = false;
        pandaBubbleView.setAlpha(1.0f);
    }

    private void addPandaBubble() {
        if (pandaBubbleView != null) return;

        pandaEdge = EDGE_TOP;
        pandaTucked = false;
        int wPx = wolfWidthPx(pandaEdge);
        int hPx = wolfHeightPx(pandaEdge);

        FrameLayout outer = new FrameLayout(service);
        outer.setAlpha(0.92f);

        pandaWolfIcon = new ImageView(service);
        pandaWolfIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        outer.addView(pandaWolfIcon, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        pandaStatusDot = new View(service);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(9), dp(9), Gravity.TOP | Gravity.END);
        dlp.setMargins(dp(3), dp(3), dp(3), dp(3));
        outer.addView(pandaStatusDot, dlp);

        pandaBubbleView = outer;
        applyWolfOpacity();
        updateWolfSpriteForEdge(pandaEdge);

        pandaBubbleLp = baseOverlayParams(wPx, hPx,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        Point sz = service.getScreenSize();
        // Flush on Top Edge (Panda Mouse Pro style!), draggable to Left or Right edge anytime
        pandaBubbleLp.x = Math.max(dp(16), Math.round(sz.x * 0.28f));
        pandaBubbleLp.y = 0;

        final int[] downRaw = new int[2];
        final int[] startPos = new int[2];
        final boolean[] moved = new boolean[1];
        final int tapSlop = dp(8);

        outer.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    uiHandler.removeCallbacks(autoTuckRunnable);
                    cancelPandaAnim();
                    downRaw[0] = (int) e.getRawX();
                    downRaw[1] = (int) e.getRawY();
                    startPos[0] = pandaBubbleLp.x;
                    startPos[1] = pandaBubbleLp.y;
                    moved[0] = false;
                    v.animate().scaleX(0.92f).scaleY(0.92f).alpha(1f).setDuration(60).start();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    int dx = (int) e.getRawX() - downRaw[0];
                    int dy = (int) e.getRawY() - downRaw[1];
                    if (!moved[0] && (Math.abs(dx) + Math.abs(dy) > tapSlop)) {
                        moved[0] = true;
                        pandaTucked = false;
                        hidePandaMenu();
                    }
                    if (!moved[0]) return true;
                    Point cur = service.getScreenSize();
                    pandaBubbleLp.x = clampInt(startPos[0] + dx, 0, Math.max(0, cur.x - pandaBubbleLp.width));
                    pandaBubbleLp.y = clampInt(startPos[1] + dy, 0, Math.max(0, cur.y - pandaBubbleLp.height));
                    safeUpdate(pandaBubbleView, pandaBubbleLp);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(70).start();
                    if (!moved[0] && e.getActionMasked() == MotionEvent.ACTION_UP) {
                        if (editMode) {
                            setEditMode(false);
                        } else if (pandaMenuOpen) {
                            hidePandaMenu();
                            scheduleAutoTuck();
                        } else {
                            popPandaOutImmediate();
                            showPandaMenu();
                        }
                    } else {
                        snapPandaBubbleToNearestEdge();
                    }
                    refreshBarState();
                    return true;
            }
            return false;
        });

        safeAdd(pandaBubbleView, pandaBubbleLp);
        refreshBarState();
        scheduleAutoTuck();
    }

    private void snapPandaBubbleToNearestEdge() {
        if (pandaBubbleView == null || pandaBubbleLp == null) return;
        Point cur = service.getScreenSize();
        int cx = pandaBubbleLp.x + pandaBubbleLp.width / 2;
        int cy = pandaBubbleLp.y + pandaBubbleLp.height / 2;

        int distTop = cy;
        int distLeft = cx;
        int distRight = Math.max(0, cur.x - cx);

        if (distTop < dp(120) && distTop <= distLeft && distTop <= distRight) {
            pandaEdge = EDGE_TOP;
        } else if (distLeft <= distRight) {
            pandaEdge = EDGE_LEFT;
        } else {
            pandaEdge = EDGE_RIGHT;
        }

        pandaTucked = false;
        applyWolfEdgeGeometry(true);
        scheduleAutoTuck();
    }

    private void showPandaMenu() {
        hidePandaMenu();
        if (!visible || wm == null || pandaBubbleLp == null) return;
        pandaMenuOpen = true;

        LinearLayout dock = new LinearLayout(service);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(12), dp(5), dp(12), dp(5));
        dock.setBackgroundResource(R.drawable.bg_mini_dock);

        LinearLayout bMove = dockIconBtn(R.drawable.ic_move, "ย้ายปุ่ม", 0xFFFDE047, 0x22F59E0B, 0x66F59E0B);
        bMove.setOnClickListener(v -> {
            setEditMode(true);
            Toast.makeText(service, "ลากปุ่มและเป้าจุดคลิก แล้วแตะ ✓ ล็อกตำแหน่ง", Toast.LENGTH_SHORT).show();
        });
        dock.addView(bMove);

        LinearLayout bStudio = dockIconBtn(R.drawable.ic_macro, popupOpen ? "ปิดเมนู" : "มาโคร",
                Color.WHITE, popupOpen ? 0x66A855F7 : 0x33A855F7, COL_VIOLET);
        bStudio.setOnClickListener(v -> {
            hidePandaMenu();
            popupOpen = !popupOpen;
            if (popupOpen) openPopupPanel();
            else removePopupPanel();
            refreshBarState();
        });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp2.leftMargin = dp(6);
        dock.addView(bStudio, lp2);

        pandaMenuView = dock;
        int menuW = dp(202);
        int menuH = dp(46);
        int wPx = pandaBubbleLp.width;
        int hPx = pandaBubbleLp.height;
        Point sz = service.getScreenSize();

        pandaMenuLp = baseOverlayParams(
                menuW,
                menuH,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);

        if (pandaEdge == EDGE_TOP) {
            pandaMenuLp.x = clampInt(pandaBubbleLp.x + wPx / 2 - menuW / 2, dp(8), Math.max(dp(8), sz.x - menuW - dp(8)));
            pandaMenuLp.y = pandaBubbleLp.y + hPx + dp(4);
        } else if (pandaEdge == EDGE_RIGHT) {
            pandaMenuLp.x = Math.max(dp(8), pandaBubbleLp.x - menuW - dp(6));
            pandaMenuLp.y = clampInt(pandaBubbleLp.y + (hPx - menuH) / 2, dp(8), Math.max(dp(8), sz.y - menuH - dp(8)));
        } else {
            pandaMenuLp.x = Math.min(Math.max(dp(8), sz.x - menuW - dp(8)), pandaBubbleLp.x + wPx + dp(6));
            pandaMenuLp.y = clampInt(pandaBubbleLp.y + (hPx - menuH) / 2, dp(8), Math.max(dp(8), sz.y - menuH - dp(8)));
        }

        dock.setAlpha(0f);
        dock.setScaleX(0.92f);
        dock.setScaleY(0.92f);
        safeAdd(pandaMenuView, pandaMenuLp);
        dock.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(110).start();
        refreshBarState();
    }

    private void hidePandaMenu() {
        pandaMenuOpen = false;
        if (pandaMenuView != null) {
            safeRemove(pandaMenuView);
            pandaMenuView = null;
            pandaMenuLp = null;
        }
    }

    private LinearLayout dockIconBtn(int iconRes, String label, int tint, int fill, int stroke) {
        LinearLayout ll = new LinearLayout(service);
        ll.setOrientation(LinearLayout.HORIZONTAL);
        ll.setGravity(Gravity.CENTER_VERTICAL);
        ll.setPadding(dp(8), dp(5), dp(10), dp(5));
        ll.setBackground(pillBg(fill, stroke));

        ImageView iv = new ImageView(service);
        iv.setImageResource(iconRes);
        iv.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
        ll.addView(iv, new LinearLayout.LayoutParams(dp(15), dp(15)));

        TextView tv = new TextView(service);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(5), 0, 0, 0);
        ll.addView(tv);
        return ll;
    }

    private void showEditTopPill() {
        removeEditTopPill();
        if (!visible || wm == null) return;

        LinearLayout pill = new LinearLayout(service);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(14), dp(6), dp(8), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(99));
        bg.setColor(0xEE100D1C);
        bg.setStroke(dp(1), 0xFFFBBF24);
        pill.setBackground(bg);

        TextView tv = new TextView(service);
        tv.setText("✥ โหมดย้ายปุ่ม — ลากปุ่มและเป้าจุดคลิกได้เลย");
        tv.setTextColor(0xFFFEF08A);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        pill.addView(tv);

        Button btnLock = new Button(service);
        btnLock.setText("✓ ล็อกตำแหน่ง");
        btnLock.setTextColor(0xFF09070E);
        btnLock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        btnLock.setTypeface(Typeface.DEFAULT_BOLD);
        btnLock.setAllCaps(false);
        btnLock.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable lbg = new GradientDrawable();
        lbg.setCornerRadius(dp(99));
        lbg.setColor(0xFFF59E0B);
        btnLock.setBackground(lbg);
        btnLock.setOnClickListener(v -> {
            setEditMode(false);
            Toast.makeText(service, "ล็อกตำแหน่งแล้วพร้อมใช้งาน", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(28));
        blp.leftMargin = dp(10);
        pill.addView(btnLock, blp);

        editTopPillView = pill;
        Point sz = service.getScreenSize();
        WindowManager.LayoutParams lp = baseOverlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.x = 0;
        lp.y = dp(12);
        safeAdd(editTopPillView, lp);
    }

    private void removeEditTopPill() {
        if (editTopPillView != null) {
            safeRemove(editTopPillView);
            editTopPillView = null;
        }
    }

    // =========================================================================
    // 2. YORUR5R5XHIGHTBLACK · TRIGGER STUDIO (2-COLUMN PERSISTENT POPUP)
    // =========================================================================
    private void setPopupFocusable(boolean focusable) {
        if (popupRoot == null || popupLp == null) return;
        int curFlags = popupLp.flags;
        int nextFlags = focusable
                ? (curFlags & ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
                : (curFlags | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        if (nextFlags != curFlags) {
            popupLp.flags = nextFlags;
            popupLp.softInputMode = focusable
                    ? (WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
                    : WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED;
            safeUpdate(popupRoot, popupLp);
        }
    }

    private void removePopupPanel() {
        renameBarOpen = false;
        if (cachedTimeline != null) cachedTimeline.dismissInlineEditor();
        if (popupRoot != null) {
            GifVfxHelper.stop(studioHeaderVfx);
            studioHeaderVfx = null;
            setPopupFocusable(false);
            safeRemove(popupRoot);
            popupRoot = null;
            popupLp = null;
            studioProfileList = null;
            studioRightPane = null;
            popupRenameBar = null;
            cachedTimeline = null;
        }
    }

    private void openPopupPanel() {
        if (popupRoot != null) {
            refreshPopupInPlace();
            return;
        }
        if (!visible || wm == null) return;

        Point sz = service.getScreenSize();
        int panelW = Math.min(dp(660), Math.max(dp(360), sz.x - dp(32)));

        LinearLayout root = new LinearLayout(service);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_studio_frame);
        root.setPadding(dp(10), dp(8), dp(10), dp(10));

        // 1. Draggable Studio Header Banner (bg_studio_header.webp + animated Plasma Ribbons VFX!)
        FrameLayout headerWrap = new FrameLayout(service);
        headerWrap.setBackgroundResource(R.drawable.bg_studio_header);

        studioHeaderVfx = new ImageView(service);
        studioHeaderVfx.setScaleType(ImageView.ScaleType.CENTER_CROP);
        studioHeaderVfx.setAlpha(0.42f);
        if (MacroStore.isVfxEnabled(service)) {
            GifVfxHelper.bindAssetGif(service, studioHeaderVfx, "vfx_plasma.gif", true);
        } else {
            studioHeaderVfx.setVisibility(View.GONE);
        }
        headerWrap.addView(studioHeaderVfx, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout header = new LinearLayout(service);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(10), dp(6), dp(8), dp(6));

        // Left spacer leaves room for the printed "YORUR5R5XHIGHTBLACK · TRIGGER STUDIO" crest on bg_studio_header
        View brandZone = new View(service);
        header.addView(brandZone, new LinearLayout.LayoutParams(0, dp(36), 1.15f));

        // Segmented Tabs
        LinearLayout tabWrap = new LinearLayout(service);
        tabWrap.setOrientation(LinearLayout.HORIZONTAL);
        tabWrap.setPadding(dp(3), dp(3), dp(3), dp(3));
        tabWrap.setBackground(pillBg(0xCC07060C, COL_BORDER));

        btnTabMacro = tabPill("มาโคร");
        btnTabMacro.setOnClickListener(v -> {
            if (activeTab != 0) {
                activeTab = 0;
                refreshPopupInPlace();
            }
        });
        tabWrap.addView(btnTabMacro, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(26)));

        btnTabButton = tabPill("ปุ่มกด");
        btnTabButton.setOnClickListener(v -> {
            if (activeTab != 1) {
                activeTab = 1;
                if (cachedTimeline != null) cachedTimeline.dismissInlineEditor();
                refreshPopupInPlace();
            }
        });
        LinearLayout.LayoutParams t1bLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(26));
        t1bLp.leftMargin = dp(3);
        tabWrap.addView(btnTabButton, t1bLp);

        btnTabCrosshair = tabPill("เป้ากลาง");
        btnTabCrosshair.setOnClickListener(v -> {
            if (activeTab != 2) {
                activeTab = 2;
                if (cachedTimeline != null) cachedTimeline.dismissInlineEditor();
                refreshPopupInPlace();
            }
        });
        LinearLayout.LayoutParams t2xLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(26));
        t2xLp.leftMargin = dp(3);
        tabWrap.addView(btnTabCrosshair, t2xLp);

        btnTabSettings = tabPill("ระบบ");
        btnTabSettings.setOnClickListener(v -> {
            if (activeTab != 3) {
                activeTab = 3;
                if (cachedTimeline != null) cachedTimeline.dismissInlineEditor();
                refreshPopupInPlace();
            }
        });
        LinearLayout.LayoutParams t2Lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(26));
        t2Lp.leftMargin = dp(3);
        tabWrap.addView(btnTabSettings, t2Lp);

        btnTabAiAim = tabPill("AI AIM");
        btnTabAiAim.setOnClickListener(v -> {
            if (activeTab != 4) {
                activeTab = 4;
                if (cachedTimeline != null) cachedTimeline.dismissInlineEditor();
                refreshPopupInPlace();
            }
        });
        LinearLayout.LayoutParams t4Lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(26));
        t4Lp.leftMargin = dp(3);
        tabWrap.addView(btnTabAiAim, t4Lp);
        header.addView(tabWrap);

        // Reset defaults icon button
        TextView btnReset = new TextView(service);
        btnReset.setText("↺");
        btnReset.setTextColor(0xFFE9D5FF);
        btnReset.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        btnReset.setGravity(Gravity.CENTER);
        btnReset.setBackground(pillBg(COL_SURFACE, COL_BORDER));
        btnReset.setOnClickListener(v -> resetAllDefaultsInOverlay());
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        rLp.leftMargin = dp(8);
        header.addView(btnReset, rLp);

        // Close icon button (uses ic_close.png!)
        ImageView btnClosePop = new ImageView(service);
        btnClosePop.setImageResource(R.drawable.ic_close);
        btnClosePop.setColorFilter(0xFFFCA5A5, PorterDuff.Mode.SRC_IN);
        btnClosePop.setPadding(dp(6), dp(6), dp(6), dp(6));
        btnClosePop.setBackground(pillBg(0x44EF4444, 0x88EF4444));
        btnClosePop.setOnClickListener(v -> {
            popupOpen = false;
            removePopupPanel();
            refreshBarState();
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        cLp.leftMargin = dp(5);
        header.addView(btnClosePop, cLp);

        headerWrap.addView(header, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        root.addView(headerWrap, hLp);

        // Inline Rename Bar (shown only when editing name)
        popupRenameBar = new LinearLayout(service);
        popupRenameBar.setOrientation(LinearLayout.HORIZONTAL);
        popupRenameBar.setGravity(Gravity.CENTER_VERTICAL);
        popupRenameBar.setPadding(dp(8), dp(5), dp(8), dp(5));
        popupRenameBar.setVisibility(View.GONE);
        popupRenameBar.setBackground(pillBg(0xFF100E1E, COL_CYAN));

        etRenameProfile = new EditText(service);
        etRenameProfile.setSingleLine(true);
        etRenameProfile.setHint("ตั้งชื่อโปรไฟล์ใหม่");
        etRenameProfile.setTextColor(Color.WHITE);
        etRenameProfile.setHintTextColor(0xFF64748B);
        etRenameProfile.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        etRenameProfile.setImeOptions(EditorInfo.IME_ACTION_DONE);
        etRenameProfile.setPadding(dp(8), dp(4), dp(8), dp(4));
        etRenameProfile.setBackground(pillBg(0xFF06050B, COL_BORDER));
        etRenameProfile.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                commitRename();
                return true;
            }
            return false;
        });
        popupRenameBar.addView(etRenameProfile, new LinearLayout.LayoutParams(0, dp(30), 1f));

        Button btnRnOk = miniBtn("✓ บันทึก", 0xFF7C3AED);
        btnRnOk.setOnClickListener(v -> commitRename());
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(28));
        okLp.leftMargin = dp(6);
        popupRenameBar.addView(btnRnOk, okLp);

        Button btnRnNo = miniBtn("✕", 0xFF334155);
        btnRnNo.setOnClickListener(v -> closeRenameBar());
        LinearLayout.LayoutParams noLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        noLp.leftMargin = dp(4);
        popupRenameBar.addView(btnRnNo, noLp);

        LinearLayout.LayoutParams rnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rnLp.topMargin = dp(6);
        root.addView(popupRenameBar, rnLp);

        // 2. Two-Column Body (Left Profile Rail + Right Clean G HUB / ROG Stage)
        LinearLayout body = new LinearLayout(service);
        body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(6);

        // Left Profile Rail
        LinearLayout rail = new LinearLayout(service);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setPadding(dp(7), dp(7), dp(7), dp(7));
        rail.setBackground(pillBg(0xCC07060C, COL_BORDER));

        LinearLayout railHead = new LinearLayout(service);
        railHead.setOrientation(LinearLayout.HORIZONTAL);
        railHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView tvR = new TextView(service);
        tvR.setText("PROFILES");
        tvR.setTextColor(0xFF9890B3);
        tvR.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        tvR.setTypeface(Typeface.DEFAULT_BOLD);
        railHead.addView(tvR, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        tvRailCount = new TextView(service);
        tvRailCount.setTextColor(0xFF4ADE80);
        tvRailCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        tvRailCount.setTypeface(Typeface.DEFAULT_BOLD);
        railHead.addView(tvRailCount);
        rail.addView(railHead);

        ScrollView railScroll = new ScrollView(service);
        railScroll.setVerticalScrollBarEnabled(false);
        studioProfileList = new LinearLayout(service);
        studioProfileList.setOrientation(LinearLayout.VERTICAL);
        railScroll.addView(studioProfileList);
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(192));
        rsLp.topMargin = dp(6);
        rail.addView(railScroll, rsLp);

        // Compact bottom tool bar (+ New, Copy, Export, Import)
        LinearLayout toolRow = new LinearLayout(service);
        toolRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.topMargin = dp(6);

        TextView tAdd = railToolBtn("+", 0xFF15803D, "สร้างใหม่");
        tAdd.setOnClickListener(v -> createQuickProfile());
        TextView tDup = railToolBtn("❐", 0xFF1D4ED8, "คัดลอก");
        tDup.setOnClickListener(v -> duplicateActiveInOverlay());
        TextView tExp = railToolBtn("↗", 0xFF0369A1, "ส่งออก");
        tExp.setOnClickListener(v -> exportActiveInOverlay());
        TextView tImp = railToolBtn("↙", 0xFF047857, "นำเข้า");
        tImp.setOnClickListener(v -> importClipboardInOverlay());

        addEqualRow(toolRow, dp(28), tAdd, tDup, tExp, tImp);
        rail.addView(toolRow, trLp);

        int railW = panelW >= dp(520) ? dp(164) : dp(132);
        body.addView(rail, new LinearLayout.LayoutParams(railW, LinearLayout.LayoutParams.WRAP_CONTENT));

        // Right Stage Container
        ScrollView rightScroll = new ScrollView(service);
        rightScroll.setVerticalScrollBarEnabled(false);
        studioRightPane = new LinearLayout(service);
        studioRightPane.setOrientation(LinearLayout.VERTICAL);
        studioRightPane.setPadding(dp(10), dp(4), dp(2), dp(2));
        rightScroll.addView(studioRightPane);
        body.addView(rightScroll, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(body, bodyLp);

        popupRoot = root;
        int panelH = Math.min(dp(346), Math.max(dp(280), Math.round(sz.y * 0.54f)));
        popupLp = baseOverlayParams(panelW, panelH,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);

        // Remember saved X/Y position — NEVER jumps back to center!
        if (savedPopupX == Integer.MIN_VALUE || savedPopupY == Integer.MIN_VALUE) {
            savedPopupX = Math.max(dp(58), (sz.x - panelW) / 2);
            savedPopupY = Math.max(dp(44), Math.round(sz.y * 0.12f));
        }
        popupLp.x = clampInt(savedPopupX, dp(6), Math.max(dp(6), sz.x - panelW - dp(6)));
        popupLp.y = clampInt(savedPopupY, dp(6), Math.max(dp(6), sz.y - dp(220)));

        final int[] downRaw = new int[2];
        final int[] startPos = new int[2];
        brandZone.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRaw[0] = (int) e.getRawX();
                    downRaw[1] = (int) e.getRawY();
                    startPos[0] = popupLp.x;
                    startPos[1] = popupLp.y;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    Point cur = service.getScreenSize();
                    int pw = Math.max(panelW, popupRoot.getWidth());
                    int ph = Math.max(dp(180), popupRoot.getHeight());
                    popupLp.x = clampInt(startPos[0] + ((int) e.getRawX() - downRaw[0]), 0, Math.max(0, cur.x - pw));
                    popupLp.y = clampInt(startPos[1] + ((int) e.getRawY() - downRaw[1]), 0, Math.max(0, cur.y - ph));
                    savedPopupX = popupLp.x;
                    savedPopupY = popupLp.y;
                    safeUpdate(popupRoot, popupLp);
                    return true;
                case MotionEvent.ACTION_UP:
                    return true;
            }
            return false;
        });

        root.setAlpha(0f);
        root.setScaleX(0.96f);
        root.setScaleY(0.96f);
        safeAdd(popupRoot, popupLp);
        refreshPopupInPlace();
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(110).start();
    }

    private void refreshPopupInPlace() {
        if (popupRoot == null || studioProfileList == null || studioRightPane == null) return;
        final TriggerProfile p = editingProfile();

        // Update Tab Pills
        btnTabMacro.setTextColor(activeTab == 0 ? Color.WHITE : 0xFF9890B3);
        btnTabMacro.setBackground(activeTab == 0 ? pillBg(0x55A855F7, COL_VIOLET) : null);
        if (btnTabButton != null) {
            btnTabButton.setTextColor(activeTab == 1 ? Color.WHITE : 0xFF9890B3);
            btnTabButton.setBackground(activeTab == 1 ? pillBg(0x55EC4899, COL_MAGENTA) : null);
        }
        if (btnTabCrosshair != null) {
            btnTabCrosshair.setTextColor(activeTab == 2 ? Color.WHITE : 0xFF9890B3);
            btnTabCrosshair.setBackground(activeTab == 2 ? pillBg(0x5522C55E, 0xFF22C55E) : null);
        }
        btnTabSettings.setTextColor(activeTab == 3 ? Color.WHITE : 0xFF9890B3);
        btnTabSettings.setBackground(activeTab == 3 ? pillBg(0x5538BDF8, 0xFF38BDF8) : null);
        if (btnTabAiAim != null) {
            btnTabAiAim.setTextColor(activeTab == 4 ? Color.WHITE : 0xFF9890B3);
            btnTabAiAim.setBackground(activeTab == 4 ? pillBg(0x55F59E0B, 0xFFF59E0B) : null);
        }

        // Update Left Profile Rail
        int onCount = 0;
        for (TriggerProfile x : profiles) if (x.enabled) onCount++;
        tvRailCount.setText(onCount + " ON");
        tvRailCount.setTextColor(onCount > 0 ? 0xFF4ADE80 : 0xFF64748B);

        studioProfileList.removeAllViews();
        for (final TriggerProfile prof : profiles) {
            boolean isSel = prof.id.equals(p.id);
            LinearLayout card = new LinearLayout(service);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(7), dp(6), dp(6), dp(6));
            card.setBackground(pillBg(isSel ? 0x33A855F7 : 0xFF0E0C1A, isSel ? COL_VIOLET : 0xFF211C38));

            View dot = new View(service);
            GradientDrawable dbg = new GradientDrawable();
            dbg.setShape(GradientDrawable.OVAL);
            dbg.setColor(prof.color);
            dot.setBackground(dbg);
            card.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));

            LinearLayout meta = new LinearLayout(service);
            meta.setOrientation(LinearLayout.VERTICAL);
            meta.setPadding(dp(6), 0, dp(4), 0);

            TextView tvN = new TextView(service);
            tvN.setText(prof.name);
            tvN.setTextColor(Color.WHITE);
            tvN.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            tvN.setTypeface(Typeface.DEFAULT_BOLD);
            tvN.setSingleLine(true);
            meta.addView(tvN);

            TextView tvS = new TextView(service);
            tvS.setText(shortMode(prof.mode) + " · " + prof.totalDurationMs() + "ms");
            tvS.setTextColor(0xFF9890B3);
            tvS.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            tvS.setSingleLine(true);
            meta.addView(tvS);
            card.addView(meta, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            // 1-tap ON/OFF pill for simultaneous multi-button display
            TextView vis = new TextView(service);
            vis.setText(prof.enabled ? "ON" : "OFF");
            vis.setTextColor(prof.enabled ? 0xFF4ADE80 : 0xFF64748B);
            vis.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
            vis.setTypeface(Typeface.DEFAULT_BOLD);
            vis.setGravity(Gravity.CENTER);
            vis.setPadding(dp(5), dp(2), dp(5), dp(2));
            vis.setBackground(pillBg(prof.enabled ? 0x3322C55E : 0xFF1A172B, prof.enabled ? 0xFF22C55E : 0xFF334155));
            vis.setOnClickListener(v -> {
                prof.enabled = !prof.enabled;
                if (!prof.enabled) hardStopAndFlush();
                else MacroStore.ensureNoButtonOverlap(profiles);
                MacroStore.saveProfiles(service, profiles);
                rebuildTriggerWindows();
                refreshPopupInPlace();
            });
            card.addView(vis);

            card.setOnClickListener(v -> {
                if (!prof.id.equals(editingProfile().id)) {
                    MacroStore.setActiveProfileId(service, prof.id);
                    closeRenameBar();
                    refreshPopupInPlace();
                }
            });

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(5);
            studioProfileList.addView(card, clp);
        }

        // Update Right Stage
        studioRightPane.removeAllViews();
        if (activeTab == 0) {
            buildMacroTab(p);
        } else if (activeTab == 1) {
            buildButtonTab(p);
        } else if (activeTab == 2) {
            buildCrosshairTab();
        } else if (activeTab == 4) {
            buildAiAimTab();
        } else {
            buildHudSettingsTab(p);
        }
    }

    private void buildMacroTab(final TriggerProfile p) {
        // Row 1: Mode Segmented Bar + +Target + Rename/Delete shortcuts
        LinearLayout topRow = new LinearLayout(service);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.bottomMargin = dp(8);

        LinearLayout seg = new LinearLayout(service);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setPadding(dp(2), dp(2), dp(2), dp(2));
        seg.setBackground(pillBg(0xFF06050B, COL_BORDER));

        String[] labels = new String[]{"แตะเริ่ม/หยุด", "กดค้าง", "1 ครั้ง"};
        int[] codes = new int[]{TriggerProfile.MODE_TOGGLE_LOOP, TriggerProfile.MODE_HOLD_REPEAT, TriggerProfile.MODE_ONCE};
        for (int i = 0; i < codes.length; i++) {
            final int mc = codes[i];
            boolean on = p.mode == mc;
            TextView mb = new TextView(service);
            mb.setText(labels[i]);
            mb.setTextColor(on ? Color.WHITE : 0xFF9890B3);
            mb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            mb.setTypeface(Typeface.DEFAULT_BOLD);
            mb.setGravity(Gravity.CENTER);
            mb.setPadding(dp(10), dp(4), dp(10), dp(4));
            if (on) {
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{COL_VIOLET, COL_MAGENTA});
                g.setCornerRadius(dp(7));
                mb.setBackground(g);
            }
            mb.setOnClickListener(v -> {
                if (p.mode != mc) {
                    p.mode = mc;
                    hardStopAndFlush();
                    MacroStore.saveProfiles(service, profiles);
                    updateAllTriggerAppearances();
                    refreshPopupInPlace();
                }
            });
            seg.addView(mb, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(26)));
        }
        topRow.addView(seg);

        View sp = new View(service);
        topRow.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

        if (p.targets.size() < 4) {
            TextView bTgt = new TextView(service);
            bTgt.setText("+ จุดคลิก (" + p.targets.size() + "/4)");
            bTgt.setTextColor(0xFFE9D5FF);
            bTgt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            bTgt.setTypeface(Typeface.DEFAULT_BOLD);
            bTgt.setPadding(dp(8), dp(5), dp(8), dp(5));
            bTgt.setBackground(pillBg(0x33A855F7, COL_VIOLET));
            bTgt.setOnClickListener(v -> {
                TargetPoint nt = p.addNewTarget();
                pendingNewTargetId = nt.id;
                MacroStore.saveProfiles(service, profiles);
                rebuildTriggerWindows();
                refreshPopupInPlace();
                Toast.makeText(service, "เพิ่มจุดคลิก [" + nt.label + "] แล้ว — แตะไอคอนเพื่อย้ายวาง", Toast.LENGTH_SHORT).show();
            });
            topRow.addView(bTgt);
        }
        studioRightPane.addView(topRow, trLp);

        // Row 2: Pure Logitech G HUB Timeline
        if (cachedTimeline == null) {
            cachedTimeline = new MacroTimelineView(service);
            cachedTimeline.setOnInputFocusListener(this::setPopupFocusable);
        }
        cachedTimeline.setOnStepsChangedListener((newSteps, removedTargetId) -> {
            TriggerProfile cur = editingProfile();
            cur.steps = new ArrayList<>(newSteps);
            if (pendingNewTargetId != null && isTargetUsedInSteps(pendingNewTargetId, cur.steps)) {
                pendingNewTargetId = null;
            }
            boolean pruned = false;
            if (removedTargetId != null && cur.targets.size() > 1) {
                for (int i = cur.targets.size() - 1; i >= 1; i--) {
                    TargetPoint tp = cur.targets.get(i);
                    if (!tp.id.equals(pendingNewTargetId) && !isTargetUsedInSteps(tp.id, cur.steps)) {
                        cur.targets.remove(i);
                        pruned = true;
                    }
                }
            }
            MacroStore.saveProfiles(service, profiles);
            if (pruned) {
                rebuildTriggerWindows();
                refreshPopupInPlace();
            }
        });
        cachedTimeline.setOnLoopGapChangedListener(newGap -> {
            TriggerProfile cur = editingProfile();
            cur.repeatGapMs = newGap;
            MacroStore.saveProfiles(service, profiles);
        });
        cachedTimeline.configureProfile(p);
        if (cachedTimeline.getParent() != null) {
            ((LinearLayout) cachedTimeline.getParent()).removeView(cachedTimeline);
        }
        studioRightPane.addView(cachedTimeline);

        // Card: Click Targets Management (belongs with Macro!)
        LinearLayout tgtCard = CyberUiKit.sectionCard(service, "จุดคลิกบนหน้าจอ (CLICK TARGETS)");
        LinearLayout tgtRow = new LinearLayout(service);
        tgtRow.setOrientation(LinearLayout.HORIZONTAL);
        tgtRow.setGravity(Gravity.CENTER_VERTICAL);
        for (TargetPoint tp : p.targets) {
            TextView pill = new TextView(service);
            pill.setText("⊕ " + tp.label);
            pill.setTextColor(Color.WHITE);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setPadding(dp(8), dp(4), dp(8), dp(4));
            pill.setBackground(pillBg(0xFF1A1530, tp.color));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            plp.rightMargin = dp(5);
            tgtRow.addView(pill, plp);
        }
        if (p.targets.size() > 1) {
            TextView bRem = CyberUiKit.chipButton(service, "− ลบจุดท้าย", 0x44EF4444, 0x99EF4444, 0xFFFCA5A5);
            bRem.setOnClickListener(v -> {
                TargetPoint removed = p.targets.remove(p.targets.size() - 1);
                List<MacroStep> kept = new ArrayList<>();
                for (MacroStep s : p.steps) {
                    if (s.type == MacroStep.Type.SLEEP || !removed.id.equals(s.targetId)) kept.add(s);
                }
                while (kept.size() > 1 && kept.get(0).type == MacroStep.Type.SLEEP) kept.remove(0);
                while (kept.size() > 1 && kept.get(kept.size() - 1).type == MacroStep.Type.SLEEP) kept.remove(kept.size() - 1);
                if (kept.isEmpty()) kept.add(MacroStep.tap(p.targets.get(0).id, 50));
                p.steps = kept;
                MacroStore.saveProfiles(service, profiles);
                rebuildTriggerWindows();
                refreshPopupInPlace();
            });
            tgtRow.addView(bRem);
        }
        View spT = new View(service);
        tgtRow.addView(spT, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView bMove = CyberUiKit.chipButton(service, "✥ ย้ายตำแหน่ง", 0x44F59E0B, 0xCCF59E0B, 0xFFFDE68A);
        bMove.setOnClickListener(v -> setEditMode(true));
        tgtRow.addView(bMove);
        tgtCard.addView(tgtRow);
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tcLp.topMargin = dp(8);
        studioRightPane.addView(tgtCard, tcLp);
    }

    private void buildButtonTab(final TriggerProfile p) {
        // Card 1: Button Size & Opacity (Custom CyberSliders)
        LinearLayout sizeCard = CyberUiKit.sectionCard(service, "ขนาด & ความโปร่งใส · ปุ่ม [" + p.badge + "]");
        int curSizeDp = clampInt(p.sizeDp, MIN_BTN_DP, MAX_BTN_DP);
        LinearLayout sizeRow = CyberUiKit.sliderRow(
                service,
                "ขนาดปุ่มกด",
                MIN_BTN_DP,
                MAX_BTN_DP,
                curSizeDp,
                v -> v + " dp",
                (nextDp, finished) -> {
                    p.sizeDp = nextDp;
                    applyLiveTriggerSize(p);
                    if (finished) MacroStore.saveProfiles(service, profiles);
                }
        );
        sizeCard.addView(sizeRow);

        LinearLayout alphaRow = CyberUiKit.sliderRow(
                service,
                "ความทึบปุ่มกด (ค่าน้อย = โปร่งใส)",
                5,
                100,
                Math.round(OpacitySlider.clamp(p.alpha) * 100f),
                v -> v + "%",
                (val, finished) -> {
                    updateOverlayOpacity(p.id, val / 100f);
                    if (finished) MacroStore.saveProfiles(service, profiles);
                }
        );
        LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        arLp.topMargin = dp(6);
        sizeCard.addView(alphaRow, arLp);
        studioRightPane.addView(sizeCard);

        // Card 2: Style & Color
        LinearLayout styleCard = CyberUiKit.sectionCard(service, "รูปแบบ & สีปุ่ม (STYLE & COLOR)");
        LinearLayout styleRow = new LinearLayout(service);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        styleRow.setGravity(Gravity.CENTER_VERTICAL);

        String[] styleNames = new String[]{"วงแหวน", "กระจก", "Hex", "แคปซูล", "โปร่งใส"};
        for (int i = 0; i < styleNames.length; i++) {
            final int st = i;
            boolean sel = (p.buttonStyle == st);
            TextView pill = new TextView(service);
            pill.setText(styleNames[i]);
            pill.setTextColor(sel ? Color.WHITE : 0xFF9890B3);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(dp(4), dp(5), dp(4), dp(5));
            if (sel) {
                GradientDrawable gd = new GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xCC8B5CF6, 0xCCEC4899});
                gd.setCornerRadius(dp(7));
                pill.setBackground(gd);
            } else {
                pill.setBackground(pillBg(0xFF161226, COL_BORDER));
            }
            pill.setOnClickListener(v -> {
                if (p.buttonStyle != st) {
                    p.buttonStyle = st;
                    MacroStore.saveProfiles(service, profiles);
                    applyLiveTriggerSize(p);
                    refreshPopupInPlace();
                }
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(27), 1f);
            if (i > 0) slp.leftMargin = dp(4);
            styleRow.addView(pill, slp);
        }
        styleCard.addView(styleRow);

        LinearLayout colRow = new LinearLayout(service);
        colRow.setOrientation(LinearLayout.HORIZONTAL);
        colRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        crLp.topMargin = dp(9);

        TextView tvC = new TextView(service);
        tvC.setText("สีปุ่ม");
        tvC.setTextColor(0xFF9890B3);
        tvC.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tvC.setPadding(0, 0, dp(10), 0);
        colRow.addView(tvC);

        for (final int c : BUTTON_COLORS) {
            View dot = new View(service);
            GradientDrawable dbg = new GradientDrawable();
            dbg.setShape(GradientDrawable.OVAL);
            dbg.setColor(c);
            dbg.setStroke(dp(p.color == c ? 3 : 1), p.color == c ? Color.WHITE : 0x55FFFFFF);
            dot.setBackground(dbg);
            dot.setOnClickListener(v -> {
                p.color = c;
                MacroStore.saveProfiles(service, profiles);
                updateAllTriggerAppearances();
                refreshPopupInPlace();
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(22), dp(22));
            dlp.rightMargin = dp(8);
            colRow.addView(dot, dlp);
        }
        styleCard.addView(colRow, crLp);

        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        scLp.topMargin = dp(8);
        studioRightPane.addView(styleCard, scLp);

        // Card 3: Profile Actions
        LinearLayout actCard = CyberUiKit.sectionCard(service, "จัดการโปรไฟล์ (PROFILE)");
        LinearLayout actRow = new LinearLayout(service);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        actRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView bRename = CyberUiKit.chipButton(service, "✎ เปลี่ยนชื่อ", 0x3364748B, 0x8864748B, 0xFFE2E8F0);
        bRename.setOnClickListener(v -> openRenameBar(p));
        actRow.addView(bRename);

        TextView bMove = CyberUiKit.chipButton(service, "✥ ย้ายปุ่ม", 0x33F59E0B, 0xAAF59E0B, 0xFFFDE68A);
        bMove.setOnClickListener(v -> setEditMode(true));
        LinearLayout.LayoutParams mvLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mvLp.leftMargin = dp(6);
        actRow.addView(bMove, mvLp);

        View spAct = new View(service);
        actRow.addView(spAct, new LinearLayout.LayoutParams(0, 1, 1f));

        if (profiles.size() > 1) {
            TextView bDel = CyberUiKit.chipButton(service, "ลบโปรไฟล์", 0x44EF4444, 0xAAEF4444, 0xFFFCA5A5);
            bDel.setOnClickListener(v -> {
                hardStopAndFlush();
                profiles.remove(p);
                MacroStore.saveProfiles(service, profiles);
                MacroStore.setActiveProfileId(service, profiles.get(0).id);
                rebuildTriggerWindows();
                refreshPopupInPlace();
            });
            actRow.addView(bDel);
        }
        actCard.addView(actRow);

        LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        acLp.topMargin = dp(8);
        studioRightPane.addView(actCard, acLp);
    }

    private void buildHudSettingsTab(final TriggerProfile p) {
        // Card 1: Wolf Overlay HUD
        LinearLayout hudCard = CyberUiKit.sectionCard(service, "ไอคอนหมาป่า (FLOATING HUD)");
        LinearLayout wolfRow = CyberUiKit.sliderRow(
                service,
                "ความทึบไอคอนหมาป่า (ค่าน้อย = โปร่งใส)",
                5,
                100,
                Math.round(OpacitySlider.clamp(MacroStore.getWolfAlpha(service)) * 100f),
                v -> v + "%",
                (val, finished) -> {
                    MacroStore.setWolfAlpha(service, val / 100f);
                    applyWolfOpacity();
                }
        );
        hudCard.addView(wolfRow);
        studioRightPane.addView(hudCard);

        // Card 2: Gameplay & Visual Effects (Custom CyberSwitch pills — zero stock Android switches!)
        LinearLayout sysCard = CyberUiKit.sectionCard(service, "การทำงาน & เอฟเฟกต์ (GAMEPLAY & VFX)");

        sysCard.addView(CyberUiKit.switchRow(
                service,
                "ซ่อนเป้าจุดคลิกตอนเล่นจริง",
                "แสดงเป้าเฉพาะตอนเปิดโหมดย้ายตำแหน่ง",
                MacroStore.isHidePucksInPlayMode(service),
                on -> {
                    MacroStore.setHidePucksInPlayMode(service, on);
                    rebuildTriggerWindows();
                }
        ));

        View div2 = new View(service);
        div2.setBackgroundColor(0xFF221C3A);
        LinearLayout.LayoutParams d2Lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        d2Lp.topMargin = dp(3); d2Lp.bottomMargin = dp(3);
        sysCard.addView(div2, d2Lp);

        sysCard.addView(CyberUiKit.switchRow(
                service,
                "✦ เอฟเฟกต์แสง VFX (Orbit & Spark)",
                "แสงนีออนรอบปุ่มและแบนเนอร์หัวสตูดิโอ",
                MacroStore.isVfxEnabled(service),
                on -> {
                    MacroStore.setVfxEnabled(service, on);
                    if (studioHeaderVfx != null) {
                        if (on) {
                            studioHeaderVfx.setVisibility(View.VISIBLE);
                            if (studioHeaderVfx.getDrawable() == null) {
                                GifVfxHelper.bindAssetGif(service, studioHeaderVfx, "vfx_plasma.gif", true);
                            } else {
                                GifVfxHelper.start(studioHeaderVfx);
                            }
                        } else {
                            GifVfxHelper.stop(studioHeaderVfx);
                            studioHeaderVfx.setVisibility(View.GONE);
                        }
                    }
                    updateAllTriggerAppearances();
                    refreshBarState();
                }
        ));

        LinearLayout.LayoutParams syLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        syLp.topMargin = dp(8);
        studioRightPane.addView(sysCard, syLp);

        // Card 3: Browser Maintenance (Anti-Ban Clean)
        LinearLayout brCard = CyberUiKit.sectionCard(service, "เบราว์เซอร์ & ความสะอาด (BROWSER)");
        Button btnCleanBrowser = new Button(service);
        btnCleanBrowser.setText("ล้างแคชเบราว์เซอร์ + รีโหลดเกม (Anti-Ban Clean)");
        btnCleanBrowser.setTextColor(0xFFFDE68A);
        btnCleanBrowser.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        btnCleanBrowser.setTypeface(Typeface.DEFAULT_BOLD);
        btnCleanBrowser.setAllCaps(false);
        btnCleanBrowser.setBackground(pillBg(0xFF3B220B, 0xFFF59E0B));
        btnCleanBrowser.setOnClickListener(v -> {
            removePopupPanel();
            service.clearBrowserData();
        });
        brCard.addView(btnCleanBrowser, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(36)));
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(8);
        studioRightPane.addView(brCard, brLp);
    }

    private void buildCrosshairTab() {
        LinearLayout xhCard = CyberUiKit.sectionCard(service, "เป้ากลางจอ (CROSSHAIR)");
        xhCard.addView(CyberUiKit.switchRow(
                service,
                "เปิดเป้ากลางจอ (Crosshair)",
                "แสดงเป้าเล็งกลางหน้าจอตลอดเวลา",
                MacroStore.isCrosshairEnabled(service),
                on -> {
                    MacroStore.setCrosshairEnabled(service, on);
                    service.notifyCrosshairChanged();
                }
        ));

        // 5 Style chips (+ / จุด / วง / T / X)
        LinearLayout styleRow = new LinearLayout(service);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] styleNames = new String[]{"+", "จุด", "วง", "T", "X"};
        int curStyle = MacroStore.getCrosshairStyle(service);
        for (int si = 0; si < styleNames.length; si++) {
            final int styleIdx = si;
            boolean sel = (si == curStyle);
            TextView chip = new TextView(service);
            chip.setText(styleNames[si]);
            chip.setTextColor(sel ? Color.WHITE : 0xFFA59DC0);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(pillBg(sel ? 0x5522C55E : 0xFF1A1530, sel ? 0xFF22C55E : COL_BORDER));
            chip.setOnClickListener(v -> {
                MacroStore.setCrosshairStyle(service, styleIdx);
                MacroStore.setCrosshairEnabled(service, true);
                service.notifyCrosshairChanged();
                refreshPopupInPlace();
            });
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, dp(32), 1f);
            if (si > 0) cLp.leftMargin = dp(5);
            styleRow.addView(chip, cLp);
        }
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = dp(8);
        xhCard.addView(styleRow, srLp);

        // 6 Color swatches
        LinearLayout colRow = new LinearLayout(service);
        colRow.setOrientation(LinearLayout.HORIZONTAL);
        int[] xhColors = new int[]{0xFF22C55E, 0xFFEF4444, 0xFF00D8FF, 0xFFFACC15, 0xFFEC4899, 0xFFFFFFFF};
        int curXhCol = MacroStore.getCrosshairColor(service);
        for (int ci = 0; ci < xhColors.length; ci++) {
            final int colVal = xhColors[ci];
            boolean sel = (colVal == curXhCol);
            View dot = new View(service);
            GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            dg.setColor(colVal);
            dg.setStroke(dp(sel ? 2 : 1), sel ? Color.WHITE : 0x55FFFFFF);
            dot.setBackground(dg);
            dot.setOnClickListener(v -> {
                MacroStore.setCrosshairColor(service, colVal);
                service.notifyCrosshairChanged();
                refreshPopupInPlace();
            });
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(26), dp(26));
            if (ci > 0) dLp.leftMargin = dp(8);
            colRow.addView(dot, dLp);
        }
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        crLp.topMargin = dp(10);
        crLp.bottomMargin = dp(4);
        xhCard.addView(colRow, crLp);

        xhCard.addView(CyberUiKit.sliderRow(
                service,
                "ขนาดเป้ากลางจอ",
                4,
                36,
                MacroStore.getCrosshairSize(service),
                v -> v + "dp",
                (val, finished) -> {
                    MacroStore.setCrosshairSize(service, val);
                    service.notifyCrosshairChanged();
                }
        ));

        xhCard.addView(CyberUiKit.sliderRow(
                service,
                "ความทึบเป้ากลางจอ",
                20,
                100,
                Math.round(MacroStore.getCrosshairAlpha(service) * 100f),
                v -> v + "%",
                (val, finished) -> {
                    MacroStore.setCrosshairAlpha(service, val / 100f);
                    service.notifyCrosshairChanged();
                }
        ));

        studioRightPane.addView(xhCard, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void duplicateActiveInOverlay() {
        hardStopAndFlush();
        TriggerProfile copy = ProfileCodec.duplicate(editingProfile(), profiles.size());
        profiles.add(copy);
        MacroStore.ensureNoButtonOverlap(profiles);
        MacroStore.saveProfiles(service, profiles);
        MacroStore.setActiveProfileId(service, copy.id);
        rebuildTriggerWindows();
        refreshPopupInPlace();
        Toast.makeText(service, "คัดลอกเป็น [" + copy.name + "] แล้ว", Toast.LENGTH_SHORT).show();
    }

    private void exportActiveInOverlay() {
        try {
            TriggerProfile p = editingProfile();
            String code = ProfileCodec.exportProfileCode(p);
            ProfileCodec.copyToClipboard(service, "ROG Profile: " + p.name, code);
            Toast.makeText(service, "คัดลอกโค้ดส่งออก [" + p.name + "] ลงคลิปบอร์ดแล้ว", Toast.LENGTH_LONG).show();
        } catch (Exception ex) {
            Toast.makeText(service, "ส่งออกไม่สำเร็จ", Toast.LENGTH_SHORT).show();
        }
    }

    private void importClipboardInOverlay() {
        try {
            String clip = ProfileCodec.readFromClipboard(service);
            List<TriggerProfile> imported = ProfileCodec.importFromText(clip);
            hardStopAndFlush();
            profiles.addAll(imported);
            MacroStore.ensureNoButtonOverlap(profiles);
            MacroStore.saveProfiles(service, profiles);
            MacroStore.setActiveProfileId(service, imported.get(0).id);
            rebuildTriggerWindows();
            refreshPopupInPlace();
            Toast.makeText(service, "นำเข้าโปรไฟล์สำเร็จ " + imported.size() + " ตัว", Toast.LENGTH_LONG).show();
        } catch (Exception ex) {
            Toast.makeText(service, "คลิปบอร์ดไม่มีโค้ด ROG1 / JSON", Toast.LENGTH_LONG).show();
        }
    }

    private void resetAllDefaultsInOverlay() {
        hardStopAndFlush();
        pendingNewTargetId = null;
        TriggerProfile p = editingProfile();
        p.ensureTargetsValid();
        float fx = p.targets.get(0).x;
        float fy = p.targets.get(0).y;
        List<TriggerProfile> restored = TriggerProfile.createDefaultProfiles(p.triggerX, p.triggerY, fx, fy, p.sizeDp);
        for (TriggerProfile existing : profiles) {
            if (!"prof_1590".equals(existing.id) && !"prof_qs31".equals(existing.id)) {
                restored.add(existing);
            }
        }
        profiles = restored;
        MacroStore.ensureNoButtonOverlap(profiles);
        MacroStore.saveProfiles(service, profiles);
        String keepId = ("prof_qs31".equals(p.id) || "prof_1590".equals(p.id)) ? p.id : profiles.get(0).id;
        MacroStore.setActiveProfileId(service, keepId);
        rebuildTriggerWindows();
        refreshPopupInPlace();
        Toast.makeText(service, "คืนค่าเริ่มต้นทั้ง 2 โปรไฟล์แล้ว", Toast.LENGTH_SHORT).show();
    }

    private void openRenameBar(TriggerProfile p) {
        if (cachedTimeline != null) cachedTimeline.dismissInlineEditor();
        renameBarOpen = true;
        popupRenameBar.setVisibility(View.VISIBLE);
        etRenameProfile.setText(p.name);
        setPopupFocusable(true);
        etRenameProfile.post(() -> {
            etRenameProfile.requestFocus();
            etRenameProfile.selectAll();
            InputMethodManager imm = (InputMethodManager) service.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(etRenameProfile, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void commitRename() {
        String txt = etRenameProfile.getText() == null ? "" : etRenameProfile.getText().toString().trim();
        closeRenameBar();
        if (txt.isEmpty()) return;
        TriggerProfile p = editingProfile();
        p.name = txt;
        p.badge = txt.length() > 7 ? txt.substring(0, 7) : txt;
        MacroStore.saveProfiles(service, profiles);
        updateAllTriggerAppearances();
        refreshPopupInPlace();
    }

    private void closeRenameBar() {
        if (!renameBarOpen) return;
        renameBarOpen = false;
        if (popupRenameBar != null) popupRenameBar.setVisibility(View.GONE);
        if (etRenameProfile != null) {
            InputMethodManager imm = (InputMethodManager) service.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(etRenameProfile.getWindowToken(), 0);
            etRenameProfile.clearFocus();
        }
        setPopupFocusable(false);
    }

    private void createQuickProfile() {
        TriggerProfile p = editingProfile();
        int n = profiles.size() + 1;
        TriggerProfile np = new TriggerProfile("prof_" + System.currentTimeMillis(), "โปรไฟล์ #" + n, "ปุ่ม " + n);
        np.enabled = true;
        np.triggerX = p.triggerX;
        np.triggerY = p.triggerY;
        np.sizeDp = p.sizeDp;
        np.color = BUTTON_COLORS[(n - 1) % BUTTON_COLORS.length];
        np.mode = TriggerProfile.MODE_HOLD_REPEAT;
        np.repeatGapMs = 5L;
        np.targets.add(new TargetPoint("p1", "ยิง", TargetPoint.PALETTE[0], p.targets.get(0).x, p.targets.get(0).y));
        np.steps.add(MacroStep.tap("p1", 50));
        np.steps.add(MacroStep.sleep(20));
        profiles.add(np);
        MacroStore.ensureNoButtonOverlap(profiles);
        MacroStore.saveProfiles(service, profiles);
        MacroStore.setActiveProfileId(service, np.id);
        rebuildTriggerWindows();
        refreshPopupInPlace();
    }

    private static String shortMode(int m) {
        if (m == TriggerProfile.MODE_HOLD_REPEAT) return "กดค้าง";
        if (m == TriggerProfile.MODE_TOGGLE_LOOP) return "แตะเริ่ม/หยุด";
        return "ONCE";
    }

    private TextView railToolBtn(String icon, int accent, String tip) {
        TextView tv = new TextView(service);
        tv.setText(icon);
        tv.setContentDescription(tip);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(pillBg(COL_SURFACE, accent));
        return tv;
    }

    private void addEqualRow(LinearLayout row, int hPx, View... views) {
        for (int i = 0; i < views.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, hPx, 1f);
            if (i > 0) lp.leftMargin = dp(4);
            row.addView(views[i], lp);
        }
    }

    private static boolean isTargetUsedInSteps(String targetId, List<MacroStep> steps) {
        if (targetId == null || steps == null) return false;
        for (MacroStep s : steps) {
            if (s.type != MacroStep.Type.SLEEP && targetId.equals(s.targetId)) return true;
        }
        return false;
    }

    private int[] buttonDimsPx(TriggerProfile p) {
        int basePx = dp(clampInt(p.sizeDp, MIN_BTN_DP, MAX_BTN_DP));
        if (p.buttonStyle == TriggerProfile.STYLE_PILL) {
            return new int[]{Math.round(basePx * 1.38f), Math.round(basePx * 0.66f)};
        }
        return new int[]{basePx, basePx};
    }

    private void applyLiveTriggerSize(TriggerProfile p) {
        TriggerBtnHolder h = triggerBtnHolders.get(p.id);
        WindowManager.LayoutParams lp = triggerBtnLps.get(p.id);
        if (h == null || lp == null) return;
        Point sz = service.getScreenSize();
        int[] dims = buttonDimsPx(p);
        lp.width = dims[0];
        lp.height = dims[1];
        lp.x = clampInt(Math.round(p.triggerX * sz.x) - dims[0] / 2, 0, Math.max(0, sz.x - dims[0]));
        lp.y = clampInt(Math.round(p.triggerY * sz.y) - dims[1] / 2, 0, Math.max(0, sz.y - dims[1]));
        safeUpdate(h.root, lp);
        styleProfileBtn(h, p);
    }

    private TextView sectionLabel(String text) {
        TextView tv = new TextView(service);
        tv.setText(text);
        tv.setTextColor(0xFFC4B5FD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, dp(2), 0, dp(4));
        return tv;
    }

    private TextView tabPill(String text) {
        TextView tv = new TextView(service);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(10), dp(3), dp(10), dp(3));
        return tv;
    }

    private Button miniBtn(String text, int bgColor) {
        Button b = new Button(service);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setPadding(dp(7), 0, dp(7), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(7));
        bg.setColor(bgColor);
        b.setBackground(bg);
        return b;
    }

    // =========================================================================
    // 3. SIMULTANEOUS TRIGGER BUTTONS (CUSTOM PNG RINGS) & RETICLES
    // =========================================================================
    private void removeTriggerWindows() {
        for (TriggerBtnHolder h : triggerBtnHolders.values()) {
            GifVfxHelper.stop(h.ivOrbitVfx);
            GifVfxHelper.stop(h.ivBurstVfx);
            safeRemove(h.root);
        }
        triggerBtnHolders.clear();
        triggerBtnLps.clear();
        for (View v : targetPuckViews) safeRemove(v);
        targetPuckViews.clear();
    }

    private void rebuildTriggerWindows() {
        removeTriggerWindows();
        if (!visible || wm == null) return;

        Point sz = service.getScreenSize();
        boolean hideTargets = MacroStore.isHidePucksInPlayMode(service);

        List<TriggerProfile> enabledProfiles = new ArrayList<>();
        if (editMode) {
            // Edit mode shows only the profile currently selected in the dashboard.
            TriggerProfile active = editingProfile();
            active.ensureTargetsValid();
            enabledProfiles.add(active);
        } else {
            for (TriggerProfile prof : profiles) {
                if (prof.enabled) {
                    prof.ensureTargetsValid();
                    enabledProfiles.add(prof);
                }
            }
        }

        boolean multipleButtons = enabledProfiles.size() > 1;

        // Draggable AI Trigger Zone ring:
        // - In editMode: drag onto the in-game fire button (or anywhere as a dedicated AI lock button).
        // - In play mode: 100% touch-passthrough to GeckoView so pressing it fires in-game AND activates AI Aim.
        if (aiAimbot != null && (aiAimbot.enabled || editMode)) {
            int aiPuckPx = dp(aiAimbot.triggerZoneDp * 2);
            int aiFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | (editMode ? 0 : WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            TargetReticleView aiPuck = new TargetReticleView(service);
            aiPuck.configure("AI", 0xFF22D3EE, editMode);
            aiPuck.setAlpha(editMode ? 0.98f : 0.72f);
            WindowManager.LayoutParams alp = baseOverlayParams(aiPuckPx, aiPuckPx, aiFlags);
            alp.x = clampInt(Math.round(aiAimbot.triggerZoneX * sz.x) - aiPuckPx / 2, 0, Math.max(0, sz.x - aiPuckPx));
            alp.y = clampInt(Math.round(aiAimbot.triggerZoneY * sz.y) - aiPuckPx / 2, 0, Math.max(0, sz.y - aiPuckPx));
            if (editMode) {
                attachDrag(aiPuck, alp, aiPuckPx, (cx, cy) -> {
                    Point cur = service.getScreenSize();
                    aiAimbot.setTriggerZone(
                            clamp01((float) cx / Math.max(1, cur.x)),
                            clamp01((float) cy / Math.max(1, cur.y))
                    );
                });
            }
            targetPuckViews.add(aiPuck);
            safeAdd(aiPuck, alp);
        }

        for (final TriggerProfile p : enabledProfiles) {
            if (editMode || !hideTargets) {
                int puckPx = dp(editMode ? 64 : 48);
                int puckFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | (editMode ? 0 : WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);

                for (final TargetPoint tp : p.targets) {
                    boolean isPrimary = !p.targets.isEmpty() && p.targets.get(0).id.equals(tp.id);
                    boolean isPending = tp.id.equals(pendingNewTargetId);
                    if (!isPrimary && !isPending && !isTargetUsedInSteps(tp.id, p.steps)) continue;

                    TargetReticleView puck = new TargetReticleView(service);
                    String lbl = (multipleButtons && editMode) ? (p.badge + ":" + tp.label) : tp.label;
                    puck.configure(lbl, tp.color, editMode);
                    puck.setAlpha(editMode ? 0.98f : 0.78f);

                    WindowManager.LayoutParams plp = baseOverlayParams(puckPx, puckPx, puckFlags);
                    plp.x = clampInt(Math.round(tp.x * sz.x) - puckPx / 2, 0, Math.max(0, sz.x - puckPx));
                    plp.y = clampInt(Math.round(tp.y * sz.y) - puckPx / 2, 0, Math.max(0, sz.y - puckPx));

                    if (editMode) {
                        attachDrag(puck, plp, puckPx, (cx, cy) -> {
                            Point cur = service.getScreenSize();
                            tp.x = clamp01((float) cx / Math.max(1, cur.x));
                            tp.y = clamp01((float) cy / Math.max(1, cur.y));
                            p.ensureTargetsValid();
                        });
                    }
                    targetPuckViews.add(puck);
                    safeAdd(puck, plp);
                }
            }

            int[] dims = buttonDimsPx(p);
            int btnW = dims[0];
            int btnH = dims[1];
            FrameLayout btnWrap = new FrameLayout(service);

            ImageView ivBg = new ImageView(service);
            ivBg.setScaleType(ImageView.ScaleType.FIT_XY);
            btnWrap.addView(ivBg, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            ImageView ivOrbit = new ImageView(service);
            ivOrbit.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ivOrbit.setVisibility(View.GONE);
            btnWrap.addView(ivOrbit, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            ImageView ivBurst = new ImageView(service);
            ivBurst.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ivBurst.setVisibility(View.GONE);
            btnWrap.addView(ivBurst, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            TextView tvLbl = new TextView(service);
            tvLbl.setTextColor(Color.WHITE);
            tvLbl.setTypeface(Typeface.DEFAULT_BOLD);
            tvLbl.setGravity(Gravity.CENTER);
            tvLbl.setShadowLayer(dp(3), 0f, dp(1), 0xDD000000);
            btnWrap.addView(tvLbl, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            TriggerBtnHolder holder = new TriggerBtnHolder(btnWrap, ivBg, ivOrbit, ivBurst, tvLbl);

            int btnFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_SPLIT_TOUCH;
            WindowManager.LayoutParams blp = baseOverlayParams(btnW, btnH, btnFlags);
            blp.x = clampInt(Math.round(p.triggerX * sz.x) - btnW / 2, 0, Math.max(0, sz.x - btnW));
            blp.y = clampInt(Math.round(p.triggerY * sz.y) - btnH / 2, 0, Math.max(0, sz.y - btnH));

            if (editMode) {
                attachDrag(btnWrap, blp, btnW, btnH, (cx, cy) -> {
                    Point cur = service.getScreenSize();
                    p.triggerX = clamp01((float) cx / Math.max(1, cur.x));
                    p.triggerY = clamp01((float) cy / Math.max(1, cur.y));
                });
            } else {
                attachPlayTouch(btnWrap, p);
            }

            triggerBtnHolders.put(p.id, holder);
            triggerBtnLps.put(p.id, blp);
            styleProfileBtn(holder, p);
            safeAdd(btnWrap, blp);
        }
    }

    private void attachPlayTouch(View btn, TriggerProfile p) {
        final boolean[] startOnRelease = new boolean[1];
        final boolean[] holding = new boolean[1];
        final boolean[] bridgeHoldActive = new boolean[1];
        final boolean[] aimStarted = new boolean[1];
        final float[] downRaw = new float[2];
        final int[] vLoc = new int[2];
        final int[] activePid = new int[] { MotionEvent.INVALID_POINTER_ID };
        final int[] touchToken = new int[1];

        btn.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) {
                startOnRelease[0] = false;
                activePid[0] = MotionEvent.INVALID_POINTER_ID;
                if (bridgeHoldActive[0]) {
                    bridgeHoldActive[0] = false;
                    aimStarted[0] = false;
                    if (touchBridge != null) touchBridge.flushAll();
                    setVisualActive((String) null);
                }
                if (holding[0]) {
                    holding[0] = false;
                    executor.onTriggerUp(p);
                }
                touchToken[0]++;
                if (executor.isRunning(p.id)) hardStopAndFlush();
            }
        });
        btn.setOnTouchListener((v, event) -> {
            boolean useBridge = (touchBridge != null && touchBridge.isConnected());
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    touchToken[0]++;
                    startOnRelease[0] = false;
                    aimStarted[0] = false;
                    activePid[0] = event.getPointerId(0);
                    v.getLocationOnScreen(vLoc);
                    downRaw[0] = vLoc[0] + event.getX(0) * v.getScaleX();
                    downRaw[1] = vLoc[1] + event.getY(0) * v.getScaleY();
                    btn.animate().scaleX(0.92f).scaleY(0.92f).setDuration(55).start();

                    if (useBridge) {
                        if (!MacroStore.isMasterGateOn(service) || editMode) return true;
                        executor.stopAll();
                        if (p.mode == TriggerProfile.MODE_TOGGLE_LOOP && p.id.equals(activeRunningProfileId)) {
                            bridgeHoldActive[0] = false;
                            touchBridge.stopHold();
                            setVisualActive((String) null);
                            return true;
                        }
                        // Begin Aim-Drag immediately on ACTION_DOWN anchored at (0.51, 0.50) right next
                        // to center crosshair: clear of C4/Use/MoveZone in both left & right-stick layouts,
                        // passes lookSide="right"/"both", never clicks HUD buttons, and bypasses fireDrag=off.
                        aimStarted[0] = true;
                        touchBridge.aimDown(0.51f, 0.50f, service.getDisplayRotation());
                    if (aiAimbot != null) aiAimbot.setTriggerHeld(true);
                        bridgeHoldActive[0] = (p.mode == TriggerProfile.MODE_HOLD_REPEAT);
                        touchBridge.startMacroProfile(p, service.getDisplayRotation(), true);
                        setVisualActive(p.id);
                        return true;
                    }

                    if (p.mode == TriggerProfile.MODE_HOLD_REPEAT) {
                        // Fallback Accessibility mode (Android cancels physical touch on injected gesture)
                        holding[0] = false;
                        if (executor.consumeInterruptedPress(p.id)) {
                            executor.stopAll();
                            return true;
                        }
                        if (executor.isRunning(p.id)) {
                            executor.stopAll();
                            return true;
                        }
                        if (MacroStore.isMasterGateOn(service) && !editMode) {
                            executor.stopAll();
                            Point size = service.getScreenSize();
                            executor.onTriggerDown(p, size.x, size.y, true, TriggerProfile.MODE_HOLD_REPEAT);
                            holding[0] = true;
                        }
                        return true;
                    }
                    if (executor.isRunning(p.id) || executor.consumeInterruptedPress(p.id)) {
                        executor.stopAll();
                    } else if (MacroStore.isMasterGateOn(service)) {
                        executor.stopAll();
                        startOnRelease[0] = true;
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (useBridge && !editMode && aimStarted[0]) {
                        int pi = (activePid[0] != MotionEvent.INVALID_POINTER_ID)
                                ? event.findPointerIndex(activePid[0]) : 0;
                        if (pi < 0) return true;
                        v.getLocationOnScreen(vLoc);
                        float rx = vLoc[0] + event.getX(pi) * v.getScaleX();
                        float ry = vLoc[1] + event.getY(pi) * v.getScaleY();
                        Point sz = service.getScreenSize();
                        float nx = clamp01(0.51f + (rx - downRaw[0]) / Math.max(1f, (float) sz.x));
                        float ny = clamp01(0.50f + (ry - downRaw[1]) / Math.max(1f, (float) sz.y));
                        touchBridge.aimMove(nx, ny, service.getDisplayRotation());
                    }
                    return true;
                case MotionEvent.ACTION_POINTER_UP:
                    if (event.getPointerId(event.getActionIndex()) != activePid[0]) {
                        return true;
                    }
                    // Fall through to release when the primary trigger finger lifts.
                case MotionEvent.ACTION_UP:
                    activePid[0] = MotionEvent.INVALID_POINTER_ID;
                    btn.animate().scaleX(1f).scaleY(1f).setDuration(70).start();
                    if (useBridge) {
                        if (aimStarted[0]) {
                            aimStarted[0] = false;
                            touchBridge.aimUp();
                    if (aiAimbot != null) aiAimbot.setTriggerHeld(false);
                        }
                        if (bridgeHoldActive[0]) {
                            bridgeHoldActive[0] = false;
                            touchBridge.stopHold();
                            setVisualActive((String) null);
                        } else {
                            touchBridge.notifyTriggerReleased();
                        }
                        return true;
                    }
                    if (p.mode == TriggerProfile.MODE_HOLD_REPEAT) {
                        if (holding[0]) {
                            holding[0] = false;
                            executor.onTriggerUp(p);
                        }
                        return true;
                    }
                    if (startOnRelease[0]) {
                        startOnRelease[0] = false;
                        final int token = touchToken[0];
                        v.post(() -> {
                            if (token != touchToken[0] || !visible || editMode || !v.isAttachedToWindow()) return;
                            Point size = service.getScreenSize();
                            int mode = p.mode == TriggerProfile.MODE_ONCE
                                    ? TriggerProfile.MODE_ONCE : TriggerProfile.MODE_TOGGLE_LOOP;
                            executor.onTriggerDown(p, size.x, size.y, MacroStore.isMasterGateOn(service), mode);
                        });
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    activePid[0] = MotionEvent.INVALID_POINTER_ID;
                    startOnRelease[0] = false;
                    if (aimStarted[0]) {
                        aimStarted[0] = false;
                        if (touchBridge != null) touchBridge.aimUp();
                if (aiAimbot != null) aiAimbot.setTriggerHeld(false);
                    }
                    if (bridgeHoldActive[0]) {
                        bridgeHoldActive[0] = false;
                        if (touchBridge != null) touchBridge.stopHold();
                        setVisualActive((String) null);
                        btn.animate().scaleX(1f).scaleY(1f).setDuration(70).start();
                        return true;
                    }
                    if (p.mode == TriggerProfile.MODE_HOLD_REPEAT && holding[0]) {
                        holding[0] = false;
                    }
                    touchToken[0]++;
                    btn.animate().scaleX(1f).scaleY(1f).setDuration(70).start();
                    return true;
                default:
                    return true;
            }
        });
    }

    public void updateTriggerAppearance() {
        updateAllTriggerAppearances();
        refreshBarState();
    }

    private void updateAllTriggerAppearances() {
        for (TriggerProfile p : profiles) {
            TriggerBtnHolder h = triggerBtnHolders.get(p.id);
            if (h != null) styleProfileBtn(h, p);
        }
    }

    private void styleProfileBtn(TriggerBtnHolder h, TriggerProfile p) {
        h.root.setAlpha(OpacitySlider.clamp(p.alpha));
        float textSp = Math.max(9.5f, Math.min(15.5f, p.sizeDp * 0.155f));
        boolean isRunning = p.id.equals(activeRunningProfileId);
        boolean vfxOn = MacroStore.isVfxEnabled(service);
        float dens = service.getResources().getDisplayMetrics().density;

        if (editMode) {
            h.tvLabel.setText("ย้าย\n" + p.badge);
            h.tvLabel.setTextColor(0xFFFEF08A);
            h.tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, Math.max(9f, textSp * 0.85f));
            if (p.buttonStyle == TriggerProfile.STYLE_ROG_RING) {
                h.ivBg.setImageResource(R.drawable.btn_trigger_edit);
            } else {
                h.ivBg.setImageDrawable(new TriggerShapeDrawable(p.buttonStyle, p.color, false, true, dens));
            }
            GifVfxHelper.stop(h.ivOrbitVfx);
            GifVfxHelper.stop(h.ivBurstVfx);
            h.ivOrbitVfx.setVisibility(View.GONE);
            h.ivBurstVfx.setVisibility(View.GONE);
        } else if (isRunning) {
            h.tvLabel.setText("หยุด");
            h.tvLabel.setTextColor(Color.WHITE);
            h.tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
            if (p.buttonStyle == TriggerProfile.STYLE_ROG_RING) {
                h.ivBg.setImageResource(R.drawable.btn_trigger_active);
            } else {
                h.ivBg.setImageDrawable(new TriggerShapeDrawable(p.buttonStyle, p.color, true, false, dens));
            }
            if (vfxOn) {
                h.ivOrbitVfx.setVisibility(View.VISIBLE);
                h.ivBurstVfx.setVisibility(View.VISIBLE);
                if (h.ivOrbitVfx.getDrawable() == null) {
                    GifVfxHelper.bindAssetGif(service, h.ivOrbitVfx, "vfx_orbit.gif", true);
                } else {
                    GifVfxHelper.start(h.ivOrbitVfx);
                }
                if (h.ivBurstVfx.getDrawable() == null) {
                    GifVfxHelper.bindAssetGif(service, h.ivBurstVfx, "vfx_burst.gif", true);
                } else {
                    GifVfxHelper.start(h.ivBurstVfx);
                }
            } else {
                GifVfxHelper.stop(h.ivOrbitVfx);
                GifVfxHelper.stop(h.ivBurstVfx);
                h.ivOrbitVfx.setVisibility(View.GONE);
                h.ivBurstVfx.setVisibility(View.GONE);
            }
        } else {
            boolean br = MacroAccessibilityService.isRunning();
            h.tvLabel.setText(p.badge + (p.mode == TriggerProfile.MODE_ONCE ? "\n1 ครั้ง"
                    : (p.mode == TriggerProfile.MODE_HOLD_REPEAT ? "\nกดค้าง" : "\nเริ่มวน")));
            h.tvLabel.setTextColor(br ? Color.WHITE : 0xFF94A3B8);
            h.tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, br ? textSp : 11f);
            if (p.buttonStyle == TriggerProfile.STYLE_ROG_RING) {
                h.ivBg.setImageResource(R.drawable.btn_trigger_idle);
            } else {
                h.ivBg.setImageDrawable(new TriggerShapeDrawable(p.buttonStyle, br ? p.color : 0xFF64748B, false, false, dens));
            }
            GifVfxHelper.stop(h.ivOrbitVfx);
            GifVfxHelper.stop(h.ivBurstVfx);
            h.ivOrbitVfx.setVisibility(View.GONE);
            h.ivBurstVfx.setVisibility(View.GONE);
        }
    }

    private interface OnCenterMoved {
        void onMoved(int centerX, int centerY);
    }

    private void attachDrag(View view, WindowManager.LayoutParams lp, int sizePx, OnCenterMoved cb) {
        attachDrag(view, lp, sizePx, sizePx, cb);
    }

    private void attachDrag(View view, WindowManager.LayoutParams lp, int wPx, int hPx, OnCenterMoved cb) {
        final int[] downRaw = new int[2];
        final int[] startPos = new int[2];
        view.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downRaw[0] = (int) e.getRawX();
                    downRaw[1] = (int) e.getRawY();
                    startPos[0] = lp.x;
                    startPos[1] = lp.y;
                    v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(60).start();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    Point cur = service.getScreenSize();
                    lp.x = clampInt(startPos[0] + ((int) e.getRawX() - downRaw[0]), 0, Math.max(0, cur.x - wPx));
                    lp.y = clampInt(startPos[1] + ((int) e.getRawY() - downRaw[1]), 0, Math.max(0, cur.y - hPx));
                    safeUpdate(view, lp);
                    cb.onMoved(lp.x + wPx / 2, lp.y + hPx / 2);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(70).start();
                    MacroStore.saveProfiles(service, profiles);
                    return true;
            }
            return false;
        });
    }

    private static float clamp01(float v) {
        return Math.max(0.02f, Math.min(0.98f, v));
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private void buildAiAimTab() {
        if (studioRightPane == null) return;
        LinearLayout card = new LinearLayout(service);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(pillBg(COL_SURFACE, COL_BORDER));

        TextView title = new TextView(service);
        title.setText("AI AIMBOT (YOLOv11n · Clean External)");
        title.setTextColor(0xFFFDE68A);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(title);

        if (aiAimbot == null) {
            TextView na = new TextView(service);
            na.setText("ยังไม่พร้อมใช้งานบนอุปกรณ์นี้");
            na.setTextColor(0xFF94A3B8);
            na.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            card.addView(na);
            studioRightPane.addView(card);
            return;
        }

        TextView tvStatus = new TextView(service);
        tvStatus.setText("สถานะ: " + aiAimbot.getLastStatus() + (aiAimbot.getLastFps() > 0 ? (" · " + aiAimbot.getLastFps() + " FPS") : ""));
        tvStatus.setTextColor(aiAimbot.isModelReady() ? 0xFF4ADE80 : 0xFFCBD5E1);
        tvStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = dp(4);
        stLp.bottomMargin = dp(8);
        card.addView(tvStatus, stLp);

        aiAimbot.setStatusListener((st, ready, fps) -> {
            tvStatus.setText("สถานะ: " + st + (fps > 0 ? (" · " + fps + " FPS") : ""));
            tvStatus.setTextColor(ready ? 0xFF4ADE80 : 0xFFCBD5E1);
        });

        // Row 1: Enable Toggle + Trigger-Gated Toggle
        LinearLayout row1 = new LinearLayout(service);
        row1.setOrientation(LinearLayout.HORIZONTAL);

        TextView btnEnable = tabPill(aiAimbot.enabled ? "AI AIM: เปิดอยู่" : "AI AIM: ปิด");
        btnEnable.setTextColor(Color.WHITE);
        btnEnable.setBackground(pillBg(aiAimbot.enabled ? 0xFF16A34A : 0xFF334155, aiAimbot.enabled ? 0xFF4ADE80 : COL_BORDER));
        btnEnable.setOnClickListener(v -> {
            aiAimbot.enabled = !aiAimbot.enabled;
            aiAimbot.savePrefs();
            refreshPopupInPlace();
        });
        row1.addView(btnEnable, new LinearLayout.LayoutParams(0, dp(32), 1f));

        TextView btnGate = tabPill(aiAimbot.triggerGated ? "โหมด: เฉพาะตอนกดยิง" : "โหมด: ทำงานตลอด");
        btnGate.setTextColor(Color.WHITE);
        btnGate.setBackground(pillBg(aiAimbot.triggerGated ? 0xFF4F46E5 : 0xFFB45309, COL_BORDER));
        btnGate.setOnClickListener(v -> {
            aiAimbot.triggerGated = !aiAimbot.triggerGated;
            aiAimbot.savePrefs();
            refreshPopupInPlace();
        });
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(0, dp(32), 1f);
        gLp.leftMargin = dp(6);
        row1.addView(btnGate, gLp);
        card.addView(row1);

        // Row 2: Target Head / Body + Download Model
        LinearLayout row2 = new LinearLayout(service);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = dp(8);

        int boneIdx = Math.max(0, Math.min(AiAimbotEngine.BONE_LABELS_TH.length - 1, aiAimbot.targetClass));
        TextView btnTarget = tabPill("เป้า: " + AiAimbotEngine.BONE_LABELS_TH[boneIdx]);
        btnTarget.setTextColor(Color.WHITE);
        btnTarget.setBackground(pillBg(boneIdx == 10 ? 0xFF0D9488 : 0xFF7C3AED, COL_VIOLET));
        btnTarget.setOnClickListener(v -> {
            aiAimbot.targetClass = (aiAimbot.targetClass + 1) % AiAimbotEngine.BONE_LABELS_TH.length;
            aiAimbot.savePrefs();
            refreshPopupInPlace();
        });
        row2.addView(btnTarget, new LinearLayout.LayoutParams(0, dp(32), 1f));

        TextView btnDl = tabPill("โหลดโมเดล AI");
        btnDl.setTextColor(Color.WHITE);
        btnDl.setBackground(pillBg(0xFF0284C7, 0xFF38BDF8));
        btnDl.setOnClickListener(v -> aiAimbot.downloadModelAsync(
                "https://pb-license-server.l41nzxgen1c3.workers.dev/api/v1/ai-model",
                LicenseGate.savedKey(service)
        ));
        LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(0, dp(32), 1f);
        dlLp.leftMargin = dp(6);
        row2.addView(btnDl, dlLp);
        card.addView(row2, r2Lp);

        // PBStealth-style 10-Bone Block/Allow Grid (green = allow, red = block in Auto mode)
        TextView tvBoneHdr = new TextView(service);
        tvBoneHdr.setText("จุดล็อก / ห้ามล็อก (แตะเพื่อสลับ เขียว=ล็อก แดง=ห้ามล็อก):");
        tvBoneHdr.setTextColor(0xFF94A3B8);
        tvBoneHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        LinearLayout.LayoutParams bhLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bhLp.topMargin = dp(8);
        card.addView(tvBoneHdr, bhLp);

        for (int row = 0; row < 2; row++) {
            LinearLayout bRow = new LinearLayout(service);
            bRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            brLp.topMargin = dp(4);
            for (int col = 0; col < 5; col++) {
                final int bIdx = row * 5 + col;
                boolean blocked = (aiAimbot.blockedBonesMask & (1 << bIdx)) != 0;
                TextView chip = tabPill(AiAimbotEngine.BONE_LABELS_TH[bIdx]);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
                chip.setTextColor(Color.WHITE);
                chip.setBackground(pillBg(blocked ? 0xFF991B1B : 0xFF065F46, blocked ? 0xFFF87171 : 0xFF34D399));
                chip.setOnClickListener(v -> {
                    aiAimbot.blockedBonesMask ^= (1 << bIdx);
                    aiAimbot.savePrefs();
                    refreshPopupInPlace();
                });
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, dp(26), 1f);
                if (col > 0) cLp.leftMargin = dp(3);
                bRow.addView(chip, cLp);
            }
            card.addView(bRow, brLp);
        }

        // Row 3: Skip Ally + Debug Overlay Toggle
        LinearLayout row3 = new LinearLayout(service);
        row3.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams saLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(30));
        saLp.topMargin = dp(8);

        TextView btnSkipAlly = tabPill(aiAimbot.skipAlly ? "กันล็อกเพื่อน: เปิด" : "กันล็อกเพื่อน: ปิด");
        btnSkipAlly.setTextColor(Color.WHITE);
        btnSkipAlly.setBackground(pillBg(aiAimbot.skipAlly ? 0xFF0F766E : 0xFF334155, aiAimbot.skipAlly ? 0xFF2DD4BF : COL_BORDER));
        btnSkipAlly.setOnClickListener(v -> {
            aiAimbot.skipAlly = !aiAimbot.skipAlly;
            aiAimbot.savePrefs();
            refreshPopupInPlace();
        });
        row3.addView(btnSkipAlly, new LinearLayout.LayoutParams(0, dp(30), 1f));

        TextView btnDebug = tabPill(aiAimbot.showDebugOverlay ? "แสดงกรอบ AI: เปิด" : "แสดงกรอบ AI: ปิด");
        btnDebug.setTextColor(Color.WHITE);
        btnDebug.setBackground(pillBg(aiAimbot.showDebugOverlay ? 0xFF9333EA : 0xFF334155, aiAimbot.showDebugOverlay ? 0xFFC084FC : COL_BORDER));
        btnDebug.setOnClickListener(v -> {
            aiAimbot.showDebugOverlay = !aiAimbot.showDebugOverlay;
            aiAimbot.savePrefs();
            refreshPopupInPlace();
        });
        LinearLayout.LayoutParams dbLp = new LinearLayout.LayoutParams(0, dp(30), 1f);
        dbLp.leftMargin = dp(6);
        row3.addView(btnDebug, dbLp);
        card.addView(row3, saLp);

        // Sliders: FOV & Smooth
        TextView tvFov = new TextView(service);
        tvFov.setText("ขนาดกรอบจับเป้า (FOV): " + aiAimbot.fovPx + " px");
        tvFov.setTextColor(0xFFCBD5E1);
        tvFov.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        LinearLayout.LayoutParams slLblLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slLblLp.topMargin = dp(10);
        card.addView(tvFov, slLblLp);

        android.widget.SeekBar sbFov = new android.widget.SeekBar(service);
        sbFov.setMax(420); // 60..480
        sbFov.setProgress(Math.max(0, Math.min(420, aiAimbot.fovPx - 60)));
        sbFov.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean u) {
                aiAimbot.fovPx = 60 + p;
                tvFov.setText("ขนาดกรอบจับเป้า (FOV): " + aiAimbot.fovPx + " px");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) { aiAimbot.savePrefs(); }
        });
        card.addView(sbFov);

        TextView tvSmooth = new TextView(service);
        tvSmooth.setText("ความแรงการดึงเป้า (Smooth): " + Math.round(aiAimbot.smooth * 100f) + "%");
        tvSmooth.setTextColor(0xFFCBD5E1);
        tvSmooth.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        card.addView(tvSmooth, slLblLp);

        android.widget.SeekBar sbSmooth = new android.widget.SeekBar(service);
        sbSmooth.setMax(75); // 15..90
        sbSmooth.setProgress(Math.max(0, Math.min(75, Math.round(aiAimbot.smooth * 100f) - 15)));
        sbSmooth.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean u) {
                aiAimbot.smooth = (15 + p) / 100f;
                tvSmooth.setText("ความแรงการดึงเป้า (Smooth): " + (15 + p) + "%");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) { aiAimbot.savePrefs(); }
        });
        card.addView(sbSmooth);

        studioRightPane.addView(card);
    }

    private void safeAdd(View v, WindowManager.LayoutParams lp) {
        try {
            wm.addView(v, lp);
        } catch (Exception ignored) {
        }
    }

    private void safeUpdate(View v, WindowManager.LayoutParams lp) {
        try {
            if (v != null && v.isAttachedToWindow()) wm.updateViewLayout(v, lp);
        } catch (Exception ignored) {
        }
    }

    private void safeRemove(View v) {
        try {
            if (v != null) wm.removeViewImmediate(v);
        } catch (Exception ignored) {
        }
    }
}

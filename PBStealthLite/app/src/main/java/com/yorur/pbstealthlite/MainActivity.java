package com.yorur.pbstealthlite;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import org.json.JSONObject;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ChoicePrompt;
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebExtensionController;

import java.util.LinkedHashMap;
import java.util.Map;

/** PBStealthLite GeckoView host with PBStealthIOS-style dashboard, floating buttons, native ESP overlay. */
public final class MainActivity extends Activity {
    private static final String START_URL = "https://shootingpoint.xyz/";
    private static final String TAG = "PBStealthLite";
    private static final String[] EDIT_KEYS = {"fire", "scope", "norecoil", "trig"};
    private static final String[] EDIT_LABELS = {"FIRE", "Q-SCOPE", "NORECOIL", "TRIG"};

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Bridge bridge = new Bridge();
    private GeckoRuntime runtime;
    private GeckoView geckoView;
    private GeckoSession session;
    private FrameLayout root;
    private EspOverlayView overlay;
    private PanelView panel;
    private View scrim;
    private LinearLayout editBar;
    private TextView guardBadge;
    private SeekBar editSizeBar, editAlphaBar;
    private TextView editSizeLbl, editAlphaLbl;
    private final Map<String, FloatingControlView> fabs = new LinkedHashMap<>();
    private final Map<String, TextView> editChips = new LinkedHashMap<>();
    private boolean floatFireHeld, floatScopeHeld, floatNoRecoilHeld, floatTrigHeld;
    private boolean gameFireHeld = false;
    private boolean scopeActiveSent = false;
    private boolean editMode = false;
    private String editSel = "fire";
    private boolean syncingEditBar = false;
    private String guardCode = "checking";
    private long fwdDownTime = 0L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try { getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); } catch (Throwable ignored) {}

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        geckoView = new GeckoView(this);
        geckoView.setBackgroundColor(Color.BLACK);
        root.addView(geckoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = new EspOverlayView(this);
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildGuardBadge();
        buildFloatButtons();
        buildPanel();
        buildEditBar();
        buildGear();
        setContentView(root);
        applyImmersive();

        bridge.addListener(new Bridge.Listener() {
            @Override public void onBridgeMessage(String type, JSONObject msg) { handleBridge(type, msg); }
            @Override public void onBridgeConnected() {
                Log.i(TAG, "bridge connected");
                sendAllConfigs();
            }
            @Override public void onBridgeDisconnected() { Log.i(TAG, "bridge disconnected"); }
        });

        root.post(() -> {
            applyPanelStyle();
            refreshFloatButtons();
        });

        try {
            runtime = ensureRuntime();
            installExtensionThenStart();
        } catch (Throwable t) {
            Log.e(TAG, "startup failed", t);
            createSession();
        }
    }

    private boolean isEn() { return "en".equals(Prefs.string(this, "lang", "th")); }
    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable round(int color, float radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) g.setStroke(Math.max(1, dp(0.8f)), strokeColor);
        return g;
    }

    /* ------------------------------------------------------------ UI build */

    private void buildGuardBadge() {
        guardBadge = new TextView(this);
        guardBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        guardBadge.setTypeface(null, 1);
        guardBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
        guardBadge.setBackground(round(0xAA0A0E14, 8, 0));
        guardBadge.setVisibility(Prefs.bool(this, "showGuard", true) ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        lp.setMargins(dp(10), dp(8), 0, 0);
        root.addView(guardBadge, lp);
        refreshGuardBadge();
    }

    private void buildFloatButtons() {
        addFab("fire", "FIRE", 0xFFFF9F2B);
        addFab("scope", "Q-SCOPE", 0xFF39C8E8);
        addFab("norecoil", "NORECOIL", 0xFFB388FF);
        addFab("trig", "TRIG", 0xFFFF5D6C);
    }

    private void addFab(String key, String label, int color) {
        FloatingControlView b = new FloatingControlView(this, key, label, color);
        b.setListener(new FloatingControlView.Listener() {
            @Override public void onHold(String k, boolean down) { onFabHold(k, down); }
            @Override public void onForward(String k, String phase, float rawX, float rawY) {
                forwardFabTouch(k, phase, rawX, rawY);
            }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(62), dp(62));
        lp.leftMargin = dp(4);
        lp.topMargin = dp(4);
        root.addView(b, lp);
        fabs.put(key, b);
    }

    private void buildPanel() {
        scrim = new View(this);
        scrim.setBackgroundColor(Color.TRANSPARENT);
        scrim.setClickable(true);
        scrim.setOnClickListener(v -> hidePanel());
        scrim.setVisibility(View.GONE);
        root.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        panel = new PanelView(this, new PanelView.Host() {
            @Override public void onSettingsChanged() { applySettings(); }
            @Override public void onGuardToggle() { refreshGuardBadge(); }
            @Override public void onCleanAll() { confirmCleanAll(); }
            @Override public void onExitGame() { exitGame(); }
            @Override public void onFloatUpdate() { refreshFloatButtons(); }
            @Override public void onStartEditButtons() { enterEditMode(); }
            @Override public void onPanelStyleChanged() { applyPanelStyle(); }
            @Override public void onClose() { hidePanel(); }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(310), dp(310));
        panel.setLayoutParams(lp);
        panel.setVisibility(View.GONE);
        root.addView(panel);
        panel.setGuardStatus(guardText());
    }

    private void buildEditBar() {
        editBar = new LinearLayout(this);
        editBar.setOrientation(LinearLayout.VERTICAL);
        editBar.setBackground(round(0xEB1C1C20, 12, 0xFF0A84FF));
        editBar.setPadding(dp(8), dp(6), dp(8), dp(6));
        editBar.setVisibility(View.GONE);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < EDIT_KEYS.length; i++) {
            final String key = EDIT_KEYS[i];
            TextView chip = new TextView(this);
            chip.setText(EDIT_LABELS[i]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            chip.setTypeface(null, 1);
            chip.setPadding(dp(6), dp(3), dp(6), dp(3));
            chip.setOnClickListener(v -> { editSel = key; refreshEditBar(); });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.setMargins(0, 0, dp(3), 0);
            top.addView(chip, clp);
            editChips.put(key, chip);
        }
        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView done = new TextView(this);
        done.setText(isEn() ? "DONE ✓" : "เสร็จสิ้น ✓");
        done.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        done.setTypeface(null, 1);
        done.setTextColor(Color.BLACK);
        done.setPadding(dp(8), dp(3), dp(8), dp(3));
        done.setBackground(round(0xFF30D158, 6, 0));
        done.setOnClickListener(v -> exitEditMode());
        top.addView(done);
        editBar.addView(top);

        LinearLayout sRow = new LinearLayout(this);
        sRow.setOrientation(LinearLayout.HORIZONTAL);
        sRow.setGravity(Gravity.CENTER_VERTICAL);
        editSizeLbl = new TextView(this);
        editSizeLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        editSizeLbl.setTypeface(null, 1);
        editSizeLbl.setTextColor(0xFF0A84FF);
        editSizeLbl.setMinWidth(dp(96));
        sRow.addView(editSizeLbl);
        editSizeBar = new SeekBar(this);
        editSizeBar.setMax(60);
        editSizeBar.setProgressTintList(ColorStateList.valueOf(0xFF0A84FF));
        editSizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncingEditBar) return;
                int v = 40 + progress;
                Prefs.putInt(MainActivity.this, "float_" + editSel + "_size", v);
                editSizeLbl.setText(sizeText(v));
                refreshFloatButtons();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        sRow.addView(editSizeBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        editBar.addView(sRow);

        LinearLayout aRow = new LinearLayout(this);
        aRow.setOrientation(LinearLayout.HORIZONTAL);
        aRow.setGravity(Gravity.CENTER_VERTICAL);
        editAlphaLbl = new TextView(this);
        editAlphaLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        editAlphaLbl.setTypeface(null, 1);
        editAlphaLbl.setTextColor(0xFF0A84FF);
        editAlphaLbl.setMinWidth(dp(96));
        aRow.addView(editAlphaLbl);
        editAlphaBar = new SeekBar(this);
        editAlphaBar.setMax(80);
        editAlphaBar.setProgressTintList(ColorStateList.valueOf(0xFF0A84FF));
        editAlphaBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncingEditBar) return;
                int v = 20 + progress;
                Prefs.putInt(MainActivity.this, "float_" + editSel + "_alpha", v);
                editAlphaLbl.setText(alphaText(v));
                refreshFloatButtons();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        aRow.addView(editAlphaBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        editBar.addView(aRow);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(275), ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(8);
        root.addView(editBar, lp);
    }

    private String sizeText(int v) { return isEn() ? "Size " + v + "pt" : "ขนาด " + v + "pt"; }
    private String alphaText(int v) { return isEn() ? "Opacity " + v + "%" : "ความใส " + v + "%"; }

    private void refreshEditBar() {
        if (editBar == null) return;
        for (Map.Entry<String, TextView> e : editChips.entrySet()) {
            boolean on = e.getKey().equals(editSel);
            TextView chip = e.getValue();
            chip.setBackground(round(on ? 0xFF0A84FF : 0x1AFFFFFF, 6, 0));
            chip.setTextColor(on ? Color.WHITE : 0xFFB4B4BC);
        }
        int size = clamp(Prefs.integer(this, "float_" + editSel + "_size", 62), 40, 100);
        int alpha = clamp(Prefs.integer(this, "float_" + editSel + "_alpha", 92), 20, 100);
        syncingEditBar = true;
        if (editSizeBar != null) editSizeBar.setProgress(size - 40);
        if (editAlphaBar != null) editAlphaBar.setProgress(alpha - 20);
        syncingEditBar = false;
        if (editSizeLbl != null) editSizeLbl.setText(sizeText(size));
        if (editAlphaLbl != null) editAlphaLbl.setText(alphaText(alpha));
    }

    private void buildGear() {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(round(0xEB242428, 18, 0x2EFFFFFF));
        pill.setPadding(dp(9), dp(7), dp(13), dp(7));

        TextView logo = new TextView(this);
        logo.setText("PB");
        logo.setTextColor(Color.WHITE);
        logo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f);
        logo.setTypeface(null, 1);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(round(0xFF0A84FF, 11, 0));
        pill.addView(logo, new LinearLayout.LayoutParams(dp(22), dp(22)));

        TextView lbl = new TextView(this);
        lbl.setText(isEn() ? "MENU" : "เมนู");
        lbl.setTextColor(0xFFF5F5F7);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        lbl.setTypeface(null, 1);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.setMargins(dp(7), 0, dp(7), 0);
        pill.addView(lbl, llp);

        View dot = new View(this);
        dot.setBackground(round(0xFF0A84FF, 4, 0));
        pill.addView(dot, new LinearLayout.LayoutParams(dp(8), dp(8)));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        lp.setMargins(0, dp(8), dp(12), 0);
        root.addView(pill, lp);

        final float[] st = new float[6];
        pill.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    st[0] = e.getRawX(); st[1] = e.getRawY();
                    st[2] = v.getTranslationX(); st[3] = v.getTranslationY();
                    st[4] = 0f;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - st[0], dy = e.getRawY() - st[1];
                    if (st[4] == 0f && Math.hypot(dx, dy) > dp(6)) st[4] = 1f;
                    if (st[4] != 0f) {
                        float minTx = -v.getLeft();
                        float maxTx = root.getWidth() - v.getRight();
                        float minTy = -v.getTop();
                        float maxTy = root.getHeight() - v.getBottom();
                        float tx = st[2] + dx, ty = st[3] + dy;
                        if (maxTx >= minTx) tx = Math.max(minTx, Math.min(maxTx, tx));
                        if (maxTy >= minTy) ty = Math.max(minTy, Math.min(maxTy, ty));
                        v.setTranslationX(tx);
                        v.setTranslationY(ty);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (st[4] == 0f) togglePanel();
                    return true;
            }
            return false;
        });
    }

    private void applySettings() {
        if (overlay != null) overlay.reloadPrefs();
        refreshGuardBadge();
        refreshFloatButtons();
        sendAllConfigs();
    }

    private void applyPanelStyle() {
        if (panel != null && root != null && root.getWidth() > 0) panel.applyPanelStyle();
    }

    private void hidePanel() {
        if (panel != null) panel.setVisibility(View.GONE);
        if (scrim != null) scrim.setVisibility(View.GONE);
    }

    private void togglePanel() {
        if (editMode) { exitEditMode(); return; }
        if (panel == null) return;
        boolean show = panel.getVisibility() != View.VISIBLE;
        if (show) {
            applyPanelStyle();
            panel.setVisibility(View.VISIBLE);
            if (scrim != null) scrim.setVisibility(View.VISIBLE);
        } else {
            hidePanel();
        }
    }

    private void enterEditMode() {
        editMode = true;
        editSel = "fire";
        hidePanel();
        if (editBar != null) editBar.setVisibility(View.VISIBLE);
        refreshEditBar();
        refreshFloatButtons();
    }

    private void exitEditMode() {
        editMode = false;
        if (editBar != null) editBar.setVisibility(View.GONE);
        refreshFloatButtons();
        if (panel != null) {
            applyPanelStyle();
            panel.setVisibility(View.VISIBLE);
            if (scrim != null) scrim.setVisibility(View.VISIBLE);
        }
    }

    private void refreshFloatButtons() {
        if (root == null) return;
        int rw = root.getWidth() > 0 ? root.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int rh = root.getHeight() > 0 ? root.getHeight() : getResources().getDisplayMetrics().heightPixels;
        float[] fracs = {0.56f, 0.40f, 0.24f, 0.72f};
        boolean passthrough = Prefs.bool(this, "allowScrollWhileAssist", true);
        for (int i = 0; i < EDIT_KEYS.length; i++) {
            String key = EDIT_KEYS[i];
            FloatingControlView b = fabs.get(key);
            if (b == null) continue;
            boolean show;
            if ("fire".equals(key)) show = Prefs.bool(this, "fireSwapOn", true);
            else if ("scope".equals(key)) show = Prefs.bool(this, "scopeOn", true);
            else if ("norecoil".equals(key)) show = Prefs.bool(this, "nrPulseOn", true);
            else show = Prefs.bool(this, "triggerOn", true);
            b.setVisibility(show ? View.VISIBLE : View.GONE);
            int size = dp(clamp(Prefs.integer(this, "float_" + key + "_size", 62), 40, 100));
            int alpha = clamp(Prefs.integer(this, "float_" + key + "_alpha", 92), 20, 100);
            b.setAlpha(alpha / 100f);
            b.setEditMode(editMode);
            b.setScrollPassthrough(passthrough);
            int px = Prefs.integer(this, "float_" + key + "_x", -1);
            int py = Prefs.integer(this, "float_" + key + "_y", -1);
            int x = px >= 0 ? px : rw - size - dp(20);
            int y = py >= 0 ? py : Math.round(rh * fracs[i]);
            int pad = dp(4);
            x = Math.max(pad, Math.min(Math.max(pad, rw - size - pad), x));
            y = Math.max(pad, Math.min(Math.max(pad, rh - size - pad), y));
            ViewGroup.LayoutParams raw = b.getLayoutParams();
            FrameLayout.LayoutParams lp = (raw instanceof FrameLayout.LayoutParams)
                    ? (FrameLayout.LayoutParams) raw : new FrameLayout.LayoutParams(size, size);
            lp.width = size;
            lp.height = size;
            lp.leftMargin = x;
            lp.topMargin = y;
            b.setLayoutParams(lp);
        }
    }

    private void onFabHold(String key, boolean down) {
        switch (key) {
            case "fire": floatFireHeld = down; break;
            case "scope": floatScopeHeld = down; break;
            case "norecoil": floatNoRecoilHeld = down; break;
            case "trig": floatTrigHeld = down; break;
        }
        sendAllConfigs();
    }

    private void forwardFabTouch(String key, String phase, float rawX, float rawY) {
        if (geckoView == null) return;
        try {
            int[] loc = new int[2];
            geckoView.getLocationOnScreen(loc);
            float x = rawX - loc[0], y = rawY - loc[1];
            long now = SystemClock.uptimeMillis();
            int action;
            if ("start".equals(phase)) { fwdDownTime = now; action = MotionEvent.ACTION_DOWN; }
            else if ("end".equals(phase)) action = MotionEvent.ACTION_UP;
            else if ("cancel".equals(phase)) action = MotionEvent.ACTION_CANCEL;
            else action = MotionEvent.ACTION_MOVE;
            MotionEvent ev = MotionEvent.obtain(fwdDownTime, now, action, x, y, 0);
            try { ev.setSource(InputDevice.SOURCE_TOUCHSCREEN); } catch (Throwable ignored) {}
            geckoView.dispatchTouchEvent(ev);
            ev.recycle();
        } catch (Throwable ignored) {}
    }

    /* ------------------------------------------------------------ guard/status */

    private String guardText() {
        if ("guard_patched".equals(guardCode)) {
            return isEn() ? "Shield: Active" : "Shield: ป้องกันพร้อมใช้งาน";
        }
        if ("checking".equals(guardCode)) {
            return isEn() ? "Shield: checking..." : "Shield: กำลังตรวจสอบ...";
        }
        return "Shield: " + guardCode;
    }

    private void refreshGuardBadge() {
        if (guardBadge == null) return;
        boolean show = Prefs.bool(this, "showGuard", true);
        guardBadge.setVisibility(show ? View.VISIBLE : View.GONE);
        String text = guardText();
        guardBadge.setText(text);
        guardBadge.setTextColor("guard_patched".equals(guardCode) ? 0xFF78F096 : 0xFFAAD2E6);
        if (panel != null) panel.setGuardStatus(text);
    }

    /* ------------------------------------------------------------ config messages */

    private String geckoBone(String raw) {
        if (raw == null) return "head";
        switch (raw) {
            case "0": return "head";
            case "3": return "neck";
            case "4": return "chest";
            case "2": return "pelvis";
            case "7": case "10": return "hand";
            case "13": case "16": return "foot";
            default: return "head";
        }
    }

    private String geckoBlock() {
        String[][] map = {
                {"0", "head"}, {"3", "neck"}, {"4", "chest"}, {"1", "chest"}, {"2", "pelvis"},
                {"5", "upperarm"}, {"8", "upperarm"}, {"6", "forearm"}, {"9", "forearm"},
                {"7", "hand"}, {"10", "hand"}, {"11", "thigh"}, {"14", "thigh"},
                {"12", "shin"}, {"15", "shin"}, {"13", "foot"}, {"16", "foot"}
        };
        java.util.Set<String> ex = Prefs.strings(this, "aimExclude");
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        for (String[] m : map) if (ex.contains(m[0])) seen.add(m[1]);
        StringBuilder sb = new StringBuilder();
        for (String s : seen) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        return sb.toString();
    }

    private void sendAllConfigs() {
        try {
            JSONObject poll = new JSONObject();
            poll.put("type", "poll_config");
            poll.put("enabled", true);
            poll.put("esp", Prefs.bool(this, "espOn", true));
            poll.put("bones", true);
            poll.put("maxDist", 0);
            bridge.send(poll);

            JSONObject fps = new JSONObject();
            fps.put("type", "fps_config");
            fps.put("unlock", Prefs.bool(this, "unlockFps", true));
            bridge.send(fps);

            bridge.send(buildAimConfig());
            bridge.send(buildCtrlConfig());
        } catch (Throwable ignored) {}
    }

    private JSONObject buildAimConfig() throws Exception {
        boolean aimOn = Prefs.bool(this, "aimOn", false);
        String aimHold = Prefs.string(this, "aimHold", "hold");
        boolean aimActive = aimOn && ("always".equals(aimHold) || floatFireHeld || gameFireHeld);
        String aimMode = Prefs.string(this, "aimMode", "auto");
        JSONObject aim = new JSONObject();
        aim.put("type", "aim_config");
        aim.put("enabled", aimOn);
        aim.put("active", aimActive);
        aim.put("smooth", clamp(Prefs.integer(this, "aimSmooth", 35), 1, 100));
        aim.put("fovDegMode", Prefs.bool(this, "aimFovDegMode", false));
        aim.put("fovDeg", clamp(Prefs.integer(this, "aimFovDeg", 18), 1, 180));
        aim.put("fovPx", clamp(Prefs.integer(this, "aimFovPx", 140), 10, 800));
        aim.put("bone", "auto".equals(aimMode) ? "auto" : geckoBone(Prefs.string(this, "aimBone", "0")));
        aim.put("block", geckoBlock());
        aim.put("visibleOnly", Prefs.bool(this, "aimVisibleOnly", true));
        aim.put("predictMs", clamp(Prefs.integer(this, "aimPredictMs", 30), 0, 250));
        aim.put("track", clamp(Prefs.integer(this, "aimTrack", 100), 0, 150));
        aim.put("hideLock", false);
        return aim;
    }

    private JSONObject buildCtrlConfig() throws Exception {
        boolean aimOn = Prefs.bool(this, "aimOn", false);
        String aimHold = Prefs.string(this, "aimHold", "hold");
        boolean aimFireOn = aimOn && "hold".equals(aimHold);
        boolean fr = Prefs.bool(this, "fastReloadOn", false);
        boolean fs = Prefs.bool(this, "fastSwapOn", false);
        boolean nr = Prefs.bool(this, "noRecoilOn", false);
        boolean ns = Prefs.bool(this, "noSpreadOn", false);
        boolean fireEnabled = Prefs.bool(this, "fireSwapOn", true);
        boolean scopeEnabled = Prefs.bool(this, "scopeOn", true);
        boolean nrEnabled = Prefs.bool(this, "nrPulseOn", true);
        boolean trigEnabled = Prefs.bool(this, "triggerOn", true);
        boolean fireActive = fireEnabled && floatFireHeld;
        boolean scopeActive = scopeEnabled && floatScopeHeld;
        boolean nrActive = nrEnabled && floatNoRecoilHeld;
        boolean scopeOff = scopeActiveSent && !scopeActive;
        scopeActiveSent = scopeActive;
        JSONObject ctrl = new JSONObject();
        ctrl.put("type", "ctrl_config");
        ctrl.put("enabled", true);
        ctrl.put("fireOn", fireActive);
        ctrl.put("fireOnce", false);
        ctrl.put("fireSwap", fireEnabled);
        ctrl.put("fireGun", Prefs.string(this, "fireGun", "primary"));
        ctrl.put("fireGunDelayMs", clamp(Prefs.integer(this, "fireGunDelayMs", 100), -2000, 2000));
        ctrl.put("scopeOn", scopeActive);
        ctrl.put("scopeOnce", false);
        ctrl.put("scopeOff", scopeOff);
        ctrl.put("triggerOn", trigEnabled && floatTrigHeld);
        ctrl.put("trigger", trigEnabled);
        ctrl.put("noRecoilOn", nrActive);
        ctrl.put("noRecoilOnce", false);
        ctrl.put("nrMs1", clamp(Prefs.integer(this, "noRecoilMs1", 1), 1, 500));
        ctrl.put("nrMs2", clamp(Prefs.integer(this, "noRecoilMs2", 5), 1, 500));
        ctrl.put("nrMs3", clamp(Prefs.integer(this, "noRecoilMs3", 90), 1, 2000));
        ctrl.put("turboOn", fr || fs || nr || ns);
        ctrl.put("aimFireOn", aimFireOn);
        ctrl.put("turboReload", fr);
        ctrl.put("turboSwitch", fs);
        ctrl.put("noRecoil", nr);
        ctrl.put("noSpread", ns);
        ctrl.put("reloadPct", clamp(Prefs.integer(this, "fastReloadLevel", 40), 0, 90));
        ctrl.put("swapPct", clamp(Prefs.integer(this, "fastSwapLevel", 60), 0, 90));
        ctrl.put("recoilPct", clamp(Prefs.integer(this, "noRecoilLevel", 100), 0, 100));
        ctrl.put("spreadPct", clamp(Prefs.integer(this, "noSpreadLevel", 100), 0, 100));
        ctrl.put("block", geckoBlock());
        return ctrl;
    }

    private void handleBridge(String type, JSONObject msg) {
        try {
            if ("frame".equals(type)) {
                JSONObject data = msg.optJSONObject("data");
                if (overlay != null && data != null) overlay.setFrame(data);
            } else if ("status".equals(type)) {
                String code = msg.optString("code", "");
                Log.i(TAG, "status " + code);
                if ("guard_patched".equals(code)) {
                    guardCode = "guard_patched";
                    refreshGuardBadge();
                    sendAllConfigs();
                } else if ("guard_unverified".equals(code) || "guard_pattern_missing".equals(code)
                        || "webrequest_unavailable".equals(code) || "filter_unavailable".equals(code)
                        || "filter_error".equals(code)) {
                    guardCode = code;
                    refreshGuardBadge();
                } else if ("page_ready".equals(code)) {
                    floatFireHeld = floatScopeHeld = floatNoRecoilHeld = floatTrigHeld = false;
                    gameFireHeld = false;
                    scopeActiveSent = false;
                    sendAllConfigs();
                }
            } else if ("ctrl".equals(type)) {
                if (msg.has("gameFire")) {
                    boolean gf = msg.optBoolean("gameFire", false);
                    if (gf != gameFireHeld) {
                        gameFireHeld = gf;
                        if (Prefs.bool(this, "aimOn", false) && "hold".equals(Prefs.string(this, "aimHold", "hold"))) {
                            sendAllConfigs();
                        }
                    }
                }
            } else if ("ac_state".equals(type)) {
                Log.i(TAG, "ac_state " + msg.toString());
            }
        } catch (Throwable ignored) {}
    }

    /* ------------------------------------------------------------ clean / exit */

    private void confirmCleanAll() {
        new AlertDialog.Builder(this)
                .setTitle(isEn() ? "Clean game data" : "ล้างข้อมูลเกม")
                .setMessage(isEn() ? "Clear site data for shootingpoint.xyz and reload?"
                        : "ล้างคุกกี้/ข้อมูลเว็บของ shootingpoint.xyz แล้วโหลดใหม่?")
                .setPositiveButton(isEn() ? "Clean" : "ล้าง", (d, w) -> cleanAllAndReload())
                .setNegativeButton(isEn() ? "Cancel" : "ยกเลิก", null)
                .show();
    }

    private void cleanAllAndReload() {
        hidePanel();
        if (overlay != null) overlay.clearFrame();
        guardCode = "checking";
        refreshGuardBadge();
        floatFireHeld = floatScopeHeld = floatNoRecoilHeld = floatTrigHeld = false;
        gameFireHeld = false;
        scopeActiveSent = false;
        try {
            if (runtime != null && session != null) {
                final StorageController sc = runtime.getStorageController();
                final long flags = StorageController.ClearFlags.COOKIES
                        | StorageController.ClearFlags.DOM_STORAGES
                        | StorageController.ClearFlags.AUTH_SESSIONS;
                final GeckoSession s = session;
                GeckoResult<Void> wipe = sc != null ? sc.clearDataFromBaseDomain("shootingpoint.xyz", flags) : null;
                if (wipe != null) {
                    wipe.accept(v -> mainHandler.post(() -> { try { if (s == session) s.loadUri(START_URL); } catch (Throwable ignored) {} }),
                            e -> mainHandler.post(() -> { try { if (s == session) s.loadUri(START_URL); } catch (Throwable ignored) {} }));
                    mainHandler.postDelayed(() -> { try { if (s == session) s.loadUri(START_URL); } catch (Throwable ignored) {} }, 3500);
                    return;
                }
                s.loadUri(START_URL);
            }
        } catch (Throwable ignored) {
            try { if (session != null) session.loadUri(START_URL); } catch (Throwable ignored2) {}
        }
    }

    private void exitGame() {
        finishAffinity();
    }

    /* ------------------------------------------------------------ Gecko host */

    private static boolean isX86Abi() {
        try {
            for (String abi : Build.SUPPORTED_ABIS) {
                if (abi != null && abi.contains("x86")) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private GeckoRuntime ensureRuntime() {
        if (runtime != null) return runtime;
        GeckoRuntimeSettings.Builder builder = new GeckoRuntimeSettings.Builder()
                .remoteDebuggingEnabled(false)
                .consoleOutput(false)
                .aboutConfigEnabled(false)
                .javaScriptEnabled(true)
                .inputAutoZoomEnabled(false)
                .doubleTapZoomingEnabled(false)
                .glMsaaLevel(0);
        try {
            StringBuilder yaml = new StringBuilder("prefs:\n");
            yaml.append("  device.sensors.enabled: true\n");
            yaml.append("  device.sensors.motion.enabled: true\n");
            yaml.append("  device.sensors.orientation.enabled: true\n");
            if (isX86Abi()) {
                yaml.append("  gfx.webrender.software: true\n");
                yaml.append("  gfx.webrender.software.dmabuf-fallback: true\n");
            }
            java.io.File cfg = new java.io.File(getFilesDir(), "geckoview-runtime-prefs.yaml");
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(cfg)) {
                fos.write(yaml.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            builder.configFilePath(cfg.getAbsolutePath());
        } catch (Throwable ignored) {}
        GeckoRuntimeSettings settings = builder.build();
        return GeckoRuntime.create(getApplicationContext(), settings);
    }

    private void createSession() {
        GeckoSessionSettings ss = new GeckoSessionSettings();
        ss.setUseTrackingProtection(false);
        ss.setSuspendMediaWhenInactive(false);
        ss.setAllowJavascript(true);
        ss.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
        ss.setViewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE);
        ss.setDisplayMode(GeckoSessionSettings.DISPLAY_MODE_MINIMAL_UI);

        GeckoSession s = new GeckoSession(ss);
        installPromptDelegate(s);
        s.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onFullScreen(GeckoSession session, boolean fullScreen) { applyImmersive(); }
        });
        s.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession session, LoadRequest request) { return null; }
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession current, String uri) {
                if (uri != null) {
                    mainHandler.post(() -> { try { if (session != null) session.loadUri(uri); } catch (Throwable ignored) {} });
                }
                return GeckoResult.fromValue(null);
            }
        });
        session = s;
        session.open(runtime);
        geckoView.setSession(session);
        try {
            session.setActive(true);
            geckoView.requestFocus();
        } catch (Throwable ignored) {}
        wipeSiteDataThenLoad();
    }

    private void installExtensionThenStart() {
        try {
            final WebExtensionController wec = runtime.getWebExtensionController();
            if (wec == null) { createSession(); return; }
            try {
                wec.setPromptDelegate(new WebExtensionController.PromptDelegate() {
                    @Override public GeckoResult<WebExtension.PermissionPromptResponse> onInstallPromptRequest(
                            WebExtension ext, String[] permissions, String[] hostPermissions, String[] origins) {
                        return GeckoResult.fromValue(new WebExtension.PermissionPromptResponse(true, true, true));
                    }
                    @Override public GeckoResult<AllowOrDeny> onUpdatePrompt(
                            WebExtension ext, String[] permissions, String[] hostPermissions, String[] origins) {
                        return GeckoResult.fromValue(AllowOrDeny.ALLOW);
                    }
                    @Override public GeckoResult<AllowOrDeny> onOptionalPrompt(
                            WebExtension ext, String[] permissions, String[] hostPermissions, String[] origins) {
                        return GeckoResult.fromValue(AllowOrDeny.ALLOW);
                    }
                });
            } catch (Throwable ignored) {}
            GeckoResult<WebExtension> res = wec.installBuiltIn("resource://android/assets/pbgecko_ext/");
            if (res == null) { createSession(); return; }
            res.accept(we -> {
                try { we.setMessageDelegate(bridge, "pbgecko"); } catch (Throwable t) { Log.w(TAG, "setMessageDelegate", t); }
                Log.i(TAG, "extension installed " + (we != null ? we.id : "?"));
                mainHandler.post(this::createSession);
            }, err -> {
                Log.w(TAG, "extension install failed", err);
                mainHandler.post(this::createSession);
            });
        } catch (Throwable t) {
            Log.w(TAG, "installBuiltIn exception", t);
            createSession();
        }
    }

    private void wipeSiteDataThenLoad() {
        boolean started = false;
        try {
            final StorageController sc = runtime.getStorageController();
            final long flags = StorageController.ClearFlags.COOKIES
                    | StorageController.ClearFlags.DOM_STORAGES
                    | StorageController.ClearFlags.AUTH_SESSIONS;
            GeckoResult<Void> wipe = sc.clearDataFromBaseDomain("shootingpoint.xyz", flags);
            if (wipe != null && session != null) {
                final GeckoSession s = session;
                wipe.accept(v -> mainHandler.post(() -> { try { if (s == session) s.loadUri(START_URL); } catch (Throwable ignored) {} }),
                        e -> mainHandler.post(() -> { try { if (s == session) s.loadUri(START_URL); } catch (Throwable ignored) {} }));
                mainHandler.postDelayed(() -> { try { if (session == s) s.loadUri(START_URL); } catch (Throwable ignored) {} }, 3500);
                started = true;
            }
        } catch (Throwable t) { Log.w(TAG, "site wipe failed", t); }
        if (!started && session != null) session.loadUri(START_URL);
    }

    private void installPromptDelegate(GeckoSession s) {
        if (s == null) return;
        s.setPromptDelegate(new GeckoSession.PromptDelegate() {
            @Override public GeckoResult<PromptResponse> onChoicePrompt(GeckoSession session, ChoicePrompt prompt) {
                return showChoicePrompt(prompt);
            }
        });
    }

    private GeckoResult<PromptResponse> showChoicePrompt(final ChoicePrompt prompt) {
        final GeckoResult<PromptResponse> result = new GeckoResult<>();
        try {
            final java.util.List<ChoicePrompt.Choice> flat = new java.util.ArrayList<>();
            if (prompt.choices != null) {
                for (ChoicePrompt.Choice c : prompt.choices) {
                    if (c == null) continue;
                    if (c.items != null && c.items.length > 0) {
                        for (ChoicePrompt.Choice sub : c.items) {
                            if (sub != null && !sub.disabled) flat.add(sub);
                        }
                    } else if (!c.disabled) {
                        flat.add(c);
                    }
                }
            }
            if (flat.isEmpty()) {
                result.complete(prompt.dismiss());
                return result;
            }
            final ChoicePrompt.Choice[] choices = flat.toArray(new ChoicePrompt.Choice[0]);
            final CharSequence[] labels = new CharSequence[choices.length];
            int checked = -1;
            for (int i = 0; i < choices.length; i++) {
                labels[i] = choices[i].label != null ? choices[i].label : "";
                if (choices[i].selected && checked < 0) checked = i;
            }
            AlertDialog.Builder b = new AlertDialog.Builder(this);
            if (prompt.title != null && !prompt.title.isEmpty()) b.setTitle(prompt.title);
            if (prompt.type == ChoicePrompt.Type.MULTIPLE) {
                final boolean[] picked = new boolean[choices.length];
                for (int i = 0; i < choices.length; i++) picked[i] = choices[i].selected;
                b.setMultiChoiceItems(labels, picked, null);
                b.setPositiveButton("OK", (d, w) -> {
                    java.util.List<String> ids = new java.util.ArrayList<>();
                    for (int i = 0; i < choices.length; i++) if (picked[i]) ids.add(choices[i].id);
                    result.complete(prompt.confirm(ids.toArray(new String[0])));
                });
                b.setNegativeButton("Cancel", (d, w) -> result.complete(prompt.dismiss()));
            } else {
                b.setSingleChoiceItems(labels, checked, (d, which) -> {
                    result.complete(prompt.confirm(choices[which]));
                    d.dismiss();
                });
                b.setNegativeButton("Cancel", (d, w) -> result.complete(prompt.dismiss()));
            }
            AlertDialog dlg = b.create();
            dlg.setOnCancelListener(d -> {
                if (!prompt.isComplete()) result.complete(prompt.dismiss());
            });
            dlg.show();
        } catch (Throwable t) {
            Log.w(TAG, "choice prompt failed", t);
            try { if (!prompt.isComplete()) result.complete(prompt.dismiss()); } catch (Throwable ignored) {}
        }
        return result;
    }

    private void applyImmersive() {
        try {
            if (isX86Abi()) {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                return;
            }
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController controller = getWindow().getInsetsController();
                if (controller != null) {
                    controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
        } catch (Throwable ignored) {}
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    @Override protected void onResume() {
        super.onResume();
        applyImmersive();
        if (session != null) {
            try { session.setActive(true); } catch (Throwable ignored) {}
        }
    }

    @Override protected void onPause() {
        if (session != null) {
            try { session.setActive(false); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (editMode) exitEditMode();
                else if (panel != null && panel.getVisibility() == View.VISIBLE) hidePanel();
                else finish();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override protected void onDestroy() {
        try {
            if (geckoView != null) {
                GeckoSession released = geckoView.releaseSession();
                if (released != null) released.close();
            }
        } catch (Throwable ignored) {}
        try { if (session != null && session.isOpen()) session.close(); } catch (Throwable ignored) {}
        session = null;
        geckoView = null;
        super.onDestroy();
    }
}

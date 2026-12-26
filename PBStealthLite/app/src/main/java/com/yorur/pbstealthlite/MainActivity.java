package com.yorur.pbstealthlite;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.widget.EditText;
import java.util.function.IntConsumer;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebExtensionController;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;

import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ChoicePrompt;
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;

/** Minimal plain GeckoView browser for https://shootingpoint.xyz/ — no guard, no patch, no extras. */
public final class MainActivity extends Activity {
    private static final String START_URL = "https://shootingpoint.xyz/";
    private static final String TAG = "PBStealthLite";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Bridge bridge = new Bridge();
    private GeckoRuntime runtime;
    private GeckoView geckoView;
    private GeckoSession session;
    private EspOverlayView overlay;
    private TextView statusBtn;
    private TextView menuBtn;
    private boolean espOn = true;
    private boolean aimOn = false;
    private boolean espBox = true, espBones = true, espHp = true, espName = true, espAlly = true;
    private int espMaxDist = 0;
    private int aimSmooth = 35, aimFovDeg = 8, aimFovPx = 220, aimPredictMs = 30, aimTrack = 100;
    private boolean aimVisibleOnly = true, aimDegMode = true;
    private String aimBone = "auto";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } catch (Throwable ignored) {}

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        geckoView = new GeckoView(this);
        geckoView.setBackgroundColor(Color.BLACK);
        root.addView(geckoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay = new EspOverlayView(this);
        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildHud(root);
        setContentView(root);
        applyImmersive();
        bridge.addListener(new Bridge.Listener() {
            @Override public void onBridgeMessage(String type, JSONObject msg) {
                handleBridge(type, msg);
            }
            @Override public void onBridgeConnected() {
                Log.i(TAG, "bridge connected");
                sendAllConfigs();
            }
            @Override public void onBridgeDisconnected() { Log.i(TAG, "bridge disconnected"); }
        });

        try {
            runtime = ensureRuntime();
            installExtensionThenStart();
        } catch (Throwable t) {
            Log.e(TAG, "startup failed", t);
            createSession();
        }
    }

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
            @Override
            public void onFullScreen(GeckoSession session, boolean fullScreen) {
                applyImmersive();
            }
        });
        s.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession session, LoadRequest request) {
                return null;
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession current, String uri) {
                if (uri != null) {
                    mainHandler.post(() -> {
                        try {
                            if (session != null) session.loadUri(uri);
                        } catch (Throwable ignored) {}
                    });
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
        clearAllBrowserDataThenLoad(false);
    }

    /** Clears ALL GeckoView browser data (ClearFlags.ALL) then reloads the game. */
    private void clearAllBrowserDataThenLoad(boolean blankFirst) {
        final GeckoSession s = session;
        if (s == null || runtime == null) return;
        Runnable doWipe = () -> {
            boolean started = false;
            try {
                final StorageController sc = runtime.getStorageController();
                final long flags = StorageController.ClearFlags.ALL;
                GeckoResult<Void> wipe = sc.clearData(flags);
                Log.i(TAG, "browser_data_clear_requested all flags=" + flags + " blankFirst=" + blankFirst);
                if (wipe != null && session == s) {
                    final java.util.concurrent.atomic.AtomicBoolean settled = new java.util.concurrent.atomic.AtomicBoolean(false);
                    wipe.accept(v -> {
                        if (!settled.compareAndSet(false, true)) return;
                        Log.i(TAG, "browser_data_cleared");
                        mainHandler.post(() -> { try { if (session == s) s.loadUri(START_URL); } catch (Throwable ignored) {} });
                    }, e -> {
                        if (!settled.compareAndSet(false, true)) return;
                        Log.w(TAG, "browser_data_clear_failed", e);
                        mainHandler.post(() -> { try { if (session == s) s.loadUri(START_URL); } catch (Throwable ignored) {} });
                    });
                    mainHandler.postDelayed(() -> {
                        if (!settled.compareAndSet(false, true)) return;
                        Log.w(TAG, "browser_data_clear_timeout");
                        if (session == s) { try { s.loadUri(START_URL); } catch (Throwable ignored) {} }
                    }, 3500);
                    started = true;
                }
            } catch (Throwable t) { Log.w(TAG, "browser_data_clear_failed", t); }
            if (!started && session == s) {
                try { s.loadUri(START_URL); } catch (Throwable ignored) {}
            }
        };
        if (blankFirst) {
            // Stop page JS writing pbweb_bid/pbweb.mac after the wipe starts.
            try { s.stop(); s.loadUri("about:blank"); } catch (Throwable ignored) {}
            mainHandler.postDelayed(doWipe, 350);
        } else {
            doWipe.run();
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView mkBtn(String label, Runnable click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(12f);
        tv.setSingleLine(true);
        tv.setMinWidth(dp(96));
        tv.setPadding(dp(12), dp(6), dp(12), dp(6));
        tv.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xB0000000);
        bg.setCornerRadius(18);
        bg.setStroke(2, 0x66FFFFFF);
        tv.setBackground(bg);
        tv.setOnClickListener(v -> { try { click.run(); } catch (Throwable ignored) {} });
        return tv;
    }

    private void buildHud(FrameLayout root) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        lp.setMargins(0, 24, 24, 0);
        statusBtn = mkBtn("Shield: checking", () -> {});
        statusBtn.setMinWidth(dp(150));
        statusBtn.setGravity(Gravity.CENTER);
        menuBtn = mkBtn("MENU", () -> showMainMenu());
        menuBtn.setMinWidth(dp(150));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.setMargins(0, 8, 0, 0);
        bar.addView(statusBtn);
        bar.addView(menuBtn, bp);
        root.addView(bar, lp);
        updateButtons();
    }

    private void updateButtons() {
        if (menuBtn != null) menuBtn.setText("MENU · ESP " + (espOn ? "ON" : "OFF") + " / AIM " + (aimOn ? "ON" : "OFF"));
        if (overlay != null) {
            overlay.setOptions(espBox, espBones, espHp, espName, espAlly, espMaxDist);
            overlay.setEnabled(espOn);
        }
    }

    private void sendAllConfigs() {
        try {
            if (overlay != null) {
                overlay.setEnabled(espOn);
                overlay.setOptions(espBox, espBones, espHp, espName, espAlly, espMaxDist);
            }
            JSONObject poll = new JSONObject();
            poll.put("type", "poll_config");
            poll.put("enabled", true);
            poll.put("esp", espOn);
            poll.put("bones", espBones);
            poll.put("maxDist", espMaxDist);
            bridge.send(poll);
            JSONObject aim = new JSONObject();
            aim.put("type", "aim_config");
            aim.put("enabled", aimOn);
            aim.put("active", aimOn);
            aim.put("smooth", aimSmooth);
            aim.put("fovDegMode", aimDegMode);
            aim.put("fovDeg", aimFovDeg);
            aim.put("fovPx", aimFovPx);
            aim.put("bone", aimBone);
            aim.put("visibleOnly", aimVisibleOnly);
            aim.put("predictMs", aimPredictMs);
            aim.put("track", aimTrack);
            aim.put("block", "");
            bridge.send(aim);
        } catch (Throwable ignored) {}
        updateButtons();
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
                    if (statusBtn != null) statusBtn.setText("Shield: ACTIVE");
                    sendAllConfigs();
                } else if ("guard_unverified".equals(code) || "guard_pattern_missing".equals(code)
                        || "webrequest_unavailable".equals(code) || "filter_unavailable".equals(code)) {
                    if (statusBtn != null) statusBtn.setText("Shield: " + code);
                } else if ("page_ready".equals(code)) {
                    sendAllConfigs();
                }
            } else if ("ac_state".equals(type)) {
                Log.i(TAG, "ac_state " + msg.toString());
            }
        } catch (Throwable ignored) {}
    }

    private static String onOff(boolean v) { return v ? "ON" : "OFF"; }

    private void showMainMenu() {
        CharSequence[] items = {
                "ESP  · " + onOff(espOn) + "  ›",
                "AIM  · " + onOff(aimOn) + "  ›",
                "Clear ALL browser data",
                "Reset ESP / AIM defaults"
        };
        new AlertDialog.Builder(this).setTitle("PBStealthLite — Features").setItems(items, (d, which) -> {
            if (which == 0) showEspMenu();
            else if (which == 1) showAimMenu();
            else if (which == 2) {
                Toast.makeText(this, "Clearing ALL browser data...", Toast.LENGTH_SHORT).show();
                clearAllBrowserDataThenLoad(true);
            } else {
                espOn = true; aimOn = false;
                espBox = true; espBones = true; espHp = true; espName = true; espAlly = true; espMaxDist = 0;
                aimSmooth = 35; aimFovDeg = 8; aimFovPx = 220; aimPredictMs = 30; aimTrack = 100;
                aimVisibleOnly = true; aimDegMode = true; aimBone = "auto";
                sendAllConfigs();
                showMainMenu();
            }
        }).setNegativeButton("Close", null).show();
    }

    private void showEspMenu() {
        CharSequence[] items = {
                "ESP: " + onOff(espOn),
                "Box: " + onOff(espBox),
                "Skeleton: " + onOff(espBones),
                "HP Bar: " + onOff(espHp),
                "Name + Distance: " + onOff(espName),
                "Show Allies: " + onOff(espAlly),
                "Max Distance: " + (espMaxDist <= 0 ? "No limit" : espMaxDist + " m"),
                "‹ Back"
        };
        new AlertDialog.Builder(this).setTitle("ESP Settings").setItems(items, (d, which) -> {
            switch (which) {
                case 0: espOn = !espOn; sendAllConfigs(); showEspMenu(); break;
                case 1: espBox = !espBox; sendAllConfigs(); showEspMenu(); break;
                case 2: espBones = !espBones; sendAllConfigs(); showEspMenu(); break;
                case 3: espHp = !espHp; sendAllConfigs(); showEspMenu(); break;
                case 4: espName = !espName; sendAllConfigs(); showEspMenu(); break;
                case 5: espAlly = !espAlly; sendAllConfigs(); showEspMenu(); break;
                case 6: promptNumber("Max Distance (m, 0 = no limit)", espMaxDist, 0, 500, v -> { espMaxDist = v; sendAllConfigs(); showEspMenu(); }); break;
                default: showMainMenu(); break;
            }
        }).setNegativeButton("Close", null).show();
    }

    private void showAimMenu() {
        final String[] bones = {"auto", "head", "neck", "chest", "pelvis"};
        CharSequence[] items = {
                "AIM: " + onOff(aimOn),
                "Smooth: " + aimSmooth,
                "FOV Mode: " + (aimDegMode ? "degrees" : "pixels"),
                "FOV: " + (aimDegMode ? aimFovDeg + " deg" : aimFovPx + " px"),
                "Target Bone: " + aimBone,
                "Visible Only: " + onOff(aimVisibleOnly),
                "Predict: " + aimPredictMs + " ms",
                "Track: " + aimTrack + " %",
                "‹ Back"
        };
        new AlertDialog.Builder(this).setTitle("AIM Settings").setItems(items, (d, which) -> {
            switch (which) {
                case 0: aimOn = !aimOn; sendAllConfigs(); showAimMenu(); break;
                case 1: promptNumber("Smooth (1-100)", aimSmooth, 1, 100, v -> { aimSmooth = v; sendAllConfigs(); showAimMenu(); }); break;
                case 2: aimDegMode = !aimDegMode; sendAllConfigs(); showAimMenu(); break;
                case 3:
                    if (aimDegMode) promptNumber("FOV degrees (1-180)", aimFovDeg, 1, 180, v -> { aimFovDeg = v; sendAllConfigs(); showAimMenu(); });
                    else promptNumber("FOV pixels (10-1400)", aimFovPx, 10, 1400, v -> { aimFovPx = v; sendAllConfigs(); showAimMenu(); });
                    break;
                case 4: {
                    String next = bones[0];
                    for (int i = 0; i < bones.length; i++) if (bones[i].equals(aimBone) && i + 1 < bones.length) next = bones[i + 1];
                    aimBone = next; sendAllConfigs(); showAimMenu();
                    break;
                }
                case 5: aimVisibleOnly = !aimVisibleOnly; sendAllConfigs(); showAimMenu(); break;
                case 6: promptNumber("Predict ms (0-250)", aimPredictMs, 0, 250, v -> { aimPredictMs = v; sendAllConfigs(); showAimMenu(); }); break;
                case 7: promptNumber("Track % (0-150)", aimTrack, 0, 150, v -> { aimTrack = v; sendAllConfigs(); showAimMenu(); }); break;
                default: showMainMenu(); break;
            }
        }).setNegativeButton("Close", null).show();
    }

    private void promptNumber(String title, int current, int min, int max, IntConsumer apply) {
        final EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setText(String.valueOf(current));
        in.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this).setTitle(title).setView(in)
                .setPositiveButton("OK", (d, w) -> {
                    int v = current;
                    try { v = Integer.parseInt(in.getText().toString().trim()); } catch (Throwable ignored) {}
                    if (v < min) v = min;
                    if (v > max) v = max;
                    apply.accept(v);
                })
                .setNegativeButton("Cancel", (d, w) -> { try { showMainMenu(); } catch (Throwable ignored) {} })
                .show();
    }

    private void installPromptDelegate(GeckoSession s) {
        if (s == null) return;
        s.setPromptDelegate(new GeckoSession.PromptDelegate() {
            @Override
            public GeckoResult<PromptResponse> onChoicePrompt(GeckoSession session, ChoicePrompt prompt) {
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
            try {
                if (!prompt.isComplete()) result.complete(prompt.dismiss());
            } catch (Throwable ignored) {}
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

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyImmersive();
        if (session != null) {
            try { session.setActive(true); } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void onPause() {
        if (session != null) {
            try { session.setActive(false); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                finish();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    protected void onDestroy() {
        try {
            if (geckoView != null) {
                GeckoSession released = geckoView.releaseSession();
                if (released != null) released.close();
            }
        } catch (Throwable ignored) {}
        try {
            if (session != null && session.isOpen()) session.close();
        } catch (Throwable ignored) {}
        session = null;
        geckoView = null;
        super.onDestroy();
    }
}

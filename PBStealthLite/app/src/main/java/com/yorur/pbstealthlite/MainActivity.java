package com.yorur.pbstealthlite;

import android.app.Activity;
import android.content.SharedPreferences;
import android.view.inputmethod.InputMethodManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.graphics.drawable.GradientDrawable;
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
import android.os.Process;
import android.util.Log;
import android.view.KeyEvent;
import android.view.Display;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.util.SparseArray;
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
    private SharedPreferences prefs;
    private GeckoRuntime runtime;
    private GeckoView geckoView;
    private GeckoSession session;
    private EspOverlayView overlay;
    private LinearLayout shieldBadge;
    private View statusDot;
    private TextView statusBtn;
    private WebView uiWebView;
    private boolean uiLoaded = false;
    private boolean uiLoading = false;
    private String shieldState = "checking";
    private String uiLang = "th";
    private boolean espOn = true;
    private boolean aimOn = false;
    private boolean espBox = true, espBones = true, espHp = true, espName = true, espAlly = true;
    private int espMaxDist = 0;
    private int espTextSize = 12;
    private int espColorEnemy = 0xFFFF453A, espColorAlly = 0xFF64D2FF, espColorSkel = 0xFFFFFFFF;
    private int aimSmooth = 35, aimFovDeg = 8, aimFovPx = 220, aimPredictMs = 30, aimTrack = 100;
    private boolean aimVisibleOnly = true, aimDegMode = true;
    private String aimBone = "auto";
    private String aimBlock = "";
    private String aimHold = "always";
    private boolean showFov = true;
    private int colorFov = 0xFFFFFFFF;
    private boolean fovRgb = false;
    private boolean crosshairOn = true;
    private String crosshairStyle = "cross";
    private int crosshairSize = 8;
    private int colorCrosshair = 0xFF30D158;
    private boolean unlockFps = true;
    private int targetFps = 0;
    private boolean showFps = true;
    private boolean fpsBoost = true;
    private String fpsCorner = "tr";
    private String fpsStyle = "pill";
    private boolean specialReload = false;
    private boolean specialSwitch = false;
    private boolean specialNoRecoil = false;
    private boolean specialNoSpread = false;
    private boolean showGuard = true;
    private boolean touchHeld = false;
    private boolean activityResumed = false;
    private float targetRefreshRate = 0f;
    private int panelSize = 0;
    private int panelScale = 100;
    private int panelOpacity = 100;
    private final Runnable configSendRunnable = () -> {
        try { lastConfigSendAt = android.os.SystemClock.uptimeMillis(); sendAllConfigs(); } catch (Throwable ignored) {}
    };
    private long lastConfigSendAt = 0;
    private boolean g3Track = false;
    private int g3Peak = 0;
    private long g3StartAt = 0;
    private boolean g3Moved = false;
    private final SparseArray<float[]> g3Down = new SparseArray<>();
    private long last3TapAt = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadPrefs();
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
        setupUiWebView(root);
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
            yaml.append("  dom.max_script_run_time: 0\n");
            yaml.append("  dom.max_chrome_script_run_time: 0\n");
            yaml.append("  webgl.force-enabled: true\n");
            yaml.append("  webgl.disabled: false\n");
            yaml.append("  gfx.canvas.accelerated: true\n");
            yaml.append("  layout.frame_rate: -1\n");
            yaml.append("  apz.frame_delay.enabled: false\n");
            if (isX86Abi()) {
                yaml.append("  gfx.webrender.software: true\n");
                yaml.append("  gfx.webrender.software.dmabuf-fallback: true\n");
            } else {
                yaml.append("  gfx.webrender.all: true\n");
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

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private static int clampInt(int v, int lo, int hi, int dflt) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static String normalizeBone(String b) {
        if ("head".equals(b) || "neck".equals(b) || "chest".equals(b) || "pelvis".equals(b)
                || "lhand".equals(b) || "rhand".equals(b) || "lfoot".equals(b) || "rfoot".equals(b)) return b;
        return "auto";
    }

    private static String normalizeCrosshairStyle(String s) {
        if ("dot".equals(s) || "circle".equals(s) || "tshape".equals(s) || "x".equals(s)) return s;
        return "cross";
    }

    private static String normalizeAimHold(String h) {
        return "hold".equals(h) ? "hold" : "always";
    }

    /** 0 = adaptive/uncapped (runs as fast as the frame callbacks allow); 30..1000 = paced target. */
    private static int normalizeTargetFps(int v) {
        if (v <= 0) return 0;
        return Math.max(30, Math.min(1000, v));
    }

    private static String normalizeFpsCorner(String c) {
        return ("tl".equals(c) || "bl".equals(c) || "br".equals(c)) ? c : "tr";
    }

    private static String normalizeFpsStyle(String s) {
        return ("glass".equals(s) || "plain".equals(s)) ? s : "pill";
    }

    private static String sanitizeBlock(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        String[] parts = raw.split(",");
        for (String part : parts) {
            String v = part == null ? "" : part.trim();
            if ("head".equals(v) || "neck".equals(v) || "chest".equals(v) || "pelvis".equals(v)
                    || "upperarm".equals(v) || "forearm".equals(v) || "hand".equals(v)
                    || "thigh".equals(v) || "shin".equals(v) || "foot".equals(v)) {
                if (sb.indexOf("," + v + ",") >= 0 || ("," + sb + ",").contains("," + v + ",")) continue;
                if (sb.length() > 0) sb.append(",");
                sb.append(v);
            }
        }
        return sb.toString();
    }

    private void loadPrefs() {
        prefs = getSharedPreferences("pbstealth_lite", MODE_PRIVATE);
        uiLang = "en".equals(prefs.getString("lang", "th")) ? "en" : "th";
        espOn = prefs.getBoolean("espOn", true);
        aimOn = prefs.getBoolean("aimOn", false);
        espBox = prefs.getBoolean("box", true);
        espBones = prefs.getBoolean("skeleton", true);
        espHp = prefs.getBoolean("hp", true);
        espName = prefs.getBoolean("name", true);
        espAlly = prefs.getBoolean("showAlly", true);
        espMaxDist = 0; // ESP UI follows UXUI reference (no max-distance control)
        espTextSize = clampInt(prefs.getInt("espTextSize", 12), 10, 20, 12);
        espColorEnemy = 0xFF000000 | (prefs.getInt("colorEnemy", 0xFF453A) & 0xFFFFFF);
        espColorAlly = 0xFF000000 | (prefs.getInt("colorAlly", 0x64D2FF) & 0xFFFFFF);
        espColorSkel = 0xFF000000 | (prefs.getInt("colorSkel", 0xFFFFFF) & 0xFFFFFF);
        aimSmooth = clampInt(prefs.getInt("aimSmooth", 35), 0, 100, 35);
        aimFovDeg = clampInt(prefs.getInt("aimFovDeg", 8), 1, 180, 8);
        aimFovPx = clampInt(prefs.getInt("aimFovPx", 220), 10, 800, 220);
        aimPredictMs = clampInt(prefs.getInt("aimPredictMs", 30), 0, 250, 30);
        aimTrack = clampInt(prefs.getInt("aimTrack", 100), 0, 150, 100);
        aimVisibleOnly = prefs.getBoolean("aimVisibleOnly", true);
        aimDegMode = prefs.getBoolean("aimFovDegMode", true);
        aimBone = normalizeBone(prefs.getString("aimBone", "auto"));
        aimBlock = sanitizeBlock(prefs.getString("aimBlock", ""));
        aimHold = normalizeAimHold(prefs.getString("aimHold", "always"));
        showFov = prefs.getBoolean("showFov", true);
        colorFov = 0xFF000000 | (prefs.getInt("colorFov", 0xFFFFFF) & 0xFFFFFF);
        fovRgb = prefs.getBoolean("fovRgb", false);
        crosshairOn = prefs.getBoolean("crosshairOn", true);
        crosshairStyle = normalizeCrosshairStyle(prefs.getString("crosshairStyle", "cross"));
        crosshairSize = clampInt(prefs.getInt("crosshairSize", 8), 4, 24, 8);
        colorCrosshair = 0xFF000000 | (prefs.getInt("colorCrosshair", 0x30D158) & 0xFFFFFF);
        unlockFps = prefs.getBoolean("unlockFps", true);
        showFps = prefs.getBoolean("showFps", true);
        fpsBoost = prefs.getBoolean("fpsBoost", true);
        fpsCorner = normalizeFpsCorner(prefs.getString("fpsCorner", "tr"));
        fpsStyle = normalizeFpsStyle(prefs.getString("fpsStyle", "pill"));
        specialReload = prefs.getBoolean("specialReload", false);
        specialSwitch = prefs.getBoolean("specialSwitch", false);
        specialNoRecoil = prefs.getBoolean("specialNoRecoil", false);
        specialNoSpread = prefs.getBoolean("specialNoSpread", false);
        targetFps = normalizeTargetFps(prefs.getInt("targetFps", 0));
        if (!prefs.getBoolean("fpsAdaptiveV2", false)) {
            targetFps = 0;
            prefs.edit().putBoolean("fpsAdaptiveV2", true).putInt("targetFps", 0).apply();
        }
        showGuard = prefs.getBoolean("showGuard", true);
        panelSize = clampInt(prefs.getInt("panelSize", 0), 0, 2, 0);
        panelScale = clampInt(prefs.getInt("panelScale", 100), 60, 160, 100);
        panelOpacity = clampInt(prefs.getInt("panelOpacity", 100), 50, 100, 100);
    }

    private void savePrefs() {
        try {
            if (prefs == null) prefs = getSharedPreferences("pbstealth_lite", MODE_PRIVATE);
            prefs.edit()
                    .putString("lang", uiLang)
                    .putBoolean("espOn", espOn).putBoolean("aimOn", aimOn)
                    .putBoolean("box", espBox).putBoolean("skeleton", espBones).putBoolean("hp", espHp)
                    .putBoolean("name", espName).putBoolean("showAlly", espAlly)
                    .putInt("espMaxDist", espMaxDist).putInt("espTextSize", espTextSize)
                    .putInt("colorEnemy", espColorEnemy & 0xFFFFFF)
                    .putInt("colorAlly", espColorAlly & 0xFFFFFF)
                    .putInt("colorSkel", espColorSkel & 0xFFFFFF)
                    .putInt("aimSmooth", aimSmooth).putInt("aimFovDeg", aimFovDeg).putInt("aimFovPx", aimFovPx)
                    .putInt("aimPredictMs", aimPredictMs).putInt("aimTrack", aimTrack)
                    .putBoolean("aimVisibleOnly", aimVisibleOnly).putBoolean("aimFovDegMode", aimDegMode)
                    .putString("aimBone", aimBone).putString("aimBlock", aimBlock).putString("aimHold", aimHold)
                    .putBoolean("showFov", showFov)
                    .putInt("colorFov", colorFov & 0xFFFFFF).putBoolean("fovRgb", fovRgb)
                    .putBoolean("crosshairOn", crosshairOn).putString("crosshairStyle", crosshairStyle)
                    .putInt("crosshairSize", crosshairSize).putInt("colorCrosshair", colorCrosshair & 0xFFFFFF)
                    .putBoolean("unlockFps", unlockFps).putInt("targetFps", targetFps)
                    .putBoolean("showFps", showFps).putBoolean("fpsBoost", fpsBoost).putString("fpsCorner", fpsCorner).putString("fpsStyle", fpsStyle)
                    .putBoolean("specialReload", specialReload).putBoolean("specialSwitch", specialSwitch)
                    .putBoolean("specialNoRecoil", specialNoRecoil).putBoolean("specialNoSpread", specialNoSpread)
                    .putBoolean("showGuard", showGuard)
                    .putInt("panelSize", panelSize).putInt("panelScale", panelScale).putInt("panelOpacity", panelOpacity)
                    .apply();
        } catch (Throwable ignored) {}
    }

    private void buildHud(FrameLayout root) {
        shieldBadge = new LinearLayout(this);
        shieldBadge.setOrientation(LinearLayout.HORIZONTAL);
        shieldBadge.setGravity(Gravity.CENTER_VERTICAL);
        shieldBadge.setPadding(dp(10), dp(6), dp(12), dp(6));
        GradientDrawable gb = new GradientDrawable();
        gb.setColor(0xB80C101A);
        gb.setCornerRadius(dp(10));
        gb.setStroke(Math.max(1, dp(1)), 0x5730D158);
        shieldBadge.setBackground(gb);
        shieldBadge.setElevation(dp(4));
        statusDot = new View(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(0xFF30D158);
        statusDot.setBackground(dot);
        shieldBadge.addView(statusDot, new LinearLayout.LayoutParams(dp(7), dp(7)));
        statusBtn = new TextView(this);
        statusBtn.setText("Shield: checking");
        statusBtn.setTextColor(0xFFBDE7FF);
        statusBtn.setTextSize(11f);
        statusBtn.setTypeface(null, android.graphics.Typeface.BOLD);
        statusBtn.setSingleLine(true);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.setMarginStart(dp(7));
        shieldBadge.addView(statusBtn, stLp);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        glp.setMargins(dp(16), dp(12), 0, 0);
        root.addView(shieldBadge, glp);

        updateHud();
    }

    private void updateButtons() {
        updateHud();
    }

    private void updateHud() {
        try {
            if (statusBtn != null) {
                boolean active = "active".equals(shieldState);
                boolean checking = "checking".equals(shieldState);
                statusBtn.setText(active ? "Shield: ACTIVE" : (checking ? "Shield: checking..." : "Shield: " + shieldState));
                statusBtn.setTextColor(active ? 0xFFBDE7FF : (checking ? 0xFFD8B4FE : 0xFFFF8A84));
                if (statusDot != null) {
                    GradientDrawable d = new GradientDrawable();
                    d.setShape(GradientDrawable.OVAL);
                    d.setColor(active ? 0xFF30D158 : (checking ? 0xFFA855F7 : 0xFFFF453A));
                    statusDot.setBackground(d);
                }
                if (shieldBadge != null) {
                    GradientDrawable gb = new GradientDrawable();
                    gb.setColor(active ? 0xB80C101A : (checking ? 0xB8180F2A : 0xCC2A0B10));
                    gb.setCornerRadius(dp(10));
                    gb.setStroke(Math.max(1, dp(1)), active ? 0x5730D158 : (checking ? 0x57C084FC : 0x8CFF453A));
                    shieldBadge.setBackground(gb);
                }
            }
            if (overlay != null) {
                overlay.setOptions(espBox, espBones, espHp, espName, espAlly, espMaxDist);
                overlay.setStyle(espTextSize, espColorEnemy, espColorAlly, espColorSkel);
                overlay.setFov(showFov, aimOn, aimDegMode, aimFovDeg, aimFovPx, colorFov, fovRgb);
                overlay.setCrosshair(crosshairOn, crosshairStyle, crosshairSize, colorCrosshair);
                overlay.setFps(showFps, fpsCorner, fpsStyle);
                overlay.setEnabled(espOn);
            }
            if (shieldBadge != null) shieldBadge.setVisibility(showGuard ? View.VISIBLE : View.GONE);
            try { Process.setThreadPriority(fpsBoost ? Process.THREAD_PRIORITY_DISPLAY : Process.THREAD_PRIORITY_DEFAULT); } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
    }

    private void setupUiWebView(FrameLayout root) {
        try {
            uiWebView = new WebView(this);
            uiWebView.setBackgroundColor(Color.TRANSPARENT);
            uiWebView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            uiWebView.setVisibility(View.GONE);
            uiWebView.setFocusable(true);
            uiWebView.setFocusableInTouchMode(true);
            uiWebView.setOverScrollMode(View.OVER_SCROLL_NEVER);
            uiWebView.setVerticalScrollBarEnabled(false);
            uiWebView.setHorizontalScrollBarEnabled(false);
            uiWebView.setLongClickable(false);
            uiWebView.setOnLongClickListener(v -> true);
            WebSettings ws = uiWebView.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(false);
            ws.setAllowFileAccess(true);
            ws.setAllowContentAccess(false);
            ws.setSupportZoom(false);
            ws.setBuiltInZoomControls(false);
            ws.setDisplayZoomControls(false);
            ws.setTextZoom(100);
            ws.setUseWideViewPort(false);
            ws.setLoadWithOverviewMode(false);
            ws.setMediaPlaybackRequiresUserGesture(true);
            ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
            uiWebView.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                    return true;
                }
                @Override public void onPageFinished(WebView view, String url) {
                    uiLoaded = true;
                    uiLoading = false;
                    propagateStateToWeb(true);
                }
                @Override public void onReceivedError(WebView view, android.webkit.WebResourceRequest request, android.webkit.WebResourceError error) {
                    uiLoading = false;
                    Log.w(TAG, "ui webview error " + (error != null ? error.getDescription() : "?"));
                }
            });
            uiWebView.addJavascriptInterface(new UiBridge(), "PBUI");
            root.addView(uiWebView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable t) {
            Log.w(TAG, "ui webview setup failed", t);
            uiWebView = null;
        }
    }

    private String buildUiStateJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("lang", uiLang);
            o.put("espOn", espOn);
            o.put("box", espBox);
            o.put("skeleton", espBones);
            o.put("hp", espHp);
            o.put("name", espName);
            o.put("showAlly", espAlly);
            o.put("espTextSize", espTextSize);
            o.put("espMaxDist", espMaxDist);
            o.put("colorEnemy", espColorEnemy & 0xFFFFFF);
            o.put("colorAlly", espColorAlly & 0xFFFFFF);
            o.put("colorSkel", espColorSkel & 0xFFFFFF);
            o.put("aimOn", aimOn);
            o.put("aimVisibleOnly", aimVisibleOnly);
            o.put("aimBone", aimBone);
            o.put("aimSmooth", aimSmooth);
            o.put("aimFovDegMode", aimDegMode);
            o.put("aimFovDeg", aimFovDeg);
            o.put("aimFovPx", aimFovPx);
            o.put("aimPredictMs", aimPredictMs);
            o.put("aimTrack", aimTrack);
            o.put("aimBlock", aimBlock);
            o.put("aimHold", aimHold);
            o.put("showFov", showFov);
            o.put("colorFov", colorFov & 0xFFFFFF);
            o.put("fovRgb", fovRgb);
            o.put("crosshairOn", crosshairOn);
            o.put("crosshairStyle", crosshairStyle);
            o.put("crosshairSize", crosshairSize);
            o.put("colorCrosshair", colorCrosshair & 0xFFFFFF);
            o.put("unlockFps", unlockFps);
            o.put("targetFps", targetFps);
            o.put("showFps", showFps);
            o.put("fpsBoost", fpsBoost);
            o.put("fpsCorner", fpsCorner);
            o.put("fpsStyle", fpsStyle);
            o.put("specialReload", specialReload);
            o.put("specialSwitch", specialSwitch);
            o.put("specialNoRecoil", specialNoRecoil);
            o.put("specialNoSpread", specialNoSpread);
            o.put("showGuard", showGuard);
            o.put("panelSize", panelSize);
            o.put("panelScale", panelScale);
            o.put("panelOpacity", panelOpacity);
            o.put("shield", shieldState);
            return o.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    private void propagateStateToWeb(final boolean open) {
        if (uiWebView == null) return;
        final String state = buildUiStateJson();
        String js = "window.PB&&window.PB.setState(" + JSONObject.quote(state) + ");"
                + "window.PB&&window.PB.setShield(" + JSONObject.quote(shieldState) + ");"
                + (open ? "window.PB&&window.PB.open();" : "");
        try {
            uiWebView.evaluateJavascript(js, value -> {
                if (open && uiWebView != null) { try { uiWebView.onResume(); } catch (Throwable ignored) {} uiWebView.setVisibility(View.VISIBLE); }
            });
        } catch (Throwable t) {
            Log.w(TAG, "ui state push failed", t);
        }
    }

    private void pushShieldToWeb() {
        if (uiWebView == null || !uiLoaded) return;
        if (uiWebView.getVisibility() != View.VISIBLE) return;
        try {
            uiWebView.evaluateJavascript("window.PB&&window.PB.setShield(" + JSONObject.quote(shieldState) + ")", null);
        } catch (Throwable ignored) {}
    }

    private void showSettingsPanel() {
        if (uiWebView == null) return;
        if (!uiLoaded) {
            if (uiLoading) return;
            uiLoading = true;
            try {
                uiWebView.loadUrl("file:///android_asset/pb_ui/panel.html");
            } catch (Throwable t) {
                uiLoading = false;
                Log.w(TAG, "ui load failed", t);
            }
        } else {
            try { uiWebView.onResume(); } catch (Throwable ignored) {}
            uiWebView.setVisibility(View.VISIBLE);
            propagateStateToWeb(true);
        }
    }

    private void hideSettingsPanel() {
        if (uiWebView != null && uiWebView.getVisibility() == View.VISIBLE) {
            try {
                uiWebView.evaluateJavascript("window.PB&&window.PB.onClosed&&window.PB.onClosed()", null);
            } catch (Throwable ignored) {}
            uiWebView.setVisibility(View.GONE);
            if (fpsBoost) { try { uiWebView.onPause(); } catch (Throwable ignored) {} }
        }
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && uiWebView != null) imm.hideSoftInputFromWindow(uiWebView.getWindowToken(), 0);
        } catch (Throwable ignored) {}
    }

    private void applyUiConfig(String json) {
        try {
            JSONObject o = new JSONObject(json);
            uiLang = "en".equals(o.optString("lang", uiLang)) ? "en" : "th";
            espOn = o.optBoolean("espOn", espOn);
            aimOn = o.optBoolean("aimOn", aimOn);
            espBox = o.optBoolean("box", espBox);
            espBones = o.optBoolean("skeleton", espBones);
            espHp = o.optBoolean("hp", espHp);
            espName = o.optBoolean("name", espName);
            espAlly = o.optBoolean("showAlly", espAlly);
            espTextSize = clampInt(o.optInt("espTextSize", espTextSize), 10, 20, espTextSize);
            espMaxDist = 0;
            espColorEnemy = 0xFF000000 | (o.optInt("colorEnemy", espColorEnemy & 0xFFFFFF) & 0xFFFFFF);
            espColorAlly = 0xFF000000 | (o.optInt("colorAlly", espColorAlly & 0xFFFFFF) & 0xFFFFFF);
            espColorSkel = 0xFF000000 | (o.optInt("colorSkel", espColorSkel & 0xFFFFFF) & 0xFFFFFF);
            aimSmooth = clampInt(o.optInt("aimSmooth", aimSmooth), 0, 100, aimSmooth);
            aimDegMode = o.optBoolean("aimFovDegMode", aimDegMode);
            aimFovDeg = clampInt(o.optInt("aimFovDeg", aimFovDeg), 1, 180, aimFovDeg);
            aimFovPx = clampInt(o.optInt("aimFovPx", aimFovPx), 10, 800, aimFovPx);
            aimBone = normalizeBone(o.optString("aimBone", aimBone));
            aimVisibleOnly = o.optBoolean("aimVisibleOnly", aimVisibleOnly);
            aimPredictMs = clampInt(o.optInt("aimPredictMs", aimPredictMs), 0, 250, aimPredictMs);
            aimTrack = clampInt(o.optInt("aimTrack", aimTrack), 0, 150, aimTrack);
            aimBlock = sanitizeBlock(o.optString("aimBlock", aimBlock));
            aimHold = normalizeAimHold(o.optString("aimHold", aimHold));
            showFov = o.optBoolean("showFov", showFov);
            colorFov = 0xFF000000 | (o.optInt("colorFov", colorFov & 0xFFFFFF) & 0xFFFFFF);
            fovRgb = o.optBoolean("fovRgb", fovRgb);
            crosshairOn = o.optBoolean("crosshairOn", crosshairOn);
            crosshairStyle = normalizeCrosshairStyle(o.optString("crosshairStyle", crosshairStyle));
            crosshairSize = clampInt(o.optInt("crosshairSize", crosshairSize), 4, 24, crosshairSize);
            colorCrosshair = 0xFF000000 | (o.optInt("colorCrosshair", colorCrosshair & 0xFFFFFF) & 0xFFFFFF);
            boolean oldUnlock = unlockFps;
            unlockFps = o.optBoolean("unlockFps", unlockFps);
            targetFps = normalizeTargetFps(o.optInt("targetFps", targetFps));
            showFps = o.optBoolean("showFps", showFps);
            fpsBoost = o.optBoolean("fpsBoost", fpsBoost);
            fpsCorner = normalizeFpsCorner(o.optString("fpsCorner", fpsCorner));
            fpsStyle = normalizeFpsStyle(o.optString("fpsStyle", fpsStyle));
            specialReload = o.optBoolean("specialReload", specialReload);
            specialSwitch = o.optBoolean("specialSwitch", specialSwitch);
            specialNoRecoil = o.optBoolean("specialNoRecoil", specialNoRecoil);
            specialNoSpread = o.optBoolean("specialNoSpread", specialNoSpread);
            showGuard = o.optBoolean("showGuard", showGuard);
            panelSize = clampInt(o.optInt("panelSize", panelSize), 0, 2, panelSize);
            panelScale = clampInt(o.optInt("panelScale", panelScale), 60, 160, panelScale);
            panelOpacity = clampInt(o.optInt("panelOpacity", panelOpacity), 50, 100, panelOpacity);
            updateHud();
            savePrefs();
            scheduleConfigSend();
            if (oldUnlock != unlockFps) refreshFrameRateForState();
        } catch (Throwable t) {
            Log.w(TAG, "ui config apply failed", t);
        }
    }

    /** Throttle (not debounce): config flows while dragging sliders, final value lands <=40 ms later. */
    private void scheduleConfigSend() {
        long now = android.os.SystemClock.uptimeMillis();
        long wait = Math.max(0L, 40L - (now - lastConfigSendAt));
        mainHandler.removeCallbacks(configSendRunnable);
        mainHandler.postDelayed(configSendRunnable, wait);
    }

    private void sendAllConfigs() {
        try {
            if (overlay != null) {
                overlay.setEnabled(espOn);
                overlay.setOptions(espBox, espBones, espHp, espName, espAlly, espMaxDist);
                overlay.setStyle(espTextSize, espColorEnemy, espColorAlly, espColorSkel);
                overlay.setFov(showFov, aimOn, aimDegMode, aimFovDeg, aimFovPx, colorFov, fovRgb);
            }
            JSONObject poll = new JSONObject();
            poll.put("type", "poll_config");
            poll.put("enabled", true);
            poll.put("esp", espOn);
            poll.put("fps", true);
            poll.put("bones", espBones);
            poll.put("maxDist", espMaxDist);
            bridge.send(poll);
            JSONObject aim = new JSONObject();
            aim.put("type", "aim_config");
            aim.put("enabled", aimOn);
            aim.put("active", aimOn && ("always".equals(aimHold) || touchHeld));
            aim.put("hold", aimHold);
            aim.put("smooth", aimSmooth);
            aim.put("fovDegMode", aimDegMode);
            aim.put("fovDeg", aimFovDeg);
            aim.put("fovPx", aimFovPx);
            aim.put("bone", aimBone);
            aim.put("visibleOnly", aimVisibleOnly);
            aim.put("predictMs", aimPredictMs);
            aim.put("track", aimTrack);
            aim.put("block", aimBlock);
            bridge.send(aim);
            JSONObject fps = new JSONObject();
            fps.put("type", "fps_config");
            fps.put("unlock", unlockFps);
            fps.put("targetFps", targetFps);
            fps.put("maxHz", displayMaxHz());
            fps.put("boost", fpsBoost);
            bridge.send(fps);
            boolean anySpecial = specialReload || specialSwitch || specialNoRecoil || specialNoSpread;
            JSONObject ctrl = new JSONObject();
            ctrl.put("type", "ctrl_config");
            ctrl.put("enabled", anySpecial);
            ctrl.put("turboOn", anySpecial);
            ctrl.put("turboReload", specialReload);
            ctrl.put("turboSwitch", specialSwitch);
            ctrl.put("noRecoil", specialNoRecoil);
            ctrl.put("noSpread", specialNoSpread);
            ctrl.put("reloadPct", 80);
            ctrl.put("swapPct", 85);
            ctrl.put("recoilPct", 85);
            ctrl.put("spreadPct", 85);
            bridge.send(ctrl);
        } catch (Throwable ignored) {}
        updateHud();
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
                    shieldState = "active";
                    updateHud();
                    pushShieldToWeb();
                    sendAllConfigs();
                } else if ("guard_unverified".equals(code) || "guard_pattern_missing".equals(code)
                        || "webrequest_unavailable".equals(code) || "filter_unavailable".equals(code)) {
                    shieldState = code;
                    updateHud();
                    pushShieldToWeb();
                } else if ("page_ready".equals(code)) {
                    sendAllConfigs();
                } else if ("fps_unlock".equals(code) || "fps_unlock_error".equals(code)) {
                    Log.i(TAG, "fps_unlock " + msg.toString());
                }
            } else if ("ac_state".equals(type)) {
                Log.i(TAG, "ac_state " + msg.toString());
            }
        } catch (Throwable ignored) {}
    }

    private static String onOff(boolean v) { return v ? "ON" : "OFF"; }

    private final class UiBridge {
        @JavascriptInterface
        public void applyConfig(final String json) {
            mainHandler.post(() -> applyUiConfig(json));
        }
        @JavascriptInterface
        public void clearBrowserData() {
            mainHandler.post(() -> {
                hideSettingsPanel();
                try { Toast.makeText(MainActivity.this, "Clearing ALL browser data...", Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
                clearAllBrowserDataThenLoad(true);
            });
        }
        @JavascriptInterface
        public void closePanel() {
            mainHandler.post(MainActivity.this::hideSettingsPanel);
        }
        @JavascriptInterface
        public void exitApp() {
            mainHandler.post(() -> { try { finish(); } catch (Throwable ignored) {} });
        }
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
        activityResumed = true;
        if (session != null) {
            try { session.setActive(true); } catch (Throwable ignored) {}
        }
        refreshFrameRateForState();
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        clearMaxRefreshRate();
        if (session != null) {
            try { session.setActive(false); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (uiWebView != null && uiWebView.getVisibility() == View.VISIBLE) {
                    hideSettingsPanel();
                } else {
                    finish();
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }


    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        try {
            boolean panelVisible = uiWebView != null && uiWebView.getVisibility() == View.VISIBLE;
            if (!panelVisible) {
                handleThreeFingerTap(ev);
            } else {
                resetThreeFingerTap();
            }
            updateTouchHold(ev, panelVisible);
        } catch (Throwable ignored) {}
        return super.dispatchTouchEvent(ev);
    }

    private void resetThreeFingerTap() {
        g3Track = false;
        g3Peak = 0;
        g3Moved = false;
        g3Down.clear();
    }

    private void handleThreeFingerTap(MotionEvent ev) {
        if (ev == null) return;
        final int action = ev.getActionMasked();
        final float slop = dp(48);
        final float slop2 = slop * slop;
        if (action == MotionEvent.ACTION_DOWN) {
            g3Track = true;
            g3Peak = ev.getPointerCount();
            g3StartAt = ev.getEventTime();
            g3Moved = ev.getPointerCount() > 3;
            g3Down.clear();
            for (int i = 0; i < ev.getPointerCount(); i++) {
                g3Down.put(ev.getPointerId(i), new float[]{ev.getX(i), ev.getY(i)});
            }
            return;
        }
        if (!g3Track) return;
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            g3Peak = Math.max(g3Peak, ev.getPointerCount());
            if (ev.getPointerCount() > 3) g3Moved = true;
            int idx = ev.getActionIndex();
            g3Down.put(ev.getPointerId(idx), new float[]{ev.getX(idx), ev.getY(idx)});
            return;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < ev.getPointerCount(); i++) {
                int id = ev.getPointerId(i);
                float[] start = g3Down.get(id);
                if (start == null) {
                    g3Down.put(id, new float[]{ev.getX(i), ev.getY(i)});
                    continue;
                }
                float dx = ev.getX(i) - start[0];
                float dy = ev.getY(i) - start[1];
                if (dx * dx + dy * dy > slop2) {
                    g3Moved = true;
                    break;
                }
            }
            return;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            resetThreeFingerTap();
            return;
        }
        if (action == MotionEvent.ACTION_UP) {
            long now = ev.getEventTime();
            long dur = now - g3StartAt;
            boolean valid = g3Track && !g3Moved && g3Peak == 3 && dur <= 700;
            resetThreeFingerTap();
            if (!valid) {
                if (now - last3TapAt > 1800) last3TapAt = 0;
                return;
            }
            if (last3TapAt > 0 && now - last3TapAt <= 1600) {
                last3TapAt = 0;
                mainHandler.post(() -> {
                    try {
                        if (uiWebView == null || uiWebView.getVisibility() != View.VISIBLE) showSettingsPanel();
                    } catch (Throwable ignored) {}
                });
            } else {
                last3TapAt = now;
            }
        }
    }

    private void updateTouchHold(MotionEvent ev, boolean panelVisible) {
        if (ev == null) return;
        int action = ev.getActionMasked();
        boolean down = !panelVisible && action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL;
        if (down != touchHeld) {
            touchHeld = down;
            if (aimOn && "hold".equals(aimHold)) {
                mainHandler.post(() -> { try { sendAllConfigs(); } catch (Throwable ignored) {} });
            }
        }
    }

    /** Highest refresh rate the panel can actually present; caps the rAF scheduler so WebGL frames
     *  never outrun the compositor (above-display frames back up the GPU and freeze the image). */
    private int displayMaxHz() {
        try {
            if (targetRefreshRate > 0f) return Math.max(30, Math.min(240, Math.round(targetRefreshRate)));
            Display d = null;
            if (Build.VERSION.SDK_INT >= 30) {
                try { d = getDisplay(); } catch (Throwable ignored) {}
            }
            if (d == null && getWindowManager() != null) d = getWindowManager().getDefaultDisplay();
            if (d != null) {
                Display.Mode md = d.getMode();
                if (md != null) return Math.max(30, Math.min(240, Math.round(md.getRefreshRate())));
            }
        } catch (Throwable ignored) {}
        return 60;
    }

    /** Runtime FPS unlock: rAF scheduler lives in the WebExtension (fps_config); this also asks
     *  Android for the display's highest same-resolution refresh mode while in foreground. */
    private void refreshFrameRateForState() {
        if (!activityResumed) return;
        if (!unlockFps) {
            clearMaxRefreshRate();
            return;
        }
        applyMaxRefreshRate();
    }

    private void applyMaxRefreshRate() {
        try {
            Display display = null;
            if (Build.VERSION.SDK_INT >= 30) {
                try { display = getDisplay(); } catch (Throwable ignored) {}
            }
            if (display == null && getWindowManager() != null) display = getWindowManager().getDefaultDisplay();
            if (display == null) return;
            Display.Mode current = null;
            try { current = display.getMode(); } catch (Throwable ignored) {}
            Display.Mode best = current;
            float bestRate = current != null ? current.getRefreshRate() : 0f;
            try {
                Display.Mode[] modes = display.getSupportedModes();
                Display.Mode bestSame = null, bestAny = null;
                float bestSameRate = 0f, bestAnyRate = 0f;
                if (modes != null) {
                    for (Display.Mode md : modes) {
                        if (md == null) continue;
                        float r = md.getRefreshRate();
                        boolean sameRes = current != null
                                && md.getPhysicalWidth() == current.getPhysicalWidth()
                                && md.getPhysicalHeight() == current.getPhysicalHeight();
                        if (sameRes && r > bestSameRate) { bestSame = md; bestSameRate = r; }
                        if (r > bestAnyRate || (r == bestAnyRate && sameRes)) { bestAny = md; bestAnyRate = r; }
                    }
                }
                if (bestSame != null) { best = bestSame; bestRate = bestSameRate; }
                else if (bestAny != null) { best = bestAny; bestRate = bestAnyRate; }
            } catch (Throwable ignored) {}
            if (bestRate <= 0f) return;
            targetRefreshRate = bestRate;
            if (best != null) {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                if (lp.preferredDisplayModeId != best.getModeId() || lp.preferredRefreshRate != bestRate) {
                    lp.preferredDisplayModeId = best.getModeId();
                    lp.preferredRefreshRate = bestRate;
                    getWindow().setAttributes(lp);
                }
            }
            if (geckoView != null) {
                try { geckoView.setRequestedFrameRate(bestRate); } catch (Throwable ignored) {}
            }
            Log.i("PBS_FPS", "unlock target=" + bestRate + " current=" + (current != null ? current.getRefreshRate() : 0f));
        } catch (Throwable t) {
            Log.i("PBS_FPS", "unlock failed: " + t);
        }
    }

    private void clearMaxRefreshRate() {
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            if (lp.preferredDisplayModeId != 0 || lp.preferredRefreshRate != 0f) {
                lp.preferredDisplayModeId = 0;
                lp.preferredRefreshRate = 0f;
                getWindow().setAttributes(lp);
                Log.i("PBS_FPS", "clear: preferred mode reset");
            }
            if (geckoView != null) {
                try { geckoView.setRequestedFrameRate(0f); } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        targetRefreshRate = 0f;
    }

    @Override
    protected void onDestroy() {
        clearMaxRefreshRate();
        try {
            if (uiWebView != null) {
                uiWebView.removeJavascriptInterface("PBUI");
                uiWebView.destroy();
            }
        } catch (Throwable ignored) {}
        uiWebView = null;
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

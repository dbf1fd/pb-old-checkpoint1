package com.yorur.pbstealthlite;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.inputmethod.InputMethodManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebExtensionController;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.widget.Button;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;
import android.view.KeyEvent;
import android.view.Display;
import android.view.MotionEvent;
import android.view.PointerIcon;
import android.view.Choreographer;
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
    public static final String VERSION_LABEL = "1.1.3";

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
    private ValueCallback<Uri[]> filePathCallback;
    private static final int REQ_FILE_CHOOSER = 4711;
    private String presetsJson = "[]";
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
    private int specialReloadPct = 80;
    private int specialSwapPct = 85;
    private int specialRecoilPct = 85;
    private int specialSpreadPct = 85;
    private boolean showGuard = true;
    private boolean touchHeld = false;
    private boolean activityResumed = false;
    private float targetRefreshRate = 0f;
    private int panelSize = 0;
    private int panelScale = 100;
    private int panelOpacity = 100;
    private boolean marcoButtons = true;
    private boolean macroFireOn = true, macroScopeOn = true, macroNoRecoilOn = true, macroTrigOn = true, macroAimOn = true;
    private boolean macroTrigLatch = false;
    private int macroFireDelayMs = 100, macroNrMs1 = 1, macroNrMs2 = 5, macroNrMs3 = 90;
    private JSONObject macroProfiles = null;
    private boolean macroFireHeld = false, macroFireOne = false;
    private boolean macroScopeHeld = false, macroScopeOne = false;
    private boolean macroNoRecoilHeld = false, macroNoRecoilOne = false;
    private boolean macroTrigHeld = false, macroScopeSent = false, macroAimHeld = false;
    private FloatingMacroButton btnMacroFire, btnMacroScope, btnMacroNoRecoil, btnMacroTrig, btnMacroAim;
    private LinearLayout macroEditBar;
    private TextView editSizeLbl, editAlphaLbl, editDoneBtn, editColorLbl;
    private View macroEditSwatch;
    private float editBarDownX = 0f, editBarDownY = 0f, editBarBaseTx = 0f, editBarBaseTy = 0f;
    private long gameTouchDownTime = 0L;
    private SeekBar editSizeSeek, editAlphaSeek;
    private final TextView[] editChips = new TextView[5];
    private static final String[] MACRO_IDS = { "fire", "scope", "norecoil", "trig", "aim" };
    private String macroEditSel = "fire";
    private boolean editMode = false;
    private boolean syncingEditBar = false;
    private FrameLayout rootView;
    // Mouse/desktop variant: native pointer capture bridge (touch=0 desktop controls).
    private boolean pointerCaptureWanted = false;
    private boolean pointerLocked = false;
    private int pointerCapturePolls = 0;
    private float ptrPendingDx = 0f, ptrPendingDy = 0f;
    private boolean ptrMoveScheduled = false;
    private final Choreographer.FrameCallback ptrMoveFrame = new Choreographer.FrameCallback() {
        @Override public void doFrame(long frameTimeNanos) {
            ptrMoveScheduled = false;
            flushPointerMove();
        }
    };
    private final Runnable pointerCapturePoll = new Runnable() {
        @Override public void run() {
            try {
                if (!pointerCaptureWanted || geckoView == null) return;
                if (geckoView.hasPointerCapture()) {
                    pointerCapturePolls = 0;
                    if (!pointerLocked) {
                        pointerLocked = true;
                        hidePointerIcon();
                        sendPointerCmds("l,1");
                    }
                    return;
                }
                if (pointerCapturePolls++ < 40) {
                    mainHandler.postDelayed(this, 30);
                } else {
                    pointerCaptureWanted = false;
                    pointerLocked = false;
                    restorePointerIcon();
                    sendPointerCmds("l,0");
                }
            } catch (Throwable ignored) {}
        }
    };
    private WebView licenseWebView;
    private GateBridge gateBridge;
    private final java.util.concurrent.ExecutorService netExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
    private JSONObject gateConfig;
    private JSONObject updateManifest;
    private boolean gateVisible = false, licenseBusy = false, downloadBusy = false, licensed = false;
    private boolean guardBlocked = false, guardPassedNow = false, guardPolicyRefreshing = false, heartbeatRunning = false, exitingBlocked = false;
    private boolean checkingUpdate = false, autoUpdate = true, autoUpdateTried = false, gameUiVisible = false;
    private boolean pendingInstallPermission = false;
    private String updateStatus = "";
    private String gateStatus = "", gateStatusKind = "info", licenseKey = "", licensePlan = "";
    private long licenseExpiresAt = 0L;
    private GuardPolicyClient.Info guardPolicy;
    private FrameLayout guardOverlay;
    private TextView guardOverlayTitle, guardOverlayDetail;
    private Button guardOverlayBtn;
    private boolean guardOverlayBlocked = false;
    private final Runnable configSendRunnable = () -> {
        try { lastConfigSendAt = android.os.SystemClock.uptimeMillis(); sendAllConfigs(); } catch (Throwable ignored) {}
    };
    private long lastConfigSendAt = 0;
    private FloatingIconButton hudIcon;
    private int hudIconX = 3;
    private int hudIconY = 16;
    private int lastRootW = 0, lastRootH = 0;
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
        rootView = root;
        buildHud(root);
        setupMacroButtons(root);
        setupUiWebView(root);
        setupToggleIcon(root);
        bridge.setBootProvider(this::buildBootCodeWithIdentity);
        guardPolicy = GuardPolicyClient.loadCached(this);
        setupLicenseGate(root);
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

        try { setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT); } catch (Throwable ignored) {}
        showLicenseGate();
        fetchAppConfigAsync(true);
    }

    private static boolean isX86Abi() {
        try {
            for (String abi : Build.SUPPORTED_ABIS) {
                if (abi != null && abi.contains("x86")) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

        private static String chromeUa() {
        String model = android.os.Build.MODEL == null ? "K" : android.os.Build.MODEL.replaceAll("[^A-Za-z0-9 _.-]", "").trim();
        if (model.isEmpty()) model = "K";
        String rel = android.os.Build.VERSION.RELEASE == null ? "14" : android.os.Build.VERSION.RELEASE;
        return "Mozilla/5.0 (Linux; Android " + rel + "; " + model + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Mobile Safari/537.36";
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
            yaml.append("  gfx.webrender.all: true\n");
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
        ss.setUserAgentOverride(chromeUa());
        ss.setViewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE);
        ss.setDisplayMode(GeckoSessionSettings.DISPLAY_MODE_MINIMAL_UI);

        GeckoSession s = new GeckoSession(ss);
        installPromptDelegate(s);
        s.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override
            public void onFullScreen(GeckoSession session, boolean fullScreen) {
                applyImmersive();
            }
            @Override
            public void onPointerIconChange(GeckoSession session, PointerIcon icon) {
                if (pointerLocked) hidePointerIcon();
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
            geckoView.setFocusable(true);
            geckoView.setFocusableInTouchMode(true);
            geckoView.setOnCapturedPointerListener(new View.OnCapturedPointerListener() {
                @Override public boolean onCapturedPointer(View view, MotionEvent event) {
                    handleCapturedPointer(event);
                    return true;
                }
            });
        } catch (Throwable ignored) {}
        try {
            session.setActive(true);
            geckoView.requestFocus();
        } catch (Throwable ignored) {}
        // Keep cookies/cache/storage between launches; full wipe is manual (Clear browser data).
        try { session.loadUri(START_URL); } catch (Throwable ignored) {}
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
        if ("hold".equals(h)) return "hold";
        if ("macro".equals(h)) return "macro";
        return "always";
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
        specialReloadPct = clampInt(prefs.getInt("specialReloadPct", 80), 0, 90, 80);
        specialSwapPct = clampInt(prefs.getInt("specialSwapPct", 85), 0, 90, 85);
        specialRecoilPct = clampInt(prefs.getInt("specialRecoilPct", 85), 0, 100, 85);
        specialSpreadPct = clampInt(prefs.getInt("specialSpreadPct", 85), 0, 100, 85);
        presetsJson = prefs.getString("presets", "[]");
        if (presetsJson == null || !presetsJson.trim().startsWith("[")) presetsJson = "[]";
        marcoButtons = prefs.getBoolean("marcoButtons", true);
        autoUpdate = prefs.getBoolean("autoUpdate", true);
        macroFireOn = prefs.getBoolean("macroFireOn", true);
        macroScopeOn = prefs.getBoolean("macroScopeOn", true);
        macroNoRecoilOn = prefs.getBoolean("macroNoRecoilOn", true);
        macroTrigOn = prefs.getBoolean("macroTrigOn", true);
        macroAimOn = prefs.getBoolean("macroAimOn", true);
        macroTrigLatch = prefs.getBoolean("macroTrigLatch", false);
        macroFireDelayMs = clampInt(prefs.getInt("macroFireDelayMs", 100), 0, 2000, 100);
        macroNrMs1 = clampInt(prefs.getInt("macroNrMs1", 1), 1, 500, 1);
        macroNrMs2 = clampInt(prefs.getInt("macroNrMs2", 5), 1, 500, 5);
        macroNrMs3 = clampInt(prefs.getInt("macroNrMs3", 90), 1, 2000, 90);
        macroProfiles = normalizeMacroProfiles(prefs.getString("macroProfiles", null));
        targetFps = normalizeTargetFps(prefs.getInt("targetFps", 0));
        if (!prefs.getBoolean("fpsAdaptiveV2", false)) {
            targetFps = 0;
            prefs.edit().putBoolean("fpsAdaptiveV2", true).putInt("targetFps", 0).apply();
        }
        showGuard = prefs.getBoolean("showGuard", true);
        panelSize = clampInt(prefs.getInt("panelSize", 0), 0, 2, 0);
        panelScale = clampInt(prefs.getInt("panelScale", 100), 60, 160, 100);
        panelOpacity = clampInt(prefs.getInt("panelOpacity", 100), 50, 100, 100);
        hudIconX = clampInt(prefs.getInt("hudIconX", 3), 0, 100, 3);
        hudIconY = clampInt(prefs.getInt("hudIconY", 16), 0, 100, 16);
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
                    .putInt("specialReloadPct", specialReloadPct).putInt("specialSwapPct", specialSwapPct)
                    .putInt("specialRecoilPct", specialRecoilPct).putInt("specialSpreadPct", specialSpreadPct)
                    .putString("presets", presetsJson)
                    .putBoolean("marcoButtons", marcoButtons).putBoolean("autoUpdate", autoUpdate)
                    .putBoolean("macroFireOn", macroFireOn).putBoolean("macroScopeOn", macroScopeOn)
                    .putBoolean("macroNoRecoilOn", macroNoRecoilOn).putBoolean("macroTrigOn", macroTrigOn)
                    .putBoolean("macroAimOn", macroAimOn).putBoolean("macroTrigLatch", macroTrigLatch)
                    .putInt("macroFireDelayMs", macroFireDelayMs)
                    .putInt("macroNrMs1", macroNrMs1).putInt("macroNrMs2", macroNrMs2).putInt("macroNrMs3", macroNrMs3)
                    .putString("macroProfiles", ensureMacroProfiles().toString())
                    .putBoolean("showGuard", showGuard)
                    .putInt("panelSize", panelSize).putInt("panelScale", panelScale).putInt("panelOpacity", panelOpacity)
                    .putInt("hudIconX", hudIconX).putInt("hudIconY", hudIconY)
                    .apply();
        } catch (Throwable ignored) {}
    }

    private void setupToggleIcon(final FrameLayout root) {
        try {
            hudIcon = new FloatingIconButton(this, new FloatingIconButton.Listener() {
                @Override public void onToggle() { toggleSettingsPanel(); }
                @Override public void onMoved(int x, int y) {}
                @Override public void onDragEnd(int x, int y, int parentW, int parentH, int size) {
                    try {
                        int spanX = Math.max(1, parentW - size);
                        int spanY = Math.max(1, parentH - size);
                        hudIconX = clampInt(Math.round(x * 100f / spanX), 0, 100, hudIconX);
                        hudIconY = clampInt(Math.round(y * 100f / spanY), 0, 100, hudIconY);
                        savePrefs();
                    } catch (Throwable ignored) {}
                }
            });
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(50), dp(50));
            lp.gravity = Gravity.TOP | Gravity.START;
            hudIcon.setLayoutParams(lp);
            hudIcon.setVisibility(View.GONE);
            root.addView(hudIcon);
            root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int w = r - l, h = b - t;
                if (w != lastRootW || h != lastRootH) {
                    lastRootW = w;
                    lastRootH = h;
                    positionHudIcon();
                }
            });
            root.post(this::positionHudIcon);
        } catch (Throwable t) {
            Log.w(TAG, "toggle icon setup failed", t);
        }
    }

    private void positionHudIcon() {
        try {
            if (hudIcon == null || rootView == null || hudIcon.isDragging()) return;
            if (!(hudIcon.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) hudIcon.getLayoutParams();
            int size = hudIcon.getWidth() > 0 ? hudIcon.getWidth() : dp(50);
            int pw = rootView.getWidth(), ph = rootView.getHeight();
            if (pw <= 0 || ph <= 0) return;
            int spanX = Math.max(1, pw - size);
            int spanY = Math.max(1, ph - size);
            int nx = Math.max(0, Math.min(spanX, Math.round(spanX * (hudIconX / 100f))));
            int ny = Math.max(0, Math.min(spanY, Math.round(spanY * (hudIconY / 100f))));
            if (lp.leftMargin != nx || lp.topMargin != ny) {
                lp.leftMargin = nx;
                lp.topMargin = ny;
                hudIcon.setLayoutParams(lp);
            }
        } catch (Throwable ignored) {}
    }

    private void updateToggleIcon() {
        try {
            if (hudIcon == null) return;
            boolean panelVisible = uiWebView != null && uiWebView.getVisibility() == View.VISIBLE;
            boolean guardVisible = guardOverlay != null && guardOverlay.getVisibility() == View.VISIBLE;
            boolean vis = gameUiVisible && !gateVisible && !guardBlocked && !guardVisible;
            hudIcon.setActive(panelVisible);
            hudIcon.setVisibility(vis ? View.VISIBLE : View.GONE);
            if (vis) {
                hudIcon.bringToFront();
                positionHudIcon();
            }
        } catch (Throwable ignored) {}
    }

    private void toggleSettingsPanel() {
        try {
            if (editMode) { exitEditMode(); return; }
            boolean panelVisible = uiWebView != null && uiWebView.getVisibility() == View.VISIBLE;
            if (panelVisible) hideSettingsPanel(); else showSettingsPanel();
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
                boolean en = "en".equals(uiLang);
                String stateTxt = active ? (en ? "ACTIVE" : "ทำงาน") : (checking ? (en ? "checking..." : "กำลังตรวจ...") : (en ? shieldState : "ผิดพลาด"));
                statusBtn.setText((en ? "Shield: " : "โล่: ") + stateTxt);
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
            applyMacroButtons();
            if (editMode) syncEditBar();
            try { Process.setThreadPriority(fpsBoost ? Process.THREAD_PRIORITY_DISPLAY : Process.THREAD_PRIORITY_DEFAULT); } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
    }

    private void clearMacroStates() {
        macroFireHeld = false; macroFireOne = false;
        macroScopeHeld = false; macroScopeOne = false;
        macroNoRecoilHeld = false; macroNoRecoilOne = false;
        macroTrigHeld = false; macroScopeSent = false; macroAimHeld = false;
    }

    private void macroSendConfig() {
        if (!marcoButtons) return;
        mainHandler.post(() -> { try { sendAllConfigs(); } catch (Throwable ignored) {} });
    }

    private static void putMacroDefault(JSONObject all, String id, int x, int y, int s, int a, int c) {
        try {
            JSONObject o = new JSONObject();
            o.put("x", x); o.put("y", y); o.put("s", s); o.put("a", a); o.put("c", c);
            all.put(id, o);
        } catch (Throwable ignored) {}
    }

    private static JSONObject macroDefaults() {
        JSONObject all = new JSONObject();
        putMacroDefault(all, "fire", 88, 58, 58, 92, 0xFF9F2B);
        putMacroDefault(all, "scope", 88, 42, 58, 92, 0x39C8E8);
        putMacroDefault(all, "norecoil", 88, 26, 58, 92, 0xB388FF);
        putMacroDefault(all, "trig", 88, 74, 58, 92, 0xFF5D6C);
        putMacroDefault(all, "aim", 88, 90, 58, 92, 0x0A84FF);
        return all;
    }

    private static JSONObject normalizeMacroProfiles(String raw) {
        JSONObject defs = macroDefaults();
        JSONObject parsed = null;
        if (raw != null && !raw.trim().isEmpty()) {
            try { parsed = new JSONObject(raw); } catch (Throwable ignored) {}
        }
        JSONObject all = new JSONObject();
        String[] ids = { "fire", "scope", "norecoil", "trig", "aim" };
        for (String id : ids) {
            JSONObject d = defs.optJSONObject(id);
            JSONObject src = parsed != null ? parsed.optJSONObject(id) : null;
            int dx = d != null ? d.optInt("x", 88) : 88;
            int dy = d != null ? d.optInt("y", 58) : 58;
            int ds = d != null ? d.optInt("s", 58) : 58;
            int da = d != null ? d.optInt("a", 92) : 92;
            int dc = d != null ? d.optInt("c", 0xFFFFFF) : 0xFFFFFF;
            try {
                JSONObject o = new JSONObject();
                o.put("x", clampInt(src != null ? src.optInt("x", dx) : dx, 0, 100, dx));
                o.put("y", clampInt(src != null ? src.optInt("y", dy) : dy, 0, 100, dy));
                o.put("s", clampInt(src != null ? src.optInt("s", ds) : ds, 40, 100, ds));
                o.put("a", clampInt(src != null ? src.optInt("a", da) : da, 20, 100, da));
                o.put("c", (src != null ? src.optInt("c", dc) : dc) & 0xFFFFFF);
                all.put(id, o);
            } catch (Throwable ignored) {}
        }
        return all;
    }

    private JSONObject ensureMacroProfiles() {
        if (macroProfiles == null) macroProfiles = normalizeMacroProfiles(null);
        return macroProfiles;
    }

    private void applyMacroButtons() {
        applyMacroButton("fire", btnMacroFire, macroFireOn);
        applyMacroButton("scope", btnMacroScope, macroScopeOn);
        applyMacroButton("norecoil", btnMacroNoRecoil, macroNoRecoilOn);
        applyMacroButton("trig", btnMacroTrig, macroTrigOn);
        applyMacroButton("aim", btnMacroAim, macroAimOn);
    }

    private void applyMacroButton(String id, FloatingMacroButton b, boolean enabledOn) {
        if (b == null) return;
        boolean vis = gameUiVisible && marcoButtons && enabledOn;
        b.setVisibility(vis ? View.VISIBLE : View.GONE);
        JSONObject pr = ensureMacroProfiles().optJSONObject(id);
        if (pr == null) return;
        int sizeDp = clampInt(pr.optInt("s", 58), 40, 100, 58);
        int alphaPct = clampInt(pr.optInt("a", 92), 20, 100, 92);
        int xPct = clampInt(pr.optInt("x", 88), 0, 100, 88);
        int yPct = clampInt(pr.optInt("y", 58), 0, 100, 58);
        b.setButtonColor(pr.optInt("c", 0xFFFFFF) & 0xFFFFFF);
        b.setButtonAlpha(alphaPct / 100f);
        b.setButtonSizeDp(sizeDp);
        if ("aim".equals(id)) b.setActiveState(aimOn);
        int sizePx = dp(sizeDp);
        if (!(b.getParent() instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) b.getParent();
        if (!(b.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) b.getLayoutParams();
        boolean changed = lp.width != sizePx || lp.height != sizePx;
        lp.width = sizePx;
        lp.height = sizePx;
        lp.gravity = Gravity.TOP | Gravity.START;
        int pw = parent.getWidth(), ph = parent.getHeight();
        if (pw > 0 && ph > 0) {
            int nx = Math.round(Math.max(0, pw - sizePx) * (xPct / 100f));
            int ny = Math.round(Math.max(0, ph - sizePx) * (yPct / 100f));
            if (lp.leftMargin != nx || lp.topMargin != ny) changed = true;
            lp.leftMargin = nx;
            lp.topMargin = ny;
        }
        if (changed) b.setLayoutParams(lp);
    }

    /** Forwards a hold-drag that started on a macro button into GeckoView so the game camera
     *  keeps rotating while FIRE/TRIG/etc. stay held. */
    private void forwardTouchToGecko(float rawX, float rawY, int action) {
        try {
            if (geckoView == null) return;
            int[] loc = new int[2];
            geckoView.getLocationOnScreen(loc);
            long now = android.os.SystemClock.uptimeMillis();
            if (action == MotionEvent.ACTION_DOWN || gameTouchDownTime == 0L) gameTouchDownTime = now;
            MotionEvent ev = MotionEvent.obtain(gameTouchDownTime, now, action, rawX - loc[0], rawY - loc[1], 0);
            ev.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            geckoView.dispatchTouchEvent(ev);
            ev.recycle();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) gameTouchDownTime = 0L;
        } catch (Throwable ignored) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) gameTouchDownTime = 0L;
        }
    }

    private FloatingMacroButton addMacroButton(final FrameLayout root, final String id, String label) {
        FloatingMacroButton b = new FloatingMacroButton(this, label, 0xFFFFFFFF, new FloatingMacroButton.Listener() {
            @Override public void onHoldChanged(boolean held) {
                if ("fire".equals(id)) macroFireHeld = held;
                else if ("scope".equals(id)) macroScopeHeld = held;
                else if ("norecoil".equals(id)) macroNoRecoilHeld = held;
                else if ("trig".equals(id)) macroTrigHeld = held;
                else if ("aim".equals(id)) macroAimHeld = held;
                macroSendConfig();
            }
            @Override public void onTap() {
                if ("aim".equals(id)) {
                    if (!"macro".equals(aimHold)) toggleAimFromHud();
                    return;
                }
                if ("fire".equals(id)) macroFireOne = true;
                else if ("scope".equals(id)) macroScopeOne = true;
                else if ("norecoil".equals(id)) macroNoRecoilOne = true;
                else return;
                macroSendConfig();
            }
            @Override public void onMoved(int x, int y) {}
            @Override public void onDragEnd(int x, int y, int parentW, int parentH, int size) {
                try {
                    JSONObject pr = ensureMacroProfiles().optJSONObject(id);
                    if (pr == null) return;
                    int spanX = Math.max(1, parentW - size);
                    int spanY = Math.max(1, parentH - size);
                    pr.put("x", clampInt(Math.round(x * 100f / spanX), 0, 100, 88));
                    pr.put("y", clampInt(Math.round(y * 100f / spanY), 0, 100, 58));
                    savePrefs();
                } catch (Throwable ignored) {}
            }
            @Override public void onGameTouch(float rawX, float rawY, int action) {
                forwardTouchToGecko(rawX, rawY, action);
            }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(58), dp(58));
        lp.gravity = Gravity.TOP | Gravity.START;
        b.setLayoutParams(lp);
        root.addView(b);
        return b;
    }

    /** HUD AIM button mirrors the AIM switch on the AIM tab (tap toggles aimOn). */
    private void toggleAimFromHud() {
        aimOn = !aimOn;
        savePrefs();
        updateHud();
        try { sendAllConfigs(); } catch (Throwable ignored) {}
    }

    private void setupMacroButtons(final FrameLayout root) {
        try {
            btnMacroFire = addMacroButton(root, "fire", "FIRE");
            btnMacroScope = addMacroButton(root, "scope", "Q-SCOPE");
            btnMacroNoRecoil = addMacroButton(root, "norecoil", "NORECOIL");
            btnMacroTrig = addMacroButton(root, "trig", "TRIG");
            btnMacroAim = addMacroButton(root, "aim", "AIM");
            buildEditBar(root);
            root.post(this::applyMacroButtons);
        } catch (Throwable t) {
            Log.w(TAG, "macro buttons setup failed", t);
        }
    }

    private void buildEditBar(FrameLayout root) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF21A1C24);
        bg.setCornerRadius(dp(14));
        bg.setStroke(Math.max(1, dp(1)), 0x44FFFFFF);
        bar.setBackground(bg);
        bar.setElevation(dp(10));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView handle = new TextView(this);
        handle.setText("≡");
        handle.setTextSize(14f);
        handle.setTextColor(0x99FFFFFF);
        handle.setPadding(dp(4), dp(2), dp(5), dp(2));
        handle.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    editBarDownX = ev.getRawX();
                    editBarDownY = ev.getRawY();
                    editBarBaseTx = macroEditBar.getTranslationX();
                    editBarBaseTy = macroEditBar.getTranslationY();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float tx = editBarBaseTx + (ev.getRawX() - editBarDownX);
                    float ty = editBarBaseTy + (ev.getRawY() - editBarDownY);
                    if (macroEditBar.getParent() instanceof View) {
                        View par = (View) macroEditBar.getParent();
                        int pw = par.getWidth(), ph = par.getHeight();
                        float bw = macroEditBar.getWidth(), bh = macroEditBar.getHeight();
                        float baseLeft = (pw - bw) / 2f;
                        float baseTop = ph - bh - dp(16);
                        float minTx = -baseLeft + dp(4), maxTx = pw - baseLeft - bw - dp(4);
                        float minTy = -baseTop + dp(4), maxTy = ph - baseTop - bh - dp(4);
                        if (maxTx >= minTx) tx = Math.max(minTx, Math.min(maxTx, tx));
                        if (maxTy >= minTy) ty = Math.max(minTy, Math.min(maxTy, ty));
                    }
                    macroEditBar.setTranslationX(tx);
                    macroEditBar.setTranslationY(ty);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    prefs.edit().putFloat("editBarX", macroEditBar.getTranslationX()).putFloat("editBarY", macroEditBar.getTranslationY()).apply();
                    return true;
            }
            return false;
        });
        top.addView(handle);
        String[] labels = { "FIRE", "Q-SCOPE", "NORECOIL", "TRIG", "AIM" };
        for (int i = 0; i < 5; i++) {
            final String id = MACRO_IDS[i];
            TextView chip = new TextView(this);
            chip.setText(labels[i]);
            chip.setTextSize(10f);
            chip.setTypeface(null, android.graphics.Typeface.BOLD);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(6), dp(5), dp(6), dp(5));
            chip.setSingleLine(true);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.setMarginEnd(dp(3));
            chip.setLayoutParams(clp);
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                macroEditSel = id;
                syncEditBar();
            });
            editChips[i] = chip;
            top.addView(chip);
        }
        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        editDoneBtn = new TextView(this);
        editDoneBtn.setTextSize(10f);
        editDoneBtn.setTypeface(null, android.graphics.Typeface.BOLD);
        editDoneBtn.setGravity(Gravity.CENTER);
        editDoneBtn.setPadding(dp(9), dp(5), dp(9), dp(5));
        editDoneBtn.setSingleLine(true);
        GradientDrawable doneBg = new GradientDrawable();
        doneBg.setColor(0xFF30D158);
        doneBg.setCornerRadius(dp(7));
        editDoneBtn.setBackground(doneBg);
        editDoneBtn.setTextColor(0xFF0A0C10);
        editDoneBtn.setOnClickListener(v -> exitEditMode());
        top.addView(editDoneBtn);
        bar.addView(top);

        LinearLayout sizeRow = new LinearLayout(this);
        sizeRow.setOrientation(LinearLayout.HORIZONTAL);
        sizeRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srlp.topMargin = dp(4);
        sizeRow.setLayoutParams(srlp);
        editSizeLbl = new TextView(this);
        editSizeLbl.setTextSize(10f);
        editSizeLbl.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        editSizeLbl.setTextColor(0xFF32D7FF);
        editSizeLbl.setWidth(dp(94));
        editSizeSeek = new SeekBar(this);
        editSizeSeek.setMax(60);
        try {
            editSizeSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF0A84FF));
            editSizeSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFEAF2FF));
        } catch (Throwable ignored) {}
        sizeRow.addView(editSizeLbl);
        sizeRow.addView(editSizeSeek, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(sizeRow);

        LinearLayout alphaRow = new LinearLayout(this);
        alphaRow.setOrientation(LinearLayout.HORIZONTAL);
        alphaRow.setGravity(Gravity.CENTER_VERTICAL);
        editAlphaLbl = new TextView(this);
        editAlphaLbl.setTextSize(10f);
        editAlphaLbl.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        editAlphaLbl.setTextColor(0xFF32D7FF);
        editAlphaLbl.setWidth(dp(94));
        editAlphaSeek = new SeekBar(this);
        editAlphaSeek.setMax(80);
        try {
            editAlphaSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF0A84FF));
            editAlphaSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFEAF2FF));
        } catch (Throwable ignored) {}
        alphaRow.addView(editAlphaLbl);
        alphaRow.addView(editAlphaSeek, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(alphaRow);

        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER_VERTICAL);
        editColorLbl = new TextView(this);
        editColorLbl.setTextSize(10f);
        editColorLbl.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        editColorLbl.setTextColor(0xFF32D7FF);
        editColorLbl.setWidth(dp(94));
        macroEditSwatch = new View(this);
        macroEditSwatch.setClickable(true);
        View.OnClickListener colorClick = v -> openMacroColorDialog();
        macroEditSwatch.setOnClickListener(colorClick);
        LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(dp(44), dp(24));
        colorRow.addView(editColorLbl);
        colorRow.addView(macroEditSwatch, swlp);
        View swSpacer = new View(this);
        colorRow.addView(swSpacer, new LinearLayout.LayoutParams(0, 1, 1f));
        bar.addView(colorRow);

        editSizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncingEditBar || !fromUser) return;
                try {
                    JSONObject pr = ensureMacroProfiles().optJSONObject(macroEditSel);
                    if (pr == null) return;
                    pr.put("s", clampInt(40 + progress, 40, 100, 58));
                    applyMacroButtons();
                    syncEditBarLabelsOnly();
                } catch (Throwable ignored) {}
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { savePrefs(); }
        });
        editAlphaSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncingEditBar || !fromUser) return;
                try {
                    JSONObject pr = ensureMacroProfiles().optJSONObject(macroEditSel);
                    if (pr == null) return;
                    pr.put("a", clampInt(20 + progress, 20, 100, 92));
                    applyMacroButtons();
                    syncEditBarLabelsOnly();
                } catch (Throwable ignored) {}
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) { savePrefs(); }
        });

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                dp(340), ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(16);
        bar.setLayoutParams(lp);
        bar.setVisibility(View.GONE);
        bar.setTranslationX(prefs.getFloat("editBarX", 0f));
        bar.setTranslationY(prefs.getFloat("editBarY", 0f));
        macroEditBar = bar;
        root.addView(bar);
    }

    private SeekBar makeColorSeek(LinearLayout parent, String label, int val) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(11f);
        tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        tv.setWidth(dp(24));
        SeekBar sb = new SeekBar(this);
        sb.setMax(255);
        sb.setProgress(val);
        try {
            sb.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF0A84FF));
            sb.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFEAF2FF));
        } catch (Throwable ignored) {}
        row.addView(tv);
        row.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row);
        return sb;
    }

    private void openMacroColorDialog() {
        try {
            JSONObject pr = ensureMacroProfiles().optJSONObject(macroEditSel);
            if (pr == null) return;
            int cur = pr.optInt("c", 0xFFFFFF) & 0xFFFFFF;
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(16), dp(8), dp(16), dp(4));
            final SeekBar sr = makeColorSeek(box, "R", (cur >> 16) & 255);
            final SeekBar sg = makeColorSeek(box, "G", (cur >> 8) & 255);
            final SeekBar sb = makeColorSeek(box, "B", cur & 255);
            final View preview = new View(this);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(24));
            plp.topMargin = dp(6);
            preview.setLayoutParams(plp);
            box.addView(preview);
            final Runnable upd = () -> {
                try {
                    int c = ((sr.getProgress() << 16) | (sg.getProgress() << 8) | sb.getProgress()) & 0xFFFFFF;
                    GradientDrawable g = new GradientDrawable();
                    g.setColor(0xFF000000 | c);
                    g.setCornerRadius(dp(6));
                    preview.setBackground(g);
                } catch (Throwable ignored) {}
            };
            SeekBar.OnSeekBarChangeListener l = new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) { upd.run(); }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            };
            sr.setOnSeekBarChangeListener(l);
            sg.setOnSeekBarChangeListener(l);
            sb.setOnSeekBarChangeListener(l);
            upd.run();
            boolean th = !"en".equals(uiLang);
            new AlertDialog.Builder(this)
                    .setTitle(th ? "สีปุ่ม" : "Button color")
                    .setView(box)
                    .setPositiveButton(th ? "ตกลง" : "OK", (d, w) -> {
                        try {
                            int c = ((sr.getProgress() << 16) | (sg.getProgress() << 8) | sb.getProgress()) & 0xFFFFFF;
                            pr.put("c", c);
                            applyMacroButtons();
                            syncEditBar();
                            savePrefs();
                        } catch (Throwable ignored) {}
                    })
                    .setNegativeButton(th ? "ยกเลิก" : "Cancel", null)
                    .show();
        } catch (Throwable ignored) {}
    }

    private void syncEditBarLabelsOnly() {
        try {
            boolean en = "en".equals(uiLang);
            JSONObject pr = ensureMacroProfiles().optJSONObject(macroEditSel);
            if (pr == null) return;
            int sz = clampInt(pr.optInt("s", 58), 40, 100, 58);
            int al = clampInt(pr.optInt("a", 92), 20, 100, 92);
            if (editSizeLbl != null) editSizeLbl.setText((en ? "Size " : "ขนาด ") + sz + "pt");
            if (editAlphaLbl != null) editAlphaLbl.setText((en ? "Opacity " : "ความใส ") + al + "%");
            if (editColorLbl != null) editColorLbl.setText(en ? "Color" : "สีปุ่ม");
            if (editDoneBtn != null) editDoneBtn.setText(en ? "Done ✓" : "เสร็จสิ้น ✓");
        } catch (Throwable ignored) {}
    }

    private void syncEditBar() {
        if (macroEditBar == null) return;
        syncingEditBar = true;
        try {
            boolean en = "en".equals(uiLang);
            boolean[] enabled = { macroFireOn, macroScopeOn, macroNoRecoilOn, macroTrigOn, macroAimOn };
            boolean selEnabled = false;
            for (int i = 0; i < 5; i++) if (enabled[i] && MACRO_IDS[i].equals(macroEditSel)) selEnabled = true;
            if (!selEnabled) {
                for (int i = 0; i < 5; i++) if (enabled[i]) { macroEditSel = MACRO_IDS[i]; break; }
            }
            String[] labels = { "FIRE", "Q-SCOPE", "NORECOIL", "TRIG", "AIM" };
            for (int i = 0; i < 5; i++) {
                TextView chip = editChips[i];
                if (chip == null) continue;
                chip.setText(labels[i]);
                chip.setVisibility(enabled[i] ? View.VISIBLE : View.GONE);
                boolean on = MACRO_IDS[i].equals(macroEditSel);
                GradientDrawable cb = new GradientDrawable();
                cb.setColor(on ? 0xFF0A84FF : 0x1AFFFFFF);
                cb.setCornerRadius(dp(7));
                chip.setBackground(cb);
                chip.setTextColor(on ? 0xFFFFFFFF : 0xFFB4B4BC);
            }
            JSONObject pr = ensureMacroProfiles().optJSONObject(macroEditSel);
            int sz = pr != null ? clampInt(pr.optInt("s", 58), 40, 100, 58) : 58;
            int al = pr != null ? clampInt(pr.optInt("a", 92), 20, 100, 92) : 92;
            int col = pr != null ? (pr.optInt("c", 0xFFFFFF) & 0xFFFFFF) : 0xFFFFFF;
            if (editSizeSeek != null) editSizeSeek.setProgress(sz - 40);
            if (editAlphaSeek != null) editAlphaSeek.setProgress(al - 20);
            if (macroEditSwatch != null) {
                GradientDrawable swb = new GradientDrawable();
                swb.setColor(0xFF000000 | col);
                swb.setCornerRadius(dp(7));
                swb.setStroke(Math.max(1, dp(1)), 0x66FFFFFF);
                macroEditSwatch.setBackground(swb);
            }
            syncEditBarLabelsOnly();
        } catch (Throwable ignored) {}
        syncingEditBar = false;
    }

    private void enterEditMode() {
        try {
            if (!marcoButtons || macroEditBar == null) return;
            if (!(macroFireOn || macroScopeOn || macroNoRecoilOn || macroTrigOn || macroAimOn)) return;
            editMode = true;
            hideSettingsPanel();
            if (btnMacroFire != null) btnMacroFire.setEditMode(true);
            if (btnMacroScope != null) btnMacroScope.setEditMode(true);
            if (btnMacroNoRecoil != null) btnMacroNoRecoil.setEditMode(true);
            if (btnMacroTrig != null) btnMacroTrig.setEditMode(true);
            if (btnMacroAim != null) btnMacroAim.setEditMode(true);
            syncEditBar();
            macroEditBar.setVisibility(View.VISIBLE);
            macroEditBar.bringToFront();
        } catch (Throwable ignored) {}
    }

    private void exitEditMode() {
        try {
            editMode = false;
            if (btnMacroFire != null) btnMacroFire.setEditMode(false);
            if (btnMacroScope != null) btnMacroScope.setEditMode(false);
            if (btnMacroNoRecoil != null) btnMacroNoRecoil.setEditMode(false);
            if (btnMacroTrig != null) btnMacroTrig.setEditMode(false);
            if (btnMacroAim != null) btnMacroAim.setEditMode(false);
            savePrefs();
            if (macroEditBar != null) macroEditBar.setVisibility(View.GONE);
            showSettingsPanel();
        } catch (Throwable ignored) {}
    }

    private void setupLicenseGate(FrameLayout root) {
        try {
            licenseWebView = new WebView(this);
            licenseWebView.setBackgroundColor(0xFF090B12);
            licenseWebView.setVisibility(View.GONE);
            WebSettings ws = licenseWebView.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(false);
            ws.setAllowFileAccess(true);
            ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
            ws.setSupportZoom(false);
            ws.setBuiltInZoomControls(false);
            ws.setDisplayZoomControls(false);
            ws.setUseWideViewPort(false);
            ws.setLoadWithOverviewMode(false);
            ws.setTextZoom(100);
            ws.setMediaPlaybackRequiresUserGesture(true);
            licenseWebView.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) { return true; }
                @Override public void onPageFinished(WebView view, String url) { pushGateState(); }
            });
            gateBridge = new GateBridge();
            licenseWebView.addJavascriptInterface(gateBridge, "PBLic");
            root.addView(licenseWebView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable t) { Log.w(TAG, "license gate setup failed", t); }
    }

    private void setGameUiVisible(boolean visible) {
        gameUiVisible = visible;
        try { if (geckoView != null) geckoView.setVisibility(visible ? View.VISIBLE : View.GONE); } catch (Throwable ignored) {}
        try { if (overlay != null) overlay.setVisibility(visible ? View.VISIBLE : View.GONE); } catch (Throwable ignored) {}
        try { if (shieldBadge != null) shieldBadge.setVisibility(visible && showGuard ? View.VISIBLE : View.GONE); } catch (Throwable ignored) {}
        try { if (!visible && uiWebView != null) uiWebView.setVisibility(View.GONE); } catch (Throwable ignored) {}
        try { if (!visible && macroEditBar != null) macroEditBar.setVisibility(View.GONE); } catch (Throwable ignored) {}
        applyMacroButtons();
        updateToggleIcon();
    }

    private void showLicenseGate() {
        gateVisible = true;
        setGameUiVisible(false);
        try { setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT); } catch (Throwable ignored) {}
        if (licenseWebView != null) {
            licenseWebView.setVisibility(View.VISIBLE);
            licenseWebView.loadUrl("file:///android_asset/pb_ui/license.html");
            licenseWebView.bringToFront();
        }
        if (guardOverlay != null) guardOverlay.setVisibility(View.GONE);
    }

    private int currentVersionCode() {
        try {
            if (Build.VERSION.SDK_INT >= 28) return (int) getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Throwable t) { return 4; }
    }

    private boolean isUpdateForced() {
        if (updateManifest == null) return false;
        int cur = currentVersionCode();
        int vc = updateManifest.optInt("versionCode", 0);
        int minVc = updateManifest.optInt("minVersionCode", 0);
        return (updateManifest.optBoolean("force", false) && vc > cur) || (minVc > cur);
    }

    private boolean hasPendingUpdate() {
        return updateManifest != null && updateManifest.optInt("versionCode", 0) > currentVersionCode();
    }

    private String pendingUpdateVersion() {
        if (updateManifest == null) return "";
        return updateManifest.optString("versionName", String.valueOf(updateManifest.optInt("versionCode", 0)));
    }

    private String buildUpdateStateJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("appVersion", VERSION_LABEL);
            o.put("appVersionCode", currentVersionCode());
            o.put("updAvailable", hasPendingUpdate());
            o.put("updVersion", updateManifest != null ? pendingUpdateVersion() : "");
            o.put("updBusy", downloadBusy);
            o.put("updStatus", updateStatus);
            return o.toString();
        } catch (Throwable t) { return "{}"; }
    }

    private void pushUpdateToWeb() {
        if (uiWebView == null || !uiLoaded) return;
        try {
            uiWebView.evaluateJavascript(
                    "window.PB&&window.PB.setUpdateState&&window.PB.setUpdateState(" + JSONObject.quote(buildUpdateStateJson()) + ")",
                    null);
        } catch (Throwable ignored) {}
    }

    private void pushGateState() {
        if (licenseWebView == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("version", VERSION_LABEL);
            o.put("versionCode", currentVersionCode());
            o.put("checking", checkingUpdate);
            o.put("autoUpdate", autoUpdate);
            o.put("online", gateConfig != null ? gateConfig.optInt("online", 0) : 0);
            JSONObject ann = gateConfig != null ? gateConfig.optJSONObject("announcement") : null;
            o.put("announcement", ann != null ? ann : new JSONObject());
            JSONObject maint = gateConfig != null ? gateConfig.optJSONObject("maintenance") : null;
            o.put("maintenance", maint != null ? maint : new JSONObject());
            o.put("update", updateManifest != null ? updateManifest : JSONObject.NULL);
            o.put("forcedUpdate", isUpdateForced());
            o.put("busy", licenseBusy);
            o.put("downloadBusy", downloadBusy);
            o.put("key", licenseKey.isEmpty() ? LicenseClient.savedKey(this) : licenseKey);
            o.put("status", gateStatus);
            o.put("statusKind", gateStatusKind);
            String state = o.toString();
            licenseWebView.evaluateJavascript("window.PBGate&&window.PBGate.setState(" + JSONObject.quote(state) + ");", null);
        } catch (Throwable ignored) {}
    }

    private void fetchAppConfigAsync(final boolean initial) {
        if (netExecutor == null) return;
        netExecutor.execute(() -> {
            JSONObject cfg = null;
            JSONObject man = null;
            String err = "";
            try { cfg = LicenseClient.fetchAppConfig(MainActivity.this); } catch (Throwable t) { err = t.getMessage() == null ? "network" : t.getMessage(); }
            try { man = UpdateManager.fetchManifest(); } catch (Throwable ignored) {}
            final JSONObject fcfg = cfg, fman = man;
            final String ferr = err;
            mainHandler.post(() -> {
                if (fcfg != null) {
                    gateConfig = fcfg;
                    JSONObject cu = fcfg.optJSONObject("update");
                    if (fman != null) updateManifest = fman;
                    else if (cu != null && cu.optInt("versionCode", 0) > 0) updateManifest = cu;
                    else updateManifest = null;
                }
                checkingUpdate = false;
                boolean wasCheck = gateStatus.startsWith("กำลังตรวจสอบ");
                if (fcfg != null) {
                    boolean hasUpd = hasPendingUpdate();
                    if (hasUpd) {
                        gateStatus = "พบอัปเดต v" + pendingUpdateVersion();
                        gateStatusKind = "info";
                        updateStatus = gateStatus;
                    } else if (wasCheck || initial) {
                        gateStatus = "อัปเดตล่าสุดแล้ว";
                        gateStatusKind = "ok";
                        updateStatus = gateStatus;
                    }
                    if (autoUpdate && !autoUpdateTried && hasUpd && !downloadBusy) {
                        autoUpdateTried = true;
                        startUpdateDownload();
                    }
                } else if (!ferr.isEmpty()) {
                    gateStatus = "โหลดข้อมูลเซิร์ฟเวอร์ไม่ได้: " + ferr;
                    gateStatusKind = "";
                    updateStatus = "ตรวจสอบอัปเดตไม่สำเร็จ";
                }
                pushGateState();
                pushUpdateToWeb();
            });
        });
    }

    private void gateConnect(final String rawKey) {
        final String key = rawKey == null ? "" : rawKey.trim();
        if (licenseBusy) return;
        if (key.isEmpty()) { gateStatus = "กรุณาใส่ License Key"; gateStatusKind = ""; pushGateState(); return; }
        if (gateConfig != null) {
            JSONObject maint = gateConfig.optJSONObject("maintenance");
            if (maint != null && maint.optBoolean("locked", false)) {
                gateStatus = maint.optString("message", "ระบบปิดปรับปรุงชั่วคราว");
                gateStatusKind = "";
                pushGateState();
                return;
            }
        }
        if (isUpdateForced()) { gateStatus = "ต้องอัปเดตแอปก่อนเข้าใช้งาน"; gateStatusKind = ""; pushGateState(); return; }
        licenseBusy = true;
        gateStatus = "กำลังตรวจสอบสิทธิ์...";
        gateStatusKind = "info";
        pushGateState();
        netExecutor.execute(() -> {
            LicenseClient.Result res = LicenseClient.activate(MainActivity.this, key);
            if (!res.ok) {
                final String err = res.reason == null ? "เชื่อมต่อไม่สำเร็จ" : res.reason;
                mainHandler.post(() -> {
                    licenseBusy = false;
                    gateStatus = err;
                    gateStatusKind = "";
                    if (res.httpCode == 423) fetchAppConfigAsync(false);
                    pushGateState();
                });
                return;
            }
            try {
                PayloadVault.loadFromRemote(MainActivity.this, key, LicenseClient.hwid(MainActivity.this));
            } catch (Throwable t) {
                final String err = t.getMessage() == null ? "โหลด payload ไม่สำเร็จ" : t.getMessage();
                mainHandler.post(() -> { licenseBusy = false; gateStatus = err; gateStatusKind = ""; pushGateState(); });
                return;
            }
            final LicenseClient.Result fres = res;
            mainHandler.post(() -> {
                licenseBusy = false;
                licensed = true;
                licenseKey = key;
                licensePlan = fres.plan;
                licenseExpiresAt = fres.expiresAt;
                LicenseClient.saveKey(MainActivity.this, key);
                gateVisible = false;
                gateStatus = "เชื่อมต่อสำเร็จ";
                gateStatusKind = "ok";
                if (licenseWebView != null) licenseWebView.setVisibility(View.GONE);
                setGameUiVisible(true);
                startGameSession();
            });
        });
    }

    private void startGameSession() {
        try { setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE); } catch (Throwable ignored) {}
        showGuardOverlay(false, "กำลังตรวจสอบระบบป้องกัน...", "รอผลตรวจ guard จากเกม");
        refreshGuardPolicyAsync();
        try {
            runtime = ensureRuntime();
            installExtensionThenStart();
        } catch (Throwable t) {
            Log.e(TAG, "startup failed", t);
            createSession();
        }
        startHeartbeat();
    }

    private void refreshGuardPolicyAsync() {
        if (guardPolicyRefreshing) return;
        guardPolicyRefreshing = true;
        netExecutor.execute(() -> {
            GuardPolicyClient.Info info = null;
            try { info = GuardPolicyClient.refresh(MainActivity.this, guardPolicy, 8000); } catch (Throwable ignored) {}
            final GuardPolicyClient.Info finfo = info;
            mainHandler.post(() -> {
                guardPolicyRefreshing = false;
                if (finfo != null) guardPolicy = finfo;
            });
        });
    }

    private void ensureGuardOverlay() {
        if (guardOverlay != null || rootView == null) return;
        FrameLayout ov = new FrameLayout(this);
        ov.setBackgroundColor(0xF2070910);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(26), dp(24), dp(26), dp(24));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF12151F);
        bg.setCornerRadius(dp(18));
        bg.setStroke(Math.max(1, dp(1)), 0x44FFFFFF);
        box.setBackground(bg);
        guardOverlayTitle = new TextView(this);
        guardOverlayTitle.setTextColor(0xFFFFFFFF);
        guardOverlayTitle.setTextSize(18f);
        guardOverlayTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        guardOverlayTitle.setGravity(Gravity.CENTER);
        guardOverlayDetail = new TextView(this);
        guardOverlayDetail.setTextColor(0xFFC7CCD8);
        guardOverlayDetail.setTextSize(12.5f);
        guardOverlayDetail.setGravity(Gravity.CENTER);
        guardOverlayDetail.setPadding(0, dp(10), 0, dp(14));
        guardOverlayBtn = new Button(this);
        guardOverlayBtn.setText("ออกจากเกม");
        guardOverlayBtn.setTextColor(0xFFFFFFFF);
        guardOverlayBtn.setTextSize(13f);
        guardOverlayBtn.setTypeface(null, android.graphics.Typeface.BOLD);
        GradientDrawable bbg = new GradientDrawable();
        bbg.setColor(0xFFFF453A);
        bbg.setCornerRadius(dp(10));
        guardOverlayBtn.setBackground(bbg);
        guardOverlayBtn.setOnClickListener(v -> exitBlockedApp());
        box.addView(guardOverlayTitle);
        box.addView(guardOverlayDetail);
        box.addView(guardOverlayBtn, new LinearLayout.LayoutParams(dp(220), dp(44)));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        box.setLayoutParams(blp);
        ov.addView(box);
        rootView.addView(ov, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        guardOverlay = ov;
    }

    private void showGuardOverlay(boolean blocked, String title, String detail) {
        ensureGuardOverlay();
        if (guardOverlay == null) return;
        guardOverlayBlocked = blocked;
        guardOverlayTitle.setText(title == null ? "" : title);
        guardOverlayDetail.setText(detail == null ? "" : detail);
        guardOverlayDetail.setVisibility(detail == null || detail.isEmpty() ? View.GONE : View.VISIBLE);
        guardOverlayBtn.setVisibility(blocked ? View.VISIBLE : View.GONE);
        guardOverlay.setVisibility(View.VISIBLE);
        guardOverlay.bringToFront();
        updateToggleIcon();
    }

    private void hideGuardOverlay() {
        if (guardOverlay != null) guardOverlay.setVisibility(View.GONE);
        updateToggleIcon();
    }

    private void exitBlockedApp() {
        if (exitingBlocked) return;
        exitingBlocked = true;
        try { if (session != null && session.isOpen()) session.stop(); } catch (Throwable ignored) {}
        try { LicenseClient.sessionEnd(this, licenseKey); } catch (Throwable ignored) {}
        PayloadVault.clear();
        try { finishAndRemoveTask(); } catch (Throwable ignored) { try { finish(); } catch (Throwable ignored2) {} }
        try { android.os.Process.killProcess(android.os.Process.myPid()); } catch (Throwable ignored) {}
    }

    private void blockForGuardMismatch(String file, String sha) {
        if (guardBlocked) return;
        guardBlocked = true;
        guardPassedNow = false;
        hideSettingsPanel();
        try { if (session != null) { session.stop(); try { session.loadUri("about:blank"); } catch (Throwable ignored) {} } } catch (Throwable ignored) {}
        PayloadVault.clear();
        stopHeartbeat();
        try { LicenseClient.sessionEnd(this, licenseKey); } catch (Throwable ignored) {}
        String detail = (file == null ? "" : file) + (sha == null || sha.isEmpty() ? "" : "  •  " + sha.substring(0, Math.min(16, sha.length())));
        showGuardOverlay(true, "ตรวจพบความเข้ากันได้ของโปรแกรมและเซิร์ฟเวอร์เกมไม่ตรงกัน กรุณาแจ้งแอดมินโดยด่วน", detail);
    }

    private void blockForMaintenance(String message) {
        if (guardBlocked) return;
        guardBlocked = true;
        hideSettingsPanel();
        try { if (session != null) session.stop(); } catch (Throwable ignored) {}
        PayloadVault.clear();
        stopHeartbeat();
        showGuardOverlay(true, "ระบบปิดปรับปรุงชั่วคราว", message == null || message.isEmpty() ? "กรุณารอสักครู่แล้วเข้าใหม่" : message);
    }

    private void handleGuardPatched(String file, String sha) {
        GuardPolicyClient.Info pol = guardPolicy;
        if (pol == null) pol = guardPolicy = GuardPolicyClient.loadCached(this);
        final String f = file == null ? "" : file;
        final String s = sha == null ? "" : sha.toLowerCase(Locale.US);
        if (pol != null && f.equalsIgnoreCase(pol.file) && s.equalsIgnoreCase(pol.sha256)) {
            guardPassedNow = true;
            shieldState = "active";
            updateHud();
            pushShieldToWeb();
            hideGuardOverlay();
            sendAllConfigs();
            return;
        }
        final GuardPolicyClient.Info basePol = pol;
        netExecutor.execute(() -> {
            final GuardPolicyClient.Info np = GuardPolicyClient.refresh(MainActivity.this, basePol, 8000);
            mainHandler.post(() -> {
                if (np != null) guardPolicy = np;
                if (np != null && f.equalsIgnoreCase(np.file) && s.equalsIgnoreCase(np.sha256)) {
                    guardPassedNow = true;
                    shieldState = "active";
                    updateHud();
                    pushShieldToWeb();
                    hideGuardOverlay();
                    sendAllConfigs();
                } else {
                    shieldState = "guard_unverified";
                    updateHud();
                    reportGuardAsync(f, s);
                    blockForGuardMismatch(f, s);
                }
            });
        });
    }

    private void reportGuardAsync(final String file, final String sha) {
        netExecutor.execute(() -> { try { LicenseClient.reportGuard(MainActivity.this, licenseKey, file, sha); } catch (Throwable ignored) {} });
    }

    private void startHeartbeat() {
        if (heartbeatRunning) return;
        heartbeatRunning = true;
        mainHandler.postDelayed(heartbeatRunnable, 45000L);
    }

    private void stopHeartbeat() {
        heartbeatRunning = false;
        try { mainHandler.removeCallbacks(heartbeatRunnable); } catch (Throwable ignored) {}
    }

    private final Runnable heartbeatRunnable = new Runnable() {
        @Override public void run() {
            if (!heartbeatRunning || !licensed || guardBlocked) return;
            final String key = licenseKey;
            if (netExecutor != null) netExecutor.execute(() -> {
                LicenseClient.Result r = LicenseClient.heartbeat(MainActivity.this, key);
                mainHandler.post(() -> {
                    if (r.ok) {
                        licensePlan = r.plan;
                        licenseExpiresAt = r.expiresAt;
                        refreshGuardPolicyAsync();
                    } else if (r.httpCode == 423) {
                        blockForMaintenance(r.reason);
                    } else if (r.httpCode == 403) {
                        blockForGuardMismatch("license", r.reason == null ? "" : r.reason);
                    }
                });
            });
            mainHandler.postDelayed(this, 45000L);
        }
    };

    private void checkUpdateNow() {
        if (checkingUpdate) return;
        checkingUpdate = true;
        gateStatus = "กำลังตรวจสอบการอัปเดต...";
        gateStatusKind = "info";
        updateStatus = "กำลังตรวจสอบอัปเดต...";
        pushGateState();
        pushUpdateToWeb();
        fetchAppConfigAsync(false);
    }

    private void startUpdateDownload() {
        if (downloadBusy) return;
        if (!hasPendingUpdate()) { gateStatus = "อัปเดตล่าสุดแล้ว"; gateStatusKind = "info"; updateStatus = "อัปเดตล่าสุดแล้ว"; pushGateState(); pushUpdateToWeb(); return; }
        downloadBusy = true;
        gateStatus = "กำลังดาวน์โหลดอัปเดต...";
        gateStatusKind = "info";
        updateStatus = gateStatus;
        pushGateState();
        pushUpdateToWeb();
        UpdateManager.downloadAndInstall(this, updateManifest, (status, message) -> mainHandler.post(() -> {
            downloadBusy = false;
            gateStatus = message == null ? "" : message;
            gateStatusKind = "installing".equals(status) ? "ok" : ("permission".equals(status) ? "info" : "");
            updateStatus = gateStatus;
            if ("permission".equals(status)) {
                pendingInstallPermission = true;
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
                } catch (Throwable ignored) {}
            } else {
                pendingInstallPermission = false;
            }
            pushGateState();
            pushUpdateToWeb();
        }));
    }

    private final class GateBridge {
        @JavascriptInterface public void connect(final String key) { mainHandler.post(() -> gateConnect(key)); }
        @JavascriptInterface public void checkUpdate() {
            mainHandler.post(MainActivity.this::checkUpdateNow);
        }
        @JavascriptInterface public void downloadUpdate() { mainHandler.post(MainActivity.this::startUpdateDownload); }
        @JavascriptInterface public void clearKey() {
            mainHandler.post(() -> {
                licenseKey = "";
                LicenseClient.saveKey(MainActivity.this, "");
                gateStatus = "ล้าง Key แล้ว";
                gateStatusKind = "info";
                pushGateState();
            });
        }
        @JavascriptInterface public void setAutoUpdate(final boolean on) {
            mainHandler.post(() -> {
                autoUpdate = on;
                prefs.edit().putBoolean("autoUpdate", autoUpdate).apply();
                if (on && !autoUpdateTried) autoUpdateTried = false;
                pushGateState();
            });
        }
        @JavascriptInterface public void openDiscord(final String url) {
            final String u = url == null ? "" : url.trim();
            if (!(u.startsWith("https://discord.gg/") || u.startsWith("https://discord.com/") || u.startsWith("https://discordapp.com/"))) return;
            mainHandler.post(() -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Throwable ignored) {}
            });
        }
        @JavascriptInterface public void exit() { mainHandler.post(() -> { try { finishAndRemoveTask(); } catch (Throwable ignored) { finish(); } }); }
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
            ws.setAllowContentAccess(true);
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
            uiWebView.setWebChromeClient(new WebChromeClient() {
                @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                    try {
                        if (filePathCallback != null) { try { filePathCallback.onReceiveValue(null); } catch (Throwable ignored) {} }
                        filePathCallback = callback;
                        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("*/*");
                        startActivityForResult(Intent.createChooser(intent, "Preset JSON"), REQ_FILE_CHOOSER);
                        return true;
                    } catch (Throwable t) {
                        filePathCallback = null;
                        if (callback != null) { try { callback.onReceiveValue(null); } catch (Throwable ignored) {} }
                        return false;
                    }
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
            o.put("specialReloadPct", specialReloadPct);
            o.put("specialSwapPct", specialSwapPct);
            o.put("specialRecoilPct", specialRecoilPct);
            o.put("specialSpreadPct", specialSpreadPct);
            o.put("presets", presetsJson);
            o.put("marcoButtons", marcoButtons);
            o.put("macroFireOn", macroFireOn);
            o.put("macroScopeOn", macroScopeOn);
            o.put("macroNoRecoilOn", macroNoRecoilOn);
            o.put("macroTrigOn", macroTrigOn);
            o.put("macroAimOn", macroAimOn);
            o.put("macroTrigLatch", macroTrigLatch);
            o.put("macroFireDelayMs", macroFireDelayMs);
            o.put("macroNrMs1", macroNrMs1);
            o.put("macroNrMs2", macroNrMs2);
            o.put("macroNrMs3", macroNrMs3);
            o.put("macroProfiles", ensureMacroProfiles().toString());
            o.put("showGuard", showGuard);
            o.put("panelSize", panelSize);
            o.put("panelScale", panelScale);
            o.put("panelOpacity", panelOpacity);
            o.put("shield", shieldState);
            o.put("appVersion", VERSION_LABEL);
            o.put("appVersionCode", currentVersionCode());
            o.put("updAvailable", hasPendingUpdate());
            o.put("updVersion", updateManifest != null ? pendingUpdateVersion() : "");
            o.put("updBusy", downloadBusy);
            o.put("updStatus", updateStatus);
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
                if (open && uiWebView != null) { try { uiWebView.onResume(); } catch (Throwable ignored) {} uiWebView.setVisibility(View.VISIBLE); updateToggleIcon(); }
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
            updateToggleIcon();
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
        updateToggleIcon();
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
            specialReloadPct = clampInt(o.optInt("specialReloadPct", specialReloadPct), 0, 90, specialReloadPct);
            specialSwapPct = clampInt(o.optInt("specialSwapPct", specialSwapPct), 0, 90, specialSwapPct);
            specialRecoilPct = clampInt(o.optInt("specialRecoilPct", specialRecoilPct), 0, 100, specialRecoilPct);
            specialSpreadPct = clampInt(o.optInt("specialSpreadPct", specialSpreadPct), 0, 100, specialSpreadPct);
            boolean prevMarco = marcoButtons;
            marcoButtons = o.optBoolean("marcoButtons", marcoButtons);
            if (prevMarco != marcoButtons && !marcoButtons) clearMacroStates();
            boolean prevFireOn = macroFireOn, prevScopeOn = macroScopeOn, prevNrOn = macroNoRecoilOn, prevTrigOn = macroTrigOn;
            macroFireOn = o.optBoolean("macroFireOn", macroFireOn);
            macroScopeOn = o.optBoolean("macroScopeOn", macroScopeOn);
            macroNoRecoilOn = o.optBoolean("macroNoRecoilOn", macroNoRecoilOn);
            macroTrigOn = o.optBoolean("macroTrigOn", macroTrigOn);
            if (prevFireOn && !macroFireOn) { macroFireHeld = false; macroFireOne = false; }
            if (prevScopeOn && !macroScopeOn) { macroScopeHeld = false; macroScopeOne = false; }
            if (prevNrOn && !macroNoRecoilOn) { macroNoRecoilHeld = false; macroNoRecoilOne = false; }
            if (prevTrigOn && !macroTrigOn) { macroTrigHeld = false; }
            macroAimOn = o.optBoolean("macroAimOn", macroAimOn);
            if (!macroAimOn) macroAimHeld = false;
            macroTrigLatch = o.optBoolean("macroTrigLatch", macroTrigLatch);
            macroFireDelayMs = clampInt(o.optInt("macroFireDelayMs", macroFireDelayMs), 0, 2000, macroFireDelayMs);
            macroNrMs1 = clampInt(o.optInt("macroNrMs1", macroNrMs1), 1, 500, macroNrMs1);
            macroNrMs2 = clampInt(o.optInt("macroNrMs2", macroNrMs2), 1, 500, macroNrMs2);
            macroNrMs3 = clampInt(o.optInt("macroNrMs3", macroNrMs3), 1, 2000, macroNrMs3);
            String mp = o.optString("macroProfiles", null);
            if (mp != null && mp.trim().startsWith("{")) {
                try { new JSONObject(mp); macroProfiles = normalizeMacroProfiles(mp); } catch (Throwable ignored) {}
            }
            String pr = o.optString("presets", null);
            if (pr != null && pr.length() < 300000) {
                String pt = pr.trim();
                if (pt.startsWith("[")) {
                    try { new org.json.JSONArray(pt); presetsJson = pt; } catch (Throwable ignored) {}
                }
            }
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
            boolean aimBtnActive = marcoButtons && macroAimOn && macroAimHeld;
            boolean aimActive = "always".equals(aimHold)
                    || ("hold".equals(aimHold) && touchHeld)
                    || ("macro".equals(aimHold) && aimBtnActive);
            aim.put("active", aimOn && aimActive);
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
            boolean macroOn = marcoButtons;
            boolean fireAllowed = macroOn && macroFireOn;
            boolean scopeAllowed = macroOn && macroScopeOn;
            boolean nrAllowed = macroOn && macroNoRecoilOn;
            boolean trigAllowed = macroOn && macroTrigOn;
            boolean fireActive = fireAllowed && (macroFireHeld || macroFireOne);
            boolean scopeActive = scopeAllowed && (macroScopeHeld || macroScopeOne);
            boolean nrActive = nrAllowed && (macroNoRecoilHeld || macroNoRecoilOne);
            boolean trigActive = trigAllowed && (macroTrigHeld || macroTrigLatch);
            boolean scopeOff = macroScopeSent && !scopeActive;
            macroScopeSent = scopeActive;
            JSONObject ctrl = new JSONObject();
            ctrl.put("type", "ctrl_config");
            ctrl.put("enabled", anySpecial || fireActive || scopeActive || nrActive || trigActive || scopeOff);
            ctrl.put("fireOn", fireActive);
            ctrl.put("fireOnce", fireAllowed && macroFireOne && !macroFireHeld);
            ctrl.put("fireSwap", true);
            ctrl.put("fireGun", "primary");
            ctrl.put("fireGunDelayMs", macroFireDelayMs);
            ctrl.put("scopeOn", scopeActive);
            ctrl.put("scopeOnce", scopeAllowed && macroScopeOne && !macroScopeHeld);
            ctrl.put("scopeOff", scopeOff);
            ctrl.put("triggerOn", trigActive);
            ctrl.put("trigger", true);
            ctrl.put("noRecoilOn", nrActive);
            ctrl.put("noRecoilOnce", nrAllowed && macroNoRecoilOne && !macroNoRecoilHeld);
            ctrl.put("nrMs1", macroNrMs1);
            ctrl.put("nrMs2", macroNrMs2);
            ctrl.put("nrMs3", macroNrMs3);
            ctrl.put("aimFireOn", false);
            ctrl.put("turboOn", anySpecial);
            ctrl.put("turboReload", specialReload);
            ctrl.put("turboSwitch", specialSwitch);
            ctrl.put("noRecoil", specialNoRecoil);
            ctrl.put("noSpread", specialNoSpread);
            ctrl.put("reloadPct", specialReloadPct);
            ctrl.put("swapPct", specialSwapPct);
            ctrl.put("recoilPct", specialRecoilPct);
            ctrl.put("spreadPct", specialSpreadPct);
            bridge.send(ctrl);
        } catch (Throwable ignored) {}
        updateHud();
    }

    private String buildBootCodeWithIdentity() throws Exception {
        String src = PayloadVault.source();
        JSONObject id = new JSONObject();
        try { id.put("mouseMode", true); } catch (Throwable ignored) {}
        try {
            String hwid = LicenseClient.hwid(this);
            id.put("hwid", hwid);
            int pid = storedDeviceProfileId(hwid);
            if (pid > 0) id.put("profileId", pid);
            id.put("emulator", isX86Abi());
            String abi = "";
            try {
                String[] abis = Build.SUPPORTED_ABIS;
                if (abis != null && abis.length > 0 && abis[0] != null) abi = abis[0];
            } catch (Throwable ignored) {}
            id.put("abi", abi);
            String soc = "";
            if (Build.VERSION.SDK_INT >= 31) {
                try { soc = Build.SOC_MODEL; } catch (Throwable ignored) {}
            }
            id.put("soc", soc == null ? "" : soc);
            id.put("hardware", Build.HARDWARE == null ? "" : Build.HARDWARE);
            id.put("board", Build.BOARD == null ? "" : Build.BOARD);
            id.put("manufacturer", Build.MANUFACTURER == null ? "" : Build.MANUFACTURER);
            id.put("model", Build.MODEL == null ? "" : Build.MODEL);
            id.put("sdk", Build.VERSION.SDK_INT);
            id.put("cores", Runtime.getRuntime().availableProcessors());
            long memMb = 0;
            try {
                ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(mi);
                    memMb = mi.totalMem / (1024L * 1024L);
                }
            } catch (Throwable ignored) {}
            id.put("memMb", memMb);
        } catch (Throwable ignored) {}
        String strict = "\"use strict\";";
        String injected = strict + "globalThis.__pbBootIdentity=" + id.toString() + ";";
        if (src.startsWith(strict)) return injected + src.substring(strict.length());
        return injected + "\n" + src;
    }

    private int storedDeviceProfileId(String hwid) {
        try {
            SharedPreferences sp = getSharedPreferences("pb_boot_identity", MODE_PRIVATE);
            String bound = sp.getString("hwid", "");
            if (hwid == null || hwid.isEmpty() || !hwid.equals(bound)) return 0;
            return sp.getInt("profile_id", 0);
        } catch (Throwable ignored) { return 0; }
    }

    private void rememberDeviceProfile(int id) {
        if (id <= 0) return;
        try {
            String hwid = LicenseClient.hwid(this);
            getSharedPreferences("pb_boot_identity", MODE_PRIVATE).edit()
                .putInt("profile_id", id)
                .putString("hwid", hwid == null ? "" : hwid)
                .apply();
        } catch (Throwable ignored) {}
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
                    String gfile = msg.optString("file", "");
                    String gsha = msg.optString("fullSha", msg.optString("sha", ""));
                    handleGuardPatched(gfile, gsha);
                } else if ("guard_unverified".equals(code) || "guard_pattern_missing".equals(code)) {
                    shieldState = code;
                    updateHud();
                    pushShieldToWeb();
                    String gfile = msg.optString("file", "");
                    String gsha = msg.optString("fullSha", msg.optString("sha", ""));
                    reportGuardAsync(gfile, gsha);
                    blockForGuardMismatch(gfile, gsha);
                } else if ("webrequest_unavailable".equals(code) || "filter_unavailable".equals(code)) {
                    shieldState = code;
                    updateHud();
                    pushShieldToWeb();
                } else if ("page_ready".equals(code)) {
                    sendAllConfigs();
                } else if ("fps_unlock".equals(code) || "fps_unlock_error".equals(code)) {
                    Log.i(TAG, "fps_unlock " + msg.toString());
                } else if ("mobile_bypass_injected".equals(code)) {
                    int pid = msg.optInt("profileId", 0);
                    if (pid > 0) rememberDeviceProfile(pid);
                }
            } else if ("ctrl".equals(type)) {
                boolean changed = false;
                if (msg.optBoolean("onceDone", false)) {
                    if (macroFireOne) { macroFireOne = false; changed = true; }
                    if (macroScopeOne) { macroScopeOne = false; changed = true; }
                }
                if (msg.optBoolean("nrOnceDone", false) && macroNoRecoilOne) {
                    macroNoRecoilOne = false;
                    changed = true;
                }
                if (changed) mainHandler.post(() -> { try { sendAllConfigs(); } catch (Throwable ignored) {} });
            } else if ("pointer".equals(type)) {
                final String op = msg.optString("op", "");
                mainHandler.post(() -> { try { handlePointerOp(op); } catch (Throwable ignored) {} });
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
        public void checkUpdate() {
            mainHandler.post(MainActivity.this::checkUpdateNow);
        }
        @JavascriptInterface
        public void downloadUpdate() {
            mainHandler.post(MainActivity.this::startUpdateDownload);
        }
        @JavascriptInterface
        public void clearBrowserData() {
            mainHandler.post(() -> {
                hideSettingsPanel();
                try { Toast.makeText(MainActivity.this, "en".equals(uiLang) ? "Clearing ALL browser data..." : "กำลังล้างข้อมูล Browser ทั้งหมด...", Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
                clearAllBrowserDataThenLoad(true);
            });
        }
        @JavascriptInterface
        public void closePanel() {
            mainHandler.post(MainActivity.this::hideSettingsPanel);
        }
        @JavascriptInterface
        public void editButtons() {
            mainHandler.post(MainActivity.this::enterEditMode);
        }
        @JavascriptInterface
        public void copyText(final String text) {
            mainHandler.post(() -> {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("preset", text == null ? "" : text));
                } catch (Throwable ignored) {}
            });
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

    private void sendPointerCmds(String... cmds) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", "pointer_cmd");
            JSONArray arr = new JSONArray();
            for (String c : cmds) if (c != null && !c.isEmpty()) arr.put(c);
            if (arr.length() == 0) return;
            o.put("cmds", arr);
            bridge.send(o);
        } catch (Throwable ignored) {}
    }

    private void hidePointerIcon() {
        try { if (geckoView != null) geckoView.setPointerIcon(PointerIcon.getSystemIcon(this, PointerIcon.TYPE_NULL)); } catch (Throwable ignored) {}
    }

    private void restorePointerIcon() {
        try { if (geckoView != null) geckoView.setPointerIcon(PointerIcon.getSystemIcon(this, PointerIcon.TYPE_DEFAULT)); } catch (Throwable ignored) {}
    }

    private void requestPointerCaptureLock() {
        if (geckoView == null) return;
        pointerCaptureWanted = true;
        if (pointerLocked || geckoView.hasPointerCapture()) {
            pointerLocked = true;
            hidePointerIcon();
            sendPointerCmds("l,1");
            return;
        }
        pointerCapturePolls = 0;
        mainHandler.removeCallbacks(pointerCapturePoll);
        try {
            geckoView.requestFocus();
            geckoView.requestPointerCapture();
        } catch (Throwable ignored) {}
        hidePointerIcon();
        mainHandler.postDelayed(pointerCapturePoll, 20);
    }

    private void releasePointerCaptureLock(boolean notifyPage) {
        pointerCaptureWanted = false;
        mainHandler.removeCallbacks(pointerCapturePoll);
        boolean was = pointerLocked;
        pointerLocked = false;
        ptrPendingDx = 0f;
        ptrPendingDy = 0f;
        try { if (geckoView != null && geckoView.hasPointerCapture()) geckoView.releasePointerCapture(); } catch (Throwable ignored) {}
        restorePointerIcon();
        if (notifyPage && was) sendPointerCmds("l,0");
    }

    private void handlePointerOp(String op) {
        if ("lock".equals(op)) requestPointerCaptureLock();
        else if ("unlock".equals(op)) releasePointerCaptureLock(true);
    }

    private void flushPointerMove() {
        int dx = Math.round(ptrPendingDx);
        int dy = Math.round(ptrPendingDy);
        ptrPendingDx = 0f;
        ptrPendingDy = 0f;
        if (dx != 0 || dy != 0) sendPointerCmds("m," + dx + "," + dy);
    }

    private void queuePointerMove(float dx, float dy) {
        ptrPendingDx += dx;
        ptrPendingDy += dy;
        if (!ptrMoveScheduled) {
            ptrMoveScheduled = true;
            try { Choreographer.getInstance().postFrameCallback(ptrMoveFrame); }
            catch (Throwable t) { ptrMoveScheduled = false; flushPointerMove(); }
        }
    }

    private static int pointerButtonIndex(int button) {
        if ((button & MotionEvent.BUTTON_PRIMARY) != 0) return 0;
        if ((button & MotionEvent.BUTTON_SECONDARY) != 0) return 1;
        if ((button & MotionEvent.BUTTON_TERTIARY) != 0) return 2;
        if ((button & MotionEvent.BUTTON_BACK) != 0) return 3;
        if ((button & MotionEvent.BUTTON_FORWARD) != 0) return 4;
        return -1;
    }

    private void handleCapturedPointer(MotionEvent ev) {
        if (ev == null) return;
        int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_HOVER_MOVE:
                queuePointerMove(ev.getX(), ev.getY());
                break;
            case MotionEvent.ACTION_SCROLL: {
                flushPointerMove();
                float v = ev.getAxisValue(MotionEvent.AXIS_VSCROLL);
                if (v > 0f) sendPointerCmds("w,-1");
                else if (v < 0f) sendPointerCmds("w,1");
                break;
            }
            case MotionEvent.ACTION_BUTTON_PRESS:
            case MotionEvent.ACTION_BUTTON_RELEASE: {
                flushPointerMove();
                int idx = pointerButtonIndex(ev.getActionButton());
                if (idx >= 0) sendPointerCmds("b," + idx + "," + (action == MotionEvent.ACTION_BUTTON_PRESS ? 1 : 0));
                break;
            }
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_UP: {
                flushPointerMove();
                int idx = pointerButtonIndex(ev.getButtonState());
                if (idx < 0) idx = 0;
                sendPointerCmds("b," + idx + "," + (action == MotionEvent.ACTION_DOWN ? 1 : 0));
                break;
            }
            default:
                break;
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
        else releasePointerCaptureLock(true);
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
        if (pendingInstallPermission) {
            boolean canInstall = Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls();
            if (canInstall) {
                pendingInstallPermission = false;
                mainHandler.post(this::startUpdateDownload);
            }
        }
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        releasePointerCaptureLock(true);
        clearMaxRefreshRate();
        if (session != null) {
            try { session.setActive(false); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_ESCAPE && event.getAction() == KeyEvent.ACTION_DOWN) {
            if (pointerCaptureWanted || pointerLocked) {
                releasePointerCaptureLock(true);
                return true;
            }
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (guardBlocked) return true;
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
            Display d = null;
            if (Build.VERSION.SDK_INT >= 30) {
                try { d = getDisplay(); } catch (Throwable ignored) {}
            }
            if (d == null && getWindowManager() != null) d = getWindowManager().getDefaultDisplay();
            if (d != null) {
                float rr = d.getRefreshRate();
                if (!(rr > 0f)) {
                    Display.Mode md = d.getMode();
                    if (md != null) rr = md.getRefreshRate();
                }
                if (rr > 0f) return Math.max(30, Math.min(240, Math.round(rr)));
            }
            if (targetRefreshRate > 0f) return Math.max(30, Math.min(240, Math.round(targetRefreshRate)));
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
            try { mainHandler.postDelayed(configSendRunnable, 500); } catch (Throwable ignored) {}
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
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER) {
            ValueCallback<Uri[]> cb = filePathCallback;
            filePathCallback = null;
            if (cb != null) {
                Uri[] res = null;
                if (resultCode == RESULT_OK && data != null && data.getData() != null) res = new Uri[]{ data.getData() };
                try { cb.onReceiveValue(res); } catch (Throwable ignored) {}
            }
        }
    }

    @Override
    protected void onDestroy() {
        clearMaxRefreshRate();
        stopHeartbeat();
        try { LicenseClient.sessionEnd(this, licenseKey); } catch (Throwable ignored) {}
        PayloadVault.clear();
        try { if (licenseWebView != null) { licenseWebView.removeJavascriptInterface("PBLic"); licenseWebView.destroy(); } } catch (Throwable ignored) {}
        licenseWebView = null;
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

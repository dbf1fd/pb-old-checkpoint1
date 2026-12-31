package com.yorur.pbstealthgecko;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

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
import org.mozilla.geckoview.WebRequestError;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Guard + FPS-unlock client: license, signed auto guard, guard patching, refresh-rate unlock. */
public final class MainActivity extends Activity {
    private static final String GAME_URL = "https://shootingpoint.xyz/";
    private static final String EXT_LOCATION = "resource://android/assets/pbgecko_ext/";
    private static final String EXT_ID = "pbgecko@local";
    private static final String NATIVE_APP = "pbgecko";
    public static final String BRAND = "YORUR5R5 PBMTH-v0.4.1 (MOBILE)";
    public static final String VERSION_LABEL = "0.4.1";

    private static final String KEY_PREFS = "pbgecko_key_session";
    private static final String CRASH_PREFS = "pbgecko_crash";
    private static final String UI_PREFS = "pbgecko_ui";

    private static final int BG = 0xFF0E111A;
    private static final int PANEL = 0xEE1C1C20;
    private static final int SURFACE = 0xFF26262C;
    private static final int BORDER = 0x28FFFFFF;
    private static final int TEXT = 0xFFF5F5F7;
    private static final int MUTED = 0xFF98989F;
    private static final int ACCENT = 0xFF0A84FF;
    private static final int ACCENT_LIGHT = 0xFF409CFF;
    private static final int GREEN = 0xFF30D158;
    private static final int DANGER = 0xFFFF453A;

    private static GeckoRuntime sharedRuntime;
    private GeckoRuntime runtime;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String lang = "th";
    private SharedPreferences uiPrefs;

    private FrameLayout rootContainer;
    private FrameLayout contentLayer;
    private View keyGateView;
    private EditText keyInput;
    private TextView keyGateStatusView;

    private FrameLayout gameRoot;
    private GeckoView geckoView;
    private View guardGateView;
    private TextView guardGateTitleView;
    private TextView guardGateBodyView;
    private TextView guardGateDetailView;
    private Button guardGateExitBtn;
    private String guardGateMode = "";
    private int guardGateEpoch = 0;

    private GeckoSession session;
    private GeckoSession authSession;
    private GeckoView authView;
    private FrameLayout authOverlay;
    private WebExtension extension;
    private WebExtension.Port loaderPort;
    private WebExtension.Port bgPort;

    private float targetRefreshRate;
    private final java.util.WeakHashMap<android.view.SurfaceView, Boolean> rateHookedSurfaces =
            new java.util.WeakHashMap<>();

    private boolean inGame;
    private boolean resumed;
    private boolean tickerRunning;
    private boolean sessionOpenRequested;
    private long keyExpiresAt;
    private String keyTail = "";
    private boolean guardPassed;

    private String licenseKey = "";
    private String licensePlan = "";
    private String licenseError = "";
    private long licenseExpiresSec;
    private boolean licenseBusy;
    private long lastHeartbeatAt;
    private long lastGuardRefreshAt;
    private long lastGuardReloadSeq;
    private GuardPolicyClient.Info guardPolicy;
    private String reportedGuardKey = "";

    private String tr(String th, String en) {
        return "en".equals(lang) ? en : th;
    }

    private final Runnable keyTicker = new Runnable() {
        @Override
        public void run() {
            tickerRunning = false;
            if (isFinishing() || isDestroyed()) return;
            updateKeyStatusViews();
            if (inGame && keyExpiresAt > 0 && System.currentTimeMillis() >= keyExpiresAt) {
                handleKeyExpired();
                return;
            }
            if (inGame && resumed && !licenseKey.isEmpty() && !licenseBusy
                    && System.currentTimeMillis() - lastHeartbeatAt >= 60000L) {
                lastHeartbeatAt = System.currentTimeMillis();
                startHeartbeatCheck();
            }
            if (resumed && System.currentTimeMillis() - lastGuardRefreshAt >= 300000L) {
                lastGuardRefreshAt = System.currentTimeMillis();
                refreshGuardPolicyAsync();
            }
            if (resumed) {
                tickerRunning = true;
                mainHandler.postDelayed(this, 1000L);
            }
        }
    };

    private final WebExtension.PortDelegate bgPortDelegate = new WebExtension.PortDelegate() {
        @Override
        public void onPortMessage(Object message, WebExtension.Port port) {
            handleNativeMessage(port, message);
        }

        @Override
        public void onDisconnect(WebExtension.Port port) {
            mainHandler.post(() -> {
                if (loaderPort == port) loaderPort = null;
                if (bgPort == port) bgPort = null;
            });
        }
    };

    private final WebExtension.MessageDelegate bgMessageDelegate = new WebExtension.MessageDelegate() {
        @Override
        public void onConnect(WebExtension.Port port) {
            port.setDelegate(bgPortDelegate);
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    try { port.disconnect(); } catch (Throwable ignored) {}
                    return;
                }
                if (loaderPort != null && port != loaderPort) {
                    bgPort = port;
                    pushGuardPolicy();
                    mainHandler.postDelayed(() -> { if (bgPort == port) pushGuardPolicy(); }, 150L);
                } else {
                    mainHandler.postDelayed(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (port == loaderPort || bgPort != null) return;
                        bgPort = port;
                        pushGuardPolicy();
                        mainHandler.postDelayed(() -> { if (bgPort == port) pushGuardPolicy(); }, 150L);
                    }, 350L);
                }
            });
        }
    };

    private void dropLoaderPort() {
        WebExtension.Port p = loaderPort;
        loaderPort = null;
        if (p != null) {
            try { p.disconnect(); } catch (Throwable ignored) {}
        }
    }

    private void dropBgPort() {
        WebExtension.Port p = bgPort;
        bgPort = null;
        if (p != null) {
            try { p.disconnect(); } catch (Throwable ignored) {}
        }
    }

    private static String buildCrashText(Throwable e, String where) {
        StringBuilder abis = new StringBuilder();
        try {
            for (String a : Build.SUPPORTED_ABIS) {
                if (abis.length() > 0) abis.append(',');
                abis.append(a);
            }
        } catch (Throwable ignored) {}
        StringWriter sw = new StringWriter();
        if (e != null) e.printStackTrace(new PrintWriter(sw));
        return "PBStealthGecko crash report" + System.lineSeparator()
                + "where=" + where + System.lineSeparator()
                + "brand=" + BRAND + System.lineSeparator()
                + "device=" + Build.MANUFACTURER + " " + Build.MODEL + System.lineSeparator()
                + "android=" + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")" + System.lineSeparator()
                + "abis=" + abis + System.lineSeparator()
                + "thread=" + Thread.currentThread().getName() + System.lineSeparator()
                + "time=" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + System.lineSeparator()
                + System.lineSeparator() + sw;
    }

    private void saveCrashReport(String report) {
        try {
            getSharedPreferences(CRASH_PREFS, MODE_PRIVATE).edit().putString("last", report).commit();
        } catch (Throwable ignored) {}
    }

    private void installCrashHandler() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            try {
                saveCrashReport(buildCrashText(e, "uncaught:" + thread.getName()));
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(thread, e);
        });
    }

    private void showCrashReport(String report, boolean retry) {
        try {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackgroundColor(BG);
            box.setPadding(dp(16), dp(16), dp(16), dp(16));

            TextView title = textView("YORUR5R5 PBMTH crash report", 18f, ACCENT_LIGHT, true);
            box.addView(title, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView tv = new TextView(this);
            tv.setText(report);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tv.setTextIsSelectable(true);
            ScrollView sc = new ScrollView(this);
            sc.addView(tv, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            box.addView(sc, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            Button action = button(retry ? tr("ลองอีกครั้ง", "Try again") : tr("ปิด", "Close"),
                    0xFF253142, Color.WHITE, 14f, false);
            action.setOnClickListener(v -> {
                getSharedPreferences(CRASH_PREFS, MODE_PRIVATE).edit().remove("last").apply();
                if (retry) recreate(); else finishAndRemoveTask();
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = dp(10);
            box.addView(action, blp);

            rootContainer = new FrameLayout(this);
            rootContainer.setBackgroundColor(BG);
            contentLayer = new FrameLayout(this);
            rootContainer.addView(contentLayer, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            contentLayer.addView(box, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            setContentView(rootContainer);
            applyImmersive();
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installCrashHandler();
        try {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } catch (Throwable ignored) {}

        String prevCrash = null;
        try {
            prevCrash = getSharedPreferences(CRASH_PREFS, MODE_PRIVATE).getString("last", "");
        } catch (Throwable ignored) {}
        if (prevCrash != null && !prevCrash.isEmpty()) {
            showCrashReport(prevCrash, true);
            return;
        }

        try {
            uiPrefs = getSharedPreferences(UI_PREFS, MODE_PRIVATE);
            lang = uiPrefs.getString("lang", "th");
            if (!"en".equals(lang)) lang = "th";

            getSharedPreferences(KEY_PREFS, MODE_PRIVATE).edit().clear().apply();
            keyExpiresAt = 0L;
            keyTail = "";
            licenseKey = "";
            licensePlan = "";
            licenseExpiresSec = 0L;
            guardPolicy = GuardPolicyClient.loadCached(this);

            rootContainer = new FrameLayout(this);
            rootContainer.setBackgroundColor(BG);
            contentLayer = new FrameLayout(this);
            rootContainer.addView(contentLayer, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            setContentView(rootContainer);
            applyImmersive();

            showKeyGateView();
            refreshGuardPolicyAsync();
        } catch (Throwable t) {
            String report = buildCrashText(t, "startup");
            saveCrashReport(report);
            showCrashReport(report, false);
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

    // ================= FPS / refresh-rate unlock =================

    private void applyMaxRefreshRate() {
        try {
            if (!resumed || !inGame) {
                clearMaxRefreshRate();
                return;
            }
            android.view.Display display = null;
            if (Build.VERSION.SDK_INT >= 30) {
                try { display = getDisplay(); } catch (Throwable ignored) {}
            }
            if (display == null && getWindowManager() != null) {
                display = getWindowManager().getDefaultDisplay();
            }
            if (display == null) return;
            android.view.Display.Mode current = null;
            try { current = display.getMode(); } catch (Throwable ignored) {}
            android.view.Display.Mode best = current;
            float bestRate = current != null ? current.getRefreshRate() : 0f;
            try {
                android.view.Display.Mode[] modes = display.getSupportedModes();
                android.view.Display.Mode bestAny = null, bestSameRes = null;
                float bestAnyRate = 0f, bestSameResRate = 0f;
                if (modes != null) {
                    for (android.view.Display.Mode m : modes) {
                        if (m == null) continue;
                        float r = m.getRefreshRate();
                        boolean sameRes = current != null
                                && m.getPhysicalWidth() == current.getPhysicalWidth()
                                && m.getPhysicalHeight() == current.getPhysicalHeight();
                        if (sameRes && r > bestSameResRate) {
                            bestSameRes = m;
                            bestSameResRate = r;
                        }
                        if (r > bestAnyRate || (r == bestAnyRate && sameRes)) {
                            bestAny = m;
                            bestAnyRate = r;
                        }
                    }
                }
                if (bestSameRes != null) {
                    best = bestSameRes;
                    bestRate = bestSameResRate;
                } else if (bestAny != null) {
                    best = bestAny;
                    bestRate = bestAnyRate;
                }
            } catch (Throwable ignored) {}
            if (bestRate <= 0f) return;
            targetRefreshRate = bestRate;
            boolean lpChanged = false;
            if (best != null) {
                android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                if (lp.preferredDisplayModeId != best.getModeId()
                        || lp.preferredRefreshRate != bestRate) {
                    lp.preferredDisplayModeId = best.getModeId();
                    lp.preferredRefreshRate = bestRate;
                    getWindow().setAttributes(lp);
                    lpChanged = true;
                }
            }
            Log.i("PBS_FPS", "unlock: current=" + (current != null
                    ? current.getPhysicalWidth() + "x" + current.getPhysicalHeight()
                            + "@" + current.getRefreshRate()
                    : "?")
                    + " chosen=" + (best != null
                            ? best.getModeId() + " " + best.getPhysicalWidth() + "x"
                                    + best.getPhysicalHeight() + "@" + best.getRefreshRate()
                            : "?")
                    + " target=" + bestRate + " lpChanged=" + lpChanged);
            applyFrameRateToViewTree(geckoView, bestRate);
        } catch (Throwable t) {
            Log.i("PBS_FPS", "unlock failed: " + t);
        }
    }

    private void refreshFrameRateForState() {
        if (resumed && inGame) applyMaxRefreshRate();
        else clearMaxRefreshRate();
    }

    private void clearMaxRefreshRate() {
        try {
            for (android.view.SurfaceView sv : rateHookedSurfaces.keySet()) {
                if (sv == null) continue;
                try {
                    android.view.SurfaceHolder holder = sv.getHolder();
                    android.view.Surface surface = holder == null ? null : holder.getSurface();
                    if (surface != null && surface.isValid() && Build.VERSION.SDK_INT >= 34) {
                        surface.clearFrameRate();
                    }
                } catch (Throwable ignored) {}
            }
            android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
            if (lp.preferredDisplayModeId != 0 || lp.preferredRefreshRate != 0f) {
                lp.preferredDisplayModeId = 0;
                lp.preferredRefreshRate = 0f;
                getWindow().setAttributes(lp);
                Log.i("PBS_FPS", "clear: window preferred mode reset to default");
            }
        } catch (Throwable ignored) {}
    }

    private void applyFrameRateToViewTree(View v, float rate) {
        if (v == null || rate <= 0f) return;
        applyViewRequestedRate(v, rate);
        if (v instanceof android.view.SurfaceView) {
            hookSurfaceView((android.view.SurfaceView) v, rate);
        } else if (v instanceof android.view.TextureView) {
            applyViewRequestedRate(v, rate);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                applyFrameRateToViewTree(g.getChildAt(i), rate);
            }
        }
    }

    private void applyViewRequestedRate(View v, float rate) {
        if (v == null || rate <= 0f) return;
        if (Build.VERSION.SDK_INT >= 35) {
            try { v.setRequestedFrameRate(rate); } catch (Throwable ignored) {}
        }
    }

    private void hookSurfaceView(final android.view.SurfaceView sv, final float rate) {
        if (sv == null) return;
        try {
            final android.view.SurfaceHolder holder = sv.getHolder();
            if (holder == null) return;
            applySurfaceRate(holder.getSurface(), rate);
            if (rateHookedSurfaces.put(sv, Boolean.TRUE) == null) {
                holder.addCallback(new android.view.SurfaceHolder.Callback() {
                    @Override
                    public void surfaceCreated(android.view.SurfaceHolder h) {
                        applySurfaceRate(h.getSurface(),
                                targetRefreshRate > 0f ? targetRefreshRate : rate);
                    }

                    @Override
                    public void surfaceChanged(android.view.SurfaceHolder h, int format, int w, int hgt) {
                        applySurfaceRate(h.getSurface(),
                                targetRefreshRate > 0f ? targetRefreshRate : rate);
                    }

                    @Override
                    public void surfaceDestroyed(android.view.SurfaceHolder h) {
                    }
                });
            }
        } catch (Throwable ignored) {}
    }

    private void applySurfaceRate(android.view.Surface surface, float rate) {
        if (surface == null || rate <= 0f || !surface.isValid()) return;
        try {
            Log.i("PBS_FPS", "surface.setFrameRate " + rate);
            if (Build.VERSION.SDK_INT >= 31) {
                surface.setFrameRate(rate,
                        android.view.Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                        android.view.Surface.CHANGE_FRAME_RATE_ALWAYS);
            } else if (Build.VERSION.SDK_INT >= 30) {
                surface.setFrameRate(rate,
                        android.view.Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE);
            }
        } catch (Throwable ignored) {}
    }

    // ================= Runtime / UI basics =================

    private static String chromeUa() {
        String model = android.os.Build.MODEL == null ? "K" : android.os.Build.MODEL.replaceAll("[^A-Za-z0-9 _.-]", "").trim();
        if (model.isEmpty()) model = "K";
        String rel = android.os.Build.VERSION.RELEASE == null ? "14" : android.os.Build.VERSION.RELEASE;
        return "Mozilla/5.0 (Linux; Android " + rel + "; " + model + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Mobile Safari/537.36";
    }

    private GeckoRuntime ensureRuntime() {
        if (sharedRuntime == null) {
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
            sharedRuntime = GeckoRuntime.create(getApplicationContext(), settings);
        }
        return sharedRuntime;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    private GradientDrawable roundedBg(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable roundedStroke(int fill, int stroke, float radiusDp) {
        GradientDrawable d = roundedBg(fill, radiusDp);
        d.setStroke(Math.max(1, dp(1f)), stroke);
        return d;
    }

    private TextView textView(String text, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private Button button(String text, int bgColor, int fgColor, float sizeSp, boolean bold) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        b.setTextColor(fgColor);
        if (bold) b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(roundedBg(bgColor, 8f));
        b.setPadding(dp(10), dp(8), dp(10), dp(8));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setStateListAnimator(null);
        return b;
    }

    // ================= License key gate =================

    private View buildKeyGate() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout center = new FrameLayout(this);
        scroll.addView(center, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(16), dp(24), dp(22));
        box.setBackground(roundedStroke(PANEL, BORDER, 18f));
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int boxW = Math.min(dp(400), Math.max(dp(260), screenW - dp(32)));
        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(
                boxW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        center.addView(box, boxLp);
        box.setClickable(true);

        LinearLayout macBar = new LinearLayout(this);
        macBar.setOrientation(LinearLayout.HORIZONTAL);
        macBar.setGravity(Gravity.CENTER_VERTICAL);
        int[] dotColors = {0xFFFF5F56, 0xFFFFBD2E, 0xFF27C93F};
        for (int dc : dotColors) {
            View dot = new View(this);
            dot.setBackground(roundedStroke(dc, dc, 6f));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(10), dp(10));
            dlp.rightMargin = dp(6);
            macBar.addView(dot, dlp);
        }
        TextView barTag = textView("YORUR5R5 Login", 11f, MUTED, true);
        barTag.setGravity(Gravity.END);
        macBar.addView(barTag, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mbLp.bottomMargin = dp(14);
        box.addView(macBar, mbLp);

        ImageView keyLogo = new ImageView(this);
        keyLogo.setImageResource(R.drawable.gamepanel_logo);
        keyLogo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams klLogoLp = new LinearLayout.LayoutParams(dp(72), dp(72));
        klLogoLp.gravity = Gravity.CENTER_HORIZONTAL;
        klLogoLp.bottomMargin = dp(8);
        box.addView(keyLogo, klLogoLp);

        TextView title = textView(BRAND, 18f, TEXT, true);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView sub = textView("shootingpoint(PBMTH)", 12f, GREEN, true);
        sub.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        box.addView(sub, subLp);

        keyGateStatusView = textView(tr("สถานะคีย์: ยังไม่เปิดใช้งาน", "Key status: not activated"), 12.5f, ACCENT_LIGHT, true);
        keyGateStatusView.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(12);
        box.addView(keyGateStatusView, statusLp);

        TextView keyLabel = textView(tr("กรอก License Key", "Enter your license key"), 14f, 0xFFD9E4F2, false);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = dp(18);
        box.addView(keyLabel, klp);

        keyInput = new EditText(this);
        keyInput.setHint(tr("วางคีย์ที่นี่", "License key"));
        keyInput.setHintTextColor(0xFF6F8197);
        keyInput.setTextColor(Color.WHITE);
        keyInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        keyInput.setSingleLine(true);
        keyInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT);
        keyInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        if (Build.VERSION.SDK_INT >= 26) {
            keyInput.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        keyInput.setBackground(roundedStroke(SURFACE, BORDER, 8f));
        keyInput.setPadding(dp(14), dp(11), dp(14), dp(11));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp.topMargin = dp(8);
        box.addView(keyInput, inputLp);

        Button enter = button(tr("เข้าเกม", "Enter game"), ACCENT, Color.WHITE, 16f, true);
        LinearLayout.LayoutParams enterLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        enterLp.topMargin = dp(10);
        enter.setOnClickListener(v -> submitKey());
        box.addView(enter, enterLp);

        Button unban = button(tr("UNBAN BROWSER — ล้างแคช/คุกกี้/ข้อมูลเว็บ",
                "UNBAN BROWSER — clear cache/cookies/site data"), 0xFF253142, 0xFFE6EEF8, 14f, false);
        LinearLayout.LayoutParams unbanLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        unbanLp.topMargin = dp(8);
        unban.setOnClickListener(v -> clearBrowserData());
        box.addView(unban, unbanLp);

        TextView note = textView(tr("ติดต่อ : https://discord.gg/HG4gFGWSXj",
                "Contact : https://discord.gg/HG4gFGWSXj"), 11f, 0xFF7E90A6, false);
        note.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(8);
        box.addView(note, noteLp);

        keyInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitKey();
                return true;
            }
            return false;
        });

        keyGateView = root;
        return root;
    }

    private void showKeyGateView() {
        closeDiscordAuth();
        if (inGame) closeSession();
        inGame = false;
        hideKeyboard(keyInput);
        View gate = buildKeyGate();
        contentLayer.removeAllViews();
        contentLayer.addView(gate, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        updateKeyStatusViews();
        startKeyTicker();
        applyImmersive();
    }

    private void submitKey() {
        String key = keyInput.getText().toString().trim();
        if (key.isEmpty()) {
            Toast.makeText(this, tr("กรุณากรอก License Key ก่อน", "Enter your license key first"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (licenseBusy) return;
        startLicenseCheck(key, true);
    }

    private void startLicenseCheck(String key, boolean activate) {
        if (licenseBusy) return;
        licenseBusy = true;
        licenseError = "";
        setKeyGateBusy(true, tr("กำลังตรวจสอบคีย์กับเซิร์ฟเวอร์...", "Checking license with server..."));
        final String useKey = key.trim();
        new Thread(() -> {
            LicenseClient.Result res = activate
                    ? LicenseClient.activate(this, useKey)
                    : LicenseClient.heartbeat(this, useKey);
            if (res.ok && !AssetVault.isLoaded()) {
                try {
                    AssetVault.loadFromRemote(this, useKey, LicenseClient.hwid(this));
                } catch (Throwable t) {
                    res.ok = false;
                    res.reason = t.getMessage() == null ? "โหลดข้อมูลเกมไม่สำเร็จ" : t.getMessage();
                }
            }
            runOnUiThread(() -> {
                licenseBusy = false;
                if (isFinishing() || isDestroyed()) return;
                if (res.ok) {
                    applyLicenseSuccess(useKey, res);
                } else {
                    licenseError = res.reason == null ? "ตรวจสอบคีย์ไม่สำเร็จ" : res.reason;
                    setKeyGateBusy(false, licenseError);
                    updateKeyStatusViews();
                    Toast.makeText(this, licenseError, Toast.LENGTH_LONG).show();
                }
            });
        }, "license-check").start();
    }

    private void setKeyGateBusy(boolean busy, String message) {
        if (keyGateStatusView != null) {
            keyGateStatusView.setText(message == null ? "" : message);
            keyGateStatusView.setTextColor(licenseError.isEmpty() ? ACCENT_LIGHT : DANGER);
        }
    }

    private void applyLicenseSuccess(String key, LicenseClient.Result res) {
        licenseKey = key;
        licensePlan = res.plan == null ? "" : res.plan;
        licenseExpiresSec = res.expiresAt;
        licenseError = "";
        if (res.expiresAt > 0) keyExpiresAt = res.expiresAt * 1000L;
        String tail = key.length() <= 4 ? key : key.substring(key.length() - 4);
        keyTail = tail;
        getSharedPreferences(KEY_PREFS, MODE_PRIVATE).edit()
                .putString("key", key)
                .putString("plan", licensePlan)
                .putLong("expiresAtSec", licenseExpiresSec)
                .putLong("expiresAtMs", keyExpiresAt)
                .putString("keyTail", keyTail)
                .apply();
        lastHeartbeatAt = System.currentTimeMillis();
        keyInput.setText("");
        hideKeyboard(keyInput);
        keyInput.clearFocus();
        try {
            runtime = ensureRuntime();
        } catch (Throwable t) {
            String report = buildCrashText(t, "gecko-init");
            saveCrashReport(report);
            showCrashReport(report, false);
            return;
        }
        sessionOpenRequested = false;
        showGameScreen();
        clearSiteIdentityThenOpen();
        startGuardRefreshLoop();
    }

    private void hideKeyboard(View v) {
        if (v == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    private long remainingKeyMs() {
        return keyExpiresAt <= 0 ? 0L : Math.max(0L, keyExpiresAt - System.currentTimeMillis());
    }

    private static String formatRemaining(long ms) {
        long totalSec = (ms + 999L) / 1000L;
        long days = totalSec / 86400L;
        long h = (totalSec % 86400L) / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (days > 0) return String.format(Locale.US, "%d:%02d:%02d:%02d", days, h, m, s);
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s);
    }

    private String expiryDateText() {
        if (keyExpiresAt <= 0) return "-";
        return new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(new Date(keyExpiresAt));
    }

    private String planLabel() {
        return licensePlan.isEmpty() ? "" : " • " + licensePlan;
    }

    private void updateKeyStatusViews() {
        long rem = remainingKeyMs();
        String tailLabel = keyTail.isEmpty() ? "" : " ••••" + keyTail;
        if (keyGateStatusView != null) {
            if (!licenseError.isEmpty() && !licenseBusy) {
                keyGateStatusView.setText(licenseError);
                keyGateStatusView.setTextColor(DANGER);
            } else if (licenseBusy) {
                keyGateStatusView.setText(tr("กำลังตรวจสอบคีย์กับเซิร์ฟเวอร์...", "Checking license with server..."));
                keyGateStatusView.setTextColor(ACCENT_LIGHT);
            } else if (keyExpiresAt <= 0 || licenseKey.isEmpty()) {
                keyGateStatusView.setText(tr("สถานะคีย์: ยังไม่เปิดใช้งาน", "Key status: not activated"));
                keyGateStatusView.setTextColor(ACCENT_LIGHT);
            } else if (rem <= 0) {
                keyGateStatusView.setText(tr("สถานะคีย์: หมดอายุ — กรอกคีย์ใหม่", "Key status: expired — enter a new key"));
                keyGateStatusView.setTextColor(DANGER);
            } else {
                keyGateStatusView.setText(tr("สถานะคีย์" + tailLabel + planLabel() + " • เหลือเวลา ",
                        "Key status" + tailLabel + planLabel() + " • remaining ") + formatRemaining(rem));
                keyGateStatusView.setTextColor(GREEN);
            }
        }
    }

    private void startHeartbeatCheck() {
        if (licenseKey.isEmpty() || licenseBusy) return;
        licenseBusy = true;
        final String k = licenseKey;
        new Thread(() -> {
            LicenseClient.Result res = LicenseClient.heartbeat(this, k);
            runOnUiThread(() -> {
                licenseBusy = false;
                if (isFinishing() || isDestroyed()) return;
                if (res.ok) {
                    licensePlan = res.plan == null ? licensePlan : res.plan;
                    if (res.expiresAt > 0) {
                        licenseExpiresSec = res.expiresAt;
                        keyExpiresAt = res.expiresAt * 1000L;
                    }
                    getSharedPreferences(KEY_PREFS, MODE_PRIVATE).edit()
                            .putString("plan", licensePlan)
                            .putLong("expiresAtSec", licenseExpiresSec)
                            .putLong("expiresAtMs", keyExpiresAt)
                            .apply();
                    updateKeyStatusViews();
                } else {
                    handleLicenseLost(res.reason == null ? "เซสชันหมดอายุ กรุณาใส่คีย์ใหม่" : res.reason);
                }
            });
        }, "license-heartbeat").start();
    }

    private void handleLicenseLost(String message) {
        licenseError = message == null ? "เซสชันหมดอายุ กรุณาใส่คีย์ใหม่" : message;
        licenseBusy = false;
        licenseKey = "";
        licensePlan = "";
        keyExpiresAt = 0;
        keyTail = "";
        getSharedPreferences(KEY_PREFS, MODE_PRIVATE).edit()
                .remove("key").remove("plan").remove("expiresAtSec").remove("expiresAtMs").remove("keyTail").apply();
        Toast.makeText(this, licenseError, Toast.LENGTH_LONG).show();
        showKeyGateView();
        if (keyGateStatusView != null) {
            keyGateStatusView.setText(licenseError);
            keyGateStatusView.setTextColor(DANGER);
        }
    }

    private void startKeyTicker() {
        if (tickerRunning || !resumed) return;
        tickerRunning = true;
        mainHandler.removeCallbacks(keyTicker);
        mainHandler.post(keyTicker);
    }

    private void stopKeyTicker() {
        tickerRunning = false;
        mainHandler.removeCallbacks(keyTicker);
    }

    private void handleKeyExpired() {
        if (!inGame && keyExpiresAt <= 0) return;
        handleLicenseLost(tr("คีย์หมดอายุ — กรอกคีย์ใหม่", "Key expired — enter a new key"));
    }

    // ================= Signed auto guard =================

    private void pushGuardPolicy() {
        if (bgPort == null) return;
        try {
            GuardPolicyClient.Info gp = guardPolicy != null ? guardPolicy : new GuardPolicyClient.Info();
            JSONObject o = new JSONObject();
            o.put("type", "guard_policy");
            o.put("file", gp.file == null || gp.file.isEmpty() ? GuardPolicyClient.DEFAULT_FILE : gp.file);
            o.put("sha256", gp.sha256 == null || gp.sha256.isEmpty() ? GuardPolicyClient.DEFAULT_SHA : gp.sha256);
            bgPort.postMessage(o);
        } catch (Throwable ignored) {}
    }

    private void refreshGuardPolicyAsync() {
        final GuardPolicyClient.Info cur = guardPolicy;
        new Thread(() -> {
            GuardPolicyClient.Info fresh = GuardPolicyClient.refresh(this, cur, 7000);
            runOnUiThread(() -> {
                if (fresh == null) return;
                boolean changed = guardPolicy == null || guardPolicy.seq != fresh.seq
                        || !guardPolicy.file.equals(fresh.file) || !guardPolicy.sha256.equals(fresh.sha256);
                guardPolicy = fresh;
                if (changed) pushGuardPolicy();
                if ("blocked".equals(guardGateMode) && inGame && fresh.seq != lastGuardReloadSeq) {
                    lastGuardReloadSeq = fresh.seq;
                    guardGateMode = "checking";
                    showGuardChecking();
                    closeSession();
                    openGameAfterKey();
                }
            });
        }, "guard-policy").start();
    }

    private void reportGuardOnce(String actualFile, String actualSha, String appVersion) {
        if (licenseKey.isEmpty()) return;
        String key = actualFile + "|" + actualSha;
        if (key.equals(reportedGuardKey)) return;
        reportedGuardKey = key;
        final String k = licenseKey;
        new Thread(() -> LicenseClient.reportGuard(this, k, actualFile, actualSha, appVersion), "guard-report").start();
    }

    private void startGuardRefreshLoop() {
        lastGuardRefreshAt = System.currentTimeMillis();
        refreshGuardPolicyAsync();
    }

    // ================= Game screen + guard gate =================

    private void buildGameScreenIfNeeded() {
        if (gameRoot != null) return;
        gameRoot = new FrameLayout(this);
        gameRoot.setBackgroundColor(Color.BLACK);

        geckoView = new GeckoView(this);
        geckoView.setBackgroundColor(Color.BLACK);
        gameRoot.addView(geckoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildGuardGate();
    }

    private void buildGuardGate() {
        if (gameRoot == null || guardGateView != null) return;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setClickable(true);
        root.setFocusable(true);
        root.setOnTouchListener((v, e) -> true);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        box.setBackground(roundedStroke(PANEL, BORDER, 12f));
        box.setClickable(true);

        guardGateTitleView = textView("", 18f, ACCENT_LIGHT, true);
        guardGateTitleView.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(guardGateTitleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        guardGateBodyView = textView("", 14f, 0xFFD9E4F2, false);
        guardGateBodyView.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(12);
        box.addView(guardGateBodyView, blp);

        guardGateDetailView = textView("", 11f, MUTED, false);
        guardGateDetailView.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(10);
        box.addView(guardGateDetailView, dlp);

        guardGateExitBtn = button(tr("ออกจากแอป", "Exit app"), DANGER, Color.WHITE, 15f, true);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(18);
        guardGateExitBtn.setOnClickListener(v -> { try { finishAffinity(); } catch (Throwable ignored) {} });
        box.addView(guardGateExitBtn, elp);

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int boxW = Math.min(dp(420), Math.max(dp(280), screenW - dp(32)));
        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(boxW,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        root.addView(box, boxLp);

        guardGateView = root;
        guardGateView.setVisibility(View.GONE);
        gameRoot.addView(guardGateView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void hideGuardGate() {
        guardGateMode = "allowed";
        guardGateEpoch++;
        if (guardGateView != null) guardGateView.setVisibility(View.GONE);
    }

    private void showGuardChecking() {
        guardGateMode = "checking";
        final int epoch = ++guardGateEpoch;
        if (guardGateView == null) return;
        guardGateTitleView.setText(tr("กำลังตรวจสอบระบบ...", "Preparing system..."));
        guardGateBodyView.setText(tr("กรุณารอสักครู่ — กำลังตรวจสอบความปลอดภัยก่อนเข้าเกม",
                "Please wait — verifying security before play."));
        guardGateDetailView.setText("");
        guardGateDetailView.setVisibility(View.GONE);
        guardGateExitBtn.setVisibility(View.GONE);
        guardGateView.setVisibility(View.VISIBLE);
        guardGateView.bringToFront();
        mainHandler.postDelayed(() -> {
            if (inGame && epoch == guardGateEpoch && "checking".equals(guardGateMode)) {
                blockGuardGate("guard_timeout", "", "");
            }
        }, 30000L);
    }

    private void blockGuardGate(String code, String file, String sha) {
        guardGateMode = "blocked";
        guardGateEpoch++;
        guardPassed = false;
        try { closeSession(); } catch (Throwable ignored) {}
        String title = tr("Guard ไม่ตรง — ถูกบล็อกการเล่น", "Guard mismatch — play blocked");
        String body = tr("ไฟล์ guard ของเกมไม่ตรงกับที่แอปตรวจสอบ จึงบล็อกการเล่น\nกรุณาติดต่อแอดมินเพื่ออัปเดตและรอประกาศ",
                "The game guard does not match what this app verified, so play is blocked.\nPlease contact the admin for an update and wait for their announcement.");
        if ("guard_timeout".equals(code)) {
            title = tr("ตรวจสอบ guard ไม่ทันเวลา — ถูกบล็อกการเล่น", "Guard check failed — play blocked");
            body = tr("ตรวจสอบ guard ไม่สำเร็จในเวลา จึงบล็อกการเล่น\nกรุณาติดต่อแอดมินและรอประกาศ",
                    "The game guard could not be verified in time, so play is blocked.\nPlease contact the admin and wait for their announcement.");
        }
        String detail = tr("Shield: เกมมีการอัปเดต / กรุณาแจ้งแอดมินหรือเปิดเกมใหม่",
                "Shield: Game protection updated / Please notify admin or relaunch the game");
        if (guardGateView != null) {
            guardGateTitleView.setText(title);
            guardGateBodyView.setText(body);
            guardGateDetailView.setText(detail);
            guardGateDetailView.setVisibility(View.VISIBLE);
            guardGateExitBtn.setText(tr("ออกจากแอป", "Exit app"));
            guardGateExitBtn.setVisibility(View.VISIBLE);
            guardGateView.setVisibility(View.VISIBLE);
            guardGateView.bringToFront();
        }
    }

    private void showGameScreen() {
        buildGameScreenIfNeeded();
        contentLayer.removeAllViews();
        if (gameRoot.getParent() != null) {
            ((ViewGroup) gameRoot.getParent()).removeView(gameRoot);
        }
        contentLayer.addView(gameRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        inGame = true;
        applyImmersive();
        showGuardChecking();
        startKeyTicker();
        refreshFrameRateForState();
    }

    private void finishGame() {
        inGame = false;
        hideKeyboard(keyInput);
        clearMaxRefreshRate();
        closeDiscordAuth();
        closeSession();
        finishAndRemoveTask();
    }

    private void confirmCloseGame() {
        new AlertDialog.Builder(this)
                .setTitle(tr("ปิดเกม", "Close game"))
                .setMessage(tr("ปิดเกมและออกจากแอป?", "Close the game and exit the app?"))
                .setPositiveButton(tr("ปิด", "Close"), (d, w) -> finishGame())
                .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
                .show();
    }

    private void ensureExtension(Runnable onReady) {
        if (extension != null) {
            onReady.run();
            return;
        }
        runtime.getWebExtensionController().ensureBuiltIn(EXT_LOCATION, EXT_ID).accept(
                ext -> runOnUiThread(() -> {
                    if (extension == null) {
                        extension = ext;
                        extension.setMessageDelegate(bgMessageDelegate, NATIVE_APP);
                    }
                    onReady.run();
                }),
                err -> runOnUiThread(() ->
                        Toast.makeText(this, "extension error: " + err.getMessage(), Toast.LENGTH_LONG).show())
        );
    }

    private void clearSiteIdentityThenOpen() {
        final Runnable open = () -> {
            if (sessionOpenRequested || !inGame) return;
            sessionOpenRequested = true;
            openGameAfterKey();
        };
        try {
            if (runtime == null) {
                open.run();
                return;
            }
            long flags = StorageController.ClearFlags.COOKIES
                    | StorageController.ClearFlags.DOM_STORAGES
                    | StorageController.ClearFlags.AUTH_SESSIONS;
            runtime.getStorageController().clearDataFromBaseDomain("shootingpoint.xyz", flags).accept(
                    unused -> runOnUiThread(open),
                    err -> runOnUiThread(open)
            );
            mainHandler.postDelayed(open, 5000L);
        } catch (Throwable t) {
            open.run();
        }
    }

    private void openGameAfterKey() {
        if (!inGame) return;
        ensureExtension(() -> {
            if (!inGame) return;
            if (session != null && session.isOpen()) {
                geckoView.setSession(session);
                session.setActive(true);
                geckoView.requestFocus();
                refreshFrameRateForState();
                return;
            }
            createSessionAndLoad();
        });
    }

    private static boolean isShootingPointUri(String url) {
        try {
            String host = Uri.parse(url).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.US);
            return host.equals("shootingpoint.xyz") || host.endsWith(".shootingpoint.xyz");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isDiscordHostUrl(String url) {
        try {
            if (url == null) return false;
            String host = Uri.parse(url).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.US);
            return host.equals("discord.com") || host.endsWith(".discord.com")
                    || host.equals("discordapp.com") || host.endsWith(".discordapp.com");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isDiscordAuthCallbackUri(String url) {
        try {
            Uri u = Uri.parse(url);
            String scheme = u.getScheme();
            if (!"https".equalsIgnoreCase(scheme)) return false;
            String host = u.getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.US);
            if (!host.equals("shootingpoint.xyz") && !host.endsWith(".shootingpoint.xyz")) return false;
            String state = u.getQueryParameter("state");
            if (state == null || state.isEmpty()) return false;
            return u.getQueryParameter("code") != null || u.getQueryParameter("error") != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void openDiscordAuth(String url) {
        Log.i("PBS_DISCORD", "openDiscordAuth: " + url + " overlay=" + (authOverlay != null) + " root=" + (rootContainer != null));
        if (authOverlay != null || rootContainer == null) return;
        final GeckoRuntime rt;
        try {
            rt = ensureRuntime();
        } catch (Throwable t) {
            Log.i("PBS_DISCORD", "ensureRuntime failed: " + t);
            Toast.makeText(this, tr("เปิด Discord ไม่ได้", "Cannot open Discord"), Toast.LENGTH_SHORT).show();
            return;
        }
        FrameLayout ov = new FrameLayout(this);
        ov.setBackgroundColor(Color.BLACK);
        GeckoView gv = new GeckoView(this);
        gv.setBackgroundColor(Color.BLACK);
        ov.addView(gv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Button close = new Button(this);
        close.setText(tr("ปิด", "Close"));
        close.setTextSize(12f);
        close.setAllCaps(false);
        close.setTextColor(Color.WHITE);
        close.setBackgroundColor(0x99000000);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(68f), dp(38f), Gravity.TOP | Gravity.END);
        clp.setMargins(0, dp(10f), dp(10f), 0);
        ov.addView(close, clp);
        close.setOnClickListener(v -> closeDiscordAuth());

        GeckoSessionSettings ss = new GeckoSessionSettings();
        ss.setUseTrackingProtection(false);
        ss.setAllowJavascript(true);
        ss.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
        ss.setUserAgentOverride(chromeUa());
        ss.setViewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE);
        ss.setDisplayMode(GeckoSessionSettings.DISPLAY_MODE_MINIMAL_UI);
        final GeckoSession as = new GeckoSession(ss);
        installPromptDelegate(as);
        as.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public GeckoResult<String> onLoadError(GeckoSession session, String uri, WebRequestError error) {
                Log.i("PBS_DISCORD", "overlay error: " + uri + " code=" + (error != null ? error.code : "?"));
                return null;
            }

            @Override
            public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession session, LoadRequest request) {
                final String uri = request != null ? request.uri : null;
                if (uri == null) return null;
                if (isDiscordAuthCallbackUri(uri)) {
                    Log.i("PBS_DISCORD", "overlay callback: " + uri);
                    mainHandler.post(() -> finishDiscordAuth(uri));
                    return GeckoResult.deny();
                }
                Log.i("PBS_DISCORD", "overlay load: " + uri);
                return null;
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession session, String uri) {
                Log.i("PBS_DISCORD", "overlay onNewSession: " + uri);
                if (isDiscordAuthCallbackUri(uri)) {
                    mainHandler.post(() -> finishDiscordAuth(uri));
                } else if (uri != null) {
                    mainHandler.post(() -> {
                        try { as.loadUri(uri); } catch (Throwable ignored) {}
                    });
                }
                return GeckoResult.fromValue((GeckoSession) null);
            }
        });

        authOverlay = ov;
        authView = gv;
        authSession = as;
        rootContainer.addView(ov, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ov.bringToFront();
        try {
            as.open(rt);
            gv.setSession(as);
            as.setActive(true);
            as.loadUri(url);
            Log.i("PBS_DISCORD", "overlay loaded");
        } catch (Throwable t) {
            Log.i("PBS_DISCORD", "overlay open/load failed: " + t);
            Toast.makeText(this, tr("เปิด Discord ไม่ได้", "Cannot open Discord"), Toast.LENGTH_SHORT).show();
            closeDiscordAuth();
        }
    }

    private void finishDiscordAuth(String callbackUrl) {
        Log.i("PBS_DISCORD", "finishDiscordAuth: " + callbackUrl + " overlay=" + (authOverlay != null));
        if (authOverlay == null) return;
        closeDiscordAuth();
        if (callbackUrl != null && session != null) {
            try { session.loadUri(callbackUrl); } catch (Throwable ignored) {}
        }
    }

    private void closeDiscordAuth() {
        GeckoView gv = authView;
        GeckoSession as = authSession;
        FrameLayout ov = authOverlay;
        authView = null;
        authSession = null;
        authOverlay = null;
        if (gv != null) {
            try {
                GeckoSession released = gv.releaseSession();
                if (released != null) released.close();
            } catch (Throwable ignored) {}
            try { gv.setSession(null); } catch (Throwable ignored) {}
        }
        if (as != null) {
            try { as.setActive(false); } catch (Throwable ignored) {}
            try { if (as.isOpen()) as.close(); } catch (Throwable ignored) {}
        }
        if (ov != null && ov.getParent() instanceof ViewGroup) {
            ((ViewGroup) ov.getParent()).removeView(ov);
        }
    }

    private void createSessionAndLoad() {
        if (geckoView == null) buildGameScreenIfNeeded();

        GeckoSessionSettings ss = new GeckoSessionSettings();
        ss.setUseTrackingProtection(false);
        ss.setSuspendMediaWhenInactive(false);
        ss.setAllowJavascript(true);
        ss.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
        ss.setUserAgentOverride(chromeUa());
        ss.setViewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE);
        ss.setDisplayMode(GeckoSessionSettings.DISPLAY_MODE_MINIMAL_UI);

        GeckoSession s = new GeckoSession(ss);
        s.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override
            public void onFullScreen(GeckoSession session, boolean fullScreen) {
                applyImmersive();
            }
        });
        s.setProgressDelegate(new GeckoSession.ProgressDelegate() {
            @Override
            public void onPageStart(GeckoSession session, String url) {
                if (isDiscordHostUrl(url)) {
                    Log.i("PBS_DISCORD", "main onPageStart escaped to discord: " + url);
                    final String du = url;
                    mainHandler.post(() -> {
                        openDiscordAuth(du);
                        try {
                            if (session != null) session.loadUri(GAME_URL);
                        } catch (Throwable ignored) {}
                    });
                    return;
                }
                if (!isShootingPointUri(url)) return;
                mainHandler.post(() -> {
                    guardPassed = false;
                    showGuardChecking();
                });
            }
        });

        s.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession session, LoadRequest request) {
                final String uri = request != null ? request.uri : null;
                if (uri != null && isDiscordHostUrl(uri)) {
                    Log.i("PBS_DISCORD", "main onLoadRequest intercept: " + uri);
                    mainHandler.post(() -> openDiscordAuth(uri));
                    return GeckoResult.deny();
                }
                return null;
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession session, String uri) {
                if (uri != null && isDiscordHostUrl(uri)) {
                    Log.i("PBS_DISCORD", "main onNewSession intercept: " + uri);
                    mainHandler.post(() -> openDiscordAuth(uri));
                }
                return null;
            }
        });

        session = s;
        installPromptDelegate(s);
        session.open(runtime);
        geckoView.setSession(session);
        try {
            session.setActive(true);
            geckoView.requestFocus();
        } catch (Throwable ignored) {}
        session.loadUri(GAME_URL);
        refreshFrameRateForState();
    }

    private void closeSession() {
        clearMaxRefreshRate();
        if (geckoView != null) {
            try {
                GeckoSession released = geckoView.releaseSession();
                if (released != null) released.close();
            } catch (Throwable ignored) {}
            try { geckoView.setSession(null); } catch (Throwable ignored) {}
        }
        if (session != null) {
            try { if (session.isOpen()) session.close(); } catch (Throwable ignored) {}
            session = null;
        }
        guardPassed = false;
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
            Log.i("PBS_SELECT", "choice prompt type=" + prompt.type + " n=" + flat.size()
                    + " title=" + (prompt.title == null ? "" : prompt.title));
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
                b.setPositiveButton(tr("ตกลง", "OK"), (d, w) -> {
                    java.util.List<String> ids = new java.util.ArrayList<>();
                    for (int i = 0; i < choices.length; i++) if (picked[i]) ids.add(choices[i].id);
                    result.complete(prompt.confirm(ids.toArray(new String[0])));
                });
                b.setNegativeButton(tr("ยกเลิก", "Cancel"), (d, w) -> result.complete(prompt.dismiss()));
            } else {
                b.setSingleChoiceItems(labels, checked, (d, which) -> {
                    result.complete(prompt.confirm(choices[which]));
                    d.dismiss();
                });
                b.setNegativeButton(tr("ยกเลิก", "Cancel"), (d, w) -> result.complete(prompt.dismiss()));
            }
            AlertDialog dlg = b.create();
            dlg.setOnCancelListener(d -> {
                if (!prompt.isComplete()) result.complete(prompt.dismiss());
            });
            dlg.show();
        } catch (Throwable t) {
            Log.i("PBS_SELECT", "choice prompt failed: " + t);
            try {
                if (!prompt.isComplete()) result.complete(prompt.dismiss());
            } catch (Throwable ignored) {}
        }
        return result;
    }

    private void handleNativeMessage(final WebExtension.Port port, Object message) {
        JSONObject obj = null;
        try {
            if (message instanceof JSONObject) obj = (JSONObject) message;
            else if (message instanceof String) obj = new JSONObject((String) message);
        } catch (Throwable ignored) {}
        if (obj == null) return;
        final JSONObject m = obj;

        mainHandler.post(() -> {
            String type = m.optString("type", "");
            if ("pb_boot".equals(type)) {
                loaderPort = port;
                if (bgPort == port) bgPort = null;
                try {
                    JSONObject reply = new JSONObject();
                    reply.put("type", "pb_boot");
                    reply.put("code", AssetVault.backgroundSource(this));
                    port.postMessage(reply);
                } catch (Throwable t) {
                    Toast.makeText(this, tr("เริ่มระบบไม่สำเร็จ กรุณาเปิดแอปใหม่", "Init failed, please relaunch"), Toast.LENGTH_LONG).show();
                }
                return;
            }
            if ("pb_hello".equals(type)) {
                loaderPort = port;
                if (bgPort == port) bgPort = null;
                try {
                    JSONObject reply = new JSONObject();
                    reply.put("type", "pb_hello_ack");
                    port.postMessage(reply);
                } catch (Throwable ignored) {}
                return;
            }
            if (port == loaderPort) return;
            if (bgPort == null || port != bgPort) return;
            if ("guard_policy_refresh".equals(type)) {
                refreshGuardPolicyAsync();
                return;
            }
            if ("status".equals(type)) {
                String code = m.optString("code", "");
                String file = m.optString("file", "");
                String sha = m.optString("sha", "");
                if (code.startsWith("guard_") || code.startsWith("filter_") || code.startsWith("webrequest_")) {
                    boolean patched = "guard_patched".equals(code);
                    guardPassed = patched;
                    if (patched) {
                        hideGuardGate();
                    } else {
                        String fullSha = m.optString("fullSha", sha);
                        if ("guard_unverified".equals(code) || "guard_pattern_missing".equals(code)) {
                            refreshGuardPolicyAsync();
                            reportGuardOnce(file, fullSha, VERSION_LABEL);
                        }
                        blockGuardGate(code, file, fullSha);
                    }
                }
            }
        });
    }

    private void clearBrowserData() {
        if (runtime == null) {
            try {
                runtime = ensureRuntime();
            } catch (Throwable t) {
                String report = buildCrashText(t, "gecko-init");
                saveCrashReport(report);
                showCrashReport(report, false);
                return;
            }
        }
        Toast.makeText(this, tr("กำลังล้างแคช/คุกกี้/ข้อมูลเว็บ...", "Clearing cache/cookies/site data..."), Toast.LENGTH_SHORT).show();
        runtime.getStorageController().clearData(StorageController.ClearFlags.ALL).accept(
                unused -> runOnUiThread(() -> {
                    Toast.makeText(this, tr("ล้างข้อมูลเบราว์เซอร์แล้ว", "Browser data cleared"), Toast.LENGTH_SHORT).show();
                    guardPassed = false;
                }),
                err -> runOnUiThread(() ->
                        Toast.makeText(this, "clear data failed: " + err.getMessage(), Toast.LENGTH_LONG).show())
        );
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
        if (hasFocus && resumed && inGame) refreshFrameRateForState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        applyImmersive();
        if (session != null && inGame) {
            try { session.setActive(true); } catch (Throwable ignored) {}
        }
        if (authSession != null) {
            try { authSession.setActive(true); } catch (Throwable ignored) {}
        }
        updateKeyStatusViews();
        startKeyTicker();
        pushGuardPolicy();
        refreshFrameRateForState();
    }

    @Override
    protected void onPause() {
        resumed = false;
        clearMaxRefreshRate();
        stopKeyTicker();
        if (session != null) {
            try { session.setActive(false); } catch (Throwable ignored) {}
        }
        if (authSession != null) {
            try { authSession.setActive(false); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                onBackPressed();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (authOverlay != null) {
            closeDiscordAuth();
            return;
        }
        if (inGame) {
            finishGame();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        stopKeyTicker();
        clearMaxRefreshRate();
        closeDiscordAuth();
        closeSession();
        dropBgPort();
        dropLoaderPort();
        super.onDestroy();
    }
}

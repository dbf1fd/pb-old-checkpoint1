package com.yorur.pbstealthgecko;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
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
import android.widget.SeekBar;
import android.widget.Switch;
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

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

public final class MainActivity extends Activity {
    private static final String GAME_URL = "https://shootingpoint.xyz/";
    private static final String EXT_LOCATION = "resource://android/assets/pbgecko_ext/";
    private static final String EXT_ID = "pbgecko@local";
    private static final String NATIVE_APP = "pbgecko";
    public static final String BRAND = "YORUR5R5 PBMTH-v0.3.36 (MOBILE)";
    public static final String VERSION_LABEL = "0.3.36";

    private static final int MODE_NONE = 0;
    private static final int MODE_MENU = 1;

    private static final int TAB_ASSIST = 0;
    private static final int TAB_DISPLAY = 1;
    private static final int TAB_BUTTONS = 2;
    private static final int TAB_INFO = 3;
    private static final int TAB_COUNT = 4;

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

    private static final String[] PANEL_COLOR_NAMES_TH = {"เทาเข้ม macOS (ค่าเริ่มต้น)", "ดำ", "เทาถ่าน", "เขียวเข้ม", "ม่วงเข้ม"};
    private static final String[] PANEL_COLOR_NAMES_EN = {"macOS Dark Gray (default)", "Black", "Slate", "Dark green", "Dark purple"};
    private static final int[] PANEL_COLOR_VALUES = {0xFF1C1C20, 0xFF0A0A0A, 0xFF1E293B, 0xFF0F2A22, 0xFF241633};
    private static final String[] PANEL_SIZE_NAMES_TH = {"เล็ก (ค่าเริ่มต้น)", "กลาง", "ใหญ่"};
    private static final String[] PANEL_SIZE_NAMES_EN = {"Small (default)", "Medium", "Large"};
    private static final int[][] PANEL_SIZE_DP = {{330, 300}, {356, 328}, {400, 360}};

    // shortcut: local cache of the signed guard-policy token; server validates the key each heartbeat.
    private static final String KEY_PREFS = "pbgecko_key_session";
    private static final String CRASH_PREFS = "pbgecko_crash";

    private static final String UI_PREFS = "pbgecko_ui";
    private static final String POS_PREFS = "pbgecko_positions";

    private static GeckoRuntime sharedRuntime;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private GeckoRuntime runtime;
    private EspSettings settings;
    private SharedPreferences uiPrefs;
    private SharedPreferences posPrefs;
    private String lang = "th";

    private FrameLayout rootContainer;
    private FrameLayout contentLayer;
    private View keyGateView;
    private EditText keyInput;
    private TextView keyGateStatusView;

    private FrameLayout gameRoot;
    private GeckoView geckoView;
    private EspOverlayView overlay;
    private FloatingControlView gearFab;
    private float targetRefreshRate;
    private final java.util.WeakHashMap<android.view.SurfaceView, Boolean> rateHookedSurfaces =
            new java.util.WeakHashMap<>();
    private FloatingControlView fireFab, trigFab, scopeFab, noRecoilFab;
    private LinearLayout buttonEditBar;
    private FrameLayout.LayoutParams buttonEditBarLp;
    private boolean buttonEditMode;
    private String editSelected = "fire";
    private int editSnapFireSize, editSnapFireOpacity, editSnapTrigSize, editSnapTrigOpacity,
            editSnapScopeSize, editSnapScopeOpacity, editSnapNoRecoilSize, editSnapNoRecoilOpacity;
    private final java.util.List<FloatingControlView> editFabs = new java.util.ArrayList<>();
    private final java.util.List<int[]> editStarts = new java.util.ArrayList<>();
    private FrameLayout modalLayer;
    private int modalMode = MODE_NONE;
    private int selectedTab = TAB_ASSIST;

    private LinearLayout menuPanel;
    private FrameLayout.LayoutParams menuPanelLp;
    private int panelPosX, panelPosY;
    private TextView menuKeyStatusView;
    private TextView menuKeyTimeView;

    private GeckoSession session;
    private GeckoSession authSession;
    private GeckoView authView;
    private FrameLayout authOverlay;
    private WebExtension extension;
    private WebExtension.Port bgPort;

    private boolean inGame;
    private boolean resumed;
    private boolean tickerRunning;
    private long keyExpiresAt;
    private String keyTail = "";
    private String guardStatus = "Shield: กำลังตรวจสอบ...";
    private boolean guardPassed;
    private View guardGateView;
    private TextView guardGateTitleView, guardGateBodyView, guardGateDetailView;
    private Button guardGateExitBtn;
    private String guardGateMode = "";
    private int guardGateEpoch = 0;
    private boolean fireHeld, trigHeld, scopeHeld, noRecoilHeld;
    private boolean fireOneShot, scopeOneShot, noRecoilOneShot;
    private boolean scopeActiveSent;
    private Runnable fireOnceTimeout, scopeOnceTimeout, noRecoilOnceTimeout;
    private static final long TAP_MAX_MS = 260L;
    private static final long ONCE_FALLBACK_MS = 3500L;
    private String lastCtrlConfig = "";
    private String licenseKey = "", licensePlan = "", licenseError = "";
    private long licenseExpiresSec;
    private boolean licenseBusy;
    private long lastHeartbeatAt;
    private long lastGuardRefreshAt;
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
                if (bgPort == port) {
                    bgPort = null;
                    lastCtrlConfig = "";
                }
            });
        }
    };

    private final WebExtension.MessageDelegate bgMessageDelegate = new WebExtension.MessageDelegate() {
        @Override
        public void onConnect(WebExtension.Port port) {
            port.setDelegate(bgPortDelegate);
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    try {
                        port.disconnect();
                    } catch (Throwable ignored) {
                    }
                    return;
                }
                bgPort = port;
                lastCtrlConfig = "";
                pushGuardPolicy();
                pushCtrlConfig(true);
            });
        }
    };

    // Main thread only: bgPort is confined to mainHandler so Gecko callbacks cannot race pushes.
    private void dropBgPort() {
        WebExtension.Port port = bgPort;
        bgPort = null;
        lastCtrlConfig = "";
        if (port != null) {
            try {
                port.disconnect();
            } catch (Throwable ignored) {
            }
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
            settings = EspSettings.load(this);
            uiPrefs = getSharedPreferences(UI_PREFS, MODE_PRIVATE);
            posPrefs = getSharedPreferences(POS_PREFS, MODE_PRIVATE);
            lang = uiPrefs.getString("lang", "th");
            if (!"en".equals(lang)) lang = "th";

            // Always require a key on every fresh launch: cached key sessions are cleared.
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
            String[] abis = Build.SUPPORTED_ABIS;
            if (abis != null && abis.length > 0 && abis[0] != null) {
                return abis[0].toLowerCase().startsWith("x86");
            }
        } catch (Throwable ignored) {
        }
        return false;
    }


    /** Asks Android for the display's native maximum refresh rate (Android 11+ keeps apps at
     *  60 Hz unless requested). Two levers: window preferredDisplayModeId/preferredRefreshRate
     *  and Surface.setFrameRate on the GeckoView SurfaceView, re-applied on surface change. */
    private void applyMaxRefreshRate() {
        try {
            if (!resumed || !inGame) {
                clearMaxRefreshRate();
                return;
            }
            if (settings != null && !settings.unlockHighRefresh) {
                clearMaxRefreshRate();
                return;
            }
            android.view.Display display = null;
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    display = getDisplay();
                } catch (Throwable ignored) {
                }
            }
            if (display == null && getWindowManager() != null) {
                display = getWindowManager().getDefaultDisplay();
            }
            if (display == null) return;
            android.view.Display.Mode current = null;
            try {
                current = display.getMode();
            } catch (Throwable ignored) {
            }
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
                // Prefer the highest refresh mode at the window's current resolution: switching
                // to a different-resolution mode can make the panel reject the request.
                if (bestSameRes != null) {
                    best = bestSameRes;
                    bestRate = bestSameResRate;
                } else if (bestAny != null) {
                    best = bestAny;
                    bestRate = bestAnyRate;
                }
            } catch (Throwable ignored) {
            }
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
            if (overlay != null) applyViewRequestedRate(overlay, bestRate);
            if (gearFab != null) applyViewRequestedRate(gearFab, bestRate);
        } catch (Throwable t) {
            Log.i("PBS_FPS", "unlock failed: " + t);
        }
    }

    /** Applies the refresh-rate policy only while the game is actually in the foreground. */
    private void refreshFrameRateForState() {
        if (resumed && inGame) applyMaxRefreshRate();
        else clearMaxRefreshRate();
    }

    /** Drops the high-refresh request (pause / setting OFF): restore the system default rate. */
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
                } catch (Throwable ignored) {
                }
            }
            android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
            if (lp.preferredDisplayModeId != 0 || lp.preferredRefreshRate != 0f) {
                lp.preferredDisplayModeId = 0;
                lp.preferredRefreshRate = 0f;
                getWindow().setAttributes(lp);
                Log.i("PBS_FPS", "clear: window preferred mode reset to default");
            }
        } catch (Throwable ignored) {
        }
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
            try {
                v.setRequestedFrameRate(rate);
            } catch (Throwable ignored) {
            }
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
                        if (settings != null && !settings.unlockHighRefresh) return;
                        applySurfaceRate(h.getSurface(),
                                targetRefreshRate > 0f ? targetRefreshRate : rate);
                    }

                    @Override
                    public void surfaceChanged(android.view.SurfaceHolder h, int format, int w, int hgt) {
                        if (settings != null && !settings.unlockHighRefresh) return;
                        applySurfaceRate(h.getSurface(),
                                targetRefreshRate > 0f ? targetRefreshRate : rate);
                    }

                    @Override
                    public void surfaceDestroyed(android.view.SurfaceHolder h) {
                    }
                });
            }
        } catch (Throwable ignored) {
        }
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
        } catch (Throwable ignored) {
        }
    }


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
            if (isX86Abi()) {
                // BlueStacks/x86 emulators: hardware WebRender EGL sync fails (EGL_BAD_ATTRIBUTE),
                // renderer content process dies and the game page stays white. Force software WR.
                try {
                    java.io.File cfg = new java.io.File(getFilesDir(), "geckoview-emu.yaml");
                    String yaml = "prefs:\n  gfx.webrender.software: true\n  gfx.webrender.software.dmabuf-fallback: true\n";
                    try (java.io.FileOutputStream fos = new java.io.FileOutputStream(cfg)) {
                        fos.write(yaml.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    }
                    builder.configFilePath(cfg.getAbsolutePath());
                } catch (Throwable ignored) {
                }
            }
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

        // macOS traffic-light titlebar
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
        TextView barTag = textView("YORUR5R5 · Login", 11f, MUTED, true);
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

        keyGateStatusView = textView(tr("สถานะคีย์: ยังไม่ได้เปิดใช้งาน", "Key status: not activated"), 12.5f, ACCENT_LIGHT, true);
        keyGateStatusView.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(12);
        box.addView(keyGateStatusView, statusLp);

        TextView keyLabel = textView(tr("ใส่ License Key", "Enter your license key"), 14f, 0xFFD9E4F2, false);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = dp(18);
        box.addView(keyLabel, klp);

        keyInput = new EditText(this);
        keyInput.setHint(tr("คีย์ลิขสิทธิ์", "License key"));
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

        Button enter = button(tr("เข้าสู่เกม", "Enter game"), ACCENT, Color.WHITE, 16f, true);
        LinearLayout.LayoutParams enterLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        enterLp.topMargin = dp(10);
        enter.setOnClickListener(v -> submitKey());
        box.addView(enter, enterLp);

        Button unban = button(tr("UNBAN BROWSER • ล้างแคช/คุกกี้/ข้อมูลเว็บ", "UNBAN BROWSER • clear cache/cookies/site data"), 0xFF253142, 0xFFE6EEF8, 14f, false);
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
        closeModal();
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
            Toast.makeText(this, tr("ใส่คีย์ลิขสิทธิ์ก่อน", "Enter your license key first"), Toast.LENGTH_SHORT).show();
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
                    res.reason = t.getMessage() == null ? "โหลดระบบจากเซิร์ฟเวอร์ไม่สำเร็จ" : t.getMessage();
                }
            }
            runOnUiThread(() -> {
                licenseBusy = false;
                if (isFinishing() || isDestroyed()) return;
                if (res.ok) {
                    applyLicenseSuccess(useKey, res);
                } else {
                    licenseError = res.reason == null ? "ไม่สามารถตรวจสอบสิทธิ์ได้" : res.reason;
                    if (activate) setKeyGateBusy(false, licenseError);
                    else {
                        setKeyGateBusy(false, licenseError);
                        updateKeyStatusViews();
                    }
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
        showGameScreen();
        openGameAfterKey();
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
                keyGateStatusView.setText(tr("สถานะคีย์: ยังไม่ได้เปิดใช้งาน", "Key status: not activated"));
                keyGateStatusView.setTextColor(ACCENT_LIGHT);
            } else if (rem <= 0) {
                keyGateStatusView.setText(tr("สถานะคีย์: หมดอายุแล้ว • ใส่คีย์ใหม่",
                        "Key status: expired • enter a new key"));
                keyGateStatusView.setTextColor(DANGER);
            } else {
                keyGateStatusView.setText(tr("สถานะคีย์" + tailLabel + planLabel() + " • เหลือเวลา ",
                        "Key status" + tailLabel + planLabel() + " • remaining ") + formatRemaining(rem));
                keyGateStatusView.setTextColor(GREEN);
            }
        }
        if (menuKeyStatusView != null) {
            if (keyExpiresAt > 0 && rem > 0) {
                menuKeyStatusView.setText(tr("สถานะคีย์" + tailLabel + planLabel() + " • เหลือเวลา ",
                        "Key status" + tailLabel + planLabel() + " • remaining ") + formatRemaining(rem));
                menuKeyStatusView.setTextColor(GREEN);
            } else {
                menuKeyStatusView.setText(tr("สถานะคีย์: หมดอายุแล้ว", "Key status: expired"));
                menuKeyStatusView.setTextColor(DANGER);
            }
        }
        if (menuKeyTimeView != null) {
            menuKeyTimeView.setText(rem > 0 ? formatRemaining(rem) : tr("หมดอายุ", "expired"));
            menuKeyTimeView.setTextColor(rem > 0 ? GREEN : DANGER);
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
                    handleLicenseLost(res.reason == null ? "การตรวจสอบสิทธิ์ล้มเหลว" : res.reason);
                }
            });
        }, "license-heartbeat").start();
    }

    private void handleLicenseLost(String message) {
        licenseError = message == null ? "คีย์ไม่สามารถใช้งานได้" : message;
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

    private void pushGuardPolicy() {
        if (bgPort == null) return;
        try {
            GuardPolicyClient.Info gp = guardPolicy != null ? guardPolicy : new GuardPolicyClient.Info();
            JSONObject o = new JSONObject();
            o.put("type", "guard_policy");
            o.put("file", gp.file == null || gp.file.isEmpty() ? GuardPolicyClient.DEFAULT_FILE : gp.file);
            o.put("sha256", gp.sha256 == null || gp.sha256.isEmpty() ? GuardPolicyClient.DEFAULT_SHA : gp.sha256);
            bgPort.postMessage(o);
        } catch (Throwable ignored) {
        }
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
            });
        }, "guard-policy").start();
    }

    private void reportGuardOnce(String actualFile, String actualSha, String appVersion) {
        if (licenseKey.isEmpty()) return;
        String key = actualFile + "|" + actualSha;
        if (key.equals(reportedGuardKey)) return;
        reportedGuardKey = key;
        final String k = licenseKey, hw = LicenseClient.hwid(this);
        new Thread(() -> LicenseClient.reportGuard(this, k, actualFile, actualSha, appVersion), "guard-report").start();
    }

    private void startGuardRefreshLoop() {
        lastGuardRefreshAt = System.currentTimeMillis();
        refreshGuardPolicyAsync();
    }

    private void pushCtrlConfig(boolean force) {
        if (bgPort == null || settings == null) return;
        try {
            boolean can = resumed && guardPassed;
            boolean fireActive = can && settings.autoFireEnabled && (fireHeld || fireOneShot);
            boolean trigOn = can && trigHeld && settings.triggerEnabled;
            boolean scopeActive = can && settings.scopeEnabled && (scopeHeld || scopeOneShot);
            boolean fireOnce = can && settings.autoFireEnabled && fireOneShot && !fireHeld;
            boolean scopeOnce = can && settings.scopeEnabled && scopeOneShot && !scopeHeld;
            boolean nrOn = can && settings.noRecoilEnabled && (noRecoilHeld || noRecoilOneShot);
            boolean nrOnce = can && settings.noRecoilEnabled && noRecoilOneShot && !noRecoilHeld;
            boolean scopeOff = scopeActiveSent && !scopeActive;
            scopeActiveSent = scopeActive;
            JSONObject o = new JSONObject();
            o.put("type", "ctrl_config");
            o.put("enabled", can);
            o.put("fireOn", fireActive);
            o.put("fireOnce", fireOnce);
            o.put("fireSwap", settings.autoFireEnabled);
            o.put("fireGun", "secondary".equals(settings.autoFireGun) ? "secondary" : "primary");
            o.put("fireGunDelayMs", settings.fireGunDelayMs);
            o.put("triggerOn", trigOn);
            o.put("trigger", settings.triggerEnabled);
            o.put("scopeOn", scopeActive);
            o.put("scopeOnce", scopeOnce);
            o.put("scopeOff", scopeOff);
            o.put("noRecoilOn", nrOn);
            o.put("noRecoilOnce", nrOnce);
            o.put("nrMs1", settings.noRecoilMs1);
            o.put("nrMs2", settings.noRecoilMs2);
            o.put("nrMs3", settings.noRecoilMs3);
            // Explicit off so a stale server payload cannot re-enable removed TURBO/AIM assist.
            o.put("turboOn", false);
            o.put("aimFireOn", false);
            o.put("turboReload", false);
            o.put("turboSwitch", false);
            o.put("noRecoil", false);
            o.put("noSpread", false);
            o.put("block", "");
            String encoded = o.toString();
            if (!force && encoded.equals(lastCtrlConfig)) return;
            lastCtrlConfig = encoded;
            bgPort.postMessage(o);
        } catch (Throwable ignored) {
        }
    }

    private void applyPanelAppearance() {
        if (menuPanel == null || settings == null) return;
        int col = settings.panelColor == 0xFF111821 ? 0xFF1C1C20 : settings.panelColor;
        int base = col & 0x00FFFFFF;
        int fill = 0xEE000000 | base;
        menuPanel.setBackground(roundedStroke(fill, BORDER, 18f));
        menuPanel.setAlpha(EspSettings.clamp(settings.panelOpacity, 40, 100) / 100f);
        menuPanel.invalidate();
    }

    private String buttonKey(FloatingControlView fab) {
        if (fab == fireFab) return "fire";
        if (fab == scopeFab) return "scope";
        if (fab == noRecoilFab) return "norecoil";
        if (fab == trigFab) return "trig";
        return "";
    }

    private int buttonSize(String key) {
        if ("fire".equals(key)) return settings.fireButtonSize;
        if ("scope".equals(key)) return settings.scopeButtonSize;
        if ("norecoil".equals(key)) return settings.noRecoilButtonSize;
        return settings.trigButtonSize;
    }

    private void setButtonSize(String key, int value) {
        int v = EspSettings.clamp(value, 44, 96);
        if ("fire".equals(key)) settings.fireButtonSize = v;
        else if ("scope".equals(key)) settings.scopeButtonSize = v;
        else if ("norecoil".equals(key)) settings.noRecoilButtonSize = v;
        else settings.trigButtonSize = v;
    }

    private int buttonOpacity(String key) {
        if ("fire".equals(key)) return settings.fireButtonOpacity;
        if ("scope".equals(key)) return settings.scopeButtonOpacity;
        if ("norecoil".equals(key)) return settings.noRecoilButtonOpacity;
        return settings.trigButtonOpacity;
    }

    private void setButtonOpacity(String key, int value) {
        int v = EspSettings.clamp(value, 30, 100);
        if ("fire".equals(key)) settings.fireButtonOpacity = v;
        else if ("scope".equals(key)) settings.scopeButtonOpacity = v;
        else if ("norecoil".equals(key)) settings.noRecoilButtonOpacity = v;
        else settings.trigButtonOpacity = v;
    }

    private boolean buttonAllowScroll(String key) {
        if ("fire".equals(key)) return settings.fireAllowScroll;
        if ("scope".equals(key)) return settings.scopeAllowScroll;
        if ("norecoil".equals(key)) return settings.noRecoilAllowScroll;
        return settings.trigAllowScroll;
    }

    private void setButtonAllowScroll(String key, boolean value) {
        if ("fire".equals(key)) settings.fireAllowScroll = value;
        else if ("scope".equals(key)) settings.scopeAllowScroll = value;
        else if ("norecoil".equals(key)) settings.noRecoilAllowScroll = value;
        else settings.trigAllowScroll = value;
    }

    private void applyControlFab(FloatingControlView fab, String key, int sizeDp, int opacityPct,
                                 boolean visible, int sw, int sh, float defaultFrac) {
        if (fab == null) return;
        int size = dp(sizeDp);
        ViewGroup.LayoutParams lp = fab.getLayoutParams();
        if (lp != null && (lp.width != size || lp.height != size)) {
            lp.width = size;
            lp.height = size;
            fab.setLayoutParams(lp);
        }
        int x, y;
        String kx = key + "_x", ky = key + "_y";
        int defX = Math.max(0, sw - size - dp(16));
        int defY = Math.max(0, Math.round(sh * defaultFrac) - size / 2);
        x = clampInt(posPrefs.getInt(kx, defX), 0, Math.max(0, sw - size));
        y = clampInt(posPrefs.getInt(ky, defY), 0, Math.max(0, sh - size));
        fab.setX(x);
        fab.setY(y);
        fab.setAlpha(EspSettings.clamp(opacityPct, 30, 100) / 100f);
        boolean editVisible = buttonEditMode && editFabs.contains(fab);
        fab.setVisibility((visible || editVisible) ? View.VISIBLE : View.GONE);
        fab.requestLayout();
        fab.invalidate();
    }

    private void applyActionButtons() {
        if (posPrefs == null) return;
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        boolean showFire = settings.autoFireEnabled;
        boolean showTrig = settings.triggerEnabled;
        boolean showScope = settings.scopeEnabled;
        boolean showNoRecoil = settings.noRecoilEnabled;
        applyControlFab(fireFab, "fire", settings.fireButtonSize, settings.fireButtonOpacity, showFire, sw, sh, 0.60f);
        applyControlFab(scopeFab, "scope", settings.scopeButtonSize, settings.scopeButtonOpacity, showScope, sw, sh, 0.46f);
        applyControlFab(noRecoilFab, "norecoil", settings.noRecoilButtonSize, settings.noRecoilButtonOpacity, showNoRecoil, sw, sh, 0.32f);
        applyControlFab(trigFab, "trig", settings.trigButtonSize, settings.trigButtonOpacity, showTrig, sw, sh, 0.74f);
        // Effective per-button value: global switch AND that button's own toggle.
        boolean passthrough = settings.allowScrollWhileAssist;
        if (fireFab != null) fireFab.setScrollPassthrough(passthrough && settings.fireAllowScroll);
        if (scopeFab != null) scopeFab.setScrollPassthrough(passthrough && settings.scopeAllowScroll);
        if (noRecoilFab != null) noRecoilFab.setScrollPassthrough(passthrough && settings.noRecoilAllowScroll);
        if (trigFab != null) trigFab.setScrollPassthrough(passthrough && settings.trigAllowScroll);
        if (!showFire) { fireHeld = false; cancelOnceShot(0); if (fireFab != null) fireFab.setHolding(false); }
        if (!showTrig) { trigHeld = false; if (trigFab != null) trigFab.setHolding(false); }
        if (!showScope) { scopeHeld = false; cancelOnceShot(2); if (scopeFab != null) scopeFab.setHolding(false); }
        if (!showNoRecoil) { noRecoilHeld = false; cancelOnceShot(3); if (noRecoilFab != null) noRecoilFab.setHolding(false); }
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
        handleLicenseLost(tr("คีย์หมดอายุแล้ว • ใส่คีย์ใหม่", "Key expired • enter a new key"));
    }

    private boolean isEditKeyEnabled(String key) {
        if ("fire".equals(key)) return settings.autoFireEnabled;
        if ("scope".equals(key)) return settings.scopeEnabled;
        if ("norecoil".equals(key)) return settings.noRecoilEnabled;
        if ("trig".equals(key)) return settings.triggerEnabled;
        return false;
    }

    private int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void addFabPosition(FloatingControlView view, String keyX, String keyY,
                                int defX, int defY, int defaultW, int defaultH) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(defaultW, defaultH);
        lp.gravity = Gravity.TOP | Gravity.START;
        gameRoot.addView(view, lp);
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int x = posPrefs.getInt(keyX, defX);
        int y = posPrefs.getInt(keyY, defY);
        x = Math.max(0, Math.min(Math.max(0, sw - defaultW), x));
        y = Math.max(0, Math.min(Math.max(0, sh - defaultH), y));
        view.setX(x);
        view.setY(y);
    }

    private LinearLayout buildButtonEditBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setPadding(dp(8), dp(5), dp(8), dp(5));
        bar.setBackground(roundedStroke(0xEE1C1C20, ACCENT, 10f));
        bar.setClickable(true);
        bar.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY, startX, startY;
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = ev.getRawX(); downY = ev.getRawY();
                        startX = v.getX(); startY = v.getY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        v.setX(startX + (ev.getRawX() - downX));
                        v.setY(startY + (ev.getRawY() - downY));
                        return true;
                }
                return false;
            }
        });

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView hint = textView(tr("ลากปุ่มเพื่อย้าย • เลือกปุ่มเพื่อปรับขนาด/ความโปร่งใส",
                "Drag a button to move • pick one to adjust size/opacity"), 12f, TEXT, true);
        top.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        for (final String key : new String[]{"fire", "scope", "norecoil", "trig"}) {
            if (!isEditKeyEnabled(key)) continue;
            String label = "fire".equals(key) ? "FIRE" : ("scope".equals(key) ? "Q-SCOPE"
                    : ("norecoil".equals(key) ? "NORECOIL" : "TRIG"));
            boolean sel = key.equals(editSelected);
            Button selBtn = button(label, sel ? ACCENT : 0xFF1E2937, sel ? Color.WHITE : TEXT, 11f, true);
            selBtn.setPadding(dp(8), dp(4), dp(8), dp(4));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.leftMargin = dp(4);
            selBtn.setOnClickListener(v -> {
                editSelected = key;
                refreshButtonEditBar();
            });
            top.addView(selBtn, slp);
        }
        Button save = button(tr("บันทึก", "Save"), ACCENT, Color.WHITE, 12f, true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        save.setOnClickListener(v -> exitButtonEdit(true, true));
        top.addView(save, slp);
        Button cancel = button(tr("ยกเลิก", "Cancel"), 0xFF1E2937, TEXT, 12f, true);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(6);
        cancel.setOnClickListener(v -> exitButtonEdit(false, true));
        top.addView(cancel, clp);
        bar.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout sliders = new LinearLayout(this);
        sliders.setOrientation(LinearLayout.VERTICAL);
        sliders.setPadding(0, dp(4), 0, 0);
        String selected = editSelected == null ? "" : editSelected;
        String label = "fire".equals(selected) ? tr("ปุ่ม FIRE", "FIRE button")
                : ("scope".equals(selected) ? tr("ปุ่ม Q-SCOPE", "Q-SCOPE button")
                : ("norecoil".equals(selected) ? tr("ปุ่ม NORECOIL", "NORECOIL button")
                : tr("ปุ่ม TRIG", "TRIG button")));
        final String selKey = selected;
        addSliderRow(sliders, label + " • " + tr("ขนาด", "Size"), "44-96 dp", 44, 96, 1,
                buttonSize(selKey), v -> v + " dp", v -> setButtonSize(selKey, v));
        addSliderRow(sliders, label + " • " + tr("ความโปร่งใส", "Opacity"), tr("30-100%", "30-100%"),
                30, 100, 1, buttonOpacity(selKey), v -> v + "%", v -> setButtonOpacity(selKey, v));
        bar.addView(sliders, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    private void refreshButtonEditBar() {
        if (gameRoot == null) return;
        if (buttonEditBar != null) gameRoot.removeView(buttonEditBar);
        buttonEditBar = buildButtonEditBar();
        if (buttonEditBarLp == null) {
            int sw = getResources().getDisplayMetrics().widthPixels;
            buttonEditBarLp = new FrameLayout.LayoutParams(Math.min(dp(300f), sw - dp(24)),
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            buttonEditBarLp.topMargin = dp(8);
        }
        buttonEditBar.setLayoutParams(buttonEditBarLp);
        buttonEditBar.setVisibility(buttonEditMode ? View.VISIBLE : View.GONE);
        gameRoot.addView(buttonEditBar);
        if (buttonEditMode) buttonEditBar.bringToFront();
    }

    private void enterButtonEdit() {
        if (fireFab == null) return;
        FloatingControlView[] all = {fireFab, scopeFab, noRecoilFab, trigFab};
        editFabs.clear();
        editStarts.clear();
        for (FloatingControlView fab : all) {
            if (fab != null && fab.getVisibility() == View.VISIBLE) {
                editFabs.add(fab);
                editStarts.add(new int[]{Math.round(fab.getX()), Math.round(fab.getY())});
            }
        }
        if (editFabs.isEmpty()) {
            Toast.makeText(this, tr("ยังไม่มีปุ่มลอยที่เปิดใช้", "No active floating button to place"), Toast.LENGTH_SHORT).show();
            return;
        }
        editSnapFireSize = settings.fireButtonSize;
        editSnapFireOpacity = settings.fireButtonOpacity;
        editSnapTrigSize = settings.trigButtonSize;
        editSnapTrigOpacity = settings.trigButtonOpacity;
        editSnapScopeSize = settings.scopeButtonSize;
        editSnapScopeOpacity = settings.scopeButtonOpacity;
        editSnapNoRecoilSize = settings.noRecoilButtonSize;
        editSnapNoRecoilOpacity = settings.noRecoilButtonOpacity;
        editSelected = buttonKey(editFabs.get(0));
        closeModal();
        buttonEditMode = true;
        fireHeld = false;
        trigHeld = false;
        scopeHeld = false;
        noRecoilHeld = false;
        cancelOnceShot(0);
        cancelOnceShot(2);
        cancelOnceShot(3);
        if (fireFab != null) fireFab.setHolding(false);
        if (trigFab != null) trigFab.setHolding(false);
        if (scopeFab != null) scopeFab.setHolding(false);
        if (noRecoilFab != null) noRecoilFab.setHolding(false);
        for (FloatingControlView fab : editFabs) {
            fab.setEditMode(true);
            fab.bringToFront();
        }
        if (gearFab != null) gearFab.setVisibility(View.GONE);
        refreshButtonEditBar();
        pushCtrlConfig(false);
    }

    private void exitButtonEdit(boolean save, boolean toast) {
        if (!buttonEditMode) return;
        if (!save) {
            for (int i = 0; i < editFabs.size(); i++) {
                FloatingControlView fab = editFabs.get(i);
                int[] st = editStarts.get(i);
                fab.setX(st[0]);
                fab.setY(st[1]);
            }
            settings.fireButtonSize = editSnapFireSize;
            settings.fireButtonOpacity = editSnapFireOpacity;
            settings.trigButtonSize = editSnapTrigSize;
            settings.trigButtonOpacity = editSnapTrigOpacity;
            settings.scopeButtonSize = editSnapScopeSize;
            settings.scopeButtonOpacity = editSnapScopeOpacity;
            settings.noRecoilButtonSize = editSnapNoRecoilSize;
            settings.noRecoilButtonOpacity = editSnapNoRecoilOpacity;
        } else {
            for (FloatingControlView fab : editFabs) {
                int x = Math.round(fab.getX());
                int y = Math.round(fab.getY());
                String key = buttonKey(fab);
                if (!key.isEmpty()) {
                    posPrefs.edit().putInt(key + "_x", x).putInt(key + "_y", y).apply();
                }
            }
        }
        for (FloatingControlView fab : editFabs) fab.setEditMode(false);
        editFabs.clear();
        editStarts.clear();
        buttonEditMode = false;
        if (buttonEditBar != null) buttonEditBar.setVisibility(View.GONE);
        commitSettings();
        if (gearFab != null) gearFab.setVisibility(View.VISIBLE);
        if (toast) {
            Toast.makeText(this, save ? tr("บันทึกตำแหน่ง/ขนาด/ความโปร่งใสของปุ่มแล้ว", "Button layout saved")
                    : tr("ยกเลิกการจัดตำแหน่ง", "Placement cancelled"), Toast.LENGTH_SHORT).show();
        }
    }

    private void cancelOnceShot(int which) {
        Runnable r = which == 0 ? fireOnceTimeout : (which == 2 ? scopeOnceTimeout : noRecoilOnceTimeout);
        if (r != null) mainHandler.removeCallbacks(r);
        if (which == 0) { fireOnceTimeout = null; fireOneShot = false; }
        else if (which == 2) { scopeOnceTimeout = null; scopeOneShot = false; }
        else { noRecoilOnceTimeout = null; noRecoilOneShot = false; }
    }

    private void armOnceTimeout(final int which) {
        Runnable old = which == 0 ? fireOnceTimeout : (which == 2 ? scopeOnceTimeout : noRecoilOnceTimeout);
        if (old != null) mainHandler.removeCallbacks(old);
        Runnable r = () -> {
            if (which == 0) { fireOnceTimeout = null; fireOneShot = false; }
            else if (which == 2) { scopeOnceTimeout = null; scopeOneShot = false; }
            else { noRecoilOnceTimeout = null; noRecoilOneShot = false; }
            pushCtrlConfig(true);
        };
        if (which == 0) fireOnceTimeout = r;
        else if (which == 2) scopeOnceTimeout = r;
        else noRecoilOnceTimeout = r;
        mainHandler.postDelayed(r, ONCE_FALLBACK_MS);
    }

    private FloatingControlView.Listener holdFabListener(final FloatingControlView fab, final int which) {
        return new FloatingControlView.Listener() {
            private final long[] downAt = {0L};

            @Override
            public void onTap() {
            }

            @Override
            public void onHoldStart() {
                if (buttonEditMode) return;
                downAt[0] = SystemClock.uptimeMillis();
                if (which == 0) {
                    cancelOnceShot(0);
                    fireHeld = true;
                } else if (which == 1) {
                    trigHeld = true;
                } else if (which == 2) {
                    cancelOnceShot(2);
                    scopeHeld = true;
                } else {
                    cancelOnceShot(3);
                    noRecoilHeld = true;
                }
                pushCtrlConfig(false);
            }

            @Override
            public void onHoldEnd() {
                endHold(true);
            }

            @Override
            public void onScrollStart() {
                endHold(false);
            }

            @Override
            public void onForwardTouch(MotionEvent event) {
                forwardFabTouch(fab, event);
            }

            private void endHold(boolean allowTap) {
                long dur = downAt[0] > 0 ? SystemClock.uptimeMillis() - downAt[0] : 9999L;
                boolean isTap = allowTap && dur < TAP_MAX_MS;
                if (which == 0) {
                    fireHeld = false;
                    if (isTap && settings.autoFireEnabled) {
                        fireOneShot = true;
                        armOnceTimeout(0);
                    }
                } else if (which == 1) {
                    trigHeld = false;
                } else if (which == 2) {
                    scopeHeld = false;
                    if (isTap && settings.scopeEnabled) {
                        scopeOneShot = true;
                        armOnceTimeout(2);
                    }
                } else {
                    noRecoilHeld = false;
                    if (isTap && settings.noRecoilEnabled) {
                        noRecoilOneShot = true;
                        armOnceTimeout(3);
                    }
                }
                fab.setHolding(false);
                pushCtrlConfig(true);
            }

            @Override
            public void onMoved(int x, int y) {
            }
        };
    }

    /** FAB that started the current forwarded scroll gesture; null when none is active. */
    private FloatingControlView forwardSource;
    /** downTime of the forwarded GeckoView stream (used to build a matching ACTION_CANCEL). */
    private long forwardDownTime;

    /**
     * Feeds a drag that started on a floating assist button into the GeckoView below so the page
     * scrolls ("เลื่อนหน้าจอได้ขณะใช้ปุ่มช่วย"). Coordinates arrive in gameRoot space. Once the
     * forwarded stream has started, the Activity-level dispatcher owns the rest of the gesture so
     * the scroll keeps going after the finger leaves the button bounds.
     */
    private void forwardFabTouch(FloatingControlView fab, MotionEvent event) {
        if (event == null) return;
        GeckoView target = geckoView;
        if (target == null) {
            event.recycle();
            return;
        }
        final int action = event.getActionMasked();
        try {
            if (fab != null && action == MotionEvent.ACTION_DOWN) {
                forwardSource = fab;
                forwardDownTime = event.getDownTime();
            }
            int[] gvLoc = new int[2];
            int[] rootLoc = new int[2];
            target.getLocationInWindow(gvLoc);
            if (gameRoot != null) gameRoot.getLocationInWindow(rootLoc);
            event.offsetLocation(rootLoc[0] - gvLoc[0], rootLoc[1] - gvLoc[1]);
            target.dispatchTouchEvent(event);
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (forwardSource == fab) {
                    forwardSource = null;
                    resetAssistHoldState();
                }
            }
        } catch (Throwable ignored) {
        } finally {
            event.recycle();
        }
    }

    /** Forwards a window-coordinate touch event to GeckoView (GeckoView coordinates). */
    private void forwardWindowTouch(MotionEvent event) {
        GeckoView target = geckoView;
        if (target == null || event == null) return;
        try {
            int[] gvLoc = new int[2];
            target.getLocationInWindow(gvLoc);
            MotionEvent copy = MotionEvent.obtain(event);
            copy.offsetLocation(-gvLoc[0], -gvLoc[1]);
            target.dispatchTouchEvent(copy);
            copy.recycle();
        } catch (Throwable ignored) {
        }
    }

    /** Sends a final ACTION_CANCEL to GeckoView so the page is never left with a stuck touch. */
    private void sendGeckoViewCancel() {
        GeckoView target = geckoView;
        if (target == null) return;
        try {
            long now = SystemClock.uptimeMillis();
            MotionEvent cancel = MotionEvent.obtain(forwardDownTime > 0 ? forwardDownTime : now,
                    now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
            target.dispatchTouchEvent(cancel);
            cancel.recycle();
        } catch (Throwable ignored) {
        }
    }

    /** Clears assist hold flags without triggering any tap/one-shot (defensive reset). */
    private void resetAssistHoldState() {
        boolean changed = fireHeld || trigHeld || scopeHeld || noRecoilHeld;
        fireHeld = false;
        trigHeld = false;
        scopeHeld = false;
        noRecoilHeld = false;
        if (fireFab != null) fireFab.setHolding(false);
        if (trigFab != null) trigFab.setHolding(false);
        if (scopeFab != null) scopeFab.setHolding(false);
        if (noRecoilFab != null) noRecoilFab.setHolding(false);
        if (changed) pushCtrlConfig(true);
    }

    /**
     * Closes an in-flight forwarded gesture: ACTION_CANCEL to GeckoView, button forwarding state
     * and assist hold flags reset.
     */
    private void cancelForwardedStream() {
        FloatingControlView src = forwardSource;
        forwardSource = null;
        sendGeckoViewCancel();
        if (src != null) src.cancelForwarding();
        resetAssistHoldState();
    }

    private void clearForwardedTouch() {
        if (forwardSource == null) return;
        cancelForwardedStream();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        FloatingControlView src = forwardSource;
        if (src != null) {
            if (geckoView == null) {
                clearForwardedTouch();
                return super.dispatchTouchEvent(ev);
            }
            final int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                // A new gesture arrived while the forwarded stream was still open (missed UP):
                // cancel the old page stream and let the new DOWN dispatch normally.
                cancelForwardedStream();
                return super.dispatchTouchEvent(ev);
            }
            if (action == MotionEvent.ACTION_POINTER_DOWN || ev.getPointerCount() > 1) {
                // Extra finger during a forwarded single-touch drag: close the page stream
                // cleanly (no stuck touch) and stop intercepting; the rest of the gesture falls
                // back to the normal view dispatch.
                cancelForwardedStream();
                return true;
            }
            forwardWindowTouch(ev);
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                forwardSource = null;
                src.cancelForwarding();
                resetAssistHoldState();
            }
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    private void buildGameScreenIfNeeded() {
        if (gameRoot != null) return;

        gameRoot = new FrameLayout(this);
        gameRoot.setBackgroundColor(Color.BLACK);

        geckoView = new GeckoView(this);
        geckoView.setBackgroundColor(Color.BLACK);
        gameRoot.addView(geckoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        overlay = new EspOverlayView(this);
        overlay.setSettings(settings);
        gameRoot.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int gearSize = dp(46f);
        gearFab = new FloatingControlView(this, false);
        gearFab.setListener(new FloatingControlView.Listener() {
            @Override
            public void onTap() {
                buildMenu();
            }

            @Override
            public void onHoldStart() {
            }

            @Override
            public void onHoldEnd() {
            }

            @Override
            public void onMoved(int x, int y) {
                posPrefs.edit().putInt("gear_x", x).putInt("gear_y", y).apply();
            }
        });
        addFabPosition(gearFab, "gear_x", "gear_y", Math.max(0, sw - gearSize - dp(10)), dp(10), gearSize, gearSize);

        int fabSize = dp(settings.fireButtonSize);
        fireFab = new FloatingControlView(this, true);
        fireFab.setLabel("FIRE");
        fireFab.setAccent(0xFFFF8A3D);
        fireFab.setListener(holdFabListener(fireFab, 0));
        FrameLayout.LayoutParams fireLp = new FrameLayout.LayoutParams(fabSize, fabSize);
        fireLp.gravity = Gravity.TOP | Gravity.START;
        gameRoot.addView(fireFab, fireLp);

        scopeFab = new FloatingControlView(this, true);
        scopeFab.setLabel("Q-SCOPE");
        scopeFab.setAccent(0xFF39C8E8);
        scopeFab.setListener(holdFabListener(scopeFab, 2));
        FrameLayout.LayoutParams scopeLp = new FrameLayout.LayoutParams(fabSize, fabSize);
        scopeLp.gravity = Gravity.TOP | Gravity.START;
        gameRoot.addView(scopeFab, scopeLp);

        noRecoilFab = new FloatingControlView(this, true);
        noRecoilFab.setLabel("NORECOIL");
        noRecoilFab.setAccent(0xFFB388FF);
        noRecoilFab.setListener(holdFabListener(noRecoilFab, 3));
        FrameLayout.LayoutParams nrLp = new FrameLayout.LayoutParams(fabSize, fabSize);
        nrLp.gravity = Gravity.TOP | Gravity.START;
        gameRoot.addView(noRecoilFab, nrLp);

        trigFab = new FloatingControlView(this, true);
        trigFab.setLabel("TRIG");
        trigFab.setAccent(0xFFF85149);
        trigFab.setListener(holdFabListener(trigFab, 1));
        FrameLayout.LayoutParams trigLp = new FrameLayout.LayoutParams(fabSize, fabSize);
        trigLp.gravity = Gravity.TOP | Gravity.START;
        gameRoot.addView(trigFab, trigLp);

        applyActionButtons();

        buttonEditBarLp = new FrameLayout.LayoutParams(Math.min(dp(560f), sw - dp(16)),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        buttonEditBarLp.topMargin = dp(8);
        buttonEditBar = buildButtonEditBar();
        buttonEditBar.setVisibility(View.GONE);
        gameRoot.addView(buttonEditBar, buttonEditBarLp);

        modalLayer = new FrameLayout(this);
        modalLayer.setVisibility(View.GONE);
        modalLayer.setClickable(true);
        gameRoot.addView(modalLayer, new FrameLayout.LayoutParams(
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
        guardGateTitleView.setText(tr("กำลังเตรียมระบบ...", "Preparing system..."));
        guardGateBodyView.setText(tr("กรุณารอสักครู่ กำลังตรวจสอบความปลอดภัยก่อนเข้าเล่น",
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
        String title = tr("guard ไม่ตรง — ไม่สามารถเข้าเล่นเกมได้", "Guard mismatch — play blocked");
        String body = tr("ไฟล์ guard ของเกมไม่ตรงกับที่แอปตรวจไว้ ระบบจึงไม่ยอมให้เข้าเล่นเกม\nกรุณาแจ้งแอดมินเพื่ออัปเดต และรอประกาศจากแอดมิน",
                "The game guard does not match what this app verified, so play is blocked.\nPlease contact the admin for an update and wait for their announcement.");
        if ("guard_timeout".equals(code)) {
            title = tr("ตรวจสอบ guard ไม่สำเร็จ — ไม่สามารถเข้าเล่นเกมได้", "Guard check failed — play blocked");
            body = tr("ตรวจสอบ guard ไม่สำเร็จภายในเวลาที่กำหนด ระบบจึงไม่ยอมให้เข้าเล่นเกม\nกรุณาแจ้งแอดมิน และรอประกาศจากแอดมิน",
                    "The game guard could not be verified in time, so play is blocked.\nPlease contact the admin and wait for their announcement.");
        }
        String detail = tr("ตัวตรวจของเกมมีอัปเดต / กรุณาแจ้งแอดมินหรือเข้าเกมใหม่อีกครั้ง", "Shield: Game protection updated / Please notify admin or relaunch the game");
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
        closeModal();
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
        pushCtrlConfig(true);
        refreshFrameRateForState();
    }

    private void finishGame() {
        exitButtonEdit(false, false);
        closeModal();
        inGame = false;
        fireHeld = false;
        trigHeld = false;
        scopeHeld = false;
        noRecoilHeld = false;
        cancelOnceShot(0);
        cancelOnceShot(2);
        cancelOnceShot(3);
        pushCtrlConfig(true);
        hideKeyboard(keyInput);
        clearMaxRefreshRate();
        closeSession();
        finishAndRemoveTask();
    }

    private void confirmCloseGame() {
        new AlertDialog.Builder(this)
                .setTitle(tr("ปิดเกม", "Close game"))
                .setMessage(tr("ปิดเกมและออกจากแอปทันที?", "Close the game and exit the app?"))
                .setPositiveButton(tr("ปิดเกม", "Close"), (d, w) -> finishGame())
                .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
                .show();
    }

    private void closeModal() {
        modalMode = MODE_NONE;
        menuKeyStatusView = null;
        menuKeyTimeView = null;
        menuPanel = null;
        menuPanelLp = null;
        if (modalLayer != null) {
            modalLayer.removeAllViews();
            modalLayer.setVisibility(View.GONE);
        }
    }

    private void commitSettings() {
        settings.save(this);
        applySettings();
    }

    private void applySettings() {
        applyActionButtons();
        applyPanelAppearance();
        if (overlay != null) overlay.setSettings(settings);
        pushCtrlConfig(false);
        refreshFrameRateForState();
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

    private void openGameAfterKey() {
        if (!inGame) return;
        ensureExtension(() -> {
            if (!inGame) return;
            if (session != null && session.isOpen()) {
                geckoView.setSession(session);
                session.setActive(true);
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

    private static boolean isDiscordOAuthUri(String url) {
        try {
            Uri u = Uri.parse(url);
            String host = u.getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.US);
            boolean discord = host.equals("discord.com") || host.endsWith(".discord.com")
                    || host.equals("discordapp.com") || host.endsWith(".discordapp.com");
            if (!discord) return false;
            String path = u.getPath();
            if (path == null) return false;
            path = path.toLowerCase(Locale.US);
            return path.startsWith("/oauth2/authorize") || path.startsWith("/api/oauth2/authorize");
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
        if (authOverlay != null || rootContainer == null) return;
        final GeckoRuntime rt;
        try {
            rt = ensureRuntime();
        } catch (Throwable t) {
            Toast.makeText(this, tr("เปิด Discord ไม่สำเร็จ", "Cannot open Discord"), Toast.LENGTH_SHORT).show();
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
            public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession session, LoadRequest request) {
                if (request != null && isDiscordAuthCallbackUri(request.uri)) {
                    final String callback = request.uri;
                    mainHandler.post(() -> finishDiscordAuth(callback));
                    return GeckoResult.deny();
                }
                return null;
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession session, String uri) {
                if (isDiscordAuthCallbackUri(uri)) {
                    mainHandler.post(() -> finishDiscordAuth(uri));
                } else if (uri != null) {
                    mainHandler.post(() -> {
                        try {
                            as.loadUri(uri);
                        } catch (Throwable ignored) {
                        }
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
        as.open(rt);
        gv.setSession(as);
        as.setActive(true);
        as.loadUri(url);
    }

    private void finishDiscordAuth(String callbackUrl) {
        if (authOverlay == null) return;
        closeDiscordAuth();
        if (callbackUrl != null && session != null) {
            try {
                session.loadUri(callbackUrl);
            } catch (Throwable ignored) {
            }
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
            } catch (Throwable ignored) {
            }
            try {
                gv.setSession(null);
            } catch (Throwable ignored) {
            }
        }
        if (as != null) {
            try {
                as.setActive(false);
            } catch (Throwable ignored) {
            }
            try {
                if (as.isOpen()) as.close();
            } catch (Throwable ignored) {
            }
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
                if (!isShootingPointUri(url)) return;
                mainHandler.post(() -> {
                    guardPassed = false;
                    lastCtrlConfig = "";
                    if (overlay != null) overlay.setSettings(settings);
                    showGuardChecking();
                    pushCtrlConfig(true);
                });
            }

            @Override
            public void onPageStop(GeckoSession session, boolean success) {
                // ASSIST updates run from the background script's control tick.
            }
        });

        s.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession session, LoadRequest request) {
                if (request != null && isDiscordOAuthUri(request.uri)) {
                    mainHandler.post(() -> openDiscordAuth(request.uri));
                    return GeckoResult.deny();
                }
                return null;
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession session, String uri) {
                if (isDiscordOAuthUri(uri)) {
                    mainHandler.post(() -> openDiscordAuth(uri));
                }
                return null;
            }
        });

        session = s;
        installPromptDelegate(s);
        session.open(runtime);
        geckoView.setSession(session);
        session.loadUri(GAME_URL);

        if (overlay != null) overlay.setSettings(settings);
    }

    private void closeSession() {
        clearMaxRefreshRate();
        exitButtonEdit(false, false);
        if (geckoView != null) {
            try {
                GeckoSession released = geckoView.releaseSession();
                if (released != null) released.close();
            } catch (Throwable ignored) {
            }
            try {
                geckoView.setSession(null);
            } catch (Throwable ignored) {
            }
        }
        if (session != null) {
            try {
                if (session.isOpen()) session.close();
            } catch (Throwable ignored) {
            }
            session = null;
        }
        dropBgPort();
        guardPassed = false;
        lastCtrlConfig = "";
        pushCtrlConfig(true);
    }

    /** GeckoView auto-dismisses <select> pickers unless a PromptDelegate handles ChoicePrompt. */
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
            } catch (Throwable ignored) {
            }
        }
        return result;
    }
    private void handleNativeMessage(final WebExtension.Port port, Object message) {
        JSONObject obj = null;
        try {
            if (message instanceof JSONObject) obj = (JSONObject) message;
            else if (message instanceof String) obj = new JSONObject((String) message);
        } catch (Throwable ignored) {
        }
        if (obj == null) return;
        final JSONObject m = obj;

        mainHandler.post(() -> {
            // Replies go to the port that spoke; stale ports from a previous boot are ignored.
            if (bgPort == null || port != bgPort) return;
            String type = m.optString("type", "");
            if ("pb_boot".equals(type)) {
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
            if ("status".equals(type)) {
                String code = m.optString("code", "");
                String file = m.optString("file", "");
                String sha = m.optString("sha", "");
                String error = m.optString("error", "");

                if (code.startsWith("guard_") || code.startsWith("filter_") || code.startsWith("webrequest_")) {
                    guardStatus = formatGuardStatus(code, file, sha, error);
                    boolean was = guardPassed;
                    boolean patched = "guard_patched".equals(code);
                    guardPassed = patched;
                    if (was != guardPassed) {
                        lastCtrlConfig = "";
                        pushCtrlConfig(true);
                    }
                    if (patched) {
                        hideGuardGate();
                    } else {
                        String fullSha = m.optString("fullSha", sha);
                        if ("guard_unverified".equals(code) || "guard_pattern_missing".equals(code)) {
                            reportGuardOnce(file, fullSha, VERSION_LABEL);
                        }
                        blockGuardGate(code, file, fullSha);
                    }
                }
            } else if ("ctrl".equals(type)) {
                if (m.optBoolean("onceDone", false) && (fireOneShot || scopeOneShot)) {
                    if (fireOneShot) cancelOnceShot(0);
                    if (scopeOneShot) cancelOnceShot(2);
                    pushCtrlConfig(true);
                }
                if (m.optBoolean("nrOnceDone", false) && noRecoilOneShot) {
                    cancelOnceShot(3);
                    pushCtrlConfig(true);
                }
            }
        });
    }

    private String formatGuardStatus(String code, String file, String sha, String error) {
        switch (code) {
            case "guard_patched": {
                return tr("Shield: ป้องกันพร้อมใช้งาน", "Shield: Active");
            }
            case "guard_unverified":
            case "guard_pattern_missing":
                return tr("Shield: ตัวตรวจของเกมมีอัปเดต", "Shield: Update required");
            default:
                return tr("Shield: กำลังตรวจสอบ...", "Shield: Checking...");
        }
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
                    guardStatus = "Shield: กำลังตรวจสอบ...";
                    guardPassed = false;
                    lastCtrlConfig = "";
                    pushCtrlConfig(true);
                }),
                err -> runOnUiThread(() ->
                        Toast.makeText(this, "clear data failed: " + err.getMessage(), Toast.LENGTH_LONG).show())
        );
    }

    private void applyImmersive() {
        try {
            if (isX86Abi()) {
                // LAYOUT_*/nav-bar immersive flags corrupt GL on BlueStacks (white/black WebGL).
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

    // ================= menu rows =================

    private View sectionHeader(String text) {
        TextView tv = textView(text, 12f, ACCENT_LIGHT, true);
        tv.setLetterSpacing(0.08f);
        tv.setPadding(dp(3), dp(7), dp(3), dp(4));
        return tv;
    }

    private LinearLayout rowContainer(String title, String subtitle, int titleColor, View right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(7), dp(10), dp(7));
        row.setBackground(roundedStroke(SURFACE, BORDER, 9f));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView tv = textView(title, 13.5f, titleColor, true);
        textCol.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView stv = textView(subtitle, 11.5f, MUTED, false);
            LinearLayout.LayoutParams stvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            stvLp.topMargin = dp(1);
            textCol.addView(stv, stvLp);
        }
        row.addView(textCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (right != null) {
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.leftMargin = dp(8);
            row.addView(right, rlp);
        }
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(6);
        row.setLayoutParams(rowLp);
        return row;
    }

    private void addToggleRow(LinearLayout col, String title, String subtitle,
                              boolean initial, Consumer<Boolean> onChange) {
        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setContentDescription(title);
        sw.setOnCheckedChangeListener((btn, checked) -> {
            onChange.accept(checked);
            commitSettings();
        });
        LinearLayout row = rowContainer(title, subtitle, TEXT, sw);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> sw.toggle());
        col.addView(row);
    }

    private void addDropdownRow(LinearLayout col, String title, String subtitle,
                                String[] options, int selected, IntConsumer onSelect) {
        final int[] sel = {Math.max(0, Math.min(options.length - 1, selected))};
        TextView value = textView(options[sel[0]] + "  ▾", 12f, ACCENT_LIGHT, true);
        value.setBackground(roundedBg(0xFF1E2937, 6f));
        value.setPadding(dp(9), dp(5), dp(9), dp(5));
        LinearLayout row = rowContainer(title, subtitle, TEXT, value);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(options, sel[0], (dialog, which) -> {
                    dialog.dismiss();
                    sel[0] = which;
                    value.setText(options[which] + "  ▾");
                    onSelect.accept(which);
                })
                .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
                .show());
        col.addView(row);
    }

    private int snapSliderValue(int value, int min, int max, int step) {
        int span = Math.max(1, (max - min) / step);
        int clamped = Math.max(min, Math.min(max, value));
        int p = Math.max(0, Math.min(span, Math.round((clamped - min) / (float) step)));
        return min + p * step;
    }

    private void showNumberInputDialog(String title, int min, int max, int step,
                                       int current, String suffix, IntConsumer onOk) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));
        TextView hint = textView(tr("กรอกตัวเลข ", "Enter number ") + min + "–" + max
                + (suffix == null || suffix.isEmpty() ? "" : ("  (" + suffix.trim() + ")")), 12f, MUTED, false);
        box.addView(hint, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final EditText input = new EditText(this);
        input.setInputType(min < 0
                ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED)
                : InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        input.setText(String.valueOf(current));
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        input.setTextColor(ACCENT_LIGHT);
        input.setTypeface(Typeface.DEFAULT_BOLD);
        input.setSelectAllOnFocus(true);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(6);
        box.addView(input, ilp);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(tr("ตกลง", "OK"), (d, w) -> {
                    String t = input.getText() == null ? "" : input.getText().toString().trim();
                    int typed;
                    try {
                        typed = Integer.parseInt(t);
                    } catch (Throwable e) {
                        typed = current;
                    }
                    int finalV = snapSliderValue(typed, min, max, step);
                    hideKeyboard(input);
                    onOk.accept(finalV);
                })
                .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
                .create();
        dlg.setOnShowListener(d -> {
            input.requestFocus();
            input.postDelayed(() -> {
                try {
                    InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                } catch (Throwable ignored) {
                }
            }, 120L);
        });
        dlg.show();
        try {
            if (dlg.getWindow() != null) {
                dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
        } catch (Throwable ignored) {
        }
        input.requestFocus();
        input.selectAll();
    }

    private void addSliderRow(LinearLayout col, String title, String subtitle,
                              int min, int max, int step, int initial,
                              IntFunction<String> formatter, IntConsumer onChange) {
        final int span = Math.max(1, (max - min) / step);
        int clamped = Math.max(min, Math.min(max, initial));
        int progress = Math.max(0, Math.min(span, Math.round((clamped - min) / (float) step)));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(6), dp(10), dp(3));
        card.setBackground(roundedStroke(SURFACE, BORDER, 9f));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = textView(title, 13.5f, TEXT, true);
        top.addView(tv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String formatted = formatter.apply(clamped);
        String suffix = formatted == null ? "" : formatted.replaceAll("^[0-9\\s.,+-]+", "");
        final SeekBar[] sbRef = new SeekBar[1];
        final TextView num = new TextView(this);
        num.setText(String.valueOf(clamped));
        num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        num.setTextColor(ACCENT_LIGHT);
        num.setTypeface(Typeface.DEFAULT_BOLD);
        num.setGravity(Gravity.CENTER);
        num.setBackground(roundedBg(0xFF1E2937, 6f));
        num.setPadding(dp(8), dp(4), dp(8), dp(4));
        num.setSingleLine(true);
        num.setContentDescription(title);
        num.setClickable(true);
        num.setFocusable(true);
        num.setOnClickListener(v -> {
            int cur = clampedFromText(num.getText().toString(), min, max, step, initial);
            showNumberInputDialog(title, min, max, step, cur, suffix, finalV -> {
                num.setText(String.valueOf(finalV));
                int p = Math.max(0, Math.min(span, Math.round((finalV - min) / (float) step)));
                if (sbRef[0] != null) sbRef[0].setProgress(p);
                onChange.accept(finalV);
                commitSettings();
            });
        });
        top.addView(num, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!suffix.isEmpty()) {
            TextView unit = textView(suffix, 12f, ACCENT_LIGHT, true);
            top.addView(unit, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        card.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView stv = textView(subtitle, 11.5f, MUTED, false);
            card.addView(stv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        SeekBar sb = new SeekBar(this);
        sbRef[0] = sb;
        sb.setMax(span);
        sb.setProgress(progress);
        sb.setProgressTintList(ColorStateList.valueOf(ACCENT_LIGHT));
        sb.setThumbTintList(ColorStateList.valueOf(ACCENT_LIGHT));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF253142));
        sb.setPadding(0, dp(2), 0, 0);
        sb.setContentDescription(title);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int p, boolean fromUser) {
                if (!fromUser) return;
                int v = min + p * step;
                num.setText(String.valueOf(v));
                onChange.accept(v);
                commitSettings();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                commitSettings();
            }
        });

        card.addView(sb, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(6);
        card.setLayoutParams(cardLp);
        col.addView(card);
    }

    private int clampedFromText(String text, int min, int max, int step, int fallback) {
        try {
            return snapSliderValue(Integer.parseInt(text.trim()), min, max, step);
        } catch (Throwable e) {
            return snapSliderValue(fallback, min, max, step);
        }
    }

    private void showProfileNameDialog(String title, String hint, String initial, Consumer<String> onOk) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setHint(hint);
        input.setText(initial == null ? "" : initial);
        input.setSelectAllOnFocus(true);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setTextColor(TEXT);
        box.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(tr("บันทึก", "Save"), (d, w) -> {
                    String t = input.getText() == null ? "" : input.getText().toString().trim();
                    hideKeyboard(input);
                    onOk.accept(t);
                })
                .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
                .create();
        dlg.setOnShowListener(d -> {
            input.requestFocus();
            input.postDelayed(() -> {
                try {
                    InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                } catch (Throwable ignored) {
                }
            }, 120L);
        });
        dlg.show();
        try {
            if (dlg.getWindow() != null) {
                dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
        } catch (Throwable ignored) {
        }
        input.requestFocus();
        input.selectAll();
    }

    private void addButtonSettingsSection(LinearLayout col, final String key, String title) {
        col.addView(sectionHeader(title));
        addSliderRow(col, tr("ขนาด", "Size"), "44-96 dp", 44, 96, 1,
                buttonSize(key), v -> v + " dp", v -> setButtonSize(key, v));
        addSliderRow(col, tr("ความโปร่งใส", "Opacity"), tr("30-100%", "30-100%"), 30, 100, 1,
                buttonOpacity(key), v -> v + "%", v -> setButtonOpacity(key, v));
        addToggleRow(col, tr("ลากจากปุ่มนี้เพื่อเลื่อนหน้าจอ", "Drag this button to scroll screen"),
                tr("เปิด = กดค้างแล้วลากนิ้วออกจากปุ่มนี้ หน้าจอเลื่อนต่อเนื่องจนยกนิ้ว (ใช้ร่วมกับ \"เลื่อนหน้าจอได้ขณะใช้ปุ่มช่วย\" ในแท็บ ช่วยเหลือ) • ปิด = ปุ่มนี้จับท่าลากไว้ไม่ให้เลื่อน",
                        "ON = press and drag off this button, the screen keeps scrolling until finger up (works with \"Allow scrolling while assist button is active\" in ASSIST) • OFF = this button captures the drag"),
                buttonAllowScroll(key), v -> setButtonAllowScroll(key, v));
    }

    private void addActionRow(LinearLayout col, String title, String subtitle, int titleColor, Runnable action) {
        TextView chevron = textView("›", 18f, MUTED, false);
        LinearLayout row = rowContainer(title, subtitle, titleColor, chevron);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> action.run());
        col.addView(row);
    }

    private void addTab(LinearLayout tabs, int index, String name) {
        TextView tab = textView(name, 12f, index == selectedTab ? Color.WHITE : MUTED, index == selectedTab);
        tab.setGravity(Gravity.CENTER_VERTICAL);
        tab.setPadding(dp(6), 0, dp(4), 0);
        tab.setBackground(roundedBg(index == selectedTab ? ACCENT : 0x00000000, 7f));
        tab.setClickable(true);
        tab.setFocusable(true);
        tab.setSelected(index == selectedTab);
        tab.setContentDescription(name + (index == selectedTab ? tr(" เลือกอยู่", " selected") : ""));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(22));
        lp.bottomMargin = dp(1);
        tab.setOnClickListener(v -> {
            if (selectedTab == index) return;
            selectedTab = index;
            buildMenu();
        });
        tabs.addView(tab, lp);
    }

    private String tabName(int tab) {
        switch (tab) {
            case TAB_DISPLAY: return "DISPLAY";
            case TAB_BUTTONS: return tr("ปุ่ม", "BUTTONS");
            case TAB_INFO: return tr("ข้อมูล", "INFO");
            case TAB_ASSIST:
            default: return tr("ช่วยเหลือ", "ASSIST");
        }
    }

    private void buildTabContent(LinearLayout col, int tab) {
        switch (tab) {
            case TAB_ASSIST: {
                col.addView(sectionHeader(tr("ช่วยเหลือ (ปุ่ม FIRE / Q-SCOPE / NORECOIL / TRIG)", "ASSIST (FIRE / Q-SCOPE / NORECOIL / TRIG buttons)")));
                addToggleRow(col, tr("เปิดปุ่ม FIRE ช่วยยิง/สับ", "Enable FIRE assist button"),
                        tr("กดค้าง FIRE: ยิง → สับมีดเร็วสุด → กลับปืน → รอดีเลย์ → ยิงซ้ำ; แตะครั้งเดียว = ทำ 1 รอบแล้วหยุด; ปิดแล้วปุ่มจะหายจากแท็บ ปุ่ม",
                                "Hold FIRE: shoot → quick knife swap → back to gun → wait delay → repeat; single tap = one round then stop; off hides it from BUTTONS"),
                        settings.autoFireEnabled, v -> {
                            settings.autoFireEnabled = v;
                            if (!v) { fireHeld = false; cancelOnceShot(0); }
                        });
                addDropdownRow(col, tr("ปืนที่ใช้สับ", "Gun to swap"),
                        tr("เลือกปืนหลัก→มีด หรือปืนรอง→มีด", "Primary→knife or Secondary→knife"),
                        new String[]{tr("ปืนหลัก → มีด", "Primary → knife"), tr("ปืนรอง → มีด", "Secondary → knife")},
                        "secondary".equals(settings.autoFireGun) ? 1 : 0, which -> {
                            settings.autoFireGun = which == 1 ? "secondary" : "primary";
                            commitSettings();
                        });
                addSliderRow(col, tr("ดีเลย์รอให้ยิงซ้ำ", "Re-fire delay"),
                        tr("-2000 ถึง 2000 ms (ค่าเริ่มต้น 100) — ค่าติดลบ = จ่อไว้ก่อน/เร็วสุด ปรับละเอียดทีละ 1 ms",
                                "-2000 to 2000 ms (default 100) — negative = queue fire earlier / fastest, 1 ms steps"),
                        -2000, 2000, 1, settings.fireGunDelayMs, v -> v + " ms", v -> settings.fireGunDelayMs = v);
                addToggleRow(col, tr("เปิดปุ่ม Q-SCOPE", "Enable Q-SCOPE button"),
                        tr("กดค้าง: เปิด Aim/สโคป แล้วทำงานแบบ FIRE วนจนปล่อย; แตะครั้งเดียว = Aim + FIRE 1 รอบแล้วหยุด",
                                "Hold: opens Aim/scope and runs FIRE behavior until released; single tap = Aim + one FIRE round then stop"),
                        settings.scopeEnabled, v -> {
                            settings.scopeEnabled = v;
                            if (!v) { scopeHeld = false; cancelOnceShot(2); }
                        });
                addToggleRow(col, tr("เปิดปุ่ม TRIG", "Enable TRIG button"),
                        tr("กดค้างเท่านั้น: ยิงเมื่อศัตรูอยู่ในเส้นเล็งและไม่ติดกำแพง; ปิดแล้วปุ่มจะหายจากแท็บ ปุ่ม",
                                "Hold only: fires when an enemy is under the crosshair with clear line; off hides it from BUTTONS"),
                        settings.triggerEnabled, v -> {
                            settings.triggerEnabled = v;
                            if (!v) trigHeld = false;
                        });
                addToggleRow(col, tr("เลื่อนหน้าจอได้ขณะใช้ปุ่มช่วย", "Allow scrolling while assist button is active"),
                        tr("ค่าเริ่มต้น: เปิด — ลากนิ้วออกจากปุ่ม FIRE/Q-SCOPE/NORECOIL/TRIG เพื่อเลื่อนหน้าจอได้ทันที ปิด = ปุ่มจับท่าแตะไว้ไม่ให้หน้าจอเลื่อน (แบบเดิม)",
                                "Default: ON — dragging off FIRE/Q-SCOPE/NORECOIL/TRIG scrolls the screen instead of being swallowed; OFF = button captures the gesture (old behavior)"),
                        settings.allowScrollWhileAssist, v -> settings.allowScrollWhileAssist = v);
                addToggleRow(col, tr("เปิดปุ่ม NORECOIL", "Enable NORECOIL button"),
                        tr("แตะครั้งเดียว = ยิง 1 นัด; กดค้าง = ยิงจังหวะ กด 1ms → ปล่อย 5ms → กด 90ms → ปล่อย → วนซ้ำ; ปล่อยปุ่มหยุดตรงนั้น",
                                "Single tap = one shot; hold = burst cycle press 1ms → release 5ms → press 90ms → release → repeat; release stops"),
                        settings.noRecoilEnabled, v -> {
                            settings.noRecoilEnabled = v;
                            if (!v) { noRecoilHeld = false; cancelOnceShot(3); }
                        });
                addSliderRow(col, tr("NORECOIL กดสั้น (ms)", "NORECOIL short press (ms)"),
                        tr("ระยะกดยิงครั้งที่ 1 (ค่าเริ่มต้น 1 ms)", "First fire press duration (default 1 ms)"),
                        1, 500, 1, settings.noRecoilMs1, v -> v + " ms", v -> settings.noRecoilMs1 = v);
                addSliderRow(col, tr("NORECOIL เว้นจังหวะ (ms)", "NORECOIL release gap (ms)"),
                        tr("ระยะปล่อยก่อนกดยิงครั้งที่ 2 (ค่าเริ่มต้น 5 ms)", "Release gap before second press (default 5 ms)"),
                        1, 500, 1, settings.noRecoilMs2, v -> v + " ms", v -> settings.noRecoilMs2 = v);
                addSliderRow(col, tr("NORECOIL กดยาว (ms)", "NORECOIL long press (ms)"),
                        tr("ระยะกดยิงครั้งที่ 2 ก่อนวนรอบใหม่ (ค่าเริ่มต้น 90 ms)", "Second fire press duration before loop (default 90 ms)"),
                        1, 2000, 1, settings.noRecoilMs3, v -> v + " ms", v -> settings.noRecoilMs3 = v);
                settings.ensureNoRecoilProfiles();
                String[] nrProfiles = new String[settings.noRecoilProfiles.size()];
                for (int i = 0; i < nrProfiles.length; i++) nrProfiles[i] = settings.noRecoilProfiles.get(i).name;
                addDropdownRow(col, tr("โปรไฟล์ NORECOIL", "NORECOIL profile"),
                        tr("เลือกค่าดีเลย์ของปืนแต่ละกระบอก (แก้ตัวเลขแล้วบันทึกในโปรไฟล์อัตโนมัติ)",
                                "Pick delay values per gun (edits save into the active profile automatically)"),
                        nrProfiles, settings.noRecoilProfileIndex, which -> {
                            settings.selectNoRecoilProfile(which);
                            commitSettings();
                            buildMenu();
                        });
                addActionRow(col, tr("บันทึกเป็นโปรไฟล์ใหม่", "Save as new profile"),
                        tr("ใช้ค่าดีเลย์ปัจจุบันสร้างโปรไฟล์ใหม่ (ตั้งชื่อตามปืนได้)", "Create a new profile from current delays (name it after a gun)"),
                        ACCENT_LIGHT, () -> showProfileNameDialog(
                                tr("บันทึกโปรไฟล์ NORECOIL ใหม่", "New NORECOIL profile"),
                                tr("เช่น M4A1 / AK / SMG", "e.g. M4A1 / AK / SMG"), "", name -> {
                                    settings.addNoRecoilProfile(name);
                                    commitSettings();
                                    buildMenu();
                                    Toast.makeText(this, tr("บันทึกโปรไฟล์แล้ว", "Profile saved"), Toast.LENGTH_SHORT).show();
                                }));
                if (nrProfiles.length > 1) {
                    addActionRow(col, tr("เปลี่ยนชื่อโปรไฟล์นี้", "Rename this profile"),
                            nrProfiles[settings.noRecoilProfileIndex], TEXT, () -> showProfileNameDialog(
                                    tr("เปลี่ยนชื่อโปรไฟล์ NORECOIL", "Rename NORECOIL profile"),
                                    tr("ชื่อโปรไฟล์", "Profile name"),
                                    nrProfiles[settings.noRecoilProfileIndex], name -> {
                                        settings.renameNoRecoilProfile(settings.noRecoilProfileIndex, name);
                                        commitSettings();
                                        buildMenu();
                                    }));
                    addActionRow(col, tr("ลบโปรไฟล์นี้", "Delete this profile"),
                            nrProfiles[settings.noRecoilProfileIndex], DANGER, () ->
                                    new AlertDialog.Builder(this)
                                            .setTitle(tr("ลบโปรไฟล์ NORECOIL?", "Delete NORECOIL profile?"))
                                            .setMessage(nrProfiles[settings.noRecoilProfileIndex])
                                            .setPositiveButton(tr("ลบ", "Delete"), (d, w) -> {
                                                if (settings.deleteNoRecoilProfile(settings.noRecoilProfileIndex)) {
                                                    commitSettings();
                                                    buildMenu();
                                                    Toast.makeText(this, tr("ลบโปรไฟล์แล้ว", "Profile deleted"), Toast.LENGTH_SHORT).show();
                                                }
                                            })
                                            .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
                                            .show());
                }
                TextView assistNote = textView(tr("ปุ่ม FIRE/Q-SCOPE/TRIG ที่เปิดในหน้านี้จะไปโผล่ในแท็บ ปุ่ม และตั้งค่าขนาด/ความโปร่งใส/ตำแหน่งได้ที่นั่น",
                        "Enabled FIRE/Q-SCOPE/TRIG buttons appear in the BUTTONS tab with size/opacity/position settings"), 11f, MUTED, false);
                assistNote.setPadding(dp(4), dp(6), dp(4), dp(10));
                col.addView(assistNote);
                break;
            }

            case TAB_DISPLAY: {
                col.addView(sectionHeader("OVERLAY"));
                addToggleRow(col, tr("จุดเล็ง (Crosshair)", "Crosshair"), tr("ค่าเริ่มต้น: เปิด", "Default: ON"), settings.drawCrosshair, v -> settings.drawCrosshair = v);
                break;
            }

            case TAB_BUTTONS: {
                col.addView(sectionHeader(tr("ปุ่มลอย", "FLOATING BUTTONS")));
                boolean anyBtn = false;
                if (settings.autoFireEnabled) {
                    anyBtn = true;
                    addButtonSettingsSection(col, "fire", tr("ปุ่ม FIRE", "FIRE button"));
                }
                if (settings.scopeEnabled) {
                    anyBtn = true;
                    addButtonSettingsSection(col, "scope", tr("ปุ่ม Q-SCOPE", "Q-SCOPE button"));
                }
                if (settings.triggerEnabled) {
                    anyBtn = true;
                    addButtonSettingsSection(col, "trig", tr("ปุ่ม TRIG", "TRIG button"));
                }
                if (settings.noRecoilEnabled) {
                    anyBtn = true;
                    addButtonSettingsSection(col, "norecoil", tr("ปุ่ม NORECOIL", "NORECOIL button"));
                }
                if (!anyBtn) {
                    TextView none = textView(tr("ยังไม่มีปุ่มที่เปิดใช้ • เปิด FIRE/Q-SCOPE/NORECOIL/TRIG ในแท็บ ช่วยเหลือ",
                            "No active buttons • enable FIRE/Q-SCOPE/NORECOIL/TRIG in ASSIST"), 11.5f, DANGER, false);
                    none.setPadding(dp(4), dp(0), dp(4), dp(8));
                    col.addView(none);
                }
                addActionRow(col, tr("จัดตำแหน่งปุ่มลอย", "Arrange floating buttons"),
                        tr("ลากย้ายปุ่ม และเลือกแต่ละปุ่มเพื่อปรับขนาด/ความโปร่งใส แล้วกดบันทึก",
                                "Drag buttons, pick each one to adjust size/opacity, then Save"),
                        ACCENT_LIGHT, this::enterButtonEdit);
                TextView btnNote = textView(tr("โหมดเล่นปกติ: ทุกปุ่มเป็นวงกลมและกดค้างใช้งาน จะไม่เลื่อนเมื่อกด • ต้องเข้าโหมดจัดตำแหน่งเพื่อย้าย/ปรับปุ่ม",
                        "Normal play: every button is circular and hold-only; it never moves while pressed • use layout mode to move/adjust buttons"), 11f, MUTED, false);
                btnNote.setPadding(dp(4), dp(6), dp(4), dp(10));
                col.addView(btnNote);
                break;
            }

            case TAB_INFO: {
                col.addView(sectionHeader(tr("แผงเมนู (PANEL)", "MENU PANEL")));
                addToggleRow(col, tr("แสดงไอคอนแผงเมนู", "Show panel icon"),
                        tr("ไอคอนมุมหัวแผง", "Icon at the panel header"), settings.showPanelIcon, v -> {
                            settings.showPanelIcon = v;
                            commitSettings();
                            buildMenu();
                        });
                String[] pcNames = "en".equals(lang) ? PANEL_COLOR_NAMES_EN : PANEL_COLOR_NAMES_TH;
                int pcSel = 0;
                for (int i = 0; i < PANEL_COLOR_VALUES.length; i++) {
                    if (PANEL_COLOR_VALUES[i] == settings.panelColor) pcSel = i;
                }
                addDropdownRow(col, tr("สีแผงเมนู", "Panel colour"),
                        tr("สีพื้นหลังของแผง", "Panel background colour"), pcNames, pcSel, which -> {
                            settings.panelColor = PANEL_COLOR_VALUES[which];
                            commitSettings();
                            applyPanelAppearance();
                        });
                String[] psNames = "en".equals(lang) ? PANEL_SIZE_NAMES_EN : PANEL_SIZE_NAMES_TH;
                addDropdownRow(col, tr("ขนาดแผงเมนู", "Panel size"),
                        tr("ลดขนาด panel ถ้ารู้สึกใหญ่เกินไป", "Shrink the panel if it feels too large"),
                        psNames, EspSettings.clamp(settings.panelSize, 0, 2), which -> {
                            settings.panelSize = which;
                            commitSettings();
                            buildMenu();
                        });
                addSliderRow(col, tr("ความโปร่งใสของแผงเมนู", "Menu panel opacity"),
                        tr("40-100% (ค่าเริ่มต้น 70%)", "40-100% (default 70%)"),
                        40, 100, 1, settings.panelOpacity, v -> v + "%", v -> {
                            settings.panelOpacity = v;
                            applyPanelAppearance();
                        });

                col.addView(sectionHeader(tr("ประสิทธิภาพ", "PERFORMANCE")));
                addToggleRow(col, tr("ปลดล็อค FPS ตามรีเฟรชเรตจอ (>60Hz)", "Unlock FPS to display refresh (>60 Hz)"),
                        tr("ขออัตรารีเฟรชสูงสุดของจอให้หน้าต่างและพื้นผิว GeckoView (ค่าเริ่มต้น: เปิด)",
                                "Request the display's max refresh for the window/surface (default: ON)"),
                        settings.unlockHighRefresh, v -> settings.unlockHighRefresh = v);

                col.addView(sectionHeader(tr("สถานะคีย์", "KEY STATUS")));
                LinearLayout keyRow = rowContainer(tr("สถานะคีย์", "Key status"),
                        keyTail.isEmpty() ? tr("ยังไม่ได้เปิดใช้งาน", "Not activated")
                                : "••••" + keyTail + (licensePlan.isEmpty() ? "" : " • " + licensePlan), TEXT, null);
                menuKeyTimeView = textView("00:00:00", 13f, GREEN, true);
                LinearLayout.LayoutParams ktLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ktLp.leftMargin = dp(8);
                keyRow.addView(menuKeyTimeView, ktLp);
                col.addView(keyRow);
                col.addView(rowContainer(tr("หมดอายุ", "Expires"), expiryDateText(), TEXT, null));
            addActionRow(col, tr("รีเซ็ตค่าเริ่มต้น", "Reset defaults"),
                        tr("คืนค่า ASSIST / Display / ปุ่ม / แผงเมนู เป็นค่าเริ่มต้น", "Reset ASSIST / Display / Buttons / Panel to defaults"), TEXT, () -> {
                            settings.reset();
                            fireHeld = false;
                            trigHeld = false;
                            scopeHeld = false;
                            noRecoilHeld = false;
                            cancelOnceShot(0);
                            cancelOnceShot(2);
                            cancelOnceShot(3);
                            commitSettings();
                            buildMenu();
                            Toast.makeText(this, tr("รีเซ็ตค่าเริ่มต้นแล้ว", "Defaults restored"), Toast.LENGTH_SHORT).show();
                        });
                updateKeyStatusViews();
                break;
            }
            default:
                break;
        }
    }

    private void buildMenu() {
        if (!inGame || modalLayer == null) return;
        modalMode = MODE_MENU;
        modalLayer.removeAllViews();
        modalLayer.setVisibility(View.VISIBLE);
        menuKeyStatusView = null;
        menuKeyTimeView = null;

        View scrim = new View(this);
        scrim.setBackgroundColor(0x88000000);
        scrim.setClickable(true);
        scrim.setOnClickListener(v -> closeModal());
        modalLayer.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int pidx = EspSettings.clamp(settings.panelSize, 0, 2);
        int panelW = Math.min(dp(PANEL_SIZE_DP[pidx][0]), screenW - dp(20));
        int panelH = Math.min(screenH - dp(32), dp(PANEL_SIZE_DP[pidx][1]));
        int defX = Math.max(0, (screenW - panelW) / 2);
        int defY = Math.max(0, (screenH - panelH) / 2);
        panelPosX = Math.max(0, Math.min(Math.max(0, screenW - panelW), posPrefs.getInt("panel_x", defX)));
        panelPosY = Math.max(0, Math.min(Math.max(0, screenH - panelH), posPrefs.getInt("panel_y", defY)));

        LinearLayout panel = new LinearLayout(this);
        menuPanel = panel;
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(roundedStroke(settings.panelColor, BORDER, 12f));
        panel.setPadding(dp(10), dp(8), dp(10), dp(8));
        panel.setClickable(true);
        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(panelW, panelH);
        panelLp.gravity = Gravity.TOP | Gravity.START;
        panelLp.leftMargin = panelPosX;
        panelLp.topMargin = panelPosY;
        menuPanelLp = panelLp;
        modalLayer.addView(panel, panelLp);
        applyPanelAppearance();

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(4), dp(2), 0, dp(4));
        header.setClickable(true);
        panel.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        if (settings.showPanelIcon) {
            ImageView logo = new ImageView(this);
            logo.setImageResource(R.drawable.gamepanel_logo);
            logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(32), dp(32));
            logoLp.rightMargin = dp(8);
            header.addView(logo, logoLp);
        }

        TextView title = textView(BRAND, 13.5f, TEXT, true);
        title.setSingleLine(true);
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button close = button("✕", 0x2EFF453A, DANGER, 15f, true);
        close.setPadding(dp(10), 0, dp(10), 0);
        close.setContentDescription(tr("ปิดเมนู", "Close menu"));
        close.setOnClickListener(v -> closeModal());
        header.addView(close, new LinearLayout.LayoutParams(
                dp(32), dp(30)));

        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        header.setOnTouchListener(new View.OnTouchListener() {
            float downRawX, downRawY;
            int startX, startY;
            boolean dragging;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        startX = panelPosX;
                        startY = panelPosY;
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = event.getRawX() - downRawX;
                        float dy = event.getRawY() - downRawY;
                        if (!dragging && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) dragging = true;
                        if (dragging && menuPanel != null && menuPanelLp != null) {
                            int maxX = Math.max(0, screenW - panelW);
                            int maxY = Math.max(0, screenH - panelH);
                            panelPosX = Math.max(0, Math.min(maxX, Math.round(startX + dx)));
                            panelPosY = Math.max(0, Math.min(maxY, Math.round(startY + dy)));
                            menuPanelLp.leftMargin = panelPosX;
                            menuPanelLp.topMargin = panelPosY;
                            menuPanel.setLayoutParams(menuPanelLp);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (dragging) {
                            posPrefs.edit().putInt("panel_x", panelPosX).putInt("panel_y", panelPosY).apply();
                        }
                        dragging = false;
                        return true;
                    default:
                        return false;
                }
            }
        });

        menuKeyStatusView = textView("", 11f, GREEN, true);
        menuKeyStatusView.setVisibility(View.GONE);
        panel.addView(menuKeyStatusView, new LinearLayout.LayoutParams(0, 0));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        panel.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setBackground(roundedBg(0x90141418, 12f));
        rail.setPadding(dp(4), dp(6), dp(4), dp(6));
        body.addView(rail, new LinearLayout.LayoutParams(dp(84f), ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView tabScroll = new ScrollView(this);
        tabScroll.setVerticalScrollBarEnabled(false);
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.VERTICAL);
        tabScroll.addView(tabs, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < TAB_COUNT; i++) addTab(tabs, i, tabName(i));
        rail.addView(tabScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button langBtn = button("en".equals(lang) ? "ไทย" : "EN", SURFACE, TEXT, 11f, true);
        langBtn.setContentDescription(tr("เปลี่ยนภาษาเป็นอังกฤษ", "Switch language to Thai"));
        langBtn.setOnClickListener(v -> {
            lang = "en".equals(lang) ? "th" : "en";
            uiPrefs.edit().putString("lang", lang).apply();
            buildMenu();
        });
        LinearLayout.LayoutParams langLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(28));
        langLp.bottomMargin = dp(2);
        rail.addView(langBtn, langLp);

        Button exitBtn = button(tr("ปิดเกม", "Close game"), DANGER, Color.WHITE, 11f, true);
        exitBtn.setContentDescription(tr("ปิดเกมและออกจากแอป", "Close game and exit app"));
        exitBtn.setOnClickListener(v -> confirmCloseGame());
        rail.addView(exitBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(32)));

        ScrollView contentScroll = new ScrollView(this);
        contentScroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(8), 0, dp(2), dp(4));
        contentScroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(contentScroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        buildTabContent(content, selectedTab);
        updateKeyStatusViews();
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
            try {
                session.setActive(true);
            } catch (Throwable ignored) {
            }
        }
        if (authSession != null) {
            try {
                authSession.setActive(true);
            } catch (Throwable ignored) {
            }
        }
        updateKeyStatusViews();
        startKeyTicker();
        pushGuardPolicy();
        pushCtrlConfig(true);
        refreshFrameRateForState();
    }

    @Override
    protected void onPause() {
        resumed = false;
        clearMaxRefreshRate();
        stopKeyTicker();
        if (buttonEditMode) exitButtonEdit(false, false);
        fireHeld = false;
        trigHeld = false;
        scopeHeld = false;
        noRecoilHeld = false;
        cancelOnceShot(0);
        cancelOnceShot(2);
        cancelOnceShot(3);
        if (fireFab != null) fireFab.setHolding(false);
        if (trigFab != null) trigFab.setHolding(false);
        if (scopeFab != null) scopeFab.setHolding(false);
        if (noRecoilFab != null) noRecoilFab.setHolding(false);
        clearForwardedTouch();
        pushCtrlConfig(true);
        if (session != null) {
            try {
                session.setActive(false);
            } catch (Throwable ignored) {
            }
        }
        if (authSession != null) {
            try {
                authSession.setActive(false);
            } catch (Throwable ignored) {
            }
        }
        super.onPause();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // Route hardware/emulator Back to the Activity even while GeckoView has focus.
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
        if (modalLayer != null && modalLayer.getVisibility() == View.VISIBLE) {
            closeModal();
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
        closeDiscordAuth();
        closeSession();
        super.onDestroy();
    }
}

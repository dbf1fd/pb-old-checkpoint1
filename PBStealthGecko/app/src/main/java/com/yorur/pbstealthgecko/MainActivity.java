package com.yorur.pbstealthgecko;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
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
    public static final String BRAND = "YORUR5R5 PBMTH-v0.3.6 (MOBILE)";
    public static final String VERSION_LABEL = "0.3.6";

    private static final int MODE_NONE = 0;
    private static final int MODE_MENU = 1;

    private static final int TAB_ESP = 0;
    private static final int TAB_AIM = 1;
    private static final int TAB_TURBO = 2;
    private static final int TAB_ASSIST = 3;
    private static final int TAB_DISPLAY = 4;
    private static final int TAB_BUTTONS = 5;
    private static final int TAB_INFO = 6;
    private static final int TAB_COUNT = 7;

    private static final int BG = 0xFF0B0F14;
    private static final int PANEL = 0xFF111821;
    private static final int SURFACE = 0xFF151C26;
    private static final int BORDER = 0xFF243244;
    private static final int TEXT = 0xFFE6EDF3;
    private static final int MUTED = 0xFF8B98A8;
    private static final int ACCENT = 0xFF1F6FEB;
    private static final int ACCENT_LIGHT = 0xFF79C0FF;
    private static final int GREEN = 0xFF3FB950;
    private static final int DANGER = 0xFFF85149;

    private static final String[] COLOR_NAMES_TH = {"แดง", "เขียว", "ฟ้า", "เหลือง", "ส้ม", "ม่วง", "ชมพู", "ขาว"};
    private static final String[] COLOR_NAMES_EN = {"Red", "Green", "Cyan", "Yellow", "Orange", "Purple", "Pink", "White"};
    private static final int[] COLOR_VALUES = {
            0xFFFF4040, 0xFF40DC80, 0xFF00E5FF, 0xFFFFD740,
            0xFFFF8A3D, 0xFFB388FF, 0xFFFF5CB8, 0xFFFFFFFF
    };

    private static final String[] BONE_VALUES = {"head", "neck", "chest", "pelvis", "auto"};
    private static final String[] PRESET_VALUES = {
            "left_top", "left_mid", "left_bottom", "right_top", "right_mid", "right_bottom", "custom"
    };
    private static final String[] PANEL_COLOR_NAMES_TH = {"กรมท่า (ค่าเริ่มต้น)", "ดำ", "เทาถ่าน", "เขียวเข้ม", "ม่วงเข้ม"};
    private static final String[] PANEL_COLOR_NAMES_EN = {"Navy (default)", "Black", "Slate", "Dark green", "Dark purple"};
    private static final int[] PANEL_COLOR_VALUES = {0xFF111821, 0xFF0A0A0A, 0xFF1E293B, 0xFF0F2A22, 0xFF241633};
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
    private FloatingControlView holdAimFab;
    private FloatingControlView fireFab, trigFab;
    private LinearLayout buttonEditBar;
    private FrameLayout.LayoutParams buttonEditBarLp;
    private boolean buttonEditMode;
    private String editSelected = "aim";
    private int editSnapAimSize, editSnapAimOpacity, editSnapFireSize, editSnapFireOpacity, editSnapTrigSize, editSnapTrigOpacity;
    private final java.util.List<FloatingControlView> editFabs = new java.util.ArrayList<>();
    private final java.util.List<int[]> editStarts = new java.util.ArrayList<>();
    private FrameLayout modalLayer;
    private int modalMode = MODE_NONE;
    private int selectedTab = TAB_ESP;

    private LinearLayout menuPanel;
    private FrameLayout.LayoutParams menuPanelLp;
    private int panelPosX, panelPosY;
    private TextView menuKeyStatusView;
    private TextView menuKeyTimeView;
    private TextView menuAimStatusView;

    private GeckoSession session;
    private WebExtension extension;
    private WebExtension.Port bgPort;

    private boolean inGame;
    private boolean resumed;
    private boolean tickerRunning;
    private long keyExpiresAt;
    private String keyTail = "";
    private EspOverlayView.Frame lastFrame;
    private String guardStatus = "guard: waiting";
    private String probeStatus = "";
    private boolean guardPassed;
    private boolean holdPressed;
    private boolean fireHeld, trigHeld;
    private boolean gameFireHeld;
    private String ctrlMode = "", ctrlId = "", ctrlPart = "", ctrlFm = "";
    private boolean ctrlFire, ctrlTrig;
    private String lastCtrlConfig = "";
    private long lastOverlayStatusAt;
    private String licenseKey = "", licensePlan = "", licenseError = "";
    private long licenseExpiresSec;
    private boolean licenseBusy;
    private long lastHeartbeatAt;
    private long lastGuardRefreshAt;
    private GuardPolicyClient.Info guardPolicy;
    private String reportedGuardKey = "";
    private float aimVw = 0f, aimVh = 0f;
    private boolean currentAimActive;
    private boolean aimOk;
    private boolean aimFull;
    private String aimLockId = "";
    private String aimPart = "";
    private String aimWhy = "";
    private float aimCx = Float.NaN, aimCy = Float.NaN, aimRadius = 0f;
    private float aimSx = Float.NaN, aimSy = Float.NaN;
    private String lastAimConfig = "";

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
                    lastAimConfig = "";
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
                lastAimConfig = "";
                lastCtrlConfig = "";
                pushGuardPolicy();
                pushAimConfig(true);
                pushCtrlConfig(true);
                pushPollConfig(resumed && inGame);
            });
        }
    };

    // Main thread only: bgPort is confined to mainHandler so Gecko callbacks cannot race pushes.
    private void dropBgPort() {
        WebExtension.Port port = bgPort;
        bgPort = null;
        lastAimConfig = "";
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

    private GeckoRuntime ensureRuntime() {
        if (sharedRuntime == null) {
            GeckoRuntimeSettings settings = new GeckoRuntimeSettings.Builder()
                    .remoteDebuggingEnabled(false)
                    .consoleOutput(false)
                    .aboutConfigEnabled(false)
                    .javaScriptEnabled(true)
                    .build();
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

    private GradientDrawable swatchDrawable(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        d.setStroke(Math.max(1, dp(1.5f)), 0xFFB8C4D0);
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
        box.setPadding(dp(24), dp(22), dp(24), dp(22));
        box.setBackground(roundedStroke(PANEL, BORDER, 12f));
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int boxW = Math.min(dp(400), Math.max(dp(260), screenW - dp(32)));
        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(
                boxW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        center.addView(box, boxLp);
        box.setClickable(true);

        TextView title = textView(BRAND, 19f, ACCENT_LIGHT, true);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView sub = textView("ShootingPoint MOBILE", 12.5f, MUTED, false);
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
                if (changed) {
                    pushGuardPolicy();
                    updateOverlayWaiting();
                }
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

    private void pushPollConfig(boolean enabled) {
        if (bgPort == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("type", "poll_config");
            o.put("enabled", enabled);
            bgPort.postMessage(o);
        } catch (Throwable ignored) {
        }
    }

    private void refreshOverlayStatus(boolean force) {
        if (overlay == null) return;
        long now = System.currentTimeMillis();
        if (!force && now - lastOverlayStatusAt < 250L) return;
        lastOverlayStatusAt = now;
        overlay.setStatus(buildStatusText(lastFrame));
    }

    private void pushCtrlConfig(boolean force) {
        if (bgPort == null || settings == null) return;
        try {
            boolean can = resumed && guardPassed;
            boolean anyTurbo = settings.turboFastReload || settings.turboFastSwitch || settings.turboNoRecoil || settings.turboNoSpread;
            boolean fireOn = can && fireHeld && settings.autoFireEnabled;
            boolean trigOn = can && trigHeld && settings.triggerEnabled;
            boolean turboOn = can && anyTurbo;
            boolean aimFireOn = can && settings.aimEnabled && "fire".equals(settings.aimTrigger);
            JSONObject o = new JSONObject();
            o.put("type", "ctrl_config");
            o.put("enabled", can);
            o.put("fireOn", fireOn);
            o.put("fireSwap", settings.autoFireEnabled);
            o.put("fireGun", "secondary".equals(settings.autoFireGun) ? "secondary" : "primary");
            o.put("fireGunDelayMs", settings.fireGunDelayMs);
            o.put("triggerOn", trigOn);
            o.put("trigger", settings.triggerEnabled);
            o.put("turboOn", turboOn);
            o.put("aimFireOn", aimFireOn);
            o.put("turboReload", settings.turboFastReload);
            o.put("turboSwitch", settings.turboFastSwitch);
            o.put("noRecoil", settings.turboNoRecoil);
            o.put("noSpread", settings.turboNoSpread);
            o.put("reloadPct", settings.turboReloadPct);
            o.put("swapPct", settings.turboSwapPct);
            o.put("recoilPct", settings.turboRecoilPct);
            o.put("spreadPct", settings.turboSpreadPct);
            o.put("block", settings.aimBlock == null ? "" : settings.aimBlock);
            String encoded = o.toString();
            if (!force && encoded.equals(lastCtrlConfig)) return;
            lastCtrlConfig = encoded;
            bgPort.postMessage(o);
        } catch (Throwable ignored) {
        }
    }

    private static int blendColor(int a, int b, float t) {
        int ar = (a >> 16) & 0xff, ag = (a >> 8) & 0xff, ab = a & 0xff;
        int br = (b >> 16) & 0xff, bg = (b >> 8) & 0xff, bb = b & 0xff;
        int r = Math.round(ar * (1f - t) + br * t);
        int g = Math.round(ag * (1f - t) + bg * t);
        int bl = Math.round(ab * (1f - t) + bb * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private void applyPanelAppearance() {
        if (menuPanel == null || settings == null) return;
        int base = settings.panelColor & 0x00FFFFFF;
        int fill = 0xFF000000 | base;
        int border = blendColor(fill, 0xFFFFFFFF, 0.16f);
        menuPanel.setBackground(roundedStroke(fill, border, 12f));
        menuPanel.setAlpha(EspSettings.clamp(settings.panelOpacity, 40, 100) / 100f);
        menuPanel.invalidate();
    }

    private String buttonKey(FloatingControlView fab) {
        if (fab == holdAimFab) return "aim";
        if (fab == fireFab) return "fire";
        if (fab == trigFab) return "trig";
        return "";
    }

    private int buttonSize(String key) {
        if ("fire".equals(key)) return settings.fireButtonSize;
        if ("trig".equals(key)) return settings.trigButtonSize;
        return settings.aimButtonSize;
    }

    private void setButtonSize(String key, int value) {
        int v = EspSettings.clamp(value, 44, 96);
        if ("fire".equals(key)) settings.fireButtonSize = v;
        else if ("trig".equals(key)) settings.trigButtonSize = v;
        else settings.aimButtonSize = v;
    }

    private int buttonOpacity(String key) {
        if ("fire".equals(key)) return settings.fireButtonOpacity;
        if ("trig".equals(key)) return settings.trigButtonOpacity;
        return settings.aimButtonOpacity;
    }

    private void setButtonOpacity(String key, int value) {
        int v = EspSettings.clamp(value, 30, 100);
        if ("fire".equals(key)) settings.fireButtonOpacity = v;
        else if ("trig".equals(key)) settings.trigButtonOpacity = v;
        else settings.aimButtonOpacity = v;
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
        if ("aim".equals(key) && !posPrefs.contains("aim_x") && !posPrefs.contains("aim_y")) {
            int[] xy = presetXY(currentAimPreset(), size);
            x = xy[0];
            y = xy[1];
        } else {
            int defX = Math.max(0, sw - size - dp(16));
            int defY = Math.max(0, Math.round(sh * defaultFrac) - size / 2);
            x = clampInt(posPrefs.getInt(kx, defX), 0, Math.max(0, sw - size));
            y = clampInt(posPrefs.getInt(ky, defY), 0, Math.max(0, sh - size));
        }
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
        boolean showAim = settings.aimEnabled && "button".equals(settings.aimTrigger);
        boolean showFire = settings.autoFireEnabled;
        boolean showTrig = settings.triggerEnabled;
        applyControlFab(holdAimFab, "aim", settings.aimButtonSize, settings.aimButtonOpacity, showAim, sw, sh, 0.50f);
        applyControlFab(fireFab, "fire", settings.fireButtonSize, settings.fireButtonOpacity, showFire, sw, sh, 0.60f);
        applyControlFab(trigFab, "trig", settings.trigButtonSize, settings.trigButtonOpacity, showTrig, sw, sh, 0.74f);
        if (!showAim) { holdPressed = false; if (holdAimFab != null) holdAimFab.setHolding(false); }
        if (!showFire) { fireHeld = false; if (fireFab != null) fireFab.setHolding(false); }
        if (!showTrig) { trigHeld = false; if (trigFab != null) trigFab.setHolding(false); }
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

    private String boneLabel(String value) {
        if (value == null) value = "head";
        switch (value) {
            case "neck": return tr("คอ", "Neck");
            case "chest": return tr("อก", "Chest");
            case "pelvis": return tr("ลำตัว", "Pelvis");
            case "auto": return tr("อัตโนมัติ", "Auto");
            case "head":
            default: return tr("หัว", "Head");
        }
    }

    private String nextBone(String current) {
        for (int i = 0; i < BONE_VALUES.length; i++) {
            if (BONE_VALUES[i].equals(current)) return BONE_VALUES[(i + 1) % BONE_VALUES.length];
        }
        return "head";
    }

    private boolean computeAimActive() {
        if (!(resumed && settings.aimEnabled && guardPassed)) return false;
        if ("button".equals(settings.aimTrigger)) return holdPressed;
        return gameFireHeld;
    }

    private void pushAimConfig(boolean force) {
        if (bgPort == null || settings == null) return;
        currentAimActive = computeAimActive();
        try {
            JSONObject o = new JSONObject();
            o.put("type", "aim_config");
            o.put("enabled", settings.aimEnabled);
            o.put("active", currentAimActive);
            o.put("smooth", settings.aimSmooth);
            o.put("fovDegMode", settings.aimFovDegMode);
            o.put("fovDeg", settings.aimFovDeg);
            o.put("fovPx", settings.aimFovPx);
            o.put("bone", settings.aimBone);
            o.put("block", settings.aimBlock == null ? "" : settings.aimBlock);
            o.put("visibleOnly", settings.aimVisibleOnly);
            o.put("predictMs", settings.aimPredictMs);
            o.put("track", settings.aimTrack);
            o.put("hideLock", !settings.aimShowLock);
            String encoded = o.toString();
            if (!force && encoded.equals(lastAimConfig)) return;
            lastAimConfig = encoded;
            bgPort.postMessage(o);
        } catch (Throwable ignored) {
        }
    }

    private void resetAimState() {
        aimOk = false;
        aimFull = false;
        aimLockId = "";
        aimPart = "";
        aimWhy = "";
        aimCx = Float.NaN;
        aimCy = Float.NaN;
        aimRadius = 0f;
        aimSx = Float.NaN;
        aimSy = Float.NaN;
        updateAimOverlay();
        updateAimStatusUi();
    }

    private void updateAimOverlay() {
        if (overlay == null) return;
        overlay.setAimState(settings.aimEnabled, currentAimActive, aimOk, aimLockId, aimWhy,
                aimCx, aimCy, aimRadius, aimFull, aimSx, aimSy);
    }

    private void updateAimStatusUi() {
        if (menuAimStatusView == null) return;
        if (!settings.aimEnabled) {
            menuAimStatusView.setText("AIM: OFF");
            menuAimStatusView.setTextColor(MUTED);
            return;
        }
        StringBuilder sb = new StringBuilder("AIM: ON");
        if ("button".equals(settings.aimTrigger)) {
            sb.append(holdPressed ? tr(" • กำลังกดค้าง", " • holding") : tr(" • กดค้างที่ปุ่ม AIM", " • hold AIM button"));
        } else {
            sb.append(gameFireHeld ? tr(" • ปุ่มยิงเกมถูกกด", " • game fire held") : tr(" • รอปุ่มยิงของเกม", " • waiting for game fire"));
        }
        if (!guardPassed) {
            sb.append(tr(" • รอ guard", " • waiting for guard"));
        } else if (aimOk) {
            sb.append(" • ").append(tr("ล็อก: ", "lock: ")).append(aimLockId.isEmpty() ? "?" : aimLockId);
            if (!aimPart.isEmpty()) sb.append(" [").append(aimPart).append("]");
        } else if (!aimWhy.isEmpty() && !"idle".equals(aimWhy)) {
            sb.append(" • ").append(aimWhy);
        }
        menuAimStatusView.setText(sb.toString());
        menuAimStatusView.setTextColor(aimOk ? GREEN : (currentAimActive ? ACCENT_LIGHT : MUTED));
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

    private String currentAimPreset() {
        if (posPrefs == null) return "right_mid";
        if (posPrefs.contains("aim_preset")) return posPrefs.getString("aim_preset", "right_mid");
        return posPrefs.contains("aim_x") ? "custom" : "right_mid";
    }

    private int[] presetXY(String preset, int size) {
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        int margin = dp(16f);
        int top = dp(72f);
        int mid = Math.max(0, (sh - size) / 2);
        int bottom = Math.max(0, sh - size - dp(24f));
        int left = margin;
        int right = Math.max(0, sw - size - margin);
        switch (preset) {
            case "left_top": return new int[]{left, top};
            case "left_mid": return new int[]{left, mid};
            case "left_bottom": return new int[]{left, bottom};
            case "right_top": return new int[]{right, top};
            case "right_bottom": return new int[]{right, bottom};
            case "right_mid":
            default: return new int[]{right, mid};
        }
    }

    private void selectAimPreset(String preset) {
        posPrefs.edit().putString("aim_preset", preset).apply();
        if (holdAimFab == null || "custom".equals(preset)) return;
        int size = holdAimFab.getWidth() > 0 ? holdAimFab.getWidth() : dp(settings.aimButtonSize);
        int[] xy = presetXY(preset, size);
        holdAimFab.setX(xy[0]);
        holdAimFab.setY(xy[1]);
        posPrefs.edit().putInt("aim_x", xy[0]).putInt("aim_y", xy[1]).apply();
    }

    private void applyAimButtonSize() {
        applyActionButtons();
    }

    private boolean isEditKeyEnabled(String key) {
        if ("aim".equals(key)) return settings.aimEnabled && "button".equals(settings.aimTrigger);
        if ("fire".equals(key)) return settings.autoFireEnabled;
        if ("trig".equals(key)) return settings.triggerEnabled;
        return false;
    }

    private LinearLayout buildButtonEditBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setPadding(dp(10), dp(6), dp(10), dp(8));
        bar.setBackground(roundedStroke(0xF2111821, BORDER, 10f));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView hint = textView(tr("ลากปุ่มเพื่อย้าย • เลือกปุ่มเพื่อปรับขนาด/ความโปร่งใส",
                "Drag a button to move • pick one to adjust size/opacity"), 12f, TEXT, true);
        top.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        for (final String key : new String[]{"aim", "fire", "trig"}) {
            if (!isEditKeyEnabled(key)) continue;
            String label = "aim".equals(key) ? "AIM" : ("fire".equals(key) ? "FIRE" : "TRIG");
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
                : ("trig".equals(selected) ? tr("ปุ่ม TRIG", "TRIG button") : tr("ปุ่ม AIM", "AIM button"));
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
            buttonEditBarLp = new FrameLayout.LayoutParams(Math.min(dp(560f), sw - dp(16)),
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            buttonEditBarLp.topMargin = dp(8);
        }
        buttonEditBar.setLayoutParams(buttonEditBarLp);
        buttonEditBar.setVisibility(buttonEditMode ? View.VISIBLE : View.GONE);
        gameRoot.addView(buttonEditBar);
        if (buttonEditMode) buttonEditBar.bringToFront();
    }

    private void enterButtonEdit() {
        if (holdAimFab == null) return;
        FloatingControlView[] all = {holdAimFab, fireFab, trigFab};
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
        editSnapAimSize = settings.aimButtonSize;
        editSnapAimOpacity = settings.aimButtonOpacity;
        editSnapFireSize = settings.fireButtonSize;
        editSnapFireOpacity = settings.fireButtonOpacity;
        editSnapTrigSize = settings.trigButtonSize;
        editSnapTrigOpacity = settings.trigButtonOpacity;
        editSelected = buttonKey(editFabs.get(0));
        closeModal();
        buttonEditMode = true;
        holdPressed = false;
        fireHeld = false;
        trigHeld = false;
        if (holdAimFab != null) holdAimFab.setHolding(false);
        if (fireFab != null) fireFab.setHolding(false);
        if (trigFab != null) trigFab.setHolding(false);
        for (FloatingControlView fab : editFabs) {
            fab.setEditMode(true);
            fab.bringToFront();
        }
        if (gearFab != null) gearFab.setVisibility(View.GONE);
        refreshButtonEditBar();
        if (overlay != null) overlay.setStatus(buildStatusText(lastFrame));
        pushAimConfig(false);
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
            settings.aimButtonSize = editSnapAimSize;
            settings.aimButtonOpacity = editSnapAimOpacity;
            settings.fireButtonSize = editSnapFireSize;
            settings.fireButtonOpacity = editSnapFireOpacity;
            settings.trigButtonSize = editSnapTrigSize;
            settings.trigButtonOpacity = editSnapTrigOpacity;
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
        if (overlay != null) overlay.setStatus(buildStatusText(lastFrame));
        if (toast) {
            Toast.makeText(this, save ? tr("บันทึกตำแหน่ง/ขนาด/ความโปร่งใสของปุ่มแล้ว", "Button layout saved")
                    : tr("ยกเลิกการจัดตำแหน่ง", "Placement cancelled"), Toast.LENGTH_SHORT).show();
        }
    }

    private FloatingControlView.Listener holdFabListener(final FloatingControlView fab, final int which) {
        return new FloatingControlView.Listener() {
            @Override
            public void onTap() {
            }

            @Override
            public void onHoldStart() {
                if (buttonEditMode) return;
                if (which == 0) fireHeld = true;
                else trigHeld = true;
                pushCtrlConfig(false);
                if (overlay != null) overlay.setStatus(buildStatusText(lastFrame));
            }

            @Override
            public void onHoldEnd() {
                if (which == 0) fireHeld = false;
                else trigHeld = false;
                fab.setHolding(false);
                pushCtrlConfig(false);
                if (overlay != null) overlay.setStatus(buildStatusText(lastFrame));
            }

            @Override
            public void onMoved(int x, int y) {
            }
        };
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

        int aimSize = dp(settings.aimButtonSize);
        holdAimFab = new FloatingControlView(this, true);
        holdAimFab.setListener(new FloatingControlView.Listener() {
            @Override
            public void onTap() {
            }

            @Override
            public void onHoldStart() {
                if (buttonEditMode) return;
                holdPressed = true;
                updateAimOverlay();
                updateAimStatusUi();
                pushAimConfig(false);
                if (overlay != null) overlay.setStatus(buildStatusText(lastFrame));
            }

            @Override
            public void onHoldEnd() {
                holdPressed = false;
                if (holdAimFab != null) holdAimFab.setHolding(false);
                updateAimOverlay();
                updateAimStatusUi();
                pushAimConfig(false);
                if (overlay != null) overlay.setStatus(buildStatusText(lastFrame));
            }

            @Override
            public void onMoved(int x, int y) {
                // Position is persisted on Save inside the layout editor.
            }
        });
        FrameLayout.LayoutParams aimLp = new FrameLayout.LayoutParams(aimSize, aimSize);
        aimLp.gravity = Gravity.TOP | Gravity.START;
        gameRoot.addView(holdAimFab, aimLp);

        fireFab = new FloatingControlView(this, true);
        fireFab.setLabel("FIRE");
        fireFab.setAccent(0xFFFF8A3D);
        fireFab.setListener(holdFabListener(fireFab, 0));
        FrameLayout.LayoutParams fireLp = new FrameLayout.LayoutParams(aimSize, aimSize);
        fireLp.gravity = Gravity.TOP | Gravity.START;
        gameRoot.addView(fireFab, fireLp);

        trigFab = new FloatingControlView(this, true);
        trigFab.setLabel("TRIG");
        trigFab.setAccent(0xFFF85149);
        trigFab.setListener(holdFabListener(trigFab, 1));
        FrameLayout.LayoutParams trigLp = new FrameLayout.LayoutParams(aimSize, aimSize);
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
        updateOverlayWaiting();
        startKeyTicker();
        pushAimConfig(true);
        pushCtrlConfig(true);
        pushPollConfig(true);
    }

    private void finishGame() {
        exitButtonEdit(false, false);
        closeModal();
        inGame = false;
        holdPressed = false;
        fireHeld = false;
        trigHeld = false;
        gameFireHeld = false;
        pushCtrlConfig(true);
        pushPollConfig(false);
        hideKeyboard(keyInput);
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
        menuAimStatusView = null;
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
        if (overlay != null) {
            overlay.setSettings(settings);
            overlay.setStatus(buildStatusText(lastFrame));
        }
        updateAimOverlay();
        pushAimConfig(false);
        pushCtrlConfig(false);
        updateAimStatusUi();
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

    private void createSessionAndLoad() {
        if (geckoView == null) buildGameScreenIfNeeded();

        GeckoSessionSettings ss = new GeckoSessionSettings();
        ss.setUseTrackingProtection(false);
        ss.setSuspendMediaWhenInactive(false);
        ss.setAllowJavascript(true);
        ss.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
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
                mainHandler.post(() -> {
                    probeStatus = "";
                    lastFrame = null;
                    guardPassed = false;
                    lastAimConfig = "";
                    resetAimState();
                    lastCtrlConfig = "";
                    if (overlay != null) {
                        overlay.setFrame(null);
                        updateOverlayWaiting();
                    }
                    pushAimConfig(true);
                    pushCtrlConfig(true);
                });
            }

            @Override
            public void onPageStop(GeckoSession session, boolean success) {
                // ESP updates arrive via the native port; no JS bridge in page globals.
            }
        });

        session = s;
        session.open(runtime);
        geckoView.setSession(session);
        session.loadUri(GAME_URL);

        if (overlay != null) {
            lastFrame = null;
            overlay.setFrame(null);
            overlay.setSettings(settings);
            updateOverlayWaiting();
        }
    }

    private void closeSession() {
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
        lastFrame = null;
        resetAimState();
        lastAimConfig = "";
        lastCtrlConfig = "";
        pushAimConfig(true);
        pushCtrlConfig(true);
        if (overlay != null) overlay.setFrame(null);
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
                    Toast.makeText(this, "extension boot error: " + t.getMessage(), Toast.LENGTH_LONG).show();
                }
                return;
            }
            if ("status".equals(type)) {
                String code = m.optString("code", "");
                String file = m.optString("file", "");
                String sha = m.optString("sha", "");
                String error = m.optString("error", "");

                if ("page_ready".equals(code)) {
                    probeStatus = "";
                } else if (code.startsWith("probe_") || code.startsWith("webrequest_") || code.startsWith("filter_")) {
                    probeStatus = error.isEmpty() ? code : code + ": " + error;
                }

                if (code.startsWith("guard_") || code.startsWith("filter_") || code.startsWith("webrequest_")) {
                    guardStatus = formatGuardStatus(code, file, sha, error);
                    boolean was = guardPassed;
                    guardPassed = "guard_patched".equals(code);
                    if (was != guardPassed) {
                        lastAimConfig = "";
                        lastCtrlConfig = "";
                        resetAimState();
                        pushAimConfig(true);
                        pushCtrlConfig(true);
                    }
                    if ("guard_unverified".equals(code) || "guard_pattern_missing".equals(code)) {
                        String fullSha = m.optString("fullSha", sha);
                        reportGuardOnce(file, fullSha, VERSION_LABEL);
                    }
                }
                updateOverlayWaiting();
            } else if ("frame".equals(type)) {
                Object data = m.opt("data");
                JSONObject frameObj = null;
                try {
                    if (data instanceof JSONObject) frameObj = (JSONObject) data;
                    else if (data instanceof String) frameObj = new JSONObject((String) data);
                } catch (Throwable ignored) {
                }
                EspOverlayView.Frame frame = EspOverlayView.Frame.parse(frameObj);
                lastFrame = frame;
                if (overlay != null) {
                    overlay.setFrame(frame);
                    refreshOverlayStatus(false);
                }
            } else if ("aim".equals(type)) {
                aimOk = m.optBoolean("ok", false);
                aimLockId = m.optString("id", "");
                aimPart = m.optString("part", "");
                aimWhy = m.optString("why", "");
                aimFull = m.optBoolean("full", false);
                aimSx = m.isNull("sx") ? Float.NaN : (float) m.optDouble("sx", Double.NaN);
                aimSy = m.isNull("sy") ? Float.NaN : (float) m.optDouble("sy", Double.NaN);
                aimCx = m.isNull("cx") ? Float.NaN : (float) m.optDouble("cx", Double.NaN);
                aimCy = m.isNull("cy") ? Float.NaN : (float) m.optDouble("cy", Double.NaN);
                aimRadius = (float) m.optDouble("radius", 0);
                aimVw = (float) m.optDouble("vw", 0);
                aimVh = (float) m.optDouble("vh", 0);
                if (overlay != null) overlay.setAimViewport(aimVw, aimVh);
                if (!Float.isFinite(aimSx) || !Float.isFinite(aimSy)) aimOk = false;
                updateAimOverlay();
                updateAimStatusUi();
                refreshOverlayStatus(false);
            } else if ("ctrl".equals(type)) {
                boolean ok = m.optBoolean("ok", false);
                ctrlMode = ok ? m.optString("mode", "") : m.optString("why", "");
                ctrlFm = m.optString("fm", "");
                ctrlId = m.optString("id", "");
                ctrlPart = m.optString("part", "");
                ctrlFire = m.optBoolean("fire", false);
                ctrlTrig = m.optBoolean("trig", false);
                boolean newGameFire = m.optBoolean("gameFire", false);
                if (newGameFire != gameFireHeld) {
                    gameFireHeld = newGameFire;
                    pushAimConfig(false);
                    updateAimOverlay();
                    updateAimStatusUi();
                    refreshOverlayStatus(true);
                } else {
                    refreshOverlayStatus(false);
                }
            }
        });
    }

    private String formatGuardStatus(String code, String file, String sha, String error) {
        switch (code) {
            case "guard_patched": {
                String shortName = file.replace("pb-guard-", "").replace(".js", "");
                return "guard: patched " + shortName + " " + sha;
            }
            case "guard_unverified":
                return "guard: unverified (ESP waits)";
            case "guard_pattern_missing":
                return "guard: pattern missing (ESP waits)";
            case "filter_unavailable":
                return "guard: stream filter unavailable";
            case "webrequest_unavailable":
                return "guard: webRequest unavailable";
            case "filter_error":
                return "guard: stream error";
            default:
                return "guard: " + (error.isEmpty() ? code : error);
        }
    }

    private String buildStatusText(EspOverlayView.Frame frame) {
        StringBuilder sb = new StringBuilder(BRAND).append("  ");
        sb.append("ESP:").append(settings.espEnabled ? "ON" : "off");
        sb.append("  AIM:").append(settings.aimEnabled ? "ON" : "off");
        if (settings.aimEnabled) {
            if ("button".equals(settings.aimTrigger)) sb.append(holdPressed ? " [hold]" : " [wait]");
            else sb.append(gameFireHeld ? " [fire]" : " [wait]");
            if (aimOk) sb.append("  lock:").append(aimLockId.isEmpty() ? "?" : aimLockId);
            else if (!aimWhy.isEmpty() && !"idle".equals(aimWhy)) sb.append("  aim:").append(aimWhy);
        }
        if (fireHeld) {
            sb.append("  FIRE:").append(ctrlMode == null || ctrlMode.isEmpty() ? "off" : ctrlMode);
            if (ctrlFire) sb.append("+shoot");
        }
        if (trigHeld) sb.append("  TRIG:").append(ctrlTrig ? "on" : "wait");
        if (frame != null && frame.ok) {
            int enemies = 0;
            for (EspOverlayView.Player pl : frame.players) {
                boolean enemy = frame.myTeam < 0 || pl.team < 0 || pl.team != frame.myTeam;
                if (enemy) enemies++;
            }
            sb.append("  actors:").append(frame.players.size()).append("  enemies:").append(enemies);
        } else if (frame != null && !frame.why.isEmpty()) {
            sb.append("  waiting:").append(frame.why);
        }
        String guardLine = guardStatus;
        if (!probeStatus.isEmpty()) guardLine += " | " + probeStatus;
        return sb.toString() + "\n" + guardLine;
    }

    private void updateOverlayWaiting() {
        if (overlay == null) return;
        lastFrame = null;
        overlay.setFrame(null);
        overlay.setSettings(settings);
        overlay.setStatus(buildStatusText(null));
        updateAimOverlay();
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
        if (overlay != null) overlay.setFrame(null);
        Toast.makeText(this, tr("กำลังล้างแคช/คุกกี้/ข้อมูลเว็บ...", "Clearing cache/cookies/site data..."), Toast.LENGTH_SHORT).show();

        runtime.getStorageController().clearData(StorageController.ClearFlags.ALL).accept(
                unused -> runOnUiThread(() -> {
                    Toast.makeText(this, tr("ล้างข้อมูลเบราว์เซอร์แล้ว", "Browser data cleared"), Toast.LENGTH_SHORT).show();
                    probeStatus = "";
                    guardStatus = "guard: waiting";
                    guardPassed = false;
                    lastAimConfig = "";
                    resetAimState();
                    updateOverlayWaiting();
                    pushAimConfig(true);
                }),
                err -> runOnUiThread(() ->
                        Toast.makeText(this, "clear data failed: " + err.getMessage(), Toast.LENGTH_LONG).show())
        );
    }

    private void applyImmersive() {
        try {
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
        TextView value = textView(formatter.apply(clamped), 12f, ACCENT_LIGHT, true);
        top.addView(value, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView stv = textView(subtitle, 11.5f, MUTED, false);
            card.addView(stv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        SeekBar sb = new SeekBar(this);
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
                value.setText(formatter.apply(v));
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

    private void addButtonSettingsSection(LinearLayout col, final String key, String title) {
        col.addView(sectionHeader(title));
        addSliderRow(col, tr("ขนาด", "Size"), "44-96 dp", 44, 96, 1,
                buttonSize(key), v -> v + " dp", v -> setButtonSize(key, v));
        addSliderRow(col, tr("ความโปร่งใส", "Opacity"), tr("30-100%", "30-100%"), 30, 100, 1,
                buttonOpacity(key), v -> v + "%", v -> setButtonOpacity(key, v));
    }

    private void addColorRow(LinearLayout col, String title, String subtitle, boolean team) {
        View swatch = new View(this);
        swatch.setBackground(swatchDrawable(team ? settings.teamColor : settings.enemyColor));
        LinearLayout row = rowContainer(title, subtitle, TEXT, swatch);
        LinearLayout.LayoutParams swLp = (LinearLayout.LayoutParams) swatch.getLayoutParams();
        swLp.width = dp(20);
        swLp.height = dp(20);
        swatch.setLayoutParams(swLp);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> showColorPicker(title, team));
        col.addView(row);
    }

    private void addActionRow(LinearLayout col, String title, String subtitle, int titleColor, Runnable action) {
        TextView chevron = textView("›", 18f, MUTED, false);
        LinearLayout row = rowContainer(title, subtitle, titleColor, chevron);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> action.run());
        col.addView(row);
    }

    private void addBodyMap(LinearLayout col) {
        BodyMapView map = new BodyMapView(this);
        map.setCaption(tr("คลิกจุดเพื่อห้ามล็อค", "Click a point to never lock"));
        map.setBlockedCsv(settings.aimBlock);
        TextView count = textView("", 11.5f, MUTED, true);
        count.setGravity(Gravity.CENTER_HORIZONTAL);
        final Runnable syncCount = () -> count.setText(tr(
                "ห้ามล็อค " + map.getBlockedCount() + "/" + map.getTotalCount() + " ส่วน",
                "Never lock " + map.getBlockedCount() + "/" + map.getTotalCount() + " parts"));
        syncCount.run();
        map.setListener((csv, cnt, total) -> {
            settings.aimBlock = csv;
            syncCount.run();
            commitSettings();
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(400f));
        mlp.topMargin = dp(4);
        mlp.bottomMargin = dp(4);
        col.addView(map, mlp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = dp(8);
        col.addView(count, clp);
    }

    private void showColorPicker(String title, boolean team) {
        int current = team ? settings.teamColor : settings.enemyColor;
        String[] names = "en".equals(lang) ? COLOR_NAMES_EN : COLOR_NAMES_TH;
        String[] items = new String[names.length];
        for (int i = 0; i < items.length; i++) {
            items[i] = names[i] + (COLOR_VALUES[i] == current ? "  ✓" : "");
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(items, (dialog, which) -> {
                    int picked = COLOR_VALUES[which];
                    if (team) settings.teamColor = picked;
                    else settings.enemyColor = picked;
                    commitSettings();
                    buildMenu();
                })
                .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
                .show();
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
            case TAB_AIM: return "AIM";
            case TAB_TURBO: return "TURBO";
            case TAB_ASSIST: return tr("ช่วยเหลือ", "ASSIST");
            case TAB_DISPLAY: return "DISPLAY";
            case TAB_BUTTONS: return tr("ปุ่ม", "BUTTONS");
            case TAB_INFO: return tr("ข้อมูล", "INFO");
            case TAB_ESP:
            default: return "ESP";
        }
    }

    private void buildTabContent(LinearLayout col, int tab) {
        switch (tab) {
            case TAB_ESP: {
                col.addView(sectionHeader(tr("เป้าหมาย", "TARGETS")));
                addToggleRow(col, tr("เปิด ESP", "Enable ESP"), tr("สลับการแสดงผล ESP ทั้งหมด", "Toggle all ESP drawing"), settings.espEnabled, v -> settings.espEnabled = v);
                addToggleRow(col, tr("แสดงศัตรู", "Show enemies"), tr("เป้าหมายฝ่ายตรงข้าม", "Enemy targets"), settings.showEnemies, v -> settings.showEnemies = v);
                addToggleRow(col, tr("แสดงทีมเดียวกัน", "Show teammates"), tr("เพื่อนร่วมทีม", "Teammates"), settings.showTeam, v -> settings.showTeam = v);
                final int[] distVals = EspSettings.DISTANCE_STEPS;
                String[] distOpts = new String[distVals.length];
                int distSel = 0;
                for (int i = 0; i < distVals.length; i++) {
                    distOpts[i] = distVals[i] <= 0 ? tr("ไม่จำกัด", "Unlimited") : distVals[i] + tr(" ม.", " m");
                    if (distVals[i] == settings.maxDistance) distSel = i;
                }
                addDropdownRow(col, tr("ระยะสูงสุด", "Max distance"), tr("เลือกช่วงระยะที่แสดง", "Choose rendering range"),
                        distOpts, distSel, which -> {
                            settings.maxDistance = distVals[which];
                            commitSettings();
                        });

                col.addView(sectionHeader(tr("สิ่งที่แสดง", "ELEMENTS")));
                addToggleRow(col, tr("กรอบเป้าหมาย", "Target box"), tr("วาดกรอบรอบตัวละคร", "Draw box around actor"), settings.showBox, v -> settings.showBox = v);
                addToggleRow(col, tr("หลอดเลือด HP", "HP bar"), tr("แถบเลือดด้านซ้ายของกรอบ", "Bar on the left side of box"), settings.showHp, v -> settings.showHp = v);
                addToggleRow(col, tr("ชื่อผู้เล่น", "Player name"), tr("แสดงชื่อเหนือกรอบ", "Name above box"), settings.showName, v -> settings.showName = v);
                addToggleRow(col, tr("ระยะทาง", "Distance"), tr("แสดงระยะเป็นเมตร", "Distance in metres"), settings.showDist, v -> settings.showDist = v);

                col.addView(sectionHeader(tr("สีและหน้าตา", "COLOURS & STYLE")));
                addColorRow(col, tr("สีศัตรู", "Enemy colour"), tr("สีกรอบและข้อความเป้าหมายฝ่ายตรงข้าม", "Box and text for enemies"), false);
                addColorRow(col, tr("สีทีมเดียวกัน", "Team colour"), tr("สีกรอบและข้อความเพื่อนร่วมทีม", "Box and text for teammates"), true);
                addToggleRow(col, tr("สีตอนอยู่นอกจอ", "Dim off-screen"), tr("จางเมื่ออยู่นอกจอ", "Fade off-screen targets"), settings.dimOffscreen, v -> settings.dimOffscreen = v);
                String[] thickOpts = {"1 px", "2 px", "3 px"};
                addDropdownRow(col, tr("ความหนากรอบ", "Box thickness"), tr("1-3 px", "1-3 px"),
                        thickOpts, EspSettings.clamp(settings.boxThickness, 1, 3) - 1, which -> {
                            settings.boxThickness = which + 1;
                            commitSettings();
                        });
                addSliderRow(col, tr("ความทึบ", "Opacity"), "50-100%", 50, 100, 1, settings.opacity,
                        v -> v + "%", v -> settings.opacity = v);

                col.addView(sectionHeader(tr("โครงกระดูก", "SKELETON")));
                addToggleRow(col, tr("โครงกระดูก", "Skeleton"), tr("วาดเส้นกระดูกจาก bone จริง", "Draw lines from real bones"), settings.skeletonEnabled, v -> settings.skeletonEnabled = v);
                addDropdownRow(col, tr("ความหนาเส้น", "Bone thickness"), tr("1-3 px", "1-3 px"),
                        thickOpts, EspSettings.clamp(settings.skeletonThickness, 1, 3) - 1, which -> {
                            settings.skeletonThickness = which + 1;
                            commitSettings();
                        });
                LinearLayout swatches = new LinearLayout(this);
                swatches.setOrientation(LinearLayout.HORIZONTAL);
                swatches.setGravity(Gravity.CENTER_VERTICAL);
                View enemySwatch = new View(this);
                enemySwatch.setBackground(swatchDrawable(settings.enemyColor));
                swatches.addView(enemySwatch, new LinearLayout.LayoutParams(dp(18), dp(18)));
                View teamSwatch = new View(this);
                teamSwatch.setBackground(swatchDrawable(settings.teamColor));
                LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(dp(18), dp(18));
                tsLp.leftMargin = dp(6);
                swatches.addView(teamSwatch, tsLp);
                col.addView(rowContainer(tr("สีศัตรู / สีทีมเดียวกัน", "Enemy / team colour"),
                        tr("ใช้สีเดียวกับ ESP", "Shares ESP colours"), TEXT, swatches));
                break;
            }

            case TAB_AIM: {
                col.addView(sectionHeader("AIMBOT"));
                addToggleRow(col, tr("เปิด Aim", "Enable aim"),
                        tr("เลือกได้ว่าจะใช้ปุ่มยิงของเกมหรือปุ่ม AIM กดค้าง", "Use the game's fire button or hold the AIM button"),
                        settings.aimEnabled, v -> {
                            settings.aimEnabled = v;
                            if (!v) holdPressed = false;
                            gameFireHeld = false;
                        });
                String[] aimTriggerLabels = {
                        tr("ปุ่มยิงของเกม (ค่าเริ่มต้น)", "Game fire button (default)"),
                        tr("ปุ่ม AIM กดค้าง", "Hold AIM button")
                };
                addDropdownRow(col, tr("ปุ่มที่ใช้สั่ง Aim", "Aim trigger"),
                        tr("ค่าเริ่มต้นคือปุ่มยิงของเกม; ถ้าเลือกปุ่ม AIM จะแสดงปุ่มให้ตั้งค่าในแท็บ ปุ่ม",
                                "Default is the game's fire button; choosing AIM button adds it to the BUTTONS tab"),
                        aimTriggerLabels, "button".equals(settings.aimTrigger) ? 1 : 0, which -> {
                            settings.aimTrigger = which == 1 ? "button" : "fire";
                            if (!"button".equals(settings.aimTrigger)) holdPressed = false;
                            gameFireHeld = false;
                            commitSettings();
                            buildMenu();
                        });
                addSliderRow(col, tr("ความลื่น (Smooth)", "Smooth"), tr("1-100 (ต่ำ=ช้า, สูง=เร็ว)", "1-100 (low = slow, high = fast)"),
                        1, 100, 1, settings.aimSmooth, v -> String.valueOf(v), v -> settings.aimSmooth = v);
                String[] fovModes = {tr("องศา (deg)", "Degrees (deg)"), tr("พิกเซล (px)", "Pixels (px)")};
                addDropdownRow(col, tr("โหมด FOV", "FOV mode"), tr("หน่วยของรัศมี FOV", "FOV radius unit"),
                        fovModes, settings.aimFovDegMode ? 0 : 1, which -> {
                            settings.aimFovDegMode = which == 0;
                            commitSettings();
                            buildMenu();
                        });
                if (settings.aimFovDegMode) {
                    addSliderRow(col, "FOV (deg)", tr("รัศมีองศารอบจุดเล็ง", "Angular radius around crosshair"),
                            1, 180, 1, settings.aimFovDeg, v -> v + "°", v -> settings.aimFovDeg = v);
                } else {
                    addSliderRow(col, "FOV (px)", tr("รัศมีพิกเซลรอบจุดเล็ง", "Pixel radius around crosshair"),
                            20, 800, 1, settings.aimFovPx, v -> v + " px", v -> settings.aimFovPx = v);
                }
                String[] boneLabels = new String[BONE_VALUES.length];
                int boneSel = 0;
                for (int i = 0; i < BONE_VALUES.length; i++) {
                    boneLabels[i] = boneLabel(BONE_VALUES[i]);
                    if (BONE_VALUES[i].equals(settings.aimBone)) boneSel = i;
                }
                addDropdownRow(col, tr("กระดูกเป้า", "Target bone"),
                        tr("เลือกส่วนที่จะล็อก หรือ Auto เพื่อเลือกจุดห้ามล็อก", "Pick the lock part, or Auto to edit never-lock points"),
                        boneLabels, boneSel, which -> {
                            settings.aimBone = BONE_VALUES[which];
                            commitSettings();
                            buildMenu();
                        });
                if ("auto".equals(settings.aimBone)) {
                    addBodyMap(col);
                }
                addToggleRow(col, tr("เฉพาะที่มองเห็น", "Visible only"), tr("ไม่ล็อกทะลุกำแพง (raycast)", "No wall lock (raycast)"), settings.aimVisibleOnly, v -> settings.aimVisibleOnly = v);
                addSliderRow(col, tr("นำเป้า (Lead)", "Lead"), "0-250 ms", 0, 250, 1, settings.aimPredictMs,
                        v -> v + " ms", v -> settings.aimPredictMs = v);
                addSliderRow(col, "Track", "0-150%", 0, 150, 1, settings.aimTrack,
                        v -> v + "%", v -> settings.aimTrack = v);
                TextView aimNote = textView("button".equals(settings.aimTrigger)
                                ? tr("Aim ใช้กล้องของเกม (addLook) และทำงานเฉพาะตอนกดปุ่ม AIM ค้างเท่านั้น • ตั้งค่าขนาด/ความโปร่งใส/ตำแหน่งได้ที่แท็บ ปุ่ม",
                                "Aim drives the game camera (addLook) and only runs while the AIM button is held • size/opacity/position are in BUTTONS")
                                : tr("Aim ใช้กล้องของเกม (addLook) และทำงานเฉพาะตอนกดปุ่มยิงของเกมค้างเท่านั้น (ค่าเริ่มต้น) • ไม่มีปุ่ม AIM ให้ตั้งค่าในแท็บ ปุ่ม",
                                "Aim drives the game camera (addLook) and only runs while the game's fire button is held (default) • no AIM button is shown in BUTTONS"),
                        11f, MUTED, false);
                aimNote.setPadding(dp(4), dp(6), dp(4), dp(10));
                col.addView(aimNote);
                break;
            }

            case TAB_TURBO: {
                col.addView(sectionHeader(tr("TURBO (เปิด/ปิดได้เลย)", "TURBO (on/off toggles)")));
                addToggleRow(col, tr("รีโหลดเร็ว", "Fast reload"),
                        tr("ใช้ abilities.reloadTime + fastReload ของเกม", "Uses the game's reloadTime + fastReload abilities"),
                        settings.turboFastReload, v -> settings.turboFastReload = v);
                addSliderRow(col, tr("ลดเวลารีโหลด", "Reload speed boost"),
                        tr("0-90% (ค่าเริ่มต้น 80%)", "0-90% (default 80%)"),
                        0, 90, 1, settings.turboReloadPct, v -> v + "%", v -> settings.turboReloadPct = v);
                addToggleRow(col, tr("เปลี่ยนปืนเร็ว", "Fast weapon swap"),
                        tr("ลดเวลาสลับอาวุธทุกครั้งที่เปลี่ยนอาวุธ (ไม่เกี่ยวกับลูป FIRE)", "Shortens every weapon switch (independent of the FIRE loop)"),
                        settings.turboFastSwitch, v -> settings.turboFastSwitch = v);
                addSliderRow(col, tr("ลดเวลาสลับปืน", "Swap speed boost"),
                        tr("0-90% (ค่าเริ่มต้น 85%)", "0-90% (default 85%)"),
                        0, 90, 1, settings.turboSwapPct, v -> v + "%", v -> settings.turboSwapPct = v);
                addToggleRow(col, tr("โนรีคอย", "No recoil"),
                        tr("ลดแรงสะท้อนกล้อง/ปืน (ไม่แตะค่าธรรมชาติที่ guard ตรวจ)", "Reduces camera/weapon recoil without touching guard telemetry"),
                        settings.turboNoRecoil, v -> settings.turboNoRecoil = v);
                addSliderRow(col, tr("ลดแรงสะท้อน", "Recoil reduction"),
                        tr("0-100% (ค่าเริ่มต้น 85%)", "0-100% (default 85%)"),
                        0, 100, 1, settings.turboRecoilPct, v -> v + "%", v -> settings.turboRecoilPct = v);
                addToggleRow(col, tr("กระสุนตรง (ลดการกระจาย)", "Straight bullets (less spread)"),
                        tr("ลด xhPrev spread", "Scales xhPrev bullet spread"),
                        settings.turboNoSpread, v -> settings.turboNoSpread = v);
                addSliderRow(col, tr("ลดการกระจาย", "Spread reduction"),
                        tr("0-100% (ค่าเริ่มต้น 85%)", "0-100% (default 85%)"),
                        0, 100, 1, settings.turboSpreadPct, v -> v + "%", v -> settings.turboSpreadPct = v);
                TextView turboNote = textView(tr("TURBO ทำงานตลอดเวลาในเกมเมื่อเปิดสวิตช์ ไม่ต้องกดปุ่มค้าง",
                        "TURBO is always active in-game while its switch is ON; no hold button needed"), 11f, MUTED, false);
                turboNote.setPadding(dp(4), dp(6), dp(4), dp(10));
                col.addView(turboNote);
                break;
            }

            case TAB_ASSIST: {
                col.addView(sectionHeader(tr("ช่วยเหลือ (ปุ่ม FIRE / TRIG)", "ASSIST (FIRE / TRIG buttons)")));
                addToggleRow(col, tr("เปิดปุ่ม FIRE ช่วยยิง/สับ", "Enable FIRE assist button"),
                        tr("กดค้าง FIRE: ยิง → สับมีดเร็วสุด → กลับปืน → รอดีเลย์ → ยิงซ้ำ; ปิดแล้วปุ่มจะหายจากแท็บ ปุ่ม",
                                "Hold FIRE: shoot → quick knife swap → back to gun → wait delay → repeat; off hides it from BUTTONS"),
                        settings.autoFireEnabled, v -> {
                            settings.autoFireEnabled = v;
                            if (!v) fireHeld = false;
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
                addToggleRow(col, tr("เปิดปุ่ม TRIG", "Enable TRIG button"),
                        tr("กดค้างเท่านั้น: ยิงเมื่อศัตรูอยู่ในเส้นเล็งและไม่ติดกำแพง; ปิดแล้วปุ่มจะหายจากแท็บ ปุ่ม",
                                "Hold only: fires when an enemy is under the crosshair with clear line; off hides it from BUTTONS"),
                        settings.triggerEnabled, v -> {
                            settings.triggerEnabled = v;
                            if (!v) trigHeld = false;
                        });
                TextView assistNote = textView(tr("ปุ่ม FIRE/TRIG ที่เปิดในหน้านี้จะไปโผล่ในแท็บ ปุ่ม และตั้งค่าขนาด/ความโปร่งใส/ตำแหน่งได้ที่นั่น",
                        "Enabled FIRE/TRIG buttons appear in the BUTTONS tab with size/opacity/position settings"), 11f, MUTED, false);
                assistNote.setPadding(dp(4), dp(6), dp(4), dp(10));
                col.addView(assistNote);
                break;
            }

            case TAB_DISPLAY: {
                col.addView(sectionHeader(tr("OVERLAY", "OVERLAY")));
                addToggleRow(col, tr("วาด overlay (ESP/Aim)", "Draw overlay (ESP/Aim)"), tr("ปิดเพื่อซ่อนทุกอย่างที่วาดทับเกม", "Master switch for everything drawn over the game"), settings.overlayEnabled, v -> settings.overlayEnabled = v);
                addToggleRow(col, tr("จุดเล็ง (Crosshair)", "Crosshair"), tr("ค่าเริ่มต้น: เปิด", "Default: ON"), settings.drawCrosshair, v -> settings.drawCrosshair = v);
                addToggleRow(col, tr("แถบสถานะมุมจอ", "Corner status bar"), tr("สถานะ ESP / AIM มุมซ้ายบน", "ESP / AIM status, top-left"), settings.showStatus, v -> settings.showStatus = v);
                addToggleRow(col, tr("แสดงสถานะ Guard", "Show Guard status"), tr("เปิด/ปิดแถบสถานะ guard แยกอิสระจากแถบสถานะมุมจอ", "Toggle the guard status line independently from the main status bar"), settings.showGuardStatus, v -> settings.showGuardStatus = v);
                addToggleRow(col, tr("วง FOV ของ Aim", "Aim FOV circle"), tr("ซ่อนได้; ตอนไม่กด Aim จะอยู่กึ่งกลางจอตรงจุดเล็ง", "Can be hidden; when idle it is centred on the crosshair"), settings.aimDrawFov, v -> settings.aimDrawFov = v);
                addToggleRow(col, tr("จุดล็อกเป้า Aim", "Aim lock indicator"), tr("จุดเป้าและเส้นชี้เป้า (ค่าเริ่มต้น: เปิด)", "Lock dot and tracer (default: ON)"), settings.aimShowLock, v -> settings.aimShowLock = v);
                TextView displayNote = textView(tr("ทุกตัวเลือกในหน้านี้ค่าเริ่มต้นเปิดเสมอ • ตั้งค่าสี/ความโปร่ง/ขนาดแผงเมนูได้ที่แท็บข้อมูล",
                        "Every option here defaults to ON • panel colour/opacity/size are in the INFO tab"), 11f, MUTED, false);
                displayNote.setPadding(dp(4), dp(6), dp(4), dp(10));
                col.addView(displayNote);
                break;
            }

            case TAB_BUTTONS: {
                col.addView(sectionHeader(tr("ปุ่มลอย", "FLOATING BUTTONS")));
                boolean anyBtn = false;
                if (settings.aimEnabled && "button".equals(settings.aimTrigger)) {
                    anyBtn = true;
                    addButtonSettingsSection(col, "aim", tr("ปุ่ม AIM", "AIM button"));
                }
                if (settings.autoFireEnabled) {
                    anyBtn = true;
                    addButtonSettingsSection(col, "fire", tr("ปุ่ม FIRE", "FIRE button"));
                }
                if (settings.triggerEnabled) {
                    anyBtn = true;
                    addButtonSettingsSection(col, "trig", tr("ปุ่ม TRIG", "TRIG button"));
                }
                if (!anyBtn) {
                    TextView none = textView(tr("ยังไม่มีปุ่มที่เปิดใช้ • เปิด Aim (โหมดปุ่ม AIM) หรือเปิด FIRE/TRIG ในแท็บ ช่วยเหลือ",
                            "No active buttons • enable Aim (AIM button mode) or FIRE/TRIG in ASSIST"), 11.5f, DANGER, false);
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

                col.addView(sectionHeader(tr("สถานะคีย์ / GUARD", "KEY STATUS / GUARD")));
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
                col.addView(rowContainer(tr("Guard ล่าสุด", "Guard pin"),
                        (guardPolicy == null ? GuardPolicyClient.DEFAULT_FILE : guardPolicy.file)
                                + (guardPolicy == null ? "" : " • seq " + guardPolicy.seq), MUTED, null));
                addActionRow(col, tr("อัปเดต Guard ทันที", "Refresh guard now"),
                        tr("ตรวจ signed guard policy ล่าสุดจากเซิร์ฟเวอร์", "Fetch the latest signed guard policy from server"),
                        ACCENT_LIGHT, () -> {
                            refreshGuardPolicyAsync();
                            Toast.makeText(this, tr("กำลังตรวจ guard...", "Checking guard..."), Toast.LENGTH_SHORT).show();
                        });
                addActionRow(col, tr("รีเซ็ตค่าเริ่มต้น", "Reset defaults"),
                        tr("คืนค่า ESP / Aim / Turbo / Display / ปุ่ม / แผงเมนู เป็นค่าเริ่มต้น", "Reset ESP / Aim / Turbo / Display / Buttons / Panel to defaults"), TEXT, () -> {
                            settings.reset();
                            holdPressed = false;
                            fireHeld = false;
                            trigHeld = false;
                            gameFireHeld = false;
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
        menuAimStatusView = null;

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
        header.setPadding(dp(4), 0, 0, 0);
        header.setClickable(true);
        panel.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(26)));

        if (settings.showPanelIcon) {
            ImageView logo = new ImageView(this);
            logo.setImageResource(R.drawable.gamepanel_logo);
            logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(20), dp(20));
            logoLp.rightMargin = dp(6);
            header.addView(logo, logoLp);
        }

        TextView title = textView(BRAND, 12.5f, ACCENT_LIGHT, true);
        title.setSingleLine(true);
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button close = button("✕", 0x00000000, MUTED, 16f, true);
        close.setPadding(dp(8), 0, dp(8), 0);
        close.setContentDescription(tr("ปิดเมนู", "Close menu"));
        close.setOnClickListener(v -> closeModal());
        header.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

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
        LinearLayout.LayoutParams ksLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ksLp.topMargin = dp(2);
        panel.addView(menuKeyStatusView, ksLp);
        menuAimStatusView = textView("AIM: OFF", 11f, MUTED, true);
        LinearLayout.LayoutParams asLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        asLp.topMargin = dp(1);
        asLp.bottomMargin = dp(4);
        panel.addView(menuAimStatusView, asLp);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        panel.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        body.addView(rail, new LinearLayout.LayoutParams(dp(78f), ViewGroup.LayoutParams.MATCH_PARENT));

        ScrollView tabScroll = new ScrollView(this);
        tabScroll.setVerticalScrollBarEnabled(false);
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.VERTICAL);
        tabScroll.addView(tabs, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < TAB_COUNT; i++) addTab(tabs, i, tabName(i));
        rail.addView(tabScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Button langBtn = button("en".equals(lang) ? "ไทย" : "EN", 0xFF1E2937, TEXT, 11f, true);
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
        updateAimStatusUi();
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
        updateKeyStatusViews();
        startKeyTicker();
        pushGuardPolicy();
        pushAimConfig(true);
        pushCtrlConfig(true);
        pushPollConfig(resumed && inGame);
    }

    @Override
    protected void onPause() {
        resumed = false;
        stopKeyTicker();
        if (buttonEditMode) exitButtonEdit(false, false);
        holdPressed = false;
        fireHeld = false;
        trigHeld = false;
        gameFireHeld = false;
        if (holdAimFab != null) holdAimFab.setHolding(false);
        if (fireFab != null) fireFab.setHolding(false);
        if (trigFab != null) trigFab.setHolding(false);
        pushAimConfig(false);
        pushCtrlConfig(true);
        pushPollConfig(false);
        if (session != null) {
            try {
                session.setActive(false);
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
        closeSession();
        super.onDestroy();
    }
}

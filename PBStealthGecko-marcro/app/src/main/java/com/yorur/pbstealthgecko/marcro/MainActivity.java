package com.yorur.pbstealthgecko.marcro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebExtensionController;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/* PBStealthGecko-marcro — Android GeckoView client, UX/UI and systems ported from PBStealthIOS.

   Pipeline: Integrity.check -> LicenseClient.activate -> GuardPolicyClient.refresh
     -> AssetVault.loadFromRemote (decrypted extension staged to filesDir/pbext.xpi)
     -> GeckoView install -> session.loadUri(game)
   Systems: ESP overlay (frames), AIM, TURBO, ASSIST (FIRE/Q-SCOPE/NORECOIL/TRIG hold buttons),
   DISPLAY (crosshair, FOV circle, shield badge, FPS unlock), BUTTONS (edit bar: drag/size/opacity),
   INFO (license, panel size/opacity, clean-all), Discord OAuth overlay, <select> ChoicePrompt,
   numeric slider input, NORECOIL profiles, allowScrollWhileAssist, heartbeat lockdown. */
public final class MainActivity extends Activity implements PanelView.Host {
    private static final String TAG = "PBS";
    private static final String START_URL = "https://shootingpoint.xyz/";
    private static final String DISCORD_INVITE = "https://discord.gg/3cHB393Gj4";
    private static final String CRASH_PREFS = "pbmarcro_crash";

    private static final int C_BLUE = 0xFF0A84FF;
    private static final int C_GREEN = 0xFF30D158;
    private static final int C_RED = 0xFFFF453A;
    private static final int C_TEXT = 0xFFF5F5F7;
    private static final int C_MUTED = 0xFF98989F;

    private final Handler main = new Handler(Looper.getMainLooper());
    private GeckoRuntime runtime;
    private GeckoView geckoView;
    private GeckoSession session;
    private final Bridge bridge = new Bridge();

    private FrameLayout root;
    private FrameLayout gameRoot;
    private View gateWrap;
    private EditText keyInput;
    private TextView statusLine, goButton;

    private EspOverlayView overlay;
    private PanelView panel;
    private View scrim;
    private TextView guardBadge;
    private LinearLayout gearPill;
    private FloatingControlView fabFire, fabScope, fabNr, fabTrig;
    private LinearLayout editBar;
    private final TextView[] editChips = new TextView[4];
    private SeekBar editSize, editAlpha;
    private TextView editSizeLbl, editAlphaLbl;
    private String editSel = "fire";
    private boolean editMode;
    private boolean panelVisible;

    private GeckoSession authSession;
    private GeckoView authView;
    private FrameLayout authOverlay;

    private volatile boolean active;
    private volatile boolean guardPassed;
    private volatile boolean resumed;
    private volatile boolean inGame;
    private boolean lockdownShown;
    private String licenseKey = "";
    private int heartbeatMisses;
    private long lastAcReportAt;

    // assist hold state
    private boolean fireHeld, scopeHeld, nrHeld, trigHeld;
    private boolean scopeActiveSent;
    private boolean gameFireHeld;

    // fps unlock
    private float targetRefreshRate;
    private final HashMap<SurfaceView, Boolean> rateHookedSurfaces = new HashMap<>();

    // scroll passthrough forwarding
    private FloatingControlView forwardSource;
    private long forwardDownTime;

    /* ------------------------------------------------------------------ lifecycle */

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installCrashHandler();
        try { getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); } catch (Throwable ignored) {}

        String prevCrash = null;
        try { prevCrash = getSharedPreferences(CRASH_PREFS, MODE_PRIVATE).getString("last", ""); } catch (Throwable ignored) {}
        if (prevCrash != null && !prevCrash.isEmpty()) {
            showCrashReport(prevCrash, true);
            return;
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        setContentView(root);
        applyImmersive();

        Integrity.Verdict iv = Integrity.check(this);
        if (!iv.clean()) Log.w(TAG, "integrity flags=" + iv.flags() + " detail=" + iv.detail);

        buildGameViews();
        buildGate();

        bridge.addListener(new Bridge.Listener() {
            @Override public void onBridgeMessage(String type, JSONObject message) { handleBridge(type, message); }
            @Override public void onBridgeConnected() { main.post(() -> { diag("bridge_connected", "", ""); sendCfg(); }); }
            @Override public void onBridgeDisconnected() { main.post(() -> setStatus("ระบบหลุด")); }
        });

        runtime = ensureRuntime();
        if (Prefs.getString(this, "licenseKey", "").trim().length() > 6) {
            keyInput.setText(Prefs.getString(this, "licenseKey", ""));
        }
        gateWrap.bringToFront();
    }

        private static String chromeUa() {
        String model = android.os.Build.MODEL == null ? "K" : android.os.Build.MODEL.replaceAll("[^A-Za-z0-9 _.-]", "").trim();
        if (model.isEmpty()) model = "K";
        String rel = android.os.Build.VERSION.RELEASE == null ? "14" : android.os.Build.VERSION.RELEASE;
        return "Mozilla/5.0 (Linux; Android " + rel + "; " + model + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Mobile Safari/537.36";
    }

    private GeckoRuntime ensureRuntime() {
        if (runtime != null) return runtime;
        GeckoRuntimeSettings.Builder b = new GeckoRuntimeSettings.Builder()
                .remoteDebuggingEnabled(false)
                .consoleOutput(false)
                .aboutConfigEnabled(false)
                .javaScriptEnabled(true)
                .inputAutoZoomEnabled(false)
                .doubleTapZoomingEnabled(false)
                .glMsaaLevel(0)
                .extensionsWebAPIEnabled(true);
        try {
            StringBuilder yaml = new StringBuilder("prefs:\n");
            yaml.append("  device.sensors.enabled: true\n");
            yaml.append("  device.sensors.motion.enabled: true\n");
            yaml.append("  device.sensors.orientation.enabled: true\n");
            yaml.append("  extensions.getStartupPrefs.enabled: true\n");
            yaml.append("  xpinstall.signatures.required: false\n");
            if (isX86Abi()) {
                yaml.append("  gfx.webrender.software: true\n");
                yaml.append("  gfx.webrender.software.dmabuf-fallback: true\n");
            }
            File cfg = new File(getFilesDir(), "geckoview-runtime-prefs.yaml");
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(cfg)) {
                fos.write(yaml.toString().getBytes("UTF-8"));
            }
            b.configFilePath(cfg.getAbsolutePath());
        } catch (Throwable ignored) {}
        return GeckoRuntime.create(getApplicationContext(), b.build());
    }

    private static boolean isX86Abi() {
        try {
            for (String abi : Build.SUPPORTED_ABIS) if (abi != null && abi.contains("x86")) return true;
        } catch (Throwable ignored) {}
        return false;
    }

    /* ------------------------------------------------------------------ crash */

    private static String buildCrashText(Throwable e, String where) {
        StringBuilder abis = new StringBuilder();
        try { for (String a : Build.SUPPORTED_ABIS) abis.append(a).append(' '); } catch (Throwable ignored) {}
        StringWriter sw = new StringWriter();
        if (e != null) e.printStackTrace(new PrintWriter(sw));
        return "PBStealthGecko-marcro crash report\n"
                + "where=" + where + "\n"
                + "device=" + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "android=" + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "abis=" + abis + "\n"
                + "thread=" + Thread.currentThread().getName() + "\n"
                + "time=" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()) + "\n\n"
                + sw;
    }

    private void saveCrashReport(String report) {
        try { getSharedPreferences(CRASH_PREFS, MODE_PRIVATE).edit().putString("last", report).commit(); } catch (Throwable ignored) {}
    }

    private void installCrashHandler() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            try { saveCrashReport(buildCrashText(e, "uncaught:" + thread.getName())); } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(thread, e);
        });
    }

    private void showCrashReport(String report, boolean retry) {
        try {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackgroundColor(0xFF0E111A);
            box.setPadding(dp(16), dp(16), dp(16), dp(16));
            box.addView(tv("YORUR5R5 ANDROID crash report", 18, C_TEXT, true));
            TextView body = tv(report, 12, Color.WHITE, false);
            body.setTextIsSelectable(true);
            ScrollView sc = new ScrollView(this);
            sc.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            box.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            TextView action = button("ลองอีกครั้ง", 17, 49, 66, Color.WHITE, 14, 8);
            action.setOnClickListener(v -> {
                getSharedPreferences(CRASH_PREFS, MODE_PRIVATE).edit().remove("last").apply();
                if (retry) recreate(); else finish();
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
            blp.topMargin = dp(10);
            box.addView(action, blp);
            setContentView(box);
            applyImmersive();
        } catch (Throwable ignored) {}
    }

    /* ------------------------------------------------------------------- gate UI */

    private void buildGate() {
        gateWrap = new FrameLayout(this);
        gateWrap.setBackgroundColor(0xFF0E111A);

        ScrollView sc = new ScrollView(this);
        LinearLayout centering = new LinearLayout(this);
        centering.setOrientation(LinearLayout.VERTICAL);
        centering.setGravity(Gravity.CENTER);
        centering.setPadding(dp(20), dp(16), dp(20), dp(16));
        sc.addView(centering, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((FrameLayout) gateWrap).addView(sc, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xDB1C1C22, 20, 0x24FFFFFF, 0.8f));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(370), ViewGroup.LayoutParams.WRAP_CONTENT);
        centering.addView(card, clp);

        // macOS traffic-light titlebar
        LinearLayout macBar = new LinearLayout(this);
        macBar.setOrientation(LinearLayout.HORIZONTAL);
        macBar.setGravity(Gravity.CENTER_VERTICAL);
        macBar.setBackgroundColor(0x0AFFFFFF);
        macBar.setPadding(dp(14), 0, dp(14), 0);
        int[] dotCols = {0xFFFF5F56, 0xFFFFBD2E, 0xFF27C93F};
        for (int col : dotCols) {
            View d = new View(this);
            d.setBackground(round(col | 0xFF000000, 6, 0, 0));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(11), dp(11));
            dlp.rightMargin = dp(7);
            macBar.addView(d, dlp);
        }
        macBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        macBar.addView(tv("YORUR5R5 · Login", 11, C_MUTED, true));
        card.addView(macBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)));

        LinearLayout stack = new LinearLayout(this);
        stack.setOrientation(LinearLayout.VERTICAL);
        stack.setPadding(dp(22), dp(18), dp(22), dp(18));
        card.addView(stack, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView logo = tv("PB", 28, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(round(C_BLUE, 18, 0x38FFFFFF, 1.5f));
        LinearLayout logoRow = new LinearLayout(this);
        logoRow.setGravity(Gravity.CENTER);
        logoRow.addView(logo, new LinearLayout.LayoutParams(dp(76), dp(76)));
        stack.addView(logoRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView brand = tv("YORUR5R5 ANDROID-v" + BuildConfig.VERSION_NAME, 20, C_TEXT, true);
        brand.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(8);
        stack.addView(brand, blp);

        TextView badge = tv("shootingpoint(PBMTH)", 11, C_GREEN, true);
        badge.setPadding(dp(10), dp(3), dp(10), dp(3));
        badge.setBackground(round(0x2930D158, 10, 0, 0));
        LinearLayout badgeRow = new LinearLayout(this);
        badgeRow.setGravity(Gravity.CENTER);
        badgeRow.addView(badge, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brlp.topMargin = dp(6);
        stack.addView(badgeRow, brlp);

        statusLine = tv("ใส่คีย์เพื่อยืนยันสิทธิ์ใช้งาน", 13, C_MUTED, false);
        statusLine.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        stack.addView(statusLine, slp);

        keyInput = new EditText(this);
        keyInput.setHint("XXXX-XXXX-XXXX");
        keyInput.setHintTextColor(0xFF6A7080);
        keyInput.setTextColor(Color.WHITE);
        keyInput.setGravity(Gravity.CENTER);
        keyInput.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        keyInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        keyInput.setSingleLine(true);
        keyInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        keyInput.setBackground(round(0x14FFFFFF, 10, 0x24FFFFFF, 0.6f));
        keyInput.setPadding(dp(10), dp(10), dp(10), dp(10));
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        klp.topMargin = dp(10);
        stack.addView(keyInput, klp);

        goButton = button("ยืนยันและเข้าสู่เกม", 10, 132, 255, Color.WHITE, 15, 10);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        glp.topMargin = dp(10);
        goButton.setOnClickListener(v -> startFlow());
        stack.addView(goButton, glp);

        TextView clear = tv("ล้างแคช / ข้อมูลเว็บ (UNBAN BROWSER)", 12.5f, 0xFFDCE0E8, true);
        clear.setGravity(Gravity.CENTER);
        clear.setBackground(round(0x12FFFFFF, 10, 0x1FFFFFFF, 0.5f));
        LinearLayout.LayoutParams clrp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38));
        clrp.topMargin = dp(8);
        clear.setOnClickListener(v -> confirmWipe());
        stack.addView(clear, clrp);

        TextView discord = tv("Discord · เข้าร่วมกลุ่ม", 12, 0xFFAEB8FF, true);
        discord.setGravity(Gravity.CENTER);
        discord.setBackground(round(0x2E5865F2, 14, 0x735865F2, 0.8f));
        LinearLayout.LayoutParams dlp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32));
        dlp2.topMargin = dp(8);
        discord.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(DISCORD_INVITE))); } catch (Throwable ignored) {}
        });
        stack.addView(discord, dlp2);

        root.addView(gateWrap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void setStatus(String s) {
        if (statusLine != null) statusLine.setText(s == null ? "" : s);
    }

    private void startFlow() {
        final String key = keyInput.getText().toString().trim();
        if (key.length() < 6) { setStatus("ใส่คีย์ให้ครบก่อน"); return; }
        licenseKey = key;
        Prefs.setString(this, "licenseKey", key);
        setStatus("กำลังตรวจสอบ...");
        setGateBusy(true);
        new Thread(() -> {
            LicenseClient.Result act = LicenseClient.activate(this, key);
            if (!act.ok) { failGate(act.code, act.message); return; }
            Prefs.setString(this, "plan", act.plan == null ? "" : act.plan);
            Prefs.setString(this, "expires", act.expires == null ? "" : act.expires);
            main.post(() -> setStatus("กำลังเตรียมระบบ..."));
            boolean polOk = GuardPolicyClient.refresh(this);
            diag(polOk ? "policy_ok" : "policy_fail", GuardPolicyClient.activeFile(this), GuardPolicyClient.activeSha(this));
            main.post(() -> setStatus("ดาวน์โหลดระบบจากเซิร์ฟเวอร์..."));
            AssetVault.loadFromRemote(this, key, LicenseClient.hwid(this), (ok, msg, staged) -> {
                if (!ok) { failGate(LicenseClient.NET, msg); return; }
                main.post(() -> registerExtension(staged));
            });
        }).start();
    }

    private void setGateBusy(boolean busy) {
        if (goButton != null) { goButton.setEnabled(!busy); goButton.setAlpha(busy ? 0.6f : 1f); }
    }

    private void failGate(int code, String message) {
        main.post(() -> {
            setGateBusy(false);
            setStatus(message == null || message.isEmpty() ? "ไม่สำเร็จ" : message);
            if (code == LicenseClient.LOCKDOWN) showLockdown(message);
        });
    }

    private void showLockdown(String message) {
        if (lockdownShown) return;
        lockdownShown = true;
        active = false;
        new AlertDialog.Builder(this)
                .setTitle("ระบบปิดปรับปรุง")
                .setMessage(message == null || message.isEmpty() ? "กรุณาลองใหม่ภายหลัง" : message)
                .setPositiveButton("ตกลง", (d, w) -> finish())
                .setCancelable(false)
                .show();
    }

    private void confirmWipe() {
        new AlertDialog.Builder(this)
                .setTitle("ล้างแคช / ข้อมูลทั้งหมด")
                .setMessage("ล้างคุกกี้ ข้อมูลเว็บ (localStorage/IndexedDB) แคช และประวัติ ข้อมูลที่ล้างแล้วกู้คืนไม่ได้ และเกมจะกลับไปหน้าแรก")
                .setPositiveButton("ตกลง", (d, w) -> {
                    GeckoResult<Void> wipe = SiteData.wipeGameSiteData(runtime);
                    if (wipe != null) wipe.accept(v -> setStatus("ล้างข้อมูลแล้ว"), e -> setStatus("ล้างข้อมูลแล้ว"));
                    else setStatus("ล้างข้อมูลแล้ว");
                })
                .setNegativeButton("ปิด", null)
                .show();
    }

    /* ------------------------------------------------------------- extension */

    private static final String EXT_ID_FALLBACK = "pbgecko@local";

    private String extIdFromManifest(File extDir) {
        try {
            File mf = new File(extDir, "manifest.json");
            if (!mf.isFile()) return EXT_ID_FALLBACK;
            String text = new String(AssetVault.readAll(new java.io.FileInputStream(mf)), "UTF-8");
            JSONObject o = new JSONObject(text);
            String id = o.optJSONObject("browser_specific_settings").optJSONObject("gecko").optString("id", "");
            if (id.isEmpty()) id = o.optJSONObject("applications").optJSONObject("gecko").optString("id", "");
            return id.isEmpty() ? EXT_ID_FALLBACK : id;
        } catch (Throwable t) {
            return EXT_ID_FALLBACK;
        }
    }

    private void registerExtension(File staged) {
        File extDir = new File(getFilesDir(), AssetVault.EXT_DIR);
        File xpi = staged != null ? staged : new File(getFilesDir(), AssetVault.EXT_XPI);
        if (!extDir.isDirectory() || !xpi.isFile()) {
            failGate(LicenseClient.NET, "ไม่มีไฟล์ bridge");
            return;
        }
        try {
            final WebExtensionController wec = runtime.getWebExtensionController();
            if (wec == null) { failGate(LicenseClient.NET, "WebExtensionController ไม่มีใน AAR นี้"); return; }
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
            } catch (Throwable t) {
                Log.i(TAG, "prompt delegate not set: " + t.getClass().getSimpleName());
            }

            final String uri = "file://" + xpi.getAbsolutePath().replace('\\', '/');
            final String extId = extIdFromManifest(extDir);
            Log.i(TAG, "installing bridge from " + uri + " id=" + extId);
            GeckoResult<WebExtension> gr = wec.install(uri, extId);
            if (gr == null) { onReadyToPlay(); return; }
            gr.accept(we -> {
                try {
                    we.setMessageDelegate(bridge, Bridge.NATIVE_APP);
                    Log.i(TAG, "extension installed id=" + we.id + " loc=" + we.location);
                } catch (Throwable t) {
                    Log.w(TAG, "setMessageDelegate failed: " + t.getClass().getSimpleName());
                }
                diag("ext_installed", "", "");
                main.post(this::onReadyToPlay);
                main.postDelayed(() -> AssetVault.deleteStaged(this), 45_000);
            }, err -> {
                String detail = err == null ? "?" : err.getClass().getSimpleName();
                try {
                    if (err instanceof WebExtension.InstallException) {
                        detail += " code=" + ((WebExtension.InstallException) err).code;
                    }
                    if (err != null && err.getMessage() != null && !err.getMessage().isEmpty()) {
                        detail += " " + err.getMessage();
                    }
                } catch (Throwable ignored) {}
                Log.w(TAG, "extension install failed " + detail, err);
                final String shown = detail.length() > 120 ? detail.substring(0, 120) : detail;
                failGate(LicenseClient.NET, "เปิด bridge ไม่สำเร็จ: " + shown);
            });
        } catch (Throwable t) {
            Log.w(TAG, "register extension threw", t);
            failGate(LicenseClient.NET, "สร้าง bridge ไม่สำเร็จ: " + t.getClass().getSimpleName());
        }
    }

    private void onReadyToPlay() {
        gateWrap.setVisibility(View.GONE);
        gameRoot.setVisibility(View.VISIBLE);
        lockdownShown = false;
        heartbeatMisses = 0;
        inGame = true;
        refreshFabs();
        applyPanelStyle();
        updateGuardStatus(I18n.tr(this, "Shield: กำลังตรวจสอบ...", "Shield: Checking..."));
        createSession();
        startHeartbeat();
        refreshFpsUnlock();
    }

    /* -------------------------------------------------------------- game views */

    private void buildGameViews() {
        gameRoot = new FrameLayout(this);
        gameRoot.setBackgroundColor(Color.BLACK);
        root.addView(gameRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        gameRoot.setVisibility(View.GONE);

        geckoView = new GeckoView(this);
        geckoView.setBackgroundColor(Color.BLACK);
        gameRoot.addView(geckoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        overlay = new EspOverlayView(this);
        gameRoot.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        guardBadge = tv("Shield: Active", 10.5f, C_GREEN, true);
        guardBadge.setPadding(dp(8), dp(3), dp(8), dp(3));
        guardBadge.setBackground(round(0x2930D158, 9, 0, 0));
        guardBadge.setVisibility(View.GONE);
        FrameLayout.LayoutParams gblp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        gblp.topMargin = dp(8);
        gblp.leftMargin = dp(8);
        gameRoot.addView(guardBadge, gblp);

        scrim = new View(this);
        scrim.setVisibility(View.GONE);
        scrim.setOnClickListener(v -> togglePanel(false));
        gameRoot.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        buildFabs();
        buildGear();
        buildEditBar();

        panel = new PanelView(this, this);
        panel.setVisibility(View.GONE);
        gameRoot.addView(panel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));
    }

    private void buildFabs() {
        fabFire = makeFab("FIRE", 0xFFFF9F2B, "fire", "floatFire");
        fabScope = makeFab("Q-SCOPE", 0xFF39C8E8, "scope", "floatScope");
        fabNr = makeFab("NORECOIL", 0xFFB388FF, "norecoil", "floatNoRecoil");
        fabTrig = makeFab("TRIG", 0xFFFF5D6C, "trig", "floatTrig");
    }

    private FloatingControlView makeFab(String label, int accent, final String key, final String posPrefix) {
        final FloatingControlView b = new FloatingControlView(this);
        b.setLabel(label);
        b.setAccent(accent);
        b.setListener(new FloatingControlView.Listener() {
            @Override public void onHoldStart() { onFabHold(key, true); }
            @Override public void onHoldEnd() { onFabHold(key, false); }
            @Override public void onHoldCancel() { onFabHold(key, false); }
            @Override public void onMoved(int x, int y) {
                Prefs.setInt(MainActivity.this, posPrefix + "X", x);
                Prefs.setInt(MainActivity.this, posPrefix + "Y", y);
            }
            @Override public void onForwardTouch(MotionEvent event) { forwardFabTouch(b, event); }
        });
        gameRoot.addView(b, new FrameLayout.LayoutParams(dp(62), dp(62)));
        return b;
    }

    private void onFabHold(String key, boolean down) {
        if ("fire".equals(key)) fireHeld = down;
        else if ("scope".equals(key)) scopeHeld = down;
        else if ("norecoil".equals(key)) nrHeld = down;
        else if ("trig".equals(key)) trigHeld = down;
        sendCtrl();
    }

    private void refreshFabs() {
        FloatingControlView[] fabs = {fabFire, fabScope, fabNr, fabTrig};
        String[] keys = {"fire", "scope", "norecoil", "trig"};
        String[] prefixes = {"floatFire", "floatScope", "floatNoRecoil", "floatTrig"};
        boolean[] vis = {
            Prefs.getBool(this, "fireSwapOn", true),
            Prefs.getBool(this, "scopeOn", true),
            Prefs.getBool(this, "nrPulseOn", true),
            Prefs.getBool(this, "triggerOn", true),
        };
        float[] fracs = {0.56f, 0.40f, 0.24f, 0.72f};
        float[] minY = {80, 80, 80, 150};
        int gw = gameRoot.getWidth(), gh = gameRoot.getHeight();
        if (gw <= 0) { gw = getResources().getDisplayMetrics().widthPixels; gh = getResources().getDisplayMetrics().heightPixels; }
        boolean pass = Prefs.getBool(this, "allowScrollWhileAssist", true);

        for (int i = 0; i < fabs.length; i++) {
            FloatingControlView b = fabs[i];
            if (b == null) continue;
            String k = keys[i], p = prefixes[i];
            b.setVisibility(vis[i] ? View.VISIBLE : View.GONE);
            int sz = dp(clamp(Prefs.getInt(this, "float_" + k + "_size", 62), 40, 100));
            ViewGroup.LayoutParams lp = b.getLayoutParams();
            if (lp != null && (lp.width != sz || lp.height != sz)) {
                lp.width = sz;
                lp.height = sz;
                b.setLayoutParams(lp);
            }
            int defX = gw - dp(96);
            int defY = (int) Math.max(dp(minY[i]), gh * fracs[i]);
            int x = Prefs.getInt(this, p + "X", defX);
            int y = Prefs.getInt(this, p + "Y", defY);
            x = Math.max(dp(4), Math.min(Math.max(dp(4), gw - sz - dp(4)), x));
            y = Math.max(dp(4), Math.min(Math.max(dp(4), gh - sz - dp(4)), y));
            b.setX(x);
            b.setY(y);
            b.setAlpha(clamp(Prefs.getInt(this, "float_" + k + "_alpha", 92), 20, 100) / 100f);
            b.setEditMode(editMode);
            b.setScrollPassthrough(pass);
        }
    }

    private void buildGear() {
        final LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(round(0xEB242428, 18, 0x2EFFFFFF, 0.8f));
        pill.setPadding(dp(9), dp(7), dp(13), dp(7));
        TextView logo = tv("PB", 11, Color.WHITE, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(round(C_BLUE, 11, 0, 0));
        pill.addView(logo, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView lbl = tv("เมนู", 13, C_TEXT, true);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.leftMargin = dp(7);
        pill.addView(lbl, llp);
        View dot = new View(this);
        dot.setBackground(round(C_BLUE, 4, 0, 0));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(8), dp(8));
        dlp.leftMargin = dp(7);
        pill.addView(dot, dlp);

        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        pill.setOnTouchListener(new View.OnTouchListener() {
            final float[] down = new float[4];
            boolean dragging;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        down[0] = e.getRawX(); down[1] = e.getRawY();
                        down[2] = v.getX(); down[3] = v.getY();
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
                        if (!dragging && (Math.abs(dx) > slop || Math.abs(dy) > slop)) dragging = true;
                        if (dragging) {
                            float nx = Math.max(0, Math.min(Math.max(0, gameRoot.getWidth() - v.getWidth()), down[2] + dx));
                            float ny = Math.max(0, Math.min(Math.max(0, gameRoot.getHeight() - v.getHeight()), down[3] + dy));
                            v.setX(nx);
                            v.setY(ny);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        if (!dragging) togglePanel();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                }
                return false;
            }
        });
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        plp.topMargin = dp(8);
        plp.rightMargin = dp(12);
        gameRoot.addView(pill, plp);
        gearPill = pill;
    }

    private void buildEditBar() {
        editBar = new LinearLayout(this);
        editBar.setOrientation(LinearLayout.VERTICAL);
        editBar.setBackground(round(0xEB1C1C20, 12, C_BLUE, 1f));
        editBar.setPadding(dp(8), dp(6), dp(8), dp(6));
        editBar.setVisibility(View.GONE);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        String[][] chips = {{"fire", "FIRE"}, {"scope", "Q-SCOPE"}, {"norecoil", "NORECOIL"}, {"trig", "TRIG"}};
        for (int i = 0; i < chips.length; i++) {
            final String key = chips[i][0];
            TextView b = tv(chips[i][1], 10.5f, C_MUTED, true);
            b.setPadding(dp(7), dp(3), dp(7), dp(3));
            b.setOnClickListener(v -> { editSel = key; syncEditBar(); });
            editChips[i] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(4);
            top.addView(b, lp);
        }
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView done = tv("เสร็จสิ้น ✓", 10.5f, Color.BLACK, true);
        done.setPadding(dp(8), dp(3), dp(8), dp(3));
        done.setBackground(round(C_GREEN, 6, 0, 0));
        done.setOnClickListener(v -> exitButtonEditMode());
        top.addView(done);
        editBar.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        r1.setGravity(Gravity.CENTER_VERTICAL);
        editSizeLbl = tv("ขนาด 62pt", 10, C_BLUE, true);
        r1.addView(editSizeLbl);
        editSize = new SeekBar(this);
        editSize.setMax(60);
        editSize.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                int v = 40 + p;
                Prefs.setInt(MainActivity.this, "float_" + editSel + "_size", v);
                editSizeLbl.setText("ขนาด " + v + "pt");
                refreshFabs();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        r1.addView(editSize, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        editBar.addView(r1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        r2.setGravity(Gravity.CENTER_VERTICAL);
        editAlphaLbl = tv("ความใส 92%", 10, C_BLUE, true);
        r2.addView(editAlphaLbl);
        editAlpha = new SeekBar(this);
        editAlpha.setMax(80);
        editAlpha.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                int v = 20 + p;
                Prefs.setInt(MainActivity.this, "float_" + editSel + "_alpha", v);
                editAlphaLbl.setText("ความใส " + v + "%");
                refreshFabs();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        r2.addView(editAlpha, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        editBar.addView(r2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(275), ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(8);
        gameRoot.addView(editBar, lp);
    }

    private void enterButtonEditMode() {
        editMode = true;
        panelVisible = false;
        panel.setVisibility(View.GONE);
        scrim.setVisibility(View.GONE);
        editBar.setVisibility(View.VISIBLE);
        syncEditBar();
        refreshFabs();
    }

    private void exitButtonEditMode() {
        editMode = false;
        editBar.setVisibility(View.GONE);
        refreshFabs();
        togglePanel(true);
    }

    private void syncEditBar() {
        String[] keys = {"fire", "scope", "norecoil", "trig"};
        for (int i = 0; i < editChips.length; i++) {
            boolean on = keys[i].equals(editSel);
            editChips[i].setBackground(round(on ? C_BLUE : 0x1AFFFFFF, 6, 0, 0));
            editChips[i].setTextColor(on ? Color.WHITE : 0xFFB4B4BC);
        }
        int sz = clamp(Prefs.getInt(this, "float_" + editSel + "_size", 62), 40, 100);
        int al = clamp(Prefs.getInt(this, "float_" + editSel + "_alpha", 92), 20, 100);
        editSize.setProgress(sz - 40);
        editAlpha.setProgress(al - 20);
        editSizeLbl.setText("ขนาด " + sz + "pt");
        editAlphaLbl.setText("ความใส " + al + "%");
    }

    private void togglePanel() { togglePanel(!panelVisible); }

    private void togglePanel(boolean show) {
        panelVisible = show && !editMode;
        panel.setVisibility(panelVisible ? View.VISIBLE : View.GONE);
        scrim.setVisibility(panelVisible ? View.VISIBLE : View.GONE);
        if (panelVisible) {
            panel.activeKeyText = licenseKey;
            panel.render();
        }
    }

    private void applyPanelStyle() {
        if (panel == null || gameRoot == null) return;
        int[][] presets = {{420, 310}, {500, 360}, {580, 410}};
        int idx = clamp(Prefs.getInt(this, "panelSize", 1), 0, 2);
        int gw = gameRoot.getWidth(), gh = gameRoot.getHeight();
        if (gw <= 0) { gw = getResources().getDisplayMetrics().widthPixels; gh = getResources().getDisplayMetrics().heightPixels; }
        int pw = Math.min(dp(presets[idx][0]), Math.max(dp(310), gw - dp(24)));
        int ph = Math.min(dp(presets[idx][1]), Math.max(dp(250), gh - dp(32)));
        float cx = panel.getWidth() > 0 ? panel.getX() + panel.getWidth() / 2f : gw / 2f;
        float cy = panel.getHeight() > 0 ? panel.getY() + panel.getHeight() / 2f : gh / 2f;
        panel.setLayoutParams(new FrameLayout.LayoutParams(pw, ph, Gravity.TOP | Gravity.START));
        panel.setX(Math.max(dp(4), Math.min(gw - pw - dp(4), cx - pw / 2f)));
        panel.setY(Math.max(dp(4), Math.min(gh - ph - dp(4), cy - ph / 2f)));
        panel.setAlpha(clamp(Prefs.getInt(this, "panelOpacity", 100), 50, 100) / 100f);
    }

    /* ------------------------------------------------------- PanelView.Host */

    @Override public void onCfg() {
        if (overlay != null) overlay.reloadPrefs();
        refreshFpsUnlock();
        sendCfg();
    }

    @Override public void onGuardToggle() { refreshGuardBadge(); }

    @Override public void onCleanAll() {
        new AlertDialog.Builder(this)
                .setTitle(I18n.tr(this, "ล้างข้อมูลคลิกเดียว", "1-Click Clean"))
                .setMessage(I18n.tr(this,
                        "ปิดเกม ล้างแคช ล้างลายนิ้วอุปกรณ์/MAC ที่ปลอมไว้ แล้วรีเซ็ตโปรไฟล์ให้เป็นตัวตนใหม่\n\nข้อมูลที่ล้างแล้วกู้คืนไม่ได้ และเกมจะกลับไปหน้าแรก",
                        "Closes the game, clears cache, clears the spoofed device/MAC fingerprint, then resets the profile to a new identity.\n\nThis cannot be undone and the game will reload from a fresh profile."))
                .setPositiveButton(I18n.tr(this, "ล้างข้อมูล", "Clean"), (d, w) -> cleanAllAndReload())
                .setNegativeButton(I18n.tr(this, "ยกเลิก", "Cancel"), null)
                .show();
    }

    private void cleanAllAndReload() {
        try {
            JSONObject m = new JSONObject();
            m.put("type", "browsing_data_clear");
            JSONArray hosts = new JSONArray();
            hosts.put("shootingpoint.xyz");
            hosts.put("discord.com");
            m.put("hostnames", hosts);
            m.put("flags", "cookies,storage,auth");
            bridge.send(m);
        } catch (Throwable ignored) {}
        if (overlay != null) overlay.clear();
        final boolean[] loaded = {false};
        final Runnable reload = () -> {
            if (loaded[0]) return;
            loaded[0] = true;
            try { if (session != null) session.loadUri(START_URL); } catch (Throwable ignored) {}
        };
        GeckoResult<Void> wipe = SiteData.wipeGameSiteData(runtime);
        if (wipe != null) {
            wipe.accept(v -> main.post(reload), e -> main.post(reload));
            main.postDelayed(reload, 3500);
        } else {
            reload.run();
        }
        Toast.makeText(this, I18n.tr(this, "ล้างข้อมูลแล้ว — เกมจะโหลดใหม่", "Data cleared — reloading game"), Toast.LENGTH_SHORT).show();
    }

    @Override public void onFloatUpdate() { refreshFabs(); }
    @Override public void onStartEditButtons() { enterButtonEditMode(); }
    @Override public void onPanelStyleChanged() { applyPanelStyle(); }
    @Override public void onExitGame() { finishAndRemoveTask(); }
    @Override public void onClosePanel() { togglePanel(false); }

    @Override public void onPickColor(String key, String label, int def, View swatch) {
        ColorPicker.show(this, label, Prefs.getInt(this, key, def), color -> {
            Prefs.setInt(this, key, color);
            setSwatchColor(swatch, color);
            if (overlay != null) overlay.reloadPrefs();
        });
    }

    private void setSwatchColor(View swatch, int color) {
        float d = getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color | 0xFF000000);
        g.setCornerRadius(8 * d);
        g.setStroke(Math.max(1, Math.round(1.2f * d)), 0x59FFFFFF);
        swatch.setBackground(g);
    }

    /* ---------------------------------------------------------------- session */

    private void createSession() {
        GeckoSessionSettings ss = new GeckoSessionSettings();
        ss.setUseTrackingProtection(false);
        ss.setSuspendMediaWhenInactive(false);
        ss.setAllowJavascript(true);
        ss.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
        ss.setUserAgentOverride(chromeUa());
        ss.setViewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE);
        ss.setDisplayMode(GeckoSessionSettings.DISPLAY_MODE_FULLSCREEN);

        GeckoSession s = new GeckoSession(ss);
        s.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onFullScreen(GeckoSession sc, boolean fullScreen) { applyImmersive(); }
        });
        installPromptDelegate(s);
        s.setProgressDelegate(new GeckoSession.ProgressDelegate() {
            @Override public void onPageStart(GeckoSession sc, String url) {
                if (!isShootingPointUri(url)) return;
                main.post(() -> {
                    guardPassed = false;
                    gameFireHeld = false;
                    if (overlay != null) overlay.clear();
                    updateGuardStatus(I18n.tr(MainActivity.this, "Shield: กำลังตรวจสอบ...", "Shield: Checking..."));
                    diag("page_start", "", "");
                    sendCfg();
                    new Thread(() -> {
                        boolean ok = GuardPolicyClient.refresh(MainActivity.this);
                        if (ok) main.post(MainActivity.this::sendGuardPolicy);
                    }).start();
                });
            }
        });
        s.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession sc, LoadRequest req) {
                String url = req == null || req.uri == null ? "" : String.valueOf(req.uri);
                if (isDiscordOAuthUri(url)) {
                    main.post(() -> openDiscordAuth(url));
                    return GeckoResult.fromValue(AllowOrDeny.DENY);
                }
                return null;
            }

            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession cur, String uri) {
                if (isDiscordOAuthUri(uri)) {
                    main.post(() -> openDiscordAuth(uri));
                    return GeckoResult.fromValue(null);
                }
                if (uri != null) main.post(() -> { try { if (session != null) session.loadUri(uri); } catch (Throwable ignored) {} });
                return GeckoResult.fromValue(null);
            }
        });
        session = s;
        session.open(runtime);
        geckoView.setSession(session);
        try { session.setActive(true); geckoView.requestFocus(); } catch (Throwable ignored) {}
        active = true;
        sendCfg();
        loadGameAfterWipe();
    }

    /** Wipe the game origin FIRST (browser-evade guard, v0.4.1 rule) and only then load the game.
        Falls back to loading after 3.5 s when the wipe never answers. */
    private void loadGameAfterWipe() {
        final boolean[] loaded = {false};
        final Runnable load = () -> {
            if (loaded[0]) return;
            loaded[0] = true;
            try { if (session != null) session.loadUri(START_URL); } catch (Throwable ignored) {}
        };
        if (!Prefs.getBool(this, "autoWipeIdentity", true)) { load.run(); return; }
        GeckoResult<Void> wipe = SiteData.wipeGameSiteData(runtime);
        if (wipe == null) {
            SiteData.requestExtensionClear(bridge);
            load.run();
            return;
        }
        wipe.accept(v -> main.post(load), e -> main.post(load));
        main.postDelayed(load, 3500);
    }

    private static boolean isShootingPointUri(String url) {
        try {
            String h = Uri.parse(url).getHost();
            if (h == null) return false;
            h = h.toLowerCase(Locale.US);
            return h.equals("shootingpoint.xyz") || h.endsWith(".shootingpoint.xyz");
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isDiscordOAuthUri(String url) {
        try {
            Uri u = Uri.parse(url);
            String h = u.getHost();
            if (h == null) return false;
            h = h.toLowerCase(Locale.US);
            return h.endsWith("discord.com") || h.endsWith("discordapp.com");
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isDiscordAuthCallbackUri(String url) {
        try {
            Uri u = Uri.parse(url);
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

    /* --------------------------------------------------------- Discord overlay */

    private void openDiscordAuth(String url) {
        if (authOverlay != null || gameRoot == null) return;
        final GeckoRuntime rt = ensureRuntime();
        FrameLayout ov = new FrameLayout(this);
        ov.setBackgroundColor(Color.BLACK);
        GeckoView gv = new GeckoView(this);
        gv.setBackgroundColor(Color.BLACK);
        ov.addView(gv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView close = tv(I18n.tr(this, "ปิด", "Close"), 12, Color.WHITE, true);
        close.setGravity(Gravity.CENTER);
        close.setBackground(round(0x99000000, 8, 0, 0));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(68), dp(38), Gravity.TOP | Gravity.END);
        clp.setMargins(0, dp(10), dp(10), 0);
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
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession sc, LoadRequest request) {
                String u = request == null || request.uri == null ? "" : String.valueOf(request.uri);
                if (isDiscordAuthCallbackUri(u)) {
                    main.post(() -> finishDiscordAuth(u));
                    return GeckoResult.fromValue(AllowOrDeny.DENY);
                }
                return null;
            }

            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession sc, String uri) {
                if (isDiscordAuthCallbackUri(uri)) {
                    main.post(() -> finishDiscordAuth(uri));
                } else if (uri != null) {
                    main.post(() -> { try { as.loadUri(uri); } catch (Throwable ignored) {} });
                }
                return GeckoResult.fromValue(null);
            }
        });

        authOverlay = ov;
        authView = gv;
        authSession = as;
        gameRoot.addView(ov, new FrameLayout.LayoutParams(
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

    /* ------------------------------------------------------ `<select>` prompts */

    private void installPromptDelegate(GeckoSession s) {
        if (s == null) return;
        s.setPromptDelegate(new GeckoSession.PromptDelegate() {
            @Override public GeckoResult<PromptResponse> onChoicePrompt(GeckoSession session, ChoicePrompt prompt) {
                return showChoicePrompt(prompt);
            }
        });
    }

    private GeckoResult<GeckoSession.PromptDelegate.PromptResponse> showChoicePrompt(final GeckoSession.PromptDelegate.ChoicePrompt prompt) {
        final GeckoResult<GeckoSession.PromptDelegate.PromptResponse> result = new GeckoResult<>();
        try {
            final List<GeckoSession.PromptDelegate.ChoicePrompt.Choice> flat = new ArrayList<>();
            if (prompt.choices != null) {
                for (GeckoSession.PromptDelegate.ChoicePrompt.Choice c : prompt.choices) {
                    if (c == null) continue;
                    if (c.items != null && c.items.length > 0) {
                        for (GeckoSession.PromptDelegate.ChoicePrompt.Choice sub : c.items) {
                            if (sub != null && !sub.disabled) flat.add(sub);
                        }
                    } else if (!c.disabled) {
                        flat.add(c);
                    }
                }
            }
            Log.i("PBS_SELECT", "choice prompt type=" + prompt.type + " n=" + flat.size());
            if (flat.isEmpty()) {
                result.complete(prompt.dismiss());
                return result;
            }
            final GeckoSession.PromptDelegate.ChoicePrompt.Choice[] choices = flat.toArray(new GeckoSession.PromptDelegate.ChoicePrompt.Choice[0]);
            final CharSequence[] labels = new CharSequence[choices.length];
            int checked = -1;
            for (int i = 0; i < choices.length; i++) {
                labels[i] = choices[i].label != null ? choices[i].label : "";
                if (choices[i].selected && checked < 0) checked = i;
            }
            AlertDialog.Builder b = new AlertDialog.Builder(this);
            if (prompt.title != null && !prompt.title.isEmpty()) b.setTitle(prompt.title);
            if (prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE) {
                final boolean[] picked = new boolean[choices.length];
                for (int i = 0; i < choices.length; i++) picked[i] = choices[i].selected;
                b.setMultiChoiceItems(labels, picked, null);
                b.setPositiveButton(I18n.tr(this, "ตกลง", "OK"), (d, w) -> {
                    List<String> ids = new ArrayList<>();
                    for (int i = 0; i < choices.length; i++) if (picked[i]) ids.add(choices[i].id);
                    result.complete(prompt.confirm(ids.toArray(new String[0])));
                });
                b.setNegativeButton(I18n.tr(this, "ยกเลิก", "Cancel"), (d, w) -> result.complete(prompt.dismiss()));
            } else {
                b.setSingleChoiceItems(labels, checked, (d, which) -> {
                    result.complete(prompt.confirm(choices[which]));
                    d.dismiss();
                });
                b.setNegativeButton(I18n.tr(this, "ยกเลิก", "Cancel"), (d, w) -> result.complete(prompt.dismiss()));
            }
            AlertDialog dlg = b.create();
            dlg.setOnCancelListener(d -> { if (!prompt.isComplete()) result.complete(prompt.dismiss()); });
            dlg.show();
        } catch (Throwable t) {
            Log.i("PBS_SELECT", "choice prompt failed: " + t);
            try { if (!prompt.isComplete()) result.complete(prompt.dismiss()); } catch (Throwable ignored) {}
        }
        return result;
    }

    /* --------------------------------------------------------------- heartbeat */

    private void startHeartbeat() {
        main.postDelayed(new Runnable() {
            @Override public void run() {
                if (!active) return;
                beat();
                main.postDelayed(this, 60_000);
            }
        }, 60_000);
    }

    private void beat() {
        new Thread(() -> {
            LicenseClient.Result r = LicenseClient.heartbeat(this, licenseKey);
            if (r.code == LicenseClient.OK && r.ok) {
                heartbeatMisses = 0;
                GuardPolicyClient.refresh(MainActivity.this);
                sendGuardPolicy();
                return;
            }
            if (r.code == LicenseClient.NET || r.code == LicenseClient.SERVER5XX) {
                heartbeatMisses++;
                Log.w(TAG, "heartbeat transient miss=" + heartbeatMisses);
                if (heartbeatMisses >= 2) {
                    main.postDelayed(this::beat, 6000);
                    if (heartbeatMisses >= 4) main.post(() -> stopSession("เชื่อมต่อเซิร์ฟเวอร์ไม่ได้"));
                }
                return;
            }
            if (r.code == LicenseClient.LOCKDOWN) { main.post(() -> showLockdown(r.message)); return; }
            main.post(() -> stopSession(r.message));
        }).start();
    }

    private void stopSession(String why) {
        active = false;
        inGame = false;
        refreshFpsUnlock();
        sendCtrl();
        gameRoot.setVisibility(View.GONE);
        gateWrap.setVisibility(View.VISIBLE);
        gateWrap.bringToFront();
        setGateBusy(false);
        setStatus(why == null || why.isEmpty() ? "ยุติ session" : why);
        try { if (session != null) session.loadUri("about:blank"); } catch (Throwable ignored) {}
    }

    /* ------------------------------------------------------------ bridge traffic */

    private void sendCfg() {
        sendGuardPolicy();
        sendFpsConfig();
        sendPollConfig();
        sendAimConfig();
        sendCtrl();
    }

    private void sendGuardPolicy() {
        try {
            JSONObject m = new JSONObject();
            m.put("type", "guard_policy");
            m.put("seq", GuardPolicyClient.activeSeq());
            m.put("file", GuardPolicyClient.activeFile(this));
            m.put("sha256", GuardPolicyClient.activeSha(this));
            m.put("guard_gate", GuardPolicyClient.gate());
            m.put("shield_mode", GuardPolicyClient.shield());
            m.put("platform", "android");
            String ops = GuardPolicyClient.shieldOpsJson();
            if (ops != null && !ops.isEmpty()) m.put("shield_ops", new JSONObject(ops));
            bridge.send(m);
        } catch (Exception ignored) {}
    }

    private void sendFpsConfig() {
        try {
            JSONObject m = new JSONObject();
            m.put("type", "fps_config");
            m.put("unlock", Prefs.getBool(this, "unlockFps", true));
            bridge.send(m);
        } catch (Exception ignored) {}
    }

    private void sendPollConfig() {
        try {
            JSONObject m = new JSONObject();
            m.put("type", "poll_config");
            m.put("enabled", true);
            m.put("esp", Prefs.getBool(this, "espOn", true));
            m.put("bones", true);
            m.put("maxDist", 0);
            bridge.send(m);
        } catch (Exception ignored) {}
    }

    private String geckoBone(String raw) {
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
        String[] mapKey = {"0", "3", "4", "1", "2", "5", "8", "6", "9", "7", "10", "11", "14", "12", "15", "13", "16"};
        String[] mapPart = {"head", "neck", "chest", "chest", "pelvis", "upperarm", "upperarm", "forearm", "forearm",
                "hand", "hand", "thigh", "thigh", "shin", "shin", "foot", "foot"};
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        for (String raw : Prefs.getSet(this, "aimExclude")) {
            for (int i = 0; i < mapKey.length; i++) {
                if (mapKey[i].equals(raw)) seen.add(mapPart[i]);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String p : seen) {
            if (sb.length() > 0) sb.append(',');
            sb.append(p);
        }
        return sb.toString();
    }

    private void sendAimConfig() {
        try {
            boolean aimOn = Prefs.getBool(this, "aimOn", false);
            String aimHold = Prefs.getString(this, "aimHold", "hold");
            boolean aimActive = aimOn && ("always".equals(aimHold) || gameFireHeld);
            String aimMode = Prefs.getString(this, "aimMode", "auto");
            JSONObject m = new JSONObject();
            m.put("type", "aim_config");
            m.put("enabled", aimOn);
            m.put("active", aimActive);
            m.put("smooth", clamp(Prefs.getInt(this, "aimSmooth", 35), 1, 100));
            m.put("fovDegMode", Prefs.getBool(this, "aimFovDegMode", false));
            m.put("fovDeg", clamp(Prefs.getInt(this, "aimFovDeg", 18), 1, 180));
            m.put("fovPx", clamp(Prefs.getInt(this, "aimFovPx", 140), 10, 800));
            m.put("bone", "bone".equals(aimMode) ? geckoBone(Prefs.getString(this, "aimBone", "0")) : "auto");
            m.put("block", geckoBlock());
            m.put("visibleOnly", Prefs.getBool(this, "aimVisibleOnly", true));
            m.put("predictMs", clamp(Prefs.getInt(this, "aimPredictMs", 30), 0, 250));
            m.put("track", clamp(Prefs.getInt(this, "aimTrack", 100), 0, 150));
            m.put("hideLock", false);
            bridge.send(m);
        } catch (Exception ignored) {}
    }

    private void sendCtrl() {
        try {
            boolean aimOn = Prefs.getBool(this, "aimOn", false);
            boolean aimHold = "hold".equals(Prefs.getString(this, "aimHold", "hold"));
            boolean fr = Prefs.getBool(this, "fastReloadOn", false);
            boolean fs = Prefs.getBool(this, "fastSwapOn", false);
            boolean nr = Prefs.getBool(this, "noRecoilOn", false);
            boolean ns = Prefs.getBool(this, "noSpreadOn", false);
            boolean fireEnabled = Prefs.getBool(this, "fireSwapOn", true);
            boolean scopeEnabled = Prefs.getBool(this, "scopeOn", true);
            boolean nrEnabled = Prefs.getBool(this, "nrPulseOn", true);
            boolean trigEnabled = Prefs.getBool(this, "triggerOn", true);
            boolean fireActive = fireEnabled && fireHeld;
            boolean scopeActive = scopeEnabled && scopeHeld;
            boolean nrActive = nrEnabled && nrHeld;
            boolean scopeOff = scopeActiveSent && !scopeActive;
            scopeActiveSent = scopeActive;

            JSONObject m = new JSONObject();
            m.put("type", "ctrl_config");
            m.put("enabled", active);
            m.put("fireOn", fireActive);
            m.put("fireOnce", false);
            m.put("fireSwap", fireEnabled);
            m.put("fireGun", Prefs.getString(this, "fireGun", "primary"));
            m.put("fireGunDelayMs", clamp(Prefs.getInt(this, "fireGunDelayMs", 100), -2000, 2000));
            m.put("scopeOn", scopeActive);
            m.put("scopeOnce", false);
            m.put("scopeOff", scopeOff);
            m.put("triggerOn", trigEnabled && trigHeld);
            m.put("trigger", trigEnabled);
            m.put("noRecoilOn", nrActive);
            m.put("noRecoilOnce", false);
            m.put("nrMs1", clamp(Prefs.getInt(this, "noRecoilMs1", 1), 1, 500));
            m.put("nrMs2", clamp(Prefs.getInt(this, "noRecoilMs2", 5), 1, 500));
            m.put("nrMs3", clamp(Prefs.getInt(this, "noRecoilMs3", 90), 1, 2000));
            m.put("turboOn", fr || fs || nr || ns);
            m.put("aimFireOn", aimOn && aimHold);
            m.put("turboReload", fr);
            m.put("turboSwitch", fs);
            m.put("noRecoil", nr);
            m.put("noSpread", ns);
            m.put("reloadPct", Prefs.getInt(this, "fastReloadLevel", 40));
            m.put("swapPct", Prefs.getInt(this, "fastSwapLevel", 60));
            m.put("recoilPct", Prefs.getInt(this, "noRecoilLevel", 100));
            m.put("spreadPct", Prefs.getInt(this, "noSpreadLevel", 100));
            m.put("block", active ? geckoBlock() : "license");
            bridge.send(m);
        } catch (Exception ignored) {}
    }

    private void handleBridge(String type, JSONObject o) {
        if ("ac_state".equals(type)) { handleAc(o); return; }
        if ("frame".equals(type) || "frame_json".equals(type)) {
            if (guardPassed && overlay != null) overlay.updateFrame(o.optJSONObject("data"));
            return;
        }
        if ("aim".equals(type)) return;
        if ("status".equals(type)) {
            String code = o.optString("code", "");
            if (code.startsWith("ac_")) { handleAc(o); return; }
            if ("page_ready".equals(code)) {
                diag("page_ready", "", "");
                sendCfg();
            }
            if ("guard_patched".equals(code)) {
                guardPassed = true;
                diag("guard_patched", o.optString("file", ""), o.optString("fullSha", ""));
                updateGuardStatus("Shield: Active");
            }
            if ("guard_unverified".equals(code) || "guard_pattern_missing".equals(code)) {
                diag(code, o.optString("file", ""), o.optString("fullSha", ""));
                onGuardMismatch(o.optString("file", ""), o.optString("fullSha", ""), code);
            }
            if ("webrequest_unavailable".equals(code) || "filter_unavailable".equals(code)
                    || "filter_error".equals(code) || "probe_unavailable".equals(code)) {
                diag(code, "", "");
                updateGuardStatus("Shield: " + code);
            }
            if ("ac_error".equals(code) || "site_data_cleared".equals(code) || "site_data_clear_failed".equals(code)) {
                diag(code, "", "");
            }
            Log.i(TAG, "bridge status " + code);
            return;
        }
        if ("guard".equals(type)) {
            String name = o.optString("msg", "");
            if (GuardPolicyClient.isApproved(name)) {
                updateGuardStatus("Shield: Active " + name);
            } else {
                onGuardMismatch(name, "", "guard_changed");
            }
            return;
        }
        if ("ctrl".equals(type)) {
            boolean gf = o.optBoolean("gameFire", false);
            if (gf != gameFireHeld) {
                gameFireHeld = gf;
                if (Prefs.getBool(this, "aimOn", false) && "hold".equals(Prefs.getString(this, "aimHold", "hold"))) {
                    sendAimConfig();
                }
            }
            return;
        }
        if ("ready".equals(type) || "getcfg".equals(type)) {
            sendCfg();
        }
    }

    private void handleAc(JSONObject o) {
        long now = System.currentTimeMillis();
        if (now - lastAcReportAt < 30_000) return;
        lastAcReportAt = now;
        try {
            JSONObject counters = new JSONObject();
            counters.put("drops", o.opt("drops"));
            counters.put("kinds", o.opt("kinds"));
            counters.put("wrapped", o.opt("wrapped"));
            counters.put("conns", o.opt("conns"));
            counters.put("beatOp", o.opt("beatOp"));
            counters.put("engine", "gecko");
            LicenseClient.reportAc(this, licenseKey, o.optString("mode", "observe"), counters);
            Log.i(TAG, "ac_state " + counters);
        } catch (Exception ignored) {}
    }

    private final java.util.HashSet<String> diagSent = new java.util.HashSet<>();

    /** One-shot diagnostic row in ac_incidents (kind "diag_<event>") so a device run can be
        followed from the server side without logcat. */
    private void diag(final String kind, final String file, final String sha) {
        if (kind == null || kind.isEmpty() || licenseKey == null || licenseKey.isEmpty()) return;
        synchronized (diagSent) {
            if (!diagSent.add(kind)) return;
        }
        new Thread(() -> LicenseClient.reportAcEvent(this, licenseKey, "diag_" + kind, file, sha)).start();
    }

    private void updateGuardStatus(String text) {
        final String t = text == null ? "Shield: Active" : text;
        main.post(() -> {
            if (guardBadge != null) guardBadge.setText(t);
            if (panel != null) panel.guardStatusText = t;
            refreshGuardBadge();
        });
    }

    private void refreshGuardBadge() {
        if (guardBadge == null) return;
        boolean show = Prefs.getBool(this, "showGuard", true) && active && gameRoot != null && gameRoot.getVisibility() == View.VISIBLE;
        guardBadge.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /* PC/iOS parity: on a mismatch refresh the signed policy once, then either tolerate
       (gate observe/off) or stop features. Never brick the user for a rename. */
    private void onGuardMismatch(String file, String sha, String code) {
        updateGuardStatus(I18n.tr(this, "Shield: กำลังอัปเดต...", "Shield: Updating..."));
        boolean ok = GuardPolicyClient.refresh(this);
        if (ok && (file.isEmpty() || GuardPolicyClient.isApproved(file))) {
            sendGuardPolicy();
            updateGuardStatus(I18n.tr(this, "Shield: อัปเดตตัวตรวจแล้ว", "Shield: Policy updated"));
            return;
        }
        LicenseClient.reportGuard(this, licenseKey, file, sha);
        String gate = GuardPolicyClient.gate();
        if (!"strict".equals(gate)) {
            Log.w(TAG, "guard mismatch " + file + " tolerated in gate " + gate);
            updateGuardStatus(I18n.tr(this, "Shield: เตือน ", "Shield: Warn ") + file);
            return;
        }
        active = false;
        sendCtrl();
        main.post(() -> new AlertDialog.Builder(this)
                .setTitle("ระบบป้องกันเปลี่ยนแปลง")
                .setMessage("ไฟล์ guard ไม่ตรงกับข้อมูลอัปเดต (" + file + ")\nอย่าเล่นต่อจนกว่าจะมีเวอร์ชันใหม่")
                .setPositiveButton("ปิดแอป", (d, w) -> finish())
                .setCancelable(false)
                .show());
    }

    /* ------------------------------------------------------- scroll passthrough */

    private void forwardFabTouch(FloatingControlView fab, MotionEvent event) {
        if (event == null) return;
        GeckoView target = geckoView;
        if (target == null) { event.recycle(); return; }
        final int action = event.getActionMasked();
        try {
            if (fab != null && action == MotionEvent.ACTION_DOWN) {
                forwardSource = fab;
                forwardDownTime = event.getDownTime();
            }
            int[] gvLoc = new int[2];
            int[] rootLoc = new int[2];
            target.getLocationInWindow(gvLoc);
            gameRoot.getLocationInWindow(rootLoc);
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

    private void resetAssistHoldState() {
        boolean changed = fireHeld || scopeHeld || nrHeld || trigHeld;
        fireHeld = scopeHeld = nrHeld = trigHeld = false;
        if (fabFire != null) fabFire.setHolding(false);
        if (fabScope != null) fabScope.setHolding(false);
        if (fabNr != null) fabNr.setHolding(false);
        if (fabTrig != null) fabTrig.setHolding(false);
        if (changed) sendCtrl();
    }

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
                cancelForwardedStream();
                return super.dispatchTouchEvent(ev);
            }
            if (action == MotionEvent.ACTION_POINTER_DOWN || ev.getPointerCount() > 1) {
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

    /* -------------------------------------------------------------- fps unlock */

    private void refreshFpsUnlock() {
        if (resumed && inGame && Prefs.getBool(this, "unlockFps", true)) applyMaxRefreshRate();
        else clearMaxRefreshRate();
    }

    private void applyMaxRefreshRate() {
        try {
            if (!resumed || !inGame || !Prefs.getBool(this, "unlockFps", true)) {
                clearMaxRefreshRate();
                return;
            }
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
                Display.Mode bestAny = null, bestSameRes = null;
                float bestAnyRate = 0f, bestSameResRate = 0f;
                if (modes != null) {
                    for (Display.Mode m : modes) {
                        if (m == null) continue;
                        float r = m.getRefreshRate();
                        boolean sameRes = current != null
                                && m.getPhysicalWidth() == current.getPhysicalWidth()
                                && m.getPhysicalHeight() == current.getPhysicalHeight();
                        if (sameRes && r > bestSameResRate) { bestSameRes = m; bestSameResRate = r; }
                        if (r > bestAnyRate || (r == bestAnyRate && sameRes)) { bestAny = m; bestAnyRate = r; }
                    }
                }
                if (bestSameRes != null) { best = bestSameRes; bestRate = bestSameResRate; }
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
            Log.i("PBS_FPS", "unlock target=" + bestRate);
            applyFrameRateToViewTree(geckoView, bestRate);
            if (overlay != null) applyViewRequestedRate(overlay, bestRate);
            if (gearPill != null) applyViewRequestedRate(gearPill, bestRate);
        } catch (Throwable t) {
            Log.i("PBS_FPS", "unlock failed: " + t);
        }
    }

    private void clearMaxRefreshRate() {
        try {
            for (SurfaceView sv : rateHookedSurfaces.keySet()) {
                if (sv == null) continue;
                try {
                    SurfaceHolder holder = sv.getHolder();
                    Surface surface = holder == null ? null : holder.getSurface();
                    if (surface != null && surface.isValid() && Build.VERSION.SDK_INT >= 34) surface.clearFrameRate();
                } catch (Throwable ignored) {}
            }
            WindowManager.LayoutParams lp = getWindow().getAttributes();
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
        if (v instanceof SurfaceView) {
            hookSurfaceView((SurfaceView) v, rate);
        } else if (v instanceof TextureView) {
            applyViewRequestedRate(v, rate);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyFrameRateToViewTree(g.getChildAt(i), rate);
        }
    }

    private void applyViewRequestedRate(View v, float rate) {
        if (v == null || rate <= 0f) return;
        if (Build.VERSION.SDK_INT >= 35) {
            try { v.setRequestedFrameRate(rate); } catch (Throwable ignored) {}
        }
    }

    private void hookSurfaceView(final SurfaceView sv, final float rate) {
        if (sv == null) return;
        try {
            final SurfaceHolder holder = sv.getHolder();
            if (holder == null) return;
            applySurfaceRate(holder.getSurface(), rate);
            if (rateHookedSurfaces.put(sv, Boolean.TRUE) == null) {
                holder.addCallback(new SurfaceHolder.Callback() {
                    @Override public void surfaceCreated(SurfaceHolder h) {
                        if (!Prefs.getBool(MainActivity.this, "unlockFps", true)) return;
                        applySurfaceRate(h.getSurface(), targetRefreshRate > 0f ? targetRefreshRate : rate);
                    }
                    @Override public void surfaceChanged(SurfaceHolder h, int format, int w, int hgt) {
                        if (!Prefs.getBool(MainActivity.this, "unlockFps", true)) return;
                        applySurfaceRate(h.getSurface(), targetRefreshRate > 0f ? targetRefreshRate : rate);
                    }
                    @Override public void surfaceDestroyed(SurfaceHolder h) {}
                });
            }
        } catch (Throwable ignored) {}
    }

    private void applySurfaceRate(Surface surface, float rate) {
        if (surface == null || rate <= 0f || !surface.isValid()) return;
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                surface.setFrameRate(rate, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE, Surface.CHANGE_FRAME_RATE_ALWAYS);
            } else if (Build.VERSION.SDK_INT >= 30) {
                surface.setFrameRate(rate, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE);
            }
        } catch (Throwable ignored) {}
    }

    /* ------------------------------------------------------------------ chrome */

    private void applyImmersive() {
        try {
            if (isX86Abi()) {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                return;
            }
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController c = getWindow().getInsetsController();
                if (c != null) {
                    c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
        } catch (Throwable ignored) {}
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyImmersive();
            refreshFpsUnlock();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        applyImmersive();
        try { if (session != null) session.setActive(true); } catch (Throwable ignored) {}
        if (active) sendCfg();
        refreshFpsUnlock();
        refreshGuardBadge();
    }

    @Override protected void onPause() {
        resumed = false;
        clearForwardedTouch();
        fireHeld = scopeHeld = nrHeld = trigHeld = false;
        sendCtrl();
        refreshFpsUnlock();
        try { if (session != null) session.setActive(false); } catch (Throwable ignored) {}
        super.onPause();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (panelVisible) { togglePanel(false); return true; }
                if (editMode) { exitButtonEditMode(); return true; }
                finish();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override protected void onDestroy() {
        active = false;
        inGame = false;
        clearMaxRefreshRate();
        closeDiscordAuth();
        try {
            if (geckoView != null) {
                GeckoSession released = geckoView.releaseSession();
                if (released != null) released.close();
            }
        } catch (Throwable ignored) {}
        try { if (session != null && session.isOpen()) session.close(); } catch (Throwable ignored) {}
        AssetVault.deleteStaged(this);
        AssetVault.clear();
        session = null;
        geckoView = null;
        super.onDestroy();
    }

    /* ------------------------------------------------------------- helpers */

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView button(String text, int r, int g, int b, int fg, float sp, float radiusDp) {
        TextView t = tv(text, sp, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        t.setBackground(round(Color.rgb(r, g, b), radiusDp, 0, 0));
        return t;
    }

    private Drawable round(int fill, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(radiusDp * getResources().getDisplayMetrics().density);
        if (strokeColor != 0 && strokeDp > 0) {
            d.setStroke(Math.max(1, Math.round(strokeDp * getResources().getDisplayMetrics().density)), strokeColor);
        }
        return d;
    }
}
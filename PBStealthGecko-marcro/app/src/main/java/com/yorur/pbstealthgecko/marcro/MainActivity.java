package com.yorur.pbstealthgecko.marcro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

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
import java.util.ArrayList;
import java.util.List;

/* PBStealthGecko-marcro — ASSIST-only Android client.

   Pipeline (all four steps must succeed before the game is shown):
     Integrity.check -> LicenseClient.activate -> GuardPolicyClient.refresh
     -> AssetVault.loadFromRemote (writes filesDir/pbext/background.js)
     -> GeckoRuntime.registerWebExtension(pbext) -> session.loadUri(game)
   The extension owns the guard patch (browser.webRequest.filterResponseData in background.js)
   and the wire layer (acStep); the app only decides *which* guard file is expected, sends the
   hold/tap control contract, and reports what came back.

   Buttons are host-side views drawn over the GeckoView, so the page sees no extra DOM node and
   no extra canvas (guard checks extra-canvas / OVERLAY_SHARE). */
public final class MainActivity extends Activity {
    private static final String TAG = "PBS";
    private static final String START_URL = "https://shootingpoint.xyz/";
    private static final long TAP_MS = 260;

    private final Handler main = new Handler(Looper.getMainLooper());
    private GeckoRuntime runtime;
    private GeckoView geckoView;
    private GeckoSession session;
    private final Bridge bridge = new Bridge();

    private FrameLayout root;
    private View gate;                       /* license key screen */
    private EditText keyInput;
    private TextView statusLine;
    private LinearLayout panel;
    private TextView panelInfo;
    private boolean panelVisible;

    private Button btnFire, btnScope, btnNr, btnTrig;
    private final List<Button> fabButtons = new ArrayList<>();
    private boolean fireHeld, scopeHeld, nrHeld, trigHeld;
    private long fireDownAt, scopeDownAt, nrDownAt, trigDownAt;

    private volatile boolean active;         /* licensed + runtime loaded + guard passed */
    private volatile boolean lockdownShown;
    private String licenseKey = "";
    private String planText = "";
    private String expiresText = "";
    private int heartbeatMisses;
    private long lastAcReportAt;

    /* ---------------------------------------------------------------- lifecycle */

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } catch (Throwable ignored) {}

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        geckoView = new GeckoView(this);
        geckoView.setBackgroundColor(Color.BLACK);
        root.addView(geckoView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildGate();
        buildFabButtons();
        buildPanel();
        setContentView(root);
        applyImmersive();

        Integrity.Verdict iv = Integrity.check(this);
        if (!iv.clean()) {
            Log.w(TAG, "integrity flags=" + iv.flags() + " detail=" + iv.detail);
        }
        bridge.addListener(new Bridge.Listener() {
            @Override public void onBridgeMessage(String type, JSONObject message) { handleBridge(type, message); }
            @Override public void onBridgeConnected() { main.post(() -> { sendGuardPolicy(); sendCtrl(); }) ; }
            @Override public void onBridgeDisconnected() { main.post(() -> setStatus("ระบบหลุด")) ; }
        });

        runtime = ensureRuntime();
        if (Prefs.getString(this, "licenseKey", "").trim().length() > 6) {
            keyInput.setText(Prefs.getString(this, "licenseKey", ""));
        }
        gate.bringToFront();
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
                /* geckoview 162 has no Builder.webExtensions(); extensions run when the web
                   extension API is enabled for the runtime. */
                .extensionsWebAPIEnabled(true);
        try {
            StringBuilder yaml = new StringBuilder("prefs:\n");
            yaml.append("  device.sensors.enabled: true\n");
            yaml.append("  device.sensors.motion.enabled: true\n");
            yaml.append("  device.sensors.orientation.enabled: true\n");
            yaml.append("  extensions.getStartupPrefs.enabled: true\n");
            /* GeckoView's geckoview-prefs.js sets xpinstall.signatures.required=true, but this
               AAR is built with MOZ_REQUIRE_SIGNING=false so the pref is honoured: without it
               install("file://…xpi") answers ERROR_SIGNEDSTATE_REQUIRED because the bridge
               cannot carry a Mozilla signature. */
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

    /* ------------------------------------------------------------------- gate UI */

    private void buildGate() {
        gate = new LinearLayout(this);
        ((LinearLayout) gate).setOrientation(LinearLayout.VERTICAL);
        gate.setBackgroundColor(Color.rgb(8, 10, 16));
        int pad = dp(22);
        gate.setPadding(pad, pad, pad, pad);
        root.addView(gate, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView title = new TextView(this);
        title.setText("PB Assist");
        title.setTextColor(Color.rgb(190, 210, 255));
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        ((LinearLayout) gate).addView(title);

        keyInput = new EditText(this);
        keyInput.setHint("License key");
        keyInput.setTextColor(Color.WHITE);
        keyInput.setHintTextColor(Color.rgb(120, 130, 150));
        keyInput.setSingleLine(true);
        keyInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        ((LinearLayout) gate).addView(keyInput, lp);

        Button go = new Button(this);
        go.setText("เข้าสู่ระบบ");
        lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        lp.topMargin = dp(10);
        ((LinearLayout) gate).addView(go, lp);
        go.setOnClickListener(v -> startFlow());

        Button reset = new Button(this);
        reset.setText("ล้าง id เครื่อง / ล้างแคชเกม");
        lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        lp.topMargin = dp(6);
        ((LinearLayout) gate).addView(reset, lp);
        reset.setOnClickListener(v -> {
            SiteData.wipeGameSiteData(runtime, bridge);
            Toast.makeText(this, "ล้างข้อมูลเกมแล้ว", Toast.LENGTH_SHORT).show();
        });

        statusLine = new TextView(this);
        statusLine.setTextColor(Color.rgb(150, 170, 200));
        statusLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        ((LinearLayout) gate).addView(statusLine, lp);
    }

    private void setStatus(String s) {
        if (statusLine != null) statusLine.setText(s == null ? "" : s);
    }

    private void startFlow() {
        final String key = keyInput.getText().toString().trim();
        if (key.length() < 6) { setStatus("ใส่คีย์ให้ครบก่อน"); return; }
        licenseKey = key;
        Prefs.setString(this, "licenseKey", key);
        setStatus("กำลังตรวจสอบคีย์...");
        setEnabled(false);
        new Thread(() -> {
            LicenseClient.Result act = LicenseClient.activate(this, key);
            if (!act.ok) { fail(act.code, act.message); return; }
            planText = act.plan;
            expiresText = act.expires;
            setStatus("อัปเดตระบบป้องกัน...");
            GuardPolicyClient.refresh(this);
            setStatus("ดาวน์โหลดระบบช่วยเล่น...");
            AssetVault.loadFromRemote(this, key, LicenseClient.hwid(this), (ok, msg, staged) -> {
                if (!ok) { fail(LicenseClient.NET, msg); return; }
                main.post(() -> registerExtension(staged));
            });
        }).start();
    }

    private void setEnabled(boolean enabled) {
        if (keyInput != null) keyInput.setEnabled(enabled);
    }

    private void fail(int code, String message) {
        main.post(() -> {
            setEnabled(true);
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

    /* ------------------------------------------------------------- extension */

    /** geckoview 162 API: GeckoRuntime.getWebExtensionController().install(uri, id) - there is no
     *  WebExtension.Builder and no runtime.registerWebExtension(). The unpacked bridge lives in
     *  filesDir/pbext (manifest.json + content.js staged from APK assets by AssetVault/
     *  sync-ext-assets, background.js written by AssetVault after decrypt), so it is installed by
     *  file:// URI and bound to the app with setMessageDelegate(delegate, "pbgecko"). */
    /** install(uri, id) must present the SAME id the manifest declares, or Gecko rejects the
     *  install; the shipped manifest uses pbgecko@local, and we read it back defensively. */
    private static final String EXT_ID_FALLBACK = "pbgecko@local";

    private String extIdFromManifest(File extDir) {
        try {
            File mf = new File(extDir, "manifest.json");
            if (!mf.isFile()) return EXT_ID_FALLBACK;
            String text = new String(AssetVault.readAll(new java.io.FileInputStream(mf)), "UTF-8");
            JSONObject o = new JSONObject(text);
            String id = o.optJSONObject("browser_specific_settings")
                    .optJSONObject("gecko").optString("id", "");
            if (id.isEmpty()) id = o.optJSONObject("applications").optJSONObject("gecko").optString("id", "");
            return id.isEmpty() ? EXT_ID_FALLBACK : id;
        } catch (Throwable t) {
            return EXT_ID_FALLBACK;
        }
    }

    private void registerExtension(File staged) {
        /* staged is filesDir/pbext.xpi (AssetVault.stage); the manifest lives in filesDir/pbext. */
        File extDir = new File(getFilesDir(), AssetVault.EXT_DIR);
        File xpi = staged != null ? staged : new File(getFilesDir(), AssetVault.EXT_XPI);
        if (!extDir.isDirectory() || !xpi.isFile()) {
            setStatus("ไม่มีไฟล์ bridge");
            return;
        }
        try {
            final WebExtensionController wec = runtime.getWebExtensionController();
            if (wec == null) { setStatus("WebExtensionController ไม่มีใน AAR นี้"); return; }

            /* Auto-approve our own bridge's permission prompt so install() cannot stall on a
               dialog we never show. */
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

            /* install() -> AddonManager.getInstallForURL -> LocalAddonInstall.loadManifest reads a
               zip archive, so the URI must point at the .xpi file (a directory URI fails). */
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
                main.post(this::onReadyToPlay);
                /* Gecko has read the manifest/scripts by now; drop the plaintext copy shortly
                   after, not instantly, so a lazy script fetch still succeeds. */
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
                main.post(() -> {
                    setEnabled(true);
                    setStatus("เปิด bridge ไม่สำเร็จ: " + shown);
                });
                            });
        } catch (Throwable t) {
            Log.w(TAG, "register extension threw", t);
            main.post(() -> setStatus("สร้าง bridge ไม่สำเร็จ: " + t.getClass().getSimpleName()));
        }
    }

    private void onReadyToPlay() {
        gate.setVisibility(View.GONE);
        lockdownShown = false;
        heartbeatMisses = 0;
        createSession();
        setStatus("");
    }

    /* ---------------------------------------------------------------- session */

    private void createSession() {
        GeckoSessionSettings ss = new GeckoSessionSettings();
        ss.setUseTrackingProtection(false);
        ss.setSuspendMediaWhenInactive(false);
        ss.setAllowJavascript(true);
        ss.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
        ss.setViewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE);
        ss.setDisplayMode(GeckoSessionSettings.DISPLAY_MODE_FULLSCREEN);

        GeckoSession s = new GeckoSession(ss);
        s.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onFullScreen(GeckoSession sc, boolean fullScreen) { applyImmersive(); }
            /* 162 ContentDelegate has no onTitle(); the panel shows status, not page titles. */
        });
        s.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession sc, LoadRequest req) {
                /* GeckoRuntime 162 hands LoadRequest.uri as a String, not an android.net.Uri. */
                String url = req.uri == null ? "" : String.valueOf(req.uri);
                String host = "";
                try { host = Uri.parse(url).getHost() == null ? "" : Uri.parse(url).getHost(); } catch (Throwable ignored) {}
                if (host != null && (host.equals("shootingpoint.xyz") || host.endsWith(".shootingpoint.xyz"))) {
                    return null;
                }
                if (host != null && (host.endsWith("discord.com") || host.endsWith("discordapp.com"))) {
                    return null;
                }
                return GeckoResult.fromValue(AllowOrDeny.DENY);
            }

            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession cur, String uri) {
                if (uri != null) main.post(() -> { try { if (session != null) session.loadUri(uri); } catch (Throwable ignored) {} });
                return GeckoResult.fromValue(null);
            }
        });
        session = s;
        session.open(runtime);
        geckoView.setSession(session);
        try { session.setActive(true); geckoView.requestFocus(); } catch (Throwable ignored) {}
        if (Prefs.getBool(this, "autoWipeIdentity", true)) SiteData.wipeGameSiteData(runtime, bridge);
        session.loadUri(START_URL);
        active = true;
        startHeartbeat();
        sendGuardPolicy();
        sendCtrl();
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
                /* transient: tolerate two missed intervals before kicking the user out */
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
        sendCtrl();
        fabButtons.forEach(b -> b.setEnabled(false));
        Toast.makeText(this, why == null || why.isEmpty() ? "ยุติ session" : why, Toast.LENGTH_LONG).show();
        try { if (session != null) session.loadUri("about:blank"); } catch (Throwable ignored) {}
        gate.setVisibility(View.VISIBLE);
        setEnabled(true);
        setStatus(why);
    }

    /* ------------------------------------------------------------ bridge traffic */

    private void sendGuardPolicy() {
        try {
            JSONObject m = new JSONObject();
            m.put("type", "guard_policy");
            m.put("file", GuardPolicyClient.activeFile(this));
            m.put("sha256", GuardPolicyClient.activeSha(this));
            m.put("guard_gate", GuardPolicyClient.gate());
            m.put("shield_mode", GuardPolicyClient.shield());
            /* payload vocabulary (applyAcPolicy): ios | android | pc - not the server-side
               platform id (android_macro) which it would silently ignore. */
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
            m.put("unlock", Prefs.getBool(this, "fpsUnlock", true));
            bridge.send(m);
        } catch (Exception ignored) {}
    }

    /** The ASSIST contract the payload expects (ctrl_config). Hold flags + one-shot taps. */
    private void sendCtrl() {
        try {
            JSONObject m = new JSONObject();
            m.put("type", "ctrl_config");
            m.put("enabled", active);
            m.put("active", fireHeld || scopeHeld || nrHeld || trigHeld);
            m.put("fireOn", fireHeld);
            m.put("scopeOn", scopeHeld);
            m.put("noRecoilOn", nrHeld);
            m.put("triggerOn", trigHeld);
            m.put("fireGun", Prefs.getString(this, "fireGun", "primary"));
            m.put("fireGunDelayMs", Prefs.getInt(this, "fireGunDelayMs", 120));
            m.put("nrMs1", Prefs.getInt(this, "nrMs1", 120));
            m.put("nrMs2", Prefs.getInt(this, "nrMs2", 160));
            m.put("nrMs3", Prefs.getInt(this, "nrMs3", 900));
            m.put("block", active ? "" : "license");
            bridge.send(m);
        } catch (Exception ignored) {}
    }

    private void handleBridge(String type, JSONObject o) {
        /* The payload emits: status | frame | aim | ctrl | ac_state
           (report("ac_state", ...) is its own type, not a status code). */
        if ("ac_state".equals(type)) { handleAc(o); return; }
        if ("frame".equals(type) || "aim".equals(type)) {
            /* ESP/AIM channels exist in the pro payload; the ASSIST build never enables them. */
            return;
        }
        if ("status".equals(type)) {
            String code = o.optString("code", "");
            if (code.startsWith("ac_")) { handleAc(o); return; }
            if ("page_ready".equals(code)) {
                /* Fresh document: hand it the expected guard file and the control contract,
                   exactly like the iOS sendCfg() path on page_ready. */
                sendGuardPolicy();
                sendFpsConfig();
                sendCtrl();
            }
            if ("guard_patched".equals(code)) { main.post(() -> setStatus("Shield: Active")); }
            if ("guard_unverified".equals(code) || "guard_pattern_missing".equals(code)) {
                onGuardMismatch(o.optString("file", ""), o.optString("fullSha", ""), code);
            }
            Log.i(TAG, "bridge status " + code);
            return;
        }
        if ("guard".equals(type)) {
            String name = o.optString("msg", "");
            if (GuardPolicyClient.isApproved(name)) {
                /* The page saw the approved guard file. The payload verifies bytes itself
                   through filterResponseData; we only publish the ok state to the UI. */
                main.post(() -> setStatus("Shield: Active " + name));
            } else {
                onGuardMismatch(name, "", "guard_changed");
            }
            return;
        }
        if ("ctrl".equals(type)) {
            /* one-shot releases mirrored from the iOS client */
            if (o.optBoolean("onceDone", false)) fireHeld = false;
            if (o.optBoolean("nrOnceDone", false)) nrHeld = false;
            main.post(this::sendCtrl);
            return;
        }
        if ("ready".equals(type) || "getcfg".equals(type)) {
            sendGuardPolicy();
            sendFpsConfig();
            sendCtrl();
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
            Log.i(TAG, "ac_state " + counters.toString());
        } catch (Exception ignored) {}
    }

    /** PC/iOS parity: on a mismatch refresh the signed policy once, then either tolerate
     *  (gate observe/off) or stop features. Never brick the user for a rename. */
    private void onGuardMismatch(String file, String sha, String code) {
        main.post(() -> setStatus("Shield: กำลังอัปเดต..."));
        boolean ok = GuardPolicyClient.refresh(this);
        if (ok && (file.isEmpty() || GuardPolicyClient.isApproved(file))) {
            sendGuardPolicy();
            return;
        }
        LicenseClient.reportGuard(this, licenseKey, file, sha);
        String gate = GuardPolicyClient.gate();
        if (!"strict".equals(gate)) {
            Log.w(TAG, "guard mismatch " + file + " tolerated in gate " + gate);
            main.post(() -> setStatus("Shield: เตือน " + file));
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

    /* ------------------------------------------------------------- fab buttons */

    private void buildFabButtons() {
        btnFire = makeFab("FIRE");
        btnScope = makeFab("Q-SCOPE");
        btnNr = makeFab("NO RECOIL");
        btnTrig = makeFab("TRIG");
        fabButtons.add(btnFire); fabButtons.add(btnScope); fabButtons.add(btnNr); fabButtons.add(btnTrig);

        bindHold(btnFire, 1);
        bindHold(btnScope, 2);
        bindHold(btnNr, 3);
        bindHold(btnTrig, 4);

        int h = dp(64), w = dp(88), m = dp(10);
        addFab(btnTrig, w, h, Gravity.BOTTOM | Gravity.END, m, m + h + dp(6));
        addFab(btnNr, w, h, Gravity.BOTTOM | Gravity.END, m, m);
        addFab(btnScope, w, h, Gravity.BOTTOM | Gravity.START, m, m);
        addFab(btnFire, w, h, Gravity.BOTTOM | Gravity.START, m, m + h + dp(6));
    }

    private Button makeFab(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.argb(120, 30, 40, 60));
        b.setAlpha(Prefs.getBool(this, "fabVisible", true) ? 1f : 0f);
        return b;
    }

    private void addFab(View v, int w, int h, int gravity, int margin, int bottom) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h, gravity);
        lp.setMarginEnd(margin);
        lp.bottomMargin = bottom;
        root.addView(v, lp);
        v.bringToFront();
    }

    /** Hold = continuous, quick tap (<TAP_MS) = one-shot pulse handled by the payload. */
    private void bindHold(final Button b, final int which) {
        b.setOnTouchListener((v, event) -> {
            if (!active) return false;
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    down(which);
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    up(which);
                    return true;
                default:
                    return false;
            }
        });
    }

    private void down(int which) {
        long now = System.currentTimeMillis();
        if (which == 1) { fireHeld = true; fireDownAt = now; }
        else if (which == 2) { scopeHeld = true; scopeDownAt = now; }
        else if (which == 3) { nrHeld = true; nrDownAt = now; }
        else if (which == 4) { trigHeld = true; trigDownAt = now; }
        sendCtrl();
    }

    private void up(int which) {
        long now = System.currentTimeMillis();
        if (which == 1) {
            if (now - fireDownAt < TAP_MS) { /* one-shot: payload clears onceDone */ }
            fireHeld = false;
        } else if (which == 2) {
            if (now - scopeDownAt < TAP_MS) {
                try {
                    JSONObject m = new JSONObject();
                    m.put("type", "ctrl_config");
                    m.put("enabled", active);
                    m.put("active", true);
                    m.put("scopeOnce", true);
                    m.put("scopeOff", true);
                    bridge.send(m);
                } catch (Exception ignored) {}
            }
            scopeHeld = false;
        } else if (which == 3) {
            if (now - nrDownAt < TAP_MS) {
                try {
                    JSONObject m = new JSONObject();
                    m.put("type", "ctrl_config");
                    m.put("enabled", active);
                    m.put("active", true);
                    m.put("noRecoilOnce", true);
                    m.put("nrMs1", Prefs.getInt(this, "nrMs1", 120));
                    m.put("nrMs2", Prefs.getInt(this, "nrMs2", 160));
                    m.put("nrMs3", Prefs.getInt(this, "nrMs3", 900));
                    bridge.send(m);
                } catch (Exception ignored) {}
            }
            nrHeld = false;
        } else if (which == 4) trigHeld = false;
        sendCtrl();
    }

    /* ------------------------------------------------------------------ panel */

    private void buildPanel() {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Color.argb(235, 12, 16, 24));
        panel.setPadding(dp(14), dp(12), dp(14), dp(12));
        panel.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = dp(8);
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        root.addView(panel, lp);

        panelInfo = new TextView(this);
        panelInfo.setTextColor(Color.rgb(190, 205, 230));
        panelInfo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        panel.addView(panelInfo);

        panel.addView(makeToggleRow("FIRE สลับปืน", "fireSwap", true));
        panel.addView(makeSeekRow("NO RECOIL ms1", "nrMs1", 1, 500, 120));
        panel.addView(makeSeekRow("NO RECOIL ms2", "nrMs2", 1, 500, 160));
        panel.addView(makeSeekRow("NO RECOIL ms3", "nrMs3", 1, 2000, 900));
        panel.addView(makeToggleRow("FPS unlock", "fpsUnlock", true));

        Button close = new Button(this);
        close.setText("ปิด");
        close.setOnClickListener(v -> togglePanel(false));
        panel.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        Button gear = new Button(this);
        gear.setText("⚙");
        gear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        gear.setTextColor(Color.WHITE);
        gear.setBackgroundColor(Color.argb(120, 40, 46, 70));
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP | Gravity.END);
        glp.topMargin = dp(8);
        glp.setMarginEnd(dp(8));
        root.addView(gear, glp);
        gear.setOnClickListener(v -> togglePanel(!panelVisible));
    }

    private View makeToggleRow(final String label, final String key, final boolean def) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setText(label + ": " + (Prefs.getBool(this, key, def) ? "เปิด" : "ปิด"));
        b.setOnClickListener(v -> {
            boolean nv = !Prefs.getBool(this, key, def);
            Prefs.setBool(this, key, nv);
            b.setText(label + ": " + (nv ? "เปิด" : "ปิด"));
            if ("fpsUnlock".equals(key)) sendFpsConfig();
            if ("fireSwap".equals(key)) sendCtrl();
        });
        return b;
    }

    private View makeSeekRow(String label, final String key, int min, int max, int def) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView tv = new TextView(this);
        tv.setTextColor(Color.rgb(180, 195, 220));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        int cur = Prefs.getInt(this, key, def);
        tv.setText(label + " " + cur + "ms");
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(cur - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                int v = min + p;
                tv.setText(label + " " + v + "ms");
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                Prefs.setInt(MainActivity.this, key, min + s.getProgress());
                sendCtrl();
            }
        });
        LinearLayout.LayoutParams t = new LinearLayout.LayoutParams(dp(150), ViewGroup.LayoutParams.WRAP_CONTENT);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(tv, t);
        row.addView(sb, p);
        return row;
    }

    private void togglePanel(boolean show) {
        panelVisible = show;
        panel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            panelInfo.setText("PB Assist " + BuildConfig.VERSION_NAME + "\n"
                    + "แผน " + planText + "  หมดอายุ " + expiresText + "\n"
                    + "guard " + GuardPolicyClient.activeFile(this) + "  gate " + GuardPolicyClient.gate() + "\n"
                    + "shield " + GuardPolicyClient.shield() + "  bridge " + (bridge.isConnected() ? "connected" : "wait") + "\n"
                    + "hwid " + shortHwid());
        }
    }

    private String shortHwid() {
        String h = LicenseClient.hwid(this);
        return h.length() > 10 ? h.substring(0, 10) : h;
    }

    /* ---------------------------------------------------------------- chrome */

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
        if (hasFocus) applyImmersive();
    }

    @Override protected void onResume() {
        super.onResume();
        applyImmersive();
        try { if (session != null) session.setActive(true); } catch (Throwable ignored) {}
        if (active) { sendGuardPolicy(); sendCtrl(); }
    }

    @Override protected void onPause() {
        try { if (session != null) session.setActive(false); } catch (Throwable ignored) {}
        fireHeld = scopeHeld = nrHeld = trigHeld = false;
        sendCtrl();
        super.onPause();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (panelVisible && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                togglePanel(false);
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) finish();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override protected void onDestroy() {
        active = false;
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

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }
}
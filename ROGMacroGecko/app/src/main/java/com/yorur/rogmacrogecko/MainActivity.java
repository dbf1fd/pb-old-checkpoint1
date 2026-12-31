package com.yorur.rogmacrogecko;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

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

/**
 * All-in-One ShootingPoint Browser (Mozilla GeckoView) + 100% Full ROGMacroOverlay TriggerOverlayManager Studio.
 * - Zero desktop/launcher screen: boots straight into License Gate -> ShootingPoint + Floating Wolf Studio HUD.
 * - Zero special Android permissions (no Overlay, no Accessibility, no Wireless Debugging).
 * - Zero X-Requested-With / Zero '; wv)' / Zero JS injection.
 */
public class MainActivity extends Activity {

    private static final String GAME_URL = "https://shootingpoint.xyz";
    private static final int COL_VIOLET = 0xFFA855F7;
    private static final int COL_MAGENTA = 0xFFEC4899;

    private static GeckoRuntime sharedRuntime;
    private GeckoView geckoView;
    private GeckoSession geckoSession;
    private GeckoMacroRunner macroRunner;
    private AiAimbotEngine aiAimbot;
    private TriggerOverlayManager overlayManager;

    private FrameLayout rootFrame;
    private CrosshairOverlayView crosshairView;
    private FrameLayout licenseOverlay;

    private EditText etLicenseKey;
    private TextView tvLicenseStatus;
    private Button btnLicenseSubmit;

    private final java.util.function.Consumer<String> lostListener = msg -> runOnUiThread(() -> {
        if (macroRunner != null) macroRunner.stopAll();
        if (overlayManager != null) overlayManager.hideAll();
        if (licenseOverlay != null) {
            licenseOverlay.setVisibility(View.VISIBLE);
            if (tvLicenseStatus != null) {
                tvLicenseStatus.setText(msg == null || msg.isEmpty() ? "คีย์ถูกยกเลิกหรือหมดอายุ" : msg);
                tvLicenseStatus.setTextColor(0xFFF87171);
            }
        }
    });

    private void installUaBridgeThenLoad() {
        try {
            if (sharedRuntime == null) { loadGame(); return; }
            final WebExtensionController wec = sharedRuntime.getWebExtensionController();
            if (wec == null) { loadGame(); return; }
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
            if (res == null) { loadGame(); return; }
            res.accept(we -> runOnUiThread(this::loadGame), err -> runOnUiThread(this::loadGame));
        } catch (Throwable t) {
            loadGame();
        }
    }

    private void loadGame() {
        try { if (geckoSession != null) geckoSession.loadUri(GAME_URL); } catch (Throwable ignored) {}
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUi();

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(0xFF07050D);
        rootFrame.setMotionEventSplittingEnabled(true);

        geckoView = new GeckoView(this);
        geckoView.coverUntilFirstPaint(0xFF07050D);
        rootFrame.addView(geckoView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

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
                if (isEmulatorOrX86()) {
                    yaml.append("  gfx.webrender.software: true\n");
                    yaml.append("  gfx.webrender.software.dmabuf-fallback: true\n");
                }
                java.io.File cfg = new java.io.File(getFilesDir(), "geckoview-runtime-prefs.yaml");
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(cfg)) {
                    fos.write(yaml.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                builder.configFilePath(cfg.getAbsolutePath());
            } catch (Throwable ignored) {}
            sharedRuntime = GeckoRuntime.create(getApplicationContext(), builder.build());
        }
        GeckoSessionSettings ss = new GeckoSessionSettings.Builder()
                .allowJavascript(true)
                .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
                .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                .displayMode(GeckoSessionSettings.DISPLAY_MODE_MINIMAL_UI)
                .build();
        geckoSession = new GeckoSession(ss);
        geckoSession.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override
            public void onFullScreen(GeckoSession session, boolean fullScreen) {
                hideSystemUi();
            }
        });
        installPromptDelegate(geckoSession);
        installPermissionDelegate(geckoSession);
        geckoSession.open(sharedRuntime);
        geckoView.setSession(geckoSession);
        installUaBridgeThenLoad();
        applyMaxRefreshRate();

        crosshairView = new CrosshairOverlayView(this);
        rootFrame.addView(crosshairView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        licenseOverlay = buildLicenseOverlay();
        licenseOverlay.setVisibility(PayloadRuntime.isReady() ? View.GONE : View.VISIBLE);
        rootFrame.addView(licenseOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        macroRunner = new GeckoMacroRunner(geckoView);
        // Add overlay buttons directly to rootFrame (below licenseOverlay) instead of a fullscreen
        // wrapper FrameLayout; otherwise Android ViewGroup assigns subsequent multi-touch pointers
        // anywhere on screen to the fullscreen wrapper instead of splitting them to geckoView!
        FrameOverlayHost frameHost = new FrameOverlayHost(rootFrame, licenseOverlay);
        MacroAccessibilityService serviceShim = new MacroAccessibilityService(this, frameHost, rootFrame);
        serviceShim.setHostCallbacks(
                () -> { if (crosshairView != null) crosshairView.reloadFromStore(); },
                () -> {
                    if (sharedRuntime != null) {
                        sharedRuntime.getStorageController().clearData(StorageController.ClearFlags.ALL);
                    }
                    if (geckoSession != null) geckoSession.loadUri(GAME_URL);
                    Toast.makeText(this, "ล้างแคชและคุกกี้เบราว์เซอร์สะอาดแล้ว", Toast.LENGTH_SHORT).show();
                }
        );
        GestureMacroExecutor execShim = new GestureMacroExecutor(macroRunner);
        TouchBridgeClient bridgeShim = new TouchBridgeClient(macroRunner, geckoView);
        aiAimbot = new AiAimbotEngine(this, macroRunner, geckoView);
        macroRunner.setGameFireListener(aiAimbot::setGameFireHeld);
        AiFovOverlayView aiFovView = new AiFovOverlayView(this);
        rootFrame.addView(aiFovView, rootFrame.indexOfChild(licenseOverlay),
                new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        aiAimbot.setOverlayListener(aiFovView::updateState);
        overlayManager = new TriggerOverlayManager(serviceShim, execShim, bridgeShim);
        overlayManager.setAiAimbot(aiAimbot);
        aiAimbot.start();

        setContentView(rootFrame);
        LicenseGate.addLostListener(lostListener);
        if (PayloadRuntime.isReady()) {
            rootFrame.post(() -> {
                overlayManager.reloadFromStore();
                overlayManager.show();
            });
        }
    }

    @Override
    protected void onDestroy() {
        LicenseGate.removeLostListener(lostListener);
        if (aiAimbot != null) aiAimbot.stop();
        if (overlayManager != null) overlayManager.hideAll();
        if (macroRunner != null) macroRunner.stopAll();
        if (geckoSession != null) geckoSession.close();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUi();
            applyMaxRefreshRate();
        }
    }

    /** Native Android high-refresh-rate request (120Hz/144Hz/165Hz) — zero JS injection. */
    private void applyMaxRefreshRate() {
        try {
            Display d = (Build.VERSION.SDK_INT >= 30)
                    ? getDisplay()
                    : getWindowManager().getDefaultDisplay();
            if (d == null) return;
            Display.Mode current = d.getMode();
            Display.Mode[] modes = d.getSupportedModes();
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
            Display.Mode best = (bestSame != null) ? bestSame : bestAny;
            float bestRate = (bestSame != null) ? bestSameRate : bestAnyRate;
            if (best == null || bestRate <= 0f) return;
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            if (lp.preferredDisplayModeId != best.getModeId() || lp.preferredRefreshRate != bestRate) {
                lp.preferredDisplayModeId = best.getModeId();
                lp.preferredRefreshRate = bestRate;
                getWindow().setAttributes(lp);
            }
            if (geckoView != null && Build.VERSION.SDK_INT >= 35) {
                try { geckoView.setRequestedFrameRate(bestRate); } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private void installPermissionDelegate(GeckoSession s) {
        if (s == null) return;
        s.setPermissionDelegate(new GeckoSession.PermissionDelegate() {
            @Override
            public GeckoResult<Integer> onContentPermissionRequest(GeckoSession session, ContentPermission perm) {
                if (perm == null) return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
                if (perm.permission == PERMISSION_AUTOPLAY_AUDIBLE
                        || perm.permission == PERMISSION_AUTOPLAY_INAUDIBLE
                        || perm.permission == PERMISSION_PERSISTENT_STORAGE) {
                    return GeckoResult.fromValue(ContentPermission.VALUE_ALLOW);
                }
                return GeckoResult.fromValue(ContentPermission.VALUE_PROMPT);
            }
        });
    }

    private void installPromptDelegate(GeckoSession s) {
        if (s == null) return;
        s.setPromptDelegate(new GeckoSession.PromptDelegate() {
            @Override
            public GeckoResult<PromptResponse> onChoicePrompt(GeckoSession session, ChoicePrompt prompt) {
                return showChoicePrompt(prompt);
            }

            @Override
            public GeckoResult<PromptResponse> onAlertPrompt(GeckoSession session, AlertPrompt prompt) {
                final GeckoResult<PromptResponse> res = new GeckoResult<>();
                try {
                    AlertDialog dlg = new AlertDialog.Builder(MainActivity.this)
                            .setTitle(prompt.title != null ? prompt.title : "")
                            .setMessage(prompt.message != null ? prompt.message : "")
                            .setPositiveButton("OK", (d, w) -> res.complete(prompt.dismiss()))
                            .setOnCancelListener(d -> { if (!prompt.isComplete()) res.complete(prompt.dismiss()); })
                            .create();
                    dlg.show();
                } catch (Throwable ignored) {
                    if (!prompt.isComplete()) res.complete(prompt.dismiss());
                }
                return res;
            }

            @Override
            public GeckoResult<PromptResponse> onButtonPrompt(GeckoSession session, ButtonPrompt prompt) {
                final GeckoResult<PromptResponse> res = new GeckoResult<>();
                try {
                    AlertDialog dlg = new AlertDialog.Builder(MainActivity.this)
                            .setTitle(prompt.title != null ? prompt.title : "")
                            .setMessage(prompt.message != null ? prompt.message : "")
                            .setPositiveButton("OK", (d, w) -> res.complete(prompt.confirm(ButtonPrompt.Type.POSITIVE)))
                            .setNegativeButton("Cancel", (d, w) -> res.complete(prompt.confirm(ButtonPrompt.Type.NEGATIVE)))
                            .setOnCancelListener(d -> { if (!prompt.isComplete()) res.complete(prompt.dismiss()); })
                            .create();
                    dlg.show();
                } catch (Throwable ignored) {
                    if (!prompt.isComplete()) res.complete(prompt.dismiss());
                }
                return res;
            }

            @Override
            public GeckoResult<PromptResponse> onTextPrompt(GeckoSession session, TextPrompt prompt) {
                final GeckoResult<PromptResponse> res = new GeckoResult<>();
                try {
                    final EditText input = new EditText(MainActivity.this);
                    if (prompt.defaultValue != null) input.setText(prompt.defaultValue);
                    AlertDialog dlg = new AlertDialog.Builder(MainActivity.this)
                            .setTitle(prompt.title != null ? prompt.title : "")
                            .setMessage(prompt.message != null ? prompt.message : "")
                            .setView(input)
                            .setPositiveButton("OK", (d, w) -> res.complete(prompt.confirm(input.getText().toString())))
                            .setNegativeButton("Cancel", (d, w) -> res.complete(prompt.dismiss()))
                            .setOnCancelListener(d -> { if (!prompt.isComplete()) res.complete(prompt.dismiss()); })
                            .create();
                    dlg.show();
                } catch (Throwable ignored) {
                    if (!prompt.isComplete()) res.complete(prompt.dismiss());
                }
                return res;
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
            try {
                if (!prompt.isComplete()) result.complete(prompt.dismiss());
            } catch (Throwable ignored) {}
        }
        return result;
    }

    private static boolean isEmulatorOrX86() {
        try {
            for (String abi : android.os.Build.SUPPORTED_ABIS) {
                if (abi != null && abi.toLowerCase(java.util.Locale.ROOT).contains("x86")) return true;
            }
            String fp = (android.os.Build.FINGERPRINT + " " + android.os.Build.MODEL + " " + android.os.Build.PRODUCT)
                    .toLowerCase(java.util.Locale.ROOT);
            return fp.contains("bluestacks") || fp.contains("emulator") || fp.contains("generic") || fp.contains("sdk_gphone");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private GradientDrawable cardBg(int fill, int stroke, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radiusDp));
        d.setColor(fill);
        d.setStroke(dp(1), stroke);
        return d;
    }

    private Button actionBtn(String text, int fill, int stroke) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setPadding(dp(12), 0, dp(12), 0);
        b.setBackground(cardBg(fill, stroke, 10));
        return b;
    }

    private FrameLayout buildLicenseOverlay() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xF5090612);
        root.setClickable(true);
        root.setFocusable(true);

        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        LinearLayout centerWrap = new LinearLayout(this);
        centerWrap.setOrientation(LinearLayout.VERTICAL);
        centerWrap.setGravity(Gravity.CENTER);
        centerWrap.setPadding(dp(20), dp(16), dp(20), dp(16));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(20), dp(18), dp(20), dp(16));
        card.setBackground(cardBg(0xFF130F22, 0xFF3B2D66, 20));

        ImageView ico = new ImageView(this);
        ico.setImageResource(R.mipmap.ic_launcher);
        ico.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ico.setClipToOutline(true);
        GradientDrawable icoBg = new GradientDrawable();
        icoBg.setCornerRadius(dp(14));
        icoBg.setStroke(dp(2), COL_VIOLET);
        ico.setBackground(icoBg);
        card.addView(ico, new LinearLayout.LayoutParams(dp(58), dp(58)));

        TextView tvTitle = new TextView(this);
        tvTitle.setText("YORUR5R5XHIGHTBLACK");
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(8);
        card.addView(tvTitle, titleLp);

        TextView tvBadge = new TextView(this);
        tvBadge.setText("● ShootingPoint · GeckoView All-in-One");
        tvBadge.setTextColor(0xFF4ADE80);
        tvBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tvBadge.setTypeface(Typeface.DEFAULT_BOLD);
        tvBadge.setPadding(dp(12), dp(4), dp(12), dp(4));
        tvBadge.setBackground(cardBg(0x2216A34A, 0xFF166534, 99));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeLp.topMargin = dp(6);
        card.addView(tvBadge, badgeLp);

        tvLicenseStatus = new TextView(this);
        tvLicenseStatus.setText("กรุณากรอกไลเซนส์คีย์เพื่อเข้าเล่น");
        tvLicenseStatus.setTextColor(0xFFA78BFA);
        tvLicenseStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvLicenseStatus.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = dp(8);
        card.addView(tvLicenseStatus, stLp);

        etLicenseKey = new EditText(this);
        etLicenseKey.setHint("YORU-XXXX-XXXX-XXXX");
        etLicenseKey.setHintTextColor(0xFF645B82);
        etLicenseKey.setTextColor(Color.WHITE);
        etLicenseKey.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        etLicenseKey.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        etLicenseKey.setGravity(Gravity.CENTER);
        etLicenseKey.setSingleLine(true);
        etLicenseKey.setPadding(dp(14), dp(10), dp(14), dp(10));
        etLicenseKey.setBackground(cardBg(0xFF0A0714, 0xFF332859, 12));
        String saved = LicenseGate.savedKey(this);
        if (!saved.isEmpty()) etLicenseKey.setText(saved);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        etLp.topMargin = dp(8);
        card.addView(etLicenseKey, etLp);

        btnLicenseSubmit = new Button(this);
        btnLicenseSubmit.setText("เข้าสู่ระบบ");
        btnLicenseSubmit.setTextColor(Color.WHITE);
        btnLicenseSubmit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btnLicenseSubmit.setTypeface(Typeface.DEFAULT_BOLD);
        btnLicenseSubmit.setAllCaps(false);
        GradientDrawable subBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{COL_VIOLET, COL_MAGENTA});
        subBg.setCornerRadius(dp(12));
        btnLicenseSubmit.setBackground(subBg);
        btnLicenseSubmit.setOnClickListener(v -> submitLicenseKey());
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        subLp.topMargin = dp(8);
        card.addView(btnLicenseSubmit, subLp);

        LinearLayout utilRow = new LinearLayout(this);
        utilRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams utilLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        utilLp.topMargin = dp(8);

        Button btnPaste = actionBtn("วางคีย์", 0xFF1D1830, 0xFF332A54);
        btnPaste.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence txt = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (txt != null) etLicenseKey.setText(txt.toString().trim());
            }
        });
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        pLp.rightMargin = dp(6);
        utilRow.addView(btnPaste, pLp);

        Button btnClear = actionBtn("ล้างแคช", 0xFF1D1830, 0xFF332A54);
        btnClear.setOnClickListener(v -> {
            LicenseGate.clear(this);
            etLicenseKey.setText("");
            tvLicenseStatus.setText("ล้างแคชคีย์เรียบร้อย");
        });
        utilRow.addView(btnClear, new LinearLayout.LayoutParams(0, dp(36), 1f));
        card.addView(utilRow, utilLp);

        Button btnDiscord = actionBtn("Discord Support", 0xFF1E2547, 0xFF3B4B8C);
        btnDiscord.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.gg/yorur5r5"))); }
            catch (Exception ignored) {}
        });
        LinearLayout.LayoutParams dcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(36));
        dcLp.topMargin = dp(8);
        card.addView(btnDiscord, dcLp);

        int cardW = Math.min(dp(340), getResources().getDisplayMetrics().widthPixels - dp(32));
        centerWrap.addView(card, new LinearLayout.LayoutParams(cardW, LinearLayout.LayoutParams.WRAP_CONTENT));
        scroller.addView(centerWrap);
        root.addView(scroller, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return root;
    }

    private void submitLicenseKey() {
        String key = etLicenseKey == null ? "" : etLicenseKey.getText().toString().trim();
        if (key.isEmpty()) {
            tvLicenseStatus.setText("กรุณากรอกคีย์ก่อนเข้าสู่ระบบ");
            tvLicenseStatus.setTextColor(0xFFF87171);
            return;
        }
        btnLicenseSubmit.setEnabled(false);
        btnLicenseSubmit.setText("กำลังตรวจสอบ...");
        tvLicenseStatus.setText("กำลังเชื่อมต่อเซิร์ฟเวอร์และโหลด Payload...");
        tvLicenseStatus.setTextColor(0xFFA78BFA);

        LicenseGate.activate(this, key, res -> {
            btnLicenseSubmit.setEnabled(true);
            btnLicenseSubmit.setText("เข้าสู่ระบบ");
            if (res.ok) {
                licenseOverlay.setVisibility(View.GONE);
                rootFrame.post(() -> {
                    overlayManager.reloadFromStore();
                    overlayManager.show();
                });
                Toast.makeText(this, "เข้าสู่ระบบสำเร็จ (ROG Studio Ready)", Toast.LENGTH_SHORT).show();
            } else {
                tvLicenseStatus.setText(res.message.isEmpty() ? "คีย์ไม่ถูกต้อง" : res.message);
                tvLicenseStatus.setTextColor(0xFFF87171);
            }
        });
    }
}

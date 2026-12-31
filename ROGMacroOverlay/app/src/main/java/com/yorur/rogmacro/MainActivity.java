package com.yorur.rogmacro;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * YORUR5R5XHIGHTBLACK · ROG Trigger & Macro Command Center (16:9 Bento Dashboard):
 * - Uses bg_launcher_hero.webp + ic_launcher_bubble.png + btn_trigger_idle.png + custom line icons.
 * - Left Profile Sidebar (multi-button ON/OFF toggles, Copy, Rename, Export/Import code & .json, Reset).
 * - Right Bento Workspace: Active Profile Hero + Trigger Controls + Embedded Logitech G HUB Timeline.
 */
public class MainActivity extends Activity {
    private static final int REQ_EXPORT_FILE = 4101;
    private static final int REQ_IMPORT_FILE = 4102;

    private static final int COL_PANEL = 0xD90E0C1A;
    private static final int COL_SURFACE = 0xFF151226;
    private static final int COL_BORDER = 0xFF2D254A;
    private static final int COL_VIOLET = 0xFFA855F7;
    private static final int COL_MAGENTA = 0xFFEC4899;

    private static final int[] BUTTON_COLORS = new int[]{
            0xFFA855F7, 0xFFFF234D, 0xFF00D8FF, 0xFFF59E0B, 0xFF22C55E
    };

    private TextView pillOverlay;
    private TextView pillAcc;
    private TextView pillBridge;
    private TextView tvSideCount;
    private Button btnLaunch;
    private LinearLayout sideProfileList;
    private LinearLayout rightBentoHost;
    private MacroTimelineView mainTimeline;
    private FrameLayout licenseOverlay;
    private EditText etLicenseKey;
    private TextView tvLicenseStatus;
    private Button btnLicenseSubmit;
    private final java.util.function.Consumer<String> licenseLostListener = msg -> runOnUiThread(() -> {
        if (licenseOverlay != null) {
            licenseOverlay.setVisibility(View.VISIBLE);
            if (tvLicenseStatus != null) {
                tvLicenseStatus.setText(msg == null || msg.isEmpty() ? "คีย์ถูกยกเลิกหรือหมดอายุ" : msg);
                tvLicenseStatus.setTextColor(0xFFF87171);
            }
        }
        MacroAccessibilityService svc = MacroAccessibilityService.getInstance();
        if (svc != null) svc.refreshOverlayVisibility();
    });

    private List<TriggerProfile> profiles = new ArrayList<>();
    private String pendingExportFileContent;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        profiles = MacroStore.loadProfiles(this);
        buildUi();
        LicenseGate.addLostListener(licenseLostListener);
    }

    @Override
    protected void onDestroy() {
        LicenseGate.removeLostListener(licenseLostListener);
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        profiles = MacroStore.loadProfiles(this);
        MacroAccessibilityService.setBridgeUiWatcher(this::refreshStatus);
        refreshStatus();
        renderDashboard();
    }

    @Override
    protected void onPause() {
        super.onPause();
        MacroAccessibilityService.setBridgeUiWatcher(null);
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

    private void buildUi() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean isWide = dm.widthPixels >= dp(760);

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(0xFF07060C);

        // Full-bleed custom launcher hero artwork
        ImageView heroBg = new ImageView(this);
        heroBg.setImageResource(R.drawable.bg_launcher_hero);
        heroBg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(heroBg, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);

        // Top Violet-Magenta Neon Energy Strip
        View energyLine = new View(this);
        GradientDrawable eGrad = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{COL_VIOLET, COL_MAGENTA, 0xFF38BDF8, 0x00000000});
        energyLine.setBackground(eGrad);
        shell.addView(energyLine, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(3)));

        // Top Command Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(16), dp(10), dp(16), dp(10));
        topBar.setBackgroundColor(0xCC0A0814);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher_bubble);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setClipToOutline(true);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setCornerRadius(dp(10));
        logoBg.setStroke(dp(1), COL_VIOLET);
        logo.setBackground(logoBg);
        topBar.addView(logo, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout brandCol = new LinearLayout(this);
        brandCol.setOrientation(LinearLayout.VERTICAL);
        brandCol.setPadding(dp(10), 0, dp(12), 0);

        TextView tvBrand = new TextView(this);
        tvBrand.setText("YORUR5R5XHIGHTBLACK");
        tvBrand.setTextColor(Color.WHITE);
        tvBrand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        tvBrand.setTypeface(Typeface.DEFAULT_BOLD);
        brandCol.addView(tvBrand);

        TextView tvSub = new TextView(this);
        tvSub.setText("ROG TRIGGER & MACRO · MULTI-TOUCH ENGINE");
        tvSub.setTextColor(0xFFA78BFA);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        brandCol.addView(tvSub);
        topBar.addView(brandCol);

        // Live Status Pills (clicking offline pills opens settings directly)
        pillOverlay = statusPill("Overlay");
        pillOverlay.setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        pillAcc = statusPill("Accessibility");
        pillAcc.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        pillBridge = statusPill("Multi-Touch");
        pillBridge.setOnClickListener(v -> showMultiTouchBridgeDialog());

        if (isWide) {
            LinearLayout pillsWrap = new LinearLayout(this);
            pillsWrap.setOrientation(LinearLayout.HORIZONTAL);
            pillsWrap.setGravity(Gravity.CENTER_VERTICAL);
            addHorizGap(pillsWrap, pillOverlay, 6);
            addHorizGap(pillsWrap, pillAcc, 6);
            addHorizGap(pillsWrap, pillBridge, 0);
            topBar.addView(pillsWrap, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        } else {
            topBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        }

        // Top-right Action CTAs
        Button btnLang = actionBtn(langLabel(), COL_SURFACE, 0xFF8B5CF6);
        btnLang.setOnClickListener(v -> {
            String cur = MacroStore.getLang(this);
            String next = "th".equals(cur) ? "en" : ("en".equals(cur) ? "id" : "th");
            MacroStore.setLang(this, next);
            btnLang.setText(langLabel());
            updateLaunchButtonLabel();
            renderDashboard();
            refreshStatus();
        });
        LinearLayout.LayoutParams bLangLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        bLangLp.rightMargin = dp(6);
        topBar.addView(btnLang, bLangLp);

        Button btnToggle = actionBtn(tr("เปิด/ซ่อนปุ่ม", "Show/Hide", "Tampil/Sembunyi"), COL_SURFACE, COL_BORDER);
        btnToggle.setOnClickListener(v -> toggleOverlay());
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        b1Lp.rightMargin = dp(6);
        topBar.addView(btnToggle, b1Lp);

        Button btnMove = actionBtn(tr("✥ ย้ายปุ่ม", "✥ Move", "✥ Geser"), COL_SURFACE, 0xFFF59E0B);
        btnMove.setOnClickListener(v -> enterMoveMode());
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        b2Lp.rightMargin = dp(6);
        topBar.addView(btnMove, b2Lp);

        Button btnPickApp = actionBtn(tr("เลือกเกม/แอป", "Select App", "Pilih Game"), COL_SURFACE, 0xFF38BDF8);
        btnPickApp.setOnClickListener(v -> showAppPickerDialog());
        LinearLayout.LayoutParams bPickLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
        bPickLp.rightMargin = dp(6);
        topBar.addView(btnPickApp, bPickLp);

        btnLaunch = new Button(this);
        updateLaunchButtonLabel();
        btnLaunch.setTextColor(Color.WHITE);
        btnLaunch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btnLaunch.setTypeface(Typeface.DEFAULT_BOLD);
        btnLaunch.setAllCaps(false);
        btnLaunch.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable launchBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{COL_VIOLET, COL_MAGENTA});
        launchBg.setCornerRadius(dp(9));
        btnLaunch.setBackground(launchBg);
        btnLaunch.setOnClickListener(v -> launchTargetApp());
        topBar.addView(btnLaunch, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)));

        shell.addView(topBar);

        View topDiv = new View(this);
        topDiv.setBackgroundColor(COL_BORDER);
        shell.addView(topDiv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        if (!isWide) {
            LinearLayout statusRow = new LinearLayout(this);
            statusRow.setOrientation(LinearLayout.HORIZONTAL);
            statusRow.setPadding(dp(12), dp(8), dp(12), dp(4));
            addHorizGap(statusRow, pillOverlay, 6);
            addHorizGap(statusRow, pillAcc, 6);
            addHorizGap(statusRow, pillBridge, 0);
            shell.addView(statusRow);
        }

        // Main Workspace: 2-Column on Wide/Landscape, Vertical Scroll on Narrow Portrait
        LinearLayout workspace = new LinearLayout(this);
        workspace.setOrientation(isWide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        // Left Sidebar (Profile Library + Copy / Rename / Export / Import / Reset)
        LinearLayout sidebar = new LinearLayout(this);
        sidebar.setOrientation(LinearLayout.VERTICAL);
        sidebar.setPadding(dp(12), dp(12), dp(12), dp(10));
        sidebar.setBackgroundColor(0xC8090714);

        LinearLayout sideHead = new LinearLayout(this);
        sideHead.setOrientation(LinearLayout.HORIZONTAL);
        sideHead.setGravity(Gravity.CENTER_VERTICAL);

        tvSideCount = new TextView(this);
        tvSideCount.setText("PROFILES");
        tvSideCount.setTextColor(0xFFC4B5FD);
        tvSideCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tvSideCount.setTypeface(Typeface.DEFAULT_BOLD);
        sideHead.addView(tvSideCount, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button btnNew = actionBtn("+ สร้างใหม่", 0x33A855F7, COL_VIOLET);
        btnNew.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        btnNew.setOnClickListener(v -> createProfileDialog(MacroStore.getActiveProfile(this, profiles)));
        sideHead.addView(btnNew, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(28)));
        sidebar.addView(sideHead);

        ScrollView sideScroll = new ScrollView(this);
        sideScroll.setVerticalScrollBarEnabled(false);
        sideProfileList = new LinearLayout(this);
        sideProfileList.setOrientation(LinearLayout.VERTICAL);
        sideScroll.addView(sideProfileList);
        LinearLayout.LayoutParams ssLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, isWide ? 0 : dp(150), isWide ? 1f : 0f);
        ssLp.topMargin = dp(8);
        ssLp.bottomMargin = dp(8);
        sidebar.addView(sideScroll, ssLp);

        // 2x2 IO Action Grid
        LinearLayout ioRow1 = new LinearLayout(this);
        ioRow1.setOrientation(LinearLayout.HORIZONTAL);
        Button bCopy = actionBtn("❐ คัดลอก", COL_SURFACE, 0xFF3B82F6);
        bCopy.setOnClickListener(v -> duplicateActiveProfile());
        Button bRen = actionBtn("✎ เปลี่ยนชื่อ", COL_SURFACE, COL_BORDER);
        bRen.setOnClickListener(v -> renameProfileDialog(MacroStore.getActiveProfile(this, profiles)));
        addTwoEqual(ioRow1, bCopy, bRen, dp(34));
        sidebar.addView(ioRow1);

        LinearLayout ioRow2 = new LinearLayout(this);
        ioRow2.setOrientation(LinearLayout.HORIZONTAL);
        Button bExp = actionBtn("↗ ส่งออก", COL_SURFACE, 0xFF0284C7);
        bExp.setOnClickListener(v -> openExportDialog());
        Button bImp = actionBtn("↙ นำเข้า", COL_SURFACE, 0xFF10B981);
        bImp.setOnClickListener(v -> openImportDialog());
        addTwoEqual(ioRow2, bExp, bImp, dp(34));
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = dp(6);
        sidebar.addView(ioRow2, r2Lp);

        TextView btnReset = new TextView(this);
        btnReset.setText("↺ คืนค่าเริ่มต้นโปรไฟล์");
        btnReset.setTextColor(0xFF9890B3);
        btnReset.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        btnReset.setGravity(Gravity.CENTER);
        btnReset.setPadding(0, dp(8), 0, dp(2));
        btnReset.setOnClickListener(v -> resetDefaultsDialog(MacroStore.getActiveProfile(this, profiles)));
        sidebar.addView(btnReset);

        if (isWide) {
            workspace.addView(sidebar, new LinearLayout.LayoutParams(dp(248), LinearLayout.LayoutParams.MATCH_PARENT));
            View vDiv = new View(this);
            vDiv.setBackgroundColor(COL_BORDER);
            workspace.addView(vDiv, new LinearLayout.LayoutParams(dp(1), LinearLayout.LayoutParams.MATCH_PARENT));
        } else {
            workspace.addView(sidebar, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        // Right Bento Dashboard
        ScrollView rightScroll = new ScrollView(this);
        rightScroll.setVerticalScrollBarEnabled(false);
        rightBentoHost = new LinearLayout(this);
        rightBentoHost.setOrientation(LinearLayout.VERTICAL);
        rightBentoHost.setPadding(dp(14), dp(12), dp(14), dp(14));
        rightScroll.addView(rightBentoHost);

        if (isWide) {
            workspace.addView(rightScroll, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
            shell.addView(workspace, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            workspace.addView(rightScroll, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            ScrollView fullScroll = new ScrollView(this);
            fullScroll.addView(workspace);
            shell.addView(fullScroll, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        frame.addView(shell, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        licenseOverlay = buildLicenseOverlay();
        licenseOverlay.setVisibility(PayloadRuntime.isReady() ? View.GONE : View.VISIBLE);
        frame.addView(licenseOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(frame);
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
        centerWrap.setPadding(dp(20), dp(20), dp(20), dp(20));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(20), dp(20), dp(20), dp(18));
        card.setBackground(cardBg(0xFF130F22, 0xFF3B2D66, 20));

        ImageView ico = new ImageView(this);
        ico.setImageResource(R.drawable.ic_launcher_bubble);
        ico.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ico.setClipToOutline(true);
        GradientDrawable icoBg = new GradientDrawable();
        icoBg.setCornerRadius(dp(14));
        icoBg.setStroke(dp(2), COL_VIOLET);
        ico.setBackground(icoBg);
        card.addView(ico, new LinearLayout.LayoutParams(dp(64), dp(64)));

        TextView tvTitle = new TextView(this);
        tvTitle.setText("YORUR5R5XHIGHTBLACK");
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(10);
        card.addView(tvTitle, titleLp);

        TextView tvBadge = new TextView(this);
        tvBadge.setText("● ShootingPoint · APK-MACRO_EXTERNAL");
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
        tvLicenseStatus.setText("กรุณากรอกไลเซนส์คีย์เพื่อเข้าใช้งาน");
        tvLicenseStatus.setTextColor(0xFFA78BFA);
        tvLicenseStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvLicenseStatus.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = dp(10);
        card.addView(tvLicenseStatus, stLp);

        etLicenseKey = new EditText(this);
        etLicenseKey.setHint("YORU-XXXX-XXXX-XXXX");
        etLicenseKey.setHintTextColor(0xFF645B82);
        etLicenseKey.setTextColor(Color.WHITE);
        etLicenseKey.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        etLicenseKey.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        etLicenseKey.setGravity(Gravity.CENTER);
        etLicenseKey.setSingleLine(true);
        etLicenseKey.setPadding(dp(14), dp(11), dp(14), dp(11));
        etLicenseKey.setBackground(cardBg(0xFF0A0714, 0xFF332859, 12));
        String saved = LicenseGate.savedKey(this);
        if (!saved.isEmpty()) etLicenseKey.setText(saved);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        etLp.topMargin = dp(10);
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
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        subLp.topMargin = dp(10);
        card.addView(btnLicenseSubmit, subLp);

        LinearLayout utilRow = new LinearLayout(this);
        utilRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams utilLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        utilLp.topMargin = dp(8);

        Button btnPaste = actionBtn("วางคีย์", 0xFF1D1830, 0xFF332A54);
        btnPaste.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence txt = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (txt != null) {
                    etLicenseKey.setText(txt.toString().trim());
                    tvLicenseStatus.setText("วางคีย์แล้ว กดเข้าสู่ระบบ");
                    tvLicenseStatus.setTextColor(0xFF38BDF8);
                }
            }
        });
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        pLp.rightMargin = dp(6);
        utilRow.addView(btnPaste, pLp);

        Button btnClear = actionBtn("ล้างแคช", 0xFF1D1830, 0xFF332A54);
        btnClear.setOnClickListener(v -> {
            LicenseGate.clear(this);
            etLicenseKey.setText("");
            tvLicenseStatus.setText("ล้างแคชคีย์เรียบร้อย");
            tvLicenseStatus.setTextColor(0xFF94A3B8);
        });
        utilRow.addView(btnClear, new LinearLayout.LayoutParams(0, dp(38), 1f));
        card.addView(utilRow, utilLp);

        Button btnDiscord = actionBtn("Discord Support", 0xFF1E2547, 0xFF3B4B8C);
        btnDiscord.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.gg/yorur5r5")));
            } catch (Exception ignored) {}
        });
        LinearLayout.LayoutParams dcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        dcLp.topMargin = dp(8);
        card.addView(btnDiscord, dcLp);

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(12), dp(8), dp(12), dp(8));
        foot.setBackground(cardBg(0xFF0E0B1A, 0xFF241D3D, 10));
        TextView tvVer = new TextView(this);
        tvVer.setText("● v1.2.0 · ออนไลน์");
        tvVer.setTextColor(0xFF4ADE80);
        tvVer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        foot.addView(tvVer, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvAuto = new TextView(this);
        tvAuto.setText("Auto-Verify 5m");
        tvAuto.setTextColor(0xFF8B84A8);
        tvAuto.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        foot.addView(tvAuto);

        LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        footLp.topMargin = dp(10);
        card.addView(foot, footLp);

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
                profiles = MacroStore.loadProfiles(this);
                renderDashboard();
                if (licenseOverlay != null) licenseOverlay.setVisibility(View.GONE);
                MacroAccessibilityService svc = MacroAccessibilityService.getInstance();
                if (svc != null) svc.reloadConfigAndShow();
                Toast.makeText(this, "เข้าสู่ระบบสำเร็จ (Zero-Payload Ready)", Toast.LENGTH_SHORT).show();
            } else {
                tvLicenseStatus.setText(res.message.isEmpty() ? "คีย์ไม่ถูกต้อง" : res.message);
                tvLicenseStatus.setTextColor(0xFFF87171);
            }
        });
    }

    private void renderDashboard() {
        TriggerProfile active = MacroStore.getActiveProfile(this, profiles);
        active.ensureTargetsValid();

        // 1. Sidebar Profiles
        int onCount = 0;
        for (TriggerProfile p : profiles) if (p.enabled) onCount++;
        tvSideCount.setText("PROFILES (" + onCount + " ON)");

        sideProfileList.removeAllViews();
        for (final TriggerProfile p : profiles) {
            boolean isAct = p.id.equals(active.id);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(10), dp(9), dp(9), dp(9));
            card.setBackground(cardBg(isAct ? 0x33A855F7 : 0xCC121020, isAct ? COL_VIOLET : COL_BORDER, 11));

            View strip = new View(this);
            GradientDrawable sbg = new GradientDrawable();
            sbg.setCornerRadius(dp(4));
            sbg.setColor(p.color);
            strip.setBackground(sbg);
            card.addView(strip, new LinearLayout.LayoutParams(dp(4), dp(30)));

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(dp(9), 0, dp(6), 0);

            TextView tvN = new TextView(this);
            tvN.setText(p.name);
            tvN.setTextColor(Color.WHITE);
            tvN.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tvN.setTypeface(Typeface.DEFAULT_BOLD);
            tvN.setSingleLine(true);
            info.addView(tvN);

            TextView tvM = new TextView(this);
            tvM.setText(shortMode(p.mode) + " · " + p.targets.size() + " จุด · " + p.totalDurationMs() + "ms");
            tvM.setTextColor(0xFF9890B3);
            tvM.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            tvM.setSingleLine(true);
            info.addView(tvM);
            card.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView visPill = new TextView(this);
            visPill.setText(p.enabled ? "ON" : "OFF");
            visPill.setTextColor(p.enabled ? 0xFF4ADE80 : 0xFF64748B);
            visPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            visPill.setTypeface(Typeface.DEFAULT_BOLD);
            visPill.setPadding(dp(7), dp(3), dp(7), dp(3));
            visPill.setBackground(cardBg(p.enabled ? 0x3322C55E : 0xFF1A172B, p.enabled ? 0xFF22C55E : 0xFF334155, 8));
            visPill.setOnClickListener(v -> {
                p.enabled = !p.enabled;
                if (p.enabled) MacroStore.ensureNoButtonOverlap(profiles);
                MacroStore.saveProfiles(this, profiles);
                syncService();
                renderDashboard();
            });
            card.addView(visPill);

            card.setOnClickListener(v -> {
                MacroStore.setActiveProfileId(this, p.id);
                syncService();
                renderDashboard();
            });
            card.setOnLongClickListener(v -> {
                renameProfileDialog(p);
                return true;
            });

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(7);
            sideProfileList.addView(card, clp);
        }

        // 2. Right Bento Grid
        rightBentoHost.removeAllViews();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean isWide = dm.widthPixels >= dp(760);

        // Target Game / App Card (always visible on dashboard)
        MacroStore.SavedApp selApp = MacroStore.getSelectedApp(this);
        String selPkg = selApp != null ? selApp.packageName : MacroStore.DEFAULT_TARGET_PACKAGE;
        String selName = selApp != null ? selApp.label : "Shooting Point";
        Drawable selIcon = null;
        try { selIcon = getPackageManager().getApplicationIcon(selPkg); } catch (Throwable ignored) {}

        LinearLayout targetCard = new LinearLayout(this);
        targetCard.setOrientation(LinearLayout.HORIZONTAL);
        targetCard.setGravity(Gravity.CENTER_VERTICAL);
        targetCard.setPadding(dp(12), dp(10), dp(12), dp(10));
        targetCard.setBackground(cardBg(COL_PANEL, 0xFF38BDF8, 14));

        ImageView tvAppIco = new ImageView(this);
        tvAppIco.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (selIcon != null) {
            tvAppIco.setImageDrawable(selIcon);
        } else {
            tvAppIco.setImageResource(R.drawable.ic_launcher_bubble);
        }
        LinearLayout.LayoutParams appIcoLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        appIcoLp.rightMargin = dp(10);
        targetCard.addView(tvAppIco, appIcoLp);

        LinearLayout appInfo = new LinearLayout(this);
        appInfo.setOrientation(LinearLayout.VERTICAL);
        TextView tvAppTag = new TextView(this);
        tvAppTag.setText("เกม / แอปเป้าหมายที่เลือกอยู่");
        tvAppTag.setTextColor(0xFF38BDF8);
        tvAppTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        tvAppTag.setTypeface(Typeface.DEFAULT_BOLD);
        appInfo.addView(tvAppTag);

        TextView tvAppTitle = new TextView(this);
        tvAppTitle.setText(selName);
        tvAppTitle.setTextColor(Color.WHITE);
        tvAppTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tvAppTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvAppTitle.setSingleLine(true);
        appInfo.addView(tvAppTitle);

        TextView tvAppPkg = new TextView(this);
        tvAppPkg.setText(selPkg);
        tvAppPkg.setTextColor(0xFF94A3B8);
        tvAppPkg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tvAppPkg.setSingleLine(true);
        appInfo.addView(tvAppPkg);
        targetCard.addView(appInfo, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Button btnChangeApp = actionBtn("เปลี่ยนเกม/แอป", COL_SURFACE, 0xFF38BDF8);
        btnChangeApp.setOnClickListener(v -> showAppPickerDialog());
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34));
        chLp.rightMargin = dp(6);
        targetCard.addView(btnChangeApp, chLp);

        Button btnOpenSel = actionBtn("▶ เปิด", 0xFF7C3AED, COL_MAGENTA);
        btnOpenSel.setOnClickListener(v -> launchTargetApp());
        targetCard.addView(btnOpenSel, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)));

        LinearLayout.LayoutParams targetCardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        targetCardLp.bottomMargin = dp(10);
        rightBentoHost.addView(targetCard, targetCardLp);

        // Top Split Row: Hero Overview Card (left) + Trigger Appearance & Gameplay Card (right)
        LinearLayout topSplit = new LinearLayout(this);
        topSplit.setOrientation(isWide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        // Card A: Active Profile Hero
        LinearLayout heroCard = new LinearLayout(this);
        heroCard.setOrientation(LinearLayout.VERTICAL);
        heroCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        heroCard.setBackground(cardBg(COL_PANEL, COL_BORDER, 14));

        LinearLayout heroTop = new LinearLayout(this);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);

        TextView badgePreview = new TextView(this);
        badgePreview.setText(active.badge);
        badgePreview.setTextColor(Color.WHITE);
        badgePreview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        badgePreview.setTypeface(Typeface.DEFAULT_BOLD);
        badgePreview.setGravity(Gravity.CENTER);
        badgePreview.setBackgroundResource(R.drawable.btn_trigger_idle);
        heroTop.addView(badgePreview, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout nameCol = new LinearLayout(this);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        nameCol.setPadding(dp(10), 0, dp(8), 0);

        TextView tvName = new TextView(this);
        tvName.setText(active.name);
        tvName.setTextColor(Color.WHITE);
        tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        tvName.setTypeface(Typeface.DEFAULT_BOLD);
        nameCol.addView(tvName);

        TextView tvState = new TextView(this);
        tvState.setText((active.enabled ? "● แสดงปุ่มบนหน้าจอ" : "○ ซ่อนปุ่มนี้อยู่") + " · ขนาด " + active.sizeDp + "dp");
        tvState.setTextColor(active.enabled ? 0xFF86EFAC : 0xFF94A3B8);
        tvState.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        nameCol.addView(tvState);
        heroTop.addView(nameCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        // Mode Segmented Bar
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        seg.setBackground(cardBg(0xFF07060C, COL_BORDER, 9));
        String[] mLabels = new String[]{"HOLD", "1 ครั้ง", "LOOP"};
        int[] mCodes = new int[]{TriggerProfile.MODE_HOLD_REPEAT, TriggerProfile.MODE_ONCE, TriggerProfile.MODE_TOGGLE_LOOP};
        for (int i = 0; i < 3; i++) {
            final int mc = mCodes[i];
            boolean on = active.mode == mc;
            TextView mb = new TextView(this);
            mb.setText(mLabels[i]);
            mb.setTextColor(on ? Color.WHITE : 0xFF9890B3);
            mb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            mb.setTypeface(Typeface.DEFAULT_BOLD);
            mb.setGravity(Gravity.CENTER);
            mb.setPadding(dp(10), dp(5), dp(10), dp(5));
            if (on) {
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{COL_VIOLET, COL_MAGENTA});
                g.setCornerRadius(dp(7));
                mb.setBackground(g);
            }
            mb.setOnClickListener(v -> {
                active.mode = mc;
                MacroStore.saveProfiles(this, profiles);
                syncService();
                renderDashboard();
            });
            seg.addView(mb);
        }
        heroTop.addView(seg);
        heroCard.addView(heroTop);

        // Stat Trio
        LinearLayout statRow = new LinearLayout(this);
        statRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = dp(10);
        statRow.addView(statTile(String.valueOf(active.targets.size()), "จุดคลิกบนจอ", Color.WHITE), statWeightLp(0));
        statRow.addView(statTile(String.valueOf(active.steps.size()), "ขั้นตอนไทม์ไลน์", Color.WHITE), statWeightLp(8));
        statRow.addView(statTile(active.totalDurationMs() + " ms", "เวลารวมต่อรอบ", 0xFFD8B4FE), statWeightLp(8));
        heroCard.addView(statRow, srLp);

        // Target Chips Row
        LinearLayout tgtRow = new LinearLayout(this);
        tgtRow.setOrientation(LinearLayout.HORIZONTAL);
        tgtRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.topMargin = dp(10);

        for (TargetPoint tp : active.targets) {
            TextView chip = new TextView(this);
            chip.setText("⊕ " + tp.label);
            chip.setTextColor(Color.WHITE);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setPadding(dp(8), dp(4), dp(8), dp(4));
            chip.setBackground(cardBg(0xFF0E0B1A, tp.color, 7));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.rightMargin = dp(6);
            tgtRow.addView(chip, tlp);
        }
        if (active.targets.size() < 4) {
            Button bAddT = actionBtn("+ เพิ่มจุดคลิก", 0x33A855F7, COL_VIOLET);
            bAddT.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            bAddT.setOnClickListener(v -> {
                TargetPoint nt = active.addNewTarget();
                MacroStore.saveProfiles(this, profiles);
                syncService();
                renderDashboard();
                Toast.makeText(this, "เพิ่มจุดคลิก [" + nt.label + "] แล้ว", Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams atLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(28));
            atLp.rightMargin = dp(6);
            tgtRow.addView(bAddT, atLp);
        }
        if (active.targets.size() > 1) {
            Button bRemT = actionBtn("− ลบจุดท้าย", 0x33EF4444, 0xFFEF4444);
            bRemT.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            bRemT.setOnClickListener(v -> {
                TargetPoint removed = active.targets.remove(active.targets.size() - 1);
                List<MacroStep> kept = new ArrayList<>();
                for (MacroStep s : active.steps) {
                    if (s.type == MacroStep.Type.SLEEP || !removed.id.equals(s.targetId)) kept.add(s);
                }
                while (kept.size() > 1 && kept.get(0).type == MacroStep.Type.SLEEP) kept.remove(0);
                while (kept.size() > 1 && kept.get(kept.size() - 1).type == MacroStep.Type.SLEEP) kept.remove(kept.size() - 1);
                if (kept.isEmpty()) kept.add(MacroStep.tap(active.targets.get(0).id, 50));
                active.steps = kept;
                MacroStore.saveProfiles(this, profiles);
                syncService();
                renderDashboard();
            });
            tgtRow.addView(bRemT, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(28)));
        }
        heroCard.addView(tgtRow, trLp);

        // Card B: Button Appearance & Gameplay Controls
        LinearLayout ctrlCard = new LinearLayout(this);
        ctrlCard.setOrientation(LinearLayout.VERTICAL);
        ctrlCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        ctrlCard.setBackground(cardBg(COL_PANEL, COL_BORDER, 14));

        TextView tvCtrlHead = new TextView(this);
        tvCtrlHead.setText("🎛 ปรับแต่งปุ่ม & ระบบทัช");
        tvCtrlHead.setTextColor(0xFFD8B4FE);
        tvCtrlHead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvCtrlHead.setTypeface(Typeface.DEFAULT_BOLD);
        ctrlCard.addView(tvCtrlHead);

        final TextView tvSz = new TextView(this);
        tvSz.setText("ขนาดปุ่ม [" + active.badge + "]: " + active.sizeDp + " dp");
        tvSz.setTextColor(0xFFE2E8F0);
        tvSz.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvSz.setPadding(0, dp(8), 0, dp(2));
        ctrlCard.addView(tvSz);

        SeekBar sb = new SeekBar(this);
        sb.setMax(130 - 44);
        sb.setProgress(Math.max(0, Math.min(86, active.sizeDp - 44)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                active.sizeDp = 44 + progress;
                tvSz.setText("ขนาดปุ่ม [" + active.badge + "]: " + active.sizeDp + " dp");
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                MacroStore.saveProfiles(MainActivity.this, profiles);
                syncService();
            }
        });
        ctrlCard.addView(sb);

        LinearLayout swRow = new LinearLayout(this);
        swRow.setOrientation(LinearLayout.HORIZONTAL);
        swRow.setGravity(Gravity.CENTER_VERTICAL);
        swRow.setPadding(0, dp(6), 0, dp(4));
        for (final int c : BUTTON_COLORS) {
            View dot = new View(this);
            GradientDrawable dbg = new GradientDrawable();
            dbg.setShape(GradientDrawable.OVAL);
            dbg.setColor(c);
            dbg.setStroke(dp(active.color == c ? 3 : 1), active.color == c ? Color.WHITE : 0x55FFFFFF);
            dot.setBackground(dbg);
            dot.setOnClickListener(v -> {
                active.color = c;
                MacroStore.saveProfiles(this, profiles);
                syncService();
                renderDashboard();
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(22), dp(22));
            dlp.rightMargin = dp(8);
            swRow.addView(dot, dlp);
        }
        if (profiles.size() > 1) {
            swRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            Button bDelProf = actionBtn("ลบโปรไฟล์", 0x33EF4444, 0xFFEF4444);
            bDelProf.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            bDelProf.setOnClickListener(v -> {
                profiles.remove(active);
                MacroStore.saveProfiles(this, profiles);
                MacroStore.setActiveProfileId(this, profiles.get(0).id);
                syncService();
                renderDashboard();
            });
            swRow.addView(bDelProf, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(26)));
        }
        ctrlCard.addView(swRow);

        Switch swAim = new Switch(this);
        swAim.setText("เลื่อนจอขณะกดค้าง (Aim Drag)");
        swAim.setTextColor(0xFFE2E8F0);
        swAim.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        swAim.setChecked(MacroStore.isAimDragEnabled(this));
        swAim.setPadding(0, dp(6), 0, dp(2));
        swAim.setOnCheckedChangeListener((b, on) -> MacroStore.setAimDragEnabled(this, on));
        ctrlCard.addView(swAim);

        Switch swHide = new Switch(this);
        swHide.setText("ซ่อนเป้าจุดคลิกตอนเล่นจริง");
        swHide.setTextColor(0xFFE2E8F0);
        swHide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        swHide.setChecked(MacroStore.isHidePucksInPlayMode(this));
        swHide.setPadding(0, dp(2), 0, 0);
        swHide.setOnCheckedChangeListener((b, on) -> {
            MacroStore.setHidePucksInPlayMode(this, on);
            syncService();
        });
        ctrlCard.addView(swHide);

        if (isWide) {
            topSplit.addView(heroCard, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.45f));
            topSplit.addView(new View(this), new LinearLayout.LayoutParams(dp(12), 1));
            topSplit.addView(ctrlCard, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        } else {
            topSplit.addView(heroCard, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams ccLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            ccLp.topMargin = dp(10);
            topSplit.addView(ctrlCard, ccLp);
        }
        rightBentoHost.addView(topSplit);

        // Bottom Full-Width Card: Embedded Logitech G HUB Timeline
        LinearLayout timelineCard = new LinearLayout(this);
        timelineCard.setOrientation(LinearLayout.VERTICAL);
        timelineCard.setPadding(dp(14), dp(12), dp(14), dp(14));
        timelineCard.setBackground(cardBg(COL_PANEL, COL_BORDER, 14));

        TextView tvTlTitle = new TextView(this);
        tvTlTitle.setText("⚡ ไทม์ไลน์มาโคร (LOGITECH G HUB) — แตะตัวเลขพิมพ์ดีเลย์ตรงๆ · กดค้างลากสลับลำดับ");
        tvTlTitle.setTextColor(0xFFD8B4FE);
        tvTlTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvTlTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvTlTitle.setPadding(0, 0, 0, dp(8));
        timelineCard.addView(tvTlTitle);

        if (mainTimeline == null) {
            mainTimeline = new MacroTimelineView(this);
        }
        mainTimeline.setOnStepsChangedListener((newSteps, removedTargetId) -> {
            TriggerProfile curP = MacroStore.getActiveProfile(this, profiles);
            curP.steps = new ArrayList<>(newSteps);
            MacroStore.saveProfiles(this, profiles);
            syncService();
            renderDashboard();
        });
        mainTimeline.setOnLoopGapChangedListener(newGap -> {
            TriggerProfile curP = MacroStore.getActiveProfile(this, profiles);
            curP.repeatGapMs = newGap;
            MacroStore.saveProfiles(this, profiles);
            syncService();
        });
        mainTimeline.configureProfile(active);
        if (mainTimeline.getParent() != null) {
            ((LinearLayout) mainTimeline.getParent()).removeView(mainTimeline);
        }
        timelineCard.addView(mainTimeline);

        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tcLp.topMargin = dp(12);
        rightBentoHost.addView(timelineCard, tcLp);
    }

    private LinearLayout statTile(String value, String label, int valColor) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        box.setBackground(cardBg(0xCC07060C, 0xFF231D3A, 10));

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(valColor);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(v);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(0xFF9890B3);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        box.addView(l);
        return box;
    }

    private LinearLayout.LayoutParams statWeightLp(int leftDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (leftDp > 0) lp.leftMargin = dp(leftDp);
        return lp;
    }

    private TextView statusPill(String name) {
        TextView tv = new TextView(this);
        tv.setText("○ " + name);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(10), dp(5), dp(10), dp(5));
        return tv;
    }

    private void styleStatusPill(TextView pill, String label, boolean ok, boolean accentViolet) {
        if (pill == null) return;
        pill.setText((ok ? "● " : "○ ") + label + (ok ? " พร้อม" : " แตะเปิด"));
        if (ok) {
            pill.setTextColor(accentViolet ? 0xFFE9D5FF : 0xFFBBF7D0);
            pill.setBackground(cardBg(accentViolet ? 0x33A855F7 : 0x3322C55E, accentViolet ? COL_VIOLET : 0xFF22C55E, 99));
        } else {
            pill.setTextColor(0xFFFDE68A);
            pill.setBackground(cardBg(0x33F59E0B, 0xFFF59E0B, 99));
        }
    }

    private void addHorizGap(LinearLayout row, View child, int rightDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (rightDp > 0) lp.rightMargin = dp(rightDp);
        row.addView(child, lp);
    }

    private void addTwoEqual(LinearLayout row, View a, View b, int hPx) {
        row.addView(a, new LinearLayout.LayoutParams(0, hPx, 1f));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, hPx, 1f);
        bLp.leftMargin = dp(6);
        row.addView(b, bLp);
    }

    private static String shortMode(int m) {
        if (m == TriggerProfile.MODE_HOLD_REPEAT) return "HOLD";
        if (m == TriggerProfile.MODE_TOGGLE_LOOP) return "LOOP";
        return "ONCE";
    }

    private void duplicateActiveProfile() {
        TriggerProfile active = MacroStore.getActiveProfile(this, profiles);
        TriggerProfile copy = ProfileCodec.duplicate(active, profiles.size());
        profiles.add(copy);
        MacroStore.ensureNoButtonOverlap(profiles);
        MacroStore.saveProfiles(this, profiles);
        MacroStore.setActiveProfileId(this, copy.id);
        syncService();
        renderDashboard();
        Toast.makeText(this, "คัดลอกเป็น [" + copy.name + "] แล้ว", Toast.LENGTH_SHORT).show();
    }

    private void openExportDialog() {
        TriggerProfile active = MacroStore.getActiveProfile(this, profiles);
        new AlertDialog.Builder(this)
                .setTitle("ส่งออกโปรไฟล์")
                .setItems(new String[]{
                        "คัดลอกโค้ด [" + active.name + "] ลงคลิปบอร์ด",
                        "คัดลอกโค้ดทุกโปรไฟล์ (" + profiles.size() + " ตัว)",
                        "แชร์โค้ด [" + active.name + "] ไปแอปอื่น...",
                        "บันทึกเป็นไฟล์ .json (เฉพาะ [" + active.name + "])",
                        "บันทึกเป็นไฟล์ .json (ทุกโปรไฟล์)"
                }, (d, which) -> {
                    try {
                        if (which == 0) {
                            String code = ProfileCodec.exportProfileCode(active);
                            ProfileCodec.copyToClipboard(this, "ROG Profile: " + active.name, code);
                            Toast.makeText(this, "คัดลอกโค้ด [" + active.name + "] แล้ว", Toast.LENGTH_LONG).show();
                        } else if (which == 1) {
                            String code = ProfileCodec.exportAllCode(profiles);
                            ProfileCodec.copyToClipboard(this, "ROG All Profiles", code);
                            Toast.makeText(this, "คัดลอกโค้ดทุกโปรไฟล์แล้ว", Toast.LENGTH_LONG).show();
                        } else if (which == 2) {
                            String code = ProfileCodec.exportProfileCode(active);
                            Intent share = new Intent(Intent.ACTION_SEND);
                            share.setType("text/plain");
                            share.putExtra(Intent.EXTRA_SUBJECT, "ROG Macro Profile: " + active.name);
                            share.putExtra(Intent.EXTRA_TEXT, code);
                            startActivity(Intent.createChooser(share, "แชร์โปรไฟล์ " + active.name));
                        } else if (which == 3) {
                            pendingExportFileContent = ProfileCodec.exportProfileJsonPretty(active);
                            String safeName = active.name.replaceAll("[^a-zA-Z0-9ก-๙_-]+", "_");
                            launchCreateJsonDocument("rog_profile_" + safeName + ".json");
                        } else if (which == 4) {
                            pendingExportFileContent = ProfileCodec.exportAllJsonPretty(profiles);
                            launchCreateJsonDocument("rog_profiles_all.json");
                        }
                    } catch (Exception ex) {
                        Toast.makeText(this, "ส่งออกไม่สำเร็จ: " + ex.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("ยกเลิก", null)
                .show();
    }

    private void openImportDialog() {
        new AlertDialog.Builder(this)
                .setTitle("นำเข้าโปรไฟล์")
                .setItems(new String[]{
                        "วางโค้ด ROG1 / JSON",
                        "เลือกไฟล์ .json จากเครื่อง"
                }, (d, which) -> {
                    if (which == 0) {
                        openPasteImportDialog();
                    } else {
                        Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        open.addCategory(Intent.CATEGORY_OPENABLE);
                        open.setType("*/*");
                        startActivityForResult(open, REQ_IMPORT_FILE);
                    }
                })
                .setNegativeButton("ยกเลิก", null)
                .show();
    }

    private void openPasteImportDialog() {
        EditText et = new EditText(this);
        et.setHint("วางโค้ด ROG1:..., JSON, หรือสคริปต์ Logitech Lua / Down(1) ที่นี่");
        et.setMinLines(3);
        et.setMaxLines(6);
        String clip = ProfileCodec.readFromClipboard(this);
        if (clip.contains(ProfileCodec.PREFIX) || clip.startsWith("{") || clip.startsWith("[")) {
            et.setText(clip);
            et.setSelection(et.getText().length());
        }
        new AlertDialog.Builder(this)
                .setTitle("นำเข้าจากโค้ด / JSON")
                .setView(et)
                .setNegativeButton("ยกเลิก", null)
                .setPositiveButton("นำเข้า", (d, w) -> applyImportedText(et.getText().toString()))
                .show();
    }

    private void launchCreateJsonDocument(String suggestedName) {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, suggestedName);
        startActivityForResult(intent, REQ_EXPORT_FILE);
    }

    private void applyImportedText(String raw) {
        try {
            List<TriggerProfile> imported;
            String trimmed = raw == null ? "" : raw.trim();
            if (!trimmed.contains(ProfileCodec.PREFIX) && !trimmed.startsWith("{") && !trimmed.startsWith("[")) {
                TriggerProfile sp = new TriggerProfile("script_" + (System.currentTimeMillis() % 100000L), "สคริปต์ Logitech", "SCRIPT");
                MacroScriptParser.ParseResult pr = MacroScriptParser.applyScript(sp, trimmed);
                if (!pr.ok) throw new IllegalArgumentException(pr.summary);
                imported = new java.util.ArrayList<>();
                imported.add(sp);
            } else {
                imported = ProfileCodec.importFromText(raw);
            }
            profiles.addAll(imported);
            MacroStore.ensureNoButtonOverlap(profiles);
            MacroStore.saveProfiles(this, profiles);
            MacroStore.setActiveProfileId(this, imported.get(0).id);
            syncService();
            renderDashboard();
            Toast.makeText(this, "นำเข้าโปรไฟล์สำเร็จ " + imported.size() + " ตัว", Toast.LENGTH_LONG).show();
        } catch (Exception ex) {
            Toast.makeText(this, "นำเข้าไม่สำเร็จ: " + ex.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT_FILE && pendingExportFileContent != null) {
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os != null) {
                    os.write(pendingExportFileContent.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                }
                Toast.makeText(this, "บันทึกไฟล์โปรไฟล์เรียบร้อยแล้ว", Toast.LENGTH_LONG).show();
            } catch (Exception ex) {
                Toast.makeText(this, "บันทึกไฟล์ไม่สำเร็จ: " + ex.getMessage(), Toast.LENGTH_LONG).show();
            } finally {
                pendingExportFileContent = null;
            }
        } else if (requestCode == REQ_IMPORT_FILE) {
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                if (is == null) return;
                BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
                applyImportedText(sb.toString());
            } catch (Exception ex) {
                Toast.makeText(this, "อ่านไฟล์ไม่สำเร็จ: " + ex.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void resetDefaultsDialog(TriggerProfile active) {
        new AlertDialog.Builder(this)
                .setTitle("คืนค่าเริ่มต้นโปรไฟล์")
                .setItems(new String[]{
                        "คืนค่าเริ่มต้นเฉพาะ [" + active.name + "]",
                        "คืนค่าเริ่มต้นทั้ง 2 โปรไฟล์ (ยิงคู่ 1/5/90 + สลับสไน 3-1)"
                }, (d, which) -> {
                    active.ensureTargetsValid();
                    float fx = active.targets.get(0).x;
                    float fy = active.targets.get(0).y;
                    if (which == 0) {
                        active.resetToFactoryDefault();
                        MacroStore.saveProfiles(this, profiles);
                        Toast.makeText(this, "คืนค่าเริ่มต้น [" + active.name + "] แล้ว", Toast.LENGTH_SHORT).show();
                    } else {
                        List<TriggerProfile> restored = TriggerProfile.createDefaultProfiles(
                                active.triggerX, active.triggerY, fx, fy, active.sizeDp);
                        for (TriggerProfile existing : profiles) {
                            if (!"prof_1590".equals(existing.id) && !"prof_qs31".equals(existing.id)) {
                                restored.add(existing);
                            }
                        }
                        profiles = restored;
                        MacroStore.ensureNoButtonOverlap(profiles);
                        MacroStore.saveProfiles(this, profiles);
                        MacroStore.setActiveProfileId(this,
                                ("prof_qs31".equals(active.id) || "prof_1590".equals(active.id)) ? active.id : profiles.get(0).id);
                        Toast.makeText(this, "คืนค่าเริ่มต้นทั้ง 2 โปรไฟล์แล้ว", Toast.LENGTH_SHORT).show();
                    }
                    syncService();
                    renderDashboard();
                })
                .setNegativeButton("ยกเลิก", null)
                .show();
    }

    private void createProfileDialog(TriggerProfile base) {
        EditText et = new EditText(this);
        et.setHint("เช่น สไนเปอร์, ลูกซอง, ปืนกล");
        new AlertDialog.Builder(this)
                .setTitle("สร้างโปรไฟล์ใหม่")
                .setView(et)
                .setNegativeButton("ยกเลิก", null)
                .setPositiveButton("สร้าง", (d, w) -> {
                    String name = et.getText().toString().trim();
                    if (name.isEmpty()) name = "โปรไฟล์ #" + (profiles.size() + 1);
                    String badge = name.length() > 7 ? name.substring(0, 7) : name;
                    TriggerProfile np = new TriggerProfile("prof_" + System.currentTimeMillis(), name, badge);
                    np.enabled = true;
                    np.triggerX = base.triggerX;
                    np.triggerY = base.triggerY;
                    np.sizeDp = base.sizeDp;
                    np.color = BUTTON_COLORS[profiles.size() % BUTTON_COLORS.length];
                    np.mode = TriggerProfile.MODE_HOLD_REPEAT;
                    np.repeatGapMs = 5L;
                    np.targets.add(new TargetPoint("p1", "ยิง", TargetPoint.PALETTE[0], base.targets.get(0).x, base.targets.get(0).y));
                    np.steps.add(MacroStep.tap("p1", 50));
                    np.steps.add(MacroStep.sleep(20));
                    profiles.add(np);
                    MacroStore.ensureNoButtonOverlap(profiles);
                    MacroStore.saveProfiles(this, profiles);
                    MacroStore.setActiveProfileId(this, np.id);
                    syncService();
                    renderDashboard();
                })
                .show();
    }

    private void renameProfileDialog(TriggerProfile p) {
        EditText et = new EditText(this);
        et.setText(p.name);
        et.setSelection(et.getText().length());
        new AlertDialog.Builder(this)
                .setTitle("เปลี่ยนชื่อโปรไฟล์")
                .setView(et)
                .setNegativeButton("ยกเลิก", null)
                .setPositiveButton("บันทึก", (d, w) -> {
                    String name = et.getText().toString().trim();
                    if (!name.isEmpty()) {
                        p.name = name;
                        p.badge = name.length() > 7 ? name.substring(0, 7) : name;
                        MacroStore.saveProfiles(this, profiles);
                        syncService();
                        renderDashboard();
                    }
                })
                .show();
    }

    private void refreshStatus() {
        styleStatusPill(pillOverlay, "Overlay", Settings.canDrawOverlays(this), false);
        styleStatusPill(pillAcc, "Accessibility", MacroAccessibilityService.isRunning(), false);
        styleStatusPill(pillBridge, "Hold Bridge", MacroAccessibilityService.isBridgeConnected(), true);
    }

    private void syncService() {
        MacroAccessibilityService svc = MacroAccessibilityService.getInstance();
        if (svc != null) svc.reloadConfigAndShow();
    }

    private boolean checkReady() {
        if (!Settings.canDrawOverlays(this) || !MacroAccessibilityService.isRunning()) {
            Toast.makeText(this, "กรุณาเปิดสิทธิ์ Overlay และ Accessibility Service ก่อน", Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    private String tr(String th, String en, String id) {
        String lang = MacroStore.getLang(this);
        if ("en".equals(lang)) return en;
        if ("id".equals(lang)) return id;
        return th;
    }

    private String langLabel() {
        String lang = MacroStore.getLang(this);
        if ("en".equals(lang)) return "EN";
        if ("id".equals(lang)) return "ID";
        return "TH";
    }

    private void showMultiTouchBridgeDialog() {
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xFF0E0B1A);
        box.setPadding(dp(16), dp(14), dp(16), dp(12));

        boolean connected = MacroAccessibilityService.isBridgeConnected();
        TextView tvStatus = new TextView(this);
        tvStatus.setText(connected
                ? tr("สถานะ: เชื่อมต่อ Multi-Touch สำเร็จ (พร้อมใช้งาน)",
                     "Status: Multi-Touch Connected (Ready)",
                     "Status: Multi-Touch Terhubung (Siap)")
                : tr("สถานะ: ยังไม่ได้เปิด Multi-Touch (Android 11+ เปิดเองบนมือถือ ไม่ต้องใช้คอม/รูท)",
                     "Status: Multi-Touch Not Active (Android 11+ on-device, no PC/Root)",
                     "Status: Multi-Touch Belum Aktif (Android 11+ langsung di HP, tanpa PC/Root)"));
        tvStatus.setTextColor(connected ? 0xFF4ADE80 : 0xFFFDE047);
        tvStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvStatus.setTypeface(Typeface.DEFAULT_BOLD);
        tvStatus.setPadding(dp(12), dp(10), dp(12), dp(10));
        tvStatus.setBackground(cardBg(0xFF17122B, connected ? 0xFF22C55E : COL_VIOLET, 10));
        box.addView(tvStatus, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView tvGuide = new TextView(this);
        tvGuide.setText(tr(
                "วิธีเปิดบนมือถือ Android 11+ (ทำครั้งเดียวต่อการรีเครื่อง):\n"
                        + "1. เปิดโหมดนักพัฒนา (ตั้งค่า > เกี่ยวกับโทรศัพท์ > แตะหมายเลขบิลด์ 7 ครั้ง)\n"
                        + "2. กดปุ่ม '1. เปิด Wireless Debugging + สแกนอัตโนมัติ' ด้านล่าง\n"
                        + "3. เปิดสวิตช์ 'การแก้ไขข้อบกพร่องแบบไร้สาย' แล้วแตะ 'จับคู่อุปกรณ์ด้วยรหัสจับคู่'\n"
                        + "4. กรอกรหัส 6 หลักในแถบแจ้งเตือนด้านบน (หรือกรอกพอร์ต+รหัส 6 หลักด้านล่างนี้)",
                "How to activate on Android 11+ (once per reboot, no PC):\n"
                        + "1. Enable Developer Options (Settings > About Phone > tap Build Number 7x)\n"
                        + "2. Tap '1. Open Wireless Debugging + Auto-Scan' below\n"
                        + "3. Turn ON 'Wireless debugging' > tap 'Pair device with pairing code'\n"
                        + "4. Enter the 6-digit code in the top notification (or type Port + Code below)",
                "Cara aktifkan di HP Android 11+ (sekali per restart, tanpa PC):\n"
                        + "1. Aktifkan Opsi Pengembang (Setelan > Tentang Ponsel > ketuk Nomor Build 7x)\n"
                        + "2. Tekan '1. Buka Wireless Debugging + Scan Otomatis' di bawah\n"
                        + "3. Aktifkan 'Debugging nirkabel' > pilih 'Pasangkan perangkat dengan kode'\n"
                        + "4. Masukkan kode 6 digit di notifikasi atas (atau isi Port + Kode di bawah)"
        ));
        tvGuide.setTextColor(0xFFCBD5E1);
        tvGuide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvGuide.setLineSpacing(dp(2), 1.0f);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gLp.topMargin = dp(10);
        gLp.bottomMargin = dp(10);
        box.addView(tvGuide, gLp);

        WirelessAdbActivator.Callback cb = new WirelessAdbActivator.Callback() {
            @Override
            public void onProgress(String msg) {
                runOnUiThread(() -> {
                    tvStatus.setText(msg);
                    tvStatus.setTextColor(0xFF38BDF8);
                });
            }

            @Override
            public void onDone(boolean ok, String msg) {
                runOnUiThread(() -> {
                    tvStatus.setText(msg);
                    tvStatus.setTextColor(ok ? 0xFF4ADE80 : 0xFFF87171);
                    refreshStatus();
                });
            }
        };

        Button btnScan = actionBtn(
                tr("1. เปิด Wireless Debugging + สแกนอัตโนมัติ",
                   "1. Open Wireless Debugging + Auto-Scan",
                   "1. Buka Wireless Debugging + Scan Otomatis"),
                0xFF5B21B6, COL_VIOLET);
        btnScan.setOnClickListener(v -> {
            WirelessAdbActivator.startPairingDiscovery(this, cb);
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            } catch (Exception e) {
                try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
            }
        });
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        b1Lp.bottomMargin = dp(8);
        box.addView(btnScan, b1Lp);

        Button btnAuto = actionBtn(
                tr("2. เชื่อมต่ออัตโนมัติ (เคยจับคู่แล้ว)",
                   "2. Auto-Connect (Already Paired)",
                   "2. Sambungkan Otomatis (Sudah Dipasangkan)"),
                0xFF166534, 0xFF22C55E);
        btnAuto.setOnClickListener(v -> WirelessAdbActivator.autoConnectAndStartBridge(this, cb));
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        b2Lp.bottomMargin = dp(10);
        box.addView(btnAuto, b2Lp);

        EditText etPort = new EditText(this);
        etPort.setHint(tr("พอร์ตจับคู่ (เช่น 37845 หรือ 127.0.0.1:37845)",
                "Pairing Port (e.g. 37845 or 127.0.0.1:37845)",
                "Port Pairing (cth: 37845 atau 127.0.0.1:37845)"));
        etPort.setHintTextColor(0xFF645B82);
        etPort.setTextColor(Color.WHITE);
        etPort.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        etPort.setSingleLine(true);
        etPort.setPadding(dp(12), dp(10), dp(12), dp(10));
        etPort.setBackground(cardBg(0xFF171329, COL_BORDER, 8));
        int lastPort = WirelessAdbActivator.getLastDiscoveredPairPort();
        if (lastPort > 0) etPort.setText(String.valueOf(lastPort));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pLp.bottomMargin = dp(8);
        box.addView(etPort, pLp);

        EditText etCode = new EditText(this);
        etCode.setHint(tr("รหัสจับคู่ 6 หลัก (Pairing Code)",
                "6-Digit Pairing Code",
                "Kode Pairing 6 Digit"));
        etCode.setHintTextColor(0xFF645B82);
        etCode.setTextColor(Color.WHITE);
        etCode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        etCode.setSingleLine(true);
        etCode.setPadding(dp(12), dp(10), dp(12), dp(10));
        etCode.setBackground(cardBg(0xFF171329, COL_BORDER, 8));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(10);
        box.addView(etCode, cLp);

        Button btnPair = actionBtn(
                tr("จับคู่รหัส 6 หลักและเปิด Multi-Touch",
                   "Pair 6-Digit Code & Start Multi-Touch",
                   "Pasangkan Kode 6 Digit & Aktifkan Multi-Touch"),
                0xFF9D174D, COL_MAGENTA);
        btnPair.setOnClickListener(v -> {
            String rawPort = etPort.getText().toString().trim();
            String code = etCode.getText().toString().trim();
            String host = "127.0.0.1";
            int port = -1;
            try {
                if (rawPort.contains(":")) {
                    String[] parts = rawPort.split(":");
                    host = parts[0].trim();
                    port = Integer.parseInt(parts[1].trim());
                } else if (!rawPort.isEmpty()) {
                    port = Integer.parseInt(rawPort);
                }
            } catch (Exception ignored) {}
            if (port <= 0 || code.length() < 6) {
                tvStatus.setText(tr("กรุณากรอกพอร์ตและรหัสจับคู่ 6 หลักให้ครบ",
                        "Please enter valid Port and 6-digit Pairing Code",
                        "Masukkan Port dan Kode Pairing 6 digit dengan benar"));
                tvStatus.setTextColor(0xFFF87171);
                return;
            }
            WirelessAdbActivator.pairAndStartBridge(this, host, port, code, cb);
        });
        box.addView(btnPair, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42)));

        sv.addView(box);
        new AlertDialog.Builder(this)
                .setTitle(tr("เปิดระบบ Multi-Touch (Wireless Debugging)",
                        "Activate Multi-Touch (Wireless Debugging)",
                        "Aktifkan Multi-Touch (Wireless Debugging)"))
                .setView(sv)
                .setNegativeButton(tr("ปิด", "Close", "Tutup"), null)
                .show();
    }

    private void updateLaunchButtonLabel() {
        if (btnLaunch == null) return;
        MacroStore.SavedApp sel = MacroStore.getSelectedApp(this);
        String name = (sel != null && !sel.label.isEmpty()) ? sel.label : "Shooting Point";
        if (name.length() > 18) name = name.substring(0, 17) + "…";
        btnLaunch.setText("▶ เปิด " + name);
    }

    private static final class AppEntry {
        final String packageName;
        final String label;
        final Drawable icon;

        AppEntry(String packageName, String label, Drawable icon) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
        }
    }

    private void showAppPickerDialog() {
        PackageManager pm = getPackageManager();
        Intent mainIntent = new Intent(Intent.ACTION_MAIN);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(mainIntent, 0);

        MacroStore.SavedApp currentSel = MacroStore.getSelectedApp(this);
        final String selectedPkg = currentSel != null ? currentSel.packageName : MacroStore.DEFAULT_TARGET_PACKAGE;
        final String selectedLabel = currentSel != null ? currentSel.label : "Shooting Point";

        List<AppEntry> allApps = new ArrayList<>();
        String myPkg = getPackageName();
        Drawable selectedIcon = null;
        for (ResolveInfo ri : resolved) {
            if (ri == null || ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || pkg.isEmpty() || pkg.equals(myPkg)) continue;
            CharSequence lblCs = ri.loadLabel(pm);
            String lbl = (lblCs == null || lblCs.toString().trim().isEmpty()) ? pkg : lblCs.toString().trim();
            boolean dup = false;
            for (AppEntry ex : allApps) {
                if (ex.packageName.equals(pkg)) { dup = true; break; }
            }
            if (!dup) {
                Drawable ico = null;
                try { ico = ri.loadIcon(pm); } catch (Throwable ignored) {}
                if (pkg.equals(selectedPkg)) selectedIcon = ico;
                allApps.add(new AppEntry(pkg, lbl, ico));
            }
        }
        Collections.sort(allApps, (a, b) -> {
            boolean aSel = a.packageName.equals(selectedPkg);
            boolean bSel = b.packageName.equals(selectedPkg);
            if (aSel != bSel) return aSel ? -1 : 1;
            return a.label.compareToIgnoreCase(b.label);
        });

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xFF0E0B1A);
        box.setPadding(dp(14), dp(12), dp(14), dp(8));

        // Currently selected app banner
        LinearLayout curCard = new LinearLayout(this);
        curCard.setOrientation(LinearLayout.HORIZONTAL);
        curCard.setGravity(Gravity.CENTER_VERTICAL);
        curCard.setPadding(dp(10), dp(8), dp(10), dp(8));
        curCard.setBackground(cardBg(0xFF1A1433, COL_VIOLET, 10));

        ImageView curIco = new ImageView(this);
        curIco.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (selectedIcon != null) {
            curIco.setImageDrawable(selectedIcon);
        } else {
            curIco.setImageResource(R.drawable.ic_launcher_bubble);
        }
        LinearLayout.LayoutParams curIcoLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        curIcoLp.rightMargin = dp(10);
        curCard.addView(curIco, curIcoLp);

        LinearLayout curTxt = new LinearLayout(this);
        curTxt.setOrientation(LinearLayout.VERTICAL);
        TextView tvCurTag = new TextView(this);
        tvCurTag.setText("กำลังเลือกอยู่ตอนนี้");
        tvCurTag.setTextColor(0xFF4ADE80);
        tvCurTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        tvCurTag.setTypeface(Typeface.DEFAULT_BOLD);
        curTxt.addView(tvCurTag);

        TextView tvCurName = new TextView(this);
        tvCurName.setText(selectedLabel + " (" + selectedPkg + ")");
        tvCurName.setTextColor(Color.WHITE);
        tvCurName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvCurName.setTypeface(Typeface.DEFAULT_BOLD);
        tvCurName.setSingleLine(true);
        curTxt.addView(tvCurName);
        curCard.addView(curTxt, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout.LayoutParams curCardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        curCardLp.bottomMargin = dp(8);
        box.addView(curCard, curCardLp);

        EditText search = new EditText(this);
        search.setHint("ค้นหาชื่อเกมหรือแอป...");
        search.setHintTextColor(0xFF8B84A8);
        search.setTextColor(Color.WHITE);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        search.setSingleLine(true);
        search.setPadding(dp(12), dp(8), dp(12), dp(8));
        search.setBackground(cardBg(0xFF171329, COL_BORDER, 8));
        box.addView(search, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        List<AppEntry> filtered = new ArrayList<>(allApps);

        ListView lv = new ListView(this);
        lv.setDivider(null);
        lv.setDividerHeight(dp(6));
        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return filtered.size(); }
            @Override public Object getItem(int position) { return filtered.get(position); }
            @Override public long getItemId(int position) { return position; }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                AppEntry item = filtered.get(position);
                boolean isSel = item.packageName.equals(selectedPkg);

                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setBackground(cardBg(
                        isSel ? 0xFF21183D : 0xFF151226,
                        isSel ? 0xFF4ADE80 : COL_BORDER,
                        10));

                ImageView iv = new ImageView(MainActivity.this);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if (item.icon != null) {
                    iv.setImageDrawable(item.icon);
                } else {
                    iv.setImageResource(R.drawable.ic_launcher_bubble);
                }
                LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(36), dp(36));
                ivLp.rightMargin = dp(10);
                row.addView(iv, ivLp);

                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);

                TextView tvName = new TextView(MainActivity.this);
                tvName.setText(item.label);
                tvName.setTextColor(Color.WHITE);
                tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                tvName.setTypeface(Typeface.DEFAULT_BOLD);
                tvName.setSingleLine(true);
                col.addView(tvName);

                TextView tvPkg = new TextView(MainActivity.this);
                tvPkg.setText(item.packageName);
                tvPkg.setTextColor(0xFF94A3B8);
                tvPkg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                tvPkg.setSingleLine(true);
                col.addView(tvPkg);

                row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                if (isSel) {
                    TextView badge = new TextView(MainActivity.this);
                    badge.setText("✓ เลือกอยู่");
                    badge.setTextColor(0xFF4ADE80);
                    badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                    badge.setTypeface(Typeface.DEFAULT_BOLD);
                    badge.setPadding(dp(8), dp(4), dp(8), dp(4));
                    badge.setBackground(cardBg(0x224ADE80, 0xFF4ADE80, 99));
                    row.addView(badge);
                }
                return row;
            }
        };
        lv.setAdapter(adapter);
        LinearLayout.LayoutParams lvLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(310));
        lvLp.topMargin = dp(8);
        box.addView(lv, lvLp);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                filtered.clear();
                for (AppEntry a : allApps) {
                    if (q.isEmpty()
                            || a.label.toLowerCase(Locale.ROOT).contains(q)
                            || a.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                        filtered.add(a);
                    }
                }
                adapter.notifyDataSetChanged();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("เลือกเกม / แอปเป้าหมาย (" + allApps.size() + ")")
                .setView(box)
                .setNegativeButton("ปิด", null)
                .create();

        lv.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= filtered.size()) return;
            AppEntry picked = filtered.get(position);
            MacroStore.addSavedApp(this, picked.packageName, picked.label);
            updateLaunchButtonLabel();
            renderDashboard();
            MacroAccessibilityService svc = MacroAccessibilityService.getInstance();
            if (svc != null) svc.refreshOverlayVisibility();
            Toast.makeText(this, "เลือกแอปเป้าหมาย: " + picked.label, Toast.LENGTH_SHORT).show();
            dlg.dismiss();
        });

        dlg.show();
    }

    private void launchTargetApp() {
        if (!checkReady()) return;
        MacroStore.setOverlayEnabled(this, true);
        MacroStore.setMasterGateOn(this, true);
        MacroAccessibilityService svc = MacroAccessibilityService.getInstance();
        if (svc != null) {
            svc.setEditMode(false);
            svc.setForceVisible(true);
            svc.reloadConfigAndShow();
        }
        MacroStore.SavedApp target = MacroStore.getSelectedApp(this);
        String pkg = (target != null && !target.packageName.isEmpty())
                ? target.packageName : MacroStore.DEFAULT_TARGET_PACKAGE;
        String label = (target != null && !target.label.isEmpty()) ? target.label : "Shooting Point";
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } else {
            Toast.makeText(this, "ไม่พบ " + label + " ในเครื่อง (เปิดปุ่มลอยให้แล้ว)", Toast.LENGTH_LONG).show();
        }
    }

    private void enterMoveMode() {
        if (!checkReady()) return;
        MacroAccessibilityService svc = MacroAccessibilityService.getInstance();
        if (svc != null) {
            svc.reloadConfigAndShow();
            svc.setEditMode(true);
        }
        Toast.makeText(this, "ลากปุ่มและเป้าจุดคลิก แล้วแตะ ✓ ล็อกตำแหน่ง", Toast.LENGTH_SHORT).show();
    }

    private void toggleOverlay() {
        if (!checkReady()) return;
        MacroAccessibilityService svc = MacroAccessibilityService.getInstance();
        if (svc == null) return;
        boolean next = !MacroStore.isOverlayEnabled(this);
        MacroStore.setOverlayEnabled(this, next);
        svc.setForceVisible(next);
        svc.reloadConfigAndShow();
    }

    private Button actionBtn(String text, int bgColor, int strokeColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setBackground(cardBg(bgColor, strokeColor, 9));
        return b;
    }
}

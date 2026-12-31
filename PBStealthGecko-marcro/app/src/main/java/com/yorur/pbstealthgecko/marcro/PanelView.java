package com.yorur.pbstealthgecko.marcro;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.function.Consumer;

/** Apple/macOS dark vibrancy 7-tab dashboard panel, ported 1:1 from PanelView.swift. */
public final class PanelView extends LinearLayout {
    public interface Host {
        void onCfg();
        void onGuardToggle();
        void onCleanAll();
        void onFloatUpdate();
        void onStartEditButtons();
        void onPanelStyleChanged();
        void onExitGame();
        void onClosePanel();
        void onPickColor(String key, String label, int def, View swatch);
    }

    public String activeKeyText = "";
    public String guardStatusText = "Shield: Active";

    private static final int C_BLUE = 0xFF0A84FF;
    private static final int C_GREEN = 0xFF30D158;
    private static final int C_RED = 0xFFFF453A;
    private static final int C_TEXT = 0xFFF5F5F7;
    private static final int C_MUTED = 0xFF98989F;
    private static final int C_ROW_BG = 0x11FFFFFF;
    private static final int C_BORDER = 0x1FFFFFFF;

    private static final String[][] TABS = {
        {"ESP", "ESP"}, {"AIM", "AIM"}, {"TURBO", "TURBO"},
        {"ช่วยเหลือ", "ASSIST"}, {"DISPLAY", "DISPLAY"},
        {"ปุ่มลอย", "BUTTONS"}, {"ข้อมูล", "INFO"},
    };
    private static final String[] BONES = {"Head", "Neck", "Chest", "Pelvis", "L_Hand", "R_Hand", "L_Foot", "R_Foot"};
    private static final String[] BONE_IDX = {"0", "3", "4", "2", "7", "10", "13", "16"};

    private final Context ctx;
    private final Host host;
    private final float density;
    private int activeTab;
    private final TextView[] tabButtons = new TextView[TABS.length];
    private TextView langBtn, exitBtn, titleView;
    private LinearLayout content;
    private ScrollView scroll;
    private float dragRawX, dragRawY, dragStartX, dragStartY;

    public PanelView(Context ctx, Host host) {
        super(ctx);
        this.ctx = ctx;
        this.host = host;
        this.density = getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        setBackground(round(0xD11C1C20, 18, 0x26FFFFFF, 0.8f));
        setElevation(24f * density);

        // header bar (draggable)
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(0x0AFFFFFF);
        header.setPadding(dp(12), 0, dp(12), 0);
        header.setOnTouchListener(new OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dragRawX = e.getRawX(); dragRawY = e.getRawY();
                        dragStartX = getX(); dragStartY = getY();
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        View p = (View) getParent();
                        if (p == null) return true;
                        float nx = Math.max(dp(4), Math.min(p.getWidth() - getWidth() - dp(4), dragStartX + (e.getRawX() - dragRawX)));
                        float ny = Math.max(dp(4), Math.min(p.getHeight() - getHeight() - dp(4), dragStartY + (e.getRawY() - dragRawY)));
                        setX(nx); setY(ny);
                        return true;
                    }
                    default:
                        return true;
                }
            }
        });
        addView(header, new LayoutParams(LayoutParams.MATCH_PARENT, dp(52)));

        TextView logo = tv("PB", 13, C_TEXT, true);
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(round(C_BLUE, 10, 0, 0));
        header.addView(logo, new LayoutParams(dp(36), dp(36)));

        titleView = tv("YORUR5R5 ANDROID-v" + BuildConfig.VERSION_NAME, 15, C_TEXT, true);
        LayoutParams tlp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(10);
        header.addView(titleView, tlp);

        TextView closeBtn = tv("✕", 14, C_RED, true);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setBackground(round(0x2EFF453A, 8, 0x73FF453A, 1f));
        closeBtn.setOnClickListener(v -> host.onClosePanel());
        header.addView(closeBtn, new LayoutParams(dp(30), dp(30)));

        View hdrSep = new View(ctx);
        hdrSep.setBackgroundColor(C_BORDER);
        addView(hdrSep, new LayoutParams(LayoutParams.MATCH_PARENT, dp(1)));

        // body = rail + content
        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(HORIZONTAL);
        addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        // left sidebar rail
        LinearLayout rail = new LinearLayout(ctx);
        rail.setOrientation(VERTICAL);
        rail.setBackground(round(0x8F141418, 0, 0, 0));
        rail.setPadding(dp(7), dp(8), dp(7), dp(8));
        body.addView(rail, new LayoutParams(dp(96), LayoutParams.MATCH_PARENT));

        ScrollView tabScroll = new ScrollView(ctx);
        tabScroll.setVerticalScrollBarEnabled(false);
        LinearLayout tabStack = new LinearLayout(ctx);
        tabStack.setOrientation(VERTICAL);
        tabScroll.addView(tabStack, new ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            TextView b = tv(TABS[i][1], 11.5f, C_MUTED, true);
            b.setGravity(Gravity.CENTER_VERTICAL);
            b.setPadding(dp(9), dp(7), dp(6), dp(7));
            LayoutParams blp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            blp.bottomMargin = dp(4);
            b.setOnClickListener(v -> { activeTab = idx; render(); });
            tabButtons[i] = b;
            tabStack.addView(b, blp);
        }
        rail.addView(tabScroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        langBtn = tv("ไทย", 11, C_TEXT, true);
        langBtn.setGravity(Gravity.CENTER);
        langBtn.setBackground(round(C_ROW_BG, 8, C_BORDER, 0.5f));
        langBtn.setOnClickListener(v -> {
            String next = I18n.isEn(ctx) ? "th" : "en";
            Prefs.setString(ctx, "lang", next);
            render();
        });
        LayoutParams llp = new LayoutParams(LayoutParams.MATCH_PARENT, dp(28));
        llp.topMargin = dp(6); llp.bottomMargin = dp(5);
        rail.addView(langBtn, llp);

        exitBtn = tv("ปิดเกม", 11, C_RED, true);
        exitBtn.setGravity(Gravity.CENTER);
        exitBtn.setBackground(round(0x29FF453A, 8, 0x59FF453A, 0.5f));
        exitBtn.setOnClickListener(v -> host.onExitGame());
        rail.addView(exitBtn, new LayoutParams(LayoutParams.MATCH_PARENT, dp(28)));

        View railSep = new View(ctx);
        railSep.setBackgroundColor(C_BORDER);
        body.addView(railSep, new LayoutParams(dp(1), LayoutParams.MATCH_PARENT));

        scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        content = new LinearLayout(ctx);
        content.setOrientation(VERTICAL);
        content.setPadding(dp(12), dp(10), dp(12), dp(12));
        scroll.addView(content, new ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        body.addView(scroll, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));

        render();
    }

    public void render() {
        for (int i = 0; i < tabButtons.length; i++) {
            TextView b = tabButtons[i];
            boolean on = i == activeTab;
            b.setText(I18n.isEn(ctx) ? TABS[i][1] : TABS[i][0]);
            b.setBackground(on ? round(C_BLUE, 8, 0, 0) : null);
            b.setTextColor(on ? Color.WHITE : C_MUTED);
        }
        langBtn.setText(I18n.isEn(ctx) ? "ไทย" : "EN");
        exitBtn.setText(I18n.tr(ctx, "ปิดเกม", "Exit"));
        renderTab();
    }

    private void renderTab() {
        content.removeAllViews();
        scroll.scrollTo(0, 0);
        switch (activeTab) {
            case 0: renderEsp(); break;
            case 1: renderAim(); break;
            case 2: renderTurbo(); break;
            case 3: renderAssist(); break;
            case 4: renderDisplay(); break;
            case 5: renderButtons(); break;
            default: renderInfo(); break;
        }
    }

    // ---------------------------------------------------------------- tabs

    private void renderEsp() {
        addSection(tr("เป้าหมาย & สิ่งที่แสดง", "ESP · 90Hz"));
        addCheck("espOn", "ESP", tr("สลับการแสดงผล ESP ทั้งหมด", "Toggle all ESP drawing"), true, host::onCfg);
        addCheck("box", tr("กล่อง", "Box"), tr("วาดกรอบสัดส่วน Android", "Proportional target box"), true, host::onCfg);
        addCheck("skeleton", tr("โครงกระดูก", "Skeleton"), tr("โครงกระดูก 16 ชิ้นเส้นบาง", "16-bone thin skeleton"), true, host::onCfg);
        addCheck("hp", tr("หลอด HP", "HP bar"), tr("แถบเลือดด้านซ้ายของกรอบ", "HP bar on left"), true, host::onCfg);
        addCheck("name", tr("ชื่อ", "Name"), tr("ชื่อ + ระยะทาง (m)", "Name + distance"), true, host::onCfg);
        addCheck("showAlly", tr("แสดงทีมเรา (ปิด = ศัตรูอย่างเดียว)", "Show allies (off = enemies only)"), "", true, host::onCfg);
        addSlider(tr("ขนาดตัวอักษร", "Text size"), "textSize", 10, 20, Prefs.getInt(ctx, "textSize", 12), "pt", null, host::onCfg);

        addSection(tr("สี (พาเลตต์)", "COLORS"));
        LinearLayout box = rowBox();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        String[] keys = {"colorEnemy", "colorAlly", "colorSkel"};
        String[] labels = {tr("สีศัตรู", "Enemy"), tr("สีทีม", "Team"), tr("กระดูก", "Skel")};
        int[] defs = {0xFF4646, 0x78A0FF, 0xFFFFFF};
        for (int i = 0; i < 3; i++) {
            final String k = keys[i], lbl = labels[i];
            final int def = defs[i];
            LinearLayout cell = new LinearLayout(ctx);
            cell.setOrientation(VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            View sw = new View(ctx);
            sw.setBackground(round(Prefs.getInt(ctx, k, def), 8, 0x59FFFFFF, 1.2f));
            LayoutParams slp = new LayoutParams(dp(44), dp(26));
            sw.setOnClickListener(v -> host.onPickColor(k, lbl, def, sw));
            cell.addView(sw, slp);
            TextView tl = tv(lbl, 11, C_MUTED, true);
            LayoutParams clp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(4);
            cell.addView(tl, clp);
            row.addView(cell, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        }
        box.addView(row);
    }

    private void renderAim() {
        addSection("AIMBOT");
        addCheck("aimOn", tr("เปิด Aim", "Enable Aim"), tr("เชื่อมปุ่มยิงในเกมหรือปุ่มลอย AIM", "Links to game fire or floating AIM"), false, host::onCfg);
        addChips(tr("ปุ่มที่ใช้สั่ง Aim", "Aim trigger"), new String[]{"hold", "always"},
                new String[]{tr("ปุ่มยิง / กดค้าง", "Fire / Hold"), tr("ตลอดเวลา", "Always")},
                Prefs.getString(ctx, "aimHold", "hold"), v -> { Prefs.setString(ctx, "aimHold", v); host.onCfg(); });
        addSlider(tr("ความลื่น (Smooth)", "Smooth"), "aimSmooth", 0, 100, Prefs.getInt(ctx, "aimSmooth", 35), "", null, host::onCfg);
        final boolean degMode = Prefs.getBool(ctx, "aimFovDegMode", false);
        addChips(tr("โหมด FOV", "FOV mode"), new String[]{"deg", "px"},
                new String[]{tr("องศา (deg)", "Degrees (deg)"), tr("พิกเซล (px)", "Pixels (px)")},
                degMode ? "deg" : "px", v -> {
                    Prefs.setBool(ctx, "aimFovDegMode", "deg".equals(v));
                    host.onCfg();
                    render();
                });
        if (degMode) {
            addSlider("FOV (deg)", "aimFovDeg", 1, 180, Prefs.getInt(ctx, "aimFovDeg", 18), "°", null, host::onCfg);
        } else {
            addSlider("FOV (px)", "aimFovPx", 10, 800, Prefs.getInt(ctx, "aimFovPx", 140), " px", null, host::onCfg);
        }

        final String curMode = Prefs.getString(ctx, "aimMode", "auto");
        final String curBone = Prefs.getString(ctx, "aimBone", "0");
        String[] mergedItems = new String[1 + BONES.length];
        String[] mergedDisplays = new String[1 + BONES.length];
        mergedItems[0] = "auto";
        mergedDisplays[0] = "Auto";
        int curMergedIdx = 0;
        for (int i = 0; i < BONES.length; i++) {
            mergedItems[i + 1] = BONE_IDX[i];
            mergedDisplays[i + 1] = BONES[i];
            if ("bone".equals(curMode) && BONE_IDX[i].equals(curBone)) curMergedIdx = i + 1;
        }
        addDropdown(tr("กระดูกเป้า", "Target bone"), mergedItems, mergedDisplays, curMergedIdx, v -> {
            if ("auto".equals(v)) {
                Prefs.setString(ctx, "aimMode", "auto");
            } else {
                Prefs.setString(ctx, "aimMode", "bone");
                Prefs.setString(ctx, "aimBone", v);
            }
            host.onCfg();
            render();
        });

        if ("auto".equals(curMode)) {
            LinearLayout box = rowBox();
            final BodyMapView bm = new BodyMapView(ctx);
            bm.setExcluded(Prefs.getSet(ctx, "aimExclude"));
            final TextView el = tv("", 11.5f, C_BLUE, true);
            el.setGravity(Gravity.CENTER);
            el.setText(tr("คลิกจุดเพื่อห้ามล็อค", "Tap points to never lock") + " (" + bm.blockedPartCount() + "/10)");
            bm.setOnChanged(ex -> {
                Prefs.setSet(ctx, "aimExclude", ex);
                el.setText(tr("คลิกจุดเพื่อห้ามล็อค", "Tap points to never lock") + " (" + bm.blockedPartCount() + "/10)");
                host.onCfg();
            });
            box.addView(el, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            box.addView(bm, new LayoutParams(LayoutParams.MATCH_PARENT, dp(244)));
        }

        addCheck("aimVisibleOnly", tr("ไม่ล็อกทะลุกำแพง", "No wall lock"), "", true, host::onCfg);
        addSlider(tr("นำเป้า (Lead)", "Lead"), "aimPredictMs", 0, 250, Prefs.getInt(ctx, "aimPredictMs", 30), " ms", null, host::onCfg);
        addSlider("Track", "aimTrack", 0, 150, Prefs.getInt(ctx, "aimTrack", 100), "%", null, host::onCfg);
    }

    private void renderTurbo() {
        addSection("TURBO");
        addCheck("fastReloadOn", tr("เปิดรีโหลดกระสุนเร็ว", "Fast ammo reload"), "", false, host::onCfg);
        addSlider(tr("ระดับรีโหลด", "Reload level"), "fastReloadLevel", 0, 90, Prefs.getInt(ctx, "fastReloadLevel", 40), "%", null, host::onCfg);
        addCheck("fastSwapOn", tr("เปิดสลับอาวุธเร็ว", "Fast weapon swap"), "", false, host::onCfg);
        addSlider(tr("ระดับสลับอาวุธ", "Swap level"), "fastSwapLevel", 0, 90, Prefs.getInt(ctx, "fastSwapLevel", 60), "%", null, host::onCfg);
        addCheck("noRecoilOn", tr("RCS ชดเชยแรงดีด (อ่านค่าปืน)", "RCS recoil control (read-only)"), "", false, host::onCfg);
        addSlider(tr("ระดับลดแรงดีด", "Recoil level"), "noRecoilLevel", 0, 100, Prefs.getInt(ctx, "noRecoilLevel", 100), "%", null, host::onCfg);
        addCheck("noSpreadOn", tr("กระสุนตรง (No Spread)", "No spread"), "", false, host::onCfg);
        addSlider(tr("ระดับลดการกระจาย", "Spread level"), "noSpreadLevel", 0, 100, Prefs.getInt(ctx, "noSpreadLevel", 100), "%", null, host::onCfg);
    }

    private void renderAssist() {
        addSection(tr("ช่วยเหลือ (FIRE / Q-SCOPE / NORECOIL / TRIG)", "ASSIST (FIRE / Q-SCOPE / NORECOIL / TRIG)"));
        addCheck("allowScrollWhileAssist",
                tr("เลื่อนหน้าจอได้ขณะใช้ปุ่มช่วย", "Allow scrolling while assist button is active"),
                tr("ค่าเริ่มต้น: เปิด — ลากนิ้วออกจากปุ่ม FIRE/Q-SCOPE/NORECOIL/TRIG เพื่อเลื่อนหน้าจอได้ทันที ปิด = ปุ่มจับท่าแตะไว้ไม่ให้หน้าจอเลื่อน (แบบเดิม)",
                        "Default: ON — dragging off FIRE/Q-SCOPE/NORECOIL/TRIG scrolls the screen instead of being swallowed; OFF = button captures the gesture (old behavior)"),
                true, host::onFloatUpdate);
        addCheck("fireSwapOn", tr("เปิดปุ่ม FIRE ช่วยยิง/สับ", "Enable FIRE knife-swap"), tr("ยิง → สับมีดเร็ว → กลับปืน → ดีเลย์ → ซ้ำ", "Shoot → quick knife → gun → delay → repeat"), true, () -> { host.onFloatUpdate(); host.onCfg(); });
        addChips(tr("ปืนที่ใช้สับ", "Gun to swap"), new String[]{"primary", "secondary"},
                new String[]{tr("ปืนหลัก", "Primary"), tr("ปืนรอง", "Secondary")},
                Prefs.getString(ctx, "fireGun", "primary"), v -> { Prefs.setString(ctx, "fireGun", v); host.onCfg(); });
        addSlider(tr("ดีเลย์ยิงซ้ำ", "Re-fire delay"), "fireGunDelayMs", -2000, 2000, Prefs.getInt(ctx, "fireGunDelayMs", 100), "ms", null, host::onCfg);

        addCheck("scopeOn", tr("เปิดปุ่ม Q-SCOPE", "Enable Q-SCOPE button"), tr("กดค้าง = Aim/สโคป + FIRE (ปล่อย = หยุด)", "Hold = Aim/scope + FIRE (release = stop)"), true, () -> { host.onFloatUpdate(); host.onCfg(); });
        addCheck("triggerOn", tr("เปิดปุ่ม TRIG ยิงอัตโนมัติ", "Enable TRIG triggerbot"), tr("ยิงเมื่อศัตรูอยู่ในเป้า", "Fires when enemy in crosshair"), true, () -> { host.onFloatUpdate(); host.onCfg(); });
        addCheck("nrPulseOn", tr("เปิดปุ่ม NORECOIL", "Enable NORECOIL button"), tr("กดค้าง = ยิงเป็นจังหวะ (ปล่อย = หยุด)", "Hold = pulse fire (release = stop)"), true, () -> { host.onFloatUpdate(); host.onCfg(); });
        addSlider(tr("NORECOIL กดสั้น (ms)", "NORECOIL short press (ms)"), "noRecoilMs1", 1, 500, Prefs.getInt(ctx, "noRecoilMs1", 1), "ms", null, () -> { nrUpdateActiveProfile(); host.onCfg(); });
        addSlider(tr("NORECOIL เว้นจังหวะ (ms)", "NORECOIL release gap (ms)"), "noRecoilMs2", 1, 500, Prefs.getInt(ctx, "noRecoilMs2", 5), "ms", null, () -> { nrUpdateActiveProfile(); host.onCfg(); });
        addSlider(tr("NORECOIL กดยาว (ms)", "NORECOIL long press (ms)"), "noRecoilMs3", 1, 2000, Prefs.getInt(ctx, "noRecoilMs3", 90), "ms", null, () -> { nrUpdateActiveProfile(); host.onCfg(); });

        final JSONArray profs = nrLoadProfiles();
        final int pidx = clamp(Prefs.getInt(ctx, "noRecoilProfileIndex", 0), 0, profs.length() - 1);
        String[] items = new String[profs.length()];
        final String[] displays = new String[profs.length()];
        for (int i = 0; i < profs.length(); i++) {
            items[i] = String.valueOf(i);
            JSONObject o = profs.optJSONObject(i);
            String nm = o == null ? "" : o.optString("name", "");
            if (nm.isEmpty()) nm = tr("โปรไฟล์ ", "Profile ") + (i + 1);
            displays[i] = nm;
        }
        addDropdown(tr("โปรไฟล์ NORECOIL", "NORECOIL profile"), items, displays, pidx, v -> {
            try { nrSelectProfile(Integer.parseInt(v)); } catch (Throwable ignored) {}
            host.onCfg();
            render();
        });
        addActionButton(tr("บันทึกเป็นโปรไฟล์ใหม่", "Save as new profile"),
                tr("ใช้ค่าดีเลย์ปัจจุบันสร้างโปรไฟล์ใหม่ (ตั้งชื่อตามปืน)", "Create a new profile from current delays"), C_BLUE, () -> {
            nrPromptName(tr("บันทึกโปรไฟล์ NORECOIL ใหม่", "New NORECOIL profile"), "", name -> {
                JSONArray arr = nrLoadProfiles();
                String nm = name.isEmpty() ? tr("โปรไฟล์ ", "Profile ") + (arr.length() + 1) : name;
                try {
                    JSONObject o = new JSONObject();
                    o.put("name", nm);
                    o.put("ms1", clamp(Prefs.getInt(ctx, "noRecoilMs1", 1), 1, 500));
                    o.put("ms2", clamp(Prefs.getInt(ctx, "noRecoilMs2", 5), 1, 500));
                    o.put("ms3", clamp(Prefs.getInt(ctx, "noRecoilMs3", 90), 1, 2000));
                    arr.put(o);
                } catch (Throwable ignored) {}
                nrSaveProfiles(arr, arr.length() - 1);
                host.onCfg();
                render();
            });
        });
        if (profs.length() > 1) {
            addActionButton(tr("เปลี่ยนชื่อโปรไฟล์นี้", "Rename this profile"), "", C_BLUE, () -> {
                nrPromptName(tr("เปลี่ยนชื่อโปรไฟล์ NORECOIL", "Rename NORECOIL profile"), displays[pidx], name -> {
                    if (name.isEmpty()) return;
                    JSONArray arr = nrLoadProfiles();
                    JSONObject o = arr.optJSONObject(pidx);
                    try { if (o != null) o.put("name", name); } catch (Throwable ignored) {}
                    nrSaveProfiles(arr, pidx);
                    host.onCfg();
                    render();
                });
            });
            addActionButton(tr("ลบโปรไฟล์นี้", "Delete this profile"), "", C_RED, () -> new AlertDialog.Builder(ctx)
                    .setTitle(tr("ลบโปรไฟล์ NORECOIL?", "Delete NORECOIL profile?"))
                    .setMessage(displays[pidx])
                    .setPositiveButton(tr("ลบ", "Delete"), (d, w) -> {
                        JSONArray arr = nrLoadProfiles();
                        if (arr.length() > 1) {
                            JSONArray next = new JSONArray();
                            for (int i = 0; i < arr.length(); i++) if (i != pidx) next.put(arr.opt(i));
                            int ni = Math.min(pidx, next.length() - 1);
                            nrSaveProfiles(next, ni);
                            nrSelectProfile(ni);
                            host.onCfg();
                            render();
                        }
                    })
                    .setNegativeButton(tr("ยกเลิก", "Cancel"), null)
                    .show());
        }
    }

    private void renderDisplay() {
        addSection("DISPLAY");
        addCheck("drawCrosshair", tr("จุดเล็ง (Crosshair)", "Crosshair"), tr("วาดจุดเล็งกลางจอ", "Draw center crosshair"), true, host::onCfg);
        addCheck("showFov", tr("แสดงวง FOV", "Show FOV circle"), tr("แสดงวง FOV รอบจุดเล็ง", "Draw FOV circle"), false, host::onCfg);
        addCheck("showGuard", tr("แสดงสถานะความปลอดภัย", "Show Shield status"), tr("แสดงป้ายสถานะความปลอดภัยมุมซ้ายบน", "Show Shield badge top-left"), true, host::onGuardToggle);
        addCheck("unlockFps", tr("ปลดล็อก FPS (วิ่งเต็ม Hz สูงสุดของเครื่อง)", "Unlock FPS (device max Hz)"), tr("ปิดแล้วกลับไปล็อกตามรีเฟรชเรตเดิม; ใช้ตอนอยู่ในเกม", "Off = default refresh cap; applies in game"), true, host::onCfg);
    }

    private void renderButtons() {
        addSection(tr("ปุ่มลอยทั้งหมด", "ALL FLOATING BUTTONS"));
        addCheck("fireSwapOn", tr("ปุ่ม FIRE", "FIRE button"), tr("แสดง/ซ่อนปุ่มกดค้าง FIRE", "Show/hide FIRE button"), true, () -> { host.onFloatUpdate(); host.onCfg(); });
        addCheck("scopeOn", tr("ปุ่ม Q-SCOPE", "Q-SCOPE button"), tr("แสดง/ซ่อนปุ่มกดค้าง Q-SCOPE", "Show/hide Q-SCOPE button"), true, () -> { host.onFloatUpdate(); host.onCfg(); });
        addCheck("nrPulseOn", tr("ปุ่ม NORECOIL", "NORECOIL button"), tr("แสดง/ซ่อนปุ่มกดค้าง NORECOIL", "Show/hide NORECOIL button"), true, () -> { host.onFloatUpdate(); host.onCfg(); });
        addCheck("triggerOn", tr("ปุ่ม TRIG", "TRIG button"), tr("แสดง/ซ่อนปุ่มกดค้าง TRIG", "Show/hide TRIG button"), true, () -> { host.onFloatUpdate(); host.onCfg(); });

        addSection(tr("จัดวาง & ปรับแต่ง", "LAYOUT & STYLE"));
        TextView btn = tv(tr("ตั้งค่าปุ่ม (ปิดแผงเพื่อลาก / ขนาด / ความใส)", "Customize buttons (drag / size / opacity)"), 12.5f, Color.WHITE, true);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(12), dp(10), dp(12), dp(10));
        btn.setBackground(round(C_BLUE, 10, 0, 0));
        btn.setOnClickListener(v -> host.onStartEditButtons());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        content.addView(btn, lp);
    }

    private void renderInfo() {
        addSection(tr("ข้อมูลลิขสิทธิ์ (LICENSE)", "LICENSE INFO"));
        String plan = Prefs.getString(ctx, "plan", "");
        String exp = Prefs.getString(ctx, "expires", "");
        String masked = activeKeyText.isEmpty() ? "-" : "••••" + activeKeyText.substring(Math.max(0, activeKeyText.length() - 4));
        infoRow(tr("คีย์ที่ใช้งาน", "Active Key"), masked, "ACTIVE", C_GREEN);
        infoRow(tr("แพ็กเกจ / วันหมดอายุ", "Plan / Expiry"),
                (plan.isEmpty() ? "VIP" : plan) + " · " + (exp.isEmpty() ? tr("ยังไม่ activate", "not activated") : exp),
                plan.isEmpty() ? "VIP" : plan, C_BLUE);
        infoRow(tr("สถานะระบบ / เวอร์ชัน", "System / Version"),
                guardStatusText + " · v" + BuildConfig.VERSION_NAME, "90Hz", C_GREEN);

        addSection(tr("แผงเมนู & ล้างข้อมูล", "PANEL & CLEANUP"));
        addChips(tr("ขนาดแผงเมนู", "Panel size"), new String[]{"0", "1", "2"},
                new String[]{tr("เล็ก", "Small"), tr("กลาง", "Medium"), tr("ใหญ่", "Large")},
                String.valueOf(Prefs.getInt(ctx, "panelSize", 1)), v -> {
                    try { Prefs.setInt(ctx, "panelSize", Integer.parseInt(v)); } catch (Throwable ignored) {}
                    host.onPanelStyleChanged();
                });
        addSlider(tr("ความทึบแผงเมนู", "Panel opacity"), "panelOpacity", 50, 100, Prefs.getInt(ctx, "panelOpacity", 100), "%", host::onPanelStyleChanged, null);

        TextView cleanBtn = tv(tr("ล้างข้อมูลคลิกเดียว (แคช + ลายนิ้ว + โปรไฟล์)", "1-Click Clean (cache + fingerprint + profile)"), 13f, Color.WHITE, true);
        cleanBtn.setGravity(Gravity.CENTER);
        cleanBtn.setPadding(dp(10), dp(10), dp(10), dp(10));
        cleanBtn.setBackground(round(0x1AFFFFFF, 10, C_BORDER, 0.5f));
        cleanBtn.setOnClickListener(v -> host.onCleanAll());
        content.addView(cleanBtn, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    // -------------------------------------------------------------- row builders

    private void addSection(String text) {
        TextView l = tv(text.toUpperCase(), 10.5f, C_MUTED, true);
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(4);
        content.addView(l, lp);
    }

    private LinearLayout rowBox() {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(VERTICAL);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        box.setBackground(round(C_ROW_BG, 11, C_BORDER, 0.5f));
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        content.addView(box, lp);
        return box;
    }

    private void addCheck(final String key, String label, String sub, boolean def, final Runnable onChange) {
        LinearLayout box = rowBox();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout txt = new LinearLayout(ctx);
        txt.setOrientation(VERTICAL);
        txt.addView(tv(label, 13, C_TEXT, true));
        if (sub != null && !sub.isEmpty()) txt.addView(tv(sub, 10.5f, C_MUTED, false));
        row.addView(txt, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(ctx);
        sw.setChecked(Prefs.getBool(ctx, key, def));
        sw.setOnCheckedChangeListener((b, checked) -> {
            Prefs.setBool(ctx, key, checked);
            onChange.run();
        });
        row.addView(sw);
        box.addView(row);
    }

    private void addSlider(String label, final String key, final int min, final int max, int cur,
                           final String suffix, final Runnable onLive, final Runnable onDone) {
        LinearLayout box = rowBox();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(tv(label, 12.5f, C_TEXT, true), new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        final TextView val = tv(fmt(clamp(cur, min, max), suffix), 12, C_BLUE, true);
        val.setPadding(dp(7), dp(3), dp(7), dp(3));
        val.setBackground(round(0x14FFFFFF, 6, 0, 0));
        row.addView(val);
        box.addView(row);

        final SeekBar sb = new SeekBar(ctx);
        sb.setMax(max - min);
        sb.setProgress(clamp(cur, min, max) - min);
        val.setOnClickListener(v -> showNumberDialog(label, min, max, min + sb.getProgress(), typed -> {
            int v2 = clamp(typed, min, max);
            sb.setProgress(v2 - min);
            Prefs.setInt(ctx, key, v2);
            val.setText(fmt(v2, suffix));
            if (onLive != null) onLive.run();
            if (onDone != null) onDone.run();
        }, onDone));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                int v = min + p;
                Prefs.setInt(ctx, key, v);
                val.setText(fmt(v, suffix));
                if (onLive != null) onLive.run();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {
                if (onDone != null) onDone.run();
            }
        });
        box.addView(sb);
    }

    private void addChips(String label, final String[] items, String[] displays, String cur, final Consumer<String> onPick) {
        LinearLayout box = rowBox();
        if (label != null && !label.isEmpty()) {
            TextView l = tv(label, 12, C_MUTED, true);
            LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(4);
            box.addView(l, lp);
        }
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        final TextView[] btns = new TextView[items.length];
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView b = tv(displays[i], 12, Color.WHITE, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(10), dp(7), dp(10), dp(7));
            b.setBackground(round(items[i].equals(cur) ? C_BLUE : 0x14FFFFFF, 8, 0, 0));
            b.setOnClickListener(v -> {
                for (int j = 0; j < btns.length; j++) {
                    btns[j].setBackground(round(j == idx ? C_BLUE : 0x14FFFFFF, 8, 0, 0));
                }
                onPick.accept(items[idx]);
            });
            btns[i] = b;
            LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            if (i < items.length - 1) lp.rightMargin = dp(6);
            row.addView(b, lp);
        }
        box.addView(row);
    }

    private void addDropdown(String label, final String[] items, final String[] displays, int curIdx, final Consumer<String> onPick) {
        LinearLayout box = rowBox();
        TextView l = tv(label, 12, C_MUTED, true);
        LayoutParams llp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        llp.bottomMargin = dp(4);
        box.addView(l, llp);
        final TextView btn = tv(displays[clamp(curIdx, 0, displays.length - 1)], 13, C_TEXT, false);
        btn.setPadding(dp(10), dp(8), dp(10), dp(8));
        btn.setBackground(round(0x14FFFFFF, 8, 0, 0));
        btn.setOnClickListener(v -> new AlertDialog.Builder(ctx)
                .setTitle(label)
                .setItems(displays, (d, which) -> {
                    btn.setText(displays[which]);
                    onPick.accept(items[which]);
                })
                .setNegativeButton(tr("ปิด", "Close"), null)
                .show());
        box.addView(btn);
    }

    private void addActionButton(String title, String sub, int color, final Runnable onTap) {
        LinearLayout box = rowBox();
        if (sub != null && !sub.isEmpty()) {
            TextView s = tv(sub, 10.5f, C_MUTED, false);
            LayoutParams slp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            slp.bottomMargin = dp(4);
            box.addView(s, slp);
        }
        TextView b = tv(title, 12.5f, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(10), dp(8), dp(10), dp(8));
        b.setBackground(round(color, 8, 0, 0));
        b.setOnClickListener(v -> onTap.run());
        box.addView(b, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    private void infoRow(String title, String sub, String badge, int badgeColor) {
        LinearLayout box = rowBox();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout txt = new LinearLayout(ctx);
        txt.setOrientation(VERTICAL);
        txt.addView(tv(title, 12.5f, C_TEXT, true));
        txt.addView(tv(sub, 11, C_MUTED, false));
        row.addView(txt, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        TextView b = tv(badge, 10.5f, badgeColor, true);
        b.setPadding(dp(8), dp(3), dp(8), dp(3));
        b.setBackground(round((badgeColor & 0x00FFFFFF) | 0x29000000, 9, 0, 0));
        row.addView(b);
        box.addView(row);
    }

    // ---------------------------------------------------- NORECOIL profiles

    private JSONArray nrLoadProfiles() {
        String raw = Prefs.getString(ctx, "noRecoilProfiles", "");
        if (!raw.isEmpty()) {
            try {
                JSONArray a = new JSONArray(raw);
                if (a.length() > 0) return a;
            } catch (Throwable ignored) {}
        }
        JSONArray def = new JSONArray();
        try {
            JSONObject o = new JSONObject();
            o.put("name", tr("ค่าเริ่มต้น", "Default"));
            o.put("ms1", Prefs.getInt(ctx, "noRecoilMs1", 1));
            o.put("ms2", Prefs.getInt(ctx, "noRecoilMs2", 5));
            o.put("ms3", Prefs.getInt(ctx, "noRecoilMs3", 90));
            def.put(o);
        } catch (Throwable ignored) {}
        nrSaveProfiles(def, 0);
        return def;
    }

    private void nrSaveProfiles(JSONArray arr, int idx) {
        Prefs.setString(ctx, "noRecoilProfiles", arr.toString());
        Prefs.setInt(ctx, "noRecoilProfileIndex", idx);
    }

    private void nrSelectProfile(int i) {
        JSONArray arr = nrLoadProfiles();
        int idx = clamp(i, 0, arr.length() - 1);
        JSONObject p = arr.optJSONObject(idx);
        if (p != null) {
            Prefs.setInt(ctx, "noRecoilMs1", clamp(p.optInt("ms1", 1), 1, 500));
            Prefs.setInt(ctx, "noRecoilMs2", clamp(p.optInt("ms2", 5), 1, 500));
            Prefs.setInt(ctx, "noRecoilMs3", clamp(p.optInt("ms3", 90), 1, 2000));
        }
        Prefs.setInt(ctx, "noRecoilProfileIndex", idx);
    }

    private void nrUpdateActiveProfile() {
        JSONArray arr = nrLoadProfiles();
        int idx = clamp(Prefs.getInt(ctx, "noRecoilProfileIndex", 0), 0, arr.length() - 1);
        JSONObject o = arr.optJSONObject(idx);
        if (o == null) return;
        try {
            o.put("ms1", clamp(Prefs.getInt(ctx, "noRecoilMs1", 1), 1, 500));
            o.put("ms2", clamp(Prefs.getInt(ctx, "noRecoilMs2", 5), 1, 500));
            o.put("ms3", clamp(Prefs.getInt(ctx, "noRecoilMs3", 90), 1, 2000));
        } catch (Throwable ignored) {}
        nrSaveProfiles(arr, idx);
    }

    private void nrPromptName(String title, String initial, final Consumer<String> onOk) {
        final EditText et = new EditText(ctx);
        et.setText(initial);
        et.setHint("M4A1 / AK / SMG");
        et.setSingleLine(true);
        et.setSelectAllOnFocus(true);
        new AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(et)
                .setPositiveButton("Save", (d, w) -> onOk.accept(et.getText().toString().trim()))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showNumberDialog(String title, final int min, final int max, int cur, final java.util.function.IntConsumer onOk, final Runnable onCancel) {
        final EditText et = new EditText(ctx);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        et.setText(String.valueOf(cur));
        et.setSelectAllOnFocus(true);
        new AlertDialog.Builder(ctx)
                .setTitle(title)
                .setMessage(min + " - " + max)
                .setView(et)
                .setPositiveButton("OK", (d, w) -> {
                    try {
                        int typed = Integer.parseInt(et.getText().toString().trim());
                        onOk.accept(typed);
                    } catch (Throwable t) {
                        if (onCancel != null) onCancel.run();
                    }
                })
                .setNegativeButton("Cancel", (d, w) -> { if (onCancel != null) onCancel.run(); })
                .show();
    }

    // ------------------------------------------------------------- small helpers

    private String tr(String th, String en) { return I18n.tr(ctx, th, en); }

    private static String fmt(int v, String suffix) { return v + (suffix == null ? "" : suffix); }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Drawable round(int fill, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(radiusDp * density);
        if (strokeColor != 0 && strokeDp > 0) d.setStroke(Math.max(1, Math.round(strokeDp * density)), strokeColor);
        return d;
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}

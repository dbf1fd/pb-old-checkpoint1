package com.yorur.pbstealthlite;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 7-tab dark dashboard — port of PBStealthIOS PanelView.swift (programmatic Android views). */
public final class PanelView extends LinearLayout {
    public interface Host {
        void onSettingsChanged();
        void onGuardToggle();
        void onCleanAll();
        void onExitGame();
        void onFloatUpdate();
        void onStartEditButtons();
        void onPanelStyleChanged();
        void onClose();
    }
    private static final int C_BLUE = 0xFF0A84FF, C_GREEN = 0xFF30D158, C_RED = 0xFFFF453A;
    private static final int C_TEXT = 0xFFF5F5F7, C_MUTED = 0xFF98989F;
    private static final int C_ROW = 0x11FFFFFF, C_BORDER = 0x22FFFFFF;
    private static final String[][] TABS = {
            {"ESP","ESP"},{"AIM","AIM"},{"TURBO","TURBO"},{"ช่วยเหลือ","ASSIST"},
            {"DISPLAY","DISPLAY"},{"ปุ่ม","BUTTONS"},{"ข้อมูล","INFO"}
    };
    private static final String[][] BONES = {{"Head","0"},{"Neck","3"},{"Chest","4"},{"Pelvis","2"},{"L_Hand","7"},{"R_Hand","10"},{"L_Foot","13"},{"R_Foot","16"}};
    private static final String[][] SKEL = {{"Head","0"},{"Spine3","3"},{"Pelvis","2"},{"Neck","4"},{"Spine2","1"},{"L_UpArm","5"},{"L_ForeArm","6"},{"L_Hand","7"},{"R_UpArm","8"},{"R_ForeArm","9"},{"R_Hand","10"},{"L_Thigh","11"},{"L_Calf","12"},{"L_Foot","13"},{"R_Thigh","14"},{"R_Calf","15"},{"R_Foot","16"}};
    private final Host host;
    private final LinearLayout content;
    private final ScrollView scroll;
    private final Button[] tabButtons = new Button[7];
    private final Button langBtn, exitBtn;
    private int activeTab = 0;
    private String guardStatus = "Shield: checking";
    private float dragOffX, dragOffY;
    private LinearLayout excludeBox;

    public PanelView(Context c, Host host) {
        super(c);
        this.host = host;
        setOrientation(VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE61C1C20); bg.setCornerRadius(dp(18)); bg.setStroke(dp(1), 0x33FFFFFF);
        setBackground(bg); setElevation(dp(12)); setClipToOutline(true);
        setPadding(0,0,0,0);
        // header
        LinearLayout header = new LinearLayout(c);
        header.setOrientation(HORIZONTAL); header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(0x14FFFFFF); header.setPadding(dp(12),0,dp(12),0);
        header.setLayoutParams(new LayoutParams(-1, dp(52)));
        TextView logo = new TextView(c); logo.setText("PB"); logo.setTextColor(Color.WHITE);
        logo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14); logo.setGravity(Gravity.CENTER); logo.setTypeface(null, 1);
        GradientDrawable lbg = new GradientDrawable(); lbg.setColor(C_BLUE); lbg.setCornerRadius(dp(10));
        logo.setBackground(lbg); header.addView(logo, new LayoutParams(dp(36), dp(36)));
        TextView title = new TextView(c); title.setText("YORUR5R5 ANDROID-v0.1.0"); title.setTextColor(C_TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15); title.setTypeface(null, 1);
        LayoutParams tlp = new LayoutParams(0, -2, 1f); tlp.setMargins(dp(10),0,dp(8),0); header.addView(title, tlp);
        Button close = new Button(c); close.setText("✕"); close.setTextColor(C_RED); close.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        GradientDrawable cbg = new GradientDrawable(); cbg.setColor(0x2EFF453A); cbg.setCornerRadius(dp(8)); cbg.setStroke(dp(1), 0x73FF453A); close.setBackground(cbg);
        close.setPadding(0,0,0,0); close.setMinWidth(dp(30)); close.setMinHeight(dp(30));
        header.addView(close, new LayoutParams(dp(32), dp(32)));
        close.setOnClickListener(v -> host.onClose());
        addView(header);
        // drag
        OnTouchListener drag = new OnTouchListener() {
            float sx, sy, px, py;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: sx = e.getRawX(); sy = e.getRawY(); px = getX(); py = getY(); return true;
                    case MotionEvent.ACTION_MOVE:
                        float maxX = getParent() instanceof View ? ((View)getParent()).getWidth() - getWidth() : 0;
                        float maxY = getParent() instanceof View ? ((View)getParent()).getHeight() - getHeight() : 0;
                        setX(Math.max(0, Math.min(Math.max(0,maxX), px + e.getRawX() - sx)));
                        setY(Math.max(0, Math.min(Math.max(0,maxY), py + e.getRawY() - sy)));
                        return true;
                }
                return false;
            }
        };
        header.setOnTouchListener(drag); title.setOnTouchListener(drag); logo.setOnTouchListener(drag);
        View sep = new View(c); sep.setBackgroundColor(C_BORDER); addView(sep, new LayoutParams(-1, dp(1)));
        // body: rail + content
        LinearLayout body = new LinearLayout(c); body.setOrientation(HORIZONTAL);
        body.setLayoutParams(new LayoutParams(-1, 0, 1f)); addView(body);
        LinearLayout rail = new LinearLayout(c); rail.setOrientation(VERTICAL);
        rail.setBackgroundColor(0x8F141418); rail.setPadding(dp(7), dp(8), dp(7), dp(8));
        body.addView(rail, new LayoutParams(dp(104), -1));
        for (int i = 0; i < 7; i++) {
            final int idx = i;
            Button b = new Button(c); b.setAllCaps(false); b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f); b.setTypeface(null, 1);
            b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START); b.setPadding(dp(9),0,dp(4),0); b.setMinHeight(0); b.setMinimumHeight(0);
            b.setStateListAnimator(null);
            LayoutParams lp = new LayoutParams(-1, dp(38)); lp.setMargins(0,0,0,dp(4)); rail.addView(b, lp);
            b.setOnClickListener(v -> { activeTab = idx; render(); });
            tabButtons[i] = b;
        }
        View flex = new View(c); rail.addView(flex, new LayoutParams(-1, 0, 1f));
        langBtn = new Button(c); langBtn.setAllCaps(false); langBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11); langBtn.setTypeface(null, 1);
        langBtn.setTextColor(C_TEXT); langBtn.setBackground(round(C_ROW, 8, C_BORDER)); langBtn.setPadding(0,0,0,0);
        rail.addView(langBtn, new LayoutParams(-1, dp(30)));
        langBtn.setOnClickListener(v -> { Prefs.putString(getContext(), "lang", isEn() ? "th" : "en"); render(); host.onSettingsChanged(); });
        exitBtn = new Button(c); exitBtn.setAllCaps(false); exitBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11); exitBtn.setTypeface(null, 1);
        exitBtn.setTextColor(C_RED); exitBtn.setBackground(round(0x29FF453A, 8, 0x59FF453A)); exitBtn.setPadding(0,0,0,0);
        LayoutParams elp = new LayoutParams(-1, dp(30)); elp.setMargins(0, dp(5), 0, 0); rail.addView(exitBtn, elp);
        exitBtn.setOnClickListener(v -> host.onExitGame());
        View vsep = new View(c); vsep.setBackgroundColor(C_BORDER);
        body.addView(vsep, new LayoutParams(dp(1), -1));
        scroll = new ScrollView(c); scroll.setFillViewport(true); scroll.setVerticalScrollBarEnabled(false);
        body.addView(scroll, new LayoutParams(0, -1, 1f));
        content = new LinearLayout(c); content.setOrientation(VERTICAL); content.setPadding(dp(12), dp(10), dp(12), dp(12));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        render();
    }

    private int dp(float v){ return Math.round(v * getResources().getDisplayMetrics().density); }
    private GradientDrawable round(int color, float rDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(rDp));
        if (strokeColor != 0) g.setStroke(Math.max(1, Math.round(dp(0.5f))), strokeColor); return g;
    }
    private boolean isEn(){ return "en".equals(Prefs.string(getContext(), "lang", "th")); }
    private String tr(String th, String en){ return isEn() ? en : th; }
    public void setGuardStatus(String s){ guardStatus = s; if (activeTab == 6 && getVisibility() == VISIBLE) render(); }
    public void applyPanelStyle() {
        ViewParentSize ps = parentSize(); if (ps.w <= 0 || ps.h <= 0) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
        if (lp == null) return;
        int idx = Math.max(0, Math.min(2, Prefs.integer(getContext(), "panelSize", 1)));
        int[] sizes = {420, 500, 580};
        int[] heights = {310, 360, 410};
        int pw = Math.min(dp(sizes[idx]), Math.max(dp(310), ps.w - dp(24)));
        int ph = Math.min(dp(heights[idx]), Math.max(dp(250), ps.h - dp(32)));
        pw = Math.min(pw, ps.w);
        ph = Math.min(ph, ps.h);
        float cx = getWidth() > 0 ? getX() + getWidth() * 0.5f : ps.w * 0.5f;
        float cy = getHeight() > 0 ? getY() + getHeight() * 0.5f : ps.h * 0.5f;
        int left = Math.round(cx - pw * 0.5f);
        int top = Math.round(cy - ph * 0.5f);
        left = Math.max(0, Math.min(Math.max(0, ps.w - pw), left));
        top = Math.max(0, Math.min(Math.max(0, ps.h - ph), top));
        setTranslationX(0f);
        setTranslationY(0f);
        lp.width = pw;
        lp.height = ph;
        lp.leftMargin = left;
        lp.topMargin = top;
        setLayoutParams(lp);
        setAlpha(Math.max(50, Math.min(100, Prefs.integer(getContext(), "panelOpacity", 100))) / 100f);
    }
    private static final class ViewParentSize { int w, h; }
    private ViewParentSize parentSize() {
        ViewParentSize s = new ViewParentSize();
        if (getParent() instanceof View) { s.w = ((View)getParent()).getWidth(); s.h = ((View)getParent()).getHeight(); }
        return s;
    }

    private void render() {
        String en = isEn() ? "EN" : "ไทย";
        for (int i = 0; i < 7; i++) {
            Button b = tabButtons[i];
            b.setText(isEn() ? TABS[i][1] : TABS[i][0]);
            b.setBackground(i == activeTab ? round(C_BLUE, 8, 0) : round(0, 8, 0));
            b.setTextColor(i == activeTab ? Color.WHITE : C_MUTED);
        }
        langBtn.setText(en); exitBtn.setText(tr("ปิดเกม","Exit"));
        content.removeAllViews(); excludeBox = null; scroll.scrollTo(0,0);
        switch (activeTab) {
            case 0: renderEsp(); break;
            case 1: renderAim(); break;
            case 2: renderTurbo(); break;
            case 3: renderAssist(); break;
            case 4: renderDisplay(); break;
            case 5: renderButtons(); break;
            default: renderInfo();
        }
    }
    private void section(String t) {
        TextView v = new TextView(getContext()); v.setText(t.toUpperCase()); v.setTextColor(C_MUTED);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f); v.setTypeface(null, 1);
        LayoutParams lp = new LayoutParams(-1, -2); lp.setMargins(dp(2), dp(4), 0, dp(2)); content.addView(v, lp);
    }
    private LinearLayout rowBox() {
        LinearLayout s = new LinearLayout(getContext()); s.setOrientation(VERTICAL);
        s.setPadding(dp(10), dp(8), dp(10), dp(8)); s.setBackground(round(C_ROW, 11, C_BORDER));
        LayoutParams lp = new LayoutParams(-1, -2); lp.setMargins(0,0,0,dp(6)); content.addView(s, lp);
        return s;
    }
    private TextView label(String text, float sp, int color, boolean bold) {
        TextView v = new TextView(getContext()); v.setText(text); v.setTextColor(color);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); if (bold) v.setTypeface(null, 1);
        return v;
    }
    private void addCheck(String key, String lab, String sub, boolean def, Runnable cb) {
        LinearLayout box = rowBox(); LinearLayout row = new LinearLayout(getContext()); row.setOrientation(HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout txt = new LinearLayout(getContext()); txt.setOrientation(VERTICAL);
        txt.addView(label(lab, 13, C_TEXT, true));
        if (sub != null && !sub.isEmpty()) txt.addView(label(sub, 10.5f, C_MUTED, false));
        row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1f));
        Switch sw = new Switch(getContext()); sw.setChecked(Prefs.bool(getContext(), key, def));
        sw.setOnCheckedChangeListener((b, on) -> { Prefs.putBool(getContext(), key, on); if (cb != null) cb.run(); });
        row.addView(sw);
        box.addView(row);
    }
    private interface Fmt { String fmt(int v); }
    private void addSlider(String lab, int min, int max, int cur, java.util.function.IntConsumer onChange, Runnable onDone, Fmt fmt) {
        LinearLayout box = rowBox();
        LinearLayout row = new LinearLayout(getContext()); row.setOrientation(HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(label(lab, 12.5f, C_TEXT, true), new LinearLayout.LayoutParams(0, -2, 1f));
        Button val = new Button(getContext()); val.setAllCaps(false); val.setText(fmt.fmt(cur)); val.setTextColor(C_BLUE);
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12); val.setTypeface(null, 1); val.setBackground(round(0x18FFFFFF, 6, 0));
        val.setPadding(dp(8), dp(2), dp(8), dp(2)); val.setMinWidth(0); val.setMinimumWidth(0); val.setMinHeight(0); val.setMinimumHeight(0); val.setStateListAnimator(null);
        row.addView(val); box.addView(row);
        SeekBar sb = new SeekBar(getContext()); sb.setMax(max - min); sb.setProgress(Math.max(min, Math.min(max, cur)) - min);
        box.addView(sb, new LinearLayout.LayoutParams(-1, dp(34)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                int v = min + p; val.setText(fmt.fmt(v)); onChange.accept(v);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) { if (onDone != null) onDone.run(); }
        });
        val.setOnClickListener(v -> {
            EditText et = new EditText(getContext()); et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
            et.setText(String.valueOf(min + sb.getProgress())); et.setGravity(Gravity.CENTER);
            new AlertDialog.Builder(getContext()).setTitle(lab + " (" + min + " - " + max + ")").setView(et)
                    .setPositiveButton("OK", (d, w) -> {
                        try { int nv = Integer.parseInt(et.getText().toString().trim()); nv = Math.max(min, Math.min(max, nv)); sb.setProgress(nv - min); val.setText(fmt.fmt(nv)); onChange.accept(nv); if (onDone != null) onDone.run(); } catch (Exception ignored) {}
                    }).setNegativeButton(tr("ยกเลิก","Cancel"), null).show();
        });
    }
    private void addChips(String lab, String[] items, String cur, String[] displays, java.util.function.Consumer<String> onPick) {
        LinearLayout box = rowBox();
        if (lab != null && !lab.isEmpty()) box.addView(label(lab, 12, C_MUTED, true));
        LinearLayout row = new LinearLayout(getContext()); row.setOrientation(HORIZONTAL);
        Button[] btns = new Button[items.length];
        for (int i = 0; i < items.length; i++) {
            final int idx = i; final String val = items[i];
            Button b = new Button(getContext()); b.setAllCaps(false); b.setText(displays != null && i < displays.length ? displays[i] : val);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12); b.setTypeface(null, 1); b.setTextColor(Color.WHITE);
            b.setBackground(round(val.equals(cur) ? C_BLUE : 0x14FFFFFF, 8, 0));
            b.setPadding(dp(6), dp(6), dp(6), dp(6)); b.setMinWidth(0); b.setMinimumWidth(0); b.setMinHeight(0); b.setMinimumHeight(0); b.setStateListAnimator(null);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f); lp.setMargins(dp(2),dp(2),dp(2),dp(2)); row.addView(b, lp);
            b.setOnClickListener(v -> { for (int j=0;j<items.length;j++) btns[j].setBackground(round(items[j].equals(val) ? C_BLUE : 0x14FFFFFF, 8, 0)); onPick.accept(val); });
            btns[i] = b;
        }
        box.addView(row);
    }
    private void addDropdown(String lab, String[] items, String[] displays, int curIdx, java.util.function.Consumer<String> onPick) {
        LinearLayout box = rowBox(); box.addView(label(lab, 12, C_MUTED, true));
        Button b = new Button(getContext()); b.setAllCaps(false); b.setText(displays[Math.max(0, Math.min(displays.length-1, curIdx))]);
        b.setTextColor(C_TEXT); b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13); b.setBackground(round(0x14FFFFFF, 8, 0));
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL); b.setPadding(dp(10), dp(8), dp(10), dp(8)); b.setMinHeight(0); b.setMinimumHeight(0); b.setStateListAnimator(null);
        box.addView(b, new LinearLayout.LayoutParams(-1, -2));
        b.setOnClickListener(v -> new AlertDialog.Builder(getContext()).setTitle(lab)
                .setItems(displays, (d, which) -> { b.setText(displays[which]); onPick.accept(items[which]); })
                .setNegativeButton(tr("ปิด","Close"), null).show());
    }
    private void addAction(String title, String sub, int color, Runnable tap) {
        LinearLayout box = rowBox();
        if (sub != null && !sub.isEmpty()) box.addView(label(sub, 10.5f, C_MUTED, false));
        Button b = new Button(getContext()); b.setAllCaps(false); b.setText(title); b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f); b.setTypeface(null, 1); b.setBackground(round(color, 8, 0));
        b.setPadding(dp(10), dp(8), dp(10), dp(8)); b.setMinHeight(0); b.setMinimumHeight(0); b.setStateListAnimator(null);
        b.setOnClickListener(v -> tap.run()); box.addView(b, new LinearLayout.LayoutParams(-1, -2));
    }

    private void renderEsp() {
        section(tr("เป้าหมาย & สิ่งที่แสดง", "ESP · 90Hz"));
        addCheck("espOn", tr("เปิด ESP","ESP On"), tr("สลับการแสดงผล ESP ทั้งหมด","Toggle all ESP drawing"), true, () -> { host.onSettingsChanged(); host.onFloatUpdate(); });
        addCheck("box", tr("กรอบเป้า","Box"), tr("วาดกรอบสัดส่วน","Proportional target box"), true, host::onSettingsChanged);
        addCheck("skeleton", tr("โครงกระดูก","Skeleton"), tr("16 ชิ้นเส้นบาง","16-bone thin skeleton"), true, host::onSettingsChanged);
        addCheck("hp", tr("หลอดเลือด","HP bar"), tr("แถบเลือดด้านซ้ายของกรอบ","HP bar on left"), true, host::onSettingsChanged);
        addCheck("name", tr("ชื่อ + ระยะ","Name + distance"), tr("ชื่อ + ระยะทาง (m)","Name + distance"), true, host::onSettingsChanged);
        addCheck("showAlly", tr("แสดงพวกเดียวกัน","Show allies"), "", true, host::onSettingsChanged);
        addSlider(tr("ขนาดตัวอักษร","Text size"), 10, 20, Prefs.integer(getContext(),"textSize",12), v -> Prefs.putInt(getContext(),"textSize",v), host::onSettingsChanged, v -> v + "pt");
        section(tr("สี (พาเลตต์)","COLORS"));
        LinearLayout box = rowBox(); LinearLayout row = new LinearLayout(getContext()); row.setOrientation(HORIZONTAL);
        String[] keys = {"colorEnemy","colorAlly","colorSkel"};
        String[] labs = {tr("สีศัตรู","Enemy"), tr("สีทีม","Team"), tr("กระดูก","Skel")};
        int[] defs = {0xFF4646, 0x78A0FF, 0xFFFFFF};
        for (int i = 0; i < 3; i++) {
            final String key = keys[i]; final int def = defs[i] | 0xFF000000;
            final String labName = labs[i];
            LinearLayout cell = new LinearLayout(getContext()); cell.setOrientation(VERTICAL); cell.setGravity(Gravity.CENTER);
            View sw = new View(getContext()); sw.setBackground(round(Prefs.integer(getContext(), key, def) | 0xFF000000, 8, 0x59FFFFFF));
            cell.addView(sw, new LinearLayout.LayoutParams(dp(44), dp(26)));
            TextView l = label(labName, 11, C_MUTED, true); l.setGravity(Gravity.CENTER); cell.addView(l);
            row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
            sw.setOnClickListener(v -> pickColor(key, labName, def, sw));
        }
        box.addView(row);
    }
    private void pickColor(String key, String lab, int def, View sw) {
        EditText et = new EditText(getContext()); et.setText(String.format("#%06X", Prefs.integer(getContext(), key, def) & 0xFFFFFF));
        et.setGravity(Gravity.CENTER);
        new AlertDialog.Builder(getContext()).setTitle(lab + " (#RRGGBB)").setView(et)
                .setPositiveButton("OK", (d, w) -> {
                    try { int c = 0xFF000000 | Integer.parseInt(et.getText().toString().trim().replace("#",""), 16);
                        Prefs.putInt(getContext(), key, c); ((GradientDrawable) sw.getBackground().mutate()).setColor(c); host.onSettingsChanged();
                    } catch (Exception ignored) {}
                }).setNegativeButton(tr("ยกเลิก","Cancel"), null).show();
    }
    private String blockCsv() {
        String[][] map = {{"0","head"},{"3","neck"},{"4","chest"},{"1","chest"},{"2","pelvis"},{"5","upperarm"},{"8","upperarm"},{"6","forearm"},{"9","forearm"},{"7","hand"},{"10","hand"},{"11","thigh"},{"14","thigh"},{"12","shin"},{"15","shin"},{"13","foot"},{"16","foot"}};
        Set<String> ex = Prefs.strings(getContext(), "aimExclude"); Set<String> seen = new HashSet<>(); StringBuilder sb = new StringBuilder();
        for (String[] m : map) if (ex.contains(m[0]) && seen.add(m[1])) { if (sb.length()>0) sb.append(','); sb.append(m[1]); }
        return sb.toString();
    }
    private void renderAim() {
        section("AIMBOT");
        addCheck("aimOn", tr("เปิด AIM","Aim On"), tr("เชื่อมปุ่มยิงหรือปุ่มลอย AIM","Links to game fire or floating AIM"), false, host::onSettingsChanged);
        addChips(tr("ปุ่มที่ใช้สั่ง Aim","Aim trigger"), new String[]{"hold","always"}, Prefs.string(getContext(),"aimHold","hold"), new String[]{tr("ปุ่มยิง / กดค้าง","Fire / Hold"), tr("ตลอดเวลา","Always")}, v -> { Prefs.putString(getContext(),"aimHold",v); host.onSettingsChanged(); });
        addSlider(tr("ความลื่น (Smooth)","Smooth"), 0, 100, Prefs.integer(getContext(),"aimSmooth",35), v -> Prefs.putInt(getContext(),"aimSmooth",v), host::onSettingsChanged, v -> String.valueOf(v));
        boolean degMode = Prefs.bool(getContext(),"aimFovDegMode",false);
        addChips(tr("โหมด FOV","FOV mode"), new String[]{"deg","px"}, degMode ? "deg" : "px", new String[]{tr("องศา (deg)","Degrees (deg)"), tr("พิกเซล (px)","Pixels (px)")}, v -> { Prefs.putBool(getContext(),"aimFovDegMode","deg".equals(v)); host.onSettingsChanged(); render(); });
        if (degMode) addSlider("FOV (deg)", 1, 180, Prefs.integer(getContext(),"aimFovDeg",18), v -> Prefs.putInt(getContext(),"aimFovDeg",v), host::onSettingsChanged, v -> v + "°");
        else addSlider("FOV (px)", 10, 800, Prefs.integer(getContext(),"aimFovPx",140), v -> Prefs.putInt(getContext(),"aimFovPx",v), host::onSettingsChanged, v -> v + " px");
        String aimMode = Prefs.string(getContext(),"aimMode","auto");
        String aimBone = Prefs.string(getContext(),"aimBone","0");
        List<String> items = new ArrayList<>(); items.add("auto"); for (String[] b : BONES) items.add(b[1]);
        List<String> disp = new ArrayList<>(); disp.add("Auto"); for (String[] b : BONES) disp.add(b[0]);
        int curIdx = 0; if (!"auto".equals(aimMode)) { int k = items.indexOf(aimBone); if (k > 0) curIdx = k; }
        addDropdown(tr("กระดูกเป้า","Target bone"), items.toArray(new String[0]), disp.toArray(new String[0]), curIdx, v -> {
            if ("auto".equals(v)) Prefs.putString(getContext(),"aimMode","auto");
            else { Prefs.putString(getContext(),"aimMode","bone"); Prefs.putString(getContext(),"aimBone",v); }
            render(); host.onSettingsChanged();
        });
        LinearLayout ebox = rowBox(); if (!"auto".equals(aimMode)) ebox.setVisibility(GONE);
        final TextView el = label("", 11.5f, C_BLUE, true); el.setGravity(Gravity.CENTER);
        final BodyMapView bm = new BodyMapView(getContext()); bm.setExcluded(Prefs.strings(getContext(),"aimExclude"));
        bm.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.round(dp(244))));
        bm.setOnChanged(() -> { Prefs.putStrings(getContext(),"aimExclude", bm.getExcluded()); el.setText(tr("คลิกจุดเพื่อห้ามล็อค","Tap points to never lock") + " (" + bm.blockedCount() + "/10)"); host.onSettingsChanged(); });
        el.setText(tr("คลิกจุดเพื่อห้ามล็อค","Tap points to never lock") + " (" + bm.blockedCount() + "/10)");
        ebox.addView(el); ebox.addView(bm); excludeBox = ebox;
        addCheck("aimVisibleOnly", tr("ไม่ล็อกทะลุกำแพง","Visible only"), tr("ไม่ล็อกทะลุกำแพง","No wall lock"), true, host::onSettingsChanged);
        addSlider(tr("นำเป้า (Lead)","Lead"), 0, 250, Prefs.integer(getContext(),"aimPredictMs",30), v -> Prefs.putInt(getContext(),"aimPredictMs",v), host::onSettingsChanged, v -> v + " ms");
        addSlider("Track", 0, 150, Prefs.integer(getContext(),"aimTrack",100), v -> Prefs.putInt(getContext(),"aimTrack",v), host::onSettingsChanged, v -> v + "%");
    }
    private void renderTurbo() {
        section("TURBO");
        addCheck("fastReloadOn", tr("รีโหลดเร็ว","Fast reload"), "", false, host::onSettingsChanged);
        addSlider(tr("ระดับรีโหลดเร็ว","Fast reload level"), 0, 90, Prefs.integer(getContext(),"fastReloadLevel",40), v -> Prefs.putInt(getContext(),"fastReloadLevel",v), host::onSettingsChanged, v -> v + "%");
        addCheck("fastSwapOn", tr("สลับปืนเร็ว","Fast swap"), "", false, host::onSettingsChanged);
        addSlider(tr("ระดับสลับปืนเร็ว","Fast swap level"), 0, 90, Prefs.integer(getContext(),"fastSwapLevel",60), v -> Prefs.putInt(getContext(),"fastSwapLevel",v), host::onSettingsChanged, v -> v + "%");
        addCheck("noRecoilOn", tr("ไม่มีความสั่นปืน","No recoil"), "", false, host::onSettingsChanged);
        addSlider(tr("ระดับไม่มีความสั่นปืน","No recoil level"), 0, 100, Prefs.integer(getContext(),"noRecoilLevel",100), v -> Prefs.putInt(getContext(),"noRecoilLevel",v), host::onSettingsChanged, v -> v + "%");
        addCheck("noSpreadOn", tr("ไม่มีการกระจายกระสุน","No spread"), "", false, host::onSettingsChanged);
        addSlider(tr("ระดับไม่มีการกระจายกระสุน","No spread level"), 0, 100, Prefs.integer(getContext(),"noSpreadLevel",100), v -> Prefs.putInt(getContext(),"noSpreadLevel",v), host::onSettingsChanged, v -> v + "%");
    }
    private JSONArray nrProfiles() {
        try {
            String raw = Prefs.string(getContext(), "noRecoilProfiles", "");
            if (!raw.isEmpty()) { JSONArray a = new JSONArray(raw); if (a.length() > 0) return a; }
        } catch (Exception ignored) {}
        JSONArray a = new JSONArray();
        try { JSONObject o = new JSONObject(); o.put("name", tr("ค่าเริ่มต้น","Default")); o.put("ms1", Prefs.integer(getContext(),"noRecoilMs1",1)); o.put("ms2", Prefs.integer(getContext(),"noRecoilMs2",5)); o.put("ms3", Prefs.integer(getContext(),"noRecoilMs3",90)); a.put(o); Prefs.putString(getContext(),"noRecoilProfiles",a.toString()); } catch (Exception ignored) {}
        return a;
    }
    private void nrSave(JSONArray a, int idx) { Prefs.putString(getContext(), "noRecoilProfiles", a.toString()); Prefs.putInt(getContext(),"noRecoilProfileIndex",idx); }
    private void nrSelect(int idx) {
        JSONArray a = nrProfiles(); idx = Math.max(0, Math.min(a.length()-1, idx)); JSONObject o = a.optJSONObject(idx); if (o == null) return;
        Prefs.putInt(getContext(),"noRecoilMs1", Math.max(1, Math.min(500, o.optInt("ms1",1))));
        Prefs.putInt(getContext(),"noRecoilMs2", Math.max(1, Math.min(500, o.optInt("ms2",5))));
        Prefs.putInt(getContext(),"noRecoilMs3", Math.max(1, Math.min(2000, o.optInt("ms3",90))));
        Prefs.putInt(getContext(),"noRecoilProfileIndex", idx);
    }
    private void nrUpdateActive() {
        JSONArray a = nrProfiles(); int idx = Math.max(0, Math.min(a.length()-1, Prefs.integer(getContext(),"noRecoilProfileIndex",0)));
        Object o = a.opt(idx); if (!(o instanceof JSONObject)) return; JSONObject j = (JSONObject) o;
        try { j.put("ms1", Math.max(1,Math.min(500,Prefs.integer(getContext(),"noRecoilMs1",1)))); j.put("ms2", Math.max(1,Math.min(500,Prefs.integer(getContext(),"noRecoilMs2",5)))); j.put("ms3", Math.max(1,Math.min(2000,Prefs.integer(getContext(),"noRecoilMs3",90)))); } catch (Exception ignored) {}
        nrSave(a, idx);
    }
    private void nrPrompt(String title, String initial, java.util.function.Consumer<String> cb) {
        EditText et = new EditText(getContext()); et.setText(initial); et.setSingleLine(true);
        new AlertDialog.Builder(getContext()).setTitle(title).setView(et).setPositiveButton("OK", (d,w) -> cb.accept(et.getText().toString().trim())).setNegativeButton(tr("ยกเลิก","Cancel"), null).show();
    }
    private void renderAssist() {
        section(tr("ช่วยเหลือ (FIRE / Q-SCOPE / NORECOIL / TRIG)","ASSIST (FIRE / Q-SCOPE / NORECOIL / TRIG)"));
        addCheck("allowScrollWhileAssist", tr("เลื่อนหน้าจอได้ขณะใช้ปุ่มช่วย","Allow scrolling while assist button is active"), tr("ลากนิ้วออกจากปุ่มเพื่อเลื่อนหน้าจอ","Drag off button to scroll"), true, host::onFloatUpdate);
        addCheck("fireSwapOn", tr("เปิดปุ่ม FIRE ช่วยยิง/สับ","Enable FIRE knife-swap"), tr("ยิง → สับมีดเร็ว → กลับปืน → ดีเลย์ → ซ้ำ","Shoot → quick knife → gun → delay → repeat"), true, () -> { host.onFloatUpdate(); host.onSettingsChanged(); });
        addChips(tr("ปืนที่ใช้สับ","Gun to swap"), new String[]{"primary","secondary"}, Prefs.string(getContext(),"fireGun","primary"), new String[]{tr("ปืนหลัก","Primary"), tr("ปืนรอง","Secondary")}, v -> { Prefs.putString(getContext(),"fireGun",v); host.onSettingsChanged(); });
        addSlider(tr("ดีเลย์ยิงซ้ำ","Re-fire delay"), -2000, 2000, Prefs.integer(getContext(),"fireGunDelayMs",100), v -> Prefs.putInt(getContext(),"fireGunDelayMs",v), host::onSettingsChanged, v -> v + "ms");
        addCheck("scopeOn", tr("เปิดปุ่ม Q-SCOPE","Enable Q-SCOPE button"), tr("กดค้าง = Aim/สโคป + FIRE","Hold = Aim/scope + FIRE"), true, () -> { host.onFloatUpdate(); host.onSettingsChanged(); });
        addCheck("triggerOn", tr("เปิดปุ่ม TRIG ยิงอัตโนมัติ","Enable TRIG triggerbot"), tr("ยิงเมื่อศัตรูอยู่ในเป้า","Fires when enemy in crosshair"), true, () -> { host.onFloatUpdate(); host.onSettingsChanged(); });
        addCheck("nrPulseOn", tr("เปิดปุ่ม NORECOIL","Enable NORECOIL button"), tr("กดค้าง = ยิงเป็นจังหวะ","Hold = pulse fire"), true, () -> { host.onFloatUpdate(); host.onSettingsChanged(); });
        addSlider(tr("NORECOIL กดสั้น (ms)","NORECOIL short press (ms)"), 1, 500, Prefs.integer(getContext(),"noRecoilMs1",1), v -> Prefs.putInt(getContext(),"noRecoilMs1",v), () -> { nrUpdateActive(); host.onSettingsChanged(); }, v -> v + "ms");
        addSlider(tr("NORECOIL เว้นจังหวะ (ms)","NORECOIL release gap (ms)"), 1, 500, Prefs.integer(getContext(),"noRecoilMs2",5), v -> Prefs.putInt(getContext(),"noRecoilMs2",v), () -> { nrUpdateActive(); host.onSettingsChanged(); }, v -> v + "ms");
        addSlider(tr("NORECOIL กดยาว (ms)","NORECOIL long press (ms)"), 1, 2000, Prefs.integer(getContext(),"noRecoilMs3",90), v -> Prefs.putInt(getContext(),"noRecoilMs3",v), () -> { nrUpdateActive(); host.onSettingsChanged(); }, v -> v + "ms");
        JSONArray profs = nrProfiles(); int pidx = Math.max(0, Math.min(profs.length()-1, Prefs.integer(getContext(),"noRecoilProfileIndex",0)));
        String[] items = new String[profs.length()]; String[] disp = new String[profs.length()];
        for (int i=0;i<profs.length();i++) { items[i]=String.valueOf(i); JSONObject o=profs.optJSONObject(i); String nm=o==null?"":o.optString("name",""); disp[i]=nm.isEmpty()?tr("โปรไฟล์ ","Profile ")+(i+1):nm; }
        addDropdown(tr("โปรไฟล์ NORECOIL","NORECOIL profile"), items, disp, pidx, v -> { try { nrSelect(Integer.parseInt(v)); host.onSettingsChanged(); render(); } catch (Exception ignored) {} });
        addAction(tr("บันทึกเป็นโปรไฟล์ใหม่","Save as new profile"), "", C_BLUE, () -> nrPrompt(tr("บันทึกโปรไฟล์ NORECOIL ใหม่","New NORECOIL profile"), "", name -> {
            JSONArray a = nrProfiles(); try { JSONObject o = new JSONObject(); o.put("name", name.isEmpty()?tr("โปรไฟล์ ","Profile ")+(a.length()+1):name); o.put("ms1",Prefs.integer(getContext(),"noRecoilMs1",1)); o.put("ms2",Prefs.integer(getContext(),"noRecoilMs2",5)); o.put("ms3",Prefs.integer(getContext(),"noRecoilMs3",90)); a.put(o); nrSave(a,a.length()-1); } catch (Exception ignored) {}
            host.onSettingsChanged(); render();
        }));
        if (profs.length() > 1) {
            final int pi = pidx; final String curName = disp[pi];
            addAction(tr("เปลี่ยนชื่อโปรไฟล์นี้","Rename this profile"), "", C_BLUE, () -> nrPrompt(tr("เปลี่ยนชื่อโปรไฟล์ NORECOIL","Rename NORECOIL profile"), curName, name -> {
                if (name.isEmpty()) return; JSONArray a = nrProfiles(); JSONObject o = a.optJSONObject(pi); if (o != null) try { o.put("name", name); } catch (Exception ignored) {} nrSave(a,pi); host.onSettingsChanged(); render();
            }));
            addAction(tr("ลบโปรไฟล์นี้","Delete this profile"), "", C_RED, () -> new AlertDialog.Builder(getContext()).setTitle(tr("ลบโปรไฟล์ NORECOIL?","Delete NORECOIL profile?")).setMessage(curName)
                    .setPositiveButton(tr("ลบ","Delete"), (d,w) -> { JSONArray a = nrProfiles(); if (a.length()>1) { JSONArray b = new JSONArray(); for (int i=0;i<a.length();i++) if (i!=pi) b.put(a.opt(i)); nrSave(b, Math.min(pi,b.length()-1)); nrSelect(Math.min(pi,b.length()-1)); host.onSettingsChanged(); render(); } })
                    .setNegativeButton(tr("ยกเลิก","Cancel"), null).show());
        }
    }
    private void renderDisplay() {
        section("DISPLAY");
        addCheck("showFov", tr("แสดงวง FOV รอบจุดเล็ง","Show FOV circle"), tr("แสดงวง FOV","Draw FOV circle"), false, host::onSettingsChanged);
        addCheck("showGuard", tr("แสดงสถานะความปลอดภัย","Show Shield status"), tr("แสดงป้ายสถานะมุมซ้ายบน","Show Shield badge top-left"), true, host::onGuardToggle);
        addCheck("unlockFps", tr("ปลดล็อก FPS (วิ่งเต็ม Hz สูงสุด)","Unlock FPS (device max Hz)"), tr("ปิดแล้วกลับไปล็อกตามรีเฟรชเรตเดิม","Off = default refresh cap"), true, host::onSettingsChanged);
    }
    private void renderButtons() {
        section(tr("ปุ่มลอยทั้งหมด","ALL FLOATING BUTTONS"));
        addCheck("fireSwapOn", tr("ปุ่ม FIRE","FIRE button"), tr("แสดง/ซ่อนปุ่มกดค้าง FIRE","Show/hide FIRE button"), true, () -> { host.onFloatUpdate(); host.onSettingsChanged(); });
        addCheck("scopeOn", tr("ปุ่ม Q-SCOPE","Q-SCOPE button"), tr("แสดง/ซ่อนปุ่มกดค้าง Q-SCOPE","Show/hide Q-SCOPE button"), true, () -> { host.onFloatUpdate(); host.onSettingsChanged(); });
        addCheck("nrPulseOn", tr("ปุ่ม NORECOIL","NORECOIL button"), tr("แสดง/ซ่อนปุ่มกดค้าง NORECOIL","Show/hide NORECOIL button"), true, () -> { host.onFloatUpdate(); host.onSettingsChanged(); });
        addCheck("triggerOn", tr("ปุ่ม TRIG","TRIG button"), tr("แสดง/ซ่อนปุ่มกดค้าง TRIG","Show/hide TRIG button"), true, () -> { host.onFloatUpdate(); host.onSettingsChanged(); });
        section(tr("จัดวาง & ปรับแต่ง","LAYOUT & STYLE"));
        addAction(tr("ตั้งค่าปุ่ม (ปิดแผงเพื่อลาก / ขนาด / ความใส)","Customize buttons (drag / size / opacity)"), "", C_BLUE, () -> { setVisibility(GONE); host.onStartEditButtons(); });
    }
    private void infoRow(String title, String sub, String badge, int badgeColor) {
        LinearLayout box = rowBox(); LinearLayout row = new LinearLayout(getContext()); row.setOrientation(HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout txt = new LinearLayout(getContext()); txt.setOrientation(VERTICAL);
        txt.addView(label(title, 12.5f, C_TEXT, true)); txt.addView(label(sub, 11, C_MUTED, false));
        row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView b = label(badge, 10.5f, badgeColor, true); b.setPadding(dp(8),dp(3),dp(8),dp(3)); b.setBackground(round((badgeColor & 0xFFFFFF) | 0x29000000, 9, 0));
        row.addView(b); box.addView(row);
    }
    private void renderInfo() {
        section(tr("ข้อมูลลิขสิทธิ์ (LICENSE)","LICENSE INFO"));
        infoRow(tr("คีย์ที่ใช้งาน","Active Key"), "-", "ACTIVE", C_GREEN);
        infoRow(tr("แพ็กเกจ / วันหมดอายุ","Plan / Expiry"), "VIP · " + tr("ไม่ระบุ","n/a"), "VIP", C_BLUE);
        infoRow(tr("สถานะระบบ / เวอร์ชัน","System / Version"), guardStatus + " · v0.1.0", "90Hz", C_GREEN);
        section(tr("แผงเมนู & ล้างข้อมูล","PANEL & CLEANUP"));
        addChips(tr("ขนาดแผงเมนู","Panel size"), new String[]{"0","1","2"}, String.valueOf(Prefs.integer(getContext(),"panelSize",1)), new String[]{tr("เล็ก","Small"), tr("กลาง","Medium"), tr("ใหญ่","Large")}, v -> { Prefs.putInt(getContext(),"panelSize", Integer.parseInt(v)); host.onPanelStyleChanged(); });
        addSlider(tr("ความทึบแผงเมนู","Panel opacity"), 50, 100, Prefs.integer(getContext(),"panelOpacity",100), v -> { Prefs.putInt(getContext(),"panelOpacity",v); host.onPanelStyleChanged(); }, null, v -> v + "%");
        addAction(tr("ล้างข้อมูลเกม","Clean All"), "", 0x26FFFFFF, host::onCleanAll);
    }
}

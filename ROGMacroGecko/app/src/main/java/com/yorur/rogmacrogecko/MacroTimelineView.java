package com.yorur.rogmacrogecko;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure Logitech G HUB × ROG visual macro timeline:
 * - No bulky -10/-1/+1/+10 stepper bar: tap ANY ms number (click hold, pause, or loop gap) to type exact ms directly.
 * - Selected node displays a 1-tap crimson [×] delete badge, plus a compact [ลบ] button in the timeline header.
 * - Press-and-hold (~130ms) any step node and drag left/right to smoothly reorder with live sibling slide animation.
 */
public class MacroTimelineView extends LinearLayout {
    public interface OnStepsChangedListener {
        void onStepsChanged(List<MacroStep> steps, String removedTargetId);
    }

    public interface OnLoopGapChangedListener {
        void onLoopGapChanged(long newGapMs);
    }

    public interface OnInputFocusListener {
        void onInputFocusRequested(boolean needKeyboardFocus);
    }

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final TextView tvHeaderMode;
    private final TextView tvHeaderHint;
    private final TextView btnHeaderDelete;
    private final HorizontalScrollView hsv;
    private final LinearLayout track;
    private final LinearLayout inlineInputBar;
    private final TextView tvInlinePrompt;
    private final EditText etInlineMs;
    private final LinearLayout targetPickBar;
    private final LinearLayout addPickerBar;

    private List<TargetPoint> targets = new ArrayList<>();
    private List<MacroStep> steps = new ArrayList<>();
    private final List<View> stepViews = new ArrayList<>();

    private int selectedStepIndex = 0;
    private boolean loopMode = true;
    private long loopGapMs = 5L;
    private String modeHeaderText = "WHILE HOLDING";
    private boolean addMenuOpen = false;
    private boolean editingLoopGap = false;
    private int editingStepIndex = -1;

    private OnStepsChangedListener listener;
    private OnLoopGapChangedListener loopGapListener;
    private OnInputFocusListener inputFocusListener;

    // Smooth sibling-slide drag-and-drop state (zero removeView mid-touch -> zero ACTION_CANCEL)
    private int dragStartIndex = -1;
    private int dragTargetIndex = -1;
    private float dragStartRawX = 0f;
    private int dragStartScrollX = 0;
    private float dragViewWidth = 0f;
    private float[] dragOrigCenters = new float[0];
    private boolean isDragging = false;
    private Runnable pendingDragStart;

    public MacroTimelineView(Context ctx) {
        super(ctx);
        setOrientation(VERTICAL);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(0xFF06070B);
        bg.setStroke(dp(1), 0xFF232738);
        setBackground(bg);
        setPadding(dp(10), dp(8), dp(10), dp(8));

        // Compact G HUB Header: mode title + subtle hint + 1-tap Delete button
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        tvHeaderMode = new TextView(ctx);
        tvHeaderMode.setText(modeHeaderText);
        tvHeaderMode.setTextColor(0xFF00D8FF);
        tvHeaderMode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tvHeaderMode.setTypeface(Typeface.DEFAULT_BOLD);
        tvHeaderMode.setLetterSpacing(0.08f);
        header.addView(tvHeaderMode);

        tvHeaderHint = new TextView(ctx);
        tvHeaderHint.setText("  ·  แตะเลขเพื่อพิมพ์ · กดค้างลากสลับ");
        tvHeaderHint.setTextColor(0xFF64748B);
        tvHeaderHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        header.addView(tvHeaderHint, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        btnHeaderDelete = new TextView(ctx);
        btnHeaderDelete.setText("ลบชิ้นที่เลือก");
        btnHeaderDelete.setTextColor(0xFFFCA5A5);
        btnHeaderDelete.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        btnHeaderDelete.setTypeface(Typeface.DEFAULT_BOLD);
        btnHeaderDelete.setPadding(dp(8), dp(3), dp(8), dp(3));
        GradientDrawable delBg = new GradientDrawable();
        delBg.setCornerRadius(dp(6));
        delBg.setColor(0x33EF4444);
        delBg.setStroke(dp(1), 0x88EF4444);
        btnHeaderDelete.setBackground(delBg);
        btnHeaderDelete.setOnClickListener(v -> removeSelectedStep());
        header.addView(btnHeaderDelete);
        addView(header);

        // Horizontal Timeline Track
        hsv = new HorizontalScrollView(ctx);
        hsv.setHorizontalScrollBarEnabled(false);

        track = new LinearLayout(ctx);
        track.setOrientation(HORIZONTAL);
        track.setGravity(Gravity.CENTER_VERTICAL);
        track.setPadding(dp(2), dp(10), dp(6), dp(8));
        hsv.addView(track);
        addView(hsv, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        // Compact inline direct number editor (appears ONLY when tapping an ms value)
        inlineInputBar = new LinearLayout(ctx);
        inlineInputBar.setOrientation(HORIZONTAL);
        inlineInputBar.setGravity(Gravity.CENTER_VERTICAL);
        inlineInputBar.setPadding(dp(8), dp(6), dp(8), dp(6));
        inlineInputBar.setVisibility(GONE);
        GradientDrawable inBg = new GradientDrawable();
        inBg.setCornerRadius(dp(8));
        inBg.setColor(0xFF10131F);
        inBg.setStroke(dp(1), 0xFF00D8FF);
        inlineInputBar.setBackground(inBg);

        tvInlinePrompt = new TextView(ctx);
        tvInlinePrompt.setTextColor(0xFFE2E8F0);
        tvInlinePrompt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvInlinePrompt.setTypeface(Typeface.DEFAULT_BOLD);
        inlineInputBar.addView(tvInlinePrompt);

        etInlineMs = new EditText(ctx);
        etInlineMs.setInputType(InputType.TYPE_CLASS_NUMBER);
        etInlineMs.setImeOptions(EditorInfo.IME_ACTION_DONE);
        etInlineMs.setSingleLine(true);
        etInlineMs.setTextColor(0xFFFDE047);
        etInlineMs.setHintTextColor(0xFF64748B);
        etInlineMs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        etInlineMs.setTypeface(Typeface.DEFAULT_BOLD);
        etInlineMs.setGravity(Gravity.CENTER);
        etInlineMs.setPadding(dp(8), dp(4), dp(8), dp(4));
        GradientDrawable etBg = new GradientDrawable();
        etBg.setCornerRadius(dp(6));
        etBg.setColor(0xFF06070B);
        etBg.setStroke(dp(1), 0xFF38BDF8);
        etInlineMs.setBackground(etBg);
        etInlineMs.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && (event.getKeyCode() == KeyEvent.KEYCODE_ENTER || event.getKeyCode() == KeyEvent.KEYCODE_NUMPAD_ENTER))) {
                commitInlineInput();
                return true;
            }
            return false;
        });
        etInlineMs.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                    commitInlineInput();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_ESCAPE) {
                    closeInlineInput();
                    return true;
                }
            }
            return false;
        });
        LayoutParams etLp = new LayoutParams(dp(78), dp(32));
        etLp.leftMargin = dp(8);
        etLp.rightMargin = dp(4);
        inlineInputBar.addView(etInlineMs, etLp);

        TextView tvMsUnit = new TextView(ctx);
        tvMsUnit.setText("ms");
        tvMsUnit.setTextColor(0xFF94A3B8);
        tvMsUnit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        inlineInputBar.addView(tvMsUnit);

        View flex = new View(ctx);
        inlineInputBar.addView(flex, new LayoutParams(0, 1, 1f));

        Button btnOk = pillBtn("✓ ตกลง", 0xFF0284C7);
        btnOk.setOnClickListener(v -> commitInlineInput());
        inlineInputBar.addView(btnOk, new LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)));

        Button btnCancel = pillBtn("✕", 0xFF334155);
        btnCancel.setOnClickListener(v -> closeInlineInput());
        LayoutParams canLp = new LayoutParams(dp(32), dp(30));
        canLp.leftMargin = dp(5);
        inlineInputBar.addView(btnCancel, canLp);

        LayoutParams inLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        inLp.topMargin = dp(4);
        addView(inlineInputBar, inLp);

        // Compact target switcher bar (shown ONLY when a click node is selected AND profile has >1 target)
        targetPickBar = new LinearLayout(ctx);
        targetPickBar.setOrientation(HORIZONTAL);
        targetPickBar.setGravity(Gravity.CENTER_VERTICAL);
        targetPickBar.setPadding(dp(2), dp(4), dp(2), dp(2));
        targetPickBar.setVisibility(GONE);
        addView(targetPickBar);

        // Compact [+ Add Step] quick palette (toggled by [ + ] node)
        addPickerBar = new LinearLayout(ctx);
        addPickerBar.setOrientation(VERTICAL);
        addPickerBar.setPadding(dp(8), dp(7), dp(8), dp(7));
        addPickerBar.setVisibility(GONE);
        GradientDrawable addBg = new GradientDrawable();
        addBg.setCornerRadius(dp(8));
        addBg.setColor(0xFF0F131F);
        addBg.setStroke(dp(1), 0xFF22C55E);
        addPickerBar.setBackground(addBg);
        LayoutParams addLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        addLp.topMargin = dp(6);
        addView(addPickerBar, addLp);
    }

    public void setOnStepsChangedListener(OnStepsChangedListener listener) {
        this.listener = listener;
    }

    public void setOnLoopGapChangedListener(OnLoopGapChangedListener listener) {
        this.loopGapListener = listener;
    }

    public void setOnInputFocusListener(OnInputFocusListener listener) {
        this.inputFocusListener = listener;
    }

    public void configureProfile(TriggerProfile p) {
        closeInlineInput();
        this.addMenuOpen = false;
        this.loopMode = p.isLoopMode();
        this.loopGapMs = Math.max(1L, p.repeatGapMs);
        if (p.mode == TriggerProfile.MODE_HOLD_REPEAT) {
            this.modeHeaderText = "WHILE HOLDING";
        } else if (p.mode == TriggerProfile.MODE_TOGGLE_LOOP) {
            this.modeHeaderText = "TOGGLE LOOP";
        } else {
            this.modeHeaderText = "SINGLE SHOT";
        }
        tvHeaderMode.setText(modeHeaderText);

        this.targets = new ArrayList<>();
        if (p.targets != null) this.targets.addAll(p.targets);
        if (this.targets.isEmpty()) {
            this.targets.add(new TargetPoint("p1", "ยิง", TargetPoint.PALETTE[0], 0.86f, 0.62f));
        }

        this.steps = new ArrayList<>();
        if (p.steps != null) {
            for (MacroStep s : p.steps) this.steps.add(s.copy());
        }
        if (this.steps.isEmpty()) {
            this.steps.add(MacroStep.tap(this.targets.get(0).id, 50));
        }
        if (selectedStepIndex >= this.steps.size()) {
            selectedStepIndex = 0;
        }
        rebuild();
    }

    public void dismissInlineEditor() {
        closeInlineInput();
    }

    private void openInlineMsEditor(int stepIdx, boolean isLoopGap) {
        editingLoopGap = isLoopGap;
        editingStepIndex = stepIdx;
        long currentVal;
        if (isLoopGap) {
            currentVal = loopGapMs;
            tvInlinePrompt.setText("ดีเลย์วนรอบ:");
        } else {
            if (stepIdx < 0 || stepIdx >= steps.size()) return;
            MacroStep s = steps.get(stepIdx);
            currentVal = s.durationMs;
            selectedStepIndex = stepIdx;
            if (s.type == MacroStep.Type.TAP) {
                tvInlinePrompt.setText("เวลากด [" + resolveTarget(s.targetId).label + "]:");
            } else {
                tvInlinePrompt.setText("เวลาพักขั้น #" + (stepIdx + 1) + ":");
            }
        }

        inlineInputBar.setVisibility(VISIBLE);
        etInlineMs.setText(String.valueOf(currentVal));
        if (inputFocusListener != null) inputFocusListener.onInputFocusRequested(true);
        etInlineMs.post(() -> {
            etInlineMs.requestFocus();
            etInlineMs.selectAll();
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(etInlineMs, InputMethodManager.SHOW_IMPLICIT);
        });
        rebuildSelectionHighlightsOnly();
    }

    private void commitInlineInput() {
        String txt = etInlineMs.getText() == null ? "" : etInlineMs.getText().toString().trim();
        long parsed = -1L;
        try {
            if (!txt.isEmpty()) parsed = Long.parseLong(txt);
        } catch (Exception ignored) {
        }
        boolean wasLoop = editingLoopGap;
        int idx = editingStepIndex;
        closeInlineInput();

        if (parsed <= 0L) return;
        long clamped = Math.max(1L, Math.min(10000L, parsed));
        if (wasLoop) {
            loopGapMs = clamped;
            rebuild();
            if (loopGapListener != null) loopGapListener.onLoopGapChanged(clamped);
        } else if (idx >= 0 && idx < steps.size()) {
            MacroStep s = steps.get(idx);
            if (s.durationMs != clamped) {
                s.durationMs = clamped;
                rebuild();
                notifyChanged(null);
            }
        }
    }

    private void closeInlineInput() {
        boolean wasVisible = inlineInputBar.getVisibility() == VISIBLE;
        editingLoopGap = false;
        editingStepIndex = -1;
        inlineInputBar.setVisibility(GONE);
        if (wasVisible) {
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(etInlineMs.getWindowToken(), 0);
            etInlineMs.clearFocus();
            if (inputFocusListener != null) inputFocusListener.onInputFocusRequested(false);
        }
    }

    private void appendTap(String targetId, long ms) {
        closeInlineInput();
        if (!steps.isEmpty() && steps.get(steps.size() - 1).type != MacroStep.Type.SLEEP) {
            steps.add(MacroStep.sleep(5));
        }
        steps.add(MacroStep.tap(targetId, ms));
        selectedStepIndex = steps.size() - 1;
        addMenuOpen = false;
        rebuild();
        notifyChanged(null);
    }

    private void appendStep(MacroStep step) {
        closeInlineInput();
        steps.add(step);
        selectedStepIndex = steps.size() - 1;
        addMenuOpen = false;
        rebuild();
        notifyChanged(null);
    }

    private void removeStepAt(int idx) {
        if (steps.size() <= 1 || idx < 0 || idx >= steps.size()) return;
        closeInlineInput();
        MacroStep removed = steps.remove(idx);
        while (steps.size() > 1 && steps.get(0).type == MacroStep.Type.SLEEP) {
            steps.remove(0);
        }
        while (steps.size() > 1 && steps.get(steps.size() - 1).type == MacroStep.Type.SLEEP) {
            steps.remove(steps.size() - 1);
        }
        for (int i = steps.size() - 1; i > 0; i--) {
            if (steps.get(i).type == MacroStep.Type.SLEEP && steps.get(i - 1).type == MacroStep.Type.SLEEP) {
                steps.remove(i);
            }
        }
        if (selectedStepIndex >= steps.size()) selectedStepIndex = steps.size() - 1;
        String orphanCandidate = (removed != null && removed.type != MacroStep.Type.SLEEP) ? removed.targetId : null;
        rebuild();
        notifyChanged(orphanCandidate);
    }

    private void removeSelectedStep() {
        removeStepAt(selectedStepIndex);
    }

    private TargetPoint resolveTarget(String id) {
        for (TargetPoint tp : targets) {
            if (tp.id.equals(id)) return tp;
        }
        return targets.get(0);
    }

    private boolean isPrimaryTarget(TargetPoint tp) {
        return !targets.isEmpty() && targets.get(0).id.equals(tp.id);
    }

    private void rebuildSelectionHighlightsOnly() {
        rebuild();
    }

    private void rebuild() {
        track.removeAllViews();
        stepViews.clear();

        btnHeaderDelete.setVisibility(steps.size() > 1 ? VISIBLE : GONE);

        for (int i = 0; i < steps.size(); i++) {
            final int idx = i;
            MacroStep s = steps.get(i);
            boolean selected = (idx == selectedStepIndex);

            FrameLayout wrapper = new FrameLayout(getContext());
            LinearLayout stepGroup = new LinearLayout(getContext());
            stepGroup.setOrientation(HORIZONTAL);
            stepGroup.setGravity(Gravity.CENTER_VERTICAL);
            stepGroup.setPadding(dp(2), dp(6), dp(2), dp(2));

            if (s.type == MacroStep.Type.TAP) {
                TargetPoint tp = resolveTarget(s.targetId);
                if (isPrimaryTarget(tp)) {
                    stepGroup.addView(new MouseIconView(getContext(), true), new LayoutParams(dp(26), dp(46)));
                    stepGroup.addView(buildDelayBox(s.durationMs, selected));
                    stepGroup.addView(new MouseIconView(getContext(), false), new LayoutParams(dp(26), dp(46)));
                } else {
                    stepGroup.addView(buildKeyBadge(tp.label, tp.color, true, selected));
                    stepGroup.addView(buildDelayBox(s.durationMs, selected));
                    stepGroup.addView(buildKeyBadge(tp.label, tp.color, false, selected));
                }
            } else if (s.type == MacroStep.Type.DOWN) {
                TargetPoint tp = resolveTarget(s.targetId);
                stepGroup.addView(buildKeyBadge(tp.label, tp.color, true, selected));
            } else if (s.type == MacroStep.Type.UP) {
                TargetPoint tp = resolveTarget(s.targetId);
                stepGroup.addView(buildKeyBadge(tp.label, tp.color, false, selected));
            } else if (s.type == MacroStep.Type.SLEEP) {
                stepGroup.addView(buildDelayBox(s.durationMs, selected));
            }

            wrapper.addView(stepGroup, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));

            // 1-tap crimson [×] delete badge on selected node (when >1 step exists)
            if (selected && steps.size() > 1) {
                TextView badgeX = new TextView(getContext());
                badgeX.setText("×");
                badgeX.setTextColor(Color.WHITE);
                badgeX.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                badgeX.setTypeface(Typeface.DEFAULT_BOLD);
                badgeX.setGravity(Gravity.CENTER);
                GradientDrawable xBg = new GradientDrawable();
                xBg.setShape(GradientDrawable.OVAL);
                xBg.setColor(0xFFE11D48);
                xBg.setStroke(dp(1), 0xFF06070B);
                badgeX.setBackground(xBg);
                badgeX.setOnClickListener(v -> removeStepAt(idx));
                FrameLayout.LayoutParams xlp = new FrameLayout.LayoutParams(dp(17), dp(17), Gravity.TOP | Gravity.END);
                wrapper.addView(badgeX, xlp);
            }

            attachStepDragAndTap(wrapper, idx);
            stepViews.add(wrapper);
            track.addView(wrapper);
        }

        // G HUB [ + ] Node
        TextView btnPlus = new TextView(getContext());
        btnPlus.setText("+");
        btnPlus.setTextColor(Color.WHITE);
        btnPlus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        btnPlus.setTypeface(Typeface.DEFAULT_BOLD);
        btnPlus.setGravity(Gravity.CENTER);
        GradientDrawable pbg = new GradientDrawable();
        pbg.setCornerRadius(dp(7));
        pbg.setColor(addMenuOpen ? 0xFF15803D : 0xFF1E2230);
        pbg.setStroke(dp(1), addMenuOpen ? 0xFF4ADE80 : 0xFF475569);
        btnPlus.setBackground(pbg);
        LayoutParams plp = new LayoutParams(dp(34), dp(34));
        plp.leftMargin = dp(8);
        btnPlus.setOnClickListener(v -> {
            closeInlineInput();
            addMenuOpen = !addMenuOpen;
            rebuild();
        });
        track.addView(btnPlus, plp);

        // Clickable Loop Gap Chip right at the end of the G HUB track (tap to type exact ms)
        if (loopMode) {
            TextView loopChip = new TextView(getContext());
            loopChip.setText("↻ " + loopGapMs + "ms");
            loopChip.setTextColor(editingLoopGap ? 0xFFFDE047 : 0xFF4ADE80);
            loopChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            loopChip.setTypeface(Typeface.DEFAULT_BOLD);
            loopChip.setPadding(dp(9), dp(6), dp(9), dp(6));
            GradientDrawable lbg = new GradientDrawable();
            lbg.setCornerRadius(dp(8));
            lbg.setColor(editingLoopGap ? 0xFF143524 : 0xFF0A2016);
            lbg.setStroke(dp(1), editingLoopGap ? 0xFFFDE047 : 0xFF22C55E);
            loopChip.setBackground(lbg);
            loopChip.setOnClickListener(v -> openInlineMsEditor(-1, true));
            LayoutParams llp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            llp.leftMargin = dp(8);
            track.addView(loopChip, llp);
        }

        rebuildTargetPickBar();
        rebuildAddPicker();
    }

    private void rebuildTargetPickBar() {
        targetPickBar.removeAllViews();
        if (steps.isEmpty() || targets.size() <= 1) {
            targetPickBar.setVisibility(GONE);
            return;
        }
        if (selectedStepIndex < 0 || selectedStepIndex >= steps.size()) selectedStepIndex = 0;
        MacroStep s = steps.get(selectedStepIndex);
        boolean hasTarget = (s.type == MacroStep.Type.TAP || s.type == MacroStep.Type.DOWN || s.type == MacroStep.Type.UP);
        if (!hasTarget) {
            targetPickBar.setVisibility(GONE);
            return;
        }
        targetPickBar.setVisibility(VISIBLE);

        TextView lbl = new TextView(getContext());
        lbl.setText("สลับจุดของขั้น #" + (selectedStepIndex + 1) + ":");
        lbl.setTextColor(0xFF94A3B8);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        lbl.setPadding(0, 0, dp(6), 0);
        targetPickBar.addView(lbl);

        for (TargetPoint tp : targets) {
            boolean cur = tp.id.equals(s.targetId);
            Button chip = pillBtn(tp.label, cur ? tp.color : 0xFF1A1D2B);
            chip.setOnClickListener(v -> {
                String prevTid = s.targetId;
                s.targetId = tp.id;
                rebuild();
                notifyChanged(prevTid);
            });
            LayoutParams clp = new LayoutParams(LayoutParams.WRAP_CONTENT, dp(24));
            clp.rightMargin = dp(5);
            targetPickBar.addView(chip, clp);
        }
    }

    private void attachStepDragAndTap(View group, int initialIdx) {
        group.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    dragStartIndex = initialIdx;
                    dragTargetIndex = initialIdx;
                    dragStartRawX = e.getRawX();
                    isDragging = false;
                    if (pendingDragStart != null) uiHandler.removeCallbacks(pendingDragStart);
                    pendingDragStart = () -> {
                        if (dragStartIndex < 0 || dragStartIndex >= stepViews.size()) return;
                        closeInlineInput();
                        isDragging = true;
                        selectedStepIndex = dragStartIndex;
                        dragViewWidth = Math.max(dp(34), v.getWidth());
                        dragStartScrollX = hsv.getScrollX();
                        dragOrigCenters = new float[stepViews.size()];
                        for (int i = 0; i < stepViews.size(); i++) {
                            View sv = stepViews.get(i);
                            dragOrigCenters[i] = sv.getLeft() + sv.getWidth() * 0.5f;
                        }
                        hsv.requestDisallowInterceptTouchEvent(true);
                        v.animate().scaleX(1.10f).scaleY(1.10f).alpha(0.90f).setDuration(80).start();
                        v.setElevation(dp(10));
                        tvHeaderHint.setText("  ·  กำลังลากขั้น #" + (dragStartIndex + 1) + " — ปล่อยเพื่อวาง");
                        tvHeaderHint.setTextColor(0xFF00D8FF);
                    };
                    uiHandler.postDelayed(pendingDragStart, 130L);
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - dragStartRawX;
                    if (!isDragging) {
                        if (Math.abs(dx) > dp(14)) {
                            if (pendingDragStart != null) {
                                uiHandler.removeCallbacks(pendingDragStart);
                                pendingDragStart = null;
                            }
                            return false;
                        }
                        return true;
                    }
                    hsv.requestDisallowInterceptTouchEvent(true);
                    float scrollDelta = hsv.getScrollX() - dragStartScrollX;
                    v.setTranslationX(dx + scrollDelta);

                    int[] hsvLoc = new int[2];
                    hsv.getLocationOnScreen(hsvLoc);
                    float relX = e.getRawX() - hsvLoc[0];
                    if (relX < dp(36)) hsv.scrollBy(-dp(10), 0);
                    else if (relX > hsv.getWidth() - dp(36)) hsv.scrollBy(dp(10), 0);

                    int nextTarget = computeDragTarget(dragStartIndex, dragOrigCenters[dragStartIndex] + dx + scrollDelta);
                    if (nextTarget != dragTargetIndex) {
                        dragTargetIndex = nextTarget;
                        animateSiblingsForTarget(dragStartIndex, dragTargetIndex, dragViewWidth);
                        tvHeaderHint.setText("  ·  ย้ายไปตำแหน่ง #" + (dragTargetIndex + 1) + " — ปล่อยเพื่อวาง");
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (pendingDragStart != null) {
                        uiHandler.removeCallbacks(pendingDragStart);
                        pendingDragStart = null;
                    }
                    hsv.requestDisallowInterceptTouchEvent(false);
                    tvHeaderHint.setText("  ·  แตะเลขเพื่อพิมพ์ · กดค้างลากสลับ");
                    tvHeaderHint.setTextColor(0xFF64748B);

                    if (isDragging) {
                        int from = dragStartIndex;
                        int to = dragTargetIndex;
                        isDragging = false;
                        dragStartIndex = -1;
                        dragTargetIndex = -1;
                        for (View sv : stepViews) {
                            sv.animate().cancel();
                            sv.setTranslationX(0f);
                            sv.setScaleX(1f);
                            sv.setScaleY(1f);
                            sv.setElevation(0f);
                            sv.setAlpha(1f);
                        }
                        if (from >= 0 && to >= 0 && from < steps.size() && to < steps.size() && from != to) {
                            MacroStep item = steps.remove(from);
                            steps.add(to, item);
                            selectedStepIndex = to;
                            rebuild();
                            notifyChanged(null);
                        } else {
                            rebuild();
                        }
                    } else if (e.getActionMasked() == MotionEvent.ACTION_UP && initialIdx < steps.size()) {
                        selectedStepIndex = initialIdx;
                        MacroStep cur = steps.get(initialIdx);
                        if (cur.type == MacroStep.Type.TAP || cur.type == MacroStep.Type.SLEEP) {
                            openInlineMsEditor(initialIdx, false);
                        } else {
                            closeInlineInput();
                            rebuild();
                        }
                    }
                    return true;
                }
            }
            return false;
        });
    }

    private int computeDragTarget(int fromIdx, float draggedCenterX) {
        if (dragOrigCenters == null || dragOrigCenters.length != stepViews.size()) return fromIdx;
        for (int i = 0; i < dragOrigCenters.length; i++) {
            if (i < fromIdx && draggedCenterX < dragOrigCenters[i]) return i;
        }
        for (int i = dragOrigCenters.length - 1; i > fromIdx; i--) {
            if (draggedCenterX > dragOrigCenters[i]) return i;
        }
        return fromIdx;
    }

    private void animateSiblingsForTarget(int fromIdx, int toIdx, float shiftPx) {
        for (int i = 0; i < stepViews.size(); i++) {
            if (i == fromIdx) continue;
            float tx = 0f;
            if (fromIdx < toIdx && i > fromIdx && i <= toIdx) tx = -shiftPx;
            else if (fromIdx > toIdx && i >= toIdx && i < fromIdx) tx = shiftPx;
            stepViews.get(i).animate().translationX(tx).setDuration(100).start();
        }
    }

    private void rebuildAddPicker() {
        addPickerBar.removeAllViews();
        addPickerBar.setVisibility(addMenuOpen ? VISIBLE : GONE);
        if (!addMenuOpen) return;

        LinearLayout rowTap = new LinearLayout(getContext());
        rowTap.setOrientation(HORIZONTAL);
        for (TargetPoint tp : targets) {
            Button b = pillBtn("+ คลิก [" + tp.label + "]", darken(tp.color));
            b.setOnClickListener(v -> appendTap(tp.id, 25L));
            LayoutParams lp = new LayoutParams(0, dp(28), 1f);
            lp.rightMargin = dp(4);
            rowTap.addView(b, lp);
        }
        addPickerBar.addView(rowTap);

        LinearLayout rowAdv = new LinearLayout(getContext());
        rowAdv.setOrientation(HORIZONTAL);
        LayoutParams r2Lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = dp(5);

        String defId = targets.size() > 1 ? targets.get(1).id : targets.get(0).id;
        Button bDown = pillBtn("+ กดค้าง ▼", 0xFF7F1D1D);
        bDown.setOnClickListener(v -> appendStep(MacroStep.down(defId)));
        Button bUp = pillBtn("+ ปล่อย ▲", 0xFF1E3A8A);
        bUp.setOnClickListener(v -> appendStep(MacroStep.up(defId)));
        Button bSleep = pillBtn("+ พัก (ms)", 0xFF334155);
        bSleep.setOnClickListener(v -> appendStep(MacroStep.sleep(10L)));

        LayoutParams w1 = new LayoutParams(0, dp(28), 1f);
        w1.rightMargin = dp(4);
        LayoutParams w2 = new LayoutParams(0, dp(28), 1f);
        w2.rightMargin = dp(4);
        LayoutParams w3 = new LayoutParams(0, dp(28), 1f);
        rowAdv.addView(bDown, w1);
        rowAdv.addView(bUp, w2);
        rowAdv.addView(bSleep, w3);
        addPickerBar.addView(rowAdv, r2Lp);
    }

    private View buildKeyBadge(String label, int accentColor, boolean isDown, boolean selected) {
        LinearLayout col = new LinearLayout(getContext());
        col.setOrientation(VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(dp(2), dp(1), dp(2), dp(1));

        TextView arrowTop = new TextView(getContext());
        arrowTop.setText(isDown ? " " : "▲");
        arrowTop.setTextColor(Color.WHITE);
        arrowTop.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
        arrowTop.setGravity(Gravity.CENTER);
        col.addView(arrowTop);

        TextView box = new TextView(getContext());
        box.setText(label);
        box.setTextColor(Color.WHITE);
        box.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        box.setTypeface(Typeface.DEFAULT_BOLD);
        box.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(5));
        bg.setColor(darken(accentColor));
        bg.setStroke(dp(selected ? 2 : 1), selected ? 0xFF00D8FF : accentColor);
        box.setBackground(bg);
        col.addView(box, new LayoutParams(dp(30), dp(30)));

        TextView arrowBot = new TextView(getContext());
        arrowBot.setText(isDown ? "▼" : " ");
        arrowBot.setTextColor(Color.WHITE);
        arrowBot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
        arrowBot.setGravity(Gravity.CENTER);
        col.addView(arrowBot);

        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(2);
        lp.rightMargin = dp(2);
        col.setLayoutParams(lp);
        return col;
    }

    private View buildDelayBox(long ms, boolean selected) {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(6), dp(3), dp(6), dp(3));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(7));
        bg.setColor(selected ? 0xFF132238 : 0x00000000);
        bg.setStroke(dp(selected ? 1 : 0), selected ? 0xFF00D8FF : 0x00000000);
        box.setBackground(bg);

        TextView tvNum = new TextView(getContext());
        tvNum.setText(String.valueOf(ms));
        tvNum.setTextColor(selected ? 0xFF00D8FF : Color.WHITE);
        tvNum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tvNum.setTypeface(Typeface.DEFAULT_BOLD);
        tvNum.setGravity(Gravity.CENTER);
        box.addView(tvNum);

        View line = new View(getContext());
        line.setBackgroundColor(selected ? 0xFF00D8FF : 0xAAFFFFFF);
        LayoutParams llp = new LayoutParams(dp(30), dp(1));
        llp.topMargin = dp(2);
        llp.bottomMargin = dp(2);
        box.addView(line, llp);

        TextView tvUnit = new TextView(getContext());
        tvUnit.setText("ms");
        tvUnit.setTextColor(selected ? 0xFFBAE6FD : 0xFF94A3B8);
        tvUnit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        tvUnit.setGravity(Gravity.CENTER);
        box.addView(tvUnit);

        LayoutParams blp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(1);
        blp.rightMargin = dp(1);
        box.setLayoutParams(blp);
        return box;
    }

    private static int darken(int color) {
        int r = Math.max(18, (Color.red(color) * 42) / 100);
        int g = Math.max(14, (Color.green(color) * 42) / 100);
        int b = Math.max(20, (Color.blue(color) * 42) / 100);
        return Color.rgb(r, g, b);
    }

    private Button pillBtn(String text, int bgColor) {
        Button b = new Button(getContext());
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setPadding(dp(8), 0, dp(8), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(7));
        bg.setColor(bgColor);
        b.setBackground(bg);
        return b;
    }

    private void notifyChanged(String orphanCandidateTargetId) {
        if (listener != null) listener.onStepsChanged(steps, orphanCandidateTargetId);
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private static class MouseIconView extends View {
        private final boolean isDown;
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bodyRect = new RectF();
        private final Path arrowPath = new Path();
        private final Path leftBtnPath = new Path();

        MouseIconView(Context ctx, boolean isDown) {
            super(ctx);
            this.isDown = isDown;
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setColor(Color.WHITE);
            strokePaint.setStrokeWidth(ctx.getResources().getDisplayMetrics().density * 1.5f);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(Color.WHITE);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float cx = w * 0.5f;
            float mw = w * 0.66f;
            float mh = h * 0.56f;
            float top = (h - mh) * 0.5f;
            float left = cx - mw * 0.5f;
            float right = cx + mw * 0.5f;
            float bottom = top + mh;
            float r = mw * 0.48f;

            bodyRect.set(left, top, right, bottom);
            leftBtnPath.reset();
            leftBtnPath.addRoundRect(new RectF(left, top, cx, top + mh * 0.44f),
                    new float[]{r, r, 0, 0, 0, 0, 0, 0}, Path.Direction.CW);
            canvas.drawPath(leftBtnPath, fillPaint);
            canvas.drawRoundRect(bodyRect, r, r, strokePaint);
            canvas.drawLine(cx, top, cx, top + mh * 0.44f, strokePaint);

            float aw = mw * 0.34f;
            float ah = h * 0.12f;
            arrowPath.reset();
            if (isDown) {
                float ay = bottom + h * 0.05f;
                arrowPath.moveTo(cx - aw, ay);
                arrowPath.lineTo(cx + aw, ay);
                arrowPath.lineTo(cx, ay + ah);
            } else {
                float ay = top - h * 0.05f;
                arrowPath.moveTo(cx - aw, ay);
                arrowPath.lineTo(cx + aw, ay);
                arrowPath.lineTo(cx, ay - ah);
            }
            arrowPath.close();
            canvas.drawPath(arrowPath, fillPaint);
        }
    }
}

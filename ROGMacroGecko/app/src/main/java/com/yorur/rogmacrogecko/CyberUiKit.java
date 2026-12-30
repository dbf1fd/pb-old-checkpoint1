package com.yorur.rogmacrogecko;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Custom Obsidian / Cyber-Glass UI Kit — replaces stock Android SeekBar, Switch, and Button
 * so every control in Trigger Studio has a unified, smooth iOS/ROG cyber aesthetic.
 */
final class CyberUiKit {
    static final int COL_CARD_BG = 0xE6110E1D;
    static final int COL_CARD_BORDER = 0xFF282044;
    static final int COL_TRACK_OFF = 0xFF1A152C;
    static final int COL_TRACK_BORDER = 0xFF352C57;
    static final int COL_VIOLET = 0xFF8B5CF6;
    static final int COL_MAGENTA = 0xFFEC4899;
    static final int COL_TEXT_PRIMARY = 0xFFF3F0FF;
    static final int COL_TEXT_MUTED = 0xFF9890B3;

    private CyberUiKit() {}

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static float dpf(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    static GradientDrawable cardBg(Context c, int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(dp(c, 1), stroke);
        return g;
    }

    static LinearLayout sectionCard(Context c, String title) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 10), dp(c, 8), dp(c, 10), dp(c, 9));
        card.setBackground(cardBg(c, COL_CARD_BG, COL_CARD_BORDER, 10));

        if (title != null && !title.isEmpty()) {
            TextView tv = new TextView(c);
            tv.setText(title);
            tv.setTextColor(0xFFA78BFA);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setLetterSpacing(0.08f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(c, 6);
            card.addView(tv, lp);
        }
        return card;
    }

    static TextView chipButton(Context c, String label, int bgColor, int strokeColor, int textColor) {
        TextView btn = new TextView(c);
        btn.setText(label);
        btn.setTextColor(textColor);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(c, 10), dp(c, 5), dp(c, 10), dp(c, 5));
        btn.setBackground(cardBg(c, bgColor, strokeColor, 8));
        return btn;
    }

    interface SliderListener {
        void onValue(int value, boolean finished);
    }

    interface ValueFormatter {
        String format(int value);
    }

    static LinearLayout sliderRow(
            Context c,
            String label,
            int min,
            int max,
            int initial,
            ValueFormatter formatter,
            SliderListener listener
    ) {
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvLbl = new TextView(c);
        tvLbl.setText(label);
        tvLbl.setTextColor(COL_TEXT_PRIMARY);
        tvLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tvLbl.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(tvLbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvVal = new TextView(c);
        tvVal.setText(formatter.format(initial));
        tvVal.setTextColor(0xFFE9D5FF);
        tvVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        tvVal.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tvVal.setPadding(dp(c, 7), dp(c, 2), dp(c, 7), dp(c, 2));
        tvVal.setBackground(cardBg(c, 0x338B5CF6, 0x668B5CF6, 6));
        head.addView(tvVal);

        wrap.addView(head, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        CyberSlider slider = new CyberSlider(c, min, max, initial, (val, finished) -> {
            tvVal.setText(formatter.format(val));
            if (listener != null) listener.onValue(val, finished);
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 26));
        slp.topMargin = dp(c, 2);
        wrap.addView(slider, slp);
        return wrap;
    }

    interface SwitchListener {
        void onToggle(boolean checked);
    }

    static LinearLayout switchRow(
            Context c,
            String title,
            String subtitle,
            boolean initialChecked,
            SwitchListener listener
    ) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 2), dp(c, 5), dp(c, 2), dp(c, 5));

        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView tvTitle = new TextView(c);
        tvTitle.setText(title);
        tvTitle.setTextColor(COL_TEXT_PRIMARY);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(tvTitle);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView tvSub = new TextView(c);
            tvSub.setText(subtitle);
            tvSub.setTextColor(COL_TEXT_MUTED);
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
            texts.addView(tvSub);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        CyberSwitch sw = new CyberSwitch(c, initialChecked, listener);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(dp(c, 42), dp(c, 22));
        swLp.leftMargin = dp(c, 10);
        row.addView(sw, swLp);

        row.setOnClickListener(v -> sw.toggleAnimated());
        return row;
    }

    /** Custom glowing gradient slider (zero stock Android SeekBar). */
    static final class CyberSlider extends View {
        private final int min;
        private final int max;
        private int value;
        private boolean dragging = false;
        private final SliderListener listener;

        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private final RectF fillRect = new RectF();

        CyberSlider(Context c, int min, int max, int initial, SliderListener listener) {
            super(c);
            this.min = min;
            this.max = Math.max(min + 1, max);
            this.value = Math.max(min, Math.min(this.max, initial));
            this.listener = listener;

            trackPaint.setColor(COL_TRACK_OFF);
            borderPaint.setColor(COL_TRACK_BORDER);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(dpf(c, 1f));

            haloPaint.setColor(0x44A855F7);
            thumbPaint.setColor(Color.WHITE);
            thumbRingPaint.setColor(COL_VIOLET);
            thumbRingPaint.setStyle(Paint.Style.STROKE);
            thumbRingPaint.setStrokeWidth(dpf(c, 2f));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float pad = dpf(getContext(), 10f);
            float cy = h * 0.5f;
            float th = dpf(getContext(), 5f);
            float tr = th * 0.5f;

            float left = pad;
            float right = Math.max(left + 1f, w - pad);
            trackRect.set(left, cy - tr, right, cy + tr);
            canvas.drawRoundRect(trackRect, tr, tr, trackPaint);
            canvas.drawRoundRect(trackRect, tr, tr, borderPaint);

            float frac = (float) (value - min) / (float) (max - min);
            float thumbX = left + frac * (right - left);

            fillRect.set(left, cy - tr, Math.max(left + th, thumbX), cy + tr);
            fillPaint.setShader(new LinearGradient(left, cy, right, cy, COL_VIOLET, COL_MAGENTA, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(fillRect, tr, tr, fillPaint);

            float haloR = dpf(getContext(), dragging ? 11f : 8.5f);
            float thumbR = dpf(getContext(), dragging ? 6.5f : 5.5f);
            canvas.drawCircle(thumbX, cy, haloR, haloPaint);
            canvas.drawCircle(thumbX, cy, thumbR, thumbPaint);
            canvas.drawCircle(thumbX, cy, thumbR, thumbRingPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                dragging = true;
                updateFromX(e.getX(), false);
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                updateFromX(e.getX(), true);
                invalidate();
                return true;
            }
            return super.onTouchEvent(e);
        }

        private void updateFromX(float x, boolean finished) {
            float pad = dpf(getContext(), 10f);
            float span = Math.max(1f, getWidth() - pad * 2f);
            float frac = Math.max(0f, Math.min(1f, (x - pad) / span));
            int next = min + Math.round(frac * (max - min));
            if (next != value || finished) {
                value = next;
                invalidate();
                if (listener != null) listener.onValue(value, finished);
            }
        }
    }

    /** Custom smooth animated iOS/ROG pill switch (zero stock Android Switch). */
    static final class CyberSwitch extends View {
        private boolean checked;
        private float animFrac;
        private ValueAnimator animator;
        private final SwitchListener listener;

        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();

        CyberSwitch(Context c, boolean initialChecked, SwitchListener listener) {
            super(c);
            this.checked = initialChecked;
            this.animFrac = initialChecked ? 1f : 0f;
            this.listener = listener;
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(dpf(c, 1f));
            setOnClickListener(v -> toggleAnimated());
        }

        void toggleAnimated() {
            checked = !checked;
            if (animator != null) animator.cancel();
            animator = ValueAnimator.ofFloat(animFrac, checked ? 1f : 0f);
            animator.setDuration(150);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> {
                animFrac = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
            if (listener != null) listener.onToggle(checked);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float inset = dpf(getContext(), 1f);
            float r = (h - inset * 2f) * 0.5f;
            trackRect.set(inset, inset, w - inset, h - inset);

            if (animFrac > 0.05f) {
                trackPaint.setShader(new LinearGradient(0, 0, w, h, COL_VIOLET, COL_MAGENTA, Shader.TileMode.CLAMP));
                trackPaint.setAlpha(Math.round(80 + 175 * animFrac));
                canvas.drawRoundRect(trackRect, r, r, trackPaint);
                trackPaint.setShader(null);
                trackPaint.setAlpha(255);
            } else {
                trackPaint.setShader(null);
                trackPaint.setColor(COL_TRACK_OFF);
                canvas.drawRoundRect(trackRect, r, r, trackPaint);
            }

            borderPaint.setColor(animFrac > 0.5f ? 0x88E879F9 : COL_TRACK_BORDER);
            canvas.drawRoundRect(trackRect, r, r, borderPaint);

            float thumbPad = dpf(getContext(), 3f);
            float thumbR = (h - thumbPad * 2f) * 0.5f;
            float cx = thumbPad + thumbR + animFrac * (w - (thumbPad + thumbR) * 2f);
            float cy = h * 0.5f;

            thumbPaint.setColor(animFrac > 0.5f ? Color.WHITE : 0xFFCBD5E1);
            canvas.drawCircle(cx, cy, thumbR, thumbPaint);
        }
    }
}

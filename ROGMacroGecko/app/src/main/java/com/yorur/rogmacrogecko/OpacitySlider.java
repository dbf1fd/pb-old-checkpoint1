package com.yorur.rogmacrogecko;

import android.widget.LinearLayout;

final class OpacitySlider {
    private static final int MIN_PERCENT = 5;

    interface Listener {
        void onChanged(float alpha);
    }

    private OpacitySlider() {}

    static float clamp(float alpha) {
        if (Float.isNaN(alpha)) return 1f;
        return Math.max(MIN_PERCENT / 100f, Math.min(1f, alpha));
    }

    static void addTo(LinearLayout parent, String name, float alpha, Listener listener) {
        int percent = Math.round(clamp(alpha) * 100f);
        LinearLayout row = CyberUiKit.sliderRow(
                parent.getContext(),
                name,
                MIN_PERCENT,
                100,
                percent,
                v -> v + "%",
                (val, finished) -> {
                    if (listener != null) listener.onChanged(val / 100f);
                }
        );
        parent.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }
}

package com.yorur.pbstealthgecko.marcro;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.IntConsumer;

/** RGB picker dialog (same role as ColorPickerVC.swift). */
public final class ColorPicker {
    private ColorPicker() {}

    public static void show(Context ctx, String title, int current, IntConsumer onSave) {
        final int[] rgb = {(current >> 16) & 0xFF, (current >> 8) & 0xFF, current & 0xFF};
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * ctx.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        box.setBackgroundColor(0xFF161A24);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(16f);
        box.addView(t);

        View preview = new View(ctx);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.round(48 * ctx.getResources().getDisplayMetrics().density));
        plp.topMargin = pad / 2;
        box.addView(preview, plp);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(8 * ctx.getResources().getDisplayMetrics().density);
        preview.setBackground(bg);

        final Runnable paint = () -> bg.setColor(Color.rgb(rgb[0], rgb[1], rgb[2]));
        paint.run();

        String[] names = {"แดง", "เขียว", "น้ำเงิน"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView lbl = new TextView(ctx);
            lbl.setText(names[i]);
            lbl.setTextColor(Color.WHITE);
            lbl.setTextSize(13f);
            box.addView(lbl);
            SeekBar sb = new SeekBar(ctx);
            sb.setMax(255);
            sb.setProgress(rgb[i]);
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                    rgb[idx] = p;
                    paint.run();
                }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            box.addView(sb);
        }

        new AlertDialog.Builder(ctx)
                .setView(box)
                .setPositiveButton("ตกลง", (d, w) -> {
                    int c = (0xFF << 24) | (rgb[0] << 16) | (rgb[1] << 8) | rgb[2];
                    onSave.accept(c);
                })
                .setNegativeButton("ปิด", null)
                .show();
    }
}

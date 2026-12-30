package com.yorur.rogmacrogecko;

import android.content.Context;
import android.graphics.ImageDecoder;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.widget.ImageView;

import java.io.InputStream;

/**
 * Lightweight native GIF VFX player for Android 9+ (AnimatedImageDrawable via ImageDecoder on RenderThread)
 * with graceful fallback on Android 7-8. Ensures zero CPU/GPU overhead when stopped or paused.
 */
public final class GifVfxHelper {
    private GifVfxHelper() {}

    public static void bindAssetGif(Context ctx, ImageView target, String assetFileName, boolean autoStart) {
        if (ctx == null || target == null || assetFileName == null) return;
        stop(target);
        String assetPath = "vfx/" + assetFileName;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                ImageDecoder.Source src = ImageDecoder.createSource(ctx.getAssets(), assetPath);
                Drawable d = ImageDecoder.decodeDrawable(src);
                if (d instanceof AnimatedImageDrawable) {
                    ((AnimatedImageDrawable) d).setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                }
                target.setImageDrawable(d);
                if (autoStart && d instanceof Animatable) {
                    ((Animatable) d).start();
                }
                return;
            } catch (Exception ignored) {
            }
        }
        // Fallback for API 24-27: decode static first frame safely
        try (InputStream is = ctx.getAssets().open(assetPath)) {
            Drawable d = Drawable.createFromStream(is, assetPath);
            target.setImageDrawable(d);
        } catch (Exception ignored) {
        }
    }

    public static void start(ImageView target) {
        if (target == null) return;
        Drawable d = target.getDrawable();
        if (d instanceof Animatable) {
            Animatable a = (Animatable) d;
            if (!a.isRunning()) a.start();
        }
    }

    public static void stop(ImageView target) {
        if (target == null) return;
        Drawable d = target.getDrawable();
        if (d instanceof Animatable) {
            Animatable a = (Animatable) d;
            if (a.isRunning()) a.stop();
        }
    }
}

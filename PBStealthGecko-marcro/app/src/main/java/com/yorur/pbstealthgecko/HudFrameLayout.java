package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Canvas;
import android.widget.FrameLayout;

/** FrameLayout that draws the glowing cut-corner HUD panel behind its children. */
public class HudFrameLayout extends FrameLayout {
    private boolean focused;
    private float cutDp = -1f;
    private boolean diamonds = true;

    public HudFrameLayout(Context context) {
        super(context);
        setWillNotDraw(false);
    }

    public void setFocusedStyle(boolean value) {
        if (focused != value) {
            focused = value;
            invalidate();
        }
    }

    public void setCutDp(float value) {
        cutDp = value;
        invalidate();
    }

    public void setDiamonds(boolean value) {
        diamonds = value;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        HudUi.drawHudFrame(canvas, getWidth(), getHeight(),
                getResources().getDisplayMetrics().density, focused, cutDp, diamonds);
    }
}

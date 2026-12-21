package com.yorur.pbstealthgecko;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/** Shared Canvas drawing helpers for the GAME PANEL style shell. */
public final class HudUi {
    public static final int BG = 0xFF020812;
    public static final int CYAN = 0xFF00E5FF;
    public static final int BRIGHT = 0xFF7CF7FF;
    public static final int TEXT = 0xFFEAF8FF;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int MUTED = 0xFF8CB4CC;
    public static final int SUB = 0xFF93B8CE;
    public static final int ICON = 0xFF2CDBFF;
    public static final int DANGER = 0xFFFF5D6C;

    private HudUi() {
    }

    public static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    public static int dpi(Context c, float v) {
        return Math.round(dp(c, v));
    }

    public static Path cutPath(RectF r, float cut) {
        float c = Math.max(0f, Math.min(cut, Math.min(r.width(), r.height()) * 0.35f));
        Path p = new Path();
        p.moveTo(r.left + c, r.top);
        p.lineTo(r.right - c, r.top);
        p.lineTo(r.right, r.top + c);
        p.lineTo(r.right, r.bottom - c);
        p.lineTo(r.right - c, r.bottom);
        p.lineTo(r.left + c, r.bottom);
        p.lineTo(r.left, r.bottom - c);
        p.lineTo(r.left, r.top + c);
        p.close();
        return p;
    }

    public static Path roundedPath(RectF r, float radius) {
        Path p = new Path();
        float rad = Math.min(radius, Math.min(r.width(), r.height()) / 2f);
        p.addRoundRect(r, rad, rad, Path.Direction.CW);
        return p;
    }

    public static void neonStroke(Canvas canvas, Path path, int coreColor, float coreWidth,
                                  float glow, int glowColor) {
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeJoin(Paint.Join.MITER);
        pt.setStrokeCap(Paint.Cap.BUTT);
        int r = Color.red(glowColor);
        int g = Color.green(glowColor);
        int b = Color.blue(glowColor);
        pt.setColor(Color.argb(34, r, g, b));
        pt.setStrokeWidth(coreWidth + glow * 2.4f);
        canvas.drawPath(path, pt);
        pt.setColor(Color.argb(72, r, g, b));
        pt.setStrokeWidth(coreWidth + glow * 1.35f);
        canvas.drawPath(path, pt);
        pt.setColor(Color.argb(138, r, g, b));
        pt.setStrokeWidth(coreWidth + glow * 0.65f);
        canvas.drawPath(path, pt);
        pt.setColor(coreColor);
        pt.setStrokeWidth(coreWidth);
        canvas.drawPath(path, pt);
    }

    public static void drawHudFrame(Canvas canvas, float width, float height, float density, boolean focused) {
        drawHudFrame(canvas, width, height, density, focused, -1f, true);
    }

    public static void drawHudFrame(Canvas canvas, float width, float height, float density,
                                    boolean focused, float cutDp, boolean diamonds) {
        if (width <= 0 || height <= 0) return;
        float minD = Math.min(width, height);
        float cut = cutDp > 0 ? cutDp * density
                : Math.max(10f * density, Math.min(minD * 0.065f, 28f * density));
        cut = Math.min(cut, minD * 0.32f);
        RectF bounds = new RectF(0, 0, width, height);
        Path p = cutPath(bounds, cut);

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(0, 0, 0, height,
                new int[]{0xF20A1E38, 0xF207172C, 0xF8030C19},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(p, fill);

        canvas.save();
        canvas.clipPath(p);
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setShader(new RadialGradient(width / 2f, height * 0.12f,
                Math.max(width * 0.58f, 90f * density),
                0x300096FF, 0x00000000, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, glow);

        Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheen.setStyle(Paint.Style.STROKE);
        sheen.setStrokeWidth(1f);
        sheen.setColor(0x1249CBFF);
        float step = Math.max(24f * density, width * 0.06f);
        for (float x = -height; x < width; x += step) {
            canvas.drawLine(x, 0, x + height * 0.55f, height, sheen);
        }
        canvas.restore();

        float inset = 5f * density;
        if (width > inset * 4 && height > inset * 4) {
            Path inner = cutPath(new RectF(inset, inset, width - inset, height - inset),
                    Math.max(3f * density, cut - inset * 0.55f));
            Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG);
            ip.setStyle(Paint.Style.STROKE);
            ip.setStrokeWidth(1.1f * density);
            ip.setColor(0x8600C8FF);
            canvas.drawPath(inner, ip);
        }

        neonStroke(canvas, p,
                focused ? 0xFFD4FDFF : 0xFFC6FCFF,
                (focused ? 2.4f : 1.9f) * density,
                4.8f * density,
                0xFF00D8FF);

        if (diamonds) {
            Paint dpaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            dpaint.setColor(0xFFB5FBFF);
            dpaint.setStrokeWidth(2f * density);
            float d = 2.7f * density;
            for (float cy : new float[]{0f, height}) {
                canvas.save();
                canvas.translate(width / 2f, cy);
                canvas.rotate(45f);
                canvas.drawRect(-d, -d, d, d, dpaint);
                canvas.restore();
            }
        }
    }

    public static void drawRowSurface(Canvas canvas, RectF bounds, float density, boolean pressed) {
        Path p = roundedPath(bounds, 11f * density);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        int top = pressed ? 0xF00E355B : 0xEB0A213A;
        int bottom = pressed ? 0xF0092747 : 0xE6051120;
        fill.setShader(new LinearGradient(0, bounds.top, 0, bounds.bottom,
                new int[]{top, bottom}, null, Shader.TileMode.CLAMP));
        canvas.drawPath(p, fill);
        neonStroke(canvas, p, 0xD918CCF2, 1.5f * density, 3.2f * density, 0xFF00B4FF);
    }

    public static void drawToggle(Canvas canvas, float x, float y, float density, boolean on) {
        RectF r = new RectF(x, y, x + 58f * density, y + 30f * density);
        Path p = roundedPath(r, 15f * density);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (on) {
            fill.setShader(new LinearGradient(x, 0, r.right, 0,
                    new int[]{0xFF00A7FF, 0xFF63F6FF}, null, Shader.TileMode.CLAMP));
        } else {
            fill.setShader(new LinearGradient(x, 0, r.right, 0,
                    new int[]{0xFF0D2338, 0xFF16344D}, null, Shader.TileMode.CLAMP));
        }
        canvas.drawPath(p, fill);
        if (on) neonStroke(canvas, p, 0xFFB8FCFF, 1.4f * density, 3.5f * density, 0xFF38E8FF);
        else {
            Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeWidth(1.3f * density);
            st.setColor(0x9900C8FF);
            canvas.drawPath(p, st);
        }
        float kx = on ? r.right - 15f * density : x + 15f * density;
        float ky = y + 15f * density;
        Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
        knob.setColor(0x55000000);
        canvas.drawCircle(kx, ky + 1.2f * density, 12.2f * density, knob);
        knob.setColor(WHITE);
        canvas.drawCircle(kx, ky, 12f * density, knob);
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.1f * density);
        ring.setColor(on ? 0x7300AADC : 0x8CFFFFFF);
        canvas.drawCircle(kx, ky, 9.4f * density, ring);
    }

    public static Path iconPath(String name) {
        Path p = new Path();
        if (name == null) name = "diamond";
        switch (name) {
            case "key":
                p.addCircle(-5.5f, 0f, 3.9f, Path.Direction.CW);
                p.moveTo(-1.6f, 0f); p.lineTo(9.6f, 0f);
                p.moveTo(5f, 0f); p.lineTo(5f, 3.8f);
                p.moveTo(8.6f, 0f); p.lineTo(8.6f, 3.3f);
                break;
            case "rocket": {
                p.moveTo(-8f, -4.6f); p.lineTo(2f, -4.6f);
                p.quadTo(9.5f, 0f, 2f, 4.6f);
                p.lineTo(-8f, 4.6f); p.close();
                p.addCircle(-1.3f, 0f, 2.3f, Path.Direction.CW);
                p.moveTo(-8f, -4.6f); p.lineTo(-11.6f, -8f); p.lineTo(-11.6f, -3.4f);
                p.moveTo(-8f, 4.6f); p.lineTo(-11.6f, 8f); p.lineTo(-11.6f, 3.4f);
                p.moveTo(-10.8f, 0f); p.lineTo(-14.5f, 0f);
                Matrix m = new Matrix();
                m.setRotate(-45f);
                p.transform(m);
                break;
            }
            case "trash":
                p.moveTo(-9f, -7f); p.lineTo(9f, -7f);
                p.moveTo(-4f, -7f); p.lineTo(-4f, -10f); p.lineTo(4f, -10f); p.lineTo(4f, -7f);
                p.moveTo(-6.6f, -7f); p.lineTo(-5.2f, 9.2f); p.lineTo(5.2f, 9.2f); p.lineTo(6.6f, -7f);
                p.moveTo(-2.2f, -2.8f); p.lineTo(-2.2f, 5.2f);
                p.moveTo(2.2f, -2.8f); p.lineTo(2.2f, 5.2f);
                break;
            case "monitor":
                p.addRoundRect(new RectF(-9f, -8.4f, 9f, 4f), 2.4f, 2.4f, Path.Direction.CW);
                p.moveTo(0f, 4f); p.lineTo(0f, 8.4f);
                p.moveTo(-6.4f, 9f); p.lineTo(6.4f, 9f);
                break;
            case "exit":
                p.moveTo(-2f, -9f); p.lineTo(-9f, -9f); p.lineTo(-9f, 9f); p.lineTo(-2f, 9f);
                p.moveTo(-4f, 0f); p.lineTo(9f, 0f);
                p.moveTo(4f, -5f); p.lineTo(9f, 0f); p.lineTo(4f, 5f);
                break;
            case "power":
                p.arcTo(new RectF(-8f, -7f, 8f, 9f), -56f, 292f, true);
                p.moveTo(0f, -10.5f); p.lineTo(0f, -1f);
                break;
            case "menu":
                p.moveTo(-9f, -6.4f); p.lineTo(9f, -6.4f);
                p.moveTo(-9f, 0f); p.lineTo(9f, 0f);
                p.moveTo(-9f, 6.4f); p.lineTo(9f, 6.4f);
                break;
            case "back":
                p.moveTo(3f, -7f); p.lineTo(-4f, 0f); p.lineTo(3f, 7f);
                break;
            case "chevron":
                p.moveTo(-3f, -7f); p.lineTo(4f, 0f); p.lineTo(-3f, 7f);
                break;
            case "close":
                p.moveTo(-7.5f, -7.5f); p.lineTo(7.5f, 7.5f);
                p.moveTo(7.5f, -7.5f); p.lineTo(-7.5f, 7.5f);
                break;
            case "target":
                p.addCircle(0f, 0f, 7f, Path.Direction.CW);
                p.moveTo(-10.5f, 0f); p.lineTo(-4f, 0f);
                p.moveTo(4f, 0f); p.lineTo(10.5f, 0f);
                p.moveTo(0f, -10.5f); p.lineTo(0f, -4f);
                p.moveTo(0f, 4f); p.lineTo(0f, 10.5f);
                p.addCircle(0f, 0f, 1.3f, Path.Direction.CW);
                break;
            case "team":
                p.addCircle(-4.2f, -3.5f, 2.8f, Path.Direction.CW);
                p.addCircle(4.2f, -3.5f, 2.8f, Path.Direction.CW);
                p.moveTo(-9f, 7.5f); p.quadTo(-8.8f, 1.5f, -4.2f, 1.5f);
                p.quadTo(-0.4f, 1.5f, -0.2f, 6f);
                p.moveTo(9f, 7.5f); p.quadTo(8.8f, 1.5f, 4.2f, 1.5f);
                p.quadTo(0.4f, 1.5f, 0.2f, 6f);
                break;
            case "screen":
                p.addRoundRect(new RectF(-9f, -7f, 9f, 7f), 2f, 2f, Path.Direction.CW);
                p.moveTo(-5f, 3f); p.lineTo(-5f, -3f);
                p.moveTo(0f, 3f); p.lineTo(0f, -1f);
                break;
            case "range":
                p.moveTo(-10f, 0f); p.lineTo(10f, 0f);
                p.moveTo(-6f, -4f); p.lineTo(-10f, 0f); p.lineTo(-6f, 4f);
                p.moveTo(6f, -4f); p.lineTo(10f, 0f); p.lineTo(6f, 4f);
                break;
            case "box":
                p.addRect(-8f, -8f, 8f, 8f, Path.Direction.CW);
                p.moveTo(-8f, -3f); p.lineTo(-8f, -8f); p.lineTo(-3f, -8f);
                p.moveTo(8f, 3f); p.lineTo(8f, 8f); p.lineTo(3f, 8f);
                break;
            case "hp": {
                p.moveTo(0f, 8f);
                p.cubicTo(-10f, 1f, -8f, -8f, -3f, -7f);
                p.quadTo(0f, -6.5f, 0f, -3.5f);
                p.quadTo(0f, -6.5f, 3f, -7f);
                p.cubicTo(8f, -8f, 10f, 1f, 0f, 8f);
                break;
            }
            case "name":
                p.moveTo(-9f, -5f); p.lineTo(2f, -5f); p.lineTo(9f, 0f); p.lineTo(2f, 5f); p.lineTo(-9f, 5f); p.close();
                p.addCircle(-4f, 0f, 1.6f, Path.Direction.CW);
                break;
            case "dist":
                p.moveTo(-9f, 6f); p.lineTo(9f, -6f);
                p.moveTo(-9f, 6f); p.lineTo(-3f, 6f); p.lineTo(-9f, 6f); p.lineTo(-9f, 0f);
                p.moveTo(9f, -6f); p.lineTo(3f, -6f); p.lineTo(9f, -6f); p.lineTo(9f, 0f);
                break;
            case "status":
                p.addRoundRect(new RectF(-10f, -7f, 10f, 7f), 3f, 3f, Path.Direction.CW);
                p.moveTo(-5f, 0f); p.lineTo(-2f, 0f);
                p.moveTo(0f, 0f); p.lineTo(5f, 0f);
                break;
            case "skeleton":
                p.addCircle(0f, -7.3f, 2.3f, Path.Direction.CW);
                p.moveTo(0f, -5f); p.lineTo(0f, 3f);
                p.moveTo(-6f, -1.5f); p.lineTo(6f, -1.5f);
                p.moveTo(-4.5f, 1f); p.lineTo(0f, -1.5f); p.lineTo(4.5f, 1f);
                p.moveTo(0f, 3f); p.lineTo(-5f, 9.5f);
                p.moveTo(0f, 3f); p.lineTo(5f, 9.5f);
                break;
            case "reset":
                p.addArc(new RectF(-8f, -8f, 8f, 8f), -55f, 300f);
                p.moveTo(3f, -9f); p.lineTo(8f, -5f); p.lineTo(3f, -2f);
                break;
            case "palette":
                p.addCircle(0f, 0f, 8.5f, Path.Direction.CW);
                p.addCircle(-3.5f, -2f, 1.1f, Path.Direction.CW);
                p.addCircle(1f, -4.2f, 1.1f, Path.Direction.CW);
                p.addCircle(4.2f, -0.3f, 1.1f, Path.Direction.CW);
                p.addCircle(1.5f, 4f, 1.1f, Path.Direction.CW);
                break;
            case "diamond":
            default:
                p.moveTo(0f, -8f); p.lineTo(8f, 0f); p.lineTo(0f, 8f); p.lineTo(-8f, 0f); p.close();
                break;
        }
        return p;
    }

    public static void drawIcon(Canvas canvas, String name, float cx, float cy, float sizePx, int color) {
        Path p = iconPath(name);
        float s = sizePx / 24f;
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(s, s);
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(2f);
        pt.setStrokeCap(Paint.Cap.ROUND);
        pt.setStrokeJoin(Paint.Join.ROUND);
        int a = Color.alpha(color);
        pt.setColor(Color.argb(Math.max(16, a / 5), Color.red(color), Color.green(color), Color.blue(color)));
        pt.setStrokeWidth(5.5f);
        canvas.drawPath(p, pt);
        pt.setStrokeWidth(2f);
        pt.setColor(color);
        canvas.drawPath(p, pt);
        canvas.restore();
    }

    public static Typeface brandTypeface() {
        return Typeface.create("sans-serif-black", Typeface.BOLD_ITALIC);
    }

    public static float drawBrand(Canvas canvas, float x, float cy, float sizePx, boolean alignLeft) {
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setTypeface(brandTypeface());
        pt.setTextSize(sizePx);
        pt.setTextAlign(Paint.Align.LEFT);
        pt.setFakeBoldText(true);
        float wG = pt.measureText("GAME ");
        float wP = pt.measureText("PANEL");
        float total = wG + wP;
        float drawX = alignLeft ? x : x - total / 2f;
        pt.setShadowLayer(sizePx * 0.22f, 0, 0, 0xD900D8FF);
        pt.setColor(0xFFF2FEFF);
        canvas.drawText("GAME ", drawX, cy, pt);
        pt.clearShadowLayer();
        pt.setShader(new LinearGradient(0, cy - sizePx * 0.5f, 0, cy + sizePx * 0.5f,
                new int[]{0xFFEFFEFF, 0xFF66ECFF, 0xFF0099FF},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
        pt.setColor(0xFFFFFFFF);
        canvas.drawText("PANEL", drawX + wG, cy, pt);
        return total;
    }

    public static float drawLabelWithLines(Canvas canvas, float cx, float cy, String text, float sizePx,
                                           float spacingPx, float lineLen, float gap, int color) {
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        pt.setTextSize(sizePx);
        pt.setLetterSpacing(spacingPx / sizePx);
        pt.setTextAlign(Paint.Align.CENTER);
        float tw = pt.measureText(text);
        Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG);
        ln.setStyle(Paint.Style.STROKE);
        ln.setStrokeWidth(Math.max(1f, sizePx * 0.09f));
        ln.setColor(0x9EA0E1F5);
        canvas.drawLine(cx - tw / 2f - gap - lineLen, cy, cx - tw / 2f - gap, cy, ln);
        canvas.drawLine(cx + tw / 2f + gap, cy, cx + tw / 2f + gap + lineLen, cy, ln);
        pt.setColor(color);
        pt.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(text, cx - tw / 2f, cy - (pt.descent() + pt.ascent()) / 2f, pt);
        return tw;
    }

    public static void drawDiamondDivider(Canvas canvas, float cx, float cy, float density) {
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setStyle(Paint.Style.STROKE);
        pt.setStrokeWidth(1.2f * density);
        pt.setColor(0x9E78E6FF);
        float len = 96f * density;
        canvas.drawLine(cx - len, cy, cx - 14f * density, cy, pt);
        canvas.drawLine(cx + 14f * density, cy, cx + len, cy, pt);
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(45f);
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setColor(0xFF45E6FF);
        float d = 4.2f * density;
        canvas.drawRect(-d, -d, d, d, f);
        canvas.restore();
    }

    public static void drawWings(Canvas canvas, Bitmap logo, RectF dst) {
        if (logo == null) return;
        float scale = Math.min(dst.width() / logo.getWidth(), dst.height() / logo.getHeight());
        float dw = logo.getWidth() * scale;
        float dh = logo.getHeight() * scale;
        float left = dst.left + (dst.width() - dw) / 2f;
        float top = dst.top + (dst.height() - dh) / 2f;
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        pt.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        canvas.drawBitmap(logo, null, new RectF(left, top, left + dw, top + dh), pt);
    }

    public static Paint textPaint(float sizePx, int color, boolean bold) {
        Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        pt.setTypeface(Typeface.create(bold ? "sans-serif" : "sans-serif-light", bold ? Typeface.BOLD : Typeface.NORMAL));
        pt.setTextSize(sizePx);
        pt.setColor(color);
        return pt;
    }
}

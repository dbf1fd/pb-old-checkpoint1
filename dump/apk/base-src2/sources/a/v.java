package a;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/* loaded from: classes.dex */
public final class v extends View {

    /* renamed from: a, reason: collision with root package name */
    public boolean f27a;
    public final Paint b;
    public final Paint c;
    public final Paint d;
    public final RectF e;
    public final float f;

    public v(Context context, boolean z) {
        super(context);
        this.b = new Paint(1);
        Paint paint = new Paint(1);
        this.c = paint;
        this.d = new Paint(1);
        this.e = new RectF();
        this.f27a = z;
        float f = context.getResources().getDisplayMetrics().density;
        this.f = f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(f * 1.2f);
        paint.setColor(-12102295);
    }

    @Override // android.view.View
    public final void onDraw(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        float f = 0.5f * height;
        float f2 = this.f;
        float f3 = 1.0f * f2;
        RectF rectF = this.e;
        rectF.set(f3, f3, width - f3, height - f3);
        boolean z = this.f27a;
        Paint paint = this.d;
        Paint paint2 = this.b;
        if (z) {
            paint2.setColor(-15681151);
            canvas.drawRoundRect(rectF, f, f, paint2);
            paint.setColor(-1);
            canvas.drawCircle(width - f, f, f - (f2 * 3.0f), paint);
            return;
        }
        paint2.setColor(-14274238);
        canvas.drawRoundRect(rectF, f, f, paint2);
        canvas.drawRoundRect(rectF, f, f, this.c);
        paint.setColor(-3418655);
        canvas.drawCircle(f, f, f - (f2 * 3.5f), paint);
    }

    @Override // android.view.View
    public final void onMeasure(int i, int i2) {
        float f = this.f;
        setMeasuredDimension(Math.round(40.0f * f), Math.round(f * 22.0f));
    }
}

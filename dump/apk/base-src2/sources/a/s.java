package a;

import android.widget.SeekBar;
import android.widget.TextView;

/* loaded from: classes.dex */
public final class s implements SeekBar.OnSeekBarChangeListener {

    /* renamed from: a, reason: collision with root package name */
    public final /* synthetic */ int f26a;
    public final /* synthetic */ TextView b;
    public final /* synthetic */ u c;
    public final /* synthetic */ w d;

    public s(w wVar, int i, TextView textView, n nVar) {
        this.d = wVar;
        this.f26a = i;
        this.b = textView;
        this.c = nVar;
    }

    @Override // android.widget.SeekBar.OnSeekBarChangeListener
    public final void onProgressChanged(SeekBar seekBar, int i, boolean z) {
        int i2 = this.f26a + i;
        this.b.setText(String.valueOf(i2));
        ((n) this.c).a(i2);
        this.d.c.invalidate();
    }

    @Override // android.widget.SeekBar.OnSeekBarChangeListener
    public final void onStartTrackingTouch(SeekBar seekBar) {
    }

    @Override // android.widget.SeekBar.OnSeekBarChangeListener
    public final void onStopTrackingTouch(SeekBar seekBar) {
        w wVar = this.d;
        wVar.b.a(wVar.f28a);
    }
}

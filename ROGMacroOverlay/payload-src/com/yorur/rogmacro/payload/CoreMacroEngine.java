package com.yorur.rogmacro.payload;

/**
 * RAM-Only Zero-Payload Core Engine for ROGMacroOverlay (NEVER embedded in APK).
 * Delivered via POST /api/v1/payload/android-macro after license activation and loaded
 * strictly into memory via InMemoryDexClassLoader.
 */
public final class CoreMacroEngine {
    public int version() {
        return 130;
    }

    public boolean canExecute(int stepCount, boolean enabled, boolean masterGate) {
        return enabled && masterGate && stepCount > 0;
    }

    public float[] computeTapPoint(float nx, float ny, int screenW, int screenH) {
        float x = Math.max(1f, Math.min(screenW - 1f, nx * screenW));
        float y = Math.max(1f, Math.min(screenH - 1f, ny * screenH));
        return new float[]{ x, y };
    }

    public long computeSliceMs(long remainingMs, long maxSliceMs) {
        if (remainingMs <= 0L) return 1L;
        return Math.min(remainingMs, Math.max(1L, maxSliceMs));
    }
}

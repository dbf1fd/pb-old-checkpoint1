package com.yorur.rogmacrogecko;

import android.os.Build;
import android.util.Base64;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import dalvik.system.InMemoryDexClassLoader;

/**
 * RAM-only Zero-Payload runtime loader for ROGMacroOverlay.
 * Loads CoreMacroEngine DEX strictly into memory via InMemoryDexClassLoader (never written to disk)
 * and holds server-delivered default ROG1 profiles.
 */
public final class PayloadRuntime {
    private static final String TAG = "ROGMacroPayload";
    private static final String ENGINE_CLASS = "com.yorur.rogmacro.payload.CoreMacroEngine";

    public static final class DefaultPreset {
        public final String label;
        public final String code;

        public DefaultPreset(String label, String code) {
            this.label = label == null ? "" : label;
            this.code = code == null ? "" : code;
        }
    }

    private static volatile Object engineInstance;
    private static volatile Method mVersion;
    private static volatile Method mCanExecute;
    private static volatile Method mComputeTapPoint;
    private static volatile Method mComputeSliceMs;
    private static volatile int engineVersion;
    private static volatile List<DefaultPreset> defaultPresets = Collections.emptyList();

    private PayloadRuntime() {}

    public static synchronized boolean loadFromJson(JSONObject payload) {
        if (payload == null) return false;
        try {
            String dexB64 = payload.optString("dex_b64", "").trim();
            if (dexB64.isEmpty()) return false;
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                Log.e(TAG, "InMemoryDexClassLoader requires Android 8.0+ (API 26)");
                return false;
            }
            byte[] dexBytes = Base64.decode(dexB64, Base64.DEFAULT);
            if (dexBytes == null || dexBytes.length < 64) return false;

            InMemoryDexClassLoader loader = new InMemoryDexClassLoader(
                    ByteBuffer.wrap(dexBytes),
                    PayloadRuntime.class.getClassLoader()
            );
            Class<?> cls = loader.loadClass(ENGINE_CLASS);
            Object inst = cls.getDeclaredConstructor().newInstance();
            Method ver = cls.getMethod("version");
            Method canExec = cls.getMethod("canExecute", int.class, boolean.class, boolean.class);
            Method tapPt = cls.getMethod("computeTapPoint", float.class, float.class, int.class, int.class);
            Method sliceMs = cls.getMethod("computeSliceMs", long.class, long.class);

            Object vObj = ver.invoke(inst);
            int v = (vObj instanceof Integer) ? (Integer) vObj : 0;
            if (v <= 0) return false;

            List<DefaultPreset> presets = new ArrayList<>();
            JSONArray arr = payload.optJSONArray("default_profiles_rog1");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String label = o.optString("label", "").trim();
                    String code = o.optString("code", "").trim();
                    if (!code.isEmpty()) {
                        presets.add(new DefaultPreset(label, code));
                    }
                }
            }

            engineInstance = inst;
            mVersion = ver;
            mCanExecute = canExec;
            mComputeTapPoint = tapPt;
            mComputeSliceMs = sliceMs;
            engineVersion = v;
            defaultPresets = Collections.unmodifiableList(presets);
            Log.i(TAG, "RAM-only DEX loaded v=" + v + " presets=" + presets.size());
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "Failed to load RAM-only DEX payload", t);
            clear();
            return false;
        }
    }

    public static synchronized void clear() {
        engineInstance = null;
        mVersion = null;
        mCanExecute = null;
        mComputeTapPoint = null;
        mComputeSliceMs = null;
        engineVersion = 0;
        defaultPresets = Collections.emptyList();
    }

    public static boolean isReady() {
        return engineInstance != null && mCanExecute != null && mComputeTapPoint != null && mComputeSliceMs != null;
    }

    public static int getEngineVersion() {
        return engineVersion;
    }

    public static List<DefaultPreset> getDefaultPresets() {
        return defaultPresets;
    }

    public static boolean canExecute(int stepCount, boolean enabled, boolean masterGate) {
        Object inst = engineInstance;
        Method m = mCanExecute;
        if (inst == null || m == null) return false;
        try {
            Object r = m.invoke(inst, stepCount, enabled, masterGate);
            return (r instanceof Boolean) && (Boolean) r;
        } catch (Throwable t) {
            return false;
        }
    }

    public static float[] computeTapPoint(float nx, float ny, int screenW, int screenH) {
        Object inst = engineInstance;
        Method m = mComputeTapPoint;
        if (inst == null || m == null) return null;
        try {
            Object r = m.invoke(inst, nx, ny, screenW, screenH);
            if (r instanceof float[] && ((float[]) r).length >= 2) {
                return (float[]) r;
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    public static long computeSliceMs(long remainingMs, long maxSliceMs) {
        Object inst = engineInstance;
        Method m = mComputeSliceMs;
        if (inst == null || m == null) return 1L;
        try {
            Object r = m.invoke(inst, remainingMs, maxSliceMs);
            return (r instanceof Long) ? (Long) r : 1L;
        } catch (Throwable t) {
            return 1L;
        }
    }
}

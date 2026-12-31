package com.yorur.rogmacrogecko;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.PixelCopy;
import android.view.View;
import android.view.Window;

import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.Tensor;
import org.tensorflow.lite.gpu.GpuDelegate;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Clean External Mobile AI Aimbot Engine for ROGMacroGecko.
 * - Captures ONLY center FOV crop from Activity Window via PixelCopy (no MediaProjection popup, no JS injection).
 * - Runs YOLOv11n 320x320 TFLite (INT8 or FP16/FP32) on a dedicated background thread.
 * - Drives GeckoMacroRunner.onAimDragMove("ai_aim", ...) so walking + firing never drop.
 */
public class AiAimbotEngine {

    private static final String PREFS = "rog_ai_aim_prefs";
    private static final String MODEL_DIR = "models";
    private static final String MODEL_FILE = "android-aim-v1.tflite";
    private static final int INPUT_SIZE = 320;
    private static final String SLOT_KEY = "ai_aim";

    public interface StatusListener {
        void onStatusChanged(String statusText, boolean modelReady, int fps);
    }

    public interface OverlayListener {
        void onOverlayUpdate(boolean enabled, boolean debugOn, int fovPx, boolean hasTarget, float tx, float ty,
                             java.util.List<AiFovOverlayView.DetBox> boxes, String hud);
    }

    private final Activity activity;
    private final GeckoMacroRunner macroRunner;
    private final View gameView;
    private final SharedPreferences prefs;
    private final Handler mainHandler = new Handler(android.os.Looper.getMainLooper());

    private HandlerThread workerThread;
    private Handler workerHandler;
    private Interpreter interpreter;
    private GpuDelegate gpuDelegate;

    private Bitmap cropBitmap;
    private final int[] pixelBuf = new int[INPUT_SIZE * INPUT_SIZE];
    private ByteBuffer inputBuffer;
    private DataType inputDataType = DataType.FLOAT32;
    private boolean inputIsNchw = false;
    private float inputScale = 1f / 255f;
    private int inputZeroPoint = 0;

    private int outDim1 = 6;
    private int outDim2 = 2100;
    private boolean outTransposed = true; // [1, 6, 2100] -> true, [1, 2100, 6] -> false
    private DataType outputDataType = DataType.FLOAT32;
    private float outputScale = 1f;
    private int outputZeroPoint = 0;
    private float[][][] outputBuf;
    private byte[][][] outputByteBuf;

    // PBStealth-matched 10-bone list + Auto (10):
    // 0=head, 1=neck, 2=chest, 3=pelvis, 4=upperarm, 5=forearm, 6=hand, 7=thigh, 8=shin, 9=foot, 10=auto
    public static final String[] BONE_LABELS_TH = new String[]{
            "ศีรษะ", "คอ", "อก", "เชิงกราน", "ต้นแขน", "แขน", "มือ", "ต้นขา", "น่อง", "เท้า", "อัตโนมัติ (Auto)"
    };
    // Normalized (dxRatio, dyRatio) relative to body box center (bx, by) & size (bw, bh)
    private static final float[] BONE_Y_RATIO = new float[]{
            -0.38f, -0.28f, -0.14f, 0.06f, -0.14f, 0.04f, 0.16f, 0.20f, 0.34f, 0.44f
    };
    private static final float[] BONE_X_RATIO = new float[]{
            0.00f, 0.00f, 0.00f, 0.00f, 0.22f, 0.28f, 0.32f, 0.10f, 0.12f, 0.14f
    };

    // User-configurable settings (persisted in SharedPreferences)
    public volatile boolean enabled = false;
    public volatile boolean triggerGated = false; // false = active whenever AI AIM is ON (easiest to test)
    public volatile int targetClass = 10;         // 0..9 = specific bone, 10 = Auto (closest non-blocked bone)
    public volatile int blockedBonesMask = 0;     // bit i = 1 means bone i is blocked (same as PBStealth BodyMap)
    public volatile int fovPx = 300;              // 180..480
    public volatile float smooth = 0.45f;         // 0.15..0.90 (higher = snappier)
    public volatile float confThreshold = 0.30f;  // 0.15..0.75
    public volatile float deadzonePx = 4.0f;      // 3..12 (tight lock with 120Hz micro-steps)
    public volatile boolean skipAlly = true;      // skip targets with overhead ally nameplate (cyan/blue/green)
    public volatile boolean showDebugOverlay = true; // draw boxes, lock line & telemetry HUD
    public volatile int predictMs = 20;           // 0..80ms subtle velocity lead (disabled when close)
    public volatile float triggerZoneX = 0.840f;  // normalized X of draggable AI trigger ring
    public volatile float triggerZoneY = 0.635f;  // normalized Y of draggable AI trigger ring
    public volatile int triggerZoneDp = 38;       // radius in dp (76dp diameter)
    private static final Object AIM_SWIPE_TOKEN = new Object();

    private volatile int lastDetCount = 0;
    private volatile float lastMaxScore = 0f;
    private OverlayListener overlayListener;

    // Kalman/Alpha-Beta target filter + PID controller (ported from DeadEye / Auto-aim_android-yolo)
    private boolean hasLock = false;
    private float lockDx = 0f, lockDy = 0f;
    private float filtDx = 0f, filtDy = 0f;
    private float velX = 0f, velY = 0f;
    private float pidPrevErrX = 0f, pidPrevErrY = 0f;
    private float pidIntX = 0f, pidIntY = 0f;
    private int consecHits = 0;
    private long lastLockMs = 0L;

    private volatile boolean triggerHeld = false;
    private volatile boolean gameFireHeld = false;
    private volatile boolean running = false;
    private volatile boolean copyInFlight = false;
    private volatile boolean aimActive = false;
    private float aimX = 0f, aimY = 0f;
    // sunone_aimbot_2 Motion Compensation ring buffer: tracks camera deltas already applied
    // during YOLO's ~50ms inference delay so stale detections NEVER cause overshoot/oscillation.
    private static final int MC_CAP = 64;
    private final long[] mcTime = new long[MC_CAP];
    private final float[] mcDx = new float[MC_CAP];
    private final float[] mcDy = new float[MC_CAP];
    private int mcHead = 0;

    private synchronized void recordMotionComp(long tMs, float dx, float dy) {
        mcTime[mcHead] = tMs;
        mcDx[mcHead] = dx;
        mcDy[mcHead] = dy;
        mcHead = (mcHead + 1) % MC_CAP;
    }

    private synchronized void getMotionCompSince(long sinceMs, float[] outXY) {
        float sx = 0f, sy = 0f;
        for (int i = 0; i < MC_CAP; i++) {
            if (mcTime[i] >= sinceMs && mcTime[i] > 0L) {
                sx += mcDx[i];
                sy += mcDy[i];
            }
        }
        outXY[0] = sx;
        outXY[1] = sy;
    }

    // Continuous 120Hz smooth tracking state (eliminates DOWN/UP touch-slop stutter)
    private volatile float trackRemX = 0f, trackRemY = 0f;
    private volatile int trackScreenW = 0, trackScreenH = 0;
    private volatile long lastTrackTargetMs = 0L;
    private boolean trackerRunning = false;
    private final Runnable trackerTick = new Runnable() {
        @Override
        public void run() {
            if (!running || !enabled || (triggerGated && !isTriggerActive())) {
                stopContinuousAim();
                trackerRunning = false;
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (now - lastTrackTargetMs > 220L) {
                stopContinuousAim();
                trackerRunning = false;
                return;
            }
            float rx = trackRemX;
            float ry = trackRemY;
            float dist = (float) Math.sqrt(rx * rx + ry * ry);
            if (dist > deadzonePx && trackScreenW > 100 && trackScreenH > 100) {
                // ShootingPoint mobile camera rotates ~4.5 screen pixels per 1 physical touch-drag pixel!
                // Using touchScale = 0.22f (1 / 4.5) prevents 5x overshoot & violent swaying.
                float s = clamp(smooth, 0.15f, 0.90f);
                float normDist = clamp(dist / 50f, 0f, 1f);
                float gain = (0.08f + s * 0.30f) * (0.30f + 0.70f * normDist);
                float maxScreenStep = 10f + s * 24f;
                float moveScreenX = clamp(rx * gain, -maxScreenStep, maxScreenStep);
                float moveScreenY = clamp(ry * gain, -maxScreenStep * 0.80f, maxScreenStep * 0.80f);
                trackRemX = rx - moveScreenX;
                trackRemY = ry - moveScreenY;
                recordMotionComp(now, moveScreenX, moveScreenY);
                float touchPerScreenPx = 0.22f; // 1 touch px ~= 4.5 screen px in ShootingPoint
                stepContinuousAim(trackScreenW, trackScreenH, moveScreenX * touchPerScreenPx, moveScreenY * touchPerScreenPx);
            }
            mainHandler.postDelayed(this, 8L); // 120Hz continuous smooth tracking
        }
    };

    private long fpsWindowStart = 0L;
    private int fpsCounter = 0;
    private int lastFps = 0;
    private String lastStatus = "ยังไม่ได้โหลดโมเดล";
    private StatusListener statusListener;

    public AiAimbotEngine(Activity activity, GeckoMacroRunner macroRunner, View gameView) {
        this.activity = activity;
        this.macroRunner = macroRunner;
        this.gameView = gameView;
        this.prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        loadPrefs();
    }

    public void setStatusListener(StatusListener l) {
        this.statusListener = l;
        notifyStatus();
    }

    public void setOverlayListener(OverlayListener l) {
        this.overlayListener = l;
    }

    public void loadPrefs() {
        enabled = prefs.getBoolean("enabled", false);
        triggerGated = prefs.getBoolean("triggerGated", false);
        targetClass = prefs.getInt("targetClass", 10);
        if (targetClass < 0 || targetClass > 10) targetClass = 10;
        blockedBonesMask = prefs.getInt("blockedBonesMask", 0);
        fovPx = prefs.getInt("fovPx", 300);
        smooth = prefs.getFloat("smooth", 0.45f);
        confThreshold = prefs.getFloat("confThreshold", 0.30f);
        if (confThreshold < 0.25f) confThreshold = 0.30f;
        deadzonePx = prefs.getFloat("deadzonePx", 4.0f);
        if (deadzonePx > 6.0f) deadzonePx = 4.0f;
        skipAlly = prefs.getBoolean("skipAlly", true);
        showDebugOverlay = prefs.getBoolean("showDebugOverlay", true);
        triggerZoneX = prefs.getFloat("triggerZoneX", 0.840f);
        triggerZoneY = prefs.getFloat("triggerZoneY", 0.635f);
        syncTriggerZone();
    }

    public void setTriggerZone(float nx, float ny) {
        triggerZoneX = clamp(nx, 0.02f, 0.98f);
        triggerZoneY = clamp(ny, 0.02f, 0.98f);
        syncTriggerZone();
        savePrefs();
    }

    public void syncTriggerZone() {
        if (macroRunner != null) {
            float density = activity.getResources().getDisplayMetrics().density;
            macroRunner.setAiTriggerZone(triggerZoneX, triggerZoneY, triggerZoneDp * density);
        }
    }

    public void savePrefs() {
        prefs.edit()
            .putBoolean("enabled", enabled)
            .putBoolean("triggerGated", triggerGated)
            .putInt("targetClass", targetClass)
            .putInt("blockedBonesMask", blockedBonesMask)
            .putInt("fovPx", fovPx)
            .putFloat("smooth", smooth)
            .putFloat("confThreshold", confThreshold)
            .putFloat("deadzonePx", deadzonePx)
            .putBoolean("skipAlly", skipAlly)
            .putBoolean("showDebugOverlay", showDebugOverlay)
            .putFloat("triggerZoneX", triggerZoneX)
            .putFloat("triggerZoneY", triggerZoneY)
            .apply();
    }

    public File getModelFile() {
        File dir = new File(activity.getFilesDir(), MODEL_DIR);
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, MODEL_FILE);
    }

    public boolean isModelReady() {
        return interpreter != null;
    }

    public String getLastStatus() {
        return lastStatus;
    }

    public int getLastFps() {
        return lastFps;
    }

    public void setTriggerHeld(boolean held) {
        this.triggerHeld = held;
        if (!isTriggerActive() && triggerGated && aimActive) {
            releaseAim();
        }
    }

    public void setGameFireHeld(boolean held) {
        this.gameFireHeld = held;
        if (!isTriggerActive() && triggerGated && aimActive) {
            releaseAim();
        }
    }

    private boolean isTriggerActive() {
        return triggerHeld || gameFireHeld;
    }

    public void start() {
        if (running) return;
        running = true;
        workerThread = new HandlerThread("AiAimbotWorker");
        workerThread.start();
        workerHandler = new Handler(workerThread.getLooper());
        workerHandler.post(() -> {
            File cached = getModelFile();
            long apkUpdateTime = 0L;
            try {
                apkUpdateTime = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0).lastUpdateTime;
            } catch (Throwable ignored) {}
            // Prefer bundled APK asset unless user explicitly downloaded a newer model after this APK was installed
            if (cached.exists() && cached.lastModified() > apkUpdateTime) {
                initInterpreter(cached);
            } else {
                initInterpreterFromAssets();
            }
            scheduleNextTick(60);
        });
    }

    public void stop() {
        running = false;
        releaseAim();
        if (workerHandler != null) {
            workerHandler.removeCallbacksAndMessages(null);
            workerHandler.post(this::closeInterpreter);
        }
        if (workerThread != null) {
            workerThread.quitSafely();
            workerThread = null;
        }
    }

    public void downloadModelAsync(String modelUrl, String licenseKey) {
        if (workerHandler == null) return;
        lastStatus = "กำลังดาวน์โหลดโมเดล AI...";
        notifyStatus();
        workerHandler.post(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(modelUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(45000);
                if (licenseKey != null && !licenseKey.isEmpty()) {
                    conn.setRequestProperty("X-License-Key", licenseKey);
                }
                int code = conn.getResponseCode();
                if (code != 200) {
                    lastStatus = "โหลดโมเดลไม่สำเร็จ (HTTP " + code + ")";
                    notifyStatus();
                    return;
                }
                File tmp = new File(getModelFile().getParentFile(), MODEL_FILE + ".tmp");
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                File dst = getModelFile();
                if (dst.exists()) dst.delete();
                if (!tmp.renameTo(dst)) {
                    lastStatus = "บันทึกไฟล์โมเดลไม่สำเร็จ";
                    notifyStatus();
                    return;
                }
                initInterpreter(dst);
            } catch (Throwable t) {
                lastStatus = "โหลดโมเดลไม่สำเร็จ: " + t.getMessage();
                notifyStatus();
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private void initInterpreterFromAssets() {
        try {
            android.content.res.AssetFileDescriptor afd = activity.getAssets().openFd(MODEL_FILE);
            try (FileInputStream fis = new FileInputStream(afd.getFileDescriptor()); FileChannel ch = fis.getChannel()) {
                MappedByteBuffer buf = ch.map(FileChannel.MapMode.READ_ONLY, afd.getStartOffset(), afd.getDeclaredLength());
                initInterpreterBuffer(buf);
            } finally {
                try { afd.close(); } catch (Throwable ignored) {}
            }
        } catch (Throwable t) {
            lastStatus = "ไม่พบโมเดลในแอป — กดโหลดโมเดล AI";
            notifyStatus();
        }
    }

    private void initInterpreter(File file) {
        try {
            initInterpreterBuffer(mapFile(file));
        } catch (Throwable t) {
            closeInterpreter();
            lastStatus = "เปิดโมเดลไม่สำเร็จ: " + t.getMessage();
            notifyStatus();
        }
    }

    private void initInterpreterBuffer(MappedByteBuffer modelBuf) {
        closeInterpreter();
        String backend = "CPU";
        try {
            // Tier 1: try GPU delegate (fast on real phones)
            try {
                gpuDelegate = new GpuDelegate();
                Interpreter.Options gpuOpts = new Interpreter.Options();
                gpuOpts.setNumThreads(4);
                gpuOpts.addDelegate(gpuDelegate);
                interpreter = new Interpreter(modelBuf, gpuOpts);
                backend = "GPU";
            } catch (Throwable gpuErr) {
                closeInterpreter();
                // Tier 2: fallback to pure CPU XNNPACK (6 threads for 30 FPS target)
                Interpreter.Options cpuOpts = new Interpreter.Options();
                cpuOpts.setNumThreads(6);
                cpuOpts.setUseNNAPI(false);
                cpuOpts.setUseXNNPACK(true);
                interpreter = new Interpreter(modelBuf, cpuOpts);
                backend = "CPU-XNNPACK";
            }

            Tensor inT = interpreter.getInputTensor(0);
            inputDataType = inT.dataType();
            int[] inShape = inT.shape();
            inputIsNchw = (inShape.length == 4 && inShape[1] == 3 && inShape[3] != 3);
            if (inputDataType == DataType.UINT8 || inputDataType == DataType.INT8) {
                inputScale = inT.quantizationParams().getScale();
                if (inputScale <= 0f) inputScale = 1f / 255f;
                inputZeroPoint = inT.quantizationParams().getZeroPoint();
                inputBuffer = ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 3).order(ByteOrder.nativeOrder());
            } else {
                inputBuffer = ByteBuffer.allocateDirect(INPUT_SIZE * INPUT_SIZE * 3 * 4).order(ByteOrder.nativeOrder());
            }

            Tensor outT = interpreter.getOutputTensor(0);
            outputDataType = outT.dataType();
            int[] outShape = outT.shape();
            if (outShape.length == 3) {
                outDim1 = outShape[1];
                outDim2 = outShape[2];
                outTransposed = (outDim1 < outDim2);
            }
            if (outputDataType == DataType.INT8 || outputDataType == DataType.UINT8) {
                outputScale = outT.quantizationParams().getScale();
                outputZeroPoint = outT.quantizationParams().getZeroPoint();
                outputByteBuf = new byte[1][outDim1][outDim2];
                outputBuf = null;
            } else {
                outputBuf = new float[1][outDim1][outDim2];
                outputByteBuf = null;
            }
            cropBitmap = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888);

            lastStatus = "พร้อมใช้งาน (" + backend + ")";
            notifyStatus();
        } catch (Throwable t) {
            closeInterpreter();
            lastStatus = "เปิดโมเดลไม่สำเร็จ: " + t.getMessage();
            notifyStatus();
        }
    }

    private void closeInterpreter() {
        try { if (interpreter != null) interpreter.close(); } catch (Throwable ignored) {}
        interpreter = null;
        try { if (gpuDelegate != null) gpuDelegate.close(); } catch (Throwable ignored) {}
        gpuDelegate = null;
    }

    private static MappedByteBuffer mapFile(File f) throws Exception {
        try (FileInputStream fis = new FileInputStream(f); FileChannel ch = fis.getChannel()) {
            return ch.map(FileChannel.MapMode.READ_ONLY, 0, ch.size());
        }
    }

    private void scheduleNextTick(long delayMs) {
        if (!running || workerHandler == null) return;
        workerHandler.postDelayed(this::tick, delayMs);
    }

    private void tick() {
        if (!running) return;
        OverlayListener ol = overlayListener;
        if (!enabled) {
            if (aimActive) releaseAim();
            if (ol != null) ol.onOverlayUpdate(false, showDebugOverlay, fovPx, false, 0f, 0f, null, "");
            scheduleNextTick(80);
            return;
        }
        if (interpreter == null || (triggerGated && !isTriggerActive())) {
            if (aimActive) releaseAim();
            String waitHud = (interpreter == null) ? "AI: กำลังโหลดโมเดล..." : "AI: รอกดยิง (Trigger-Gated)";
            if (ol != null) ol.onOverlayUpdate(true, showDebugOverlay, fovPx, false, 0f, 0f, null, waitHud);
            scheduleNextTick(33);
            return;
        }
        if (copyInFlight) {
            scheduleNextTick(16);
            return;
        }
        Window win = activity.getWindow();
        View decor = win != null ? win.getDecorView() : null;
        if (decor == null || decor.getWidth() < 100 || decor.getHeight() < 100) {
            scheduleNextTick(80);
            return;
        }
        int w = decor.getWidth();
        int h = decor.getHeight();
        // Keep crop tight (~360px or fovPx) so 320x320 YOLO gets near-1:1 sharp pixels on far enemies
        // while still seeing head+shoulders when fovPx is small (60..180px) or scoped-in.
        int capSize = Math.max(fovPx, 360);
        int half = Math.max(120, Math.min(capSize / 2, Math.min(w, h) / 2));
        int cx = w / 2;
        int cy = h / 2;
        Rect srcRect = new Rect(cx - half, cy - half, cx + half, cy + half);

        copyInFlight = true;
        final long t0 = SystemClock.uptimeMillis();
        try {
            android.view.SurfaceView sv = findSurfaceView(gameView);
            if (sv != null && sv.getHolder() != null && sv.getHolder().getSurface() != null && sv.getHolder().getSurface().isValid()) {
                PixelCopy.request(sv, srcRect, cropBitmap, copyResult -> {
                    copyInFlight = false;
                    if (copyResult == PixelCopy.SUCCESS && running && enabled && interpreter != null) {
                        runInferenceAndAim(w, h, half * 2, t0);
                    }
                    long elapsed = SystemClock.uptimeMillis() - t0;
                    scheduleNextTick(Math.max(2L, 33L - elapsed)); // target 30 FPS
                }, workerHandler);
            } else {
                PixelCopy.request(win, srcRect, cropBitmap, copyResult -> {
                    copyInFlight = false;
                    if (copyResult == PixelCopy.SUCCESS && running && enabled && interpreter != null) {
                        runInferenceAndAim(w, h, half * 2, t0);
                    }
                    long elapsed = SystemClock.uptimeMillis() - t0;
                    scheduleNextTick(Math.max(2L, 33L - elapsed)); // target 30 FPS
                }, workerHandler);
            }
        } catch (Throwable ignored) {
            copyInFlight = false;
            scheduleNextTick(33);
        }
    }

    private static android.view.SurfaceView findSurfaceView(View root) {
        if (root == null) return null;
        if (root instanceof android.view.SurfaceView) return (android.view.SurfaceView) root;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                android.view.SurfaceView sv = findSurfaceView(vg.getChildAt(i));
                if (sv != null) return sv;
            }
        }
        return null;
    }

    private void runInferenceAndAim(int screenW, int screenH, int cropSizePx, long captureMs) {
        try {
            cropBitmap.getPixels(pixelBuf, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);
            long lumSum = 0L;
            for (int i = 0; i < pixelBuf.length; i += 64) {
                int p = pixelBuf[i];
                lumSum += (((p >> 16) & 0xFF) + ((p >> 8) & 0xFF) + (p & 0xFF)) / 3;
            }
            int avgLum = (int) (lumSum / (pixelBuf.length / 64));
            inputBuffer.rewind();
            if (inputDataType == DataType.INT8 || inputDataType == DataType.UINT8) {
                boolean isSigned = (inputDataType == DataType.INT8);
                int lo = isSigned ? -128 : 0;
                int hi = isSigned ? 127 : 255;
                float invScale = 1f / (255f * inputScale);
                for (int i = 0; i < pixelBuf.length; i++) {
                    int p = pixelBuf[i];
                    int r = Math.round(((p >> 16) & 0xFF) * invScale) + inputZeroPoint;
                    int g = Math.round(((p >> 8) & 0xFF) * invScale) + inputZeroPoint;
                    int b = Math.round((p & 0xFF) * invScale) + inputZeroPoint;
                    inputBuffer.put((byte) Math.max(lo, Math.min(hi, r)));
                    inputBuffer.put((byte) Math.max(lo, Math.min(hi, g)));
                    inputBuffer.put((byte) Math.max(lo, Math.min(hi, b)));
                }
            } else if (inputIsNchw) {
                int hw = pixelBuf.length;
                for (int i = 0; i < hw; i++) inputBuffer.putFloat(((pixelBuf[i] >> 16) & 0xFF) / 255f);
                for (int i = 0; i < hw; i++) inputBuffer.putFloat(((pixelBuf[i] >> 8) & 0xFF) / 255f);
                for (int i = 0; i < hw; i++) inputBuffer.putFloat((pixelBuf[i] & 0xFF) / 255f);
            } else {
                for (int i = 0; i < pixelBuf.length; i++) {
                    int p = pixelBuf[i];
                    inputBuffer.putFloat(((p >> 16) & 0xFF) / 255f);
                    inputBuffer.putFloat(((p >> 8) & 0xFF) / 255f);
                    inputBuffer.putFloat((p & 0xFF) / 255f);
                }
            }

            if (outputByteBuf != null) {
                interpreter.run(inputBuffer, outputByteBuf);
            } else {
                interpreter.run(inputBuffer, outputBuf);
            }

            int numAnchors = outTransposed ? outDim2 : outDim1;
            int numAttrs = outTransposed ? outDim1 : outDim2;
            int numClasses = Math.max(1, numAttrs - 4);
            long nowMs = SystemClock.uptimeMillis();
            if (hasLock && (nowMs - lastLockMs) > 350L) {
                hasLock = false;
                velX = 0f;
                velY = 0f;
                pidPrevErrX = 0f;
                pidPrevErrY = 0f;
                pidIntX = 0f;
                pidIntY = 0f;
                consecHits = 0;
            }

            float bestScore = Float.MAX_VALUE;
            float bestDx = 0f, bestDy = 0f;
            boolean found = false;
            int detCount = 0;
            float maxSc = 0f;
            java.util.ArrayList<AiFovOverlayView.DetBox> visBoxes = showDebugOverlay ? new java.util.ArrayList<>() : null;
            float cropLeft = screenW * 0.5f - cropSizePx * 0.5f;
            float cropTop = screenH * 0.5f - cropSizePx * 0.5f;
            float scaleToScreen = (float) cropSizePx / INPUT_SIZE;

            boolean isPoseModel = (numAttrs == 56); // YOLOv11-pose: 4 box + 1 conf + 17*3 keypoints
            boolean isCocoPersonModel = (!isPoseModel && numClasses >= 20); // official COCO 80-class: class 0 = person
            java.util.ArrayList<float[]> rawDets = new java.util.ArrayList<>();

            // Pass 1: preferred class (head or body); Pass 2 (if 2-class head selected & none found): top 18% of body
            for (int pass = 0; pass < 2 && rawDets.isEmpty(); pass++) {
                if (pass == 1 && (isPoseModel || isCocoPersonModel || targetClass != 0 || numClasses < 2)) break;
                int clsIdx = (isPoseModel || isCocoPersonModel) ? 0 : ((pass == 0) ? Math.max(0, Math.min(numClasses - 1, targetClass)) : 1);
                for (int i = 0; i < numAnchors; i++) {
                    float score = readOut(4 + clsIdx, i);
                    if (score > maxSc) maxSc = score;
                    if (score < confThreshold) continue;
                    float bx = readOut(0, i);
                    float by = readOut(1, i);
                    float bw = readOut(2, i);
                    float bh = readOut(3, i);
                    if (bx <= 1.5f && by <= 1.5f) {
                        bx *= INPUT_SIZE;
                        by *= INPUT_SIZE;
                        bw *= INPUT_SIZE;
                        bh *= INPUT_SIZE;
                    }
                    // Reject non-human shapes: flat horizontal bars/text or tiny noise
                    if (bh < 16f || bw < 8f) continue;
                    if (isPoseModel || isCocoPersonModel || clsIdx == 1) {
                        if (bh < bw * 0.65f) continue; // allow crouching/peeking poses, reject flat UI bars
                        if (bw > INPUT_SIZE * 0.90f && bh > INPUT_SIZE * 0.95f) continue;
                    }
                    rawDets.add(new float[]{bx, by, bw, bh, score, clsIdx, pass, i});
                }
            }

            // Greedy NMS (IoU > 0.45) so each enemy gets 1 clean box
            java.util.Collections.sort(rawDets, (a, b) -> Float.compare(b[4], a[4]));
            java.util.ArrayList<float[]> nmsDets = new java.util.ArrayList<>();
            for (float[] d : rawDets) {
                boolean dup = false;
                for (float[] k : nmsDets) {
                    if (iou(d[0], d[1], d[2], d[3], k[0], k[1], k[2], k[3]) > 0.45f) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) {
                    nmsDets.add(d);
                    if (nmsDets.size() >= 8) break;
                }
            }

            for (float[] d : nmsDets) {
                float bx = d[0], by = d[1], bw = d[2], bh = d[3], score = d[4];
                int clsIdx = (int) d[5];
                int anchorIdx = (int) d[7];
                detCount++;
                float sx = cropLeft + bx * scaleToScreen;
                float sy = cropTop + by * scaleToScreen;
                // Ignore own first-person gun/hand viewmodel in bottom-right corner
                if (sx > screenW * 0.52f && sy > screenH * 0.55f) continue;
                boolean isAlly = skipAlly && hasAllyOverheadIndicator(bx, by, bw, bh);
                if (visBoxes != null) {
                    float sw = bw * scaleToScreen * 0.5f;
                    float sh = bh * scaleToScreen * 0.5f;
                    visBoxes.add(new AiFovOverlayView.DetBox(sx - sw, sy - sh, sx + sw, sy + sh, score, (isPoseModel || isCocoPersonModel) ? targetClass : clsIdx, isAlly));
                }
                if (isAlly) continue;
                float aimBx = bx;
                float aimBy = by;
                if (isPoseModel) {
                    float[] kptXY = new float[2];
                    if (targetClass >= 0 && targetClass < 10) {
                        if (resolvePoseBone(anchorIdx, targetClass, bx, by, bw, bh, kptXY)) {
                            aimBx = kptXY[0];
                            aimBy = kptXY[1];
                        }
                    } else {
                        // Auto: pick closest non-blocked real skeleton bone to crosshair
                        float midX = INPUT_SIZE * 0.5f;
                        float midY = INPUT_SIZE * 0.5f;
                        float bestD = Float.MAX_VALUE;
                        float bestX = bx, bestY = by - bh * 0.14f;
                        for (int b = 0; b < 10; b++) {
                            if ((blockedBonesMask & (1 << b)) != 0) continue;
                            if (resolvePoseBone(anchorIdx, b, bx, by, bw, bh, kptXY)) {
                                float distB = (kptXY[0] - midX) * (kptXY[0] - midX) + (kptXY[1] - midY) * (kptXY[1] - midY);
                                if (distB < bestD) { bestD = distB; bestX = kptXY[0]; bestY = kptXY[1]; }
                            }
                        }
                        aimBx = bestX;
                        aimBy = bestY;
                    }
                } else if (isCocoPersonModel || clsIdx == 1) {
                    if (targetClass >= 0 && targetClass < 10) {
                        aimBy = by + bh * BONE_Y_RATIO[targetClass];
                        float xr = BONE_X_RATIO[targetClass];
                        if (xr != 0f) {
                            // Pick left or right limb closer to crosshair
                            float lx = bx - bw * xr;
                            float rx = bx + bw * xr;
                            float midX = INPUT_SIZE * 0.5f;
                            aimBx = (Math.abs(lx - midX) <= Math.abs(rx - midX)) ? lx : rx;
                        }
                    } else {
                        // Auto (PBStealth-style): pick closest non-blocked bone to crosshair
                        float midX = INPUT_SIZE * 0.5f;
                        float midY = INPUT_SIZE * 0.5f;
                        float bestD = Float.MAX_VALUE;
                        float bestX = bx;
                        float bestY = by - bh * 0.14f;
                        for (int b = 0; b < 10; b++) {
                            if ((blockedBonesMask & (1 << b)) != 0) continue;
                            float byCand = by + bh * BONE_Y_RATIO[b];
                            float xr = BONE_X_RATIO[b];
                            float bxCand = bx;
                            if (xr != 0f) {
                                float lx = bx - bw * xr;
                                float rx = bx + bw * xr;
                                bxCand = (Math.abs(lx - midX) <= Math.abs(rx - midX)) ? lx : rx;
                            }
                            float distB = (bxCand - midX) * (bxCand - midX) + (byCand - midY) * (byCand - midY);
                            if (distB < bestD) {
                                bestD = distB;
                                bestX = bxCand;
                                bestY = byCand;
                            }
                        }
                        aimBx = bestX;
                        aimBy = bestY;
                    }
                }
                float dxPx = ((aimBx - INPUT_SIZE * 0.5f) / INPUT_SIZE) * cropSizePx;
                float dyPx = ((aimBy - INPUT_SIZE * 0.5f) / INPUT_SIZE) * cropSizePx;
                float distSq = dxPx * dxPx + dyPx * dyPx;
                float fovRad = fovPx * 0.5f;
                if (distSq > fovRad * fovRad) continue; // strictly respect user's FOV circle
                float rankScore = distSq;
                if (hasLock) {
                    float dLockX = dxPx - lockDx;
                    float dLockY = dyPx - lockDy;
                    if (dLockX * dLockX + dLockY * dLockY < 70f * 70f) {
                        rankScore *= 0.35f;
                    }
                }
                if (rankScore < bestScore) {
                    bestScore = rankScore;
                    bestDx = dxPx;
                    bestDy = dyPx;
                    found = true;
                }
            }

            lastDetCount = detCount;
            lastMaxScore = maxSc;
            OverlayListener ol = overlayListener;
            if (ol != null) {
                String hud = "AI " + lastFps + " FPS | " + outDim1 + "x" + outDim2 + " | lum:" + avgLum + " | เจอ:" + detCount + " | max:" + Math.round(maxSc * 100f) + "%"
                        + (found ? (" | LOCK dx=" + Math.round(bestDx) + " dy=" + Math.round(bestDy)) : " | SCAN");
                ol.onOverlayUpdate(true, showDebugOverlay, fovPx, found, screenW * 0.5f + bestDx, screenH * 0.5f + bestDy, visBoxes, hud);
            }

            if (found) {
                // sunone_aimbot_2 Motion Compensation: subtract camera movement already applied
                // between PixelCopy captureMs and now so async YOLO latency NEVER causes oscillation.
                float[] mc = new float[2];
                getMotionCompSince(captureMs, mc);
                float freshDx = bestDx - mc[0];
                float freshDy = bestDy - mc[1];

                float dtSec = (hasLock && lastLockMs > 0L) ? Math.max(0.016f, Math.min(0.12f, (nowMs - lastLockMs) / 1000f)) : 0.050f;
                consecHits++;
                if (hasLock) {
                    // Balanced 2D Alpha-Beta filter on motion-compensated target position
                    float alphaPos = 0.65f;
                    float betaVel = 0.18f;
                    float predX = filtDx + velX * dtSec;
                    float predY = filtDy + velY * dtSec;
                    float resX = freshDx - predX;
                    float resY = freshDy - predY;
                    filtDx = predX + alphaPos * resX;
                    filtDy = predY + alphaPos * resY;
                    velX = clamp(velX + (betaVel / dtSec) * resX, -450f, 450f);
                    velY = clamp(velY + (betaVel / dtSec) * resY, -300f, 300f);
                } else {
                    filtDx = freshDx;
                    filtDy = freshDy;
                    velX = 0f;
                    velY = 0f;
                    pidPrevErrX = bestDx;
                    pidPrevErrY = bestDy;
                    pidIntX = 0f;
                    pidIntY = 0f;
                }
                lockDx = filtDx;
                lockDy = filtDy;
                hasLock = true;
                lastLockMs = nowMs;

                // 2-frame persistence: ignore 1-frame stray blips unless confidence is high (>= 45%)
                boolean confirmed = (consecHits >= 2) || (maxSc >= 0.45f);
                float rawDist = (float) Math.sqrt(filtDx * filtDx + filtDy * filtDy);
                float leadSec = (rawDist > 38f) ? (Math.max(0, Math.min(60, predictMs)) / 1000f) : 0f;
                float errX = filtDx + velX * leadSec;
                float errY = filtDy + velY * leadSec;
                float distPx = (float) Math.sqrt(errX * errX + errY * errY);

                if (confirmed && distPx > deadzonePx) {
                    // Sign-flip anti-oscillation brake: if crosshair crossed over the target, zero residual
                    if (pidPrevErrX * errX < 0f) {
                        pidIntX = 0f;
                        errX *= 0.45f;
                    }
                    if (pidPrevErrY * errY < 0f) {
                        pidIntY = 0f;
                        errY *= 0.45f;
                    }
                    float ki = 0.015f;
                    float kd = 0.012f;
                    pidIntX = clamp(pidIntX + errX * dtSec, -20f, 20f);
                    pidIntY = clamp(pidIntY + errY * dtSec, -15f, 15f);
                    float derX = clamp((errX - pidPrevErrX) / dtSec, -200f, 200f);
                    float derY = clamp((errY - pidPrevErrY) / dtSec, -150f, 150f);
                    pidPrevErrX = errX;
                    pidPrevErrY = errY;

                    trackRemX = errX + ki * pidIntX + kd * derX;
                    trackRemY = errY + ki * pidIntY + kd * derY;
                    trackScreenW = screenW;
                    trackScreenH = screenH;
                    lastTrackTargetMs = nowMs;
                    ensureTrackerStarted();
                } else if (confirmed && distPx <= deadzonePx) {
                    trackRemX = 0f;
                    trackRemY = 0f;
                    lastTrackTargetMs = nowMs;
                }
            } else {
                consecHits = 0;
                if (aimActive && !isTriggerActive()) {
                    releaseAim();
                }
            }

            fpsCounter++;
            long now = SystemClock.uptimeMillis();
            if (fpsWindowStart == 0L) fpsWindowStart = now;
            if (now - fpsWindowStart >= 1000L) {
                lastFps = fpsCounter;
                fpsCounter = 0;
                fpsWindowStart = now;
                notifyStatus();
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Resolves exact 2D coordinates (in 0..INPUT_SIZE) for any of the 10 PBStealth bones
     * from YOLOv11-pose 17 COCO keypoints, falling back smoothly to box ratios if occluded.
     * COCO keypoints: 0=nose, 1=lEye, 2=rEye, 3=lEar, 4=rEar, 5=lShoulder, 6=rShoulder,
     * 7=lElbow, 8=rElbow, 9=lWrist, 10=rWrist, 11=lHip, 12=rHip, 13=lKnee, 14=rKnee, 15=lAnkle, 16=rAnkle.
     */
    private boolean resolvePoseBone(int anchor, int boneIdx, float bx, float by, float bw, float bh, float[] outXY) {
        final float kMin = 0.30f;
        float[] kx = new float[17], ky = new float[17], kc = new float[17];
        boolean norm = true;
        for (int k = 0; k < 17; k++) {
            kx[k] = readOut(5 + k * 3, anchor);
            ky[k] = readOut(5 + k * 3 + 1, anchor);
            kc[k] = readOut(5 + k * 3 + 2, anchor);
            if (kx[k] > 1.5f || ky[k] > 1.5f) norm = false;
        }
        if (norm) {
            for (int k = 0; k < 17; k++) { kx[k] *= INPUT_SIZE; ky[k] *= INPUT_SIZE; }
        }
        float midX = INPUT_SIZE * 0.5f;
        switch (boneIdx) {
            case 0: { // Head: average of visible face keypoints (0..4)
                float sx = 0f, sy = 0f; int n = 0;
                for (int k = 0; k <= 4; k++) { if (kc[k] >= kMin) { sx += kx[k]; sy += ky[k]; n++; } }
                if (n > 0) { outXY[0] = sx / n; outXY[1] = sy / n; return true; }
                break;
            }
            case 1: { // Neck: midpoint of shoulders (5,6) slightly raised
                if (kc[5] >= kMin && kc[6] >= kMin) {
                    outXY[0] = (kx[5] + kx[6]) * 0.5f;
                    outXY[1] = (ky[5] + ky[6]) * 0.5f - bh * 0.06f;
                    return true;
                }
                break;
            }
            case 2: { // Chest: 65% shoulders + 35% hips
                if (kc[5] >= kMin && kc[6] >= kMin) {
                    float shX = (kx[5] + kx[6]) * 0.5f, shY = (ky[5] + ky[6]) * 0.5f;
                    if (kc[11] >= kMin && kc[12] >= kMin) {
                        float hpX = (kx[11] + kx[12]) * 0.5f, hpY = (ky[11] + ky[12]) * 0.5f;
                        outXY[0] = shX * 0.65f + hpX * 0.35f;
                        outXY[1] = shY * 0.65f + hpY * 0.35f;
                    } else {
                        outXY[0] = shX;
                        outXY[1] = shY + bh * 0.12f;
                    }
                    return true;
                }
                break;
            }
            case 3: { // Pelvis: midpoint of hips (11,12)
                if (kc[11] >= kMin && kc[12] >= kMin) {
                    outXY[0] = (kx[11] + kx[12]) * 0.5f;
                    outXY[1] = (ky[11] + ky[12]) * 0.5f;
                    return true;
                }
                break;
            }
            case 4: // Upper arm (5-7 or 6-8)
                return pickLimbMid(kx, ky, kc, kMin, 5, 7, 6, 8, midX, outXY, bx, by, bw, bh, boneIdx);
            case 5: // Forearm (7-9 or 8-10)
                return pickLimbMid(kx, ky, kc, kMin, 7, 9, 8, 10, midX, outXY, bx, by, bw, bh, boneIdx);
            case 6: // Hand (9 or 10)
                return pickLimbSingle(kx, ky, kc, kMin, 9, 10, midX, outXY, bx, by, bw, bh, boneIdx);
            case 7: // Thigh (11-13 or 12-14)
                return pickLimbMid(kx, ky, kc, kMin, 11, 13, 12, 14, midX, outXY, bx, by, bw, bh, boneIdx);
            case 8: // Shin (13-15 or 14-16)
                return pickLimbMid(kx, ky, kc, kMin, 13, 15, 14, 16, midX, outXY, bx, by, bw, bh, boneIdx);
            case 9: // Foot (15 or 16)
                return pickLimbSingle(kx, ky, kc, kMin, 15, 16, midX, outXY, bx, by, bw, bh, boneIdx);
        }
        // Smooth fallback to box ratio if keypoints are occluded
        outXY[0] = bx;
        outXY[1] = by + bh * BONE_Y_RATIO[boneIdx];
        return true;
    }

    private boolean pickLimbMid(float[] kx, float[] ky, float[] kc, float kMin, int la, int lb, int ra, int rb,
                                float midX, float[] outXY, float bx, float by, float bw, float bh, int boneIdx) {
        boolean hasL = kc[la] >= kMin && kc[lb] >= kMin;
        boolean hasR = kc[ra] >= kMin && kc[rb] >= kMin;
        if (hasL && hasR) {
            float lx = (kx[la] + kx[lb]) * 0.5f, ly = (ky[la] + ky[lb]) * 0.5f;
            float rx = (kx[ra] + kx[rb]) * 0.5f, ry = (ky[ra] + ky[rb]) * 0.5f;
            if (Math.abs(lx - midX) <= Math.abs(rx - midX)) { outXY[0] = lx; outXY[1] = ly; }
            else { outXY[0] = rx; outXY[1] = ry; }
            return true;
        }
        if (hasL) { outXY[0] = (kx[la] + kx[lb]) * 0.5f; outXY[1] = (ky[la] + ky[lb]) * 0.5f; return true; }
        if (hasR) { outXY[0] = (kx[ra] + kx[rb]) * 0.5f; outXY[1] = (ky[ra] + ky[rb]) * 0.5f; return true; }
        outXY[0] = bx; outXY[1] = by + bh * BONE_Y_RATIO[boneIdx];
        return true;
    }

    private boolean pickLimbSingle(float[] kx, float[] ky, float[] kc, float kMin, int l, int r,
                                   float midX, float[] outXY, float bx, float by, float bw, float bh, int boneIdx) {
        boolean hasL = kc[l] >= kMin, hasR = kc[r] >= kMin;
        if (hasL && hasR) {
            if (Math.abs(kx[l] - midX) <= Math.abs(kx[r] - midX)) { outXY[0] = kx[l]; outXY[1] = ky[l]; }
            else { outXY[0] = kx[r]; outXY[1] = ky[r]; }
            return true;
        }
        if (hasL) { outXY[0] = kx[l]; outXY[1] = ky[l]; return true; }
        if (hasR) { outXY[0] = kx[r]; outXY[1] = ky[r]; return true; }
        outXY[0] = bx; outXY[1] = by + bh * BONE_Y_RATIO[boneIdx];
        return true;
    }

    private float readOut(int attr, int anchor) {
        if (outputByteBuf != null) {
            byte b = outTransposed ? outputByteBuf[0][attr][anchor] : outputByteBuf[0][anchor][attr];
            int v = (outputDataType == DataType.INT8) ? (int) b : (b & 0xFF);
            return (v - outputZeroPoint) * outputScale;
        }
        return outTransposed ? outputBuf[0][attr][anchor] : outputBuf[0][anchor][attr];
    }

    private boolean hasAllyOverheadIndicator(float bx, float by, float bw, float bh) {
        int headTop = Math.max(0, Math.round(by - bh * 0.5f));
        int y0 = Math.max(0, headTop - 20);
        int y1 = Math.max(y0, headTop - 1);
        int halfW = Math.max(8, Math.round(bw * 0.45f));
        int x0 = Math.max(0, Math.round(bx) - halfW);
        int x1 = Math.min(INPUT_SIZE - 1, Math.round(bx) + halfW);
        int hits = 0;
        for (int y = y0; y <= y1; y += 2) {
            int rowOff = y * INPUT_SIZE;
            for (int x = x0; x <= x1; x += 2) {
                int p = pixelBuf[rowOff + x];
                int r = (p >> 16) & 0xFF;
                int g = (p >> 8) & 0xFF;
                int b = p & 0xFF;
                boolean isAllyCyanBlue = (b > 155 && b > r + 45 && g > 105);
                boolean isAllyGreen = (g > 165 && g > r + 45 && g > b + 20);
                if (isAllyCyanBlue || isAllyGreen) {
                    if (++hits >= 6) return true;
                }
            }
        }
        return false;
    }

    private void ensureTrackerStarted() {
        mainHandler.post(() -> {
            if (!trackerRunning && running && enabled) {
                trackerRunning = true;
                mainHandler.post(trackerTick);
            }
        });
    }

    private void stepContinuousAim(int screenW, int screenH, float stepX, float stepY) {
        if (macroRunner == null) return;
        float minX = screenW * 0.22f, maxX = screenW * 0.78f;
        float minY = screenH * 0.20f, maxY = screenH * 0.80f;
        if (!aimActive) {
            aimX = screenW * 0.55f;
            aimY = screenH * 0.50f;
            macroRunner.onAimDragDown(SLOT_KEY, aimX, aimY);
            aimActive = true;
        }
        float nx = aimX + stepX;
        float ny = aimY + stepY;
        // Recenter virtual finger only if it reaches the safe boundary
        if (nx < minX || nx > maxX || ny < minY || ny > maxY) {
            macroRunner.onAimDragUp(SLOT_KEY);
            aimX = screenW * 0.55f;
            aimY = screenH * 0.50f;
            macroRunner.onAimDragDown(SLOT_KEY, aimX, aimY);
            nx = clamp(aimX + stepX, minX, maxX);
            ny = clamp(aimY + stepY, minY, maxY);
        }
        aimX = nx;
        aimY = ny;
        macroRunner.onAimDragMove(SLOT_KEY, aimX, aimY);
    }

    private void stopContinuousAim() {
        trackRemX = 0f;
        trackRemY = 0f;
        if (!aimActive) return;
        aimActive = false;
        if (macroRunner != null) {
            macroRunner.onAimDragUp(SLOT_KEY);
        }
    }

    private void releaseAim() {
        trackRemX = 0f;
        trackRemY = 0f;
        mainHandler.post(() -> {
            mainHandler.removeCallbacks(trackerTick);
            trackerRunning = false;
            stopContinuousAim();
        });
    }

    private static float iou(float ax, float ay, float aw, float ah, float bx, float by, float bw, float bh) {
        float ax1 = ax - aw * 0.5f, ay1 = ay - ah * 0.5f, ax2 = ax + aw * 0.5f, ay2 = ay + ah * 0.5f;
        float bx1 = bx - bw * 0.5f, by1 = by - bh * 0.5f, bx2 = bx + bw * 0.5f, by2 = by + bh * 0.5f;
        float ix1 = Math.max(ax1, bx1), iy1 = Math.max(ay1, by1);
        float ix2 = Math.min(ax2, bx2), iy2 = Math.min(ay2, by2);
        float inter = Math.max(0f, ix2 - ix1) * Math.max(0f, iy2 - iy1);
        float union = aw * ah + bw * bh - inter;
        return union > 0f ? (inter / union) : 0f;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void notifyStatus() {
        StatusListener l = statusListener;
        if (l != null) {
            String st = lastStatus + (isModelReady() ? (" · เป้า:" + lastDetCount + " (max " + Math.round(lastMaxScore * 100f) + "%)") : "");
            boolean ready = isModelReady();
            int f = lastFps;
            activity.runOnUiThread(() -> l.onStatusChanged(st, ready, f));
        }
    }
}

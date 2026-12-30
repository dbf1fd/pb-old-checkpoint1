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

    // User-configurable settings (persisted in SharedPreferences)
    public volatile boolean enabled = false;
    public volatile boolean triggerGated = false; // false = active whenever AI AIM is ON (easiest to test)
    public volatile int targetClass = 0;          // 0 = enemy_head, 1 = enemy_body
    public volatile int fovPx = 300;              // 180..480
    public volatile float smooth = 0.45f;         // 0.15..0.90 (higher = snappier)
    public volatile float confThreshold = 0.30f;  // 0.15..0.75
    public volatile float deadzonePx = 4.0f;      // 2..12
    public volatile boolean skipAlly = true;      // skip targets with overhead ally nameplate (cyan/blue/green)
    public volatile boolean showDebugOverlay = true; // draw boxes, lock line & telemetry HUD
    public volatile int predictMs = 45;           // 0..120ms velocity lead for running/strafing enemies

    private volatile int lastDetCount = 0;
    private volatile float lastMaxScore = 0f;
    private OverlayListener overlayListener;

    // PBStealth-style sticky target tracking & velocity prediction
    private boolean hasLock = false;
    private float lockDx = 0f, lockDy = 0f;
    private float velX = 0f, velY = 0f;
    private long lastLockMs = 0L;

    private volatile boolean triggerHeld = false;
    private volatile boolean running = false;
    private volatile boolean copyInFlight = false;
    private volatile boolean aimActive = false;
    private float aimX = 0f, aimY = 0f;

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
        targetClass = prefs.getInt("targetClass", 0);
        fovPx = prefs.getInt("fovPx", 300);
        smooth = prefs.getFloat("smooth", 0.45f);
        confThreshold = prefs.getFloat("confThreshold", 0.30f);
        if (confThreshold < 0.25f) confThreshold = 0.30f;
        deadzonePx = prefs.getFloat("deadzonePx", 4.0f);
        skipAlly = prefs.getBoolean("skipAlly", true);
        showDebugOverlay = prefs.getBoolean("showDebugOverlay", true);
    }

    public void savePrefs() {
        prefs.edit()
            .putBoolean("enabled", enabled)
            .putBoolean("triggerGated", triggerGated)
            .putInt("targetClass", targetClass)
            .putInt("fovPx", fovPx)
            .putFloat("smooth", smooth)
            .putFloat("confThreshold", confThreshold)
            .putFloat("deadzonePx", deadzonePx)
            .putBoolean("skipAlly", skipAlly)
            .putBoolean("showDebugOverlay", showDebugOverlay)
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
        if (!held && triggerGated && aimActive) {
            releaseAim();
        }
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
                // Tier 2: fallback to pure CPU XNNPACK (4 threads for faster YOLO11n inference)
                Interpreter.Options cpuOpts = new Interpreter.Options();
                cpuOpts.setNumThreads(4);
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
        if (interpreter == null || (triggerGated && !triggerHeld)) {
            if (aimActive) releaseAim();
            String waitHud = (interpreter == null) ? "AI: กำลังโหลดโมเดล..." : "AI: รอกดยิง (Trigger-Gated)";
            if (ol != null) ol.onOverlayUpdate(true, showDebugOverlay, fovPx, false, 0f, 0f, null, waitHud);
            scheduleNextTick(60);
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
        int half = Math.max(80, Math.min(fovPx / 2, Math.min(w, h) / 2));
        int cx = w / 2;
        int cy = h / 2;
        Rect srcRect = new Rect(cx - half, cy - half, cx + half, cy + half);

        copyInFlight = true;
        try {
            android.view.SurfaceView sv = findSurfaceView(gameView);
            if (sv != null && sv.getHolder() != null && sv.getHolder().getSurface() != null && sv.getHolder().getSurface().isValid()) {
                PixelCopy.request(sv, srcRect, cropBitmap, copyResult -> {
                    copyInFlight = false;
                    if (copyResult == PixelCopy.SUCCESS && running && enabled && interpreter != null) {
                        runInferenceAndAim(w, h, half * 2);
                    }
                    scheduleNextTick(gpuDelegate != null ? 33 : 55);
                }, workerHandler);
            } else {
                PixelCopy.request(win, srcRect, cropBitmap, copyResult -> {
                    copyInFlight = false;
                    if (copyResult == PixelCopy.SUCCESS && running && enabled && interpreter != null) {
                        runInferenceAndAim(w, h, half * 2);
                    }
                    scheduleNextTick(gpuDelegate != null ? 33 : 55);
                }, workerHandler);
            }
        } catch (Throwable ignored) {
            copyInFlight = false;
            scheduleNextTick(80);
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

    private void runInferenceAndAim(int screenW, int screenH, int cropSizePx) {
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
            if (hasLock && (nowMs - lastLockMs) > 450L) {
                hasLock = false;
                velX = 0f;
                velY = 0f;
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

            boolean isCocoPersonModel = (numClasses >= 20); // official COCO 80-class: class 0 = person
            java.util.ArrayList<float[]> rawDets = new java.util.ArrayList<>();

            // Pass 1: preferred class (head or body); Pass 2 (if 2-class head selected & none found): top 18% of body
            for (int pass = 0; pass < 2 && rawDets.isEmpty(); pass++) {
                if (pass == 1 && (isCocoPersonModel || targetClass != 0 || numClasses < 2)) break;
                int clsIdx = isCocoPersonModel ? 0 : ((pass == 0) ? Math.max(0, Math.min(numClasses - 1, targetClass)) : 1);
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
                    // Reject non-human shapes: flat horizontal bars/text, tiny noise, or huge wall posters
                    if (bh < 18f || bw < 8f) continue;
                    if (isCocoPersonModel || clsIdx == 1) {
                        if (bh < bw * 0.85f) continue; // standing/crouching person is not a wide flat bar
                        if (bw > INPUT_SIZE * 0.55f || bh > INPUT_SIZE * 0.88f) continue; // reject close-up posters/HUD
                    }
                    rawDets.add(new float[]{bx, by, bw, bh, score, clsIdx, pass});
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
                int pass = (int) d[6];
                detCount++;
                boolean isAlly = skipAlly && hasAllyOverheadIndicator(bx, by, bw, bh);
                if (visBoxes != null) {
                    float sx = cropLeft + bx * scaleToScreen;
                    float sy = cropTop + by * scaleToScreen;
                    float sw = bw * scaleToScreen * 0.5f;
                    float sh = bh * scaleToScreen * 0.5f;
                    visBoxes.add(new AiFovOverlayView.DetBox(sx - sw, sy - sh, sx + sw, sy + sh, score, isCocoPersonModel ? targetClass : clsIdx, isAlly));
                }
                if (isAlly) continue;
                float aimBy = by;
                if (isCocoPersonModel) {
                    aimBy = (targetClass == 0) ? (by - bh * 0.34f) : (by - bh * 0.08f);
                } else if (pass == 1) {
                    aimBy = by - bh * 0.32f;
                }
                float dxPx = ((bx - INPUT_SIZE * 0.5f) / INPUT_SIZE) * cropSizePx;
                float dyPx = ((aimBy - INPUT_SIZE * 0.5f) / INPUT_SIZE) * cropSizePx;
                float distSq = dxPx * dxPx + dyPx * dyPx;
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
                float dtSec = (hasLock && lastLockMs > 0L) ? Math.max(0.012f, Math.min(0.15f, (nowMs - lastLockMs) / 1000f)) : 0.033f;
                if (hasLock) {
                    float instVx = (bestDx - lockDx) / dtSec;
                    float instVy = (bestDy - lockDy) / dtSec;
                    velX = velX * 0.65f + clamp(instVx, -600f, 600f) * 0.35f;
                    velY = velY * 0.65f + clamp(instVy, -400f, 400f) * 0.35f;
                } else {
                    velX = 0f;
                    velY = 0f;
                }
                lockDx = bestDx;
                lockDy = bestDy;
                hasLock = true;
                lastLockMs = nowMs;

                // Apply velocity lead (predictMs) for strafing/running targets
                float leadSec = Math.max(0, Math.min(120, predictMs)) / 1000f;
                float targetDx = bestDx + velX * leadSec;
                float targetDy = bestDy + velY * leadSec;

                float distPx = (float) Math.sqrt(targetDx * targetDx + targetDy * targetDy);
                if (distPx > deadzonePx) {
                    // Frame-rate independent exponential smoothing
                    float alpha = 1f - (float) Math.exp(-smooth * 18f * dtSec);
                    float stepX = clamp(targetDx * alpha, -42f, 42f);
                    float stepY = clamp(targetDy * alpha, -42f, 42f);
                    applyAimDelta(screenW, screenH, stepX, stepY);
                }
            } else if (aimActive && !triggerHeld) {
                releaseAim();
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

    private void applyAimDelta(int screenW, int screenH, float stepX, float stepY) {
        if (macroRunner == null) return;
        // Must dispatch MotionEvents on the Main UI thread with real inter-frame spacing
        // (0ms down+move+up or background-thread dispatch gets dropped by GeckoView).
        final float startX = screenW * 0.55f;
        final float startY = screenH * 0.50f;
        final float midX = clamp(startX + stepX * 0.5f, screenW * 0.15f, screenW * 0.85f);
        final float midY = clamp(startY + stepY * 0.5f, screenH * 0.15f, screenH * 0.85f);
        final float endX = clamp(startX + stepX, screenW * 0.15f, screenW * 0.85f);
        final float endY = clamp(startY + stepY, screenH * 0.15f, screenH * 0.85f);
        mainHandler.post(() -> {
            if (!running || !enabled) return;
            macroRunner.onAimDragDown(SLOT_KEY, startX, startY);
        });
        mainHandler.postDelayed(() -> {
            if (!running || !enabled) return;
            macroRunner.onAimDragMove(SLOT_KEY, midX, midY);
        }, 12L);
        mainHandler.postDelayed(() -> {
            if (!running || !enabled) return;
            macroRunner.onAimDragMove(SLOT_KEY, endX, endY);
        }, 24L);
        mainHandler.postDelayed(() -> {
            macroRunner.onAimDragUp(SLOT_KEY);
            aimActive = false;
        }, 36L);
    }

    private void releaseAim() {
        if (!aimActive) return;
        aimActive = false;
        mainHandler.post(() -> {
            if (macroRunner != null) {
                macroRunner.onAimDragUp(SLOT_KEY);
            }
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

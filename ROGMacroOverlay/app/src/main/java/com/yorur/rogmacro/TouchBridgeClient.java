package com.yorur.rogmacro;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Low-latency loopback TCP client talking to TouchBridgeServer (127.0.0.1:27915).
 * Supports multi-point MACRO_START (TAP/DOWN/UP/SLEEP + Loop/Once), AIM_DOWN/MOVE/UP, and HOLD_STOP.
 */
public class TouchBridgeClient {
    private static final String TAG = "ROGMacro";

    public interface StatusListener {
        void onBridgeStatusChanged(boolean connected);
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final BlockingQueue<String> outQueue = new LinkedBlockingQueue<>();
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicBoolean macroSessionActive = new AtomicBoolean(false);

    private volatile StatusListener statusListener;
    private volatile Runnable macroDoneListener;
    private volatile Socket socket;
    private volatile PrintWriter writer;

    public TouchBridgeClient() {
        Thread connThread = new Thread(this::connectionLoop, "TouchBridgeClient");
        connThread.setDaemon(true);
        connThread.start();
    }

    public void setStatusListener(StatusListener listener) {
        this.statusListener = listener;
        notifyStatus(connected.get());
    }

    public void setMacroDoneListener(Runnable listener) {
        this.macroDoneListener = listener;
    }

    public boolean isConnected() {
        return connected.get();
    }

    public void startMacroProfile(TriggerProfile p, int rotation, boolean touchButtonHeld) {
        if (!connected.get() || p == null || p.steps == null || p.steps.isEmpty()) return;
        p.ensureTargetsValid();

        StringBuilder tgts = new StringBuilder();
        for (int i = 0; i < p.targets.size(); i++) {
            TargetPoint tp = p.targets.get(i);
            if (i > 0) tgts.append(';');
            tgts.append(i).append(':').append(tp.x).append(',').append(tp.y);
        }

        StringBuilder ops = new StringBuilder();
        for (MacroStep s : p.steps) {
            if (ops.length() > 0) ops.append(',');
            int idx = p.targetIndexOf(s.targetId);
            if (s.type == MacroStep.Type.TAP) {
                ops.append("T:").append(idx).append(':').append(Math.max(1L, s.durationMs));
            } else if (s.type == MacroStep.Type.DOWN) {
                ops.append("D:").append(idx);
            } else if (s.type == MacroStep.Type.UP) {
                ops.append("U:").append(idx);
            } else if (s.type == MacroStep.Type.SLEEP) {
                ops.append("S:").append(Math.max(1L, s.durationMs));
            } else {
                ops.append("T:").append(idx).append(':').append(Math.max(1L, s.durationMs));
            }
        }
        boolean loop = p.isLoopMode();
        if (loop && p.repeatGapMs > 0L) {
            ops.append(",S:").append(Math.max(1L, p.repeatGapMs));
        }

        String cmd = "MACRO_START " + rotation + " "
                + (touchButtonHeld ? "1" : "0") + " "
                + (loop ? "1" : "0") + " "
                + tgts + " " + ops;
        macroSessionActive.set(true);
        outQueue.offer(cmd);
    }

    public void startHoldForProfile(TriggerProfile p, int rotation, boolean touchButtonHeld) {
        startMacroProfile(p, rotation, touchButtonHeld);
    }

    public void aimDown(float normX, float normY, int rotation) {
        if (!connected.get() || !macroSessionActive.get()) return;
        outQueue.offer("AIM_DOWN " + normX + " " + normY + " " + rotation);
    }

    public void aimMove(float normX, float normY, int rotation) {
        if (!connected.get() || !macroSessionActive.get()) return;
        if (outQueue.size() > 6) return;
        outQueue.offer("AIM_MOVE " + normX + " " + normY + " " + rotation);
    }

    public void aimUp() {
        if (!connected.get()) return;
        outQueue.offer("AIM_UP");
    }

    public void notifyTriggerReleased() {
        if (!connected.get()) return;
        outQueue.offer("TRIGGER_RELEASED");
    }

    public void stopHold() {
        macroSessionActive.set(false);
        outQueue.clear();
        if (!connected.get()) return;
        outQueue.offer("HOLD_STOP");
    }

    public void flushAll() {
        macroSessionActive.set(false);
        outQueue.clear();
        if (!connected.get()) return;
        outQueue.offer("FLUSH_ALL");
    }

    public void close() {
        closed.set(true);
        closeSocket();
    }

    private void connectionLoop() {
        while (!closed.get()) {
            try {
                Socket s = new Socket();
                s.connect(new InetSocketAddress("127.0.0.1", TouchBridgeServer.PORT), 500);
                s.setTcpNoDelay(true);
                socket = s;
                writer = new PrintWriter(s.getOutputStream(), true);
                BufferedReader reader = new BufferedReader(new InputStreamReader(s.getInputStream()));

                String hello = reader.readLine();
                if (hello == null || !hello.startsWith("READY")) {
                    closeSocket();
                    sleepQuiet(1500);
                    continue;
                }

                connected.set(true);
                notifyStatus(true);
                Log.d(TAG, "TouchBridge CONNECTED: " + hello);

                Thread rd = new Thread(() -> {
                    try {
                        String resp;
                        while ((resp = reader.readLine()) != null) {
                            if ("MACRO_DONE".equals(resp.trim())) {
                                Runnable doneCb = macroDoneListener;
                                if (doneCb != null) mainHandler.post(doneCb);
                            }
                        }
                    } catch (Exception ignored) {
                    } finally {
                        connected.set(false);
                        closeSocket();
                        outQueue.offer("__WAKE__");
                    }
                }, "TouchBridgeReader");
                rd.setDaemon(true);
                rd.start();

                while (!closed.get() && connected.get()) {
                    String cmd = outQueue.poll(1000, TimeUnit.MILLISECONDS);
                    if (cmd == null || "__WAKE__".equals(cmd)) continue;
                    PrintWriter w = writer;
                    if (w == null || w.checkError()) {
                        connected.set(false);
                        break;
                    }
                    w.println(cmd);
                    w.flush();
                }
            } catch (Exception ignored) {
                connected.set(false);
            } finally {
                if (connected.getAndSet(false)) {
                    Log.w(TAG, "TouchBridge DISCONNECTED");
                }
                notifyStatus(false);
                closeSocket();
                sleepQuiet(1200);
            }
        }
    }

    private void closeSocket() {
        try { if (socket != null) socket.close(); } catch (Exception ignored) {}
        socket = null;
        writer = null;
    }

    private void notifyStatus(boolean ok) {
        StatusListener l = statusListener;
        if (l != null) {
            mainHandler.post(() -> l.onBridgeStatusChanged(ok));
        }
    }

    private static void sleepQuiet(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }
}

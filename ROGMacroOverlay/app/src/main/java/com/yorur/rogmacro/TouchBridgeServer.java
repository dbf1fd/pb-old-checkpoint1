package com.yorur.rogmacro;

import java.io.BufferedReader;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Shell-UID (adb / Shizuku, zero-root) multi-touch evdev daemon.
 * Supports simultaneous multi-point macro sequences (TAP, DOWN, UP, SLEEP) across up to
 * 4 concurrent hardware MT Protocol B slots (Slots 12..15) + Aim Drag (Slot 11),
 * while leaving Slot 0 completely free for the user's held trigger button.
 */
public final class TouchBridgeServer {
    public static final int PORT = 27915;

    private static final short EV_SYN = 0;
    private static final short EV_KEY = 1;
    private static final short EV_ABS = 3;

    private static final short SYN_REPORT = 0;
    private static final short BTN_TOUCH = 330;
    private static final short ABS_MT_SLOT = 47;
    private static final short ABS_MT_POSITION_X = 53;
    private static final short ABS_MT_POSITION_Y = 54;
    private static final short ABS_MT_TRACKING_ID = 57;

    private static final int AIM_SLOT = 11;
    private static final int MACRO_SLOT_BASE = 12;
    private static final int MACRO_SLOT_COUNT = 4; // Slots 12, 13, 14, 15

    private static final int OP_TAP = 1;
    private static final int OP_DOWN = 2;
    private static final int OP_UP = 3;
    private static final int OP_SLEEP = 4;

    private static final class Op {
        final int kind;
        final int targetIdx;
        final long ms;

        Op(int kind, int targetIdx, long ms) {
            this.kind = kind;
            this.targetIdx = targetIdx;
            this.ms = ms;
        }
    }

    private final String devicePath;
    private final int minX, maxX, minY, maxY;
    private final boolean is64Bit;

    private final Object holdLock = new Object();
    private final Object evLock = new Object();

    private volatile boolean runningMacro = false;
    private volatile long runGen = 0L;
    private volatile boolean curLoop = true;
    private volatile boolean curTouchHeld = true;
    private volatile int[] curTargetRawX = new int[]{16384};
    private volatile int[] curTargetRawY = new int[]{16384};
    private volatile Op[] curOps = new Op[]{
            new Op(OP_TAP, 0, 1L),
            new Op(OP_SLEEP, 0, 5L),
            new Op(OP_TAP, 0, 90L),
            new Op(OP_SLEEP, 0, 5L)
    };

    private final boolean[] macroSlotDown = new boolean[MACRO_SLOT_COUNT];
    private volatile boolean aimDown = false;
    private boolean btnTouchByBridge = false;
    private int trackingSeq = 2000;
    private int aimMovesCount = 0;
    private volatile PrintWriter activeClientWriter;

    private FileOutputStream evOut;

    public static void main(String[] args) {
        try {
            TouchBridgeServer server = new TouchBridgeServer();
            server.run();
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(1);
        }
    }

    private TouchBridgeServer() throws Exception {
        String arch = System.getProperty("os.arch", "x86_64").toLowerCase();
        this.is64Bit = arch.contains("64");

        TouchDeviceInfo info = detectTouchDevice();
        this.devicePath = info.path;
        this.minX = info.minX;
        this.maxX = info.maxX;
        this.minY = info.minY;
        this.maxY = info.maxY;

        this.evOut = new FileOutputStream(this.devicePath);
        forceReleaseAllVirtualSlots();
        System.out.println("TouchBridgeServer READY dev=" + devicePath
                + " x=" + minX + ".." + maxX + " y=" + minY + ".." + maxY
                + " 64bit=" + is64Bit + " port=" + PORT);
        System.out.flush();
    }

    private void run() throws Exception {
        Thread worker = new Thread(this::macroWorkerLoop, "MacroEvdevWorker");
        worker.setPriority(Thread.MAX_PRIORITY);
        worker.setDaemon(true);
        worker.start();

        ServerSocket ss = new ServerSocket(PORT, 8, InetAddress.getByName("127.0.0.1"));
        while (true) {
            Socket sock = ss.accept();
            sock.setTcpNoDelay(true);
            Thread t = new Thread(() -> handleClient(sock), "BridgeClient");
            t.setDaemon(true);
            t.start();
        }
    }

    private void handleClient(Socket sock) {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(sock.getInputStream()));
             PrintWriter pw = new PrintWriter(sock.getOutputStream(), true)) {
            activeClientWriter = pw;
            pw.println("READY " + devicePath);
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                if (line.equals("PING")) {
                    pw.println("PONG");
                } else if (line.startsWith("MACRO_START ")) {
                    handleMacroStart(line);
                    pw.println("OK_START");
                } else if (line.startsWith("HOLD_START ")) {
                    handleLegacyHoldStart(line);
                    pw.println("OK_START");
                } else if (line.equals("HOLD_STOP")) {
                    handleHoldStop(false);
                    pw.println("OK_STOP");
                } else if (line.equals("FLUSH_ALL")) {
                    handleHoldStop(true);
                    pw.println("OK_FLUSH");
                } else if (line.equals("TRIGGER_RELEASED")) {
                    curTouchHeld = false;
                    releaseAimIfDown();
                } else if (line.startsWith("AIM_DOWN ")) {
                    handleAimCmd(line, true);
                } else if (line.startsWith("AIM_MOVE ")) {
                    handleAimCmd(line, false);
                } else if (line.equals("AIM_UP")) {
                    releaseAimIfDown();
                }
            }
        } catch (Exception ignored) {
        } finally {
            handleHoldStop(true);
            try { sock.close(); } catch (Exception ignored) {}
        }
    }

    /**
     * Format: MACRO_START <rot> <touchHeld:0|1> <loop:0|1> <targets> <ops>
     *   targets: 0:0.86,0.62;1:0.68,0.84;2:0.56,0.84
     *   ops:     T:0:59,S:5,D:1,S:17,D:2,S:1,U:1,S:175,U:2,S:5
     */
    private void handleMacroStart(String line) {
        String[] parts = line.split("\\s+");
        if (parts.length < 6) return;
        try {
            int rot = Integer.parseInt(parts[1]);
            boolean touchHeld = "1".equals(parts[2]);
            boolean loop = "1".equals(parts[3]);

            String[] tgtEntries = parts[4].split(";");
            int[] rxs = new int[Math.max(1, tgtEntries.length)];
            int[] rys = new int[Math.max(1, tgtEntries.length)];
            for (int i = 0; i < tgtEntries.length; i++) {
                String e = tgtEntries[i];
                int colon = e.indexOf(':');
                String coords = colon >= 0 ? e.substring(colon + 1) : e;
                String[] xy = coords.split(",");
                if (xy.length >= 2) {
                    int[] raw = normToRaw(Float.parseFloat(xy[0]), Float.parseFloat(xy[1]), rot);
                    rxs[i] = raw[0];
                    rys[i] = raw[1];
                }
            }

            String[] opToks = parts[5].split(",");
            Op[] parsed = new Op[opToks.length];
            int count = 0;
            for (String tok : opToks) {
                String[] f = tok.split(":");
                if (f.length >= 3 && "T".equals(f[0])) {
                    parsed[count++] = new Op(OP_TAP, Integer.parseInt(f[1]), Math.max(1L, Long.parseLong(f[2])));
                } else if (f.length >= 2 && "D".equals(f[0])) {
                    parsed[count++] = new Op(OP_DOWN, Integer.parseInt(f[1]), 1L);
                } else if (f.length >= 2 && "U".equals(f[0])) {
                    parsed[count++] = new Op(OP_UP, Integer.parseInt(f[1]), 1L);
                } else if (f.length >= 2 && "S".equals(f[0])) {
                    parsed[count++] = new Op(OP_SLEEP, 0, Math.max(1L, Long.parseLong(f[1])));
                }
            }
            if (count == 0) return;
            Op[] ops = new Op[count];
            System.arraycopy(parsed, 0, ops, 0, count);

            synchronized (holdLock) {
                curTargetRawX = rxs;
                curTargetRawY = rys;
                curTouchHeld = touchHeld;
                curLoop = loop;
                curOps = ops;
                runGen++;
                runningMacro = true;
                holdLock.notifyAll();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void handleLegacyHoldStart(String line) {
        String[] parts = line.split("\\s+");
        if (parts.length < 5) return;
        try {
            float nx = Float.parseFloat(parts[1]);
            float ny = Float.parseFloat(parts[2]);
            int rot = Integer.parseInt(parts[3]);
            boolean touchHeld = "1".equals(parts[4]);
            int[] raw = normToRaw(nx, ny, rot);
            Op[] ops = new Op[]{
                    new Op(OP_TAP, 0, 1L), new Op(OP_SLEEP, 0, 5L),
                    new Op(OP_TAP, 0, 90L), new Op(OP_SLEEP, 0, 5L)
            };
            synchronized (holdLock) {
                curTargetRawX = new int[]{raw[0]};
                curTargetRawY = new int[]{raw[1]};
                curTouchHeld = touchHeld;
                curLoop = true;
                curOps = ops;
                runGen++;
                runningMacro = true;
                holdLock.notifyAll();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void handleHoldStop(boolean forceFlushAll) {
        synchronized (holdLock) {
            if (runningMacro) {
                runningMacro = false;
                runGen++;
                holdLock.notifyAll();
            }
        }
        if (forceFlushAll) {
            forceReleaseAllVirtualSlots();
        } else {
            releaseAllMacroSlots(curTouchHeld);
            releaseAimIfDown();
        }
    }

    /**
     * Unconditionally releases every virtual slot (Aim Slot 11 + Macro Slots 12..15)
     * so no ghost touch can ever remain stuck after stopping or closing the overlay.
     */
    private void forceReleaseAllVirtualSlots() {
        synchronized (evLock) {
            try {
                ByteBuffer bb = allocPacket(12);
                putEvent(bb, EV_ABS, ABS_MT_SLOT, AIM_SLOT);
                putEvent(bb, EV_ABS, ABS_MT_TRACKING_ID, -1);
                for (int i = 0; i < MACRO_SLOT_COUNT; i++) {
                    putEvent(bb, EV_ABS, ABS_MT_SLOT, MACRO_SLOT_BASE + i);
                    putEvent(bb, EV_ABS, ABS_MT_TRACKING_ID, -1);
                    macroSlotDown[i] = false;
                }
                btnTouchByBridge = false;
                aimDown = false;
                putEvent(bb, EV_ABS, ABS_MT_SLOT, 0);
                putEvent(bb, EV_SYN, SYN_REPORT, 0);
                evOut.write(bb.array());
                evOut.flush();
                System.out.println("BRIDGE_FLUSH_ALL");
                System.out.flush();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void macroWorkerLoop() {
        while (true) {
            long myGen;
            synchronized (holdLock) {
                while (!runningMacro) {
                    try { holdLock.wait(); } catch (InterruptedException ignored) {}
                }
                myGen = runGen;
            }

            int cycles = 0;
            while (isGenActive(myGen)) {
                Op[] ops = curOps;
                int[] rxs = curTargetRawX;
                int[] rys = curTargetRawY;
                boolean touchHeld = curTouchHeld;
                boolean aborted = false;

                for (Op op : ops) {
                    if (!isGenActive(myGen)) {
                        aborted = true;
                        break;
                    }
                    int tIdx = Math.max(0, Math.min(rxs.length - 1, op.targetIdx));
                    int slotIdx = tIdx % MACRO_SLOT_COUNT;

                    if (op.kind == OP_TAP) {
                        if (!pressMacroSlot(slotIdx, rxs[tIdx], rys[tIdx], myGen)) {
                            aborted = true;
                            break;
                        }
                        if (!interruptibleWait(op.ms, myGen)) {
                            aborted = true;
                            break;
                        }
                        releaseMacroSlot(slotIdx);
                    } else if (op.kind == OP_DOWN) {
                        if (!pressMacroSlot(slotIdx, rxs[tIdx], rys[tIdx], myGen)) {
                            aborted = true;
                            break;
                        }
                    } else if (op.kind == OP_UP) {
                        releaseMacroSlot(slotIdx);
                    } else if (op.kind == OP_SLEEP) {
                        if (!interruptibleWait(op.ms, myGen)) {
                            aborted = true;
                            break;
                        }
                    }
                }

                // Safety: release any macro slot still down at end of cycle
                releaseAllMacroSlots(curTouchHeld);
                if (aborted) break;

                cycles++;
                if (cycles == 1 || cycles % 5 == 0) {
                    System.out.println("BRIDGE_CYCLE=" + cycles + " targets=" + rxs.length + " ops=" + ops.length + " loop=" + curLoop);
                    System.out.flush();
                }

                if (!curLoop) {
                    synchronized (holdLock) {
                        if (runGen == myGen) runningMacro = false;
                    }
                    notifyClientDone();
                    break;
                }
            }

            releaseAllMacroSlots(curTouchHeld);
            releaseAimIfDown();
            System.out.println("BRIDGE_STOP cycles=" + cycles);
            System.out.flush();
        }
    }

    private void notifyClientDone() {
        PrintWriter pw = activeClientWriter;
        if (pw != null) {
            try {
                pw.println("MACRO_DONE");
                pw.flush();
            } catch (Exception ignored) {
            }
        }
    }

    private boolean isGenActive(long gen) {
        return runningMacro && runGen == gen;
    }

    private boolean interruptibleWait(long ms, long gen) {
        if (ms <= 0L) return isGenActive(gen);
        long deadline = System.nanoTime() + ms * 1_000_000L;
        synchronized (holdLock) {
            while (runningMacro && runGen == gen) {
                long remNs = deadline - System.nanoTime();
                if (remNs <= 0L) return true;
                long waitMs = remNs / 1_000_000L;
                int waitNs = (int) (remNs % 1_000_000L);
                try {
                    holdLock.wait(waitMs, waitNs);
                } catch (InterruptedException ignored) {
                }
            }
            return false;
        }
    }

    private int activeMacroSlotCount() {
        int c = 0;
        for (boolean b : macroSlotDown) if (b) c++;
        return c;
    }

    private boolean pressMacroSlot(int slotIdx, int rawX, int rawY, long expectedGen) {
        synchronized (evLock) {
            if (!isGenActive(expectedGen)) return false;
            try {
                int hwSlot = MACRO_SLOT_BASE + slotIdx;
                boolean needBtnTouch = !curTouchHeld && !btnTouchByBridge && activeMacroSlotCount() == 0 && !aimDown;
                trackingSeq++;
                if (trackingSeq > 60000) trackingSeq = 2000;

                int count = needBtnTouch ? 7 : 6;
                ByteBuffer bb = allocPacket(count);
                putEvent(bb, EV_ABS, ABS_MT_SLOT, hwSlot);
                putEvent(bb, EV_ABS, ABS_MT_TRACKING_ID, trackingSeq);
                putEvent(bb, EV_ABS, ABS_MT_POSITION_X, rawX);
                putEvent(bb, EV_ABS, ABS_MT_POSITION_Y, rawY);
                if (needBtnTouch) {
                    putEvent(bb, EV_KEY, BTN_TOUCH, 1);
                    btnTouchByBridge = true;
                }
                putEvent(bb, EV_ABS, ABS_MT_SLOT, 0);
                putEvent(bb, EV_SYN, SYN_REPORT, 0);
                evOut.write(bb.array());
                evOut.flush();
                macroSlotDown[slotIdx] = true;
                return true;
            } catch (Exception e) {
                e.printStackTrace();
                return false;
            }
        }
    }

    private void releaseMacroSlot(int slotIdx) {
        synchronized (evLock) {
            if (!macroSlotDown[slotIdx]) return;
            try {
                macroSlotDown[slotIdx] = false;
                int hwSlot = MACRO_SLOT_BASE + slotIdx;
                // Never emit BTN_TOUCH=0: releasing BTN_TOUCH cancels the player's
                // physical movement finger on Slot 0. MT Protocol B tracks per-slot
                // release via ABS_MT_TRACKING_ID = -1.
                if (activeMacroSlotCount() == 0 && !aimDown) {
                    btnTouchByBridge = false;
                }
                ByteBuffer bb = allocPacket(4);
                putEvent(bb, EV_ABS, ABS_MT_SLOT, hwSlot);
                putEvent(bb, EV_ABS, ABS_MT_TRACKING_ID, -1);
                putEvent(bb, EV_ABS, ABS_MT_SLOT, 0);
                putEvent(bb, EV_SYN, SYN_REPORT, 0);
                evOut.write(bb.array());
                evOut.flush();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void releaseAllMacroSlots(boolean touchHeld) {
        synchronized (evLock) {
            int downCount = activeMacroSlotCount();
            if (downCount == 0 && !btnTouchByBridge) return;
            try {
                // Never emit BTN_TOUCH=0 so physical fingers on Slot 0..10 stay held.
                btnTouchByBridge = false;
                int eventCount = downCount * 2 + 2;
                ByteBuffer bb = allocPacket(eventCount);
                for (int i = 0; i < MACRO_SLOT_COUNT; i++) {
                    if (macroSlotDown[i]) {
                        putEvent(bb, EV_ABS, ABS_MT_SLOT, MACRO_SLOT_BASE + i);
                        putEvent(bb, EV_ABS, ABS_MT_TRACKING_ID, -1);
                        macroSlotDown[i] = false;
                    }
                }
                putEvent(bb, EV_ABS, ABS_MT_SLOT, 0);
                putEvent(bb, EV_SYN, SYN_REPORT, 0);
                evOut.write(bb.array());
                evOut.flush();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private int[] normToRaw(float nx, float ny, int rot) {
        nx = clamp01(nx);
        ny = clamp01(ny);
        float tx = nx, ty = ny;
        if (rot == 1) {
            tx = 1f - ny;
            ty = nx;
        } else if (rot == 2) {
            tx = 1f - nx;
            ty = 1f - ny;
        } else if (rot == 3) {
            tx = ny;
            ty = 1f - nx;
        }
        int rx = Math.round(minX + tx * (maxX - minX));
        int ry = Math.round(minY + ty * (maxY - minY));
        return new int[]{rx, ry};
    }

    private void handleAimCmd(String line, boolean isDown) {
        // Guard against stale AIM_MOVE / AIM_DOWN arriving after HOLD_STOP (prevents ghost stuck finger!)
        if (!runningMacro) return;
        if (!isDown && !aimDown) return;

        String[] parts = line.split("\\s+");
        if (parts.length < 4) return;
        try {
            float nx = Float.parseFloat(parts[1]);
            float ny = Float.parseFloat(parts[2]);
            int rot = Integer.parseInt(parts[3]);
            int[] raw = normToRaw(nx, ny, rot);
            synchronized (evLock) {
                if (!runningMacro) return;
                if (isDown) {
                    trackingSeq++;
                    if (trackingSeq > 60000) trackingSeq = 2000;
                    ByteBuffer bb = allocPacket(6);
                    putEvent(bb, EV_ABS, ABS_MT_SLOT, AIM_SLOT);
                    putEvent(bb, EV_ABS, ABS_MT_TRACKING_ID, trackingSeq);
                    putEvent(bb, EV_ABS, ABS_MT_POSITION_X, raw[0]);
                    putEvent(bb, EV_ABS, ABS_MT_POSITION_Y, raw[1]);
                    putEvent(bb, EV_ABS, ABS_MT_SLOT, 0);
                    putEvent(bb, EV_SYN, SYN_REPORT, 0);
                    evOut.write(bb.array());
                    evOut.flush();
                    aimDown = true;
                    aimMovesCount = 0;
                } else if (aimDown) {
                    ByteBuffer bb = allocPacket(5);
                    putEvent(bb, EV_ABS, ABS_MT_SLOT, AIM_SLOT);
                    putEvent(bb, EV_ABS, ABS_MT_POSITION_X, raw[0]);
                    putEvent(bb, EV_ABS, ABS_MT_POSITION_Y, raw[1]);
                    putEvent(bb, EV_ABS, ABS_MT_SLOT, 0);
                    putEvent(bb, EV_SYN, SYN_REPORT, 0);
                    evOut.write(bb.array());
                    evOut.flush();
                    aimMovesCount++;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void releaseAimIfDown() {
        synchronized (evLock) {
            if (!aimDown) return;
            try {
                ByteBuffer bb = allocPacket(4);
                putEvent(bb, EV_ABS, ABS_MT_SLOT, AIM_SLOT);
                putEvent(bb, EV_ABS, ABS_MT_TRACKING_ID, -1);
                putEvent(bb, EV_ABS, ABS_MT_SLOT, 0);
                putEvent(bb, EV_SYN, SYN_REPORT, 0);
                evOut.write(bb.array());
                evOut.flush();
                aimDown = false;
                System.out.println("AIM_UP moves=" + aimMovesCount);
                System.out.flush();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private ByteBuffer allocPacket(int eventCount) {
        int stride = is64Bit ? 24 : 16;
        return ByteBuffer.allocate(eventCount * stride).order(ByteOrder.LITTLE_ENDIAN);
    }

    private void putEvent(ByteBuffer bb, short type, short code, int value) {
        if (is64Bit) {
            bb.putLong(0L);
            bb.putLong(0L);
        } else {
            bb.putInt(0);
            bb.putInt(0);
        }
        bb.putShort(type);
        bb.putShort(code);
        bb.putInt(value);
    }

    private static float clamp01(float v) {
        return Math.max(0.01f, Math.min(0.99f, v));
    }

    private static class TouchDeviceInfo {
        String path = "/dev/input/event4";
        int minX = 0, maxX = 32767;
        int minY = 0, maxY = 32767;
    }

    private static TouchDeviceInfo detectTouchDevice() {
        TouchDeviceInfo best = new TouchDeviceInfo();
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"getevent", "-p"});
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            String curDev = null;
            boolean hasSlot = false;
            int xMin = 0, xMax = 0, yMin = 0, yMax = 0;

            while ((line = br.readLine()) != null) {
                String t = line.trim();
                if (t.startsWith("add device")) {
                    if (curDev != null && hasSlot && xMax > xMin && yMax > yMin) {
                        best.path = curDev;
                        best.minX = xMin;
                        best.maxX = xMax;
                        best.minY = yMin;
                        best.maxY = yMax;
                        break;
                    }
                    int idx = t.indexOf("/dev/input/");
                    curDev = idx >= 0 ? t.substring(idx).trim() : null;
                    hasSlot = false;
                    xMin = xMax = yMin = yMax = 0;
                } else if (t.contains("002f") && t.contains("max")) {
                    hasSlot = true;
                } else if (t.contains("0035") && t.contains("max")) {
                    xMin = parseAxis(t, "min");
                    xMax = parseAxis(t, "max");
                } else if (t.contains("0036") && t.contains("max")) {
                    yMin = parseAxis(t, "min");
                    yMax = parseAxis(t, "max");
                }
            }
            if (curDev != null && hasSlot && xMax > xMin && yMax > yMin && best.maxX == 32767) {
                best.path = curDev;
                best.minX = xMin;
                best.maxX = xMax;
                best.minY = yMin;
                best.maxY = yMax;
            }
            p.destroy();
        } catch (Exception ignored) {
        }
        return best;
    }

    private static int parseAxis(String line, String key) {
        int i = line.indexOf(key + " ");
        if (i < 0) return 0;
        String sub = line.substring(i + key.length() + 1).trim();
        int end = 0;
        while (end < sub.length() && (sub.charAt(end) == '-' || Character.isDigit(sub.charAt(end)))) {
            end++;
        }
        try {
            return Integer.parseInt(sub.substring(0, end));
        } catch (Exception e) {
            return 0;
        }
    }
}

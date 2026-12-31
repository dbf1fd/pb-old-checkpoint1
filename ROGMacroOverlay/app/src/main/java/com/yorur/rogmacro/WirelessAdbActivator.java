package com.yorur.rogmacro;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbStream;

/**
 * In-app Android 11+ Wireless Debugging (ADB TLS + SPAKE2) activator — Panda Mouse Pro / Mantis style.
 * Discovers _adb-tls-pairing._tcp via NsdManager, pops a 6-digit RemoteInput notification,
 * pairs & connects locally (no PC, no root), and launches TouchBridgeServer as uid=2000.
 */
public final class WirelessAdbActivator {
    private static final String TAG = "ROGMacroADB";
    public static final String CHANNEL_ID = "rog_wireless_adb";
    public static final int NOTIF_ID = 7915;
    public static final String ACTION_SUBMIT_PAIR = "com.yorur.rogmacro.ACTION_SUBMIT_PAIR";
    public static final String EXTRA_HOST = "host";
    public static final String EXTRA_PORT = "port";
    public static final String KEY_PAIR_CODE = "pair_code";

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile LocalAdbManager adbManager;
    private static NsdManager nsdManager;
    private static NsdManager.DiscoveryListener discoveryListener;
    private static volatile boolean discovering = false;
    private static volatile String lastDiscoveredHost = "127.0.0.1";
    private static volatile int lastDiscoveredPairPort = -1;
    private static volatile Callback activeCallback;

    public interface Callback {
        void onProgress(String msg);
        void onDone(boolean ok, String msg);
    }

    private WirelessAdbActivator() {}

    public static String getLastDiscoveredHost() {
        return lastDiscoveredHost;
    }

    public static int getLastDiscoveredPairPort() {
        return lastDiscoveredPairPort;
    }

    public static boolean isDiscovering() {
        return discovering;
    }

    private static synchronized LocalAdbManager getManager(Context ctx) throws Exception {
        if (adbManager == null) {
            adbManager = new LocalAdbManager(ctx.getApplicationContext());
        }
        return adbManager;
    }

    public static void startPairingDiscovery(Context ctx, Callback cb) {
        Context app = ctx.getApplicationContext();
        activeCallback = cb;
        stopPairingDiscovery();
        ensureChannel(app);

        try {
            nsdManager = (NsdManager) app.getSystemService(Context.NSD_SERVICE);
            if (nsdManager == null) {
                postProgress(cb, "ไม่พบ NsdManager — กรอกพอร์ตและรหัส 6 หลักเองได้");
                return;
            }
            discoveryListener = new NsdManager.DiscoveryListener() {
                @Override public void onStartDiscoveryFailed(String serviceType, int errorCode) {
                    discovering = false;
                    postProgress(cb, "สแกนหาพอร์ตอัตโนมัติไม่สำเร็จ (" + errorCode + ") — กรอกเองได้");
                }
                @Override public void onStopDiscoveryFailed(String serviceType, int errorCode) {
                    discovering = false;
                }
                @Override public void onDiscoveryStarted(String regType) {
                    discovering = true;
                    showWaitingNotification(app);
                    postProgress(cb, "กำลังรอสัญญาณจับคู่ Wireless Debugging...");
                }
                @Override public void onDiscoveryStopped(String serviceType) {
                    discovering = false;
                }
                @Override public void onServiceFound(NsdServiceInfo serviceInfo) {
                    if (serviceInfo == null) return;
                    try {
                        nsdManager.resolveService(serviceInfo, new NsdManager.ResolveListener() {
                            @Override public void onResolveFailed(NsdServiceInfo info, int errorCode) {
                                Log.w(TAG, "resolve failed: " + errorCode);
                            }
                            @Override public void onServiceResolved(NsdServiceInfo info) {
                                if (info == null || info.getHost() == null) return;
                                String host = info.getHost().getHostAddress();
                                int port = info.getPort();
                                if (host == null || host.isEmpty() || port <= 0) return;
                                lastDiscoveredHost = host;
                                lastDiscoveredPairPort = port;
                                Log.d(TAG, "Discovered pairing service: " + host + ":" + port);
                                showPairingCodeNotification(app, host, port);
                                postProgress(cb, "เจอพอร์ตจับคู่แล้ว (" + host + ":" + port + ") — กรอกรหัส 6 หลักได้เลย");
                            }
                        });
                    } catch (Exception e) {
                        Log.w(TAG, "resolveService error", e);
                    }
                }
                @Override public void onServiceLost(NsdServiceInfo serviceInfo) {}
            };
            nsdManager.discoverServices("_adb-tls-pairing._tcp.", NsdManager.PROTOCOL_DNS_SD, discoveryListener);
        } catch (Exception e) {
            Log.w(TAG, "startPairingDiscovery error", e);
            postProgress(cb, "เริ่มสแกนไม่ได้: " + e.getMessage());
        }
    }

    public static void stopPairingDiscovery() {
        discovering = false;
        if (nsdManager != null && discoveryListener != null) {
            try {
                nsdManager.stopServiceDiscovery(discoveryListener);
            } catch (Exception ignored) {
            }
            discoveryListener = null;
        }
    }

    public static void pairAndStartBridge(Context ctx, String host, int pairPort, String pairingCode, Callback cb) {
        Context app = ctx.getApplicationContext();
        final Callback targetCb = cb != null ? cb : activeCallback;
        final String cleanHost = (host == null || host.trim().isEmpty()) ? "127.0.0.1" : host.trim();
        final String cleanCode = pairingCode == null ? "" : pairingCode.replaceAll("[^0-9]", "");

        if (pairPort <= 0 || cleanCode.length() != 6) {
            postDone(targetCb, false, "กรุณากรอกพอร์ตและรหัสจับคู่ 6 หลักให้ครบ");
            return;
        }

        EXEC.execute(() -> {
            try {
                stopPairingDiscovery();
                ensureChannel(app);
                showStatusNotification(app, "กำลังจับคู่ Wireless Debugging...", "พอร์ต " + pairPort);
                postProgress(targetCb, "กำลังจับคู่ " + cleanHost + ":" + pairPort + " ...");

                LocalAdbManager mgr = getManager(app);
                boolean paired = mgr.pair(cleanHost, pairPort, cleanCode);
                if (!paired) {
                    String err = "จับคู่ไม่สำเร็จ — ตรวจสอบรหัส 6 หลักและเปิด Wireless Debugging ค้างไว้";
                    showStatusNotification(app, "จับคู่ไม่สำเร็จ", err);
                    postDone(targetCb, false, err);
                    return;
                }

                postProgress(targetCb, "จับคู่สำเร็จ! กำลังเชื่อมต่อ ADB และเปิด Multi-Touch Engine...");
                showStatusNotification(app, "จับคู่สำเร็จ!", "กำลังเปิด Multi-Touch Engine...");

                boolean connected = mgr.autoConnect(app, 8000);
                if (!connected) {
                    String err = "จับคู่ผ่านแล้ว แต่เชื่อม ADB ไม่ติด (ลองปิด-เปิด Wireless Debugging แล้วกด 'เชื่อมต่ออัตโนมัติ')";
                    showStatusNotification(app, "เชื่อม ADB ไม่ติด", err);
                    postDone(targetCb, false, err);
                    return;
                }

                String out = launchBridgeOverAdb(app, mgr);
                boolean ready = waitForLocalBridge(3500);
                if (ready) {
                    String okMsg = "เปิด Multi-Touch Engine สำเร็จ! เดิน + กดค้าง + ลากจอได้เต็มระบบแล้ว";
                    showStatusNotification(app, "Multi-Touch พร้อมใช้งาน", okMsg);
                    postDone(targetCb, true, okMsg);
                } else {
                    String err = "รัน Bridge ไม่ขึ้น: " + (out.isEmpty() ? "ไม่มี output" : out);
                    showStatusNotification(app, "รัน Bridge ไม่ขึ้น", err);
                    postDone(targetCb, false, err);
                }
            } catch (Throwable t) {
                Log.e(TAG, "pairAndStartBridge failed", t);
                String err = "ผิดพลาด: " + (t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
                showStatusNotification(app, "เปิด Multi-Touch ไม่สำเร็จ", err);
                postDone(targetCb, false, err);
            }
        });
    }

    public static void autoConnectAndStartBridge(Context ctx, Callback cb) {
        Context app = ctx.getApplicationContext();
        final Callback targetCb = cb != null ? cb : activeCallback;

        EXEC.execute(() -> {
            try {
                ensureChannel(app);
                postProgress(targetCb, "กำลังค้นหาและเชื่อม Wireless Debugging อัตโนมัติ...");
                LocalAdbManager mgr = getManager(app);

                boolean connected = false;
                try {
                    connected = mgr.autoConnect(app, 7000);
                } catch (Throwable ignored) {
                }
                if (!connected) {
                    // Fallback: try classic ADB-over-TCP 5555 (e.g., BlueStacks / emulators)
                    try {
                        connected = mgr.connect("127.0.0.1", 5555);
                    } catch (Throwable ignored) {
                    }
                }
                if (!connected) {
                    String err = "เชื่อมต่อไม่สำเร็จ — เปิด Wireless Debugging และจับคู่รหัส 6 หลักก่อน";
                    postDone(targetCb, false, err);
                    return;
                }

                postProgress(targetCb, "เชื่อม ADB แล้ว กำลังเปิด Multi-Touch Engine...");
                String out = launchBridgeOverAdb(app, mgr);
                boolean ready = waitForLocalBridge(3500);
                if (ready) {
                    String okMsg = "Multi-Touch Engine พร้อมใช้งานแล้ว! เดิน + กดค้างได้ปกติ";
                    showStatusNotification(app, "Multi-Touch พร้อมใช้งาน", okMsg);
                    postDone(targetCb, true, okMsg);
                } else {
                    postDone(targetCb, false, "เปิด Bridge ไม่ขึ้น: " + (out.isEmpty() ? "ตรวจสอบสิทธิ์ shell" : out));
                }
            } catch (Throwable t) {
                Log.e(TAG, "autoConnectAndStartBridge failed", t);
                postDone(targetCb, false, "เชื่อมต่อไม่สำเร็จ: " + (t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName()));
            }
        });
    }

    private static String launchBridgeOverAdb(Context app, LocalAdbManager mgr) throws Exception {
        String pkg = app.getPackageName();
        String cmd = "APK=$(pm path " + pkg + " | head -n 1 | cut -d: -f2 | tr -d '\\r'); "
                + "pkill -f '[c]om.yorur.rogmacro.TouchBridgeServer' 2>/dev/null || true; "
                + "nohup sh -c \"CLASSPATH=$APK /system/bin/app_process / com.yorur.rogmacro.TouchBridgeServer >/data/local/tmp/rog_bridge.log 2>&1\" "
                + "</dev/null >/dev/null 2>&1 & "
                + "sleep 1; cat /data/local/tmp/rog_bridge.log";

        StringBuilder sb = new StringBuilder();
        try (AdbStream stream = mgr.openStream("shell:" + cmd);
             BufferedReader br = new BufferedReader(new InputStreamReader(stream.openInputStream(), StandardCharsets.UTF_8))) {
            while (true) {
                String line;
                try {
                    line = br.readLine();
                } catch (java.io.IOException eof) {
                    // libadb-android AdbStream.read() throws IOException("Stream closed.") on normal EOF
                    break;
                }
                if (line == null) break;
                if (sb.length() > 0) sb.append('\n');
                sb.append(line);
                if (sb.length() > 400) break;
            }
        } catch (java.io.IOException ignoredOnClose) {
        }
        Log.d(TAG, "Bridge launch output: " + sb);
        return sb.toString().trim();
    }

    private static boolean waitForLocalBridge(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (MacroAccessibilityService.isBridgeConnected()) return true;
            try {
                java.net.Socket s = new java.net.Socket();
                s.connect(new java.net.InetSocketAddress("127.0.0.1", TouchBridgeServer.PORT), 250);
                s.close();
                return true;
            } catch (Exception ignored) {
            }
            try { Thread.sleep(250); } catch (InterruptedException ignored) {}
        }
        return MacroAccessibilityService.isBridgeConnected();
    }

    private static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Wireless Debugging Activation", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("จับคู่ Wireless Debugging เพื่อเปิดระบบ Multi-Touch (เดิน+กดค้าง)");
            nm.createNotificationChannel(ch);
        }
    }

    private static void showWaitingNotification(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(ctx, CHANNEL_ID)
                : new Notification.Builder(ctx);
        b.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("ROG Multi-Touch: รอการจับคู่")
                .setContentText("ไปที่ Wireless Debugging -> กด 'จับคู่อุปกรณ์ด้วยรหัสจับคู่'")
                .setOngoing(false)
                .setAutoCancel(true);
        try {
            nm.notify(NOTIF_ID, b.build());
        } catch (SecurityException ignored) {
        }
    }

    private static void showPairingCodeNotification(Context ctx, String host, int port) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        RemoteInput remoteInput = new RemoteInput.Builder(KEY_PAIR_CODE)
                .setLabel("กรอกรหัสจับคู่ 6 หลัก")
                .build();

        Intent replyIntent = new Intent(ctx, WirelessPairReceiver.class);
        replyIntent.setAction(ACTION_SUBMIT_PAIR);
        replyIntent.putExtra(EXTRA_HOST, host);
        replyIntent.putExtra(EXTRA_PORT, port);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags |= PendingIntent.FLAG_MUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(ctx, 1001, replyIntent, flags);

        Notification.Action action = new Notification.Action.Builder(
                android.R.drawable.ic_menu_send, "กรอกรหัส 6 หลัก", pi)
                .addRemoteInput(remoteInput)
                .build();

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(ctx, CHANNEL_ID)
                : new Notification.Builder(ctx);
        b.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("เจอพอร์ตจับคู่แล้ว (" + port + ")")
                .setContentText("แตะ 'กรอกรหัส 6 หลัก' ด้านล่างเพื่อเปิด Multi-Touch ทันที")
                .addAction(action)
                .setAutoCancel(false);
        try {
            nm.notify(NOTIF_ID, b.build());
        } catch (SecurityException ignored) {
        }
    }

    private static void showStatusNotification(Context ctx, String title, String msg) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(ctx, CHANNEL_ID)
                : new Notification.Builder(ctx);
        b.setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(msg)
                .setAutoCancel(true);
        try {
            nm.notify(NOTIF_ID, b.build());
        } catch (SecurityException ignored) {
        }
    }

    private static void postProgress(Callback cb, String msg) {
        if (cb != null) MAIN.post(() -> cb.onProgress(msg));
    }

    private static void postDone(Callback cb, boolean ok, String msg) {
        if (cb != null) MAIN.post(() -> cb.onDone(ok, msg));
    }

    // =========================================================================
    // Concrete AbsAdbConnectionManager with persistent RSA-2048 Key + X.509 Cert
    // =========================================================================
    private static final class LocalAdbManager extends AbsAdbConnectionManager {
        private final PrivateKey privateKey;
        private final Certificate certificate;

        LocalAdbManager(Context ctx) throws Exception {
            setApi(Build.VERSION.SDK_INT);
            File keyFile = new File(ctx.getFilesDir(), "rog_adb_key.pk8");
            File certFile = new File(ctx.getFilesDir(), "rog_adb_cert.der");
            PrivateKey loadedKey = null;
            Certificate loadedCert = null;

            if (keyFile.exists() && certFile.exists()) {
                try {
                    byte[] keyBytes = readAll(keyFile);
                    byte[] certBytes = readAll(certFile);
                    KeyFactory kf = KeyFactory.getInstance("RSA");
                    loadedKey = kf.generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
                    CertificateFactory cf = CertificateFactory.getInstance("X.509");
                    loadedCert = cf.generateCertificate(new java.io.ByteArrayInputStream(certBytes));
                } catch (Exception e) {
                    Log.w(TAG, "Regenerating ADB keypair", e);
                }
            }

            if (loadedKey == null || loadedCert == null) {
                KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
                kpg.initialize(2048, new SecureRandom());
                KeyPair kp = kpg.generateKeyPair();
                loadedKey = kp.getPrivate();
                loadedCert = generateSelfSignedCert(kp.getPublic(), kp.getPrivate());
                writeAll(keyFile, loadedKey.getEncoded());
                writeAll(certFile, loadedCert.getEncoded());
            }

            this.privateKey = loadedKey;
            this.certificate = loadedCert;
        }

        @Override
        protected PrivateKey getPrivateKey() {
            return privateKey;
        }

        @Override
        protected Certificate getCertificate() {
            return certificate;
        }

        @Override
        protected String getDeviceName() {
            return "ROGMacroOverlay";
        }

        private static Certificate generateSelfSignedCert(PublicKey pub, PrivateKey priv) throws Exception {
            // AlgorithmIdentifier: sha256WithRSAEncryption (1.2.840.113549.1.1.11) + NULL
            byte[] sigAlgId = derSeq(
                    new byte[]{0x06, 0x09, 0x2A, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xF7, 0x0D, 0x01, 0x01, 0x0B},
                    new byte[]{0x05, 0x00}
            );
            // Subject / Issuer Name: CN=ROGMacroOverlay
            byte[] cnAttr = derSeq(
                    new byte[]{0x06, 0x03, 0x55, 0x04, 0x03},
                    derTlv(0x0C, "ROGMacroOverlay".getBytes(StandardCharsets.UTF_8))
            );
            byte[] name = derSeq(derTlv(0x31, cnAttr));
            // Validity: 2024-01-01 to 2049-12-31 (UTCTime)
            byte[] validity = derSeq(
                    derTlv(0x17, "240101000000Z".getBytes(StandardCharsets.US_ASCII)),
                    derTlv(0x17, "491231235959Z".getBytes(StandardCharsets.US_ASCII))
            );
            // Serial number (positive 63-bit integer)
            BigInteger sn = new BigInteger(63, new SecureRandom()).add(BigInteger.ONE);
            byte[] serial = derTlv(0x02, sn.toByteArray());
            // Version [0] EXPLICIT INTEGER 2 (v3)
            byte[] version = derTlv(0xA0, new byte[]{0x02, 0x01, 0x02});
            // SubjectPublicKeyInfo (already DER-encoded)
            byte[] spki = pub.getEncoded();

            byte[] tbs = derSeq(version, serial, sigAlgId, name, validity, name, spki);

            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(priv);
            signer.update(tbs);
            byte[] sigBytes = signer.sign();

            byte[] bitString = new byte[sigBytes.length + 1];
            bitString[0] = 0x00;
            System.arraycopy(sigBytes, 0, bitString, 1, sigBytes.length);

            byte[] fullCert = derSeq(tbs, sigAlgId, derTlv(0x03, bitString));
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            return cf.generateCertificate(new ByteArrayInputStream(fullCert));
        }

        private static byte[] derSeq(byte[]... parts) throws Exception {
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            for (byte[] p : parts) body.write(p);
            return derTlv(0x30, body.toByteArray());
        }

        private static byte[] derTlv(int tag, byte[] content) throws Exception {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(tag);
            int len = content.length;
            if (len < 128) {
                out.write(len);
            } else if (len < 256) {
                out.write(0x81);
                out.write(len);
            } else {
                out.write(0x82);
                out.write((len >> 8) & 0xFF);
                out.write(len & 0xFF);
            }
            out.write(content);
            return out.toByteArray();
        }

        private static byte[] readAll(File f) throws Exception {
            byte[] buf = new byte[(int) f.length()];
            try (FileInputStream fis = new FileInputStream(f)) {
                int off = 0;
                while (off < buf.length) {
                    int n = fis.read(buf, off, buf.length - off);
                    if (n < 0) break;
                    off += n;
                }
            }
            return buf;
        }

        private static void writeAll(File f, byte[] data) throws Exception {
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(data);
                fos.flush();
            }
        }
    }
}

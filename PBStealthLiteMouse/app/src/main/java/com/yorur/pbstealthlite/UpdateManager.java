package com.yorur.pbstealthlite;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/** Auto-update: checks /api/v1/android-fulloption/update/manifest, downloads, verifies SHA-256, installs via PackageInstaller. */
final class UpdateManager {
    interface Callback { void onResult(String status, String message); }
    private UpdateManager() {}

    static JSONObject fetchManifest() throws Exception {
        LicenseClient.HttpReply r = LicenseClient.get(LicenseClient.SERVER + "/api/v1/android-fulloption/update/manifest", 8000);
        if (r.code != 200) return null;
        JSONObject o = new JSONObject(r.body);
        if (!o.optBoolean("ok", false)) return null;
        return o.optJSONObject("manifest");
    }

    private static String hex(byte[] data) {
        char[] map = "0123456789abcdef".toCharArray();
        StringBuilder sb = new StringBuilder(data.length * 2);
        for (byte b : data) sb.append(map[(b >> 4) & 15]).append(map[b & 15]);
        return sb.toString();
    }

    private static String sha256File(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] buf = new byte[16384];
        try (FileInputStream in = new FileInputStream(f)) {
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return hex(md.digest());
    }

    static void downloadAndInstall(final Context ctx, final JSONObject manifest, final Callback cb) {
        new Thread(() -> {
            File apk = new File(ctx.getFilesDir(), "pbmb-update.apk");
            try {
                final String url = manifest.optString("url", "");
                final String sha = manifest.optString("sha256", "").toLowerCase();
                if (url.isEmpty() || sha.length() != 64) { cb.onResult("error", "manifest ไม่ถูกต้อง"); return; }
                if (Build.VERSION.SDK_INT >= 26 && !ctx.getPackageManager().canRequestPackageInstalls()) {
                    cb.onResult("permission", "ต้องอนุญาตติดตั้งจากแหล่งที่ไม่รู้จัก");
                    return;
                }
                boolean reuse = false;
                try { reuse = apk.isFile() && sha.equals(sha256File(apk)); } catch (Throwable ignored) {}
                if (!reuse) {
                    if (apk.exists()) apk.delete();
                    HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                    conn.setConnectTimeout(15000); conn.setReadTimeout(30000); conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent", "PBMB/" + MainActivity.VERSION_LABEL);
                    int code = conn.getResponseCode();
                    if (code != 200) { conn.disconnect(); cb.onResult("error", "ดาวน์โหลดไม่สำเร็จ HTTP " + code); return; }
                    MessageDigest md = MessageDigest.getInstance("SHA-256");
                    try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(apk)) {
                        byte[] buf = new byte[16384]; int n;
                        while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); md.update(buf, 0, n); }
                    } finally { conn.disconnect(); }
                    String actual = hex(md.digest());
                    if (!actual.equalsIgnoreCase(sha)) { apk.delete(); cb.onResult("error", "SHA-256 ของ APK ไม่ตรง"); return; }
                }
                PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                sp.setAppPackageName(ctx.getPackageName());
                int sid = pi.createSession(sp);
                try {
                    Intent intent = new Intent(ctx, InstallResultReceiver.class);
                    intent.setAction("com.yorur.pbstealthlite.INSTALL_RESULT");
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    PendingIntent pending = PendingIntent.getBroadcast(ctx, sid, intent, flags);
                    try (PackageInstaller.Session session = pi.openSession(sid)) {
                        try (FileInputStream fin = new FileInputStream(apk);
                             OutputStream os = session.openWrite("base.apk", 0, apk.length())) {
                            byte[] buf = new byte[16384]; int n;
                            while ((n = fin.read(buf)) > 0) os.write(buf, 0, n);
                            session.fsync(os);
                        }
                        session.commit(pending.getIntentSender());
                    }
                } catch (Throwable t) {
                    try { pi.abandonSession(sid); } catch (Throwable ignored) {}
                    throw t;
                }
                cb.onResult("installing", "กำลังติดตั้งอัปเดต...");
            } catch (Throwable t) {
                cb.onResult("error", "อัปเดตไม่สำเร็จ: " + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()));
            }
        }, "pbmb-update").start();
    }
}

package com.yorur.pbstealthgecko;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Zero-payload RAM-only vault: fetches the encrypted extension payload from the
 * license server after license activation, verifies SHA-256, and decrypts in RAM.
 * No payload binary is bundled inside the APK.
 */
final class AssetVault {
    private static final String CERT = "c35128116f2cfb553c5006c507ffd1ac010194e2df01b1dd4694017bfa8062eb";
    private static final String SALT = "yorur-pbgecko-vault-2026";
    private static final String AAD = "pbgecko:bg:v1";
    private static final byte[] MAGIC = "PBVAULT1".getBytes(StandardCharsets.US_ASCII);
    private static final int IV_LEN = 12;
    private static final int TAG_LEN = 16;
    private static volatile String cachedBackground;

    private AssetVault() {}

    static boolean isLoaded() {
        String s = cachedBackground;
        return s != null && !s.isEmpty();
    }

    static void clear() {
        synchronized (AssetVault.class) {
            cachedBackground = null;
        }
    }

    static void loadFromRemote(Context ctx, String key, String hwid) throws Exception {
        if (key == null || key.trim().isEmpty()) throw new IllegalStateException("missing license key");
        JSONObject reqBody = new JSONObject();
        reqBody.put("key", key.trim());
        reqBody.put("hwid", hwid == null ? "" : hwid);
        reqBody.put("platform", "android");
        reqBody.put("client", LicenseClient.CLIENT_LABEL);
        reqBody.put("app_version", MainActivity.VERSION_LABEL);
        reqBody.put("game", LicenseClient.GAME);
        byte[] payloadBytes = reqBody.toString().getBytes(StandardCharsets.UTF_8);

        byte[] file = null;
        String serverSha = "";
        Exception lastErr = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(LicenseClient.SERVER + "/api/v1/payload");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(15000);
                conn.setDoOutput(true);
                conn.setUseCaches(false);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setRequestProperty("Cache-Control", "no-cache");
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payloadBytes);
                }
                int code = conn.getResponseCode();
                if (code == 423 || code == 401 || code == 403) {
                    String errMsg = readServerMessage(conn.getErrorStream());
                    if (code == 423) throw new SecurityException(errMsg.isEmpty() ? "ระบบปิดปรับปรุงชั่วคราว" : errMsg);
                    throw new SecurityException(errMsg.isEmpty() ? "คีย์ไม่ถูกต้องหรือไม่มีสิทธิ์โหลดระบบ (HTTP " + code + ")" : errMsg);
                }
                if (code < 200 || code >= 300) {
                    String errMsg = readServerMessage(conn.getErrorStream());
                    throw new IllegalStateException(errMsg.isEmpty() ? "payload HTTP " + code : errMsg);
                }
                serverSha = conn.getHeaderField("X-Payload-Sha256");
                try (InputStream in = conn.getInputStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    file = out.toByteArray();
                }
                break;
            } catch (SecurityException se) {
                throw se;
            } catch (Exception e) {
                lastErr = e;
                if (attempt < 2) {
                    try { Thread.sleep(600L * (attempt + 1)); } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        if (file == null) throw (lastErr != null ? lastErr : new IllegalStateException("payload download failed"));

        if (serverSha != null && serverSha.length() == 64) {
            String actualSha = sha256Hex(file);
            if (!actualSha.equalsIgnoreCase(serverSha.trim())) {
                throw new SecurityException("payload checksum mismatch");
            }
        }

        String decrypted = decryptVault(file);
        synchronized (AssetVault.class) {
            cachedBackground = decrypted;
        }
    }

    static String backgroundSource(Context ctx) throws Exception {
        String source = cachedBackground;
        if (source == null || source.isEmpty()) {
            throw new IllegalStateException("runtime payload not loaded (activate license first)");
        }
        return source;
    }

    private static String readServerMessage(InputStream in) {
        if (in == null) return "";
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while (out.size() < 8192 && (n = in.read(buf)) > 0) out.write(buf, 0, n);
            String raw = out.toString("UTF-8").trim();
            if (raw.isEmpty()) return "";
            try {
                JSONObject o = new JSONObject(raw);
                String msg = o.optString("message", "").trim();
                if (!msg.isEmpty()) return msg;
                String reason = o.optString("reason", "").trim();
                return "lockdown".equals(reason) ? "ระบบปิดปรับปรุงชั่วคราว" : reason;
            } catch (Throwable ignored) {
                return raw.length() > 200 ? raw.substring(0, 200) : raw;
            }
        } catch (Throwable ignored) {
            return "";
        } finally {
            try { in.close(); } catch (Throwable ignored) {}
        }
    }

    private static String decryptVault(byte[] file) throws Exception {
        if (file.length < MAGIC.length + IV_LEN + TAG_LEN) throw new IllegalStateException("vault too small");
        for (int i = 0; i < MAGIC.length; i++) {
            if (file[i] != MAGIC[i]) throw new IllegalStateException("vault magic");
        }
        byte[] key = MessageDigest.getInstance("SHA-256")
                .digest((CERT + ":" + SALT).getBytes(StandardCharsets.UTF_8));
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                new GCMParameterSpec(TAG_LEN * 8, file, MAGIC.length, IV_LEN));
        cipher.updateAAD(AAD.getBytes(StandardCharsets.UTF_8));
        byte[] plain = cipher.doFinal(file, MAGIC.length + IV_LEN,
                file.length - MAGIC.length - IV_LEN);
        if (plain.length == 0) throw new IllegalStateException("vault empty");
        return new String(plain, StandardCharsets.UTF_8);
    }

    private static String sha256Hex(byte[] data) throws Exception {
        byte[] dig = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder(dig.length * 2);
        for (byte b : dig) sb.append(String.format(Locale.US, "%02x", b & 0xff));
        return sb.toString();
    }
}

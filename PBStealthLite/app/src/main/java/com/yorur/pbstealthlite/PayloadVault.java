package com.yorur.pbstealthlite;

import android.content.Context;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * RAM-only payload vault.
 * pbfo2: gzip -> HMAC-SHA256 XOR mask -> AES-256-GCM (inner, APK secret + salt)
 *        -> AES-256-GCM outer2 (token_sig|hwid|key|nonce) -> AES-256-GCM outer1 (token_sig|hwid|key).
 * pbfo1: legacy single AES-256-GCM envelope kept for fallback/old workers.
 */
final class PayloadVault {
    private static final String AAD_PBFO1 = "pbfo1:android-fulloption";
    private static final String AAD_OUTER1 = "pbfo2:outer1:android-fulloption";
    private static final String AAD_OUTER2_PREFIX = "pbfo2:outer2:android-fulloption:";
    private static final String AAD_INNER = "pbf2:inner:android-fulloption";
    private static final String INNER_CERT_A = "b941dc94df9d8dd0c84d06a1";
    private static final String INNER_CERT_B = "a3bba91d2bccc8399839aaa7e588b81028803944";
    private static final String INNER_SALT = "fd1241eca46b945b741d587b6d343c2d";
    private static final String INNER_XOR_B64 = "rGlanL7ubU13SfQxCc00wlj0BeuMt9YXQVLB0ANb5AA=";
    private static final int MAX_PLAIN = 8 * 1024 * 1024;

    private static volatile String cachedCode;

    private PayloadVault() {}

    static void clear() { synchronized (PayloadVault.class) { cachedCode = null; } }
    static boolean isLoaded() { String s = cachedCode; return s != null && !s.isEmpty(); }
    static String source() {
        String s = cachedCode;
        if (s == null || s.isEmpty()) throw new IllegalStateException("payload not loaded");
        return s;
    }

    private static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    private static byte[] sha256(String text) throws Exception {
        return sha256(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(String.format(Locale.ROOT, "%02x", x & 255));
        return sb.toString();
    }

    private static byte[] aesGcmDecrypt(byte[] key, byte[] iv, byte[] aad, byte[] ct) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(aad);
        return cipher.doFinal(ct);
    }

    private static byte[] xorStream(byte[] masked, String saltHex) throws Exception {
        byte[] key = Base64.decode(INNER_XOR_B64, Base64.DEFAULT);
        byte[] out = new byte[masked.length];
        Mac mac = Mac.getInstance("HmacSHA256");
        for (int b = 0; b * 32 < masked.length; b++) {
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] block = mac.doFinal(("pbf2-xor:" + saltHex + ":" + b).getBytes(StandardCharsets.UTF_8));
            int off = b * 32;
            for (int i = 0; i < 32 && off + i < masked.length; i++) {
                out[off + i] = (byte) (masked[off + i] ^ block[i]);
            }
        }
        return out;
    }

    private static byte[] gunzip(byte[] gz) throws Exception {
        GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(gz));
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(1024, gz.length * 2));
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > MAX_PLAIN) throw new SecurityException("payload too large");
        }
        in.close();
        return out.toByteArray();
    }

    private static byte[] decryptPbfo2(JSONObject r, String tokenSig, String hwid, String key, String tokenKeyUpper) throws Exception {
        String nonce = r.optString("nonce", "").toLowerCase(Locale.ROOT);
        if (!nonce.matches("[0-9a-f]{32}")) throw new SecurityException("payload nonce malformed");
        byte[] iv1 = Base64.decode(r.optString("iv1_b64", ""), Base64.DEFAULT);
        byte[] iv2 = Base64.decode(r.optString("iv2_b64", ""), Base64.DEFAULT);
        byte[] ct = Base64.decode(r.optString("ct_b64", ""), Base64.DEFAULT);
        if (iv1.length != 12 || iv2.length != 12 || ct.length < 16) throw new SecurityException("payload envelope malformed");
        String hwidTrim = hwid == null ? "" : hwid.trim();
        byte[] k1 = sha256("pbfo2-outer1|" + tokenSig + "|" + hwidTrim + "|" + tokenKeyUpper);
        byte[] k2 = sha256("pbfo2-outer2|" + tokenSig + "|" + hwidTrim + "|" + tokenKeyUpper + "|" + nonce);
        byte[] ct1 = aesGcmDecrypt(k2, iv2, (AAD_OUTER2_PREFIX + nonce).getBytes(StandardCharsets.UTF_8), ct);
        byte[] blob = aesGcmDecrypt(k1, iv1, AAD_OUTER1.getBytes(StandardCharsets.UTF_8), ct1);
        if (blob.length < 88) throw new SecurityException("payload container malformed");
        if (blob[0] != 'P' || blob[1] != 'B' || blob[2] != 'F' || blob[3] != 'I' || blob[4] != 'L' || blob[5] != 'E' || blob[6] != '2' || blob[7] != 0) {
            throw new SecurityException("payload container magic invalid");
        }
        int plainLen = ((blob[8] & 255) << 24) | ((blob[9] & 255) << 16) | ((blob[10] & 255) << 8) | (blob[11] & 255);
        if (plainLen <= 0 || plainLen > MAX_PLAIN) throw new SecurityException("payload length invalid");
        String headerSha = hex(Arrays.copyOfRange(blob, 12, 44));
        byte[] salt = Arrays.copyOfRange(blob, 44, 60);
        byte[] ivInner = Arrays.copyOfRange(blob, 60, 72);
        byte[] ctInner = Arrays.copyOfRange(blob, 72, blob.length);
        String saltHex = hex(salt);
        byte[] innerKey = sha256(INNER_CERT_A + INNER_CERT_B + ":" + INNER_SALT + ":" + saltHex);
        byte[] masked = aesGcmDecrypt(innerKey, ivInner, AAD_INNER.getBytes(StandardCharsets.UTF_8), ctInner);
        byte[] plain = gunzip(xorStream(masked, saltHex));
        if (plain.length != plainLen) throw new SecurityException("payload size mismatch");
        if (!hex(sha256(plain)).equalsIgnoreCase(headerSha)) throw new SecurityException("payload inner checksum mismatch");
        String respSha = r.optString("sha256", "").toLowerCase(Locale.ROOT);
        if (!respSha.isEmpty() && !respSha.equalsIgnoreCase(headerSha)) throw new SecurityException("payload response checksum mismatch");
        return plain;
    }

    private static byte[] decryptPbfo1(JSONObject r, String tokenSig, String hwid, String key) throws Exception {
        byte[] iv = Base64.decode(r.optString("iv_b64", ""), Base64.DEFAULT);
        byte[] ct = Base64.decode(r.optString("ct_b64", ""), Base64.DEFAULT);
        if (iv.length != 12 || ct.length < 16) throw new SecurityException("payload envelope malformed");
        String material = tokenSig + "|" + (hwid == null ? "" : hwid.trim()) + "|" + key.toUpperCase(Locale.ROOT);
        byte[] keyBytes = sha256(material);
        return aesGcmDecrypt(keyBytes, iv, AAD_PBFO1.getBytes(StandardCharsets.UTF_8), ct);
    }

    static void loadFromRemote(Context ctx, String key, String hwid) throws Exception {
        String k = key == null ? "" : key.trim();
        if (k.isEmpty()) throw new IllegalStateException("missing license key");
        JSONObject req = new JSONObject();
        req.put("key", k);
        req.put("hwid", hwid == null ? "" : hwid);
        req.put("platform", LicenseClient.PLATFORM);
        req.put("client", LicenseClient.CLIENT_LABEL);
        req.put("app_version", MainActivity.VERSION_LABEL);
        req.put("payload_enc", "pbfo2");
        req.put("game", LicenseClient.GAME);
        LicenseClient.HttpReply rep = LicenseClient.post(LicenseClient.SERVER + "/api/v1/payload", req.toString(), 15000);
        JSONObject r;
        try { r = new JSONObject(rep.body); } catch (Throwable e) { throw new SecurityException("payload response invalid (HTTP " + rep.code + ")"); }
        if (!r.optBoolean("ok", false)) {
            if (rep.code == 423) throw new RuntimeException(r.optString("message", "ระบบปิดปรับปรุงชั่วคราว"));
            throw new SecurityException(r.optString("message", LicenseClient.friendly(r.optString("reason", "HTTP " + rep.code))));
        }
        String enc = r.optString("enc", "");
        if (!"pbfo2".equals(enc) && !"pbfo1".equals(enc)) throw new SecurityException("payload encryption unsupported");
        String tokenPayload = r.optString("token_payload_b64", "");
        String tokenSig = r.optString("token_sig_b64", "");
        long serverTime = r.optLong("server_time", 0);
        if (!LicenseClient.tokenValid(tokenPayload, tokenSig, k, hwid, serverTime)) throw new SecurityException("payload token invalid");
        String expectSha = r.optString("sha256", "").toLowerCase(Locale.ROOT);
        int expectBytes = r.optInt("bytes", 0);
        String tokenKeyUpper = k.toUpperCase(Locale.ROOT);
        byte[] plain;
        if ("pbfo2".equals(enc)) plain = decryptPbfo2(r, tokenSig, hwid, k, tokenKeyUpper);
        else plain = decryptPbfo1(r, tokenSig, hwid, k);
        if (expectBytes > 0 && plain.length != expectBytes) throw new SecurityException("payload size mismatch");
        String sha = LicenseClient.sha256Hex(plain);
        if (!expectSha.isEmpty() && !sha.equalsIgnoreCase(expectSha)) throw new SecurityException("payload checksum mismatch");
        if (plain.length < 32) throw new SecurityException("payload empty");
        synchronized (PayloadVault.class) {
            cachedCode = new String(plain, StandardCharsets.UTF_8);
        }
    }
}

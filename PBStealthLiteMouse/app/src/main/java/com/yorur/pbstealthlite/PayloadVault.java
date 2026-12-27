package com.yorur.pbstealthlite;

import android.content.Context;
import android.util.Base64;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** RAM-only payload vault: fetches pbfo1 envelope, decrypts with per-session key derived from token_sig|hwid|key. */
final class PayloadVault {
    private static final String AAD = "pbfo1:android-fulloption";
    private static volatile String cachedCode;

    private PayloadVault() {}

    static void clear() { synchronized (PayloadVault.class) { cachedCode = null; } }
    static boolean isLoaded() { String s = cachedCode; return s != null && !s.isEmpty(); }
    static String source() {
        String s = cachedCode;
        if (s == null || s.isEmpty()) throw new IllegalStateException("payload not loaded");
        return s;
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
        req.put("game", LicenseClient.GAME);
        LicenseClient.HttpReply rep = LicenseClient.post(LicenseClient.SERVER + "/api/v1/payload", req.toString(), 15000);
        JSONObject r;
        try { r = new JSONObject(rep.body); } catch (Throwable e) { throw new SecurityException("payload response invalid (HTTP " + rep.code + ")"); }
        if (!r.optBoolean("ok", false)) {
            if (rep.code == 423) throw new RuntimeException(r.optString("message", "ระบบปิดปรับปรุงชั่วคราว"));
            throw new SecurityException(r.optString("message", LicenseClient.friendly(r.optString("reason", "HTTP " + rep.code))));
        }
        if (!"pbfo1".equals(r.optString("enc", ""))) throw new SecurityException("payload encryption unsupported");
        String tokenPayload = r.optString("token_payload_b64", "");
        String tokenSig = r.optString("token_sig_b64", "");
        long serverTime = r.optLong("server_time", 0);
        if (!LicenseClient.tokenValid(tokenPayload, tokenSig, k, hwid, serverTime)) throw new SecurityException("payload token invalid");
        String expectSha = r.optString("sha256", "").toLowerCase();
        int expectBytes = r.optInt("bytes", 0);
        byte[] iv = Base64.decode(r.optString("iv_b64", ""), Base64.DEFAULT);
        byte[] ct = Base64.decode(r.optString("ct_b64", ""), Base64.DEFAULT);
        if (iv.length != 12 || ct.length < 16) throw new SecurityException("payload envelope malformed");
        String material = tokenSig + "|" + (hwid == null ? "" : hwid.trim()) + "|" + k.toUpperCase();
        byte[] keyBytes = MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8));
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"), new GCMParameterSpec(128, iv));
        cipher.updateAAD(AAD.getBytes(StandardCharsets.UTF_8));
        byte[] plain = cipher.doFinal(ct);
        if (expectBytes > 0 && plain.length != expectBytes) throw new SecurityException("payload size mismatch");
        String sha = LicenseClient.sha256Hex(plain);
        if (!expectSha.isEmpty() && !sha.equalsIgnoreCase(expectSha)) throw new SecurityException("payload checksum mismatch");
        if (plain.length < 32) throw new SecurityException("payload empty");
        synchronized (PayloadVault.class) {
            cachedCode = new String(plain, StandardCharsets.UTF_8);
        }
    }
}

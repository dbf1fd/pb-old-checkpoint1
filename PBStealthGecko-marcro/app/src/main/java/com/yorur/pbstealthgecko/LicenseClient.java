package com.yorur.pbstealthgecko;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import android.util.Base64;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/** License client for the PB-LICENSE Cloudflare worker (discoard project). */
final class LicenseClient {
    static final String SERVER = "https://pb-license-server.l41nzxgen1c3.workers.dev";
    static final String CLIENT_LABEL = "ShootingPoint MOBILE (Macro)";
    static final String PLATFORM = "android_macro";
    static final String GAME = "shootingpoint";
    private static final String PUB_B64 = "bMVSuCT5U1MhhbT+wLfNhTDjXqfcL/dr6EdEXy0kyqc=";
    private static final String KEY_PREFS = "pbgecko_key_session";

    private LicenseClient() {}

    static final class Result {
        boolean ok;
        String reason = "";
        String plan = "";
        long expiresAt = 0;
        long serverTime = 0;
        String tokenPayload = "";
        String tokenSig = "";
    }

    static String hwid(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(KEY_PREFS, Context.MODE_PRIVATE);
        String cached = sp.getString("hwid", "");
        if (cached != null && cached.length() == 64) return cached;
        String androidId = "";
        try {
            androidId = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID);
        } catch (Throwable ignored) {
        }
        if (androidId == null) androidId = "";
        String seed = "pbgecko-android:" + androidId + ":" + Build.MANUFACTURER + ":" + Build.MODEL;
        String hw = sha256Hex(seed.getBytes(StandardCharsets.UTF_8));
        sp.edit().putString("hwid", hw).apply();
        return hw;
    }

    static Result activate(Context ctx, String key) {
        return call(ctx, "/api/v1/activate", key, 12000);
    }

    static Result heartbeat(Context ctx, String key) {
        return call(ctx, "/api/v1/heartbeat", key, 9000);
    }

    private static Result call(Context ctx, String path, String key, int timeoutMs) {
        Result out = new Result();
        String k = key == null ? "" : key.trim();
        if (k.isEmpty()) {
            out.reason = "ยังไม่ได้ใส่คีย์";
            return out;
        }
        String hw = hwid(ctx);
        try {
            JSONObject body = new JSONObject();
            body.put("key", k);
            body.put("hwid", hw);
            body.put("game", GAME);
            body.put("platform", PLATFORM);
            body.put("client", CLIENT_LABEL);
            body.put("app_version", MainActivity.VERSION_LABEL);
            HttpReply reply = null;
            Throwable lastError = null;
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    reply = post(SERVER + path, body.toString(), timeoutMs);
                    break;
                } catch (java.net.SocketTimeoutException e) {
                    lastError = e;
                } catch (java.io.IOException e) {
                    lastError = e;
                }
                if (attempt == 0) {
                    try {
                        Thread.sleep(600L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
            if (reply == null) {
                if (lastError instanceof java.net.SocketTimeoutException) {
                    out.reason = "เซิร์ฟเวอร์ไม่ตอบ (timeout)";
                } else {
                    out.reason = "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้"
                            + (lastError == null || lastError.getMessage() == null ? "" : ": " + lastError.getMessage());
                }
                return out;
            }
            JSONObject r;
            try {
                r = new JSONObject(reply.body);
            } catch (Throwable e) {
                out.reason = "การตอบกลับจากเซิร์ฟเวอร์ไม่ถูกต้อง (HTTP " + reply.code + ")";
                return out;
            }
            if (!r.optBoolean("ok", false)) {
                String reason = r.optString("reason", "HTTP " + reply.code);
                String srvMsg = r.optString("message", "");
                out.reason = "lockdown".equals(reason) && srvMsg != null && !srvMsg.trim().isEmpty()
                        ? srvMsg.trim()
                        : friendly(reason);
                return out;
            }
            out.plan = r.optString("plan", "");
            out.expiresAt = r.optLong("expires_at", 0);
            out.serverTime = r.optLong("server_time", 0);
            out.tokenPayload = r.optString("token_payload_b64", "");
            out.tokenSig = r.optString("token_sig_b64", "");
            if (!tokenValid(out, k, hw)) {
                out.reason = "การตอบกลับจากเซิร์ฟเวอร์ไม่ถูกต้อง (ลายเซ็น/ข้อมูลไม่ตรง)";
                return out;
            }
            long now = nowSec(out.serverTime);
            if (out.expiresAt > 0 && now >= out.expiresAt) {
                out.reason = "คีย์หมดอายุแล้ว";
                return out;
            }
            out.ok = true;
            return out;
        } catch (Throwable e) {
            out.reason = "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้: " + e.getMessage();
            return out;
        }
    }

    private static long nowSec(long serverTime) {
        long now = System.currentTimeMillis() / 1000L;
        if (serverTime <= 0 || Math.abs(serverTime - now) > 86400L) return now;
        return serverTime;
    }

    static boolean reportGuard(Context ctx, String key, String guardFile, String guardSha, String appVersion) {
        try {
            String k = key == null ? "" : key.trim();
            if (k.isEmpty()) return false;
            JSONObject body = new JSONObject();
            body.put("key", k);
            body.put("hwid", hwid(ctx));
            body.put("app_version", appVersion);
            body.put("guard_file", guardFile);
            body.put("guard_sha256", guardSha);
            body.put("game", GAME);
            body.put("platform", PLATFORM);
            body.put("client", CLIENT_LABEL);
            String payload = body.toString();
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    HttpReply reply = post(SERVER + "/api/v1/guard-report", payload, 6000);
                    if (reply.code >= 200 && reply.code < 300) return true;
                    if (reply.code >= 400 && reply.code < 500) return false;
                } catch (Throwable e) {
                    if (attempt == 1) return false;
                }
                if (attempt == 0) {
                    try {
                        Thread.sleep(500L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
            }
            return false;
        } catch (Throwable e) {
            return false;
        }
    }

    private static boolean tokenValid(Result r, String key, String hwid) {
        try {
            if (r.tokenPayload.isEmpty() || r.tokenSig.isEmpty()) return false;
            byte[] pub = Base64.decode(PUB_B64, Base64.DEFAULT);
            byte[] raw = Base64.decode(r.tokenPayload, Base64.DEFAULT);
            byte[] sig = Base64.decode(r.tokenSig, Base64.DEFAULT);
            if (!Ed25519.verify(pub, raw, sig)) return false;
            JSONObject p = new JSONObject(new String(raw, StandardCharsets.UTF_8));
            if (!p.optString("key", "").trim().equalsIgnoreCase(key.trim())) return false;
            if (!p.optString("hwid", "").trim().equalsIgnoreCase(hwid.trim())) return false;
            String plan = p.optString("plan", "");
            if (plan.isEmpty()) return false;
            if (!r.plan.isEmpty() && !plan.equalsIgnoreCase(r.plan)) return false;
            long pe = p.optLong("expires_at", 0);
            if (r.expiresAt > 0 && pe != r.expiresAt) return false;
            if (pe > 0 && r.expiresAt <= 0) return false;
            long issued = p.optLong("issued_at", 0);
            long exp = p.optLong("token_exp", 0);
            if (issued <= 0 || exp <= issued) return false;
            if (exp - issued > 72L * 3600L) return false;
            long now = nowSec(r.serverTime);
            if (issued > now + 300L) return false;
            if (exp <= now) return false;
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    private static final class HttpReply {
        int code;
        String body = "";
    }

    private static HttpReply post(String url, String json, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestMethod("POST");
            conn.setInstanceFollowRedirects(false);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Cache-Control", "no-store");
            conn.setRequestProperty("User-Agent", "PBStealthGecko/" + MainActivity.VERSION_LABEL + " (Android; " + CLIENT_LABEL + ")");
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
            HttpReply rep = new HttpReply();
            rep.code = conn.getResponseCode();
            InputStream is = rep.code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            rep.body = readBody(is, 1024 * 1024);
            return rep;
        } finally {
            conn.disconnect();
        }
    }

    private static String readBody(InputStream is, int maxChars) throws Exception {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
                if (sb.length() > maxChars) throw new java.io.IOException("response too large");
            }
        }
        return sb.toString();
    }

    static String friendly(String reason) {
        if (reason == null) return "ไม่ทราบสาเหตุ";
        switch (reason) {
            case "key_not_found": return "ไม่พบคีย์นี้ในระบบ";
            case "hwid_mismatch": return "คีย์นี้ผูกกับเครื่องอื่นแล้ว (ให้แอดมิน reset hwid)";
            case "key_banned": return "คีย์ถูกแบน";
            case "banned": return "คีย์ถูกแบน";
            case "key_revoked": return "คีย์ถูกเพิกถอน";
            case "key_expired": return "คีย์หมดอายุ";
            case "key_frozen": return "คีย์ถูกระงับชั่วคราว";
            case "ip_banned": return "IP นี้ถูกแบน";
            case "wrong_game": return "คีย์นี้ไม่รองรับเกม ShootingPoint";
            case "no_games_bound": return "คีย์นี้ไม่ได้ผูกกับเกม ShootingPoint";
            case "invalid_request": return "คำขอไม่ถูกต้อง";
            default: return reason;
        }
    }

    static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(data);
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format(Locale.US, "%02x", b & 0xff));
            return sb.toString();
        } catch (Throwable e) {
            return "";
        }
    }
}

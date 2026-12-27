package com.yorur.pbstealthlite;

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

/** PB-LICENSE client for PBMB THAILAND (platform android-fulloption). */
final class LicenseClient {
    static final String SERVER = "https://pb-license-server.l41nzxgen1c3.workers.dev";
    static final String CLIENT_LABEL = "PBMB THAILAND (Android)";
    static final String PLATFORM = "android-fulloption";
    static final String GAME = "shootingpoint";
    private static final String PUB_B64 = "bMVSuCT5U1MhhbT+wLfNhTDjXqfcL/dr6EdEXy0kyqc=";
    private static final String KEY_PREFS = "pbmb_license";
    private static final String PREF_NAME = "pbstealth_lite";

    private LicenseClient() {}

    static final class Result {
        boolean ok;
        int httpCode = 0;
        String reason = "";
        String plan = "";
        long expiresAt = 0;
        long serverTime = 0;
        String tokenPayload = "";
        String tokenSig = "";
        JSONObject raw = null;
    }

    static String hwid(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(KEY_PREFS, Context.MODE_PRIVATE);
        String cached = sp.getString("hwid", "");
        if (cached != null && cached.length() == 64) return cached;
        String androidId = "";
        try { androidId = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID); } catch (Throwable ignored) {}
        if (androidId == null) androidId = "";
        String seed = "pbmb-android:" + androidId + ":" + Build.MANUFACTURER + ":" + Build.MODEL;
        String hw = sha256Hex(seed.getBytes(StandardCharsets.UTF_8));
        sp.edit().putString("hwid", hw).apply();
        return hw;
    }

    static String savedKey(Context ctx) {
        return ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString("licenseKey", "");
    }

    static void saveKey(Context ctx, String key) {
        ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putString("licenseKey", key == null ? "" : key.trim()).apply();
    }

    static Result activate(Context ctx, String key) { return call(ctx, "/api/v1/activate", key, 12000); }
    static Result heartbeat(Context ctx, String key) { return call(ctx, "/api/v1/heartbeat", key, 9000); }

    private static Result call(Context ctx, String path, String key, int timeoutMs) {
        Result out = new Result();
        String k = key == null ? "" : key.trim();
        if (k.isEmpty()) { out.reason = "กรุณาใส่ License Key"; return out; }
        String hw = hwid(ctx);
        try {
            JSONObject body = new JSONObject();
            body.put("key", k);
            body.put("hwid", hw);
            body.put("game", GAME);
            body.put("platform", PLATFORM);
            body.put("client", CLIENT_LABEL);
            body.put("app_version", MainActivity.VERSION_LABEL);
            HttpReply reply = post(SERVER + path, body.toString(), timeoutMs);
            out.httpCode = reply.code;
            JSONObject r;
            try { r = new JSONObject(reply.body); } catch (Throwable e) { out.reason = "เซิร์ฟเวอร์ตอบกลับไม่ถูกต้อง (HTTP " + reply.code + ")"; return out; }
            out.raw = r;
            if (!r.optBoolean("ok", false)) {
                String reason = r.optString("reason", "HTTP " + reply.code);
                String srvMsg = r.optString("message", "").trim();
                out.reason = !srvMsg.isEmpty() ? srvMsg : friendly(reason);
                if ("lockdown".equals(reason)) { out.httpCode = 423; }
                else if ("key_revoked".equals(reason) || "key_expired".equals(reason) || "hwid_mismatch".equals(reason) || "key_frozen".equals(reason) || "key_banned".equals(reason) || "banned".equals(reason) || "ip_banned".equals(reason)) out.httpCode = 403;
                return out;
            }
            out.plan = r.optString("plan", "");
            out.expiresAt = r.optLong("expires_at", 0);
            out.serverTime = r.optLong("server_time", 0);
            out.tokenPayload = r.optString("token_payload_b64", "");
            out.tokenSig = r.optString("token_sig_b64", "");
            if (!tokenValid(out.tokenPayload, out.tokenSig, k, hw, out.serverTime)) {
                out.reason = "โทเค็นลิขสิทธิ์ไม่ถูกต้องหรือหมดอายุ";
                return out;
            }
            long now = nowSec(out.serverTime);
            if (out.expiresAt > 0 && now >= out.expiresAt) { out.reason = "คีย์หมดอายุแล้ว"; return out; }
            out.ok = true;
            return out;
        } catch (Throwable e) {
            out.reason = "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            return out;
        }
    }

    static JSONObject fetchAppConfig(Context ctx) throws Exception {
        HttpReply rep = get(SERVER + "/api/v1/app-config", 8000);
        return new JSONObject(rep.body);
    }

    static void sessionEnd(Context ctx, String key) {
        try {
            JSONObject b = new JSONObject();
            b.put("key", key == null ? "" : key);
            b.put("hwid", hwid(ctx));
            b.put("platform", PLATFORM);
            post(SERVER + "/api/v1/session/end", b.toString(), 4000);
        } catch (Throwable ignored) {}
    }

    static boolean reportGuard(Context ctx, String key, String guardFile, String guardSha) {
        try {
            String k = key == null ? "" : key.trim();
            if (k.isEmpty()) return false;
            JSONObject body = new JSONObject();
            body.put("key", k);
            body.put("hwid", hwid(ctx));
            body.put("app_version", MainActivity.VERSION_LABEL);
            body.put("guard_file", guardFile == null ? "" : guardFile);
            body.put("guard_sha256", guardSha == null ? "" : guardSha);
            body.put("game", GAME);
            body.put("platform", PLATFORM);
            body.put("client", CLIENT_LABEL);
            HttpReply r = post(SERVER + "/api/v1/guard-report", body.toString(), 6000);
            return r.code >= 200 && r.code < 300;
        } catch (Throwable e) { return false; }
    }

    static boolean tokenValid(String payloadB64, String sigB64, String key, String hwid, long serverTime) {
        try {
            if (payloadB64 == null || payloadB64.isEmpty() || sigB64 == null || sigB64.isEmpty()) return false;
            byte[] pub = Base64.decode(PUB_B64, Base64.DEFAULT);
            byte[] raw = Base64.decode(payloadB64, Base64.DEFAULT);
            byte[] sig = Base64.decode(sigB64, Base64.DEFAULT);
            if (!Ed25519.verify(pub, raw, sig)) return false;
            JSONObject p = new JSONObject(new String(raw, StandardCharsets.UTF_8));
            if (!p.optString("key", "").trim().equalsIgnoreCase(key.trim())) return false;
            if (!p.optString("hwid", "").trim().equalsIgnoreCase(hwid.trim())) return false;
            long issued = p.optLong("issued_at", 0);
            long exp = p.optLong("token_exp", 0);
            if (issued <= 0 || exp <= issued) return false;
            if (exp - issued > 72L * 3600L) return false;
            long now = nowSec(serverTime);
            if (issued > now + 300L) return false;
            if (exp <= now) return false;
            return true;
        } catch (Throwable e) { return false; }
    }

    private static long nowSec(long serverTime) {
        long now = System.currentTimeMillis() / 1000L;
        if (serverTime <= 0 || Math.abs(serverTime - now) > 86400L) return now;
        return serverTime;
    }

    static final class HttpReply { int code; String body = ""; }

    static HttpReply get(String url, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        try {
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Cache-Control", "no-store");
            conn.setRequestProperty("User-Agent", "PBMB/" + MainActivity.VERSION_LABEL + " (Android)");
            HttpReply rep = new HttpReply();
            rep.code = conn.getResponseCode();
            InputStream is = rep.code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            rep.body = readBody(is, 1024 * 1024);
            return rep;
        } finally { conn.disconnect(); }
    }

    static HttpReply post(String url, String json, int timeoutMs) throws Exception {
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
            conn.setRequestProperty("User-Agent", "PBMB/" + MainActivity.VERSION_LABEL + " (Android)");
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream os = conn.getOutputStream()) { os.write(bytes); }
            HttpReply rep = new HttpReply();
            rep.code = conn.getResponseCode();
            InputStream is = rep.code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            rep.body = readBody(is, 4 * 1024 * 1024);
            return rep;
        } finally { conn.disconnect(); }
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
            case "key_not_found": return "ไม่พบ License Key นี้";
            case "hwid_mismatch": return "HWID ไม่ตรงกับคีย์ (ติดต่อแอดมินเพื่อ reset hwid)";
            case "key_banned": case "banned": return "คีย์ถูกแบน";
            case "key_revoked": return "คีย์ถูกเพิกถอน";
            case "key_expired": return "คีย์หมดอายุ";
            case "key_frozen": return "คีย์ถูกระงับชั่วคราว";
            case "ip_banned": return "IP นี้ถูกแบน";
            case "wrong_game": return "คีย์นี้ไม่ได้ผูกกับ ShootingPoint";
            case "no_games_bound": return "คีย์นี้ไม่ได้ผูกกับ ShootingPoint";
            case "lockdown": return "ระบบปิดปรับปรุงชั่วคราว";
            case "invalid_request": return "คำขอไม่ถูกต้อง";
            default: return reason;
        }
    }

    static String sha256Hex(byte[] data) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format(Locale.US, "%02x", b & 0xff));
            return sb.toString();
        } catch (Throwable e) { return ""; }
    }
}

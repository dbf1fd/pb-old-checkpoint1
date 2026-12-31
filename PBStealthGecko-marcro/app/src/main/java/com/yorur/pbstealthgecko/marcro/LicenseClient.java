package com.yorur.pbstealthgecko.marcro;

import android.content.Context;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/* License / heartbeat / telemetry HTTP layer. Mirrors the request bodies the Cloudflare
   worker already accepts from the iOS and PC clients:
     POST /api/v1/activate   {key,hwid,game,platform,client,app_version}
     POST /api/v1/heartbeat  {key,hwid,...}
     POST /api/v1/payload    (handled by AssetVault)
     POST /api/v1/guard-report {key,hwid,guard_file,guard_sha256,app_version,...}
     POST /api/v1/ac-telemetry {key,hwid,...,incidents:{...}}   (needs the AC worker build)
   All calls are fire-and-forget on a caller-provided thread and never throw. */
public final class LicenseClient {
    public static final String SERVER = "https://pb-license-server.l41nzxgen1c3.workers.dev";
    private static final String TAG = "PBS";

    public static final int OK = 0;
    public static final int NET = 1;      /* transient: retry with backoff */
    public static final int SERVER5XX = 2;/* transient */
    public static final int REJECTED = 3; /* 401/403/404: key/hwid/platform */
    public static final int LOCKDOWN = 4; /* 423 */

    private static String hwidCache;

    private LicenseClient() {}

    /** Stable device id: android_id mixed with a per-install random UUID kept in prefs, so
     *  factory-reset-style churn does not look like ban evasion to our own backend. */
    public static String hwid(Context ctx) {
        if (hwidCache != null) return hwidCache;
        try {
            String androidId = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID);
            String persist = Prefs.getString(ctx, "deviceUuid", "");
            if (persist.isEmpty()) {
                persist = java.util.UUID.randomUUID().toString();
                Prefs.setString(ctx, "deviceUuid", persist);
            }
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(((androidId == null ? "none" : androidId) + "|" + persist)
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format(Locale.ROOT, "%02x", b));
            hwidCache = sb.toString();
        } catch (Exception e) {
            hwidCache = "unknown";
        }
        return hwidCache;
    }

    public static class Result {
        public final int code;
        public final boolean ok;
        public final String message;
        public final String plan;
        public final String expires;
        public Result(int code, boolean ok, String message, String plan, String expires) {
            this.code = code; this.ok = ok; this.message = message; this.plan = plan; this.expires = expires;
        }
    }

    public static Result activate(Context ctx, String key) {
        JSONObject body = base(ctx, key);
        return post(ctx, "/api/v1/activate", body, 15000, 20000);
    }

    public static Result heartbeat(Context ctx, String key) {
        JSONObject body = base(ctx, key);
        try {
            body.put("app_version", BuildConfig.VERSION_NAME);
            body.put("guard_file", GuardPolicyClient.activeFile(ctx));
        } catch (Exception ignored) {}
        return post(ctx, "/api/v1/heartbeat", body, 10000, 12000);
    }

    /** Reports a guard mismatch / AC counters. Best effort, never blocking. */
    public static void reportGuard(Context ctx, String key, String guardFile, String guardSha) {
        try {
            JSONObject body = base(ctx, key);
            body.put("guard_file", guardFile == null ? "" : guardFile);
            body.put("guard_sha256", guardSha == null ? "" : guardSha);
            body.put("app_version", BuildConfig.VERSION_NAME);
            post(ctx, "/api/v1/guard-report", body, 6000, 6000);
        } catch (Exception ignored) {}
    }

    public static void reportAc(Context ctx, String key, String mode, JSONObject counters) {
        try {
            JSONObject body = base(ctx, key);
            body.put("guard_file", GuardPolicyClient.activeFile(ctx));
            body.put("guard_sha256", GuardPolicyClient.activeSha(ctx));
            body.put("app_version", BuildConfig.VERSION_NAME);
            body.put("mode", mode == null ? "observe" : mode);
            body.put("incidents", counters == null ? new JSONObject() : counters);
            post(ctx, "/api/v1/ac-telemetry", body, 6000, 6000);
        } catch (Exception ignored) {}
    }

    /** Diagnostic event (one ac_incidents row: kind = event name, opcode 0). */
    public static void reportAcEvent(Context ctx, String key, String kind, String guardFile, String guardSha) {
        try {
            JSONObject body = base(ctx, key);
            body.put("guard_file", guardFile == null || guardFile.isEmpty() ? GuardPolicyClient.activeFile(ctx) : guardFile);
            body.put("guard_sha256", guardSha == null || guardSha.isEmpty() ? GuardPolicyClient.activeSha(ctx) : guardSha);
            body.put("app_version", BuildConfig.VERSION_NAME);
            body.put("mode", "diag");
            JSONObject inc = new JSONObject();
            String k = kind == null ? "diag" : kind.replaceAll("[^a-z0-9_.+-]", "").toLowerCase(Locale.ROOT);
            inc.put(k, 1);
            body.put("incidents", inc);
            post(ctx, "/api/v1/ac-telemetry", body, 6000, 6000);
        } catch (Exception ignored) {}
    }

    private static JSONObject base(Context ctx, String key) {
        JSONObject body = new JSONObject();
        try {
            body.put("key", key == null ? "" : key.trim());
            body.put("hwid", hwid(ctx));
            body.put("game", "shootingpoint");
            body.put("platform", BuildConfig.PAYLOAD_PLATFORM);
            body.put("client", "PBStealthGecko-marcro");
            body.put("app_version", BuildConfig.VERSION_NAME);
        } catch (Exception ignored) {}
        return body;
    }

    private static Result post(Context ctx, String path, JSONObject body, int connectMs, int readMs) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(SERVER + path).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(connectMs);
            c.setReadTimeout(readMs);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("User-Agent", "PBStealthGecko/" + BuildConfig.VERSION_NAME);
            try (OutputStream os = c.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int http = c.getResponseCode();
            InputStream in = http >= 400 ? c.getErrorStream() : c.getInputStream();
            byte[] raw = in == null ? new byte[0] : AssetVault.readAll(in);
            String text = new String(raw, StandardCharsets.UTF_8);
            JSONObject o = null;
            try { o = new JSONObject(text); } catch (Exception ignored) {}

            if (http == 423) {
                String m = o == null ? "" : o.optString("message", "");
                return new Result(LOCKDOWN, false, m.isEmpty() ? "ระบบปิดปรับปรุงชั่วคราว" : m, "", "");
            }
            if (http == 401 || http == 403 || http == 404) {
                String reason = o == null ? "unauthorized" : o.optString("reason", "unauthorized");
                return new Result(REJECTED, false, human(reason), "", "");
            }
            if (http >= 500) return new Result(SERVER5XX, false, "เซิร์ฟเวอร์ขัดข้องชั่วคราว", "", "");
            if (http < 200 || http > 299) return new Result(NET, false, "HTTP " + http, "", "");

            boolean ok = o == null || o.optBoolean("ok", true);
            String plan = o == null ? "" : o.optString("plan", "");
            String expires = o == null ? "" : o.optString("expires", o.optString("expires_at", ""));
            String message = o == null ? "" : o.optString("message", "");
            return new Result(OK, ok, message, plan, expires);
        } catch (Exception e) {
            Log.w(TAG, "post " + path + " failed: " + e.getClass().getSimpleName());
            return new Result(NET, false, "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้", "", "");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static String human(String reason) {
        switch (reason) {
            case "key_not_found": return "ไม่พบคีย์นี้";
            case "expired": return "คีย์หมดอายุ";
            case "disabled": case "banned": return "คีย์ถูกระงับ";
            case "locked": return "คีย์ถูกล็อกอุปกรณ์อื่น";
            case "hwid_mismatch": return "คีย์ผูกกับอุปกรณ์อื่น";
            case "platform_mismatch": return "คีย์ไม่ตรงกับแพลตฟอร์มนี้";
            case "used": return "คีย์ถูกใช้แล้ว";
            default: return "ไม่สำเร็จ (" + reason + ")";
        }
    }
}
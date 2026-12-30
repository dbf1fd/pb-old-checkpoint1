package com.yorur.rogmacrogecko;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** License gate for the paid app: key activation + periodic heartbeat against pb-license-server. */
final class LicenseGate {
    static final String SERVER = "https://pb-license-server.l41nzxgen1c3.workers.dev";
    private static final String GAME = "shootingpoint";
    private static final String PLATFORM = "android_macro_ext";
    private static final String CLIENT = "ShootingPoint APK-MACRO_EXTERNAL";
    private static final String PREF = "rog_macro_license";
    private static final String K_KEY = "key";
    private static final String K_EXP = "expires_at";
    private static final String K_PLAN = "plan";
    private static final String K_PLAT = "platform";
    private static final String K_UUID = "device_uuid";
    private static final long HEARTBEAT_MS = 5 * 60 * 1000L;
    private static final long HEARTBEAT_RETRY_MS = 60 * 1000L;

    interface Callback { void done(Result result); }

    static final class Result {
        final boolean ok;
        final boolean rejected;
        final String message;

        Result(boolean ok, boolean rejected, String message) {
            this.ok = ok;
            this.rejected = rejected;
            this.message = message == null ? "" : message;
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final CopyOnWriteArrayList<Consumer<String>> LOST = new CopyOnWriteArrayList<>();
    private static volatile Context heartbeatApp;
    private static volatile boolean heartbeatActive;
    private static volatile String hwidCache;

    private LicenseGate() {}

    static void addLostListener(Consumer<String> listener) {
        if (listener != null && !LOST.contains(listener)) LOST.add(listener);
    }

    static void removeLostListener(Consumer<String> listener) {
        LOST.remove(listener);
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    static String savedKey(Context ctx) {
        return prefs(ctx).getString(K_KEY, "");
    }

    /** Local validity from the stored expiry; heartbeat is what revokes or extends it online. */
    static boolean isLicensed(Context ctx) {
        if (savedKey(ctx).isEmpty()) return false;
        if (!PLATFORM.equals(prefs(ctx).getString(K_PLAT, ""))) return false;
        long expires = prefs(ctx).getLong(K_EXP, 0L);
        return expires <= 0L || System.currentTimeMillis() / 1000L < expires;
    }

    static boolean isActivated(Context ctx) {
        return !savedKey(ctx).isEmpty();
    }

    static void clear(Context ctx) {
        PayloadRuntime.clear();
        prefs(ctx).edit().remove(K_KEY).remove(K_EXP).remove(K_PLAN).remove(K_PLAT).apply();
    }

    static void activate(Context ctx, String rawKey, Callback cb) {
        final Context app = ctx.getApplicationContext();
        final String key = cleanKey(rawKey);
        if (key.length() < 6) {
            mainPost(cb, new Result(false, false, "กรุณากรอกคีย์ให้ครบ"));
            return;
        }
        new Thread(() -> {
            Result result = request(app, "/api/v1/activate", key, true);
            if (result.ok) {
                Result payloadRes = fetchPayload(app, key);
                if (!payloadRes.ok) {
                    PayloadRuntime.clear();
                    mainPost(cb, payloadRes);
                    return;
                }
                MacroStore.seedFromPayloadIfEmpty(app);
                startHeartbeat(app);
            }
            mainPost(cb, result);
        }, "license-activate").start();
    }

    private static Result fetchPayload(Context app, String key) {
        HttpURLConnection c = null;
        try {
            JSONObject body = new JSONObject();
            body.put("key", key);
            body.put("hwid", hwid(app));
            body.put("game", GAME);
            body.put("platform", PLATFORM);
            body.put("client", CLIENT);
            body.put("app_version", version(app));
            c = (HttpURLConnection) new URL(SERVER + "/api/v1/payload/android-macro").openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(12000);
            c.setReadTimeout(20000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("User-Agent", CLIENT + "/" + version(app));
            try (OutputStream os = c.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int http = c.getResponseCode();
            InputStream in = http >= 400 ? c.getErrorStream() : c.getInputStream();
            String text = "";
            if (in != null) {
                try (InputStream stream = in) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = stream.read(buf)) > 0) out.write(buf, 0, n);
                    text = out.toString("UTF-8");
                }
            }
            JSONObject o = null;
            try { o = new JSONObject(text); } catch (Exception ignored) {}
            if (http >= 200 && http < 300 && o != null && o.optBoolean("ok", false)) {
                JSONObject payload = o.has("payload") ? o.optJSONObject("payload") : o;
                if (PayloadRuntime.loadFromJson(payload)) {
                    return new Result(true, false, "");
                }
                return new Result(false, false, "โหลด Payload ไม่สำเร็จ (ต้องใช้ Android 8.0+)");
            }
            String reason = o == null ? "payload_error" : o.optString("reason", "payload_error");
            return new Result(false, http == 401 || http == 403, human(reason));
        } catch (Exception e) {
            return new Result(false, false, "ดาวน์โหลด Payload ไม่สำเร็จ กรุณาตรวจอินเทอร์เน็ต");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static void startHeartbeat(Context ctx) {
        final Context app = ctx.getApplicationContext();
        heartbeatApp = app;
        if (heartbeatActive) return;
        heartbeatActive = true;
        MAIN.postDelayed(HEARTBEAT, 2500L);
    }

    private static final Runnable HEARTBEAT = new Runnable() {
        @Override public void run() {
            final Context app = heartbeatApp;
            if (app == null || !heartbeatActive) return;
            final String key = savedKey(app);
            if (key.isEmpty()) { heartbeatActive = false; return; }
            new Thread(() -> {
                Result result = request(app, "/api/v1/heartbeat", key, false);
                if (result.ok) {
                    MAIN.postDelayed(HEARTBEAT, HEARTBEAT_MS);
                } else if (result.rejected) {
                    PayloadRuntime.clear();
                    if (key.equals(savedKey(app))) clear(app);
                    watchdog(app, result.message);
                    MAIN.post(() -> {
                        heartbeatActive = false;
                        for (Consumer<String> l : LOST) l.accept(result.message);
                    });
                } else {
                    MAIN.postDelayed(HEARTBEAT, HEARTBEAT_RETRY_MS);
                }
            }, "license-heartbeat").start();
        }
    };

    private static void watchdog(Context app, String message) {
        if (app == null || message == null || message.isEmpty()) return;
        try {
            android.util.Log.w("ROGMacro", "license rejected: " + message);
        } catch (Throwable ignored) {}
    }

    private static void mainPost(Callback cb, Result result) {
        MAIN.post(() -> { if (cb != null) cb.done(result); });
    }

    private static String cleanKey(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    }

    private static Result request(Context app, String path, String key, boolean storeOnSuccess) {
        HttpURLConnection c = null;
        try {
            JSONObject body = new JSONObject();
            body.put("key", key);
            body.put("hwid", hwid(app));
            body.put("game", GAME);
            body.put("platform", PLATFORM);
            body.put("client", CLIENT);
            body.put("app_version", version(app));
            c = (HttpURLConnection) new URL(SERVER + path).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(12000);
            c.setReadTimeout(15000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("User-Agent", CLIENT + "/" + version(app));
            try (OutputStream os = c.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int http = c.getResponseCode();
            InputStream in = http >= 400 ? c.getErrorStream() : c.getInputStream();
            String text = "";
            if (in != null) {
                try (InputStream stream = in) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[2048];
                    int n;
                    while ((n = stream.read(buf)) > 0) out.write(buf, 0, n);
                    text = out.toString("UTF-8");
                }
            }
            JSONObject o = null;
            try { o = new JSONObject(text); } catch (Exception ignored) {}
            if (http >= 200 && http < 300 && o != null && o.optBoolean("ok", false)) {
                long expires = expiresOf(o);
                if (storeOnSuccess) {
                    prefs(app).edit()
                            .putString(K_KEY, key)
                            .putLong(K_EXP, expires)
                            .putString(K_PLAN, o.optString("plan", ""))
                            .putString(K_PLAT, PLATFORM)
                            .apply();
                } else {
                    prefs(app).edit().putLong(K_EXP, expires).apply();
                }
                return new Result(true, false, "");
            }
            if (http == 423) {
                String m = o == null ? "" : o.optString("message", "");
                return new Result(false, false, m.isEmpty() ? "ระบบปิดปรับปรุงชั่วคราว" : m);
            }
            if (http == 401 || http == 403 || http == 404) {
                String reason = o == null ? "unauthorized" : o.optString("reason", "unauthorized");
                return new Result(false, true, human(reason));
            }
            if (http >= 500) return new Result(false, false, "เซิร์ฟเวอร์ขัดข้องชั่วคราว");
            return new Result(false, false, "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้ (HTTP " + http + ")");
        } catch (Exception e) {
            return new Result(false, false, "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้ กรุณาตรวจอินเทอร์เน็ต");
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static long expiresOf(JSONObject o) {
        Object v = o.opt("expires_at");
        if (v instanceof Number) return ((Number) v).longValue();
        if (v != null) {
            try { return Long.parseLong(String.valueOf(v).trim()); } catch (Exception ignored) {}
        }
        return 0L;
    }

    static String hwid(Context ctx) {
        if (hwidCache != null) return hwidCache;
        try {
            String androidId = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID);
            SharedPreferences p = prefs(ctx);
            String uuid = p.getString(K_UUID, "");
            if (uuid.isEmpty()) {
                uuid = java.util.UUID.randomUUID().toString();
                p.edit().putString(K_UUID, uuid).apply();
            }
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(((androidId == null ? "none" : androidId) + "|" + uuid)
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format(Locale.ROOT, "%02x", b));
            hwidCache = sb.toString();
        } catch (Exception e) {
            hwidCache = "unknown";
        }
        return hwidCache;
    }

    private static String version(Context ctx) {
        try {
            PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return info.versionName == null ? "1.2.0" : info.versionName;
        } catch (Exception e) {
            return "1.2.0";
        }
    }

    private static String human(String reason) {
        switch (reason) {
            case "key_not_found": return "ไม่พบคีย์นี้";
            case "expired": case "key_expired": return "คีย์หมดอายุแล้ว";
            case "disabled": case "banned": case "revoked": case "key_revoked": return "คีย์ถูกระงับ";
            case "frozen": case "key_frozen": return "คีย์ถูกพักการใช้งาน";
            case "locked": case "hwid_mismatch": return "คีย์นี้ผูกกับอุปกรณ์อื่นอยู่";
            case "wrong_game": return "คีย์นี้ไม่ได้เปิดสำหรับเกมนี้";
            case "wrong_platform": return "คีย์นี้ไม่ได้เปิดสำหรับ ShootingPoint APK-MACRO_EXTERNAL";
            case "no_games_bound": return "คีย์นี้ยังไม่ได้ผูกเกม";
            case "ip_banned": return "IP นี้ถูกระงับการใช้งาน";
            case "invalid_request": return "ข้อมูลคีย์ไม่ถูกต้อง";
            default: return reason.isEmpty() ? "คีย์ไม่ถูกต้อง" : reason;
        }
    }
}

package com.yorur.pbstealthgecko;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

/** Signed remote guard-pin policy (/api/v1/guard-policy) with cached hot update. */
final class GuardPolicy {
    private static final String PREFS = "pbgecko_guard_policy";
    private static final String KEY_RAW = "raw";
    private static final String POLICY_PUB_B64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnxJ8MWPqEYemfLEN1YUoCJ+mCgJ+XJlyZ59nwwVls0TOTYZO3Soj80N0CNkOOJo8CLxAVcJqQapg1Tql3FMBQw==";
    private static final Pattern FILE_RE = Pattern.compile("^pb-guard-[A-Za-z0-9_-]+\\.js$");
    private static final Pattern SHA_RE = Pattern.compile("^[0-9a-fA-F]{64}$");
    private static final Pattern MIN_APP_RE = Pattern.compile("^[vV]?\\d+(\\.\\d+){0,3}$");

    static final class Info {
        long seq;
        String file = "";
        String sha256 = "";
        String minApp = "";
        String issuedAt = "";
        String expiresAt = "";
        String notes = "";
        String sig = "";
    }

    private static Info cached = null;

    private GuardPolicy() {}

    static synchronized Info active() { return cached; }

    static synchronized Info loadCached(Context ctx) {
        try {
            SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String raw = p.getString(KEY_RAW, "");
            if (raw != null && !raw.isEmpty()) {
                Info info = parseAndVerify(raw);
                if (info != null) { cached = info; return cached; }
            }
        } catch (Throwable ignored) {}
        return cached;
    }

    static synchronized Info refresh(Context ctx) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(LicenseClient.SERVER + "/api/v1/guard-policy");
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "PBStealthGecko-GuardPolicy/" + MainActivity.VERSION_LABEL);
            conn.setRequestProperty("Cache-Control", "no-cache, no-store");
            if (conn.getResponseCode() != 200) return cached;
            String raw = readAll(conn.getInputStream());
            Info info = parseAndVerify(raw);
            if (info == null) return cached;
            Info cur = cached;
            if (cur != null) {
                boolean same = cur.file.equalsIgnoreCase(info.file) && cur.sha256.equalsIgnoreCase(info.sha256);
                if (info.seq < cur.seq || (info.seq == cur.seq && !same)) return cur;
            }
            cached = info;
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_RAW, raw).apply();
            return cached;
        } catch (Throwable e) {
            return cached;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static Info parseAndVerify(String raw) {
        try {
            JSONObject o = new JSONObject(raw);
            long seq = o.optLong("seq", 0L);
            String file = o.optString("file", "");
            String sha = o.optString("sha256", "").toLowerCase(Locale.US);
            String minApp = o.optString("min_app", "");
            String issued = o.optString("issued_at", "");
            String expires = o.optString("expires_at", "");
            String notes = o.optString("notes", "");
            String sig = o.optString("sig", "");
            if (seq <= 0 || !FILE_RE.matcher(file).matches() || !SHA_RE.matcher(sha).matches() || sig.isEmpty()) return null;
            if (!minApp.isEmpty() && !MIN_APP_RE.matcher(minApp).matches()) return null;
            String payload = "pbstealth-guard-policy-v1\n" + seq + "\n" + file + "\n" + sha + "\n"
                    + minApp + "\n" + issued + "\n" + expires + "\n" + sha256Hex(notes);
            byte[] pubBytes = Base64.decode(POLICY_PUB_B64, Base64.DEFAULT);
            PublicKey pub = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(pubBytes));
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(pub);
            verifier.update(payload.getBytes(StandardCharsets.UTF_8));
            if (!verifier.verify(Base64.decode(sig, Base64.DEFAULT))) return null;
            if (!expires.isEmpty()) {
                long exp = parseIso(expires);
                if (exp <= 0 || exp <= System.currentTimeMillis()) return null;
            }
            Info info = new Info();
            info.seq = seq; info.file = file; info.sha256 = sha; info.minApp = minApp;
            info.issuedAt = issued; info.expiresAt = expires; info.notes = notes; info.sig = sig;
            return info;
        } catch (Throwable e) {
            return null;
        }
    }

    private static long parseIso(String s) {
        try {
            String v = s.trim();
            String[] patterns = {"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX"};
            for (String pat : patterns) {
                try {
                    SimpleDateFormat f = new SimpleDateFormat(pat, Locale.US);
                    f.setTimeZone(TimeZone.getTimeZone("UTC"));
                    Date d = f.parse(v);
                    if (d != null) return d.getTime();
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return 0L;
    }

    private static String sha256Hex(String s) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] d = md.digest((s == null ? "" : s).getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (InputStream is = in) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        }
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }
}

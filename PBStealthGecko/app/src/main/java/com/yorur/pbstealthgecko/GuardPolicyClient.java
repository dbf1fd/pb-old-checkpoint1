package com.yorur.pbstealthgecko;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

/** Signed remote guard pin, mirroring PBStealth PC GuardPolicy. */
final class GuardPolicyClient {
    static final String DEFAULT_FILE = "pb-guard-hF8O43YM.js";
    static final String DEFAULT_SHA = "aeddb0effbc994ee4cf5ee9c9acff8089fb5b2a4286887b4cadf68194eae73e2";
    private static final String PUBLIC_KEY_B64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnxJ8MWPqEYemfLEN1YUoCJ+mCgJ+XJlyZ59nwwVls0TOTYZO3Soj80N0CNkOOJo8CLxAVcJqQapg1Tql3FMBQw==";
    private static final Pattern FILE_RE = Pattern.compile("^pb-guard-[A-Za-z0-9_-]+\\.js$");
    private static final Pattern SHA_RE = Pattern.compile("^[0-9a-f]{64}$");
    private static final Pattern MIN_APP_RE = Pattern.compile("^[vV]?\\d+(\\.\\d+){0,3}$");
    private static final String PREFS = "pbgecko_guard_policy";
    private static final String KEY_RAW = "raw";

    static final class Info {
        long seq;
        String file = DEFAULT_FILE;
        String sha256 = DEFAULT_SHA;
        String minApp = "";
        String issuedAt = "";
        String expiresAt = "";
        String notes = "";
        String sig = "";
    }

    private GuardPolicyClient() {}

    static synchronized Info loadCached(Context ctx) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String raw = sp.getString(KEY_RAW, "");
            if (raw != null && !raw.isEmpty()) {
                Info verified = parseAndVerify(raw);
                if (verified != null) return verified;
            }
        } catch (Throwable ignored) {
        }
        return new Info();
    }

    static synchronized Info refresh(Context ctx, Info cached, int timeoutMs) {
        Info base = cached;
        Info stored = loadCached(ctx);
        if (base == null || stored.seq > base.seq) base = stored;
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(LicenseClient.SERVER + "/api/v1/guard-policy").openConnection();
            conn.setConnectTimeout(Math.max(1000, timeoutMs));
            conn.setReadTimeout(Math.max(1000, timeoutMs));
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Cache-Control", "no-cache, no-store");
            conn.setRequestProperty("User-Agent", "PBStealthGecko-GuardPolicy/" + MainActivity.VERSION_LABEL);
            if (conn.getResponseCode() != 200) return base;
            StringBuilder sb = new StringBuilder();
            try (InputStream is = conn.getInputStream();
                 BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                    if (sb.length() > 262144) return base;
                }
            }
            String raw = sb.toString();
            Info info = parseAndVerify(raw);
            if (info == null) return base;
            boolean same = base.seq > 0 && base.file.equalsIgnoreCase(info.file)
                    && base.sha256.equalsIgnoreCase(info.sha256);
            if (info.seq < base.seq) return base;
            if (info.seq == base.seq && !same) return base;
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit().putString(KEY_RAW, raw).apply();
            return info;
        } catch (Throwable e) {
            return base;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static Info parseAndVerify(String text) {
        try {
            JSONObject r = new JSONObject(text);
            long seq = r.optLong("seq", 0);
            String file = r.optString("file", "");
            String sha = r.optString("sha256", "").toLowerCase(Locale.US);
            String minApp = r.optString("min_app", "");
            String issued = r.optString("issued_at", "");
            String expires = r.optString("expires_at", "");
            String notes = r.optString("notes", "");
            String sig = r.optString("sig", "");
            if (seq <= 0 || !FILE_RE.matcher(file).matches() || !SHA_RE.matcher(sha).matches() || sig.isEmpty()) return null;
            if (!minApp.isEmpty() && !MIN_APP_RE.matcher(minApp).matches()) return null;
            if (!expires.isEmpty()) {
                long expMs = parseIso(expires);
                if (expMs <= 0 || expMs <= System.currentTimeMillis()) return null;
            }
            String notesHash = LicenseClient.sha256Hex((notes == null ? "" : notes).getBytes(StandardCharsets.UTF_8));
            String payload = "pbstealth-guard-policy-v1\n" + seq + "\n" + file + "\n" + sha + "\n"
                    + (minApp == null ? "" : minApp) + "\n" + (issued == null ? "" : issued) + "\n"
                    + (expires == null ? "" : expires) + "\n" + notesHash;
            byte[] pubDer = Base64.decode(PUBLIC_KEY_B64, Base64.DEFAULT);
            PublicKey pub = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(pubDer));
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(pub);
            verifier.update(payload.getBytes(StandardCharsets.UTF_8));
            if (!verifier.verify(Base64.decode(sig, Base64.DEFAULT))) return null;
            Info info = new Info();
            info.seq = seq;
            info.file = file;
            info.sha256 = sha;
            info.minApp = minApp == null ? "" : minApp;
            info.issuedAt = issued == null ? "" : issued;
            info.expiresAt = expires == null ? "" : expires;
            info.notes = notes == null ? "" : notes;
            info.sig = sig;
            return info;
        } catch (Throwable e) {
            return null;
        }
    }

    private static long parseIso(String s) {
        if (s == null) return 0L;
        String v = s.trim();
        String[] patterns = {
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX"
        };
        for (String pat : patterns) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(pat, Locale.US);
                f.setTimeZone(TimeZone.getTimeZone("UTC"));
                java.util.Date d = f.parse(v);
                if (d != null) return d.getTime();
            } catch (Throwable ignored) {
            }
        }
        return 0L;
    }
}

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
    private static final String PREFS = "pbgecko_guard_policy";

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

    static Info loadCached(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Info i = new Info();
        i.seq = sp.getLong("seq", 0);
        String f = sp.getString("file", "");
        String s = sp.getString("sha", "");
        if (sp.contains("seq") && FILE_RE.matcher(f).matches() && SHA_RE.matcher(s).matches()) {
            i.file = f;
            i.sha256 = s;
            i.minApp = sp.getString("min_app", "");
            i.issuedAt = sp.getString("issued_at", "");
            i.expiresAt = sp.getString("expires_at", "");
            i.notes = sp.getString("notes", "");
        }
        return i;
    }

    static Info refresh(Context ctx, Info cached, int timeoutMs) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(LicenseClient.SERVER + "/api/v1/guard-policy").openConnection();
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Cache-Control", "no-cache, no-store");
            conn.setRequestProperty("User-Agent", "PBStealthGecko-GuardPolicy/" + MainActivity.VERSION_LABEL);
            if (conn.getResponseCode() != 200) return cached;
            StringBuilder sb = new StringBuilder();
            try (InputStream is = conn.getInputStream();
                 BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            conn.disconnect();
            Info info = parseAndVerify(sb.toString());
            if (info == null) return cached;
            if (cached != null && cached.seq > 0) {
                boolean same = cached.file.equalsIgnoreCase(info.file) && cached.sha256.equalsIgnoreCase(info.sha256);
                if (info.seq < cached.seq) return cached;
                if (info.seq == cached.seq && !same) return cached;
                if (info.seq == cached.seq && same) return cached;
            }
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            sp.edit()
                    .putLong("seq", info.seq)
                    .putString("file", info.file)
                    .putString("sha", info.sha256)
                    .putString("min_app", info.minApp)
                    .putString("issued_at", info.issuedAt)
                    .putString("expires_at", info.expiresAt)
                    .putString("notes", info.notes)
                    .apply();
            return info;
        } catch (Throwable e) {
            return cached;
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
            if (!expires.isEmpty()) {
                long expMs = parseIso(expires);
                if (expMs > 0 && expMs <= System.currentTimeMillis()) return null;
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
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            return f.parse(s).getTime();
        } catch (Throwable e) {
            try {
                SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
                f.setTimeZone(TimeZone.getTimeZone("UTC"));
                return f.parse(s).getTime();
            } catch (Throwable e2) {
                return 0;
            }
        }
    }
}

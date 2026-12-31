package com.yorur.pbstealthgecko.marcro;

import android.content.Context;
import android.util.Base64;
import android.util.Log;

import org.json.JSONObject;

import java.io.InputStream;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.ECPoint;
import java.security.spec.X509EncodedKeySpec;
import java.util.Locale;

/* Signed remote guard pin (hot-pin), same ECDSA P-256 key and payload layout as the PC
   client and the iOS GuardPolicy.swift:

   signed string = "pbstealth-guard-policy-v1"\n seq\n file\n sha256\n min_app\n issued_at
                   \n expires_at\n sha256(notes)
   cache is re-verified on every load, seq is monotonic, and the *file* is validated
   prefix-agnostic (^[A-Za-z0-9_-]+\.js$) so a slotCore-* rename never needs a new APK.

   The advisory AC fields (guard_gate / shield_mode / shield_ops) ride the same response
   but are NOT inside the signed string: they can only relax our own behaviour (gate mode,
   opcode table, observe vs shield) and never authorise a file or hash. */
public final class GuardPolicyClient {
    private static final String TAG = "PBS_GUARD";
    private static final String SP_FILE = "guardPolicy";
    private static final String K_JSON = "json";
    private static final String K_SEQ = "seq";
    private static final String X509_PUBLIC_KEY_B64 =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnxJ8MWPqEYemfLEN1YUoCJ+mCgJ+XJlyZ59nwwVls0TOTYZO3Soj80N0CNkOOJo8CLxAVcJqQapg1Tql3FMBQw==";

    /* Fallback pin only; the live signed policy is authoritative. Update on a major change. */
    public static final String DEFAULT_FILE = "slotCore-TcKBNRmS.js";
    public static final String DEFAULT_SHA = "3561668bbc2faa01c681b1efdabb2b317fc4d6d3a7e5552af68323b1e905fff8";

    private static final Object LOCK = new Object();
    private static String activeFile = DEFAULT_FILE;
    private static String activeSha = DEFAULT_SHA;
    private static long seq = 0L;
    private static String gateMode = "strict";
    private static String shieldMode = "observe";
    private static String shieldOps = "";

    private GuardPolicyClient() {}

    public static String activeFile(Context ctx) { load(ctx); synchronized (LOCK) { return activeFile; } }
    public static String activeSha(Context ctx) { load(ctx); synchronized (LOCK) { return activeSha; } }
    public static long activeSeq() { synchronized (LOCK) { return seq; } }
    /** strict | observe | off */
    public static String gate() { synchronized (LOCK) { return gateMode; } }
    /** observe | shield */
    public static String shield() { synchronized (LOCK) { return shieldMode; } }
    public static String shieldOpsJson() { synchronized (LOCK) { return shieldOps; } }

    /** Markers that are literal in the live bundle (see scripts/ac-anchor-check.mjs).
     *  guard-beat / pb-ac-telemetry-v1 are decoded string-table entries only. */
    public static final String[] GUARD_MARKERS = {
        "sendCheatSelfReport", "cheatReportBody", "patchedNatives",
        "ClientSentinel", "GuardBeatTimer", "guardProbes",
    };

    public static boolean looksLikeGuard(String body) {
        if (body == null || !body.contains("pb.attest")) return false;
        for (String m : GUARD_MARKERS) if (body.contains(m)) return true;
        return false;
    }

    public static boolean isValidFile(String name) {
        return name != null && name.matches("^[A-Za-z0-9_-]{4,80}\\.js$");
    }

    public static boolean isApproved(String name) {
        synchronized (LOCK) {
            return name != null && name.equalsIgnoreCase(activeFile);
        }
    }

    private static void load(Context ctx) {
        synchronized (LOCK) {
            if (seq > 0) return;
        }
        try {
            String cached = ctx.getSharedPreferences(SP_FILE, Context.MODE_PRIVATE).getString(K_JSON, "");
            if (!cached.isEmpty()) parseAndAccept(cached, true);
        } catch (Exception ignored) {}
    }

    /** Blocking refresh; call from a background thread (activation and every 5 min). */
    public static boolean refresh(Context ctx) {
        load(ctx);
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(
                    LicenseClient.SERVER + "/api/v1/guard-policy?t=" + System.currentTimeMillis())
                    .openConnection();
            c.setRequestMethod("GET");
            c.setConnectTimeout(5000);
            c.setReadTimeout(6000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("Cache-Control", "no-cache");
            c.setRequestProperty("User-Agent", "PBStealthGecko-GuardPolicy/1.6");
            int http = c.getResponseCode();
            if (http < 200 || http > 299) { c.disconnect(); return false; }
            InputStream in = c.getInputStream();
            byte[] raw = AssetVault.readAll(in);
            in.close();
            c.disconnect();
            String text = new String(raw, StandardCharsets.UTF_8);
            if (!parseAndAccept(text, false)) return false;
            ctx.getSharedPreferences(SP_FILE, Context.MODE_PRIVATE).edit()
                    .putString(K_JSON, text).putLong(K_SEQ, seq).apply();
            return true;
        } catch (Exception e) {
            Log.w(TAG, "policy refresh failed: " + e.getClass().getSimpleName());
            return false;
        }
    }

    private static boolean parseAndAccept(String text, boolean fromCache) {
        try {
            JSONObject o = new JSONObject(text);
            long sq = o.optLong("seq", 0);
            String file = o.optString("file", "").trim();
            String sha = o.optString("sha256", "").trim().toLowerCase(Locale.ROOT);
            String minApp = o.optString("min_app", "");
            String issued = o.optString("issued_at", "");
            String expires = o.optString("expires_at", "");
            String notes = o.optString("notes", "");
            String sig = o.optString("sig", "");
            if (sq <= 0 || sig.isEmpty()) return false;
            if (!isValidFile(file)) return false;
            if (!sha.matches("^[0-9a-f]{64}$")) return false;

            synchronized (LOCK) {
                if (sq < seq) return false;
                if (sq == seq && !(file.equalsIgnoreCase(activeFile) && sha.equalsIgnoreCase(activeSha))) return false;
            }
            String notesHash = hex(MessageDigest.getInstance("SHA-256").digest(notes.getBytes(StandardCharsets.UTF_8)));
            String payload = String.join("\n", "pbstealth-guard-policy-v1", String.valueOf(sq), file, sha,
                    minApp, issued, expires, notesHash);
            if (!verifyEcdsa(payload, sig)) {
                Log.w(TAG, "policy signature rejected");
                return false;
            }
            /* Android deliberately does NOT enforce min_app (the live signed policy carries
               the PC/iOS version line, e.g. min_app 0.8.19, which is unrelated to this app's
               0.4.x series — enforcing it would reject every policy and pin us to the baked
               fallback). Logged only; opt in with the enforceMinApp pref if that ever changes. */
            if (!minApp.isEmpty() && versionLess(BuildConfig.VERSION_NAME, minApp)) {
                Log.i(TAG, "policy min_app " + minApp + " > app " + BuildConfig.VERSION_NAME + " (not enforced)");
            }
            synchronized (LOCK) {
                activeFile = file;
                activeSha = sha;
                seq = sq;
                String gate = o.optString("guard_gate", "").toLowerCase(Locale.ROOT);
                if (gate.equals("strict") || gate.equals("observe") || gate.equals("off")) gateMode = gate;
                String sm = o.optString("shield_mode", "").toLowerCase(Locale.ROOT);
                if (sm.equals("observe") || sm.equals("shield")) shieldMode = sm;
                JSONObject ops = o.optJSONObject("shield_ops");
                shieldOps = ops == null ? "" : ops.toString();
            }
            Log.i(TAG, "policy active seq=" + sq + " " + file + " " + sha.substring(0, 16)
                    + (fromCache ? " (cache)" : ""));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean verifyEcdsa(String payload, String sigB64) {
        try {
            byte[] der = Base64.decode(X509_PUBLIC_KEY_B64, Base64.DEFAULT);
            KeyFactory kf = KeyFactory.getInstance("EC");
            java.security.PublicKey pub = kf.generatePublic(new X509EncodedKeySpec(der));
            byte[] sig = Base64.decode(sigB64, Base64.DEFAULT);
            Signature v = Signature.getInstance("SHA256withECDSA");
            v.initVerify(pub);
            v.update(payload.getBytes(StandardCharsets.UTF_8));
            return v.verify(sig);
        } catch (Exception e) {
            Log.w(TAG, "ecdsa verify error: " + e.getClass().getSimpleName());
            return false;
        }
    }

    public static boolean versionLess(String a, String b) {
        String[] pa = a.replaceFirst("^[vV]", "").split("\\.");
        String[] pb = b.replaceFirst("^[vV]", "").split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int x = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int y = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (x != y) return x < y;
        }
        return false;
    }

    private static int parseIntSafe(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9].*$", "").isEmpty() ? "0"
                : s.replaceAll("[^0-9].*$", "")); } catch (Exception e) { return 0; }
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format(Locale.ROOT, "%02x", x));
        return sb.toString();
    }
}
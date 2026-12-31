package com.yorur.pbstealthgecko.marcro;

import android.content.Context;
import android.util.Base64;
import android.util.Log;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/* Zero-payload vault: the ASSIST runtime is NOT shipped inside the APK. It is fetched
   after activation as an AES-256-GCM blob (PBVAULT1 | iv(12) | ciphertext | tag(16))
   from POST /api/v1/payload with {"platform":"android_macro"}, verified against the
   x-payload-sha256 response header (fail closed), decrypted, and written once into
   filesDir/pbext/background.js with owner-only permissions for GeckoView to register.

   Envelope constants must equal serverlicens+discoard/payload-macro/scripts/pack-ext.mjs
   (CERT + ":" + SALT -> SHA-256 -> key, AAD "pbgecko:bg:v1", magic PBVAULT1). */
public final class AssetVault {
    private static final String TAG = "PBS";
    private static final byte[] MAGIC = "PBVAULT1".getBytes(StandardCharsets.US_ASCII);
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;

    public static final String EXT_DIR = "pbext";
    public static final String BACKGROUND_NAME = "background.js";
    /** GeckoView install() takes an .xpi archive, not a directory. */
    public static final String EXT_XPI = "pbext.xpi";
    /** files shipped in APK assets/pbgecko_ext/ and copied next to background.js. */
    private static final String[] BASE_ASSETS = {"manifest.json", "content.js"};

    private static final Object LOCK = new Object();
    private static String cachedRuntime;

    private AssetVault() {}

    public static boolean isLoaded() {
        synchronized (LOCK) {
            return cachedRuntime != null && !cachedRuntime.isEmpty();
        }
    }

    /** Decrypted runtime text, or null. Used for the iOS-style prelude/epilogue checks. */
    public static String runtime() {
        synchronized (LOCK) {
            return cachedRuntime;
        }
    }

    public static void clear() {
        synchronized (LOCK) {
            cachedRuntime = null;
        }
        deleteStaged(null);
    }

    public interface Callback {
        /* staged is the file GeckoView should load, or null when the caller should reuse
           the already-staged copy. */
        void onResult(boolean ok, String message, File staged);
    }

    /** Network + decrypt + stage. Must be called off the main thread. */
    public static void loadFromRemote(Context ctx, String key, String hwid, Callback cb) {
        String trimmed = key == null ? "" : key.trim();
        if (trimmed.isEmpty()) { cb.onResult(false, "ใส่คีย์ก่อน", null); return; }
        byte[] blob = null;
        String serverMsg = "";
        try {
            JSONObject body = new JSONObject();
            body.put("key", trimmed);
            body.put("hwid", hwid);
            body.put("game", "shootingpoint");
            body.put("platform", BuildConfig.PAYLOAD_PLATFORM);
            body.put("client", "PBStealthGecko-marcro");
            body.put("app_version", BuildConfig.VERSION_NAME);

            HttpURLConnection c = (HttpURLConnection) new URL(LicenseClient.SERVER + "/api/v1/payload").openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(12000);
            c.setReadTimeout(25000);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Accept", "application/octet-stream");
            c.setRequestProperty("User-Agent", "PBStealthGecko/" + BuildConfig.VERSION_NAME);
            try (OutputStream os = c.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = c.getResponseCode();
            if (code == 423 || code == 401 || code == 403 || code == 404) {
                serverMsg = readServerMessage(c);
                c.disconnect();
                cb.onResult(false, serverMsg.isEmpty() ? ("server " + code) : serverMsg, null);
                return;
            }
            if (code < 200 || code > 299) {
                c.disconnect();
                cb.onResult(false, "HTTP " + code, null);
                return;
            }
            String headerSha = null;
            for (String name : c.getHeaderFields().keySet()) {
                if (name != null && "x-payload-sha256".equalsIgnoreCase(name.replace("-", ""))) {
                    headerSha = c.getHeaderField(name);
                    break;
                }
            }
            /* The header name has a dash, so the loop above normalises it; fetch directly too. */
            if (headerSha == null) headerSha = c.getHeaderField("x-payload-sha256");
            if (headerSha == null) headerSha = c.getHeaderField("X-Payload-Sha256");

            try (InputStream in = c.getInputStream()) {
                blob = readAll(in);
            }
            c.disconnect();
            if (blob == null || blob.length < 32) { cb.onResult(false, "payload ว่าง", null); return; }

            /* Fail closed: the worker always hashes the bytes it serves, so a missing or
               malformed header means this response did not come from that path. */
            String actual = hex(sha256(blob));
            if (headerSha != null && headerSha.trim().length() == 64) {
                if (!constantTimeEqualsIgnoreCase(actual, headerSha.trim())) {
                    Log.w(TAG, "payload sha mismatch got=" + actual.substring(0, 16) + " want=" + headerSha.substring(0, 16));
                    cb.onResult(false, "ตรวจสอบไฟล์ระบบไม่ผ่าน", null);
                    return;
                }
            } else if (!Prefs.getBool(ctx, "allowPayloadShaMissing", false)) {
                Log.w(TAG, "payload sha header absent -> rejected");
                cb.onResult(false, "ไม่ได้รับรหัสยืนยันไฟล์ระบบ", null);
                return;
            }
            Log.i(TAG, "payload ok " + blob.length + "B sha=" + actual.substring(0, 16));

            String plain = decrypt(blob);
            if (plain == null || plain.length() < 2048) { cb.onResult(false, "ถอดรหัสไม่สำเร็จ", null); return; }
            /* The runtime must contain the bridge it expects; refuse to register junk.
               pack-ext obfuscates with --rename-globals, so top-level function names
               (ctrlStep / probeMain / acStep) are hex-renamed and cannot be matched. Only
               string literals survive (--string-array false): the native app name and the
               two message types every ASSIST runtime speaks. */
            if (!plain.contains("pbgecko") || !plain.contains("guard_policy")
                    || !plain.contains("ctrl_config")) {
                Log.w(TAG, "payload marker check failed len=" + plain.length());
                cb.onResult(false, "ระบบไม่ครบองค์ประกอบ", null);
                return;
            }
            File staged = stage(ctx, plain);
            if (staged == null) { cb.onResult(false, "เขียนไฟล์ bridge ไม่สำเร็จ", null); return; }
            synchronized (LOCK) {
                cachedRuntime = plain;
            }
            cb.onResult(true, "", staged);
        } catch (Exception e) {
            Log.w(TAG, "payload load failed", e);
            cb.onResult(false, "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้", null);
        }
    }

    /** PBVAULT1 -> plaintext JS. Returns null on any structural or tag failure. */
    public static String decrypt(byte[] packed) {
        try {
            if (packed.length < MAGIC.length + IV_LEN + 16) return null;
            for (int i = 0; i < MAGIC.length; i++) if (packed[i] != MAGIC[i]) return null;
            byte[] iv = new byte[IV_LEN];
            System.arraycopy(packed, MAGIC.length, iv, 0, IV_LEN);
            byte[] ct = new byte[packed.length - MAGIC.length - IV_LEN];
            System.arraycopy(packed, MAGIC.length + IV_LEN, ct, 0, ct.length);

            SecretKeySpec key = new SecretKeySpec(deriveKey(), "AES");
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(BuildConfig.VAULT_AAD.getBytes(StandardCharsets.UTF_8));
            byte[] out = cipher.doFinal(ct);
            return new String(out, StandardCharsets.UTF_8);
        } catch (Exception e) {
            Log.w(TAG, "vault decrypt failed", e);
            return null;
        }
    }

    /** key = SHA-256(CERT + ":" + SALT) — mirrors pack-ext.mjs. */
    private static byte[] deriveKey() throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return md.digest((BuildConfig.VAULT_CERT + ":" + BuildConfig.VAULT_SALT)
                .getBytes(StandardCharsets.UTF_8));
    }

    /** Stages manifest.json + content.js (APK assets) plus the decrypted background.js into
        filesDir/pbext, then bundles them into filesDir/pbext.xpi. WebExtensionController.install()
        hands a file:// URI to AddonManager.getInstallForURL -> LocalAddonInstall.loadManifest,
        which reads a zip archive; a bare directory has no manifest it can open (InstallException).
        Returns the .xpi file. */
    private static File stage(Context ctx, String plain) {
        try {
            File dir = new File(ctx.getFilesDir(), EXT_DIR);
            if (!dir.exists() && !dir.mkdirs()) return null;
            for (String name : BASE_ASSETS) {
                if (!copyAsset(ctx, name, new File(dir, name))) return null;
            }
            File out = new File(dir, BACKGROUND_NAME);
            try (FileOutputStream fos = new FileOutputStream(out, false)) {
                fos.write(plain.getBytes(StandardCharsets.UTF_8));
                fos.getFD().sync();
            }
            //noinspection ResultOfMethodCallIgnored
            out.setReadable(false, false);
            //noinspection ResultOfMethodCallIgnored
            out.setReadable(true, true);
            //noinspection ResultOfMethodCallIgnored
            out.setWritable(false, false);
            //noinspection ResultOfMethodCallIgnored
            out.setWritable(true, true);

            File xpi = new File(ctx.getFilesDir(), EXT_XPI);
            if (!zipDir(dir, xpi)) return null;
            //noinspection ResultOfMethodCallIgnored
            xpi.setReadable(false, false);
            //noinspection ResultOfMethodCallIgnored
            xpi.setReadable(true, true);
            //noinspection ResultOfMethodCallIgnored
            xpi.setWritable(false, false);
            //noinspection ResultOfMethodCallIgnored
            xpi.setWritable(true, true);
            return xpi;
        } catch (IOException e) {
            Log.w(TAG, "stage failed", e);
            return null;
        }
    }

    /** Copies assets/pbgecko_ext/<name> into the extension dir; false when the APK lacks it. */
    private static boolean copyAsset(Context ctx, String name, File dst) {
        try (InputStream in = ctx.getAssets().open("pbgecko_ext/" + name);
             FileOutputStream fos = new FileOutputStream(dst, false)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            return dst.length() > 0;
        } catch (IOException e) {
            Log.w(TAG, "asset pbgecko_ext/" + name + " missing: " + e.getMessage());
            return false;
        }
    }

    /** Deflates manifest.json, content.js, background.js (in that order) into an XPI archive.
        A fixed entry timestamp keeps the archive identical across installs. */
    private static boolean zipDir(File dir, File out) {
        final String[] entries = {"manifest.json", "content.js", BACKGROUND_NAME};
        File tmp = new File(out.getParentFile(), EXT_XPI + ".tmp");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(tmp, false))) {
            for (String name : entries) {
                File f = new File(dir, name);
                if (!f.isFile()) { Log.w(TAG, "xpi: missing " + name); return false; }
                ZipEntry ze = new ZipEntry(name);
                ze.setTime(0L);
                zos.putNextEntry(ze);
                try (InputStream in = new FileInputStream(f)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) zos.write(buf, 0, n);
                }
                zos.closeEntry();
            }
            zos.finish();
        } catch (IOException e) {
            Log.w(TAG, "xpi zip failed", e);
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return false;
        }
        if (out.exists()) {
            //noinspection ResultOfMethodCallIgnored
            out.delete();
        }
        return tmp.renameTo(out);
    }

    /** Removes the staged plaintext runtime and archive once GeckoView has installed the
        extension (Gecko copies the XPI into its profile, so the originals are not needed). */
    public static void deleteStaged(Context ctx) {
        try {
            if (ctx == null) return;
            File xpi = new File(ctx.getFilesDir(), EXT_XPI);
            if (xpi.exists() && !xpi.delete()) Log.w(TAG, "pbext.xpi still on disk");
            File dir = new File(ctx.getFilesDir(), EXT_DIR);
            if (!dir.exists()) return;
            File out = new File(dir, BACKGROUND_NAME);
            if (out.exists() && !out.delete()) Log.w(TAG, "background.js still on disk");
        } catch (Throwable ignored) {}
    }

    private static String readServerMessage(HttpURLConnection c) {
        try {
            InputStream in = c.getErrorStream() != null ? c.getErrorStream() : c.getInputStream();
            if (in == null) return "";
            byte[] b = readAll(in);
            JSONObject o = new JSONObject(new String(b, StandardCharsets.UTF_8));
            String m = o.optString("message", "");
            if (!m.isEmpty()) return m;
            String reason = o.optString("reason", "");
            if ("lockdown".equals(reason)) return "ระบบปิดปรับปรุงชั่วคราว";
            return reason;
        } catch (Exception ignored) {
            return "";
        }
    }

    static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }

    private static boolean constantTimeEqualsIgnoreCase(String a, String b) {
        if (a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= Character.toLowerCase(a.charAt(i)) ^ Character.toLowerCase(b.charAt(i));
        }
        return diff == 0;
    }

    static byte[] sha256(byte[] in) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(in);
    }

    static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format(Locale.ROOT, "%02x", x));
        return sb.toString();
    }

    static String b64(byte[] b) {
        return Base64.encodeToString(b, Base64.NO_WRAP);
    }
}
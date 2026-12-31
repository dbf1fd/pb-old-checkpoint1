package com.yorur.rogmacro;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Deep-copy, compact share-code (ROG1:...) export/import, and JSON file export/import for TriggerProfiles.
 */
public final class ProfileCodec {
    public static final String PREFIX = "ROG1:";

    private ProfileCodec() {}

    public static TriggerProfile duplicate(TriggerProfile src, int nextColorIndex) {
        try {
            JSONObject obj = src.toJson();
            TriggerProfile copy = TriggerProfile.fromJson(obj);
            copy.id = "prof_" + System.currentTimeMillis() + "_" + (int) (Math.random() * 1000);
            String baseName = src.name == null ? "โปรไฟล์" : src.name.replaceAll("\\s*\\(สำเนา(\\s*\\d+)?\\)$", "").trim();
            copy.name = baseName + " (สำเนา)";
            String baseBadge = src.badge == null ? "ปุ่ม" : src.badge.trim();
            if (baseBadge.length() > 6) baseBadge = baseBadge.substring(0, 6);
            copy.badge = baseBadge + "+";
            copy.enabled = true;
            copy.color = TargetPoint.PALETTE[Math.abs(nextColorIndex) % TargetPoint.PALETTE.length];
            copy.ensureTargetsValid();
            return copy;
        } catch (Exception e) {
            TriggerProfile fallback = new TriggerProfile("prof_" + System.currentTimeMillis(), "สำเนา", "สำเนา");
            fallback.enabled = true;
            fallback.ensureTargetsValid();
            fallback.steps.add(MacroStep.tap(fallback.targets.get(0).id, 50));
            return fallback;
        }
    }

    public static String exportProfileCode(TriggerProfile p) throws Exception {
        JSONObject root = new JSONObject();
        root.put("v", 1);
        root.put("type", "profile");
        root.put("profile", p.toJson());
        return encodeCompact(root.toString());
    }

    public static String exportAllCode(List<TriggerProfile> profiles) throws Exception {
        JSONObject root = new JSONObject();
        root.put("v", 1);
        root.put("type", "bundle");
        JSONArray arr = new JSONArray();
        for (TriggerProfile p : profiles) {
            arr.put(p.toJson());
        }
        root.put("profiles", arr);
        return encodeCompact(root.toString());
    }

    public static String exportProfileJsonPretty(TriggerProfile p) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("v", 1);
        root.put("type", "profile");
        root.put("profile", p.toJson());
        return root.toString(2);
    }

    public static String exportAllJsonPretty(List<TriggerProfile> profiles) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("v", 1);
        root.put("type", "bundle");
        JSONArray arr = new JSONArray();
        for (TriggerProfile p : profiles) {
            arr.put(p.toJson());
        }
        root.put("profiles", arr);
        return root.toString(2);
    }

    /**
     * Parses either a compact ROG1:... share code OR raw JSON (single profile, wrapper object, or array).
     * Every imported profile receives a fresh unique id so existing profiles are never overwritten.
     */
    public static List<TriggerProfile> importFromText(String raw) throws Exception {
        if (raw == null) throw new IllegalArgumentException("ข้อความว่าง");
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) throw new IllegalArgumentException("ข้อความว่าง");

        String jsonText;
        int prefIdx = trimmed.indexOf(PREFIX);
        if (prefIdx >= 0) {
            String payload = trimmed.substring(prefIdx + PREFIX.length()).replaceAll("\\s+", "");
            jsonText = decodeCompact(payload);
        } else if (trimmed.startsWith("H4sI")) {
            jsonText = decodeCompact(trimmed.replaceAll("\\s+", ""));
        } else {
            jsonText = trimmed;
        }

        List<TriggerProfile> out = new ArrayList<>();
        String jt = jsonText.trim();
        if (jt.startsWith("[")) {
            JSONArray arr = new JSONArray(jt);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(sanitizeImported(TriggerProfile.fromJson(o), i));
            }
        } else {
            JSONObject obj = new JSONObject(jt);
            if (obj.has("profiles") && obj.optJSONArray("profiles") != null) {
                JSONArray arr = obj.getJSONArray("profiles");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) out.add(sanitizeImported(TriggerProfile.fromJson(o), i));
                }
            } else if (obj.has("profile") && obj.optJSONObject("profile") != null) {
                out.add(sanitizeImported(TriggerProfile.fromJson(obj.getJSONObject("profile")), 0));
            } else if (obj.has("steps") || obj.has("targets") || obj.has("name")) {
                out.add(sanitizeImported(TriggerProfile.fromJson(obj), 0));
            }
        }

        if (out.isEmpty()) {
            throw new IllegalArgumentException("ไม่พบข้อมูลโปรไฟล์ที่ถูกต้อง");
        }
        return out;
    }

    private static TriggerProfile sanitizeImported(TriggerProfile p, int idx) {
        p.id = "prof_imp_" + System.currentTimeMillis() + "_" + idx + "_" + (int) (Math.random() * 1000);
        if (p.name == null || p.name.trim().isEmpty()) p.name = "นำเข้า #" + (idx + 1);
        if (p.badge == null || p.badge.trim().isEmpty()) {
            p.badge = p.name.length() > 7 ? p.name.substring(0, 7) : p.name;
        }
        p.enabled = true;
        p.ensureTargetsValid();
        if (p.steps == null || p.steps.isEmpty()) {
            p.steps = new ArrayList<>();
            p.steps.add(MacroStep.tap(p.targets.get(0).id, 50));
        }
        return p;
    }

    private static String encodeCompact(String json) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(baos)) {
            gz.write(json.getBytes(StandardCharsets.UTF_8));
        }
        String b64 = Base64.encodeToString(baos.toByteArray(), Base64.URL_SAFE | Base64.NO_WRAP);
        return PREFIX + b64;
    }

    private static String decodeCompact(String b64) throws IOException {
        byte[] compressed = Base64.decode(b64, Base64.URL_SAFE | Base64.NO_WRAP);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            byte[] buf = new byte[1024];
            int n;
            while ((n = gis.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    public static void copyToClipboard(Context ctx, String label, String text) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
        }
    }

    public static String readFromClipboard(Context ctx) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip()) return "";
        ClipData clip = cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) return "";
        CharSequence cs = clip.getItemAt(0).coerceToText(ctx);
        return cs != null ? cs.toString().trim() : "";
    }
}

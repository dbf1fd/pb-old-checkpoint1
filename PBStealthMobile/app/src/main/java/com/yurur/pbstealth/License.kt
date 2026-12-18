package com.yurur.pbstealth

import android.provider.Settings
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/* License client for our Cloudflare worker (same endpoints as the desktop app).
   Ed25519 token signature is verified in native Rust (NativeCore); token must be
   short-lived (<=72h, server issues 24h) and heartbeat refreshes it. */
object License {
    const val SERVER = "https://pb-license-server.l41nzxgen1c3.workers.dev"
    const val TAG = "PBS_LIC"

    /* Device binding uses Android ID SHA-256 (same value existing keys were
       bound to; kept for compatibility). Local secrets are additionally wrapped
       by the AndroidKeyStore key in AssetKeyStore. */
    fun hwid(ctx: android.content.Context): String {
        val id = Settings.Secure.getString(ctx.contentResolver, "android_id") ?: "unknown"
        val d = java.security.MessageDigest.getInstance("SHA-256").digest(id.toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }

    data class Result(
        val ok: Boolean,
        val message: String,
        val plan: String = "",
        val expires: String = "",
        val assetKeyB64: String = "",
        val tokenPayload: String = "",
        val tokenSig: String = "",
        val expiresAt: Long = 0
    )

    @Volatile
    private var hwidCache: String? = null

    private fun verifyToken(
        key: String,
        payloadB64: String,
        sigB64: String,
        expectExpires: Long,
        expectPlan: String,
        serverTime: Long
    ): Boolean {
        return try {
            if (payloadB64.isEmpty() || sigB64.isEmpty()) return false
            val raw = Base64.decode(payloadB64, Base64.DEFAULT)
            val sig = Base64.decode(sigB64, Base64.DEFAULT)
            if (sig.size != 64) return false
            if (!NativeCore.verifyLicenseToken(raw, sig)) return false
            val p = JSONObject(String(raw, Charsets.UTF_8))
            val tk = p.optString("key", "")
            val th = p.optString("hwid", "")
            val tp = p.optString("plan", "")
            if (!tk.equals(key.trim(), ignoreCase = true)) return false
            if (!th.equals(hwidCache ?: "", ignoreCase = true)) return false
            if (tp.isEmpty() || (expectPlan.isNotEmpty() && !tp.equals(expectPlan, ignoreCase = true))) return false
            val te = p.optLong("expires_at", 0)
            if (expectExpires > 0 && te != expectExpires) return false
            val issued = p.optLong("issued_at", 0)
            val texp = p.optLong("token_exp", 0)
            if (issued <= 0 || texp <= issued) return false
            if (texp - issued > 72L * 3600L) return false
            val now = if (serverTime > 0) serverTime else System.currentTimeMillis() / 1000L
            if (texp <= now) return false
            true
        } catch (_: Throwable) { false }
    }

    fun activate(ctx: android.content.Context, key: String): Result {
        return try {
            val hw = hwid(ctx); hwidCache = hw
            val body = JSONObject().put("key", key.trim()).put("hwid", hw)
            val c = (URL(SERVER + "/api/v1/activate").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 8000; readTimeout = 8000
                doOutput = true; setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val text = (if (c.responseCode in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.readText() ?: "{}"
            val r = JSONObject(text)
            if (r.optBoolean("ok")) {
                val plan = r.optString("plan", "")
                val expAt = r.optLong("expires_at", 0)
                val st = r.optLong("server_time", 0)
                val tp = r.optString("token_payload_b64", "")
                val ts = r.optString("token_sig_b64", "")
                val assetB64 = r.optString("asset_key_b64", "")
                val assetOk = try { Base64.decode(assetB64, Base64.DEFAULT).size == 32 } catch (_: Throwable) { false }
                if (plan.isEmpty() || !assetOk || !verifyToken(key.trim(), tp, ts, expAt, plan, st)) {
                    return Result(false, "การตอบกลับจากเซิร์ฟเวอร์ไม่ถูกต้อง", plan, "", "", tp, ts, expAt)
                }
                if (expAt > 0 && st > 0 && st >= expAt) {
                    return Result(false, "คีย์หมดอายุแล้ว", plan, "", assetB64, tp, ts, expAt)
                }
                Result(true, "active · $plan", plan, fmtExpiry(expAt), assetB64, tp, ts, expAt)
            } else {
                Result(false, when (r.optString("reason")) {
                    "key_not_found" -> "ไม่พบคีย์นี้ในระบบ"
                    "hwid_mismatch" -> "คีย์นี้ผูกกับเครื่องอื่นแล้ว (ให้แอดมิน reset hwid)"
                    "key_banned", "banned" -> "คีย์ถูกแบน"
                    "key_revoked" -> "คีย์ถูกถอนแล้ว"
                    "key_expired" -> "คีย์หมดอายุแล้ว"
                    "key_frozen" -> "คีย์ถูกระงับชั่วคราว"
                    else -> "เซิร์ฟเวอร์ปฏิเสธ (" + r.optString("reason") + ")"
                })
            }
        } catch (e: Exception) {
            Log.e(TAG, "activate: ${e.javaClass.simpleName}: ${e.message}")
            Result(false, "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้")
        }
    }

    /* keep-alive every 60s while playing; refreshed short-lived signed token required. */
    fun heartbeat(ctx: android.content.Context, key: String): Boolean {
        hwidCache = hwid(ctx)
        return try {
            val body = JSONObject().put("key", key).put("hwid", hwidCache)
            val c = (URL(SERVER + "/api/v1/heartbeat").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 6000; readTimeout = 6000
                doOutput = true; setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val text = (if (c.responseCode in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.readText() ?: "{}"
            val r = JSONObject(text)
            if (!r.optBoolean("ok")) return false
            val expAt = r.optLong("expires_at", 0)
            val st = r.optLong("server_time", 0)
            if (expAt > 0 && st > 0 && st >= expAt) return false
            verifyToken(key.trim(), r.optString("token_payload_b64", ""), r.optString("token_sig_b64", ""), expAt, r.optString("plan", ""), st)
        } catch (_: Exception) { false }
    }

    /* report guard mismatch (APK) so worker logs guard_changed + Discord admin channel */
    fun reportGuard(ctx: android.content.Context, key: String, guardFile: String, guardSha: String, appVersion: String) {
        try {
            val body = JSONObject()
                .put("key", key)
                .put("hwid", hwid(ctx))
                .put("guard_file", guardFile)
                .put("guard_sha256", guardSha)
                .put("app_version", appVersion)
                .put("game", "shootingpoint")
            val c = (URL(SERVER + "/api/v1/guard-report").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 5000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", "PBStealth-Mobile/" + appVersion)
                outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            try { c.responseCode } catch (_: Throwable) {}
            try { c.disconnect() } catch (_: Throwable) {}
        } catch (_: Throwable) {}
    }

    /* unix seconds -> "YYYY-MM-DD (N days)" ; 0 = unlimited */
    fun fmtExpiry(epochSec: Long): String {
        if (epochSec <= 0) return "unlimited"
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = epochSec * 1000 }
        val d = String.format("%04d-%02d-%02d", cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH))
        val days = ((epochSec * 1000 - System.currentTimeMillis()) / 86_400_000L).toInt()
        return if (days > 0) "$d ($days d)" else "$d (expired)"
    }
}

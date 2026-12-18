package com.yurur.pbstealth

import android.provider.Settings
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/* License client for our Cloudflare worker (same endpoints as the desktop app). */
object License {
    const val SERVER = "https://pb-license-server.l41nzxgen1c3.workers.dev"
    const val TAG = "PBS_LIC"

    fun hwid(ctx: android.content.Context): String {
        val id = Settings.Secure.getString(ctx.contentResolver, "android_id") ?: "unknown"
        val d = java.security.MessageDigest.getInstance("SHA-256").digest(id.toByteArray())
        return d.joinToString("") { "%02x".format(it) }
    }

    data class Result(val ok: Boolean, val message: String, val plan: String = "", val expires: String = "")

    fun activate(ctx: android.content.Context, key: String): Result {
        return try {
            val body = JSONObject().put("key", key.trim()).put("hwid", hwid(ctx))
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
                Result(true, "active · $plan", plan, fmtExpiry(r.optLong("expires_at", 0)))
            } else {
                Result(false, when (r.optString("reason")) {
                    "key_not_found" -> "คีย์ไม่ถูกต้อง"
                    "hwid_mismatch" -> "คีย์ถูกผูกเครื่องอื่นแล้ว"
                    "key_expired" -> "คีย์หมดอายุแล้ว"
                    else -> "ยืนยันไม่สำเร็จ (" + r.optString("reason") + ")"
                })
            }
        } catch (e: Exception) {
            Log.e(TAG, "activate: ${e.javaClass.simpleName}: ${e.message}")
            Result(false, "เชื่อมต่อเซิร์ฟเวอร์ไม่ได้")
        }
    }

    /* keep-alive every 5 min while playing; never logs activate_ok to Discord */
    fun heartbeat(ctx: android.content.Context, key: String): Boolean {
        return try {
            val body = JSONObject().put("key", key).put("hwid", hwid(ctx))
            val c = (URL(SERVER + "/api/v1/heartbeat").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 6000; readTimeout = 6000
                doOutput = true; setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(body.toString().toByteArray()) }
            }
            JSONObject(c.inputStream.bufferedReader().readText()).optBoolean("ok")
        } catch (e: Exception) { false }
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

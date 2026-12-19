package com.yurur.pbstealth

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature as JcaSignature
import java.security.spec.X509EncodedKeySpec

/* Signed remote guard pin (hot-pin). Same ECDSA P-256 key as the PC guard-policy
   and APK update manifest; private key never leaves the operator. A policy is
   accepted only after signature + file/sha/seq checks. Cached JSON is re-verified
   on every load, so editing prefs cannot change the pin. */
object GuardPolicyClient {
    private const val POLICY_URL = License.SERVER + "/api/v1/guard-policy"
    private const val PUBLIC_KEY_B64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnxJ8MWPqEYemfLEN1YUoCJ+mCgJ+XJlyZ59nwwVls0TOTYZO3Soj80N0CNkOOJo8CLxAVcJqQapg1Tql3FMBQw=="
    private const val PREFS = "pbs"
    private const val KEY_POLICY = "guardPolicyJson"
    private val NAME_RE = Regex("^pb-guard-[A-Za-z0-9_-]+\\.js$")
    private val SHA_RE = Regex("^[0-9a-f]{64}$")

    const val DEFAULT_FILE = "pb-guard-CYM3a6KB.js"
    const val DEFAULT_SHA = "598e8c20d9c9b73a6a57680539e704b45e17026ad6ec53e5eff2da3b0a0365af"

    @Volatile var activeFile: String = DEFAULT_FILE; private set
    @Volatile var activeSha: String = DEFAULT_SHA; private set
    @Volatile var seq: Long = 0L; private set

    @Synchronized
    fun loadCache(ctx: Context) {
        try {
            val text = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_POLICY, null) ?: return
            parseAndAccept(text)
        } catch (_: Throwable) {}
    }

    @Synchronized
    fun refresh(ctx: Context, timeoutMs: Int = 4000): Boolean {
        loadCache(ctx)
        return try {
            val text = getText(POLICY_URL + "?t=" + System.currentTimeMillis(), timeoutMs)
            if (parseAndAccept(text)) {
                try {
                    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putString(KEY_POLICY, text).commit()
                } catch (_: Throwable) {}
                true
            } else false
        } catch (_: Throwable) { false }
    }

    fun isApproved(name: String): Boolean =
        name.equals(activeFile, ignoreCase = true)

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun parseAndAccept(text: String): Boolean {
        val o = JSONObject(text)
        val sq = o.optLong("seq", 0L)
        val file = o.optString("file", "").trim()
        val sha = o.optString("sha256", "").trim().lowercase()
        val minApp = o.optString("min_app", "")
        val issued = o.optString("issued_at", "")
        val expires = o.optString("expires_at", "")
        val notes = o.optString("notes", "")
        val sig = o.optString("sig", "")
        if (sq <= 0L) return false
        if (!NAME_RE.matches(file) || !SHA_RE.matches(sha)) return false
        if (sig.isEmpty()) return false
        if (sq < seq) return false
        if (sq == seq && !(file.equals(activeFile, true) && sha.equals(activeSha, true))) return false
        val notesHash = sha256Hex(notes.toByteArray(Charsets.UTF_8))
        val payload = listOf(
            "pbstealth-guard-policy-v1",
            sq.toString(), file, sha, minApp, issued, expires, notesHash
        ).joinToString("\n")
        if (!verifyEcdsa(payload, sig)) return false
        if (isExpired(expires)) return false
        if (appOlderThan(minApp)) return false
        activeFile = file
        activeSha = sha
        seq = sq
        return true
    }

    private fun isExpired(expires: String): Boolean {
        if (expires.isBlank()) return false
        val text = expires.trim()
        val patterns = arrayOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX")
        for (pat in patterns) {
            try {
                val f = java.text.SimpleDateFormat(pat, java.util.Locale.US)
                f.timeZone = java.util.TimeZone.getTimeZone("UTC")
                val d = f.parse(text) ?: continue
                return d.time <= System.currentTimeMillis()
            } catch (_: Throwable) {}
        }
        return true
    }

    private fun appOlderThan(minApp: String): Boolean {
        if (minApp.isBlank()) return false
        fun parts(v: String): IntArray? {
            val s = v.trim().trimStart('v', 'V')
            val arr = s.split('.').map { it.toIntOrNull() ?: return null }
            return if (arr.isEmpty()) null else arr.toIntArray()
        }
        val min = parts(minApp) ?: return true
        val cur = parts(BuildConfig.VERSION_NAME) ?: return true
        val n = maxOf(min.size, cur.size)
        for (i in 0 until n) {
            val a = if (i < cur.size) cur[i] else 0
            val b = if (i < min.size) min[i] else 0
            if (a != b) return a < b
        }
        return false
    }

    private fun verifyEcdsa(payload: String, sigB64: String): Boolean {
        return try {
            val key = KeyFactory.getInstance("EC").generatePublic(
                X509EncodedKeySpec(Base64.decode(PUBLIC_KEY_B64, Base64.DEFAULT))
            )
            val s = JcaSignature.getInstance("SHA256withECDSA")
            s.initVerify(key)
            s.update(payload.toByteArray(Charsets.UTF_8))
            s.verify(Base64.decode(sigB64, Base64.DEFAULT))
        } catch (_: Throwable) { false }
    }

    private fun getText(url: String, timeoutMs: Int): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "PBStealth-GuardPolicy/1.6")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
            useCaches = false
        }
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("HTTP " + c.responseCode)
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            try { c.disconnect() } catch (_: Throwable) {}
        }
    }
}

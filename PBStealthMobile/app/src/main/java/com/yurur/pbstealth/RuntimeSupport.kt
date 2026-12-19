package com.yurur.pbstealth

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/* Host-side guard patch pipeline ported from PBStealth/GuardPatcher.cs.
   All four edits are required (allowlist, host flag, debugger strip, ForeignWatch);
   if any anchor is missing we serve the verified original bytes unchanged. */
object GuardRuntime {
    class Result(val bytes: ByteArray, val applied: Boolean, val meta: String)

    private val allowNeedle = "(?:\\d+|__cf.*|"
    private val allowReplace = "(?:__pb.*|\\d+|__cf.*|"
    private val flagPatterns = listOf(
        Regex("""const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\[\s*[^\]]*\+\s*["']me["']\s*\]"""),
        Regex("""const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\.\s*hostname"""),
        Regex("""const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==\s*[A-Za-z_$][\w$]*\(\d+\)\s*&&\s*[A-Za-z_$][\w$]*\(location\[[A-Za-z_$][\w$]*\(\d+\)\]\)""")
    )
    private val debuggerRe = Regex("""(?<![\w$.])debugger\s*;?""")
    private val foreignRe = Regex("""(\)try\{)([A-Za-z_$][\w$]*)\(window\)(\}catch)""")

    fun patch(bytes: ByteArray): Result {
        return try {
            val src = String(bytes, Charsets.UTF_8)
            var s = src
            if (!s.contains(allowNeedle)) return Result(bytes, false, "patch skipped: allowlist needle missing")
            s = s.replace(allowNeedle, allowReplace)
            var flagName: String? = null
            for (re in flagPatterns) {
                val m = re.find(s) ?: continue
                val eq = s.indexOf('=', m.range.first)
                if (eq < 0) continue
                val end = exprEnd(s, eq)
                if (end <= eq) continue
                val cand = s.substring(0, eq + 1) + "!0" + s.substring(end)
                if (cand.length == s.length) continue
                flagName = m.groupValues[1]
                s = cand
                break
            }
            if (flagName == null) return Result(bytes, false, "patch skipped: host flag missing")
            var dbg = 0
            s = debuggerRe.replace(s) { dbg++; "" }
            var fw = 0
            s = foreignRe.replace(s) { m ->
                fw++
                m.groupValues[1] + "void 0" + m.groupValues[3]
            }
            if (dbg == 0 || fw == 0) {
                return Result(bytes, false, "patch skipped: anchors missing dbg=$dbg fw=$fw flag=$flagName")
            }
            val out = s.toByteArray(Charsets.UTF_8)
            Result(out, true, "allowlist=true hostFlag=$flagName dbg=$dbg fw=$fw chars=${src.length}->${s.length} bytes=${bytes.size}->${out.size}")
        } catch (e: Throwable) {
            Result(bytes, false, "patch error: " + e.message)
        }
    }

    private fun exprEnd(s: String, eq: Int): Int {
        var depth = 0
        var quote = '\u0000'
        var i = eq + 1
        while (i < s.length) {
            val ch = s[i]
            if (quote != '\u0000') {
                if (ch == '\\') i++
                else if (ch == quote) quote = '\u0000'
                i++
                continue
            }
            if (ch == '"' || ch == '\'' || ch == '\u0060') { quote = ch; i++; continue }
            if (ch == '(' || ch == '[' || ch == '{') depth++
            else if (ch == ')' || ch == ']' || ch == '}') depth--
            else if (depth == 0 && (ch == ',' || ch == ';')) return i
            i++
        }
        return s.length
    }
}

/* Browser profile helpers: coherent UA + full local browser-data wipe. */
object ProfileRuntime {
    fun normalizeUserAgent(context: Context): String {
        return try {
            android.webkit.WebSettings.getDefaultUserAgent(context)
                .replace("; wv)", ")")
                .replace(" Version/4.0", "")
        } catch (_: Throwable) { "" }
    }

    fun wipe(context: Context, onDone: () -> Unit = {}) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        main.post {
            var finished = false
            fun finish() {
                if (finished) return
                finished = true
                try {
                    val cm = CookieManager.getInstance()
                    cm.removeSessionCookies(null)
                    cm.flush()
                } catch (_: Throwable) {}
                try { WebStorage.getInstance().deleteAllData() } catch (_: Throwable) {}
                try {
                    WebViewDatabase.getInstance(context).clearFormData()
                    WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
                    @Suppress("DEPRECATION")
                    WebViewDatabase.getInstance(context).clearUsernamePassword()
                } catch (_: Throwable) {}
                try {
                    val tmp = WebView(context)
                    tmp.clearCache(true)
                    tmp.clearHistory()
                    tmp.destroy()
                } catch (_: Throwable) {}
                clearWebViewStorageDirs(context)
                try { onDone() } catch (_: Throwable) {}
            }
            try {
                CookieManager.getInstance().removeAllCookies { main.post { finish() } }
            } catch (_: Throwable) { main.post { finish() } }
            main.postDelayed({ finish() }, 2000)
        }
    }

    /* WebStorage.deleteAllData covers localStorage/IndexedDB/CacheStorage on most
       WebView builds; also remove on-disk WebView profile dirs so Service Worker
       caches and legacy store files cannot survive the wipe. Runs only when the
       key screen is active (no live WebView page). */
    private fun clearWebViewStorageDirs(context: Context) {
        try {
            val root = java.io.File(context.applicationInfo.dataDir, "app_webview")
            if (!root.exists()) return
            val names = arrayOf("Service Worker", "CacheStorage", "IndexedDB", "Local Storage", "Session Storage",
                "databases", "blob_storage", "shared_proto_db", "Cache", "Code Cache", "GPUCache")
            val bases = arrayOf(root, java.io.File(root, "Default"))
            for (b in bases) for (n in names) {
                try {
                    val f = java.io.File(b, n)
                    if (f.exists()) f.deleteRecursively()
                } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
    }
}

/* In-memory + on-disk runtime diagnostics shown by tapping the guard badge.
   Release Log.* calls are stripped by R8, so this is the durable readback path. */
object RuntimeDiagnostics {
    private val data = JSONObject()

    @Synchronized
    fun put(key: String, value: Any?) {
        try { data.put(key, value ?: JSONObject.NULL) } catch (_: Throwable) {}
    }

    @Synchronized
    fun putJson(key: String, raw: String) {
        try { data.put(key, JSONObject(raw)) } catch (_: Throwable) {
            try { data.put(key, raw) } catch (_: Throwable) {}
        }
    }

    @Synchronized
    fun snapshot(): String = data.toString(2)

    @Volatile private var lastSaveAt = 0L
    fun save(context: Context) {
        try { File(context.filesDir, "runtime_diag.json").writeText(snapshot()) } catch (_: Throwable) {}
    }
    fun saveThrottled(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastSaveAt < 30_000L) return
        lastSaveAt = now
        save(context)
    }

    @Synchronized
    fun reset() {
        val keys = data.keys()
        val list = ArrayList<String>()
        while (keys.hasNext()) list.add(keys.next())
        for (k in list) data.remove(k)
    }
}

package com.yurur.pbstealth

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import org.json.JSONObject
import java.io.File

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

    /* GeckoView profile wipe before a runtime exists (key-screen clear). When the
       runtime is alive, MainActivity uses StorageController.clearData instead. */
    fun wipeGecko(context: Context) {
        try {
            val dirs = listOf(
                java.io.File(context.filesDir, "mozilla"),
                java.io.File(context.filesDir, "gecko"),
                java.io.File(context.cacheDir, "mozilla"),
                java.io.File(context.cacheDir, "gecko")
            )
            for (d in dirs) try { if (d.exists()) d.deleteRecursively() } catch (_: Throwable) {}
        } catch (_: Throwable) {}
    }

    /* WebStorage.deleteAllData covers localStorage/IndexedDB/CacheStorage on most
       WebView builds; also remove on-disk WebView profile dirs so Service Worker
       caches and legacy store files cannot survive the wipe. Caller must destroy
       any live WebView first so profile file handles are released. */
    private fun clearWebViewStorageDirs(context: Context) {
        try {
            val root = java.io.File(context.applicationInfo.dataDir, "app_webview")
            if (!root.exists()) return
            val names = arrayOf("Service Worker", "CacheStorage", "IndexedDB", "Local Storage", "Session Storage",
                "databases", "blob_storage", "shared_proto_db", "WebStorage", "Cache", "HTTP Cache",
                "Code Cache", "GPUCache", "Media Cache", "ScriptCache", "DawnCache", "DawnGraphiteCache",
                "DawnWebGPUCache", "GrShaderCache", "ShaderCache", "GraphiteDawnCache", "Network")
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

package com.yurur.pbstealth

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Base64
import android.util.Log
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature as JcaSignature
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.atomic.AtomicBoolean

/* APK auto-update client. Manifest is ECDSA-P256 signed; APK hash + package +
 * versionCode + signing certificate are verified against the release pin before
 * the system PackageInstaller prompt is opened. */
object UpdateManager {
    private const val TAG = "PBS_UPD"
    const val ACTION_INSTALL_RESULT = "com.yurur.pbstealth.INSTALL_RESULT"
    private const val MANIFEST_URL = License.SERVER + "/api/v1/apk-update/manifest"
    private const val PUBLIC_KEY_B64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnxJ8MWPqEYemfLEN1YUoCJ+mCgJ+XJlyZ59nwwVls0TOTYZO3Soj80N0CNkOOJo8CLxAVcJqQapg1Tql3FMBQw=="
    private const val RELEASE_CERT_SHA256 = "f1a65087f68ca03ef376a336fca9afb59602cad57bc3b0b48a5df45b58fc8b12"
    private val busy = AtomicBoolean(false)

    fun autoCheck(ctx: Context) = check(ctx, false, null)
    fun manualCheck(ctx: Context, cb: (String) -> Unit) = check(ctx, true, cb)

    private fun report(cb: ((String) -> Unit)?, msg: String) {
        if (cb != null) Handler(Looper.getMainLooper()).post { try { cb(msg) } catch (_: Throwable) {} }
    }
    private fun toast(ctx: Context, msg: String) {
        Handler(Looper.getMainLooper()).post {
            try { Toast.makeText(ctx.applicationContext, msg, Toast.LENGTH_LONG).show() } catch (_: Throwable) {}
        }
    }

    private fun check(ctx: Context, manual: Boolean, cb: ((String) -> Unit)?) {
        if (!busy.compareAndSet(false, true)) {
            report(cb, "กำลังตรวจสอบอัปเดต...")
            return
        }
        val app = ctx.applicationContext
        Thread {
            try {
                if (manual) report(cb, "กำลังตรวจสอบอัปเดต...")
                val m = JSONObject(getText(MANIFEST_URL, 8000))
                val vc = m.optInt("versionCode", 0)
                val vn = m.optString("versionName", "")
                val file = m.optString("file", "")
                val sha = m.optString("sha256", "").lowercase()
                val url = m.optString("url", "")
                val parsedUrl = Uri.parse(url)
                val serverHost = Uri.parse(License.SERVER).host ?: ""
                if (parsedUrl.scheme != "https" || parsedUrl.host != serverHost) {
                    report(cb, "URL อัปเดตไม่น่าเชื่อถือ"); return@Thread
                }
                val signedUrl = m.optString("github_url", "").ifEmpty { url }
                val sig = m.optString("sig", "")
                if (vc <= 0 || file.isEmpty() || sha.length != 64 || url.isEmpty() || sig.isEmpty()) {
                    report(cb, "manifest ไม่ถูกต้อง"); return@Thread
                }
                val payload = "pbstealth-apk-update-v1\n" + vc + "\n" + vn + "\n" + file + "\n" + sha + "\n" + signedUrl
                if (!verifyEcdsa(payload, sig)) {
                    Log.i(TAG, "manifest signature invalid")
                    report(cb, "ลายเซ็น manifest ไม่ถูกต้อง"); return@Thread
                }
                if (vc <= BuildConfig.VERSION_CODE) {
                    report(cb, "อัปเดตล่าสุดแล้ว (v" + BuildConfig.VERSION_NAME + ")")
                    return@Thread
                }
                val dlUrl = License.SERVER + "/api/v1/apk-update/file/" + vc + "/" + Uri.encode(file)
                val tmp = File(app.cacheDir, "update-" + vc + ".apk")
                if (tmp.exists()) tmp.delete()
                if (manual) report(cb, "พบอัปเดต v" + vn + " กำลังดาวน์โหลด...") else toast(app, "พบอัปเดต v" + vn + " กำลังอัปเดต...")
                download(dlUrl, tmp, 5 * 60 * 1000)
                val actual = sha256File(tmp)
                if (actual != sha) {
                    tmp.delete()
                    Log.i(TAG, "sha mismatch " + actual + " != " + sha)
                    report(cb, "ไฟล์อัปเดตไม่ถูกต้อง (sha256)"); return@Thread
                }
                if (!verifyApk(app, tmp, vc)) {
                    tmp.delete()
                    report(cb, "APK อัปเดตไม่ผ่านการตรวจสอบ"); return@Thread
                }
                val ok = installApk(app, tmp, vc)
                if (ok) report(cb, "เปิดหน้าติดตั้งอัปเดต v" + vn + " แล้ว")
                else report(cb, "ไม่สามารถเปิดหน้าติดตั้งได้")
            } catch (e: Throwable) {
                Log.e(TAG, "update error: " + e.message)
                report(cb, "ตรวจสอบอัปเดตไม่สำเร็จ: " + (e.message ?: e.javaClass.simpleName))
            } finally { busy.set(false) }
        }.start()
    }

    private fun getText(url: String, timeoutMs: Int): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = timeoutMs; readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
        }
        return try {
            if (c.responseCode !in 200..299) throw IllegalStateException("HTTP " + c.responseCode)
            c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    private fun download(url: String, out: File, timeoutMs: Int) {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 15000; readTimeout = timeoutMs
            instanceFollowRedirects = true
        }
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("HTTP " + c.responseCode)
            c.inputStream.use { input -> out.outputStream().use { output -> input.copyTo(output) } }
        } finally { c.disconnect() }
    }

    private fun verifyEcdsa(payload: String, sigB64: String): Boolean {
        return try {
            val pub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(PUBLIC_KEY_B64, Base64.DEFAULT)))
            val s = JcaSignature.getInstance("SHA256withECDSA")
            s.initVerify(pub)
            s.update(payload.toByteArray(Charsets.UTF_8))
            s.verify(Base64.decode(sigB64, Base64.DEFAULT))
        } catch (_: Throwable) { false }
    }

    private fun sha256File(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(65536)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun certHash(sig: Signature): String =
        MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun verifyApk(ctx: Context, apk: File, expectedVersionCode: Int): Boolean {
        val pm = ctx.packageManager
        val path = apk.absolutePath
        val info = if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES)
        } ?: return false
        if (info.packageName != ctx.packageName) return false
        val ver = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else {
            @Suppress("DEPRECATION") info.versionCode.toLong()
        }
        if (ver != expectedVersionCode.toLong() || ver <= BuildConfig.VERSION_CODE.toLong()) return false
        var sigs: Array<Signature>? = null
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                sigs = info.signingInfo?.apkContentsSigners ?: info.signingInfo?.signingCertificateHistory
            } catch (_: Throwable) {}
        }
        if (sigs == null || sigs.isEmpty()) {
            @Suppress("DEPRECATION")
            val legacy = pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            sigs = legacy?.signatures
        }
        if (sigs == null) return false
        for (s in sigs) if (certHash(s) == RELEASE_CERT_SHA256) return true
        return false
    }

    private fun installApk(ctx: Context, apk: File, versionCode: Int): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
                toast(ctx, "กรุณาอนุญาตติดตั้งแอปจากแหล่งนี้ แล้วกดตรวจสอบอัปเดตอีกครั้ง")
                return false
            }
            val pi = ctx.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(ctx.packageName)
            val id = pi.createSession(params)
            val session = pi.openSession(id)
            try {
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { input -> input.copyTo(out) }
                    session.fsync(out)
                }
                val intent = Intent(ctx, UpdateInstallReceiver::class.java).setAction(ACTION_INSTALL_RESULT)
                val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                            else PendingIntent.FLAG_UPDATE_CURRENT
                val sender = PendingIntent.getBroadcast(ctx, id, intent, flags)
                session.commit(sender.intentSender)
            } finally { try { session.close() } catch (_: Throwable) {} }
            try { apk.delete() } catch (_: Throwable) {}
            true
        } catch (e: Throwable) {
            Log.e(TAG, "install: " + e.message)
            false
        }
    }
}

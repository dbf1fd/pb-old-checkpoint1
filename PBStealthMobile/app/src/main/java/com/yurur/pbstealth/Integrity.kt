package com.yurur.pbstealth

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.security.MessageDigest

/* Local APK tamper check: the running package must be signed by the release key
   (or the debug key in a debug build) and must not have android:debuggable set in
   a release build. A modified/repacked APK has to be re-signed with another key. */
object Integrity {
    private const val RELEASE_CERT_SHA256 = "f1a65087f68ca03ef376a336fca9afb59602cad57bc3b0b48a5df45b58fc8b12"
    private const val DEBUG_CERT_SHA256 = "5a35e44bebe5f1ae6da75d9fa7d9cec5b80980efbf36d2218fa6f550c2f87644"

    private fun hex(b: ByteArray): String {
        val out = StringBuilder(b.size * 2)
        for (x in b) out.append(String.format("%02x", x.toInt() and 0xff))
        return out.toString()
    }

    private fun certs(ctx: Context): Array<Signature>? {
        val pm = ctx.packageManager
        return try {
            if (Build.VERSION.SDK_INT >= 28) {
                val info = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info.signingInfo
                si?.apkContentsSigners ?: si?.signingCertificateHistory
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures
            }
        } catch (_: Throwable) { null }
    }

    fun ok(ctx: Context): Boolean {
        if (!BuildConfig.DEBUG) {
            if ((ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) return false
        }
        val sigs = certs(ctx) ?: return false
        if (sigs.isEmpty()) return false
        val md = MessageDigest.getInstance("SHA-256")
        for (s in sigs) {
            val h = hex(md.digest(s.toByteArray()))
            if (h == RELEASE_CERT_SHA256) return true
            if (BuildConfig.DEBUG && h == DEBUG_CERT_SHA256) return true
        }
        return false
    }
}

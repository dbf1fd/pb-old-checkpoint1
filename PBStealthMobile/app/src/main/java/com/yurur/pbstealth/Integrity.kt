package com.yurur.pbstealth

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.Debug
import java.io.File
import java.security.MessageDigest

/* Local APK tamper / environment check. Release builds must be signed by the
   release key, must not be debuggable, must not be under a debugger, and must
   not expose common root / Frida / emulator indicators. A modified or repacked
   APK has to be re-signed with another key and still has to bypass these
   checks. All signals are client-side speed bumps; the server remains the
   authority for license entitlement. */
object Integrity {
    private const val RELEASE_CERT_SHA256 = "f1a65087f68ca03ef376a336fca9afb59602cad57bc3b0b48a5df45b58fc8b12"
    private const val DEBUG_CERT_SHA256 = "5a35e44bebe5f1ae6da75d9fa7d9cec5b80980efbf36d2218fa6f550c2f87644"

    private val SU_PATHS = arrayOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su",
        "/data/adb/magisk", "/sbin/.magisk", "/data/adb/modules",
        "/data/adb/ksu", "/data/adb/ap", "/data/adb/zygisk",
        "/data/local/tmp/frida-server", "/data/local/tmp/re.frida.server",
        "/system/app/Superuser.apk", "/system/xbin/daemonsu"
    )

    private val HOOK_PACKAGES = arrayOf(
        "com.topjohnwu.magisk", "io.github.vvb2060.mahoshojo",
        "org.lsposed.manager", "de.robv.android.xposed.installer",
        "re.frida.server", "com.saurik.substrate", "me.weishu.kernelsu",
        "com.kingroot.kinguser", "com.devadvance.rootcloak2"
    )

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

    private fun certOk(ctx: Context): Boolean = certDer(ctx) != null

    /** Raw signing certificate DER bytes matching the pin, or null. */
    fun certDer(ctx: Context): ByteArray? {
        val sigs = certs(ctx) ?: return null
        val md = MessageDigest.getInstance("SHA-256")
        for (s in sigs) {
            val der = s.toByteArray()
            val h = hex(md.digest(der))
            if (h == RELEASE_CERT_SHA256) return der
            if (BuildConfig.DEBUG && h == DEBUG_CERT_SHA256) return der
        }
        return null
    }

    /** SHA-256 digest of the signing certificate that matches the pin, or null. */
    fun certDigestBytes(ctx: Context): ByteArray? {
        val der = certDer(ctx) ?: return null
        return MessageDigest.getInstance("SHA-256").digest(der)
    }

    private fun debuggerAttached(): Boolean {
        try {
            if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) return true
        } catch (_: Throwable) {}
        return try {
            val f = File("/proc/self/status")
            if (!f.canRead()) return false
            for (line in f.readLines()) {
                if (line.startsWith("TracerPid:")) {
                    return (line.substringAfter(':').trim().toIntOrNull() ?: 0) > 0
                }
            }
            false
        } catch (_: Throwable) { false }
    }

    private fun fridaIndicators(): Boolean {
        try {
            val maps = File("/proc/self/maps")
            if (maps.canRead()) {
                for (line in maps.readLines()) {
                    val lower = line.lowercase()
                    if (lower.contains("frida") || lower.contains("gum-js-loop") ||
                        lower.contains("libgadget") || lower.contains("linjector") ||
                        lower.contains("magisk") || lower.contains("zygisk") ||
                        lower.contains("riru") || lower.contains("lsposed") ||
                        lower.contains("substrate") || lower.contains("xposed") ||
                        lower.contains("edxposed") || lower.contains("kernelsu") ||
                        lower.contains("shadowhook") || lower.contains("dobby")) return true
                }
            }
        } catch (_: Throwable) {}
        try {
            val task = File("/proc/self/task")
            val dirs = task.listFiles()
            if (dirs != null) {
                for (d in dirs) {
                    val comm = File(d, "comm")
                    if (!comm.canRead()) continue
                    val name = comm.readText().trim().lowercase()
                    if (name.contains("frida") || name.contains("gum-js-loop") ||
                        name.contains("pool-frida")) return true
                }
            }
        } catch (_: Throwable) {}
        try {
            Class.forName("de.robv.android.xposed.XposedBridge", false, javaClass.classLoader)
            return true
        } catch (_: Throwable) {}
        return false
    }

    private fun rootIndicators(): Boolean {
        for (p in SU_PATHS) {
            try { if (File(p).exists()) return true } catch (_: Throwable) {}
        }
        try {
            val pm = appCtx?.packageManager
            if (pm != null) for (pkg in HOOK_PACKAGES) {
                try { pm.getPackageInfo(pkg, 0); return true } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
        return false
    }

    private fun hookPortOpen(): Boolean {
        // default Frida server ports (27042/27043)
        val want = setOf("69BA", "69BB")
        for (f in arrayOf("/proc/net/tcp", "/proc/net/tcp6")) {
            try {
                val file = File(f)
                if (!file.canRead()) continue
                for (line in file.readLines()) {
                    val parts = line.trim().split(Regex("\\s+"))
                    if (parts.size < 4) continue
                    val port = parts[1].substringAfterLast(':').uppercase()
                    val st = parts[3]
                    if (st == "0A" && want.contains(port)) return true
                }
            } catch (_: Throwable) {}
        }
        return false
    }

    private fun emulatorIndicators(): Boolean {
        val fp = Build.FINGERPRINT ?: ""
        val model = Build.MODEL ?: ""
        val brand = Build.BRAND ?: ""
        val device = Build.DEVICE ?: ""
        val product = Build.PRODUCT ?: ""
        val hardware = Build.HARDWARE ?: ""
        val manufacturer = Build.MANUFACTURER ?: ""
        return fp.startsWith("generic") || fp.startsWith("unknown") ||
            model.contains("google_sdk") || model.contains("Emulator") ||
            model.contains("Android SDK built for") ||
            manufacturer.contains("Genymotion") ||
            (brand.startsWith("generic") && device.startsWith("generic")) ||
            product == "google_sdk" || product.contains("sdk_gphone") ||
            product.contains("sdk_phone") ||
            hardware.contains("goldfish") || hardware.contains("ranchu") ||
            hardware.contains("qemu") || hardware.contains("vbox") ||
            Build.BOARD.contains("goldfish") ||
            File("/dev/qemu_pipe").exists() || File("/dev/socket/qemud").exists()
    }

    @Volatile private var appCtx: Context? = null

    fun ok(ctx: Context): Boolean {
        appCtx = ctx.applicationContext
        val der = certDer(ctx) ?: return false
        if (!BuildConfig.DEBUG) {
            if ((ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) return false
            // Native Rust core: cert hash, TracerPid, Frida maps/threads/ports, root paths, qemu
            if (!NativeCore.checkIntegrity(der)) return false
            if (debuggerAttached()) return false
            if (fridaIndicators()) return false
            if (hookPortOpen()) return false
            if (rootIndicators()) return false
            if (emulatorIndicators()) return false
        }
        return true
    }
}

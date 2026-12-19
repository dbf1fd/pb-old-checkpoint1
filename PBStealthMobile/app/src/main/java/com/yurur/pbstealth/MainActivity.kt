package com.yurur.pbstealth

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.annotation.SuppressLint
import android.net.Uri
import android.util.Base64
import java.net.HttpURLConnection
import java.net.URL
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import org.json.JSONArray
import org.json.JSONObject

/* GeckoView 162 (Firefox engine, same as the official mobile client): the game
   loads in an embedded GeckoView, an app-bundled WebExtension (assets/pb_ext)
   injects page.js at document start and relays frames/cfg over nativeMessaging;
   no guard interception and no game-file edits. */
class MainActivity : Activity() {
    private var guardBlocked = false
    @Volatile private var guardRefreshing = false
    private var guardBadge: TextView? = null
    private var statusBridge = false
    private var statusPage = false
    private var statusMatch = false
    private var statusZm = false
    private var statusJb = false
    private var statusGun = false
    private var statusFps = 0
    private var statusAim = false
    private var statusRcs = false
    private var statusRcsLevel = 0
    private var statusGunName = ""
    private var statusGunInfo = ""
    private var statusGuardName = ""
    private var statusGuardState = "กำลังตรวจ guard..."
    private var statusLastDiag = ""
    @Volatile private var statusLastStatAt = 0L
    private val statusWatch = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (statusLastStatAt > 0L && now - statusLastStatAt > 3500L) {
                statusPage = false; statusZm = false; statusJb = false; statusGun = false; statusFps = 0
            }
            refreshStatus()
            ui.postDelayed(this, 1000L)
        }
    }
    private fun refreshStatus() {
        val g = when {
            guardBlocked -> "ถูกบล็อก / ต้องอัปเดต"
            statusGuardName.isNotEmpty() -> "ปกติ (" + statusGuardName.removePrefix("pb-guard-").removeSuffix(".js") + ")"
            else -> statusGuardState
        }
        val pageTxt = when {
            statusPage && statusMatch -> "ทำงาน (อยู่ใน match)"
            statusPage -> "ทำงาน (หน้า lobby/ห้อง)"
            statusLastStatAt > 0L -> "ไม่ตอบสนอง / หลุด"
            else -> "กำลังรอ..."
        }
        val b = StringBuilder()
        b.append("สถานะระบบ (แตะเพื่อดูรายละเอียด)\n")
        b.append("────────────────\n")
        b.append("Guard: ").append(g).append("\n")
        b.append("เชื่อมต่อแอป: ").append(if (statusBridge) "ปกติ" else "ยังไม่ต่อ").append("\n")
        b.append("สคริปต์เว็บ: ").append(pageTxt).append("\n")
        b.append("จับตัวละคร: ").append(if (statusZm) "ได้" else "ยังไม่ได้")
            .append("  กล้อง: ").append(if (statusJb) "ได้" else "ยังไม่ได้")
            .append("  ปืน: ").append(if (statusGun) "ได้" else "ยังไม่ได้").append("\n")
        b.append("ESP: ").append(if (statusFps > 0) "ส่งข้อมูล " + statusFps + " เฟรม/วิ" else "หยุด / ไม่มีข้อมูล").append("\n")
        b.append("Aim: ").append(if (statusAim) "เปิด" else "ปิด")
            .append("   RCS: ").append(if (statusRcs) "เปิด " + statusRcsLevel + "%" else "ปิด").append("\n")
        if (statusGunName.isNotEmpty()) {
            b.append("ปืน: ").append(statusGunName).append("\n")
            if (statusGunInfo.isNotEmpty()) b.append(statusGunInfo).append("\n")
        }
        if (statusRcs && statusGunName.isEmpty()) b.append("RCS: ยังอ่านค่าปืนไม่ได้ (เข้า match ก่อน)\n")
        if (statusLastDiag.isNotEmpty()) b.append("ล่าสุด: ").append(statusLastDiag.take(90))
        val txt = b.toString().trimEnd()
        ui.post { guardBadge?.text = txt }
    }
    private var geckoRuntime: GeckoRuntime? = null
    private var session: GeckoSession? = null
    private var geckoView: GeckoView? = null
    private var extension: WebExtension? = null
    private var msgPort: WebExtension.Port? = null
    @Volatile private var sessionKey = ""
    private var overlay: EspOverlay? = null
    private var panelScroll: android.widget.ScrollView? = null
    private var dX = 0f; private var dY = 0f
    private val ui = Handler(Looper.getMainLooper())
    private val securityWatch = object : Runnable {
        override fun run() {
            if (!Integrity.ok(this@MainActivity)) { blockGame(); return }
            ui.postDelayed(this, 8000L)
        }
    }
    private val policyWatch = object : Runnable {
        override fun run() {
            Thread {
                val prevFile = GuardPolicyClient.activeFile
                GuardPolicyClient.refresh(applicationContext, 4000)
                if (!prevFile.equals(GuardPolicyClient.activeFile, true)) {
                    ui.post { onGuardPolicyChanged() }
                }
            }.start()
            ui.postDelayed(this, 5 * 60 * 1000L)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (!BuildConfig.DEBUG) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // hide the status bar via the window flag only.
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        if (!Integrity.ok(this)) { showBlocked(); return }
        GuardPolicyClient.loadCache(this)
        gate()
        UpdateManager.autoCheck(this)
        ui.postDelayed(securityWatch, 8000L)
        ui.postDelayed(policyWatch, 5 * 60 * 1000L)
        ui.postDelayed(statusWatch, 1000L)
    }

    private fun blockGame() {
        try { session?.stop(); session?.loadUri("about:blank"); session?.setActive(false) } catch (_: Throwable) {}
        try { overlay?.update("") } catch (_: Throwable) {}
        showBlocked()
    }

    private fun showBlocked() {
        val tv = TextView(this).apply {
            text = "YORUR5R5 Mobile\n\nIntegrity check failed."
            textSize = 20f; setTextColor(Color.WHITE); gravity = android.view.Gravity.CENTER
            setBackgroundColor(Color.rgb(24, 28, 38))
        }
        setContentView(tv)
    }

    private fun goImmersive() { /* intentionally empty: FLAG_FULLSCREEN above is enough */ }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus) }
    override fun onPause() { super.onPause(); session?.setActive(false) }
    override fun onResume() {
        super.onResume()
        if (!BuildConfig.DEBUG && !Integrity.ok(this)) { blockGame(); return }
        session?.setActive(true)
    }

    // keybind capture + hold state (physical keyboard/mouse)
    @Volatile private var capturing = false
    @Volatile private var physKeyHeld = false
    private fun mouseName(b: Int) = when (b) {
        2 -> tr("mRight"); 4 -> tr("mMid"); 8 -> "→"; 16 -> "←"; 32 -> "→2"; 64 -> "←2"; else -> b.toString()
    }
    override fun onKeyDown(code: Int, event: android.view.KeyEvent): Boolean {
        if (capturing) {
            getSharedPreferences("pbs", MODE_PRIVATE).edit().putInt("aimKeyCode", code).putInt("aimMouseBtn", -1).apply()
            aimMouseBtn = -1; capturing = false
            bindBtn?.text = tr("holdKey") + ": " + android.view.KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_"); sendCfg()
            return true
        }
        if (code == getSharedPreferences("pbs", MODE_PRIVATE).getInt("aimKeyCode", -1)) { physKeyHeld = true; sendCfg(); return true }
        return super.onKeyDown(code, event)
    }
    override fun onKeyUp(code: Int, event: android.view.KeyEvent): Boolean {
        if (code == getSharedPreferences("pbs", MODE_PRIVATE).getInt("aimKeyCode", -1)) { physKeyHeld = false; sendCfg(); return true }
        return super.onKeyUp(code, event)
    }
    // physical MOUSE button capture + hold (right/middle/side; LEFT acts as touch → use "fire" mode)
    override fun onGenericMotionEvent(event: android.view.MotionEvent): Boolean {
        if (capturing && event.action == android.view.MotionEvent.ACTION_BUTTON_PRESS && event.buttonState != 0) {
            val b = event.buttonState
            getSharedPreferences("pbs", MODE_PRIVATE).edit().putInt("aimMouseBtn", b).putInt("aimKeyCode", -1).apply()
            aimMouseBtn = b; capturing = false
            bindBtn?.text = tr("holdKey") + ": " + mouseName(b); sendCfg(); return true
        }
        val btn = getSharedPreferences("pbs", MODE_PRIVATE).getInt("aimMouseBtn", -1)
        if (btn != -1) when (event.action) {
            android.view.MotionEvent.ACTION_BUTTON_PRESS -> if ((event.buttonState and btn) != 0) { aimMouseHeld = true; sendCfg(); return true }
            android.view.MotionEvent.ACTION_BUTTON_RELEASE -> if ((event.buttonState and btn) == 0) { aimMouseHeld = false; sendCfg(); return true }
        }
        return super.onGenericMotionEvent(event)
    }
    private var bindBtn: TextView? = null
    private var exclBox: View? = null          // exclude-bones container, toggled by lock mode
    private var scrim: View? = null            // full-screen tap-catcher to close the panel
    private var aimMouseBtn = -1               // bound mouse button (BUTTON_SECONDARY etc.) or -1
    @Volatile private var aimMouseHeld = false  // physical mouse button currently held

    // i18n: "th|en" per key. tr() picks by current lang.
    private var lang = "th"
    private val STR = mapOf(
        "esp" to "ESP|ESP", "espOn" to "เปิด ESP|Enable ESP", "box" to "กล่อง|Box",
        "skeleton" to "โครงกระดูก|Skeleton", "name" to "ชื่อ|Name", "hpBar" to "หลอด HP|HP bar",
        "appearance" to "ลักษณะ|Appearance", "showAlly" to "แสดงทีมเรา (ปิด = ศัตรูอย่างเดียว)|Show allies (off = enemies only)",
        "showHud" to "แสดงข้อความสถานะ|Show status text", "textSize" to "ขนาดตัวอักษร|Text size",
        "colors" to "สี — แตะเพื่อเลือกเอง|Colors — tap to pick", "cEnemy" to "สีศัตรู|Enemy",
        "cAlly" to "สีทีมเรา|Ally", "cSkel" to "สีโครงกระดูก|Skeleton",
        "aim" to "Aim|Aim", "aimOn" to "เปิด Aim|Enable Aim", "aimMode" to "โหมดล็อก|Lock mode",
        "aimLockAuto" to "Auto (nearest)|Auto (nearest)", "fov" to "FOV (px)|FOV (px)",
        "aimHold" to "กดค้างเพื่อเล็ง|Hold to aim",
        "holdAlways" to "ตลอด|Always", "holdFire" to "ยิ่ง (เมาส์/ยิง)|Fire", "holdKey2" to "กดปุ่ม|Key",
        "holdKey" to "ปุ่มค้าง|Hold key", "tapPress" to "(แตะ → กดปุ่ม)| (tap → press)", "pressKey" to "กดปุ่ม…|press a key…",
        "mRight" to "เมาส์ขวา|Mouse R", "mMid" to "เมาส์กลาง|Mouse M",
        "speed" to "ความสมูธ (ต่ำ=ช้า สูง=เร็ว)|Smoothness (low=slow, high=fast)",
        "showFov" to "แสดงวง FOV|Show FOV circle", "noWall" to "ไม่ล็อกทะลุกำแพง|No wall-lock",
        "excl" to "ยกเว้นกระดูก (โหมด auto)|Exclude bones (auto)", "license" to "License|License",
        "language" to "ภาษา|Language", "unlimited" to "ไม่หมดอายุ|no expiry", "notlic" to "ยังไม่ activate|not activated",
        "turbo" to "TURBO|TURBO",
        "fastReload" to "เปิดรีโหลดกระสุนเร็ว|Fast ammo reload", "fastReloadLvl" to "ระดับรีโหลด|Reload level",
        "fastSwap" to "เปิดสลับอาวุธเร็ว|Fast weapon swap", "fastSwapLvl" to "ระดับสลับอาวุธ|Swap level",
        "noRecoil" to "RCS ชดเชยแรงดีด (อ่านค่าปืน)|RCS recoil control (read-only)", "noRecoilLvl" to "ระดับลดแรงดีด|Recoil level",
        "noSpread" to "กระสุนตรง (No Spread)|No spread", "noSpreadLvl" to "ระดับลดการกระจาย|Spread level",
        "showGuard" to "แสดงสถานะ Guard มุมซ้ายบน|Show guard status",
        "guardTitle" to "ตัวตรวจของเกม (guard) มีอัปเดต|The game's anti-cheat (guard) has updated",
        "guardBody" to "ระบบหยุดให้บริการชั่วคราวเพื่อตรวจสอบความปลอดภัย\nกรุณาอย่าหลีกเลี่ยง และรอประกาศอัปเดตจากแอดมิน|Play is paused while the guard update is reviewed.\nPlease wait for an admin update.",
        "guardDetail" to "pb-guard: %s|pb-guard: %s",
        "dataTitle" to "ล้างข้อมูล|CLEANUP",
        "cleanAll" to "ล้างข้อมูลคลิกเดียว (แคช + ลายนิ้ว + โปรไฟล์)|1-Click Clean (cache + fingerprint + profile)",
        "cleanDesc" to "ปิดเบราว์เซอร์เกม ล้างแคช ล้างลายนิ้วอุปกรณ์/MAC ที่ปลอมไว้ แล้วรีเซ็ตโปรไฟล์ให้เป็นตัวตนใหม่|Closes the game browser, clears cache, clears the spoofed device/MAC fingerprint, then resets the profile to a new identity.",
        "cleanConfirmTitle" to "ล้างข้อมูลคลิกเดียว|1-Click Clean",
        "cleanConfirmMsg" to "ปิดเกม ล้างแคช ล้างลายนิ้วอุปกรณ์/MAC ที่ปลอมไว้ แล้วรีเซ็ตโปรไฟล์ให้เป็นตัวตนใหม่\n\nข้อมูลที่ล้างแล้วกู้คืนไม่ได้ และเกมจะกลับไปหน้าแรก|Closes the game, clears cache, clears the spoofed device/MAC fingerprint, then resets the profile to a new identity.\n\nThis cannot be undone and the game will reload from a fresh profile.",
        "cleanRun" to "ล้างข้อมูล|Clean",
        "cleanCancel" to "ยกเลิก|Cancel",
        "cleanDone" to "ล้างข้อมูลแล้ว — เกมจะโหลดใหม่|Data cleared — reloading game",
        "ok" to "ตกลง|OK", "close" to "ปิด|Close",
    )
    private fun tr(k: String): String {
        val p = STR[k] ?: return k; val a = p.split("|")
        return if (lang == "en") a.getOrElse(1) { a[0] } else a[0]
    }

    private fun gate() {
        // no remember-me: always require entering the key on every launch
        showKeyScreen()
    }

    private fun showKeyScreen() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(24, 28, 38)); setPadding(64, 96, 64, 64)
        }
        val brand = TextView(this).apply { text = "YORUR5R5 Mobile"; textSize = 22f; setTextColor(Color.rgb(140, 200, 255)) }
        val status = TextView(this).apply { text = "ใส่คีย์เพื่อยืนยันสิทธิ์ใช้งาน"; textSize = 15f; setTextColor(Color.WHITE) }
        val key = EditText(this).apply { hint = "XXXX-XXXX-XXXX"; setTextColor(Color.WHITE); setSingleLine(true) }
        val go = Button(this).apply { text = "ยืนยัน" }
        val clear = Button(this).apply { text = "ล้างแคช / ข้อมูลทั้งหมด" }
        val upd = Button(this).apply { text = "ตรวจสอบอัปเดต" }
        clear.setOnClickListener {
            AlertDialog.Builder(this).setTitle("ล้างแคช / ข้อมูลทั้งหมด")
                .setMessage("ล้างคุกกี้ ข้อมูลเว็บ (localStorage/IndexedDB) แคช และประวัติ ข้อมูลที่ล้างแล้วกู้คืนไม่ได้ และเกมจะกลับไปหน้าแรก")
                .setPositiveButton("ตกลง") { _, _ -> wipeAllWebData(); Toast.makeText(this, "ล้างข้อมูลแล้ว", Toast.LENGTH_SHORT).show() }
                .setNegativeButton("ปิด", null).show()
        }
        box.addView(brand); box.addView(status); box.addView(key); box.addView(go); box.addView(clear); box.addView(upd)
        setContentView(box)
        upd.setOnClickListener {
            upd.isEnabled = false
            status.text = "กำลังตรวจสอบอัปเดต..."
            UpdateManager.manualCheck(this) { msg -> ui.post { upd.isEnabled = true; status.text = msg } }
        }
        go.setOnClickListener {
            val k = key.text.toString().trim()
            if (k.isEmpty()) { status.text = "กรุณาใส่คีย์"; return@setOnClickListener }
            go.isEnabled = false; status.text = "กำลังตรวจสอบ..."
            Thread {
                val r = License.activate(this, k)
                if (r.ok) GuardPolicyClient.refresh(this, 4000)
                ui.post {
                    go.isEnabled = true
                    if (r.ok) {
                        sessionKey = k.trim()
                        val raw = try { Base64.decode(r.assetKeyB64, Base64.DEFAULT) } catch (_: Throwable) { ByteArray(0) }
                        if (raw.size != 32 || !AssetKeyStore.store(this, raw)) {
                            status.text = "ไม่สามารถผูกคีย์กับเครื่องนี้ได้"
                            return@post
                        }
                        getSharedPreferences("pbs", MODE_PRIVATE).edit().putString("expires", r.expires).putString("plan", r.plan).apply()
                        buildGame()
                    } else status.text = r.message
                }
            }.start()
        }
    }

    private val navDelegate = object : GeckoSession.NavigationDelegate {
        override fun onLoadRequest(s: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
            val host = try { Uri.parse(request.uri).host ?: "" } catch (_: Throwable) { "" }
            // game + Discord OAuth run inside this session; everything else is denied.
            if (isAllowedHost(host)) return GeckoResult.allow()
            Log.i("PBS", "blocked nav: " + request.uri)
            return GeckoResult.deny()
        }
    }

    private fun attachExtension(sess: GeckoSession, ext: WebExtension) {
        try {
            sess.webExtensionController.setMessageDelegate(ext, nativeDelegate, "pb_bridge")
            Log.i("PBS_EXT", "delegate attached: " + ext.id)
        } catch (e: Throwable) { Log.e("PBS_EXT", "delegate attach: ${e.message}") }
    }

    @Volatile private var preflightBusy = false

    /* Pre-loader guard gate: fetch the live index HTML, read the guard bundle
       filename and compare with the signed policy BEFORE loading the game page.
       Avoids running page.js/guard against an unapproved new guard build. */
    private fun preflightAndLoad(sess: GeckoSession) {
        if (guardBlocked || preflightBusy) return
        preflightBusy = true
        statusGuardState = "กำลังตรวจ guard..."
        refreshStatus()
        ui.post { overlay?.update("GeckoView: checking guard...") }
        Thread {
            var liveGuard: String? = null
            try {
                val c = (URL("https://shootingpoint.xyz/").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android 14; Mobile; rv:162.0) Gecko/162.0 Firefox/162.0")
                    setRequestProperty("Accept", "*/*")
                    setRequestProperty("Cache-Control", "no-cache")
                    useCaches = false
                }
                try {
                    if (c.responseCode in 200..299) {
                        val html = c.inputStream.bufferedReader().use { it.readText() }
                        val m = Regex("/bundle/(pb-guard-[A-Za-z0-9_-]+\\.js)").find(html)
                        liveGuard = m?.groupValues?.get(1)
                    }
                } finally { try { c.disconnect() } catch (_: Throwable) {} }
            } catch (_: Throwable) {}
            val lg = liveGuard
            if (lg != null && !GuardPolicyClient.isApproved(lg)) {
                GuardPolicyClient.refresh(applicationContext, 4000)
            }
            val ok = lg == null || GuardPolicyClient.isApproved(lg)
            ui.post {
                preflightBusy = false
                if (guardBlocked) return@post
                if (!ok) {
                    guardBadge?.text = "Guard: update required"
                    blockGuardHard("live=" + lg)
                    return@post
                }
                if (lg != null) RuntimeDiagnostics.put("guard_live_preflight", lg)
                statusGuardName = GuardPolicyClient.activeFile
                statusGuardState = "ปกติ"
                refreshStatus()
                recordHostRuntime()
                overlay?.update("GeckoView: loading...")
                try { sess.loadUri("https://shootingpoint.xyz/") } catch (_: Throwable) {}
            }
        }.start()
    }

    private fun buildGame() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val rt = try {
            GeckoRuntime.create(this, GeckoRuntimeSettings.Builder()
                .javaScriptEnabled(true)
                .remoteDebuggingEnabled(BuildConfig.DEBUG)
                .consoleOutput(BuildConfig.DEBUG)
                // Emulator stability: isolated content process loses the WebGL context
                // on LDPlayer-style passthrough GL (Turnstile -> white screen).
                .fissionEnabled(false)
                .isolatedProcessEnabled(false)
                .inputAutoZoomEnabled(false)
                .doubleTapZoomingEnabled(false)
                .build())
        } catch (e: Throwable) { Log.e("PBS", "gecko create: ${e.message}"); showBlocked(); return }
        geckoRuntime = rt
        try {
            val prefs = listOf(
                Pair("webgl.out-of-process.enable", false),
                Pair("webgl.threadsafe-gl.force-disable", true),
                Pair("webgl.disable-fail-if-major-performance-caveat", true)
            )
            for ((name, v) in prefs) {
                try {
                    GeckoPreferenceController.setGeckoPref(name, v, GeckoPreferenceController.PREF_BRANCH_USER)
                    Log.i("PBS_EXT", "gecko pref set: $name")
                } catch (e: Throwable) { Log.e("PBS_EXT", "pref $name: ${e.message}") }
            }
        } catch (_: Throwable) {}

        // No UA override: GeckoView 162 emits the same Firefox UA as the official client.
        val sess = GeckoSession()
        session = sess
        sess.setNavigationDelegate(navDelegate)
        overlay = EspOverlay(this)
        val gv = GeckoView(this)
        gv.setBackgroundColor(Color.BLACK)
        geckoView = gv
        root.addView(gv, FrameLayout.LayoutParams(-1, -1))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        guardBadge = TextView(this).apply {
            setOnClickListener { showDiagnostics() }
            text = "สถานะระบบ\nกำลังเริ่ม..."
            textSize = 11f
            setTextColor(Color.rgb(210, 230, 245))
            setPadding(16, 10, 16, 12)
            setLineSpacing(2f, 1.05f)
            maxWidth = (280 * resources.displayMetrics.density).toInt()
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.argb(185, 10, 14, 20)); cornerRadius = 8f
            }
        }
        val gbLp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        gbLp.gravity = android.view.Gravity.TOP or android.view.Gravity.START
        val gbD = resources.displayMetrics.density
        gbLp.topMargin = (8 * gbD).toInt(); gbLp.leftMargin = (10 * gbD).toInt()
        root.addView(guardBadge, gbLp)
        guardBadge?.visibility = if (getSharedPreferences("pbs", MODE_PRIVATE).getBoolean("showGuard", true)) View.VISIBLE else View.GONE
        refreshStatus()
        buildPanel(root)
        setContentView(root)

        // app-bundled WebExtension: content script injects page.js and relays frames/cfg
        // over nativeMessaging; no guard interception (page.js checks the policy pin).
        try {
            rt.webExtensionController.setPromptDelegate(object : WebExtensionController.PromptDelegate {
                override fun onInstallPromptRequest(ext: WebExtension, permissions: Array<String>, hostPermissions: Array<String>, dataCollection: Array<String>): GeckoResult<WebExtension.PermissionPromptResponse>? {
                    Log.i("PBS_EXT", "install prompt: perms=" + permissions.size + " hosts=" + hostPermissions.size + " ext=" + ext.id)
                    return GeckoResult.fromValue(WebExtension.PermissionPromptResponse(true, true, false))
                }
                override fun onOptionalPrompt(ext: WebExtension, permissions: Array<String>, hostPermissions: Array<String>, dataCollection: Array<String>): GeckoResult<AllowOrDeny>? {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
            })
            rt.webExtensionController.ensureBuiltIn("resource://android/assets/pb_ext/", EXT_ID).accept(
                GeckoResult.Consumer<WebExtension> { ext ->
                    extension = ext
                    val cur = session
                    if (cur != null && ext != null) attachExtension(cur, ext)
                    Log.i("PBS_EXT", "extension ready: " + (ext?.id ?: "?"))
                    ui.post { cur?.let { preflightAndLoad(it) } }
                },
                GeckoResult.Consumer<Throwable> { e -> Log.e("PBS_EXT", "ensureBuiltIn: ${e?.message}"); ui.post { session?.let { preflightAndLoad(it) } } })
        } catch (e: Throwable) { Log.e("PBS_EXT", "ext: ${e.message}") }

        sess.open(rt)
        gv.setSession(sess)
        val ext = extension
        if (ext != null) attachExtension(sess, ext)
        recordHostRuntime()
        overlay?.update("GeckoView: checking guard...")
        // page load is started by preflightAndLoad() once the extension is ready
        Toast.makeText(this, "GeckoView 162 + Firefox UA", Toast.LENGTH_SHORT).show()
    }

    private fun buildPanel(root: FrameLayout) {
        val prefs = getSharedPreferences("pbs", MODE_PRIVATE)
        lang = prefs.getString("lang", "th") ?: "th"
        val density = resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }
        // full-screen tap-catcher under the panel: tap outside the cards (on the game area) closes the menu.
        // added BEFORE gear/scroll so those stay on top and remain clickable.
        scrim = View(this).apply {
            visibility = View.GONE; isClickable = true; setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { togglePanel() }
        }
        root.addView(scrim, FrameLayout.LayoutParams(-1, -1))
        val gear = TextView(this).apply {
            text = "⚙"; textSize = 26f; setTextColor(Color.argb(230, 140, 200, 255))
            setPadding(dp(14), dp(10), dp(14), dp(10)); elevation = 12f
        }
        val gp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        gp.gravity = android.view.Gravity.TOP or android.view.Gravity.END; gp.topMargin = dp(8); gp.rightMargin = dp(8)
        root.addView(gear, gp)
        // drag the gear anywhere; a tap (no movement) toggles the panel
        var startX = 0f; var startY = 0f; var moved = false
        gear.setOnTouchListener { v, e ->
            val lp = v.layoutParams as FrameLayout.LayoutParams
            when (e.action) {
                android.view.MotionEvent.ACTION_DOWN -> { startX = e.rawX; startY = e.rawY; moved = false; dX = v.x - e.rawX; dY = v.y - e.rawY; true }
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (Math.abs(e.rawX - startX) > 12f || Math.abs(e.rawY - startY) > 12f) moved = true
                    if (moved) {
                        lp.leftMargin = (e.rawX + dX).toInt(); lp.topMargin = (e.rawY + dY).toInt()
                        lp.gravity = android.view.Gravity.TOP or android.view.Gravity.START; v.layoutParams = lp
                    }
                    true
                }
                android.view.MotionEvent.ACTION_UP -> { if (!moved) togglePanel(); true }
                else -> false
            }
        }
        // top-left HUD toggle button — hidden for clean screen; uncomment when debugging:
        // val hudBtn = TextView(this).apply {
        //     text = "H"; textSize = 20f; setTextColor(Color.argb(230, 140, 200, 255))
        //     setPadding(dp(14), dp(10), dp(14), dp(10)); elevation = 12f; isClickable = true
        //     setOnClickListener { val v = !prefs.getBoolean("showHud", true); prefs.edit().putBoolean("showHud", v).apply() }
        // }
        // val hp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        // hp.gravity = android.view.Gravity.TOP or android.view.Gravity.START; hp.topMargin = dp(8); hp.leftMargin = dp(8)
        // root.addView(hudBtn, hp)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(6), dp(6), dp(6)) }
        val scroll = android.widget.ScrollView(this).apply {
            addView(col); visibility = View.GONE; elevation = 12f; isVerticalScrollBarEnabled = false
        }
        panelScroll = scroll
        val sp = FrameLayout.LayoutParams(dp(340), FrameLayout.LayoutParams.WRAP_CONTENT)
        sp.gravity = android.view.Gravity.TOP or android.view.Gravity.END; sp.topMargin = dp(56); sp.rightMargin = dp(8)
        root.addView(scroll, sp)

        // ---- helpers ----
        fun card(title: String): LinearLayout {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(14))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.argb(242, 22, 26, 36)); cornerRadius = dp(12).toFloat()
                    setStroke(dp(1), Color.argb(90, 140, 200, 255))
                }
            }
            box.addView(TextView(this).apply {
                text = title; textSize = 14f; setTextColor(Color.rgb(140, 200, 255))
                letterSpacing = 0.1f; setPadding(0, 0, 0, dp(8))
            })
            val lp = LinearLayout.LayoutParams(-1, -2); lp.bottomMargin = dp(10); col.addView(box, lp)
            return box
        }
        fun check(parent: LinearLayout, key: String, label: String, def: Boolean, cb: () -> Unit = {}) {
            parent.addView(android.widget.CheckBox(this).apply {
                text = label; textSize = 15f; setTextColor(Color.WHITE); isChecked = prefs.getBoolean(key, def)
                setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean(key, v).apply(); cb() }
            })
        }
        fun slider(parent: LinearLayout, label: String, max: Int, min: Int, cur: Int, onChange: (Int) -> Unit, onDone: () -> Unit = {}, fmt: ((Int) -> String)? = null) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, 0) }
            row.addView(TextView(this).apply { text = label; textSize = 13f; setTextColor(Color.argb(220, 200, 210, 230)); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            var valV: TextView? = null
            if (fmt != null) { valV = TextView(this).apply { text = fmt(cur); textSize = 13f; setTextColor(Color.rgb(140, 200, 255)) }; row.addView(valV) }
            parent.addView(row)
            parent.addView(android.widget.SeekBar(this).apply {
                this.max = max; progress = cur.coerceIn(min, max)
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: android.widget.SeekBar?, v: Int, u: Boolean) { val vv = v.coerceAtLeast(min); onChange(vv); valV?.text = fmt?.invoke(vv) ?: "" }
                    override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(sb: android.widget.SeekBar?) { onDone() }
                })
            })
        }
        // single-select dropdown (lock mode): items = stored values, displays = shown labels
        fun dropdown(parent: LinearLayout, label: String, items: List<String>, displays: List<String>, curIdx: Int, onPick: (String) -> Unit) {
            parent.addView(TextView(this).apply { text = label; textSize = 13f; setTextColor(Color.argb(220, 200, 210, 230)); setPadding(0, dp(6), 0, 0) })
            val sp = android.widget.Spinner(this)
            val ad = object : android.widget.ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, displays) {
                override fun getView(pos: Int, cv: android.view.View?, p: android.view.ViewGroup): android.view.View {
                    val v = super.getView(pos, cv, p); (v as? TextView)?.setTextColor(Color.WHITE); return v
                }
                override fun getDropDownView(pos: Int, cv: android.view.View?, p: android.view.ViewGroup): android.view.View {
                    val v = super.getDropDownView(pos, cv, p); (v as? TextView)?.setTextColor(Color.BLACK); return v  // popup bg is light (default theme) → dark text
                }
            }
            ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            sp.adapter = ad; sp.setSelection(curIdx.coerceIn(0, displays.size - 1))
            var first = true
            sp.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: android.widget.AdapterView<*>?, v: android.view.View?, pos: Int, id: Long) { if (!first) onPick(items[pos]); first = false }
                override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
            }
            parent.addView(sp, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(4) })
        }
        fun chips(parent: LinearLayout, label: String, items: List<String>, cur: String, displays: List<String> = items, onPick: (String) -> Unit) {
            if (label.isNotEmpty()) parent.addView(TextView(this).apply { text = label; textSize = 13f; setTextColor(Color.argb(220, 200, 210, 230)); setPadding(0, dp(6), 0, 0) })
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            items.forEachIndexed { i, nm ->
                val c = TextView(this).apply {
                    text = displays[i]; textSize = 13f; setPadding(dp(12), dp(6), dp(12), dp(6)); setTextColor(Color.WHITE)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(if (nm == cur) Color.rgb(60, 120, 220) else Color.rgb(45, 50, 64)); cornerRadius = dp(8).toFloat()
                    }
                    setOnClickListener { onPick(nm)
                        for (i in 0 until r.childCount) (r.getChildAt(i).background as android.graphics.drawable.GradientDrawable)
                            .setColor(if (items[i] == nm) Color.rgb(60, 120, 220) else Color.rgb(45, 50, 64)) }
                }
                val lp = LinearLayout.LayoutParams(-2, -2); lp.rightMargin = dp(6); r.addView(c, lp)
            }
            parent.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(4) })
        }

        // ---- panel content (re-rendered on language change without recreating the activity/GeckoView) ----
        fun render() {
        col.removeAllViews()
        // ---- License + Language card ----
        val lic = card(tr("license"))
        val plan = prefs.getString("plan", "") ?: ""
        val exp = prefs.getString("expires", "") ?: ""
        lic.addView(TextView(this).apply {
            text = "$plan · ${if (exp.isEmpty()) tr("notlic") else exp}"
            textSize = 14f; setTextColor(Color.rgb(140, 220, 160))
        })
        chips(lic, tr("language"), listOf("th", "en"), lang) {
            prefs.edit().putString("lang", it).apply(); lang = it; render()
        }

        // ---- ESP card ----
        val esp = card(tr("esp"))
        for ((k, l) in listOf("espOn" to tr("espOn"), "box" to tr("box"), "skeleton" to tr("skeleton"), "name" to tr("name"), "hp" to tr("hpBar"))) {
            check(esp, k, l, true, { sendCfg() })
        }

        // ---- Appearance card ----
        val look = card(tr("appearance"))
        check(look, "showAlly", tr("showAlly"), true)
        check(look, "showHud", tr("showHud"), true)
        check(look, "showGuard", tr("showGuard"), true, { refreshGuardBadge() })
        slider(look, tr("textSize"), 40, 14, prefs.getInt("textSize", 24), { prefs.edit().putInt("textSize", it).apply() })
        look.addView(TextView(this).apply { text = tr("colors"); textSize = 13f; setTextColor(Color.argb(220, 200, 210, 230)); setPadding(0, dp(6), 0, 0) })
        val crow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((key, label, def) in listOf(Triple("colorEnemy", tr("cEnemy"), Color.rgb(255,70,70)), Triple("colorAlly", tr("cAlly"), Color.rgb(120,160,255)), Triple("colorSkel", tr("cSkel"), Color.rgb(255,255,255)))) {
            val sw = TextView(this).apply {
                text = label; textSize = 12f; setTextColor(Color.BLACK); setPadding(dp(10), dp(8), dp(10), dp(8))
                setBackgroundColor(prefs.getInt(key, def))
                setOnClickListener { pickColor(key, label, def, it as TextView) }
            }
            val lp = LinearLayout.LayoutParams(-2, -2); lp.rightMargin = dp(8); crow.addView(sw, lp)
        }
        look.addView(crow)

        // ---- Aim card ----
        val bones = listOf("Head", "Neck", "Chest", "Pelvis", "L_Hand", "R_Hand", "L_Foot", "R_Foot")
        val boneIdx = mapOf("Head" to 0, "Neck" to 3, "Chest" to 4, "Pelvis" to 2, "L_Hand" to 7, "R_Hand" to 10, "L_Foot" to 13, "R_Foot" to 16)
        val aim = card(tr("aim"))
        check(aim, "aimOn", tr("aimOn"), false, { sendCfg() })
        // Lock mode = ONE dropdown: Auto first, then each bone below it. Auto → soft nearest bone
        // (the exclude-bones list applies here); picking a bone → fixed lock on that bone and the
        // exclude feature is hidden since it only makes sense for Auto.
        val curMode = prefs.getString("aimMode", "auto")!!
        val lockVals = listOf("auto") + bones.map { boneIdx[it].toString() }
        val lockShown = listOf(tr("aimLockAuto")) + bones
        val lockSel = if (curMode == "bone") lockVals.indexOf(prefs.getString("aimBone", "0")) else 0
        dropdown(aim, tr("aimMode"), lockVals, lockShown, if (lockSel < 0) 0 else lockSel) { v ->
            if (v == "auto") prefs.edit().putString("aimMode", "auto").apply()
            else prefs.edit().putString("aimMode", "bone").putString("aimBone", v).apply()
            exclBox?.visibility = if (v == "auto") View.VISIBLE else View.GONE
            sendCfg()
        }
        chips(aim, tr("aimHold"), listOf("always", "fire", "key"), prefs.getString("aimHold", "always")!!,
              listOf(tr("holdAlways"), tr("holdFire"), tr("holdKey2"))) {
            prefs.edit().putString("aimHold", it).apply()
            bindBtn?.visibility = if (it == "key") View.VISIBLE else View.GONE
            sendCfg()
        }
        val savedKey = prefs.getInt("aimKeyCode", -1)
        aimMouseBtn = prefs.getInt("aimMouseBtn", -1)
        val bindLabel = when {
            savedKey >= 0 -> android.view.KeyEvent.keyCodeToString(savedKey).removePrefix("KEYCODE_")
            aimMouseBtn != -1 -> mouseName(aimMouseBtn)
            else -> tr("tapPress")
        }
        bindBtn = TextView(this).apply {
            text = tr("holdKey") + ": " + bindLabel
            textSize = 13f; setTextColor(Color.WHITE); setPadding(dp(12), dp(8), dp(12), dp(8))
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.rgb(45, 50, 64)); cornerRadius = dp(8).toFloat() }
            setOnClickListener { capturing = true; text = tr("pressKey"); postDelayed({ if (capturing) { capturing = false; text = tr("holdKey") + ": " + tr("tapPress") } }, 6000) }
        }
        bindBtn?.visibility = if (prefs.getString("aimHold", "always") == "key") View.VISIBLE else View.GONE
        aim.addView(bindBtn, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(4) })
        slider(aim, tr("fov"), 500, 0, prefs.getInt("aimFovPx", 240), { prefs.edit().putInt("aimFovPx", it).apply() }, { sendCfg() }, fmt = { "$it px" })
        slider(aim, tr("speed"), 20, 1, prefs.getInt("aimSmooth", 8), { prefs.edit().putInt("aimSmooth", it).apply() }, { sendCfg() }, fmt = { it.toString() })
        check(aim, "showFov", tr("showFov"), false)
        check(aim, "aimVisibleOnly", tr("noWall"), true, { sendCfg() })
        // exclude bones — Auto only, so its container is hidden when a fixed bone is locked
        val excl = (prefs.getStringSet("aimExclude", emptySet()) ?: emptySet()).toMutableSet()
        val ebox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = if (curMode == "auto") View.VISIBLE else View.GONE }
        ebox.addView(TextView(this).apply { text = tr("excl"); textSize = 13f; setTextColor(Color.argb(220, 200, 210, 230)); setPadding(0, dp(6), 0, 0) })
        val exRow = HorizontalScrollView(this)
        val exInner = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val allBones = listOf("Head","Spine3","Pelvis","Neck","Spine2","L_UpArm","L_ForeArm","L_Hand","R_UpArm","R_ForeArm","R_Hand","L_Thigh","L_Calf","L_Foot","R_Thigh","R_Calf","R_Foot")
        allBones.forEachIndexed { i, nm ->
            val t = TextView(this).apply {
                text = nm; textSize = 12f; setPadding(dp(10), dp(6), dp(10), dp(6)); setTextColor(Color.WHITE)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(if (excl.contains(i.toString())) Color.rgb(180, 60, 60) else Color.rgb(45, 50, 64)); cornerRadius = dp(8).toFloat()
                }
                setOnClickListener {
                    val s = i.toString()
                    if (excl.contains(s)) excl.remove(s) else excl.add(s)
                    (background as android.graphics.drawable.GradientDrawable).setColor(if (excl.contains(s)) Color.rgb(180, 60, 60) else Color.rgb(45, 50, 64))
                    prefs.edit().putStringSet("aimExclude", excl).apply(); sendCfg()
                }
            }
            val lp = LinearLayout.LayoutParams(-2, -2); lp.rightMargin = dp(6); exInner.addView(t, lp)
        }
        exRow.addView(exInner); ebox.addView(exRow, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(4) })
        aim.addView(ebox, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(4) })
        exclBox = ebox

        // ---- TURBO / RECOIL / SPREAD card ----
        val turbo = card(tr("turbo"))
        check(turbo, "fastReloadOn", tr("fastReload"), false, { sendCfg() })
        slider(turbo, tr("fastReloadLvl"), 90, 0, prefs.getInt("fastReloadLevel", 40),
            { prefs.edit().putInt("fastReloadLevel", it).apply() }, { sendCfg() }, fmt = { "$it%" })
        check(turbo, "fastSwapOn", tr("fastSwap"), false, { sendCfg() })
        slider(turbo, tr("fastSwapLvl"), 90, 0, prefs.getInt("fastSwapLevel", 60),
            { prefs.edit().putInt("fastSwapLevel", it).apply() }, { sendCfg() }, fmt = { "$it%" })
        check(turbo, "noRecoilOn", tr("noRecoil"), false, { sendCfg() })
        slider(turbo, tr("noRecoilLvl"), 100, 0, prefs.getInt("noRecoilLevel", 100),
            { prefs.edit().putInt("noRecoilLevel", it).apply() }, { sendCfg() }, fmt = { "$it%" })
        check(turbo, "noSpreadOn", tr("noSpread"), false, { sendCfg() })
        slider(turbo, tr("noSpreadLvl"), 100, 0, prefs.getInt("noSpreadLevel", 100),
            { prefs.edit().putInt("noSpreadLevel", it).apply() }, { sendCfg() }, fmt = { "$it%" })

        // ---- DATA / 1-click cleanup card (matches PC CLEANUP tools card) ----
        val data = card(tr("dataTitle"))
        val cleanBtn = Button(this).apply {
            text = tr("cleanAll")
            textSize = 14f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.rgb(37, 99, 235))
                cornerRadius = dp(8).toFloat()
            }
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { confirmCleanAll() }
        }
        data.addView(cleanBtn, LinearLayout.LayoutParams(-1, -2))
        data.addView(TextView(this).apply {
            text = tr("cleanDesc")
            textSize = 12f
            setTextColor(Color.argb(200, 200, 210, 230))
            setPadding(0, dp(8), 0, 0)
        }, LinearLayout.LayoutParams(-1, -2))
        }
        render()
    }

    private fun isAllowedHost(h: String): Boolean {
        if (h == "shootingpoint.xyz" || h.endsWith(".shootingpoint.xyz")) return true
        // Discord OAuth (discord.com/oauth2/authorize, login, 2FA) must stay in-app so the
        // session cookie and the ?code&state redirect land in this session.
        if (h == "discord.com" || h.endsWith(".discord.com")) return true
        if (h == "discordapp.com" || h.endsWith(".discordapp.com")) return true
        return false
    }

    /* manual wipe button on the key screen (never runs automatically). */
    private fun clearFlags(): Long =
        WebExtension.BrowsingDataDelegate.Type.CACHE or
        WebExtension.BrowsingDataDelegate.Type.COOKIES or
        WebExtension.BrowsingDataDelegate.Type.FORM_DATA or
        WebExtension.BrowsingDataDelegate.Type.LOCAL_STORAGE or
        WebExtension.BrowsingDataDelegate.Type.PASSWORDS or
        WebExtension.BrowsingDataDelegate.Type.HISTORY

    private fun wipeAllWebData() {
        val rt = geckoRuntime
        val done: () -> Unit = {
            ui.post { try { Toast.makeText(this, "ล้างข้อมูลแล้ว", Toast.LENGTH_SHORT).show() } catch (_: Throwable) {} }
        }
        if (rt != null) {
            try {
                rt.storageController.clearDataFromBaseDomain("shootingpoint.xyz", clearFlags())
                rt.storageController.clearData(clearFlags()).accept(
                    GeckoResult.Consumer<Void?> { done() },
                    GeckoResult.Consumer<Throwable> { done() })
                return
            } catch (_: Throwable) {}
        }
        ProfileRuntime.wipeGecko(this)
        done()
    }

    private fun confirmCleanAll() {
        AlertDialog.Builder(this)
            .setTitle(tr("cleanConfirmTitle"))
            .setMessage(tr("cleanConfirmMsg"))
            .setPositiveButton(tr("cleanRun")) { _, _ -> cleanAllAndReload() }
            .setNegativeButton(tr("cleanCancel"), null)
            .show()
    }

    private fun newSession(rt: GeckoRuntime): GeckoSession {
        val sess = GeckoSession()
        sess.setNavigationDelegate(navDelegate)
        sess.open(rt)
        val ext = extension
        if (ext != null) attachExtension(sess, ext)
        return sess
    }

    private fun reloadGame(rt: GeckoRuntime) {
        val old = session
        msgPort = null
        try { old?.stop() } catch (_: Throwable) {}
        try { old?.loadUri("about:blank") } catch (_: Throwable) {}
        try { old?.setActive(false) } catch (_: Throwable) {}
        try { old?.close() } catch (_: Throwable) {}
        val sess = newSession(rt)
        session = sess
        geckoView?.setSession(sess)
        overlay?.update("GeckoView: checking guard...")
        preflightAndLoad(sess)
    }

    /* PC CLEANUP parity: wipe cache/cookies/storage in the Gecko profile, then
       open a fresh session and reload the game while keeping the license. */
    private fun cleanAllAndReload() {
        try { panelScroll?.visibility = View.GONE } catch (_: Throwable) {}
        try { scrim?.visibility = View.GONE } catch (_: Throwable) {}
        try { overlay?.update("") } catch (_: Throwable) {}
        val rt = geckoRuntime
        val after: () -> Unit = {
            ui.post {
                try { Toast.makeText(this, tr("cleanDone"), Toast.LENGTH_SHORT).show() } catch (_: Throwable) {}
                if (guardBlocked) return@post
                if (sessionKey.isNotEmpty() && rt != null) reloadGame(rt) else showKeyScreen()
            }
        }
        if (rt == null) { after(); return }
        try {
            rt.storageController.clearDataFromBaseDomain("shootingpoint.xyz", clearFlags())
            rt.storageController.clearData(clearFlags()).accept(
                GeckoResult.Consumer<Void?> { after() },
                GeckoResult.Consumer<Throwable> { after() })
        } catch (_: Throwable) { after() }
    }

    private fun onGuardPolicyChanged() {
        try {
            guardBlocked = false
            statusGuardState = "กำลังอัปเดต..."
            refreshStatus()
            overlay?.update("")
            sendCfg()
            msgPort = null
            session?.let { preflightAndLoad(it) }
        } catch (_: Throwable) {}
    }

    private fun recordHostRuntime() {
        try {
            RuntimeDiagnostics.put("app_version", BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")")
            RuntimeDiagnostics.put("android", android.os.Build.VERSION.RELEASE + " SDK " + android.os.Build.VERSION.SDK_INT)
            RuntimeDiagnostics.put("device", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
            RuntimeDiagnostics.put("host_engine", ENGINE_NAME)
            RuntimeDiagnostics.put("host_ua", "Firefox/162.0 (GeckoView default UA)")
            RuntimeDiagnostics.put("guard_policy_file", GuardPolicyClient.activeFile)
            RuntimeDiagnostics.put("guard_policy_sha", GuardPolicyClient.activeSha)
            RuntimeDiagnostics.save(this)
        } catch (_: Throwable) {}
    }

    private fun showDiagnostics() {
        try {
            val text = RuntimeDiagnostics.snapshot() + "\n\nfile: " + filesDir.absolutePath + "/runtime_diag.json"
            val tv = TextView(this).apply {
                this.text = text
                textSize = 11f
                setTextIsSelectable(true)
                setPadding(28, 28, 28, 28)
            }
            val sv = android.widget.ScrollView(this).apply { addView(tv) }
            AlertDialog.Builder(this).setTitle("Runtime diagnostics").setView(sv)
                .setPositiveButton(tr("ok"), null).show()
        } catch (_: Throwable) {}
    }

    private fun togglePanel() {
        val s = panelScroll ?: return
        val show = s.visibility != View.VISIBLE
        s.visibility = if (show) View.VISIBLE else View.GONE
        scrim?.visibility = if (show) View.VISIBLE else View.GONE
    }

    /* RGB color picker dialog; saves ARGB int to prefs and repaints the swatch */
    private fun pickColor(key: String, label: String, def: Int, sw: TextView) {
        val cur = getSharedPreferences("pbs", MODE_PRIVATE).getInt(key, def)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        val preview = View(this).apply { setBackgroundColor(cur); layoutParams = LinearLayout.LayoutParams(-1, (48 * resources.displayMetrics.density).toInt()) }
        box.addView(preview)
        val chans = intArrayOf(Color.red(cur), Color.green(cur), Color.blue(cur))
        val sb = arrayOfNulls<android.widget.SeekBar>(3)
        for (i in 0..2) {
            box.addView(TextView(this).apply { text = listOf("แดง","เขียว","น้ำเงิน")[i]; textSize = 13f; setTextColor(Color.WHITE) })
            sb[i] = android.widget.SeekBar(this).apply {
                max = 255; progress = chans[i]
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: android.widget.SeekBar?, v: Int, u: Boolean) {
                        chans[i] = v; preview.setBackgroundColor(Color.rgb(chans[0], chans[1], chans[2]))
                    }
                    override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
                })
            }
            box.addView(sb[i])
        }
        AlertDialog.Builder(this).setTitle(label).setView(box)
            .setPositiveButton(tr("ok")) { _, _ ->
                val c = Color.rgb(chans[0], chans[1], chans[2])
                getSharedPreferences("pbs", MODE_PRIVATE).edit().putInt(key, c).apply(); sw.setBackgroundColor(c)
            }
            .setNegativeButton(tr("close"), null).show()
    }

    private fun toJson(message: Any?): JSONObject? =
        message as? JSONObject ?: try { JSONObject(message.toString()) } catch (_: Throwable) { null }

    /* nativeMessaging from the extension content script. No guard interception:
       guard filename checks and the policy pin live in page.js + GuardPolicyClient. */
    private val nativeDelegate = object : WebExtension.MessageDelegate {
        override fun onMessage(name: String, message: Any, sender: WebExtension.MessageSender): GeckoResult<Any?> {
            handlePortMessage(message)
            return GeckoResult.fromValue(null as Any?)
        }
        override fun onConnect(port: WebExtension.Port) {
            port.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, p: WebExtension.Port) { handlePortMessage(message) }
                override fun onDisconnect(p: WebExtension.Port) {
                    if (msgPort === p) { msgPort = null; statusBridge = false; refreshStatus() }
                }
            })
            msgPort = port
            statusBridge = true
            refreshStatus()
            Log.i("PBS_EXT", "native port connected")
            sendCfg()
        }
    }

    private fun handlePortMessage(message: Any?) {
        val o = toJson(message) ?: return
        when (o.optString("type")) {
            "frame" -> if (!guardBlocked) overlay?.update(o.optString("data"))
            "diag" -> {
                val msg = o.optString("msg")
                Log.i("PBS_WV", "page: " + msg)
                RuntimeDiagnostics.put("last_diag", msg)
                statusLastDiag = msg
                refreshStatus()
            }
            "stat" -> {
                val d = o.optJSONObject("data") ?: try { JSONObject(o.optString("data")) } catch (_: Throwable) { null }
                if (d != null) {
                    statusLastStatAt = System.currentTimeMillis()
                    statusPage = true
                    statusMatch = d.optBoolean("match", false)
                    statusZm = d.optBoolean("zm", false)
                    statusJb = d.optBoolean("jb", false)
                    statusGun = d.optBoolean("gun", false)
                    statusFps = d.optInt("fps", 0)
                    statusAim = d.optBoolean("aim", false)
                    statusRcs = d.optBoolean("rcs", false)
                    statusRcsLevel = d.optInt("rcsLevel", 0)
                    statusGunName = d.optString("gunName", "")
                    statusGunInfo = d.optString("gunInfo", "")
                    refreshStatus()
                }
            }
            "runtime" -> { RuntimeDiagnostics.putJson("page_runtime", o.optString("data")); RuntimeDiagnostics.saveThrottled(this) }
            "ready", "getcfg" -> sendCfg()
            "guard" -> blockGuardUpdate(o.optString("msg"))
            "guardok" -> updateGuardStatus(o.optString("msg"))
            "safe_stop" -> Log.i("PBS_EXT", "safe_stop: " + o.optString("msg"))
        }
    }

    private fun refreshGuardBadge() {
        val show = getSharedPreferences("pbs", MODE_PRIVATE).getBoolean("showGuard", true)
        guardBadge?.visibility = if (show && !guardBlocked) View.VISIBLE else View.GONE
    }

    private fun updateGuardStatus(name: String) {
        if (guardBlocked) return
        ui.post {
            statusGuardName = name
            statusGuardState = "ปกติ"
            refreshStatus()
            refreshGuardBadge()
        }
    }

    private fun blockGuardUpdate(actual: String) {
        if (guardBlocked || guardRefreshing) return
        statusGuardState = "พบ guard ใหม่ กำลังตรวจ..."
        refreshStatus()
        val candidate = actual.substringBefore(" ")
        if (candidate.startsWith("pb-guard-") && candidate.endsWith(".js")) {
            /* PC-like hot-pin: on mismatch refresh the signed guard policy once;
               if it now approves this guard, reload with the new pin instead of
               locking the customer out. */
            guardRefreshing = true
            Thread {
                val ok = GuardPolicyClient.refresh(applicationContext, 4000)
                ui.post {
                    guardRefreshing = false
                    if (ok && GuardPolicyClient.isApproved(candidate)) {
                        guardBlocked = false
                        statusGuardState = "กำลังอัปเดต guard..."
                        refreshStatus()
                        overlay?.update("")
                        sendCfg()
                        msgPort = null
                        session?.let { preflightAndLoad(it) }
                    } else {
                        blockGuardHard(actual)
                    }
                }
            }.start()
            return
        }
        blockGuardHard(actual)
    }

    private fun blockGuardHard(actual: String) {
        if (guardBlocked) return
        guardBlocked = true
        statusGuardState = "ถูกบล็อก (guard เปลี่ยน)"
        refreshStatus()
        Log.i("PBS_GUARD", "guard changed: " + actual)
        ui.post {
            try { session?.stop() } catch (_: Throwable) {}
            try { session?.loadUri("about:blank") } catch (_: Throwable) {}
            try { session?.setActive(false) } catch (_: Throwable) {}
            try { overlay?.update(""); overlay?.visibility = View.GONE } catch (_: Throwable) {}
            try { geckoView?.visibility = View.GONE } catch (_: Throwable) {}
            setContentView(View(this).apply { setBackgroundColor(Color.BLACK) })
            showGuardDialog(actual)
        }
    }

    private fun showGuardDialog(actual: String) {
        val density = resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }
        try {
            val dialog = Dialog(this)
            dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            dialog.setCancelable(false)
            dialog.setCanceledOnTouchOutside(false)
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.rgb(16, 18, 24))
                setPadding(dp(22), dp(18), dp(22), dp(18))
            }
            box.addView(View(this).apply { setBackgroundColor(Color.rgb(255, 143, 31)) },
                LinearLayout.LayoutParams(-1, dp(4)))
            fun label(txt: String, size: Float, col: Int, top: Int): TextView = TextView(this).apply {
                text = txt
                textSize = size
                setTextColor(col)
                gravity = android.view.Gravity.CENTER
                setPadding(0, dp(top), 0, 0)
            }
            box.addView(label(tr("guardTitle"), 20f, Color.WHITE, 18))
            box.addView(label(tr("guardBody"), 14f, Color.rgb(184, 192, 208), 10))
            val detail = tr("guardDetail").replace("%s", actual.ifBlank { "not-found" })
            box.addView(label(detail, 12f, Color.rgb(138, 147, 166), 12))
            val btn = TextView(this).apply {
                text = tr("close")
                textSize = 15f
                setTextColor(Color.WHITE)
                gravity = android.view.Gravity.CENTER
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(35, 41, 54))
                    cornerRadius = dp(8).toFloat()
                }
                setOnClickListener {
                    try { dialog.dismiss() } catch (_: Throwable) {}
                    try { finishAndRemoveTask() } catch (_: Throwable) { finish() }
                    android.os.Process.killProcess(android.os.Process.myPid())
                }
            }
            box.addView(btn, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
            dialog.setContentView(box)
            dialog.setOnShowListener {
                try {
                    val w = dialog.window ?: return@setOnShowListener
                    val lp = w.attributes
                    lp.width = (resources.displayMetrics.widthPixels * 0.92f).toInt()
                    w.attributes = lp
                    w.setBackgroundDrawable(GradientDrawable().apply {
                        setColor(Color.rgb(16, 18, 24))
                        cornerRadius = dp(12).toFloat()
                    })
                } catch (_: Throwable) {}
            }
            dialog.show()
        } catch (_: Throwable) {
            AlertDialog.Builder(this)
                .setTitle(tr("guardTitle"))
                .setMessage(tr("guardBody") + "\n\npb-guard: " + actual)
                .setCancelable(false)
                .setPositiveButton(tr("close")) { _, _ ->
                    try { finishAndRemoveTask() } catch (_: Throwable) { finish() }
                }
                .show()
        }
    }

    private fun sendCfg() {
        if (guardBlocked) return
        val prefs = getSharedPreferences("pbs", MODE_PRIVATE)
        val cfg = JSONObject()
        for (k in listOf("espOn", "box", "skeleton", "name", "hp", "aimOn", "fastReloadOn", "fastSwapOn", "noRecoilOn", "noSpreadOn")) cfg.put(k, prefs.getBoolean(k, k == "espOn" || k == "box" || k == "skeleton" || k == "name" || k == "hp"))
        cfg.put("fastReloadLevel", prefs.getInt("fastReloadLevel", 40))
        cfg.put("fastSwapLevel", prefs.getInt("fastSwapLevel", 60))
        cfg.put("noRecoilLevel", prefs.getInt("noRecoilLevel", 100))
        cfg.put("noSpreadLevel", prefs.getInt("noSpreadLevel", 100))
        cfg.put("aimFovPx", prefs.getInt("aimFovPx", 240))
        cfg.put("aimSmooth", prefs.getInt("aimSmooth", 8))
        cfg.put("aimStrength", 1.0)  // gain UI removed; fixed at 1.0 (aim power driven by smoothness only)
        cfg.put("aimMode", prefs.getString("aimMode", "auto"))
        cfg.put("aimBone", prefs.getString("aimBone", "0"))
        cfg.put("aimHold", prefs.getString("aimHold", "always"))
        cfg.put("aimVisibleOnly", prefs.getBoolean("aimVisibleOnly", true))
        cfg.put("aimKey", prefs.getString("aimKey", ""))
        cfg.put("aimHeld", physKeyHeld || aimMouseHeld)
        val excl = JSONArray()
        val ex = prefs.getStringSet("aimExclude", emptySet()) ?: emptySet()
        for (s in ex) excl.put(s.toInt())
        cfg.put("aimExclude", excl)
        cfg.put("guardFile", GuardPolicyClient.activeFile)
        try {
            val m = JSONObject().put("type", "cfg")
            for (k in cfg.keys()) m.put(k, cfg.get(k))
            ui.post { try { msgPort?.postMessage(m) } catch (_: Throwable) {} }
        } catch (_: Throwable) {}
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        val u = intent.data ?: return
        if (u.host == "shootingpoint.xyz") { session?.loadUri(u.toString()); if (overlay == null) gate() }
    }

    override fun onDestroy() {
        ui.removeCallbacks(securityWatch)
        ui.removeCallbacks(policyWatch)
        ui.removeCallbacks(statusWatch)
        sessionKey = ""
        msgPort = null
        try { session?.close() } catch (_: Throwable) {}
        session = null; geckoView = null; extension = null
        try { geckoRuntime?.shutdown() } catch (_: Throwable) {}
        geckoRuntime = null
        super.onDestroy()
    }
}

private const val EXT_ID = "pb@yorur5r5.local"
private const val ENGINE_NAME = "Firefox/162.0 (GeckoView 162.0.20261214154921)"

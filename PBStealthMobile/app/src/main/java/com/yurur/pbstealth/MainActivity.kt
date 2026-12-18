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
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import android.webkit.WebStorage
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/* WebView (Android System WebView / Chromium) port: game loads in the system WebView,
   a document-start script (assets/webview.js = bridge + page.js) is injected into the
   page's MAIN world before game scripts, ESP frames go up via the PB_BRIDGE
   WebMessageListener, cfg goes back through the JavaScriptReplyProxy. No game-file edits. */
class MainActivity : Activity() {
    private var guardBlocked = false
    private var guardBadge: TextView? = null
    @Volatile private var sessionKey = ""
    private var webView: WebView? = null
    @Volatile private var reply: JavaScriptReplyProxy? = null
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
                val prevSha = GuardPolicyClient.activeSha
                GuardPolicyClient.refresh(applicationContext, 4000)
                if (!prevFile.equals(GuardPolicyClient.activeFile, true) || !prevSha.equals(GuardPolicyClient.activeSha, true)) {
                    ui.post { onGuardPolicyChanged() }
                }
            }.start()
            ui.postDelayed(this, 5 * 60 * 1000L)
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // hide the status bar via the window flag only.
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        // WebView CDP remote debugging: only in debug builds, never in customer APKs.
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        if (!Integrity.ok(this)) { showBlocked(); return }
        GuardPolicyClient.loadCache(this)
        gate()
        UpdateManager.autoCheck(this)
        ui.postDelayed(securityWatch, 8000L)
        ui.postDelayed(policyWatch, 5 * 60 * 1000L)
    }

    private fun blockGame() {
        try {
            webView?.let { wv -> wv.stopLoading(); wv.loadUrl("about:blank"); wv.destroy() }
        } catch (_: Throwable) {}
        webView = null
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
    override fun onPause() { super.onPause(); webView?.onPause() }
    override fun onResume() {
        super.onResume()
        if (!BuildConfig.DEBUG && !Integrity.ok(this)) { blockGame(); return }
        webView?.onResume()
        UpdateManager.autoCheck(this)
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
        "noRecoil" to "ไร้แรงดีด (No Recoil)|No recoil", "noRecoilLvl" to "ระดับลดแรงดีด|Recoil level",
        "noSpread" to "กระสุนตรง (No Spread)|No spread", "noSpreadLvl" to "ระดับลดการกระจาย|Spread level",
        "showGuard" to "แสดงสถานะ Guard มุมซ้ายบน|Show guard status",
        "guardTitle" to "ตัวตรวจของเกม (guard) มีอัปเดต|The game's anti-cheat (guard) has updated",
        "guardBody" to "ระบบหยุดให้บริการชั่วคราวเพื่อตรวจสอบความปลอดภัย\nกรุณาอย่าหลีกเลี่ยง และรอประกาศอัปเดตจากแอดมิน|Play is paused while the guard update is reviewed.\nPlease wait for an admin update.",
        "guardDetail" to "pb-guard: %s|pb-guard: %s",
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

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildGame() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val wv = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportMultipleWindows(false)
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setGeolocationEnabled(false)
            if (android.os.Build.VERSION.SDK_INT >= 26) settings.safeBrowsingEnabled = true
            settings.textZoom = 100
            // Present a normal Chrome Android UA to the game/guard (hide the "; wv)" WebView token).
            try {
                val rawUa = WebSettings.getDefaultUserAgent(context)
                settings.userAgentString = rawUa.replace("; wv)", ")").replace(" Version/4.0", "")
            } catch (_: Throwable) {}
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                    val h = request?.url?.host ?: return false
                    // game + Discord OAuth run inside this WebView (login cookie must land
                    // here); everything else opens nothing.
                    if (isAllowedHost(h)) return false
                    Log.i("PBS", "blocked nav: " + request?.url)
                    return true
                }
                override fun shouldInterceptRequest(view: WebView?, request: android.webkit.WebResourceRequest?): WebResourceResponse? {
                    val u = request?.url ?: return null
                    val s = u.toString()
                    if (!s.contains("/bundle/pb-guard-")) return null
                    val name = u.path?.substringAfterLast('/') ?: return null
                    if (!GuardPolicyClient.isApproved(name)) {
                        Log.i("PBS_GUARD", "guard intercept blocked: " + name + " expected=" + GuardPolicyClient.activeFile)
                        ui.post { blockGuardUpdate(name) }
                        return blockedJsResponse()
                    }
                    return fetchAndVerifyGuard(s, name, isScriptLoad(request))
                }
            }
        }
        webView = wv
        overlay = EspOverlay(this)
        root.addView(wv, FrameLayout.LayoutParams(-1, -1))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        guardBadge = TextView(this).apply {
            text = "Guard: checking..."
            textSize = 11f
            setTextColor(Color.rgb(170, 210, 230))
            setPadding(16, 7, 16, 7)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.argb(170, 10, 14, 20)); cornerRadius = 8f
            }
        }
        val gbLp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        gbLp.gravity = android.view.Gravity.TOP or android.view.Gravity.START
        val gbD = resources.displayMetrics.density
        gbLp.topMargin = (8 * gbD).toInt(); gbLp.leftMargin = (10 * gbD).toInt()
        root.addView(guardBadge, gbLp)
        guardBadge?.visibility = if (getSharedPreferences("pbs", MODE_PRIVATE).getBoolean("showGuard", true)) View.VISIBLE else View.GONE
        buildPanel(root)
        setContentView(root)

        val origin = setOf("https://shootingpoint.xyz")
        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) ||
                !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                Toast.makeText(this, "WebView too old - update Android System WebView", Toast.LENGTH_LONG).show()
                return
            }
            val encBytes = assets.open("webview.bin").use { it.readBytes() }
            val scriptHash = MessageDigest.getInstance("SHA-256").digest(encBytes)
                .joinToString("") { "%02x".format(it) }
            if (BuildConfig.WEBVIEW_JS_SHA256.isNotEmpty() && scriptHash != BuildConfig.WEBVIEW_JS_SHA256) {
                showBlocked()
                return
            }
            val script = String(decryptWebview(encBytes), Charsets.UTF_8)
            // PB_BRIDGE message listener must be installed before loadUrl; the JS object is
            // injected into the page at document start (same origin rule), before game scripts.
            WebViewCompat.addWebMessageListener(wv, "PB_BRIDGE", origin, object : WebViewCompat.WebMessageListener {
                override fun onPostMessage(view: WebView, message: WebMessageCompat, sourceOrigin: Uri, isMainFrame: Boolean, replyProxy: JavaScriptReplyProxy) {
                    if (!isMainFrame) return
                    if (message.type != WebMessageCompat.TYPE_STRING) return
                    val raw = message.data ?: return
                    val first = reply == null
                    reply = replyProxy
                    if (first) sendCfg()
                    try {
                        val o = JSONObject(raw)
                        when (o.optString("type")) {
                            "frame" -> if (!guardBlocked) overlay?.update(o.optString("data"))
                            "diag" -> Log.i("PBS_WV", "page: " + o.optString("msg"))
                            // page.js asks for cfg on every document load; without this a new
                            // match page kept CFG defaults (settings appeared to reset each round)
                            "ready", "getcfg" -> sendCfg()
                            "guard" -> blockGuardUpdate(o.optString("msg"))
                            "guardok" -> updateGuardStatus(o.optString("msg"))
                        }
                    } catch (_: Throwable) {}
                }
            })
            WebViewCompat.addDocumentStartJavaScript(wv, script, origin)
            Log.i("PBS", "webview inject ok (${script.length} chars)")
        } catch (e: Throwable) { Log.e("PBS", "webview inject: ${e.message}"); showBlocked() }

        // Data cleanup is manual now (DATA card in the settings panel), so a Discord
        // login / game session survives an app restart.
        overlay?.update("WebView: loading…")
        wv.loadUrl("https://shootingpoint.xyz/")
        Toast.makeText(this, "WebView + PB_BRIDGE", Toast.LENGTH_SHORT).show()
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
        }
        render()
    }

    private fun isAllowedHost(h: String): Boolean {
        if (h == "shootingpoint.xyz" || h.endsWith(".shootingpoint.xyz")) return true
        // Discord OAuth (discord.com/oauth2/authorize, login, 2FA) must stay in-app so the
        // session cookie and the ?code&state redirect land in this WebView.
        if (h == "discord.com" || h.endsWith(".discord.com")) return true
        if (h == "discordapp.com" || h.endsWith(".discordapp.com")) return true
        return false
    }

    /* single manual wipe button on the key screen (never runs automatically):
       cookies, site storage (localStorage/IndexedDB), HTTP cache and history. */
    private fun wipeAllWebData() {
        try {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        } catch (_: Throwable) {}
        try {
            val tmp = WebView(this)
            tmp.clearCache(true)
            tmp.destroy()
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

    /* Guard integrity fetch (Sn/ln) reads bundle JS files via fetch/XHR; only the
       actual module script load should receive the patched body (PC GuardPatcher
       patches resourceType=="Script" only). Other requests get verified original. */
    private fun isScriptLoad(request: android.webkit.WebResourceRequest?): Boolean {
        val h = request?.requestHeaders ?: return false
        val dest = h.entries.firstOrNull { it.key.equals("Sec-Fetch-Dest", ignoreCase = true) }?.value
        return dest != null && dest.equals("script", ignoreCase = true)
    }

    private fun blockedJsResponse(): WebResourceResponse {
        val js = "throw new Error('pb-guard: blocked by client gate');"
        return WebResourceResponse("text/javascript", "utf-8", 200, "OK", emptyMap(), ByteArrayInputStream(js.toByteArray(Charsets.UTF_8)))
    }

    /* PC GuardPatcher parity: add __pb.* to the guard allowlist, force the host
       flag to !0 (exposes window.__pb debug handles), strip the devtools debugger
       probe, and disable the top-level ForeignWatch timer/rAF/canvas watcher.
       All edits are digest-neutral (not inside any pb.attest function) on the live
       guard; the raw response SHA is verified before this runs, and guard fetch/XHR
       integrity requests receive the untouched original bytes. */
    private fun patchGuardBody(bytes: ByteArray): ByteArray {
        return try {
            var s = String(bytes, Charsets.UTF_8)
            val origLen = s.length
            var allow = false
            val allowNeedle = "(?:\\d+|__cf.*|"
            if (s.contains(allowNeedle)) {
                s = s.replace(allowNeedle, "(?:__pb.*|\\d+|__cf.*|")
                allow = true
            }
            val flagPatterns = listOf(
                Regex("""const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\[\s*[^\]]*\+\s*["']me["']\s*\]"""),
                Regex("""const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\.\s*hostname"""),
                Regex("""const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==\s*[A-Za-z_$][\w$]*\(\d+\)\s*&&\s*[A-Za-z_$][\w$]*\(location\[[A-Za-z_$][\w$]*\(\d+\)\]\)""")
            )
            var flagPatched = false
            for (re in flagPatterns) {
                val m = re.find(s) ?: continue
                val eq = s.indexOf('=', m.range.first)
                if (eq < 0) continue
                val end = exprEnd(s, eq)
                if (end <= eq) continue
                val candidate = s.substring(0, eq + 1) + "!0" + s.substring(end)
                if (candidate.length == s.length) continue
                s = candidate
                flagPatched = true
                break
            }
            if (!flagPatched) {
                Log.i("PBS_GUARD", "guard patch: host flag not found, serving original")
                return bytes
            }
            var dbgHits = 0
            val dbgRe = Regex("""(?<![\w$.])debugger\s*;?""")
            s = dbgRe.replace(s) { dbgHits++; "" }
            var fwHit = false
            val fwRe = Regex("""(\)try\{)([A-Za-z_$][\w$]*)\(window\)(\}catch)""")
            s = fwRe.replace(s) { m ->
                fwHit = true
                m.groupValues[1] + "void 0" + m.groupValues[3]
            }
            val out = s.toByteArray(Charsets.UTF_8)
            Log.i("PBS_GUARD", "guard patched: allow=$allow hostFlag=true debugger=$dbgHits foreignWatch=$fwHit bytes=$origLen->" + out.size)
            out
        } catch (e: Throwable) {
            Log.i("PBS_GUARD", "guard patch failed: " + e.message)
            bytes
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
            if (ch == '"' || ch == '\'' || ch == '`') { quote = ch; i++; continue }
            if (ch == '(' || ch == '[' || ch == '{') depth++
            else if (ch == ')' || ch == ']' || ch == '}') depth--
            else if (depth == 0 && (ch == ',' || ch == ';')) return i
            i++
        }
        return s.length
    }

    private fun fetchAndVerifyGuard(url: String, name: String, patchScript: Boolean): WebResourceResponse? {
        var lastErr: Throwable? = null
        for (attempt in 0 until 2) {
            try {
                val c = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131 Safari/537.36")
                    setRequestProperty("Accept", "*/*")
                    useCaches = false
                }
                try {
                    if (c.responseCode !in 200..299) throw IllegalStateException("HTTP " + c.responseCode)
                    val bytes = c.inputStream.use { it.readBytes() }
                    val sha = GuardPolicyClient.sha256Hex(bytes)
                    if (!sha.equals(GuardPolicyClient.activeSha, ignoreCase = true)) {
                        Log.i("PBS_GUARD", "guard intercept sha mismatch: " + name + " " + sha)
                        ui.post { blockGuardUpdate(name + " sha=" + sha.take(12), sha) }
                        return blockedJsResponse()
                    }
                    val body = if (patchScript) patchGuardBody(bytes) else bytes
                    val headers = mapOf(
                        "Content-Type" to "text/javascript; charset=utf-8",
                        "Cache-Control" to "no-store",
                        "Access-Control-Allow-Origin" to "*"
                    )
                    return WebResourceResponse("text/javascript", "utf-8", 200, "OK", headers, ByteArrayInputStream(body))
                } finally {
                    try { c.disconnect() } catch (_: Throwable) {}
                }
            } catch (e: Throwable) { lastErr = e }
        }
        Log.i("PBS_GUARD", "guard intercept fetch failed: " + lastErr?.message)
        return null
    }

    private fun decryptWebview(enc: ByteArray): ByteArray {
        // PBWV4 | iv(12) | ciphertext+tag - AES-256-GCM with server-issued asset key
        // wrapped by AndroidKeyStore (AssetKeyStore). No static key/IV in DEX.
        if (enc.size < 5 + 12 + 16) throw IllegalStateException("bad asset")
        if (String(enc, 0, 5, Charsets.US_ASCII) != "PBWV4") throw IllegalStateException("bad magic")
        val iv = enc.copyOfRange(5, 17)
        val header = enc.copyOfRange(0, 17)
        val payload = enc.copyOfRange(17, enc.size)
        val key = AssetKeyStore.load(this) ?: throw IllegalStateException("no asset key")
        if (key.size != 32) throw IllegalStateException("bad key")
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        c.updateAAD(header)
        return c.doFinal(payload)
    }

    private fun refreshGuardBadge() {
        val show = getSharedPreferences("pbs", MODE_PRIVATE).getBoolean("showGuard", true)
        guardBadge?.visibility = if (show && !guardBlocked) View.VISIBLE else View.GONE
    }

    private fun updateGuardStatus(name: String) {
        if (guardBlocked) return
        val short = name.removePrefix("pb-guard-").removeSuffix(".js")
        ui.post {
            guardBadge?.text = "Guard OK: $short"
            guardBadge?.setTextColor(Color.rgb(120, 240, 150))
            refreshGuardBadge()
        }
    }

    private fun onGuardPolicyChanged() {
        if (guardBlocked) return
        val wv = webView ?: return
        try {
            guardBadge?.text = "Guard: updating..."
            overlay?.update("")
            sendCfg()
            wv.loadUrl("https://shootingpoint.xyz/")
        } catch (_: Throwable) {}
    }

    private fun blockGuardUpdate(actual: String, guardSha: String = "") {
        if (guardBlocked) return
        guardBlocked = true
        Log.i("PBS_GUARD", "guard changed: " + actual)
        val gf = actual.substringBefore(" ").substringAfterLast('/')
        val gs = guardSha.ifEmpty { if (actual.contains("sha=")) actual.substringAfter("sha=").take(64) else "" }
        val sk = sessionKey
        Thread {
            try { License.reportGuard(applicationContext, sk, gf, gs, BuildConfig.VERSION_NAME) } catch (_: Throwable) {}
        }.start()
        ui.post {
            try { webView?.stopLoading() } catch (_: Throwable) {}
            try { webView?.loadUrl("about:blank") } catch (_: Throwable) {}
            try { overlay?.update(""); overlay?.visibility = View.GONE } catch (_: Throwable) {}
            try { webView?.visibility = View.GONE } catch (_: Throwable) {}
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
        cfg.put("guardFile", GuardPolicyClient.activeFile)
        val excl = JSONArray()
        val ex = prefs.getStringSet("aimExclude", emptySet()) ?: emptySet()
        for (s in ex) excl.put(s.toInt())
        cfg.put("aimExclude", excl)
        val rp = reply
        if (rp != null) {
            try {
                val m = JSONObject().put("type", "cfg")
                for (k in cfg.keys()) m.put(k, cfg.get(k))
                val s = m.toString()
                ui.post { try { reply?.postMessage(s) } catch (_: Throwable) {} }
            } catch (_: Throwable) {}
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        val u = intent.data ?: return
        if (u.host == "shootingpoint.xyz") { webView?.loadUrl(u.toString()); if (overlay == null) gate() }
    }

    override fun onDestroy() {
        ui.removeCallbacks(securityWatch)
        ui.removeCallbacks(policyWatch)
        sessionKey = ""
        webView?.destroy(); webView = null; reply = null
        super.onDestroy()
    }
}

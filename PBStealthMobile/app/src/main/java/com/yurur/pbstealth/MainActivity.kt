package com.yurur.pbstealth

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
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
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/* GeckoView (Firefox) port mirroring PB Mobile: game loads in the engine, a WebExtension
   (pb_ext) injects page.js into the page's MAIN world, relays ESP frames to Kotlin over
   runtime.sendMessage, and receives aim/cfg back. No CDP, no game-file edits. */
class MainActivity : Activity() {
    private var runtime: GeckoRuntime? = null
    private var session: GeckoSession? = null
    private var gview: GeckoView? = null
    private var overlay: EspOverlay? = null
    private var bridge: Bridge? = null
    private var panelScroll: android.widget.ScrollView? = null
    private var dX = 0f; private var dY = 0f
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // hide the status bar via the window flag only. systemUiVisibility immersive (hiding the nav bar)
        // corrupts GeckoView's WebGL compositor on the BlueStacks emulator (red/black glitch bars).
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        gate()
    }

    private fun goImmersive() { /* intentionally empty: FLAG_FULLSCREEN above is enough and emulator-safe */ }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus) }

    /* set gfx.webrender.software via the package-private setDefaultPrefs (GeckoView 140 has no public prefs API) */
    private fun forceSoftwareRender(rt: GeckoRuntime) {
        try {
            val gbClass = Class.forName("org.mozilla.gecko.util.GeckoBundle")
            val gb = gbClass.getDeclaredConstructor().newInstance()
            val put = gbClass.getMethod("putBoolean", String::class.java, Boolean::class.javaPrimitiveType)
            put.invoke(gb, "gfx.webrender.software", true)
            put.invoke(gb, "gfx.webrender.software.dmabuf-fallback", true)
            val m = GeckoRuntime::class.java.getDeclaredMethod("setDefaultPrefs", gbClass)
            m.isAccessible = true
            m.invoke(rt, gb)
            Log.i("PBS", "software WebRender enabled (emulator)")
        } catch (e: Throwable) { Log.e("PBS", "forceSoftwareRender: ${e.message}") }
    }

    // keybind capture + hold state (physical keyboard/mouse)
    @Volatile private var capturing = false
    @Volatile private var physKeyHeld = false
    override fun onKeyDown(code: Int, event: android.view.KeyEvent): Boolean {
        if (capturing) {
            getSharedPreferences("pbs", MODE_PRIVATE).edit().putInt("aimKeyCode", code).apply()
            capturing = false; bindBtn?.text = "ปุ่ม: " + android.view.KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_"); sendCfg()
            return true
        }
        if (code == getSharedPreferences("pbs", MODE_PRIVATE).getInt("aimKeyCode", -1)) { physKeyHeld = true; sendCfg(); return true }
        return super.onKeyDown(code, event)
    }
    override fun onKeyUp(code: Int, event: android.view.KeyEvent): Boolean {
        if (code == getSharedPreferences("pbs", MODE_PRIVATE).getInt("aimKeyCode", -1)) { physKeyHeld = false; sendCfg(); return true }
        return super.onKeyUp(code, event)
    }
    private var bindBtn: TextView? = null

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
        "aimBone" to "กระดูก (โหมด bone)|Bone (bone mode)", "aimHold" to "กดค้างเพื่อล็อก|Hold to lock",
        "holdKey" to "ปุ่ม hold=key|Hold key", "fov" to "FOV (px)|FOV (px)",
        "speed" to "ความเร็วล็อก (สูง=ไว)|Speed (higher=faster)", "gain" to "Gain (px→look)|Gain (px→look)",
        "showFov" to "แสดงวง FOV|Show FOV circle", "noWall" to "ไม่ล็อกทะลุกำแพง|No wall-lock",
        "excl" to "ยกเว้นกระดูก (auto)|Exclude bones (auto)", "license" to "License|License",
        "language" to "ภาษา|Language", "unlimited" to "ไม่หมดอายุ|no expiry", "notlic" to "ยังไม่ activate|not activated",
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
        box.addView(brand); box.addView(status); box.addView(key); box.addView(go)
        setContentView(box)
        go.setOnClickListener {
            val k = key.text.toString().trim()
            if (k.isEmpty()) { status.text = "กรุณาใส่คีย์"; return@setOnClickListener }
            go.isEnabled = false; status.text = "กำลังตรวจสอบ..."
            Thread {
                val r = License.activate(this, k)
                ui.post {
                    go.isEnabled = true
                    if (r.ok) { getSharedPreferences("pbs", MODE_PRIVATE).edit().putString("expires", r.expires).putString("plan", r.plan).apply(); buildGame() }
                    else status.text = r.message
                }
            }.start()
        }
    }

    private fun buildGame() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val settings = GeckoRuntimeSettings.Builder()
            .javaScriptEnabled(true).consoleOutput(false).remoteDebuggingEnabled(false)
            .build()
        val rt = GeckoRuntime.create(this, settings)
        runtime = rt
        // NOTE: forcing gfx.webrender.software via reflection after create crashes the GPU process on
        // BlueStacks (wrong timing — no public pre-init prefs API in GeckoView 140). Left disabled;
        // emulator WebGL flakiness is a BlueStacks limitation, real phones (arm) render fine.
        // if (android.os.Build.SUPPORTED_ABIS.firstOrNull()?.startsWith("x86") == true) forceSoftwareRender(rt)
        val ses = GeckoSession(); ses.open(rt); session = ses
        gview = GeckoView(this).apply { setSession(ses); setBackgroundColor(Color.BLACK) }
        overlay = EspOverlay(this)
        root.addView(gview, FrameLayout.LayoutParams(-1, -1))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        buildPanel(root)
        setContentView(root)

        val br = Bridge(onFrame = { overlay?.update(it) }, onDiag = { overlay?.update("page: ${it.take(40)}") })
        bridge = br
        overlay?.update("GeckoView: loading…")
        // PB Mobile's exact wiring: ensureBuiltIn(loc,id) then register the delegate with
        // origin "pb_bridge" on BOTH the extension and the session controller, then load.
        rt.webExtensionController.ensureBuiltIn("resource://android/assets/pb_ext/", "pb@yurur.local")
            .accept(
                { we ->
                    if (we != null) {
                        we.setMessageDelegate(br, "pb_bridge")
                        ses.webExtensionController.setMessageDelegate(we, br, "pb_bridge")
                        Log.i("PBS", "pb_ext ready id=${we.id}")
                    } else Log.e("PBS", "ensureBuiltIn null")
                    ses.loadUri("https://shootingpoint.xyz/")
                },
                { err -> Log.e("PBS", "ensureBuiltIn failed: ${err?.message}"); ses.loadUri("https://shootingpoint.xyz/") }
            )
        Toast.makeText(this, "GeckoView + pb_ext bridge", Toast.LENGTH_SHORT).show()
    }

    private fun buildPanel(root: FrameLayout) {
        val prefs = getSharedPreferences("pbs", MODE_PRIVATE)
        lang = prefs.getString("lang", "th") ?: "th"
        val density = resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }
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
        fun slider(parent: LinearLayout, label: String, max: Int, min: Int, cur: Int, onChange: (Int) -> Unit, onDone: () -> Unit = {}) {
            parent.addView(TextView(this).apply { text = label; textSize = 13f; setTextColor(Color.argb(220, 200, 210, 230)); setPadding(0, dp(6), 0, 0) })
            parent.addView(android.widget.SeekBar(this).apply {
                this.max = max; progress = cur
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: android.widget.SeekBar?, v: Int, u: Boolean) { onChange(v.coerceAtLeast(min)) }
                    override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(sb: android.widget.SeekBar?) { onDone() }
                })
            })
        }
        fun chips(parent: LinearLayout, label: String, items: List<String>, cur: String, onPick: (String) -> Unit) {
            if (label.isNotEmpty()) parent.addView(TextView(this).apply { text = label; textSize = 13f; setTextColor(Color.argb(220, 200, 210, 230)); setPadding(0, dp(6), 0, 0) })
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (nm in items) {
                val c = TextView(this).apply {
                    text = nm; textSize = 13f; setPadding(dp(12), dp(6), dp(12), dp(6)); setTextColor(Color.WHITE)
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
        chips(aim, tr("aimMode"), listOf("auto", "bone"), prefs.getString("aimMode", "auto")!!) { prefs.edit().putString("aimMode", it).apply(); sendCfg() }
        val curBone = bones.firstOrNull { boneIdx[it].toString() == prefs.getString("aimBone", "0") } ?: "Head"
        chips(aim, tr("aimBone"), bones, curBone) { prefs.edit().putString("aimBone", boneIdx[it].toString()).apply(); sendCfg() }
        chips(aim, tr("aimHold"), listOf("always", "fire", "key"), prefs.getString("aimHold", "always")!!) { prefs.edit().putString("aimHold", it).apply(); sendCfg() }
        val savedKey = prefs.getInt("aimKeyCode", -1)
        bindBtn = TextView(this).apply {
            text = tr("holdKey") + ": " + (if (savedKey < 0) "(tap → press)" else android.view.KeyEvent.keyCodeToString(savedKey).removePrefix("KEYCODE_"))
            textSize = 13f; setTextColor(Color.WHITE); setPadding(dp(12), dp(8), dp(12), dp(8))
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.rgb(45, 50, 64)); cornerRadius = dp(8).toFloat() }
            setOnClickListener { capturing = true; text = "press a key…"; postDelayed({ if (capturing) { capturing = false; text = tr("holdKey") + ": (tap → press)" } }, 4000) }
        }
        aim.addView(bindBtn, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(4) })
        slider(aim, tr("fov"), 500, 40, prefs.getInt("aimFovPx", 240), { prefs.edit().putInt("aimFovPx", it).apply() }, { sendCfg() })
        slider(aim, tr("speed"), 20, 1, prefs.getInt("aimSmooth", 8), { prefs.edit().putInt("aimSmooth", it).apply() }, { sendCfg() })
        slider(aim, tr("gain"), 500, 5, (prefs.getFloat("aimStrength", 1.0f) * 100).toInt(), { prefs.edit().putFloat("aimStrength", it / 100f).apply() }, { sendCfg() })
        check(aim, "showFov", tr("showFov"), false)
        check(aim, "aimVisibleOnly", tr("noWall"), true, { sendCfg() })
        val excl = (prefs.getStringSet("aimExclude", emptySet()) ?: emptySet()).toMutableSet()
        aim.addView(TextView(this).apply { text = tr("excl"); textSize = 13f; setTextColor(Color.argb(220, 200, 210, 230)); setPadding(0, dp(6), 0, 0) })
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
        exRow.addView(exInner); aim.addView(exRow, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(4) })
        }
        render()
    }

    private fun togglePanel() {
        val s = panelScroll ?: return
        s.visibility = if (s.visibility == View.VISIBLE) View.GONE else View.VISIBLE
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
            .setPositiveButton("ตกลง") { _, _ ->
                val c = Color.rgb(chans[0], chans[1], chans[2])
                getSharedPreferences("pbs", MODE_PRIVATE).edit().putInt(key, c).apply(); sw.setBackgroundColor(c)
            }
            .setNegativeButton("ปิด", null).show()
    }

    private fun sendCfg() {
        val prefs = getSharedPreferences("pbs", MODE_PRIVATE)
        val cfg = JSONObject()
        for (k in listOf("espOn", "box", "skeleton", "name", "hp", "aimOn")) cfg.put(k, prefs.getBoolean(k, k != "aimOn"))
        cfg.put("aimFovPx", prefs.getInt("aimFovPx", 240))
        cfg.put("aimSmooth", prefs.getInt("aimSmooth", 8))
        cfg.put("aimStrength", prefs.getFloat("aimStrength", 1.0f).toDouble())
        cfg.put("aimMode", prefs.getString("aimMode", "auto"))
        cfg.put("aimBone", prefs.getString("aimBone", "0"))
        cfg.put("aimHold", prefs.getString("aimHold", "always"))
        cfg.put("aimVisibleOnly", prefs.getBoolean("aimVisibleOnly", true))
        cfg.put("aimKey", prefs.getString("aimKey", ""))
        cfg.put("aimHeld", physKeyHeld)
        val excl = JSONArray()
        val ex = prefs.getStringSet("aimExclude", emptySet()) ?: emptySet()
        for (s in ex) excl.put(s.toInt())
        cfg.put("aimExclude", excl)
        bridge?.sendCfg(cfg)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        val u = intent.data ?: return
        if (u.host == "shootingpoint.xyz") { session?.loadUri(u.toString()); if (overlay == null) gate() }
    }

    override fun onDestroy() {
        session?.close(); runtime?.shutdown(); session = null; runtime = null; gview = null
        super.onDestroy()
    }
}

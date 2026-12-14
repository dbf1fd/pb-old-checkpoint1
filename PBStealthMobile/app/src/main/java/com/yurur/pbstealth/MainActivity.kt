package com.yurur.pbstealth

import android.app.Activity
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
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        gate()
    }

    private fun gate() {
        if (BuildConfig.DEBUG && getSharedPreferences("pbs", MODE_PRIVATE).getString("key", null) == null) {
            buildGame(); return
        }
        val prefs = getSharedPreferences("pbs", MODE_PRIVATE)
        val saved = prefs.getString("key", null)
        if (saved != null) {
            Thread {
                val r = License.activate(this, saved)
                ui.post {
                    if (r.ok) buildGame() else { prefs.edit().remove("key").apply(); showKeyScreen() }
                }
            }.start()
            return
        }
        showKeyScreen()
    }

    private fun showKeyScreen() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(24, 28, 38)); setPadding(64, 96, 64, 64)
        }
        val brand = TextView(this).apply { text = "PBStealth Mobile"; textSize = 22f; setTextColor(Color.rgb(140, 200, 255)) }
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
                    if (r.ok) { getSharedPreferences("pbs", MODE_PRIVATE).edit().putString("key", k).apply(); buildGame() }
                    else status.text = r.message
                }
            }.start()
        }
    }

    private fun buildGame() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val settings = GeckoRuntimeSettings.Builder()
            .javaScriptEnabled(true).consoleOutput(false).remoteDebuggingEnabled(false).useMaxScreenDepth(true)
            .build()
        val rt = GeckoRuntime.create(this, settings)
        runtime = rt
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
        val density = resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }
        val gear = TextView(this).apply {
            text = "⚙"; textSize = 26f; setTextColor(Color.argb(230, 140, 200, 255))
            setPadding(dp(14), dp(10), dp(14), dp(10)); elevation = 12f
        }
        val gp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
        gp.gravity = android.view.Gravity.TOP or android.view.Gravity.END; gp.topMargin = dp(8); gp.rightMargin = dp(8)
        root.addView(gear, gp)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(6), dp(6), dp(6)) }
        val scroll = android.widget.ScrollView(this).apply {
            addView(col); visibility = View.GONE; elevation = 12f; isVerticalScrollBarEnabled = false
        }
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

        // ---- ESP card ----
        val esp = card("ESP")
        for ((k, l) in listOf("espOn" to "เปิด ESP", "box" to "กล่อง", "skeleton" to "โครงกระดูก", "name" to "ชื่อ", "hp" to "หลอด HP")) {
            check(esp, k, l, true, { sendCfg() })
        }

        // ---- Appearance card ----
        val look = card("Appearance")
        slider(look, "ขนาดตัวอักษร", 40, 14, prefs.getInt("textSize", 24), { prefs.edit().putInt("textSize", it).apply() })
        val palette = intArrayOf(Color.rgb(255,70,70), Color.rgb(80,220,90), Color.rgb(120,160,255), Color.rgb(255,210,60), Color.rgb(0,220,220), Color.rgb(230,80,230), Color.rgb(255,255,255))
        look.addView(TextView(this).apply { text = "สี (แตะเพื่อเปลี่ยน)"; textSize = 13f; setTextColor(Color.argb(220, 200, 210, 230)); setPadding(0, dp(6), 0, 0) })
        val crow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((key, label) in listOf("colorEnemy" to "ศัตรู", "colorAlly" to "เพื่อน", "colorSkel" to "โครง")) {
            val sw = TextView(this).apply {
                text = label; textSize = 13f; setTextColor(Color.BLACK); setPadding(dp(14), dp(8), dp(14), dp(8))
                setBackgroundColor(prefs.getInt(key, palette[0]))
                setOnClickListener {
                    val cur = prefs.getInt(key, palette[0])
                    val next = palette[((palette.indexOf(cur).let { if (it < 0) 0 else it }) + 1) % palette.size]
                    prefs.edit().putInt(key, next).apply(); setBackgroundColor(next)
                }
            }
            val lp = LinearLayout.LayoutParams(-2, -2); lp.rightMargin = dp(8); crow.addView(sw, lp)
        }
        look.addView(crow)

        // ---- Aim card ----
        val bones = listOf("Head", "Neck", "Chest", "Pelvis", "L_Hand", "R_Hand", "L_Foot", "R_Foot")
        val boneIdx = mapOf("Head" to 0, "Neck" to 3, "Chest" to 4, "Pelvis" to 2, "L_Hand" to 7, "R_Hand" to 10, "L_Foot" to 13, "R_Foot" to 16)
        val aim = card("Aim")
        check(aim, "aimOn", "เปิด Aim", false, { sendCfg() })
        chips(aim, "โหมดล็อก", listOf("auto", "bone"), prefs.getString("aimMode", "auto")!!) { prefs.edit().putString("aimMode", it).apply(); sendCfg() }
        val curBone = bones.firstOrNull { boneIdx[it].toString() == prefs.getString("aimBone", "0") } ?: "Head"
        chips(aim, "กระดูก (โหมด bone)", bones, curBone) { prefs.edit().putString("aimBone", boneIdx[it].toString()).apply(); sendCfg() }
        chips(aim, "กดค้างเพื่อล็อก", listOf("always", "fire", "key"), prefs.getString("aimHold", "always")!!) { prefs.edit().putString("aimHold", it).apply(); sendCfg() }
        val keyIn = EditText(this).apply { hint = "คีย์ (hold=key) เช่น f"; setTextColor(Color.WHITE); textSize = 14f; setText(prefs.getString("aimKey", "")) }
        keyIn.setOnFocusChangeListener { _, f -> if (!f) { prefs.edit().putString("aimKey", keyIn.text.toString().lowercase()).apply(); sendCfg() } }
        aim.addView(keyIn)
        slider(aim, "FOV (px)", 500, 40, prefs.getInt("aimFovPx", 240), { prefs.edit().putInt("aimFovPx", it).apply() }, { sendCfg() })
        slider(aim, "Smoothing", 100, 1, (prefs.getFloat("aimSmooth", 0.16f) * 100).toInt(), { prefs.edit().putFloat("aimSmooth", it / 100f).apply() }, { sendCfg() })
        slider(aim, "Aim strength", 300, 10, (prefs.getFloat("aimStrength", 1.0f) * 100).toInt(), { prefs.edit().putFloat("aimStrength", it / 100f).apply() }, { sendCfg() })
        check(aim, "showFov", "แสดงวง FOV", false)
        val excl = (prefs.getStringSet("aimExclude", emptySet()) ?: emptySet()).toMutableSet()
        aim.addView(TextView(this).apply { text = "ยกเว้นกระดูก (auto)"; textSize = 13f; setTextColor(Color.argb(220, 200, 210, 230)); setPadding(0, dp(6), 0, 0) })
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

        var open = false
        gear.setOnClickListener { open = !open; scroll.visibility = if (open) View.VISIBLE else View.GONE }
    }

    private fun sendCfg() {
        val prefs = getSharedPreferences("pbs", MODE_PRIVATE)
        val cfg = JSONObject()
        for (k in listOf("espOn", "box", "skeleton", "name", "hp", "aimOn")) cfg.put(k, prefs.getBoolean(k, k != "aimOn"))
        cfg.put("aimFovPx", prefs.getInt("aimFovPx", 240))
        cfg.put("aimSmooth", prefs.getFloat("aimSmooth", 0.16f).toDouble())
        cfg.put("aimStrength", prefs.getFloat("aimStrength", 1.0f).toDouble())
        cfg.put("aimMode", prefs.getString("aimMode", "auto"))
        cfg.put("aimBone", prefs.getString("aimBone", "0"))
        cfg.put("aimHold", prefs.getString("aimHold", "always"))
        cfg.put("aimKey", prefs.getString("aimKey", ""))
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

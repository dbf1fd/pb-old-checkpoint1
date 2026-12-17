package com.yurur.pbstealth

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import java.util.concurrent.Executors

/* Parses a page.js frame string and draws ESP on a full-screen transparent View.
   Parsing runs on a single background thread; onDraw only draws a cached immutable
   snapshot (no split/alloc/prefs reads on the UI thread).
   frame: 0|vp16|camx,camy,camz,team,...|player;player;
   player: id,hexName,px,py,pz,visMask,aff,hp, then 17*(ok,x,y,z). aff 0=ally 1=enemy 2=unknown */
class EspOverlay(context: Context) : View(context), SharedPreferences.OnSharedPreferenceChangeListener {
    companion object {
        const val NB = 17
        private val SKEL = intArrayOf(0, 3, 1, 2, 3, 4, 3, 5, 5, 6, 6, 7, 3, 8, 8, 9, 9, 10, 2, 11, 11, 12, 12, 13, 2, 14, 14, 15, 15, 16)

        private fun hex(s: String): String {
            if (s.length % 2 != 0) return s
            return try { String(ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }, Charsets.UTF_8) }
            catch (e: Exception) { s }
        }

        class Snap(
            val n: Int,
            val names: Array<String?>,
            val hp: IntArray,
            val ally: BooleanArray,
            val bx: FloatArray, val by: FloatArray,   // normalized screen fractions
            val ok: BooleanArray   // n * NB
        )

        /* frame: 0|vp16|pos...,cap,locked...|id,hex,px,py,pz,vis,aff,hp[,ok,bx,by,bz]*17;...
           page.js sends raw bone world coords + the view-projection matrix; the
           projection/culling math runs here on the background parse thread, off the
           WebView main thread. Snap stores 0..1 screen fractions. */
        fun parse(frame: String): Snap? {
            if (frame.isEmpty() || frame.startsWith("ERR") || frame.startsWith("NO") || frame.startsWith("JSERR")) return null
            val seg = frame.split('|')
            if (seg.size < 4) return null
            val vpParts = seg[1].split(',')
            if (vpParts.size != 16) return null
            val vp = FloatArray(16)
            for (i in 0 until 16) vp[i] = vpParts[i].toFloatOrNull() ?: return null
            val rows = seg[3].split(';')
            val names = arrayOfNulls<String>(rows.size)
            val hp = IntArray(rows.size)
            val ally = BooleanArray(rows.size)
            val bx = FloatArray(rows.size * NB); val by = FloatArray(rows.size * NB)
            val ok = BooleanArray(rows.size * NB)
            var n = 0
            for (ps in rows) {
                if (ps.isBlank()) continue
                val f = ps.split(',')
                if (f.size < 8) continue
                names[n] = hex(f[1])
                hp[n] = f[7].toIntOrNull() ?: 100
                ally[n] = f[6] == "0"
                val base = n * NB
                var bi = 8; var b = 0
                var sumX = 0f; var sumY = 0f; var cnt = 0
                while (bi + 3 < f.size && b < NB) {
                    var vis = false
                    if (f[bi] == "1") {
                        val x = f[bi + 1].toFloatOrNull()
                        val y = f[bi + 2].toFloatOrNull()
                        val z = f[bi + 3].toFloatOrNull()
                        if (x != null && y != null && z != null) {
                            val cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]
                            if (cw > 0.05f) {
                                val fx = (vp[0] * x + vp[4] * y + vp[8] * z + vp[12]) / cw * 0.5f + 0.5f
                                val fy = 0.5f - (vp[1] * x + vp[5] * y + vp[9] * z + vp[13]) / cw * 0.5f
                                if (java.lang.Float.isFinite(fx) && java.lang.Float.isFinite(fy) &&
                                    fx > -0.08f && fx < 1.08f && fy > -0.08f && fy < 1.08f) {
                                    bx[base + b] = fx; by[base + b] = fy; vis = true
                                    sumX += fx; sumY += fy; cnt++
                                }
                            }
                        }
                    }
                    ok[base + b] = vis
                    bi += 4; b++
                }
                // drop dropped/stale bone outliers (a point far from the body cluster
                // would stretch the box and draw a long skeleton line across the screen)
                if (cnt >= 2) {
                    val mx = sumX / cnt; val my = sumY / cnt
                    for (bb in 0 until NB) {
                        if (!ok[base + bb]) continue
                        val dx = bx[base + bb] - mx; val dy = by[base + bb] - my
                        if (dx > 0.22f || dx < -0.22f || dy > 0.28f || dy < -0.28f) ok[base + bb] = false
                    }
                }
                n++
            }
            return Snap(n, names, hp, ally, bx, by, ok)
        }
    }

    /* draw toggles, cached from prefs (updated via listener, never read in onDraw) */
    private val prefs = context.getSharedPreferences("pbs", Context.MODE_PRIVATE)
    @Volatile private var pEspOn = true
    @Volatile private var pBox = true
    @Volatile private var pSkel = true
    @Volatile private var pName = true
    @Volatile private var pHp = true
    @Volatile private var pAlly = true
    @Volatile private var pAimOn = false
    @Volatile private var pShowFov = false
    @Volatile private var pTextSize = 24f
    @Volatile private var pFovPx = 240f
    @Volatile private var pCEnemy = Color.rgb(255, 70, 70)
    @Volatile private var pCAlly = Color.rgb(120, 160, 255)
    @Volatile private var pCSkel = Color.rgb(255, 255, 255)
    @Volatile var panelHidden = false   /* panic-hide: draw nothing */
    @Volatile private var frameText = ""

    private fun loadPrefs() {
        pEspOn = prefs.getBoolean("espOn", true)
        pBox = prefs.getBoolean("box", true)
        pSkel = prefs.getBoolean("skeleton", true)
        pName = prefs.getBoolean("name", true)
        pHp = prefs.getBoolean("hp", true)
        pAlly = prefs.getBoolean("showAlly", true)
        pAimOn = prefs.getBoolean("aimOn", false)
        pShowFov = prefs.getBoolean("showFov", false)
        pTextSize = prefs.getInt("textSize", 24).toFloat()
        pFovPx = prefs.getInt("aimFovPx", 240).toFloat()
        pCEnemy = prefs.getInt("colorEnemy", Color.rgb(255, 70, 70))
        pCAlly = prefs.getInt("colorAlly", Color.rgb(120, 160, 255))
        pCSkel = prefs.getInt("colorSkel", Color.rgb(255, 255, 255))
    }

    private val parseExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "pb-overlay-parse").apply { isDaemon = true }
    }
    @Volatile private var pendingText: String? = null
    private val parseBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var snap: Snap? = null

    private val pBoxPaint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f }
    private val pBonePaint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1.4f }
    private val pNamePaint = Paint().apply { textAlign = Paint.Align.CENTER }
    private val pHpBg = Paint().apply { color = Color.argb(160, 0, 0, 0) }
    private val pHpFg = Paint().apply { color = Color.rgb(60, 220, 90) }
    private val pFovPaint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.argb(120, 255, 70, 70) }

    /* reused per-draw scratch (UI thread only) */
    private var sx = FloatArray(NB); private var sy = FloatArray(NB); private val okB = BooleanArray(NB)

    init {
        prefs.registerOnSharedPreferenceChangeListener(this)
        loadPrefs()
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) { loadPrefs() }

    fun update(text: String) {
        frameText = text
        if (text.isEmpty()) {
            pendingText = null
            snap = null
            postInvalidate()
            return
        }
        // Coalesce: keep only the newest frame, never queue a backlog on the parse thread.
        pendingText = text
        if (parseBusy.compareAndSet(false, true)) parseExec.execute { drain() }
    }

    private fun drain() {
        try {
            while (true) {
                val t = pendingText ?: break
                pendingText = null
                snap = if (t.isEmpty()) null else try { parse(t) } catch (_: Exception) { null }
                postInvalidate()
            }
        } finally {
            parseBusy.set(false)
        }
        if (pendingText != null && parseBusy.compareAndSet(false, true)) parseExec.execute { drain() }
    }

    override fun onDraw(c: Canvas) {
        val s = snap ?: return
        if (panelHidden) return
        val w = width.toFloat(); val h = height.toFloat()
        val showBox = pBox; val showSkel = pSkel; val showName = pName; val showHp = pHp
        val showAlly = pAlly; val espOn = pEspOn
        val cEnemy = pCEnemy; val cAlly = pCAlly; val cSkel = pCSkel
        pNamePaint.textSize = pTextSize

        for (i in 0 until s.n) {
            if (!espOn) break
            val ally = s.ally[i]
            if (!showAlly && ally) continue
            val pc = if (ally) cAlly else cEnemy
            val base = i * NB
            var cnt = 0
            var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
            var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
            for (b in 0 until NB) {
                if (!s.ok[base + b]) { okB[b] = false; continue }
                val fx = s.bx[base + b]; val fy = s.by[base + b]
                if (!java.lang.Float.isFinite(fx) || !java.lang.Float.isFinite(fy) ||
                    fx < -0.08f || fx > 1.08f || fy < -0.08f || fy > 1.08f) { okB[b] = false; continue }
                val px = fx * w
                val py = fy * h
                sx[b] = px; sy[b] = py; okB[b] = true; cnt++
                if (px < minX) minX = px; if (px > maxX) maxX = px
                if (py < minY) minY = py; if (py > maxY) maxY = py
            }
            if (cnt == 0) continue
            // reject absurd box sizes (stale/near-camera bone spike)
            if (maxX - minX > w * 0.9f || maxY - minY > h * 0.9f) continue
            val pad = (maxY - minY) * 0.12f
            val left = minX - pad; val top = minY - pad
            val right = maxX + pad; val bot = maxY + pad
            if (showBox) { pBoxPaint.color = pc; c.drawRect(left, top, right, bot, pBoxPaint) }
            if (showSkel) {
                pBonePaint.color = cSkel
                var k = 0
                while (k < SKEL.size) {
                    val a = SKEL[k]; val b = SKEL[k + 1]
                    if (okB[a] && okB[b] &&
                        kotlin.math.abs(sx[a] - sx[b]) <= w * 0.45f &&
                        kotlin.math.abs(sy[a] - sy[b]) <= h * 0.45f)
                        c.drawLine(sx[a], sy[a], sx[b], sy[b], pBonePaint)
                    k += 2
                }
            }
            if (showHp) {
                val bw = 6f; val bx = left - bw - 4f; val bh = bot - top
                c.drawRect(bx, top, bx + bw, bot, pHpBg)
                val frac = (s.hp[i].coerceIn(0, 100)) / 100f
                c.drawRect(bx, bot - bh * frac, bx + bw, bot, pHpFg)
            }
            if (showName) {
                pNamePaint.color = pc
                val nm = s.names[i]
                if (nm != null) c.drawText(nm, (left + right) / 2, top - 10f, pNamePaint)
            }
        }
        if (pAimOn && pShowFov) c.drawCircle(w / 2, h / 2, pFovPx, pFovPaint)
    }

    override fun onDetachedFromWindow() {
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        parseExec.shutdownNow()
        super.onDetachedFromWindow()
    }
}

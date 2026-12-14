package com.yurur.pbstealth

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/* Parses a reader.js frame string and draws ESP on a full-screen transparent View. */
class EspOverlay(context: Context) : View(context) {
    companion object {
        data class Bone(val x: Float, val y: Float, val z: Float, val ok: Boolean)
        data class Player(
            val id: Int, val name: String, val x: Float, val y: Float, val z: Float,
            val hp: Int, val team: Boolean, val bones: List<Bone>
        )
        var frameText = ""; private set
        private fun hex(s: String): String {
            if (s.length % 2 != 0) return s
            return try { String(ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }, Charsets.UTF_8) }
            catch (e: Exception) { s }
        }
        /* frame: 0|vp16|camx,camy,camz,team,...|player;player;
           player: id,hexName,px,py,pz,visMask,aff,hp, then 17*(ok,x,y,z). aff 0=ally 1=enemy 2=unknown */
        fun parse(frame: String): Pair<FloatArray, List<Player>>? {
            if (frame.isEmpty() || frame.startsWith("ERR") || frame.startsWith("NO") || frame.startsWith("JSERR")) return null
            val seg = frame.split('|')
            if (seg.size < 4) return null
            val vp = seg[1].split(',').mapNotNull { it.toFloatOrNull() }.toFloatArray()
            if (vp.size != 16) return null
            val players = ArrayList<Player>()
            for (ps in seg[3].split(';')) {
                if (ps.isBlank()) continue
                val f = ps.split(',')
                if (f.size < 8) continue
                val bones = ArrayList<Bone>()
                var bi = 8
                while (bi + 3 < f.size) {
                    val ok = f[bi] == "1"
                    bones.add(Bone(f[bi + 1].toFloatOrNull() ?: 0f, f[bi + 2].toFloatOrNull() ?: 0f, f[bi + 3].toFloatOrNull() ?: 0f, ok))
                    bi += 4
                }
                players.add(Player(
                    id = f[0].toIntOrNull() ?: -1, name = hex(f[1]), x = f[2].toFloatOrNull() ?: 0f,
                    y = f[3].toFloatOrNull() ?: 0f, z = f[4].toFloatOrNull() ?: 0f,
                    hp = f[7].toIntOrNull() ?: 100, team = f[6] == "0", bones = bones
                ))
            }
            return vp to players
        }
    }

    /* draw toggles, read straight from the app's prefs each frame */
    private val prefs = context.getSharedPreferences("pbs", Context.MODE_PRIVATE)
    private val on = { k: String -> prefs.getBoolean(k, true) }
    private val color = { k: String, def: Int -> prefs.getInt(k, def) }
    @Volatile var panelHidden = false   /* panic-hide: draw nothing */

    private val pBox = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f }
    private val pBone = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 3f }
    private val pName = Paint().apply { textAlign = Paint.Align.CENTER }
    private val pHpBg = Paint().apply { color = Color.argb(160, 0, 0, 0) }
    private val pHpFg = Paint().apply { color = Color.rgb(60, 220, 90) }
    private val pHud = Paint().apply { color = Color.argb(200, 140, 200, 255); textSize = 26f }
    private val pFov = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.argb(120, 255, 70, 70) }
    private val SKEL = intArrayOf(0, 3, 1, 2, 3, 4, 3, 5, 5, 6, 6, 7, 3, 8, 8, 9, 9, 10, 2, 11, 11, 12, 12, 13, 2, 14, 14, 15, 15, 16)

    fun update(text: String) { frameText = text; postInvalidate() }

    override fun onDraw(c: Canvas) {
        if (panelHidden || frameText.isEmpty()) return   // leaving match clears
        val parsed = parse(frameText) ?: run {
            // debug HUD text disabled for clean screen — uncomment when debugging:
            // if (on("showHud")) c.drawText("PBStealth: ${frameText.take(40)}", 40f, 60f, pHud)
            return
        }
        val (vp, players) = parsed
        val w = width.toFloat(); val h = height.toFloat()
        val showBox = on("box"); val showSkel = on("skeleton"); val showName = on("name")
        val showHp = on("hp")
        val tsize = prefs.getInt("textSize", 24).toFloat()
        val cEnemy = color("colorEnemy", Color.rgb(255, 70, 70))
        val cAlly = color("colorAlly", Color.rgb(120, 160, 255))
        val cSkel = color("colorSkel", Color.rgb(255, 255, 255))
        pName.textSize = tsize
        /* project world -> screen (row-major vp layout written by mul4: col-major source) */
        fun proj(x: Float, y: Float, z: Float): FloatArray? {
            val cx = vp[0] * x + vp[4] * y + vp[8] * z + vp[12]
            val cy = vp[1] * x + vp[5] * y + vp[9] * z + vp[13]
            val cw = vp[3] * x + vp[7] * y + vp[11] * z + vp[15]
            if (cw <= 0.01f) return null
            val sx = (cx / cw * 0.5f + 0.5f) * w
            val sy = (0.5f - cy / cw * 0.5f) * h
            return floatArrayOf(sx, sy)
        }
        val showAlly = on("showAlly")
        for (p in players) {
            if (!on("espOn")) break
            if (!showAlly && p.team) continue
            val pc = if (p.team) cAlly else cEnemy
            pBox.color = pc
            /* box + name derived from the projected bones (the actor .pos is a lagged
               network value and offsets from the live skeleton, so don't use it here) */
            val sc = p.bones.map { if (it.ok) proj(it.x, it.y, it.z) else null }
            val pts = sc.filterNotNull()
            if (pts.isEmpty()) continue
            val bxs = pts.map { it[0] }; val bys = pts.map { it[1] }
            val pad = (bys.max() - bys.min()) * 0.12f
            val left = bxs.min() - pad; val top = bys.min() - pad
            val right = bxs.max() + pad; val bot = bys.max() + pad
            if (showBox) c.drawRect(left, top, right, bot, pBox)
            /* skeleton */
            if (showSkel) {
                pBone.color = cSkel
                for (i in SKEL.indices step 2) {
                    val a = sc.getOrNull(SKEL[i]); val b = sc.getOrNull(SKEL[i + 1])
                    if (a != null && b != null) c.drawLine(a[0], a[1], b[0], b[1], pBone)
                }
            }
            /* hp bar: thin vertical on the left edge, filled bottom->top */
            if (showHp) {
                val bw = 6f; val bx = left - bw - 4f; val bh = bot - top
                c.drawRect(bx, top, bx + bw, bot, pHpBg)
                val frac = (p.hp.coerceIn(0, 100)) / 100f
                c.drawRect(bx, bot - bh * frac, bx + bw, bot, pHpFg)
            }
            if (showName) {
                pName.color = pc
                c.drawText(p.name, (left + right) / 2, top - 10f, pName)
            }
        }
        if (on("aimOn") && on("showFov")) c.drawCircle(w / 2, h / 2, prefs.getInt("aimFovPx", 240).toFloat(), pFov)
        // player-count HUD disabled for clean screen — uncomment when debugging:
        // if (on("showHud")) c.drawText("PBStealth Mobile · ${players.size}", 40f, 60f, pHud)
    }
}

package id.keyglass.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.abs

class KeyboardView(ctx: Context) : View(ctx) {
    companion object {
        fun aspect(theme: Int) = if (theme == 4 || theme == 6) 7.4f / 10.4f else 5.4f / 10.4f
        val THEME_NAMES = arrayOf("Amber", "Es", "Polos", "Gambar", "Maskot", "Mono", "Maskot 3D")
        // bg, tombol, garis, aktif, teks, teks aktif
        private val THEMES = arrayOf(
            intArrayOf(0xFF12151C.toInt(), 0xFF222733.toInt(), 0xFF3A4152.toInt(), 0xFFFFB020.toInt(), 0xFFC9CED8.toInt(), 0xFF1A1200.toInt()),
            intArrayOf(0xFF0B1620.toInt(), 0xFF152433.toInt(), 0xFF2B4560.toInt(), 0xFF4FD8F0.toInt(), 0xFFB5CDE0.toInt(), 0xFF00222A.toInt()),
            intArrayOf(0x00000000, 0x55000000, 0xAAFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt()),
            intArrayOf(0xFF000000.toInt(), 0x66000000, 0xAAFFFFFF.toInt(), 0xFFFFB020.toInt(), 0xFFFFFFFF.toInt(), 0xFF1A1200.toInt()),
            intArrayOf(0xFF10141B.toInt(), 0xCC222733.toInt(), 0xFF3A4152.toInt(), 0xFFFFB020.toInt(), 0xFFC9CED8.toInt(), 0xFF1A1200.toInt()),
            intArrayOf(0xFF000000.toInt(), 0xFF111111.toInt(), 0xFF3A3A3A.toInt(), 0xFFFFFFFF.toInt(), 0xFFBDBDBD.toInt(), 0xFF000000.toInt()),
            intArrayOf(0xFF0B0E14.toInt(), 0xFF2A3040.toInt(), 0xFF4A5268.toInt(), 0xFFFFB020.toInt(), 0xFFD6DAE3.toInt(), 0xFF1A1200.toInt())
        )
        fun blend(a: Int, b: Int, f: Float): Int {
            val g = 1f - f
            return Color.argb(
                (Color.alpha(a) * g + Color.alpha(b) * f).toInt(), (Color.red(a) * g + Color.red(b) * f).toInt(),
                (Color.green(a) * g + Color.green(b) * f).toInt(), (Color.blue(a) * g + Color.blue(b) * f).toInt())
        }
        private class K(val id: String, val label: String, val row: Int, val x: Float, val w: Float)
        private val KEYS: List<K> = run {
            val l = ArrayList<K>()
            fun row(r: Int, vararg items: Pair<String, Float>) {
                var x = 0f
                for ((id, w) in items) { l.add(K(id, id, r, x, w)); x += w }
            }
            row(0, "ESC" to 1.2f, "1" to 1f, "2" to 1f, "3" to 1f, "4" to 1f, "5" to 1f)
            row(1, "TAB" to 1.5f, "Q" to 1f, "W" to 1f, "E" to 1f, "R" to 1f, "T" to 1f)
            row(2, "CAPS" to 1.8f, "A" to 1f, "S" to 1f, "D" to 1f, "F" to 1f, "G" to 1f)
            row(3, "SHIFT" to 2.2f, "Z" to 1f, "X" to 1f, "C" to 1f, "V" to 1f, "B" to 1f)
            row(4, "CTRL" to 1.4f, "ALT" to 1.4f, "SPACE" to 4f)
            l
        }
    }

    var theme = 0
        set(v) { field = v; requestLayout(); invalidate() }

    var skin: android.graphics.Bitmap? = null
        set(v) { field = v; invalidate() }

    private val pressed = LinkedHashSet<String>()
    private var pawLx = Float.NaN; private var pawLy = 0f; private var pawRx = 0f; private var pawRy = 0f
    private val BODY = 0xFF9BE8C8.toInt(); private val SHADE = 0xFF5FBF98.toInt(); private val DARK = 0xFF1E2B27.toInt()

    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws)
        val h = if (MeasureSpec.getMode(hs) == MeasureSpec.EXACTLY) MeasureSpec.getSize(hs) else (w * aspect(theme)).toInt()
        setMeasuredDimension(w, h)
    }
    private var mx = 0f
    private var my = 0f
    private var wheelUntil = 0L
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()

    private fun norm(name: String): String = when (val n = name.removePrefix("KEY_")) {
        "LEFTSHIFT", "RIGHTSHIFT" -> "SHIFT"
        "LEFTCTRL", "RIGHTCTRL" -> "CTRL"
        "LEFTALT", "RIGHTALT" -> "ALT"
        "CAPSLOCK" -> "CAPS"
        else -> n
    }

    fun onKey(name: String, down: Boolean) {
        val id = if (name.startsWith("BTN_")) name else norm(name)
        if (down) pressed.add(id) else pressed.remove(id)
        invalidate()
    }

    fun onRel(dx: Int, dy: Int, wheel: Int) {
        mx = (mx + dx / 12f).coerceIn(-1f, 1f)
        my = (my + dy / 12f).coerceIn(-1f, 1f)
        if (wheel != 0) wheelUntil = System.currentTimeMillis() + 160
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val t = THEMES[theme.coerceIn(0, THEMES.size - 1)]
        val u = width / 10.4f
        val chr = theme == 4 || theme == 6
        val d3 = theme == 6
        val oy = if (chr) height - 5.4f * u else (height - 5.4f * u) / 2f
        val ox = 0.2f * u
        val top = oy + 0.2f * u
        val g = 0.06f * u

        p.style = Paint.Style.FILL; p.color = t[0]
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        c.drawRoundRect(r, 0.45f * u, 0.45f * u, p)

        // posisi tangan (maskot)
        val midXc = ox + 8.85f * u
        val cyc = top + 3.4f * u
        val lk = pressed.lastOrNull { id -> KEYS.any { it.id == id } }
        val kk = KEYS.firstOrNull { it.id == (lk ?: "D") } ?: KEYS[0]
        val ltx = ox + (kk.x + kk.w / 2f) * u
        val lty = top + (kk.row + 0.5f) * u + (if (lk == null) 0.3f * u else 0f)
        val rtx = midXc + mx * 0.5f * u
        val rty = cyc + my * 0.5f * u
        if (pawLx.isNaN()) { pawLx = ltx; pawLy = lty; pawRx = rtx; pawRy = rty }
        pawLx += (ltx - pawLx) * 0.4f; pawLy += (lty - pawLy) * 0.4f
        pawRx += (rtx - pawRx) * 0.4f; pawRy += (rty - pawRy) * 0.4f
        val m3 = android.graphics.Matrix()
        if (d3) {
            val bw = width.toFloat(); val bb = oy + 5.4f * u
            m3.setPolyToPoly(floatArrayOf(0f, oy, bw, oy, bw, bb, 0f, bb), 0, floatArrayOf(0.08f * bw, oy, 0.92f * bw, oy, bw, bb, 0f, bb), 0, 4)
        }
        val pts = floatArrayOf(pawLx, pawLy, pawRx, pawRy)
        if (d3) m3.mapPoints(pts)
        val plx = pts[0]; val ply = pts[1]; val prx = pts[2]; val pry = pts[3]
        if (chr) {
            val hx = ox + 3.7f * u
            val hy = oy - 0.1f * u
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = 0.3f * u; p.color = SHADE
            c.drawLine(hx - 0.8f * u, hy + 0.6f * u, plx, ply, p)
            c.drawLine(hx + 0.8f * u, hy + 0.6f * u, prx, pry, p)
            p.strokeCap = Paint.Cap.BUTT
            p.style = Paint.Style.FILL; p.color = BODY
            c.drawCircle(hx - 0.7f * u, hy - 0.85f * u, 0.3f * u, p)
            c.drawCircle(hx + 0.7f * u, hy - 0.85f * u, 0.3f * u, p)
            r.set(hx - 1.15f * u, hy - 0.95f * u, hx + 1.15f * u, hy + 0.95f * u)
            if (d3) p.shader = android.graphics.RadialGradient(hx - 0.45f * u, hy - 0.55f * u, 1.9f * u,
                intArrayOf(0xFFE6FFF3.toInt(), BODY, SHADE), floatArrayOf(0f, 0.55f, 1f), android.graphics.Shader.TileMode.CLAMP)
            c.drawOval(r, p)
            p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = 0.05f * u; p.color = SHADE
            c.drawOval(r, p)
            val blink = System.currentTimeMillis() % 3500 < 140
            val lx = mx * 0.07f * u; val ly = my * 0.07f * u
            for (s in intArrayOf(-1, 1)) {
                val ex = hx + s * 0.45f * u + lx; val ey = hy - 0.05f * u + ly
                if (blink) { p.style = Paint.Style.STROKE; p.strokeWidth = 0.06f * u; p.color = DARK; c.drawLine(ex - 0.14f * u, ey, ex + 0.14f * u, ey, p) }
                else {
                    p.style = Paint.Style.FILL; p.color = DARK; c.drawCircle(ex, ey, 0.17f * u, p)
                    p.color = Color.WHITE; c.drawCircle(ex + 0.05f * u, ey - 0.05f * u, 0.05f * u, p)
                }
                p.style = Paint.Style.FILL; p.color = 0x88FF9FB0.toInt()
                c.drawCircle(hx + s * 0.82f * u, hy + 0.22f * u, 0.16f * u, p)
            }
            p.color = DARK
            if (pressed.isNotEmpty()) { p.style = Paint.Style.FILL; c.drawCircle(hx, hy + 0.3f * u, 0.1f * u, p) }
            else { p.style = Paint.Style.STROKE; p.strokeWidth = 0.05f * u; r.set(hx - 0.15f * u, hy + 0.12f * u, hx + 0.15f * u, hy + 0.38f * u); c.drawArc(r, 20f, 140f, false, p) }
        }

        val sk = skin
        if (theme == 3 && sk != null) {
            c.save()
            val path = android.graphics.Path()
            r.set(0f, 0f, width.toFloat(), height.toFloat())
            path.addRoundRect(r, 0.45f * u, 0.45f * u, android.graphics.Path.Direction.CW)
            c.clipPath(path)
            val s = maxOf(width.toFloat() / sk.width, height.toFloat() / sk.height)
            val dw = sk.width * s; val dh = sk.height * s
            r.set((width - dw) / 2f, (height - dh) / 2f, (width + dw) / 2f, (height + dh) / 2f)
            c.drawBitmap(sk, null, r, null)
            c.restore()
        }

        p.textAlign = Paint.Align.CENTER
        c.save()
        if (d3) c.concat(m3)
        for (k in KEYS) {
            r.set(ox + k.x * u + g, top + k.row * u + g, ox + (k.x + k.w) * u - g, top + (k.row + 1) * u - g)
            val on = k.id in pressed
            if (d3) {
                val depth = 0.1f * u
                r.offset(0f, depth)
                p.style = Paint.Style.FILL; p.color = if (on) 0xFF8A5500.toInt() else 0xFF06080C.toInt()
                c.drawRoundRect(r, 0.18f * u, 0.18f * u, p)
                r.offset(0f, -depth + (if (on) depth * 0.75f else 0f))
            }
            p.style = Paint.Style.FILL; p.color = if (on) t[3] else t[1]
            if (d3) p.shader = android.graphics.LinearGradient(r.left, r.top, r.left, r.bottom, blend(p.color, Color.WHITE, 0.22f), p.color, android.graphics.Shader.TileMode.CLAMP)
            c.drawRoundRect(r, 0.18f * u, 0.18f * u, p)
            p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = 0.04f * u; p.color = t[2]
            c.drawRoundRect(r, 0.18f * u, 0.18f * u, p)
            p.style = Paint.Style.FILL; p.color = if (on) t[5] else t[4]
            p.textSize = if (k.id.length > 2) 0.27f * u else 0.4f * u
            c.drawText(k.id, r.centerX(), r.centerY() + p.textSize * 0.35f, p)
        }

        // mouse
        val mxl = ox + 7.7f * u
        val mxr = ox + 10f * u
        val myt = top + 0.5f * u
        val myb = top + 4.4f * u
        val midX = (mxl + mxr) / 2f
        val split = myt + 1.6f * u
        r.set(mxl, myt, mxr, myb)
        p.style = Paint.Style.FILL; p.color = t[1]
        c.drawRoundRect(r, 1.1f * u, 1.1f * u, p)
        // tombol kiri/kanan
        fun btn(id: String, l: Float, rr: Float) {
            if (id in pressed) {
                c.save()
                r.set(mxl, myt, mxr, myb)
                val path = android.graphics.Path()
                path.addRoundRect(r, 1.1f * u, 1.1f * u, android.graphics.Path.Direction.CW)
                c.clipPath(path)
                p.style = Paint.Style.FILL; p.color = t[3]
                c.drawRect(l, myt, rr, split, p)
                c.restore()
            }
        }
        btn("BTN_LEFT", mxl, midX)
        btn("BTN_RIGHT", midX, mxr)
        r.set(mxl, myt, mxr, myb)
        p.style = Paint.Style.STROKE; p.strokeWidth = 0.04f * u; p.color = t[2]
        c.drawRoundRect(r, 1.1f * u, 1.1f * u, p)
        c.drawLine(mxl, split, mxr, split, p)
        c.drawLine(midX, myt, midX, split, p)
        // roda
        val wOn = System.currentTimeMillis() < wheelUntil || "BTN_MIDDLE" in pressed
        r.set(midX - 0.17f * u, myt + 0.4f * u, midX + 0.17f * u, myt + 1.2f * u)
        p.style = Paint.Style.FILL; p.color = if (wOn) t[5] else t[0].let { if (it == 0) t[2] else it }
        c.drawRoundRect(r, 0.17f * u, 0.17f * u, p)
        // area gerak + titik
        val cy = myt + 2.9f * u
        p.style = Paint.Style.STROKE; p.strokeWidth = 0.04f * u; p.color = t[2]
        c.drawCircle(midX, cy, 0.7f * u, p)
        p.style = Paint.Style.FILL; p.color = t[3]
        c.drawCircle(midX + mx * 0.5f * u, cy + my * 0.5f * u, 0.17f * u, p)
        c.restore()

        if (chr) {
            val dl = lk != null
            val dr = "BTN_LEFT" in pressed || "BTN_RIGHT" in pressed
            for (i in 0..1) {
                val down = if (i == 0) dl else dr
                val x = if (i == 0) plx else prx; val y = if (i == 0) ply else pry
                p.style = Paint.Style.FILL; p.color = if (down) 0xFFFFD27A.toInt() else BODY
                if (d3) {
                    p.color = 0x55000000; c.drawCircle(x + 0.05f * u, y + 0.14f * u, 0.34f * u, p)
                    p.color = if (down) 0xFFFFD27A.toInt() else BODY
                    p.shader = android.graphics.RadialGradient(x - 0.12f * u, y - 0.14f * u, 0.5f * u, Color.WHITE, p.color, android.graphics.Shader.TileMode.CLAMP)
                }
                c.drawCircle(x, y, (if (down) 0.3f else 0.36f) * u, p)
                p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = 0.04f * u; p.color = SHADE
                c.drawCircle(x, y, (if (down) 0.3f else 0.36f) * u, p)
                p.style = Paint.Style.FILL; p.color = SHADE
                c.drawCircle(x - 0.1f * u, y - 0.04f * u, 0.04f * u, p); c.drawCircle(x + 0.1f * u, y - 0.04f * u, 0.04f * u, p)
            }
            if (abs(ltx - pawLx) + abs(lty - pawLy) + abs(rtx - pawRx) + abs(rty - pawRy) > 1f) postInvalidateOnAnimation()
            else postInvalidateDelayed(120)
        }
        mx *= 0.88f; my *= 0.88f
        if (abs(mx) > 0.02f || abs(my) > 0.02f) postInvalidateOnAnimation() else { mx = 0f; my = 0f }
        if (wOn && "BTN_MIDDLE" !in pressed) postInvalidateDelayed(80)
    }
}

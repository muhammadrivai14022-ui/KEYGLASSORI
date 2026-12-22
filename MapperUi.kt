package id.keyglass.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot

/** Tombol bulat "K" + menu (Editor, Konfigurasi, Tutorial, Kembali) + editor titik. */
class MapperUi(private val ctx: Context, private val type: Int) : InputReader.Listener {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val dens = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * dens).toInt()

    private val BG = 0xFF0C0C0C.toInt(); private val LINE = 0xFF262626.toInt()
    private val CHIP = 0xFF161616.toInt(); private val SUB = 0xFF9A9A9A.toInt(); private val FG = Color.WHITE

    private var bubble: TextView? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var menu: LinearLayout? = null
    private var editor: FrameLayout? = null
    private var ev: EditorView? = null
    private var hint: TextView? = null

    private fun lp(w: Int, h: Int, flags: Int) =
        WindowManager.LayoutParams(w, h, type, flags, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START }

    private fun rounded(c: Int, r: Int, stroke: Boolean = true) = GradientDrawable().apply {
        setColor(c); cornerRadius = dp(r).toFloat(); if (stroke) setStroke(dp(1), LINE)
    }

    private fun btn(text: String, active: Boolean = false, onClick: () -> Unit) = TextView(ctx).apply {
        this.text = text; textSize = 13f; gravity = Gravity.CENTER
        setPadding(dp(10), dp(11), dp(10), dp(11))
        background = if (active) rounded(FG, 10, false) else rounded(CHIP, 10)
        setTextColor(if (active) Color.BLACK else FG)
        typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setOnClickListener { onClick() }
    }

    private fun label(t: String, sp: Float, color: Int, bold: Boolean = false) = TextView(ctx).apply {
        text = t; textSize = sp; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    // ---------- siklus hidup ----------
    fun show() {
        Mapper.ensure(ctx)
        if (Prefs.mapRun) Mapper.start(ctx) else Mapper.stop()
        if (bubble == null) addBubble()
        refreshBubble()
    }

    fun hide() {
        closeEditor(); closeMenu()
        bubble?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        bubble = null
        Mapper.stop()
    }

    // ---------- tombol bulat ----------
    private fun addBubble() {
        val b = TextView(ctx).apply {
            text = "K"; textSize = 16f; gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD
        }
        val p = lp(dp(44), dp(44), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        p.x = dp(Prefs.mapBx); p.y = dp(Prefs.mapBy)
        b.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = p.x; oy = p.y; moved = false }
                    MotionEvent.ACTION_MOVE -> {
                        if (hypot(e.rawX - sx, e.rawY - sy) > dp(8)) moved = true
                        if (moved) { p.x = ox + (e.rawX - sx).toInt(); p.y = oy + (e.rawY - sy).toInt(); wm.updateViewLayout(v, p); closeMenu() }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) { Prefs.mapBx = (p.x / dens).toInt(); Prefs.mapBy = (p.y / dens).toInt() }
                        else if (menu == null) openMenu("main") else closeMenu()
                    }
                }
                return true
            }
        })
        bubble = b; bubbleLp = p
        wm.addView(b, p)
    }

    private fun refreshBubble() {
        val b = bubble ?: return
        val on = Mapper.active
        b.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (on) FG else Color.BLACK); setStroke(dp(2), FG)
        }
        b.setTextColor(if (on) Color.BLACK else FG)
        b.alpha = 0.85f
    }

    // ---------- menu ----------
    private fun closeMenu() { menu?.let { try { wm.removeView(it) } catch (_: Throwable) {} }; menu = null }

    private fun openMenu(page: String) {
        closeMenu()
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(14))
            background = rounded(BG, 14)
        }
        fun add(v: View, top: Int = 8) = card.addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
        when (page) {
            "main" -> {
                card.addView(label("PEMETA", 11f, SUB, true).apply { letterSpacing = 0.2f })
                add(label(if (Mapper.active) "Aktif · ${Mapper.items.size} titik" else "Mati", 13f, FG), 4)
                add(btn("Editor") { openEditor() }, 12)
                add(btn("Konfigurasi") { openMenu("cfg") })
                add(btn("Tutorial") { openMenu("tut") })
                add(btn("Kembali") { closeMenu() })
            }
            "cfg" -> {
                card.addView(label("KONFIGURASI", 11f, SUB, true).apply { letterSpacing = 0.2f })
                val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                r.addView(btn("Nyala", Prefs.mapRun) { Prefs.mapRun = true; Mapper.start(ctx); refreshBubble(); openMenu("cfg") },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
                r.addView(btn("Mati", !Prefs.mapRun) { Prefs.mapRun = false; Mapper.stop(); refreshBubble(); openMenu("cfg") },
                    LinearLayout.LayoutParams(0, -2, 1f))
                add(r, 12)
                val tv = label("Radius joystick  ${Prefs.mapR}%", 12f, SUB)
                add(tv, 14)
                val sb = SeekBar(ctx).apply {
                    max = 24; progress = Prefs.mapR - 6
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) { tv.text = "Radius joystick  ${p + 6}%" }
                        override fun onStartTrackingTouch(s: SeekBar) {}
                        override fun onStopTrackingTouch(s: SeekBar) { Prefs.mapR = s.progress + 6 }
                    })
                }
                add(sb, 2)
                add(btn("Hapus semua titik") { Mapper.items.clear(); Mapper.save(); openMenu("cfg") }, 12)
                add(btn("Kembali") { openMenu("main") })
            }
            else -> {
                card.addView(label("TUTORIAL", 11f, SUB, true).apply { letterSpacing = 0.2f })
                add(label(
                    "1. Buka game dan masuk ke layar permainan.\n" +
                    "2. Ketuk K, pilih Editor.\n" +
                    "3. Tekan \"+ Tap\", ketuk layar tepat di tombol game, lalu tekan tombol keyboard yang diinginkan.\n" +
                    "4. Tekan \"Joystick\", seret lingkarannya ke joystick game. Jalan dengan W A S D.\n" +
                    "5. Tekan Selesai. Tombol keyboard kini menyentuh layar di titik itu.\n\n" +
                    "Butuh Shizuku aktif. Atur titik saat game sudah terbuka, supaya posisinya tepat.",
                    12f, FG), 10)
                add(btn("Kembali") { openMenu("main") }, 12)
            }
        }
        val bp = bubbleLp
        val sw = Mapper.screen(ctx).first
        val p = lp(dp(240), -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        var x = (bp?.x ?: 0) + dp(52)
        if (x + dp(240) > sw) x = (bp?.x ?: 0) - dp(248)
        p.x = x.coerceAtLeast(0); p.y = bp?.y ?: dp(100)
        menu = card
        wm.addView(card, p)
    }

    // ---------- editor ----------
    private fun openEditor() {
        closeMenu()
        Mapper.pause(true)
        val root = FrameLayout(ctx)
        val v = EditorView()
        ev = v
        root.addView(v, FrameLayout.LayoutParams(-1, -1))

        val bar = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), 0) }
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_HORIZONTAL }
        fun b(t: String, f: () -> Unit) = btn(t) { f() }.also {
            row.addView(it, LinearLayout.LayoutParams(dp(96), -2).apply { marginStart = dp(4); marginEnd = dp(4) })
        }
        b("+ Tap") { v.tool = 1; say("Ketuk layar di posisi tombol game.") }
        b("Joystick") { v.addStick() }
        b("Hapus") { v.deleteSel() }
        b("Selesai") { closeEditor() }
        bar.addView(row)
        val h = label("", 12f, FG).apply {
            gravity = Gravity.CENTER; setPadding(dp(12), dp(6), dp(12), dp(6)); background = rounded(0xCC000000.toInt(), 10)
        }
        hint = h
        bar.addView(h, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8); gravity = Gravity.CENTER_HORIZONTAL })
        root.addView(bar, FrameLayout.LayoutParams(-1, -2))
        say("Ketuk titik untuk memilih, seret untuk memindah. + Tap untuk menambah.")

        val p = lp(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        if (Build.VERSION.SDK_INT >= 28) p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        editor = root
        InputReader.add(this)
        wm.addView(root, p)
    }

    private fun closeEditor() {
        val e = editor ?: return
        InputReader.remove(this)
        try { wm.removeView(e) } catch (_: Throwable) {}
        editor = null; ev = null; hint = null
        Mapper.save()
        Mapper.pause(false)
        refreshBubble()
    }

    private fun say(t: String) { hint?.text = t }

    override fun onKey(name: String, down: Boolean) {
        val v = ev ?: return
        val s = v.sel ?: return
        if (!down || s.stick || !name.startsWith("KEY_")) return
        s.key = name
        say("Titik ini: ${short(name)}. Seret untuk memindah.")
        v.invalidate()
    }
    override fun onRel(dx: Int, dy: Int, wheel: Int) {}

    private fun short(k: String) = when (val n = k.removePrefix("KEY_")) {
        "" -> "?"
        "LEFTSHIFT", "RIGHTSHIFT" -> "SHIFT"
        "LEFTCTRL", "RIGHTCTRL" -> "CTRL"
        "LEFTALT", "RIGHTALT" -> "ALT"
        "CAPSLOCK" -> "CAPS"
        "SPACE" -> "SPC"
        else -> n
    }

    private inner class EditorView : View(ctx) {
        var tool = 0
        var sel: Mapper.Item? = null
        private var drag = false
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val loc = IntArray(2)

        private fun scr() = Mapper.screen(ctx)

        fun addStick() {
            var s = Mapper.items.firstOrNull { it.stick }
            if (s == null) { s = Mapper.Item(true, "WASD", 0.18f, 0.70f); Mapper.items.add(s) }
            sel = s; tool = 0
            say("Joystick (W A S D). Seret lingkaran ke joystick game.")
            invalidate()
        }

        fun deleteSel() {
            val s = sel ?: return
            Mapper.items.remove(s); sel = null; invalidate()
            say("Titik dihapus.")
        }

        override fun onDraw(c: Canvas) {
            c.drawColor(0x66000000)
            getLocationOnScreen(loc)
            val (sw, sh) = scr()
            p.textAlign = Paint.Align.CENTER
            for (m in Mapper.items) {
                val cx = m.x * sw - loc[0]; val cy = m.y * sh - loc[1]
                val isSel = m === sel
                if (m.stick) {
                    val r = Prefs.mapR / 100f * sh
                    p.style = Paint.Style.FILL; p.color = 0x22FFFFFF; c.drawCircle(cx, cy, r, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = dp(if (isSel) 3 else 2).toFloat(); p.color = FG; c.drawCircle(cx, cy, r, p)
                    p.style = Paint.Style.FILL; p.color = FG; p.textSize = dp(14).toFloat(); p.typeface = Typeface.DEFAULT_BOLD
                    c.drawText("W A S D", cx, cy + dp(5), p)
                } else {
                    val r = dp(26).toFloat()
                    p.style = Paint.Style.FILL; p.color = 0xE6000000.toInt(); c.drawCircle(cx, cy, r, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = dp(if (isSel) 3 else 2).toFloat(); p.color = FG; c.drawCircle(cx, cy, r, p)
                    p.style = Paint.Style.FILL; p.color = FG; p.textSize = dp(if (short(m.key).length > 3) 11 else 15).toFloat()
                    p.typeface = Typeface.DEFAULT_BOLD
                    c.drawText(short(m.key), cx, cy + dp(5), p)
                }
            }
        }

        private fun hit(m: Mapper.Item, x: Float, y: Float): Boolean {
            val (sw, sh) = scr()
            val cx = m.x * sw - loc[0]; val cy = m.y * sh - loc[1]
            val r = if (m.stick) Prefs.mapR / 100f * sh else dp(30).toFloat()
            return hypot(x - cx, y - cy) <= r
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            getLocationOnScreen(loc)
            val (sw, sh) = scr()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val h = Mapper.items.lastOrNull { hit(it, e.x, e.y) }
                    if (h != null) {
                        sel = h; drag = true; tool = 0
                        say(if (h.stick) "Joystick (W A S D). Seret untuk memindah." else "Titik ${short(h.key)}. Tekan tombol keyboard untuk mengganti.")
                    } else if (tool == 1 && Mapper.items.size < 25) {
                        val m = Mapper.Item(false, "", (e.x + loc[0]) / sw, (e.y + loc[1]) / sh)
                        Mapper.items.add(m); sel = m; drag = true; tool = 0
                        say("Sekarang tekan tombol keyboard untuk titik ini.")
                    } else sel = null
                    invalidate()
                }
                MotionEvent.ACTION_MOVE -> if (drag) sel?.let {
                    it.x = ((e.x + loc[0]) / sw).coerceIn(0f, 1f); it.y = ((e.y + loc[1]) / sh).coerceIn(0f, 1f); invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drag = false
            }
            return true
        }
    }
}

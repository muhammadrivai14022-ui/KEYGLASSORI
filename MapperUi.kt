package id.keyglass.overlay

import android.content.Context
import android.content.Intent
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
class MapperUi(private val ctx: Context, private val type: Int,
               private val refresh: () -> Unit, private val stopAll: () -> Unit) : InputReader.Listener {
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
                        else if (menu == null) openMenu() else closeMenu()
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
        val on = Mapper.active && !Mapper.typing
        b.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (on) FG else Color.BLACK); setStroke(dp(2), FG)
        }
        b.setTextColor(if (on) Color.BLACK else FG)
        b.alpha = 0.85f
    }

    // ---------- menu (bar atas) ----------
    private var panel: View? = null
    private var tab = 0

    private fun closePanel() { panel?.let { try { wm.removeView(it) } catch (_: Throwable) {} }; panel = null }
    private fun closeMenu() { closePanel(); menu?.let { try { wm.removeView(it) } catch (_: Throwable) {} }; menu = null }

    private fun barItem(t: String, active: Boolean = false, f: () -> Unit) = TextView(ctx).apply {
        text = t; textSize = 12f; gravity = Gravity.CENTER
        setPadding(dp(12), dp(10), dp(12), dp(10))
        setTextColor(if (active) Color.BLACK else FG)
        if (active) { background = rounded(FG, 10, false); typeface = Typeface.DEFAULT_BOLD }
        setOnClickListener { f() }
    }

    private fun tile(t: String, active: Boolean = false, locked: Boolean = false, f: () -> Unit) = TextView(ctx).apply {
        text = if (locked) "$t\nsegera" else t; textSize = 12.5f; gravity = Gravity.CENTER
        setPadding(dp(8), dp(8), dp(8), dp(8))
        background = if (active) rounded(FG, 12, false) else rounded(CHIP, 12)
        setTextColor(if (active) Color.BLACK else if (locked) SUB else FG)
        if (active) typeface = Typeface.DEFAULT_BOLD
        if (!locked) setOnClickListener { f() }
    }

    private fun openMenu() {
        closeMenu()
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply { setColor(0xF2050505.toInt()); setStroke(dp(1), LINE) }
        }
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val ht = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        ht.addView(label("KEYGLASS", 10f, SUB, true).apply { letterSpacing = 0.25f })
        ht.addView(label(if (Mapper.typing) "Mode mengetik" else if (Mapper.active) "Pemeta aktif · ${Mapper.items.size} titik" else "Pemeta mati", 13f, FG, true))
        head.addView(ht, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(btn("Tutup") { closeMenu() }.apply { setPadding(dp(12), dp(8), dp(12), dp(8)); textSize = 12f })
        col.addView(head)

        val grid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val tiles = listOf(
            tile("Edit keymap") { openEditor() },
            tile("Profil keymap") { openProfiles() },
            tile("Pengaturan pemeta") { openSettings() },
            tile("Mengetik", Mapper.typing) { Mapper.setTyping(!Mapper.typing); refreshBubble(); openMenu() },
            tile("Koordinat sentuhan", Prefs.ptrLoc) {
                Prefs.ptrLoc = !Prefs.ptrLoc; Injector.sh("settings put system pointer_location ${if (Prefs.ptrLoc) 1 else 0}"); openMenu() },
            tile("Tampilkan sentuhan", Prefs.showTouch) {
                Prefs.showTouch = !Prefs.showTouch; Injector.sh("settings put system show_touches ${if (Prefs.showTouch) 1 else 0}"); openMenu() },
            tile(if (Prefs.shown) "Sembunyikan overlay" else "Tampilkan overlay", !Prefs.shown) { Prefs.shown = !Prefs.shown; refresh(); openMenu() },
            tile("Tutorial") { openTutorial() },
            tile("Macro", locked = true) {},
            tile("Kembali ke aplikasi") {
                closeMenu()
                ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
            tile("Matikan semua") { stopAll() }
        )
        tiles.chunked(2).forEach { pair ->
            val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { i, t ->
                r.addView(t, LinearLayout.LayoutParams(0, dp(78), 1f).apply { if (i == 0) marginEnd = dp(8) })
            }
            if (pair.size == 1) r.addView(View(ctx), LinearLayout.LayoutParams(0, dp(78), 1f))
            grid.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        col.addView(android.widget.ScrollView(ctx).apply { isVerticalScrollBarEnabled = false; addView(grid) },
            LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(6) })

        val p = lp(dp(290), -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        p.gravity = Gravity.TOP or Gravity.END
        menu = col
        wm.addView(col, p)
    }

    private fun card(title: String): LinearLayout {
        val c = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14)); background = rounded(BG, 14)
        }
        c.addView(label(title, 11f, SUB, true).apply { letterSpacing = 0.2f })
        return c
    }

    private fun LinearLayout.put(v: View, top: Int = 8) = addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })

    private fun showPanel(c: View, widthDp: Int) {
        closePanel()
        val p = lp(dp(widthDp), -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        p.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; p.y = dp(66)
        panel = c
        wm.addView(c, p)
    }

    private fun openSettings() {
        val c = card("PENGATURAN")
        val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        r.addView(btn("Pemetaan nyala", Prefs.mapRun) { Prefs.mapRun = true; Mapper.start(ctx); refreshBubble(); openSettings() },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        r.addView(btn("Mati", !Prefs.mapRun) { Prefs.mapRun = false; Mapper.stop(); refreshBubble(); openSettings() },
            LinearLayout.LayoutParams(0, -2, 1f))
        c.put(r, 12)
        val tv = label("Radius joystick  ${Prefs.mapR}%", 12f, SUB)
        c.put(tv, 14)
        c.put(SeekBar(ctx).apply {
            max = 24; progress = Prefs.mapR - 6
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) { tv.text = "Radius joystick  ${p + 6}%" }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { Prefs.mapR = s.progress + 6 }
            })
        }, 2)
        c.put(btn("Tutup") { closePanel() }, 12)
        showPanel(c, 320)
    }

    private fun openTutorial() {
        val c = card("TUTORIAL")
        c.put(label(
            "1. Masuk ke layar permainan, ketuk K lalu Editor.\n" +
            "2. \"+ Tap\": ketuk layar di tombol game, lalu tekan tombol keyboard.\n" +
            "3. \"Joystick\": seret lingkaran ke joystick game (jalan dengan W A S D).\n" +
            "4. Simpan. Tombol keyboard kini menyentuh layar di titik itu.\n" +
            "5. Konfigurasi: pakai template atau simpan profil sendiri.\n" +
            "6. Ketik: matikan pemetaan sementara agar bisa mengetik (chat).\n\n" +
            "Butuh Shizuku aktif. Atur titik saat game sudah terbuka.", 12f, FG), 10)
        c.put(btn("Tutup") { closePanel() }, 12)
        showPanel(c, 340)
    }

    private fun clip() = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager

    private fun profRow(name: String, sub: String, acts: List<Pair<String, () -> Unit>>): LinearLayout {
        val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        col.addView(label(name, 14f, FG, true)); col.addView(label(sub, 11f, SUB))
        r.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        for ((t, f) in acts) r.addView(btn(t) { f() }.apply { setPadding(dp(12), dp(8), dp(12), dp(8)); textSize = 12f },
            LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        return r
    }

    private fun openProfiles() {
        val c = card("KONFIGURASI")
        val msg = label("", 12f, SUB)
        val tabs = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.addView(btn("Template", tab == 0) { tab = 0; openProfiles() }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        tabs.addView(btn("Saya", tab == 1) { tab = 1; openProfiles() }, LinearLayout.LayoutParams(0, -2, 1f))
        c.put(tabs, 12)
        val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        if (tab == 0) {
            for ((n, j) in Mapper.templates) list.put(profRow(n, "${Mapper.count(j)} komponen · perkiraan posisi",
                listOf("Pakai" to { Mapper.applyJson(j); msg.text = "Template \"$n\" dipakai. Atur posisi di Editor." })), 10)
        } else {
            val ps = Mapper.profiles()
            if (ps.isEmpty()) list.put(label("Belum ada profil. Tekan Buat untuk menyimpan titik saat ini.", 12f, SUB), 10)
            ps.forEachIndexed { i, (n, j) ->
                list.put(profRow(n, "${Mapper.count(j)} komponen", listOf(
                    "Pakai" to { Mapper.applyJson(j); msg.text = "Profil \"$n\" dipakai." },
                    "Salin" to { clip().setPrimaryClip(android.content.ClipData.newPlainText("keyglass", j)); msg.text = "Disalin ke clipboard." },
                    "Hapus" to { Mapper.delProfile(i); openProfiles() })), 10)
            }
        }
        c.addView(android.widget.ScrollView(ctx).apply { addView(list) }, LinearLayout.LayoutParams(-1, dp(190)))
        c.put(msg, 8)
        val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        r.addView(btn("Buat") { Mapper.addProfile(); tab = 1; openProfiles() }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        r.addView(btn("Impor") {
            val t = try { clip().primaryClip?.getItemAt(0)?.text?.toString() ?: "" } catch (_: Throwable) { "" }
            if (t.isNotEmpty() && Mapper.count(t) > 0 && Mapper.applyJson(t)) { Mapper.addProfile("Impor ${Mapper.profiles().size + 1}", t); tab = 1; openProfiles() }
            else msg.text = "Impor gagal: salin dulu teks profil ke clipboard."
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        r.addView(btn("Tutup") { closePanel() }, LinearLayout.LayoutParams(0, -2, 1f))
        c.put(r, 8)
        showPanel(c, 420)
    }

    // ---------- editor ----------
    private fun openEditor() {
        closeMenu()
        Mapper.pause(true)
        val snap = Mapper.toJson(Mapper.items)
        val root = FrameLayout(ctx)
        val v = EditorView()
        ev = v
        root.addView(v, FrameLayout.LayoutParams(-1, -1))

        val bar = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), 0) }
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_HORIZONTAL }
        fun b(t: String, f: () -> Unit) = btn(t) { f() }.also {
            row.addView(it, LinearLayout.LayoutParams(dp(84), -2).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        fun picker() {
            val pk = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14)); background = rounded(BG, 16)
            }
            pk.addView(label("TAMBAH KOMPONEN", 10f, SUB, true).apply { letterSpacing = 0.2f })
            fun rowT(a: View, b2: View) {
                val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                r.addView(a, LinearLayout.LayoutParams(dp(120), dp(80)).apply { marginEnd = dp(8) })
                r.addView(b2, LinearLayout.LayoutParams(dp(120), dp(80)))
                pk.addView(r, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
            }
            val self = pk
            rowT(tile("Tombol (tap)") { root.removeView(self); v.tool = 1; say("Ketuk layar di posisi tombol game.") },
                 tile("Joystick") { root.removeView(self); v.addStick() })
            rowT(tile("FPS Look", locked = true) {}, tile("Macro", locked = true) {})
            root.addView(pk, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        }
        b("+ Tambah") { picker() }
        b("Hapus") { v.deleteSel() }
        b("Reset") { Mapper.items.clear(); v.sel = null; v.invalidate(); say("Semua titik dihapus.") }
        b("Batal") { Mapper.applyJson(snap); closeEditor(save = false) }
        b("Simpan") { closeEditor() }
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

    private fun closeEditor(save: Boolean = true) {
        val e = editor ?: return
        InputReader.remove(this)
        try { wm.removeView(e) } catch (_: Throwable) {}
        editor = null; ev = null; hint = null
        if (save) Mapper.save()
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

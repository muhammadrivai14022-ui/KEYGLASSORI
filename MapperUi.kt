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
    private var cursorWin: View? = null

    /** Kursor virtual: jendela tak tersentuh, hanya menggambar panah saat mode kursor. */
    private inner class CursorView : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = android.graphics.Path()
        private val loc = IntArray(2)
        override fun onDraw(c: Canvas) {
            if (!Mapper.cursorMode) return
            getLocationOnScreen(loc)
            val x = Mapper.cx - loc[0]; val y = Mapper.cy - loc[1]
            val s = dens
            path.reset()
            path.moveTo(x, y); path.lineTo(x, y + 20 * s); path.lineTo(x + 5 * s, y + 15 * s)
            path.lineTo(x + 9 * s, y + 24 * s); path.lineTo(x + 12 * s, y + 22.5f * s)
            path.lineTo(x + 8 * s, y + 14 * s); path.lineTo(x + 15 * s, y + 14 * s); path.close()
            p.style = Paint.Style.FILL; p.color = Color.WHITE; c.drawPath(path, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f * s; p.color = Color.BLACK; c.drawPath(path, p)
        }
    }

    private fun syncCursorWin() {
        val want = Mapper.active
        if (want && cursorWin == null) {
            val v = CursorView()
            val p = lp(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            if (Build.VERSION.SDK_INT >= 28) p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            cursorWin = v; wm.addView(v, p)
            Mapper.onCursor = { v.invalidate() }
        } else if (!want && cursorWin != null) {
            Mapper.onCursor = null
            cursorWin?.let { try { wm.removeView(it) } catch (_: Throwable) {} }; cursorWin = null
        }
    }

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
        syncCursorWin()
        refreshBubble()
    }

    fun hide() {
        closeEditor(); closeMenu()
        Mapper.stop(); syncCursorWin()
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

    private fun tile(tag: String, t: String, active: Boolean = false, locked: Boolean = false, f: () -> Unit) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setPadding(dp(4), dp(6), dp(4), dp(6))
        background = if (active) rounded(FG, 10, false) else rounded(CHIP, 10)
        addView(label(tag, 15f, if (active) Color.BLACK else if (locked) 0xFF555555.toInt() else FG, true).apply { gravity = Gravity.CENTER })
        addView(label(if (locked) "segera" else t, 10f, if (active) Color.BLACK else SUB).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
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
        ht.addView(label(if (Mapper.typing) "Mode mengetik" else if (Mapper.active) "Aktif · ${Mapper.items.size} titik" else "Pemeta mati", 12f, FG, true))
        head.addView(ht, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(btn("Tutup") { closeMenu() }.apply { setPadding(dp(12), dp(8), dp(12), dp(8)); textSize = 12f })
        col.addView(head)

        val tiles = listOf(
            tile("EDIT", "Edit keymap") { openEditor() },
            tile("PROF", "Profil keymap") { openProfiles() },
            tile("SET", "Pengaturan") { openSettings() },
            tile("KET", "Mengetik", Mapper.typing) { Mapper.setTyping(!Mapper.typing); refreshBubble(); openMenu() },
            tile("XY", "Koordinat", Prefs.ptrLoc) {
                Prefs.ptrLoc = !Prefs.ptrLoc; Injector.sh("settings put system pointer_location ${if (Prefs.ptrLoc) 1 else 0}"); openMenu() },
            tile("TCH", "Sentuhan", Prefs.showTouch) {
                Prefs.showTouch = !Prefs.showTouch; Injector.sh("settings put system show_touches ${if (Prefs.showTouch) 1 else 0}"); openMenu() },
            tile("OVL", if (Prefs.shown) "Overlay tampil" else "Overlay sembunyi", Prefs.shown) { Prefs.shown = !Prefs.shown; refresh(); openMenu() },
            tile("?", "Tutorial") { openTutorial() },
            tile("CUR", "Kursor bebas", Mapper.freeLocked) { Mapper.toggleFree(); openMenu() },
            tile("APP", "Ke aplikasi") {
                closeMenu()
                ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
            tile("OFF", "Matikan") { stopAll() }
        )
        val grid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val cell = dp(82)
        tiles.chunked(3).forEach { tr ->
            val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            tr.forEachIndexed { i, t -> r.addView(t, LinearLayout.LayoutParams(0, cell, 1f).apply { if (i < 2) marginEnd = dp(8) }) }
            repeat(3 - tr.size) { r.addView(View(ctx), LinearLayout.LayoutParams(0, cell, 1f)) }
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
        r.addView(btn("Pemetaan nyala", Prefs.mapRun) { Prefs.mapRun = true; Mapper.start(ctx); syncCursorWin(); refreshBubble(); openSettings() },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        r.addView(btn("Mati", !Prefs.mapRun) { Prefs.mapRun = false; Mapper.stop(); syncCursorWin(); refreshBubble(); openSettings() },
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
        val tv2 = label("Sensitivitas mouse  ${Prefs.mapSens}", 12f, SUB)
        c.put(tv2, 14)
        c.put(SeekBar(ctx).apply {
            max = 19; progress = Prefs.mapSens - 1
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) { tv2.text = "Sensitivitas mouse  ${p + 1}" }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { Prefs.mapSens = s.progress + 1 }
            })
        }, 2)
        c.put(label("Kursor asli diperlambat saat memetakan (hemat gangguan)", 12f, SUB), 14)
        val r3 = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        r3.addView(btn("Ya", Prefs.mapSlow) { Prefs.mapSlow = true; if (Mapper.active) Injector.sh("settings put system pointer_speed -7"); openSettings() },
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        r3.addView(btn("Tidak", !Prefs.mapSlow) { Prefs.mapSlow = false; Injector.sh("settings put system pointer_speed 0"); openSettings() },
            LinearLayout.LayoutParams(0, -2, 1f))
        c.put(r3, 6)
        c.put(btn("Tutup") { closePanel() }, 12)
        showPanel(c, 320)
    }

    private fun openTutorial() {
        val c = card("TUTORIAL")
        c.put(label(
            "1. Masuk ke layar permainan, ketuk K lalu Editor.\n" +
            "2. \"+ Tap\": ketuk layar di tombol game, lalu tekan tombol keyboard.\n" +
            "3. \"Joystick\": seret lingkaran ke joystick game (W A S D). \"FPS Look\": taruh di area kamera game, mouse menggeser kamera.\n" +
            "   Tombol mouse (klik kiri/kanan/tengah) dan scroll juga bisa dipasang: pilih titik, lalu tekan tombol mouse atau scroll.\n" +
            "   Kursor bebas: tahan ALT (atau tombol Kursor di menu) untuk memakai kursor virtual; klik kiri = sentuh di posisi kursor.\n" +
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
    private var propBox: LinearLayout? = null
    private var coordTv: TextView? = null

    private fun openEditor() {
        closeMenu()
        Mapper.pause(true)
        val snap = Mapper.toJson(Mapper.items)
        val root = FrameLayout(ctx)
        val v = EditorView()
        ev = v
        root.addView(v, FrameLayout.LayoutParams(-1, -1))

        val bar = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(12), dp(10), dp(12), 0) }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6)); background = rounded(0xE6050505.toInt(), 14)
        }
        fun b(t: String, f: () -> Unit) {
            row.addView(btn(t) { f() }.apply { textSize = 12f; setPadding(0, dp(11), 0, dp(11)) },
                LinearLayout.LayoutParams(dp(76), -2).apply { marginStart = dp(3); marginEnd = dp(3) })
        }
        fun picker() {
            val pk = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14)); background = rounded(BG, 16)
            }
            pk.addView(label("TAMBAH KOMPONEN", 10f, SUB, true).apply { letterSpacing = 0.2f })
            fun rowT(a: View, b2: View) {
                val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                r.addView(a, LinearLayout.LayoutParams(dp(92), dp(92)).apply { marginEnd = dp(8) })
                r.addView(b2, LinearLayout.LayoutParams(dp(92), dp(92)))
                pk.addView(r, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
            }
            rowT(tile("TAP", "Tombol") { root.removeView(pk); v.tool = 1; say("Ketuk layar di posisi tombol game.") },
                 tile("JOY", "Joystick") { root.removeView(pk); v.addStick() })
            rowT(tile("LOOK", "FPS Look") { root.removeView(pk); v.addLook() },
                 tile("MAC", "Macro", locked = true) {})
            root.addView(pk, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        }
        b("+ Tambah") { picker() }
        b("Reset") { Mapper.items.clear(); v.sel = null; v.invalidate(); refreshProps(); say("Semua titik dihapus.") }
        b("Batal") { Mapper.applyJson(snap); closeEditor(save = false) }
        b("Simpan") { closeEditor() }
        bar.addView(row)
        val h = label("", 11.5f, FG).apply {
            gravity = Gravity.CENTER; setPadding(dp(12), dp(6), dp(12), dp(6)); background = rounded(0xCC000000.toInt(), 10)
        }
        hint = h
        bar.addView(h, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        val pb = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        propBox = pb
        bar.addView(pb, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        root.addView(bar, FrameLayout.LayoutParams(-1, -2))
        say("Ketuk titik untuk memilih, seret untuk memindah. + Tambah untuk komponen baru.")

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
        editor = null; ev = null; hint = null; propBox = null; coordTv = null
        if (save) Mapper.save()
        Mapper.pause(false)
        refreshBubble()
    }

    private fun say(t: String) { hint?.text = t }

    private fun curSize(s: Mapper.Item) = if (s.size > 0f) s.size else if (s.type == Mapper.STICK) Prefs.mapR / 100f else 0.30f

    private fun arrow(t: String, f: () -> Unit) = btn(t) { f() }.apply { setPadding(0, dp(9), 0, dp(9)); textSize = 13f }

    /** Panel properti (nama, hapus, ukuran, geser posisi) untuk titik terpilih. */
    private fun refreshProps() {
        val pb = propBox ?: return
        val v = ev ?: return
        pb.removeAllViews()
        coordTv = null
        val s = v.sel ?: return
        val c = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = rounded(0xEE050505.toInt(), 14)
        }
        val name = when (s.type) { Mapper.STICK -> "Joystick WASD"; Mapper.LOOK -> "FPS Look (mouse)"; else -> "Tombol ${short(s.key)}" }
        val top = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(label(name, 14f, FG, true), LinearLayout.LayoutParams(0, -2, 1f))
        val ct = label("", 11f, SUB); coordTv = ct; top.addView(ct)
        c.addView(top)
        v.updateCoord()

        val body = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val left = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        left.addView(btn("Hapus") { v.deleteSel() }.apply { setPadding(dp(18), dp(9), dp(18), dp(9)); textSize = 12f },
            LinearLayout.LayoutParams(-2, -2))
        if (s.type != Mapper.TAP) {
            val sr = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val sb = SeekBar(ctx).apply { max = 100; progress = (((curSize(s) - 0.06f) / 0.34f) * 100f).toInt().coerceIn(0, 100) }
            fun setP(pv: Int) { sb.progress = pv.coerceIn(0, 100); s.size = 0.06f + sb.progress / 100f * 0.34f; v.invalidate() }
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(x: SeekBar, p: Int, u: Boolean) { if (u) { s.size = 0.06f + p / 100f * 0.34f; v.invalidate() } }
                override fun onStartTrackingTouch(x: SeekBar) {}
                override fun onStopTrackingTouch(x: SeekBar) {}
            })
            sr.addView(arrow("−") { setP(sb.progress - 5) }, LinearLayout.LayoutParams(dp(44), -2))
            sr.addView(sb, LinearLayout.LayoutParams(dp(130), -2))
            sr.addView(arrow("+") { setP(sb.progress + 5) }, LinearLayout.LayoutParams(dp(44), -2))
            left.addView(sr, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        } else {
            left.addView(label("Tekan tombol keyboard / klik mouse / scroll untuk mengganti.", 11f, SUB),
                LinearLayout.LayoutParams(dp(200), -2).apply { topMargin = dp(8) })
        }
        body.addView(left, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(18) })

        // tombol geser posisi (1 px per ketukan)
        val pad = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        fun cellRow(vararg x: View) {
            val r = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            x.forEach { r.addView(it, LinearLayout.LayoutParams(dp(42), dp(38)).apply { margin(2) }) }
            pad.addView(r)
        }
        cellRow(View(ctx), arrow("▲") { v.nudge(0, -1) }, View(ctx))
        cellRow(arrow("◀") { v.nudge(-1, 0) }, View(ctx), arrow("▶") { v.nudge(1, 0) })
        cellRow(View(ctx), arrow("▼") { v.nudge(0, 1) }, View(ctx))
        body.addView(pad)
        c.addView(body, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(10) })
        pb.addView(c)
    }

    private fun LinearLayout.LayoutParams.margin(d: Int) { setMargins(dp(d), dp(d), dp(d), dp(d)) }

    private val MOUSE = setOf("BTN_LEFT", "BTN_RIGHT", "BTN_MIDDLE", "BTN_SIDE", "BTN_EXTRA")

    override fun onKey(name: String, down: Boolean) {
        val v = ev ?: return
        val s = v.sel ?: return
        if (!down || s.type != Mapper.TAP || !(name.startsWith("KEY_") || name in MOUSE)) return
        s.key = name
        say("Titik ini: ${short(name)}. Seret untuk memindah.")
        refreshProps(); v.invalidate()
    }

    override fun onRel(dx: Int, dy: Int, wheel: Int) {
        val v = ev ?: return
        val s = v.sel ?: return
        if (wheel == 0 || s.type != Mapper.TAP) return
        s.key = if (wheel > 0) "WHEEL_UP" else "WHEEL_DOWN"
        say("Titik ini: ${short(s.key)}.")
        refreshProps(); v.invalidate()
    }

    private fun short(k: String) = when (val n = k.removePrefix("KEY_")) {
        "" -> "?"
        "LEFTSHIFT", "RIGHTSHIFT" -> "SHIFT"
        "LEFTCTRL", "RIGHTCTRL" -> "CTRL"
        "LEFTALT", "RIGHTALT" -> "ALT"
        "CAPSLOCK" -> "CAPS"
        "SPACE" -> "SPC"
        "BTN_LEFT" -> "M1"
        "BTN_RIGHT" -> "M2"
        "BTN_MIDDLE" -> "M3"
        "BTN_SIDE" -> "M4"
        "BTN_EXTRA" -> "M5"
        "WHEEL_UP" -> "SCR+"
        "WHEEL_DOWN" -> "SCR-"
        else -> n
    }

    private inner class EditorView : View(ctx) {
        var tool = 0
        var sel: Mapper.Item? = null
        private var drag = false
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val loc = IntArray(2)
        private val dash = android.graphics.DashPathEffect(floatArrayOf(dp(8).toFloat(), dp(6).toFloat()), 0f)

        private fun scr() = Mapper.screen(ctx)

        private fun place(t: Int, x: Float, y: Float) {
            var s = Mapper.items.firstOrNull { it.type == t }
            if (s == null) { s = Mapper.Item(t, if (t == Mapper.STICK) "WASD" else "MOUSE", x, y); Mapper.items.add(s) }
            sel = s; tool = 0
            say(if (t == Mapper.STICK) "Joystick (W A S D). Seret ke joystick game." else "FPS Look: taruh di area kamera game. Mouse menggeser kamera.")
            refreshProps(); invalidate()
        }
        fun addStick() = place(Mapper.STICK, 0.18f, 0.70f)
        fun addLook() = place(Mapper.LOOK, 0.70f, 0.40f)

        fun deleteSel() {
            val s = sel ?: return
            Mapper.items.remove(s); sel = null; invalidate(); refreshProps()
            say("Titik dihapus.")
        }

        fun nudge(dx: Int, dy: Int) {
            val s = sel ?: return
            val (sw, sh) = scr()
            s.x = (s.x + dx / sw.toFloat()).coerceIn(0f, 1f); s.y = (s.y + dy / sh.toFloat()).coerceIn(0f, 1f)
            updateCoord(); invalidate()
        }

        fun updateCoord() {
            val s = sel ?: return
            val (sw, sh) = scr()
            coordTv?.text = "${(s.x * sw).toInt()}, ${(s.y * sh).toInt()}"
        }

        override fun onDraw(c: Canvas) {
            c.drawColor(0x66000000)
            getLocationOnScreen(loc)
            val (sw, sh) = scr()
            p.textAlign = Paint.Align.CENTER
            for (m in Mapper.items) {
                val cx = m.x * sw - loc[0]; val cy = m.y * sh - loc[1]
                val isSel = m === sel
                if (isSel) {   // garis bantu
                    p.style = Paint.Style.STROKE; p.strokeWidth = dp(1).toFloat(); p.color = 0x88FFFFFF.toInt(); p.pathEffect = dash
                    c.drawLine(cx, 0f, cx, height.toFloat(), p); c.drawLine(0f, cy, width.toFloat(), cy, p)
                    p.pathEffect = null
                }
                if (m.type != Mapper.TAP) {
                    val r = Mapper.radius(m, sh.toFloat())
                    p.style = Paint.Style.FILL; p.color = 0x22FFFFFF; c.drawCircle(cx, cy, r, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = dp(if (isSel) 3 else 2).toFloat(); p.color = FG
                    if (m.look) p.pathEffect = dash
                    c.drawCircle(cx, cy, r, p); p.pathEffect = null
                    p.style = Paint.Style.FILL; p.color = FG; p.textSize = dp(13).toFloat(); p.typeface = Typeface.DEFAULT_BOLD
                    c.drawText(if (m.look) "FPS LOOK" else "W A S D", cx, cy + dp(5), p)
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
            val r = if (m.type != Mapper.TAP) Mapper.radius(m, sh.toFloat()) else dp(30).toFloat()
            return hypot(x - cx, y - cy) <= r
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            getLocationOnScreen(loc)
            val (sw, sh) = scr()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val h = Mapper.items.lastOrNull { it.type == Mapper.TAP && hit(it, e.x, e.y) }
                        ?: (if (tool != 1) Mapper.items.lastOrNull { it.type != Mapper.TAP && hit(it, e.x, e.y) } else null)
                    if (h != null) {
                        sel = h; drag = true; tool = 0
                        say(when (h.type) {
                            Mapper.STICK -> "Joystick (W A S D). Seret untuk memindah."
                            Mapper.LOOK -> "FPS Look. Seret untuk memindah."
                            else -> "Titik ${short(h.key)}. Tekan tombol keyboard / klik mouse / scroll untuk mengganti."
                        })
                    } else if (tool == 1 && Mapper.items.size < 25) {
                        val m = Mapper.Item(Mapper.TAP, "", (e.x + loc[0]) / sw, (e.y + loc[1]) / sh)
                        Mapper.items.add(m); sel = m; drag = true; tool = 0
                        say("Sekarang tekan tombol keyboard, klik mouse, atau scroll untuk titik ini.")
                    } else sel = null
                    refreshProps(); invalidate()
                }
                MotionEvent.ACTION_MOVE -> if (drag) sel?.let {
                    it.x = ((e.x + loc[0]) / sw).coerceIn(0f, 1f); it.y = ((e.y + loc[1]) / sh).coerceIn(0f, 1f)
                    updateCoord(); invalidate()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> drag = false
            }
            return true
        }
    }
}

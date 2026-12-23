package id.keyglass.overlay

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku

class MainActivity : Activity(), InputReader.Listener {
    // Ganti nama di bawah ini dengan namamu
    private val CREDIT = "CREATE BY NAMAMU"
    private val BG = 0xFF000000.toInt()
    private val CARD = 0xFF0C0C0C.toInt()
    private val LINE = 0xFF262626.toInt()
    private val CHIP = 0xFF161616.toInt()
    private val FG = 0xFFFFFFFF.toInt()
    private val SUB = 0xFF8C8C8C.toInt()

    private val h = Handler(Looper.getMainLooper())
    private lateinit var root: LinearLayout
    private lateinit var frame: FrameLayout
    private lateinit var preview: KeyboardView
    private lateinit var dot: View
    private lateinit var tvStatus: TextView
    private lateinit var tvDetail: TextView
    private lateinit var tvOverlay: TextView
    private lateinit var bOn: TextView
    private lateinit var bOff: TextView
    private val packBtns = ArrayList<TextView>()
    private lateinit var packBox: LinearLayout
    private lateinit var bSndOn: TextView
    private lateinit var bSndOff: TextView
    private lateinit var bModeA: TextView
    private lateinit var bModeN: TextView
    private lateinit var bShow: TextView
    private lateinit var bHide: TextView
    private lateinit var bLock: TextView
    private lateinit var bUnlock: TextView
    private lateinit var tvMap: TextView
    private lateinit var gamesBox: LinearLayout
    private lateinit var cur: LinearLayout
    private lateinit var pages: Array<LinearLayout>
    private lateinit var sv: ScrollView
    private lateinit var tvChips: TextView
    private val navBtns = ArrayList<TextView>()
    private lateinit var bMapOn: TextView
    private lateinit var bMapOff: TextView
    private val themeBtns = ArrayList<TextView>()
    private val enterViews = ArrayList<View>()
    private var wantRead = false
    private var splashDone = false

    private val pulse by lazy {
        ObjectAnimator.ofFloat(dot, "alpha", 1f, 0.15f).apply {
            duration = 800; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(c: Int, r: Int, stroke: Boolean = true) = GradientDrawable().apply {
        setColor(c); cornerRadius = dp(r).toFloat()
        if (stroke) setStroke(dp(1), LINE)
    }

    private fun label(t: String, sp: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = sp; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun caps(t: String) = label(t.uppercase(), 11f, SUB, true).apply { letterSpacing = 0.2f }

    private fun card(title: String): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            background = rounded(CARD, 16)
        }
        cur.addView(c, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        c.addView(caps(title))
        enterViews.add(c)
        return c
    }

    private fun btn(text: String, onClick: () -> Unit) = TextView(this).apply {
        this.text = text; textSize = 14f; gravity = Gravity.CENTER
        setPadding(dp(8), dp(13), dp(8), dp(13))
        setOnClickListener { onClick() }
        setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
            }
            false
        }
        style(this, false)
    }

    private fun style(b: TextView, active: Boolean) {
        b.background = if (active) rounded(FG, 12, false) else rounded(CHIP, 12)
        b.setTextColor(if (active) Color.BLACK else FG)
        b.typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun rowOf(parent: LinearLayout, vararg v: View): LinearLayout {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        v.forEachIndexed { i, x ->
            r.addView(x, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (i < v.size - 1) marginEnd = dp(8) })
        }
        parent.addView(r, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        return r
    }

    private fun slider(parent: LinearLayout, name: String, min: Int, max: Int, cur: Int, onSet: (Int) -> Unit) {
        val tv = label("$name  $cur", 13f, SUB)
        val sb = SeekBar(this).apply {
            this.max = max - min; progress = cur - min
            progressTintList = ColorStateList.valueOf(FG)
            thumbTintList = ColorStateList.valueOf(FG)
            progressBackgroundTintList = ColorStateList.valueOf(LINE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) { tv.text = "$name  ${p + min}" }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { onSet(s.progress + min) }
            })
        }
        parent.addView(tv, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(14) })
        parent.addView(sb)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Prefs.init(this); ClickSound.init(applicationContext)
        window.statusBarColor = BG; window.navigationBarColor = BG
        sv = ScrollView(this).apply { setBackgroundColor(BG); isVerticalScrollBarEnabled = false }
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(48), dp(18), dp(32)) }
        sv.addView(root)

        // header
        val title = label("KeyGlass", 34f, FG).apply { typeface = Typeface.create("sans-serif-light", Typeface.NORMAL); letterSpacing = 0.04f }
        root.addView(title)
        root.addView(label("Input overlay untuk keyboard dan mouse", 13f, SUB))
        enterViews.add(title)
        pages = Array(3) { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
        pages.forEach { root.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }

        // --- Input
        cur = pages[2]
        val c1 = card("Sumber input")
        val srow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        dot = View(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(FG) }; alpha = 0.3f }
        srow.addView(dot, LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(10) })
        tvStatus = label("-", 18f, FG, true)
        srow.addView(tvStatus)
        c1.addView(srow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        tvDetail = label("-", 13f, SUB).also { c1.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(4) }) }
        rowOf(c1,
            btn("Mulai baca") { startRead() }.also { style(it, true) },
            btn("Berhenti") { wantRead = false; InputReader.stop() })

        // --- Preview
        cur = pages[1]
        val c2 = card("Pratinjau")
        preview = KeyboardView(this).apply { skin = Prefs.loadSkin(this@MainActivity); theme = Prefs.theme }
        c2.addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        val chips = ArrayList<View>()
        KeyboardView.THEME_NAMES.forEachIndexed { i, n ->
            val t = btn(n) { switchTheme(i) }
            themeBtns.add(t); chips.add(t)
        }
        chips.chunked(3).forEach { rowOf(c2, *it.toTypedArray()) }
        rowOf(c2, btn("Pilih gambar skin") { pickSkin() })
        c2.addView(label("Tekan tombol atau gerakkan mouse untuk mencoba.", 12f, SUB),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })

        // --- Suara
        val cs = card("Suara keyboard")
        cs.addView(label("Bunyi ketikan saat keyboard fisik ditekan.", 13f, SUB), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        bSndOn = btn("Nyala") { Prefs.soundOn = true; ClickSound.test(); refresh() }
        bSndOff = btn("Mati") { Prefs.soundOn = false; refresh() }
        rowOf(cs, bSndOn, bSndOff)
        cs.addView(label("Pilih suara", 12f, SUB), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(14) })
        packBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cs.addView(packBox)
        buildPacks()
        rowOf(cs, btn("Tambah suara sendiri") { pickSound() }, btn("Hapus suara ini") { removeSound() })
        cs.addView(label("Pilih file audio pendek (kurang dari 1 detik, maks 600 KB): wav, mp3, atau ogg.", 12f, SUB),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        slider(cs, "Volume", 0, 100, Prefs.soundVol) { Prefs.soundVol = it; ClickSound.test() }
        rowOf(cs, btn("Tes suara") { ClickSound.test() })

        // --- Overlay
        val c3 = card("Overlay layar")
        tvOverlay = label("-", 13f, SUB).also { c3.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) }) }
        bModeA = btn("Mode tembus game") { setMode(1) }
        bModeN = btn("Mode biasa") { setMode(0) }
        rowOf(c3, bModeA, bModeN)
        bOn = btn("Nyalakan") { overlayOn() }
        bOff = btn("Matikan") { Prefs.on = false; stopOverlays(); refresh() }
        rowOf(c3, bOn, bOff)
        bShow = btn("Tampil") { Prefs.shown = true; applyOverlay(); refresh() }
        bHide = btn("Sembunyi") { Prefs.shown = false; applyOverlay(); refresh() }
        rowOf(c3, bShow, bHide)
        bLock = btn("Kunci") { Prefs.locked = true; applyOverlay(); refresh() }
        bUnlock = btn("Geser") { Prefs.locked = false; applyOverlay(); refresh() }
        rowOf(c3, bLock, bUnlock)
        rowOf(c3, btn("Izin overlay") { askOverlayPerm() })
        slider(c3, "Ukuran", 0, 100, Prefs.size) { Prefs.size = it; applyOverlay() }
        slider(c3, "Transparansi", 20, 100, Prefs.opacity) { Prefs.opacity = it; applyOverlay() }
        c3.addView(label("Geser: seret overlay untuk memindah. Kunci: sentuhan menembus overlay.", 12f, SUB),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(14) })

        // --- Pemeta
        cur = pages[2]
        val c4 = card("Pemeta tombol")
        tvMap = label("-", 13f, SUB).also { c4.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) }) }
        bMapOn = btn("Nyalakan pemeta") { mapToggle(true) }
        bMapOff = btn("Matikan") { mapToggle(false) }
        rowOf(c4, bMapOn, bMapOff)
        c4.addView(label("Tombol bulat \"K\" muncul di layar. Ketuk K, pilih Editor, lalu taruh titik tombol di atas layar game. Butuh Shizuku aktif.", 12f, SUB),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(14) })

        // --- Permainan saya
        val c6 = card("Pengaturan tambahan")
        c6.addView(label("Jalan pintas Opsi pengembang (butuh Shizuku).", 12f, SUB), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        c6.addView(label("Koordinat sentuhan", 13f, FG, true), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        rowOf(c6, btn("Nyala") { Prefs.ptrLoc = true; Injector.sh("settings put system pointer_location 1") },
            btn("Mati") { Prefs.ptrLoc = false; Injector.sh("settings put system pointer_location 0") })
        c6.addView(label("Tampilkan sentuhan", 13f, FG, true), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        rowOf(c6, btn("Nyala") { Prefs.showTouch = true; Injector.sh("settings put system show_touches 1") },
            btn("Mati") { Prefs.showTouch = false; Injector.sh("settings put system show_touches 0") })

        cur = pages[0]
        val c5 = card("Mulai Game")
        gamesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c5.addView(gamesBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        rowOf(c5, btn("+ Tambah game") { pickGame() })
        tvChips = label("-", 12f, SUB)
        c5.addView(tvChips, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        c5.addView(label("Luncurkan game dari sini: overlay dan pemeta ikut menyala otomatis.", 12f, SUB),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(14) })
        buildGames()

        refreshChips()

        frame = FrameLayout(this)
        val shell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        shell.addView(sv, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        shell.addView(buildNav(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        frame.addView(shell, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        showTab(0)
        setContentView(frame)

        if (b == null) {
            Toast.makeText(this, CREDIT, Toast.LENGTH_LONG).show()
            enterViews.forEach { it.alpha = 0f }
            frame.addView(buildSplash(), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        } else {
            splashDone = true
        }
    }

    // ---------- animasi ----------
    private fun buildSplash(): View {
        val s = FrameLayout(this).apply { setBackgroundColor(BG); isClickable = true }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        s.addView(col, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))

        val demo = KeyboardView(this).apply { theme = 5; alpha = 0f; scaleX = 0.9f; scaleY = 0.9f }
        val dw = dp(230)
        col.addView(demo, LinearLayout.LayoutParams(dw, (dw * KeyboardView.aspect(5)).toInt()))
        demo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(600).setInterpolator(DecelerateInterpolator()).start()
        val keys = listOf("KEY_W", "KEY_A", "KEY_S", "KEY_D")
        keys.forEachIndexed { i, k ->
            h.postDelayed({ demo.onKey(k, true) }, 650L + i * 240)
            h.postDelayed({ demo.onKey(k, false) }, 650L + i * 240 + 190)
        }
        h.postDelayed({ demo.onRel(40, -14, 0); demo.onKey("BTN_LEFT", true) }, 1700)
        h.postDelayed({ demo.onKey("BTN_LEFT", false) }, 1850)

        val word = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        "KEYGLASS".forEachIndexed { i, ch ->
            val t = label(ch.toString(), 30f, FG).apply {
                typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                letterSpacing = 0.12f; alpha = 0f; translationY = dp(24).toFloat()
            }
            word.addView(t)
            t.animate().alpha(1f).translationY(0f).setStartDelay(500L + i * 70).setDuration(450)
                .setInterpolator(DecelerateInterpolator()).start()
        }
        col.addView(word, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(36) })

        val line = View(this).apply { setBackgroundColor(FG); scaleX = 0f }
        col.addView(line, LinearLayout.LayoutParams(dp(140), dp(2)).apply { topMargin = dp(16) })
        line.animate().scaleX(1f).setStartDelay(1100).setDuration(500).setInterpolator(DecelerateInterpolator()).start()

        val sub = label("INPUT OVERLAY", 11f, SUB, true).apply { letterSpacing = 0.35f; alpha = 0f }
        col.addView(sub, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(14) })
        sub.animate().alpha(1f).setStartDelay(1300).setDuration(500).start()

        s.setOnClickListener { dismissSplash(s) }
        h.postDelayed({ dismissSplash(s) }, 2700)
        return s
    }

    private fun dismissSplash(s: View) {
        if (splashDone) return
        splashDone = true
        s.animate().alpha(0f).setDuration(450).withEndAction {
            frame.removeView(s)
        }.start()
        enterViews.forEachIndexed { i, v ->
            v.translationY = dp(28).toFloat()
            v.animate().alpha(1f).translationY(0f).setStartDelay(150L + i * 110).setDuration(500)
                .setInterpolator(DecelerateInterpolator()).start()
        }
    }

    private fun switchTheme(i: Int) {
        preview.animate().alpha(0.15f).setDuration(110).withEndAction {
            Prefs.theme = i; preview.theme = i; refreshChips(); applyOverlay()
            preview.animate().alpha(1f).setDuration(260).start()
        }.start()
    }

    private fun shizukuReady() = try { Shizuku.pingBinder() } catch (_: Throwable) { false }
    private fun shizukuGranted() = try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) { false }

    private fun startRead() {
        wantRead = true
        if (!shizukuReady()) {
            Toast.makeText(this, "Jalankan Shizuku dulu (aktifkan via Wireless debugging)", Toast.LENGTH_LONG).show()
            packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?.let { startActivity(it) }
            return
        }
        if (!shizukuGranted()) { try { Shizuku.requestPermission(1) } catch (_: Throwable) {}; return }
        InputReader.start()
    }

    private fun askOverlayPerm() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun stopOverlays() {
        stopService(Intent(this, OverlayService::class.java))
        KeyGlassA11y.instance?.hide()
    }

    private fun setMode(m: Int) { stopOverlays(); Prefs.mode = m; Prefs.on = false; refresh() }

    private fun overlayOn() {
        if (Prefs.mode == 1) {
            val a = KeyGlassA11y.instance
            if (a == null) {
                Toast.makeText(this, "Aktifkan KeyGlass di Aksesibilitas (Layanan terinstal)", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return
            }
            Prefs.on = true; a.show(); refresh(); return
        }
        if (!Settings.canDrawOverlays(this)) { askOverlayPerm(); return }
        Prefs.on = true
        val i = Intent(this, OverlayService::class.java).setAction(OverlayService.APPLY)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        refresh()
    }

    // ---------- permainan saya ----------
    private fun gameList(): MutableList<String> =
        Prefs.games.split("|").filter { it.isNotBlank() }.toMutableList()

    private fun appLabel(pkg: String): String =
        try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Throwable) { pkg }

    private fun buildNav(): View {
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setBackgroundColor(CARD) }
        listOf("Mulai Game", "Overlay", "Pengaturan").forEachIndexed { i, t ->
            val b = TextView(this).apply {
                text = t; textSize = 13f; gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(16))
                setOnClickListener { showTab(i) }
            }
            navBtns.add(b); nav.addView(b, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(View(this).apply { setBackgroundColor(LINE) }, LinearLayout.LayoutParams(MATCH_PARENT, dp(1)))
        wrap.addView(nav)
        return wrap
    }

    private fun showTab(i: Int) {
        pages.forEachIndexed { k, p -> p.visibility = if (k == i) View.VISIBLE else View.GONE }
        navBtns.forEachIndexed { k, b ->
            b.setTextColor(if (k == i) Color.BLACK else FG)
            b.background = if (k == i) rounded(FG, 0, false) else null
            b.typeface = if (k == i) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        sv.scrollTo(0, 0)
    }

    private fun buildGames() {
        gamesBox.removeAllViews()
        val l = gameList()
        if (l.isEmpty()) {
            gamesBox.addView(label("Belum ada game. Tekan \"+ Tambah game\".", 13f, SUB),
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
            return
        }
        val hs = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (pkg in l) {
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(14), dp(16), dp(14), dp(12)); background = rounded(CHIP, 16)
            }
            val icon = android.widget.ImageView(this).apply {
                try { setImageDrawable(packageManager.getApplicationIcon(pkg)) } catch (_: Throwable) {}
            }
            tile.addView(icon, LinearLayout.LayoutParams(dp(64), dp(64)))
            tile.addView(label(appLabel(pkg), 14f, FG, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
            tile.addView(btn("Mulai Game") { launchGame(pkg) }.also { style(it, true) },
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
            tile.addView(label("Hapus", 12f, SUB).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(2))
                setOnClickListener { l.remove(pkg); Prefs.games = l.joinToString("|"); buildGames() }
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            row.addView(tile, LinearLayout.LayoutParams(dp(150), WRAP_CONTENT).apply { marginEnd = dp(10) })
        }
        hs.addView(row)
        gamesBox.addView(hs, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
    }

    private fun pickGame() {
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(q, 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .filter { it.first != packageName }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
        if (apps.isEmpty()) { Toast.makeText(this, "Daftar aplikasi tidak terbaca.", Toast.LENGTH_LONG).show(); return }
        android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Pilih game")
            .setItems(apps.map { it.second }.toTypedArray()) { _, i ->
                val l = gameList(); if (apps[i].first !in l) l.add(apps[i].first)
                Prefs.games = l.joinToString("|"); buildGames()
            }.show()
    }

    private fun launchGame(pkg: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg)
        if (i == null) { Toast.makeText(this, "Game tidak bisa dibuka.", Toast.LENGTH_LONG).show(); return }
        Prefs.mapOn = true
        if (!Prefs.on) { overlayOn(); if (!Prefs.on) { Prefs.mapOn = false; refresh(); return } } else applyOverlay()
        if (!InputReader.running && shizukuReady() && shizukuGranted()) InputReader.start()
        startActivity(i)
        refresh()
    }

    private fun mapToggle(on: Boolean) {
        Prefs.mapOn = on
        if (on && !Prefs.on) { overlayOn(); if (!Prefs.on) { Prefs.mapOn = false; return } }
        applyOverlay(); refresh()
    }

    private fun applyOverlay() {
        if (!Prefs.on) return
        if (Prefs.mode == 1) { KeyGlassA11y.instance?.show(); return }
        val i = Intent(this, OverlayService::class.java).setAction(OverlayService.APPLY)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private val tick = object : Runnable {
        override fun run() { refresh(); h.postDelayed(this, 800) }
    }

    private fun refresh() {
        if (wantRead && shizukuReady() && shizukuGranted() && !InputReader.running) InputReader.start()
        val (s, d) = when {
            InputReader.running -> "Membaca input" to "${InputReader.events} event diterima"
            InputReader.error != null -> "Gagal" to InputReader.error!!
            !shizukuReady() -> "Shizuku belum jalan" to "Buka aplikasi Shizuku dan start via Wireless debugging."
            !shizukuGranted() -> "Izin Shizuku belum diberikan" to "Tekan \"Mulai baca\" lalu izinkan."
            else -> "Siap" to "Tekan \"Mulai baca\"."
        }
        tvStatus.text = s; tvDetail.text = d
        if (InputReader.running) { if (!pulse.isStarted) pulse.start() }
        else { if (pulse.isStarted) pulse.cancel(); dot.alpha = 0.3f }
        tvOverlay.text = if (Prefs.mode == 1)
            (if (KeyGlassA11y.instance != null) "Aksesibilitas aktif." else "Aksesibilitas belum aktif: Pengaturan > Aksesibilitas > KeyGlass.")
        else (if (Settings.canDrawOverlays(this)) "Izin overlay aktif." else "Izin overlay belum diberikan.")
        packBtns.forEachIndexed { i, b -> style(b, i == Prefs.soundPack) }
        style(bSndOn, Prefs.soundOn); style(bSndOff, !Prefs.soundOn)
        style(bModeA, Prefs.mode == 1); style(bModeN, Prefs.mode == 0)
        style(bOn, Prefs.on); style(bOff, !Prefs.on)
        style(bShow, Prefs.shown); style(bHide, !Prefs.shown)
        style(bLock, Prefs.locked); style(bUnlock, !Prefs.locked)
        tvChips.text = "Shizuku: " + (if (shizukuReady() && shizukuGranted()) "siap" else "belum") +
            "   ·   Input: " + (if (InputReader.running) "aktif" else "mati") +
            "   ·   Pemeta: " + (if (Prefs.mapOn) "nyala" else "mati")
        style(bMapOn, Prefs.mapOn); style(bMapOff, !Prefs.mapOn)
        tvMap.text = when {
            !Prefs.mapOn -> "Pemeta mati."
            Injector.running -> "Pemeta aktif · ${Mapper.items.size} titik"
            Injector.error != null -> "Penyuntik gagal: " + Injector.error
            else -> "Pemeta menunggu Shizuku / penyuntik belum jalan."
        }
    }

    private fun buildPacks() {
        packBox.removeAllViews(); packBtns.clear()
        val bs = ClickSound.allNames().mapIndexed { i, n ->
            btn(n) { Prefs.soundPack = i; ClickSound.test(); refresh() }.also { packBtns.add(it) }
        }
        bs.chunked(2).forEach { rowOf(packBox, *it.toTypedArray()) }
        packBtns.forEachIndexed { i, b -> style(b, i == Prefs.soundPack) }
    }

    private fun pickSound() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 43)
    }

    private fun removeSound() {
        val i = Prefs.soundPack - ClickSound.NAMES.size
        if (i >= 0 && ClickSound.removeCustom(i)) { Prefs.soundPack = 1; buildPacks() }
        else Toast.makeText(this, "Pilih dulu suara buatanmu di daftar", Toast.LENGTH_SHORT).show()
    }

    private fun pickSkin() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
        startActivityForResult(i, 42)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val uri = data?.data ?: return
        if (req == 43 && res == RESULT_OK) {
            val n = ClickSound.addCustom(this, uri)
            if (n == null) Toast.makeText(this, "Gagal: file terlalu besar atau bukan audio", Toast.LENGTH_LONG).show()
            else { Prefs.soundPack = ClickSound.allNames().size - 1; buildPacks(); ClickSound.test() }
            return
        }
        if (req != 42 || res != RESULT_OK) return
        try {
            val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 1 }
            val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            val b0 = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o) ?: throw Exception("bukan gambar")
            val sc = minOf(1f, 800f / maxOf(b0.width, b0.height))
            val b = android.graphics.Bitmap.createScaledBitmap(b0, (b0.width * sc).toInt(), (b0.height * sc).toInt(), true)
            java.io.File(filesDir, "skin.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
            Prefs.theme = 3; preview.skin = b; preview.theme = 3; refreshChips(); applyOverlay()
        } catch (e: Throwable) {
            Toast.makeText(this, "Gagal: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshChips() { themeBtns.forEachIndexed { i, t -> style(t, i == Prefs.theme) } }

    override fun onKey(name: String, down: Boolean) { preview.onKey(name, down) }
    override fun onRel(dx: Int, dy: Int, wheel: Int) { preview.onRel(dx, dy, wheel) }

    override fun onStart() { super.onStart(); InputReader.add(this); h.post(tick) }
    override fun onStop() { super.onStop(); InputReader.remove(this); h.removeCallbacks(tick); if (pulse.isStarted) pulse.cancel() }
}

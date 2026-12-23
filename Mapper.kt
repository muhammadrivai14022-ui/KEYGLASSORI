package id.keyglass.overlay

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot
import kotlin.math.sqrt

/** Pemeta: keyboard/mouse -> sentuhan layar. Koordinat disimpan sebagai pecahan layar (0..1). */
object Mapper : InputReader.Listener {
    const val TAP = 0; const val STICK = 1; const val LOOK = 2

    /** size: pecahan tinggi layar (radius) untuk joystick/look; 0 = bawaan. */
    class Item(var type: Int, var key: String, var x: Float, var y: Float, var size: Float = 0f) {
        val stick get() = type == STICK
        val look get() = type == LOOK
    }

    val items = ArrayList<Item>()
    var active = false; private set
    @Volatile private var paused = false
    @Volatile var typing = false; private set
    private var app: Context? = null
    private var loaded = false
    private val hd = Handler(Looper.getMainLooper())
    private val downKeys = HashSet<String>()
    private val downIds = HashMap<Item, Int>()
    private var stickOn = false
    private val WASD = setOf("KEY_W", "KEY_A", "KEY_S", "KEY_D")

    // FPS Look
    private var lookOn = false
    private var lx = 0f; private var ly = 0f
    private val lookRelease = Runnable { if (lookOn) { Injector.up(30); lookOn = false } }

    // Kursor virtual (tahan ALT atau kunci lewat menu): kamera berhenti, klik kiri = sentuh di posisi kursor
    @Volatile var cursorMode = false; private set
    var cx = 0f; var cy = 0f
    var onCursor: (() -> Unit)? = null
    private var altHeld = false
    private var freeLock = false
    private var curDown = false
    val freeLocked get() = freeLock
    fun toggleFree() { freeLock = !freeLock; updateCursorMode() }

    // gabungkan event mouse per ~8 ms supaya halus
    private var accX = 0f; private var accY = 0f
    private var flushPending = false
    private val flush = Runnable { flushPending = false; doFlush() }

    private var scrT = 0L
    private var scrV = 0 to 0
    private fun scr(c: Context): Pair<Int, Int> {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - scrT > 500) { scrV = screen(c); scrT = now }
        return scrV
    }

    fun radius(m: Item, h: Float): Float = when (m.type) {
        STICK -> (if (m.size > 0f) m.size else Prefs.mapR / 100f) * h
        LOOK -> (if (m.size > 0f) m.size else 0.30f) * h
        else -> 0f
    }

    fun ensure(c: Context) {
        app = c.applicationContext
        if (loaded) return
        loaded = true
        applyJsonRaw(Prefs.mapJson.ifEmpty { "[]" })
    }

    fun toJson(l: List<Item>): String {
        val a = JSONArray()
        for (m in l) a.put(JSONObject().put("t", m.type).put("k", m.key).put("x", m.x.toDouble()).put("y", m.y.toDouble()).put("z", m.size.toDouble()))
        return a.toString()
    }

    fun save() { Prefs.mapJson = toJson(items) }

    private fun parse(s: String): List<Item>? = try {
        val a = JSONArray(s)
        val l = ArrayList<Item>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val t = if (o.has("t")) o.getInt("t") else if (o.optBoolean("s", false)) STICK else TAP
            l.add(Item(t, o.getString("k"), o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.optDouble("z", 0.0).toFloat()))
        }
        l
    } catch (_: Throwable) { null }

    private fun applyJsonRaw(s: String) { parse(s)?.let { items.clear(); items.addAll(it.take(25)) } }

    fun applyJson(s: String): Boolean {
        val l = parse(s) ?: return false
        releaseAll(); items.clear(); items.addAll(l.take(25)); save(); return true
    }

    fun count(json: String): Int = parse(json)?.size ?: 0

    // ---- profil
    fun profiles(): List<Pair<String, String>> = try {
        val a = JSONArray(Prefs.profJson.ifEmpty { "[]" })
        (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("n") to o.getString("d") } }
    } catch (_: Throwable) { emptyList() }

    private fun saveProfiles(l: List<Pair<String, String>>) {
        val a = JSONArray(); for ((n, d) in l) a.put(JSONObject().put("n", n).put("d", d)); Prefs.profJson = a.toString()
    }

    fun addProfile(name: String? = null, data: String? = null): String {
        val l = profiles().toMutableList()
        val n = name ?: "Profil ${l.size + 1}"
        l.add(n to (data ?: toJson(items))); saveProfiles(l); return n
    }

    fun delProfile(i: Int) { val l = profiles().toMutableList(); if (i in l.indices) { l.removeAt(i); saveProfiles(l) } }

    // ---- template (posisi perkiraan, atur ulang di Editor)
    private fun tpl(stick: Boolean, look: Boolean, vararg t: Triple<String, Float, Float>): String {
        val l = ArrayList<Item>()
        if (stick) l.add(Item(STICK, "WASD", 0.16f, 0.68f))
        if (look) l.add(Item(LOOK, "MOUSE", 0.70f, 0.40f))
        for ((k, x, y) in t) l.add(Item(TAP, k, x, y))
        return toJson(l)
    }
    val templates: List<Pair<String, String>> by lazy {
        listOf(
            "Standar tembak" to tpl(true, true,
                Triple("BTN_LEFT", 0.88f, 0.68f), Triple("BTN_RIGHT", 0.80f, 0.52f),
                Triple("KEY_SPACE", 0.92f, 0.82f), Triple("KEY_LEFTCTRL", 0.80f, 0.86f), Triple("KEY_R", 0.72f, 0.62f),
                Triple("KEY_E", 0.62f, 0.50f), Triple("KEY_F", 0.80f, 0.40f), Triple("KEY_G", 0.92f, 0.56f),
                Triple("KEY_1", 0.40f, 0.92f), Triple("KEY_2", 0.46f, 0.92f), Triple("KEY_3", 0.52f, 0.92f),
                Triple("KEY_4", 0.58f, 0.92f), Triple("KEY_TAB", 0.50f, 0.10f)),
            "MOBA 5 tombol" to tpl(true, false,
                Triple("KEY_SPACE", 0.88f, 0.78f), Triple("KEY_J", 0.72f, 0.84f), Triple("KEY_K", 0.76f, 0.66f),
                Triple("KEY_L", 0.88f, 0.55f), Triple("KEY_R", 0.95f, 0.70f), Triple("KEY_B", 0.60f, 0.90f),
                Triple("KEY_TAB", 0.50f, 0.10f))
        )
    }

    fun screen(c: Context): Pair<Int, Int> {
        val wm = c.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val d = DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(d)
        return d.widthPixels to d.heightPixels
    }

    fun start(c: Context) {
        ensure(c)
        Injector.start(c)
        if (active) return
        active = true
        InputReader.add(this)
        if (Prefs.mapSlow) Injector.sh("settings put system pointer_speed -7")
    }

    fun stop() {
        if (!active) return
        active = false
        InputReader.remove(this)
        releaseAll()
        if (Prefs.mapSlow) Injector.sh("settings put system pointer_speed 0")
    }

    fun pause(p: Boolean) { paused = p; if (p) releaseAll() }
    fun setTyping(t: Boolean) { typing = t; if (t) releaseAll() }

    private fun releaseAll() {
        for ((_, id) in downIds) Injector.up(id)
        downIds.clear()
        if (stickOn) { Injector.up(0); stickOn = false }
        if (lookOn) { Injector.up(30); lookOn = false }
        if (curDown) { Injector.up(28); curDown = false }
        hd.removeCallbacks(lookRelease)
        downKeys.clear()
    }

    override fun onKey(name: String, down: Boolean) {
        val c = app ?: return
        if (!active || paused || typing) return
        if (!Injector.running) Injector.start(c)
        val (w, h) = scr(c)
        if (name == "KEY_LEFTALT" || name == "KEY_RIGHTALT") { altHeld = down; updateCursorMode() }
        if (cursorMode && name == "BTN_LEFT") {
            if (down) { if (!curDown) { curDown = true; Injector.down(28, cx, cy) } }
            else if (curDown) { curDown = false; Injector.up(28) }
            return
        }
        if (name in WASD) {
            if (down) downKeys.add(name) else downKeys.remove(name)
            updateStick(w, h)
        }
        for (m in items) {
            if (m.type != TAP || m.key != name) continue
            if (down) {
                if (!downIds.containsKey(m)) {
                    val id = 1 + items.indexOf(m)
                    downIds[m] = id
                    Injector.down(id, m.x * w, m.y * h)
                }
            } else {
                downIds.remove(m)?.let { Injector.up(it) }
            }
        }
    }

    private fun updateStick(w: Int, h: Int) {
        val s = items.firstOrNull { it.stick } ?: return
        var dx = 0f; var dy = 0f
        if ("KEY_D" in downKeys) dx += 1f
        if ("KEY_A" in downKeys) dx -= 1f
        if ("KEY_S" in downKeys) dy += 1f
        if ("KEY_W" in downKeys) dy -= 1f
        if (dx == 0f && dy == 0f) {
            if (stickOn) { Injector.up(0); stickOn = false }
            return
        }
        val len = sqrt(dx * dx + dy * dy)
        val r = radius(s, h.toFloat())
        if (!stickOn) { Injector.down(0, s.x * w, s.y * h); stickOn = true }
        Injector.move(0, s.x * w + dx / len * r, s.y * h + dy / len * r)
    }

    private fun updateCursorMode() {
        val c = app ?: return
        val mode = altHeld || freeLock
        if (mode == cursorMode) return
        cursorMode = mode
        if (mode) {
            if (lookOn) { Injector.up(30); lookOn = false }
            hd.removeCallbacks(lookRelease)
            if (cx == 0f && cy == 0f) { val (w, h) = scr(c); cx = w / 2f; cy = h / 2f }
        } else if (curDown) { curDown = false; Injector.up(28) }
        onCursor?.invoke()
    }

    override fun onRel(dx: Int, dy: Int, wheel: Int) {
        val c = app ?: return
        if (!active || paused || typing) return
        if (wheel != 0 && !cursorMode) {
            val (w, h) = scr(c)
            val key = if (wheel > 0) "WHEEL_UP" else "WHEEL_DOWN"
            for (m in items) if (m.type == TAP && m.key == key) {
                val id = 1 + items.indexOf(m)
                Injector.down(id, m.x * w, m.y * h)
                hd.postDelayed({ Injector.up(id) }, 70)
            }
        }
        if (dx == 0 && dy == 0) return
        accX += dx; accY += dy
        if (!flushPending) { flushPending = true; hd.postDelayed(flush, 8) }
    }

    private fun doFlush() {
        val c = app ?: return
        val dx = accX; val dy = accY
        accX = 0f; accY = 0f
        if (dx == 0f && dy == 0f || !active || paused || typing) return
        val (w, h) = scr(c)
        if (cursorMode) {
            val k = Prefs.mapSens / 4f
            cx = (cx + dx * k).coerceIn(0f, w - 1f); cy = (cy + dy * k).coerceIn(0f, h - 1f)
            if (curDown) Injector.move(28, cx, cy)
            onCursor?.invoke()
            return
        }
        val look = items.firstOrNull { it.look } ?: return
        val ox = look.x * w; val oy = look.y * h
        val r = radius(look, h.toFloat())
        val k = Prefs.mapSens / 5f
        if (!lookOn) { lx = ox; ly = oy; Injector.down(30, lx, ly); lookOn = true }
        lx += dx * k; ly += dy * k
        if (hypot(lx - ox, ly - oy) > r * 0.8f) {   // kembalikan jari ke tengah, tanpa jeda
            Injector.up(30); lx = ox; ly = oy; Injector.down(30, lx, ly)
        } else Injector.move(30, lx, ly)
        hd.removeCallbacks(lookRelease)
        hd.postDelayed(lookRelease, 250)
    }
}

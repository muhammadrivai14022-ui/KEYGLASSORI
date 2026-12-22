package id.keyglass.overlay

import android.content.Context
import android.util.DisplayMetrics
import android.view.WindowManager
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.sqrt

/** Pemeta: tombol keyboard -> sentuhan layar. Koordinat disimpan sebagai pecahan layar (0..1). */
object Mapper : InputReader.Listener {
    class Item(var stick: Boolean, var key: String, var x: Float, var y: Float)

    val items = ArrayList<Item>()
    var active = false; private set
    @Volatile private var paused = false
    private var app: Context? = null
    private var loaded = false
    private val downKeys = HashSet<String>()
    private val downIds = HashMap<Item, Int>()
    private var stickOn = false
    private val STICK = setOf("KEY_W", "KEY_A", "KEY_S", "KEY_D")

    fun ensure(c: Context) {
        app = c.applicationContext
        if (loaded) return
        loaded = true
        items.clear()
        try {
            val a = JSONArray(Prefs.mapJson.ifEmpty { "[]" })
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                items.add(Item(o.getBoolean("s"), o.getString("k"), o.getDouble("x").toFloat(), o.getDouble("y").toFloat()))
            }
        } catch (_: Throwable) {}
    }

    fun toJson(l: List<Item>): String {
        val a = JSONArray()
        for (m in l) a.put(JSONObject().put("s", m.stick).put("k", m.key).put("x", m.x.toDouble()).put("y", m.y.toDouble()))
        return a.toString()
    }

    fun save() { Prefs.mapJson = toJson(items) }

    fun applyJson(s: String): Boolean = try {
        val a = JSONArray(s)
        val l = ArrayList<Item>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            l.add(Item(o.getBoolean("s"), o.getString("k"), o.getDouble("x").toFloat(), o.getDouble("y").toFloat()))
        }
        releaseAll(); items.clear(); items.addAll(l.take(25)); save(); true
    } catch (_: Throwable) { false }

    fun count(json: String): Int = try { JSONArray(json).length() } catch (_: Throwable) { 0 }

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
    private fun tpl(stick: Boolean, vararg t: Triple<String, Float, Float>): String {
        val l = ArrayList<Item>()
        if (stick) l.add(Item(true, "WASD", 0.16f, 0.68f))
        for ((k, x, y) in t) l.add(Item(false, k, x, y))
        return toJson(l)
    }
    val templates: List<Pair<String, String>> by lazy {
        listOf(
            "Standar tembak" to tpl(true,
                Triple("KEY_SPACE", 0.90f, 0.78f), Triple("KEY_LEFTCTRL", 0.80f, 0.86f), Triple("KEY_R", 0.72f, 0.62f),
                Triple("KEY_E", 0.62f, 0.50f), Triple("KEY_F", 0.80f, 0.55f), Triple("KEY_G", 0.90f, 0.58f),
                Triple("KEY_1", 0.40f, 0.92f), Triple("KEY_2", 0.46f, 0.92f), Triple("KEY_3", 0.52f, 0.92f),
                Triple("KEY_4", 0.58f, 0.92f), Triple("KEY_TAB", 0.50f, 0.10f)),
            "MOBA 5 tombol" to tpl(true,
                Triple("KEY_SPACE", 0.88f, 0.78f), Triple("KEY_J", 0.72f, 0.84f), Triple("KEY_K", 0.76f, 0.66f),
                Triple("KEY_L", 0.88f, 0.55f), Triple("KEY_R", 0.95f, 0.70f), Triple("KEY_B", 0.60f, 0.90f),
                Triple("KEY_TAB", 0.50f, 0.10f))
        )
    }

    @Volatile var typing = false; private set
    fun setTyping(t: Boolean) { typing = t; if (t) releaseAll() }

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
    }

    fun stop() {
        if (!active) return
        active = false
        InputReader.remove(this)
        releaseAll()
    }

    fun pause(p: Boolean) { paused = p; if (p) releaseAll() }

    private fun releaseAll() {
        for ((_, id) in downIds) Injector.up(id)
        downIds.clear()
        if (stickOn) { Injector.up(0); stickOn = false }
        downKeys.clear()
    }

    override fun onKey(name: String, down: Boolean) {
        val c = app ?: return
        if (!active || paused || typing) return
        if (!Injector.running) Injector.start(c)
        val (w, h) = screen(c)
        if (name in STICK) {
            if (down) downKeys.add(name) else downKeys.remove(name)
            updateStick(w, h)
        }
        for (m in items) {
            if (m.stick || m.key != name) continue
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
        val r = Prefs.mapR / 100f * h
        if (!stickOn) { Injector.down(0, s.x * w, s.y * h); stickOn = true }
        Injector.move(0, s.x * w + dx / len * r, s.y * h + dy / len * r)
    }

    override fun onRel(dx: Int, dy: Int, wheel: Int) {}
}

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

    fun save() {
        val a = JSONArray()
        for (m in items) a.put(JSONObject().put("s", m.stick).put("k", m.key).put("x", m.x.toDouble()).put("y", m.y.toDouble()))
        Prefs.mapJson = a.toString()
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
        if (!active || paused) return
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

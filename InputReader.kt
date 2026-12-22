package id.keyglass.overlay

import android.os.Handler
import android.os.Looper
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Membaca event keyboard/mouse fisik lewat `getevent` yang dijalankan Shizuku (hak shell). */
object InputReader {
    interface Listener {
        fun onKey(name: String, down: Boolean)
        fun onRel(dx: Int, dy: Int, wheel: Int)
    }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()
    @Volatile var running = false; private set
    @Volatile var events = 0L; private set
    @Volatile var error: String? = null; private set
    @Volatile private var lastRaw = 0L
    private var proc: Process? = null

    fun add(l: Listener) { listeners.addIfAbsent(l) }
    fun remove(l: Listener) { listeners.remove(l) }

    fun start() {
        if (running) return
        running = true; error = null
        thread(isDaemon = true) {
            try {
                val m = Shizuku::class.java.getDeclaredMethod(
                    "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
                m.isAccessible = true
                val p = m.invoke(null, arrayOf("sh", "-c", "getevent -l"), null, null) as Process
                proc = p
                val r = BufferedReader(InputStreamReader(p.inputStream))
                while (running) {
                    val line = r.readLine() ?: break
                    parse(line)
                }
            } catch (e: Throwable) {
                error = e.cause?.message ?: e.message ?: e.toString()
            } finally {
                running = false
                try { proc?.destroy() } catch (_: Throwable) {}
                proc = null
            }
        }
    }

    fun stop() {
        running = false
        try { proc?.destroy() } catch (_: Throwable) {}
    }

    // contoh: /dev/input/event5: EV_KEY  KEY_W  DOWN   |   /dev/input/event6: EV_REL  REL_X  fffffffe
    private fun parse(line: String) {
        val t = line.trim().split(Regex("\\s+"))
        if (t.size < 4) return
        when (t[1]) {
            "EV_KEY" -> {
                val name = t[2]
                if (!name.startsWith("KEY_") && !name.startsWith("BTN_")) return
                val down = when (t[3]) { "DOWN" -> true; "UP" -> false; else -> return }
                events++; lastRaw = System.currentTimeMillis()
                if (down && name.startsWith("KEY_")) ClickSound.play()
                main.post { for (l in listeners) l.onKey(name, down) }
            }
            "EV_REL" -> {
                val v = t[3].toLongOrNull(16)?.toInt() ?: return
                var dx = 0; var dy = 0; var w = 0
                when (t[2]) { "REL_X" -> dx = v; "REL_Y" -> dy = v; "REL_WHEEL" -> w = v; else -> return }
                events++
                main.post { for (l in listeners) l.onRel(dx, dy, w) }
            }
        }
    }

    /** Jalur cadangan: tombol dari Accessibility (dipakai bila getevent tidak menerima apa-apa, mis. saat mapper aktif). */
    fun inject(name: String, down: Boolean) {
        val rawAlive = System.currentTimeMillis() - lastRaw < 400
        if (!rawAlive && down) ClickSound.play()
        main.post { for (l in listeners) l.onKey(name, down) }
    }
}

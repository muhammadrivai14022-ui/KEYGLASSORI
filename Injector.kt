package id.keyglass.overlay

import android.content.Context
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/** Menjalankan TouchServer lewat Shizuku dan mengirim perintah sentuhan ke sana. */
object Injector {
    @Volatile var running = false; private set
    @Volatile var error: String? = null; private set
    private var proc: Process? = null
    @Volatile private var out: OutputStream? = null
    private var lastTry = 0L
    private val ex = Executors.newSingleThreadExecutor()

    fun start(c: Context) {
        if (running) return
        val now = System.currentTimeMillis()
        if (now - lastTry < 3000) return
        lastTry = now
        running = true; error = null
        val apk = c.applicationContext.applicationInfo.sourceDir
        thread(isDaemon = true) {
            try {
                val m = Shizuku::class.java.getDeclaredMethod(
                    "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
                m.isAccessible = true
                val cmd = "CLASSPATH=$apk exec app_process /system/bin id.keyglass.overlay.TouchServer"
                val p = m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
                proc = p; out = p.outputStream
                val er = BufferedReader(InputStreamReader(p.errorStream))
                while (true) {
                    val l = er.readLine() ?: break
                    if (error == null) error = l
                }
                p.waitFor()
            } catch (e: Throwable) {
                error = e.cause?.message ?: e.message ?: e.toString()
            } finally {
                running = false; out = null
                try { proc?.destroy() } catch (_: Throwable) {}
                proc = null
            }
        }
    }

    /** Menjalankan perintah shell sekali jalan lewat Shizuku (mis. settings put ...). */
    fun sh(cmd: String) {
        thread(isDaemon = true) {
            try {
                val m = Shizuku::class.java.getDeclaredMethod(
                    "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
                m.isAccessible = true
                (m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process).waitFor()
            } catch (e: Throwable) { error = e.cause?.message ?: e.message }
        }
    }

    fun stop() {
        out = null
        try { proc?.destroy() } catch (_: Throwable) {}
    }

    private fun send(s: String) {
        ex.execute {
            try { out?.let { it.write((s + "\n").toByteArray()); it.flush() } }
            catch (e: Throwable) { error = e.message }
        }
    }

    fun down(id: Int, x: Float, y: Float) = send("d $id ${x.toInt()} ${y.toInt()}")
    fun move(id: Int, x: Float, y: Float) = send("m $id ${x.toInt()} ${y.toInt()}")
    fun up(id: Int) = send("u $id")
}

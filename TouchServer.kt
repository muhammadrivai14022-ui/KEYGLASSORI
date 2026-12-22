@file:JvmName("TouchServer")
package id.keyglass.overlay

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.reflect.Method

// Proses ini dijalankan lewat Shizuku (app_process, hak shell) dan menyuntik sentuhan.
// Perintah dari stdin: "d id x y" (tekan), "m id x y" (geser), "u id" (angkat).

private var imObj: Any? = null
private var injectM: Method? = null
private val pid = ArrayList<Int>()
private val px = ArrayList<Float>()
private val py = ArrayList<Float>()
private var downT = 0L

private fun setupIm() {
    var last: Throwable? = null
    for (n in arrayOf("android.hardware.input.InputManagerGlobal", "android.hardware.input.InputManager")) {
        try {
            val cls = Class.forName(n)
            val o = cls.getDeclaredMethod("getInstance").invoke(null)
            val m = cls.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
            imObj = o; injectM = m; return
        } catch (e: Throwable) { last = e }
    }
    throw RuntimeException("InputManager tidak ditemukan: $last")
}

private fun emit(action: Int) {
    val n = pid.size
    val pp = arrayOfNulls<MotionEvent.PointerProperties>(n)
    val pc = arrayOfNulls<MotionEvent.PointerCoords>(n)
    for (i in 0 until n) {
        pp[i] = MotionEvent.PointerProperties().also { it.id = pid[i]; it.toolType = MotionEvent.TOOL_TYPE_FINGER }
        pc[i] = MotionEvent.PointerCoords().also { it.x = px[i]; it.y = py[i]; it.pressure = 1f; it.size = 1f }
    }
    val ev = MotionEvent.obtain(downT, SystemClock.uptimeMillis(), action, n,
        pp.requireNoNulls(), pc.requireNoNulls(), 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
    try { injectM!!.invoke(imObj, ev, 0) } finally { ev.recycle() }
}

private fun handle(line: String) {
    val t = line.trim().split(" ")
    if (t.size < 2) return
    val id = t[1].toIntOrNull() ?: return
    val i = pid.indexOf(id)
    when (t[0]) {
        "d" -> {
            if (t.size < 4 || i >= 0) return
            pid.add(id); px.add(t[2].toFloat()); py.add(t[3].toFloat())
            if (pid.size == 1) { downT = SystemClock.uptimeMillis(); emit(MotionEvent.ACTION_DOWN) }
            else emit(MotionEvent.ACTION_POINTER_DOWN or ((pid.size - 1) shl 8))
        }
        "m" -> {
            if (i < 0 || t.size < 4) return
            px[i] = t[2].toFloat(); py[i] = t[3].toFloat()
            emit(MotionEvent.ACTION_MOVE)
        }
        "u" -> {
            if (i < 0) return
            if (pid.size == 1) emit(MotionEvent.ACTION_UP) else emit(MotionEvent.ACTION_POINTER_UP or (i shl 8))
            pid.removeAt(i); px.removeAt(i); py.removeAt(i)
        }
    }
}

fun main(args: Array<String>) {
    try { setupIm() } catch (e: Throwable) { System.err.println("setup: " + (e.cause ?: e)); return }
    val r = BufferedReader(InputStreamReader(System.`in`))
    while (true) {
        val l = r.readLine() ?: break
        try { handle(l) } catch (e: Throwable) { System.err.println("event: " + (e.cause ?: e)) }
    }
}

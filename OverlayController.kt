package id.keyglass.overlay

import android.content.Context
import android.os.Build
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

/** Mengelola jendela overlay. type = TYPE_APPLICATION_OVERLAY atau TYPE_ACCESSIBILITY_OVERLAY. */
class OverlayController(private val ctx: Context, private val type: Int) : InputReader.Listener {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: KeyboardView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var mapper: MapperUi? = null

    fun apply() {
        InputReader.add(this)
        val d = ctx.resources.displayMetrics
        val w = (300 * d.density * Prefs.scale()).toInt()
        val h = (w * KeyboardView.aspect(Prefs.theme)).toInt()
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (Prefs.locked) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE

        var v = view
        if (v == null) {
            v = KeyboardView(ctx)
            if (Build.VERSION.SDK_INT >= 24) v.pointerIcon = android.view.PointerIcon.getSystemIcon(ctx, android.view.PointerIcon.TYPE_NULL)
            val params = WindowManager.LayoutParams(w, h, type, flags, PixelFormat.TRANSLUCENT)
            params.gravity = Gravity.TOP or Gravity.START
            params.x = Prefs.x; params.y = Prefs.y
            v.setOnTouchListener(object : View.OnTouchListener {
                var sx = 0f; var sy = 0f; var ox = 0; var oy = 0
                override fun onTouch(view: View, e: MotionEvent): Boolean {
                    val q = lp ?: return false
                    when (e.action) {
                        MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = q.x; oy = q.y }
                        MotionEvent.ACTION_MOVE -> {
                            q.x = ox + (e.rawX - sx).toInt(); q.y = oy + (e.rawY - sy).toInt()
                            wm.updateViewLayout(view, q)
                        }
                        MotionEvent.ACTION_UP -> { Prefs.x = q.x; Prefs.y = q.y }
                    }
                    return true
                }
            })
            lp = params; view = v
            wm.addView(v, params)
        } else {
            lp?.let { it.width = w; it.height = h; it.flags = flags; wm.updateViewLayout(v, it) }
        }
        v.skin = Prefs.loadSkin(ctx)
        v.theme = Prefs.theme
        v.alpha = Prefs.opacity / 100f
        v.visibility = if (Prefs.shown) View.VISIBLE else View.GONE
        if (Prefs.mapOn) {
            if (mapper == null) mapper = MapperUi(ctx, type, { apply() }, { stopAll() })
            mapper!!.show()
        } else { mapper?.hide(); mapper = null }
    }

    private fun stopAll() {
        Prefs.on = false; Prefs.mapOn = false
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            val c = ctx
            if (c is KeyGlassA11y) c.hide()
            else c.startService(android.content.Intent(c, OverlayService::class.java).setAction(OverlayService.STOP))
        }
    }

    fun destroy() {
        mapper?.hide(); mapper = null
        InputReader.remove(this)
        view?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        view = null
    }

    override fun onKey(name: String, down: Boolean) { view?.onKey(name, down) }
    override fun onRel(dx: Int, dy: Int, wheel: Int) { view?.onRel(dx, dy, wheel) }
}

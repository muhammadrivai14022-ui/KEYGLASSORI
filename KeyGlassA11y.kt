package id.keyglass.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import rikka.shizuku.Shizuku

/** Layanan aksesibilitas hanya dipakai untuk menampilkan overlay yang tidak disembunyikan game. */
class KeyGlassA11y : AccessibilityService() {
    companion object { @Volatile var instance: KeyGlassA11y? = null }

    private var ctrl: OverlayController? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Prefs.init(this)
        if (Prefs.on && Prefs.mode == 1) show()
    }

    fun show() {
        Prefs.init(this); ClickSound.init(applicationContext)
        if (ctrl == null) ctrl = OverlayController(this, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
        ctrl!!.apply()
        try {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) InputReader.start()
        } catch (_: Throwable) {}
    }

    fun hide() { ctrl?.destroy(); ctrl = null }

    private fun keyName(code: Int): String? = when (code) {
        KeyEvent.KEYCODE_ESCAPE -> "KEY_ESC"
        KeyEvent.KEYCODE_CAPS_LOCK -> "KEY_CAPSLOCK"
        KeyEvent.KEYCODE_SHIFT_LEFT -> "KEY_LEFTSHIFT"
        KeyEvent.KEYCODE_SHIFT_RIGHT -> "KEY_RIGHTSHIFT"
        KeyEvent.KEYCODE_CTRL_LEFT -> "KEY_LEFTCTRL"
        KeyEvent.KEYCODE_CTRL_RIGHT -> "KEY_RIGHTCTRL"
        KeyEvent.KEYCODE_ALT_LEFT -> "KEY_LEFTALT"
        KeyEvent.KEYCODE_ALT_RIGHT -> "KEY_RIGHTALT"
        KeyEvent.KEYCODE_SPACE -> "KEY_SPACE"
        KeyEvent.KEYCODE_TAB -> "KEY_TAB"
        in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> "KEY_" + ('A' + (code - KeyEvent.KEYCODE_A))
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> "KEY_" + (code - KeyEvent.KEYCODE_0)
        else -> null
    }

    override fun onKeyEvent(e: KeyEvent): Boolean {
        if (ctrl != null && e.repeatCount == 0) {
            val n = keyName(e.keyCode)
            if (n != null) when (e.action) {
                KeyEvent.ACTION_DOWN -> InputReader.inject(n, true)
                KeyEvent.ACTION_UP -> InputReader.inject(n, false)
            }
        }
        return false // jangan ambil tombolnya, biarkan lanjut ke game/mapper
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(i: Intent?): Boolean { hide(); instance = null; return super.onUnbind(i) }
}

package id.keyglass.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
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

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onUnbind(i: Intent?): Boolean { hide(); instance = null; return super.onUnbind(i) }
}

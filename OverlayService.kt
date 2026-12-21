package id.keyglass.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.provider.Settings
import android.view.WindowManager

/** Mode biasa (TYPE_APPLICATION_OVERLAY). */
class OverlayService : Service() {
    companion object {
        const val APPLY = "id.keyglass.APPLY"
        const val STOP = "id.keyglass.STOP"
    }

    private var ctrl: OverlayController? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() { super.onCreate(); Prefs.init(this); ClickSound.init(applicationContext) }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        startFg()
        if (i?.action == STOP || !Settings.canDrawOverlays(this)) { Prefs.on = false; stopSelf(); return START_NOT_STICKY }
        if (ctrl == null) ctrl = OverlayController(this, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        ctrl!!.apply()
        return START_STICKY
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("kg", "KeyGlass", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, OverlayService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "kg")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("KeyGlass aktif")
            .setContentText("Overlay input berjalan")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Matikan", stop).build())
            .setOngoing(true)
            .build()
        startForeground(7, n)
    }

    override fun onDestroy() { ctrl?.destroy(); ctrl = null; super.onDestroy() }
}

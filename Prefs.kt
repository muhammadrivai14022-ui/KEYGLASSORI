package id.keyglass.overlay

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private lateinit var sp: SharedPreferences
    fun init(c: Context) { if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("kg", Context.MODE_PRIVATE) }
    var theme: Int get() = sp.getInt("theme", 5); set(v) = sp.edit().putInt("theme", v).apply()
    var size: Int get() = sp.getInt("size", 50); set(v) = sp.edit().putInt("size", v).apply()      // 0..100
    var opacity: Int get() = sp.getInt("opacity", 85); set(v) = sp.edit().putInt("opacity", v).apply() // 20..100
    var mode: Int get() = sp.getInt("mode", 1); set(v) = sp.edit().putInt("mode", v).apply() // 0 biasa, 1 aksesibilitas
    var soundOn: Boolean get() = sp.getBoolean("snd", false); set(v) = sp.edit().putBoolean("snd", v).apply()
    var soundVol: Int get() = sp.getInt("sndv2", 90); set(v) = sp.edit().putInt("sndv2", v).apply()
    var soundPack: Int get() = sp.getInt("pack", 1); set(v) = sp.edit().putInt("pack", v).apply()
    var on: Boolean get() = sp.getBoolean("on", false); set(v) = sp.edit().putBoolean("on", v).apply()
    var shown: Boolean get() = sp.getBoolean("shown", true); set(v) = sp.edit().putBoolean("shown", v).apply()
    var locked: Boolean get() = sp.getBoolean("locked", false); set(v) = sp.edit().putBoolean("locked", v).apply()
    var x: Int get() = sp.getInt("x", 40); set(v) = sp.edit().putInt("x", v).apply()
    var y: Int get() = sp.getInt("y", 300); set(v) = sp.edit().putInt("y", v).apply()
    var mapOn: Boolean get() = sp.getBoolean("mapon", false); set(v) = sp.edit().putBoolean("mapon", v).apply()
    var mapRun: Boolean get() = sp.getBoolean("maprun", true); set(v) = sp.edit().putBoolean("maprun", v).apply()
    var mapR: Int get() = sp.getInt("mapr", 14); set(v) = sp.edit().putInt("mapr", v).apply()   // radius joystick, % tinggi layar
    var mapBx: Int get() = sp.getInt("mapbx", 16); set(v) = sp.edit().putInt("mapbx", v).apply()
    var mapBy: Int get() = sp.getInt("mapby", 220); set(v) = sp.edit().putInt("mapby", v).apply()
    var mapJson: String get() = sp.getString("map", "") ?: ""; set(v) = sp.edit().putString("map", v).apply()
    var games: String get() = sp.getString("games", "") ?: ""; set(v) = sp.edit().putString("games", v).apply()
    var profJson: String get() = sp.getString("prof", "") ?: ""; set(v) = sp.edit().putString("prof", v).apply()
    var ptrLoc: Boolean get() = sp.getBoolean("ptr", false); set(v) = sp.edit().putBoolean("ptr", v).apply()
    var showTouch: Boolean get() = sp.getBoolean("tch", false); set(v) = sp.edit().putBoolean("tch", v).apply()
    var mapSens: Int get() = sp.getInt("mapsens", 8); set(v) = sp.edit().putInt("mapsens", v).apply()   // sensitivitas mouse 1..20
    var mapSlow: Boolean get() = sp.getBoolean("mapslow", true); set(v) = sp.edit().putBoolean("mapslow", v).apply()
    fun loadSkin(c: Context): android.graphics.Bitmap? =
        try { android.graphics.BitmapFactory.decodeFile(java.io.File(c.filesDir, "skin.png").path) } catch (_: Throwable) { null }
    fun scale(): Float = 0.5f + size / 100f * 1.2f   // 0.5x .. 1.7x
}

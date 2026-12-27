package id.bar.island

import android.content.Context

// Per-App Profile (Mode Game / Fokus)
class BarProfiles(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("bar_profiles", Context.MODE_PRIVATE)

    fun modeOf(pkg: String?): String {
        if (pkg.isNullOrEmpty()) return "normal"
        return sp.getString(pkg, "normal") ?: "normal"
    }

    fun setMode(pkg: String, mode: String) {
        if (mode == "normal") sp.edit().remove(pkg).apply()
        else sp.edit().putString(pkg, mode).apply()
    }

    fun isQuietProfile(pkg: String?): Boolean {
        val m = modeOf(pkg)
        return m == "game" || m == "focus"
    }
}

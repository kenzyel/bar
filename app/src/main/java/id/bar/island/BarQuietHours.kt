package id.bar.island

import java.util.Calendar

// Quiet schedule (Jadwal Senyap) and Bar Profiles
object BarQuietHours {
    fun isQuietNow(prefs: Prefs): Boolean {
        if (!prefs.bool("bar.quiet_on", false)) return false
        val start = prefs.int("bar.quiet_start", 22)
        val end = prefs.int("bar.quiet_end", 6)
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (start <= end) h in start until end else (h >= start || h < end)
    }

    fun activeProfile(prefs: Prefs): String = prefs.str("bar.profile", "normal")

    fun applyProfile(prefs: Prefs, profile: String) {
        val previous = activeProfile(prefs)
        if (previous == profile) return
        if (previous == "normal") {
            prefs.set("bar.normal_popup", prefs.bool("bar.notif_popup", true))
            prefs.set("bar.normal_privacy", prefs.bool("bar.lock_privacy", true))
        }
        prefs.set("bar.profile", profile)
        when (profile) {
            "tidur" -> {
                prefs.set("bar.notif_popup", false)
                prefs.set("bar.lock_privacy", true)
            }
            "game" -> {
                prefs.set("bar.notif_popup", false)
            }
            "kerja" -> {
                prefs.set("bar.notif_popup", true)
                prefs.set("bar.lock_privacy", true)
            }
            else -> {
                prefs.set("bar.notif_popup", prefs.bool("bar.normal_popup", true))
                prefs.set("bar.lock_privacy", prefs.bool("bar.normal_privacy", true))
            }
        }
    }
}

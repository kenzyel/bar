package id.bar.island

import android.content.Context
import android.content.Intent

// Quick App Dock (6-8 favorite apps)
class BarAppDock(private val ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("bar_dock", Context.MODE_PRIVATE)

    fun apps(): List<String> {
        val raw = sp.getString(KEY, "").orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.split(",").filter { it.isNotBlank() }.take(8)
    }

    fun pin(pkg: String) {
        val cur = apps().toMutableList()
        if (pkg !in cur && cur.size < 8) {
            cur.add(pkg)
            sp.edit().putString(KEY, cur.joinToString(",")).apply()
        }
    }

    fun unpin(pkg: String) {
        sp.edit().putString(KEY, apps().filterNot { it == pkg }.joinToString(",")).apply()
    }

    fun launch(pkg: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { ctx.startActivity(i); true }.getOrDefault(false)
    }

    companion object {
        private const val KEY = "pinned_pkgs"
    }
}

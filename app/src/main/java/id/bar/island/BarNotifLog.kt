package id.bar.island

import android.content.Context

data class BarLogItem(val app: String, val title: String, val text: String, val at: Long)

class BarNotifLog(ctx: Context) {
    private val prefs = Prefs(ctx)
    private val sp = ctx.applicationContext.getSharedPreferences("bar_notif_log", Context.MODE_PRIVATE)
    private val items = ArrayList<BarLogItem>()

    init {
        if (!enabled()) clear()
        val raw = sp.getString(KEY, "").orEmpty()
        if (raw.isNotEmpty()) {
            for (row in raw.split("\u001E")) {
                val p = row.split("\u001F")
                if (p.size == 4) {
                    val at = p[3].toLongOrNull() ?: continue
                    items.add(BarLogItem(p[0], p[1], p[2], at))
                }
            }
            if (prune()) save()
        }
    }

    @Synchronized
    fun record(app: String, title: String, text: String, at: Long = System.currentTimeMillis()) {
        if (!enabled()) return
        if (title.isBlank() && text.isBlank()) return
        items.add(0, BarLogItem(app.take(24), title.take(60), text.take(140), at))
        prune()
        save()
    }

    @Synchronized
    fun recent(limit: Int = 4): List<BarLogItem> {
        if (!enabled()) { clear(); return emptyList() }
        if (prune()) save()
        return items.take(limit)
    }

    @Synchronized
    fun remove(item: BarLogItem) {
        if (items.removeAll { it === item }) save()
    }

    private fun enabled() = prefs.bool("bar.history", false) && prefs.notifs && prefs.notifContent

    @Synchronized
    fun clear() {
        items.clear()
        if (sp.contains(KEY)) sp.edit().remove(KEY).apply()
    }

    private fun prune(): Boolean {
        val size = items.size
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        items.removeAll { it.at < cutoff }
        while (items.size > 40) items.removeAt(items.lastIndex)
        return items.size != size
    }

    private fun save() {
        if (items.isEmpty()) return clear()
        val encoded = items.joinToString("\u001E") {
            listOf(it.app, it.title, it.text, it.at.toString()).joinToString("\u001F") { s ->
                s.replace('\u001E', ' ').replace('\u001F', ' ')
            }
        }
        sp.edit().putString(KEY, encoded).apply()
    }

    companion object {
        private const val KEY = "log_v1"
    }
}

fun clearBarHistory(context: Context) {
    Listener.instance?.clearHistory() ?: BarNotifLog(context).clear()
}

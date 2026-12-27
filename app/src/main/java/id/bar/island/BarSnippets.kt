package id.bar.island

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

// Dedicated Pinned Snippets store (rekening, alamat, teks rutin)
class BarSnippets(private val ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("bar_snippets", Context.MODE_PRIVATE)

    fun list(): List<Pair<String, String>> {
        val raw = sp.getString(KEY, "").orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.split("\u001E").mapNotNull { row ->
            val p = row.split("\u001F")
            if (p.size == 2) p[0] to p[1] else null
        }
    }

    fun add(label: String, text: String): Boolean {
        val l = label.trim().replace('\u001E', ' ').replace('\u001F', ' ')
        val t = text.trim().replace('\u001E', ' ').replace('\u001F', ' ')
        val old = list()
        if (t.isBlank() || old.size >= MAX) return false
        save(listOf((l.ifEmpty { t.take(18) }) to t) + old)
        return true
    }

    fun remove(index: Int, entry: Pair<String, String>) {
        val cur = list().toMutableList()
        if (cur.getOrNull(index) != entry) return
        cur.removeAt(index)
        save(cur)
    }

    private fun save(cur: List<Pair<String, String>>) {
        sp.edit().putString(KEY, cur.joinToString("\u001E") { "${it.first}\u001F${it.second}" }).apply()
    }

    fun copy(text: String) {
        val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(ClipData.newPlainText("Bar Snippet", text))
    }

    companion object {
        const val MAX = 20
        private const val KEY = "items_v1"
    }
}

package id.bar.island

import org.json.JSONArray

class Release(val version: String, val apk: String, val page: String)

// Newest v* release with an APK
object Update {
    // Keep disabled until there is an official Bar release feed.
    private const val RELEASES = ""
    val available get() = RELEASES.isNotBlank()

    fun latest(): Release? {
        if (!available) return null
        val r = Net.send("GET", RELEASES, mapOf("Accept" to "application/vnd.github+json"))
        if (!r.ok) return null
        val arr = try { JSONArray(r.body) } catch (_: Exception) { return null }
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val tag = o.optString("tag_name")
            if (!tag.startsWith("v") || o.optBoolean("draft") || o.optBoolean("prerelease")) continue
            val assets = o.optJSONArray("assets") ?: continue
            // Never substitute the other flavour or an upstream APK.
            val full = BuildConfig.FLAVOR == "full"
            var pick: String? = null
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                val name = a.optString("name").lowercase()
                val suffix = if (full) "-full.apk" else "-lite.apk"
                if (!name.startsWith("bar-") || !name.endsWith(suffix)) continue
                pick = a.optString("browser_download_url").takeIf { it.startsWith("https://") } ?: continue
                break
            }
            if (pick != null) return Release(tag.removePrefix("v"), pick, o.optString("html_url"))
        }
        return null
    }

    // 0.2.10 > 0.2.9
    fun newer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }
            val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return false
    }
}

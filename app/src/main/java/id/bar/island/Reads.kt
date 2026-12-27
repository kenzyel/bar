package id.bar.island

// What Bar reads per permission
class Reads : Page() {
    override fun build() {
        header(getString(R.string.reads))
        note(getString(R.string.reads_intro))
        val never = group()
        row(never, getString(R.string.reads_never_title), getString(R.string.reads_never), icon = Icon.Shield)
        label(getString(R.string.reads_each))
        val g = group()
        for ((title, body) in listOf(
            Pair(R.string.perm_listener, R.string.reads_listener),
            Pair(R.string.perm_access, R.string.reads_access),
            Pair(R.string.perm_overlay, R.string.reads_overlay),
            Pair(R.string.lyrics_online, R.string.reads_lyrics),
            Pair(R.string.lock_lyrics, R.string.reads_lock),
            Pair(R.string.shelf, R.string.reads_shelf),
            Pair(R.string.bar_bluetooth, R.string.bar_reads_bt),
            Pair(R.string.bar_voice, R.string.bar_reads_voice),
        )) row(g, getString(title), getString(body))
    }
}

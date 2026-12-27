package id.bar.island

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

class Track(
    val title: String,
    val artist: String,
    val durationMs: Long,
    val art: Bitmap?,
    val pkg: String,
) {
    val key = "$pkg|$artist|$title|${durationMs / 1000}"
}

// Follows the session that is playing
class Media(context: Context, private val listener: ComponentName, private val changed: () -> Unit) {
    private val msm = context.getSystemService(MediaSessionManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val watched = LinkedHashMap<MediaController, MediaController.Callback>()
    private var current: MediaController? = null
    private var artFor: java.lang.ref.WeakReference<MediaMetadata>? = null
    private var listening = false
    private var artCache: Bitmap? = null

    // Low-power: smaller cover
    var small: () -> Boolean = { false }

    var track: Track? = null
        private set
    var playing = false
        private set
    val speed get() = current?.playbackState?.playbackSpeed?.takeIf { it > 0f } ?: 1f

    // Short stalls still count as playing
    private var stalledAt = 0L
    private val recheck = Runnable { pick() }

    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { list -> watch(list ?: emptyList()) }

    fun start() {
        if (listening) return
        try {
            msm.addOnActiveSessionsChangedListener(sessions, listener, main)
            listening = true
            watch(msm.getActiveSessions(listener))
        } catch (_: SecurityException) {
            // Notification access revoked meanwhile
            stop()
        }
    }

    fun stop() {
        if (!listening) return
        listening = false
        try { msm.removeOnActiveSessionsChangedListener(sessions) } catch (_: Exception) { }
        for ((c, cb) in watched) c.unregisterCallback(cb)
        watched.clear()
        main.removeCallbacks(recheck)
        stalledAt = 0L
        current = null
        artFor = null
        artCache = null
        track = null
        playing = false
    }

    private fun watch(list: List<MediaController>) {
        if (!listening) return
        val tokens = list.map { it.sessionToken }.toSet()
        val gone = watched.keys.filter { it.sessionToken !in tokens }
        for (c in gone) c.unregisterCallback(watched.remove(c)!!)
        for (c in list) {
            if (watched.keys.any { it.sessionToken == c.sessionToken }) continue
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = pick()
                override fun onMetadataChanged(metadata: MediaMetadata?) = pick()
                override fun onSessionDestroyed() {
                    if (watched.remove(c) != null) {
                        c.unregisterCallback(this)
                        pick()
                    }
                }
            }
            c.registerCallback(cb, main)
            watched[c] = cb
        }
        pick()
    }

    // Playing session wins, else the newest
    private fun pick() {
        val all = watched.keys
        if (!listening) return
        val chosen = all.filter { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            .maxByOrNull { it.playbackState?.lastPositionUpdateTime ?: 0L }
            ?: current?.takeIf { it in all && it.playbackState?.state == PlaybackState.STATE_BUFFERING }
            ?: all.filter { it.playbackState?.state == PlaybackState.STATE_PAUSED }
                .maxByOrNull { it.playbackState?.lastPositionUpdateTime ?: 0L }
            ?: all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_BUFFERING }
        if (current !== chosen) {
            stalledAt = 0L
            playing = false
            artFor = null
            artCache = null
        }
        current = chosen
        val meta = chosen?.metadata
        playing = plays(chosen?.playbackState?.state)
        if (meta == null) { artFor = null; artCache = null }
        track = if (chosen == null || meta == null) null else {
            val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE) ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
            val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
            if (title.isBlank()) null else {
                val duration = meta.getLong(MediaMetadata.METADATA_KEY_DURATION)
                val cover = art(meta)
                track?.takeIf { it.title == title && it.artist == artist && it.durationMs == duration &&
                    it.art === cover && it.pkg == chosen.packageName } ?: Track(title, artist, duration, cover, chosen.packageName)
            }
        }
        changed()
    }

    private fun plays(state: Int?): Boolean {
        main.removeCallbacks(recheck)
        if (state != PlaybackState.STATE_BUFFERING) { stalledAt = 0L; return state == PlaybackState.STATE_PLAYING }
        val now = SystemClock.elapsedRealtime()
        if (stalledAt == 0L) { if (!playing) return false; stalledAt = now }
        val left = stalledAt + STALL_MS - now
        if (left <= 0) return false
        main.postDelayed(recheck, left)
        return true
    }

    // Downscaled once per metadata
    private fun art(meta: MediaMetadata): Bitmap? {
        if (meta === artFor?.get()) return artCache
        artFor = java.lang.ref.WeakReference(meta)
        val src = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        artCache = src?.takeUnless { it.isRecycled }?.let {
            val side = if (small()) 96 else 160
            if (it.width <= side && it.height <= side) it
            else {
                val k = side.toFloat() / maxOf(it.width, it.height)
                Bitmap.createScaledBitmap(it, (it.width * k).toInt().coerceAtLeast(1), (it.height * k).toInt().coerceAtLeast(1), true)
            }
        }
        return artCache
    }

    fun positionMs(): Long {
        val s = current?.playbackState ?: return 0
        var p = s.position
        if (p == PlaybackState.PLAYBACK_POSITION_UNKNOWN) return 0L
        if (s.state == PlaybackState.STATE_PLAYING && s.lastPositionUpdateTime > 0) {
            p += ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime).coerceAtLeast(0L) * s.playbackSpeed).toLong()
        }
        val d = track?.durationMs ?: 0
        return if (d > 0) p.coerceIn(0, d) else p.coerceAtLeast(0)
    }

    fun toggle() {
        val c = current?.transportControls ?: return
        if (playing) c.pause() else c.play()
    }

    fun next() { current?.transportControls?.skipToNext() }

    fun prev() { current?.transportControls?.skipToPrevious() }

    fun seek(ms: Long) { current?.transportControls?.seekTo(ms) }

    private companion object {
        const val STALL_MS = 5000L
    }
}

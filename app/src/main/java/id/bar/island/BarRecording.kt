package id.bar.island

import android.app.Notification
import android.os.SystemClock

// The recorder owns both the capture and its controls. We only observe its notification.
internal object BarRecording {
    private val screen = Regex("""screen[ _.-]?(?:recor|captur)|(?:perekam(?:an)?|merekam|rekam) layar|layar sedang direkam|录屏|屏幕录制""")
    private val audio = Regex("""(?:voice|sound|audio)[ _.-]?recor|(?:perekam(?:an)?|merekam|rekam) (?:audio|suara)|dictaphone|录音""")
    private val complete = Regex("""\b(?:saved|finished|deleted|completed|failed|ready to share|disimpan|tersimpan|dihapus|gagal|telah selesai)\b""")
    private val activity = Regex("""\b(?:merekam|recording|paused|dijeda|sedang direkam|menjeda)\b""")
    private val timer = Regex("""(?<!\d)(?:(\d{1,2}):)?(\d{1,2})[:.]([0-5]\d)(?!\d)""")
    private val pause = Regex("""^(?:pause|jeda|jeda sementara|tunda|暂停)(?:\s|$)""")
    private val resume = Regex("""^(?:lanjut(?:kan)?|resume|continue|mulai lagi|继续)(?:\s|$)""")
    private val stop = Regex("""^(?:stop|selesai(?:kan)?|berhenti(?:kan)?|hentikan|end|finish|done|akhiri|simpan|保存|停止)(?:\s|$)""")
    private val paused = Regex("""\b(?:dijeda|paused|terjeda|dihentikan sementara)\b""")

    fun kind(pkg: String, channel: String?, summary: String, ongoing: Boolean, chrono: Boolean,
             actions: List<Notification.Action>): LiveKind? {
        val source = "$pkg $channel".lowercase()
        val text = summary.lowercase()
        val type = when {
            screen.containsMatchIn(source) || screen.containsMatchIn(text) -> LiveKind.ScreenRecord
            audio.containsMatchIn(source) || audio.containsMatchIn(text) ||
                "recorder" in pkg && "call" !in pkg -> LiveKind.AudioRecord
            else -> return null
        }
        if (complete.containsMatchIn(text)) return null
        if (!ongoing && actions.isEmpty()) return null
        if (!chrono && actions.isEmpty() && !activity.containsMatchIn(text) && !timer.containsMatchIn(text)) return null
        return type
    }

    fun controls(actions: List<Notification.Action>): List<Notification.Action> {
        fun name(a: Notification.Action) = a.title.toString().trim().lowercase()
        return listOfNotNull(
            actions.firstOrNull { pause.containsMatchIn(name(it)) || resume.containsMatchIn(name(it)) },
            actions.firstOrNull { stop.containsMatchIn(name(it)) })
    }

    fun clock(previous: RecordingClock?, summary: String, actions: List<Notification.Action>,
              start: Long, chrono: Boolean, wall: Long = System.currentTimeMillis(),
              now: Long = SystemClock.elapsedRealtime()): RecordingClock {
        val text = summary.lowercase()
        val toggle = actions.firstOrNull()?.title?.toString()?.trim()?.lowercase().orEmpty()
        val stopped = resume.containsMatchIn(toggle) || (!pause.containsMatchIn(toggle) && paused.containsMatchIn(text))
        val stamp = if (chrono) null else timer.find(text)?.groupValues?.let {
            ((it[1].toLongOrNull() ?: 0L) * 3600L + it[2].toLong() * 60L + it[3].toLong()) * 1000L
        }
        val initial = if (start in 1..wall) wall - start else 0L
        val at = when {
            previous?.paused == true -> previous.elapsed(now)
            stamp != null -> stamp
            previous != null -> previous.elapsed(now)
            else -> initial
        }
        return RecordingClock(now, at, stopped)
    }
}

class RecordingClock(private val base: Long, private val offset: Long, val paused: Boolean) {
    fun elapsed(now: Long = SystemClock.elapsedRealtime()) = offset + if (paused) 0L else (now - base).coerceAtLeast(0)
}

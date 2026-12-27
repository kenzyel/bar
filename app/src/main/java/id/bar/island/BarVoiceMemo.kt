package id.bar.island

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class BarVoiceMemo(private val ctx: Context, private val shelf: Shelf, private val changed: () -> Unit) {
    private var rec: MediaRecorder? = null
    private var pending: File? = null
    val recording get() = rec != null
    var clock: RecordingClock? = null
        private set

    fun pauseOrResume(): Boolean {
        val current = clock ?: return false
        val recorder = rec ?: return false
        return runCatching {
            if (current.paused) recorder.resume() else recorder.pause()
            val now = android.os.SystemClock.elapsedRealtime()
            clock = RecordingClock(now, current.elapsed(now), !current.paused)
            changed()
        }.isSuccess
    }

    fun toggle(): Int {
        if (recording) return stop()
        if (ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            return R.string.bar_no_mic
        var created: MediaRecorder? = null
        return try {
            val file = File.createTempFile("memo_", ".m4a", ctx.cacheDir)
            pending = file
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
            created = r
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
            rec = r
            clock = RecordingClock(android.os.SystemClock.elapsedRealtime(), 0L, false)
            R.string.bar_recording
        } catch (_: Exception) {
            runCatching { created?.release() }
            pending?.delete()
            pending = null
            R.string.bar_memo_failed
        } finally { changed() }
    }

    fun stop(): Int {
        val r = rec ?: return R.string.bar_memo_failed
        rec = null
        clock = null
        val file = pending
        pending = null
        return try {
            r.stop()
            if (file != null && file.length() > 0 && shelf.addMemo(file)) R.string.bar_memo_saved
            else R.string.bar_memo_failed
        } catch (_: Exception) {
            R.string.bar_memo_failed
        } finally {
            runCatching { r.release() }
            file?.delete()
            changed()
        }
    }
}

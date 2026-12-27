package id.bar.island

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

// Music Sleep Timer (15 / 30 / 60 min)
class BarSleepTimer(private val ctx: Context, private val onChanged: () -> Unit) {
    private val store = ctx.getSharedPreferences("bar_sleep", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var endAt = 0L

    private val fire = Runnable {
        endAt = 0L
        store.edit().remove("until").apply()
        val am = ctx.getSystemService(AudioManager::class.java)
        am?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
        am?.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
        onChanged()
    }

    fun resume() {
        handler.removeCallbacks(fire)
        endAt = store.getLong("until", 0L)
        if (endAt == 0L) return
        val delay = endAt - System.currentTimeMillis()
        if (delay !in -60_000L..3_600_000L) cancel()
        else handler.postDelayed(fire, delay.coerceAtLeast(0L))
    }

    fun cycle(): Int {
        val cur = remainingMin()
        val next = when {
            cur <= 0 -> 15
            cur <= 15 -> 30
            cur <= 30 -> 60
            else -> 0
        }
        start(next)
        return next
    }

    fun start(minutes: Int) {
        handler.removeCallbacks(fire)
        if (minutes <= 0) {
            cancel()
            onChanged()
            return
        }
        val ms = minutes * 60_000L
        endAt = System.currentTimeMillis() + ms
        store.edit().putLong("until", endAt).apply()
        handler.postDelayed(fire, ms)
        onChanged()
    }

    fun remainingMin(): Int {
        if (endAt == 0L) return 0
        return (((endAt - System.currentTimeMillis()) + 59_999L) / 60_000L).toInt().coerceAtLeast(0)
    }

    fun suspendTimer() = handler.removeCallbacks(fire)

    fun cancel() {
        store.edit().remove("until").apply()
        handler.removeCallbacks(fire)
        endAt = 0L
    }
}

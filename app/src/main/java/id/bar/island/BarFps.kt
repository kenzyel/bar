package id.bar.island

import android.view.Choreographer
import kotlin.math.roundToInt

// How many display callbacks reached Bar per second, including missed frames in the elapsed time.
internal class FrameSample {
    private var start = -1L
    private var last = -1L
    private var intervals = 0

    fun add(now: Long): Int? {
        if (now == last) return null
        if (start < 0 || now < last || now - last > 1_000_000_000L) {
            start = now
            intervals = 0
        } else intervals++
        last = now
        val span = now - start
        if (span < 500_000_000L) return null
        val fps = (intervals * 1e9 / span).roundToInt()
        intervals = 0
        start = now
        return fps
    }
}

internal class BarFps(private val display: (String?) -> Unit) : Choreographer.FrameCallback {
    private var sample: FrameSample? = null
    private var previous = -1

    fun watch(visible: Boolean) {
        if (visible == (sample != null)) return
        previous = -1
        sample = if (visible) FrameSample() else null
        val clock = Choreographer.getInstance()
        if (visible) clock.postFrameCallback(this) else clock.removeFrameCallback(this)
        display(if (visible) "– FPS" else null)
    }

    override fun doFrame(frameTimeNanos: Long) {
        val active = sample ?: return
        val clock = Choreographer.getInstance()
        val fps = active.add(frameTimeNanos)
        if (fps == null) {
            clock.postFrameCallback(this)
            return
        }
        // Leave half of each second idle. Exclude this deliberate gap from the next estimate.
        sample = FrameSample()
        clock.postFrameCallbackDelayed(this, 500L)
        if (fps != previous) {
            previous = fps
            display("$fps FPS")
        }
    }
}

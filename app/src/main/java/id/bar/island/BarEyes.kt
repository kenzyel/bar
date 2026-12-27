package id.bar.island

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

// One drawing for the window, tour, gestures and settings. Coordinates are in the caller's units.
internal class BarEyes(private val prefs: Prefs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(c: Canvas, cx: Float, cy: Float, width: Float, height: Float, lens: Float,
             lid: Float = 1f, gaze: Float = 0f, mood: Island.EyeMood = Island.EyeMood.NORMAL,
             alpha: Float = 1f, calibrated: Boolean = true, light: Boolean = false) {
        if (width <= 0f || height <= 0f || alpha <= 0f) return
        val unit = height / 32f
        val scale = if (calibrated) prefs.int("bar.eye_scale", 100).coerceIn(60, 150) / 100f else 1f
        val dx = if (calibrated) unit * prefs.int("bar.eye_offset_x", 0).coerceIn(-20, 20) else 0f
        val dy = if (calibrated) unit * prefs.int("bar.eye_offset_y", 0).coerceIn(-10, 10) else 0f
        val gap = if (calibrated) prefs.int("bar.eye_gap", 54).coerceIn(30, 80) / 100f else 0.54f
        val time = SystemClock.uptimeMillis()
        val moving = !prefs.calm
        val shock = moving && mood == Island.EyeMood.CHARGING && time % 850 < 480
        val call = moving && mood == Island.EyeMood.RINGING
        val music = moving && mood == Island.EyeMood.MUSIC
        val shake = when {
            shock -> 2.1f * sin((time % 110) * 0.05712f)
            call -> 2.4f * sin((time % 290) * 0.02167f)
            music -> 1.8f * sin((time % 960) * 0.006545f)
            else -> 0f
        }
        val bounce = when {
            shock -> 1.2f * sin((time % 95) * 0.06614f)
            call -> -3.5f * abs(sin((time % 580) * 0.010833f))
            music -> 3f * sin((time % 480) * 0.01309f)
            else -> 0f
        }
        val open = lid.coerceIn(0.07f, 1f) * when {
            mood == Island.EyeMood.HAPPY -> 0.55f
            call -> 1.22f
            music -> 0.78f + bounce * 0.06f
            else -> 1f
        }
        val radius = min(height * 0.24f * scale, (width - lens) * 0.21f)
        if (radius <= 0f) return
        val half = height * 0.17f * scale * open
        val limit = (width / 2 - radius - 2f * unit).coerceAtLeast(0f)
        val start = (lens / 2 + radius + unit).coerceAtMost(limit)
        val distance = start + (limit - start) * ((gap - 0.30f) / 0.50f)
        val travel = (height / 2 - maxOf(half, if (shock) 4 * unit else 0f) - unit).coerceAtLeast(0f)
        val y = cy + (dy + bounce * unit).coerceIn(-travel, travel)
        val iris = when (mood) {
            Island.EyeMood.CHARGING -> Color.rgb(48, 209, 88)
            Island.EyeMood.TIMER_DONE -> Color.rgb(255, 170, 60)
            Island.EyeMood.HAPPY -> Color.rgb(125, 211, 252)
            Island.EyeMood.RINGING -> Color.rgb(94, 234, 158)
            Island.EyeMood.NORMAL, Island.EyeMood.MUSIC -> prefs.eyeColor
        }
        val a = (255 * alpha).toInt().coerceIn(0, 255)
        for (side in -1..1 step 2) {
            val x = cx + side * (distance + side * (dx + shake * unit)).coerceIn(start, limit)
            if (shock) {
                paint.color = Color.rgb(255, 213, 91)
                paint.alpha = a
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = 2.8f * unit
                for (dir in -1..1 step 2)
                    c.drawLine(x + side * radius * 0.55f, y + dir * 4f * unit, x - side * radius * 0.55f, y, paint)
                continue
            }
            if (light) {
                paint.color = Color.rgb(15, 23, 42)
                paint.alpha = a
                c.drawRoundRect(x - radius - unit, y - half - unit, x + radius + unit, y + half + unit, half + unit, half + unit, paint)
            }
            paint.color = Color.rgb(241, 245, 249)
            paint.alpha = a
            c.drawRoundRect(x - radius, y - half, x + radius, y + half, half, half, paint)
            if (open < 0.23f) continue
            val r = min(radius, half) * 0.77f
            val ix = x + gaze.coerceIn(-1f, 1f) * min(radius * 0.38f, radius - r)
            dot(c, ix, y, r, iris, a)
            dot(c, ix, y, r * 0.55f, Color.rgb(6, 9, 15), a)
            dot(c, ix - r * 0.28f, y - r * 0.28f, r * 0.25f, Color.WHITE, a)
        }
    }

    private fun dot(c: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Int) {
        paint.color = color
        paint.alpha = alpha
        c.drawCircle(x, y, r, paint)
    }
}

// Only animate during a glance or blink. No timer is kept when the view is detached.
internal class EyeMotion(private val view: View, private val prefs: Prefs) {
    private val origin = SystemClock.uptimeMillis()
    var lid = 1f
        private set
    var gaze = 0f
        private set

    fun sample(enabled: Boolean = true) {
        lid = 1f
        gaze = 0f
        if (!enabled || prefs.calm) return
        val phase = (SystemClock.uptimeMillis() - origin) % 7200L
        val t = phase % 3600L
        gaze = when {
            t < 500 -> 0f
            t < 780 -> (t - 500) / 280f
            t < 1530 -> 1f
            t < 1830 -> (1830 - t) / 300f
            else -> 0f
        } * if (phase < 3600) 1f else -1f
        lid = (abs(t - 2260) / 115f).coerceIn(0.08f, 1f)
        val delay = when {
            t < 500 -> 500L - t
            t in 780..1529 -> 1530L - t
            t in 1830..2144 -> 2145L - t
            t >= 2375 -> 4100L - t
            else -> 30L
        }
        if (view.isShown && view.windowVisibility == View.VISIBLE) view.postInvalidateDelayed(delay)
    }
}

@SuppressLint("ViewConstructor")
internal class BarFaceView(context: Context, private val badge: Boolean = false) : View(context) {
    private val prefs = Prefs(context)
    private val eyes = BarEyes(prefs)
    private val motion = EyeMotion(this, prefs)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density
    private var until = 0L
    private var look = 0f
    var mood = Island.EyeMood.NORMAL
        private set

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun preview(value: Island.EyeMood, glance: Boolean = false) {
        mood = value
        look = if (glance) -1f else 0f
        until = SystemClock.uptimeMillis() + 4000
        invalidate()
        postInvalidateDelayed(4010)
    }

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        val h = min(width / 3.75f, height * if (badge) 0.92f else 0.56f)
        val w = 3.4f * h
        val r = h / 2
        if (!badge) {
            p.color = Color.rgb(16, 34, 55)
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 22 * d, 22 * d, p)
        }
        p.color = Color.rgb(5, 10, 19)
        canvas.drawRoundRect(x - w / 2, y - r, x + w / 2, y + r, r, r, p)
        p.color = Color.rgb(23, 34, 50)
        canvas.drawCircle(x, y, h * 0.27f, p)
        p.color = Color.rgb(6, 9, 15)
        canvas.drawCircle(x, y, h * 0.15f, p)
        val active = SystemClock.uptimeMillis() < until
        if (!active) mood = Island.EyeMood.NORMAL
        motion.sample()
        if (active && mood.animated && !prefs.calm && isShown) postInvalidateDelayed(32)
        eyes.draw(canvas, x, y, w, h, h * 0.625f, motion.lid,
            if (active && look != 0f) look else motion.gaze, mood, calibrated = !badge)
    }
}

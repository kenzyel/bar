package id.bar.island

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.view.ViewOutlineProvider

// Finger and island, one gesture each
@SuppressLint("ViewConstructor")
class GestureShot(context: Context, private val kind: String) : View(context) {
    private val d = resources.displayMetrics.density
    private val night = Wall.night(context)
    private val prefs = Prefs(context)
    private val face = BarEyes(prefs)
    private val motion = EyeMotion(this, prefs)
    private val tip = TourArt.CYAN
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, 16 * d)
        }
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(c: Canvas) {
        c.drawColor(TourArt.PLATE)
        motion.sample()
        // Drawn for 96 units of height
        val k = height / 96f
        val cx = width / (2 * k)
        c.save()
        c.scale(k, k)
        when (kind) {
            TAP -> {
                island(c, cx, 45f, 26f)
                line.shader = null
                for (i in 1..2) { line.color = tone(150 - 55 * i); line.strokeWidth = 1.6f; c.drawCircle(cx, 36f, 13f + 7 * i, line) }
                finger(c, cx, 36f)
            }
            DOWN -> {
                dashed(c, cx, 62f, 62f)
                island(c, cx, 45f, 26f)
                trail(c, cx, 24f, cx, 58f)
                finger(c, cx, 58f)
            }
            UP -> {
                island(c, cx, 62f, 54f)
                trail(c, cx, 84f, cx, 50f)
                finger(c, cx, 50f)
            }
            HOLD -> {
                island(c, cx, 45f, 26f)
                p.color = Color.BLACK
                for (i in -1..1) c.drawCircle(cx + i * 30, 74f, 9f, p)
                line.shader = null
                line.color = tip
                line.strokeWidth = 2.4f
                c.drawArc(cx - 19, 17f, cx + 19, 55f, -90f, 270f, false, line)
                finger(c, cx, 36f)
            }
            SIDE -> {
                island(c, cx, 52f, 26f)
                p.color = tone(120)
                for (i in -1..1) c.drawCircle(cx + i * 11, 74f, if (i == 1) 3.6f else 2.4f, p)
                trail(c, cx - 34, 36f, cx + 26, 36f)
                finger(c, cx + 26, 36f)
            }
            else -> {
                // Bar quick tile
                p.color = Color.BLACK
                c.drawRoundRect(cx - 46, 24f, cx + 46, 66f, 14f, 14f, p)
                face.draw(c, cx - 10f, 45f, 70f, 27f, 9f, motion.lid, motion.gaze, calibrated = false)
                finger(c, cx + 24, 52f)
            }
        }
        c.restore()
    }

    private fun tone(a: Int) = Color.argb(a, Color.red(tip), Color.green(tip), Color.blue(tip))

    private fun island(c: Canvas, cx: Float, half: Float, tall: Float) {
        p.color = Color.BLACK
        val r = minOf(tall / 2, 18f)
        c.drawRoundRect(cx - half, 9f, cx + half, 9 + tall, r, r, p)
        p.color = Color.rgb(44, 44, 52)
        c.drawCircle(cx, 22f, 5f, p)
        face.draw(c, cx, 22f, minOf(90f, half * 2), 26f, 10f, motion.lid, motion.gaze, calibrated = false)
    }

    // Where the panel will be
    private fun dashed(c: Canvas, cx: Float, half: Float, tall: Float) {
        line.shader = null
        line.color = tone(140)
        line.strokeWidth = 1.6f
        line.pathEffect = DashPathEffect(floatArrayOf(4f, 5f), 0f)
        c.drawRoundRect(cx - half, 9f, cx + half, 9 + tall, 18f, 18f, line)
        line.pathEffect = null
    }

    // Fades out behind the finger
    private fun trail(c: Canvas, x: Float, y: Float, toX: Float, toY: Float) {
        line.strokeWidth = 16f
        line.color = tip
        line.shader = LinearGradient(x, y, toX, toY, tone(0), tone(120), Shader.TileMode.CLAMP)
        c.drawLine(x, y, toX, toY, line)
    }

    private fun finger(c: Canvas, x: Float, y: Float) {
        p.color = if (night) Color.rgb(12, 12, 14) else Color.WHITE
        c.drawCircle(x, y, 12.5f, p)
        p.color = tip
        c.drawCircle(x, y, 10.5f, p)
    }

    companion object {
        const val TAP = "tap"
        const val DOWN = "down"
        const val UP = "up"
        const val HOLD = "hold"
        const val SIDE = "side"
        const val TILE = "tile"
    }
}

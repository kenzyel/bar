package id.bar.island.scene

import android.graphics.Canvas
import android.graphics.RectF
import android.media.AudioManager
import id.bar.island.Icon
import id.bar.island.Pace
import id.bar.island.Quick
import id.bar.island.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// One square on the controls page
class Knob(val icon: () -> Icon, val label: () -> Int, val on: () -> Boolean = { false }, val shows: () -> Boolean = { true }, val run: () -> Unit)

// Controls: volume on top, switches below
class QuickScene(host: Host, private val quick: Quick, private val tiles: List<Knob>) : TabScene(host) {
    override val id = "quick"
    override val priority = 20

    private val words = HashMap<Int, String>()
    private var shown: List<Knob> = emptyList()
    private var page = 0
    private val next = Knob({ Icon.Next }, { R.string.bar_more }) {
        page++
    }
    private var cols = 4
    private var rows = 2
    private val track = RectF()
    private var pulling = false
    private var held = 0f
    private var eased = -1f
    private var percent = -1
    private var amount = ""

    private fun word(id: Int) = words.getOrPut(id) { host.ctx.getString(id) }
    private val level get() = quick.volume.toFloat() / quick.steps
    private val slides get() = !quick.fixed

    override fun seen(on: Boolean) {
        quick.watch(on)
        if (!on) { page = 0; pulling = false; eased = -1f }
    }

    override fun pace(panel: Boolean) = if (panel && slides && eased >= 0f && abs(eased - goal()) > 0.002f) Pace.Second else Pace.Still
    override fun due(panel: Boolean) = 16L
    private fun goal() = if (pulling) held else level

    // Wide words need wider tiles
    private fun plan(w: Float) {
        val all = tiles.filter { it.shows() }
        var wide = 0f
        for (t in all) wide = max(wide, ui.wide(word(t.label()), ui.tile))
        // A short label must not shrink the target below the standard tap size.
        cols = when {
            w >= ui.dp(440f) -> 6
            (w - ui.s8 * 3) / 4 >= max(ui.tap, wide + ui.s8) -> 4
            (w - ui.s8 * 2) / 3 >= ui.tap -> 3
            else -> 2
        }
        val room = host.room - top - if (slides) ui.dp(SLIDER_DP) + ui.s12 else 0f
        rows = ((room + ui.s8) / (ui.dp(TILE_DP) + ui.s8)).toInt().coerceIn(1, if (cols == 6) 1 else if (cols == 4) 2 else 3)
        val capacity = cols * rows
        shown = if (all.size > capacity) {
            val perPage = capacity - 1
            page %= (all.size + perPage - 1) / perPage
            all.drop(page * perPage).take(perPage) + next
        } else {
            page = 0
            all
        }
        rows = (shown.size + cols - 1) / cols
    }

    override fun panelHeight(w: Float): Float {
        plan(w)
        return top + (if (slides) ui.dp(SLIDER_DP) + ui.s12 else 0f) + rows * (ui.dp(TILE_DP) + ui.s8) - ui.s8
    }

    override fun drawPanel(c: Canvas, r: RectF, a: Float) {
        taps.clear()
        var y = head(c, r, Icon.Sliders, word(R.string.tab_quick), "", a)
        if (slides) { slider(c, r, y, a); y += ui.dp(SLIDER_DP) + ui.s12 }
        val w = (r.width() - ui.s8 * (cols - 1)) / cols
        for (i in shown.indices) {
            val x = r.left + i % cols * (w + ui.s8)
            val t = y + i / cols * (ui.dp(TILE_DP) + ui.s8)
            tile(c, taps.add(i, x, t, x + w, t + ui.dp(TILE_DP)), shown[i], a)
        }
    }

    private fun tile(c: Canvas, b: RectF, t: Knob, a: Float) {
        val on = t.on()
        ui.fill(c, b, ui.radiusRow, if (on) ui.ink else ui.fill, a)
        ui.icon(c, t.icon(), b.centerX(), b.top + ui.dp(22f), ui.dp(20f), if (on) ui.surface else ui.ink, a)
        ui.centered(c, word(t.label()), if (on) ui.tileDark else ui.tile, b.centerX(), b.bottom - ui.dp(15f), b.width() - ui.s4, a)
    }

    // The whole bar answers the finger
    private fun slider(c: Canvas, r: RectF, y: Float, a: Float) {
        track.set(r.left, y, r.right, y + ui.dp(SLIDER_DP))
        val goal = goal()
        eased = if (eased < 0f || pulling) goal else eased + (goal - eased) * 0.3f
        ui.fill(c, track, ui.radiusRow, ui.fill, a)
        c.save()
        tmp.set(track.left, track.top, track.left + track.width() * eased, track.bottom)
        c.clipRect(tmp)
        ui.fill(c, track, ui.radiusRow, ui.fillStrong, a)
        c.restore()
        val cy = track.centerY()
        ui.icon(c, if (goal <= 0f) Icon.Mute else Icon.Volume, track.left + ui.dp(22f), cy, ui.dp(18f), ui.ink, a)
        ui.text(c, word(R.string.volume), ui.label, track.left + ui.dp(42f), ui.baseline(ui.label, cy), track.width() / 2, a)
        val p = (goal * 100).roundToInt()
        if (p != percent) { percent = p; amount = "$p%" }
        ui.textEnd(c, amount, ui.label, track.right - ui.s16, ui.baseline(ui.label, cy), a)
    }

    override fun grab(x: Float, y: Float): Boolean {
        if (!slides || !track.contains(x, y)) return false
        pulling = true
        from = x
        base = level
        held = base
        return true
    }
    private var from = 0f
    private var base = 0f

    override fun drag(x: Float) {
        held = min(1f, max(0f, base + (x - from) / track.width()))
        if (quick.volume(held)) host.tick()
    }

    // A lifted finger keeps what it set
    override fun drop(keep: Boolean) {
        if (!keep) quick.volume(base)
        pulling = false
    }

    override fun tap(x: Float, y: Float): Boolean {
        if (slides && track.contains(x, y)) {
            host.haptic()
            quick.volume((x - track.left) / track.width())
            host.refresh()
            return true
        }
        return super.tap(x, y)
    }

    override fun hit(id: Int) { shown.getOrNull(id)?.run?.invoke() }

    override fun describe() = word(R.string.tab_quick)

    private companion object {
        const val SLIDER_DP = 44f
        const val TILE_DP = 62f
    }
}

package id.bar.island.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import id.bar.island.*

private val recordingRed = Color.rgb(255, 78, 70)

class RecorderScene(host: Host, live: Live, private val screen: Boolean) : LiveScene(host, live,
    if (screen) LiveKind.ScreenRecord else LiveKind.AudioRecord) {
    override val id = if (screen) "screenRecord" else "audioRecord"
    override val tabIcon = if (screen) Icon.Video else Icon.Volume
    override val tabName = if (screen) R.string.rec_screen else R.string.rec_voice
    override val priority = if (screen) 58 else 57
    override fun pace(panel: Boolean) = if (item()?.recording?.paused == false) Pace.Second else Pace.Still
    override fun wing() = clockWing() + ui.s8
    override fun panelHeight(w: Float) = ui.dp(40f) + if (item()?.actions.isNullOrEmpty()) 0f else ui.s12 + ui.btnH

    override fun drawCompact(c: Canvas, left: RectF, right: RectF, a: Float) {
        val it = item() ?: return
        val pause = it.recording?.paused == true
        ui.icon(c, if (pause) Icon.Pause else tabIcon, left.centerX(), left.centerY(), left.height(), recordingRed, a)
        if (it.recording != null) tailRecord(c, right, a, ui.clock(elapsed(it)))
    }

    private fun tailRecord(c: Canvas, r: RectF, a: Float, time: String) =
        ui.textEnd(c, time, ui.compact, r.right, ui.baseline(ui.compact, r.centerY()), a)

    override fun drawPanel(c: Canvas, r: RectF, a: Float) {
        val it = begin() ?: return
        val maskedEntry = masked(it)
        val title = if (maskedEntry) it.title else host.ctx.getString(tabName)
        val info = when {
            maskedEntry -> ""
            it.actions.isEmpty() -> host.ctx.getString(R.string.rec_native)
            it.recording?.paused == true -> host.ctx.getString(R.string.rec_paused)
            else -> host.ctx.getString(R.string.rec_running)
        }
        val x = r.left + ui.dp(48f)
        val cy = r.top + ui.dp(20f)
        if (it.icon != null) {
            tmp.set(r.left, r.top, r.left + ui.dp(36f), r.top + ui.dp(36f))
            icon(c, it, tmp, a)
        } else {
            ui.dot(c, r.left + ui.dp(18f), cy, ui.dp(18f), recordingRed, a * 0.16f)
            ui.icon(c, tabIcon, r.left + ui.dp(18f), cy, ui.dp(21f), recordingRed, a)
        }
        val y = if (maskedEntry) ui.baseline(ui.title, cy) else r.top + ui.dp(16f)
        val stamp = if (maskedEntry) "" else ui.clock(elapsed(it))
        ui.text(c, title, ui.title, x, y, r.right - x - ui.wide(stamp, ui.label) - ui.s8, a)
        if (!maskedEntry) {
            ui.textEnd(c, stamp, ui.label, r.right, y, a)
            ui.text(c, info, ui.body, x, r.top + ui.dp(34f), r.right - x, a)
        }
        buttons(c, r, r.top + ui.dp(40f) + ui.s12, it, 2, a)
    }

    override fun tap(x: Float, y: Float): Boolean {
        // A notification can replace Pause with Resume between a draw and a tap.
        val it = drawn ?: return false
        if (it !== item()) return true
        if (host.locked) { host.unlock(); return true }
        if (it.actions.isEmpty() && it.intent == null) {
            val shown = Access.instance?.performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) == true
            if (!shown) android.widget.Toast.makeText(host.ctx, R.string.rec_native, android.widget.Toast.LENGTH_SHORT).show()
            host.collapse()
            return true
        }
        return super.tap(x, y)
    }

    override fun describe() = item()?.let { host.ctx.getString(tabName) + if (masked(it)) "" else " " + ui.clock(elapsed(it)) }.orEmpty()
}

// In-app memos have no third-party notification. Their recorder is already owned by Bar.
class MemoScene(host: Host, private val memo: BarVoiceMemo, private val prefs: Prefs,
                private val hint: (Int) -> Unit) : Scene(host) {
    override val id = "barMemo"
    override val tabIcon = Icon.Volume
    override val tabName = R.string.rec_memo
    override val priority = 56
    override val personal = true
    private val taps = Taps()
    override fun live() = memo.recording && prefs.bool("act.record", true)
    override fun wing() = ui.dp(76f)
    override fun pace(panel: Boolean) = if (memo.clock?.paused == false) Pace.Second else Pace.Still
    override fun due(panel: Boolean) = Beat.up(memo.clock?.elapsed() ?: 0L)
    override fun drawCompact(c: Canvas, left: RectF, right: RectF, a: Float) {
        val clock = memo.clock ?: return
        ui.icon(c, if (clock.paused) Icon.Pause else tabIcon, left.centerX(), left.centerY(), left.height(), recordingRed, a)
        ui.textEnd(c, ui.clock(clock.elapsed()), ui.compact, right.right, ui.baseline(ui.compact, right.centerY()), a)
    }
    override fun panelHeight(w: Float) = ui.dp(40f) + ui.btnH
    override fun drawPanel(c: Canvas, r: RectF, a: Float) {
        val clock = memo.clock ?: return
        taps.clear()
        ui.text(c, host.ctx.getString(tabName), ui.title, r.left, r.top + ui.dp(20f), r.width() - ui.dp(76f), a)
        ui.textEnd(c, ui.clock(clock.elapsed()), ui.label, r.right, r.top + ui.dp(20f), a)
        val y = r.top + ui.dp(40f)
        ui.button(c, taps.slot(ui, 0, r, y, 0, 2), host.ctx.getString(if (clock.paused) R.string.rec_resume else R.string.rec_pause), a, false)
        ui.button(c, taps.slot(ui, 1, r, y, 1, 2), host.ctx.getString(R.string.rec_done), a, true)
    }
    override fun tap(x: Float, y: Float): Boolean {
        if (!live() || host.locked) return false
        when (taps.at(ui, x, y)) {
            0 -> if (!memo.pauseOrResume()) hint(R.string.bar_memo_failed)
            1 -> { hint(memo.stop()); host.collapse() }
            else -> return false
        }
        return true
    }
    override fun describe() = host.ctx.getString(tabName)
}

package id.bar.island

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import java.time.Duration
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "in-rID-w390dp-h844dp-port-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class BarControlsTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val p get() = Prefs(ctx)
    @Before fun prepare() {
        p.set("tour.done", true)
        p.lyricsOnline = false
        p.motion = "min"
        p.set("update.notify", false)
    }
    private fun idle(ms: Long = 340) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun <T : Activity> page(cl: Class<T>, mode: String = "", act: T.() -> Unit) {
        val i = Intent(ctx, cl).putExtra(Section.MODE, mode).putExtra(BarSettingsActivity.MODE, mode)
        val c = Robolectric.buildActivity(cl, i).setup()
        try { idle(30); c.get().act() } finally { c.pause().stop().destroy() }
    }
    private fun tree(v: View): List<View> = listOf(v) +
        if (v is ViewGroup) (0 until v.childCount).flatMap { tree(v.getChildAt(it)) } else emptyList()
    private fun Activity.view(key: String) = requireNotNull(window.decorView.findViewWithTag<View>(key)) { "Missing $key" }
    private fun Activity.hit(key: String) { val row = view(key); assertTrue(key, row.isEnabled && row.performClick()); idle() }
    private fun Activity.flip(key: String, default: Boolean = true, store: String = key) {
        val old = p.bool(store, default)
        hit(key)
        assertEquals(key, !old, p.bool(store, default))
        hit(key)
        assertEquals(key, old, p.bool(store, default))
    }
    private fun Activity.choose(key: String, index: Int) {
        hit(key)
        val dlg = ShadowDialog.getLatestDialog() as AlertDialog
        assertTrue(dlg.isShowing)
        val list = dlg.listView
        list.performItemClick(list.getChildAt(index - list.firstVisiblePosition), index, list.adapter.getItemId(index))
        idle()
    }
    private fun gesture(v: View, x: Float, y: Float, dx: Float, dy: Float, duration: Long = 130, cancel: Boolean = false) {
        val start = SystemClock.uptimeMillis()
        fun event(action: Int, x1: Float, y1: Float, dt: Long) {
            val ev = MotionEvent.obtain(start, start+dt, action, x1, y1, 0)
            try { v.dispatchTouchEvent(ev) } finally { ev.recycle() }
        }
        event(MotionEvent.ACTION_DOWN, x, y, 0)
        event(MotionEvent.ACTION_MOVE, x + dx, y + dy, duration / 2)
        event(if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, x + dx, y + dy, duration)
        idle()
    }

    @Test fun everyMainMenuRoutesToItsPage() = page(MainActivity::class.java) {
        val modes = listOf("look", "island", "tabs", "music", "messages", "activities", "reminders", "productivity", "laptop", "connect", "guide", "grants", "general", "about", "eyes", "auto", "sidebar", "sim", "hub")
        for ((spot, mode) in Spot.entries.take(19).zip(modes)) {
            if (spot == Spot.Links || spot == Spot.About) continue
            hit(spot.name)
            val started = shadowOf(this).nextStartedActivity
            val cl = when(mode) {
                "look","guide","grants","general","about" -> Pane::class.java
                "eyes","auto","sidebar","sim","hub" -> BarSettingsActivity::class.java
                else -> Section::class.java
            }
            assertEquals(spot.name, cl.name, started.component?.className)
            assertEquals(spot.name, mode, started.getStringExtra(if (cl == BarSettingsActivity::class.java) BarSettingsActivity.MODE else Section.MODE))
        }
    }
    @Test fun eyesAndHome() = page(BarSettingsActivity::class.java, "eyes") {
        flip("look.eyes")
        for (k in listOf("fps", "timer", "prayer", "notes")) flip("bar.home_$k")
        for ((k, value) in mapOf("eye_scale" to 150, "eye_offset_x" to 20, "eye_offset_y" to 10, "eye_gap" to 80, "panel_extra_dp" to 108)) {
            (view("bar.$k") as SeekBar).apply { progress = max }
            assertEquals(k, value, p.int("bar.$k", -1))
        }
        hit("bar.eyes_happy")
        assertEquals(Island.EyeMood.HAPPY, (view("bar.preview") as BarFaceView).mood)
        hit("bar.eyes_reset")
        assertEquals(100, p.int("bar.eye_scale", -1))
        assertEquals(36, p.int("bar.panel_extra_dp", -1))
    }
    @Test fun offlineSimulator() = page(BarSettingsActivity::class.java, "sim") {
        val face = view("bar.preview") as BarFaceView
        hit("bar.sim_charge")
        assertEquals(Island.EyeMood.CHARGING, face.mood)
        hit("bar.sim_timer")
        assertEquals(Island.EyeMood.TIMER_DONE, face.mood)
        hit("bar.sim_message")
        assertEquals(View.VISIBLE, view("bar.test_message").visibility)
        assertEquals(Island.EyeMood.NORMAL, face.mood)
    }
    @Test fun automation() = page(BarSettingsActivity::class.java, "auto") {
        flip("bar.notif_popup")
        flip("bar.lock_privacy")
        flip("bar.history", false)
        flip("bar.quiet_on", false)
        flip("bar.gesture_haptic")
        choose("bar.quiet_start", 19)
        assertEquals(19, p.int("bar.quiet_start", -1))
        choose("bar.quiet_end", 7)
        assertEquals(7, p.int("bar.quiet_end", -1))
        choose("bar.charge_limit", 3)
        assertEquals(90, p.int("bar.charge_limit", -1))
        choose("bar.profile", 3)
        assertEquals("tidur", BarQuietHours.activeProfile(p))
        assertFalse(p.bool("bar.notif_popup", true))
        choose("bar.gesture_hold", 2)
        assertEquals("sleep", p.str("bar.gesture_hold", ""))
    }
    @Test fun sidebarSettings() = page(BarSettingsActivity::class.java, "sidebar") {
        flip("bar.sidebar_on", false)
        choose("bar.sidebar_side", 1)
        assertEquals("left", p.str("bar.sidebar_side", ""))
        (view("bar.sidebar_reach") as SeekBar).apply { progress = max }
        assertEquals(72, p.int("bar.sidebar_reach", -1))
        hit("bar.dock")
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
        ShadowDialog.getLatestDialog().dismiss()
    }
    @Test fun sidebarBothDirectionsCancellationAndVerticalMotion() {
        ShadowSettings.setCanDrawOverlays(true)
        p.set("bar.sidebar_on", true)
        var calls = 0
        val side = BarSidebar(ctx, p, BarAppDock(ctx), { calls++ }, { false }, {})
        try {
            for (left in listOf(false, true)) {
                val edge = if (left) "left" else "right"
                p.set("bar.sidebar_side", edge)
                p.set("bar.sidebar_y", 0)
                side.sync()
                idle()
                val v = side.handleView!!
                assertEquals(44, v.layoutParams.width)
                val dx = if (left) 140f else -140f
                gesture(v, 22f, 30f, dx, 58f)
                assertNotNull(side.panelView)
                assertEquals(edge, p.str("bar.sidebar_side", ""))
                side.panelView!!.findViewWithTag<View>("bar.side.record").performClick()
                assertNull(side.panelView)
                gesture(v, 22f, 30f, dx, 0f, cancel = true)
                assertNull(side.panelView)
                gesture(v, 22f, 30f, 2f, 60f)
                assertNull(side.panelView)
                assertEquals(60, p.int("bar.sidebar_y", 0))
                gesture(v, 20f, 20f, 0f, 1f)
                assertNotNull(side.panelView)
                side.closePanel()
            }
            assertEquals(2, calls)
        } finally { side.detach() }
    }
    @Test fun practiceInPageDoesNotCompleteLiveLesson() = page(Practice::class.java) {
        hit("practice.demo")
        val v = view("practice.surface")
        gesture(v, 150f, 140f, 0f, 0f)
        gesture(v, 150f, 140f, -100f, 0f)
        gesture(v, 150f, 140f, 0f, -92f)
        gesture(v, 150f, 140f, 0f, 0f, duration = 620)
        assertTrue(tree(window.decorView).filterIsInstance<TextView>().any { it.text == getString(R.string.practice_end) })
        assertEquals(0, p.int(Lesson.SEEN, 0))
    }
    @Test fun appearance() = page(Pane::class.java, "look") {
        flip("look.idle.eyes", store = "look.eyes")
        hit("look.idle/hide")
        assertEquals("hide", p.idleShape)
        hit("look.idle/pill")
        assertEquals("pill", p.idleShape)
        hit("look.panel/floating")
        assertEquals("floating", p.panelStyle)
        hit("look.material/frost")
        assertEquals("frost", p.material)
        hit("look.motion/1")
        assertEquals("smooth", p.motion)
    }
    @Test fun position() = page(Section::class.java, "island") {
        hit("anchor/1")
        assertEquals("center", p.anchor)
        val old = p.hideLandscape
        hit("hide.landscape")
        assertEquals(!old, p.hideLandscape)
        hit("cal")
        assertEquals("calibrate", shadowOf(this).nextStartedActivity.getStringExtra(Section.MODE))
    }
    @Test fun tabsAndOrder() = page(Section::class.java, "tabs") {
        for (tab in Tab.entries.drop(1)) {
            val old = Tab.on(p, tab)
            hit("tab." + tab.id)
            assertEquals(tab.name, !old, Tab.on(p, tab))
            hit("tab." + tab.id)
            assertEquals(tab.name, old, Tab.on(p, tab))
        }
        hit("music1")
        assertEquals(Tab.Music, Tab.order(p)[2])
        hit("practice.hold")
        assertEquals("hold", shadowOf(this).nextStartedActivity.getStringExtra("gesture"))
    }
    @Test fun music() = page(Section::class.java, "music") {
        flip("bar.music_eyes")
        flip("lyrics.online", false)
        flip("lyrics")
        flip("music")
        hit("lock")
        assertEquals("lyrics", shadowOf(this).nextStartedActivity.getStringExtra(Section.MODE))
    }
    @Test fun messages() = page(Section::class.java, "messages") {
        flip("otp", store = "otp.island")
        flip("notifs.content")
        flip("notifs")
        hit("apps")
        assertEquals(Apps::class.java.name, shadowOf(this).nextStartedActivity.component?.className)
    }
    @Test fun activityTypes() = page(Section::class.java, "activities") {
        for ((_, rows) in Section.ACTS) for ((key, _, _, _) in rows) flip(key)
    }
    @Test fun reminders() {
        p.set("pray.city", "Jakarta")
        page(Section::class.java, "reminders") {
            for (key in listOf("drink", "stretch", "eyes", "pray")) flip(key, false)
        }
    }
    @Test fun productivity() = page(Section::class.java, "productivity") {
        for (mode in listOf("notes", "shelf")) {
            hit(mode)
            assertEquals(mode, shadowOf(this).nextStartedActivity.getStringExtra(Items.MODE))
        }
    }
    @Test fun guide() = page(Pane::class.java, "guide") {
        for ((tag, cls) in listOf("tour" to Tour::class.java, "practice" to Practice::class.java, "check" to Check::class.java)) {
            hit(tag)
            assertEquals(cls.name, shadowOf(this).nextStartedActivity.component?.className)
        }
        hit("news")
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
        ShadowDialog.getLatestDialog().dismiss()
    }
    @Test fun general() = page(Pane::class.java, "general") {
        for ((tag, action) in listOf("export" to Intent.ACTION_CREATE_DOCUMENT, "import" to Intent.ACTION_OPEN_DOCUMENT)) {
            hit(tag)
            assertEquals(action, shadowOf(this).nextStartedActivity.action)
        }
    }
    @Test fun guideSupport() = page(Pane::class.java, "guide") {
        hit("reads")
        assertEquals(Reads::class.java.name, shadowOf(this).nextStartedActivity.component?.className)
        hit("feedback")
        assertEquals("feedback", shadowOf(this).nextStartedActivity.getStringExtra(Section.MODE))
        val chooser = Feedback.chooser("sample", "Bar")
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val inner = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SENDTO, inner.action)
        assertEquals("mailto:sandifadel739@gmail.com", inner.dataString)
        assertEquals(listOf("sandifadel739@gmail.com"), inner.getStringArrayExtra(Intent.EXTRA_EMAIL)?.toList())
    }
    @Test fun permissionList() = page(Pane::class.java, "grants") {
        for (grant in Grants.all(this)) assertNotNull(view(grant.id))
    }
    @Test fun snippets() = page(BarSettingsActivity::class.java, "sidebar") {
        hit("bar.snips")
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        val d = ShadowDialog.getLatestDialog() as AlertDialog
        val inputs = tree(d.window!!.decorView).filterIsInstance<EditText>()
        inputs.first().setText("Demo")
        inputs.last().setText("Test value")
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        assertEquals("Demo" to "Test value", BarSnippets(this).list().single())
    }
    private fun active(block: (Listener) -> Unit) {
        ShadowSettings.setCanDrawOverlays(true)
        val controller = Robolectric.buildService(Listener::class.java).create()
        try {
            val service = controller.get()
            service.onListenerConnected()
            idle()
            block(service)
        } finally { controller.destroy() }
    }
    @Test fun connectionForms() = active {
        page(Section::class.java, "laptop") {
            assertNotNull(view("pc.steps"))
            assertTrue(tree(window.decorView).any { it is EditText } || window.decorView.findViewWithTag<View>("pc.code") != null)
        }
    }
    @Test fun hubAndShare() = active { service ->
        page(BarSettingsActivity::class.java, "hub") {
            choose("bar.sleep", 0)
            assertEquals(15, service.remainingSleep())
            tree(window.decorView).filterIsInstance<TextView>().first { it.text == getString(R.string.bar_cancel_sleep) }
                .let { v -> generateSequence<View>(v) { it.parent as? View }.first { it.isClickable }.performClick() }
            assertEquals(0, service.remainingSleep())
            hit("bar.memo")
            assertFalse(service.recordingMemo)
        }
    }
    @Test fun cameraCalibration() = page(Pane::class.java, "calibrate") {
        val slider = tree(view("cal.y")).filterIsInstance<SeekBar>().single()
        val old = slider.progress
        slider.onKeyDown(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, android.view.KeyEvent(0, android.view.KeyEvent.KEYCODE_DPAD_RIGHT))
        assertNotEquals(old, slider.progress)
        assertTrue(p.sp.all.keys.any { it.startsWith("cal.y") })
    }
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test fun entirePillTapsAndWakesAfterUnlock() = active { service ->
        p.cameraTap = false
        p.idleShape = "pill"
        service.prefsChanged()
        idle()
        val bar = service.island!!
        val zone = android.graphics.RectF(bar.scr.rest)
        val lp = bar.layoutParams as android.view.WindowManager.LayoutParams
        assertEquals(0, lp.flags and android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        assertTrue(lp.x <= zone.left && lp.x + lp.width >= zone.right)
        assertTrue(lp.y <= zone.top && lp.y + lp.height >= zone.bottom)
        fun tap(x: Float, y: Float) {
            val t = SystemClock.uptimeMillis()
            for (a in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(t,t,a,x,y,0)
                try { assertTrue("tap $x,$y", bar.onTouchEvent(event)) } finally { event.recycle() }
            }
            idle()
            assertTrue("panel at $x,$y", bar.panelUp)
            bar.collapse()
            idle()
        }
        for (x in listOf(zone.left + 1, zone.centerX(), zone.right - 1))
            for (y in listOf(zone.top + 1, zone.centerY(), zone.bottom - 1)) tap(x, y)
        repeat(2) {
            ctx.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
            idle()
            assertTrue(bar.displayAsleep)
            assertEquals(View.INVISIBLE, bar.visibility)
            ctx.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
            ctx.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
            idle(1700)
            assertFalse(bar.displayAsleep)
            assertEquals(View.VISIBLE, bar.visibility)
            tap(zone.right - 2, zone.centerY())
        }
    }

    @Test fun musicPanelClosesWithShortBatchedSwipe() = active { service ->
        p.motion = "spring"
        p.lowPower = Power.OFF
        service.prefsChanged()
        val bar = service.island!!
        bar.expand(bar.music)
        idle(650)
        assertTrue(bar.panelUp)
        val t = SystemClock.uptimeMillis()
        for (a in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val up = a == MotionEvent.ACTION_UP
            val e = MotionEvent.obtain(t, t + if (up) 140L else 0L, a, bar.scr.rest.centerX() + if (up) 13 else 0,
                bar.panelEnd / 2 - if (up) 24 else 0, 0)
            try { assertTrue(bar.onTouchEvent(e)) } finally { e.recycle() }
        }
        idle(500)
        assertFalse(bar.panelUp)
    }

    @Test fun sidebarGridAllAppsAndLock() {
        ShadowSettings.setCanDrawOverlays(true)
        p.set("bar.sidebar_on", true)
        p.set("bar.sidebar_cols", 3)
        p.set("bar.sidebar_rows", 1)
        p.set("bar.sidebar_color", android.graphics.Color.MAGENTA)
        val side = BarSidebar(ctx, p, BarAppDock(ctx), {}, { false }, {})
        try {
            side.sync()
            idle()
            side.handleView!!.performClick()
            idle()
            val panel = side.panelView!!
            assertEquals(286, panel.layoutParams.width)
            assertEquals(98, panel.layoutParams.height)
            assertTrue(panel.findViewWithTag<View>("bar.side.all").performClick())
            idle()
            assertEquals(3, side.panelView!!.findViewWithTag<android.widget.GridView>("bar.side.apps").numColumns)
            side.panelView!!.findViewWithTag<View>("bar.side.back").performClick()
            idle()
            side.panelView!!.findViewWithTag<View>("bar.side.lock").performClick()
            idle()
            assertNull(side.panelView)
            assertTrue(shadowOf(ctx).nextStartedActivity.action.orEmpty().contains("ACCESSIBILITY"))
        } finally { side.detach() }
    }

    @Test fun pickerCanApplyAndCancelEachColor() {
        for ((mode, key) in listOf("eyes" to "bar.eye_color", "sidebar" to "bar.sidebar_color")) {
            page(BarSettingsActivity::class.java, mode) {
                hit(key)
                val d = ShadowDialog.getLatestDialog()
                val root = d.window!!.decorView
                tree(root).first { it.contentDescription == "#FB7185" }.performClick()
                idle()
                val color = p.int(key, 0)
                assertNotEquals(0, color)
                assertNotEquals(android.graphics.Color.rgb(56, 189, 248), color)
                tree(root).filterIsInstance<TextView>().first { it.text == getString(R.string.pick_done) }.performClick()
                idle()
                assertEquals(color, p.int(key, 0))
                hit(key)
                val cancel = ShadowDialog.getLatestDialog()
                tree(cancel.window!!.decorView).first { it.contentDescription == "#34D399" }.performClick()
                idle()
                assertNotEquals(color, p.int(key, 0))
                cancel.cancel()
                idle()
                assertEquals(color, p.int(key, 0))
            }
        }
    }

    @Test fun realBarTouchAndPanelHeight() = active { service ->
        val bar = service.island!!
        val steps = mutableListOf<Step>()
        bar.onStep = { steps.add(it) }
        p.set("bar.panel_extra_dp", 0)
        service.prefsChanged()
        idle()
        val cx = bar.scr.rest.centerX()
        val cy = bar.scr.rest.centerY()
        val surface = android.graphics.Bitmap.createBitmap(390, 844, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(surface)
        fun send(a: Int, x: Float, y: Float) {
            if (a == MotionEvent.ACTION_DOWN) bar.draw(canvas)
            val t = SystemClock.uptimeMillis()
            val e = MotionEvent.obtain(t,t,a,x,y,0)
            try { assertTrue("x=$x y=$y panel=" + bar.panelEnd, bar.onTouchEvent(e)) } finally { e.recycle() }
        }
        send(MotionEvent.ACTION_DOWN, cx, cy)
        send(MotionEvent.ACTION_UP, cx, cy)
        idle()
        assertTrue(bar.panelUp)
        val low = bar.panelEnd
        p.set("bar.panel_extra_dp", 72)
        service.prefsChanged()
        idle()
        assertTrue("Height $low -> " + bar.panelEnd, bar.panelEnd > low)
        val mid = bar.panelEnd / 2f
        send(MotionEvent.ACTION_DOWN, cx, mid)
        send(MotionEvent.ACTION_MOVE, cx - 152f, mid)
        send(MotionEvent.ACTION_UP, cx - 152f, mid)
        idle()
        send(MotionEvent.ACTION_DOWN, cx, cy + 38f)
        send(MotionEvent.ACTION_MOVE, cx, cy - 10f)
        send(MotionEvent.ACTION_UP, cx, cy - 10f)
        idle()
        send(MotionEvent.ACTION_DOWN, cx, cy)
        idle(580)
        send(MotionEvent.ACTION_UP, cx, cy)
        assertEquals(listOf(Step.Open, Step.Page, Step.Close, Step.Menu), steps)
    }
    @Test fun sidebarReactsToLateOverlayPermission() = active { service ->
        p.set("bar.sidebar_on",true)
        ShadowSettings.setCanDrawOverlays(false)
        service.syncBar()
        assertFalse(service.barSidebar.attached)
        ShadowSettings.setCanDrawOverlays(true)
        service.ensureIsland()
        assertTrue(service.barSidebar.attached)
        ShadowSettings.setCanDrawOverlays(false)
        service.ensureIsland()
        assertFalse(service.barSidebar.attached)
    }
}

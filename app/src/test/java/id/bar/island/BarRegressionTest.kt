package id.bar.island

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.Uri
import android.provider.AlarmClock
import id.bar.island.scene.Host
import id.bar.island.scene.Knob
import id.bar.island.scene.QuickScene
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSensor
import android.os.Process
import android.service.notification.StatusBarNotification
import id.bar.island.scene.TimerRow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowSettings
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h780dp-port")
@LooperMode(LooperMode.Mode.PAUSED)
class BarRegressionTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = Prefs(ctx)
    private fun timers() = Timers(prefs, {}, {})
    private fun reminders() = Reminders(ctx, prefs, { _, _, _ -> }, {})

    private fun withListener(block: (Listener) -> Unit) {
        ShadowSettings.setCanDrawOverlays(true)
        prefs.set("lyrics.online", false)
        prefs.set("update.notify", false)
        val controller = Robolectric.buildService(Listener::class.java).create()
        try {
            val service = controller.get()
            service.onListenerConnected()
            requireNotNull(service.island)
            block(service)
        } finally { controller.destroy() }
    }

    @Suppress("DEPRECATION")
    private fun post(service: Listener, text: String = "Sample") {
        val notification = Notification.Builder(ctx, "test")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Test")
            .setContentText(text)
            .setCategory(Notification.CATEGORY_MESSAGE).build()
        val sbn = StatusBarNotification("app.sample", "app.sample", 4, "test", 10005, 10, 0,
            notification, Process.myUserHandle(), System.currentTimeMillis())
        service.onNotificationPosted(sbn, null)
    }

    @Test fun syntheticProximitySwitchWorksWhileRunning() {
        val sensors = shadowOf(ctx.getSystemService(SensorManager::class.java))
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_PROXIMITY))
        withListener { service ->
            fun count() = sensors.listeners.count { it is BarPocketMode }
            assertEquals(0, count())
            prefs.set("bar.pocket_mode", true)
            repeat(2) { service.syncBar() }
            assertEquals(1, count())
            prefs.set("bar.pocket_mode", false)
            service.syncBar()
            assertEquals(0, count())
        }
    }

    @Test fun quietAppDoesNotProduceMessageCardHistory() = withListener {
        val profiles = BarProfiles(ctx)
        prefs.set("bar.history", true)
        profiles.setMode("app.sample", "focus")
        post(it, "Quiet")
        assertTrue(BarNotifLog(ctx).recent().isEmpty())
        profiles.setMode("app.sample", "normal")
        post(it, "Normal")
        assertEquals("Normal", BarNotifLog(ctx).recent().single().text)
    }

    @Test fun switchingProfilesRestoresOriginalSettings() {
        prefs.set("bar.lock_privacy", false)
        prefs.set("bar.notif_popup", true)
        BarQuietHours.applyProfile(prefs, "kerja")
        BarQuietHours.applyProfile(prefs, "tidur")
        assertFalse(prefs.bool("bar.notif_popup", true))
        assertTrue(prefs.bool("bar.lock_privacy", false))
        BarQuietHours.applyProfile(prefs, "normal")
        assertTrue(prefs.bool("bar.notif_popup", false))
        assertFalse(prefs.bool("bar.lock_privacy", true))
    }

    @Test fun shortcutsMatchInstalledApplication() {
        ctx.resources.getXml(R.xml.shortcuts).use { xml ->
            var count = 0
            while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != org.xmlpull.v1.XmlPullParser.START_TAG || xml.name != "intent") continue
                val ns = "http://schemas.android.com/apk/res/android"
                assertEquals(ctx.packageName, xml.getAttributeValue(ns, "targetPackage"))
                assertEquals(Open::class.java.name, xml.getAttributeValue(ns, "targetClass"))
                count++
            }
            assertEquals(3, count)
        }
    }

    @Test fun noUpstreamUpdateChecks() {
        assertFalse(Update.available)
        assertNull(Update.latest())
    }

    @Test fun snippetsSurviveOverflowAndCanBeRemoved() {
        val store = BarSnippets(ctx)
        assertFalse(store.add("blank", "   "))
        repeat(20) { assertTrue(store.add("Label $it", "Text $it")) }
        assertFalse(store.add("extra", "extra"))
        val last = store.list().last()
        assertEquals("Text 0", last.second)
        store.remove(0, last)
        assertEquals(20, store.list().size)
        store.remove(19, last)
        assertEquals(19, BarSnippets(ctx).list().size)
        assertTrue(store.add("new", "new"))
    }

    @Test fun oldMemosUseOnlyFreeSlotsAndAreNeverSharedAutomatically() {
        val shelf = Shelf(ctx)
        repeat(19) { shelf.addText("sample $it") }
        val dir = File(ctx.filesDir, "shelf")
        File(dir, "memo_1733000000000.m4a").writeText("old")
        File(dir, "memo_1733000000001.m4a").writeText("new")
        File(dir, "memo_1733000000002.m4a").writeText("")
        assertEquals(2, shelf.legacyMemos().size)
        assertEquals(1, shelf.recoverLegacy())
        assertEquals(0, shelf.recoverLegacy())
        assertEquals(19, shelf.all().count { it.isText })
        val entry = Shelf(ctx).all().first()
        assertEquals("memo_1733000000001.m4a", entry.name)
        assertTrue(shelf.there(entry))
        assertEquals("new", File(dir, entry.file!!).readText())
        assertEquals("old", shelf.legacyMemos().single().readText())
    }

    @Test fun unavailableCloudReferenceSurvives() {
        val shelf = Shelf(ctx)
        shelf.addLink("file.txt", "text/plain", Uri.parse("content://sample.cloud/file"),
            42, ShelfItem.OUT, "Computer")
        val item = shelf.all().single()
        assertFalse(shelf.removeIfMissing(item))
        assertEquals(item.id, Shelf(ctx).all().single().id)
    }

    @Test fun smallControlPanelReachesEveryButton() = withListener { service ->
        val host = object : Host by requireNotNull(service.island) {
            override val room = ui.dp(160f)
            override fun refresh() = Unit
            override fun haptic() = Unit
        }
        val ids = mutableSetOf<Int>()
        val scene = QuickScene(host, Quick(ctx) {}, List(9) { i ->
            Knob({ Icon.Torch }, { R.string.k_torch }) { ids.add(i) }
        })
        val ui = host.ui
        val width = ui.dp(156f)
        repeat(5) {
            val h = scene.panelHeight(width)
            scene.drawPanel(android.graphics.Canvas(), android.graphics.RectF(0f, 0f, width, h), 1f)
            for (column in 0..2) scene.tap((column + 0.5f) * width / 3, h - ui.dp(30f))
        }
        assertEquals((0..8).toSet(), ids)
        ids.clear()
        scene.seen(false)
        val wide = ui.dp(456f)
        repeat(2) {
            val h = scene.panelHeight(wide)
            scene.drawPanel(android.graphics.Canvas(), android.graphics.RectF(0f, 0f, wide, h), 1f)
            for (column in 0..5) scene.tap((column + 0.5f) * wide / 6, h - ui.dp(30f))
        }
        assertEquals((0..8).toSet(), ids)
    }

    @Test fun historyIsOptIn() = withListener {
        post(it)
        assertTrue(BarNotifLog(ctx).recent().isEmpty())
    }

    @Test fun visibleMessagesCanBeSavedAndCleared() = withListener {
        prefs.set("bar.history", true)
        post(it)
        assertEquals("Sample", BarNotifLog(ctx).recent().single().text)
        prefs.notifContent = false
        it.prefsChanged()
        prefs.notifContent = true
        assertTrue(BarNotifLog(ctx).recent().isEmpty())
    }

    @Test fun hiddenTextIsNotSaved() = withListener {
        prefs.set("bar.history", true)
        prefs.notifContent = false
        post(it)
        prefs.notifContent = true
        assertTrue(BarNotifLog(ctx).recent().isEmpty())
    }

    @Test fun blockedAppIsNotSaved() = withListener {
        prefs.set("bar.history", true)
        AppFilter.set(prefs, "app.sample", false)
        post(it)
        assertTrue(BarNotifLog(ctx).recent().isEmpty())
    }

    @Test fun expiredRowsRemovedFromStorage() {
        prefs.set("bar.history", true)
        val sp = ctx.getSharedPreferences("bar_notif_log", Context.MODE_PRIVATE)
        sp.edit().putString("log_v1", "app\u001Ftitle\u001Ftext\u001F1").apply()
        assertTrue(BarNotifLog(ctx).recent().isEmpty())
        assertFalse(sp.contains("log_v1"))
    }

    @Test fun deletingAnOldRowDoesNotDeleteANewerMessage() {
        prefs.set("bar.history", true)
        val log = BarNotifLog(ctx)
        log.record("app", "a", "sample")
        val old = log.recent().single()
        log.record("app", "b", "sample")
        log.remove(old)
        assertEquals("b", log.recent().single().title)
    }

    @Test fun masterSwitchDetachesAndReattachesSidebar() = withListener { service ->
        prefs.set("bar.sidebar_on", true)
        service.syncBar()
        assertTrue(service.barSidebar.attached)
        prefs.enabled = false
        service.applyEnabled()
        assertFalse(service.barSidebar.attached)
        assertNull(service.island)
        prefs.enabled = true
        service.applyEnabled()
        assertTrue(service.barSidebar.attached)
    }

    @Test fun homeRowChangesWithoutRestart() = withListener { service ->
        val rows = service.island!!.home.rows
        assertTrue(rows.any { it is TimerRow })
        prefs.set("bar.home_timer", false)
        service.prefsChanged()
        assertFalse(rows.any { it is TimerRow })
        prefs.set("bar.home_timer", true)
        repeat(2) { service.prefsChanged() }
        assertEquals(1, rows.count { it is TimerRow })
    }

    @Test fun alarmTimes() {
        assertEquals(19 to 0, Suruh.alarmTime("alarm jam 7 malam"))
        assertEquals(7 to 30, Suruh.alarmTime("alarm 7:30"))
        assertEquals(0 to 0, Suruh.alarmTime("alarm 12 malam"))
        assertNull(Suruh.alarmTime("alarm 25:70"))
        assertNull(Suruh.alarmTime("alarm"))
        assertNull(Suruh.alarmTime("alarm 18 pm"))
    }

    @Test fun relativeReminderAndMidnight() {
        val now = Calendar.getInstance().apply { set(2026, 11, 24, 10, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        assertEquals(now + 90 * 60_000L to "rapat", Suruh.whenOf("rapat 1 jam 30 menit lagi", now))
        assertEquals(now + 14 * 3_600_000L to "tidur", Suruh.whenOf("tidur jam 12 malam", now))
        assertEquals(now + 30 * 60_000L to "minum", Suruh.whenOf("minum 30 menit lagi", now))
    }

    @Test fun notesRejectOverflowWithoutDiscardingPinnedNote() {
        val n = Notes(ctx)
        repeat(200) { assertTrue(n.add("item $it")) }
        n.pin(n.all().last())
        assertFalse(n.add("extra"))
        assertEquals("item 0", n.all().first().text)
        assertEquals(200, n.all().map { it.at }.distinct().size)
        assertEquals(ctx.getString(R.string.bar_notes_full),
            Suruh(ctx, timers(), n, reminders()).run("catat extra"))
    }

    @Test fun reminderOverflowCannotReplaceExistingSchedule() {
        val next = System.currentTimeMillis() + 300_000
        val rem = reminders()
        repeat(50) { assertTrue(rem.once(next + it * 60000L, "test $it")) }
        val original = Reminders.onces(prefs)
        assertFalse(rem.once(next - 60000, "extra"))
        assertFalse(rem.once(next + 3600000, "extra"))
        assertEquals(original, Reminders.onces(prefs))
    }

    @Test fun restartKeepsStopwatchLaps() {
        val t = timers()
        t.stopwatch()
        repeat(23) { t.lap() }
        val restored = timers()
        assertEquals(23, restored.lapCount)
        assertEquals(20, restored.laps.size)
        restored.stop()
        assertEquals(0, timers().lapCount)
    }

    @Test fun sleepTimerRestoresAndCancels() {
        val t = BarSleepTimer(ctx) {}
        t.start(30)
        t.suspendTimer()
        val restored = BarSleepTimer(ctx) {}
        restored.resume()
        assertEquals(30, restored.remainingMin())
        restored.cancel()
        t.resume()
        assertEquals(0, t.remainingMin())
    }

    @Test fun shelfMemoAndText() {
        val shelf = Shelf(ctx)
        val draft = File(ctx.cacheDir, "memo.m4a")
        draft.writeBytes(byteArrayOf())
        assertFalse(shelf.addMemo(draft))
        draft.writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(shelf.addMemo(draft))
        val memo = Shelf(ctx).all().single()
        assertEquals("audio/mp4", memo.mime)
        assertTrue(shelf.there(memo))
        shelf.remove(memo)
        repeat(2) { shelf.addText("x".repeat(100_001)) }
        assertEquals(1, shelf.all().size)
    }

    @Test fun chargeLimits() {
        val guard = BarChargeGuard(ctx, prefs)
        var n = 0
        for (i in 84..87) guard.onBattery(i, true) { n++ }
        assertEquals(1, n)
        prefs.set("bar.charge_limit", 90)
        guard.onBattery(90, true) { n++ }
        assertEquals(2, n)
        assertEquals(listOf(0, 80, 85, 90), List(4) { guard.cycleLimit() })
    }

    @Test fun selectedCityControlsPrayerDay() {
        val city = Prayer.city("Jayapura")!!
        val now = Instant.parse("2026-12-24T15:30:00Z").toEpochMilli()
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jayapura")).apply { timeInMillis = now }
        assertArrayEquals(Prayer.forDay(cal, city), Prayer.today(city, now))
    }

    @Test fun icalRecurringEvents() {
        val fmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        val tomorrow = LocalDate.now().plusDays(1).atTime(10, 0)
        fun events(extra: String, age: Long = 0) = Ical.parse("BEGIN:VEVENT\nDTSTART:" +
            tomorrow.minusDays(age).format(fmt) + "\nSUMMARY:test\n$extra\nEND:VEVENT").first
        assertTrue(events("STATUS:CANCELLED").isEmpty())
        assertEquals(2, events("RRULE:FREQ=DAILY;COUNT=3\nEXDATE:" + tomorrow.plusDays(1).format(fmt)).size)
        assertTrue(events("RRULE:FREQ=WEEKLY", 805).isNotEmpty())
        assertTrue(events("RRULE:FREQ=WEEKLY;COUNT=2", 805).isEmpty())
    }
}


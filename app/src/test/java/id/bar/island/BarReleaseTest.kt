package id.bar.island

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import java.io.File
import java.time.Duration
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "in-rID-w390dp-h844dp-port-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class BarReleaseTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val prefs get() = Prefs(ctx)
    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test fun untrustedPositionMovesAboveStatusAndBack() {
        val view = View(ctx)
        val display = ctx.getSystemService(WindowManager::class.java).defaultDisplay
        val screen = Screen(view, display, Ui(ctx), prefs, belowStatus = true)
        prefs.calY = 0
        screen.measure()
        val initial = screen.rest.top
        prefs.calY = 34
        screen.measure()
        assertEquals(initial + 17f, screen.rest.top, 0.1f)
        assertTrue(screen.minVertical < 0)
        prefs.calY = screen.minVertical
        screen.measure()
        assertEquals(0f, screen.rest.top, 0.01f)
        assertTrue("default $initial", initial < screen.rest.height() / 2)
        prefs.calY = 0
        screen.measure()
        assertEquals(initial, screen.rest.top, 0.1f)
    }

    @Test fun screenAndVoiceNotificationsTrackDurationAndExposeOnlyRealControls() {
        val live = Live(ctx, prefs, { _, _ -> null }, { null }) {}
        fun post(pkg: String, title: String, ongoing: Boolean, vararg actions: String): String {
            val n = Notification.Builder(ctx, "record").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setWhen(System.currentTimeMillis() - 4000L).setUsesChronometer(true)
                .setContentTitle(title).setOngoing(ongoing).setCategory(Notification.CATEGORY_SERVICE)
            for ((index, label) in actions.withIndex()) {
                val p = PendingIntent.getBroadcast(ctx, index, Intent("bar.test.$index").setPackage(ctx.packageName), PendingIntent.FLAG_IMMUTABLE)
                n.addAction(Notification.Action.Builder(android.R.drawable.ic_media_pause, label, p).build())
            }
            val sbn = StatusBarNotification(pkg, pkg, 4, "rec", 10005, 10, 0, n.build(), Process.myUserHandle(), System.currentTimeMillis())
            live.posted(sbn)
            return sbn.key
        }
        val sys = "com.android.systemui"
        post(sys, "Perekaman layar", true, "Batal", "Berhenti", "Jeda")
        val screen = LiveKind.ScreenRecord
        assertEquals(listOf("Jeda","Berhenti"), live.of(screen).single().labels)
        assertTrue(live.of(screen).single().recording!!.elapsed() >= 4000L)
        post(sys, "Perekaman layar dijeda", false, "Lanjutkan", "Selesai")
        val paused = live.of(screen).single().recording!!
        assertTrue(paused.paused)
        val frozen = paused.elapsed()
        idle(3200)
        assertEquals(frozen, paused.elapsed())
        post(sys, "Merekam layar", true, "Pause", "Stop")
        idle(1800)
        assertTrue(live.of(screen).single().recording!!.elapsed() >= frozen + 1750)
        val audio = post("com.transsion.soundrecorder", "Recording", true)
        assertTrue(live.of(LiveKind.AudioRecord).single().actions.isEmpty())
        post(sys, "Perekaman layar disimpan", false, "Bagikan")
        assertTrue(live.of(screen).isEmpty())
        live.removed(audio)
        assertTrue(live.of(LiveKind.AudioRecord).isEmpty())
        prefs.set("act.record", false)
        post(sys, "Screen recording", true, "Pause", "Stop")
        assertTrue(live.of(screen).isEmpty())
    }

    @Test fun nativeRecordingExamplesAndNoFalseDownloads() {
        fun kind(pkg: String, title: String, active: Boolean = true) = BarRecording.kind(pkg, "", title, active, false, emptyList())
        assertEquals(LiveKind.ScreenRecord, kind("com.transsion.screenrecord", "00.14"))
        assertEquals(LiveKind.AudioRecord, kind("com.sec.android.app.voicenote", "Voice recording 1:12"))
        assertNull(kind("com.android.systemui","Perekaman layar disimpan"))
        assertNull(kind("com.audio.recorder","Recording 03:55", false))
        assertNull(kind("org.downloads","Downloading audio 00:52"))
        assertNull(kind("com.android.systemui","File saved"))
        val time = BarRecording.clock(null,"00.14",emptyList(),0L,false,1000L,900L)
        assertEquals(14000L, time.elapsed(900L))
        val pause = BarRecording.clock(time,"Recording paused",emptyList(),0L,false,1000L,2100L)
        assertEquals(15200L, pause.elapsed(30000L))
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun recorderTapUsesVisibleActionAndIgnoresStaleControls() {
        val sent = mutableListOf<PendingIntent>()
        val host = object : id.bar.island.scene.Host {
            override val ctx = this@BarReleaseTest.ctx
            override val ui = Ui(ctx)
            override val room = 400f
            override val locked = false
            override fun refresh() {}
            override fun expand(scene: id.bar.island.scene.Scene) {}
            override fun collapse() {}
            override fun open(i: Intent) {}
            override fun send(p: PendingIntent) { sent.add(p) }
            override fun haptic() {}
            override fun input(hint: String, initial: String, done: (String) -> Unit) {}
        }
        val live = Live(ctx, prefs, { _, _ -> null }, { null }) {}
        val scene = id.bar.island.scene.RecorderScene(host, live, true)
        fun post(pause: Boolean): List<PendingIntent> {
            val n = Notification.Builder(ctx,"screen_record").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Rekam layar").setOngoing(true).setContentText("00.14")
            val actions = listOf(if (pause) "Jeda" else "Lanjutkan","Selesai").map { label ->
                val pi = PendingIntent.getBroadcast(ctx,21,Intent("bar.test.$label").setPackage(ctx.packageName),PendingIntent.FLAG_IMMUTABLE)
                n.addAction(Notification.Action.Builder(android.R.drawable.ic_media_pause, label, pi).build())
                pi
            }
            live.posted(StatusBarNotification("com.android.systemui","com.android.systemui",1,"screen",10005,10,0,
                n.build(),Process.myUserHandle(),System.currentTimeMillis()))
            return actions
        }
        val first = post(true)
        val b = Bitmap.createBitmap(320,140,Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.BLACK)
        val r = RectF(18f,16f,302f,124f)
        scene.drawPanel(c,r,1f)
        System.getProperty("bar.snapshots")?.let {
            File(it,"Bar-Rekam.png").outputStream().use { out -> b.compress(Bitmap.CompressFormat.PNG, 100, out) }
        }
        assertEquals(Pace.Second,scene.pace(true))
        scene.tap(88f,84f)
        assertEquals(first.first(),sent.single())
        val last = post(false)
        scene.tap(228f,84f)
        assertEquals(1,sent.size)
        assertEquals(Pace.Still,scene.pace(true))
        scene.drawPanel(c,r,1f)
        scene.tap(88f,84f)
        scene.tap(228f,84f)
        assertEquals(listOf(first.first(),last.first(),last.last()),sent)
        b.recycle()
    }

    @Test fun frameSampleUsesElapsedTimeAndSkipsStaleReadings() {
        for (hz in listOf(60, 90, 120, 144)) {
            val sample = FrameSample()
            for (i in 0 until hz / 2) assertNull(sample.add(i * 1_000_000_000L / hz))
            assertEquals(hz, sample.add(500_000_000L))
            assertNull(sample.add(500_000_000L))
            assertNull(sample.add(3_000_000_000L))
            for (i in 1..14) assertNull(sample.add(3_000_000_000L + i * 1_000_000_000L / 30))
            assertEquals(30, sample.add(3_500_000_000L))
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun compactMusicFitsPillDuringLyricsAndSwitches() {
        ShadowSettings.setCanDrawOverlays(true)
        prefs.apply {
            enabled = true
            motion = "spring"
            lowPower = Power.OFF
            music = true
            lyrics = true
            lyricsOnline = false
            musicBars = "always"
            idleEyes = true
            idleShape = "pill"
            set("tour.done",true)
            set("update.notify",false)
        }
        fun field(obj: Any, id: String) = obj.javaClass.getDeclaredField(id).apply { isAccessible = true }
        val c = Robolectric.buildService(Listener::class.java).create()
        try {
            val listener = c.get()
            listener.onListenerConnected()
            idle(600)
            val island = listener.island!!
            val media = field(island, "media").get(island) as Media
            val art = Bitmap.createBitmap(48,48,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
            val tr = Track("Simulasi", "Bar", 183000, art, "test.player")
            field(media,"track").set(media,tr)
            field(media,"playing").setBoolean(media,true)
            island.mediaChanged()
            idle(800)
            val verse = listener.verse!!
            val clock = field(verse, "clock").get(verse) as LyricClock
            fun song() {
                val lines = listOf(LyricLine(0,"Lampu kota mulai menyala satu per satu"),LyricLine(3000,"Senja di kota"),
                    LyricLine(6000, "Satu baris teks yang sangat panjang untuk menguji batas tepi layar saat musik diputar"))
                val sample = SongLyrics(tr.key, lines, LyricKind.Synced)
                field(verse,"song").set(verse,sample)
                clock.set(sample)
                island.music.line(0,true)
            }
            song()
            idle(1100)
            fun render(name: String) {
                val b = Bitmap.createBitmap(island.width.coerceAtLeast(1),island.height.coerceAtLeast(1),Bitmap.Config.ARGB_8888)
                island.draw(Canvas(b))
                System.getProperty("bar.snapshots")?.let {
                    File(it,"$name.png").outputStream().use { out -> b.compress(Bitmap.CompressFormat.PNG, 100, out) }
                }
                b.recycle()
            }
            render("Bar-Lagu")
            val neck = (field(island,"neck").get(island) as Spring).value
            val r = island.scr.rest
            assertTrue("width $neck",neck <= r.width() + 59f)
            val left = field(island,"zoneL").get(island) as RectF
            val right = field(island,"zoneR").get(island) as RectF
            assertTrue("cover $left",left.left >= r.centerX() - neck/2 && left.width() >= 16f && left.right <= r.left)
            assertTrue("bars $right",right.right <= r.centerX() + neck/2 && right.width() >= 16f && right.left >= r.right)
            assertTrue("row",island.music.rowWidth() > 224f)
            assertTrue(island.musicRow in island.home.rows && island.musicRow.visible())
            val originalLeft = RectF(left)
            val originalRight = RectF(right)
            fun checkWings(label: String) {
                render(label)
                assertEquals("cover $label",originalLeft, left)
                assertEquals("equalizer $label",originalRight, right)
                assertEquals(neck,(field(island,"neck").get(island) as Spring).value,0.1f)
            }
            island.music.line(1,false)
            idle(800)
            checkWings("Bar-Lirik-Pendek")
            assertEquals(neck,(field(island,"now").get(island) as RectF).width(),0.8f)
            island.music.line(2,false)
            idle(800)
            checkWings("Bar-Lirik-Panjang")
            val frame = field(island,"now").get(island) as RectF
            assertTrue(frame.width() > neck && frame.left >= 0f && frame.right <= island.scr.w)
            island.music.line(0,true)
            idle(800)
            checkWings("Bar-Lirik-Sedang")
            assertEquals(66L,island.music.gapMs)
            island.expand(island.music)
            idle(90)
            render("Bar-Buka")
            idle(750)
            assertTrue(island.panelUp)
            render("Bar-Pemutar")
            island.collapse()
            idle(105)
            render("Bar-Tutup")
            idle(720)
            assertFalse(island.panelUp)
            fun gesture(x: Float, y: Float, dx: Float, dy: Float, cancel: Boolean = false) {
                val time = SystemClock.uptimeMillis()
                fun event(type: Int, px: Float, py: Float, dt: Long) {
                    val e = MotionEvent.obtain(time,time+dt,type,px,py,0)
                    try { assertTrue(island.onTouchEvent(e)) } finally { e.recycle() }
                }
                event(MotionEvent.ACTION_DOWN,x,y,0L)
                if (dx != 0f || dy != 0f) event(MotionEvent.ACTION_MOVE,x+dx,y+dy,70L)
                event(if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP,x+dx,y+dy,120L)
                idle(800)
            }
            val cx = frame.centerX()
            val cy = island.scr.statusBottom + 12f
            gesture(cx,cy,60f,0f,cancel = true)
            assertTrue(island.music.rowWidth() > 0f)
            for ((dx,dy) in listOf(-54f to 0f, 0f to -36f)) {
                gesture(cx,cy,dx,dy)
                assertTrue(island.music.live())
                assertTrue(prefs.lyrics)
                assertEquals(0f,island.music.rowWidth(),0f)
                assertFalse(island.music.reading())
                assertEquals(Island.EyeMood.MUSIC,island.activeEyeMood())
                checkWings("Bar-Lirik-Disisihkan")
                if (dy != 0f) {
                    // Even after dismissing the rest of the player, playback still drives the eyes.
                    gesture(cx,island.scr.pill.centerY(),0f,-40f)
                    assertFalse(island.music.live())
                    assertEquals(Island.EyeMood.MUSIC,island.activeEyeMood())
                    prefs.set("bar.music_eyes",false)
                    assertEquals(Island.EyeMood.NORMAL,island.activeEyeMood())
                    prefs.set("bar.music_eyes",true)
                    island.expand(island.music)
                    idle(800)
                } else gesture(cx,island.scr.pill.centerY(),0f,0f)
                assertTrue(island.panelUp)
                render("Bar-Tampilkan-Lirik")
                val hit = field(island.music,"hitLyrics").get(island.music) as RectF
                assertTrue(hit.height() >= 44f)
                assertTrue(frame.contains(hit))
                gesture(hit.centerX(),hit.centerY(),0f,0f)
                assertFalse(island.panelUp)
                assertTrue(island.music.reading())
                assertTrue(island.music.live())
                assertTrue(island.music.rowWidth() > 0f)
                assertEquals(verse.text(),field(island.music,"line").get(island.music))
                checkWings("Bar-Lirik-Kembali")
            }
            field(media,"playing").setBoolean(media,false)
            island.mediaChanged()
            idle(550)
            assertEquals(Island.EyeMood.NORMAL,island.activeEyeMood())
            assertEquals(Pace.Still,island.music.pace(false))
            checkWings("Bar-Lirik-Jeda")
            island.music.hideLyrics()
            field(media,"playing").setBoolean(media,true)
            island.mediaChanged()
            assertEquals(0f, island.music.rowWidth(), 0f)
            assertEquals(Island.EyeMood.MUSIC, island.activeEyeMood())
            field(media,"track").set(media,Track("Simulasi 2", "Bar", 183000, art, "test.player"))
            island.mediaChanged()
            assertTrue(island.music.reading())
            field(media,"playing").setBoolean(media,false)
            field(media,"track").set(media,null)
            island.mediaChanged()
            idle(680)
            assertFalse(island.music.live())
            // Advance display time with the test looper instead of running through the panel timeout.
            ShadowChoreographer.setPaused(true)
            // This clock advances in whole milliseconds. Three 60 Hz frames take 50 ms.
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
            fun frames(count: Int) = repeat(count) { idle(if (it % 3 == 0) 16L else 17L) }
            assertSame(island,listener.island)
            island.openHome()
            assertTrue("open",island.reads(island.home))
            frames(70)
            render("Bar-Beranda-FPS")
            assertEquals("60 FPS", island.home.fpsText)
            prefs.set("bar.home_fps",false)
            island.prefsChanged()
            assertNull(island.home.fpsText)
            prefs.set("bar.home_fps",true)
            island.prefsChanged()
            frames(45)
            assertEquals("60 FPS", island.home.fpsText)
            island.collapse()
            frames(50)
            assertNull(island.home.fpsText)
            ShadowChoreographer.setPaused(false)
            prefs.panelStyle = "floating"
            island.prefsChanged()
            repeat(4) {
                island.openHome()
                idle(95)
                island.collapse()
                idle(90)
            }
            idle(900)
            assertFalse(island.panelUp)
            assertEquals(island.scr.rest.width(),(field(island,"neck").get(island) as Spring).value,1f)
            assertEquals(0f,(field(island,"contentA").get(island) as Spring).value,0.01f)
            assertFalse(field(island,"ticking").getBoolean(island))
            prefs.music = false
            listener.prefsChanged()
            assertFalse(field(media,"listening").getBoolean(media))
            assertNull(media.track)
        } finally { c.destroy() }
    }
}

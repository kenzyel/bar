package id.bar.island

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Looper
import android.view.View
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
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "in-rID-w390dp-h844dp-port-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class BarVisualTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private fun render(view: View, label: String, w: Int = 390, h: Int = 844): Bitmap {
        fun exact(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
        view.measure(exact(w), exact(h))
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        System.getProperty("bar.snapshots")?.let { dir ->
            File(dir).mkdirs()
            File(dir, "$label.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertNotEquals(label, bmp.getPixel(w / 2, h / 2), 0)
        return bmp
    }

    private fun <T : Activity> page(cl: Class<T>, mode: String = "", index: Int? = null) {
        val i = Intent(ctx, cl).putExtra(Section.MODE, mode).putExtra(BarSettingsActivity.MODE, mode)
        val c = Robolectric.buildActivity(cl, i)
        if (index == null) c.setup() else c.setup(Bundle().apply { putInt("page", index) })
        try {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(550))
            render(c.get().window.decorView, cl.simpleName + mode + (index ?: "")).recycle()
        } finally { c.pause().stop().destroy() }
    }

    @Test fun irisMovesAndRespectsReducedMotion() {
        val p = Prefs(ctx)
        p.lowPower = Power.OFF
        p.motion = "spring"
        val v = BarFaceView(ctx)
        val first = render(v, "face", 350, 110)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900))
        assertFalse(first.sameAs(render(v, "glance", 350, 110)))
        p.motion = "min"
        assertTrue(first.sameAs(render(v, "calm", 350, 110)))
        v.preview(Island.EyeMood.CHARGING)
        assertFalse(first.sameAs(render(v, "charge", 350, 110)))
    }

    @Test fun faceCalibrationColorsAndAnimationsChangePixels() {
        val p = Prefs(ctx)
        p.lowPower = Power.OFF
        p.motion = "min"
        val face = BarFaceView(ctx)
        var previous = render(face, "defaultEyes", 350, 110)
        for ((key, value) in listOf("eye_scale" to 128, "eye_offset_x" to 8, "eye_offset_y" to 5,
            "eye_gap" to 65, "eye_color" to android.graphics.Color.MAGENTA)) {
            p.set("bar.$key", value)
            val changed = render(face, key, 350, 110)
            assertFalse(key, previous.sameAs(changed))
            previous.recycle()
            previous = changed
        }
        previous.recycle()
        p.motion = "spring"
        for (mood in listOf(Island.EyeMood.CHARGING, Island.EyeMood.MUSIC, Island.EyeMood.RINGING)) {
            face.preview(mood)
            val first = render(face, mood.name.lowercase(), 350, 110)
            var moved = false
            repeat(6) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(91))
                val after = render(face, mood.name.lowercase() + it, 350, 110)
                if (!after.sameAs(first)) moved = true
                after.recycle()
            }
            assertTrue(mood.name, moved)
            first.recycle()
        }
    }

    @Test fun screens() {
        Prefs(ctx).lowPower = Power.OFF
        Prefs(ctx).set("tour.done", true)
        Prefs(ctx).set("lyrics.online", false)
        page(MainActivity::class.java)
        repeat(6) { page(Tour::class.java, index = it) }
        page(Practice::class.java)
        page(Pane::class.java, "look")
        for (mode in listOf("eyes", "auto", "sidebar", "sim", "hub")) page(BarSettingsActivity::class.java, mode)
        for (mode in listOf("guide", "grants", "general", "calibrate", "feedback")) page(Pane::class.java, mode)
        for (mode in listOf("island", "tabs", "music", "lyrics", "messages", "activities", "reminders", "productivity", "laptop")) page(Section::class.java, mode)
        page(Find::class.java)
        page(Reads::class.java)
        page(Check::class.java)
        page(Items::class.java, "notes")
        page(Items::class.java, "shelf")
        page(Apps::class.java)
        page(BannerApps::class.java)
        val demo = Robolectric.buildActivity(Practice::class.java,
            Intent(ctx,Practice::class.java).putExtra("demo", true)).setup()
        try {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600))
            render(demo.get().window.decorView, "PracticeDemo").recycle()
        } finally { demo.pause().stop().destroy() }
        val tabs = Robolectric.buildActivity(Section::class.java, Intent(ctx,Section::class.java).putExtra(Section.MODE,"tabs")).setup()
        try {
            val v = tabs.get().window.decorView
            val group = v.findViewWithTag<View>("gestures")
            val bmp = Bitmap.createBitmap(390,844, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bmp))
            group.requestRectangleOnScreen(android.graphics.Rect(0,0,group.width,group.height),true)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            render(v,"GestureCards").recycle()
            bmp.recycle()
        } finally { tabs.pause().stop().destroy() }

        System.getProperty("bar.snapshots")?.let { dir ->
            fun preview(name: String, labels: List<String>, columns: Int, scale: Float) {
                val w = (390 * scale).toInt()
                val h = (844 * scale).toInt()
                val sheet = Bitmap.createBitmap((w + 12) * columns + 12, (h+12)*((labels.size+columns-1)/columns)+12, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(sheet)
                canvas.drawColor(android.graphics.Color.rgb(14, 29, 46))
                labels.forEachIndexed { index, key ->
                    val shot = requireNotNull(android.graphics.BitmapFactory.decodeFile(File(dir,"$key.png").path))
                    val x = 12 + (w+12) * (index % columns)
                    val y = 12 + (h+12) * (index / columns)
                    canvas.drawBitmap(shot,null,android.graphics.Rect(x,y,x+w,y+h),android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                    shot.recycle()
                }
                File(dir,"$name.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG,100,it) }
                sheet.recycle()
            }
            val all = File(dir).listFiles().orEmpty().filter { it.extension == "png" && it.name.first().isUpperCase() &&
                !it.name.startsWith("Bar-") }.map { it.nameWithoutExtension }.sorted()
            all.chunked(10).forEachIndexed { i, labels -> preview("Bar-Menu-$i",labels,5,0.54f) }
        }
    }
}

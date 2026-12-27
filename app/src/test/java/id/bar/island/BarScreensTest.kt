package id.bar.island

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h780dp-port")
@LooperMode(LooperMode.Mode.PAUSED)
class BarScreensTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun tree(v: View): List<View> = listOf(v) +
        if (v is ViewGroup) (0 until v.childCount).flatMap { tree(v.getChildAt(it)) } else emptyList()

    private fun <T : Activity> launch(cl: Class<T>, mode: String = "", test: (T, List<View>) -> Unit = { _, _ -> }) {
        Prefs(ctx).set("update.notify", false)
        val i = Intent(ctx, cl).putExtra(Section.MODE, mode).putExtra(BarSettingsActivity.MODE, mode)
        val ct = Robolectric.buildActivity(cl, i).setup()
        try {
            val views = tree(ct.get().window.decorView)
            assertTrue(views.size > 5)
            test(ct.get(), views)
        } finally { ct.pause().stop().destroy() }
    }

    @Test fun openBarSettingsActivity_eyes() = launch(BarSettingsActivity::class.java, "eyes")
    @Test fun openBarSettingsActivity_auto() = launch(BarSettingsActivity::class.java, "auto")
    @Test fun openBarSettingsActivity_sidebar() = launch(BarSettingsActivity::class.java, "sidebar")
    @Test fun openBarSettingsActivity_sim() = launch(BarSettingsActivity::class.java, "sim")
    @Test fun openHubDetails() = launch(BarSettingsActivity::class.java, "hub")
    @Test fun openSection_island() = launch(Section::class.java, "island")
    @Test fun openSection_tabs() = launch(Section::class.java, "tabs")
    @Test fun openSection_music() = launch(Section::class.java, "music")
    @Test fun openSection_lyrics() = launch(Section::class.java, "lyrics")
    @Test fun openSection_messages() = launch(Section::class.java, "messages")
    @Test fun openSection_activities() = launch(Section::class.java, "activities")
    @Test fun openSection_reminders() = launch(Section::class.java, "reminders")
    @Test fun openSection_productivity() = launch(Section::class.java, "productivity")
    @Test fun openSection_laptop() = launch(Section::class.java, "laptop")
    @Test fun openSection_connect() = launch(Section::class.java, "connect")
    @Test fun openPane_general() = launch(Pane::class.java, "general")
    @Test fun openPane_look() = launch(Pane::class.java, "look")
    @Test fun openPane_calibrate() = launch(Pane::class.java, "calibrate")
    @Test fun openPane_guide() = launch(Pane::class.java, "guide")
    @Test fun openPane_grants() = launch(Pane::class.java, "grants")
    @Test fun openPane_about() = launch(Pane::class.java, "about")
    @Test fun openItems_shelf() = launch(Items::class.java, "shelf")
    @Test fun openItems_notes() = launch(Items::class.java, "notes")
    @Test fun openMainActivity() = launch(MainActivity::class.java)
    @Test fun openCheck() = launch(Check::class.java)
    @Test fun openFind() = launch(Find::class.java)
    @Test fun openTour() = launch(Tour::class.java)
    @Test fun openReads() = launch(Reads::class.java)
    @Test fun openPractice() = launch(Practice::class.java)
    @Test fun openBannerApps() = launch(BannerApps::class.java)
    @Test fun openApps() = launch(Apps::class.java)

    @Test fun firstLaunchShowsTour() = launch(MainActivity::class.java) { activity, _ ->
        assertEquals(Tour::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test fun englishSidebar() = launch(BarSettingsActivity::class.java, "sidebar") { _, views ->
        assertTrue(views.filterIsInstance<TextView>().any { it.text == "Sidebar & Dock" })
    }

    @Test fun eyeSliders() = launch(BarSettingsActivity::class.java, "eyes") { _, views ->
        val sliders = views.filterIsInstance<SeekBar>()
        assertEquals(listOf(90, 40, 20, 50, 108), sliders.map { it.max })
        sliders[1].progress = 0
        assertEquals(-20, Prefs(ctx).int("bar.eye_offset_x", 0))
    }

    @Test fun manifestPermissions() {
        val permissions = ctx.packageManager.getPackageInfo(
            ctx.packageName, android.content.pm.PackageManager.GET_PERMISSIONS
        ).requestedPermissions.orEmpty()
        assertTrue(permissions.contains("com.android.alarm.permission.SET_ALARM"))
        assertTrue(permissions.contains("android.permission.BLUETOOTH_CONNECT"))
    }

    @Test @Config(sdk = [26], qualifiers = "in-rID-w320dp-h560dp-port")
    fun api26Settings() = launch(BarSettingsActivity::class.java, "eyes")

    @Test @Config(sdk = [26], qualifiers = "in-rID-w320dp-h560dp-port")
    fun api26Main() = launch(MainActivity::class.java)

    @Test @Config(sdk = [36], qualifiers = "in-rID-w360dp-h800dp-port")
    fun api36Main() = launch(MainActivity::class.java)

    @Test @Config(sdk = [36], qualifiers = "in-rID-w360dp-h800dp-port")
    fun api36Sidebar() = launch(BarSettingsActivity::class.java, "sidebar")

    @Test @Config(qualifiers = "in-rID-w720dp-h360dp-land")
    fun landscape() = launch(BarSettingsActivity::class.java, "auto")
}


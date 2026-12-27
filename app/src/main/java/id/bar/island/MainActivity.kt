package id.bar.island

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

// One bar per permission, filled when given
@SuppressLint("ViewConstructor")
private class Steps(context: Context, private val done: Int, private val of: Int, private val ink: Int) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(c: Canvas) {
        val gap = height.toFloat()
        val each = (width - gap * (of - 1)) / of
        for (i in 0 until of) {
            val x = if (layoutDirection == LAYOUT_DIRECTION_RTL) width - (i + 1) * each - i * gap else i * (each + gap)
            p.color = ink
            p.alpha = if (i < done) 255 else 46
            c.drawRoundRect(x, 0f, x + each, gap, gap / 2, gap / 2, p)
        }
    }
}

data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

// State first, then every page by subject
class MainActivity : Page() {
    private val main = Handler(Looper.getMainLooper())
    private val telemetry by lazy { BarTelemetry(this) }
    private var statsLabel: android.widget.TextView? = null
    private var resumedAt = 0L
    private var seen = ""
    private var again = false
    private var stage: FrameLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        openLink(intent)
        // First run: tour before permissions
        if (!prefs.bool("tour.done", false)) startActivity(Intent(this, Tour::class.java))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openLink(intent)
    }

    // tepi:// links, used once
    private fun openLink(i: Intent?) {
        val data = i?.data ?: return
        if (data.scheme != "tepi") return
        i.data = null
        startActivity(Intent(this, Section::class.java).putExtra(Section.MODE, if (data.host == "pair") Section.LAPTOP else Section.CONNECT).putExtra(Section.LINK, data.toString()))
    }

    override fun onResume() {
        super.onResume()
        resumedAt = SystemClock.uptimeMillis()
        // Access just granted: ask Android to bind
        if (!Listener.connected) Listener.revive(this)
        // Sub-pages change what the rows say
        if (again) rebuild()
        again = true
        look(EVERY)
    }

    override fun onPause() {
        main.removeCallbacks(poll)
        super.onPause()
    }

    // New rows only when something moved
    private val poll = object : Runnable {
        override fun run() {
            if (stamp() != seen) rebuild()
            statsLabel?.text = telemetry.summary()
            main.postDelayed(this, EVERY)
        }
    }

    private fun look(ms: Long) {
        main.removeCallbacks(poll)
        main.postDelayed(poll, ms)
    }

    private fun a11y() = Access.instance != null
    private fun ready(all: List<Grant> = Grants.all(this)) = (a11y() || all.any { it.id == "overlay" && it.ok }) && all.any { it.id == "listener" && it.ok }
    private fun running() = prefs.enabled && ready() && Listener.connected
    // Android had its chance to bind
    private fun blocked(all: List<Grant> = Grants.all(this)) = prefs.enabled && ready(all) && !Listener.connected && SystemClock.uptimeMillis() - resumedAt > 5000
    private fun hidden() = Listener.instance?.island?.reason ?: Hide.None
    private fun stamp() = Grants.all(this).let { all -> "${prefs.enabled}${Listener.connected}${blocked(all)}${hidden()}${a11y()}${Access.paused(this)}${all.map { it.ok }}${Listener.instance?.pc?.run { "$paired$online$name" }}" }

    // The black card takes the left half
    override fun aside(): View = ScrollView(this).apply {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        stage = FrameLayout(context).also { addView(it) }
    }

    override fun build() {
        val run = running()
        val half = stage
        if (half == null) col.addView(hero(run), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = brow })
        else { half.removeAllViews(); half.addView(hero(run), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
        val all = Grants.all(this)
        if (Access.paused(this)) {
            val g = group()
            val touch = all.first { it.id == "access" }
            row(g, getString(R.string.bank_off), getString(R.string.bank_off_sub), button(getString(R.string.turn_on)) { grant(touch) }, Icon.Hand, drop = true)
            restricted(g, listOf(touch))
        }
        val need = all.filter { it.must || it.id == "autostart" && blocked() }
        if (need.any { !it.ok }) setup(need) else if (run && !Lesson.all(prefs).all { prefs.int(Lesson.SEEN, 0) and it.bit != 0 } && !prefs.bool(GUIDED, false)) guide()
        search()
        for ((title, spots) in listOf(
            R.string.bar_cat_face to listOf(Spot.Look, Spot.Eyes, Spot.Place, Spot.Tabs),
            R.string.bar_cat_quick to listOf(Spot.Sidebar, Spot.Hub, Spot.Automation),
            R.string.bar_cat_live to listOf(Spot.Songs, Spot.Texts, Spot.Phone),
            R.string.bar_cat_daily to listOf(Spot.Alarms, Spot.Kept, Spot.Computer),
            R.string.bar_cat_test to listOf(Spot.Simulator, Spot.Guide, Spot.Allow),
            R.string.bar_cat_me to listOf(Spot.Tongue)
        )) {
            label(getString(title))
            val g = group()
            for (s in spots) row(g, getString(s.title), state(s), icon = s.icon, key = s.name) { s.open(this) }
        }
        seen = stamp()
    }

    private fun hero(run: Boolean) = LinearLayout(this).apply {
        val tall = stage != null
        orientation = LinearLayout.VERTICAL
        setPadding(dpi(20f), dpi(16f), dpi(20f), dpi(20f))
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(11, 18, 32), Color.rgb(17, 30, 51))
        ).apply {
            cornerRadius = dp(28f)
            setStroke(dpi(1.2f), Color.argb(90, 56, 189, 248))
        }
        val eye = dp(if (tall) 40f else 32f)
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(BarFaceView(context, badge = true), LinearLayout.LayoutParams((eye * 3.6f).toInt(), eye.toInt()))
            addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            addView(master(), LinearLayout.LayoutParams(dpi(64f), dpi(48f)))
        })
        if (tall) addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
        addView(LinearLayout(context).apply {
            setPadding(0, dpi(12f), 0, 0)
            addView(heading(text(getString(R.string.app_name), 28f, Color.WHITE, bold = true)))
            addView(text("v${BuildConfig.VERSION_NAME}", 13f, Color.rgb(56, 189, 248), bold = true).apply { setPadding(dpi(8f), 0, 0, 0) })
        })
        addView(text(telemetry.summary(), 12.5f, Color.argb(200, 186, 230, 253)).apply {
            statsLabel = this
            setPadding(0, dpi(4f), 0, dpi(6f))
        })
        addView(LinearLayout(context).apply {
            isBaselineAligned = false
            setPadding(0, dpi(2f), 0, dpi(18f))
            val said = text(status(run), 14f, withAlpha(Color.WHITE, 215)).apply { setPadding(dpi(8f), 0, 0, 0) }
            // Level with the first line of text
            val mid = said.paint.fontMetrics.run { -top - said.textSize * 0.34f }
            addView(lamp(run && hidden().let { it == Hide.None || it == Hide.IdleOff }, true), LinearLayout.LayoutParams(dpi(8f), dpi(8f)).apply { topMargin = (mid - dp(4f)).toInt() })
            addView(said)
        })
        addView(Cells(context, dpi(8f)).apply {
            if (run && hidden() == Hide.Hour) addView(onCard(R.string.unhide, true) { Listener.instance?.island?.hideHour(false); look(0) })
            // A test card would stay hidden too
            else if (run && hidden() == Hide.Landscape) addView(onCard(R.string.change, true) { Spot.Place.open(this@MainActivity, "hide.landscape") })
            else if (run) addView(onCard(R.string.test, true) { Listener.instance?.test() })
            else if (blocked()) addView(onCard(R.string.check_connect, true) { Listener.revive(this@MainActivity) })
            addView(onCard(R.string.check, false) { startActivity(Intent(this@MainActivity, Check::class.java)) })
        })
    }

    // Master switch, white on the black card
    private fun master() = FrameLayout(this).apply {
        val flip = Flip(context, Color.WHITE, Color.BLACK, prefs.enabled, still)
        contentDescription = getString(R.string.app_name)
        tag = "enabled"
        background = ripple(null, 16f)
        press(16f, Color.WHITE) { }
        addView(flip, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL))
        flip.drive(this) { on ->
            prefs.enabled = on
            Listener.instance?.applyEnabled() ?: Listener.revive(this@MainActivity)
            look(Flip.TIME + 20)
        }
    }

    private fun status(run: Boolean): String = when {
        !prefs.enabled -> getString(R.string.status_off)
        run -> when (hidden()) {
            Hide.Hour -> getString(R.string.status_hour, Words.time(System.currentTimeMillis() + prefs.hourLeft(), this))
            Hide.Landscape -> getString(R.string.status_landscape)
            Hide.IdleOff -> getString(R.string.status_idle)
            else -> getString(R.string.status_running)
        }
        blocked() -> getString(if (Oem.hasAutostart) R.string.status_blocked else R.string.check_cut)
        ready() -> getString(R.string.status_waiting)
        else -> getString(R.string.status_missing)
    }

    // Buttons on the black card
    private fun onCard(label: Int, primary: Boolean, act: () -> Unit) = text(getString(label), 14f, if (primary) Color.BLACK else Color.WHITE, bold = true).apply {
        tag = "card/$label"
        gravity = Gravity.CENTER
        minHeight = dpi(44f)
        setPadding(dpi(14f), dpi(8f), dpi(14f), dpi(8f))
        background = ripple(GradientDrawable().apply { setColor(if (primary) Color.WHITE else Color.rgb(44, 44, 46)); cornerRadius = dp(12f) })
        press(12f, if (primary) Color.BLACK else Color.WHITE, act)
    }

    // Only what is still missing
    private fun setup(need: List<Grant>) {
        val left = need.filter { !it.ok }
        val g = group()
        g.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(16f), dpi(16f), dpi(16f), dpi(12f))
            addView(heading(text(getString(R.string.setup), 16f, ink, bold = true)))
            addView(small(getString(R.string.setup_sub, need.size - left.size, need.size)).apply { setPadding(0, dpi(2f), 0, dpi(12f)) })
            addView(Steps(context, need.size - left.size, need.size, ink), LinearLayout.LayoutParams(MATCH_PARENT, dpi(6f)))
        })
        left.forEachIndexed { i, one ->
            row(g, getString(one.title), one.why, button(getString(one.act), i == 0) { grant(one) }, one.icon, key = one.id)
        }
        restricted(g, left)
    }

    // Gone after practice, or when closed
    private fun guide() {
        val g = group()
        g.addView(FrameLayout(this).apply {
            addView(GestureShot(context, GestureShot.TAP), FrameLayout.LayoutParams(MATCH_PARENT, dpi(112f)).apply { setMargins(dpi(8f), dpi(8f), dpi(8f), 0) })
            addView(tool(Icon.Close, getString(R.string.close)) { prefs.set(GUIDED, true); rebuild() }, FrameLayout.LayoutParams(dpi(44f), dpi(44f), Gravity.END).apply { setMargins(0, dpi(10f), dpi(10f), 0) })
        })
        g.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(16f), dpi(14f), dpi(16f), dpi(16f))
            addView(heading(text(getString(R.string.guide), 16f, ink, bold = true)))
            addView(small(getString(R.string.guide_sub)).apply { setPadding(0, dpi(2f), 0, dpi(14f)) })
            addView(Cells(context, dpi(8f)).apply {
                addView(button(getString(R.string.practice), false) { startActivity(Intent(context, Practice::class.java)) })
                addView(button(getString(R.string.tour), false) { startActivity(Intent(context, Tour::class.java)) })
            })
        })
    }

    // Looks like the field it opens
    private fun search() = col.addView(text(getString(R.string.find), 16f, sub).apply {
        gravity = Gravity.CENTER_VERTICAL
        minHeight = dpi(52f)
        setPadding(dpi(16f), dpi(8f), dpi(16f), dpi(8f))
        setCompoundDrawablesRelative(IconDrawable(Icon.Search, sub, dpi(20f)).apply { setBounds(0, 0, dpi(20f), dpi(20f)) }, null, null, null)
        compoundDrawablePadding = dpi(12f)
        background = ripple(GradientDrawable().apply { setColor(card); cornerRadius = dp(16f) })
        press(16f, ink) { startActivity(Intent(this@MainActivity, Find::class.java)) }
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { if (col.childCount > 0) topMargin = dpi(16f) })

    // Current setting of each page
    private fun state(s: Spot): String = when (s) {
        Spot.Look -> {
            val body = getString(when (prefs.material) { "liquid" -> R.string.material_liquid; "frost" -> R.string.material_frost; else -> R.string.material_solid }).lower()
            // No camera hole: ring becomes a pill
            val ring = prefs.idleShape == "ring" && Listener.instance?.island?.scr?.lens != false
            getString(when { ring -> R.string.now_ring; prefs.idleShape == "hide" -> R.string.now_hide; prefs.idleEyes -> R.string.now_eyes; else -> R.string.now_pill }) +
                " · " + if (prefs.opacity < 100) "$body ${prefs.opacity}%" else body
        }
        Spot.Place -> getString(if (prefs.anchor == "center") R.string.now_center else R.string.now_camera) + " · " + getString(when {
            prefs.hideFullscreen && prefs.hideLandscape -> R.string.now_hide_both
            prefs.hideFullscreen -> R.string.now_hide_full
            prefs.hideLandscape -> R.string.now_hide_wide
            else -> R.string.now_hide_none
        })
        Spot.Tabs -> Tab.order(prefs).count { Tab.on(prefs, it) }.let { resources.getQuantityString(R.plurals.now_tabs, it, it) }
        Spot.Songs -> getString(when {
            !prefs.music -> R.string.now_music_off
            !prefs.lyrics -> R.string.now_lyrics_off
            Power.low(prefs) -> R.string.lock_low
            prefs.lockLyrics && (a11y() || UpdateCheck.canNotify(this)) -> R.string.now_lyrics_lock
            else -> R.string.now_lyrics
        })
        Spot.Texts -> getString(when {
            !prefs.notifs -> R.string.now_notifs_off
            !prefs.notifContent -> R.string.now_notifs_bare
            !prefs.bool("otp.island", true) -> R.string.now_notifs
            else -> R.string.now_notifs_otp
        }) + AppFilter.blocked(prefs).size.let { if (it == 0) "" else " · " + resources.getQuantityString(R.plurals.apps_off, it, it) }
        Spot.Phone -> {
            val all = Section.ACTS.flatMap { it.second }
            when (val on = all.count { prefs.bool(it.a, true) }) {
                all.size -> getString(R.string.now_acts_all)
                0 -> getString(R.string.now_acts_none)
                else -> getString(R.string.now_acts, on, all.size)
            }
        }
        Spot.Alarms -> listOfNotNull(
            prefs.str("pray.city", "").let { if (it.isEmpty()) getString(R.string.now_pray_none) else getString(R.string.now_pray, it) }.takeIf { prefs.bool("pray", false) },
            getString(R.string.now_drink, prefs.int("drink.every", 60)).takeIf { prefs.bool("drink", false) },
            getString(R.string.eyes).lower().takeIf { prefs.bool("eyes", false) },
            getString(R.string.stretch).lower().takeIf { prefs.bool("stretch", false) },
        ).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { getString(R.string.now_quiet) }
        Spot.Kept -> {
            val notes = Notes(this).all().size
            val items = Shelf(this).all().size
            listOfNotNull(
                resources.getQuantityString(R.plurals.notes_n, notes, notes).takeIf { notes > 0 },
                getString(R.string.now_shelf, resources.getQuantityString(R.plurals.shelf_n, items, items)).takeIf { items > 0 },
            ).joinToString(", ").ifEmpty { getString(R.string.now_kept_none) }
        }
        Spot.Computer -> {
            val pc = Listener.instance?.pc
            when {
                pc == null -> waiting()
                !pc.paired -> getString(R.string.not_connected)
                !pc.linked -> getString(R.string.pc_asleep)
                else -> getString(if (pc.online) R.string.pc_connected else R.string.now_pc_away, pc.name.ifEmpty { pc.host })
            }
        }
        Spot.Links -> Listener.instance?.agenda?.run {
            listOfNotNull(
                getString(R.string.kulia_title).takeIf { kulia.signedIn },
                getString(R.string.todoist_title).takeIf { vault.has("todoist") },
                getString(R.string.notion_title).takeIf { vault.has("notion") },
                icsUrls.size.takeIf { it > 0 }?.let { resources.getQuantityString(R.plurals.calendars_n, it, it) },
            ).joinToString(", ").ifEmpty { getString(R.string.not_connected) }
        } ?: waiting()
        Spot.Eyes -> getString(R.string.bar_eyes_sub)
        Spot.Automation -> getString(R.string.bar_auto_sub)
        Spot.Sidebar -> getString(R.string.bar_sidebar_sub)
        Spot.Simulator -> getString(R.string.bar_sim_sub)
        Spot.Hub -> getString(R.string.bar_hub_sub)
        Spot.Guide -> getString(if (prefs.bool("practice.done", false)) R.string.now_guide_done else R.string.now_guide)
        Spot.Allow -> Grants.all(this).count { it.must && !it.ok }.let { if (it == 0) getString(R.string.now_grants) else resources.getQuantityString(R.plurals.now_grants_left, it, it) }
        Spot.Tongue -> getString(R.string.language_name) + if (UpdateCheck.on(prefs)) " · " + getString(R.string.now_update) else ""
        Spot.About -> prefs.str("profile.name", "").ifBlank { getString(R.string.profile_empty) }
        else -> getString(R.string.now_version, BuildConfig.VERSION_NAME)
    }

    private fun waiting() = getString(if (Listener.hasAccess(this)) R.string.status_waiting else R.string.now_access)

    private fun String.lower() = replaceFirstChar { it.lowercase() }

    companion object {
        private const val GUIDED = "hint.guide"
        private const val EVERY = 1000L
    }
}

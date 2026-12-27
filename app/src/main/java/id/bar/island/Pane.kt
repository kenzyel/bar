package id.bar.island

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject

// Tepi itself: looks, permissions, language, help
class Pane : Page() {
    private class Dot(val name: String, val tones: IntArray, val icon: Icon? = null)

    private val mode get() = intent.getStringExtra(MODE)
    private var again = false

    // Feedback form choices
    private var kind = 0
    private var system = false

    // Puts an unconfirmed colour back


    // Previews first, option pictures after
    private val shots = ArrayList<LookShot>()
    private val lens get() = Listener.instance?.island?.scr?.lens ?: hasCutout()

    override fun onCreate(savedInstanceState: Bundle?) {
        savedInstanceState?.let { kind = it.getInt(KIND); system = it.getBoolean(SYSTEM) }
        super.onCreate(savedInstanceState)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt(KIND, kind)
        out.putBoolean(SYSTEM, system)
    }

    override fun build() {
        when (mode) {
            GENERAL -> general()
            LOOK -> look()
            CALIBRATE -> calibrate()
            GRANTS -> grants()
            GUIDE -> guide()
            FEEDBACK -> feedback()
            else -> guide()
        }
    }

    override fun onResume() {
        super.onResume()
        if (mode == CALIBRATE) Listener.instance?.calibrate(true)
        // Android settings may have changed the answers
        if (again && (mode == GRANTS || mode == GENERAL)) rebuild()
        again = true
    }

    override fun onPause() {
        if (mode == CALIBRATE) Listener.instance?.calibrate(false)
        super.onPause()
    }

    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, got: IntArray) {
        super.onRequestPermissionsResult(code, names, got)
        if (code in setOf(Grants.NOTES, Grants.MICROPHONE, Grants.DEVICES)) { changed(); rebuild() }
    }

    private fun general() {
        header(getString(R.string.page_backup))
        row(group(), getString(R.string.language), getString(if (Build.VERSION.SDK_INT >= 33) R.string.language_sub else R.string.language_phone), text(getString(R.string.language_name), 14f, sub), key = "language") {
            val own = Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:$packageName"))
            for (i in listOf(own, Intent(Settings.ACTION_LOCALE_SETTINGS)).drop(if (Build.VERSION.SDK_INT >= 33) 0 else 1)) {
                try { startActivity(i); break } catch (_: Exception) { }
            }
        }
        label(getString(R.string.updates))
        if (Update.available) {
            val u = group()
            toggle(u, getString(R.string.update_notify), getString(R.string.update_notify_sub), UpdateCheck.on(prefs), key = "update") {
                prefs.set("update.notify", it)
                if (it && !UpdateCheck.canNotify(this)) Grants.askNotes(this)
            }
            lateinit var go: TextView
            go = button(getString(R.string.check_update), false) { busy(go, getString(R.string.checking), { Update.latest() }, ::told) }
            row(u, getString(R.string.update_check), getString(R.string.now_version, BuildConfig.VERSION_NAME), go, key = "update.check")
        } else note(getString(R.string.bar_update_disabled))
        label(getString(R.string.backup))
        val b = group()
        row(b, getString(R.string.export_prefs), getString(R.string.export_prefs_sub), key = "export") {
            file(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").putExtra(Intent.EXTRA_TITLE, "bar-pengaturan.json"), EXPORT)
        }
        row(b, getString(R.string.import_prefs), getString(R.string.import_prefs_sub), key = "import") { file(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), IMPORT) }
    }

    private fun told(r: Release?) = when {
        r == null -> toast(getString(R.string.update_none))
        Update.newer(r.version, BuildConfig.VERSION_NAME) -> confirm(getString(R.string.update_found, r.version), getString(R.string.update_sub), getString(R.string.download)) { web(r.apk) }
        else -> toast(getString(R.string.update_latest))
    }

    @Suppress("DEPRECATION")
    private fun file(i: Intent, code: Int) = try {
        startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE), code)
    } catch (_: Exception) { toast(getString(R.string.no_files)) }

    @Deprecated("Activity result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            EXPORT -> work({ exportTo(uri) }) { ok -> toast(getString(if (ok) R.string.export_done else R.string.export_bad)) }
            IMPORT -> work({ importFrom(uri) }) { ok -> toast(getString(if (ok) R.string.import_done else R.string.import_bad)); if (ok) { Listener.instance?.applyEnabled(); changed(); rebuild() } }
        }
    }

    // Never pairing, tokens, sessions, or phone history
    private fun shareable(key: String) = PRIVATE.none { key.startsWith(it) } && !key.contains("token") && !key.contains("session")

    private fun exportTo(uri: Uri): Boolean = try {
        val v = JSONObject()
        for ((k, x) in prefs.sp.all) if (shareable(k) && x != null && x !is Set<*>) v.put(k, x)
        contentResolver.openOutputStream(uri, "wt")!!.use { it.write(JSONObject().put("tepi", 1).put("prefs", v).toString(2).toByteArray()) }
        true
    } catch (_: Exception) { false }

    private fun importFrom(uri: Uri): Boolean = try {
        val o = JSONObject(contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: "")
        if (o.optInt("tepi") != 1) false else {
            val v = o.getJSONObject("prefs")
            val e = prefs.sp.edit()
            for (k in v.keys()) {
                if (!shareable(k)) continue
                when (val x = v.get(k)) {
                    is Boolean -> e.putBoolean(k, x)
                    is Int -> e.putInt(k, x)
                    is String -> e.putString(k, x)
                }
            }
            e.apply()
            true
        }
    } catch (_: Exception) { false }

    override fun aside(): View? = if (mode == LOOK) preview(true) else null

    // Resting and open, current settings
    private fun preview(tall: Boolean) = LinearLayout(this).apply {
        orientation = if (tall) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        val art = Listener.instance?.verse?.art
        listOf(LookShot.REST, LookShot.OPEN).forEachIndexed { i, kind ->
            val shot = LookShot(context, prefs, kind, art, lens).also { shots.add(it) }
            // The open panel needs more height
            addView(shot, (if (tall) LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f + i * 0.6f) else LinearLayout.LayoutParams(0, dpi(136f), 1f)).apply { if (i > 0) { if (tall) topMargin = dpi(12f) else marginStart = dpi(10f) } })
        }
    }

    // Tiles wait until the slider settles
    private val settle = Runnable { for (s in shots.drop(2)) s.fit() }

    private fun fit(all: Boolean = true) {
        for (s in shots.take(2)) s.fit()
        col.removeCallbacks(settle)
        if (all) settle.run() else col.postDelayed(settle, 160)
    }

    private fun shown(key: String? = null, all: Boolean = true) {
        fit(all)
        looked(key)
    }

    private fun shot(kind: String) = LookShot(this, prefs, kind, lens = lens).also { shots.add(it) }

    private fun look() {
        // The left half outlives a rebuild
        while (shots.size > if (wide) 2 else 0) shots.removeAt(shots.size - 1)
        header(getString(R.string.section_look))
        if (!wide) pin(preview(false).apply { setPadding(0, dpi(12f), 0, dpi(10f)) })

        val i = group()
        lateinit var eyes: LinearLayout
        tiles(i, getString(R.string.idle_shape), listOf("pill" to R.string.idle_pill, "ring" to R.string.idle_ring, "hide" to R.string.idle_hide).map { (v, s) -> Triple(v, getString(s), shot(v)) },
            prefs.idleShape, getString(R.string.idle_ring_none).takeIf { !lens }, "look.idle") { prefs.idleShape = it; reveal(eyes, it == "pill"); fit(); changed() }
        eyes = under(i, prefs.idleShape == "pill")
        toggle(eyes, getString(R.string.idle_eyes), getString(R.string.idle_eyes_sub), prefs.idleEyes, key = "look.idle.eyes") { prefs.idleEyes = it; fit(); changed() }

        label(getString(R.string.look_body))
        val g = group()
        lateinit var themes: LinearLayout
        lateinit var edge: LinearLayout
        lateinit var tones: List<Swatch>
        // The palette follows light and dark
        val repaint = { key: String -> shown(key); accents().forEachIndexed { n, dot -> tones[n].tones = dot.tones } }
        swatches(g, getString(R.string.island_color), "look.tint", bodies(), if (prefs.tint == "custom") BODY.indexOfFirst { it.first == prefs.tintColor }.let { if (it < 0) BODY.size else it } + 1 else 0) { n, chosen ->
            when (n) {
                0 -> { prefs.tint = "auto"; chosen(null) }
                BODY.size + 1 -> {
                    val was = prefs.tint to prefs.tintColor
                    pickColor(getString(R.string.island_color), prefs.tintColor, null, { prefs.tintColor = it; prefs.tint = "custom"; shown(all = false) }) { ok ->
                        if (!ok) { prefs.tint = was.first; prefs.tintColor = was.second } else { chosen(prefs.tintColor); reveal(themes, false) }
                        repaint("look.tint")
                    }
                    return@swatches
                }
                else -> { prefs.tintColor = BODY[n - 1].first; prefs.tint = "custom"; chosen(null) }
            }
            reveal(themes, n == 0)
            repaint("look.tint")
        }
        themes = under(g, prefs.tint != "custom")
        choice(themes, getString(R.string.theme), listOf("dark" to getString(R.string.theme_dark), "light" to getString(R.string.theme_light), "auto" to getString(R.string.theme_auto)), prefs.theme, key = "look.tint.theme") { prefs.theme = it; repaint("look.tint.theme") }
        lateinit var clear: Bar
        tiles(g, getString(R.string.material), listOf("solid" to R.string.material_solid, "liquid" to R.string.material_liquid, "frost" to R.string.material_frost).map { (v, s) -> Triple(v, getString(s), shot(v)) }, prefs.material, key = "look.material") {
            // Glass needs to let some light through
            if (it == "liquid" && prefs.opacity == 100) { prefs.opacity = 80; clear.progress = 80 }
            prefs.material = it
            reveal(edge, it == "solid")
            repaint("look.material")
        }
        clear = slider(g, getString(R.string.opacity), 60, 100, prefs.opacity, { "$it%" }, "look.opacity", getString(R.string.opacity_note), { looked("look.opacity") }) { prefs.opacity = it; shown(all = false) }
        edge = under(g, prefs.material == "solid")
        toggle(edge, getString(R.string.outline), getString(R.string.outline_sub), prefs.outline, key = "look.material.outline") { prefs.outline = it; shown("look.material.outline") }
        val names = ACCENTS.map { it.first }
        tones = swatches(g, getString(R.string.accent), "look.accent", accents(), names.indexOf(prefs.accent).coerceAtLeast(0)) { n, chosen ->
            if (names[n] != "custom") { prefs.accent = names[n]; chosen(null); shown("look.accent"); return@swatches }
            val was = prefs.accent to prefs.accentColor
            pickColor(getString(R.string.accent), prefs.accentColor, ACCENT, { prefs.accentColor = it; prefs.accent = "custom"; shown(all = false) }) { ok ->
                if (ok) chosen(prefs.accentColor) else { prefs.accent = was.first; prefs.accentColor = was.second }
                shown("look.accent")
            }
        }

        label(getString(R.string.look_panel))
        val p = group()
        tiles(p, getString(R.string.panel_style), listOf(LookShot.ATTACHED to R.string.panel_attached, LookShot.FLOATING to R.string.panel_floating).map { (v, s) -> Triple(v, getString(s), shot(v)) }, prefs.panelStyle, key = "look.panel") { prefs.panelStyle = it; shown("look.panel") }
        val screen = resources.configuration.smallestScreenWidthDp
        val range = if (big()) Prefs.BIG_MIN..minOf(Prefs.BIG_MAX, screen - 32) else 300..minOf(420, screen - 32)
        // No room to change when narrow
        if (range.last > range.first) slider(p, getString(R.string.panel_width), range.first, range.last, (if (big()) prefs.widthBigDp else prefs.widthDp).coerceIn(range), { getString(R.string.of_screen, it * 100 / screen) }, "look.width", settled = { looked("look.width") }) {
            if (big()) prefs.widthBigDp = it else prefs.widthDp = it
            shown(all = false)
        }
        slider(p, getString(R.string.panel_radius), 12, 36, prefs.radiusDp, { "${(it - 12) * 100 / 24}%" }, "look.radius", settled = { looked("look.radius") }) { prefs.radiusDp = it; shown(all = false) }
        choice(p, getString(R.string.close_after), listOf(5, 9, 15, 30).map { it to getString(R.string.t_sec_n, it) }, prefs.closeSec, key = "look.close") { prefs.closeSec = it }

        label(getString(R.string.motion))
        choice(group(), getString(R.string.motion_title), listOf("spring" to getString(R.string.motion_spring), "smooth" to getString(R.string.motion_smooth), "min" to getString(R.string.motion_min)), prefs.motion, key = "look.motion") { prefs.motion = it; changed(); looked("look.motion") }
        note(getString(R.string.motion_note))

        col.addView(Cells(this, dpi(10f)).apply {
            if (prefs.enabled && Listener.instance?.island != null) addView(button(getString(R.string.test)) { sample() })
            addView(button(getString(R.string.look_reset), false) { confirm(getString(R.string.look_reset_ask), getString(R.string.look_reset_sub), getString(R.string.look_reset_yes)) { reset() } })
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dpi(24f) })
    }

    // A hidden island holds the card back
    private fun sample() {
        when (Listener.instance?.island?.reason) {
            Hide.Hour -> toast(getString(R.string.status_hour, Words.time(System.currentTimeMillis() + prefs.hourLeft(), this)))
            Hide.Landscape -> toast(getString(R.string.status_landscape))
            else -> Listener.instance?.test()
        }
    }

    private fun reset() {
        val e = prefs.sp.edit()
        for (k in prefs.sp.all.keys) if (k.startsWith("look.") && k != "look.anchor") e.remove(k)
        e.apply()
        changed()
        rebuild()
        shown()
        toast(getString(R.string.look_reset_done))
    }

    private fun bodies() = listOf(Dot(getString(R.string.island_color_auto), intArrayOf(Color.BLACK, Color.rgb(248, 248, 250)))) +
        BODY.map { (c, name) -> Dot(getString(name), intArrayOf(c)) } + Dot(getString(R.string.custom_color), intArrayOf(prefs.tintColor), Icon.Palette)

    private fun accents(): List<Dot> {
        val dark = shots[0].dark
        val plain = if (dark) Color.WHITE else Color.rgb(20, 20, 22)
        return ACCENTS.map { (v, name) ->
            when (v) {
                "mono" -> Dot(getString(name), intArrayOf(plain))
                "cover" -> Dot(getString(name), intArrayOf(if (dark) Color.rgb(58, 58, 62) else Color.rgb(222, 222, 226)), Icon.Music)
                "custom" -> Dot(getString(name), intArrayOf(prefs.accentColor), Icon.Palette)
                else -> Dot(getString(name), intArrayOf(accentOf(v, dark) ?: plain))
            }
        }
    }

    // Chosen colour is also named
    private fun swatches(g: LinearLayout, title: String, key: String, dots: List<Dot>, at: Int, set: (Int, (Int?) -> Unit) -> Unit): List<Swatch> {
        val box = block(g, title, dots[at].name, key)
        val said = box.getChildAt(1) as TextView
        val grid = Grid(this)
        val all = dots.map { Swatch(this, ink, card, it.tones, it.icon) }
        all.forEachIndexed { i, s ->
            s.contentDescription = dots[i].name
            s.isSelected = i == at
            s.radio(22f, ink) {
                // Called once the colour is really used
                set(i) { tone ->
                    all.forEach { it.isSelected = it === s; it.invalidate() }
                    said.text = dots[i].name
                    if (tone != null) s.tones = intArrayOf(tone)
                }
            }
            grid.addView(s)
        }
        box.addView(grid)
        return all
    }

    private fun big() = resources.configuration.smallestScreenWidthDp >= Screen.BIG_DP

    // Each screen and direction keeps its own
    private fun calibrate() {
        header(getString(R.string.calibrate))
        val scr = Listener.instance?.island?.scr
        val lens = lens
        if (scr?.tunable == false) { note(getString(R.string.cal_turn)); return }
        val wide = resources.displayMetrics.widthPixels > resources.displayMetrics.heightPixels
        val at = Screen.suffix(big(), wide)
        val turn = scr?.turn() ?: 0
        val natural = turn == 0 || turn == 180
        note(getString(if (lens) R.string.calibrate_note else R.string.calibrate_none))
        label(getString(if (wide) R.string.cal_wide else R.string.cal_tall))
        val g = group()
        val half = { v: Int -> (if (v > 0) "+" else "") + if (v % 2 == 0) "${v / 2}" else "${v / 2.0}" }
        // Without a lens the island stays centred
        val bar = { key: String, title: Int, min: Int, max: Int -> slider(g, getString(title), min, max, prefs.cal(key, at, natural).coerceIn(min, max), half, key) { prefs.set(key + at, it); changed() } }
        if (lens) bar("cal.x", R.string.cal_x, -Prefs.CAL_X, Prefs.CAL_X)
        bar("cal.y", R.string.cal_y, scr?.minVertical ?: Prefs.CAL_Y_MIN, Prefs.CAL_Y_MAX)
        if (lens) bar("cal.size", R.string.cal_size, Prefs.CAL_SIZE_MIN, Prefs.CAL_SIZE_MAX)
        addButton(button(getString(R.string.cal_reset), false) {
            for (key in listOf("cal.x", "cal.y", "cal.size")) prefs.set(key + at, 0)
            changed(); rebuild()
        }, 20f)
    }

    private fun grants() {
        header(getString(R.string.page_grants))
        val (must, extra) = Grants.all(this).partition { it.must }
        val first = must.firstOrNull { !it.ok }
        val locked = if (must.any { it.gated }) must else extra
        for ((title, some) in listOf(R.string.grants_must to must, R.string.grants_extra to extra)) {
            label(getString(title))
            val g = group()
            for (one in some) {
                val end = if (one.ok) text(getString(R.string.granted), 14f, sub) else button(getString(one.act), one === first) { grant(one) }
                row(g, getString(one.title), one.why, end, one.icon, key = one.id)
            }
            if (some === locked) restricted(g, some)
        }
        note(getString(R.string.grants_reads))
        addButton(button(getString(R.string.reads), false) { startActivity(Intent(this, Reads::class.java)) }, 12f)
    }

    private fun guide() {
        header(getString(R.string.page_guide))
        val g = group()
        row(g, getString(R.string.tour), getString(R.string.tour_sub), icon = Icon.Play, key = "tour") { startActivity(Intent(this, Tour::class.java)) }
        row(g, getString(R.string.practice), getString(R.string.practice_sub), icon = Icon.Hand, key = "practice") { startActivity(Intent(this, Practice::class.java)) }
        row(g, getString(R.string.whats_new), getString(R.string.whats_new_sub, BuildConfig.VERSION_NAME), icon = Icon.Book, key = "news") {
            sheet(getString(R.string.whats_new_sub, BuildConfig.VERSION_NAME)) { list, foot, d ->
                for (s in resources.getStringArray(R.array.whats_new)) list.addView(text(s, 14f, ink).apply { setLineSpacing(0f, 1.15f); setPadding(dpi(24f), dpi(8f), dpi(24f), dpi(8f)) })
                foot.addView(button(getString(R.string.close), false) { d.dismiss() })
            }
        }
        row(g, getString(R.string.check), getString(R.string.check_sub), icon = Icon.Scan, key = "check") { startActivity(Intent(this, Check::class.java)) }
        row(g, getString(R.string.reads), getString(R.string.reads_sub), icon = Icon.Shield, key = "reads") { startActivity(Intent(this, Reads::class.java)) }
        row(g, getString(R.string.feedback), getString(R.string.feedback_sub), icon = Icon.Chat, key = "feedback") { visit(Pane::class.java, FEEDBACK) }
        note(getString(R.string.now_version, BuildConfig.VERSION_NAME))
    }

    private fun about() {
        header(getString(R.string.section_about))
        note(getString(R.string.bar_license_summary))
        addButton(button(getString(R.string.bar_license_button)) {
            val notice = assets.open("licenses/TEPI-MIT.txt").bufferedReader().use { it.readText() }
            android.app.AlertDialog.Builder(this).setTitle(getString(R.string.bar_license_button)).setMessage(notice).setPositiveButton(android.R.string.ok, null).show()
        }, 14f)
        val name = field(getString(R.string.profile_name), value = prefs.str("profile.name", "")).apply {
            tag = "profile.name"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            filters = arrayOf(android.text.InputFilter.LengthFilter(64))
        }
        val bio = field(getString(R.string.profile_bio), value = prefs.str("profile.bio", "")).apply {
            tag = "profile.bio"
            setSingleLine(false)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 3
            maxLines = 6
            ellipsize = null
            gravity = android.view.Gravity.TOP
            filters = arrayOf(android.text.InputFilter.LengthFilter(280))
        }
        form(group(), named(getString(R.string.profile_name), name), named(getString(R.string.profile_bio), bio))
        note(getString(R.string.profile_note))
        addButton(button(getString(R.string.save)) {
            prefs.set("profile.name", name.text.toString().trim())
            prefs.set("profile.bio", bio.text.toString().trim())
            toast(getString(R.string.profile_saved))
            finish()
        }.apply { tag = "profile.save" }, 14f)
    }

    // A page keeps text on rotation
    private fun feedback() {
        header(getString(R.string.feedback))
        val names = listOf(R.string.fb_idea, R.string.fb_problem, R.string.fb_other).map { getString(it) }
        val g = group()
        choice(g, getString(R.string.fb_kind), names.mapIndexed { i, s -> i to s }, kind) { kind = it }
        val msg = field(getString(R.string.fb_text_hint)).apply {
            setSingleLine(false)
            minLines = 5
            gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        val contact = field(getString(R.string.fb_contact_hint))
        form(g, named(getString(R.string.fb_text), msg), named(getString(R.string.fb_contact), contact))
        toggle(g, getString(R.string.fb_system), "Bar ${BuildConfig.VERSION_NAME} · ${Build.MANUFACTURER} ${Build.MODEL}", system) { system = it }
        val bad = problem().apply { setPadding(dpi(16f), dpi(16f), dpi(16f), 0) }
        lateinit var go: TextView
        go = button(getString(R.string.fb_send)) {
            val said = msg.text.toString().trim()
            if (said.isEmpty()) { bad.say(getString(R.string.fb_empty)); msg.requestFocus(); return@button }
            bad.say(null)
            val report = buildString {
                appendLine("Bar · " + names[kind])
                append(said)
                if (contact.text.isNotBlank()) append("\n\n").append(contact.text.toString().trim())
                if (system) append("\n\nBar ${BuildConfig.VERSION_NAME} · ${Build.MANUFACTURER} ${Build.MODEL}")
            }
            runCatching { startActivity(Feedback.chooser(report, getString(R.string.feedback))) }
                .onFailure { bad.say(getString(R.string.fb_failed)) }
        }
        col.addView(bad)
        addButton(go)
    }

    companion object {
        const val MODE = Section.MODE
        const val GENERAL = "general"
        const val LOOK = "look"
        const val CALIBRATE = "calibrate"
        const val GRANTS = "grants"
        const val GUIDE = "guide"
        const val ABOUT = "about"
        private const val FEEDBACK = "feedback"
        private const val KIND = "kind"
        private const val SYSTEM = "system"
        private val PRIVATE = listOf(
            "profile.", "bara.ai.", "bar.history", "bar.bt_on", "pc.", "kulia", "hide.until", "hint.", "listener.", "otp.at", "otp.masked", "timer.", "pray.told", "class.told", "class.next",
            "drink.count", "drink.day", "once", "update.seen", "update.last", "update.tried", "bank.", "tour.", "practice.", "notion.", "banner.apps", "music.pkg", "apps.",
        )

        // Near-black, deep tones, two light ones
        private val BODY = listOf(
            0xFF000000.toInt() to R.string.tone_black, 0xFF1C1C1E.toInt() to R.string.tone_graphite, 0xFF101830.toInt() to R.string.tone_navy, 0xFF0E281E.toInt() to R.string.tone_forest,
            0xFF3C101C.toInt() to R.string.tone_wine, 0xFF2A1A40.toInt() to R.string.tone_violet, 0xFFF8F8FA.toInt() to R.string.tone_white, 0xFFECE4D6.toInt() to R.string.tone_cream,
        )
        private val ACCENTS = listOf(
            "mono" to R.string.accent_mono, "cover" to R.string.accent_cover, "green" to R.string.accent_green, "blue" to R.string.accent_blue,
            "orange" to R.string.accent_orange, "pink" to R.string.accent_pink, "custom" to R.string.custom_color,
        )
        private val ACCENT = intArrayOf(
            0xFF30D158.toInt(), 0xFF64AAFF.toInt(), 0xFFFFAA3C.toInt(), 0xFFFF78AA.toInt(),
            0xFFBF5AF2.toInt(), 0xFF40C8E0.toInt(), 0xFFFFD60A.toInt(), 0xFFFF453A.toInt(),
        )
        private const val EXPORT = 41
        private const val IMPORT = 42

        // Same answers as the Windows form
    }
}

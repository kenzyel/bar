package id.bar.island

import android.app.AlertDialog
import android.content.Intent
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Toast

class BarSettingsActivity : Page() {
    private var face: BarFaceView? = null
    private var resumed = false

    override fun onResume() {
        super.onResume()
        if (resumed && intent.getStringExtra(MODE) in listOf(MODE_HUB, MODE_SIDEBAR, MODE_AUTO)) rebuild()
        resumed = true
    }

    private fun showFace() {
        val view = BarFaceView(this).apply { tag = "bar.preview" }
        face = view
        pin(LinearLayout(this).apply {
            addView(view, LinearLayout.LayoutParams(-1, dpi(if (resources.configuration.screenHeightDp < 480) 62f else 104f)).apply {
                topMargin = dpi(10f)
                bottomMargin = dpi(6f)
            })
        })
        if (Listener.instance?.island == null || !prefs.idleEyes || prefs.idleShape != "pill")
            note(getString(R.string.bar_local_preview))
    }

    override fun build() {
        when (intent.getStringExtra(MODE)) {
            MODE_HUB -> buildHub()
            MODE_EYES -> buildEyes()
            MODE_AUTO -> buildAutomation()
            MODE_SIDEBAR -> buildSidebar()
            else -> buildSimulator()
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        val granted = results.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (code == MEMO && granted) {
            Listener.instance?.memo()
            rebuild()
        } else if (code == BLUETOOTH) {
            prefs.set("bar.bt_on", granted)
            Listener.instance?.syncBar()
            rebuild()
        }
        if (!granted) toast(getString(R.string.bar_denied))
    }

    private fun colorRow(g: LinearLayout, title: Int, key: String, initial: Int) {
        val label = getString(title)
        val swatch = Swatch(this, ink, card, intArrayOf(initial))
        row(g, label, String.format("#%06X", initial and 0xffffff), lead = swatch, key = key) {
            fun applyColor(value: Int) {
                prefs.set(key, value)
                if (key == "bar.eye_color") {
                    face?.invalidate()
                    Listener.instance?.island?.invalidate()
                } else Listener.instance?.barSidebar?.previewTint()
            }
            pickColor(label, initial, intArrayOf(0xff38bdf8.toInt(), 0xff34d399.toInt(), 0xffa78bfa.toInt(),
                0xfffb7185.toInt(), 0xfffbbf24.toInt(), 0xffffffff.toInt()), ::applyColor) { saved ->
                if (!saved) applyColor(initial)
                if (key == "bar.sidebar_color") Listener.instance?.barSidebar?.sync()
                if (!isFinishing && !isDestroyed) rebuild()
            }
        }
    }

    private fun buildEyes() {
        header(getString(R.string.bar_eyes))
        showFace()
        toggle(group(), getString(R.string.idle_eyes), getString(R.string.bar_eyes_enable),
            prefs.idleEyes && prefs.idleShape == "pill", Icon.Eye, key = "look.eyes") {
            prefs.idleEyes = it
            if (it) prefs.idleShape = "pill"
            changed()
            rebuild()
        }
        label(getString(R.string.bar_eye_cal))
        val g = group()
        colorRow(g, R.string.bar_eye_color, "bar.eye_color", prefs.eyeColor)
        sliderRow(g, getString(R.string.bar_eye_size), "bar.eye_scale", 60, 150, 100, "%")
        sliderRow(g, getString(R.string.bar_eye_x), "bar.eye_offset_x", -20, 20, 0, " dp")
        sliderRow(g, getString(R.string.bar_eye_y), "bar.eye_offset_y", -10, 10, 0, " dp")
        sliderRow(g, getString(R.string.bar_eye_gap), "bar.eye_gap", 30, 80, 54, "%")
        sliderRow(g, getString(R.string.bar_height), "bar.panel_extra_dp", 0, 108, 36, " dp")

        label(getString(R.string.bar_home_rows))
        val gHome = group()
        toggle(gHome, getString(R.string.bar_home_fps), getString(R.string.bar_home_fps_sub), prefs.bool("bar.home_fps", true), Icon.Timer, key = "bar.home_fps") { prefs.set("bar.home_fps", it); changed() }
        toggle(gHome, getString(R.string.bar_home_timer), getString(R.string.bar_home_timer_sub), prefs.bool("bar.home_timer", true), Icon.Timer, key = "bar.home_timer") { prefs.set("bar.home_timer", it); changed() }
        toggle(gHome, getString(R.string.bar_home_prayer), getString(R.string.bar_home_prayer_sub), prefs.bool("bar.home_prayer", true), Icon.Moon, key = "bar.home_prayer") { prefs.set("bar.home_prayer", it); changed() }
        toggle(gHome, getString(R.string.bar_home_notes), getString(R.string.bar_home_notes_sub), prefs.bool("bar.home_notes", true), Icon.Note, key = "bar.home_notes") { prefs.set("bar.home_notes", it); changed() }

        label(getString(R.string.bar_eye_preview))
        val gMood = group()
        row(gMood, getString(R.string.bar_eyes_power), getString(R.string.bar_eyes_power_sub), icon = Icon.Battery, key = "bar.eyes_power") {
            preview(Island.EyeMood.CHARGING)
        }
        row(gMood, getString(R.string.bar_eyes_timer), getString(R.string.bar_eyes_timer_sub), icon = Icon.Timer, key = "bar.eyes_timer") {
            preview(Island.EyeMood.TIMER_DONE)
        }
        row(gMood, getString(R.string.bar_eyes_happy), getString(R.string.bar_eyes_happy_sub), icon = Icon.Home, key = "bar.eyes_happy") {
            preview(Island.EyeMood.HAPPY)
        }
        row(gMood, getString(R.string.bar_eyes_reset), getString(R.string.bar_eyes_reset_sub), icon = Icon.Close, key = "bar.eyes_reset") {
            prefs.set("bar.eye_color", android.graphics.Color.rgb(56, 189, 248))
            prefs.set("bar.eye_scale", 100)
            prefs.set("bar.eye_offset_x", 0)
            prefs.set("bar.eye_offset_y", 0)
            prefs.set("bar.eye_gap", 54)
            prefs.set("bar.panel_extra_dp", 36)
            changed()
            rebuild()
        }
    }

    private fun buildAutomation() {
        header(getString(R.string.bar_auto))
        label(getString(R.string.bar_privacy))
        val g = group()
        toggle(g, getString(R.string.bar_popup), getString(R.string.bar_popup_sub), prefs.bool("bar.notif_popup", true), Icon.Bell, key = "bar.notif_popup") { on ->
            prefs.set("bar.notif_popup", on)
            changed()
        }
        toggle(g, getString(R.string.bar_lock), getString(R.string.bar_lock_sub), prefs.bool("bar.lock_privacy", true), Icon.Lock, key = "bar.lock_privacy") { on ->
            prefs.set("bar.lock_privacy", on)
            changed()
        }
        toggle(g, getString(R.string.bar_history), getString(R.string.bar_history_sub),
            prefs.bool("bar.history", false), Icon.Bell, key = "bar.history") { on ->
            prefs.set("bar.history", on)
            if (!on) clearBarHistory(this)
        }
        row(g, getString(R.string.bar_clear), icon = Icon.Trash, key = "bar.clear") {
            clearBarHistory(this)
            toast(getString(R.string.bar_cleared))
        }
        val hasSensor = getSystemService(android.hardware.SensorManager::class.java)
            .getDefaultSensor(android.hardware.Sensor.TYPE_PROXIMITY) != null
        if (!hasSensor) note(getString(R.string.bar_no_sensor))
        else toggle(g, getString(R.string.bar_pocket), getString(R.string.bar_pocket_sub), prefs.bool("bar.pocket_mode", false), Icon.Hide, key = "bar.pocket_mode") { on ->
            prefs.set("bar.pocket_mode", on)
            Listener.instance?.syncBar()
        }
        toggle(g, getString(R.string.bar_quiet), getString(R.string.bar_quiet_sub), prefs.bool("bar.quiet_on", false), Icon.Moon, key = "bar.quiet_on") { on ->
            prefs.set("bar.quiet_on", on)
        }

        fun hourRow(key: String, label: Int, def: Int) {
            val hours = Array(24) { "%02d:00".format(it) }
            val value = prefs.int(key, def).coerceIn(0, 23)
            row(g, getString(label), hours[value], icon = Icon.Moon, key = key) {
                AlertDialog.Builder(this).setTitle(label).setSingleChoiceItems(hours, value) { dialog, which ->
                    prefs.set(key, which)
                    dialog.dismiss()
                    rebuild()
                }.show()
            }
        }
        hourRow("bar.quiet_start", R.string.bar_from, 22)
        hourRow("bar.quiet_end", R.string.bar_until, 6)

        label(getString(R.string.bar_profile_label))
        val gPick = group()
        toggle(gPick, getString(R.string.bar_bluetooth), getString(R.string.bar_bluetooth_sub),
            prefs.bool("bar.bt_on", false) && BarBluetooth.allowed(this), Icon.Battery, key = "bar.bt_on") { on ->
            if (on && android.os.Build.VERSION.SDK_INT >= 31 && !BarBluetooth.allowed(this)) {
                requestPermissions(arrayOf(android.Manifest.permission.BLUETOOTH_CONNECT), BLUETOOTH)
            } else {
                prefs.set("bar.bt_on", on)
                Listener.instance?.syncBar()
            }
        }
        val lim = prefs.int("bar.charge_limit", 85)
        row(gPick, getString(R.string.bar_limit), if (lim > 0) "$lim%" else getString(R.string.bar_off), icon = Icon.Battery, key = "bar.charge_limit") {
            val opts = arrayOf(getString(R.string.bar_off), "80%", "85%", "90%")
            val vals = intArrayOf(0, 80, 85, 90)
            val cur = vals.indexOf(lim).coerceAtLeast(0)
            AlertDialog.Builder(this).setTitle(getString(R.string.bar_limit_title))
                .setSingleChoiceItems(opts, cur) { d, which ->
                    prefs.set("bar.charge_limit", vals[which])
                    Listener.instance?.chargeLimitChanged()
                    d.dismiss()
                    rebuild()
                }.show()
        }
        val profileNames = arrayOf(getString(R.string.bar_normal), getString(R.string.bar_work), getString(R.string.bar_game), getString(R.string.bar_sleep_profile))
        val profileCodes = arrayOf("normal", "kerja", "game", "tidur")
        val prof = BarQuietHours.activeProfile(prefs)
        row(gPick, getString(R.string.bar_profile), profileNames[profileCodes.indexOf(prof).coerceAtLeast(0)], icon = Icon.Sliders, key = "bar.profile") {
            val opts = profileNames
            val vals = profileCodes
            val cur = vals.indexOf(prof).coerceAtLeast(0)
            AlertDialog.Builder(this).setTitle(getString(R.string.bar_profile_title))
                .setSingleChoiceItems(opts, cur) { d, which ->
                    BarQuietHours.applyProfile(prefs, vals[which])
                    changed()
                    d.dismiss()
                    rebuild()
                }.show()
        }
        row(gPick, getString(R.string.bar_muted_apps), getString(R.string.bar_muted_desc),
            icon = Icon.Moon, key = "bar.muted_apps") { pickQuietApps() }
        val holdNames = arrayOf(getString(R.string.bar_menu), getString(R.string.bar_record), getString(R.string.bar_sleep_option), getString(R.string.bar_bank))
        val holdCodes = arrayOf("menu", "memo", "sleep", "bank")
        val hold = prefs.str("bar.gesture_hold", "menu")
        row(gPick, getString(R.string.bar_hold), holdNames[holdCodes.indexOf(hold).coerceAtLeast(0)], icon = Icon.Hand, key = "bar.gesture_hold") {
            val opts = holdNames
            val vals = holdCodes
            val cur = vals.indexOf(hold).coerceAtLeast(0)
            AlertDialog.Builder(this).setTitle(getString(R.string.bar_hold_title))
                .setSingleChoiceItems(opts, cur) { d, which ->
                    prefs.set("bar.gesture_hold", vals[which])
                    if (prefs.bool("bar.gesture_haptic", true)) {
                        col.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    }
                    d.dismiss()
                    rebuild()
                }.show()
        }
        toggle(gPick, getString(R.string.bar_haptic), getString(R.string.bar_haptic_sub), prefs.bool("bar.gesture_haptic", true), Icon.Hand, key = "bar.gesture_haptic") { on ->
            prefs.set("bar.gesture_haptic", on)
            if (on) col.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    private fun buildSidebar() {
        header(getString(R.string.bar_sidebar))
        label(getString(R.string.bar_sidebar_label))
        val gSide = group()
        toggle(gSide, getString(R.string.bar_sidebar_enable), getString(R.string.bar_sidebar_enable_sub), prefs.bool("bar.sidebar_on", false), Icon.Sliders, key = "bar.sidebar_on") { on ->
            prefs.set("bar.sidebar_on", on)
            Listener.instance?.barSidebar?.sync()
        }
        val side = prefs.str("bar.sidebar_side", "right")
        row(gSide, getString(R.string.bar_side), if (side == "left") getString(R.string.bar_left) else getString(R.string.bar_right), icon = Icon.Home, key = "bar.sidebar_side") {
            val opts = arrayOf(getString(R.string.bar_right), getString(R.string.bar_left))
            val vals = arrayOf("right", "left")
            AlertDialog.Builder(this).setTitle(getString(R.string.bar_side))
                .setSingleChoiceItems(opts, if (side == "left") 1 else 0) { d, which ->
                    prefs.set("bar.sidebar_side", vals[which])
                    Listener.instance?.barSidebar?.sync()
                    d.dismiss()
                    rebuild()
                }.show()
        }

        colorRow(gSide, R.string.bar_side_color, "bar.sidebar_color", prefs.sidebarColor)
        sliderRow(gSide, getString(R.string.bar_columns), "bar.sidebar_cols", 1, 4, 2, "")
        sliderRow(gSide, getString(R.string.bar_rows), "bar.sidebar_rows", 1, 7, 4, "")
        sliderRow(gSide, getString(R.string.bar_reach), "bar.sidebar_reach", 24, 72, 44, " dp")
        note(getString(R.string.bar_drag_help))
        if (!android.provider.Settings.canDrawOverlays(this) || !Listener.connected)
            row(group(), getString(R.string.page_grants), getString(R.string.bar_side_need), icon = Icon.Info, key = "bar.sidebar_grant") {
                visit(Pane::class.java, Pane.GRANTS)
            }
        label(getString(R.string.bar_tools))
        val gTools = group()
        val dock = BarAppDock(this)
        row(gTools, getString(R.string.bar_dock), getString(R.string.bar_pinned, dock.apps().size), icon = Icon.Home, key = "bar.dock") {
            pickDockApps(dock)
        }
        val snippets = BarSnippets(this)
        row(gTools, getString(R.string.bar_snips), getString(R.string.bar_snip_count, snippets.list().size),
            icon = Icon.Copy, key = "bar.snips") { manageSnippets(snippets) }
    }

    private fun buildHub() {
        header(getString(R.string.tab_bar))
        val listener = Listener.instance
        val tools = group()
        val snippets = BarSnippets(this)
        row(tools, getString(R.string.bar_snips), getString(R.string.bar_snip_count, snippets.list().size), icon = Icon.Copy) {
            manageSnippets(snippets)
        }
        if (listener == null || !Listener.connected) {
            row(tools, getString(R.string.page_grants), getString(R.string.bar_service_required), icon = Icon.Info) {
                visit(Pane::class.java, Pane.GRANTS)
            }
        } else {
            row(tools, getString(if (listener.recordingMemo) R.string.t_stop else R.string.bar_voice), icon = Icon.Play, key = "bar.memo") {
                if (!listener.recordingMemo && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), MEMO)
                else { listener.memo(); rebuild() }
            }
            row(tools, getString(R.string.bar_sleep_option), icon = Icon.Moon, key = "bar.sleep") {
                val values = listOf(15, 30, 60)
                AlertDialog.Builder(this).setTitle(R.string.bar_sleep_option)
                    .setItems(values.map { getString(R.string.bar_sleep_minutes, it) }.toTypedArray()) { _, n ->
                        Listener.instance?.startSleep(values[n])
                        rebuild()
                    }.show()
            }
        }
        val minutes = listener?.remainingSleep() ?: 0
        if (minutes > 0) row(tools, getString(R.string.bar_cancel_sleep), getString(R.string.bar_sleep_minutes, minutes), icon = Icon.Moon) {
            Listener.instance?.cancelSleep()
            rebuild()
        }
        val dock = BarAppDock(this)
        label(getString(R.string.bar_dock))
        val apps = group()
        row(apps, getString(R.string.bar_pick_dock), icon = Icon.Plus) { pickDockApps(dock) }
        for (pkg in dock.apps()) {
            val name = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
            row(apps, name, icon = Icon.Open) {
                if (dock.launch(pkg)) finish() else toast(getString(R.string.bar_app_missing))
            }
        }
        label(getString(R.string.bar_history_title))
        val history = listener?.historyEntries().orEmpty()
        if (history.isEmpty()) note(getString(R.string.bar_history_empty))
        else {
            val g = group()
            row(g, getString(R.string.bar_clear), icon = Icon.Trash, key = "bar.clear") {
                clearBarHistory(this)
                rebuild()
            }
            for (item in history) {
                row(g, item.title.ifBlank { item.app }, item.text, icon = Icon.Bell) {
                    AlertDialog.Builder(this).setTitle(item.app).setMessage(item.text)
                        .setNegativeButton(R.string.close, null)
                        .setPositiveButton(R.string.delete) { _, _ ->
                            Listener.instance?.removeHistory(item)
                            rebuild()
                        }.show()
                }
            }
        }
    }

    private fun preview(mood: Island.EyeMood) {
        face?.preview(mood)
        if (prefs.idleEyes && prefs.idleShape == "pill") Listener.instance?.island?.setEyeMood(mood, 4000L)
    }

    private fun buildSimulator() {
        header(getString(R.string.bar_sim))
        showFace()
        val message = small("").apply { tag = "bar.test_message"; visibility = android.view.View.GONE }
        col.addView(message)
        label(getString(R.string.bar_sim_label))
        val g = group()
        row(g, getString(R.string.bar_sim_message), getString(R.string.bar_sim_message_sub), icon = Icon.Bell, key = "bar.sim_message") {
            val listener = Listener.instance
            face?.preview(Island.EyeMood.NORMAL, glance = true)
            message.text = getString(R.string.bar_pair, getString(R.string.test_title), getString(R.string.bar_local_message))
            message.visibility = android.view.View.VISIBLE
            if (listener?.island != null) {
                listener.island?.glanceOnNotif()
                listener.test()
            }
        }
        row(g, getString(R.string.bar_sim_charge), getString(R.string.bar_sim_charge_sub), icon = Icon.Battery, key = "bar.sim_charge") {
            preview(Island.EyeMood.CHARGING)
        }
        row(g, getString(R.string.bar_sim_call), icon = Icon.Bell, key = "bar.sim_call") {
            preview(Island.EyeMood.RINGING)
        }
        row(g, getString(R.string.bar_music_eyes), icon = Icon.Play, key = "bar.sim_music") {
            preview(Island.EyeMood.MUSIC)
        }
        row(g, getString(R.string.bar_sim_timer), getString(R.string.bar_sim_timer_sub), icon = Icon.Timer, key = "bar.sim_timer") {
            preview(Island.EyeMood.TIMER_DONE)
        }
    }

    private fun sliderRow(g: LinearLayout, title: String, key: String, min: Int, max: Int, def: Int, unit: String) {
        val cur = prefs.int(key, def).coerceIn(min, max)
        val labelView = small(getString(R.string.bar_slider, title, cur, unit)).apply { setPadding(dpi(16f), dpi(12f), dpi(16f), dpi(4f)) }
        val seek = SeekBar(this).apply {
            tag = key
            contentDescription = title
            this.max = max - min
            progress = cur - min
            setPadding(dpi(16f), 0, dpi(16f), dpi(12f))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = min + p
                    labelView.text = getString(R.string.bar_slider, title, v, unit)
                    prefs.set(key, v)
                    face?.invalidate()
                    if (!key.startsWith("bar.sidebar_")) Listener.instance?.island?.refresh()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    if (key.startsWith("bar.sidebar_")) Listener.instance?.barSidebar?.sync()
                    else changed()
                }
            })
        }
        g.addView(labelView)
        g.addView(seek)
    }

    private fun manageSnippets(store: BarSnippets) {
        val entries = store.list()
        AlertDialog.Builder(this).setTitle(R.string.bar_snips)
            .setItems(entries.map { it.first }.toTypedArray()) { _, index ->
                val entry = entries[index]
                AlertDialog.Builder(this).setTitle(entry.first).setMessage(entry.second)
                    .setPositiveButton(R.string.copy) { _, _ -> store.copy(entry.second); toast(getString(R.string.copied)) }
                    .setNeutralButton(R.string.delete) { _, _ ->
                        store.remove(index, entry)
                        Listener.instance?.island?.refresh()
                        rebuild()
                    }.setNegativeButton(R.string.cancel, null).show()
            }.setPositiveButton(R.string.bar_snip_add) { _, _ ->
                if (entries.size >= BarSnippets.MAX) toast(getString(R.string.bar_snip_full))
                else newSnippet(store)
            }.setNegativeButton(R.string.close, null).show()
    }

    private fun newSnippet(store: BarSnippets) {
        fun field(hintId: Int, max: Int) = android.widget.EditText(this).apply {
            setHint(hintId)
            filters = arrayOf(android.text.InputFilter.LengthFilter(max))
        }
        val label = field(R.string.bar_snip_label, 60).apply { setSingleLine() }
        val body = field(R.string.bar_snip_text, 4000).apply { maxLines = 6 }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(16f), 0, dpi(16f), 0)
            addView(label)
            addView(body)
        }
        val dialog = AlertDialog.Builder(this).setTitle(R.string.bar_snip_add)
            .setView(form).setPositiveButton(R.string.save, null).setNegativeButton(R.string.cancel, null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (body.text.isBlank()) body.error = getString(R.string.bar_snip_empty)
            else if (store.add(label.text.toString(), body.text.toString())) {
                Listener.instance?.island?.refresh()
                dialog.dismiss()
                rebuild()
            } else toast(getString(R.string.bar_snip_full))
        }
    }

    private fun pickQuietApps() {
        val apps = launcherApps()
        val profiles = BarProfiles(this)
        val checked = BooleanArray(apps.size) { profiles.isQuietProfile(apps[it].first) }
        AlertDialog.Builder(this).setTitle(R.string.bar_muted_apps)
            .setMultiChoiceItems(apps.map { it.second }.toTypedArray(), checked) { _, which, muted ->
                profiles.setMode(apps[which].first, if (muted) "focus" else "normal")
            }.setPositiveButton(R.string.close, null).show()
    }

    private fun launcherApps() = launcherApps(this)

    private fun pickDockApps(dock: BarAppDock) {
        val resolved = launcherApps()
        val pinned = dock.apps().toMutableSet()
        val labels = resolved.map { it.second }.toTypedArray()
        val checked = BooleanArray(resolved.size) { resolved[it].first in pinned }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.bar_pick_dock))
            .setMultiChoiceItems(labels, checked) { dialog, which, isChecked ->
                val pkg = resolved[which].first
                if (isChecked && dock.apps().size >= 8) {
                    (dialog as AlertDialog).listView.setItemChecked(which, false)
                    toast(getString(R.string.bar_dock_full))
                } else if (isChecked) dock.pin(pkg) else dock.unpin(pkg)
            }
            .setPositiveButton(R.string.close) { _, _ ->
                Listener.instance?.island?.refresh()
                Listener.instance?.barSidebar?.sync()
                rebuild()
            }
            .show()
    }

    companion object {
        private const val BLUETOOTH = 202
        private const val MEMO = 203
        const val MODE = "bar_mode"
        const val MODE_EYES = "eyes"
        const val MODE_AUTO = "auto"
        const val MODE_SIDEBAR = "sidebar"
        const val MODE_HUB = "hub"
        const val MODE_SIM = "sim"
    }
}

package id.bar.island

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.Toast
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

// Real Smart Sidebar (Bilah Samping ala Infinix/ColorOS): swipe inward or tap handle, real app icons, tap-outside close
class BarSidebar(
    private val ctx: Context,
    private val prefs: Prefs,
    private val dock: BarAppDock,
    private val onVoiceMemo: () -> Unit,
    private val isRecording: () -> Boolean,
    private val onTorch: () -> Unit
) {
    private var wm: WindowManager? = null
    internal var handleView: View? = null
        private set
    internal val attached get() = handleView != null
    internal var panelView: View? = null
        private set
    private var handleParams: WindowManager.LayoutParams? = null

    @SuppressLint("ClickableViewAccessibility")
    fun sync() {
        detach()
        if (!prefs.enabled || !prefs.bool("bar.sidebar_on", false)) return
        if (!Settings.canDrawOverlays(ctx)) return
        val manager = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm = manager
        val d = ctx.resources.displayMetrics.density
        val isLeft = prefs.str("bar.sidebar_side", "right") == "left"
        val savedY = prefs.int("bar.sidebar_y", 0)

        val dm = ctx.resources.displayMetrics
        val reach = prefs.int("bar.sidebar_reach", 44).coerceIn(24, 72)
        val halfH = (dm.heightPixels / 2 - (64 * d).toInt()).coerceAtLeast(0)
        val fromEdge = if (isLeft) 1 else -1
        val handle = FrameLayout(ctx).apply {
            contentDescription = ctx.getString(R.string.bar_sidebar)
            isFocusable = true
            val grip = View(ctx).apply {
                background = GradientDrawable().apply {
                    setColor(prefs.sidebarColor)
                    cornerRadius = 5f * d
                    setStroke(d.toInt().coerceAtLeast(1), Color.argb(145, 234, 250, 255))
                }
            }
            // Visible inside the screen even with curved glass or a thick case.
            addView(grip, FrameLayout.LayoutParams((7 * d).toInt(), (74 * d).toInt(),
                Gravity.CENTER_VERTICAL or if (isLeft) Gravity.LEFT else Gravity.RIGHT).apply {
                val inset = ((reach * 0.32f) * d).toInt()
                if (isLeft) leftMargin = inset else rightMargin = inset
            })
            if (android.os.Build.VERSION.SDK_INT >= 29) addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                v.systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, v.width, v.height))
            }
            setOnClickListener { if (panelView == null) openPanel() else closePanel() }
            var downX = 0f
            var downY = 0f
            var startY = 0
            var axis = 0
            setOnTouchListener { _, ev ->
                val lp = handleParams ?: return@setOnTouchListener false
                val dx = (ev.rawX - downX) * fromEdge
                val dy = ev.rawY - downY
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = ev.rawX
                        downY = ev.rawY
                        startY = lp.y
                        axis = 0
                        grip.alpha = 1f
                    }
                    MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                        if (axis == 0) {
                            if (dx > 7 * d && dx >= abs(dy) * 0.65f) {
                                axis = 1
                                openPanel(pulling = true)
                            } else if (abs(dy) > 14 * d && abs(dy) > abs(dx) * 1.55f) {
                                axis = 2
                                closePanel()
                            }
                        }
                        if (axis == 1) {
                            val progress = (dx / (88 * d)).coerceIn(0f, 1f)
                            panelView?.translationX = -fromEdge * (1f - progress) * (panelView?.layoutParams?.width ?: 0)
                            panelView?.alpha = 0.6f + 0.4f * progress
                        } else if (axis == 2) {
                            lp.y = (startY + dy.toInt()).coerceIn(-halfH, halfH)
                            runCatching { manager.updateViewLayout(this, lp) }
                        }
                        if (ev.actionMasked == MotionEvent.ACTION_UP) {
                            when (axis) {
                                1 -> if (dx >= 18 * d) reveal() else closePanel()
                                2 -> prefs.set("bar.sidebar_y", lp.y)
                                else -> if (abs(dx) < 12 * d && abs(dy) < 14 * d) performClick()
                            }
                        }
                    }
                    MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> {
                        if (axis == 1) closePanel()
                        if (axis == 2) {
                            lp.y = startY
                            runCatching { manager.updateViewLayout(this, lp) }
                        }
                        axis = -1
                    }
                }
                true
            }
        }
        val params = WindowManager.LayoutParams(
            (reach * d).toInt(), (108 * d).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (isLeft) Gravity.LEFT else Gravity.RIGHT) or Gravity.CENTER_VERTICAL
            y = savedY.coerceIn(-halfH, halfH)
        }
        handleParams = params
        runCatching {
            manager.addView(handle, params)
            handleView = handle
        }
    }

    fun previewTint() {
        val handle = handleView as? FrameLayout ?: return
        (handle.getChildAt(0).background as? GradientDrawable)?.setColor(prefs.sidebarColor)
    }

    private fun reveal() {
        val panel = panelView ?: return
        if (prefs.calm) { panel.translationX = 0f; panel.alpha = 1f }
        else panel.animate().translationX(0f).alpha(1f).setDuration(145).start()
    }

    // The panel observes outside touches only. Its children handle clicks and scrolling.
    @SuppressLint("ClickableViewAccessibility")
    private fun openPanel(pulling: Boolean = false, all: Boolean = false) {
        closePanel()
        val manager = wm ?: return
        val d = ctx.resources.displayMetrics.density
        val isLeft = prefs.str("bar.sidebar_side", "right") == "left"
        val pm = ctx.packageManager
        val dm = ctx.resources.displayMetrics
        val cols = prefs.int("bar.sidebar_cols", 2).coerceIn(1, 4)
        val rows = prefs.int("bar.sidebar_rows", 4).coerceIn(1, 7)
        val tint = prefs.sidebarColor
        val cellH = (82 * d * ctx.resources.configuration.fontScale.coerceIn(1f, 1.4f)).toInt()
        val pad = (8 * d).toInt()
        val maxH = (dm.heightPixels * 0.82f).toInt()
        val widthPx = minOf((90 * d).toInt() * cols + pad * 2, dm.widthPixels - 4 * pad)
        val heightPx: Int
        fun chip(title: String, icon: android.graphics.drawable.Drawable?, id: String, click: () -> Unit) =
            TextView(ctx).apply {
                tag = id
                text = title
                contentDescription = title
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 11f
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(pad / 2, pad, pad / 2, pad / 2)
                val size = (30 * d).toInt()
                icon?.setBounds(0, 0, size, size)
                setCompoundDrawables(null, icon, null, null)
                compoundDrawablePadding = pad / 2
                background = android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x44ffffff), null, null)
                setOnClickListener { click() }
            }
        fun tool(title: Int, icon: Icon, id: String, run: () -> Unit) =
            chip(ctx.getString(title), IconDrawable(icon, Color.WHITE, (26*d).toInt()), id, run)
        fun launch(pkg: String) {
            closePanel()
            if (!dock.launch(pkg)) Toast.makeText(ctx, R.string.bar_no_launch, Toast.LENGTH_SHORT).show()
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(Color.argb(248, 10 + Color.red(tint) / 5, 14 + Color.green(tint) / 5, 23 + Color.blue(tint) / 5))
                cornerRadius = 22f * d
                setStroke(d.toInt().coerceAtLeast(1), tint)
            }
            setOnTouchListener { _, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) { closePanel(); true } else false
            }
        }
        if (all) {
            val barH = (48*d).toInt()
            val back = TextView(ctx).apply {
                text = ctx.getString(R.string.back)
                tag = "bar.side.back"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setOnClickListener { openPanel() }
            }
            root.addView(back, -1, barH)
            val apps = launcherApps(ctx)
            val grid = GridView(ctx).apply {
                tag = "bar.side.apps"
                numColumns = cols
                adapter = object : BaseAdapter() {
                    override fun getCount() = apps.size
                    override fun getItem(position: Int) = apps[position]
                    override fun getItemId(position: Int) = position.toLong()
                    override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                        val (pkg, name) = getItem(position)
                        return chip(name, runCatching { pm.getApplicationIcon(pkg) }.getOrNull(), pkg) {
                            launch(pkg)
                        }.apply { layoutParams = android.widget.AbsListView.LayoutParams(-1, cellH) }
                    }
                }
            }
            root.addView(grid, -1, -1)
            heightPx = minOf(maxH, 2 * pad + barH + rows * cellH)
        } else {
            val tools = mutableListOf(
                tool(R.string.bar_all_apps, Icon.Layers, "bar.side.all") { openPanel(all = true) },
                tool(R.string.bar_lock, Icon.Lock, "bar.side.lock") { closePanel(); lockScreen() },
                tool(R.string.k_torch, Icon.Torch, "bar.side.torch") { closePanel(); onTorch() },
                tool(if (isRecording()) R.string.t_stop else R.string.bar_voice, Icon.Buzz, "bar.side.record") {
                    closePanel(); onVoiceMemo()
                }
            )
            for (pkg in dock.apps()) {
                val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: continue
                tools.add(chip(pm.getApplicationLabel(info).toString(), info.loadIcon(pm), pkg) { launch(pkg) })
            }
            tools.add(tool(R.string.bar_dock, Icon.Plus, "bar.side.dock") {
                closePanel()
                ctx.startActivity(Intent(ctx, BarSettingsActivity::class.java)
                    .putExtra(BarSettingsActivity.MODE, BarSettingsActivity.MODE_SIDEBAR)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            })
            val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            for (items in tools.chunked(cols)) {
                val row = LinearLayout(ctx).apply { weightSum = cols.toFloat() }
                items.forEach { row.addView(it, LinearLayout.LayoutParams(0, cellH, 1f)) }
                list.addView(row, -1, cellH)
            }
            root.addView(ScrollView(ctx).apply { addView(list) }, -1, -1)
            heightPx = minOf(maxH, 2 * pad + minOf(rows, list.childCount) * cellH)
        }
        val params = WindowManager.LayoutParams(widthPx, heightPx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT).apply {
            gravity = (if (isLeft) Gravity.LEFT else Gravity.RIGHT) or Gravity.CENTER_VERTICAL
            x = (10 * d).toInt()
            val maxY = ((dm.heightPixels - height) / 2 - (32 * d).toInt()).coerceAtLeast(0)
            y = (handleParams?.y ?: 0).coerceIn(-maxY, maxY)
        }
        runCatching {
            manager.addView(root, params)
            panelView = root
            if (!pulling) {
                root.translationX = (if (isLeft) -28 else 28) * d
                reveal()
            }
        }
    }

    private fun lockScreen() {
        val access = Access.instance
        val reason = when {
            android.os.Build.VERSION.SDK_INT < 28 -> R.string.bar_lock_version
            access == null -> R.string.bar_lock_need
            access.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) -> return
            else -> R.string.bar_lock_failed
        }
        Toast.makeText(ctx, reason, Toast.LENGTH_LONG).show()
        if (reason == R.string.bar_lock_need) Access.openSettings(ctx)
    }

    fun closePanel() {
        val p = panelView
        p?.animate()?.cancel()
        if (p != null) runCatching { wm?.removeViewImmediate(p) }
        panelView = null
    }

    fun detach() {
        closePanel()
        val h = handleView
        if (h != null) runCatching { wm?.removeViewImmediate(h) }
        handleParams = null
        handleView = null
    }
}

// Only apps with a launcher entry in the current Android profile.
internal fun launcherApps(ctx: Context): List<Pair<String, String>> {
    val pm = ctx.packageManager
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .distinctBy { it.activityInfo.packageName }
        .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        .sortedBy { it.second.lowercase() }
}

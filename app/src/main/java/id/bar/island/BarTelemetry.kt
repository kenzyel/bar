package id.bar.island

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import kotlin.math.abs

class BarTelemetry(private val ctx: Context) {
    private val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private var lastRx = -1L
    private var lastAt = 0L
    private var sampledAt = 0L
    private var cached = ""

    fun summary(): String {
        val stamp = android.os.SystemClock.elapsedRealtime()
        if (cached.isNotEmpty() && stamp - sampledAt < 900L) return cached
        val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val pct = if (level >= 0) (level * 100 / scale).coerceIn(0, 100) else 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val mv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val temp = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val ua = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val watts = if (charging && mv > 0 && ua != Int.MIN_VALUE) abs(ua.toLong() * mv.toLong()) / 1_000_000_000f else 0f

        val pwr = if (charging && watts > 0.1f) ctx.getString(R.string.bar_chg) + " ${"%.1f".format(watts)}W" else ctx.getString(R.string.bar_batt)
        sampledAt = stamp
        cached = "$pwr $pct% · ${"%.1f".format(temp)}°C · ${netRate()}"
        return cached
    }

    private fun netRate(): String {
        val rx = TrafficStats.getTotalRxBytes()
        val now = android.os.SystemClock.elapsedRealtime()
        if (rx < 0) return "—"
        if (lastRx < 0 || now <= lastAt) {
            lastRx = rx
            lastAt = now
            return "—"
        }
        val dt = ((now - lastAt) / 1000.0).coerceAtLeast(0.2)
        val bps = ((rx - lastRx).coerceAtLeast(0L) / dt).toLong()
        lastRx = rx
        lastAt = now
        val kb = bps / 1024.0
        return if (kb >= 1024.0) "${"%.1f".format(kb / 1024.0)} MB/s" else "${"%.0f".format(kb)} KB/s"
    }
}

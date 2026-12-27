package id.bar.island

import android.content.Context
import android.widget.Toast

// Charging reminder (80%, 85%, 90% or off)
class BarChargeGuard(private val ctx: Context, private val prefs: Prefs) {
    private var alertedThisCycle = false
    private var previousLimit = limitPct()

    fun reset() { alertedThisCycle = false }

    fun limitPct(): Int = prefs.int(KEY, 85)

    fun cycleLimit(): Int {
        val next = when (limitPct()) {
            80 -> 85
            85 -> 90
            90 -> 0
            else -> 80
        }
        prefs.set(KEY, next)
        alertedThisCycle = false
        return next
    }

    fun onBattery(level: Int, charging: Boolean, onAlert: (String) -> Unit) {
        if (!charging) {
            alertedThisCycle = false
            return
        }
        val lim = limitPct()
        if (previousLimit != lim) { alertedThisCycle = false; previousLimit = lim }
        if (lim in 50..100 && level >= lim && !alertedThisCycle) {
            alertedThisCycle = true
            val msg = ctx.getString(R.string.bar_charge_hit, lim, level)
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            onAlert(msg)
        }
    }

    companion object {
        private const val KEY = "bar.charge_limit"
    }
}

package id.bar.island

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

// Mode Saku: hides Bar when proximity sensor detects pocket
class BarPocketMode(ctx: Context, private val onPocketChanged: (Boolean) -> Unit) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private var active = false
    var inPocket = false
        private set
    val available get() = sensor != null

    fun setEnabled(enable: Boolean) {
        if (enable == active) return
        active = false
        if (enable && sensor != null) {
            active = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        } else {
            sm.unregisterListener(this)
            if (inPocket) {
                inPocket = false
                onPocketChanged(false)
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!active) return
        val s = sensor ?: return
        val dist = event?.values?.firstOrNull() ?: return
        val near = dist < s.maximumRange.coerceAtMost(5f)
        if (near != inPocket) {
            inPocket = near
            onPocketChanged(near)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

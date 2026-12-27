package id.bar.island

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build

class BarBluetooth(private val ctx: Context, private val onEvent: (String) -> Unit) {
    var lastDevice = ""
        private set
    private var current: BluetoothDevice? = null
    private var registered = false

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!registered || !allowed(ctx)) return
            val dev = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
            } ?: return
            val name = try { dev.name } catch (_: SecurityException) { stop(); return }
            val label = name?.takeIf { it.isNotBlank() } ?: "Bluetooth"
            if (intent.action == BluetoothDevice.ACTION_ACL_DISCONNECTED) {
                if (dev != current) return
                current = null
                lastDevice = ""
                onEvent(ctx.getString(R.string.bar_disconnected, label))
                return
            }
            val level = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
            if (level !in 0..100 && intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
            current = dev
            lastDevice = if (level in 0..100) "$label · $level%" else ctx.getString(R.string.bar_connected, label)
            onEvent(lastDevice)
        }
    }

    fun start() {
        if (!allowed(ctx)) return stop()
        if (registered) return
        val f = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
        }
        try {
            if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(rx, f, Context.RECEIVER_EXPORTED)
            else @Suppress("UnspecifiedRegisterReceiverFlag") ctx.registerReceiver(rx, f)
            registered = true
        } catch (_: SecurityException) { stop() }
    }

    fun stop() {
        if (registered) runCatching { ctx.unregisterReceiver(rx) }
        registered = false
        current = null
        lastDevice = ""
    }

    companion object {
        fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 31 ||
            ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }
}

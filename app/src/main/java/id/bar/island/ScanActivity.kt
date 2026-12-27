package id.bar.island

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

// QR from the island
class ScanActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) { finish(); return }
        if (!Scan.available(this)) {
            Toast.makeText(this, getString(R.string.qr_unavailable), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        var showingResult = false
        Scan.qr(this, done = { raw ->
            if (raw.isNullOrBlank() || isFinishing || isDestroyed) return@qr
            val listener = Listener.instance
            if (listener?.island != null) listener.scanned(raw)
            else {
                showingResult = true
                android.app.AlertDialog.Builder(this)
                    .setTitle(R.string.qr_read)
                    .setMessage(raw)
                    .setPositiveButton(R.string.copy) { _, _ ->
                        getSystemService(android.content.ClipboardManager::class.java)
                            .setPrimaryClip(android.content.ClipData.newPlainText("Bar", raw))
                    }
                    .setNegativeButton(R.string.close, null)
                    .setOnDismissListener { finish() }
                    .show()
            }
        }) { if (!showingResult) finish() }
    }
}

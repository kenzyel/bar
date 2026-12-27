package id.bar.island

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ProgressBar
import android.widget.Toast
import kotlin.concurrent.thread

// Share to the shelf. Keep the activity (and its temporary URI grants) alive during the copy.
class ShareActivity : Activity() {
    private var copy: Copy? = null

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prev = lastNonConfigurationInstance as? Copy
        if (prev != null) { attach(prev); return }
        val i = intent
        val files = when (i.action) {
            Intent.ACTION_SEND_MULTIPLE -> {
                val list: List<Uri>? = if (Build.VERSION.SDK_INT >= 33)
                    i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                list.orEmpty()
            }
            Intent.ACTION_SEND -> {
                val stream: Uri? = if (Build.VERSION.SDK_INT >= 33)
                    i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else i.getParcelableExtra(Intent.EXTRA_STREAM)
                listOfNotNull(stream)
            }
            else -> emptyList()
        }
        if (files.size > Shelf.MAX_ITEMS) { done(getString(R.string.bar_shelf_batch)); return }
        if (files.isNotEmpty()) {
            attach(Copy(applicationContext, files))
            return
        }
        val text = when (i.action) {
            Intent.ACTION_SEND -> i.getCharSequenceExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_PROCESS_TEXT -> i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            else -> null
        }?.toString().orEmpty()
        if (text.isBlank()) { done(getString(R.string.shelf_failed)); return }
        Shelf(this).addText(text)
        done(getString(if (text.length > Shelf.MAX_TEXT) R.string.bar_shelf_cut else R.string.shelf_saved))
    }

    private fun attach(job: Copy) {
        copy = job
        setContentView(ProgressBar(this).apply { contentDescription = getString(R.string.bar_copying) },
            android.view.ViewGroup.LayoutParams(-2, -2))
        job.deliver = ::done
        job.result?.let(::done)
    }

    override fun onRetainNonConfigurationInstance(): Any? = copy

    override fun onDestroy() {
        copy?.deliver = null
        super.onDestroy()
    }

    private fun done(msg: String) {
        if (!Listener.shelved(msg)) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        finish()
    }

    private class Copy(ctx: Context, files: List<Uri>) {
        var deliver: ((String) -> Unit)? = null
        var result: String? = null

        init {
            thread(name = "BarShelfCopy") {
                val shelf = Shelf(ctx)
                var tooBig = 0
                val saved = files.count { uri ->
                    runCatching { shelf.addFile(uri) { tooBig++ } }.getOrNull() != null
                }
                val msg = when {
                    saved == files.size -> ctx.getString(R.string.shelf_saved)
                    saved > 0 -> ctx.getString(R.string.bar_partial, saved, files.size)
                    tooBig == files.size -> ctx.getString(R.string.shelf_too_big)
                    else -> ctx.getString(R.string.shelf_failed)
                }
                Handler(Looper.getMainLooper()).post {
                    result = msg
                    deliver?.invoke(msg)
                }
            }
        }
    }
}

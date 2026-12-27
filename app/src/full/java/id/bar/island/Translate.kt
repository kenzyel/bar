package id.bar.island

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale

// On-device translation; text never leaves the phone
object Translator {
    fun available(context: Context) = true

    // Shelf and other entry points
    fun offer(context: Context, text: String): Boolean {
        context.startActivity(Intent(context, TranslateActivity::class.java).putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    // Keep complete sentences together when possible and never split a surrogate pair.
    internal fun chunks(text: String): List<String> {
        val parts = ArrayList<String>()
        var start = 0
        while (text.length - start > 5000) {
            val last = start + 4999
            val range = last downTo start + 2500
            val cut = range.firstOrNull { text[it] in ".!?\n" } ?: range.firstOrNull { text[it].isWhitespace() }
            var end = (cut ?: last) + 1
            if (text[end - 1].isHighSurrogate()) end--
            parts.add(text.substring(start, end))
            start = end
        }
        if (start < text.length) parts.add(text.substring(start))
        return parts
    }

    fun target(): String {
        val lang = Locale.getDefault().language.let { if (it == "in") "id" else it }
        return TranslateLanguage.fromLanguageTag(lang) ?: TranslateLanguage.ENGLISH
    }

    fun run(context: Context, text: String, askDownload: (Long, () -> Unit) -> Unit, done: (String?, String?) -> Unit) {
        val languageId = LanguageIdentification.getClient()
        languageId.identifyLanguage(text.take(5000))
            .addOnCompleteListener { languageId.close() }
            .addOnSuccessListener { tag ->
                val src = TranslateLanguage.fromLanguageTag(if (tag == "und") "en" else tag) ?: TranslateLanguage.ENGLISH
                var dst = target()
                if (src == dst) dst = if (dst == TranslateLanguage.ENGLISH) TranslateLanguage.INDONESIAN else TranslateLanguage.ENGLISH
                val mm = RemoteModelManager.getInstance()
                val need = listOf(src, dst).filter { it != TranslateLanguage.ENGLISH }.map { TranslateRemoteModel.Builder(it).build() }
                mm.getDownloadedModels(TranslateRemoteModel::class.java).addOnSuccessListener { have ->
                    val missing = need.filter { m -> have.none { it.language == m.language } }
                    val go = {
                        val tr = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(src).setTargetLanguage(dst).build())
                        tr.downloadModelIfNeeded(DownloadConditions.Builder().build())
                            .addOnSuccessListener {
                                val chunks = chunks(text)
                                val translated = ArrayList<String>()
                                fun next(index: Int) {
                                    if (context is Activity && (context.isFinishing || context.isDestroyed)) {
                                        tr.close()
                                        return
                                    }
                                    if (index == chunks.size) {
                                        tr.close()
                                        done(translated.joinToString("\n"), "$src \u2192 $dst")
                                        return
                                    }
                                    tr.translate(chunks[index])
                                        .addOnSuccessListener { out -> translated.add(out); next(index + 1) }
                                        .addOnFailureListener { tr.close(); done(null, null) }
                                }
                                next(0)
                            }
                            .addOnFailureListener { done(null, null); tr.close() }
                        Unit
                    }
                    if (missing.isEmpty()) go() else askDownload(missing.size * 30L, go)
                }.addOnFailureListener { done(null, null) }
            }
            .addOnFailureListener { done(null, null) }
    }
}

// Text selection: Translate (Tepi)
class TranslateActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            ?: intent.getStringExtra(Intent.EXTRA_TEXT) ?: run { finish(); return }
        if (text.isBlank()) { finish(); return }
        Translator.run(this, text, askDownload = { mb, go ->
            if (isFinishing || isDestroyed) return@run
            // System dialog style, follows light and dark
            AlertDialog.Builder(this, if (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES)
                android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle(R.string.tr_download)
                .setMessage(getString(R.string.tr_download_sub, mb))
                .setPositiveButton(R.string.tr_download_ok) { _, _ ->
                    android.widget.Toast.makeText(this, R.string.tr_downloading, android.widget.Toast.LENGTH_LONG).show()
                    go()
                }
                .setNegativeButton(R.string.cancel) { _, _ -> finish() }
                .setOnCancelListener { finish() }
                .show()
        }) { out, pair ->
            if (isFinishing || isDestroyed) return@run
            if (out == null) {
                android.widget.Toast.makeText(this, R.string.tr_failed, android.widget.Toast.LENGTH_SHORT).show()
            } else if (!Listener.translated(text, out, pair ?: "")) {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Bar", out))
                android.widget.Toast.makeText(this, R.string.copied, android.widget.Toast.LENGTH_SHORT).show()
            }
            finish()
        }
    }
}

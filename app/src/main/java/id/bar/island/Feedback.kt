package id.bar.island

import android.content.Intent
import android.net.Uri

// Send feedback directly to developer email.
object Feedback {
    const val EMAIL = "sandifadel739@gmail.com"

    fun chooser(report: String, title: String): Intent {
        val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL"))
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(EMAIL))
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TEXT, report)
        return Intent.createChooser(mail, title)
    }
}

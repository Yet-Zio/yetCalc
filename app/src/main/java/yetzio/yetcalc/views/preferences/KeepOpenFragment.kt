package yetzio.yetcalc.views.preferences

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceFragmentCompat
import yetzio.yetcalc.R
import yetzio.yetcalc.views.SettingsActivity

fun Fragment.openLink(address: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, address.toUri()))
    } catch (_: ActivityNotFoundException) {
        // No browser on this device
    }
}

/** What the campaign Keep Android Open is about, and how to help. The app only opens the links when they are tapped. */
class KeepOpenFragment : PreferenceFragmentCompat() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(preferenceManager.context)
        row(group(R.string.keep_open_what), getString(R.string.keep_open_what_text))
        row(group(R.string.keep_open_why), getString(R.string.keep_open_why_text))
        row(group(R.string.keep_open_choice), getString(R.string.keep_open_choice_text))
        val help = group(R.string.keep_open_help)
        for (text in listOf(R.string.keep_open_help_store, R.string.keep_open_help_sign, R.string.keep_open_help_write)) row(help, getString(text))
        val more = group(R.string.keep_open_more)
        row(more, getString(R.string.keep_open_visit), "keepandroidopen.org", R.drawable.ic_language_24) { openLink("https://keepandroidopen.org/") }
        row(more, getString(R.string.keep_open_google), "developer.android.com", R.drawable.round_info_24) { openLink("https://developer.android.com/developer-verification") }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? SettingsActivity)?.setTitle(getString(R.string.keep_open))
    }
}

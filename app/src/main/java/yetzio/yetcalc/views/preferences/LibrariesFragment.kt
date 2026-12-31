package yetzio.yetcalc.views.preferences

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import androidx.core.net.toUri
import androidx.core.widget.doAfterTextChanged
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceViewHolder
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import yetzio.yetcalc.R
import yetzio.yetcalc.component.LibraryInfo
import yetzio.yetcalc.component.parseLibraries
import yetzio.yetcalc.views.SettingsActivity

/** Lists the open source libraries in the app. A tap on one shows its licence. */
class LibrariesFragment : PreferenceFragmentCompat() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = preferenceManager.context
        val screen = preferenceManager.createPreferenceScreen(context)
        preferenceScreen = screen

        val json = resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
        val rows = parseLibraries(json).map { it to row(context, it) }

        screen.addPreference(SearchRow(context, "") { text ->
            for ((library, row) in rows) row.isVisible = listOf(library.name, library.authors, library.licenses.joinToString { it.name })
                .any { it.contains(text.trim(), ignoreCase = true) }
        })
        val category = PreferenceCategory(context)
        screen.addPreference(category)
        rows.forEach { (_, row) -> category.addPreference(row) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? SettingsActivity)?.setTitle(getString(R.string.osslicenses))
    }

    private fun row(context: Context, library: LibraryInfo) = Preference(context).apply {
        isPersistent = false
        isIconSpaceReserved = false
        isSingleLineTitle = false
        title = "${library.name} ${library.version}"
        summary = listOf(library.authors, library.licenses.joinToString { it.name }).filter { it.isNotEmpty() }.joinToString("\n")
        setOnPreferenceClickListener { showLicense(library); true }
    }

    private fun showLicense(library: LibraryInfo) {
        val text = library.licenses.joinToString("\n\n") { it.text ?: listOfNotNull(it.name, it.url).joinToString("\n") }
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(library.name)
            .setMessage(text)
            .setPositiveButton(android.R.string.ok, null)
        val link = library.website?.takeIf { it.startsWith("http") }
        if (link != null) dialog.setNeutralButton(R.string.library_website) { _, _ ->
            try {
                startActivity(Intent(Intent.ACTION_VIEW, link.toUri()))
            } catch (_: ActivityNotFoundException) {
                // No browser on this device
            }
        }
        dialog.show()
    }
}

/** A search field that fills a row of the list. */
class SearchRow(context: Context, private val start: String, private val onSearch: (String) -> Unit) : Preference(context) {
    init {
        isPersistent = false
        isSelectable = false
        layoutResource = R.layout.search_row
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val input = holder.findViewById(R.id.searchInput) as EditText
        if (input.tag == null) {
            input.tag = this
            input.setText(start)
            input.doAfterTextChanged { onSearch(it.toString()) }
        }
    }
}

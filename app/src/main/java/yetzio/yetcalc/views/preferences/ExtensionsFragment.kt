package yetzio.yetcalc.views.preferences

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroup
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yetzio.yetcalc.R
import yetzio.yetcalc.dialogs.ListSheet
import yetzio.yetcalc.dialogs.colorButtons
import yetzio.yetcalc.extension.Extension
import yetzio.yetcalc.extension.ExtensionException
import yetzio.yetcalc.extension.ExtensionStore
import yetzio.yetcalc.extension.FieldType
import yetzio.yetcalc.extension.InstalledExtension
import yetzio.yetcalc.extension.MAX_EXTENSION_BYTES
import yetzio.yetcalc.extension.ToolField
import yetzio.yetcalc.extension.extensionIcon
import yetzio.yetcalc.extension.fieldNumber
import yetzio.yetcalc.extension.parseExtension
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.views.SettingsActivity

fun FragmentManager.openSettings(fragment: Fragment) {
    beginTransaction().replace(R.id.settingslyt, fragment).addToBackStack(fragment.javaClass.name).commit()
}

fun PreferenceFragmentCompat.row(group: PreferenceGroup, title: String, summary: String? = null, @DrawableRes icon: Int? = null, onClick: (() -> Unit)? = null) =
    Preference(preferenceManager.context).also { row ->
        row.isPersistent = false
        row.isSingleLineTitle = false
        row.title = title
        row.summary = summary
        row.isIconSpaceReserved = icon != null
        if (icon != null) row.icon = ContextCompat.getDrawable(requireContext(), icon)!!.mutate().apply { setTint(requireContext().getThemeColor(R.attr.calcTextDefaultColor)) }
        row.isSelectable = onClick != null
        if (onClick != null) row.setOnPreferenceClickListener { onClick(); true }
        group.addPreference(row)
    }

fun PreferenceFragmentCompat.group(@StringRes title: Int?) = PreferenceCategory(preferenceManager.context).also {
    if (title != null) it.setTitle(title)
    it.isIconSpaceReserved = false
    preferenceScreen.addPreference(it)
}

/** What an extension brings, for example "3 functions, 2 tools". */
private fun Fragment.summary(extension: Extension): String = listOf(
    R.plurals.extension_functions to extension.functions.size, R.plurals.extension_constants to extension.constants.size,
    R.plurals.extension_keys to extension.keyModes.size, R.plurals.extension_tools to extension.tools.size, R.plurals.extension_modes to extension.modes.size,
    R.plurals.extension_graphs to extension.graphs.size, R.plurals.extension_units to extension.units.size
).filter { it.second > 0 }.joinToString(", ") { (text, count) -> resources.getQuantityString(text, count, count) }

/** The installed extensions, and ways to get more. */
class ExtensionsFragment : PreferenceFragmentCompat() {
    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::import) }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(preferenceManager.context)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? SettingsActivity)?.setTitle(getString(R.string.extensions))
    }

    override fun onStart() {
        super.onStart()
        show()
    }

    private fun show() {
        preferenceScreen.removeAll()
        val installed = group(R.string.extension_installed)
        val all = ExtensionStore.get(requireContext()).all
        for (item in all) row(installed, item.extension.name, listOfNotNull(getString(R.string.extension_off).takeIf { !item.isOn }, summary(item.extension)).joinToString(" · "), extensionIcon(item.extension.icon)) {
            parentFragmentManager.openSettings(ExtensionFragment.of(item.extension.id))
        }
        if (all.isEmpty()) row(installed, getString(R.string.extension_none))
        val more = group(R.string.extension_more)
        row(more, getString(R.string.extension_catalog), getString(R.string.extension_catalog_summary), R.drawable.ic_extension_24) {
            parentFragmentManager.openSettings(ExtensionCatalogFragment())
        }
        row(more, getString(R.string.extension_import), getString(R.string.extension_import_summary), R.drawable.round_upload_file_24) { openFile.launch(arrayOf("*/*")) }
        row(group(null), getString(R.string.extension_safety))
    }

    private fun import(uri: Uri) {
        val resolver = requireContext().applicationContext.contentResolver
        lifecycleScope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching { resolver.openInputStream(uri)!!.use { it.readAtMost(MAX_EXTENSION_BYTES) } }.getOrNull()
            }
            try {
                confirm(parseExtension(content?.toString(Charsets.UTF_8).orEmpty()))
            } catch (e: ExtensionException) {
                val message = when (e.reason) {
                    ExtensionException.Reason.NOT_AN_EXTENSION -> getString(R.string.extension_not_one)
                    ExtensionException.Reason.TOO_NEW -> getString(R.string.extension_too_new, "")
                    ExtensionException.Reason.WRONG -> getString(R.string.extension_wrong, e.detail)
                }
                MaterialAlertDialogBuilder(requireContext(), R.style.UnitConvDialogTheme)
                    .setTitle(R.string.extension_not_added)
                    .setMessage(message)
                    .setPositiveButton(android.R.string.ok, null)
                    .show()
                    .colorButtons()
            }
        }
    }

    private fun confirm(extension: Extension) {
        val sheet = ListSheet(requireContext(), extension.name)
        if (extension.description.isNotEmpty()) sheet.text(extension.description)
        sheet.text(getString(R.string.extension_adds, summary(extension)))
        if (extension.author.isNotEmpty()) sheet.text(getString(R.string.catalog_author, extension.author))
        val isKnown = ExtensionStore.get(requireContext()).all.any { it.extension.id == extension.id }
        sheet.action(if (isKnown) R.string.catalog_update else R.string.catalog_install, R.drawable.round_check_circle_24) {
            val done = ExtensionStore.install(requireContext(), extension)
            Toast.makeText(requireContext(), getString(if (done) R.string.theme_imported else R.string.extension_too_many, extension.name), Toast.LENGTH_LONG).show()
            show()
        }
        sheet.show()
    }
}

/** One extension: its settings and everything it adds. */
class ExtensionFragment : PreferenceFragmentCompat() {
    private val id get() = requireArguments().getString("id").orEmpty()

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(preferenceManager.context)
        show()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? SettingsActivity)?.setTitle(item()?.extension?.name.orEmpty())
    }

    private fun item() = ExtensionStore.get(requireContext()).all.find { it.extension.id == id }

    private fun show() {
        val item = item() ?: return
        val extension = item.extension
        preferenceScreen.removeAll()
        val first = group(null)
        if (extension.description.isNotEmpty()) row(first, extension.description)
        switch(first, getString(R.string.extension_use), item.isOn) { ExtensionStore.setOn(requireContext(), id, it) }

        if (extension.settings.isNotEmpty()) {
            val settings = group(R.string.action_settings)
            for (field in extension.settings) addSetting(settings, item, field)
        }
        val lists = listOf(
            R.string.extension_new_functions to extension.functions.map { it.usage to it.description },
            R.string.extension_new_constants to extension.constants.map { it.usage to it.description },
            R.string.extension_new_keys to extension.keyModes.map { mode -> mode.title.orEmpty() to mode.keys.joinToString("  ") { it.label } },
            R.string.extension_new_tools to extension.tools.map { it.name to it.description },
            R.string.extension_new_modes to extension.modes.map { mode -> mode.name to mode.tools.joinToString(", ") { it.name } },
            R.string.extension_new_graphs to extension.graphs.map { graph -> graph.name to graph.graph.lines.joinToString("   ") { it.text } },
            R.string.extension_new_units to extension.units.map { it.name to "" }
        )
        for ((title, rows) in lists) if (rows.isNotEmpty()) group(title).let { group -> rows.forEach { (name, text) -> row(group, name, text.ifEmpty { null }) } }

        val about = group(R.string.catalog_about)
        val facts = listOf(R.string.catalog_author to extension.author, R.string.catalog_version to extension.version, R.string.catalog_license to extension.license)
        row(about, facts.filter { it.second.isNotEmpty() }.joinToString("\n") { getString(it.first, it.second) }, extension.contact.ifEmpty { null })
        row(about, getString(R.string.theme_delete), icon = R.drawable.round_delete_24) { confirmDelete(extension) }
    }

    private fun switch(group: PreferenceGroup, title: String, isOn: Boolean, onChange: (Boolean) -> Unit) {
        group.addPreference(SwitchPreferenceCompat(preferenceManager.context).apply {
            isPersistent = false
            isIconSpaceReserved = false
            isSingleLineTitle = false
            this.title = title
            isChecked = isOn
            setOnPreferenceChangeListener { _, value -> onChange(value as Boolean); true }
        })
    }

    private fun save(field: ToolField, value: String) {
        val item = item() ?: return
        ExtensionStore.setValues(requireContext(), id, item.values + (field.name to value))
    }

    private fun addSetting(group: PreferenceGroup, item: InstalledExtension, field: ToolField) {
        val value = item.values[field.name] ?: field.default
        if (field.type == FieldType.SWITCH) return switch(group, field.label, value == "1") { save(field, if (it) "1" else "0") }
        val shown = field.options.find { it.value == value }?.label ?: listOf(value, field.unit).filter { it.isNotEmpty() }.joinToString(" ")
        row(group, field.label, shown) {
            val sheet = ListSheet(requireContext(), field.label)
            if (field.type == FieldType.CHOICE) {
                for (option in field.options) sheet.action(option.label, if (option.value == value) R.drawable.round_check_circle_24 else R.drawable.ic_circle_48) {
                    save(field, option.value)
                    show()
                }
            } else {
                val input = sheet.field(R.string.extension_value, value)
                sheet.action(getString(R.string.graph_save), R.drawable.round_check_circle_24, closes = false) {
                    if (fieldNumber(input.text.toString()) == null) input.error = getString(R.string.extension_no_number) else {
                        sheet.dismiss()
                        save(field, input.text.toString().trim())
                        show()
                    }
                }
            }
            sheet.show()
        }
    }

    private fun confirmDelete(extension: Extension) {
        MaterialAlertDialogBuilder(requireContext(), R.style.UnitConvDialogTheme)
            .setTitle(R.string.theme_delete)
            .setMessage(getString(R.string.theme_delete_confirm, extension.name))
            .setPositiveButton(R.string.theme_delete) { _, _ ->
                ExtensionStore.remove(requireContext(), extension.id)
                parentFragmentManager.popBackStack()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
            .colorButtons()
    }

    companion object {
        fun of(id: String) = ExtensionFragment().apply { arguments = bundleOf("id" to id) }
    }
}

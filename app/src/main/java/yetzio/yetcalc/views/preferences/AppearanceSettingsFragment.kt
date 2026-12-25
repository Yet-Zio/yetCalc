package yetzio.yetcalc.views.preferences

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceViewHolder
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yetzio.yetcalc.R
import yetzio.yetcalc.component.ColorRole
import yetzio.yetcalc.component.ColorTheme
import yetzio.yetcalc.component.FestiveTheme
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.ThemeFileException
import yetzio.yetcalc.component.canUseCustomThemes
import yetzio.yetcalc.component.currentColors
import yetzio.yetcalc.component.customThemes
import yetzio.yetcalc.component.extraTheme
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.component.parseThemeFile
import yetzio.yetcalc.component.with
import yetzio.yetcalc.component.writeThemeFile
import yetzio.yetcalc.component.writeThemes
import yetzio.yetcalc.dialogs.colorButtons
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.views.SettingsActivity
import yetzio.yetcalc.widget.applyTheme

private const val MAX_BYTES = 100_000

class AppearanceSettingsFragment : PreferenceFragmentCompat() {
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(::exportTemplate)
    }

    private val openFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(::importTheme)
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceManager.sharedPreferencesName = SharedPrefs.PREF_NAME
        setPreferencesFromResource(R.xml.appearance_preferences, rootKey)

        showFestiveThemes()
        showCustomThemes()

        val importButton = findPreference<Preference>("themeimport")!!
        val exportButton = findPreference<Preference>("themeexport")!!
        for (button in listOf(importButton, exportButton)) {
            button.icon?.mutate()?.setTint(requireContext().getThemeColor(R.attr.calcTextDefaultColor))
            button.isEnabled = canUseCustomThemes
        }
        if (!canUseCustomThemes) importButton.setSummary(R.string.theme_needs_android_11)

        importButton.setOnPreferenceClickListener {
            // Some file managers do not know the type of json files
            openFile.launch(arrayOf("*/*"))
            true
        }
        exportButton.setOnPreferenceClickListener {
            saveFile.launch("yetCalc-theme.json")
            true
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? SettingsActivity)?.setTitle(getString(R.string.appearancetitle))
    }

    private fun selectedIn(theme: String, choice: String): String? {
        val preferences = requireContext().getDefSharedPrefs()
        return if (preferences.getString(SharedPrefs.THEMEKEY, null) == theme) preferences.getString(choice, null) else null
    }

    private fun showFestiveThemes() {
        val category = findPreference<PreferenceCategory>("festivethemes")!!
        val selected = selectedIn(SharedPrefs.FESTIVE_THEME, SharedPrefs.FESTIVE_CHOICE)

        for (theme in FestiveTheme.entries) {
            val (background, accent, equals) = theme.preview.map { ContextCompat.getColor(requireContext(), it) }
            category.addPreference(ThemeRow(requireContext(), getString(theme.title), preview(background, accent, equals), theme.id == selected).apply {
                setOnPreferenceClickListener {
                    choose(SharedPrefs.FESTIVE_THEME, SharedPrefs.FESTIVE_CHOICE, theme.id)
                    true
                }
            })
        }
    }

    private fun showCustomThemes() {
        val category = findPreference<PreferenceCategory>("customthemes")!!
        val selected = selectedIn(SharedPrefs.CUSTOM_THEME, SharedPrefs.CUSTOM_CHOICE)

        for ((index, theme) in requireContext().customThemes().withIndex()) {
            val colors = theme.readable().colors
            val preview = preview(colors.getValue(ColorRole.BACKGROUND), colors.getValue(ColorRole.ACCENT), colors.getValue(ColorRole.EQUALS))
            category.addPreference(ThemeRow(requireContext(), theme.name, preview, theme.name == selected) { confirmDelete(theme) }.apply {
                order = index
                isEnabled = canUseCustomThemes
                setOnPreferenceClickListener {
                    choose(SharedPrefs.CUSTOM_THEME, SharedPrefs.CUSTOM_CHOICE, theme.name)
                    true
                }
            })
        }
    }

    private fun choose(theme: String, choiceKey: String, choice: String) {
        val activity = requireActivity()
        activity.getDefSharedPrefs().edit(commit = true) {
            putString(SharedPrefs.THEMEKEY, theme)
            putString(choiceKey, choice)
        }
        applyTheme(activity, theme)
    }

    private fun confirmDelete(theme: ColorTheme) {
        MaterialAlertDialogBuilder(requireContext(), R.style.UnitConvDialogTheme)
            .setTitle(R.string.theme_delete)
            .setMessage(getString(R.string.theme_delete_confirm, theme.name))
            .setPositiveButton(R.string.theme_delete) { _, _ -> delete(theme) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
            .colorButtons()
    }

    private fun delete(theme: ColorTheme) {
        val activity = requireActivity()
        val wasSelected = selectedIn(SharedPrefs.CUSTOM_THEME, SharedPrefs.CUSTOM_CHOICE) == theme.name
        val systemTheme = getString(R.string.system_theme)

        activity.getDefSharedPrefs().edit(commit = true) {
            putString(SharedPrefs.CUSTOM_THEMES, writeThemes(activity.customThemes().filter { it.name != theme.name }))
            if (wasSelected) {
                putString(SharedPrefs.THEMEKEY, systemTheme)
                remove(SharedPrefs.CUSTOM_CHOICE)
            }
        }
        if (wasSelected) applyTheme(activity, systemTheme) else activity.recreate()
    }

    private fun exportTemplate(uri: Uri) {
        val context = requireContext()
        val current = selectedIn(SharedPrefs.CUSTOM_THEME, SharedPrefs.CUSTOM_CHOICE)
        val content = writeThemeFile(context.currentColors(current ?: getString(R.string.theme_my)).readable()).toByteArray()
        val resolver = context.applicationContext.contentResolver

        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching { resolver.openOutputStream(uri, "wt")!!.use { it.write(content) } }.isSuccess
            }
            show(getString(if (saved) R.string.theme_exported else R.string.theme_export_failed))
        }
    }

    private fun importTheme(uri: Uri) {
        val resolver = requireContext().applicationContext.contentResolver

        lifecycleScope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching { resolver.openInputStream(uri)!!.use { it.readAtMost(MAX_BYTES) } }.getOrNull()
            }
            val theme = try {
                parseThemeFile(content?.toString(Charsets.UTF_8).orEmpty())
            } catch (e: ThemeFileException) {
                showError(e)
                return@launch
            }

            val activity = requireActivity()
            activity.getDefSharedPrefs().edit(commit = true) {
                putString(SharedPrefs.CUSTOM_THEMES, writeThemes(activity.customThemes().with(theme)))
            }
            val adjusted = theme.readable().colors.count { (role, color) -> theme.colors[role] != color }
            show(
                if (adjusted == 0) getString(R.string.theme_imported, theme.name)
                else resources.getQuantityString(R.plurals.theme_imported_adjusted, adjusted, theme.name, adjusted)
            )
            choose(SharedPrefs.CUSTOM_THEME, SharedPrefs.CUSTOM_CHOICE, theme.name)
        }
    }

    private fun showError(error: ThemeFileException) {
        val message = when (error.reason) {
            ThemeFileException.Reason.NOT_A_THEME -> getString(R.string.theme_not_a_theme)
            ThemeFileException.Reason.BROKEN -> getString(R.string.theme_broken, error.detail)
            ThemeFileException.Reason.WRONG_COLOR -> getString(R.string.theme_wrong_color, error.detail)
        }
        MaterialAlertDialogBuilder(requireContext(), R.style.UnitConvDialogTheme)
            .setTitle(R.string.theme_import_failed)
            .setMessage(message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
            .colorButtons()
    }

    private fun show(message: String) {
        val context = context?.applicationContext ?: return
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    /** A circle in the color of the background, with the accent color around and the color of = inside. */
    private fun preview(@ColorInt background: Int, @ColorInt accent: Int, @ColorInt equals: Int): Drawable {
        val density = resources.displayMetrics.density
        fun circle(color: Int, size: Float) = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
            setSize((size * density).toInt(), (size * density).toInt())
        }

        val inset = (7 * density).toInt()
        return LayerDrawable(arrayOf(circle(background, 28f).apply { setStroke((2 * density).toInt(), accent) }, circle(equals, 14f))).apply {
            setLayerInset(1, inset, inset, inset, inset)
        }
    }
}

/** A theme in the list, with a check mark if it is in use and a delete button if it can be deleted. */
private class ThemeRow(
    context: Context, name: String, preview: Drawable, private val isSelected: Boolean, private val onDelete: (() -> Unit)? = null
) : Preference(context) {
    init {
        key = null
        isPersistent = false
        title = name
        icon = preview
        widgetLayoutResource = R.layout.theme_row_widget
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.findViewById(R.id.themeSelected).isVisible = isSelected
        holder.itemView.isSelected = isSelected
        holder.findViewById(R.id.themeDelete).apply {
            isVisible = onDelete != null
            contentDescription = context.getString(R.string.theme_delete_confirm, title)
            setOnClickListener { onDelete?.invoke() }
        }
    }
}

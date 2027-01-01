package yetzio.yetcalc.views.preferences

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceViewHolder
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import java.io.IOException
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yetzio.yetcalc.R
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.ThemeFileException
import yetzio.yetcalc.component.canUseCustomThemes
import yetzio.yetcalc.component.customThemes
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.component.parseThemeFile
import yetzio.yetcalc.component.with
import yetzio.yetcalc.component.writeThemes
import yetzio.yetcalc.dialogs.ListSheet
import yetzio.yetcalc.extension.Catalog
import yetzio.yetcalc.extension.CatalogEntry
import yetzio.yetcalc.extension.CatalogLoader
import yetzio.yetcalc.extension.CatalogOrder
import yetzio.yetcalc.extension.ExtensionException
import yetzio.yetcalc.extension.ExtensionStore
import yetzio.yetcalc.extension.extensionIcon
import yetzio.yetcalc.extension.parseExtension
import yetzio.yetcalc.extension.search
import yetzio.yetcalc.extension.webAddress
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.views.SettingsActivity
import yetzio.yetcalc.widget.InstallingView
import yetzio.yetcalc.widget.ThemePicture
import yetzio.yetcalc.widget.applyTheme

private const val PAGE = 20

/** What stays when the theme changes and all screens start again. */
class CatalogState : ViewModel() {
    var address = ""
    var catalog: Catalog? = null
    var words = ""
    var order = CatalogOrder.POPULAR
    var isDark: Boolean? = null
    var shown = PAGE
}

/** A list of things that others made. Nothing is loaded before this screen is opened. */
abstract class CatalogFragment(
    private val addressKey: String, private val defaultAddress: String, @StringRes private val title: Int, @StringRes private val note: Int
) : PreferenceFragmentCompat() {
    /** What the button of an entry does. */
    protected enum class Action(@StringRes val label: Int) {
        INSTALL(R.string.catalog_install), UPDATE(R.string.catalog_update), USE(R.string.catalog_use), OPEN(R.string.catalog_open), IN_USE(R.string.theme_in_use)
    }

    protected abstract fun action(entry: CatalogEntry): Action
    /** Saves the file and returns what to tell the user. */
    protected abstract fun install(entry: CatalogEntry, content: String): String
    protected abstract fun open(entry: CatalogEntry)
    protected open fun picture(entry: CatalogEntry): Drawable? = null
    /** The size of the picture in the list, and its height on the page of an entry, in dp. */
    protected open val pictureSize = Triple(60, 84, 200)
    protected open val hasBrightness = false
    /** What circles the small calculator while the list is loaded, and what it says. */
    protected abstract val loadingPictures: List<Drawable>
    protected abstract val loadingLines: Int

    private lateinit var state: CatalogState
    private lateinit var list: PreferenceCategory
    private var loading: Job? = null
    private val installing = HashMap<String, Installing>()
    private val rows = HashMap<String, CatalogRow>()

    private val address get() = requireContext().getDefSharedPrefs().getString(addressKey, null)?.let(::webAddress) ?: defaultAddress

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        state = ViewModelProvider(requireActivity())[javaClass.name, CatalogState::class.java]
        val context = preferenceManager.context
        val screen = preferenceManager.createPreferenceScreen(context)
        preferenceScreen = screen
        screen.addPreference(SearchRow(context, state.words) { state.words = it; state.shown = PAGE; showEntries() })
        screen.addPreference(FilterRow(context, state, hasBrightness) { state.shown = PAGE; showEntries() })
        list = PreferenceCategory(context)
        screen.addPreference(list)
        // Rows that are added later fade in, and then a fast answer would leave nothing to see
        if (needsLoading) showLoading()
        val about = PreferenceCategory(context).apply { setTitle(R.string.catalog_about) }
        screen.addPreference(about)
        about.addPreference(textRow(getString(note)))
        about.addPreference(textRow(getString(R.string.catalog_address)).apply {
            summary = address
            isSelectable = true
            setOnPreferenceClickListener { showAddress(this); true }
        })
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        (activity as? SettingsActivity)?.setTitle(getString(title))
        if (needsLoading) load() else showEntries()
    }

    private fun textRow(text: String) = Preference(preferenceManager.context).apply {
        isPersistent = false
        isIconSpaceReserved = false
        isSingleLineTitle = false
        isSelectable = false
        title = text
    }

    private val needsLoading get() = state.catalog == null || state.address != address

    private fun showLoading() {
        if (list.preferenceCount == 1 && list.getPreference(0) is LoadingRow) return
        list.removeAll()
        list.addPreference(LoadingRow(preferenceManager.context, loadingPictures, resources.getStringArray(loadingLines).random()))
    }

    private fun load() {
        val address = address
        loading?.cancel()
        showLoading()
        loading = viewLifecycleOwner.lifecycleScope.launch {
            val catalog = withContext(Dispatchers.IO) {
                try {
                    CatalogLoader.index(address)
                } catch (_: IOException) {
                    null
                }
            }
            state.catalog = catalog
            state.address = address
            if (catalog != null) showEntries() else {
                list.removeAll()
                list.addPreference(textRow(getString(R.string.catalog_failed)).apply { setSummary(R.string.catalog_failed_note) })
                list.addPreference(textRow(getString(R.string.catalog_retry)).apply {
                    isSelectable = true
                    setOnPreferenceClickListener { load(); true }
                })
            }
        }
    }

    protected fun showEntries() {
        val catalog = state.catalog ?: return
        val found = catalog.entries.search(state.words, state.order).filter { state.isDark == null || !hasBrightness || it.theme?.isDark == state.isDark }
        list.removeAll()
        rows.clear()
        if (found.isEmpty()) list.addPreference(textRow(getString(R.string.catalog_nothing)))
        for (entry in found.take(state.shown)) list.addPreference(row(entry))
        if (found.size > state.shown) list.addPreference(textRow(getString(R.string.catalog_more, found.size - state.shown)).apply {
            isSelectable = true
            setOnPreferenceClickListener { state.shown += PAGE; showEntries(); true }
        })
    }

    private fun row(entry: CatalogEntry) = CatalogRow(preferenceManager.context).apply {
        title = entry.name
        summary = listOf(entry.author, downloads(entry)).filter { it.isNotEmpty() }.joinToString(" · ")
        description = entry.description
        icon = picture(entry)
        iconSize = pictureSize.first to pictureSize.second
        showButton(entry)
        onButton = { act(entry) }
        setOnPreferenceClickListener { showDetails(entry); true }
        rows[entry.id] = this
    }

    private fun CatalogRow.showButton(entry: CatalogEntry) {
        val now = installing[entry.id]
        // The button keeps its text and its size behind the picture until everything is done
        if (now == null || button.isEmpty()) {
            val action = action(entry)
            button = getString(action.label)
            isButtonEnabled = action != Action.IN_USE
        }
        showInstalling(now)
    }

    private fun downloads(entry: CatalogEntry) =
        if (entry.downloads == 0) "" else resources.getQuantityString(R.plurals.catalog_downloads, entry.downloads, NumberFormat.getInstance().format(entry.downloads))

    private fun act(entry: CatalogEntry) {
        when (action(entry)) {
            Action.INSTALL, Action.UPDATE -> download(entry)
            Action.USE, Action.OPEN -> open(entry)
            Action.IN_USE -> Unit
        }
    }

    private fun download(entry: CatalogEntry) {
        val catalog = state.catalog ?: return
        val address = state.address
        if (entry.id in installing) return
        val start = SystemClock.uptimeMillis()
        installing[entry.id] = Installing(start)
        rows[entry.id]?.showButton(entry)
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                finish(entry, catalog, address, start)
            } finally {
                // Also when the screen is left before the end
                installing -= entry.id
            }
            rows[entry.id]?.showButton(entry)
        }
    }

    private suspend fun finish(entry: CatalogEntry, catalog: Catalog, address: String, start: Long) {
        val content = withContext(Dispatchers.IO) {
            try {
                CatalogLoader.file(address, catalog, entry)
            } catch (_: IOException) {
                null
            }
        }
        var isDone = false
        val message = when (content) {
            null -> getString(R.string.catalog_install_failed, entry.name)
            else -> try {
                install(entry, content).also { isDone = true }
            } catch (_: ThemeFileException) {
                getString(R.string.catalog_not_usable, entry.name)
            } catch (e: ExtensionException) {
                getString(if (e.reason == ExtensionException.Reason.TOO_NEW) R.string.extension_too_new else R.string.catalog_not_usable, entry.name)
            }
        }
        if (isDone) {
            // The files are so small that nobody would see anything otherwise
            delay(start + InstallingView.minimum - SystemClock.uptimeMillis())
            val now = Installing(start, SystemClock.uptimeMillis())
            installing[entry.id] = now
            rows[entry.id]?.showInstalling(now)
            delay(InstallingView.ending)
        }
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
    }

    private fun showDetails(entry: CatalogEntry) {
        val sheet = ListSheet(requireContext(), entry.name)
        picture(entry)?.let { picture ->
            val density = resources.displayMetrics.density
            sheet.content.addView(ImageView(requireContext()).apply { setImageDrawable(picture); scaleType = ImageView.ScaleType.FIT_CENTER },
                android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, (pictureSize.third * density).toInt()))
        }
        if (entry.description.isNotEmpty()) sheet.text(entry.description)
        if (entry.adds.isNotEmpty()) sheet.text(getString(R.string.extension_adds, entry.adds))
        val facts = listOf(
            R.string.catalog_author to entry.author, R.string.catalog_version to entry.version, R.string.catalog_license to entry.license,
            R.string.catalog_added to entry.added
        ).filter { it.second.isNotEmpty() }.map { (label, value) -> getString(label, value) } + listOf(downloads(entry)).filter { it.isNotEmpty() }
        sheet.text(facts.joinToString("\n"))
        val action = action(entry)
        if (action != Action.IN_USE) sheet.action(action.label, if (action == Action.INSTALL || action == Action.UPDATE) R.drawable.round_download_24 else R.drawable.outline_check_circle_24) { act(entry) }
        if (entry.contact.isNotEmpty()) {
            val link = contactLink(entry.contact)
            sheet.action(entry.contact, R.drawable.round_share_24, closes = false, onClick = link?.let { { openLink(it) } })
        }
        sheet.show()
    }

    // Only links that a browser or a mail app opens
    private fun contactLink(contact: String): String? = when {
        contact.startsWith("https://") && webAddress(contact) != null -> contact
        Regex("[^\\s@?&]+@[^\\s@?&]+\\.[a-zA-Z]+").matches(contact) -> "mailto:$contact"
        else -> null
    }

    private fun openLink(link: String) {
        try {
            startActivity(Intent(if (link.startsWith("mailto:")) Intent.ACTION_SENDTO else Intent.ACTION_VIEW, link.toUri()))
        } catch (_: ActivityNotFoundException) {
            // No app for it on this device
        }
    }

    private fun showAddress(row: Preference) {
        val sheet = ListSheet(requireContext(), R.string.catalog_address)
        sheet.text(R.string.catalog_address_note)
        val field = sheet.field(R.string.catalog_address_hint, address, isNumber = false)
        field.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        fun save(new: String?) {
            requireContext().getDefSharedPrefs().edit(commit = true) { if (new == null) remove(addressKey) else putString(addressKey, new) }
            row.summary = address
            sheet.dismiss()
            load()
        }
        sheet.action(getString(R.string.graph_save), R.drawable.round_check_circle_24, closes = false) {
            val new = webAddress(field.text.toString())
            if (new == null) field.error = getString(R.string.catalog_address_wrong) else save(new.takeIf { it != defaultAddress })
        }
        sheet.action(getString(R.string.catalog_address_default), R.drawable.round_settings_backup_restore_24, closes = false) { save(null) }
        sheet.show()
    }
}

class ThemeCatalogFragment : CatalogFragment(
    SharedPrefs.THEME_CATALOG, "https://raw.githubusercontent.com/Yet-Zio/yetCalc-themes/main/", R.string.theme_catalog, R.string.theme_catalog_note
) {
    override val hasBrightness = true
    override val loadingLines = R.array.loading_themes_lines
    // Paint in the colors of a rainbow, the same in every theme
    override val loadingPictures get() = listOf(0xFFE57373, 0xFFFFB74D, 0xFFFFD54F, 0xFF81C784, 0xFF64B5F6, 0xFFBA68C8).map { color ->
        GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color.toInt()) }
    }

    override fun picture(entry: CatalogEntry) = entry.theme?.let { ThemePicture(resources.displayMetrics.density, it) }

    override fun action(entry: CatalogEntry): Action {
        val context = requireContext()
        val installed = context.customThemes().find { it.name == entry.name } ?: return Action.INSTALL
        if (entry.theme != null && installed.colors != entry.theme.colors) return Action.UPDATE
        val preferences = context.getDefSharedPrefs()
        val isUsed = preferences.getString(SharedPrefs.THEMEKEY, null) == SharedPrefs.CUSTOM_THEME && preferences.getString(SharedPrefs.CUSTOM_CHOICE, null) == entry.name
        return if (isUsed) Action.IN_USE else Action.USE
    }

    override fun install(entry: CatalogEntry, content: String): String {
        val theme = parseThemeFile(content)
        // The name is what the list shows, so that the button knows the theme
        val named = yetzio.yetcalc.component.ColorTheme(entry.name, theme.colors)
        requireContext().getDefSharedPrefs().edit(commit = true) {
            putString(SharedPrefs.CUSTOM_THEMES, writeThemes(requireContext().customThemes().with(named)))
        }
        return getString(if (canUseCustomThemes) R.string.theme_imported else R.string.theme_needs_android_11, entry.name)
    }

    override fun open(entry: CatalogEntry) {
        if (!canUseCustomThemes) {
            Toast.makeText(requireContext(), R.string.theme_needs_android_11, Toast.LENGTH_LONG).show()
            return
        }
        requireActivity().getDefSharedPrefs().edit(commit = true) {
            putString(SharedPrefs.THEMEKEY, SharedPrefs.CUSTOM_THEME)
            putString(SharedPrefs.CUSTOM_CHOICE, entry.name)
        }
        applyTheme(requireActivity(), SharedPrefs.CUSTOM_THEME)
    }
}

class ExtensionCatalogFragment : CatalogFragment(
    SharedPrefs.EXTENSION_CATALOG, "https://raw.githubusercontent.com/Yet-Zio/yetCalc-extensions/main/", R.string.extension_catalog, R.string.extension_catalog_note
) {
    override val pictureSize = Triple(32, 32, 48)
    override val loadingLines = R.array.loading_extensions_lines
    override val loadingPictures get() = listOf("extension", "atom", "shapes", "electronics", "fitness", "music").map(::icon)

    override fun picture(entry: CatalogEntry): Drawable = icon(entry.icon)

    private fun icon(name: String): Drawable = ContextCompat.getDrawable(requireContext(), extensionIcon(name))!!.mutate()
        .apply { setTint(requireContext().getThemeColor(R.attr.calcTextDefaultColor)) }

    override fun action(entry: CatalogEntry): Action {
        val installed = ExtensionStore.get(requireContext()).all.find { it.extension.id == entry.id } ?: return Action.INSTALL
        return if (installed.extension.version != entry.version) Action.UPDATE else Action.OPEN
    }

    override fun install(entry: CatalogEntry, content: String): String {
        val extension = parseExtension(content)
        if (extension.id != entry.id) throw ExtensionException(ExtensionException.Reason.WRONG)
        val done = ExtensionStore.install(requireContext(), extension)
        return getString(if (done) R.string.theme_imported else R.string.extension_too_many, entry.name)
    }

    override fun open(entry: CatalogEntry) = parentFragmentManager.openSettings(ExtensionFragment.of(entry.id))
}

/** When installing started, and when it was done. */
class Installing(val start: Long, val end: Long? = null)

/** An entry with its picture, a short description and a button. */
class CatalogRow(context: Context) : Preference(context) {
    var description = ""
    var button = ""
    var isButtonEnabled = true
    var onButton: () -> Unit = {}
    var iconSize = 60 to 84
    private var installing: Installing? = null
    private var root: View? = null

    init {
        isPersistent = false
        isIconSpaceReserved = false
        layoutResource = R.layout.catalog_row
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.isDividerAllowedAbove = false
        val density = context.resources.displayMetrics.density
        holder.findViewById(android.R.id.icon).updateLayoutParams {
            width = (iconSize.first * density).toInt()
            height = (iconSize.second * density).toInt()
        }
        (holder.findViewById(R.id.catalogDescription) as TextView).apply {
            text = description
            isVisible = description.isNotEmpty()
        }
        root = holder.itemView.apply { setTag(R.id.catalogButton, this@CatalogRow) }
        drawButton()
    }

    /** Changes only the button, because drawing the list again would flash. */
    fun showInstalling(now: Installing?) {
        installing = now
        drawButton()
    }

    private fun drawButton() {
        // Views are used again for other rows
        val view = root?.takeIf { it.getTag(R.id.catalogButton) === this } ?: return
        val now = installing
        val buttonView = view.findViewById<MaterialButton>(R.id.catalogButton).apply {
            text = button
            isEnabled = isButtonEnabled
            isInvisible = now != null
            contentDescription = "$button, $title"
            setOnClickListener { onButton() }
        }
        view.findViewById<InstallingView>(R.id.catalogInstalling).apply {
            isVisible = now != null
            contentDescription = "${context.getString(R.string.catalog_installing)}, $title"
            if (now != null) show(now.start, now.end, buttonView.insetTop)
        }
    }
}

private class FilterRow(context: Context, private val state: CatalogState, private val hasBrightness: Boolean, private val onChange: () -> Unit) : Preference(context) {
    init {
        isPersistent = false
        isSelectable = false
        layoutResource = R.layout.catalog_filter
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val orders = mapOf(R.id.orderPopular to CatalogOrder.POPULAR, R.id.orderNew to CatalogOrder.NEW, R.id.orderName to CatalogOrder.NAME)
        for ((id, order) in orders) (holder.findViewById(id) as Chip).apply {
            isChecked = state.order == order
            setOnClickListener { state.order = order; onChange() }
        }
        (holder.findViewById(R.id.catalogBrightness) as ChipGroup).isVisible = hasBrightness
        for ((id, isDark) in mapOf(R.id.showAll to null, R.id.showDark to true, R.id.showLight to false)) (holder.findViewById(id) as Chip).apply {
            isChecked = state.isDark == isDark
            setOnClickListener { state.isDark = isDark; onChange() }
        }
    }
}

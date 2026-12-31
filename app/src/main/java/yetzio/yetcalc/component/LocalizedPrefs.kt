package yetzio.yetcalc.component

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import yetzio.yetcalc.R
import java.util.Locale

// Every language the app ships strings for
internal val APP_LANGUAGES = listOf("en-US", "cs", "fr", "ru", "tr", "zh-CN")

// The fixed names are used in backup files
private val THEME_NAMES = mapOf(
    "system" to R.string.system_theme, "light" to R.string.light_theme, "dark" to R.string.dark_theme,
    "abyss" to R.string.abyss_theme, "materialyou" to R.string.materialyou_theme
)

private val UNTRANSLATED_THEMES = listOf(SharedPrefs.FESTIVE_THEME, SharedPrefs.CUSTOM_THEME)

private val MODE_NAMES = mapOf(
    "calculator" to R.string.calculator, "converter" to R.string.converter,
    "programmer" to R.string.programmer, "date" to R.string.date_mode, "graph" to R.string.graph_mode, "tools" to R.string.tools_mode
)

/** The settings that are saved as translated text: the fixed name and the current text of each value. */
fun Context.localizedPrefNames(): Map<String, Map<String, String>> = mapOf(
    SharedPrefs.THEMEKEY to THEME_NAMES.mapValues { getString(it.value) } + UNTRANSLATED_THEMES.associateWith { it },
    SharedPrefs.PREFMODEKEY to MODE_NAMES.mapValues { getString(it.value) }
)

/**
 * The theme and start mode are saved as translated text, so a saved value stops matching when the
 * app language or a translation changes. Rewrites such values in the current language.
 */
fun Context.migrateLocalizedPrefs() {
    migrateLocalizedPref(SharedPrefs.THEMEKEY, THEME_NAMES.values)
    migrateLocalizedPref(SharedPrefs.PREFMODEKEY, MODE_NAMES.values)
}

/** Programmer mode used the text size of the calculator before it got its own setting. */
fun Context.migrateTextSize() {
    val prefs = getDefSharedPrefs()
    val calculatorSize = prefs.getString(SharedPrefs.TEXTSIZEKEY, null) ?: return
    if (!prefs.contains(SharedPrefs.TEXTSIZEPGKEY)) prefs.edit { putString(SharedPrefs.TEXTSIZEPGKEY, calculatorSize) }
}

private fun Context.migrateLocalizedPref(key: String, names: Collection<Int>) {
    val prefs = getDefSharedPrefs()
    val saved = prefs.getString(key, null) ?: return
    if (saved in UNTRANSLATED_THEMES) return
    if (names.any { getString(it) == saved }) return

    for (language in APP_LANGUAGES) {
        val config = Configuration(resources.configuration)
        config.setLocale(Locale.forLanguageTag(language))
        val localized = createConfigurationContext(config)

        val match = names.firstOrNull { localized.getString(it) == saved } ?: continue
        prefs.edit { putString(key, getString(match)) }
        return
    }
}

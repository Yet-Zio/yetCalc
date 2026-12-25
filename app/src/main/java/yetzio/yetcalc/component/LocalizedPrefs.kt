package yetzio.yetcalc.component

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import yetzio.yetcalc.R
import java.util.Locale

// Every language the app ships strings for
private val APP_LANGUAGES = listOf("en-US", "cs", "fr", "ru", "tr", "zh-CN")

private val THEME_NAMES = listOf(
    R.string.system_theme, R.string.light_theme, R.string.dark_theme,
    R.string.abyss_theme, R.string.materialyou_theme
)

private val MODE_NAMES = listOf(R.string.calculator, R.string.converter, R.string.programmer, R.string.date_mode)

/**
 * The theme and start mode are saved as translated text, so a saved value stops matching when the
 * app language or a translation changes. Rewrites such values in the current language.
 */
fun Context.migrateLocalizedPrefs() {
    migrateLocalizedPref(SharedPrefs.THEMEKEY, THEME_NAMES)
    migrateLocalizedPref(SharedPrefs.PREFMODEKEY, MODE_NAMES)
}

private fun Context.migrateLocalizedPref(key: String, names: List<Int>) {
    val prefs = getDefSharedPrefs()
    val saved = prefs.getString(key, null) ?: return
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

package yetzio.yetcalc.component

import android.content.Context
import androidx.core.content.edit
import yetzio.yetcalc.R

private val MODE_NAMES = mapOf(
    "calculator" to R.string.calculator,
    "converter" to R.string.converter,
    "date" to R.string.date_mode
)

fun Context.localizedPrefNames(): Map<String, Map<String, String>> = mapOf(
    SharedPrefs.PREFMODEKEY to MODE_NAMES.mapValues { getString(it.value) }
)

/** Reset old translated mode values and discard preferences for removed features. */
fun Context.migrateLocalizedPrefs() {
    val prefs = getDefSharedPrefs()
    val supportedModes = MODE_NAMES.values.map(::getString)
    val savedMode = prefs.getString(SharedPrefs.PREFMODEKEY, null)
    prefs.edit {
        if (savedMode != null && savedMode !in supportedModes) {
            putString(SharedPrefs.PREFMODEKEY, getString(R.string.calculator))
        }
        listOf(
            "chosenTheme", "abyssEncounter", "festiveTheme", "customTheme", "customThemes", "MATSTYLEKEY",
            "currencyft", "currencysd", "currencylist", "leftjustifypgres", "usesystemfontpgcalc",
            "pgExpression", "pgNumberSystem", "REFRESHSHORTCUTKEY", "SHORTADDKEY"
        ).forEach { key -> remove(key) }
    }
    deleteFile("currencyPins.json")
}

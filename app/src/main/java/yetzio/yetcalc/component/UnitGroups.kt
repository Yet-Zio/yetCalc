package yetzio.yetcalc.component

import android.content.SharedPreferences

// The names are saved in the settings and shown in the converter
internal val UNIT_GROUPS = listOf(
    "Currency", "Length", "Volume", "Area", "Weight/Mass", "Ingredients", "Temperature", "Speed", "Power", "Energy",
    "Pressure", "Time", "Angle", "Data"
)

fun SharedPreferences.disabledUnitGroups(): List<String> =
    getString(SharedPrefs.KEY_DISABLED_GROUPS, "").orEmpty().split(",").filter { it.isNotEmpty() }

/** The groups to show in the order of the user. Groups that are new in this version are added at the end. */
fun SharedPreferences.enabledUnitGroups(): List<String> {
    val saved = getString(SharedPrefs.KEY_ENABLED_GROUPS, null) ?: return UNIT_GROUPS - disabledUnitGroups().toSet()
    return (saved.split(",").filter { it.isNotEmpty() } + (UNIT_GROUPS - disabledUnitGroups().toSet())).distinct()
}

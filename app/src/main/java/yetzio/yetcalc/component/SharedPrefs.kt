package yetzio.yetcalc.component

import android.content.Context
import android.content.SharedPreferences
import yetzio.yetcalc.enums.UnitType

object SharedPrefs {
    // CONFIG
    const val PREF_NAME = "CalcPrefs"
    const val MODE = Context.MODE_PRIVATE

    // KEYS
    const val THEMEKEY = "chosenTheme"
    const val ABYSSENCOUNTEREDKEY = "abyssEncounter"

    const val DATEHISTKEY = "datehistkey"
    const val DISABLESCINOTATIONKEY = "disablescinotationkey"
    const val APPENDTORESULTKEY = "appendtoresultkey"
    const val STRICTPERCENTKEY = "strictpercentkey"
    const val TEXTSIZEKEY = "textsizekey"
    const val TEXTSIZEPGKEY = "textsizepgkey"
    const val SHOWFRACTIONKEY = "showfractionkey"
    const val PRECKEY = "precisionkey"
    const val HAPTICKEY = "hapticfdkey"
    const val LEFTJUSTRES = "leftjustifyres"
    const val LEFTJUSTPGRES = "leftjustifypgres"
    const val DATEFMTKEY = "dateFormatKey"
    const val SYSFONTCALCKEY = "usesystemfontcalc"
    const val SYSFONTPGCALCKEY = "usesystemfontpgcalc"

    // CONVERTER KEYS
    const val SAVE_RECENT_TABKEY = "saverecenttabkey"
    const val RECENT_TAB_VALUEKEY = "recentTabValueKey"
    const val SAVE_RECENT_UNITKEY = "saverecentunitkey"

    // CONVERTER - Currency
    const val CURRENCY_FIRST = "currencyft"
    const val CURRENCY_SECOND = "currencysd"
    const val CURRENCY_LIST = "currencylist"

    // CONVERTER - Units added by the user
    const val CUSTOM_UNITS = "customunits"

    // CONVERTER - Ingredients
    const val INGREDIENT = "ingredient"
    const val INGREDIENT_VOLUME = "ingredientvolume"
    const val INGREDIENT_WEIGHT = "ingredientweight"
    const val INGREDIENT_DENSITIES = "ingredientdensities"

    // CONVERTER - Angle
    const val ANGLE_FIRST = "angleft"
    const val ANGLE_SECOND = "anglesd"

    // CONVERTER - Area
    const val AREA_FIRST = "areaft"
    const val AREA_SECOND = "areasd"

    // CONVERTER - Data
    const val DATA_FIRST = "dataft"
    const val DATA_SECOND = "datasd"

    // CONVERTER - Energy
    const val ENERGY_FIRST = "energyft"
    const val ENERGY_SECOND = "energysd"

    // CONVERTER - Length
    const val LENGTH_FIRST = "lengthft"
    const val LENGTH_SECOND = "lengthsd"

    // CONVERTER - Power
    const val POWER_FIRST = "powerft"
    const val POWER_SECOND = "powersd"

    // CONVERTER - Pressure
    const val PRESSURE_FIRST = "pressureft"
    const val PRESSURE_SECOND = "pressuresd"

    // CONVERTER - Speed
    const val SPEED_FIRST = "speedft"
    const val SPEED_SECOND = "speedsd"

    // CONVERTER - Temperature
    const val TEMPERATURE_FIRST = "temperatureft"
    const val TEMPERATURE_SECOND = "temperaturesd"

    // CONVERTER - Time
    const val TIME_FIRST = "timeft"
    const val TIME_SECOND = "timesd"

    // CONVERTER - Volume
    const val VOLUME_FIRST = "volumeft"
    const val VOLUME_SECOND = "volumesd"

    // CONVERTER - Weight
    const val WEIGHT_FIRST = "weightft"
    const val WEIGHT_SECOND = "weightsd"

    // The theme setting has one of these values for themes that are not one of the original ones
    const val FESTIVE_THEME = "festive"
    const val CUSTOM_THEME = "custom"
    const val FESTIVE_CHOICE = "festiveTheme"
    const val CUSTOM_CHOICE = "customTheme"
    const val CUSTOM_THEMES = "customThemes"

    // Material You Styles
    const val CURRENTMATSTYLEKEY = "MATSTYLEKEY"

    const val YOUSTYLE1 = "youstyle1"

    const val YOUSTYLE2 = "youstyle2"

    const val YOUSTYLE3 = "youstyle3"

    const val YOUSTYLE4 = "youstyle4"

    // UNFINISHED EXPRESSIONS
    const val CALCEXPR = "calcExpression"
    const val CALCEXPRISRESULT = "calcExpressionIsResult"
    const val CALCANGLEMODE = "calcAngleMode"
    const val PGEXPR = "pgExpression"
    const val PGNUMSYS = "pgNumberSystem"

    // TIME ZONES
    const val TIME_PLACES = "timePlaces"
    const val TIME_HOME = "timeHome"

    // GRAPHING
    const val GRAPH = "graph"
    const val SAVED_GRAPHS = "savedGraphs"

    // EXTENSIONS AND TOOLS
    const val EXTENSIONS = "extensions"
    const val TOOLS = "tools"
    const val THEME_CATALOG = "themeCatalog"
    const val EXTENSION_CATALOG = "extensionCatalog"

    // PREFERRED MODE
    const val PREFMODEKEY = "prefmodekey"

    const val SHORTCUTSADDED = "SHORTADDKEY"
    const val REFRESH_SHORTCUT = "REFRESHSHORTCUTKEY"

    const val UNITGROUPPREF = "UNITGROUPPREF"
    const val KEY_ENABLED_GROUPS = "enabled_groups"
    const val KEY_DISABLED_GROUPS = "disabled_groups"
}

/** The keys of the first and second unit of each group. */
val UNIT_POSITION_KEYS = mapOf(
    UnitType.ANGLE to Pair(SharedPrefs.ANGLE_FIRST, SharedPrefs.ANGLE_SECOND),
    UnitType.AREA to Pair(SharedPrefs.AREA_FIRST, SharedPrefs.AREA_SECOND),
    UnitType.DATA to Pair(SharedPrefs.DATA_FIRST, SharedPrefs.DATA_SECOND),
    UnitType.ENERGY to Pair(SharedPrefs.ENERGY_FIRST, SharedPrefs.ENERGY_SECOND),
    UnitType.LENGTH to Pair(SharedPrefs.LENGTH_FIRST, SharedPrefs.LENGTH_SECOND),
    UnitType.POWER to Pair(SharedPrefs.POWER_FIRST, SharedPrefs.POWER_SECOND),
    UnitType.PRESSURE to Pair(SharedPrefs.PRESSURE_FIRST, SharedPrefs.PRESSURE_SECOND),
    UnitType.SPEED to Pair(SharedPrefs.SPEED_FIRST, SharedPrefs.SPEED_SECOND),
    UnitType.TEMPERATURE to Pair(SharedPrefs.TEMPERATURE_FIRST, SharedPrefs.TEMPERATURE_SECOND),
    UnitType.TIME to Pair(SharedPrefs.TIME_FIRST, SharedPrefs.TIME_SECOND),
    UnitType.VOLUME to Pair(SharedPrefs.VOLUME_FIRST, SharedPrefs.VOLUME_SECOND),
    UnitType.WEIGHT to Pair(SharedPrefs.WEIGHT_FIRST, SharedPrefs.WEIGHT_SECOND)
)

fun Context.getDefSharedPrefs() : SharedPreferences{
    return getSharedPreferences(SharedPrefs.PREF_NAME, SharedPrefs.MODE)
}
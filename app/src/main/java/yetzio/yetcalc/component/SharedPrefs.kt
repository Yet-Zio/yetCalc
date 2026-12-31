package yetzio.yetcalc.component

import android.content.Context
import android.content.SharedPreferences
import yetzio.yetcalc.enums.UnitType

object SharedPrefs {
    const val PREF_NAME = "CalcPrefs"
    const val MODE = Context.MODE_PRIVATE

    const val DATEHISTKEY = "datehistkey"
    const val ALMINTKEY = "almostintkey"
    const val CANINTKEY = "canonintkey"
    const val DISABLESCINOTATIONKEY = "disablescinotationkey"
    const val APPENDTORESULTKEY = "appendtoresultkey"
    const val STRICTPERCENTKEY = "strictpercentkey"
    const val TEXTSIZEKEY = "textsizekey"
    const val SHOWFRACTIONKEY = "showfractionkey"
    const val PRECKEY = "precisionkey"
    const val DISPLAY_PRECISION_KEY = "displayprecisionkey"
    const val FLOATING_OPACITY_KEY = "floatingopacity"
    const val HAPTICKEY = "hapticfdkey"
    const val LEFTJUSTRES = "leftjustifyres"
    const val DATEFMTKEY = "dateFormatKey"
    const val SYSFONTCALCKEY = "usesystemfontcalc"

    const val SAVE_RECENT_TABKEY = "saverecenttabkey"
    const val RECENT_TAB_VALUEKEY = "recentTabValueKey"
    const val SAVE_RECENT_UNITKEY = "saverecentunitkey"

    const val CUSTOM_UNITS = "customunits"
    const val INGREDIENT = "ingredient"
    const val INGREDIENT_VOLUME = "ingredientvolume"
    const val INGREDIENT_WEIGHT = "ingredientweight"
    const val INGREDIENT_DENSITIES = "ingredientdensities"

    const val ANGLE_FIRST = "angleft"
    const val ANGLE_SECOND = "anglesd"
    const val AREA_FIRST = "areaft"
    const val AREA_SECOND = "areasd"
    const val DATA_FIRST = "dataft"
    const val DATA_SECOND = "datasd"
    const val ENERGY_FIRST = "energyft"
    const val ENERGY_SECOND = "energysd"
    const val LENGTH_FIRST = "lengthft"
    const val LENGTH_SECOND = "lengthsd"
    const val POWER_FIRST = "powerft"
    const val POWER_SECOND = "powersd"
    const val PRESSURE_FIRST = "pressureft"
    const val PRESSURE_SECOND = "pressuresd"
    const val SPEED_FIRST = "speedft"
    const val SPEED_SECOND = "speedsd"
    const val TEMPERATURE_FIRST = "temperatureft"
    const val TEMPERATURE_SECOND = "temperaturesd"
    const val TIME_FIRST = "timeft"
    const val TIME_SECOND = "timesd"
    const val VOLUME_FIRST = "volumeft"
    const val VOLUME_SECOND = "volumesd"
    const val WEIGHT_FIRST = "weightft"
    const val WEIGHT_SECOND = "weightsd"

    const val CALCEXPR = "calcExpression"
    const val CALCEXPRISRESULT = "calcExpressionIsResult"
    const val CALCPRECISERESULT = "calcPreciseResult"
    const val CALCANGLEMODE = "calcAngleMode"

    const val TIME_PLACES = "timePlaces"
    const val TIME_HOME = "timeHome"
    const val PREFMODEKEY = "prefmodekey"
    const val UNITGROUPPREF = "UNITGROUPPREF"
    const val KEY_ENABLED_GROUPS = "enabled_groups"
    const val KEY_DISABLED_GROUPS = "disabled_groups"
}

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

fun Context.getDefSharedPrefs(): SharedPreferences =
    getSharedPreferences(SharedPrefs.PREF_NAME, SharedPrefs.MODE)

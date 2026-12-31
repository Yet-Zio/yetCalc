package yetzio.yetcalc.component

import android.content.Context
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import yetzio.yetcalc.engine.Rational
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.utils.getUnitsList

// Smaller ids are positions of the units that come with the app
private const val FIRST_CUSTOM_ID = 1000
private const val MAX_NAME_LENGTH = 40

/**
 * A unit added by the user: 1 [name] is [size] of the unit at position [reference]. In temperatures
 * 0 [name] is [offset] of that unit, because not all scales start at the same point.
 */
data class CustomUnit(
    val id: Int, val type: UnitType, val name: String, val size: String, val reference: Int, val offset: String = "0"
) {
    val isUsable get() = toConvUnit() != null

    internal fun toConvUnit(): ConvUnit? {
        val base = UNITS[type]?.getOrNull(reference) as? LinearUnit ?: return null
        val size = parseAmount(size)?.takeIf { it.num.signum() > 0 || (type == UnitType.TEMPERATURE && !it.isZero) } ?: return null
        val offset = (if (type == UnitType.TEMPERATURE) parseAmount(offset) else r("0")) ?: return null
        return LinearUnit(base.factor * size, base.factor * offset + base.offset)
    }
}

/** The position of the unit that all others of this group are defined with, like the metre. */
fun baseUnit(type: UnitType): Int = UNITS.getValue(type).indexOfFirst { it is LinearUnit && it.factor == Rational.ONE && it.offset.isZero }

internal class NamedUnit(val id: Int, val name: String, val unit: ConvUnit, val custom: CustomUnit? = null)

/** Reads the saved units and leaves out all that can't be used, because a backup file can contain anything. */
internal fun parseCustomUnits(json: String): List<CustomUnit> = try {
    JsonParser.parseString(json).asJsonArray.mapNotNull { element ->
        val item = element.asJsonObject
        val type = UnitType.entries.find { it.name == item["type"].asString } ?: return@mapNotNull null
        CustomUnit(
            item["id"].asInt, type, item["name"].asString.trim().take(MAX_NAME_LENGTH),
            item["size"].asString, item["reference"].asInt, item["offset"].asString
        ).takeIf { it.id >= FIRST_CUSTOM_ID && it.name.isNotEmpty() && it.toConvUnit() != null }
    }.distinctBy { it.id }
} catch (_: Exception) {
    // Gson reports broken text and unexpected types with different exceptions
    emptyList()
}

internal fun writeCustomUnits(units: List<CustomUnit>): String = JsonArray().apply {
    for (unit in units) add(JsonObject().apply {
        addProperty("id", unit.id)
        addProperty("type", unit.type.name)
        addProperty("name", unit.name)
        addProperty("size", unit.size)
        addProperty("reference", unit.reference)
        addProperty("offset", unit.offset)
    })
}.toString()

fun Context.getCustomUnits(): List<CustomUnit> =
    getDefSharedPrefs().getString(SharedPrefs.CUSTOM_UNITS, null)?.let(::parseCustomUnits).orEmpty()

/** Adds [unit] or replaces the one with the same id. */
fun Context.saveCustomUnit(unit: CustomUnit) {
    val units = getCustomUnits()
    val changed = if (units.any { it.id == unit.id }) units.map { if (it.id == unit.id) unit else it } else units + unit
    getDefSharedPrefs().edit { putString(SharedPrefs.CUSTOM_UNITS, writeCustomUnits(changed)) }
}

fun Context.deleteCustomUnit(unit: CustomUnit) {
    getDefSharedPrefs().edit { putString(SharedPrefs.CUSTOM_UNITS, writeCustomUnits(getCustomUnits().filter { it.id != unit.id })) }
}

/** An id that was never used, so that saved positions and pins of deleted units do not match a new one. */
fun newCustomUnitId() = (System.currentTimeMillis() / 1000).toInt()

/** All units of a group, first those of the app and then the ones added by the user. */
internal fun Context.unitsOf(type: UnitType): List<NamedUnit> {
    val names = getUnitsList(type)
    return UNITS.getValue(type).mapIndexed { id, unit -> NamedUnit(id, names[id], unit) } +
        getCustomUnits().filter { it.type == type }.mapNotNull { custom -> custom.toConvUnit()?.let { NamedUnit(custom.id, custom.name, it, custom) } }
}

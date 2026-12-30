package yetzio.yetcalc.component

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.utils.getUnitsList
import java.io.File

private val PIN_FILES = mapOf(
    UnitType.ANGLE to "anglePins.json", UnitType.AREA to "areaPins.json", UnitType.DATA to "dataPins.json",
    UnitType.ENERGY to "energyPins.json", UnitType.LENGTH to "lengthPins.json", UnitType.POWER to "powerPins.json",
    UnitType.PRESSURE to "pressurePins.json", UnitType.SPEED to "speedPins.json", UnitType.TEMPERATURE to "tempPins.json",
    UnitType.TIME to "timePins.json", UnitType.VOLUME to "volPins.json", UnitType.WEIGHT to "weightPins.json"
)

private val gson = Gson()
private val pinType = object : TypeToken<Map<String, String>>() {}.type

/** Pinned unit IDs for a group. */
fun Context.getPins(type: UnitType): List<String> {
    val file = File(filesDir, PIN_FILES.getValue(type))
    if (!file.exists()) return emptyList()
    val pins = try {
        gson.fromJson<Map<String, String>>(file.readText(), pinType)?.keys.orEmpty()
    } catch (_: Exception) {
        emptySet()
    }
    return pins.mapNotNull { pin ->
        if (pin.toIntOrNull() != null) pin else idOfName(type, pin)?.toString()
    }
}

fun Context.savePins(type: UnitType, pins: List<String>) {
    File(filesDir, PIN_FILES.getValue(type)).writeText(gson.toJson(pins.associateWith { it }))
}

// Older versions saved unit names in the language selected at the time.
private fun Context.idOfName(type: UnitType, name: String): Int? =
    getUnitsList(type).indexOf(name).takeIf { it >= 0 }

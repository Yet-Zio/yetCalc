package yetzio.yetcalc.component

import android.content.Context
import androidx.core.content.edit
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.models.HistoryItem

private const val APP = "yetCalc"
private const val FORMAT = 1

private val SWITCHES = listOf(
    SharedPrefs.ALMINTKEY, SharedPrefs.CANINTKEY, SharedPrefs.DISABLESCINOTATIONKEY,
    SharedPrefs.APPENDTORESULTKEY, SharedPrefs.STRICTPERCENTKEY, SharedPrefs.SHOWFRACTIONKEY,
    SharedPrefs.HAPTICKEY, SharedPrefs.LEFTJUSTRES, SharedPrefs.SYSFONTCALCKEY,
    SharedPrefs.SAVE_RECENT_TABKEY, SharedPrefs.SAVE_RECENT_UNITKEY
)

private val CHOICES = mapOf(
    SharedPrefs.TEXTSIZEKEY to listOf("small", "normal", "large"),
    SharedPrefs.PRECKEY to listOf("Default precision", "1e-60", "1e-99", "1e-323"),
    SharedPrefs.DATEHISTKEY to listOf("Default format", "dd, MMMM yyyy HH:mm:ss", "yyyy, MMMM dd HH:mm:ss"),
    SharedPrefs.DATEFMTKEY to listOf("YYYY-MM-DD", "DD-MM-YYYY", "DD-YYYY-MM", "YYYY-DD-MM", "MM-DD-YYYY", "MM-YYYY-DD")
)

private val UNIT_POSITIONS = UNIT_POSITION_KEYS.flatMap { (type, keys) -> keys.toList().map { it to type } }.toMap() +
    mapOf(SharedPrefs.INGREDIENT_VOLUME to UnitType.VOLUME, SharedPrefs.INGREDIENT_WEIGHT to UnitType.WEIGHT)

class Backup(val settings: Map<String, Any>, val pins: Map<UnitType, List<String>>, val history: List<HistoryItem>?)

/** Writes and validates settings, pinned units, and optional calculation history. */
class BackupFormat(private val names: Map<String, Map<String, String>>) {
    val keys = SWITCHES + CHOICES.keys + UNIT_POSITIONS.keys + names.keys + listOf(
        SharedPrefs.KEY_ENABLED_GROUPS, SharedPrefs.KEY_DISABLED_GROUPS, SharedPrefs.CUSTOM_UNITS,
        SharedPrefs.INGREDIENT, SharedPrefs.INGREDIENT_DENSITIES, SharedPrefs.TIME_PLACES, SharedPrefs.TIME_HOME
    )

    fun write(backup: Backup): String {
        val settings = JsonObject()
        for (key in keys) {
            val value = backup.settings[key] ?: continue
            when (value) {
                is Boolean -> settings.addProperty(key, value)
                is Int -> settings.addProperty(key, value)
                is String -> settings.addProperty(key, names[key]?.entries?.find { it.value == value }?.key ?: value)
            }
        }
        val pins = JsonObject()
        for ((type, pinned) in backup.pins) {
            if (pinned.isNotEmpty()) pins.add(type.name.lowercase(), JsonArray().apply { pinned.forEach { add(it) } })
        }
        val root = JsonObject().apply {
            addProperty("app", APP)
            addProperty("format", FORMAT)
            add("settings", settings)
            add("pins", pins)
            backup.history?.let { items ->
                add("history", JsonArray().apply {
                    items.forEach { item ->
                        add(JsonObject().apply {
                            addProperty("time", item.timestamp)
                            addProperty("expression", item.expression)
                            addProperty("result", item.result)
                        })
                    }
                })
            }
        }
        return GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root)
    }

    fun read(text: String): Backup? = try {
        val root = JsonParser.parseString(text).asJsonObject
        if (root["app"].asString != APP || root["format"].asInt != FORMAT) null
        else {
            val settings = readSettings(root["settings"].asJsonObject)
            Backup(settings, readPins(root["pins"], customUnits(settings)), root["history"]?.let(::readHistory))
        }
    } catch (_: Exception) {
        null
    }

    private fun readSettings(json: JsonObject): Map<String, Any> {
        val settings = mutableMapOf<String, Any>()
        for (key in keys) {
            val value = json[key]?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive ?: continue
            val unitType = UNIT_POSITIONS[key]
            when {
                key in SWITCHES -> if (value.isBoolean) settings[key] = value.asBoolean
                key == SharedPrefs.INGREDIENT -> value.asString.toIntOrNull()?.takeIf { it in INGREDIENTS.indices }?.let { settings[key] = it }
                unitType != null -> value.asString.toIntOrNull()?.let { settings[key] = it }
                value.isString -> readText(key, value.asString)?.let { settings[key] = it }
            }
        }
        val customUnits = customUnits(settings)
        settings.entries.removeAll { (key, id) -> UNIT_POSITIONS[key]?.let { !exists(it, id as Int, customUnits) } == true }

        val groupKeys = listOf(SharedPrefs.KEY_ENABLED_GROUPS, SharedPrefs.KEY_DISABLED_GROUPS)
        val groups = groupKeys.flatMap { (settings[it] as? String).orEmpty().split(",") }.filter { it.isNotEmpty() }
        if (!UNIT_GROUPS.containsAll(groups) || groups.distinct().size != groups.size) settings -= groupKeys.toSet()
        return settings
    }

    private fun readText(key: String, value: String): String? = when (key) {
        in names -> names.getValue(key)[value]
        in CHOICES -> value.takeIf { it in CHOICES.getValue(key) }
        SharedPrefs.INGREDIENT_DENSITIES -> writeDensities(parseDensities(value))
        SharedPrefs.TIME_PLACES, SharedPrefs.TIME_HOME -> cleanPlaces(value)
        SharedPrefs.CUSTOM_UNITS -> writeCustomUnits(parseCustomUnits(value))
        else -> value
    }

    private fun customUnits(settings: Map<String, Any>) =
        (settings[SharedPrefs.CUSTOM_UNITS] as? String)?.let(::parseCustomUnits).orEmpty()

    private fun exists(type: UnitType, id: Int, customUnits: List<CustomUnit>) =
        id in UNITS.getValue(type).indices || customUnits.any { it.type == type && it.id == id }

    private fun readPins(json: JsonElement?, customUnits: List<CustomUnit>): Map<UnitType, List<String>> {
        val pins = json?.asJsonObject ?: return emptyMap()
        return UnitType.entries.associateWith { type ->
            pins[type.name.lowercase()]?.asJsonArray?.map { it.asString }?.filter { pin ->
                pin.toIntOrNull()?.let { exists(type, it, customUnits) } == true
            }.orEmpty()
        }
    }

    private fun readHistory(json: JsonElement) = json.asJsonArray.map { it.asJsonObject }.map {
        HistoryItem(it["time"].asString, it["expression"].asString, it["result"].asString)
    }
}

private fun Context.backupFormat() = BackupFormat(localizedPrefNames())

fun Context.createBackup(history: History?): String {
    val settings = getDefSharedPrefs().all.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()
    val pins = UnitType.entries.associateWith { getPins(it) }
    return backupFormat().write(Backup(settings, pins, history?.exportItems()))
}

fun Context.readBackup(text: String): Backup? = backupFormat().read(text)

fun Context.restoreBackup(backup: Backup, history: History?) {
    getDefSharedPrefs().edit(commit = true) {
        backupFormat().keys.forEach { remove(it) }
        for ((key, value) in backup.settings) {
            when (value) {
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                is String -> putString(key, value)
            }
        }
    }
    for ((type, pinned) in backup.pins) savePins(type, pinned)
    backup.history?.let { history?.importItems(it) }
}

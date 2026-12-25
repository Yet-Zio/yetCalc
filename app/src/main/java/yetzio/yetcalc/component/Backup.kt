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
import yetzio.yetcalc.utils.getUnitsList

private const val APP = "yetCalc"
private const val FORMAT = 1

private val SWITCHES = listOf(
    SharedPrefs.ALMINTKEY, SharedPrefs.CANINTKEY, SharedPrefs.DISABLESCINOTATIONKEY, SharedPrefs.APPENDTORESULTKEY,
    SharedPrefs.STRICTPERCENTKEY, SharedPrefs.SHOWFRACTIONKEY, SharedPrefs.HAPTICKEY, SharedPrefs.LEFTJUSTRES,
    SharedPrefs.LEFTJUSTPGRES, SharedPrefs.SYSFONTCALCKEY, SharedPrefs.SYSFONTPGCALCKEY, SharedPrefs.SAVE_RECENT_TABKEY,
    SharedPrefs.SAVE_RECENT_UNITKEY, SharedPrefs.REFRESH_SHORTCUT
)

private val CHOICES = mapOf(
    SharedPrefs.TEXTSIZEKEY to listOf("small", "normal", "large"),
    SharedPrefs.PRECKEY to listOf("Default precision", "1e-60", "1e-99", "1e-323"),
    SharedPrefs.DATEHISTKEY to listOf("Default format", "dd, MMMM yyyy HH:mm:ss", "yyyy, MMMM dd HH:mm:ss"),
    SharedPrefs.DATEFMTKEY to listOf("YYYY-MM-DD", "DD-MM-YYYY", "DD-YYYY-MM", "YYYY-DD-MM", "MM-DD-YYYY", "MM-YYYY-DD"),
    SharedPrefs.CURRENTMATSTYLEKEY to
        listOf(SharedPrefs.YOUSTYLE1, SharedPrefs.YOUSTYLE2, SharedPrefs.YOUSTYLE3, SharedPrefs.YOUSTYLE4)
)

private val UNIT_POSITIONS = mapOf(
    SharedPrefs.ANGLE_FIRST to UnitType.ANGLE, SharedPrefs.ANGLE_SECOND to UnitType.ANGLE,
    SharedPrefs.AREA_FIRST to UnitType.AREA, SharedPrefs.AREA_SECOND to UnitType.AREA,
    SharedPrefs.DATA_FIRST to UnitType.DATA, SharedPrefs.DATA_SECOND to UnitType.DATA,
    SharedPrefs.ENERGY_FIRST to UnitType.ENERGY, SharedPrefs.ENERGY_SECOND to UnitType.ENERGY,
    SharedPrefs.LENGTH_FIRST to UnitType.LENGTH, SharedPrefs.LENGTH_SECOND to UnitType.LENGTH,
    SharedPrefs.POWER_FIRST to UnitType.POWER, SharedPrefs.POWER_SECOND to UnitType.POWER,
    SharedPrefs.PRESSURE_FIRST to UnitType.PRESSURE, SharedPrefs.PRESSURE_SECOND to UnitType.PRESSURE,
    SharedPrefs.SPEED_FIRST to UnitType.SPEED, SharedPrefs.SPEED_SECOND to UnitType.SPEED,
    SharedPrefs.TEMPERATURE_FIRST to UnitType.TEMPERATURE, SharedPrefs.TEMPERATURE_SECOND to UnitType.TEMPERATURE,
    SharedPrefs.TIME_FIRST to UnitType.TIME, SharedPrefs.TIME_SECOND to UnitType.TIME,
    SharedPrefs.VOLUME_FIRST to UnitType.VOLUME, SharedPrefs.VOLUME_SECOND to UnitType.VOLUME,
    SharedPrefs.WEIGHT_FIRST to UnitType.WEIGHT, SharedPrefs.WEIGHT_SECOND to UnitType.WEIGHT
)

private val UNIT_GROUPS = "Currency,Length,Volume,Area,Weight/Mass,Temperature,Speed,Power,Energy,Pressure,Time,Angle,Data".split(",")

/** The [history] is null if the backup has none. */
class Backup(val settings: Map<String, Any>, val pins: Map<UnitType, List<String>>, val history: List<HistoryItem>?)

/**
 * Writes and reads backup files. Everything that is read is checked, because a file can be edited or
 * come from another version of the app, and a wrong value could make a screen crash.
 *
 * [units] are the names of the units, [names] the settings saved as translated text with a fixed name for each value.
 */
class BackupFormat(private val units: Map<UnitType, List<String>>, private val names: Map<String, Map<String, String>>) {
    val keys = SWITCHES + CHOICES.keys + UNIT_POSITIONS.keys + names.keys + listOf(
        SharedPrefs.CURRENCY_FIRST, SharedPrefs.CURRENCY_SECOND, SharedPrefs.CURRENCY_LIST,
        SharedPrefs.KEY_ENABLED_GROUPS, SharedPrefs.KEY_DISABLED_GROUPS
    )

    fun write(backup: Backup): String {
        val settings = JsonObject()
        for (key in keys) {
            val value = backup.settings[key] ?: continue
            when (value) {
                is Boolean -> settings.addProperty(key, value)
                is Int -> settings.addProperty(key, value)
                is String -> settings.addProperty(key, names[key]?.let { it.entries.find { name -> name.value == value }?.key } ?: value)
            }
        }

        val pins = JsonObject()
        for ((type, pinned) in backup.pins) {
            if (pinned.isNotEmpty()) pins.add(type.name.lowercase(), JsonArray().apply { pinned.forEach { add(it) } })
        }

        val root = JsonObject()
        root.addProperty("app", APP)
        root.addProperty("format", FORMAT)
        root.add("settings", settings)
        root.add("pins", pins)
        backup.history?.let { items ->
            root.add("history", JsonArray().apply {
                for (item in items) add(JsonObject().apply {
                    addProperty("time", item.timestamp)
                    addProperty("expression", item.expression)
                    addProperty("result", item.result)
                })
            })
        }
        return GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root)
    }

    /** Returns null if [text] is not a backup this version can read. */
    fun read(text: String): Backup? = try {
        val root = JsonParser.parseString(text).asJsonObject
        if (root["app"].asString != APP || root["format"].asInt != FORMAT) null
        else Backup(readSettings(root["settings"].asJsonObject), readPins(root["pins"]), root["history"]?.let(::readHistory))
    } catch (_: Exception) {
        // Gson reports broken files and unexpected types with different exceptions
        null
    }

    private fun readSettings(json: JsonObject): Map<String, Any> {
        val settings = mutableMapOf<String, Any>()
        for (key in keys) {
            val value = json[key]?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive ?: continue
            val unitType = UNIT_POSITIONS[key]
            when {
                key in SWITCHES -> if (value.isBoolean) settings[key] = value.asBoolean
                unitType != null ->
                    value.asString.toIntOrNull()?.takeIf { it in units[unitType].orEmpty().indices }?.let { settings[key] = it }
                value.isString -> readText(key, value.asString)?.let { settings[key] = it }
            }
        }

        // Each group has to be in one of the two lists, or it could not be turned on again
        val groups = listOf(SharedPrefs.KEY_ENABLED_GROUPS, SharedPrefs.KEY_DISABLED_GROUPS)
        val names = groups.flatMap { (settings[it] as? String).orEmpty().split(",") }.filter { it.isNotEmpty() }
        if (names.sorted() != UNIT_GROUPS.sorted()) settings -= groups.toSet()
        return settings
    }

    private fun readText(key: String, value: String): String? {
        val currencies = units[UnitType.CURRENCY].orEmpty()
        return when (key) {
            in names -> names.getValue(key)[value]
            in CHOICES -> value.takeIf { it in CHOICES.getValue(key) }
            SharedPrefs.CURRENCY_FIRST, SharedPrefs.CURRENCY_SECOND -> value.takeIf { it in currencies }
            SharedPrefs.CURRENCY_LIST -> value.split(",").filter { it in currencies }.distinct().joinToString(",")
            else -> value
        }
    }

    private fun readPins(json: JsonElement?): Map<UnitType, List<String>> {
        val pins = json?.asJsonObject ?: return emptyMap()
        return units.mapValues { (type, names) ->
            pins[type.name.lowercase()]?.asJsonArray?.map { it.asString }?.filter { it in names }.orEmpty()
        }
    }

    private fun readHistory(json: JsonElement) = json.asJsonArray.map { it.asJsonObject }.map {
        HistoryItem(it["time"].asString, it["expression"].asString, it["result"].asString)
    }
}

private fun Context.backupFormat() = BackupFormat(UnitType.entries.associateWith { getUnitsList(it) }, localizedPrefNames())

private fun Context.pinStore(type: UnitType) = UnitConvPin.getConvPinStore(type).also { it.ctx = applicationContext }

fun Context.createBackup(history: History?): String {
    val settings = getDefSharedPrefs().all.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()
    val pins = UnitType.entries.associateWith { pinStore(it).getAllPins().keys.toList() }
    return backupFormat().write(Backup(settings, pins, history?.exportItems()))
}

fun Context.readBackup(text: String): Backup? = backupFormat().read(text)

/** Replaces the settings. Entries are added to the [history], if there is one, and nothing is removed from it. */
fun Context.restoreBackup(backup: Backup, history: History?) {
    getDefSharedPrefs().edit(commit = true) {
        // A setting that is missing in the file was at its default
        backupFormat().keys.forEach { remove(it) }
        for ((key, value) in backup.settings) {
            when (value) {
                is Boolean -> putBoolean(key, value)
                is Int -> putInt(key, value)
                is String -> putString(key, value)
            }
        }
    }
    for ((type, pinned) in backup.pins) pinStore(type).replacePins(pinned)
    backup.history?.let { history?.importItems(it) }
}
